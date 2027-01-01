package com.example.payment

import com.example.data.LoanRecord
import com.example.data.Member
import com.example.data.MemberPayableBreakdown
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * Pure Kotlin deterministic payable breakdown calculator matching backend Cloud Function rules.
 *
 * - Never counts accumulated member savings (totalSavings) as a payable due.
 * - Loan installment prioritizes OVERDUE > ACTIVE > APPROVED with remainingBalance > 0.
 * - Special override deterministically allocates across fine -> loan -> savings.
 */
object PayableCalculator {

    private val loanPriority = mapOf(
        "OVERDUE" to 0,
        "ACTIVE" to 1,
        "APPROVED" to 2
    )

    fun round2(value: Double): Double {
        if (value.isNaN() || value.isInfinite()) return 0.0
        return (value * 100.0).roundToLong() / 100.0
    }

    fun calculate(member: Member?, loans: List<LoanRecord>): MemberPayableBreakdown {
        if (member == null) return MemberPayableBreakdown()

        val configuredSavingsDue = round2(member.scheduledSavingsDue.coerceAtLeast(0.0))
        val configuredFineDue = round2(member.pendingFineAmount.coerceAtLeast(0.0))
        val fineReason = member.fineReason.trim().take(200)

        val memberLoans = loans.filter { loan ->
            val matchesMember = (member.id.isNotBlank() && loan.memberId == member.id) ||
                (member.userId.isNotBlank() && loan.memberUserId == member.userId)
            matchesMember
        }

        val eligible = memberLoans.mapNotNull { loan ->
            val rank = loanPriority[loan.status.trim().uppercase()] ?: return@mapNotNull null
            val remaining = round2(
                if (loan.remainingBalance > 0.0) loan.remainingBalance
                else (loan.totalPayable - loan.paidAmount).coerceAtLeast(0.0)
            )
            if (remaining <= 0.01) return@mapNotNull null
            Triple(rank, remaining, loan)
        }.sortedWith(compareBy<Triple<Int, Double, LoanRecord>> { it.first }
            .thenBy { it.third.loanCode.ifBlank { it.third.id } })

        val primary = eligible.firstOrNull()
        val primaryLoan = primary?.third
        val primaryRemaining = primary?.second ?: 0.0
        val rawMonthly = round2((primaryLoan?.monthlyInstallment ?: 0.0).coerceAtLeast(0.0))
        val configuredLoanDue = if (primaryLoan != null) {
            round2(min(if (rawMonthly > 0.0) rawMonthly else primaryRemaining, primaryRemaining))
        } else {
            0.0
        }

        val specialEnabled = member.specialPayableEnabled
        val specialAmount = round2(member.specialPayableAmount.coerceAtLeast(0.0))

        val savingsDue: Double
        val loanDue: Double
        val fineDue: Double
        val totalPayable: Double

        if (specialEnabled) {
            totalPayable = specialAmount
            fineDue = round2(min(totalPayable, configuredFineDue))
            val afterFine = round2((totalPayable - fineDue).coerceAtLeast(0.0))
            loanDue = round2(min(afterFine, configuredLoanDue))
            savingsDue = round2((totalPayable - fineDue - loanDue).coerceAtLeast(0.0))
        } else {
            savingsDue = configuredSavingsDue
            loanDue = configuredLoanDue
            fineDue = configuredFineDue
            totalPayable = round2(savingsDue + loanDue + fineDue)
        }

        return MemberPayableBreakdown(
            savingsDue = savingsDue,
            configuredSavingsDue = configuredSavingsDue,
            loanDue = loanDue,
            configuredLoanDue = configuredLoanDue,
            fineDue = fineDue,
            configuredFineDue = configuredFineDue,
            fineReason = fineReason,
            specialPayableEnabled = specialEnabled,
            specialPayableAmount = specialAmount,
            totalPayable = totalPayable,
            hasPayableDue = totalPayable > 0.0,
            targetLoanId = if (loanDue > 0.0 && primaryLoan != null) primaryLoan.id else "",
            targetLoanCode = if (loanDue > 0.0 && primaryLoan != null) primaryLoan.loanCode else "",
            targetLoanRemaining = primaryRemaining
        )
    }
}
