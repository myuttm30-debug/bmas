package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.data.AdminAlertChannel
import com.example.data.AdminAlertStatus
import com.example.data.AdminTransactionAlertRecord
import com.example.data.AdminTransactionAlertType
import com.example.data.Member
import com.example.data.SimCardInfo
import com.example.data.SocietySettings
import com.example.data.UserAccessState
import com.example.data.deleteAdminAlertLog
import com.example.data.saveAdminPrivateNotificationPhone
import com.example.data.upsertAdminAlertLog
import com.example.sms.AdminAlertLogStore
import com.example.sms.DirectSmsEngine
import com.example.sms.SmsSegmentCalculator
import com.example.util.BengaliFormatters
import kotlinx.coroutines.launch

internal fun mergeAdminTransactionAlerts(
    local: List<AdminTransactionAlertRecord>,
    cloud: List<AdminTransactionAlertRecord>
): List<AdminTransactionAlertRecord> {
    val merged = LinkedHashMap<String, AdminTransactionAlertRecord>()

    fun statusRank(rec: AdminTransactionAlertRecord): Int = when (rec.status) {
        AdminAlertStatus.DELIVERED_SMS -> 7
        AdminAlertStatus.SENT_SMS -> 6
        AdminAlertStatus.SENT_ONLINE -> 5
        AdminAlertStatus.SKIPPED_DISABLED -> 4
        AdminAlertStatus.SENDING_SMS -> 3
        AdminAlertStatus.FAILED_SMS, AdminAlertStatus.FAILED_ONLINE -> 2
        AdminAlertStatus.PENDING_SMS, AdminAlertStatus.PENDING_ONLINE -> 1
        else -> 0
    }

    fun isBetter(candidate: AdminTransactionAlertRecord, existing: AdminTransactionAlertRecord): Boolean {
        val cRank = statusRank(candidate)
        val eRank = statusRank(existing)
        if (cRank != eRank) return cRank > eRank
        if (candidate.needsOnlineDispatch != existing.needsOnlineDispatch) {
            return !candidate.needsOnlineDispatch
        }
        if (candidate.smsAttempted != existing.smsAttempted) {
            return candidate.smsAttempted
        }
        return candidate.updatedAtMs >= existing.updatedAtMs
    }

    cloud.forEach { rec ->
        val key = rec.transactionId.ifBlank { rec.alertId }
        if (key.isNotBlank()) merged[key] = rec
    }
    local.forEach { rec ->
        val key = rec.transactionId.ifBlank { rec.alertId }
        if (key.isNotBlank()) {
            val existing = merged[key]
            if (existing == null || isBetter(rec, existing)) {
                merged[key] = rec
            }
        }
    }
    return merged.values.sortedByDescending {
        val tsMs = it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L
        maxOf(tsMs, it.updatedAtMs, it.createdAtMs)
    }
}

fun SocietyViewModel.saveSocietySettingsWithNotificationConfig(
    newSettings: SocietySettings,
    adminNotificationPhoneInput: String
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) {
        _snackbarEvents.tryEmit("শুধুমাত্র সুপার এডমিন এই সেটিংস পরিবর্তন করতে পারবেন।")
        return
    }

    val rawPhone = adminNotificationPhoneInput.trim().take(30)
    val normalizedPhone = if (rawPhone.isNotBlank()) {
        val norm = SmsSegmentCalculator.normalizePhoneNumber(rawPhone)
        if (!SmsSegmentCalculator.isValidPhoneNumber(norm)) {
            _snackbarEvents.tryEmit("সঠিক অ্যাডমিন নোটিফিকেশন মোবাইল নম্বর লিখুন (যেমন: 017XXXXXXXX)।")
            return
        }
        norm
    } else {
        ""
    }

    // Persist Admin-only notification phone locally (for offline SMS fallback) & in Admin-only Firestore doc
    adminAlertLogStore?.saveAdminNotificationPhone(normalizedPhone)
    _adminNotificationPhone.value = normalizedPhone

    // Persist public SocietySettings (including online & SMS toggles) via offline-aware flow
    saveSocietySettings(newSettings)

    if (_isOnline.value) {
        viewModelScope.launch {
            repository.saveAdminPrivateNotificationPhone(normalizedPhone).onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "অ্যাডমিন নোটিফিকেশন নম্বর ক্লাউডে সংরক্ষণ করা যায়নি।")
            }
        }
    }

    if (newSettings.adminSmsNotificationEnabled) {
        val ctx = appContext
        when {
            normalizedPhone.isBlank() -> {
                _snackbarEvents.tryEmit("অফলাইন SMS চালু করা হয়েছে—অনুগ্রহ করে অ্যাডমিন নোটিফিকেশন নম্বর লিখুন।")
            }
            ctx != null && !DirectSmsEngine.hasSendSmsPermission(ctx) -> {
                _snackbarEvents.tryEmit("সেটিংস সংরক্ষিত! অফলাইন SMS ব্যবহারের জন্য SEND_SMS অনুমতি দিন।")
            }
        }
    }
}

