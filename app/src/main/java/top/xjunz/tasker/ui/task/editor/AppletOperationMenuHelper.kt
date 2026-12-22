/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker.ui.task.editor

import android.view.Gravity
import android.view.View
import androidx.appcompat.widget.PopupMenu
import androidx.fragment.app.FragmentManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import top.xjunz.tasker.Preferences
import top.xjunz.tasker.R
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.ControlFlow
import top.xjunz.tasker.engine.applet.base.Flow
import top.xjunz.tasker.engine.applet.base.RootFlow
import top.xjunz.tasker.engine.applet.base.StaticError
import top.xjunz.tasker.engine.applet.util.clone
import top.xjunz.tasker.engine.applet.util.isContainer
import top.xjunz.tasker.engine.applet.util.isDescendantOf
import top.xjunz.tasker.engine.applet.util.previous
import top.xjunz.tasker.engine.dto.AppletChecksum
import top.xjunz.tasker.engine.dto.AppletDTO.Serializer.toDTO
import top.xjunz.tasker.engine.task.XTask
import top.xjunz.tasker.ktx.configHeaderTitle
import top.xjunz.tasker.ktx.configInputType
import top.xjunz.tasker.ktx.format
import top.xjunz.tasker.ktx.formatAsHtml
import top.xjunz.tasker.ktx.indexOf
import top.xjunz.tasker.ktx.show
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.ktx.text
import top.xjunz.tasker.ktx.toast
import top.xjunz.tasker.task.applet.option.AppletOptionFactory
import top.xjunz.tasker.task.applet.value.VariantArgType
import top.xjunz.tasker.task.applet.flow.PreloadFlow
import top.xjunz.tasker.ui.common.PreferenceHelpDialog
import top.xjunz.tasker.ui.common.TextEditorDialog
import top.xjunz.tasker.ui.demo.DragToMoveDemo
import top.xjunz.tasker.ui.demo.LongClickToSelectDemo
import top.xjunz.tasker.ui.demo.SwipeToRemoveDemo
import top.xjunz.tasker.ui.task.selector.AppletOptionClickHandler
import top.xjunz.tasker.ui.task.selector.AppletSelectorDialog
import top.xjunz.tasker.ui.widget.PopupListMenu
import java.util.Collections

/**
 * @author xjunz 2022/11/08
 */
