package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.ActivityLog
import com.example.data.FinancialAdjustmentRecord
import com.example.data.FinePaymentRecord
import com.example.data.LoanRecord
import com.example.data.LoanRepayment
import com.example.data.Member
import com.example.data.MemberLedgerEntry
import com.example.data.SavingsLoanReconciliation
import com.example.data.SavingsTransaction
import com.example.data.SocietySettings
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FullPersonNameText
import com.example.ui.components.MemberAvatarImage
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.ui.theme.SomitiSkyBlue
import com.example.util.BengaliFormatters
import com.example.util.LedgerCategoryFilter
import com.example.util.LedgerNumberMode
import com.example.util.LedgerRowSource
import com.example.util.MoneyLedgerCalculator
import com.example.util.MoneyLedgerRow
import com.example.util.ReportExporter

@Composable
fun MoneyLedgerScreen(
    settings: SocietySettings,
    isAdmin: Boolean,
    isBusy: Boolean,
    members: List<Member>,
    currentMember: Member?,
    initialMemberId: String? = null,
    savings: List<SavingsTransaction>,
    loans: List<LoanRecord>,
    repayments: List<LoanRepayment>,
    adjustments: List<FinancialAdjustmentRecord>,
    finePayments: List<FinePaymentRecord>,
    customEntries: List<MemberLedgerEntry>,
    activityLogs: List<ActivityLog> = emptyList(),
    onRecordSavings: (member: Member, type: String, amount: Double, paymentMethod: String, depositDate: String, description: String, customCode: String, savingsType: String, durationCount: Int, startDate: String, endDate: String) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    onRecordRepayment: (loan: LoanRecord, amount: Double, paymentMethod: String, paymentDate: String, remarks: String, customCode: String) -> Unit = { _, _, _, _, _, _ -> },
    onUpsertCustomEntry: (existing: MemberLedgerEntry?, member: Member, entryKind: String, direction: String, amount: Double, paymentMethod: String, entryDate: String, description: String, referenceId: String, editReason: String, onResult: (Result<String>) -> Unit) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteCustomEntry: (entry: MemberLedgerEntry, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
    onEditSavings: (existingTx: SavingsTransaction, newMember: Member, newType: String, newAmount: Double, newPaymentMethod: String, newDepositDate: String, newTransactionCode: String, newDescription: String, newSavingsType: String, newDurationCount: Int, newStartDate: String, newEndDate: String, onResult: (Boolean, String?) -> Unit) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteSavings: (txRecord: SavingsTransaction, onResult: (Boolean, String?) -> Unit) -> Unit = { _, _ -> },
    onReverseOnlineSavings: (txRecord: SavingsTransaction, amount: Double, reason: String, onResult: (Boolean, String?) -> Unit) -> Unit = { _, _, _, _ -> },
    onEditLoan: (existingLoan: LoanRecord, newMember: Member, principalAmount: Double, interestRate: Double, durationMonths: Int, customMonthlyInstallment: Double?, purpose: String, remarks: String, newStatus: String, policyNumber: String, disbursementMethod: String, disbursementReference: String, disbursementDate: String, endDate: String, disbursementRemarks: String, onResult: (Boolean, String?) -> Unit) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteLoan: (loan: LoanRecord, onResult: (Boolean, String?) -> Unit) -> Unit = { _, _ -> },
    onCancelLoanSafely: (loan: LoanRecord, reason: String, onResult: (Boolean, String?) -> Unit) -> Unit = { _, _, _ -> },
    onEditRepayment: (repayment: LoanRepayment, newAmount: Double, newPaymentMethod: String, newPaymentDate: String, newRemarks: String, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _, _, _, _, _ -> },
    onDeleteRepayment: (repayment: LoanRepayment, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
    onExportMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val currency = settings.currencySymbol.ifBlank { "৳" }

    val selectableMembers = remember(members) {
        members.filter { !it.role.equals("SUPER_ADMIN", ignoreCase = true) }
            .ifEmpty { members }
    }

    var memberSearch by remember { mutableStateOf("") }
    val filteredMembers = remember(selectableMembers, memberSearch) {
        val q = memberSearch.trim()
        if (q.isBlank()) selectableMembers
        else selectableMembers.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.nameEn.contains(q, ignoreCase = true) ||
                it.memberCode.contains(q, ignoreCase = true) ||
                it.phone.contains(q, ignoreCase = true)
        }
    }

    var selectedMemberId by rememberSaveable {
        mutableStateOf(initialMemberId ?: selectableMembers.firstOrNull()?.id.orEmpty())
    }
    LaunchedEffect(initialMemberId) {
        if (!initialMemberId.isNullOrBlank()) {
            selectedMemberId = initialMemberId
        }
    }
    LaunchedEffect(selectableMembers) {
        if (isAdmin && (selectedMemberId.isBlank() || selectableMembers.none { it.id == selectedMemberId })) {
            selectedMemberId = selectableMembers.firstOrNull()?.id.orEmpty()
        }
    }

    val activeMember = remember(isAdmin, currentMember, selectableMembers, selectedMemberId) {
        if (!isAdmin) {
            currentMember
        } else {
            selectableMembers.firstOrNull { it.id == selectedMemberId } ?: selectableMembers.firstOrNull()
        }
    }

    var numberMode by rememberSaveable { mutableStateOf(LedgerNumberMode.BENGALI) }
    var selectedYear by rememberSaveable { mutableStateOf("") }
    var selectedMonth by rememberSaveable { mutableStateOf("") }
    var categoryFilter by rememberSaveable { mutableStateOf(LedgerCategoryFilter.ALL) }
    var newestFirst by rememberSaveable { mutableStateOf(false) }

    var yearMenuOpen by remember { mutableStateOf(false) }
    var monthMenuOpen by remember { mutableStateOf(false) }

    // Admin dialog state
    var showAddDialog by remember { mutableStateOf(false) }
    var editingCustomEntry by remember { mutableStateOf<MemberLedgerEntry?>(null) }
    var deletingCustomEntry by remember { mutableStateOf<MemberLedgerEntry?>(null) }
    var editingSavingsTx by remember { mutableStateOf<SavingsTransaction?>(null) }
    var deletingSavingsTx by remember { mutableStateOf<SavingsTransaction?>(null) }
    var reversingSavingsTx by remember { mutableStateOf<SavingsTransaction?>(null) }
    var editingLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var deletingLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var cancellingLoan by remember { mutableStateOf<LoanRecord?>(null) }
    var editingRepayment by remember { mutableStateOf<LoanRepayment?>(null) }
    var deletingRepayment by remember { mutableStateOf<LoanRepayment?>(null) }
    var showAuditDialog by remember { mutableStateOf(false) }

    var dialogSubmitting by remember { mutableStateOf(false) }
    var dialogError by remember { mutableStateOf<String?>(null) }

    val report = remember(
        activeMember?.id,
        savings,
        loans,
        repayments,
        adjustments,
        finePayments,
        customEntries,
        selectedYear,
        selectedMonth,
        categoryFilter,
        newestFirst
    ) {
        val mId = activeMember?.id.orEmpty()
        MoneyLedgerCalculator.buildMemberLedger(
            memberId = mId,
            savings = if (isAdmin) savings else savings.filter { it.memberId == mId },
            loans = if (isAdmin) loans else loans.filter { it.memberId == mId },
            repayments = if (isAdmin) repayments else repayments.filter { it.memberId == mId },
            adjustments = if (isAdmin) adjustments else adjustments.filter { it.memberId == mId },
            finePayments = if (isAdmin) finePayments else finePayments.filter { it.memberId == mId },
            customEntries = if (isAdmin) customEntries else customEntries.filter { it.memberId == mId },
            selectedYear = selectedYear,
            selectedMonth = selectedMonth,
            categoryFilter = categoryFilter,
            newestFirst = newestFirst
        )
    }

    val activeMemberLoans = remember(loans, activeMember?.id) {
        val mId = activeMember?.id.orEmpty()
        loans.filter { it.memberId == mId }
    }
    val activeMemberLoanDue = remember(activeMemberLoans) {
        activeMemberLoans
            .filter { it.status in listOf("APPROVED", "ACTIVE", "OVERDUE") }
            .sumOf { it.remainingBalance }
    }
    val periodLabel = remember(selectedYear, selectedMonth, numberMode) {
        when {
            selectedYear.isNotBlank() && selectedMonth.isNotBlank() ->
                "${MoneyLedgerCalculator.monthLabel(selectedMonth, numberMode)} ${MoneyLedgerCalculator.formatDigits(selectedYear, numberMode)}"
            selectedYear.isNotBlank() ->
                "${MoneyLedgerCalculator.formatDigits(selectedYear, numberMode)} সাল"
            selectedMonth.isNotBlank() ->
                MoneyLedgerCalculator.monthLabel(selectedMonth, numberMode)
            else -> "সর্বকালীন সম্পূর্ণ খাতা"
        }
    }

    // Dialog Hosts (Admin Only)
    if (isAdmin && activeMember != null) {
        if (showAddDialog || editingCustomEntry != null) {
            AddOrEditLedgerTransactionDialog(
                member = activeMember,
                existingEntry = editingCustomEntry,
                memberLoans = activeMemberLoans,
                currencySymbol = currency,
                isSubmitting = dialogSubmitting || isBusy,
                serverError = dialogError,
                onClearError = { dialogError = null },
                onDismiss = {
                    if (!dialogSubmitting) {
                        showAddDialog = false
                        editingCustomEntry = null
                        dialogError = null
                    }
                },
                onCreateSavings = { type, amt, method, date, desc, code, sType, durCount, sDate, eDate ->
                    onRecordSavings(activeMember, type, amt, method, date, desc, code, sType, durCount, sDate, eDate)
                    showAddDialog = false
                },
                onCreateRepayment = { loan, amt, method, date, rem, code ->
                    onRecordRepayment(loan, amt, method, date, rem, code)
                    showAddDialog = false
                },
                onSaveCustomEntry = { existing, kind, dir, amt, method, date, desc, refId, reason ->
                    dialogSubmitting = true
                    onUpsertCustomEntry(existing, activeMember, kind, dir, amt, method, date, desc, refId, reason) { res ->
                        dialogSubmitting = false
                        res.fold(
                            onSuccess = {
                                showAddDialog = false
                                editingCustomEntry = null
                                dialogError = null
                            },
                            onFailure = { err ->
                                dialogError = err.localizedMessage ?: "সংরক্ষণ ব্যর্থ হয়েছে।"
                            }
                        )
                    }
                }
            )
        }

        deletingCustomEntry?.let { entry ->
            DeleteCustomLedgerConfirmDialog(
                entry = entry,
                currencySymbol = currency,
                isSubmitting = dialogSubmitting || isBusy,
                serverError = dialogError,
                onDismiss = {
                    if (!dialogSubmitting) {
                        deletingCustomEntry = null
                        dialogError = null
                    }
                },
                onConfirmDelete = {
                    dialogSubmitting = true
                    onDeleteCustomEntry(entry) { res ->
                        dialogSubmitting = false
                        res.fold(
                            onSuccess = {
                                deletingCustomEntry = null
                                dialogError = null
                            },
                            onFailure = { err ->
                                dialogError = err.localizedMessage ?: "মুছে ফেলা যায়নি।"
                            }
                        )
                    }
                }
            )
        }

        editingSavingsTx?.let { tx ->
            EditSavingsTransactionDialog(
                tx = tx,
                members = members,
                currencySymbol = currency,
                isSubmitting = dialogSubmitting || isBusy,
                serverError = dialogError,
                onClearError = { dialogError = null },
                onDismiss = {
                    if (!dialogSubmitting) {
                        editingSavingsTx = null
                        dialogError = null
                    }
                },
                onSave = { newMember, newType, newAmt, newMethod, newDate, newCode, newDesc, newSavingsType, newDurationCount, newStartDate, newEndDate ->
                    dialogSubmitting = true
                    onEditSavings(tx, newMember, newType, newAmt, newMethod, newDate, newCode, newDesc, newSavingsType, newDurationCount, newStartDate, newEndDate) { ok, err ->
                        dialogSubmitting = false
                        if (ok) {
                            editingSavingsTx = null
                            dialogError = null
                        } else {
                            dialogError = err
                        }
                    }
                }
            )
        }

        deletingSavingsTx?.let { tx ->
            val targetMember = members.firstOrNull { it.id == tx.memberId }
            DeleteSavingsConfirmDialog(
                tx = tx,
                memberCurrentSavings = targetMember?.totalSavings,
                currencySymbol = currency,
                isSubmitting = dialogSubmitting || isBusy,
                serverError = dialogError,
                onDismiss = {
                    if (!dialogSubmitting) {
                        deletingSavingsTx = null
                        dialogError = null
                    }
                },
                onConfirmDelete = {
                    dialogSubmitting = true
                    onDeleteSavings(tx) { ok, err ->
                        dialogSubmitting = false
                        if (ok) {
                            deletingSavingsTx = null
                            dialogError = null
                        } else {
                            dialogError = err
                        }
                    }
                }
            )
        }

        reversingSavingsTx?.let { tx ->
            ReverseOnlineSavingsDialog(
                tx = tx,
                currencySymbol = currency,
                isSubmitting = dialogSubmitting || isBusy,
                serverError = dialogError,
                onClearError = { dialogError = null },
                onDismiss = {
                    if (!dialogSubmitting) {
                        reversingSavingsTx = null
                        dialogError = null
                    }
                },
                onConfirmReverse = { amt, reason ->
                    dialogSubmitting = true
                    onReverseOnlineSavings(tx, amt, reason) { ok, err ->
                        dialogSubmitting = false
                        if (ok) {
                            reversingSavingsTx = null
                            dialogError = null
                        } else {
                            dialogError = err
                        }
                    }
                }
            )
        }

        editingLoan?.let { loan ->
            EditLoanDialog(
                loan = loan,
                members = members,
                repayments = repayments,
                currencySymbol = currency,
                isSubmitting = dialogSubmitting || isBusy,
                serverError = dialogError,
                onClearError = { dialogError = null },
                onDismiss = {
                    if (!dialogSubmitting) {
                        editingLoan = null
                        dialogError = null
                    }
                },
                onSave = { newM, p, r, d, customMonthly, purpose, rem, st, pol, dMethod, dRef, dDate, eDate, dRem ->
                    dialogSubmitting = true
                    onEditLoan(loan, newM, p, r, d, customMonthly, purpose, rem, st, pol, dMethod, dRef, dDate, eDate, dRem) { ok, err ->
                        dialogSubmitting = false
                        if (ok) {
                            editingLoan = null
                            dialogError = null
                        } else {
                            dialogError = err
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
                isSubmitting = dialogSubmitting || isBusy,
                serverError = dialogError,
                onDismiss = {
                    if (!dialogSubmitting) {
                        deletingLoan = null
                        dialogError = null
                    }
                },
                onConfirmDelete = {
                    dialogSubmitting = true
                    onDeleteLoan(loan) { ok, err ->
                        dialogSubmitting = false
                        if (ok) {
                            deletingLoan = null
                            dialogError = null
                        } else {
                            dialogError = err
                        }
                    }
                },
                onSwitchToSafeCancel = {
                    deletingLoan = null
                    dialogError = null
                    cancellingLoan = loan
                }
            )
        }

        cancellingLoan?.let { loan ->
            SafeCancelLoanDialog(
                loan = loan,
                currencySymbol = currency,
                isSubmitting = dialogSubmitting || isBusy,
                serverError = dialogError,
                onClearError = { dialogError = null },
                onDismiss = {
                    if (!dialogSubmitting) {
                        cancellingLoan = null
                        dialogError = null
                    }
                },
                onConfirmCancel = { reason ->
                    dialogSubmitting = true
                    onCancelLoanSafely(loan, reason) { ok, err ->
                        dialogSubmitting = false
                        if (ok) {
                            cancellingLoan = null
                            dialogError = null
                        } else {
                            dialogError = err
                        }
                    }
                }
            )
        }

        editingRepayment?.let { rep ->
            EditLoanRepaymentDialog(
                repayment = rep,
                currencySymbol = currency,
                isSubmitting = dialogSubmitting || isBusy,
                serverError = dialogError,
                onClearError = { dialogError = null },
                onDismiss = {
                    if (!dialogSubmitting) {
                        editingRepayment = null
                        dialogError = null
                    }
                },
                onSave = { amt, method, date, rem ->
                    dialogSubmitting = true
                    onEditRepayment(rep, amt, method, date, rem) { res ->
                        dialogSubmitting = false
                        res.fold(
                            onSuccess = {
                                editingRepayment = null
                                dialogError = null
                            },
                            onFailure = { err ->
                                dialogError = err.localizedMessage ?: "কিস্তি সম্পাদনা ব্যর্থ হয়েছে।"
                            }
                        )
                    }
                }
            )
        }

        deletingRepayment?.let { rep ->
            DeleteLoanRepaymentConfirmDialog(
                repayment = rep,
                currencySymbol = currency,
                isSubmitting = dialogSubmitting || isBusy,
                serverError = dialogError,
                onDismiss = {
                    if (!dialogSubmitting) {
                        deletingRepayment = null
                        dialogError = null
                    }
                },
                onConfirmDelete = {
                    dialogSubmitting = true
                    onDeleteRepayment(rep) { res ->
                        dialogSubmitting = false
                        res.fold(
                            onSuccess = {
                                deletingRepayment = null
                                dialogError = null
                            },
                            onFailure = { err ->
                                dialogError = err.localizedMessage ?: "কিস্তি মুছে ফেলা যায়নি।"
                            }
                        )
                    }
                }
            )
        }

        if (showAuditDialog) {
            LedgerAuditHistoryDialog(
                member = activeMember,
                customEntries = customEntries,
                activityLogs = activityLogs,
                numberMode = numberMode,
                onDismiss = { showAuditDialog = false }
            )
        }
    }

    if (activeMember == null) {
        Box(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyStateCard(
                icon = Icons.Rounded.MenuBook,
                title = "কোনো সদস্য পাওয়া যায়নি",
                subtitle = if (isAdmin) "হিসাব খাতা দেখতে প্রথমে একজন সদস্য যোগ করুন।" else "আপনার প্রোফাইল লোড হলে হিসাব খাতা দেখা যাবে।"
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("money_ledger_screen"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Header Banner Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(SomitiBlueDeep, SomitiBluePrimary, SomitiSkyBlue)
                            )
                        )
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                MemberAvatarImage(
                                    name = activeMember.name,
                                    photoUrl = activeMember.photoUrl,
                                    size = 46.dp,
                                    modifier = Modifier.border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (isAdmin) "সদস্যের ডিজিটাল হিসাব খাতা" else "আমার টাকা হিসাব খাতা",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.88f)
                                    )
                                    FullPersonNameText(
                                        name = activeMember.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "আইডি: ${activeMember.memberCode} • $periodLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White.copy(alpha = 0.2f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        numberMode = if (numberMode == LedgerNumberMode.BENGALI) {
                                            LedgerNumberMode.ENGLISH
                                        } else {
                                            LedgerNumberMode.BENGALI
                                        }
                                    }
                                    .testTag("ledger_number_toggle_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Translate,
                                        contentDescription = "সংখ্যা মোড পরিবর্তন",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (numberMode == LedgerNumberMode.BENGALI) "বাংলা" else "123",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        // Action row: PDF Download + Admin Add + Admin Audit History
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val res = ReportExporter.exportMemberMoneyLedgerPdfAndShare(
                                        context = context,
                                        settings = settings,
                                        member = activeMember,
                                        report = report,
                                        periodLabel = periodLabel,
                                        numberMode = numberMode
                                    )
                                    res.fold(
                                        onSuccess = { onExportMessage("ডিজিটাল হিসাব খাতার PDF প্রস্তুত হয়েছে!") },
                                        onFailure = { err ->
                                            onExportMessage("PDF তৈরি করা যায়নি: ${err.localizedMessage ?: "ত্রুটি"}")
                                        }
                                    )
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("ledger_pdf_export_btn")
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("PDF ডাউনলোড", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            }

                            if (isAdmin) {
                                Button(
                                    onClick = {
                                        dialogError = null
                                        editingCustomEntry = null
                                        showAddDialog = true
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = SomitiBlueDeep
                                    ),
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("ledger_add_transaction_btn")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("নতুন লেনদেন", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }

                                OutlinedButton(
                                    onClick = { showAuditDialog = true },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("ledger_audit_history_btn")
                                ) {
                                    Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("অডিট ইতিহাস", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Admin Member Selector & Search (Separate Ledger Per Member)
        if (isAdmin) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "সদস্য নির্বাচন করুন (প্রত্যেক সদস্যের আলাদা হিসাব খাতা)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        SomitiSearchField(
                            query = memberSearch,
                            onQueryChange = { memberSearch = it },
                            placeholder = "সদস্যের নাম, আইডি বা মোবাইল দিয়ে খুঁজুন...",
                            tag = "ledger_member_search_input"
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(filteredMembers, key = { it.id }) { m ->
                                val selected = m.id == activeMember.id
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) SomitiBluePrimary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .minimumInteractiveComponentSize()
                                        .clickable { selectedMemberId = m.id }
                                        .testTag("ledger_member_chip_${m.memberCode}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MemberAvatarImage(name = m.name, photoUrl = m.photoUrl, size = 24.dp)
                                        Column {
                                            Text(
                                                text = m.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = m.memberCode,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Summary KPI Cards (মোট জমা, মোট উত্তোলন, বর্তমান ব্যালেন্স) + Account Snapshot
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LedgerKpiBox(
                        title = "মোট জমা",
                        value = MoneyLedgerCalculator.formatAmount(report.totalCredit, currency, numberMode),
                        accent = SomitiGreenPrimary,
                        icon = Icons.Rounded.ArrowDownward,
                        modifier = Modifier.weight(1f).testTag("ledger_kpi_total_credit")
                    )
                    LedgerKpiBox(
                        title = "মোট উত্তোলন",
                        value = MoneyLedgerCalculator.formatAmount(report.totalDebit, currency, numberMode),
                        accent = SomitiRedError,
                        icon = Icons.Rounded.ArrowUpward,
                        modifier = Modifier.weight(1f).testTag("ledger_kpi_total_debit")
                    )
                    LedgerKpiBox(
                        title = "বর্তমান ব্যালেন্স",
                        value = MoneyLedgerCalculator.formatAmount(report.closingBalance, currency, numberMode),
                        accent = SomitiBluePrimary,
                        icon = Icons.Rounded.AccountBalanceWallet,
                        modifier = Modifier.weight(1f).testTag("ledger_kpi_closing_balance")
                    )
                }

                // Secondary account strip (সঞ্চয় ব্যালেন্স vs বকেয়া ঋণ)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "সঞ্চয় স্থিতি: ${MoneyLedgerCalculator.formatAmount(activeMember.totalSavings, currency, numberMode)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SomitiGreenPrimary
                        )
                        Text(
                            text = "বকেয়া ঋণ: ${MoneyLedgerCalculator.formatAmount(activeMemberLoanDue, currency, numberMode)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (activeMemberLoanDue > 0.0) SomitiAmberPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 4. Period (Year / Month) + Category + Order Filters
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Year dropdown
                        Box {
                            FilterChip(
                                selected = selectedYear.isNotBlank(),
                                onClick = { yearMenuOpen = true },
                                leadingIcon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = {
                                    Text(
                                        if (selectedYear.isBlank()) "সব বছর"
                                        else MoneyLedgerCalculator.formatDigits(selectedYear, numberMode)
                                    )
                                },
                                modifier = Modifier.testTag("ledger_year_filter_chip")
                            )
                            DropdownMenu(expanded = yearMenuOpen, onDismissRequest = { yearMenuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("সব বছর") },
                                    onClick = { selectedYear = ""; yearMenuOpen = false }
                                )
                                report.availableYears.forEach { y ->
                                    DropdownMenuItem(
                                        text = { Text(MoneyLedgerCalculator.formatDigits(y, numberMode)) },
                                        onClick = { selectedYear = y; yearMenuOpen = false }
                                    )
                                }
                            }
                        }

                        // Month dropdown
                        Box {
                            FilterChip(
                                selected = selectedMonth.isNotBlank(),
                                onClick = { monthMenuOpen = true },
                                trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = { Text(MoneyLedgerCalculator.monthLabel(selectedMonth, numberMode)) },
                                modifier = Modifier.testTag("ledger_month_filter_chip")
                            )
                            DropdownMenu(expanded = monthMenuOpen, onDismissRequest = { monthMenuOpen = false }) {
                                MoneyLedgerCalculator.monthOptions().forEach { (mm, labelBn) ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (mm.isBlank()) labelBn
                                                else MoneyLedgerCalculator.monthLabel(mm, numberMode)
                                            )
                                        },
                                        onClick = { selectedMonth = mm; monthMenuOpen = false }
                                    )
                                }
                            }
                        }

                        // Chronological Sort toggle
                        FilterChip(
                            selected = newestFirst,
                            onClick = { newestFirst = !newestFirst },
                            leadingIcon = { Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(if (newestFirst) "নতুন → পুরনো" else "পুরনো → নতুন") },
                            modifier = Modifier.testTag("ledger_sort_order_chip")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LedgerCategoryFilter.entries.forEach { cat ->
                            FilterChip(
                                selected = categoryFilter == cat,
                                onClick = { categoryFilter = cat },
                                label = { Text(cat.labelBn) },
                                modifier = Modifier.testTag("ledger_category_${cat.name.lowercase()}")
                            )
                        }
                    }

                    if ((selectedYear.isNotBlank() || selectedMonth.isNotBlank()) && report.openingBalance != 0.0) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("পূর্ববর্তী জের (Opening Balance)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = MoneyLedgerCalculator.formatAmount(report.openingBalance, currency, numberMode),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SomitiBluePrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Modern Khata Ledger Table
        item {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("ledger_table_container"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val useHorizontalFallback = maxWidth < 360.dp
                    val tableWidth = if (useHorizontalFallback) 420.dp else maxWidth
                    val actionColWidth = if (isAdmin) 38.dp else 0.dp
                    val dataWidth = tableWidth - actionColWidth
                    val colDate = dataWidth * 0.17f
                    val colDesc = dataWidth * 0.35f
                    val colMoney = dataWidth * 0.16f

                    val tableModifier = if (useHorizontalFallback) {
                        Modifier.width(tableWidth).horizontalScroll(rememberScrollState())
                    } else {
                        Modifier.fillMaxWidth()
                    }

                    Column(modifier = tableModifier) {
                        // Table Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SomitiBlueDeep)
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LedgerHeaderCell("তারিখ", colDate, TextAlign.Start)
                            LedgerHeaderCell("বিবরণ", colDesc, TextAlign.Start)
                            LedgerHeaderCell("জমা", colMoney, TextAlign.End)
                            LedgerHeaderCell("উত্তোলন", colMoney, TextAlign.End)
                            LedgerHeaderCell("ব্যালেন্স", colMoney, TextAlign.End)
                            if (isAdmin) {
                                Spacer(Modifier.width(actionColWidth))
                            }
                        }

                        if (report.rows.isEmpty()) {
                            Box(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
                                EmptyStateCard(
                                    icon = Icons.Rounded.MenuBook,
                                    title = "নির্বাচিত সময়ে কোনো লেনদেন নেই",
                                    subtitle = "অন্য মাস/বছর বা 'সব লেনদেন' নির্বাচন করে সম্পূর্ণ হিসাব খাতা দেখুন।"
                                )
                            }
                        } else {
                            Column {
                                report.rows.forEachIndexed { idx, row ->
                                    LedgerTableRowItem(
                                        row = row,
                                        index = idx,
                                        isAdmin = isAdmin,
                                        currency = currency,
                                        numberMode = numberMode,
                                        colDate = colDate,
                                        colDesc = colDesc,
                                        colMoney = colMoney,
                                        actionColWidth = actionColWidth,
                                        onEditRow = { target ->
                                            dialogError = null
                                            when (target.source) {
                                                LedgerRowSource.SAVINGS -> editingSavingsTx = target.savingsTx
                                                LedgerRowSource.LOAN -> editingLoan = target.loanRecord
                                                LedgerRowSource.REPAYMENT -> editingRepayment = target.repaymentRecord
                                                LedgerRowSource.CUSTOM_LEDGER -> editingCustomEntry = target.customEntry
                                                else -> Unit
                                            }
                                        },
                                        onDeleteRow = { target ->
                                            dialogError = null
                                            when (target.source) {
                                                LedgerRowSource.SAVINGS -> deletingSavingsTx = target.savingsTx
                                                LedgerRowSource.LOAN -> deletingLoan = target.loanRecord
                                                LedgerRowSource.REPAYMENT -> deletingRepayment = target.repaymentRecord
                                                LedgerRowSource.CUSTOM_LEDGER -> deletingCustomEntry = target.customEntry
                                                else -> Unit
                                            }
                                        },
                                        onReverseSavingsRow = { tx ->
                                            dialogError = null
                                            reversingSavingsTx = tx
                                        }
                                    )
                                    if (idx < report.rows.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                                    }
                                }
                            }

                            // Closing Totals Footer Row
                            HorizontalDivider(thickness = 1.5.dp, color = SomitiBluePrimary.copy(alpha = 0.45f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "মোট (${MoneyLedgerCalculator.formatDigits(report.rows.size.toString(), numberMode)}টি)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(colDate + colDesc)
                                )
                                Text(
                                    text = MoneyLedgerCalculator.formatAmount(report.totalCredit, currency, numberMode),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SomitiGreenPrimary,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(colMoney)
                                )
                                Text(
                                    text = MoneyLedgerCalculator.formatAmount(report.totalDebit, currency, numberMode),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SomitiRedError,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(colMoney)
                                )
                                Text(
                                    text = MoneyLedgerCalculator.formatAmount(report.closingBalance, currency, numberMode),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = SomitiBlueDeep,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(colMoney)
                                )
                                if (isAdmin) {
                                    Spacer(Modifier.width(actionColWidth))
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun LedgerKpiBox(
    title: String,
    value: String,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(13.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                softWrap = true,
                overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
private fun LedgerHeaderCell(
    text: String,
    width: Dp,
    textAlign: TextAlign
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        textAlign = textAlign,
        modifier = Modifier.width(width).padding(horizontal = 2.dp)
    )
}

@Composable
private fun LedgerTableRowItem(
    row: MoneyLedgerRow,
    index: Int,
    isAdmin: Boolean,
    currency: String,
    numberMode: LedgerNumberMode,
    colDate: Dp,
    colDesc: Dp,
    colMoney: Dp,
    actionColWidth: Dp,
    onEditRow: (MoneyLedgerRow) -> Unit,
    onDeleteRow: (MoneyLedgerRow) -> Unit,
    onReverseSavingsRow: (SavingsTransaction) -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val bg = if (index % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f) else Color.Transparent
    val isMfsSavings = row.savingsTx?.let {
        SavingsLoanReconciliation.isOnlineMfsBackedSavings(it.transactionCode, it.paymentRecordId)
    } == true

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 9.dp)
            .testTag("ledger_row_${row.rowKey}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Date
        Text(
            text = MoneyLedgerCalculator.formatCompactDate(row.dateIso, numberMode),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(colDate).padding(end = 3.dp),
            softWrap = true
        )

        // 2. Description + Type Pill + Ref Code
        Column(
            modifier = Modifier.width(colDesc).padding(end = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = row.description,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                softWrap = true,
                overflow = TextOverflow.Clip
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StatusPill(
                    text = row.typeBadgeBn,
                    color = when {
                        row.creditAmount > 0 -> SomitiGreenPrimary
                        row.debitAmount > 0 -> SomitiRedError
                        else -> SomitiBluePrimary
                    }
                )
                if (row.referenceCode.isNotBlank()) {
                    Text(
                        text = row.referenceCode,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        softWrap = true
                    )
                }
            }
            if (row.editHistory.isNotEmpty()) {
                Text(
                    text = "সংশোধিত (${MoneyLedgerCalculator.formatDigits(row.editHistory.size.toString(), numberMode)} বার)",
                    style = MaterialTheme.typography.labelSmall,
                    color = SomitiAmberPrimary
                )
            }
        }

        // 3. Deposit (Credit)
        Text(
            text = if (row.creditAmount > 0) MoneyLedgerCalculator.formatAmount(row.creditAmount, currency, numberMode) else "—",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (row.creditAmount > 0) FontWeight.Bold else FontWeight.Normal,
            color = if (row.creditAmount > 0) SomitiGreenPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            softWrap = true,
            modifier = Modifier.width(colMoney).padding(horizontal = 2.dp)
        )

        // 4. Withdrawal / Loan (Debit)
        Text(
            text = if (row.debitAmount > 0) MoneyLedgerCalculator.formatAmount(row.debitAmount, currency, numberMode) else "—",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (row.debitAmount > 0) FontWeight.Bold else FontWeight.Normal,
            color = if (row.debitAmount > 0) SomitiRedError else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            softWrap = true,
            modifier = Modifier.width(colMoney).padding(horizontal = 2.dp)
        )

        // 5. Running Balance
        Text(
            text = MoneyLedgerCalculator.formatAmount(row.runningBalance, currency, numberMode),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (row.runningBalance < 0) SomitiRedError else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            softWrap = true,
            modifier = Modifier.width(colMoney).padding(horizontal = 2.dp)
        )

        // 6. Admin Row Menu
        if (isAdmin) {
            Box(
                modifier = Modifier.width(actionColWidth),
                contentAlignment = Alignment.Center
            ) {
                if (row.canEdit || row.canDelete) {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("ledger_row_menu_${row.rowKey}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "লেনদেন অ্যাকশন মেনু",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (row.canEdit) {
                            DropdownMenuItem(
                                text = { Text("সম্পাদনা করুন") },
                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    onEditRow(row)
                                },
                                modifier = Modifier.testTag("ledger_row_edit_${row.rowKey}")
                            )
                        }
                        if (isMfsSavings && row.savingsTx != null) {
                            DropdownMenuItem(
                                text = { Text("রিভার্স / সমন্বয় করুন") },
                                leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    onReverseSavingsRow(row.savingsTx)
                                }
                            )
                        } else if (row.canDelete) {
                            DropdownMenuItem(
                                text = { Text("মুছে ফেলুন", color = SomitiRedError) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = SomitiRedError)
                                },
                                onClick = {
                                    menuOpen = false
                                    onDeleteRow(row)
                                },
                                modifier = Modifier.testTag("ledger_row_delete_${row.rowKey}")
                            )
                        }
                    }
                }
            }
        }
    }
}
