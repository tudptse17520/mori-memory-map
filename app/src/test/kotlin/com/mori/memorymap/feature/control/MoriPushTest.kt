package com.mori.memorymap.feature.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoriPushTest {
    @Test
    fun aNoticeNeedsATitleAndABody() {
        val n = MoriPush.parse(mapOf("id" to "n1", "title" to " Chào ", "body" to "Nội dung", "audience" to "plus"))!!
        assertEquals("Chào", n.title)
        assertTrue(n.plus)
        assertNull(MoriPush.parse(mapOf("title" to "Chào")))
        assertNull(MoriPush.parse(mapOf("title" to " ", "body" to "x")))
    }

    @Test
    fun longTextIsCutToTheLimits() {
        val n = MoriPush.parse(mapOf("title" to "t".repeat(200), "body" to "b".repeat(900)))!!
        assertEquals(80, n.title.length)
        assertEquals(300, n.body.length)
        assertEquals(false, n.plus)
    }
}
