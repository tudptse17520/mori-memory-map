package com.mori.memorymap.feature.plus

import com.mori.memorymap.designsystem.FlameLegend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FlameLegendTest {
    @Test
    fun `a legend is worn only once the best streak opened it`() {
        assertEquals(FlameLegend.Phoenix, wornLegend(FlameLegend.Phoenix, 7))
        assertEquals(FlameLegend.None, wornLegend(FlameLegend.Phoenix, 6))
        assertEquals(FlameLegend.None, wornLegend(FlameLegend.Aurora, 99))
        assertEquals(FlameLegend.Aurora, wornLegend(FlameLegend.Aurora, 365))
    }

    @Test
    fun `days left count down to zero and never below`() {
        assertEquals(23, FlameLegend.Galaxy.daysLeft(7))
        assertEquals(0, FlameLegend.Galaxy.daysLeft(30))
        assertEquals(0, FlameLegend.None.daysLeft(0))
    }

    @Test
    fun `legends open in rising order and each brings its own colours`() {
        val opens = FlameLegend.entries.map { it.unlockDays }
        assertEquals(opens.sorted(), opens)
        assertNull(FlameLegend.None.palette)
        FlameLegend.entries.drop(1).forEach { assertNotNull(it.palette) }
        assertEquals(FlameLegend.Frost, FlameLegend.of("Frost"))
        assertEquals(FlameLegend.None, FlameLegend.of("Dragon"))
    }
}