class AppletOperationMenuHelper(
    private val viewModel: FlowEditorViewModel,
    private val fm: FragmentManager
) {

    private val factory = AppletOptionFactory

    private val optionOnClickListener by lazy {
        AppletOptionClickHandler(fm)
    }

    fun createBatchMenu(anchor: View, applets: List<Applet>): PopupMenu {
        val popup = PopupListMenu(anchor.context, anchor, Gravity.END)
        popup.inflate(R.menu.applet_batch_operation)
        if (applets.size < 2) {
            popup.menu.removeItem(R.id.item_merge)
        }
        popup.setOnMenuItemClickListener {
            return@setOnMenuItemClickListener onBatchMenuItemClick(applets, it.itemId, it.title)
        }
        return popup
    }

    fun createStandaloneMenu(anchor: View, applet: Applet): PopupMenu {
        val popup = PopupListMenu(
            anchor.context, anchor, Gravity.END, 0, R.style.FlowEditorPopupMenuStyle
        )
        val menu = popup.menu
        val parent = applet.requireParent()
        popup.inflate(R.menu.applet_operation)
        if (parent.minSize > 0) {
            if (applet.isEnabled && parent.count { it.isEnabled } <= parent.minSize + 1) {
                menu.removeItem(R.id.item_toggle_ability)
            }
        }
        // Not container
        if (!applet.isContainer) {
            menu.removeItem(R.id.item_split)
        }
        // Not invertible
        if (!applet.isInvertible) {
            menu.removeItem(R.id.item_invert)
        }
        val option = factory.requireOption(applet)
        // Not editable
        if (option.arguments.isEmpty()) {
            menu.removeItem(R.id.item_edit)
        }
        // Not removable
        if (applet.requiredIndex != -1) {
            menu.removeItem(R.id.item_replace_with)
            menu.removeItem(R.id.item_remove)
            menu.removeItem(R.id.item_move)
            // Disabled item is regarded as removed, so remove ability toggle
            menu.removeItem(R.id.item_toggle_ability)
        }
        // Not movable
        if (applet is ControlFlow || applet.parent?.size == 1) {
            menu.removeItem(R.id.item_move)
        }
        // Not child addable
        if (applet !is Flow || applet.size == applet.maxSize) {
            menu.removeItem(R.id.item_add_inside)
        }
        // No condition to toggle when the rule has no previous sibling or is a control flow,
        // as the relation text is not shown for them.
        if (applet.index == 0 || applet is ControlFlow || applet.previous is PreloadFlow) {
            menu.removeItem(R.id.item_toggle_condition)
        }
        if (!Preferences.showDragToMoveTip) {
            menu.removeItem(R.id.item_move)
        }
        if (!Preferences.showSwipeToRemoveTip) {
            menu.removeItem(R.id.item_remove)
        }
        if (!Preferences.showLongClickToSelectTip) {
            menu.removeItem(R.id.item_select)
        }
        if (applet !is Flow || applet.maxSize == 0) {
            // 1.4.7: group_more 里只剩「打开为新任务」不适用，测试规则对所有规则可用
            menu.removeItem(R.id.item_open_in_new)
        }
        if (applet is ControlFlow) {
            if (factory.flowRegistry.getPeerOptions(applet, true).isEmpty()) {
                menu.removeItem(R.id.item_add_before)
            }
            if (factory.flowRegistry.getPeerOptions(applet, false).isEmpty()) {
                menu.removeItem(R.id.item_add_after)
            }
        }
        if (parent.size == parent.maxSize) {
            menu.removeGroup(R.id.group_insertion)
        }
        if (applet.comment != null) {
            menu.findItem(R.id.item_add_comment).title = R.string.edit_comment.text
        }
        if (!applet.isEnabled) {
            menu.findItem(R.id.item_toggle_ability)?.title = R.string.enable.text
        }
        popup.setOnMenuItemClickListener {
            triggerMenuItem(anchor, applet, it.itemId, it.title)
        }
        return popup
    }

    private fun onBatchMenuItemClick(
        applets: Iterable<Applet>,
        id: Int,
        title: CharSequence?
    ): Boolean {
        when (id) {
            R.id.item_select_all -> viewModel.selectAllPeers()

            R.id.item_merge -> if (viewModel.selections.size < 2) {
                toast(R.string.error_merge_single_applet)
            } else {
                viewModel.showMergeConfirmation.value = true
            }

            R.id.item_enable, R.id.item_disable -> applets.forEach {
                if (it.requiredIndex != -1) return@forEach
                it.isEnabled = id == R.id.item_enable
                if (it is Flow) {
                    viewModel.notifyFlowAbilityChanged(it)
                } else {
                    viewModel.onAppletChanged.value = it
                }
            }

            R.id.item_invert -> applets.forEach {
                if (it.isInvertible) {
                    it.toggleInversion()
                    viewModel.onAppletChanged.value = it
                }
            }

            R.id.item_remove ->
                PreferenceHelpDialog().init(R.string.tip, R.string.tip_swipe_to_remove) {
                    Preferences.showSwipeToRemoveTip = !it
                }.setDemonstration {
                    SwipeToRemoveDemo(it)
                }.show(fm)

            R.id.item_add_comment -> {
                val defText = applets.map { it.comment }.distinct()
                TextEditorDialog().init(title, defText.singleOrNull()) { comment ->
                    applets.forEach {
                        if (comment.isEmpty()) it.comment = null else it.comment = comment
                        viewModel.onAppletChanged.value = it
                    }
                    return@init null
                }.setAllowEmptyInput().configEditText {
                    it.configInputType(String::class.java, true)
                    it.maxLines = 10
                }.show(fm)
            }

            R.id.item_execute_rules -> startRuleTest(applets.toList())

            R.id.item_copy -> viewModel.copyApplets(applets.toList())

            R.id.item_paste -> {
                val anchor = applets.lastOrNull() ?: return false
                viewModel.pasteApplets(anchor)
            }

            else -> return false
        }
        return true
    }

    /**
     * 1.4.0: 测试规则 —— 用选中的规则组一个临时单次任务，打开测试页直接运行。
     * 对齐 1.4.7 `vb/c` 的 item_execute_rules 与 `ea/t.a`（新 RootFlow + PreloadFlow + 选中规则）。
     */
    private fun startRuleTest(applets: List<Applet>) {
        if (applets.isEmpty()) return
        val root = factory.flowRegistry.rootFlow.yield() as RootFlow
        root.add(factory.flowRegistry.preloadFlow.yield())
        applets.forEach { root.add(it.clone(factory)) }
        val task = XTask()
        task.flow = root
        val metadata = XTask.Metadata(
            title = R.string.test_rules.str,
            taskType = XTask.TYPE_ONESHOT
        )
        metadata.checksum = AppletChecksum.calculateChecksum(root.toDTO(), metadata)
        task.metadata = metadata
        FlowEditorDialog().initBase(task, false).setTestMode().show(fm)
    }

    private fun showRuleInfo(anchor: View?, applet: Applet) {
        val context = anchor?.context ?: return
        val option = factory.requireOption(applet)
        val sb = StringBuilder()
        sb.append(R.string.rule_name.str).append('：').append(option.rawTitle ?: option.name ?: "")
        option.helpText?.let {
            sb.append('\n').append(R.string.rationale.str).append('：').append(it)
        }
        if (applet is Flow) {
            sb.append('\n').append(R.string.format_immediate_child_rule_count.format(applet.size))
        }
        if (option.arguments.isNotEmpty()) {
            sb.append('\n').append(R.string.rule_arguments.str).append('：')
            option.arguments.forEach { arg ->
                sb.append("\n  · ").append(arg.name).append("（").append(arg.valueType.simpleName)
                sb.append("，").append(
                    when {
                        arg.isReferenceOnly -> R.string.reference_only.str
                        arg.isValueOnly -> R.string.not_reference.str
                        else -> R.string.can_be_reference.str
                    }
                )
                sb.append("，").append(
                    if (arg.isOptional) R.string.optional.str else R.string.not_optional.str
                )
                if (arg.variantValueType == VariantArgType.TEXT_FORMAT) {
                    sb.append("，").append(R.string.is_var_ref_text.str)
                }
                sb.append('）')
            }
        }
        if (option.results.isNotEmpty()) {
            sb.append('\n').append(R.string.rule_results.str).append('：')
            option.results.forEach { sb.append("\n  · ").append(it.name) }
        }
        if (option.isShizukuOnly) {
            sb.append('\n').append(R.string.shizuku_only.formatAsHtml())
        }
        if (option.minApiLevel != -1) {
            sb.append('\n').append(R.string.format_min_api_level.format(option.minApiLevel))
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.rule_info)
            .setMessage(sb)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    fun triggerMenuItem(
        anchor: View?,
        applet: Applet,
        id: Int,
        title: CharSequence? = null,
    ): Boolean {
        if (id == 0) return false
        if (onBatchMenuItemClick(Collections.singleton(applet), id, title)) return true
        when (id) {
            R.id.item_open_in_new -> {
                val dialog = FlowEditorDialog().init(
                    viewModel.task,
                    applet as Flow,
                    viewModel.isReadyOnly,
                    viewModel.global
                ).doOnResult { cancelled, origin ->
                    if (applet.isEmpty() && applet.isContainer) {
                        // If all children in a container is removed, remove the container as well
                        applet.requireParent().remove(applet)
                        viewModel.updateChildrenIndexesIfNeeded(applet.requireParent())
                    } else {
                        if (cancelled) {
                            applet.clear()
                            applet.addAll(origin)
                        } else {
                            if (origin.isEmpty() && applet.isNotEmpty()) {
                                viewModel.clearStaticErrorIfNeeded(
                                    applet, StaticError.PROMPT_ADD_INSIDE
                                )
                                viewModel.onAppletChanged.value = applet
                            } else if (origin.size != applet.size) {
                                viewModel.onAppletChanged.value = applet
                            }
                        }
                    }
                    viewModel.notifyFlowChanged()
                }.doSplit {
                    viewModel.splitContainerFlow(applet)
                }
                if (viewModel.staticError?.victim?.isDescendantOf(applet) == true) {
                    dialog.setStaticError(viewModel.staticError)
                }
                if (viewModel.isSelectingReferent) {
                    dialog.doOnArgumentSelected(viewModel.doOnArgSelected)
                    dialog.setArgumentToSelect(
                        viewModel.referentAnchor, viewModel.referentDescriptor, null
                    )
                }
                if (viewModel.isInTrackMode) {
                    dialog.setTrackMode()
                }
                dialog.show(fm)
            }

            R.id.item_rule_info -> showRuleInfo(anchor, applet)

            R.id.item_split -> viewModel.splitContainerFlow(applet as Flow)
            R.id.item_edit -> optionOnClickListener.onClick(applet) {
                viewModel.onAppletChanged.value = applet
            }

            R.id.item_toggle_ability -> {
                applet.toggleAbility()
                if (applet is Flow) {
                    viewModel.notifyFlowAbilityChanged(applet)
                } else {
                    viewModel.onAppletChanged.value = applet
                }
            }

            R.id.item_toggle_condition -> {
                applet.toggleRelation()
                viewModel.onAppletChanged.value = applet
            }

            R.id.item_move -> PreferenceHelpDialog().init(R.string.tip, R.string.tip_drag_to_move) {
                Preferences.showDragToMoveTip = !it
            }.setDemonstration {
                DragToMoveDemo(it)
            }.show(fm)

            R.id.item_select -> PreferenceHelpDialog().init(
                R.string.tip, R.string.tip_long_click_to_select
            ) {
                Preferences.showLongClickToSelectTip = !it
            }.setDemonstration {
                LongClickToSelectDemo(it)
            }.show(fm)

            R.id.item_add_inside -> {
                val flow = applet as Flow
                if (flow.size == flow.maxSize) {
                    toast(R.string.format_error_reach_max_applet_size.format(flow.maxSize))
                    return true
                }
                AppletSelectorDialog().init(flow) {
                    viewModel.addInside(flow, it)
                }.show(fm)
            }

            R.id.item_replace_with ->
                AppletSelectorDialog().init(applet.requireParent(), true) {
                    viewModel.replaceWith(applet, it)
                }.setInitialSelectionRegistryId(applet.registryId).show(fm)

            R.id.item_add_before, R.id.item_add_after -> {
                val addBefore = id == R.id.item_add_before
                if (applet is ControlFlow) {
                    val popup = PopupMenu(
                        anchor!!.context, anchor, Gravity.END, 0, R.style.FlowEditorPopupMenuStyle
                    )
                    popup.menu.add(title)
                    val options = viewModel.factory.flowRegistry.getPeerOptions(applet, addBefore)
                    options.forEach {
                        popup.menu.add(it.rawTitle)
                    }
                    val listener = PopupMenu.OnMenuItemClickListener {
                        val index = popup.menu.indexOf(it) - 1
                        if (index >= 0) {
                            val yielded = options[index].yield()
                            if (addBefore) {
                                viewModel.addBefore(applet, Collections.singletonList(yielded))
                            } else {
                                viewModel.addAfter(applet, Collections.singletonList(yielded))
                            }
                        }
                        true
                    }
                    if (options.size == 1) {
                        listener.onMenuItemClick(popup.menu.getItem(1))
                    } else {
                        popup.setOnMenuItemClickListener(listener)
                        popup.show()
                        popup.configHeaderTitle()
                    }
                } else {
                    val flow = applet.requireParent()
                    if (flow.size == flow.maxSize) {
                        toast(R.string.format_error_reach_max_applet_size.format(flow.maxSize))
                        return true
                    }
                    AppletSelectorDialog().init(flow) { peers ->
                        if (addBefore) {
                            viewModel.addBefore(applet, peers)
                        } else {
                            viewModel.addAfter(applet, peers)
                        }
                    }.show(fm)
                }
            }
        }
        return true
    }
}