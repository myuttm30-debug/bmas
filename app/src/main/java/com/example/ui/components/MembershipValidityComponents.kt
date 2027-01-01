package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.Member
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedContainer
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters
import com.example.util.MembershipValidityCalculator

@Composable
fun MembershipValidityFormSection(
    validityType: String,
    durationValue: Int,
    startDate: String,
    expiryDate: String,
    onValidityTypeChange: (String) -> Unit,
    onDurationValueChange: (Int) -> Unit,
    onStartDateChange: ((String) -> Unit)? = null,
    onExpiryDateChange: (String) -> Unit,
    sectionTitle: String = "সদস্যের মেয়াদ",
    startDateLabel: String = "শুরুর তারিখ (YYYY-MM-DD)",
    showStartDateField: Boolean = false,
    modifier: Modifier = Modifier
) {
    var customDurationText by remember(validityType, durationValue) {
        mutableStateOf(if (durationValue > 0) durationValue.toString() else "")
    }

    val applyPreset: (String, Int) -> Unit = { targetType, qty ->
        onValidityTypeChange(targetType)
        onDurationValueChange(qty)
        customDurationText = qty.toString()
        val effectiveStart = if (MembershipValidityCalculator.isValidIsoDate(startDate)) {
            startDate.trim()
        } else {
            BengaliFormatters.todayIsoDate()
        }
        val computed = MembershipValidityCalculator.calculateExpiryDate(effectiveStart, targetType, qty)
        if (computed.isNotBlank()) onExpiryDateChange(computed)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.EventAvailable,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = sectionTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = "মেয়াদ নির্ধারণের ধরন",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    MembershipValidityCalculator.VALIDITY_TYPE_MONTHS to "মাস",
                    MembershipValidityCalculator.VALIDITY_TYPE_YEARS to "বছর",
                    MembershipValidityCalculator.VALIDITY_TYPE_CUSTOM_DATE to "নির্দিষ্ট শেষ তারিখ",
                    MembershipValidityCalculator.VALIDITY_TYPE_NONE to "সীমাহীন"
                ).forEach { (typeKey, label) ->
                    FilterChip(
                        selected = validityType == typeKey,
                        onClick = {
                            onValidityTypeChange(typeKey)
                            when (typeKey) {
                                MembershipValidityCalculator.VALIDITY_TYPE_MONTHS -> {
                                    val qty = if (durationValue > 0) durationValue else 6
                                    applyPreset(typeKey, qty)
                                }
                                MembershipValidityCalculator.VALIDITY_TYPE_YEARS -> {
                                    val qty = if (durationValue > 0) durationValue else 1
                                    applyPreset(typeKey, qty)
                                }
                                MembershipValidityCalculator.VALIDITY_TYPE_NONE -> {
                                    onDurationValueChange(0)
                                    onExpiryDateChange("")
                                }
                                else -> {
                                    if (expiryDate.isBlank()) {
                                        val fallback = MembershipValidityCalculator.calculateExpiryDate(
                                            startDate.ifBlank { BengaliFormatters.todayIsoDate() },
                                            MembershipValidityCalculator.VALIDITY_TYPE_YEARS,
                                            1
                                        )
                                        onExpiryDateChange(fallback)
                                    }
                                }
                            }
                        },
                        label = { Text(label) },
                        modifier = Modifier.testTag("validity_type_${typeKey.lowercase()}")
                    )
                }
            }

            if (validityType != MembershipValidityCalculator.VALIDITY_TYPE_NONE) {
                Text(
                    text = "দ্রুত মেয়াদ নির্বাচন",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = listOf(
                        Triple("৩ মাস", MembershipValidityCalculator.VALIDITY_TYPE_MONTHS, 3),
                        Triple("৬ মাস", MembershipValidityCalculator.VALIDITY_TYPE_MONTHS, 6),
                        Triple("১ বছর", MembershipValidityCalculator.VALIDITY_TYPE_YEARS, 1),
                        Triple("২ বছর", MembershipValidityCalculator.VALIDITY_TYPE_YEARS, 2),
                        Triple("৩ বছর", MembershipValidityCalculator.VALIDITY_TYPE_YEARS, 3)
                    )
                    presets.forEach { (label, pType, pQty) ->
                        val isSelected = validityType == pType && durationValue == pQty
                        FilterChip(
                            selected = isSelected,
                            onClick = { applyPreset(pType, pQty) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("validity_preset_${pType.lowercase()}_$pQty")
                        )
                    }
                }

                if (validityType == MembershipValidityCalculator.VALIDITY_TYPE_MONTHS ||
                    validityType == MembershipValidityCalculator.VALIDITY_TYPE_YEARS
                ) {
                    val unitLabel = if (validityType == MembershipValidityCalculator.VALIDITY_TYPE_MONTHS) "মাস" else "বছর"
                    OutlinedTextField(
                        value = customDurationText,
                        onValueChange = { raw ->
                            val filtered = raw.filter { it.isDigit() }.take(4)
                            customDurationText = filtered
                            val qty = filtered.toIntOrNull() ?: 0
                            onDurationValueChange(qty)
                            if (qty > 0 && MembershipValidityCalculator.isValidIsoDate(startDate)) {
                                val nextExp = MembershipValidityCalculator.calculateExpiryDate(
                                    startDate,
                                    validityType,
                                    qty
                                )
                                if (nextExp.isNotBlank()) onExpiryDateChange(nextExp)
                            }
                        },
                        label = { Text("মেয়াদের পরিমাণ ($unitLabel) — নিজের পছন্দমতো") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("validity_duration_input")
                    )
                }

                if (showStartDateField && onStartDateChange != null) {
                    OutlinedTextField(
                        value = startDate,
                        onValueChange = { newStart ->
                            onStartDateChange(newStart)
                            if (validityType in listOf(
                                    MembershipValidityCalculator.VALIDITY_TYPE_MONTHS,
                                    MembershipValidityCalculator.VALIDITY_TYPE_YEARS
                                ) &&
                                durationValue > 0 &&
                                MembershipValidityCalculator.isValidIsoDate(newStart)
                            ) {
                                val nextExp = MembershipValidityCalculator.calculateExpiryDate(
                                    newStart,
                                    validityType,
                                    durationValue
                                )
                                if (nextExp.isNotBlank()) onExpiryDateChange(nextExp)
                            }
                        },
                        label = { Text(startDateLabel) },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("validity_start_date_input")
                    )
                }

                OutlinedTextField(
                    value = expiryDate,
                    onValueChange = { manualExpiry ->
                        onExpiryDateChange(manualExpiry)
                    },
                    label = { Text("মেয়াদ শেষের তারিখ (YYYY-MM-DD) — হাতে সম্পাদনাযোগ্য") },
                    placeholder = { Text("যেমন: 2027-11-29") },
                    singleLine = true,
                    supportingText = {
                        val today = BengaliFormatters.todayIsoDate()
                        when {
                            expiryDate.isBlank() -> Text("শুরুর তারিখ অনুযায়ী স্বয়ংক্রিয়ভাবে হিসাব হবে বা নিজে তারিখ লিখুন।")
                            !MembershipValidityCalculator.isValidIsoDate(expiryDate) ->
                                Text("সঠিক ফরম্যাটে তারিখ লিখুন: YYYY-MM-DD", color = SomitiRedError)
                            else -> {
                                val days = MembershipValidityCalculator.daysBetweenIso(today, expiryDate)
                                val dateBn = BengaliFormatters.formatIsoDateBn(expiryDate)
                                val summary = when {
                                    days == null -> "শেষ তারিখ: $dateBn"
                                    days < 0 -> "মেয়াদ উত্তীর্ণ ($dateBn • ${BengaliFormatters.formatCount(-days)} দিন আগে)"
                                    days == 0 -> "আজই মেয়াদ শেষ হবে ($dateBn)"
                                    else -> "মেয়াদ শেষ হবে: $dateBn (বাকি ${BengaliFormatters.formatCount(days)} দিন)"
                                }
                                Text(
                                    text = summary,
                                    color = if ((days ?: 0) < 0) SomitiRedError else SomitiGreenPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("validity_expiry_date_input")
                )
            } else {
                Text(
                    text = "এই সদস্যের জন্য কোনো নির্দিষ্ট মেয়াদসীমা নির্ধারিত নেই (সক্রিয় থাকবে)।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun EditOrRenewMembershipValidityDialog(
    member: Member,
    initialActionType: String = MembershipValidityCalculator.ACTION_RENEW,
    onDismiss: () -> Unit,
    onConfirm: (
        actionType: String,
        validityType: String,
        durationValue: Int,
        startDate: String,
        expiryDate: String,
        notes: String,
        reactivateIfExpired: Boolean
    ) -> Unit
) {
    val today = remember { BengaliFormatters.todayIsoDate() }
    val eval = remember(member, today) { MembershipValidityCalculator.evaluate(member, today) }
    var actionType by remember(member.id, initialActionType) { mutableStateOf(initialActionType) }

    val defaultStart = remember(member.id, actionType, eval.isExpired) {
        if (actionType == MembershipValidityCalculator.ACTION_RENEW) {
            MembershipValidityCalculator.computeRenewalStartDate(member.membershipExpiryDate, today)
        } else {
            member.membershipStartDate.ifBlank { member.joiningDate.ifBlank { today } }
        }
    }

    var validityType by remember(member.id) {
        mutableStateOf(
            member.membershipValidityType
                .takeIf { it in listOf("MONTHS", "YEARS", "CUSTOM_DATE") }
                ?: MembershipValidityCalculator.VALIDITY_TYPE_YEARS
        )
    }
    var durationValue by remember(member.id) {
        mutableIntStateOf(if (member.membershipDurationValue > 0) member.membershipDurationValue else 1)
    }
    var startDate by remember(member.id, actionType) { mutableStateOf(defaultStart) }
    var expiryDate by remember(member.id, actionType) {
        val computed = if (actionType == MembershipValidityCalculator.ACTION_EDIT &&
            MembershipValidityCalculator.isValidIsoDate(member.membershipExpiryDate)
        ) {
            member.membershipExpiryDate
        } else {
            MembershipValidityCalculator.calculateExpiryDate(defaultStart, validityType, durationValue)
        }
        mutableStateOf(computed)
    }
    var notes by remember(member.id) { mutableStateOf("") }
    var reactivateIfExpired by remember(member.id) { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(actionType) {
        if (actionType == MembershipValidityCalculator.ACTION_RENEW) {
            val renewStart = MembershipValidityCalculator.computeRenewalStartDate(member.membershipExpiryDate, today)
            startDate = renewStart
            if (validityType in listOf(
                    MembershipValidityCalculator.VALIDITY_TYPE_MONTHS,
                    MembershipValidityCalculator.VALIDITY_TYPE_YEARS
                ) && durationValue > 0
            ) {
                expiryDate = MembershipValidityCalculator.calculateExpiryDate(renewStart, validityType, durationValue)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (actionType == MembershipValidityCalculator.ACTION_RENEW) {
                    "সদস্যপদ মেয়াদ নবায়ন"
                } else {
                    "সদস্যের মেয়াদ সম্পাদনা"
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (eval.isExpired) SomitiRedContainer.copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${member.name} (${member.memberCode})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (member.membershipExpiryDate.isNotBlank()) {
                                "বর্তমান মেয়াদ: ${BengaliFormatters.formatIsoDateBn(member.membershipExpiryDate)} (${eval.remainingDaysLabelBn})"
                            } else {
                                "বর্তমান মেয়াদ: নির্ধারিত নয়"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (eval.isExpired) SomitiRedError else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = actionType == MembershipValidityCalculator.ACTION_RENEW,
                        onClick = { actionType = MembershipValidityCalculator.ACTION_RENEW },
                        label = { Text("মেয়াদ নবায়ন") },
                        modifier = Modifier.testTag("validity_dialog_mode_renew")
                    )
                    FilterChip(
                        selected = actionType == MembershipValidityCalculator.ACTION_EDIT,
                        onClick = { actionType = MembershipValidityCalculator.ACTION_EDIT },
                        label = { Text("তারিখ/মেয়াদ সম্পাদনা") },
                        modifier = Modifier.testTag("validity_dialog_mode_edit")
                    )
                }

                MembershipValidityFormSection(
                    validityType = validityType,
                    durationValue = durationValue,
                    startDate = startDate,
                    expiryDate = expiryDate,
                    onValidityTypeChange = { validityType = it; error = null },
                    onDurationValueChange = { durationValue = it; error = null },
                    onStartDateChange = { startDate = it; error = null },
                    onExpiryDateChange = { expiryDate = it; error = null },
                    sectionTitle = if (actionType == MembershipValidityCalculator.ACTION_RENEW) {
                        "নতুন মেয়াদ নির্ধারণ"
                    } else {
                        "সংশোধিত মেয়াদ"
                    },
                    startDateLabel = if (actionType == MembershipValidityCalculator.ACTION_RENEW) {
                        "নবায়ন শুরুর তারিখ (YYYY-MM-DD)"
                    } else {
                        "মেয়াদ শুরুর তারিখ (YYYY-MM-DD)"
                    },
                    showStartDateField = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "মেয়াদ শেষে/নিষ্ক্রিয় থাকলে পুনরায় সক্রিয় (ACTIVE) করুন",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = reactivateIfExpired,
                        onCheckedChange = { reactivateIfExpired = it }
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("নবায়ন / সম্পাদনার নোট (ঐচ্ছিক)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("validity_dialog_notes_input")
                )

                if (error != null) {
                    Text(error!!, color = SomitiRedError, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanExpiry = expiryDate.trim()
                    val cleanStart = startDate.trim()
                    when {
                        validityType != MembershipValidityCalculator.VALIDITY_TYPE_NONE &&
                            !MembershipValidityCalculator.isValidIsoDate(cleanExpiry) -> {
                            error = "সঠিক মেয়াদ শেষের তারিখ (YYYY-MM-DD) দিন।"
                        }
                        validityType != MembershipValidityCalculator.VALIDITY_TYPE_NONE &&
                            MembershipValidityCalculator.isValidIsoDate(cleanStart) &&
                            cleanExpiry < cleanStart -> {
                            error = "মেয়াদ শেষের তারিখ শুরুর তারিখের আগে হতে পারবে না।"
                        }
                        else -> onConfirm(
                            actionType,
                            validityType,
                            durationValue,
                            cleanStart,
                            cleanExpiry,
                            notes.trim(),
                            reactivateIfExpired
                        )
                    }
                },
                modifier = Modifier.testTag("validity_dialog_confirm_btn")
            ) {
                Text(
                    if (actionType == MembershipValidityCalculator.ACTION_RENEW) "নবায়ন সংরক্ষণ করুন"
                    else "মেয়াদ সংরক্ষণ করুন"
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        }
    )
}

@Composable
fun MembershipValidityDetailCard(
    member: Member,
    isProtectedAdmin: Boolean,
    onRenewClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeactivateClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val eval = remember(member) { MembershipValidityCalculator.evaluate(member) }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (eval.isExpired) SomitiRedContainer.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.surface
        ),
        border = if (eval.isExpired) BorderStroke(1.2.dp, SomitiRedError.copy(alpha = 0.55f)) else null
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EventAvailable,
                        contentDescription = null,
                        tint = if (eval.isExpired) SomitiRedError else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "৩খ. সদস্যের মেয়াদ ও নবায়ন ইতিহাস",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                StatusPill(
                    text = if (eval.isExpired) "মেয়াদ শেষ" else if (eval.hasValidity) "মেয়াদ সক্রিয়" else "সীমাহীন",
                    statusKey = if (eval.isExpired) "EXPIRED" else "ACTIVE"
                )
            }

            if (eval.isExpired) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SomitiRedContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = SomitiRedError, modifier = Modifier.size(18.dp))
                        Text(
                            text = "এই সদস্যের মেয়াদ শেষ হয়েছে (${eval.remainingDaysLabelBn})। নবায়ন না করা পর্যন্ত অনলাইন পেমেন্ট বন্ধ থাকবে। পুরোনো সঞ্চয় ও ঋণ সম্পূর্ণ সুরক্ষিত আছে।",
                            style = MaterialTheme.typography.bodySmall,
                            color = SomitiRedError,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            ValidityKeyValueRow("মেয়াদের ধরন", eval.validityPeriodLabelBn)
            ValidityKeyValueRow(
                "শুরুর তারিখ",
                if (member.membershipStartDate.isNotBlank()) BengaliFormatters.formatIsoDateBn(member.membershipStartDate) else "—"
            )
            ValidityKeyValueRow(
                "মেয়াদ শেষের তারিখ",
                if (member.membershipExpiryDate.isNotBlank()) BengaliFormatters.formatIsoDateBn(member.membershipExpiryDate) else "নির্ধারিত নয়"
            )
            ValidityKeyValueRow("অবশিষ্ট সময়", eval.remainingDaysLabelBn)
            if (member.membershipRenewedCount > 0 || member.membershipLastRenewedAt.isNotBlank()) {
                ValidityKeyValueRow(
                    "নবায়ন সংখ্যা",
                    "${BengaliFormatters.formatCount(member.membershipRenewedCount)} বার" +
                        if (member.membershipLastRenewedAt.isNotBlank()) " (${BengaliFormatters.formatIsoDateBn(member.membershipLastRenewedAt)})" else ""
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRenewClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (eval.isExpired) SomitiGreenPrimary else MaterialTheme.colorScheme.primary
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("member_detail_renew_validity_btn")
                ) {
                    Icon(Icons.Rounded.Autorenew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("মেয়াদ নবায়ন করুন")
                }
                OutlinedButton(
                    onClick = onEditClick,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("member_detail_edit_validity_btn")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("মেয়াদ সম্পাদনা")
                }
                if (eval.isExpired && !isProtectedAdmin && (member.status != "INACTIVE" || member.loginEnabled)) {
                    OutlinedButton(
                        onClick = onDeactivateClick,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("member_detail_deactivate_expired_btn")
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null, tint = SomitiRedError, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("সাময়িক নিষ্ক্রিয়", color = SomitiRedError)
                    }
                }
            }

            if (member.membershipHistory.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "পূর্ববর্তী মেয়াদ ও নবায়ন ইতিহাস (${BengaliFormatters.formatCount(member.membershipHistory.size)})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    member.membershipHistory.asReversed().forEach { h ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = MembershipValidityCalculator.actionTypeLabelBn(h.actionType),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (h.changedAt.isNotBlank()) {
                                        Text(
                                            text = BengaliFormatters.formatIsoDateBn(h.changedAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                val transitionText = buildString {
                                    if (h.previousExpiryDate.isNotBlank()) {
                                        append("পূর্বের শেষ তারিখ: ${BengaliFormatters.formatIsoDateBn(h.previousExpiryDate)} → ")
                                    }
                                    append(
                                        if (h.newExpiryDate.isNotBlank()) {
                                            "নতুন শেষ তারিখ: ${BengaliFormatters.formatIsoDateBn(h.newExpiryDate)}"
                                        } else {
                                            "সীমাহীন"
                                        }
                                    )
                                    if (h.durationValue > 0) {
                                        append(" (${MembershipValidityCalculator.validityTypeLabelBn(h.validityType, h.durationValue)})")
                                    }
                                }
                                Text(
                                    text = transitionText,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (h.changedByName.isNotBlank() || h.notes.isNotBlank()) {
                                    Text(
                                        text = listOfNotNull(
                                            h.changedByName.takeIf { it.isNotBlank() }?.let { "সম্পাদনা: $it" },
                                            h.notes.takeIf { it.isNotBlank() }
                                        ).joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun ValidityKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}