internal fun SocietyViewModel.handleAdminTransactionAlertAfterWrite(
    entityDocId: String,
    transactionId: String,
    member: Member,
    transactionType: String,
    amount: Double,
    dateTimeText: String,
    createdOnline: Boolean
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) return
    val store = adminAlertLogStore ?: return
    val cleanTxId = transactionId.trim()
    if (cleanTxId.isBlank()) return

    // Hard guard: never create or dispatch duplicate alert/SMS for the same Transaction ID
    if (store.findByTransactionId(cleanTxId) != null) return

    val currentSettings = settings.value
    val onlineEnabled = currentSettings.adminOnlineNotificationEnabled
    val smsEnabled = currentSettings.adminSmsNotificationEnabled
    val notifPhone = _adminNotificationPhone.value
        .ifBlank { store.loadAdminNotificationPhone() }
        .trim()
    val maskedPhone = AdminAlertLogStore.maskPhone(notifPhone)
    val nowMs = System.currentTimeMillis()
    val safeName = member.name.trim().ifBlank { "সদস্য" }.take(100)
    val safeCode = member.memberCode.trim().take(40)
    val safeTime = dateTimeText.trim().ifBlank { BengaliFormatters.currentIsoDateTime() }

    if (createdOnline) {
        // Server Cloud Function trigger dispatches FCM automatically when onlineEnabled == true
        val initialRecord = AdminTransactionAlertRecord(
            id = cleanTxId,
            alertId = cleanTxId,
            transactionId = cleanTxId,
            entityDocId = entityDocId,
            memberName = safeName,
            memberCode = safeCode,
            transactionType = transactionType,
            amount = amount,
            dateTimeText = safeTime,
            channel = AdminAlertChannel.ONLINE_FCM,
            status = if (onlineEnabled) AdminAlertStatus.SENT_ONLINE else AdminAlertStatus.SKIPPED_DISABLED,
            smsAttempted = false,
            needsOnlineDispatch = false,
            errorMessage = if (onlineEnabled) "" else "অনলাইন নোটিফিকেশন সেটিংস থেকে বন্ধ আছে।",
            recipientPhoneMasked = "",
            createdAtMs = nowMs,
            updatedAtMs = nowMs
        )
        store.upsertAlert(initialRecord)
        _localAdminAlertLogs.value = store.loadAlerts()
        viewModelScope.launch {
            repository.upsertAdminAlertLog(initialRecord)
        }
        return
    }

    // Device is offline: transaction queued in Room. Evaluate Offline SMS Fallback strictly.
    if (!smsEnabled) {
        val status = if (onlineEnabled) AdminAlertStatus.PENDING_ONLINE else AdminAlertStatus.SKIPPED_DISABLED
        val msg = if (onlineEnabled) {
            "ইন্টারনেট নেই (অফলাইন SMS বন্ধ)। ইন্টারনেট চালু হলে অনলাইন পুশ পাঠানো হবে।"
        } else {
            "অনলাইন ও SMS নোটিফিকেশন উভয়ই বন্ধ রাখা হয়েছে।"
        }
        val rec = AdminTransactionAlertRecord(
            id = cleanTxId,
            alertId = cleanTxId,
            transactionId = cleanTxId,
            entityDocId = entityDocId,
            memberName = safeName,
            memberCode = safeCode,
            transactionType = transactionType,
            amount = amount,
            dateTimeText = safeTime,
            channel = AdminAlertChannel.ONLINE_FCM,
            status = status,
            smsAttempted = false,
            needsOnlineDispatch = onlineEnabled,
            errorMessage = msg,
            recipientPhoneMasked = "",
            createdAtMs = nowMs,
            updatedAtMs = nowMs
        )
        store.upsertAlert(rec)
        _localAdminAlertLogs.value = store.loadAlerts()
        return
    }

    // Offline SMS is enabled — validate Admin phone, SEND_SMS permission, and SIM/network readiness.
    val normalizedPhone = SmsSegmentCalculator.normalizePhoneNumber(notifPhone)
    if (!SmsSegmentCalculator.isValidPhoneNumber(normalizedPhone)) {
        val rec = AdminTransactionAlertRecord(
            id = cleanTxId,
            alertId = cleanTxId,
            transactionId = cleanTxId,
            entityDocId = entityDocId,
            memberName = safeName,
            memberCode = safeCode,
            transactionType = transactionType,
            amount = amount,
            dateTimeText = safeTime,
            channel = AdminAlertChannel.OFFLINE_SMS,
            status = AdminAlertStatus.PENDING_SMS,
            smsAttempted = false,
            needsOnlineDispatch = onlineEnabled,
            errorMessage = "অ্যাডমিন নোটিফিকেশন নম্বর সেটিংসে যুক্ত বা সঠিক নয়।",
            recipientPhoneMasked = "",
            createdAtMs = nowMs,
            updatedAtMs = nowMs
        )
        store.upsertAlert(rec)
        _localAdminAlertLogs.value = store.loadAlerts()
        _snackbarEvents.tryEmit("অফলাইন SMS পাঠাতে সেটিংসে অ্যাডমিন নোটিফিকেশন নম্বর যোগ করুন।")
        return
    }

    val ctx = appContext
    val engine = directSmsEngine
    if (ctx == null || engine == null) {
        val rec = AdminTransactionAlertRecord(
            id = cleanTxId,
            alertId = cleanTxId,
            transactionId = cleanTxId,
            entityDocId = entityDocId,
            memberName = safeName,
            memberCode = safeCode,
            transactionType = transactionType,
            amount = amount,
            dateTimeText = safeTime,
            channel = AdminAlertChannel.OFFLINE_SMS,
            status = AdminAlertStatus.PENDING_SMS,
            smsAttempted = false,
            needsOnlineDispatch = onlineEnabled,
            errorMessage = "SMS ইঞ্জিন প্রস্তুত নয়। ইন্টারনেট ফিরলে অনলাইনে পাঠানো হবে।",
            recipientPhoneMasked = maskedPhone,
            createdAtMs = nowMs,
            updatedAtMs = nowMs
        )
        store.upsertAlert(rec)
        _localAdminAlertLogs.value = store.loadAlerts()
        return
    }

    // STRICT REQUIREMENT: NEVER attempt or send SMS without granted SEND_SMS permission
    if (!DirectSmsEngine.hasSendSmsPermission(ctx)) {
        val rec = AdminTransactionAlertRecord(
            id = cleanTxId,
            alertId = cleanTxId,
            transactionId = cleanTxId,
            entityDocId = entityDocId,
            memberName = safeName,
            memberCode = safeCode,
            transactionType = transactionType,
            amount = amount,
            dateTimeText = safeTime,
            channel = AdminAlertChannel.OFFLINE_SMS,
            status = AdminAlertStatus.PENDING_SMS,
            smsAttempted = false,
            needsOnlineDispatch = onlineEnabled,
            errorMessage = "SEND_SMS অনুমতি না থাকায় SMS পাঠানো হয়নি। সেটিংস থেকে অনুমতি দিন।",
            recipientPhoneMasked = maskedPhone,
            createdAtMs = nowMs,
            updatedAtMs = nowMs
        )
        store.upsertAlert(rec)
        _localAdminAlertLogs.value = store.loadAlerts()
        _snackbarEvents.tryEmit("ইন্টারনেট নেই ও SEND_SMS অনুমতি নেই। সেটিংস থেকে SMS অনুমতি দিন।")
        return
    }

    // STRICT REQUIREMENT: If SIM absent / airplane mode / no network / locked, keep PENDING (never falsely Sent)
    val cellularError = DirectSmsEngine.checkCellularReadiness(ctx)
    if (cellularError != null) {
        val rec = AdminTransactionAlertRecord(
            id = cleanTxId,
            alertId = cleanTxId,
            transactionId = cleanTxId,
            entityDocId = entityDocId,
            memberName = safeName,
            memberCode = safeCode,
            transactionType = transactionType,
            amount = amount,
            dateTimeText = safeTime,
            channel = AdminAlertChannel.OFFLINE_SMS,
            status = AdminAlertStatus.PENDING_SMS,
            smsAttempted = false,
            needsOnlineDispatch = onlineEnabled,
            errorMessage = cellularError,
            recipientPhoneMasked = maskedPhone,
            createdAtMs = nowMs,
            updatedAtMs = nowMs
        )
        store.upsertAlert(rec)
        _localAdminAlertLogs.value = store.loadAlerts()
        _snackbarEvents.tryEmit(cellularError)
        return
    }

    // Insert initial record then acquire atomic single-SMS lock
    val pendingRecord = AdminTransactionAlertRecord(
        id = cleanTxId,
        alertId = cleanTxId,
        transactionId = cleanTxId,
        entityDocId = entityDocId,
        memberName = safeName,
        memberCode = safeCode,
        transactionType = transactionType,
        amount = amount,
        dateTimeText = safeTime,
        channel = AdminAlertChannel.OFFLINE_SMS,
        status = AdminAlertStatus.PENDING_SMS,
        smsAttempted = false,
        needsOnlineDispatch = onlineEnabled,
        errorMessage = "",
        recipientPhoneMasked = maskedPhone,
        createdAtMs = nowMs,
        updatedAtMs = nowMs
    )
    store.upsertAlert(pendingRecord)
    if (!store.tryAcquireSmsDispatchLock(cleanTxId)) {
        _localAdminAlertLogs.value = store.loadAlerts()
        return
    }
    _localAdminAlertLogs.value = store.loadAlerts()

    val smsBody = AdminAlertLogStore.buildAdminTransactionAlertSms(
        memberName = safeName,
        memberCode = safeCode,
        transactionType = transactionType,
        amount = amount,
        transactionId = cleanTxId,
        dateTimeText = safeTime
    )
    val chosenSim = availableSims.value.firstOrNull { it.isDefault }
        ?: availableSims.value.firstOrNull()
        ?: SimCardInfo()

    engine.sendDirectSms(
        smsCode = "ADM_$cleanTxId",
        phoneNumber = normalizedPhone,
        message = smsBody,
        simCard = chosenSim
    ) { smsStatus, errMsg ->
        viewModelScope.launch {
            val mappedStatus = when (smsStatus) {
                "DELIVERED" -> AdminAlertStatus.DELIVERED_SMS
                "SENT_TO_NETWORK" -> AdminAlertStatus.SENT_SMS
                else -> AdminAlertStatus.FAILED_SMS
            }
            val updated = store.updateStatus(
                transactionId = cleanTxId,
                newStatus = mappedStatus,
                channel = AdminAlertChannel.OFFLINE_SMS,
                needsOnlineDispatch = onlineEnabled,
                errorMessage = if (mappedStatus == AdminAlertStatus.FAILED_SMS) {
                    errMsg.ifBlank { "সিমের মাধ্যমে SMS পাঠানো যায়নি।" }
                } else {
                    ""
                }
            )
            _localAdminAlertLogs.value = store.loadAlerts()
            if (updated != null && _isOnline.value) {
                repository.upsertAdminAlertLog(updated)
            }
        }
    }
}

