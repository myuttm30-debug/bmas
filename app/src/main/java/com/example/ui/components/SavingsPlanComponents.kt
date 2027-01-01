package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AreaRecord
import com.example.data.Member
import com.example.data.SavingsPlanAudienceHelper
import com.example.data.SavingsProfitPlan
import com.example.ui.theme.SomitiBlueBright
import com.example.ui.theme.SomitiBlueContainer
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiOnBlueContainer
import com.example.ui.theme.SomitiSkyBlue
import com.example.ui.theme.SomitiSkyContainer
import com.example.util.BengaliFormatters
import com.example.util.SavingsProfitCalculator
import com.example.util.SavingsProfitPlanSummary

@Composable
fun DpsSummaryTable(
    plan: SavingsProfitPlan,
    tiers: List<SavingsProfitPlanSummary>,
    currencySymbol: String,
    societyNameBn: String,
    modifier: Modifier = Modifier
) {
    val totalMonths = remember(plan.totalMonths, plan.durationValue, plan.durationUnit) {
        plan.totalMonths.takeIf { it > 0 }
            ?: if (plan.durationUnit.equals("YEARS", ignoreCase = true)) plan.durationValue * 12 else plan.durationValue
    }
    val durationLabel = remember(plan.durationValue, plan.durationUnit) {
        SavingsProfitCalculator.formatPlanDurationBn(plan.durationValue, plan.durationUnit)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dps_summary_table_${plan.planCode.ifBlank { plan.id }}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = 0.28f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Branded Somiti Table Banner (Strictly Bondhu Mohol Astha Somiti Blue Identity)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(SomitiBlueDeep, SomitiBluePrimary)))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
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
                            imageVector = Icons.Rounded.TableChart,
                            contentDescription = "সঞ্চয় ও মুনাফার তুলনামূলক সারণি",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "সমিতি সঞ্চয় ও মুনাফার সারণি (${societyNameBn.ifBlank { "বন্ধু মহল আস্থা সমিতি" }})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = durationLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Horizontally Scrollable DPS Schedule Grid
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                // Column Header Strip
                Row(
                    modifier = Modifier
                        .background(SomitiBlueContainer.copy(alpha = 0.72f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DpsTableHeaderCell("লাভের হার", 78.dp, TextAlign.Start)
                    DpsTableHeaderCell("মাসিক জমা", 92.dp, TextAlign.End)
                    DpsTableHeaderCell("মোট মাস", 72.dp, TextAlign.Center)
                    DpsTableHeaderCell("মোট আসল", 104.dp, TextAlign.End)
                    DpsTableHeaderCell("মোট লাভ", 98.dp, TextAlign.End)
                    DpsTableHeaderCell("মেয়াদান্তে প্রদেয়", 118.dp, TextAlign.End)
                }

                tiers.forEachIndexed { idx, tier ->
                    if (idx > 0) {
                        HorizontalDivider(color = SomitiBluePrimary.copy(alpha = 0.14f))
                    }
                    val rowBg = when {
                        idx == 0 -> SomitiSkyContainer.copy(alpha = 0.35f)
                        idx % 2 == 1 -> Color.Transparent
                        else -> SomitiBlueContainer.copy(alpha = 0.18f)
                    }
                    Row(
                        modifier = Modifier
                            .background(rowBg)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.width(78.dp)) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (idx == 0) SomitiBluePrimary else SomitiBlueContainer
                            ) {
                                Text(
                                    text = SavingsProfitCalculator.formatPercentBn(tier.ratePercent),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (idx == 0) Color.White else SomitiBlueDeep,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        DpsTableValueCell(
                            text = BengaliFormatters.formatTaka(plan.monthlySavings, currencySymbol),
                            width = 92.dp,
                            align = TextAlign.End,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        DpsTableValueCell(
                            text = "${BengaliFormatters.formatCount(totalMonths)}টি",
                            width = 72.dp,
                            align = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        DpsTableValueCell(
                            text = BengaliFormatters.formatTaka(plan.totalPrincipal, currencySymbol),
                            width = 104.dp,
                            align = TextAlign.End,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        DpsTableValueCell(
                            text = BengaliFormatters.formatTaka(tier.profitAmount, currencySymbol),
                            width = 98.dp,
                            align = TextAlign.End,
                            color = SomitiSkyBlue,
                            bold = true
                        )
                        DpsTableValueCell(
                            text = BengaliFormatters.formatTaka(tier.totalMaturityAmount, currencySymbol),
                            width = 118.dp,
                            align = TextAlign.End,
                            color = SomitiBlueDeep,
                            bold = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DpsTableHeaderCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    align: TextAlign
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.ExtraBold,
        color = SomitiOnBlueContainer,
        textAlign = align,
        maxLines = 1,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 4.dp)
    )
}

@Composable
private fun DpsTableValueCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    align: TextAlign,
    color: Color,
    bold: Boolean = false
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold,
        color = color,
        textAlign = align,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 4.dp)
    )
}

@Composable
fun PlanAudienceBadge(
    plan: SavingsProfitPlan,
    modifier: Modifier = Modifier
) {
    val label = remember(plan) { SavingsPlanAudienceHelper.audienceSummaryBn(plan) }
    val normalized = remember(plan.audienceType) { SavingsPlanAudienceHelper.normalizeAudienceType(plan.audienceType) }
    val icon = when (normalized) {
        "SINGLE_MEMBER" -> Icons.Rounded.Person
        "SELECTED_MEMBERS" -> Icons.Rounded.Group
        "GROUP" -> Icons.Rounded.LocationOn
        else -> Icons.Rounded.Groups
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = SomitiSkyContainer.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, SomitiBlueBright.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "লক্ষ্য দর্শক",
                tint = SomitiBluePrimary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "প্রাপক: $label",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = SomitiBlueDeep,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SavingsPlanAudienceSelector(
    audienceType: String,
    selectedMemberIds: List<String>,
    selectedGroupId: String,
    selectedGroupName: String,
    members: List<Member>,
    areas: List<AreaRecord>,
    onAudienceTypeChange: (String) -> Unit,
    onSelectedMemberIdsChange: (List<String>) -> Unit,
    onGroupChange: (groupId: String, groupName: String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val nonAdminMembers = remember(members) {
        members.filter { !it.role.equals("SUPER_ADMIN", ignoreCase = true) }
            .sortedBy { it.name.lowercase() }
    }
    val filteredMembers = remember(nonAdminMembers, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) nonAdminMembers
        else nonAdminMembers.filter { m ->
            m.name.contains(q, ignoreCase = true) ||
                m.memberCode.contains(q, ignoreCase = true) ||
                m.email.contains(q, ignoreCase = true) ||
                m.phone.contains(q, ignoreCase = true)
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = SomitiBluePrimary,
        focusedLabelColor = SomitiBluePrimary,
        cursorColor = SomitiBluePrimary
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "প্রাপক / প্রকাশের লক্ষ্য নির্ধারণ *",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = SomitiBlueDeep
        )

        val options = listOf(
            "ALL" to "সকল সদস্য",
            "SELECTED_MEMBERS" to "নির্দিষ্ট একাধিক সদস্য",
            "SINGLE_MEMBER" to "নির্দিষ্ট একজন সদস্য",
            "GROUP" to "নির্দিষ্ট গ্রুপ / এলাকা"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { (key, label) ->
                val selected = audienceType == key
                FilterChip(
                    selected = selected,
                    onClick = { onAudienceTypeChange(key) },
                    label = { Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SomitiBluePrimary,
                        selectedLabelColor = Color.White
                    ),
                    modifier = Modifier.testTag("plan_audience_${key.lowercase()}")
                )
            }
        }

        when (audienceType) {
            "ALL" -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SomitiBlueContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "প্রকাশ করলে সমিতির সকল নিবন্ধিত সদস্য এই পরিকল্পনা দেখতে এবং নোটিফিকেশন পাবেন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = SomitiOnBlueContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            "SELECTED_MEMBERS", "SINGLE_MEMBER" -> {
                val isSingle = audienceType == "SINGLE_MEMBER"
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("নাম, সদস্য আইডি বা Gmail দিয়ে খুঁজুন") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("plan_audience_member_search")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isSingle) {
                            if (selectedMemberIds.isEmpty()) "১ জন সদস্য নির্বাচন করুন" else "১ জন সদস্য নির্বাচিত"
                        } else {
                            "নির্বাচিত: ${BengaliFormatters.formatCount(selectedMemberIds.size)} জন"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = SomitiBlueDeep
                    )
                    if (!isSingle && nonAdminMembers.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    onSelectedMemberIdsChange(filteredMembers.map { it.id }.distinct())
                                }
                            ) {
                                Text("সব নির্বাচন")
                            }
                            if (selectedMemberIds.isNotEmpty()) {
                                TextButton(onClick = { onSelectedMemberIdsChange(emptyList()) }) {
                                    Text("মুছুন")
                                }
                            }
                        }
                    }
                }

                if (filteredMembers.isEmpty()) {
                    Text(
                        text = "কোনো সদস্য পাওয়া যায়নি।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 210.dp)
                    ) {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            filteredMembers.forEachIndexed { idx, m ->
                                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                val checked = m.id in selectedMemberIds
                                val onToggle = {
                                    if (isSingle) {
                                        onSelectedMemberIdsChange(listOf(m.id))
                                    } else {
                                        val next = if (checked) {
                                            selectedMemberIds - m.id
                                        } else {
                                            (selectedMemberIds + m.id).distinct()
                                        }
                                        onSelectedMemberIdsChange(next)
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onToggle() }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                        .testTag("plan_member_pick_${m.memberCode.ifBlank { m.id }}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isSingle) {
                                        RadioButton(
                                            selected = checked,
                                            onClick = onToggle,
                                            colors = RadioButtonDefaults.colors(selectedColor = SomitiBluePrimary)
                                        )
                                    } else {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { onToggle() },
                                            colors = CheckboxDefaults.colors(checkedColor = SomitiBluePrimary)
                                        )
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${m.name} (${m.memberCode})",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sub = buildString {
                                            if (m.areaName.isNotBlank()) append("এলাকা: ${m.areaName} • ")
                                            if (m.email.isNotBlank()) append(m.email) else append(m.phone)
                                        }
                                        if (sub.isNotBlank()) {
                                            Text(
                                                text = sub,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (checked) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = SomitiBluePrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "GROUP" -> {
                if (areas.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "কোনো গ্রুপ বা এলাকা পাওয়া যায়নি। প্রথমে 'এলাকা' মডিউল থেকে এলাকা তৈরি করুন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                    ) {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            areas.forEachIndexed { idx, area ->
                                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                val isSelected = selectedGroupId == area.id ||
                                    (selectedGroupId.isBlank() && selectedGroupName.equals(area.name, ignoreCase = true))
                                val areaCount = nonAdminMembers.count {
                                    it.areaId == area.id || it.areaName.equals(area.name, ignoreCase = true)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onGroupChange(area.id, area.name) }
                                        .padding(horizontal = 8.dp, vertical = 8.dp)
                                        .testTag("plan_group_pick_${area.id}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { onGroupChange(area.id, area.name) },
                                        colors = RadioButtonDefaults.colors(selectedColor = SomitiBluePrimary)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = area.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "সদস্য সংখ্যা: ${BengaliFormatters.formatCount(areaCount)} জন" +
                                                if (area.upazilaOrZone.isNotBlank()) " • ${area.upazilaOrZone}" else "",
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
}
