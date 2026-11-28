package com.mori.memorymap.feature.plus.widget

import com.mori.memorymap.feature.memory.Capsule
import com.mori.memorymap.feature.memory.Memory
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryWidgetTest {
    private val zone: ZoneId = ZoneOffset.ofHours(7)
    private fun at(y: Int, m: Int, d: Int) = LocalDateTime.of(y, m, d, 12, 0).atZone(zone).toInstant().toEpochMilli()
    private fun memory(id: String, millis: Long, capsule: Capsule? = null) = Memory(id, millis, "$id.jpg", capsule = capsule)

    @Test
    fun `this day in an earlier year comes first, nearest year`() {
        val today = LocalDate.of(2026, 11, 13)
        val pick = widgetPick(listOf(memory("a", at(2023, 11, 13)), memory("b", at(2025, 11, 13)), memory("c", at(2026, 5, 1))), today, zone)
        assertTrue(pick is WidgetPick.OnThisDay)
        assertEquals("b", pick!!.memory.id)
        assertEquals(1, (pick as WidgetPick.OnThisDay).years)
    }

    @Test
    fun `otherwise the same memory all day, changing with the day, never a sleeping capsule`() {
        val list = (1..9).map { memory("m$it", at(2026, 1, it)) } + memory("asleep", at(2026, 2, 2), Capsule(1, 9_999_999_999_999))
        val day = LocalDate.of(2026, 11, 13)
        val first = widgetPick(list, day, zone)
        assertEquals(first, widgetPick(list.shuffled(), day, zone))
        val week = (0L until 7L).map { widgetPick(list, day.plusDays(it), zone)!!.memory.id }
        assertTrue(week.toSet().size > 1)
        assertTrue((0L until 60L).none { widgetPick(list, day.plusDays(it), zone)!!.memory.id == "asleep" })
        assertNull(widgetPick(emptyList(), day, zone))
    }
}
