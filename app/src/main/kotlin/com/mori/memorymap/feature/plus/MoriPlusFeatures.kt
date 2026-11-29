package com.mori.memorymap.feature.plus

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriTileHue

internal data class MoriPlusFeature(
    @DrawableRes val icon: Int,
    val hue: MoriTileHue,
    @StringRes val title: Int,
    @StringRes val body: Int,
    val destination: PlusDestination,
)

internal val moriPlusGroups = listOf(
    R.string.plus_group_maps to listOf(
        MoriPlusFeature(R.drawable.line_icon_user_round, MoriTileHue.Gold, R.string.plus_world, R.string.plus_world_body, PlusDestination.World),
        MoriPlusFeature(R.drawable.line_icon_send, MoriTileHue.Azure, R.string.plus_tour, R.string.plus_tour_body, PlusDestination.Tour),
        MoriPlusFeature(R.drawable.line_icon_map_pinned, MoriTileHue.Mint, R.string.plus_trips, R.string.plus_trips_body, PlusDestination.Trips),
        MoriPlusFeature(R.drawable.line_icon_brush, MoriTileHue.Mint, R.string.plus_art_maps, R.string.plus_art_maps_body, PlusDestination.ArtMap),
        MoriPlusFeature(R.drawable.line_icon_stamp, MoriTileHue.Coral, R.string.plus_passport, R.string.plus_passport_body, PlusDestination.Passport),
        MoriPlusFeature(R.drawable.line_icon_scan_search, MoriTileHue.Violet, R.string.plus_constellation, R.string.plus_constellation_body, PlusDestination.Constellation)),
    R.string.plus_group_memories to listOf(
        MoriPlusFeature(R.drawable.line_icon_hourglass, MoriTileHue.Violet, R.string.plus_capsule, R.string.plus_capsule_body, PlusDestination.Capsules),
        MoriPlusFeature(R.drawable.line_icon_jar, MoriTileHue.Gold, R.string.plus_jar, R.string.plus_jar_body, PlusDestination.Jar)),
    R.string.plus_group_friends to listOf(
        MoriPlusFeature(R.drawable.line_icon_locate_fixed, MoriTileHue.Mint, R.string.plus_live, R.string.plus_live_body, PlusDestination.Live),
        MoriPlusFeature(R.drawable.line_icon_map_pinned, MoriTileHue.Gold, R.string.plus_drops, R.string.plus_drops_body, PlusDestination.Drops),
        MoriPlusFeature(R.drawable.line_icon_users, MoriTileHue.Coral, R.string.plus_crossings, R.string.plus_crossings_body, PlusDestination.Crossings),
        MoriPlusFeature(R.drawable.line_icon_heart, MoriTileHue.Rose, R.string.plus_duo, R.string.plus_duo_body, PlusDestination.Duo)),
    R.string.plus_group_joy to listOf(
        MoriPlusFeature(R.drawable.line_icon_flame, MoriTileHue.Gold, R.string.plus_flames, R.string.plus_flames_body, PlusDestination.Flames),
        // Owner 2026-11-16: palettes, backgrounds and fonts for the whole app.
        MoriPlusFeature(R.drawable.line_icon_brush, MoriTileHue.Violet, R.string.plus_look, R.string.plus_look_body, PlusDestination.Look),
        MoriPlusFeature(R.drawable.line_icon_palette, MoriTileHue.Azure, R.string.studio_title, R.string.studio_plus_description, PlusDestination.CameraStudio)),
)
