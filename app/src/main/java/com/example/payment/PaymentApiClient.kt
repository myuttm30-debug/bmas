package com.example.payment

import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

data class GatewayAvailability(
    val bkashDirectConfigured: Boolean = false,
    val sslcommerzConfigured: Boolean = false,
    val autoGatewayProviders: List<String> = emptyList()
)

data class PaymentInitResult(
    val mode: String, // GATEWAY | MANUAL
    val paymentId: String,
    val status: String,
    val checkoutUrl: String = "",
    val gatewaySessionId: String = "",
    val gatewayProvider: String = "",
    val transactionId: String = "",
    val amount: Double = 0.0,
    val savingsAmount: Double = 0.0,
    val loanRepaymentAmount: Double = 0.0,
    val fineAmount: Double = 0.0,
    val message: String = ""
)

data class PaymentVerifyResult(
    val ok: Boolean,
    val paymentId: String,
    val status: String,
    val alreadyCredited: Boolean = false,
    val receiptNumber: String = "",
    val savingsTransactionId: String = "",
    val loanRepaymentId: String = "",
    val fineTransactionId: String = "",
    val amount: Double = 0.0,
    val savingsAmount: Double = 0.0,
    val loanRepaymentAmount: Double = 0.0,
    val fineAmount: Double = 0.0,
    val newSavingsTotal: Double = 0.0,
    val message: String = ""
)

data class PayableSummaryResponse(
    val memberId: String = "",
    val memberCode: String = "",
    val memberName: String = "",
    val savingsDue: Double = 0.0,
    val loanDue: Double = 0.0,
    val fineDue: Double = 0.0,
    val fineReason: String = "",
    val specialPayableEnabled: Boolean = false,
    val specialPayableAmount: Double = 0.0,
    val totalPayable: Double = 0.0,
    val hasPayableDue: Boolean = false,
    val targetLoanId: String = "",
    val targetLoanCode: String = ""
)

data class GoogleMemberLoginResult(
    val matched: Boolean = false,
    val role: String = "MEMBER",
    val memberId: String = "",
    val memberCode: String = "",
    val name: String = "",
    val email: String = "",
    val status: String = "",
    val loginEnabled: Boolean = true
)

class PaymentApiException(
    override val message: String,
    val statusCode: Int = 0,
    val code: String = "payment_error"
) : Exception(message)

/**
 * Trusted backend client for Online Savings Deposits, Gateway Verification,
 * Admin Manual Payment Review, and Real-Time Push Notification Diagnostics.
 *
 * Uses pure Kotlin JSON parsing/serialization for 100% JVM unit test compatibility.
 */
