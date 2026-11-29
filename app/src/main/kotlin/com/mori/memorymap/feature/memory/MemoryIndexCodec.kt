package com.mori.memorymap.feature.memory

/**
 * The on-device index (`memories/index.json`): a versioned JSON document. Written and read here without org.json
 * (whose Android stub is unusable in JVM tests) and without a new dependency; the format is flat on purpose.
 * [decode] throws [IllegalArgumentException] on anything malformed, so a damaged index is never mistaken for an empty
 * one (which would let the orphan cleanup delete every photo).
 *
 * Version 2 (UI14 B, memories with several photos): an entry may carry `"photos"`, the full ordered list of its photo
 * files (cover first, equal to `"photo"`); single-photo entries are written exactly as in version 1 apart from the
 * version number. Version 1 indexes are still read ([decode]); [LocalMemoryRepository.load] rewrites them as version 2.
 */
object MemoryIndexCodec {
    const val VERSION = 2

    /** Versions [decode] reads. */
    private val READABLE = setOf(1, VERSION)

    /** The version number of a stored index (null when the text is not an index object). */
    fun versionOf(text: String): Int? =
        ((runCatching { Parser(text).document() }.getOrNull() as? Map<*, *>)?.get("version") as? Number)?.toInt()

    fun encode(memories: List<Memory>): String = buildString {
        append("{\"version\":").append(VERSION).append(",\"memories\":[")
        memories.forEachIndexed { index, memory ->
            if (index > 0) append(',')
            append('{')
            field("id", memory.id); append(',')
            append("\"createdAt\":").append(memory.createdAtMillis).append(',')
            field("photo", memory.photoFile); append(',')
            field("title", memory.title); append(',')
            field("note", memory.note); append(',')
            field("audience", memory.audience.name)
            // UI16 C4: optional, written only after a change, so an unchanged index stays byte-identical.
            memory.updatedAtMillis?.let { append(",\"updatedAt\":").append(it) }
            if (memory.favorite) append(",\"favorite\":true")
            // Video memories only, so a photo-only index stays byte-identical.
            memory.videoFile?.let { append(','); field("video", it) }
            memory.videoMillis?.let { append(",\"videoMillis\":").append(it) }
            // Memories with a spoken note only (Mori+), so other indexes stay byte-identical.
            memory.voice?.let { voice ->
                append(','); field("voice", voice.file)
                append(",\"voiceMillis\":").append(voice.millis)
                append(','); field("voiceWave", voice.wave)
            }
            // Sealed memories only (Mori+ time capsule), so other indexes stay byte-identical.
            memory.capsule?.let { capsule ->
                append(",\"capsuleSealedAt\":").append(capsule.sealedAtMillis)
                capsule.opensAtMillis?.let { append(",\"capsuleOpensAt\":").append(it) }
                if (capsule.atPlace) append(",\"capsuleAtPlace\":true")
                capsule.openedAtMillis?.let { append(",\"capsuleOpenedAt\":").append(it) }
            }
            if (memory.groups.isNotEmpty()) {
                append(",\"groups\":[")
                memory.groups.sortedBy { it.ordinal }.forEachIndexed { i, group ->
                    if (i > 0) append(',')
                    string(group.name)
                }
                append(']')
            }
            if (memory.extraPhotos.isNotEmpty()) {
                append(",\"photos\":[")
                memory.photoFiles.forEachIndexed { i, name -> if (i > 0) append(','); string(name) }
                append(']')
            }
            memory.location?.let { location ->
                append(",\"latitude\":").append(location.latitude)
                append(",\"longitude\":").append(location.longitude)
                location.accuracyMeters?.let { append(",\"accuracy\":").append(it) }
                // UI10: optional, written only when known, so an index without places is byte-identical to before.
                memory.placeName?.let { append(','); field("placeName", it) }
                memory.placeDetail?.let { append(','); field("placeDetail", it) }
            }
            append('}')
        }
        append("]}")
    }

