package com.mori.memorymap.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.mori.memorymap.designsystem.LocalFlameLegend
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.plus.FlameLegendScreen
import com.mori.memorymap.feature.plus.FlameLegendStore
import com.mori.memorymap.feature.plus.PlusDestination
import com.mori.memorymap.feature.plus.wornLegend
import com.mori.memorymap.feature.streak.StreakData
import com.mori.memorymap.feature.streak.photoStreakSummary
import com.mori.memorymap.feature.streak.streakDay

/** The route of each Mori+ destination. Pure. */
internal fun PlusDestination.route(): AppRoute = when (this) {
    PlusDestination.Passport -> AppRoute.Passport
    PlusDestination.Tour, PlusDestination.ArtMap -> AppRoute.MemoryMap
    PlusDestination.Flames -> AppRoute.FlameLegends
    PlusDestination.Capsules -> AppRoute.Capsules
    PlusDestination.Constellation -> AppRoute.Constellation
    PlusDestination.Jar -> AppRoute.Jar
    // Live location (2026-11-17): the main map, with its live panel open (it used to stop on the Friends tab).
    PlusDestination.Live -> AppRoute.MemoryMap
    PlusDestination.Crossings -> AppRoute.Crossings
    PlusDestination.Duo -> AppRoute.Duo
    // A place note is a share with its place lock on: chosen when sending a memory to a friend.
    PlusDestination.Drops -> AppRoute.Friends
    PlusDestination.World -> AppRoute.World3D
    PlusDestination.Trips -> AppRoute.Trips
    // "Giao diện của bạn" (owner 2026-11-16) lives in Settings → Giao diện.
    PlusDestination.Look -> AppRoute.Appearance
    PlusDestination.CameraStudio -> AppRoute.CameraStudio
}

/** The best photo streak on this device (0 while unknown). */
@Composable
internal fun bestPhotoStreak(): Int {
    val context = LocalContext.current
    val environment = LocalMoriHostEnvironment.current ?: remember(context) { MoriHostEnvironment.of(context) }
    val data by environment.streak().photo.flow.collectAsState()
    return remember(data) {
        (data as? StreakData.Ready)?.let { photoStreakSummary(it.days.keys, streakDay(System.currentTimeMillis())).best } ?: 0
    }
}

/** Every streak flame in the app wears the chosen "Lửa huyền thoại" once the best streak has opened it. */
@Composable
internal fun ProvideFlameLegend(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { FlameLegendStore.of(context) }
    val chosen by store.chosen.collectAsState()
    // Plain Mori (owner 2026-11-18): the ordinary flame; a chosen legend is worn again once Mori+ is on.
    val plusOn = com.mori.memorymap.feature.plus.rememberPlusOn()
    CompositionLocalProvider(LocalFlameLegend provides if (plusOn) wornLegend(chosen, bestPhotoStreak()) else
        com.mori.memorymap.designsystem.FlameLegend.None, content = content)
}

/** The screens of the Mori+ features (kept out of the main route switch). */
@Composable
internal fun PlusRouteContent(route: AppRoute, navigation: AppNavViewModel, memories: MemoryRepository,
    social: () -> com.mori.memorymap.feature.plus.SocialPlusViewModel = { error("no friends here") }) {
    val context = LocalContext.current
    when (route) {
        AppRoute.FlameLegends -> FlameLegendScreen(remember(context) { FlameLegendStore.of(context) }, bestPhotoStreak(),
            onBack = { navigation.back(route) })
        AppRoute.Capsules -> com.mori.memorymap.feature.plus.CapsuleShelfScreen(memories,
            onOpen = { memory -> navigation.navigate(route, AppRoute.MemoryDetail, argument = memory.id) },
            onBack = { navigation.back(route) })
        AppRoute.Constellation -> com.mori.memorymap.feature.plus.ConstellationScreen(memories,
            onOpen = { memory -> navigation.navigate(route, AppRoute.MemoryDetail, argument = memory.id) },
            onBack = { navigation.back(route) })
        AppRoute.Jar -> com.mori.memorymap.feature.plus.jar.FireflyJarScreen(memories,
            onOpen = { memory -> navigation.navigate(route, AppRoute.MemoryDetail, argument = memory.id) },
            onBack = { navigation.back(route) })
        AppRoute.Crossings -> com.mori.memorymap.feature.plus.CrossingsScreen(social(), memories,
            onOpen = { memory -> navigation.navigate(route, AppRoute.MemoryDetail, argument = memory.id) },
            onBack = { navigation.back(route) })
        AppRoute.Duo -> com.mori.memorymap.feature.plus.duo.DuoMapScreen(social(), memories, onBack = { navigation.back(route) })
        AppRoute.Trips -> com.mori.memorymap.feature.plus.trips.TripsScreen(memories,
            onOpen = { memory -> navigation.navigate(route, AppRoute.MemoryDetail, argument = memory.id) },
            onBack = { navigation.back(route) })
        AppRoute.World3D -> com.mori.memorymap.feature.plus.world.WorldScreen(memories,
            onOpen = { memory -> navigation.navigate(route, AppRoute.MemoryDetail, argument = memory.id) },
            onBack = { navigation.back(route) })
        else -> Unit
    }
}
