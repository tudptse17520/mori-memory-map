package com.mori.memorymap

import com.mori.memorymap.feature.capture.HistorySeen
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.search.SearchHistory
import com.mori.memorymap.navigation.AccountTraces
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI20 Phase 2: the security fixes S1, S2 and S4 stay in place. */
class SecurityConfigTest {
    private fun source(path: String) = File(System.getProperty("user.dir"), path).readText()

    @Test
    fun releaseAllowsNoCleartextAndOnlySystemAuthorities() {
        val config = source("src/main/res/xml/network_security_config.xml")
        assertTrue(config.contains("""<base-config cleartextTrafficPermitted="false">"""))
        assertTrue(config.contains("""<certificates src="system" />"""))
        assertFalse(config.contains("""src="user""""))
        assertTrue(source("src/main/AndroidManifest.xml")
            .contains("""android:networkSecurityConfig="@xml/network_security_config""""))
        // Debug keeps its emulator-only exceptions and also denies cleartext elsewhere.
        assertTrue(source("src/debug/res/xml/debug_network_security_config.xml")
            .contains("""<base-config cleartextTrafficPermitted="false" />"""))
    }

    @Test
    fun noAppFileLeavesTheDeviceThroughBackupOrTransfer() {
        val rules = source("src/main/res/xml/data_extraction_rules.xml")
        assertEquals(2, Regex("""<exclude domain="file" path="\." />""").findAll(rules).count())
        assertTrue(source("src/main/res/xml/full_backup_content.xml").contains("""<exclude domain="file" path="." />"""))
    }

    @Test
    fun signOutClearsTheRecentSearchesAndTheSeenList() {
        val dir = Files.createTempDirectory("traces").toFile()
        val history = SearchHistory(File(dir, SearchHistory.FILE_NAME))
        history.add("Đà Lạt")
        val seen = HistorySeen(File(dir, "history-seen"))
        seen.seeAll(listOf(Memory("a", 1L, "a.jpg")))
        AccountTraces(dir) { seen.forget() }.clear()
        assertTrue(SearchHistory(File(dir, SearchHistory.FILE_NAME)).entries.value.isEmpty())
        assertNull(seen.seen.value)
        assertNull(HistorySeen(File(dir, "history-seen")).seen.value)
    }
}
