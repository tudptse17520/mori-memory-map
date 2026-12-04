package com.mori.memorymap

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The exact permissions the app declares (src/main; release and profile add none). UI14 B adds only
 * ACCESS_MEDIA_LOCATION, for the location written in a photo the user chose to import; any other change must be
 * deliberate and show up here.
 */
class ManifestPermissionsTest {
    private val module = File(System.getProperty("user.dir"))

    private fun declared(sourceSet: String): Set<String> {
        val file = File(module, "src/$sourceSet/AndroidManifest.xml")
        if (!file.isFile) return emptySet()
        return Regex("""<uses-permission\b([^>]*)>""").findAll(file.readText())
            .filterNot { it.groupValues[1].contains("tools:node=\"remove\"") }
            .mapNotNull { Regex("""android:name="([^"]+)"""").find(it.groupValues[1])?.groupValues?.get(1) }.toSet()
    }

    @Test
    fun mainDeclaresExactlyTheseAndReleaseAndProfileAddNothing() {
        assertEquals(setOf(
            "android.permission.READ_MEDIA_IMAGES",
            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.CAMERA",
            "android.permission.NFC", // Mori Tap, optional NFC and HCE hardware
            // Mori Tap without NFC (owner request 2026-12-03 "thêm 2 cách mới"): Bluetooth LE between two phones that
            // nearly touch; scan never derives location; the two legacy ones stop at API 30.
            "android.permission.BLUETOOTH",
            "android.permission.BLUETOOTH_ADMIN",
            "android.permission.BLUETOOTH_SCAN",
            "android.permission.BLUETOOTH_ADVERTISE",
            "android.permission.BLUETOOTH_CONNECT", // Android's "turn on Bluetooth?" dialog from Mori Tap (owner 2026-12-03)
            "android.permission.RECORD_AUDIO", // video memories: owner approval 2026-11-09, request 2026-11-11
            "android.permission.ACCESS_MEDIA_LOCATION",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.RECEIVE_BOOT_COMPLETED", // UI20: restore offline seasonal launcher refresh after reboot
            // Live location with friends (owner request and decision 2026-11-12): a foreground service while the app is
            // open and five minutes after; no background location.
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_LOCATION",
            // Journey recording all the time (owner decision 2026-12-03, "Tự ghi mọi lúc"): asked only after the in-app
            // explanation, and only so recording comes back after a reboot.
            "android.permission.ACCESS_BACKGROUND_LOCATION",
        ), declared("main"))
        assertEquals(emptySet<String>(), declared("release") + declared("profile"))
    }

    @Test
    fun legacyStorageReadStopsAtApi32() {
        val manifest = File(module, "src/main/AndroidManifest.xml").readText()
        val legacy = Regex("""<uses-permission\s+android:name="android.permission.READ_EXTERNAL_STORAGE"[^>]*>""")
            .find(manifest)!!.value
        assertEquals(true, legacy.contains("android:maxSdkVersion=\"32\""))
    }
}
