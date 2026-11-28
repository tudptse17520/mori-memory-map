package com.mori.memorymap.feature.onboarding

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriBrandLogo
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.PiecePose
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.designsystem.drawLogoAssembly
import kotlin.math.PI
import kotlin.math.sin

internal const val FIRST_FILM_MILLIS = 8_900f
private val filmInk = Color(0xFFE9EEFF)
private val filmAir = Color(0xFFABB9FF)
private val filmRose = Color(0xFFF5A8AB)
private val filmGold = Color(0xFFFFDC9E)

internal fun filmWindow(t: Float, start: Float, end: Float): Float =
    ((t - start) / (end - start)).coerceIn(0f, 1f)

private enum class FilmScene(val start: Float, val end: Float, val title: Int) {
    Camera(1_550f, 3_650f, R.string.film_capture),
    Map(3_380f, 5_600f, R.string.film_map),
    Friends(5_350f, 7_520f, R.string.film_friends);

    fun opacity(t: Float): Float = LinearOutSlowInEasing.transform(filmWindow(t, start, start + 350f)) *
        (1f - FastOutLinearInEasing.transform(filmWindow(t, end - 380f, end)))
}

@Composable
internal fun MoriFirstFilm(onFinish: () -> Unit, onSkip: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val motionScale = animatorScale()
    val finish by rememberUpdatedState(onFinish)
    var playhead by rememberSaveable { mutableFloatStateOf(0f) }
    val activeScene by remember { derivedStateOf { FilmScene.entries.lastOrNull { it.opacity(playhead) > .55f } } }
    LaunchedEffect(lifecycle, motionScale) {
        if (motionScale == 0f) {
            finish()
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var previous = withFrameMillis { it }
            while (playhead < FIRST_FILM_MILLIS) {
                withFrameMillis { now ->
                    playhead += (now - previous).coerceIn(0, 72).toFloat()
                    previous = now
                }
            }
            finish()
        }
    }

    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF121635))) {
            Canvas(Modifier.matchParentSize()) { drawFilmSky(playhead) }
            val cardWidth = minOf(maxWidth * .78f, maxHeight * .53f, 356.dp)
            val logoSize = minOf(cardWidth * .37f, 127.dp)
            Canvas(Modifier.align(Alignment.Center).size(logoSize)) {
                val t = playhead
                if (t < 1_780f || t > 7_365f && t < 8_480f) {
                    val pose = if (t < 1_780f) filmCharacterPose(t) else launchLogoPose(t - 7_365f)
                    if (pose.art < 1f) drawLogoAssembly(pose, plus = false, reach = 1.35f)
                    val eyes = filmWindow(t, 710f, 1_035f) * (1f - filmWindow(t, 1_410f, 1_655f))
                    if (eyes > 0f && t < 1_780f) {
                        drawFilmEyes(pose.left, .32f, eyes)
                        drawFilmEyes(pose.right, .71f, eyes)
                    }
                }
            }
            for (scene in FilmScene.entries) {
                Column(Modifier.align(Alignment.Center).width(cardWidth).graphicsLayer {
                    val t = playhead
                    val enter = LinearOutSlowInEasing.transform(filmWindow(t, scene.start, scene.start + 480f))
                    alpha = scene.opacity(t)
                    translationY = (1f - enter) * 32.dp.toPx()
                    scaleX = .91f + .09f * enter
                    scaleY = scaleX
                    rotationZ = (1f - enter) * -3.8f
                }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Canvas(Modifier.width(cardWidth).aspectRatio(1.08f)) { drawFilmCard(scene, playhead) }
                    Text(stringResource(scene.title), Modifier.then(if (scene == activeScene) Modifier else Modifier.clearAndSetSemantics {}),
                        color = filmInk, style = MoriTypography.h2, textAlign = TextAlign.Center)
                }
            }
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)) {
                MoriBrandLogo(Modifier.size(logoSize).graphicsLayer {
                    val opening = filmWindow(playhead, 90f, 265f) * (1f - filmWindow(playhead, 370f, 645f))
                    alpha = maxOf(opening, LinearOutSlowInEasing.transform(filmWindow(playhead, 8_195f, 8_490f)))
                    val bounce = sin(PI.toFloat() * filmWindow(playhead, 8_140f, 8_680f)) * .055f
                    scaleX = 1f + bounce
                    scaleY = scaleX
                })
            }
            Text(stringResource(R.string.brand_name), Modifier.align(Alignment.Center)
                .graphicsLayer {
                    val reveal = filmWindow(playhead, 8_250f, 8_710f)
                    alpha = reveal
                    translationY = logoSize.toPx() * .77f + (1f - reveal) * 10.dp.toPx()
                }, color = filmInk, style = MoriTypography.h1)
            val skip = stringResource(R.string.onboarding_skip)
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)
                .clip(CircleShape).background(Color.White.copy(alpha = .08f))
                .heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onSkip)
                .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(skip, color = filmInk, style = MoriTypography.caption)
                Canvas(Modifier.size(16.dp)) {
                    val w = size.width
                    drawPath(Path().apply {
                        moveTo(w * .23f, w * .18f); lineTo(w * .69f, w * .5f); lineTo(w * .23f, w * .82f); close()
                    }, filmAir)
                    drawLine(filmAir, Offset(w * .79f, w * .19f), Offset(w * .79f, w * .81f), w * .11f, StrokeCap.Round)
                }
            }
        }
    }
}

