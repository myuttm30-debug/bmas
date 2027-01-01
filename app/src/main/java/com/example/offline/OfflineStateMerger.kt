package com.example.offline

import com.example.data.*
import com.google.firebase.Timestamp
import java.util.Date

data class OfflineBaseSnapshot(
    val settings: SocietySettings = SocietySettings(),
    val members: List<Member> = emptyList(),
    val savings: List<SavingsTransaction> = emptyList(),
    val loans: List<LoanRecord> = emptyList(),
    val repayments: List<LoanRepayment> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val fdrAccounts: List<FdrAccount> = emptyList(),
    val areas: List<AreaRecord> = emptyList(),
    val committeeMembers: List<CommitteeMemberRecord> = emptyList(),
    val products: List<SocietyProductRecord> = emptyList(),
    val welfareTransactions: List<WelfareTransaction> = emptyList(),
    val bankAccounts: List<BankAccountRecord> = emptyList(),
    val bankTransactions: List<BankTransactionRecord> = emptyList(),
    val staffSalaries: List<StaffSalaryRecord> = emptyList(),
    val financialAdjustments: List<FinancialAdjustmentRecord> = emptyList()
)

data class MergedOfflineResult(
    val snapshot: OfflineBaseSnapshot,
    val pendingEntityIds: Set<String>,
    val pendingOperationsCount: Int,
    val hasPendingFinancialBalance: Boolean
)

/**
 * Pure Kotlin state merger that deterministically overlays FIFO Room pending operations
 * onto server/cached snapshots so the UI stays 100% reactive offline without double counting
 * or losing state across app restarts.
 */
object OfflineStateMerger {

