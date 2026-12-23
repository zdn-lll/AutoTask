/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker.ui.task.editor

import android.annotation.SuppressLint
import android.content.DialogInterface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.MarginLayoutParams
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.*
import androidx.fragment.app.viewModels
import androidx.lifecycle.Observer
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.behavior.HideBottomViewOnScrollBehavior
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.transition.platform.MaterialFadeThrough
import io.ktor.util.reflect.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import top.xjunz.tasker.Preferences
import top.xjunz.tasker.R
import top.xjunz.tasker.databinding.DialogFlowEditorBinding
import top.xjunz.tasker.engine.applet.action.Action
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.Flow
import top.xjunz.tasker.engine.applet.base.RootFlow
import top.xjunz.tasker.engine.applet.base.StaticError
import top.xjunz.tasker.engine.applet.util.buildHierarchy
import top.xjunz.tasker.engine.applet.util.findChildByHierarchy
import top.xjunz.tasker.engine.applet.util.hierarchyInAncestor
import top.xjunz.tasker.engine.applet.util.isContainer
import top.xjunz.tasker.engine.applet.util.whichReference
import top.xjunz.tasker.engine.task.TaskSnapshot
import top.xjunz.tasker.engine.task.XTask
import top.xjunz.tasker.ktx.*
import top.xjunz.tasker.task.applet.*
import top.xjunz.tasker.task.applet.option.AppletOption
import top.xjunz.tasker.task.applet.option.AppletOptionFactory
import top.xjunz.tasker.task.applet.option.descriptor.ArgumentDescriptor
import top.xjunz.tasker.task.runtime.ITaskCompletionCallback
import top.xjunz.tasker.task.runtime.LocalTaskManager
import top.xjunz.tasker.service.currentService
import top.xjunz.tasker.service.serviceController
import top.xjunz.tasker.task.inspector.InspectorMode
import top.xjunz.tasker.task.inspector.overlay.TaskAssistantOverlay
import top.xjunz.tasker.ui.base.BaseDialogFragment
import top.xjunz.tasker.ui.common.PreferenceHelpDialog
import top.xjunz.tasker.ui.common.TextEditorDialog
import top.xjunz.tasker.ui.main.ColorScheme
import top.xjunz.tasker.ui.main.EventCenter
import top.xjunz.tasker.ui.main.EventCenter.doOnEventReceived
import top.xjunz.tasker.ui.task.selector.AppletSelectorDialog
import top.xjunz.tasker.ui.task.showcase.TaskCreatorDialog
import top.xjunz.tasker.ui.task.inspector.FloatingInspectorDialog
import top.xjunz.tasker.ui.service.ServiceStarterDialog
import top.xjunz.tasker.util.ClickListenerUtil.setNoDoubleClickListener
import top.xjunz.tasker.util.formatMinSecMills
import top.xjunz.tasker.util.formatTime

/**
 * @author xjunz 2022/08/22
 */
class FlowEditorDialog : BaseDialogFragment<DialogFlowEditorBinding>() {

    val gvm get() = vm.global

    private val vm by viewModels<FlowEditorViewModel>()

    private val factory = AppletOptionFactory

    private var confirmed = false

    private val adapter by lazy {
        TaskFlowAdapter(this)
    }

    private val menuHelper by lazy {
        AppletOperationMenuHelper(vm, childFragmentManager)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        if (vm.isSelectingReferent && !vm.hasCandidateReferents(vm.flow)) {
            toast(R.string.format_no_candidate_referent)
            dismiss()
            return null
        }
        return super.onCreateView(inflater, container, savedInstanceState)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        vm.notifyFlowChanged()
        initViews(savedInstanceState)
        observeLiveData()
    }

