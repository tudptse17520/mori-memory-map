package com.mori.memorymap.feature.streak

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.feature.common.MoriInfoCard
import com.mori.memorymap.feature.common.MoriInfoPage
import com.mori.memorymap.feature.common.MoriPageAction
import com.mori.memorymap.feature.common.MoriPageCaption
import com.mori.memorymap.feature.common.MoriPageCard
import com.mori.memorymap.feature.common.MoriPageLink
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.FlameMode
import com.mori.memorymap.designsystem.FlamePalette
import com.mori.memorymap.designsystem.flamePalette
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriFlame
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import kotlinx.coroutines.delay

private const val COUNT_ROLL_MILLIS = 620L
private const val CHAIN_STAGGER_MILLIS = 110

/** Where the home's buttons lead. */
internal class StreakHomeActions(val capture: () -> Unit, val open: (StreakPage) -> Unit)

/** Everything one streak home frame shows; the photo and chat streaks each fill it in with their own words. */
@Immutable
internal data class StreakHomeModel(
    val title: String,
    val caption: String,
    val badge: StreakPillModel,
    val count: Int,
    val mode: FlameMode,
    val lighting: Boolean,
    val headline: String,
    val progressTitle: String,
    /** Null hides the bar: an ended streak has nothing to fill. */
    val fraction: Float?,
    val note: String,
    val dailyTitle: String,
    val dailyBody: String,
    val flames: List<StreakFlameDay>,
    val rulesLink: String,
)

/** Photo Streak home (447:3849 and its nine sibling frames): one layout, the words and the flame follow the state. */
@Composable
internal fun PhotoStreakHome(state: PhotoStreakUiState, summary: PhotoStreakSummary, onBack: () -> Unit, actions: StreakHomeActions, onLit: () -> Unit) {
    val copy = streakHomeCopy(summary)
    val running = summary.phase == StreakPhase.Completed || summary.phase == StreakPhase.AtRisk
    val ended = summary.phase == StreakPhase.Missed || summary.phase == StreakPhase.Ended
    val value = if (summary.phase == StreakPhase.AtRisk) "!" else summary.current.toString()
    val model = StreakHomeModel(stringResource(R.string.streak_title), stringResource(R.string.streak_private),
        StreakPillModel(stringResource(R.string.streak_badge, value), pluralStringResource(R.plurals.streak_badge_label, summary.current, summary.current)),
        summary.current, flameMode(summary.phase, summary.current), state.lightHome, stringResource(copy.headline),
        if (ended) pluralStringResource(R.plurals.streak_previous, summary.previous, summary.previous) else stringResource(R.string.streak_progress, summary.current, summary.goal),
        if (running) summary.current.toFloat() / summary.goal else if (ended) null else 0f,
        if (copy.noteArg != null) stringResource(copy.note, copy.noteArg) else stringResource(copy.note),
        stringResource(copy.dailyTitle), stringResource(copy.dailyBody),
        streakFlameDays(summary.runs.firstOrNull().takeIf { running || ended }, state.today),
        stringResource(R.string.streak_rules_link))
    val primary = MoriPageAction(stringResource(copy.primary)) {
        when (copy.action) {
            StreakHomeAction.Capture -> actions.capture()
            StreakHomeAction.Rules -> actions.open(StreakPage.Rules)
            StreakHomeAction.Recovery -> actions.open(StreakPage.Recovery)
        }
    }
    StreakHomeLayout(model, onBack, { actions.open(StreakPage.Calendar) }, primary,
        null,
        { actions.open(StreakPage.Rules) }, onLit) { count ->
        pluralStringResource(R.plurals.streak_days, count, count)
    }
}

