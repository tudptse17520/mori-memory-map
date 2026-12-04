package com.mori.memorymap.feature.control

import android.content.Context
import com.google.firebase.firestore.ListenerRegistration
import com.mori.memorymap.feature.cloud.MoriFirestore
import com.mori.memorymap.feature.plus.PlusDestination
import com.mori.memorymap.feature.timeline.PublishedCalendarOccasion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * What the owner's Mori Admin tells every copy of the app (owner request 2026-11-14: manage the app from anywhere).
 * One Firestore document, config/app, that anyone may read and only an admin may write (firebase/firestore.rules).
 * The app listens while it is open, so a change shows within seconds; the last value is kept for offline starts.
 */
data class AppControl(
    val maintenance: Boolean = false,
    val maintenanceMessage: String? = null,
    /** Builds below this version code must update before use; 0 = no minimum. */
    val minVersionCode: Int = 0,
    /** Mori+ features turned off by the admin; absent means on. */
    val flags: Map<String, Boolean> = emptyMap(),
    val announcement: Announcement? = null,
    val maintenanceWindow: MaintenanceWindow? = null,
    val calendarOccasions: List<PublishedCalendarOccasion> = emptyList(),
) {
    fun enabled(key: String): Boolean = flags[key] ?: true
    fun enabled(destination: PlusDestination): Boolean = enabled(flagOf(destination))
    fun needsUpdate(versionCode: Int): Boolean = minVersionCode > versionCode
    fun isMaintaining(now: Long): Boolean = maintenance || maintenanceWindow?.active(now) == true

    companion object {
        /** The admin's switch for each Mori+ feature (the same keys in admin/src/pages/live/LiveControl.tsx). */
        fun flagOf(destination: PlusDestination): String = when (destination) {
            PlusDestination.World -> "world3d"
            PlusDestination.Tour -> "droneFlight"
            PlusDestination.Trips -> "trips"
            PlusDestination.ArtMap -> "artMap"
            PlusDestination.Passport -> "passport"
            PlusDestination.Constellation -> "constellation"
            PlusDestination.Capsules -> "capsules"
            PlusDestination.Jar -> "jar"
            PlusDestination.Live -> "liveLocation"
            PlusDestination.Drops -> "drops"
            PlusDestination.Crossings -> "crossings"
            PlusDestination.Duo -> "duo"
            PlusDestination.Flames -> "flames"
            PlusDestination.Look -> "look"
            PlusDestination.CameraStudio -> "cameraStudio"
        }

        /** Reads the document's fields; anything missing or of the wrong type falls back to "no change". */
        fun parse(fields: Map<String, Any?>?): AppControl {
            if (fields == null) return AppControl()
            val flags = (fields["flags"] as? Map<*, *>).orEmpty()
                .mapNotNull { (k, v) -> if (k is String && v is Boolean && k.length <= 40) k to v else null }.toMap()
            val a = fields["announcement"] as? Map<*, *>
            val announcement = if (a != null && a["active"] == true) {
                val id = a["id"] as? String
                val title = (a["title"] as? String)?.trim()?.take(80)
                val body = (a["body"] as? String)?.trim()?.take(300)
                if (!id.isNullOrBlank() && !title.isNullOrEmpty() && !body.isNullOrEmpty()) Announcement(id, title, body, a["audience"] == "plus") else null
            } else null
            return AppControl(
                maintenance = fields["maintenance"] == true,
                maintenanceMessage = (fields["maintenanceMessage"] as? String)?.trim()?.take(300)?.ifEmpty { null },
                minVersionCode = ((fields["minVersionCode"] as? Number)?.toInt() ?: 0).coerceIn(0, 1_000_000),
                flags = flags,
                announcement = announcement,
                maintenanceWindow = MaintenanceWindow.parse(fields["maintenanceWindow"]),
                calendarOccasions = PublishedCalendarOccasion.parse(fields["calendarOccasions"]),
            )
        }
    }
}

data class MaintenanceWindow(val startsAt: Long, val endsAt: Long, val upgrade: Boolean) {
    fun active(now: Long) = now in startsAt until endsAt
    fun secondsLeft(now: Long): Long = ((endsAt - now).coerceAtLeast(0) + 999) / 1_000

    companion object {
        fun parse(value: Any?): MaintenanceWindow? {
            val fields = value as? Map<*, *> ?: return null
            val start = fields["startsAt"]?.toString()?.toLongOrNull() ?: return null
            val end = fields["endsAt"]?.toString()?.toLongOrNull() ?: return null
            val kind = fields["kind"]
            if (start < 0 || end <= start || end > 253_402_300_799_999L || kind !in setOf("maintenance", "upgrade")) return null
            return MaintenanceWindow(start, end, kind == "upgrade")
        }
    }
}

data class Announcement(val id: String, val title: String, val body: String, val plusOnly: Boolean)

/** The current [AppControl], kept up to date while the app is open. */
object AppControlStore {
    private val _state = MutableStateFlow(AppControl())
    val state: StateFlow<AppControl> = _state.asStateFlow()
    private var listener: ListenerRegistration? = null

    /** Starts listening (the last known value first); call [stop] when the app goes to the background. */
    fun start(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (listener == null) runCatching { _state.value = AppControl.parse(fromJson(prefs.getString(LAST, null))) }
        if (listener != null) return
        listener = runCatching {
            MoriFirestore.get().collection("config").document("app").addSnapshotListener { snap, error ->
                if (error != null || snap == null) return@addSnapshotListener
                val fields = snap.data
                _state.value = AppControl.parse(fields)
                prefs.edit().putString(LAST, fields?.let { toJson(it) }).apply()
            }
        }.getOrNull()
    }

    fun stop() {
        listener?.remove()
        listener = null
    }

    /** Debug probes only (IconsProbeActivity): shows [control] without listening to Firestore. */
    fun preview(control: AppControl) { _state.value = control }

    /** Announcements the person closed stay closed. */
    fun dismissed(context: Context, id: String): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(DISMISSED, emptySet())!!.contains(id)

    fun dismiss(context: Context, id: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val set = prefs.getStringSet(DISMISSED, emptySet())!!.toMutableSet().apply { add(id) }
        prefs.edit().putStringSet(DISMISSED, set.toList().takeLast(50).toSet()).apply()
    }

    private const val PREFS = "mori-app-control"
    private const val LAST = "last"
    private const val DISMISSED = "dismissed"

    private fun toJson(fields: Map<String, Any?>): String = JSONObject(fields.filterValues { it is Boolean || it is Number || it is String || it is Map<*, *> }).toString()

    private fun fromJson(text: String?): Map<String, Any?>? {
        if (text == null) return null
        fun unwrap(v: Any?): Any? = when (v) {
            is JSONObject -> v.keys().asSequence().associateWith { unwrap(v.get(it)) }
            JSONObject.NULL -> null
            else -> v
        }
        @Suppress("UNCHECKED_CAST")
        return unwrap(JSONObject(text)) as Map<String, Any?>
    }
}
