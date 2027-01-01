package com.example.data

import com.example.util.BengaliFormatters
import com.example.util.SavingsDurationUnit
import com.example.util.SavingsProfitCalculator
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

// -----------------------------------------------------------------------------
// Reactive Streams for New Cooperative Modules (Areas, Committee, Products,
// Welfare, Banking, Salaries, Financial Adjustments)
// -----------------------------------------------------------------------------

fun SocietyRepository.observeAreas(): Flow<List<AreaRecord>> {
    val path = "areas"
    return db.collection(path)
        .snapshots()
        .map { snap ->
            snap.toObjects(AreaRecord::class.java, estimate)
                .sortedBy { it.name.lowercase() }
        }
        .resilientStream(OperationType.LIST, path)
}

fun SocietyRepository.observeCommitteeMembers(): Flow<List<CommitteeMemberRecord>> {
    val path = "committee_members"
    return db.collection(path)
        .snapshots()
        .map { snap ->
            snap.toObjects(CommitteeMemberRecord::class.java, estimate)
                .sortedByDescending { it.active }
        }
        .resilientStream(OperationType.LIST, path)
}

fun SocietyRepository.observeSocietyProducts(): Flow<List<SocietyProductRecord>> {
    val path = "society_products"
    return db.collection(path)
        .snapshots()
        .map { snap ->
            snap.toObjects(SocietyProductRecord::class.java, estimate)
                .sortedBy { it.productType }
        }
        .resilientStream(OperationType.LIST, path)
}

