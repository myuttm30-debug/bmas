package com.example.data

import kotlin.math.abs
import kotlin.math.roundToLong

data class LoanComputedTotals(
    val totalPayable: Double,
    val monthlyInstallment: Double,
    val remainingBalance: Double
)

object SavingsLoanReconciliation {

    fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    fun isOnlineMfsBackedSavings(transactionCode: String, paymentRecordId: String): Boolean {
        return paymentRecordId.trim().isNotBlank() ||
            transactionCode.trim().startsWith("PAY-", ignoreCase = true)
    }

    fun signedSavingsEffect(type: String, amount: Double): Double {
        val safeAmount = amount.coerceAtLeast(0.0)
        return when (type.trim().uppercase()) {
            "DEPOSIT" -> safeAmount
            "WITHDRAWAL" -> -safeAmount
            else -> 0.0
        }
    }

    fun computeSameMemberSavingsBalanceAfterEdit(
        currentSavings: Double,
        oldType: String,
        oldAmount: Double,
        newType: String,
        newAmount: Double
    ): Double {
        val oldEffect = signedSavingsEffect(oldType, oldAmount)
        val newEffect = signedSavingsEffect(newType, newAmount)
        return round2(currentSavings - oldEffect + newEffect)
    }

    fun computeReassignedSavingsBalances(
        oldMemberSavings: Double,
        newMemberSavings: Double,
        oldType: String,
        oldAmount: Double,
        newType: String,
        newAmount: Double
    ): Pair<Double, Double> {
        val oldEffect = signedSavingsEffect(oldType, oldAmount)
        val newEffect = signedSavingsEffect(newType, newAmount)
        val updatedOldMemberSavings = round2(oldMemberSavings - oldEffect)
        val updatedNewMemberSavings = round2(newMemberSavings + newEffect)
        return updatedOldMemberSavings to updatedNewMemberSavings
    }

    fun computeSavingsBalanceAfterDelete(
        currentSavings: Double,
        type: String,
        amount: Double
    ): Double {
        val effect = signedSavingsEffect(type, amount)
        return round2(currentSavings - effect)
    }

    fun computeLoanTotals(
        principalAmount: Double,
        interestRate: Double,
        durationMonths: Int,
        customMonthlyInstallment: Double?,
        paidAmount: Double
    ): LoanComputedTotals {
        val safeMonths = durationMonths.coerceAtLeast(1)
        val totalPayable = round2(principalAmount * (1.0 + interestRate / 100.0))
        val monthly = customMonthlyInstallment
            ?.takeIf { it >= 0.0 }
            ?.let(::round2)
            ?: round2(totalPayable / safeMonths)
        val remaining = round2((totalPayable - paidAmount.coerceAtLeast(0.0)).coerceAtLeast(0.0))
        return LoanComputedTotals(
            totalPayable = totalPayable,
            monthlyInstallment = monthly,
            remainingBalance = remaining
        )
    }

    fun isLoanDisbursedForMemberTotal(status: String): Boolean {
        return status.trim().uppercase() in setOf("ACTIVE", "OVERDUE", "COMPLETED")
    }

    fun computeMemberLoanTakenDeltaOnEdit(
        oldStatus: String,
        oldPrincipal: Double,
        newStatus: String,
        newPrincipal: Double
    ): Double {
        val oldCounted = if (isLoanDisbursedForMemberTotal(oldStatus)) oldPrincipal.coerceAtLeast(0.0) else 0.0
        val newCounted = if (isLoanDisbursedForMemberTotal(newStatus)) newPrincipal.coerceAtLeast(0.0) else 0.0
        return round2(newCounted - oldCounted)
    }

    fun hasLoanRepayments(repaymentCount: Int, paidAmount: Double): Boolean {
        return repaymentCount > 0 || paidAmount > 0.009
    }

    fun computeSafeCancelLoanTakenReduction(
        status: String,
        principalAmount: Double,
        paidAmount: Double
    ): Double {
        if (!isLoanDisbursedForMemberTotal(status)) return 0.0
        return round2((principalAmount - paidAmount.coerceAtLeast(0.0)).coerceAtLeast(0.0))
    }

    fun isValidDocIdSegment(id: String): Boolean {
        return id.isNotBlank() && id.length <= 128 && id.matches(Regex("^[a-zA-Z0-9_\\-]+$"))
    }

    fun amountsEqual(a: Double, b: Double): Boolean = abs(a - b) <= 0.009

    fun formatAuditDetails(
        prefix: String,
        changes: List<String>,
        maxLength: Int = 500
    ): String {
        val body = if (changes.isEmpty()) prefix else "$prefix | ${changes.joinToString("; ")}"
        return if (body.length <= maxLength) body else body.take((maxLength - 3).coerceAtLeast(2)) + "..."
    }
}