internal suspend fun SocietyViewModel.onOfflineOperationsSyncedForAdminAlerts(
    syncedEntityIds: List<String>
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) return
    val store = adminAlertLogStore ?: return
    val onlineEnabled = settings.value.adminOnlineNotificationEnabled
    val syncedSet = syncedEntityIds.filter { it.isNotBlank() }.toSet()

    // 1. Offline docs newly synced in this batch already fired Firestore Cloud Function triggers on creation
    if (syncedSet.isNotEmpty()) {
        store.loadAlerts().forEach { rec ->
            if (rec.entityDocId in syncedSet && rec.needsOnlineDispatch) {
                val alreadySmsSent = rec.status == AdminAlertStatus.SENT_SMS || rec.status == AdminAlertStatus.DELIVERED_SMS
                val updated = if (alreadySmsSent) {
                    store.updateStatus(
                        transactionId = rec.transactionId,
                        newStatus = rec.status,
                        channel = rec.channel,
                        needsOnlineDispatch = false,
                        errorMessage = ""
                    )
                } else {
                    store.updateStatus(
                        transactionId = rec.transactionId,
                        newStatus = if (onlineEnabled) AdminAlertStatus.SENT_ONLINE else AdminAlertStatus.SKIPPED_DISABLED,
                        channel = AdminAlertChannel.ONLINE_FCM,
                        needsOnlineDispatch = false,
                        errorMessage = if (onlineEnabled) "" else "অনলাইন নোটিফিকেশন বন্ধ থাকায় পুশ পাঠানো হয়নি।"
                    )
                }
                if (updated != null) {
                    repository.upsertAdminAlertLog(updated)
                }
            }
        }
        _localAdminAlertLogs.value = store.loadAlerts()
    }

    // 2. Dispatch any leftover alerts needing online push whose Firestore doc is no longer queued in Room
    dispatchStandalonePendingOnlineAlerts()
}

