package com.mori.memorymap.feature.plus

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoriPlusStatusTest {
    @Test
    fun `friends see the badge only with Mori+ and the person's consent`() {
        assertTrue(badgeForFriends(active = true, showToFriends = true))
        assertFalse(badgeForFriends(active = true, showToFriends = false))
        assertFalse(badgeForFriends(active = false, showToFriends = true))
        assertFalse(badgeForFriends(active = false, showToFriends = false))
    }
}
