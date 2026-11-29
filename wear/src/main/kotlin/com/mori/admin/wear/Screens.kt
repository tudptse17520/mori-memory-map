package com.mori.admin.wear

import android.app.RemoteInput
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.input.RemoteInputIntentHelper
import kotlinx.coroutines.delay

@Composable
private fun vietnamese(): Boolean = LocalConfiguration.current.locales[0].language == "vi"

@Composable
internal fun agoText(at: Long): String = when (val a = ageOf(at, System.currentTimeMillis())) {
    Age.Now -> stringResource(R.string.ago_now)
    is Age.Minutes -> stringResource(R.string.ago_minutes, a.n)
    is Age.Hours -> stringResource(R.string.ago_hours, a.n)
    is Age.Days -> stringResource(R.string.ago_days, a.n)
}

// ---------------------------------------------------------------------------------------------------------------
// Home

@Composable
fun HomeScreen(
    state: AdminUiState,
    onRefresh: () -> Unit,
    onReports: () -> Unit,
    onConnection: () -> Unit,
    onMaintenance: (Boolean) -> Unit,
    onMaintenanceSchedule: () -> Unit,
    onChanges: () -> Unit,
) {
    val s = state.summary
    val vi = vietnamese()
    val listState = rememberTransformingLazyColumnState()
    var confirm by rememberSaveable { mutableStateOf<Boolean?>(null) }
    ScreenScaffold(
        scrollState = listState,
        timeText = { TopTime(listState) },
        edgeButton = {
            EdgeButton(onClick = onRefresh, enabled = !state.refreshing) {
                if (state.refreshing) CircularProgressIndicator(modifier = Modifier.size(24.dp))
                else Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.home_refresh))
            }
        },
    ) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            item {
                // Stacked in the middle: on a round screen nothing sits in a corner the edge would cut.
                Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    MoriPlusCoin(30.dp)
                    Spacer(Modifier.height(4.dp))
                    Text("Mori Admin", style = MaterialTheme.typography.titleSmall, color = Ocean.ink, textAlign = TextAlign.Center)
                    if (s?.live == true) LiveLabel(state.streaming)
                    else Text(stringResource(R.string.sample_data), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (s != null) {
                if (state.source == Source.Firebase) item {
                    Button(onClick = onMaintenanceSchedule, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.maintenance_schedule)) },
                        secondaryLabel = { Text(maintenanceStatus(s.control, System.currentTimeMillis())) })
                }
                item { HeroRing(s, vi) }
                item { TrendCard(s) }
                item {
                    Button(
                        onClick = onReports,
                        modifier = Modifier.fillMaxWidth(),
                        colors = if (s.openReports > 0) ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            iconColor = Ocean.bad,
                            secondaryContentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ) else ButtonDefaults.filledTonalButtonColors(),
                        icon = { Icon(Icons.Filled.Warning, contentDescription = null) },
                        secondaryLabel = { Text(if (s.openReports > 0) agoText(s.reports.maxOfOrNull { it.at } ?: s.fetchedAt) else stringResource(R.string.home_reports_none)) },
                        label = { Text("${stringResource(R.string.home_reports)} · ${s.openReports}") },
                    )
                }
                if (s.live) {
                    // What changed on the phones, newest first, and the app switches as they are now.
                    item { ListHeader { Text(stringResource(R.string.home_changes)) } }
                    if (state.changes.isEmpty()) item { NoChanges() }
                    state.changes.take(3).forEach { c -> item { ChangeRow(c) } }
                    if (state.changes.size > 3) {
                        item {
                            FilledTonalButton(onClick = onChanges, modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.home_changes_all, state.changes.size)) })
                        }
                    }
                    s.control?.let { c -> item { ControlCard(c) } }
                }
                item { Stat(stringResource(R.string.home_signups), groupedNumber(s.signupsToday, vi)) }
                item {
                    Stat(stringResource(R.string.home_plus),
                        s.mrr?.let { stringResource(R.string.home_plus_value, groupedNumber(s.plusSubscribers, vi), shortVnd(it, vi)) }
                            ?: stringResource(R.string.home_plus_badge, groupedNumber(s.plusSubscribers, vi)), gold = true)
                }
                s.crashFree?.let { cf ->
                    item { Stat(stringResource(R.string.home_crash_free), String.format(java.util.Locale.ROOT, "%.2f%%", cf).let { if (vi) it.replace('.', ',') else it }) }
                }
                if (s.services.isNotEmpty()) item { ListHeader { Text(stringResource(R.string.home_services)) } }
                s.services.forEach { svc -> item { ServiceRow(svc) } }
                if (state.source == Source.Laptop) item {
                    SwitchButton(
                        checked = s.maintenance,
                        onCheckedChange = { confirm = it },
                        enabled = !state.acting,
                        modifier = Modifier.fillMaxWidth(),
                        secondaryLabel = {
                            Text(stringResource(if (s.maintenance) R.string.home_maintenance_on else R.string.home_maintenance_off))
                        },
                        label = { Text(stringResource(R.string.home_maintenance)) },
                    )
                }
            }
            state.error?.let { error ->
                item {
                    Text(stringResource(error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
                }
            }
            item {
                FilledTonalButton(
                    onClick = onConnection,
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    secondaryLabel = {
                        if (state.streaming) Text(stringResource(R.string.home_live_now))
                        else s?.let { Text(stringResource(R.string.home_updated, agoText(it.fetchedAt).replaceFirstChar { c -> c.lowercase() })) }
                    },
                    label = { Text(stringResource(R.string.home_settings)) },
                )
            }
        }
    }
    val turnOn = confirm
    AlertDialog(
        visible = turnOn != null,
        onDismissRequest = { confirm = null },
        title = { Text(stringResource(if (turnOn == true) R.string.maintenance_on_title else R.string.maintenance_off_title)) },
        text = { Text(stringResource(if (turnOn == true) R.string.maintenance_on_text else R.string.maintenance_off_text)) },
        confirmButton = {
            AlertDialogDefaults.ConfirmButton(onClick = {
                turnOn?.let(onMaintenance)
                confirm = null
            })
        },
        dismissButton = { AlertDialogDefaults.DismissButton(onClick = { confirm = null }) },
    )
}

