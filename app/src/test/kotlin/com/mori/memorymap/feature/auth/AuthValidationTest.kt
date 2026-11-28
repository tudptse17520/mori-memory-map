package com.mori.memorymap.feature.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthValidationTest {
    @Test
    fun emailIsTrimmedAndChecked() {
        assertNull(AuthValidation.email("  ten@vi.du  "))
        assertEquals("ten@vi.du", AuthValidation.normalizedEmail("  ten@vi.du  "))
        assertEquals(FieldError.Required, AuthValidation.email("   "))
        assertEquals(FieldError.InvalidEmail, AuthValidation.email("ten@vidu"))
        assertEquals(FieldError.InvalidEmail, AuthValidation.email("ten vi@du.vn"))
        assertEquals(FieldError.InvalidEmail, AuthValidation.email("@du.vn"))
    }

    @Test
    fun newPasswordAllowsFifteenTo128CodePointsExactlyAsTyped() {
        assertEquals(FieldError.Required, AuthValidation.newPassword(""))
        assertEquals(FieldError.PasswordTooShort, AuthValidation.newPassword("😀".repeat(14)))
        assertNull(AuthValidation.newPassword("😀".repeat(15)))
        assertNull(AuthValidation.newPassword("correct horse battery staple"))
        assertNull(AuthValidation.newPassword("  a long phrase  "))
        assertNull(AuthValidation.newPassword("a".repeat(128)))
        assertEquals(FieldError.PasswordTooLong, AuthValidation.newPassword("a".repeat(129)))
    }

    @Test
    fun confirmationMustMatchExactly() {
        assertNull(AuthValidation.confirmation("matkhau123", "matkhau123"))
        assertEquals(FieldError.PasswordMismatch, AuthValidation.confirmation("matkhau123", "matkhau123 "))
        assertEquals(FieldError.PasswordMismatch, AuthValidation.confirmation("Matkhau123", "matkhau123"))
        assertEquals(FieldError.Required, AuthValidation.confirmation("matkhau123", ""))
    }

    @Test
    fun signInDoesNotApplyTheNewPasswordRule() {
        // An existing account may have an older, shorter password: only emptiness is checked.
        assertNull(AuthValidation.existingPassword("abc"))
        assertEquals(FieldError.Required, AuthValidation.existingPassword(""))
    }

    @Test
    fun nameMustNotBeBlank() {
        assertEquals(FieldError.Required, AuthValidation.name("   "))
        assertNull(AuthValidation.name("Mai"))
    }
}
