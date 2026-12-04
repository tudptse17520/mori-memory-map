package com.mori.memorymap.feature.friends.tap

import com.mori.memorymap.feature.cloud.CloudFailure
import com.mori.memorymap.feature.cloud.CloudStoreException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoriTapTest {
    private val token = MoriTapProtocol.newToken()

    @Test fun cardExchangesOnlyOneVersionedCapabilityPerSelection() {
        val card = MoriTapProtocol.Card()
        assertNull(MoriTapProtocol.tokenFrom(card.answer(MoriTapProtocol.readToken, token)))
        assertTrue(MoriTapProtocol.accepted(card.answer(MoriTapProtocol.selectAid, token)))
        val response = card.answer(MoriTapProtocol.readToken, token)
        assertEquals(27, response.size)
        assertEquals(token, MoriTapProtocol.tokenFrom(response))
        assertNull(MoriTapProtocol.tokenFrom(card.answer(MoriTapProtocol.readToken, token)))
        assertNull(MoriTapProtocol.tokenFrom(response.copyOf(response.size - 1)))
        response[0] = 2
        assertNull(MoriTapProtocol.tokenFrom(response))
        assertNotEquals(MoriTapProtocol.newToken(), token)
        assertFalse(MoriTapProtocol.validToken("0".repeat(47)))
    }

    @Test fun badAidHeaderLengthAndVersionAreRejected() {
        val card = MoriTapProtocol.Card()
        val badAid = MoriTapProtocol.selectAid.also { it[6] = 0 }
        assertFalse(MoriTapProtocol.accepted(card.answer(badAid, token)))
        assertFalse(MoriTapProtocol.accepted(card.answer(MoriTapProtocol.selectAid, null)))
        assertTrue(MoriTapProtocol.accepted(card.answer(MoriTapProtocol.selectAid, token)))
        val goodRead = MoriTapProtocol.readToken
        for (index in goodRead.indices) {
            val bad = goodRead.copyOf().also { it[index] = 0x7f }
            assertNull(MoriTapProtocol.tokenFrom(card.answer(bad, token)))
        }
        assertNull(MoriTapProtocol.tokenFrom(card.answer(goodRead.copyOf(2), token)))
        card.reset()
        assertNull(MoriTapProtocol.tokenFrom(card.answer(goodRead, token)))
    }

    @Test fun cachedDataAndLocalConfirmationNeverShowSuccess() = withModel { model, server ->
        model.dispatch(TapAction.Start(TapRole.Connect))
        val radio = checkNotNull(model.state.value.radio)
        model.dispatch(TapAction.Reading(radio))
        assertEquals(TapPhase.Exchanging, model.state.value.phase)
        model.dispatch(TapAction.Read(radio, token, true))
        assertEquals(TapPhase.Identifying, model.state.value.phase)
        server.updates.value = TapUpdate.Matched(match)
        assertEquals(TapPhase.Review, model.state.value.phase)
        model.dispatch(TapAction.Confirm)
        assertEquals(1, server.confirmations)
        assertFalse(model.playSuccessOnce())
        server.updates.value = TapUpdate.Offline
        assertEquals(TapNotice.Offline, model.state.value.notice)
        server.updates.value = TapUpdate.Matched(match.copy(iConfirmed = true))
        assertFalse(model.playSuccessOnce())
        model.dispatch(TapAction.Confirm)
        assertEquals(1, server.confirmations)
        server.updates.value = TapUpdate.Connected
        assertEquals(TapPhase.Connected, model.state.value.phase)
        assertTrue(model.playSuccessOnce())
        assertFalse(model.playSuccessOnce())
        model.dispatch(TapAction.Cancel)
        assertTrue(server.cancelled.isEmpty())
    }

    @Test fun changingRolesAndDisablingNfcReleaseThePreviousSession() = withModel { model, server ->
        model.dispatch(TapAction.Start(TapRole.Share))
        val sharing = checkNotNull(model.state.value.radio)
        assertEquals(TapRole.Share, sharing.role)
        model.dispatch(TapAction.Start(TapRole.Connect))
        assertEquals(listOf(sharing.token), server.cancelled)
        model.dispatch(TapAction.Read(sharing, token, true))
        assertEquals(TapPhase.Waiting, model.state.value.phase)
        val reading = checkNotNull(model.state.value.radio)
        model.dispatch(TapAction.Read(reading, null, false))
        assertEquals(TapNotice.Lost, model.state.value.notice)
        model.dispatch(TapAction.Hardware(capabilities.copy(enabled = false)))
        assertEquals(TapPhase.Error, model.state.value.phase)
        assertEquals(TapNotice.Off, model.state.value.notice)
        assertNull(model.state.value.radio)
    }

    @Test fun aReaderWithoutHceCanStillConnectAndAnExhaustedReadOffersRetry() = withModel { model, _ ->
        model.dispatch(TapAction.Hardware(capabilities.copy(hce = false)))
        model.dispatch(TapAction.Start(TapRole.Share))
        assertEquals(TapNotice.NoHce, model.state.value.notice)
        model.dispatch(TapAction.Start(TapRole.Connect))
        val radio = checkNotNull(model.state.value.radio)
        model.dispatch(TapAction.Read(radio, null, true))
        assertEquals(TapNotice.Lost, model.state.value.notice)
        assertNull(model.state.value.radio)
        model.dispatch(TapAction.Start(TapRole.Connect))
        assertEquals(TapPhase.Waiting, model.state.value.phase)
    }

    @Test fun pendingInviteIsPreservedAndTapOfferIsCancelled() = withModel { model, server ->
        server.already = TapExisting.Pending
        model.dispatch(TapAction.Start(TapRole.Connect))
        model.dispatch(TapAction.Read(checkNotNull(model.state.value.radio), token, true))
        server.updates.value = TapUpdate.Matched(match)
        assertEquals(TapNotice.Pending, model.state.value.notice)
        assertEquals(listOf(token), server.cancelled)
        assertFalse(model.playSuccessOnce())
    }

    @Test fun automaticReaderOnlyOpensReviewAfterTheServerIdentifiesThePeer() = withModel { model, server ->
        model.dispatch(TapAction.Listen)
        val radio = checkNotNull(model.state.value.radio)
        assertTrue(radio.automatic)
        assertEquals(TapPhase.Intro, model.state.value.phase)
        model.dispatch(TapAction.Read(radio, null, true))
        assertEquals(TapPhase.Intro, model.state.value.phase)
        model.dispatch(TapAction.Read(radio, token, true))
        assertEquals(TapPhase.Identifying, model.state.value.phase)
        assertNull(model.state.value.radio)
        server.updates.value = TapUpdate.Matched(match)
        assertEquals(TapPhase.Review, model.state.value.phase)
        assertEquals(0, server.confirmations)
    }

    @Test fun leavingAutomaticListeningDropsLateCallbacksAndKeepsManualSharingAvailable() = withModel { model, _ ->
        model.dispatch(TapAction.Listen)
        val reader = checkNotNull(model.state.value.radio)
        model.dispatch(TapAction.PauseListening)
        model.dispatch(TapAction.Read(reader, token, true))
        assertNull(model.state.value.radio)
        assertEquals(TapPhase.Intro, model.state.value.phase)
        model.dispatch(TapAction.Start(TapRole.Share))
        assertEquals(TapRole.Share, model.state.value.radio?.role)
        assertEquals(TapPhase.Waiting, model.state.value.phase)
    }

    @Test fun listeningAlsoOffersMyOwnCodeSoTheOtherPhoneCanReadMe() = withModel { model, server ->
        model.dispatch(TapAction.Listen)
        val mine = checkNotNull(model.state.value.offer)
        assertTrue(MoriTapProtocol.validToken(mine))
        assertEquals(TapPhase.Intro, model.state.value.phase)
        server.updates.value = TapUpdate.Matched(match) // the other phone read my code and claimed it
        assertEquals(TapPhase.Review, model.state.value.phase)
        assertNull(model.state.value.offer)
        assertTrue(server.cancelled.isEmpty())
    }

    @Test fun readingTheOtherPhoneFirstWithdrawsMyOwnCode() = withModel { model, server ->
        model.dispatch(TapAction.Listen)
        val radio = checkNotNull(model.state.value.radio)
        val mine = checkNotNull(model.state.value.offer)
        model.dispatch(TapAction.Read(radio, mine, true)) // my own code echoed back is ignored
        assertEquals(TapPhase.Intro, model.state.value.phase)
        model.dispatch(TapAction.Read(radio, token, true))
        assertEquals(listOf(mine), server.cancelled)
        assertNull(model.state.value.offer)
        assertEquals(TapPhase.Identifying, model.state.value.phase)
    }

    @Test fun aBluetoothOrBumpCodeIsClaimedByTheSmallerCodeAtOnce() = withModel { model, server ->
        model.dispatch(TapAction.Listen)
        val mine = checkNotNull(model.state.value.offer)
        model.dispatch(TapAction.Nearby(mine)) // my own code is never claimed
        assertEquals(TapPhase.Intro, model.state.value.phase)
        model.dispatch(TapAction.Nearby("f".repeat(48))) // mine is smaller: I claim at once
        assertEquals(TapPhase.Identifying, model.state.value.phase)
        assertEquals(listOf(mine), server.cancelled)
        server.updates.value = TapUpdate.Matched(match)
        assertEquals(TapPhase.Review, model.state.value.phase)
    }

    @Test fun nearbyHelpersPickTheClosestBumpAndRoundTripTheCode() {
        assertTrue(tapClaimsFirst("0a", "0b"))
        assertEquals("x-500", bumpKey(1_000_999))
        assertEquals("x-499", bumpKey(1_000_999, -1))
        assertEquals("b", bumpPeer("me", listOf("me" to 10_000L, "a" to 12_000L, "b" to 9_400L, "c" to 30_000L)))
        assertNull(bumpPeer("me", listOf("me" to 10_000L, "a" to 12_000L)))
        assertNull(bumpPeer("me", listOf("a" to 10_000L)))
        assertEquals(token, MoriTapProtocol.tokenOf(MoriTapProtocol.bytesOf(token)))
        assertEquals(24, MoriTapProtocol.bytesOf(token).size)
    }

    @Test fun aDeniedCreateReportsSharingFailureWithoutClaimingTheSessionExpired() = withModel { model, server ->
        server.shareFailure = CloudFailure.PermissionDenied
        model.dispatch(TapAction.Start(TapRole.Share))
        assertEquals(TapNotice.ShareUnavailable, model.state.value.notice)
        assertEquals(TapPhase.Error, model.state.value.phase)
        assertNull(model.state.value.radio)
    }

    private fun withModel(block: (MoriTapViewModel, FakeServer) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val server = FakeServer()
        val model = MoriTapViewModel(server, { true }, clock = { 1L }, scopeOverride = scope)
        model.dispatch(TapAction.Hardware(capabilities))
        try { block(model, server) } finally { scope.cancel() }
    }

    private val capabilities = TapCapabilities(reader = true, enabled = true, hce = true, unlocked = true, secureNfc = false)
    private val match = TapMatch("alice_bob", TapPerson("Alice", null), TapPerson("Bob", null), false, false)

    private class FakeServer : MoriTapRepository {
        val updates = MutableStateFlow<TapUpdate>(TapUpdate.Waiting)
        val cancelled = mutableListOf<String>()
        var confirmations = 0
        var already: TapExisting? = null
        var shareFailure: CloudFailure? = null
        override suspend fun share(token: String) {
            shareFailure?.let { throw CloudStoreException(it) }
        }
        override suspend fun claim(token: String) = Unit
        override fun observe(token: String) = updates
        override suspend fun existing(pair: String) = already
        override suspend fun confirm(token: String) { confirmations++ }
        override fun cancel(token: String) { cancelled += token }
    }
}
