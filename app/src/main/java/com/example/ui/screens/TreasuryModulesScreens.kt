package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters

// ============================================================================
// 1. পণ্য / স্কিম ব্যবস্থাপনা (Products & Schemes)
// ============================================================================
@Composable
fun ProductsScreen(
    products: List<SocietyProductRecord>,
    currencySymbol: String,
    onUpsertProduct: (SocietyProductRecord) -> Unit,
    onDeleteProduct: (SocietyProductRecord) -> Unit
) {
    var typeFilter by remember { mutableStateOf("ALL") }
    var editing by remember { mutableStateOf<SocietyProductRecord?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    val filtered = remember(products, typeFilter) {
        if (typeFilter == "ALL") products else products.filter { it.productType == typeFilter }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { editing = null; showDialog = true }, modifier = Modifier.testTag("fab_add_product")) {
                Icon(Icons.Rounded.Add, contentDescription = "নতুন স্কিম যোগ")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Text("পণ্য ও সঞ্চয়-ঋণ স্কিম", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
            item {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = typeFilter == "ALL", onClick = { typeFilter = "ALL" }, label = { Text("সকল") })
                    SocietyConstants.PRODUCT_TYPES.forEach { t ->
                        FilterChip(selected = typeFilter == t, onClick = { typeFilter = t }, label = { Text(BengaliFormatters.productTypeLabel(t)) })
                    }
                }
            }
            if (filtered.isEmpty()) {
                item { EmptyStateCard("কোনো স্কিম তৈরি করা হয়নি। '+' বাটনে চাপুন।") }
            } else {
                items(filtered, key = { it.id }) { p ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    StatusPill(text = BengaliFormatters.productTypeLabel(p.productType), color = SomitiBluePrimary)
                                }
                                Text(
                                    "হার: ${BengaliFormatters.formatPercentBn(p.interestOrProfitRate)} • মেয়াদ: ${BengaliFormatters.formatLongCount(p.durationMonths)} মাস",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SomitiGreenPrimary
                                )
                                Text(
                                    "সীমা: ${BengaliFormatters.formatTaka(p.minAmount, currencySymbol)} – ${if (p.maxAmount > 0) BengaliFormatters.formatTaka(p.maxAmount, currencySymbol) else "সীমাহীন"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (p.description.isNotBlank()) Text(p.description, style = MaterialTheme.typography.labelSmall)
                            }
                            Row {
                                IconButton(onClick = { editing = p; showDialog = true }) { Icon(Icons.Rounded.Edit, contentDescription = "সম্পাদনা") }
                                IconButton(onClick = { onDeleteProduct(p) }) { Icon(Icons.Rounded.Delete, contentDescription = "মুছুন", tint = SomitiRedError) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        ProductEditDialog(
            initial = editing,
            onDismiss = { showDialog = false },
            onSave = { onUpsertProduct(it); showDialog = false }
        )
    }
}

@Composable
private fun ProductEditDialog(
    initial: SocietyProductRecord?,
    onDismiss: () -> Unit,
    onSave: (SocietyProductRecord) -> Unit
) {
    var productType by remember { mutableStateOf(initial?.productType ?: "SAVINGS") }
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var rateText by remember { mutableStateOf((initial?.interestOrProfitRate ?: 10.0).toString()) }
    var minText by remember { mutableStateOf((initial?.minAmount ?: 500.0).toLong().toString()) }
    var maxText by remember { mutableStateOf((initial?.maxAmount ?: 500000.0).toLong().toString()) }
    var monthsText by remember { mutableStateOf((initial?.durationMonths ?: 12L).toString()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var active by remember { mutableStateOf(initial?.active ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "নতুন পণ্য/স্কিম" else "পণ্য/স্কিম সম্পাদনা", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SocietyConstants.PRODUCT_TYPES.forEach { t ->
                        FilterChip(selected = productType == t, onClick = { productType = t }, label = { Text(BengaliFormatters.productTypeLabel(t)) })
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("স্কিমের নাম *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = rateText, onValueChange = { rateText = it }, label = { Text("মুনাফা/সুদ (%)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = monthsText, onValueChange = { monthsText = it }, label = { Text("মেয়াদ (মাস)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = minText, onValueChange = { minText = it }, label = { Text("সর্বনিম্ন টাকা") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = maxText, onValueChange = { maxText = it }, label = { Text("সর্বোচ্চ টাকা") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("বিস্তারিত নিয়মাবলি") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("স্কিম চালু")
                    Switch(checked = active, onCheckedChange = { active = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().length >= 2,
                onClick = {
                    onSave(
                        (initial ?: SocietyProductRecord()).copy(
                            productType = productType,
                            name = name.trim(),
                            interestOrProfitRate = rateText.toDoubleOrNull() ?: 0.0,
                            minAmount = minText.toDoubleOrNull() ?: 0.0,
                            maxAmount = maxText.toDoubleOrNull() ?: 0.0,
                            durationMonths = monthsText.toLongOrNull() ?: 12L,
                            description = description.trim(),
                            active = active
                        )
                    )
                }
            ) { Text("সংরক্ষণ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

// ============================================================================
// 2. অ্যাকাউন্টস সারসংক্ষেপ (Unified Treasury Hub)
// ============================================================================
@Composable
fun AccountsSummaryScreen(
    stats: DashboardStats,
    savings: List<SavingsTransaction>,
    loans: List<LoanRecord>,
    repayments: List<LoanRepayment>,
    fdrAccounts: List<FdrAccount>,
    expenses: List<Expense>,
    welfareTransactions: List<WelfareTransaction>,
    bankAccounts: List<BankAccountRecord>,
    staffSalaries: List<StaffSalaryRecord>,
    currencySymbol: String,
    onNavigateBanking: () -> Unit,
    onNavigateWelfare: () -> Unit,
    onNavigateExpenses: () -> Unit,
    onNavigateSalaries: () -> Unit,
    onNavigateReports: () -> Unit
) {
    val welfareBalance = remember(welfareTransactions) {
        welfareTransactions.sumOf { if (it.entryType == "CONTRIBUTION") it.amount else -it.amount }
    }
    val bankTotal = remember(bankAccounts) { bankAccounts.sumOf { it.currentBalance } }
    val activeFdrTotal = remember(fdrAccounts) { fdrAccounts.filter { it.status == "ACTIVE" }.sumOf { it.depositAmount } }
    val paidSalaryTotal = remember(staffSalaries) { staffSalaries.filter { it.status == "PAID" }.sumOf { it.netAmount } }
    val paymentMethodTotals = remember(savings, repayments) {
        SocietyConstants.PAYMENT_METHODS.associateWith { pm ->
            val dep = savings.filter { it.paymentMethod == pm && it.type == "DEPOSIT" }.sumOf { it.amount }
            val wdr = savings.filter { it.paymentMethod == pm && it.type == "WITHDRAWAL" }.sumOf { it.amount }
            val rep = repayments.filter { it.paymentMethod == pm }.sumOf { it.amount }
            dep + rep - wdr
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("অ্যাকাউন্টস ও কোষাগার সারসংক্ষেপ", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("হাতে ও তহবিলে মোট নিট ব্যালেন্স", style = MaterialTheme.typography.labelLarge)
                    Text(BengaliFormatters.formatTaka(stats.availableBalance, currencySymbol), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = SomitiGreenPrimary)
                    Text("ব্যাংক স্থিতি: ${BengaliFormatters.formatTaka(bankTotal, currencySymbol)} • কল্যাণ তহবিল: ${BengaliFormatters.formatTaka(welfareBalance, currencySymbol)}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("খাতভিত্তিক আর্থিক প্রবাহ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    TreasuryLine("মোট সদস্য সঞ্চয় (নিট)", BengaliFormatters.formatTaka(stats.totalSavings, currencySymbol), SomitiGreenPrimary)
                    TreasuryLine("চলমান এফডিআর (FDR) আমানত", BengaliFormatters.formatTaka(activeFdrTotal, currencySymbol), SomitiBluePrimary)
                    TreasuryLine("মোট ঋণ বিতরণ", BengaliFormatters.formatTaka(stats.totalLoanDistribution, currencySymbol), SomitiAmberPrimary)
                    TreasuryLine("মোট ঋণ আদায়", BengaliFormatters.formatTaka(stats.totalLoanRepaid, currencySymbol), SomitiGreenPrimary)
                    TreasuryLine("মাঠ পর্যায়ে বকেয়া ঋণ", BengaliFormatters.formatTaka(stats.totalOutstandingLoans, currencySymbol), SomitiRedError)
                    TreasuryLine("অন্যান্য আয় (ভর্তি ফি/অনুদান/চার্জ)", BengaliFormatters.formatTaka(stats.totalOtherIncome, currencySymbol), SomitiGreenPrimary)
                    TreasuryLine("সমিতির মোট ব্যয়", BengaliFormatters.formatTaka(stats.totalExpenses, currencySymbol), SomitiRedError)
                    TreasuryLine("কর্মচারীদের পরিশোধিত বেতন", BengaliFormatters.formatTaka(paidSalaryTotal, currencySymbol), SomitiRedError)
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("পেমেন্ট মাধ্যম অনুযায়ী সংগ্রহ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    paymentMethodTotals.forEach { (pm, amt) ->
                        TreasuryLine(BengaliFormatters.paymentMethodLabel(pm), BengaliFormatters.formatTaka(amt, currencySymbol), SomitiBluePrimary)
                    }
                }
            }
        }
        item {
            Text("দ্রুত মডিউল নেভিগেশন", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onNavigateBanking, modifier = Modifier.weight(1f)) { Text("ব্যাংকিং") }
                OutlinedButton(onClick = onNavigateWelfare, modifier = Modifier.weight(1f)) { Text("কল্যাণ তহবিল") }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onNavigateExpenses, modifier = Modifier.weight(1f)) { Text("আয়-ব্যয়") }
                OutlinedButton(onClick = onNavigateSalaries, modifier = Modifier.weight(1f)) { Text("বেতন") }
                OutlinedButton(onClick = onNavigateReports, modifier = Modifier.weight(1f)) { Text("রিপোর্ট") }
            }
        }
    }
}

@Composable
private fun TreasuryLine(label: String, value: String, color: Color) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = color)
    }
}

// ============================================================================
// 3. কল্যাণ তহবিল (Welfare Fund)
// ============================================================================
@Composable
fun WelfareFundScreen(
    transactions: List<WelfareTransaction>,
    members: List<Member>,
    currencySymbol: String,
    onUpsertWelfare: (WelfareTransaction) -> Unit,
    onDeleteWelfare: (WelfareTransaction) -> Unit
) {
    var filter by remember { mutableStateOf("ALL") }
    var editing by remember { mutableStateOf<WelfareTransaction?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    val contribTotal = remember(transactions) { transactions.filter { it.entryType == "CONTRIBUTION" }.sumOf { it.amount } }
    val grantTotal = remember(transactions) { transactions.filter { it.entryType == "GRANT" }.sumOf { it.amount } }
    val netBalance = contribTotal - grantTotal
    val filtered = remember(transactions, filter) {
        if (filter == "ALL") transactions else transactions.filter { it.entryType == filter }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { editing = null; showDialog = true }, modifier = Modifier.testTag("fab_add_welfare")) {
                Icon(Icons.Rounded.Add, contentDescription = "কল্যাণ এন্ট্রি")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Text("কল্যাণ তহবিল ব্যবস্থাপনা", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Card(modifier = Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = SomitiGreenPrimary.copy(alpha = 0.1f))) {
                        Column(Modifier.padding(12.dp)) {
                            Text("মোট অবদান (জমা)", style = MaterialTheme.typography.labelSmall)
                            Text(BengaliFormatters.formatTaka(contribTotal, currencySymbol), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = SomitiGreenPrimary)
                        }
                    }
                    Card(modifier = Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = SomitiRedError.copy(alpha = 0.1f))) {
                        Column(Modifier.padding(12.dp)) {
                            Text("মোট অনুদান/সাহায্য", style = MaterialTheme.typography.labelSmall)
                            Text(BengaliFormatters.formatTaka(grantTotal, currencySymbol), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = SomitiRedError)
                        }
                    }
                    Card(modifier = Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = SomitiBluePrimary.copy(alpha = 0.1f))) {
                        Column(Modifier.padding(12.dp)) {
                            Text("নিট তহবিল", style = MaterialTheme.typography.labelSmall)
                            Text(BengaliFormatters.formatTaka(netBalance, currencySymbol), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = SomitiBluePrimary)
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = filter == "ALL", onClick = { filter = "ALL" }, label = { Text("সকল") })
                    FilterChip(selected = filter == "CONTRIBUTION", onClick = { filter = "CONTRIBUTION" }, label = { Text("তহবিলে জমা") })
                    FilterChip(selected = filter == "GRANT", onClick = { filter = "GRANT" }, label = { Text("অনুদান প্রদান") })
                }
            }
            if (filtered.isEmpty()) {
                item { EmptyStateCard("কল্যাণ তহবিলে কোনো লেনদেন নেই") }
            } else {
                items(filtered, key = { it.id }) { tx ->
                    val isContrib = tx.entryType == "CONTRIBUTION"
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tx.purpose, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${if (isContrib) "তহবিলে জমা" else "কল্যাণ অনুদান"} • ${BengaliFormatters.formatIsoDateBn(tx.entryDate)}${if (tx.memberName.isNotBlank()) " • ${tx.memberName}" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    BengaliFormatters.formatTaka(tx.amount, currencySymbol),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isContrib) SomitiGreenPrimary else SomitiRedError
                                )
                            }
                            Row {
                                IconButton(onClick = { editing = tx; showDialog = true }) { Icon(Icons.Rounded.Edit, contentDescription = "সম্পাদনা") }
                                IconButton(onClick = { onDeleteWelfare(tx) }) { Icon(Icons.Rounded.Delete, contentDescription = "মুছুন", tint = SomitiRedError) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        WelfareEditDialog(
            initial = editing,
            members = members,
            onDismiss = { showDialog = false },
            onSave = { onUpsertWelfare(it); showDialog = false }
        )
    }
}

@Composable
private fun WelfareEditDialog(
    initial: WelfareTransaction?,
    members: List<Member>,
    onDismiss: () -> Unit,
    onSave: (WelfareTransaction) -> Unit
) {
    var entryType by remember { mutableStateOf(initial?.entryType ?: "CONTRIBUTION") }
    var selectedMember by remember { mutableStateOf(members.firstOrNull { it.id == initial?.memberId }) }
    var amountText by remember { mutableStateOf(initial?.amount?.toLong()?.toString() ?: "") }
    var paymentMethod by remember { mutableStateOf(initial?.paymentMethod ?: "CASH") }
    var entryDate by remember { mutableStateOf(initial?.entryDate.orEmpty().ifBlank { BengaliFormatters.todayIsoDate() }) }
    var purpose by remember { mutableStateOf(initial?.purpose.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "কল্যাণ তহবিল এন্ট্রি" else "কল্যাণ এন্ট্রি সম্পাদনা", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = entryType == "CONTRIBUTION", onClick = { entryType = "CONTRIBUTION" }, label = { Text("জমা / অবদান") })
                    FilterChip(selected = entryType == "GRANT", onClick = { entryType = "GRANT" }, label = { Text("অনুদান / সাহায্য") })
                }
                OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("টাকার পরিমাণ *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = purpose, onValueChange = { purpose = it }, label = { Text("উদ্দেশ্য / বিবরণ *") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = entryDate, onValueChange = { entryDate = it }, label = { Text("তারিখ (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("সদস্য (ঐচ্ছিক)", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = selectedMember == null, onClick = { selectedMember = null }, label = { Text("সাধারণ / সদস্য ব্যতীত") })
                    members.take(20).forEach { m ->
                        FilterChip(selected = selectedMember?.id == m.id, onClick = { selectedMember = m }, label = { Text(m.name) })
                    }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SocietyConstants.PAYMENT_METHODS.forEach { pm ->
                        FilterChip(selected = paymentMethod == pm, onClick = { paymentMethod = pm }, label = { Text(BengaliFormatters.paymentMethodLabel(pm)) })
                    }
                }
            }
        },
        confirmButton = {
            val amt = amountText.toDoubleOrNull() ?: 0.0
            Button(
                enabled = amt > 0 && purpose.trim().length >= 2,
                onClick = {
                    onSave(
                        (initial ?: WelfareTransaction()).copy(
                            entryType = entryType,
                            memberId = selectedMember?.id.orEmpty(),
                            memberName = selectedMember?.name.orEmpty(),
                            memberCode = selectedMember?.memberCode.orEmpty(),
                            amount = amt,
                            paymentMethod = paymentMethod,
                            entryDate = entryDate.trim(),
                            purpose = purpose.trim()
                        )
                    )
                }
            ) { Text("সংরক্ষণ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

// ============================================================================
// 4. ব্যাংকিং ব্যবস্থাপনা (Banking Accounts & Transactions)
// ============================================================================
@Composable
fun BankingScreen(
    bankAccounts: List<BankAccountRecord>,
    bankTransactions: List<BankTransactionRecord>,
    currencySymbol: String,
    onUpsertAccount: (BankAccountRecord) -> Unit,
    onDeleteAccount: (BankAccountRecord) -> Unit,
    onRecordTransaction: (
        account: BankAccountRecord,
        entryType: String,
        amount: Double,
        entryDate: String,
        referenceNumber: String,
        description: String
    ) -> Unit,
    onDeleteTransaction: (BankTransactionRecord) -> Unit
) {
    var editingAccount by remember { mutableStateOf<BankAccountRecord?>(null) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var txTargetAccount by remember { mutableStateOf<BankAccountRecord?>(null) }

    val totalBalance = remember(bankAccounts) { bankAccounts.sumOf { it.currentBalance } }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { editingAccount = null; showAccountDialog = true }, modifier = Modifier.testTag("fab_add_bank_account")) {
                Icon(Icons.Rounded.Add, contentDescription = "নতুন ব্যাংক হিসাব")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Text("ব্যাংকিং ব্যবস্থাপনা", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
            item {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = SomitiBluePrimary.copy(alpha = 0.1f))) {
                    Column(Modifier.padding(14.dp)) {
                        Text("সকল ব্যাংক হিসাবে মোট স্থিতি (${BengaliFormatters.formatCount(bankAccounts.size)}টি হিসাব)", style = MaterialTheme.typography.labelLarge)
                        Text(BengaliFormatters.formatTaka(totalBalance, currencySymbol), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = SomitiBluePrimary)
                    }
                }
            }
            if (bankAccounts.isEmpty()) {
                item { EmptyStateCard("কোনো ব্যাংক হিসাব যোগ করা হয়নি। '+' বাটনে চাপুন।") }
            } else {
                items(bankAccounts, key = { it.id }) { acc ->
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${acc.bankName} (${acc.branchName.ifBlank { acc.accountType }})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("হিসাব নং: ${acc.accountNumber} • ${acc.accountHolderName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(BengaliFormatters.formatTaka(acc.currentBalance, currencySymbol), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = SomitiGreenPrimary)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { txTargetAccount = acc }, modifier = Modifier.weight(1f)) {
                                    Text("জমা / উত্তোলন")
                                }
                                IconButton(onClick = { editingAccount = acc; showAccountDialog = true }) { Icon(Icons.Rounded.Edit, contentDescription = "সম্পাদনা") }
                                IconButton(onClick = { onDeleteAccount(acc) }) { Icon(Icons.Rounded.Delete, contentDescription = "মুছুন", tint = SomitiRedError) }
                            }
                        }
                    }
                }
            }
            item { Text("সাম্প্রতিক ব্যাংক লেনদেন", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            if (bankTransactions.isEmpty()) {
                item { EmptyStateCard("কোনো ব্যাংক লেনদেন রেকর্ড নেই") }
            } else {
                items(bankTransactions, key = { it.id }) { tx ->
                    val isDep = tx.entryType == "DEPOSIT"
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${tx.bankName} • ${if (isDep) "ব্যাংকে জমা" else "ব্যাংক উত্তোলন"}", fontWeight = FontWeight.SemiBold)
                                Text("${BengaliFormatters.formatIsoDateBn(tx.entryDate)} • ${tx.txCode}${if (tx.referenceNumber.isNotBlank()) " • Ref: ${tx.referenceNumber}" else ""}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (tx.description.isNotBlank()) Text(tx.description, style = MaterialTheme.typography.bodySmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(BengaliFormatters.formatTaka(tx.amount, currencySymbol), fontWeight = FontWeight.Bold, color = if (isDep) SomitiGreenPrimary else SomitiRedError)
                                IconButton(onClick = { onDeleteTransaction(tx) }) { Icon(Icons.Rounded.Delete, contentDescription = "মুছুন", tint = SomitiRedError) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAccountDialog) {
        BankAccountEditDialog(
            initial = editingAccount,
            onDismiss = { showAccountDialog = false },
            onSave = { onUpsertAccount(it); showAccountDialog = false }
        )
    }

    txTargetAccount?.let { acc ->
        BankTransactionDialog(
            account = acc,
            onDismiss = { txTargetAccount = null },
            onSave = { type, amt, date, ref, desc ->
                onRecordTransaction(acc, type, amt, date, ref, desc)
                txTargetAccount = null
            }
        )
    }
}

@Composable
private fun BankAccountEditDialog(
    initial: BankAccountRecord?,
    onDismiss: () -> Unit,
    onSave: (BankAccountRecord) -> Unit
) {
    var bankName by remember { mutableStateOf(initial?.bankName.orEmpty()) }
    var branchName by remember { mutableStateOf(initial?.branchName.orEmpty()) }
    var accountNumber by remember { mutableStateOf(initial?.accountNumber.orEmpty()) }
    var holderName by remember { mutableStateOf(initial?.accountHolderName.orEmpty()) }
    var accountType by remember { mutableStateOf(initial?.accountType ?: "CURRENT") }
    var balanceText by remember { mutableStateOf((initial?.currentBalance ?: 0.0).toLong().toString()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "নতুন ব্যাংক হিসাব" else "ব্যাংক হিসাব সম্পাদনা", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = bankName, onValueChange = { bankName = it }, label = { Text("ব্যাংকের নাম *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = branchName, onValueChange = { branchName = it }, label = { Text("শাখার নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = accountNumber, onValueChange = { accountNumber = it }, label = { Text("হিসাব নম্বর *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = holderName, onValueChange = { holderName = it }, label = { Text("হিসাবধারীর নাম *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("CURRENT", "SAVINGS", "FDR").forEach { t ->
                        FilterChip(selected = accountType == t, onClick = { accountType = t }, label = { Text(t) })
                    }
                }
                OutlinedTextField(value = balanceText, onValueChange = { balanceText = it }, label = { Text("বর্তমান ব্যালেন্স") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("নোট") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = bankName.trim().length >= 2 && accountNumber.trim().length >= 4 && holderName.trim().length >= 2,
                onClick = {
                    onSave(
                        (initial ?: BankAccountRecord()).copy(
                            bankName = bankName.trim(),
                            branchName = branchName.trim(),
                            accountNumber = accountNumber.trim(),
                            accountHolderName = holderName.trim(),
                            accountType = accountType,
                            currentBalance = balanceText.toDoubleOrNull() ?: 0.0,
                            notes = notes.trim()
                        )
                    )
                }
            ) { Text("সংরক্ষণ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

@Composable
private fun BankTransactionDialog(
    account: BankAccountRecord,
    onDismiss: () -> Unit,
    onSave: (entryType: String, amount: Double, entryDate: String, ref: String, desc: String) -> Unit
) {
    var entryType by remember { mutableStateOf("DEPOSIT") }
    var amountText by remember { mutableStateOf("") }
    var entryDate by remember { mutableStateOf(BengaliFormatters.todayIsoDate()) }
    var refNo by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${account.bankName} — লেনদেন", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = entryType == "DEPOSIT", onClick = { entryType = "DEPOSIT" }, label = { Text("জমা (Deposit)") })
                    FilterChip(selected = entryType == "WITHDRAWAL", onClick = { entryType = "WITHDRAWAL" }, label = { Text("উত্তোলন (Withdraw)") })
                }
                OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("টাকার পরিমাণ *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = entryDate, onValueChange = { entryDate = it }, label = { Text("তারিখ (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = refNo, onValueChange = { refNo = it }, label = { Text("চেক / রেফারেন্স নম্বর") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("বিবরণ") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            val amt = amountText.toDoubleOrNull() ?: 0.0
            Button(
                enabled = amt > 0.0,
                onClick = { onSave(entryType, amt, entryDate.trim(), refNo.trim(), desc.trim()) }
            ) { Text("নিশ্চিত করুন") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}
