package com.mori.memorymap.feature.gallery

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** UI14 B5: the EXIF date of a chosen photo, with or without its offset tag. */
class ExifDateTest {
    private val hcm = ZoneId.of("Asia/Ho_Chi_Minh")

    @Test
    fun anExplicitOffsetWinsOverTheDeviceZone() {
        val expected = LocalDateTime.of(2026, 2, 14, 9, 30).toInstant(ZoneOffset.ofHours(9)).toEpochMilli()
        assertEquals(expected, exifDateToMillis("2026:02:14 09:30:00", "+09:00", hcm))
    }

    @Test
    fun withoutAnOffsetTheTimeIsLocalToTheDeviceZone() {
        val expected = LocalDateTime.of(2026, 2, 14, 9, 30).atZone(hcm).toInstant().toEpochMilli()
        assertEquals(expected, exifDateToMillis("2026:02:14 09:30:00", null, hcm))
        assertEquals(expected, exifDateToMillis(" 2026:02:14 09:30:00 ", "  ", hcm))
        assertEquals(expected, exifDateToMillis("2026:02:14 09:30:00", "garbage", hcm))
    }

    @Test
    fun aMissingOrMalformedDateIsNull() {
        assertNull(exifDateToMillis(null, "+07:00", hcm))
        assertNull(exifDateToMillis("0000:00:00 00:00:00", null, hcm))
        assertNull(exifDateToMillis("14/02/2026", null, hcm))
    }
}
