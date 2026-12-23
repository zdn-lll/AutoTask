/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.ui.task.showcase

import android.os.Bundle
import android.view.View
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.RecyclerView
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import top.xjunz.tasker.BuildConfig
import top.xjunz.tasker.R
import top.xjunz.tasker.api.RemoteTaskClient
import top.xjunz.tasker.app
import top.xjunz.tasker.databinding.DialogTaskListBinding
import top.xjunz.tasker.databinding.ItemTaskListBinding
import top.xjunz.tasker.engine.dto.XTaskDTO
import top.xjunz.tasker.engine.dto.XTaskJson
import top.xjunz.tasker.engine.task.XTask
import top.xjunz.tasker.ktx.applySystemInsets
import top.xjunz.tasker.ktx.foreColored
import top.xjunz.tasker.ktx.observe
import top.xjunz.tasker.ktx.observeTransient
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.ktx.toast
import top.xjunz.tasker.task.applet.option.AppletOptionFactory
import top.xjunz.tasker.task.storage.TaskStorage
import top.xjunz.tasker.ui.base.BaseBottomSheetDialog
import top.xjunz.tasker.ui.base.inlineAdapter
import top.xjunz.tasker.ui.main.ColorScheme
import top.xjunz.tasker.util.ClickListenerUtil.setNoDoubleClickListener
import java.util.UUID

/**
 * 1.4.7 online task list: loads `metadata.json` from the task repository, downloads a task on
 * demand (`<internalName>/latest.xtsk`) and imports it, either as a new task or by overwriting
 * the existing local task (1.4.7 `yb/b0`, `yb/x`, `yb/v`, `yb/d0`, `yb/f0`).
 */
class OnlineTaskDialog : BaseBottomSheetDialog<DialogTaskListBinding>() {

    private class InnerViewModel : ViewModel() {

        private var client: RemoteTaskClient? = null

        /** Online task metadata; null until the first successful load. */
        val taskList = MutableLiveData<List<XTask.Metadata>>()

        val loading = MutableLiveData(false)

        val message = MutableLiveData<String>()

        /** A downloaded and parsed task, ready to be imported. */
        val downloaded = MutableLiveData<XTask>()

        private fun client(): RemoteTaskClient {
            return client ?: RemoteTaskClient().also { client = it }
        }

        private fun errorMessageOf(t: Throwable): String {
            return when (t) {
                is TimeoutCancellationException, is HttpRequestTimeoutException,
                is ConnectTimeoutException, is SocketTimeoutException ->
                    app.getString(R.string.request_timed_out)

                else -> app.getString(
                    R.string.format_request_failed, t.message ?: t.javaClass.simpleName
                )
            }
        }

        private fun postFailure(responseStatus: HttpStatusCode) {
            message.value = if (responseStatus == HttpStatusCode.Forbidden) {
                app.getString(R.string.error_client_forbidden)
            } else {
                app.getString(R.string.format_request_failed, responseStatus.toString())
            }
        }

        fun loadRemoteTasks() {
            if (loading.value == true) return
            viewModelScope.launch {
                loading.value = true
                try {
                    val response = client().getTaskList()
                    if (response.status == HttpStatusCode.OK) {
                        runCatching {
                            XTaskJson.decodeFromString<List<XTask.Metadata>>(response.bodyAsText())
                        }.onSuccess {
                            taskList.value = it
                        }.onFailure {
                            message.value = app.getString(
                                R.string.format_request_failed,
                                it.message ?: it.javaClass.simpleName
                            )
                        }
                    } else {
                        postFailure(response.status)
                    }
                } catch (t: TimeoutCancellationException) {
                    message.value = errorMessageOf(t)
                } catch (t: CancellationException) {
                    throw t
                } catch (t: Throwable) {
                    message.value = errorMessageOf(t)
                } finally {
                    loading.value = false
                }
            }
        }

        fun downloadTask(metadata: XTask.Metadata) {
            val internalName = metadata.internalName
            if (internalName == null) {
                message.value = app.getString(R.string.format_request_failed, "-1")
                return
            }
            if (loading.value == true) return
            viewModelScope.launch {
                loading.value = true
                try {
                    val response = client().downloadTask(internalName)
                    if (response.status == HttpStatusCode.OK) {
                        runCatching {
                            XTaskJson.decodeFromString<XTaskDTO>(response.bodyAsText())
                        }.onSuccess { dto ->
                            downloaded.value = dto.toXTask(AppletOptionFactory, true)
                        }.onFailure { t ->
                            // 1.4.7 yb/d0: a task leading the installed app version gets a hint.
                            message.value = app.getString(
                                if (metadata.version > BuildConfig.VERSION_CODE) {
                                    R.string.format_parse_task_failed_version_issue
                                } else {
                                    R.string.format_parse_task_failed
                                },
                                t.message ?: t.javaClass.simpleName
                            )
                        }
                    } else {
                        postFailure(response.status)
                    }
                } catch (t: TimeoutCancellationException) {
                    message.value = errorMessageOf(t)
                } catch (t: CancellationException) {
                    throw t
                } catch (t: Throwable) {
                    message.value = errorMessageOf(t)
                } finally {
                    loading.value = false
                }
            }
        }

