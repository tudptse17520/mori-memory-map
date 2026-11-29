package com.mori.admin.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.TimeText

/**
 * "Đại dương", the dark look of the Mori Admin page on the laptop and phone (owner request 2026-11-15: one look on all
 * three): deep navy, glass cards, sapphire and teal. Gold stays for Mori+ only ([Gold]).
 */
object Ocean {
    val bg = Color(0xFF051019)
    val card = Color(0xFF0E1C29)
    val cardHigh = Color(0xFF162A3D)
    val track = Color(0xFF1C2E40)
    val ink = Color(0xFFEDF4FB)
    val ink2 = Color(0xFFB4C4D6)
    val ink3 = Color(0xFF8598AE)
    val sapphire = Color(0xFF7D97FF)
    val teal = Color(0xFF39D0BF)
    val onAccent = Color(0xFF08131D)
    val good = Color(0xFF3FD59A)
    val warn = Color(0xFFFFC266)
    val bad = Color(0xFFFF7A85)
    val sheen = Brush.linearGradient(listOf(sapphire, teal))
    /** The soft lights behind every screen, as on the page (drawn once, nothing moves). */
    val glowTop = Color(0xFF2546D6).copy(alpha = 0.38f)
    val glowBottom = Color(0xFF12A594).copy(alpha = 0.26f)
}

/** Mori+ gold, the watch edition of the phone's Mori+ palette. */
object Gold {
    val light = Color(0xFFFFF1C9)
    val main = Color(0xFFF2C463)
    val deep = Color(0xFFB9802A)
    val ink = Color(0xFF3A2400)
    val container = Color(0xFF3B2A0E)
    val surface = Color(0xFF1C1810)
    val surfaceHigh = Color(0xFF29231A)
    val track = Color(0xFF2E281C)
    val muted = Color(0xFFCBBFA6)
    val good = Color(0xFF5FD39A)
    val warn = Color(0xFFFFC266)
    val bad = Color(0xFFFF7A7A)

    val sheen = Brush.linearGradient(listOf(light, main, deep))
}

private val OceanColors = ColorScheme(
    primary = Ocean.sapphire,
    primaryDim = Color(0xFF5B74E0),
    primaryContainer = Color(0xFF1D2C66),
    onPrimary = Ocean.onAccent,
    onPrimaryContainer = Ocean.ink,
    secondary = Ocean.teal,
    secondaryDim = Color(0xFF2BA596),
    secondaryContainer = Ocean.cardHigh,
    onSecondary = Ocean.onAccent,
    onSecondaryContainer = Ocean.ink,
    tertiary = Gold.main,
    surfaceContainerLow = Ocean.card,
    surfaceContainer = Ocean.card,
    surfaceContainerHigh = Ocean.cardHigh,
    onSurface = Ocean.ink,
    onSurfaceVariant = Ocean.ink2,
    outline = Color(0xFF4F6378),
    outlineVariant = Color(0xFF243548),
    background = Ocean.bg,
    onBackground = Ocean.ink,
    error = Ocean.bad,
    onError = Color(0xFF3A0B10),
    errorContainer = Color(0xFF45161F),
    onErrorContainer = Color(0xFFFFDADF),
)

@Composable
fun MoriAdminTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = OceanColors) {
        Box(Modifier.fillMaxSize().background(Ocean.bg).drawBehind {
            drawCircle(Brush.radialGradient(listOf(Ocean.glowTop, Color.Transparent), Offset(size.width * 0.2f, 0f), size.minDimension * 0.9f))
            drawCircle(Brush.radialGradient(listOf(Ocean.glowBottom, Color.Transparent), Offset(size.width * 0.85f, size.height), size.minDimension * 0.8f))
        }) { content() }
    }
}

/**
 * The time, only while the screen is at its top: it fades out as soon as the list scrolls, so it never covers a line
 * (owner 2026-11-15: nothing hidden or cut on the watch). Only a change of "at the top" recomposes it.
 */
@Composable
fun TopTime(state: androidx.wear.compose.foundation.lazy.TransformingLazyColumnState) {
    val atTop by remember(state) { derivedStateOf { !state.canScrollBackward } }
    AnimatedVisibility(atTop, enter = fadeIn(), exit = fadeOut()) { MoriTimeText() }
}

/** The time at the top on a dark pill, so it stays readable over content that scrolls under it. */
@Composable
fun MoriTimeText() {
    TimeText(backgroundColor = Ocean.bg.copy(alpha = 0.88f))
}
