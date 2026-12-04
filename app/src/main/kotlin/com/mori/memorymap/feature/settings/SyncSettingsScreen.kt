package com.mori.memorymap.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.cloud.SyncSettingsViewModel
import com.mori.memorymap.feature.cloud.syncStatusText
import com.mori.memorymap.feature.onboarding.calmBackground

/** What the screen says sync does, each line true of this build (UI16 D1; inferred, owner to approve). */
val SYNC_FACTS: List<Pair<Int, Int>> = listOf(
    R.string.sync_what_title to R.string.sync_what_body,
    R.string.sync_who_title to R.string.sync_who_body,
    R.string.sync_off_title to R.string.sync_off_body,
)

/**
 * "Đồng bộ ký ức", redesigned (owner 2026-12-03: "thiết kế lại toàn bộ giao diện… kèm animation… chuẩn, chuyên nghiệp và
 * chính xác"): a status card with the phone and the cloud — data dots travel between them only while a pass runs, a green
 * tick with the exact time when synced, an amber badge and the retry delay when waiting, greyed when off — and the
 * playful switch beside the title; then the facts as icon rows. The status is the live one; nothing is invented.
 */
@Composable
internal fun SyncSettingsScreen(viewModel: SyncSettingsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            SettingsTopNavigation(stringResource(R.string.sync_title), onBack)
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).widthIn(max = 640.dp)
                .align(androidx.compose.ui.Alignment.CenterHorizontally).padding(20.dp)
                .windowInsetsPadding(WindowInsets.navigationBars), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SyncStatusCard(state.enabled, state.status) { viewModel.setEnabled(!state.enabled) }
                if (state.refused) {
                    Text(stringResource(R.string.sync_refused), Modifier.fillMaxWidth()
                        .background(MoriColorPrimitives.warm.copy(alpha = .12f), RoundedCornerShape(16.dp)).padding(14.dp),
                        color = MoriColorPrimitives.warm, style = MoriTypography.secondary)
                }
                val glyphs = listOf("☁️", "🔒", "📴")
                Column(Modifier.fillMaxWidth().background(MoriColorPrimitives.surface.copy(alpha = .92f), RoundedCornerShape(24.dp))
                    .padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SYNC_FACTS.forEachIndexed { i, (title, body) -> SyncFactRow(glyphs[i % glyphs.size], stringResource(title), stringResource(body)) }
                }
            }
        }
    }
}

/** A Title and a Secondary line, read as one stop (the Appearance card frame without its border). */
@Composable
private fun SyncFactCard(title: String, body: String, backdrop: CoreBackdropHandle) {
    val content: @Composable BoxScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            Text(body, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        }
    }
    val shape = RoundedCornerShape(MoriShapes.radius16)
    MoriCoreGlassPanel(CoreSurface.Soft, backdrop, MoriShapes.radius16, unavailable = {
        Box(Modifier.matchParentSize().background(SettingsRowFallback, shape))
        content()
    }, Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, content = content)
}

@Composable
private fun SyncFactRow(glyph: String, title: String, body: String) {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.padding(top = 2.dp).background(MoriColorPrimitives.softWarm, RoundedCornerShape(12.dp)).padding(8.dp)) {
            Text(glyph, fontSize = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            Text(body, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
        }
    }
}

