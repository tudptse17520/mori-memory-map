package com.mori.memorymap.feature.plus.jar

import com.mori.memorymap.feature.onboarding.guideAnchor
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.feature.capture.rememberThumbnail
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryRepository
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.launch

/** How long the fireflies stay awake after the last touch, shake or tilt, then how long they take to settle. */
private const val AWAKE_MILLIS = 22_000L
private const val SETTLE_MILLIS = 3_000L
private const val SHAKE_MS2 = 11f

/**
 * "Lọ đom đóm" (Mori+, owner 2026-11-17): a glass jar on a summer night, every memory a firefly inside it, blinking in
 * the colour of its season (newer ones brighter). Tilting the phone draws them to the low side, a shake sends them
 * swirling and the jar wobbles, a touch on the glass calls them over. Tapping one (or "catch one") pops the lid: it flies
 * out and blooms into its memory; let it go and it flies back in. With no touch for a while they sink and sleep, and
 * nothing is drawn until they are woken (smoothness rule: no idle per-frame work). Off with system animations: still.
 */
@Composable
internal fun FireflyJarScreen(repository: MemoryRepository, onOpen: (Memory) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val all by repository.memories.collectAsState()
    val zone = remember { ZoneId.systemDefault() }
    val flies = remember(all) { jarFireflies(all.orEmpty(), System.currentTimeMillis(), zone) { repository.photo(it) != null } }
    val swarm = remember(flies) { JarSwarm(flies) }
    val tints = remember(flies) { flies.map { ColorFilter.tint(Color.hsv(it.hue, 0.75f, 1f), BlendMode.Modulate) } }
    val still = animatorScale() == 0f
    // The clock the drawing reads (only the drawing: nothing recomposes per frame), the rest level and the tilt.
    var clock by remember { mutableLongStateOf(0L) }
    var rest by remember { mutableFloatStateOf(0f) }
    var asleep by remember { mutableStateOf(false) }
    val poked = remember { longArrayOf(SystemClock.uptimeMillis()) }
    val tilt = remember { floatArrayOf(0f, 0f) }
    val lean = remember { Animatable(0f) }
    fun wake() {
        poked[0] = SystemClock.uptimeMillis()
        if (asleep) { asleep = false }
    }
    // Taken out of the jar: which one, where it started, how far it has flown, the lid, the card.
    var chosen by remember { mutableStateOf<Int?>(null) }
    val start = remember { floatArrayOf(0f, 0f) }
    val fly = remember { Animatable(0f) }
    val lid = remember { Animatable(0f) }
    val bloom = remember { Animatable(0f) }

    LaunchedEffect(swarm, asleep, still) {
        if (asleep || still) { rest = if (still) 0.4f else 1f; clock = SystemClock.uptimeMillis(); return@LaunchedEffect }
        var last = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it }
            val dt = ((now - last) / 1000f).coerceIn(0f, 0.05f)
            last = now
            val idle = SystemClock.uptimeMillis() - poked[0]
            rest = ((idle - AWAKE_MILLIS) / SETTLE_MILLIS.toFloat()).coerceIn(0f, 1f)
            swarm.step(dt, now / 1000f, tilt[0], tilt[1], rest)
            clock = now
            if (rest >= 1f && chosen == null) { asleep = true; break }
        }
    }

    // The phone's tilt and shakes (only while this screen is shown).
    DisposableEffect(swarm) {
        val sensors = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val gravity = floatArrayOf(0f, 9.81f, 0f)
        var lastShake = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                for (k in 0..2) gravity[k] = gravity[k] * 0.9f + e.values[k] * 0.1f
                val gx = (-gravity[0] / 9.81f).coerceIn(-1f, 1f)
                val gy = ((gravity[1] / 9.81f) - 1f).coerceIn(-1f, 1f)
                if (kotlin.math.abs(gx - tilt[0]) > 0.12f) wake()
                tilt[0] = gx; tilt[1] = gy
                val jolt = hypot(hypot(e.values[0], e.values[1]), e.values[2]) - 9.81f
                val now = SystemClock.uptimeMillis()
                if (jolt > SHAKE_MS2 && now - lastShake > 600) {
                    lastShake = now
                    wake()
                    swarm.shake()
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    if (!still) scope.launch { lean.snapTo(7f * (if (gx >= 0) 1 else -1)); lean.animateTo(0f, spring(dampingRatio = 0.18f, stiffness = 120f)) }
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        accel?.let { sensors.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose { sensors?.unregisterListener(listener) }
    }

    fun catch(index: Int, from: Offset?) {
        if (chosen != null) return
        wake()
        chosen = index
        start[0] = from?.x ?: swarm.x[index]; start[1] = from?.y ?: swarm.y[index]
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        scope.launch {
            launch { lid.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 260f)) }
            fly.animateTo(1f, tween(if (still) 0 else 950, easing = FastOutSlowInEasing))
            bloom.animateTo(1f, if (still) tween(0) else spring(dampingRatio = 0.72f, stiffness = 300f))
        }
    }

    fun release() {
        val i = chosen ?: return
        wake()
        scope.launch {
            bloom.animateTo(0f, tween(if (still) 0 else 220))
            fly.animateTo(0f, tween(if (still) 0 else 800, easing = FastOutSlowInEasing))
            swarm.place(i, start[0], start[1])
            chosen = null
            lid.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 300f))
        }
    }

    val density = LocalDensity.current
    val hit = with(density) { 34.dp.toPx() }
    val count = flies.size
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0C1A33), Color(0xFF081226), Color(0xFF04070F))))) {
        NightSky(Modifier.fillMaxSize().graphicsLayer { clock; translationX = -tilt[0] * 10.dp.toPx() * (1 - rest) })
        val description = pluralStringResource(R.plurals.jar_description, count, count)
        Spacer(Modifier.fillMaxSize()
            .semantics { contentDescription = description }
            .pointerInput(swarm) {
                detectTapGestures { tap ->
                    if (chosen != null) { release(); return@detectTapGestures }
                    val g = JarGeometry(Size(size.width.toFloat(), size.height.toFloat()))
                    val found = flies.indices.minByOrNull { hypot(g.x(swarm.x[it]) - tap.x, g.y(swarm.y[it]) - tap.y) }
                        ?.takeIf { hypot(g.x(swarm.x[it]) - tap.x, g.y(swarm.y[it]) - tap.y) < hit }
                    if (found != null) catch(found, null)
                    else {
                        wake()
                        if (g.body.contains(tap)) swarm.lure(g.u(tap.x), g.v(tap.y))
                    }
                }
            }
            .drawWithCache {
                val g = JarGeometry(size)
                val sprite = glowSprite()
                onDrawBehind {
                    val now = clock
                    val r = rest
                    rotate(lean.value + tilt[0] * 2.5f * (1 - r), Offset(g.cx, g.bottom)) {
                        drawJar(g, swarm, flies, tints, sprite, now, r, chosen, lid.value)
                    }
                    chosen?.let { i -> drawCaught(g, flies[i], tints[i], sprite, start, fly.value, bloom.value, now) }
                }
            })
        // The words over the night.
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val back = stringResource(R.string.detail_back)
                Box(Modifier.size(44.dp).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = back },
                    contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.detail_icon_back), null, Modifier.size(24.dp),
                        colorFilter = ColorFilter.tint(Color.White))
                }
                Text(stringResource(R.string.plus_jar), Modifier.weight(1f).semantics { heading() }, color = Color.White,
                    style = MoriTypography.title)
            }
            Text(if (count == 0) stringResource(R.string.jar_empty) else pluralStringResource(R.plurals.jar_count, count, count),
                Modifier.fillMaxWidth().padding(horizontal = 24.dp), color = Color(0xCCFFF3C4), style = MoriTypography.secondary,
                textAlign = TextAlign.Center)
            Spacer(Modifier.weight(1f))
            if (count > 0) {
                Text(stringResource(if (asleep) R.string.jar_hint_asleep else R.string.jar_hint), Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                    color = Color(0x99FFFFFF), style = MoriTypography.caption, textAlign = TextAlign.Center)
                Text(stringResource(R.string.jar_catch), Modifier.guideAnchor(R.string.jar_catch, R.string.jar_hint).align(Alignment.CenterHorizontally).padding(top = 12.dp, bottom = 20.dp)
                    .clip(CircleShape).background(Brush.horizontalGradient(listOf(Color(0xFFFFE08A), Color(0xFFFFB648))))
                    .clickable(role = Role.Button) {
                        val pick = flies.indices.maxByOrNull { fireflyLight(flies[it], clock, rest) + Random(it + clock.toInt()).nextFloat() * 0.5f }
                        pick?.let { catch(it, null) }
                    }
                    .padding(horizontal = 22.dp, vertical = 12.dp), color = Color(0xFF3A2400), style = MoriTypography.button,
                    fontWeight = FontWeight.Bold)
            }
        }
        // The memory the firefly became.
        chosen?.let { i ->
            val memory = all.orEmpty().firstOrNull { it.id == flies[i].memoryId } ?: return@let
            if (bloom.value > 0.01f) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f * bloom.value))
                    .clickable(role = Role.Button, onClick = ::release), contentAlignment = Alignment.Center) {
                    MemoryBloom(memory, repository, Color.hsv(flies[i].hue, 0.6f, 1f), bloom.value, onOpen = { onOpen(memory) }, onRelease = ::release)
                }
            }
        }
    }
}

