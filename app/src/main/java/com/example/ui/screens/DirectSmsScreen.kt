package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.Member
import com.example.data.SimCardInfo
import com.example.data.SmsBulkProgress
import com.example.data.SmsLogRecord
import com.example.data.SmsRecipientDraft
import com.example.data.SocietySettings
import com.example.sms.DirectSmsEngine
import com.example.sms.SmsSegmentCalculator
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpandableDetailText
import com.example.ui.components.FullPersonNameText
import com.example.ui.components.SmsPermissionBannerSection
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiAmberContainer
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBlueContainer
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenContainer
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiOnAmberContainer
import com.example.ui.theme.SomitiOnBlueContainer
import com.example.ui.theme.SomitiOnGreenContainer
import com.example.ui.theme.SomitiOnRedContainer
import com.example.ui.theme.SomitiRedContainer
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DirectSmsScreen(
    settings: SocietySettings,
    members: List<Member>,
    availableSims: List<SimCardInfo>,
    smsHistory: List<SmsLogRecord>,
    bulkProgress: SmsBulkProgress,
    initialTab: Int? = null,
    onConsumeInitialTab: () -> Unit = {},
    onRefreshSims: () -> Unit,
    onSendSmsBatch: (
        recipients: List<SmsRecipientDraft>,
        subject: String,
        messageTemplate: String,
        simCard: SimCardInfo
    ) -> Unit,
    onRetryFailedSms: (SmsLogRecord, SimCardInfo) -> Unit,
    onCancelBulkSms: () -> Unit,
    onSyncNow: () -> Unit
) {
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(initialTab?.coerceIn(0, 1) ?: 0) }

    LaunchedEffect(initialTab) {
        if (initialTab != null) {
            activeTab = initialTab.coerceIn(0, 1)
            onConsumeInitialTab()
        }
    }

    // Runtime Permission State (live-synced via SmsPermissionBannerSection ON_RESUME observer)
    var hasSendPermission by remember { mutableStateOf(DirectSmsEngine.hasSendSmsPermission(context)) }
    var permissionRequestNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        hasSendPermission = DirectSmsEngine.hasSendSmsPermission(context)
        onRefreshSims()
    }

    // Selected SIM state
    var selectedSimSubId by remember(availableSims) {
        val defaultSim = availableSims.firstOrNull { it.isDefault } ?: availableSims.firstOrNull()
        mutableIntStateOf(defaultSim?.subscriptionId ?: -1)
    }
    val selectedSim = remember(availableSims, selectedSimSubId) {
        availableSims.firstOrNull { it.subscriptionId == selectedSimSubId }
            ?: availableSims.firstOrNull()
            ?: SimCardInfo()
    }

    // Composer State
    var manualPhoneInput by remember { mutableStateOf("") }
    var manualPhoneError by remember { mutableStateOf<String?>(null) }
    var selectedRecipients by remember { mutableStateOf<List<SmsRecipientDraft>>(emptyList()) }
    var subjectText by remember { mutableStateOf("") }
    var messageText by remember { mutableStateOf("") }
    var showMemberPicker by remember { mutableStateOf(false) }
    var showSendConfirmDialog by remember { mutableStateOf(false) }

    // History Filter State
    var historySearch by remember { mutableStateOf("") }
    var historyStatusFilter by remember { mutableStateOf("ALL") }
    var retryCandidate by remember { mutableStateOf<SmsLogRecord?>(null) }

    val isOnline = remember(smsHistory.size, activeTab) { DirectSmsEngine.isInternetConnected(context) }
    val cellularWarning = remember(hasSendPermission, activeTab) { DirectSmsEngine.checkCellularReadiness(context) }
    val unsyncedCount = remember(smsHistory) { smsHistory.count { !it.isSyncedToCloud } }

    // Combine selected recipients + optional valid manual number typed in field
    val effectiveRecipients = remember(selectedRecipients, manualPhoneInput) {
        val combined = selectedRecipients.toMutableList()
        val typedNorm = SmsSegmentCalculator.normalizePhoneNumber(manualPhoneInput)
        if (typedNorm.isNotEmpty() && SmsSegmentCalculator.isValidPhoneNumber(typedNorm)) {
            if (combined.none { it.phoneNumber == typedNorm }) {
                combined.add(
                    SmsRecipientDraft(
                        recipientName = typedNorm,
                        phoneNumber = typedNorm
                    )
                )
            }
        }
        combined.distinctBy { it.phoneNumber }
    }

    val liveMetrics = remember(messageText) { SmsSegmentCalculator.calculateMetrics(messageText) }
    val totalEstimatedSegments = remember(effectiveRecipients, messageText) {
        if (effectiveRecipients.isEmpty() || messageText.isBlank()) {
            0
        } else {
            effectiveRecipients.sumOf { rec ->
                val text = SmsSegmentCalculator.personalizeMessage(
                    messageText.trim(),
                    rec.recipientName,
                    rec.recipientMemberCode
                )
                SmsSegmentCalculator.calculateMetrics(text).segmentCount.coerceAtLeast(1)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Tab Selector: Composer vs History
        TabRow(selectedTabIndex = activeTab) {
            Tab(
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                text = { Text("এসএমএস পাঠান", fontWeight = FontWeight.SemiBold) },
                icon = { Icon(Icons.Rounded.Sms, contentDescription = "এসএমএস পাঠান") },
                modifier = Modifier.testTag("sms_tab_composer")
            )
            Tab(
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                text = {
                    Text(
                        text = "ইতিহাস (${BengaliFormatters.formatCount(smsHistory.size)})",
                        fontWeight = FontWeight.SemiBold
                    )
                },
                icon = { Icon(Icons.Rounded.History, contentDescription = "এসএমএস ইতিহাস") },
                modifier = Modifier.testTag("sms_tab_history")
            )
        }

        if (activeTab == 0) {
            // -----------------------------------------------------------------
            // TAB 0: DIRECT SIM SMS COMPOSER
            // -----------------------------------------------------------------
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Offline / Online & SIM Readiness Banner
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (cellularWarning != null) {
                                SomitiRedContainer
                            } else if (isOnline) {
                                SomitiGreenContainer
                            } else {
                                SomitiBlueContainer
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            cellularWarning != null -> Icons.Rounded.WarningAmber
                                            isOnline -> Icons.Rounded.CloudDone
                                            else -> Icons.Rounded.PhoneAndroid
                                        },
                                        contentDescription = null,
                                        tint = when {
                                            cellularWarning != null -> SomitiOnRedContainer
                                            isOnline -> SomitiOnGreenContainer
                                            else -> SomitiOnBlueContainer
                                        }
                                    )
                                    Column {
                                        Text(
                                            text = when {
                                                cellularWarning != null -> "সিম নেটওয়ার্ক সতর্কতা"
                                                isOnline -> "সিম এসএমএস প্রস্তুত • অনলাইন ক্লাউড সিঙ্ক চালু"
                                                else -> "অফলাইন সিম মোড সক্রিয় (ইন্টারনেট ছাড়াই এসএমএস পাঠান)"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = when {
                                                cellularWarning != null -> SomitiOnRedContainer
                                                isOnline -> SomitiOnGreenContainer
                                                else -> SomitiOnBlueContainer
                                            }
                                        )
                                        Text(
                                            text = cellularWarning
                                                ?: if (isOnline) {
                                                    "আপনার ফোনের সিম ব্যালেন্স ব্যবহার করে সরাসরি এসএমএস পাঠানো হবে এবং ইতিহাস সংরক্ষিত থাকবে।"
                                                } else {
                                                    "ইন্টারনেট নেই—ক্যাশড সদস্য তালিকা ও সিম কার্ড দিয়ে সরাসরি এসএমএস পাঠাতে পারবেন। অনলাইন হলে ইতিহাস সিঙ্ক হবে।"
                                                },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = when {
                                                cellularWarning != null -> SomitiOnRedContainer
                                                isOnline -> SomitiOnGreenContainer
                                                else -> SomitiOnBlueContainer
                                            }
                                        )
                                    }
                                }
                                if (isOnline && unsyncedCount > 0) {
                                    TextButton(onClick = onSyncNow) {
                                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("সিঙ্ক (${BengaliFormatters.formatCount(unsyncedCount)})")
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Native Runtime SMS Permission Card (handles Denied, Permanently Denied & Android 13-16 Restricted Settings)
                item {
                    SmsPermissionBannerSection(
                        onPermissionsChanged = { sendGranted, _ ->
                            hasSendPermission = sendGranted
                            onRefreshSims()
                        },
                        triggerRequestNonce = permissionRequestNonce
                    )
                }

                // 3. Live Bulk Progress Card (when sending or completed)
                if (bulkProgress.totalCount > 0) {
                    item {
                        BulkProgressCard(
                            progress = bulkProgress,
                            onCancel = onCancelBulkSms
                        )
                    }
                }

                // 4. Recipients Section Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "প্রাপক নির্বাচন (${BengaliFormatters.formatCount(effectiveRecipients.size)} জন)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (selectedRecipients.isNotEmpty()) {
                                    TextButton(onClick = { selectedRecipients = emptyList() }) {
                                        Text("সব মুছুন")
                                    }
                                }
                            }

                            // Quick member contact actions
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showMemberPicker = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sms_pick_members_btn")
                                ) {
                                    Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("সদস্য বাছাই", textAlign = TextAlign.Center, softWrap = true)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val activeDrafts = members
                                            .filter { it.status == "ACTIVE" && SmsSegmentCalculator.isValidPhoneNumber(it.phone) }
                                            .map { m ->
                                                SmsRecipientDraft(
                                                    recipientMemberId = m.id,
                                                    recipientMemberCode = m.memberCode,
                                                    recipientName = m.name,
                                                    phoneNumber = SmsSegmentCalculator.normalizePhoneNumber(m.phone)
                                                )
                                            }
                                            .distinctBy { it.phoneNumber }
                                        selectedRecipients = (selectedRecipients + activeDrafts).distinctBy { it.phoneNumber }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sms_select_all_active_btn")
                                ) {
                                    Icon(Icons.Rounded.People, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("সকল সক্রিয় সদস্য", textAlign = TextAlign.Center, softWrap = true)
                                }
                            }

                            // Manual Phone Number Input
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = manualPhoneInput,
                                    onValueChange = {
                                        manualPhoneInput = it
                                        manualPhoneError = null
                                    },
                                    label = { Text("মোবাইল নম্বর লিখুন (যেমন: 017XXXXXXXX)") },
                                    singleLine = true,
                                    isError = manualPhoneError != null,
                                    supportingText = manualPhoneError?.let { err -> { Text(err) } },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sms_manual_phone_input")
                                )
                                Button(
                                    onClick = {
                                        val norm = SmsSegmentCalculator.normalizePhoneNumber(manualPhoneInput)
                                        if (!SmsSegmentCalculator.isValidPhoneNumber(norm)) {
                                            manualPhoneError = "সঠিক মোবাইল নম্বর লিখুন"
                                        } else {
                                            val matchedMember = members.firstOrNull {
                                                SmsSegmentCalculator.normalizePhoneNumber(it.phone) == norm
                                            }
                                            val draft = if (matchedMember != null) {
                                                SmsRecipientDraft(
                                                    recipientMemberId = matchedMember.id,
                                                    recipientMemberCode = matchedMember.memberCode,
                                                    recipientName = matchedMember.name,
                                                    phoneNumber = norm
                                                )
                                            } else {
                                                SmsRecipientDraft(
                                                    recipientName = norm,
                                                    phoneNumber = norm
                                                )
                                            }
                                            selectedRecipients = (selectedRecipients + draft).distinctBy { it.phoneNumber }
                                            manualPhoneInput = ""
                                            manualPhoneError = null
                                        }
                                    },
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .testTag("sms_add_manual_phone_btn")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "নম্বর যোগ করুন")
                                }
                            }

                            // Selected Recipients Chips
                            if (selectedRecipients.isNotEmpty()) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    selectedRecipients.take(16).forEach { rec ->
                                        InputChip(
                                            selected = true,
                                            onClick = {
                                                selectedRecipients = selectedRecipients.filterNot { it.phoneNumber == rec.phoneNumber }
                                            },
                                            label = {
                                                Text(
                                                    text = if (rec.recipientName != rec.phoneNumber) {
                                                        "${rec.recipientName} (${rec.phoneNumber})"
                                                    } else {
                                                        rec.phoneNumber
                                                    },
                                                    softWrap = true
                                                )
                                            },
                                            trailingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "সরান",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        )
                                    }
                                    if (selectedRecipients.size > 16) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                text = "+আরও ${BengaliFormatters.formatCount(selectedRecipients.size - 16)} জন",
                                                style = MaterialTheme.typography.labelMedium,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Dual-SIM Selector Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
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
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SimCard,
                                        contentDescription = null,
                                        tint = SomitiBluePrimary
                                    )
                                    Text(
                                        text = "সিম কার্ড নির্বাচন (SIM 1 / SIM 2)",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                IconButton(
                                    onClick = onRefreshSims,
                                    modifier = Modifier.testTag("sms_refresh_sim_btn")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "সিম রিফ্রেশ")
                                }
                            }

                            availableSims.forEach { sim ->
                                val isSelected = sim.subscriptionId == selectedSim.subscriptionId
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    },
                                    border = if (isSelected) {
                                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    } else {
                                        null
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedSimSubId = sim.subscriptionId }
                                        .testTag("sms_sim_option_${sim.slotIndex}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = { selectedSimSubId = sim.subscriptionId }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = sim.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = if (sim.isDefault) {
                                                    "সিস্টেম ডিফল্ট এসএমএস সিম • স্বাভাবিক সিম চার্জ প্রযোজ্য"
                                                } else {
                                                    "সিম স্লট ${BengaliFormatters.formatCount(sim.slotIndex + 1)} • স্বাভাবিক সিম চার্জ প্রযোজ্য"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. Message Composer Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "এসএমএস বার্তা লিখুন",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            OutlinedTextField(
                                value = subjectText,
                                onValueChange = { if (it.length <= 120) subjectText = it },
                                label = { Text("বিষয় (ঐচ্ছিক - শুধুমাত্র অভ্যন্তরীণ ইতিহাসের জন্য)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sms_subject_input")
                            )

                            // Quick Bengali society templates
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        subjectText = "মাসিক সঞ্চয় রিমাইন্ডার"
                                        messageText = "আসসালামু আলাইকুম {নাম}, ${settings.societyNameBn}-এ চলতি মাসের সঞ্চয় জমা দেওয়ার জন্য অনুরোধ করা হলো। ধন্যবাদ।"
                                    },
                                    label = { Text("সঞ্চয় রিমাইন্ডার") }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        subjectText = "ঋণের কিস্তি রিমাইন্ডার"
                                        messageText = "প্রিয় {নাম} ({আইডি}), ${settings.societyNameBn}-এ আপনার ঋণের মাসিক কিস্তি যথাসময়ে পরিশোধ করার জন্য অনুরোধ রইল।"
                                    },
                                    label = { Text("কিস্তি রিমাইন্ডার") }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        subjectText = "সমিতির জরুরি সভা"
                                        messageText = "প্রিয় {নাম}, ${settings.societyNameBn}-এর আগামী সাধারণ সভায় আপনার উপস্থিতি একান্ত কাম্য।"
                                    },
                                    label = { Text("সভার নোটিশ") }
                                )
                            }

                            OutlinedTextField(
                                value = messageText,
                                onValueChange = { if (it.length <= 1600) messageText = it },
                                label = { Text("বার্তা * (বাংলা বা ইংরেজি)") },
                                minLines = 4,
                                maxLines = 8,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sms_message_input")
                            )

                            // Personalization placeholder buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "পার্সোনালাইজেশন:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.clickable { messageText += "{নাম}" }
                                ) {
                                    Text(
                                        text = "+ {নাম}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.clickable { messageText += "{আইডি}" }
                                ) {
                                    Text(
                                        text = "+ {আইডি}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            // Live SMS Character, Encoding & Segment Metrics Box
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "অক্ষর সংখ্যা: ${BengaliFormatters.formatCount(liveMetrics.characterCount)} (বাকি: ${BengaliFormatters.formatCount(liveMetrics.remainingInCurrentSegment)})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = liveMetrics.encodingName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "প্রতি এসএমএস সেগমেন্ট: ${BengaliFormatters.formatCount(liveMetrics.segmentCount)}টি",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "মোট আনুমানিক সিম এসএমএস: ${BengaliFormatters.formatCount(totalEstimatedSegments)}টি",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = SomitiGreenPrimary
                                        )
                                    }
                                }
                            }

                            // Primary Send SMS Button
                            Button(
                                onClick = {
                                    if (!hasSendPermission) {
                                        permissionRequestNonce += 1
                                    } else {
                                        showSendConfirmDialog = true
                                    }
                                },
                                enabled = effectiveRecipients.isNotEmpty() &&
                                    messageText.isNotBlank() &&
                                    !bulkProgress.isRunning &&
                                    cellularWarning == null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("sms_send_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (effectiveRecipients.size <= 1) {
                                        "সিম দিয়ে সরাসরি এসএমএস পাঠান"
                                    } else {
                                        "${BengaliFormatters.formatCount(effectiveRecipients.size)} জনকে সরাসরি এসএমএস পাঠান"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        } else {
            // -----------------------------------------------------------------
            // TAB 1: DIRECT SIM SMS HISTORY
            // -----------------------------------------------------------------
            val sentOrDelivered = remember(smsHistory) {
                smsHistory.count { it.status == "SENT_TO_NETWORK" || it.status == "DELIVERED" }
            }
            val failedCount = remember(smsHistory) {
                smsHistory.count { it.status == "FAILED" }
            }
            val pendingOrSendingCount = remember(smsHistory) {
                smsHistory.count { it.status == "PENDING" || it.status == "SENDING" }
            }

            val filteredHistory = remember(smsHistory, historySearch, historyStatusFilter) {
                val q = historySearch.trim().lowercase()
                smsHistory.filter { rec ->
                    val statusOk = when (historyStatusFilter) {
                        "ALL" -> true
                        "PENDING_GROUP" -> rec.status == "PENDING" || rec.status == "SENDING"
                        else -> rec.status == historyStatusFilter
                    }
                    val queryOk = q.isEmpty() ||
                        rec.recipientName.lowercase().contains(q) ||
                        rec.phoneNumber.lowercase().contains(q) ||
                        rec.message.lowercase().contains(q) ||
                        rec.subject.lowercase().contains(q) ||
                        rec.smsCode.lowercase().contains(q)
                    statusOk && queryOk
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Summary Strip
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SmsStatChip(
                            label = "মোট",
                            count = smsHistory.size,
                            bg = SomitiBlueContainer,
                            fg = SomitiOnBlueContainer,
                            modifier = Modifier.weight(1f)
                        )
                        SmsStatChip(
                            label = "পাঠানো হয়েছে",
                            count = sentOrDelivered,
                            bg = SomitiGreenContainer,
                            fg = SomitiOnGreenContainer,
                            modifier = Modifier.weight(1f)
                        )
                        SmsStatChip(
                            label = "ব্যর্থ",
                            count = failedCount,
                            bg = SomitiRedContainer,
                            fg = SomitiOnRedContainer,
                            modifier = Modifier.weight(1f)
                        )
                        SmsStatChip(
                            label = "অপেক্ষমাণ",
                            count = pendingOrSendingCount,
                            bg = SomitiAmberContainer,
                            fg = SomitiOnAmberContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (!hasSendPermission && (pendingOrSendingCount > 0 || failedCount > 0)) {
                    item {
                        SmsPermissionBannerSection(
                            onPermissionsChanged = { sendSmsGranted, _ ->
                                hasSendPermission = sendSmsGranted
                            },
                            triggerRequestNonce = permissionRequestNonce
                        )
                    }
                }

                // Sync bar if offline records exist
                if (unsyncedCount > 0) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${BengaliFormatters.formatCount(unsyncedCount)}টি অফলাইন এসএমএস ক্লাউড সিঙ্কের অপেক্ষায়",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onSyncNow) {
                                    Text("এখনই সিঙ্ক করুন")
                                }
                            }
                        }
                    }
                }

                // Search + Status Filters
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SomitiSearchField(
                            query = historySearch,
                            onQueryChange = { historySearch = it },
                            placeholder = "প্রাপক, নম্বর বা বার্তা খুঁজুন...",
                            tag = "sms_history_search_input"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val filters = listOf(
                                "ALL" to "সব",
                                "SENT_TO_NETWORK" to "পাঠানো হয়েছে",
                                "DELIVERED" to "ডেলিভারড",
                                "FAILED" to "ব্যর্থ",
                                "PENDING_GROUP" to "অপেক্ষমাণ"
                            )
                            filters.forEach { (key, label) ->
                                FilterChip(
                                    selected = historyStatusFilter == key,
                                    onClick = { historyStatusFilter = key },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }

                if (filteredHistory.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Sms,
                            title = "কোনো এসএমএস ইতিহাস পাওয়া যায়নি",
                            subtitle = "সরাসরি সিমের মাধ্যমে পাঠানো সকল এসএমএস-এর বিবরণ ও ডেলিভারি স্ট্যাটাস এখানে সংরক্ষিত থাকবে।"
                        )
                    }
                } else {
                    items(filteredHistory, key = { it.smsCode.ifBlank { it.id } }) { record ->
                        SmsHistoryItemCard(
                            record = record,
                            onRetryClick = { retryCandidate = record }
                        )
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Dialogs
    // -------------------------------------------------------------------------

    if (showMemberPicker) {
        SmsMemberPickerDialog(
            members = members,
            initialSelectedPhones = selectedRecipients.map { it.phoneNumber }.toSet(),
            onConfirm = { pickedDrafts ->
                val manualOnly = selectedRecipients.filter { it.recipientMemberId.isBlank() }
                selectedRecipients = (manualOnly + pickedDrafts).distinctBy { it.phoneNumber }
                showMemberPicker = false
            },
            onDismiss = { showMemberPicker = false }
        )
    }

    if (showSendConfirmDialog && effectiveRecipients.isNotEmpty()) {
        val firstRecipient = effectiveRecipients.first()
        val previewMessage = SmsSegmentCalculator.personalizeMessage(
            messageText.trim(),
            firstRecipient.recipientName,
            firstRecipient.recipientMemberCode
        )
        AlertDialog(
            onDismissRequest = { showSendConfirmDialog = false },
            icon = { Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = SomitiBluePrimary) },
            title = { Text("সরাসরি সিম এসএমএস নিশ্চিত করুন", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "• মোট প্রাপক: ${BengaliFormatters.formatCount(effectiveRecipients.size)} জন\n" +
                            "• নির্বাচিত সিম: ${selectedSim.displayName}\n" +
                            "• আনুমানিক মোট সিম এসএমএস: ${BengaliFormatters.formatCount(totalEstimatedSegments)}টি সেগমেন্ট\n" +
                            "• চার্জ: আপনার সিমের সাধারণ এসএমএস ব্যালেন্স/প্যাক থেকে কাটা হবে।",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "বার্তার নমুনা (${firstRecipient.recipientName}):",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                            ExpandableDetailText(
                                text = previewMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                collapsedLines = 5
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSendConfirmDialog = false
                        val toSend = effectiveRecipients
                        val subj = subjectText
                        val body = messageText
                        onSendSmsBatch(toSend, subj, body, selectedSim)
                        manualPhoneInput = ""
                        selectedRecipients = emptyList()
                        subjectText = ""
                        messageText = ""
                    },
                    modifier = Modifier.testTag("sms_dialog_confirm_send_btn")
                ) {
                    Text("হ্যাঁ, এখনই পাঠান")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSendConfirmDialog = false }) {
                    Text("বাতিল")
                }
            }
        )
    }

    retryCandidate?.let { rec ->
        AlertDialog(
            onDismissRequest = { retryCandidate = null },
            title = { Text("ব্যর্থ এসএমএস পুনরায় পাঠান", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "প্রাপক: ${rec.recipientName} (${rec.phoneNumber})\n" +
                        "নির্বাচিত সিম: ${selectedSim.displayName}\n\n" +
                        "আপনি কি এই এসএমএসটি পুনরায় আপনার সিম কার্ড থেকে পাঠাতে চান?",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!hasSendPermission) {
                            retryCandidate = null
                            permissionRequestNonce += 1
                        } else {
                            onRetryFailedSms(rec, selectedSim)
                            retryCandidate = null
                        }
                    },
                    modifier = Modifier.testTag("sms_confirm_retry_btn")
                ) {
                    Text(if (hasSendPermission) "পুনরায় পাঠান" else "অনুমতি দিন ও পাঠান")
                }
            },
            dismissButton = {
                TextButton(onClick = { retryCandidate = null }) {
                    Text("বাতিল")
                }
            }
        )
    }
}

