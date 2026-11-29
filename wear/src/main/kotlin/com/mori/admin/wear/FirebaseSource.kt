package com.mori.admin.wear

import android.content.Context
import android.os.Build
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseOptions
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.security.SecureRandom
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

/**
 * The real data, anywhere (owner request 2026-11-14): the watch signs in to the Mori Firebase project anonymously,
 * offers a short code, and once a person admin types it on the Mori Admin page (watchAdmins/{uid}) it reads profiles,
 * reports and config/app directly, like the page. The rules (firebase/firestore.rules) keep memories, shares, messages,
 * friends and places out of reach.
 */
class FirebaseSource(context: Context) {
    private val app: FirebaseApp = appFor(context.applicationContext)
    private val auth = FirebaseAuth.getInstance(app)
    private val db = FirebaseFirestore.getInstance(app)

    val uid: String? get() = auth.currentUser?.uid

    /**
     * The watch's anonymous account. A kept account whose token can no longer be refreshed (deleted in the console, or
     * a reset emulator) would leave every read failing forever, so it is dropped and a new one made: the watch then
     * shows a new link code.
     */
    suspend fun signIn(): String = call {
        val current = auth.currentUser
        if (current != null) {
            val token = runCatching { current.getIdToken(false).await() }
            if (token.isSuccess) return@call current.uid
            if (token.exceptionOrNull() is FirebaseNetworkException) throw AdminError.Network
            auth.signOut()
        }
        auth.signInAnonymously().await().user!!.uid
    }

    suspend fun isLinked(): Boolean = call { db.collection("watchAdmins").document(signIn()).get().await().exists() }

    /** Live: true once a person admin has linked this watch, false when unlinked. */
    fun linked(uid: String): Flow<Boolean> = callbackFlow {
        val reg = db.collection("watchAdmins").document(uid).addSnapshotListener { snap, _ -> trySend(snap?.exists() == true) }
        awaitClose { reg.remove() }
    }

    /** A new 6-character code (no 0/O/1/I), valid 9 minutes. */
    suspend fun offerCode(): String = call {
        val me = signIn()
        val code = newCode()
        db.collection("watchLinks").document(code).set(mapOf(
            "watchUid" to me, "model" to (Build.MODEL ?: "Wear OS").take(40), "createdAt" to FieldValue.serverTimestamp(),
            "expiresAt" to Timestamp(Date(System.currentTimeMillis() + 9 * 60_000)),
        )).await()
        code
    }

    suspend fun forgetCode(code: String) { runCatching { call { db.collection("watchLinks").document(code).delete().await() } } }

    /** One picture of everything the watch shows, read once (tile, complication, manual refresh). */
    suspend fun snapshot(): LiveSnapshot = call {
        LiveSnapshot(
            profiles(db.collection("users").get().await().documents),
            reports(db.collection("reports").get().await().documents),
            control(db.collection("config").document("app").get().await()),
        )
    }

    suspend fun summary(): Summary = LiveSummary.from(snapshot(), System.currentTimeMillis())

