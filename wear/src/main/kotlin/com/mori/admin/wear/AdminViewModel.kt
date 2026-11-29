package com.mori.admin.wear

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the watch is. The stack keeps the way back for swipe-to-dismiss. */
sealed interface Screen {
    data object Home : Screen
    data object Reports : Screen
    data class ReportDetail(val id: String) : Screen
    data object Connection : Screen
    data object Changes : Screen
    data object Maintenance : Screen
}

/**
 * Where the data comes from. The real Firestore whenever the build carries the Mori Firebase config (always, owner
 * 2026-11-14); the laptop's sample console only in a build without it.
 */
enum class Source { Firebase, Laptop }

/** The laptop connect form: what has been typed so far, never shown back in full for the code. */
data class SetupState(
    val address: String = "",
    val code: String = "",
    val busy: Boolean = false,
    @StringRes val error: Int? = null,
) {
    val ready: Boolean get() = normalizeAddress(address) != null && isAccessCode(code) && !busy
}

/** Linking with the real data: the code shown on the watch until a person admin types it on the page. */
data class LinkState(val code: String? = null, val busy: Boolean = true, @StringRes val error: Int? = null)

data class AdminUiState(
    val source: Source = Source.Firebase,
    val connected: Boolean = false,
    val setup: SetupState = SetupState(),
    val link: LinkState = LinkState(),
    val summary: Summary? = null,
    val refreshing: Boolean = false,
    @StringRes val error: Int? = null,
    val stack: List<Screen> = listOf(Screen.Home),
    /** A short "done" moment after an action (string resource), cleared by the screen. */
    @StringRes val done: Int? = null,
    val acting: Boolean = false,
    /** Real data only: the listeners are open and every change on a phone arrives at once. */
    val streaming: Boolean = false,
    /** What changed in Mori, newest first (real data only). */
    val changes: List<Change> = emptyList(),
    /** The latest important change, shown for a moment over the screen, cleared by it. */
    val flash: Change? = null,
)

class AdminViewModel(application: Application) : AndroidViewModel(application) {
    private val api = AdminApi(application)
    private val firebase: FirebaseSource? = if (FirebaseSource.available) runCatching { FirebaseSource(application) }.getOrNull() else null
    private var linkJob: Job? = null
    private var liveJob: Job? = null
    private var visible = false
    /** The last live picture, kept while the app is closed so reopening shows what changed in between. */
    private var lastSnap: LiveSnapshot? = null

    private val _state = MutableStateFlow(initial())
    val state: StateFlow<AdminUiState> = _state.asStateFlow()

    init {
        if (_state.value.source == Source.Firebase) startFirebase()
    }

    private fun initial(): AdminUiState {
        val source = if (firebase != null) Source.Firebase else Source.Laptop
        return if (source == Source.Firebase) AdminUiState(source = source, summary = api.lastSummary()?.takeIf { it.live })
        else AdminUiState(source = source, connected = api.isConnected, setup = SetupState(address = api.address.orEmpty()),
            summary = api.lastSummary()?.takeIf { !it.live })
    }

    // ---- Firebase: sign in, then either read (linked) or offer a code and wait for the admin to type it.
    private fun startFirebase() {
        val fb = firebase ?: return
        linkJob?.cancel()
        linkJob = viewModelScope.launch {
            try {
                val uid = fb.signIn()
                if (fb.isLinked()) {
                    _state.update { it.copy(connected = true, link = LinkState(busy = false)) }
                    if (visible) startLive()
                    // Unlinked from the page: back to the code.
                    fb.linked(uid).first { !it }
                    unlinked()
                    return@launch
                }
                while (true) {
                    val code = fb.offerCode()
                    _state.update { it.copy(link = LinkState(code = code, busy = false)) }
                    val linked = kotlinx.coroutines.withTimeoutOrNull(8 * 60_000L) { fb.linked(uid).first { it } } == true
                    fb.forgetCode(code)
                    if (linked) {
                        _state.update { it.copy(connected = true, link = LinkState(busy = false), done = R.string.link_done) }
                        if (visible) startLive()
                        fb.linked(uid).first { !it }
                        unlinked()
                        return@launch
                    }
                }
            } catch (e: AdminError) {
                // Refused by the rules while linking: the project does not have the watch-link rules yet.
                val error = if (e is AdminError.Session) R.string.error_link_denied else messageFor(e)
                _state.update { it.copy(link = LinkState(busy = false, error = error)) }
                delay(10_000)
                startFirebase()
            }
        }
    }

