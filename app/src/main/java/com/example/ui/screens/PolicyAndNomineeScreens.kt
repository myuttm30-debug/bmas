package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters
import com.example.util.ReportExporter

@Composable
fun PolicyAndNomineeScreen(
    settings: SocietySettings,
    members: List<Member>,
    currentMember: Member?,
    loans: List<LoanRecord>,
    nominees: List<NomineeRecord>,
    eReceipts: List<EReceiptRecord>,
    isAdmin: Boolean,
    isBusy: Boolean,
    onAssignPolicy: (member: Member, policyNo: String, startDate: String, endDate: String, status: String) -> Unit,
    onUpsertNominee: (
        member: Member,
        existing: NomineeRecord?,
        fullName: String,
        relation: String,
        phone: String,
        address: String,
        nidNumber: String,
        sharePct: Double,
        photoUri: Uri?,
        existingPhoto: String
    ) -> Unit,
    onDeleteNominee: (NomineeRecord) -> Unit,
    onExportFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Policy Statement, 1 = Nominees
    var searchQuery by remember { mutableStateOf("") }

    val selectableMembers = remember(members, currentMember, isAdmin) {
        if (isAdmin) members.filter { !it.role.equals("SUPER_ADMIN", ignoreCase = true) }
        else listOfNotNull(currentMember)
    }

    var selectedMemberId by remember(selectableMembers) {
        mutableStateOf(selectableMembers.firstOrNull()?.id.orEmpty())
    }
    val activeMember = selectableMembers.firstOrNull { it.id == selectedMemberId } ?: selectableMembers.firstOrNull()

    var editingPolicyMember by remember { mutableStateOf<Member?>(null) }
    var editingNominee by remember { mutableStateOf<Pair<Member, NomineeRecord?>?>(null) }
    var deletingNominee by remember { mutableStateOf<NomineeRecord?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = activeTab) {
            Tab(
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                text = { Text("পলিসি ও স্টেটমেন্ট", fontWeight = FontWeight.Bold) },
                icon = { Icon(Icons.Rounded.VerifiedUser, contentDescription = null) },
                modifier = Modifier.testTag("tab_policy_statement")
            )
            Tab(
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                text = { Text("নমিনি ব্যবস্থাপনা", fontWeight = FontWeight.Bold) },
                icon = { Icon(Icons.Rounded.FamilyRestroom, contentDescription = null) },
                modifier = Modifier.testTag("tab_nominee_management")
            )
        }

        if (activeTab == 0) {
            val filteredMembers = remember(selectableMembers, searchQuery) {
                val q = searchQuery.trim().lowercase()
                if (q.isBlank()) selectableMembers
                else selectableMembers.filter {
                    it.name.lowercase().contains(q) ||
                        it.memberCode.lowercase().contains(q) ||
                        it.policyNumber.lowercase().contains(q)
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isAdmin) {
                    item {
                        SomitiSearchField(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            placeholder = "Policy Number, সদস্যের নাম বা কোড লিখুন...",
                            tag = "policy_search_input"
                        )
                    }
                }
                if (filteredMembers.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.VerifiedUser,
                            title = "কোনো পলিসি রেকর্ড পাওয়া যায়নি",
                            subtitle = "সদস্যদের পলিসি নম্বর নির্ধারণ করলে এখানে বিস্তারিত স্টেটমেন্ট দেখাবে।"
                        )
                    }
                } else {
                    items(filteredMembers, key = { it.id }) { m ->
                        val mLoans = loans.filter { it.memberId == m.id }
                        val mNominees = nominees.filter { it.memberId == m.id }
                        val mReceipts = eReceipts.filter { it.memberId == m.id }
                        val loanTaken = mLoans.filter { it.status in listOf("APPROVED", "ACTIVE", "OVERDUE", "COMPLETED") }.sumOf { it.principalAmount }
                        val loanRepaid = mLoans.sumOf { it.paidAmount }
                        val outstanding = mLoans.filter { it.status in listOf("APPROVED", "ACTIVE", "OVERDUE") }.sumOf { it.remainingBalance }
                        val cur = settings.currencySymbol

                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        MemberAvatarImage(name = m.name, photoUrl = m.photoUrl, size = 44.dp)
                                        Column {
                                            Text(m.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = "পলিসি: ${m.policyNumber.ifBlank { "অনির্ধারিত" }}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = SomitiGreenPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    StatusPill(
                                        text = BengaliFormatters.memberStatusLabel(m.policyStatus.ifBlank { m.status }),
                                        statusKey = m.policyStatus.ifBlank { m.status }
                                    )
                                }
                                HorizontalDivider()
                                Text("সদস্য আইডি: ${m.memberCode} • যোগদান: ${m.joiningDate}")
                                if (m.policyStartDate.isNotBlank() || m.policyEndDate.isNotBlank()) {
                                    Text("মেয়াদ: ${m.policyStartDate.ifBlank { m.joiningDate }} থেকে ${m.policyEndDate.ifBlank { "চলমান" }}")
                                }
                                Text("মোট সঞ্চয়: ${BengaliFormatters.formatTaka(m.totalSavings, cur)} • গৃহীত ঋণ: ${BengaliFormatters.formatTaka(loanTaken, cur)}")
                                Text("পরিশোধিত ঋণ: ${BengaliFormatters.formatTaka(loanRepaid, cur)} • বকেয়া: ${BengaliFormatters.formatTaka(outstanding, cur)}")
                                Text("নিবন্ধিত নমিনি: ${BengaliFormatters.formatCount(mNominees.size)}/২ জন")

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            ReportExporter.exportPolicyStatementPdfAndShare(
                                                context = context,
                                                settings = settings,
                                                member = m,
                                                loans = mLoans,
                                                nominees = mNominees,
                                                receipts = mReceipts
                                            ).fold(
                                                onSuccess = { onExportFeedback("পলিসি স্টেটমেন্ট PDF প্রস্তুত!") },
                                                onFailure = { onExportFeedback(it.localizedMessage ?: "PDF তৈরি ব্যর্থ।") }
                                            )
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("PDF স্টেটমেন্ট")
                                    }
                                    if (isAdmin) {
                                        OutlinedButton(
                                            onClick = { editingPolicyMember = m },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("পলিসি সেট")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val memberNominees = remember(nominees, activeMember) {
                if (activeMember == null) emptyList() else nominees.filter { it.memberId == activeMember.id }
            }
            val totalShare = memberNominees.sumOf { it.sharePercentage }

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isAdmin && selectableMembers.isNotEmpty()) {
                    item {
                        var expanded by remember { mutableStateOf(false) }
                        Box {
                            OutlinedTextField(
                                value = activeMember?.let { "${it.name} (${it.memberCode})" }.orEmpty(),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("সদস্য নির্বাচন করুন") },
                                trailingIcon = {
                                    IconButton(onClick = { expanded = true }) {
                                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = "তালিকা")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                selectableMembers.forEach { m ->
                                    DropdownMenuItem(
                                        text = { Text("${m.name} (${m.memberCode})") },
                                        onClick = {
                                            selectedMemberId = m.id
                                            expanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (activeMember != null) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "নমিনি সংখ্যা: ${BengaliFormatters.formatCount(memberNominees.size)}/২ জন",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "মোট প্রাপ্য অংশ: ${BengaliFormatters.toBengaliDigits(totalShare.toInt().toString())}% (২ জন হলে মোট ১০০% বাধ্যতামূলক)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (memberNominees.size == 2 && kotlin.math.abs(totalShare - 100.0) > 0.01) SomitiRedError else SomitiGreenPrimary
                                        )
                                    }
                                    Button(
                                        onClick = { editingNominee = activeMember to null },
                                        enabled = !isBusy && memberNominees.size < 2,
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("add_nominee_btn")
                                    ) {
                                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("নমিনি যোগ")
                                    }
                                }
                            }
                        }
                    }

                    if (memberNominees.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.FamilyRestroom,
                                title = "কোনো নমিনি যুক্ত করা হয়নি",
                                subtitle = "সর্বোচ্চ ২ জন নমিনি যোগ করতে পারবেন। উপরের 'নমিনি যোগ' বাটনে ট্যাপ করুন।"
                            )
                        }
                    } else {
                        items(memberNominees, key = { it.nomineeCode.ifBlank { it.id } }) { nom ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            MemberAvatarImage(name = nom.fullName, photoUrl = nom.photoDataUri, size = 48.dp)
                                            Column {
                                                Text(nom.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                Text("সম্পর্ক: ${nom.relation} • অংশ: ${nom.sharePercentage.toInt()}%", style = MaterialTheme.typography.labelMedium, color = SomitiGreenPrimary)
                                            }
                                        }
                                        Row {
                                            IconButton(onClick = { editingNominee = activeMember to nom }) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "সম্পাদনা", tint = SomitiGreenPrimary)
                                            }
                                            IconButton(onClick = { deletingNominee = nom }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "মুছুন", tint = SomitiRedError)
                                            }
                                        }
                                    }
                                    Text("মোবাইল: ${nom.phone} • ঠিকানা: ${nom.address}", style = MaterialTheme.typography.bodySmall)
                                    if (nom.nidNumber.isNotBlank()) {
                                        Text("এনআইডি (NID): ${nom.nidNumber}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingPolicyMember?.let { m ->
        var pNo by remember(m) { mutableStateOf(m.policyNumber) }
        var sDate by remember(m) { mutableStateOf(m.policyStartDate.ifBlank { m.joiningDate }) }
        var eDate by remember(m) { mutableStateOf(m.policyEndDate) }
        var pStatus by remember(m) { mutableStateOf(m.policyStatus.ifBlank { "ACTIVE" }) }

        AlertDialog(
            onDismissRequest = { editingPolicyMember = null },
            title = { Text("পলিসি নম্বর ও তারিখ নির্ধারণ", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = pNo, onValueChange = { pNo = it }, label = { Text("Policy Number (খালি রাখলে অটো)") })
                    OutlinedTextField(value = sDate, onValueChange = { sDate = it }, label = { Text("শুরুর তারিখ (YYYY-MM-DD)") })
                    OutlinedTextField(value = eDate, onValueChange = { eDate = it }, label = { Text("মেয়াদ শেষ তারিখ (ঐচ্ছিক)") })
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ACTIVE" to "সক্রিয়", "PENDING" to "অপেক্ষমাণ", "INACTIVE" to "নিষ্ক্রিয়").forEach { (k, l) ->
                            FilterChip(selected = pStatus == k, onClick = { pStatus = k }, label = { Text(l) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAssignPolicy(m, pNo, sDate, eDate, pStatus)
                    editingPolicyMember = null
                }) { Text("সংরক্ষণ") }
            },
            dismissButton = { TextButton(onClick = { editingPolicyMember = null }) { Text("বাতিল") } }
        )
    }

    editingNominee?.let { (m, existing) ->
        var fullName by remember(existing) { mutableStateOf(existing?.fullName.orEmpty()) }
        var relation by remember(existing) { mutableStateOf(existing?.relation.orEmpty()) }
        var phone by remember(existing) { mutableStateOf(existing?.phone.orEmpty()) }
        var address by remember(existing) { mutableStateOf(existing?.address.orEmpty()) }
        var nid by remember(existing) { mutableStateOf(existing?.nidNumber.orEmpty()) }
        var shareStr by remember(existing) { mutableStateOf(existing?.sharePercentage?.toInt()?.toString() ?: "100") }
        var pickedUri by remember(existing) { mutableStateOf<Uri?>(null) }

        val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) pickedUri = uri
        }

        AlertDialog(
            onDismissRequest = { editingNominee = null },
            title = { Text(if (existing == null) "নতুন নমিনি যোগ করুন" else "নমিনি সম্পাদনা", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("নমিনির পূর্ণ নাম *") })
                    OutlinedTextField(value = relation, onValueChange = { relation = it }, label = { Text("সম্পর্ক (যেমন: স্ত্রী, পুত্র, পিতা) *") })
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("মোবাইল নম্বর *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("ঠিকানা *") })
                    OutlinedTextField(value = nid, onValueChange = { nid = it }, label = { Text("এনআইডি নম্বর (ঐচ্ছিক)") })
                    OutlinedTextField(
                        value = shareStr,
                        onValueChange = { shareStr = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("প্রাপ্য অংশ (%) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedButton(
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (pickedUri != null) "নতুন ছবি নির্বাচিত হয়েছে" else "নমিনির ছবি নির্বাচন (ঐচ্ছিক)")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val pct = shareStr.toDoubleOrNull() ?: 0.0
                        onUpsertNominee(
                            m,
                            existing,
                            fullName,
                            relation,
                            phone,
                            address,
                            nid,
                            pct,
                            pickedUri,
                            existing?.photoDataUri.orEmpty()
                        )
                        editingNominee = null
                    },
                    enabled = fullName.trim().length >= 2 && relation.trim().length >= 2 && phone.trim().length >= 6 && address.trim().length >= 2
                ) { Text("সংরক্ষণ") }
            },
            dismissButton = { TextButton(onClick = { editingNominee = null }) { Text("বাতিল") } }
        )
    }

    deletingNominee?.let { target ->
        ConfirmationDialog(
            title = "নমিনি মুছে ফেলবেন?",
            message = "আপনি কি নিশ্চিত যে ${target.fullName} কে নমিনি তালিকা থেকে মুছে ফেলতে চান?",
            confirmLabel = "মুছে ফেলুন",
            isDestructive = true,
            onConfirm = {
                onDeleteNominee(target)
                deletingNominee = null
            },
            onDismiss = { deletingNominee = null }
        )
    }
}
