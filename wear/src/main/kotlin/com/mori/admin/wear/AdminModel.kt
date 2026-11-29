package com.mori.admin.wear

import java.util.Locale

/** One open report as the watch sees it: reason and kind only, never the reported content. */
data class Report(val id: String, val reason: String, val kind: String, val severity: String, val at: Long)

/** One backend service and its average latency (sample). */
data class Service(val name: String, val state: String, val latency: Int)

/** The compact summary the laptop console serves at /api/watch. */
data class Summary(
    val dau: Int,
    val dauChange: Double,
    val signupsToday: Int,
    val plusSubscribers: Int,
    /** Monthly Mori+ revenue; null with the real data (no payments yet). */
    val mrr: Long?,
    /** Crash-free sessions; null with the real data (no crash reports are collected). */
    val crashFree: Double?,
    val openReports: Int,
    val goalValue: Int,
    val goalTarget: Int,
    val spark: List<Int>,
    val reports: List<Report>,
    val services: List<Service>,
    val maintenance: Boolean,
    val fetchedAt: Long,
    /** True for the real data from Firestore; the goal ring is then today's share of the month's active people. */
    val live: Boolean = false,
    /** The app switches as the phones see them (real data only). */
    val control: Control? = null,
) {
    val goalFraction: Float get() = if (goalTarget <= 0) 0f else (goalValue.toFloat() / goalTarget).coerceIn(0f, 1f)
}

/** Why a call to the laptop failed, each with its own message on the watch. */
sealed class AdminError : Exception() {
    data object WrongCode : AdminError() { private fun readResolve(): Any = WrongCode }
    data object Locked : AdminError() { private fun readResolve(): Any = Locked }
    data object Network : AdminError() { private fun readResolve(): Any = Network }
    data object Session : AdminError() { private fun readResolve(): Any = Session }
    data object Server : AdminError() { private fun readResolve(): Any = Server }
}

const val DEFAULT_PORT = 5180

/**
 * What the owner typed as the laptop address, as "host:port": "192.168.1.5", "http://192.168.1.5:5180/" and
 * " 192.168.1.5:5180 " all give "192.168.1.5:5180". Null when it is not a plain host name or IPv4 address with an
 * optional port, so nothing else (paths, other schemes, spaces inside) ever reaches a URL.
 */
fun normalizeAddress(input: String): String? {
    var s = input.trim().lowercase(Locale.ROOT)
    s = s.removePrefix("http://").trimEnd('/')
    if (s.isEmpty()) return null
    val parts = s.split(':')
    if (parts.size > 2) return null
    val host = parts[0]
    if (host.isEmpty() || host.length > 253 || !host.all { it.isLetterOrDigit() && it.code < 128 || it == '.' || it == '-' }) return null
    if (host.startsWith('.') || host.startsWith('-') || host.endsWith('.')) return null
    val port = if (parts.size == 2) parts[1].toIntOrNull() ?: return null else DEFAULT_PORT
    if (port !in 1..65535) return null
    return "$host:$port"
}

/** True when the access code is exactly six digits. */
fun isAccessCode(code: String): Boolean = code.length == 6 && code.all { it in '0'..'9' }

/** Money on a small screen: 1 127 667 VND is "1,13 tr" in Vietnamese and "1.13M" in English. */
fun shortVnd(amount: Long, vietnamese: Boolean): String {
    val (value, suffix) = when {
        amount >= 1_000_000_000 -> amount / 1e9 to if (vietnamese) " tỷ" else "B"
        amount >= 1_000_000 -> amount / 1e6 to if (vietnamese) " tr" else "M"
        amount >= 1_000 -> amount / 1e3 to if (vietnamese) "k" else "K"
        else -> return if (vietnamese) "$amount đ" else "$amount VND"
    }
    val digits = if (value >= 100) 0 else if (value >= 10) 1 else 2
    val text = String.format(Locale.ROOT, "%.${digits}f", value).let { if ('.' in it) it.trimEnd('0').trimEnd('.') else it }
    return (if (vietnamese) text.replace('.', ',') else text) + suffix
}

/** A whole number with the reader's grouping: 12 345 is "12.345" in Vietnamese and "12,345" in English. */
fun groupedNumber(value: Int, vietnamese: Boolean): String {
    val raw = String.format(Locale.US, "%,d", value)
    return if (vietnamese) raw.replace(',', '.') else raw
}

/** The age of a moment in whole units, for "5 phút trước": minutes under an hour, hours under a day, then days. */
sealed interface Age {
    data object Now : Age
    data class Minutes(val n: Int) : Age
    data class Hours(val n: Int) : Age
    data class Days(val n: Int) : Age
}

fun ageOf(at: Long, now: Long): Age {
    val minutes = ((now - at).coerceAtLeast(0) / 60_000).toInt()
    return when {
        minutes < 1 -> Age.Now
        minutes < 60 -> Age.Minutes(minutes)
        minutes < 24 * 60 -> Age.Hours(minutes / 60)
        else -> Age.Days(minutes / (24 * 60))
    }
}
