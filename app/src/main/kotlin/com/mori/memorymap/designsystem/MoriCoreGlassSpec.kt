package com.mori.memorymap.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import java.util.Collections

// Shared app-module foundation; validation limits are recorded in docs/MORI_REPORT.md.

/**
 * Core-scoped source colors; global and Camera tokens stay untouched. [glow] scales the white highlight and white inner
 * light of every glass paint: 1 in light (Figma), lower in dark so the glass stays clear instead of milky.
 */
@Immutable
internal data class CoreColorSet(
    // Disabled button master 10:7 / 10:16, VariableID:7:35.
    val disabledSurface: Color,
    // Soft/Interactive surface variables 246:39/41.
    val softSurface: Color,
    val interactiveSurface: Color,
    val surfaceHighlightEnd: Color,
    val warmInnerShadow: Color,
    val dropShadow: Color,
    // Support 7b Success 42:1306 solid fill rgba(255, 224, 209, 0.24).
    val successSurface: Color,
    // Map header 32:359 / Nav/Bottom/Map 32:385 solid fill rgba(255, 249, 242, 0.78).
    val floatingSurface: Color,
    // B.5 rows 32:556 / 32:562 (fill style S:a360…, VariableID:246:40) rgba(255, 250, 246, 0.84).
    val elevatedSurface: Color,
    val glow: Float,
    // Core gradient variables 263:39/40/41 and the CTA highlight ends: the brand gradient (sapphire; Mori+ gold).
    val gradientStart: Color = Color(0xFF5C7BFF),
    val gradientMiddle: Color = Color(0xFF3B5BEA),
    val gradientEnd: Color = Color(0xFF1F38B8),
    val ctaHighlightEnd: Color = Color(0xFFE9EEFF),
    val ctaPressedHighlightEnd: Color = Color(0xFF1B2A6E),
)

/** Sapphire glass (owner 2026-11-13: one colour in place of the warm Figma glass): cool white with a blue breath. */
internal val CoreLightColors = CoreColorSet(
    disabledSurface = Color(0xFFF1F3F8), softSurface = Color(0xFFF7F9FF), interactiveSurface = Color(0xFFD7E0FF),
    surfaceHighlightEnd = Color(0xFFC9D6FF), warmInnerShadow = Color(0xFFCBD6FF), dropShadow = Color(0xFF24356E),
    successSurface = Color(0xFFDCE5FF), floatingSurface = Color(0xFFF6F8FF), elevatedSurface = Color(0xFFF9FAFF),
    glow = 1f,
)

/** UI20 4a, inferred (Figma has no dark glass): warm dark-grey glass, the same opacities, a black drop shadow. */
internal val CoreDarkColors = CoreColorSet(
    disabledSurface = Color(0xFF262A33), softSurface = Color(0xFF1A2030), interactiveSurface = Color(0xFF26345E),
    surfaceHighlightEnd = Color(0xFF2C3D70), warmInnerShadow = Color(0xFF2A3866), dropShadow = Color(0xFF000000),
    successSurface = Color(0xFF26345E), floatingSurface = Color(0xFF151B2A), elevatedSurface = Color(0xFF1A2030),
    glow = 0.4f,
)

/** Mori+ glass: warm ivory with a breath of gold, and the gold brand gradient. */
internal val CorePlusLightColors = CoreColorSet(
    disabledSurface = Color(0xFFF4F1EA), softSurface = Color(0xFFFFFAF0), interactiveSurface = Color(0xFFF6E2B5),
    surfaceHighlightEnd = Color(0xFFF0D49A), warmInnerShadow = Color(0xFFEED7A6), dropShadow = Color(0xFF6B4A12),
    successSurface = Color(0xFFF6E6C2), floatingSurface = Color(0xFFFFFAF0), elevatedSurface = Color(0xFFFFFCF5),
    glow = 1f, gradientStart = Color(0xFFFFE29A), gradientMiddle = Color(0xFFE8B04A), gradientEnd = Color(0xFFB9802A),
    ctaHighlightEnd = Color(0xFFFFF4D6), ctaPressedHighlightEnd = Color(0xFF6B4A12),
)

