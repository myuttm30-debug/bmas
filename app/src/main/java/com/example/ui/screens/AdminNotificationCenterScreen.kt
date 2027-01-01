package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AdminAlertChannel
import com.example.data.AdminAlertStatus
import com.example.data.AdminNotificationRecord
import com.example.data.AdminTransactionAlertRecord
import com.example.sms.AdminAlertLogStore
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters

@Composable
fun AdminNotificationCenterScreen(
    notifications: List<AdminNotificationRecord>,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onDelete: (String) -> Unit,
    onOpenTarget: (targetType: String, targetId: String, notificationId: String) -> Unit,
    transactionAlerts: List<AdminTransactionAlertRecord> = emptyList(),
    isOnline: Boolean = true,
    onSyncPendingAlerts: () -> Unit = {},
    onRetryTransactionAlert: (AdminTransactionAlertRecord) -> Unit = {},
    onDeleteTransactionAlert: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableStateOf(0) } // 0 = History, 1 = Pending, 2 = Failed
    var readFilter by remember { mutableStateOf("ALL") } // ALL | UNREAD | READ
    var categoryFilter by remember { mutableStateOf("ALL") }

    val historyAlerts = remember(transactionAlerts) { transactionAlerts.filter { it.isHistorySentBucket() } }
    val pendingAlerts = remember(transactionAlerts) { transactionAlerts.filter { it.isPendingBucket() } }
    val failedAlerts = remember(transactionAlerts) { transactionAlerts.filter { it.isFailedBucket() } }

    val unreadCount = remember(notifications) { notifications.count { !it.read } }
    val filteredNotifications = remember(notifications, readFilter, categoryFilter) {
        notifications.filter { n ->
            val readOk = when (readFilter) {
                "UNREAD" -> !n.read
                "READ" -> n.read
                else -> true
            }
            val catOk = categoryFilter == "ALL" || n.category == categoryFilter
            readOk && catOk
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "অ্যাডমিন পুশ ও SMS নোটিফিকেশন সেন্টার",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "অপঠিত: ${BengaliFormatters.formatCount(unreadCount)} • পেন্ডিং: ${BengaliFormatters.formatCount(pendingAlerts.size)} • ব্যর্থ: ${BengaliFormatters.formatCount(failedAlerts.size)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (unreadCount > 0 && selectedSection == 0) {
                        Button(
                            onClick = onMarkAllRead,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("mark_all_admin_notifs_read")
                        ) {
                            Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("সব পঠিত")
                        }
                    }
                }
            }
        }

        // History / Pending / Failed Tabs (Requirement E)
        item {
            TabRow(
                selectedTabIndex = selectedSection,
                containerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = selectedSection == 0,
                    onClick = { selectedSection = 0 },
                    text = {
                        Text(
                            "ইতিহাস (${BengaliFormatters.formatCount(historyAlerts.size + notifications.size)})",
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.testTag("admin_alert_tab_history")
                )
                Tab(
                    selected = selectedSection == 1,
                    onClick = { selectedSection = 1 },
                    text = {
                        Text(
                            "পেন্ডিং (${BengaliFormatters.formatCount(pendingAlerts.size)})",
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.testTag("admin_alert_tab_pending")
                )
                Tab(
                    selected = selectedSection == 2,
                    onClick = { selectedSection = 2 },
                    text = {
                        Text(
                            "ব্যর্থ (${BengaliFormatters.formatCount(failedAlerts.size)})",
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.testTag("admin_alert_tab_failed")
                )
            }
        }

        when (selectedSection) {
            // TAB 0: History (Transaction Dispatch History + Real-Time FCM Notifications)
            0 -> {
                if (historyAlerts.isNotEmpty()) {
                    item {
                        Text(
                            text = "লেনদেন অ্যালার্ট ইতিহাস (${BengaliFormatters.formatCount(historyAlerts.size)}টি)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    items(historyAlerts, key = { "tx_hist_${it.transactionId.ifBlank { it.alertId }}" }) { alert ->
                        TransactionAlertLogCard(
                            alert = alert,
                            showRetry = false,
                            onRetry = {},
                            onDelete = { onDeleteTransactionAlert(alert.alertId.ifBlank { alert.transactionId }) }
                        )
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "রিয়েল-টাইম সার্ভার পুশ নোটিফিকেশন",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("ALL" to "সব", "UNREAD" to "অপঠিত ($unreadCount)", "READ" to "পঠিত").forEach { (k, l) ->
                                FilterChip(selected = readFilter == k, onClick = { readFilter = k }, label = { Text(l) })
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val cats = listOf(
                                "ALL" to "সব ইভেন্ট",
                                "SAVINGS_DEPOSIT" to "সঞ্চয় জমা",
                                "SAVINGS_WITHDRAWAL" to "সঞ্চয় উত্তোলন",
                                "DIRECT_MESSAGE" to "সদস্য চ্যাট",
                                "MISSED_CALL" to "মিসড অনলাইন কল",
                                "FDR_OFFER_INTEREST" to "FDR অফার আগ্রহ",
                                "LOAN_APPLICATION" to "ঋণ / আবেদন",
                                "MEDIA_COMMENT" to "মন্তব্য",
                                "COMMENT_REPLY" to "উত্তর",
                                "MEMBER_APPLICATION" to "নতুন সদস্য",
                                "PAYMENT_REQUEST" to "পেমেন্ট অনুরোধ",
                                "PAYMENT_SUCCESS" to "পেমেন্ট সফল",
                                "SUPPORT_COMPLAINT" to "অভিযোগ/সহায়তা",
                                "PROFILE_UPDATE" to "প্রোফাইল আপডেট",
                                "OTHER_ACTIVITY" to "অন্যান্য"
                            )
                            items(cats) { (k, l) ->
                                FilterChip(selected = categoryFilter == k, onClick = { categoryFilter = k }, label = { Text(l) })
                            }
                        }
                    }
                }

                if (filteredNotifications.isEmpty() && historyAlerts.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "কোনো নোটিফিকেশন ইতিহাস নেই",
                            subtitle = "সদস্যদের সঞ্চয়, ঋণ, আবেদন বা পেমেন্ট এলে এখানে ইতিহাস দেখাবে।"
                        )
                    }
                } else {
                    items(filteredNotifications, key = { it.id }) { notif ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (!notif.read) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                else MaterialTheme.colorScheme.surface
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = if (!notif.read) 3.dp else 1.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onOpenTarget(notif.targetType, notif.targetId, notif.id)
                                }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                            imageVector = if (!notif.read) Icons.Rounded.MarkEmailUnread else Icons.Rounded.MarkEmailRead,
                                            contentDescription = null,
                                            tint = if (!notif.read) SomitiGreenPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = notif.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (!notif.read) FontWeight.Bold else FontWeight.SemiBold
                                        )
                                    }
                                    StatusPill(
                                        text = BengaliFormatters.adminNotifCategoryLabel(notif.category),
                                        statusKey = if (!notif.read) "UNREAD" else "READ"
                                    )
                                }
                                Text(notif.body, style = MaterialTheme.typography.bodySmall)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${notif.actorName.ifBlank { "সদস্য" }} • ${BengaliFormatters.formatTimestampBn(notif.createdAt).ifBlank { notif.dateKey }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row {
                                        if (!notif.read) {
                                            IconButton(onClick = { onMarkRead(notif.id) }) {
                                                Icon(Icons.Rounded.Done, contentDescription = "পঠিত করুন", tint = SomitiGreenPrimary)
                                            }
                                        }
                                        IconButton(onClick = { onDelete(notif.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "মুছুন", tint = SomitiRedError)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // TAB 1: Pending Alerts
            1 -> {
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isOnline) {
                                    "অনলাইন সংযোগ সক্রিয় আছে — পেন্ডিং নোটিফিকেশন এখনই পাঠানো যাবে।"
                                } else {
                                    "ইন্টারনেট নেই; সিম/নেটওয়ার্ক পেলে SMS অথবা অনলাইন ফিরলে পুশ পাঠানো হবে।"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = onSyncPendingAlerts,
                                enabled = pendingAlerts.isNotEmpty(),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("admin_sync_pending_alerts_btn")
                            ) {
                                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("সিঙ্ক করুন")
                            }
                        }
                    }
                }

                if (pendingAlerts.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.CheckCircleOutline,
                            title = "কোনো পেন্ডিং নোটিফিকেশন নেই",
                            subtitle = "অফলাইন বা নেটওয়ার্ক সমস্যায় আটকে থাকা সব নোটিফিকেশন এখানে জমা থাকবে।"
                        )
                    }
                } else {
                    items(pendingAlerts, key = { "tx_pend_${it.transactionId.ifBlank { it.alertId }}" }) { alert ->
                        TransactionAlertLogCard(
                            alert = alert,
                            showRetry = true,
                            onRetry = { onRetryTransactionAlert(alert) },
                            onDelete = { onDeleteTransactionAlert(alert.alertId.ifBlank { alert.transactionId }) }
                        )
                    }
                }
            }

            // TAB 2: Failed Alerts
            else -> {
                if (failedAlerts.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Verified,
                            title = "কোনো ব্যর্থ নোটিফিকেশন নেই",
                            subtitle = "অনলাইন পুশ বা অফলাইন SMS ব্যর্থ হলে পুনরায় চেষ্টা করার জন্য এখানে দেখাবে।"
                        )
                    }
                } else {
                    items(failedAlerts, key = { "tx_fail_${it.transactionId.ifBlank { it.alertId }}" }) { alert ->
                        TransactionAlertLogCard(
                            alert = alert,
                            showRetry = true,
                            onRetry = { onRetryTransactionAlert(alert) },
                            onDelete = { onDeleteTransactionAlert(alert.alertId.ifBlank { alert.transactionId }) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionAlertLogCard(
    alert: AdminTransactionAlertRecord,
    showRetry: Boolean,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val typeLabel = AdminAlertLogStore.transactionTypeLabelBn(alert.transactionType)
    val (statusLabel, statusKey) = when (alert.status) {
        AdminAlertStatus.DELIVERED_SMS -> "SMS ডেলিভার্ড" to "ACTIVE"
        AdminAlertStatus.SENT_SMS -> "অফলাইন SMS প্রেরিত" to "ACTIVE"
        AdminAlertStatus.SENT_ONLINE -> "অনলাইন পাঠানো হয়েছে" to "ACTIVE"
        AdminAlertStatus.SKIPPED_DISABLED -> "বন্ধ ছিল" to "CLOSED"
        AdminAlertStatus.SENDING_SMS -> "SMS পাঠানো হচ্ছে..." to "PENDING"
        AdminAlertStatus.PENDING_SMS -> "পেন্ডিং (SMS)" to "PENDING"
        AdminAlertStatus.PENDING_ONLINE -> "পেন্ডিং (অনলাইন)" to "PENDING"
        AdminAlertStatus.FAILED_SMS -> "ব্যর্থ (SMS)" to "REJECTED"
        AdminAlertStatus.FAILED_ONLINE -> "ব্যর্থ (অনলাইন)" to "REJECTED"
        else -> alert.status to "PENDING"
    }
    val channelLabel = if (alert.channel == AdminAlertChannel.OFFLINE_SMS) "অফলাইন SMS" else "অনলাইন পুশ (FCM)"

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_tx_alert_card_${alert.transactionId}")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$typeLabel • ${BengaliFormatters.formatTaka(alert.amount)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = SomitiBluePrimary,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(text = statusLabel, statusKey = statusKey)
            }

            Text(
                text = "সদস্য: ${alert.memberName.ifBlank { "সদস্য" }} (${alert.memberCode.ifBlank { "-" }})",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "TX ID: ${alert.transactionId} • সময়: ${alert.dateTimeText.ifBlank { "-" }}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = buildString {
                    append("মাধ্যম: $channelLabel")
                    if (alert.recipientPhoneMasked.isNotBlank()) {
                        append(" (${alert.recipientPhoneMasked})")
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (alert.errorMessage.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (alert.isFailedBucket()) {
                        SomitiRedError.copy(alpha = 0.1f)
                    } else {
                        SomitiAmberPrimary.copy(alpha = 0.12f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = alert.errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (alert.isFailedBucket()) SomitiRedError else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showRetry) {
                    OutlinedButton(
                        onClick = onRetry,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("retry_admin_tx_alert_${alert.transactionId}")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("পুনরায় চেষ্টা করুন")
                    }
                    Spacer(Modifier.width(8.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "মুছুন", tint = SomitiRedError)
                }
            }
        }
    }
}
