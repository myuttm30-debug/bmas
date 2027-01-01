package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.data.MemberApplication
import com.example.data.MemberRequest
import com.example.data.SmsLogRecord
import com.example.data.SocietySettings
import com.example.sms.MemberTransactionSmsFormatter
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters
import com.example.util.PhoneAndInputValidator

@Composable
fun RequestsScreen(
    settings: SocietySettings,
    currentMember: Member?,
    requests: List<MemberRequest>,
    isAdmin: Boolean,
    members: List<Member> = emptyList(),
    memberApplications: List<MemberApplication> = emptyList(),
    onSubmitRequest: (requestType: String, amount: Double, durationMonths: Int, reason: String, onResult: (Boolean, String?) -> Unit) -> Unit,
    onReviewRequest: (request: MemberRequest, approve: Boolean, comment: String, autoSync: Boolean) -> Unit,
    onChangeMemberStatus: (Member, String, String) -> Unit = { _, _, _ -> },
    onApproveMemberApplication: (MemberApplication) -> Unit = {},
    onRejectMemberApplication: (MemberApplication, String) -> Unit = { _, _ -> },
    smsHistory: List<SmsLogRecord> = emptyList(),
    onRetryWelcomeSms: (SmsLogRecord) -> Unit = {},
    onOpenSmsHistory: () -> Unit = {}
) {
    val currency = settings.currencySymbol
    var adminTabIndex by remember { mutableIntStateOf(0) } // 0 = ঋণ/উত্তোলন, 1 = নতুন সদস্য অনুমোদন
    var statusFilter by remember { mutableStateOf("ALL") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var isSubmittingRequest by remember { mutableStateOf(false) }
    var requestSubmitError by remember { mutableStateOf<String?>(null) }
    var reviewingRequest by remember { mutableStateOf<Pair<MemberRequest, Boolean>?>(null) }
    var rejectingApplicationTarget by remember { mutableStateOf<MemberApplication?>(null) }
    var rejectingMemberTarget by remember { mutableStateOf<Member?>(null) }

    val filteredRequests = remember(requests, statusFilter) {
        if (statusFilter == "ALL") requests else requests.filter { it.status == statusFilter }
    }
    val applicationEmailSet = remember(memberApplications) {
        memberApplications.mapNotNull {
            it.normalizedEmail.ifBlank { PhoneAndInputValidator.normalizeEmail(it.email) }
                .takeIf { e -> e.isNotBlank() }
        }.toSet()
    }
    val filteredApplications = remember(memberApplications, statusFilter) {
        val base = when (statusFilter) {
            "ALL" -> memberApplications
            else -> memberApplications.filter { it.status == statusFilter }
        }
        base.sortedWith(compareBy<MemberApplication> { if (it.status == "PENDING") 0 else 1 })
    }
    val registrationCandidates = remember(members, applicationEmailSet) {
        members.filter { m ->
            val norm = m.normalizedEmail.ifBlank { PhoneAndInputValidator.normalizeEmail(m.email) }
            val notCoveredByApplication = norm.isBlank() || norm !in applicationEmailSet
            !m.role.equals("SUPER_ADMIN", ignoreCase = true) &&
                (!m.preCreated || m.status == "PENDING" || m.status == "REJECTED") &&
                (m.status == "PENDING" || notCoveredByApplication)
        }
    }
    val filteredMembersForApproval = remember(registrationCandidates, statusFilter) {
        when (statusFilter) {
            "PENDING" -> registrationCandidates.filter { it.status == "PENDING" }
            "APPROVED" -> registrationCandidates.filter { it.status == "ACTIVE" }
            "REJECTED" -> registrationCandidates.filter { it.status == "REJECTED" }
            else -> registrationCandidates
        }
    }

    val pendingReqCount = remember(requests) { requests.count { it.status == "PENDING" } }
    val pendingMemberCount = remember(members, memberApplications) {
        val appPending = memberApplications.count { it.status == "PENDING" }
        val memberOnlyPending = members.count { it.status == "PENDING" }
        appPending + memberOnlyPending
    }

    Scaffold(
        floatingActionButton = {
            if (!isAdmin) {
                FloatingActionButton(
                    onClick = {
                        requestSubmitError = null
                        isSubmittingRequest = false
                        showCreateDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("fab_new_request")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "নতুন আবেদন")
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
                        text = if (isAdmin) "আবেদন ও অনুমোদন ব্যবস্থাপনা" else "আমার আবেদনসমূহ",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )

                    if (isAdmin) {
                        TabRow(selectedTabIndex = adminTabIndex) {
                            Tab(
                                selected = adminTabIndex == 0,
                                onClick = { adminTabIndex = 0 },
                                text = {
                                    Text(
                                        text = if (pendingReqCount > 0) "ঋণ / উত্তোলন (${BengaliFormatters.formatCount(pendingReqCount)})" else "ঋণ / উত্তোলন আবেদন",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                modifier = Modifier.testTag("requests_tab_financial")
                            )
                            Tab(
                                selected = adminTabIndex == 1,
                                onClick = { adminTabIndex = 1 },
                                text = {
                                    Text(
                                        text = if (pendingMemberCount > 0) "নতুন সদস্য (${BengaliFormatters.formatCount(pendingMemberCount)})" else "নতুন সদস্য অনুমোদন",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                modifier = Modifier.testTag("requests_tab_registrations")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val filterItems = listOf(
                            "ALL" to "সকল",
                            "PENDING" to "অপেক্ষমাণ",
                            "APPROVED" to "অনুমোদিত",
                            "REJECTED" to "প্রত্যাখ্যাত"
                        )
                        filterItems.forEach { (k, label) ->
                            FilterChip(
                                selected = statusFilter == k,
                                onClick = { statusFilter = k },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            if (!isAdmin || adminTabIndex == 0) {
                if (filteredRequests.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Inbox,
                            title = "কোনো আবেদন পাওয়া যায়নি",
                            subtitle = if (isAdmin) "সদস্যদের ঋণ, উত্তোলন বা অন্যান্য আবেদন এখানে দেখা যাবে।" else "নতুন ঋণ বা উত্তোলন আবেদন করতে '+' বাটনে ট্যাপ করুন।"
                        )
                    }
                } else {
                    items(filteredRequests, key = { it.id }) { req ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${req.memberName} (${req.memberCode})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${req.requestCode} • ${BengaliFormatters.requestTypeLabel(req.requestType)} • ${BengaliFormatters.formatIsoDateBn(req.requestDate)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusPill(
                                        text = BengaliFormatters.requestStatusLabel(req.status),
                                        statusKey = req.status
                                    )
                                }

                                if (req.amount > 0) {
                                    Text(
                                        text = "আবেদনকৃত পরিমাণ: ${BengaliFormatters.formatTaka(req.amount, currency)}" +
                                            if (req.requestType == "LOAN" && req.durationMonths > 0)
                                                " (${BengaliFormatters.formatLongCount(req.durationMonths)} মাস)"
                                            else "",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                Text(
                                    text = "কারণ: ${req.reason}",
                                    style = MaterialTheme.typography.bodyMedium
                                )

                                if (req.adminComment.isNotBlank()) {
                                    Text(
                                        text = "এডমিনের মন্তব্য: ${req.adminComment}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                if (isAdmin && req.status == "PENDING") {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { reviewingRequest = req to true },
                                            colors = ButtonDefaults.buttonColors(containerColor = SomitiGreenPrimary),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("অনুমোদন করুন")
                                        }
                                        OutlinedButton(
                                            onClick = { reviewingRequest = req to false },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("প্রত্যাখ্যান", color = SomitiRedError)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (filteredApplications.isEmpty() && filteredMembersForApproval.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.HowToReg,
                            title = "কোনো নতুন সদস্য আবেদন নেই",
                            subtitle = "Google দিয়ে নতুন সদস্য আবেদন জমা হলে অথবা পেন্ডিং সদস্য থাকলে অনুমোদনের জন্য এখানে দেখা যাবে।"
                        )
                    }
                } else {
                    items(filteredApplications, key = { "app_${it.id}" }) { app ->
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("member_application_card_${app.id}"),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = app.fullName.ifBlank { "নতুন আবেদনকারী" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = buildString {
                                                append(app.applicationCode.ifBlank { app.id })
                                                if (app.email.isNotBlank()) append(" • ${app.email}")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    StatusPill(
                                        text = BengaliFormatters.requestStatusLabel(app.status),
                                        statusKey = app.status
                                    )
                                }

                                if (app.phone.isNotBlank()) {
                                    Text(
                                        text = "মোবাইল: ${app.phone}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (app.address.isNotBlank()) {
                                    Text(
                                        text = "ঠিকানা: ${app.address}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                if (app.occupation.isNotBlank()) {
                                    Text(
                                        text = "পেশা: ${app.occupation}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (app.notes.isNotBlank()) {
                                    Text(
                                        text = "মন্তব্য: ${app.notes}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (app.status == "APPROVED" && app.approvedMemberCode.isNotBlank()) {
                                    Text(
                                        text = "অনুমোদিত সদস্য আইডি: ${app.approvedMemberCode}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SomitiGreenPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (app.status == "APPROVED") {
                                    val welcomeSms = remember(smsHistory, app.approvedMemberCode, app.approvedMemberUid) {
                                        smsHistory.firstOrNull { rec ->
                                            MemberTransactionSmsFormatter.isAccountActivationSmsCode(rec.smsCode) &&
                                                ((app.approvedMemberCode.isNotBlank() && rec.recipientMemberCode == app.approvedMemberCode) ||
                                                    (app.approvedMemberUid.isNotBlank() && rec.recipientMemberId.contains(app.approvedMemberUid)))
                                        }
                                    }
                                    if (welcomeSms != null) {
                                        RequestCardWelcomeSmsBanner(
                                            record = welcomeSms,
                                            onRetry = { onRetryWelcomeSms(welcomeSms) },
                                            onOpenSmsHistory = onOpenSmsHistory
                                        )
                                    }
                                }
                                if (app.status == "REJECTED" && app.rejectionReason.isNotBlank()) {
                                    Text(
                                        text = "প্রত্যাখ্যানের কারণ: ${app.rejectionReason}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SomitiRedError
                                    )
                                }

                                if (app.status == "PENDING") {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { onApproveMemberApplication(app) },
                                            colors = ButtonDefaults.buttonColors(containerColor = SomitiGreenPrimary),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("application_approve_btn_${app.id}")
                                        ) {
                                            Text("অনুমোদন করুন")
                                        }
                                        OutlinedButton(
                                            onClick = { rejectingApplicationTarget = app },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("application_reject_btn_${app.id}")
                                        ) {
                                            Text("প্রত্যাখ্যান", color = SomitiRedError)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    items(filteredMembersForApproval, key = { "mem_${it.id}" }) { member ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = member.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = buildString {
                                                append(member.memberCode)
                                                if (member.email.isNotBlank()) append(" • ${member.email}")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    StatusPill(
                                        text = BengaliFormatters.memberStatusLabel(member.status),
                                        statusKey = member.status
                                    )
                                }

                                if (member.phone.isNotBlank()) {
                                    Text(
                                        text = "মোবাইল: ${member.phone}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "ঠিকানা: ${member.address.ifBlank { "—" }}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "আবেদনের তারিখ: ${BengaliFormatters.formatIsoDateBn(member.joiningDate)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (member.status == "PENDING") {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { onChangeMemberStatus(member, "ACTIVE", "") },
                                            colors = ButtonDefaults.buttonColors(containerColor = SomitiGreenPrimary),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("member_approve_btn_${member.id}")
                                        ) {
                                            Text("অনুমোদন করুন")
                                        }
                                        OutlinedButton(
                                            onClick = { rejectingMemberTarget = member },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("member_reject_btn_${member.id}")
                                        ) {
                                            Text("প্রত্যাখ্যান", color = SomitiRedError)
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

    if (showCreateDialog && !isAdmin) {
        SubmitRequestDialog(
            settings = settings,
            currentMember = currentMember,
            isSubmitting = isSubmittingRequest,
            serverError = requestSubmitError,
            onClearServerError = { requestSubmitError = null },
            onDismiss = {
                if (!isSubmittingRequest) {
                    requestSubmitError = null
                    showCreateDialog = false
                }
            },
            onSubmit = { type, amt, months, reason ->
                isSubmittingRequest = true
                requestSubmitError = null
                onSubmitRequest(type, amt, months, reason) { success, errMsg ->
                    isSubmittingRequest = false
                    if (success) {
                        requestSubmitError = null
                        statusFilter = "ALL"
                        showCreateDialog = false
                    } else {
                        requestSubmitError = errMsg ?: "আবেদন জমা দেওয়া যায়নি। আবার চেষ্টা করুন।"
                    }
                }
            }
        )
    }

    reviewingRequest?.let { (req, approve) ->
        var comment by remember { mutableStateOf("") }
        var autoSync by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { reviewingRequest = null },
            title = {
                Text(
                    if (approve) "আবেদন অনুমোদন করুন" else "আবেদন প্রত্যাখ্যান করুন",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "${req.memberName} • ${BengaliFormatters.requestTypeLabel(req.requestType)}",
                        fontWeight = FontWeight.SemiBold
                    )
                    if (approve && (req.requestType == "WITHDRAWAL" || req.requestType == "LOAN") && req.amount > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = autoSync, onCheckedChange = { autoSync = it })
                            Text(
                                text = if (req.requestType == "WITHDRAWAL")
                                    "স্বয়ংক্রিয়ভাবে সঞ্চয় ব্যালেন্স থেকে উত্তোলন রেকর্ড করুন"
                                else
                                    "স্বয়ংক্রিয়ভাবে অনুমোদিত ঋণ রেকর্ড তৈরি করুন",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text("এডমিন মন্তব্য (ঐচ্ছিক)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReviewRequest(req, approve, comment.trim(), autoSync)
                        reviewingRequest = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (approve) SomitiGreenPrimary else SomitiRedError
                    )
                ) {
                    Text(if (approve) "অনুমোদন নিশ্চিত করুন" else "প্রত্যাখ্যান নিশ্চিত করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { reviewingRequest = null }) { Text("বাতিল") }
            }
        )
    }

    rejectingApplicationTarget?.let { app ->
        var reason by remember(app.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectingApplicationTarget = null },
            title = { Text("সদস্য আবেদন প্রত্যাখ্যান", fontWeight = FontWeight.Bold, color = SomitiRedError) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${app.fullName} (${app.email})-এর আবেদন প্রত্যাখ্যান করার কারণ লিখুন:")
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("প্রত্যাখ্যানের কারণ (ঐচ্ছিক)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("reject_application_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRejectMemberApplication(app, reason.trim())
                        rejectingApplicationTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SomitiRedError)
                ) {
                    Text("প্রত্যাখ্যান নিশ্চিত করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { rejectingApplicationTarget = null }) { Text("বাতিল") }
            }
        )
    }

    rejectingMemberTarget?.let { targetMember ->
        var reason by remember(targetMember.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectingMemberTarget = null },
            title = { Text("সদস্য আবেদন প্রত্যাখ্যান", fontWeight = FontWeight.Bold, color = SomitiRedError) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${targetMember.name} (${targetMember.memberCode})-এর আবেদন প্রত্যাখ্যান করার কারণ লিখুন:")
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("প্রত্যাখ্যানের কারণ (ঐচ্ছিক)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("reject_member_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onChangeMemberStatus(targetMember, "REJECTED", reason.trim())
                        rejectingMemberTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SomitiRedError)
                ) {
                    Text("প্রত্যাখ্যান নিশ্চিত করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { rejectingMemberTarget = null }) { Text("বাতিল") }
            }
        )
    }

}

@Composable
private fun SubmitRequestDialog(
    settings: SocietySettings,
    currentMember: Member?,
    isSubmitting: Boolean = false,
    serverError: String? = null,
    onClearServerError: () -> Unit = {},
    onDismiss: () -> Unit,
    onSubmit: (String, Double, Int, String) -> Unit
) {
    val allowedTypes = buildList {
        if (settings.allowMemberLoanRequests) add("LOAN")
        if (settings.allowMemberWithdrawals) add("WITHDRAWAL")
        add("OTHER")
    }
    var reqType by remember { mutableStateOf(allowedTypes.first()) }
    var amountText by remember { mutableStateOf("") }
    var durationText by remember { mutableStateOf("6") }
    var reason by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val displayError = error ?: serverError

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("নতুন আবেদন জমা দিন", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allowedTypes.forEach { t ->
                        FilterChip(
                            selected = reqType == t,
                            onClick = { reqType = t; error = null; onClearServerError() },
                            label = { Text(BengaliFormatters.requestTypeLabel(t)) }
                        )
                    }
                }
                if (reqType == "WITHDRAWAL" && currentMember != null) {
                    Text(
                        "আপনার বর্তমান সঞ্চয়: ${BengaliFormatters.formatTaka(currentMember.totalSavings, settings.currencySymbol)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = SomitiGreenPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (reqType != "OTHER") {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it; error = null; onClearServerError() },
                        label = { Text("টাকার পরিমাণ (${settings.currencySymbol}) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("req_amount_input")
                    )
                }
                if (reqType == "LOAN") {
                    OutlinedTextField(
                        value = durationText,
                        onValueChange = { durationText = it; onClearServerError() },
                        label = { Text("মেয়াদ (মাস)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it; error = null; onClearServerError() },
                    label = { Text("আবেদনের কারণ ও বিবরণ *") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("req_reason_input")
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
                    val amt = if (reqType == "OTHER") 0.0 else (PhoneAndInputValidator.parseLocalizedDouble(amountText) ?: -1.0)
                    val months = if (reqType == "LOAN") (PhoneAndInputValidator.parseLocalizedInt(durationText) ?: 6).coerceIn(1, 120) else 0
                    when {
                        reqType != "OTHER" && amt <= 0 -> error = "সঠিক টাকার পরিমাণ লিখুন।"
                        reqType == "WITHDRAWAL" && currentMember != null && amt > currentMember.totalSavings ->
                            error = "আপনার সঞ্চয় ব্যালেন্সের বেশি উত্তোলন আবেদন করা যাবে না।"
                        reason.trim().length < 2 -> error = "আবেদনের বিবরণ কমপক্ষে ২ অক্ষরের লিখুন।"
                        else -> {
                            error = null
                            onSubmit(reqType, amt, months, reason.trim())
                        }
                    }
                },
                modifier = Modifier.testTag("req_submit_button")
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
                    Text("আবেদন জমা দিন")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("বাতিল") } }
    )
}

@Composable
private fun RequestCardWelcomeSmsBanner(
    record: SmsLogRecord,
    onRetry: () -> Unit,
    onOpenSmsHistory: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sms,
                        contentDescription = null,
                        tint = SomitiBluePrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "স্বাগত SMS",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                StatusPill(
                    text = BengaliFormatters.smsStatusLabel(record.status),
                    statusKey = record.status
                )
            }
            if (record.errorMessage.isNotBlank() && record.status in listOf("PENDING", "FAILED")) {
                Text(
                    text = record.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (record.status == "FAILED") SomitiRedError else SomitiAmberPrimary
                )
            }
            if (record.status in listOf("PENDING", "FAILED")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onRetry,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("request_welcome_sms_retry_${record.smsCode}")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("আবার পাঠান", style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(onClick = onOpenSmsHistory) {
                        Text("SMS ইতিহাস", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