        override fun onCleared() {
            client?.close()
        }
    }

    private val parentViewModel by activityViewModels<TaskShowcaseViewModel>()

    private val viewModel by viewModels<InnerViewModel>()

    private fun createAdapter(list: List<XTask.Metadata>): RecyclerView.Adapter<*> {
        return inlineAdapter(
            list,
            ItemTaskListBinding::class.java,
            {
                binding.btnAdd.setNoDoubleClickListener {
                    val metadata = list.getOrNull(adapterPosition)
                        ?: return@setNoDoubleClickListener
                    viewModel.downloadTask(metadata)
                }
            }
        ) { itemBinding, _, metadata ->
            bindItem(itemBinding, metadata)
        }
    }

    private fun findLocalTask(metadata: XTask.Metadata): XTask? {
        val tid = metadata.tid ?: return null
        return TaskStorage.getAllTasks().firstOrNull { it.metadata.tid == tid }
    }

    private fun bindItem(binding: ItemTaskListBinding, metadata: XTask.Metadata) {
        binding.btnAdd.isEnabled = viewModel.loading.value != true
        binding.btnAdd.setText(R.string._import)
        binding.tvTaskName.text = metadata.title
        binding.tvTaskDesc.text = if (metadata.description.isNullOrEmpty()) {
            R.string.no_desc_provided.str.foreColored(ColorScheme.textColorDisabled)
        } else {
            metadata.spannedDescription
        }
        when (metadata.taskType) {
            XTask.TYPE_RESIDENT -> binding.ivTaskType.setImageResource(R.drawable.ic_hourglass_bottom_24px)
            XTask.TYPE_ONESHOT -> binding.ivTaskType.setImageResource(R.drawable.ic_baseline_send_24)
        }
        val local = findLocalTask(metadata)
        if (local != null && local.metadata.checksum != metadata.checksum) {
            // 1.4.7 shows the "newer_version" badge when the remote revision differs locally.
            binding.tvTaskName.append(" " + R.string.newer_version.str)
        }
    }

    private fun onTaskDownloaded(task: XTask) {
        val metadata = task.metadata
        val existing = findLocalTask(metadata)
        if (existing == null) {
            importTask(task, false)
        } else {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.alert)
                .setMessage(getString(R.string.prompt_update_task, metadata.title))
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.import_as_new_task) { _, _ -> importTask(task, true) }
                .setNegativeButton(R.string.overwrite_existing_task) { _, _ ->
                    overwriteTask(existing, task)
                }
                .show()
        }
    }

    private fun markImported(metadata: XTask.Metadata) {
        metadata.localInfo = XTask.LocalInfo(
            metadata.localInfo?.ordinal ?: -1,
            System.currentTimeMillis()
        )
    }

    private fun importTask(task: XTask, asNew: Boolean) {
        val metadata = task.metadata
        markImported(metadata)
        if (asNew) {
            // 1.4.7 yb/f0: a copy keeps its origin in previousTid but gets a fresh tid.
            metadata.previousTid = metadata.tid
            metadata.tid = UUID.randomUUID().toString()
        }
        parentViewModel.requestAddNewTasks.value = listOf(task)
    }

    private fun overwriteTask(existing: XTask, downloaded: XTask) {
        val prevChecksum = existing.checksum
        markImported(downloaded.metadata)
        // TaskShowcaseViewModel.updateTask removes the old task object from TaskStorage, so
        // keep the identity and only swap the payload.
        existing.flow = downloaded.flow
        existing.metadata = downloaded.metadata
        parentViewModel.updateTask(prevChecksum, existing)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.tvTitle.setText(R.string.online_tasks)
        binding.btnImportAll.setText(R.string.load_remote_tasks)
        binding.rvTaskList.applySystemInsets { v, insets ->
            v.updatePadding(bottom = insets.bottom)
        }
        binding.btnImportAll.setNoDoubleClickListener {
            viewModel.loadRemoteTasks()
        }
        observe(viewModel.taskList) { list ->
            if (list.isNotEmpty()) {
                binding.rvTaskList.adapter = createAdapter(list)
                binding.tvTitle.text = app.getString(R.string.online_tasks) + "（${list.size}）"
            }
        }
        observe(viewModel.loading) { loading ->
            binding.btnImportAll.isEnabled = loading != true
            binding.rvTaskList.adapter?.notifyDataSetChanged()
        }
        observeTransient(viewModel.message) { toast(it) }
        observeTransient(viewModel.downloaded) { onTaskDownloaded(it) }
    }
}
