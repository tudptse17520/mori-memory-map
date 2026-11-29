package com.mori.memorymap

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * UI08 B2 guard: the Auth Emulator switch and its cleartext exception live in the debug source set only. Anything a
 * release build compiles (src/main, src/release) must not mention the emulator host, useEmulator or a cleartext config.
 * The same holds for the UI11 profile build type (src/profile), which measures the release code path. The release and
 * profile APKs themselves are checked separately (aapt2 + dex search, MORI_REPORT UI08 / UI11).
 */
class EmulatorIsolationTest {
    private val module = File(System.getProperty("user.dir"))
    private val forbidden = listOf("10.0.2.2", "useEmulator", "AuthEmulatorSwitch",
        // UI20 S1: main has its own no-cleartext config; only the debug file (emulator hosts) must never reach it.
        "debug_network_security_config",
        "usesCleartextTraffic", "cleartextTrafficPermitted=\"true\"", "127.0.0.1", "debug-auth-emulator",
        // UI16 C2: the Firestore Emulator switch (class, file, log tag, port) is debug-only too.
        "FirestoreEmulatorSwitch", "debug-firestore-emulator", "MoriFirestoreEmulator", "firestore emulator", ":8080")

    private fun offenders(sourceSet: String): List<String> {
        val root = File(module, "src/$sourceSet")
        if (!root.exists()) return emptyList()
        return root.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java", "xml") }
            .flatMap { file -> forbidden.filter { file.readText().contains(it) }.map { "${file.relativeTo(module)}: $it" } }
            .toList()
    }

    @Test
    fun releaseSourcesNeverReachTheEmulator() {
        assertTrue("run from the app module", File(module, "src/main/AndroidManifest.xml").isFile)
        assertEquals(emptyList<String>(), offenders("main") + offenders("release") + offenders("profile"))
    }

    @Test
    fun theProfileManifestOnlyAddsShellProfiling() {
        val manifest = File(module, "src/profile/AndroidManifest.xml").readText()
        val elements = Regex("""<(\w[\w.-]*)""").findAll(manifest).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("manifest", "application", "profileable"), elements)
        assertTrue(manifest.contains("android:shell=\"true\""))
    }

    @Test
    fun theDebugSwitchIsWhereTheReportSaysAndOnlyAllowsTheHost() {
        val config = File(module, "src/debug/res/xml/debug_network_security_config.xml").readText()
        val domains = Regex("""<domain includeSubdomains="false">([^<]+)</domain>""").findAll(config)
            .map { it.groupValues[1] }.toList()
        assertEquals(listOf("10.0.2.2", "127.0.0.1", "localhost"), domains) // UI14 C1 adds the loopback for adb reverse
        assertEquals(3, Regex("<domain ").findAll(config).count())
        // UI20 S1: the only base-config debug may have denies cleartext everywhere else.
        assertTrue(!config.contains("base-config") || config.contains("""<base-config cleartextTrafficPermitted="false" />"""))
        assertTrue(File(module, "src/debug/kotlin/com/mori/memorymap/feature/auth/AuthEmulatorSwitch.kt").isFile)
        assertTrue(File(module, "src/debug/kotlin/com/mori/memorymap/feature/cloud/FirestoreEmulatorSwitch.kt").isFile)
        assertTrue(File(module, "src/debug/AndroidManifest.xml").readText().contains("feature.cloud.FirestoreEmulatorSwitch"))
    }
}
