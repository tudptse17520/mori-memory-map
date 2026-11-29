package com.mori.memorymap.feature.friends

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.cloud.CloudStoreException
import com.mori.memorymap.feature.cloud.MoriFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import java.text.Normalizer

/**
 * One chat theme (owner 2026-11-16: "many themes, like a messaging app but upgraded, Mori's own"): the background's colours
 * top to bottom, my bubble's gradient and ink, their bubble and ink, the accent of the controls, and [motif], the emoji
 * that drifts down for a few seconds when the chat opens or the theme changes (then the screen rests).
 */
@Immutable
data class ChatTheme(
    val id: String,
    val background: List<Color>,
    val mine: List<Color>,
    val mineInk: Color,
    val theirs: Color,
    val theirsInk: Color,
    val accent: Color,
    val motif: String?,
    val dark: Boolean = false,
)

private fun c(hex: Long) = Color(hex)

/** The catalogue, in the order the picker shows it. "mori" is the app's own look (calm background, warm bubbles). */
val ChatThemes: List<ChatTheme> = listOf(
    ChatTheme("mori", emptyList(), emptyList(), Color.White, Color.Unspecified, Color.Unspecified, Color.Unspecified, null),
    ChatTheme("dalat_sunset", listOf(c(0xFFFFE0C2), c(0xFFFFB199), c(0xFFE38AAE)), listOf(c(0xFFFF8A65), c(0xFFE0457B)), Color.White,
        c(0xF2FFFFFF), c(0xFF3A2430), c(0xFFE0457B), "🌸"),
    ChatTheme("hoian_lantern", listOf(c(0xFF3B1A0F), c(0xFF7A2E12), c(0xFFC2571A)), listOf(c(0xFFFFC34D), c(0xFFFF7A1A)), c(0xFF3B1A0F),
        c(0xE6FFF3E0), c(0xFF3B1A0F), c(0xFFFFB13B), "🏮", dark = true),
    ChatTheme("nhatrang_sea", listOf(c(0xFFD7F5FF), c(0xFF8FD8F5), c(0xFF3FA9D9)), listOf(c(0xFF22B8CF), c(0xFF1C7ED6)), Color.White,
        c(0xF2FFFFFF), c(0xFF0B3954), c(0xFF1C7ED6), "🐚"),
    ChatTheme("saigon_neon", listOf(c(0xFF0D0221), c(0xFF261447), c(0xFF3D1A6E)), listOf(c(0xFFFF2A6D), c(0xFF7B2FF7)), Color.White,
        c(0xFF2A1B4A), c(0xFFEDE7FF), c(0xFF05D9E8), "✨", dark = true),
    ChatTheme("milk_coffee", listOf(c(0xFFF6EBDD), c(0xFFE7D2B8), c(0xFFC9A27E)), listOf(c(0xFF8D5B3A), c(0xFF5D3A24)), Color.White,
        c(0xF2FFFAF3), c(0xFF4A2F1E), c(0xFF8D5B3A), "☕"),
    ChatTheme("lotus", listOf(c(0xFFFFF0F5), c(0xFFFFD1E0), c(0xFFB8E0C8)), listOf(c(0xFFF06292), c(0xFFD81B60)), Color.White,
        c(0xF2FFFFFF), c(0xFF4A1F33), c(0xFFD81B60), "🪷"),
    ChatTheme("aurora", listOf(c(0xFF061A2B), c(0xFF0F4C5C), c(0xFF2A9D8F)), listOf(c(0xFF6EE7B7), c(0xFF3B82F6)), c(0xFF06222E),
        c(0xFF14384A), c(0xFFE6FFFA), c(0xFF6EE7B7), "🌌", dark = true),
    ChatTheme("cherry_blossom", listOf(c(0xFFFFF5F8), c(0xFFFFDDE6), c(0xFFF8BBD0)), listOf(c(0xFFFF8FB1), c(0xFFFF5C8A)), Color.White,
        c(0xF2FFFFFF), c(0xFF5A2236), c(0xFFFF5C8A), "🌸"),
    ChatTheme("pine_forest", listOf(c(0xFFE8F5E9), c(0xFFB7D9BC), c(0xFF5E8C61)), listOf(c(0xFF43A047), c(0xFF1B5E20)), Color.White,
        c(0xF2FFFFFF), c(0xFF1B3A1E), c(0xFF2E7D32), "🌲"),
    ChatTheme("starry_night", listOf(c(0xFF0B1026), c(0xFF1B2A5A), c(0xFF34407A)), listOf(c(0xFFFFD166), c(0xFFF4A261)), c(0xFF1B1405),
        c(0xFF22305E), c(0xFFF1F4FF), c(0xFFFFD166), "⭐", dark = true),
    ChatTheme("cotton_candy", listOf(c(0xFFFDE2FF), c(0xFFDCE7FF), c(0xFFC9F2FF)), listOf(c(0xFFB388FF), c(0xFF7C4DFF)), Color.White,
        c(0xF2FFFFFF), c(0xFF35265A), c(0xFF7C4DFF), "🍭"),
    ChatTheme("lavender", listOf(c(0xFFF3EEFF), c(0xFFE0D4FF), c(0xFFC5B3F2)), listOf(c(0xFF9575CD), c(0xFF5E35B1)), Color.White,
        c(0xF2FFFFFF), c(0xFF2E1F4F), c(0xFF5E35B1), "💜"),
    ChatTheme("deep_ocean", listOf(c(0xFF021B33), c(0xFF033E66), c(0xFF0A6E9C)), listOf(c(0xFF48CAE4), c(0xFF0096C7)), c(0xFF012030),
        c(0xFF0C3550), c(0xFFE0F7FF), c(0xFF48CAE4), "🫧", dark = true),
    ChatTheme("rainy_day", listOf(c(0xFFE3E9EF), c(0xFFC4CFDA), c(0xFF8EA0B3)), listOf(c(0xFF607D8B), c(0xFF37474F)), Color.White,
        c(0xF2FFFFFF), c(0xFF263238), c(0xFF455A64), "💧"),
    ChatTheme("autumn_maple", listOf(c(0xFFFFF1E0), c(0xFFFFC98B), c(0xFFE07A3F)), listOf(c(0xFFE65100), c(0xFFBF360C)), Color.White,
        c(0xF2FFFFFF), c(0xFF4E2208), c(0xFFE65100), "🍁"),
    ChatTheme("mint_lime", listOf(c(0xFFF1FFF4), c(0xFFCFF7D9), c(0xFFA6EBC0)), listOf(c(0xFF2EC4B6), c(0xFF0F9D8A)), Color.White,
        c(0xF2FFFFFF), c(0xFF0D3B35), c(0xFF0F9D8A), "🍃"),
    ChatTheme("bubble_tea", listOf(c(0xFFFBF1E6), c(0xFFF0D9C2), c(0xFFD9B99B)), listOf(c(0xFFB5835A), c(0xFF7B4F2C)), Color.White,
        c(0xF2FFFFFF), c(0xFF3E2716), c(0xFF7B4F2C), "🧋"),
    ChatTheme("galaxy", listOf(c(0xFF120024), c(0xFF3A0CA3), c(0xFF7209B7)), listOf(c(0xFFF72585), c(0xFF4CC9F0)), Color.White,
        c(0xFF2B0B57), c(0xFFF3E9FF), c(0xFF4CC9F0), "🪐", dark = true),
    ChatTheme("strawberry", listOf(c(0xFFFFF0F0), c(0xFFFFC9CF), c(0xFFFF8FA3)), listOf(c(0xFFFF4D6D), c(0xFFC9184A)), Color.White,
        c(0xF2FFFFFF), c(0xFF4F0D1C), c(0xFFC9184A), "🍓"),
    ChatTheme("morning_mist", listOf(c(0xFFF7F9FC), c(0xFFE4EAF2), c(0xFFCBD5E1)), listOf(c(0xFF94A3B8), c(0xFF475569)), Color.White,
        c(0xF2FFFFFF), c(0xFF1E293B), c(0xFF475569), "☁️"),
    ChatTheme("golden_hour", listOf(c(0xFFFFF8E1), c(0xFFFFE08A), c(0xFFFFB74D)), listOf(c(0xFFFFB300), c(0xFFE65100)), Color.White,
        c(0xF2FFFFFF), c(0xFF4A3000), c(0xFFE65100), "🌻"),
    ChatTheme("matcha", listOf(c(0xFFF3F8EA), c(0xFFDCEBC2), c(0xFFA8C686)), listOf(c(0xFF7CB342), c(0xFF4B7F1F)), Color.White,
        c(0xF2FFFFFF), c(0xFF243A12), c(0xFF4B7F1F), "🍵"),
    ChatTheme("snow", listOf(c(0xFFF5FAFF), c(0xFFDDEBF8), c(0xFFB9D3EE)), listOf(c(0xFF64B5F6), c(0xFF1E88E5)), Color.White,
        c(0xF2FFFFFF), c(0xFF0D2A45), c(0xFF1E88E5), "❄️"),
)