    private fun initViews(savedInstanceState: Bundle?) {
        binding.fabAction.applySystemInsets { v, insets ->
            v.updateLayoutParams<MarginLayoutParams> {
                bottomMargin = insets.bottom + 16.dp
            }
        }
        binding.appBar.applySystemInsets { v, insets ->
            v.updatePadding(top = insets.top)
        }
        binding.appBar.addLiftOnScrollListener { _, _ ->
            if (!vm.isInTrackMode) {
                binding.divider.isInvisible = binding.appBar.isLifted
            }
        }
        binding.rvTaskEditor.applySystemInsets { v, insets ->
            v.updatePadding(bottom = insets.bottom + 16.dp)
        }
        if (savedInstanceState == null) {
            binding.rvTaskEditor.post {
                binding.rvTaskEditor.adapter = adapter
            }
        } else {
            binding.rvTaskEditor.adapter = adapter
        }
        vm.isFabVisible.value = vm.isInTestMode || vm.isInEditionMode ||
                (vm.isSelectingReferent && gvm.selectedReferents.isNotEmpty())
        if (vm.isSelectingReferent) {
            binding.fabAction.text = R.string.confirm_reference.text
            binding.fabAction.setIconResource(R.drawable.ic_baseline_add_link_24)
        }
        binding.fabAction.setNoDoubleClickListener {
            if (vm.isSelectingReferent) {
                if (gvm.selectedReferents.isNotEmpty()) {
                    confirmArgumentSelections()
                }
            } else {
                val flow = vm.flow
                if (flow.size == flow.maxSize) {
                    toast(R.string.format_error_reach_max_applet_size.format(flow.maxSize))
                    return@setNoDoubleClickListener
                }
                AppletSelectorDialog().init(flow) {
                    vm.addInside(flow, it)
                }.show(childFragmentManager)
            }
        }
        binding.ibDismiss.setOnClickListener {
            onBackPressed()
        }
        binding.ibSplit.isVisible = vm.flow.isContainer && vm.isInEditionMode
        binding.ibSplit.setNoDoubleClickListener {
            vm.showSplitConfirmation.value = true
        }
        binding.ibCheck.isVisible = !vm.isReadyOnly
        binding.ibCheck.setNoDoubleClickListener {
            val error = vm.flow.performStaticCheck()
            vm.onAppletChanged.value = vm.staticError?.victim
            vm.staticError = error
            if (error != null && error.victim !== vm.flow) {
                if (!adapter.currentList.contains(error.victim)) {
                    if (error.victim.parent == null) {
                        // Too deep that the hierarchy is not yet built
                        vm.flow.buildHierarchy()
                    }
                    adapter.menuHelper.triggerMenuItem(
                        null, error.victim.requireParent(), R.id.item_open_in_new
                    )
                    toast(R.string.prompt_fix_static_errors)
                } else {
                    vm.onAppletChanged.value = error.victim
                    val i = adapter.currentList.indexOf(error.victim)
                    binding.rvTaskEditor.scrollPositionToCenterVertically(i, true) {
                        it.shake()
                        toast(R.string.prompt_fix_static_errors)
                    }
                }
            } else {
                if (vm.complete()) {
                    confirmed = true
                    dismiss()
                }
            }
        }
        if (vm.isInTestMode) {
            // 1.4.0 测试规则：不显示确认按钮，FAB 变为「运行」
            binding.ibCheck.isVisible = false
            binding.fabAction.setNoDoubleClickListener { onTestFabClicked() }
            // 1.4.7: 长按「运行」交给悬浮助手运行
            binding.fabAction.setOnLongClickListener {
                if (vm.isTestRunning) return@setOnLongClickListener true
                val task = vm.task
                task.flow = vm.flow as RootFlow
                task.metadata.checksum = vm.calculateChecksum()
                LocalTaskManager.addOneshotTaskIfAbsent(task)
                FloatingInspectorDialog().setMode(InspectorMode.INSTANT_RUN_ASSISTANT)
                    .setInstantRunTask(task)
                    .setSessionToken(newAssistantSessionToken())
                    .show(childFragmentManager)
                true
            }
            // 1.4.7: 测试页显示服务状态与「切换模式」
            showHeader()
            binding.tvHeaderTitle.isVisible = false
            binding.tvHeaderDesc.setTextColor(ColorScheme.textColorPrimary)
            binding.ibHeaderAction.setText(R.string.switch_mode)
            binding.ibHeaderAction.setIcon(null)
            binding.ibHeaderAction.setNoDoubleClickListener {
                // 同主页面 tvSwitchMode（1.4.7 ea/p.l）
                val wasRunning = mainViewModel.isServiceRunning.isTrue
                mainViewModel.switchOperatingMode()
                if (!wasRunning) {
                    ServiceStarterDialog().show(childFragmentManager)
                }
            }
            updateTestHeader()
            updateTestFab()
            if (Preferences.showInstantRunTip) {
                // 1.4.7 tip_instant_run_fab：首次进入测试页提示短按直接运行 / 长按悬浮助手运行
                Preferences.showInstantRunTip = false
                // 等本弹窗的窗口真正显示后再弹提示，否则提示会被本弹窗盖住
                binding.root.post {
                    MaterialAlertDialogBuilder(requireContext())
                        .setMessage(R.string.tip_instant_run_fab.formatAsHtml())
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                }
            }
        }
        if (vm.flow is RootFlow) {
            binding.rvBreadCrumbs.isVisible = false
        } else {
            binding.rvBreadCrumbs.isVisible = true
            binding.rvBreadCrumbs.adapter = FlowCascadeAdapter(vm)
        }
        if (vm.isInTrackMode) {
            showHeader()
            binding.cvHeader.setNoDoubleClickListener {
                binding.ibHeaderAction.performClick()
            }
            binding.ibHeaderAction.setNoDoubleClickListener {
                TaskSnapshotSelectorDialog().show(childFragmentManager)
            }
            binding.ibCheck.isVisible = true
            binding.ibCheck.setIconResource(R.drawable.ic_clear_all_24px)
            binding.ibCheck.setNoDoubleClickListener {
                vm.showClearSnapshotsConfirmation.value = true
            }
            binding.ibCheck.post {
                binding.ibCheck.setContentDescriptionAndTooltip(R.string.clear_all.text)
            }
            binding.ibMenu.isVisible = true
            binding.ibMenu.setIconResource(R.drawable.ic_description_24px)
            binding.ibMenu.post {
                binding.ibMenu.setContentDescriptionAndTooltip(R.string.log.text)
            }
            binding.ibMenu.setNoDoubleClickListener {
                if (gvm.currentSnapshot?.log.isNullOrEmpty()) {
                    toast(R.string.no_log)
                } else {
                    SnapshotLogDialog().setSnapshot(vm.task.title, gvm.currentSnapshot!!)
                        .show(childFragmentManager)
                }
            }
        } else if (vm.isSelectingReferent) {
            observeOnce(vm.requestShowReferentTip) {
                showHeader()
                binding.tvHeaderTitle.isVisible = false
                binding.ibHeaderAction.isVisible = false
                binding.tvHeaderDesc.setTextColor(ColorScheme.textColorPrimary)
                binding.tvHeaderDesc.text = R.string.format_tip_selecting_referents.formatSpans(
                    R.string.highlight_color.str.foreColored()
                )
            }
        } else if (vm.isRoot && !vm.isInTestMode) {
            binding.tvTitle.setNoDoubleClickListener {
                TaskMetadataEditor().init(vm.metadata) {
                    vm.selectionLiveData.notifySelfChanged()
                }.show(childFragmentManager)
            }
            navigateToDestFlow()
        }
        when (TaskCreatorDialog.REQUESTED_QUICK_TASK_CREATOR) {
            TaskCreatorDialog.QUICK_TASK_CREATOR_CLICK_AUTOMATION -> {
                menuHelper.triggerMenuItem(null, (vm.flow[1] as Flow)[0], R.id.item_add_before)
            }

            TaskCreatorDialog.QUICK_TASK_CREATOR_GESTURE_RECORDER -> {
                binding.fabAction.performClick()
            }

            TaskCreatorDialog.QUICK_TASK_CREATOR_AUTO_CLICK -> {
                if (!vm.isSelectingReferent) {
                    menuHelper.triggerMenuItem(null, (vm.flow[2] as Flow), R.id.item_add_inside)
                }
            }
        }
    }

