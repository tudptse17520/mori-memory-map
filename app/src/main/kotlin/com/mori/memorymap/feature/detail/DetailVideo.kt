package com.mori.memorymap.feature.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.feature.capture.ClipPlayer
import com.mori.memorymap.feature.capture.clipLabel
import java.io.File

/**
 * A video memory in Detail (owner request 2026-11-12: "bấm vô là video mình đã quay"). Over the photo (its first frame)
 * a play disc invites a tap, with two rings rippling out once and the clip's length; a tap plays the video in place
 * (Media3, a SurfaceView: no cost to the app's drawing), a tap on the playing video pauses or resumes it, and at the
 * end the play disc comes back to watch it again.
 */
@Composable
internal fun DetailVideo(file: File, millis: Long?, modifier: Modifier) {
    var started by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    val play = stringResource(R.string.capture_video_play)
    val pause = stringResource(R.string.capture_video_pause)
    Box(modifier.clickable(role = Role.Button, onClickLabel = if (playing) pause else play) {
        if (!started) started = true
        playing = !playing
    }) {
        if (started) ClipPlayer(file, Modifier.fillMaxSize(), loop = false, playing = playing, onEnded = { playing = false })
        AnimatedVisibility(!playing, Modifier.align(Alignment.Center), enter = fadeIn() + scaleIn(initialScale = 0.7f),
            exit = fadeOut() + scaleOut(targetScale = 1.2f)) {
            PlayDisc()
        }
        if (millis != null && !playing) {
            Text(clipLabel(millis), Modifier.align(Alignment.BottomStart).padding(12.dp)
                .background(Color.Black.copy(alpha = 0.45f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp)
                .clearAndSetSemantics { }, color = Color.White, style = MoriTypography.caption)
        }
    }
}

/** A frosted play disc with two rings rippling out once when it appears (then still). */
@Composable
private fun PlayDisc() {
    val moving = animatorScale() != 0f
    val ripple = remember { Animatable(if (moving) 0f else 1f) }
    LaunchedEffect(Unit) { if (ripple.value < 1f) ripple.animateTo(1f, tween(1_400)) }
    Canvas(Modifier.size(120.dp).clearAndSetSemantics { }) {
        val c = center
        val r = 30.dp.toPx()
        for (k in 0 until 2) {
            val p = ((ripple.value - k * 0.3f) / 0.7f).coerceIn(0f, 1f)
            if (p > 0f && p < 1f) drawCircle(Color.White.copy(alpha = 0.5f * (1f - p)), r + p * 28.dp.toPx(), c,
                style = Stroke(2.dp.toPx()))
        }
        drawCircle(Color.White.copy(alpha = 0.9f), r, c)
        val tri = Path().apply {
            moveTo(c.x - 8.dp.toPx(), c.y - 13.dp.toPx())
            lineTo(c.x + 14.dp.toPx(), c.y)
            lineTo(c.x - 8.dp.toPx(), c.y + 13.dp.toPx())
            close()
        }
        drawPath(tri, MoriColorPrimitives.warm)
    }
}