fun chatTheme(id: String?): ChatTheme = ChatThemes.firstOrNull { it.id == id } ?: ChatThemes.first()

/** One word effect: when a message has [word], [emoji] (or the person's own [icon], a small image) rains down. */
@Immutable
data class WordEffect(val word: String, val emoji: String? = null, val icon: ByteArray? = null) {
    override fun equals(other: Any?): Boolean = other is WordEffect && other.word == word && other.emoji == emoji &&
        (other.icon?.contentHashCode() ?: 0) == (icon?.contentHashCode() ?: 0)
    override fun hashCode(): Int = word.hashCode()
}

/** Quick reactions every chat starts with (the first is the one-tap "send" when the field is empty). */
val DefaultQuickReactions = listOf("❤️", "😂", "😮", "😢", "👍", "🔥", "🫶")

/** Word effects every chat has before anyone adds their own (theirs win on the same word). */
val DefaultWordEffects = listOf(
    WordEffect("chúc mừng", "🎉"), WordEffect("yêu", "❤️"), WordEffect("sinh nhật", "🎂"), WordEffect("haha", "😂"),
    WordEffect("nhớ", "🥺"), WordEffect("cảm ơn", "🙏"), WordEffect("ngủ ngon", "🌙"), WordEffect("đi chơi", "🗺️"),
    WordEffect("mori", "✨"), WordEffect("tết", "🧧"),
)

