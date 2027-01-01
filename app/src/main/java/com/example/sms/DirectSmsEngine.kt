package com.example.sms

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import android.telephony.ServiceState
import android.telephony.SmsManager
import android.telephony.SmsMessage
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.data.SimCardInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Native Android SIM-based Direct SMS Engine using SmsManager & SubscriptionManager.
 * Sends SMS directly through the device's physical SIM card (SIM 1 / SIM 2) without requiring
 * an external SMS app or an internet connection.
 */
class DirectSmsEngine(context: Context) {

    private val appContext = context.applicationContext
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val actionSent = "${appContext.packageName}.ACTION_DIRECT_SMS_SENT"
    private val actionDelivered = "${appContext.packageName}.ACTION_DIRECT_SMS_DELIVERED"

    private val requestCodeSeed = AtomicInteger(1000)
    private val isReceiverRegistered = AtomicBoolean(false)

    private data class ActiveSmsTracker(
        val smsCode: String,
        val totalParts: Int,
        var sentOkParts: Int = 0,
        var failedParts: Int = 0,
        var deliveredOkParts: Int = 0,
        var firstError: String = "",
        var sentPhaseCompleted: Boolean = false,
        var timeoutJob: Job? = null,
        val onStatusUpdate: (status: String, errorMessage: String) -> Unit
    )

    private val trackers = ConcurrentHashMap<String, ActiveSmsTracker>()

    private val smsStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            val smsCode = intent.getStringExtra(EXTRA_SMS_CODE) ?: return
            val tracker = trackers[smsCode] ?: return

