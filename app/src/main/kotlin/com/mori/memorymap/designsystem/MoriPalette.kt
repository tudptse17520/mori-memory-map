package com.mori.memorymap.designsystem

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Which palette every Mori colour token resolves to (UI20 4a). It is snapshot state: a composable or a draw block that
 * reads a token is invalidated when the palette switches, so a change applies at once on every open screen without
 * recreating the Activity, and the many call sites keep reading the same token names. Set only by the host
 * ([com.mori.memorymap.MainActivity]); the dark values are inferred from the light Figma tokens (Figma has no dark
 * frames), pending the owner's review.
 */
object MoriPalette {
    var dark: Boolean by mutableStateOf(false)
        internal set

    /**
     * Mori+ (owner request 2026-11-13: when upgraded the app's look changes too): the warm accents turn deep gold over
     * a warm ivory base, like the gold edition of the icon. Same contrast rules as the warm palette.
     */
    var plus: Boolean by mutableStateOf(false)
        internal set
}

/** The token for the current palette. */
internal fun themed(light: Color, dark: Color): Color = if (MoriPalette.dark) dark else light

/** The token for the current palette, with its own values while Mori+ is on. */
internal fun themed(light: Color, dark: Color, plusLight: Color, plusDark: Color): Color =
    if (MoriPalette.plus) themed(plusLight, plusDark) else themed(light, dark)
