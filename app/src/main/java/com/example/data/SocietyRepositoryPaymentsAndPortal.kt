package com.example.data

import com.example.util.BengaliFormatters
import com.example.util.PhoneAndInputValidator
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

fun SocietyRepository.observePayments(isAdmin: Boolean, uid: String): Flow<List<PaymentTransactionRecord>> {
    val path = "payment_transactions"
    val query = if (isAdmin) {
        db.collection(path)
    } else {
        db.collection(path).whereEqualTo("memberUserId", uid)
    }
    return query.snapshots()
        .map { snap ->
            snap.toObjects(PaymentTransactionRecord::class.java, estimate)
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .resilientStream(OperationType.LIST, path)
}

fun SocietyRepository.observeEReceipts(isAdmin: Boolean, uid: String): Flow<List<EReceiptRecord>> {
    val path = "e_receipts"
    val query = if (isAdmin) {
        db.collection(path)
    } else {
        db.collection(path).whereEqualTo("memberUserId", uid)
    }
    return query.snapshots()
        .map { snap ->
            snap.toObjects(EReceiptRecord::class.java, estimate)
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .resilientStream(OperationType.LIST, path)
}

fun SocietyRepository.observeNominees(isAdmin: Boolean, uid: String): Flow<List<NomineeRecord>> {
    val path = "nominees"
    val query = if (isAdmin) {
        db.collection(path)
    } else {
        db.collection(path).whereEqualTo("memberUserId", uid)
    }
    return query.snapshots()
        .map { snap ->
            snap.toObjects(NomineeRecord::class.java, estimate)
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .resilientStream(OperationType.LIST, path)
}

fun SocietyRepository.observeAdminNotifications(): Flow<List<AdminNotificationRecord>> {
    val path = "admin_notifications"
    return db.collection(path)
        .snapshots()
        .map { snap ->
            snap.toObjects(AdminNotificationRecord::class.java, estimate)
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .resilientStream(OperationType.LIST, path)
}

fun SocietyRepository.observeAdminPrivateNotificationPhone(): Flow<String> {
    val path = "admin_private_config/notifications"
    return db.collection("admin_private_config").document("notifications")
        .snapshots()
        .map { snap ->
            if (snap.exists()) snap.getString("adminNotificationPhone").orEmpty().trim()
            else ""
        }
        .resilientStream(OperationType.GET, path)
}

fun SocietyRepository.observeAdminAlertLogs(): Flow<List<AdminTransactionAlertRecord>> {
    val path = "admin_alert_logs"
    return db.collection(path)
        .snapshots()
        .map { snap ->
            snap.toObjects(AdminTransactionAlertRecord::class.java, estimate)
                .sortedByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
        }
        .resilientStream(OperationType.LIST, path)
}

fun SocietyRepository.observeFinePayments(isAdmin: Boolean, uid: String): Flow<List<FinePaymentRecord>> {
    val path = "fine_payments"
    val query = if (isAdmin) {
        db.collection(path)
    } else {
        db.collection(path).whereEqualTo("memberUserId", uid)
    }
    return query.snapshots()
        .map { snap ->
            snap.toObjects(FinePaymentRecord::class.java, estimate)
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .resilientStream(OperationType.LIST, path)
}

suspend fun SocietyRepository.updateMemberPayableSettings(
    member: Member,
    scheduledSavingsDue: Double,
    pendingFineAmount: Double,
    fineReason: String,
    specialPayableEnabled: Boolean,
    specialPayableAmount: Double
): Result<Unit> {
    val docPath = "members/${member.id}"
    return try {
        val adminUid = requireUserId()
        require(scheduledSavingsDue >= 0.0 && scheduledSavingsDue <= 100_000_000.0) {
            "সঠিক সঞ্চয় বিল পরিমাণ লিখুন।"
        }
        require(pendingFineAmount >= 0.0 && pendingFineAmount <= 100_000_000.0) {
            "সঠিক জরিমানার পরিমাণ লিখুন।"
        }
        require(!specialPayableEnabled || (specialPayableAmount >= 0.0 && specialPayableAmount <= 100_000_000.0)) {
            "বিশেষ প্রদেয় পরিমাণ সঠিক নয়।"
        }
        val cleanReason = if (pendingFineAmount > 0.0) fineReason.trim().take(200) else ""
        val cleanSpecialAmount = if (specialPayableEnabled) specialPayableAmount else 0.0
        db.collection("members").document(member.id).update(
            mapOf(
                "scheduledSavingsDue" to scheduledSavingsDue,
                "pendingFineAmount" to pendingFineAmount,
                "fineReason" to cleanReason,
                "specialPayableEnabled" to specialPayableEnabled,
                "specialPayableAmount" to cleanSpecialAmount,
                "updatedBy" to adminUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        writeActivityLog(
            action = "MEMBER_PAYABLE_CONFIG_UPDATED",
            entityType = "members",
            entityId = member.id,
            details = "${member.name} (${member.memberCode}) এর প্রদেয় বিল নির্ধারণ: সঞ্চয় ${BengaliFormatters.formatTaka(scheduledSavingsDue)}, জরিমানা ${BengaliFormatters.formatTaka(pendingFineAmount)}" +
                if (specialPayableEnabled) ", বিশেষ বিল ${BengaliFormatters.formatTaka(cleanSpecialAmount)}" else "",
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

suspend fun SocietyRepository.updateLoanInstallmentByAdmin(
    loan: LoanRecord,
    newMonthlyInstallment: Double,
    newRemainingBalance: Double
): Result<Unit> {
    val docPath = "loans/${loan.id}"
    return try {
        val adminUid = requireUserId()
        require(newMonthlyInstallment >= 0.0 && newMonthlyInstallment <= 100_000_000.0) {
            "সঠিক মাসিক কিস্তির পরিমাণ লিখুন।"
        }
        require(newRemainingBalance >= 0.0 && newRemainingBalance <= 100_000_000.0) {
            "সঠিক বকেয়া ঋণের পরিমাণ লিখুন।"
        }
        val safeTotalPayable = loan.totalPayable.coerceAtLeast(newRemainingBalance)
        val safePaid = (safeTotalPayable - newRemainingBalance).coerceAtLeast(0.0)
        val nextStatus = when {
            newRemainingBalance <= 0.5 -> "COMPLETED"
            loan.status == "COMPLETED" && newRemainingBalance > 0.5 -> "ACTIVE"
            else -> loan.status
        }
        db.collection("loans").document(loan.id).update(
            mapOf(
                "monthlyInstallment" to newMonthlyInstallment,
                "remainingBalance" to newRemainingBalance,
                "totalPayable" to safeTotalPayable,
                "paidAmount" to safePaid,
                "status" to nextStatus,
                "approvedBy" to (loan.approvedBy ?: adminUid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        writeActivityLog(
            action = "LOAN_INSTALLMENT_UPDATED_BY_ADMIN",
            entityType = "loans",
            entityId = loan.id,
            details = "${loan.memberName} (${loan.loanCode}) এর কিস্তি ${BengaliFormatters.formatTaka(newMonthlyInstallment)} ও বকেয়া ${BengaliFormatters.formatTaka(newRemainingBalance)} নির্ধারণ",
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

suspend fun SocietyRepository.confirmLoanReceiptByMember(loan: LoanRecord): Result<Unit> {
    val docPath = "loans/${loan.id}"
    return try {
        val uid = requireUserId()
        require(loan.memberUserId == uid) { "আপনি শুধু নিজের ঋণের টাকা প্রাপ্তি নিশ্চিত করতে পারবেন।" }
        require(loan.status in listOf("APPROVED", "ACTIVE", "OVERDUE", "COMPLETED")) {
            "অনুমোদিত বা চলমান ঋণের জন্যই প্রাপ্তি নিশ্চিত করা যাবে।"
        }
        val confirmedAt = BengaliFormatters.currentIsoDateTime()
        db.collection("loans").document(loan.id).update(
            mapOf(
                "memberReceiptConfirmed" to true,
                "memberReceiptConfirmedAt" to confirmedAt,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        writeActivityLog(
            action = "LOAN_RECEIPT_CONFIRMED",
            entityType = "loans",
            entityId = loan.id,
            details = "${loan.memberName} (${loan.loanCode}) ঋণের টাকা প্রাপ্তি নিশ্চিত করেছেন ($confirmedAt)",
            actorRole = "MEMBER"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.assignMemberPolicyAndDates(
    member: Member,
    policyNumber: String,
    policyStartDate: String,
    policyEndDate: String,
    policyStatus: String
): Result<Unit> {
    val docPath = "members/${member.id}"
    return try {
        val adminUid = requireUserId()
        val cleanPolicy = policyNumber.trim().take(40)
            .ifBlank { BengaliFormatters.generateCode("POL") }
        require(PhoneAndInputValidator.isValidCustomCode(cleanPolicy)) {
            "সঠিক Policy Number লিখুন (৩-৪০ অক্ষর, শুধু ইংরেজি বর্ণ, সংখ্যা, '-' বা '_')।"
        }
        val dupMembers = db.collection("members")
            .whereEqualTo("policyNumber", cleanPolicy)
            .get()
            .await()
        require(dupMembers.documents.none { it.id != member.id }) {
            "এই Policy Number ($cleanPolicy) ইতোমধ্যে অন্য সদস্যের নামে নিবন্ধিত।"
        }
        val cleanStatus = policyStatus.trim().ifBlank { "ACTIVE" }.take(24)
        db.collection("members").document(member.id).update(
            mapOf(
                "policyNumber" to cleanPolicy,
                "policyStartDate" to policyStartDate.trim().ifBlank { member.joiningDate }.take(24),
                "policyEndDate" to policyEndDate.trim().take(24),
                "policyStatus" to cleanStatus,
                "updatedBy" to adminUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        writeActivityLog(
            action = "MEMBER_POLICY_UPDATED",
            entityType = "members",
            entityId = member.id,
            details = "${member.name} (${member.memberCode}) এর পলিসি নম্বর আপডেট: $cleanPolicy ($cleanStatus)",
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

suspend fun SocietyRepository.upsertNominee(
    member: Member,
    isAdmin: Boolean,
    existingNominee: NomineeRecord?,
    fullName: String,
    relation: String,
    phone: String,
    address: String,
    nidNumber: String,
    sharePercentage: Double,
    photoDataUri: String
): Result<String> {
    val uid = requireUserId()
    if (!isAdmin) {
        require(member.userId == uid || member.id == uid) {
            "আপনি শুধু নিজের নমিনি পরিচালনা করতে পারবেন।"
        }
    }
    val cleanName = fullName.trim()
    val cleanRel = relation.trim()
    val cleanPhone = phone.trim()
    val cleanAddr = address.trim()
    require(cleanName.length in 2..100) { "নমিনির পূর্ণ নাম কমপক্ষে ২ অক্ষরের লিখুন।" }
    require(cleanRel.length in 2..60) { "সদস্যের সঙ্গে সম্পর্ক লিখুন।" }
    require(cleanPhone.length in 6..30) { "সঠিক মোবাইল নম্বর লিখুন।" }
    require(cleanAddr.length in 2..250) { "ঠিকানা কমপক্ষে ২ অক্ষরের লিখুন।" }
    require(sharePercentage > 0.0 && sharePercentage <= 100.0) { "প্রাপ্য অংশ ১% থেকে ১০০% এর মধ্যে হতে হবে।" }

    val nomineeCode = existingNominee?.nomineeCode?.takeIf { it.isNotBlank() }
        ?: BengaliFormatters.generateCode("NOM")
    val docPath = "nominees/$nomineeCode"
    return try {
        val currentNominees = db.collection("nominees")
            .whereEqualTo("memberId", member.id)
            .get()
            .await()
            .toObjects(NomineeRecord::class.java, estimate)

        val simulatedList = currentNominees
            .filter { it.nomineeCode != nomineeCode && it.id != nomineeCode }
            .toMutableList()
        simulatedList.add(
            NomineeRecord(
                id = nomineeCode,
                nomineeCode = nomineeCode,
                memberId = member.id,
                memberUserId = member.userId,
                memberCode = member.memberCode,
                memberName = member.name,
                fullName = cleanName,
                relation = cleanRel,
                phone = cleanPhone,
                address = cleanAddr,
                nidNumber = nidNumber.trim(),
                photoDataUri = photoDataUri,
                sharePercentage = sharePercentage
            )
        )
        PhoneAndInputValidator.validateNominees(simulatedList).getOrElse {
            return Result.failure(it)
        }

        val payload = mutableMapOf<String, Any>(
            "nomineeCode" to nomineeCode,
            "memberId" to member.id,
            "memberUserId" to member.userId,
            "memberCode" to member.memberCode.take(32),
            "memberName" to member.name.take(100),
            "fullName" to cleanName,
            "relation" to cleanRel,
            "phone" to cleanPhone,
            "address" to cleanAddr,
            "sharePercentage" to sharePercentage,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val cleanNid = nidNumber.trim().take(40)
        if (cleanNid.isNotBlank()) payload["nidNumber"] = cleanNid
        val cleanPhoto = photoDataUri.trim().take(138_000)
        if (cleanPhoto.isNotBlank()) payload["photoDataUri"] = cleanPhoto

        val nomRef = db.collection("nominees").document(nomineeCode)
        if (existingNominee != null) {
            payload["createdAt"] = existingNominee.createdAt ?: FieldValue.serverTimestamp()
            nomRef.set(payload).await()
        } else {
            payload["createdAt"] = FieldValue.serverTimestamp()
            nomRef.set(payload).await()
        }

        runCatching {
            db.collection("members").document(member.id).update(
                mapOf(
                    "nomineesCount" to simulatedList.size.toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        writeActivityLog(
            action = if (existingNominee != null) "NOMINEE_UPDATED" else "NOMINEE_ADDED",
            entityType = "nominees",
            entityId = nomineeCode,
            details = "${member.name} (${member.memberCode}) এর নমিনি $cleanName ($cleanRel, $sharePercentage%)",
            actorRole = if (isAdmin) "SUPER_ADMIN" else "MEMBER"
        )
        Result.success(nomineeCode)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.deleteNominee(
    nominee: NomineeRecord,
    isAdmin: Boolean
): Result<Unit> {
    val docId = nominee.id.ifBlank { nominee.nomineeCode }
    val docPath = "nominees/$docId"
    return try {
        val uid = requireUserId()
        if (!isAdmin) {
            require(nominee.memberUserId == uid) { "আপনি শুধু নিজের নমিনি মুছে ফেলতে পারবেন।" }
        }
        db.collection("nominees").document(docId).delete().await()
        val remainingCount = runCatching {
            db.collection("nominees").whereEqualTo("memberId", nominee.memberId).get().await().size()
        }.getOrDefault(0)
        runCatching {
            db.collection("members").document(nominee.memberId).update(
                mapOf(
                    "nomineesCount" to remainingCount.toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        writeActivityLog(
            action = "NOMINEE_DELETED",
            entityType = "nominees",
            entityId = docId,
            details = "${nominee.memberName} এর নমিনি ${nominee.fullName} ($docId) মুছে ফেলা হয়েছে",
            actorRole = if (isAdmin) "SUPER_ADMIN" else "MEMBER"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.markAdminNotificationRead(notificationId: String): Result<Unit> {
    val docPath = "admin_notifications/$notificationId"
    return try {
        requireUserId()
        db.collection("admin_notifications").document(notificationId).update(
            mapOf(
                "read" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.markAllAdminNotificationsRead(unreadIds: List<String>): Result<Unit> {
    return try {
        requireUserId()
        if (unreadIds.isEmpty()) return Result.success(Unit)
        for (chunk in unreadIds.distinct().chunked(400)) {
            val batch = db.batch()
            chunk.forEach { id ->
                val ref = db.collection("admin_notifications").document(id)
                batch.update(ref, mapOf("read" to true, "updatedAt" to FieldValue.serverTimestamp()))
            }
            batch.commit().await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "admin_notifications")
        Result.failure(e)
    }
}

suspend fun SocietyRepository.deleteAdminNotification(notificationId: String): Result<Unit> {
    val docPath = "admin_notifications/$notificationId"
    return try {
        requireUserId()
        db.collection("admin_notifications").document(notificationId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.saveAdminPrivateNotificationPhone(phone: String): Result<String> {
    val docPath = "admin_private_config/notifications"
    return try {
        val adminUid = requireUserId()
        val trimmed = phone.trim().take(30)
        val normalized = if (trimmed.isNotBlank()) {
            val norm = com.example.sms.SmsSegmentCalculator.normalizePhoneNumber(trimmed)
            require(com.example.sms.SmsSegmentCalculator.isValidPhoneNumber(norm)) {
                "সঠিক অ্যাডমিন নোটিফিকেশন মোবাইল নম্বর লিখুন (যেমন: 017XXXXXXXX)।"
            }
            norm
        } else {
            ""
        }
        val ref = db.collection("admin_private_config").document("notifications")
        val snap = ref.get().await()
        if (snap.exists()) {
            ref.update(
                mapOf(
                    "adminNotificationPhone" to normalized,
                    "updatedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            ref.set(
                mapOf(
                    "adminNotificationPhone" to normalized,
                    "updatedBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(normalized)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.upsertAdminAlertLog(record: AdminTransactionAlertRecord): Result<Unit> {
    val safeId = record.alertId.ifBlank { record.transactionId }
        .replace(Regex("[^A-Za-z0-9_\\-]"), "_")
        .take(120)
    if (safeId.length < 2) return Result.success(Unit)
    val docPath = "admin_alert_logs/$safeId"
    return try {
        requireUserId()
        val ref = db.collection("admin_alert_logs").document(safeId)
        val existing = runCatching { ref.get().await() }.getOrNull()
        val safeType = when (record.transactionType.uppercase()) {
            AdminTransactionAlertType.SAVINGS_WITHDRAWAL, "WITHDRAWAL" -> AdminTransactionAlertType.SAVINGS_WITHDRAWAL
            AdminTransactionAlertType.LOAN -> AdminTransactionAlertType.LOAN
            else -> AdminTransactionAlertType.SAVINGS_DEPOSIT
        }
        val safeChannel = if (record.channel == AdminAlertChannel.OFFLINE_SMS) {
            AdminAlertChannel.OFFLINE_SMS
        } else {
            AdminAlertChannel.ONLINE_FCM
        }
        if (existing != null && existing.exists()) {
            ref.update(
                mapOf(
                    "alertId" to safeId,
                    "transactionId" to existing.getString("transactionId").orEmpty().ifBlank { record.transactionId.take(120) },
                    "entityDocId" to record.entityDocId.take(120),
                    "memberName" to record.memberName.take(100),
                    "memberCode" to record.memberCode.take(40),
                    "transactionType" to safeType,
                    "amount" to record.amount.coerceAtLeast(0.0),
                    "dateTimeText" to record.dateTimeText.take(60),
                    "channel" to safeChannel,
                    "status" to record.status,
                    "smsAttempted" to (record.smsAttempted || (existing.getBoolean("smsAttempted") == true)),
                    "needsOnlineDispatch" to record.needsOnlineDispatch,
                    "errorMessage" to record.errorMessage.take(300),
                    "recipientPhoneMasked" to record.recipientPhoneMasked.take(30),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            ref.set(
                mapOf(
                    "alertId" to safeId,
                    "transactionId" to record.transactionId.ifBlank { safeId }.take(120),
                    "entityDocId" to record.entityDocId.take(120),
                    "memberName" to record.memberName.take(100),
                    "memberCode" to record.memberCode.take(40),
                    "transactionType" to safeType,
                    "amount" to record.amount.coerceAtLeast(0.0),
                    "dateTimeText" to record.dateTimeText.take(60),
                    "channel" to safeChannel,
                    "status" to record.status,
                    "smsAttempted" to record.smsAttempted,
                    "needsOnlineDispatch" to record.needsOnlineDispatch,
                    "errorMessage" to record.errorMessage.take(300),
                    "recipientPhoneMasked" to record.recipientPhoneMasked.take(30),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.deleteAdminAlertLog(alertId: String): Result<Unit> {
    val safeId = alertId.replace(Regex("[^A-Za-z0-9_\\-]"), "_").take(120)
    if (safeId.isBlank()) return Result.success(Unit)
    val docPath = "admin_alert_logs/$safeId"
    return try {
        requireUserId()
        db.collection("admin_alert_logs").document(safeId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.createOtherEReceipt(
    member: Member,
    amount: Double,
    paymentMethod: String,
    transactionId: String,
    notes: String
): Result<String> {
    return try {
        requireUserId()
        require(amount > 0 && amount <= 100_000_000) { "সঠিক টাকার পরিমাণ লিখুন।" }
        val receiptNo = BengaliFormatters.generateCode("RCP")
        val txId = transactionId.trim().ifBlank { BengaliFormatters.generateCode("OTR") }
        val actorName = currentActorName().take(100).ifBlank { "সুপার এডমিন" }
        db.collection("e_receipts").document(receiptNo).set(
            mapOf(
                "receiptNumber" to receiptNo,
                "memberId" to member.id,
                "memberUserId" to member.userId,
                "memberName" to member.name.take(100),
                "memberCode" to member.memberCode.take(32),
                "category" to "OTHER",
                "transactionId" to txId.take(80),
                "paymentMethod" to paymentMethod.trim().ifBlank { "CASH" }.take(32),
                "amount" to amount,
                "approvedByAdminName" to actorName,
                "status" to "CONFIRMED",
                "notes" to notes.trim().ifBlank { "অন্যান্য জমার ই-রসিদ" }.take(300),
                "issuedAtText" to BengaliFormatters.currentIsoDateTime(),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        writeActivityLog(
            action = "OTHER_ERECEIPT_CREATED",
            entityType = "e_receipts",
            entityId = receiptNo,
            details = "${member.name} (${member.memberCode}) এর জন্য অন্যান্য ই-রসিদ ($receiptNo): ${BengaliFormatters.formatTaka(amount)}",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(receiptNo)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "e_receipts")
        Result.failure(e)
    }
}
