package com.mori.memorymap.feature.more

import com.mori.memorymap.feature.memory.Memory
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** UI20 5: Yearly Recap 39–43 from this device's memories only. */
class YearRecapTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private fun at(y: Int, m: Int, d: Int) = LocalDateTime.of(y, m, d, 12, 0).atZone(zone).toInstant().toEpochMilli()
    private fun memory(id: String, millis: Long, place: String? = null, favorite: Boolean = false) =
        Memory(id, millis, "$id.jpg", placeName = place, favorite = favorite)

    @Test
    fun theRecapPicksTheYearsPlacePhotosAndEnds() {
        val list = listOf(
            memory("a", at(2026, 1, 3), "Đà Lạt"), memory("b", at(2026, 3, 9), "Đà Lạt", favorite = true),
            memory("c", at(2026, 3, 20), "Huế"), memory("d", at(2026, 12, 30)), memory("old", at(2025, 6, 1), "Đà Lạt"),
        )
        val recap = yearRecap(list, 2026, zone)
        assertEquals(4, recap.stats.memories)
        assertEquals("Đà Lạt", recap.topPlace)
        assertEquals(2, recap.topPlaceCount)
        assertEquals(listOf("b", "d", "c", "a"), recap.highlights.map { it.id }) // favourites first, then newest
        assertEquals("a", recap.first?.id)
        assertEquals("d", recap.last?.id)
        assertEquals(listOf(RecapPage.Cover, RecapPage.Months, RecapPage.Places, RecapPage.Favorites, RecapPage.Closing),
            recapPages(recap))
    }

    @Test
    fun anEmptyYearIsACoverAndAClosingPage() {
        val recap = yearRecap(listOf(memory("old", at(2025, 6, 1))), 2026, zone)
        assertNull(recap.topPlace)
        assertEquals(listOf(RecapPage.Cover, RecapPage.Closing), recapPages(recap))
    }
}
