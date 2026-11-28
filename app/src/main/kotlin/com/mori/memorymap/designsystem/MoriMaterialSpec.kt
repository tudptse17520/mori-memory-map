package com.mori.memorymap.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import java.util.Collections

@Immutable
sealed interface MoriMaterialFill {
    @Immutable
    data class Solid(val color: Color, val opacity: Float) : MoriMaterialFill

    @Immutable
    data class Gradient(val spec: MoriGradientSpec) : MoriMaterialFill
}

@Immutable
sealed interface MoriMaterialEffect {
    val radius: Dp
    val visible: Boolean get() = true

    @Immutable
    data class BackgroundBlur(override val radius: Dp) : MoriMaterialEffect {
        val blurType: String get() = "NORMAL"
    }

    @Immutable
    data class Shadow(
        val kind: Kind,
        override val radius: Dp,
        val color: Color,
        val opacity: Float,
        val offset: DpOffset,
        val spread: Dp,
        // Null means the property is absent in the source INNER_SHADOW.
        val showShadowBehindNode: Boolean?,
    ) : MoriMaterialEffect {
        val blendMode: String get() = "NORMAL"

        enum class Kind { Inner, Drop }
    }
}

/**
 * Source specification, not an Android renderer or an approved fallback.
 * Paint and effect arrays retain source order; this is not a draw-command list.
 * NORMAL blending, visible=true and paint opacity=1 apply to both gradients.
 */
@Immutable
class MoriMaterialSpec internal constructor(
    val paintStyleId: String,
    val effectStyleId: String,
    val baseFill: MoriMaterialFill,
    val highlight: MoriGradientSpec,
    effects: List<MoriMaterialEffect>,
) {
    val effects: List<MoriMaterialEffect> = Collections.unmodifiableList(effects.toList())
}

/**
 * Recorded extraction, paint styles lines 9547-9971; effects 10787-10995.
 * These Camera BACKGROUND_BLUR styles are distinct from native Figma GLASS.
 * Source alpha floats remain separate from packed Color values.
 */
object MoriMaterialSpecs {
    val darkCamera = MoriMaterialSpec(
        paintStyleId = "S:6c99e88f549ccfd9de1400eb42bc1de107dc1deb,",
        effectStyleId = "S:bc4c31b917e561dcb1b76c31110fecef3c26e196,",
        baseFill = MoriMaterialFill.Solid(MoriColorPrimitives.darkGlass, 0.64f),
        highlight = MoriGradientTokens.highlight,
        effects = listOf(
            MoriMaterialEffect.BackgroundBlur(12.dp),
            inner(0.18f),
            drop(12.dp, 0.16f, 3.dp),
        ),
    )
    val warmCream = MoriMaterialSpec(
        paintStyleId = "S:cfc24f76dfe77bef85773059542d9afc59f2d117,",
        effectStyleId = "S:f027602de7f0f2984aedd8e672d4e4456e2a1d3a,",
        baseFill = MoriMaterialFill.Solid(MoriColorPrimitives.cream, 0.87f),
        highlight = MoriGradientTokens.highlight,
        effects = listOf(
            MoriMaterialEffect.BackgroundBlur(16.dp),
            inner(0.65f),
            drop(18.dp, 0.10f, 5.dp),
        ),
    )
    val preview = MoriMaterialSpec(
        paintStyleId = "S:2951f58aac22733955647abb925591b9c5823674,",
        effectStyleId = "S:8a3cb7cbfbd6bd16c2f05ab52484ca4246ada18d,",
        baseFill = MoriMaterialFill.Solid(MoriColorPrimitives.cream, 0.96f),
        highlight = MoriGradientTokens.highlight,
        effects = listOf(
            MoriMaterialEffect.BackgroundBlur(20.dp),
            inner(0.65f),
            drop(24.dp, 0.10f, (-3).dp),
        ),
    )
    val gradientElevation = MoriMaterialSpec(
        paintStyleId = "S:145cbef8ecaeed2a969229b982384c45d3ed8be8,",
        effectStyleId = "S:d6e9dd50bd5af0e5d1ba6a87a6b4ad381e685ca3,",
        baseFill = MoriMaterialFill.Gradient(MoriGradientTokens.primary),
        highlight = MoriGradientTokens.highlight,
        effects = listOf(
            inner(0.75f),
            drop(16.dp, 0.14f, 5.dp),
        ),
    )

    private fun inner(opacity: Float) = MoriMaterialEffect.Shadow(
        kind = MoriMaterialEffect.Shadow.Kind.Inner,
        radius = 1.dp,
        color = MoriColorPrimitives.white,
        opacity = opacity,
        offset = DpOffset(0.dp, 1.dp),
        spread = 0.dp,
        showShadowBehindNode = null,
    )

    private fun drop(radius: Dp, opacity: Float, y: Dp) = MoriMaterialEffect.Shadow(
        kind = MoriMaterialEffect.Shadow.Kind.Drop,
        radius = radius,
        color = MoriColorPrimitives.shadow,
        opacity = opacity,
        offset = DpOffset(0.dp, y),
        spread = 0.dp,
        showShadowBehindNode = false,
    )
}
