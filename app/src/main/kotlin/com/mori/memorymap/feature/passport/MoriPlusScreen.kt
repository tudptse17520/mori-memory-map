package com.mori.memorymap.feature.passport

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.EntranceStyle
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriEntranceHost
import com.mori.memorymap.designsystem.MoriIconTile
import com.mori.memorymap.designsystem.MoriRowChevron
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTileHue
import com.mori.memorymap.designsystem.MoriTileIcon
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.animatorScale
import com.mori.memorymap.designsystem.moriEntrance
import com.mori.memorymap.designsystem.moriGlint
import com.mori.memorymap.feature.plus.PlusDestination
import com.mori.memorymap.feature.plus.MoriPlusFeature
import com.mori.memorymap.feature.onboarding.LocalScreenGuideProgress
import com.mori.memorymap.feature.onboarding.guideAnchor
import com.mori.memorymap.navigation.AppRoute
import com.mori.memorymap.navigation.guideSurface
import com.mori.memorymap.feature.plus.moriPlusGroups
import com.mori.memorymap.feature.settings.SettingsTopNavigation

/** A Mori+ feature: its look, words, and whether it can be used already ([onOpen] non-null). */
private data class PlusFeature(@DrawableRes val icon: Int, val hue: MoriTileHue, @StringRes val title: Int, @StringRes val body: Int,
    val onOpen: (() -> Unit)?, val paused: Boolean = false, val locked: Boolean = false)

/**
 * Mori+ (owner decision 2026-11-12: build the paid features, take no money yet). A warm aurora behind the "Mori+" mark
 * with a light passing over it, then every feature as a compact introduction card with the gold Mori+ badge (owner
 * 2026-11-17). With Mori+ on, a card opens its feature and there is no purchase bar. In plain Mori the cards only
 * introduce (a tap shows the plans) and one "Nâng cấp ngay" after them opens the plans; paying is not possible until Google Play
 * Billing and the products exist, and the sheet says so: nothing is ever shown as bought without a real purchase.
 */
@Composable
internal fun MoriPlusScreen(onBack: () -> Unit, onOpen: (PlusDestination) -> Unit) {
    val moving = animatorScale() != 0f
    val plusOn = com.mori.memorymap.feature.plus.rememberPlusOn()
    var plans by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val guide = LocalScreenGuideProgress.current
    val aurora = remember { Animatable(if (moving) 0f else 1f) }
    LaunchedEffect(Unit) { if (aurora.value < 1f) aurora.animateTo(1f, tween(1_400)) }
    // Every Mori+ feature, in four groups (owner request 2026-11-12: all complete and usable).
    // Mori Admin can pause any of them (config/app flags, 2026-11-14): a paused one says so and does not open.
    val control by com.mori.memorymap.feature.control.AppControlStore.state.collectAsState()
    fun card(feature: MoriPlusFeature): PlusFeature {
        val paused = !control.enabled(feature.destination)
        val action: (() -> Unit)? = when {
            paused -> null
            plusOn -> { { onOpen(feature.destination) } }
            else -> { { plans = true } }
        }
        return PlusFeature(feature.icon, feature.hue, feature.title, feature.body, action,
            paused = paused, locked = !paused && !plusOn)
    }
    MoriEntranceHost {
        Box(Modifier.fillMaxSize().background(MoriColorPrimitives.background)) {
            // Mori+ on (owner request 2026-11-13): the aurora turns champagne and gold, the title polished gold.
            val plus = com.mori.memorymap.designsystem.MoriPalette.plus
            val glows = if (plus) listOf(MoriColorPrimitives.gold, Color(0xFFE8B04A), Color(0xFFFFE2A0))
                else listOf(MoriColorPrimitives.gold, MoriColorPrimitives.pink, MoriColorPrimitives.orange)
            Canvas(Modifier.fillMaxWidth().height(360.dp).clearAndSetSemantics { }) {
                val a = aurora.value
                drawCircle(Brush.radialGradient(listOf(glows[0].copy(alpha = 0.55f * a), Color.Transparent),
                    Offset(size.width * 0.2f, size.height * 0.3f), size.width * 0.7f), size.width * 0.7f, Offset(size.width * 0.2f, size.height * 0.3f))
                drawCircle(Brush.radialGradient(listOf(glows[1].copy(alpha = 0.45f * a), Color.Transparent),
                    Offset(size.width * 0.85f, size.height * 0.2f), size.width * 0.6f), size.width * 0.6f, Offset(size.width * 0.85f, size.height * 0.2f))
                drawCircle(Brush.radialGradient(listOf(glows[2].copy(alpha = 0.4f * a), Color.Transparent),
                    Offset(size.width * 0.55f, size.height * 0.75f), size.width * 0.55f), size.width * 0.55f, Offset(size.width * 0.55f, size.height * 0.75f))
            }
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                SettingsTopNavigation(stringResource(R.string.plus_title), onBack)
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding()
                    .padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Mori+", Modifier.moriEntrance(EntranceStyle.Pop).moriGlint(MoriShapes.radius16).semantics { heading() },
                        style = TextStyle(brush = if (plus) Brush.verticalGradient(listOf(Color(0xFFE9B54A), Color(0xFFB07A1C), Color(0xFF7A4E0A)))
                            else Brush.horizontalGradient(listOf(MoriColorPrimitives.gold, MoriColorPrimitives.orange, MoriColorPrimitives.pink)),
                            fontSize = 52.sp, fontWeight = FontWeight.Black))
                    Text(stringResource(R.string.plus_tagline), Modifier.moriEntrance(), color = MoriColorPrimitives.globalText,
                        style = MoriTypography.title)
                    // Mori+ on: the badge and who sees it (and, in a debug build, the preview switch).
                    com.mori.memorymap.feature.plus.PlusStatusCard(Modifier.moriEntrance())
                    // Plain Mori: one "Nâng cấp ngay", after the features (owner 2026-11-18: the second bar at the top
                    // was removed; a feature card still opens the plans).
                    if (plusOn && guide != null && moriPlusGroups.any { (_, features) -> features.any { control.enabled(it.destination) } }) {
                        Text(stringResource(R.string.plus_guide_title),
                            Modifier.clickable(role = Role.Button) { guide.replay(guideSurface(AppRoute.MoriPlus, plus = true)) }
                                .padding(vertical = 12.dp),
                            color = MoriColorPrimitives.deepWarm, style = MoriTypography.button)
                    }
                    moriPlusGroups.forEach { (title, features) ->
                        Text(stringResource(title), Modifier.moriEntrance().padding(top = 10.dp).semantics { heading() },
                            color = MoriColorPrimitives.deepWarm, style = MoriTypography.caption, fontWeight = FontWeight.Bold)
                        features.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                pair.forEach { feature -> FeatureCard(card(feature), Modifier.weight(1f).fillMaxHeight()) }
                                if (pair.size == 1) Box(Modifier.weight(1f))
                            }
                        }
                    }
                    if (!plusOn) UpgradeButton(Modifier.moriEntrance().padding(top = 8.dp)) { plans = true }
                }
            }
            if (plans) PlusPlansSheet(onClose = { plans = false })
        }
    }
}

