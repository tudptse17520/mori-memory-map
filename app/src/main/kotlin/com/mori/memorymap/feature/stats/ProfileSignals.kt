package com.mori.memorymap.feature.stats

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.mori.memorymap.BuildConfig
import com.mori.memorymap.feature.cloud.CloudServices
import com.mori.memorymap.feature.friends.FriendsResult
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryStores
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What Mori Admin shows about a signed-in person besides the days they opened Mori (owner decision 2026-11-15: "Thiết
 * bị & phiên bản", "Số lượng ký ức", Crashlytics). All of it sits on the person's own profile document users/{uid} and
 * goes away with the account:
 * - device: phone model, Android version, Mori version, language;
 * - stats: how many memories, photos, videos, spoken notes, written notes, memories with a place, time capsules, and
 *   the space they take on the phone. Counts only: no title, note, photo, place or time ever leaves for this;
 * - health: per day and Mori version, how many times Mori was opened (sessions), crashed and froze (ANR), read from
 *   Android's own record of how the app last ended. 35 days kept.
 * Written at most when something changed, never more than the rules allow (see firebase/firestore.rules validUser).
 */
data class DeviceInfo(val model: String, val android: Int, val appVersion: String, val appCode: Int, val lang: String) {
    fun toMap(): Map<String, Any> = mapOf("model" to model, "android" to android, "appVersion" to appVersion, "appCode" to appCode, "lang" to lang)
}

data class MemoryStats(
    val memories: Int = 0, val photos: Int = 0, val videos: Int = 0, val voice: Int = 0, val notes: Int = 0,
    val places: Int = 0, val capsules: Int = 0, val storageKb: Long = 0,
) {
    fun toMap(): Map<String, Any> = mapOf("memories" to memories, "photos" to photos, "videos" to videos, "voice" to voice,
        "notes" to notes, "places" to places, "capsules" to capsules, "storageKb" to storageKb)
}

/** Sessions, crashes and freezes to add, by health key "yyyy-MM-dd_versionCode". */
data class HealthDelta(val sessions: Map<String, Long> = emptyMap(), val crashes: Map<String, Long> = emptyMap(), val anrs: Map<String, Long> = emptyMap()) {
    val isEmpty: Boolean get() = sessions.isEmpty() && crashes.isEmpty() && anrs.isEmpty()
    val keys: Set<String> get() = sessions.keys + crashes.keys + anrs.keys
    operator fun plus(o: HealthDelta) = HealthDelta(sum(sessions, o.sessions), sum(crashes, o.crashes), sum(anrs, o.anrs))
    private fun sum(a: Map<String, Long>, b: Map<String, Long>) = (a.keys + b.keys).associateWith { (a[it] ?: 0) + (b[it] ?: 0) }.filterValues { it > 0 }
}

object ProfileSignals {
    const val KEEP_DAYS = 35L
    const val MAX_HEALTH_KEYS = 60
    /** A new session after this long in the background (the usual 30 minutes). */
    const val SESSION_GAP_MILLIS = 30 * 60_000L
    private val KEY = Regex("^\\d{4}-\\d{2}-\\d{2}_\\d{1,7}$")

    fun healthKey(day: LocalDate, appCode: Int) = "${day}_$appCode"

    fun countMemories(list: List<Memory>, size: (Memory) -> Long): MemoryStats = MemoryStats(
        memories = list.size,
        photos = list.sumOf { it.photoFiles.size },
        videos = list.count { it.videoFile != null },
        voice = list.count { it.voice != null },
        notes = list.count { !it.note.isNullOrBlank() },
        places = list.count { it.location != null },
        capsules = list.count { it.capsule != null },
        storageKb = list.sumOf(size) / 1024,
    )

    /** Health keys to delete before adding [delta]: older than [KEEP_DAYS], then the oldest beyond [MAX_HEALTH_KEYS]. */
    fun prune(existing: Set<String>, delta: HealthDelta, today: LocalDate): Set<String> {
        val cutoff = today.minusDays(KEEP_DAYS - 1).toString()
        val valid = existing.filter { KEY.matches(it) }
        val old = existing.filter { !KEY.matches(it) || it.substringBefore('_') < cutoff }.toSet()
        val kept = (valid.toSet() - old + delta.keys).sortedBy { it.substringBefore('_') }
        val over = (kept.size - MAX_HEALTH_KEYS).coerceAtLeast(0)
        return old + kept.take(over).filter { it in existing }
    }

    /** Crashes and freezes from Android's exit records newer than [since]; [codeAt] gives the version at that moment. */
    fun exits(records: List<Pair<Long, Int>>, since: Long, zone: ZoneId, codeAt: (Long) -> Int): HealthDelta {
        val crashes = mutableMapOf<String, Long>()
        val anrs = mutableMapOf<String, Long>()
        for ((at, reason) in records) {
            if (at <= since) continue
            val key = healthKey(Instant.ofEpochMilli(at).atZone(zone).toLocalDate(), codeAt(at))
            when (reason) {
                ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE -> crashes.merge(key, 1L, Long::plus)
                ApplicationExitInfo.REASON_ANR -> anrs.merge(key, 1L, Long::plus)
            }
        }
        return HealthDelta(crashes = crashes, anrs = anrs)
    }

    fun device(context: Context): DeviceInfo {
        val maker = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val model = Build.MODEL.orEmpty().let { if (it.startsWith(maker, ignoreCase = true)) it else "$maker $it" }.trim().take(60).ifEmpty { "Android" }
        val lang = context.resources.configuration.locales[0].language.take(10).ifEmpty { "vi" }
        return DeviceInfo(model, Build.VERSION.SDK_INT, BuildConfig.VERSION_NAME.take(20), BuildConfig.VERSION_CODE, lang)
    }

    // ---- The running app: one session per open after 30 minutes away; exit records once per start.

    private fun prefs(context: Context) = context.getSharedPreferences("mori-profile-signals", Context.MODE_PRIVATE)

    /** The app came to the front: counts a session when it is the first in [SESSION_GAP_MILLIS]. */
    fun onForeground(context: Context, now: Long = System.currentTimeMillis()) {
        val p = prefs(context)
        val last = p.getLong("lastSeen", 0L)
        val e = p.edit().putLong("lastSeen", now)
        if (now - last > SESSION_GAP_MILLIS) {
            val key = healthKey(LocalDate.now(), BuildConfig.VERSION_CODE)
            e.putLong("s:$key", p.getLong("s:$key", 0L) + 1)
        }
        e.apply()
    }

    /** The app went to the background: the next session starts 30 minutes from now. */
    fun onBackground(context: Context, now: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong("lastSeen", now).apply()
    }

    private fun pending(context: Context): HealthDelta {
        val all = prefs(context).all
        fun pick(prefix: String) = all.filterKeys { it.startsWith(prefix) }.mapKeys { it.key.removePrefix(prefix) }
            .mapValues { (it.value as? Long) ?: 0L }.filterValues { it > 0 }
        return HealthDelta(pick("s:"), pick("c:"), pick("a:"))
    }

    private fun collectExits(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val p = prefs(context)
        val since = p.getLong("exitsSince", -1L)
        val am = context.getSystemService(ActivityManager::class.java) ?: return
        val records = runCatching { am.getHistoricalProcessExitReasons(context.packageName, 0, 32) }.getOrNull().orEmpty()
        val newest = records.maxOfOrNull { it.timestamp } ?: since
        // First run of this feature: earlier exits are history from before it, not counted.
        if (since >= 0) {
            val updated = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrDefault(0L)
            val before = p.getInt("prevCode", BuildConfig.VERSION_CODE)
            val delta = exits(records.map { it.timestamp to it.reason }, since, ZoneId.systemDefault()) { at -> if (at < updated) before else BuildConfig.VERSION_CODE }
            val e = p.edit()
            delta.crashes.forEach { (k, v) -> e.putLong("c:$k", p.getLong("c:$k", 0L) + v) }
            delta.anrs.forEach { (k, v) -> e.putLong("a:$k", p.getLong("a:$k", 0L) + v) }
            e.apply()
        }
        p.edit().putLong("exitsSince", maxOf(newest, since, 0L)).putInt("prevCode", BuildConfig.VERSION_CODE).apply()
    }

    /** Sends what changed; signed out, offline or refused, everything waits for the next start. */
    suspend fun sync(context: Context) {
        val app = context.applicationContext
        collectExits(app)
        val cloud = runCatching { CloudServices.of(app) }.getOrNull() ?: return
        val uid = cloud.uid() ?: return
        val repo = MemoryStores.of(app, uid).memories
        val list = withTimeoutOrNull(5_000) { repo.memories.filterNotNull().first() } ?: return
        val stats = countMemories(list) { m -> (repo.photos(m) + listOfNotNull(repo.video(m), repo.voice(m))).sumOf { f -> f.length() } }
        val device = device(app)
        val delta = pending(app)
        val p = prefs(app)
        // Per account (UI21): a second account signed in on this phone gets its own signals, not "already sent".
        val fingerprint = "$uid|${device.toMap()}|${stats.toMap()}"
        if (delta.isEmpty && p.getString("sent", null) == fingerprint) return
        if (cloud.uid() != uid) return
        if (cloud.friends.writeSignals(device, stats, delta, LocalDate.now()) is FriendsResult.Ok) {
            val e = p.edit().putString("sent", fingerprint)
            // Take away what was sent (a session counted meanwhile stays); a counter at zero is removed.
            fun sent(prefix: String, m: Map<String, Long>) = m.forEach { (k, v) ->
                val left = p.getLong("$prefix$k", 0L) - v
                if (left > 0) e.putLong("$prefix$k", left) else e.remove("$prefix$k")
            }
            sent("s:", delta.sessions); sent("c:", delta.crashes); sent("a:", delta.anrs)
            e.apply()
        }
    }
}
