package com.example.payment

import com.example.data.LoanRecord
import com.example.data.Member
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PayableCalculatorTest {

    @Test
    fun zeroDuesWithHighTotalSavingsReturnsZeroPayable() {
        val member = Member(
            id = "MEM-1",
            userId = "uid-1",
            name = "আরিফুল ইসলাম",
            totalSavings = 125_000.0,
            scheduledSavingsDue = 0.0,
            pendingFineAmount = 0.0
        )
        val completedLoan = LoanRecord(
            id = "LN-DONE",
            loanCode = "LN-100",
            memberId = "MEM-1",
            memberUserId = "uid-1",
            status = "COMPLETED",
            monthlyInstallment = 2500.0,
            remainingBalance = 0.0
        )

        val breakdown = PayableCalculator.calculate(member, listOf(completedLoan))

        assertEquals(0.0, breakdown.totalPayable, 0.001)
        assertEquals(0.0, breakdown.savingsDue, 0.001)
        assertEquals(0.0, breakdown.loanDue, 0.001)
        assertEquals(0.0, breakdown.fineDue, 0.001)
        assertFalse(breakdown.hasPayableDue)
    }

    @Test
    fun prioritizesOverdueLoanOverActiveAndApproved() {
        val member = Member(
            id = "MEM-2",
            userId = "uid-2",
            scheduledSavingsDue = 1000.0,
            pendingFineAmount = 150.0,
            fineReason = "বিলম্ব জরিমানা"
        )
        val loans = listOf(
            LoanRecord(
                id = "L-APR",
                loanCode = "LN-01",
                memberId = "MEM-2",
                status = "APPROVED",
                monthlyInstallment = 900.0,
                remainingBalance = 4500.0
            ),
            LoanRecord(
                id = "L-ACT",
                loanCode = "LN-02",
                memberId = "MEM-2",
                status = "ACTIVE",
                monthlyInstallment = 1200.0,
                remainingBalance = 6000.0
            ),
            LoanRecord(
                id = "L-OVR",
                loanCode = "LN-03",
                memberId = "MEM-2",
                status = "OVERDUE",
                monthlyInstallment = 2200.0,
                remainingBalance = 1500.0
            )
        )

        val breakdown = PayableCalculator.calculate(member, loans)

        assertEquals(1000.0, breakdown.savingsDue, 0.001)
        assertEquals(1500.0, breakdown.loanDue, 0.001)
        assertEquals(150.0, breakdown.fineDue, 0.001)
        assertEquals(2650.0, breakdown.totalPayable, 0.001)
        assertEquals("L-OVR", breakdown.targetLoanId)
        assertTrue(breakdown.hasPayableDue)
    }

    @Test
    fun specialPayableOverrideAllocatesFineThenLoanThenSavings() {
        val member = Member(
            id = "MEM-3",
            scheduledSavingsDue = 1000.0,
            pendingFineAmount = 200.0,
            specialPayableEnabled = true,
            specialPayableAmount = 1600.0
        )
        val loans = listOf(
            LoanRecord(
                id = "L-1",
                loanCode = "LN-09",
                memberId = "MEM-3",
                status = "ACTIVE",
                monthlyInstallment = 900.0,
                remainingBalance = 5000.0
            )
        )

        val breakdown = PayableCalculator.calculate(member, loans)

        assertEquals(1600.0, breakdown.totalPayable, 0.001)
        assertEquals(200.0, breakdown.fineDue, 0.001)
        assertEquals(900.0, breakdown.loanDue, 0.001)
        assertEquals(500.0, breakdown.savingsDue, 0.001)
    }
}
