package com.mori.memorymap.feature.control

import org.junit.Assert.*
import org.junit.Test

class SocialNoticeTest {
    @Test
    fun activityLinksRespectTheirExpectedShape() {
        assertEquals(SocialNoticeTarget("bob", SocialNoticeKind.Chat, "alice_bob"),
            SocialNoticeTarget.read("bob", "chat", "alice_bob"))
        assertNotNull(SocialNoticeTarget.read("user_id", "chat", "alice_user_id"))
        assertNull(SocialNoticeTarget.read("bob", "chat", "alice_robob"))
        assertNotNull(SocialNoticeTarget.read("bob", "map-photo", "alice/id"))
        assertNull(SocialNoticeTarget.read("bob", "map-photo", "bob/id"))
        assertNull(SocialNoticeTarget.read("bob", "map-photo", "alice/a/b"))
        assertNull(SocialNoticeTarget.read("bob", "map-reaction", "../photo"))
        assertNull(SocialNoticeTarget.read("bob", "admin", "id"))
    }

    @Test
    fun preferencesTreatSharedPhotosSeparatelyFromNewsAndChat() {
        val settings = NotificationOptions(chat = false, friends = false, news = false)
        assertFalse(settings.allows(null))
        assertFalse(settings.allows(SocialNoticeKind.Chat))
        assertFalse(settings.allows(SocialNoticeKind.FriendRequest))
        assertTrue(settings.allows(SocialNoticeKind.MapPhoto))
        assertTrue(settings.allows(SocialNoticeKind.SharedMemory))
        assertTrue(settings.allows(SocialNoticeKind.Reaction))
    }
}
