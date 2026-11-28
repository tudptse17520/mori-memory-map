package com.mori.memorymap.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.file.Files

/** "Dọn bộ nhớ tạm" (2026-11-16) never touches a photo or voice note still being made. */
class ClearCacheTest {
    @Test
    fun keepsCaptureAndVoiceFolders() {
        val dir = Files.createTempDirectory("mori-cache").toFile()
        try {
            for (name in listOf("capture", "voice", "shared", "exports")) dir.resolve(name).mkdirs()
            dir.resolve("loose.tmp").writeText("x")
            assertEquals(setOf("shared", "exports", "loose.tmp"), clearableCache(dir).map { it.name }.toSet())
        } finally {
            dir.deleteRecursively()
        }
    }
}
