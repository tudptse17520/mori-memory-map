package com.mori.memorymap.feature.journey

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreSurface
import com.mori.memorymap.designsystem.MoriBottomSheet
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriConfirmDialog
import com.mori.memorymap.designsystem.MoriCoreGlassPanel
import com.mori.memorymap.designsystem.MoriFunSwitch
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.moriPress
import com.mori.memorymap.feature.memory.Audience

private val RoadBrush = Brush.linearGradient(listOf(Color(0xFFFFB547), Color(0xFFFF7A59), Color(0xFFFF3D77)))
private val LiveGreen = Color(0xFF2FC46B)

/** A small road glyph (a winding line with a dot at its end), drawn, in [ink]. */
@Composable
private fun RoadGlyph(ink: Brush, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val path = Path().apply {
            moveTo(w * .12f, h * .86f)
            cubicTo(w * .12f, h * .42f, w * .78f, h * .70f, w * .62f, h * .34f)
            cubicTo(w * .54f, h * .16f, w * .70f, h * .10f, w * .84f, h * .14f)
        }
        drawPath(path, ink, style = Stroke(width = w * .14f, cap = StrokeCap.Round))
        drawCircle(ink, radius = w * .12f, center = Offset(w * .84f, h * .14f))
    }
}

/**
 * The map's "Hành trình" capsule (owner request 2026-12-03), beside the year summary: off, the road glyph and the word;
 * on, a green dot and today's distance. A tap opens [JourneySheet].
 */
@Composable
internal fun JourneyChip(ui: JourneyUi, backdrop: CoreBackdropHandle, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val now = System.currentTimeMillis()
    val on = ui.choice.active(now)
    val label = when {
        on -> stringResource(R.string.journey_chip_on, distanceLabel(ui.map.metresToday))
        ui.choice.recording -> stringResource(R.string.journey_chip_paused)
        else -> stringResource(R.string.journey_title)
    }
    val content: @Composable BoxScope.() -> Unit = {
        Row(Modifier.align(Alignment.CenterStart).padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (on) Box(Modifier.size(9.dp).background(LiveGreen, CircleShape).border(2.dp, Color.White.copy(alpha = .8f), CircleShape))
            else RoadGlyph(RoadBrush, Modifier.size(16.dp))
            Text(label, color = MoriColorPrimitives.globalText, style = MoriTypography.secondary, maxLines = 1, softWrap = false)
        }
    }
    val described = stringResource(R.string.journey_open)
    MoriCoreGlassPanel(CoreSurface.Soft, backdrop, MoriShapes.radius999, unavailable = { content() },
        Modifier.moriPress(interaction).clickable(interaction, indication = null, role = Role.Button, onClickLabel = described, onClick = onClick)
            .semantics { contentDescription = label }, content = content)
}

/**
 * The journey sheet: the switch, today's road, who sees it, a pause, "location all the time" and deleting the history.
 * Turning it on the first time explains what is collected and why before Android asks (Google Play's prominent
 * disclosure for location in the background), then asks precise location and "all the time".
 */
