package com.mori.memorymap.feature.friends

import androidx.compose.runtime.Immutable
import com.mori.memorymap.feature.cloud.CloudFailure
import java.security.SecureRandom

/** An accepted friend (UI16 E3): the pair's document id, and only a display name (no email, no phone, no photo). */
@Immutable
data class Friend(val pairId: String, val uid: String, val name: String, val sharedCount: Int = 0,
    /** The friend shows the Mori+ badge (their Mori+ is on and they allow friends to see it). */
    val plus: Boolean = false,
    val chatAccess: ChatAccess = ChatAccess.Open,
    val closeFriend: Boolean = false)

enum class ChatAccess { Open, BlockedByMe, Unavailable }

/**
 * A pending friendship (Friends / Requests 165:355). [incoming]: someone redeemed my code and waits for my answer;
 * otherwise I redeemed theirs and wait for them.
 */
@Immutable
data class FriendRequest(val pairId: String, val name: String, val incoming: Boolean)

/**
 * One memory shared on purpose with one friend (UI16 E3/E4): what the recipient can read, exactly what was sent.
 * [latitude]/[longitude] only when the sender turned on precise location; [thumbnail] a JPEG ≤ 90 KB or null.
 */
@Immutable
data class SharedMemory(
    val id: String,
    val pairId: String,
    val incoming: Boolean,
    /** The other person: the sender of an incoming share, the recipient of an outgoing one. */
    val otherName: String,
    val title: String?,
    val note: String?,
    val capturedAt: Long,
    val placeName: String?,
    val latitude: Double?,
    val longitude: Double?,
    val thumbnail: ByteArray?,
    val hidden: Boolean,
    /** "Lời nhắn địa điểm" (Mori+): locked until the recipient stands at its place. */
    val placeLock: Boolean = false,
    /** When it was sent (server time); orders it among the pair's messages in the chat. Null while pending. */
    val sentAtMillis: Long? = null,
) {
    override fun equals(other: Any?): Boolean = other is SharedMemory && other.id == id && other.hidden == hidden &&
        other.title == title && other.pairId == pairId && other.incoming == incoming
    override fun hashCode(): Int = id.hashCode()
}

/**
 * A friend's profile as it is now, read live (owner 2026-11-16: a new photo shows at once): their current name, their
 * small profile photo (JPEG ≤ 40 KB) and when it changed, the Mori+ badge, and their birthday ("MM-dd") only while they
 * show it to friends.
 */
@Immutable
data class FriendProfile(
    val uid: String,
    val name: String?,
    val avatar: ByteArray?,
    val avatarAt: Long,
    val plus: Boolean,
    val birthday: String?,
) {
    override fun equals(other: Any?): Boolean = other is FriendProfile && other.uid == uid && other.name == name &&
        other.avatarAt == avatarAt && other.plus == plus && other.birthday == birthday && other.avatar.contentEquals(avatar)
    override fun hashCode(): Int = uid.hashCode() * 31 + avatarAt.hashCode()
}

/** Largest profile photo the rules accept on users/{uid}.avatar (bytes). */
const val AVATAR_MAX_BYTES = 40_960

/** "MM-dd" of a birthday for friends: day and month only, never the year. Pure. */
fun birthdayForFriends(day: Int, month: Int): String? =
    if (day in 1..31 && month in 1..12) "%02d-%02d".format(java.util.Locale.ROOT, month, day) else null

/** One person's reaction to a share (owner request 2026-11-12): an emoji, theirs or mine. */
@Immutable
data class ShareReaction(val uid: String, val emoji: String, val mine: Boolean)

/** Longest reaction the rules accept (an emoji with modifiers, or a Mori reaction's code). */
const val REACTION_MAX_CHARS = 32

/** One friend's reaction to one of my memories (the photo viewer's "Thêm cảm xúc", owner 2026-11-16). */
@Immutable
data class MemoryReaction(val uid: String, val name: String?, val emoji: String)

/**
 * The reactions to one of my memories, gathered from every share of it: who it was shared with, what each friend
 * chose, and mine (sent on those shares too). [loaded] false until the server answered; [failed] when it could not.
 */
@Immutable
data class MemoryReactions(val loaded: Boolean = false, val failed: Boolean = false, val shareIds: List<String> = emptyList(),
    val sharedWith: Int = 0, val friends: List<MemoryReaction> = emptyList())

/** Friends' reactions (never mine), one per friend, from the reactions of each share of a memory. Pure. */
fun memoryReactionList(perShare: List<List<ShareReaction>>, names: Map<String, String?>): List<MemoryReaction> =
    perShare.flatten().filter { !it.mine }.distinctBy { it.uid }.map { MemoryReaction(it.uid, names[it.uid], it.emoji) }

/** Reactions grouped for the summary chips: each emoji with its count, the most used first, mine marked. Pure. */
fun reactionSummary(reactions: List<ShareReaction>): List<Triple<String, Int, Boolean>> =
    reactions.groupBy { it.emoji }.map { (emoji, list) -> Triple(emoji, list.size, list.any { it.mine }) }
        .sortedWith(compareByDescending<Triple<String, Int, Boolean>> { it.second }.thenBy { it.first })

/** Everything the Friends tab shows, read from the server in one go. */
@Immutable
data class FriendsOverview(
    val friends: List<Friend> = emptyList(),
    val requests: List<FriendRequest> = emptyList(),
    val received: List<SharedMemory> = emptyList(),
    val sent: List<SharedMemory> = emptyList(),
    val blockedChats: List<Friend> = emptyList(),
) {
    val conversations: List<Friend> get() = friends + blockedChats
}

/** A one-time code of mine and when it stops working. */
@Immutable
data class Invite(val code: String, val expiresAtMillis: Long)

