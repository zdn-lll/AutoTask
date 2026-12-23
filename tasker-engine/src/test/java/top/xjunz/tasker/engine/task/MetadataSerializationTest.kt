/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.engine.task

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import top.xjunz.tasker.engine.dto.XTaskJson

/**
 * Pins the 1.4.7 metadata wire format (serial names of `ba.x` / `ba.p`) so that tasks
 * downloaded from the online task list decode exactly like the original app's.
 */
internal class MetadataSerializationTest {

    @Test
    fun decodesRemoteMetadataFrom147() {
        val json = """
            {"ti":"在线任务","ty":1,"d":"描述","c":1700000000000,"m":1700000000001,"s":424242,
             "a":"alice","aci":"alice@example.com","p":false,"ir":true,"v":56,
             "di":{"api":30,"br":"samsung","mo":"SM-G9980","sw":1080,"sh":2400},
             "in":"abc123","tid":"tid-1","tv":3,"li":{"o":2,"it":1700000000002},
             "previousTid":"tid-0"}
        """.trimIndent()
        val metadata = XTaskJson.decodeFromString(XTask.Metadata.serializer(), json)
        assertEquals("在线任务", metadata.title)
        assertEquals(XTask.TYPE_ONESHOT, metadata.taskType)
        assertTrue(metadata.isRemote)
        assertEquals(56, metadata.version)
        assertEquals("abc123", metadata.internalName)
        assertEquals("tid-1", metadata.tid)
        assertEquals(3, metadata.taskVersion)
        assertEquals("tid-0", metadata.previousTid)
        val deviceInfo = metadata.deviceInfo!!
        assertEquals(30, deviceInfo.apiLevel)
        assertEquals("samsung", deviceInfo.brand)
        assertEquals("SM-G9980", deviceInfo.model)
        assertEquals(1080, deviceInfo.screenWidth)
        assertEquals(2400, deviceInfo.screenHeight)
        val localInfo = metadata.localInfo!!
        assertEquals(2, localInfo.ordinal)
        assertEquals(1700000000002L, localInfo.importTimestamp)
    }

    @Test
    fun legacyMetadataKeeps147Defaults() {
        val json = """{"ti":"旧任务","ty":0,"s":7}"""
        val metadata = XTaskJson.decodeFromString(XTask.Metadata.serializer(), json)
        assertFalse(metadata.isRemote)
        assertEquals(-1, metadata.taskVersion)
        assertNull(metadata.deviceInfo)
        assertNull(metadata.internalName)
        assertNull(metadata.localInfo)
        assertNull(metadata.previousTid)
        assertEquals(0, metadata.version)
    }

    @Test
    fun encodesRemoteFieldsWith147SerialNames() {
        val metadata = XTask.Metadata("t").apply {
            isRemote = true
            internalName = "abc123"
            taskVersion = 5
            version = 56
            deviceInfo = XTask.DeviceInfo(30, "Google", "sdk_gphone64_x86_64", 1080, 1920)
            localInfo = XTask.LocalInfo(0, 1700000000000)
            previousTid = "prev"
        }
        val json = XTaskJson.encodeToString(metadata).let {
            XTaskJson.parseToJsonElement(it).jsonObject
        }
        assertTrue(json.getValue("ir").jsonPrimitive.content.toBoolean())
        assertEquals("abc123", json.getValue("in").jsonPrimitive.content)
        assertEquals("5", json.getValue("tv").jsonPrimitive.content)
        assertEquals("prev", json.getValue("previousTid").jsonPrimitive.content)
        val deviceInfo = json.getValue("di").jsonObject
        assertEquals("30", deviceInfo.getValue("api").jsonPrimitive.content)
        assertEquals("Google", deviceInfo.getValue("br").jsonPrimitive.content)
        assertEquals("sdk_gphone64_x86_64", deviceInfo.getValue("mo").jsonPrimitive.content)
        assertEquals("1080", deviceInfo.getValue("sw").jsonPrimitive.content)
        assertEquals("1920", deviceInfo.getValue("sh").jsonPrimitive.content)
        val localInfo = json.getValue("li").jsonObject
        assertEquals("0", localInfo.getValue("o").jsonPrimitive.content)
        assertEquals("1700000000000", localInfo.getValue("it").jsonPrimitive.content)
    }

    @Test
    fun defaultsAreNotEncoded() {
        val metadata = XTask.Metadata("t")
        val json = XTaskJson.parseToJsonElement(XTaskJson.encodeToString(metadata)).jsonObject
        assertFalse(json.containsKey("ir"))
        assertFalse(json.containsKey("tv"))
        assertFalse(json.containsKey("di"))
        assertFalse(json.containsKey("li"))
    }
}
