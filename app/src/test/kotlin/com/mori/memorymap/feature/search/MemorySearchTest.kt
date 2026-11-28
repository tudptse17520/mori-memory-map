package com.mori.memorymap.feature.search

import com.mori.memorymap.feature.memory.Memory
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class MemorySearchTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private fun at(y: Int, m: Int, d: Int, h: Int = 12) = LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()
    private val beach = Memory("beach", at(2026, 6, 12), "beach.jpg", title = "Biển Nha Trang", note = "Buổi sáng đón nắng")
    private val night = Memory("night", at(2026, 10, 4, 21), "night.jpg", title = "Đêm Thủ Đức", note = null)
    private val plain = Memory("plain", at(2025, 10, 28), "plain.jpg")
    private val all = listOf(plain, beach, night)
    private fun ids(query: String) = (searchMemories(all, query, zone) as SearchOutcome.Results).memories.map { it.id }

    @Test
    fun blankQueriesAreIdleAndAnUnreadableStoreIsNotAnEmptyResult() {
        assertEquals(SearchOutcome.Idle, searchMemories(all, "", zone))
        assertEquals(SearchOutcome.Idle, searchMemories(all, "   ", zone))
        assertEquals(SearchOutcome.Idle, searchMemories(all, " - / ", zone))
        assertEquals(SearchOutcome.Unavailable, searchMemories(null, "biển", zone))
    }

    @Test
    fun matchingIgnoresCaseAndVietnameseMarks() {
        assertEquals(listOf("beach"), ids("BIỂN"))
        assertEquals(listOf("beach"), ids("bien nha trang"))
        assertEquals(listOf("night"), ids("dem thu duc")) // đ → d
        assertEquals(listOf("beach"), ids("đón NẮNG"))
        assertEquals("ky uc da luu", foldForSearch("  Ký ức — ĐÃ   lưu! "))
    }

    @Test
    fun everyWordMustMatchAndNothingMatchesIsAnEmptyResult() {
        assertEquals(emptyList<String>(), ids("biển đêm"))
        assertEquals(emptyList<String>(), ids("hà nội"))
    }

    @Test
    fun daysMatchInTheFormsPeopleTypeAndResultsAreNewestFirst() {
        assertEquals(listOf("night", "plain"), ids("tháng 10"))
        assertEquals(listOf("night"), ids("04/10/2026"))
        assertEquals(listOf("plain"), ids("28/10"))
        assertEquals(listOf("night", "beach"), ids("2026"))
        assertEquals(listOf("night", "beach", "plain"), ids("thg"))
    }

    @Test
    fun aVeryLongQueryIsCutAndStillSearched() {
        val long = "biển " + "x".repeat(10_000)
        // The cut keeps "biển" plus 195 'x' (one word that matches nothing): an empty result, quickly.
        assertEquals(emptyList<String>(), ids(long))
        assertEquals(listOf("beach"), ids("biển" + " ".repeat(10_000)))
        assertEquals(200, MAX_QUERY_LENGTH)
    }
}