@Composable
private fun HeroRing(s: Summary, vi: Boolean) {
    val count = remember { Animatable(0f) }
    LaunchedEffect(s.dau) { count.animateTo(s.dau.toFloat(), tween(900, easing = FastOutSlowInEasing)) }
    val up = s.dauChange > 0.0005
    val flat = kotlin.math.abs(s.dauChange) <= 0.0005
    val change = String.format(java.util.Locale.ROOT, "%.1f%%", kotlin.math.abs(s.dauChange) * 100).let { if (vi) it.replace('.', ',') else it }
    // One root: a list item shows a single child.
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        GoalRing(s.goalFraction, Modifier.size(146.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(groupedNumber(count.value.toInt(), vi), fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = Ocean.ink)
                Text(stringResource(R.string.home_active_today), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 104.dp))
                Spacer(Modifier.height(3.dp))
                val tone = if (flat) Ocean.ink3 else if (up) Ocean.good else Ocean.bad
                Text(
                    (if (flat) "• " else if (up) "▲ " else "▼ ") + change,
                    style = MaterialTheme.typography.labelSmall,
                    color = tone,
                    modifier = Modifier
                        .background(tone.copy(alpha = 0.14f), CircleShape)
                        .padding(horizontal = 7.dp, vertical = 1.dp),
                )
            }
        }
        Text(
            stringResource(if (s.live) R.string.home_goal_live else R.string.home_goal, (s.goalFraction * 100).toInt()),
            style = MaterialTheme.typography.labelSmall,
            color = Ocean.sapphire,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
    }
}

@Composable
private fun TrendCard(s: Summary) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(stringResource(R.string.home_trend), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Sparkline(s.spark, Modifier.fillMaxWidth().height(40.dp).semantics { contentDescription = s.spark.joinToString() })
    }
}

@Composable
private fun Stat(label: String, value: String, gold: Boolean = false) {
    // Label above value: stays readable with the watch's large text sizes.
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (gold) Gold.container else MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (gold) Gold.main else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, color = if (gold) Gold.light else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ServiceRow(svc: Service) {
    val label = stringResource(when (svc.state) { "ok" -> R.string.service_ok; "warn" -> R.string.service_warn; else -> R.string.service_down })
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).background(stateColor(svc.state), CircleShape))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(svc.name, style = MaterialTheme.typography.labelMedium)
            Text("${svc.latency} ms · $label", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Connection

@Composable
fun ConnectionScreen(source: Source, address: String?, onDisconnect: () -> Unit) {
    val listState = rememberTransformingLazyColumnState()
    val live = source == Source.Firebase
    ScreenScaffold(scrollState = listState, timeText = { TopTime(listState) }) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            item { ListHeader { Text(stringResource(R.string.settings_title)) } }
            item {
                Text(if (live) stringResource(R.string.settings_source_live) else address.orEmpty(), style = MaterialTheme.typography.titleSmall,
                    color = Ocean.ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            item {
                Text(stringResource(if (live) R.string.settings_live_note else R.string.settings_note), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
            }
            item {
                FilledTonalButton(
                    onClick = onDisconnect,
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(Icons.Filled.Close, contentDescription = null) },
                    label = { Text(stringResource(if (live) R.string.settings_unlink else R.string.settings_signout)) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// The short "done" moment after an action.

@Composable
fun DoneOverlay(message: Int?, onShown: () -> Unit) {
    if (message == null) return
    val grow = remember(message) { Animatable(0.4f) }
    LaunchedEffect(message) {
        grow.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 300f))
        delay(900)
        onShown()
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.88f)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(64.dp).scale(grow.value).background(Ocean.sheen, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Check, contentDescription = null, tint = Ocean.onAccent, modifier = Modifier.size(36.dp)) }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(message), style = MaterialTheme.typography.titleSmall, color = Ocean.ink)
        }
    }
}