const val CHAT_QUICK_MAX = 8
const val CHAT_EFFECTS_MAX = 20
const val CHAT_EFFECT_ICON_MAX_BYTES = 16_384
const val CHAT_EFFECT_WORD_MAX = 40

/** The chat's look as both friends set it. */
@Immutable
data class ChatStyle(
    val themeId: String = "mori",
    val quick: List<String> = DefaultQuickReactions,
    val effects: List<WordEffect> = emptyList(),
    /** Chat-streak days restored by either of the two (owner 2026-11-16), "yyyy-MM-dd". */
    val recovered: Set<String> = emptySet(),
) {
    val theme: ChatTheme get() = chatTheme(themeId)
}

/** Lower case, no Vietnamese marks ("Chúc Mừng" → "chuc mung"), đ → d, spaces squeezed. Pure. */
fun foldWords(text: String): String {
    val decomposed = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{Mn}+"), "").replace('đ', 'd').replace(Regex("\\s+"), " ").trim()
}

/**
 * The effect a message sets off: the first of the chat's own effects, then the defaults, whose word stands in the text
 * as a whole word or phrase, marks and case ignored. Null when none. Pure.
 */
fun wordEffectOf(text: String, own: List<WordEffect>, defaults: List<WordEffect> = DefaultWordEffects): WordEffect? {
    val folded = " " + foldWords(text).replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ") + " "
    val ownWords = own.map { foldWords(it.word) }.toSet()
    return (own + defaults.filterNot { foldWords(it.word) in ownWords }).firstOrNull { effect ->
        val w = foldWords(effect.word)
        w.isNotEmpty() && folded.contains(" $w ")
    }
}

