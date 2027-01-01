package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.payment.PayableCalculator
import com.example.ui.components.DialConfirmationDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MemberAvatarImage
import com.example.ui.components.StatusPill
import com.example.ui.components.launchPhoneDialer
import com.example.ui.components.rememberCallPermissionRequester
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters
import com.example.util.PhoneAndInputValidator
import com.example.util.ReportExporter
import com.example.util.SavingsTermHelper

@Composable
fun MemberDetailProfileScreen(
    member: Member,
    settings: SocietySettings,
    areas: List<AreaRecord>,
    isAdminUser: Boolean,
    isSelf: Boolean,
    isPendingLocalSync: Boolean,
    savings: List<SavingsTransaction>,
    loans: List<LoanRecord>,
    repayments: List<LoanRepayment>,
    fdrAccounts: List<FdrAccount>,
    adjustments: List<FinancialAdjustmentRecord>,
    onBack: () -> Unit,
    onUpdateSection: (
        member: Member,
        sectionTitle: String,
        updates: Map<String, Any?>,
        newPhotoUri: Uri?,
        removePhoto: Boolean
    ) -> Unit,
    onSetLoginAccess: (Member, Boolean) -> Unit,
    onToggleComments: (Member, Boolean) -> Unit,
    onToggleAdmin: (Member, Boolean) -> Unit,
    onSetPermissions: (Member, Map<String, Boolean>) -> Unit,
    onCreateAdjustment: (
        member: Member,
        targetBucket: String,
        direction: String,
        amount: Double,
        reason: String,
        adjustedDate: String
    ) -> Unit,
    finePayments: List<FinePaymentRecord> = emptyList(),
    onUpdatePayableSettings: (
        member: Member,
        scheduledSavingsDue: Double,
        pendingFineAmount: Double,
        fineReason: String,
        specialPayableEnabled: Boolean,
        specialPayableAmount: Double
    ) -> Unit = { _, _, _, _, _, _ -> },
    onUpdateOrRenewValidity: (
        member: Member,
        actionType: String,
        validityType: String,
        durationValue: Int,
        startDate: String,
        expiryDate: String,
        notes: String,
        reactivateIfExpired: Boolean
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onTemporarilyDeactivateExpired: (Member) -> Unit = {},
    onOpenMoneyLedger: (Member) -> Unit = {},
    onMessageMember: (Member) -> Unit = {},
    otherMemberEmails: Set<String> = emptySet(),
    onStartOnlineCall: (Member, String) -> Unit = { _, _ -> }
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val currency = settings.currencySymbol
    val requestOnlineCallPermissions = rememberCallPermissionRequester { callType ->
        onStartOnlineCall(member, callType)
    }

    val memberSavings = remember(savings, member.id) { savings.filter { it.memberId == member.id } }
    val memberLoans = remember(loans, member.id) { loans.filter { it.memberId == member.id } }
    val memberRepayments = remember(repayments, member.id) { repayments.filter { it.memberId == member.id } }
    val memberFdrs = remember(fdrAccounts, member.id) { fdrAccounts.filter { it.memberId == member.id } }
    val memberAdjustments = remember(adjustments, member.id) { adjustments.filter { it.memberId == member.id } }
    val memberFines = remember(finePayments, member.id) { finePayments.filter { it.memberId == member.id } }
    val payablePreview = remember(member, memberLoans) { PayableCalculator.calculate(member, memberLoans) }
    val validityEval = remember(member) { com.example.util.MembershipValidityCalculator.evaluate(member) }
    val missingFields = remember(member) {
        buildList {
            if (member.phone.isBlank()) add("মোবাইল নম্বর")
            if (member.presentAddress.isBlank() && member.address.isBlank()) add("ঠিকানা")
            if (member.nidNumber.isBlank()) add("NID")
            if (member.email.isBlank() && member.userId.isBlank()) add("Google ইমেইল")
        }
    }

    var showEditPersonal by remember { mutableStateOf(false) }
    var showEditContactArea by remember { mutableStateOf(false) }
    var validityDialogMode by remember { mutableStateOf<String?>(null) }
    var showDeactivateConfirm by remember { mutableStateOf(false) }
    var showEditMembership by remember { mutableStateOf(false) }
    var showEditPayableDialog by remember { mutableStateOf(false) }
    var showAdjustmentDialog by remember { mutableStateOf(false) }
    var showCallConfirmDialog by remember { mutableStateOf(false) }
    var ledgerTab by remember { mutableIntStateOf(0) } // 0=সঞ্চয়, 1=ঋণ, 2=কিস্তি, 3=এফডিআর, 4=সমন্বয়, 5=জরিমানা

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("member_detail_profile_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Header + PDF & Financial Adjustment Buttons
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("member_detail_back_btn")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "ফিরে যান")
                        }
                        MemberAvatarImage(name = member.name, photoUrl = member.photoUrl, size = 62.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(member.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            if (member.nameEn.isNotBlank()) {
                                Text(member.nameEn, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = "আইডি: ${member.memberCode}${if (member.areaName.isNotBlank()) " • এলাকা: ${member.areaName}" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        StatusPill(
                            text = BengaliFormatters.memberStatusLabel(validityEval.effectiveStatus),
                            color = when (validityEval.effectiveStatus) {
                                "ACTIVE" -> SomitiGreenPrimary
                                "PENDING" -> SomitiAmberPrimary
                                else -> SomitiRedError
                            }
                        )
                    }

                    if (isPendingLocalSync) {
                        StatusPill(
                            text = "অফলাইন সিঙ্ক অপেক্ষমাণ (লোকাল আপডেট)",
                            color = SomitiAmberPrimary
                        )
                    }

                    if (missingFields.isNotEmpty() && !isAdminUser) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SomitiAmberPrimary.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "অসম্পূর্ণ প্রোফাইল",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = SomitiAmberPrimary
                                    )
                                    Text(
                                        text = "বাকি আছে: ${missingFields.joinToString(", ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = { showEditContactArea = true },
                                    modifier = Modifier.testTag("member_detail_complete_profile_btn")
                                ) {
                                    Text("তথ্য সম্পূর্ণ করুন")
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val res = ReportExporter.exportMemberProfilePdfAndShare(
                                    context = context,
                                    settings = settings,
                                    member = member,
                                    savings = memberSavings,
                                    loans = memberLoans,
                                    repayments = memberRepayments,
                                    fdrAccounts = memberFdrs,
                                    adjustments = memberAdjustments
                                )
                                if (res.isFailure) {
                                    Toast.makeText(context, "PDF তৈরি করতে সমস্যা হয়েছে।", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("member_detail_pdf_btn")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("PDF প্রোফাইল")
                        }
                        Button(
                            onClick = { showAdjustmentDialog = true },
                            modifier = Modifier.weight(1f).testTag("member_detail_adjustment_btn")
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("সঞ্চয় ও হিসাব এডিট")
                        }
                    }

                    Button(
                        onClick = { onOpenMoneyLedger(member) },
                        colors = ButtonDefaults.buttonColors(containerColor = SomitiGreenPrimary),
                        modifier = Modifier.fillMaxWidth().testTag("member_detail_money_ledger_btn")
                    ) {
                        Icon(Icons.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ডিজিটাল টাকা হিসাব খাতা", fontWeight = FontWeight.Bold)
                    }

                    // Admin -> Member Online Audio/Video Calls + Offline SIM Call + Direct Message
                    if (!isSelf) {
                        val hasDialablePhone = remember(member.phone) {
                            PhoneAndInputValidator.sanitizeDialablePhone(member.phone).isNotBlank()
                        }
                        val canOnlineCall = member.userId.isNotBlank()
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "অনলাইন ইন্টারনেট কল (অ্যাপ-টু-অ্যাপ)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = SomitiBluePrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { requestOnlineCallPermissions("AUDIO") },
                                    enabled = canOnlineCall,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("member_detail_online_audio_btn")
                                ) {
                                    Icon(Icons.Rounded.PhoneInTalk, contentDescription = "অনলাইন অডিও কল", modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("অনলাইন অডিও", maxLines = 1)
                                }
                                FilledTonalButton(
                                    onClick = { requestOnlineCallPermissions("VIDEO") },
                                    enabled = canOnlineCall,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("member_detail_online_video_btn")
                                ) {
                                    Icon(Icons.Rounded.Videocam, contentDescription = "অনলাইন ভিডিও কল", modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("অনলাইন ভিডিও", maxLines = 1)
                                }
                            }
                            if (!canOnlineCall) {
                                Text(
                                    text = "নোট: সদস্য এখনো অ্যাপে Google লগইন না করায় অনলাইন কল নিষ্ক্রিয়; অফলাইন সিম কল ব্যবহার করুন।",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showCallConfirmDialog = true },
                                    enabled = hasDialablePhone,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("member_detail_call_btn")
                                ) {
                                    Icon(Icons.Rounded.Call, contentDescription = "সদস্যকে অফলাইন সিম কল করুন", modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("অফলাইন সিম কল", maxLines = 1)
                                }
                                Button(
                                    onClick = { onMessageMember(member) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SomitiBluePrimary,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("member_detail_message_btn")
                                ) {
                                    Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = "সদস্যকে মেসেজ পাঠান", modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("মেসেজ দিন", maxLines = 1)
                                }
                            }
                        }
                        if (showCallConfirmDialog) {
                            DialConfirmationDialog(
                                recipientName = member.name.ifBlank { "সদস্য" },
                                recipientRoleLabel = "সদস্য (${member.memberCode})",
                                phoneNumber = member.phone,
                                onDismiss = { showCallConfirmDialog = false },
                                onConfirmCall = { sanitized ->
                                    showCallConfirmDialog = false
                                    launchPhoneDialer(context, sanitized) { err ->
                                        Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // Section 1: Personal Info
        item {
            ProfileSectionCard(
                title = "১. ব্যক্তিগত তথ্য",
                icon = Icons.Rounded.Person,
                onEdit = { showEditPersonal = true },
                editTestTag = "member_edit_personal_btn"
            ) {
                ProfileInfoRow("পূর্ণ নাম", member.name)
                if (member.nameEn.isNotBlank()) ProfileInfoRow("ইংরেজি নাম", member.nameEn)
                ProfileInfoRow("পিতার নাম", member.fatherName.ifBlank { "—" })
                ProfileInfoRow("মাতার নাম", member.motherName.ifBlank { "—" })
                ProfileInfoRow("জন্ম তারিখ", member.dateOfBirth.ifBlank { "—" })
                ProfileInfoRow("লিঙ্গ / রক্তের গ্রুপ", "${member.gender.ifBlank { "—" }} • ${member.bloodGroup.ifBlank { "—" }}")
                ProfileInfoRow("পেশা", member.occupation.ifBlank { "—" })
                ProfileInfoRow("জাতীয় পরিচয়পত্র (NID)", member.nidNumber.ifBlank { "—" })
            }
        }

        // Section 2: Contact & Area
        item {
            ProfileSectionCard(
                title = "২. যোগাযোগ ও এলাকা",
                icon = Icons.Rounded.LocationOn,
                onEdit = { showEditContactArea = true },
                editTestTag = "member_edit_contact_btn"
            ) {
                ProfileInfoRow(
                    "Google ইমেইল",
                    member.email.ifBlank { "নির্ধারিত নয়" }
                )
                ProfileInfoRow("যোগাযোগের মোবাইল", member.phone.ifBlank { "—" })
                ProfileInfoRow(
                    "Google লগইন অবস্থা",
                    when {
                        member.userId.isNotBlank() -> "সরাসরি Google লগইন সক্রিয়"
                        member.email.isNotBlank() -> "Gmail সংরক্ষিত (সরাসরি লগইনের জন্য প্রস্তুত)"
                        else -> "Gmail নির্ধারিত নয়"
                    }
                )
                ProfileInfoRow("এলাকা", member.areaName.ifBlank { "নির্ধারিত নয়" })
                ProfileInfoRow("বর্তমান ঠিকানা", member.presentAddress.ifBlank { member.address.ifBlank { "—" } })
                ProfileInfoRow("স্থায়ী ঠিকানা", member.permanentAddress.ifBlank { "—" })
            }
        }

        // Section 3: Membership, Access & Granular Permissions
        item {
            ProfileSectionCard(
                title = "৩. সদস্যপদ, অ্যাক্সেস ও অনুমতি",
                icon = Icons.Rounded.AdminPanelSettings,
                onEdit = { showEditMembership = true },
                editTestTag = "member_edit_membership_btn"
            ) {
                ProfileInfoRow("সদস্য কোড", member.memberCode)
                ProfileInfoRow("হিসাব নম্বর", member.accountNumber.ifBlank { "—" })
                ProfileInfoRow("যোগদানের তারিখ", BengaliFormatters.formatIsoDateBn(member.joiningDate))
                ProfileInfoRow("সদস্য স্ট্যাটাস", BengaliFormatters.memberStatusLabel(member.status))
                if (member.notes.isNotBlank()) ProfileInfoRow("নোট / মন্তব্য", member.notes)

                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                MemberSwitchRow(
                    label = "অ্যাপ লগইন অনুমোদিত",
                    checked = member.loginEnabled,
                    onCheckedChange = { onSetLoginAccess(member, it) }
                )
                MemberSwitchRow(
                    label = "গ্যালারি মন্তব্য বন্ধ রাখুন",
                    checked = member.commentsDisabled,
                    onCheckedChange = { onToggleComments(member, it) }
                )
                if (!isSelf && member.userId.isNotBlank()) {
                    MemberSwitchRow(
                        label = "সুপার এডমিন অধিকার",
                        checked = isAdminUser,
                        onCheckedChange = { onToggleAdmin(member, it) }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Text("বিশেষ কার্যনির্বাহী অনুমতি (Permissions)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                SocietyConstants.USER_PERMISSION_KEYS.forEach { key ->
                    val enabled = member.permissions[key] == true
                    MemberSwitchRow(
                        label = BengaliFormatters.permissionLabel(key),
                        checked = enabled,
                        onCheckedChange = { checked ->
                            val updated = member.permissions.toMutableMap()
                            updated[key] = checked
                            onSetPermissions(member, updated)
                        }
                    )
                }
            }
        }

        // Section 3b: Membership Validity & Renewal History
        item {
            com.example.ui.components.MembershipValidityDetailCard(
                member = member,
                isProtectedAdmin = isAdminUser || isSelf,
                onRenewClick = {
                    validityDialogMode = com.example.util.MembershipValidityCalculator.ACTION_RENEW
                },
                onEditClick = {
                    validityDialogMode = com.example.util.MembershipValidityCalculator.ACTION_EDIT
                },
                onDeactivateClick = { showDeactivateConfirm = true }
            )
        }

        // Section 4: Financial Totals
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = SomitiGreenPrimary)
                            Text("৪. আর্থিক সারসংক্ষেপ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { showAdjustmentDialog = true }) {
                            Text("সমন্বয় করুন")
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FinancialMetricBox("মোট সঞ্চয়", BengaliFormatters.formatTaka(member.totalSavings, currency), SomitiGreenPrimary, Modifier.weight(1f))
                        FinancialMetricBox("মোট গৃহীত ঋণ", BengaliFormatters.formatTaka(member.totalLoanTaken, currency), SomitiBluePrimary, Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FinancialMetricBox("ঋণ পরিশোধ", BengaliFormatters.formatTaka(member.totalLoanRepaid, currency), SomitiGreenPrimary, Modifier.weight(1f))
                        FinancialMetricBox("বকেয়া ঋণ", BengaliFormatters.formatTaka(member.outstandingLoan, currency), SomitiRedError, Modifier.weight(1f))
                    }
                    if (member.admissionFee > 0 || member.initialDeposit > 0 || memberFdrs.isNotEmpty()) {
                        ProfileInfoRow("ভর্তি ফি / প্রাথমিক জমা", "${BengaliFormatters.formatTaka(member.admissionFee, currency)} / ${BengaliFormatters.formatTaka(member.initialDeposit, currency)}")
                        ProfileInfoRow("এফডিআর (FDR) হিসাব", "${BengaliFormatters.formatCount(memberFdrs.size)}টি")
                    }
                }
            }
        }

        // Section 4b: Online Billing, Loan Installment & Fine Controls
        item {
            ProfileSectionCard(
                title = "৪খ. অনলাইন বিল, কিস্তি ও জরিমানা নির্ধারণ",
                icon = Icons.Rounded.Payments,
                onEdit = { showEditPayableDialog = true },
                editTestTag = "member_edit_payable_btn"
            ) {
                ProfileInfoRow("নির্ধারিত সঞ্চয় বিল", BengaliFormatters.formatTaka(member.scheduledSavingsDue, currency))
                ProfileInfoRow(
                    "ঋণের কিস্তি (স্বয়ংক্রিয়)",
                    if (payablePreview.loanDue > 0.0) {
                        val codePart = if (payablePreview.targetLoanCode.isNotBlank()) " (${payablePreview.targetLoanCode})" else ""
                        "${BengaliFormatters.formatTaka(payablePreview.loanDue, currency)}$codePart"
                    } else {
                        "কোনো সক্রিয় কিস্তি নেই"
                    }
                )
                ProfileInfoRow("বকেয়া জরিমানা", BengaliFormatters.formatTaka(member.pendingFineAmount, currency))
                if (member.fineReason.isNotBlank()) {
                    ProfileInfoRow("জরিমানার কারণ", member.fineReason)
                }
                ProfileInfoRow(
                    "বিশেষ প্রদেয় ওভাররাইড",
                    if (member.specialPayableEnabled) {
                        "সক্রিয় (${BengaliFormatters.formatTaka(member.specialPayableAmount, currency)})"
                    } else {
                        "বন্ধ"
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                ProfileInfoRow(
                    "মোট অনলাইন প্রদেয়",
                    BengaliFormatters.formatTaka(payablePreview.totalPayable, currency)
                )
            }
        }

        // Section 5: Immutable Ledger History Tabs
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("৫. লেনদেন ও সমন্বয় ইতিহাস", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "সঞ্চয় (${BengaliFormatters.formatCount(memberSavings.size)})",
                        "ঋণ (${BengaliFormatters.formatCount(memberLoans.size)})",
                        "কিস্তি (${BengaliFormatters.formatCount(memberRepayments.size)})",
                        "এফডিআর (${BengaliFormatters.formatCount(memberFdrs.size)})",
                        "সমন্বয় (${BengaliFormatters.formatCount(memberAdjustments.size)})",
                        "জরিমানা (${BengaliFormatters.formatCount(memberFines.size)})"
                    ).forEachIndexed { idx, label ->
                        FilterChip(
                            selected = ledgerTab == idx,
                            onClick = { ledgerTab = idx },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        when (ledgerTab) {
            0 -> {
                if (memberSavings.isEmpty()) item { EmptyStateCard("কোনো সঞ্চয় লেনদেন নেই") }
                else items(memberSavings, key = { it.id }) { tx ->
                    val termLabel = SavingsTermHelper.formatTypeAndDurationBn(tx)
                    val endIso = if (termLabel != null) SavingsTermHelper.resolveDisplayEndDate(tx) else ""
                    val termSuffix = when {
                        termLabel != null && endIso.isNotBlank() -> " • $termLabel (শেষ: ${BengaliFormatters.formatIsoDateBn(endIso)})"
                        termLabel != null -> " • $termLabel"
                        else -> ""
                    }
                    LedgerHistoryRowCard(
                        title = BengaliFormatters.txTypeLabel(tx.type),
                        subtitle = "${BengaliFormatters.formatIsoDateBn(tx.depositDate)} • ${tx.transactionCode}$termSuffix",
                        amount = BengaliFormatters.formatTaka(tx.amount, currency),
                        color = if (tx.type == "DEPOSIT") SomitiGreenPrimary else SomitiRedError
                    )
                }
            }
            1 -> {
                if (memberLoans.isEmpty()) item { EmptyStateCard("কোনো ঋণ রেকর্ড নেই") }
                else items(memberLoans, key = { it.id }) { l ->
                    LedgerHistoryRowCard(
                        title = "ঋণ (${BengaliFormatters.loanStatusLabel(l.status)}) • ${l.purpose.ifBlank { l.loanCode }}",
                        subtitle = "${BengaliFormatters.formatIsoDateBn(l.applicationDate)} • বাকি: ${BengaliFormatters.formatTaka(l.remainingBalance, currency)}",
                        amount = BengaliFormatters.formatTaka(l.principalAmount, currency),
                        color = SomitiBluePrimary
                    )
                }
            }
            2 -> {
                if (memberRepayments.isEmpty()) item { EmptyStateCard("কোনো ঋণ কিস্তি নেই") }
                else items(memberRepayments, key = { it.id }) { r ->
                    LedgerHistoryRowCard(
                        title = "কিস্তি পরিশোধ (${r.repaymentCode})",
                        subtitle = "${BengaliFormatters.formatIsoDateBn(r.paymentDate)} • ${BengaliFormatters.paymentMethodLabel(r.paymentMethod)}",
                        amount = BengaliFormatters.formatTaka(r.amount, currency),
                        color = SomitiGreenPrimary
                    )
                }
            }
            3 -> {
                if (memberFdrs.isEmpty()) item { EmptyStateCard("কোনো এফডিআর হিসাব নেই") }
                else items(memberFdrs, key = { it.id }) { f ->
                    LedgerHistoryRowCard(
                        title = "FDR ${f.fdrAccountNumber} (${BengaliFormatters.fdrStatusLabel(f.effectiveStatus())})",
                        subtitle = "খোলার তারিখ: ${BengaliFormatters.formatIsoDateBn(f.openingDate)} • পরিপক্ব: ${BengaliFormatters.formatTaka(f.maturityAmount, currency)}",
                        amount = BengaliFormatters.formatTaka(f.depositAmount, currency),
                        color = SomitiBluePrimary
                    )
                }
            }
            4 -> {
                if (memberAdjustments.isEmpty()) item { EmptyStateCard("কোনো আর্থিক সমন্বয় রেকর্ড নেই") }
                else items(memberAdjustments, key = { it.id }) { adj ->
                    val sign = if (adj.direction == "DECREASE") "-" else "+"
                    LedgerHistoryRowCard(
                        title = "${BengaliFormatters.adjustmentBucketLabel(adj.targetBucket)} • ${adj.reason}",
                        subtitle = "${BengaliFormatters.formatIsoDateBn(adj.adjustedDate)} • ${adj.adjustmentCode}",
                        amount = "$sign${BengaliFormatters.formatTaka(adj.amount, currency)}",
                        color = if (adj.direction == "DECREASE") SomitiRedError else SomitiGreenPrimary
                    )
                }
            }
            else -> {
                if (memberFines.isEmpty()) item { EmptyStateCard("কোনো জরিমানা পরিশোধের রেকর্ড নেই") }
                else items(memberFines, key = { it.id }) { fine ->
                    LedgerHistoryRowCard(
                        title = fine.reason.ifBlank { "জরিমানা পরিশোধ" },
                        subtitle = "${BengaliFormatters.formatIsoDateBn(fine.paymentDate)} • ${fine.fineCode.ifBlank { fine.paymentRecordId.ifBlank { fine.id } }} • ${BengaliFormatters.paymentMethodLabel(fine.paymentMethod)}",
                        amount = BengaliFormatters.formatTaka(fine.amount, currency),
                        color = SomitiAmberPrimary
                    )
                }
            }
        }
    }

    if (showEditPersonal) {
        EditPersonalInfoDialog(
            member = member,
            onDismiss = { showEditPersonal = false },
            onSave = { updates, newUri, removePhoto ->
                onUpdateSection(member, "ব্যক্তিগত তথ্য", updates, newUri, removePhoto)
                showEditPersonal = false
            }
        )
    }

    if (showEditContactArea) {
        EditContactAreaDialog(
            member = member,
            areas = areas,
            otherMemberEmails = otherMemberEmails,
            onDismiss = { showEditContactArea = false },
            onSave = { updates ->
                onUpdateSection(member, "যোগাযোগ ও এলাকা", updates, null, false)
                showEditContactArea = false
            }
        )
    }

    if (showEditMembership) {
        EditMembershipNotesDialog(
            member = member,
            onDismiss = { showEditMembership = false },
            onSave = { updates ->
                onUpdateSection(member, "সদস্যপদ তথ্য", updates, null, false)
                showEditMembership = false
            }
        )
    }

    if (showEditPayableDialog) {
        EditMemberPayableDialog(
            member = member,
            memberLoans = memberLoans,
            currencySymbol = currency,
            onDismiss = { showEditPayableDialog = false },
            onSave = { savingsDue, fineAmt, reason, specialEnabled, specialAmt ->
                onUpdatePayableSettings(member, savingsDue, fineAmt, reason, specialEnabled, specialAmt)
                showEditPayableDialog = false
            }
        )
    }

    if (showAdjustmentDialog) {
        FinancialAdjustmentDialog(
            member = member,
            currencySymbol = currency,
            onDismiss = { showAdjustmentDialog = false },
            onSave = { bucket, dir, amt, reason, date ->
                onCreateAdjustment(member, bucket, dir, amt, reason, date)
                showAdjustmentDialog = false
            }
        )
    }

    validityDialogMode?.let { mode ->
        com.example.ui.components.EditOrRenewMembershipValidityDialog(
            member = member,
            initialActionType = mode,
            onDismiss = { validityDialogMode = null },
            onConfirm = { actType, valType, durVal, stDate, expDate, noteStr, reactivate ->
                onUpdateOrRenewValidity(
                    member,
                    actType,
                    valType,
                    durVal,
                    stDate,
                    expDate,
                    noteStr,
                    reactivate
                )
                validityDialogMode = null
            }
        )
    }

    if (showDeactivateConfirm) {
        AlertDialog(
            onDismissRequest = { showDeactivateConfirm = false },
            title = { Text("সদস্যকে সাময়িকভাবে নিষ্ক্রিয় করবেন?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "${member.name} (${member.memberCode})-এর সদস্যপদের মেয়াদ শেষ হয়েছে। সাময়িক নিষ্ক্রিয় করলে লগইন বন্ধ থাকবে, তবে পূর্বের সঞ্চয়, ঋণ বা কোনো হিসাব মুছে যাবে না।"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onTemporarilyDeactivateExpired(member)
                        showDeactivateConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SomitiRedError),
                    modifier = Modifier.testTag("member_detail_deactivate_confirm_btn")
                ) {
                    Text("নিষ্ক্রিয় করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeactivateConfirm = false }) { Text("বাতিল") }
            }
        )
    }
}

@Composable
private fun ProfileSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onEdit: () -> Unit,
    editTestTag: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onEdit, modifier = Modifier.testTag(editTestTag)) {
                    Icon(Icons.Rounded.Edit, contentDescription = "$title সম্পাদনা", tint = MaterialTheme.colorScheme.primary)
                }
            }
            content()
        }
    }
}

@Composable
private fun ProfileInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
private fun MemberSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun FinancialMetricBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.08f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@Composable
private fun LedgerHistoryRowCard(title: String, subtitle: String, amount: String, color: Color) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Text(amount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@Composable
private fun EditPersonalInfoDialog(
    member: Member,
    onDismiss: () -> Unit,
    onSave: (Map<String, Any?>, Uri?, Boolean) -> Unit
) {
    var name by remember { mutableStateOf(member.name) }
    var nameEn by remember { mutableStateOf(member.nameEn) }
    var fatherName by remember { mutableStateOf(member.fatherName) }
    var motherName by remember { mutableStateOf(member.motherName) }
    var dob by remember { mutableStateOf(member.dateOfBirth) }
    var gender by remember { mutableStateOf(member.gender) }
    var bloodGroup by remember { mutableStateOf(member.bloodGroup) }
    var occupation by remember { mutableStateOf(member.occupation) }
    var nidNumber by remember { mutableStateOf(member.nidNumber) }
    var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var removePhoto by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            selectedPhotoUri = uri
            removePhoto = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ব্যক্তিগত তথ্য সম্পাদনা", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MemberAvatarImage(
                        name = name.ifBlank { member.name },
                        photoUrl = if (removePhoto) null else member.photoUrl,
                        previewUri = selectedPhotoUri,
                        size = 56.dp,
                        modifier = Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    )
                    OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text("ছবি পরিবর্তন")
                    }
                    if (selectedPhotoUri != null || (!removePhoto && !member.photoUrl.isNullOrBlank())) {
                        TextButton(onClick = { selectedPhotoUri = null; removePhoto = true }) {
                            Text("সরান", color = SomitiRedError)
                        }
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("পূর্ণ নাম (বাংলা) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = nameEn, onValueChange = { nameEn = it }, label = { Text("ইংরেজি নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = fatherName, onValueChange = { fatherName = it }, label = { Text("পিতার নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = motherName, onValueChange = { motherName = it }, label = { Text("মাতার নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = dob, onValueChange = { dob = it }, label = { Text("জন্ম তারিখ (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("লিঙ্গ", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SocietyConstants.GENDERS.forEach { g ->
                        FilterChip(selected = gender == g, onClick = { gender = g }, label = { Text(g) })
                    }
                }
                Text("রক্তের গ্রুপ", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SocietyConstants.BLOOD_GROUPS.forEach { bg ->
                        FilterChip(selected = bloodGroup == bg, onClick = { bloodGroup = bg }, label = { Text(bg) })
                    }
                }
                OutlinedTextField(value = occupation, onValueChange = { occupation = it }, label = { Text("পেশা") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = nidNumber, onValueChange = { nidNumber = it }, label = { Text("NID নম্বর") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().length >= 2,
                onClick = {
                    onSave(
                        mapOf(
                            "name" to name.trim(),
                            "nameEn" to nameEn.trim(),
                            "fatherName" to fatherName.trim(),
                            "motherName" to motherName.trim(),
                            "dateOfBirth" to dob.trim(),
                            "gender" to gender,
                            "bloodGroup" to bloodGroup,
                            "occupation" to occupation.trim(),
                            "nidNumber" to nidNumber.trim()
                        ),
                        selectedPhotoUri,
                        removePhoto
                    )
                }
            ) { Text("সংরক্ষণ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

@Composable
private fun EditContactAreaDialog(
    member: Member,
    areas: List<AreaRecord>,
    otherMemberEmails: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onSave: (Map<String, Any?>) -> Unit
) {
    var email by remember(member.id) { mutableStateOf(member.email) }
    var phone by remember(member.id) { mutableStateOf(member.phone) }
    var presentAddress by remember(member.id) { mutableStateOf(member.presentAddress.ifBlank { member.address }) }
    var permanentAddress by remember(member.id) { mutableStateOf(member.permanentAddress) }
    var selectedAreaId by remember(member.id) { mutableStateOf(member.areaId) }
    var selectedAreaName by remember(member.id) { mutableStateOf(member.areaName) }
    var resetGoogleLink by remember(member.id) { mutableStateOf(false) }
    var error by remember(member.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("যোগাযোগ, Google ইমেইল ও এলাকা", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it; error = null },
                    label = { Text("সদস্যের Gmail ঠিকানা (সরাসরি লগইনের জন্য)") },
                    placeholder = { Text("member@gmail.com") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    supportingText = {
                        Text(
                            "এখানে সদস্যের Gmail লিখে Save করলে সদস্য Continue with Google দিয়ে সরাসরি লগইন করতে পারবেন। কোনো লিংক অনুমোদনের প্রয়োজন নেই।"
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("edit_member_email")
                )
                if (member.userId.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Google সংযোগ রিসেট করুন",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "সদস্য নতুন ডিভাইস বা নতুন Google সেশনে লগইন করতে সমস্যা হলে চালু করুন।",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = resetGoogleLink,
                                onCheckedChange = { resetGoogleLink = it },
                                modifier = Modifier.testTag("edit_contact_reset_google_switch")
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; error = null },
                    label = { Text("মোবাইল নম্বর") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = presentAddress, onValueChange = { presentAddress = it }, label = { Text("বর্তমান ঠিকানা") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = permanentAddress, onValueChange = { permanentAddress = it }, label = { Text("স্থায়ী ঠিকানা") }, modifier = Modifier.fillMaxWidth())
                Text("এলাকা নির্বাচন করুন", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selectedAreaId.isBlank(),
                        onClick = { selectedAreaId = ""; selectedAreaName = "" },
                        label = { Text("কোনো এলাকা নয়") }
                    )
                    areas.forEach { area ->
                        FilterChip(
                            selected = selectedAreaId == area.id,
                            onClick = { selectedAreaId = area.id; selectedAreaName = area.name },
                            label = { Text(area.name) }
                        )
                    }
                }
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanEmail = email.trim().take(120)
                    val normEmail = PhoneAndInputValidator.normalizeEmail(cleanEmail)
                    if (cleanEmail.isNotBlank() && !PhoneAndInputValidator.isValidEmail(cleanEmail)) {
                        error = "সঠিক Google ইমেইল ঠিকানা লিখুন।"
                        return@Button
                    }
                    if (normEmail.isNotBlank() && normEmail in otherMemberEmails) {
                        error = "এই Google ইমেইলটি ইতিমধ্যেই অন্য একজন সদস্যের সাথে যুক্ত রয়েছে।"
                        return@Button
                    }
                    val existingNormalized = PhoneAndInputValidator.normalizeEmail(
                        member.normalizedEmail.ifBlank { member.email }
                    )
                    val emailChanged = normEmail != existingNormalized
                    val updates = mutableMapOf<String, Any?>(
                        "email" to cleanEmail,
                        "normalizedEmail" to normEmail,
                        "phone" to phone.trim(),
                        "normalizedPhone" to PhoneAndInputValidator.normalizeBangladeshPhone(phone.trim()),
                        "address" to presentAddress.trim(),
                        "presentAddress" to presentAddress.trim(),
                        "permanentAddress" to permanentAddress.trim(),
                        "areaId" to selectedAreaId,
                        "areaName" to selectedAreaName
                    )
                    if (emailChanged || resetGoogleLink) {
                        updates["userId"] = ""
                        updates["preCreated"] = true
                        updates["accountLinked"] = false
                    }
                    onSave(updates)
                },
                modifier = Modifier.testTag("edit_contact_save_btn")
            ) { Text("সংরক্ষণ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

@Composable
private fun EditMembershipNotesDialog(
    member: Member,
    onDismiss: () -> Unit,
    onSave: (Map<String, Any?>) -> Unit
) {
    var memberCode by remember { mutableStateOf(member.memberCode) }
    var accountNumber by remember { mutableStateOf(member.accountNumber) }
    var joiningDate by remember { mutableStateOf(member.joiningDate) }
    var status by remember { mutableStateOf(member.status) }
    var notes by remember { mutableStateOf(member.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("সদস্যপদ তথ্য সম্পাদনা", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = memberCode, onValueChange = { memberCode = it }, label = { Text("সদস্য কোড") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = accountNumber, onValueChange = { accountNumber = it }, label = { Text("হিসাব নম্বর") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = joiningDate, onValueChange = { joiningDate = it }, label = { Text("যোগদানের তারিখ (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ACTIVE", "PENDING", "INACTIVE").forEach { st ->
                        FilterChip(selected = status == st, onClick = { status = st }, label = { Text(BengaliFormatters.memberStatusLabel(st)) })
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("নোট / মন্তব্য") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        mapOf(
                            "memberCode" to memberCode.trim(),
                            "accountNumber" to accountNumber.trim(),
                            "joiningDate" to joiningDate.trim(),
                            "status" to status,
                            "notes" to notes.trim()
                        )
                    )
                }
            ) { Text("সংরক্ষণ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

@Composable
private fun FinancialAdjustmentDialog(
    member: Member,
    currencySymbol: String = "৳",
    onDismiss: () -> Unit,
    onSave: (bucket: String, direction: String, amount: Double, reason: String, date: String) -> Unit
) {
    var bucket by remember { mutableStateOf("SAVINGS") }
    var direction by remember { mutableStateOf("INCREASE") }
    var amountText by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(BengaliFormatters.todayIsoDate()) }
    var error by remember { mutableStateOf<String?>(null) }

    val currentBalance = when (bucket) {
        "LOAN_TAKEN" -> member.totalLoanTaken
        "LOAN_REPAID" -> member.totalLoanRepaid
        else -> member.totalSavings
    }
    val parsedAmt = PhoneAndInputValidator.parseLocalizedDouble(amountText) ?: 0.0
    val signedDelta = if (direction == "DECREASE") -parsedAmt else parsedAmt
    val projectedBalance = (currentBalance + signedDelta).coerceAtLeast(0.0)
    val exceedsCurrent = direction == "DECREASE" && parsedAmt > currentBalance

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("সঞ্চয় ও আর্থিক সমন্বয় (অডিট লগসহ)", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("সদস্য: ${member.name} (${member.memberCode})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text("হিসাব খাত", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("SAVINGS", "LOAN_TAKEN", "LOAN_REPAID").forEach { b ->
                        FilterChip(
                            selected = bucket == b,
                            onClick = { bucket = b; error = null },
                            label = { Text(BengaliFormatters.adjustmentBucketLabel(b)) }
                        )
                    }
                }
                Text("সমন্বয়ের ধরন", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = direction == "INCREASE", onClick = { direction = "INCREASE"; error = null }, label = { Text("যোগ / বৃদ্ধি (+)") })
                    FilterChip(selected = direction == "DECREASE", onClick = { direction = "DECREASE"; error = null }, label = { Text("বিয়োগ / হ্রাস (-)") })
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; error = null },
                    label = { Text("টাকার পরিমাণ *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("adjustment_amount_input")
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "আগের ব্যালেন্স (${BengaliFormatters.adjustmentBucketLabel(bucket)}): ${BengaliFormatters.formatTaka(currentBalance, currencySymbol)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (parsedAmt > 0.0) {
                            Text(
                                text = "সমন্বয়: ${if (direction == "DECREASE") "-" else "+"}${BengaliFormatters.formatTaka(parsedAmt, currencySymbol)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (direction == "DECREASE") SomitiRedError else SomitiGreenPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "নতুন ব্যালেন্স হবে: ${BengaliFormatters.formatTaka(projectedBalance, currencySymbol)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (exceedsCurrent) SomitiRedError else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it; error = null },
                    label = { Text("সংশোধনের সুনির্দিষ্ট কারণ *") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("adjustment_reason_input")
                )
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("তারিখ (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = PhoneAndInputValidator.parseLocalizedDouble(amountText) ?: 0.0
                    when {
                        amt <= 0 -> error = "সঠিক টাকার পরিমাণ দিন।"
                        direction == "DECREASE" && amt > currentBalance ->
                            error = "বর্তমান ব্যালেন্সের (${BengaliFormatters.formatTaka(currentBalance, currencySymbol)}) বেশি হ্রাস করা যাবে না।"
                        reason.trim().length < 3 -> error = "কমপক্ষে ৩ অক্ষরের কারণ লিখুন।"
                        else -> onSave(bucket, direction, amt, reason.trim(), date.trim())
                    }
                },
                modifier = Modifier.testTag("adjustment_save_btn")
            ) { Text("নিশ্চিত করুন") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

@Composable
private fun EditMemberPayableDialog(
    member: Member,
    memberLoans: List<LoanRecord>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (
        scheduledSavingsDue: Double,
        pendingFineAmount: Double,
        fineReason: String,
        specialPayableEnabled: Boolean,
        specialPayableAmount: Double
    ) -> Unit
) {
    var savingsDueText by remember { mutableStateOf(if (member.scheduledSavingsDue > 0.0) member.scheduledSavingsDue.toString() else "0") }
    var fineAmountText by remember { mutableStateOf(if (member.pendingFineAmount > 0.0) member.pendingFineAmount.toString() else "0") }
    var fineReason by remember { mutableStateOf(member.fineReason) }
    var specialEnabled by remember { mutableStateOf(member.specialPayableEnabled) }
    var specialAmountText by remember { mutableStateOf(if (member.specialPayableAmount > 0.0) member.specialPayableAmount.toString() else "0") }
    var error by remember { mutableStateOf<String?>(null) }

    val parsedSavings = PhoneAndInputValidator.parseLocalizedDouble(savingsDueText)?.coerceAtLeast(0.0) ?: 0.0
    val parsedFine = PhoneAndInputValidator.parseLocalizedDouble(fineAmountText)?.coerceAtLeast(0.0) ?: 0.0
    val parsedSpecial = PhoneAndInputValidator.parseLocalizedDouble(specialAmountText)?.coerceAtLeast(0.0) ?: 0.0
    val livePreview = remember(member, memberLoans, parsedSavings, parsedFine, fineReason, specialEnabled, parsedSpecial) {
        PayableCalculator.calculate(
            member.copy(
                scheduledSavingsDue = parsedSavings,
                pendingFineAmount = parsedFine,
                fineReason = fineReason.trim(),
                specialPayableEnabled = specialEnabled,
                specialPayableAmount = parsedSpecial
            ),
            memberLoans
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("অনলাইন বিল, কিস্তি ও জরিমানা", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${member.name} (${member.memberCode})", fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = savingsDueText,
                    onValueChange = { savingsDueText = it; error = null },
                    label = { Text("নির্ধারিত সঞ্চয় বিল ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_payable_savings_input")
                )
                OutlinedTextField(
                    value = fineAmountText,
                    onValueChange = { fineAmountText = it; error = null },
                    label = { Text("বকেয়া জরিমানা ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_payable_fine_input")
                )
                OutlinedTextField(
                    value = fineReason,
                    onValueChange = { fineReason = it },
                    label = { Text("জরিমানার কারণ (ঐচ্ছিক)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_payable_fine_reason_input")
                )
                MemberSwitchRow(
                    label = "বিশেষ প্রদেয় পরিমাণ (ওভাররাইড)",
                    checked = specialEnabled,
                    onCheckedChange = { specialEnabled = it; error = null }
                )
                if (specialEnabled) {
                    OutlinedTextField(
                        value = specialAmountText,
                        onValueChange = { specialAmountText = it; error = null },
                        label = { Text("বিশেষ মোট প্রদেয় ($currencySymbol)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("edit_payable_special_input")
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("সদস্য প্রদর্শিত প্রদেয় (প্রিভিউ):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text("• সঞ্চয়: ${BengaliFormatters.formatTaka(livePreview.savingsDue, currencySymbol)}", style = MaterialTheme.typography.bodySmall)
                        Text("• ঋণের কিস্তি: ${BengaliFormatters.formatTaka(livePreview.loanDue, currencySymbol)}", style = MaterialTheme.typography.bodySmall)
                        Text("• জরিমানা: ${BengaliFormatters.formatTaka(livePreview.fineDue, currencySymbol)}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "মোট প্রদেয়: ${BengaliFormatters.formatTaka(livePreview.totalPayable, currencySymbol)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sav = PhoneAndInputValidator.parseLocalizedDouble(savingsDueText)
                    val fine = PhoneAndInputValidator.parseLocalizedDouble(fineAmountText)
                    val spec = if (specialEnabled) PhoneAndInputValidator.parseLocalizedDouble(specialAmountText) else 0.0
                    when {
                        sav == null || sav < 0.0 -> error = "সঠিক সঞ্চয় বিল লিখুন।"
                        fine == null || fine < 0.0 -> error = "সঠিক জরিমানার পরিমাণ লিখুন।"
                        specialEnabled && (spec == null || spec < 0.0) -> error = "সঠিক বিশেষ প্রদেয় পরিমাণ লিখুন।"
                        else -> onSave(sav, fine, fineReason.trim(), specialEnabled, spec ?: 0.0)
                    }
                },
                modifier = Modifier.testTag("edit_payable_save_btn")
            ) { Text("সংরক্ষণ করুন") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

