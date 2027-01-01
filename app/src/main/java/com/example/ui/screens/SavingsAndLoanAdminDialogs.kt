package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.data.LoanRecord
import com.example.data.LoanRepayment
import com.example.data.Member
import com.example.data.SavingsLoanReconciliation
import com.example.data.SavingsTransaction
import com.example.data.SocietyConstants
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters
import com.example.util.PhoneAndInputValidator
import com.example.util.SavingsTermHelper
import com.example.util.SavingsTermType

@Composable
fun EditSavingsTransactionDialog(
    tx: SavingsTransaction,
    members: List<Member>,
    currencySymbol: String,
    isSubmitting: Boolean,
    serverError: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (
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
        newEndDate: String
    ) -> Unit
) {
    val selectableMembers = remember(members, tx) {
        val active = members.filter { !it.role.equals("SUPER_ADMIN", ignoreCase = true) }
            .ifEmpty { members }
        if (active.any { it.id == tx.memberId }) active
        else listOf(
            Member(
                id = tx.memberId,
                userId = tx.memberUserId,
                memberCode = tx.memberCode,
                name = tx.memberName
            )
        ) + active
    }
    val isMfsBacked = remember(tx) {
        SavingsLoanReconciliation.isOnlineMfsBackedSavings(tx.transactionCode, tx.paymentRecordId)
    }

    var selectedMember by remember(tx.id) {
        mutableStateOf(selectableMembers.firstOrNull { it.id == tx.memberId } ?: selectableMembers.firstOrNull())
    }
    var memberMenuExpanded by remember { mutableStateOf(false) }
    var txType by remember(tx.id) { mutableStateOf(tx.type) }
    var amountText by remember(tx.id) { mutableStateOf(tx.amount.toString()) }
    var paymentMethod by remember(tx.id) { mutableStateOf(tx.paymentMethod.ifBlank { "CASH" }) }
    var depositDate by remember(tx.id) { mutableStateOf(tx.depositDate.ifBlank { BengaliFormatters.todayIsoDate() }) }
    var savingsType by remember(tx.id) { mutableStateOf(SavingsTermHelper.normalizeType(tx.savingsType)) }
    var durationText by remember(tx.id) {
        mutableStateOf(if (tx.durationCount > 0) tx.durationCount.toString() else "")
    }
    var transactionCode by remember(tx.id) { mutableStateOf(tx.transactionCode) }
    var description by remember(tx.id) { mutableStateOf(tx.description) }
    var localError by remember { mutableStateOf<String?>(null) }

    val cleanStartDate = SavingsTermHelper.normalizeIsoDate(depositDate)
    val parsedDuration = SavingsTermHelper.parsePositiveDuration(durationText)
    val computedEndDate = if (savingsType.isNotBlank() && parsedDuration != null && SavingsTermHelper.isValidIsoDate(cleanStartDate)) {
        SavingsTermHelper.calculateEndDate(cleanStartDate, savingsType, parsedDuration)
    } else {
        ""
    }

    val parsedAmount = PhoneAndInputValidator.parseLocalizedDouble(amountText) ?: 0.0
    val previewSameMember = selectedMember?.id == tx.memberId
    val previewBalance = selectedMember?.let { m ->
        if (previewSameMember) {
            SavingsLoanReconciliation.computeSameMemberSavingsBalanceAfterEdit(
                currentSavings = m.totalSavings,
                oldType = tx.type,
                oldAmount = tx.amount,
                newType = txType,
                newAmount = parsedAmount.coerceAtLeast(0.0)
            )
        } else {
            val eff = SavingsLoanReconciliation.signedSavingsEffect(txType, parsedAmount.coerceAtLeast(0.0))
            SavingsLoanReconciliation.round2(m.totalSavings + eff)
        }
    }
    val displayError = localError ?: serverError

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("সঞ্চয় রেকর্ড সম্পাদনা (${tx.transactionCode})", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isMfsBacked) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "এটি অনলাইন MFS/গেটওয়ে পেমেন্ট (${tx.paymentRecordId.ifBlank { tx.transactionCode }})। পেমেন্ট প্রুফ সুরক্ষিত রাখতে তারিখ, TX ID ও বিবরণ সম্পাদনা করা যাবে; টাকার পরিমাণ পরিবর্তনে 'রিভার্স / সমন্বয়' ব্যবহার করুন।",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = txType == "DEPOSIT",
                        onClick = { if (!isMfsBacked) txType = "DEPOSIT" },
                        enabled = !isMfsBacked,
                        label = { Text("সঞ্চয় জমা") }
                    )
                    FilterChip(
                        selected = txType == "WITHDRAWAL",
                        onClick = { if (!isMfsBacked) txType = "WITHDRAWAL" },
                        enabled = !isMfsBacked,
                        label = { Text("সঞ্চয় উত্তোলন") }
                    )
                }

                Box {
                    OutlinedTextField(
                        value = selectedMember?.let {
                            "${it.name} (${it.memberCode}) • ${BengaliFormatters.formatTaka(it.totalSavings, currencySymbol)}"
                        } ?: "সদস্য নির্বাচন করুন",
                        onValueChange = {},
                        readOnly = true,
                        enabled = !isMfsBacked,
                        label = { Text("সদস্য নির্বাচন *") },
                        trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!isMfsBacked) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { memberMenuExpanded = true }
                        )
                    }
                    DropdownMenu(
                        expanded = memberMenuExpanded,
                        onDismissRequest = { memberMenuExpanded = false }
                    ) {
                        selectableMembers.forEach { m ->
                            DropdownMenuItem(
                                text = {
                                    Text("${m.name} (${m.memberCode}) • ${BengaliFormatters.formatTaka(m.totalSavings, currencySymbol)}")
                                },
                                onClick = {
                                    selectedMember = m
                                    memberMenuExpanded = false
                                    localError = null
                                    onClearError()
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { if (!isMfsBacked) { amountText = it; localError = null; onClearError() } },
                    enabled = !isMfsBacked,
                    label = { Text("টাকার পরিমাণ ($currencySymbol) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_savings_amount_input")
                )

                if (previewBalance != null && parsedAmount > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (previewBalance < 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "সমন্বয়ের পর সদস্যের আনুমানিক সঞ্চয়: ${BengaliFormatters.formatTaka(previewBalance, currencySymbol)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (previewBalance < 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Text("পেমেন্ট পদ্ধতি", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SocietyConstants.PAYMENT_METHODS.forEach { method ->
                        FilterChip(
                            selected = paymentMethod == method,
                            onClick = { if (!isMfsBacked) paymentMethod = method },
                            enabled = !isMfsBacked,
                            label = { Text(BengaliFormatters.paymentMethodLabel(method)) }
                        )
                    }
                }

                OutlinedTextField(
                    value = depositDate,
                    onValueChange = { depositDate = it; localError = null; onClearError() },
                    label = {
                        Text(if (savingsType.isNotBlank() || txType == "DEPOSIT") "তারিখ / শুরুর তারিখ (YYYY-MM-DD) *" else "তারিখ (YYYY-MM-DD) *")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_savings_date_input")
                )

                if (txType == "DEPOSIT" || savingsType.isNotBlank()) {
                    Text(
                        text = "সঞ্চয়ের ধরন ও মেয়াদ (ঐচ্ছিক — পুরোনো রেকর্ডে না থাকলে ফাঁকা থাকবে)",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SavingsTermType.entries.forEach { opt ->
                            FilterChip(
                                selected = savingsType == opt.code,
                                onClick = {
                                    savingsType = if (savingsType == opt.code) {
                                        durationText = ""
                                        ""
                                    } else {
                                        opt.code
                                    }
                                    localError = null
                                    onClearError()
                                },
                                label = { Text(opt.labelBn) }
                            )
                        }
                    }
                    if (savingsType.isNotBlank()) {
                        val termEnum = SavingsTermType.fromCodeOrNull(savingsType) ?: SavingsTermType.MONTHLY
                        OutlinedTextField(
                            value = durationText,
                            onValueChange = { raw ->
                                durationText = raw.filter { ch -> ch in '0'..'9' || ch in '০'..'৯' }
                                localError = null
                                onClearError()
                            },
                            label = { Text(termEnum.inputLabelBn) },
                            placeholder = { Text(termEnum.placeholderBn) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("edit_savings_duration_input")
                        )
                        if (parsedDuration != null && computedEndDate.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${SavingsTermHelper.formatTypeAndDurationBn(savingsType, parsedDuration)} • শেষের তারিখ: ${BengaliFormatters.formatIsoDateBn(computedEndDate)} ($computedEndDate)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = transactionCode,
                    onValueChange = { transactionCode = it; localError = null; onClearError() },
                    label = { Text("Transaction ID *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_savings_tx_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it; localError = null; onClearError() },
                    label = { Text("বিবরণ / মন্তব্য") },
                    modifier = Modifier.fillMaxWidth().testTag("edit_savings_desc_input")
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
                    val m = selectedMember
                    val amt = PhoneAndInputValidator.parseLocalizedDouble(amountText)
                    val cleanCode = transactionCode.trim()
                    val cleanDate = SavingsTermHelper.normalizeIsoDate(depositDate)
                    when {
                        m == null -> localError = "সদস্য নির্বাচন করুন।"
                        amt == null || amt <= 0 -> localError = "সঠিক টাকার পরিমাণ লিখুন।"
                        cleanDate.length !in 4..20 -> localError = "সঠিক তারিখ লিখুন (YYYY-MM-DD)।"
                        savingsType.isNotBlank() && parsedDuration == null ->
                            localError = "মেয়াদের জন্য ১ বা তার বেশি ধনাত্মক পূর্ণসংখ্যা লিখুন।"
                        savingsType.isNotBlank() && !SavingsTermHelper.isValidIsoDate(cleanDate) ->
                            localError = "সঠিক শুরুর তারিখ লিখুন (YYYY-MM-DD)।"
                        !PhoneAndInputValidator.isValidCustomCode(cleanCode) ->
                            localError = "সঠিক Transaction ID লিখুন (৩-৪০ অক্ষর, শুধু ইংরেজি বর্ণ, সংখ্যা, '-' বা '_')।"
                        previewBalance != null && previewBalance < 0.0 ->
                            localError = "পরিবর্তনের পর সদস্যের সঞ্চয় ব্যালেন্স ঋণাত্মক হতে পারবে না।"
                        else -> {
                            val saveType = if (savingsType.isNotBlank() && parsedDuration != null) savingsType else ""
                            val saveDur = if (saveType.isNotBlank() && parsedDuration != null) parsedDuration else 0
                            val saveStart = if (saveType.isNotBlank()) cleanDate else ""
                            val saveEnd = if (saveType.isNotBlank()) computedEndDate else ""
                            onSave(m, txType, amt, paymentMethod, cleanDate, cleanCode, description.trim(), saveType, saveDur, saveStart, saveEnd)
                        }
                    }
                },
                modifier = Modifier.testTag("edit_savings_save_button")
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
fun DeleteSavingsConfirmDialog(
    tx: SavingsTransaction,
    memberCurrentSavings: Double?,
    currencySymbol: String,
    isSubmitting: Boolean,
    serverError: String?,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val projectedSavings = memberCurrentSavings?.let {
        SavingsLoanReconciliation.computeSavingsBalanceAfterDelete(it, tx.type, tx.amount)
    }
    val wouldGoNegative = projectedSavings != null && projectedSavings < 0.0

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("সঞ্চয় রেকর্ড মুছে ফেলবেন?", fontWeight = FontWeight.Bold, color = SomitiRedError) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("এই রেকর্ডটি মুছে ফেলা হলে সদস্যের মোট সঞ্চয় এবং সমিতির মোট সঞ্চয় স্বয়ংক্রিয়ভাবে সমন্বিত হবে।")
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("সদস্য: ${tx.memberName} (${tx.memberCode})", fontWeight = FontWeight.Bold)
                        Text("Transaction ID: ${tx.transactionCode}", style = MaterialTheme.typography.bodySmall)
                        Text("ধরন: ${BengaliFormatters.txTypeLabel(tx.type)} • ${BengaliFormatters.paymentMethodLabel(tx.paymentMethod)}", style = MaterialTheme.typography.bodySmall)
                        Text("পরিমাণ: ${BengaliFormatters.formatTaka(tx.amount, currencySymbol)}", fontWeight = FontWeight.SemiBold, color = SomitiRedError)
                        Text("তারিখ: ${BengaliFormatters.formatIsoDateBn(tx.depositDate)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (projectedSavings != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (wouldGoNegative) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (wouldGoNegative) {
                                "সতর্কতা: এটি মুছে ফেললে সদস্যের সঞ্চয় ব্যালেন্স ঋণাত্মক (${BengaliFormatters.formatTaka(projectedSavings, currencySymbol)}) হয়ে যাবে, তাই মুছে ফেলা যাবে না।"
                            } else {
                                "সমন্বয়ের পর সদস্যের নতুন সঞ্চয়: ${BengaliFormatters.formatTaka(projectedSavings, currencySymbol)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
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
                enabled = !isSubmitting && !wouldGoNegative,
                colors = ButtonDefaults.buttonColors(containerColor = SomitiRedError),
                modifier = Modifier.testTag("confirm_delete_savings_button")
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
fun ReverseOnlineSavingsDialog(
    tx: SavingsTransaction,
    currencySymbol: String,
    isSubmitting: Boolean,
    serverError: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onConfirmReverse: (amount: Double, reason: String) -> Unit
) {
    var amountText by remember(tx.id) { mutableStateOf(tx.amount.toString()) }
    var reason by remember(tx.id) { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    val displayError = localError ?: serverError

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("MFS পেমেন্ট রিভার্স / সমন্বয়", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${BengaliFormatters.paymentMethodLabel(tx.paymentMethod)} অনলাইন পেমেন্টের মূল রেকর্ড ও পেমেন্ট প্রুফ অক্ষত রেখে একটি অডিটেড সমন্বয় (Reversal) এন্ট্রি তৈরি হবে।",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Text("সদস্য: ${tx.memberName} (${tx.memberCode})", fontWeight = FontWeight.SemiBold)
                Text("মূল লেনদেন: ${tx.transactionCode} • ${BengaliFormatters.formatTaka(tx.amount, currencySymbol)}", style = MaterialTheme.typography.bodySmall)

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; localError = null; onClearError() },
                    label = { Text("সমন্বয়ের পরিমাণ ($currencySymbol) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reverse_savings_amount_input")
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it; localError = null; onClearError() },
                    label = { Text("রিভার্স / সমন্বয়ের কারণ *") },
                    placeholder = { Text("যেমন: ডুপ্লিকেট বা ভুল পেমেন্ট সমন্বয়") },
                    modifier = Modifier.fillMaxWidth().testTag("reverse_savings_reason_input")
                )
                if (displayError != null) {
                    Text(displayError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = SomitiAmberPrimary),
                onClick = {
                    onClearError()
                    val amt = PhoneAndInputValidator.parseLocalizedDouble(amountText)
                    val cleanReason = reason.trim()
                    when {
                        amt == null || amt <= 0.0 || amt > tx.amount + 0.009 ->
                            localError = "পরিমাণ ০ এর বেশি এবং মূল লেনদেনের (${BengaliFormatters.formatTaka(tx.amount, currencySymbol)}) মধ্যে হতে হবে।"
                        cleanReason.length < 3 ->
                            localError = "কমপক্ষে ৩ অক্ষরের কারণ লিখুন।"
                        else -> onConfirmReverse(amt, cleanReason)
                    }
                },
                modifier = Modifier.testTag("confirm_reverse_savings_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("সমন্বয় হচ্ছে...")
                } else {
                    Text("সমন্বয় নিশ্চিত করুন")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("বাতিল") }
        }
    )
}

@Composable
fun EditLoanDialog(
    loan: LoanRecord,
    members: List<Member>,
    repayments: List<LoanRepayment>,
    currencySymbol: String,
    isSubmitting: Boolean,
    serverError: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (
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
        disbursementRemarks: String
    ) -> Unit
) {
    val hasRepayments = remember(loan, repayments) {
        SavingsLoanReconciliation.hasLoanRepayments(
            repaymentCount = repayments.count { it.loanId == loan.id },
            paidAmount = loan.paidAmount
        )
    }
    val selectableMembers = remember(members, loan) {
        val active = members.filter { !it.role.equals("SUPER_ADMIN", ignoreCase = true) }
            .ifEmpty { members }
        if (active.any { it.id == loan.memberId }) active
        else listOf(
            Member(
                id = loan.memberId,
                userId = loan.memberUserId,
                memberCode = loan.memberCode,
                name = loan.memberName
            )
        ) + active
    }

    var selectedMember by remember(loan.id) {
        mutableStateOf(selectableMembers.firstOrNull { it.id == loan.memberId } ?: selectableMembers.firstOrNull())
    }
    var memberMenuExpanded by remember { mutableStateOf(false) }
    var principalText by remember(loan.id) { mutableStateOf(loan.principalAmount.toString()) }
    var rateText by remember(loan.id) { mutableStateOf(loan.interestRate.toString()) }
    var durationText by remember(loan.id) { mutableStateOf(loan.durationMonths.toString()) }
    var customMonthlyText by remember(loan.id) { mutableStateOf(loan.monthlyInstallment.toString()) }
    var monthlyManuallyEdited by remember(loan.id) { mutableStateOf(false) }
    var purpose by remember(loan.id) { mutableStateOf(loan.purpose) }
    var remarks by remember(loan.id) { mutableStateOf(loan.remarks) }
    var status by remember(loan.id) { mutableStateOf(loan.status) }
    var policyNumber by remember(loan.id) { mutableStateOf(loan.policyNumber) }
    var disbMethod by remember(loan.id) { mutableStateOf(loan.disbursementMethod.ifBlank { "CASH" }) }
    var disbRef by remember(loan.id) { mutableStateOf(loan.disbursementReference) }
    var disbDate by remember(loan.id) { mutableStateOf(loan.disbursementDate) }
    var endDate by remember(loan.id) { mutableStateOf(loan.endDate) }
    var disbRemarks by remember(loan.id) { mutableStateOf(loan.disbursementRemarks) }
    var localError by remember { mutableStateOf<String?>(null) }

    val parsedPrincipal = PhoneAndInputValidator.parseLocalizedDouble(principalText) ?: 0.0
    val parsedRate = PhoneAndInputValidator.parseLocalizedDouble(rateText) ?: 0.0
    val parsedDuration = (PhoneAndInputValidator.parseLocalizedInt(durationText) ?: 1).coerceAtLeast(1)
    val autoTotals = SavingsLoanReconciliation.computeLoanTotals(
        principalAmount = parsedPrincipal.coerceAtLeast(0.0),
        interestRate = parsedRate.coerceIn(0.0, 100.0),
        durationMonths = parsedDuration,
        customMonthlyInstallment = if (monthlyManuallyEdited) PhoneAndInputValidator.parseLocalizedDouble(customMonthlyText) else null,
        paidAmount = loan.paidAmount
    )
    val displayError = localError ?: serverError

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("ঋণের রেকর্ড সম্পাদনা (${loan.loanCode})", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box {
                    OutlinedTextField(
                        value = selectedMember?.let { "${it.name} (${it.memberCode})" } ?: "সদস্য নির্বাচন করুন",
                        onValueChange = {},
                        readOnly = true,
                        enabled = !hasRepayments,
                        label = { Text("সদস্য *") },
                        trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!hasRepayments) {
                        Box(modifier = Modifier.matchParentSize().clickable { memberMenuExpanded = true })
                    }
                    DropdownMenu(expanded = memberMenuExpanded, onDismissRequest = { memberMenuExpanded = false }) {
                        selectableMembers.forEach { m ->
                            DropdownMenuItem(
                                text = { Text("${m.name} (${m.memberCode})") },
                                onClick = {
                                    selectedMember = m
                                    memberMenuExpanded = false
                                    localError = null
                                    onClearError()
                                }
                            )
                        }
                    }
                }
                if (hasRepayments) {
                    Text(
                        text = "কিস্তি পরিশোধ থাকায় সদস্য পরিবর্তন লক করা হয়েছে।",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = principalText,
                    onValueChange = {
                        principalText = it
                        localError = null
                        onClearError()
                        if (!monthlyManuallyEdited) {
                            val p = PhoneAndInputValidator.parseLocalizedDouble(it) ?: 0.0
                            val t = SavingsLoanReconciliation.computeLoanTotals(p, parsedRate, parsedDuration, null, loan.paidAmount)
                            customMonthlyText = t.monthlyInstallment.toString()
                        }
                    },
                    label = { Text("মূল ঋণের পরিমাণ ($currencySymbol) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_loan_principal_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = durationText,
                        onValueChange = {
                            durationText = it
                            localError = null
                            onClearError()
                            if (!monthlyManuallyEdited) {
                                val d = (PhoneAndInputValidator.parseLocalizedInt(it) ?: 1).coerceAtLeast(1)
                                val t = SavingsLoanReconciliation.computeLoanTotals(parsedPrincipal, parsedRate, d, null, loan.paidAmount)
                                customMonthlyText = t.monthlyInstallment.toString()
                            }
                        },
                        label = { Text("মেয়াদ (মাস) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = {
                            rateText = it
                            localError = null
                            onClearError()
                            if (!monthlyManuallyEdited) {
                                val r = (PhoneAndInputValidator.parseLocalizedDouble(it) ?: 0.0).coerceIn(0.0, 100.0)
                                val t = SavingsLoanReconciliation.computeLoanTotals(parsedPrincipal, r, parsedDuration, null, loan.paidAmount)
                                customMonthlyText = t.monthlyInstallment.toString()
                            }
                        },
                        label = { Text("সার্ভিস চার্জ (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = customMonthlyText,
                    onValueChange = {
                        customMonthlyText = it
                        monthlyManuallyEdited = true
                        localError = null
                        onClearError()
                    },
                    label = { Text("মাসিক কিস্তির পরিমাণ ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_loan_full_monthly_input")
                )

                if (parsedPrincipal > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "নতুন মোট পরিশোধযোগ্য: ${BengaliFormatters.formatTaka(autoTotals.totalPayable, currencySymbol)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "ইতিমধ্যে পরিশোধিত: ${BengaliFormatters.formatTaka(loan.paidAmount, currencySymbol)} • নতুন বকেয়া: ${BengaliFormatters.formatTaka(autoTotals.remainingBalance, currencySymbol)}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = purpose,
                    onValueChange = { purpose = it; localError = null; onClearError() },
                    label = { Text("ঋণের উদ্দেশ্য *") },
                    modifier = Modifier.fillMaxWidth().testTag("edit_loan_purpose_input")
                )

                Text("ঋণের অবস্থা", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SocietyConstants.LOAN_STATUSES.forEach { st ->
                        val blockedByPaid = hasRepayments && st in listOf("PENDING", "REJECTED")
                        FilterChip(
                            selected = status == st,
                            onClick = { if (!blockedByPaid) status = st },
                            enabled = !blockedByPaid,
                            label = { Text(BengaliFormatters.loanStatusLabel(st)) }
                        )
                    }
                }

                OutlinedTextField(
                    value = policyNumber,
                    onValueChange = { policyNumber = it; localError = null; onClearError() },
                    label = { Text("পলিসি নম্বর") },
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
                            selected = disbMethod == m,
                            onClick = { disbMethod = m },
                            label = { Text(BengaliFormatters.paymentMethodLabel(m)) }
                        )
                    }
                }

                OutlinedTextField(
                    value = disbRef,
                    onValueChange = { disbRef = it },
                    label = { Text("বিতরণ রেফারেন্স / TX ID") },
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
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it },
                    label = { Text("ঋণের মন্তব্য") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = disbRemarks,
                    onValueChange = { disbRemarks = it },
                    label = { Text("বিতরণ মন্তব্য") },
                    modifier = Modifier.fillMaxWidth()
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
                    val m = selectedMember
                    val p = PhoneAndInputValidator.parseLocalizedDouble(principalText)
                    val r = PhoneAndInputValidator.parseLocalizedDouble(rateText)
                    val d = PhoneAndInputValidator.parseLocalizedInt(durationText)
                    val customMonthly = if (monthlyManuallyEdited) {
                        PhoneAndInputValidator.parseLocalizedDouble(customMonthlyText)
                    } else null
                    val cleanPolicy = policyNumber.trim()
                    when {
                        m == null -> localError = "সদস্য নির্বাচন করুন।"
                        p == null || p <= 0.0 -> localError = "সঠিক মূল ঋণের পরিমাণ লিখুন।"
                        r == null || r !in 0.0..100.0 -> localError = "সার্ভিস চার্জ ০% থেকে ১০০% এর মধ্যে হতে হবে।"
                        d == null || d !in 1..120 -> localError = "মেয়াদ ১ থেকে ১২০ মাসের মধ্যে হতে হবে।"
                        monthlyManuallyEdited && (customMonthly == null || customMonthly < 0.0) ->
                            localError = "সঠিক মাসিক কিস্তির পরিমাণ লিখুন।"
                        purpose.trim().length < 2 -> localError = "ঋণের উদ্দেশ্য কমপক্ষে ২ অক্ষরের লিখুন।"
                        cleanPolicy.isNotBlank() && !PhoneAndInputValidator.isValidCustomCode(cleanPolicy) ->
                            localError = "সঠিক Policy Number লিখুন (৩-৪০ অক্ষর)।"
                        else -> {
                            val checkTotals = SavingsLoanReconciliation.computeLoanTotals(p, r, d, customMonthly, loan.paidAmount)
                            if (checkTotals.totalPayable + 0.01 < loan.paidAmount) {
                                localError = "মোট পরিশোধযোগ্য (${BengaliFormatters.formatTaka(checkTotals.totalPayable, currencySymbol)}) ইতিমধ্যে পরিশোধিত (${BengaliFormatters.formatTaka(loan.paidAmount, currencySymbol)}) টাকার কম হতে পারবে না।"
                            } else {
                                onSave(
                                    m,
                                    p,
                                    r,
                                    d,
                                    customMonthly,
                                    purpose.trim(),
                                    remarks.trim(),
                                    status,
                                    cleanPolicy,
                                    disbMethod,
                                    disbRef.trim(),
                                    disbDate.trim(),
                                    endDate.trim(),
                                    disbRemarks.trim()
                                )
                            }
                        }
                    }
                },
                modifier = Modifier.testTag("edit_loan_save_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("সংরক্ষণ হচ্ছে...")
                } else {
                    Text("সংরক্ষণ করুন")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("বাতিল") }
        }
    )
}

@Composable
fun DeleteLoanConfirmDialog(
    loan: LoanRecord,
    repayments: List<LoanRepayment>,
    currencySymbol: String,
    isSubmitting: Boolean,
    serverError: String?,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit,
    onSwitchToSafeCancel: () -> Unit
) {
    val loanRepaymentsCount = remember(loan, repayments) { repayments.count { it.loanId == loan.id } }
    val hasRepayments = SavingsLoanReconciliation.hasLoanRepayments(loanRepaymentsCount, loan.paidAmount)

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Text(
                text = if (hasRepayments) "সরাসরি মুছে ফেলা সুরক্ষিতভাবে ব্লক করা হয়েছে" else "ঋণের রেকর্ড মুছে ফেলবেন?",
                fontWeight = FontWeight.Bold,
                color = if (hasRepayments) SomitiAmberPrimary else SomitiRedError
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("সদস্য: ${loan.memberName} (${loan.memberCode})", fontWeight = FontWeight.Bold)
                        Text("ঋণ আইডি: ${loan.loanCode}", style = MaterialTheme.typography.bodySmall)
                        Text("মূল ঋণ: ${BengaliFormatters.formatTaka(loan.principalAmount, currencySymbol)}", fontWeight = FontWeight.SemiBold)
                        Text("তারিখ: ${BengaliFormatters.formatIsoDateBn(loan.applicationDate)}", style = MaterialTheme.typography.bodySmall)
                        if (loan.paidAmount > 0) {
                            Text("পরিশোধিত: ${BengaliFormatters.formatTaka(loan.paidAmount, currencySymbol)}", color = SomitiGreenPrimary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                if (hasRepayments) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                            Text(
                                text = "এই ঋণের বিপরীতে কিস্তি পরিশোধের রেকর্ড (${BengaliFormatters.formatCount(loanRepaymentsCount)}টি / ${BengaliFormatters.formatTaka(loan.paidAmount, currencySymbol)}) রয়েছে। আর্থিক অডিট ও পেমেন্ট ইতিহাস অক্ষত রাখতে সরাসরি মুছে ফেলা যাবে না; প্রয়োজনে নিচের 'নিরাপদ বাতিল ও সমন্বয়' ব্যবহার করুন।",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                } else {
                    Text(
                        text = "নিশ্চিত করলে ঋণ রেকর্ডটি স্থায়ীভাবে মুছে যাবে এবং সদস্যের গৃহীত ঋণ ও সমিতির মোট বকেয়া সমন্বিত হবে।",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (serverError != null) {
                    Text(serverError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            if (hasRepayments) {
                Button(
                    onClick = onSwitchToSafeCancel,
                    enabled = !isSubmitting,
                    colors = ButtonDefaults.buttonColors(containerColor = SomitiAmberPrimary),
                    modifier = Modifier.testTag("switch_to_safe_cancel_loan_btn")
                ) {
                    Text("নিরাপদ বাতিল ও সমন্বয়")
                }
            } else {
                Button(
                    onClick = onConfirmDelete,
                    enabled = !isSubmitting,
                    colors = ButtonDefaults.buttonColors(containerColor = SomitiRedError),
                    modifier = Modifier.testTag("confirm_delete_loan_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text("মুছে ফেলা হচ্ছে...")
                    } else {
                        Text("হ্যাঁ, মুছে ফেলুন")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("বন্ধ করুন") }
        }
    )
}

@Composable
fun SafeCancelLoanDialog(
    loan: LoanRecord,
    currencySymbol: String,
    isSubmitting: Boolean,
    serverError: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onConfirmCancel: (reason: String) -> Unit
) {
    var reason by remember(loan.id) { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    val displayError = localError ?: serverError
    val unrecoveredPrincipal = SavingsLoanReconciliation.computeSafeCancelLoanTakenReduction(
        status = loan.status,
        principalAmount = loan.principalAmount,
        paidAmount = loan.paidAmount
    )

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("নিরাপদ ঋণ বাতিল ও সমন্বয় (${loan.loanCode})", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("সদস্য: ${loan.memberName} (${loan.memberCode})", fontWeight = FontWeight.SemiBold)
                Text(
                    text = "পূর্ববর্তী কিস্তি পরিশোধ ও পেমেন্ট প্রুফ অক্ষত থাকবে। এই ঋণের বকেয়া (${BengaliFormatters.formatTaka(loan.remainingBalance, currencySymbol)}) শূন্য হবে এবং অ-পরিশোধিত অংশ (${BengaliFormatters.formatTaka(unrecoveredPrincipal, currencySymbol)}) সদস্যের গৃহীত ঋণ হিসাব থেকে সমন্বয় হবে।",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it; localError = null; onClearError() },
                    label = { Text("বাতিল বা সমন্বয়ের কারণ *") },
                    placeholder = { Text("যেমন: ভুলবশত এন্ট্রি / পারস্পরিক নিষ্পত্তি") },
                    modifier = Modifier.fillMaxWidth().testTag("safe_cancel_loan_reason_input")
                )
                if (displayError != null) {
                    Text(displayError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = SomitiAmberPrimary),
                onClick = {
                    onClearError()
                    if (reason.trim().length < 3) {
                        localError = "কমপক্ষে ৩ অক্ষরের কারণ লিখুন।"
                    } else {
                        onConfirmCancel(reason.trim())
                    }
                },
                modifier = Modifier.testTag("confirm_safe_cancel_loan_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("বাতিল হচ্ছে...")
                } else {
                    Text("বাতিল ও সমন্বয় করুন")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("ফিরে যান") }
        }
    )
}