internal suspend fun SocietyViewModel.syncPreOfflineSmsSentAlertLogsBeforeSync(
    targetEntityIds: Set<String> = emptySet()
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN || !_isOnline.value) return
    val store = adminAlertLogStore ?: return
    val queuedEntityIds = if (targetEntityIds.isNotEmpty()) {
        targetEntityIds
    } else {
        offlineDao?.getAllOperationsSync()?.map { it.entityId }?.filter { it.isNotBlank() }?.toSet().orEmpty()
    }
    if (queuedEntityIds.isEmpty()) return

    var changed = false
    store.loadAlerts().forEach { rec ->
        val alreadySmsSent = rec.status == AdminAlertStatus.SENT_SMS || rec.status == AdminAlertStatus.DELIVERED_SMS
        if (alreadySmsSent && rec.entityDocId in queuedEntityIds && rec.needsOnlineDispatch) {
            val updated = store.updateStatus(
                transactionId = rec.transactionId,
                newStatus = rec.status,
                channel = rec.channel,
                needsOnlineDispatch = false,
                errorMessage = ""
            ) ?: rec.copy(needsOnlineDispatch = false)
            repository.upsertAdminAlertLog(updated)
            changed = true
        }
    }
    if (changed) {
        _localAdminAlertLogs.value = store.loadAlerts()
    }
}

