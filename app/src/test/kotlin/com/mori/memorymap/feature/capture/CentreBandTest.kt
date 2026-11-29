package com.mori.memorymap.feature.capture

import org.junit.Assert.assertArrayEquals
import org.junit.Test

/** UI20.F scrolling fix: a card decodes only the centred band it shows. */
class CentreBandTest {
    @Test
    fun aPortraitPhotoGivesItsMiddleBand() {
        // 2160 × 2880 photo for a 1080 × 477 card band (aspect ≈ 2.264): full width, 954 high, centred.
        assertArrayEquals(intArrayOf(0, 963, 2160, 1917), centreBand(2160, 2880, 2160f / 954f))
    }

    @Test
    fun aWidePhotoGivesItsMiddleColumns() {
        assertArrayEquals(intArrayOf(250, 0, 750, 500), centreBand(1000, 500, 1f))
    }

    @Test
    fun aMatchingPhotoIsKeptWhole() {
        assertArrayEquals(intArrayOf(0, 0, 400, 200), centreBand(400, 200, 2f))
    }

    @Test
    fun nonsenseIsTheWholeImage() {
        assertArrayEquals(intArrayOf(0, 0, 10, 10), centreBand(10, 10, 0f))
    }
}