/** The layout of every streak home. [countText] words the big number, which rolls up while the flame catches. */
@Composable
internal fun StreakHomeLayout(model: StreakHomeModel, onBack: () -> Unit, onCalendar: () -> Unit, primary: MoriPageAction, secondary: MoriPageAction?,
    onRules: () -> Unit, onLit: () -> Unit, countText: @Composable (Int) -> String) {
    MoriInfoPage(model.title, onBack, onCalendar = onCalendar, primary = primary, secondary = secondary) { backdrop ->
        MoriPageCaption(model.caption)
        Hero(model, backdrop, onLit, countText)
        Progress(model, backdrop)
        MoriInfoCard(model.dailyTitle, model.dailyBody, backdrop)
        MoriPageLink(model.rulesLink, onRules)
    }
}

@Composable
private fun Hero(model: StreakHomeModel, backdrop: CoreBackdropHandle, onLit: () -> Unit, countText: @Composable (Int) -> String) {
    // While the flame catches, the number still shows yesterday's count and rolls up as it lights.
    val moving = animatorScale() != 0f
    var shown by remember { mutableIntStateOf(if (model.lighting && moving) (model.count - 1).coerceAtLeast(0) else model.count) }
    LaunchedEffect(model.lighting, model.count) {
        if (model.lighting && moving) delay(COUNT_ROLL_MILLIS)
        shown = model.count
    }
    MoriPageCard(backdrop, radius = MoriShapes.radius24) {
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StreakPill(model.badge, model.mode, ignite = false, palette = flamePalette(model.count))
                AnimatedContent(shown, transitionSpec = {
                    (slideInVertically(MoriMotion.soft()) { it } + fadeIn(MoriMotion.smartAnimate()))
                        .togetherWith(slideOutVertically(MoriMotion.smartAnimate()) { -it } + fadeOut(MoriMotion.smartAnimate()))
                }, label = "streakCount") { count ->
                    Text(countText(count), color = MoriColorPrimitives.globalText, style = MoriTypography.h1)
                }
                Text(model.headline, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
            }
            MoriFlame(model.mode, 96.dp, ignite = model.lighting, palette = flamePalette(model.count), onIgnited = onLit)
        }
    }
}

/** Streak / Progress (447:4060), with a dated row that lights up in chronological order. */
@Composable
private fun Progress(model: StreakHomeModel, backdrop: CoreBackdropHandle) {
    val fraction = model.fraction
    val bar = remember { Animatable(0f) }
    LaunchedEffect(fraction) { bar.animateTo(fraction ?: 0f, MoriMotion.soft()) }
    MoriPageCard(backdrop) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(model.progressTitle, color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            FlameChain(model.flames, flamePalette(model.count))
            if (fraction != null) Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                .background(MoriColorPrimitives.softWarm).clearAndSetSemantics { }) {
                // Figma 447:4063's warm gradient for the first flame; later milestones carry their own flame colours.
                val colours = flamePalette(model.count)
                Box(Modifier.fillMaxWidth(bar.value.coerceIn(0f, 1f)).fillMaxHeight()
                    .background(Brush.horizontalGradient(listOf(colours.tip, colours.body, colours.base)), RoundedCornerShape(4.dp)))
            }
            Text(model.note, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
        }
    }
}

@Composable
private fun FlameChain(flames: List<StreakFlameDay>, palette: FlamePalette) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val minWidth = 34.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            val cellWidth = (maxWidth / flames.size).coerceAtLeast(minWidth)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                flames.forEachIndexed { index, day ->
                    val date = "${day.date.dayOfMonth}/${day.date.monthValue}"
                    val label = stringResource(if (day.lit) R.string.streak_chain_lit else R.string.streak_chain_out, date)
                    Column(Modifier.width(cellWidth).clearAndSetSemantics { contentDescription = label },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        MoriFlame(if (day.lit) FlameMode.Lit else FlameMode.Out, 30.dp, ignite = day.lit, seed = index * 1.7f,
                            igniteDelayMillis = index * CHAIN_STAGGER_MILLIS, palette = palette, flicker = false)
                        Text(date, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption.copy(
                            fontSize = 11.sp, fontFeatureSettings = "tnum"), maxLines = 1)
                    }
                }
            }
        }
    }
}
