package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.Member
import com.example.data.SmsRecipientDraft
import com.example.sms.SmsSegmentCalculator
import com.example.ui.components.FullPersonNameText
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters

@Composable
fun SmsMemberPickerDialog(
    members: List<Member>,
    initialSelectedPhones: Set<String>,
    onConfirm: (List<SmsRecipientDraft>) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var activeOnly by remember { mutableStateOf(true) }
    var selectedPhones by remember { mutableStateOf(initialSelectedPhones) }

    val filteredMembers = remember(members, searchQuery, activeOnly) {
        val q = searchQuery.trim().lowercase()
        members.filter { m ->
            val statusOk = !activeOnly || m.status == "ACTIVE"
            val queryOk = q.isEmpty() ||
                m.name.lowercase().contains(q) ||
                m.phone.lowercase().contains(q) ||
                m.memberCode.lowercase().contains(q)
            statusOk && queryOk
        }.sortedBy { it.name }
    }

    val validFilteredMembers = remember(filteredMembers) {
        filteredMembers.filter { SmsSegmentCalculator.isValidPhoneNumber(it.phone) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "সমিতির সদস্য নির্বাচন করুন",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "নির্বাচিত: ${BengaliFormatters.formatCount(selectedPhones.size)} জন • বৈধ নম্বর: ${BengaliFormatters.formatCount(validFilteredMembers.size)} জন",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SomitiSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "নাম, আইডি বা ফোন নম্বর খুঁজুন...",
                    tag = "sms_member_search_input"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = activeOnly,
                        onClick = { activeOnly = true },
                        label = { Text("সক্রিয় সদস্য") }
                    )
                    FilterChip(
                        selected = !activeOnly,
                        onClick = { activeOnly = false },
                        label = { Text("সব সদস্য") }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            val allPhones = validFilteredMembers
                                .map { SmsSegmentCalculator.normalizePhoneNumber(it.phone) }
                                .toSet()
                            selectedPhones = selectedPhones + allPhones
                        },
                        enabled = validFilteredMembers.isNotEmpty(),
                        modifier = Modifier.testTag("sms_picker_select_all_btn")
                    ) {
                        Text("সবাইকে নির্বাচন (${BengaliFormatters.formatCount(validFilteredMembers.size)})")
                    }
                    TextButton(
                        onClick = { selectedPhones = emptySet() },
                        enabled = selectedPhones.isNotEmpty()
                    ) {
                        Text("সব মুছুন")
                    }
                }

                HorizontalDivider()

                if (filteredMembers.isEmpty()) {
                    Text(
                        text = "কোনো সদস্য পাওয়া যায়নি।",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredMembers, key = { it.id.ifBlank { it.memberCode + it.phone } }) { member ->
                            val normalizedPhone = SmsSegmentCalculator.normalizePhoneNumber(member.phone)
                            val hasValidPhone = SmsSegmentCalculator.isValidPhoneNumber(normalizedPhone)
                            val isSelected = hasValidPhone && normalizedPhone in selectedPhones

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = hasValidPhone) {
                                        selectedPhones = if (isSelected) {
                                            selectedPhones - normalizedPhone
                                        } else {
                                            selectedPhones + normalizedPhone
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Checkbox(
                                        checked = isSelected,
                                        enabled = hasValidPhone,
                                        onCheckedChange = { checked ->
                                            if (hasValidPhone) {
                                                selectedPhones = if (checked) {
                                                    selectedPhones + normalizedPhone
                                                } else {
                                                    selectedPhones - normalizedPhone
                                                }
                                            }
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        FullPersonNameText(
                                            name = member.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (hasValidPhone) {
                                                "${member.memberCode} • ${member.phone}"
                                            } else {
                                                "${member.memberCode} • সঠিক মোবাইল নম্বর নেই"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (hasValidPhone) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                SomitiRedError
                                            },
                                            softWrap = true
                                        )
                                    }
                                    StatusPill(
                                        text = BengaliFormatters.memberStatusLabel(member.status),
                                        statusKey = member.status
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val drafts = members
                        .filter { member ->
                            val norm = SmsSegmentCalculator.normalizePhoneNumber(member.phone)
                            norm.isNotEmpty() && norm in selectedPhones
                        }
                        .map { member ->
                            SmsRecipientDraft(
                                recipientMemberId = member.id,
                                recipientMemberCode = member.memberCode,
                                recipientName = member.name,
                                phoneNumber = SmsSegmentCalculator.normalizePhoneNumber(member.phone)
                            )
                        }
                        .distinctBy { it.phoneNumber }
                    onConfirm(drafts)
                },
                modifier = Modifier.testTag("sms_picker_confirm_btn")
            ) {
                Text("যোগ করুন (${BengaliFormatters.formatCount(selectedPhones.size)})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল")
            }
        }
    )
}
