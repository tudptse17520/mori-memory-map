package com.mori.memorymap.feature.onboarding

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriTypography

internal enum class TourTarget(val title: Int, val body: Int) {
    Map(R.string.tour_map, R.string.tour_map_body),
    Search(R.string.tour_search, R.string.tour_search_body),
    Filters(R.string.tour_filters, R.string.tour_filters_body),
    Notices(R.string.tour_notices, R.string.tour_notices_body),
    Import(R.string.tour_import, R.string.tour_import_body),
    Timeline(R.string.tour_timeline, R.string.tour_timeline_body),
    Camera(R.string.tour_camera, R.string.tour_camera_body),
    Friends(R.string.tour_friends, R.string.tour_friends_body),
    Profile(R.string.tour_profile, R.string.tour_profile_body),
}

internal class FeatureTourProgress(context: Context) {
    private val prefs = context.getSharedPreferences(SharedPreferencesOnboardingProgress.FILE, Context.MODE_PRIVATE)
    fun isPending(uid: String): Boolean = prefs.getString("feature-tour/$uid", null) == "pending"
    fun inviteNewAccount(uid: String) {
        val key = "feature-tour/$uid"
        if (!prefs.contains(key)) prefs.edit().putString(key, "pending").apply()
    }
    fun finish(uid: String) { prefs.edit().putString("feature-tour/$uid", "seen").apply() }
}

internal val LocalTourTargets = staticCompositionLocalOf<((TourTarget, Rect) -> Unit)?> { null }

@Composable
internal fun Modifier.tourTarget(target: TourTarget): Modifier {
    val report = LocalTourTargets.current ?: return this
    return onGloballyPositioned { coordinates ->
        val rect = coordinates.boundsInRoot()
        if (rect.width > 0 && rect.height > 0) report(target, rect)
    }
}

private val TourIce = Color(0xFFA8DCFF)
private val TourPaper = RoundedCornerShape(27.dp)

@Composable
internal fun FeatureTour(
    step: TourTarget,
    anchor: Rect?,
    onNext: () -> Unit,
    onSkip: () -> Unit,
) {
    SpotlightGuide(stringResource(step.title), stringResource(step.body), step.ordinal, TourTarget.entries.size,
        anchor, onNext, onSkip)
}

@Composable
internal fun SpotlightGuide(
    title: String,
    body: String,
    index: Int,
    total: Int,
    anchor: Rect?,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    panel: Boolean = false,
    modifier: Modifier = Modifier.fillMaxSize(),
) {
    BackHandler(onBack = onSkip)
    val accessibilityTitle = stringResource(R.string.tour_title)
    val density = LocalDensity.current
    val topInset = if (panel) 0.dp else with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val bottomInset = if (panel) 0.dp else with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    BoxWithConstraints(modifier.pointerInput(Unit) { detectTapGestures { } }.semantics {
        paneTitle = accessibilityTitle
    }) {
        val top = anchor?.let { with(density) { it.top.toDp() } } ?: 0.dp
        val bottom = anchor?.let { with(density) { it.bottom.toDp() } } ?: 0.dp
        val above = anchor != null && top - topInset >= maxHeight - bottom - bottomInset
        val below = anchor != null && !above
        val topPadding = if (below) bottom + 26.dp else topInset + 16.dp
        val bottomPadding = if (above) maxHeight - top + 26.dp else bottomInset + 16.dp
        val detailsScroll = rememberScrollState()
        LaunchedEffect(index) { detailsScroll.scrollTo(0) }
        TourSpotlight(anchor, above)
        Column(
            Modifier.align(if (below) Alignment.TopCenter else Alignment.BottomCenter)
                .padding(top = topPadding, bottom = bottomPadding, start = 16.dp, end = 16.dp)
                .widthIn(max = 448.dp).fillMaxWidth().heightIn(max = (maxHeight - topPadding - bottomPadding).coerceAtLeast(100.dp))
                .clip(TourPaper).background(Brush.linearGradient(listOf(Color(0xFF202955), Color(0xFF141B35))))
                .border(1.dp, TourIce.copy(alpha = 0.43f), TourPaper)
                .verticalScroll(detailsScroll).padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            val progress = stringResource(R.string.tour_progress, index + 1, total)
            Text(progress, color = TourIce, style = MoriTypography.caption)
            AnimatedContent(title to body, transitionSpec = {
                (fadeIn(MoriMotion.smartAnimate()) + slideInVertically(MoriMotion.soft()) { it / 7 })
                    .togetherWith(fadeOut(MoriMotion.smartAnimate()))
            }, label = "feature guide") { content ->
                Column(Modifier.padding(vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(content.first, Modifier.semantics { heading() },
                        color = Color.White, style = MoriTypography.title)
                    Text(content.second, color = Color(0xFFD5DEF5), style = MoriTypography.secondary)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.tour_skip),
                    Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onSkip)
                        .padding(vertical = 14.dp, horizontal = 6.dp),
                    color = Color(0xFFC6D0EC), style = MoriTypography.caption)
                Text(stringResource(if (index == total - 1) R.string.tour_done else R.string.tour_next),
                    Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
                        .background(TourIce).clickable(role = Role.Button, onClick = onNext)
                        .padding(horizontal = 18.dp, vertical = 13.dp),
                    color = Color(0xFF151E3E), style = MoriTypography.body)
            }
        }
    }
}

@Composable
private fun TourSpotlight(anchor: Rect?, targetBelow: Boolean) {
    val x by animateFloatAsState(anchor?.left ?: 0f, MoriMotion.soft(), label = "guide left")
    val y by animateFloatAsState(anchor?.top ?: 0f, MoriMotion.soft(), label = "guide top")
    val w by animateFloatAsState(anchor?.width ?: 0f, MoriMotion.soft(), label = "guide width")
    val h by animateFloatAsState(anchor?.height ?: 0f, MoriMotion.soft(), label = "guide height")
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        drawRect(Color(0xC010152B))
        if (anchor == null || w < 1f || h < 1f) return@Canvas
        val padding = 5.dp.toPx()
        val corner = CornerRadius(20.dp.toPx())
        val origin = Offset(x - padding, y - padding)
        val aperture = Size(w + 2 * padding, h + 2 * padding)
        drawRoundRect(Color.Transparent, origin, aperture, corner, blendMode = BlendMode.Clear)
        val line = 2.dp.toPx()
        drawRoundRect(TourIce, origin, aperture, corner, style = Stroke(line))
        val side = if (targetBelow) -1f else 1f
        val tip = Offset(x + w / 2, if (targetBelow) origin.y - padding else origin.y + aperture.height + padding)
        val tail = tip.copy(y = tip.y + side * 15.dp.toPx())
        drawLine(TourIce, tail, tip, line, StrokeCap.Round)
        val wing = 5.dp.toPx()
        drawLine(TourIce, tip, tip + Offset(-wing, side * wing), line, StrokeCap.Round)
        drawLine(TourIce, tip, tip + Offset(wing, side * wing), line, StrokeCap.Round)
    }
}
