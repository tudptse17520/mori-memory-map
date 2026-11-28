package com.mori.memorymap.feature.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriPalette

/**
 * Mori Camera styles (Figma, scoped to Camera / Preview: "Existing screens and shared global masters remain
 * unchanged"). They are not Core GLASS: Figma uses a plain background blur (12–20) under a 64–96 % fill. The live
 * camera preview is a platform surface that cannot be a Compose backdrop, so the blur is not drawn; fills, top
 * highlight, light edge, inner and drop shadows are the Figma values (report UI04.5).
 */
internal enum class CameraSurface(
    // Read when drawn (owner 2026-11-13): the palette (sapphire, or Mori+ gold) can change while the app runs.
    private val lightFillOf: () -> Brush,
    private val lightInner: Color,
    private val dropAlpha: Float,
    val dropY: Dp,
    val dropRadius: Dp,
    /** UI20 4a: the surface in the dark palette (inferred); null = the same as light (the dark and warm styles). */
    private val darkFillOf: (() -> Brush)? = null,
) {
    /** Mori Camera / Dark Camera Glass: #433731 @ 64 %. */
    Dark({ SolidColor(MoriColorPrimitives.darkGlass.copy(alpha = 0.64f)) }, Color.White.copy(alpha = 0.18f), 0.16f, 3.dp, 12.dp),

    /** Mori Camera / Warm Cream Glass: #FFF8F2 @ 87 %. */
    Cream({ SolidColor(MoriColorPrimitives.cream.copy(alpha = 0.87f)) }, Color.White.copy(alpha = 0.65f), 0.10f, 5.dp, 18.dp,
        { SolidColor(MoriColorPrimitives.cream.copy(alpha = 0.87f)) }),

    /** Mori Camera / Premium Warm Gradient: gold → orange → pink. */
    Warm({ Brush.horizontalGradient(listOf(MoriColorPrimitives.gold, MoriColorPrimitives.orange, MoriColorPrimitives.pink)) },
        Color.White.copy(alpha = 0.75f), 0.14f, 5.dp, 16.dp),

    /** Preview / Secondary Action: #FFF8F2 @ 64 % (B.4 retake, privacy badge). */
    PreviewAction({ SolidColor(MoriColorPrimitives.cream.copy(alpha = 0.64f)) }, Color.White.copy(alpha = 0.65f), 0.10f, 5.dp, 18.dp,
        { SolidColor(MoriColorPrimitives.cream.copy(alpha = 0.64f)) }),

    /** Photo metadata and actions 366:2824 (Mori Camera / Photo Preview Surface): #FFF8F2 @ 96 %, shadow upward. */
    Sheet({ SolidColor(MoriColorPrimitives.cream.copy(alpha = 0.96f)) }, Color.White.copy(alpha = 0.65f), 0.10f, (-3).dp, 24.dp,
        { SolidColor(MoriColorPrimitives.cream.copy(alpha = 0.96f)) }),

    /** Preview / Secondary Action Intent=Add: #FFD6C6 @ 42 %. */
    PreviewPeach({ SolidColor(MoriColorPrimitives.softPeach.copy(alpha = 0.42f)) }, Color.White.copy(alpha = 0.65f), 0.10f, 5.dp, 18.dp,
        { SolidColor(MoriColorPrimitives.softPeach.copy(alpha = 0.42f)) }),
    ;

    val fill: Brush get() = darkFillOf?.takeIf { MoriPalette.dark }?.invoke() ?: lightFillOf()

    /** The drop shadow, tinted by the palette. */
    val drop: Color get() = MoriColorPrimitives.shadow.copy(alpha = dropAlpha)

    /** The white inner light; on a dark fill a strong white line would glare, so it is capped there. */
    val inner: Color
        get() = if (darkFillOf != null && MoriPalette.dark) lightInner.copy(alpha = DARK_INNER_ALPHA) else lightInner
}

private const val DARK_INNER_ALPHA = 0.16f

/** Light edge `--mori-camera-border-camera-light` rgba(255, 255, 255, 0.44). */
internal val CameraLightEdge = Color.White.copy(alpha = 0.44f)

/** The accent edge (Figma's coral border, now the palette's: sapphire, or Mori+ gold) at 40 %. */
internal val CameraWarmEdge: Color get() = MoriColorPrimitives.coral.copy(alpha = 0.40f)

/** Shared top highlight of every camera surface: white 22 % → 2.5 % at 40 % → 0. */
private val CameraHighlight = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.22f),
    0.4f to Color.White.copy(alpha = 0.025f), 1f to Color.Transparent)

/** One camera surface: drop shadow, fill, highlight, edge and inner light, then [content] centred. */
@Composable
internal fun CameraSurfaceBox(
    surface: CameraSurface,
    shape: Shape,
    modifier: Modifier = Modifier,
    edge: Color = CameraLightEdge,
    edgeWidth: Dp = 1.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier
        .dropShadow(shape, Shadow(surface.dropRadius, surface.drop, offset = DpOffset(0.dp, surface.dropY)))
        .background(surface.fill, shape)
        .background(CameraHighlight, shape)
        .innerShadow(shape, Shadow(1.dp, surface.inner, offset = DpOffset(0.dp, 1.dp)))
        .border(edgeWidth, edge, shape), contentAlignment = Alignment.Center, content = content)
}
