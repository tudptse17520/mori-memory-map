package com.mori.memorymap.feature.friends

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.moriPress
import com.mori.memorymap.feature.settings.SettingsRowFallback

/** How a [ChoiceRow] shows that it is picked: a check (several may be picked) or a radio dot (one of a group). */
internal enum class ChoiceMark { Check, Radio }

/**
 * One choice on the Friends safety screens (Bạn thân, Báo cáo): Mori Glass / Elevated row, 56 dp, the picked one with a
 * warm border and a filled mark. Border, fill and mark move with the stiff spring; animator scale 0 makes it instant.
 * The whole row is one accessible checkbox / radio button.
 */
@Composable
internal fun ChoiceRow(
    title: String,
    picked: Boolean,
    mark: ChoiceMark,
    backdrop: CoreBackdropHandle,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(MoriShapes.radius16)
    val interaction = remember { MutableInteractionSource() }
    val border by animateColorAsState(if (picked) MoriColorPrimitives.warm else MoriColorPrimitives.hairline,
        MoriMotion.stiff(), label = "choiceBorder")
    val borderWidth by animateDpAsState(if (picked) 2.dp else 1.dp, MoriMotion.stiff(), label = "choiceBorderWidth")
    val role = if (mark == ChoiceMark.Check) Role.Checkbox else Role.RadioButton
    val choose = if (mark == ChoiceMark.Check) Modifier.toggleable(picked, interaction, null, enabled, role) { onClick() }
        else Modifier.selectable(picked, interaction, null, enabled, role, onClick)
    val content: @Composable BoxScope.() -> Unit = {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            leading?.invoke()
            Text(title, Modifier.weight(1f), color = MoriColorPrimitives.globalText, style = MoriTypography.body,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            ChoiceIndicator(picked, mark)
        }
    }
    MoriCoreGlassPanel(CoreSurface.Elevated, backdrop, MoriShapes.radius16, unavailable = {
        Box(Modifier.matchParentSize().background(SettingsRowFallback, shape))
        content()
    }, Modifier.fillMaxWidth().moriPress(interaction, enabled).clip(shape).border(borderWidth, border, shape).then(choose),
        content = content)
}

/** The 24 dp mark of a [ChoiceRow]: outline when not picked; filled warm with a white check / dot when picked. */
@Composable
private fun ChoiceIndicator(picked: Boolean, mark: ChoiceMark) {
    val fill by animateFloatAsState(if (picked) 1f else 0f, MoriMotion.soft(), label = "choiceMark")
    val warm = MoriColorPrimitives.warmFill
    val outline = MoriColorPrimitives.globalSecondaryText
    val shape = if (mark == ChoiceMark.Check) RoundedCornerShape(7.dp) else CircleShape
    Box(Modifier.size(24.dp).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().border(1.5.dp, outline.copy(alpha = 0.6f * (1f - fill)), shape))
        Box(Modifier.matchParentSize().graphicsLayer { scaleX = 0.6f + 0.4f * fill; scaleY = 0.6f + 0.4f * fill; alpha = fill }
            .background(warm, shape))
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = fill }) {
            val ink = Color.White
            if (mark == ChoiceMark.Check) {
                drawPath(checkPath(size.width, size.height, 0.25f), ink,
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            } else drawCircle(ink, radius = size.minDimension * 0.18f * fill)
        }
    }
}

/** A check mark inside a [w] × [h] box, [inset] (fraction) from the edges. */
private fun checkPath(w: Float, h: Float, inset: Float) = Path().apply {
    moveTo(w * inset, h * 0.52f)
    lineTo(w * 0.43f, h * (1f - inset - 0.02f))
    lineTo(w * (1f - inset), h * (inset + 0.05f))
}

/**
 * The confirmation mark on a finished safety step (Đã lưu / Đã chặn / Đã gửi): a warm gradient disc that springs in and
 * a white check that draws itself once. Purely decorative; the heading below says what happened.
 */
@Composable
internal fun DoneBadge(modifier: Modifier = Modifier) {
    val appear = remember { Animatable(0f) }
    val draw = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        appear.animateTo(1f, MoriMotion.soft())
    }
    LaunchedEffect(Unit) {
        draw.animateTo(1f, tween(MoriMotion.PAGE_MILLIS + MoriMotion.QUICK_MILLIS, delayMillis = MoriMotion.QUICK_MILLIS,
            easing = MoriMotion.EmphasizedDecelerate))
    }
    val gradient = Brush.linearGradient(listOf(MoriColorPrimitives.gold, MoriColorPrimitives.orange, MoriColorPrimitives.pink),
        start = Offset.Zero, end = Offset.Infinite)
    Box(modifier.size(72.dp).clearAndSetSemantics { }
        .graphicsLayer { scaleX = 0.5f + 0.5f * appear.value; scaleY = 0.5f + 0.5f * appear.value; alpha = appear.value.coerceIn(0f, 1f) }
        .clip(CircleShape).background(gradient)) {
        Canvas(Modifier.fillMaxSize()) {
            val path = checkPath(size.width, size.height, 0.3f)
            val measure = PathMeasure().apply { setPath(path, false) }
            val partial = Path().also { measure.getSegment(0f, measure.length * draw.value, it, true) }
            drawPath(partial, Color.White, style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** A short state line under a heading on the safety screens (who the choice is about). */
@Composable
internal fun PersonLine(name: String, backdrop: CoreBackdropHandle) {
    val shape = RoundedCornerShape(MoriShapes.radius16)
    val content: @Composable BoxScope.() -> Unit = {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Initial(name)
            Column(Modifier.weight(1f)) {
                Text(name, color = MoriColorPrimitives.globalText, style = MoriTypography.title, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
    MoriCoreGlassPanel(CoreSurface.Elevated, backdrop, MoriShapes.radius16, unavailable = {
        Box(Modifier.matchParentSize().background(SettingsRowFallback, shape))
        content()
    }, Modifier.fillMaxWidth(), content = content)
}

/** A person with one action on the right (Người bị chặn: "Bỏ chặn"); the whole row is the button. */
@Composable
internal fun PersonActionRow(name: String, action: String, backdrop: CoreBackdropHandle, onClick: () -> Unit) {
    val shape = RoundedCornerShape(MoriShapes.radius16)
    val interaction = remember { MutableInteractionSource() }
    val content: @Composable BoxScope.() -> Unit = {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Initial(name)
            Text(name, Modifier.weight(1f), color = MoriColorPrimitives.globalText, style = MoriTypography.body,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(action, color = MoriColorPrimitives.warm, style = MoriTypography.button)
        }
    }
    MoriCoreGlassPanel(CoreSurface.Elevated, backdrop, MoriShapes.radius16, unavailable = {
        Box(Modifier.matchParentSize().background(SettingsRowFallback, shape))
        content()
    }, Modifier.fillMaxWidth().moriPress(interaction).clip(shape)
        .clickable(interaction, null, role = Role.Button, onClick = onClick), content = content)
}