@Composable
private fun BulkProgressCard(
    progress: SmsBulkProgress,
    onCancel: () -> Unit
) {
    val fraction = if (progress.totalCount > 0) {
        (progress.processedCount.toFloat() / progress.totalCount.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        progress.isRunning -> "এসএমএস পাঠানো হচ্ছে: ${progress.currentRecipientName}"
                        progress.cancelled -> "বাল্ক এসএমএস আংশিক বাতিল হয়েছে"
                        else -> "সর্বশেষ এসএমএস ব্যাচ সম্পন্ন"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    softWrap = true
                )
                if (progress.isRunning) {
                    TextButton(
                        onClick = onCancel,
                        colors = ButtonDefaults.textButtonColors(contentColor = SomitiRedError)
                    ) {
                        Text("বাতিল করুন")
                    }
                }
            }
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "অগ্রগতি: ${BengaliFormatters.formatCount(progress.processedCount)} / ${BengaliFormatters.formatCount(progress.totalCount)}",
                    style = MaterialTheme.typography.labelSmall
                )
                Text(
                    text = "প্রেরিত: ${BengaliFormatters.formatCount(progress.sentCount)} • ব্যর্থ: ${BengaliFormatters.formatCount(progress.failedCount)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (progress.failedCount > 0) SomitiRedError else SomitiGreenPrimary
                )
            }
        }
    }
}