/** Where the jar sits on screen, and its own space (0…1 inside the glass) mapped onto it. */
private class JarGeometry(size: Size) {
    val w = size.width
    val h = size.height
    val jarW = min(w * 0.74f, h * 0.44f)
    val jarH = jarW * 1.28f
    val cx = w / 2
    val bottom = h * 0.78f
    val top = bottom - jarH
    val left = cx - jarW / 2
    val right = cx + jarW / 2
    val neckW = jarW * 0.56f
    val neckTop = top + jarH * 0.04f
    val neckBottom = top + jarH * 0.11f
    val pad = jarW * 0.06f
    val innerTop = neckBottom
    val innerBottom = bottom - pad * 0.6f
    val body: Path = Path().apply {
        val shoulder = top + jarH * 0.25f
        val r = jarW * 0.2f
        val s = jarH * 0.08f
        moveTo(cx - neckW / 2, neckTop)
        lineTo(cx - neckW / 2, neckBottom)
        cubicTo(cx - neckW / 2, neckBottom + s, left, shoulder - s, left, shoulder)
        lineTo(left, bottom - r)
        quadraticTo(left, bottom, left + r, bottom)
        lineTo(right - r, bottom)
        quadraticTo(right, bottom, right, bottom - r)
        lineTo(right, shoulder)
        cubicTo(right, shoulder - s, cx + neckW / 2, neckBottom + s, cx + neckW / 2, neckBottom)
        lineTo(cx + neckW / 2, neckTop)
        close()
    }

