package com.mori.memorymap.feature.plus

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriConfirmDialog
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryLocation
import com.mori.memorymap.feature.memory.capsuleMetres
import com.mori.memorymap.feature.memory.capsuleReady
import com.mori.memorymap.feature.memory.countdown
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * A memory asleep in its time capsule (Mori+): night, the capsule, and what it waits for. A day: the time left,
 * updated each minute (not each frame). A place: the place's name and how far the user is from it. Touched too early it
 * shakes; once ready, "Mở viên nang" plays the opening. The light inside turns for a few seconds when shown or touched,
 * then rests.
 */
@Composable
internal fun CapsuleDetail(memory: Memory, onBack: () -> Unit, onOpened: () -> Unit, onCancel: () -> Unit, photo: ImageBitmap?) {
    val context = LocalContext.current
    val view = LocalView.current
    val moving = animatorScale() != 0f
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var here by remember { mutableStateOf<MemoryLocation?>(null) }
    LifecycleResumeEffect(memory.id) {
        here = lastKnownHere(context)
        now = System.currentTimeMillis()
        onPauseOrDispose {}
    }
    LaunchedEffect(memory.id) {
        while (true) {
            delay(60_000L - System.currentTimeMillis() % 60_000L)
            now = System.currentTimeMillis()
        }
    }
    val capsule = memory.capsule ?: return
    val ready = capsuleReady(memory, now, here)
    val swirl = remember { Animatable(0f) }
    val shake = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { if (moving) swirl.animateTo(8f, tween(3200, easing = FastOutSlowInEasing)) }
    var opening by remember { mutableStateOf(false) }
    var cancelling by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(CapsuleNight)) {
        StarField()
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val back = stringResource(R.string.detail_back)
                Box(Modifier.size(44.dp).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = back },
                    contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.detail_icon_back), null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(Color.White))
                }
            }
            Spacer(Modifier.weight(0.4f))
            val label = stringResource(R.string.capsule_sleeping)
            Canvas(Modifier.size(200.dp, 300.dp).semantics { contentDescription = label }
                .graphicsLayer { translationX = shakeOffset(shake.value) * 18.dp.toPx() }
                .clickable(remember { MutableInteractionSource() }, null) {
                    if (ready) opening = true else {
                        view.performHapticFeedback(HapticFeedbackConstants.REJECT)
                        scope.launch { shake.snapTo(0f); shake.animateTo(1f, tween(520)) }
                        scope.launch { swirl.animateTo(swirl.value + 4f, tween(1600, easing = FastOutSlowInEasing)) }
                    }
                }) {
                drawCapsule(size.height * 0.92f, swirl = swirl.value, glow = if (ready) 1f else 0.4f)
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(if (ready) R.string.capsule_ready_title else R.string.capsule_sleeping), color = Color.White,
                fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            val sealedOn = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.getDefault())
                .format(Instant.ofEpochMilli(capsule.sealedAtMillis).atZone(ZoneId.systemDefault()))
            Text(stringResource(R.string.capsule_sealed_on, sealedOn), color = Color(0xB3FFFFFF), style = MoriTypography.secondary)
            Spacer(Modifier.height(18.dp))
            when {
                ready -> Unit
                capsule.opensAtMillis != null -> {
                    val left = countdown(now, capsule.opensAtMillis)
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        CountCell(left.days, pluralStringResource(R.plurals.capsule_days, left.days.toInt()))
                        CountCell(left.hours, stringResource(R.string.capsule_hours))
                        CountCell(left.minutes, stringResource(R.string.capsule_minutes))
                    }
                }
                capsule.atPlace -> {
                    val place = memory.location
                    val away = if (here != null && place != null)
                        capsuleMetres(here!!.latitude, here!!.longitude, place.latitude, place.longitude) else null
                    Text(stringResource(R.string.capsule_return_to, memory.placeName ?: stringResource(R.string.capsule_this_place)),
                        color = Color(0xFFFFD27A), style = MoriTypography.body, textAlign = TextAlign.Center)
                    away?.let {
                        Text(stringResource(R.string.capsule_away, formatDistance(it)), Modifier.padding(top = 6.dp),
                            color = Color(0xB3FFFFFF), style = MoriTypography.caption)
                    }
                }
            }
            Spacer(Modifier.weight(0.6f))
            if (ready) {
                Box(Modifier.fillMaxWidth().clip(CircleShape).background(CapsuleGold).clickable(role = Role.Button) { opening = true }
                    .padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.capsule_open), color = Color(0xFF3A2400), style = MoriTypography.button,
                        fontWeight = FontWeight.Bold)
                }
            }
            Text(stringResource(R.string.capsule_cancel), Modifier.padding(vertical = 14.dp).clickable(role = Role.Button) { cancelling = true }
                .padding(8.dp), color = Color(0x99FFFFFF), style = MoriTypography.caption)
        }
        if (opening) OpenCeremony(photo, memory, onDone = onOpened)
        if (cancelling) MoriConfirmDialog(stringResource(R.string.capsule_cancel_title), stringResource(R.string.capsule_cancel_body),
            stringResource(R.string.capsule_cancel_confirm), stringResource(R.string.capsule_keep),
            onConfirm = { cancelling = false; onCancel() }, onDismiss = { cancelling = false })
    }
}

@Composable
private fun CountCell(value: Long, unit: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)
        Text(unit, color = Color(0x99FFFFFF), style = MoriTypography.caption)
    }
}

internal fun formatDistance(metres: Double): String =
    if (metres < 1000) "${metres.toInt()} m" else String.format(Locale.getDefault(), "%.1f km", metres / 1000)

