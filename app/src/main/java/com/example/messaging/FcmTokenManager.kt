package com.example.messaging

import android.content.Context
import android.os.Build
import com.example.data.SocietyRepository
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Coordinates FCM registration token retrieval, topic subscriptions, and Firestore /device_tokens sync.
 */
object FcmTokenManager {
    const val TOPIC_ALL_ACTIVE_MEMBERS = "somiti_active_members"

    suspend fun registerDeviceToken(
        context: Context,
        repository: SocietyRepository,
        userId: String,
        memberCode: String,
        userName: String,
        userRole: String,
        subscribeToMemberTopic: Boolean
    ): Result<String> {
        return try {
            SomitiNotificationHelper.ensureNotificationChannel(context)
            SomitiNotificationHelper.saveActiveUserSessionContext(
                context = context,
                userRole = userRole,
                userName = userName,
                memberCode = memberCode
            )
            val token = FirebaseMessaging.getInstance().token.await()
            if (token.isBlank()) {
                return Result.failure(IllegalStateException("FCM টোকেন পাওয়া যায়নি।"))
            }
            SomitiNotificationHelper.saveLastFcmToken(context, token)

            if (subscribeToMemberTopic) {
                runCatching {
                    FirebaseMessaging.getInstance().subscribeToTopic(TOPIC_ALL_ACTIVE_MEMBERS).await()
                }
            }

            val docId = SomitiNotificationHelper.buildDeviceTokenDocId(userId, context)
            val deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(120)
            val notifEnabled = SomitiNotificationHelper.hasNotificationPermission(context)

            repository.upsertDeviceToken(
                tokenDocId = docId,
                memberCode = memberCode,
                userName = userName,
                userRole = userRole,
                fcmToken = token,
                deviceModel = deviceModel,
                notificationsEnabled = notifEnabled,
                active = true
            ).map { token }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
