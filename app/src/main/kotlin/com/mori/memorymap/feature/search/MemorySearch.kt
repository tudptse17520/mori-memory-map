package com.mori.memorymap.feature.search

import androidx.compose.runtime.Immutable
import com.mori.memorymap.feature.memory.Memory
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** Longest query that is searched; longer input is cut (UI07 C2: very long strings stay cheap and bounded). */
const val MAX_QUERY_LENGTH = 200

@Immutable
sealed interface SearchOutcome {
    /** Nothing typed yet (or only spaces): no list, no suggestion. */
    data object Idle : SearchOutcome

    /** The memory store cannot be read: no results and no "nothing found" claim. */
    data object Unavailable : SearchOutcome

    /** Matching memories, best match first, newest first among equal matches (possibly none). */
    data class Results(val memories: List<Memory>) : SearchOutcome
}

private val MARKS = Regex("\\p{M}+")
private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

/**
 * Text folded for matching: Unicode NFD, combining marks removed (so "ký ức" = "ky uc"), "đ" → "d", lower case, every
 * run of non letters/digits → one space. Pure.
 */
fun foldForSearch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "")
        .replace('đ', 'd').replace('Đ', 'D')
        .lowercase(Locale.ROOT)
        .replace(SEPARATORS, " ")
        .trim()

/** The day of a memory in the forms people type: "28/10/2026", "28/10", "28 thg 10 2026", "thang 10", "2026". */
internal fun dateForms(millis: Long, zone: ZoneId): String {
    val d = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val day = d.dayOfMonth
    val month = d.monthValue
    return "%02d/%02d/%d %d/%d/%d %02d thg %d %d thang %d %d".format(day, month, d.year, day, month, d.year, day, month,
        d.year, month, d.year)
}

/** How well one typed word matches one word of a memory (UI17 E1), best first. */
enum class MatchKind(val score: Int) { Exact(8), Prefix(5), Substring(3), Fuzzy(2) }

/** Edits allowed for a typed word of [length] letters: none up to 3, one up to 6, two beyond. Words with digits: none. */
fun allowedEdits(word: String): Int = when {
    word.any(Char::isDigit) -> 0
    word.length <= 3 -> 0
    word.length <= 6 -> 1
    else -> 2
}

/** Levenshtein distance of [a] and [b], or [limit] + 1 as soon as it is known to exceed [limit]. Pure. */
fun boundedEditDistance(a: String, b: String, limit: Int): Int {
    if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
    var previous = IntArray(b.length + 1) { it }
    var current = IntArray(b.length + 1)
    for (i in 1..a.length) {
        current[0] = i
        var rowMin = current[0]
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
            rowMin = minOf(rowMin, current[j])
        }
        if (rowMin > limit) return limit + 1
        val swap = previous; previous = current; current = swap
    }
    return previous[b.length]
}

/** The best way [word] (folded) matches [token] (folded), or null. Pure. */
fun matchWord(word: String, token: String): MatchKind? = when {
    token == word -> MatchKind.Exact
    token.startsWith(word) -> MatchKind.Prefix
    word.length >= 2 && token.contains(word) -> MatchKind.Substring
    allowedEdits(word).let { it > 0 && boundedEditDistance(word, token, it) <= it } -> MatchKind.Fuzzy
    else -> null
}

/** Fields of a memory, most telling first: a title match ranks above a note match. */
private enum class Field(val weight: Int) { Title(3), Place(2), Date(2), Note(1) }

/** A memory's searchable words, folded once per search pass (UI17 E1: 5 000 memories stay well under a frame budget). */
private class Indexed(val memory: Memory, zone: ZoneId) {
    val fields: List<Pair<Field, List<String>>> = listOfNotNull(
        memory.title?.let { Field.Title to words(it) },
        memory.placeName?.let { Field.Place to words(it) },
        Field.Date to words(dateForms(memory.createdAtMillis, zone)),
        memory.note?.let { Field.Note to words(it) },
    )
}

private fun words(text: String): List<String> = foldForSearch(text).split(' ').filter { it.isNotEmpty() }

