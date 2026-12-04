package com.mori.memorymap.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.ColorFilter
import com.mori.memorymap.R

/**
 * Icons Figma exports as dark neutral glyphs on light glass (#2F2C33–#5E595E, measured on the PNGs, UI20 4a). On the
 * dark palette they would vanish into the dark glass, so they are tinted with the text colour there; coloured icons
 * (warm pins, gradients), the light Settings tiles and white camera glyphs keep their own colours.
 */
private val DarkGlyphs = setOf(
    R.drawable.auth_icon_back, R.drawable.auth_icon_lock, R.drawable.auth_icon_lock_small, R.drawable.auth_icon_user,
    R.drawable.settings_icon_user, R.drawable.nav_icon_friends, R.drawable.detail_icon_back, R.drawable.detail_icon_more, R.drawable.detail_icon_share,
    R.drawable.map_icon_bell, R.drawable.map_icon_import, R.drawable.map_icon_search, R.drawable.memory_icon_clock,
    R.drawable.memory_icon_pin, R.drawable.profile_icon_heart, R.drawable.profile_icon_user,
    R.drawable.camera_icon_gallery_empty,
)

/** The tint for [icon] in the current palette, or null to draw it as exported. */
fun glyphTint(@DrawableRes icon: Int): ColorFilter? =
    if (MoriPalette.dark && icon in DarkGlyphs) ColorFilter.tint(MoriColorPrimitives.globalText) else null