class PaymentApiClient(
    private val baseUrlProvider: () -> String = { BuildConfig.AUTH_BACKEND_URL },
    private val callFactory: Call.Factory = defaultHttpClient()
) {
    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun resolvedBaseUrl(): String = baseUrlProvider().trim().trimEnd('/')

    fun isConfigured(): Boolean {
        val url = resolvedBaseUrl()
        return url.startsWith("https://") ||
            url.startsWith("http://10.") ||
            url.startsWith("http://127.0.0.1") ||
            url.startsWith("http://localhost")
    }

    suspend fun fetchGatewayStatus(auth: FirebaseAuth? = null): Result<GatewayAvailability> {
        val token = currentIdToken(auth).getOrElse { return Result.failure(it) }
        val json = postJson("/payments/gateway-status", emptyMap(), token)
            .getOrElse { return Result.failure(it) }
        val autoList = (json["autoGatewayProviders"] as? List<*>)
            ?.mapNotNull { it?.toString()?.uppercase() }
            ?: emptyList()
        return Result.success(
            GatewayAvailability(
                bkashDirectConfigured = json.optBool("bkashDirectConfigured", false),
                sslcommerzConfigured = json.optBool("sslcommerzConfigured", false),
                autoGatewayProviders = autoList
            )
        )
    }

    suspend fun fetchPayableSummary(
        memberId: String = "",
        auth: FirebaseAuth? = null
    ): Result<PayableSummaryResponse> {
        val token = currentIdToken(auth).getOrElse { return Result.failure(it) }
        val payload = if (memberId.isNotBlank()) mapOf("memberId" to memberId.trim()) else emptyMap()
        val json = postJson("/payments/payable-summary", payload, token)
            .getOrElse { return Result.failure(it) }
        return Result.success(
            PayableSummaryResponse(
                memberId = json.optStr("memberId"),
                memberCode = json.optStr("memberCode"),
                memberName = json.optStr("memberName"),
                savingsDue = json.optDouble("savingsDue", 0.0),
                loanDue = json.optDouble("loanDue", 0.0),
                fineDue = json.optDouble("fineDue", 0.0),
                fineReason = json.optStr("fineReason"),
                specialPayableEnabled = json.optBool("specialPayableEnabled", false),
                specialPayableAmount = json.optDouble("specialPayableAmount", 0.0),
                totalPayable = json.optDouble("totalPayable", 0.0),
                hasPayableDue = json.optBool("hasPayableDue", false),
                targetLoanId = json.optStr("targetLoanId"),
                targetLoanCode = json.optStr("targetLoanCode")
            )
        )
    }

    suspend fun initiatePayment(
        amount: Double,
        provider: String,
        flowType: String,
        senderAccount: String,
        receiverAccount: String = "",
        bankName: String = "",
        transactionId: String = "",
        proofImageDataUri: String = "",
        memberId: String = "",
        auth: FirebaseAuth? = null
    ): Result<PaymentInitResult> {
        val token = currentIdToken(auth).getOrElse { return Result.failure(it) }
        val payload = linkedMapOf<String, Any?>(
            "amount" to amount,
            "provider" to provider.trim().uppercase(),
            "flowType" to flowType.trim().uppercase(),
            "senderAccount" to senderAccount.trim(),
            "receiverAccount" to receiverAccount.trim(),
            "bankName" to bankName.trim(),
            "transactionId" to transactionId.trim(),
            "proofImageDataUri" to proofImageDataUri,
            "memberId" to memberId.trim()
        )
        val json = postJson("/payments/initiate", payload, token)
            .getOrElse { return Result.failure(it) }
        return Result.success(parseInitResult(json))
    }

    suspend fun verifyPayment(
        paymentId: String,
        valId: String = "",
        auth: FirebaseAuth? = null
    ): Result<PaymentVerifyResult> {
        val token = currentIdToken(auth).getOrElse { return Result.failure(it) }
        val payload = mapOf(
            "paymentId" to paymentId.trim(),
            "valId" to valId.trim()
        )
        val json = postJson("/payments/verify", payload, token)
            .getOrElse { return Result.failure(it) }
        return Result.success(parseVerifyResult(json, fallbackPaymentId = paymentId))
    }

    suspend fun adminReviewPayment(
        paymentId: String,
        action: String, // APPROVE | REJECT | MARK_REFUNDED
        reason: String = "",
        adminName: String = "সুপার এডমিন",
        auth: FirebaseAuth? = null
    ): Result<PaymentVerifyResult> {
        val token = currentIdToken(auth).getOrElse { return Result.failure(it) }
        val payload = mapOf(
            "paymentId" to paymentId.trim(),
            "action" to action.trim().uppercase(),
            "reason" to reason.trim(),
            "adminName" to adminName.trim()
        )
        val json = postJson("/payments/admin-review", payload, token)
            .getOrElse { return Result.failure(it) }
        return Result.success(parseVerifyResult(json, fallbackPaymentId = paymentId))
    }

    suspend fun verifyGoogleMemberLogin(auth: FirebaseAuth? = null): Result<GoogleMemberLoginResult> {
        val token = currentIdToken(auth).getOrElse { return Result.failure(it) }
        val json = postJson("/auth/google-member-login", emptyMap(), token)
            .getOrElse { return Result.failure(it) }
        return Result.success(
            GoogleMemberLoginResult(
                matched = json.optBool("matched", false),
                role = json.optStr("role", "MEMBER"),
                memberId = json.optStr("memberId"),
                memberCode = json.optStr("memberCode"),
                name = json.optStr("name"),
                email = json.optStr("email"),
                status = json.optStr("status"),
                loginEnabled = json.optBool("loginEnabled", true)
            )
        )
    }

    suspend fun sendAdminTestPush(auth: FirebaseAuth? = null): Result<Int> {
        val token = currentIdToken(auth).getOrElse { return Result.failure(it) }
        val json = postJson("/notifications/admin-test", emptyMap(), token)
            .getOrElse { return Result.failure(it) }
        return Result.success(json.optInt("tokenCount", 0))
    }

    suspend fun dispatchAdminTransactionAlert(
        record: com.example.data.AdminTransactionAlertRecord,
        forceRetry: Boolean = false,
        auth: FirebaseAuth? = null
    ): Result<Boolean> {
        val token = currentIdToken(auth).getOrElse { return Result.failure(it) }
        val payload = linkedMapOf<String, Any?>(
            "entityDocId" to record.entityDocId.ifBlank { record.transactionId },
            "transactionId" to record.transactionId,
            "memberName" to record.memberName,
            "memberCode" to record.memberCode,
            "transactionType" to record.transactionType,
            "amount" to record.amount,
            "dateTimeText" to record.dateTimeText,
            "forceRetry" to forceRetry
        )
        val json = postJson("/notifications/admin-transaction-alert", payload, token)
            .getOrElse { return Result.failure(it) }
        return Result.success(json.optBool("pushSent", false) || json.optStr("reason") == "already_dispatched")
    }

    suspend fun verifyExpiredMemberships(
        todayIso: String = "",
        auth: FirebaseAuth? = null
    ): Result<Int> {
        val token = currentIdToken(auth).getOrElse { return Result.failure(it) }
        val payload = if (todayIso.isNotBlank()) mapOf("todayIso" to todayIso.trim()) else emptyMap()
        val json = postJson("/admin/members/verify-expiry", payload, token)
            .getOrElse { return Result.failure(it) }
        return Result.success(json.optInt("updatedCount", 0))
    }

    suspend fun updateMemberValidity(
        memberId: String,
        actionType: String,
        validityType: String,
        durationValue: Int,
        startDate: String,
        expiryDate: String,
        notes: String = "",
        reactivateIfExpired: Boolean = true,
        deactivateMember: Boolean = false,
        auth: FirebaseAuth? = null
    ): Result<String> {
        val token = currentIdToken(auth).getOrElse { return Result.failure(it) }
        val payload = linkedMapOf<String, Any?>(
            "memberId" to memberId.trim(),
            "actionType" to actionType.trim().uppercase(),
            "validityType" to validityType.trim().uppercase(),
            "durationValue" to durationValue,
            "startDate" to startDate.trim(),
            "expiryDate" to expiryDate.trim(),
            "notes" to notes.trim(),
            "reactivateIfExpired" to reactivateIfExpired,
            "deactivateMember" to deactivateMember
        )
        val json = postJson("/admin/members/update-validity", payload, token)
            .getOrElse { return Result.failure(it) }
        return Result.success(json.optStr("membershipExpiryDate", expiryDate))
    }

    private suspend fun currentIdToken(auth: FirebaseAuth?): Result<String> {
        return try {
            val firebaseAuth = auth ?: Firebase.auth
            val user = firebaseAuth.currentUser
                ?: return Result.failure(PaymentApiException("অনুগ্রহ করে পুনরায় লগইন করুন।", 401, "unauthorized"))
            val token = user.getIdToken(false).await()?.token.orEmpty()
            if (token.isBlank()) {
                Result.failure(PaymentApiException("অথেনটিকেশন টোকেন পাওয়া যায়নি।", 401, "missing_token"))
            } else {
                Result.success(token)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(PaymentApiException(e.localizedMessage ?: "সেশন যাচাই করা যায়নি।"))
        }
    }

    private suspend fun postJson(
        path: String,
        payload: Map<String, Any?>,
        idToken: String?
    ): Result<Map<String, Any?>> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(
                PaymentApiException(
                    "সার্ভার URL (AUTH_BACKEND_URL) কনফিগার করা হয়নি।",
                    0,
                    "backend_unconfigured"
                )
            )
        }
        val bodyStr = PaymentJson.serializeObject(payload)
        val reqBuilder = Request.Builder()
            .url("${resolvedBaseUrl()}$path")
            .post(bodyStr.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
        if (!idToken.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer $idToken")
        }

        try {
            callFactory.newCall(reqBuilder.build()).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val parsed = PaymentJson.parseObject(rawBody)
                if (!response.isSuccessful) {
                    val serverMsg = parsed.optStr("error")
                        .ifBlank { parsed.optStr("message") }
                        .ifBlank { "পেমেন্ট সার্ভারে ত্রুটি হয়েছে (HTTP ${response.code})।" }
                    return@withContext Result.failure(
                        PaymentApiException(
                            message = serverMsg,
                            statusCode = response.code,
                            code = parsed.optStr("code", "http_${response.code}")
                        )
                    )
                }
                Result.success(parsed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Result.failure(
                PaymentApiException(
                    "ইন্টারনেট সংযোগে সমস্যা হয়েছে। Wi-Fi বা মোবাইল ডাটা পরীক্ষা করে আবার চেষ্টা করুন।",
                    0,
                    "network_error"
                )
            )
        } catch (e: Exception) {
            Result.failure(
                PaymentApiException(e.localizedMessage ?: "পেমেন্ট অনুরোধ সম্পন্ন হয়নি।")
            )
        }
    }

    internal fun parseInitResult(json: Map<String, Any?>): PaymentInitResult {
        return PaymentInitResult(
            mode = json.optStr("mode", "MANUAL"),
            paymentId = json.optStr("paymentId"),
            status = json.optStr("status", "PENDING_VERIFICATION"),
            checkoutUrl = json.optStr("checkoutUrl"),
            gatewaySessionId = json.optStr("gatewaySessionId"),
            gatewayProvider = json.optStr("gatewayProvider"),
            transactionId = json.optStr("transactionId"),
            amount = json.optDouble("amount", 0.0),
            savingsAmount = json.optDouble("savingsAmount", 0.0),
            loanRepaymentAmount = json.optDouble("loanRepaymentAmount", 0.0),
            fineAmount = json.optDouble("fineAmount", 0.0),
            message = json.optStr("message")
        )
    }

    internal fun parseVerifyResult(
        json: Map<String, Any?>,
        fallbackPaymentId: String = ""
    ): PaymentVerifyResult {
        return PaymentVerifyResult(
            ok = json.optBool("ok", false),
            paymentId = json.optStr("paymentId", fallbackPaymentId),
            status = json.optStr("status", "FAILED"),
            alreadyCredited = json.optBool("alreadyCredited", false),
            receiptNumber = json.optStr("receiptNumber"),
            savingsTransactionId = json.optStr("savingsTransactionId"),
            loanRepaymentId = json.optStr("loanRepaymentId"),
            fineTransactionId = json.optStr("fineTransactionId"),
            amount = json.optDouble("amount", 0.0),
            savingsAmount = json.optDouble("savingsAmount", 0.0),
            loanRepaymentAmount = json.optDouble("loanRepaymentAmount", 0.0),
            fineAmount = json.optDouble("fineAmount", 0.0),
            newSavingsTotal = json.optDouble("newSavingsTotal", 0.0),
            message = json.optStr("message")
        )
    }

    private fun Map<String, Any?>.optStr(key: String, def: String = ""): String =
        (this[key] as? String)?.takeIf { it.isNotEmpty() } ?: this[key]?.toString() ?: def

    private fun Map<String, Any?>.optBool(key: String, def: Boolean = false): Boolean =
        when (val v = this[key]) {
            is Boolean -> v
            is String -> v.equals("true", ignoreCase = true)
            else -> def
        }

    private fun Map<String, Any?>.optInt(key: String, def: Int = 0): Int =
        when (val v = this[key]) {
            is Number -> v.toInt()
            is String -> v.toIntOrNull() ?: def
            else -> def
        }

    private fun Map<String, Any?>.optDouble(key: String, def: Double = 0.0): Double =
        when (val v = this[key]) {
            is Number -> v.toDouble()
            is String -> v.toDoubleOrNull() ?: def
            else -> def
        }
}

internal object PaymentJson {
    fun serializeObject(map: Map<String, Any?>): String {
        val sb = StringBuilder("{")
        var first = true
        for ((k, v) in map) {
            if (!first) sb.append(',')
            first = false
            appendEscapedString(sb, k)
            sb.append(':')
            when (v) {
                null -> sb.append("null")
                is Boolean -> sb.append(if (v) "true" else "false")
                is Number -> sb.append(v.toString())
                else -> appendEscapedString(sb, v.toString())
            }
        }
        sb.append('}')
        return sb.toString()
    }

    private fun appendEscapedString(sb: StringBuilder, text: String) {
        sb.append('"')
        for (ch in text) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    fun parseObject(json: String): Map<String, Any?> {
        val trimmed = json.trim()
        if (!trimmed.startsWith("{")) return emptyMap()
        return Parser(trimmed).readObject() ?: emptyMap()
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
                map[key] = readValue()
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
            pos++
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
                        'u' -> if (pos + 4 <= src.length) {
                            val code = src.substring(pos, pos + 4).toIntOrNull(16) ?: 0
                            sb.append(code.toChar())
                            pos += 4
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun readNumber(): Number {
            val start = pos
            while (pos < src.length) {
                val c = src[pos]
                if (c.isDigit() || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') pos++
                else break
            }
            val token = src.substring(start, pos)
            return if (token.contains('.') || token.contains('e') || token.contains('E')) {
                token.toDoubleOrNull() ?: 0.0
            } else {
                token.toLongOrNull() ?: 0L
            }
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun peek(): Char? = if (pos < src.length) src[pos] else null
    }
}
