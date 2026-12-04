package com.mori.memorymap.feature.capture

import com.mori.memorymap.feature.onboarding.guideAnchor
import androidx.compose.ui.semantics.onClick
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.concentricRadius
import com.mori.memorymap.designsystem.glyphTint
import com.mori.memorymap.designsystem.moriIconPress
import kotlinx.coroutines.delay

internal val ShutterSize = 84.dp

/** Camera / Icon Button (Surface=Dark): 44 dp glass in a 48 dp target; [iconModifier] lets a glyph move. */
@Composable
internal fun DarkIconButton(icon: Int, label: String, onClick: () -> Unit, enabled: Boolean = true,
                            iconModifier: Modifier = Modifier, iconTint: Color? = null, guideBody: String? = null) {
    val interaction = remember { MutableInteractionSource() }
    Box(Modifier.size(48.dp).guideAnchor(label, body = guideBody, enabled = enabled)
        .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        CameraSurfaceBox(CameraSurface.Dark, CircleShape, Modifier.size(44.dp).alpha(if (enabled) 1f else 0.55f)) {
            Image(painterResource(icon), null, iconModifier.size(24.dp).moriIconPress(interaction),
                colorFilter = iconTint?.let { ColorFilter.tint(it) })
        }
    }
}

/** The flip button: its arrows turn half a circle with the soft spring each time the camera flips. */
@Composable
internal fun FlipButton(turns: Int, onClick: () -> Unit) {
    val angle by animateFloatAsState(turns * 180f, MoriMotion.soft(), label = "flipTurn")
    DarkIconButton(R.drawable.camera_icon_switch, stringResource(R.string.capture_flip), onClick,
        iconModifier = Modifier.graphicsLayer { rotationZ = angle })
}

/**
 * Flash in the card's top-left corner, concentric with it; cycles Off → Auto → On. A new mode pops the bolt in with
 * a small swing; On also lights a warm glow behind it.
 */
@Composable
internal fun FlashButton(mode: CameraFlash, onClick: () -> Unit, modifier: Modifier) {
    val label = stringResource(R.string.capture_flash)
    val value = stringResource(flashValue(mode))
    val pop = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(mode) {
        if (first) { first = false; return@LaunchedEffect }
        pop.snapTo(0f)
        pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 520f))
    }
    val glow by animateFloatAsState(if (mode == CameraFlash.On) 1f else 0f, MoriMotion.stiff(), label = "flashGlow")
    Box(modifier.size(PreviewButton).guideAnchor(label).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label; stateDescription = value }, contentAlignment = Alignment.Center) {
        CameraSurfaceBox(CameraSurface.Dark, CircleShape, Modifier.size(PreviewButton).drawBehind {
            if (glow > 0f) drawCircle(Brush.radialGradient(listOf(MoriColorPrimitives.gold.copy(alpha = 0.55f * glow),
                Color.Transparent), center, size.minDimension * 0.62f), size.minDimension * 0.62f)
        }) {
            Image(painterResource(R.drawable.camera_icon_flash), null, Modifier.size(22.dp).graphicsLayer {
                val p = pop.value
                scaleX = 0.55f + 0.45f * p
                scaleY = 0.55f + 0.45f * p
                rotationZ = (1f - p) * -24f
                alpha = if (mode == CameraFlash.Off) 0.55f else 1f
            }, colorFilter = ColorFilter.tint(if (mode == CameraFlash.On) MoriColorPrimitives.gold else Color.White))
            if (mode == CameraFlash.Auto) {
                Text(stringResource(R.string.capture_flash_auto_mark),
                    Modifier.align(Alignment.BottomEnd).padding(end = 9.dp, bottom = 6.dp)
                        .clearAndSetSemantics { }, color = Color.White, style = MoriTypography.caption)
            }
        }
    }
}

internal fun flashValue(mode: CameraFlash) = when (mode) {
    CameraFlash.Off -> R.string.capture_flash_off
    CameraFlash.Auto -> R.string.capture_flash_auto
    CameraFlash.On -> R.string.capture_flash_on
}