/** The chat's look on the cloud: conversations/{pairId} (rules in firebase/firestore.rules), shared by both. */
interface ChatStyleRepository {
    fun style(pairId: String): Flow<ChatStyle> = flowOf(ChatStyle())
    suspend fun setTheme(pairId: String, themeId: String): FriendsResult<Unit> = FriendsResult.Failed(CloudFailure.Other)
    suspend fun setQuick(pairId: String, quick: List<String>): FriendsResult<Unit> = FriendsResult.Failed(CloudFailure.Other)
    suspend fun setEffects(pairId: String, effects: List<WordEffect>): FriendsResult<Unit> = FriendsResult.Failed(CloudFailure.Other)
    /** Restores chat-streak day [day] ("yyyy-MM-dd") for both of us. */
    suspend fun addRecovered(pairId: String, day: String): FriendsResult<Unit> = FriendsResult.Failed(CloudFailure.Other)
}

class FirestoreChatStyleRepository(
    private val uid: () -> String?,
    private val firestore: () -> FirebaseFirestore = MoriFirestore::get,
) : ChatStyleRepository {
    private fun doc(pairId: String) = firestore().collection("conversations").document(pairId)

    override fun style(pairId: String): Flow<ChatStyle> = callbackFlow {
        if (uid() == null) { trySend(ChatStyle()); awaitClose { }; return@callbackFlow }
        trySend(ChatStyle())
        val registration = doc(pairId).addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            @Suppress("UNCHECKED_CAST")
            val quick = (snapshot.get("quick") as? List<Any?>)?.filterIsInstance<String>()?.take(CHAT_QUICK_MAX)
            @Suppress("UNCHECKED_CAST")
            val effects = (snapshot.get("effects") as? List<Any?>).orEmpty().mapNotNull { item ->
                val m = item as? Map<*, *> ?: return@mapNotNull null
                val word = (m["word"] as? String)?.take(CHAT_EFFECT_WORD_MAX) ?: return@mapNotNull null
                WordEffect(word, m["emoji"] as? String, (m["icon"] as? Blob)?.toBytes())
            }
            @Suppress("UNCHECKED_CAST")
            val recovered = (snapshot.get("recovered") as? List<Any?>)?.filterIsInstance<String>()?.toSet().orEmpty()
            trySend(ChatStyle(snapshot.getString("theme") ?: "mori", quick?.ifEmpty { null } ?: DefaultQuickReactions, effects, recovered))
        }
        awaitClose { registration.remove() }
    }

    private suspend fun write(pairId: String, fields: Map<String, Any>): FriendsResult<Unit> = try {
        val me = uid() ?: throw CloudStoreException(CloudFailure.PermissionDenied)
        MoriFirestore.call {
            doc(pairId).set(fields + mapOf("updatedAt" to FieldValue.serverTimestamp(), "updatedBy" to me),
                com.google.firebase.firestore.SetOptions.merge()).await()
        }
        FriendsResult.Ok(Unit)
    } catch (failure: CloudStoreException) {
        FriendsResult.Failed(failure.failure)
    }

    override suspend fun addRecovered(pairId: String, day: String) = write(pairId, mapOf("recovered" to FieldValue.arrayUnion(day)))

    override suspend fun setTheme(pairId: String, themeId: String) = write(pairId, mapOf("theme" to chatTheme(themeId).id))

    override suspend fun setQuick(pairId: String, quick: List<String>) =
        write(pairId, mapOf("quick" to quick.distinct().take(CHAT_QUICK_MAX)))

    override suspend fun setEffects(pairId: String, effects: List<WordEffect>) = write(pairId, mapOf("effects" to
        effects.take(CHAT_EFFECTS_MAX).map { e ->
            buildMap<String, Any> {
                put("word", e.word.take(CHAT_EFFECT_WORD_MAX))
                e.emoji?.let { put("emoji", it.take(32)) }
                e.icon?.takeIf { it.size <= CHAT_EFFECT_ICON_MAX_BYTES }?.let { put("icon", Blob.fromBytes(it)) }
            }
        }))
}
