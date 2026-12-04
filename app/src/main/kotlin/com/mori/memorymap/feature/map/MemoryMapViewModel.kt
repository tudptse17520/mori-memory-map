package com.mori.memorymap.feature.map

import com.mori.memorymap.feature.memory.awake
import com.mori.memorymap.feature.memory.sealed
import java.time.ZoneId
import java.time.LocalDate
import java.time.Instant
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mori.memorymap.feature.auth.DraftStore
import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryGroup
import com.mori.memorymap.feature.memory.MemoryRepository
import com.mori.memorymap.feature.memory.yearOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/** Year summary 32:383: the real count of this year's memories, or the S1 empty state when there are none. */
@Immutable
sealed interface YearSummary {
    data class Count(val year: Int, val count: Int) : YearSummary

    /** No memory this year (or no readable store): copy of S1 No memories 42:1954. */
    data object Empty : YearSummary
}

@Immutable
data class MemoryMapUiState(
    /** Label of the year filter chip (current calendar year; a filter option, not data). */
    val year: Int,
    val summary: YearSummary = YearSummary.Empty,
    /** Serial of the pending "locate" notice (0 = none); a new tap shows it again. */
    val locateNotice: Int = 0,
    /** Serial of the B.7 "Đã lưu ký ức" feedback (0 = none): set when a memory was durably saved. */
    val savedFeedback: Int = 0,
    /**
     * Who sees the memory just saved (the toast says it; owner 2026-11-16). It follows the stored memory: a capture
     * shared with friends is saved private first and becomes Friends/Close friends only once the share is
     * acknowledged, so the toast never claims a share that did not happen, nor misses one that did.
     */
    val savedAudience: com.mori.memorymap.feature.memory.Audience = com.mori.memorymap.feature.memory.Audience.Private,
    /** Id of the memory the toast is about (null = none). */
    val savedMemoryId: String? = null,
    /** What a map provider would draw: pins of the memories with an attached location, and the last camera. */
    val canvas: MemoryMapCanvasState = MemoryMapCanvasState(),
    /** What the map reported (the illustration never reports: Ready). */
    val mapStatus: MapStatus = MapStatus.Ready,
    /** Serial of a pending notice from a real map's Action/pin (0 = none) and why. */
    val mapNotice: Int = 0,
    val mapNoticeKind: MapNotice = MapNotice.LocationNotAllowed,
    /** The applied Filters 42:1418 (UI12 F): the map shows the pins of the matching memories only. */
    val filter: MemoryFilter = MemoryFilter(),
    /** The open filter sheet (null = closed); its choices apply only on "Áp dụng". */
    val filterSheet: FilterSheetState? = null,
    /** The open Cluster sheet 18:321 (null = closed): the memories of the tapped cluster (UI13 C). */
    val clusterSheet: ClusterSheetState? = null,
    /** The C.2 import sheet 32:917 is open (Action/Import, UI14 B). */
    val importSheet: Boolean = false,
    /** The flight through memories while it plays (owner request 2026-11-12): its stops and the one shown now. */
    val tour: TourState? = null,
    /** "Ngày này năm xưa": memories of this day in earlier years, with how many years ago (empty: none, or seen today). */
    val onThisDay: List<Pair<Memory, Int>> = emptyList(),
    /** Memories asleep in a time capsule (Mori+): the screen offers to open one when its day or place has come. */
    val capsules: List<Memory> = emptyList(),
)

/** The flight through memories: its [stops], oldest first, and the stop shown now (-1: taking off). */
@Immutable
data class TourState(val stops: List<Memory>, val index: Int = -1)

/** Whether "Ngày này năm xưa" was already shown on a day (once a day). */
interface OnThisDaySeen {
    fun isSeen(day: LocalDate): Boolean
    fun markSeen(day: LocalDate)
}

/** Filters 42:1418 while open: the [draft] choice, the options from the memories on this device, and its match count. */
@Immutable
data class FilterSheetState(
    val draft: MemoryFilter,
    val years: List<Int>,
    val places: List<PlaceOption>,
    val matches: Int,
)

/** Why Action/pin on a real map could not move to the user's position. */
enum class MapNotice { LocationNotAllowed, PositionUnknown }

/** Where B.1 Memory Map 32:354 leads (prototype reactions). The host maps these to routes. */
enum class MemoryMapDestination { Search, Notifications, Import, Timeline, Capture, Friends, Profile, Streak, YearStats }

/**
 * Memory Map state from the on-device store. Pins ([MemoryMapCanvasState]) are drawn by a real map (UI09: MapLibre on
 * the Vietmap style) and ignored by the illustration. The camera a real map reports is kept in the route [drafts]
 * (on this device only), so rotation and process death come back to the same view. [clock] times the retry limit.
 */
