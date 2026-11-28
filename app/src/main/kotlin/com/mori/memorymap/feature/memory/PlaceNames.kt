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
    .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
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
)

/** Open Location Codes ("7P2H+X4") and bare numbers are what a geocoder returns when it has no real name. */
private val NotAPlaceName = Regex("^[23456789CFGHJMPQRVWX]{2,8}\\+[23456789CFGHJMPQRVWX]*$|^[0-9/-]+$", RegexOption.IGNORE_CASE)

private fun String?.cleaned() = this?.trim()?.takeIf(String::isNotEmpty)

/**
 * The most exact description of a place (owner request 2026-11-09): house number and street when known, else a named
 * place, else the first part of the address line that is more exact than the administrative names; then the most local
 * area after it. Null when the geocoder only knows the area: a city alone is not an address. Pure.
 */
fun placeDetailOf(bits: AddressBits, parts: PlaceParts): String? {
    val areas = listOfNotNull(parts.subLocality.cleaned(), parts.locality.cleaned(), parts.subAdminArea.cleaned(), parts.adminArea.cleaned())
    fun isArea(text: String) = areas.any { it.equals(text, ignoreCase = true) }
    fun usable(text: String?) = text.cleaned()?.takeIf { !isArea(it) && !NotAPlaceName.matches(it) }
    val street = usable(bits.street)
    val road = street?.let { listOfNotNull(bits.houseNumber.cleaned(), it).joinToString(" ") }
    val fromLine = bits.addressLine?.split(',')?.firstNotNullOfOrNull(::usable)
    val exact = road ?: usable(bits.feature) ?: fromLine ?: return null
    val area = areas.firstOrNull { !exact.contains(it, ignoreCase = true) } ?: return exact
    return "$exact, $area"
}

/** What one lookup found: the shareable area name and, when known, the exact address. */
data class PlaceFound(val name: String?, val detail: String?)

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
}

/**
 * Looks up place names in the background (UI10 D3): once after each save ([start] follows [MemoryRepository.saved]),
 * and when a memory without a name is opened ([request] from the detail screen). A memory without a location never
 * reaches [source]; one lookup per memory at a time; any failure, a null answer or [timeoutMillis] leaves the name
 * unknown (the screens then show the rounded coordinates) and is never shown as an error. Saving never waits for it.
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
    private val started = AtomicBoolean()
    private val choice = kotlinx.coroutines.flow.MutableStateFlow(store.get())
    private val waiting = kotlinx.coroutines.flow.MutableStateFlow(false)
    override val consent: kotlinx.coroutines.flow.StateFlow<PlaceNameConsent> = choice
    override val asking: kotlinx.coroutines.flow.StateFlow<Boolean> = waiting

    override fun decide(allowed: Boolean) {
        val next = if (allowed) PlaceNameConsent.Allowed else PlaceNameConsent.Denied
        store.set(next)
        choice.value = next
        waiting.value = false
        // Names already found stay; a yes looks up the located memories that have none yet.
        // A named memory gets its exact address when it is opened: a yes never starts a lookup of the whole library.
        if (allowed) repository.memories.value.orEmpty().filter { it.placeName == null }.forEach { request(it) }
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
                waiting.value = true // nothing leaves the device before the answer
                return false
            }
        }
        if (!running.add(memory.id)) return false
        if (memory.placeName != null) askedDetail.add(memory.id)
        scope.launch {
            try {
                val found = withTimeoutOrNull(timeoutMillis) {
                    try {
                        source.place(location.latitude, location.longitude)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                }
                if (found != null) repository.setPlace(memory.id, found)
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
