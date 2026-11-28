package com.mori.memorymap.navigation

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import com.mori.memorymap.feature.cloud.CloudServices
import com.mori.memorymap.feature.gallery.PhotoLibrary
import com.mori.memorymap.feature.memory.MemoryStores
import com.mori.memorymap.feature.profile.ProfileExtrasStore
import com.mori.memorymap.feature.settings.AppearanceStore
import com.mori.memorymap.feature.streak.StreakServices

/** Explicit host dependencies. Providers remain lazy; merely rendering Onboarding does not create cloud services. */
class MoriHostEnvironment(
    val cloud: () -> CloudServices,
    val local: () -> MemoryStores,
    val appearance: () -> AppearanceStore,
    val streak: () -> StreakServices,
    val profile: () -> ProfileExtrasStore,
    val photoLibrary: PhotoLibrary? = null,
) {
    companion object {
        fun of(context: Context) = MoriHostEnvironment(
            { CloudServices.of(context) }, { MemoryStores.of(context) }, { AppearanceStore.of(context) }, { StreakServices.of(context) }, { ProfileExtrasStore.of(context) })
    }
}

val LocalMoriHostEnvironment = staticCompositionLocalOf<MoriHostEnvironment?> { null }
