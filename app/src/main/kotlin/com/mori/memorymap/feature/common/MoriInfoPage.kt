package com.mori.memorymap.feature.common

import com.mori.memorymap.feature.onboarding.guideAnchor
import com.mori.memorymap.feature.onboarding.GuideKind
import com.mori.memorymap.designsystem.MoriStaticGlass
import com.mori.memorymap.designsystem.MoriEntranceHost
import com.mori.memorymap.designsystem.EntranceStyle
import com.mori.memorymap.designsystem.moriEntrance
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.CoreUnavailableAction
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreButton
import com.mori.memorymap.designsystem.MoriCoreButtonVariant
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.moriPress
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.onboarding.calmBackground
import com.mori.memorymap.feature.settings.SettingsTopNavigation

/** A button at the bottom of an information page. */
@Immutable
data class MoriPageAction(val label: String, val onClick: () -> Unit)

/**
 * The plain information pages (streak, avatar, birthday, reminders): calm background, top navigation (optionally the calendar action of the streak frames, Figma 473:4544),
 * content that scrolls, and up to two actions that stay at the bottom (Figma "Streak / Actions").
 */
@Composable
internal fun MoriInfoPage(
    title: String,
    onBack: () -> Unit,
    onCalendar: (() -> Unit)? = null,
    primary: MoriPageAction? = null,
    secondary: MoriPageAction? = null,
    content: @Composable ColumnScope.(CoreBackdropHandle) -> Unit,
) {
    val backdrop = rememberCoreBackdrop()
    MoriEntranceHost {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            Box {
                SettingsTopNavigation(title, onBack)
                if (onCalendar != null) CalendarAction(onCalendar, Modifier.align(Alignment.CenterEnd).padding(end = 20.dp))
            }
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) { content(backdrop) }
            if (primary != null || secondary != null) {
                Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    primary?.let { MoriPageButton(it, MoriCoreButtonVariant.Primary, backdrop) }
                    secondary?.let { MoriPageButton(it, MoriCoreButtonVariant.Secondary, backdrop) }
                }
            }
        }
    }
    }
}

@Composable
private fun MoriPageButton(action: MoriPageAction, variant: MoriCoreButtonVariant, backdrop: CoreBackdropHandle) {
    MoriCoreButton(action.label, action.onClick, backdrop, unavailable = {
        CoreUnavailableAction(action.label, MoriColorPrimitives.warm, action.onClick)
    }, modifier = Modifier.moriEntrance().fillMaxWidth(), variant = variant)
}

@Composable
private fun CalendarAction(onClick: () -> Unit, modifier: Modifier) {
    val label = stringResource(R.string.streak_calendar_open)
    Box(modifier.size(44.dp).guideAnchor(label).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.streak_icon_calendar), null, Modifier.size(22.dp))
    }
}

/** The small all-caps line above a page's content. */
@Composable
internal fun MoriPageCaption(text: String) {
    Text(text, Modifier.moriEntrance(), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
}

@Composable
internal fun MoriPageHeading(text: String) {
    Text(text, Modifier.moriEntrance().semantics { heading() }, color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
}

/** Glass card (Figma "Streak / Summary" and the information cards); falls back to a flat warm card without blur. */
@Composable
internal fun MoriPageCard(backdrop: CoreBackdropHandle, modifier: Modifier = Modifier, radius: Dp = MoriShapes.radius16,
    content: @Composable BoxScope.() -> Unit) {
    // The refraction showed only the flat calm background here, yet a flame inside a card made the GPU redo the glass
    // on every beat (24 ms frames on the Samsung): the static paint looks the same and costs nothing per frame.
    MoriStaticGlass(radius, modifier.moriEntrance().fillMaxWidth(), content)
}

/** A title and a sentence on a card: most of the rules, reminder and state frames are made of these. */
@Composable
internal fun MoriInfoCard(@StringRes title: Int, @StringRes body: Int, backdrop: CoreBackdropHandle) {
    MoriInfoCard(stringResource(title), stringResource(body), backdrop)
}

@Composable
internal fun MoriInfoCard(title: String, body: String, backdrop: CoreBackdropHandle) {
    MoriPageCard(backdrop) {
        Column(Modifier.fillMaxWidth().padding(16.dp).semantics(mergeDescendants = true) { },
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            Text(body, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        }
    }
}

/** A warm text link at the size of a touch target. */
@Composable
internal fun MoriPageLink(text: String, onClick: () -> Unit) {
    Text(text, Modifier.heightIn(min = 48.dp).guideAnchor(text).clickable(role = Role.Button, onClick = onClick).padding(vertical = 14.dp),
        color = MoriColorPrimitives.deepWarm, style = MoriTypography.secondary)
}

/** A small rounded choice ("Lời nhắc", "Mốc 3 ngày"). */
@Composable
internal fun MoriPageChip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = CircleShape
    Text(text, modifier.heightIn(min = 48.dp).guideAnchor(text, GuideKind.Choice).padding(vertical = 4.dp).clip(shape).background(MoriColorPrimitives.softWarm)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        color = MoriColorPrimitives.globalText, style = MoriTypography.secondary)
}
