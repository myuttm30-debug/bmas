package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import android.content.Intent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Color
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.auth.AuthSessionSummary
import com.example.data.AdminBankDepositInfo
import com.example.data.CascadeCleanupReport
import com.example.data.FinancialResetPreview
import com.example.data.SocietyConstants
import com.example.data.SocietySettings
import com.example.payment.GatewayAvailability
import com.example.sms.DirectSmsEngine
import com.example.ui.components.AccountSignInMethodsCard
import com.example.ui.components.NotificationSettingsCard
import com.example.ui.components.SmsPermissionBannerSection
import com.example.ui.components.SocietyLogoAvatar
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters
import java.io.File
import java.io.FileOutputStream

@Composable
fun SettingsScreen(
    settings: SocietySettings,
    adminName: String,
    sessionSummary: AuthSessionSummary,
    isDarkMode: Boolean,
    isBusy: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    onSaveSettings: (SocietySettings) -> Unit,
    onSignOut: () -> Unit,
    onSetMemberHomepageEnabled: (Boolean) -> Unit = {},
    onSetGlobalMediaCommentsEnabled: (Boolean) -> Unit = {},
    fcmTokenRegistered: Boolean = false,
    onNotificationPermissionEnabled: () -> Unit = {},
    financialResetPreview: FinancialResetPreview? = null,
    onLoadFinancialResetPreview: () -> Unit = {},
    onExportFinancialBackup: ((String) -> Unit) -> Unit = {},
    lastCleanupReport: CascadeCleanupReport? = null,
    onExecuteCompleteAppReset: () -> Unit = {},
    onDismissCleanupReport: () -> Unit = {},
    pendingSyncCount: Int = 0,
    onOpenBrandingScreen: (() -> Unit)? = null,
    onOpenAuditSyncQueue: (() -> Unit)? = null,
    onSendTestAdminPush: () -> Unit = {},
    isPaymentBackendConfigured: Boolean = false,
    gatewayAvailability: GatewayAvailability = GatewayAvailability(),
    onRetryPaymentGatewayCheck: () -> Unit = {},
    adminNotificationPhone: String = "",
    onSaveSettingsWithNotificationConfig: ((SocietySettings, String) -> Unit)? = null,
    pendingTransactionAlertsCount: Int = 0,
    failedTransactionAlertsCount: Int = 0,
    onOpenAdminAlertCenter: (() -> Unit)? = null,
    onOpenDirectSmsHistory: (() -> Unit)? = null,
    memberAutoSmsConsentAccepted: Boolean = false,
    onAcceptMemberAutoSmsConsent: () -> Unit = {},
    onToggleMemberAutoSmsImmediate: (Boolean) -> Unit = {},
    memberAccountSmsEnabled: Boolean = true,
    onToggleMemberAccountSmsImmediate: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    var showCompleteResetDialog by remember { mutableStateOf(false) }
    var showAddBankDialog by remember { mutableStateOf(false) }

    var societyNameBn by remember { mutableStateOf(settings.societyNameBn) }
    var societyNameEn by remember { mutableStateOf(settings.societyNameEn) }
    var logoUri by remember { mutableStateOf(settings.logoUri) }
    var contactPhone by remember { mutableStateOf(settings.contactPhone) }
    var contactEmail by remember { mutableStateOf(settings.contactEmail) }
    var address by remember { mutableStateOf(settings.address) }
    var currencyCode by remember { mutableStateOf(settings.currencyCode) }
    var currencySymbol by remember { mutableStateOf(settings.currencySymbol) }
    var interestRateText by remember { mutableStateOf(settings.defaultInterestRate.toString()) }
    var monthlyTargetText by remember { mutableStateOf(settings.monthlySavingsTarget.toLong().toString()) }
    var allowLoans by remember { mutableStateOf(settings.allowMemberLoanRequests) }
    var allowWithdrawals by remember { mutableStateOf(settings.allowMemberWithdrawals) }
    var memberCallEnabled by remember { mutableStateOf(settings.memberCallEnabled) }
    var memberDirectChatEnabled by remember { mutableStateOf(settings.memberDirectChatEnabled) }
    var onlineCallEnabled by remember { mutableStateOf(settings.onlineCallEnabled) }
    var turnServerUrl by remember { mutableStateOf(settings.turnServerUrl) }
    var turnUsername by remember { mutableStateOf(settings.turnUsername) }
    var turnPassword by remember { mutableStateOf(settings.turnPassword) }
    var showTurnAdvanced by remember { mutableStateOf(settings.turnServerUrl.isNotBlank()) }
    var adminContactHoursNote by remember { mutableStateOf(settings.adminContactHoursNote) }

    var adminPayNumber by remember { mutableStateOf(settings.adminMobileBankingNumber.ifBlank { "01791052364" }) }
    var bkashEnabled by remember { mutableStateOf(settings.bkashEnabled) }
    var nagadEnabled by remember { mutableStateOf(settings.nagadEnabled) }
    var rocketEnabled by remember { mutableStateOf(settings.rocketEnabled) }
    var bankDepositEnabled by remember { mutableStateOf(settings.bankDepositEnabled) }
    var bankAccounts by remember { mutableStateOf(settings.bankDepositAccounts) }
    var adminNotifPrefs by remember {
        mutableStateOf(
            SocietyConstants.DEFAULT_ADMIN_NOTIFICATION_PREFS.mapValues { (k, def) ->
                settings.adminNotificationPrefs[k] ?: def
            }
        )
    }
    var adminNotifPhoneInput by remember { mutableStateOf(adminNotificationPhone) }
    var adminOnlineNotifEnabled by remember { mutableStateOf(settings.adminOnlineNotificationEnabled) }
    var adminSmsNotifEnabled by remember { mutableStateOf(settings.adminSmsNotificationEnabled) }
    var memberAutoSmsEnabled by remember { mutableStateOf(settings.memberAutoSmsEnabled) }
    var showMemberSmsConsentDialog by remember { mutableStateOf(false) }
    var smsPermTriggerNonce by remember { mutableIntStateOf(0) }
    var hasSendSmsPerm by remember { mutableStateOf(DirectSmsEngine.hasSendSmsPermission(context)) }

    LaunchedEffect(adminNotificationPhone) {
        adminNotifPhoneInput = adminNotificationPhone
    }

    LaunchedEffect(settings) {
        societyNameBn = settings.societyNameBn
        societyNameEn = settings.societyNameEn
        logoUri = settings.logoUri
        contactPhone = settings.contactPhone
        contactEmail = settings.contactEmail
        address = settings.address
        currencyCode = settings.currencyCode
        currencySymbol = settings.currencySymbol
        interestRateText = settings.defaultInterestRate.toString()
        monthlyTargetText = settings.monthlySavingsTarget.toLong().toString()
        allowLoans = settings.allowMemberLoanRequests
        allowWithdrawals = settings.allowMemberWithdrawals
        memberCallEnabled = settings.memberCallEnabled
        memberDirectChatEnabled = settings.memberDirectChatEnabled
        onlineCallEnabled = settings.onlineCallEnabled
        turnServerUrl = settings.turnServerUrl
        turnUsername = settings.turnUsername
        turnPassword = settings.turnPassword
        if (settings.turnServerUrl.isNotBlank()) showTurnAdvanced = true
        adminContactHoursNote = settings.adminContactHoursNote
        adminPayNumber = settings.adminMobileBankingNumber.ifBlank { "01791052364" }
        bkashEnabled = settings.bkashEnabled
        nagadEnabled = settings.nagadEnabled
        rocketEnabled = settings.rocketEnabled
        bankDepositEnabled = settings.bankDepositEnabled
        bankAccounts = settings.bankDepositAccounts
        adminNotifPrefs = SocietyConstants.DEFAULT_ADMIN_NOTIFICATION_PREFS.mapValues { (k, def) ->
            settings.adminNotificationPrefs[k] ?: def
        }
        adminOnlineNotifEnabled = settings.adminOnlineNotificationEnabled
        adminSmsNotifEnabled = settings.adminSmsNotificationEnabled
        memberAutoSmsEnabled = settings.memberAutoSmsEnabled
    }

    // Zero-permission Android Photo Picker (Google Play Policy Compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            val savedPath = copyLogoToInternalStorage(context, pickedUri)
            if (savedPath != null) {
                logoUri = savedPath
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "অ্যাপ্লিকেশন সেটিংস (সুপার এডমিন)",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        if (onOpenBrandingScreen != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SocietyLogoAvatar(logoUri = settings.logoUri, iconPreset = settings.iconPreset, size = 48.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("অ্যাপ ব্র্যান্ডিং ও লোগো স্টুডিও", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("সমিতির নাম, ট্যাগলাইন ও কাস্টম লোগো/আইকন রিয়েল-টাইমে পরিবর্তন ও রিস্টোর করুন", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(onClick = onOpenBrandingScreen, modifier = Modifier.testTag("settings_open_branding_btn")) {
                            Text("খুলুন")
                        }
                    }
                }
            }
        }

        if (onOpenAuditSyncQueue != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SomitiBluePrimary.copy(alpha = 0.08f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("অডিট লগ ও অফলাইন সিঙ্ক কিউ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("অপেক্ষমাণ অফলাইন কাজ: ${BengaliFormatters.formatCount(pendingSyncCount)}টি", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = onOpenAuditSyncQueue, modifier = Modifier.testTag("settings_open_audit_sync_btn")) {
                            Text("দেখুন")
                        }
                    }
                }
            }
        }

        // Global Member Home Screen Control (Super Admin Only)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HomeWork,
                                contentDescription = null,
                                tint = if (settings.memberHomepageEnabled) SomitiGreenPrimary else SomitiAmberPrimary
                            )
                            Text(
                                text = "সদস্য হোমস্ক্রিন নিয়ন্ত্রণ",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = (if (settings.memberHomepageEnabled) SomitiGreenPrimary else SomitiAmberPrimary).copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = if (settings.memberHomepageEnabled) "চালু আছে" else "বন্ধ আছে",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (settings.memberHomepageEnabled) SomitiGreenPrimary else SomitiAmberPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Text(
                        text = if (settings.memberHomepageEnabled) {
                            "সদস্যদের হোমপেজ বর্তমানে সক্রিয় আছে। অনুমোদিত সকল সদস্য তাদের ড্যাশবোর্ড, সঞ্চয়, ঋণ, এফডিআর এবং গ্যালারি দেখতে পারছেন।"
                        } else {
                            "সদস্যদের হোমপেজ বর্তমানে বন্ধ (প্রস্তুতি মোড) আছে। আপনি ব্যক্তিগতভাবে সকল সদস্য ও তথ্য সাজিয়ে নেওয়ার পর এক ক্লিকে চালু করতে পারবেন।"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onSetMemberHomepageEnabled(true) },
                            enabled = !isBusy && !settings.memberHomepageEnabled,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SomitiGreenPrimary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_activate_member_home_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("চালু করুন", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { onSetMemberHomepageEnabled(false) },
                            enabled = !isBusy && settings.memberHomepageEnabled,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SomitiRedError),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_disable_member_home_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("বন্ধ করুন", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Society Identity & Logo Upload
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("সমিতির পরিচিতি ও লোগো", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (logoUri.isNotBlank()) {
                            AsyncImage(
                                model = logoUri,
                                contentDescription = "সমিতির লোগো",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.app_icon_astha_1795095652104),
                                contentDescription = "সমিতির লোগো",
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("settings_pick_logo_button")
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("সমিতির লোগো আপলোড করুন")
                        }
                    }

                    OutlinedTextField(
                        value = societyNameBn,
                        onValueChange = { societyNameBn = it },
                        label = { Text("সমিতির নাম (বাংলা)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_name_bn")
                    )
                    OutlinedTextField(
                        value = societyNameEn,
                        onValueChange = { societyNameEn = it },
                        label = { Text("Society Name (English)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_name_en")
                    )
                }
            }
        }

        // Contact & Currency Configuration
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("যোগাযোগ ও মুদ্রা সেটিংস", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = contactPhone,
                        onValueChange = { contactPhone = it },
                        label = { Text("যোগাযোগের ফোন নম্বর") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = contactEmail,
                        onValueChange = { contactEmail = it },
                        label = { Text("যোগাযোগের ইমেইল") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("অফিসের ঠিকানা") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = currencyCode,
                            onValueChange = { currencyCode = it },
                            label = { Text("মুদ্রা কোড") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = currencySymbol,
                            onValueChange = { currencySymbol = it },
                            label = { Text("প্রতীক") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = interestRateText,
                            onValueChange = { interestRateText = it },
                            label = { Text("ডিফল্ট ঋণ চার্জ (%)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = monthlyTargetText,
                            onValueChange = { monthlyTargetText = it },
                            label = { Text("মাসিক সঞ্চয় লক্ষ্য") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Application Preferences & Member Permissions
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("অ্যাপ্লিকেশন পছন্দসমূহ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    SettingsToggleRow("ডার্ক মোড চালু করুন", isDarkMode, onToggleDarkMode)
                    SettingsToggleRow("সদস্যদের ঋণ আবেদন চালু রাখুন", allowLoans) { allowLoans = it }
                    SettingsToggleRow("সদস্যদের উত্তোলন আবেদন চালু রাখুন", allowWithdrawals) { allowWithdrawals = it }
                    SettingsToggleRow(
                        "মিডিয়া গ্যালারিতে সদস্য মন্তব্য চালু রাখুন",
                        settings.mediaCommentsEnabled,
                        onSetGlobalMediaCommentsEnabled
                    )
                }
            }
        }

        // Admin Call & Direct Chat Settings (Member Contact Admin Card)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = SomitiBluePrimary)
                        Text("কল ও সরাসরি মেসেজ সেটিংস", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "সদস্যদের ড্যাশবোর্ড ও মেনুতে থাকা 'যোগাযোগ করুন' অপশনে কোন ফোন নম্বর ও সুবিধা দেখাবে তা এখান থেকে নিয়ন্ত্রণ করুন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = contactPhone,
                        onValueChange = { contactPhone = it },
                        label = { Text("Admin যোগাযোগ ও কল নম্বর") },
                        placeholder = { Text("+8801700000000") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_admin_contact_phone")
                    )
                    SettingsToggleRow(
                        label = "সদস্যদের জন্য 'Admin-কে কল করুন' চালু রাখুন",
                        checked = memberCallEnabled,
                        onCheckedChange = { memberCallEnabled = it }
                    )
                    SettingsToggleRow(
                        label = "সদস্যদের জন্য 'Admin-কে মেসেজ করুন' চালু রাখুন",
                        checked = memberDirectChatEnabled,
                        onCheckedChange = { memberDirectChatEnabled = it }
                    )
                    SettingsToggleRow(
                        label = "অনলাইন অডিও ও ভিডিও কল (WebRTC) চালু রাখুন",
                        checked = onlineCallEnabled,
                        onCheckedChange = { onlineCallEnabled = it }
                    )
                    OutlinedTextField(
                        value = adminContactHoursNote,
                        onValueChange = { if (it.length <= 200) adminContactHoursNote = it },
                        label = { Text("সদস্যদের জন্য সময়সূচি / নির্দেশনা") },
                        placeholder = { Text("প্রতিদিন সকাল ৯:০০ – রাত ৯:০০ পর্যন্ত") },
                        modifier = Modifier.fillMaxWidth().testTag("settings_admin_contact_hours")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "উন্নত TURN সার্ভার (ঐচ্ছিক - মোবাইল ডেটা NAT)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showTurnAdvanced = !showTurnAdvanced }) {
                            Text(if (showTurnAdvanced) "লুকান" else "কনফিগার করুন")
                        }
                    }
                    if (showTurnAdvanced) {
                        OutlinedTextField(
                            value = turnServerUrl,
                            onValueChange = { turnServerUrl = it },
                            label = { Text("TURN Server URL (ঐচ্ছিক)") },
                            placeholder = { Text("turn:your-turn-host.com:3478") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_turn_url")
                        )
                        OutlinedTextField(
                            value = turnUsername,
                            onValueChange = { turnUsername = it },
                            label = { Text("TURN Username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_turn_user")
                        )
                        OutlinedTextField(
                            value = turnPassword,
                            onValueChange = { turnPassword = it },
                            label = { Text("TURN Credential / Password") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_turn_pass")
                        )
                    }
                }
            }
        }

        // Online Payment & Bank Deposit Configuration
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Payments, contentDescription = null, tint = SomitiGreenPrimary)
                        Text("অনলাইন পেমেন্ট ও ব্যাংক সেটিংস", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    OutlinedTextField(
                        value = adminPayNumber,
                        onValueChange = { adminPayNumber = it },
                        label = { Text("সমিতির পেমেন্ট গ্রহণ নম্বর (bKash/Nagad/Rocket)") },
                        placeholder = { Text("01791052364") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_admin_payment_phone")
                    )
                    SettingsToggleRow("বিকাশ (bKash) চালু রাখুন", bkashEnabled) { bkashEnabled = it }
                    SettingsToggleRow("নগদ (Nagad) চালু রাখুন", nagadEnabled) { nagadEnabled = it }
                    SettingsToggleRow("রকেট (Rocket) চালু রাখুন", rocketEnabled) { rocketEnabled = it }
                    SettingsToggleRow("ব্যাংক অ্যাকাউন্টে জমা চালু রাখুন", bankDepositEnabled) { bankDepositEnabled = it }

                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "নির্ধারিত ব্যাংক অ্যাকাউন্ট (${BengaliFormatters.formatCount(bankAccounts.size)})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedButton(
                            onClick = { showAddBankDialog = true },
                            modifier = Modifier.testTag("settings_add_bank_account_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ব্যাংক যোগ")
                        }
                    }
                    if (bankAccounts.isEmpty()) {
                        Text(
                            "কোনো ব্যাংক অ্যাকাউন্ট যুক্ত করা হয়নি। সদস্যরা ব্যাংক জমার জন্য এখানে যোগ করা অ্যাকাউন্ট দেখতে পাবেন।",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        bankAccounts.forEachIndexed { idx, acc ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${acc.bankName} (${acc.accountType})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                        Text("${acc.accountHolderName} • ${acc.accountNumber}", style = MaterialTheme.typography.bodySmall)
                                        if (acc.branchName.isNotBlank()) {
                                            Text("শাখা: ${acc.branchName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            bankAccounts = bankAccounts.toMutableList().also { it.removeAt(idx) }
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "মুছুন", tint = SomitiRedError)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Granular Admin Real-Time Push Notification & Offline SMS Controls
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = SomitiGreenPrimary)
                        Text("অ্যাডমিন লেনদেন নোটিফিকেশন ও SMS কন্ট্রোল", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    OutlinedTextField(
                        value = adminNotifPhoneInput,
                        onValueChange = { adminNotifPhoneInput = it },
                        label = { Text("অ্যাডমিন নোটিফিকেশন ফোন নম্বর (শুধুমাত্র অ্যাডমিন)") },
                        placeholder = { Text("017XXXXXXXX") },
                        supportingText = {
                            Text("নিরাপত্তার স্বার্থে এই নম্বর সাধারণ সদস্যদের কাছে সম্পূর্ণ গোপন থাকবে। ইন্টারনেট না থাকলে এই নম্বরে SMS যাবে।")
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_admin_notif_phone_input")
                    )

                    SettingsTaggedToggleRow(
                        label = "অনলাইন পুশ নোটিফিকেশন (FCM — অ্যাপ বন্ধ থাকলেও কাজ করবে)",
                        checked = adminOnlineNotifEnabled,
                        switchModifier = Modifier.testTag("settings_online_notif_toggle"),
                        onCheckedChange = { adminOnlineNotifEnabled = it }
                    )

                    SettingsTaggedToggleRow(
                        label = "অফলাইন SMS নোটিফিকেশন (অ্যাডমিনের নম্বরে ব্যাকআপ)",
                        checked = adminSmsNotifEnabled,
                        switchModifier = Modifier.testTag("settings_sms_notif_toggle"),
                        onCheckedChange = { adminSmsNotifEnabled = it }
                    )

                    SettingsTaggedToggleRow(
                        label = "সদস্যদের স্বয়ংক্রিয় লেনদেন SMS (Admin সিম থেকে)",
                        checked = memberAutoSmsEnabled,
                        switchModifier = Modifier.testTag("settings_member_auto_sms_toggle"),
                        onCheckedChange = { wantEnable ->
                            if (wantEnable) {
                                if (!memberAutoSmsConsentAccepted) {
                                    showMemberSmsConsentDialog = true
                                } else {
                                    memberAutoSmsEnabled = true
                                    onToggleMemberAutoSmsImmediate(true)
                                    if (!hasSendSmsPerm) {
                                        smsPermTriggerNonce += 1
                                    }
                                }
                            } else {
                                memberAutoSmsEnabled = false
                                onToggleMemberAutoSmsImmediate(false)
                            }
                        }
                    )
                    if (memberAutoSmsEnabled) {
                        Text(
                            text = "সঞ্চয় জমা, সঞ্চয় উত্তোলন, ঋণ প্রদান বা কিস্তি গ্রহণের পর Admin-এর সিম থেকে স্বয়ংক্রিয়ভাবে সদস্যের নম্বরে রশিদ SMS যাবে।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    SettingsTaggedToggleRow(
                        label = "নতুন সদস্য অ্যাকাউন্ট সক্রিয় হলে স্বাগত SMS (Admin সিম থেকে)",
                        checked = memberAccountSmsEnabled,
                        switchModifier = Modifier.testTag("settings_member_account_sms_toggle"),
                        onCheckedChange = { wantEnable ->
                            if (wantEnable) {
                                if (!memberAutoSmsConsentAccepted) {
                                    showMemberSmsConsentDialog = true
                                } else {
                                    onToggleMemberAccountSmsImmediate(true)
                                    if (!hasSendSmsPerm) {
                                        smsPermTriggerNonce += 1
                                    }
                                }
                            } else {
                                onToggleMemberAccountSmsImmediate(false)
                            }
                        }
                    )
                    if (memberAccountSmsEnabled) {
                        Text(
                            text = "অ্যাডমিন নতুন সদস্যের অ্যাকাউন্ট তৈরি করলে বা আবেদন অনুমোদন করলে সদস্যের নম্বরে স্বয়ংক্রিয় বাংলা স্বাগত SMS যাবে (কখনোই পাসওয়ার্ড পাঠানো হবে না)।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (adminSmsNotifEnabled || memberAutoSmsEnabled || memberAccountSmsEnabled) {
                        if (hasSendSmsPerm) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SomitiGreenPrimary.copy(alpha = 0.12f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SomitiGreenPrimary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "SMS পাঠানোর অনুমতি (SEND_SMS) চালু আছে। সিম ও মোবাইল নেটওয়ার্ক সক্রিয় থাকলে SMS পাঠানো কাজ করবে।",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SomitiGreenPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        SmsPermissionBannerSection(
                            onPermissionsChanged = { sendSmsGranted, _ ->
                                hasSendSmsPerm = sendSmsGranted
                            },
                            triggerRequestNonce = smsPermTriggerNonce
                        )
                    }

                    if (onOpenDirectSmsHistory != null) {
                        OutlinedButton(
                            onClick = onOpenDirectSmsHistory,
                            modifier = Modifier.fillMaxWidth().testTag("settings_open_member_sms_history_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("সদস্য অটো SMS ও সরাসরি SMS ইতিহাস / পেন্ডিং দেখুন")
                        }
                    }

                    if (onOpenAdminAlertCenter != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "লেনদেন নোটিফিকেশন ইতিহাস, পেন্ডিং ও ব্যর্থ",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "পেন্ডিং: ${BengaliFormatters.formatCount(pendingTransactionAlertsCount)} • ব্যর্থ: ${BengaliFormatters.formatCount(failedTransactionAlertsCount)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = onOpenAdminAlertCenter,
                                    modifier = Modifier.testTag("settings_open_admin_alert_center_btn")
                                ) {
                                    Text("তালিকা দেখুন")
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Text(
                        "যে ইভেন্টগুলোর জন্য রিয়েল-টাইম মোবাইল পুশ নোটিফিকেশন পেতে চান তা নির্বাচন করুন (সংরক্ষণের পর কার্যকর হবে):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SocietyConstants.ADMIN_NOTIFICATION_PREF_LABELS.forEach { (key, labelBn) ->
                        SettingsToggleRow(
                            label = labelBn,
                            checked = adminNotifPrefs[key] ?: true,
                            onCheckedChange = { checked ->
                                adminNotifPrefs = adminNotifPrefs.toMutableMap().apply { put(key, checked) }
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = onSendTestAdminPush,
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().testTag("settings_test_admin_push_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("টেস্ট পুশ নোটিফিকেশন পাঠান")
                    }
                }
            }
        }

        // Save Settings Action
        item {
            Button(
                onClick = {
                    val updatedSettings = settings.copy(
                        societyNameBn = societyNameBn.trim(),
                        societyNameEn = societyNameEn.trim(),
                        logoUri = logoUri,
                        contactPhone = contactPhone.trim(),
                        contactEmail = contactEmail.trim(),
                        address = address.trim(),
                        currencyCode = currencyCode.trim().ifBlank { "BDT" },
                        currencySymbol = currencySymbol.trim().ifBlank { "৳" },
                        defaultInterestRate = interestRateText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 5.0,
                        monthlySavingsTarget = monthlyTargetText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 1000.0,
                        allowMemberLoanRequests = allowLoans,
                        allowMemberWithdrawals = allowWithdrawals,
                        adminMobileBankingNumber = adminPayNumber.trim().ifBlank { "01791052364" },
                        bkashEnabled = bkashEnabled,
                        nagadEnabled = nagadEnabled,
                        rocketEnabled = rocketEnabled,
                        bankDepositEnabled = bankDepositEnabled,
                        bankDepositAccounts = bankAccounts,
                        adminNotificationPrefs = adminNotifPrefs,
                        adminOnlineNotificationEnabled = adminOnlineNotifEnabled,
                        adminSmsNotificationEnabled = adminSmsNotifEnabled,
                        memberAutoSmsEnabled = memberAutoSmsEnabled,
                        memberCallEnabled = memberCallEnabled,
                        memberDirectChatEnabled = memberDirectChatEnabled,
                        onlineCallEnabled = onlineCallEnabled,
                        turnServerUrl = turnServerUrl.trim(),
                        turnUsername = turnUsername.trim(),
                        turnPassword = turnPassword.trim(),
                        adminContactHoursNote = adminContactHoursNote.trim()
                    )
                    if (onSaveSettingsWithNotificationConfig != null) {
                        onSaveSettingsWithNotificationConfig(updatedSettings, adminNotifPhoneInput)
                    } else {
                        onSaveSettings(updatedSettings)
                    }
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("settings_save_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("সমিতির সেটিংস সংরক্ষণ করুন")
            }
        }

        // Google Account Security & Sign-Out
        item {
            AccountSignInMethodsCard(
                sessionSummary = sessionSummary,
                onSignOut = onSignOut
            )
        }

        // Notification Permission Settings
        item {
            NotificationSettingsCard(
                fcmRegistered = fcmTokenRegistered,
                onNotificationEnabled = onNotificationPermissionEnabled
            )
        }

        // Complete App Reset, Full Pre-Reset Audit & Complete JSON Backup (Super Admin ONLY)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            tint = SomitiRedError
                        )
                        Text(
                            text = "সম্পূর্ণ অ্যাপ রিসেট, ব্যাকআপ ও অডিট",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    val adminHandle = sessionSummary.email.ifBlank { "সুপার এডমিন" }
                    Text(
                        text = "অ্যাপটিকে নতুনভাবে শুরু করতে প্রথমে সম্পূর্ণ JSON ব্যাকআপ নিন এবং অডিট রিপোর্ট যাচাই করুন। রিসেট করলে সুপার এডমিন ($adminHandle), সেটিংস ও অ্যাপের সকল ফিচার অক্ষত থাকবে—শুধুমাত্র পুরোনো সাধারণ সদস্য ও আর্থিক লেনদেন মুছে যাবে। আপনার চূড়ান্ত অনুমতি ছাড়া কোনো ডেটা মুছবে না।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (financialResetPreview != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "লাইভ ডেটাবেস অডিট রিপোর্ট (মোট ${BengaliFormatters.formatCount(financialResetPreview.totalCompleteResetDocuments)}টি রেকর্ড মুছবে):",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "• সাধারণ সদস্য (মুছে যাবে): ${BengaliFormatters.formatCount(financialResetPreview.regularMembersCount)} জন",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SomitiRedError,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "• সুপার এডমিন অ্যাকাউন্ট (অক্ষত থাকবে): ${BengaliFormatters.formatCount(financialResetPreview.preservedSuperAdminsCount)} জন ($adminHandle)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SomitiGreenPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text("• সঞ্চয় ও উত্তোলন লেনদেন: ${BengaliFormatters.formatCount(financialResetPreview.savingsCount)}টি", style = MaterialTheme.typography.bodySmall)
                                Text("• ঋণ রেকর্ড: ${BengaliFormatters.formatCount(financialResetPreview.loansCount)}টি", style = MaterialTheme.typography.bodySmall)
                                Text("• ঋণের কিস্তি পরিশোধ: ${BengaliFormatters.formatCount(financialResetPreview.repaymentsCount)}টি", style = MaterialTheme.typography.bodySmall)
                                Text("• এফডিআর (FDR) অ্যাকাউন্ট: ${BengaliFormatters.formatCount(financialResetPreview.fdrCount)}টি", style = MaterialTheme.typography.bodySmall)
                                Text("• আয়-ব্যয়ের রেকর্ড: ${BengaliFormatters.formatCount(financialResetPreview.expensesCount)}টি", style = MaterialTheme.typography.bodySmall)
                                Text("• সকল সদস্য আবেদন: ${BengaliFormatters.formatCount(financialResetPreview.allRequestsCount)}টি", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "• ব্যক্তিগত নোটিশ / ইনবক্স / ডেলিভারি: ${BengaliFormatters.formatCount(financialResetPreview.memberNotificationsCount + financialResetPreview.inboxNotificationsCount + financialResetPreview.deliveryStatusCount)}টি",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "• নন-এডমিন মন্তব্য ও ডিভাইস টোকেন: ${BengaliFormatters.formatCount(financialResetPreview.nonAdminCommentsCount + financialResetPreview.nonAdminTokensCount)}টি",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    if (lastCleanupReport != null) {
                        val isOk = lastCleanupReport.success
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = (if (isOk) SomitiGreenPrimary else SomitiRedError).copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isOk) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                                        contentDescription = null,
                                        tint = if (isOk) SomitiGreenPrimary else SomitiRedError,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = lastCleanupReport.operationTitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isOk) SomitiGreenPrimary else SomitiRedError
                                    )
                                }
                                Text(lastCleanupReport.summaryMessage, style = MaterialTheme.typography.bodySmall)
                                if (lastCleanupReport.remainingDetails.isNotEmpty()) {
                                    lastCleanupReport.remainingDetails.forEach { rem ->
                                        Text("• $rem", style = MaterialTheme.typography.labelSmall, color = SomitiRedError)
                                    }
                                }
                                if (lastCleanupReport.failedCollections.isNotEmpty()) {
                                    lastCleanupReport.failedCollections.forEach { fail ->
                                        Text("• ত্রুটি: $fail", style = MaterialTheme.typography.labelSmall, color = SomitiRedError)
                                    }
                                }
                                TextButton(onClick = onDismissCleanupReport) {
                                    Text("রিপোর্ট বন্ধ করুন")
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onLoadFinancialResetPreview,
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).testTag("settings_audit_preview_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("অডিট রিপোর্ট দেখুন", style = MaterialTheme.typography.labelMedium)
                        }
                        Button(
                            onClick = {
                                onExportFinancialBackup { jsonContent ->
                                    runCatching {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "বন্ধু মহল আস্থা সমিতি - সম্পূর্ণ ডেটাবেস ব্যাকআপ (JSON)")
                                            putExtra(Intent.EXTRA_TEXT, jsonContent)
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "সম্পূর্ণ ব্যাকআপ সংরক্ষণ করুন"))
                                    }
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).testTag("settings_export_backup_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("সম্পূর্ণ JSON ব্যাকআপ", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    OutlinedButton(
                        onClick = {
                            onLoadFinancialResetPreview()
                            showCompleteResetDialog = true
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SomitiRedError),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_complete_reset_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("সম্পূর্ণ অ্যাপ রিসেট করুন (নতুন শুরু)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // App Version, Backend Server & APK Diagnostics
        item {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("settings_version_server_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (isPaymentBackendConfigured) SomitiGreenPrimary else SomitiAmberPrimary
                        )
                        Text(
                            text = "অ্যাপ ভার্সন, সার্ভার ও APK বিল্ড তথ্য",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "সংস্করণ: v${BuildConfig.VERSION_NAME} (Build ${BengaliFormatters.formatCount(BuildConfig.VERSION_CODE)})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "প্যাকেজ: ${BuildConfig.APPLICATION_ID}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (isPaymentBackendConfigured) {
                            val active = gatewayAvailability.autoGatewayProviders.joinToString(", ")
                                .ifBlank { "ম্যানুয়াল যাচাই" }
                            "পেমেন্ট সার্ভার (AUTH_BACKEND_URL): কনফিগারকৃত • সক্রিয়: $active"
                        } else {
                            "পেমেন্ট সার্ভার (AUTH_BACKEND_URL): কনফিগার করা হয়নি (Cloud Functions ডিপ্লয় করে Secrets-এ সেট করুন)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isPaymentBackendConfigured) SomitiGreenPrimary else SomitiAmberPrimary,
                        fontWeight = FontWeight.Medium
                    )
                    OutlinedButton(
                        onClick = onRetryPaymentGatewayCheck,
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().testTag("settings_retry_backend_btn")
                    ) {
                        Text("সার্ভার সংযোগ পরীক্ষা করুন (Retry)")
                    }
                }
            }
        }

        // Profile, Security & Sign Out
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("প্রোফাইল ও Google অ্যাকাউন্ট নিরাপত্তা", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    val displayHandle = sessionSummary.email.ifBlank { "সুপার এডমিন" }
                    Text("সুপার এডমিন: $adminName", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text("সংযুক্ত Google ইমেইল: $displayHandle", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "আপনার লগইন সম্পূর্ণরূপে Google Credential Manager ও Firebase Authentication দ্বারা সুরক্ষিত। কোনো পাসওয়ার্ড অ্যাপে বা ডেটাবেসে সংরক্ষণ করা হয় না।",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider()
                    OutlinedButton(
                        onClick = onSignOut,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SomitiRedError),
                        modifier = Modifier.fillMaxWidth().testTag("settings_signout_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("অ্যাকাউন্ট থেকে লগআউট করুন")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showMemberSmsConsentDialog) {
        AlertDialog(
            onDismissRequest = { showMemberSmsConsentDialog = false },
            icon = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = SomitiBluePrimary) },
            title = { Text("সদস্যদের স্বয়ংক্রিয় SMS অনুমতি ও সম্মতি", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "এই অপশনটি চালু করলে আপনি যখনই কোনো সদস্যের সঞ্চয় জমা, সঞ্চয় উত্তোলন, ঋণ অনুমোদন/প্রদান বা ঋণের কিস্তি এন্ট্রি করবেন, তখন আপনার ফোনের সিম কার্ড থেকে স্বয়ংক্রিয়ভাবে সেই সদস্যের সংরক্ষিত মোবাইল নম্বরে লেনদেনের রশিদ SMS পাঠানো হবে।",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "• অনুমতি (SEND_SMS): শুধুমাত্র আপনি লেনদেন করলে সংশ্লিষ্ট সদস্যকে রশিদ SMS পাঠানোর জন্য ব্যবহৃত হবে।\n" +
                            "• খরচ: আপনার ফোনের সিমের সাধারণ SMS ব্যালেন্স/প্যাক থেকে চার্জ কাটা হবে।\n" +
                            "• গোপনীয়তা: ইনবক্সের কোনো SMS পড়া হবে না এবং আপনার অনুমতি ছাড়া কোনো SMS পাঠানো হবে না। সেটিংস থেকে যেকোনো সময় বন্ধ করতে পারবেন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAcceptMemberAutoSmsConsent()
                        memberAutoSmsEnabled = true
                        onToggleMemberAutoSmsImmediate(true)
                        onToggleMemberAccountSmsImmediate(true)
                        showMemberSmsConsentDialog = false
                        if (!DirectSmsEngine.hasSendSmsPermission(context)) {
                            smsPermTriggerNonce += 1
                        }
                    },
                    modifier = Modifier.testTag("member_auto_sms_consent_confirm_btn")
                ) {
                    Text("সম্মতি দিচ্ছি ও চালু করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMemberSmsConsentDialog = false }) {
                    Text("বাতিল")
                }
            }
        )
    }

    if (showCompleteResetDialog) {
        CompleteAppResetConfirmationDialog(
            adminHandle = sessionSummary.email.ifBlank { "সুপার এডমিন" },
            preview = financialResetPreview,
            isBusy = isBusy,
            onDismiss = { showCompleteResetDialog = false },
            onConfirmReset = {
                showCompleteResetDialog = false
                onExecuteCompleteAppReset()
            }
        )
    }

    if (showAddBankDialog) {
        var bName by remember { mutableStateOf("") }
        var holder by remember { mutableStateOf("") }
        var accNo by remember { mutableStateOf("") }
        var branch by remember { mutableStateOf("") }
        var routing by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddBankDialog = false },
            title = { Text("নতুন ব্যাংক অ্যাকাউন্ট যোগ", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = bName, onValueChange = { bName = it }, label = { Text("ব্যাংকের নাম *") }, singleLine = true)
                    OutlinedTextField(value = holder, onValueChange = { holder = it }, label = { Text("অ্যাকাউন্ট হোল্ডারের নাম *") }, singleLine = true)
                    OutlinedTextField(value = accNo, onValueChange = { accNo = it }, label = { Text("অ্যাকাউন্ট নম্বর *") }, singleLine = true)
                    OutlinedTextField(value = branch, onValueChange = { branch = it }, label = { Text("শাখা") }, singleLine = true)
                    OutlinedTextField(value = routing, onValueChange = { routing = it }, label = { Text("রাউটিং নম্বর") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        bankAccounts = bankAccounts + AdminBankDepositInfo(
                            bankName = bName.trim(),
                            accountHolderName = holder.trim(),
                            accountNumber = accNo.trim(),
                            branchName = branch.trim(),
                            routingNumber = routing.trim(),
                            accountType = "CURRENT",
                            active = true
                        )
                        showAddBankDialog = false
                    },
                    enabled = bName.trim().length >= 2 && holder.trim().length >= 2 && accNo.trim().length >= 4
                ) {
                    Text("যোগ করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddBankDialog = false }) { Text("বাতিল") }
            }
        )
    }
}

@Composable
private fun CompleteAppResetConfirmationDialog(
    adminHandle: String,
    preview: FinancialResetPreview?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmReset: () -> Unit
) {
    var backupChecked by remember { mutableStateOf(false) }
    var confirmationPhrase by remember { mutableStateOf("") }
    val phraseMatches = confirmationPhrase.trim().equals("RESET", ignoreCase = true) ||
        confirmationPhrase.trim() == "রিসেট"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "চূড়ান্ত নিশ্চিতকরণ: সম্পূর্ণ অ্যাপ রিসেট",
                fontWeight = FontWeight.Bold,
                color = SomitiRedError
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "এই প্রক্রিয়ায় পুরোনো সকল সাধারণ সদস্য এবং সকল সঞ্চয়, ঋণ, কিস্তি, এফডিআর, আয়-ব্যয় ও সদস্য আবেদন স্থায়ীভাবে মুছে যাবে।",
                    style = MaterialTheme.typography.bodyMedium
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SomitiGreenPrimary.copy(alpha = 0.1f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "সম্পূর্ণ অক্ষত থাকবে:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SomitiGreenPrimary
                        )
                        Text("• সুপার এডমিন অ্যাকাউন্ট ($adminHandle)", style = MaterialTheme.typography.bodySmall)
                        Text("• Firebase প্রজেক্ট, মোবাইল ও পাসওয়ার্ড লগইন সিস্টেম এবং অ্যাপের সকল ফিচার", style = MaterialTheme.typography.bodySmall)
                        Text("• সমিতির সেটিংস, মিডিয়া গ্যালারি ও অডিট লগ", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (preview != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SomitiRedError.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "স্থায়ীভাবে মুছে যাবে (মোট ${BengaliFormatters.formatCount(preview.totalCompleteResetDocuments)}টি রেকর্ড):",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = SomitiRedError
                            )
                            Text("• সাধারণ সদস্য: ${BengaliFormatters.formatCount(preview.regularMembersCount)} জন", style = MaterialTheme.typography.bodySmall)
                            Text("• সঞ্চয়/উত্তোলন: ${BengaliFormatters.formatCount(preview.savingsCount)}টি • ঋণ: ${BengaliFormatters.formatCount(preview.loansCount)}টি • কিস্তি: ${BengaliFormatters.formatCount(preview.repaymentsCount)}টি", style = MaterialTheme.typography.bodySmall)
                            Text("• এফডিআর: ${BengaliFormatters.formatCount(preview.fdrCount)}টি • আয়-ব্যয়: ${BengaliFormatters.formatCount(preview.expensesCount)}টি • আবেদন: ${BengaliFormatters.formatCount(preview.allRequestsCount)}টি", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Text(
                    text = "নোট: পুরোনো সদস্যদের Auth অ্যাকাউন্ট আলাদাভাবে মুছতে চাইলে সদস্য তালিকা থেকে প্রতিটি সদস্য মুছুন (সুপার এডমিন $adminHandle অক্ষত থাকবে)।",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = backupChecked,
                        onCheckedChange = { backupChecked = it },
                        modifier = Modifier.testTag("settings_reset_backup_checkbox")
                    )
                    Text(
                        text = "আমি সম্পূর্ণ JSON ব্যাকআপ সংরক্ষণ করেছি এবং রিসেট করতে নিশ্চিত।",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = confirmationPhrase,
                    onValueChange = { confirmationPhrase = it },
                    label = { Text("নিশ্চিত করতে লিখুন: RESET") },
                    placeholder = { Text("RESET") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("settings_reset_confirm_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmReset,
                enabled = !isBusy && backupChecked && phraseMatches,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SomitiRedError,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("settings_reset_execute_btn")
            ) {
                Text("স্থায়ীভাবে রিসেট করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        }
    )
}

@Composable
private fun SettingsToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    SettingsTaggedToggleRow(
        label = label,
        checked = checked,
        switchModifier = Modifier,
        onCheckedChange = onCheckedChange
    )
}

@Composable
private fun SettingsTaggedToggleRow(
    label: String,
    checked: Boolean,
    switchModifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = switchModifier)
    }
}

private fun copyLogoToInternalStorage(context: Context, uri: Uri): String? {
    return try {
        val dir = File(context.filesDir, "society").apply { mkdirs() }
        val outFile = File(dir, "society_logo_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output)
            }
        }
        outFile.absolutePath
    } catch (_: Exception) {
        null
    }
}