/** The phone, the cloud and what is happening between them; the switch beside the title. */
@Composable
private fun SyncStatusCard(enabled: Boolean, status: com.mori.memorymap.feature.cloud.SyncStatus, onToggle: () -> Unit) {
    val syncing = status is com.mori.memorymap.feature.cloud.SyncStatus.Syncing
    val moving = com.mori.memorymap.designsystem.animatorScale() != 0f
    val flow = if (syncing && moving) androidx.compose.animation.core.rememberInfiniteTransition(label = "syncFlow").animateFloat(0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1_100,
            easing = androidx.compose.animation.core.LinearEasing)), label = "syncDots").value else 0f
    val on by androidx.compose.animation.core.animateFloatAsState(if (enabled) 1f else .35f, androidx.compose.animation.core.tween(400), label = "syncOn")
    val accent = when (status) {
        is com.mori.memorymap.feature.cloud.SyncStatus.Synced -> androidx.compose.ui.graphics.Color(0xFF31C76A)
        is com.mori.memorymap.feature.cloud.SyncStatus.Waiting -> androidx.compose.ui.graphics.Color(0xFFF2A93B)
        com.mori.memorymap.feature.cloud.SyncStatus.Syncing -> androidx.compose.ui.graphics.Color(0xFF5B7CFF)
        else -> MoriColorPrimitives.globalSecondaryText
    }
    val detail = when (status) {
        is com.mori.memorymap.feature.cloud.SyncStatus.Synced -> stringResource(R.string.sync_last_at,
            java.time.Instant.ofEpochMilli(status.atMillis).atZone(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm, dd/MM")))
        is com.mori.memorymap.feature.cloud.SyncStatus.Waiting -> stringResource(R.string.sync_retry_in, (status.retryInMillis / 1000).coerceAtLeast(1))
        else -> null
    }
    Column(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(
        androidx.compose.ui.graphics.Color(0xFF5B7CFF).copy(alpha = .16f), androidx.compose.ui.graphics.Color(0xFFB25BFF).copy(alpha = .12f))),
        RoundedCornerShape(28.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.sync_heading), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
                Text(stringResource(syncStatusText(status)), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = accent, style = MoriTypography.body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold))
                if (detail != null) Text(detail, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
            }
            val label = stringResource(if (enabled) R.string.sync_turn_off else R.string.sync_turn_on)
            Box(Modifier.clickable(role = androidx.compose.ui.semantics.Role.Switch, onClickLabel = label, onClick = onToggle)
                .semantics { stateDescription = if (enabled) "on" else "off" }) {
                com.mori.memorymap.designsystem.MoriFunSwitch(enabled, glyph = "☁️")
            }
        }
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(110.dp).semantics { }) {
            val y = size.height / 2
            val left = androidx.compose.ui.geometry.Offset(size.width * .2f, y)
            val right = androidx.compose.ui.geometry.Offset(size.width * .8f, y)
            val ink = MoriColorPrimitives.globalText.copy(alpha = .75f * on)
            // Phone
            drawRoundRect(ink, topLeft = androidx.compose.ui.geometry.Offset(left.x - 18.dp.toPx(), y - 32.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(36.dp.toPx(), 64.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
            // Cloud
            listOf(-14f to 4f, 0f to -8f, 15f to 4f).forEach { (dx, dy) ->
                drawCircle(ink, (if (dy < 0) 16f else 13f).dp.toPx(), androidx.compose.ui.geometry.Offset(right.x + dx.dp.toPx(), y + dy.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
            }
            // Path and travelling dots
            val from = left.x + 30.dp.toPx(); val to = right.x - 36.dp.toPx()
            for (i in 0..9) {
                val t = i / 9f
                drawCircle(ink.copy(alpha = .25f * on), 2.dp.toPx(), androidx.compose.ui.geometry.Offset(from + (to - from) * t, y))
            }
            if (syncing) for (k in 0 until 3) {
                val t = ((flow + k / 3f) % 1f)
                drawCircle(accent, 4.5.dp.toPx(), androidx.compose.ui.geometry.Offset(from + (to - from) * t, y - kotlin.math.sin(t * 3.1416f) * 14.dp.toPx()))
            }
            // Badge on the cloud
            if (status !is com.mori.memorymap.feature.cloud.SyncStatus.Off && status !is com.mori.memorymap.feature.cloud.SyncStatus.Syncing) {
                val c = androidx.compose.ui.geometry.Offset(right.x + 24.dp.toPx(), y + 18.dp.toPx())
                drawCircle(accent, 11.dp.toPx(), c)
                if (status is com.mori.memorymap.feature.cloud.SyncStatus.Synced) {
                    drawLine(androidx.compose.ui.graphics.Color.White, c + androidx.compose.ui.geometry.Offset(-5.dp.toPx(), 0f), c + androidx.compose.ui.geometry.Offset(-1.dp.toPx(), 4.dp.toPx()), 2.5.dp.toPx())
                    drawLine(androidx.compose.ui.graphics.Color.White, c + androidx.compose.ui.geometry.Offset(-1.dp.toPx(), 4.dp.toPx()), c + androidx.compose.ui.geometry.Offset(5.dp.toPx(), -4.dp.toPx()), 2.5.dp.toPx())
                } else drawLine(androidx.compose.ui.graphics.Color.White, c + androidx.compose.ui.geometry.Offset(0f, -5.dp.toPx()), c + androidx.compose.ui.geometry.Offset(0f, 2.dp.toPx()), 2.5.dp.toPx())
            }
        }
    }
}
