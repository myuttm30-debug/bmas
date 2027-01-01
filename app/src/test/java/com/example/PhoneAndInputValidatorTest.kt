package com.example

import com.example.util.PhoneAndInputValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneAndInputValidatorTest {

    @Test
    fun normalizeBangladeshPhone_acceptsStandardFormatsAndBengaliDigits() {
        assertEquals("+8801836326564", PhoneAndInputValidator.normalizeBangladeshPhone("01836326564"))
        assertEquals("+8801836326564", PhoneAndInputValidator.normalizeBangladeshPhone("+8801836326564"))
        assertEquals("+8801836326564", PhoneAndInputValidator.normalizeBangladeshPhone("8801836326564"))
        assertEquals("+8801836326564", PhoneAndInputValidator.normalizeBangladeshPhone("008801836326564"))
        assertEquals("+8801836326564", PhoneAndInputValidator.normalizeBangladeshPhone("+88001836326564"))
        assertEquals("+8801836326564", PhoneAndInputValidator.normalizeBangladeshPhone("88001836326564"))
        assertEquals("+8801836326564", PhoneAndInputValidator.normalizeBangladeshPhone("+880+8801836326564"))
        assertEquals("+8801836326564", PhoneAndInputValidator.normalizeBangladeshPhone("8808801836326564"))
        assertEquals("+8801836326564", PhoneAndInputValidator.normalizeBangladeshPhone("০১৮৩৬৩২৬৫৬৪"))
        assertEquals("+8801712345678", PhoneAndInputValidator.normalizeBangladeshPhone("01712345678"))
        assertEquals("+8801712345678", PhoneAndInputValidator.normalizeBangladeshPhone("01712-345 678"))
        assertEquals("+8801912345678", PhoneAndInputValidator.normalizeBangladeshPhone("+৮৮০১৯১২৩৪৫৬৭৮"))
        assertEquals("+8801312345678", PhoneAndInputValidator.normalizeBangladeshPhone("1312345678"))
    }

    @Test
    fun normalizeBangladeshPhone_neverDuplicatesCountryCodeWhenCalledRepeatedly() {
        val once = PhoneAndInputValidator.normalizeBangladeshPhone("01836326564")
        val twice = PhoneAndInputValidator.normalizeBangladeshPhone(once)
        val thrice = PhoneAndInputValidator.normalizeBangladeshPhone("+880$once")
        assertEquals("+8801836326564", once)
        assertEquals("+8801836326564", twice)
        assertEquals("+8801836326564", thrice)
    }

    @Test
    fun normalizeBangladeshPhone_rejectsInvalidNumbers() {
        assertEquals("", PhoneAndInputValidator.normalizeBangladeshPhone(""))
        assertEquals("", PhoneAndInputValidator.normalizeBangladeshPhone("01212345678")) // invalid operator 012
        assertEquals("", PhoneAndInputValidator.normalizeBangladeshPhone("017123456"))   // too short
        assertEquals("", PhoneAndInputValidator.normalizeBangladeshPhone("+919876543210"))
        assertEquals("", PhoneAndInputValidator.normalizeBangladeshPhone("018363265649")) // too long
    }

    @Test
    fun validateAndCleanComment_acceptsCleanBengaliAndRejectsXssHtml() {
        val ok = PhoneAndInputValidator.validateAndCleanComment("  চমৎকার আয়োজন, সবার জন্য শুভকামনা!  ")
        assertTrue(ok.isSuccess)
        assertEquals("চমৎকার আয়োজন, সবার জন্য শুভকামনা!", ok.getOrNull())

        assertTrue(PhoneAndInputValidator.validateAndCleanComment("   ").isFailure)
        assertTrue(PhoneAndInputValidator.validateAndCleanComment("<script>alert(1)</script>").isFailure)
        assertTrue(PhoneAndInputValidator.validateAndCleanComment("Hello <b>world</b>").isFailure)
        assertTrue(PhoneAndInputValidator.validateAndCleanComment("javascript:alert(1)").isFailure)
        assertTrue(PhoneAndInputValidator.validateAndCleanComment("a".repeat(501)).isFailure)
    }

    @Test
    fun normalizeEmail_trimsAndLowercases() {
        assertEquals("member@example.com", PhoneAndInputValidator.normalizeEmail("  Member@EXAMPLE.com "))
    }
}
