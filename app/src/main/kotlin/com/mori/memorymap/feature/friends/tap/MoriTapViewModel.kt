package com.mori.memorymap.feature.friends.tap

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.cloud.CloudStoreException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class TapPhase { Intro, Preparing, Waiting, Exchanging, Identifying, Review, Connected, Error }

internal enum class TapNotice {
    NoNfc, Off, NoHce, Locked, Radio, Lost, Expired, Offline, AlreadyFriends, Pending, Own, Unavailable,
    ShareUnavailable, Declined, SignIn, Server
}

internal class TapRadio(val role: TapRole, val token: String?, val deadline: Long, val automatic: Boolean = false)

internal data class TapUi(
    val phase: TapPhase = TapPhase.Intro,
    val capabilities: TapCapabilities? = null,
    val role: TapRole? = null,
    val radio: TapRadio? = null,
    val match: TapMatch? = null,
    val notice: TapNotice? = null,
    val busy: Boolean = false,
    /**
     * Owner 2026-12-03 ("chỉ cần chạm đầu điện thoại"): while listening, my own one-use code too, so two phones on this
     * screen find each other with no role to choose; whichever reads first claims, and both see the review popup.
     */
    val offer: String? = null,
)

internal sealed interface TapAction {
    data class Start(val role: TapRole) : TapAction
    data class Hardware(val capabilities: TapCapabilities) : TapAction
    data class Reading(val radio: TapRadio) : TapAction
    data class Read(val radio: TapRadio, val token: String?, val exhausted: Boolean) : TapAction
    data class RadioFailed(val radio: TapRadio) : TapAction
    data object Listen : TapAction
    /** The other phone's code from Bluetooth or a bump (owner 2026-12-03: Mori Tap without NFC). */
    data class Nearby(val token: String) : TapAction
    data object PauseListening : TapAction
    data object Confirm : TapAction
    data object Cancel : TapAction
}

