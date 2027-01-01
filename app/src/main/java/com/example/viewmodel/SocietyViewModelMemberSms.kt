package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.data.Member
import com.example.data.SavingsLoanReconciliation
import com.example.data.SavingsTransaction
import com.example.data.SimCardInfo
import com.example.data.SmsLogRecord
import com.example.data.UserAccessState
import com.example.offline.OfflineEntityTypes
import com.example.offline.OfflineOpTypes
import com.example.offline.OfflineSnapshotSerializer
import com.example.sms.DirectSmsEngine
import com.example.sms.MemberTransactionSmsFormatter
import com.example.sms.SmsSegmentCalculator
import com.example.util.BengaliFormatters
import com.example.util.SavingsSummaryCalculator
import kotlinx.coroutines.launch

fun SocietyViewModel.isMemberAutoSmsConsentAccepted(): Boolean =
    adminAlertLogStore?.isMemberAutoSmsConsentAccepted() == true

fun SocietyViewModel.acceptMemberAutoSmsConsent() {
    adminAlertLogStore?.setMemberAutoSmsConsentAccepted(true)
}

fun SocietyViewModel.setMemberAccountSmsEnabledImmediate(enabled: Boolean) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) return
    adminAlertLogStore?.setMemberAccountSmsEnabled(enabled)
    _memberAccountSmsEnabled.value = enabled
    _snackbarEvents.tryEmit(
        if (enabled) "নতুন সদস্য স্বাগত SMS স্বয়ংক্রিয়ভাবে পাঠানো চালু করা হয়েছে।"
        else "নতুন সদস্য স্বাগত SMS স্বয়ংক্রিয়ভাবে পাঠানো বন্ধ করা হয়েছে।"
    )
}

fun SocietyViewModel.dismissAccountSmsConsentPrompt() {
    _pendingAccountSmsConsentPrompt.value = null
}

fun SocietyViewModel.requestAccountSmsConsentPrompt(record: SmsLogRecord) {
    _pendingAccountSmsConsentPrompt.value = record
}

fun SocietyViewModel.completePendingAccountSmsPromptAndRetry(
    record: SmsLogRecord,
    simCard: SimCardInfo? = null
) {
    acceptMemberAutoSmsConsent()
    adminAlertLogStore?.setMemberAccountSmsEnabled(true)
    _memberAccountSmsEnabled.value = true
    _pendingAccountSmsConsentPrompt.value = null
    val chosenSim = simCard
        ?: availableSims.value.firstOrNull { it.isDefault }
        ?: availableSims.value.firstOrNull()
        ?: SimCardInfo()
    retryFailedSms(record, chosenSim)
}

fun SocietyViewModel.setMemberAutoSmsEnabledImmediate(enabled: Boolean) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) return
    val current = settings.value
    val updated = current.copy(memberAutoSmsEnabled = enabled)
    baseSnapshot.value = baseSnapshot.value.copy(settings = updated)
    if (!_isOnline.value && offlineDao != null) {
        val payload = OfflineSnapshotSerializer.settingsToJson(updated).toString()
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.SETTINGS,
            operationType = OfflineOpTypes.UPDATE,
            entityId = "general",
            displayTitle = if (enabled) "সদস্য অটো SMS চালু" else "সদস্য অটো SMS বন্ধ",
            payloadJson = payload
        )
        _snackbarEvents.tryEmit(
            if (enabled) "সদস্যদের স্বয়ংক্রিয় সিম SMS চালু করা হয়েছে।"
            else "সদস্যদের স্বয়ংক্রিয় সিম SMS বন্ধ করা হয়েছে।"
        )
        return
    }
    viewModelScope.launch {
        repository.saveSocietySettings(updated).fold(
            onSuccess = {
                _snackbarEvents.tryEmit(
                    if (enabled) "সদস্যদের স্বয়ংক্রিয় সিম SMS চালু করা হয়েছে।"
                    else "সদস্যদের স্বয়ংক্রিয় সিম SMS বন্ধ করা হয়েছে।"
                )
            },
            onFailure = {
                _snackbarEvents.tryEmit("সদস্য অটো SMS সেটিংস সংরক্ষণ করা যায়নি।")
            }
        )
    }
}

