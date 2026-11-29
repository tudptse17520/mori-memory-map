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

// Connect to the laptop, or link this watch to the real data.

/** Opens the watch keyboard and hands back what was typed. */
@Composable
private fun rememberKeyboard(onText: (key: String, text: String) -> Unit): (key: String, label: String) -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data ?: return@rememberLauncherForActivityResult
        val bundle = RemoteInput.getResultsFromIntent(data) ?: return@rememberLauncherForActivityResult
        for (key in bundle.keySet()) bundle.getCharSequence(key)?.let { onText(key, it.toString()) }
    }
    return { key, label ->
        val intent: Intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(RemoteInput.Builder(key).setLabel(label).build()))
        launcher.launch(intent)
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Connect

@Composable
fun ConnectScreen(state: SetupState, onAddress: (String) -> Unit, onCode: (String) -> Unit, onConnect: () -> Unit) {
    val listState = rememberTransformingLazyColumnState()
    val addressLabel = stringResource(R.string.setup_address)
    val codeLabel = stringResource(R.string.setup_code)
    val keyboard = rememberKeyboard { key, text -> if (key == "address") onAddress(text) else onCode(text) }
    ScreenScaffold(
        scrollState = listState,
        timeText = { TopTime(listState) },
        edgeButton = {
            EdgeButton(onClick = onConnect, enabled = state.ready) {
                if (state.busy) CircularProgressIndicator(modifier = Modifier.size(24.dp))
                else Text(stringResource(R.string.setup_connect))
            }
        },
    ) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    MoriPlusCoin(48.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.titleMedium)
                }
            }
            item {
                Text(
                    stringResource(R.string.setup_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                )
            }
            item {
                FilledTonalButton(
                    onClick = { keyboard("address", addressLabel) },
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                    secondaryLabel = { Text(state.address.ifEmpty { stringResource(R.string.setup_address_none) }) },
                    label = { Text(addressLabel) },
                )
            }
            item {
                FilledTonalButton(
                    onClick = { keyboard("code", codeLabel) },
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                    secondaryLabel = {
                        Text(if (state.code.isEmpty()) stringResource(R.string.setup_code_none) else "•".repeat(state.code.length))
                    },
                    label = { Text(codeLabel) },
                )
            }
            state.error?.let { error ->
                item {
                    Text(
                        stringResource(error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Link (real data, anywhere): the code a person admin types on the Mori Admin page.

@Composable
fun LinkScreen(state: LinkState) {
    val listState = rememberTransformingLazyColumnState()
    ScreenScaffold(scrollState = listState, timeText = { TopTime(listState) }) { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    MoriPlusCoin(44.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.link_title), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                }
            }
            item {
                val code = state.code
                Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                    if (code == null) CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    else Text(code.take(3) + " " + code.drop(3), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Ocean.ink,
                        letterSpacing = 3.sp, modifier = Modifier
                            .background(Ocean.cardHigh, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 6.dp)
                            .semantics { contentDescription = code.toList().joinToString(" ") })
                }
            }
            item {
                Text(stringResource(R.string.link_steps), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp))
            }
            state.error?.let { error ->
                item {
                    Text(stringResource(error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
                }
            }
            item {
                Text(stringResource(R.string.link_waiting), style = MaterialTheme.typography.labelSmall, color = Ocean.sapphire,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
