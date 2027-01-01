package com.example.util

import com.example.data.FinancialAdjustmentRecord
import com.example.data.FinePaymentRecord
import com.example.data.LoanRecord
import com.example.data.LoanRepayment
import com.example.data.MemberLedgerEntry
import com.example.data.SavingsTransaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyLedgerCalculatorTest {

    private val memberA = "MEM-A"
    private val memberB = "MEM-B"

    @Test
    fun chronologicalMergeComputesAccurateRunningBalancesAndExcludesOtherMembersAndPendingLoans() {
        val savings = listOf(
            SavingsTransaction(
                id = "SAV-1",
                transactionCode = "SAV-101",
                memberId = memberA,
                type = "DEPOSIT",
                amount = 2000.0,
                paymentMethod = "CASH",
                depositDate = "2026-01-05",
                description = "জানুয়ারি সঞ্চয়"
            ),
            SavingsTransaction(
                id = "SAV-2",
                transactionCode = "WDR-102",
                memberId = memberA,
                type = "WITHDRAWAL",
                amount = 500.0,
                paymentMethod = "CASH",
                depositDate = "2026-01-20",
                description = "আংশিক উত্তোলন"
            ),
            SavingsTransaction(
                id = "SAV-OTHER",
                transactionCode = "SAV-999",
                memberId = memberB,
                type = "DEPOSIT",
                amount = 9999.0,
                paymentMethod = "CASH",
                depositDate = "2026-01-10"
            )
        )
        val loans = listOf(
            LoanRecord(
                id = "LN-1",
                loanCode = "LN-101",
                memberId = memberA,
                principalAmount = 5000.0,
                status = "ACTIVE",
                purpose = "ব্যবসা",
                applicationDate = "2026-02-01",
                disbursementDate = "2026-02-02"
            ),
            LoanRecord(
                id = "LN-PEND",
                loanCode = "LN-102",
                memberId = memberA,
                principalAmount = 8000.0,
                status = "PENDING",
                purpose = "অপেক্ষমাণ",
                applicationDate = "2026-02-05"
            )
        )
        val repayments = listOf(
            LoanRepayment(
                id = "REP-1",
                repaymentCode = "LPY-101",
                loanId = "LN-1",
                memberId = memberA,
                amount = 1100.0,
                paymentMethod = "BKASH",
                paymentDate = "2026-02-15",
                remarks = "১ম কিস্তি"
            )
        )
        val adjustments = listOf(
            FinancialAdjustmentRecord(
                id = "ADJ-1",
                adjustmentCode = "ADJ-101",
                memberId = memberA,
                targetBucket = "SAVINGS",
                direction = "INCREASE",
                amount = 300.0,
                reason = "মুনাফা যোগ",
                adjustedDate = "2026-02-20"
            )
        )
        val fines = listOf(
            FinePaymentRecord(
                id = "FIN-1",
                fineCode = "FIN-101",
                memberId = memberA,
                amount = 100.0,
                reason = "বিলম্ব ফি",
                paymentDate = "2026-02-22"
            )
        )
        val customEntries = listOf(
            MemberLedgerEntry(
                id = "LED-1",
                entryCode = "KHT-101",
                memberId = memberA,
                entryKind = "OTHER",
                direction = "DEBIT",
                amount = 200.0,
                entryDate = "2026-02-25",
                description = "সদস্য সার্ভিস চার্জ"
            )
        )

        val report = MoneyLedgerCalculator.buildMemberLedger(
            memberId = memberA,
            savings = savings,
            loans = loans,
            repayments = repayments,
            adjustments = adjustments,
            finePayments = fines,
            customEntries = customEntries
        )

        // Expected chronological order:
        // 1. 2026-01-05 +2000 -> 2000
        // 2. 2026-01-20 -500  -> 1500
        // 3. 2026-02-02 -5000 -> -3500
        // 4. 2026-02-15 +1100 -> -2400
        // 5. 2026-02-20 +300  -> -2100
        // 6. 2026-02-22 +100  -> -2000
        // 7. 2026-02-25 -200  -> -2200
        assertEquals(7, report.rows.size)
        assertEquals(0.0, report.openingBalance, 0.001)
        assertEquals(3500.0, report.totalCredit, 0.001)
        assertEquals(5700.0, report.totalDebit, 0.001)
        assertEquals(-2200.0, report.closingBalance, 0.001)

        assertEquals(2000.0, report.rows[0].runningBalance, 0.001)
        assertEquals(1500.0, report.rows[1].runningBalance, 0.001)
        assertEquals(-3500.0, report.rows[2].runningBalance, 0.001)
        assertEquals(-2400.0, report.rows[3].runningBalance, 0.001)
        assertEquals(-2100.0, report.rows[4].runningBalance, 0.001)
        assertEquals(-2000.0, report.rows[5].runningBalance, 0.001)
        assertEquals(-2200.0, report.rows[6].runningBalance, 0.001)
        assertEquals(listOf("2026"), report.availableYears)
    }

    @Test
    fun monthAndYearFilterCarriesForwardOpeningBalanceAccurately() {
        val savings = listOf(
            SavingsTransaction(
                id = "S1",
                transactionCode = "SAV-1",
                memberId = memberA,
                type = "DEPOSIT",
                amount = 1500.0,
                depositDate = "2025-12-10"
            ),
            SavingsTransaction(
                id = "S2",
                transactionCode = "SAV-2",
                memberId = memberA,
                type = "DEPOSIT",
                amount = 1000.0,
                depositDate = "2026-01-12"
            ),
            SavingsTransaction(
                id = "S3",
                transactionCode = "WDR-3",
                memberId = memberA,
                type = "WITHDRAWAL",
                amount = 400.0,
                depositDate = "2026-02-10"
            )
        )

        val febReport = MoneyLedgerCalculator.buildMemberLedger(
            memberId = memberA,
            savings = savings,
            loans = emptyList(),
            repayments = emptyList(),
            adjustments = emptyList(),
            finePayments = emptyList(),
            customEntries = emptyList(),
            selectedYear = "2026",
            selectedMonth = "02"
        )

        assertEquals(2500.0, febReport.openingBalance, 0.001)
        assertEquals(0.0, febReport.totalCredit, 0.001)
        assertEquals(400.0, febReport.totalDebit, 0.001)
        assertEquals(2100.0, febReport.closingBalance, 0.001)
        assertEquals(1, febReport.rows.size)
        assertEquals(2100.0, febReport.rows.first().runningBalance, 0.001)
        assertEquals(listOf("2026", "2025"), febReport.availableYears)
    }

    @Test
    fun categoryFilterAndNewestFirstOrderingPreserveRowRunningBalances() {
        val savings = listOf(
            SavingsTransaction(id = "S1", memberId = memberA, type = "DEPOSIT", amount = 1000.0, depositDate = "2026-03-01"),
            SavingsTransaction(id = "S2", memberId = memberA, type = "DEPOSIT", amount = 500.0, depositDate = "2026-03-10")
        )
        val loans = listOf(
            LoanRecord(id = "L1", memberId = memberA, principalAmount = 4000.0, status = "ACTIVE", disbursementDate = "2026-03-05")
        )

        val savingsReversed = MoneyLedgerCalculator.buildMemberLedger(
            memberId = memberA,
            savings = savings,
            loans = loans,
            repayments = emptyList(),
            adjustments = emptyList(),
            finePayments = emptyList(),
            customEntries = emptyList(),
            categoryFilter = LedgerCategoryFilter.SAVINGS,
            newestFirst = true
        )

        assertEquals(2, savingsReversed.rows.size)
        assertEquals("2026-03-10", savingsReversed.rows[0].dateIso)
        assertEquals(1500.0, savingsReversed.rows[0].runningBalance, 0.001)
        assertEquals("2026-03-01", savingsReversed.rows[1].dateIso)
        assertEquals(1000.0, savingsReversed.rows[1].runningBalance, 0.001)
    }

    @Test
    fun bengaliAndEnglishFormattingWorksCleanly() {
        val bnAmount = MoneyLedgerCalculator.formatAmount(125000.0, "৳", LedgerNumberMode.BENGALI)
        val enAmount = MoneyLedgerCalculator.formatAmount(125000.0, "৳", LedgerNumberMode.ENGLISH)
        val bnDate = MoneyLedgerCalculator.formatDate("2026-03-15", LedgerNumberMode.BENGALI)
        val enDate = MoneyLedgerCalculator.formatDate("2026-03-15", LedgerNumberMode.ENGLISH)

        assertEquals("৳ ১,২৫,০০০", bnAmount)
        assertEquals("৳ 1,25,000", enAmount)
        assertTrue(bnDate.contains("মার্চ"))
        assertTrue(bnDate.contains("২০২৬"))
        assertEquals("15 Mar 2026", enDate)
    }
}
