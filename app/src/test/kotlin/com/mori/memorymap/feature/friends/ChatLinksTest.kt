package com.mori.memorymap.feature.friends

import org.junit.Assert.assertEquals
import org.junit.Test

/** Owner 2026-12-03: links friends send open the app or page they point to. */
class ChatLinksTest {
    private fun urls(text: String) = chatLinks(text).map { it.second }

    @Test
    fun webAddressesAreFoundWithOrWithoutScheme() {
        assertEquals(listOf("https://youtu.be/abc123"), urls("xem cái này https://youtu.be/abc123 nhé"))
        assertEquals(listOf("https://www.facebook.com/mori"), urls("www.facebook.com/mori."))
        assertEquals(listOf("https://shopee.vn/item?id=1"), urls("mua ở shopee.vn/item?id=1!"))
        assertEquals(listOf("http://a.com/x", "https://b.io"), urls("http://a.com/x và b.io"))
    }

    @Test
    fun ordinaryTextAndMailAreNotLinks() {
        assertEquals(emptyList<String>(), urls("3.5 điểm, Mr.An đi rồi"))
        assertEquals(emptyList<String>(), urls("mail tớ: an@gmail.com"))
        assertEquals(emptyList<String>(), urls("ok"))
    }

    @Test
    fun rangesStopBeforeTrailingPunctuation() {
        val text = "(https://mori.app/a)"
        val (range, url) = chatLinks(text).single()
        assertEquals("https://mori.app/a", url)
        assertEquals("https://mori.app/a", text.substring(range.first, range.last + 1))
    }
}
