package com.example.messaging

import android.os.Build
import com.example.data.FirestoreProvider
import com.example.util.BengaliFormatters
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Native Firebase Cloud Messaging (FCM) service for background, foreground, and closed-app
 * push notifications + automatic device token refresh handling.
 */
class SomitiFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank()) return
        SomitiNotificationHelper.saveLastFcmToken(applicationContext, token)

        val user = Firebase.auth.currentUser ?: return
        runCatching {
            val db = FirestoreProvider.getDatabase(applicationContext)
            val docId = SomitiNotificationHelper.buildDeviceTokenDocId(user.uid, applicationContext)
            val deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(120)
            val nowIso = BengaliFormatters.currentIsoDateTime()

            val savedRole = SomitiNotificationHelper.getLastUserRole(applicationContext)
            val savedName = SomitiNotificationHelper.getLastUserName(applicationContext)
            val savedCode = SomitiNotificationHelper.getLastMemberCode(applicationContext)
            val payload = mapOf(
                "userId" to user.uid,
                "memberCode" to savedCode,
                "userName" to (savedName.takeIf { it.isNotBlank() } ?: user.displayName?.takeIf { it.isNotBlank() } ?: user.email ?: "ব্যবহারকারী").take(100),
                "userRole" to if (savedRole == "SUPER_ADMIN") "SUPER_ADMIN" else "MEMBER",
                "fcmToken" to token.take(512),
                "platform" to "ANDROID",
                "deviceModel" to deviceModel,
                "notificationsEnabled" to SomitiNotificationHelper.hasNotificationPermission(applicationContext),
                "active" to true,
                "lastRefreshedDateTime" to nowIso,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("device_tokens").document(docId).set(payload, SetOptions.merge())
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val data = remoteMessage.data
        val notif = remoteMessage.notification

        val title = data["title"]?.takeIf { it.isNotBlank() }
            ?: notif?.title?.takeIf { it.isNotBlank() }
            ?: "বন্ধু মহল আস্থা সমিতি"
        val body = data["body"]?.takeIf { it.isNotBlank() }
            ?: data["preview"]?.takeIf { it.isNotBlank() }
            ?: notif?.body?.takeIf { it.isNotBlank() }
            ?: "নতুন বার্তা এসেছে।"
        val senderName = data["senderName"]?.takeIf { it.isNotBlank() } ?: "সুপার এডমিন"
        val messageId = data["messageId"]?.takeIf { it.isNotBlank() } ?: (remoteMessage.messageId ?: "fcm_msg")
        val notificationCode = data["notificationCode"]?.takeIf { it.isNotBlank() } ?: messageId
        val sentDateTime = data["sentDateTime"]?.takeIf { it.isNotBlank() } ?: BengaliFormatters.currentIsoDateTime()
        val targetType = data["targetType"].orEmpty()
        val targetId = data["targetId"].orEmpty()

        val shown = if (targetType == "INCOMING_CALL" && targetId.isNotBlank()) {
            val callType = data["callType"].orEmpty().ifBlank { "AUDIO" }
            SomitiNotificationHelper.showIncomingCallNotification(
                context = applicationContext,
                callId = targetId,
                callerName = senderName,
                callType = callType,
                title = title,
                body = body.take(180)
            )
        } else {
            SomitiNotificationHelper.showMessageNotification(
                context = applicationContext,
                notificationCode = notificationCode,
                messageId = messageId,
                title = title,
                preview = body.take(200),
                senderName = senderName,
                sentDateTime = sentDateTime,
                targetType = targetType,
                targetId = targetId
            )
        }

        // If user is signed in and this FCM payload carries a deliveryId, honestly confirm PUSH_DISPLAYED
        val uid = Firebase.auth.currentUser?.uid
        val deliveryId = data["deliveryId"]
        if (shown && !uid.isNullOrBlank() && !deliveryId.isNullOrBlank()) {
            runCatching {
                val db = FirestoreProvider.getDatabase(applicationContext)
                db.collection("message_delivery_status").document(deliveryId).update(
                    mapOf(
                        "status" to "PUSH_DISPLAYED",
                        "detailMessage" to "ডিভাইসের নোটিফিকেশন প্যানেলে প্রদর্শিত হয়েছে",
                        "updatedDateTime" to BengaliFormatters.currentIsoDateTime(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }
    }
}
