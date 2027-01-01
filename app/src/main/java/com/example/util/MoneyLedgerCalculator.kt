package com.example.util

import com.example.data.*
import kotlin.math.abs
import kotlin.math.roundToLong

enum class LedgerNumberMode {
    BENGALI,
    ENGLISH
}

enum class LedgerCategoryFilter(val labelBn: String) {
    ALL("সব লেনদেন"),
    SAVINGS("সঞ্চয়"),
    LOAN("ঋণ"),
    REPAYMENT("কিস্তি"),
    OTHER("অন্যান্য")
}

enum class LedgerRowSource {
    SAVINGS,
    LOAN,
    REPAYMENT,
    ADJUSTMENT,
    FINE,
    CUSTOM_LEDGER
}

data class MoneyLedgerRow(
    val rowKey: String,
    val source: LedgerRowSource,
    val sourceDocId: String,
    val category: LedgerCategoryFilter,
    val typeBadgeBn: String,
    val dateIso: String,
    val sortEpochMillis: Long,
    val description: String,
    val referenceCode: String,
    val paymentMethod: String,
    val creditAmount: Double,
    val debitAmount: Double,
    val runningBalance: Double,
    val canEdit: Boolean,
    val canDelete: Boolean,
    val editHistory: List<String> = emptyList(),
    val savingsTx: SavingsTransaction? = null,
    val loanRecord: LoanRecord? = null,
    val repaymentRecord: LoanRepayment? = null,
    val customEntry: MemberLedgerEntry? = null
)

data class MoneyLedgerReport(
    val memberId: String,
    val openingBalance: Double,
    val totalCredit: Double,
    val totalDebit: Double,
    val closingBalance: Double,
    val allTimeCredit: Double,
    val allTimeDebit: Double,
    val allTimeNetBalance: Double,
    val rows: List<MoneyLedgerRow>,
    val availableYears: List<String>
)

object MoneyLedgerCalculator {

    private val bnMonths = arrayOf(
        "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
    )

    private val enMonthsShort = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    fun monthOptions(): List<Pair<String, String>> = listOf("" to "সব মাস") +
        (1..12).map { m -> m.toString().padStart(2, '0') to bnMonths[m - 1] }

    fun monthLabel(monthMm: String, mode: LedgerNumberMode): String {
        if (monthMm.isBlank()) return "সব মাস"
        val idx = (monthMm.toIntOrNull() ?: 1) - 1
        return if (mode == LedgerNumberMode.BENGALI) {
            bnMonths.getOrElse(idx) { monthMm }
        } else {
            enMonthsShort.getOrElse(idx) { monthMm }
        }
    }

    fun formatDigits(input: String, mode: LedgerNumberMode): String {
        return if (mode == LedgerNumberMode.BENGALI) {
            BengaliFormatters.toBengaliDigits(input)
        } else {
            input
        }
    }

    fun formatAmount(
        amount: Double,
        currencySymbol: String = "৳",
        mode: LedgerNumberMode = LedgerNumberMode.BENGALI
    ): String {
        val negative = amount < -0.004
        val absVal = abs(amount)
        val whole = absVal.roundToLong()
        val grouped = formatSouthAsianGrouping(whole)
        val sign = if (negative) "-" else ""
        val formattedNumber = formatDigits(grouped, mode)
        return "$sign$currencySymbol $formattedNumber"
    }

    fun formatDate(isoDate: String, mode: LedgerNumberMode): String {
        if (isoDate.isBlank()) return "—"
        val parts = isoDate.trim().split("-")
        if (parts.size == 3) {
            val year = parts[0]
            val monthIdx = (parts[1].toIntOrNull() ?: 1) - 1
            val day = parts[2].toIntOrNull() ?: 1
            return if (mode == LedgerNumberMode.BENGALI) {
                val monthName = bnMonths.getOrElse(monthIdx) { parts[1] }
                "${BengaliFormatters.toBengaliDigits(day.toString())} $monthName ${BengaliFormatters.toBengaliDigits(year)}"
            } else {
                val monthName = enMonthsShort.getOrElse(monthIdx) { parts[1] }
                "$day $monthName $year"
            }
        }
        return formatDigits(isoDate, mode)
    }

