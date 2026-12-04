package com.mori.memorymap.feature.friends.tap

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform

/** One original silhouette, mirrored to show the complementary grips. Units are relative to the handset center. */
internal class TapHandIllustration {
    private val palm = Path().apply {
        moveTo(-93f, 85f)
        cubicTo(-81f, 62f, -75f, 39f, -65f, 20f)
        cubicTo(-54f, 0f, -42f, -11f, -29f, -10f)
        quadraticTo(-18f, -8f, -23f, 10f)
        lineTo(-19f, 39f)
        cubicTo(-22f, 52f, -49f, 54f, -54f, 85f)
        close()
    }
    private val palmShade = Path().apply {
        moveTo(-54f, 22f)
        cubicTo(-50f, 14f, -39f, 7f, -29f, 7f)
        lineTo(-23f, 40f)
        quadraticTo(-42f, 51f, -51f, 68f)
        cubicTo(-47f, 52f, -61f, 44f, -54f, 22f)
        close()
    }
    private val thumb = Path().apply {
        moveTo(-62f, 43f)
        cubicTo(-60f, 30f, -51f, 25f, -41f, 27f)
        lineTo(-15f, 23f)
        cubicTo(-4f, 21f, 1f, 29f, -4f, 35f)
        cubicTo(-7f, 40f, -18f, 39f, -26f, 42f)
        cubicTo(-36f, 46f, -45f, 58f, -54f, 64f)
        close()
    }

    fun draw(
        scope: DrawScope,
        pivot: Offset,
        unit: Float,
        right: Boolean,
        approach: Float,
        signal: Float,
        palette: TapHandPalette,
    ) = with(scope) {
        withTransform({
            translate(pivot.x, pivot.y)
            scale(if (right) -unit else unit, unit, Offset.Zero)
            rotate(-5f * (1f - approach), Offset.Zero)
        }) {
            drawPath(palm, palette.skin)
            drawPath(palmShade, palette.shade)
            drawRoundRect(palette.frame, Offset(-32f, -57f), Size(64f, 114f), CornerRadius(9f))
            drawRoundRect(palette.phone, Offset(-29f, -55f), Size(57f, 109f), CornerRadius(7f))
            drawRoundRect(palette.frame, Offset(-23f, -48f), Size(18f, 14f), CornerRadius(4f))
            drawCircle(palette.lens, 3.2f, Offset(-18f, -41f))
            drawCircle(palette.lens, 2.4f, Offset(-10f, -41f))
            drawCircle(palette.accent.copy(alpha = .16f + signal * .10f), 13f, Offset(2f, -12f))
            drawCircle(palette.accent.copy(alpha = .48f + signal * .28f), 8f, Offset(2f, -12f), style = Stroke(1.4f))
            drawCircle(palette.accent, 2.4f, Offset(2f, -12f))
            drawPath(thumb, palette.skin)
        }
    }
}

internal data class TapHandPalette(
    val skin: Color,
    val shade: Color,
    val frame: Color,
    val phone: Color,
    val lens: Color,
    val accent: Color,
)
