package com.mori.memorymap.feature.control

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.mori.memorymap.BuildConfig
import com.mori.memorymap.R
import com.mori.memorymap.feature.cloud.MoriFirestore
import com.mori.memorymap.feature.map.MAP_REACTIONS
import com.mori.memorymap.feature.map.mapCircles
import com.mori.memorymap.feature.plus.MoriPlusStatus
import java.util.Date
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await

/** On Spark, Android wakes Mori periodically when a network is available. */
internal object ActivityNotifications {
    const val JOB_ID = 2043
    private const val INTERVAL = 15 * 60_000L
    private const val MAX_BACKLOG = 2 * 24 * 60 * 60_000L
    private const val OVERLAP = 60_000L
    private fun prefs(context: Context) = context.getSharedPreferences("mori-background-notices", Context.MODE_PRIVATE)

    fun schedule(context: Context, uid: String?) {
        val jobs = context.getSystemService(JobScheduler::class.java) ?: return
        val storage = prefs(context)
        val previous = storage.getString("account", null)
        if (previous != uid) {
            previous?.let { MoriPush.clearAccount(context, it) }
            storage.edit().putString("account", uid).apply()
        }
        if (uid == null || BuildConfig.CHAT_REMOTE_PUSH) {
            jobs.cancel(JOB_ID)
            return
        }
        val sessionStart = "start/$uid"
        if (!storage.contains(sessionStart)) storage.edit().putLong(sessionStart, System.currentTimeMillis()).apply()
        if (jobs.getPendingJob(JOB_ID) != null) return
        jobs.schedule(JobInfo.Builder(JOB_ID, ComponentName(context, ActivityNotificationJob::class.java))
            .setPersisted(true).setPeriodic(INTERVAL).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build())
    }

    private data class DatedNotice(val at: Long, val note: PushNote)

    private suspend fun Query.rows(allowRevoked: Boolean = false): List<DocumentSnapshot> = try {
        get(Source.SERVER).await().documents
    } catch (error: FirebaseFirestoreException) {
        if (allowRevoked && error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) emptyList() else throw error
    }

