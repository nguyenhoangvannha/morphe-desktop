/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-desktop
 */

package app.morphe.engine.util

import app.morphe.engine.MorpheData
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class PortablePathsTest {

    // Tests run with MORPHE_DATA_DIR set, which like a packaged app has no bundle root
    @Test
    fun `path saved beside the jar resolves into the moved data folder`() {
        assertEquals(
            File(MorpheData.root, "morphe.keystore"),
            PortablePaths.resolve("morphe-data/morphe.keystore"),
        )
    }
}
