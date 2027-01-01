package com.example

import com.example.data.SavingsTransaction
import com.example.util.SavingsSummaryCalculator
import com.example.util.SavingsTermHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavingsTermHelperTest {

    @Test
    fun parsePositiveDuration_supportsEnglishAndBengaliPositiveIntegersOnly() {
        assertEquals(1, SavingsTermHelper.parsePositiveDuration("1"))
        assertEquals(2, SavingsTermHelper.parsePositiveDuration("২"))
        assertEquals(12, SavingsTermHelper.parsePositiveDuration("১২"))
        assertEquals(365, SavingsTermHelper.parsePositiveDuration("365"))

        assertNull(SavingsTermHelper.parsePositiveDuration(""))
        assertNull(SavingsTermHelper.parsePositiveDuration("0"))
        assertNull(SavingsTermHelper.parsePositiveDuration("০"))
        assertNull(SavingsTermHelper.parsePositiveDuration("-3"))
        assertNull(SavingsTermHelper.parsePositiveDuration("2.5"))
        assertNull(SavingsTermHelper.parsePositiveDuration("abc"))
        assertNull(SavingsTermHelper.parsePositiveDuration("10001"))
    }

    @Test
    fun calculateEndDate_computesDailyWeeklyAndMonthlyAccurately() {
        // DAILY: +N days including month/year rollover
        assertEquals("2026-02-04", SavingsTermHelper.calculateEndDate("2026-01-30", "DAILY", 5))
        assertEquals("2027-01-02", SavingsTermHelper.calculateEndDate("2026-12-30", "DAILY", 3))

        // WEEKLY: +N*7 days
        assertEquals("2026-03-15", SavingsTermHelper.calculateEndDate("2026-03-01", "WEEKLY", 2))
        assertEquals("2026-04-12", SavingsTermHelper.calculateEndDate("2026-03-01", "WEEKLY", 6))

        // MONTHLY: +N months including Jan 31 -> Feb 28 (non-leap) and Feb 29 (leap year)
        assertEquals("2026-02-28", SavingsTermHelper.calculateEndDate("2026-01-31", "MONTHLY", 1))
        assertEquals("2024-02-29", SavingsTermHelper.calculateEndDate("2024-01-31", "MONTHLY", 1))
        assertEquals("2026-07-10", SavingsTermHelper.calculateEndDate("2026-05-10", "MONTHLY", 2))
        assertEquals("2027-05-10", SavingsTermHelper.calculateEndDate("2026-05-10", "MONTHLY", 12))

        // Invalid inputs return blank cleanly
        assertEquals("", SavingsTermHelper.calculateEndDate("2026-02-30", "MONTHLY", 1))
        assertEquals("", SavingsTermHelper.calculateEndDate("2026-05-10", "YEARLY", 1))
        assertEquals("", SavingsTermHelper.calculateEndDate("2026-05-10", "MONTHLY", 0))
        assertFalse(SavingsTermHelper.isValidIsoDate("2026-02-30"))
        assertTrue(SavingsTermHelper.isValidIsoDate("2024-02-29"))
    }

    @Test
    fun formatTypeAndDurationBn_rendersTermOnlyWhenSetAndNeverGuessesLegacyRecords() {
        assertEquals("মাসিক · ২ মাস", SavingsTermHelper.formatTypeAndDurationBn("MONTHLY", 2))
        assertEquals("সাপ্তাহিক · ৪ সপ্তাহ", SavingsTermHelper.formatTypeAndDurationBn("WEEKLY", 4))
        assertEquals("দৈনিক · ৩০ দিন", SavingsTermHelper.formatTypeAndDurationBn("DAILY", 30))

        // Legacy transaction without term metadata -> null / blank everywhere
        val legacyTx = SavingsTransaction(
            id = "legacy_1",
            transactionCode = "SAV-0001",
            memberId = "m1",
            type = "DEPOSIT",
            amount = 1500.0,
            depositDate = "2025-10-01"
        )
        assertNull(SavingsTermHelper.formatTypeAndDurationBn(legacyTx))
        assertEquals("", SavingsTermHelper.resolveDisplayStartDate(legacyTx))
        assertEquals("", SavingsTermHelper.resolveDisplayEndDate(legacyTx))

        // Transaction with term metadata resolves display start & computed fallback end date
        val termedTx = SavingsTransaction(
            id = "term_1",
            transactionCode = "SAV-0002",
            memberId = "m1",
            type = "DEPOSIT",
            amount = 2000.0,
            depositDate = "2026-05-10",
            savingsType = "MONTHLY",
            durationCount = 2,
            durationUnit = "MONTH",
            startDate = "2026-05-10",
            endDate = ""
        )
        assertEquals("মাসিক · ২ মাস", SavingsTermHelper.formatTypeAndDurationBn(termedTx))
        assertEquals("2026-05-10", SavingsTermHelper.resolveDisplayStartDate(termedTx))
        assertEquals("2026-07-10", SavingsTermHelper.resolveDisplayEndDate(termedTx))
    }

    @Test
    fun savingsSummaryCalculator_keepsActualBalancesUnchangedByDurationMetadata() {
        val depositWithTerm = SavingsTransaction(
            id = "s1",
            transactionCode = "SAV-101",
            memberId = "m1",
            type = "DEPOSIT",
            amount = 1500.0,
            depositDate = "2026-05-10",
            savingsType = "MONTHLY",
            durationCount = 6,
            durationUnit = "MONTH",
            startDate = "2026-05-10",
            endDate = "2026-11-10"
        )
        val legacyDeposit = SavingsTransaction(
            id = "s2",
            transactionCode = "SAV-102",
            memberId = "m1",
            type = "DEPOSIT",
            amount = 500.0,
            depositDate = "2026-05-01"
        )

        val summary = SavingsSummaryCalculator.calculate(listOf(depositWithTerm, legacyDeposit), todayIso = "2026-05-10")
        assertEquals(2000.0, summary.totalDeposits, 0.001)
        assertEquals(2000.0, summary.netSavings, 0.001)
        assertEquals(1500.0, summary.todayDeposits, 0.001)
        assertEquals(2, summary.depositCount)
    }
}
