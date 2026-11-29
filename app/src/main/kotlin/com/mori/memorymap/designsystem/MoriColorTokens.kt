package com.mori.memorymap.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Approved primitives from docs/design-implementation-contract.md and the read-only
 * mori-audit/DESIGN.md snapshot. Legacy Violet aliases resolve to warm colors.
 * These values do not define a new palette or a Material color scheme.
 *
 * Each token has a light value (Figma) and a dark value (UI20 4a, inferred: warm near-black surfaces, light text,
 * lighter accents so text keeps ≥ 4.5:1; owner to review). The brand gradient colours (gold, orange, coral, pink) and
 * [white] (highlights and text on the gradient or on photos) are the same in both.
 */
@Immutable
object MoriColorPrimitives {
    // palette/Violet 7:16, DeepViolet 7:18, SoftViolet 7:20.
    // Owner 2026-11-13: one colour, sapphire, in place of the orange-pink (the names stay for the many call sites);
    // Mori+ has deep gold instead, like its gold icon. Every pair ≥ 4.5:1 on its base in both palettes (tested).
    val warm get() = MoriLookState.tones?.warm ?: themed(Color(0xFF2546D6), Color(0xFF8FA8FF), Color(0xFF8A5A0E), Color(0xFFF2C46A))
    val deepWarm get() = MoriLookState.tones?.deep ?: themed(Color(0xFF1A35A8), Color(0xFFB4C5FF), Color(0xFF6E4708), Color(0xFFFFD98A))
    val softWarm get() = MoriLookState.tones?.soft ?: themed(Color(0xFFE3E9FF), Color(0xFF1C2547), Color(0xFFFBEBC8), Color(0xFF3D2E14))
    val globalText get() = themed(Color(0xFF1B1821), Color(0xFFF4EFF2))
    val globalSecondaryText get() = themed(Color(0xFF716B78), Color(0xFFB8AFBB))
    val error get() = themed(Color(0xFFE85D65), Color(0xFFFF7A82)) // color/Error VariableID:7:49 (Button/Destructive 10:30)

    /** [warm] / [error] as a fill under white text: the light values; in dark a deeper tone so white keeps ≥ 4.5:1. */
    val warmFill get() = MoriLookState.tones?.fill ?: themed(Color(0xFF2546D6), Color(0xFF2E4BD0), Color(0xFF946010), Color(0xFF8A5A0E))
    val errorFill get() = themed(Color(0xFFE85D65), Color(0xFFC9434C))

    /** The light hairline that outlines a glass capsule: bright on light glass, quiet on dark glass. */
    val hairline get() = themed(Color(0xD9FFFFFF), Color(0x2EFFFFFF))

    /** Behind a full-screen photo (Viewer): the same near-black in both palettes, so photos are judged alike. */
    val viewerBackground = Color(0xFF1B1821)

    /** A plain opaque surface: white in light (cards, input fields, bubbles), a raised warm grey in dark. */
    val surface get() = themed(Color(0xFFFFFFFF), Color(0xFF2B2422))

    /** The frame base behind every screen (A.1 #FFF9F4 in light). */
    val background get() = MoriLookState.tones?.background ?: themed(Color(0xFFF7F9FF), Color(0xFF0D111E), Color(0xFFFFFBF2), Color(0xFF14100A))

    // Camera collection; preserve this scope separately from the global tokens.
    val cream get() = MoriLookState.tones?.cream ?: themed(Color(0xFFF7F9FF), Color(0xFF111727), Color(0xFFFFFAEE), Color(0xFF1C160D))
    val lightPeach get() = MoriLookState.tones?.lightPeach ?: themed(Color(0xFFE6ECFF), Color(0xFF1A2342), Color(0xFFFFF0D2), Color(0xFF2E2412))
    val softPeach get() = MoriLookState.tones?.softPeach ?: themed(Color(0xFFD3DDFF), Color(0xFF233061), Color(0xFFF8E2B4), Color(0xFF3D3016))
    // The brand gradient's stops (Figma gold → orange → pink, VariableID:321:56/57/58) are now a sapphire ramp, light to
    // deep (white keeps ≥ 4.5:1 on every stop); Mori+ has a gold ramp with dark ink. The names stay for the call sites.
    val gold get() = MoriLookState.ramp?.get(0) ?: themed(Color(0xFF4A68EE), Color(0xFF4A68EE), Color(0xFFF2C463), Color(0xFFF2C463))
    val orange get() = MoriLookState.ramp?.get(1) ?: themed(Color(0xFF3354E0), Color(0xFF3354E0), Color(0xFFE8B04A), Color(0xFFE8B04A))
    val coral get() = MoriLookState.ramp?.get(2) ?: themed(Color(0xFF3B5BEA), Color(0xFF3B5BEA), Color(0xFFD99B3A), Color(0xFFD99B3A))
    val pink get() = MoriLookState.ramp?.get(3) ?: themed(Color(0xFF1F38B8), Color(0xFF1F38B8), Color(0xFFC98B2A), Color(0xFFC98B2A))
    val cameraText get() = themed(Color(0xFF2B2023), Color(0xFFF6ECE8)) // VariableID:321:60
    val cameraSecondaryText get() = themed(Color(0xFF817775), Color(0xFFBFB3AF))
    val cameraAction get() = MoriLookState.tones?.warm ?: themed(Color(0xFF2546D6), Color(0xFF8FA8FF), Color(0xFF8A5A0E), Color(0xFFF2C46A))
    val white = Color(0xFFFFFFFF)
    /** Ink on the brand gradient: white on sapphire, dark brown on Mori+'s gold (both ≥ 4.5:1 on every stop). */
    val onBrandGradient get() = MoriLookState.tones?.onRamp ?: if (MoriPalette.plus) Color(0xFF3A2400) else Color(0xFFFFFFFF)
    val darkGlass = Color(0xFF433731)
    val shadow get() = themed(Color(0xFF26356E), Color(0xFF020308), Color(0xFF6B4A12), Color(0xFF050302))
}

