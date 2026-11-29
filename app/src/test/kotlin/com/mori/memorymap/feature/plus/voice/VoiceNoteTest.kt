package com.mori.memorymap.feature.plus.voice

import com.mori.memorymap.feature.memory.Memory
import com.mori.memorymap.feature.memory.MemoryIndexCodec
import com.mori.memorymap.feature.memory.VoiceNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceNoteTest {
    @Test
    fun `the waveform is one digit per bar, louder is higher, silence is zero`() {
        val wave = voiceWave(List(96) { i -> if (i < 48) 0 else 30_000 })
        assertEquals(VOICE_BARS, wave.length)
        assertTrue(wave.take(20).all { it == '0' })
        assertTrue(wave.takeLast(20).all { it >= '8' })
        assertEquals("", voiceWave(emptyList()))
        assertEquals(3, voiceWave(listOf(100, 1_000, 10_000)).length)
    }

    @Test
    fun `times read as minutes and seconds`() {
        assertEquals("0:07", voiceTime(7_400))
        assertEquals("1:00", voiceTime(60_000))
    }

    @Test
    fun `a spoken note survives the index and counts as one of the memory's files`() {
        val memory = Memory("m1", 1_000, "m1.jpg", voice = VoiceNote("m1-voice-5.m4a", 12_300, "123456789"))
        val back = MemoryIndexCodec.decode(MemoryIndexCodec.encode(listOf(memory))).single()
        assertEquals(memory.voice, back.voice)
        assertTrue("m1-voice-5.m4a" in back.storedFiles)
        // An index without notes is unchanged by the new field.
        val plain = Memory("m2", 1_000, "m2.jpg")
        assertTrue("voice" !in MemoryIndexCodec.encode(listOf(plain)))
    }
}
