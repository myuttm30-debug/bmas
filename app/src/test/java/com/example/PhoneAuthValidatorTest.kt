package com.example

import com.example.util.PhoneAuthValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneAuthValidatorTest {

    @Test
    fun normalizeAndValidateBangladeshPhone_handlesLocalInternationalAndBanglaDigits() {
        assertEquals("+8801712345678", PhoneAuthValidator.validateBangladeshPhone("01712345678").getOrNull())
        assertEquals("+8801712345678", PhoneAuthValidator.validateBangladeshPhone("+8801712345678").getOrNull())
        assertEquals("+8801712345678", PhoneAuthValidator.validateBangladeshPhone("880 1712-345678").getOrNull())
        assertEquals("+8801812345678", PhoneAuthValidator.validateBangladeshPhone("০১৮১২৩৪৫৬৭৮").getOrNull())

        assertTrue(PhoneAuthValidator.validateBangladeshPhone("01112345678").isFailure)
        assertTrue(PhoneAuthValidator.validateBangladeshPhone("0171234").isFailure)
        assertTrue(PhoneAuthValidator.validateBangladeshPhone("").isFailure)
    }

    @Test
    fun normalizeAndValidateUsername_handlesValidAndInvalidUsernames() {
        assertEquals("ahad", PhoneAuthValidator.validateUsername("  Ahad ").getOrNull())
        assertEquals("rahim_2026", PhoneAuthValidator.validateUsername("Rahim_2026").getOrNull())
        assertEquals("user.name-1", PhoneAuthValidator.validateUsername("user.name-1").getOrNull())

        assertTrue(PhoneAuthValidator.validateUsername("ab").isFailure)
        assertTrue(PhoneAuthValidator.validateUsername("user name").isFailure)
        assertTrue(PhoneAuthValidator.validateUsername("user@domain").isFailure)
        assertTrue(PhoneAuthValidator.validateUsername("_username").isFailure)
        assertTrue(PhoneAuthValidator.validateUsername("ইউজার").isFailure)
        assertTrue(PhoneAuthValidator.validateUsername("").isFailure)
    }

    @Test
    fun validateCustomerRegistration_validatesAllFiveFieldsAndMatchingPassword() {
        val valid = PhoneAuthValidator.validateCustomerRegistration(
            fullName = "মোঃ আরিফুল ইসলাম",
            username = "Ariful_BD",
            address = "মিরপুর-১০, ঢাকা",
            password = "secret123",
            confirmPassword = "secret123"
        )
        assertTrue(valid.isSuccess)
        assertEquals("ariful_bd", valid.getOrNull())

        // Short name
        assertTrue(
            PhoneAuthValidator.validateCustomerRegistration(
                fullName = "ক",
                username = "ariful_bd",
                address = "ঢাকা",
                password = "secret123",
                confirmPassword = "secret123"
            ).isFailure
        )

        // Missing address
        assertTrue(
            PhoneAuthValidator.validateCustomerRegistration(
                fullName = "আরিফুল ইসলাম",
                username = "ariful_bd",
                address = "ক",
                password = "secret123",
                confirmPassword = "secret123"
            ).isFailure
        )

        // Password mismatch
        assertTrue(
            PhoneAuthValidator.validateCustomerRegistration(
                fullName = "আরিফুল ইসলাম",
                username = "ariful_bd",
                address = "ঢাকা, বাংলাদেশ",
                password = "secret123",
                confirmPassword = "secret456"
            ).isFailure
        )

        // Short password (<6)
        assertTrue(
            PhoneAuthValidator.validateCustomerRegistration(
                fullName = "আরিফুল ইসলাম",
                username = "ariful_bd",
                address = "ঢাকা, বাংলাদেশ",
                password = "12345",
                confirmPassword = "12345"
            ).isFailure
        )
    }

    @Test
    fun validateStrongPassword_enforcesComplexityAndBlocksWeakPasswords() {
        assertTrue(
            PhoneAuthValidator.validateStrongPassword(
                newPassword = "Somiti@2026Strong",
                confirmPassword = "Somiti@2026Strong",
                identifier = "ariful_bd",
                currentPassword = "OldPassword1"
            ).isSuccess
        )

        // Missing uppercase
        assertTrue(
            PhoneAuthValidator.validateStrongPassword("somiti2026", "somiti2026").isFailure
        )
        // Common weak password
        assertTrue(
            PhoneAuthValidator.validateStrongPassword("12345678", "12345678").isFailure
        )
        // Same as current password
        assertTrue(
            PhoneAuthValidator.validateStrongPassword(
                newPassword = "StrongPass1",
                confirmPassword = "StrongPass1",
                currentPassword = "StrongPass1"
            ).isFailure
        )
    }

    @Test
    fun validatePasswordResetRequest_validatesNameUsernameAndSanitizesNote() {
        val ok = PhoneAuthValidator.validatePasswordResetRequest(
            fullName = "রহিম উদ্দিন",
            username = "Rahim_01",
            identityNote = "পুরাতন সদস্য কোড BMAS-005"
        )
        assertTrue(ok.isSuccess)
        assertEquals("rahim_01", ok.getOrNull())

        assertTrue(
            PhoneAuthValidator.validatePasswordResetRequest(
                fullName = "<script>",
                username = "rahim_01"
            ).isFailure
        )
    }
}
