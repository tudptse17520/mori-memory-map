package com.mori.memorymap.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

private val LocalMoriColors = staticCompositionLocalOf<MoriColors> {
    error("MoriTheme.colors requires an enclosing MoriTheme.")
}

private val LocalMoriTypography = staticCompositionLocalOf<MoriTypography> {
    error("MoriTheme.typography requires an enclosing MoriTheme.")
}
private val LocalMoriShapes = staticCompositionLocalOf<MoriShapes> {
    error("MoriTheme.shapes requires an enclosing MoriTheme.")
}
private val LocalMoriSpacing = staticCompositionLocalOf<MoriSpacing> {
    error("MoriTheme.spacing requires an enclosing MoriTheme.")
}

object MoriTheme {
    val colors: MoriColors
        @Composable
        @ReadOnlyComposable
        get() = LocalMoriColors.current

    val typography: MoriTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalMoriTypography.current

    val shapes: MoriShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalMoriShapes.current

    val spacing: MoriSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalMoriSpacing.current
}

/**
 * Opt-in approved Mori colors, typography, corner radii and spacing.
 *
 * Consumers use the typed MoriTheme tokens explicitly. Ambient Material roles
 * remain inherited: no complete Material color/typography/shape mapping is
 * inferred from source styles. The foundation host remains unchanged.
 */
@Composable
fun MoriTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalMoriColors provides MoriColors,
        LocalMoriTypography provides MoriTypography,
        LocalMoriShapes provides MoriShapes,
        LocalMoriSpacing provides MoriSpacing,
        content = content,
    )
}
