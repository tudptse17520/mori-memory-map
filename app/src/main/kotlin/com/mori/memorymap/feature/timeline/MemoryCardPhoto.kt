package com.mori.memorymap.feature.timeline

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.designsystem.moriSkeleton
import com.mori.memorymap.feature.capture.prefetchMemoryThumbnail
import com.mori.memorymap.feature.capture.rememberMemoryThumbnail
import com.mori.memorymap.feature.memory.Memory
import java.io.File
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Card/Memory/Large's photo is 174 high (Figma 10:193). */
internal val CardPhotoHeight = 174.dp

/** Cards ahead of the visible ones whose photos are prepared while scrolling, and behind for scrolling back. */
private const val PREFETCH_AHEAD = 4
private const val PREFETCH_BEHIND = 2
private const val FADE_IN_MILLIS = 220

/** The pixels a card photo needs: the card's width, and its band's shape (the photo is cropped to it). */
@Immutable
internal data class CardPhotoSpec(val widthPx: Int, val aspect: Float)

@Composable
internal fun rememberCardPhotoSpec(): CardPhotoSpec {
    val density = LocalDensity.current
    val width = with(density) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val height = with(density) { CardPhotoHeight.roundToPx() }
    return remember(width, height) { CardPhotoSpec(width, width.toFloat() / height) }
}

/**
 * The card's photo. Only the band the card shows is decoded (UI20.F scrolling fix: about a third of the pixels of the
 * whole photo), and a photo that arrives after the card is on screen fades in over the placeholder instead of popping.
 */
@Composable
internal fun MemoryCardPhoto(memory: Memory, photo: (Memory) -> File?, modifier: Modifier) {
    val spec = rememberCardPhotoSpec()
    val thumbnail = rememberMemoryThumbnail(memory, photo, spec.widthPx, hardware = false, cropAspect = spec.aspect)
    val bitmap = thumbnail.bitmap
    val moving = animatorScale() != 0f
    // A photo already in memory when the card appears is shown as it is; only a late one fades.
    val reveal = remember(memory.id) { Animatable(if (bitmap != null || !moving) 1f else 0f) }
    LaunchedEffect(bitmap != null) { if (bitmap != null && reveal.value < 1f) reveal.animateTo(1f, tween(FADE_IN_MILLIS, easing = MoriMotion.EmphasizedDecelerate)) }
    Box(modifier) {
        if (bitmap == null || reveal.value < 1f) {
            // UI17 F: a moving placeholder only while an existing photo decodes; a missing one stays still.
            Box(Modifier.fillMaxSize().then(if (thumbnail.loading || bitmap != null) Modifier.moriSkeleton() else Modifier.background(MoriColorPrimitives.softWarm)))
        }
        if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { alpha = reveal.value }, contentScale = ContentScale.Crop)
    }
}

/**
 * Prepares the photos of the cards just past the visible ones, so a card scrolled in finds its photo ready. [memories]
 * are the list's memories in order; the list's item keys must be their ids. Stops when the list leaves the screen.
 */
@Composable
internal fun PrefetchCardPhotos(listState: LazyListState, memories: List<Memory>, photo: (Memory) -> File?) {
    val spec = rememberCardPhotoSpec()
    val all by rememberUpdatedState(memories)
    LaunchedEffect(listState, spec) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String } }
            .distinctUntilChanged()
            .collectLatest { keys ->
                val list = all
                val shown = keys.mapNotNull { key -> list.indexOfFirst { it.id == key }.takeIf { it >= 0 } }
                if (shown.isEmpty()) return@collectLatest
                val next = (shown.max() + 1..shown.max() + PREFETCH_AHEAD) + (shown.min() - PREFETCH_BEHIND until shown.min())
                coroutineScope {
                    for (index in next) list.getOrNull(index)?.let { memory ->
                        launch { prefetchMemoryThumbnail(memory, photo, spec.widthPx, hardware = false, cropAspect = spec.aspect) }
                    }
                }
            }
    }
}

private operator fun IntRange.plus(other: IntRange): List<Int> = toList() + other.toList()