    fun x(u: Float) = left + pad + u * (jarW - 2 * pad)
    fun y(v: Float) = innerTop + v * (innerBottom - innerTop)
    fun u(px: Float) = ((px - left - pad) / (jarW - 2 * pad)).coerceIn(0f, 1f)
    fun v(py: Float) = ((py - innerTop) / (innerBottom - innerTop)).coerceIn(0f, 1f)
}

private fun Path.contains(p: Offset): Boolean = getBounds().contains(p)

/** A soft round glow, white, to be tinted per firefly (made once per size). */
private fun glowSprite(): ImageBitmap {
    val n = 96
    val bitmap = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.RadialGradient(n / 2f, n / 2f, n / 2f, intArrayOf(0xFFFFFFFF.toInt(), 0x66FFFFFF, 0x1AFFFFFF, 0x00FFFFFF),
            floatArrayOf(0f, 0.18f, 0.5f, 1f), android.graphics.Shader.TileMode.CLAMP)
    }
    android.graphics.Canvas(bitmap).drawCircle(n / 2f, n / 2f, n / 2f, paint)
    return bitmap.asImageBitmap()
}

private fun DrawScope.drawGlow(sprite: ImageBitmap, at: Offset, radius: Float, alpha: Float, tint: ColorFilter) {
    if (alpha <= 0.01f) return
    val k = radius * 2 / sprite.width
    withTransform({ translate(at.x, at.y); scale(k, k, Offset.Zero) }) {
        drawImage(sprite, Offset(-sprite.width / 2f, -sprite.height / 2f), alpha = alpha.coerceIn(0f, 1f), colorFilter = tint)
    }
}

