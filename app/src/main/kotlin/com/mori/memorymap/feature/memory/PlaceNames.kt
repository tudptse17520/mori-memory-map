package com.mori.memorymap.feature.memory

import java.util.concurrent.ConcurrentHashMap
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The administrative parts of a reverse-geocoded address, as Android's Geocoder names them. These make the shareable
 * [Memory.placeName]; the street and house number go only into the device-only [Memory.placeDetail].
 */
data class PlaceParts(
    val subLocality: String? = null,
    val locality: String? = null,
    val subAdminArea: String? = null,
    val adminArea: String? = null,
)

/**
 * Display name of a place: the first two distinct, non-blank parts from the most local to the widest administrative
 * level (sub-locality → locality → sub-admin area → admin area), e.g. "Phường Linh Xuân, Thành phố Thủ Đức". Null when
 * none is known: nothing is invented. Pure.
 */
fun placeNameOf(parts: PlaceParts): String? = listOf(parts.subLocality, parts.locality, parts.subAdminArea, parts.adminArea)
    .mapNotNull { it.namedPlace() }
    .distinctBy { it.lowercase(Locale.ROOT) }
    .take(2)
    .takeIf { it.isNotEmpty() }
    ?.joinToString(", ")

/** The finer parts of an address, as Android's Geocoder names them. */
data class AddressBits(
    val houseNumber: String? = null,
    val street: String? = null,
    val feature: String? = null,
    val addressLine: String? = null,
    val country: String? = null,
)

/** Open Location Codes ("7P2H+X4") and bare numbers are what a geocoder returns when it has no real name. */
private val PlusCode = Regex("^[23456789CFGHJMPQRVWX]{2,8}\\+[23456789CFGHJMPQRVWX]*(?:\\s|$)", RegexOption.IGNORE_CASE)
private val NumbersOnly = Regex("^[+−0-9°.,/()\\s-]+$")

private fun String?.cleaned() = this?.trim()?.takeIf(String::isNotEmpty)
private fun String?.namedPlace() = cleaned()?.takeUnless { PlusCode.containsMatchIn(it) || NumbersOnly.matches(it) }

/**
 * The most exact description of a place (owner request 2026-11-09): house number and street when known, else the first
 * usable part of the address line or a named place, followed by the distinct areas the provider returned.
 * Null when the geocoder only knows the area. Pure.
 */
fun placeDetailOf(bits: AddressBits, parts: PlaceParts): String? {
    val areas = listOfNotNull(parts.subLocality.namedPlace(), parts.locality.namedPlace(),
        parts.subAdminArea.namedPlace(), parts.adminArea.namedPlace())
    fun isArea(text: String) = areas.any { it.equals(text, ignoreCase = true) }
    fun isCountry(text: String) = text.equals(bits.country.cleaned(), ignoreCase = true)
    fun usable(text: String?) = text.namedPlace()?.takeUnless { isArea(it) || isCountry(it) }
    val street = usable(bits.street)
    val number = bits.houseNumber.cleaned()
    val road = street?.let {
        if (number == null || it.equals(number, ignoreCase = true) || it.startsWith("$number ", ignoreCase = true)) it
        else "$number $it"
    }
    val line = bits.addressLine?.split(',')?.mapNotNull { it.namedPlace()?.takeUnless(::isCountry) }.orEmpty()
    val lineDetail = line.firstOrNull { !isArea(it) }
    val hasStreet = street != null && line.any { it.contains(street, ignoreCase = true) }
    val exact = road ?: lineDetail ?: usable(bits.feature) ?: return null
    val streetInLine = road == null || (hasStreet && (number == null ||
        line.any { it.contains(road, ignoreCase = true) }))
    val address = if (lineDetail != null && streetInLine) line else listOf(exact)
    val result = address.toMutableList()
    for (area in areas) {
        if (result.none { it.contains(area, ignoreCase = true) }) result += area
    }
    return result.distinctBy { it.lowercase(Locale.ROOT) }.joinToString(", ")
}

/** What one lookup found: the shareable area name and, when known, the exact address. */
data class PlaceFound(val name: String?, val detail: String?)

