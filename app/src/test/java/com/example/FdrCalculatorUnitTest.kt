package com.example

import com.example.data.FdrAccount
import com.example.util.FdrCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FdrCalculatorUnitTest {

    @Test
    fun simpleInterestCalculationIsAccurate() {
        val result = FdrCalculator.calculate(
            depositAmount = 100_000.0,
            annualInterestRate = 10.0,
            durationMonths = 12,
            method = "SIMPLE"
        )
        assertEquals(10_000.0, result.expectedProfit, 0.01)
        assertEquals(110_000.0, result.maturityAmount, 0.01)
    }

    @Test
    fun compoundQuarterlyCalculationIsAccurate() {
        val result = FdrCalculator.calculate(
            depositAmount = 100_000.0,
            annualInterestRate = 12.0,
            durationMonths = 12,
            method = "COMPOUND_QUARTERLY"
        )
        // 100000 * (1 + 0.03)^4 = 112550.88
        assertEquals(12_550.88, result.expectedProfit, 0.05)
        assertEquals(112_550.88, result.maturityAmount, 0.05)
    }

    @Test
    fun maturityDateAndEffectiveStatusWorkAccurately() {
        val maturity = FdrCalculator.calculateMaturityDate("2026-01-15", 12)
        assertEquals("2027-01-15", maturity)
        assertTrue(FdrCalculator.isValidIsoDate("2026-11-19"))
        assertFalse(FdrCalculator.isValidIsoDate("19-11-2026"))

        val activeFdr = FdrAccount(status = "ACTIVE", maturityDate = "2027-01-15")
        assertEquals("ACTIVE", activeFdr.effectiveStatus(todayIso = "2026-11-19"))
        assertEquals("MATURED", activeFdr.effectiveStatus(todayIso = "2027-01-15"))
        assertEquals("MATURED", activeFdr.effectiveStatus(todayIso = "2027-02-01"))

        val closedFdr = FdrAccount(status = "CLOSED", maturityDate = "2026-01-01")
        assertEquals("CLOSED", closedFdr.effectiveStatus(todayIso = "2026-11-19"))
    }
}