/** One ranked result: the memory and its score (higher is better). */
@Immutable
data class SearchHit(val memory: Memory, val score: Int)

/**
 * Ranked local search (UI17 E1, owner decision "làm đầy đủ nhất"): every typed word must match some word of the
 * memory's title, place name, day forms or note (folded: no marks, lower case), exactly, as a prefix, inside a word,
 * or with a few typos ([allowedEdits]; never for numbers, so 2026 never finds 2025). The score adds, per typed word,
 * its best match times the field's weight, plus a bonus when the words follow each other as typed ("nha trang").
 * Equal scores: newest first, then id. Nothing is stored or sent. Pure.
 */
fun rankMemories(memories: List<Memory>, query: String, zone: ZoneId = ZoneId.systemDefault()): List<SearchHit> {
    val typed = words(query.take(MAX_QUERY_LENGTH))
    if (typed.isEmpty()) return emptyList()
    val hits = ArrayList<SearchHit>()
    for (memory in memories) {
        val indexed = Indexed(memory, zone)
        var total = 0
        var all = true
        for (word in typed) {
            var best = 0
            for ((field, tokens) in indexed.fields) {
                for (token in tokens) {
                    val kind = matchWord(word, token) ?: continue
                    best = maxOf(best, kind.score * field.weight)
                }
            }
            if (best == 0) { all = false; break }
            total += best
        }
        if (!all) continue
        if (typed.size > 1) {
            val phrase = typed.joinToString(" ")
            if (indexed.fields.any { (_, tokens) -> tokens.joinToString(" ").contains(phrase) }) total += 4 * typed.size
        }
        hits += SearchHit(memory, total)
    }
    return hits.sortedWith(compareByDescending<SearchHit> { it.score }.thenByDescending { it.memory.createdAtMillis }
        .thenBy { it.memory.id })
}

/** [rankMemories] as the screen state: Idle for an empty query, Unavailable for an unreadable store. Pure. */
fun searchMemories(memories: List<Memory>?, query: String, zone: ZoneId = ZoneId.systemDefault()): SearchOutcome {
    if (words(query.take(MAX_QUERY_LENGTH)).isEmpty()) return SearchOutcome.Idle
    if (memories == null) return SearchOutcome.Unavailable
    return SearchOutcome.Results(rankMemories(memories, query, zone).map { it.memory })
}

/**
 * Where the typed words show in [text] (UI17 E1: bold in the result title): the ranges of the original words that a
 * typed word matches exactly, as a prefix or inside the word (typo matches are not marked: nothing to point at).
 * Positions are in [text] itself, not in its folded form. Pure.
 */
fun highlightRanges(text: String, query: String): List<IntRange> {
    val typed = words(query.take(MAX_QUERY_LENGTH))
    if (typed.isEmpty()) return emptyList()
    val ranges = ArrayList<IntRange>()
    Regex("[\\p{L}\\p{M}\\p{N}]+").findAll(text).forEach { match ->
        val token = foldForSearch(match.value)
        val kind = typed.mapNotNull { matchWord(it, token) }.minByOrNull { it.ordinal }
        if (kind != null && kind != MatchKind.Fuzzy) ranges += match.range
    }
    return ranges
}

/**
 * What to suggest when nothing matched or nothing is typed yet (UI17 E1): real words from the user's own memories,
 * the most frequent place names and the years with memories, newest year first. Never an invented example. Pure.
 */
fun searchSuggestions(memories: List<Memory>?, zone: ZoneId = ZoneId.systemDefault(), limit: Int = 4): List<String> {
    if (memories.isNullOrEmpty()) return emptyList()
    val places = memories.mapNotNull { it.placeName?.substringBefore(',')?.trim()?.takeIf(String::isNotEmpty) }
        .groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }
            .thenBy { it.key }).map { it.key }
    val years = memories.map { Instant.ofEpochMilli(it.createdAtMillis).atZone(zone).year }.distinct().sortedDescending()
        .map { it.toString() }
    return (places.take(limit - 1) + years).take(limit)
}
