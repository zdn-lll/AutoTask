/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.engine.dto

import top.xjunz.tasker.engine.task.XTask
import java.util.zip.CRC32

/**
 * @author xjunz 2022/12/22
 */
object AppletChecksum {

    /**
     * 1.4.7 `Env.gCsi` / `Env.gCss` (libtasker.so): for task app versions >= 41 every integer
     * update is followed by the salt byte 0xE0 and every byte-array update by the 8-byte salt.
     * The threshold and the salt bytes are read from the native `.data` section.
     */
    const val SALT_VERSION = 41

    private const val SALT_INT = 0xE0
    private val SALT_BYTES = byteArrayOf(0x0A, 0x0C, 0x0E, 0x0B, 0x0A, 0x0B, 0x0E, 0x01)

    internal fun updateInt(crc32: CRC32, value: Int, salted: Boolean) {
        crc32.update(value)
        if (salted) crc32.update(SALT_INT)
    }

    internal fun updateBytes(crc32: CRC32, bytes: ByteArray, salted: Boolean) {
        crc32.update(bytes)
        if (salted) crc32.update(SALT_BYTES)
    }

    /**
     * 1.4.7 `k3.c.d(ZTaskDTO, XTask.Metadata)`: the applet DTO is followed by the title,
     * description, author, author contact info, task id and finally the task type.
     */
    fun calculateChecksum(appletDto: AppletDTO, metadata: XTask.Metadata): Long {
        val crc32 = CRC32()
        val salted = metadata.version >= SALT_VERSION
        appletDto.calculateChecksum(crc32, metadata.version < 16, salted)
        updateBytes(crc32, metadata.title.toByteArray(), salted)
        metadata.description?.let {
            updateBytes(crc32, it.toByteArray(), salted)
        }
        metadata.author?.let {
            updateBytes(crc32, it.toByteArray(), salted)
        }
        metadata.authorContactInfo?.let {
            updateBytes(crc32, it.toByteArray(), salted)
        }
        metadata.tid?.let {
            updateBytes(crc32, it.toByteArray(), salted)
        }
        updateInt(crc32, metadata.taskType, salted)
        return crc32.value
    }

    fun XTaskDTO.calculateChecksum(): Long {
        return calculateChecksum(flow, metadata)
    }
}
