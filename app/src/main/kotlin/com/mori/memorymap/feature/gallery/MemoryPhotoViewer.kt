package com.mori.memorymap.feature.gallery

import com.mori.memorymap.designsystem.MoriSheetButton
import com.mori.memorymap.designsystem.MoriBottomSheet
import com.mori.memorymap.feature.onboarding.guideAnchor
import com.mori.memorymap.feature.onboarding.GuideKind
import android.graphics.Bitmap
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriPalette
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.moriPress
import com.mori.memorymap.feature.capture.rememberThumbnail
import com.mori.memorymap.feature.capture.prefetchThumbnail
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.formatCaptureDay
import com.mori.memorymap.feature.memory.formatCaptureTime
import java.io.File
import kotlin.math.absoluteValue
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Neighbouring photos in the viewer carousel: smaller and dimmer, so the current one stands forward. */
private const val SIDE_SCALE = 0.86f
private const val SIDE_ALPHA = 0.45f

/** How far page [page] is from the centre of [pager] (0 = current, 1 = one page away), counting a swipe in progress. */
internal fun pageDistance(pager: PagerState, page: Int): Float =
    ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)

/**
 * The photo viewer (Figma 21:151 family, redesigned for UI20 on the owner's request): the current photo, blurred, is the
 * room's light; the photo itself sits in a rounded card with its own proportions (never stretched edge to edge); the
 * neighbours peek in a depth carousel; glass controls on top; a dark glass panel with the time, the place and three
 * round actions below. Pinch / double tap zooms inside the card. Animator scale 0 makes every movement instant.
 */
@Composable
internal fun MemoryPhotoViewerScreen(vm: MemoryPhotosViewModel, onBack: () -> Unit,
    onShare: suspend (Memory, File) -> Boolean, friends: com.mori.memorymap.feature.friends.FriendsRepository? = null) {
    val s by vm.state.collectAsState()
    val memory = s.memory
    val pager = rememberPagerState(initialPage = maxOf(0, s.photos.indexOfFirst { it.name == s.selected }), pageCount = { s.photos.size })
    val scope = rememberCoroutineScope()
    var reactions by rememberSaveable { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(false) }
    var shareFailed by remember { mutableStateOf(false) }
    val feelings by MemoryFeelings.of(androidx.compose.ui.platform.LocalContext.current).all.collectAsState()
    val activity = LocalActivity.current
    val dark = MoriPalette.dark
    // Light bar icons over the dark room; the palette's own icons come back on leaving.
    DisposableEffect(activity, dark) {
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.isAppearanceLightStatusBars = false; controller?.isAppearanceLightNavigationBars = false
        onDispose {
            controller?.isAppearanceLightStatusBars = !MoriPalette.dark
            controller?.isAppearanceLightNavigationBars = !MoriPalette.dark
        }
    }
    LifecycleResumeEffect(vm) { vm.recheck(); onPauseOrDispose { } }
    LaunchedEffect(pager, s.photos) {
        val initial = s.photos.indexOfFirst { it.name == vm.state.value.selected }
        if (initial >= 0) pager.scrollToPage(initial)
        snapshotFlow { pager.currentPage }.distinctUntilChanged().collect { index -> s.photos.getOrNull(index)?.let { vm.select(it.name) } }
    }
    LaunchedEffect(pager, s.photos) {
        snapshotFlow { pager.currentPage }.distinctUntilChanged().collectLatest { index ->
            coroutineScope {
                for (next in listOf(index - 1, index + 1)) s.photos.getOrNull(next)?.file?.let { file ->
                    launch { prefetchThumbnail(file, 1440); prefetchThumbnail(file, 160) }
                }
            }
        }
    }
    val current = s.photos.getOrNull(pager.currentPage)
    Box(Modifier.fillMaxSize().background(MoriColorPrimitives.viewerBackground)) {
        AmbientLight(current?.file)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassCircle(R.drawable.detail_icon_back, stringResource(R.string.detail_back), onBack)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.photos_position, if (s.photos.isEmpty()) 0 else pager.currentPage + 1, s.photos.size),
                        Modifier.clip(CircleShape).background(MoriColorPrimitives.white.copy(alpha = 0.14f))
                            .border(1.dp, MoriColorPrimitives.white.copy(alpha = 0.18f), CircleShape)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        color = MoriColorPrimitives.white, style = MoriTypography.caption)
                }
                GlassCircle(R.drawable.detail_icon_more, stringResource(R.string.detail_more)) { more = true }
            }
            if (s.photos.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.photos_not_found), Modifier.padding(32.dp), color = MoriColorPrimitives.white,
                    style = MoriTypography.body, textAlign = TextAlign.Center)
            } else {
                HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 28.dp),
                    pageSpacing = 4.dp, key = { s.photos[it].name }) { index ->
                    val photo = s.photos[index]
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        val distance = pageDistance(pager, index)
                        val scale = lerp(1f, SIDE_SCALE, distance)
                        scaleX = scale; scaleY = scale; alpha = lerp(1f, SIDE_ALPHA, distance)
                    }, contentAlignment = Alignment.Center) {
                        PhotoCard(photo.file, photo.name, zoomable = index == pager.currentPage)
                    }
                }
                PageDots(pager, s.photos.size)
            }
            if (memory != null) InfoPanel(memory, s.busy, current?.file != null, failed = s.failed || shareFailed,
                feeling = feelings[memory.id], onFavorite = vm::favorite, onReact = { reactions = true }, onShare = {
                    current?.file?.let { file -> scope.launch { shareFailed = !onShare(memory, file) } }
                })
        }
    }
    if (more) MoriBottomSheet(onDismissRequest = { more = false }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 17.dp, end = 17.dp, bottom = 13.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.photos_information), color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            Text(memory?.note ?: stringResource(R.string.photos_no_note), color = MoriColorPrimitives.globalSecondaryText,
                style = MoriTypography.secondary)
            MoriSheetButton(stringResource(R.string.photos_close), { more = false }, Modifier.fillMaxWidth(), prominent = true)
        }
    }
    if (reactions && memory != null) MemoryReactionsSheet(memory.id, friends, onDismiss = { reactions = false })
}

