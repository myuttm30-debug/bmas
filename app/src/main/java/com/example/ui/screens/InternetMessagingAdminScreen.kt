package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.DeviceTokenRecord
import com.example.data.DirectChatMessage
import com.example.data.DirectMessageThread
import com.example.data.Member
import com.example.data.MessageDeliveryStatus
import com.example.data.MessagingAnalyticsSummary
import com.example.data.SimCardInfo
import com.example.data.SmsBulkProgress
import com.example.data.SocietyMessage
import com.example.data.SocietySettings
import com.example.data.UserInboxNotification
import com.example.messaging.SomitiNotificationHelper
import com.example.sms.DirectSmsEngine
import com.example.sms.SmsSegmentCalculator
import com.example.ui.components.AdminDirectChatInboxTab
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpandableDetailText
import com.example.ui.components.FullPersonNameText
import com.example.ui.components.KpiStatCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SmsPermissionBannerSection
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBlueBright
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun InternetMessagingAdminScreen(
    settings: SocietySettings,
    members: List<Member>,
    societyMessages: List<SocietyMessage>,
    inboxNotifications: List<UserInboxNotification>,
    deliveryStatuses: List<MessageDeliveryStatus>,
    deviceTokens: List<DeviceTokenRecord>,
    analytics: MessagingAnalyticsSummary,
    availableSims: List<SimCardInfo>,
    smsBulkProgress: SmsBulkProgress,
    isBusy: Boolean,
    onRefreshSims: () -> Unit,
    onCancelBulkSms: () -> Unit,
    onSendCombinedMessage: (
        recipients: List<Member>,
        targetType: String,
        deliveryMode: String,
        title: String,
        bodyTemplate: String,
        attachmentName: String,
        attachmentDataUri: String,
        selectedSim: SimCardInfo
    ) -> Unit,
    directThreads: List<DirectMessageThread> = emptyList(),
    activeChatMemberId: String = "",
    activeChatMessages: List<DirectChatMessage> = emptyList(),
    isSendingDirectChat: Boolean = false,
    totalUnreadDirectChats: Int = 0,
    initialChatMemberId: String? = null,
    onConsumeInitialChatMemberId: () -> Unit = {},
    onOpenDirectChat: (String) -> Unit = {},
    onCloseDirectChat: () -> Unit = {},
    onSendDirectChatMessage: (Member, String, () -> Unit) -> Unit = { _, _, _ -> },
    onStartOnlineCall: (Member, String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    val isOnline = DirectSmsEngine.isInternetConnected(context)

    LaunchedEffect(initialChatMemberId) {
        val target = initialChatMemberId?.trim().orEmpty()
        if (target.isNotBlank()) {
            selectedTab = 0
            onOpenDirectChat(target)
            onConsumeInitialChatMemberId()
        }
    }

    // Permission state for SIM mode when selected (auto-refreshes on ON_RESUME via SmsPermissionBannerSection)
    var hasSmsPermission by remember { mutableStateOf(DirectSmsEngine.hasSendSmsPermission(context)) }
    var smsPermissionTriggerNonce by remember { mutableIntStateOf(0) }

    // Composer states
    var deliveryMode by remember { mutableStateOf("INTERNET_ONLY") }
    var targetType by remember { mutableStateOf("INDIVIDUAL") }
    var selectedMemberIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedSimIndex by remember { mutableIntStateOf(0) }
    var messageTitle by remember { mutableStateOf("") }
    var messageBody by remember { mutableStateOf("") }
    var attachmentName by remember { mutableStateOf("") }
    var attachmentDataUri by remember { mutableStateOf("") }
    var attachmentLoading by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }

    // Dialog states
    var showMemberPicker by remember { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var detailCampaign by remember { mutableStateOf<SocietyMessage?>(null) }

    // History filters
    var historyQuery by remember { mutableStateOf("") }
    var historyModeFilter by remember { mutableStateOf("ALL") }

    val activeMembers = remember(members) {
        members.filter { it.status == "ACTIVE" }.sortedBy { it.name }
    }
    val activeTokenUids = remember(deviceTokens) {
        deviceTokens.filter { it.active && it.fcmToken.isNotBlank() }.map { it.userId }.toSet()
    }

    val resolvedRecipients = remember(targetType, selectedMemberIds, activeMembers, members) {
        when (targetType) {
            "ALL_ACTIVE" -> activeMembers
            else -> members.filter { it.id in selectedMemberIds }
        }
    }

    val selectedSim = availableSims.getOrElse(selectedSimIndex) {
        availableSims.firstOrNull() ?: SimCardInfo()
    }

    LaunchedEffect(availableSims) {
        if (selectedSimIndex >= availableSims.size) {
            selectedSimIndex = 0
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            attachmentLoading = true
            formError = null
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    SomitiNotificationHelper.encodeImageAttachment(context, uri)
                }
                attachmentLoading = false
                if (encoded != null) {
                    attachmentName = encoded.first
                    attachmentDataUri = encoded.second
                } else {
                    formError = "সংযুক্ত ছবিটি প্রক্রিয়াকরণ করা যায়নি। অনুগ্রহ করে ছোট ছবি নির্বাচন করুন।"
                }
            }
        }
    }

    val filteredCampaigns = remember(societyMessages, historyQuery, historyModeFilter) {
        val q = historyQuery.trim().lowercase()
        societyMessages.filter { msg ->
            val modeOk = historyModeFilter == "ALL" || msg.deliveryMode == historyModeFilter
            val queryOk = q.isBlank() ||
                msg.title.lowercase().contains(q) ||
                msg.body.lowercase().contains(q) ||
                msg.messageCode.lowercase().contains(q)
            modeOk && queryOk
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Executive Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(SomitiBlueDeep, SomitiBluePrimary)))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forum,
                            contentDescription = "ইন্টারনেট মেসেজিং",
                            tint = Color.White
                        )
                    }
                    Column {
                        Text(
                            text = "ইন্টারনেট মেসেজিং ও পুশ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "সক্রিয় FCM ডিভাইস: ${BengaliFormatters.formatCount(analytics.activeRegisteredDevices)}টি • মোট বার্তা: ${BengaliFormatters.formatCount(analytics.totalCampaigns)}টি",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isOnline) SomitiGreenPrimary.copy(alpha = 0.25f) else SomitiAmberPrimary.copy(alpha = 0.3f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isOnline) "অনলাইন" else "অফলাইন",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Module Tabs (0: সদস্য চ্যাট, 1: মেসেজ পাঠান, 2: ইতিহাস, 3: রিপোর্ট)
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                modifier = Modifier.testTag("internet_msg_tab_direct_chat"),
                text = {
                    val label = if (totalUnreadDirectChats > 0) {
                        "চ্যাট (${BengaliFormatters.formatCount(totalUnreadDirectChats)})"
                    } else {
                        "সদস্য চ্যাট"
                    }
                    Text(label, textAlign = TextAlign.Center, softWrap = true)
                },
                icon = { Icon(Icons.Rounded.Forum, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                modifier = Modifier.testTag("internet_msg_tab_compose"),
                text = { Text("পাঠান", textAlign = TextAlign.Center, softWrap = true) },
                icon = { Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                modifier = Modifier.testTag("internet_msg_tab_history"),
                text = { Text("ইতিহাস (${BengaliFormatters.formatCount(societyMessages.size)})", textAlign = TextAlign.Center, softWrap = true) },
                icon = { Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                modifier = Modifier.testTag("internet_msg_tab_reports"),
                text = { Text("রিপোর্ট", textAlign = TextAlign.Center, softWrap = true) },
                icon = { Icon(Icons.Rounded.Assessment, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
        }

        when (selectedTab) {
            // =================================================================
            // TAB 0: ADMIN <-> MEMBER TWO-WAY DIRECT CHAT INBOX
            // =================================================================
            0 -> AdminDirectChatInboxTab(
                members = members,
                threads = directThreads,
                activeChatMemberId = activeChatMemberId,
                activeChatMessages = activeChatMessages,
                isSending = isSendingDirectChat,
                onOpenThread = onOpenDirectChat,
                onCloseThread = onCloseDirectChat,
                onSendMessage = onSendDirectChatMessage,
                onStartOnlineCall = onStartOnlineCall
            )

            // =================================================================
            // TAB 1: COMPOSER (INTERNET_ONLY / SIM_SMS_ONLY / BOTH)
            // =================================================================
            1 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Active Bulk SIM Progress (if BOTH or SIM_SMS_ONLY running)
                if (smsBulkProgress.isRunning) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "সিম এসএমএস পাঠানো চলছে (${BengaliFormatters.formatCount(smsBulkProgress.processedCount)}/${BengaliFormatters.formatCount(smsBulkProgress.totalCount)})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    TextButton(onClick = onCancelBulkSms) {
                                        Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("বাতিল")
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = {
                                        if (smsBulkProgress.totalCount > 0) {
                                            smsBulkProgress.processedCount.toFloat() / smsBulkProgress.totalCount.toFloat()
                                        } else 0f
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "বর্তমান প্রাপক: ${smsBulkProgress.currentRecipientName}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }

                // 1. Delivery Method Selection Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeader(title = "১. বার্তা পাঠানোর মাধ্যম নির্বাচন করুন")
                            DeliveryModeOptionCard(
                                title = "শুধু ইন্টারনেট নোটিফিকেশন",
                                subtitle = "সদস্যদের অ্যাপ ইনবক্সে স্থায়ী সংরক্ষণ + ফোনে পুশ নোটিফিকেশন (বিনামূল্যে)",
                                icon = Icons.Rounded.NotificationsActive,
                                accentColor = SomitiBluePrimary,
                                selected = deliveryMode == "INTERNET_ONLY",
                                tag = "mode_internet_only",
                                onClick = { deliveryMode = "INTERNET_ONLY"; formError = null }
                            )
                            DeliveryModeOptionCard(
                                title = "শুধু সিম এসএমএস (SIM SMS)",
                                subtitle = "ফোনের ফিজিক্যাল SIM 1 / SIM 2 দিয়ে সরাসরি এসএমএস (অফলাইনেও কাজ করে)",
                                icon = Icons.Rounded.Sms,
                                accentColor = SomitiGreenPrimary,
                                selected = deliveryMode == "SIM_SMS_ONLY",
                                tag = "mode_sim_sms_only",
                                onClick = { deliveryMode = "SIM_SMS_ONLY"; formError = null }
                            )
                            DeliveryModeOptionCard(
                                title = "সিম এসএমএস + ইন্টারনেট উভয়",
                                subtitle = "স্বাধীনভাবে অ্যাপ ইনবক্স, পুশ নোটিফিকেশন এবং সিম এসএমএস উভয় মাধ্যমে পাঠান",
                                icon = Icons.Rounded.DoneAll,
                                accentColor = SomitiAmberPrimary,
                                selected = deliveryMode == "BOTH",
                                tag = "mode_both",
                                onClick = { deliveryMode = "BOTH"; formError = null }
                            )
                        }
                    }
                }

                // 2. Physical SIM Selector (Shown only when SIM_SMS_ONLY or BOTH)
                if (deliveryMode == "SIM_SMS_ONLY" || deliveryMode == "BOTH") {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.SimCard, contentDescription = null, tint = SomitiGreenPrimary)
                                        Text(
                                            text = "সিম কার্ড নির্বাচন (SIM 1 / SIM 2)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    IconButton(onClick = onRefreshSims) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "সিম রিফ্রেশ")
                                    }
                                }

                                SmsPermissionBannerSection(
                                    onPermissionsChanged = { sendGranted, _ ->
                                        hasSmsPermission = sendGranted
                                        onRefreshSims()
                                    },
                                    triggerRequestNonce = smsPermissionTriggerNonce
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    availableSims.forEachIndexed { idx, sim ->
                                        FilterChip(
                                            selected = selectedSimIndex == idx,
                                            onClick = { selectedSimIndex = idx },
                                            label = { Text(sim.displayName) },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Rounded.SimCard,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Recipient Selection Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeader(title = "২. প্রাপক নির্বাচন করুন")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = targetType == "INDIVIDUAL",
                                    onClick = {
                                        targetType = "INDIVIDUAL"
                                        if (selectedMemberIds.size > 1) {
                                            selectedMemberIds = selectedMemberIds.take(1).toSet()
                                        }
                                    },
                                    label = { Text("একক সদস্য") },
                                    leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    modifier = Modifier.testTag("target_individual_chip")
                                )
                                FilterChip(
                                    selected = targetType == "GROUP",
                                    onClick = { targetType = "GROUP" },
                                    label = { Text("একাধিক / গ্রুপ") },
                                    leadingIcon = { Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    modifier = Modifier.testTag("target_group_chip")
                                )
                                FilterChip(
                                    selected = targetType == "ALL_ACTIVE",
                                    onClick = { targetType = "ALL_ACTIVE" },
                                    label = { Text("সকল সক্রিয় সদস্য (${BengaliFormatters.formatCount(activeMembers.size)})") },
                                    leadingIcon = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    modifier = Modifier.testTag("target_all_active_chip")
                                )
                            }

                            if (targetType != "ALL_ACTIVE") {
                                OutlinedButton(
                                    onClick = { showMemberPicker = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("open_member_picker_btn"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Rounded.Group, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        if (selectedMemberIds.isEmpty()) "সদস্য তালিকা থেকে নির্বাচন করুন"
                                        else "নির্বাচিত সদস্য পরিবর্তন করুন (${BengaliFormatters.formatCount(selectedMemberIds.size)} জন)"
                                    )
                                }
                            }

                            // Selected recipients readiness summary
                            val fcmReadyCount = resolvedRecipients.count {
                                it.userId.isNotBlank() && it.userId in activeTokenUids
                            }
                            val validPhoneCount = resolvedRecipients.count {
                                SmsSegmentCalculator.isValidPhoneNumber(it.phone)
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "মোট নির্বাচিত প্রাপক: ${BengaliFormatters.formatCount(resolvedRecipients.size)} জন",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "• সক্রিয় পুশ ডিভাইস (FCM): ${BengaliFormatters.formatCount(fcmReadyCount)} জন  • বৈধ মোবাইল নম্বর: ${BengaliFormatters.formatCount(validPhoneCount)} জন",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (targetType != "ALL_ACTIVE" && resolvedRecipients.isNotEmpty()) {
                                        Spacer(Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            resolvedRecipients.take(12).forEach { m ->
                                                Surface(
                                                    shape = RoundedCornerShape(20.dp),
                                                    color = MaterialTheme.colorScheme.primaryContainer
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Text(
                                                            text = "${m.name} (${m.memberCode})",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                                        )
                                                        Icon(
                                                            imageVector = Icons.Rounded.Close,
                                                            contentDescription = "সরিয়ে ফেলুন",
                                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            modifier = Modifier
                                                                .size(16.dp)
                                                                .clickable {
                                                                    selectedMemberIds = selectedMemberIds - m.id
                                                                }
                                                        )
                                                    }
                                                }
                                            }
                                            if (resolvedRecipients.size > 12) {
                                                Text(
                                                    text = "+ আরও ${BengaliFormatters.formatCount(resolvedRecipients.size - 12)} জন",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.align(Alignment.CenterVertically)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Message Composer & Optional Attachment Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SectionHeader(title = "৩. বার্তা লিখুন")
                            OutlinedTextField(
                                value = messageTitle,
                                onValueChange = { messageTitle = it; formError = null },
                                label = { Text("বার্তার শিরোনাম *") },
                                placeholder = { Text("যেমন: মাসিক সঞ্চয় ও সভার জরুরি ঘোষণা") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("internet_msg_title_input")
                            )
                            OutlinedTextField(
                                value = messageBody,
                                onValueChange = { messageBody = it; formError = null },
                                label = { Text("বিস্তারিত বার্তা *") },
                                placeholder = { Text("প্রিয় {নাম}, আগামী শুক্রবার সমিতির মাসিক সভা অনুষ্ঠিত হবে...") },
                                minLines = 4,
                                maxLines = 8,
                                modifier = Modifier.fillMaxWidth().testTag("internet_msg_body_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "ব্যক্তিগতকরণ:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.clickable { messageBody += " {নাম}" }
                                ) {
                                    Text(
                                        text = "+ {নাম}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.clickable { messageBody += " {আইডি}" }
                                ) {
                                    Text(
                                        text = "+ {আইডি}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            // Optional Photo Attachment (Zero-Permission Android Photo Picker)
                            if (deliveryMode != "SIM_SMS_ONLY") {
                                HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "ঐচ্ছিক সংযুক্তি (ছবি / নোটিশ)",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "ইন-অ্যাপ ইনবক্সে সদস্যরা সংযুক্ত ছবিটি দেখতে পারবেন",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        enabled = !attachmentLoading,
                                        modifier = Modifier.testTag("pick_message_attachment_btn")
                                    ) {
                                        Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (attachmentLoading) "লোড হচ্ছে..." else "ছবি যুক্ত করুন")
                                    }
                                }

                                if (attachmentDataUri.isNotBlank()) {
                                    val previewBitmap = remember(attachmentDataUri) {
                                        SomitiNotificationHelper.decodeAttachmentBitmap(attachmentDataUri)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            if (previewBitmap != null) {
                                                Image(
                                                    bitmap = previewBitmap.asImageBitmap(),
                                                    contentDescription = "সংযুক্ত ছবির প্রিভিউ",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(52.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = attachmentName.ifBlank { "সংযুক্ত ছবি" },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    softWrap = true
                                                )
                                                Text(
                                                    text = "সংযুক্তি প্রস্তুত আছে",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SomitiGreenPrimary
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    attachmentName = ""
                                                    attachmentDataUri = ""
                                                }
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = "সংযুক্তি সরান")
                                            }
                                        }
                                    }
                                }
                            }

                            if (formError != null) {
                                Text(
                                    text = formError!!,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            Button(
                                onClick = {
                                    when {
                                        resolvedRecipients.isEmpty() -> formError = "অনুগ্রহ করে কমপক্ষে একজন প্রাপক নির্বাচন করুন।"
                                        messageTitle.trim().length < 2 -> formError = "বার্তার একটি সংক্ষিপ্ত শিরোনাম লিখুন।"
                                        messageBody.trim().length < 2 -> formError = "বিস্তারিত বার্তা লিখুন।"
                                        (deliveryMode != "SIM_SMS_ONLY") && !DirectSmsEngine.isInternetConnected(context) ->
                                            formError = "ইন্টারনেট মেসেজ পাঠাতে ওয়াই-ফাই বা মোবাইল ডেটা চালু থাকা প্রয়োজন।"
                                        (deliveryMode != "INTERNET_ONLY") && !hasSmsPermission -> {
                                            formError = "সিম এসএমএস পাঠাতে প্রথমে SEND_SMS অনুমতি প্রদান করুন।"
                                            smsPermissionTriggerNonce += 1
                                        }
                                        else -> {
                                            formError = null
                                            showConfirmDialog = true
                                        }
                                    }
                                },
                                enabled = !isBusy && !smsBulkProgress.isRunning,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("send_combined_message_btn"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = when (deliveryMode) {
                                        "INTERNET_ONLY" -> "ইন্টারনেট মেসেজ ও পুশ পাঠান"
                                        "SIM_SMS_ONLY" -> "সিম এসএমএস পাঠান"
                                        else -> "ইন্টারনেট + সিম এসএমএস পাঠান"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }

            // =================================================================
            // TAB 2: MESSAGE HISTORY & PER-RECIPIENT DELIVERY BREAKDOWN
            // =================================================================
            2 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SomitiSearchField(
                        query = historyQuery,
                        onQueryChange = { historyQuery = it },
                        placeholder = "শিরোনাম, বার্তা বা কোড দিয়ে খুঁজুন...",
                        tag = "internet_msg_history_search"
                    )
                }
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val filters = listOf(
                            "ALL" to "সব (${BengaliFormatters.formatCount(societyMessages.size)})",
                            "INTERNET_ONLY" to "শুধু ইন্টারনেট",
                            "SIM_SMS_ONLY" to "শুধু সিম",
                            "BOTH" to "উভয় মাধ্যম"
                        )
                        filters.forEach { (key, label) ->
                            FilterChip(
                                selected = historyModeFilter == key,
                                onClick = { historyModeFilter = key },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                if (filteredCampaigns.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.History,
                            title = "কোনো প্রেরিত মেসেজ পাওয়া যায়নি",
                            subtitle = "সদস্যদের পাঠানো ইন্টারনেট মেসেজ ও পুশ নোটিফিকেশনের সম্পূর্ণ ইতিহাস এখানে সংরক্ষিত থাকবে।"
                        )
                    }
                } else {
                    items(filteredCampaigns, key = { it.id.ifBlank { it.messageCode } }) { campaign ->
                        val campaignInbox = remember(inboxNotifications, campaign.messageCode) {
                            inboxNotifications.filter { it.messageId == campaign.messageCode }
                        }
                        val campaignStatuses = remember(deliveryStatuses, campaign.messageCode) {
                            deliveryStatuses.filter { it.messageId == campaign.messageCode }
                        }
                        val readCount = campaignInbox.count { it.read }
                        val unreadCount = campaignInbox.count { !it.read }
                        val pushDisplayed = campaignStatuses.count { it.channel == "FCM_PUSH" && it.status == "PUSH_DISPLAYED" }
                        val simSent = campaignStatuses.count { it.channel == "SIM_SMS" && it.status in listOf("SENT_TO_NETWORK", "DELIVERED") }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { detailCampaign = campaign }
                                .testTag("campaign_card_${campaign.messageCode}"),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = campaign.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f),
                                        softWrap = true
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    StatusPill(
                                        text = BengaliFormatters.deliveryModeLabel(campaign.deliveryMode),
                                        statusKey = campaign.deliveryMode
                                    )
                                }
                                ExpandableDetailText(
                                    text = campaign.body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    collapsedLines = 3
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${campaign.messageCode} • ${BengaliFormatters.targetTypeLabel(campaign.targetType)} (${BengaliFormatters.formatCount(campaign.recipientCount)} জন)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = BengaliFormatters.formatIsoDateTimeBn(campaign.sentDateTime),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = buildString {
                                            if (campaign.deliveryMode != "SIM_SMS_ONLY") {
                                                append("পঠিত: ${BengaliFormatters.formatCount(readCount)} • অপঠিত: ${BengaliFormatters.formatCount(unreadCount)}")
                                                if (pushDisplayed > 0) append(" • পুশ: ${BengaliFormatters.formatCount(pushDisplayed)}")
                                            }
                                            if (campaign.deliveryMode != "INTERNET_ONLY") {
                                                if (isNotEmpty()) append(" • ")
                                                append("সিম প্রেরিত: ${BengaliFormatters.formatCount(simSent)}")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "স্ট্যাটাস দেখুন →",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }

            // =================================================================
            // TAB 3: DELIVERY REPORTS & REGISTERED FCM DEVICES
            // =================================================================
            3 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { SectionHeader(title = "লাইভ মেসেজিং ও ডেলিভারি রিপোর্ট") }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard(
                            title = "মোট ক্যাম্পেইন",
                            value = "${BengaliFormatters.formatCount(analytics.totalCampaigns)}টি",
                            subtitle = "ইনবক্স এন্ট্রি: ${BengaliFormatters.formatCount(analytics.totalInboxDeliveries)}",
                            icon = Icons.Rounded.Forum,
                            accentColor = SomitiBluePrimary,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "সক্রিয় FCM ডিভাইস",
                            value = "${BengaliFormatters.formatCount(analytics.activeRegisteredDevices)}টি",
                            subtitle = "পুশ গ্রহণে প্রস্তুত",
                            icon = Icons.Rounded.Devices,
                            accentColor = SomitiGreenPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard(
                            title = "পঠিত মেসেজ",
                            value = "${BengaliFormatters.formatCount(analytics.readCount)}টি",
                            subtitle = "সদস্যরা পড়েছেন",
                            icon = Icons.Rounded.MarkEmailRead,
                            accentColor = SomitiGreenPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "অপঠিত মেসেজ",
                            value = "${BengaliFormatters.formatCount(analytics.unreadCount)}টি",
                            subtitle = "ইনবক্সে অপেক্ষমাণ",
                            icon = Icons.Rounded.MarkEmailUnread,
                            accentColor = SomitiAmberPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard(
                            title = "পুশ প্রদর্শিত / কিউড",
                            value = "${BengaliFormatters.formatCount(analytics.pushDisplayedCount)} / ${BengaliFormatters.formatCount(analytics.pushAcceptedOrQueued)}",
                            subtitle = "প্রদর্শিত / পুশ অনুরোধ",
                            icon = Icons.Rounded.NotificationsActive,
                            accentColor = SomitiBlueBright,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "পুশ ব্যর্থ / টোকেন নেই",
                            value = "${BengaliFormatters.formatCount(analytics.pushFailedOrNoToken)}টি",
                            subtitle = "অ্যাপ লগইন/অনুমতি নেই",
                            icon = Icons.Rounded.ErrorOutline,
                            accentColor = SomitiRedError,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard(
                            title = "সিম এসএমএস প্রেরিত",
                            value = "${BengaliFormatters.formatCount(analytics.simDispatchedCount)}টি",
                            subtitle = "স্বাধীন সিম চ্যানেল",
                            icon = Icons.Rounded.Sms,
                            accentColor = SomitiGreenPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "সিম ব্যর্থ / নম্বর নেই",
                            value = "${BengaliFormatters.formatCount(analytics.simFailedCount)}টি",
                            subtitle = "পুনরায় যাচাইযোগ্য",
                            icon = Icons.Rounded.SimCard,
                            accentColor = SomitiRedError,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Spacer(Modifier.height(4.dp))
                    SectionHeader(title = "নিবন্ধিত পুশ ডিভাইস তালিকা (${BengaliFormatters.formatCount(deviceTokens.size)})")
                }

                if (deviceTokens.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.PhoneAndroid,
                            title = "কোনো নিবন্ধিত ডিভাইস পাওয়া যায়নি",
                            subtitle = "সদস্যরা অ্যাপে লগইন করলেই তাদের ডিভাইসের FCM পুশ টোকেন এখানে স্বয়ংক্রিয়ভাবে যুক্ত হবে।"
                        )
                    }
                } else {
                    items(deviceTokens, key = { it.id.ifBlank { it.fcmToken } }) { token ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PhoneAndroid,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "${token.userName} ${if (token.memberCode.isNotBlank()) "(${token.memberCode})" else ""}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${token.deviceModel.ifBlank { "Android ডিভাইস" }} • ${token.userRole}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "আপডেট: ${BengaliFormatters.formatIsoDateTimeBn(token.lastRefreshedDateTime)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                StatusPill(
                                    text = if (token.notificationsEnabled && token.active) "পুশ সক্রিয়" else "পুশ বন্ধ",
                                    statusKey = if (token.notificationsEnabled && token.active) "ACTIVE" else "FAILED"
                                )
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    // =========================================================================
    // MEMBER PICKER DIALOG (Single or Multi-Select)
    // =========================================================================
    if (showMemberPicker) {
        MemberSelectionDialog(
            members = members,
            activeTokenUids = activeTokenUids,
            isSingleSelect = targetType == "INDIVIDUAL",
            initialSelectedIds = selectedMemberIds,
            onDismiss = { showMemberPicker = false },
            onConfirm = { newIds ->
                selectedMemberIds = newIds
                showMemberPicker = false
            }
        )
    }

    // =========================================================================
    // SEND CONFIRMATION DIALOG
    // =========================================================================
    if (showConfirmDialog) {
        val fcmReady = resolvedRecipients.count { it.userId.isNotBlank() && it.userId in activeTokenUids }
        val phoneReady = resolvedRecipients.count { SmsSegmentCalculator.isValidPhoneNumber(it.phone) }
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text("মেসেজ পাঠানোর নিশ্চিতকরণ", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "শিরোনাম: ${messageTitle.trim()}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text("মাধ্যম: ${BengaliFormatters.deliveryModeLabel(deliveryMode)}")
                    Text("মোট প্রাপক: ${BengaliFormatters.formatCount(resolvedRecipients.size)} জন (${BengaliFormatters.targetTypeLabel(targetType)})")
                    if (deliveryMode != "SIM_SMS_ONLY") {
                        Text(
                            text = "• ইনবক্স সংরক্ষণ: ${BengaliFormatters.formatCount(resolvedRecipients.size)} জন\n• নিবন্ধিত FCM ডিভাইস: ${BengaliFormatters.formatCount(fcmReady)} জন",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (deliveryMode != "INTERNET_ONLY") {
                        Text(
                            text = "• সিম কার্ড: ${selectedSim.displayName}\n• বৈধ মোবাইল নম্বর: ${BengaliFormatters.formatCount(phoneReady)} জন (সিমের SMS ব্যালেন্স প্রযোজ্য)",
                            style = MaterialTheme.typography.bodySmall,
                            color = SomitiGreenPrimary
                        )
                    }
                    if (attachmentName.isNotBlank() && deliveryMode != "SIM_SMS_ONLY") {
                        Text(
                            text = "• সংযুক্তি: $attachmentName",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        onSendCombinedMessage(
                            resolvedRecipients,
                            targetType,
                            deliveryMode,
                            messageTitle.trim(),
                            messageBody.trim(),
                            if (deliveryMode == "SIM_SMS_ONLY") "" else attachmentName,
                            if (deliveryMode == "SIM_SMS_ONLY") "" else attachmentDataUri,
                            selectedSim
                        )
                        messageTitle = ""
                        messageBody = ""
                        attachmentName = ""
                        attachmentDataUri = ""
                    },
                    modifier = Modifier.testTag("confirm_send_combined_msg_btn")
                ) {
                    Text("নিশ্চিত করে পাঠান")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("বাতিল")
                }
            }
        )
    }

    // =========================================================================
    // CAMPAIGN PER-RECIPIENT DELIVERY BREAKDOWN DIALOG
    // =========================================================================
    detailCampaign?.let { campaign ->
        val campaignDeliveries = remember(deliveryStatuses, campaign.messageCode) {
            deliveryStatuses.filter { it.messageId == campaign.messageCode }
        }
        val groupedByRecipient = remember(campaignDeliveries) {
            campaignDeliveries.groupBy { it.recipientUserId.ifBlank { it.recipientMemberId } }
        }

        AlertDialog(
            onDismissRequest = { detailCampaign = null },
            title = {
                Column {
                    Text(campaign.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${campaign.messageCode} • ${BengaliFormatters.deliveryModeLabel(campaign.deliveryMode)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = campaign.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider()
                    Text(
                        text = "প্রাপকভিত্তিক স্বাধীন চ্যানেল স্ট্যাটাস (${BengaliFormatters.formatCount(groupedByRecipient.size)} জন)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (groupedByRecipient.isEmpty()) {
                        Text(
                            text = "ডেলিভারি স্ট্যাটাস লোড হচ্ছে বা এখনও তৈরি হয়নি।",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        groupedByRecipient.values.forEach { rows ->
                            val first = rows.first()
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FullPersonNameText(
                                        name = "${first.recipientName} ${if (first.recipientMemberCode.isNotBlank()) "(${first.recipientMemberCode})" else ""}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    rows.sortedBy { it.channel }.forEach { row ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = BengaliFormatters.deliveryChannelLabel(row.channel),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                if (row.detailMessage.isNotBlank()) {
                                                    Text(
                                                        text = row.detailMessage,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        softWrap = true
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            StatusPill(
                                                text = BengaliFormatters.deliveryStatusLabel(row.status),
                                                statusKey = row.status
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detailCampaign = null }) {
                    Text("বন্ধ করুন")
                }
            }
        )
    }
}

@Composable
private fun DeliveryModeOptionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val bgColor = if (selected) accentColor.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    val borderColor = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(width = if (selected) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accentColor.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accentColor)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "নির্বাচিত",
                tint = accentColor
            )
        }
    }
}

@Composable
private fun MemberSelectionDialog(
    members: List<Member>,
    activeTokenUids: Set<String>,
    isSingleSelect: Boolean,
    initialSelectedIds: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var workingSelection by remember { mutableStateOf(initialSelectedIds) }

    val filtered = remember(members, search) {
        val q = search.trim().lowercase()
        members.filter { m ->
            q.isBlank() ||
                m.name.lowercase().contains(q) ||
                m.memberCode.lowercase().contains(q) ||
                m.phone.lowercase().contains(q)
        }.sortedBy { it.name }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isSingleSelect) "একজন সদস্য নির্বাচন করুন" else "একাধিক সদস্য নির্বাচন করুন",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SomitiSearchField(
                    query = search,
                    onQueryChange = { search = it },
                    placeholder = "নাম, আইডি বা ফোন দিয়ে খুঁজুন...",
                    tag = "member_picker_search"
                )
                if (!isSingleSelect) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = {
                            workingSelection = filtered.filter { it.status == "ACTIVE" }.map { it.id }.toSet()
                        }) {
                            Text("সকল সক্রিয় নির্বাচন")
                        }
                        TextButton(onClick = { workingSelection = emptySet() }) {
                            Text("সব মুছুন")
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.id }) { m ->
                        val isChecked = m.id in workingSelection
                        val hasFcm = m.userId.isNotBlank() && m.userId in activeTokenUids
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isChecked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    workingSelection = if (isSingleSelect) {
                                        setOf(m.id)
                                    } else {
                                        if (isChecked) workingSelection - m.id else workingSelection + m.id
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        workingSelection = if (isSingleSelect) {
                                            if (checked) setOf(m.id) else emptySet()
                                        } else {
                                            if (checked) workingSelection + m.id else workingSelection - m.id
                                        }
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${m.name} (${m.memberCode})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${m.phone.ifBlank { "নম্বর নেই" }} • ${if (hasFcm) "পুশ সক্রিয়" else "ইনবক্স প্রস্তুত"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hasFcm) SomitiGreenPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(workingSelection) },
                modifier = Modifier.testTag("confirm_member_picker_btn")
            ) {
                Text("নির্বাচন নিশ্চিত (${BengaliFormatters.formatCount(workingSelection.size)})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল")
            }
        }
    )
}