    fun formatCompactDate(isoDate: String, mode: LedgerNumberMode): String {
        if (isoDate.isBlank()) return "—"
        val parts = isoDate.trim().split("-")
        if (parts.size == 3) {
            val d = parts[2].padStart(2, '0')
            val m = parts[1].padStart(2, '0')
            val y = parts[0].takeLast(2)
            return formatDigits("$d/$m/$y", mode)
        }
        return formatDigits(isoDate, mode)
    }

    private fun formatSouthAsianGrouping(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val remaining = digits.dropLast(3)
        val sb = StringBuilder()
        var count = 0
        for (i in remaining.length - 1 downTo 0) {
            sb.append(remaining[i])
            count++
            if (count == 2 && i != 0) {
                sb.append(',')
                count = 0
            }
        }
        return sb.reverse().toString() + "," + lastThree
    }

    fun buildMemberLedger(
        memberId: String,
        savings: List<SavingsTransaction>,
        loans: List<LoanRecord>,
        repayments: List<LoanRepayment>,
        adjustments: List<FinancialAdjustmentRecord>,
        finePayments: List<FinePaymentRecord>,
        customEntries: List<MemberLedgerEntry>,
        selectedYear: String = "",
        selectedMonth: String = "",
        categoryFilter: LedgerCategoryFilter = LedgerCategoryFilter.ALL,
        newestFirst: Boolean = false
    ): MoneyLedgerReport {
        val rawRows = mutableListOf<MoneyLedgerRow>()

        // 1. Savings Transactions (DEPOSIT -> Credit, WITHDRAWAL -> Debit)
        savings.asSequence()
            .filter { it.memberId == memberId }
            .forEach { tx ->
                val isDeposit = !tx.type.equals("WITHDRAWAL", ignoreCase = true)
                val badge = if (isDeposit) "সঞ্চয় জমা" else "সঞ্চয় উত্তোলন"
                val desc = buildString {
                    append(badge)
                    if (tx.description.isNotBlank()) {
                        append(" — ")
                        append(tx.description.trim())
                    }
                    if (tx.paymentMethod.isNotBlank()) {
                        append(" (${BengaliFormatters.paymentMethodLabel(tx.paymentMethod)})")
                    }
                }
                rawRows += MoneyLedgerRow(
                    rowKey = "SAV_${tx.id.ifBlank { tx.transactionCode }}",
                    source = LedgerRowSource.SAVINGS,
                    sourceDocId = tx.id,
                    category = LedgerCategoryFilter.SAVINGS,
                    typeBadgeBn = badge,
                    dateIso = normalizeIsoDate(tx.depositDate, tx.createdAt?.toDate()?.time),
                    sortEpochMillis = tx.createdAt?.toDate()?.time ?: 0L,
                    description = desc,
                    referenceCode = tx.transactionCode,
                    paymentMethod = tx.paymentMethod,
                    creditAmount = if (isDeposit) tx.amount.coerceAtLeast(0.0) else 0.0,
                    debitAmount = if (!isDeposit) tx.amount.coerceAtLeast(0.0) else 0.0,
                    runningBalance = 0.0,
                    canEdit = tx.id.isNotBlank(),
                    canDelete = tx.id.isNotBlank(),
                    savingsTx = tx
                )
            }

        // 2. Disbursed / Active Loans (Disbursed loan out to member -> Debit / ঋণ গ্রহণ)
        loans.asSequence()
            .filter {
                it.memberId == memberId &&
                    it.status in listOf("APPROVED", "ACTIVE", "OVERDUE", "COMPLETED")
            }
            .forEach { loan ->
                val effectiveDate = loan.disbursementDate.ifBlank { loan.applicationDate }
                val desc = buildString {
                    append("ঋণ গ্রহণ")
                    if (loan.purpose.isNotBlank()) {
                        append(" — ")
                        append(loan.purpose.trim())
                    }
                    append(" [${BengaliFormatters.loanStatusLabel(loan.status)}]")
                }
                rawRows += MoneyLedgerRow(
                    rowKey = "LOAN_${loan.id.ifBlank { loan.loanCode }}",
                    source = LedgerRowSource.LOAN,
                    sourceDocId = loan.id,
                    category = LedgerCategoryFilter.LOAN,
                    typeBadgeBn = "ঋণ",
                    dateIso = normalizeIsoDate(effectiveDate, loan.createdAt?.toDate()?.time),
                    sortEpochMillis = loan.createdAt?.toDate()?.time ?: 0L,
                    description = desc,
                    referenceCode = loan.loanCode,
                    paymentMethod = loan.disbursementMethod.ifBlank { "CASH" },
                    creditAmount = 0.0,
                    debitAmount = loan.principalAmount.coerceAtLeast(0.0),
                    runningBalance = 0.0,
                    canEdit = loan.id.isNotBlank(),
                    canDelete = loan.id.isNotBlank(),
                    loanRecord = loan
                )
            }

        // 3. Loan Repayments (Installment paid by member -> Credit / কিস্তি জমা)
        repayments.asSequence()
            .filter { it.memberId == memberId }
            .forEach { rep ->
                val desc = buildString {
                    append("ঋণের কিস্তি পরিশোধ")
                    if (rep.remarks.isNotBlank()) {
                        append(" — ")
                        append(rep.remarks.trim())
                    }
                    if (rep.paymentMethod.isNotBlank()) {
                        append(" (${BengaliFormatters.paymentMethodLabel(rep.paymentMethod)})")
                    }
                }
                rawRows += MoneyLedgerRow(
                    rowKey = "REP_${rep.id.ifBlank { rep.repaymentCode }}",
                    source = LedgerRowSource.REPAYMENT,
                    sourceDocId = rep.id,
                    category = LedgerCategoryFilter.REPAYMENT,
                    typeBadgeBn = "কিস্তি",
                    dateIso = normalizeIsoDate(rep.paymentDate, rep.createdAt?.toDate()?.time),
                    sortEpochMillis = rep.createdAt?.toDate()?.time ?: 0L,
                    description = desc,
                    referenceCode = rep.repaymentCode,
                    paymentMethod = rep.paymentMethod,
                    creditAmount = rep.amount.coerceAtLeast(0.0),
                    debitAmount = 0.0,
                    runningBalance = 0.0,
                    canEdit = rep.id.isNotBlank(),
                    canDelete = rep.id.isNotBlank(),
                    repaymentRecord = rep
                )
            }

        // 4. Financial Adjustments (audited increase/decrease)
        adjustments.asSequence()
            .filter { it.memberId == memberId }
            .forEach { adj ->
                val isIncrease = !adj.direction.equals("DECREASE", ignoreCase = true)
                val cat = when (adj.targetBucket) {
                    "LOAN_TAKEN" -> LedgerCategoryFilter.LOAN
                    "LOAN_REPAID" -> LedgerCategoryFilter.REPAYMENT
                    "SAVINGS" -> LedgerCategoryFilter.SAVINGS
                    else -> LedgerCategoryFilter.OTHER
                }
                val badge = "হিসাব সমন্বয় (${BengaliFormatters.adjustmentBucketLabel(adj.targetBucket)})"
                val desc = buildString {
                    append(badge)
                    if (adj.reason.isNotBlank()) {
                        append(" — ")
                        append(adj.reason.trim())
                    }
                }
                rawRows += MoneyLedgerRow(
                    rowKey = "ADJ_${adj.id.ifBlank { adj.adjustmentCode }}",
                    source = LedgerRowSource.ADJUSTMENT,
                    sourceDocId = adj.id,
                    category = cat,
                    typeBadgeBn = "সমন্বয়",
                    dateIso = normalizeIsoDate(adj.adjustedDate, adj.createdAt?.toDate()?.time),
                    sortEpochMillis = adj.createdAt?.toDate()?.time ?: 0L,
                    description = desc,
                    referenceCode = adj.adjustmentCode,
                    paymentMethod = "SYSTEM",
                    creditAmount = if (isIncrease) adj.amount.coerceAtLeast(0.0) else 0.0,
                    debitAmount = if (!isIncrease) adj.amount.coerceAtLeast(0.0) else 0.0,
                    runningBalance = 0.0,
                    canEdit = false,
                    canDelete = false
                )
            }

        // 5. Fine Payments (Other credit paid by member)
        finePayments.asSequence()
            .filter { it.memberId == memberId }
            .forEach { fine ->
                val desc = buildString {
                    append("জরিমানা পরিশোধ")
                    if (fine.reason.isNotBlank()) {
                        append(" — ")
                        append(fine.reason.trim())
                    } else if (fine.remarks.isNotBlank()) {
                        append(" — ")
                        append(fine.remarks.trim())
                    }
                }
                rawRows += MoneyLedgerRow(
                    rowKey = "FINE_${fine.id.ifBlank { fine.fineCode }}",
                    source = LedgerRowSource.FINE,
                    sourceDocId = fine.id,
                    category = LedgerCategoryFilter.OTHER,
                    typeBadgeBn = "জরিমানা",
                    dateIso = normalizeIsoDate(fine.paymentDate, fine.createdAt?.toDate()?.time),
                    sortEpochMillis = fine.createdAt?.toDate()?.time ?: 0L,
                    description = desc,
                    referenceCode = fine.fineCode,
                    paymentMethod = fine.paymentMethod,
                    creditAmount = fine.amount.coerceAtLeast(0.0),
                    debitAmount = 0.0,
                    runningBalance = 0.0,
                    canEdit = false,
                    canDelete = false
                )
            }

        // 6. Custom Member Ledger Entries (member_ledger_entries)
        customEntries.asSequence()
            .filter { it.memberId == memberId }
            .forEach { entry ->
                val isCredit = !entry.direction.equals("DEBIT", ignoreCase = true)
                val cat = when (entry.entryKind) {
                    "SAVINGS", "DEPOSIT", "WITHDRAWAL" -> LedgerCategoryFilter.SAVINGS
                    "LOAN" -> LedgerCategoryFilter.LOAN
                    "INSTALLMENT" -> LedgerCategoryFilter.REPAYMENT
                    else -> LedgerCategoryFilter.OTHER
                }
                val badge = when (entry.entryKind) {
                    "DEPOSIT" -> "জমা (খাতা)"
                    "WITHDRAWAL" -> "উত্তোলন (খাতা)"
                    "INSTALLMENT" -> "কিস্তি (খাতা)"
                    "LOAN" -> "ঋণ (খাতা)"
                    else -> if (isCredit) "অন্যান্য জমা" else "অন্যান্য উত্তোলন"
                }
                val desc = buildString {
                    append(entry.description.trim().ifBlank { badge })
                    if (entry.paymentMethod.isNotBlank()) {
                        append(" (${BengaliFormatters.paymentMethodLabel(entry.paymentMethod)})")
                    }
                }
                rawRows += MoneyLedgerRow(
                    rowKey = "CUS_${entry.id.ifBlank { entry.entryCode }}",
                    source = LedgerRowSource.CUSTOM_LEDGER,
                    sourceDocId = entry.id,
                    category = cat,
                    typeBadgeBn = badge,
                    dateIso = normalizeIsoDate(entry.entryDate, entry.createdAt?.toDate()?.time),
                    sortEpochMillis = entry.createdAt?.toDate()?.time ?: 0L,
                    description = desc,
                    referenceCode = entry.entryCode,
                    paymentMethod = entry.paymentMethod,
                    creditAmount = if (isCredit) entry.amount.coerceAtLeast(0.0) else 0.0,
                    debitAmount = if (!isCredit) entry.amount.coerceAtLeast(0.0) else 0.0,
                    runningBalance = 0.0,
                    canEdit = entry.id.isNotBlank(),
                    canDelete = entry.id.isNotBlank(),
                    editHistory = entry.editHistory,
                    customEntry = entry
                )
            }

        // Sort chronologically ascending (oldest -> newest) for true cashbook running balance
        val chronologicalAll = rawRows.sortedWith(
            compareBy<MoneyLedgerRow> { it.dateIso.ifBlank { "9999-99-99" } }
                .thenBy { it.sortEpochMillis }
                .thenBy { it.rowKey }
        )

        val years = chronologicalAll
            .mapNotNull { it.dateIso.take(4).takeIf { y -> y.length == 4 && y.all(Char::isDigit) } }
            .distinct()
            .sortedDescending()

        val allTimeCredit = round2(chronologicalAll.sumOf { it.creditAmount })
        val allTimeDebit = round2(chronologicalAll.sumOf { it.debitAmount })
        val allTimeNet = round2(allTimeCredit - allTimeDebit)

        // Apply category filter first, or compute running balance across the selected category/period:
        val categoryFiltered = if (categoryFilter == LedgerCategoryFilter.ALL) {
            chronologicalAll
        } else {
            chronologicalAll.filter { it.category == categoryFilter }
        }

        val cleanYear = selectedYear.trim()
        val cleanMonth = selectedMonth.trim().padStart(2, '0').takeIf { selectedMonth.isNotBlank() }.orEmpty()

        val openingRows = mutableListOf<MoneyLedgerRow>()
        val periodRows = mutableListOf<MoneyLedgerRow>()

        categoryFiltered.forEach { row ->
            val y = row.dateIso.take(4)
            val m = if (row.dateIso.length >= 7) row.dateIso.substring(5, 7) else ""
            val inSelectedPeriod = when {
                cleanYear.isNotBlank() && cleanMonth.isNotBlank() -> y == cleanYear && m == cleanMonth
                cleanYear.isNotBlank() -> y == cleanYear
                cleanMonth.isNotBlank() -> m == cleanMonth
                else -> true
            }
            if (inSelectedPeriod) {
                periodRows += row
            } else {
                val isBeforeSelected = when {
                    cleanYear.isNotBlank() && cleanMonth.isNotBlank() ->
                        row.dateIso.take(7) < "$cleanYear-$cleanMonth"
                    cleanYear.isNotBlank() -> y < cleanYear
                    else -> false
                }
                if (isBeforeSelected) {
                    openingRows += row
                }
            }
        }

        val openingBalance = if (cleanYear.isBlank() && cleanMonth.isBlank()) {
            0.0
        } else {
            round2(openingRows.sumOf { it.creditAmount - it.debitAmount })
        }

        var running = openingBalance
        val withBalances = periodRows.map { row ->
            running = round2(running + row.creditAmount - row.debitAmount)
            row.copy(runningBalance = running)
        }

        val periodCredit = round2(withBalances.sumOf { it.creditAmount })
        val periodDebit = round2(withBalances.sumOf { it.debitAmount })
        val closingBalance = round2(openingBalance + periodCredit - periodDebit)

        val orderedRows = if (newestFirst) withBalances.asReversed() else withBalances

        return MoneyLedgerReport(
            memberId = memberId,
            openingBalance = openingBalance,
            totalCredit = periodCredit,
            totalDebit = periodDebit,
            closingBalance = closingBalance,
            allTimeCredit = allTimeCredit,
            allTimeDebit = allTimeDebit,
            allTimeNetBalance = allTimeNet,
            rows = orderedRows,
            availableYears = years
        )
    }

    private fun normalizeIsoDate(rawDate: String, fallbackMillis: Long?): String {
        val clean = rawDate.trim().take(10)
        if (clean.length == 10 && clean[4] == '-' && clean[7] == '-') return clean
        if (fallbackMillis != null && fallbackMillis > 0L) {
            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            return sdf.format(java.util.Date(fallbackMillis))
        }
        return clean
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToLong() / 100.0
}