/** One geocoder answer and how far its own point is from the photo's ([distanceMeters] null: the provider gave none). */
data class PlaceCandidate(val parts: PlaceParts, val bits: AddressBits, val distanceMeters: Float? = null)

/** A house number may come from an answer this much farther than the nearest one; farther, it names another house. */
const val HOUSE_NUMBER_SLACK_METERS = 35f

/**
 * The place a photo was taken at, from all the geocoder's answers (owner 2026-12-03: "số nhà, tên đường, phường"):
 * the answers nearest the photo come first (the provider's order when it gives no points). The exact address is the
 * nearest one with a house number and street, unless that one lies more than [HOUSE_NUMBER_SLACK_METERS] beyond the
 * nearest answer (then it would be another house); otherwise the nearest answer that has any street detail. Pure.
 */
fun pickPlace(candidates: List<PlaceCandidate>): PlaceFound? {
    val ordered = candidates.withIndex()
        .sortedWith(compareBy<IndexedValue<PlaceCandidate>>({ it.value.distanceMeters ?: Float.MAX_VALUE }, { it.index }))
        .map { it.value }
    val nearest = ordered.firstOrNull()?.distanceMeters
    val close = ordered.filter { it.distanceMeters == null || nearest == null || it.distanceMeters <= nearest + HOUSE_NUMBER_SLACK_METERS }
    val name = ordered.firstNotNullOfOrNull { placeNameOf(it.parts) }
    val detail = close.firstNotNullOfOrNull { c ->
        placeDetailOf(c.bits, c.parts)?.takeIf { !c.bits.houseNumber.isNullOrBlank() && !c.bits.street.isNullOrBlank() }
    } ?: ordered.firstNotNullOfOrNull { c ->
        // Farther than the slack, a house number would name someone else's house: keep the street only.
        val bits = if (c.distanceMeters != null && nearest != null && c.distanceMeters > nearest + HOUSE_NUMBER_SLACK_METERS)
            c.bits.copy(houseNumber = null, feature = null, addressLine = null) else c.bits
        placeDetailOf(bits, c.parts)
    }
    return if (name == null && detail == null) null else PlaceFound(name, detail)
}

internal sealed interface PlaceLookup {
    data object Unavailable : PlaceLookup
    data object Searching : PlaceLookup
    data object Disabled : PlaceLookup
    data class Found(val address: PlaceFound) : PlaceLookup
}

/** Reverse geocoding seam (production: Android's Geocoder). Null when unknown; may throw on failure. */
fun interface PlaceNameSource {
    suspend fun placeName(latitude: Double, longitude: Double): String?

    /** The area name and exact address; a source that knows only the area keeps this default. */
    suspend fun place(latitude: Double, longitude: Double): PlaceFound? =
        placeName(latitude, longitude)?.let { PlaceFound(it, null) }
}

/** Asks for a place name for one memory; returns whether a lookup was started. */
fun interface PlaceNameRequester {
    fun request(memory: Memory): Boolean
}

/**
 * Whether the user agreed to place-name lookups (UI17 D, owner decision): the system Geocoder may send a memory's
 * coordinates to its provider, so nothing is looked up until the user said yes once. [Unknown]: not asked yet.
 */
enum class PlaceNameConsent { Unknown, Allowed, Denied }

/** Where the choice is kept (a file in Mori's storage; a fake in tests). A read failure means [PlaceNameConsent.Unknown]. */
interface PlaceNameConsentStore {
    fun get(): PlaceNameConsent
    fun set(consent: PlaceNameConsent)
}

class FilePlaceNameConsentStore(private val file: java.io.File) : PlaceNameConsentStore {
    override fun get(): PlaceNameConsent = try {
        file.takeIf { it.isFile }?.readText()?.trim()?.let { text -> PlaceNameConsent.entries.firstOrNull { it.name == text } }
            ?: PlaceNameConsent.Unknown
    } catch (_: java.io.IOException) {
        PlaceNameConsent.Unknown
    }

    override fun set(consent: PlaceNameConsent) {
        try {
            file.parentFile?.mkdirs()
            file.writeText(consent.name)
        } catch (_: java.io.IOException) {
        }
    }
}

