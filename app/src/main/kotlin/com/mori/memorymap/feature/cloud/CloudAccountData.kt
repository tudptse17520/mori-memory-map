package com.mori.memorymap.feature.cloud

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

/** Everything an account put in the cloud (UI16 D2): deleted before the account itself. */
interface CloudAccountData {
    /** Completes only when the server confirmed every deletion; fails with [CloudStoreException]. */
    suspend fun deleteAll(uid: String)
}

/**
 * [CloudAccountData] on Firestore: the memory metadata, the shares the user sent, their friendships (both sides lose
 * access), their own invites, then the profile. Shares other people sent to the user are theirs; with the friendship
 * gone the rules stop the deleted account reading them anyway.
 */
class FirestoreCloudAccountData(
    private val memories: CloudMemoryStore = FirestoreCloudMemoryStore(),
    private val firestore: () -> FirebaseFirestore = MoriFirestore::get,
) : CloudAccountData {
    override suspend fun deleteAll(uid: String) {
        memories.deleteAll(uid)
        MoriFirestore.call {
            val db = firestore()
            // Owner request 2026-11-04 (chat): my messages in each conversation go first, while the friendship that
            // lets me read them still exists.
            val mine = db.collectionGroup("messages").whereEqualTo("fromUid", uid).get(Source.SERVER).await().documents
            val parts = db.collection("users").document(uid).collection("chatVoiceParts")
            while (true) {
                val rows = parts.limit(100).get(Source.SERVER).await().documents
                if (rows.isEmpty()) break
                db.batch().apply { rows.forEach { delete(it.reference) } }.commit().await()
            }
            for (chunk in mine.chunked(400)) {
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
            }
            // UI21 B15: reactions and live location outlived the account. Reactions go while the shares still exist
            // (the rules let a share's sender remove its reactions only then): friends' on my shares, and mine on the
            // shares friends sent me (one per share, keyed by my uid; no collection-group query, so no new index).
            // Then, per friendship (live location pairs are friendship ids), my last position and the pair's consent
            // document, before the friendships themselves go.
            val myShares = db.collection("shares").whereEqualTo("fromUid", uid).get(Source.SERVER).await().documents
            val pairs = db.collection("friendships").whereArrayContains("uids", uid).get(Source.SERVER).await().documents
            val accepted = pairs.filter { it.getString("status") == "accepted" }
            val reactions = myShares.flatMap { it.reference.collection("reactions").get(Source.SERVER).await().documents }
                .map { it.reference } +
                accepted.flatMap { pair ->
                    db.collection("shares").whereEqualTo("toUid", uid).whereEqualTo("pairId", pair.id)
                        .get(Source.SERVER).await().documents.map { it.reference.collection("reactions").document(uid) }
                }
            for (chunk in reactions.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }
            for (chunk in pairs.chunked(200)) {
                val batch = db.batch()
                chunk.forEach { pair ->
                    val live = db.collection("liveShares").document(pair.id)
                    batch.delete(live.collection("positions").document(uid))
                    batch.delete(live)
                    // The chat's look (theme, quick reactions, word effects with my own icons), owner 2026-11-16.
                    batch.delete(db.collection("conversations").document(pair.id))
                }
                batch.commit().await()
            }
            val invites = db.collection("invites").whereEqualTo("inviterUid", uid).get(Source.SERVER).await().documents
            for (chunk in invites.chunked(10)) {
                val batch = db.batch()
                for (invite in chunk) {
                    batch.delete(invite.reference.collection("appearance").document("plus"))
                    batch.delete(invite.reference)
                }
                batch.commit().await()
            }
            val devices = if (com.mori.memorymap.BuildConfig.CHAT_REMOTE_PUSH)
                db.collection("users").document(uid).collection("chatDevices").get(Source.SERVER).await().documents else emptyList()
            val album = db.collection("mapAlbums").document(uid)
            val mapPins = com.mori.memorymap.feature.map.mapCircles.flatMap { circle ->
                album.collection(circle).get(Source.SERVER).await().documents
            }
            val mapReactions = listOf("ownerUid", "fromUid").flatMap { role ->
                db.collection(com.mori.memorymap.feature.map.MAP_REACTIONS).whereEqualTo(role, uid)
                    .get(Source.SERVER).await().documents
            }
            val found = mapPins + mapReactions + myShares + pairs + devices +
                db.collection("users").document(uid).collection("hiddenMessages").get(Source.SERVER).await().documents +
                db.collection("users").document(uid).collection("blocks").get(Source.SERVER).await().documents +
                db.collection("users").document(uid).collection("closeFriends").get(Source.SERVER).await().documents
            for (chunk in found.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            // Device, memory counts and health for Mori Admin (2026-11-15), and the person's own support requests.
            for (ticket in db.collection("tickets").whereEqualTo("uid", uid).get(Source.SERVER).await().documents) {
                val messages = ticket.reference.collection("messages").get(Source.SERVER).await().documents
                for (chunk in messages.chunked(400)) {
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
                ticket.reference.delete().await()
            }
            db.collection("signals").document(uid).delete().await()
            db.collection("users").document(uid).delete().await()
        }
    }
}

/**
 * The step account deletion runs after re-authentication (UI16 D2). Every signed-in account is cleaned, whether or not
 * this device marked it as using the cloud (UI21 B13): since 0.18 each signed-in app writes `users/{uid}` and
 * `signals/{uid}`, and another device may have written memories, friends or tickets that this one never saw; deleting
 * the account needs the network anyway. Sync is stopped first (so nothing is uploaded again), every cloud document of the account is
 * deleted, and only then may the account go; on failure sync is put back as it was and false is returned, so the
 * account is kept and the user can try again. Local memories are not touched.
 */
suspend fun cleanCloudBeforeAccountDeletion(uid: String?, local: CloudLocalState, sync: CloudSyncControl,
    data: CloudAccountData): Boolean {
    if (uid == null) return true
    val wasOn = sync.isEnabled()
    if (wasOn) sync.setEnabled(false)
    return try {
        data.deleteAll(uid)
        local.forget(uid)
        true
    } catch (_: CloudStoreException) {
        if (wasOn) sync.setEnabled(true)
        false
    }
}