    fun merge(
        base: OfflineBaseSnapshot,
        pendingOperations: List<PendingOperationEntity>
    ): MergedOfflineResult {
        val activeOps = pendingOperations.sortedBy { it.createdAtMillis }
        if (activeOps.isEmpty()) {
            return MergedOfflineResult(
                snapshot = base,
                pendingEntityIds = emptySet(),
                pendingOperationsCount = 0,
                hasPendingFinancialBalance = false
            )
        }

        val membersMap = linkedMapOf<String, Member>().apply { base.members.forEach { put(it.id, it) } }
        val savingsMap = linkedMapOf<String, SavingsTransaction>().apply { base.savings.forEach { put(it.id, it) } }
        val loansMap = linkedMapOf<String, LoanRecord>().apply { base.loans.forEach { put(it.id, it) } }
        val repaymentsMap = linkedMapOf<String, LoanRepayment>().apply { base.repayments.forEach { put(it.id, it) } }
        val expensesMap = linkedMapOf<String, Expense>().apply { base.expenses.forEach { put(it.id, it) } }
        val areasMap = linkedMapOf<String, AreaRecord>().apply { base.areas.forEach { put(it.id, it) } }
        val committeeMap = linkedMapOf<String, CommitteeMemberRecord>().apply { base.committeeMembers.forEach { put(it.id, it) } }
        val productsMap = linkedMapOf<String, SocietyProductRecord>().apply { base.products.forEach { put(it.id, it) } }
        val welfareMap = linkedMapOf<String, WelfareTransaction>().apply { base.welfareTransactions.forEach { put(it.id, it) } }
        val bankAccMap = linkedMapOf<String, BankAccountRecord>().apply { base.bankAccounts.forEach { put(it.id, it) } }
        val bankTxMap = linkedMapOf<String, BankTransactionRecord>().apply { base.bankTransactions.forEach { put(it.id, it) } }
        val salariesMap = linkedMapOf<String, StaffSalaryRecord>().apply { base.staffSalaries.forEach { put(it.id, it) } }
        val adjustmentsMap = linkedMapOf<String, FinancialAdjustmentRecord>().apply { base.financialAdjustments.forEach { put(it.id, it) } }
        var mergedSettings = base.settings

        val pendingIds = linkedSetOf<String>()
        var hasFinancialPending = false

        for (op in activeOps) {
            if (op.entityId.isNotBlank()) pendingIds.add(op.entityId)
            val fields = SimpleJsonParser.parseObject(op.payloadJson)
            val ts = Timestamp(Date(op.createdAtMillis))

            when (op.entityType) {
                OfflineEntityTypes.MEMBER -> {
                    when (op.operationType) {
                        OfflineOpTypes.CREATE -> {
                            val initDeposit = fields.dbl("initialDeposit")
                            val admissionFee = fields.dbl("admissionFee")
                            val m = Member(
                                id = op.entityId,
                                userId = fields.str("userId"),
                                memberCode = fields.str("memberCode", op.entityId),
                                name = fields.str("name"),
                                nameEn = fields.str("nameEn"),
                                username = fields.str("username"),
                                email = fields.str("email"),
                                normalizedEmail = fields.str("normalizedEmail"),
                                phone = fields.str("phone"),
                                normalizedPhone = fields.str("normalizedPhone"),
                                address = fields.str("address"),
                                presentAddress = fields.str("presentAddress"),
                                permanentAddress = fields.str("permanentAddress"),
                                fatherName = fields.str("fatherName"),
                                motherName = fields.str("motherName"),
                                dateOfBirth = fields.str("dateOfBirth"),
                                gender = fields.str("gender"),
                                bloodGroup = fields.str("bloodGroup"),
                                occupation = fields.str("occupation"),
                                nidNumber = fields.str("nidNumber"),
                                areaId = fields.str("areaId"),
                                areaName = fields.str("areaName"),
                                accountNumber = fields.str("accountNumber"),
                                admissionFee = admissionFee,
                                initialDeposit = initDeposit,
                                notes = fields.str("notes"),
                                role = "MEMBER",
                                status = fields.str("status", "ACTIVE"),
                                joiningDate = fields.str("joiningDate"),
                                totalSavings = initDeposit,
                                photoUrl = fields.str("photoUrl").takeIf { it.isNotBlank() },
                                preCreated = fields.bln("preCreated", true),
                                accountLinked = fields.bln("accountLinked", false),
                                loginEnabled = fields.bln("loginEnabled", true),
                                membershipValidityType = fields.str("membershipValidityType"),
                                membershipDurationValue = fields.lng("membershipDurationValue").toInt(),
                                membershipStartDate = fields.str("membershipStartDate"),
                                membershipExpiryDate = fields.str("membershipExpiryDate"),
                                membershipRenewedCount = fields.lng("membershipRenewedCount").toInt(),
                                membershipLastRenewedAt = fields.str("membershipLastRenewedAt"),
                                membershipHistory = fields.parseHistoryList("membershipHistory"),
                                clientMutationId = op.transactionId,
                                createdAt = ts,
                                updatedAt = ts
                            )
                            if (!membersMap.containsKey(op.entityId)) {
                                membersMap[op.entityId] = m
                                if (initDeposit > 0.0) {
                                    hasFinancialPending = true
                                    val savId = "${op.transactionId}_init"
                                    savingsMap[savId] = SavingsTransaction(
                                        id = savId,
                                        transactionCode = savId.take(24),
                                        memberId = op.entityId,
                                        memberUserId = m.userId,
                                        memberName = m.name,
                                        memberCode = m.memberCode,
                                        type = "DEPOSIT",
                                        amount = initDeposit,
                                        paymentMethod = "CASH",
                                        depositDate = m.joiningDate,
                                        description = "প্রারম্ভিক জমা",
                                        clientMutationId = op.transactionId,
                                        createdAt = ts,
                                        updatedAt = ts
                                    )
                                }
                                if (admissionFee > 0.0) {
                                    hasFinancialPending = true
                                    val feeId = "${op.transactionId}_fee"
                                    expensesMap[feeId] = Expense(
                                        id = feeId,
                                        expenseCode = feeId.take(24),
                                        category = "ADMISSION_FEE",
                                        entryType = "INCOME",
                                        source = "ভর্তি ফি - ${m.name}",
                                        amount = admissionFee,
                                        expenseDate = m.joiningDate,
                                        description = "নতুন সদস্য ভর্তি ফি (${m.memberCode})",
                                        clientMutationId = op.transactionId,
                                        createdAt = ts,
                                        updatedAt = ts
                                    )
                                }
                            }
                        }
                        OfflineOpTypes.UPDATE -> {
                            val existing = membersMap[op.entityId]
                            if (existing != null) {
                                membersMap[op.entityId] = applyMemberFieldOverlay(existing, fields, ts)
                            }
                        }
                        OfflineOpTypes.DELETE -> {
                            membersMap.remove(op.entityId)
                        }
                    }
                }

                OfflineEntityTypes.SAVINGS -> {
                    if (op.operationType == OfflineOpTypes.CREATE && !savingsMap.containsKey(op.entityId)) {
                        hasFinancialPending = true
                        val memberId = fields.str("memberId")
                        val amount = fields.dbl("amount")
                        val type = fields.str("type", "DEPOSIT")
                        if (memberId.isNotBlank()) pendingIds.add(memberId)
                        val tx = SavingsTransaction(
                            id = op.entityId,
                            transactionCode = fields.str("transactionCode", op.entityId),
                            memberId = memberId,
                            memberUserId = fields.str("memberUserId"),
                            memberName = fields.str("memberName"),
                            memberCode = fields.str("memberCode"),
                            type = type,
                            amount = amount,
                            paymentMethod = fields.str("paymentMethod", "CASH"),
                            depositDate = fields.str("depositDate"),
                            description = fields.str("description"),
                            receiptNumber = fields.str("receiptNumber"),
                            paymentRecordId = fields.str("paymentRecordId"),
                            clientMutationId = op.transactionId,
                            savingsType = fields.str("savingsType"),
                            durationCount = fields.lng("durationCount").toInt(),
                            durationUnit = fields.str("durationUnit"),
                            startDate = fields.str("startDate"),
                            endDate = fields.str("endDate"),
                            createdAt = ts,
                            updatedAt = ts
                        )
                        savingsMap[op.entityId] = tx
                        membersMap[memberId]?.let { m ->
                            val newSav = if (type == "WITHDRAWAL") {
                                (m.totalSavings - amount).coerceAtLeast(0.0)
                            } else {
                                m.totalSavings + amount
                            }
                            membersMap[memberId] = m.copy(totalSavings = newSav, updatedAt = ts)
                        }
                    }
                }

                OfflineEntityTypes.LOAN -> {
                    when (op.operationType) {
                        OfflineOpTypes.CREATE -> if (!loansMap.containsKey(op.entityId)) {
                            hasFinancialPending = true
                            val memberId = fields.str("memberId")
                            val principal = fields.dbl("principalAmount")
                            val totalPayable = fields.dbl("totalPayable", principal)
                            val status = fields.str("initialStatus", fields.str("status", "ACTIVE"))
                            if (memberId.isNotBlank()) pendingIds.add(memberId)
                            loansMap[op.entityId] = LoanRecord(
                                id = op.entityId,
                                loanCode = fields.str("loanCode", op.entityId),
                                memberId = memberId,
                                memberUserId = fields.str("memberUserId"),
                                memberName = fields.str("memberName"),
                                memberCode = fields.str("memberCode"),
                                principalAmount = principal,
                                interestRate = fields.dbl("interestRate", 5.0),
                                durationMonths = fields.lng("durationMonths", 12L),
                                monthlyInstallment = fields.dbl("monthlyInstallment"),
                                totalPayable = totalPayable,
                                paidAmount = 0.0,
                                remainingBalance = totalPayable,
                                purpose = fields.str("purpose"),
                                remarks = fields.str("remarks"),
                                status = status,
                                applicationDate = fields.str("applicationDate"),
                                policyNumber = fields.str("policyNumber"),
                                disbursementMethod = fields.str("disbursementMethod", "CASH"),
                                disbursementReference = fields.str("disbursementReference"),
                                disbursementDate = fields.str("disbursementDate"),
                                endDate = fields.str("endDate"),
                                disbursementRemarks = fields.str("disbursementRemarks"),
                                clientMutationId = op.transactionId,
                                createdAt = ts,
                                updatedAt = ts
                            )
                            if (status == "ACTIVE") {
                                membersMap[memberId]?.let { m ->
                                    membersMap[memberId] = m.copy(
                                        totalLoanTaken = m.totalLoanTaken + principal,
                                        updatedAt = ts
                                    )
                                }
                            }
                        }
                        OfflineOpTypes.UPDATE_STATUS -> {
                            hasFinancialPending = true
                            val existing = loansMap[op.entityId]
                            val newStatus = fields.str("newStatus")
                            val remarks = fields.str("remarks")
                            if (existing != null && newStatus.isNotBlank()) {
                                val wasDisbursed = existing.status in listOf("ACTIVE", "OVERDUE", "COMPLETED")
                                val willBeDisbursed = newStatus in listOf("ACTIVE", "OVERDUE", "COMPLETED")
                                if (!wasDisbursed && willBeDisbursed) {
                                    membersMap[existing.memberId]?.let { m ->
                                        membersMap[existing.memberId] = m.copy(
                                            totalLoanTaken = m.totalLoanTaken + existing.principalAmount,
                                            updatedAt = ts
                                        )
                                    }
                                    pendingIds.add(existing.memberId)
                                }
                                loansMap[op.entityId] = existing.copy(
                                    status = newStatus,
                                    remarks = remarks.ifBlank { existing.remarks },
                                    policyNumber = fields.str("policyNumber").ifBlank { existing.policyNumber },
                                    disbursementMethod = fields.str("disbursementMethod").ifBlank { existing.disbursementMethod },
                                    disbursementReference = fields.str("disbursementReference").ifBlank { existing.disbursementReference },
                                    disbursementDate = fields.str("disbursementDate").ifBlank { existing.disbursementDate },
                                    endDate = fields.str("endDate").ifBlank { existing.endDate },
                                    disbursementRemarks = fields.str("disbursementRemarks").ifBlank { existing.disbursementRemarks },
                                    updatedAt = ts
                                )
                            }
                        }
                    }
                }

                OfflineEntityTypes.REPAYMENT -> {
                    if (op.operationType == OfflineOpTypes.CREATE && !repaymentsMap.containsKey(op.entityId)) {
                        hasFinancialPending = true
                        val loanId = fields.str("loanId")
                        val memberId = fields.str("memberId")
                        val amount = fields.dbl("amount")
                        if (loanId.isNotBlank()) pendingIds.add(loanId)
                        if (memberId.isNotBlank()) pendingIds.add(memberId)
                        repaymentsMap[op.entityId] = LoanRepayment(
                            id = op.entityId,
                            repaymentCode = fields.str("repaymentCode", op.entityId),
                            loanId = loanId,
                            memberId = memberId,
                            memberUserId = fields.str("memberUserId"),
                            memberName = fields.str("memberName"),
                            amount = amount,
                            paymentMethod = fields.str("paymentMethod", "CASH"),
                            paymentDate = fields.str("paymentDate"),
                            remarks = fields.str("remarks"),
                            receiptNumber = fields.str("receiptNumber"),
                            policyNumber = fields.str("policyNumber"),
                            clientMutationId = op.transactionId,
                            createdAt = ts
                        )
                        loansMap[loanId]?.let { l ->
                            val newPaid = (l.paidAmount + amount).coerceAtMost(l.totalPayable)
                            val newRem = (l.totalPayable - newPaid).coerceAtLeast(0.0)
                            val newStatus = if (newRem <= 0.5) "COMPLETED" else "ACTIVE"
                            loansMap[loanId] = l.copy(
                                paidAmount = newPaid,
                                remainingBalance = newRem,
                                status = newStatus,
                                updatedAt = ts
                            )
                        }
                        membersMap[memberId]?.let { m ->
                            membersMap[memberId] = m.copy(
                                totalLoanRepaid = m.totalLoanRepaid + amount,
                                updatedAt = ts
                            )
                        }
                    }
                }

                OfflineEntityTypes.EXPENSE -> {
                    when (op.operationType) {
                        OfflineOpTypes.CREATE -> if (!expensesMap.containsKey(op.entityId)) {
                            hasFinancialPending = true
                            expensesMap[op.entityId] = Expense(
                                id = op.entityId,
                                expenseCode = fields.str("expenseCode", op.entityId),
                                category = fields.str("category", "OTHER"),
                                amount = fields.dbl("amount"),
                                expenseDate = fields.str("expenseDate"),
                                description = fields.str("description"),
                                entryType = fields.str("entryType", "EXPENSE"),
                                source = fields.str("source"),
                                clientMutationId = op.transactionId,
                                createdAt = ts,
                                updatedAt = ts
                            )
                        }
                        OfflineOpTypes.DELETE -> {
                            hasFinancialPending = true
                            expensesMap.remove(op.entityId)
                        }
                    }
                }

                OfflineEntityTypes.AREA -> {
                    when (op.operationType) {
                        OfflineOpTypes.CREATE, OfflineOpTypes.UPDATE -> {
                            val prev = areasMap[op.entityId]
                            val newName = fields.str("name", prev?.name ?: "")
                            areasMap[op.entityId] = AreaRecord(
                                id = op.entityId,
                                areaCode = fields.str("areaCode", prev?.areaCode ?: op.entityId),
                                name = newName,
                                upazilaOrZone = fields.str("upazilaOrZone", prev?.upazilaOrZone ?: ""),
                                description = fields.str("description", prev?.description ?: ""),
                                collectorName = fields.str("collectorName", prev?.collectorName ?: ""),
                                active = fields.bln("active", prev?.active ?: true),
                                clientMutationId = op.transactionId,
                                createdAt = prev?.createdAt ?: ts,
                                updatedAt = ts
                            )
                            if (newName.isNotBlank()) {
                                membersMap.forEach { (mid, m) ->
                                    if (m.areaId == op.entityId && m.areaName != newName) {
                                        membersMap[mid] = m.copy(areaName = newName, updatedAt = ts)
                                    }
                                }
                            }
                        }
                        OfflineOpTypes.DELETE -> areasMap.remove(op.entityId)
                    }
                }

                OfflineEntityTypes.COMMITTEE -> {
                    when (op.operationType) {
                        OfflineOpTypes.CREATE, OfflineOpTypes.UPDATE -> {
                            val prev = committeeMap[op.entityId]
                            committeeMap[op.entityId] = CommitteeMemberRecord(
                                id = op.entityId,
                                committeeCode = fields.str("committeeCode", prev?.committeeCode ?: op.entityId),
                                memberId = fields.str("memberId", prev?.memberId ?: ""),
                                memberCode = fields.str("memberCode", prev?.memberCode ?: ""),
                                name = fields.str("name", prev?.name ?: ""),
                                designation = fields.str("designation", prev?.designation ?: ""),
                                phone = fields.str("phone", prev?.phone ?: ""),
                                termStart = fields.str("termStart", prev?.termStart ?: ""),
                                termEnd = fields.str("termEnd", prev?.termEnd ?: ""),
                                responsibilities = fields.str("responsibilities", prev?.responsibilities ?: ""),
                                active = fields.bln("active", prev?.active ?: true),
                                clientMutationId = op.transactionId,
                                createdAt = prev?.createdAt ?: ts,
                                updatedAt = ts
                            )
                        }
                        OfflineOpTypes.DELETE -> committeeMap.remove(op.entityId)
                    }
                }

                OfflineEntityTypes.PRODUCT -> {
                    when (op.operationType) {
                        OfflineOpTypes.CREATE, OfflineOpTypes.UPDATE -> {
                            val prev = productsMap[op.entityId]
                            productsMap[op.entityId] = SocietyProductRecord(
                                id = op.entityId,
                                productCode = fields.str("productCode", prev?.productCode ?: op.entityId),
                                productType = fields.str("productType", prev?.productType ?: "SAVINGS"),
                                name = fields.str("name", prev?.name ?: ""),
                                interestOrProfitRate = fields.dbl("interestOrProfitRate", prev?.interestOrProfitRate ?: 0.0),
                                minAmount = fields.dbl("minAmount", prev?.minAmount ?: 0.0),
                                maxAmount = fields.dbl("maxAmount", prev?.maxAmount ?: 0.0),
                                durationMonths = fields.lng("durationMonths", prev?.durationMonths ?: 12L),
                                active = fields.bln("active", prev?.active ?: true),
                                description = fields.str("description", prev?.description ?: ""),
                                clientMutationId = op.transactionId,
                                createdAt = prev?.createdAt ?: ts,
                                updatedAt = ts
                            )
                        }
                        OfflineOpTypes.DELETE -> productsMap.remove(op.entityId)
                    }
                }

                OfflineEntityTypes.WELFARE -> {
                    when (op.operationType) {
                        OfflineOpTypes.CREATE, OfflineOpTypes.UPDATE -> {
                            hasFinancialPending = true
                            val prev = welfareMap[op.entityId]
                            welfareMap[op.entityId] = WelfareTransaction(
                                id = op.entityId,
                                txCode = fields.str("txCode", prev?.txCode ?: op.entityId),
                                entryType = fields.str("entryType", prev?.entryType ?: "CONTRIBUTION"),
                                memberId = fields.str("memberId", prev?.memberId ?: ""),
                                memberName = fields.str("memberName", prev?.memberName ?: ""),
                                memberCode = fields.str("memberCode", prev?.memberCode ?: ""),
                                amount = fields.dbl("amount", prev?.amount ?: 0.0),
                                paymentMethod = fields.str("paymentMethod", prev?.paymentMethod ?: "CASH"),
                                entryDate = fields.str("entryDate", prev?.entryDate ?: ""),
                                purpose = fields.str("purpose", prev?.purpose ?: ""),
                                clientMutationId = op.transactionId,
                                createdAt = prev?.createdAt ?: ts,
                                updatedAt = ts
                            )
                        }
                        OfflineOpTypes.DELETE -> {
                            hasFinancialPending = true
                            welfareMap.remove(op.entityId)
                        }
                    }
                }

                OfflineEntityTypes.BANK_ACCOUNT -> {
                    when (op.operationType) {
                        OfflineOpTypes.CREATE, OfflineOpTypes.UPDATE -> {
                            hasFinancialPending = true
                            val prev = bankAccMap[op.entityId]
                            bankAccMap[op.entityId] = BankAccountRecord(
                                id = op.entityId,
                                accountCode = fields.str("accountCode", prev?.accountCode ?: op.entityId),
                                bankName = fields.str("bankName", prev?.bankName ?: ""),
                                branchName = fields.str("branchName", prev?.branchName ?: ""),
                                accountNumber = fields.str("accountNumber", prev?.accountNumber ?: ""),
                                accountHolderName = fields.str("accountHolderName", prev?.accountHolderName ?: ""),
                                accountType = fields.str("accountType", prev?.accountType ?: "CURRENT"),
                                currentBalance = fields.dbl("currentBalance", prev?.currentBalance ?: 0.0),
                                active = fields.bln("active", prev?.active ?: true),
                                notes = fields.str("notes", prev?.notes ?: ""),
                                clientMutationId = op.transactionId,
                                createdAt = prev?.createdAt ?: ts,
                                updatedAt = ts
                            )
                        }
                        OfflineOpTypes.DELETE -> {
                            hasFinancialPending = true
                            bankAccMap.remove(op.entityId)
                        }
                    }
                }

                OfflineEntityTypes.BANK_TX -> {
                    if (op.operationType == OfflineOpTypes.CREATE && !bankTxMap.containsKey(op.entityId)) {
                        hasFinancialPending = true
                        val accId = fields.str("bankAccountId")
                        val amount = fields.dbl("amount")
                        val entryType = fields.str("entryType", "DEPOSIT")
                        if (accId.isNotBlank()) pendingIds.add(accId)
                        bankTxMap[op.entityId] = BankTransactionRecord(
                            id = op.entityId,
                            txCode = fields.str("txCode", op.entityId),
                            bankAccountId = accId,
                            bankName = fields.str("bankName"),
                            accountNumber = fields.str("accountNumber"),
                            entryType = entryType,
                            amount = amount,
                            entryDate = fields.str("entryDate"),
                            referenceNumber = fields.str("referenceNumber"),
                            description = fields.str("description"),
                            clientMutationId = op.transactionId,
                            createdAt = ts,
                            updatedAt = ts
                        )
                        bankAccMap[accId]?.let { acc ->
                            val newBal = if (entryType == "WITHDRAWAL") {
                                (acc.currentBalance - amount).coerceAtLeast(0.0)
                            } else {
                                acc.currentBalance + amount
                            }
                            bankAccMap[accId] = acc.copy(currentBalance = newBal, updatedAt = ts)
                        }
                    }
                }

                OfflineEntityTypes.STAFF_SALARY -> {
                    when (op.operationType) {
                        OfflineOpTypes.CREATE, OfflineOpTypes.UPDATE -> {
                            hasFinancialPending = true
                            val prev = salariesMap[op.entityId]
                            salariesMap[op.entityId] = StaffSalaryRecord(
                                id = op.entityId,
                                salaryCode = fields.str("salaryCode", prev?.salaryCode ?: op.entityId),
                                staffName = fields.str("staffName", prev?.staffName ?: ""),
                                designation = fields.str("designation", prev?.designation ?: ""),
                                phone = fields.str("phone", prev?.phone ?: ""),
                                salaryMonth = fields.str("salaryMonth", prev?.salaryMonth ?: ""),
                                baseAmount = fields.dbl("baseAmount", prev?.baseAmount ?: 0.0),
                                bonusAmount = fields.dbl("bonusAmount", prev?.bonusAmount ?: 0.0),
                                deductionAmount = fields.dbl("deductionAmount", prev?.deductionAmount ?: 0.0),
                                netAmount = fields.dbl("netAmount", prev?.netAmount ?: 0.0),
                                paymentMethod = fields.str("paymentMethod", prev?.paymentMethod ?: "CASH"),
                                paymentDate = fields.str("paymentDate", prev?.paymentDate ?: ""),
                                status = fields.str("status", prev?.status ?: "PAID"),
                                notes = fields.str("notes", prev?.notes ?: ""),
                                clientMutationId = op.transactionId,
                                createdAt = prev?.createdAt ?: ts,
                                updatedAt = ts
                            )
                        }
                        OfflineOpTypes.DELETE -> {
                            hasFinancialPending = true
                            salariesMap.remove(op.entityId)
                        }
                    }
                }

                OfflineEntityTypes.ADJUSTMENT -> {
                    if (op.operationType == OfflineOpTypes.CREATE && !adjustmentsMap.containsKey(op.entityId)) {
                        hasFinancialPending = true
                        val memberId = fields.str("memberId")
                        val bucket = fields.str("targetBucket", "SAVINGS")
                        val dir = fields.str("direction", "INCREASE")
                        val amount = fields.dbl("amount")
                        if (memberId.isNotBlank()) pendingIds.add(memberId)
                        adjustmentsMap[op.entityId] = FinancialAdjustmentRecord(
                            id = op.entityId,
                            adjustmentCode = fields.str("adjustmentCode", op.entityId),
                            memberId = memberId,
                            memberUserId = fields.str("memberUserId"),
                            memberName = fields.str("memberName"),
                            memberCode = fields.str("memberCode"),
                            targetBucket = bucket,
                            direction = dir,
                            amount = amount,
                            reason = fields.str("reason"),
                            adjustedDate = fields.str("adjustedDate"),
                            approvedByName = "অফলাইন পেন্ডিং",
                            clientMutationId = op.transactionId,
                            createdAt = ts
                        )
                        membersMap[memberId]?.let { m ->
                            val signed = if (dir == "DECREASE") -amount else amount
                            val updated = when (bucket) {
                                "LOAN_TAKEN" -> m.copy(totalLoanTaken = (m.totalLoanTaken + signed).coerceAtLeast(0.0), updatedAt = ts)
                                "LOAN_REPAID" -> m.copy(totalLoanRepaid = (m.totalLoanRepaid + signed).coerceAtLeast(0.0), updatedAt = ts)
                                else -> m.copy(totalSavings = (m.totalSavings + signed).coerceAtLeast(0.0), updatedAt = ts)
                            }
                            membersMap[memberId] = updated
                        }
                    }
                }

                OfflineEntityTypes.SETTINGS -> {
                    val bankAccountsParsed = (fields["bankDepositAccounts"] as? List<*>)?.mapNotNull { item ->
                        val b = item as? Map<*, *> ?: return@mapNotNull null
                        AdminBankDepositInfo(
                            bankName = (b["bankName"] as? String).orEmpty(),
                            accountHolderName = (b["accountHolderName"] as? String).orEmpty(),
                            accountNumber = (b["accountNumber"] as? String).orEmpty(),
                            branchName = (b["branchName"] as? String).orEmpty(),
                            routingNumber = (b["routingNumber"] as? String).orEmpty(),
                            accountType = (b["accountType"] as? String).orEmpty().ifBlank { "CURRENT" },
                            active = (b["active"] as? Boolean) ?: true
                        )
                    } ?: mergedSettings.bankDepositAccounts
                    val notifPrefsParsed = (fields["adminNotificationPrefs"] as? Map<*, *>)?.entries
                        ?.mapNotNull { (k, v) ->
                            val key = k as? String ?: return@mapNotNull null
                            val bVal = (v as? Boolean) ?: v?.toString().equals("true", ignoreCase = true)
                            key to bVal
                        }?.toMap() ?: mergedSettings.adminNotificationPrefs
                    mergedSettings = mergedSettings.copy(
                        societyNameBn = fields.str("societyNameBn", mergedSettings.societyNameBn),
                        societyNameEn = fields.str("societyNameEn", mergedSettings.societyNameEn),
                        appTaglineBn = fields.str("appTaglineBn", mergedSettings.appTaglineBn),
                        logoUri = fields.str("logoUri", mergedSettings.logoUri),
                        iconPreset = fields.str("iconPreset", mergedSettings.iconPreset),
                        contactPhone = fields.str("contactPhone", mergedSettings.contactPhone),
                        contactEmail = fields.str("contactEmail", mergedSettings.contactEmail),
                        address = fields.str("address", mergedSettings.address),
                        currencyCode = fields.str("currencyCode", mergedSettings.currencyCode),
                        currencySymbol = fields.str("currencySymbol", mergedSettings.currencySymbol),
                        defaultInterestRate = fields.dbl("defaultInterestRate", mergedSettings.defaultInterestRate),
                        monthlySavingsTarget = fields.dbl("monthlySavingsTarget", mergedSettings.monthlySavingsTarget),
                        allowMemberLoanRequests = fields.bln("allowMemberLoanRequests", mergedSettings.allowMemberLoanRequests),
                        allowMemberWithdrawals = fields.bln("allowMemberWithdrawals", mergedSettings.allowMemberWithdrawals),
                        memberHomepageEnabled = fields.bln("memberHomepageEnabled", mergedSettings.memberHomepageEnabled),
                        mediaCommentsEnabled = fields.bln("mediaCommentsEnabled", mergedSettings.mediaCommentsEnabled),
                        adminMobileBankingNumber = fields.str("adminMobileBankingNumber", mergedSettings.adminMobileBankingNumber),
                        bkashEnabled = fields.bln("bkashEnabled", mergedSettings.bkashEnabled),
                        nagadEnabled = fields.bln("nagadEnabled", mergedSettings.nagadEnabled),
                        rocketEnabled = fields.bln("rocketEnabled", mergedSettings.rocketEnabled),
                        bankDepositEnabled = fields.bln("bankDepositEnabled", mergedSettings.bankDepositEnabled),
                        bankDepositAccounts = bankAccountsParsed,
                        adminNotificationPrefs = notifPrefsParsed,
                        adminOnlineNotificationEnabled = fields.bln("adminOnlineNotificationEnabled", mergedSettings.adminOnlineNotificationEnabled),
                        adminSmsNotificationEnabled = fields.bln("adminSmsNotificationEnabled", mergedSettings.adminSmsNotificationEnabled),
                        memberAutoSmsEnabled = fields.bln("memberAutoSmsEnabled", mergedSettings.memberAutoSmsEnabled),
                        updatedAt = ts
                    )
                }
            }
        }

        val mergedSnapshot = base.copy(
            settings = mergedSettings,
            members = membersMap.values.toList(),
            savings = savingsMap.values.sortedByDescending { it.createdAt ?: Timestamp(0, 0) },
            loans = loansMap.values.sortedByDescending { it.createdAt ?: Timestamp(0, 0) },
            repayments = repaymentsMap.values.sortedByDescending { it.createdAt ?: Timestamp(0, 0) },
            expenses = expensesMap.values.sortedByDescending { it.createdAt ?: Timestamp(0, 0) },
            areas = areasMap.values.toList(),
            committeeMembers = committeeMap.values.toList(),
            products = productsMap.values.toList(),
            welfareTransactions = welfareMap.values.sortedByDescending { it.createdAt ?: Timestamp(0, 0) },
            bankAccounts = bankAccMap.values.toList(),
            bankTransactions = bankTxMap.values.sortedByDescending { it.createdAt ?: Timestamp(0, 0) },
            staffSalaries = salariesMap.values.sortedByDescending { it.createdAt ?: Timestamp(0, 0) },
            financialAdjustments = adjustmentsMap.values.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        )
        return MergedOfflineResult(
            snapshot = mergedSnapshot,
            pendingEntityIds = pendingIds,
            pendingOperationsCount = activeOps.size,
            hasPendingFinancialBalance = hasFinancialPending
        )
    }