fun SocietyViewModel.syncPendingAdminTransactionAlertsNow(showToast: Boolean = false) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) return
    if (!_isOnline.value) {
        if (showToast) {
            _snackbarEvents.tryEmit("অনলাইনে সিঙ্ক করতে ইন্টারনেট সংযোগ চালু করুন।")
        }
        return
    }
    viewModelScope.launch {
        if (offlineDao != null && offlineSyncEngine != null && pendingOperations.value.isNotEmpty()) {
            syncPreOfflineSmsSentAlertLogsBeforeSync()
            val res = offlineSyncEngine.syncAllPending()
            if (res.syncedCount > 0) markSyncedNow()
            onOfflineOperationsSyncedForAdminAlerts(res.syncedEntityIds)
        } else {
            dispatchStandalonePendingOnlineAlerts()
        }
        if (showToast) {
            _snackbarEvents.tryEmit("পেন্ডিং অ্যাডমিন নোটিফিকেশন সিঙ্ক সম্পন্ন হয়েছে।")
        }
    }
}

private suspend fun SocietyViewModel.dispatchStandalonePendingOnlineAlerts() {
    if (!_isOnline.value) return
    val store = adminAlertLogStore ?: return
    val queuedEntityIds = offlineDao?.getAllOperationsSync()?.map { it.entityId }?.toSet().orEmpty()
    val onlineEnabled = settings.value.adminOnlineNotificationEnabled

    val candidates = store.loadAlerts().filter { rec ->
        rec.needsOnlineDispatch && (rec.entityDocId.isBlank() || rec.entityDocId !in queuedEntityIds)
    }
    if (candidates.isEmpty()) return

    candidates.forEach { rec ->
        val alreadySmsSent = rec.status == AdminAlertStatus.SENT_SMS || rec.status == AdminAlertStatus.DELIVERED_SMS
        if (!onlineEnabled) {
            val updated = if (alreadySmsSent) {
                store.updateStatus(rec.transactionId, rec.status, rec.channel, needsOnlineDispatch = false)
            } else {
                store.updateStatus(
                    rec.transactionId,
                    AdminAlertStatus.SKIPPED_DISABLED,
                    AdminAlertChannel.ONLINE_FCM,
                    needsOnlineDispatch = false,
                    errorMessage = "অনলাইন নোটিফিকেশন সেটিংস থেকে বন্ধ আছে।"
                )
            }
            if (updated != null) repository.upsertAdminAlertLog(updated)
            return@forEach
        }

        if (!paymentApiClient.isConfigured()) return@forEach

        paymentApiClient.dispatchAdminTransactionAlert(rec, forceRetry = false).fold(
            onSuccess = {
                val updated = if (alreadySmsSent) {
                    store.updateStatus(rec.transactionId, rec.status, rec.channel, needsOnlineDispatch = false, errorMessage = "")
                } else {
                    store.updateStatus(
                        rec.transactionId,
                        AdminAlertStatus.SENT_ONLINE,
                        AdminAlertChannel.ONLINE_FCM,
                        needsOnlineDispatch = false,
                        errorMessage = ""
                    )
                }
                if (updated != null) repository.upsertAdminAlertLog(updated)
            },
            onFailure = { err ->
                if (!alreadySmsSent) {
                    val updated = store.updateStatus(
                        rec.transactionId,
                        AdminAlertStatus.FAILED_ONLINE,
                        AdminAlertChannel.ONLINE_FCM,
                        needsOnlineDispatch = true,
                        errorMessage = err.localizedMessage ?: "অনলাইন পুশ পাঠানো যায়নি।"
                    )
                    if (updated != null) repository.upsertAdminAlertLog(updated)
                }
            }
        )
    }
    _localAdminAlertLogs.value = store.loadAlerts()
}