internal class MoriTapViewModel(
    private val repository: MoriTapRepository,
    private val signedIn: () -> Boolean,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val scopeOverride: CoroutineScope? = null,
) : ViewModel() {
    private val scope get() = scopeOverride ?: viewModelScope
    private val ui = MutableStateFlow(TapUi())
    val state = ui.asStateFlow()
    private var operation: Job? = null
    private var listener: Job? = null
    private var expiry: Job? = null
    private var offering: Job? = null
    private var token: String? = null
    private var successPlayed = false
    val successPending get() = !successPlayed

    fun playSuccessOnce(): Boolean {
        if (ui.value.phase != TapPhase.Connected || successPlayed) return false
        successPlayed = true
        return true
    }

    fun dispatch(action: TapAction) {
        when (action) {
            is TapAction.Start -> start(action.role)
            is TapAction.Hardware -> {
                ui.update { it.copy(capabilities = action.capabilities) }
                if (ui.value.radio?.automatic == true && !action.capabilities.supports(TapRole.Connect)) {
                    stopAutomaticReader()
                }
                val role = ui.value.role
                if (role != null && (ui.value.radio != null || ui.value.phase == TapPhase.Preparing)) {
                    problem(action.capabilities, role)?.let(::fail)
                }
            }
            is TapAction.Reading -> scope.launch {
                if (ui.value.radio == action.radio && !action.radio.automatic) {
                    ui.update { it.copy(phase = TapPhase.Exchanging, notice = null) }
                }
            }
            is TapAction.Read -> scope.launch {
                if (ui.value.radio != action.radio) return@launch
                when {
                    action.token != null && MoriTapProtocol.validToken(action.token) -> {
                        if (action.token == ui.value.offer) return@launch
                        dropOffer()
                        ui.update { it.copy(role = TapRole.Connect) }
                        claim(action.token)
                    }
                    action.radio.automatic -> Unit
                    action.exhausted -> fail(TapNotice.Lost)
                    else -> ui.update { it.copy(phase = TapPhase.Waiting, notice = TapNotice.Lost) }
                }
            }
            is TapAction.RadioFailed -> if (ui.value.radio == action.radio) {
                if (action.radio.automatic) stopAutomaticReader() else fail(TapNotice.Radio)
            }
            TapAction.Listen -> listen()
            is TapAction.Nearby -> nearby(action.token)
            TapAction.PauseListening -> { stopAutomaticReader(); if (ui.value.phase == TapPhase.Intro) dropOffer() }
            TapAction.Confirm -> confirm()
            TapAction.Cancel -> reset()
        }
    }

    private fun listen() {
        val state = ui.value
        if (state.phase != TapPhase.Intro || !signedIn()) return
        if (state.radio == null && state.capabilities?.supports(TapRole.Connect) == true) {
            val radio = TapRadio(TapRole.Connect, null, clock() + LIFETIME_MILLIS, automatic = true)
            ui.update { it.copy(radio = radio) }
            expiry = scope.launch {
                delay((radio.deadline - clock()).coerceAtLeast(0))
                if (ui.value.radio == radio) {
                    stopAutomaticReader()
                    listen() // still on screen: a fresh code for the next minute
                }
            }
        }
        // My own code, offered by NFC (when the phone can), Bluetooth and the bump; owner 2026-12-03: no NFC needed.
        if (state.offer != null || offering?.isActive == true) return
        val id = MoriTapProtocol.newToken()
        offering = scope.launch {
            try {
                repository.share(id)
            } catch (_: CloudStoreException) {
                return@launch // reading still works; this phone just is not readable
            }
            if (ui.value.phase != TapPhase.Intro) {
                repository.cancel(id)
                return@launch
            }
            token = id
            ui.update { it.copy(offer = id) }
            watch(id)
            if (ui.value.radio == null) {
                // No NFC reader to renew it: a fresh code each minute while the screen stays open.
                delay(LIFETIME_MILLIS)
                if (ui.value.offer == id && ui.value.phase == TapPhase.Intro) { dropOffer(); listen() }
            }
        }
    }

    /**
     * Bluetooth or a bump found the other phone's code. The phone with the smaller code claims at once; the other gives
     * it four seconds to claim (its own popup then opens from my session), and claims itself only if nothing came.
     */
    private fun nearby(peer: String) {
        val own = ui.value.offer
        if (ui.value.phase != TapPhase.Intro || !MoriTapProtocol.validToken(peer) || peer == own) return
        scope.launch {
            if (own != null && !tapClaimsFirst(own, peer)) {
                delay(4_000)
                if (ui.value.phase != TapPhase.Intro || ui.value.offer != own) return@launch
            }
            dropOffer()
            ui.update { it.copy(role = TapRole.Connect, radio = null) }
            claim(peer)
        }
    }

    /** My own listening code goes away: I read the other phone first, or I left the screen. */
    private fun dropOffer() {
        offering?.cancel()
        offering = null
        val own = ui.value.offer ?: return
        listener?.cancel()
        listener = null
        repository.cancel(own)
        if (token == own) token = null
        ui.update { it.copy(offer = null) }
    }

    private fun stopAutomaticReader() {
        if (ui.value.radio?.automatic != true) return
        expiry?.cancel()
        expiry = null
        dropOffer()
        ui.update { it.copy(radio = null) }
    }

    private fun start(role: TapRole) {
        if (ui.value.phase == TapPhase.Connected || ui.value.busy) return
        reset()
        successPlayed = false
        ui.update { it.copy(role = role) }
        if (!signedIn()) return fail(TapNotice.SignIn)
        val capabilities = ui.value.capabilities ?: return fail(TapNotice.Radio)
        problem(capabilities, role)?.let { return fail(it) }
        val deadline = clock() + LIFETIME_MILLIS
        if (role == TapRole.Connect) {
            ui.update { it.copy(phase = TapPhase.Waiting, radio = TapRadio(role, null, deadline)) }
            timeOutAt(deadline)
            return
        }
        val id = MoriTapProtocol.newToken()
        token = id
        ui.update { it.copy(phase = TapPhase.Preparing) }
        operation = scope.launch {
            try {
                repository.share(id)
                val shareDeadline = clock() + LIFETIME_MILLIS
                ui.update { it.copy(phase = TapPhase.Waiting, radio = TapRadio(role, id, shareDeadline)) }
                timeOutAt(shareDeadline)
                watch(id)
            } catch (failure: CloudStoreException) {
                val notice = notice(failure)
                fail(if (notice == TapNotice.Unavailable) TapNotice.ShareUnavailable else notice)
            }
        }
    }

    private fun claim(id: String) {
        ui.update { it.copy(phase = TapPhase.Identifying, radio = null, notice = null) }
        timeOutAt(clock() + LIFETIME_MILLIS)
        operation = scope.launch {
            try {
                repository.claim(id)
                token = id
                watch(id)
            } catch (_: TapOwnSession) {
                fail(TapNotice.Own)
            } catch (failure: CloudStoreException) {
                fail(notice(failure))
            }
        }
    }

    private fun watch(id: String) {
        listener = scope.launch {
            try {
                repository.observe(id).collect { update ->
                    when (update) {
                        TapUpdate.Waiting -> if (ui.value.notice == TapNotice.Offline) ui.update { it.copy(notice = null) }
                        TapUpdate.Offline -> ui.update { it.copy(notice = TapNotice.Offline) }
                        TapUpdate.Cancelled -> {
                            token = null
                            fail(TapNotice.Declined)
                        }
                        TapUpdate.Connected -> if (ui.value.match != null) {
                            token = null
                            stopJobs()
                            ui.update { it.copy(phase = TapPhase.Connected, radio = null, busy = false, notice = null,
                                match = it.match?.copy(iConfirmed = true, theyConfirmed = true)) }
                        }
                        is TapUpdate.Matched -> review(update.match)
                    }
                }
            } catch (failure: CloudStoreException) {
                fail(notice(failure))
            }
        }
    }

    private suspend fun review(match: TapMatch) {
        if (ui.value.match == null) {
            offering?.cancel()
            ui.update { it.copy(phase = TapPhase.Identifying, radio = null, offer = null) }
            try {
                when (repository.existing(match.pair)) {
                    TapExisting.Friends -> return fail(TapNotice.AlreadyFriends, match)
                    TapExisting.Pending -> return fail(TapNotice.Pending, match)
                    null -> Unit
                }
            } catch (failure: CloudStoreException) {
                // The atomic confirmation still checks the pair on the server if the advisory lookup fails.
                ui.update { it.copy(notice = notice(failure)) }
            }
        }
        ui.update {
            val previous = it.match
            val stableMatch = previous?.copy(iConfirmed = match.iConfirmed, theyConfirmed = match.theyConfirmed) ?: match
            it.copy(phase = TapPhase.Review, radio = null, offer = null, match = stableMatch,
                notice = if (it.notice == TapNotice.Offline) null else it.notice)
        }
    }

    private fun confirm() {
        val current = ui.value
        val match = current.match ?: return
        val id = token ?: return
        if (current.phase != TapPhase.Review || current.busy || match.iConfirmed) return
        ui.update { it.copy(busy = true, notice = null) }
        operation = scope.launch {
            try {
                repository.confirm(id)
            } catch (failure: CloudStoreException) {
                val existing = try { repository.existing(match.pair) } catch (_: CloudStoreException) { null }
                when (existing) {
                    TapExisting.Friends -> fail(TapNotice.AlreadyFriends, match)
                    TapExisting.Pending -> fail(TapNotice.Pending, match)
                    null -> ui.update { it.copy(notice = notice(failure)) }
                }
            } finally {
                if (token == id) ui.update { it.copy(busy = false) }
            }
        }
    }

    private fun timeOutAt(deadline: Long) {
        expiry?.cancel()
        expiry = scope.launch {
            delay((deadline - clock()).coerceAtLeast(0))
            fail(TapNotice.Expired)
        }
    }

    private fun notice(failure: CloudStoreException) = when {
        !signedIn() -> TapNotice.SignIn
        failure.failure == CloudFailure.Offline -> TapNotice.Offline
        failure.failure == CloudFailure.PermissionDenied -> TapNotice.Unavailable
        else -> TapNotice.Server
    }

    private fun problem(capabilities: TapCapabilities, role: TapRole) = when {
        !capabilities.reader -> TapNotice.NoNfc
        !capabilities.enabled -> TapNotice.Off
        !capabilities.unlocked -> TapNotice.Locked
        role == TapRole.Share && !capabilities.hce -> TapNotice.NoHce
        else -> null
    }

    private fun fail(notice: TapNotice, match: TapMatch? = null) {
        stopAndCancel()
        ui.update { it.copy(phase = TapPhase.Error, radio = null, match = match, notice = notice, busy = false) }
    }

    private fun stopJobs() {
        offering?.cancel()
        offering = null
        operation?.cancel()
        listener?.cancel()
        expiry?.cancel()
        operation = null
        listener = null
        expiry = null
    }

    private fun stopAndCancel() {
        stopJobs()
        token?.let(repository::cancel)
        token = null
    }

    private fun reset() {
        stopAndCancel()
        ui.update { TapUi(capabilities = it.capabilities) }
    }

    override fun onCleared() { stopAndCancel() }

    private companion object { const val LIFETIME_MILLIS = 60_000L }
}
