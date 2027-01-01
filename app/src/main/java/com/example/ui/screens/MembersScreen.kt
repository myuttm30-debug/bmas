package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.AdminRecord
import com.example.data.AreaRecord
import com.example.data.Member
import com.example.data.MemberDeletionPreview
import com.example.data.SocietyConstants
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MemberAvatarImage
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sms
import com.example.data.SmsLogRecord
import com.example.sms.MemberTransactionSmsFormatter
import com.example.ui.components.EditOrRenewMembershipValidityDialog
import com.example.ui.components.MembershipValidityFormSection
import com.example.util.BengaliFormatters
import com.example.util.MembershipValidityCalculator
import com.example.util.PhoneAndInputValidator

@Composable
fun MembersScreen(
    members: List<Member>,
    admins: List<AdminRecord>,
    currentUserId: String,
    currencySymbol: String,
    openAddImmediately: Boolean = false,
    onConsumeOpenAdd: () -> Unit = {},
    areas: List<AreaRecord> = emptyList(),
    pendingEntityIds: Set<String> = emptySet(),
    onOpenMemberDetail: ((Member) -> Unit)? = null,
    onCreateMemberByAdmin: (
        name: String,
        customMemberCode: String,
        email: String,
        phone: String,
        address: String,
        status: String,
        photoUri: Uri?
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onCreateMemberFull: ((
        name: String,
        nameEn: String,
        customMemberCode: String,
        email: String,
        phone: String,
        fatherName: String,
        motherName: String,
        dateOfBirth: String,
        gender: String,
        bloodGroup: String,
        occupation: String,
        nidNumber: String,
        presentAddress: String,
        permanentAddress: String,
        areaId: String,
        areaName: String,
        joiningDate: String,
        accountNumber: String,
        admissionFee: Double,
        initialDeposit: Double,
        status: String,
        notes: String,
        photoUri: Uri?,
        membershipValidityType: String,
        membershipDurationValue: Int,
        membershipStartDate: String,
        membershipExpiryDate: String
    ) -> Unit)? = null,
    onSetMemberLoginAccess: (Member, Boolean) -> Unit = { _, _ -> },
    onUpdateMember: (
        memberId: String,
        name: String,
        email: String,
        updateEmail: Boolean,
        forceResetGoogleLink: Boolean,
        phone: String,
        address: String,
        joiningDate: String,
        status: String,
        newPhotoUri: Uri?,
        removeExistingPhoto: Boolean
    ) -> Unit,
    onChangeStatus: (Member, String, String) -> Unit,
    onToggleAdmin: (Member, Boolean) -> Unit,
    onDeleteMember: (Member) -> Unit,
    onToggleMemberComments: (Member, Boolean) -> Unit = { _, _ -> },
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
    memberDeletionPreview: MemberDeletionPreview? = null,
    isLoadingDeletionPreview: Boolean = false,
    onRequestMemberDeletionPreview: (Member) -> Unit = {},
    onClearMemberDeletionPreview: () -> Unit = {},
    smsHistory: List<SmsLogRecord> = emptyList(),
    onRetryWelcomeSms: (SmsLogRecord) -> Unit = {},
    onOpenSmsHistory: () -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var currentPage by remember { mutableIntStateOf(0) }
    val pageSize = 8

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<Member?>(null) }
    var selectedMemberDetail by remember { mutableStateOf<Member?>(null) }
    var deletingMember by remember { mutableStateOf<Member?>(null) }
    var validityEditTarget by remember { mutableStateOf<Pair<Member, String>?>(null) }
    var deactivateExpiredTarget by remember { mutableStateOf<Member?>(null) }
    var rejectingMemberTarget by remember { mutableStateOf<Member?>(null) }

    LaunchedEffect(openAddImmediately) {
        if (openAddImmediately) {
            showCreateDialog = true
            onConsumeOpenAdd()
        }
    }

    val adminUidSet = remember(admins) { admins.map { it.uid }.toSet() }
    val todayIso = remember { BengaliFormatters.todayIsoDate() }
    val expiredCount = remember(members, todayIso) {
        members.count { m ->
            !m.role.equals("SUPER_ADMIN", ignoreCase = true) &&
                MembershipValidityCalculator.evaluate(m, todayIso).isExpired
        }
    }

    val filteredMembers = remember(members, searchQuery, statusFilter, adminUidSet, todayIso) {
        members.filter { m ->
            val isAdm = m.role.equals("SUPER_ADMIN", ignoreCase = true) || m.userId in adminUidSet
            val isIncomplete = !isAdm && isMemberProfileIncomplete(m)
            val validityEval = MembershipValidityCalculator.evaluate(m, todayIso)
            val matchesStatus = when (statusFilter) {
                "ALL" -> true
                "INCOMPLETE" -> isIncomplete
                "EXPIRED" -> !isAdm && validityEval.isExpired
                else -> validityEval.effectiveStatus == statusFilter
            }
            val q = searchQuery.trim().lowercase()
            val matchesSearch = q.isEmpty() ||
                m.name.lowercase().contains(q) ||
                m.nameEn.lowercase().contains(q) ||
                m.email.lowercase().contains(q) ||
                m.normalizedEmail.lowercase().contains(q) ||
                m.areaName.lowercase().contains(q) ||
                m.memberCode.lowercase().contains(q) ||
                m.phone.lowercase().contains(q) ||
                m.normalizedPhone.lowercase().contains(q)
            matchesStatus && matchesSearch
        }
    }

    val totalPages = ((filteredMembers.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val safePage = currentPage.coerceIn(0, totalPages - 1)
    val paginatedMembers = filteredMembers.drop(safePage * pageSize).take(pageSize)

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_add_member")
            ) {
                Icon(Icons.Rounded.PersonAdd, contentDescription = "নতুন সদস্য যোগ করুন")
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
                        text = "সদস্য ব্যবস্থাপনা (${BengaliFormatters.formatCount(filteredMembers.size)} জন)",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    SomitiSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it; currentPage = 0 },
                        placeholder = "নাম, Google ইমেইল, আইডি, এলাকা বা মোবাইল দিয়ে খুঁজুন...",
                        tag = "member_search_input"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val expiredLabel = if (expiredCount > 0) {
                            "মেয়াদ শেষ (${BengaliFormatters.formatCount(expiredCount)})"
                        } else {
                            "মেয়াদ শেষ"
                        }
                        val chips = listOf(
                            "ALL" to "সকল",
                            "ACTIVE" to "সক্রিয়",
                            "EXPIRED" to expiredLabel,
                            "PENDING" to "অপেক্ষমাণ",
                            "INCOMPLETE" to "অসম্পূর্ণ প্রোফাইল",
                            "INACTIVE" to "নিষ্ক্রিয়",
                            "REJECTED" to "প্রত্যাখ্যাত"
                        )
                        chips.forEach { (key, label) ->
                            FilterChip(
                                selected = statusFilter == key,
                                onClick = { statusFilter = key; currentPage = 0 },
                                label = { Text(label) },
                                modifier = Modifier.testTag("members_filter_${key.lowercase()}")
                            )
                        }
                    }
                }
            }

            if (paginatedMembers.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Group,
                        title = "কোনো সদস্য পাওয়া যায়নি",
                        subtitle = "অনুসন্ধান পরিবর্তন করুন অথবা '+' বাটনে ট্যাপ করে নতুন সদস্য যোগ করুন।"
                    )
                }
            } else {
                items(paginatedMembers, key = { it.id }) { member ->
                    val isSuperAdmin = member.role.equals("SUPER_ADMIN", ignoreCase = true) ||
                        member.userId in adminUidSet
                    val isProtectedAdmin = member.userId == currentUserId ||
                        member.id == currentUserId ||
                        isSuperAdmin
                    val validityEval = MembershipValidityCalculator.evaluate(member, todayIso)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (onOpenMemberDetail != null) onOpenMemberDetail(member)
                                else selectedMemberDetail = member
                            }
                            .testTag("member_card_${member.id}"),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (validityEval.isExpired) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        border = if (validityEval.isExpired) {
                            BorderStroke(1.2.dp, SomitiRedError.copy(alpha = 0.55f))
                        } else null,
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    MemberAvatarImage(
                                        name = member.name,
                                        photoUrl = member.photoUrl,
                                        size = 46.dp
                                    )
                                    Column {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = member.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (isSuperAdmin) {
                                                Icon(
                                                    imageVector = Icons.Rounded.AdminPanelSettings,
                                                    contentDescription = "সুপার এডমিন",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = buildString {
                                                append(member.memberCode)
                                                if (member.email.isNotBlank()) {
                                                    append(" • ${member.email}")
                                                }
                                                if (member.phone.isNotBlank()) {
                                                    append(" • ${member.phone}")
                                                }
                                                append(" • যোগদান: ${BengaliFormatters.formatIsoDateBn(member.joiningDate)}")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (!member.loginEnabled) {
                                            Text(
                                                text = "লগইন অ্যাক্সেস বন্ধ আছে",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SomitiRedError,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        } else if (member.userId.isBlank()) {
                                            Text(
                                                text = if (member.email.isNotBlank()) {
                                                    "Gmail সংরক্ষিত — সরাসরি Google লগইনের জন্য প্রস্তুত"
                                                } else {
                                                    "Gmail নির্ধারিত নয় (এডিট করে Gmail সেভ করুন)"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (member.email.isNotBlank()) SomitiGreenPrimary else SomitiAmberPrimary,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        val isIncomplete = !isSuperAdmin && isMemberProfileIncomplete(member)
                                        if (member.areaName.isNotBlank() || member.id in pendingEntityIds || isIncomplete || validityEval.hasValidity) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier
                                                    .padding(top = 3.dp)
                                                    .horizontalScroll(rememberScrollState())
                                            ) {
                                                if (validityEval.hasValidity) {
                                                    StatusPill(
                                                        text = "${BengaliFormatters.formatIsoDateBn(member.membershipExpiryDate)} • ${validityEval.remainingDaysLabelBn}",
                                                        color = when {
                                                            validityEval.isExpired -> SomitiRedError
                                                            validityEval.isExpiringSoon -> SomitiAmberPrimary
                                                            else -> SomitiGreenPrimary
                                                        }
                                                    )
                                                }
                                                if (member.areaName.isNotBlank()) {
                                                    StatusPill(text = member.areaName, color = SomitiBluePrimary)
                                                }
                                                if (isIncomplete) {
                                                    StatusPill(text = "অসম্পূর্ণ প্রোফাইল", color = SomitiAmberPrimary)
                                                }
                                                if (member.id in pendingEntityIds) {
                                                    StatusPill(text = "অফলাইন সিঙ্ক", color = SomitiAmberPrimary)
                                                }
                                            }
                                        }
                                    }
                                }
                                StatusPill(
                                    text = BengaliFormatters.memberStatusLabel(validityEval.effectiveStatus),
                                    statusKey = validityEval.effectiveStatus
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("মোট সঞ্চয়", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        BengaliFormatters.formatTaka(member.totalSavings, currencySymbol),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = SomitiGreenPrimary
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("বকেয়া ঋণ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        BengaliFormatters.formatTaka(member.outstandingLoan, currencySymbol),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            val accountSmsRecord = remember(smsHistory, member.id, member.memberCode) {
                                val targetDocCode = MemberTransactionSmsFormatter.buildAccountActivationSmsDocCode(
                                    member.id.ifBlank { member.memberCode }
                                )
                                smsHistory.firstOrNull { rec ->
                                    rec.smsCode == targetDocCode ||
                                        (MemberTransactionSmsFormatter.isAccountActivationSmsCode(rec.smsCode) &&
                                            ((member.id.isNotBlank() && rec.recipientMemberId == member.id) ||
                                                (member.memberCode.isNotBlank() && rec.recipientMemberCode == member.memberCode)))
                                }
                            }
                            if (accountSmsRecord != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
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
                                                text = BengaliFormatters.smsStatusLabel(accountSmsRecord.status),
                                                statusKey = accountSmsRecord.status
                                            )
                                        }
                                        if (accountSmsRecord.errorMessage.isNotBlank() && accountSmsRecord.status in listOf("PENDING", "FAILED")) {
                                            Text(
                                                text = accountSmsRecord.errorMessage,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (accountSmsRecord.status == "FAILED") SomitiRedError else SomitiAmberPrimary
                                            )
                                        }
                                        if (accountSmsRecord.status in listOf("PENDING", "FAILED")) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                OutlinedButton(
                                                    onClick = { onRetryWelcomeSms(accountSmsRecord) },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                    modifier = Modifier.testTag("member_welcome_sms_retry_${member.id}")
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

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (member.status == "PENDING") {
                                        Button(
                                            onClick = { onChangeStatus(member, "ACTIVE", "") },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = SomitiGreenPrimary)
                                        ) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("অনুমোদন", style = MaterialTheme.typography.labelMedium)
                                        }
                                        OutlinedButton(
                                            onClick = { rejectingMemberTarget = member },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                        ) {
                                            Text("প্রত্যাখ্যান", style = MaterialTheme.typography.labelMedium, color = SomitiRedError)
                                        }
                                    } else {
                                        TextButton(onClick = {
                                            if (onOpenMemberDetail != null) onOpenMemberDetail(member)
                                            else selectedMemberDetail = member
                                        }) {
                                            Text("পূর্ণাঙ্গ প্রোফাইল")
                                        }
                                        if (validityEval.isExpired && !isProtectedAdmin) {
                                            OutlinedButton(
                                                onClick = {
                                                    validityEditTarget = member to MembershipValidityCalculator.ACTION_RENEW
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                modifier = Modifier.testTag("member_renew_btn_${member.id}")
                                            ) {
                                                Icon(Icons.Rounded.Autorenew, contentDescription = null, modifier = Modifier.size(15.dp), tint = SomitiGreenPrimary)
                                                Spacer(Modifier.width(4.dp))
                                                Text("নবায়ন", style = MaterialTheme.typography.labelMedium, color = SomitiGreenPrimary)
                                            }
                                            if (member.status != "INACTIVE" || member.loginEnabled) {
                                                OutlinedButton(
                                                    onClick = { deactivateExpiredTarget = member },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                    modifier = Modifier.testTag("member_deactivate_expired_btn_${member.id}")
                                                ) {
                                                    Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(15.dp), tint = SomitiRedError)
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("নিষ্ক্রিয়", style = MaterialTheme.typography.labelMedium, color = SomitiRedError)
                                                }
                                            }
                                        }
                                    }
                                }
                                Row {
                                    IconButton(onClick = { editingMember = member }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "সম্পাদনা", tint = MaterialTheme.colorScheme.primary)
                                    }
                                    if (!isProtectedAdmin) {
                                        IconButton(
                                            onClick = {
                                                deletingMember = member
                                                onRequestMemberDeletionPreview(member)
                                            },
                                            modifier = Modifier.testTag("member_delete_btn_${member.id}")
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "সদস্য ও সকল লেনদেন মুছুন", tint = SomitiRedError)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (totalPages > 1) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { if (safePage > 0) currentPage = safePage - 1 },
                                enabled = safePage > 0
                            ) {
                                Text("পূর্ববর্তী")
                            }
                            Text(
                                text = "পৃষ্ঠা ${BengaliFormatters.formatCount(safePage + 1)} / ${BengaliFormatters.formatCount(totalPages)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            OutlinedButton(
                                onClick = { if (safePage < totalPages - 1) currentPage = safePage + 1 },
                                enabled = safePage < totalPages - 1
                            ) {
                                Text("পরবর্তী")
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showCreateDialog) {
        val allMemberEmails = remember(members) {
            members.mapNotNull {
                it.normalizedEmail.ifBlank { PhoneAndInputValidator.normalizeEmail(it.email) }
                    .takeIf { e -> e.isNotBlank() }
            }.toSet()
        }
        CreateMemberByAdminDialog(
            areas = areas,
            existingMemberEmails = allMemberEmails,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, code, email, phone, address, status, photoUri ->
                onCreateMemberByAdmin(name, code, email, phone, address, status, photoUri)
                showCreateDialog = false
            },
            onCreateFull = onCreateMemberFull?.let { fullHandler ->
                { name, nameEn, code, email, phone, fatherName, motherName, dob, gender, bloodGroup, occupation, nid, presentAddr, permAddr, areaId, areaName, joinDate, accNo, admFee, initDep, status, notes, photoUri, vType, vDur, vStart, vExpiry ->
                    fullHandler(name, nameEn, code, email, phone, fatherName, motherName, dob, gender, bloodGroup, occupation, nid, presentAddr, permAddr, areaId, areaName, joinDate, accNo, admFee, initDep, status, notes, photoUri, vType, vDur, vStart, vExpiry)
                    showCreateDialog = false
                }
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
                        onChangeStatus(targetMember, "REJECTED", reason.trim())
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

    validityEditTarget?.let { (targetMember, initMode) ->
        EditOrRenewMembershipValidityDialog(
            member = targetMember,
            initialActionType = initMode,
            onDismiss = { validityEditTarget = null },
            onConfirm = { actType, valType, durVal, stDate, expDate, noteStr, reactivate ->
                onUpdateOrRenewValidity(
                    targetMember,
                    actType,
                    valType,
                    durVal,
                    stDate,
                    expDate,
                    noteStr,
                    reactivate
                )
                validityEditTarget = null
            }
        )
    }

    deactivateExpiredTarget?.let { targetMember ->
        AlertDialog(
            onDismissRequest = { deactivateExpiredTarget = null },
            title = { Text("সদস্যকে সাময়িকভাবে নিষ্ক্রিয় করবেন?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "${targetMember.name} (${targetMember.memberCode})-এর সদস্যপদের মেয়াদ শেষ হয়েছে। সাময়িক নিষ্ক্রিয় করলে লগইন বন্ধ থাকবে, তবে পূর্বের সঞ্চয়, ঋণ বা কোনো হিসাব মুছে যাবে না।"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onTemporarilyDeactivateExpired(targetMember)
                        deactivateExpiredTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SomitiRedError)
                ) {
                    Text("সাময়িক নিষ্ক্রিয় করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { deactivateExpiredTarget = null }) { Text("বাতিল") }
            }
        )
    }

    editingMember?.let { member ->
        val otherEmails = remember(members, member.id) {
            members.filter { it.id != member.id }
                .mapNotNull {
                    it.normalizedEmail.ifBlank { PhoneAndInputValidator.normalizeEmail(it.email) }
                        .takeIf { e -> e.isNotBlank() }
                }
                .toSet()
        }
        EditMemberProfileDialog(
            member = member,
            otherMemberEmails = otherEmails,
            onDismiss = { editingMember = null },
            onSave = { name, email, resetGoogleLink, phone, address, joiningDate, status, newPhotoUri, removeExistingPhoto ->
                onUpdateMember(
                    member.id,
                    name,
                    email,
                    true,
                    resetGoogleLink,
                    phone,
                    address,
                    joiningDate,
                    status,
                    newPhotoUri,
                    removeExistingPhoto
                )
                editingMember = null
            }
        )
    }

    selectedMemberDetail?.let { member ->
        val isSuperAdmin = member.role.equals("SUPER_ADMIN", ignoreCase = true) || member.userId in adminUidSet
        val isProtectedAdmin = member.userId == currentUserId || member.id == currentUserId || isSuperAdmin

        AlertDialog(
            onDismissRequest = { selectedMemberDetail = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MemberAvatarImage(
                        name = member.name,
                        photoUrl = member.photoUrl,
                        size = 54.dp
                    )
                    Column {
                        Text(member.name, fontWeight = FontWeight.Bold)
                        Text(
                            text = member.memberCode,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = if (member.email.isNotBlank()) Icons.Rounded.MarkEmailRead else Icons.Rounded.Email,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (member.email.isNotBlank()) SomitiGreenPrimary else MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = member.email.takeIf { it.isNotBlank() }?.let { "Google ইমেইল: $it" } ?: "Google ইমেইল নির্ধারিত নয়",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(member.phone.ifBlank { "যোগাযোগের মোবাইল নম্বর নেই" })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(member.address.ifBlank { "ঠিকানা নেই" })
                    }
                    Text("মোট সঞ্চয়: ${BengaliFormatters.formatTaka(member.totalSavings, currencySymbol)}", fontWeight = FontWeight.Bold, color = SomitiGreenPrimary)
                    Text("মোট ঋণ গ্রহণ: ${BengaliFormatters.formatTaka(member.totalLoanTaken, currencySymbol)}")
                    Text("মোট ঋণ পরিশোধ: ${BengaliFormatters.formatTaka(member.totalLoanRepaid, currencySymbol)}")

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("সক্রিয় সদস্য স্ট্যাটাস", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = member.status == "ACTIVE",
                            enabled = !isProtectedAdmin,
                            onCheckedChange = { active ->
                                onChangeStatus(member, if (active) "ACTIVE" else "INACTIVE", "")
                                selectedMemberDetail = null
                            }
                        )
                    }

                    if (!isProtectedAdmin) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("অ্যাপ লগইন অ্যাক্সেস", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = if (member.loginEnabled) "সদস্য প্রবেশ করতে পারবেন" else "প্রবেশ সাময়িকভাবে বন্ধ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (member.loginEnabled) SomitiGreenPrimary else SomitiRedError
                                )
                            }
                            Switch(
                                checked = member.loginEnabled,
                                onCheckedChange = { enabled ->
                                    onSetMemberLoginAccess(member, enabled)
                                    selectedMemberDetail = null
                                },
                                modifier = Modifier.testTag("member_login_access_toggle_${member.id}")
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Google লগইন অবস্থা ও নিরাপত্তা",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (member.userId.isNotBlank()) {
                                        "অ্যাকাউন্ট অবস্থা: সরাসরি Google লগইন সক্রিয় আছে"
                                    } else if (member.email.isNotBlank()) {
                                        "অ্যাকাউন্ট অবস্থা: ${member.email} সংরক্ষিত — সদস্য Continue with Google করলে সরাসরি লগইন করতে পারবেন"
                                    } else {
                                        "অ্যাকাউন্ট অবস্থা: এখনো Gmail নির্ধারিত হয়নি"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("গ্যালারিতে মন্তব্য অনুমতি", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = !member.commentsDisabled,
                            onCheckedChange = { allowed ->
                                onToggleMemberComments(member, !allowed)
                                selectedMemberDetail = null
                            },
                            modifier = Modifier.testTag("member_comments_toggle_${member.id}")
                        )
                    }

                    if (member.userId != currentUserId) {
                        if (isSuperAdmin) {
                            OutlinedButton(
                                onClick = {
                                    onToggleAdmin(member, false)
                                    selectedMemberDetail = null
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SomitiRedError),
                                modifier = Modifier.fillMaxWidth().testTag("revoke_legacy_admin_btn")
                            ) {
                                Text("পূর্ববর্তী সুপার এডমিন অনুমতি বাতিল করুন")
                            }
                        } else {
                            Text(
                                text = "নিরাপত্তা নীতি: সমিতিতে শুধুমাত্র একজন একক সুপার এডমিন অনুমোদিত।",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedMemberDetail = null }) {
                    Text("বন্ধ করুন")
                }
            }
        )
    }

    deletingMember?.let { member ->
        val preview = memberDeletionPreview?.takeIf { it.memberId == member.id }
        AlertDialog(
            onDismissRequest = {
                deletingMember = null
                onClearMemberDeletionPreview()
            },
            title = {
                Text(
                    text = "সদস্য ও সকল সংশ্লিষ্ট লেনদেন মুছবেন?",
                    fontWeight = FontWeight.Bold,
                    color = SomitiRedError
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${member.name} (${member.memberCode})-এর সদস্য প্রোফাইল মুছে ফেললে তার সকল আর্থিক লেনদেন, ঋণ, কিস্তি ও এফডিআর ডেটাবেস থেকে স্থায়ীভাবে মুছে যাবে।",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("সদস্যের তথ্য", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text("নাম: ${member.name} • আইডি: ${member.memberCode}", style = MaterialTheme.typography.bodySmall)
                            if (member.phone.isNotBlank()) {
                                Text("মোবাইল: ${member.phone}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                "সঞ্চয়: ${BengaliFormatters.formatTaka(member.totalSavings, currencySymbol)} • বকেয়া ঋণ: ${BengaliFormatters.formatTaka(member.outstandingLoan, currencySymbol)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (isLoadingDeletionPreview && preview == null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("সদস্যের সকল লেনদেন যাচাই হচ্ছে...", style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (preview != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "স্বয়ংক্রিয়ভাবে মুছে যাবে (মোট ${BengaliFormatters.formatCount(preview.totalRelatedRecords + 1)}টি রেকর্ড):",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SomitiRedError
                                )
                                Text("• সদস্য প্রোফাইল", style = MaterialTheme.typography.bodySmall)
                                Text("• সঞ্চয় ও উত্তোলন লেনদেন: ${BengaliFormatters.formatCount(preview.savingsCount)}টি", style = MaterialTheme.typography.bodySmall)
                                Text("• ঋণের রেকর্ড: ${BengaliFormatters.formatCount(preview.loansCount)}টি", style = MaterialTheme.typography.bodySmall)
                                Text("• ঋণের কিস্তি পরিশোধ: ${BengaliFormatters.formatCount(preview.repaymentsCount)}টি", style = MaterialTheme.typography.bodySmall)
                                Text("• এফডিআর (FDR) অ্যাকাউন্ট: ${BengaliFormatters.formatCount(preview.fdrCount)}টি", style = MaterialTheme.typography.bodySmall)
                                Text("• সদস্য আবেদন (Requests): ${BengaliFormatters.formatCount(preview.requestsCount)}টি", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMember(member)
                        deletingMember = null
                    },
                    enabled = !isLoadingDeletionPreview,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SomitiRedError,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_cascade_delete_member_btn")
                ) {
                    Text("হ্যাঁ, স্থায়ীভাবে মুছুন")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        deletingMember = null
                        onClearMemberDeletionPreview()
                    }
                ) {
                    Text("বাতিল")
                }
            }
        )
    }

}

private fun isMemberProfileIncomplete(member: Member): Boolean {
    return member.phone.isBlank() ||
        (member.presentAddress.isBlank() && member.address.isBlank()) ||
        member.nidNumber.isBlank() ||
        (member.email.isBlank() && member.userId.isBlank())
}

@Composable
private fun CreateMemberByAdminDialog(
    areas: List<AreaRecord> = emptyList(),
    existingMemberEmails: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onCreate: (
        name: String,
        customMemberCode: String,
        email: String,
        phone: String,
        address: String,
        status: String,
        photoUri: Uri?
    ) -> Unit,
    onCreateFull: ((
        name: String,
        nameEn: String,
        customMemberCode: String,
        email: String,
        phone: String,
        fatherName: String,
        motherName: String,
        dateOfBirth: String,
        gender: String,
        bloodGroup: String,
        occupation: String,
        nidNumber: String,
        presentAddress: String,
        permanentAddress: String,
        areaId: String,
        areaName: String,
        joiningDate: String,
        accountNumber: String,
        admissionFee: Double,
        initialDeposit: Double,
        status: String,
        notes: String,
        photoUri: Uri?,
        membershipValidityType: String,
        membershipDurationValue: Int,
        membershipStartDate: String,
        membershipExpiryDate: String
    ) -> Unit)? = null
) {
    var name by remember { mutableStateOf("") }
    var nameEn by remember { mutableStateOf("") }
    var customCode by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var permanentAddress by remember { mutableStateOf("") }
    var fatherName by remember { mutableStateOf("") }
    var motherName by remember { mutableStateOf("") }
    var dob by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("") }
    var bloodGroup by remember { mutableStateOf("") }
    var occupation by remember { mutableStateOf("") }
    var nidNumber by remember { mutableStateOf("") }
    var selectedAreaId by remember { mutableStateOf("") }
    var selectedAreaName by remember { mutableStateOf("") }
    var joiningDate by remember { mutableStateOf(BengaliFormatters.todayIsoDate()) }
    var accountNumber by remember { mutableStateOf("") }
    var admissionFeeText by remember { mutableStateOf("") }
    var initialDepositText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var showExtendedFields by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("ACTIVE") }
    var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var validityType by remember { mutableStateOf(MembershipValidityCalculator.VALIDITY_TYPE_YEARS) }
    var validityDurationValue by remember { mutableIntStateOf(1) }
    var validityExpiryDate by remember {
        mutableStateOf(
            MembershipValidityCalculator.calculateExpiryDate(
                BengaliFormatters.todayIsoDate(),
                MembershipValidityCalculator.VALIDITY_TYPE_YEARS,
                1
            )
        )
    }
    var validityExpiryManuallyEdited by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedPhotoUri = uri
            error = null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নতুন সদস্য যোগ করুন", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MemberAvatarImage(
                        name = name.ifBlank { "সদস্য" },
                        photoUrl = null,
                        previewUri = selectedPhotoUri,
                        size = 68.dp,
                        modifier = Modifier.border(
                            width = 1.5.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            shape = CircleShape
                        )
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "সদস্যের প্রোফাইল ছবি (ঐচ্ছিক)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.testTag("create_member_pick_photo_btn")
                            ) {
                                Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (selectedPhotoUri == null) "ছবি নির্বাচন" else "পরিবর্তন")
                            }
                            if (selectedPhotoUri != null) {
                                TextButton(onClick = { selectedPhotoUri = null }) {
                                    Text("সরান", color = SomitiRedError)
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("পূর্ণ নাম *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_member_name")
                )
                OutlinedTextField(
                    value = customCode,
                    onValueChange = { customCode = it },
                    label = { Text("সদস্য আইডি (ঐচ্ছিক, যেমন: BMAS-001)") },
                    placeholder = { Text("খালি রাখলে স্বয়ংক্রিয়ভাবে তৈরি হবে") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_member_code")
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it; error = null },
                    label = { Text("Google ইমেইল (লগইনের জন্য, ঐচ্ছিক)") },
                    placeholder = { Text("উদাহরণ: member@gmail.com") },
                    leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    supportingText = {
                        Text("এখানে Gmail সংরক্ষণ করলে সদস্য Continue with Google দিয়ে সরাসরি লগইন করতে পারবেন (কোনো লিংক অনুমোদনের প্রয়োজন নেই)।")
                    },
                    modifier = Modifier.fillMaxWidth().testTag("create_member_email")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; error = null },
                    label = { Text("যোগাযোগের মোবাইল নম্বর (ঐচ্ছিক)") },
                    placeholder = { Text("017XXXXXXXX") },
                    leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    supportingText = {
                        Text("জরুরি যোগাযোগ ও Direct SMS-এর জন্য ব্যবহৃত হবে।")
                    },
                    modifier = Modifier.fillMaxWidth().testTag("create_member_phone")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("বর্তমান ঠিকানা (ঐচ্ছিক)") },
                    modifier = Modifier.fillMaxWidth().testTag("create_member_address")
                )

                if (areas.isNotEmpty()) {
                    Text("এলাকা নির্বাচন করুন", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedAreaId.isBlank(),
                            onClick = { selectedAreaId = ""; selectedAreaName = "" },
                            label = { Text("নির্ধারিত নয়") }
                        )
                        areas.forEach { area ->
                            FilterChip(
                                selected = selectedAreaId == area.id,
                                onClick = { selectedAreaId = area.id; selectedAreaName = area.name },
                                label = { Text(area.name) }
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = { showExtendedFields = !showExtendedFields },
                    modifier = Modifier.fillMaxWidth().testTag("create_member_toggle_extended_btn")
                ) {
                    Text(if (showExtendedFields) "অতিরিক্ত তথ্য লুকান ▲" else "সম্পূর্ণ গ্রাহক তথ্য ও প্রাথমিক জমা যোগ করুন ▼")
                }

                if (showExtendedFields) {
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
                    OutlinedTextField(value = nidNumber, onValueChange = { nidNumber = it }, label = { Text("NID / জন্মনিবন্ধন নম্বর") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = permanentAddress, onValueChange = { permanentAddress = it }, label = { Text("স্থায়ী ঠিকানা") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = joiningDate,
                            onValueChange = { newJoin ->
                                joiningDate = newJoin
                                if (!validityExpiryManuallyEdited &&
                                    validityType in listOf(
                                        MembershipValidityCalculator.VALIDITY_TYPE_MONTHS,
                                        MembershipValidityCalculator.VALIDITY_TYPE_YEARS
                                    ) &&
                                    validityDurationValue > 0 &&
                                    MembershipValidityCalculator.isValidIsoDate(newJoin)
                                ) {
                                    val nextExp = MembershipValidityCalculator.calculateExpiryDate(
                                        newJoin,
                                        validityType,
                                        validityDurationValue
                                    )
                                    if (nextExp.isNotBlank()) validityExpiryDate = nextExp
                                }
                            },
                            label = { Text("ভর্তি তারিখ") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(value = accountNumber, onValueChange = { accountNumber = it }, label = { Text("হিসাব নম্বর") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = admissionFeeText,
                            onValueChange = { admissionFeeText = it },
                            label = { Text("ভর্তি ফি (৳)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = initialDepositText,
                            onValueChange = { initialDepositText = it },
                            label = { Text("প্রাথমিক সঞ্চয় (৳)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("নোট / মন্তব্য") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }

                MembershipValidityFormSection(
                    validityType = validityType,
                    durationValue = validityDurationValue,
                    startDate = joiningDate,
                    expiryDate = validityExpiryDate,
                    onValidityTypeChange = { nextType ->
                        validityType = nextType
                        validityExpiryManuallyEdited = false
                        error = null
                    },
                    onDurationValueChange = { nextDur ->
                        validityDurationValue = nextDur
                        validityExpiryManuallyEdited = false
                        error = null
                    },
                    onStartDateChange = { newJoin ->
                        joiningDate = newJoin
                        validityExpiryManuallyEdited = false
                    },
                    onExpiryDateChange = { manualExp ->
                        validityExpiryDate = manualExp
                        if (manualExp.isNotBlank()) {
                            validityExpiryManuallyEdited = true
                        }
                        error = null
                    },
                    startDateLabel = "যোগদান তারিখ থেকে (YYYY-MM-DD)",
                    showStartDateField = !showExtendedFields
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("ACTIVE", "PENDING", "INACTIVE").forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(BengaliFormatters.memberStatusLabel(st)) }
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
                    val cleanEmail = email.trim()
                    val cleanNormEmail = PhoneAndInputValidator.normalizeEmail(cleanEmail)
                    val trimmedPhone = phone.trim()
                    val normalizedPhone = if (trimmedPhone.isNotBlank()) {
                        PhoneAndInputValidator.normalizeBangladeshPhone(trimmedPhone)
                    } else ""
                    val cleanJoin = joiningDate.trim().ifBlank { BengaliFormatters.todayIsoDate() }
                    val cleanExpiry = validityExpiryDate.trim()
                    when {
                        name.trim().length < 2 -> error = "সদস্যের নাম কমপক্ষে ২ অক্ষরের হতে হবে।"
                        cleanEmail.isNotBlank() && !PhoneAndInputValidator.isValidEmail(cleanEmail) ->
                            error = "সঠিক Google ইমেইল ঠিকানা লিখুন।"
                        cleanNormEmail.isNotBlank() && cleanNormEmail in existingMemberEmails ->
                            error = "এই Google ইমেইলটি ইতিমধ্যেই অন্য একজন সদস্যের সাথে যুক্ত রয়েছে।"
                        trimmedPhone.isNotBlank() && normalizedPhone.isEmpty() ->
                            error = "সঠিক ১১ সংখ্যার বাংলাদেশি মোবাইল নম্বর লিখুন (যেমন: 017XXXXXXXX)।"
                        validityType != MembershipValidityCalculator.VALIDITY_TYPE_NONE &&
                            !MembershipValidityCalculator.isValidIsoDate(cleanExpiry) ->
                            error = "সদস্যের মেয়াদ শেষের সঠিক তারিখ (YYYY-MM-DD) দিন।"
                        validityType != MembershipValidityCalculator.VALIDITY_TYPE_NONE &&
                            MembershipValidityCalculator.isValidIsoDate(cleanJoin) &&
                            cleanExpiry < cleanJoin ->
                            error = "মেয়াদ শেষের তারিখ যোগদানের তারিখের আগে হতে পারবে না।"
                        onCreateFull != null -> onCreateFull(
                            name.trim(),
                            nameEn.trim(),
                            customCode.trim(),
                            cleanEmail,
                            normalizedPhone,
                            fatherName.trim(),
                            motherName.trim(),
                            dob.trim(),
                            gender,
                            bloodGroup,
                            occupation.trim(),
                            nidNumber.trim(),
                            address.trim(),
                            permanentAddress.trim(),
                            selectedAreaId,
                            selectedAreaName,
                            cleanJoin,
                            accountNumber.trim(),
                            admissionFeeText.toDoubleOrNull() ?: 0.0,
                            initialDepositText.toDoubleOrNull() ?: 0.0,
                            status,
                            notes.trim(),
                            selectedPhotoUri,
                            validityType,
                            validityDurationValue,
                            if (validityType == MembershipValidityCalculator.VALIDITY_TYPE_NONE) "" else cleanJoin,
                            if (validityType == MembershipValidityCalculator.VALIDITY_TYPE_NONE) "" else cleanExpiry
                        )
                        else -> onCreate(
                            name.trim(),
                            customCode.trim(),
                            cleanEmail,
                            normalizedPhone,
                            address.trim(),
                            status,
                            selectedPhotoUri
                        )
                    }
                },
                modifier = Modifier.testTag("create_member_save_btn")
            ) {
                Text("তৈরি করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        }
    )
}

@Composable
private fun EditMemberProfileDialog(
    member: Member,
    otherMemberEmails: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        email: String,
        resetGoogleLink: Boolean,
        phone: String,
        address: String,
        joiningDate: String,
        status: String,
        newPhotoUri: Uri?,
        removeExistingPhoto: Boolean
    ) -> Unit
) {
    var name by remember(member.id) { mutableStateOf(member.name) }
    var email by remember(member.id) { mutableStateOf(member.email) }
    var phone by remember(member.id) { mutableStateOf(member.phone) }
    var address by remember(member.id) { mutableStateOf(member.address) }
    var joiningDate by remember(member.id) { mutableStateOf(member.joiningDate) }
    var status by remember(member.id) { mutableStateOf(member.status) }
    var resetGoogleLink by remember(member.id) { mutableStateOf(false) }
    var selectedPhotoUri by remember(member.id) { mutableStateOf<Uri?>(null) }
    var removeExistingPhoto by remember(member.id) { mutableStateOf(false) }
    var error by remember(member.id) { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedPhotoUri = uri
            removeExistingPhoto = false
            error = null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("সদস্যের তথ্য সম্পাদনা", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MemberAvatarImage(
                        name = name.ifBlank { member.name },
                        photoUrl = if (removeExistingPhoto) null else member.photoUrl,
                        previewUri = selectedPhotoUri,
                        size = 68.dp,
                        modifier = Modifier.border(
                            width = 1.5.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            shape = CircleShape
                        )
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "সদস্যের প্রোফাইল ছবি",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.testTag("edit_member_pick_photo_btn")
                            ) {
                                Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ছবি পরিবর্তন")
                            }
                            val hasAnyPhoto = selectedPhotoUri != null || (!removeExistingPhoto && !member.photoUrl.isNullOrBlank())
                            if (hasAnyPhoto) {
                                TextButton(
                                    onClick = {
                                        selectedPhotoUri = null
                                        removeExistingPhoto = true
                                    }
                                ) {
                                    Text("ছবি সরান", color = SomitiRedError)
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("সদস্যের নাম *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("member_dialog_name")
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it; error = null },
                    label = { Text("সদস্যের Gmail ঠিকানা (সরাসরি লগইন)") },
                    placeholder = { Text("member@gmail.com") },
                    leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    supportingText = {
                        Text("এখানে Gmail সেভ করলে সদস্য Continue with Google দিয়ে সরাসরি লগইন করতে পারবেন।")
                    },
                    modifier = Modifier.fillMaxWidth().testTag("member_dialog_email")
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
                                    text = "একই বা নতুন Gmail দিয়ে নতুন Google অ্যাকাউন্ট সংযোগের জন্য চালু করুন।",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = resetGoogleLink,
                                onCheckedChange = { resetGoogleLink = it },
                                modifier = Modifier.testTag("member_dialog_reset_google_switch")
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("মোবাইল নম্বর") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("member_dialog_phone")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("ঠিকানা") },
                    modifier = Modifier.fillMaxWidth().testTag("member_dialog_address")
                )
                OutlinedTextField(
                    value = joiningDate,
                    onValueChange = { joiningDate = it },
                    label = { Text("যোগদানের তারিখ (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("ACTIVE", "PENDING", "INACTIVE").forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(BengaliFormatters.memberStatusLabel(st)) }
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
                    when {
                        name.trim().length < 2 ->
                            error = "সদস্যের নাম কমপক্ষে ২ অক্ষরের হতে হবে।"
                        cleanEmail.isNotBlank() && !PhoneAndInputValidator.isValidEmail(cleanEmail) ->
                            error = "সঠিক Google ইমেইল ঠিকানা লিখুন।"
                        normEmail.isNotBlank() && normEmail in otherMemberEmails ->
                            error = "এই Gmail ঠিকানাটি ইতিমধ্যেই অন্য একজন সদস্যের সাথে যুক্ত রয়েছে।"
                        else -> onSave(
                            name.trim(),
                            cleanEmail,
                            resetGoogleLink,
                            phone.trim(),
                            address.trim(),
                            joiningDate.trim(),
                            status,
                            selectedPhotoUri,
                            removeExistingPhoto
                        )
                    }
                },
                modifier = Modifier.testTag("member_dialog_save")
            ) {
                Text("সংরক্ষণ করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        }
    )
}
