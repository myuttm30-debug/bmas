package com.example.messaging

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.util.BengaliFormatters
import java.io.ByteArrayOutputStream
import java.util.UUID

object SomitiNotificationHelper {
    const val CHANNEL_ID = "somiti_internet_messages_channel"
    const val CHANNEL_NAME = "সমিতি মেসেজ ও পুশ নোটিফিকেশন"
    const val CHANNEL_DESC = "বন্ধু মহল আস্থা সমিতির গুরুত্বপূর্ণ বার্তা ও ঘোষণা"
    const val CALL_CHANNEL_ID = "somiti_calls_channel"
    const val CALL_CHANNEL_NAME = "অনলাইন অডিও ও ভিডিও কল"
    const val CALL_CHANNEL_DESC = "সদস্য ও এডমিনের মধ্যকার ইনকামিং অনলাইন কল ও মিসড কল"
    const val EXTRA_OPEN_NOTIFICATION_ID = "extra_open_notification_id"
    const val EXTRA_OPEN_MESSAGE_ID = "extra_open_message_id"
    const val EXTRA_OPEN_TARGET_TYPE = "extra_open_target_type"
    const val EXTRA_OPEN_TARGET_ID = "extra_open_target_id"

    private const val PREFS_NAME = "somiti_push_prefs"
    private const val KEY_DEVICE_ID = "device_install_key"
    private const val KEY_NOTIFIED_IDS = "notified_inbox_ids"
    private const val KEY_LAST_FCM_TOKEN = "last_fcm_token"
    private const val KEY_LAST_USER_ROLE = "last_user_role"
    private const val KEY_LAST_USER_NAME = "last_user_name"
    private const val KEY_LAST_MEMBER_CODE = "last_member_code"

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = CHANNEL_DESC
                    enableLights(true)
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
            ensureCallNotificationChannel(context)
        }
    }

    fun ensureCallNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CALL_CHANNEL_ID) == null) {
                val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                val attrs = AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .build()
                val channel = NotificationChannel(
                    CALL_CHANNEL_ID,
                    CALL_CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = CALL_CHANNEL_DESC
                    enableLights(true)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 450, 250, 450)
                    setSound(ringtoneUri, attrs)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun deviceInstallationKey(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "dev_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        prefs.edit().putString(KEY_DEVICE_ID, created).apply()
        return created
    }

    fun buildDeviceTokenDocId(userId: String, context: Context): String {
        val cleanUid = userId.replace(Regex("[^A-Za-z0-9_-]"), "").take(48)
        return "${cleanUid}_${deviceInstallationKey(context)}"
    }

    fun saveLastFcmToken(context: Context, token: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LAST_FCM_TOKEN, token).apply()
    }

    fun getLastFcmToken(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LAST_FCM_TOKEN, "").orEmpty()
    }

    fun saveActiveUserSessionContext(
        context: Context,
        userRole: String,
        userName: String,
        memberCode: String
    ) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_LAST_USER_ROLE, if (userRole == "SUPER_ADMIN") "SUPER_ADMIN" else "MEMBER")
            .putString(KEY_LAST_USER_NAME, userName.take(100))
            .putString(KEY_LAST_MEMBER_CODE, memberCode.take(32))
            .apply()
    }

    fun getLastUserRole(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_USER_ROLE, "MEMBER") ?: "MEMBER"

    fun getLastUserName(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_USER_NAME, "") ?: ""

    fun getLastMemberCode(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_MEMBER_CODE, "") ?: ""

    fun wasAlreadyAlerted(context: Context, notificationId: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val set = prefs.getStringSet(KEY_NOTIFIED_IDS, emptySet()) ?: emptySet()
        return notificationId in set
    }

    fun markAlerted(context: Context, notificationId: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = (prefs.getStringSet(KEY_NOTIFIED_IDS, emptySet()) ?: emptySet()).toMutableSet()
        existing.add(notificationId)
        val trimmed = if (existing.size > 200) existing.toList().takeLast(200).toSet() else existing
        prefs.edit().putStringSet(KEY_NOTIFIED_IDS, trimmed).apply()
    }

    @SuppressLint("MissingPermission")
    fun showMessageNotification(
        context: Context,
        notificationCode: String,
        messageId: String,
        title: String,
        preview: String,
        senderName: String,
        sentDateTime: String,
        targetType: String = "",
        targetId: String = ""
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureNotificationChannel(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_NOTIFICATION_ID, notificationCode)
            putExtra(EXTRA_OPEN_MESSAGE_ID, messageId)
            if (targetType.isNotBlank()) putExtra(EXTRA_OPEN_TARGET_TYPE, targetType)
            if (targetId.isNotBlank()) putExtra(EXTRA_OPEN_TARGET_ID, targetId)
        }
        val requestCode = notificationCode.hashCode() and 0x7FFFFFFF
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val timeBn = BengaliFormatters.formatIsoDateTimeBn(sentDateTime)
        val subLine = "$senderName • $timeBn"
        val bigText = "$preview\n— $subLine"

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title.ifBlank { "বন্ধু মহল আস্থা সমিতি" })
            .setContentText(preview.ifBlank { "নতুন বার্তা এসেছে" })
            .setSubText(senderName)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(bigText)
                    .setSummaryText(subLine)
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        return runCatching {
            NotificationManagerCompat.from(context).notify(requestCode, builder.build())
            markAlerted(context, notificationCode)
            true
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun showIncomingCallNotification(
        context: Context,
        callId: String,
        callerName: String,
        callType: String,
        title: String = "",
        body: String = ""
    ): Boolean {
        if (!hasNotificationPermission(context) || callId.isBlank()) return false
        ensureCallNotificationChannel(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_OPEN_NOTIFICATION_ID, "call_$callId")
            putExtra(EXTRA_OPEN_TARGET_TYPE, "INCOMING_CALL")
            putExtra(EXTRA_OPEN_TARGET_ID, callId)
        }
        val requestCode = "call_$callId".hashCode() and 0x7FFFFFFF
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val resolvedTitle = title.ifBlank {
            if (callType.equals("VIDEO", ignoreCase = true)) {
                "ইনকামিং অনলাইন ভিডিও কল"
            } else {
                "ইনকামিং অনলাইন অডিও কল"
            }
        }
        val resolvedBody = body.ifBlank {
            "${callerName.ifBlank { "সমিতি সদস্য" }} আপনাকে কল করছেন — গ্রহণ বা বাতিল করতে ট্যাপ করুন।"
        }

        val builder = NotificationCompat.Builder(context, CALL_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(resolvedTitle)
            .setContentText(resolvedBody)
            .setSubText(callerName.ifBlank { "বন্ধু মহল আস্থা সমিতি" })
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(45_000L)
            .setContentIntent(pendingIntent)

        return runCatching {
            NotificationManagerCompat.from(context).notify(requestCode, builder.build())
            true
        }.getOrDefault(false)
    }

    fun cancelCallNotification(context: Context, callId: String) {
        if (callId.isBlank()) return
        val requestCode = "call_$callId".hashCode() and 0x7FFFFFFF
        runCatching {
            NotificationManagerCompat.from(context).cancel(requestCode)
        }
    }

    /**
     * Encodes an optional image picked via Android Photo Picker into a compact Base64 data URI
     * safely sized for Firestore storage (no broad storage permissions required).
     */
    fun encodeImageAttachment(context: Context, uri: Uri): Pair<String, String>? {
        return runCatching {
            val displayName = resolveDisplayName(context, uri).take(120)
            val inputStream = context.contentResolver.openInputStream(uri) ?: return null
            val original = inputStream.use { BitmapFactory.decodeStream(it) } ?: return null

            val maxDim = 480
            val width = original.width
            val height = original.height
            val scale = if (width > maxDim || height > maxDim) {
                minOf(maxDim.toFloat() / width.toFloat(), maxDim.toFloat() / height.toFloat())
            } else {
                1f
            }
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    original,
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                original
            }

            val baos = ByteArrayOutputStream()
            var quality = 72
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            while (baos.size() > 75_000 && quality > 30) {
                baos.reset()
                quality -= 12
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            }
            if (scaled !== original) scaled.recycle()
            original.recycle()

            val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            val dataUri = "data:image/jpeg;base64,$encoded"
            if (dataUri.length > 118_000) return null
            displayName to dataUri
        }.getOrNull()
    }

    fun decodeAttachmentBitmap(dataUri: String): Bitmap? {
        if (!dataUri.startsWith("data:image/")) return null
        val commaIdx = dataUri.indexOf(',')
        if (commaIdx <= 0 || commaIdx >= dataUri.lastIndex) return null
        return runCatching {
            val base64Part = dataUri.substring(commaIdx + 1)
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return "attachment.jpg"
    }
}
