/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.option.registry

import android.media.RingtoneManager
import android.net.Uri
import top.xjunz.tasker.R
import top.xjunz.tasker.bridge.ContextBridge
import top.xjunz.tasker.ktx.array
import top.xjunz.tasker.ktx.foreColored
import top.xjunz.tasker.ktx.formatSpans
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.ktx.text
import top.xjunz.tasker.task.applet.action.AdjustStreamVolumeAction
import top.xjunz.tasker.task.applet.action.AudioBridge
import top.xjunz.tasker.task.applet.action.PlayLongAudioAction
import top.xjunz.tasker.task.applet.action.PlayRingtoneAction
import top.xjunz.tasker.task.applet.action.PlayShortAudioAction
import top.xjunz.tasker.task.applet.action.SetStreamVolumePercentAction
import top.xjunz.tasker.task.applet.action.ShowVolumeAdjustUiAction
import top.xjunz.tasker.task.applet.action.StopAllAudiosAction
import top.xjunz.tasker.task.applet.anno.AppletOrdinal
import top.xjunz.tasker.task.applet.value.VariantArgType

/**
 * Audio operations introduced in AutoTask 1.4.x.
 */
class AudioActionRegistry(id: Int) : AppletOptionRegistry(id) {

    private fun streamIndex(value: Any?): Int {
        return AudioBridge.STREAM_TYPES.indexOf(value as? Int ?: -1)
    }

    private fun streamName(value: Any?): CharSequence? {
        val index = streamIndex(value)
        return if (index >= 0) R.array.audio_stream_types.array[index] else null
    }

    private fun ringtoneLabel(uri: String): CharSequence {
        return runCatching {
            val context = ContextBridge.getContext()
            RingtoneManager.getRingtone(context, Uri.parse(uri))?.getTitle(context)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: R.string.ringtone_not_found.text
    }

    @AppletOrdinal(0x0001)
    val adjustVolume = appletOption(R.string.adjust_volume) {
        AdjustStreamVolumeAction()
    }.withValueArgument<Int>(
        R.string.audio_stream_type,
        VariantArgType.INT_AUDIO_STREAM_TYPE
    ).withValueArgument<Int>(
        R.string.audio_adj_directions,
        VariantArgType.INT_AUDIO_ADJUST_DIRECTION
    ).withValuesDescriber { applet, values ->
        val stream = streamName(values[0])
        val directionIndex = AudioBridge.ADJUST_DIRECTIONS.indexOf(values[1] as? Int ?: -1)
        if (stream == null || directionIndex < 0) {
            null
        } else {
            R.array.format_audio_adjust_directions.array[directionIndex].toString()
                .formatSpans(stream.foreColored().clickToEdit(applet))
        }
    }

    @AppletOrdinal(0x0002)
    val adjustVolumeTo = appletOption(R.string.adjust_volume_by_percent) {
        SetStreamVolumePercentAction()
    }.withValueArgument<Int>(
        R.string.audio_stream_type,
        VariantArgType.INT_AUDIO_STREAM_TYPE
    ).withValueArgument<Int>(
        R.string.volume_percent,
        VariantArgType.INT_PERCENT
    ).withValuesDescriber { applet, values ->
        val stream = streamName(values[0])
        val percent = values[1] as? Int
        if (stream == null || percent == null) {
            null
        } else {
            R.string.format_adjust_volume_to.formatSpans(
                stream.foreColored().clickToEdit(applet),
                "$percent%".foreColored().clickToEdit(applet)
            )
        }
    }

    @AppletOrdinal(0x0003)
    val playAudio = appletOption(R.string.play_sound) {
        PlayShortAudioAction()
    }.withUnaryArgument<String>(
        R.string.audio_file_path,
        variantValueType = VariantArgType.TEXT_FILE_PATH
    ).withSingleValueAppletDescriber<String> { applet, path ->
        path?.foreColored()?.clickToEdit(applet)
    }.withHelperText(R.string.help_play_sound)

    @AppletOrdinal(0x0004)
    val playMedia = appletOption(R.string.play_music) {
        PlayLongAudioAction()
    }.withUnaryArgument<String>(
        R.string.audio_file_path,
        variantValueType = VariantArgType.TEXT_FILE_PATH
    ).withOptionalValueArgument<Boolean>(
        R.string.wait_for_play_completion,
        VariantArgType.BOOLEAN,
        defaultValue = true
    ).withValuesDescriber { applet, values ->
        val path = values[0] as? String
        if (path == null) {
            null
        } else {
            path.foreColored().clickToEdit(applet)
        }
    }.withHelperText(R.string.help_play_music)

    @AppletOrdinal(0x0005)
    val playRingtone = appletOption(R.string.play_system_ringtone) {
        PlayRingtoneAction()
    }.withUnaryArgument<String>(
        R.string.ringtone_type,
        variantValueType = VariantArgType.TEXT_RINGTONE
    ).withSingleValueAppletDescriber<String> { _, uri ->
        uri?.let { ringtoneLabel(it) }
    }

    @AppletOrdinal(0x0006)
    val showVolumeAdjustUi = appletOption(R.string.show_volume_adjust_ui) {
        ShowVolumeAdjustUiAction()
    }

    @AppletOrdinal(0x0007)
    val stopAllAudios = appletOption(R.string.stop_all_audios) {
        StopAllAudiosAction()
    }
}