    private fun applyMemberFieldOverlay(m: Member, f: Map<String, Any?>, ts: Timestamp): Member {
        return m.copy(
            name = if (f.containsKey("name")) f.str("name", m.name) else m.name,
            nameEn = if (f.containsKey("nameEn")) f.str("nameEn") else m.nameEn,
            fatherName = if (f.containsKey("fatherName")) f.str("fatherName") else m.fatherName,
            motherName = if (f.containsKey("motherName")) f.str("motherName") else m.motherName,
            dateOfBirth = if (f.containsKey("dateOfBirth")) f.str("dateOfBirth") else m.dateOfBirth,
            gender = if (f.containsKey("gender")) f.str("gender") else m.gender,
            bloodGroup = if (f.containsKey("bloodGroup")) f.str("bloodGroup") else m.bloodGroup,
            occupation = if (f.containsKey("occupation")) f.str("occupation") else m.occupation,
            nidNumber = if (f.containsKey("nidNumber")) f.str("nidNumber") else m.nidNumber,
            phone = if (f.containsKey("phone")) f.str("phone") else m.phone,
            normalizedPhone = if (f.containsKey("normalizedPhone")) f.str("normalizedPhone") else m.normalizedPhone,
            email = if (f.containsKey("email")) f.str("email") else m.email,
            normalizedEmail = if (f.containsKey("normalizedEmail")) f.str("normalizedEmail") else m.normalizedEmail,
            address = if (f.containsKey("address")) f.str("address") else m.address,
            presentAddress = if (f.containsKey("presentAddress")) f.str("presentAddress") else m.presentAddress,
            permanentAddress = if (f.containsKey("permanentAddress")) f.str("permanentAddress") else m.permanentAddress,
            areaId = if (f.containsKey("areaId")) f.str("areaId") else m.areaId,
            areaName = if (f.containsKey("areaName")) f.str("areaName") else m.areaName,
            accountNumber = if (f.containsKey("accountNumber")) f.str("accountNumber") else m.accountNumber,
            joiningDate = if (f.containsKey("joiningDate")) f.str("joiningDate") else m.joiningDate,
            status = if (f.containsKey("status")) f.str("status", m.status) else m.status,
            notes = if (f.containsKey("notes")) f.str("notes") else m.notes,
            loginEnabled = if (f.containsKey("loginEnabled")) f.bln("loginEnabled", m.loginEnabled) else m.loginEnabled,
            commentsDisabled = if (f.containsKey("commentsDisabled")) f.bln("commentsDisabled", m.commentsDisabled) else m.commentsDisabled,
            photoUrl = if (f.containsKey("photoUrl")) f.str("photoUrl").takeIf { it.isNotBlank() } else m.photoUrl,
            policyNumber = if (f.containsKey("policyNumber")) f.str("policyNumber") else m.policyNumber,
            policyStartDate = if (f.containsKey("policyStartDate")) f.str("policyStartDate") else m.policyStartDate,
            policyEndDate = if (f.containsKey("policyEndDate")) f.str("policyEndDate") else m.policyEndDate,
            policyStatus = if (f.containsKey("policyStatus")) f.str("policyStatus", m.policyStatus) else m.policyStatus,
            scheduledSavingsDue = if (f.containsKey("scheduledSavingsDue")) f.dbl("scheduledSavingsDue", m.scheduledSavingsDue) else m.scheduledSavingsDue,
            pendingFineAmount = if (f.containsKey("pendingFineAmount")) f.dbl("pendingFineAmount", m.pendingFineAmount) else m.pendingFineAmount,
            fineReason = if (f.containsKey("fineReason")) f.str("fineReason") else m.fineReason,
            specialPayableEnabled = if (f.containsKey("specialPayableEnabled")) f.bln("specialPayableEnabled", m.specialPayableEnabled) else m.specialPayableEnabled,
            specialPayableAmount = if (f.containsKey("specialPayableAmount")) f.dbl("specialPayableAmount", m.specialPayableAmount) else m.specialPayableAmount,
            membershipValidityType = if (f.containsKey("membershipValidityType")) f.str("membershipValidityType") else m.membershipValidityType,
            membershipDurationValue = if (f.containsKey("membershipDurationValue")) f.lng("membershipDurationValue", m.membershipDurationValue.toLong()).toInt() else m.membershipDurationValue,
            membershipStartDate = if (f.containsKey("membershipStartDate")) f.str("membershipStartDate") else m.membershipStartDate,
            membershipExpiryDate = if (f.containsKey("membershipExpiryDate")) f.str("membershipExpiryDate") else m.membershipExpiryDate,
            membershipRenewedCount = if (f.containsKey("membershipRenewedCount")) f.lng("membershipRenewedCount", m.membershipRenewedCount.toLong()).toInt() else m.membershipRenewedCount,
            membershipLastRenewedAt = if (f.containsKey("membershipLastRenewedAt")) f.str("membershipLastRenewedAt") else m.membershipLastRenewedAt,
            membershipHistory = if (f.containsKey("membershipHistory")) f.parseHistoryList("membershipHistory") else m.membershipHistory,
            permissions = (f["permissions"] as? Map<*, *>)?.entries
                ?.mapNotNull { (k, v) ->
                    val key = k as? String ?: return@mapNotNull null
                    val boolVal = when (v) {
                        is Boolean -> v
                        is String -> v.equals("true", ignoreCase = true)
                        else -> false
                    }
                    key to boolVal
                }?.toMap() ?: m.permissions,
            updatedAt = ts
        )
    }

