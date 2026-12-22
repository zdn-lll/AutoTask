/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.option.registry

import androidx.core.text.buildSpannedString
import top.xjunz.tasker.R
import top.xjunz.tasker.ktx.foreColored
import top.xjunz.tasker.ktx.formatSpans
import top.xjunz.tasker.ktx.text
import top.xjunz.tasker.task.applet.action.FileAction
import top.xjunz.tasker.task.applet.action.FileReadLinesAction
import top.xjunz.tasker.task.applet.action.IterateDirectoryAction
import top.xjunz.tasker.task.applet.anno.AppletOrdinal
import top.xjunz.tasker.task.applet.value.VariantArgType

/**
 * @author xjunz 2023/09/21
 */
class FileActionRegistry(id: Int) : AppletOptionRegistry(id) {

    @AppletOrdinal(0x0001)
    val deleteFile = appletOption(R.string.format_delete) {
        FileAction(FileAction.ACTION_DELETE)
    }.withUnaryArgument<String>(
        R.string.file_path, R.string.file, variantValueType = VariantArgType.TEXT_FILE_PATH
    ).thisArgAsResult()
        .shizukuOnly()
        .hasCompositeTitle()

    @AppletOrdinal(0x0002)
    val copyFile = appletOption(R.string.format_copy_file) {
        FileAction(FileAction.ACTION_COPY)
    }.withUnaryArgument<String>(
        R.string.source_file_path,
        R.string.file,
        VariantArgType.TEXT_FILE_PATH
    ).thisArgAsResult().withUnaryArgument<String>(
        R.string.destination_file_path,
        R.string.specified_destination,
        VariantArgType.TEXT_FILE_PATH
    ).thisArgAsResult().withValuesDescriber { _, map ->
        buildSpannedString {
            val src = map[0] as? String
            if (src != null) {
                append(R.string.source_file_path.text)
                append(": ")
                append(src.foreColored())
            }
            val des = map[1] as? String
            if (des != null) {
                if (src != null) {
                    append('\n')
                }
                append(R.string.destination_file_path.text)
                append(": ")
                append(des.foreColored())
            }
        }
    }.withHelperText(R.string.tip_copy_file)
        .hasCompositeTitle()
        .shizukuOnly()

    @AppletOrdinal(0x0004)
    val writeToFile = appletOption(R.string.format_write_to_file) {
        FileAction(FileAction.ACTION_WRITE)
    }.withUnaryArgument<String>(
        R.string.destination_file_path,
        R.string.file,
        VariantArgType.TEXT_FILE_PATH
    ).withOptionalValueArgument<Int>(
        R.string.write_mode,
        VariantArgType.INT_FILE_WRITE_MODE
    ).withValueArgument<String>(
        R.string.text,
        VariantArgType.TEXT_FORMAT
    ).withValuesDescriber { _, values ->
        buildSpannedString {
            val path = values[0] as? String
            if (path != null) {
                append(path.foreColored())
            }
            val text = values[2] as? String
            if (text != null) {
                if (path != null) append(": ")
                append(text)
            }
        }
    }.withHelperText(R.string.tip_write_to_file)
        .hasCompositeTitle()
        .shizukuOnly()

    @AppletOrdinal(0x0005)
    val iterateDirectory = appletOption(R.string.iterate_directory) {
        IterateDirectoryAction()
    }.withUnaryArgument<String>(
        R.string.directory_path,
        variantValueType = VariantArgType.TEXT_FILE_PATH
    ).withOptionalValueArgument<Int>(
        R.string.max_iteration_depth,
        VariantArgType.INT_QUANTITY
    ).withResult<IterateDirectoryAction>(R.string.loop)
        .withResult<String>(R.string.current_file_path, VariantArgType.TEXT_FILE_PATH)
        .withValuesDescriber { applet, values ->
            val path = values[0] as? String
            if (path == null) {
                null
            } else {
                R.string.format_iterate.formatSpans(path.foreColored().clickToEdit(applet))
            }
        }.withHelperText(R.string.tip_max_iteration_depth)
        .shizukuOnly()

    @AppletOrdinal(0x0006)
    val fileReadLines = appletOption(R.string.file_read_lines) {
        FileReadLinesAction()
    }.withUnaryArgument<String>(
        R.string.file_path,
        R.string.file,
        variantValueType = VariantArgType.TEXT_FILE_PATH
    ).withResult<FileReadLinesAction>(R.string.loop)
        .withResult<String>(R.string.current_line)
        .withSingleValueAppletDescriber<String> { applet, path ->
            path?.foreColored()?.clickToEdit(applet)
        }.shizukuOnly()

    @AppletOrdinal(0x0003)
    val moveFile = appletOption(R.string.format_move_file) {
        FileAction(FileAction.ACTION_RENAME)
    }.withUnaryArgument<String>(
        R.string.source_file_path,
        R.string.file,
        VariantArgType.TEXT_FILE_PATH
    ).thisArgAsResult().withUnaryArgument<String>(
        R.string.destination_file_path,
        R.string.specified_destination,
        VariantArgType.TEXT_FILE_PATH
    ).thisArgAsResult().withValuesDescriber { _, map ->
        buildSpannedString {
            val src = map[0] as? String
            if (src != null) {
                append(R.string.source_file_path.text)
                append(": ")
                append(src.foreColored())
            }
            val des = map[1] as? String
            if (des != null) {
                if (src != null) {
                    append('\n')
                }
                append(R.string.destination_file_path.text)
                append(": ")
                append(des.foreColored())
            }
        }
    }.withHelperText(R.string.tip_move_file)
        .hasCompositeTitle()
        .shizukuOnly()
}