/** A still field of stars (drawn once). */
@Composable
internal fun StarField(modifier: Modifier = Modifier.fillMaxSize()) {
    val stars = remember { List(70) { i -> Triple((i * 0.6180339f) % 1f, (i * 0.3819660f * 1.7f) % 1f, (i % 7) / 7f) } }
    Canvas(modifier) {
        stars.forEach { (x, y, b) -> drawCircle(Color.White.copy(alpha = 0.12f + b * 0.5f), 1f + b * 2.2f, Offset(x * size.width, y * size.height)) }
    }
}

/**
 * The opening (≈3 s): the capsule trembles harder, cracks spread with light leaking, it bursts (a flash, shards), and
 * the photo rises out and settles with how long it slept. A firm tick at the burst. [onDone] at the end (or on a tap
 * once the photo is there).
 */
@Composable
internal fun OpenCeremony(photo: ImageBitmap?, memory: Memory, onDone: () -> Unit) {
    val moving = animatorScale() != 0f
    val p = remember { Animatable(if (moving) 0f else 1f) }
    val view = LocalView.current
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(Unit) {
        if (moving) {
            p.animateTo(0.55f, tween(1500, easing = LinearEasing))
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            p.animateTo(1f, tween(1500, easing = FastOutSlowInEasing))
        }
        delay(1400)
        done()
    }
    Box(Modifier.fillMaxSize().background(CapsuleNight).clickable(remember { MutableInteractionSource() }, null) {
        if (p.value >= 1f) done()
    }) {
        StarField()
        Canvas(Modifier.fillMaxSize()) {
            val t = p.value
            val centre = Offset(size.width / 2, size.height * 0.42f)
            val h = size.minDimension * 0.7f
            if (t < 0.58f) {
                val tremble = (t / 0.55f)
                val jitter = kotlin.math.sin(t * 120f) * tremble * tremble * h * 0.02f
                drawCapsule(h, swirl = t * 14f, glow = 0.4f + 0.6f * tremble, crack = ((t - 0.25f) / 0.3f).coerceIn(0f, 1f),
                    centre = Offset(centre.x + jitter, centre.y))
            }
            drawShards(((t - 0.55f) / 0.3f).coerceIn(0f, 1f), centre, h)
            // The flash.
            if (t in 0.55f..0.72f) drawRect(Color.White.copy(alpha = (1f - (t - 0.55f) / 0.17f) * 0.8f))
        }
        val rise = ((p.value - 0.62f) / 0.38f).coerceIn(0f, 1f)
        Column(Modifier.align(Alignment.Center).padding(horizontal = 32.dp).graphicsLayer {
            alpha = rise; translationY = (1f - rise) * 120.dp.toPx(); rotationX = (1f - rise) * 50f
            scaleX = 0.7f + 0.3f * rise; scaleY = scaleX; cameraDistance = 14f * density
        }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (photo != null) Image(photo, null, Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(20.dp)),
                contentScale = ContentScale.Crop)
            val days = ((System.currentTimeMillis() - (memory.capsule?.sealedAtMillis ?: 0L)) / 86_400_000L).toInt().coerceAtLeast(0)
            Text(pluralStringResource(R.plurals.capsule_slept, days, days), color = Color.White, fontSize = 20.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            memory.title?.let { Text(it, color = Color(0xFFFFD27A), style = MoriTypography.body, textAlign = TextAlign.Center) }
        }
    }
}

/**
 * A sleeping memory's place in a list (Timeline): night, the capsule, and the days left or the place it waits for,
 * in place of the photo. Still (drawn once).
 */
@Composable
internal fun CapsuleCardArt(memory: Memory, modifier: Modifier) {
    val capsule = memory.capsule ?: return
    val now = remember { System.currentTimeMillis() }
    Box(modifier.background(CapsuleNight)) {
        StarField(Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) { drawCapsule(size.height * 0.78f, swirl = 1.7f, glow = 0.5f) }
        val text = capsule.opensAtMillis?.let {
            val days = countdown(now, it).days.toInt()
            pluralStringResource(R.plurals.capsule_days_left, days, days)
        } ?: stringResource(R.string.capsule_card_place)
        Text(text, Modifier.align(Alignment.BottomCenter).padding(12.dp).clip(CircleShape).background(Color(0x33FFFFFF))
            .padding(horizontal = 12.dp, vertical = 4.dp), color = Color(0xFFFFD27A), style = MoriTypography.caption)
    }
}

/**
 * On the map: "Một viên nang đã đến lúc mở". It rises in with a spring, its capsule glows three times, then rests;
 * "Mở" leads to the memory, where the opening plays.
 */
@Composable
internal fun CapsuleReadyCard(onOpen: () -> Unit, modifier: Modifier) {
    val moving = animatorScale() != 0f
    val rise = remember { Animatable(if (moving) 0f else 1f) }
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (!moving) return@LaunchedEffect
        rise.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 300f))
        repeat(3) { pulse.animateTo(1f, tween(500)); pulse.animateTo(0f, tween(700)) }
    }
    Row(modifier.graphicsLayer { translationY = (1f - rise.value) * 140.dp.toPx(); alpha = rise.value }
        .clip(RoundedCornerShape(24.dp)).background(CapsuleNight).clickable(role = Role.Button, onClick = onOpen)
        .padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(Modifier.size(44.dp, 60.dp)) { drawCapsule(size.height * 0.95f, swirl = 2f, glow = 0.4f + 0.6f * pulse.value) }
        Text(stringResource(R.string.capsule_map_ready), Modifier.weight(1f, fill = false), color = Color.White,
            style = MoriTypography.secondary, fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.capsule_map_open), Modifier.clip(CircleShape).background(CapsuleGold)
            .padding(horizontal = 14.dp, vertical = 6.dp), color = Color(0xFF3A2400), style = MoriTypography.caption,
            fontWeight = FontWeight.Bold)
    }
}
