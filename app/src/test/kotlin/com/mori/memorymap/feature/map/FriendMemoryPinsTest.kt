package com.mori.memorymap.feature.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class FriendMemoryPinsTest {
    @Test fun markerUpdatesWhenAnAuthorChangesAvatarOrCover() {
        val pin = FriendMemoryPin("owner/photo", "Lan", 12.0, 105.0, 10, null, byteArrayOf(2),
            "owner", "Chiều", byteArrayOf(1))
        assertEquals(pin, pin.copy(avatar = byteArrayOf(1)))
        assertNotEquals(pin, pin.copy(avatar = byteArrayOf(3)))
        assertNotEquals(pin, pin.copy(thumbnail = byteArrayOf(4)))
    }

    @Test fun theAuthorColorIsStableAcrossProfileEdits() {
        assertEquals(friendRing("owner"), friendRing("owner"))
        assertNotEquals(0, friendRing("owner"))
    }
}
