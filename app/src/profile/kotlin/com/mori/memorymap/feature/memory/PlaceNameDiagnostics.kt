package com.mori.memorymap.feature.memory

/**
 * Owner 2026-12-03 ("vẫn chưa tìm được địa chỉ"): fixed step labels in logcat so a failing address can be traced on the
 * phone. Never coordinates, addresses, names, IDs or provider error strings; accuracy only in whole metres.
 */
internal object PlaceNameDiagnostics {
    fun event(event: String) { runCatching { android.util.Log.i("MoriPlace", event) } } // never breaks a lookup
}