    private fun unlinked() {
        liveJob?.cancel()
        lastSnap = null
        api.forgetLast()
        _state.value = AdminUiState(source = Source.Firebase)
        startFirebase()
    }

    /** The app is on screen: live listeners (real data) or a fresh summary (laptop). */
    fun shown() {
        visible = true
        if (_state.value.source == Source.Firebase) { if (_state.value.connected) startLive() } else refresh(quiet = true)
    }

    /** The app left the screen: the listeners close, nothing keeps running. */
    fun hidden() {
        visible = false
        liveJob?.cancel()
        liveJob = null
        _state.update { it.copy(streaming = false) }
    }

    /** Every 30 s on screen: the laptop is asked again; the real data needs nothing, it arrives by itself. */
    fun tick() {
        if (_state.value.source == Source.Laptop) refresh(quiet = true)
    }

    private fun startLive() {
        val fb = firebase ?: return
        liveJob?.cancel()
        liveJob = viewModelScope.launch {
            try {
                fb.live().collect { snap ->
                    val now = System.currentTimeMillis()
                    // The offline copy is shown at once but never compared: a change it misses would look like
                    // something that just happened when the server catches up.
                    val before = lastSnap
                    val added = when {
                        snap.fromCache -> emptyList()
                        before == null -> LiveFeed.history(snap, fb.recentLog(), now)
                        else -> LiveFeed.diff(before, snap, java.time.LocalDate.now().toString(), now)
                    }
                    if (!snap.fromCache) lastSnap = snap
                    val summary = LiveSummary.from(snap, now)
                    val old = _state.value.summary
                    _state.update {
                        it.copy(summary = summary, streaming = true, refreshing = false, error = null,
                            changes = LiveFeed.merge(it.changes, added),
                            flash = if (before != null) added.firstOrNull { c -> c.important } ?: it.flash else it.flash)
                    }
                    // The tile and the complication follow when what they show moved.
                    if (old == null || old.dau != summary.dau || old.openReports != summary.openReports || old.maintenance != summary.maintenance) {
                        api.remember(summary)
                    }
                }
            } catch (e: AdminError) {
                _state.update { it.copy(streaming = false, refreshing = false) }
                if (e is AdminError.Session) {
                    lost(e)
                } else {
                    _state.update { it.copy(error = messageFor(e)) }
                    delay(10_000)
                    if (visible) startLive()
                }
            }
        }
    }

    fun flashShown() = _state.update { it.copy(flash = null) }

    // ---- Laptop (sample data on the home Wi-Fi).
    fun setAddress(text: String) {
        _state.update { it.copy(setup = it.setup.copy(address = text.trim(), error = null)) }
    }

    fun setCode(text: String) = _state.update { it.copy(setup = it.setup.copy(code = text.filter(Char::isDigit).take(6), error = null)) }

    fun connect() {
        val setup = _state.value.setup
        val address = normalizeAddress(setup.address) ?: return
        if (!isAccessCode(setup.code) || setup.busy) return
        _state.update { it.copy(setup = setup.copy(address = address, busy = true, error = null)) }
        viewModelScope.launch {
            try {
                api.connect(address, setup.code)
                val summary = api.summary()
                _state.update {
                    it.copy(connected = true, summary = summary, error = null, stack = listOf(Screen.Home),
                        setup = SetupState(address = address))
                }
            } catch (e: AdminError) {
                _state.update { it.copy(setup = it.setup.copy(busy = false, code = "", error = messageFor(e))) }
            }
        }
    }

    private suspend fun fetch(): Summary = when (_state.value.source) {
        Source.Firebase -> firebase!!.summary().also { api.remember(it) }
        Source.Laptop -> api.summary()
    }

