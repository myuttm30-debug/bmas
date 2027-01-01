package com.example.offline

import com.example.data.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

data class SyncBatchResult(
    val syncedCount: Int = 0,
    val conflictCount: Int = 0,
    val failedCount: Int = 0,
    val remainingCount: Int = 0,
    val lastError: String? = null,
    val syncedEntityIds: List<String> = emptyList()
)

class OfflineSyncEngine(
    private val dao: OfflineDao,
    private val repository: SocietyRepository
) {
    private val syncMutex = Mutex()

    suspend fun syncAllPending(): SyncBatchResult = syncMutex.withLock {
        dao.resetInFlightSyncingToPending()
        val queued = dao.getQueuedForSync().sortedBy { it.createdAtMillis }
        if (queued.isEmpty()) {
            val remaining = dao.getAllOperationsSync().size
            return@withLock SyncBatchResult(remainingCount = remaining)
        }

        var synced = 0
        var conflicts = 0
        var failed = 0
        var lastErr: String? = null
        val syncedIds = mutableListOf<String>()

        for (op in queued) {
            dao.updateOperationState(
                operationId = op.operationId,
                status = OfflineSyncStatuses.SYNCING,
                errorMessage = "",
                conflictServerJson = op.conflictServerJson,
                retryCount = op.retryCount
            )

            // Conflict Check for updates/status transitions with known base timestamp
            if (op.baseUpdatedAtMillis > 0L &&
                (op.operationType == OfflineOpTypes.UPDATE || op.operationType == OfflineOpTypes.UPDATE_STATUS)
            ) {
                val colName = firestoreCollectionFor(op.entityType)
                if (colName.isNotBlank() && op.entityId.isNotBlank()) {
                    val (serverUpdatedMs, serverJson) = repository.getServerUpdatedAtMillis(colName, op.entityId)
                    if (serverUpdatedMs > op.baseUpdatedAtMillis) {
                        dao.updateOperationState(
                            operationId = op.operationId,
                            status = OfflineSyncStatuses.CONFLICT,
                            errorMessage = "অন্য ডিভাইস বা সার্ভার থেকে এই রেকর্ডে নতুন পরিবর্তন এসেছে।",
                            conflictServerJson = serverJson,
                            retryCount = op.retryCount
                        )
                        conflicts++
                        continue
                    }
                }
            }

            val result = runCatching { executeOperation(op) }
            val innerResult = result.getOrElse { Result.failure(it) }
            if (innerResult.isSuccess) {
                dao.deleteOperation(op.operationId)
                if (op.entityId.isNotBlank()) syncedIds.add(op.entityId)
                synced++
            } else {
                val err = innerResult.exceptionOrNull()?.localizedMessage ?: "সিঙ্ক ব্যর্থ হয়েছে।"
                lastErr = err
                failed++
                dao.updateOperationState(
                    operationId = op.operationId,
                    status = OfflineSyncStatuses.FAILED,
                    errorMessage = err,
                    conflictServerJson = op.conflictServerJson,
                    retryCount = op.retryCount + 1
                )
            }
        }

        val remaining = dao.getAllOperationsSync().size
        SyncBatchResult(
            syncedCount = synced,
            conflictCount = conflicts,
            failedCount = failed,
            remainingCount = remaining,
            lastError = lastErr,
            syncedEntityIds = syncedIds
        )
    }

    suspend fun retryOperation(operationId: String): SyncBatchResult {
        val op = dao.getOperationById(operationId) ?: return syncAllPending()
        dao.updateOperationState(
            operationId = op.operationId,
            status = OfflineSyncStatuses.PENDING,
            errorMessage = "",
            conflictServerJson = op.conflictServerJson,
            retryCount = op.retryCount
        )
        return syncAllPending()
    }

    suspend fun discardOperation(operationId: String) {
        dao.deleteOperation(operationId)
    }

    suspend fun resolveConflictKeepServer(operationId: String) {
        dao.deleteOperation(operationId)
    }

    suspend fun resolveConflictApplyLocal(operationId: String): SyncBatchResult {
        val op = dao.getOperationById(operationId) ?: return SyncBatchResult()
        dao.upsertOperation(
            op.copy(
                baseUpdatedAtMillis = 0L,
                syncStatus = OfflineSyncStatuses.PENDING,
                errorMessage = "",
                conflictServerJson = ""
            )
        )
        return syncAllPending()
    }

    private suspend fun executeOperation(op: PendingOperationEntity): Result<Unit> {
        val json = JSONObject(op.payloadJson)
        return when (op.entityType) {
            OfflineEntityTypes.MEMBER -> executeMemberOp(op, json)
            OfflineEntityTypes.SAVINGS -> executeSavingsOp(op, json)
            OfflineEntityTypes.LOAN -> executeLoanOp(op, json)
            OfflineEntityTypes.REPAYMENT -> executeRepaymentOp(op, json)
            OfflineEntityTypes.EXPENSE -> executeExpenseOp(op, json)
            OfflineEntityTypes.AREA -> executeAreaOp(op, json)
            OfflineEntityTypes.COMMITTEE -> executeCommitteeOp(op, json)
            OfflineEntityTypes.PRODUCT -> executeProductOp(op, json)
            OfflineEntityTypes.WELFARE -> executeWelfareOp(op, json)
            OfflineEntityTypes.BANK_ACCOUNT -> executeBankAccountOp(op, json)
            OfflineEntityTypes.BANK_TX -> executeBankTxOp(op, json)
            OfflineEntityTypes.STAFF_SALARY -> executeSalaryOp(op, json)
            OfflineEntityTypes.ADJUSTMENT -> executeAdjustmentOp(op, json)
            OfflineEntityTypes.SETTINGS -> {
                val settings = OfflineSnapshotSerializer.settingsFromJson(json)
                repository.saveSocietySettings(settings)
            }
            else -> Result.failure(IllegalArgumentException("অজানা অফলাইন অপারেশন ধরন: ${op.entityType}"))
        }
    }

    private suspend fun executeMemberOp(op: PendingOperationEntity, json: JSONObject): Result<Unit> {
        return when (op.operationType) {
            OfflineOpTypes.CREATE -> {
                val permMap = json.optJSONObject("permissions")?.let { po ->
                    buildMap<String, Boolean> {
                        po.keys().forEach { k -> put(k, po.optBoolean(k, false)) }
                    }
                } ?: emptyMap()
                repository.createMemberByAdmin(
                    name = json.optString("name"),
                    customMemberCode = json.optString("memberCode"),
                    email = json.optString("email"),
                    phone = json.optString("phone"),
                    address = json.optString("address"),
                    status = json.optString("status", "ACTIVE"),
                    userId = json.optString("userId"),
                    preCreated = json.optBoolean("preCreated", true),
                    accountLinked = json.optBoolean("accountLinked", false),
                    photoUrl = json.optString("photoUrl").takeIf { it.isNotBlank() },
                    nameEn = json.optString("nameEn"),
                    fatherName = json.optString("fatherName"),
                    motherName = json.optString("motherName"),
                    dateOfBirth = json.optString("dateOfBirth"),
                    gender = json.optString("gender"),
                    bloodGroup = json.optString("bloodGroup"),
                    occupation = json.optString("occupation"),
                    nidNumber = json.optString("nidNumber"),
                    presentAddress = json.optString("presentAddress"),
                    permanentAddress = json.optString("permanentAddress"),
                    areaId = json.optString("areaId"),
                    areaName = json.optString("areaName"),
                    joiningDate = json.optString("joiningDate"),
                    accountNumber = json.optString("accountNumber"),
                    admissionFee = json.optDouble("admissionFee", 0.0),
                    initialDeposit = json.optDouble("initialDeposit", 0.0),
                    notes = json.optString("notes"),
                    permissions = permMap,
                    membershipValidityType = json.optString("membershipValidityType"),
                    membershipDurationValue = json.optInt("membershipDurationValue", 0),
                    membershipStartDate = json.optString("membershipStartDate"),
                    membershipExpiryDate = json.optString("membershipExpiryDate"),
                    docIdOverride = op.entityId,
                    clientMutationId = op.transactionId
                ).map { Unit }
            }
            OfflineOpTypes.UPDATE -> {
                val sectionTitle = json.optString("_sectionTitle", "তথ্য হালনাগাদ")
                val updates = mutableMapOf<String, Any?>()
                json.keys().forEach { k ->
                    if (!k.startsWith("_")) {
                        updates[k] = jsonValueToFirestore(json.get(k))
                    }
                }
                repository.updateMemberSection(
                    memberId = op.entityId,
                    sectionTitle = sectionTitle,
                    rawUpdates = updates,
                    clientMutationId = op.transactionId
                )
            }
            else -> Result.success(Unit)
        }
    }

    private fun jsonValueToFirestore(v: Any?): Any? {
        return when (v) {
            null, JSONObject.NULL -> null
            is JSONObject -> buildMap<String, Any?> {
                v.keys().forEach { pk ->
                    put(pk, jsonValueToFirestore(v.get(pk)))
                }
            }
            is org.json.JSONArray -> (0 until v.length()).map { idx ->
                jsonValueToFirestore(v.get(idx))
            }
            else -> v
        }
    }

    private suspend fun executeSavingsOp(op: PendingOperationEntity, json: JSONObject): Result<Unit> {
        val m = Member(
            id = json.optString("memberId"),
            userId = json.optString("memberUserId"),
            name = json.optString("memberName"),
            memberCode = json.optString("memberCode")
        )
        return repository.recordSavingsTransaction(
            member = m,
            type = json.optString("type", "DEPOSIT"),
            amount = json.optDouble("amount", 0.0),
            paymentMethod = json.optString("paymentMethod", "CASH"),
            depositDate = json.optString("depositDate"),
            description = json.optString("description"),
            docIdOverride = op.entityId,
            clientMutationId = op.transactionId,
            customTransactionCode = json.optString("transactionCode"),
            isOfflineReplay = true,
            savingsType = json.optString("savingsType"),
            durationCount = json.optInt("durationCount", 0),
            startDate = json.optString("startDate"),
            endDate = json.optString("endDate")
        ).map { Unit }
    }

    private suspend fun executeLoanOp(op: PendingOperationEntity, json: JSONObject): Result<Unit> {
        return when (op.operationType) {
            OfflineOpTypes.CREATE -> {
                val m = Member(
                    id = json.optString("memberId"),
                    userId = json.optString("memberUserId"),
                    name = json.optString("memberName"),
                    memberCode = json.optString("memberCode")
                )
                repository.createLoanApplication(
                    member = m,
                    principalAmount = json.optDouble("principalAmount", 0.0),
                    interestRate = json.optDouble("interestRate", 5.0),
                    durationMonths = json.optInt("durationMonths", 12),
                    purpose = json.optString("purpose"),
                    remarks = json.optString("remarks"),
                    initialStatus = json.optString("initialStatus", "ACTIVE"),
                    isAdminCreating = json.optBoolean("isAdminCreating", true),
                    docIdOverride = op.entityId,
                    clientMutationId = op.transactionId,
                    policyNumber = json.optString("policyNumber"),
                    disbursementMethod = json.optString("disbursementMethod", "CASH"),
                    disbursementReference = json.optString("disbursementReference"),
                    disbursementDate = json.optString("disbursementDate"),
                    endDate = json.optString("endDate"),
                    disbursementRemarks = json.optString("disbursementRemarks"),
                    isOfflineReplay = true,
                    customLoanCode = json.optString("loanCode")
                ).map { Unit }
            }
            OfflineOpTypes.UPDATE_STATUS -> {
                val loan = LoanRecord(
                    id = op.entityId,
                    loanCode = json.optString("loanCode"),
                    memberId = json.optString("memberId"),
                    memberUserId = json.optString("memberUserId"),
                    memberName = json.optString("memberName"),
                    principalAmount = json.optDouble("principalAmount", 0.0),
                    policyNumber = json.optString("policyNumber"),
                    disbursementMethod = json.optString("disbursementMethod", "CASH"),
                    disbursementReference = json.optString("disbursementReference"),
                    disbursementDate = json.optString("disbursementDate"),
                    endDate = json.optString("endDate"),
                    disbursementRemarks = json.optString("disbursementRemarks")
                )
                repository.updateLoanStatus(
                    loan = loan,
                    newStatus = json.optString("newStatus"),
                    remarks = json.optString("remarks")
                )
            }
            else -> Result.success(Unit)
        }
    }

    private suspend fun executeRepaymentOp(op: PendingOperationEntity, json: JSONObject): Result<Unit> {
        val loan = LoanRecord(
            id = json.optString("loanId"),
            loanCode = json.optString("loanCode"),
            memberId = json.optString("memberId"),
            memberUserId = json.optString("memberUserId"),
            memberName = json.optString("memberName"),
            totalPayable = json.optDouble("totalPayable", 0.0),
            policyNumber = json.optString("policyNumber")
        )
        return repository.recordLoanRepayment(
            loan = loan,
            amount = json.optDouble("amount", 0.0),
            paymentMethod = json.optString("paymentMethod", "CASH"),
            paymentDate = json.optString("paymentDate"),
            remarks = json.optString("remarks"),
            docIdOverride = op.entityId,
            clientMutationId = op.transactionId,
            customRepaymentCode = json.optString("repaymentCode"),
            isOfflineReplay = true
        ).map { Unit }
    }

    private suspend fun executeExpenseOp(op: PendingOperationEntity, json: JSONObject): Result<Unit> {
        return when (op.operationType) {
            OfflineOpTypes.DELETE -> repository.deleteExpense(
                Expense(id = op.entityId, expenseCode = json.optString("expenseCode"), amount = json.optDouble("amount", 0.0))
            )
            else -> repository.addIncomeOrExpense(
                entryType = json.optString("entryType", "EXPENSE"),
                category = json.optString("category", "OTHER"),
                source = json.optString("source"),
                amount = json.optDouble("amount", 0.0),
                entryDate = json.optString("expenseDate"),
                description = json.optString("description"),
                docIdOverride = op.entityId,
                clientMutationId = op.transactionId
            ).map { Unit }
        }
    }

    private suspend fun executeAreaOp(op: PendingOperationEntity, json: JSONObject): Result<Unit> {
        val area = AreaRecord(
            id = op.entityId,
            areaCode = json.optString("areaCode"),
            name = json.optString("name"),
            upazilaOrZone = json.optString("upazilaOrZone"),
            description = json.optString("description"),
            collectorName = json.optString("collectorName"),
            active = json.optBoolean("active", true)
        )
        return when (op.operationType) {
            OfflineOpTypes.DELETE -> repository.deleteArea(area)
            else -> repository.upsertArea(area, op.transactionId).map { Unit }
        }
    }

    private suspend fun executeCommitteeOp(op: PendingOperationEntity, json: JSONObject): Result<Unit> {
        val rec = CommitteeMemberRecord(
            id = op.entityId,
            committeeCode = json.optString("committeeCode"),
            memberId = json.optString("memberId"),
            memberCode = json.optString("memberCode"),
            name = json.optString("name"),
            designation = json.optString("designation"),
            phone = json.optString("phone"),
            termStart = json.optString("termStart"),
            termEnd = json.optString("termEnd"),
            responsibilities = json.optString("responsibilities"),
            active = json.optBoolean("active", true)
        )
        return when (op.operationType) {
            OfflineOpTypes.DELETE -> repository.deleteCommitteeMember(rec)
            else -> repository.upsertCommitteeMember(rec, op.transactionId).map { Unit }
        }
    }

    private suspend fun executeProductOp(op: PendingOperationEntity, json: JSONObject): Result<Unit> {
        val rec = SocietyProductRecord(
            id = op.entityId,
            productCode = json.optString("productCode"),
            productType = json.optString("productType", "SAVINGS"),
            name = json.optString("name"),
            interestOrProfitRate = json.optDouble("interestOrProfitRate", 0.0),
            minAmount = json.optDouble("minAmount", 0.0),
            maxAmount = json.optDouble("maxAmount", 0.0),
            durationMonths = json.optLong("durationMonths", 12L),
            active = json.optBoolean("active", true),
            description = json.optString("description")
        )
        return when (op.operationType) {
            OfflineOpTypes.DELETE -> repository.deleteSocietyProduct(rec)
            else -> repository.upsertSocietyProduct(rec, op.transactionId).map { Unit }
        }
    }

    private suspend fun executeWelfareOp(op: PendingOperationEntity, json: JSONObject): Result<Unit> {
        val rec = WelfareTransaction(
            id = op.entityId,
            txCode = json.optString("txCode"),
            entryType = json.optString("entryType", "CONTRIBUTION"),
            memberId = json.optString("memberId"),
            memberName = json.optString("memberName"),
            memberCode = json.optString("memberCode"),
            amount = json.optDouble("amount", 0.0),
            paymentMethod = json.optString("paymentMethod", "CASH"),
            entryDate = json.optString("entryDate"),
            purpose = json.optString("purpose")
        )
        return when (op.operationType) {
            OfflineOpTypes.DELETE -> repository.deleteWelfareTransaction(rec)
            else -> repository.upsertWelfareTransaction(rec, op.transactionId).map { Unit }
        }
    }

    private suspend fun executeBankAccountOp(op: PendingOperationEntity, json: JSONObject): Result<Unit> {
        val rec = BankAccountRecord(
            id = op.entityId,
            accountCode = json.optString("accountCode"),
            bankName = json.optString("bankName"),
            branchName = json.optString("branchName"),
            accountNumber = json.optString("accountNumber"),
            accountHolderName = json.optString("accountHolderName"),
            accountType = json.optString("accountType", "CURRENT"),
            currentBalance = json.optDouble("currentBalance", 0.0),
            active = json.optBoolean("active", true),
            notes = json.optString("notes")
        )
        return when (op.operationType) {
            OfflineOpTypes.DELETE -> repository.deleteBankAccount(rec)
            else -> repository.upsertBankAccount(rec, op.transactionId).map { Unit }
        }
    }

    private suspend fun executeBankTxOp(op: PendingOperationEntity, json: JSONObject): Result<Unit> {
        val acc = BankAccountRecord(
            id = json.optString("bankAccountId"),
            bankName = json.optString("bankName"),
            accountNumber = json.optString("accountNumber")
        )
        return repository.recordBankTransaction(
            account = acc,
            entryType = json.optString("entryType", "DEPOSIT"),
            amount = json.optDouble("amount", 0.0),
            entryDate = json.optString("entryDate"),
            referenceNumber = json.optString("referenceNumber"),
            description = json.optString("description"),
            docIdOverride = op.entityId,
            clientMutationId = op.transactionId
        ).map { Unit }
    }

    private suspend fun executeSalaryOp(op: PendingOperationEntity, json: JSONObject): Result<Unit> {
        val rec = StaffSalaryRecord(
            id = op.entityId,
            salaryCode = json.optString("salaryCode"),
            staffName = json.optString("staffName"),
            designation = json.optString("designation"),
            phone = json.optString("phone"),
            salaryMonth = json.optString("salaryMonth"),
            baseAmount = json.optDouble("baseAmount", 0.0),
            bonusAmount = json.optDouble("bonusAmount", 0.0),
            deductionAmount = json.optDouble("deductionAmount", 0.0),
            netAmount = json.optDouble("netAmount", 0.0),
            paymentMethod = json.optString("paymentMethod", "CASH"),
            paymentDate = json.optString("paymentDate"),
            status = json.optString("status", "PAID"),
            notes = json.optString("notes")
        )
        return when (op.operationType) {
            OfflineOpTypes.DELETE -> repository.deleteStaffSalary(rec)
            else -> repository.upsertStaffSalary(rec, op.transactionId).map { Unit }
        }
    }

    private suspend fun executeAdjustmentOp(op: PendingOperationEntity, json: JSONObject): Result<Unit> {
        val m = Member(
            id = json.optString("memberId"),
            userId = json.optString("memberUserId"),
            name = json.optString("memberName"),
            memberCode = json.optString("memberCode")
        )
        return repository.createFinancialAdjustment(
            member = m,
            targetBucket = json.optString("targetBucket", "SAVINGS"),
            direction = json.optString("direction", "INCREASE"),
            amount = json.optDouble("amount", 0.0),
            reason = json.optString("reason"),
            adjustedDate = json.optString("adjustedDate"),
            docIdOverride = op.entityId,
            clientMutationId = op.transactionId
        ).map { Unit }
    }

    private fun firestoreCollectionFor(entityType: String): String = when (entityType) {
        OfflineEntityTypes.MEMBER -> "members"
        OfflineEntityTypes.LOAN -> "loans"
        OfflineEntityTypes.EXPENSE -> "expenses"
        OfflineEntityTypes.AREA -> "areas"
        OfflineEntityTypes.COMMITTEE -> "committee_members"
        OfflineEntityTypes.PRODUCT -> "society_products"
        OfflineEntityTypes.WELFARE -> "welfare_fund"
        OfflineEntityTypes.BANK_ACCOUNT -> "bank_accounts"
        OfflineEntityTypes.STAFF_SALARY -> "staff_salaries"
        OfflineEntityTypes.SETTINGS -> "society_settings"
        else -> ""
    }
}