internal fun SocietyViewModel.computeUpdatedMemberTotalSavingsForSms(
    member: Member,
    txType: String,
    amount: Double,
    txCode: String,
    docId: String
): Double {
    val existingList = savings.value
    val synthetic = SavingsTransaction(
        id = docId.ifBlank { txCode },
        transactionCode = txCode,
        memberId = member.id,
        memberUserId = member.userId,
        memberCode = member.memberCode,
        type = txType,
        amount = amount
    )
    val hasLedgerEntriesForMember = existingList.any {
        (member.id.isNotBlank() && it.memberId == member.id) ||
            (member.userId.isNotBlank() && it.memberUserId == member.userId)
    }
    return if (hasLedgerEntriesForMember) {
        val totals = SavingsSummaryCalculator.calculatePerMemberNetTotals(existingList + synthetic)
        SavingsSummaryCalculator.resolveMemberNetTotal(synthetic, totals)
    } else {
        val delta = SavingsLoanReconciliation.signedSavingsEffect(txType, amount)
        SavingsLoanReconciliation.round2((member.totalSavings + delta).coerceAtLeast(0.0))
    }
}

internal fun SocietyViewModel.triggerMemberSavingsSms(
    member: Member,
    type: String,
    amount: Double,
    transactionCode: String,
    updatedTotalSavings: Double
) {
    val cleanTx = transactionCode.trim()
    if (cleanTx.isBlank()) return
    val currentSettings = settings.value
    val body = MemberTransactionSmsFormatter.buildSavingsTransactionSms(
        type = type,
        amount = amount,
        updatedTotalSavings = updatedTotalSavings,
        transactionId = cleanTx,
        societyName = currentSettings.societyNameBn,
        currencySymbol = currentSettings.currencySymbol
    )
    val subject = if (type.equals("WITHDRAWAL", ignoreCase = true)) {
        "সদস্য সঞ্চয় উত্তোলন SMS"
    } else {
        "সদস্য সঞ্চয় জমা SMS"
    }
    dispatchAutomaticMemberSms(
        memberHint = member,
        transactionId = cleanTx,
        subject = subject,
        message = body
    )
}

internal fun SocietyViewModel.triggerMemberLoanGrantedSms(
    member: Member,
    principalAmount: Double,
    totalPayable: Double,
    monthlyInstallment: Double,
    loanCode: String
) {
    val cleanCode = loanCode.trim()
    if (cleanCode.isBlank()) return
    val currentSettings = settings.value
    val body = MemberTransactionSmsFormatter.buildLoanGrantedSms(
        principalAmount = principalAmount,
        totalPayable = totalPayable,
        monthlyInstallment = monthlyInstallment,
        loanCode = cleanCode,
        societyName = currentSettings.societyNameBn,
        currencySymbol = currentSettings.currencySymbol
    )
    dispatchAutomaticMemberSms(
        memberHint = member,
        transactionId = cleanCode,
        subject = "সদস্য ঋণ প্রদান SMS",
        message = body
    )
}

internal fun SocietyViewModel.triggerMemberLoanRepaymentSms(
    memberHint: Member,
    loanCode: String,
    paidAmount: Double,
    remainingBalance: Double,
    repaymentCode: String
) {
    val cleanCode = repaymentCode.trim()
    if (cleanCode.isBlank()) return
    val currentSettings = settings.value
    val body = MemberTransactionSmsFormatter.buildLoanRepaymentSms(
        loanCode = loanCode,
        paidAmount = paidAmount,
        remainingBalance = remainingBalance,
        repaymentCode = cleanCode,
        societyName = currentSettings.societyNameBn,
        currencySymbol = currentSettings.currencySymbol
    )
    dispatchAutomaticMemberSms(
        memberHint = memberHint,
        transactionId = cleanCode,
        subject = "সদস্য ঋণের কিস্তি SMS",
        message = body
    )
}

