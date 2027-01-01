package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.LoanRecord
import com.example.data.Member
import com.example.data.SavingsLoanReconciliation
import com.example.data.SavingsTransaction
import com.example.data.SocietyConstants
import com.example.data.SocietySettings
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.ui.theme.SomitiSkyBlue
import com.example.util.BengaliFormatters
import com.example.util.PhoneAndInputValidator
import com.example.util.ReportExporter
import com.example.util.SavingsSummaryCalculator
import com.example.util.SavingsTermHelper
import com.example.util.SavingsTermType

@Composable
fun SavingsScreen(
    settings: SocietySettings,
    members: List<Member>,
    transactions: List<SavingsTransaction>,
    isAdmin: Boolean,
    isBusy: Boolean = false,
    loans: List<LoanRecord> = emptyList(),
    onNavigateLoans: (() -> Unit)? = null,
    openDepositImmediately: Boolean = false,
    onConsumeOpenDeposit: () -> Unit = {},
    openWithdrawalImmediately: Boolean = false,
    onConsumeOpenWithdrawal: () -> Unit = {},
    onRecordTransaction: (
        member: Member,
        type: String,
        amount: Double,
        paymentMethod: String,
        depositDate: String,
        description: String,
        customTransactionCode: String,
        savingsType: String,
        durationCount: Int,
        startDate: String,
        endDate: String,
        onResult: (Boolean, String?) -> Unit
    ) -> Unit,
    onEditTransaction: (
        existingTx: SavingsTransaction,
        newMember: Member,
        newType: String,
        newAmount: Double,
        newPaymentMethod: String,
        newDepositDate: String,
        newTransactionCode: String,
        newDescription: String,
        newSavingsType: String,
        newDurationCount: Int,
        newStartDate: String,
        newEndDate: String,
        onResult: (Boolean, String?) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteTransaction: (
        tx: SavingsTransaction,
        onResult: (Boolean, String?) -> Unit
    ) -> Unit = { _, _ -> },
    onReverseOnlineTransaction: (
        tx: SavingsTransaction,
        reversalAmount: Double,
        reason: String,
        onResult: (Boolean, String?) -> Unit
    ) -> Unit = { _, _, _, _ -> },
    onExportMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val currency = settings.currencySymbol
    val todayIso = remember { BengaliFormatters.todayIsoDate() }

    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("ALL") }
    var methodFilter by remember { mutableStateOf("ALL") }
    var showDepositDialog by remember { mutableStateOf(false) }
    var dialogInitialType by remember { mutableStateOf("DEPOSIT") }
    var editingTx by remember { mutableStateOf<SavingsTransaction?>(null) }
    var deletingTx by remember { mutableStateOf<SavingsTransaction?>(null) }
    var reversingTx by remember { mutableStateOf<SavingsTransaction?>(null) }
    var adminActionSubmitting by remember { mutableStateOf(false) }
    var adminActionError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(openDepositImmediately, openWithdrawalImmediately) {
        if (openDepositImmediately && isAdmin) {
            dialogInitialType = "DEPOSIT"
            showDepositDialog = true
            onConsumeOpenDeposit()
        } else if (openWithdrawalImmediately && isAdmin) {
            dialogInitialType = "WITHDRAWAL"
            typeFilter = "WITHDRAWAL"
            showDepositDialog = true
            onConsumeOpenWithdrawal()
        }
    }

    val effectiveTransactions = remember(transactions, isAdmin, members) {
        val scoped = if (isAdmin) {
            transactions
        } else {
            val own = members.singleOrNull()
            if (own == null) {
                emptyList()
            } else {
                transactions.filter { tx ->
                    (own.id.isNotBlank() && tx.memberId == own.id) ||
                        (own.userId.isNotBlank() && tx.memberUserId == own.userId)
                }
            }
        }
        SavingsSummaryCalculator.deduplicateTransactions(scoped)
    }

    val summary = remember(effectiveTransactions, todayIso) {
        SavingsSummaryCalculator.calculate(effectiveTransactions, todayIso)
    }
    val perMemberTotals = remember(effectiveTransactions) {
        SavingsSummaryCalculator.calculatePerMemberNetTotals(effectiveTransactions)
    }
    val totalDeposits = summary.totalDeposits
    val totalWithdrawals = summary.totalWithdrawals
    val netSavings = summary.netSavings

    val filtered = remember(effectiveTransactions, searchQuery, typeFilter, methodFilter) {
        effectiveTransactions.filter { tx ->
            val matchesType = typeFilter == "ALL" || tx.type == typeFilter
            val matchesMethod = methodFilter == "ALL" || tx.paymentMethod == methodFilter
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                tx.memberName.lowercase().contains(q) ||
                tx.memberCode.lowercase().contains(q) ||
                tx.transactionCode.lowercase().contains(q) ||
                tx.description.lowercase().contains(q)
            matchesType && matchesMethod && matchesQuery
        }
    }

    fun buildSavingsReportTable(): ReportExporter.ReportTable = ReportExporter.ReportTable(
        titleBn = "সঞ্চয় লেনদেন রিপোর্ট",
        subtitle = "তারিখ: ${BengaliFormatters.formatIsoDateBn(todayIso)}",
        societyNameBn = settings.societyNameBn,
        societyNameEn = settings.societyNameEn,
        summaryLines = buildList {
            add("মোট সঞ্চয় জমা" to BengaliFormatters.formatTaka(summary.totalDeposits, currency))
            if (isAdmin) {
                add("মোট জমা লেনদেনের সংখ্যা" to "${BengaliFormatters.formatCount(summary.depositCount)}টি")
                add("আজকের মোট জমা" to BengaliFormatters.formatTaka(summary.todayDeposits, currency))
            }
            add("মোট সঞ্চয় উত্তোলন" to BengaliFormatters.formatTaka(summary.totalWithdrawals, currency))
            add("নিট সঞ্চয় ব্যালেন্স" to BengaliFormatters.formatTaka(summary.netSavings, currency))
            add("মোট লেনদেন সংখ্যা" to BengaliFormatters.formatCount(filtered.size))
        },
        headers = listOf("আইডি", "সদস্য", "ধরন", "মাধ্যম", "তারিখ", "পরিমাণ"),
        rows = filtered.map { tx ->
            listOf(
                tx.transactionCode,
                "${tx.memberName} (${tx.memberCode})",
                BengaliFormatters.txTypeLabel(tx.type),
                BengaliFormatters.paymentMethodLabel(tx.paymentMethod),
                tx.depositDate,
                BengaliFormatters.formatTaka(tx.amount, currency)
            )
        }
    )

    Scaffold(
        floatingActionButton = {
            if (isAdmin) {
                FloatingActionButton(
                    onClick = {
                        dialogInitialType = "DEPOSIT"
                        showDepositDialog = true
                    },
                    containerColor = SomitiBluePrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("fab_add_savings")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "সঞ্চয় এন্ট্রি")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "সঞ্চয়",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = SomitiBlueDeep,
                        modifier = Modifier.testTag("savings_page_title")
                    )
                    Text(
                        text = if (isAdmin) {
                            "সকল সদস্যের সঞ্চয় সারাংশ ও লেনদেন লেজার"
                        } else {
                            "আপনার ব্যক্তিগত সঞ্চয় হিসাব ও লেনদেন"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("savings_total_summary_card"),
                    shape = RoundedCornerShape(18.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(listOf(SomitiBlueDeep, SomitiBluePrimary, SomitiSkyBlue)))
                            .padding(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (isAdmin) "সকল সদস্যের মোট সঞ্চয়" else "আমার বর্তমান সঞ্চয় ব্যালেন্স",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White.copy(alpha = 0.88f)
                                    )
                                    Text(
                                        text = BengaliFormatters.formatTaka(netSavings, currency),
                                        style = MaterialTheme.typography.headlineLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.testTag("savings_summary_net_amount")
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = if (isAdmin) "সকল সদস্য" else "শুধু আমার",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            if (isAdmin) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SavingsSummaryMetricTile(
                                        label = "সকল সদস্যের মোট সঞ্চয়",
                                        value = BengaliFormatters.formatTaka(summary.netSavings, currency),
                                        modifier = Modifier.weight(1f).testTag("summary_admin_total_savings")
                                    )
                                    SavingsSummaryMetricTile(
                                        label = "মোট জমার পরিমাণ",
                                        value = BengaliFormatters.formatTaka(summary.totalDeposits, currency),
                                        modifier = Modifier.weight(1f).testTag("summary_admin_total_deposits")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SavingsSummaryMetricTile(
                                        label = "মোট উত্তোলনের পরিমাণ",
                                        value = BengaliFormatters.formatTaka(summary.totalWithdrawals, currency),
                                        modifier = Modifier.weight(1f).testTag("summary_admin_total_withdrawals")
                                    )
                                    SavingsSummaryMetricTile(
                                        label = "বর্তমান নিট সঞ্চয়",
                                        value = BengaliFormatters.formatTaka(summary.netSavings, currency),
                                        modifier = Modifier.weight(1f).testTag("summary_admin_net_savings")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SavingsSummaryMetricTile(
                                        label = "মোট জমা লেনদেনের সংখ্যা",
                                        value = "${BengaliFormatters.formatCount(summary.depositCount)} টি",
                                        modifier = Modifier.weight(1f).testTag("summary_admin_deposit_count")
                                    )
                                    SavingsSummaryMetricTile(
                                        label = "আজকের মোট জমা",
                                        value = BengaliFormatters.formatTaka(summary.todayDeposits, currency),
                                        modifier = Modifier.weight(1f).testTag("summary_admin_today_deposits")
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SavingsSummaryMetricTile(
                                        label = "মোট সঞ্চয়",
                                        value = BengaliFormatters.formatTaka(summary.netSavings, currency),
                                        modifier = Modifier.weight(1f).testTag("summary_member_total_savings")
                                    )
                                    SavingsSummaryMetricTile(
                                        label = "মোট জমা",
                                        value = BengaliFormatters.formatTaka(summary.totalDeposits, currency),
                                        modifier = Modifier.weight(1f).testTag("summary_member_total_deposits")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SavingsSummaryMetricTile(
                                        label = "মোট উত্তোলন",
                                        value = BengaliFormatters.formatTaka(summary.totalWithdrawals, currency),
                                        modifier = Modifier.weight(1f).testTag("summary_member_total_withdrawals")
                                    )
                                    SavingsSummaryMetricTile(
                                        label = "বর্তমান সঞ্চয় ব্যালেন্স",
                                        value = BengaliFormatters.formatTaka(summary.netSavings, currency),
                                        modifier = Modifier.weight(1f).testTag("summary_member_current_balance")
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val res = ReportExporter.exportPdfAndShare(context, "savings_report", buildSavingsReportTable())
                                        onExportMessage(if (res.isSuccess) "PDF রিপোর্ট তৈরি হয়েছে!" else "PDF এক্সপোর্ট ব্যর্থ হয়েছে।")
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    modifier = Modifier.testTag("export_savings_pdf")
                                ) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("PDF", style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val res = ReportExporter.exportExcelCsvAndShare(context, "savings_report", buildSavingsReportTable())
                                        onExportMessage(if (res.isSuccess) "Excel (.csv) রিপোর্ট তৈরি হয়েছে!" else "Excel এক্সপোর্ট ব্যর্থ হয়েছে।")
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    modifier = Modifier.testTag("export_savings_excel")
                                ) {
                                    Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Excel", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            if (!isAdmin && loans.isNotEmpty()) {
                val activeLoans = loans.filter { it.status in listOf("APPROVED", "ACTIVE", "OVERDUE") }
                val totalLoanRemaining = activeLoans.sumOf { it.remainingBalance }
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = onNavigateLoans != null) { onNavigateLoans?.invoke() }
                            .testTag("savings_loan_summary_card"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f))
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
                                Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = SomitiBlueDeep)
                                Column {
                                    Text(
                                        text = "আমার ঋণ সংক্ষিপ্ত বিবরণ (${BengaliFormatters.formatCount(activeLoans.size)}টি সক্রিয়)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "মোট বকেয়া: ${BengaliFormatters.formatTaka(totalLoanRemaining, currency)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (onNavigateLoans != null) {
                                Text(
                                    text = "ঋণ দেখুন →",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SomitiBluePrimary
                                )
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SomitiSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "Transaction ID, সদস্যের নাম বা বিবরণ খুঁজুন...",
                        tag = "savings_search_input"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("ALL" to "সকল", "DEPOSIT" to "জমা", "WITHDRAWAL" to "উত্তোলন").forEach { (k, lbl) ->
                            FilterChip(
                                selected = typeFilter == k,
                                onClick = { typeFilter = k },
                                label = { Text(lbl) }
                            )
                        }
                        SocietyConstants.PAYMENT_METHODS.forEach { method ->
                            FilterChip(
                                selected = methodFilter == method,
                                onClick = { methodFilter = if (methodFilter == method) "ALL" else method },
                                label = { Text(BengaliFormatters.paymentMethodLabel(method)) }
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Savings,
                        title = "কোনো সঞ্চয় লেনদেন নেই",
                        subtitle = if (isAdmin) "সদস্যদের সঞ্চয় জমা বা উত্তোলন রেকর্ড করতে '+' বাটনে ট্যাপ করুন।" else "আপনার কোনো সঞ্চয় লেনদেন এখনও রেকর্ড হয়নি।"
                    )
                }
            } else {
                items(filtered, key = { it.id }) { tx ->
                    val isMfsBacked = SavingsLoanReconciliation.isOnlineMfsBackedSavings(
                        transactionCode = tx.transactionCode,
                        paymentRecordId = tx.paymentRecordId
                    )
                    var menuExpanded by remember(tx.id) { mutableStateOf(false) }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${tx.memberName} (${tx.memberCode})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${tx.transactionCode} • ${BengaliFormatters.formatIsoDateBn(tx.depositDate)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val termBadge = SavingsTermHelper.formatTypeAndDurationBn(tx)
                                    if (termBadge != null) {
                                        val dispStart = SavingsTermHelper.resolveDisplayStartDate(tx)
                                        val dispEnd = SavingsTermHelper.resolveDisplayEndDate(tx)
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                            modifier = Modifier
                                                .padding(top = 3.dp)
                                                .testTag("savings_card_term_${tx.transactionCode}")
                                        ) {
                                            Text(
                                                text = termBadge,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        if (dispStart.isNotBlank() && dispEnd.isNotBlank()) {
                                            Text(
                                                text = "মেয়াদ: ${BengaliFormatters.formatIsoDateBn(dispStart)} → ${BengaliFormatters.formatIsoDateBn(dispEnd)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.testTag("savings_card_dates_${tx.transactionCode}")
                                            )
                                        }
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    val memberTotalSavings = SavingsSummaryCalculator.resolveMemberNetTotal(tx, perMemberTotals)
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "${if (tx.type == "DEPOSIT") "+" else "-"}${BengaliFormatters.formatTaka(tx.amount, currency)}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (tx.type == "DEPOSIT") SomitiGreenPrimary else SomitiRedError
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        StatusPill(
                                            text = BengaliFormatters.paymentMethodLabel(tx.paymentMethod),
                                            statusKey = tx.type
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            text = "মোট সঞ্চয়: ${BengaliFormatters.formatTaka(memberTotalSavings, currency)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.testTag("savings_card_member_total_${tx.transactionCode}")
                                        )
                                    }
                                    if (isAdmin) {
                                        Box {
                                            IconButton(
                                                onClick = { menuExpanded = true },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("savings_more_menu_${tx.transactionCode}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.MoreVert,
                                                    contentDescription = "সঞ্চয় অ্যাকশন মেনু"
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = menuExpanded,
                                                onDismissRequest = { menuExpanded = false }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("সম্পাদনা করুন") },
                                                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                                    onClick = {
                                                        menuExpanded = false
                                                        adminActionError = null
                                                        adminActionSubmitting = false
                                                        editingTx = tx
                                                    },
                                                    modifier = Modifier.testTag("savings_edit_menu_${tx.transactionCode}")
                                                )
                                                if (isMfsBacked) {
                                                    DropdownMenuItem(
                                                        text = { Text("রিভার্স / সমন্বয় করুন") },
                                                        leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null) },
                                                        onClick = {
                                                            menuExpanded = false
                                                            adminActionError = null
                                                            adminActionSubmitting = false
                                                            reversingTx = tx
                                                        },
                                                        modifier = Modifier.testTag("savings_reverse_menu_${tx.transactionCode}")
                                                    )
                                                } else {
                                                    DropdownMenuItem(
                                                        text = { Text("মুছে ফেলুন", color = SomitiRedError) },
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Rounded.DeleteOutline,
                                                                contentDescription = null,
                                                                tint = SomitiRedError
                                                            )
                                                        },
                                                        onClick = {
                                                            menuExpanded = false
                                                            adminActionError = null
                                                            adminActionSubmitting = false
                                                            deletingTx = tx
                                                        },
                                                        modifier = Modifier.testTag("savings_delete_menu_${tx.transactionCode}")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (tx.description.isNotBlank()) {
                                Text(
                                    text = tx.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "এন্ট্রি করেছেন: ${tx.recordedByName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (isMfsBacked) {
                                    Text(
                                        text = "অনলাইন MFS রেকর্ড",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showDepositDialog && isAdmin) {
        var depositSubmitting by remember { mutableStateOf(false) }
        var depositError by remember { mutableStateOf<String?>(null) }
        SavingsTransactionDialog(
            members = members.filter { it.status == "ACTIVE" }.ifEmpty { members },
            currencySymbol = currency,
            initialTxType = dialogInitialType,
            isSubmitting = depositSubmitting || isBusy,
            serverError = depositError,
            onClearServerError = { depositError = null },
            onDismiss = {
                if (!depositSubmitting) {
                    depositError = null
                    showDepositDialog = false
                }
            },
            onSubmit = { member, type, amount, method, date, desc, customCode, sType, durCount, sDate, eDate ->
                if (depositSubmitting) return@SavingsTransactionDialog
                depositSubmitting = true
                depositError = null
                onRecordTransaction(
                    member,
                    type,
                    amount,
                    method,
                    date,
                    desc,
                    customCode,
                    sType,
                    durCount,
                    sDate,
                    eDate
                ) { ok, err ->
                    depositSubmitting = false
                    if (ok) {
                        depositError = null
                        showDepositDialog = false
                    } else {
                        depositError = err ?: "সঞ্চয় সংরক্ষণ করা যায়নি। পুনরায় চেষ্টা করুন।"
                    }
                }
            }
        )
    }

    if (isAdmin) {
        editingTx?.let { tx ->
            EditSavingsTransactionDialog(
                tx = tx,
                members = members,
                currencySymbol = currency,
                isSubmitting = adminActionSubmitting || isBusy,
                serverError = adminActionError,
                onClearError = { adminActionError = null },
                onDismiss = {
                    if (!adminActionSubmitting) {
                        adminActionError = null
                        editingTx = null
                    }
                },
                onSave = { newMember, newType, newAmount, newMethod, newDate, newCode, newDesc, newSavingsType, newDurationCount, newStartDate, newEndDate ->
                    adminActionSubmitting = true
                    adminActionError = null
                    onEditTransaction(
                        tx,
                        newMember,
                        newType,
                        newAmount,
                        newMethod,
                        newDate,
                        newCode,
                        newDesc,
                        newSavingsType,
                        newDurationCount,
                        newStartDate,
                        newEndDate
                    ) { ok, err ->
                        adminActionSubmitting = false
                        if (ok) {
                            editingTx = null
                        } else {
                            adminActionError = err ?: "সম্পাদনা ব্যর্থ হয়েছে।"
                        }
                    }
                }
            )
        }

        deletingTx?.let { tx ->
            val currentMemberSavings = members.firstOrNull { it.id == tx.memberId }?.totalSavings
            DeleteSavingsConfirmDialog(
                tx = tx,
                memberCurrentSavings = currentMemberSavings,
                currencySymbol = currency,
                isSubmitting = adminActionSubmitting || isBusy,
                serverError = adminActionError,
                onDismiss = {
                    if (!adminActionSubmitting) {
                        adminActionError = null
                        deletingTx = null
                    }
                },
                onConfirmDelete = {
                    adminActionSubmitting = true
                    adminActionError = null
                    onDeleteTransaction(tx) { ok, err ->
                        adminActionSubmitting = false
                        if (ok) {
                            deletingTx = null
                        } else {
                            adminActionError = err ?: "মুছে ফেলা যায়নি।"
                        }
                    }
                }
            )
        }

        reversingTx?.let { tx ->
            ReverseOnlineSavingsDialog(
                tx = tx,
                currencySymbol = currency,
                isSubmitting = adminActionSubmitting || isBusy,
                serverError = adminActionError,
                onClearError = { adminActionError = null },
                onDismiss = {
                    if (!adminActionSubmitting) {
                        adminActionError = null
                        reversingTx = null
                    }
                },
                onConfirmReverse = { revAmount, reason ->
                    adminActionSubmitting = true
                    adminActionError = null
                    onReverseOnlineTransaction(tx, revAmount, reason) { ok, err ->
                        adminActionSubmitting = false
                        if (ok) {
                            reversingTx = null
                        } else {
                            adminActionError = err ?: "সমন্বয় ব্যর্থ হয়েছে।"
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun SavingsTransactionDialog(
    members: List<Member>,
    currencySymbol: String,
    initialTxType: String = "DEPOSIT",
    isSubmitting: Boolean = false,
    serverError: String? = null,
    onClearServerError: () -> Unit = {},
    onDismiss: () -> Unit,
    onSubmit: (
        member: Member,
        type: String,
        amount: Double,
        paymentMethod: String,
        depositDate: String,
        description: String,
        customTransactionCode: String,
        savingsType: String,
        durationCount: Int,
        startDate: String,
        endDate: String
    ) -> Unit
) {
    var selectedMember by remember { mutableStateOf(members.firstOrNull()) }
    var memberMenuExpanded by remember { mutableStateOf(false) }
    var txType by remember(initialTxType) { mutableStateOf(initialTxType) }
    var amountText by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf("CASH") }
    var depositDate by remember { mutableStateOf(BengaliFormatters.todayIsoDate()) }
    var selectedSavingsType by remember { mutableStateOf(SavingsTermType.MONTHLY.code) }
    var durationText by remember { mutableStateOf("") }
    var customTransactionCode by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val displayError = error ?: serverError

    val normalizedStartDate = SavingsTermHelper.normalizeIsoDate(depositDate)
    val startDateValid = SavingsTermHelper.isValidIsoDate(normalizedStartDate)
    val parsedDuration = SavingsTermHelper.parsePositiveDuration(durationText)
    val computedEndDate = if (txType == "DEPOSIT" && parsedDuration != null && startDateValid) {
        SavingsTermHelper.calculateEndDate(normalizedStartDate, selectedSavingsType, parsedDuration)
    } else {
        ""
    }
    val selectedTermEnum = SavingsTermType.fromCodeOrNull(selectedSavingsType) ?: SavingsTermType.MONTHLY

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("নতুন সঞ্চয় লেনদেন", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = txType == "DEPOSIT",
                        onClick = { txType = "DEPOSIT"; error = null; onClearServerError() },
                        label = { Text("সঞ্চয় জমা") }
                    )
                    FilterChip(
                        selected = txType == "WITHDRAWAL",
                        onClick = { txType = "WITHDRAWAL"; error = null; onClearServerError() },
                        label = { Text("সঞ্চয় উত্তোলন") }
                    )
                }

                Box {
                    OutlinedTextField(
                        value = selectedMember?.let { "${it.name} (${it.memberCode}) - ${BengaliFormatters.formatTaka(it.totalSavings, currencySymbol)}" }
                            ?: "সদস্য নির্বাচন করুন",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("সদস্য নির্বাচন *") },
                        trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { memberMenuExpanded = true }
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable { memberMenuExpanded = true }
                    )
                    DropdownMenu(
                        expanded = memberMenuExpanded,
                        onDismissRequest = { memberMenuExpanded = false }
                    ) {
                        members.forEach { m ->
                            DropdownMenuItem(
                                text = {
                                    Text("${m.name} (${m.memberCode}) • ${BengaliFormatters.formatTaka(m.totalSavings, currencySymbol)}")
                                },
                                onClick = {
                                    selectedMember = m
                                    memberMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; error = null; onClearServerError() },
                    label = { Text("টাকার পরিমাণ ($currencySymbol) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("savings_amount_input")
                )

                if (txType == "DEPOSIT") {
                    Text(
                        text = "সঞ্চয়ের ধরন *",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SavingsTermType.entries.forEach { termOption ->
                            FilterChip(
                                selected = selectedSavingsType == termOption.code,
                                onClick = {
                                    selectedSavingsType = termOption.code
                                    error = null
                                    onClearServerError()
                                },
                                label = { Text(termOption.labelBn) },
                                modifier = Modifier.testTag("savings_type_${termOption.code.lowercase()}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = durationText,
                        onValueChange = { raw ->
                            val filteredDigits = raw.filter { ch -> ch in '0'..'9' || ch in '০'..'৯' }
                            durationText = filteredDigits
                            error = null
                            onClearServerError()
                        },
                        label = { Text(selectedTermEnum.inputLabelBn) },
                        placeholder = { Text(selectedTermEnum.placeholderBn) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("savings_duration_input")
                    )
                }

                Text("পেমেন্ট মাধ্যম", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SocietyConstants.PAYMENT_METHODS.forEach { method ->
                        FilterChip(
                            selected = paymentMethod == method,
                            onClick = { paymentMethod = method },
                            label = { Text(BengaliFormatters.paymentMethodLabel(method)) }
                        )
                    }
                }

                OutlinedTextField(
                    value = depositDate,
                    onValueChange = { depositDate = it; error = null; onClearServerError() },
                    label = {
                        Text(
                            if (txType == "DEPOSIT") "শুরুর তারিখ (YYYY-MM-DD) *" else "তারিখ (YYYY-MM-DD)"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("savings_start_date_input")
                )

                if (txType == "DEPOSIT" && parsedDuration != null && computedEndDate.isNotBlank()) {
                    val previewSummary = SavingsTermHelper.formatTypeAndDurationBn(selectedSavingsType, parsedDuration)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("savings_end_date_preview")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (previewSummary != null) {
                                Text(
                                    text = "সঞ্চয়ের ধরন ও মেয়াদ: $previewSummary",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Text(
                                text = "শুরু: ${BengaliFormatters.formatIsoDateBn(normalizedStartDate)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "শেষের তারিখ: ${BengaliFormatters.formatIsoDateBn(computedEndDate)} ($computedEndDate)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = customTransactionCode,
                    onValueChange = { customTransactionCode = it; error = null },
                    label = { Text("কাস্টম Transaction ID (ঐচ্ছিক, খালি রাখলে অটো)") },
                    placeholder = { Text("উদাঃ SAV-2026-0099") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("savings_custom_tx_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("বিবরণ / মন্তব্য") },
                    modifier = Modifier.fillMaxWidth()
                )

                if (displayError != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = displayError,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    onClearServerError()
                    val m = selectedMember
                    val amt = PhoneAndInputValidator.parseLocalizedDouble(amountText)
                    val cleanDate = SavingsTermHelper.normalizeIsoDate(depositDate)
                    when {
                        m == null -> error = "অনুগ্রহ করে একজন সদস্য নির্বাচন করুন।"
                        amt == null || amt <= 0 -> error = "সঠিক টাকার পরিমাণ লিখুন।"
                        txType == "WITHDRAWAL" && amt > m.totalSavings ->
                            error = "সদস্যের বর্তমান ব্যালেন্সের (${BengaliFormatters.formatTaka(m.totalSavings, currencySymbol)}) বেশি উত্তোলন সম্ভব নয়।"
                        txType == "DEPOSIT" && parsedDuration == null ->
                            error = "মেয়াদের জন্য ১ বা তার বেশি ধনাত্মক পূর্ণসংখ্যা লিখুন।"
                        txType == "DEPOSIT" && !SavingsTermHelper.isValidIsoDate(cleanDate) ->
                            error = "সঠিক শুরুর তারিখ লিখুন (YYYY-MM-DD)।"
                        else -> {
                            error = null
                            if (txType == "DEPOSIT" && parsedDuration != null) {
                                val endIso = SavingsTermHelper.calculateEndDate(cleanDate, selectedSavingsType, parsedDuration)
                                onSubmit(
                                    m,
                                    txType,
                                    amt,
                                    paymentMethod,
                                    cleanDate,
                                    description.trim(),
                                    customTransactionCode.trim(),
                                    selectedSavingsType,
                                    parsedDuration,
                                    cleanDate,
                                    endIso
                                )
                            } else {
                                onSubmit(
                                    m,
                                    txType,
                                    amt,
                                    paymentMethod,
                                    cleanDate.ifBlank { BengaliFormatters.todayIsoDate() },
                                    description.trim(),
                                    customTransactionCode.trim(),
                                    "",
                                    0,
                                    "",
                                    ""
                                )
                            }
                        }
                    }
                },
                modifier = Modifier.testTag("savings_save_button")
            ) {
                Text(if (isSubmitting) "সংরক্ষণ হচ্ছে..." else "সংরক্ষণ করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("বাতিল") }
        }
    )
}

@Composable
private fun SavingsSummaryMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.14f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 2
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

