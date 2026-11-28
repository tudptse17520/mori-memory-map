package com.mori.memorymap.feature.settings

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontFamily
import com.mori.memorymap.designsystem.MoriLook
import com.mori.memorymap.designsystem.MoriLookState
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.accentPalette
import com.mori.memorymap.designsystem.backdropStyle
import com.mori.memorymap.feature.plus.MoriPlusStatus
import com.mori.memorymap.feature.plus.accountPreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A font the person can choose for the whole app (Mori+). [family] null: the approved Inter. */
@Immutable
data class MoriFontChoice(val id: String, val name: String, val family: FontFamily?)

/**
 * The fonts: Inter (approved), the phone's own families (always Vietnamese-ready), then the bundled open fonts
 * ([MoriBundledFonts], SIL Open Font License).
 */
val MoriFonts: List<MoriFontChoice> get() = listOf(
    MoriFontChoice("inter", "Inter", null),
    MoriFontChoice("system_sans", "Roboto", FontFamily.SansSerif),
    MoriFontChoice("system_serif", "Noto Serif", FontFamily.Serif),
    MoriFontChoice("system_mono", "Mono", FontFamily.Monospace),
) + MoriBundledFonts

/** The person's look (Mori+, owner 2026-11-16): palette, background and font ids, kept on this phone. */
@Immutable
data class MoriLookChoice(val palette: String = "sapphire", val backdrop: String = "calm", val font: String = "inter")

class MoriLookStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("mori-look", Context.MODE_PRIVATE)
    private var uid = MoriPlusStatus.signedInUid(context)
    private val state = MutableStateFlow(MoriLookChoice())
    val choice: StateFlow<MoriLookChoice> = state.asStateFlow()

    init {
        val keys = listOf("palette", "backdrop", "font")
        if (keys.any(prefs::contains)) {
            prefs.edit().apply {
                val owner = uid
                for (key in keys) {
                    val legacy = prefs.getString(key, null)
                    if (legacy != null && owner != null && !prefs.contains(accountPreference(owner, key))) {
                        putString(accountPreference(owner, key), legacy)
                    }
                    remove(key)
                }
            }.apply()
        }
        state.value = savedChoice(uid)
    }

    internal fun bindAccount(account: String?) {
        if (account == uid) return
        uid = account
        state.value = savedChoice(account)
    }

    private fun savedChoice(account: String?): MoriLookChoice {
        if (account == null) return MoriLookChoice()
        val defaults = MoriLookChoice()
        return MoriLookChoice(
            prefs.getString(accountPreference(account, "palette"), defaults.palette) ?: defaults.palette,
            prefs.getString(accountPreference(account, "backdrop"), defaults.backdrop) ?: defaults.backdrop,
            prefs.getString(accountPreference(account, "font"), defaults.font) ?: defaults.font,
        )
    }

    fun set(choice: MoriLookChoice) {
        val account = uid ?: return
        prefs.edit().putString(accountPreference(account, "palette"), choice.palette)
            .putString(accountPreference(account, "backdrop"), choice.backdrop)
            .putString(accountPreference(account, "font"), choice.font).apply()
        state.value = choice
    }

    companion object {
        @Volatile private var instance: MoriLookStore? = null
        fun of(context: Context): MoriLookStore = instance ?: synchronized(this) {
            instance ?: MoriLookStore(context.applicationContext).also { instance = it }
        }

        /** Shows [choice] on every screen while Mori+ is on ([plus]); otherwise the approved look. */
        fun apply(choice: MoriLookChoice, plus: Boolean) {
            MoriLookState.look = if (plus) MoriLook(accentPalette(choice.palette), backdropStyle(choice.backdrop)) else MoriLook()
            MoriTypography.fontFamily = (if (plus) MoriFonts.firstOrNull { it.id == choice.font }?.family else null) ?: MoriTypography.inter
        }
    }
}