    /**
     * Live pictures while someone looks at the watch app: one listener each on profiles, reports and config/app; a new
     * picture as soon as any of them changes on a phone (a person opens Mori, a report arrives, the page flips a switch).
     * Closing the flow removes the listeners. A rules refusal ends it with [AdminError.Session].
     */
    fun live(): Flow<LiveSnapshot> = callbackFlow {
        var profiles: Map<String, Profile>? = null
        var reports: Map<String, ReportDoc>? = null
        var control: Control? = null
        val cached = BooleanArray(3)
        fun emit() { val p = profiles; val r = reports; val c = control; if (p != null && r != null && c != null) trySend(LiveSnapshot(p, r, c, cached.any { it })) }
        fun fail(e: FirebaseFirestoreException?) {
            if (e == null) return
            close(if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED || e.code == FirebaseFirestoreException.Code.UNAUTHENTICATED) AdminError.Session else AdminError.Network)
        }
        val regs = listOf(
            db.collection("users").addSnapshotListener(MetadataChanges.INCLUDE) { q, e -> fail(e); if (q != null) { cached[0] = q.metadata.isFromCache; profiles = profiles(q.documents); emit() } },
            db.collection("reports").addSnapshotListener(MetadataChanges.INCLUDE) { q, e -> fail(e); if (q != null) { cached[1] = q.metadata.isFromCache; reports = reports(q.documents); emit() } },
            db.collection("config").document("app").addSnapshotListener(MetadataChanges.INCLUDE) { d, e -> fail(e); if (d != null) { cached[2] = d.metadata.isFromCache; control = control(d); emit() } },
        )
        awaitClose { regs.forEach { it.remove() } }
    }

    /** The last entries of the admin log (who did what), for the change list when the app opens. */
    suspend fun recentLog(): List<LogEntry> = runCatching {
        call {
            db.collection("adminLog").orderBy("at", Query.Direction.DESCENDING).limit(12).get().await().documents.mapNotNull { d ->
                val at = d.getTimestamp("at")?.toDate()?.time ?: return@mapNotNull null
                LogEntry(d.id, at, d.getString("by").orEmpty(), d.getString("what").orEmpty().take(120))
            }
        }
    }.getOrDefault(emptyList())

    private fun profiles(docs: List<DocumentSnapshot>): Map<String, Profile> = docs.associate { d ->
        @Suppress("UNCHECKED_CAST")
        d.id to Profile(d.id, d.getString("displayName")?.trim()?.take(40)?.ifEmpty { null } ?: "Mori",
            (d.get("activeDays") as? List<Any?>).orEmpty().filterIsInstance<String>(), d.getTimestamp("createdAt")?.toDate()?.time,
            d.getBoolean("plusBadge") == true)
    }

    private fun reports(docs: List<DocumentSnapshot>): Map<String, ReportDoc> = docs.associate { d ->
        d.id to ReportDoc(d.id, d.getString("reason") ?: "other", if (d.getString("shareId") != null) "share" else "profile",
            d.getString("status") ?: "open", d.getTimestamp("createdAt")?.toDate()?.time ?: 0L)
    }

    private fun control(d: DocumentSnapshot): Control {
        val flags = (d.get("flags") as? Map<*, *>).orEmpty()
        val a = d.get("announcement") as? Map<*, *>
        return Control(
            maintenance = d.getBoolean("maintenance") == true,
            minVersionCode = (d.getLong("minVersionCode") ?: 0L).toInt().coerceIn(0, 1_000_000),
            paused = flags.filter { it.value == false }.keys.filterIsInstance<String>().toSet(),
            announcement = (a?.get("title") as? String)?.trim()?.take(80)?.takeIf { a["active"] == true && it.isNotEmpty() },
            maintenanceWindow = MaintenanceWindow.parse(d.get("maintenanceWindow")),
        )
    }

    suspend fun setReport(id: String, status: String) = call {
        require(status in setOf("open", "resolved", "dismissed"))
        db.collection("reports").document(id).update(mapOf("status" to status, "handledAt" to FieldValue.serverTimestamp(),
            "handledBy" to signIn())).await()
        log(if (status == "resolved") "đã xử lý báo cáo (đồng hồ)" else if (status == "dismissed") "đã bỏ qua báo cáo (đồng hồ)" else "đã mở lại báo cáo (đồng hồ)", "moderation", id)
    }

    /** Patch maintenance and its audit entry together, preserving writes from the phone or web. */
    suspend fun setMaintenance(window: MaintenanceWindow?, extend: Boolean = false) = call {
        val ref = db.collection("config").document("app")
        val entry = db.collection("adminLog").document()
        val actor = signIn()
        db.runTransaction { tx ->
            val current = tx.get(ref)
            val next = if (extend) {
                val saved = MaintenanceWindow.parse(current.get("maintenanceWindow"))
                if (current.getBoolean("maintenance") == true || saved == null || !saved.active(System.currentTimeMillis()))
                    throw FirebaseFirestoreException("Maintenance window changed", FirebaseFirestoreException.Code.ABORTED)
                saved.copy(endsAt = saved.endsAt + 15 * 60_000)
            } else window
            val fields = mutableMapOf<String, Any?>(
                "maintenance" to false,
                "updatedAt" to FieldValue.serverTimestamp(),
                "updatedBy" to actor,
            )
            if (next != null || current.contains("maintenanceWindow")) fields["maintenanceWindow"] = next?.wire()
            if (!current.exists()) {
                fields["maintenanceMessage"] = ""
                fields["minVersionCode"] = 0
                fields["flags"] = emptyMap<String, Boolean>()
                fields["announcement"] = null
            }
            tx.set(ref, fields, SetOptions.merge())
            val action = when {
                extend -> "đã gia hạn 15 phút (đồng hồ)"
                next?.upgrade == true -> "đã đặt lịch nâng cấp (đồng hồ)"
                next != null -> "đã đặt lịch bảo trì (đồng hồ)"
                else -> "đã kết thúc hoặc hủy lịch bảo trì (đồng hồ)"
            }
            tx.set(entry, mapOf("at" to FieldValue.serverTimestamp(), "by" to actor, "what" to action,
                "area" to "control", "target" to "app"))
        }.await()
    }

    /** Disconnect: removes this watch's link (the rules let the watch unlink itself). */
    suspend fun unlink() = call {
        uid?.let { db.collection("watchAdmins").document(it).delete().await() }
        auth.signOut()
    }

    private suspend fun log(what: String, area: String, target: String) {
        runCatching {
            db.collection("adminLog").add(mapOf("at" to FieldValue.serverTimestamp(), "by" to signIn(), "what" to what.take(200),
                "area" to area, "target" to target.take(200))).await()
        }
    }

    private suspend fun <T> call(block: suspend () -> T): T = try {
        withTimeout(12_000) { block() }
    } catch (e: FirebaseFirestoreException) {
        throw when (e.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED, FirebaseFirestoreException.Code.UNAUTHENTICATED -> AdminError.Session
            FirebaseFirestoreException.Code.UNAVAILABLE -> AdminError.Network
            else -> AdminError.Server
        }
    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
        throw AdminError.Network
    } catch (e: AdminError) {
        throw e
    } catch (e: Exception) {
        throw if (e is java.io.IOException || e.cause is java.io.IOException || e.javaClass.simpleName.contains("Network")) AdminError.Network else AdminError.Server
    }

    companion object {
        /** The watch can reach the real project when the page's web config was present at build time. */
        val available: Boolean get() = BuildConfig.FIREBASE_EMULATOR || BuildConfig.FIREBASE_API_KEY.isNotEmpty()

        private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val random = SecureRandom()
        fun newCode(): String = String(CharArray(6) { ALPHABET[random.nextInt(ALPHABET.length)] })

        @Volatile private var instance: FirebaseApp? = null
        private fun appFor(context: Context): FirebaseApp = instance ?: synchronized(this) {
            instance ?: run {
                val options = if (BuildConfig.FIREBASE_EMULATOR) {
                    FirebaseOptions.Builder().setApiKey("demo-key").setApplicationId("1:1:android:1").setProjectId("demo-mori").build()
                } else {
                    FirebaseOptions.Builder().setApiKey(BuildConfig.FIREBASE_API_KEY).setApplicationId(BuildConfig.FIREBASE_APP_ID)
                        .setProjectId(BuildConfig.FIREBASE_PROJECT_ID).build()
                }
                val app = FirebaseApp.initializeApp(context, options, "mori-admin")
                if (BuildConfig.FIREBASE_EMULATOR) {
                    FirebaseAuth.getInstance(app).useEmulator("10.0.2.2", 9099)
                    FirebaseFirestore.getInstance(app).useEmulator("10.0.2.2", 8080)
                }
                instance = app
                app
            }
        }
    }
}

