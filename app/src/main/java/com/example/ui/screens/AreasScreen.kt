package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AreaRecord
import com.example.data.Member
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MemberAvatarImage
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters

@Composable
fun AreasScreen(
    areas: List<AreaRecord>,
    members: List<Member>,
    currencySymbol: String,
    pendingEntityIds: Set<String> = emptySet(),
    onUpsertArea: (AreaRecord) -> Unit,
    onDeleteArea: (AreaRecord) -> Unit,
    onAssignMemberToArea: (Member, AreaRecord?) -> Unit,
    onOpenMemberDetail: (Member) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var editingArea by remember { mutableStateOf<AreaRecord?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var deletingArea by remember { mutableStateOf<AreaRecord?>(null) }
    var viewingArea by remember { mutableStateOf<AreaRecord?>(null) }
    var assignPickerArea by remember { mutableStateOf<AreaRecord?>(null) }

    val regularMembers = remember(members) {
        members.filter { !it.role.equals("SUPER_ADMIN", ignoreCase = true) }
    }

    val filteredAreas = remember(areas, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) areas
        else areas.filter {
            it.name.lowercase().contains(q) ||
                it.areaCode.lowercase().contains(q) ||
                it.upazilaOrZone.lowercase().contains(q) ||
                it.collectorName.lowercase().contains(q)
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("fab_add_area")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "নতুন এলাকা যোগ করুন")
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
                        text = "এলাকা ব্যবস্থাপনা (${BengaliFormatters.formatCount(filteredAreas.size)}টি)",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    SomitiSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "এলাকার নাম, জোন, কোড বা সংগ্রহকারী দিয়ে খুঁজুন...",
                        tag = "area_search_input"
                    )
                }
            }

            if (filteredAreas.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.LocationOn,
                        title = "কোনো এলাকা যোগ করা হয়নি",
                        subtitle = "সদস্যদের এলাকা/শাখা অনুযায়ী সাজাতে '+' বাটনে ট্যাপ করে এলাকা যোগ করুন।"
                    )
                }
            } else {
                items(filteredAreas, key = { it.id }) { area ->
                    val areaMembers = regularMembers.filter { it.areaId == area.id }
                    val areaTotalSavings = areaMembers.sumOf { it.totalSavings }
                    val isPendingSync = area.id in pendingEntityIds

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewingArea = area }
                            .testTag("area_card_${area.id}"),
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column {
                                        Text(area.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = buildString {
                                                append(area.areaCode)
                                                if (area.upazilaOrZone.isNotBlank()) append(" • ${area.upazilaOrZone}")
                                                if (area.collectorName.isNotBlank()) append(" • দায়িত্বে: ${area.collectorName}")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                StatusPill(
                                    text = if (area.active) "সক্রিয়" else "নিষ্ক্রিয়",
                                    statusKey = if (area.active) "ACTIVE" else "INACTIVE"
                                )
                            }

                            if (isPendingSync) {
                                Text(
                                    text = "অফলাইন সিঙ্ক অপেক্ষমাণ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "সদস্য: ${BengaliFormatters.formatCount(areaMembers.size)} জন • মোট সঞ্চয়: ${BengaliFormatters.formatTaka(areaTotalSavings, currencySymbol)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SomitiGreenPrimary
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(onClick = { viewingArea = area }) {
                                        Text("সদস্য তালিকা")
                                    }
                                    TextButton(onClick = { assignPickerArea = area }) {
                                        Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("সদস্য যুক্ত")
                                    }
                                }
                                Row {
                                    IconButton(onClick = { editingArea = area }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "সম্পাদনা", tint = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick = { deletingArea = area }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "মুছুন", tint = SomitiRedError)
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

    if (showCreateDialog) {
        AreaFormDialog(
            initial = null,
            onDismiss = { showCreateDialog = false },
            onSave = {
                onUpsertArea(it)
                showCreateDialog = false
            }
        )
    }

    editingArea?.let { area ->
        AreaFormDialog(
            initial = area,
            onDismiss = { editingArea = null },
            onSave = {
                onUpsertArea(it)
                editingArea = null
            }
        )
    }

    viewingArea?.let { area ->
        val areaMembers = regularMembers.filter { it.areaId == area.id }
        AlertDialog(
            onDismissRequest = { viewingArea = null },
            title = { Text("${area.name} — সদস্য তালিকা (${BengaliFormatters.formatCount(areaMembers.size)} জন)", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (areaMembers.isEmpty()) {
                        Text("এই এলাকায় এখনো কোনো সদস্য নির্ধারিত নেই।", style = MaterialTheme.typography.bodySmall)
                    } else {
                        areaMembers.forEach { m ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewingArea = null
                                        onOpenMemberDetail(m)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        MemberAvatarImage(name = m.name, photoUrl = m.photoUrl, size = 36.dp)
                                        Column {
                                            Text(m.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                            Text("${m.memberCode} • সঞ্চয়: ${BengaliFormatters.formatTaka(m.totalSavings, currencySymbol)}", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    TextButton(onClick = { onAssignMemberToArea(m, null) }) {
                                        Text("সরান", color = SomitiRedError)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    assignPickerArea = area
                    viewingArea = null
                }) {
                    Text("+ সদস্য যুক্ত করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewingArea = null }) { Text("বন্ধ") }
            }
        )
    }

    assignPickerArea?.let { area ->
        val candidates = regularMembers.filter { it.areaId != area.id }
        AlertDialog(
            onDismissRequest = { assignPickerArea = null },
            title = { Text("${area.name}-এ সদস্য যুক্ত করুন", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (candidates.isEmpty()) {
                        Text("সকল সদস্য ইতিমধ্যেই এই এলাকায় যুক্ত আছেন।", style = MaterialTheme.typography.bodySmall)
                    } else {
                        candidates.forEach { m ->
                            OutlinedButton(
                                onClick = {
                                    onAssignMemberToArea(m, area)
                                    assignPickerArea = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("${m.name} (${m.memberCode})${if (m.areaName.isNotBlank()) " • [${m.areaName}]" else ""}")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { assignPickerArea = null }) { Text("বন্ধ") }
            }
        )
    }

    deletingArea?.let { area ->
        ConfirmationDialog(
            title = "এলাকা মুছে ফেলবেন?",
            message = "${area.name} (${area.areaCode}) এলাকাটি মুছে ফেলতে চান?",
            confirmLabel = "মুছুন",
            isDestructive = true,
            onConfirm = {
                onDeleteArea(area)
                deletingArea = null
            },
            onDismiss = { deletingArea = null }
        )
    }
}

@Composable
private fun AreaFormDialog(
    initial: AreaRecord?,
    onDismiss: () -> Unit,
    onSave: (AreaRecord) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var zone by remember { mutableStateOf(initial?.upazilaOrZone ?: "") }
    var collector by remember { mutableStateOf(initial?.collectorName ?: "") }
    var description by remember { mutableStateOf(initial?.description ?: "") }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "নতুন এলাকা যোগ করুন" else "এলাকা সম্পাদনা", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("এলাকার নাম *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("area_name_input")
                )
                OutlinedTextField(
                    value = zone,
                    onValueChange = { zone = it },
                    label = { Text("উপজেলা / শাখা / জোন") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = collector,
                    onValueChange = { collector = it },
                    label = { Text("দায়িত্বপ্রাপ্ত সংগ্রহকারী / মাঠকর্মী") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("বিবরণ / নোট") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("সক্রিয় এলাকা")
                    Switch(checked = active, onCheckedChange = { active = it })
                }
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.trim().length < 2) {
                        error = "এলাকার নাম কমপক্ষে ২ অক্ষরের লিখুন।"
                    } else {
                        onSave(
                            (initial ?: AreaRecord()).copy(
                                name = name.trim(),
                                upazilaOrZone = zone.trim(),
                                collectorName = collector.trim(),
                                description = description.trim(),
                                active = active
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("area_save_btn")
            ) {
                Text("সংরক্ষণ করুন")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}