internal fun SocietyViewModel.triggerMemberAccountActivatedSms(memberHint: Member) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) return
    if (adminAlertLogStore?.isMemberAccountSmsEnabled() == false) return

    val member = resolveMemberProfile(memberHint)
    if (!member.status.equals("ACTIVE", ignoreCase = true)) return

    val uniqueKeySource = member.id.trim().ifBlank { member.memberCode.trim() }
    if (uniqueKeySource.isBlank()) return

    val accountTxKey = MemberTransactionSmsFormatter.buildAccountActivationSmsKey(uniqueKeySource)
    val smsCode = MemberTransactionSmsFormatter.buildSmsDocCode(accountTxKey)

    // Strict duplicate prevention across local history, cloud sms_logs, and dispatch guard
    val alreadyExistsForMember = _localSmsHistory.value.any {
        it.smsCode == smsCode ||
            (member.id.isNotBlank() &&
                it.recipientMemberId == member.id &&
                MemberTransactionSmsFormatter.isAccountActivationSmsCode(it.smsCode))
    } || _cloudSmsHistory.value.any {
        it.smsCode == smsCode ||
            (member.id.isNotBlank() &&
                it.recipientMemberId == member.id &&
                MemberTransactionSmsFormatter.isAccountActivationSmsCode(it.smsCode))
    }
    if (alreadyExistsForMember) return

    val body = MemberTransactionSmsFormatter.buildMemberAccountActivatedSms(
        memberName = member.name,
        memberCode = member.memberCode
    )
    dispatchAutomaticMemberSms(
        memberHint = member,
        transactionId = accountTxKey,
        subject = "নতুন সদস্য অ্যাকাউন্ট সক্রিয় স্বাগত SMS",
        message = body,
        requireTransactionSetting = false,
        promptForConsentOrPermission = true
    )
}

private fun SocietyViewModel.resolveMemberProfile(memberHint: Member): Member {
    if (memberHint.phone.isNotBlank()) return memberHint
    return members.value.firstOrNull { candidate ->
        (memberHint.id.isNotBlank() && candidate.id == memberHint.id) ||
            (memberHint.userId.isNotBlank() && candidate.userId == memberHint.userId) ||
            (memberHint.memberCode.isNotBlank() && candidate.memberCode == memberHint.memberCode)
    } ?: memberHint
}

