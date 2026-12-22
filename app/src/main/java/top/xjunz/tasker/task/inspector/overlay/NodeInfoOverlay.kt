/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.inspector.overlay

import android.annotation.SuppressLint
import android.graphics.Rect
import android.view.WindowManager
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import top.xjunz.tasker.R
import top.xjunz.tasker.databinding.ItemNodeInfoBinding
import top.xjunz.tasker.databinding.OverlayNodeInfoBinding
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.ktx.*
import top.xjunz.tasker.task.applet.flow.OptimizeSearchPerformance
import top.xjunz.tasker.task.applet.option.AppletOption
import top.xjunz.tasker.task.applet.option.AppletOptionFactory
import top.xjunz.tasker.task.applet.util.UiObjectLocator
import top.xjunz.tasker.task.applet.value.Distance
import top.xjunz.tasker.task.inspector.FloatingInspector
import top.xjunz.tasker.ui.base.inlineAdapter
import top.xjunz.tasker.ui.main.EventCenter
import top.xjunz.tasker.util.ClickListenerUtil.setNoDoubleClickListener
import java.util.*

/**
 * @author xjunz 2022/10/18
 */
class NodeInfoOverlay(inspector: FloatingInspector) :
    FloatingInspectorOverlay<OverlayNodeInfoBinding>(inspector) {

    private val uncheckedApplets = mutableSetOf<Applet>()

    private val uiObjectRegistry get() = AppletOptionFactory.uiObjectRegistry

    private val allApplets = mutableListOf<Applet>()

    private var checkedApplets = emptyList<Applet>()

    override fun modifyLayoutParams(base: WindowManager.LayoutParams) {
        super.modifyLayoutParams(base)
        base.width = WindowManager.LayoutParams.MATCH_PARENT
        base.height = WindowManager.LayoutParams.MATCH_PARENT
    }

    private val adapter: RecyclerView.Adapter<*> by lazy {
        inlineAdapter(allApplets, ItemNodeInfoBinding::class.java, {
            binding.root.setNoDoubleClickListener {
                val option = allApplets[adapterPosition]
                if (uncheckedApplets.contains(option)) {
                    uncheckedApplets.remove(option)
                } else {
                    uncheckedApplets.add(option)
                }
                adapter.notifyItemChanged(adapterPosition, true)
            }
        }) { b, _, applet ->
            val option = AppletOptionFactory.requireOption(applet)
            b.tvAttrName.text = option.loadSpannedTitle(applet)
            b.tvAttrValue.text = option.describe(applet)
            b.tvAttrValue.isVisible = !b.tvAttrValue.text.isNullOrEmpty()
            b.checkbox.isChecked = !uncheckedApplets.contains(applet)
        }
    }

    /**
     * 1.4.0: collects more candidate criteria for the highlighted node (1.4.7
     * `NodeInfoOverlay.collectApplets`): UI object criteria, root indexes, hierarchy info and
     * position (bounds).
     */
    private fun collectApplets() {
        collectProperties()
        collectIndexes()
        collectHierarchyInfo()
        collectMatrixInfo()
    }

    private fun collectProperties() {
        val node = vm.highlightNode.require().source
        // 1.4.0: suggest the "optimize search performance" rule unless the node lives in a
        // web view or its id ends with "/arg".
        val viewId = node.viewIdResourceName
        val notArg = viewId == null || viewId.substringAfterLast('/') != "arg"
        var inWebView = false
        var ancestor = node.parent
        while (ancestor != null) {
            if (ancestor.className?.contains("Web") == true) {
                inWebView = true
                break
            }
            ancestor = ancestor.parent
        }
        if (!inWebView && notArg) {
            allApplets.add(uiObjectRegistry.optSearchPerformance.yield())
        }
        if (node.className != null)
            allApplets.add(uiObjectRegistry.isType.yieldWithFirstValue(node.className))

        if (node.viewIdResourceName != null)
            allApplets.add(uiObjectRegistry.withId.yieldWithFirstValue(node.viewIdResourceName))

        if (node.text != null)
            allApplets.add(uiObjectRegistry.textEquals.yieldWithFirstValue(node.text))

        if (node.contentDescription != null)
            allApplets.add(uiObjectRegistry.contentDesc.yieldWithFirstValue(node.contentDescription))

        if (node.isClickable)
            allApplets.add(uiObjectRegistry.isClickable.yield())

        if (node.isLongClickable)
            allApplets.add(uiObjectRegistry.isLongClickable.yield())

        if (!node.isEnabled)
            allApplets.add(uiObjectRegistry.isEnabled.yieldCriterion(true))

        if (node.isCheckable)
            allApplets.add(uiObjectRegistry.isCheckable.yield())

        if (node.isChecked || node.isCheckable)
            allApplets.add(uiObjectRegistry.isChecked.yield())

        if (node.isEditable)
            allApplets.add(uiObjectRegistry.isEditable.yield())

        allApplets.add(uiObjectRegistry.isSelected.yieldCriterion(!node.isSelected))
        if (!node.isSelected)
            uncheckedApplets.add(allApplets.last())

        allApplets.add(uiObjectRegistry.isScrollable.yieldCriterion(!node.isScrollable))
        if (!node.isScrollable) {
            uncheckedApplets.add(allApplets.last())
        }

        allApplets.add(
            uiObjectRegistry.childCount.yieldWithFirstValue(
                listOf(node.childCount, node.childCount)
            )
        )
        uncheckedApplets.add(allApplets.last())
    }

    /**
     * 1.4.7 `collectIndexes`: adds the root index path criterion (`1-2-3`). It is inserted at
     * the front (after the optimize-search option when present).
     */
    private fun collectIndexes() {
        val node = vm.highlightNode.require().source
        val path = UiObjectLocator.pathOf(node) ?: return
        val applet = uiObjectRegistry.indexesInRoot.yieldWithFirstValue(path.joinToString("-"))
        val index = if (allApplets.firstOrNull() is OptimizeSearchPerformance) 1 else 0
        allApplets.add(index, applet)
    }

    /**
     * 1.4.7 `collectHierarchyInfo`: adds the 1-based index in parent and the depth in root.
     */
    private fun collectHierarchyInfo() {
        val node = vm.highlightNode.require().source
        val indexInParent = UiObjectLocator.indexInParentOf(node)
        if (indexInParent > 0) {
            val applet = uiObjectRegistry.indexInParent.yieldWithFirstValue(indexInParent)
            allApplets.add(applet)
            uncheckedApplets.add(applet)
        }
        val depth = UiObjectLocator.depthInRoot(node)
        if (depth >= 0) {
            val applet = uiObjectRegistry.depthInRoot.yieldWithFirstValue(depth)
            allApplets.add(applet)
            uncheckedApplets.add(applet)
        }
    }

    /**
     * 1.4.7 `collectMatrixInfo`: adds the bounds (width, height, left, right, top, bottom)
     * criteria filled with the current geometry.
     */
    private fun collectMatrixInfo() {
        val node = vm.highlightNode.require().source
        val rect = Rect()
        node.getBoundsInScreen(rect)
        addBounds(uiObjectRegistry.width, Distance.SCOPE_NONE, rect.width())
        addBounds(uiObjectRegistry.height, Distance.SCOPE_NONE, rect.height())
        addBounds(uiObjectRegistry.left, Distance.SCOPE_SCREEN, rect.left)
        addBounds(uiObjectRegistry.right, Distance.SCOPE_SCREEN, rect.right)
        addBounds(uiObjectRegistry.top, Distance.SCOPE_SCREEN, rect.top)
        addBounds(uiObjectRegistry.bottom, Distance.SCOPE_SCREEN, rect.bottom)
    }

    private fun addBounds(option: AppletOption, scope: Int, value: Int) {
        val px = value.toFloat()
        val applet = option.yieldWithFirstValue(
            Distance(scope, Distance.UNIT_PX, px, px).compose()
        )
        allApplets.add(applet)
        uncheckedApplets.add(applet)
    }

    @SuppressLint("NotifyDataSetChanged")
    override fun onOverlayInflated() {
        super.onOverlayInflated()
        binding.btnCancel.setOnClickListener {
            vm.showNodeInfo.value = false
        }
        binding.btnComplete.setNoDoubleClickListener {
            checkedApplets = allApplets - uncheckedApplets
            vm.isCollapsed.value = true
            vm.showNodeInfo.value = false
            EventCenter.routeEvent(
                FloatingInspector.EVENT_NODE_INFO_SELECTED, ArrayList(checkedApplets)
            )
            checkedApplets = emptyList()
        }
        binding.container.background = context.createMaterialShapeDrawable()
        inspector.observe(vm.showNodeInfo) {
            if (!it) {
                animateHide()
                allApplets.clear()
                uncheckedApplets.clear()
            } else if (vm.highlightNode.isNull()) {
                vm.makeToast(R.string.no_node_selected)
            } else {
                binding.tvTitle.text =
                    R.string.format_current.format(vm.currentMode.require().label)
                collectApplets()
                animateShow()
                if (binding.rvInfo.adapter == null) {
                    binding.rvInfo.adapter = adapter
                } else {
                    adapter.notifyDataSetChanged()
                    binding.rvInfo.scrollToPosition(0)
                }
            }
        }
    }

}