package com.mori.memorymap.feature.profile

import android.content.Context
import androidx.compose.runtime.Immutable
import java.io.File
import java.io.IOException
import java.time.DateTimeException
import java.time.LocalDate
import java.time.Year
import java.util.concurrent.Executor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class Birthday(val day: Int, val month: Int, val year: Int)

/** Why a birthday cannot be saved; the order is the order the frames explain it (488:277, 488:317, 488:297, 488:337). */
enum class BirthdayProblem { Missing, Leap, Invalid, Future }

/** Null when [day]/[month]/[year] can be saved. 0 means "not chosen" (485:203). Pure. */
fun birthdayProblem(day: Int, month: Int, year: Int, today: LocalDate): BirthdayProblem? {
    if (day == 0 || month == 0 || year == 0) return BirthdayProblem.Missing
    if (month == 2 && day == 29 && !Year.isLeap(year.toLong())) return BirthdayProblem.Leap
    val date = try {
        LocalDate.of(year, month, day)
    } catch (_: DateTimeException) {
        return BirthdayProblem.Invalid
    }
    return if (date.isAfter(today)) BirthdayProblem.Future else null
}

const val BIRTHDAY_FIRST_YEAR = 1900

/** The first year offered when stepping away from "not chosen": a middle value, so few taps are needed. */
const val BIRTHDAY_START_YEAR = 2000

/** One stepper press. Below the first value is "not chosen" again; never past the last. Pure. */
/** Day 1…31 going round (owner 2026-11-11: the ends felt stuck); from "—", + gives 1 and − gives 31. Pure. */
fun stepDay(current: Int, delta: Int): Int = cycle(current, delta, 31)

/** Month 1…12 going round, like the day. Pure. */
fun stepMonth(current: Int, delta: Int): Int = cycle(current, delta, 12)

private fun cycle(current: Int, delta: Int, last: Int): Int {
    if (current == 0) return if (delta >= 0) 1 else last
    return Math.floorMod(current - 1 + delta, last) + 1
}

fun stepYear(current: Int, delta: Int, thisYear: Int): Int = when {
    current == 0 -> BIRTHDAY_START_YEAR
    current + delta < BIRTHDAY_FIRST_YEAR -> 0
    else -> (current + delta).coerceAtMost(thisYear)
}

/**
 * Today is [birthday]'s day (owner request 2026-11-12: a celebration on the user's birthday). Someone born on 29
 * February is celebrated on 28 February in years without a 29th. Pure.
 */
fun isBirthdayToday(birthday: Birthday?, today: LocalDate): Boolean {
    if (birthday == null) return false
    if (birthday.month == 2 && birthday.day == 29 && !today.isLeapYear) return today.monthValue == 2 && today.dayOfMonth == 28
    return today.monthValue == birthday.month && today.dayOfMonth == birthday.day
}

/** The celebration shows on the birthday, once a year: not again after it was seen [celebratedYear]. Pure. */
fun shouldCelebrateBirthday(birthday: Birthday?, today: LocalDate, celebratedYear: Int?): Boolean =
    isBirthdayToday(birthday, today) && celebratedYear != today.year

/** The age turned today, when the birth year is known and sensible; null otherwise (the year stays private). Pure. */
fun ageTurned(birthday: Birthday?, today: LocalDate): Int? =
    birthday?.year?.takeIf { it in 1900..today.year }?.let { today.year - it }?.takeIf { it in 1..130 }

internal object BirthdayCodec {
    fun encode(value: Birthday) = "${value.day} ${value.month} ${value.year}"

    /** Null for anything but three numbers that make a real date. */
    fun decode(text: String?): Birthday? {
        val parts = text?.trim()?.split(' ')?.map { it.toIntOrNull() ?: return null } ?: return null
        if (parts.size != 3) return null
        return try {
            LocalDate.of(parts[2], parts[1], parts[0])
            Birthday(parts[0], parts[1], parts[2])
        } catch (_: DateTimeException) {
            null
        }
    }
}

/**
 * The account's avatar and birthday on this device. Since 2026-11-16 (owner: friends see each other's photo) a small
 * copy of the avatar goes to the profile friends read, and the birthday's day and month too while [birthdayFriends]
 * is on ([ProfileCloudSync]); the year never leaves the phone. Removed at sign-out and account deletion ([clear]).
 */
