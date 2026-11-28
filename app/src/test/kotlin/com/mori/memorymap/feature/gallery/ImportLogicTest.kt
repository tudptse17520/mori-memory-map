package com.mori.memorymap.feature.gallery

import com.mori.memorymap.feature.memory.MemoryLocation
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI14 B4/B5: C.3 time chips, selection, C.4 summary and the API 26–28 thumbnail sample size. */
class ImportLogicTest {
    private val hcm = ZoneId.of("Asia/Ho_Chi_Minh")
    private fun at(y: Int, m: Int, d: Int, h: Int = 12, zone: ZoneId = hcm) =
        LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()

    // Wednesday 2026-11-04, 12:00 in Ho Chi Minh City.
    private val now = at(2026, 11, 4)
    private val photos = listOf(
        LibraryPhoto(1, "u1", at(2026, 11, 4, 8)), // today
        LibraryPhoto(2, "u2", at(2026, 11, 2, 9)), // Monday this week
        LibraryPhoto(3, "u3", at(2026, 11, 1, 23)), // Sunday: last week, this month
        LibraryPhoto(4, "u4", at(2026, 10, 31)), // last month
        LibraryPhoto(5, "u5", at(2026, 11, 9)), // in the future (wrong camera clock)
    )

    private fun ids(chip: TimeChip, zone: ZoneId = hcm) = filterByTime(photos, chip, now, zone).map { it.id }

    @Test
    fun chipsFilterByTheDayTakenInTheDeviceZone() {
        assertEquals(listOf(1L), ids(TimeChip.Today))
        assertEquals(listOf(1L, 2L), ids(TimeChip.ThisWeek))
        assertEquals(listOf(1L, 2L, 3L), ids(TimeChip.ThisMonth))
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), ids(TimeChip.All))
    }

    @Test
    fun theZoneDecidesTheDay() {
        // 2026-11-01 23:00 in HCMC is 2026-11-01 16:00 UTC: still Sunday, and in UTC "now" is still Wednesday.
        val utc = ZoneId.of("UTC")
        assertEquals(listOf(1L, 2L), ids(TimeChip.ThisWeek, utc))
        // Just after midnight in HCMC is the previous day in UTC.
        val early = LibraryPhoto(9, "u9", at(2026, 11, 4, 0) + 60_000)
        assertEquals(listOf(9L), filterByTime(listOf(early), TimeChip.Today, now, hcm).map { it.id })
        assertEquals(emptyList<Long>(), filterByTime(listOf(early), TimeChip.Today, now, utc).map { it.id })
    }

    @Test
    fun theSelectionCountsInTapOrderAndKeepsAcrossChips() {
        var selection = PhotoSelection()
        assertFalse(selection.canContinue)
        selection = selection.toggle(3).toggle(1).toggle(3).toggle(4)
        assertEquals(listOf(1L, 4L), selection.ids)
        assertEquals(2, selection.count)
        assertTrue(selection.canContinue)
        assertTrue(1L in selection)
        assertEquals(listOf(4L), selection.retain(setOf(4L, 5L)).ids) // photo 1 left the library
    }

    @Test
    fun theSuggestionCountsPhotosDaysAndPlacesAndTakesTheEarliest() {
        val dalat = MemoryLocation(11.9404, 108.4583, null)
        val nearDalat = MemoryLocation(11.9412, 108.4579, null) // same ~1 km cell
        val lake = MemoryLocation(11.9800, 108.4500, null)
        val chosen = photos.take(4)
        val facts = mapOf(1L to PhotoFacts(null, dalat), 2L to PhotoFacts(at(2026, 11, 2, 7), nearDalat),
            3L to PhotoFacts(null, null), 4L to PhotoFacts(null, lake))
        val s = suggestionOf(chosen, facts, hcm)!!
        assertEquals(4, s.photos)
        assertEquals(4, s.days)
        assertEquals(2, s.places)
        assertEquals(at(2026, 10, 31), s.createdAtMillis) // photo 4 is the earliest
        assertEquals(lake, s.location) // the earliest photo that has a location
        assertNull(suggestionOf(emptyList(), emptyMap(), hcm))
        val none = suggestionOf(listOf(photos[0]), emptyMap(), hcm)!!
        assertEquals(0, none.places)
        assertNull(none.location)
    }

    @Test
    fun theSampleSizeKeepsTheLongerSideAtLeastTheTarget() {
        assertEquals(1, sampleSizeFor(300, 200, 360))
        assertEquals(8, sampleSizeFor(4000, 3000, 360))
        assertEquals(4, sampleSizeFor(2000, 1500, 360))
        assertEquals(8, sampleSizeFor(3000, 4000, 360))
        assertEquals(1, sampleSizeFor(0, 0, 360))
    }

    @Test
    fun aPhotoCellSaysWhetherItIsChosen() {
        assertEquals(com.mori.memorymap.R.string.import_photo_chosen, photoCellState(selected = true))
        assertEquals(com.mori.memorymap.R.string.import_photo_not_chosen, photoCellState(selected = false))
        val strings = java.io.File(System.getProperty("user.dir"), "src/main/res/values/strings.xml").readText()
        assertTrue(strings.contains("<string name=\"import_photo_chosen\">Đã chọn</string>"))
        assertTrue(strings.contains("<string name=\"import_photo_not_chosen\">Chưa chọn</string>"))
        // The cell keeps one accessible node: label, state and checkbox together (no fake description child).
        val screen = java.io.File(System.getProperty("user.dir"),
            "src/main/kotlin/com/mori/memorymap/feature/gallery/ImportScreen.kt").readText()
        assertTrue(Regex("""\.toggleable\(selected, role = Role\.Checkbox, onValueChange = \{ onToggle\(\) \}\)\s*""" +
            """\.clearAndSetSemantics \{ contentDescription = label; stateDescription = state \}""").containsMatchIn(screen))
    }
}
