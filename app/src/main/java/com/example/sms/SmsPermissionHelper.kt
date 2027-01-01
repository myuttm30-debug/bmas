package com.example.sms

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

enum class SmsPermissionStatus {
    GRANTED,
    NOT_REQUESTED,
    DENIED_CAN_ASK_AGAIN,
    PERMANENTLY_DENIED_OR_RESTRICTED
}

object SmsPermissionHelper {

    private const val PREFS_NAME = "somiti_sms_permission_prefs"
    private const val KEY_REQUESTED_PREFIX = "requested_"

    fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    fun markPermissionRequested(context: Context, permission: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_REQUESTED_PREFIX + permission, true).apply()
    }

    fun wasPermissionRequestedBefore(context: Context, permission: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_REQUESTED_PREFIX + permission, false)
    }

    fun evaluatePermissionStatus(context: Context, permission: String): SmsPermissionStatus {
        val granted = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        if (granted) return SmsPermissionStatus.GRANTED

        val activity = findActivity(context)
        val shouldShowRationale = activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)

        return when {
            shouldShowRationale -> SmsPermissionStatus.DENIED_CAN_ASK_AGAIN
            wasPermissionRequestedBefore(context, permission) -> SmsPermissionStatus.PERMANENTLY_DENIED_OR_RESTRICTED
            else -> SmsPermissionStatus.NOT_REQUESTED
        }
    }

    fun evaluateSendSmsStatus(context: Context): SmsPermissionStatus =
        evaluatePermissionStatus(context, Manifest.permission.SEND_SMS)

    fun evaluateReadPhoneStateStatus(context: Context): SmsPermissionStatus =
        evaluatePermissionStatus(context, Manifest.permission.READ_PHONE_STATE)

    /**
     * Android 13 (API 33) introduced Restricted Settings for sideloaded APKs,
     * and Android 14/15/16 extended Restricted Settings protection to SMS permissions (SEND_SMS),
     * causing the "Allow" option in Android Settings -> Permissions -> SMS to appear greyed out
     * until the user enables "Allow restricted settings" on the App Info page.
     */
    fun isRestrictedSettingsApplicableVersion(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /**
     * Returns true if this APK was installed outside Google Play Store (e.g., direct APK download),
     * which triggers Android's Restricted Settings protection for sensitive permissions like SEND_SMS.
     */
    @Suppress("DEPRECATION")
    fun isSideloadedApk(context: Context): Boolean {
        return runCatching {
            val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                context.packageManager.getInstallerPackageName(context.packageName)
            }
            installer != "com.android.vending"
        }.getOrDefault(true)
    }

    fun androidVersionSummary(): String =
        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    /**
     * Opens the native Android App Info screen for this app where the user can:
     * 1) Tap the top-right ⋮ menu (or scroll down on Android 15+) -> "Allow restricted settings"
     * 2) Open Permissions -> SMS -> Allow
     */
    fun openAppInfoSettings(context: Context): Boolean {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