/** One profile as the watch counts it: the days it opened Mori, when it was created, the Mori+ badge. */
data class LiveUser(val activeDays: List<String>, val createdAt: Long?, val plusBadge: Boolean)

/** The real counts behind the watch's home screen, from profiles and open reports (pure, unit-tested). */
object LiveSummary {
    /** The summary of one live picture: open reports newest first, with their severity. */
    fun from(snap: LiveSnapshot, now: Long, zone: ZoneId = ZoneId.systemDefault()): Summary = build(
        snap.profiles.values.map { LiveUser(it.activeDays, it.createdAt, it.plusBadge) },
        snap.reports.values.filter { it.status == "open" }.map { r ->
            Report(r.id, r.reason, r.kind, when (r.reason) { "harassment" -> "high"; "inappropriate" -> "medium"; else -> "low" }, r.createdAt)
        }.sortedByDescending { it.at },
        snap.control.maintenance || snap.control.maintenanceWindow?.active(now) == true, now, zone,
    ).copy(control = snap.control)

    fun build(users: List<LiveUser>, openReports: List<Report>, maintenance: Boolean, now: Long, zone: ZoneId = ZoneId.systemDefault()): Summary {
        val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val key = { d: LocalDate -> d.toString() }
        val activeOn = { d: LocalDate -> users.count { key(d) in it.activeDays } }
        val month = (0L..29L).map { key(today.minusDays(it)) }.toSet()
        val mau = users.count { u -> u.activeDays.any { it in month } }
        val todayCount = activeOn(today)
        val lastWeek = activeOn(today.minusDays(7))
        return Summary(
            dau = todayCount,
            dauChange = if (lastWeek == 0) 0.0 else (todayCount - lastWeek).toDouble() / lastWeek,
            signupsToday = users.count { u -> u.createdAt?.let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } == today },
            plusSubscribers = users.count { it.plusBadge },
            mrr = null,
            crashFree = null,
            openReports = openReports.size,
            goalValue = todayCount,
            goalTarget = mau,
            spark = (13L downTo 0L).map { activeOn(today.minusDays(it)) },
            reports = openReports.take(20),
            services = emptyList(),
            maintenance = maintenance,
            fetchedAt = now,
            live = true,
        )
    }
}
