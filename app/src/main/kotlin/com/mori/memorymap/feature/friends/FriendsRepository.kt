package com.mori.memorymap.feature.friends

import com.mori.memorymap.feature.cloud.CloudFailure

/**
 * Friends on the cloud (UI16 E2/E3, rules: firebase/firestore.rules). Every call needs the signed-in account, runs
 * against the server and completes only after it answered; failures are typed ([com.mori.memorymap.feature.cloud.
 * CloudFailure]), never thrown to the UI. There is no lookup of people: a friendship starts only from a code.
 */
interface FriendsRepository {
    /** A new one-time code of mine, valid 7 days. */
    suspend fun createInvite(): FriendsResult<Invite>

    /** Uses a friend's code: a pending request that they accept. */
    suspend fun redeem(input: String): RedeemResult

    suspend fun overview(): FriendsResult<FriendsOverview>

    fun cachedProfile(pairId: String): FriendProfile? = null

    fun chatAccess(pairId: String): kotlinx.coroutines.flow.Flow<ChatAccess> =
        kotlinx.coroutines.flow.flowOf(ChatAccess.Open)

    /** Accepts a request made with my code (only the inviter can, per the rules). */
    suspend fun accept(pairId: String): FriendsResult<Unit>

    /** Declines a request or removes a friend: the friendship document goes, both sides lose access at once. */
    suspend fun remove(pairId: String): FriendsResult<Unit>

    /** Shares one memory with one accepted friend, exactly as [draft] shows. */
    suspend fun share(friend: Friend, draft: ShareDraft): FriendsResult<Unit>

    /** [share], answering the new share's id (the audience of a memory keeps a ledger of the shares it made). */
    suspend fun shareWithId(friend: Friend, draft: ShareDraft): FriendsResult<String> = FriendsResult.Failed(CloudFailure.Other)

    /** Revokes a share I sent. */
    suspend fun revoke(shareId: String): FriendsResult<Unit>

    /** Hides (or shows again) a share I received; the sender's copy is unchanged. */
    suspend fun setHidden(shareId: String, hidden: Boolean): FriendsResult<Unit>

    /** UI17 C: revokes every share I sent of memory [memoryId] (it was deleted); the count revoked. */
    suspend fun revokeSharesOf(memoryId: String): FriendsResult<Int>

    /** Live reactions to share [shareId] (owner request 2026-11-12); none where the service has none. */
    fun reactions(shareId: String): kotlinx.coroutines.flow.Flow<List<ShareReaction>> = kotlinx.coroutines.flow.flowOf(emptyList())

    /** Live reactions to my memory [memoryId], from every share of it; loaded and empty where there is no service. */
    fun memoryReactions(memoryId: String): kotlinx.coroutines.flow.Flow<MemoryReactions> =
        kotlinx.coroutines.flow.flowOf(MemoryReactions(loaded = true))

    /** Sets my reaction to [shareId] to [emoji], or removes it (null). */
    suspend fun react(shareId: String, emoji: String?): FriendsResult<Unit> = FriendsResult.Failed(CloudFailure.Other)

    /** Shows (or hides) the Mori+ badge on my profile for my friends (owner request 2026-11-13). */
    suspend fun setPlusBadge(uid: String, on: Boolean): FriendsResult<Unit> = FriendsResult.Failed(CloudFailure.Other)

    /** Adds [day] ("yyyy-MM-dd") to my profile's activeDays (see [ActiveDays]); no-op when it is already there. */
    suspend fun markActive(day: String): FriendsResult<Unit> = FriendsResult.Failed(CloudFailure.Other)

    /** Writes my device, memory counts and health counters to my profile (see [com.mori.memorymap.feature.stats.ProfileSignals]). */
    suspend fun writeSignals(
        device: com.mori.memorymap.feature.stats.DeviceInfo,
        stats: com.mori.memorymap.feature.stats.MemoryStats,
        health: com.mori.memorymap.feature.stats.HealthDelta,
        today: java.time.LocalDate,
    ): FriendsResult<Unit> = FriendsResult.Failed(CloudFailure.Other)

    /** My optional province and how I heard of Mori (signals/{me}); null removes the answer. */
    suspend fun writeOrigin(province: String?, source: String?): FriendsResult<Unit> = FriendsResult.Failed(CloudFailure.Other)

    /** Live profiles of [uids] (friends only, per the rules): name, photo, badge, shared birthday. */
    fun profiles(uids: Set<String>): kotlinx.coroutines.flow.Flow<Map<String, FriendProfile>> = kotlinx.coroutines.flow.flowOf(emptyMap())

    /** My own profile as friends see it (to bring my photo to a new phone), or null when there is none yet. */
    suspend fun myProfile(): FriendsResult<FriendProfile?> = FriendsResult.Failed(CloudFailure.Other)

    /** Puts my small profile photo on my profile for friends ([jpeg] ≤ 40 KB), or removes it (null). */
    suspend fun setAvatar(jpeg: ByteArray?): FriendsResult<Unit> = FriendsResult.Failed(CloudFailure.Other)

    /** Shows my birthday ("MM-dd", no year) to friends, or stops showing it (null). */
    suspend fun setSharedBirthday(monthDay: String?): FriendsResult<Unit> = FriendsResult.Failed(CloudFailure.Other)

    /** Live shares between me and the friend of [pairId], both ways, oldest first. */
    fun pairShares(pairId: String): kotlinx.coroutines.flow.Flow<List<SharedMemory>> = kotlinx.coroutines.flow.flowOf(emptyList())
}
