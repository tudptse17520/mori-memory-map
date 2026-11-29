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

// ---------------------------------------------------------------------------------------------------------------
// Reports

@Composable
private fun severityText(severity: String): String = stringResource(
    when (severity) { "high" -> R.string.report_severity_high; "medium" -> R.string.report_severity_medium; else -> R.string.report_severity_low },
)

/** Report reasons and kinds: the real data stores codes, the laptop sample stores Vietnamese words. */
@Composable
internal fun reasonText(reason: String): String = when (reason) {
    "spam" -> stringResource(R.string.reason_spam)
    "harassment" -> stringResource(R.string.reason_harassment)
    "inappropriate" -> stringResource(R.string.reason_inappropriate)
    "other" -> stringResource(R.string.reason_other)
    else -> reason.cap()
}

@Composable
private fun kindText(kind: String): String = when (kind) {
    "share" -> stringResource(R.string.kind_share)
    "profile" -> stringResource(R.string.kind_profile)
    else -> kind
}

private fun severityColor(severity: String): Color = when (severity) { "high" -> Ocean.bad; "medium" -> Ocean.warn; else -> Ocean.ink3 }

@Composable
fun ReportsScreen(reports: List<Report>, onOpen: (String) -> Unit) {
    val listState = rememberTransformingLazyColumnState()
    ScreenScaffold(scrollState = listState, timeText = { TopTime(listState) }) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            item { ListHeader { Text(stringResource(R.string.reports_title)) } }
            if (reports.isEmpty()) item {
                Text(stringResource(R.string.home_reports_none), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
            }
            reports.forEach { r ->
                item {
                    FilledTonalButton(
                        onClick = { onOpen(r.id) },
                        modifier = Modifier.fillMaxWidth(),
                        icon = { Box(Modifier.size(10.dp).background(severityColor(r.severity), CircleShape)) },
                        secondaryLabel = { Text("${severityText(r.severity)} · ${agoText(r.at)}") },
                        label = { Text(reasonText(r.reason)) },
                    )
                }
            }
        }
    }
}

@Composable
fun ReportScreen(report: Report?, acting: Boolean, onSet: (String) -> Unit) {
    val listState = rememberTransformingLazyColumnState()
    ScreenScaffold(scrollState = listState, timeText = { TopTime(listState) }) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            if (report == null) return@TransformingLazyColumn
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        severityText(report.severity),
                        style = MaterialTheme.typography.labelSmall,
                        color = severityColor(report.severity),
                        modifier = Modifier
                            .background(severityColor(report.severity).copy(alpha = 0.16f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(reasonText(report.reason), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    Text("${kindText(report.kind)} · ${agoText(report.at)}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
            item {
                Text(stringResource(R.string.report_private), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp))
            }
            item {
                Button(
                    onClick = { onSet("resolved") },
                    enabled = !acting,
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(Icons.Filled.Check, contentDescription = null) },
                    label = { Text(stringResource(R.string.report_resolve)) },
                )
            }
            item {
                FilledTonalButton(
                    onClick = { onSet("dismissed") },
                    enabled = !acting,
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(Icons.Filled.Close, contentDescription = null) },
                    label = { Text(stringResource(R.string.report_dismiss)) },
                )
            }
        }
    }
}
