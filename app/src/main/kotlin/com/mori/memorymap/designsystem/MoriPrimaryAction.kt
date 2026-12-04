package com.mori.memorymap.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.feature.onboarding.guideAnchor

/** The shared face for primary actions, including actions placed on top of a camera preview. */
@Composable
internal fun MoriPrimaryAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
    premium: Boolean = false,
    interaction: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val radius = 21.dp
    val outline = remember { RoundedCornerShape(radius) }
    val pressed by interaction.collectIsPressedAsState()
    val response = animateFloatAsState(if (pressed && enabled) 1f else 0f, MoriMotion.stiff(), label = "primaryPress")
    val haptic = rememberPressHaptic()
    val colors = MoriLookState.ramp.takeUnless { premium } ?: if (premium || MoriPalette.plus) {
        listOf(Color(0xFFF8DF9E), Color(0xFFEEC46C), Color(0xFFD9A65B))
    } else {
        listOf(Color(0xFF36377D), Color(0xFF263568), Color(0xFF144D55))
    }
    val ink = when {
        !enabled -> MoriColorPrimitives.globalSecondaryText
        premium -> Color(0xFF3A2400)
        else -> MoriColorPrimitives.onBrandGradient
    }
    val disabled = CoreColors.disabledSurface
    val shadow = colors.last()
    val face = Modifier.drawWithCache {
        val fill = Brush.linearGradient(colors, end = Offset(size.width * .93f, size.height * 1.7f))
        val edge = Brush.linearGradient(listOf(ink.copy(alpha = .40f), ink.copy(alpha = .08f)),
            end = Offset(size.width, size.height))
        val stroke = 1.dp.toPx()
        val corners = CornerRadius(radius.toPx() - stroke / 2f)
        val rim = Size((size.width - stroke).coerceAtLeast(0f), (size.height - stroke).coerceAtLeast(0f))
        onDrawBehind {
            if (enabled) {
                val progress = response.value
                drawRect(fill)
                val at = Offset(size.width - (32.dp.toPx() + size.width * .05f * progress), size.height * .11f)
                drawCircle(ink.copy(alpha = .07f + .05f * progress), size.height * .68f, at)
                drawCircle(ink.copy(alpha = .13f + .04f * progress), size.height * .83f, at, style = Stroke(stroke))
                drawRoundRect(edge, Offset(stroke / 2f, stroke / 2f), rim, corners, style = Stroke(stroke))
            } else drawRect(disabled)
        }
    }
    Box(modifier.width(353.dp).heightIn(min = 52.dp).guideAnchor(label)
        .graphicsLayer {
            val travel = response.value.coerceIn(0f, 1f)
            scaleX = 1f - travel * .023f
            scaleY = scaleX
            translationY = 2.dp.toPx() * travel
            shape = outline
            shadowElevation = if (enabled) (8.dp.toPx() - 5.dp.toPx() * travel) else 0f
            spotShadowColor = shadow
            ambientShadowColor = shadow
        }
        .coreFocusRing(interaction, radius).clip(outline).then(face)
        .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = {
            haptic()
            onClick()
        }), contentAlignment = Alignment.Center) {
        if (icon == null) {
            CoreLabel(label, ink, MoriTypography.button.copy(letterSpacing = 0.sp), 52.dp, 14.dp, radius)
        } else {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), color = ink, style = MoriTypography.button)
                Box(Modifier.size(36.dp).background(ink.copy(alpha = .13f), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center) {
                    Image(painterResource(icon), null, Modifier.size(19.dp).moriIconPress(interaction, tilt = true),
                        colorFilter = ColorFilter.tint(ink))
                }
            }
        }
    }
}
