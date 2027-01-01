package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.LoanRecord
import com.example.data.LoanRepayment
import com.example.data.Member
import com.example.data.SocietyConstants
import com.example.data.SocietySettings
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiEmeraldDark
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters
import com.example.util.PhoneAndInputValidator
import kotlin.math.roundToLong

@Composable
fun LoansScreen(
    settings: SocietySettings,
    members: List<Member>,
    currentMember: Member?,
    loans: List<LoanRecord>,
    repayments: List<LoanRepayment>,
    isAdmin: Boolean,
    isBusy: Boolean = false,
    onCreateLoan: (
        member: Member,
        principal: Double,
        interestRate: Double,
        durationMonths: Int,
        purpose: String,
        remarks: String,
        initialStatus: String,
        policyNumber: String,
        disbursementMethod: String,
        disbursementReference: String,
        disbursementDate: String,
        endDate: String,
        disbursementRemarks: String,
        onResult: (Boolean, String?) -> Unit
    ) -> Unit,
    onUpdateLoanStatus: (
        loan: LoanRecord,
        newStatus: String,
        remarks: String,
        disbursementMethod: String,
        disbursementReference: String,
        disbursementDate: String,
        endDate: String,
        disbursementRemarks: String,
        policyNumber: String
    ) -> Unit,
    onRecordRepayment: (
        loan: LoanRecord,
        amount: Double,
        method: String,
        date: String,
        remarks: String,
        customRepaymentCode: String,
        onResult: (Boolean, String?) -> Unit
    ) -> Unit,
    onConfirmLoanReceipt: (LoanRecord) -> Unit = {},
    onNavigateSavings: (() -> Unit)? = null,
    openCreateImmediately: Boolean = false,
    onConsumeOpenCreate: () -> Unit = {},
    openRepaymentImmediately: Boolean = false,
    onConsumeOpenRepayment: () -> Unit = {},
    initialStatusFilter: String = "ALL",
    onUpdateLoanInstallment: (loan: LoanRecord, newMonthlyInstallment: Double, newRemainingBalance: Double) -> Unit = { _, _, _ -> },
    onEditLoan: (
        existingLoan: LoanRecord,
        newMember: Member,
        principalAmount: Double,
        interestRate: Double,
        durationMonths: Int,
        customMonthlyInstallment: Double?,
        purpose: String,
        remarks: String,
        newStatus: String,
        policyNumber: String,
        disbursementMethod: String,
        disbursementReference: String,
        disbursementDate: String,
        endDate: String,
        disbursementRemarks: String,
        onResult: (Boolean, String?) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteLoan: (
        loan: LoanRecord,
        onResult: (Boolean, String?) -> Unit
    ) -> Unit = { _, _ -> },
    onCancelLoanSafely: (
        loan: LoanRecord,
        reason: String,
        onResult: (Boolean, String?) -> Unit
    ) -> Unit = { _, _, _ -> }
) {
    val currency = settings.currencySymbol
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember(initialStatusFilter) { mutableStateOf(initialStatusFilter) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var isSubmittingCreate by remember { mutableStateOf(false) }
    var createSubmitError by remember { mutableStateOf<String?>(null) }
    var disbursingLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var repayingLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var inspectingLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var editingInstallmentLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var editingFullLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var deletingLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var safeCancellingLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var adminLoanSubmitting by remember { mutableStateOf(false) }
    var adminLoanError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(openCreateImmediately, openRepaymentImmediately) {
        if (openCreateImmediately) {
            createSubmitError = null
            isSubmittingCreate = false
            showCreateDialog = true
            onConsumeOpenCreate()
        } else if (openRepaymentImmediately && isAdmin) {
            statusFilter = "ACTIVE"
            val candidate = loans.firstOrNull { it.status in listOf("APPROVED", "ACTIVE", "OVERDUE") && it.remainingBalance > 0 }
            if (candidate != null) {
                repayingLoan = candidate
            }
            onConsumeOpenRepayment()
        }
    }

    val filteredLoans = remember(loans, repayments, searchQuery, statusFilter) {
        loans.filter { l ->
            val matchesStatus = statusFilter == "ALL" || l.status == statusFilter
            val q = searchQuery.trim().lowercase()
            val matchesSearch = q.isEmpty() ||
                l.memberName.lowercase().contains(q) ||
                l.loanCode.lowercase().contains(q) ||
                l.policyNumber.lowercase().contains(q) ||
                l.purpose.lowercase().contains(q) ||
                repayments.any { r -> r.loanId == l.id && r.repaymentCode.lowercase().contains(q) }
            matchesStatus && matchesSearch
        }
    }

    val totalDistributed = remember(loans) {
        loans.filter { it.status in listOf("APPROVED", "ACTIVE", "OVERDUE", "COMPLETED") }.sumOf { it.principalAmount }
    }
    val totalOutstanding = remember(loans) {
        loans.filter { it.status in listOf("APPROVED", "ACTIVE", "OVERDUE") }.sumOf { it.remainingBalance }
    }

    Scaffold(
        floatingActionButton = {
            if (isAdmin || settings.allowMemberLoanRequests) {
                FloatingActionButton(
                    onClick = {
                        createSubmitError = null
                        isSubmittingCreate = false
                        showCreateDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("fab_add_loan")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "নতুন ঋণ আবেদন")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isAdmin) "ঋণ ব্যবস্থাপনা" else "আমার ঋণ তালিকা",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Card(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("মোট ঋণ বিতরণ", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    BengaliFormatters.formatTaka(totalDistributed, currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Card(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("মোট বকেয়া ঋণ", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    BengaliFormatters.formatTaka(totalOutstanding, currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }

                    if (!isAdmin && currentMember != null) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = onNavigateSavings != null) { onNavigateSavings?.invoke() }
                                .testTag("loans_member_savings_card"),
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
                                    Icon(Icons.Rounded.Savings, contentDescription = null, tint = SomitiBluePrimary)
                                    Column {
                                        Text("আমার সঞ্চয় ব্যালেন্স", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = BengaliFormatters.formatTaka(currentMember.totalSavings, currency),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = SomitiBluePrimary
                                        )
                                    }
                                }
                                if (onNavigateSavings != null) {
                                    Text(
                                        text = "সঞ্চয় দেখুন →",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = SomitiBluePrimary
                                    )
                                }
                            }
                        }
                    }

                    SomitiSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "ঋণ আইডি, পলিসি নং, কিস্তি আইডি বা সদস্য খুঁজুন...",
                        tag = "loan_search_input"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = statusFilter == "ALL",
                            onClick = { statusFilter = "ALL" },
                            label = { Text("সকল") }
                        )
                        SocietyConstants.LOAN_STATUSES.forEach { st ->
                            FilterChip(
                                selected = statusFilter == st,
                                onClick = { statusFilter = st },
                                label = { Text(BengaliFormatters.loanStatusLabel(st)) }
                            )
                        }
                    }
                }
            }

            if (filteredLoans.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.AccountBalance,
                        title = "কোনো ঋণের রেকর্ড নেই",
                        subtitle = "নতুন ঋণের আবেদন করতে '+' বাটনে ট্যাপ করুন।"
                    )
                }
            } else {
                items(filteredLoans, key = { it.id }) { loan ->
                    val progress = if (loan.totalPayable > 0) {
                        (loan.paidAmount / loan.totalPayable).toFloat().coerceIn(0f, 1f)
                    } else 0f

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { inspectingLoan = loan },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            var loanMenuExpanded by remember(loan.id) { mutableStateOf(false) }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${loan.memberName} (${loan.memberCode})",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${loan.loanCode} • ${BengaliFormatters.formatIsoDateBn(loan.applicationDate)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    StatusPill(
                                        text = BengaliFormatters.loanStatusLabel(loan.status),
                                        statusKey = loan.status
                                    )
                                    if (isAdmin) {
                                        Box {
                                            IconButton(
                                                onClick = { loanMenuExpanded = true },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("loan_more_menu_${loan.loanCode}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.MoreVert,
                                                    contentDescription = "ঋণ অ্যাকশন মেনু"
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = loanMenuExpanded,
                                                onDismissRequest = { loanMenuExpanded = false }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("সম্পাদনা করুন") },
                                                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                                    onClick = {
                                                        loanMenuExpanded = false
                                                        adminLoanError = null
                                                        adminLoanSubmitting = false
                                                        editingFullLoan = loan
                                                    },
                                                    modifier = Modifier.testTag("loan_edit_menu_${loan.loanCode}")
                                                )
                                                if (loan.status in listOf("APPROVED", "ACTIVE", "OVERDUE", "COMPLETED")) {
                                                    DropdownMenuItem(
                                                        text = { Text("কিস্তি ও বকেয়া সমন্বয়") },
                                                        leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                                                        onClick = {
                                                            loanMenuExpanded = false
                                                            editingInstallmentLoan = loan
                                                        },
                                                        modifier = Modifier.testTag("loan_installment_menu_${loan.loanCode}")
                                                    )
                                                }
                                                if (loan.status != "REJECTED") {
                                                    DropdownMenuItem(
                                                        text = { Text("নিরাপদ বাতিল ও সমন্বয়") },
                                                        leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null) },
                                                        onClick = {
                                                            loanMenuExpanded = false
                                                            adminLoanError = null
                                                            adminLoanSubmitting = false
                                                            safeCancellingLoan = loan
                                                        },
                                                        modifier = Modifier.testTag("loan_safe_cancel_menu_${loan.loanCode}")
                                                    )
                                                }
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
                                                        loanMenuExpanded = false
                                                        adminLoanError = null
                                                        adminLoanSubmitting = false
                                                        deletingLoan = loan
                                                    },
                                                    modifier = Modifier.testTag("loan_delete_menu_${loan.loanCode}")
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (loan.policyNumber.isNotBlank()) {
                                Text(
                                    text = "পলিসি নং: ${loan.policyNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SomitiEmeraldDark
                                )
                            }

                            Text(
                                text = "উদ্দেশ্য: ${loan.purpose}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (loan.disbursementDate.isNotBlank() || loan.disbursementMethod.isNotBlank()) {
                                Text(
                                    text = "বিতরণ: ${BengaliFormatters.paymentMethodLabel(loan.disbursementMethod)}" +
                                        (if (loan.disbursementDate.isNotBlank()) " • ${BengaliFormatters.formatIsoDateBn(loan.disbursementDate)}" else "") +
                                        (if (loan.endDate.isNotBlank()) " • মেয়াদ শেষ: ${BengaliFormatters.formatIsoDateBn(loan.endDate)}" else ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                LoanMetric("মূল ঋণ", BengaliFormatters.formatTaka(loan.principalAmount, currency))
                                LoanMetric("মাসিক কিস্তি", BengaliFormatters.formatTaka(loan.monthlyInstallment, currency))
                                LoanMetric("মেয়াদ", "${BengaliFormatters.formatLongCount(loan.durationMonths)} মাস")
                            }

                            if (loan.status in listOf("APPROVED", "ACTIVE", "OVERDUE", "COMPLETED")) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.fillMaxWidth().height(7.dp),
                                    color = if (loan.status == "OVERDUE") SomitiRedError else SomitiGreenPrimary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "পরিশোধ: ${BengaliFormatters.formatTaka(loan.paidAmount, currency)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SomitiGreenPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "বকেয়া: ${BengaliFormatters.formatTaka(loan.remainingBalance, currency)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (loan.status == "OVERDUE") SomitiRedError else SomitiAmberPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            if (!isAdmin && loan.status in listOf("APPROVED", "ACTIVE", "OVERDUE")) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                if (loan.memberReceiptConfirmed) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Rounded.Verified, contentDescription = null, tint = SomitiGreenPrimary, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "টাকা প্রাপ্তি নিশ্চিতকৃত" +
                                                (if (loan.memberReceiptConfirmedAt.isNotBlank()) " (${loan.memberReceiptConfirmedAt})" else ""),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = SomitiGreenPrimary
                                        )
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { onConfirmLoanReceipt(loan) },
                                        modifier = Modifier.fillMaxWidth().testTag("confirm_loan_receipt_${loan.loanCode}")
                                    ) {
                                        Icon(Icons.Rounded.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("টাকা প্রাপ্তি নিশ্চিত করুন")
                                    }
                                }
                            }

                            if (isAdmin) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    when (loan.status) {
                                        "PENDING" -> {
                                            Button(
                                                onClick = { disbursingLoan = loan },
                                                colors = ButtonDefaults.buttonColors(containerColor = SomitiGreenPrimary),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("অনুমোদন ও বিতরণ")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    onUpdateLoanStatus(
                                                        loan,
                                                        "REJECTED",
                                                        "এডমিন কর্তৃক প্রত্যাখ্যাত",
                                                        loan.disbursementMethod,
                                                        loan.disbursementReference,
                                                        loan.disbursementDate,
                                                        loan.endDate,
                                                        loan.disbursementRemarks,
                                                        loan.policyNumber
                                                    )
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("প্রত্যাখ্যান", color = SomitiRedError)
                                            }
                                        }
                                        "APPROVED" -> {
                                            Button(
                                                onClick = { disbursingLoan = loan },
                                                colors = ButtonDefaults.buttonColors(containerColor = SomitiBluePrimary),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("বিতরণ নিশ্চিত করুন")
                                            }
                                            OutlinedButton(
                                                onClick = { repayingLoan = loan },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("কিস্তি জমা")
                                            }
                                        }
                                        "ACTIVE" -> {
                                            Button(
                                                onClick = { repayingLoan = loan },
                                                colors = ButtonDefaults.buttonColors(containerColor = SomitiGreenPrimary),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("কিস্তি পরিশোধ")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    onUpdateLoanStatus(
                                                        loan,
                                                        "OVERDUE",
                                                        "কিস্তির মেয়াদ অতিক্রম করেছে",
                                                        loan.disbursementMethod,
                                                        loan.disbursementReference,
                                                        loan.disbursementDate,
                                                        loan.endDate,
                                                        loan.disbursementRemarks,
                                                        loan.policyNumber
                                                    )
                                                }
                                            ) {
                                                Icon(Icons.Rounded.Warning, contentDescription = null, tint = SomitiRedError, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("মেয়াদোত্তীর্ণ", color = SomitiRedError)
                                            }
                                        }
                                        "OVERDUE" -> {
                                            Button(
                                                onClick = { repayingLoan = loan },
                                                colors = ButtonDefaults.buttonColors(containerColor = SomitiRedError),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("কিস্তি পরিশোধ রেকর্ড করুন (মেয়াদোত্তীর্ণ)")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showCreateDialog) {
        val selectableMembers = if (isAdmin) {
            members.filter { it.status == "ACTIVE" }.ifEmpty { members }
        } else {
            listOfNotNull(currentMember)
        }
        CreateLoanDialog(
            members = selectableMembers,
            isAdmin = isAdmin,
            defaultInterestRate = settings.defaultInterestRate,
            currencySymbol = currency,
            isSubmitting = isSubmittingCreate || isBusy,
            serverError = createSubmitError,
            onClearServerError = { createSubmitError = null },
            onDismiss = {
                if (!isSubmittingCreate) {
                    createSubmitError = null
                    showCreateDialog = false
                }
            },
            onSubmit = { member, principal, rate, months, purpose, remarks, status, policyNo, disbMethod, disbRef, disbDate, endDate, disbRemarks ->
                isSubmittingCreate = true
                createSubmitError = null
                onCreateLoan(
                    member,
                    principal,
                    rate,
                    months,
                    purpose,
                    remarks,
                    status,
                    policyNo,
                    disbMethod,
                    disbRef,
                    disbDate,
                    endDate,
                    disbRemarks
                ) { success, errMsg ->
                    isSubmittingCreate = false
                    if (success) {
                        createSubmitError = null
                        statusFilter = "ALL"
                        searchQuery = ""
                        showCreateDialog = false
                    } else {
                        createSubmitError = errMsg ?: "ঋণের আবেদন জমা দেওয়া যায়নি। আবার চেষ্টা করুন।"
                    }
                }
            }
        )
    }

    disbursingLoan?.let { loan ->
        DisburseLoanDialog(
            loan = loan,
            onDismiss = { disbursingLoan = null },
            onConfirm = { policyNo, method, ref, disbDate, endDate, disbRemarks ->
                onUpdateLoanStatus(
                    loan,
                    "ACTIVE",
                    "ঋণ অনুমোদিত ও বিতরণকৃত",
                    method,
                    ref,
                    disbDate,
                    endDate,
                    disbRemarks,
                    policyNo
                )
                disbursingLoan = null
            }
        )
    }

    repayingLoan?.let { loan ->
        var repaySubmitting by remember(loan.id) { mutableStateOf(false) }
        var repayError by remember(loan.id) { mutableStateOf<String?>(null) }
        RepaymentDialog(
            loan = loan,
            currencySymbol = currency,
            isSubmitting = repaySubmitting || isBusy,
            serverError = repayError,
            onClearServerError = { repayError = null },
            onDismiss = {
                if (!repaySubmitting) {
                    repayError = null
                    repayingLoan = null
                }
            },
            onSubmit = { amount, method, date, remarks, customCode ->
                if (repaySubmitting) return@RepaymentDialog
                repaySubmitting = true
                repayError = null
                onRecordRepayment(loan, amount, method, date, remarks, customCode) { ok, err ->
                    repaySubmitting = false
                    if (ok) {
                        repayError = null
                        repayingLoan = null
                    } else {
                        repayError = err ?: "কিস্তি পরিশোধ করা যায়নি।"
                    }
                }
            }
        )
    }

    inspectingLoan?.let { loan ->
        val loanRepayments = repayments.filter { it.loanId == loan.id }
        AlertDialog(
            onDismissRequest = { inspectingLoan = null },
            title = { Text("ঋণ বিবরণ (${loan.loanCode})", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("সদস্য: ${loan.memberName} (${loan.memberCode})", fontWeight = FontWeight.SemiBold)
                    if (loan.policyNumber.isNotBlank()) {
                        Text("পলিসি নম্বর: ${loan.policyNumber}", fontWeight = FontWeight.SemiBold, color = SomitiEmeraldDark)
                    }
                    Text("মূল ঋণ: ${BengaliFormatters.formatTaka(loan.principalAmount, currency)}")
                    Text("সার্ভিস চার্জ: ${BengaliFormatters.toBengaliDigits(loan.interestRate.toString())}%")
                    Text("মোট পরিশোধযোগ্য: ${BengaliFormatters.formatTaka(loan.totalPayable, currency)}")
                    Text("মাসিক কিস্তি: ${BengaliFormatters.formatTaka(loan.monthlyInstallment, currency)}")
                    Text("পরিশোধিত: ${BengaliFormatters.formatTaka(loan.paidAmount, currency)}", color = SomitiGreenPrimary)
                    Text("বকেয়া: ${BengaliFormatters.formatTaka(loan.remainingBalance, currency)}", color = SomitiAmberPrimary)
                    if (loan.disbursementMethod.isNotBlank()) {
                        Text("বিতরণ মাধ্যম: ${BengaliFormatters.paymentMethodLabel(loan.disbursementMethod)}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (loan.disbursementReference.isNotBlank()) {
                        Text("বিতরণ রেফারেন্স: ${loan.disbursementReference}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (loan.disbursementDate.isNotBlank()) {
                        Text("বিতরণের তারিখ: ${BengaliFormatters.formatIsoDateBn(loan.disbursementDate)}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (loan.endDate.isNotBlank()) {
                        Text("মেয়াদ শেষ: ${BengaliFormatters.formatIsoDateBn(loan.endDate)}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (loan.memberReceiptConfirmed) {
                        Text(
                            "সদস্য প্রাপ্তি নিশ্চিত: হ্যাঁ ${if (loan.memberReceiptConfirmedAt.isNotBlank()) "(${loan.memberReceiptConfirmedAt})" else ""}",
                            style = MaterialTheme.typography.labelMedium,
                            color = SomitiGreenPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (loan.remarks.isNotBlank()) {
                        Text("মন্তব্য: ${loan.remarks}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (loan.disbursementRemarks.isNotBlank()) {
                        Text("বিতরণ মন্তব্য: ${loan.disbursementRemarks}", style = MaterialTheme.typography.bodySmall)
                    }
                    HorizontalDivider()
                    Text("কিস্তি পরিশোধ ইতিহাস (${BengaliFormatters.formatCount(loanRepayments.size)})", fontWeight = FontWeight.Bold)
                    if (loanRepayments.isEmpty()) {
                        Text("এখনও কোনো কিস্তি পরিশোধ হয়নি।", style = MaterialTheme.typography.bodySmall)
                    } else {
                        loanRepayments.forEach { rep ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(rep.repaymentCode, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${BengaliFormatters.formatIsoDateBn(rep.paymentDate)} • ${BengaliFormatters.paymentMethodLabel(rep.paymentMethod)}",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    Text(
                                        BengaliFormatters.formatTaka(rep.amount, currency),
                                        fontWeight = FontWeight.Bold,
                                        color = SomitiGreenPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingLoan = null }) { Text("বন্ধ করুন") }
            },
            dismissButton = {
                if (isAdmin && loan.status in listOf("APPROVED", "ACTIVE", "OVERDUE", "COMPLETED")) {
                    OutlinedButton(
                        onClick = {
                            editingInstallmentLoan = loan
                            inspectingLoan = null
                        },
                        modifier = Modifier.testTag("loan_edit_installment_btn")
                    ) {
                        Text("কিস্তি ও বকেয়া সম্পাদনা")
                    }
                }
            }
        )
    }

    editingInstallmentLoan?.let { loan ->
        EditLoanInstallmentDialog(
            loan = loan,
            currencySymbol = currency,
            onDismiss = { editingInstallmentLoan = null },
            onSave = { newMonthly, newRemaining ->
                onUpdateLoanInstallment(loan, newMonthly, newRemaining)
                editingInstallmentLoan = null
            }
        )
    }

    if (isAdmin) {
        editingFullLoan?.let { loan ->
            EditLoanDialog(
                loan = loan,
                members = members,
                repayments = repayments,
                currencySymbol = currency,
                isSubmitting = adminLoanSubmitting || isBusy,
                serverError = adminLoanError,
                onClearError = { adminLoanError = null },
                onDismiss = {
                    if (!adminLoanSubmitting) {
                        adminLoanError = null
                        editingFullLoan = null
                    }
                },
                onSave = { newMember, principal, rate, months, customMonthly, purpose, remarks, newStatus, policyNo, disbMethod, disbRef, disbDate, endDate, disbRemarks ->
                    adminLoanSubmitting = true
                    adminLoanError = null
                    onEditLoan(
                        loan,
                        newMember,
                        principal,
                        rate,
                        months,
                        customMonthly,
                        purpose,
                        remarks,
                        newStatus,
                        policyNo,
                        disbMethod,
                        disbRef,
                        disbDate,
                        endDate,
                        disbRemarks
                    ) { ok, err ->
                        adminLoanSubmitting = false
                        if (ok) {
                            editingFullLoan = null
                        } else {
                            adminLoanError = err ?: "ঋণের তথ্য সম্পাদনা করা যায়নি।"
                        }
                    }
                }
            )
        }

        deletingLoan?.let { loan ->
            DeleteLoanConfirmDialog(
                loan = loan,
                repayments = repayments,
                currencySymbol = currency,
                isSubmitting = adminLoanSubmitting || isBusy,
                serverError = adminLoanError,
                onDismiss = {
                    if (!adminLoanSubmitting) {
                        adminLoanError = null
                        deletingLoan = null
                    }
                },
                onConfirmDelete = {
                    adminLoanSubmitting = true
                    adminLoanError = null
                    onDeleteLoan(loan) { ok, err ->
                        adminLoanSubmitting = false
                        if (ok) {
                            deletingLoan = null
                        } else {
                            adminLoanError = err ?: "ঋণের রেকর্ড মুছে ফেলা যায়নি।"
                        }
                    }
                },
                onSwitchToSafeCancel = {
                    adminLoanError = null
                    safeCancellingLoan = loan
                    deletingLoan = null
                }
            )
        }

        safeCancellingLoan?.let { loan ->
            SafeCancelLoanDialog(
                loan = loan,
                currencySymbol = currency,
                isSubmitting = adminLoanSubmitting || isBusy,
                serverError = adminLoanError,
                onClearError = { adminLoanError = null },
                onDismiss = {
                    if (!adminLoanSubmitting) {
                        adminLoanError = null
                        safeCancellingLoan = null
                    }
                },
                onConfirmCancel = { reason ->
                    adminLoanSubmitting = true
                    adminLoanError = null
                    onCancelLoanSafely(loan, reason) { ok, err ->
                        adminLoanSubmitting = false
                        if (ok) {
                            safeCancellingLoan = null
                        } else {
                            adminLoanError = err ?: "ঋণ বাতিল করা যায়নি।"
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun LoanMetric(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CreateLoanDialog(
    members: List<Member>,
    isAdmin: Boolean,
    defaultInterestRate: Double,
    currencySymbol: String,
    isSubmitting: Boolean = false,
    serverError: String? = null,
    onClearServerError: () -> Unit = {},
    onDismiss: () -> Unit,
    onSubmit: (Member, Double, Double, Int, String, String, String, String, String, String, String, String, String) -> Unit
) {
    var selectedMember by remember(members) { mutableStateOf(members.firstOrNull()) }
    var expanded by remember { mutableStateOf(false) }
    var principalText by remember { mutableStateOf("") }
    var rateText by remember { mutableStateOf(defaultInterestRate.toString()) }
    var durationText by remember { mutableStateOf("12") }
    var purpose by remember { mutableStateOf("") }
    var remarks by remember { mutableStateOf("") }
    var initialStatus by remember { mutableStateOf(if (isAdmin) "ACTIVE" else "PENDING") }
    var policyNumber by remember { mutableStateOf(selectedMember?.policyNumber.orEmpty()) }
    var disbMethod by remember { mutableStateOf("CASH") }
    var disbRef by remember { mutableStateOf("") }
    var disbDate by remember { mutableStateOf(BengaliFormatters.todayIsoDate()) }
    var endDate by remember { mutableStateOf("") }
    var disbRemarks by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val principal = PhoneAndInputValidator.parseLocalizedDouble(principalText) ?: 0.0
    val rate = PhoneAndInputValidator.parseLocalizedDouble(rateText) ?: defaultInterestRate
    val months = (PhoneAndInputValidator.parseLocalizedInt(durationText) ?: 1).coerceAtLeast(1)
    val totalPayable = ((principal * (1.0 + rate / 100.0)) * 100.0).roundToLong() / 100.0
    val monthlyInstallment = ((totalPayable / months) * 100.0).roundToLong() / 100.0
    val displayError = error ?: serverError

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text(if (isAdmin) "নতুন ঋণ তৈরি / বিতরণ" else "ঋণের আবেদন", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isAdmin) {
                    Box {
                        OutlinedTextField(
                            value = selectedMember?.let { "${it.name} (${it.memberCode})" } ?: "সদস্য নির্বাচন করুন",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("সদস্য নির্বাচন *") },
                            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(modifier = Modifier.matchParentSize().clickable { expanded = true })
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            members.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text("${m.name} (${m.memberCode})") },
                                    onClick = {
                                        selectedMember = m
                                        if (policyNumber.isBlank()) policyNumber = m.policyNumber
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = principalText,
                    onValueChange = { principalText = it; error = null },
                    label = { Text("ঋণের পরিমাণ ($currencySymbol) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("loan_amount_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = durationText,
                        onValueChange = { durationText = it },
                        label = { Text("মেয়াদ (মাস) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { if (isAdmin) rateText = it },
                        enabled = isAdmin,
                        label = { Text("সার্ভিস চার্জ (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (principal > 0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                "মোট পরিশোধযোগ্য: ${BengaliFormatters.formatTaka(totalPayable, currencySymbol)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "আনুমানিক মাসিক কিস্তি: ${BengaliFormatters.formatTaka(monthlyInstallment, currencySymbol)}",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = purpose,
                    onValueChange = { purpose = it; error = null },
                    label = { Text("ঋণের উদ্দেশ্য *") },
                    modifier = Modifier.fillMaxWidth().testTag("loan_purpose_input")
                )

                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it },
                    label = { Text("মন্তব্য (ঐচ্ছিক)") },
                    modifier = Modifier.fillMaxWidth()
                )

                if (isAdmin) {
                    Text("প্রাথমিক অবস্থা", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("PENDING", "APPROVED", "ACTIVE").forEach { st ->
                            FilterChip(
                                selected = initialStatus == st,
                                onClick = { initialStatus = st },
                                label = { Text(BengaliFormatters.loanStatusLabel(st)) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = policyNumber,
                        onValueChange = { policyNumber = it },
                        label = { Text("পলিসি নম্বর (ঐচ্ছিক)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("বিতরণ মাধ্যম", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SocietyConstants.PAYMENT_METHODS.forEach { method ->
                            FilterChip(
                                selected = disbMethod == method,
                                onClick = { disbMethod = method },
                                label = { Text(BengaliFormatters.paymentMethodLabel(method)) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = disbRef,
                        onValueChange = { disbRef = it },
                        label = { Text("বিতরণ রেফারেন্স / TX ID (ঐচ্ছিক)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = disbDate,
                            onValueChange = { disbDate = it },
                            label = { Text("বিতরণের তারিখ") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endDate,
                            onValueChange = { endDate = it },
                            label = { Text("শেষ তারিখ") },
                            placeholder = { Text("YYYY-MM-DD") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = disbRemarks,
                        onValueChange = { disbRemarks = it },
                        label = { Text("বিতরণ মন্তব্য (ঐচ্ছিক)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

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
                    val p = PhoneAndInputValidator.parseLocalizedDouble(principalText)
                    val r = PhoneAndInputValidator.parseLocalizedDouble(rateText) ?: defaultInterestRate
                    val d = PhoneAndInputValidator.parseLocalizedInt(durationText)
                    when {
                        m == null -> error = "সদস্য প্রোফাইল পাওয়া যায়নি। রিফ্রেশ করে আবার চেষ্টা করুন।"
                        p == null || p <= 0 -> error = "সঠিক ঋণের পরিমাণ লিখুন।"
                        d == null || d !in 1..120 -> error = "মেয়াদ ১ থেকে ১২০ মাসের মধ্যে হতে হবে।"
                        purpose.trim().length < 2 -> error = "ঋণের উদ্দেশ্য কমপক্ষে ২ অক্ষরের লিখুন।"
                        else -> {
                            error = null
                            onSubmit(
                                m,
                                p,
                                r.coerceIn(0.0, 100.0),
                                d,
                                purpose.trim(),
                                remarks.trim(),
                                initialStatus,
                                policyNumber.trim(),
                                disbMethod,
                                disbRef.trim(),
                                disbDate.trim(),
                                endDate.trim(),
                                disbRemarks.trim()
                            )
                        }
                    }
                },
                modifier = Modifier.testTag("loan_save_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("জমা হচ্ছে...")
                } else {
                    Text("জমা দিন")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("বাতিল") }
        }
    )
}

@Composable
private fun DisburseLoanDialog(
    loan: LoanRecord,
    onDismiss: () -> Unit,
    onConfirm: (policyNo: String, method: String, ref: String, disbDate: String, endDate: String, remarks: String) -> Unit
) {
    var policyNo by remember { mutableStateOf(loan.policyNumber) }
    var method by remember { mutableStateOf(loan.disbursementMethod.ifBlank { "CASH" }) }
    var ref by remember { mutableStateOf(loan.disbursementReference) }
    var disbDate by remember { mutableStateOf(loan.disbursementDate.ifBlank { BengaliFormatters.todayIsoDate() }) }
    var endDate by remember { mutableStateOf(loan.endDate) }
    var remarks by remember { mutableStateOf(loan.disbursementRemarks) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ঋণ অনুমোদন ও বিতরণ (${loan.loanCode})", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("সদস্য: ${loan.memberName} (${loan.memberCode})", fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = policyNo,
                    onValueChange = { policyNo = it },
                    label = { Text("পলিসি নম্বর (ঐচ্ছিক)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("বিতরণ মাধ্যম", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SocietyConstants.PAYMENT_METHODS.forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(BengaliFormatters.paymentMethodLabel(m)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = ref,
                    onValueChange = { ref = it },
                    label = { Text("রেফারেন্স / TX ID (ঐচ্ছিক)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = disbDate,
                        onValueChange = { disbDate = it },
                        label = { Text("বিতরণের তারিখ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endDate,
                        onValueChange = { endDate = it },
                        label = { Text("শেষ তারিখ") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it },
                    label = { Text("বিতরণ মন্তব্য") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(policyNo.trim(), method, ref.trim(), disbDate.trim(), endDate.trim(), remarks.trim())
                },
                colors = ButtonDefaults.buttonColors(containerColor = SomitiGreenPrimary)
            ) {
                Text("বিতরণ নিশ্চিত করুন")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

@Composable
private fun RepaymentDialog(
    loan: LoanRecord,
    currencySymbol: String,
    isSubmitting: Boolean = false,
    serverError: String? = null,
    onClearServerError: () -> Unit = {},
    onDismiss: () -> Unit,
    onSubmit: (Double, String, String, String, String) -> Unit
) {
    val suggested = loan.monthlyInstallment.coerceAtMost(loan.remainingBalance)
    var amountText by remember { mutableStateOf(suggested.roundToLong().toString()) }
    var method by remember { mutableStateOf("CASH") }
    var paymentDate by remember { mutableStateOf(BengaliFormatters.todayIsoDate()) }
    var customRepaymentCode by remember { mutableStateOf("") }
    var remarks by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val displayError = error ?: serverError

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("কিস্তি পরিশোধ (${loan.loanCode})", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("বকেয়া ব্যালেন্স: ${BengaliFormatters.formatTaka(loan.remainingBalance, currencySymbol)}", fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; error = null },
                    label = { Text("কিস্তির পরিমাণ ($currencySymbol) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SocietyConstants.PAYMENT_METHODS.forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(BengaliFormatters.paymentMethodLabel(m)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = paymentDate,
                    onValueChange = { paymentDate = it },
                    label = { Text("পরিশোধের তারিখ (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customRepaymentCode,
                    onValueChange = { customRepaymentCode = it; error = null },
                    label = { Text("কাস্টম Repayment ID (ঐচ্ছিক)") },
                    placeholder = { Text("উদাঃ LPY-2026-0099") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("repayment_custom_code_input")
                )
                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it },
                    label = { Text("মন্তব্য") },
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
                    val amt = PhoneAndInputValidator.parseLocalizedDouble(amountText)
                    when {
                        amt == null || amt <= 0 -> error = "সঠিক টাকার পরিমাণ লিখুন।"
                        amt > loan.remainingBalance + 1.0 -> error = "বকেয়া পরিমাণের বেশি জমা দেওয়া যাবে না।"
                        else -> {
                            error = null
                            onSubmit(amt, method, paymentDate.trim(), remarks.trim(), customRepaymentCode.trim())
                        }
                    }
                }
            ) {
                Text(if (isSubmitting) "জমা হচ্ছে..." else "পরিশোধ নিশ্চিত করুন")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("বাতিল") } }
    )
}

@Composable
private fun EditLoanInstallmentDialog(
    loan: LoanRecord,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (newMonthlyInstallment: Double, newRemainingBalance: Double) -> Unit
) {
    var monthlyText by remember { mutableStateOf(loan.monthlyInstallment.toString()) }
    var remainingText by remember { mutableStateOf(loan.remainingBalance.toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("কিস্তি ও বকেয়া সম্পাদনা (${loan.loanCode})", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${loan.memberName} (${loan.memberCode})", fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = monthlyText,
                    onValueChange = { monthlyText = it; error = null },
                    label = { Text("মাসিক কিস্তির পরিমাণ ($currencySymbol) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_loan_monthly_input")
                )
                OutlinedTextField(
                    value = remainingText,
                    onValueChange = { remainingText = it; error = null },
                    label = { Text("বকেয়া ঋণের পরিমাণ ($currencySymbol) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_loan_remaining_input")
                )
                Text(
                    text = "অনলাইন পেমেন্টের সময় সদস্যের সক্রিয় ঋণ কিস্তি এখান থেকে নির্ধারিত হবে।",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val monthly = PhoneAndInputValidator.parseLocalizedDouble(monthlyText)
                    val remaining = PhoneAndInputValidator.parseLocalizedDouble(remainingText)
                    when {
                        monthly == null || monthly < 0.0 -> error = "সঠিক মাসিক কিস্তির পরিমাণ লিখুন।"
                        remaining == null || remaining < 0.0 -> error = "সঠিক বকেয়া ঋণের পরিমাণ লিখুন।"
                        else -> onSave(monthly, remaining)
                    }
                },
                modifier = Modifier.testTag("edit_loan_installment_save_btn")
            ) {
                Text("সংরক্ষণ করুন")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}
