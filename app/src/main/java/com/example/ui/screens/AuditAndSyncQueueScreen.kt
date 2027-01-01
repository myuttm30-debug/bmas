package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import com.example.data.ActivityLog
import com.example.data.FinancialAdjustmentRecord
import com.example.offline.OfflineSyncStatuses
import com.example.offline.PendingOperationEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters

@Composable
fun AuditAndSyncQueueScreen(
    activityLogs: List<ActivityLog>,
    financialAdjustments: List<FinancialAdjustmentRecord>,
    pendingOperations: List<PendingOperationEntity>,
    isOnline: Boolean,
    isSyncing: Boolean,
    currencySymbol: String,
    initialTab: Int = 0,
    onSyncAllPendingNow: () -> Unit,
    onRetryOperation: (String) -> Unit,
    onDiscardOperation: (String) -> Unit,
    onResolveConflictKeepServer: (String) -> Unit,
    onResolveConflictApplyLocal: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab) } // 0 = অডিট লগ, 1 = অফলাইন সিঙ্ক কিউ
    var searchQuery by remember { mutableStateOf("") }

    val filteredLogs = remember(activityLogs, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) activityLogs else activityLogs.filter {
            it.action.lowercase().contains(q) ||
                it.details.lowercase().contains(q) ||
                it.actorName.lowercase().contains(q)
        }
    }

    val pendingCount = pendingOperations.count { it.syncStatus == OfflineSyncStatuses.PENDING || it.syncStatus == OfflineSyncStatuses.SYNCING }
    val failedCount = pendingOperations.count { it.syncStatus == OfflineSyncStatuses.FAILED }
    val conflictCount = pendingOperations.count { it.syncStatus == OfflineSyncStatuses.CONFLICT }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("audit_and_sync_queue_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("অডিট লগ ও অফলাইন সিঙ্ক কিউ", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        item {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("অডিট লগ (${BengaliFormatters.formatCount(activityLogs.size)})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("সিঙ্ক কিউ (${BengaliFormatters.formatCount(pendingOperations.size)})") }
                )
            }
        }

        if (selectedTab == 0) {
            item {
                SomitiSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "অ্যাকশন, সদস্য বা বিবরণ খুঁজুন..."
                )
            }
            if (financialAdjustments.isNotEmpty()) {
                item {
                    Text(
                        "আর্থিক সংশোধনের অডিট রেকর্ড (${BengaliFormatters.formatCount(financialAdjustments.size)})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(financialAdjustments.take(15), key = { "adj_${it.id}" }) { adj ->
                    val sign = if (adj.direction == "DECREASE") "-" else "+"
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${adj.memberName} (${adj.memberCode}) • ${BengaliFormatters.adjustmentBucketLabel(adj.targetBucket)}", fontWeight = FontWeight.Bold)
                                Text("${adj.reason} • ${BengaliFormatters.formatIsoDateBn(adj.adjustedDate)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                "$sign${BengaliFormatters.formatTaka(adj.amount, currencySymbol)}",
                                fontWeight = FontWeight.Bold,
                                color = if (adj.direction == "DECREASE") SomitiRedError else SomitiGreenPrimary
                            )
                        }
                    }
                }
            }
            item {
                Text("সিস্টেম কার্যকলাপ লগ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (filteredLogs.isEmpty()) {
                item { EmptyStateCard("কোনো অডিট লগ পাওয়া যায়নি") }
            } else {
                items(filteredLogs, key = { "log_${it.id}" }) { log ->
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(log.action, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text(BengaliFormatters.formatTimestampBn(log.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (log.details.isNotBlank()) Text(log.details, style = MaterialTheme.typography.bodySmall)
                            Text("সম্পাদনকারী: ${log.actorName.ifBlank { "System" }}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        } else {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isOnline) SomitiGreenPrimary.copy(alpha = 0.1f) else SomitiAmberPrimary.copy(alpha = 0.14f)
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(if (isOnline) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff, contentDescription = null, tint = if (isOnline) SomitiGreenPrimary else SomitiAmberPrimary)
                                Text(if (isOnline) "ইন্টারনেট সংযুক্ত" else "অফলাইন মোড (সার্ভার বিচ্ছিন্ন)", fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = onSyncAllPendingNow,
                                enabled = isOnline && !isSyncing && pendingOperations.isNotEmpty(),
                                modifier = Modifier.testTag("sync_all_pending_now_btn")
                            ) {
                                Text(if (isSyncing) "সিঙ্ক হচ্ছে..." else "এখনই সিঙ্ক করুন")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill("অপেক্ষমাণ: ${BengaliFormatters.formatCount(pendingCount)}", SomitiBluePrimary)
                            if (failedCount > 0) StatusPill("ব্যর্থ: ${BengaliFormatters.formatCount(failedCount)}", SomitiRedError)
                            if (conflictCount > 0) StatusPill("দ্বন্দ্ব (Conflict): ${BengaliFormatters.formatCount(conflictCount)}", SomitiAmberPrimary)
                        }
                    }
                }
            }
            if (pendingOperations.isEmpty()) {
                item { EmptyStateCard("অফলাইন সিঙ্ক কিউ সম্পূর্ণ খালি! সকল তথ্য সার্ভারের সাথে সিঙ্ক আছে।") }
            } else {
                items(pendingOperations, key = { it.operationId }) { op ->
                    val statusColor = when (op.syncStatus) {
                        OfflineSyncStatuses.CONFLICT -> SomitiAmberPrimary
                        OfflineSyncStatuses.FAILED -> SomitiRedError
                        OfflineSyncStatuses.SYNCING -> SomitiBluePrimary
                        else -> SomitiGreenPrimary
                    }
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(op.displayTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                StatusPill(text = op.syncStatus, color = statusColor)
                            }
                            Text(
                                "ধরন: ${op.entityType} (${op.operationType}) • প্রচেষ্টা: ${BengaliFormatters.formatCount(op.retryCount)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (op.errorMessage.isNotBlank()) {
                                Text(op.errorMessage, style = MaterialTheme.typography.bodySmall, color = SomitiRedError)
                            }
                            if (op.syncStatus == OfflineSyncStatuses.CONFLICT) {
                                Text(
                                    "সার্ভারে নতুনতর তথ্য পাওয়া গেছে। কোন সংস্করণটি রাখবেন তা নির্বাচন করুন:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SomitiAmberPrimary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { onResolveConflictKeepServer(op.operationId) }, modifier = Modifier.weight(1f)) {
                                        Text("সার্ভারের তথ্য রাখুন")
                                    }
                                    Button(onClick = { onResolveConflictApplyLocal(op.operationId) }, modifier = Modifier.weight(1f)) {
                                        Text("আমার পরিবর্তন রাখুন")
                                    }
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { onRetryOperation(op.operationId) }, enabled = isOnline, modifier = Modifier.weight(1f)) {
                                        Text("পুনরায় চেষ্টা")
                                    }
                                    TextButton(onClick = { onDiscardOperation(op.operationId) }) {
                                        Text("বাতিল / মুছুন", color = SomitiRedError)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
