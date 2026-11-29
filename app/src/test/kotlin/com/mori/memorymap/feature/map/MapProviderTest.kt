package com.mori.memorymap.feature.map

import com.mori.memorymap.feature.auth.DraftStore
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryLocation
import com.mori.memorymap.feature.memory.UnconfiguredMemoryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI09 D/E: the provider seam, failure mapping, first camera, camera drafts and the retry limit (no Android). */
class MapProviderTest {
    @Test
    fun withoutAKeyThereIsNoMapAndTheStyleUrlNeverPrintsTheKey() {
        assertEquals(MapStyle.Unavailable, VietmapStyleProvider("").style())
        assertEquals(MapStyle.Unavailable, VietmapStyleProvider("   ").style())
        val style = VietmapStyleProvider("k ey&1").style() as MapStyle.Remote
        assertTrue(style.styleJson.contains("\"tiles\":[\"https://maps.vietmap.vn/tm/{z}/{x}/{y}@2x.png?apikey=k+ey%261\"]"))
        assertEquals("© Vietmap", style.attribution)
        assertFalse("toString hides the style and its key", style.toString().contains("apikey"))
        // UI17 B1: tiles end at z20 (z21+ answer 404), so the source says so and MapLibre overzooms; the camera stops one
        // level later; a background in the tiles' land colour is drawn first, never black.
        assertTrue(style.styleJson.contains("\"maxzoom\":20"))
        assertEquals(20, VIETMAP_MAX_TILE_ZOOM)
        assertEquals(21.0, MAP_MAX_CAMERA_ZOOM, 0.0)
        val layers = style.styleJson.substringAfter("\"layers\":[")
        assertTrue(layers.startsWith("{\"id\":\"mori-background\",\"type\":\"background\""))
        assertTrue(layers.indexOf("mori-background") < layers.indexOf("layer_raster_vm"))
        assertTrue(style.styleJson.contains("\"background-color\":\"#F7F1E6\""))
        assertEquals(1, Regex("\"version\":8").findAll(style.styleJson).count())
    }

    @Test
    fun eachFailureReadsDifferentlyAndNormalAnswersAreNoFailure() {
        assertEquals(MapFailure.Offline, mapFailureOf(MAP_NETWORK_ERROR))
        assertEquals(MapFailure.KeyRejected, mapFailureOf(401))
        assertEquals(MapFailure.KeyRejected, mapFailureOf(403))
        assertEquals(MapFailure.QuotaExceeded, mapFailureOf(429))
        assertEquals(MapFailure.QuotaExceeded, mapFailureOf(423))
        assertEquals(MapFailure.ServiceUnavailable, mapFailureOf(503))
        for (ok in listOf(200, 204, 304, 404)) assertNull(ok.toString(), mapFailureOf(ok))
        // MapLibre's failure message: the status inside it wins; without one, offline or the service.
        assertEquals(MapFailure.KeyRejected, mapFailureFromMessage("Failed to load: HTTP status code 401", online = true))
        assertEquals(MapFailure.QuotaExceeded, mapFailureFromMessage("status 429 for request", online = true))
        assertEquals(MapFailure.Offline, mapFailureFromMessage("Unable to resolve host", online = false))
        assertEquals(MapFailure.ServiceUnavailable, mapFailureFromMessage(null, online = true))
        assertEquals("a tile number is not a status", MapFailure.ServiceUnavailable,
            mapFailureFromMessage("tile 12/3262/1923", online = true))
    }

    @Test
    fun theFirstCameraIsSavedElseAroundThePinsElseVietNam() {
        val a = MemoryPin("a", 10.85, 106.77, 2)
        val b = MemoryPin("b", 21.03, 105.85, 1)
        val saved = MapCamera(16.0, 108.2, 9f)
        assertEquals(CameraTarget.Fixed(saved), cameraTargetOf(listOf(a, b), saved))
        assertEquals(VIET_NAM_BOUNDS, cameraTargetOf(emptyList(), null))
        assertEquals(CameraTarget.Fixed(MapCamera(10.85, 106.77, SINGLE_PIN_ZOOM)), cameraTargetOf(listOf(a), null))
        assertEquals("same place twice is one point", CameraTarget.Fixed(MapCamera(10.85, 106.77, SINGLE_PIN_ZOOM)),
            cameraTargetOf(listOf(a, a.copy(memoryId = "c")), null))
        assertEquals(CameraTarget.Fit(10.85, 105.85, 21.03, 106.77), cameraTargetOf(listOf(a, b), null))
    }

