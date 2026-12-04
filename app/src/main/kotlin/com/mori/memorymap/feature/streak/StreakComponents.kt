package com.mori.memorymap.feature.streak

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.FlameMode
import com.mori.memorymap.designsystem.FlamePalette
import com.mori.memorymap.designsystem.FlameTier
import com.mori.memorymap.designsystem.flamePalette
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriFlame
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.moriPress

/** The words of a streak badge: what is drawn and what a screen reader says. */
@Immutable
internal data class StreakPillModel(val text: String, val label: String)

/** Streak / Photo Badge 446:1015 and Chat Badge 446:1040: the flame, then the count. Tappable where it opens the streak. */
@Composable
internal fun StreakPill(pill: StreakPillModel, mode: FlameMode, ignite: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null,
    onIgnited: () -> Unit = {}, palette: FlamePalette = FlameTier.Ember.palette, flicker: Boolean = true,
    /** Owner 2026-12-03: in the chat header only the flame and "1/3", leaving room for the friend's photo. */
    compact: Boolean = false) {
    val shape = CircleShape
    val interaction = remember { MutableInteractionSource() }
    Row(modifier.heightIn(min = if (compact) 36.dp else 40.dp).widthIn(min = if (compact) 0.dp else 100.dp).moriPress(interaction, onClick != null).clip(shape)
        .background(MoriColorPrimitives.softWarm.copy(alpha = 0.92f))
        .border(1.dp, MoriColorPrimitives.warm.copy(alpha = 0.4f), shape)
        .then(if (onClick != null) Modifier.clickable(interaction, null, role = Role.Button, onClick = onClick) else Modifier)
        .clearAndSetSemantics { contentDescription = pill.label }
        .padding(horizontal = if (compact) 9.dp else 12.dp, vertical = if (compact) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp, Alignment.CenterHorizontally)) {
        // Optical alignment (owner 2026-11-11: the flame looked low beside "Ảnh · 1"): a flame's weight is in its round
        // belly and its base fell below the text's baseline, so it is raised to stand on the baseline.
        Box(Modifier.offset(y = (-2).dp)) { MoriFlame(mode, if (compact) 17.dp else 22.dp, ignite = ignite, palette = palette, flicker = flicker, onIgnited = onIgnited) }
        Text(pill.text, color = MoriColorPrimitives.globalText, style = MoriTypography.caption)
    }
}

/** The photo streak's badge on the Memory Map; "!" while today is still open, as in 448:4035. */
@Composable
internal fun StreakBadge(badge: StreakBadgeState, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, onIgnited: () -> Unit = {}) {
    val value = if (badge.phase == StreakPhase.AtRisk) "!" else badge.count.toString()
    // On the map the flame flickers for a few seconds when it shows or changes, then stands still: the map is the screen
    // people leave open, and a flame beating forever there redrew the whole map about 30 times a second while idle
    // (2026-11-17, Samsung: 528 frames in 10 idle seconds, 45 % janky).
    var lively by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }
    androidx.compose.runtime.LaunchedEffect(badge.count, badge.phase, badge.ignite) {
        lively = true
        kotlinx.coroutines.delay(MAP_FLAME_LIVELY_MILLIS)
        lively = false
    }
    StreakPill(StreakPillModel(stringResource(R.string.streak_badge, value), pluralStringResource(R.plurals.streak_badge_label, badge.count, badge.count)),
        flameMode(badge.phase, badge.count), badge.ignite, modifier, onClick, onIgnited, flamePalette(badge.count), flicker = lively || badge.ignite)
}

/** How long the map's streak flame flickers after it shows or changes before it stands still. */
internal const val MAP_FLAME_LIVELY_MILLIS = 6_000L