    fun decode(text: String): List<Memory> {
        val root = Parser(text).document() as? Map<*, *> ?: bad("root")
        if ((root["version"] as? Number)?.toInt() !in READABLE) bad("version")
        val list = root["memories"] as? List<*> ?: bad("memories")
        return list.map { item ->
            val o = item as? Map<*, *> ?: bad("entry")
            val latitude = (o["latitude"] as? Number)?.toDouble()
            val longitude = (o["longitude"] as? Number)?.toDouble()
            if ((latitude == null) != (longitude == null)) bad("location")
            val cover = (o["photo"] as? String)?.takeIf(::isPlainName) ?: bad("photo")
            // Version 2: the ordered photo list must start with the cover and hold plain, distinct names.
            val all = (o["photos"] as? List<*>)?.map { (it as? String)?.takeIf(::isPlainName) ?: bad("photos") }
            if (all != null && (all.firstOrNull() != cover || all.distinct().size != all.size)) bad("photos")
            Memory(
                id = o["id"] as? String ?: bad("id"),
                createdAtMillis = (o["createdAt"] as? Number)?.toLong() ?: bad("createdAt"),
                photoFile = cover,
                extraPhotos = all?.drop(1).orEmpty(),
                title = o["title"] as? String,
                note = o["note"] as? String,
                location = if (latitude != null && longitude != null) {
                    MemoryLocation(latitude, longitude, (o["accuracy"] as? Number)?.toFloat())
                } else null,
                audience = Audience.entries.firstOrNull { it.name == o["audience"] } ?: bad("audience"),
                // Absent in indexes written before UI10; meaningless without a location.
                placeName = (o["placeName"] as? String)?.takeIf { latitude != null && it.isNotBlank() },
                placeDetail = (o["placeDetail"] as? String)?.takeIf { latitude != null && it.isNotBlank() },
                updatedAtMillis = (o["updatedAt"] as? Number)?.toLong(),
                favorite = o["favorite"] == true,
                videoFile = if ("video" !in o) null else (o["video"] as? String)?.takeIf(::isPlainName) ?: bad("video"),
                videoMillis = (o["videoMillis"] as? Number)?.toLong(),
                voice = if ("voice" !in o) null else VoiceNote(
                    (o["voice"] as? String)?.takeIf(::isPlainName) ?: bad("voice"),
                    (o["voiceMillis"] as? Number)?.toLong() ?: bad("voiceMillis"),
                    (o["voiceWave"] as? String)?.takeIf { w -> w.length <= 200 && w.all { it in '0'..'9' } } ?: ""),
                capsule = (o["capsuleSealedAt"] as? Number)?.toLong()?.let { sealedAt ->
                    Capsule(sealedAt, (o["capsuleOpensAt"] as? Number)?.toLong(), o["capsuleAtPlace"] == true,
                        (o["capsuleOpenedAt"] as? Number)?.toLong())
                },
                groups = if ("groups" !in o) emptySet() else {
                    val groups = o["groups"] as? List<*> ?: bad("groups")
                    groups.map { value -> MemoryGroup.entries.firstOrNull { it.name == value } ?: bad("group") }.toSet()
                },
            )
        }
    }

    /** A bare file name (no directory part): the index can never point outside the photo directory. */
    fun isPlainName(name: String): Boolean =
        name.isNotEmpty() && name != "." && name != ".." && '/' !in name && '\\' !in name && '\u0000' !in name

    private fun bad(what: String): Nothing = throw IllegalArgumentException("memory index: invalid $what")

    private fun StringBuilder.field(name: String, value: String?) {
        append('"').append(name).append("\":")
        if (value == null) append("null") else string(value)
    }

    private fun StringBuilder.string(value: String) {
        append('"')
        for (c in value) when {
            c == '"' -> append("\\\"")
            c == '\\' -> append("\\\\")
            c == '\n' -> append("\\n")
            c == '\r' -> append("\\r")
            c == '\t' -> append("\\t")
            c < ' ' -> append("\\u").append(c.code.toString(16).padStart(4, '0'))
            else -> append(c)
        }
        append('"')
    }

    /** Minimal JSON reader for the shapes [encode] writes (objects, arrays, strings, numbers, null, booleans). */
    private class Parser(private val s: String) {
        private var i = 0

        fun document(): Any? = value().also { skip(); if (i != s.length) bad("trailing data") }

        private fun skip() { while (i < s.length && s[i].isWhitespace()) i++ }

        private fun value(): Any? {
            skip()
            if (i >= s.length) bad("end")
            return when (s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                'n' -> word("null", null)
                't' -> word("true", true)
                'f' -> word("false", false)
                else -> num()
            }
        }

        private fun word(w: String, v: Any?): Any? {
            if (!s.startsWith(w, i)) bad("literal")
            i += w.length
            return v
        }

        private fun obj(): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            i++; skip()
            if (s.getOrNull(i) == '}') { i++; return out }
            while (true) {
                skip()
                if (s.getOrNull(i) != '"') bad("key")
                val key = str()
                skip()
                if (s.getOrNull(i) != ':') bad("colon")
                i++
                out[key] = value()
                skip()
                when (s.getOrNull(i)) {
                    ',' -> i++
                    '}' -> { i++; return out }
                    else -> bad("object")
                }
            }
        }

        private fun arr(): List<Any?> {
            val out = ArrayList<Any?>()
            i++; skip()
            if (s.getOrNull(i) == ']') { i++; return out }
            while (true) {
                out += value()
                skip()
                when (s.getOrNull(i)) {
                    ',' -> i++
                    ']' -> { i++; return out }
                    else -> bad("array")
                }
            }
        }

        private fun str(): String {
            val out = StringBuilder()
            i++
            while (true) {
                if (i >= s.length) bad("string")
                val c = s[i++]
                when (c) {
                    '"' -> return out.toString()
                    '\\' -> {
                        if (i >= s.length) bad("escape")
                        when (val e = s[i++]) {
                            '"', '\\', '/' -> out.append(e)
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'u' -> {
                                if (i + 4 > s.length) bad("unicode")
                                out.append(s.substring(i, i + 4).toIntOrNull(16)?.toChar() ?: bad("unicode"))
                                i += 4
                            }
                            else -> bad("escape")
                        }
                    }
                    else -> out.append(c)
                }
            }
        }

        private fun num(): Number {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            val text = s.substring(start, i)
            return text.toLongOrNull() ?: text.toDoubleOrNull()?.takeIf { it.isFinite() } ?: bad("number")
        }
    }
}
