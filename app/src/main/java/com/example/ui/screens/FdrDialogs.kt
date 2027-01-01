package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.data.FdrAccount
import com.example.data.Member
import com.example.data.SocietyConstants
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters
import com.example.util.FdrCalculator

@Composable
fun CreateFdrDialog(
    members: List<Member>,
    currencySymbol: String,
    isBusy: Boolean,
    initialMember: Member? = null,
    initialDepositAmount: Double? = null,
    initialDurationMonths: Int? = null,
    initialAnnualRate: Double? = null,
    initialProfitMethod: String? = null,
    initialNotes: String = "",
    offerBannerHint: String? = null,
    onDismiss: () -> Unit,
    onCreate: (
        member: Member,
        fdrAccountNumber: String,
        depositAmount: Double,
        openingDate: String,
        maturityDate: String,
        durationMonths: Int,
        annualInterestRate: Double,
        profitCalculationMethod: String,
        paymentMethod: String,
        notes: String
    ) -> Unit
) {
    val selectableMembers = remember(members) {
        val active = members.filter { it.status == "ACTIVE" }
        active.ifEmpty { members }
    }

    var selectedMember by remember(selectableMembers, initialMember) {
        mutableStateOf(
            initialMember?.let { target ->
                selectableMembers.firstOrNull { it.id == target.id || it.memberCode == target.memberCode } ?: target
            } ?: selectableMembers.firstOrNull()
        )
    }
    var memberMenuExpanded by remember { mutableStateOf(false) }

    val initMonths = (initialDurationMonths ?: 12).coerceIn(1, 240)
    var fdrAccountNumber by remember { mutableStateOf(BengaliFormatters.generateFdrAccountNumber()) }
    var depositAmountText by remember {
        mutableStateOf(
            initialDepositAmount?.takeIf { it > 0.0 }?.let {
                if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString()
            } ?: ""
        )
    }
    var openingDate by remember { mutableStateOf(BengaliFormatters.todayIsoDate()) }
    var durationMonthsText by remember { mutableStateOf(initMonths.toString()) }
    var maturityDate by remember {
        mutableStateOf(FdrCalculator.calculateMaturityDate(BengaliFormatters.todayIsoDate(), initMonths))
    }
    var maturityManuallyEdited by remember { mutableStateOf(false) }
    var annualRateText by remember {
        mutableStateOf(
            initialAnnualRate?.takeIf { it > 0.0 }?.let {
                if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString()
            } ?: "10"
        )
    }
    var profitMethod by remember {
        mutableStateOf(
            initialProfitMethod?.takeIf { it in SocietyConstants.FDR_PROFIT_METHODS } ?: "SIMPLE"
        )
    }
    var methodMenuExpanded by remember { mutableStateOf(false) }
    var paymentMethod by remember { mutableStateOf("CASH") }
    var notes by remember { mutableStateOf(initialNotes) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val depositVal = depositAmountText.toDoubleOrNull() ?: 0.0
    val durationVal = durationMonthsText.toIntOrNull()?.coerceIn(1, 240) ?: 12
    val rateVal = annualRateText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0

    val breakdown = remember(depositVal, rateVal, durationVal, profitMethod) {
        FdrCalculator.calculate(
            depositAmount = depositVal,
            annualInterestRate = rateVal,
            durationMonths = durationVal,
            method = profitMethod
        )
    }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = {
            Column {
                Text("নতুন এফডিআর (FDR) অ্যাকাউন্ট", fontWeight = FontWeight.Bold)
                Text(
                    text = "ফিক্সড ডিপোজিট রসিদ তৈরি ও মুনাফা হিসাব",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!offerBannerHint.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SomitiBluePrimary.copy(alpha = 0.1f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = offerBannerHint,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = SomitiBluePrimary,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                // 1. Select Member
                Box {
                    OutlinedTextField(
                        value = selectedMember?.let { "${it.name} (${it.memberCode})" } ?: "সদস্য নির্বাচন করুন",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("সদস্য নির্বাচন *") },
                        trailingIcon = {
                            IconButton(onClick = { memberMenuExpanded = true }) {
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = "সদস্য তালিকা")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { memberMenuExpanded = true }
                            .testTag("fdr_member_selector")
                    )
                    DropdownMenu(
                        expanded = memberMenuExpanded,
                        onDismissRequest = { memberMenuExpanded = false }
                    ) {
                        if (selectableMembers.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("কোনো সদস্য পাওয়া যায়নি") },
                                onClick = { memberMenuExpanded = false }
                            )
                        } else {
                            selectableMembers.forEach { member ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(member.name, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "${member.memberCode} • ${BengaliFormatters.memberStatusLabel(member.status)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    onClick = {
                                        selectedMember = member
                                        memberMenuExpanded = false
                                        validationError = null
                                    }
                                )
                            }
                        }
                    }
                }

                // 2. Member ID & Member Name (Auto-populated Read-only)
                selectedMember?.let { m ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("সদস্যের নাম", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(m.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("সদস্য আইডি", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(m.memberCode, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                // 3. Unique Auto-generated FDR Account Number
                OutlinedTextField(
                    value = fdrAccountNumber,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("এফডিআর অ্যাকাউন্ট নম্বর (ইউনিক)") },
                    trailingIcon = {
                        IconButton(
                            onClick = { fdrAccountNumber = BengaliFormatters.generateFdrAccountNumber() },
                            modifier = Modifier.testTag("fdr_regenerate_code_btn")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "নতুন নম্বর তৈরি")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("fdr_account_number_field")
                )

                // 4. Deposit Amount
                OutlinedTextField(
                    value = depositAmountText,
                    onValueChange = {
                        depositAmountText = it.filter { ch -> ch.isDigit() || ch == '.' }
                        validationError = null
                    },
                    label = { Text("জমার পরিমাণ ($currencySymbol) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("fdr_deposit_amount_input")
                )

                // 5. Duration (Months) with quick presets
                OutlinedTextField(
                    value = durationMonthsText,
                    onValueChange = { raw ->
                        val cleaned = raw.filter { it.isDigit() }.take(3)
                        durationMonthsText = cleaned
                        val months = cleaned.toIntOrNull()
                        if (months != null && months in 1..240 && !maturityManuallyEdited && FdrCalculator.isValidIsoDate(openingDate)) {
                            maturityDate = FdrCalculator.calculateMaturityDate(openingDate, months)
                        }
                        validationError = null
                    },
                    label = { Text("মেয়াদ (মাস) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("fdr_duration_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(6, 12, 24, 36, 60).forEach { mPreset ->
                        FilterChip(
                            selected = durationMonthsText == mPreset.toString(),
                            onClick = {
                                durationMonthsText = mPreset.toString()
                                maturityManuallyEdited = false
                                if (FdrCalculator.isValidIsoDate(openingDate)) {
                                    maturityDate = FdrCalculator.calculateMaturityDate(openingDate, mPreset)
                                }
                            },
                            label = { Text("${BengaliFormatters.formatCount(mPreset)} মাস") }
                        )
                    }
                }

                // 6. Opening Date & Maturity Date
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = openingDate,
                        onValueChange = { newDate ->
                            openingDate = newDate.trim()
                            val months = durationMonthsText.toIntOrNull()
                            if (months != null && months in 1..240 && !maturityManuallyEdited && FdrCalculator.isValidIsoDate(newDate)) {
                                maturityDate = FdrCalculator.calculateMaturityDate(newDate, months)
                            }
                            validationError = null
                        },
                        label = { Text("খোলার তারিখ") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("fdr_opening_date_input")
                    )
                    OutlinedTextField(
                        value = maturityDate,
                        onValueChange = { newMat ->
                            maturityDate = newMat.trim()
                            maturityManuallyEdited = true
                            validationError = null
                        },
                        label = { Text("মেয়াদপূর্তি তারিখ") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("fdr_maturity_date_input")
                    )
                }

                // 7. Annual Interest Rate (%)
                OutlinedTextField(
                    value = annualRateText,
                    onValueChange = {
                        annualRateText = it.filter { ch -> ch.isDigit() || ch == '.' }
                        validationError = null
                    },
                    label = { Text("বার্ষিক মুনাফার হার (%) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("fdr_interest_rate_input")
                )

                // 8. Profit Calculation Method
                Box {
                    OutlinedTextField(
                        value = BengaliFormatters.fdrProfitMethodLabel(profitMethod),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("মুনাফা গণনা পদ্ধতি") },
                        trailingIcon = {
                            IconButton(onClick = { methodMenuExpanded = true }) {
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = "পদ্ধতি")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { methodMenuExpanded = true }
                            .testTag("fdr_profit_method_selector")
                    )
                    DropdownMenu(
                        expanded = methodMenuExpanded,
                        onDismissRequest = { methodMenuExpanded = false }
                    ) {
                        SocietyConstants.FDR_PROFIT_METHODS.forEach { method ->
                            DropdownMenuItem(
                                text = { Text(BengaliFormatters.fdrProfitMethodLabel(method)) },
                                onClick = {
                                    profitMethod = method
                                    methodMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                // 9. Payment Method Chips
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "পেমেন্ট মাধ্যম",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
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
                }

                // 10. Additional Notes
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(400) },
                    label = { Text("অতিরিক্ত নোট / মন্তব্য") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("fdr_notes_input")
                )

                // 11. Live Financial Calculation Breakdown Card (Shown Before Saving)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth().testTag("fdr_calculation_breakdown")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "আর্থিক হিসাবের সারসংক্ষেপ",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        FdrSummaryLine("মূল জমা", BengaliFormatters.formatTaka(breakdown.depositAmount, currencySymbol, true))
                        FdrSummaryLine("গণনা পদ্ধতি", "${BengaliFormatters.fdrProfitMethodLabel(profitMethod)} (${BengaliFormatters.formatPercentBn(rateVal)})")
                        FdrSummaryLine("মেয়াদ ও তারিখ", "${BengaliFormatters.formatCount(durationVal)} মাস • ${BengaliFormatters.formatIsoDateBn(maturityDate)}")
                        FdrSummaryLine(
                            "প্রত্যাশিত মুনাফা",
                            "+ ${BengaliFormatters.formatTaka(breakdown.expectedProfit, currencySymbol, true)}",
                            valueColor = SomitiGreenPrimary
                        )
                        FdrSummaryLine(
                            "গড় মাসিক মুনাফা",
                            BengaliFormatters.formatTaka(breakdown.monthlyAverageProfit, currencySymbol, true)
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        FdrSummaryLine(
                            label = "মেয়াদপূর্তিতে মোট প্রাপ্য",
                            value = BengaliFormatters.formatTaka(breakdown.maturityAmount, currencySymbol, true),
                            valueColor = MaterialTheme.colorScheme.primary,
                            bold = true
                        )
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = {
                    val m = selectedMember
                    val dep = depositAmountText.toDoubleOrNull()
                    val dur = durationMonthsText.toIntOrNull()
                    val rate = annualRateText.toDoubleOrNull()
                    when {
                        m == null -> validationError = "অনুগ্রহ করে একজন সদস্য নির্বাচন করুন।"
                        dep == null || dep <= 0.0 -> validationError = "সঠিক জমার পরিমাণ লিখুন।"
                        dur == null || dur !in 1..240 -> validationError = "মেয়াদ ১ থেকে ২৪০ মাসের মধ্যে হতে হবে।"
                        rate == null || rate !in 0.0..100.0 -> validationError = "বার্ষিক হার ০ থেকে ১০০% এর মধ্যে হতে হবে।"
                        !FdrCalculator.isValidIsoDate(openingDate) -> validationError = "খোলার তারিখ YYYY-MM-DD ফরম্যাটে দিন।"
                        !FdrCalculator.isValidIsoDate(maturityDate) || maturityDate < openingDate ->
                            validationError = "মেয়াদপূর্তির তারিখ খোলার তারিখের সমান বা পরের হতে হবে।"
                        else -> onCreate(
                            m,
                            fdrAccountNumber,
                            dep,
                            openingDate,
                            maturityDate,
                            dur,
                            rate,
                            profitMethod,
                            paymentMethod,
                            notes.trim()
                        )
                    }
                },
                modifier = Modifier.testTag("fdr_create_confirm_btn")
            ) {
                Text("এফডিআর সংরক্ষণ করুন")
            }
        },
        dismissButton = {
            TextButton(enabled = !isBusy, onClick = onDismiss) {
                Text("বাতিল")
            }
        }
    )
}

@Composable
fun FdrDetailDialog(
    fdr: FdrAccount,
    currencySymbol: String,
    isAdmin: Boolean,
    onDismiss: () -> Unit,
    onEditPermittedInfo: (() -> Unit)? = null,
    onCloseOrCancel: (() -> Unit)? = null
) {
    val effectiveStatus = fdr.effectiveStatus()
    val daysLeft = FdrCalculator.daysUntilMaturity(fdr.maturityDate)
    val canModify = isAdmin && fdr.status in listOf("ACTIVE", "MATURED")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fdr.fdrAccountNumber,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${fdr.memberName} (${fdr.memberCode})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    text = BengaliFormatters.fdrStatusLabel(effectiveStatus),
                    statusKey = effectiveStatus
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Highlight payout banner
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "মেয়াদপূর্তিতে মোট প্রাপ্য",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = BengaliFormatters.formatTaka(fdr.maturityAmount, currencySymbol, true),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "মূল জমা: ${BengaliFormatters.formatTaka(fdr.depositAmount, currencySymbol, true)} + মুনাফা: ${BengaliFormatters.formatTaka(fdr.expectedProfit, currencySymbol, true)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SomitiGreenPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                FdrSummaryLine("সদস্য আইডি", fdr.memberCode)
                FdrSummaryLine("সদস্যের নাম", fdr.memberName)
                FdrSummaryLine("বার্ষিক মুনাফার হার", BengaliFormatters.formatPercentBn(fdr.annualInterestRate))
                FdrSummaryLine("মুনাফা গণনা পদ্ধতি", BengaliFormatters.fdrProfitMethodLabel(fdr.profitCalculationMethod))
                FdrSummaryLine("মেয়াদ", "${BengaliFormatters.formatLongCount(fdr.durationMonths)} মাস")
                FdrSummaryLine("খোলার তারিখ", BengaliFormatters.formatIsoDateBn(fdr.openingDate))
                FdrSummaryLine("মেয়াদপূর্তির তারিখ", BengaliFormatters.formatIsoDateBn(fdr.maturityDate))
                if (effectiveStatus == "ACTIVE" && daysLeft > 0) {
                    FdrSummaryLine(
                        "মেয়াদ বাকি",
                        "${BengaliFormatters.formatLongCount(daysLeft)} দিন",
                        valueColor = SomitiBluePrimary
                    )
                } else if (effectiveStatus == "MATURED") {
                    FdrSummaryLine("মেয়াদ অবস্থা", "মেয়াদ পূর্ণ হয়েছে", valueColor = SomitiAmberPrimary)
                }
                FdrSummaryLine("পেমেন্ট মাধ্যম", BengaliFormatters.paymentMethodLabel(fdr.paymentMethod))

                if (fdr.notes.isNotBlank()) {
                    HorizontalDivider()
                    Text("অতিরিক্ত নোট", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text(fdr.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                if (!fdr.closedDate.isNullOrBlank() || fdr.closureRemarks.isNotBlank()) {
                    HorizontalDivider()
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "অ্যাকাউন্ট সমাপ্তির তথ্য",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (!fdr.closedDate.isNullOrBlank()) {
                                FdrSummaryLine("তারিখ", BengaliFormatters.formatIsoDateBn(fdr.closedDate))
                            }
                            if (fdr.closureRemarks.isNotBlank()) {
                                Text(fdr.closureRemarks, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                HorizontalDivider()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (isAdmin) {
                            "আর্থিক অঙ্ক সুরক্ষিত ও অপরিবর্তনীয় • অনুমোদিত তথ্য সম্পাদনা বা বন্ধ করা যাবে"
                        } else {
                            "আর্থিক তথ্য সুরক্ষিত (শুধুমাত্র দেখার জন্য)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (canModify) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onEditPermittedInfo != null) {
                            OutlinedButton(
                                onClick = onEditPermittedInfo,
                                modifier = Modifier.weight(1f).testTag("fdr_detail_edit_btn")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("নোট সম্পাদনা")
                            }
                        }
                        if (onCloseOrCancel != null) {
                            Button(
                                onClick = onCloseOrCancel,
                                colors = ButtonDefaults.buttonColors(containerColor = SomitiRedError),
                                modifier = Modifier.weight(1f).testTag("fdr_detail_close_btn")
                            ) {
                                Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("বন্ধ / বাতিল")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("বন্ধ করুন")
            }
        }
    )
}

@Composable
fun EditFdrNotesDialog(
    fdr: FdrAccount,
    currencySymbol: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (notes: String) -> Unit
) {
    var notes by remember(fdr.id) { mutableStateOf(fdr.notes) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("অনুমোদিত এফডিআর তথ্য সম্পাদনা", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("আর্থিক রেকর্ড সুরক্ষিত (অপরিবর্তনীয়)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                        Text("${fdr.fdrAccountNumber} • ${fdr.memberName}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "জমা: ${BengaliFormatters.formatTaka(fdr.depositAmount, currencySymbol)} • প্রাপ্য: ${BengaliFormatters.formatTaka(fdr.maturityAmount, currencySymbol)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(400) },
                    label = { Text("প্রশাসনিক নোট / মন্তব্য") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("fdr_edit_notes_input")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = { onSave(notes.trim()) },
                modifier = Modifier.testTag("fdr_edit_notes_save_btn")
            ) {
                Text("সংরক্ষণ করুন")
            }
        },
        dismissButton = {
            TextButton(enabled = !isBusy, onClick = onDismiss) {
                Text("বাতিল")
            }
        }
    )
}

@Composable
fun CloseFdrAuthorizationDialog(
    fdr: FdrAccount,
    currencySymbol: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (newStatus: String, remarks: String) -> Unit
) {
    var targetStatus by remember { mutableStateOf("CLOSED") }
    var remarks by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = SomitiRedError)
                Text("এফডিআর অনুমোদিত সমাপ্তি", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${fdr.fdrAccountNumber} (${fdr.memberName}) অ্যাকাউন্টটি চূড়ান্তভাবে বন্ধ বা বাতিল করলে পরবর্তীতে আর পরিবর্তন করা যাবে না।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FdrSummaryLine("মূল জমা", BengaliFormatters.formatTaka(fdr.depositAmount, currencySymbol, true))
                        FdrSummaryLine("প্রত্যাশিত মুনাফা", BengaliFormatters.formatTaka(fdr.expectedProfit, currencySymbol, true), SomitiGreenPrimary)
                        FdrSummaryLine("মেয়াদপূর্তি প্রাপ্য", BengaliFormatters.formatTaka(fdr.maturityAmount, currencySymbol, true), MaterialTheme.colorScheme.primary, bold = true)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = targetStatus == "CLOSED",
                        onClick = { targetStatus = "CLOSED" },
                        leadingIcon = if (targetStatus == "CLOSED") {
                            { Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        label = { Text("বন্ধ (পরিশোধিত)") }
                    )
                    FilterChip(
                        selected = targetStatus == "CANCELLED",
                        onClick = { targetStatus = "CANCELLED" },
                        leadingIcon = if (targetStatus == "CANCELLED") {
                            { Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        label = { Text("বাতিল করুন") }
                    )
                }
                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it.take(300); error = null },
                    label = { Text("অনুমোদনের কারণ / পরিশোধের বিবরণ *") },
                    placeholder = { Text("যেমন: মেয়াদ শেষে সম্পূর্ণ টাকা পরিশোধ করা হয়েছে") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("fdr_close_remarks_input")
                )
                if (error != null) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = SomitiRedError),
                onClick = {
                    if (remarks.trim().length < 3) {
                        error = "অনুগ্রহ করে কমপক্ষে ৩ অক্ষরের কারণ/মন্তব্য লিখুন।"
                    } else {
                        onConfirm(targetStatus, remarks.trim())
                    }
                },
                modifier = Modifier.testTag("fdr_close_confirm_btn")
            ) {
                Text(if (targetStatus == "CLOSED") "বন্ধ নিশ্চিত করুন" else "বাতিল নিশ্চিত করুন")
            }
        },
        dismissButton = {
            TextButton(enabled = !isBusy, onClick = onDismiss) {
                Text("ফিরে যান")
            }
        }
    )
}

@Composable
internal fun FdrSummaryLine(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            color = valueColor
        )
    }
}