    /** Fetches a fresh summary (laptop) or reopens the live listeners (real data). [quiet] keeps the spinner away. */
    fun refresh(quiet: Boolean = false) {
        if (!_state.value.connected || _state.value.refreshing) return
        if (_state.value.source == Source.Firebase) {
            if (!quiet) _state.update { it.copy(refreshing = true) }
            startLive()
            return
        }
        if (!quiet) _state.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            try {
                val summary = fetch()
                _state.update { it.copy(summary = summary, refreshing = false, error = null) }
            } catch (e: AdminError) {
                lost(e)
            }
        }
    }

    fun open(screen: Screen) = _state.update { it.copy(stack = it.stack + screen) }

    fun back() = _state.update { if (it.stack.size > 1) it.copy(stack = it.stack.dropLast(1)) else it }

    fun setReport(id: String, status: String) {
        if (_state.value.acting) return
        _state.update { it.copy(acting = true) }
        viewModelScope.launch {
            try {
                if (_state.value.source == Source.Firebase) firebase!!.setReport(id, status) else api.setReport(id, status)
                // Real data: the listener brings the new counts; until then the handled report leaves the list here.
                val current = _state.value.summary
                val summary = if (_state.value.source == Source.Firebase && liveJob?.isActive == true && current != null) {
                    current.copy(reports = current.reports.filterNot { r -> r.id == id }, openReports = (current.openReports - 1).coerceAtLeast(0))
                } else fetch()
                _state.update {
                    it.copy(
                        summary = summary, acting = false,
                        done = if (status == "resolved") R.string.report_done_resolved else R.string.report_done_dismissed,
                        // Back to the list, or home when nothing is left in it.
                        stack = it.stack.filterNot { s -> s is Screen.ReportDetail }
                            .let { s -> if (summary.reports.isEmpty()) s.filterNot { x -> x is Screen.Reports } else s },
                    )
                }
            } catch (e: AdminError) {
                _state.update { it.copy(acting = false) }
                lost(e)
            }
        }
    }

    fun setMaintenance(on: Boolean) {
        if (_state.value.source != Source.Laptop) return
        if (_state.value.acting) return
        _state.update { it.copy(acting = true) }
        viewModelScope.launch {
            try {
                api.setMaintenance(on)
                val summary = fetch()
                _state.update { it.copy(summary = summary, acting = false) }
            } catch (e: AdminError) {
                _state.update { it.copy(acting = false) }
                lost(e)
            }
        }
    }

    fun saveMaintenance(window: MaintenanceWindow?, extend: Boolean) {
        val source = firebase ?: return
        if (_state.value.source != Source.Firebase || _state.value.acting) return
        _state.update { it.copy(acting = true, error = null) }
        viewModelScope.launch {
            try {
                source.setMaintenance(window, extend)
                val refreshed = if (liveJob?.isActive == true) null else fetch()
                _state.update { it.copy(summary = refreshed ?: it.summary, acting = false, done = R.string.maintenance_saved) }
            } catch (error: AdminError) {
                _state.update { it.copy(acting = false) }
                lost(error)
            }
        }
    }

    fun doneShown() = _state.update { it.copy(done = null) }

    fun disconnect() {
        if (_state.value.source == Source.Firebase) {
            viewModelScope.launch {
                liveJob?.cancel()
                runCatching { firebase?.unlink() }
                unlinked()
            }
        } else {
            api.disconnect()
            _state.update { AdminUiState(source = Source.Laptop, setup = SetupState(address = api.address.orEmpty())) }
        }
    }

    private fun lost(e: AdminError) {
        if (e is AdminError.Session && _state.value.source == Source.Laptop) {
            // The laptop restarted and printed a new code: back to the connect form, address kept.
            _state.update {
                AdminUiState(source = Source.Laptop, setup = SetupState(address = api.address.orEmpty(), error = R.string.error_session),
                    summary = it.summary)
            }
        } else if (e is AdminError.Session) {
            // No longer linked: the code again.
            unlinked()
        } else {
            _state.update { it.copy(refreshing = false, error = messageFor(e)) }
        }
    }

    override fun onCleared() {
        api.release()
    }

    private fun messageFor(e: AdminError): Int = when (e) {
        AdminError.WrongCode -> R.string.error_code
        AdminError.Locked -> R.string.error_locked
        AdminError.Network -> if (_state.value.source == Source.Firebase) R.string.error_network_live else R.string.error_network
        AdminError.Session -> R.string.error_session
        AdminError.Server -> R.string.error_server
    }
}
