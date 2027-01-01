package com.example.sms

import android.content.Context
import com.example.data.AdminAlertChannel
import com.example.data.AdminAlertStatus
import com.example.data.AdminTransactionAlertRecord
import com.example.data.AdminTransactionAlertType
import com.example.payment.PaymentJson
import com.example.util.BengaliFormatters
import kotlin.math.roundToLong

/**
 * Thread-safe local store for Admin Transaction Alert Logs & Protected Notification Phone.
 * - Keyed by unique `transactionId` so duplicate SMS/alerts for the same transaction are strictly prevented.
 * - Persists History (Sent Online / Sent SMS), Pending (Pending Online / Pending SMS), and Failed records locally
 *   even when offline.
 */
class AdminAlertLogStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()
    private val memberSmsGuard = MemberSmsDispatchGuard(
        initialSentIds = prefs.getStringSet(KEY_MEMBER_SENT_SMS_TX_IDS, emptySet()).orEmpty()
    )

    fun isMemberAutoSmsConsentAccepted(): Boolean = synchronized(lock) {
        prefs.getBoolean(KEY_MEMBER_AUTO_SMS_CONSENT, false)
    }

    fun setMemberAutoSmsConsentAccepted(accepted: Boolean) = synchronized(lock) {
        prefs.edit().putBoolean(KEY_MEMBER_AUTO_SMS_CONSENT, accepted).apply()
    }

    fun isMemberAccountSmsEnabled(): Boolean = synchronized(lock) {
        prefs.getBoolean(KEY_MEMBER_ACCOUNT_AUTO_SMS_ENABLED, true)
    }

    fun setMemberAccountSmsEnabled(enabled: Boolean) = synchronized(lock) {
        prefs.edit().putBoolean(KEY_MEMBER_ACCOUNT_AUTO_SMS_ENABLED, enabled).apply()
    }

    fun isMemberSmsAlreadySent(transactionId: String): Boolean =
        memberSmsGuard.isAlreadySent(transactionId)

    fun tryAcquireMemberSmsDispatch(transactionId: String): Boolean =
        memberSmsGuard.tryAcquireDispatch(transactionId)

    fun markMemberSmsSent(transactionId: String) = synchronized(lock) {
        memberSmsGuard.markSent(transactionId)
        val snapshot = memberSmsGuard.snapshotSentIds().takeLast(MAX_SENT_TX_LOCKS).toSet()
        prefs.edit().putStringSet(KEY_MEMBER_SENT_SMS_TX_IDS, snapshot).apply()
    }

    fun markMemberSmsNotSent(transactionId: String) {
        memberSmsGuard.markNotSent(transactionId)
    }

    fun clearMemberSmsSentForRetry(transactionId: String) = synchronized(lock) {
        memberSmsGuard.clearSentForRetry(transactionId)
        val snapshot = memberSmsGuard.snapshotSentIds().takeLast(MAX_SENT_TX_LOCKS).toSet()
        prefs.edit().putStringSet(KEY_MEMBER_SENT_SMS_TX_IDS, snapshot).apply()
    }

    fun loadAdminNotificationPhone(): String = synchronized(lock) {
        prefs.getString(KEY_ADMIN_NOTIF_PHONE, "").orEmpty().trim()
    }

    fun saveAdminNotificationPhone(phone: String) = synchronized(lock) {
        val clean = phone.trim().take(30)
        prefs.edit().putString(KEY_ADMIN_NOTIF_PHONE, clean).apply()
    }

    fun clearPrivateConfig() = synchronized(lock) {
        prefs.edit()
            .remove(KEY_ADMIN_NOTIF_PHONE)
            .apply()
    }

    fun loadAlerts(): List<AdminTransactionAlertRecord> = synchronized(lock) {
        val raw = prefs.getString(KEY_ALERTS_JSON, null) ?: return@synchronized emptyList()
        parseAlertsJson(raw)
    }

    fun findByTransactionId(transactionId: String): AdminTransactionAlertRecord? = synchronized(lock) {
        val key = transactionId.trim()
        if (key.isBlank()) return@synchronized null
        loadAlerts().firstOrNull { it.transactionId == key || it.alertId == key }
    }

    fun upsertAlert(record: AdminTransactionAlertRecord): AdminTransactionAlertRecord = synchronized(lock) {
        val list = loadAlerts().toMutableList()
        val key = record.transactionId.ifBlank { record.alertId }
        val now = System.currentTimeMillis()
        val idx = list.indexOfFirst { it.transactionId == key || it.alertId == record.alertId }
        val existing = if (idx >= 0) list[idx] else null
        val saved = record.copy(
            alertId = record.alertId.ifBlank { key },
            transactionId = key,
            smsAttempted = record.smsAttempted || (existing?.smsAttempted == true),
            createdAtMs = if (existing != null && existing.createdAtMs > 0L) existing.createdAtMs else record.createdAtMs.takeIf { it > 0L } ?: now,
            updatedAtMs = now
        )
        if (idx >= 0) {
            list[idx] = saved
        } else {
            list.add(0, saved)
        }
        persistAlerts(list.sortedByDescending { it.updatedAtMs.coerceAtLeast(it.createdAtMs) }.take(MAX_STORED_ALERTS))
        saved
    }

    /**
     * Atomically checks and acquires the single-SMS lock for [transactionId].
     * Returns true ONLY if SMS has never been attempted or sent for this transactionId.
     */
    fun tryAcquireSmsDispatchLock(transactionId: String): Boolean = synchronized(lock) {
        val key = transactionId.trim()
        if (key.isBlank()) return@synchronized false
        val list = loadAlerts().toMutableList()
        val idx = list.indexOfFirst { it.transactionId == key || it.alertId == key }
        if (idx < 0) return@synchronized false
        val existing = list[idx]
        if (existing.smsAttempted ||
            existing.status == AdminAlertStatus.SENT_SMS ||
            existing.status == AdminAlertStatus.DELIVERED_SMS ||
            existing.status == AdminAlertStatus.SENT_ONLINE
        ) {
            return@synchronized false
        }
        list[idx] = existing.copy(
            smsAttempted = true,
            status = AdminAlertStatus.SENDING_SMS,
            channel = AdminAlertChannel.OFFLINE_SMS,
            errorMessage = "",
            updatedAtMs = System.currentTimeMillis()
        )
        persistAlerts(list)
        true
    }

    fun updateStatus(
        transactionId: String,
        newStatus: String,
        channel: String? = null,
        needsOnlineDispatch: Boolean? = null,
        errorMessage: String? = null
    ): AdminTransactionAlertRecord? = synchronized(lock) {
        val key = transactionId.trim()
        if (key.isBlank()) return@synchronized null
        val list = loadAlerts().toMutableList()
        val idx = list.indexOfFirst { it.transactionId == key || it.alertId == key }
        if (idx < 0) return@synchronized null
        val existing = list[idx]
        val updated = existing.copy(
            status = newStatus,
            channel = channel ?: existing.channel,
            needsOnlineDispatch = needsOnlineDispatch ?: existing.needsOnlineDispatch,
            errorMessage = errorMessage ?: existing.errorMessage,
            updatedAtMs = System.currentTimeMillis()
        )
        list[idx] = updated
        persistAlerts(list)
        updated
    }

    fun deleteAlert(alertId: String) = synchronized(lock) {
        val list = loadAlerts().filterNot { it.alertId == alertId || it.transactionId == alertId }
        persistAlerts(list)
    }

    private fun persistAlerts(list: List<AdminTransactionAlertRecord>) {
        prefs.edit().putString(KEY_ALERTS_JSON, serializeAlertsJson(list)).apply()
    }

    companion object {
        private const val PREFS_NAME = "somiti_admin_transaction_alerts"
        private const val KEY_ALERTS_JSON = "alerts_json"
        private const val KEY_ADMIN_NOTIF_PHONE = "admin_notification_phone_private"
        private const val KEY_MEMBER_AUTO_SMS_CONSENT = "member_auto_sms_consent_accepted"
        private const val KEY_MEMBER_ACCOUNT_AUTO_SMS_ENABLED = "member_account_auto_sms_enabled"
        private const val KEY_MEMBER_SENT_SMS_TX_IDS = "member_sent_sms_tx_ids"
        private const val MAX_STORED_ALERTS = 300
        private const val MAX_SENT_TX_LOCKS = 800

        fun maskPhone(phone: String): String {
            val clean = SmsSegmentCalculator.normalizePhoneNumber(phone)
            if (clean.length < 7) return if (clean.isBlank()) "" else "****"
            return "${clean.take(3)}****${clean.takeLast(4)}"
        }

        fun transactionTypeLabelBn(transactionType: String): String = when (transactionType.uppercase()) {
            AdminTransactionAlertType.SAVINGS_WITHDRAWAL, "WITHDRAWAL" -> "উত্তোলন"
            AdminTransactionAlertType.LOAN -> "ঋণ"
            else -> "সঞ্চয় জমা"
        }

        /**
         * Formats the automatic Admin SMS notification containing ONLY this single transaction's details.
         * Never exposes any other member's information or balances.
         */
        fun buildAdminTransactionAlertSms(
            memberName: String,
            memberCode: String,
            transactionType: String,
            amount: Double,
            transactionId: String,
            dateTimeText: String
        ): String {
            val cleanName = memberName.trim().ifBlank { "সদস্য" }.take(40)
            val cleanCode = memberCode.trim().take(24)
            val memberPart = if (cleanCode.isNotBlank()) "$cleanName ($cleanCode)" else cleanName
            val typeLabel = transactionTypeLabelBn(transactionType)
            val roundedAmount = amount.roundToLong().coerceAtLeast(0L)
            val cleanTx = transactionId.trim().take(40)
            val cleanTime = dateTimeText.trim().ifBlank { BengaliFormatters.currentIsoDateTime() }
            return "বমাআস $typeLabel: ৳$roundedAmount | সদস্য: $memberPart | TX: $cleanTx | $cleanTime"
        }

        fun serializeAlertsJson(list: List<AdminTransactionAlertRecord>): String {
            return list.joinToString(prefix = "[", postfix = "]", separator = ",") { rec ->
                PaymentJson.serializeObject(
                    linkedMapOf(
                        "id" to rec.id,
                        "alertId" to rec.alertId,
                        "transactionId" to rec.transactionId,
                        "entityDocId" to rec.entityDocId,
                        "memberName" to rec.memberName,
                        "memberCode" to rec.memberCode,
                        "transactionType" to rec.transactionType,
                        "amount" to rec.amount,
                        "dateTimeText" to rec.dateTimeText,
                        "channel" to rec.channel,
                        "status" to rec.status,
                        "smsAttempted" to rec.smsAttempted,
                        "needsOnlineDispatch" to rec.needsOnlineDispatch,
                        "errorMessage" to rec.errorMessage,
                        "recipientPhoneMasked" to rec.recipientPhoneMasked,
                        "createdAtMs" to rec.createdAtMs,
                        "updatedAtMs" to rec.updatedAtMs
                    )
                )
            }
        }

        fun parseAlertsJson(raw: String): List<AdminTransactionAlertRecord> = runCatching {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return@runCatching emptyList()
            val wrapper = if (trimmed.startsWith("[")) "{\"items\":$trimmed}" else trimmed
            val root = PaymentJson.parseObject(wrapper)
            val arr = root["items"] as? List<*> ?: return@runCatching emptyList()
            arr.mapNotNull { item ->
                val o = item as? Map<*, *> ?: return@mapNotNull null
                fun str(k: String, def: String = ""): String =
                    (o[k] as? String)?.takeIf { it.isNotEmpty() } ?: o[k]?.toString() ?: def
                fun bool(k: String, def: Boolean = false): Boolean = when (val v = o[k]) {
                    is Boolean -> v
                    is String -> v.equals("true", ignoreCase = true)
                    else -> def
                }
                fun dbl(k: String, def: Double = 0.0): Double = when (val v = o[k]) {
                    is Number -> v.toDouble()
                    is String -> v.toDoubleOrNull() ?: def
                    else -> def
                }
                fun lng(k: String, def: Long = 0L): Long = when (val v = o[k]) {
                    is Number -> v.toLong()
                    is String -> v.toLongOrNull() ?: def
                    else -> def
                }
                val txId = str("transactionId")
                val alertId = str("alertId").ifBlank { txId }
                if (txId.isBlank() && alertId.isBlank()) return@mapNotNull null
                AdminTransactionAlertRecord(
                    id = str("id").ifBlank { alertId },
                    alertId = alertId,
                    transactionId = txId.ifBlank { alertId },
                    entityDocId = str("entityDocId"),
                    memberName = str("memberName"),
                    memberCode = str("memberCode"),
                    transactionType = str("transactionType", AdminTransactionAlertType.SAVINGS_DEPOSIT),
                    amount = dbl("amount", 0.0),
                    dateTimeText = str("dateTimeText"),
                    channel = str("channel", AdminAlertChannel.ONLINE_FCM),
                    status = str("status", AdminAlertStatus.SENT_ONLINE),
                    smsAttempted = bool("smsAttempted", false),
                    needsOnlineDispatch = bool("needsOnlineDispatch", false),
                    errorMessage = str("errorMessage"),
                    recipientPhoneMasked = str("recipientPhoneMasked"),
                    createdAtMs = lng("createdAtMs", 0L),
                    updatedAtMs = lng("updatedAtMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }
}

/**
 * Thread-safe pure Kotlin lock preventing duplicate SMS dispatch for the same Transaction ID
 * across concurrent online writes, offline queue replays, and retries.
 * Allows manual retry only when a previous attempt stayed PENDING/FAILED (not sent).
 */
class MemberSmsDispatchGuard(initialSentIds: Collection<String> = emptySet()) {
    private val lock = Any()
    private val sentTxIds = LinkedHashSet<String>().apply {
        initialSentIds.map { normalizeKey(it) }.filter { it.isNotEmpty() }.forEach(::add)
    }
    private val inFlightTxIds = HashSet<String>()

    private fun normalizeKey(transactionId: String): String =
        MemberTransactionSmsFormatter.extractTransactionKeyFromSmsCode(transactionId)
            .trim()
            .uppercase()

    fun isAlreadySent(transactionId: String): Boolean = synchronized(lock) {
        val key = normalizeKey(transactionId)
        key.isNotEmpty() && sentTxIds.contains(key)
    }

    fun tryAcquireDispatch(transactionId: String): Boolean = synchronized(lock) {
        val key = normalizeKey(transactionId)
        if (key.isEmpty()) return@synchronized false
        if (sentTxIds.contains(key) || inFlightTxIds.contains(key)) {
            return@synchronized false
        }
        inFlightTxIds.add(key)
        true
    }

    fun markSent(transactionId: String) = synchronized(lock) {
        val key = normalizeKey(transactionId)
        if (key.isEmpty()) return@synchronized
        inFlightTxIds.remove(key)
        sentTxIds.add(key)
    }

    fun markNotSent(transactionId: String) = synchronized(lock) {
        val key = normalizeKey(transactionId)
        if (key.isEmpty()) return@synchronized
        inFlightTxIds.remove(key)
    }

    fun clearSentForRetry(transactionId: String) = synchronized(lock) {
        val key = normalizeKey(transactionId)
        if (key.isEmpty()) return@synchronized
        inFlightTxIds.remove(key)
        sentTxIds.remove(key)
    }

    fun snapshotSentIds(): List<String> = synchronized(lock) {
        sentTxIds.toList()
    }
}
