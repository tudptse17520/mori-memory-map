package com.mori.memorymap.feature.cloud

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** What the sync screen and the Settings row need from [CloudSync] (a fake in tests). */
interface CloudSyncControl {
    val status: StateFlow<SyncStatus>

    fun isEnabled(): Boolean

    fun setEnabled(on: Boolean): Boolean
}

/** The status line, true to what happened (UI16 D1). */
@StringRes
fun syncStatusText(status: SyncStatus): Int = when (status) {
    SyncStatus.Off -> R.string.sync_status_off
    SyncStatus.Syncing -> R.string.sync_status_syncing
    is SyncStatus.Synced -> R.string.sync_status_synced
    is SyncStatus.Waiting -> when (status.failure) {
        CloudFailure.Offline -> R.string.sync_status_waiting
        CloudFailure.PermissionDenied -> R.string.sync_status_denied
        CloudFailure.Other -> R.string.sync_status_failed
    }
}

@Immutable
data class SyncSettingsUiState(val enabled: Boolean = false, val status: SyncStatus = SyncStatus.Off,
    /** A toggle that could not be stored, or no session: said once, then cleared by the next action. */
    val refused: Boolean = false)

/**
 * "Đồng bộ ký ức" (UI16 D1, inferred screen in the Settings style, owner to approve): off by default; on only for the
 * signed-in account and only by the user's own tap.
 */
class SyncSettingsViewModel(
    private val control: CloudSyncControl,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private val enabled = MutableStateFlow(control.isEnabled())
    private val refused = MutableStateFlow(false)
    val state: StateFlow<SyncSettingsUiState> = combine(enabled, control.status, refused) { on, status, no ->
        SyncSettingsUiState(on, status, no)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SyncSettingsUiState(enabled.value, control.status.value))

    fun setEnabled(on: Boolean) {
        val stored = control.setEnabled(on)
        refused.value = !stored
        enabled.value = control.isEnabled()
    }
}