fun SocietyRepository.observeWelfareTransactions(): Flow<List<WelfareTransaction>> {
    val path = "welfare_fund"
    return db.collection(path)
        .snapshots()
        .map { snap ->
            snap.toObjects(WelfareTransaction::class.java, estimate)
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .resilientStream(OperationType.LIST, path)
}

fun SocietyRepository.observeBankAccounts(): Flow<List<BankAccountRecord>> {
    val path = "bank_accounts"
    return db.collection(path)
        .snapshots()
        .map { snap ->
            snap.toObjects(BankAccountRecord::class.java, estimate)
                .sortedBy { it.bankName.lowercase() }
        }
        .resilientStream(OperationType.LIST, path)
}

fun SocietyRepository.observeBankTransactions(): Flow<List<BankTransactionRecord>> {
    val path = "bank_transactions"
    return db.collection(path)
        .snapshots()
        .map { snap ->
            snap.toObjects(BankTransactionRecord::class.java, estimate)
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .resilientStream(OperationType.LIST, path)
}

fun SocietyRepository.observeStaffSalaries(): Flow<List<StaffSalaryRecord>> {
    val path = "staff_salaries"
    return db.collection(path)
        .snapshots()
        .map { snap ->
            snap.toObjects(StaffSalaryRecord::class.java, estimate)
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .resilientStream(OperationType.LIST, path)
}

fun SocietyRepository.observeFinancialAdjustments(
    isAdmin: Boolean,
    uid: String
): Flow<List<FinancialAdjustmentRecord>> {
    val path = "financial_adjustments"
    val query = if (isAdmin) {
        db.collection(path)
    } else {
        db.collection(path).whereEqualTo("memberUserId", uid)
    }
    return query.snapshots()
        .map { snap ->
            snap.toObjects(FinancialAdjustmentRecord::class.java, estimate)
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .resilientStream(OperationType.LIST, path)
}

// -----------------------------------------------------------------------------
// Area Management (with Member Sync on Rename)
// -----------------------------------------------------------------------------

suspend fun SocietyRepository.upsertArea(
    area: AreaRecord,
    clientMutationId: String = ""
): Result<String> {
    val docId = area.id.trim().ifBlank { "AREA-${System.currentTimeMillis()}" }.take(64)
    val docPath = "areas/$docId"
    return try {
        val adminUid = requireUserId()
        val cleanName = area.name.trim()
        require(cleanName.length in 2..100) { "এলাকার নাম কমপক্ষে ২ অক্ষরের হতে হবে।" }
        val areaCode = area.areaCode.trim().ifBlank { BengaliFormatters.generateCode("AREA") }.take(40)
        val ref = db.collection("areas").document(docId)
        val snap = ref.get().await()

        val updates = mutableMapOf<String, Any>(
            "areaCode" to areaCode,
            "name" to cleanName.take(100),
            "upazilaOrZone" to area.upazilaOrZone.trim().take(100),
            "description" to area.description.trim().take(300),
            "collectorName" to area.collectorName.trim().take(100),
            "active" to area.active,
            "updatedBy" to adminUid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (clientMutationId.isNotBlank()) {
            updates["clientMutationId"] = clientMutationId.take(128)
        }

        if (!snap.exists()) {
            updates["createdBy"] = adminUid
            updates["createdAt"] = FieldValue.serverTimestamp()
            ref.set(updates).await()
        } else {
            updates["createdBy"] = snap.getString("createdBy")?.takeIf { it.isNotBlank() } ?: adminUid
            updates["createdAt"] = snap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            ref.update(updates).await()
            val prevName = snap.getString("name").orEmpty()
            if (prevName != cleanName) {
                syncMemberAreaNames(docId, cleanName)
            }
        }

        writeActivityLog(
            action = if (!snap.exists()) "AREA_CREATED" else "AREA_UPDATED",
            entityType = "areas",
            entityId = docId,
            details = "এলাকা সংরক্ষিত হয়েছে: $cleanName ($areaCode)",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(docId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, docPath)
        Result.failure(e)
    }
}

private suspend fun SocietyRepository.syncMemberAreaNames(areaId: String, newAreaName: String) {
    runCatching {
        val docs = db.collection("members").whereEqualTo("areaId", areaId).get().await().documents
        docs.chunked(350).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { d ->
                batch.update(
                    d.reference,
                    mapOf("areaName" to newAreaName.take(100), "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().await()
        }
    }
}

suspend fun SocietyRepository.deleteArea(area: AreaRecord): Result<Unit> {
    val docPath = "areas/${area.id}"
    return try {
        requireUserId()
        require(area.id.isNotBlank()) { "এলাকার আইডি পাওয়া যায়নি।" }
        db.collection("areas").document(area.id).delete().await()
        writeActivityLog(
            action = "AREA_DELETED",
            entityType = "areas",
            entityId = area.id,
            details = "এলাকা মুছে ফেলা হয়েছে: ${area.name}",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, docPath)
        Result.failure(e)
    }
}

// -----------------------------------------------------------------------------
// Committee Management
// -----------------------------------------------------------------------------

suspend fun SocietyRepository.upsertCommitteeMember(
    record: CommitteeMemberRecord,
    clientMutationId: String = ""
): Result<String> {
    val docId = record.id.trim().ifBlank { "CMT-${System.currentTimeMillis()}" }.take(64)
    val docPath = "committee_members/$docId"
    return try {
        val adminUid = requireUserId()
        require(record.name.trim().length in 2..100) { "কমিটি সদস্যের নাম কমপক্ষে ২ অক্ষরের হতে হবে।" }
        require(record.designation.trim().length in 2..100) { "পদবি কমপক্ষে ২ অক্ষরের হতে হবে।" }
        val code = record.committeeCode.trim().ifBlank { BengaliFormatters.generateCode("COM") }.take(40)
        val ref = db.collection("committee_members").document(docId)
        val snap = ref.get().await()

        val payload = mutableMapOf<String, Any>(
            "committeeCode" to code,
            "memberId" to record.memberId.trim().take(128),
            "memberCode" to record.memberCode.trim().take(32),
            "name" to record.name.trim().take(100),
            "designation" to record.designation.trim().take(100),
            "phone" to record.phone.trim().take(30),
            "termStart" to record.termStart.trim().take(24),
            "termEnd" to record.termEnd.trim().take(24),
            "responsibilities" to record.responsibilities.trim().take(300),
            "active" to record.active,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (clientMutationId.isNotBlank()) {
            payload["clientMutationId"] = clientMutationId.take(128)
        }

        if (!snap.exists()) {
            payload["createdBy"] = adminUid
            payload["createdAt"] = FieldValue.serverTimestamp()
            ref.set(payload).await()
        } else {
            payload["createdBy"] = snap.getString("createdBy")?.takeIf { it.isNotBlank() } ?: adminUid
            payload["createdAt"] = snap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            ref.update(payload).await()
        }

        writeActivityLog(
            action = if (!snap.exists()) "COMMITTEE_ADDED" else "COMMITTEE_UPDATED",
            entityType = "committee_members",
            entityId = docId,
            details = "কমিটি: ${record.name.trim()} (${record.designation.trim()})",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(docId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.deleteCommitteeMember(record: CommitteeMemberRecord): Result<Unit> {
    val docPath = "committee_members/${record.id}"
    return try {
        requireUserId()
        db.collection("committee_members").document(record.id).delete().await()
        writeActivityLog(
            action = "COMMITTEE_DELETED",
            entityType = "committee_members",
            entityId = record.id,
            details = "কমিটি থেকে অপসারিত: ${record.name} (${record.designation})",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, docPath)
        Result.failure(e)
    }
}

// -----------------------------------------------------------------------------
// Products / Schemes Management
// -----------------------------------------------------------------------------

suspend fun SocietyRepository.upsertSocietyProduct(
    record: SocietyProductRecord,
    clientMutationId: String = ""
): Result<String> {
    val docId = record.id.trim().ifBlank { "PRD-${System.currentTimeMillis()}" }.take(64)
    val docPath = "society_products/$docId"
    return try {
        val adminUid = requireUserId()
        require(record.name.trim().length in 2..120) { "স্কিমের নাম কমপক্ষে ২ অক্ষরের হতে হবে।" }
        require(record.productType in SocietyConstants.PRODUCT_TYPES) { "অবৈধ পণ্যের ধরন।" }
        require(record.interestOrProfitRate in 0.0..100.0) { "মুনাফা/সার্ভিস চার্জ ০-১০০% হতে হবে।" }
        val minAmt = record.minAmount.coerceAtLeast(0.0)
        val maxAmt = record.maxAmount.coerceAtLeast(minAmt)
        val dur = record.durationMonths.coerceIn(1L, 360L)
        val code = record.productCode.trim().ifBlank { BengaliFormatters.generateCode("PRD") }.take(40)
        val ref = db.collection("society_products").document(docId)
        val snap = ref.get().await()

        val payload = mutableMapOf<String, Any>(
            "productCode" to code,
            "productType" to record.productType,
            "name" to record.name.trim().take(120),
            "interestOrProfitRate" to record.interestOrProfitRate,
            "minAmount" to minAmt,
            "maxAmount" to maxAmt,
            "durationMonths" to dur,
            "active" to record.active,
            "description" to record.description.trim().take(300),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (clientMutationId.isNotBlank()) {
            payload["clientMutationId"] = clientMutationId.take(128)
        }

        if (!snap.exists()) {
            payload["createdBy"] = adminUid
            payload["createdAt"] = FieldValue.serverTimestamp()
            ref.set(payload).await()
        } else {
            payload["createdBy"] = snap.getString("createdBy")?.takeIf { it.isNotBlank() } ?: adminUid
            payload["createdAt"] = snap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            ref.update(payload).await()
        }

        writeActivityLog(
            action = if (!snap.exists()) "PRODUCT_CREATED" else "PRODUCT_UPDATED",
            entityType = "society_products",
            entityId = docId,
            details = "পণ্য/স্কিম সংরক্ষিত: ${record.name.trim()} (${record.productType})",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(docId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.deleteSocietyProduct(record: SocietyProductRecord): Result<Unit> {
    val docPath = "society_products/${record.id}"
    return try {
        requireUserId()
        db.collection("society_products").document(record.id).delete().await()
        writeActivityLog(
            action = "PRODUCT_DELETED",
            entityType = "society_products",
            entityId = record.id,
            details = "পণ্য/স্কিম মুছে ফেলা হয়েছে: ${record.name}",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, docPath)
        Result.failure(e)
    }
}

// -----------------------------------------------------------------------------
// Welfare Fund Management
// -----------------------------------------------------------------------------

suspend fun SocietyRepository.upsertWelfareTransaction(
    record: WelfareTransaction,
    clientMutationId: String = ""
): Result<String> {
    val docId = record.id.trim().ifBlank { "WLF-${System.currentTimeMillis()}" }.take(64)
    val docPath = "welfare_fund/$docId"
    return try {
        val adminUid = requireUserId()
        require(record.entryType in listOf("CONTRIBUTION", "GRANT")) { "অবৈধ কল্যাণ তহবিল ধরন।" }
        require(record.amount > 0.0 && record.amount <= 100_000_000.0) { "সঠিক টাকার পরিমাণ লিখুন।" }
        require(record.paymentMethod in SocietyConstants.PAYMENT_METHODS) { "অবৈধ পেমেন্ট মাধ্যম।" }
        require(record.purpose.trim().length in 2..300) { "বিবরণ/উদ্দেশ্য কমপক্ষে ২ অক্ষরের হতে হবে।" }

        val code = record.txCode.trim().ifBlank {
            BengaliFormatters.generateCode(if (record.entryType == "CONTRIBUTION") "WLC" else "WLG")
        }.take(40)
        val ref = db.collection("welfare_fund").document(docId)
        val snap = ref.get().await()

        val payload = mutableMapOf<String, Any>(
            "txCode" to code,
            "entryType" to record.entryType,
            "memberId" to record.memberId.trim().take(128),
            "memberName" to record.memberName.trim().take(100),
            "memberCode" to record.memberCode.trim().take(32),
            "amount" to record.amount,
            "paymentMethod" to record.paymentMethod,
            "entryDate" to record.entryDate.ifBlank { BengaliFormatters.todayIsoDate() }.take(20),
            "purpose" to record.purpose.trim().take(300),
            "recordedByName" to currentActorName().take(100),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (clientMutationId.isNotBlank()) {
            payload["clientMutationId"] = clientMutationId.take(128)
        }

        if (!snap.exists()) {
            payload["recordedBy"] = adminUid
            payload["createdAt"] = FieldValue.serverTimestamp()
            ref.set(payload).await()
        } else {
            payload["recordedBy"] = snap.getString("recordedBy")?.takeIf { it.isNotBlank() } ?: adminUid
            payload["createdAt"] = snap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            ref.update(payload).await()
        }

        writeActivityLog(
            action = if (record.entryType == "CONTRIBUTION") "WELFARE_CONTRIBUTION" else "WELFARE_GRANT",
            entityType = "welfare_fund",
            entityId = docId,
            details = "কল্যাণ তহবিল (${record.entryType}): ${BengaliFormatters.formatTaka(record.amount)} - ${record.purpose.trim()}",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(docId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.deleteWelfareTransaction(record: WelfareTransaction): Result<Unit> {
    val docPath = "welfare_fund/${record.id}"
    return try {
        requireUserId()
        db.collection("welfare_fund").document(record.id).delete().await()
        writeActivityLog(
            action = "WELFARE_DELETED",
            entityType = "welfare_fund",
            entityId = record.id,
            details = "কল্যাণ তহবিল এন্ট্রি মুছে ফেলা হয়েছে: ${record.txCode}",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, docPath)
        Result.failure(e)
    }
}

// -----------------------------------------------------------------------------
// Banking Management (Accounts & Transactional Deposits/Withdrawals)
// -----------------------------------------------------------------------------

suspend fun SocietyRepository.upsertBankAccount(
    record: BankAccountRecord,
    clientMutationId: String = ""
): Result<String> {
    val docId = record.id.trim().ifBlank { "BNK-${System.currentTimeMillis()}" }.take(64)
    val docPath = "bank_accounts/$docId"
    return try {
        val adminUid = requireUserId()
        require(record.bankName.trim().length in 2..120) { "ব্যাংকের নাম কমপক্ষে ২ অক্ষরের হতে হবে।" }
        require(record.accountNumber.trim().length in 4..50) { "অ্যাকাউন্ট নম্বর কমপক্ষে ৪ অক্ষরের হতে হবে।" }
        require(record.accountHolderName.trim().length in 2..100) { "হিসাবধারীর নাম কমপক্ষে ২ অক্ষরের হতে হবে।" }
        require(record.accountType in listOf("SAVINGS", "CURRENT", "FDR")) { "অবৈধ ব্যাংক হিসাবের ধরন।" }
        val code = record.accountCode.trim().ifBlank { BengaliFormatters.generateCode("BNK") }.take(40)
        val ref = db.collection("bank_accounts").document(docId)
        val snap = ref.get().await()

        val payload = mutableMapOf<String, Any>(
            "accountCode" to code,
            "bankName" to record.bankName.trim().take(120),
            "branchName" to record.branchName.trim().take(100),
            "accountNumber" to record.accountNumber.trim().take(50),
            "accountHolderName" to record.accountHolderName.trim().take(100),
            "accountType" to record.accountType,
            "currentBalance" to record.currentBalance.coerceIn(0.0, 1_000_000_000.0),
            "active" to record.active,
            "notes" to record.notes.trim().take(300),
            "updatedBy" to adminUid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (clientMutationId.isNotBlank()) {
            payload["clientMutationId"] = clientMutationId.take(128)
        }

        if (!snap.exists()) {
            payload["createdAt"] = FieldValue.serverTimestamp()
            ref.set(payload).await()
        } else {
            payload["createdAt"] = snap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            ref.update(payload).await()
        }

        writeActivityLog(
            action = if (!snap.exists()) "BANK_ACCOUNT_CREATED" else "BANK_ACCOUNT_UPDATED",
            entityType = "bank_accounts",
            entityId = docId,
            details = "ব্যাংক হিসাব: ${record.bankName.trim()} (${record.accountNumber.trim()})",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(docId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.deleteBankAccount(record: BankAccountRecord): Result<Unit> {
    val docPath = "bank_accounts/${record.id}"
    return try {
        requireUserId()
        db.collection("bank_accounts").document(record.id).delete().await()
        writeActivityLog(
            action = "BANK_ACCOUNT_DELETED",
            entityType = "bank_accounts",
            entityId = record.id,
            details = "ব্যাংক হিসাব মুছে ফেলা হয়েছে: ${record.bankName} (${record.accountNumber})",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.recordBankTransaction(
    account: BankAccountRecord,
    entryType: String,
    amount: Double,
    entryDate: String,
    referenceNumber: String,
    description: String,
    docIdOverride: String? = null,
    clientMutationId: String = ""
): Result<String> {
    val txId = docIdOverride?.trim()?.takeIf { it.isNotBlank() } ?: "BTX-${System.currentTimeMillis()}"
    val docPath = "bank_transactions/$txId"
    return try {
        val adminUid = requireUserId()
        require(entryType in listOf("DEPOSIT", "WITHDRAWAL")) { "অবৈধ ব্যাংক লেনদেনের ধরন।" }
        require(amount > 0.0 && amount <= 500_000_000.0) { "সঠিক টাকার পরিমাণ লিখুন।" }
        val txCode = BengaliFormatters.generateCode(if (entryType == "DEPOSIT") "BDP" else "BWD")
        val txRef = db.collection("bank_transactions").document(txId)
        val accRef = db.collection("bank_accounts").document(account.id)

        var alreadyExists = false
        db.runTransaction { tx ->
            if (!docIdOverride.isNullOrBlank() && tx.get(txRef).exists()) {
                alreadyExists = true
                return@runTransaction
            }
            val accSnap = tx.get(accRef)
            if (!accSnap.exists()) throw IllegalStateException("ব্যাংক হিসাব পাওয়া যায়নি।")
            val curBal = accSnap.getDouble("currentBalance") ?: 0.0
            val newBal = if (entryType == "DEPOSIT") {
                curBal + amount
            } else {
                if (curBal < amount) {
                    throw IllegalStateException("ব্যাংক হিসাবে পর্যাপ্ত ব্যালেন্স নেই (বর্তমান: ${BengaliFormatters.formatTaka(curBal)})।")
                }
                curBal - amount
            }

            val payload = mutableMapOf<String, Any>(
                "txCode" to txCode,
                "bankAccountId" to account.id,
                "bankName" to account.bankName.take(120),
                "accountNumber" to account.accountNumber.take(50),
                "entryType" to entryType,
                "amount" to amount,
                "entryDate" to entryDate.ifBlank { BengaliFormatters.todayIsoDate() }.take(20),
                "referenceNumber" to referenceNumber.trim().take(80),
                "description" to description.trim().take(300),
                "recordedBy" to adminUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (clientMutationId.isNotBlank()) {
                payload["clientMutationId"] = clientMutationId.take(128)
            }

            tx.set(txRef, payload)
            tx.update(
                accRef,
                mapOf(
                    "currentBalance" to newBal,
                    "updatedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        if (alreadyExists) return Result.success(txCode)

        writeActivityLog(
            action = if (entryType == "DEPOSIT") "BANK_DEPOSIT" else "BANK_WITHDRAWAL",
            entityType = "bank_transactions",
            entityId = txId,
            details = "${account.bankName} (${account.accountNumber}): $entryType ${BengaliFormatters.formatTaka(amount)}",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(txCode)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.deleteBankTransaction(tx: BankTransactionRecord): Result<Unit> {
    val docPath = "bank_transactions/${tx.id}"
    return try {
        requireUserId()
        db.collection("bank_transactions").document(tx.id).delete().await()
        writeActivityLog(
            action = "BANK_TX_DELETED",
            entityType = "bank_transactions",
            entityId = tx.id,
            details = "ব্যাংক লেনদেন মুছে ফেলা হয়েছে: ${tx.txCode}",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, docPath)
        Result.failure(e)
    }
}

// -----------------------------------------------------------------------------
// Staff Salary Payroll Management
// -----------------------------------------------------------------------------

suspend fun SocietyRepository.upsertStaffSalary(
    record: StaffSalaryRecord,
    clientMutationId: String = ""
): Result<String> {
    val docId = record.id.trim().ifBlank { "SAL-${System.currentTimeMillis()}" }.take(64)
    val docPath = "staff_salaries/$docId"
    return try {
        val adminUid = requireUserId()
        require(record.staffName.trim().length in 2..100) { "কর্মচারীর নাম কমপক্ষে ২ অক্ষরের হতে হবে।" }
        require(record.designation.trim().length in 2..100) { "পদবি কমপক্ষে ২ অক্ষরের হতে হবে।" }
        require(record.paymentMethod in SocietyConstants.PAYMENT_METHODS) { "অবৈধ পেমেন্ট মাধ্যম।" }
        val base = record.baseAmount.coerceIn(0.0, 100_000_000.0)
        val bonus = record.bonusAmount.coerceIn(0.0, 100_000_000.0)
        val deduction = record.deductionAmount.coerceIn(0.0, 100_000_000.0)
        val net = (base + bonus - deduction).coerceAtLeast(0.0)
        val code = record.salaryCode.trim().ifBlank { BengaliFormatters.generateCode("SAL") }.take(40)
        val safeStatus = if (record.status in listOf("PAID", "PENDING")) record.status else "PAID"
        val ref = db.collection("staff_salaries").document(docId)
        val snap = ref.get().await()

        val payload = mutableMapOf<String, Any>(
            "salaryCode" to code,
            "staffName" to record.staffName.trim().take(100),
            "designation" to record.designation.trim().take(100),
            "phone" to record.phone.trim().take(30),
            "salaryMonth" to record.salaryMonth.ifBlank { BengaliFormatters.currentYearMonth() }.take(20),
            "baseAmount" to base,
            "bonusAmount" to bonus,
            "deductionAmount" to deduction,
            "netAmount" to net,
            "paymentMethod" to record.paymentMethod,
            "paymentDate" to record.paymentDate.ifBlank { BengaliFormatters.todayIsoDate() }.take(20),
            "status" to safeStatus,
            "notes" to record.notes.trim().take(300),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (clientMutationId.isNotBlank()) {
            payload["clientMutationId"] = clientMutationId.take(128)
        }

        if (!snap.exists()) {
            payload["recordedBy"] = adminUid
            payload["createdAt"] = FieldValue.serverTimestamp()
            ref.set(payload).await()
        } else {
            payload["recordedBy"] = snap.getString("recordedBy")?.takeIf { it.isNotBlank() } ?: adminUid
            payload["createdAt"] = snap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            ref.update(payload).await()
        }

        writeActivityLog(
            action = if (!snap.exists()) "SALARY_CREATED" else "SALARY_UPDATED",
            entityType = "staff_salaries",
            entityId = docId,
            details = "বেতন (${record.salaryMonth}): ${record.staffName.trim()} - নিট ${BengaliFormatters.formatTaka(net)} ($safeStatus)",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(docId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.deleteStaffSalary(record: StaffSalaryRecord): Result<Unit> {
    val docPath = "staff_salaries/${record.id}"
    return try {
        requireUserId()
        db.collection("staff_salaries").document(record.id).delete().await()
        writeActivityLog(
            action = "SALARY_DELETED",
            entityType = "staff_salaries",
            entityId = record.id,
            details = "বেতন রেকর্ড মুছে ফেলা হয়েছে: ${record.staffName} (${record.salaryMonth})",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, docPath)
        Result.failure(e)
    }
}

// -----------------------------------------------------------------------------
// Audited Financial Adjustment (Immutable Adjustment Ledger + Atomic Balance Fix)
// -----------------------------------------------------------------------------

suspend fun SocietyRepository.createFinancialAdjustment(
    member: Member,
    targetBucket: String,
    direction: String,
    amount: Double,
    reason: String,
    adjustedDate: String,
    docIdOverride: String? = null,
    clientMutationId: String = ""
): Result<String> {
    val docId = docIdOverride?.trim()?.takeIf { it.isNotBlank() } ?: "ADJ-${System.currentTimeMillis()}"
    val docPath = "financial_adjustments/$docId"
    return try {
        val adminUid = requireUserId()
        require(targetBucket in listOf("SAVINGS", "LOAN_TAKEN", "LOAN_REPAID")) { "অবৈধ সংশোধনের খাত।" }
        require(direction in listOf("INCREASE", "DECREASE")) { "অবৈধ সংশোধনের দিক।" }
        require(amount > 0.0 && amount <= 100_000_000.0) { "সঠিক টাকার পরিমাণ লিখুন।" }
        require(reason.trim().length in 3..300) { "অডিটের জন্য কমপক্ষে ৩ অক্ষরের কারণ লিখুন।" }

        val adjCode = BengaliFormatters.generateCode("ADJ")
        val adjRef = db.collection("financial_adjustments").document(docId)
        val memberRef = db.collection("members").document(member.id)

        var alreadyExists = false
        db.runTransaction { tx ->
            if (!docIdOverride.isNullOrBlank() && tx.get(adjRef).exists()) {
                alreadyExists = true
                return@runTransaction
            }
            val memberSnap = tx.get(memberRef)
            if (!memberSnap.exists()) throw IllegalStateException("সদস্য প্রোফাইল পাওয়া যায়নি।")

            val signed = if (direction == "DECREASE") -amount else amount
            val bucketField = when (targetBucket) {
                "LOAN_TAKEN" -> "totalLoanTaken"
                "LOAN_REPAID" -> "totalLoanRepaid"
                else -> "totalSavings"
            }
            val currentVal = memberSnap.getDouble(bucketField) ?: 0.0
            val nextVal = (currentVal + signed).coerceAtLeast(0.0)

            val payload = mutableMapOf<String, Any>(
                "adjustmentCode" to adjCode,
                "memberId" to member.id,
                "memberUserId" to member.userId,
                "memberName" to member.name.take(100),
                "memberCode" to member.memberCode.take(32),
                "targetBucket" to targetBucket,
                "direction" to direction,
                "amount" to amount,
                "reason" to reason.trim().take(300),
                "adjustedDate" to adjustedDate.ifBlank { BengaliFormatters.todayIsoDate() }.take(20),
                "approvedBy" to adminUid,
                "approvedByName" to currentActorName().take(100),
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (clientMutationId.isNotBlank()) {
                payload["clientMutationId"] = clientMutationId.take(128)
            }

            tx.set(adjRef, payload)
            tx.update(
                memberRef,
                mapOf(
                    bucketField to nextVal,
                    "updatedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        if (alreadyExists) return Result.success(adjCode)

        writeActivityLog(
            action = "FINANCIAL_ADJUSTMENT",
            entityType = "financial_adjustments",
            entityId = docId,
            details = "${member.name} (${member.memberCode}) - ${BengaliFormatters.adjustmentBucketLabel(targetBucket)} " +
                "${if (direction == "DECREASE") "হ্রাস" else "বৃদ্ধি"} ${BengaliFormatters.formatTaka(amount)} | কারণ: ${reason.trim()}",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(adjCode)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, docPath)
        Result.failure(e)
    }
}

// -----------------------------------------------------------------------------
// Offline Conflict Detection Helper
// -----------------------------------------------------------------------------

suspend fun SocietyRepository.getServerUpdatedAtMillis(
    collectionName: String,
    docId: String
): Pair<Long, String> {
    if (collectionName.isBlank() || docId.isBlank()) return 0L to ""
    return runCatching {
        val snap = db.collection(collectionName).document(docId).get(Source.SERVER).await()
        if (!snap.exists()) return 0L to ""
        val updatedAtMs = snap.getTimestamp("updatedAt")?.toDate()?.time
            ?: snap.getTimestamp("createdAt")?.toDate()?.time
            ?: 0L
        val json = JSONObject().apply {
            snap.data?.forEach { (k, v) ->
                when (v) {
                    is Timestamp -> put(k, v.toDate().time)
                    else -> put(k, v)
                }
            }
        }.toString()
        updatedAtMs to json
    }.getOrDefault(0L to "")
}

// -----------------------------------------------------------------------------
// Digital Money Ledger Custom / Other Entries (Admin CRUD + Real-Time Sync)
// -----------------------------------------------------------------------------

fun SocietyRepository.observeMemberLedgerEntries(
    isAdmin: Boolean,
    uid: String
): Flow<List<MemberLedgerEntry>> {
    val path = "member_ledger_entries"
    val query = if (isAdmin) {
        db.collection(path)
    } else {
        db.collection(path).whereEqualTo("memberUserId", uid)
    }
    return query.snapshots()
        .map { snap ->
            snap.toObjects(MemberLedgerEntry::class.java, estimate)
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .resilientStream(OperationType.LIST, path)
}

suspend fun SocietyRepository.upsertMemberLedgerEntryByAdmin(
    existingEntry: MemberLedgerEntry?,
    member: Member,
    entryKind: String,
    direction: String,
    amount: Double,
    paymentMethod: String,
    entryDate: String,
    description: String,
    referenceId: String,
    editReason: String = ""
): Result<String> {
    val cleanKind = entryKind.trim().uppercase().ifBlank { "OTHER" }
    val cleanDir = direction.trim().uppercase().ifBlank { "CREDIT" }
    val cleanMethod = paymentMethod.trim().uppercase().ifBlank { "CASH" }.take(24)
    val cleanDate = entryDate.trim().ifBlank { BengaliFormatters.todayIsoDate() }.take(20)
    val cleanDesc = description.trim().take(300)
    val cleanRef = referenceId.trim().take(60)
    val roundedAmt = SavingsLoanReconciliation.round2(amount)

    val entryCode = existingEntry?.entryCode?.takeIf { it.isNotBlank() }
        ?: existingEntry?.id?.takeIf { it.isNotBlank() }
        ?: BengaliFormatters.generateCode("LDG")
    val docId = existingEntry?.id?.takeIf { it.isNotBlank() } ?: entryCode
    val docPath = "member_ledger_entries/$docId"

    return try {
        val adminUid = requireUserId()
        val actorName = currentActorName().take(100).ifBlank { "সুপার এডমিন" }
        require(member.id.isNotBlank()) { "সদস্য নির্বাচন করুন।" }
        require(cleanKind in listOf("DEPOSIT", "WITHDRAWAL", "INSTALLMENT", "LOAN", "OTHER")) { "অবৈধ লেনদেনের ধরন।" }
        require(cleanDir in listOf("CREDIT", "DEBIT")) { "অবৈধ হিসাবের দিক।" }
        require(roundedAmt > 0.0 && roundedAmt <= 100_000_000.0) { "সঠিক টাকার পরিমাণ লিখুন।" }
        require(cleanMethod in SocietyConstants.PAYMENT_METHODS) { "অবৈধ পেমেন্ট মাধ্যম।" }
        require(cleanDate.length in 4..20) { "সঠিক তারিখ লিখুন (YYYY-MM-DD)।" }
        require(cleanDesc.length >= 2) { "বিবরণ কমপক্ষে ২ অক্ষরের লিখুন।" }

        val ref = db.collection("member_ledger_entries").document(docId)
        val snap = ref.get().await()
        val safeMemberName = member.name.trim().ifBlank { "সদস্য" }.take(100)
        val safeMemberCode = member.memberCode.trim().let { if (it.length >= 2) it else "BMAS-MEM" }.take(32)

        if (!snap.exists()) {
            val payload = hashMapOf<String, Any>(
                "entryCode" to entryCode.take(48),
                "memberId" to member.id,
                "memberUserId" to member.userId.trim().take(128),
                "memberName" to safeMemberName,
                "memberCode" to safeMemberCode,
                "entryKind" to cleanKind,
                "direction" to cleanDir,
                "amount" to roundedAmt,
                "paymentMethod" to cleanMethod,
                "entryDate" to cleanDate,
                "description" to cleanDesc,
                "referenceId" to cleanRef,
                "recordedBy" to adminUid,
                "recordedByName" to actorName,
                "updatedBy" to adminUid,
                "updatedByName" to actorName,
                "editHistory" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            writeActivityLog(
                action = "LEDGER_ENTRY_CREATED",
                entityType = "member_ledger_entries",
                entityId = docId,
                details = "${safeMemberName} ($safeMemberCode) খাতা এন্ট্রি (${if (cleanDir == "CREDIT") "জমা" else "উত্তোলন"}): ${BengaliFormatters.formatTaka(roundedAmt)} • $cleanDesc",
                actorRole = "SUPER_ADMIN"
            )
        } else {
            val prevAmount = snap.getDouble("amount") ?: existingEntry?.amount ?: 0.0
            val prevDir = snap.getString("direction").orEmpty().ifBlank { existingEntry?.direction ?: "CREDIT" }
            val prevDesc = snap.getString("description").orEmpty().ifBlank { existingEntry?.description.orEmpty() }
            val prevDate = snap.getString("entryDate").orEmpty().ifBlank { existingEntry?.entryDate.orEmpty() }
            @Suppress("UNCHECKED_CAST")
            val oldHistory = (snap.get("editHistory") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
            val auditLine = buildString {
                append(BengaliFormatters.todayIsoDate())
                append(" ($actorName): ")
                append("${if (prevDir == "CREDIT") "জমা" else "উত্তোলন"} ${BengaliFormatters.formatTaka(prevAmount)}")
                append(" -> ")
                append("${if (cleanDir == "CREDIT") "জমা" else "উত্তোলন"} ${BengaliFormatters.formatTaka(roundedAmt)}")
                if (prevDate != cleanDate) append(" | তারিখ: $prevDate->$cleanDate")
                if (prevDesc != cleanDesc) append(" | বিবরণ পরিবর্তিত")
                if (editReason.isNotBlank()) append(" (${editReason.trim().take(80)})")
            }.take(240)
            val updatedHistory = (oldHistory + auditLine).takeLast(20)

            val updates = hashMapOf<String, Any>(
                "entryKind" to cleanKind,
                "direction" to cleanDir,
                "amount" to roundedAmt,
                "paymentMethod" to cleanMethod,
                "entryDate" to cleanDate,
                "description" to cleanDesc,
                "referenceId" to cleanRef,
                "updatedBy" to adminUid,
                "updatedByName" to actorName,
                "editHistory" to updatedHistory,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.update(updates).await()
            writeActivityLog(
                action = "LEDGER_ENTRY_UPDATED",
                entityType = "member_ledger_entries",
                entityId = docId,
                details = "খাতা এন্ট্রি সম্পাদনা ($entryCode, $safeMemberName): $auditLine".take(450),
                actorRole = "SUPER_ADMIN"
            )
        }
        Result.success(docId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.deleteMemberLedgerEntryByAdmin(
    entry: MemberLedgerEntry
): Result<Unit> {
    val docPath = "member_ledger_entries/${entry.id}"
    return try {
        requireUserId()
        require(entry.id.isNotBlank()) { "খাতা এন্ট্রির আইডি পাওয়া যায়নি।" }
        db.collection("member_ledger_entries").document(entry.id).delete().await()
        writeActivityLog(
            action = "LEDGER_ENTRY_DELETED",
            entityType = "member_ledger_entries",
            entityId = entry.id,
            details = "খাতা এন্ট্রি মুছে ফেলা হয়েছে (${entry.memberName} [${entry.memberCode}]): ${if (entry.direction == "CREDIT") "জমা" else "উত্তোলন"} ${BengaliFormatters.formatTaka(entry.amount)} • ${entry.description}".take(450),
            actorRole = "SUPER_ADMIN"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, docPath)
        Result.failure(e)
    }
}

// -----------------------------------------------------------------------------
// Admin-Managed Savings & Profit Plans (Admin CRUD + 4 Audience Targeting + Notifications)
// -----------------------------------------------------------------------------

data class ResolvedSavingsPlanAudience(
    val audienceType: String,
    val targetMemberIds: List<String>,
    val targetMemberUids: List<String>,
    val targetMemberCodes: List<String>,
    val targetMemberNames: List<String>,
    val targetGroupId: String,
    val targetGroupName: String,
    val publishedAudienceKeys: List<String>,
    val resolvedRecipients: List<Member>
)

object SavingsPlanAudienceHelper {

    fun normalizeAudienceType(raw: String): String {
        val clean = raw.trim().uppercase()
        return if (clean in SocietyConstants.SAVINGS_PLAN_AUDIENCE_TYPES) clean else "ALL"
    }

    fun resolveAudience(
        audienceType: String,
        selectedMemberIds: List<String>,
        targetGroupId: String,
        targetGroupName: String,
        allMembers: List<Member>,
        allAreas: List<AreaRecord>,
        published: Boolean
    ): ResolvedSavingsPlanAudience {
        val cleanType = normalizeAudienceType(audienceType)
        val nonAdminMembers = allMembers.filter { !it.role.equals("SUPER_ADMIN", ignoreCase = true) }

        return when (cleanType) {
            "ALL" -> {
                ResolvedSavingsPlanAudience(
                    audienceType = "ALL",
                    targetMemberIds = emptyList(),
                    targetMemberUids = emptyList(),
                    targetMemberCodes = emptyList(),
                    targetMemberNames = emptyList(),
                    targetGroupId = "",
                    targetGroupName = "",
                    publishedAudienceKeys = if (published) listOf("ALL") else emptyList(),
                    resolvedRecipients = nonAdminMembers.filter { it.userId.isNotBlank() }
                )
            }
            "SINGLE_MEMBER", "SELECTED_MEMBERS" -> {
                val idSet = selectedMemberIds.map { it.trim() }.filter { it.isNotBlank() }.toSet()
                val matched = nonAdminMembers.filter { it.id in idSet || (it.userId.isNotBlank() && it.userId in idSet) }
                    .let { if (cleanType == "SINGLE_MEMBER") it.take(1) else it }
                    .take(250)
                val uids = matched.mapNotNull { it.userId.trim().takeIf { u -> u.isNotBlank() } }.distinct().take(490)
                ResolvedSavingsPlanAudience(
                    audienceType = cleanType,
                    targetMemberIds = matched.map { it.id }.distinct(),
                    targetMemberUids = uids,
                    targetMemberCodes = matched.map { it.memberCode.take(32) },
                    targetMemberNames = matched.map { it.name.take(80) },
                    targetGroupId = "",
                    targetGroupName = "",
                    publishedAudienceKeys = if (published) uids else emptyList(),
                    resolvedRecipients = matched.filter { it.userId.isNotBlank() }
                )
            }
            "GROUP" -> {
                val cleanGroupId = targetGroupId.trim().take(64)
                val areaMatch = allAreas.firstOrNull { it.id == cleanGroupId || it.name == targetGroupName.trim() }
                val resolvedGroupId = (areaMatch?.id ?: cleanGroupId).take(64)
                val resolvedGroupName = (areaMatch?.name ?: targetGroupName.trim()).take(100)
                val matched = nonAdminMembers.filter { m ->
                    (resolvedGroupId.isNotBlank() && m.areaId == resolvedGroupId) ||
                        (resolvedGroupName.isNotBlank() && m.areaName.equals(resolvedGroupName, ignoreCase = true))
                }.take(490)
                val uids = matched.mapNotNull { it.userId.trim().takeIf { u -> u.isNotBlank() } }.distinct().take(490)
                ResolvedSavingsPlanAudience(
                    audienceType = "GROUP",
                    targetMemberIds = matched.map { it.id }.distinct().take(250),
                    targetMemberUids = uids,
                    targetMemberCodes = matched.map { it.memberCode.take(32) }.take(250),
                    targetMemberNames = matched.map { it.name.take(80) }.take(250),
                    targetGroupId = resolvedGroupId,
                    targetGroupName = resolvedGroupName,
                    publishedAudienceKeys = if (published) uids else emptyList(),
                    resolvedRecipients = matched.filter { it.userId.isNotBlank() }
                )
            }
            else -> resolveAudience("ALL", emptyList(), "", "", allMembers, allAreas, published)
        }
    }

    fun isPlanVisibleToMember(plan: SavingsProfitPlan, uid: String, memberId: String = "", memberAreaId: String = ""): Boolean {
        if (!plan.published) return false
        val type = normalizeAudienceType(plan.audienceType)
        if ("ALL" in plan.publishedAudienceKeys) return true
        if (uid.isNotBlank() && uid in plan.publishedAudienceKeys) return true
        return when (type) {
            "ALL" -> plan.publishedAudienceKeys.isEmpty() || "ALL" in plan.publishedAudienceKeys
            "SINGLE_MEMBER", "SELECTED_MEMBERS" ->
                (uid.isNotBlank() && uid in plan.targetMemberUids) || (memberId.isNotBlank() && memberId in plan.targetMemberIds)
            "GROUP" ->
                (uid.isNotBlank() && uid in plan.targetMemberUids) ||
                    (memberId.isNotBlank() && memberId in plan.targetMemberIds) ||
                    (memberAreaId.isNotBlank() && plan.targetGroupId == memberAreaId)
            else -> false
        }
    }

    fun audienceSummaryBn(plan: SavingsProfitPlan): String {
        return when (normalizeAudienceType(plan.audienceType)) {
            "ALL" -> "সকল সদস্য"
            "SINGLE_MEMBER" -> {
                val first = plan.targetMemberNames.firstOrNull()?.takeIf { it.isNotBlank() }
                val code = plan.targetMemberCodes.firstOrNull()?.takeIf { it.isNotBlank() }
                if (first != null && code != null) "নির্দিষ্ট সদস্য: $first ($code)"
                else if (first != null) "নির্দিষ্ট সদস্য: $first"
                else "নির্দিষ্ট একজন সদস্য"
            }
            "SELECTED_MEMBERS" -> {
                val count = maxOf(plan.targetMemberIds.size, plan.targetMemberNames.size)
                val preview = plan.targetMemberNames.take(2).joinToString(", ")
                if (preview.isNotBlank() && count > 2) {
                    "$preview সহ ${BengaliFormatters.formatCount(count)} জন"
                } else if (preview.isNotBlank()) {
                    "নির্বাচিত (${BengaliFormatters.formatCount(count)} জন): $preview"
                } else {
                    "নির্বাচিত ${BengaliFormatters.formatCount(count)} জন সদস্য"
                }
            }
            "GROUP" -> {
                val grp = plan.targetGroupName.ifBlank { "নির্দিষ্ট গ্রুপ/এলাকা" }
                "গ্রুপ/এলাকা: $grp (${BengaliFormatters.formatCount(maxOf(plan.targetMemberIds.size, plan.targetMemberUids.size))} জন)"
            }
            else -> "সকল সদস্য"
        }
    }
}

fun SocietyRepository.observeSavingsProfitPlans(isAdmin: Boolean, uid: String): Flow<List<SavingsProfitPlan>> {
    val path = "savings_profit_plans"
    if (isAdmin) {
        return db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(SavingsProfitPlan::class.java, estimate)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }
    val publicFlow = db.collection(path)
        .whereArrayContains("publishedAudienceKeys", "ALL")
        .snapshots()
        .map { it.toObjects(SavingsProfitPlan::class.java, estimate) }
        .resilientStream(OperationType.LIST, path)
        .onStart { emit(emptyList()) }
    val targetedFlow = db.collection(path)
        .whereArrayContains("publishedAudienceKeys", uid)
        .snapshots()
        .map { it.toObjects(SavingsProfitPlan::class.java, estimate) }
        .resilientStream(OperationType.LIST, path)
        .onStart { emit(emptyList()) }

    return combine(publicFlow, targetedFlow) { pubList, targetedList ->
        (pubList + targetedList)
            .distinctBy { it.id }
            .filter { it.published }
            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
    }.resilientStream(OperationType.LIST, path)
}

suspend fun SocietyRepository.backfillLegacySavingsPlansAudienceKeysIfNeeded(plans: List<SavingsProfitPlan>) {
    val legacyPlans = plans.filter { it.published && it.publishedAudienceKeys.isEmpty() && SavingsPlanAudienceHelper.normalizeAudienceType(it.audienceType) == "ALL" }
    if (legacyPlans.isEmpty()) return
    runCatching {
        val batch = db.batch()
        legacyPlans.take(50).forEach { plan ->
            batch.update(
                db.collection("savings_profit_plans").document(plan.id),
                mapOf(
                    "audienceType" to "ALL",
                    "publishedAudienceKeys" to listOf("ALL"),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()
    }
}

private suspend fun SocietyRepository.dispatchSavingsPlanNotifications(
    planId: String,
    planName: String,
    monthlySavings: Double,
    durationDisplayBn: String,
    primaryRatePercent: Double,
    audience: ResolvedSavingsPlanAudience
) {
    val rateStr = SavingsProfitCalculator.formatPercentBn(primaryRatePercent)
    val title = "নতুন সঞ্চয় ও মুনাফার পরিকল্পনা প্রকাশিত"
    val body = "$planName — মাসিক ${BengaliFormatters.formatTaka(monthlySavings)}, মেয়াদ $durationDisplayBn, লাভের হার $rateStr। ট্যাপ করে বিস্তারিত টেবিল দেখুন।"

    if (audience.audienceType == "ALL") {
        runCatching {
            sendNotificationInternal(
                title = title,
                message = body,
                targetType = "ALL",
                targetUserId = "ALL",
                targetMemberName = "সকল সদস্য",
                category = "SAVINGS_PLAN",
                deepLinkType = "SAVINGS_PLAN",
                deepLinkId = planId
            )
        }
    } else {
        audience.resolvedRecipients.take(100).forEach { member ->
            runCatching {
                sendNotificationInternal(
                    title = title,
                    message = body,
                    targetType = "MEMBER",
                    targetUserId = member.userId,
                    targetMemberName = member.name,
                    category = "SAVINGS_PLAN",
                    deepLinkType = "SAVINGS_PLAN",
                    deepLinkId = planId
                )
            }
        }
    }
}

suspend fun SocietyRepository.upsertSavingsProfitPlanByAdmin(
    existingPlan: SavingsProfitPlan?,
    planName: String,
    monthlySavings: Double,
    durationValue: Int,
    durationUnit: String,
    profitRatePercent: Double,
    additionalRates: List<Double>,
    notes: String,
    publishImmediately: Boolean,
    audienceType: String = existingPlan?.audienceType ?: "ALL",
    selectedMemberIds: List<String> = existingPlan?.targetMemberIds ?: emptyList(),
    targetGroupId: String = existingPlan?.targetGroupId ?: "",
    targetGroupName: String = existingPlan?.targetGroupName ?: "",
    allMembers: List<Member> = emptyList(),
    allAreas: List<AreaRecord> = emptyList()
): Result<String> {
    val cleanName = planName.trim().take(120)
    val cleanUnit = if (durationUnit.trim().equals("MONTHS", ignoreCase = true)) "MONTHS" else "YEARS"
    val cleanNotes = notes.trim().take(400)
    val unitEnum = if (cleanUnit == "MONTHS") SavingsDurationUnit.MONTHS else SavingsDurationUnit.YEARS

    val planCode = existingPlan?.planCode?.takeIf { it.isNotBlank() }
        ?: existingPlan?.id?.takeIf { it.isNotBlank() }
        ?: BengaliFormatters.generateCode("SPP")
    val docId = existingPlan?.id?.takeIf { it.isNotBlank() } ?: planCode
    val docPath = "savings_profit_plans/$docId"

    return try {
        val adminUid = requireUserId()
        val actorName = currentActorName().take(100).ifBlank { "সুপার এডমিন" }
        require(cleanName.length >= 2) { "পরিকল্পনার নাম কমপক্ষে ২ অক্ষরের লিখুন।" }
        require(monthlySavings > 0.0 && monthlySavings <= 100_000_000.0) { "সঠিক মাসিক সঞ্চয়ের পরিমাণ লিখুন।" }
        if (cleanUnit == "YEARS") {
            require(durationValue in 1..100) { "মেয়াদ ১ থেকে ১০০ বছরের মধ্যে লিখুন।" }
        } else {
            require(durationValue in 1..1200) { "মেয়াদ ১ থেকে ১,২০০ মাসের মধ্যে লিখুন।" }
        }
        require(profitRatePercent > 0.0 && profitRatePercent <= 200.0) { "লাভের হার ০.০১% থেকে ২০০%-এর মধ্যে হতে হবে।" }

        val normalizedAudience = SavingsPlanAudienceHelper.normalizeAudienceType(audienceType)
        if (normalizedAudience == "SINGLE_MEMBER" || normalizedAudience == "SELECTED_MEMBERS") {
            require(selectedMemberIds.any { it.isNotBlank() }) { "অন্তত একজন সদস্য নির্বাচন করুন।" }
        } else if (normalizedAudience == "GROUP") {
            require(targetGroupId.isNotBlank() || targetGroupName.isNotBlank()) { "একটি গ্রুপ বা এলাকা নির্বাচন করুন।" }
        }

        val resolvedAudience = SavingsPlanAudienceHelper.resolveAudience(
            audienceType = normalizedAudience,
            selectedMemberIds = selectedMemberIds,
            targetGroupId = targetGroupId,
            targetGroupName = targetGroupName,
            allMembers = allMembers,
            allAreas = allAreas,
            published = publishImmediately
        )

        val cleanedExtraRates = additionalRates
            .filter { !it.isNaN() && !it.isInfinite() && it > 0.0 && it <= 200.0 }
            .filter { kotlin.math.abs(it - profitRatePercent) >= 0.001 }
            .distinctBy { ((it * 100.0).toLong()) }
            .take(5)

        val computed = SavingsProfitCalculator.computePlanMetrics(
            monthlySavings = monthlySavings,
            durationValue = durationValue,
            durationUnit = unitEnum,
            primaryRatePercent = profitRatePercent,
            additionalRates = cleanedExtraRates
        )
        val statusStr = if (publishImmediately) "PUBLISHED" else "UNPUBLISHED"

        val ref = db.collection("savings_profit_plans").document(docId)
        val wasAlreadyPublished = existingPlan?.published == true
        val isNewDoc = existingPlan == null
        val snapExists = if (isNewDoc) {
            runCatching { ref.get(Source.CACHE).await().exists() }.getOrDefault(false)
        } else {
            true
        }

        if (!snapExists) {
            val payload = hashMapOf<String, Any>(
                "planCode" to planCode.take(48),
                "planName" to cleanName,
                "monthlySavings" to computed.monthlySavings,
                "durationValue" to computed.durationValue,
                "durationUnit" to cleanUnit,
                "totalMonths" to computed.totalMonths,
                "totalPrincipal" to computed.totalPrincipal,
                "profitRatePercent" to computed.primaryRatePercent,
                "profitAmount" to computed.primaryProfitAmount,
                "totalMaturityAmount" to computed.primaryMaturityAmount,
                "additionalRates" to computed.rateTiers.drop(1).map { it.ratePercent },
                "notes" to cleanNotes,
                "audienceType" to resolvedAudience.audienceType,
                "targetMemberIds" to resolvedAudience.targetMemberIds,
                "targetMemberUids" to resolvedAudience.targetMemberUids,
                "targetMemberCodes" to resolvedAudience.targetMemberCodes,
                "targetMemberNames" to resolvedAudience.targetMemberNames,
                "targetGroupId" to resolvedAudience.targetGroupId,
                "targetGroupName" to resolvedAudience.targetGroupName,
                "publishedAudienceKeys" to resolvedAudience.publishedAudienceKeys,
                "published" to publishImmediately,
                "status" to statusStr,
                "createdBy" to adminUid,
                "createdByName" to actorName,
                "updatedBy" to adminUid,
                "updatedByName" to actorName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            writeActivityLog(
                action = if (publishImmediately) "SAVINGS_PLAN_PUBLISHED" else "SAVINGS_PLAN_CREATED",
                entityType = "savings_profit_plans",
                entityId = docId,
                details = "সঞ্চয় ও মুনাফার পরিকল্পনা তৈরি: $cleanName • মাসিক ${BengaliFormatters.formatTaka(computed.monthlySavings)} • ${computed.durationDisplayBn} • ${SavingsProfitCalculator.formatPercentBn(computed.primaryRatePercent)} ($statusStr)".take(450),
                actorRole = "SUPER_ADMIN"
            )
            if (publishImmediately) {
                dispatchSavingsPlanNotifications(
                    planId = docId,
                    planName = cleanName,
                    monthlySavings = computed.monthlySavings,
                    durationDisplayBn = computed.durationDisplayBn,
                    primaryRatePercent = computed.primaryRatePercent,
                    audience = resolvedAudience
                )
            }
        } else {
            val updates = hashMapOf<String, Any>(
                "planName" to cleanName,
                "monthlySavings" to computed.monthlySavings,
                "durationValue" to computed.durationValue,
                "durationUnit" to cleanUnit,
                "totalMonths" to computed.totalMonths,
                "totalPrincipal" to computed.totalPrincipal,
                "profitRatePercent" to computed.primaryRatePercent,
                "profitAmount" to computed.primaryProfitAmount,
                "totalMaturityAmount" to computed.primaryMaturityAmount,
                "additionalRates" to computed.rateTiers.drop(1).map { it.ratePercent },
                "notes" to cleanNotes,
                "audienceType" to resolvedAudience.audienceType,
                "targetMemberIds" to resolvedAudience.targetMemberIds,
                "targetMemberUids" to resolvedAudience.targetMemberUids,
                "targetMemberCodes" to resolvedAudience.targetMemberCodes,
                "targetMemberNames" to resolvedAudience.targetMemberNames,
                "targetGroupId" to resolvedAudience.targetGroupId,
                "targetGroupName" to resolvedAudience.targetGroupName,
                "publishedAudienceKeys" to resolvedAudience.publishedAudienceKeys,
                "published" to publishImmediately,
                "status" to statusStr,
                "updatedBy" to adminUid,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.update(updates).await()
            writeActivityLog(
                action = "SAVINGS_PLAN_UPDATED",
                entityType = "savings_profit_plans",
                entityId = docId,
                details = "সঞ্চয় ও মুনাফার পরিকল্পনা সম্পাদনা: $cleanName • মাসিক ${BengaliFormatters.formatTaka(computed.monthlySavings)} • ${computed.durationDisplayBn} ($statusStr)".take(450),
                actorRole = "SUPER_ADMIN"
            )
            val audienceChanged = existingPlan != null && (
                existingPlan.audienceType != resolvedAudience.audienceType ||
                    existingPlan.targetMemberIds != resolvedAudience.targetMemberIds ||
                    existingPlan.targetGroupId != resolvedAudience.targetGroupId
                )
            if (publishImmediately && (!wasAlreadyPublished || audienceChanged)) {
                dispatchSavingsPlanNotifications(
                    planId = docId,
                    planName = cleanName,
                    monthlySavings = computed.monthlySavings,
                    durationDisplayBn = computed.durationDisplayBn,
                    primaryRatePercent = computed.primaryRatePercent,
                    audience = resolvedAudience
                )
            }
        }
        Result.success(docId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.setSavingsProfitPlanPublishedByAdmin(
    plan: SavingsProfitPlan,
    publish: Boolean,
    allMembers: List<Member> = emptyList(),
    allAreas: List<AreaRecord> = emptyList()
): Result<Unit> {
    val docPath = "savings_profit_plans/${plan.id}"
    return try {
        val adminUid = requireUserId()
        val actorName = currentActorName().take(100).ifBlank { "সুপার এডমিন" }
        require(plan.id.isNotBlank()) { "পরিকল্পনার আইডি পাওয়া যায়নি।" }
        val statusStr = if (publish) "PUBLISHED" else "UNPUBLISHED"
        val resolvedAudience = if (allMembers.isNotEmpty()) {
            SavingsPlanAudienceHelper.resolveAudience(
                audienceType = plan.audienceType,
                selectedMemberIds = plan.targetMemberIds,
                targetGroupId = plan.targetGroupId,
                targetGroupName = plan.targetGroupName,
                allMembers = allMembers,
                allAreas = allAreas,
                published = publish
            )
        } else {
            val cleanType = SavingsPlanAudienceHelper.normalizeAudienceType(plan.audienceType)
            val keys = when {
                !publish -> emptyList()
                cleanType == "ALL" -> listOf("ALL")
                else -> plan.targetMemberUids.distinct().take(490)
            }
            ResolvedSavingsPlanAudience(
                audienceType = cleanType,
                targetMemberIds = plan.targetMemberIds,
                targetMemberUids = plan.targetMemberUids,
                targetMemberCodes = plan.targetMemberCodes,
                targetMemberNames = plan.targetMemberNames,
                targetGroupId = plan.targetGroupId,
                targetGroupName = plan.targetGroupName,
                publishedAudienceKeys = keys,
                resolvedRecipients = emptyList()
            )
        }

        val updates = hashMapOf<String, Any>(
            "audienceType" to resolvedAudience.audienceType,
            "targetMemberIds" to resolvedAudience.targetMemberIds,
            "targetMemberUids" to resolvedAudience.targetMemberUids,
            "targetMemberCodes" to resolvedAudience.targetMemberCodes,
            "targetMemberNames" to resolvedAudience.targetMemberNames,
            "targetGroupId" to resolvedAudience.targetGroupId,
            "targetGroupName" to resolvedAudience.targetGroupName,
            "publishedAudienceKeys" to resolvedAudience.publishedAudienceKeys,
            "published" to publish,
            "status" to statusStr,
            "updatedBy" to adminUid,
            "updatedByName" to actorName,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("savings_profit_plans").document(plan.id).update(updates).await()
        writeActivityLog(
            action = if (publish) "SAVINGS_PLAN_PUBLISHED" else "SAVINGS_PLAN_UNPUBLISHED",
            entityType = "savings_profit_plans",
            entityId = plan.id,
            details = "${plan.planName}: অবস্থা পরিবর্তন -> $statusStr".take(450),
            actorRole = "SUPER_ADMIN"
        )
        if (publish && !plan.published) {
            val durationDisplayBn = SavingsProfitCalculator.formatPlanDurationBn(plan.durationValue, plan.durationUnit)
            dispatchSavingsPlanNotifications(
                planId = plan.id,
                planName = plan.planName,
                monthlySavings = plan.monthlySavings,
                durationDisplayBn = durationDisplayBn,
                primaryRatePercent = plan.profitRatePercent,
                audience = resolvedAudience
            )
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.deleteSavingsProfitPlanByAdmin(
    plan: SavingsProfitPlan
): Result<Unit> {
    val docPath = "savings_profit_plans/${plan.id}"
    return try {
        requireUserId()
        require(plan.id.isNotBlank()) { "পরিকল্পনার আইডি পাওয়া যায়নি।" }
        db.collection("savings_profit_plans").document(plan.id).delete().await()
        writeActivityLog(
            action = "SAVINGS_PLAN_DELETED",
            entityType = "savings_profit_plans",
            entityId = plan.id,
            details = "সঞ্চয় ও মুনাফার পরিকল্পনা মুছে ফেলা হয়েছে: ${plan.planName}".take(450),
            actorRole = "SUPER_ADMIN"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, docPath)
        Result.failure(e)
    }
}
