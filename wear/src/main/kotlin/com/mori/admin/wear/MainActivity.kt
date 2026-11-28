package com.mori.admin.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.foundation.BasicSwipeToDismissBox
import androidx.wear.compose.foundation.rememberSwipeToDismissBoxState
import androidx.wear.compose.material3.AppScaffold
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model: AdminViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // While the app is on screen: live listeners on the real data (every change on a phone arrives at once), or the
        // laptop asked every 30 s. Everything stops when the app leaves the screen.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.shown()
                try {
                    while (true) {
                        delay(30_000)
                        model.tick()
                    }
                } finally {
                    model.hidden()
                }
            }
        }
        setContent {
            MoriAdminTheme {
                val state by model.state.collectAsState()
                // Each screen shows its own time (ScreenScaffold), which scrolls away with the list; none at app level.
                AppScaffold(timeText = {}, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
                    if (!state.connected && state.source == Source.Firebase) {
                        LinkScreen(state.link)
                    } else if (!state.connected) {
                        ConnectScreen(state.setup, model::setAddress, model::setCode, model::connect)
                    } else {
                        Navigation(state)
                    }
                    if (state.connected) ChangeBanner(state.flash, model::flashShown)
                    DoneOverlay(state.done, model::doneShown)
                }
            }
        }
    }

    @Composable
    private fun Navigation(state: AdminUiState) {
        val top = state.stack.last()
        val below = state.stack.getOrNull(state.stack.size - 2)
        BackHandler(enabled = below != null) { model.back() }
        // A fresh swipe state for each depth, so a finished swipe never leaves the next screen half dismissed.
        key(state.stack.size) {
            BasicSwipeToDismissBox(
                onDismissed = model::back,
                state = rememberSwipeToDismissBoxState(),
                backgroundKey = below ?: Screen.Home,
                contentKey = top,
                userSwipeEnabled = below != null,
            ) { isBackground ->
                val screen = if (isBackground) below else top
                if (screen != null) Render(screen, state)
            }
        }
    }

    @Composable
    private fun Render(screen: Screen, state: AdminUiState) {
        when (screen) {
            Screen.Home -> HomeScreen(
                state = state,
                onRefresh = { model.refresh() },
                onReports = { model.open(Screen.Reports) },
                onConnection = { model.open(Screen.Connection) },
                onMaintenance = model::setMaintenance,
                onMaintenanceSchedule = { model.open(Screen.Maintenance) },
                onChanges = { model.open(Screen.Changes) },
            )
            Screen.Reports -> ReportsScreen(state.summary?.reports.orEmpty()) { model.open(Screen.ReportDetail(it)) }
            is Screen.ReportDetail -> ReportScreen(
                report = state.summary?.reports?.firstOrNull { it.id == screen.id },
                acting = state.acting,
            ) { status -> model.setReport(screen.id, status) }
            Screen.Connection -> ConnectionScreen(state.source, state.setup.address, model::disconnect)
            Screen.Changes -> ChangesScreen(state.changes, state.streaming)
            Screen.Maintenance -> MaintenanceScreen(state, model::saveMaintenance)
        }
    }
}