class ProfileExtrasStore(private val dir: File, private val background: Executor = Executor { it.run() }) {
    private val birthdayState = MutableStateFlow<Birthday?>(null)
    val birthday: StateFlow<Birthday?> = birthdayState.asStateFlow()

    /** A number that changes with each new avatar: image caches key on it. 0 when there is none. */
    private val avatarState = MutableStateFlow(0L)
    val avatarVersion: StateFlow<Long> = avatarState.asStateFlow()

    val avatarFile: File get() = File(dir, "avatar.jpg")
    private val birthdayFile get() = File(dir, "birthday")
    private val birthdayFriendsFile get() = File(dir, "birthday-friends")

    /** Friends see the day and month of the birthday (never the year). Off unless the person turns it on. */
    private val birthdayFriendsState = MutableStateFlow(false)
    val birthdayFriends: StateFlow<Boolean> = birthdayFriendsState.asStateFlow()

    /** Turns [birthdayFriends] on or off; false when it could not be stored. Call off the main thread. */
    fun setBirthdayFriends(on: Boolean): Boolean = try {
        dir.mkdirs()
        if (on) replace(birthdayFriendsFile) { it.writeText("on") } else birthdayFriendsFile.delete()
        birthdayFriendsState.value = on
        true
    } catch (_: IOException) {
        false
    }
    private val celebratedFile get() = File(dir, "birthday-celebrated")

    /** The year the birthday celebration was last seen on this device (null: never). */
    private val celebratedState = MutableStateFlow<Int?>(null)
    val celebratedYear: StateFlow<Int?> = celebratedState.asStateFlow()

    /** The celebration was seen this [year]: it does not show again until next year. */
    fun markCelebrated(year: Int) {
        celebratedState.value = year
        background.execute {
            try {
                dir.mkdirs()
                replace(celebratedFile) { it.writeText(year.toString()) }
            } catch (_: IOException) {
                // Seen again next launch at worst.
            }
        }
    }

    fun load() = background.execute {
        birthdayState.value = try {
            BirthdayCodec.decode(if (birthdayFile.isFile) birthdayFile.readText() else null)
        } catch (_: IOException) {
            null
        }
        avatarState.value = if (avatarFile.isFile) avatarFile.lastModified() else 0L
        birthdayFriendsState.value = birthdayFriendsFile.isFile
        celebratedState.value = try {
            if (celebratedFile.isFile) celebratedFile.readText().trim().toIntOrNull() else null
        } catch (_: IOException) {
            null
        }
    }

    /** Returns whether the birthday is on disk; the old one stays when it is not. Call off the main thread. */
    fun saveBirthday(value: Birthday): Boolean = try {
        dir.mkdirs()
        replace(birthdayFile) { it.writeText(BirthdayCodec.encode(value)) }
        birthdayState.value = value
        true
    } catch (_: IOException) {
        false
    }

    /** Puts [bytes] in place of the avatar, whole or not at all. Call off the main thread. */
    fun saveAvatar(bytes: ByteArray): Boolean = try {
        dir.mkdirs()
        replace(avatarFile) { it.writeBytes(bytes) }
        avatarState.value = System.currentTimeMillis()
        true
    } catch (_: IOException) {
        false
    }

    fun removeAvatar() = background.execute {
        avatarFile.delete()
        avatarState.value = 0L
    }

    fun clear() {
        birthdayState.value = null
        birthdayFriendsState.value = false
        celebratedState.value = null
        avatarState.value = 0L
        background.execute { dir.deleteRecursively() }
    }

    private fun replace(target: File, write: (File) -> Unit) {
        val partial = File(target.parentFile, target.name + ".tmp")
        write(partial)
        if (!partial.renameTo(target)) {
            target.delete()
            if (!partial.renameTo(target)) throw IOException("replace failed")
        }
    }

    companion object {
        @Volatile
        private var instance: ProfileExtrasStore? = null

        fun of(context: Context): ProfileExtrasStore = instance ?: synchronized(this) {
            instance ?: ProfileExtrasStore(File(context.applicationContext.filesDir, "profile"), Dispatchers.IO.asExecutor())
                .also { instance = it; it.load() }
        }
    }
}
