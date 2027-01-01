package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MemberAvatarImage
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters

// ============================================================================
// 1. কমিটি ব্যবস্থাপনা (Committee Management)
// ============================================================================
@Composable
fun CommitteeScreen(
    committeeMembers: List<CommitteeMemberRecord>,
    members: List<Member>,
    onUpsertCommittee: (CommitteeMemberRecord) -> Unit,
    onDeleteCommittee: (CommitteeMemberRecord) -> Unit
) {
    var statusFilter by remember { mutableStateOf("ACTIVE") } // ACTIVE | PAST | ALL
    var searchQuery by remember { mutableStateOf("") }
    var editingRecord by remember { mutableStateOf<CommitteeMemberRecord?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    val filtered = remember(committeeMembers, statusFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        committeeMembers.filter { c ->
            val matchFilter = when (statusFilter) {
                "ACTIVE" -> c.active
                "PAST" -> !c.active
                else -> true
            }
            val matchQ = q.isEmpty() ||
                c.name.lowercase().contains(q) ||
                c.designation.lowercase().contains(q) ||
                c.committeeCode.lowercase().contains(q)
            matchFilter && matchQ
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editingRecord = null; showDialog = true },
                modifier = Modifier.testTag("fab_add_committee")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "নতুন কমিটি সদস্য")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("কার্যনির্বাহী কমিটি ব্যবস্থাপনা", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            item {
                SomitiSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "নাম বা পদবি দিয়ে খুঁজুন..."
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = statusFilter == "ACTIVE", onClick = { statusFilter = "ACTIVE" }, label = { Text("বর্তমান কমিটি") })
                    FilterChip(selected = statusFilter == "PAST", onClick = { statusFilter = "PAST" }, label = { Text("সাবেক কমিটি") })
                    FilterChip(selected = statusFilter == "ALL", onClick = { statusFilter = "ALL" }, label = { Text("সকল (${BengaliFormatters.formatCount(committeeMembers.size)})") })
                }
            }
            if (filtered.isEmpty()) {
                item { EmptyStateCard("কোনো কমিটি সদস্য যোগ করা হয়নি। নিচের '+' বাটনে চাপুন।") }
            } else {
                items(filtered, key = { it.id }) { rec ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(rec.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    StatusPill(
                                        text = if (rec.active) "সক্রিয়" else "সাবেক",
                                        color = if (rec.active) SomitiGreenPrimary else SomitiAmberPrimary
                                    )
                                }
                                Text("${rec.designation} • ${rec.committeeCode}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                if (rec.phone.isNotBlank()) Text("মোবাইল: ${rec.phone}", style = MaterialTheme.typography.bodySmall)
                                if (rec.termStart.isNotBlank() || rec.termEnd.isNotBlank()) {
                                    Text("মেয়াদ: ${rec.termStart.ifBlank { "—" }} থেকে ${rec.termEnd.ifBlank { "চলমান" }}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (rec.responsibilities.isNotBlank()) {
                                    Text(rec.responsibilities, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Row {
                                IconButton(onClick = { editingRecord = rec; showDialog = true }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "সম্পাদনা")
                                }
                                IconButton(onClick = { onDeleteCommittee(rec) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "মুছুন", tint = SomitiRedError)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        CommitteeEditDialog(
            initial = editingRecord,
            members = members,
            onDismiss = { showDialog = false },
            onSave = {
                onUpsertCommittee(it)
                showDialog = false
            }
        )
    }
}

@Composable
private fun CommitteeEditDialog(
    initial: CommitteeMemberRecord?,
    members: List<Member>,
    onDismiss: () -> Unit,
    onSave: (CommitteeMemberRecord) -> Unit
) {
    var selectedMemberId by remember { mutableStateOf(initial?.memberId.orEmpty()) }
    var selectedMemberCode by remember { mutableStateOf(initial?.memberCode.orEmpty()) }
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var designation by remember { mutableStateOf(initial?.designation.orEmpty()) }
    var phone by remember { mutableStateOf(initial?.phone.orEmpty()) }
    var termStart by remember { mutableStateOf(initial?.termStart.orEmpty().ifBlank { BengaliFormatters.todayIsoDate() }) }
    var termEnd by remember { mutableStateOf(initial?.termEnd.orEmpty()) }
    var responsibilities by remember { mutableStateOf(initial?.responsibilities.orEmpty()) }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    val presets = listOf("সভাপতি", "সহ-সভাপতি", "সাধারণ সম্পাদক", "কোষাধ্যক্ষ", "সাংগঠনিক সম্পাদক", "নির্বাহী সদস্য")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "নতুন কমিটি সদস্য" else "কমিটি তথ্য সম্পাদনা", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (members.isNotEmpty()) {
                    Text("বিদ্যমান সদস্য থেকে বেছে নিন (ঐচ্ছিক)", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        members.take(25).forEach { m ->
                            FilterChip(
                                selected = selectedMemberId == m.id,
                                onClick = {
                                    selectedMemberId = m.id
                                    selectedMemberCode = m.memberCode
                                    name = m.name
                                    if (m.phone.isNotBlank()) phone = m.phone
                                },
                                label = { Text("${m.name} (${m.memberCode})") }
                            )
                        }
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("পূর্ণ নাম *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("পদবি বাছাই বা লিখুন *", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.forEach { d ->
                        FilterChip(selected = designation == d, onClick = { designation = d }, label = { Text(d) })
                    }
                }
                OutlinedTextField(value = designation, onValueChange = { designation = it }, label = { Text("পদবি *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("মোবাইল নম্বর") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = termStart, onValueChange = { termStart = it }, label = { Text("শুরু") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = termEnd, onValueChange = { termEnd = it }, label = { Text("শেষ") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = responsibilities, onValueChange = { responsibilities = it }, label = { Text("দায়িত্ব ও বিবরণ") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("বর্তমান কমিটিতে সক্রিয়")
                    Switch(checked = active, onCheckedChange = { active = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().length >= 2 && designation.trim().length >= 2,
                onClick = {
                    onSave(
                        (initial ?: CommitteeMemberRecord()).copy(
                            memberId = selectedMemberId,
                            memberCode = selectedMemberCode,
                            name = name.trim(),
                            designation = designation.trim(),
                            phone = phone.trim(),
                            termStart = termStart.trim(),
                            termEnd = termEnd.trim(),
                            responsibilities = responsibilities.trim(),
                            active = active
                        )
                    )
                }
            ) { Text("সংরক্ষণ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

// ============================================================================
// 2. ইউজার ও অনুমতি ব্যবস্থাপনা (User & Permissions Management)
// ============================================================================
@Composable
fun UserPermissionsScreen(
    members: List<Member>,
    admins: List<AdminRecord>,
    currentUserId: String,
    onSetLoginAccess: (Member, Boolean) -> Unit,
    onToggleComments: (Member, Boolean) -> Unit,
    onToggleAdmin: (Member, Boolean) -> Unit,
    onSetPermissions: (Member, Map<String, Boolean>) -> Unit,
    onOpenMemberDetail: (Member) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("ALL") } // ALL | ADMIN | LOGIN_OFF
    var permMember by remember { mutableStateOf<Member?>(null) }
    val adminUidSet = remember(admins) { admins.map { it.uid }.toSet() }

    val filtered = remember(members, adminUidSet, query, filter) {
        val q = query.trim().lowercase()
        members.filter { m ->
            val isAdmin = m.userId in adminUidSet || m.role == "SUPER_ADMIN"
            val matchFilter = when (filter) {
                "ADMIN" -> isAdmin
                "LOGIN_OFF" -> !m.loginEnabled
                else -> true
            }
            val matchQ = q.isEmpty() ||
                m.name.lowercase().contains(q) ||
                m.email.lowercase().contains(q) ||
                m.normalizedEmail.lowercase().contains(q) ||
                m.memberCode.lowercase().contains(q) ||
                m.phone.lowercase().contains(q)
            matchFilter && matchQ
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("ইউজার ও অনুমতি ব্যবস্থাপনা", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        item {
            SomitiSearchField(query = query, onQueryChange = { query = it }, placeholder = "সদস্য বা Google ইমেইল খুঁজুন...")
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filter == "ALL", onClick = { filter = "ALL" }, label = { Text("সকল (${BengaliFormatters.formatCount(members.size)})") })
                FilterChip(selected = filter == "ADMIN", onClick = { filter = "ADMIN" }, label = { Text("এডমিন") })
                FilterChip(selected = filter == "LOGIN_OFF", onClick = { filter = "LOGIN_OFF" }, label = { Text("লগইন বন্ধ") })
            }
        }
        if (filtered.isEmpty()) {
            item { EmptyStateCard("কোনো ইউজার পাওয়া যায়নি") }
        } else {
            items(filtered, key = { it.id }) { m ->
                val isAdmin = m.userId in adminUidSet || m.role == "SUPER_ADMIN"
                val enabledPermCount = m.permissions.count { it.value }
                val handleLabel = m.email.ifBlank { m.phone.ifBlank { "Google অ্যাকাউন্ট যুক্ত নয়" } }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MemberAvatarImage(name = m.name, photoUrl = m.photoUrl, size = 44.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("${m.memberCode} • $handleLabel", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill(
                                text = if (isAdmin) "সুপার এডমিন" else "${BengaliFormatters.formatCount(enabledPermCount)}টি অনুমতি",
                                color = if (isAdmin) SomitiBluePrimary else SomitiGreenPrimary
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("অ্যাপ লগইন সক্রিয়", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = m.loginEnabled, onCheckedChange = { onSetLoginAccess(m, it) })
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("মন্তব্য বন্ধ রাখুন", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = m.commentsDisabled, onCheckedChange = { onToggleComments(m, it) })
                        }
                        if (m.userId.isNotBlank() && m.userId != currentUserId) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("এডমিন রোল প্রদান", style = MaterialTheme.typography.bodySmall)
                                Switch(checked = isAdmin, onCheckedChange = { onToggleAdmin(m, it) })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { permMember = m }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("অনুমতি সেট করুন")
                            }
                            TextButton(onClick = { onOpenMemberDetail(m) }) {
                                Text("প্রোফাইল")
                            }
                        }
                    }
                }
            }
        }
    }

    permMember?.let { target ->
        var perms by remember(target.id) { mutableStateOf(target.permissions.toMutableMap()) }
        AlertDialog(
            onDismissRequest = { permMember = null },
            title = { Text("${target.name} — অনুমতি সেটিংস", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SocietyConstants.USER_PERMISSION_KEYS.forEach { key ->
                        val checked = perms[key] == true
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(BengaliFormatters.permissionLabel(key), modifier = Modifier.weight(1f))
                            Switch(
                                checked = checked,
                                onCheckedChange = { v -> perms = perms.toMutableMap().apply { put(key, v) } }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSetPermissions(target, perms)
                    permMember = null
                }) { Text("সংরক্ষণ") }
            },
            dismissButton = { TextButton(onClick = { permMember = null }) { Text("বাতিল") } }
        )
    }
}

// ============================================================================
// 3. কর্মচারীদের বেতন (Staff Salaries Payroll)
// ============================================================================
@Composable
fun StaffSalariesScreen(
    salaries: List<StaffSalaryRecord>,
    currencySymbol: String,
    onUpsertSalary: (StaffSalaryRecord) -> Unit,
    onDeleteSalary: (StaffSalaryRecord) -> Unit
) {
    var statusFilter by remember { mutableStateOf("ALL") } // ALL | PAID | PENDING
    var searchQuery by remember { mutableStateOf("") }
    var editingSalary by remember { mutableStateOf<StaffSalaryRecord?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    val filtered = remember(salaries, statusFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        salaries.filter { s ->
            val matchStatus = statusFilter == "ALL" || s.status == statusFilter
            val matchQ = q.isEmpty() || s.staffName.lowercase().contains(q) || s.designation.lowercase().contains(q) || s.salaryMonth.contains(q)
            matchStatus && matchQ
        }
    }
    val totalPaid = remember(salaries) { salaries.filter { it.status == "PAID" }.sumOf { it.netAmount } }
    val totalPending = remember(salaries) { salaries.filter { it.status == "PENDING" }.sumOf { it.netAmount } }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { editingSalary = null; showDialog = true }, modifier = Modifier.testTag("fab_add_salary")) {
                Icon(Icons.Rounded.Add, contentDescription = "বেতন যোগ")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("কর্মচারীদের বেতন ও সম্মানী", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Card(modifier = Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = SomitiGreenPrimary.copy(alpha = 0.1f))) {
                        Column(Modifier.padding(12.dp)) {
                            Text("পরিশোধিত বেতন", style = MaterialTheme.typography.labelSmall)
                            Text(BengaliFormatters.formatTaka(totalPaid, currencySymbol), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = SomitiGreenPrimary)
                        }
                    }
                    Card(modifier = Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = SomitiAmberPrimary.copy(alpha = 0.12f))) {
                        Column(Modifier.padding(12.dp)) {
                            Text("বকেয়া বেতন", style = MaterialTheme.typography.labelSmall)
                            Text(BengaliFormatters.formatTaka(totalPending, currencySymbol), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = SomitiAmberPrimary)
                        }
                    }
                }
            }
            item {
                SomitiSearchField(query = searchQuery, onQueryChange = { searchQuery = it }, placeholder = "নাম, পদবি বা মাস (YYYY-MM) লিখুন...")
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = statusFilter == "ALL", onClick = { statusFilter = "ALL" }, label = { Text("সকল") })
                    FilterChip(selected = statusFilter == "PAID", onClick = { statusFilter = "PAID" }, label = { Text("পরিশোধিত") })
                    FilterChip(selected = statusFilter == "PENDING", onClick = { statusFilter = "PENDING" }, label = { Text("অপেক্ষমাণ") })
                }
            }
            if (filtered.isEmpty()) {
                item { EmptyStateCard("কোনো বেতন রেকর্ড নেই") }
            } else {
                items(filtered, key = { it.id }) { s ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(s.staffName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    StatusPill(
                                        text = if (s.status == "PAID") "পরিশোধিত" else "অপেক্ষমাণ",
                                        color = if (s.status == "PAID") SomitiGreenPrimary else SomitiAmberPrimary
                                    )
                                }
                                Text("${s.designation} • মাস: ${s.salaryMonth}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(
                                    "মূল: ${BengaliFormatters.formatTaka(s.baseAmount, currencySymbol)} + বোনাস: ${BengaliFormatters.formatTaka(s.bonusAmount, currencySymbol)} - কর্তন: ${BengaliFormatters.formatTaka(s.deductionAmount, currencySymbol)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text("নিট বেতন: ${BengaliFormatters.formatTaka(s.netAmount, currencySymbol)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                            Row {
                                IconButton(onClick = { editingSalary = s; showDialog = true }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "সম্পাদনা")
                                }
                                IconButton(onClick = { onDeleteSalary(s) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "মুছুন", tint = SomitiRedError)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        StaffSalaryDialog(
            initial = editingSalary,
            currencySymbol = currencySymbol,
            onDismiss = { showDialog = false },
            onSave = {
                onUpsertSalary(it)
                showDialog = false
            }
        )
    }
}

@Composable
private fun StaffSalaryDialog(
    initial: StaffSalaryRecord?,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (StaffSalaryRecord) -> Unit
) {
    var staffName by remember { mutableStateOf(initial?.staffName.orEmpty()) }
    var designation by remember { mutableStateOf(initial?.designation.orEmpty()) }
    var phone by remember { mutableStateOf(initial?.phone.orEmpty()) }
    var salaryMonth by remember { mutableStateOf(initial?.salaryMonth.orEmpty().ifBlank { BengaliFormatters.currentYearMonth() }) }
    var baseText by remember { mutableStateOf(initial?.baseAmount?.toLong()?.toString() ?: "") }
    var bonusText by remember { mutableStateOf(initial?.bonusAmount?.toLong()?.toString() ?: "0") }
    var deductionText by remember { mutableStateOf(initial?.deductionAmount?.toLong()?.toString() ?: "0") }
    var paymentMethod by remember { mutableStateOf(initial?.paymentMethod ?: "CASH") }
    var paymentDate by remember { mutableStateOf(initial?.paymentDate.orEmpty().ifBlank { BengaliFormatters.todayIsoDate() }) }
    var status by remember { mutableStateOf(initial?.status ?: "PAID") }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }

    val base = baseText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val bonus = bonusText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val deduction = deductionText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val net = (base + bonus - deduction).coerceAtLeast(0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "বেতন রেকর্ড যোগ করুন" else "বেতন রেকর্ড সম্পাদনা", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = staffName, onValueChange = { staffName = it }, label = { Text("কর্মচারীর নাম *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = designation, onValueChange = { designation = it }, label = { Text("পদবি *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("মোবাইল নম্বর") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = salaryMonth, onValueChange = { salaryMonth = it }, label = { Text("মাস (YYYY-MM)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = paymentDate, onValueChange = { paymentDate = it }, label = { Text("তারিখ") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = baseText,
                    onValueChange = { baseText = it },
                    label = { Text("মূল বেতন *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bonusText,
                        onValueChange = { bonusText = it },
                        label = { Text("বোনাস") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = deductionText,
                        onValueChange = { deductionText = it },
                        label = { Text("কর্তন") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("নিট প্রদেয়: ${BengaliFormatters.formatTaka(net, currencySymbol)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = SomitiGreenPrimary)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SocietyConstants.PAYMENT_METHODS.forEach { pm ->
                        FilterChip(selected = paymentMethod == pm, onClick = { paymentMethod = pm }, label = { Text(BengaliFormatters.paymentMethodLabel(pm)) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = status == "PAID", onClick = { status = "PAID" }, label = { Text("পরিশোধিত (PAID)") })
                    FilterChip(selected = status == "PENDING", onClick = { status = "PENDING" }, label = { Text("অপেক্ষমাণ (PENDING)") })
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("নোট") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = staffName.trim().length >= 2 && designation.trim().length >= 2 && net > 0,
                onClick = {
                    onSave(
                        (initial ?: StaffSalaryRecord()).copy(
                            staffName = staffName.trim(),
                            designation = designation.trim(),
                            phone = phone.trim(),
                            salaryMonth = salaryMonth.trim(),
                            baseAmount = base,
                            bonusAmount = bonus,
                            deductionAmount = deduction,
                            netAmount = net,
                            paymentMethod = paymentMethod,
                            paymentDate = paymentDate.trim(),
                            status = status,
                            notes = notes.trim()
                        )
                    )
                }
            ) { Text("সংরক্ষণ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}