/** The jar: its light on the ground, the glass, the fireflies inside, the highlights, the rim, the twine and the lid. */
private fun DrawScope.drawJar(g: JarGeometry, swarm: JarSwarm, flies: List<Firefly>, tints: List<ColorFilter>, sprite: ImageBitmap,
    now: Long, rest: Float, chosen: Int?, lid: Float) {
    var total = 0f
    val lights = FloatArray(flies.size) { i -> fireflyLight(flies[i], now, rest).also { total += it } }
    val warmth = (total / 14f).coerceIn(0.15f, 1f)
    // A shadow under the jar and a pool of its light on the ground.
    drawOval(Color(0x88000000), Offset(g.left - g.jarW * 0.05f, g.bottom - g.jarW * 0.05f), Size(g.jarW * 1.1f, g.jarW * 0.16f))
    drawOval(Brush.radialGradient(listOf(Color(0xFFFFD36E).copy(alpha = 0.32f * warmth), Color.Transparent), Offset(g.cx, g.bottom),
        g.jarW * 0.95f), Offset(g.cx - g.jarW * 0.95f, g.bottom - g.jarW * 0.18f), Size(g.jarW * 1.9f, g.jarW * 0.36f))
    // The glass, faintly there, lit from inside.
    drawPath(g.body, Color(0x0FFFFFFF))
    clipPath(g.body) {
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE9A8).copy(alpha = 0.22f * warmth), Color.Transparent),
            Offset(g.cx, g.y(0.62f)), g.jarW * 0.7f), g.jarW * 0.7f, Offset(g.cx, g.y(0.62f)))
        val dp = density
        for (i in flies.indices) {
            if (i == chosen) continue
            val at = Offset(g.x(swarm.x[i]), g.y(swarm.y[i]))
            val l = lights[i]
            drawGlow(sprite, at, (16f + 30f * l) * dp, 0.35f + 0.65f * l, tints[i])
            drawGlow(sprite, at, (5f + 6f * l) * dp, 0.6f + 0.4f * l, tints[i])
            drawCircle(Color(0xFFFFFBE6), (1.6f + 1.6f * l) * dp, at, alpha = (0.5f + 0.5f * l))
        }
        // The curve of the glass: a bright band on the left, a thin one on the right, a darker base.
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color(0x30FFFFFF), Color.Transparent), g.left + g.jarW * 0.06f,
            g.left + g.jarW * 0.2f), Offset(g.left, g.top), Size(g.jarW, g.jarH))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x22000000)), g.bottom - g.jarH * 0.12f, g.bottom),
            Offset(g.left, g.bottom - g.jarH * 0.12f), Size(g.jarW, g.jarH * 0.12f))
    }
    val dp = density
    drawLine(Color(0x40FFFFFF), Offset(g.right - g.jarW * 0.09f, g.top + g.jarH * 0.32f), Offset(g.right - g.jarW * 0.09f, g.top + g.jarH * 0.62f),
        2.5f * dp, StrokeCap.Round)
    drawPath(g.body, Color(0x66FFFFFF), style = Stroke(1.6f * dp))
    // The rim and a twine knot under it.
    val rimW = g.neckW * 1.1f
    val rimH = 9f * dp
    drawRoundRect(Color(0x55FFFFFF), Offset(g.cx - rimW / 2, g.neckTop - rimH / 2), Size(rimW, rimH), CornerRadius(rimH / 2))
    drawRoundRect(Color(0x99FFFFFF), Offset(g.cx - rimW / 2, g.neckTop - rimH / 2), Size(rimW, rimH), CornerRadius(rimH / 2), style = Stroke(1.2f * dp))
    val twineY = (g.neckTop + g.neckBottom) / 2 + 2 * dp
    drawLine(Color(0xFFC9A46A), Offset(g.cx - g.neckW / 2, twineY), Offset(g.cx + g.neckW / 2, twineY + 2 * dp), 2.4f * dp, StrokeCap.Round)
    // A small bow: two loops and two tails.
    val knot = Offset(g.cx + g.neckW * 0.3f, twineY + 1.5f * dp)
    val twine = Color(0xFFC9A46A)
    drawOval(twine, knot + Offset(-11 * dp, -5 * dp), Size(10 * dp, 7 * dp), style = Stroke(1.8f * dp))
    drawOval(twine, knot + Offset(1 * dp, -5 * dp), Size(10 * dp, 7 * dp), style = Stroke(1.8f * dp))
    drawLine(twine, knot, knot + Offset(-5 * dp, 13 * dp), 1.8f * dp, StrokeCap.Round)
    drawLine(twine, knot, knot + Offset(4 * dp, 14 * dp), 1.8f * dp, StrokeCap.Round)
    drawCircle(Color(0xFFB08A52), 2.6f * dp, knot)
    // The cork lid: lifts and tips open when a firefly is taken out.
    val lidW = g.neckW * 0.96f
    val lidH = g.jarH * 0.085f
    val lidLeft = g.cx - lidW / 2
    val lidTop = g.neckTop - rimH / 2 - lidH + 2 * dp
    translate(lid * g.jarW * 0.18f, -lid * g.jarH * 0.14f) {
        rotate(lid * 24f, Offset(lidLeft + lidW, lidTop + lidH)) {
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB98A57), Color(0xFF8A6038)), lidTop, lidTop + lidH), Offset(lidLeft, lidTop),
                Size(lidW, lidH), CornerRadius(5 * dp))
            for (k in 1..3) {
                val yy = lidTop + lidH * k / 4f
                drawLine(Color(0x337A4E28), Offset(lidLeft + 6 * dp, yy), Offset(lidLeft + lidW - 6 * dp, yy + (k % 2) * dp), 1.2f * dp)
            }
            drawRoundRect(Color(0x33FFFFFF), Offset(lidLeft + 4 * dp, lidTop + 2 * dp), Size(lidW - 8 * dp, 3 * dp), CornerRadius(2 * dp))
        }
    }
}