            when (intent.action) {
                actionSent -> handleSentResult(tracker, resultCode, intent)
                actionDelivered -> handleDeliveredResult(tracker, resultCode, intent)
            }
        }
    }

    init {
        registerReceiverIfNeeded()
    }

    private fun registerReceiverIfNeeded() {
        if (isReceiverRegistered.compareAndSet(false, true)) {
            val filter = IntentFilter().apply {
                addAction(actionSent)
                addAction(actionDelivered)
            }
            ContextCompat.registerReceiver(
                appContext,
                smsStatusReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
    }

    private fun handleSentResult(tracker: ActiveSmsTracker, resultCode: Int, intent: Intent) {
        synchronized(tracker) {
            if (resultCode == Activity.RESULT_OK) {
                tracker.sentOkParts += 1
            } else {
                tracker.failedParts += 1
                if (tracker.firstError.isBlank()) {
                    val errorCode = intent.getIntExtra("errorCode", -1)
                    tracker.firstError = mapSmsResultError(resultCode, errorCode)
                }
            }

            if (tracker.sentOkParts + tracker.failedParts >= tracker.totalParts && !tracker.sentPhaseCompleted) {
                tracker.sentPhaseCompleted = true
                tracker.timeoutJob?.cancel()
                if (tracker.failedParts > 0) {
                    trackers.remove(tracker.smsCode)
                    tracker.onStatusUpdate("FAILED", tracker.firstError.ifBlank { "সিম নেটওয়ার্ক থেকে এসএমএস পাঠানো যায়নি।" })
                } else {
                    // Carrier accepted message into SMS network. Keep tracker alive for delivery report.
                    tracker.onStatusUpdate("SENT_TO_NETWORK", "")
                    // Clean up delivery tracker after 5 minutes if carrier does not support delivery reports
                    tracker.timeoutJob = engineScope.launch {
                        delay(300_000L)
                        trackers.remove(tracker.smsCode)
                    }
                }
            }
        }
    }

    private fun handleDeliveredResult(tracker: ActiveSmsTracker, resultCode: Int, intent: Intent) {
        val tpStatus: Int? = runCatching {
            @Suppress("DEPRECATION")
            val pdu = intent.getByteArrayExtra("pdu") ?: return@runCatching null
            val format = intent.getStringExtra("format")
            val msg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !format.isNullOrBlank()) {
                SmsMessage.createFromPdu(pdu, format)
            } else {
                @Suppress("DEPRECATION")
                SmsMessage.createFromPdu(pdu)
            }
            msg?.status
        }.getOrNull()

        val outcome = evaluateDeliveryReportStatus(resultCode, tpStatus)
        synchronized(tracker) {
            when (outcome) {
                "DELIVERED" -> {
                    tracker.deliveredOkParts += 1
                    if (tracker.deliveredOkParts >= tracker.totalParts) {
                        tracker.timeoutJob?.cancel()
                        trackers.remove(tracker.smsCode)
                        tracker.onStatusUpdate("DELIVERED", "")
                    }
                }
                "PENDING_DELIVERY" -> {
                    // Phone may be switched off or unreachable; carrier SMSC is still retrying.
                    // Never falsely report DELIVERED.
                    tracker.onStatusUpdate(
                        "SENT_TO_NETWORK",
                        "প্রাপকের ফোন বন্ধ বা নেটওয়ার্কের বাইরে থাকতে পারে (ডেলিভারি অপেক্ষমাণ)।"
                    )
                }
                else -> {
                    tracker.timeoutJob?.cancel()
                    trackers.remove(tracker.smsCode)
                    tracker.onStatusUpdate(
                        "FAILED",
                        "প্রাপকের ফোন বন্ধ বা নেটওয়ার্কের বাইরে থাকায় SMS ডেলিভারি ব্যর্থ হয়েছে।"
                    )
                }
            }
        }
    }

    /**
     * Dispatches a single SMS directly via Android SmsManager using the selected physical SIM card.
     */
    fun sendDirectSms(
        smsCode: String,
        phoneNumber: String,
        message: String,
        simCard: SimCardInfo,
        onStatusUpdate: (status: String, errorMessage: String) -> Unit
    ) {
        if (!hasSendSmsPermission(appContext)) {
            onStatusUpdate("FAILED", "এসএমএস পাঠানোর অনুমতি (SEND_SMS) দেওয়া হয়নি।")
            return
        }

        val readinessError = checkCellularReadiness(appContext)
        if (readinessError != null) {
            onStatusUpdate("FAILED", readinessError)
            return
        }

        val normalizedPhone = SmsSegmentCalculator.normalizePhoneNumber(phoneNumber)
        if (!SmsSegmentCalculator.isValidPhoneNumber(normalizedPhone)) {
            onStatusUpdate("FAILED", "মোবাইল নম্বরটি সঠিক নয় ($phoneNumber)।")
            return
        }

        if (message.isBlank()) {
            onStatusUpdate("FAILED", "এসএমএস বার্তা খালি রাখা যাবে না।")
            return
        }

        // Prevent accidental duplicate dispatch while the same smsCode is already actively sending
        if (trackers.containsKey(smsCode)) {
            return
        }

        registerReceiverIfNeeded()

        try {
            val smsManager = resolveSmsManager(simCard.subscriptionId)
            val parts = smsManager.divideMessage(message)
            val totalParts = parts.size.coerceAtLeast(1)

            val tracker = ActiveSmsTracker(
                smsCode = smsCode,
                totalParts = totalParts,
                onStatusUpdate = onStatusUpdate
            )
            trackers[smsCode] = tracker

            // Safety timeout: if cellular modem never replies within 35s, avoid stuck SENDING state
            tracker.timeoutJob = engineScope.launch {
                delay(35_000L)
                val pending = trackers.remove(smsCode)
                if (pending != null && !pending.sentPhaseCompleted) {
                    pending.onStatusUpdate(
                        "FAILED",
                        "মোবাইল নেটওয়ার্ক থেকে সাড়া পাওয়া যায়নি। সিগন্যাল ও সিমের এসএমএস ব্যালেন্স পরীক্ষা করুন।"
                    )
                }
            }

            if (totalParts == 1) {
                val sentPi = buildPendingIntent(actionSent, smsCode, 0, 1)
                val deliveredPi = buildPendingIntent(actionDelivered, smsCode, 0, 1)
                smsManager.sendTextMessage(
                    normalizedPhone,
                    null,
                    parts[0],
                    sentPi,
                    deliveredPi
                )
            } else {
                val sentIntents = ArrayList<PendingIntent>(totalParts)
                val deliveryIntents = ArrayList<PendingIntent>(totalParts)
                for (i in 0 until totalParts) {
                    sentIntents.add(buildPendingIntent(actionSent, smsCode, i, totalParts))
                    deliveryIntents.add(buildPendingIntent(actionDelivered, smsCode, i, totalParts))
                }
                smsManager.sendMultipartTextMessage(
                    normalizedPhone,
                    null,
                    parts,
                    sentIntents,
                    deliveryIntents
                )
            }
        } catch (se: SecurityException) {
            trackers.remove(smsCode)?.timeoutJob?.cancel()
            onStatusUpdate("FAILED", "সিম অ্যাক্সেস বা এসএমএস পাঠানোর অনুমতি নেই। অনুগ্রহ করে অনুমতি দিন।")
        } catch (e: Exception) {
            trackers.remove(smsCode)?.timeoutJob?.cancel()
            onStatusUpdate(
                "FAILED",
                e.localizedMessage?.take(240) ?: "সিম কার্ড দিয়ে এসএমএস পাঠানো যায়নি।"
            )
        }
    }

    private fun buildPendingIntent(
        action: String,
        smsCode: String,
        partIndex: Int,
        totalParts: Int
    ): PendingIntent {
        val intent = Intent(action).apply {
            setPackage(appContext.packageName)
            putExtra(EXTRA_SMS_CODE, smsCode)
            putExtra(EXTRA_PART_INDEX, partIndex)
            putExtra(EXTRA_TOTAL_PARTS, totalParts)
        }
        val reqCode = requestCodeSeed.incrementAndGet()
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(appContext, reqCode, intent, flags)
    }

    @Suppress("DEPRECATION")
    private fun resolveSmsManager(subscriptionId: Int): SmsManager {
        val validSubId = subscriptionId >= 0 && subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = appContext.getSystemService(SmsManager::class.java)
                ?: SmsManager.getDefault()
            if (validSubId) {
                base.createForSubscriptionId(subscriptionId)
            } else {
                base
            }
        } else {
            if (validSubId) {
                SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
            } else {
                SmsManager.getDefault()
            }
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun detectActiveSims(): List<SimCardInfo> {
        val defaultSubId = SubscriptionManager.getDefaultSmsSubscriptionId()
        val validDefaultSubId = if (defaultSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && defaultSubId >= 0) {
            defaultSubId
        } else {
            -1
        }
        val results = mutableListOf<SimCardInfo>()

        if (hasReadPhoneStatePermission(appContext)) {
            runCatching {
                val subManager = appContext.getSystemService(SubscriptionManager::class.java)
                val activeList = subManager?.activeSubscriptionInfoList.orEmpty()
                activeList
                    .sortedBy { it.simSlotIndex }
                    .forEach { info ->
                        val slotNumber = info.simSlotIndex + 1
                        val carrier = info.carrierName?.toString()?.trim().orEmpty()
                            .ifBlank { info.displayName?.toString()?.trim().orEmpty() }
                            .ifBlank { "অপারেটর অজানা" }
                        val label = "SIM $slotNumber • $carrier"
                        results.add(
                            SimCardInfo(
                                subscriptionId = info.subscriptionId,
                                slotIndex = info.simSlotIndex,
                                displayName = label,
                                carrierName = carrier,
                                isDefault = info.subscriptionId == validDefaultSubId || activeList.size == 1
                            )
                        )
                    }
            }
        }

        if (results.isEmpty()) {
            val tm = appContext.getSystemService(TelephonyManager::class.java)
            val carrier = tm?.networkOperatorName?.trim().orEmpty().ifBlank { "ডিফল্ট মোবাইল নেটওয়ার্ক" }
            val modemCount = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    tm?.activeModemCount ?: 1
                } else {
                    tm?.phoneCount ?: 1
                }
            }.getOrDefault(1)
            val simHint = if (modemCount > 1 && !hasReadPhoneStatePermission(appContext)) {
                "ডিফল্ট সিম (SIM 1 / SIM 2 বাছাই করতে ফোন অনুমতি দিন)"
            } else {
                "ডিফল্ট সিম (SIM 1) • $carrier"
            }
            results.add(
                SimCardInfo(
                    subscriptionId = validDefaultSubId,
                    slotIndex = 0,
                    displayName = simHint,
                    carrierName = carrier,
                    isDefault = true
                )
            )
        }

        return results
    }

    fun release() {
        trackers.values.forEach { it.timeoutJob?.cancel() }
        trackers.clear()
        if (isReceiverRegistered.compareAndSet(true, false)) {
            runCatching { appContext.unregisterReceiver(smsStatusReceiver) }
        }
        engineScope.cancel()
    }

    companion object {
        private const val EXTRA_SMS_CODE = "extra_sms_code"
        private const val EXTRA_PART_INDEX = "extra_part_index"
        private const val EXTRA_TOTAL_PARTS = "extra_total_parts"

        fun hasSendSmsPermission(context: Context): Boolean {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.SEND_SMS
            ) == PackageManager.PERMISSION_GRANTED
        }

        fun hasReadPhoneStatePermission(context: Context): Boolean {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_PHONE_STATE
            ) == PackageManager.PERMISSION_GRANTED
        }

        fun hasAllSmsPermissions(context: Context): Boolean {
            return hasSendSmsPermission(context) && hasReadPhoneStatePermission(context)
        }

        fun isAirplaneModeOn(context: Context): Boolean {
            return runCatching {
                Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
            }.getOrDefault(false)
        }

        @SuppressLint("MissingPermission")
        fun checkCellularReadiness(context: Context): String? {
            if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) {
                return "এই ডিভাইসে সিম কার্ড / মোবাইল এসএমএস হার্ডওয়্যার পাওয়া যায়নি।"
            }
            if (isAirplaneModeOn(context)) {
                return "ফোনে এয়ারপ্লেন মোড (Airplane Mode) চালু আছে। এসএমএস পাঠাতে এয়ারপ্লেন মোড বন্ধ করুন।"
            }
            val tm = context.getSystemService(TelephonyManager::class.java)
            if (tm != null) {
                when (tm.simState) {
                    TelephonyManager.SIM_STATE_ABSENT ->
                        return "ফোনে কোনো সিম কার্ড লাগানো নেই। অনুগ্রহ করে একটি সক্রিয় সিম কার্ড সংযুক্ত করুন।"
                    TelephonyManager.SIM_STATE_PIN_REQUIRED,
                    TelephonyManager.SIM_STATE_PUK_REQUIRED ->
                        return "সিম কার্ড PIN/PUK দ্বারা লক করা আছে। আগে সিম আনলক করুন।"
                    TelephonyManager.SIM_STATE_NETWORK_LOCKED ->
                        return "সিম কার্ড নেটওয়ার্ক লক করা আছে।"
                    TelephonyManager.SIM_STATE_PERM_DISABLED ->
                        return "সিম কার্ডটি স্থায়ীভাবে নিষ্ক্রিয় অবস্থায় আছে।"
                    TelephonyManager.SIM_STATE_NOT_READY ->
                        return "সিম কার্ড এখনও প্রস্তুত নয়। সিগন্যাল সক্রিয় হলে বা অনলাইনে গেলে পাঠানো হবে।"
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasReadPhoneStatePermission(context)) {
                    val state = runCatching { tm.serviceState?.state }.getOrNull()
                    if (state == ServiceState.STATE_OUT_OF_SERVICE || state == ServiceState.STATE_POWER_OFF) {
                        return "মোবাইল নেটওয়ার্ক পাওয়া যাচ্ছে না (No Service)। সিগন্যাল বা ইন্টারনেট এলে স্বয়ংক্রিয়ভাবে পাঠানো হবে।"
                    }
                }
            }
            return null
        }

        fun isInternetConnected(context: Context): Boolean {
            return runCatching {
                val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
                val network = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(network) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }.getOrDefault(false)
        }

        private fun mapSmsResultError(resultCode: Int, radioErrorCode: Int): String {
            return when (resultCode) {
                SmsManager.RESULT_ERROR_NO_SERVICE ->
                    "মোবাইল নেটওয়ার্ক নেই (No Service)। সিগন্যাল পরীক্ষা করুন।"
                SmsManager.RESULT_ERROR_RADIO_OFF ->
                    "মোবাইল রেডিও বন্ধ বা এয়ারপ্লেন মোড চালু আছে।"
                SmsManager.RESULT_ERROR_NULL_PDU ->
                    "বার্তার ফরম্যাট (PDU) ত্রুটি। আবার চেষ্টা করুন।"
                SmsManager.RESULT_ERROR_LIMIT_EXCEEDED ->
                    "অ্যান্ড্রয়েড এসএমএস পাঠানোর সীমা অতিক্রম করেছে। কিছুক্ষণ পর চেষ্টা করুন।"
                SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED,
                SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED ->
                    "এই শর্ট কোড নম্বরে এসএমএস পাঠানোর অনুমতি নেই।"
                SmsManager.RESULT_ERROR_GENERIC_FAILURE -> {
                    if (radioErrorCode > 0) {
                        "অপারেটর থেকে ব্যর্থ হয়েছে (কোড: $radioErrorCode)। সিমের এসএমএস ব্যালেন্স ও নেটওয়ার্ক পরীক্ষা করুন।"
                    } else {
                        "সিম অপারেটর এসএমএস পাঠাতে পারেনি। সিমের পর্যাপ্ত ব্যালেন্স বা এসএমএস প্যাক আছে কিনা পরীক্ষা করুন।"
                    }
                }
                else -> "এসএমএস পাঠানো ব্যর্থ হয়েছে (কোড: $resultCode)। নেটওয়ার্ক ও ব্যালেন্স পরীক্ষা করুন।"
            }
        }

        /**
         * Evaluates Android SMS delivery report resultCode + optional 3GPP TP-Status (TP-ST).
         * - TP-ST 0x00 (0): genuinely delivered to recipient handset.
         * - TP-ST 0x20..0x3F (32..63): temporary error (phone off / unreachable, SMSC still trying).
         * - TP-ST >= 0x40 (64+) or resultCode != RESULT_OK: permanent delivery failure.
         */
        fun evaluateDeliveryReportStatus(resultCode: Int, tpStatus: Int?): String {
            if (resultCode != Activity.RESULT_OK) return "FAILED"
            if (tpStatus == null || tpStatus == 0) return "DELIVERED"
            val unsignedStatus = tpStatus and 0xFF
            return when {
                unsignedStatus == 0 -> "DELIVERED"
                unsignedStatus in 32..63 -> "PENDING_DELIVERY"
                else -> "FAILED"
            }
        }
    }
}
