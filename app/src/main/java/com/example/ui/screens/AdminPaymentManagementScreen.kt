package com.example.ui.screens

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.AdminPaymentSummary
import com.example.data.PaymentTransactionRecord
import com.example.data.SocietySettings
import com.example.ui.components.*
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters

@Composable
fun AdminPaymentManagementScreen(
    settings: SocietySettings,
    payments: List<PaymentTransactionRecord>,
    summary: AdminPaymentSummary,
    isBusy: Boolean,
    onReviewPayment: (paymentId: String, action: String, reason: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var providerFilter by remember { mutableStateOf("ALL") }

    var actionTarget by remember { mutableStateOf<Pair<PaymentTransactionRecord, String>?>(null) }
    var actionReason by remember { mutableStateOf("") }
    var previewProofUri by remember { mutableStateOf<String?>(null) }

    val filteredPayments = remember(payments, searchQuery, statusFilter, providerFilter) {
        val q = searchQuery.trim().lowercase()
        payments.filter { p ->
            val statusOk = when (statusFilter) {
                "ALL" -> true
                "PENDING" -> p.status == "PENDING" || p.status == "PENDING_VERIFICATION"
                "FAILED" -> p.status == "FAILED" || p.status == "CANCELLED"
                else -> p.status == statusFilter
            }
            val providerOk = providerFilter == "ALL" || p.provider == providerFilter
            val queryOk = q.isBlank() ||
                p.transactionId.lowercase().contains(q) ||
                p.paymentId.lowercase().contains(q) ||
                p.memberName.lowercase().contains(q) ||
                p.memberCode.lowercase().contains(q) ||
                p.senderAccount.lowercase().contains(q)
            statusOk && providerOk && queryOk
        }
    }

    val cur = settings.currencySymbol
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(title = "অনলাইন পেমেন্ট সারসংক্ষেপ")
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiStatCard(
                    title = "মোট অনলাইন জমা",
                    value = BengaliFormatters.formatTaka(summary.totalOnlineAmount, cur),
                    subtitle = "সফল: ${BengaliFormatters.formatCount(summary.successCount)}টি",
                    icon = Icons.Rounded.AccountBalanceWallet,
                    accentColor = SomitiGreenPrimary,
                    modifier = Modifier.weight(1f)
                )
                KpiStatCard(
                    title = "অপেক্ষমাণ যাচাই",
                    value = BengaliFormatters.formatCount(summary.pendingCount),
                    subtitle = "আজ: ${BengaliFormatters.formatTaka(summary.todayAmount, cur)}",
                    icon = Icons.Rounded.PendingActions,
                    accentColor = SomitiAmberPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiStatCard(
                    title = "চলতি মাস",
                    value = BengaliFormatters.formatTaka(summary.monthlyAmount, cur),
                    subtitle = "বিকাশ: ${BengaliFormatters.formatTaka(summary.bkashTotal, cur)}",
                    icon = Icons.Rounded.CalendarMonth,
                    accentColor = SomitiBluePrimary,
                    modifier = Modifier.weight(1f)
                )
                KpiStatCard(
                    title = "নগদ / রকেট / ব্যাংক",
                    value = BengaliFormatters.formatTaka(summary.nagadTotal + summary.rocketTotal + summary.bankTotal, cur),
                    subtitle = "রিফান্ড: ${BengaliFormatters.formatCount(summary.refundedCount)}টি • ব্যর্থ: ${BengaliFormatters.formatCount(summary.failedOrCancelledCount)}টি",
                    icon = Icons.Rounded.Payments,
                    accentColor = SomitiGreenPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            SomitiSearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "TX ID, সদস্যের নাম বা কোড দিয়ে খুঁজুন...",
                tag = "admin_payment_search"
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val statuses = listOf(
                        "ALL" to "সব (${payments.size})",
                        "PENDING" to "অপেক্ষমাণ (${summary.pendingCount})",
                        "SUCCESS" to "সফল (${summary.successCount})",
                        "FAILED" to "ব্যর্থ/বাতিল (${summary.failedOrCancelledCount})",
                        "REFUNDED" to "রিফান্ড (${summary.refundedCount})"
                    )
                    items(statuses) { (key, label) ->
                        FilterChip(
                            selected = statusFilter == key,
                            onClick = { statusFilter = key },
                            label = { Text(label) }
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val providers = listOf("ALL" to "সব মাধ্যম", "BKASH" to "বিকাশ", "NAGAD" to "নগদ", "ROCKET" to "রকেট", "BANK" to "ব্যাংক")
                    items(providers) { (key, label) ->
                        FilterChip(
                            selected = providerFilter == key,
                            onClick = { providerFilter = key },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        if (filteredPayments.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Payments,
                    title = "কোনো অনলাইন পেমেন্ট রেকর্ড নেই",
                    subtitle = "ফিল্টার পরিবর্তন করে আবার দেখুন।"
                )
            }
        } else {
            items(filteredPayments, key = { it.paymentId.ifBlank { it.id } }) { pay ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${pay.memberName} (${pay.memberCode})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${BengaliFormatters.paymentMethodLabel(pay.provider)} • ${BengaliFormatters.formatTaka(pay.amount, cur)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            StatusPill(
                                text = BengaliFormatters.paymentStatusLabel(pay.status),
                                statusKey = pay.status
                            )
                        }

                        Text("পেমেন্ট আইডি: ${pay.paymentId} • ধরন: ${pay.flowType}", style = MaterialTheme.typography.labelSmall)
                        val splitItems = buildList {
                            if (pay.savingsAmount > 0.0) add("সঞ্চয় ${BengaliFormatters.formatTaka(pay.savingsAmount, cur)}")
                            if (pay.loanRepaymentAmount > 0.0) {
                                val loanSuffix = if (pay.targetLoanCode.isNotBlank()) " (${pay.targetLoanCode})" else ""
                                add("কিস্তি ${BengaliFormatters.formatTaka(pay.loanRepaymentAmount, cur)}$loanSuffix")
                            }
                            if (pay.fineAmount > 0.0) {
                                val fineSuffix = if (pay.fineReason.isNotBlank()) " (${pay.fineReason})" else ""
                                add("জরিমানা ${BengaliFormatters.formatTaka(pay.fineAmount, cur)}$fineSuffix")
                            }
                        }
                        if (splitItems.isNotEmpty()) {
                            Text(
                                text = "বিভাজন: ${splitItems.joinToString(" • ")}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = SomitiBluePrimary
                            )
                        }
                        Text(
                            text = "TX ID: ${pay.transactionId.ifBlank { "অপেক্ষমাণ" }} • প্রেরক: ${pay.senderAccount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (pay.bankName.isNotBlank() || pay.receiverAccount.isNotBlank()) {
                            Text(
                                text = "প্রাপক: ${listOf(pay.bankName, pay.receiverAccount).filter { it.isNotBlank() }.joinToString(" • ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (pay.receiptNumber.isNotBlank()) {
                            Text(
                                text = "ই-রসিদ নম্বর: ${pay.receiptNumber}",
                                style = MaterialTheme.typography.labelMedium,
                                color = SomitiGreenPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (pay.failureOrRejectReason.isNotBlank()) {
                            Text("অ্যাডমিন মন্তব্য: ${pay.failureOrRejectReason}", style = MaterialTheme.typography.labelSmall)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (pay.proofImageDataUri.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { previewProofUri = pay.proofImageDataUri },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("প্রমাণ")
                                }
                            }
                            if (pay.status == "PENDING" || pay.status == "PENDING_VERIFICATION") {
                                Button(
                                    onClick = {
                                        actionReason = ""
                                        actionTarget = pay to "APPROVE"
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("approve_payment_${pay.paymentId}")
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("অনুমোদন")
                                }
                                OutlinedButton(
                                    onClick = {
                                        actionReason = ""
                                        actionTarget = pay to "REJECT"
                                    },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SomitiRedError),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("reject_payment_${pay.paymentId}")
                                ) {
                                    Text("প্রত্যাখ্যান")
                                }
                            } else if (pay.status == "SUCCESS") {
                                OutlinedButton(
                                    onClick = {
                                        actionReason = ""
                                        actionTarget = pay to "MARK_REFUNDED"
                                    },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SomitiBluePrimary),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("রিফান্ড চিহ্নিত করুন")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    actionTarget?.let { (pay, action) ->
        val title = when (action) {
            "APPROVE" -> "পেমেন্ট অনুমোদন করবেন?"
            "REJECT" -> "পেমেন্ট প্রত্যাখ্যান করবেন?"
            else -> "পেমেন্ট রিফান্ড চিহ্নিত করবেন?"
        }
        AlertDialog(
            onDismissRequest = { actionTarget = null },
            title = { Text(title, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${pay.memberName} • ${BengaliFormatters.formatTaka(pay.amount, cur)} (${pay.transactionId.ifBlank { pay.paymentId }})")
                    OutlinedTextField(
                        value = actionReason,
                        onValueChange = { actionReason = it },
                        label = { Text(if (action == "APPROVE") "মন্তব্য (ঐচ্ছিক)" else "কারণ লিখুন *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReviewPayment(pay.paymentId.ifBlank { pay.id }, action, actionReason)
                        actionTarget = null
                    },
                    enabled = action == "APPROVE" || actionReason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (action == "REJECT") SomitiRedError else MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text("নিশ্চিত করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { actionTarget = null }) { Text("বাতিল") }
            }
        )
    }

    previewProofUri?.let { uri ->
        Dialog(onDismissRequest = { previewProofUri = null }) {
            Surface(shape = RoundedCornerShape(18.dp), color = Color.Black) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MediaThumbnailImage(
                        url = uri,
                        contentDescription = "পেমেন্ট প্রমাণ ছবি",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 460.dp).clip(RoundedCornerShape(12.dp))
                    )
                    Button(onClick = { previewProofUri = null }, modifier = Modifier.align(Alignment.End)) {
                        Text("বন্ধ করুন")
                    }
                }
            }
        }
    }
}
