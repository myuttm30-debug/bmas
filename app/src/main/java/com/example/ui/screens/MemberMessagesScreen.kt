package com.example.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.dp
import com.example.data.DirectChatMessage
import com.example.data.Member
import com.example.data.SocietySettings
import com.example.data.UserInboxNotification
import com.example.messaging.SomitiNotificationHelper
import com.example.ui.components.DialConfirmationDialog
import com.example.ui.components.DirectChatConversationView
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpandableDetailText
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.StatusPill
import com.example.ui.components.launchPhoneDialer
import com.example.ui.components.rememberCallPermissionRequester
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.util.BengaliFormatters

@Composable
fun MemberMessagesScreen(
    inboxNotifications: List<UserInboxNotification>,
    fcmTokenRegistered: Boolean,
    initialOpenNotificationId: String? = null,
    onConsumeInitialNotification: () -> Unit = {},
    onMarkAsRead: (UserInboxNotification) -> Unit,
    onMarkAllRead: () -> Unit,
    onRefreshFcmRegistration: () -> Unit,
    settings: SocietySettings = SocietySettings(),
    currentMember: Member? = null,
    directChatMessages: List<DirectChatMessage> = emptyList(),
    isSendingDirectChat: Boolean = false,
    unreadDirectChatCount: Int = 0,
    initialTab: Int? = null,
    onConsumeInitialTab: () -> Unit = {},
    onEnsureDirectChatOpen: (String) -> Unit = {},
    onCloseDirectChat: () -> Unit = {},
    onSendDirectChatMessage: (Member, String, () -> Unit) -> Unit = { _, _, _ -> },
    onStartOnlineCall: (Member?, String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val requestMemberCallPerms = rememberCallPermissionRequester { callType ->
        onStartOnlineCall(currentMember, callType)
    }
    var selectedTab by remember { mutableIntStateOf(initialTab?.coerceIn(0, 1) ?: 0) }
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("ALL") } // ALL, UNREAD, READ
    var openedNotificationId by remember { mutableStateOf<String?>(null) }
    var showCallAdminDialog by remember { mutableStateOf(false) }
    var hasNotifPermission by remember {
        mutableStateOf(SomitiNotificationHelper.hasNotificationPermission(context))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        hasNotifPermission = SomitiNotificationHelper.hasNotificationPermission(context)
        onRefreshFcmRegistration()
    }

    LaunchedEffect(initialTab) {
        if (initialTab != null) {
            selectedTab = initialTab.coerceIn(0, 1)
            onConsumeInitialTab()
        }
    }

    // Deep-link from tapping a push notification directly into the exact message
    LaunchedEffect(initialOpenNotificationId, inboxNotifications) {
        if (!initialOpenNotificationId.isNullOrBlank() && inboxNotifications.isNotEmpty()) {
            val match = inboxNotifications.firstOrNull {
                it.notificationCode == initialOpenNotificationId ||
                    it.id == initialOpenNotificationId ||
                    it.messageId == initialOpenNotificationId
            }
            if (match != null) {
                selectedTab = 1
                openedNotificationId = match.id.ifBlank { match.notificationCode }
                if (!match.read) {
                    onMarkAsRead(match)
                }
                onConsumeInitialNotification()
            }
        }
    }

    val openedMessage = remember(openedNotificationId, inboxNotifications) {
        if (openedNotificationId == null) null
        else inboxNotifications.firstOrNull {
            it.id == openedNotificationId || it.notificationCode == openedNotificationId
        }
    }

    val targetMemberId = currentMember?.id.orEmpty()
    LaunchedEffect(selectedTab, targetMemberId, openedMessage) {
        if (selectedTab == 0 && openedMessage == null && targetMemberId.isNotBlank()) {
            onEnsureDirectChatOpen(targetMemberId)
        } else {
            onCloseDirectChat()
        }
    }

    DisposableEffect(Unit) {
        onDispose { onCloseDirectChat() }
    }

    BackHandler(enabled = openedMessage != null) {
        openedNotificationId = null
    }

    if (openedMessage != null) {
        MemberMessageDetailView(
            message = openedMessage,
            onBack = { openedNotificationId = null }
        )
        return
    }

    val unreadCount = remember(inboxNotifications) { inboxNotifications.count { !it.read } }
    val filteredMessages = remember(inboxNotifications, searchQuery, filterMode) {
        val q = searchQuery.trim().lowercase()
        inboxNotifications.filter { msg ->
            val filterOk = when (filterMode) {
                "UNREAD" -> !msg.read
                "READ" -> msg.read
                else -> true
            }
            val queryOk = q.isBlank() ||
                msg.title.lowercase().contains(q) ||
                msg.body.lowercase().contains(q) ||
                msg.senderName.lowercase().contains(q)
            filterOk && queryOk
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                modifier = Modifier.testTag("member_tab_direct_chat"),
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubbleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("এডমিন চ্যাট", fontWeight = FontWeight.SemiBold)
                        if (unreadDirectChatCount > 0) {
                            Badge(containerColor = SomitiBluePrimary, contentColor = Color.White) {
                                Text(BengaliFormatters.formatCount(unreadDirectChatCount))
                            }
                        }
                    }
                }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                modifier = Modifier.testTag("member_tab_inbox_notices"),
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mail,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("ইনবক্স নোটিশ", fontWeight = FontWeight.SemiBold)
                        if (unreadCount > 0) {
                            Badge(containerColor = SomitiAmberPrimary, contentColor = Color.White) {
                                Text(BengaliFormatters.formatCount(unreadCount))
                            }
                        }
                    }
                }
            )
        }

        if (selectedTab == 0 && currentMember != null) {
            DirectChatConversationView(
                viewerRole = "MEMBER",
                partnerTitle = settings.societyNameBn.ifBlank { "সমিতি এডমিন" },
                partnerSubtitle = settings.adminContactHoursNote.ifBlank { "সরাসরি এডমিন সহায়তা" },
                partnerPhone = settings.contactPhone,
                canCallPartner = settings.memberCallEnabled,
                canSendMessage = settings.memberDirectChatEnabled,
                disabledNotice = "এডমিন বর্তমানে সরাসরি মেসেজ পাঠানো সাময়িকভাবে বন্ধ রেখেছেন।",
                messages = directChatMessages,
                isSending = isSendingDirectChat,
                onBack = null,
                onRequestCall = { showCallAdminDialog = true },
                onSendMessage = { txt, onDone ->
                    onSendDirectChatMessage(currentMember, txt, onDone)
                },
                modifier = Modifier.weight(1f),
                onRequestOnlineAudioCall = if (settings.onlineCallEnabled) {
                    { requestMemberCallPerms("AUDIO") }
                } else null,
                onRequestOnlineVideoCall = if (settings.onlineCallEnabled) {
                    { requestMemberCallPerms("VIDEO") }
                } else null
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
        // Header Summary Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(SomitiBlueDeep, SomitiBluePrimary)))
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "আমার মেসেজ ইনবক্স",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "মোট বার্তা: ${BengaliFormatters.formatCount(inboxNotifications.size)}টি • অপঠিত: ${BengaliFormatters.formatCount(unreadCount)}টি",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (fcmTokenRegistered && hasNotifPermission) {
                                SomitiGreenPrimary.copy(alpha = 0.28f)
                            } else {
                                SomitiAmberPrimary.copy(alpha = 0.32f)
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (fcmTokenRegistered && hasNotifPermission) {
                                        Icons.Rounded.NotificationsActive
                                    } else {
                                        Icons.Rounded.NotificationsOff
                                    },
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (fcmTokenRegistered && hasNotifPermission) "পুশ সক্রিয়" else "পুশ অনুমতি",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // Android 13+ POST_NOTIFICATIONS Permission Prompt Card
        if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "পুশ নোটিফিকেশন চালু করুন",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "অ্যাপ বন্ধ থাকলেও সমিতির নতুন মেসেজের নোটিফিকেশন পেতে অনুমতি দিন।",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            },
                            modifier = Modifier.testTag("member_enable_push_btn")
                        ) {
                            Text("চালু করুন")
                        }
                    }
                }
            }
        }

        // Persistent History & Offline Auto-Sync Notice
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "আপনার সকল ব্যক্তিগত ও সমিতির মেসেজ এখানে স্থায়ীভাবে সংরক্ষিত থাকে। অফলাইনে পাঠানো বার্তা ইন্টারনেটে যুক্ত হলেই স্বয়ংক্রিয়ভাবে সিঙ্ক হবে।",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Search
        item {
            SomitiSearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "শিরোনাম বা বার্তা খুঁজুন...",
                tag = "member_inbox_search"
            )
        }

        // Filters & Mark All Read
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filterMode == "ALL",
                        onClick = { filterMode = "ALL" },
                        label = { Text("সব (${BengaliFormatters.formatCount(inboxNotifications.size)})") },
                        modifier = Modifier.testTag("inbox_filter_all")
                    )
                    FilterChip(
                        selected = filterMode == "UNREAD",
                        onClick = { filterMode = "UNREAD" },
                        label = { Text("অপঠিত (${BengaliFormatters.formatCount(unreadCount)})") },
                        modifier = Modifier.testTag("inbox_filter_unread")
                    )
                    FilterChip(
                        selected = filterMode == "READ",
                        onClick = { filterMode = "READ" },
                        label = { Text("পঠিত") },
                        modifier = Modifier.testTag("inbox_filter_read")
                    )
                }
                if (unreadCount > 0) {
                    TextButton(
                        onClick = onMarkAllRead,
                        modifier = Modifier.testTag("mark_all_inbox_read_btn")
                    ) {
                        Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("সব পঠিত", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Message Cards
        if (filteredMessages.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Mail,
                    title = "কোনো মেসেজ পাওয়া যায়নি",
                    subtitle = if (filterMode == "UNREAD") {
                        "আপনার কোনো অপঠিত মেসেজ নেই।"
                    } else {
                        "সমিতির পক্ষ থেকে নতুন কোনো ইন্টারনেট মেসেজ বা নোটিশ এলে এখানে দেখতে পাবেন।"
                    }
                )
            }
        } else {
            items(filteredMessages, key = { it.id.ifBlank { it.notificationCode } }) { msg ->
                val isUnread = !msg.read
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            openedNotificationId = msg.id.ifBlank { msg.notificationCode }
                            if (isUnread) onMarkAsRead(msg)
                        }
                        .testTag("member_inbox_card_${msg.notificationCode}"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isUnread) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = if (isUnread) 3.dp else 1.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                if (isUnread) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(SomitiBluePrimary)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.MarkEmailRead,
                                        contentDescription = null,
                                        tint = SomitiGreenPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = msg.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isUnread) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    softWrap = true
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            StatusPill(
                                text = if (isUnread) "অপঠিত" else "পঠিত",
                                statusKey = if (isUnread) "UNREAD" else "READ"
                            )
                        }

                        ExpandableDetailText(
                            text = msg.preview.ifBlank { msg.body },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            collapsedLines = 3
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = msg.senderName.ifBlank { "সমিতি এডমিন" },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (msg.attachmentDataUri.isNotBlank()) {
                                    Icon(
                                        imageVector = Icons.Rounded.AttachFile,
                                        contentDescription = "সংযুক্তি আছে",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Text(
                                text = BengaliFormatters.formatIsoDateTimeBn(msg.sentDateTime),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
        }
    }

    if (showCallAdminDialog) {
        DialConfirmationDialog(
            recipientName = settings.societyNameBn.ifBlank { "সমিতি এডমিন" },
            recipientRoleLabel = "সমিতি হেল্পলাইন",
            phoneNumber = settings.contactPhone,
            extraNote = settings.adminContactHoursNote,
            onDismiss = { showCallAdminDialog = false },
            onConfirmCall = { sanitized ->
                showCallAdminDialog = false
                launchPhoneDialer(context, sanitized) { err ->
                    Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

@Composable
private fun MemberMessageDetailView(
    message: UserInboxNotification,
    onBack: () -> Unit
) {
    val attachmentBitmap = remember(message.attachmentDataUri) {
        if (message.attachmentDataUri.isNotBlank()) {
            SomitiNotificationHelper.decodeAttachmentBitmap(message.attachmentDataUri)
        } else {
            null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onBack,
                modifier = Modifier.testTag("message_detail_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "ইনবক্সে ফিরুন")
                Spacer(Modifier.width(6.dp))
                Text("ইনবক্সে ফিরুন")
            }
            StatusPill(
                text = if (message.read) "পঠিত" else "অপঠিত",
                statusKey = if (message.read) "READ" else "UNREAD"
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = message.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "প্রেরক: ${message.senderName.ifBlank { "সুপার এডমিন" }}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "প্রেরণের সময়: ${BengaliFormatters.formatIsoDateTimeBn(message.sentDateTime)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "ধরন: ${BengaliFormatters.targetTypeLabel(message.targetType)} • ${BengaliFormatters.deliveryModeLabel(message.deliveryMode)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    text = message.body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (attachmentBitmap != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "সংযুক্ত ছবি: ${message.attachmentName.ifBlank { "সংযুক্তি" }}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Image(
                        bitmap = attachmentBitmap.asImageBitmap(),
                        contentDescription = message.attachmentName.ifBlank { "সংযুক্ত ছবি" },
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                    )
                }

                if (message.read && message.readAtDateTime.isNotBlank()) {
                    HorizontalDivider()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MarkEmailRead,
                            contentDescription = null,
                            tint = SomitiGreenPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "পঠিত হয়েছে: ${BengaliFormatters.formatIsoDateTimeBn(message.readAtDateTime)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SomitiGreenPrimary
                        )
                    }
                }
            }
        }
    }
}