    private fun showHeader() {
        binding.cvHeader.isVisible = true
        binding.divider.isInvisible = true
        binding.appBarContainer.updateLayoutParams<AppBarLayout.LayoutParams> {
            scrollFlags = AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL or
                    AppBarLayout.LayoutParams.SCROLL_FLAG_SNAP or
                    AppBarLayout.LayoutParams.SCROLL_FLAG_ENTER_ALWAYS
        }
        binding.appBar.addOnOffsetChangedListener { _, verticalOffset ->
            val alpha = 1F - (-verticalOffset.toFloat() / binding.appBarContainer.height)
            binding.appBarContainer.alpha = alpha
        }
        binding.appBar.isLiftOnScroll = false
    }

    private fun navigateToDestFlow() {
        val dest = vm.flowToNavigate
        if (dest != -1L) {
            menuHelper.triggerMenuItem(
                null, vm.flow.findChildByHierarchy(dest), R.id.item_open_in_new
            )
            vm.flowToNavigate = -1L
        }
    }

    private fun confirmArgumentSelections() {
        val referentNamesList = gvm.getSelectedReferentNames()
        val referentNames = referentNamesList.toSet()
        // All referents have the same name, just do it!
        if (referentNames.size == 1 && gvm.selectedReferents.size == referentNamesList.size) {
            val referent = referentNames.single()
            gvm.setReferentForSelections(referent)
            vm.doOnArgSelected(referent)
            gvm.onReferentSelected.value = true
            return
        }
        val resultNames = gvm.selectedReferents.map { (applet, which) ->
            val option = AppletOptionFactory.requireOption(applet)
            option.results[which].name.toString()
        }.toSet()
        var def: String? = referentNames.singleOrNull()
        if (def == null && resultNames.size == 1) {
            def = resultNames.single()
        }
        val caption = if (gvm.selectedReferents.size > 1) {
            R.string.prompt_set_referent.text +
                    "\n\n" + R.string.help_multi_references.text.relativeSize(.8F)
                .quoted(ColorScheme.colorPrimary).bold()
        } else {
            R.string.prompt_set_referent.text
        }
        TextEditorDialog().setCaption(caption).configEditText {
            it.setMaxLength(Applet.MAX_REFERENCE_ID_LENGTH)
        }.init(R.string.set_referent.text, def) {
            if (!gvm.isReferentLegalForSelections(it)) {
                return@init R.string.error_tag_exists.text
            }
            gvm.renameReferentInRoot(referentNames, it)
            // Because current flow is a clone, so renaming in root will not
            // affect current flow, still need a rename.
            gvm.setReferentForSelections(it)
            vm.doOnArgSelected(it)
            gvm.onReferentSelected.value = true
            return@init null
        }.setDropDownData((referentNames + resultNames).toSet().toTypedArray())
            .show(childFragmentManager)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun observeLiveData() {
        observeNostalgic(vm.selectedApplet) { prev, cur ->
            if (prev != null) {
                adapter.notifyItemChanged(adapter.currentList.indexOf(prev), true)
            }
            adapter.notifyItemChanged(adapter.currentList.indexOf(cur), true)
        }
        observe(vm.applets) {
            adapter.submitList(it)
            if (binding.containerPlaceholder.isVisible != it.isEmpty()) {
                if (it.isEmpty()) {
                    binding.root.beginAutoTransition(
                        binding.containerPlaceholder, MaterialFadeThrough()
                    )
                }
                binding.containerPlaceholder.isVisible = it.isEmpty()
                vm.isFabVisible.value = it.isEmpty() || vm.isInTestMode
            }
        }
        observeTransient(vm.onAppletChanged) {
            adapter.notifyItemChanged(adapter.currentList.indexOf(it), true)
        }
        observeTransient(gvm.onAppletChanged) {
            adapter.notifyItemChanged(adapter.currentList.indexOf(it), true)
        }
        observe(vm.selectionLiveData) {
            if (vm.isSelectingReferent) {
                val name = vm.referentDescriptor.name
                binding.tvTitle.text = R.string.format_select.formatSpans(name.foreColored())
            } else if (it.isEmpty()) {
                if (vm.isRoot) {
                    if (!vm.isReadyOnly && !vm.isInTestMode) {
                        binding.tvTitle.setDrawableEnd(R.drawable.ic_chevron_right_24px)
                    }
                    binding.tvTitle.text = vm.metadata.title
                } else {
                    if (vm.isInTrackMode) {
                        binding.tvTitle.text = vm.metadata.title
                    } else {
                        binding.tvTitle.text = R.string.edit_rules.text
                    }
                }
                binding.ibDismiss.setContentDescriptionAndTooltip(R.string.dismiss.text)
            } else {
                binding.tvTitle.text = R.string.format_selection_count.format(it.size)
                binding.ibDismiss.setContentDescriptionAndTooltip(R.string.quit_multi_selection.text)
            }
            if (!vm.isInTrackMode) {
                // 1.3.0: 编辑页无选中时右上角显示【教程】入口（1.4.7 vb/j → vb/u1）
                val showTutorial =
                    it.isEmpty() && vm.isRoot && !vm.isReadyOnly && !vm.isInTestMode &&
                            !vm.isSelectingReferent
                val showTestHistory = it.isEmpty() && vm.isInTestMode && vm.hasTestRunResult &&
                        !vm.isSelectingReferent
                binding.ibMenu.isVisible = it.isNotEmpty() || showTutorial || showTestHistory
                if (it.isNotEmpty()) {
                    binding.ibMenu.setIconResource(R.drawable.ic_menu_24px)
                    binding.ibMenu.setContentDescriptionAndTooltip(R.string.more.text)
                    val popup = if (it.size > 1) menuHelper.createBatchMenu(binding.ibMenu, it)
                    else menuHelper.createStandaloneMenu(binding.ibMenu, it.single())
                    binding.ibMenu.setOnTouchListener(popup.dragToOpenListener)
                    binding.ibMenu.setNoDoubleClickListener {
                        popup.show()
                    }
                } else if (showTutorial) {
                    binding.ibMenu.setOnTouchListener(null)
                    binding.ibMenu.setIconResource(R.drawable.ic_baseline_help_outline_24)
                    binding.ibMenu.setContentDescriptionAndTooltip(R.string.tutorial.str)
                    binding.ibMenu.setNoDoubleClickListener {
                        RuleTutorialDialog.show(requireContext(), childFragmentManager)
                    }
                } else if (showTestHistory) {
                    showTestHistoryEntry()
                }
            }
        }
        observePrompt(vm.showTaskRepeatedPrompt, R.string.prompt_repeated_task)
        observeDialog(vm.showTitleRepeatedPrompt) { title ->
            requireContext().makeSimplePromptDialog(
                msg = R.string.prompt_task_title_repeated.formatSpans(title.bold())
            ).setPositiveButton(R.string.ignore_and_continue) { _, _ ->
                vm.ignoreRepeatedTitle = true
                binding.ibCheck.performClick()
            }.setNegativeButton(R.string.rename) { _, _ ->
                binding.tvTitle.performClick()
            }.show().also {
                it.getButton(DialogInterface.BUTTON_POSITIVE).setTextColor(ColorScheme.colorError)
            }
        }
        observeConfirmation(vm.showSplitConfirmation, R.string.prompt_split_container_flow) {
            vm.doSplit()
            dismiss()
        }
        observeConfirmation(vm.showMergeConfirmation, R.string.prompt_merge_applets) {
            vm.mergeSelectedApplets()
        }
        observeDangerousConfirmation(
            vm.showQuitConfirmation,
            R.string.prompt_discard_flow_changes,
            R.string.do_not_save
        ) {
            dismiss()
        }
        observeDangerousConfirmation(
            vm.showClearSnapshotsConfirmation,
            R.string.prompt_clear_snapshots,
            R.string.clear_all
        ) {
            LocalTaskManager.clearSnapshots(vm.task)
            gvm.onSnapshotsCleared.value = true
        }
        observeTransient(gvm.onSnapshotsCleared) {
            dismiss()
        }
        observeTransient(gvm.onReferentSelected) {
            if (vm.isSelectingReferent) dismiss()
        }
        val behavior = (binding.fabAction.layoutParams as CoordinatorLayout.LayoutParams).behavior
                as HideBottomViewOnScrollBehavior
        observe(vm.isFabVisible) { show ->
            binding.root.beginAutoTransition(binding.fabAction, MaterialFadeThrough())
            if (show) behavior.slideUp(binding.fabAction, true)
            binding.fabAction.isVisible = show
            if (show) {
                binding.fabAction.doOnPreDraw {
                    binding.rvTaskEditor.updatePadding(bottom = it.height + 16.dp)
                }
            }
        }
        observeTransient(vm.onAppletLongClicked) {
            if (!vm.isReadyOnly && !vm.isInMultiSelectionMode) {
                vm.toggleMultiSelection(it)
                binding.appBar.setExpanded(true)
            }
        }
        observeNotNull(gvm.currentSnapshotIndex) {
            if (!vm.isInTrackMode && !vm.isInTestMode) return@observeNotNull
            val snapshot = gvm.allSnapshots.require()[it]
            if (gvm.currentSnapshot !== snapshot) {
                gvm.currentSnapshot = snapshot
            }
            if (vm.isInTrackMode) {
                binding.tvHeaderTitle.text = R.string.format_task_snapshots.format(
                    it + 1, gvm.allSnapshots.require().size
                )
                binding.tvHeaderDesc.text = R.string.format_task_snapshot_info_1.formatAsHtml(
                    snapshot.startTimestamp.formatTime(),
                    if (snapshot.isRunning) "-" else snapshot.endTimestamp.formatTime(),
                    if (snapshot.isRunning) R.string.running.str
                    else if (snapshot.isSuccessful) R.string.succeeded.str
                    else R.string.failed.str,
                    if (snapshot.isRunning) "-"
                    else formatMinSecMills(snapshot.endTimestamp - snapshot.startTimestamp)
                )
            }
            adapter.notifyItemRangeChanged(0, adapter.currentList.size)
        }
        doOnEventReceived<Applet>(AppletOption.EVENT_TOGGLE_RELATION) {
            if (!adapter.currentList.contains(it)) return@doOnEventReceived
            if (vm.isMultiSelected(it)) {
                vm.toggleMultiSelection(it)
            } else {
                if (it is Action && Preferences.showToggleRelationTip) {
                    PreferenceHelpDialog().init(
                        R.string.tip,
                        R.string.tip_applet_relation
                    ) { noMore ->
                        Preferences.showToggleRelationTip = !noMore
                    }.show(childFragmentManager)
                }
                it.toggleRelation()
                vm.onAppletChanged.value = it
            }
        }
        if (vm.isInTestMode) {
            observe(mainViewModel.isServiceRunning) { updateTestHeader() }
            observe(mainViewModel.isServiceBinding) { updateTestHeader() }
            observe(mainViewModel.operatingMode) { updateTestHeader() }
            // 1.4.7 vb/p0：悬浮助手（即时运行）的开始/结束事件驱动测试页 FAB 状态。
            // 测试页切到后台（悬浮助手盖在桌面上）时 Lifecycle 不活跃，故用 observeForever。
            val eventObserver = Observer<Pair<String, Any>?> {
                if (it == null || it.second != vm.task.checksum) return@Observer
                when (it.first) {
                    TaskAssistantOverlay.EVENT_INSTANT_RUN_STARTED -> {
                        vm.isTestRunning = true
                        updateTestFab()
                    }

                    TaskAssistantOverlay.EVENT_INSTANT_RUN_END -> {
                        vm.isTestRunning = false
                        vm.hasTestRunResult = true
                        updateTestFab()
                        showTestHistoryEntry()
                        refreshTestResultSnapshot()
                    }
                }
            }
            EventCenter.observeForever(eventObserver)
            vm.addCloseable { EventCenter.removeObserver(eventObserver) }
        }
        if (vm.isSelectingReferent) return
        doOnEventReceived<Pair<String, Applet>>(AppletOption.EVENT_NAVIGATE_REFERENCE) {
            val applet = it.second
            if (!adapter.currentList.contains(applet)) return@doOnEventReceived

            if (vm.isMultiSelected(applet)) {
                vm.toggleMultiSelection(applet)
                return@doOnEventReceived
            }
            val referent = it.first
            val option = factory.requireOption(applet)
            val whichArg = applet.whichReference(referent)
            val arg = option.arguments[whichArg]
            FlowEditorDialog().init(vm.task, gvm.root, true, gvm)
                .setArgumentToSelect(applet, arg, referent)
                .doOnArgumentSelected { newReferent ->
                    gvm.referenceEditor.setReference(applet, whichArg, newReferent)
                    vm.clearStaticErrorIfNeeded(applet, StaticError.PROMPT_RESET_REFERENCE)
                    gvm.referenceEditor.getReferenceChangedApplets().forEach { changed ->
                        vm.onAppletChanged.value = changed
                    }
                    gvm.referenceEditor.reset()
                }.show(childFragmentManager)
        }
        doOnEventReceived<Applet>(AppletOption.EVENT_EDIT_VALUE) {
            if (!adapter.currentList.contains(it)) return@doOnEventReceived
            if (vm.isMultiSelected(it)) {
                vm.toggleMultiSelection(it)
            } else {
                menuHelper.triggerMenuItem(null, it, R.id.item_edit)
            }
        }
    }

    override fun onBackPressed(): Boolean {
        if (vm.isInMultiSelectionMode) {
            vm.clearSelections()
        } else if (vm.isRoot && !vm.isReadyOnly && vm.calculateChecksum() != vm.task.checksum) {
            vm.showQuitConfirmation.value = true
        } else {
            dismiss()
        }
        return true
    }

    fun setFlowToNavigate(dest: Long?): FlowEditorDialog {
        if (dest != null) {
            doWhenCreated {
                vm.flowToNavigate = dest
            }
        }
        return this
    }

    fun setArgumentToSelect(anchor: Applet, ref: ArgumentDescriptor, referent: String?) =
        doWhenCreated {
            vm.referentAnchor = anchor
            vm.referentDescriptor = ref
            vm.isReadyOnly = true
            if (referent != null) {
                gvm.selectReferentsWithName(anchor, referent)
            }
            vm.addCloseable {
                gvm.clearReferentSelections()
            }
        }

    fun doOnArgumentSelected(block: (String) -> Unit) = doWhenCreated {
        vm.doOnArgSelected = block
    }

    fun doOnResult(block: (Boolean, Flow) -> Unit) = doWhenCreated {
        vm.onFlowCompleted = block
    }

    fun doOnTaskEdited(block: () -> Unit) = doWhenCreated {
        vm.onTaskCompleted = block
    }

    fun doSplit(block: () -> Unit) = doWhenCreated {
        vm.doSplit = block
    }

    fun setTrackMode() = doWhenCreated {
        vm.isInTrackMode = true
        if (!gvm.allSnapshots.isNull()) return@doWhenCreated
        lifecycleScope.launch(Dispatchers.Default) {
            // 1.3.2: order the run history by how far the run went, descending.
            gvm.allSnapshots.postValue(
                LocalTaskManager.getAllSnapshots(vm.task)
                    .sortedWith(TaskSnapshot.BY_FURTHEST_RUN)
                    .toTypedArray()
            )
            gvm.currentSnapshotIndex.postValue(0)
        }
    }

    /**
     * 1.4.0: 测试规则模式 —— 临时任务只运行不保存。
     */
    fun setTestMode() = doWhenCreated {
        vm.isInTestMode = true
    }

    /**
     * 1.4.7 `vb/p0.A`: 测试页头部显示服务状态（运行中 / 正在启动 / 未启动）。
     */
    private fun updateTestHeader() {
        val modeName = mainViewModel.operatingMode.value?.name ?: ""
        binding.tvHeaderDesc.text = when {
            mainViewModel.isServiceRunning.isTrue ->
                R.string.format_service_started.str.format(modeName)

            mainViewModel.isServiceBinding.isTrue ->
                R.string.format_service_connecting.str.format(modeName)

            else -> R.string.format_service_not_started.str.format(modeName)
        }
    }

    private fun updateTestFab() {
        binding.fabAction.setText(if (vm.isTestRunning) R.string.stop else R.string.run_test)
        binding.fabAction.setIconResource(
            if (vm.isTestRunning) R.drawable.ic_baseline_stop_24
            else R.drawable.ic_baseline_play_arrow_24
        )
    }

    /**
     * 1.4.7 `vb/o0` state 2 (has result): the header menu turns into a run-history entry
     * (history icon, tag `snapshots`) which opens the snapshot selector.
     */
    private fun showTestHistoryEntry() {
        if (!vm.isInTestMode || vm.isSelectingReferent || vm.selections.isNotEmpty()) return
        binding.ibMenu.setOnTouchListener(null)
        binding.ibMenu.isVisible = true
        binding.ibMenu.setIconResource(R.drawable.baseline_history_24)
        binding.ibMenu.setContentDescriptionAndTooltip(R.string.snapshots.text)
        binding.ibMenu.setNoDoubleClickListener { openTestRunHistory() }
    }

    private fun openTestRunHistory() {
        if (!gvm.allSnapshots.isNull()) {
            TaskSnapshotSelectorDialog().show(childFragmentManager)
            return
        }
        lifecycleScope.launch(Dispatchers.Default) {
            val snapshots = LocalTaskManager.getAllSnapshots(vm.task)
                .sortedWith(TaskSnapshot.BY_FURTHEST_RUN)
            gvm.allSnapshots.postValue(snapshots.toTypedArray())
            gvm.currentSnapshotIndex.postValue(0)
            launch(Dispatchers.Main) {
                if (view != null) TaskSnapshotSelectorDialog().show(childFragmentManager)
            }
        }
    }

    /**
     * 1.4.7 `vb/o0.c(snapshot)`: show the just finished run's result in place, i.e. mark each
     * rule with its execution result (the same rendering as the run-history page).
     */
    private fun refreshTestResultSnapshot() {
        lifecycleScope.launch(Dispatchers.Default) {
            val snapshots = LocalTaskManager.getAllSnapshots(vm.task)
                .sortedWith(TaskSnapshot.BY_FURTHEST_RUN)
                .toTypedArray()
            launch(Dispatchers.Main) {
                if (view == null) return@launch
                gvm.allSnapshots.value = snapshots
                if (snapshots.isEmpty()) return@launch
                gvm.currentSnapshot = snapshots[0]
                gvm.currentSnapshotIndex.value = 0
                adapter.notifyItemRangeChanged(0, adapter.currentList.size)
            }
        }
    }

    private fun onTestFabClicked() {
        val task = vm.task
        if (vm.isTestRunning) {
            currentService.stopOneshotTask(task)
            return
        }
        if (!serviceController.isServiceRunning) {
            toast(R.string.service_not_started)
            return
        }
        task.flow = vm.flow as RootFlow
        task.metadata.checksum = vm.calculateChecksum()
        // Shizuku 模式下服务端按 checksum 查找任务，需先登记
        LocalTaskManager.addOneshotTaskIfAbsent(task)
        vm.isTestRunning = true
        updateTestFab()
        val callback = object : ITaskCompletionCallback.Stub() {
            override fun onTaskCompleted(isSuccessful: Boolean) {
                Handler(Looper.getMainLooper()).post {
                    vm.isTestRunning = false
                    vm.hasTestRunResult = true
                    if (view != null) {
                        updateTestFab()
                        showTestHistoryEntry()
                        refreshTestResultSnapshot()
                    }
                    toast(
                        R.string.format_task_finished.format(
                            (if (isSuccessful) R.string.succeeded else R.string.failed).str
                        )
                    )
                }
            }
        }
        runCatching { currentService.scheduleOneshotTask(task, callback) }.onFailure {
            vm.isTestRunning = false
            updateTestFab()
            toast(R.string.service_not_started)
        }
    }

    fun setStaticError(error: StaticError?) = doWhenCreated {
        if (error != null) {
            // The victim may be nested below the flow shown here, and this dialog may work on a
            // clone of the task's root flow, so locate the corresponding applet by hierarchy path.
            val victim = vm.flow.findChildByHierarchy(
                error.victim.hierarchyInAncestor(vm.flow)
            )
            vm.staticError = StaticError(victim, error.code, error.arg)
        }
    }

    fun initBase(task: XTask, readonly: Boolean) = doWhenCreated {
        vm.global = viewModels<GlobalFlowEditorViewModel>().value
        if (task.flow == null) {
            task.flow = vm.generateDefaultFlow(task.metadata.taskType)
        }
        vm.task = task
        vm.isReadyOnly = readonly
        vm.initFlow(task.requireFlow())
        gvm.root = vm.flow as RootFlow
    }

    fun init(
        task: XTask,
        flow: Flow,
        readonly: Boolean,
        gvm: GlobalFlowEditorViewModel
    ): FlowEditorDialog = doWhenCreated {
        vm.task = task
        vm.global = gvm
        vm.isReadyOnly = readonly
        vm.initFlow(flow)
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        if (!confirmed && !vm.isReadyOnly && !vm.isRoot) {
            vm.onFlowCompleted(true, gvm.unmodifiedRoots.getValue(vm.flow))
        }
    }
}