internal val CorePlusDarkColors = CoreColorSet(
    disabledSurface = Color(0xFF2C2820), softSurface = Color(0xFF221B10), interactiveSurface = Color(0xFF4A3816),
    surfaceHighlightEnd = Color(0xFF5A4418), warmInnerShadow = Color(0xFF4E3B17), dropShadow = Color(0xFF000000),
    successSurface = Color(0xFF4A3816), floatingSurface = Color(0xFF1C160D), elevatedSurface = Color(0xFF221B10),
    glow = 0.4f, gradientStart = Color(0xFFFFE29A), gradientMiddle = Color(0xFFE8B04A), gradientEnd = Color(0xFFB9802A),
    ctaHighlightEnd = Color(0xFFFFF4D6), ctaPressedHighlightEnd = Color(0xFF6B4A12),
)

internal val CoreColors: CoreColorSet get() = when {
    MoriPalette.plus -> if (MoriPalette.dark) CorePlusDarkColors else CorePlusLightColors
    else -> if (MoriPalette.dark) CoreDarkColors else CoreLightColors
}

/** Variable-length linear paint; paint opacity and stop alpha remain independent. */
@Immutable
internal class CoreGradientPaint(
    stops: List<MoriGradientStop>,
    val transform: MoriGradientTransform,
    val opacity: Float = 1f,
) {
    val stops: List<MoriGradientStop> = Collections.unmodifiableList(stops.toList())

    init {
        require(this.stops.size >= 2)
        require(this.stops.all { it.position in 0f..1f && it.opacity in 0f..1f })
        require(this.stops.zipWithNext().all { (a, b) -> a.position <= b.position })
        require(opacity in 0f..1f)
    }
}

@Immutable
internal sealed interface CoreBaseFill {
    /** Opacity is the resolved native solid-paint opacity; never multiply it into color. */
    @Immutable
    data class Solid(val color: Color, val opacity: Float) : CoreBaseFill

    @Immutable
    data class Gradient(val paint: CoreGradientPaint) : CoreBaseFill
}

/** Fill stack: base first, highlight above it. */
@Immutable
internal class CorePaint(val styleId: String, val base: CoreBaseFill, val highlight: CoreGradientPaint)

/** Native GLASS values. Raw source floats; no Android sigma/displacement is implied. */
@Immutable
internal data class CoreGlassOptics(
    val effectStyleId: String,
    val frostRadius: Dp,
    val refraction: Float,
    val depth: Dp,
    val lightAngleDegrees: Float,
    val lightIntensity: Float,
    val dispersion: Float,
)

/** Source array is GLASS, white inner, warm inner, drop; this is not a draw-command list. */
@Immutable
internal class CoreGlassMaterial(
    val optics: CoreGlassOptics,
    val whiteInner: MoriMaterialEffect.Shadow,
    val warmInner: MoriMaterialEffect.Shadow,
    val drop: MoriMaterialEffect.Shadow,
) {
    val shadows: List<MoriMaterialEffect.Shadow> =
        Collections.unmodifiableList(listOf(whiteInner, warmInner, drop))

    init {
        require(whiteInner.kind == MoriMaterialEffect.Shadow.Kind.Inner)
        require(warmInner.kind == MoriMaterialEffect.Shadow.Kind.Inner)
        require(drop.kind == MoriMaterialEffect.Shadow.Kind.Drop)
    }
}

/** One palette's paints, built once so each stays the same object (it keys remembered shaders and brushes). */
internal class CorePaintSet(colors: CoreColorSet) {
    // Equal by value to the two transforms verified in MoriBrushes.coordinates.
    val horizontal = MoriGradientTransform(1f, 0f, 0f, 0f, 1f, 0f)
    val vertical = MoriGradientTransform(0f, 1f, 0f, -1f, 0f, 1f)

    private val white = MoriColorPrimitives.white
    private val glow = colors.glow
    private val coreGradient = CoreGradientPaint(
        listOf(
            MoriGradientStop(0f, colors.gradientStart),
            MoriGradientStop(0.5f, colors.gradientMiddle),
            MoriGradientStop(1f, colors.gradientEnd),
        ),
        horizontal,
    )
    private val surfaceHighlight = CoreGradientPaint(
        listOf(
            MoriGradientStop(0f, white, opacity = 0.37f * glow),
            MoriGradientStop(0.43f, white, opacity = 0f),
            MoriGradientStop(1f, colors.surfaceHighlightEnd, opacity = 0.07f),
        ),
        vertical,
    )