@Composable
private fun SmsStatChip(
    label: String,
    count: Int,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = bg
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = BengaliFormatters.formatCount(count),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = fg
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                textAlign = TextAlign.Center,
                softWrap = true
            )
        }
    }
}

@Composable
private fun SmsHistoryItemCard(
    record: SmsLogRecord,
    onRetryClick: () -> Unit
) {
    val canManualRetry = record.status == "FAILED" || record.status == "PENDING"
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    FullPersonNameText(
                        name = buildString {
                            append(record.recipientName.ifBlank { record.phoneNumber })
                            if (record.recipientMemberCode.isNotBlank()) {
                                append(" (${record.recipientMemberCode})")
                            }
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${record.phoneNumber} • ${record.simDisplayName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    text = BengaliFormatters.smsStatusLabel(record.status),
                    statusKey = record.status
                )
            }

            if (record.subject.isNotBlank()) {
                Text(
                    text = "বিষয়: ${record.subject}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = record.message,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(10.dp)
                )
            }

            if (record.errorMessage.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SomitiRedContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = SomitiOnRedContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = record.errorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = SomitiOnRedContainer
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${BengaliFormatters.formatIsoDateTimeBn(record.sentDateTime)} • ${BengaliFormatters.formatCount(record.segmentCount)} সেগমেন্ট",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (record.isSyncedToCloud) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = if (record.isSyncedToCloud) SomitiGreenPrimary else SomitiAmberPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (record.isSyncedToCloud) "ক্লাউডে সংরক্ষিত" else "অফলাইন সংরক্ষিত",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (record.isSyncedToCloud) SomitiGreenPrimary else SomitiAmberPrimary
                        )
                        if (record.attemptCount > 1) {
                            Text(
                                text = "• চেষ্টা: ${BengaliFormatters.formatCount(record.attemptCount)} বার",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (canManualRetry) {
                    OutlinedButton(
                        onClick = onRetryClick,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("sms_retry_btn_${record.smsCode}")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("পুনরায় পাঠান", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
