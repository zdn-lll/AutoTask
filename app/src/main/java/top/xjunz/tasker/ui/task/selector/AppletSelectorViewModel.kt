/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker.ui.task.selector

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import top.xjunz.tasker.R
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.ControlFlow
import top.xjunz.tasker.engine.applet.base.Flow
import top.xjunz.tasker.engine.applet.base.ScopeFlow
import top.xjunz.tasker.engine.applet.util.controlFlow
import top.xjunz.tasker.engine.applet.util.isContainer
import top.xjunz.tasker.ktx.eq
import top.xjunz.tasker.ktx.format
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.ktx.toast
import top.xjunz.tasker.service.a11yAutomatorService
import top.xjunz.tasker.task.applet.flow.PhantomFlow
import top.xjunz.tasker.task.applet.option.AppletOption
import top.xjunz.tasker.task.applet.option.AppletOptionFactory
import top.xjunz.tasker.task.editor.AppletReferenceEditor
import top.xjunz.tasker.ui.task.editor.FlowViewModel
import top.xjunz.tasker.ui.task.showcase.TaskCreatorDialog
import java.util.Collections

/**
 * @author xjunz 2022/10/22
 */
class AppletSelectorViewModel(states: SavedStateHandle) : FlowViewModel(states) {

    private val factory = AppletOptionFactory

    var animateItems = true

    var title: CharSequence? = null

    private var isScoped = false

    lateinit var onCompletion: (List<Applet>) -> Unit

    lateinit var registryOptions: Array<AppletOption>

    val selectedFlowRegistry: LiveData<Int> = MutableLiveData()

    val showClearConfirmation = MutableLiveData<Boolean>()

    val options = mutableListOf<AppletOption>()

    val onAppletAdded = MutableLiveData<Int>()

    val requestAppendOption = MutableLiveData<Pair<AppletOption, Int>>()

    var isSubstitutionMode = false

    /**
     * The nearest non-container parent of this applet, may be itself.
     */
    private val Applet.scopeFlow: Flow
        get() {
            if (this is Flow && !isContainer) return this
            return requireParent().scopeFlow
        }

    fun setScope(origin: Flow) {
        val scope = origin.scopeFlow
        // Find its control flow, we need its control flow's option title to be shown
        val controlFlow = if (scope is ControlFlow) scope else scope.controlFlow
        checkNotNull(controlFlow) {
            "ControlFlow not found!"
        }
        title = factory.requireOption(controlFlow).rawTitle
        if (scope is ScopeFlow<*>) {
            isScoped = true
            val option = factory.requireOption(scope)
            val registryId = if (option.scopeRegistryId != -1) {
                option.scopeRegistryId
            } else {
                scope.appletId
            }
            registryOptions = arrayOf(factory.requireRegistryOption(registryId))
        } else {
            isScoped = false
            registryOptions = factory.flowRegistry.getRegistryOptions(controlFlow)
            val initialSelection = registryOptions.indexOfFirst {
                it.appletId == origin.registryId
            }
            if (initialSelection >= 0) {
                selectFlowRegistry(initialSelection)
            }
        }
    }

    var searchQuery: String = ""

    private var allOptions: List<AppletOption> = emptyList()

    fun selectFlowRegistry(index: Int) {
        if (selectedFlowRegistry eq index) return
        allOptions = factory.requireRegistryById(registryOptions[index].appletId).categorizedOptions
        fillFilteredOptions()
        (selectedFlowRegistry as MutableLiveData).value = index
    }

