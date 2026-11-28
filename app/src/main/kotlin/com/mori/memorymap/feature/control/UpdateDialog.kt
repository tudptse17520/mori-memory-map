package com.mori.memorymap.feature.control

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriConfirmDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
internal fun UpdateDialog() {
    val current by DirectUpdates.prompt.collectAsState()
    val prompt = current ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun retry() { scope.launch(Dispatchers.IO) { DirectUpdates.check(context.applicationContext, force = true) } }
    MoriConfirmDialog(
        title = stringResource(R.string.control_update_title),
        body = stringResource(when (prompt) {
            UpdatePrompt.Allow -> R.string.apk_update_allow_body
            is UpdatePrompt.Confirm -> R.string.apk_update_ready
            UpdatePrompt.Retry -> R.string.apk_update_retry_body
        }),
        confirm = stringResource(when (prompt) {
            UpdatePrompt.Allow -> R.string.apk_update_settings
            is UpdatePrompt.Confirm -> R.string.apk_update_install
            UpdatePrompt.Retry -> R.string.apk_update_retry
        }),
        dismiss = stringResource(R.string.apk_update_later),
        onDismiss = { DirectUpdates.later(context) },
        onConfirm = {
            try {
                when (prompt) {
                    UpdatePrompt.Allow -> context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.fromParts("package", context.packageName, null)))
                    is UpdatePrompt.Confirm -> context.startActivity(prompt.intent)
                    UpdatePrompt.Retry -> retry()
                }
            } catch (_: ActivityNotFoundException) { DirectUpdates.later(context) }
        }
    )
}