    suspend fun check(context: Context, uid: String) {
        if (BuildConfig.CHAT_REMOTE_PUSH || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val options = NotificationOptionsStore.of(context).state.value
        if (!options.chat && !options.friends && !options.photos && !options.reactions) return
        val storage = prefs(context)
        val now = System.currentTimeMillis()
        val start = storage.getLong("start/$uid", now)
        val scanned = storage.getLong("scan/$uid", start)
        val latest = maxOf(start, scanned - OVERLAP, now - MAX_BACKLOG)
        val lower = Timestamp(Date(latest))
        val db = MoriFirestore.get()
        val pairs = db.collection("friendships").whereArrayContains("uids", uid).rows()
        val notices = mutableListOf<DatedNotice>()
        fun add(kind: SocialNoticeKind, key: String, id: String, title: String?, body: String, at: Long) {
            if (!options.allows(kind)) return
            notices += DatedNotice(at, PushNote(id, title?.trim()?.take(80)?.ifBlank { null } ?: context.getString(kind.label),
                body.take(280), plus = false, target = SocialNoticeTarget(uid, kind, key)))
        }
        val known = storage.getStringSet("pins/$uid", null).orEmpty()
        val currentPins = mutableSetOf<String>()
        val viewedPins = NavBadgeActivity.pinsSeen(context, uid).orEmpty()
        for (pair in pairs) {
            currentCoroutineContext().ensureActive()
            val invitedMe = pair.getString("inviteeUid") == uid
            val senderUid = pair.getString(if (invitedMe) "inviterUid" else "inviteeUid") ?: continue
            val name = pair.getString(if (invitedMe) "inviterName" else "inviteeName")
            val status = pair.getString("status")
            val at = pair.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
            if (at >= latest) {
                if (status == "pending" && !invitedMe) add(SocialNoticeKind.FriendRequest, pair.id,
                    "friend-request/${pair.id}/$at", name, context.getString(R.string.notification_friend_request_body), at)
                else if (status == "accepted" && invitedMe) add(SocialNoticeKind.FriendAccepted, pair.id,
                    "friend-accepted/${pair.id}/$at", name, context.getString(R.string.notification_friend_accepted_body), at)
            }
            if (status != "accepted") continue
            if (options.chat) {
                val lastRead = NavBadgeActivity.lastRead(context, uid, pair.id, lower)
                val messages = db.collection("conversations").document(pair.id).collection("messages")
                    .whereGreaterThan("createdAt", lastRead).rows(allowRevoked = true)
                for (message in messages) {
                    if (message.getString("fromUid") != senderUid || message.getBoolean("recalled") == true) continue
                    add(SocialNoticeKind.Chat, pair.id, chatNoticeKey(pair.id, message.id), name, chatPreview(context, message),
                        message.getTimestamp("createdAt")?.toDate()?.time ?: now)
                }
            }
            if (!options.photos) continue
            val shares = db.collection("shares").whereEqualTo("toUid", uid).whereEqualTo("pairId", pair.id)
                .rows(allowRevoked = true)
            for (share in shares) {
                val created = share.getTimestamp("createdAt")?.toDate()?.time ?: continue
                if (created < latest || share.getBoolean("hidden") == true) continue
                add(SocialNoticeKind.SharedMemory, share.id, "shared-memory/${share.id}", name,
                    share.getString("title")?.takeIf(String::isNotBlank) ?: context.getString(R.string.notification_memory_body), created)
            }
            for (circle in mapCircles) {
                val pins = db.collection("mapAlbums").document(senderUid).collection(circle)
                    .whereArrayContains("viewers", uid).rows(allowRevoked = true)
                for (pin in pins) {
                    val key = "$senderUid/${pin.id}"
                    if (!currentPins.add(key) || key in known || key in viewedPins) continue
                    val captured = pin.getLong("capturedAt") ?: continue
                    if (!storage.contains("pins/$uid") && captured < start) continue
                    add(SocialNoticeKind.MapPhoto, key, "map-photo/$key", name ?: pin.getString("name"),
                        pin.getString("title")?.takeIf(String::isNotBlank) ?: context.getString(R.string.notification_memory_body), captured)
                }
            }
        }
        if (options.reactions) {
            val names = pairs.filter { it.getString("status") == "accepted" }.associate { pair ->
                val meInvited = pair.getString("inviterUid") == uid
                pair.getString(if (meInvited) "inviteeUid" else "inviterUid") to
                    pair.getString(if (meInvited) "inviteeName" else "inviterName")
            }
            val reactions = db.collection(MAP_REACTIONS).whereEqualTo("ownerUid", uid).rows()
            for (reaction in reactions) {
                val at = reaction.getTimestamp("createdAt")?.toDate()?.time ?: continue
                val memory = reaction.getString("memoryId") ?: continue
                val actor = reaction.getString("fromUid") ?: continue
                val emoji = reaction.getString("emoji") ?: continue
                if (at < latest || actor !in names) continue
                add(SocialNoticeKind.Reaction, memory, reactionNoticeKey(reaction.id, at), names[actor],
                    context.getString(R.string.notification_reaction_body, emoji), at)
            }
        }
        if (MoriPlusStatus.signedInUid(context) != uid || MoriPush.foreground) return
        for (notice in notices.sortedBy { it.at }) {
            // MainActivity can resume while a background scan is finishing.
            if (MoriPush.foreground || MoriPlusStatus.signedInUid(context) != uid) return
            MoriPush.receive(context, notice.note)
        }
        storage.edit().putLong("scan/$uid", now).apply {
            if (options.photos) putStringSet("pins/$uid", currentPins)
        }.apply()
    }
}

class ActivityNotificationJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        if (MoriPush.foreground) return false
        val uid = MoriPlusStatus.signedInUid(applicationContext) ?: return false
        work = scope.launch {
            val completed = withTimeoutOrNull(45_000) {
                try {
                    ActivityNotifications.check(applicationContext, uid)
                    true
                } catch (_: FirebaseFirestoreException) {
                    false
                }
            } ?: false
            withContext(Dispatchers.Main) { jobFinished(params, !completed) }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