    private fun Map<String, Any?>.parseHistoryList(key: String): List<MembershipValidityHistoryEntry> {
        val rawList = this[key] as? List<*> ?: return emptyList()
        return rawList.mapNotNull { entry ->
            @Suppress("UNCHECKED_CAST")
            val m = entry as? Map<String, Any?> ?: return@mapNotNull null
            MembershipValidityHistoryEntry(
                actionType = m.str("actionType", "INITIAL"),
                validityType = m.str("validityType", "NONE"),
                durationValue = m.lng("durationValue").toInt(),
                startDate = m.str("startDate"),
                previousExpiryDate = m.str("previousExpiryDate"),
                newExpiryDate = m.str("newExpiryDate"),
                changedBy = m.str("changedBy"),
                changedByName = m.str("changedByName"),
                changedAt = m.str("changedAt"),
                notes = m.str("notes")
            )
        }
    }

    private fun Map<String, Any?>.str(key: String, def: String = ""): String =
        (this[key] as? String) ?: this[key]?.toString() ?: def

    private fun Map<String, Any?>.dbl(key: String, def: Double = 0.0): Double =
        when (val v = this[key]) {
            is Number -> v.toDouble()
            is String -> v.toDoubleOrNull() ?: def
            else -> def
        }

    private fun Map<String, Any?>.lng(key: String, def: Long = 0L): Long =
        when (val v = this[key]) {
            is Number -> v.toLong()
            is String -> v.toLongOrNull() ?: def
            else -> def
        }

