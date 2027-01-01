package com.example.ui.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.sms.DirectSmsEngine
import com.example.sms.SmsPermissionHelper
import com.example.sms.SmsPermissionStatus
import com.example.ui.theme.SomitiAmberContainer
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiOnAmberContainer
import com.example.ui.theme.SomitiOnRedContainer
import com.example.ui.theme.SomitiRedContainer
import com.example.ui.theme.SomitiRedError

/**
 * Reusable native Android SMS Permission manager for Jetpack Compose.
 * - Automatically refreshes permission state on Lifecycle.Event.ON_RESUME (when returning from Android Settings).
 * - Shows a clear Bengali rationale BEFORE triggering Android's runtime permission prompt.
 * - Correctly handles Denied, Permanently Denied, and Android 13–16 Sideloaded "Restricted Settings"
 *   (where Android greys out the "Allow" button in Permissions -> SMS until "Allow restricted settings" is enabled).
 */
@Composable
fun SmsPermissionBannerSection(
    onPermissionsChanged: (hasSendSms: Boolean, hasReadPhoneState: Boolean) -> Unit,
    triggerRequestNonce: Int = 0
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var sendSmsStatus by remember { mutableStateOf(SmsPermissionHelper.evaluateSendSmsStatus(context)) }
    var phoneStateStatus by remember { mutableStateOf(SmsPermissionHelper.evaluateReadPhoneStateStatus(context)) }
    var showRationaleDialog by remember { mutableStateOf(false) }
    var showRestrictedGuideDialog by remember { mutableStateOf(false) }
    var lastHandledNonce by remember { mutableStateOf(triggerRequestNonce) }

    val isRestrictedOs = remember { SmsPermissionHelper.isRestrictedSettingsApplicableVersion() }
    val isSideloaded = remember { SmsPermissionHelper.isSideloadedApk(context) }

    fun refreshStates() {
        val newSend = SmsPermissionHelper.evaluateSendSmsStatus(context)
        val newPhone = SmsPermissionHelper.evaluateReadPhoneStateStatus(context)
        sendSmsStatus = newSend
        phoneStateStatus = newPhone
        onPermissionsChanged(
            newSend == SmsPermissionStatus.GRANTED,
            newPhone == SmsPermissionStatus.GRANTED
        )
    }

    // Automatically re-evaluate whenever the user returns from Android App Info / Permissions Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshStates()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        refreshStates()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Dedicated native runtime permission launcher for READ_PHONE_STATE (Dual-SIM support)
    val phoneStateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        SmsPermissionHelper.markPermissionRequested(context, Manifest.permission.READ_PHONE_STATE)
        refreshStates()
    }

    // Dedicated native runtime permission launcher for SEND_SMS (Core SMS permission)
    val sendSmsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        SmsPermissionHelper.markPermissionRequested(context, Manifest.permission.SEND_SMS)
        refreshStates()
        if (granted) {
            // Once SEND_SMS is granted, request optional READ_PHONE_STATE for SIM 1 / SIM 2 carrier labels
            if (!DirectSmsEngine.hasReadPhoneStatePermission(context)) {
                phoneStateLauncher.launch(Manifest.permission.READ_PHONE_STATE)
            }
        } else {
            // If Android immediately rejected SEND_SMS without showing rationale on Android 13+,
            // it is either permanently denied or blocked by Android Restricted Settings for sideloaded APKs.
            val updated = SmsPermissionHelper.evaluateSendSmsStatus(context)
            if (updated == SmsPermissionStatus.PERMANENTLY_DENIED_OR_RESTRICTED) {
                showRestrictedGuideDialog = true
            }
        }
    }

    // Allow parent screen's Send button to trigger the permission explanation dialog cleanly
    androidx.compose.runtime.LaunchedEffect(triggerRequestNonce) {
        if (triggerRequestNonce != lastHandledNonce) {
            lastHandledNonce = triggerRequestNonce
            refreshStates()
            if (sendSmsStatus != SmsPermissionStatus.GRANTED) {
                if (sendSmsStatus == SmsPermissionStatus.PERMANENTLY_DENIED_OR_RESTRICTED) {
                    showRestrictedGuideDialog = true
                } else {
                    showRationaleDialog = true
                }
            }
        }
    }

    val hasSendSms = sendSmsStatus == SmsPermissionStatus.GRANTED
    val hasPhoneState = phoneStateStatus == SmsPermissionStatus.GRANTED

    // Show card if SEND_SMS is missing OR if READ_PHONE_STATE is missing (for SIM 1 / SIM 2)
    if (!hasSendSms || !hasPhoneState) {
        val isBlockedOrRestricted = sendSmsStatus == SmsPermissionStatus.PERMANENTLY_DENIED_OR_RESTRICTED
        val cardBg = if (isBlockedOrRestricted) SomitiRedContainer else SomitiAmberContainer
        val cardFg = if (isBlockedOrRestricted) SomitiOnRedContainer else SomitiOnAmberContainer

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sms_permission_status_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isBlockedOrRestricted) Icons.Rounded.WarningAmber else Icons.Rounded.Security,
                        contentDescription = null,
                        tint = cardFg
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                !hasSendSms && isBlockedOrRestricted -> "SMS অনুমতি সীমাবদ্ধ বা বন্ধ আছে"
                                !hasSendSms && sendSmsStatus == SmsPermissionStatus.DENIED_CAN_ASK_AGAIN -> "SMS পাঠানোর অনুমতি প্রত্যাখ্যাত হয়েছে"
                                !hasSendSms -> "সরাসরি সিম SMS অনুমতি প্রয়োজন"
                                else -> "ডুয়াল-সিম (SIM 1 / SIM 2) শনাক্তকরণ অনুমতি"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = cardFg
                        )
                        Text(
                            text = SmsPermissionHelper.androidVersionSummary(),
                            style = MaterialTheme.typography.labelSmall,
                            color = cardFg.copy(alpha = 0.8f)
                        )
                    }
                }

                // Individual status rows for SEND_SMS and READ_PHONE_STATE
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PermissionCheckRow(
                            title = "১. SMS পাঠানোর অনুমতি (SEND_SMS)",
                            granted = hasSendSms,
                            statusLabel = when (sendSmsStatus) {
                                SmsPermissionStatus.GRANTED -> "অনুমোদিত"
                                SmsPermissionStatus.NOT_REQUESTED -> "অনুমতি প্রয়োজন"
                                SmsPermissionStatus.DENIED_CAN_ASK_AGAIN -> "পুনরায় অনুরোধ করুন"
                                SmsPermissionStatus.PERMANENTLY_DENIED_OR_RESTRICTED -> "সেটিংস থেকে আনলক করুন"
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        PermissionCheckRow(
                            title = "২. ডুয়াল-সিম তথ্য (READ_PHONE_STATE)",
                            granted = hasPhoneState,
                            statusLabel = if (hasPhoneState) "অনুমোদিত (SIM 1/2 সক্রিয়)" else "ঐচ্ছিক (SIM 1/2 বাছাই)"
                        )
                    }
                }

                Text(
                    text = when {
                        !hasSendSms && isBlockedOrRestricted ->
                            "Android সেটিংসে SMS-এর 'Allow' অপশনটি বন্ধ (Greyed out) দেখালে তা Android-এর 'Restricted Settings' নিরাপত্তার কারণে হয়েছে। নিচের নির্দেশিকা অনুসরণ করে App Info পেজের ⋮ মেনু থেকে 'Allow restricted settings' চালু করলেই 'Allow' অপশনটি সক্রিয় হয়ে যাবে।"
                        !hasSendSms && isRestrictedOs && isSideloaded ->
                            "সরাসরি ফোনের সিম দিয়ে SMS পাঠাতে SEND_SMS অনুমতি দিন। সরাসরি APK ইনস্টল করায় Android 13+ ফোনে যদি সেটিংসে 'Allow' বাটন ধূসর (Greyed out) দেখায়, তবে নিচের 'Allow বন্ধ দেখাচ্ছে?' গাইড দেখুন।"
                        !hasSendSms ->
                            "অ্যাপ থেকে সরাসরি আপনার ফোনের সিম ১ / সিম ২ ব্যবহার করে SMS পাঠাতে 'SEND_SMS' অনুমতি প্রয়োজন।"
                        else ->
                            "SMS অনুমতি চালু আছে! ডুয়াল-সিম ফোনে সিম ১ ও সিম ২ অপারেটরের নাম আলাদাভাবে দেখতে 'ফোন স্ট্যাটাস' অনুমতি দিন।"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = cardFg
                )

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!hasSendSms) {
                        if (isBlockedOrRestricted) {
                            Button(
                                onClick = { showRestrictedGuideDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sms_open_restricted_guide_btn")
                            ) {
                                Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("সমাধান ও সেটিংস", softWrap = true)
                            }
                        } else {
                            Button(
                                onClick = { showRationaleDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sms_grant_permission_btn")
                            ) {
                                Text("অনুমতি দিন", softWrap = true)
                            }
                        }
                    } else if (!hasPhoneState) {
                        Button(
                            onClick = {
                                if (phoneStateStatus == SmsPermissionStatus.PERMANENTLY_DENIED_OR_RESTRICTED) {
                                    SmsPermissionHelper.openAppInfoSettings(context)
                                } else {
                                    phoneStateLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sms_grant_phone_state_btn")
                        ) {
                            Text("ডুয়াল-সিম অনুমতি দিন", softWrap = true)
                        }
                    }

                    OutlinedButton(
                        onClick = { SmsPermissionHelper.openAppInfoSettings(context) },
                        modifier = Modifier.testTag("sms_open_app_settings_btn")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("অ্যাপ সেটিংস", softWrap = true)
                    }
                }

                // Always-available "Why is Allow greyed out?" helper button on Android 13+ when SEND_SMS not granted
                if (!hasSendSms && isRestrictedOs) {
                    TextButton(
                        onClick = { showRestrictedGuideDialog = true },
                        modifier = Modifier.testTag("sms_greyed_out_help_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HelpOutline,
                            contentDescription = null,
                            tint = cardFg,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "সেটিংসে 'Allow' অপশন গ্রে/বন্ধ দেখাচ্ছে? ধাপে ধাপে সমাধান দেখুন →",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = cardFg
                        )
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Pre-Request Explanation Dialog (Shown BEFORE OS permission prompt)
    // -------------------------------------------------------------------------
    if (showRationaleDialog) {
        AlertDialog(
            onDismissRequest = { showRationaleDialog = false },
            icon = { Icon(Icons.Rounded.SimCard, contentDescription = null, tint = SomitiBluePrimary) },
            title = { Text("সিম SMS অনুমতির স্পষ্ট ব্যাখ্যা", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "বন্ধু মহল আস্থা সমিতি অ্যাপটি শুধুমাত্র সুপার এডমিনের সরাসরি নির্দেশে আপনার ফোনের ফিজিক্যাল সিম কার্ড (SIM 1 / SIM 2) দিয়ে সদস্যদের কাছে SMS পাঠাবে।",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "• SEND_SMS (আবশ্যক): অন্য কোনো মেসেজিং অ্যাপ না খুলেই সরাসরি সিম থেকে SMS পাঠাতে (ইন্টারনেট ছাড়াই কাজ করে)।\n" +
                            "• READ_PHONE_STATE (ঐচ্ছিক): ডুয়াল-সিম ফোনে SIM 1 ও SIM 2 আলাদাভাবে শনাক্ত ও নির্বাচন করতে।\n" +
                            "• নিরাপত্তা নিশ্চয়তা: আপনার অনুমোদন ছাড়া কখনোই স্বয়ংক্রিয়ভাবে কোনো SMS পাঠানো হবে না। স্বাভাবিক সিম SMS চার্জ প্রযোজ্য।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isRestrictedOs && isSideloaded) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SomitiAmberContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "দ্রষ্টব্য (Android 13+): সরাসরি APK ইনস্টল করার কারণে যদি Android অনুমতি না দেয় বা সেটিংসে 'Allow' বন্ধ দেখায়, তবে 'এখনই অনুমতি অনুরোধ করুন' ট্যাপ করার পর App Info-এর ⋮ মেনু থেকে 'Allow restricted settings' চালু করতে হবে।",
                                style = MaterialTheme.typography.labelSmall,
                                color = SomitiOnAmberContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRationaleDialog = false
                        sendSmsLauncher.launch(Manifest.permission.SEND_SMS)
                    },
                    modifier = Modifier.testTag("sms_confirm_permission_request_btn")
                ) {
                    Text("এখনই অনুমতি অনুরোধ করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRationaleDialog = false }) {
                    Text("বাতিল")
                }
            }
        )
    }

    // -------------------------------------------------------------------------
    // Android 13 / 14 / 15 / 16 Restricted Settings Step-by-Step Guide Dialog
    // (Explains the official Android way to unlock greyed-out SMS Allow toggle)
    // -------------------------------------------------------------------------
    if (showRestrictedGuideDialog) {
        AlertDialog(
            onDismissRequest = { showRestrictedGuideDialog = false },
            icon = { Icon(Icons.Rounded.LockOpen, contentDescription = null, tint = SomitiBluePrimary) },
            title = { Text("SMS 'Allow' বন্ধ/গ্রে দেখালে সমাধান", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Android 13, 14, 15 ও 16-এ Play Store-এর বাইরে থেকে সরাসরি APK ইনস্টল করলে Android নিরাপত্তার জন্য SMS অনুমতিকে 'Restricted Settings' হিসেবে লক করে রাখে — ফলে 'Allow' বাটনটি ধূসর (Greyed out) দেখায়।",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "আনলক করার সঠিক ধাপ (Android অফিসিয়াল নিয়ম):",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "ধাপ ১: নিচের 'অ্যাপ সেটিংস খুলুন (App Info)' বাটনে ট্যাপ করুন।\n\n" +
                                    "ধাপ ২: App Info স্ক্রিনের একদম উপরে ডানদিকের ৩-ডট মেনু (⋮) ট্যাপ করে \"Allow restricted settings\" নির্বাচন করুন।\n" +
                                    "(নোট: কিছু Android 15/16 বা Samsung/Xiaomi/Vivo ফোনে এই অপশনটি App Info স্ক্রিনের একদম নিচে টগল হিসেবে থাকে।)\n\n" +
                                    "ধাপ ৩: আপনার ফোনের PIN / প্যাটার্ন / ফিঙ্গারপ্রিন্ট দিয়ে নিশ্চিত করুন।\n\n" +
                                    "ধাপ ৪: এবার একই পেজ থেকে Permissions → SMS-এ যান — এখন \"Allow\" বাটনটি সক্রিয় হয়ে যাবে! Allow দিয়ে এই অ্যাপে ফিরে এলেই স্বয়ংক্রিয়ভাবে চালু হয়ে যাবে।",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Text(
                        text = "টিপস: ৩-ডট মেনু (⋮) না দেখালে প্রথমে একবার নিচের 'পুনরায় অনুরোধ করুন' ট্যাপ করে তারপর App Info খুলুন।",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRestrictedGuideDialog = false
                        SmsPermissionHelper.openAppInfoSettings(context)
                    },
                    modifier = Modifier.testTag("sms_guide_open_settings_btn")
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("অ্যাপ সেটিংস খুলুন (App Info)")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showRestrictedGuideDialog = false
                            sendSmsLauncher.launch(Manifest.permission.SEND_SMS)
                        }
                    ) {
                        Text("পুনরায় অনুরোধ")
                    }
                    TextButton(onClick = { showRestrictedGuideDialog = false }) {
                        Text("বন্ধ")
                    }
                }
            }
        )
    }
}

@Composable
private fun PermissionCheckRow(
    title: String,
    granted: Boolean,
    statusLabel: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (granted) SomitiGreenPrimary else SomitiRedError,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (granted) SomitiGreenPrimary else SomitiRedError
        )
    }
}
