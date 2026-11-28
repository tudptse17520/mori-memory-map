package com.mori.memorymap.feature.profile

import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** UI20.F: Birthday 485:203, 488:277… and the Avatar crop 486:246…. */
class ProfileExtrasTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val today = LocalDate.of(2026, 11, 9)

    @Test
    fun birthdayProblemsFollowTheFrames() {
        assertEquals(BirthdayProblem.Missing, birthdayProblem(0, 3, 2000, today))
        assertEquals(BirthdayProblem.Missing, birthdayProblem(3, 0, 2000, today))
        assertEquals(BirthdayProblem.Missing, birthdayProblem(3, 3, 0, today))
        assertEquals(BirthdayProblem.Invalid, birthdayProblem(31, 4, 2000, today))
        assertEquals("the frame's own example", BirthdayProblem.Leap, birthdayProblem(29, 2, 2003, today))
        assertNull(birthdayProblem(29, 2, 2004, today))
        assertEquals(BirthdayProblem.Future, birthdayProblem(10, 11, 2026, today))
        assertNull("today is allowed", birthdayProblem(9, 11, 2026, today))
    }

    @Test
    fun steppersStayInRangeAndCanReturnToUnchosen() {
        assertEquals("from the empty day, minus goes to the end", 31, stepDay(0, -1))
        assertEquals(1, stepDay(0, 1))
        assertEquals("the day goes round", 1, stepDay(31, 1))
        assertEquals(31, stepDay(1, -1))
        assertEquals(1, stepMonth(12, 1))
        assertEquals(12, stepMonth(1, -1))
        assertEquals(BIRTHDAY_START_YEAR, stepYear(0, 1, 2026))
        assertEquals(BIRTHDAY_START_YEAR, stepYear(0, -1, 2026))
        assertEquals("never a future year", 2026, stepYear(2026, 1, 2026))
        assertEquals(0, stepYear(BIRTHDAY_FIRST_YEAR, -1, 2026))
    }

    @Test
    fun aBirthdaySurvivesAndAWrongFileIsNothing() {
        val dir = File(folder.root, "p")
        val store = ProfileExtrasStore(dir).also { it.load() }
        assertTrue(store.saveBirthday(Birthday(9, 11, 2000)))
        assertEquals(Birthday(9, 11, 2000), ProfileExtrasStore(dir).also { it.load() }.birthday.value)
        assertNull(BirthdayCodec.decode("31 4 2000"))
        assertNull(BirthdayCodec.decode("hello"))
        assertNull(BirthdayCodec.decode(null))
    }

    @Test
    fun clearingForgetsBothForTheNextAccount() {
        val dir = File(folder.root, "p")
        val store = ProfileExtrasStore(dir).also { it.load() }
        store.saveBirthday(Birthday(1, 1, 2000))
        assertTrue(store.saveAvatar(byteArrayOf(1, 2, 3)))
        assertTrue(store.avatarVersion.value != 0L)
        store.clear()
        assertNull(store.birthday.value)
        assertEquals(0L, store.avatarVersion.value)
        assertFalse(dir.exists())
    }

    @Test
    fun theCropIsTheCentredSquareWhenNothingMoved() {
        assertEquals(AvatarCrop(100, 0, 400), avatarCrop(600, 400, 300f, 1f, 0f, 0f))
        assertEquals(AvatarCrop(0, 100, 400), avatarCrop(400, 600, 300f, 1f, 0f, 0f))
    }

    @Test
    fun zoomShrinksTheSquareAroundTheCentre() {
        assertEquals(AvatarCrop(150, 50, 200), avatarCrop(500, 300, 300f, 1.5f, 0f, 0f))
    }

    @Test
    fun theSquareNeverLeavesTheImage() {
        val pan = maxAvatarPan(600, 400, 300f, 1f)
        assertEquals(75f, pan, 0.01f)
        assertEquals("dragged fully right shows the left edge", 0, avatarCrop(600, 400, 300f, 1f, pan, 0f).left)
        assertEquals(200, avatarCrop(600, 400, 300f, 1f, -pan, 0f).left)
        assertEquals("a square side cannot move", 0f, maxAvatarPan(400, 600, 300f, 1f), 0.01f)
        assertEquals(0, avatarCrop(600, 400, 300f, 1f, 9999f, 0f).left)
    }
}
