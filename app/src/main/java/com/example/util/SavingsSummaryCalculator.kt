package com.example.util

import com.example.data.SavingsLoanReconciliation
import com.example.data.SavingsTransaction

data class SavingsLedgerSummary(
    val totalDeposits: Double = 0.0,
    val depositCount: Int = 0,
    val todayDeposits: Double = 0.0,
    val totalWithdrawals: Double = 0.0,
    val netSavings: Double = 0.0
)

/**
 * Computes deduplicated savings totals strictly from the transaction ledger so
 * Add / Edit / Delete / Reverse operations always produce exact, consistent summaries.
 */
object SavingsSummaryCalculator {

    fun deduplicateTransactions(transactions: List<SavingsTransaction>): List<SavingsTransaction> {
        if (transactions.isEmpty()) return emptyList()
        val result = ArrayList<SavingsTransaction>(transactions.size)
        val seenIds = HashSet<String>(transactions.size)
        val seenCodes = HashSet<String>(transactions.size)
        for (tx in transactions) {
            val cleanId = tx.id.trim()
            val cleanCode = tx.transactionCode.trim()
            if (cleanId.isNotEmpty() && !seenIds.add(cleanId)) continue
            if (cleanCode.isNotEmpty() && !seenCodes.add(cleanCode)) continue
            result.add(tx)
        }
        return result
    }

    fun memberKey(
        memberId: String,
        memberUserId: String,
        memberCode: String = ""
    ): String {
        val id = memberId.trim()
        if (id.isNotEmpty()) return "id:$id"
        val uid = memberUserId.trim()
        if (uid.isNotEmpty()) return "uid:$uid"
        val code = memberCode.trim()
        return if (code.isNotEmpty()) "code:$code" else ""
    }

    fun isSuccessfulTransaction(tx: SavingsTransaction): Boolean {
        val norm = tx.status.trim().uppercase()
        if (norm.isEmpty()) return true
        return norm !in EXCLUDED_STATUSES
    }

    private val EXCLUDED_STATUSES = setOf(
        "FAILED",
        "PENDING",
        "CANCELLED",
        "CANCELED",
        "REJECTED",
        "REVERSED",
        "VOID"
    )

    /**
     * Calculates each member's current overall net savings strictly from the deduplicated
     * successful transaction ledger, completely isolated per member so cards never mix balances.
     */
    fun calculatePerMemberNetTotals(
        transactions: List<SavingsTransaction>
    ): Map<String, Double> {
        val deduped = deduplicateTransactions(transactions)
        if (deduped.isEmpty()) return emptyMap()

        val rawNetByMember = LinkedHashMap<String, Double>()
        for (tx in deduped) {
            if (!isSuccessfulTransaction(tx)) continue
            val key = memberKey(tx.memberId, tx.memberUserId, tx.memberCode)
            if (key.isEmpty()) continue
            val delta = SavingsLoanReconciliation.signedSavingsEffect(tx.type, tx.amount)
            if (delta != 0.0) {
                rawNetByMember[key] = (rawNetByMember[key] ?: 0.0) + delta
            } else if (!rawNetByMember.containsKey(key)) {
                rawNetByMember[key] = 0.0
            }
        }
        return rawNetByMember.mapValues { (_, total) ->
            SavingsLoanReconciliation.round2(total.coerceAtLeast(0.0))
        }
    }

    fun resolveMemberNetTotal(
        tx: SavingsTransaction,
        perMemberTotals: Map<String, Double>
    ): Double {
        val key = memberKey(tx.memberId, tx.memberUserId, tx.memberCode)
        return if (key.isNotEmpty()) perMemberTotals[key] ?: 0.0 else 0.0
    }

    fun calculate(
        transactions: List<SavingsTransaction>,
        todayIso: String = BengaliFormatters.todayIsoDate()
    ): SavingsLedgerSummary {
        if (transactions.isEmpty()) return SavingsLedgerSummary()

        val deduplicated = deduplicateTransactions(transactions)
        val normalizedToday = todayIso.trim().take(10)
        var deposits = 0.0
        var depositCount = 0
        var todayDeposits = 0.0
        var withdrawals = 0.0

        deduplicated.forEach { tx ->
            if (!isSuccessfulTransaction(tx)) return@forEach
            val safeAmount = tx.amount.coerceAtLeast(0.0)
            when (tx.type.trim().uppercase()) {
                "DEPOSIT" -> {
                    deposits += safeAmount
                    depositCount += 1
                    val txDate = tx.depositDate.trim().take(10)
                    if (normalizedToday.isNotEmpty() && txDate == normalizedToday) {
                        todayDeposits += safeAmount
                    }
                }
                "WITHDRAWAL" -> {
                    withdrawals += safeAmount
                }
            }
        }

        val roundedDeposits = SavingsLoanReconciliation.round2(deposits)
        val roundedTodayDeposits = SavingsLoanReconciliation.round2(todayDeposits)
        val roundedWithdrawals = SavingsLoanReconciliation.round2(withdrawals)
        val net = SavingsLoanReconciliation.round2((roundedDeposits - roundedWithdrawals).coerceAtLeast(0.0))

        return SavingsLedgerSummary(
            totalDeposits = roundedDeposits,
            depositCount = depositCount,
            todayDeposits = roundedTodayDeposits,
            totalWithdrawals = roundedWithdrawals,
            netSavings = net
        )
    }
}