    @Test
    fun theCameraSurvivesAsTextAndBadTextIsIgnored() {
        val camera = MapCamera(10.850734, 106.771912, 13.25f)
        assertEquals("10.850734,106.771912,13.25", encodeCamera(camera))
        assertEquals(camera, decodeCamera(encodeCamera(camera)))
        for (bad in listOf(null, "", "1,2", "a,b,c", "91,0,3", "0,181,3", "0,0,30", "NaN,0,1")) {
            assertNull(bad, decodeCamera(bad))
        }
    }

    @Test
    fun pinsComeOnlyFromMemoriesWithALocation() {
        val with = Memory("w", 2, "w.jpg", location = MemoryLocation(10.85, 106.77, 5f))
        val without = Memory("n", 3, "n.jpg")
        assertEquals(listOf(MemoryPin("w", 10.85, 106.77, 2)), memoryPinsOf(listOf(without, with)))
    }

    private class MapDrafts : DraftStore {
        val values = mutableMapOf<String, String>()
        override fun get(field: String) = values[field]
        override fun set(field: String, value: String) {
            values[field] = value
        }
    }

    private fun scope() = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Test
    fun theViewModelKeepsTheCameraForProcessDeathAndLimitsRetries() {
        val drafts = MapDrafts()
        var now = 100_000L
        val viewModel = MemoryMapViewModel(UnconfiguredMemoryRepository, 2026, scope(), drafts) { now }
        viewModel.cameraMoved(MapCamera(10.85, 106.77, 12f))
        val restored = MemoryMapViewModel(UnconfiguredMemoryRepository, 2026, scope(), drafts) { now }
        assertEquals(MapCamera(10.85, 106.77, 12f), restored.state.value.canvas.camera)
        // Retry only after a failure, and once per cooldown.
        assertFalse("nothing to retry", viewModel.retryMap())
        viewModel.mapStatus(MapStatus.Failed(MapFailure.QuotaExceeded))
        assertTrue(viewModel.retryMap())
        assertEquals(MapStatus.Loading, viewModel.state.value.mapStatus)
        assertEquals(1, viewModel.state.value.canvas.reloadRequest)
        viewModel.mapStatus(MapStatus.Failed(MapFailure.QuotaExceeded))
        now += MAP_RETRY_COOLDOWN_MILLIS - 1
        assertFalse("too soon", viewModel.retryMap())
        assertEquals(1, viewModel.state.value.canvas.reloadRequest)
        now += 1
        assertTrue(viewModel.retryMap())
        assertEquals(2, viewModel.state.value.canvas.reloadRequest)
    }

    @Test
    fun locationIsShownOnlyWithTheGrantAndLocateAsksTheMap() {
        val viewModel = MemoryMapViewModel(UnconfiguredMemoryRepository, 2026, scope())
        assertFalse(viewModel.state.value.canvas.myLocationAllowed)
        viewModel.locationAccess(true)
        assertTrue(viewModel.state.value.canvas.myLocationAllowed)
        viewModel.locateOnMap()
        assertEquals(1, viewModel.state.value.canvas.locateRequest)
        viewModel.mapNotice(MapNotice.LocationNotAllowed)
        val serial = viewModel.state.value.mapNotice
        viewModel.mapNotice(MapNotice.PositionUnknown)
        viewModel.mapNoticeShown(serial) // stale acknowledgement keeps the newer notice
        assertEquals(MapNotice.PositionUnknown, viewModel.state.value.mapNoticeKind)
        assertTrue(viewModel.state.value.mapNotice != 0)
    }

    @Test
    fun anIdleMapWithMissingPinsDrawsAgainOnlyALimitedNumberOfTimes() {
        assertTrue("2 in view, 0 drawn", pinsNeedRepaint(inView = 2, drawn = 0, attempts = 0))
        assertTrue(pinsNeedRepaint(inView = 2, drawn = 1, attempts = PIN_REPAINT_LIMIT - 1))
        assertFalse("all drawn", pinsNeedRepaint(inView = 2, drawn = 2, attempts = 0))
        assertFalse("pins outside the view are not missing", pinsNeedRepaint(inView = 0, drawn = 0, attempts = 0))
        assertFalse("no loop", pinsNeedRepaint(inView = 2, drawn = 0, attempts = PIN_REPAINT_LIMIT))
    }
}