/** The self-timer button beside the ratio: a small clock, with "3s" / "10s" under it when it is on. */
@Composable
internal fun TimerButton(timer: SelfTimer, onClick: () -> Unit, modifier: Modifier) {
    val label = stringResource(R.string.capture_timer)
    val value = timerText(timer)
    Box(modifier.size(PreviewButton).guideAnchor(label).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label; stateDescription = value }, contentAlignment = Alignment.Center) {
        CameraSurfaceBox(CameraSurface.Dark, CircleShape, Modifier.size(PreviewButton)) {
            val ink = if (timer == SelfTimer.Off) Color.White.copy(alpha = 0.55f) else MoriColorPrimitives.gold
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.size(if (timer == SelfTimer.Off) 20.dp else 15.dp).clearAndSetSemantics { }) {
                    val stroke = 1.7.dp.toPx()
                    val r = size.minDimension / 2f - stroke
                    val c = Offset(size.width / 2f, size.height / 2f + stroke / 2f)
                    drawCircle(ink, r, c, style = Stroke(stroke))
                    drawLine(ink, c, Offset(c.x, c.y - r * 0.6f), stroke, StrokeCap.Round)
                    drawLine(ink, c, Offset(c.x + r * 0.45f, c.y), stroke, StrokeCap.Round)
                    drawLine(ink, Offset(c.x - r * 0.3f, c.y - r - stroke), Offset(c.x + r * 0.3f, c.y - r - stroke), stroke,
                        StrokeCap.Round)
                }
                if (timer != SelfTimer.Off) {
                    Text(stringResource(R.string.capture_timer_mark, timer.seconds), Modifier.clearAndSetSemantics { },
                        color = MoriColorPrimitives.gold, style = MoriTypography.caption)
                }
            }
        }
    }
}

@Composable
internal fun timerText(timer: SelfTimer): String =
    if (timer == SelfTimer.Off) stringResource(R.string.capture_timer_off)
    else stringResource(R.string.capture_timer_seconds, timer.seconds)

/**
 * A short message on the card (flash mode, timer, focus lock): it drops in, stays a moment and leaves. A new [serial]
 * shows [text]; 0 shows nothing.
 */
@Composable
internal fun CardChip(text: String, serial: Int, modifier: Modifier) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(serial) {
        if (serial == 0) return@LaunchedEffect
        shown = true
        delay(CHIP_MILLIS)
        shown = false
    }
    AnimatedVisibility(shown, modifier, enter = fadeIn(MoriMotion.smartAnimate()) + scaleIn(MoriMotion.soft(), 0.8f),
        exit = fadeOut(MoriMotion.smartAnimate()) + scaleOut(targetScale = 0.9f)) {
        CameraSurfaceBox(CameraSurface.Dark, CircleShape, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(text, Modifier.padding(horizontal = 14.dp, vertical = 7.dp), color = Color.White,
                style = MoriTypography.caption)
        }
    }
}

private const val CHIP_MILLIS = 1_300L

/** Gallery: the latest saved memory or the empty glyph → Import (C.3). A new memory pops in with a small swing. */
@Composable
internal fun GalleryButton(photo: java.io.File?, onClick: () -> Unit) {
    val label = stringResource(R.string.capture_gallery)
    val shape = RoundedCornerShape(MoriShapes.radius16)
    val pop = remember { Animatable(1f) }
    var seen by remember { mutableStateOf(photo?.path) }
    LaunchedEffect(photo?.path) {
        if (photo?.path == seen) return@LaunchedEffect
        seen = photo?.path
        pop.snapTo(0f)
        pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 380f))
    }
    CameraSurfaceBox(CameraSurface.Cream, shape, Modifier.size(56.dp).graphicsLayer {
        val p = pop.value
        scaleX = 0.6f + 0.4f * p
        scaleY = 0.6f + 0.4f * p
        rotationZ = (1f - p) * -12f
    }.guideAnchor(label).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, edgeWidth = 2.dp) {
        val bitmap = rememberThumbnail(photo, 156)
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), null, Modifier.size(52.dp).clip(RoundedCornerShape(
                concentricRadius(MoriShapes.radius16, 2.dp))), contentScale = ContentScale.Crop)
        } else {
            Image(painterResource(R.drawable.camera_icon_gallery_empty), null, Modifier.size(24.dp),
                colorFilter = glyphTint(R.drawable.camera_icon_gallery_empty))
        }
    }
}

/** Go from the Camera to the vertical viewer of photos published by friends. */
@Composable
internal fun HistoryButton(recent: Int, onClick: () -> Unit, modifier: Modifier, height: Dp) {
    val badge = historyBadge(recent)
    val label = if (badge != null) pluralStringResource(R.plurals.capture_history_recent, recent, recent)
        else stringResource(R.string.published_friends)
    CameraSurfaceBox(CameraSurface.Cream, CircleShape, modifier.height(height).guideAnchor(R.string.published_friends, R.string.published_swipe)
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }) {
        Row(Modifier.clearAndSetSemantics { }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.published_friends), color = MoriColorPrimitives.cameraText, style = MoriTypography.button)
            if (badge != null) {
                Box(Modifier.heightIn(min = 20.dp).widthIn(min = 20.dp)
                    .background(MoriColorPrimitives.warmFill, CircleShape).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                    Text(badge, color = Color.White, style = MoriTypography.caption)
                }
            }
            Image(painterResource(R.drawable.camera_icon_chevron_up), null, Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(MoriColorPrimitives.cameraText))
        }
    }
}
