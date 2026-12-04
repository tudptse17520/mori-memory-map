package com.mori.memorymap.feature.cloud

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.mori.memorymap.feature.friends.FirestoreFriendsRepository
import com.mori.memorymap.feature.friends.FriendsRepository
import com.mori.memorymap.feature.friends.ShareRevocations
import com.mori.memorymap.feature.memory.MemoryStores
import com.mori.memorymap.feature.plus.MoriPlusStatus
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The cloud side of this process (UI16): opt-in memory sync and what it keeps on the device. Firestore itself is
 * created only by the first cloud call ([MoriFirestore]), which happens only after the user turned sync on or used
 * Friends. The account id comes from Firebase Authentication's own session at call time (never from the UI).
 */
class CloudServices internal constructor(
    val sync: CloudSync,
    val local: CloudLocalState,
    val uid: () -> String?,
    private val accountData: CloudAccountData,
    /** UI16 E: Friends; using them marks the account for the cloud cleanup of account deletion. */
    val friends: FriendsRepository,
    private val revocations: ShareRevocations,
    private val scope: CoroutineScope,
    /** Live location with friends who agreed both ways (Mori+, owner request 2026-11-12). */
    val live: com.mori.memorymap.feature.live.LiveLocationRepository =
        com.mori.memorymap.feature.live.FirestoreLiveLocationRepository(uid, pairs = {
            // null when the friends could not be read (offline): the live share waits rather than stopping.
            (friends.overview() as? com.mori.memorymap.feature.friends.FriendsResult.Ok)?.value?.friends?.map { it.pairId }?.toSet()
        }),
    /** Text messages with accepted friends (owner request 2026-11-04). */
    val chat: com.mori.memorymap.feature.friends.ChatRepository =
        com.mori.memorymap.feature.friends.FirestoreChatRepository(uid),
    val safety: com.mori.memorymap.feature.friends.SocialSafetyRepository =
        com.mori.memorymap.feature.friends.FirestoreSocialSafetyRepository(uid, local::markUsed),
    /** The chat's theme, quick reactions and word effects, shared by the two (owner 2026-11-16). */
    val chatStyle: com.mori.memorymap.feature.friends.ChatStyleRepository =
        com.mori.memorymap.feature.friends.FirestoreChatStyleRepository(uid),
) {
    internal val moriTap = com.mori.memorymap.feature.friends.tap.FirestoreMoriTapRepository(
        uid, { FirebaseAuth.getInstance().currentUser?.displayName }, local::markUsed, scope,
    )

    internal val mapAlbum = com.mori.memorymap.feature.map.FirestoreMapAlbum(uid,
        { FirebaseAuth.getInstance().currentUser?.displayName }, local::markUsed, friends::profiles)
    internal val groupChat = com.mori.memorymap.feature.friends.GroupChatRepository(uid,
        { FirebaseAuth.getInstance().currentUser?.displayName }, local::markUsed)

    /**
     * UI17 C: a memory was deleted on this device. Its cloud copy goes with the next sync pass (the ledger remembers it,
     * also offline or with sync off until it is turned on); the shares of it are revoked through [revocations].
     */
    fun afterMemoryDeleted(id: String) {
        revocations.add(id)
        sync.poke()
        scope.launch { revocations.process() }
    }

    /** Account deletion's step before the provider deletes the account ([cleanCloudBeforeAccountDeletion]). */
    suspend fun cleanBeforeAccountDeletion(): Boolean = cleanCloudBeforeAccountDeletion(uid(), local, sync, accountData)

    companion object {
        @Volatile
        private var instance: CloudServices? = null

        fun of(context: Context): CloudServices = instance ?: synchronized(this) {
            instance ?: create(context.applicationContext).also { instance = it }
        }

        private fun create(app: Context): CloudServices {
            val local = CloudLocalState(File(app.filesDir, "cloud"), Dispatchers.IO.asExecutor())
            val uid = { MoriPlusStatus.signedInUid(app) }
            val sync = CloudSync(MemoryStores.of(app, null).memories, { FirestoreCloudMemoryStore() }, local, uid,
                CoroutineScope(SupervisorJob() + Dispatchers.IO),
                accountRepository = { MemoryStores.of(app, it).memories },
                accountChanges = MoriPlusStatus.of(app).accountUid)
            sync.start()
            sync.poke()
            val friends = FirestoreFriendsRepository(uid, { FirebaseAuth.getInstance().currentUser?.displayName },
                onCloudUse = local::markUsed)
            val revocations = ShareRevocations(File(app.filesDir, "cloud/pending-revocations"), friends,
                canUse = { uid()?.let(local::wasUsed) == true })
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            scope.launch { revocations.process() } // what an earlier run could not finish
            return CloudServices(sync, local, uid, FirestoreCloudAccountData(), friends, revocations, scope)
        }
    }
}
