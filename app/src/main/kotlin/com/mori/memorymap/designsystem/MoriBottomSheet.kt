package com.mori.memorymap.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.launch

/** Only the handle owns vertical drag. Scrollable content receives the first swipe directly. */
@Composable
internal fun MoriBottomSheet(
    onDismissRequest: () -> Unit,
    containerColor: Color = MoriColorPrimitives.cream,
    contentColor: Color = MoriColorPrimitives.globalText,
    dismissEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val motion = animatorScale() > 0f
    val visibility = remember { Animatable(if (motion) 0f else 1f) }
    val settle = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    val canDismiss by rememberUpdatedState(dismissEnabled)
    var drag by remember { mutableFloatStateOf(0f) }
    var closing by remember { mutableStateOf(false) }
    val threshold = with(LocalDensity.current) { 56.dp.toPx() }
    val close: () -> Unit = remember(motion, scope) { {
        if (canDismiss && !closing) {
            closing = true
            scope.launch {
                if (motion) visibility.animateTo(0f, tween(155))
                latestDismiss()
            }
        }
    } }
    LaunchedEffect(motion) {
        if (motion) visibility.animateTo(1f, tween(265, easing = MoriMotion.EmphasizedDecelerate))
        else visibility.snapTo(1f)
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false,
        dismissOnClickOutside = false, dismissOnBackPress = dismissEnabled, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(window) {
            window?.setDimAmount(0f)
            window?.setWindowAnimations(0)
            onDispose { }
        }
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.matchParentSize().drawBehind {
                drawRect(Color.Black.copy(alpha = .42f * visibility.value))
            }.pointerInput(close) { detectTapGestures { close() } })
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding().padding(horizontal = 10.dp, vertical = 7.dp), contentAlignment = Alignment.BottomCenter) {
                val shape = RoundedCornerShape(30.dp)
                val limit = maxHeight
                val dragState = rememberDraggableState { delta -> drag = (drag + delta).coerceAtLeast(0f) }
                CompositionLocalProvider(LocalContentColor provides contentColor) {
                    Column(Modifier.widthIn(max = 550.dp).fillMaxWidth().heightIn(max = limit)
                        .graphicsLayer {
                            val t = visibility.value.coerceIn(0f, 1f)
                            translationY = (1f - t) * (size.height + 16.dp.toPx()) + drag + settle.value
                            alpha = (t * 2.3f).coerceAtMost(1f)
                        }
                        .clip(shape).background(containerColor)
                        .border(1.dp, contentColor.copy(alpha = .11f), shape)
                        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                        .semantics { dismiss { if (canDismiss) { close(); true } else false } }) {
                        Box(Modifier.fillMaxWidth().height(28.dp).draggable(dragState, Orientation.Vertical,
                            enabled = dismissEnabled && !closing,
                            onDragStarted = { drag += settle.value; settle.snapTo(0f) },
                            onDragStopped = { velocity ->
                                if (drag >= threshold || (velocity > 850f && drag >= threshold / 4)) close()
                                else {
                                    settle.snapTo(drag)
                                    drag = 0f
                                    if (motion) settle.animateTo(0f, MoriMotion.soft()) else settle.snapTo(0f)
                                }
                            }).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                            Box(Modifier.size(34.dp, 4.dp).background(contentColor.copy(alpha = .24f), CircleShape))
                        }
                        content()
                    }
                }
            }
        }
    }
}

internal enum class SheetGlyph { Close, Plus, Left, Right, Check, Home }

@Composable
internal fun MoriSheetGlyph(glyph: SheetGlyph, color: Color, modifier: Modifier = Modifier.size(19.dp)) {
    Canvas(modifier) {
        val stroke = 2.2.dp.toPx()
        fun line(x: Float, y: Float, xx: Float, yy: Float) =
            drawLine(color, Offset(size.width * x, size.height * y), Offset(size.width * xx, size.height * yy),
                stroke, StrokeCap.Round)
        when (glyph) {
            SheetGlyph.Close -> { line(.26f,.26f,.74f,.74f); line(.26f,.74f,.74f,.26f) }
            SheetGlyph.Plus -> { line(.25f,.50f,.75f,.50f); line(.50f,.25f,.50f,.75f) }
            SheetGlyph.Left -> { line(.63f,.25f,.37f,.50f); line(.37f,.50f,.63f,.75f) }
            SheetGlyph.Right -> { line(.37f,.25f,.63f,.50f); line(.63f,.50f,.37f,.75f) }
            SheetGlyph.Check -> { line(.23f,.51f,.44f,.70f); line(.44f,.70f,.78f,.32f) }
            SheetGlyph.Home -> {
                line(.14f,.49f,.50f,.18f); line(.50f,.18f,.86f,.49f)
                line(.25f,.40f,.25f,.83f); line(.75f,.40f,.75f,.83f); line(.25f,.83f,.75f,.83f)
                line(.50f,.64f,.50f,.83f)
            }
        }
    }
}

@Composable
internal fun MoriSheetIcon(label: String, glyph: SheetGlyph, onClick: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true,
    ink: Color = MoriColorPrimitives.globalText, fill: Color = MoriColorPrimitives.surface) {
    val interaction = remember { MutableInteractionSource() }
    Box(modifier.size(44.dp).moriPress(interaction).clip(CircleShape).background(fill)
        .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        MoriSheetGlyph(glyph, if (enabled) ink else ink.copy(alpha = .34f), Modifier.size(19.dp).moriIconPress(interaction))
    }
}

@Composable
internal fun MoriSheetButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, prominent: Boolean = false, glyph: SheetGlyph? = null) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(17.dp)
    val fill = if (prominent && enabled) MoriColorPrimitives.softWarm else MoriColorPrimitives.surface
    val ink = when {
        !enabled -> MoriColorPrimitives.globalSecondaryText.copy(alpha = .75f)
        prominent -> MoriColorPrimitives.deepWarm
        else -> MoriColorPrimitives.globalText
    }
    Row(modifier.heightIn(min = 46.dp).moriPress(interaction).clip(shape).background(fill)
        .border(1.dp, ink.copy(alpha = .15f), shape)
        .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MoriTypography.button, color = ink)
        glyph?.let { MoriSheetGlyph(it, ink, Modifier.size(17.dp)) }
    }
}