fun SocietyViewModel.retryAdminTransactionAlert(alert: AdminTransactionAlertRecord) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) return
    val store = adminAlertLogStore ?: return
    val txId = alert.transactionId.ifBlank { alert.alertId }

    // Never resend if already sent online or via SMS
    if (alert.status == AdminAlertStatus.SENT_ONLINE ||
        alert.status == AdminAlertStatus.SENT_SMS ||
        alert.status == AdminAlertStatus.DELIVERED_SMS
    ) {
        _snackbarEvents.tryEmit("এই লেনদেনের নোটিফিকেশন ইতিমধ্যেই পাঠানো হয়েছে।")
        return
    }

    if (_isOnline.value) {
        viewModelScope.launch {
            val stillQueued = offlineDao?.getAllOperationsSync()?.any { it.entityId == alert.entityDocId } == true
            if (stillQueued && offlineSyncEngine != null) {
                syncPreOfflineSmsSentAlertLogsBeforeSync(setOfNotNull(alert.entityDocId.takeIf { it.isNotBlank() }))
                val res = offlineSyncEngine.syncAllPending()
                if (res.syncedCount > 0) markSyncedNow()
                onOfflineOperationsSyncedForAdminAlerts(res.syncedEntityIds)
                _snackbarEvents.tryEmit("অফলাইন লেনদেন সিঙ্ক ও নোটিফিকেশন আপডেট সম্পন্ন হয়েছে।")
                return@launch
            }
            if (!settings.value.adminOnlineNotificationEnabled) {
                _snackbarEvents.tryEmit("সেটিংস থেকে অনলাইন নোটিফিকেশন বন্ধ আছে।")
                return@launch
            }
            if (!paymentApiClient.isConfigured()) {
                _snackbarEvents.tryEmit("সার্ভার URL কনফিগার করা নেই।")
                return@launch
            }
            paymentApiClient.dispatchAdminTransactionAlert(alert, forceRetry = true).fold(
                onSuccess = {
                    val updated = store.updateStatus(
                        transactionId = txId,
                        newStatus = AdminAlertStatus.SENT_ONLINE,
                        channel = AdminAlertChannel.ONLINE_FCM,
                        needsOnlineDispatch = false,
                        errorMessage = ""
                    ) ?: alert.copy(
                        status = AdminAlertStatus.SENT_ONLINE,
                        channel = AdminAlertChannel.ONLINE_FCM,
                        needsOnlineDispatch = false,
                        errorMessage = "",
                        updatedAtMs = System.currentTimeMillis()
                    )
                    _localAdminAlertLogs.value = store.loadAlerts()
                    repository.upsertAdminAlertLog(updated)
                    _snackbarEvents.tryEmit("অনলাইন নোটিফিকেশন পুনরায় পাঠানো হয়েছে!")
                },
                onFailure = { err ->
                    val errText = err.localizedMessage ?: "পুনরায় অনলাইন পুশ পাঠানো ব্যর্থ হয়েছে।"
                    val updated = store.updateStatus(
                        transactionId = txId,
                        newStatus = AdminAlertStatus.FAILED_ONLINE,
                        channel = AdminAlertChannel.ONLINE_FCM,
                        needsOnlineDispatch = true,
                        errorMessage = errText
                    )
                    _localAdminAlertLogs.value = store.loadAlerts()
                    if (updated != null) repository.upsertAdminAlertLog(updated)
                    _snackbarEvents.tryEmit(errText)
                }
            )
        }
        return
    }

    // Offline Retry: strictly allowed ONLY if SMS has NEVER been attempted before for this Transaction ID
    if (alert.smsAttempted) {
        _snackbarEvents.tryEmit("ডুপ্লিকেট এড়াতে একই Transaction ID-তে দ্বিতীয়বার SMS পাঠানো হবে না। ইন্টারনেট চালু করে অনলাইনে পাঠান।")
        return
    }
    if (!settings.value.adminSmsNotificationEnabled) {
        _snackbarEvents.tryEmit("অফলাইন SMS চালু নেই। ইন্টারনেট এলে অনলাইনে পাঠানো হবে।")
        return
    }
    val ctx = appContext ?: return
    val engine = directSmsEngine ?: return
    val phone = _adminNotificationPhone.value.ifBlank { store.loadAdminNotificationPhone() }.trim()
    val normPhone = SmsSegmentCalculator.normalizePhoneNumber(phone)
    if (!SmsSegmentCalculator.isValidPhoneNumber(normPhone)) {
        _snackbarEvents.tryEmit("অ্যাডমিন নোটিফিকেশন নম্বর সেটিংসে যুক্ত নেই।")
        return
    }
    if (!DirectSmsEngine.hasSendSmsPermission(ctx)) {
        _snackbarEvents.tryEmit("SEND_SMS অনুমতি নেই। সেটিংস থেকে অনুমতি দিন।")
        return
    }
    val cellularErr = DirectSmsEngine.checkCellularReadiness(ctx)
    if (cellularErr != null) {
        store.updateStatus(txId, AdminAlertStatus.PENDING_SMS, AdminAlertChannel.OFFLINE_SMS, errorMessage = cellularErr)
        _localAdminAlertLogs.value = store.loadAlerts()
        _snackbarEvents.tryEmit(cellularErr)
        return
    }
    store.upsertAlert(alert)
    if (!store.tryAcquireSmsDispatchLock(txId)) {
        _snackbarEvents.tryEmit("এই লেনদেনের জন্য SMS ইতিমধ্যেই প্রক্রিয়াধীন বা পাঠানো হয়েছে।")
        return
    }
    _localAdminAlertLogs.value = store.loadAlerts()

    val smsBody = AdminAlertLogStore.buildAdminTransactionAlertSms(
        memberName = alert.memberName,
        memberCode = alert.memberCode,
        transactionType = alert.transactionType,
        amount = alert.amount,
        transactionId = txId,
        dateTimeText = alert.dateTimeText
    )
    val chosenSim = availableSims.value.firstOrNull { it.isDefault }
        ?: availableSims.value.firstOrNull()
        ?: SimCardInfo()

    engine.sendDirectSms(
        smsCode = "ADM_$txId",
        phoneNumber = normPhone,
        message = smsBody,
        simCard = chosenSim
    ) { smsStatus, errMsg ->
        viewModelScope.launch {
            val mappedStatus = when (smsStatus) {
                "DELIVERED" -> AdminAlertStatus.DELIVERED_SMS
                "SENT_TO_NETWORK" -> AdminAlertStatus.SENT_SMS
                else -> AdminAlertStatus.FAILED_SMS
            }
            val updated = store.updateStatus(
                transactionId = txId,
                newStatus = mappedStatus,
                channel = AdminAlertChannel.OFFLINE_SMS,
                needsOnlineDispatch = settings.value.adminOnlineNotificationEnabled,
                errorMessage = if (mappedStatus == AdminAlertStatus.FAILED_SMS) errMsg else ""
            )
            _localAdminAlertLogs.value = store.loadAlerts()
            if (updated != null && _isOnline.value) {
                repository.upsertAdminAlertLog(updated)
            }
        }
    }
}

fun SocietyViewModel.deleteAdminTransactionAlert(alertId: String) {
    if (accessState.value != UserAccessState.SUPER_ADMIN || alertId.isBlank()) return
    adminAlertLogStore?.deleteAlert(alertId)
    _localAdminAlertLogs.value = adminAlertLogStore?.loadAlerts().orEmpty()
    if (_isOnline.value) {
        viewModelScope.launch {
            repository.deleteAdminAlertLog(alertId)
        }
    }
}