/** What the consent dialog and the Settings switch need from [PlaceNamer] (a fake in tests). */
interface PlaceNameControl {
    /** The current choice. */
    val consent: kotlinx.coroutines.flow.StateFlow<PlaceNameConsent>

    /** True when a lookup waited for the user's answer: the host shows the one-time question. */
    val asking: kotlinx.coroutines.flow.StateFlow<Boolean>

    /** The user's answer (dialog or Settings); yes looks up every located memory still without a name. */
    fun decide(allowed: Boolean)

    /** Shows the one-time question again (owner 2026-12-03: turn place names on from where the address is missing). */
    fun ask() {}
}

/** The app's place-name control, for screens that offer to turn place names back on; null in previews and tests. */
val LocalPlaceNameControl = androidx.compose.runtime.staticCompositionLocalOf<PlaceNameControl?> { null }

/**
 * Looks up place names in the background (UI10 D3): once after each save ([start] follows [MemoryRepository.saved]),
 * and when a memory without a name is opened ([request] from the detail screen). A memory without a location never
 * reaches [source]; one lookup per memory at a time; any failure, a null answer or [timeoutMillis] leaves the name
 * unknown. Saving never waits for the lookup.
 * Neither coordinates nor names are logged.
 */
class PlaceNamer(
    private val repository: MemoryRepository,
    private val source: PlaceNameSource,
    private val scope: CoroutineScope,
    private val timeoutMillis: Long = PLACE_NAME_TIMEOUT_MILLIS,
    /** UI17 D: no lookup without the user's yes; a store that always allows keeps the UI10 tests' behaviour. */
    private val store: PlaceNameConsentStore = AlwaysAllowed,
) : PlaceNameRequester, PlaceNameControl {
    private val running = ConcurrentHashMap.newKeySet<String>()

    /** Named memories asked once this run for their exact address: one that has none is not asked on every opening. */
    private val askedDetail = ConcurrentHashMap.newKeySet<String>()
    private val pendingConsent = ConcurrentHashMap.newKeySet<String>()
    private val started = AtomicBoolean()
    private val choice = kotlinx.coroutines.flow.MutableStateFlow(store.get())
    private val waiting = kotlinx.coroutines.flow.MutableStateFlow(false)
    @Volatile private var lastFound: Pair<MemoryLocation, PlaceFound>? = null
    override val consent: kotlinx.coroutines.flow.StateFlow<PlaceNameConsent> = choice
    override val asking: kotlinx.coroutines.flow.StateFlow<Boolean> = waiting

    override fun ask() { waiting.value = true }

    override fun decide(allowed: Boolean) {
        val next = if (allowed) PlaceNameConsent.Allowed else PlaceNameConsent.Denied
        store.set(next)
        choice.value = next
        if (!allowed) lastFound = null
        waiting.value = false
        // Names already found stay; a yes looks up the located memories that have none yet.
        // A named memory gets its exact address when it is opened: a yes never starts a lookup of the whole library.
        val pending = pendingConsent.toSet()
        pendingConsent.clear()
        if (allowed) repository.memories.value.orEmpty()
            .filter { it.placeName == null || it.id in pending }.forEach { request(it) }
    }

    /** Only the current draft should display a result. Moving or removing the pin cancels its pending lookup. */
    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun preview(locations: Flow<MemoryLocation?>): Flow<PlaceLookup> =
        combine(locations.distinctUntilChanged(), choice) { location, consent -> location to consent }
            .transformLatest { (location, consent) ->
                when {
                    location == null -> { PlaceNameDiagnostics.event("preview: no location"); emit(PlaceLookup.Unavailable) }
                    consent == PlaceNameConsent.Denied -> { PlaceNameDiagnostics.event("preview: names off"); emit(PlaceLookup.Disabled) }
                    consent == PlaceNameConsent.Unknown -> {
                        PlaceNameDiagnostics.event("preview: waiting for consent")
                        waiting.value = true
                        emit(PlaceLookup.Unavailable)
                    }
                    else -> {
                        emit(PlaceLookup.Searching)
                        // A sharper fix often follows within a moment (CapturePlace.kt): wait until the place settles,
                        // so a burst of fixes is one geocoder request, not several the provider may refuse.
                        kotlinx.coroutines.delay(PREVIEW_SETTLE_MILLIS)
                        val address = lookup(location)
                        PlaceNameDiagnostics.event(when {
                            address == null -> "preview: no address"
                            address.detail != null -> "preview: street address"
                            else -> "preview: area only"
                        })
                        emit(if (address == null) PlaceLookup.Unavailable else PlaceLookup.Found(address))
                    }
                }
            }

    private suspend fun lookup(location: MemoryLocation): PlaceFound? {
        lastFound?.takeIf { it.first == location }?.let { return it.second }
        PlaceNameDiagnostics.event("lookup ±" + (location.accuracyMeters?.toInt()?.toString() ?: "?") + " m")
        val found = withTimeoutOrNull(timeoutMillis) {
            try {
                source.place(location.latitude, location.longitude)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                PlaceNameDiagnostics.event("lookup failed")
                null
            }
        } ?: run { PlaceNameDiagnostics.event("lookup gave nothing (or timed out)"); null }
        if (choice.value != PlaceNameConsent.Allowed) return null
        if (found?.detail != null) lastFound = location to found
        return found
    }

    fun start() {
        if (started.compareAndSet(false, true)) {
            // Subscribe before returning: the first save cannot race ahead of this collector's startup.
            scope.launch(start = CoroutineStart.UNDISPATCHED) { repository.saved.collect { request(it) } }
        }
    }

    override fun request(memory: Memory): Boolean {
        val location = memory.location ?: return false
        if (memory.placeDetail != null) return false
        if (memory.placeName != null && memory.id in askedDetail) return false
        when (choice.value) {
            PlaceNameConsent.Allowed -> Unit
            PlaceNameConsent.Denied -> return false
            PlaceNameConsent.Unknown -> {
                pendingConsent.add(memory.id)
                waiting.value = true // nothing leaves the device before the answer
                return false
            }
        }
        if (!running.add(memory.id)) return false
        if (memory.placeName != null) askedDetail.add(memory.id)
        scope.launch {
            try {
                val found = lookup(location)
                if (found != null && repository.memories.value?.any { it.id == memory.id && it.location == location } == true) {
                    repository.setPlace(memory.id, found)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A failed metadata update must not crash the process or turn a saved photo into an error.
            } finally {
                running.remove(memory.id)
            }
        }
        return true
    }
}

const val PLACE_NAME_TIMEOUT_MILLIS = 10_000L

/** How long the draft's place must stay put before its address is asked (bursts of sharper fixes). */
const val PREVIEW_SETTLE_MILLIS = 700L

/** Consent store of tests and previews that predate UI17 D (lookups allowed). */
private object AlwaysAllowed : PlaceNameConsentStore {
    override fun get() = PlaceNameConsent.Allowed
    override fun set(consent: PlaceNameConsent) {}
}

/**
 * API 26–32's blocking platform call cannot be assumed to cooperate with coroutine cancellation. Detach that one
 * call from the waiting coroutine, so its timeout returns promptly. Keep the worker busy until the platform call
 * actually returns; a hung provider cannot create an unbounded queue or new threads on repeated Detail openings.
 */
internal class BlockingPlaceLookup(private val executor: Executor = worker) {
    private val busy = AtomicBoolean()

    suspend fun <T : Any> lookup(block: () -> T?): T? {
        if (!busy.compareAndSet(false, true)) return null
        return suspendCancellableCoroutine { continuation ->
            try {
                executor.execute {
                    try {
                        if (continuation.isActive) {
                            val answer = try { block() } catch (_: Exception) { null }
                            if (continuation.isActive) continuation.resume(answer)
                        }
                    } finally {
                        busy.set(false)
                    }
                }
            } catch (_: Exception) {
                busy.set(false)
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }

    private companion object {
        val worker: Executor = Executors.newSingleThreadExecutor { task ->
            Thread(task, "MoriGeocoder").apply { isDaemon = true }
        }
    }
}