private fun DrawScope.drawFilmEyes(piece: PiecePose, x: Float, alpha: Float) {
    val u = size.minDimension
    translate(piece.dx * u, piece.dy * u) {
        rotate(piece.turn, center) {
            scale(piece.scale, pivot = center) {
                repeat(2) { eye ->
                    drawCircle(Color(0xFF303967), u * .013f,
                        Offset((x + (eye - .5f) * .058f) * u, .396f * u), alpha = alpha)
                }
            }
        }
    }
}

private fun DrawScope.drawFilmSky(t: Float) {
    val w = size.width
    val h = size.height
    val c = Offset(w * .54f, h * .46f)
    drawRect(Brush.verticalGradient(listOf(Color(0xFF121634), Color(0xFF202754), Color(0xFF312945))))
    val glow = c + Offset(w * .14f * sin(t / 2_300f), 0f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF585FA6).copy(alpha = .48f), Color.Transparent), glow, w * .69f), w * .69f, glow)
    for (index in 0..11) {
        val x = w * (.01f + ((index * 37 + 9) % 100) / 100f)
        val y = h * (.10f + ((index * 19 + 4) % 83) / 100f)
        val light = .19f + .19f * sin(t / 700f + index)
        drawCircle(filmAir.copy(alpha = light), (1.2f + index % 3 * .3f).dp.toPx(), Offset(x, y))
    }
    for (index in 0..6) {
        val y = h * (.74f + index * .042f)
        drawPath(Path().apply {
            moveTo(-w * .03f, y + h * .18f)
            cubicTo(w * .30f, y - h * .18f, w * .69f, y + h * .24f, w * 1.05f, y - h * .18f)
        }, filmAir.copy(alpha = .10f), style = Stroke(1.dp.toPx()))
    }
}

private fun DrawScope.drawFilmCard(scene: FilmScene, t: Float) {
    val w = size.width
    val h = size.height
    val u = size.minDimension
    val radius = .11f * u
    val frame = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, CornerRadius(radius))) }
    drawRoundRect(Color(0x9A080B21), Offset(0f, u * .03f), size, CornerRadius(radius))
    clipPath(frame) {
        when (scene) {
            FilmScene.Camera -> drawFilmCamera(t)
            FilmScene.Map -> drawFilmMap(t)
            FilmScene.Friends -> drawFilmFriends(t)
        }
    }
    drawRoundRect(filmAir.copy(alpha = .6f), cornerRadius = CornerRadius(radius), style = Stroke(1.dp.toPx()))
}

