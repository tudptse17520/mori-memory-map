package com.mori.memorymap.feature.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneNumberTest {
    @Test fun localNumbersUseTheVietnamCountryCodeAndInternationalNumbersKeepTheirs() {
        assertEquals("+84912345678", internationalPhone(" 091 234 5678 "))
        assertEquals("+12025550123", internationalPhone("+1-202-555-0123"))
        assertNull(internationalPhone("091"))
        assertNull(internationalPhone("123456789"))
        assertNull(internationalPhone("+0123456789"))
        assertNull(internationalPhone("+8491234abc"))
    }
}