@Immutable
object MoriGlobalColors {
    val primary get() = MoriColorPrimitives.warm // color/Violet 7:17 → palette 7:16
    val primaryStrong get() = MoriColorPrimitives.deepWarm // color/DeepViolet 7:19 → 7:18
    val primarySoft get() = MoriColorPrimitives.softWarm // color/SoftViolet 7:21 → 7:20
    val textPrimary get() = MoriColorPrimitives.globalText
    val textSecondary get() = MoriColorPrimitives.globalSecondaryText
}

@Immutable
object MoriCameraColors {
    val background get() = MoriColorPrimitives.cream
    val textPrimary get() = MoriColorPrimitives.cameraText
    val textSecondary get() = MoriColorPrimitives.cameraSecondaryText
    val action get() = MoriColorPrimitives.cameraAction
    val darkGlass get() = MoriColorPrimitives.darkGlass
    val shadow get() = MoriColorPrimitives.shadow
    val primaryGradient get() = MoriGradientTokens.primary
    val highlightGradient get() = MoriGradientTokens.highlight
}

@Immutable
object MoriPreviewColors {
    // C01-A: Save 323:90 label AND icon bind VariableID:321:60.
    // This later correction supersedes the snapshot's earlier white-Save concern.
    val saveContent get() = MoriColorPrimitives.onBrandGradient
    val saveGradient get() = MoriGradientTokens.primary
}

@Immutable
data class MoriGradientStop(
    val position: Float,
    val color: Color,
    // Keep source alpha independent of Color's packed sRGB precision.
    val opacity: Float = 1f,
)

/** Figma's exact 2×3 transform, stored as values rather than mutable arrays. */
@Immutable
data class MoriGradientTransform(
    val m00: Float,
    val m01: Float,
    val m02: Float,
    val m10: Float,
    val m11: Float,
    val m12: Float,
)

/** Both approved source paints have three stops; brush rendering belongs to M04-04. */
@Immutable
data class MoriGradientSpec(
    val first: MoriGradientStop,
    val middle: MoriGradientStop,
    val last: MoriGradientStop,
    val transform: MoriGradientTransform,
)

@Immutable
object MoriGradientTokens {
    // Source paint style S:145cbef8ecaeed2a969229b982384c45d3ed8be8,
    // full extraction lines 9694–9813: independent base and highlight paints.
    // One spec per palette, built once: the same object each read, so remembered brushes keyed on it are not rebuilt.
    private val primarySapphire = MoriGradientSpec(
        first = MoriGradientStop(0f, Color(0xFF4A68EE)),
        middle = MoriGradientStop(0.5f, Color(0xFF3354E0)),
        last = MoriGradientStop(1f, Color(0xFF1F38B8)),
        transform = MoriGradientTransform(1f, 0f, 0f, 0f, 1f, 0f),
    )
    private val primaryGold = MoriGradientSpec(
        first = MoriGradientStop(0f, Color(0xFFF2C463)),
        middle = MoriGradientStop(0.5f, Color(0xFFE8B04A)),
        last = MoriGradientStop(1f, Color(0xFFC98B2A)),
        transform = MoriGradientTransform(1f, 0f, 0f, 0f, 1f, 0f),
    )
    /** The brand gradient: sapphire (owner 2026-11-13, was gold → orange → pink); Mori+ gold. */
    val primary: MoriGradientSpec get() = if (MoriPalette.plus) primaryGold else primarySapphire
    val highlight = MoriGradientSpec(
        first = MoriGradientStop(0f, MoriColorPrimitives.white, opacity = 0.22f),
        middle = MoriGradientStop(0.4f, MoriColorPrimitives.white, opacity = 0.025f),
        last = MoriGradientStop(1f, MoriColorPrimitives.white, opacity = 0f),
        transform = MoriGradientTransform(0f, 1f, 0f, -1f, 0f, 1f),
    )
}

/** Typed semantic scopes for opt-in stateless consumers. */
@Immutable
object MoriColors {
    val global = MoriGlobalColors
    val camera = MoriCameraColors
    val preview = MoriPreviewColors
}