private fun DrawScope.drawFilmCamera(t: Float) {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF574E9E), Color(0xFFD7889E), filmGold)))
    val sun = Offset(w * .69f, h * .33f)
    drawCircle(filmGold, size.minDimension * .12f, sun)
    drawCircle(filmGold.copy(alpha = .21f), size.minDimension * .17f, sun)
    for (hill in 0..2) {
        val y = h * (.48f + hill * .16f)
        drawPath(Path().apply {
            moveTo(0f, y + h * .12f)
            cubicTo(w * .34f, y - h * (.18f + hill * .06f), w * .64f, y + h * .25f, w, y - h * .03f)
            lineTo(w, h); lineTo(0f, h); close()
        }, listOf(Color(0xFF8C77B4), Color(0xFF595A98), Color(0xFF36376A))[hill])
    }
    val inset = w * .12f
    val corner = w * .12f
    for (sx in listOf(-1, 1)) for (sy in listOf(-1, 1)) {
        val b = Offset(if (sx > 0) inset else w - inset, if (sy > 0) inset else h - inset)
        drawPath(Path().apply {
            moveTo(b.x, b.y + sy * corner); lineTo(b.x, b.y); lineTo(b.x + sx * corner, b.y)
        }, filmInk, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
    val snap = filmWindow(t, 2_730f, 3_200f)
    if (snap > 0f && snap < 1f) drawRect(filmGold.copy(alpha = sin(PI.toFloat() * snap) * .22f))
}

private fun DrawScope.drawFilmMap(t: Float) {
    val w = size.width
    val h = size.height
    val u = size.minDimension
    drawRect(Color(0xFFE1E3F0))
    drawPath(Path().apply {
        moveTo(-w * .1f, h * .8f); cubicTo(w * .30f, h * .87f, w * .29f, h * .15f, w * 1.07f, h * .28f)
    }, Color(0xFF9BCCD7), style = Stroke(u * .14f))
    for (road in 0..5) {
        val y = h * (.12f + road * .17f)
        drawLine(Color(0xFFFAF9FE), Offset(0f, y), Offset(w, y + h * .1f), u * .016f, StrokeCap.Round)
        val x = w * (.1f + road * .18f)
        drawLine(Color(0xFFC1C9DF), Offset(x, 0f), Offset(x - w * .12f, h), u * .009f)
    }
    val trail = listOf(Offset(w * .13f, h * .75f), Offset(w * .34f, h * .60f), Offset(w * .50f, h * .7f), Offset(w * .72f, h * .43f))
    val progress = LinearOutSlowInEasing.transform(filmWindow(t, 3_580f, 4_850f)) * trail.lastIndex
    for (index in 0 until trail.lastIndex) {
        val a = trail[index]
        val b = trail[index + 1]
        val fraction = (progress - index).coerceIn(0f, 1f)
        if (fraction != 0f) drawLine(Color(0xFF4B52B5), a, a + (b - a) * fraction, u * .018f, StrokeCap.Round)
    }
    val show = LinearOutSlowInEasing.transform(filmWindow(t, 4_700f, 5_050f))
    val point = trail.last() - Offset(0f, u * .08f)
    drawPath(Path().apply {
        moveTo(point.x - u * .073f, point.y + u * .03f)
        lineTo(point.x, point.y + u * .09f); lineTo(point.x + u * .073f, point.y + u * .03f); close()
    }, Color(0xFF444FB3), alpha = show)
    drawCircle(Color(0xFF444FB3), u * .084f, point, alpha = show)
    drawCircle(filmGold, u * .031f, point, alpha = show)
}

private fun DrawScope.drawFilmFriends(t: Float) {
    val w = size.width
    val h = size.height
    val u = size.minDimension
    drawRect(Brush.linearGradient(listOf(Color(0xFF7F77B2), Color(0xFF534F92), Color(0xFF393361))))
    for (index in 0..2) {
        val shift = LinearOutSlowInEasing.transform(filmWindow(t, 5_520f + index * 150f, 6_380f + index * 110f))
        val c = Offset(w * (.24f + .26f * index), h * (.56f - .15f * (index % 2)) + u * .17f * (1f - shift))
        rotate(-11f + index * 11f, c) {
            drawRoundRect(Color(0xFFECE9F9), c - Offset(u * .12f, u * .16f), Size(u * .24f, u * .32f), CornerRadius(u * .055f), alpha = shift)
            val ink = listOf(filmRose, filmAir, filmGold)[index]
            drawCircle(ink, u * .052f, c - Offset(0f, u * .037f), alpha = shift)
            drawRoundRect(ink, c + Offset(-u * .083f, u * .028f), Size(u * .166f, u * .068f), CornerRadius(u * .038f), alpha = shift)
        }
    }
    val flicker = sin(PI.toFloat() * filmWindow(t, 6_100f, 7_400f)).coerceAtLeast(0f)
    val glint = Offset(w * .75f, h * .26f)
    drawLine(filmGold, glint - Offset(u * .03f, 0f), glint + Offset(u * .03f, 0f), u * .012f, StrokeCap.Round, alpha = flicker)
    drawLine(filmGold, glint - Offset(0f, u * .03f), glint + Offset(0f, u * .03f), u * .012f, StrokeCap.Round, alpha = flicker)
}
