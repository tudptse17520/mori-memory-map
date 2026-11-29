package com.mori.memorymap.feature.settings

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriStaticGlass
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.moriPress
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.onboarding.calmBackground

/** The questions of Support / Help 531:563 and FAQ 531:604, answered for this build (no prototype answers). */
internal val HelpQuestions: List<Pair<Int, Int>> = listOf(
    R.string.help_q_where to R.string.help_a_where,
    R.string.help_q_location to R.string.help_a_location,
    R.string.help_q_share to R.string.help_a_share,
    R.string.help_q_sync to R.string.help_a_sync,
    R.string.help_q_ratio to R.string.help_a_ratio,
    R.string.help_q_block to R.string.help_a_block,
    R.string.help_q_export to R.string.help_a_export,
    R.string.help_q_delete to R.string.help_a_delete,
    R.string.help_q_holiday to R.string.help_a_holiday,
)

/**
 * Settings Row/Trợ giúp → Support / Help + FAQ (UI20 5). One question opens at a time and eases open; the answers are
 * on the device. Below them, "Góp ý & hỗ trợ" (owner decision 2026-11-15): write to Mori and read the answer here
 * ([SupportSection], [SupportCompose], [SupportThread]); [support] is null where no cloud is available.
 */
@Composable
internal fun HelpScreen(onBack: () -> Unit, support: SupportViewModel? = null, onTour: (() -> Unit)? = null,
    onScreenGuides: (() -> Unit)? = null) {
    val backdrop = rememberCoreBackdrop()
    var open by rememberSaveable { mutableIntStateOf(-1) }
    // Help itself, writing a new request, or one request's conversation; system back returns to Help first.
    var page by rememberSaveable { mutableIntStateOf(0) }
    val back = { if (page == 0) onBack() else { support?.open(null); page = 0 } }
    androidx.activity.compose.BackHandler(page != 0) { back() }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            SettingsTopNavigation(stringResource(when (page) { 1 -> R.string.support_new; 2 -> R.string.support_thread; else -> R.string.help_title }), back)
            if (support != null && page == 1) {
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                    SupportCompose(support) { page = 2 }
                }
                return@Column
            }
            if (support != null && page == 2) {
                Box(Modifier.fillMaxWidth().weight(1f)) { SupportThread(support) }
                return@Column
            }
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(20.dp)
                .windowInsetsPadding(WindowInsets.navigationBars), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.help_heading), Modifier.semantics { heading() },
                    color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
                Text(stringResource(R.string.help_body), Modifier.padding(bottom = 8.dp),
                    color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                if (onTour != null) MoriStaticGlass(MoriShapes.radius16, Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(MoriShapes.radius16)).clickable(role = Role.Button, onClick = onTour)) {
                    Text(stringResource(R.string.tour_title), Modifier.padding(16.dp),
                        color = MoriColorPrimitives.globalText, style = MoriTypography.body)
                }
                if (onScreenGuides != null) MoriStaticGlass(MoriShapes.radius16, Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(MoriShapes.radius16)).clickable(role = Role.Button, onClick = onScreenGuides)) {
                    Text(stringResource(R.string.guide_replay_screens), Modifier.padding(16.dp),
                        color = MoriColorPrimitives.globalText, style = MoriTypography.body)
                }
                HelpQuestions.forEachIndexed { index, (question, answer) ->
                    QuestionCard(question, answer, open == index, backdrop) { open = if (open == index) -1 else index }
                }
                if (support != null) SupportSection(support, onNew = { page = 1 }, onOpen = { id -> support.open(id); page = 2 })
            }
        }
    }
}

@Composable
private fun QuestionCard(@StringRes question: Int, @StringRes answer: Int, expanded: Boolean, backdrop: CoreBackdropHandle,
    onToggle: () -> Unit) {
    val turn by animateFloatAsState(if (expanded) 90f else -90f, MoriMotion.stiff(), label = "chevron")
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(MoriShapes.radius16)
    val state = stringResource(if (expanded) R.string.help_expanded else R.string.help_collapsed)
    val content: @Composable BoxScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(question), Modifier.weight(1f), color = MoriColorPrimitives.globalText, style = MoriTypography.body)
                Image(painterResource(R.drawable.detail_icon_back), null, Modifier.size(18.dp).graphicsLayer { rotationZ = turn },
                    colorFilter = ColorFilter.tint(MoriColorPrimitives.warm))
            }
            AnimatedVisibility(expanded, enter = fadeIn(MoriMotion.smartAnimate()) + expandVertically(MoriMotion.soft()),
                exit = fadeOut(MoriMotion.smartAnimate()) + shrinkVertically(MoriMotion.smartAnimate())) {
                Text(stringResource(answer), Modifier.padding(top = 8.dp), color = MoriColorPrimitives.globalSecondaryText,
                    style = MoriTypography.secondary)
            }
        }
    }
    MoriStaticGlass(MoriShapes.radius16, Modifier.fillMaxWidth().moriPress(interaction).clip(shape)
        .clickable(interaction, null, role = Role.Button, onClick = onToggle)
        .semantics(mergeDescendants = true) { stateDescription = state }, content)
}
