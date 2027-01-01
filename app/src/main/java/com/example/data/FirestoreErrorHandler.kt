package com.example.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

fun extractFirestoreRootError(error: Throwable): Throwable? {
    val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    if (firestoreError == null && error is CancellationException) return null
    return firestoreError ?: error
}

enum class ClassifiedErrorKind {
    NETWORK,
    PERMISSION,
    QUOTA_EXCEEDED,
    UNKNOWN
}

data class ClassifiedAppError(
    val kind: ClassifiedErrorKind,
    val userMessageBn: String,
    val technicalDetail: String = ""
)

fun isQuotaExceededError(error: Throwable): Boolean {
    return classifyFirestoreError(error).kind == ClassifiedErrorKind.QUOTA_EXCEEDED
}

fun classifyFirestoreError(
    error: Throwable,
    fallbackMessageBn: String = "তথ্য লোড করতে সমস্যা হয়েছে। পুনরায় চেষ্টা করুন।"
): ClassifiedAppError {
    val root = extractFirestoreRootError(error) ?: error
    if (root is FirebaseFirestoreException) {
        return when (root.code) {
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED -> ClassifiedAppError(
                kind = ClassifiedErrorKind.QUOTA_EXCEEDED,
                userMessageBn = "সার্ভারে সাময়িক সীমাবদ্ধতার কারণে তথ্য লোড করা যাচ্ছে না। অনুগ্রহ করে কিছুক্ষণ পর আবার চেষ্টা করুন। আপনার পূর্বের লেনদেনের তথ্য নিরাপদে সংরক্ষিত থাকবে।",
                technicalDetail = root.message.orEmpty()
            )
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> ClassifiedAppError(
                kind = ClassifiedErrorKind.PERMISSION,
                userMessageBn = "অনুমতি সমস্যা (Permission Denied): এই তথ্য দেখার বা পরিবর্তনের অনুমতি নেই। অনুগ্রহ করে অ্যাডমিনের সাথে যোগাযোগ করুন অথবা পুনরায় চেষ্টা করুন।",
                technicalDetail = root.message.orEmpty()
            )
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
            FirebaseFirestoreException.Code.ABORTED -> ClassifiedAppError(
                kind = ClassifiedErrorKind.NETWORK,
                userMessageBn = "নেটওয়ার্ক সমস্যা: সার্ভারের সাথে সংযোগ পাওয়া যাচ্ছে না। ইন্টারনেট চালু রেখে 'আবার চেষ্টা' চাপুন।",
                technicalDetail = root.message.orEmpty()
            )
            else -> {
                val raw = root.message.orEmpty()
                if (raw.contains("RESOURCE_EXHAUSTED", ignoreCase = true) ||
                    raw.contains("Quota limit exceeded", ignoreCase = true) ||
                    raw.contains("daily read units", ignoreCase = true)
                ) {
                    ClassifiedAppError(
                        kind = ClassifiedErrorKind.QUOTA_EXCEEDED,
                        userMessageBn = "সার্ভারে সাময়িক সীমাবদ্ধতার কারণে তথ্য লোড করা যাচ্ছে না। অনুগ্রহ করে কিছুক্ষণ পর আবার চেষ্টা করুন। আপনার পূর্বের লেনদেনের তথ্য নিরাপদে সংরক্ষিত থাকবে।",
                        technicalDetail = raw
                    )
                } else {
                    ClassifiedAppError(
                        kind = ClassifiedErrorKind.UNKNOWN,
                        userMessageBn = root.localizedMessage?.takeIf { it.isNotBlank() } ?: fallbackMessageBn,
                        technicalDetail = raw
                    )
                }
            }
        }
    }
    val hasNetworkCause = generateSequence(error) { it.cause }.any {
        it is java.io.IOException ||
            it is java.net.UnknownHostException ||
            it is java.net.SocketTimeoutException ||
            it is java.net.ConnectException
    }
    if (hasNetworkCause) {
        return ClassifiedAppError(
            kind = ClassifiedErrorKind.NETWORK,
            userMessageBn = "নেটওয়ার্ক সমস্যা: ইন্টারনেট সংযোগ পরীক্ষা করে 'আবার চেষ্টা' চাপুন।",
            technicalDetail = root.message.orEmpty()
        )
    }
    val msg = root.localizedMessage.orEmpty()
    if (msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true) ||
        msg.contains("Quota limit exceeded", ignoreCase = true) ||
        msg.contains("daily read units", ignoreCase = true)
    ) {
        return ClassifiedAppError(
            kind = ClassifiedErrorKind.QUOTA_EXCEEDED,
            userMessageBn = "সার্ভারে সাময়িক সীমাবদ্ধতার কারণে তথ্য লোড করা যাচ্ছে না। অনুগ্রহ করে কিছুক্ষণ পর আবার চেষ্টা করুন। আপনার পূর্বের লেনদেনের তথ্য নিরাপদে সংরক্ষিত থাকবে।",
            technicalDetail = msg
        )
    }
    if (msg.contains("PERMISSION_DENIED", ignoreCase = true) || msg.contains("permission", ignoreCase = true)) {
        return ClassifiedAppError(
            kind = ClassifiedErrorKind.PERMISSION,
            userMessageBn = "অনুমতি সমস্যা (Permission Denied): এই তথ্য অ্যাক্সেস করার অনুমতি নেই।",
            technicalDetail = msg
        )
    }
    return ClassifiedAppError(
        kind = ClassifiedErrorKind.UNKNOWN,
        userMessageBn = msg.takeIf { it.isNotBlank() } ?: fallbackMessageBn,
        technicalDetail = msg
    )
}

