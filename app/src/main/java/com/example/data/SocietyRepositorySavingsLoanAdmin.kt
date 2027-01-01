package com.example.data

import com.example.util.BengaliFormatters
import com.example.util.PhoneAndInputValidator
import com.example.util.SavingsTermHelper
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

suspend fun SocietyRepository.editSavingsTransactionByAdmin(
    existingTx: SavingsTransaction,
    newMember: Member,
    newType: String,
    newAmount: Double,
    newPaymentMethod: String,
    newDepositDate: String,
    newTransactionCode: String,
    newDescription: String,
    newSavingsType: String = existingTx.savingsType,
    newDurationCount: Int = existingTx.durationCount,
    newStartDate: String = existingTx.startDate,
    newEndDate: String = existingTx.endDate
): Result<String> {
    val docPath = "savings_transactions/${existingTx.id}"
    return try {
        val adminUid = requireUserId()
        val cleanType = newType.trim().uppercase()
        val cleanMethod = newPaymentMethod.trim().uppercase()
        val cleanDate = SavingsTermHelper.normalizeIsoDate(newDepositDate).take(20)
        val cleanCode = newTransactionCode.trim().take(40)
        val cleanDesc = newDescription.trim().take(300)
        val roundedAmount = SavingsLoanReconciliation.round2(newAmount)
        val normalizedSavingsType = SavingsTermHelper.normalizeType(newSavingsType)
        val hasTerm = normalizedSavingsType.isNotEmpty() || newDurationCount > 0
        if (hasTerm) {
            require(normalizedSavingsType.isNotEmpty()) { "সঠিক সঞ্চয়ের ধরন নির্বাচন করুন।" }
            require(newDurationCount in SavingsTermHelper.MIN_DURATION..SavingsTermHelper.MAX_DURATION) {
                "সঞ্চয়ের মেয়াদ ১ বা তার বেশি ধনাত্মক পূর্ণসংখ্যা হতে হবে।"
            }
        }
        val cleanStartDate = if (normalizedSavingsType.isNotEmpty() && newDurationCount > 0) {
            val candidateStart = SavingsTermHelper.normalizeIsoDate(newStartDate).ifBlank { cleanDate }
            require(SavingsTermHelper.isValidIsoDate(candidateStart)) {
                "সঠিক শুরুর তারিখ লিখুন (YYYY-MM-DD)।"
            }
            candidateStart.take(20)
        } else {
            ""
        }
        val cleanEndDate = if (normalizedSavingsType.isNotEmpty() && newDurationCount > 0) {
            SavingsTermHelper.calculateEndDate(cleanStartDate, normalizedSavingsType, newDurationCount)
                .ifBlank { SavingsTermHelper.normalizeIsoDate(newEndDate).take(20) }
        } else {
            ""
        }
        val cleanUnit = if (normalizedSavingsType.isNotEmpty() && newDurationCount > 0) {
            SavingsTermHelper.unitForType(normalizedSavingsType)
        } else {
            ""
        }

        require(existingTx.id.isNotBlank()) { "লেনদেনের ডকুমেন্ট আইডি পাওয়া যায়নি।" }
        require(newMember.id.isNotBlank()) { "সদস্য নির্বাচন করুন।" }
        require(cleanType in listOf("DEPOSIT", "WITHDRAWAL")) { "অবৈধ লেনদেনের ধরন।" }
        require(roundedAmount > 0.0 && roundedAmount <= 100_000_000.0) { "সঠিক টাকার পরিমাণ লিখুন।" }
        require(cleanMethod in SocietyConstants.PAYMENT_METHODS) { "অবৈধ পেমেন্ট মাধ্যম।" }
        require(cleanDate.length in 4..20) { "সঠিক তারিখ লিখুন (YYYY-MM-DD)।" }
        require(PhoneAndInputValidator.isValidCustomCode(cleanCode)) {
            "সঠিক Transaction ID লিখুন (৩-৪০ অক্ষর, শুধু ইংরেজি বর্ণ, সংখ্যা, '-' বা '_')।"
        }

        val isMfsBacked = SavingsLoanReconciliation.isOnlineMfsBackedSavings(
            transactionCode = existingTx.transactionCode,
            paymentRecordId = existingTx.paymentRecordId
        )
        if (isMfsBacked) {
            val restrictedChanged = newMember.id != existingTx.memberId ||
                cleanType != existingTx.type ||
                !SavingsLoanReconciliation.amountsEqual(roundedAmount, existingTx.amount) ||
                cleanMethod != existingTx.paymentMethod
            require(!restrictedChanged) {
                "অনলাইন MFS/গেটওয়ে পেমেন্টের মূল সদস্য, মাধ্যম বা পরিমাণ সরাসরি পরিবর্তন করা যাবে না। প্রয়োজনে 'রিভার্স / সমন্বয়' ব্যবহার করুন।"
            }
        }

        if (cleanCode != existingTx.transactionCode) {
            val conflict = hasFieldConflict("savings_transactions", "transactionCode", cleanCode, existingTx.id)
            require(!conflict) { "এই Savings Transaction ID ($cleanCode) আগেই ব্যবহৃত হয়েছে।" }
        }

        val txRef = db.collection("savings_transactions").document(existingTx.id)
        val safeMemberName = newMember.name.trim().ifBlank { "সদস্য" }.take(100)
        val safeMemberCode = newMember.memberCode.trim().let { if (it.length >= 2) it else "BMAS-MEM" }.take(32)
        val actorName = currentActorName().take(100).ifBlank { "সুপার এডমিন" }

        var oldTxCodeSnap = existingTx.transactionCode
        var oldMemberNameSnap = existingTx.memberName
        var oldAmountSnap = existingTx.amount
        var oldTypeSnap = existingTx.type
        var oldMethodSnap = existingTx.paymentMethod
        var oldDateSnap = existingTx.depositDate

        db.runTransaction { tx ->
            val txSnap = tx.get(txRef)
            if (!txSnap.exists()) throw IllegalStateException("সঞ্চয় লেনদেনটি ডাটাবেসে পাওয়া যায়নি।")

            val liveOldMemberId = txSnap.getString("memberId").orEmpty().ifBlank { existingTx.memberId }
            val liveOldType = txSnap.getString("type").orEmpty().ifBlank { existingTx.type }
            val liveOldAmount = txSnap.getDouble("amount") ?: existingTx.amount
            val liveOldTxCode = txSnap.getString("transactionCode").orEmpty().ifBlank { existingTx.transactionCode }
            val liveOldMemberName = txSnap.getString("memberName").orEmpty().ifBlank { existingTx.memberName }
            val liveOldMethod = txSnap.getString("paymentMethod").orEmpty().ifBlank { existingTx.paymentMethod }
            val liveOldDate = txSnap.getString("depositDate").orEmpty().ifBlank { existingTx.depositDate }
            val liveRecordedBy = txSnap.getString("recordedBy").orEmpty().ifBlank { adminUid }
            val liveRecordedByName = txSnap.getString("recordedByName").orEmpty().ifBlank { actorName }

            oldTxCodeSnap = liveOldTxCode
            oldMemberNameSnap = liveOldMemberName
            oldAmountSnap = liveOldAmount
            oldTypeSnap = liveOldType
            oldMethodSnap = liveOldMethod
            oldDateSnap = liveOldDate

            val sameMember = liveOldMemberId == newMember.id
            val oldMemberRef = db.collection("members").document(liveOldMemberId)
            val newMemberRef = db.collection("members").document(newMember.id)

            val oldMemberSnap = tx.get(oldMemberRef)
            val newMemberSnap = if (sameMember) oldMemberSnap else tx.get(newMemberRef)
            if (!newMemberSnap.exists()) throw IllegalStateException("নির্বাচিত সদস্য প্রোফাইল পাওয়া যায়নি।")

            if (sameMember) {
                val curSavings = oldMemberSnap.getDouble("totalSavings") ?: 0.0
                val nextSavings = SavingsLoanReconciliation.computeSameMemberSavingsBalanceAfterEdit(
                    currentSavings = curSavings,
                    oldType = liveOldType,
                    oldAmount = liveOldAmount,
                    newType = cleanType,
                    newAmount = roundedAmount
                )
                if (nextSavings < 0.0) {
                    throw IllegalStateException(
                        "এই পরিবর্তনের ফলে সদস্যের মোট সঞ্চয় ব্যালেন্স ঋণাত্মক (${BengaliFormatters.formatTaka(nextSavings)}) হয়ে যাবে।"
                    )
                }
                tx.update(
                    oldMemberRef,
                    mapOf(
                        "totalSavings" to nextSavings,
                        "updatedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val oldCurSavings = if (oldMemberSnap.exists()) oldMemberSnap.getDouble("totalSavings") ?: 0.0 else 0.0
                val newCurSavings = newMemberSnap.getDouble("totalSavings") ?: 0.0
                val (nextOldSavings, nextNewSavings) = SavingsLoanReconciliation.computeReassignedSavingsBalances(
                    oldMemberSavings = oldCurSavings,
                    newMemberSavings = newCurSavings,
                    oldType = liveOldType,
                    oldAmount = liveOldAmount,
                    newType = cleanType,
                    newAmount = roundedAmount
                )
                if (oldMemberSnap.exists() && nextOldSavings < 0.0) {
                    throw IllegalStateException(
                        "সদস্য পরিবর্তন করলে পূর্বের সদস্যের সঞ্চয় ব্যালেন্স ঋণাত্মক (${BengaliFormatters.formatTaka(nextOldSavings)}) হয়ে যাবে।"
                    )
                }
                if (nextNewSavings < 0.0) {
                    throw IllegalStateException(
                        "নতুন সদস্যের পর্যাপ্ত সঞ্চয় ব্যালেন্স নেই (ফলাফল: ${BengaliFormatters.formatTaka(nextNewSavings)})।"
                    )
                }
                if (oldMemberSnap.exists()) {
                    tx.update(
                        oldMemberRef,
                        mapOf(
                            "totalSavings" to nextOldSavings,
                            "updatedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                tx.update(
                    newMemberRef,
                    mapOf(
                        "totalSavings" to nextNewSavings,
                        "updatedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val txUpdates = mutableMapOf<String, Any>(
                "transactionCode" to cleanCode,
                "memberId" to newMember.id,
                "memberUserId" to newMember.userId.trim().take(128),
                "memberName" to safeMemberName,
                "memberCode" to safeMemberCode,
                "type" to cleanType,
                "amount" to roundedAmount,
                "paymentMethod" to cleanMethod,
                "depositDate" to cleanDate,
                "description" to cleanDesc,
                "recordedBy" to liveRecordedBy,
                "recordedByName" to liveRecordedByName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (normalizedSavingsType.isNotEmpty() && newDurationCount > 0 && cleanUnit.isNotEmpty()) {
                txUpdates["savingsType"] = normalizedSavingsType
                txUpdates["durationCount"] = newDurationCount
                txUpdates["durationUnit"] = cleanUnit
                txUpdates["startDate"] = cleanStartDate
                if (cleanEndDate.isNotBlank()) {
                    txUpdates["endDate"] = cleanEndDate
                } else if (txSnap.contains("endDate")) {
                    txUpdates["endDate"] = FieldValue.delete()
                }
            } else {
                if (txSnap.contains("savingsType")) txUpdates["savingsType"] = FieldValue.delete()
                if (txSnap.contains("durationCount")) txUpdates["durationCount"] = FieldValue.delete()
                if (txSnap.contains("durationUnit")) txUpdates["durationUnit"] = FieldValue.delete()
                if (txSnap.contains("startDate")) txUpdates["startDate"] = FieldValue.delete()
                if (txSnap.contains("endDate")) txUpdates["endDate"] = FieldValue.delete()
            }
            tx.update(txRef, txUpdates)
        }.await()

        val changes = buildList {
            if (oldMemberNameSnap != safeMemberName) add("সদস্য: $oldMemberNameSnap -> $safeMemberName")
            if (oldTypeSnap != cleanType) add("ধরন: $oldTypeSnap -> $cleanType")
            if (!SavingsLoanReconciliation.amountsEqual(oldAmountSnap, roundedAmount)) {
                add("পরিমাণ: ${BengaliFormatters.formatTaka(oldAmountSnap)} -> ${BengaliFormatters.formatTaka(roundedAmount)}")
            }
            if (oldMethodSnap != cleanMethod) add("মাধ্যম: $oldMethodSnap -> $cleanMethod")
            if (oldDateSnap != cleanDate) add("তারিখ: $oldDateSnap -> $cleanDate")
            if (oldTxCodeSnap != cleanCode) add("TX: $oldTxCodeSnap -> $cleanCode")
        }.ifEmpty { listOf("বিবরণ হালনাগাদ") }

        writeActivityLog(
            action = "SAVINGS_EDITED_BY_ADMIN",
            entityType = "savings_transactions",
            entityId = existingTx.id,
            details = SavingsLoanReconciliation.formatAuditDetails(
                prefix = "সঞ্চয় সম্পাদনা ($safeMemberName [$cleanCode])",
                changes = changes
            ),
            actorRole = "SUPER_ADMIN"
        )
        Result.success(cleanCode)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.deleteSavingsTransactionByAdmin(
    txRecord: SavingsTransaction
): Result<Unit> {
    val docPath = "savings_transactions/${txRecord.id}"
    return try {
        val adminUid = requireUserId()
        require(txRecord.id.isNotBlank()) { "লেনদেনের ডকুমেন্ট আইডি পাওয়া যায়নি।" }
        require(
            !SavingsLoanReconciliation.isOnlineMfsBackedSavings(
                transactionCode = txRecord.transactionCode,
                paymentRecordId = txRecord.paymentRecordId
            )
        ) {
            "অনলাইন bKash/Nagad/Rocket পেমেন্টের মূল রেকর্ড মুছে ফেলা যাবে না। প্রয়োজনে 'রিভার্স / সমন্বয়' ব্যবহার করুন।"
        }

        val txRef = db.collection("savings_transactions").document(txRecord.id)
        var deletedMemberName = txRecord.memberName
        var deletedMemberCode = txRecord.memberCode
        var deletedTxCode = txRecord.transactionCode
        var deletedType = txRecord.type
        var deletedAmount = txRecord.amount
        var deletedDate = txRecord.depositDate

        db.runTransaction { tx ->
            val txSnap = tx.get(txRef)
            if (!txSnap.exists()) throw IllegalStateException("সঞ্চয় লেনদেনটি আগেই মুছে ফেলা হয়েছে বা পাওয়া যায়নি।")

            val liveMemberId = txSnap.getString("memberId").orEmpty().ifBlank { txRecord.memberId }
            val livePaymentRecId = txSnap.getString("paymentRecordId").orEmpty()
            deletedTxCode = txSnap.getString("transactionCode").orEmpty().ifBlank { txRecord.transactionCode }
            if (SavingsLoanReconciliation.isOnlineMfsBackedSavings(deletedTxCode, livePaymentRecId)) {
                throw IllegalStateException("অনলাইন MFS পেমেন্টের মূল প্রমাণপত্র মুছে ফেলা যাবে না।")
            }

            deletedMemberName = txSnap.getString("memberName").orEmpty().ifBlank { txRecord.memberName }
            deletedMemberCode = txSnap.getString("memberCode").orEmpty().ifBlank { txRecord.memberCode }
            deletedType = txSnap.getString("type").orEmpty().ifBlank { txRecord.type }
            deletedAmount = txSnap.getDouble("amount") ?: txRecord.amount
            deletedDate = txSnap.getString("depositDate").orEmpty().ifBlank { txRecord.depositDate }
            val liveReceiptNo = txSnap.getString("receiptNumber").orEmpty()

            val memberRef = db.collection("members").document(liveMemberId)
            val memberSnap = tx.get(memberRef)
            if (memberSnap.exists()) {
                val curSavings = memberSnap.getDouble("totalSavings") ?: 0.0
                val nextSavings = SavingsLoanReconciliation.computeSavingsBalanceAfterDelete(
                    currentSavings = curSavings,
                    type = deletedType,
                    amount = deletedAmount
                )
                if (nextSavings < 0.0) {
                    throw IllegalStateException(
                        "এই লেনদেনটি মুছে ফেললে সদস্যের মোট সঞ্চয় ব্যালেন্স ঋণাত্মক (${BengaliFormatters.formatTaka(nextSavings)}) হয়ে যাবে।"
                    )
                }
                tx.update(
                    memberRef,
                    mapOf(
                        "totalSavings" to nextSavings,
                        "updatedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (SavingsLoanReconciliation.isValidDocIdSegment(liveReceiptNo)) {
                tx.delete(db.collection("e_receipts").document(liveReceiptNo))
            }
            tx.delete(txRef)
        }.await()

        writeActivityLog(
            action = "SAVINGS_DELETED_BY_ADMIN",
            entityType = "savings_transactions",
            entityId = txRecord.id,
            details = SavingsLoanReconciliation.formatAuditDetails(
                prefix = "সঞ্চয় রেকর্ড মুছে ফেলা হয়েছে",
                changes = listOf(
                    "সদস্য: $deletedMemberName ($deletedMemberCode)",
                    "ধরন: ${BengaliFormatters.txTypeLabel(deletedType)}",
                    "পরিমাণ: ${BengaliFormatters.formatTaka(deletedAmount)}",
                    "আইডি: $deletedTxCode",
                    "তারিখ: $deletedDate"
                )
            ),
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

suspend fun SocietyRepository.reverseOnlineSavingsTransactionByAdmin(
    txRecord: SavingsTransaction,
    reversalAmount: Double,
    reason: String
): Result<String> {
    val docPath = "savings_transactions/${txRecord.id}"
    return try {
        val adminUid = requireUserId()
        val roundedAmount = SavingsLoanReconciliation.round2(reversalAmount)
        val cleanReason = reason.trim().take(240)

        require(txRecord.id.isNotBlank()) { "লেনদেনের ডকুমেন্ট আইডি পাওয়া যায়নি।" }
        require(roundedAmount > 0.0 && roundedAmount <= txRecord.amount + 0.009) {
            "সমন্বয়ের পরিমাণ মূল লেনদেনের (${BengaliFormatters.formatTaka(txRecord.amount)}) বেশি হতে পারবে না।"
        }
        require(cleanReason.length >= 3) { "রিভার্স বা সমন্বয়ের কারণ কমপক্ষে ৩ অক্ষরের লিখুন।" }

        val revTxCode = BengaliFormatters.generateCode("REV")
        val adjCode = BengaliFormatters.generateCode("ADJ")
        val revTxRef = db.collection("savings_transactions").document(revTxCode)
        val adjRef = db.collection("financial_adjustments").document(adjCode)
        val origTxRef = db.collection("savings_transactions").document(txRecord.id)
        val actorName = currentActorName().take(100).ifBlank { "সুপার এডমিন" }

        var liveMemberName = txRecord.memberName
        var liveMemberCode = txRecord.memberCode
        var liveOrigCode = txRecord.transactionCode

        db.runTransaction { tx ->
            val origSnap = tx.get(origTxRef)
            if (!origSnap.exists()) throw IllegalStateException("মূল সঞ্চয় লেনদেনটি পাওয়া যায়নি।")

            val liveMemberId = origSnap.getString("memberId").orEmpty().ifBlank { txRecord.memberId }
            val liveMemberUserId = origSnap.getString("memberUserId").orEmpty().ifBlank { txRecord.memberUserId }
            liveMemberName = origSnap.getString("memberName").orEmpty().ifBlank { txRecord.memberName }.take(100)
            liveMemberCode = origSnap.getString("memberCode").orEmpty().ifBlank { txRecord.memberCode }.let { if (it.length >= 2) it else "BMAS-MEM" }.take(32)
            liveOrigCode = origSnap.getString("transactionCode").orEmpty().ifBlank { txRecord.transactionCode }
            val liveOrigType = origSnap.getString("type").orEmpty().ifBlank { txRecord.type }
            val liveMethod = origSnap.getString("paymentMethod").orEmpty().ifBlank { txRecord.paymentMethod }
            val livePaymentRecId = origSnap.getString("paymentRecordId").orEmpty().ifBlank { txRecord.paymentRecordId }

            val memberRef = db.collection("members").document(liveMemberId)
            val memberSnap = tx.get(memberRef)
            if (!memberSnap.exists()) throw IllegalStateException("সদস্য প্রোফাইল পাওয়া যায়নি।")

            val curSavings = memberSnap.getDouble("totalSavings") ?: 0.0
            val compensatingType = if (liveOrigType == "DEPOSIT") "WITHDRAWAL" else "DEPOSIT"
            val direction = if (liveOrigType == "DEPOSIT") "DECREASE" else "INCREASE"
            val nextSavings = if (compensatingType == "WITHDRAWAL") {
                SavingsLoanReconciliation.round2(curSavings - roundedAmount)
            } else {
                SavingsLoanReconciliation.round2(curSavings + roundedAmount)
            }
            if (nextSavings < 0.0) {
                throw IllegalStateException(
                    "সমন্বয়ের পর সদস্যের সঞ্চয় ব্যালেন্স ঋণাত্মক (${BengaliFormatters.formatTaka(nextSavings)}) হয়ে যাবে।"
                )
            }

            val today = BengaliFormatters.todayIsoDate()
            val revPayload = mutableMapOf<String, Any>(
                "transactionCode" to revTxCode,
                "memberId" to liveMemberId,
                "memberUserId" to liveMemberUserId,
                "memberName" to liveMemberName,
                "memberCode" to liveMemberCode,
                "type" to compensatingType,
                "amount" to roundedAmount,
                "paymentMethod" to liveMethod,
                "depositDate" to today,
                "description" to "MFS রিভার্স/সমন্বয় ($liveOrigCode): $cleanReason".take(300),
                "recordedBy" to adminUid,
                "recordedByName" to actorName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (livePaymentRecId.isNotBlank()) {
                revPayload["paymentRecordId"] = livePaymentRecId.take(80)
            }
            tx.set(revTxRef, revPayload)

            tx.set(
                adjRef,
                mapOf(
                    "adjustmentCode" to adjCode,
                    "memberId" to liveMemberId,
                    "memberUserId" to liveMemberUserId,
                    "memberName" to liveMemberName,
                    "memberCode" to liveMemberCode,
                    "targetBucket" to "SAVINGS",
                    "direction" to direction,
                    "amount" to roundedAmount,
                    "reason" to "MFS সমন্বয় ($liveOrigCode): $cleanReason".take(300),
                    "adjustedDate" to today,
                    "approvedBy" to adminUid,
                    "approvedByName" to actorName,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            tx.update(
                memberRef,
                mapOf(
                    "totalSavings" to nextSavings,
                    "updatedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        writeActivityLog(
            action = "SAVINGS_MFS_REVERSED_BY_ADMIN",
            entityType = "savings_transactions",
            entityId = txRecord.id,
            details = SavingsLoanReconciliation.formatAuditDetails(
                prefix = "MFS সঞ্চয় সমন্বয় ($liveMemberName [$liveOrigCode])",
                changes = listOf(
                    "সমন্বয় পরিমাণ: ${BengaliFormatters.formatTaka(roundedAmount)}",
                    "রিভার্স আইডি: $revTxCode",
                    "কারণ: $cleanReason"
                )
            ),
            actorRole = "SUPER_ADMIN"
        )
        Result.success(revTxCode)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.editLoanByAdmin(
    existingLoan: LoanRecord,
    newMember: Member,
    principalAmount: Double,
    interestRate: Double,
    durationMonths: Int,
    customMonthlyInstallment: Double?,
    purpose: String,
    remarks: String,
    newStatus: String,
    policyNumber: String,
    disbursementMethod: String,
    disbursementReference: String,
    disbursementDate: String,
    endDate: String,
    disbursementRemarks: String
): Result<Unit> {
    val docPath = "loans/${existingLoan.id}"
    return try {
        val adminUid = requireUserId()
        val roundedPrincipal = SavingsLoanReconciliation.round2(principalAmount)
        val cleanRate = SavingsLoanReconciliation.round2(interestRate)
        val cleanPurpose = purpose.trim().take(200)
        val cleanRemarks = remarks.trim().take(300)
        val cleanStatus = newStatus.trim().uppercase()
        val cleanPolicy = policyNumber.trim().take(40)
        val cleanDisbMethod = disbursementMethod.trim().uppercase().ifBlank { "CASH" }.take(24)
        val cleanDisbRef = disbursementReference.trim().take(100)
        val cleanDisbDate = disbursementDate.trim().take(24)
        val cleanEndDate = endDate.trim().take(24)
        val cleanDisbRemarks = disbursementRemarks.trim().take(300)

        require(existingLoan.id.isNotBlank()) { "ঋণের ডকুমেন্ট আইডি পাওয়া যায়নি।" }
        require(newMember.id.isNotBlank()) { "সদস্য নির্বাচন করুন।" }
        require(roundedPrincipal > 0.0 && roundedPrincipal <= 100_000_000.0) { "সঠিক মূল ঋণের পরিমাণ লিখুন।" }
        require(cleanRate in 0.0..100.0) { "সার্ভিস চার্জ ০% থেকে ১০০% এর মধ্যে হতে হবে।" }
        require(durationMonths in 1..120) { "মেয়াদ ১ থেকে ১২০ মাসের মধ্যে হতে হবে।" }
        require(cleanPurpose.length >= 2) { "ঋণের উদ্দেশ্য কমপক্ষে ২ অক্ষরের লিখুন।" }
        require(cleanStatus in SocietyConstants.LOAN_STATUSES) { "অবৈধ ঋণ স্ট্যাটাস।" }
        require(cleanDisbMethod in SocietyConstants.PAYMENT_METHODS) { "অবৈধ বিতরণ মাধ্যম।" }

        if (cleanPolicy.isNotBlank() && cleanPolicy != existingLoan.policyNumber) {
            require(PhoneAndInputValidator.isValidCustomCode(cleanPolicy)) {
                "সঠিক Policy Number লিখুন (৩-৪০ অক্ষর, শুধু ইংরেজি বর্ণ, সংখ্যা, '-' বা '_')।"
            }
            val conflict = hasFieldConflict("loans", "policyNumber", cleanPolicy, existingLoan.id)
            require(!conflict) {
                "এই ঋণের Policy Number ($cleanPolicy) আগেই ব্যবহৃত হয়েছে।"
            }
        }

        val existingRepaymentsSnap = db.collection("loan_repayments")
            .whereEqualTo("loanId", existingLoan.id)
            .limit(20)
            .get()
            .await()
        if (newMember.id != existingLoan.memberId && !existingRepaymentsSnap.isEmpty) {
            throw IllegalStateException("কিস্তি পরিশোধের রেকর্ড থাকায় এই ঋণের সদস্য পরিবর্তন করা যাবে না।")
        }

        val loanRef = db.collection("loans").document(existingLoan.id)
        val safeMemberName = newMember.name.trim().ifBlank { "সদস্য" }.take(100)
        val safeMemberCode = newMember.memberCode.trim().let { if (it.length >= 2) it else "BMAS-MEM" }.take(32)

        var oldPrincipalSnap = existingLoan.principalAmount
        var oldStatusSnap = existingLoan.status
        var oldMemberNameSnap = existingLoan.memberName
        var oldMonthlySnap = existingLoan.monthlyInstallment
        var finalResolvedStatus = cleanStatus

        db.runTransaction { tx ->
            val loanSnap = tx.get(loanRef)
            if (!loanSnap.exists()) throw IllegalStateException("ঋণের রেকর্ডটি ডাটাবেসে পাওয়া যায়নি।")

            val liveOldMemberId = loanSnap.getString("memberId").orEmpty().ifBlank { existingLoan.memberId }
            val liveOldPrincipal = loanSnap.getDouble("principalAmount") ?: existingLoan.principalAmount
            val liveOldStatus = loanSnap.getString("status").orEmpty().ifBlank { existingLoan.status }
            val liveOldMemberName = loanSnap.getString("memberName").orEmpty().ifBlank { existingLoan.memberName }
            val liveOldMonthly = loanSnap.getDouble("monthlyInstallment") ?: existingLoan.monthlyInstallment
            val livePaid = (loanSnap.getDouble("paidAmount") ?: existingLoan.paidAmount).coerceAtLeast(0.0)
            val liveApprovedBy = loanSnap.getString("approvedBy")

            oldPrincipalSnap = liveOldPrincipal
            oldStatusSnap = liveOldStatus
            oldMemberNameSnap = liveOldMemberName
            oldMonthlySnap = liveOldMonthly

            if (liveOldMemberId != newMember.id && livePaid > 0.009) {
                throw IllegalStateException("ইতিমধ্যে কিস্তি পরিশোধ হওয়ায় ঋণের সদস্য পরিবর্তন করা যাবে না।")
            }

            val computed = SavingsLoanReconciliation.computeLoanTotals(
                principalAmount = roundedPrincipal,
                interestRate = cleanRate,
                durationMonths = durationMonths,
                customMonthlyInstallment = customMonthlyInstallment,
                paidAmount = livePaid
            )
            if (computed.totalPayable + 0.01 < livePaid) {
                throw IllegalStateException(
                    "নতুন মোট পরিশোধযোগ্য (${BengaliFormatters.formatTaka(computed.totalPayable)}) ইতিমধ্যে পরিশোধিত (${BengaliFormatters.formatTaka(livePaid)}) টাকার কম হতে পারবে না।"
                )
            }
            if (livePaid > 0.009 && cleanStatus in listOf("PENDING", "REJECTED")) {
                throw IllegalStateException(
                    "কিস্তি পরিশোধ থাকায় স্ট্যাটাস '${BengaliFormatters.loanStatusLabel(cleanStatus)}' করা যাবে না। প্রয়োজনে নিরাপদ বাতিল/সমন্বয় ব্যবহার করুন।"
                )
            }

            finalResolvedStatus = if (livePaid > 0.009 && computed.remainingBalance <= 0.01 && cleanStatus in listOf("ACTIVE", "OVERDUE")) {
                "COMPLETED"
            } else {
                cleanStatus
            }

            val sameMember = liveOldMemberId == newMember.id
            val oldMemberRef = db.collection("members").document(liveOldMemberId)
            val newMemberRef = db.collection("members").document(newMember.id)
            val oldMemberSnap = tx.get(oldMemberRef)
            val newMemberSnap = if (sameMember) oldMemberSnap else tx.get(newMemberRef)
            if (!newMemberSnap.exists()) throw IllegalStateException("নির্বাচিত সদস্য প্রোফাইল পাওয়া যায়নি।")

            if (sameMember) {
                val delta = SavingsLoanReconciliation.computeMemberLoanTakenDeltaOnEdit(
                    oldStatus = liveOldStatus,
                    oldPrincipal = liveOldPrincipal,
                    newStatus = finalResolvedStatus,
                    newPrincipal = roundedPrincipal
                )
                if (!SavingsLoanReconciliation.amountsEqual(delta, 0.0) && oldMemberSnap.exists()) {
                    val curLoanTaken = oldMemberSnap.getDouble("totalLoanTaken") ?: 0.0
                    val nextLoanTaken = SavingsLoanReconciliation.round2((curLoanTaken + delta).coerceAtLeast(0.0))
                    tx.update(
                        oldMemberRef,
                        mapOf(
                            "totalLoanTaken" to nextLoanTaken,
                            "updatedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else {
                val oldContribution = if (SavingsLoanReconciliation.isLoanDisbursedForMemberTotal(liveOldStatus)) liveOldPrincipal else 0.0
                val newContribution = if (SavingsLoanReconciliation.isLoanDisbursedForMemberTotal(finalResolvedStatus)) roundedPrincipal else 0.0

                if (oldMemberSnap.exists() && oldContribution > 0.0) {
                    val oldCurLoan = oldMemberSnap.getDouble("totalLoanTaken") ?: 0.0
                    val oldNextLoan = SavingsLoanReconciliation.round2((oldCurLoan - oldContribution).coerceAtLeast(0.0))
                    tx.update(
                        oldMemberRef,
                        mapOf(
                            "totalLoanTaken" to oldNextLoan,
                            "updatedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (newContribution > 0.0) {
                    val newCurLoan = newMemberSnap.getDouble("totalLoanTaken") ?: 0.0
                    val newNextLoan = SavingsLoanReconciliation.round2((newCurLoan + newContribution).coerceAtLeast(0.0))
                    tx.update(
                        newMemberRef,
                        mapOf(
                            "totalLoanTaken" to newNextLoan,
                            "updatedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            val resolvedDisbDate = cleanDisbDate.ifBlank {
                if (finalResolvedStatus == "ACTIVE") BengaliFormatters.todayIsoDate() else ""
            }
            val loanUpdates = mutableMapOf<String, Any>(
                "memberId" to newMember.id,
                "memberUserId" to newMember.userId.trim().take(128),
                "memberName" to safeMemberName,
                "memberCode" to safeMemberCode,
                "principalAmount" to roundedPrincipal,
                "interestRate" to cleanRate,
                "durationMonths" to durationMonths.toLong(),
                "monthlyInstallment" to computed.monthlyInstallment,
                "totalPayable" to computed.totalPayable,
                "paidAmount" to livePaid,
                "remainingBalance" to computed.remainingBalance,
                "purpose" to cleanPurpose,
                "remarks" to cleanRemarks,
                "status" to finalResolvedStatus,
                "policyNumber" to cleanPolicy,
                "disbursementMethod" to cleanDisbMethod,
                "disbursementReference" to cleanDisbRef,
                "disbursementDate" to resolvedDisbDate,
                "endDate" to cleanEndDate,
                "disbursementRemarks" to cleanDisbRemarks,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (finalResolvedStatus in listOf("APPROVED", "ACTIVE", "OVERDUE", "COMPLETED")) {
                loanUpdates["approvedBy"] = liveApprovedBy?.takeIf { it.isNotBlank() } ?: adminUid
            }
            tx.update(loanRef, loanUpdates)
        }.await()

        val changes = buildList {
            if (oldMemberNameSnap != safeMemberName) add("সদস্য: $oldMemberNameSnap -> $safeMemberName")
            if (!SavingsLoanReconciliation.amountsEqual(oldPrincipalSnap, roundedPrincipal)) {
                add("মূল ঋণ: ${BengaliFormatters.formatTaka(oldPrincipalSnap)} -> ${BengaliFormatters.formatTaka(roundedPrincipal)}")
            }
            if (oldStatusSnap != finalResolvedStatus) {
                add("অবস্থা: ${BengaliFormatters.loanStatusLabel(oldStatusSnap)} -> ${BengaliFormatters.loanStatusLabel(finalResolvedStatus)}")
            }
            if (customMonthlyInstallment != null && !SavingsLoanReconciliation.amountsEqual(oldMonthlySnap, customMonthlyInstallment)) {
                add("কিস্তি: ${BengaliFormatters.formatTaka(oldMonthlySnap)} -> ${BengaliFormatters.formatTaka(customMonthlyInstallment)}")
            }
        }.ifEmpty { listOf("ঋণের বিবরণ/তারিখ হালনাগাদ") }

        writeActivityLog(
            action = "LOAN_EDITED_BY_ADMIN",
            entityType = "loans",
            entityId = existingLoan.id,
            details = SavingsLoanReconciliation.formatAuditDetails(
                prefix = "ঋণ সম্পাদনা (${existingLoan.loanCode}, $safeMemberName)",
                changes = changes
            ),
            actorRole = "SUPER_ADMIN"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.deleteLoanByAdmin(
    loan: LoanRecord
): Result<Unit> {
    val docPath = "loans/${loan.id}"
    return try {
        val adminUid = requireUserId()
        require(loan.id.isNotBlank()) { "ঋণের ডকুমেন্ট আইডি পাওয়া যায়নি।" }

        val repSnap = db.collection("loan_repayments")
            .whereEqualTo("loanId", loan.id)
            .limit(20)
            .get()
            .await()
        if (SavingsLoanReconciliation.hasLoanRepayments(repSnap.size(), loan.paidAmount)) {
            throw IllegalStateException(
                "এই ঋণের বিপরীতে কিস্তি পরিশোধের রেকর্ড রয়েছে (${repSnap.size()}টি), তাই সরাসরি মুছে ফেলা নিরাপদ নয়। অনুগ্রহ করে 'নিরাপদ বাতিল/সমন্বয়' ব্যবহার করুন।"
            )
        }

        val loanRef = db.collection("loans").document(loan.id)
        var deletedLoanCode = loan.loanCode
        var deletedMemberName = loan.memberName
        var deletedMemberCode = loan.memberCode
        var deletedPrincipal = loan.principalAmount
        var deletedAppDate = loan.applicationDate

        db.runTransaction { tx ->
            val loanSnap = tx.get(loanRef)
            if (!loanSnap.exists()) throw IllegalStateException("ঋণের রেকর্ডটি আগেই মুছে ফেলা হয়েছে বা পাওয়া যায়নি।")

            val livePaid = loanSnap.getDouble("paidAmount") ?: 0.0
            if (livePaid > 0.009) {
                throw IllegalStateException("এই ঋণে পরিশোধিত টাকা থাকায় সরাসরি মুছে ফেলা যাবে না।")
            }

            deletedLoanCode = loanSnap.getString("loanCode").orEmpty().ifBlank { loan.loanCode }
            deletedMemberName = loanSnap.getString("memberName").orEmpty().ifBlank { loan.memberName }
            deletedMemberCode = loanSnap.getString("memberCode").orEmpty().ifBlank { loan.memberCode }
            deletedPrincipal = loanSnap.getDouble("principalAmount") ?: loan.principalAmount
            deletedAppDate = loanSnap.getString("applicationDate").orEmpty().ifBlank { loan.applicationDate }
            val liveStatus = loanSnap.getString("status").orEmpty().ifBlank { loan.status }
            val liveMemberId = loanSnap.getString("memberId").orEmpty().ifBlank { loan.memberId }

            if (SavingsLoanReconciliation.isLoanDisbursedForMemberTotal(liveStatus) && liveMemberId.isNotBlank()) {
                val memberRef = db.collection("members").document(liveMemberId)
                val memberSnap = tx.get(memberRef)
                if (memberSnap.exists()) {
                    val curLoanTaken = memberSnap.getDouble("totalLoanTaken") ?: 0.0
                    val nextLoanTaken = SavingsLoanReconciliation.round2((curLoanTaken - deletedPrincipal).coerceAtLeast(0.0))
                    tx.update(
                        memberRef,
                        mapOf(
                            "totalLoanTaken" to nextLoanTaken,
                            "updatedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            tx.delete(loanRef)
        }.await()

        writeActivityLog(
            action = "LOAN_DELETED_BY_ADMIN",
            entityType = "loans",
            entityId = loan.id,
            details = SavingsLoanReconciliation.formatAuditDetails(
                prefix = "ঋণ রেকর্ড মুছে ফেলা হয়েছে",
                changes = listOf(
                    "সদস্য: $deletedMemberName ($deletedMemberCode)",
                    "ঋণ আইডি: $deletedLoanCode",
                    "মূল ঋণ: ${BengaliFormatters.formatTaka(deletedPrincipal)}",
                    "তারিখ: $deletedAppDate"
                )
            ),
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

suspend fun SocietyRepository.cancelLoanSafelyByAdmin(
    loan: LoanRecord,
    reason: String
): Result<Unit> {
    val docPath = "loans/${loan.id}"
    return try {
        val adminUid = requireUserId()
        val cleanReason = reason.trim().take(240)
        require(loan.id.isNotBlank()) { "ঋণের ডকুমেন্ট আইডি পাওয়া যায়নি।" }
        require(cleanReason.length >= 3) { "বাতিল বা সমন্বয়ের কারণ কমপক্ষে ৩ অক্ষরের লিখুন।" }

        val loanRef = db.collection("loans").document(loan.id)
        val adjCode = BengaliFormatters.generateCode("ADJ")
        val adjRef = db.collection("financial_adjustments").document(adjCode)
        val actorName = currentActorName().take(100).ifBlank { "সুপার এডমিন" }

        var liveMemberName = loan.memberName
        var liveLoanCode = loan.loanCode
        var reducedAmount = 0.0

        db.runTransaction { tx ->
            val loanSnap = tx.get(loanRef)
            if (!loanSnap.exists()) throw IllegalStateException("ঋণের রেকর্ডটি পাওয়া যায়নি।")

            val liveMemberId = loanSnap.getString("memberId").orEmpty().ifBlank { loan.memberId }
            val liveMemberUserId = loanSnap.getString("memberUserId").orEmpty().ifBlank { loan.memberUserId }
            liveMemberName = loanSnap.getString("memberName").orEmpty().ifBlank { loan.memberName }.take(100)
            val liveMemberCode = loanSnap.getString("memberCode").orEmpty().ifBlank { loan.memberCode }.let { if (it.length >= 2) it else "BMAS-MEM" }.take(32)
            liveLoanCode = loanSnap.getString("loanCode").orEmpty().ifBlank { loan.loanCode }
            val liveStatus = loanSnap.getString("status").orEmpty().ifBlank { loan.status }
            val livePrincipal = loanSnap.getDouble("principalAmount") ?: loan.principalAmount
            val livePaid = (loanSnap.getDouble("paidAmount") ?: loan.paidAmount).coerceAtLeast(0.0)

            reducedAmount = SavingsLoanReconciliation.computeSafeCancelLoanTakenReduction(
                status = liveStatus,
                principalAmount = livePrincipal,
                paidAmount = livePaid
            )

            val memberRef = db.collection("members").document(liveMemberId)
            val memberSnap = if (liveMemberId.isNotBlank()) tx.get(memberRef) else null

            if (reducedAmount > 0.0 && memberSnap != null && memberSnap.exists()) {
                val curLoanTaken = memberSnap.getDouble("totalLoanTaken") ?: 0.0
                val nextLoanTaken = SavingsLoanReconciliation.round2((curLoanTaken - reducedAmount).coerceAtLeast(0.0))
                tx.update(
                    memberRef,
                    mapOf(
                        "totalLoanTaken" to nextLoanTaken,
                        "updatedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    adjRef,
                    mapOf(
                        "adjustmentCode" to adjCode,
                        "memberId" to liveMemberId,
                        "memberUserId" to liveMemberUserId,
                        "memberName" to liveMemberName,
                        "memberCode" to liveMemberCode,
                        "targetBucket" to "LOAN_TAKEN",
                        "direction" to "DECREASE",
                        "amount" to reducedAmount,
                        "reason" to "ঋণ নিরাপদ বাতিল ($liveLoanCode): $cleanReason".take(300),
                        "adjustedDate" to BengaliFormatters.todayIsoDate(),
                        "approvedBy" to adminUid,
                        "approvedByName" to actorName,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            tx.update(
                loanRef,
                mapOf(
                    "status" to "REJECTED",
                    "remainingBalance" to 0.0,
                    "remarks" to "এডমিন কর্তৃক বাতিল ও সমন্বয়কৃত: $cleanReason".take(300),
                    "approvedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        writeActivityLog(
            action = "LOAN_CANCELLED_SAFELY_BY_ADMIN",
            entityType = "loans",
            entityId = loan.id,
            details = SavingsLoanReconciliation.formatAuditDetails(
                prefix = "ঋণ নিরাপদ বাতিল ($liveMemberName [$liveLoanCode])",
                changes = listOf(
                    "সমন্বিত ঋণ: ${BengaliFormatters.formatTaka(reducedAmount)}",
                    "কারণ: $cleanReason"
                )
            ),
            actorRole = "SUPER_ADMIN"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.editLoanRepaymentByAdmin(
    existingRepayment: LoanRepayment,
    newAmount: Double,
    newPaymentMethod: String,
    newPaymentDate: String,
    newRemarks: String
): Result<Unit> {
    val docPath = "loan_repayments/${existingRepayment.id}"
    return try {
        val adminUid = requireUserId()
        val roundedAmount = SavingsLoanReconciliation.round2(newAmount)
        val cleanMethod = newPaymentMethod.trim().uppercase().ifBlank { "CASH" }.take(24)
        val cleanDate = newPaymentDate.trim().take(20)
        val cleanRemarks = newRemarks.trim().take(250)

        require(existingRepayment.id.isNotBlank()) { "কিস্তি রেকর্ডের আইডি পাওয়া যায়নি।" }
        require(existingRepayment.loanId.isNotBlank()) { "সংশ্লিষ্ট ঋণের আইডি পাওয়া যায়নি।" }
        require(roundedAmount > 0.0 && roundedAmount <= 100_000_000.0) { "সঠিক কিস্তির পরিমাণ লিখুন।" }
        require(cleanMethod in SocietyConstants.PAYMENT_METHODS) { "অবৈধ পেমেন্ট মাধ্যম।" }
        require(cleanDate.length in 4..20) { "সঠিক তারিখ লিখুন (YYYY-MM-DD)।" }

        val repRef = db.collection("loan_repayments").document(existingRepayment.id)
        val loanRef = db.collection("loans").document(existingRepayment.loanId)

        var oldAmountSnap = existingRepayment.amount
        var liveMemberName = existingRepayment.memberName
        var liveRepaymentCode = existingRepayment.repaymentCode

        db.runTransaction { tx ->
            val repSnap = tx.get(repRef)
            if (!repSnap.exists()) throw IllegalStateException("কিস্তি রেকর্ডটি ডাটাবেসে পাওয়া যায়নি।")
            val loanSnap = tx.get(loanRef)
            if (!loanSnap.exists()) throw IllegalStateException("সংশ্লিষ্ট ঋণ রেকর্ডটি পাওয়া যায়নি।")

            val liveOldAmount = repSnap.getDouble("amount") ?: existingRepayment.amount
            oldAmountSnap = liveOldAmount
            liveMemberName = repSnap.getString("memberName").orEmpty().ifBlank { existingRepayment.memberName }
            liveRepaymentCode = repSnap.getString("repaymentCode").orEmpty().ifBlank { existingRepayment.repaymentCode }

            val liveMemberId = repSnap.getString("memberId").orEmpty().ifBlank { existingRepayment.memberId }
            val memberRef = db.collection("members").document(liveMemberId)
            val memberSnap = if (liveMemberId.isNotBlank()) tx.get(memberRef) else null

            val delta = SavingsLoanReconciliation.round2(roundedAmount - liveOldAmount)
            val loanTotalPayable = loanSnap.getDouble("totalPayable") ?: 0.0
            val curLoanPaid = loanSnap.getDouble("paidAmount") ?: 0.0
            val nextLoanPaid = SavingsLoanReconciliation.round2((curLoanPaid + delta).coerceAtLeast(0.0))
            val nextRemaining = SavingsLoanReconciliation.round2((loanTotalPayable - nextLoanPaid).coerceAtLeast(0.0))
            val curLoanStatus = loanSnap.getString("status").orEmpty().ifBlank { "ACTIVE" }
            val nextLoanStatus = when {
                nextRemaining <= 0.01 -> "COMPLETED"
                curLoanStatus == "COMPLETED" && nextRemaining > 0.01 -> "ACTIVE"
                else -> curLoanStatus
            }

            if (memberSnap != null && memberSnap.exists() && !SavingsLoanReconciliation.amountsEqual(delta, 0.0)) {
                val curMemberRepaid = memberSnap.getDouble("totalLoanRepaid") ?: 0.0
                val nextMemberRepaid = SavingsLoanReconciliation.round2((curMemberRepaid + delta).coerceAtLeast(0.0))
                tx.update(
                    memberRef,
                    mapOf(
                        "totalLoanRepaid" to nextMemberRepaid,
                        "updatedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            tx.update(
                loanRef,
                mapOf(
                    "paidAmount" to nextLoanPaid,
                    "remainingBalance" to nextRemaining,
                    "status" to nextLoanStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                repRef,
                mapOf(
                    "amount" to roundedAmount,
                    "paymentMethod" to cleanMethod,
                    "paymentDate" to cleanDate,
                    "remarks" to cleanRemarks
                )
            )
        }.await()

        writeActivityLog(
            action = "LOAN_REPAYMENT_EDITED_BY_ADMIN",
            entityType = "loan_repayments",
            entityId = existingRepayment.id,
            details = SavingsLoanReconciliation.formatAuditDetails(
                prefix = "কিস্তি সম্পাদনা ($liveRepaymentCode, $liveMemberName)",
                changes = listOf(
                    "পরিমাণ: ${BengaliFormatters.formatTaka(oldAmountSnap)} -> ${BengaliFormatters.formatTaka(roundedAmount)}",
                    "তারিখ: $cleanDate",
                    "মাধ্যম: ${BengaliFormatters.paymentMethodLabel(cleanMethod)}"
                )
            ),
            actorRole = "SUPER_ADMIN"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.deleteLoanRepaymentByAdmin(
    repayment: LoanRepayment
): Result<Unit> {
    val docPath = "loan_repayments/${repayment.id}"
    return try {
        val adminUid = requireUserId()
        require(repayment.id.isNotBlank()) { "কিস্তি রেকর্ডের আইডি পাওয়া যায়নি।" }
        require(repayment.loanId.isNotBlank()) { "সংশ্লিষ্ট ঋণের আইডি পাওয়া যায়নি।" }

        val repRef = db.collection("loan_repayments").document(repayment.id)
        val loanRef = db.collection("loans").document(repayment.loanId)

        var deletedAmount = repayment.amount
        var deletedCode = repayment.repaymentCode
        var deletedMemberName = repayment.memberName
        var deletedDate = repayment.paymentDate

        db.runTransaction { tx ->
            val repSnap = tx.get(repRef)
            if (!repSnap.exists()) throw IllegalStateException("কিস্তি রেকর্ডটি আগেই মুছে ফেলা হয়েছে বা পাওয়া যায়নি।")
            val loanSnap = tx.get(loanRef)

            deletedAmount = repSnap.getDouble("amount") ?: repayment.amount
            deletedCode = repSnap.getString("repaymentCode").orEmpty().ifBlank { repayment.repaymentCode }
            deletedMemberName = repSnap.getString("memberName").orEmpty().ifBlank { repayment.memberName }
            deletedDate = repSnap.getString("paymentDate").orEmpty().ifBlank { repayment.paymentDate }
            val liveMemberId = repSnap.getString("memberId").orEmpty().ifBlank { repayment.memberId }

            val memberRef = db.collection("members").document(liveMemberId)
            val memberSnap = if (liveMemberId.isNotBlank()) tx.get(memberRef) else null

            if (loanSnap.exists()) {
                val totalPayable = loanSnap.getDouble("totalPayable") ?: 0.0
                val curPaid = loanSnap.getDouble("paidAmount") ?: 0.0
                val nextPaid = SavingsLoanReconciliation.round2((curPaid - deletedAmount).coerceAtLeast(0.0))
                val nextRem = SavingsLoanReconciliation.round2((totalPayable - nextPaid).coerceAtLeast(0.0))
                val curStatus = loanSnap.getString("status").orEmpty().ifBlank { "ACTIVE" }
                val nextStatus = if (curStatus == "COMPLETED" && nextRem > 0.01) "ACTIVE" else curStatus
                tx.update(
                    loanRef,
                    mapOf(
                        "paidAmount" to nextPaid,
                        "remainingBalance" to nextRem,
                        "status" to nextStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (memberSnap != null && memberSnap.exists()) {
                val curRepaid = memberSnap.getDouble("totalLoanRepaid") ?: 0.0
                val nextRepaid = SavingsLoanReconciliation.round2((curRepaid - deletedAmount).coerceAtLeast(0.0))
                tx.update(
                    memberRef,
                    mapOf(
                        "totalLoanRepaid" to nextRepaid,
                        "updatedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            tx.delete(repRef)
        }.await()

        writeActivityLog(
            action = "LOAN_REPAYMENT_DELETED_BY_ADMIN",
            entityType = "loan_repayments",
            entityId = repayment.id,
            details = SavingsLoanReconciliation.formatAuditDetails(
                prefix = "কিস্তি রেকর্ড মুছে ফেলা হয়েছে",
                changes = listOf(
                    "সদস্য: $deletedMemberName",
                    "কোড: $deletedCode",
                    "পরিমাণ: ${BengaliFormatters.formatTaka(deletedAmount)}",
                    "তারিখ: $deletedDate"
                )
            ),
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