/** The current photo as the room's light: decoded small, blurred deep (API 31+), under a dark wash; crossfades on swipe. */
@Composable
private fun AmbientLight(file: File?) {
    Crossfade(file, label = "viewerAmbient", animationSpec = MoriMotion.smartAnimate()) { shown ->
        val bitmap = rememberThumbnail(shown, 160)
        Box(Modifier.fillMaxSize()) {
            if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize().blur(56.dp)
                .graphicsLayer { scaleX = 1.2f; scaleY = 1.2f }, contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
                MoriColorPrimitives.viewerBackground.copy(alpha = 0.55f),
                MoriColorPrimitives.viewerBackground.copy(alpha = 0.72f),
                MoriColorPrimitives.viewerBackground.copy(alpha = 0.92f)))))
        }
    }
}

/** One photo in a rounded card at its own proportions, with a soft shadow; it rises in once; pinch / double tap zoom. */
@Composable
private fun PhotoCard(file: File?, key: String, zoomable: Boolean) {
    val bitmap = rememberThumbnail(file, 1440)
    val rise = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { rise.animateTo(1f, MoriMotion.soft()) }
    var zoom by remember(key) { mutableFloatStateOf(1f) }
    var pan by remember(key) { mutableStateOf(Offset.Zero) }
    var frame by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(zoomable) { if (!zoomable) { zoom = 1f; pan = Offset.Zero } }
    val transform = rememberTransformableState { scale, offset, _ ->
        zoom = (zoom * scale).coerceIn(1f, 5f)
        val requested = pan + offset
        val dx = frame.width * (zoom - 1f) / 2f
        val dy = frame.height * (zoom - 1f) / 2f
        pan = Offset(requested.x.coerceIn(-dx, dx), requested.y.coerceIn(-dy, dy))
    }
    val shape = RoundedCornerShape(28.dp)
    val ratio = bitmap?.let { it.width.toFloat() / it.height.coerceAtLeast(1) } ?: (3f / 4f)
    val label = stringResource(R.string.detail_photo)
    Box(Modifier.padding(vertical = 12.dp).aspectRatio(ratio).guideAnchor(label, GuideKind.Image, enabled = zoomable && bitmap != null)
        .graphicsLayer {
            val v = rise.value
            scaleX = 0.94f + 0.06f * v; scaleY = 0.94f + 0.06f * v; alpha = v.coerceIn(0f, 1f)
        }
        .shadow(24.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
        .clip(shape).background(MoriColorPrimitives.softWarm)
        .onSizeChanged { frame = it }
        .then(if (zoomable) Modifier.transformable(transform, canPan = { zoom > 1f })
            .pointerInput(key) { detectTapGestures(onDoubleTap = { zoom = if (zoom == 1f) 2f else 1f; pan = Offset.Zero }) }
            else Modifier)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        if (bitmap != null) PhotoImage(bitmap, zoom, pan)
        else Text(stringResource(R.string.detail_photo_missing), Modifier.padding(16.dp),
            color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PhotoImage(bitmap: Bitmap, zoom: Float, pan: Offset) {
    Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer {
        scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y
    }, contentScale = ContentScale.Crop)
}

/** Which photo of how many: the current dot stretches into a pill (stiff spring). Decorative: the top pill says it. */
@Composable
private fun PageDots(pager: PagerState, count: Int) {
    if (count < 2) {
        Spacer(Modifier.height(12.dp))
        return
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).clearAndSetSemantics { },
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        for (i in 0 until count.coerceAtMost(12)) {
            val active = i == pager.currentPage
            val width by animateDpAsState(if (active) 18.dp else 6.dp, MoriMotion.stiff(), label = "dot")
            Box(Modifier.size(width, 6.dp).clip(CircleShape)
                .background(MoriColorPrimitives.white.copy(alpha = if (active) 0.95f else 0.35f)))
        }
    }
}

/** The dark glass panel: when and where, then the three round actions. */
@Composable
private fun InfoPanel(memory: Memory, busy: Boolean, canShare: Boolean, failed: Boolean, feeling: String?,
    onFavorite: () -> Unit, onShare: () -> Unit, onReact: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp).clip(shape)
        .background(MoriColorPrimitives.white.copy(alpha = 0.10f))
        .border(1.dp, MoriColorPrimitives.white.copy(alpha = 0.14f), shape)
        .padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // The day as the title, the time (and place) under it: a long date never cuts the time off.
        Text(formatCaptureDay(memory.createdAtMillis, true), color = MoriColorPrimitives.white, style = MoriTypography.title,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(listOfNotNull(formatCaptureTime(memory.createdAtMillis),
            memory.placeDetail?.let { stringResource(R.string.place_near, it) } ?: memory.placeName).joinToString(" · "),
            color = MoriColorPrimitives.white.copy(alpha = 0.75f), style = MoriTypography.secondary, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RoundAction(stringResource(if (memory.favorite) R.string.photos_unfavorite else R.string.photos_favorite),
                active = memory.favorite, enabled = !busy, onClick = onFavorite) { tint ->
                Image(painterResource(R.drawable.profile_icon_heart), null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(tint))
            }
            RoundAction(stringResource(R.string.detail_share), enabled = canShare, onClick = onShare) { tint ->
                Image(painterResource(R.drawable.detail_icon_share), null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(tint))
            }
            // The feeling chosen shows in the circle (warm, like a favourite); none yet: the smile.
            RoundAction(stringResource(R.string.photos_react), active = feeling != null, onClick = onReact) { tint ->
                if (feeling != null) Text(feeling, style = MoriTypography.title) else SmileGlyph(tint)
            }
        }
        if (failed) Text(stringResource(R.string.photos_operation_failed), color = MoriColorPrimitives.white.copy(alpha = 0.85f),
            style = MoriTypography.caption)
    }
}

/** A 52 dp glass circle with its label under it (never cut short); [active] fills it warm and pops the icon once. */
@Composable
private fun RowScope.RoundAction(label: String, active: Boolean = false, enabled: Boolean = true, onClick: () -> Unit,
    icon: @Composable (Color) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (active) MoriColorPrimitives.warmFill else MoriColorPrimitives.white.copy(alpha = 0.14f),
        MoriMotion.stiff(), label = "roundActionFill")
    val pop = remember { Animatable(1f) }
    LaunchedEffect(active) {
        if (active) {
            pop.snapTo(0.7f)
            pop.animateTo(1f, MoriMotion.soft())
        }
    }
    val alpha = if (enabled) 1f else 0.45f
    Column(Modifier.weight(1f).guideAnchor(label, enabled = enabled).clickable(interaction, null, enabled = enabled, role = Role.Button, onClick = onClick)
        .moriPress(interaction, enabled).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(52.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value; this.alpha = alpha }.clip(CircleShape)
            .background(fill).border(1.dp, MoriColorPrimitives.white.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center) { icon(MoriColorPrimitives.white) }
        Text(label, Modifier.graphicsLayer { this.alpha = alpha }, color = MoriColorPrimitives.white,
            style = MoriTypography.caption, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** The reaction glyph: a simple smile, drawn (no icon asset exists for it). */
@Composable
private fun SmileGlyph(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        drawCircle(tint, radius = size.minDimension / 2 - stroke, style = Stroke(stroke))
        drawCircle(tint, radius = stroke * 0.8f, center = Offset(size.width * 0.36f, size.height * 0.4f))
        drawCircle(tint, radius = stroke * 0.8f, center = Offset(size.width * 0.64f, size.height * 0.4f))
        drawArc(tint, 20f, 140f, false, topLeft = Offset(size.width * 0.28f, size.height * 0.36f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.44f, size.height * 0.36f),
            style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

/** A 44 dp glass circle in the viewer's top bar. */
@Composable
private fun GlassCircle(@DrawableRes icon: Int, label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(Modifier.size(48.dp).moriPress(interaction).clickable(interaction, null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(MoriColorPrimitives.white.copy(alpha = 0.14f))
            .border(1.dp, MoriColorPrimitives.white.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
            Image(painterResource(icon), null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(MoriColorPrimitives.white))
        }
    }
}