private fun SocietyViewModel.dispatchAutomaticMemberSms(
    memberHint: Member,
    transactionId: String,
    subject: String,
    message: String,
    requireTransactionSetting: Boolean = true,
    promptForConsentOrPermission: Boolean = false
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) return
    if (requireTransactionSetting && !settings.value.memberAutoSmsEnabled) return

    val alertStore = adminAlertLogStore ?: return
    val context = appContext ?: return
    val engine = directSmsEngine ?: return
    val smsStore = localSmsStore ?: return

    val cleanTx = transactionId.trim()
    if (cleanTx.isBlank()) return
    val smsCode = MemberTransactionSmsFormatter.buildSmsDocCode(cleanTx)

    // Strict duplicate prevention: never auto-dispatch twice for the same ID
    val alreadyAutoTriggered = alertStore.isMemberSmsAlreadySent(cleanTx) ||
        _localSmsHistory.value.any { it.smsCode == smsCode } ||
        _cloudSmsHistory.value.any { it.smsCode == smsCode }
    if (alreadyAutoTriggered) return

    val member = resolveMemberProfile(memberHint)
    val normalizedPhone = SmsSegmentCalculator.normalizePhoneNumber(member.phone)
    val chosenSim = availableSims.value.firstOrNull { it.isDefault }
        ?: availableSims.value.firstOrNull()
        ?: SimCardInfo()
    val metrics = SmsSegmentCalculator.calculateMetrics(message)
    val senderName = (_currentMember.value?.name ?: currentUserDisplayName ?: "সুপার এডমিন").take(100)
    val nowIso = BengaliFormatters.currentIsoDateTime()

    if (!SmsSegmentCalculator.isValidPhoneNumber(normalizedPhone)) {
        val failedRecord = SmsLogRecord(
            id = smsCode,
            smsCode = smsCode,
            batchId = "",
            recipientMemberId = member.id.take(128),
            recipientMemberCode = member.memberCode.take(32),
            recipientName = member.name.ifBlank { "সদস্য" }.take(100),
            phoneNumber = member.phone.trim().ifBlank { "নম্বর নেই" }.take(30),
            subject = subject.take(120),
            message = message.take(1600),
            simSlotIndex = chosenSim.slotIndex.coerceIn(-1, 4),
            simDisplayName = chosenSim.displayName.take(100),
            segmentCount = metrics.segmentCount.coerceIn(1, 30),
            status = "FAILED",
            errorMessage = "সদস্যের প্রোফাইলে সঠিক মোবাইল নম্বর সংরক্ষিত নেই। নম্বর যোগ করে পুনরায় পাঠান।",
            attemptCount = 0,
            sentDateTime = nowIso,
            sentBy = currentUserId,
            sentByName = senderName,
            isSyncedToCloud = false,
            localCreatedAtMs = System.currentTimeMillis()
        )
        viewModelScope.launch {
            _localSmsHistory.value = smsStore.upsertSmsRecord(failedRecord)
        }
        _snackbarEvents.tryEmit("সদস্য ${member.name.ifBlank { "" }} এর সঠিক মোবাইল নম্বর না থাকায় SMS ব্যর্থ হয়েছে।".trim())
        return
    }

    if (!alertStore.isMemberAutoSmsConsentAccepted()) {
        val pendingConsentRecord = SmsLogRecord(
            id = smsCode,
            smsCode = smsCode,
            batchId = "",
            recipientMemberId = member.id.take(128),
            recipientMemberCode = member.memberCode.take(32),
            recipientName = member.name.ifBlank { normalizedPhone }.take(100),
            phoneNumber = normalizedPhone,
            subject = subject.take(120),
            message = message.take(1600),
            simSlotIndex = chosenSim.slotIndex.coerceIn(-1, 4),
            simDisplayName = chosenSim.displayName.take(100),
            segmentCount = metrics.segmentCount.coerceIn(1, 30),
            status = "PENDING",
            errorMessage = "এই ডিভাইসে স্বয়ংক্রিয় SMS পাঠানোর সম্মতি দেওয়া হয়নি। সম্মতি ও অনুমতি দিয়ে পাঠান।",
            attemptCount = 0,
            sentDateTime = nowIso,
            sentBy = currentUserId,
            sentByName = senderName,
            isSyncedToCloud = false,
            localCreatedAtMs = System.currentTimeMillis()
        )
        viewModelScope.launch {
            _localSmsHistory.value = smsStore.upsertSmsRecord(pendingConsentRecord)
            trySyncSingleSmsRecord(pendingConsentRecord)
        }
        if (promptForConsentOrPermission) {
            _pendingAccountSmsConsentPrompt.value = pendingConsentRecord
        } else {
            _snackbarEvents.tryEmit("এই ডিভাইসে অটো SMS সম্মতি না থাকায় SMS অপেক্ষমাণ রাখা হয়েছে।")
        }
        return
    }

    if (!SmsSegmentCalculator.isValidPhoneNumber(normalizedPhone)) {
        val failedRecord = SmsLogRecord(
            id = smsCode,
            smsCode = smsCode,
            batchId = "",
            recipientMemberId = member.id.take(128),
            recipientMemberCode = member.memberCode.take(32),
            recipientName = member.name.ifBlank { "সদস্য" }.take(100),
            phoneNumber = member.phone.trim().ifBlank { "নম্বর নেই" }.take(30),
            subject = subject.take(120),
            message = message.take(1600),
            simSlotIndex = chosenSim.slotIndex.coerceIn(-1, 4),
            simDisplayName = chosenSim.displayName.take(100),
            segmentCount = metrics.segmentCount.coerceIn(1, 30),
            status = "FAILED",
            errorMessage = "সদস্যের সঠিক মোবাইল নম্বর সংরক্ষিত নেই।",
            attemptCount = 0,
            sentDateTime = nowIso,
            sentBy = currentUserId,
            sentByName = senderName,
            isSyncedToCloud = false,
            localCreatedAtMs = System.currentTimeMillis()
        )
        viewModelScope.launch {
            _localSmsHistory.value = smsStore.upsertSmsRecord(failedRecord)
        }
        _snackbarEvents.tryEmit("সদস্য ${member.name.ifBlank { "" }} এর সঠিক মোবাইল নম্বর না থাকায় অটো SMS পাঠানো যায়নি।".trim())
        return
    }

    // Strict permission guard: NEVER attempt SmsManager without SEND_SMS permission
    if (!DirectSmsEngine.hasSendSmsPermission(context)) {
        val pendingPermRecord = SmsLogRecord(
            id = smsCode,
            smsCode = smsCode,
            batchId = "",
            recipientMemberId = member.id.take(128),
            recipientMemberCode = member.memberCode.take(32),
            recipientName = member.name.ifBlank { normalizedPhone }.take(100),
            phoneNumber = normalizedPhone,
            subject = subject.take(120),
            message = message.take(1600),
            simSlotIndex = chosenSim.slotIndex.coerceIn(-1, 4),
            simDisplayName = chosenSim.displayName.take(100),
            segmentCount = metrics.segmentCount.coerceIn(1, 30),
            status = "PENDING",
            errorMessage = "SEND_SMS অনুমতি দেওয়া হয়নি। অনুমতি দিয়ে পুনরায় পাঠান।",
            attemptCount = 0,
            sentDateTime = nowIso,
            sentBy = currentUserId,
            sentByName = senderName,
            isSyncedToCloud = false,
            localCreatedAtMs = System.currentTimeMillis()
        )
        viewModelScope.launch {
            _localSmsHistory.value = smsStore.upsertSmsRecord(pendingPermRecord)
            trySyncSingleSmsRecord(pendingPermRecord)
        }
        if (promptForConsentOrPermission) {
            _pendingAccountSmsConsentPrompt.value = pendingPermRecord
        } else {
            _snackbarEvents.tryEmit("SEND_SMS অনুমতি না থাকায় সদস্যের SMS অপেক্ষমাণ রাখা হয়েছে।")
        }
        return
    }

    // Cellular readiness check: if SIM absent / Airplane Mode / No Service, mark PENDING for manual retry
    val cellularError = DirectSmsEngine.checkCellularReadiness(context)
    if (cellularError != null) {
        val pendingSimRecord = SmsLogRecord(
            id = smsCode,
            smsCode = smsCode,
            batchId = "",
            recipientMemberId = member.id.take(128),
            recipientMemberCode = member.memberCode.take(32),
            recipientName = member.name.ifBlank { normalizedPhone }.take(100),
            phoneNumber = normalizedPhone,
            subject = subject.take(120),
            message = message.take(1600),
            simSlotIndex = chosenSim.slotIndex.coerceIn(-1, 4),
            simDisplayName = chosenSim.displayName.take(100),
            segmentCount = metrics.segmentCount.coerceIn(1, 30),
            status = "PENDING",
            errorMessage = cellularError.take(300),
            attemptCount = 0,
            sentDateTime = nowIso,
            sentBy = currentUserId,
            sentByName = senderName,
            isSyncedToCloud = false,
            localCreatedAtMs = System.currentTimeMillis()
        )
        viewModelScope.launch {
            _localSmsHistory.value = smsStore.upsertSmsRecord(pendingSimRecord)
            trySyncSingleSmsRecord(pendingSimRecord)
        }
        _snackbarEvents.tryEmit("সিম প্রস্তুত না থাকায় সদস্যের SMS পেন্ডিং রাখা হয়েছে।")
        return
    }

    // Atomic single-dispatch lock for this Transaction ID
    if (!alertStore.tryAcquireMemberSmsDispatch(cleanTx)) return

    viewModelScope.launch {
        val initialRecord = SmsLogRecord(
            id = smsCode,
            smsCode = smsCode,
            batchId = "",
            recipientMemberId = member.id.take(128),
            recipientMemberCode = member.memberCode.take(32),
            recipientName = member.name.ifBlank { normalizedPhone }.take(100),
            phoneNumber = normalizedPhone,
            subject = subject.take(120),
            message = message.take(1600),
            simSlotIndex = chosenSim.slotIndex.coerceIn(-1, 4),
            simDisplayName = chosenSim.displayName.take(100),
            segmentCount = metrics.segmentCount.coerceIn(1, 30),
            status = "SENDING",
            errorMessage = "",
            attemptCount = 1,
            sentDateTime = nowIso,
            sentBy = currentUserId,
            sentByName = senderName,
            isSyncedToCloud = false,
            localCreatedAtMs = System.currentTimeMillis()
        )
        _localSmsHistory.value = smsStore.upsertSmsRecord(initialRecord)

        var currentRef = initialRecord
        engine.sendDirectSms(
            smsCode = smsCode,
            phoneNumber = normalizedPhone,
            message = message.take(1600),
            simCard = chosenSim
        ) { newStatus, errorMsg ->
            viewModelScope.launch {
                when (newStatus) {
                    "SENT_TO_NETWORK", "DELIVERED" -> alertStore.markMemberSmsSent(cleanTx)
                    "FAILED" -> alertStore.clearMemberSmsSentForRetry(cleanTx)
                    else -> alertStore.markMemberSmsNotSent(cleanTx)
                }
                val updated = currentRef.copy(
                    status = newStatus,
                    errorMessage = errorMsg.take(300),
                    isSyncedToCloud = false
                )
                currentRef = updated
                _localSmsHistory.value = smsStore.upsertSmsRecord(updated)
                trySyncSingleSmsRecord(updated)
                if (newStatus == "FAILED") {
                    _snackbarEvents.tryEmit("সদস্যের কাছে অটো SMS ব্যর্থ হয়েছে (${member.name})। সরাসরি SMS ইতিহাস থেকে পুনরায় পাঠান।")
                }
            }
        }
    }
}