/** The firefly taken out: out of the jar's mouth on a curve, above the jar, then it blooms (the card takes over). */
private fun DrawScope.drawCaught(g: JarGeometry, f: Firefly, tint: ColorFilter, sprite: ImageBitmap, start: FloatArray, p: Float,
    bloom: Float, now: Long) {
    val from = Offset(g.x(start[0]), g.y(start[1]))
    val mouth = Offset(g.cx, g.neckTop - g.jarH * 0.05f)
    val to = Offset(g.cx, g.h * 0.42f)
    // Two curves: up to the mouth, then out and up with a little loop to the side.
    val at = if (p < 0.5f) bezier(from, Offset(from.x, (from.y + mouth.y) / 2), mouth, p / 0.5f)
    else bezier(mouth, Offset(g.cx + g.jarW * 0.45f, mouth.y - g.jarH * 0.25f), to, (p - 0.5f) / 0.5f)
    val dp = density
    val pulse = 0.85f + 0.15f * sin(now / 120f)
    val r = (16f + 30f * p + 120f * bloom) * dp * pulse
    drawGlow(sprite, at, r, (1f - bloom * 0.6f), tint)
    drawCircle(Color(0xFFFFFBE6), (2.5f + 2f * p) * dp * (1 - bloom), at)
    // A trail of sparks behind it while it flies.
    if (p in 0.05f..0.98f && bloom < 0.1f) for (k in 1..5) {
        val back = (p - k * 0.035f).coerceAtLeast(0f)
        val b = if (back < 0.5f) bezier(from, Offset(from.x, (from.y + mouth.y) / 2), mouth, back / 0.5f)
        else bezier(mouth, Offset(g.cx + g.jarW * 0.45f, mouth.y - g.jarH * 0.25f), to, (back - 0.5f) / 0.5f)
        drawCircle(Color(0xFFFFF1B8), (2.2f - k * 0.3f) * dp, b, alpha = 0.6f - k * 0.1f)
    }
}

private fun bezier(a: Offset, c: Offset, b: Offset, t: Float): Offset {
    val u = 1 - t
    return Offset(u * u * a.x + 2 * u * t * c.x + t * t * b.x, u * u * a.y + 2 * u * t * c.y + t * t * b.y)
}

