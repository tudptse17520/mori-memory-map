package com.mori.memorymap.feature.settings

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI20 8: the notices shown in the app match what the build pins, and nothing with a forbidden licence is listed. */
class LicenseNoticeTest {
    private val catalog = File(System.getProperty("user.dir"), "../gradle/libs.versions.toml").readText()
    private fun pinned(key: String) = Regex("""(?m)^$key = "([^"]+)"""").find(catalog)!!.groupValues[1]
    private fun shown(name: String) = OpenSourceNotices.single { it.name == name }.version

    @Test
    fun versionsMatchTheCatalog() {
        assertEquals("BOM " + pinned("compose-bom"), shown("Jetpack Compose"))
        assertEquals(pinned("activity-compose"), shown("AndroidX Activity Compose"))
        assertEquals(pinned("camerax"), shown("AndroidX CameraX"))
        assertEquals(pinned("media3"), shown("AndroidX Media3 ExoPlayer, UI Compose"))
        assertEquals(pinned("credentials"), shown("AndroidX Credentials"))
        assertEquals(pinned("profileinstaller"), shown("AndroidX ProfileInstaller"))
        assertEquals("BOM " + pinned("firebase-bom"), shown("Firebase Authentication"))
        assertEquals(pinned("googleid"), shown("Google Identity (googleid)"))
        assertEquals(pinned("kotlin"), shown("Kotlin"))
        assertEquals(pinned("maplibre"), shown("MapLibre Native Android"))
        assertEquals(pinned("zxing"), shown("ZXing Core"))
        assertEquals(pinned("reorderable"), shown("Reorderable (Calvin Liang)"))
        assertEquals(pinned("guava"), shown("Guava"))
    }

    @Test
    fun noForbiddenLicenceIsShipped() {
        assertTrue(OpenSourceNotices.size >= 14)
        assertFalse(OpenSourceNotices.any { Regex("GPL|NonCommercial|Unknown", RegexOption.IGNORE_CASE).containsMatchIn(it.license) })
    }
}
