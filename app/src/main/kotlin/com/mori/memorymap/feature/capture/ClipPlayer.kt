package com.mori.memorymap.feature.capture

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.rememberPresentationState
import java.io.File

/**
 * Plays a clip from the app's private storage (Media3, Apache-2.0): it starts when shown, pauses with the screen and
 * is released when it leaves. [playing] false holds it on its current frame. The frames go to a SurfaceView, so a
 * playing clip costs the app's renderer nothing; until the first frame arrives the box stays dark.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun ClipPlayer(file: File, modifier: Modifier, contentScale: ContentScale = ContentScale.Crop,
                        loop: Boolean = true, playing: Boolean = true, onEnded: () -> Unit = {}) {
    val context = LocalContext.current
    val player = remember(file) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            prepare()
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) onEnded()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(playing) {
        if (playing && player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        player.playWhenReady = playing
    }
    LifecycleResumeEffect(player) {
        player.playWhenReady = playing
        onPauseOrDispose { player.pause() }
    }
    val presentation = rememberPresentationState(player)
    Box(modifier.clipToBounds().background(Color.Black)) {
        PlayerSurface(player, Modifier.resizeWithContentScale(contentScale, presentation.videoSizeDp),
            surfaceType = SURFACE_TYPE_SURFACE_VIEW)
        if (presentation.coverSurface) Box(Modifier.matchParentSize().background(Color.Black))
    }
}
