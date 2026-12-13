/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-desktop
 */

package app.morphe.engine

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MorpheDataTest {

    private val tmpDir: File = Files.createTempDirectory("morphe-data-test").toFile()

    @AfterTest
    fun cleanup() {
        tmpDir.deleteRecursively()
    }

    private fun jarIn(dir: String) = File(tmpDir, "$dir/morphe-desktop-1.0.0-all.jar")

    @Test
    fun `jar in a jpackage app is inside a packaged app`() {
        File(tmpDir, "Morphe.app/Contents/runtime").mkdirs()
        assertTrue(MorpheData.isInsidePackagedApp(jarIn("Morphe.app/Contents/app")))
    }

    @Test
    fun `jar in a plain folder is not inside a packaged app`() {
        File(tmpDir, "tools/runtime").mkdirs()
        assertFalse(MorpheData.isInsidePackagedApp(jarIn("tools")))
        assertFalse(MorpheData.isInsidePackagedApp(jarIn("app")))
    }
}
