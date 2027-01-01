package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.SomitiEmeraldDark
import com.example.ui.theme.SomitiGreenPrimary
import com.example.util.BengaliFormatters
import com.example.util.ReportExporter

@Composable
fun EReceiptPortalScreen(
    settings: SocietySettings,
    receipts: List<EReceiptRecord>,
    members: List<Member>,
    isAdmin: Boolean,
    onCreateOtherReceipt: (member: Member, amount: Double, method: String, txId: String, notes: String) -> Unit,
    onExportMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf("ALL") }
    var selectedReceipt by remember { mutableStateOf<EReceiptRecord?>(null) }
    var showCreateOtherDialog by remember { mutableStateOf(false) }

    val filtered = remember(receipts, searchQuery, categoryFilter) {
        val q = searchQuery.trim().lowercase()
        receipts.filter { r ->
            val catOk = categoryFilter == "ALL" || r.category == categoryFilter
            val queryOk = q.isBlank() ||
                r.receiptNumber.lowercase().contains(q) ||
                r.transactionId.lowercase().contains(q) ||
                r.memberName.lowercase().contains(q) ||
                r.memberCode.lowercase().contains(q)
            catOk && queryOk
        }
    }

    Scaffold(
        floatingActionButton = {
            if (isAdmin && members.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { showCreateOtherDialog = true },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = "নতুন ই-রসিদ") },
                    text = { Text("অন্যান্য ই-রসিদ") },
                    modifier = Modifier.testTag("create_other_ereceipt_fab")
                )
            }
        }
    ) { innerPad ->
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPad)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(listOf(com.example.ui.theme.SomitiBlueDeep, com.example.ui.theme.SomitiBluePrimary, com.example.ui.theme.SomitiSkyBlue)))
                            .padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                            Column {
                                Text(
                                    text = "ডিজিটাল ই-রসিদ পোর্টাল",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "মোট ই-রসিদ: ${BengaliFormatters.formatCount(receipts.size)}টি",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                            }
                        }
                    }
                }
            }

            item {
                SomitiSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "রসিদ নম্বর, Transaction ID বা নাম লিখুন...",
                    tag = "ereceipt_search_input"
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val cats = listOf(
                        "ALL" to "সব রসিদ",
                        "SAVINGS_DEPOSIT" to "সঞ্চয় জমা",
                        "LOAN_INSTALLMENT" to "ঋণের কিস্তি",
                        "OTHER" to "অন্যান্য"
                    )
                    items(cats) { (key, label) ->
                        FilterChip(
                            selected = categoryFilter == key,
                            onClick = { categoryFilter = key },
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.ReceiptLong,
                        title = "কোনো ই-রসিদ পাওয়া যায়নি",
                        subtitle = "সঞ্চয় জমা, ঋণের কিস্তি বা অনলাইন পেমেন্ট সম্পন্ন হলে স্বয়ংক্রিয়ভাবে ই-রসিদ তৈরি হবে।"
                    )
                }
            } else {
                items(filtered, key = { it.receiptNumber.ifBlank { it.id } }) { rec ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedReceipt = rec }
                            .testTag("ereceipt_card_${rec.receiptNumber}")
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
                                    text = rec.receiptNumber,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                StatusPill(text = BengaliFormatters.receiptCategoryLabel(rec.category), statusKey = rec.status)
                            }
                            Text(
                                text = "${rec.memberName} (${rec.memberCode}) • ${BengaliFormatters.formatTaka(rec.amount, settings.currencySymbol)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "মাধ্যম: ${BengaliFormatters.paymentMethodLabel(rec.paymentMethod)} • TX ID: ${rec.transactionId}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = rec.issuedAtText.ifBlank { BengaliFormatters.formatTimestampBn(rec.createdAt) },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(
                                    onClick = { selectedReceipt = rec },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("বিস্তারিত / PDF")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedReceipt?.let { rec ->
        Dialog(onDismissRequest = { selectedReceipt = null }) {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(settings.societyNameBn, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = SomitiGreenPrimary)
                        IconButton(onClick = { selectedReceipt = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "বন্ধ করুন")
                        }
                    }
                    HorizontalDivider()
                    Text("ই-রসিদ নম্বর: ${rec.receiptNumber}", fontWeight = FontWeight.Bold)
                    Text("সদস্য: ${rec.memberName} (${rec.memberCode})")
                    Text("ধরন: ${BengaliFormatters.receiptCategoryLabel(rec.category)}")
                    Text("পরিমাণ: ${BengaliFormatters.formatTaka(rec.amount, settings.currencySymbol)}", fontWeight = FontWeight.Bold, color = SomitiGreenPrimary)
                    Text("মাধ্যম: ${BengaliFormatters.paymentMethodLabel(rec.paymentMethod)}")
                    Text("Transaction ID: ${rec.transactionId}")
                    Text("তারিখ ও সময়: ${rec.issuedAtText.ifBlank { BengaliFormatters.formatTimestampBn(rec.createdAt) }}")
                    Text("অনুমোদনকারী: ${rec.approvedByAdminName}")
                    if (rec.notes.isNotBlank()) Text("বিবরণ: ${rec.notes}", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    Button(
                        onClick = {
                            ReportExporter.exportEReceiptPdfAndShare(context, settings, rec).fold(
                                onSuccess = { onExportMessage("ই-রসিদ PDF তৈরি ও শেয়ার করার জন্য প্রস্তুত!") },
                                onFailure = { onExportMessage(it.localizedMessage ?: "PDF তৈরি ব্যর্থ হয়েছে।") }
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_ereceipt_pdf_btn")
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("PDF ডাউনলোড / শেয়ার")
                    }
                }
            }
        }
    }

    if (showCreateOtherDialog && members.isNotEmpty()) {
        var selectedMember by remember { mutableStateOf(members.first()) }
        var amountStr by remember { mutableStateOf("") }
        var method by remember { mutableStateOf("CASH") }
        var txId by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var expandedMember by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showCreateOtherDialog = false },
            title = { Text("অন্যান্য ই-রসিদ তৈরি করুন", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box {
                        OutlinedTextField(
                            value = "${selectedMember.name} (${selectedMember.memberCode})",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("সদস্য নির্বাচন করুন") },
                            trailingIcon = {
                                IconButton(onClick = { expandedMember = true }) {
                                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = "তালিকা")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        DropdownMenu(expanded = expandedMember, onDismissRequest = { expandedMember = false }) {
                            members.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text("${m.name} (${m.memberCode})") },
                                    onClick = {
                                        selectedMember = m
                                        expandedMember = false
                                    }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("টাকার পরিমাণ *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = txId,
                        onValueChange = { txId = it },
                        label = { Text("Transaction / রেফারেন্স আইডি (ঐচ্ছিক)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("বিবরণ") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = amountStr.toDoubleOrNull() ?: 0.0
                        if (amt > 0.0) {
                            onCreateOtherReceipt(selectedMember, amt, method, txId, notes)
                            showCreateOtherDialog = false
                        }
                    },
                    enabled = (amountStr.toDoubleOrNull() ?: 0.0) > 0.0
                ) {
                    Text("রসিদ তৈরি করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateOtherDialog = false }) { Text("বাতিল") }
            }
        )
    }
}
