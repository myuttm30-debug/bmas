package com.example

import com.example.data.SavingsLoanReconciliation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavingsAndLoanEditDeleteTest {

    @Test
    fun savingsEditSameMember_adjustsDepositAndWithdrawalAccurately() {
        // Member has 5000 from a 2000 deposit + 3000 prior; edit 2000 -> 3500
        val increased = SavingsLoanReconciliation.computeSameMemberSavingsBalanceAfterEdit(
            currentSavings = 5000.0,
            oldType = "DEPOSIT",
            oldAmount = 2000.0,
            newType = "DEPOSIT",
            newAmount = 3500.0
        )
        assertEquals(6500.0, increased, 0.01)

        // Edit deposit 2000 -> withdrawal 1000 => 5000 - 2000 - 1000 = 2000
        val flippedToWithdrawal = SavingsLoanReconciliation.computeSameMemberSavingsBalanceAfterEdit(
            currentSavings = 5000.0,
            oldType = "DEPOSIT",
            oldAmount = 2000.0,
            newType = "WITHDRAWAL",
            newAmount = 1000.0
        )
        assertEquals(2000.0, flippedToWithdrawal, 0.01)

        // Detecting negative balance guard
        val wouldBeNegative = SavingsLoanReconciliation.computeSameMemberSavingsBalanceAfterEdit(
            currentSavings = 1500.0,
            oldType = "DEPOSIT",
            oldAmount = 2000.0,
            newType = "DEPOSIT",
            newAmount = 200.0
        )
        assertTrue(wouldBeNegative < 0.0)
    }

    @Test
    fun savingsEditReassignMember_adjustsBothMembersOnly() {
        val (oldMemberNext, newMemberNext) = SavingsLoanReconciliation.computeReassignedSavingsBalances(
            oldMemberSavings = 4000.0,
            newMemberSavings = 1200.0,
            oldType = "DEPOSIT",
            oldAmount = 1500.0,
            newType = "DEPOSIT",
            newAmount = 1800.0
        )
        assertEquals(2500.0, oldMemberNext, 0.01)
        assertEquals(3000.0, newMemberNext, 0.01)
    }

    @Test
    fun savingsDelete_reconcilesDepositAndWithdrawal() {
        val afterDepositDelete = SavingsLoanReconciliation.computeSavingsBalanceAfterDelete(
            currentSavings = 5000.0,
            type = "DEPOSIT",
            amount = 1200.0
        )
        assertEquals(3800.0, afterDepositDelete, 0.01)

        val afterWithdrawalDelete = SavingsLoanReconciliation.computeSavingsBalanceAfterDelete(
            currentSavings = 3800.0,
            type = "WITHDRAWAL",
            amount = 700.0
        )
        assertEquals(4500.0, afterWithdrawalDelete, 0.01)
    }

    @Test
    fun onlineMfsBackedSavings_isProtectedFromDirectDeletion() {
        assertTrue(
            SavingsLoanReconciliation.isOnlineMfsBackedSavings(
                transactionCode = "SAV-261127-1010",
                paymentRecordId = "PAY-261127-9999"
            )
        )
        assertTrue(
            SavingsLoanReconciliation.isOnlineMfsBackedSavings(
                transactionCode = "PAY-261127-1111",
                paymentRecordId = ""
            )
        )
        assertFalse(
            SavingsLoanReconciliation.isOnlineMfsBackedSavings(
                transactionCode = "SAV-261127-1010",
                paymentRecordId = ""
            )
        )
    }

    @Test
    fun loanTotalsAndStatusDelta_recomputeCorrectly() {
        val totals = SavingsLoanReconciliation.computeLoanTotals(
            principalAmount = 10_000.0,
            interestRate = 10.0,
            durationMonths = 10,
            customMonthlyInstallment = null,
            paidAmount = 3_000.0
        )
        assertEquals(11_000.0, totals.totalPayable, 0.01)
        assertEquals(1_100.0, totals.monthlyInstallment, 0.01)
        assertEquals(8_000.0, totals.remainingBalance, 0.01)

        // Status PENDING -> ACTIVE adds new principal
        val pendingToActiveDelta = SavingsLoanReconciliation.computeMemberLoanTakenDeltaOnEdit(
            oldStatus = "PENDING",
            oldPrincipal = 10_000.0,
            newStatus = "ACTIVE",
            newPrincipal = 12_000.0
        )
        assertEquals(12_000.0, pendingToActiveDelta, 0.01)

        // Status ACTIVE 10k -> ACTIVE 15k adds +5k
        val principalBumpDelta = SavingsLoanReconciliation.computeMemberLoanTakenDeltaOnEdit(
            oldStatus = "ACTIVE",
            oldPrincipal = 10_000.0,
            newStatus = "ACTIVE",
            newPrincipal = 15_000.0
        )
        assertEquals(5_000.0, principalBumpDelta, 0.01)

        // Status ACTIVE -> REJECTED subtracts old principal
        val activeToRejectedDelta = SavingsLoanReconciliation.computeMemberLoanTakenDeltaOnEdit(
            oldStatus = "ACTIVE",
            oldPrincipal = 10_000.0,
            newStatus = "REJECTED",
            newPrincipal = 10_000.0
        )
        assertEquals(-10_000.0, activeToRejectedDelta, 0.01)
    }

    @Test
    fun loanRepaymentGuardAndSafeCancelReduction_workAsExpected() {
        assertTrue(SavingsLoanReconciliation.hasLoanRepayments(repaymentCount = 1, paidAmount = 0.0))
        assertTrue(SavingsLoanReconciliation.hasLoanRepayments(repaymentCount = 0, paidAmount = 500.0))
        assertFalse(SavingsLoanReconciliation.hasLoanRepayments(repaymentCount = 0, paidAmount = 0.0))

        // Loan principal 10,000, paid 3,000 => unrecovered principal reduction is 7,000
        val reduction = SavingsLoanReconciliation.computeSafeCancelLoanTakenReduction(
            status = "ACTIVE",
            principalAmount = 10_000.0,
            paidAmount = 3_000.0
        )
        assertEquals(7_000.0, reduction, 0.01)
    }

    @Test
    fun auditDetails_staysWithinFirestore500CharLimit() {
        val longChanges = List(30) { "পরিবর্তন-$it: ১০,০০০ -> ১২,৫০০ টাকা" }
        val formatted = SavingsLoanReconciliation.formatAuditDetails("ঋণ সম্পাদনা", longChanges)
        assertTrue(formatted.length in 2..500)
        assertTrue(formatted.endsWith("..."))
    }
}