    val soft = CorePaint(
        "S:037bfa5c1ca91a41a6891d7995e69898009860a0,",
        CoreBaseFill.Solid(colors.softSurface, 0.83f),
        surfaceHighlight,
    )
    val interactive = CorePaint(
        "S:d7eda40987557797bc36a51dce67a467fa4d1829,",
        CoreBaseFill.Solid(colors.interactiveSurface, 0.86f),
        surfaceHighlight,
    )
    val cta = CorePaint(
        "S:b014c71b0d8afca8d6a320824446e0745b3f7702,",
        CoreBaseFill.Gradient(coreGradient),
        CoreGradientPaint(
            listOf(
                MoriGradientStop(0f, white, opacity = 0.80f),
                MoriGradientStop(0.035f, white, opacity = 0.30f),
                MoriGradientStop(0.33f, white, opacity = 0.06f),
                MoriGradientStop(0.65f, white, opacity = 0f),
                MoriGradientStop(0.965f, white, opacity = 0f),
                MoriGradientStop(1f, colors.ctaHighlightEnd, opacity = 0.25f),
            ),
            vertical,
        ),
    )
    /**
     * Success 42:1306 (no paint style; node fills): the 24 % solid. Its second fill, a radial rim, cannot be expressed
     * by the linear highlight slot; [MoriCoreInteractiveBadge] draws it with the content. No linear highlight.
     */
    val successBadge = CorePaint(
        "node:42:1306",
        CoreBaseFill.Solid(colors.successSurface, 0.24f),
        CoreGradientPaint(listOf(MoriGradientStop(0f, white, opacity = 0f), MoriGradientStop(1f, white, opacity = 0f)),
            vertical),
    )
    /** Map header 32:359 and Nav/Bottom/Map 32:385 (node fills, no paint style): 78 % solid + the surface highlight. */
    val floating = CorePaint(
        "node:32:359",
        CoreBaseFill.Solid(colors.floatingSurface, 0.78f),
        surfaceHighlight,
    )
    /** B.5 Create Memory rows 32:556 / 32:562 (style S:a360…): 84 % solid + the surface highlight. */
    val elevated = CorePaint(
        "S:a360b3c3b4e6bea25239268cf7e479daf2cb7d17,",
        CoreBaseFill.Solid(colors.elevatedSurface, 0.84f),
        surfaceHighlight,
    )
    val ctaPressed = CorePaint(
        "S:3e2ee966b6833a175c76c162c16f195263a018cf,",
        CoreBaseFill.Gradient(coreGradient),
        CoreGradientPaint(
            listOf(
                MoriGradientStop(0f, white, opacity = 0.12f),
                MoriGradientStop(1f, colors.ctaPressedHighlightEnd, opacity = 0.13f),
            ),
            vertical,
        ),
    )
}

private val CoreLightPaints = CorePaintSet(CoreLightColors)
private val CoreDarkPaints = CorePaintSet(CoreDarkColors)
private val CorePlusLightPaints = CorePaintSet(CorePlusLightColors)
private val CorePlusDarkPaints = CorePaintSet(CorePlusDarkColors)
internal val CorePaints: CorePaintSet get() = MoriLookState.look.palette?.let { lookPaints(it, MoriPalette.dark) } ?: when {
    MoriPalette.plus -> if (MoriPalette.dark) CorePlusDarkPaints else CorePlusLightPaints
    else -> if (MoriPalette.dark) CoreDarkPaints else CoreLightPaints
}

/** The glass paints of a chosen palette (Mori+, owner 2026-11-16), built once per palette and light/dark. */
private val lookPaintCache = HashMap<Pair<String, Boolean>, CorePaintSet>()
private fun lookPaints(p: MoriAccentPalette, dark: Boolean): CorePaintSet = lookPaintCache.getOrPut(p.id to dark) {
    val t = accentTones(p, dark)
    val base = if (dark) CoreDarkColors else CoreLightColors
    CorePaintSet(base.copy(interactiveSurface = t.soft, surfaceHighlightEnd = t.softPeach, warmInnerShadow = t.lightPeach,
        successSurface = t.soft, gradientStart = p.ramp[0], gradientMiddle = p.ramp[2], gradientEnd = p.ramp[3]))
}

