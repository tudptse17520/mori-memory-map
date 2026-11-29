package com.mori.memorymap.feature.control

import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Test

class NavBadgeActivityTest {
    @Test
    fun notificationsFromAnotherAccountOrRemovedFriendDoNotStayOnTheTab() {
        val activity = NavBadgeActivity
        val message = Timestamp(10, 0)
        try {
            activity.begin("owner")
            activity.requests("owner", 1)
            activity.update("owner", "pair-a", listOf(message, Timestamp(11, 0)))
            activity.update("owner", "pair-b", listOf(message))
            assertEquals(mapOf("pair-a" to 2, "pair-b" to 1), activity.state.value.unreadByPair)
            assertEquals(3, activity.state.value.messages)
            assertEquals(1, activity.state.value.requests)
            activity.keepPairs("owner", setOf("pair-b"))
            assertEquals(1, activity.state.value.messages)
            assertEquals(mapOf("pair-b" to 1), activity.state.value.unreadByPair)
            activity.begin("other")
            activity.update("owner", "pair-b", listOf(message))
            assertEquals(NavBadgeActivity.State("other"), activity.state.value)
        } finally {
            activity.end("other")
            activity.end("owner")
        }
    }
}
