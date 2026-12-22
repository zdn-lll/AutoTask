/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.ui.task.selector.argument

import android.app.Activity
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Point
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import top.xjunz.shared.ktx.casted
import top.xjunz.tasker.R
import top.xjunz.tasker.databinding.DialogArgumentsEditorBinding
import top.xjunz.tasker.databinding.ItemArgumentEditorBinding
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.StaticError
import top.xjunz.tasker.ktx.configInputType
import top.xjunz.tasker.ktx.doWhenCreated
import top.xjunz.tasker.ktx.foreColored
import top.xjunz.tasker.ktx.format
import top.xjunz.tasker.ktx.italic
import top.xjunz.tasker.ktx.observeTransient
import top.xjunz.tasker.ktx.peekParentViewModel
import top.xjunz.tasker.ktx.setDrawableStart
import top.xjunz.tasker.ktx.setMaxLength
import top.xjunz.tasker.ktx.shake
import top.xjunz.tasker.ktx.show
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.ktx.text
import top.xjunz.tasker.ktx.toast
import top.xjunz.tasker.ktx.underlined
import top.xjunz.tasker.task.applet.action.AudioBridge
import top.xjunz.tasker.task.applet.action.PostNotificationAction
import top.xjunz.tasker.task.applet.option.registry.AppOpsActionRegistry
import top.xjunz.tasker.task.applet.criterion.BoundsCriterion
import top.xjunz.tasker.task.applet.option.AppletOption
import top.xjunz.tasker.task.applet.option.descriptor.ArgumentDescriptor
import top.xjunz.tasker.task.applet.option.descriptor.ValueDescriptor
import top.xjunz.tasker.task.applet.util.IntValueUtil
import top.xjunz.tasker.task.applet.value.LongDuration
import top.xjunz.tasker.task.applet.value.ScrollMetrics
import top.xjunz.tasker.task.applet.value.SwipeMetrics
import top.xjunz.tasker.task.applet.value.VariantArgType
import top.xjunz.tasker.task.gesture.SerializableInputEvent
import top.xjunz.tasker.task.storage.TaskStorage
import top.xjunz.tasker.task.inspector.FloatingInspector
import top.xjunz.tasker.task.inspector.InspectorMode
import top.xjunz.tasker.ui.base.BaseDialogFragment
import top.xjunz.tasker.ui.base.inlineAdapter
import top.xjunz.tasker.ui.common.TextEditorDialog
import top.xjunz.tasker.ui.main.EventCenter
import top.xjunz.tasker.ui.main.EventCenter.doOnEventRoutedWithValue
import top.xjunz.tasker.ui.task.editor.FlowEditorDialog
import top.xjunz.tasker.ui.task.editor.FlowEditorViewModel
import top.xjunz.tasker.ui.task.editor.VarargTextEditorDialog
import top.xjunz.tasker.ui.task.editor.VibrationPatternEditorDialog
import top.xjunz.tasker.ui.task.inspector.FloatingInspectorDialog
import top.xjunz.tasker.ui.task.showcase.TaskCreatorDialog
import top.xjunz.tasker.util.ClickListenerUtil.setNoDoubleClickListener
import top.xjunz.tasker.util.formatMinSecMills
import java.util.Collections

/**
 * @author xjunz 2022/11/22
 */
class ArgumentsEditorDialog : BaseDialogFragment<DialogArgumentsEditorBinding>() {

    override val isFullScreen: Boolean = false

    private class InnerViewModel : ViewModel() {

        lateinit var option: AppletOption

        lateinit var applet: Applet

        lateinit var doOnCompletion: () -> Unit

        val onItemChanged = MutableLiveData<ValueDescriptor>()

        var updateGesture: ((List<SerializableInputEvent>) -> Unit)? = null

        fun checkForUnspecifiedArgument(): Int {
            option.arguments.forEachIndexed { which, arg ->
                if (arg.isOptional) return@forEachIndexed
                val isValueSet = applet.values[which] != null
                if (arg.isValueOnly && !isValueSet) {
                    return which
                }
                val isReferenceSet = applet.references[which] != null
                if (arg.isReferenceOnly && !isReferenceSet) {
                    return which
                }
                if (arg.isTolerant && !isValueSet && !isReferenceSet) {
                    return which
                }
            }
            return -1
        }
    }