/** The night behind the jar: a moon, far stars, reeds; drawn once, never per frame. */
@Composable
private fun NightSky(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val moon = Offset(w * 0.8f, h * 0.16f)
        drawCircle(Brush.radialGradient(listOf(Color(0x40FFF1C8), Color.Transparent), moon, w * 0.4f), w * 0.4f, moon)
        // A full moon with soft grey seas.
        drawCircle(Color(0xFFFFF4D6), w * 0.05f, moon)
        drawCircle(Color(0x22806A50), w * 0.016f, moon + Offset(-w * 0.014f, -w * 0.01f))
        drawCircle(Color(0x1A806A50), w * 0.011f, moon + Offset(w * 0.018f, w * 0.014f))
        drawCircle(Color(0x14806A50), w * 0.008f, moon + Offset(-w * 0.004f, w * 0.022f))
        val r = Random(11)
        repeat(160) {
            drawCircle(Color.White.copy(alpha = 0.06f + r.nextFloat() * 0.4f), 0.6f + r.nextFloat() * 1.4f,
                Offset(r.nextFloat() * w, r.nextFloat() * h * 0.7f))
        }
        // A low hill and reeds, darker than the night.
        val ground = h * 0.8f
        drawRect(Brush.verticalGradient(listOf(Color(0xFF07101E), Color(0xFF02050A)), ground, h), Offset(0f, ground), Size(w, h - ground))
        val blades = Random(5)
        repeat(70) {
            val x = blades.nextFloat() * w
            val tall = h * (0.05f + blades.nextFloat() * 0.12f)
            val bend = (blades.nextFloat() - 0.5f) * w * 0.08f
            val path = Path().apply {
                moveTo(x - 3f, ground + 6f)
                quadraticTo(x + bend * 0.4f, ground - tall * 0.5f, x + bend, ground - tall)
                quadraticTo(x + bend * 0.4f + 2f, ground - tall * 0.5f, x + 3f, ground + 6f)
                close()
            }
            drawPath(path, Color(0xFF050B16))
        }
    }
}

/** The card a firefly blooms into: the photo in its glow, the day and place, open or let it go. */
@Composable
private fun MemoryBloom(memory: Memory, repository: MemoryRepository, glow: Color, bloom: Float, onOpen: () -> Unit, onRelease: () -> Unit) {
    val px = with(LocalDensity.current) { 320.dp.roundToPx() }
    val thumb = rememberThumbnail(repository.photo(memory), px)
    Column(Modifier.widthIn(max = 340.dp).fillMaxWidth(0.82f)
        .graphicsLayer { val s = 0.3f + 0.7f * bloom; scaleX = s; scaleY = s; alpha = bloom.coerceIn(0f, 1f) }
        .clip(RoundedCornerShape(28.dp)).background(Color(0xFF101A2E)).border(1.5.dp, glow.copy(alpha = 0.7f), RoundedCornerShape(28.dp))
        .pointerInput(Unit) { detectTapGestures { } }.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 5f).clip(RoundedCornerShape(20.dp)).background(Color(0xFF1B2740))) {
            thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, glow.copy(alpha = 0.18f)))))
        }
        Text(memory.title ?: stringResource(R.string.timeline_untitled), color = Color.White, style = MoriTypography.body,
            fontWeight = FontWeight.SemiBold, maxLines = 2)
        val day = DateTimeFormatter.ofPattern("dd/MM/yyyy").format(Instant.ofEpochMilli(memory.createdAtMillis).atZone(ZoneId.systemDefault()))
        Text(listOfNotNull(day, memory.placeName).joinToString(" · "), color = Color(0xB3FFFFFF), style = MoriTypography.caption, maxLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.jar_release), Modifier.weight(1f).guideAnchor(R.string.jar_release).clip(CircleShape).background(Color(0x22FFFFFF))
                .clickable(role = Role.Button, onClick = onRelease).padding(vertical = 11.dp), color = Color.White,
                style = MoriTypography.caption, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text(stringResource(R.string.jar_open), Modifier.weight(1f).guideAnchor(R.string.jar_open).clip(CircleShape).background(glow)
                .clickable(role = Role.Button, onClick = onOpen).padding(vertical = 11.dp), color = Color(0xFF2A2000),
                style = MoriTypography.caption, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(2.dp))
    }
}