@Composable
internal fun JourneySheet(viewModel: JourneyViewModel, onDismiss: () -> Unit) {
    val ui by viewModel.state.collectAsState()
    val context = LocalContext.current
    var disclosure by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    val background = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refresh()
        viewModel.setRecording(JourneyService.fine(context))
    }
    val precise = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !JourneyService.always(context))
                background.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            else viewModel.setRecording(true)
        }
    }
    val start = {
        if (!JourneyService.fine(context))
            precise.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !JourneyService.always(context))
            background.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        else viewModel.setRecording(true)
    }
    MoriBottomSheet(onDismissRequest = onDismiss) {
        // Scrolls when the sheet is taller than the screen (small phones, the Fold's cover screen, large font).
        Column(Modifier.fillMaxWidth().widthIn(max = 640.dp).align(Alignment.CenterHorizontally)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val on = ui.choice.recording
            val switchLabel = stringResource(R.string.journey_switch)
            // No clip here: the switch's glow reaches 3 dp past it and was cut at the right edge (Fold6, 2026-12-03).
            val switchPress = remember { MutableInteractionSource() }
            Row(Modifier.fillMaxWidth().moriPress(switchPress)
                .selectable(on, switchPress, indication = null, role = Role.Switch) {
                    if (on) viewModel.setRecording(false) else if (!ui.choice.disclosed) disclosure = true else start()
                }.semantics { contentDescription = switchLabel }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).background(RoadBrush, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    RoadGlyph(Brush.linearGradient(listOf(Color.White, Color.White)), Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.journey_title), Modifier.semantics { heading() }, color = MoriColorPrimitives.globalText,
                        style = MoriTypography.title.copy(fontSize = 20.sp), maxLines = 1)
                    Text(stringResource(R.string.journey_subtitle), color = MoriColorPrimitives.globalSecondaryText,
                        style = MoriTypography.caption, maxLines = 2)
                }
                MoriFunSwitch(on, Modifier.padding(end = 3.dp), glyph = "🧭")
            }
            TodayCard(ui)
            AnimatedVisibility(on, enter = fadeIn(tween(220)) + expandVertically(), exit = fadeOut(tween(160)) + shrinkVertically()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(stringResource(R.string.journey_who), color = MoriColorPrimitives.globalText,
                        style = MoriTypography.body.copy(fontWeight = FontWeight.SemiBold))
                    AudiencePicker(ui.choice.audience, viewModel::setAudience)
                    val paused = ui.choice.recording && !ui.choice.active(System.currentTimeMillis())
                    SheetRow(stringResource(if (paused) R.string.journey_resume else R.string.journey_pause),
                        stringResource(if (paused) R.string.journey_paused_body else R.string.journey_pause_body)) {
                        if (paused) viewModel.resume() else viewModel.pause()
                    }
                    if (!ui.always && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        SheetRow(stringResource(R.string.journey_always), stringResource(R.string.journey_always_body)) {
                            background.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        }
                    }
                }
            }
            Text(stringResource(R.string.journey_privacy), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
            if (ui.days > 0 || ui.deleting) {
                SheetRow(stringResource(if (ui.deleting) R.string.journey_deleting else R.string.journey_delete),
                    stringResource(R.string.journey_delete_body, ui.days), danger = true) { confirmDelete = true }
            }
            AnimatedVisibility(ui.deleted) {
                Text(stringResource(R.string.journey_deleted), color = LiveGreen, style = MoriTypography.secondary)
            }
        }
    }
    if (disclosure) MoriConfirmDialog(stringResource(R.string.journey_disclosure_title), stringResource(R.string.journey_disclosure_body),
        stringResource(R.string.journey_disclosure_ok), stringResource(R.string.journey_disclosure_no),
        onConfirm = { disclosure = false; viewModel.disclosed(); start() }, onDismiss = { disclosure = false })
    if (confirmDelete) MoriConfirmDialog(stringResource(R.string.journey_delete_title), stringResource(R.string.journey_delete_confirm),
        stringResource(R.string.journey_delete), stringResource(R.string.journey_disclosure_no),
        onConfirm = { confirmDelete = false; viewModel.deleteAll() }, onDismiss = { confirmDelete = false }, destructive = true)
}

/** Today's distance, big, with a live dot while recording and the friends who share theirs. */
@Composable
private fun TodayCard(ui: JourneyUi) {
    val on = ui.choice.active(System.currentTimeMillis())
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
        .background(Brush.linearGradient(listOf(Color(0xFFFFF1E6), Color(0xFFFFE3EC))))
        .border(1.dp, Color.White.copy(alpha = .8f), RoundedCornerShape(24.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val dot by animateColorAsState(if (on) LiveGreen else Color(0xFFB8AFBB), tween(300), label = "live")
            Box(Modifier.size(8.dp).background(dot, CircleShape))
            Text(stringResource(if (on) R.string.journey_live else R.string.journey_idle), color = Color(0xFF6D4C5A),
                style = MoriTypography.caption.copy(fontWeight = FontWeight.SemiBold))
        }
        Text(distanceLabel(ui.map.metresToday), color = Color(0xFF3A2230), style = MoriTypography.h1.copy(fontSize = 34.sp))
        Text(stringResource(R.string.journey_today), color = Color(0xFF6D4C5A), style = MoriTypography.secondary)
        if (ui.map.friends.isNotEmpty()) {
            Text(stringResource(R.string.journey_friends_sharing, ui.map.friends.joinToString(", ") { it.name }),
                color = Color(0xFF6D4C5A), style = MoriTypography.caption, maxLines = 2)
        }
    }
}

@Composable
private fun AudiencePicker(selected: Audience, onPick: (Audience) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Audience.Private to R.string.journey_who_me, Audience.CloseFriends to R.string.journey_who_close,
            Audience.Friends to R.string.journey_who_friends).forEach { (audience, label) ->
            val on = audience == selected
            val fill by animateColorAsState(if (on) MoriColorPrimitives.globalText else MoriColorPrimitives.surface.copy(alpha = .9f),
                tween(220), label = "who")
            Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(16.dp)).background(fill)
                .border(1.dp, MoriColorPrimitives.hairline, RoundedCornerShape(16.dp))
                .selectable(on, role = Role.RadioButton) { onPick(audience) }.padding(horizontal = 4.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center) {
                // One line that steps down to fit: "Chỉ mình tôi" was cut on the Fold6 at large font (2026-12-03).
                val style = MoriTypography.secondary
                BasicText(stringResource(label), style = style.copy(color = if (on) MoriColorPrimitives.surface else MoriColorPrimitives.globalText),
                    maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp))
            }
        }
    }
}

@Composable
private fun SheetRow(title: String, body: String, danger: Boolean = false, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxWidth().moriPress(interaction).clip(RoundedCornerShape(18.dp))
        .background(MoriColorPrimitives.surface.copy(alpha = .9f))
        .clickable(interaction, indication = null, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = if (danger) Color(0xFFD7374F) else MoriColorPrimitives.globalText,
            style = MoriTypography.body.copy(fontWeight = FontWeight.SemiBold))
        Text(body, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
    }
}