/** The result of entering a friend's code (Friend / Invite sent 502:1130, Invite expired 502:1170). */
sealed interface RedeemResult {
    data class Sent(val inviterName: String) : RedeemResult
    data object NotUsable : RedeemResult // unknown, expired or already used: the same answer, nothing to probe
    data object Own : RedeemResult
    data object AlreadyFriends : RedeemResult
    data object Malformed : RedeemResult
    data class Failed(val failure: CloudFailure) : RedeemResult
}

/** Result of a Friends operation that returns a value. */
sealed interface FriendsResult<out T> {
    data class Ok<T>(val value: T) : FriendsResult<T>
    data class Failed(val failure: CloudFailure) : FriendsResult<Nothing>
}

/** What a share will contain, built from a memory and shown in the preview before sending. */
@Immutable
data class ShareDraft(
    val memoryId: String,
    val title: String?,
    val note: String?,
    val capturedAt: Long,
    val placeName: String?,
    /** The memory's exact point; sent only when [preciseLocation]. */
    val latitude: Double?,
    val longitude: Double?,
    val preciseLocation: Boolean = false,
    val thumbnail: ByteArray? = null,
    /** "Lời nhắn địa điểm" (Mori+): the friend opens it only standing at its place (needs the exact point). */
    val placeLock: Boolean = false,
) {
    val sendsLocation: Boolean get() = (preciseLocation || placeLock) && latitude != null && longitude != null
    override fun equals(other: Any?): Boolean = other is ShareDraft && other.memoryId == memoryId &&
        other.preciseLocation == preciseLocation && other.placeLock == placeLock && (other.thumbnail == null) == (thumbnail == null)
    override fun hashCode(): Int = memoryId.hashCode()
}

/**
 * Invite codes (UI16 E2): 12 characters from an alphabet without 0/O/1/I (the rules check the same pattern), from a
 * secure random source: 32^12 ≈ 1.2 × 10^18 codes, one use, 7 days.
 */
object InviteCodes {
    const val LENGTH = 12
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val LIFETIME_MILLIS = 7L * 24 * 60 * 60 * 1000

    /** Shorter than the rules' 7 days by a margin, so a slightly fast device clock is still accepted. */
    const val CLOCK_MARGIN_MILLIS = 5L * 60 * 1000

    private val random = SecureRandom()

    fun generate(next: (Int) -> Int = random::nextInt): String =
        buildString { repeat(LENGTH) { append(ALPHABET[next(ALPHABET.length)]) } }

    /** What the user typed, made comparable: spaces and dashes dropped, upper case; null when it cannot be a code. */
    fun normalize(input: String): String? {
        val code = input.filterNot { it.isWhitespace() || it == '-' }.uppercase()
        return code.takeIf { it.length == LENGTH && it.all { c -> c in ALPHABET } }
    }

    /** The code stays in the URL fragment. Hosting serves a public, static invitation page. */
    fun webLink(project: String, code: String, showPlus: Boolean = false): String {
        require(normalize(code) == code)
        require(project.matches(Regex("[a-z0-9][a-z0-9-]*[a-z0-9]")))
        val appearance = if (showPlus) "/plus" else ""
        return "https://$project.web.app/invite.html#$code$appearance"
    }

    private val appLink = Regex("mori://invite/([A-HJ-NP-Z2-9]{12})")
    fun fromAppLink(link: String?): String? = link?.let { appLink.matchEntire(it)?.groupValues?.get(1) }

    /** Shown and shared as two groups of six ("ABCDEF-GH2345") to make reading it aloud easier. */
    fun display(code: String): String = code.chunked(6).joinToString("-")
}

/** Document id of the friendship of two uids (the rules compute the same). */
fun pairOf(a: String, b: String): String = if (a < b) "${a}_$b" else "${b}_$a"

internal fun chatPeer(pairId: String, me: String): String? {
    val members = pairId.split('_', limit = 3)
    if (members.size != 2 || me !in members || members[0] == members[1]) return null
    return members.firstOrNull { it != me && it.isNotBlank() }
}

/**
 * Embedded thumbnail (UI16 E4, inferred: Figma shows full photos, which need Storage/Blaze). Tries the steps in order
 * (longest side, JPEG quality) until the result fits [MAX_THUMBNAIL_BYTES]; null when none does (the share is sent
 * without a picture). [encode] returns a JPEG re-encoded from pixels only, so no EXIF/GPS is carried.
 */
fun fitThumbnail(encode: (maxSide: Int, quality: Int) -> ByteArray?): ByteArray? {
    for ((side, quality) in THUMBNAIL_STEPS) {
        val bytes = encode(side, quality) ?: return null
        if (bytes.size <= MAX_THUMBNAIL_BYTES) return bytes
    }
    return null
}

const val MAX_THUMBNAIL_BYTES = 92_160 // 90 KB, as the rules allow
val THUMBNAIL_STEPS = listOf(640 to 80, 640 to 65, 480 to 65, 480 to 50, 360 to 50, 240 to 45)

/** A JPEG has no EXIF block when it carries no APP1 "Exif" segment (what [fitThumbnail]'s encoder must produce). */
fun jpegHasExif(bytes: ByteArray): Boolean {
    if (bytes.size < 4 || bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte()) return false
    var i = 2
    while (i + 4 <= bytes.size && bytes[i] == 0xFF.toByte()) {
        val marker = bytes[i + 1].toInt() and 0xFF
        if (marker == 0xDA) return false // start of scan: no more metadata segments
        val length = ((bytes[i + 2].toInt() and 0xFF) shl 8) or (bytes[i + 3].toInt() and 0xFF)
        if (marker == 0xE1 && i + 10 <= bytes.size && String(bytes, i + 4, 4, Charsets.US_ASCII) == "Exif") return true
        i += 2 + length
    }
    return false
}
