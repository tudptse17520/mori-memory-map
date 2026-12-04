package com.mori.admin.wear

import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay

// What changed in Mori, in words: the home section, the full list and the moment a change arrives.

@Composable
internal fun changeText(c: Change): String = when (c.kind) {
    ChangeKind.Opened -> stringResource(R.string.change_opened, c.subject)
    ChangeKind.NewProfile -> stringResource(R.string.change_new_profile, c.subject)
    ChangeKind.PlusOn -> stringResource(R.string.change_plus_on, c.subject)
    ChangeKind.NewReport -> stringResource(R.string.change_new_report, reasonText(c.subject))
    ChangeKind.Resolved -> stringResource(R.string.change_resolved, reasonText(c.subject))
    ChangeKind.Dismissed -> stringResource(R.string.change_dismissed, reasonText(c.subject))
    ChangeKind.MaintenanceOn -> stringResource(R.string.change_maintenance_on)
    ChangeKind.MaintenanceOff -> stringResource(R.string.change_maintenance_off)
    ChangeKind.UpdateRequired -> stringResource(R.string.change_update_required, versionLabel(c.subject.toIntOrNull() ?: 0))
    ChangeKind.UpdateCleared -> stringResource(R.string.change_update_cleared)
    ChangeKind.FeaturePaused -> stringResource(R.string.change_feature_paused, featureName(c.subject))
    ChangeKind.FeatureResumed -> stringResource(R.string.change_feature_resumed, featureName(c.subject))
    ChangeKind.AnnouncementOn -> stringResource(R.string.change_announcement_on, c.subject)
    ChangeKind.AnnouncementOff -> stringResource(R.string.change_announcement_off, c.subject)
    ChangeKind.AdminAction -> c.subject
}.cap()

/** Every line on the watch starts with a capital (owner 2026-11-15), also the admin log written in lower case. */
internal fun String.cap(): String = replaceFirstChar { it.titlecase() }

private fun changeColor(kind: ChangeKind): Color = when (kind) {
    ChangeKind.NewReport, ChangeKind.MaintenanceOn -> Ocean.bad
    ChangeKind.UpdateRequired, ChangeKind.FeaturePaused, ChangeKind.AnnouncementOn -> Ocean.warn
    ChangeKind.Opened, ChangeKind.NewProfile, ChangeKind.Resolved, ChangeKind.MaintenanceOff, ChangeKind.FeatureResumed -> Ocean.good
    ChangeKind.PlusOn -> Ocean.sapphire
    else -> Ocean.ink3
}

/** The app's feature switches by the key config/app uses (same names as the Mori Admin page). */
@Composable
internal fun featureName(key: String): String = when (key) {
    "world3d" -> stringResource(R.string.feature_world3d)
    "droneFlight" -> stringResource(R.string.feature_droneFlight)
    "trips" -> stringResource(R.string.feature_trips)
    "artMap" -> stringResource(R.string.feature_artMap)
    "passport" -> stringResource(R.string.feature_passport)
    "constellation" -> stringResource(R.string.feature_constellation)
    "capsules" -> stringResource(R.string.feature_capsules)
    "jar" -> stringResource(R.string.feature_jar)
    "postcard" -> stringResource(R.string.feature_postcard)
    "liveLocation" -> stringResource(R.string.feature_liveLocation)
    "drops" -> stringResource(R.string.feature_drops)
    "crossings" -> stringResource(R.string.feature_crossings)
    "duo" -> stringResource(R.string.feature_duo)
    "flames" -> stringResource(R.string.feature_flames)
    "games" -> stringResource(R.string.feature_games)
    "look" -> stringResource(R.string.feature_look)
    "cameraStudio" -> stringResource(R.string.feature_cameraStudio)
    "groupChats" -> stringResource(R.string.feature_groupChats)
    "moriTap" -> stringResource(R.string.feature_moriTap)
    else -> key
}

