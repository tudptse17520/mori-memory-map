package com.mori.memorymap.feature.friends

import com.mori.memorymap.feature.onboarding.GuidedPanel
import com.mori.memorymap.feature.onboarding.guideAnchor
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.moriPress
import kotlin.math.min

internal val ChatTheme.panelAccent get() = accent.takeUnless { it == Color.Unspecified } ?: Color(0xffae5747)
internal val ChatTheme.panelSurface get() = lerp(if (dark) Color(0xff161824) else Color(0xfffffcfa), panelAccent, if (dark) .17f else .07f)
internal val ChatTheme.panelInk get() = if (panelSurface.luminance() > .43f) Color(0xff252128) else Color(0xfff8f5ff)
internal val ChatTheme.panelTint get() = lerp(panelSurface, panelAccent, .15f)

@Composable
internal fun ChatPanel(onClose: () -> Unit, guideKey: String, content: @Composable ColumnScope.() -> Unit) {
    val theme = LocalChatTheme.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val enter = remember { Animatable(0f) }
        LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = .82f, stiffness = 420f)) }
        GuidedPanel(guideKey) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose))
            val shape = RoundedCornerShape(28.dp)
            Column(Modifier.navigationBarsPadding().padding(14.dp).widthIn(max = 440.dp).fillMaxWidth()
                .graphicsLayer {
                    translationY = (1f - enter.value) * 55.dp.toPx()
                    alpha = enter.value.coerceIn(0f, 1f)
                }.clip(shape).background(Brush.verticalGradient(listOf(theme.panelSurface, theme.panelTint)))
                .border(1.dp, theme.panelAccent.copy(alpha = .28f), shape)
                .verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
        }
    }
}

@Composable
internal fun ChatAction(label: String, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val theme = LocalChatTheme.current
    val ink = if (danger) (if (theme.dark) Color(0xffffbab5) else Color(0xffa02e38)) else theme.panelInk
    Box(Modifier.fillMaxWidth().guideAnchor(label, enabled = enabled).moriPress(source).clip(RoundedCornerShape(16.dp))
        .background(ink.copy(alpha = .1f)).clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .heightIn(min = 48.dp).padding(12.dp), contentAlignment = Alignment.CenterStart) {
        Text(label, color = ink.copy(alpha = if (enabled) 1f else .5f), style = MoriTypography.title)
    }
}

@Composable
internal fun ChatRemovalSheet(canRecall: Boolean, canHide: Boolean, memory: Boolean, dismiss: () -> Unit, remove: (Boolean) -> Unit) {
    var confirm by remember { mutableStateOf<Boolean?>(null) }
    ChatPanel(dismiss, if (memory) "chat-memory-actions" else "chat-message-actions") {
        AnimatedContent(confirm, label = "removeStep") { everyone ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (everyone == null) {
                    Text(stringResource(if (memory) R.string.chat_memory_options else R.string.chat_options), color = LocalChatTheme.current.panelInk, style = MoriTypography.h2)
                    if (canRecall) ChatAction(stringResource(if (memory) R.string.friends_revoke else R.string.chat_remove_everyone)) { confirm = true }
                    if (canHide) ChatAction(stringResource(R.string.chat_remove_self)) { confirm = false }
                } else {
                    Text(stringResource(if (memory && everyone) R.string.chat_memory_recall_detail else if (memory) R.string.chat_memory_hide_detail
                        else if (everyone) R.string.chat_recall_confirm else R.string.chat_hide_confirm), color = LocalChatTheme.current.panelInk, style = MoriTypography.body)
                    ChatAction(stringResource(if (everyone) R.string.chat_recall_action else R.string.chat_delete_action), danger = true) {
                        dismiss()
                        remove(everyone)
                    }
                }
                ChatAction(stringResource(android.R.string.cancel), onClick = dismiss)
            }
        }
    }
}

@Composable
internal fun ChatPhotoViewer(bytes: ByteArray, dismiss: () -> Unit) {
    val image = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xff090c14))) {
            var zoom by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            if (image != null) {
                val fit = min(w / image.width, h / image.height)
                fun transform(factor: Float, point: Offset, pan: Offset) {
                    val next = (zoom * factor).coerceIn(1f, 6f)
                    val delta = point - Offset(w / 2, h / 2)
                    val shift = (offset - delta) * (next / zoom) + delta + pan
                    val x = ((image.width * fit * next - w) / 2).coerceAtLeast(0f)
                    val y = ((image.height * fit * next - h) / 2).coerceAtLeast(0f)
                    offset = Offset(shift.x.coerceIn(-x, x), shift.y.coerceIn(-y, y))
                    zoom = next
                }
                val zoomIn = stringResource(R.string.chat_zoom_in)
                val zoomOut = stringResource(R.string.chat_zoom_out)
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(0.dp)).semantics {
                    customActions = listOf(CustomAccessibilityAction(zoomIn) { transform(2f, Offset(w / 2, h / 2), Offset.Zero); true },
                        CustomAccessibilityAction(zoomOut) { transform(.5f, Offset(w / 2, h / 2), Offset.Zero); true })
                }
                    .pointerInput(w, h) { detectTransformGestures { point, pan, factor, _ -> transform(factor, point, pan) } }
                    .pointerInput(w, h) { detectTapGestures(onDoubleTap = { transform(if (zoom > 1f) 1f / zoom else 2.5f, it, Offset.Zero) }) }) {
                    Image(image, stringResource(R.string.chat_photo), Modifier.fillMaxSize().graphicsLayer {
                        scaleX = zoom; scaleY = zoom; translationX = offset.x; translationY = offset.y
                    }, contentScale = ContentScale.Fit)
                }
            }
            val back = stringResource(R.string.action_back)
            Box(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(12.dp)
                .size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(Color(0xb32c2e38)).clickable(role = Role.Button, onClick = dismiss),
                contentAlignment = Alignment.Center) {
                Image(androidx.compose.ui.res.painterResource(R.drawable.chat_arrow_back), back, Modifier.size(24.dp))
            }
        }
    }
}