/** One palette's glass materials, built once (same reason as [CorePaintSet]). */
internal class CoreMaterialSet(private val colors: CoreColorSet) {
    val soft = CoreGlassMaterial(
        CoreGlassOptics("S:12ca71a4adf3703f1b0003a008c8fd36a1368412,",
            frostRadius = 4.dp, refraction = 0.08f, depth = 14.dp,
            lightAngleDegrees = 135f, lightIntensity = 0.55f, dispersion = 0f),
        whiteInner = whiteInner(0.63f),
        warmInner = warmInner(0.14f),
        drop = drop(0.065f, 3.dp, 14.dp),
    )
    val interactive = CoreGlassMaterial(
        CoreGlassOptics("S:caa0428198cb4b6f9fbb67cb1bef3eb8e78687a7,",
            frostRadius = 3.dp, refraction = 0.16f, depth = 24.dp,
            lightAngleDegrees = 135f, lightIntensity = 0.85f, dispersion = 0f),
        whiteInner = whiteInner(0.85f),
        warmInner = warmInner(0.23f),
        drop = drop(0.10f, 5.dp, 18.dp),
    )

    /** Mori Glass / Floating (effect style S:048bbf…): map header and bottom navigation over the map. */
    val floating = CoreGlassMaterial(
        CoreGlassOptics("S:048bbf4715aed9468a511c9dc61b761ceafb6e58,",
            frostRadius = 6.dp, refraction = 0.14f, depth = 24.dp,
            lightAngleDegrees = 135f, lightIntensity = 0.82f, dispersion = 0f),
        whiteInner = whiteInner(0.85f),
        warmInner = warmInner(0.23f),
        drop = drop(0.10f, 6.dp, 24.dp),
    )

    /** Mori Glass / Elevated (effect style S:341acf…): B.5 rows. */
    val elevated = CoreGlassMaterial(
        CoreGlassOptics("S:341acf1425aa0ec064cf4ca55e311aaace097543,",
            frostRadius = 7.dp, refraction = 0.12f, depth = 22.dp,
            lightAngleDegrees = 135f, lightIntensity = 0.72f, dispersion = 0f),
        whiteInner = whiteInner(0.85f),
        warmInner = warmInner(0.23f),
        drop = drop(0.10f, 7.dp, 26.dp),
    )

    private fun whiteInner(opacity: Float) = MoriMaterialEffect.Shadow(
        kind = MoriMaterialEffect.Shadow.Kind.Inner,
        radius = 1.1.dp,
        color = MoriColorPrimitives.white,
        opacity = opacity * colors.glow,
        offset = DpOffset(0.dp, 1.15.dp),
        spread = 0.dp,
        showShadowBehindNode = null,
    )

    private fun warmInner(opacity: Float) = MoriMaterialEffect.Shadow(
        kind = MoriMaterialEffect.Shadow.Kind.Inner,
        radius = 2.5.dp,
        color = colors.warmInnerShadow,
        opacity = opacity,
        offset = DpOffset(0.dp, (-1.1).dp),
        spread = 0.dp,
        showShadowBehindNode = null,
    )

    private fun drop(opacity: Float, y: Dp, radius: Dp) = MoriMaterialEffect.Shadow(
        kind = MoriMaterialEffect.Shadow.Kind.Drop,
        radius = radius,
        color = colors.dropShadow,
        opacity = opacity,
        offset = DpOffset(0.dp, y),
        spread = 0.dp,
        showShadowBehindNode = false,
    )
}

private val CoreLightMaterials = CoreMaterialSet(CoreLightColors)
private val CoreDarkMaterials = CoreMaterialSet(CoreDarkColors)
private val CorePlusLightMaterials = CoreMaterialSet(CorePlusLightColors)
private val CorePlusDarkMaterials = CoreMaterialSet(CorePlusDarkColors)
internal val CoreMaterials: CoreMaterialSet get() = when {
    MoriPalette.plus -> if (MoriPalette.dark) CorePlusDarkMaterials else CorePlusLightMaterials
    else -> if (MoriPalette.dark) CoreDarkMaterials else CoreLightMaterials
}
