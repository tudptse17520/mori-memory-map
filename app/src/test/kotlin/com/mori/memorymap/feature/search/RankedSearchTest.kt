package com.mori.memorymap.feature.search

import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryLocation
import java.io.File
import java.nio.file.Files
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI17 E1: ranked, typo-tolerant search; highlights; suggestions; recent searches; speed. */
class RankedSearchTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private fun at(y: Int, m: Int, d: Int) = LocalDateTime.of(y, m, d, 12, 0).atZone(zone).toInstant().toEpochMilli()
    private val here = MemoryLocation(12.24, 109.19, 5f)
    private val nhaTrang = Memory("nt", at(2026, 6, 12), "nt.jpg", title = "Biển Nha Trang", location = here,
        placeName = "Nha Trang, Khánh Hòa")
    private val trangNote = Memory("note", at(2026, 9, 1), "n.jpg", title = "Cà phê sáng", note = "Nhắc tới Nha Trang")
    private val daLat = Memory("dl", at(2025, 11, 3), "dl.jpg", title = "Đà Lạt sương mù", location = MemoryLocation(11.94, 108.45, 5f),
        placeName = "Phường 1, Đà Lạt")
    private val symbols = Memory("sym", at(2026, 11, 3), "s.jpg", title = "C++ & \"quote\" 🌸", note = "")
    private val all = listOf(trangNote, nhaTrang, daLat, symbols)
    private fun ids(query: String) = rankMemories(all, query, zone).map { it.memory.id }

    @Test
    fun aTitleMatchRanksAboveANoteMatchAndAPhraseAboveScatteredWords() {
        assertEquals(listOf("nt", "note"), ids("nha trang"))
        assertEquals(listOf("nt", "note"), ids("Nha"))
    }

    @Test
    fun prefixesAndTyposAreFoundButShortWordsAndNumbersStayExact() {
        assertEquals(listOf("dl"), ids("suon")) // prefix of "sương"
        assertEquals(listOf("dl"), ids("suongg")) // one typo (6 letters)
        assertEquals(listOf("nt"), ids("bienn")) // one typo (5 letters)
        assertEquals(emptyList<String>(), ids("bein")) // a swap is two edits: more than 4 letters allow
        assertEquals(listOf("dl"), ids("da lat"))
        assertEquals(emptyList<String>(), ids("xyz"))
        // Numbers never match fuzzily: 2025 is not 2026.
        assertEquals(listOf("dl"), ids("2025"))
        assertEquals(listOf("sym", "dl"), ids("3/11"))
        assertEquals(listOf("sym", "dl"), ids("tháng 11"))
        assertEquals(0, allowedEdits("abc"))
        assertEquals(1, allowedEdits("bien"))
        assertEquals(2, allowedEdits("suongmu"))
        assertEquals(0, allowedEdits("2026"))
    }

    @Test
    fun editDistanceIsBoundedAndCorrect() {
        assertEquals(2, boundedEditDistance("bien", "bein", 2))
        assertEquals(1, boundedEditDistance("suongg", "suong", 1))
        assertEquals(3, boundedEditDistance("abc", "xyzw", 2)) // > limit: limit + 1
        assertEquals(0, boundedEditDistance("", "", 0))
    }

    @Test
    fun specialCharactersEmptyAndVeryLongQueriesAreSafe() {
        assertEquals(listOf("sym"), ids("c++ quote"))
        assertEquals(emptyList<String>(), ids("🌸")) // no letters or digits: nothing to match
        assertEquals(SearchOutcome.Idle, searchMemories(all, "   \n\t", zone))
        assertEquals(emptyList<String>(), ids("a".repeat(100_000)))
    }

    @Test
    fun matchedTitleWordsAreMarkedInTheOriginalText() {
        val title = "Biển Nha Trang"
        assertEquals(listOf(5..7, 9..13), highlightRanges(title, "nha trang"))
        assertEquals(listOf(0..3), highlightRanges(title, "BIEN"))
        assertEquals(emptyList<IntRange>(), highlightRanges(title, "bein")) // a typo match is not marked
        assertEquals(emptyList<IntRange>(), highlightRanges(title, ""))
    }

    @Test
    fun suggestionsComeFromTheUsersOwnPlacesAndYears() {
        assertEquals(listOf("Nha Trang", "Phường 1", "2026", "2025"), searchSuggestions(all, zone))
        assertEquals(emptyList<String>(), searchSuggestions(emptyList(), zone))
        assertEquals(emptyList<String>(), searchSuggestions(null, zone))
    }

    @Test
    fun recentSearchesAreKeptNewestFirstWithoutDuplicatesAndClearable() {
        val dir = Files.createTempDirectory("mori-history").toFile()
        try {
            val file = File(dir, "search-history")
            val history = SearchHistory(file, limit = 3)
            history.add("Nha Trang")
            history.add("  ")
            history.add("đà lạt")
            history.add("nha trang") // same folded words: moves to the top
            history.add("2026")
            assertEquals(listOf("2026", "nha trang", "đà lạt"), history.entries.value)
            assertEquals(listOf("2026", "nha trang", "đà lạt"), SearchHistory(file, limit = 3).entries.value)
            history.clear()
            assertTrue(history.entries.value.isEmpty())
            assertFalse(file.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun fiveThousandMemoriesAreSearchedQuickly() {
        val words = listOf("Biển", "Núi", "Sông", "Phố cổ", "Cà phê", "Chợ đêm", "Đồi chè", "Hồ", "Đảo", "Ruộng")
        val many = (0 until 5_000).map { i ->
            Memory("m$i", at(2020 + i % 7, 1 + i % 12, 1 + i % 28), "m$i.jpg", title = "${words[i % 10]} $i",
                note = "Ghi chú số $i về ${words[(i * 7) % 10]}", placeName = if (i % 3 == 0) "Quận ${i % 12}, Hồ Chí Minh" else null,
                location = if (i % 3 == 0) here else null)
        }
        rankMemories(many, "bien", zone) // warm-up (JIT)
        val start = System.nanoTime()
        val hits = rankMemories(many, "cho dem 2024", zone)
        val ms = (System.nanoTime() - start) / 1_000_000
        assertTrue("found something", hits.isNotEmpty())
        assertTrue("5 000 memories in $ms ms", ms < 1_500)
    }
}
