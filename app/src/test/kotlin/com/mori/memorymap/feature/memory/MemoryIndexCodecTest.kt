package com.mori.memorymap.feature.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryIndexCodecTest {
    @Test
    fun everyFieldRoundTripsIncludingTextThatNeedsEscaping() {
        val memories = listOf(
            Memory("a", 1_761_570_000_000, "a.jpg", title = "Tối \"nay\" \\ ở\nThủ Đức", note = "tab\tend\u0001",
                location = MemoryLocation(10.8507, 106.7719, 8.5f)),
            Memory("b", 2, "b.jpg", location = MemoryLocation(-33.0, 151.0, null)),
            Memory("c", 3, "c.jpg"),
        )
        assertEquals(memories, MemoryIndexCodec.decode(MemoryIndexCodec.encode(memories)))
        assertEquals(emptyList<Memory>(), MemoryIndexCodec.decode(MemoryIndexCodec.encode(emptyList())))
    }

    @Test
    fun anythingMalformedIsRejectedNotReadAsEmpty() {
        for (text in listOf("", "{", "[]", "{\"version\":3,\"memories\":[]}", "{\"version\":1}",
            "{\"version\":1,\"memories\":[{\"id\":\"a\"}]}",
            "{\"version\":1,\"memories\":[{\"id\":\"a\",\"createdAt\":1,\"photo\":\"../x.jpg\",\"audience\":\"Private\"}]}",
            "{\"version\":1,\"memories\":[{\"id\":\"a\",\"createdAt\":1,\"photo\":\"a.jpg\",\"audience\":\"Public\"}]}",
            "{\"version\":1,\"memories\":[{\"id\":\"a\",\"createdAt\":1,\"photo\":\"a.jpg\",\"audience\":\"Private\",\"latitude\":1}]}",
            "{\"version\":1,\"memories\":[]} trailing")) {
            assertThrows(IllegalArgumentException::class.java) { MemoryIndexCodec.decode(text) }
        }
    }

    @Test
    fun photoNamesCannotLeaveTheirDirectory() {
        assertTrue(MemoryIndexCodec.isPlainName("m1.jpg"))
        for (name in listOf("", ".", "..", "../m1.jpg", "a/b.jpg", "a\\b.jpg")) assertFalse(MemoryIndexCodec.isPlainName(name))
    }
}
