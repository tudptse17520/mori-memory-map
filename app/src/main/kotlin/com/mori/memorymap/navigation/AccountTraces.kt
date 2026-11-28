package com.mori.memorymap.navigation

import android.content.Context
import com.mori.memorymap.feature.capture.HistorySeen
import com.mori.memorymap.feature.profile.ProfileExtrasStore
import com.mori.memorymap.feature.search.SearchHistory
import com.mori.memorymap.designsystem.MoriPalette
import com.mori.memorymap.feature.control.AppControlStore
import com.mori.memorymap.feature.plus.MoriPlusStatus
import com.mori.memorymap.feature.plus.PlusDestination
import com.mori.memorymap.feature.settings.MoriLookStore
import java.io.File

/**
 * UI20 S2: what one account's use leaves on this device that the next account to sign in should not see: the recent
 * searches, the "Lịch sử" seen list, and the avatar and birthday kept on this device. Local memories and
 * cloud sync state are stored per account.
 */
class AccountTraces(private val filesDir: File, private val forgetProfile: () -> Unit = {}, private val forgetSeen: () -> Unit) {
    fun clear() {
        File(filesDir, SearchHistory.FILE_NAME).delete()
        forgetSeen()
        forgetProfile()
    }

    companion object {
        fun of(context: Context): AccountTraces =
            AccountTraces(context.applicationContext.filesDir, {
                applyAccountAppearance(context, null)
                ProfileExtrasStore.of(context).clear()
            }) { HistorySeen.of(context).forget() }
    }
}

/** Bind before navigating so the first signed-out frame uses the ordinary Mori palette. */
internal fun applyAccountAppearance(context: Context, uid: String?) {
    val plus = MoriPlusStatus.of(context)
    val look = MoriLookStore.of(context)
    look.bindAccount(uid)
    plus.bindAccount(uid)
    val active = plus.active.value
    MoriPalette.plus = active
    MoriLookStore.apply(look.choice.value, active && AppControlStore.state.value.enabled(PlusDestination.Look))
}
