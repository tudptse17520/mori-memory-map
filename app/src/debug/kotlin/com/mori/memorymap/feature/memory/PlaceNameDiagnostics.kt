package com.mori.memorymap.feature.memory

/** Debug runtime evidence: fixed event labels only, never coordinates, names, IDs or provider error strings. */
internal object PlaceNameDiagnostics {
    fun event(event: String) { runCatching { android.util.Log.d("MoriGeocoderProbe", event) } } // JVM unit tests have no Log
}
