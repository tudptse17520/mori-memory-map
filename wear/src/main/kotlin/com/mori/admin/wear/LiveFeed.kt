package com.mori.admin.wear

/**
 * What changed in Mori while the watch was looking (owner request 2026-11-14: "show the details when anything changes in
 * the mobile app"). The watch listens to profiles, reports and config/app; each new picture is compared with the last one
 * and every difference becomes a [Change] with its subject (a name, a report reason, a feature, a version, a title).
 * Pure and unit-tested; the screen turns a kind and a subject into words.
 */
data class Profile(val uid: String, val name: String, val activeDays: List<String>, val createdAt: Long?, val plusBadge: Boolean)

data class ReportDoc(val id: String, val reason: String, val kind: String, val status: String, val createdAt: Long)

/** The part of config/app the watch shows: maintenance, the lowest version allowed, paused features, the live notice. */
data class Control(
    val maintenance: Boolean = false,
    val minVersionCode: Int = 0,
    val paused: Set<String> = emptySet(),
    /** Title of the in-app notice when one is showing, else null. */
    val announcement: String? = null,
    val maintenanceWindow: MaintenanceWindow? = null,
)

data class MaintenanceWindow(val startsAt: Long, val endsAt: Long, val upgrade: Boolean) {
    fun active(now: Long) = now in startsAt until endsAt
    fun wire() = mapOf("startsAt" to startsAt, "endsAt" to endsAt, "kind" to if (upgrade) "upgrade" else "maintenance")

    companion object {
        fun parse(value: Any?): MaintenanceWindow? {
            val raw = value as? Map<*, *> ?: return null
            val start = raw["startsAt"] as? Long ?: return null
            val end = raw["endsAt"] as? Long ?: return null
            val kind = raw["kind"]
            return if (start >= 0 && end > start && end <= 253_402_300_799_999L && kind in setOf("maintenance", "upgrade"))
                MaintenanceWindow(start, end, kind == "upgrade") else null
        }
    }
}

/** One entry of the admin log (who did what on the page or a watch). */
data class LogEntry(val id: String, val at: Long, val by: String, val what: String)

/** [fromCache]: some part came from the phone's offline copy, not yet confirmed by the server. */
data class LiveSnapshot(val profiles: Map<String, Profile>, val reports: Map<String, ReportDoc>, val control: Control, val fromCache: Boolean = false)

enum class ChangeKind {
    Opened, NewProfile, PlusOn, NewReport, Resolved, Dismissed,
    MaintenanceOn, MaintenanceOff, UpdateRequired, UpdateCleared, FeaturePaused, FeatureResumed,
    AnnouncementOn, AnnouncementOff, AdminAction,
}

/** [subject] is a name, a report reason key, a feature key, a version code, a notice title or a log line. [key] dedupes. */
data class Change(val kind: ChangeKind, val subject: String, val at: Long, val key: String, val by: String? = null) {
    /** Changes worth a moment on screen when they arrive (not every person opening the app). */
    val important: Boolean get() = kind != ChangeKind.Opened
}

object LiveFeed {
    const val LIMIT = 30

    /** Everything that differs between two pictures of Mori, newest moment = [now]. */
    fun diff(old: LiveSnapshot, new: LiveSnapshot, today: String, now: Long): List<Change> {
        val out = mutableListOf<Change>()
        for ((uid, p) in new.profiles) {
            val before = old.profiles[uid]
            if (before == null) out += Change(ChangeKind.NewProfile, p.name, now, "new:$uid")
            if (today in p.activeDays && (before == null || today !in before.activeDays)) out += Change(ChangeKind.Opened, p.name, now, "open:$uid:$today")
            if (p.plusBadge && before?.plusBadge == false) out += Change(ChangeKind.PlusOn, p.name, now, "plus:$uid:$now")
        }
        for ((id, r) in new.reports) {
            val before = old.reports[id]
            if (before == null && r.status == "open") out += Change(ChangeKind.NewReport, r.reason, now, "report:$id")
            if (before != null && before.status != r.status) when (r.status) {
                "resolved" -> out += Change(ChangeKind.Resolved, r.reason, now, "done:$id:$now")
                "dismissed" -> out += Change(ChangeKind.Dismissed, r.reason, now, "skip:$id:$now")
            }
        }
        val a = old.control
        val b = new.control
        if (a.maintenance != b.maintenance) out += Change(if (b.maintenance) ChangeKind.MaintenanceOn else ChangeKind.MaintenanceOff, "", now, "maint:$now")
        if (a.minVersionCode != b.minVersionCode) out += if (b.minVersionCode > 0) Change(ChangeKind.UpdateRequired, b.minVersionCode.toString(), now, "ver:$now")
            else Change(ChangeKind.UpdateCleared, "", now, "ver:$now")
        (b.paused - a.paused).sorted().forEach { out += Change(ChangeKind.FeaturePaused, it, now, "pause:$it:$now") }
        (a.paused - b.paused).sorted().forEach { out += Change(ChangeKind.FeatureResumed, it, now, "resume:$it:$now") }
        if (a.announcement != b.announcement) out += if (b.announcement != null) Change(ChangeKind.AnnouncementOn, b.announcement, now, "ann:$now")
            else Change(ChangeKind.AnnouncementOff, a.announcement.orEmpty(), now, "ann:$now")
        return out
    }

    /** What the watch can tell at once when it opens: profiles and reports of the last day, and the admin log. */
    fun history(snap: LiveSnapshot, log: List<LogEntry>, now: Long): List<Change> {
        val since = now - DAY
        val out = mutableListOf<Change>()
        snap.profiles.values.filter { (it.createdAt ?: 0) >= since }.forEach { out += Change(ChangeKind.NewProfile, it.name, it.createdAt!!, "new:${it.uid}") }
        snap.reports.values.filter { it.createdAt >= since }.forEach { out += Change(ChangeKind.NewReport, it.reason, it.createdAt, "report:${it.id}") }
        log.filter { it.at >= now - 7 * DAY }.forEach { e ->
            out += Change(ChangeKind.AdminAction, e.what, e.at, "log:${e.id}", by = snap.profiles[e.by]?.name)
        }
        return out
    }

    /** New entries first, one per key, at most [LIMIT]. */
    fun merge(existing: List<Change>, add: List<Change>): List<Change> =
        (add + existing).distinctBy { it.key }.sortedByDescending { it.at }.take(LIMIT)

    private const val DAY = 86_400_000L
}
