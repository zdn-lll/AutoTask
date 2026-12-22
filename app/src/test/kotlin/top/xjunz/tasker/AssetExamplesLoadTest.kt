package top.xjunz.tasker

import kotlinx.serialization.json.decodeFromStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import top.xjunz.tasker.engine.dto.XTaskDTO
import top.xjunz.tasker.engine.dto.XTaskJson
import top.xjunz.tasker.task.applet.option.AppletOptionFactory
import java.io.File
import java.util.zip.ZipInputStream

/**
 * Loads the bundled example tasks (including the ones ported from 1.4.7) and verifies that
 * their checksums match and that every applet can be instantiated.
 */
class AssetExamplesLoadTest {

    @Before
    fun setUp() {
        AppletOptionFactory.preloadIfNeeded()
    }

    @Test
    fun allBundledExamplesLoad() {
        val file = File("src/main/assets/examples.xtsks")
        assertTrue("examples.xtsks not found at ${file.absolutePath}", file.exists())
        val titles = mutableListOf<String>()
        ZipInputStream(file.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val dto = XTaskJson.decodeFromStream<XTaskDTO>(zis)
                assertTrue("checksum mismatch: ${dto.metadata.title}", dto.verifyChecksum())
                val task = dto.toXTask(AppletOptionFactory, false)
                assertTrue(task.requireFlow().isNotEmpty())
                titles.add(dto.metadata.title)
                entry = zis.nextEntry
            }
        }
        assertEquals(9, titles.size)
        assertTrue(titles.contains("示例：循环振动设备"))
        assertTrue(titles.contains("示例：写入文件"))
    }
}