/** Version codes the page offers for a forced update, by their names on Google Play. */
@Composable
internal fun versionLabel(code: Int): String = when (code) {
    15 -> "0.15.0"
    16 -> "0.16.2"
    17 -> "0.17.0"
    18 -> "0.18.0"
    54 -> "0.19.35"
    59 -> "0.19.40"
    61 -> "0.19.42"
    63 -> "0.19.44"
    64 -> "0.19.45"
    65 -> "0.19.46"
    66 -> "0.19.47"
    67 -> "0.19.48"
    68 -> "0.19.49"
    69 -> "0.19.50"
    70 -> "0.19.51"
    71 -> "0.19.52"
    72 -> "0.19.53"
    73 -> "0.19.54"
    74 -> "0.19.55"
    75 -> "0.19.56"
    76 -> "0.19.57"
    77 -> "0.19.58"
    78 -> "0.19.59"
    79 -> "0.19.60"
    80 -> "0.19.61"
    81 -> "0.19.62"
    82 -> "0.19.63"
    83 -> "0.19.64"
    84 -> "0.19.65"
    85 -> "0.19.66"
    86 -> "0.19.67"
    else -> stringResource(R.string.version_code, code)
}

@Composable
fun ChangeRow(c: Change) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).background(changeColor(c.kind), CircleShape))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(changeText(c), style = MaterialTheme.typography.labelMedium)
            Text(listOfNotNull(c.by, agoText(c.at)).joinToString(" · "), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ChangesScreen(changes: List<Change>, streaming: Boolean) {
    val listState = rememberTransformingLazyColumnState()
    ScreenScaffold(scrollState = listState, timeText = { TopTime(listState) }) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            item { ListHeader { Text(stringResource(R.string.changes_title)) } }
            item { LiveLabel(streaming) }
            if (changes.isEmpty()) item { NoChanges() }
            changes.forEach { c -> item { ChangeRow(c) } }
        }
    }
}

@Composable
internal fun NoChanges() {
    Text(stringResource(R.string.home_changes_none), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp))
}

/** "Real data · live" with a green dot while the listeners are open. */
@Composable
internal fun LiveLabel(streaming: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).background(if (streaming) Ocean.good else Ocean.ink3, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(if (streaming) R.string.live_streaming else R.string.live_data), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The app switches as phones see them right now: forced update, paused features, the in-app notice. */
@Composable
fun ControlCard(c: Control) {
    val paused = c.paused.sorted().map { featureName(it) }
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(stringResource(R.string.control_title), style = MaterialTheme.typography.labelMedium, color = Ocean.sapphire, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        ControlLine(stringResource(R.string.control_update),
            if (c.minVersionCode > 0) stringResource(R.string.control_update_min, versionLabel(c.minVersionCode)) else stringResource(R.string.control_none),
            if (c.minVersionCode > 0) Ocean.warn else null)
        ControlLine(stringResource(R.string.control_paused),
            if (paused.isEmpty()) stringResource(R.string.control_none) else paused.joinToString(", "), if (paused.isEmpty()) null else Ocean.warn)
        ControlLine(stringResource(R.string.control_notice), c.announcement ?: stringResource(R.string.control_none), if (c.announcement != null) Ocean.ink else null)
    }
}

@Composable
private fun ControlLine(label: String, value: String, tone: Color?) {
    Column(Modifier.padding(top = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelMedium, color = tone ?: MaterialTheme.colorScheme.onSurface)
    }
}

/** The moment an important change arrives while the app is open: a pill slides down for a few seconds. */
@Composable
fun ChangeBanner(change: Change?, onShown: () -> Unit) {
    if (change == null) return
    val drop = remember(change.key) { Animatable(-60f) }
    LaunchedEffect(change.key) {
        drop.animateTo(0f, tween(260))
        delay(3_500)
        drop.animateTo(-80f, tween(220))
        onShown()
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Row(
            Modifier
                .padding(top = 30.dp)
                .padding(horizontal = 24.dp)
                .widthIn(max = 210.dp)
                .graphicsLayer { translationY = drop.value * density }
                .background(Ocean.cardHigh, RoundedCornerShape(18.dp))
                .padding(horizontal = 12.dp, vertical = 7.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).background(changeColor(change.kind), CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(changeText(change), style = MaterialTheme.typography.labelSmall, color = Ocean.ink, textAlign = TextAlign.Start)
        }
    }
}
