package com.mori.memorymap.feature.friends

import android.content.Context
import com.mori.memorymap.feature.cloud.CloudServices
import java.time.LocalDate
import java.time.ZoneId

/**
 * The days a signed-in person opened Mori, for the owner's admin console (owner decision 2026-11-14: Mori Admin with
 * real data). Only calendar dates ("2026-11-14"), at most [KEEP] of them, on the person's own profile document
 * users/{uid}.activeDays; no time of day, no place, nothing about what they did. It gives active people per day,
 * per week and per month, and how many come back, without any analytics SDK. Deleting the account deletes it.
 */
object ActiveDays {
    const val KEEP = 35
    private val DAY = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    /** The list to write after [today], or null when [today] is already in it (nothing to write). */
    fun next(current: List<String>?, today: String): List<String>? {
        require(DAY.matches(today))
        val days = current.orEmpty().filter { DAY.matches(it) }.toSortedSet()
        if (today in days) return null
        days += today
        return days.toList().takeLast(KEEP)
    }

    fun today(zone: ZoneId = ZoneId.systemDefault()): String = LocalDate.now(zone).toString()

    /**
     * Writes today once per day per account; signed out, offline or failing, it tries again at the next start or
     * sign-in (UI21: it is also run when someone signs in, so a new account reaches Mori Admin at once, and it is kept
     * per account, so a second account on this phone the same day is not skipped).
     */
    suspend fun sync(context: Context) {
        val prefs = context.getSharedPreferences("mori-active-days", Context.MODE_PRIVATE)
        val uid = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() ?: return
        val key = lastKey(uid)
        val today = today()
        if (prefs.getString(key, null) == today) return
        val friends = runCatching { CloudServices.of(context).friends }.getOrNull() ?: return
        if (friends.markActive(today) is FriendsResult.Ok) prefs.edit().putString(key, today).apply()
    }

    /** The preference that holds the last day written for [uid]. Pure. */
    fun lastKey(uid: String): String = "last:$uid"
}