class MemoryMapViewModel(
    private val repository: MemoryRepository,
    year: Int,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val drafts: DraftStore? = null,
    /** UI17 E2: the filter shared with Timeline and Search (one per process in the app, a new one in tests). */
    private val shared: SharedMemoryFilter = SharedMemoryFilter(),
    /** "Ngày này năm xưa" once a day (none: never shown, tests and hosts without storage). */
    private val onThisDaySeen: OnThisDaySeen? = null,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel(scope) {
    private val local = MutableStateFlow(MemoryMapUiState(year, summaryOf(repository.memories.value, year),
        canvas = MemoryMapCanvasState(memoryPinsOf(repository.memories.value?.awake()), camera = decodeCamera(drafts?.get(CAMERA)))))
    // A memory asleep in a time capsule (Mori+) is not on the map, in its flight or in "Ngày này năm xưa".
    private var memories: List<Memory> = repository.memories.value.orEmpty().awake()
    /** Memory ids of the open Cluster sheet, so it follows the store (a deleted memory leaves it). */
    private var clusterIds: List<String>? = null
    private var lastRetry: Long? = null
    val state: StateFlow<MemoryMapUiState> = local.asStateFlow()

    init {
        viewModelScope.launch {
            repository.memories.collect { list ->
                memories = list.orEmpty().awake()
                local.update {
                    it.copy(summary = summaryOf(list, it.year), canvas = it.canvas.copy(pins = pinsFor(it.filter)),
                        capsules = list.orEmpty().filter { memory -> memory.sealed },
                        onThisDay = onThisDayNow(),
                        filterSheet = it.filterSheet?.let { sheet -> sheetFor(sheet.draft) },
                        clusterSheet = clusterIds?.let { ids -> clusterSheetOf(memories, ids) },
                        savedAudience = it.savedMemoryId?.let { id -> list.orEmpty().firstOrNull { m -> m.id == id }?.audience }
                            ?: it.savedAudience)
                }
            }
        }
        viewModelScope.launch { repository.saved.collect { m ->
            local.update { it.copy(savedFeedback = it.savedFeedback + 1, savedAudience = m.audience, savedMemoryId = m.id) }
        } }
        viewModelScope.launch {
            shared.applied.collect { filter ->
                local.update { it.copy(filter = filter, canvas = it.canvas.copy(pins = pinsFor(filter))) }
            }
        }
    }

    /** Filters 32:367 → 42:1418: opens the sheet on the applied filter. */
    fun openFilters() = local.update { it.copy(filterSheet = sheetFor(it.filter), clusterSheet = null, importSheet = false) }

    /** Quick chips apply immediately, using the same filter as Timeline and Search. */
    fun selectGroup(group: MemoryGroup) = applyQuickFilter(local.value.filter.copy(group = group))

    fun clearFilters() = applyQuickFilter(MemoryFilter())

    fun selectYear() {
        val current = local.value
        applyQuickFilter(current.filter.copy(year = current.year.takeUnless { it == current.filter.year }))
    }

    private fun applyQuickFilter(filter: MemoryFilter) {
        shared.apply(filter)
        local.update { it.copy(filter = filter, canvas = it.canvas.copy(pins = pinsFor(filter)),
            filterSheet = null, clusterSheet = null, importSheet = false) }
        clusterIds = null
    }

    /** Action/Import → C.2 32:917: the import sheet over the map (one sheet at a time). */
    fun openImport() = local.update { it.copy(importSheet = true, filterSheet = null, clusterSheet = null) }

    /** C.2 "Để sau", Back, a tap outside, or "Chọn ảnh từ thư viện" (which then opens C.3). */
    fun closeImport() = local.update { it.copy(importSheet = false) }

    /** A Marker/Cluster tap: Cluster sheet 18:321 with exactly those memories (none left: nothing opens). */
    fun openCluster(ids: List<String>) {
        val sheet = clusterSheetOf(memories, ids)
        clusterIds = ids.takeIf { sheet != null }
        local.update {
            if (sheet == null) it else it.copy(clusterSheet = sheet, filterSheet = null, importSheet = false)
        }
    }

    /** Back, or a tap outside the Cluster sheet. */
    fun closeCluster() {
        clusterIds = null
        local.update { it.copy(clusterSheet = null) }
    }

    /** A memory's photo file for the Cluster sheet's cards (null: missing). */
    fun memory(id: String): Memory? = memories.firstOrNull { it.id == id }

    fun photo(memory: Memory): File? = repository.photo(memory)

    /** "Năm": a year, or null for "Tất cả". */
    fun filterYear(year: Int?) = editDraft { it.copy(year = year) }

    fun filterGroup(group: MemoryGroup?) = editDraft { it.copy(group = group) }

    /** "Địa điểm": a place group; choosing the selected one again clears it. */
    fun filterPlace(option: PlaceOption) = editDraft {
        if (it.place == option.key) it.copy(place = null, placeLabel = null)
        else it.copy(place = option.key, placeLabel = option.label)
    }

    /** "Đặt lại": back to the default choice (still to be applied). */
    fun resetFilters() = editDraft { MemoryFilter() }

    /** "Áp dụng": the draft becomes the map's filter; ignored when nothing would match (the sheet says so). */
    fun applyFilters() = local.update { state ->
        val sheet = state.filterSheet ?: return@update state
        if (sheet.matches == 0) return@update state
        shared.apply(sheet.draft)
        state.copy(filter = sheet.draft, filterSheet = null, canvas = state.canvas.copy(pins = pinsFor(sheet.draft)))
    }

    /** UI17 E2 "Vị trí": with / without a location. */
    fun filterLocation(location: LocationFilter) = editDraft { it.copy(location = location) }

    /** Back, or a tap outside the sheet: closes it, the applied filter stays as it was. */
    fun closeFilters() = local.update { it.copy(filterSheet = null) }

    private fun editDraft(change: (MemoryFilter) -> MemoryFilter) = local.update { state ->
        state.filterSheet?.let { state.copy(filterSheet = sheetFor(change(it.draft))) } ?: state
    }

    private fun sheetFor(draft: MemoryFilter) =
        FilterSheetState(draft, filterYears(memories), filterPlaces(memories), applyFilter(memories, draft).size)

    private fun pinsFor(filter: MemoryFilter) = memoryPinsOf(applyFilter(memories, filter))

    private fun today(): LocalDate = Instant.ofEpochMilli(clock()).atZone(zone).toLocalDate()

    private fun onThisDayNow(): List<Pair<Memory, Int>> {
        val seen = onThisDaySeen ?: return emptyList()
        val day = today()
        return if (seen.isSeen(day)) emptyList() else onThisDay(memories, day, zone)
    }

    /** "Ngày này năm xưa" was closed or opened: not again today. */
    fun onThisDayDone() {
        onThisDaySeen?.markSeen(today())
        local.update { it.copy(onThisDay = emptyList()) }
    }

    /** Starts the flight through the memories the map shows (its filter applies); nothing without a place. */
    fun startTour() {
        val stops = tourStops(applyFilter(memories, local.value.filter))
        if (stops.isEmpty()) return
        local.update { it.copy(tour = TourState(stops), clusterSheet = null, filterSheet = null, importSheet = false) }
    }

    /** Flies to stop [index] of the flight; past the last stop the flight ends. */
    fun tourStep(index: Int) = local.update { state ->
        val tour = state.tour ?: return@update state
        if (index !in tour.stops.indices) return@update state.copy(tour = null)
        val serial = (state.canvas.fly?.serial ?: 0) + 1
        state.copy(tour = tour.copy(index = index), canvas = state.canvas.copy(fly = tourShot(index, tour.stops[index], serial)))
    }

    fun stopTour() = local.update { it.copy(tour = null) }

    /** Action/pin 32:380 has no prototype reaction and no map provider exists: say so instead of a silent tap. */
    fun locate() = local.update { it.copy(locateNotice = it.locateNotice + 1) }

    /** A real map moved its camera (kept for recreation and process death; the illustration never calls this). */
    fun cameraMoved(camera: MapCamera) {
        local.update { it.copy(canvas = it.canvas.copy(camera = camera)) }
        drafts?.set(CAMERA, encodeCamera(camera))
    }

    fun mapStatus(status: MapStatus) = local.update { it.copy(mapStatus = status) }

    /**
     * "Thử lại" on a failed map: a new style load, at most once per [MAP_RETRY_COOLDOWN_MILLIS] (taps in between are
     * ignored, so a quota or key problem is not hammered). Returns whether a load was asked for.
     */
    fun retryMap(): Boolean {
        val now = clock()
        if (local.value.mapStatus !is MapStatus.Failed || !mapRetryAllowed(lastRetry, now)) return false
        lastRetry = now
        local.update {
            it.copy(mapStatus = MapStatus.Loading, canvas = it.canvas.copy(reloadRequest = it.canvas.reloadRequest + 1))
        }
        return true
    }

    /** The foreground location grant as the screen read it (on every resume): the map shows the position only then. */
    fun locationAccess(allowed: Boolean) = local.update { it.copy(canvas = it.canvas.copy(myLocationAllowed = allowed)) }

    /** Action/pin on a real map: go to the user's position (the map answers with a notice when it cannot). */
    fun locateOnMap() = local.update { it.copy(canvas = it.canvas.copy(locateRequest = it.canvas.locateRequest + 1)) }

    fun mapNotice(kind: MapNotice) = local.update { it.copy(mapNotice = it.mapNotice + 1, mapNoticeKind = kind) }

    fun mapNoticeShown(serial: Int) = local.update { if (it.mapNotice == serial) it.copy(mapNotice = 0) else it }

    fun locateNoticeShown(serial: Int) = local.update { if (it.locateNotice == serial) it.copy(locateNotice = 0) else it }

    fun savedFeedbackShown(serial: Int) =
        local.update { if (it.savedFeedback == serial) it.copy(savedFeedback = 0) else it }

    private companion object {
        const val CAMERA = "camera"

        // Sealed capsules are not counted (QA 2026-11-17: the map said 24 while its pins and "Năm của tôi" showed 23).
        fun summaryOf(memories: List<Memory>?, year: Int): YearSummary {
            val count = memories?.awake()?.count { yearOf(it.createdAtMillis) == year } ?: 0
            return if (count == 0) YearSummary.Empty else YearSummary.Count(year, count)
        }
    }
}