    private fun Map<String, Any?>.bln(key: String, def: Boolean = false): Boolean =
        when (val v = this[key]) {
            is Boolean -> v
            is String -> v.equals("true", ignoreCase = true)
            else -> def
        }
}

/**
 * Lightweight zero-dependency JSON parser for pure JVM unit testing compatibility
 * (avoids android.jar's stubbed org.json.JSONObject in non-Robolectric JUnit tests).
 */
internal object SimpleJsonParser {

    fun parseObject(json: String): Map<String, Any?> {
        val trimmed = json.trim()
        if (!trimmed.startsWith("{")) return emptyMap()
        val parser = Parser(trimmed)
        return parser.readObject() ?: emptyMap()
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun readObject(): Map<String, Any?>? {
            skipWs()
            if (peek() != '{') return null
            pos++
            val map = linkedMapOf<String, Any?>()
            skipWs()
            if (peek() == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWs()
                val key = readString() ?: break
                skipWs()
                if (peek() != ':') break
                pos++
                skipWs()
                val value = readValue()
                map[key] = value
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> return map
                }
            }
            return map
        }

        private fun readArray(): List<Any?> {
            pos++ // '['
            val list = mutableListOf<Any?>()
            skipWs()
            if (peek() == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                skipWs()
                list.add(readValue())
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> return list
                }
            }
            return list
        }

        private fun readValue(): Any? {
            skipWs()
            return when (val ch = peek()) {
                '"' -> readString()
                '{' -> readObject()
                '[' -> readArray()
                't' -> if (src.startsWith("true", pos)) { pos += 4; true } else null
                'f' -> if (src.startsWith("false", pos)) { pos += 5; false } else null
                'n' -> if (src.startsWith("null", pos)) { pos += 4; null } else null
                else -> if (ch == '-' || (ch != null && ch.isDigit())) readNumber() else null
            }
        }

        private fun readString(): String? {
            if (peek() != '"') return null
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                if (c == '"') return sb.toString()
                if (c == '\\' && pos < src.length) {
                    val esc = src[pos++]
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 <= src.length) {
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun readNumber(): Number? {
            val start = pos
            while (pos < src.length) {
                val c = src[pos]
                if (c.isDigit() || c in listOf('-', '+', '.', 'e', 'E')) pos++ else break
            }
            val token = src.substring(start, pos)
            return if (token.contains('.') || token.contains('e') || token.contains('E')) {
                token.toDoubleOrNull() ?: 0.0
            } else {
                token.toLongOrNull() ?: 0L
            }
        }

        private fun peek(): Char? = if (pos < src.length) src[pos] else null

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }
}