/** "Nâng cấp ngay": the gold-to-rose button of plain Mori, with a light passing over it. */
@Composable
private fun UpgradeButton(modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth().heightIn(min = 56.dp).moriGlint(MoriShapes.radius999)
        .background(Brush.horizontalGradient(listOf(Color(0xFFFFE08A), Color(0xFFE9B54A), Color(0xFFC98A24))), CircleShape)
        .clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.plus_upgrade), color = Color(0xFF4A2C00), style = MoriTypography.button,
            fontWeight = FontWeight.Bold)
    }
}

/**
 * A feature's introduction card (owner 2026-11-17: compact cards, the gold Mori+ badge kept): its tile and the badge,
 * its name, what it does in a few lines. Open with Mori+; in plain Mori a tap shows the plans; paused says so.
 */
@Composable
private fun FeatureCard(feature: PlusFeature, modifier: Modifier) {
    val ready = feature.onOpen != null
    Column(modifier.moriEntrance(EntranceStyle.Slide).guideAnchor(feature.title, feature.body, enabled = ready && !feature.locked)
        .background(MoriColorPrimitives.surface.copy(alpha = 0.92f), RoundedCornerShape(20.dp))
        .then(if (ready) Modifier.clickable(role = Role.Button) { feature.onOpen?.invoke() } else Modifier)
        .semantics(mergeDescendants = true) { }.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MoriIconTile(MoriTileIcon(feature.icon, feature.hue))
            Box(Modifier.weight(1f))
            com.mori.memorymap.designsystem.MoriPlusBadge()
        }
        Text(stringResource(feature.title), color = MoriColorPrimitives.globalText, style = MoriTypography.body, fontWeight = FontWeight.SemiBold,
            maxLines = 2)
        Text(stringResource(feature.body), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption, maxLines = 4,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        // An admin's pause still says so (owner 2026-11-16); the gold badge already says it is Mori+.
        if (feature.paused) Text(stringResource(R.string.plus_paused),
            maxLines = 1, softWrap = false,
            modifier = Modifier.background(MoriColorPrimitives.hairline, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
            color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
    }
}
