package com.mori.memorymap.feature.control

import android.content.Context
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.messaging.FirebaseMessaging
import com.mori.memorymap.BuildConfig
import com.mori.memorymap.R
import com.mori.memorymap.feature.cloud.MoriFirestore
import kotlinx.coroutines.awaitCancellation

internal object ChatNotifications {
    fun registerCurrentDevice(token: String) {
        if (!BuildConfig.CHAT_REMOTE_PUSH) return
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val id = java.security.MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).joinToString("") { "%02x".format(it) }
        MoriFirestore.get().collection("users").document(uid).collection("chatDevices").document(id)
            .set(mapOf("token" to token, "updatedAt" to FieldValue.serverTimestamp()))
    }

    suspend fun listen(context: Context, uid: String) {
        if (BuildConfig.CHAT_REMOTE_PUSH) {
            FirebaseMessaging.getInstance().token.addOnSuccessListener(::registerCurrentDevice)
        }
        val db = MoriFirestore.get()
        val started = Timestamp.now()
        val chats = mutableMapOf<String, ListenerRegistration>()
        val main = androidx.core.content.ContextCompat.getMainExecutor(context)
        // All registration changes including disposal run on the main dispatcher.
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
            var active = true
            val friendships = mutableMapOf<String, DocumentSnapshot>()
            val names = mutableMapOf<String, String>()
            NavBadgeActivity.begin(uid)
            val badgeStart = NavBadgeActivity.beginTime(context, uid)
            val pairs = db.collection("friendships").whereArrayContains("uids", uid)
                .addSnapshotListener(main, MetadataChanges.INCLUDE) { snapshot, _ ->
                    if (!active) return@addSnapshotListener
                    if (snapshot == null || snapshot.metadata.isFromCache) return@addSnapshotListener
                    val confirmed = snapshot.documents.filter { it.getString("status") == "accepted" }.associateBy { it.id }
                    val accepted = confirmed.keys
                    friendships.clear()
                    friendships.putAll(confirmed)
                    NavBadgeActivity.requests(uid, snapshot.documents.count {
                        it.getString("status") == "pending" && it.getString("inviterUid") == uid
                    })
                    (chats.keys - accepted).forEach { chats.remove(it)?.remove() }
                    NavBadgeActivity.keepPairs(uid, accepted)
                    for (pair in accepted - chats.keys) {
                        val initial = NavBadgeActivity.lastRead(context, uid, pair, badgeStart)
                        chats[pair] = db.collection("conversations").document(pair).collection("messages")
                            .whereGreaterThan("createdAt", initial).addSnapshotListener(main, MetadataChanges.INCLUDE) { docs, error ->
                                if (!active || FirebaseAuth.getInstance().currentUser?.uid != uid) return@addSnapshotListener
                                if (error != null) {
                                    NavBadgeActivity.update(uid, pair, emptyList())
                                    return@addSnapshotListener
                                }
                                if (docs == null || docs.metadata.isFromCache) return@addSnapshotListener
                                val readAt = NavBadgeActivity.lastRead(context, uid, pair, badgeStart)
                                val unread = docs.documents.mapNotNull { row ->
                                    val sender = row.getString("fromUid")
                                    if (sender == null || sender == uid || row.getBoolean("recalled") == true) null
                                    else row.getTimestamp("createdAt")?.takeIf { it > readAt }
                                }
                                NavBadgeActivity.update(uid, pair, unread)
                                if (!MoriPush.foreground || NavBadgeActivity.inChat(pair)) return@addSnapshotListener
                                val row = docs.documentChanges.asSequence().filter { it.type == DocumentChange.Type.ADDED }
                                    .map { it.document }.filter { it.getString("fromUid")?.let { sender -> sender != uid } == true &&
                                        it.getBoolean("recalled") != true &&
                                        it.getTimestamp("createdAt")?.let { at -> at > maxOf(started, readAt) } == true }
                                    .maxByOrNull { it.getTimestamp("createdAt") ?: started } ?: return@addSnapshotListener
                                val sender = row.getString("fromUid") ?: return@addSnapshotListener
                                val friendship = friendships[pair] ?: return@addSnapshotListener
                                val isInviter = friendship.getString("inviterUid") == sender
                                val fallback = friendship.getString(if (isInviter) "inviterName" else "inviteeName")
                                    ?.takeIf { it.isNotBlank() } ?: context.getString(R.string.chat_banner_friend)
                                val key = chatNoticeKey(pair, row.id)
                                val target = SocialNoticeTarget(uid, SocialNoticeKind.Chat, pair)
                                MoriPush.receive(context, PushNote(key, names[sender] ?: fallback, chatPreview(context, row),
                                    plus = false, target = target))
                                if (sender !in names) db.collection("users").document(sender).get(Source.DEFAULT).addOnSuccessListener(main) { profile ->
                                    val name = profile.getString("displayName")?.trim()?.takeIf { it.isNotEmpty() }
                                        ?: return@addOnSuccessListener
                                    if (active && FirebaseAuth.getInstance().currentUser?.uid == uid) {
                                        names[sender] = name
                                        MoriPush.updateTitle(key, name)
                                    }
                                }
                            }
                    }
                }
            try { awaitCancellation() } finally {
                active = false
                pairs.remove()
                chats.values.forEach { it.remove() }
                NavBadgeActivity.end(uid)
                MoriPush.dismissChat(uid)
            }
        }
    }
}