    private inline val option get() = vm.option

    private inline val applet get() = vm.applet

    private val vm by viewModels<InnerViewModel>()

    private lateinit var pvm: FlowEditorViewModel

    private val gvm get() = pvm.global

    private var pendingRingtoneUpdate: ((String) -> Unit)? = null

    private val ringtonePickerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                @Suppress("DEPRECATION")
                val uri = result.data?.getParcelableExtra<Uri>(
                    RingtoneManager.EXTRA_RINGTONE_PICKED_URI
                )
                if (uri != null) {
                    pendingRingtoneUpdate?.invoke(uri.toString())
                }
            }
            pendingRingtoneUpdate = null
        }


    @Suppress("UNCHECKED_CAST")
    private fun showValueInputDialog(standalone: Boolean, which: Int, arg: ArgumentDescriptor) {
        val fragmentManager = if (standalone) parentFragmentManager else childFragmentManager

        fun updateValue(newValue: Any?) {
            gvm.referenceEditor.setValue(applet, which, newValue)
            if (standalone) {
                vm.doOnCompletion.invoke()
            } else {
                vm.onItemChanged.value = arg
            }
        }

        val value = applet.values[which]
        val title = option.loadUnspannedTitle(applet)

        fun showSimpleIntRangeEditor(
            limits: IntRange,
            defStart: Int? = null,
            defStop: Int? = null
        ) {
            if (arg.isCollection) {
                value as Collection<Int>?
                RangeEditorDialog().setRange(
                    value?.firstOrNull(), value?.lastOrNull(), defStart, defStop
                ).setType(Applet.ARG_TYPE_INT).setTitle(title).doOnCompletion { start, end ->
                    updateValue(listOf(start, end))
                }.setLimits(limits).show(fragmentManager)
            } else {
                TextEditorDialog().configEditText { et ->
                    et.configInputType(Int::class.java, false)
                    et.setMaxLength(limits.last.toString().length)
                }.init(title, (value ?: arg.defaultValue ?: defStart)?.toString()) { input ->
                    val parsed = input.toIntOrNull()
                    if (parsed == null || parsed !in limits) {
                        return@init R.string.error_input_not_in_range.str
                    }
                    updateValue(parsed)
                    null
                }.show(fragmentManager)
            }
        }

        when (arg.variantValueType) {
            VariantArgType.INT_COORDINATE -> {
                val point = value?.let {
                    IntValueUtil.parseXY(it.casted())
                }
                XYEditorDialog().init(arg.name, point) { x, y ->
                    updateValue(IntValueUtil.composeXY(x, y))
                }.show(fragmentManager)
            }

            VariantArgType.INT_INTERVAL -> {
                TimeIntervalEditorDialog().init(
                    arg.name,
                    (value ?: arg.defaultValue ?: applet.defaultValue) as? Int ?: 0
                ) {
                    updateValue(it)
                }.show(fragmentManager)
            }

            VariantArgType.INT_INTERVAL_XY -> {
                val point = value?.let {
                    IntValueUtil.parseXY(it.casted())
                }
                XYEditorDialog().init(arg.name, point ?: Point(500, 500)) { x, y ->
                    updateValue(IntValueUtil.composeXY(x, y))
                }.setVariantType(
                    VariantArgType.INT_INTERVAL_XY,
                    R.string.idle_threshold,
                    R.string.max_wait_for_idle_duration
                ).setHelp(option.helpText).show(fragmentManager)
            }

            VariantArgType.INT_ROTATION ->
                EnumSelectorDialog().setSingleSelectionMode()
                    .setSpanCount(2)
                    .setInitialSelections(value?.let { Collections.singleton(it as Int) })
                    .init(arg.name, R.array.rotations) {
                        updateValue(it.single())
                    }.show(fragmentManager)

            VariantArgType.INT_TIME_OF_DAY -> {
                if (arg.isCollection) {
                    value as Collection<Int>?
                    TimeRangeEditorDialog().setRange(
                        value?.firstOrNull(), value?.lastOrNull(),
                        0, IntValueUtil.composeTime(23, 59, 59)
                    ).setTitle(title).doOnCompletion { start, end ->
                        updateValue(listOf(start, end))
                    }.show(fragmentManager)
                } else {
                    value as Int?
                    TimeRangeEditorDialog().setRange(
                        value, null,
                        defStart = IntValueUtil.composeTime(8, 0, 0)
                    ).setTitle(title).doOnCompletion { start, _ ->
                        updateValue(start)
                    }.asUnary().setUnarySubtitle(arg.name).show(fragmentManager)
                }
            }

            VariantArgType.INT_DAY_OF_MONTH -> {
                val days = Array(31) { i ->
                    (i + 1).toString()
                }
                EnumSelectorDialog().init(title, days) {
                    updateValue(it)
                }.setSpanCount(4).setInitialSelections(value?.casted()).show(fragmentManager)
            }

            VariantArgType.INT_MONTH ->
                EnumSelectorDialog().init(title, R.array.months) {
                    updateValue(it)
                }.setInitialSelections(value?.casted()).show(fragmentManager)

            VariantArgType.INT_DAY_OF_WEEK ->
                EnumSelectorDialog().init(title, R.array.days_of_week) {
                    updateValue(it)
                }.setInitialSelections(value?.casted()).show(fragmentManager)

            VariantArgType.INT_HOUR_OF_DAY -> showSimpleIntRangeEditor(0..23)

            VariantArgType.INT_MIN_OR_SEC -> showSimpleIntRangeEditor(0..59, 30, 30)

            VariantArgType.INT_PERCENT -> showSimpleIntRangeEditor(0..100)

            VariantArgType.INT_QUANTITY -> showSimpleIntRangeEditor(0..999)

            VariantArgType.LONG_TIME -> {
                if (arg.isCollection) {
                    value as Collection<Long>?
                    DateTimeRangeEditorDialog().setRange(
                        value?.firstOrNull(), value?.lastOrNull(),
                        System.currentTimeMillis(), System.currentTimeMillis()
                    ).setType(Applet.ARG_TYPE_LONG).setTitle(title)
                        .doOnCompletion { start, end ->
                            updateValue(listOf(start, end))
                        }.show(fragmentManager)
                } else {
                    value as Long?
                    DateTimeRangeEditorDialog().setRange(
                        value, null, defStart = System.currentTimeMillis()
                    ).setType(Applet.ARG_TYPE_LONG).setTitle(title)
                        .doOnCompletion { start, _ ->
                            updateValue(start)
                        }.asUnary().setUnarySubtitle(arg.name).show(fragmentManager)
                }
            }

            VariantArgType.BITS_SWIPE ->
                BitsValueEditorDialog().init(arg.name, value as? Long, SwipeMetrics.COMPOSER) {
                    updateValue(it)
                }.setEnums(0, R.array.swipe_directions)
                    .setHints(R.array.swipe_metrics_hints)
                    .show(fragmentManager)

            VariantArgType.BITS_SCROLL ->
                BitsValueEditorDialog().init(
                    arg.name,
                    (value as? Long) ?: ScrollMetrics.COMPOSER.compose(3, 50),
                    ScrollMetrics.COMPOSER
                ) {
                    updateValue(it)
                }.setEnums(0, R.array.swipe_directions)
                    .setHints(R.array.scroll_metrics_hints)
                    .show(fragmentManager)

            VariantArgType.BITS_LONG_DURATION ->
                BitsValueEditorDialog().init(
                    arg.name, (value as? Long) ?: LongDuration.COMPOSER.compose(1, 0, 0, 0),
                    LongDuration.COMPOSER
                ) {
                    updateValue(it)
                }.setHints(R.array.long_duration_units)
                    .show(fragmentManager)

            VariantArgType.BITS_BOUNDS ->
                DistanceEditorDialog().setArguments(title) {
                    updateValue(it)
                }.setDistance(value?.casted())
                    .setDirection((applet as BoundsCriterion<*>).direction)
                    .show(fragmentManager)


            VariantArgType.INT_BATTERY_CHANGE_DIRECTION ->
                EnumSelectorDialog().setSingleSelectionMode()
                    .setInitialSelections(value?.let { listOf(it as Int) })
                    .init(title, R.array.battery_capacity_change_directions) {
                        updateValue(it.single())
                    }.show(fragmentManager)

            VariantArgType.INT_BATTERY_POWER_TYPE ->
                EnumSelectorDialog().setSingleSelectionMode()
                    .setInitialSelections(value?.let { listOf(it as Int) })
                    .init(title, R.array.battery_power_types) {
                        updateValue(it.single())
                    }.show(fragmentManager)

            VariantArgType.INT_PACKAGE_ADD_TYPE ->
                EnumSelectorDialog().setSingleSelectionMode()
                    .setInitialSelections(value?.let { listOf(it as Int) })
                    .init(title, R.array.package_add_types) {
                        updateValue(it.single())
                    }.show(fragmentManager)

            VariantArgType.INT_TIME_GRANULARITY ->
                EnumSelectorDialog().setSingleSelectionMode()
                    .setInitialSelections(value?.let { listOf(it as Int) })
                    .init(title, R.array.time_change_granularity) {
                        updateValue(it.single())
                    }.show(fragmentManager)

            VariantArgType.INT_FILE_WRITE_MODE ->
                EnumSelectorDialog().setSingleSelectionMode()
                    .setInitialSelections(value?.let { listOf(it as Int) })
                    .init(title, R.array.file_write_modes) {
                        updateValue(it.single())
                    }.show(fragmentManager)

            VariantArgType.INT_AUDIO_STREAM_TYPE -> {
                val index = AudioBridge.STREAM_TYPES.indexOf(value as? Int ?: -1)
                EnumSelectorDialog().setSingleSelectionMode()
                    .setInitialSelections(if (index >= 0) listOf(index) else null)
                    .init(title, R.array.audio_stream_types) {
                        updateValue(AudioBridge.STREAM_TYPES[it.single()])
                    }.show(fragmentManager)
            }

            VariantArgType.INT_AUDIO_ADJUST_DIRECTION -> {
                val index = AudioBridge.ADJUST_DIRECTIONS.indexOf(value as? Int ?: -1)
                EnumSelectorDialog().setSingleSelectionMode()
                    .setInitialSelections(if (index >= 0) listOf(index) else null)
                    .init(title, R.array.audio_adjust_directions) {
                        updateValue(AudioBridge.ADJUST_DIRECTIONS[it.single()])
                    }.show(fragmentManager)
            }

            VariantArgType.BOOLEAN -> {
                val current = value as? Boolean
                EnumSelectorDialog().setSingleSelectionMode()
                    .setInitialSelections(if (current == null) null else listOf(if (current) 0 else 1))
                    .init(title, R.array.booleans) {
                        updateValue(it.single() == 0)
                    }.show(fragmentManager)
            }

            VariantArgType.INT_NOTIFICATION_OVERRIDE_STRATEGY -> {
                val index = PostNotificationAction.STRATEGIES.indexOf(value as? Int ?: -1)
                EnumSelectorDialog().setSingleSelectionMode()
                    .setInitialSelections(if (index >= 0) listOf(index) else null)
                    .init(title, R.array.notification_override_strategies) {
                        updateValue(PostNotificationAction.STRATEGIES[it.single()])
                    }.show(fragmentManager)
            }

            VariantArgType.TEXT_APP_OPS_MODE -> {
                val values = AppOpsActionRegistry.APP_OPS_MODE_VALUES
                val current = value as? String
                val index = values.indexOfFirst { it == current }
                EnumSelectorDialog().setSingleSelectionMode()
                    .setInitialSelections(if (index >= 0) listOf(index) else null)
                    .init(title, R.array.app_ops_modes) {
                        updateValue(values[it.single()])
                    }.show(fragmentManager)
            }

            VariantArgType.TEXT_RESIDENT_TASK_ID,
            VariantArgType.TEXT_ONESHOT_TASK_ID -> {
                val tasks = if (arg.variantValueType == VariantArgType.TEXT_RESIDENT_TASK_ID) {
                    TaskStorage.getResidentTasks()
                } else {
                    TaskStorage.getOneshotTasks()
                }
                if (tasks.isEmpty()) {
                    toast(R.string.unknown_task)
                } else {
                    val names = tasks.map { it.title }.toTypedArray()
                    val currentId = value as? String
                    val initial = tasks.indexOfFirst { it.metadata.identifier == currentId }
                        .takeIf { it >= 0 }
                    EnumSelectorDialog().setSingleSelectionMode()
                        .setInitialSelections(initial?.let { listOf(it) })
                        .init(title, names) {
                            updateValue(tasks[it.single()].metadata.identifier)
                        }.show(fragmentManager)
                }
            }

            VariantArgType.TEXT_RINGTONE -> {
                pendingRingtoneUpdate = { updateValue(it) }
                val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                    putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
                    putExtra(
                        RingtoneManager.EXTRA_RINGTONE_TITLE,
                        (title ?: R.string.play_system_ringtone.text).toString()
                    )
                    putExtra(
                        RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                        (value as? String)?.let { Uri.parse(it) }
                    )
                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                }
                runCatching { ringtonePickerLauncher.launch(intent) }
                    .onFailure {
                        pendingRingtoneUpdate = null
                        toast(R.string.error_select_ringtone)
                    }
            }

            VariantArgType.TEXT_PACKAGE_NAME -> {
                val singleSelection = !arg.isCollection
                val pkgs: Collection<String>? = if (singleSelection) value?.let {
                    Collections.singleton(it as String)
                } else value?.casted()
                ComponentSelectorDialog().setSelectedPackages(pkgs ?: emptyList())
                    .doOnCompleted {
                        updateValue(if (singleSelection) it.single() else it)
                    }
                    .setSingleSelection(singleSelection)
                    .setTitle(title)
                    .show(fragmentManager)
            }

            VariantArgType.TEXT_ACTIVITY -> {
                val singleSelection = !arg.isCollection
                val comps: Collection<String>? = if (singleSelection) value?.let {
                    Collections.singleton(it as String)
                } else value?.casted()
                ComponentSelectorDialog().setTitle(title)
                    .setSelectedActivities(comps ?: emptyList())
                    .doOnCompleted {
                        updateValue(if (singleSelection) it.single() else it)
                    }
                    .setSingleSelection(singleSelection)
                    .setMode(ComponentSelectorDialog.MODE_ACTIVITY)
                    .show(fragmentManager)
            }

            VariantArgType.TEXT_GESTURES -> {
                val events: List<SerializableInputEvent> = value?.casted() ?: emptyList()
                toast(R.string.tip_turn_on_gesture_recorder)
                FloatingInspectorDialog().setMode(InspectorMode.GESTURE_RECORDER).setSessionToken(newAssistantSessionToken()).doOnSucceeded {
                    if (events.isNotEmpty()) {
                        EventCenter.sendEvent(FloatingInspector.EVENT_REQUEST_EDIT_GESTURES, events)
                    }
                    vm.updateGesture = {
                        updateValue(it)
                    }
                }.show(childFragmentManager)
            }

            VariantArgType.TEXT_FORMAT ->
                VarargTextEditorDialog().init(arg.name, applet, arg) { format, referents ->
                    updateValue(format)
                    gvm.referenceEditor.setVarargReferences(applet, referents)
                }.show(fragmentManager)

            VariantArgType.TEXT_VIBRATION_PATTERN -> {
                VibrationPatternEditorDialog().init(value?.casted(), arg.name) {
                    updateValue(it)
                }.show(fragmentManager)
            }

            else ->
                TextEditorDialog().configEditText { et ->
                    et.configInputType(arg.valueType, true)
                    et.maxLines = 10
                }.setVariantType(arg.variantValueType)
                    .init(title, value?.toString()) init@{
                        updateValue(
                            arg.parseValueFromInput(it) ?: return@init R.string.error_mal_format.str
                        )
                        return@init null
                    }.setHint(if (arg.isAnonymous) null else arg.name)
                    .show(fragmentManager)
        }
    }

    private fun showReferenceSelectorDialog(
        standalone: Boolean,
        whichArg: Int,
        arg: ArgumentDescriptor,
        id: String?
    ) {
        val fragmentManager = if (standalone) {
            parentFragmentManager
        } else {
            childFragmentManager
        }
        FlowEditorDialog().init(pvm.task, gvm.root, true, gvm)
            .setArgumentToSelect(applet, arg, id)
            .doOnArgumentSelected { referent ->
                gvm.referenceEditor.setReference(applet, whichArg, referent)
                if (standalone) {
                    vm.doOnCompletion.invoke()
                } else {
                    vm.onItemChanged.value = arg
                }
            }.show(fragmentManager)
    }

    private val adapter by lazy {
        inlineAdapter(option.arguments, ItemArgumentEditorBinding::class.java, {
            binding.btnRefer.setNoDoubleClickListener {
                val pos = adapterPosition
                showReferenceSelectorDialog(
                    false,
                    pos,
                    option.arguments[pos],
                    applet.references[pos]
                )
            }
            binding.btnSpecify.setNoDoubleClickListener {
                showValueInputDialog(false, adapterPosition, option.arguments[adapterPosition])
            }
            binding.etValue.setNoDoubleClickListener {
                val position = adapterPosition
                if (applet.values.containsKey(position)) {
                    binding.btnSpecify.performClick()
                    return@setNoDoubleClickListener
                }
                val arg = option.arguments[position]
                val ref = applet.references.getValue(position)
                TextEditorDialog().setCaption(R.string.prompt_set_referent.text).configEditText {
                    it.setMaxLength(Applet.MAX_REFERENCE_ID_LENGTH)
                }.init(R.string.edit_referent_name.text, ref) {
                    if (it == ref) return@init null
                    if (!gvm.isReferentLegalForSelections(it)) {
                        return@init R.string.error_tag_exists.text
                    }
                    // This applet may not be attached to the root
                    gvm.referenceEditor.renameReference(applet, position, it)
                    gvm.renameReferentInRoot(Collections.singleton(ref), it)
                    vm.onItemChanged.value = arg
                    return@init null
                }.show(childFragmentManager)
            }
        }) { binding, pos, arg ->
            binding.tilValue.hint = arg.name
            binding.etValue.isEnabled = true
            val value = applet.values[pos]
            if (!arg.isValueOnly && applet.references.containsKey(pos)) {
                val referent = applet.references.getValue(pos)
                // Not value only and the reference is available
                binding.etValue.setText(referent.underlined().foreColored().italic())
                binding.etValue.setDrawableStart(R.drawable.ic_baseline_link_24)
            } else if (!arg.isReferenceOnly && value != null) {
                // Not reference only and the value is available
                // TODO: More elegant way to show description of multi-arg applets
                binding.etValue.setText(
                    if (applet.argumentTypes.size == 1) {
                        option.describe(applet)
                    } else {
                        when (arg.variantValueType) {
                            VariantArgType.INT_INTERVAL -> formatMinSecMills(value as Number)
                                .ifEmpty { "0" + R.string.millisecond.str }

                            VariantArgType.INT_PERCENT -> "$value%"

                            VariantArgType.BOOLEAN -> if (value as? Boolean == true) {
                                R.string._true.str
                            } else {
                                R.string._false.str
                            }

                            VariantArgType.INT_AUDIO_STREAM_TYPE -> {
                                val index = AudioBridge.STREAM_TYPES.indexOf(value as? Int ?: -1)
                                if (index >= 0) {
                                    resources.getTextArray(R.array.audio_stream_types)[index]
                                } else value.toString()
                            }

                            VariantArgType.INT_AUDIO_ADJUST_DIRECTION -> {
                                val index = AudioBridge.ADJUST_DIRECTIONS
                                    .indexOf(value as? Int ?: -1)
                                if (index >= 0) {
                                    resources.getTextArray(R.array.audio_adjust_directions)[index]
                                } else value.toString()
                            }

                            VariantArgType.INT_NOTIFICATION_OVERRIDE_STRATEGY -> {
                                val index = PostNotificationAction.STRATEGIES
                                    .indexOf(value as? Int ?: -1)
                                if (index >= 0) {
                                    resources.getTextArray(
                                        R.array.notification_override_strategies
                                    )[index]
                                } else value.toString()
                            }

                            VariantArgType.TEXT_RESIDENT_TASK_ID,
                            VariantArgType.TEXT_ONESHOT_TASK_ID -> {
                                TaskStorage.getAllTasks().firstOrNull {
                                    it.metadata.identifier == value
                                }?.title ?: R.string.unknown_task.text
                            }

                            VariantArgType.TEXT_APP_OPS_MODE -> {
                                val index = AppOpsActionRegistry.APP_OPS_MODE_VALUES
                                    .indexOfFirst { it == value as? String }
                                if (index >= 0) {
                                    resources.getTextArray(R.array.app_ops_modes)[index]
                                } else value.toString()
                            }

                            else -> value.toString()
                        }
                    }
                )
                binding.etValue.setDrawableStart(R.drawable.ic_text_fields_24px)
            } else {
                binding.etValue.setText(R.string.unspecified.text.italic())
                binding.etValue.setDrawableStart(View.NO_ID)
                binding.etValue.isEnabled = false
            }
            binding.btnRefer.isVisible = !arg.isValueOnly
            binding.btnSpecify.isVisible = !arg.isReferenceOnly
        }
    }

    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)
        gvm.referenceEditor.revokeAll()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        pvm = peekParentViewModel<FlowEditorDialog, FlowEditorViewModel>()
        if (vm.option.arguments.size == 1) {
            val singleArg = vm.option.arguments.single()
            if (singleArg.isReferenceOnly) {
                showReferenceSelectorDialog(true, 0, option.arguments[0], applet.references[0])
                dismiss()
                return null
            } else if (singleArg.isValueOnly
                && singleArg.variantValueType != VariantArgType.TEXT_RINGTONE
                && singleArg.variantValueType != VariantArgType.TEXT_RESIDENT_TASK_ID
                && singleArg.variantValueType != VariantArgType.TEXT_ONESHOT_TASK_ID
            ) {
                showValueInputDialog(true, 0, option.arguments[0])
                dismiss()
                return null
            }
        }
        return super.onCreateView(inflater, container, savedInstanceState)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.rvArgument.adapter = adapter
        binding.tvTitle.text = option.loadUnspannedTitle(applet)
        binding.tvHelp.isVisible = option.helpText != null
        binding.tvHelp.text = option.helpText
        binding.btnCancel.setOnClickListener {
            gvm.referenceEditor.revokeAll()
            dismiss()
        }
        binding.btnComplete.setNoDoubleClickListener {
            val illegal = vm.checkForUnspecifiedArgument()
            if (illegal == -1) {
                val invalid = option.validate(applet)
                if (invalid != null) {
                    binding.rvArgument.findViewHolderForAdapterPosition(invalid.first)?.itemView?.shake()
                    toast(invalid.second)
                    return@setNoDoubleClickListener
                }
                vm.doOnCompletion()
                pvm.clearStaticErrorIfNeeded(vm.applet, StaticError.PROMPT_RESET_REFERENCE)
                gvm.referenceEditor.getReferenceChangedApplets().forEach {
                    gvm.onAppletChanged.value = it
                }
                gvm.referenceEditor.reset()
                dismiss()
            } else {
                binding.rvArgument.findViewHolderForAdapterPosition(illegal)?.itemView?.shake()
                toast(R.string.error_unspecified.format(option.arguments[illegal].name))
            }
        }
        observeTransient(vm.onItemChanged) {
            adapter.notifyItemChanged(option.arguments.indexOf(it), true)
        }
        doOnEventRoutedWithValue<List<SerializableInputEvent>>(FloatingInspector.EVENT_GESTURES_RECORDED) {
            if (vm.updateGesture == null) {
                val index = vm.option.arguments.indexOfFirst { descriptor ->
                    descriptor.variantValueType == VariantArgType.TEXT_GESTURES
                }
                if (index >= 0) {
                    gvm.referenceEditor.setValue(applet, index, it)
                    vm.onItemChanged.value = vm.option.arguments[index]
                    toast(R.string.gestures_updated)
                }
            } else {
                vm.updateGesture?.invoke(it)
                toast(R.string.gestures_updated)
            }
        }
        when (TaskCreatorDialog.REQUESTED_QUICK_TASK_CREATOR) {
            TaskCreatorDialog.QUICK_TASK_CREATOR_GESTURE_RECORDER -> {
                showValueInputDialog(false, 0, option.arguments[0])
                TaskCreatorDialog.REQUESTED_QUICK_TASK_CREATOR = -1
            }

            TaskCreatorDialog.QUICK_TASK_CREATOR_CLICK_AUTOMATION -> {
                showValueInputDialog(false, 0, option.arguments[0])
                TaskCreatorDialog.REQUESTED_QUICK_TASK_CREATOR = -1
            }
        }
    }

    fun setAppletOption(applet: Applet, option: AppletOption) = doWhenCreated {
        vm.option = option
        vm.applet = applet
    }

    fun doOnCompletion(block: () -> Unit) = doWhenCreated {
        vm.doOnCompletion = block
    }
}