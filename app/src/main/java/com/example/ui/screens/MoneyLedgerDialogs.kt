package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.data.ActivityLog
import com.example.data.LoanRecord
import com.example.data.LoanRepayment
import com.example.data.Member
import com.example.data.MemberLedgerEntry
import com.example.data.SocietyConstants
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FullPersonNameText
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters
import com.example.util.LedgerNumberMode
import com.example.util.MoneyLedgerCalculator
import com.example.util.PhoneAndInputValidator
import com.example.util.SavingsTermHelper
import com.example.util.SavingsTermType

enum class LedgerCreateKind(val labelBn: String) {
    SAVINGS_DEPOSIT("সঞ্চয় জমা"),
    SAVINGS_WITHDRAWAL("সঞ্চয় উত্তোলন"),
    LOAN_REPAYMENT("ঋণের কিস্তি"),
    OTHER_CREDIT("অন্যান্য জমা"),
    OTHER_DEBIT("অন্যান্য উত্তোলন")
}

@Composable
fun AddOrEditLedgerTransactionDialog(
    member: Member,
    existingEntry: MemberLedgerEntry?,
    memberLoans: List<LoanRecord>,
    currencySymbol: String,
    isSubmitting: Boolean,
    serverError: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onCreateSavings: (type: String, amount: Double, paymentMethod: String, depositDate: String, description: String, customCode: String, savingsType: String, durationCount: Int, startDate: String, endDate: String) -> Unit,
    onCreateRepayment: (loan: LoanRecord, amount: Double, paymentMethod: String, paymentDate: String, remarks: String, customCode: String) -> Unit,
    onSaveCustomEntry: (
        existing: MemberLedgerEntry?,
        entryKind: String,
        direction: String,
        amount: Double,
        paymentMethod: String,
        entryDate: String,
        description: String,
        referenceId: String,
        editReason: String
    ) -> Unit
) {
    val isEditing = existingEntry != null
    val activeLoans = remember(memberLoans) {
        memberLoans.filter { it.status in listOf("APPROVED", "ACTIVE", "OVERDUE") && it.remainingBalance > 0.01 }
    }

    var createKind by remember(existingEntry?.id) {
        mutableStateOf(
            when {
                existingEntry == null -> LedgerCreateKind.SAVINGS_DEPOSIT
                existingEntry.direction == "DEBIT" -> LedgerCreateKind.OTHER_DEBIT
                else -> LedgerCreateKind.OTHER_CREDIT
            }
        )
    }
    var selectedLoan by remember(member.id, activeLoans) { mutableStateOf(activeLoans.firstOrNull()) }
    var loanDropdownOpen by remember { mutableStateOf(false) }

    var amountText by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.amount?.toString().orEmpty())
    }
    var paymentMethod by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.paymentMethod?.ifBlank { "CASH" } ?: "CASH")
    }
    var entryDate by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.entryDate?.ifBlank { BengaliFormatters.todayIsoDate() } ?: BengaliFormatters.todayIsoDate())
    }
    var description by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.description.orEmpty())
    }
    var referenceId by remember(existingEntry?.id) {
        mutableStateOf(existingEntry?.referenceId.orEmpty())
    }
    var editReason by remember(existingEntry?.id) { mutableStateOf("") }
    var savingsTermType by remember(existingEntry?.id) { mutableStateOf(SavingsTermType.MONTHLY.code) }
    var savingsDurationText by remember(existingEntry?.id) { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    val displayError = localError ?: serverError
    val cleanSavingsDate = SavingsTermHelper.normalizeIsoDate(entryDate)
    val parsedSavingsDuration = SavingsTermHelper.parsePositiveDuration(savingsDurationText)
    val calculatedSavingsEndDate = if (!isEditing && createKind == LedgerCreateKind.SAVINGS_DEPOSIT && parsedSavingsDuration != null && SavingsTermHelper.isValidIsoDate(cleanSavingsDate)) {
        SavingsTermHelper.calculateEndDate(cleanSavingsDate, savingsTermType, parsedSavingsDuration)
    } else {
        ""
    }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Text(
                text = if (isEditing) "হিসাব খাতার এন্ট্রি সম্পাদনা (${existingEntry!!.entryCode})"
                else "হিসাব খাতায় নতুন লেনদেন",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        FullPersonNameText(
                            name = "${member.name} (${member.memberCode})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "বর্তমান সঞ্চয়: ${BengaliFormatters.formatTaka(member.totalSavings, currencySymbol)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text("লেনদেনের ধরন *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                val availableKinds = if (isEditing) {
                    listOf(LedgerCreateKind.OTHER_CREDIT, LedgerCreateKind.OTHER_DEBIT)
                } else {
                    LedgerCreateKind.entries
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableKinds.forEach { kind ->
                        FilterChip(
                            selected = createKind == kind,
                            onClick = {
                                createKind = kind
                                localError = null
                                onClearError()
                                if (kind == LedgerCreateKind.LOAN_REPAYMENT && selectedLoan == null) {
                                    selectedLoan = activeLoans.firstOrNull()
                                }
                            },
                            label = { Text(kind.labelBn) },
                            modifier = Modifier.testTag("ledger_kind_${kind.name.lowercase()}")
                        )
                    }
                }

                if (!isEditing && createKind == LedgerCreateKind.LOAN_REPAYMENT) {
                    if (activeLoans.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "এই সদস্যের বর্তমানে কোনো সক্রিয়/অনুমোদিত ঋণ বকেয়া নেই।",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else {
                        Box {
                            OutlinedTextField(
                                value = selectedLoan?.let {
                                    "${it.loanCode} • বকেয়া: ${BengaliFormatters.formatTaka(it.remainingBalance, currencySymbol)}"
                                } ?: "ঋণ নির্বাচন করুন",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("ঋণ নির্বাচন করুন *") },
                                trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null) },
                                modifier = Modifier.fillMaxWidth().testTag("ledger_repayment_loan_picker")
                            )
                            Box(modifier = Modifier.matchParentSize().clickable { loanDropdownOpen = true })
                            DropdownMenu(expanded = loanDropdownOpen, onDismissRequest = { loanDropdownOpen = false }) {
                                activeLoans.forEach { ln ->
                                    DropdownMenuItem(
                                        text = {
                                            Text("${ln.loanCode} (${ln.purpose}) • বকেয়া ${BengaliFormatters.formatTaka(ln.remainingBalance, currencySymbol)}")
                                        },
                                        onClick = {
                                            selectedLoan = ln
                                            loanDropdownOpen = false
                                            if (amountText.isBlank()) {
                                                amountText = ln.monthlyInstallment.coerceAtMost(ln.remainingBalance).toString()
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; localError = null; onClearError() },
                    label = { Text("টাকার পরিমাণ ($currencySymbol) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ledger_tx_amount_input")
                )

                Text("পেমেন্ট পদ্ধতি", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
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
                    value = entryDate,
                    onValueChange = { entryDate = it; localError = null; onClearError() },
                    label = {
                        Text(
                            if (!isEditing && createKind == LedgerCreateKind.SAVINGS_DEPOSIT) "শুরুর তারিখ (YYYY-MM-DD) *" else "তারিখ (YYYY-MM-DD) *"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ledger_tx_date_input")
                )

                if (!isEditing && createKind == LedgerCreateKind.SAVINGS_DEPOSIT) {
                    Text("সঞ্চয়ের ধরন ও মেয়াদ (ঐচ্ছিক)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SavingsTermType.entries.forEach { termOpt ->
                            FilterChip(
                                selected = savingsTermType == termOpt.code,
                                onClick = {
                                    savingsTermType = termOpt.code
                                    localError = null
                                    onClearError()
                                },
                                label = { Text(termOpt.labelBn) }
                            )
                        }
                    }
                    val termEnum = SavingsTermType.fromCodeOrNull(savingsTermType) ?: SavingsTermType.MONTHLY
                    OutlinedTextField(
                        value = savingsDurationText,
                        onValueChange = { raw ->
                            savingsDurationText = raw.filter { ch -> ch in '0'..'9' || ch in '০'..'৯' }
                            localError = null
                            onClearError()
                        },
                        label = { Text("${termEnum.inputLabelBn.removeSuffix(" *")} (ঐচ্ছিক)") },
                        placeholder = { Text(termEnum.placeholderBn) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (parsedSavingsDuration != null && calculatedSavingsEndDate.isNotBlank()) {
                        Text(
                            text = "${SavingsTermHelper.formatTypeAndDurationBn(savingsTermType, parsedSavingsDuration)} • শেষের তারিখ: ${BengaliFormatters.formatIsoDateBn(calculatedSavingsEndDate)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it; localError = null; onClearError() },
                    label = { Text("বিবরণ / নোট *") },
                    placeholder = { Text("যেমন: মাসিক সঞ্চয় / নগদ সমন্বয়") },
                    modifier = Modifier.fillMaxWidth().testTag("ledger_tx_desc_input")
                )

                OutlinedTextField(
                    value = referenceId,
                    onValueChange = { referenceId = it; localError = null; onClearError() },
                    label = { Text("রেফারেন্স / রসিদ / TX ID (ঐচ্ছিক)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ledger_tx_ref_input")
                )

                if (isEditing) {
                    OutlinedTextField(
                        value = editReason,
                        onValueChange = { editReason = it; localError = null; onClearError() },
                        label = { Text("সংশোধনের কারণ (অডিট ইতিহাসের জন্য)") },
                        modifier = Modifier.fillMaxWidth().testTag("ledger_tx_edit_reason_input")
                    )
                }

                if (displayError != null) {
                    Text(displayError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting && (isEditing || createKind != LedgerCreateKind.LOAN_REPAYMENT || activeLoans.isNotEmpty()),
                onClick = {
                    onClearError()
                    val amt = PhoneAndInputValidator.parseLocalizedDouble(amountText)
                    val cleanDate = entryDate.trim()
                    val cleanDesc = description.trim()
                    val cleanRef = referenceId.trim().take(40)
                    when {
                        amt == null || amt <= 0.0 -> localError = "সঠিক টাকার পরিমাণ লিখুন।"
                        cleanDate.length !in 8..15 -> localError = "সঠিক তারিখ লিখুন (YYYY-MM-DD)।"
                        cleanRef.isNotBlank() && !PhoneAndInputValidator.isValidCustomCode(cleanRef) ->
                            localError = "রেফারেন্স কোড ৩-৪০ অক্ষরের ইংরেজি বর্ণ/সংখ্যা/'-'/'_' হতে হবে।"
                        !isEditing && createKind == LedgerCreateKind.SAVINGS_WITHDRAWAL && amt > member.totalSavings ->
                            localError = "সদস্যের বর্তমান সঞ্চয় (${BengaliFormatters.formatTaka(member.totalSavings, currencySymbol)}) এর বেশি উত্তোলন করা যাবে না।"
                        !isEditing && createKind == LedgerCreateKind.LOAN_REPAYMENT -> {
                            val ln = selectedLoan
                            if (ln == null) {
                                localError = "ঋণ নির্বাচন করুন।"
                            } else if (amt > ln.remainingBalance + 1.0) {
                                localError = "বকেয়া (${BengaliFormatters.formatTaka(ln.remainingBalance, currencySymbol)}) এর বেশি কিস্তি দেওয়া যাবে না।"
                            } else {
                                onCreateRepayment(ln, amt, paymentMethod, cleanDate, cleanDesc, cleanRef)
                            }
                        }
                        !isEditing && createKind == LedgerCreateKind.SAVINGS_DEPOSIT -> {
                            val hasDurText = savingsDurationText.isNotBlank()
                            if (hasDurText && parsedSavingsDuration == null) {
                                localError = "মেয়াদের জন্য ১ বা তার বেশি ধনাত্মক পূর্ণসংখ্যা লিখুন।"
                            } else if (hasDurText && !SavingsTermHelper.isValidIsoDate(cleanSavingsDate)) {
                                localError = "সঠিক শুরুর তারিখ লিখুন (YYYY-MM-DD)।"
                            } else if (parsedSavingsDuration != null) {
                                onCreateSavings("DEPOSIT", amt, paymentMethod, cleanSavingsDate, cleanDesc, cleanRef, savingsTermType, parsedSavingsDuration, cleanSavingsDate, calculatedSavingsEndDate)
                            } else {
                                onCreateSavings("DEPOSIT", amt, paymentMethod, cleanDate, cleanDesc, cleanRef, "", 0, "", "")
                            }
                        }
                        !isEditing && createKind == LedgerCreateKind.SAVINGS_WITHDRAWAL ->
                            onCreateSavings("WITHDRAWAL", amt, paymentMethod, cleanDate, cleanDesc, cleanRef, "", 0, "", "")
                        else -> {
                            if (cleanDesc.length < 2) {
                                localError = "বিবরণ কমপক্ষে ২ অক্ষরের লিখুন।"
                            } else {
                                val dir = if (createKind == LedgerCreateKind.OTHER_DEBIT) "DEBIT" else "CREDIT"
                                val kind = existingEntry?.entryKind?.ifBlank { "OTHER" } ?: "OTHER"
                                onSaveCustomEntry(existingEntry, kind, dir, amt, paymentMethod, cleanDate, cleanDesc, cleanRef, editReason.trim())
                            }
                        }
                    }
                },
                modifier = Modifier.testTag("ledger_tx_save_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("সংরক্ষণ হচ্ছে...")
                } else {
                    Text(if (isEditing) "হালনাগাদ করুন" else "সংরক্ষণ করুন")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("বাতিল") }
        }
    )
}

@Composable
fun DeleteCustomLedgerConfirmDialog(
    entry: MemberLedgerEntry,
    currencySymbol: String,
    isSubmitting: Boolean,
    serverError: String?,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("খাতার এন্ট্রি মুছে ফেলবেন?", fontWeight = FontWeight.Bold, color = SomitiRedError) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("এই এন্ট্রিটি মুছে ফেলা হলে অডিট লগে সম্পূর্ণ রেকর্ড সংরক্ষিত থাকবে।")
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("কোড: ${entry.entryCode}", fontWeight = FontWeight.Bold)
                        Text("বিবরণ: ${entry.description}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "পরিমাণ: ${BengaliFormatters.formatTaka(entry.amount, currencySymbol)} (${if (entry.direction == "DEBIT") "উত্তোলন" else "জমা"})",
                            fontWeight = FontWeight.SemiBold,
                            color = SomitiRedError
                        )
                        Text("তারিখ: ${BengaliFormatters.formatIsoDateBn(entry.entryDate)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (serverError != null) {
                    Text(serverError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = SomitiRedError),
                modifier = Modifier.testTag("confirm_delete_custom_ledger_btn")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("মুছে ফেলা হচ্ছে...")
                } else {
                    Text("হ্যাঁ, মুছে ফেলুন")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("বাতিল") }
        }
    )
}

@Composable
fun EditLoanRepaymentDialog(
    repayment: LoanRepayment,
    currencySymbol: String,
    isSubmitting: Boolean,
    serverError: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (newAmount: Double, newMethod: String, newDate: String, newRemarks: String) -> Unit
) {
    var amountText by remember(repayment.id) { mutableStateOf(repayment.amount.toString()) }
    var paymentMethod by remember(repayment.id) { mutableStateOf(repayment.paymentMethod.ifBlank { "CASH" }) }
    var paymentDate by remember(repayment.id) { mutableStateOf(repayment.paymentDate.ifBlank { BengaliFormatters.todayIsoDate() }) }
    var remarks by remember(repayment.id) { mutableStateOf(repayment.remarks) }
    var localError by remember { mutableStateOf<String?>(null) }
    val displayError = localError ?: serverError

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("কিস্তি রেকর্ড সম্পাদনা (${repayment.repaymentCode})", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "সদস্য: ${repayment.memberName} • ঋণ আইডি: ${repayment.loanId}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; localError = null; onClearError() },
                    label = { Text("কিস্তির পরিমাণ ($currencySymbol) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_repayment_amount_input")
                )
                Text("পেমেন্ট পদ্ধতি", style = MaterialTheme.typography.labelMedium)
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
                    value = paymentDate,
                    onValueChange = { paymentDate = it; localError = null; onClearError() },
                    label = { Text("তারিখ (YYYY-MM-DD) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_repayment_date_input")
                )
                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it; localError = null; onClearError() },
                    label = { Text("মন্তব্য / বিবরণ") },
                    modifier = Modifier.fillMaxWidth().testTag("edit_repayment_remarks_input")
                )
                if (displayError != null) {
                    Text(displayError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    onClearError()
                    val amt = PhoneAndInputValidator.parseLocalizedDouble(amountText)
                    val cleanDate = paymentDate.trim()
                    when {
                        amt == null || amt <= 0.0 -> localError = "সঠিক কিস্তির পরিমাণ লিখুন।"
                        cleanDate.length !in 8..15 -> localError = "সঠিক তারিখ লিখুন (YYYY-MM-DD)।"
                        else -> onSave(amt, paymentMethod, cleanDate, remarks.trim())
                    }
                },
                modifier = Modifier.testTag("save_edit_repayment_btn")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("সংরক্ষণ হচ্ছে...")
                } else {
                    Text("হালনাগাদ করুন")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("বাতিল") }
        }
    )
}

@Composable
fun DeleteLoanRepaymentConfirmDialog(
    repayment: LoanRepayment,
    currencySymbol: String,
    isSubmitting: Boolean,
    serverError: String?,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("কিস্তি রেকর্ড মুছে ফেলবেন?", fontWeight = FontWeight.Bold, color = SomitiRedError) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("এই কিস্তিটি মুছে ফেলা হলে সংশ্লিষ্ট ঋণের বকেয়া ও সদস্যের মোট পরিশোধ স্বয়ংক্রিয়ভাবে পুনরায় হিসাব হবে।")
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("কোড: ${repayment.repaymentCode} (ঋণ: ${repayment.loanId})", fontWeight = FontWeight.Bold)
                        Text("সদস্য: ${repayment.memberName}", style = MaterialTheme.typography.bodySmall)
                        Text("পরিমাণ: ${BengaliFormatters.formatTaka(repayment.amount, currencySymbol)}", fontWeight = FontWeight.SemiBold, color = SomitiRedError)
                        Text("তারিখ: ${BengaliFormatters.formatIsoDateBn(repayment.paymentDate)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (serverError != null) {
                    Text(serverError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = SomitiRedError),
                modifier = Modifier.testTag("confirm_delete_repayment_btn")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("মুছে ফেলা হচ্ছে...")
                } else {
                    Text("হ্যাঁ, মুছে ফেলুন")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("বাতিল") }
        }
    )
}

@Composable
fun LedgerAuditHistoryDialog(
    member: Member,
    customEntries: List<MemberLedgerEntry>,
    activityLogs: List<ActivityLog>,
    numberMode: LedgerNumberMode,
    onDismiss: () -> Unit
) {
    val memberCustomHistory = remember(customEntries, member.id) {
        customEntries
            .filter { it.memberId == member.id && it.editHistory.isNotEmpty() }
            .flatMap { entry ->
                entry.editHistory.reversed().map { hist ->
                    "${entry.entryCode}: $hist"
                }
            }
    }
    val memberLogs = remember(activityLogs, member.id, member.memberCode) {
        activityLogs.filter {
            it.entityId == member.id ||
                it.details.contains(member.memberCode, ignoreCase = true) ||
                it.details.contains(member.name, ignoreCase = true)
        }.take(40)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = SomitiAmberPrimary)
                Text("সম্পাদনা ও অডিট ইতিহাস", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FullPersonNameText(
                    name = "${member.name} (${member.memberCode})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (memberCustomHistory.isEmpty() && memberLogs.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Rounded.History,
                        title = "কোনো সম্পাদনা বা অডিট ইতিহাস নেই",
                        subtitle = "এই সদস্যের খাতায় কোনো পরিবর্তন করা হলে এখানে বিস্তারিত সংরক্ষিত থাকবে।"
                    )
                } else {
                    if (memberCustomHistory.isNotEmpty()) {
                        Text(
                            text = "খাতার এন্ট্রি পরিবর্তনের ইতিহাস",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SomitiAmberPrimary
                        )
                        memberCustomHistory.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = MoneyLedgerCalculator.formatDigits(item, numberMode),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                    if (memberLogs.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text(
                            text = "কার্যক্রম ও লেনদেন অডিট লগ",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SomitiGreenPrimary
                        )
                        memberLogs.forEach { log ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = log.action,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = log.details,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = "${log.actorName.ifBlank { "এডমিন" }} • ${BengaliFormatters.formatTimestampBn(log.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, modifier = Modifier.testTag("close_ledger_audit_dialog_btn")) {
                Text("বন্ধ করুন")
            }
        }
    )
}