    private val hanToLatin: Any? by lazy {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            runCatching { android.icu.text.Transliterator.getInstance("Han-Latin; Latin-ASCII") }
                .getOrNull()
        } else null
    }

    /**
     * Matches a rule title against [query]: case-insensitive substring of the title, or the
     * pinyin (full or initials) of the title (AutoTask 1.4.7, API 29+ via ICU transliterator).
     */
    private fun titleMatches(title: String, query: String): Boolean {
        if (title.contains(query, ignoreCase = true)) return true
        if (query.isEmpty() || query.any { it.code > 0x7F }) return false
        val tl = hanToLatin as? android.icu.text.Transliterator ?: return false
        val latin = runCatching { tl.transliterate(title) }.getOrNull() ?: return false
        val tokens = latin.split(Regex("[^A-Za-z]+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return false
        val initials = buildString { tokens.forEach { append(it[0].lowercaseChar()) } }
        if (initials.contains(query, ignoreCase = true)) return true
        return tokens.joinToString(separator = "").contains(query, ignoreCase = true)
    }

    /**
     * Fills [options] with [allOptions], applying the current search query (case-insensitive
     * substring match on the option title, AutoTask 1.4.6/1.4.7). Category headers are kept
     * only when at least one of their options matches.
     */
    private fun fillFilteredOptions() {
        options.clear()
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            options.addAll(allOptions)
            return
        }
        var pendingHeader: AppletOption? = null
        for (option in allOptions) {
            if (!option.isValid) {
                pendingHeader = option
                continue
            }
            val title = option.loadUnspannedTitle(null)?.toString() ?: continue
            if (titleMatches(title, query)) {
                pendingHeader?.let { options.add(it) }
                pendingHeader = null
                options.add(option)
            }
        }
    }

    fun updateSearchQuery(query: String) {
        if (searchQuery == query) return
        searchQuery = query
        fillFilteredOptions()
    }

    private fun appendApplet(applet: Applet): Boolean {
        val flowOption = factory.requireRegistryOption(applet.registryId)
        val last = flow.lastOrNull()
        if (last !is Flow || (flowOption.appletId != last.appletId)) {
            val newFlow = flowOption.yield() as Flow
            if (newFlow !is PhantomFlow) {
                if (!flow.addSafely(newFlow)) return false
                if (!newFlow.addSafely(applet)) return false
            } else {
                if (!flow.addSafely(applet)) return false
            }
        } else {
            if (!last.addSafely(applet)) return false
            // Divider changed
            onAppletChanged.value = last.getOrNull(last.lastIndex - 1)
        }
        notifyFlowChanged()
        return true
    }

    fun acceptAppletsFromAutoClick(applets: List<Applet>) {
        val containsUiObject = factory.uiObjectFlowRegistry.containsUiObject.yield() as Flow
        val editor = AppletReferenceEditor(false)
        editor.setReference(containsUiObject, 0, R.string.current_window.str)
        editor.setReferent(containsUiObject, 0, R.string.matched_ui_object.str)
        if (flow.isEmpty()) {
            val comp = a11yAutomatorService.a11yEventDispatcher.getCurrentComponentInfo()
            val isCertainApp = factory.applicationRegistry.isCertainApp.yield(1 to comp.packageName)
            editor.setReference(isCertainApp, 0, R.string.current_top_app.str)
            flow.add(isCertainApp)
            comp.getComponentName()?.flattenToShortString()?.let {
                val inActivityCollection =
                    factory.applicationRegistry.activityCollection.yield(
                        1 to Collections.singleton(it)
                    )
                editor.setReference(inActivityCollection, 0, R.string.current_top_app.str)
                flow.add(inActivityCollection)
            }
        } else {
            containsUiObject.relation = Applet.REL_OR
        }
        containsUiObject.addAll(applets)
        flow.add(containsUiObject)
        notifyFlowChanged()
    }

    fun acceptApplets(applets: List<Applet>) {
        val flowOption = factory.requireRegistryOption(applets.first().registryId)

        if (!flow.addSafely(flowOption.yield() as Flow)) return
        var count = 0
        for (it in applets) {
            if (!appendApplet(it)) continue
            count++
        }
        toast(R.string.options_from_inspector_added.format(count))
        notifyFlowChanged()
    }

    fun clearAllCandidates() {
        flow.clear()
        notifyFlowChanged()
    }

    fun complete() {
        if (flow.isEmpty()) {
            toast(R.string.no_rule_added)
        } else {
            onCompletion.invoke(mergeCandidates())
        }
    }

    private fun mergeCandidates(): List<Applet> {
        val ret = mutableListOf<Applet>()
        flow.forEach {
            if (isScoped && it is Flow) ret.addAll(it) else ret.add(it)
        }
        return ret
    }

    override fun flatmapFlow(): List<Applet> {
        val ret = ArrayList<Applet>()
        flow.forEachIndexed { index, child ->
            child.index = index
            child.parent = this.flow
            ret.add(child)
            if (child is Flow && !isCollapsed(child))
                child.forEachIndexed { i, applet ->
                    applet.index = i
                    applet.parent = child
                    ret.add(applet)
                }
        }
        ret.trimToSize()
        return ret
    }

    private fun Flow.addSafely(applet: Applet): Boolean {
        return addAllSafely(Collections.singleton(applet))
    }

    private fun Flow.addAllSafely(applets: Collection<Applet>): Boolean {
        if (size + applets.size <= maxSize) {
            addAll(applets)
            return true
        }
        toast(R.string.error_over_max_applet_size)
        return false
    }

    override fun onCleared() {
        super.onCleared()
        TaskCreatorDialog.REQUESTED_QUICK_TASK_CREATOR = -1
    }

    fun notifyOptionClicked(applet: Applet, index: Int) {
        // 1.3.1: 替换为也支持多条规则（substitutionMode 不再只保留第一条）
        if (appendApplet(applet)) {
            onAppletAdded.value = index
        }
    }
}