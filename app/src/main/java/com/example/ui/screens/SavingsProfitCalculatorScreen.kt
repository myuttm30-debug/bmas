package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AreaRecord
import com.example.data.Member
import com.example.data.SavingsProfitPlan
import com.example.data.SocietySettings
import com.example.ui.components.DpsSummaryTable
import com.example.ui.components.PlanAudienceBadge
import com.example.ui.components.SavingsPlanAudienceSelector
import com.example.ui.theme.SomitiBlueBright
import com.example.ui.theme.SomitiBlueContainer
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiOnBlueContainer
import com.example.ui.theme.SomitiSkyBlue
import com.example.ui.theme.SomitiSkyContainer
import com.example.util.BengaliFormatters
import com.example.util.PhoneAndInputValidator
import com.example.util.ReportExporter
import com.example.util.SavingsDurationUnit
import com.example.util.SavingsProfitCalculator
import com.example.util.SavingsProfitPlanSummary

private enum class AdminPlanFilter(val labelBn: String) {
    ALL("সবগুলো"),
    PUBLISHED("Published"),
    UNPUBLISHED("Unpublished")
}

@Composable
fun SavingsProfitCalculatorScreen(
    plans: List<SavingsProfitPlan>,
    settings: SocietySettings,
    isAdmin: Boolean,
    isBusy: Boolean,
    members: List<Member> = emptyList(),
    areas: List<AreaRecord> = emptyList(),
    initialOpenPlanId: String? = null,
    onConsumeInitialOpenPlan: () -> Unit = {},
    onUpsertPlan: (
        existingPlan: SavingsProfitPlan?,
        planName: String,
        monthlySavings: Double,
        durationValue: Int,
        durationUnit: String,
        profitRatePercent: Double,
        additionalRates: List<Double>,
        notes: String,
        publishImmediately: Boolean,
        audienceType: String,
        selectedMemberIds: List<String>,
        targetGroupId: String,
        targetGroupName: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onTogglePublish: (SavingsProfitPlan, Boolean) -> Unit = { _, _ -> },
    onDeletePlan: (SavingsProfitPlan) -> Unit = {},
    onFeedbackMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val currency = settings.currencySymbol.ifBlank { "৳" }

    var adminFilter by remember { mutableStateOf(AdminPlanFilter.ALL) }
    var editingPlan by remember { mutableStateOf<SavingsProfitPlan?>(null) }
    var showEditorDialog by remember { mutableStateOf(false) }
    var detailPlan by remember { mutableStateOf<SavingsProfitPlan?>(null) }
    var deletingPlan by remember { mutableStateOf<SavingsProfitPlan?>(null) }

    val visiblePlans = remember(plans, isAdmin, adminFilter) {
        if (!isAdmin) {
            plans.filter { it.published }
        } else {
            when (adminFilter) {
                AdminPlanFilter.ALL -> plans
                AdminPlanFilter.PUBLISHED -> plans.filter { it.published }
                AdminPlanFilter.UNPUBLISHED -> plans.filter { !it.published }
            }
        }
    }

    val publishedCount = remember(plans) { plans.count { it.published } }
    val unpublishedCount = remember(plans) { plans.count { !it.published } }

    LaunchedEffect(initialOpenPlanId, visiblePlans) {
        val targetId = initialOpenPlanId?.trim().orEmpty()
        if (targetId.isNotBlank()) {
            val matched = visiblePlans.firstOrNull { it.id == targetId || it.planCode == targetId }
            if (matched != null) {
                detailPlan = matched
                onConsumeInitialOpenPlan()
            } else if (visiblePlans.isNotEmpty()) {
                onConsumeInitialOpenPlan()
            }
        }
    }

    if (isAdmin && showEditorDialog) {
        SavingsPlanEditorDialog(
            existingPlan = editingPlan,
            currencySymbol = currency,
            isBusy = isBusy,
            members = members,
            areas = areas,
            onDismiss = {
                showEditorDialog = false
                editingPlan = null
            },
            onSubmit = { name, monthly, durVal, durUnit, rate, extraRates, notes, publishNow, audienceType, selectedIds, groupId, groupName ->
                onUpsertPlan(
                    editingPlan,
                    name,
                    monthly,
                    durVal,
                    durUnit,
                    rate,
                    extraRates,
                    notes,
                    publishNow,
                    audienceType,
                    selectedIds,
                    groupId,
                    groupName
                )
                showEditorDialog = false
                editingPlan = null
            }
        )
    }

    detailPlan?.let { selected ->
        SavingsPlanDetailDialog(
            plan = selected,
            currencySymbol = currency,
            societyNameBn = settings.societyNameBn,
            isAdmin = isAdmin,
            onDismiss = { detailPlan = null },
            onShareText = {
                val shareText = SavingsProfitCalculator.buildPublishedPlanShareText(
                    societyNameBn = settings.societyNameBn,
                    plan = selected,
                    currencySymbol = currency
                )
                ReportExporter.sharePlainText(
                    context = context,
                    title = "সঞ্চয় ও মুনাফার পরিকল্পনা",
                    text = shareText
                )
            },
            onExportPdf = {
                val res = ReportExporter.exportSavingsProfitPlanPdfAndShare(
                    context = context,
                    settings = settings,
                    plan = selected
                )
                res.onSuccess {
                    onFeedbackMessage("পরিকল্পনার PDF রিপোর্ট তৈরি হয়েছে!")
                }.onFailure { err ->
                    onFeedbackMessage(err.localizedMessage ?: "PDF তৈরি করা যায়নি।")
                }
            }
        )
    }

    if (isAdmin && deletingPlan != null) {
        val target = deletingPlan!!
        AlertDialog(
            onDismissRequest = { deletingPlan = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "পরিকল্পনা মুছুন",
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = "পরিকল্পনা মুছে ফেলবেন?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "\"${target.planName}\" পরিকল্পনাটি স্থায়ীভাবে মুছে ফেলা হবে। এতে সদস্যদের মূল সঞ্চয় বা ব্যালেন্সে কোনো প্রভাব পড়বে না।"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePlan(target)
                        deletingPlan = null
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_plan_button")
                ) {
                    Text("মুছে ফেলুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPlan = null }) {
                    Text("বাতিল")
                }
            }
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 1080.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Blue Theme Hero Header
            SavingsPlansHeaderCard(
                isAdmin = isAdmin,
                totalPlans = plans.size,
                publishedCount = publishedCount,
                unpublishedCount = unpublishedCount,
                onCreateNewPlan = {
                    editingPlan = null
                    showEditorDialog = true
                }
            )

            // 2. Role-specific Notice / Admin Filter Strip
            if (isAdmin) {
                AdminPlansFilterRow(
                    selectedFilter = adminFilter,
                    totalCount = plans.size,
                    publishedCount = publishedCount,
                    unpublishedCount = unpublishedCount,
                    onSelectFilter = { adminFilter = it }
                )
            } else {
                MemberReadOnlyNoticeCard()
            }

            // 3. Plan Cards List or Empty State
            if (visiblePlans.isEmpty()) {
                SavingsPlansEmptyCard(
                    isAdmin = isAdmin,
                    activeFilter = adminFilter,
                    onCreateNewPlan = {
                        editingPlan = null
                        showEditorDialog = true
                    }
                )
            } else {
                visiblePlans.forEach { plan ->
                    SavingsPlanCard(
                        plan = plan,
                        currencySymbol = currency,
                        societyNameBn = settings.societyNameBn,
                        isAdmin = isAdmin,
                        isBusy = isBusy,
                        onOpenDetail = { detailPlan = plan },
                        onTogglePublish = { onTogglePublish(plan, !plan.published) },
                        onEdit = {
                            editingPlan = plan
                            showEditorDialog = true
                        },
                        onDelete = { deletingPlan = plan }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SavingsPlansHeaderCard(
    isAdmin: Boolean,
    totalPlans: Int,
    publishedCount: Int,
    unpublishedCount: Int,
    onCreateNewPlan: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(SomitiBlueDeep, SomitiBluePrimary, SomitiSkyBlue)
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Calculate,
                                contentDescription = "সঞ্চয় ও মুনাফার পরিকল্পনা",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "সঞ্চয় ও মুনাফার পরিকল্পনা",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = if (isAdmin) {
                                    "শুধুমাত্র এডমিন সঞ্চয় পরিকল্পনা তৈরি, সম্পাদনা ও প্রকাশ করতে পারবেন"
                                } else {
                                    "অ্যাডমিন কর্তৃক প্রকাশিত সঞ্চয় ও মুনাফার পরিকল্পনাসমূহ"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isAdmin) {
                        HeaderPillBadge("মোট: ${BengaliFormatters.formatCount(totalPlans)}টি")
                        HeaderPillBadge("Published: ${BengaliFormatters.formatCount(publishedCount)}টি")
                        HeaderPillBadge("Unpublished: ${BengaliFormatters.formatCount(unpublishedCount)}টি")
                    } else {
                        HeaderPillBadge("প্রকাশিত পরিকল্পনা: ${BengaliFormatters.formatCount(publishedCount)}টি")
                        HeaderPillBadge("শুধুমাত্র দেখার জন্য")
                    }
                }

                if (isAdmin) {
                    Button(
                        onClick = onCreateNewPlan,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = SomitiBlueDeep
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("create_savings_plan_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "নতুন পরিকল্পনা",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "নতুন সঞ্চয় ও মুনাফার পরিকল্পনা তৈরি করুন",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderPillBadge(label: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun AdminPlansFilterRow(
    selectedFilter: AdminPlanFilter,
    totalCount: Int,
    publishedCount: Int,
    unpublishedCount: Int,
    onSelectFilter: (AdminPlanFilter) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AdminPlanFilter.entries.forEach { filter ->
            val count = when (filter) {
                AdminPlanFilter.ALL -> totalCount
                AdminPlanFilter.PUBLISHED -> publishedCount
                AdminPlanFilter.UNPUBLISHED -> unpublishedCount
            }
            val selected = selectedFilter == filter
            FilterChip(
                selected = selected,
                onClick = { onSelectFilter(filter) },
                label = {
                    Text(
                        text = "${filter.labelBn} (${BengaliFormatters.formatCount(count)})",
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = SomitiBluePrimary,
                    selectedLabelColor = Color.White,
                    containerColor = SomitiBlueContainer.copy(alpha = 0.55f),
                    labelColor = SomitiOnBlueContainer
                ),
                modifier = Modifier.testTag("admin_plan_filter_${filter.name.lowercase()}")
            )
        }
    }
}

@Composable
private fun MemberReadOnlyNoticeCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SomitiSkyContainer.copy(alpha = 0.65f)),
        border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = "তথ্য নির্দেশনা",
                tint = SomitiBluePrimary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = "নিচের পরিকল্পনাগুলো সমিতির এডমিন কর্তৃক তৈরি ও প্রকাশিত। এটি শুধুমাত্র তথ্য দেখার জন্য—আপনার ব্যক্তিগত সঞ্চয় বা ঋণের ব্যালেন্সে কোনো পরিবর্তন করবে না।",
                style = MaterialTheme.typography.bodySmall,
                color = SomitiOnBlueContainer
            )
        }
    }
}

@Composable
private fun SavingsPlansEmptyCard(
    isAdmin: Boolean,
    activeFilter: AdminPlanFilter,
    onCreateNewPlan: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("savings_plans_empty_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = 0.2f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SomitiBlueContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Savings,
                    contentDescription = "কোনো পরিকল্পনা নেই",
                    tint = SomitiBluePrimary,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = when {
                    !isAdmin -> "এখনো কোনো সঞ্চয় পরিকল্পনা প্রকাশিত হয়নি"
                    activeFilter == AdminPlanFilter.PUBLISHED -> "কোনো Published পরিকল্পনা নেই"
                    activeFilter == AdminPlanFilter.UNPUBLISHED -> "কোনো Unpublished পরিকল্পনা নেই"
                    else -> "এখনো কোনো সঞ্চয় ও মুনাফার পরিকল্পনা তৈরি হয়নি"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = SomitiBlueDeep
            )
            Text(
                text = if (isAdmin) {
                    "উপরের \"নতুন সঞ্চয় ও মুনাফার পরিকল্পনা তৈরি করুন\" বাটনে ট্যাপ করে মাসিক সঞ্চয়, মেয়াদ ও লাভের হার সেট করে প্রকাশ করুন।"
                } else {
                    "অ্যাডমিন নতুন সঞ্চয় ও মুনাফার পরিকল্পনা তৈরি করে প্রকাশ করলে এখানে স্বয়ংক্রিয়ভাবে দেখা যাবে।"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (isAdmin && activeFilter == AdminPlanFilter.ALL) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onCreateNewPlan,
                    colors = ButtonDefaults.buttonColors(containerColor = SomitiBluePrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("প্রথম পরিকল্পনা তৈরি করুন", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SavingsPlanCard(
    plan: SavingsProfitPlan,
    currencySymbol: String,
    societyNameBn: String,
    isAdmin: Boolean,
    isBusy: Boolean,
    onOpenDetail: () -> Unit,
    onTogglePublish: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val tiers = remember(plan) { SavingsProfitCalculator.buildPlanRateTiers(plan) }
    val primaryTier = tiers.first()
    val durationText = remember(plan.durationValue, plan.durationUnit) {
        SavingsProfitCalculator.formatPlanDurationBn(plan.durationValue, plan.durationUnit)
    }
    val totalMonths = remember(plan.totalMonths, plan.durationValue, plan.durationUnit) {
        plan.totalMonths.takeIf { it > 0 }
            ?: if (plan.durationUnit.equals("YEARS", ignoreCase = true)) plan.durationValue * 12 else plan.durationValue
    }
    val cardTag = if (isAdmin) {
        "admin_savings_plan_card_${plan.planCode.ifBlank { plan.id }}"
    } else {
        "member_savings_plan_card_${plan.planCode.ifBlank { plan.id }}"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenDetail() }
            .testTag(cardTag),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.2.dp,
            color = if (plan.published) SomitiBluePrimary.copy(alpha = 0.34f) else MaterialTheme.colorScheme.outlineVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card Header: Title + Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = plan.planName.ifBlank { "সঞ্চয় পরিকল্পনা" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = SomitiBlueDeep,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (plan.planCode.isNotBlank()) {
                        Text(
                            text = "কোড: ${plan.planCode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (plan.published) SomitiBlueContainer else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (plan.published) SomitiBluePrimary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (plan.published) Icons.Rounded.CheckCircle else Icons.Rounded.VisibilityOff,
                            contentDescription = if (plan.published) "প্রকাশিত" else "অপ্রকাশিত",
                            tint = if (plan.published) SomitiBluePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (plan.published) "Published" else "Unpublished",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (plan.published) SomitiBlueDeep else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Key Summary Metrics Grid (Blue Tinted Cards)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PlanMetricTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.AccountBalanceWallet,
                    label = "মাসিক সঞ্চয়",
                    value = BengaliFormatters.formatTaka(plan.monthlySavings, currencySymbol)
                )
                PlanMetricTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Schedule,
                    label = "মেয়াদ (${BengaliFormatters.formatCount(totalMonths)} মাস)",
                    value = durationText
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PlanMetricTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Savings,
                    label = "মোট আসল টাকা",
                    value = BengaliFormatters.formatTaka(plan.totalPrincipal, currencySymbol)
                )
                PlanMetricTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.AutoMirrored.Rounded.TrendingUp,
                    label = "মূল লাভ (${SavingsProfitCalculator.formatPercentBn(primaryTier.ratePercent)})",
                    value = BengaliFormatters.formatTaka(primaryTier.profitAmount, currencySymbol)
                )
            }

            // Highlighted Maturity Banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = SomitiBlueContainer.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "আসলসহ সর্বমোট টাকা (${SavingsProfitCalculator.formatPercentBn(primaryTier.ratePercent)})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = SomitiOnBlueContainer
                        )
                        Text(
                            text = "আসল ${BengaliFormatters.formatTaka(plan.totalPrincipal, currencySymbol)} + লাভ ${BengaliFormatters.formatTaka(primaryTier.profitAmount, currencySymbol)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = BengaliFormatters.formatTaka(primaryTier.totalMaturityAmount, currencySymbol),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = SomitiBlueDeep
                    )
                }
            }

            if (isAdmin) {
                PlanAudienceBadge(plan = plan)
            }

            // DPS-Style Multi-Rate Schedule Comparison Table (Somiti Blue Identity)
            DpsSummaryTable(
                plan = plan,
                tiers = tiers,
                currencySymbol = currencySymbol,
                societyNameBn = societyNameBn
            )

            if (plan.notes.isNotBlank()) {
                Text(
                    text = "নোট: ${plan.notes}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            // Action Row: Member gets ONLY Read-Only "বিস্তারিত দেখুন"; Admin gets Publish/Edit/Delete too
            if (!isAdmin) {
                Button(
                    onClick = onOpenDetail,
                    colors = ButtonDefaults.buttonColors(containerColor = SomitiBluePrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("member_view_plan_detail_${plan.planCode.ifBlank { plan.id }}")
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = "বিস্তারিত দেখুন", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("বিস্তারিত দেখুন", fontWeight = FontWeight.Bold)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenDetail,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("view_plan_detail_${plan.planCode.ifBlank { plan.id }}")
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(17.dp), tint = SomitiBluePrimary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("বিস্তারিত", color = SomitiBluePrimary, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = onTogglePublish,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (plan.published) Color(0xFF475569) else SomitiBluePrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("toggle_publish_plan_${plan.planCode.ifBlank { plan.id }}")
                        ) {
                            Icon(
                                imageVector = if (plan.published) Icons.Rounded.VisibilityOff else Icons.Rounded.Publish,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (plan.published) "Unpublish" else "Publish",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onEdit,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SomitiBlueBright.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("edit_plan_${plan.planCode.ifBlank { plan.id }}")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "সম্পাদনা", modifier = Modifier.size(17.dp), tint = SomitiBlueDeep)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("সম্পাদনা", color = SomitiBlueDeep, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onDelete,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("delete_plan_${plan.planCode.ifBlank { plan.id }}")
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "মুছুন", modifier = Modifier.size(17.dp), tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("মুছুন", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanMetricTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    value: String
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = SomitiSkyContainer.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = 0.14f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = SomitiBluePrimary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = SomitiBlueDeep,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SavingsPlanDetailDialog(
    plan: SavingsProfitPlan,
    currencySymbol: String,
    societyNameBn: String,
    isAdmin: Boolean,
    onDismiss: () -> Unit,
    onShareText: () -> Unit,
    onExportPdf: () -> Unit
) {
    val tiers = remember(plan) { SavingsProfitCalculator.buildPlanRateTiers(plan) }
    val durationText = remember(plan.durationValue, plan.durationUnit) {
        SavingsProfitCalculator.formatPlanDurationBn(plan.durationValue, plan.durationUnit)
    }
    val totalMonths = remember(plan.totalMonths, plan.durationValue, plan.durationUnit) {
        plan.totalMonths.takeIf { it > 0 }
            ?: if (plan.durationUnit.equals("YEARS", ignoreCase = true)) plan.durationValue * 12 else plan.durationValue
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = plan.planName.ifBlank { "সঞ্চয় ও মুনাফার পরিকল্পনা" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = SomitiBlueDeep
                )
                Text(
                    text = if (isAdmin) {
                        "কোড: ${plan.planCode} • ${if (plan.published) "Published" else "Unpublished"}"
                    } else {
                        "অ্যাডমিন কর্তৃক প্রকাশিত অনুমোদিত পরিকল্পনা"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = SomitiBluePrimary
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
                if (isAdmin) {
                    PlanAudienceBadge(plan = plan)
                }

                DetailKeyValueRow("মাসিক সঞ্চয়ের পরিমাণ", BengaliFormatters.formatTaka(plan.monthlySavings, currencySymbol))
                DetailKeyValueRow("মেয়াদ", durationText)
                DetailKeyValueRow("মোট জমার মাস সংখ্যা", "${BengaliFormatters.formatCount(totalMonths)} মাস")
                DetailKeyValueRow("মোট আসল টাকা", BengaliFormatters.formatTaka(plan.totalPrincipal, currencySymbol))

                HorizontalDivider(color = SomitiBluePrimary.copy(alpha = 0.2f))

                DpsSummaryTable(
                    plan = plan,
                    tiers = tiers,
                    currencySymbol = currencySymbol,
                    societyNameBn = societyNameBn
                )

                Text(
                    text = "লাভ ও মেয়াদান্তে সর্বমোট হিসাব",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = SomitiBlueDeep
                )

                tiers.forEachIndexed { idx, tier ->
                    val rateStr = SavingsProfitCalculator.formatPercentBn(tier.ratePercent)
                    val tierTitle = if (idx == 0) "মূল লাভের হার ($rateStr)" else "অতিরিক্ত লাভের হার ($rateStr)"
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = if (idx == 0) SomitiBlueContainer.copy(alpha = 0.68f) else SomitiSkyContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = if (idx == 0) 0.35f else 0.18f))
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = tierTitle,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = SomitiBlueDeep
                            )
                            DetailKeyValueRow("মোট লাভের টাকা", BengaliFormatters.formatTaka(tier.profitAmount, currencySymbol))
                            DetailKeyValueRow("আসলসহ সর্বমোট টাকা", BengaliFormatters.formatTaka(tier.totalMaturityAmount, currencySymbol), highlight = true)
                        }
                    }
                }

                if (plan.notes.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Text(
                            text = "বিশেষ নোট: ${plan.notes}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onShareText,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("শেয়ার", maxLines = 1)
                    }
                    Button(
                        onClick = onExportPdf,
                        colors = ButtonDefaults.buttonColors(containerColor = SomitiBluePrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PDF", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("বন্ধ করুন", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun DetailKeyValueRow(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Text(
            text = value,
            style = if (highlight) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = if (highlight) SomitiBlueDeep else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SavingsPlanEditorDialog(
    existingPlan: SavingsProfitPlan?,
    currencySymbol: String,
    isBusy: Boolean,
    members: List<Member>,
    areas: List<AreaRecord>,
    onDismiss: () -> Unit,
    onSubmit: (
        planName: String,
        monthlySavings: Double,
        durationValue: Int,
        durationUnit: String,
        profitRatePercent: Double,
        additionalRates: List<Double>,
        notes: String,
        publishImmediately: Boolean,
        audienceType: String,
        selectedMemberIds: List<String>,
        targetGroupId: String,
        targetGroupName: String
    ) -> Unit
) {
    var planName by remember(existingPlan) {
        mutableStateOf(existingPlan?.planName.orEmpty())
    }
    var monthlyText by remember(existingPlan) {
        mutableStateOf(
            existingPlan?.monthlySavings?.takeIf { it > 0.0 }?.toLong()?.toString() ?: "1000"
        )
    }
    var durationValueText by remember(existingPlan) {
        mutableStateOf(existingPlan?.durationValue?.takeIf { it > 0 }?.toString() ?: "3")
    }
    var durationUnit by remember(existingPlan) {
        mutableStateOf(
            if (existingPlan?.durationUnit.equals("MONTHS", ignoreCase = true)) {
                SavingsDurationUnit.MONTHS
            } else {
                SavingsDurationUnit.YEARS
            }
        )
    }
    var primaryRateText by remember(existingPlan) {
        mutableStateOf(
            existingPlan?.profitRatePercent?.takeIf { it > 0.0 }?.let { raw ->
                if (raw % 1.0 == 0.0) raw.toLong().toString() else raw.toString()
            } ?: "10"
        )
    }
    var extraRates by remember(existingPlan) {
        mutableStateOf(existingPlan?.additionalRates.orEmpty())
    }
    var extraRateInput by remember { mutableStateOf("") }
    var notes by remember(existingPlan) { mutableStateOf(existingPlan?.notes.orEmpty()) }
    var publishImmediately by remember(existingPlan) {
        mutableStateOf(existingPlan?.published ?: true)
    }
    var audienceType by remember(existingPlan) {
        mutableStateOf(existingPlan?.audienceType?.takeIf { it.isNotBlank() } ?: "ALL")
    }
    var selectedMemberIds by remember(existingPlan) {
        mutableStateOf(existingPlan?.targetMemberIds.orEmpty())
    }
    var selectedGroupId by remember(existingPlan) {
        mutableStateOf(existingPlan?.targetGroupId.orEmpty())
    }
    var selectedGroupName by remember(existingPlan) {
        mutableStateOf(existingPlan?.targetGroupName.orEmpty())
    }
    var formError by remember { mutableStateOf<String?>(null) }

    val parsedMonthly = PhoneAndInputValidator.parseLocalizedDouble(monthlyText)?.takeIf { it > 0.0 }
    val parsedDuration = PhoneAndInputValidator.parseLocalizedInt(durationValueText)?.takeIf { it > 0 }
    val parsedPrimaryRate = SavingsProfitCalculator.validateCustomRatePercent(primaryRateText)

    val livePreview = remember(parsedMonthly, parsedDuration, durationUnit, parsedPrimaryRate, extraRates) {
        if (parsedMonthly != null && parsedDuration != null && parsedPrimaryRate != null) {
            val maxAllowed = if (durationUnit == SavingsDurationUnit.YEARS) 100 else 1200
            if (parsedDuration <= maxAllowed) {
                SavingsProfitCalculator.computePlanMetrics(
                    monthlySavings = parsedMonthly,
                    durationValue = parsedDuration,
                    durationUnit = durationUnit,
                    primaryRatePercent = parsedPrimaryRate,
                    additionalRates = extraRates
                )
            } else null
        } else null
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = SomitiBluePrimary,
        focusedLabelColor = SomitiBluePrimary,
        cursorColor = SomitiBluePrimary
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingPlan == null) {
                    "নতুন সঞ্চয় ও মুনাফার পরিকল্পনা"
                } else {
                    "পরিকল্পনা সম্পাদনা করুন"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = SomitiBlueDeep
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Plan Name
                OutlinedTextField(
                    value = planName,
                    onValueChange = { planName = it; formError = null },
                    label = { Text("পরিকল্পনার নাম *") },
                    placeholder = { Text("যেমন: ১,০০০ টাকা মাসিক ৩ বছর মেয়াদী পরিকল্পনা") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("plan_name_input")
                )

                // 2. Monthly Savings Amount + Presets
                OutlinedTextField(
                    value = monthlyText,
                    onValueChange = { monthlyText = it; formError = null },
                    label = { Text("মাসিক সঞ্চয়ের পরিমাণ ($currencySymbol) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("plan_monthly_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(500, 1000, 2000, 5000).forEach { preset ->
                        FilterChip(
                            selected = parsedMonthly == preset.toDouble(),
                            onClick = { monthlyText = preset.toString(); formError = null },
                            label = { Text("$currencySymbol${BengaliFormatters.formatCount(preset)}") }
                        )
                    }
                }

                // 3. Duration Unit + Value + Quick Presets
                Text(
                    text = "মেয়াদ নির্ধারণ (মাস / বছর) *",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = SomitiBlueDeep
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SavingsDurationUnit.entries.forEach { unit ->
                        val selected = durationUnit == unit
                        FilterChip(
                            selected = selected,
                            onClick = { durationUnit = unit; formError = null },
                            label = { Text(unit.labelBn, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SomitiBluePrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = durationValueText,
                    onValueChange = { durationValueText = it; formError = null },
                    label = { Text("মেয়াদের সংখ্যা (${durationUnit.labelBn}) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("plan_duration_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        6 to SavingsDurationUnit.MONTHS to "৬ মাস",
                        12 to SavingsDurationUnit.MONTHS to "১২ মাস",
                        2 to SavingsDurationUnit.YEARS to "২ বছর",
                        3 to SavingsDurationUnit.YEARS to "৩ বছর",
                        5 to SavingsDurationUnit.YEARS to "৫ বছর"
                    ).forEach { (pair, label) ->
                        val (valNum, unit) = pair
                        FilterChip(
                            selected = durationUnit == unit && parsedDuration == valNum,
                            onClick = {
                                durationUnit = unit
                                durationValueText = valNum.toString()
                                formError = null
                            },
                            label = { Text(label) }
                        )
                    }
                }

                // 4. Primary Profit Rate (%) + Presets
                OutlinedTextField(
                    value = primaryRateText,
                    onValueChange = { primaryRateText = it; formError = null },
                    label = { Text("মূল লাভের হার (%) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("plan_primary_rate_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(5.0, 10.0, 15.0, 20.0, 25.0).forEach { ratePreset ->
                        FilterChip(
                            selected = parsedPrimaryRate == ratePreset,
                            onClick = {
                                primaryRateText = ratePreset.toInt().toString()
                                formError = null
                            },
                            label = { Text(SavingsProfitCalculator.formatPercentBn(ratePreset)) }
                        )
                    }
                }

                // 5. Additional Profit Rates (Optional)
                Text(
                    text = "প্রয়োজনে অতিরিক্ত লাভের হার যোগ করুন (ঐচ্ছিক, সর্বোচ্চ ৫টি)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = SomitiBlueDeep
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = extraRateInput,
                        onValueChange = { extraRateInput = it; formError = null },
                        label = { Text("অতিরিক্ত হার (%)") },
                        placeholder = { Text("যেমন: 20") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("plan_extra_rate_input")
                    )
                    Button(
                        onClick = {
                            val validExtra = SavingsProfitCalculator.validateCustomRatePercent(extraRateInput)
                            if (validExtra == null) {
                                formError = "অতিরিক্ত হার ০.০১% থেকে ২০০%-এর মধ্যে হতে হবে।"
                            } else if (parsedPrimaryRate != null && kotlin.math.abs(validExtra - parsedPrimaryRate) < 0.001) {
                                formError = "এই হারটি মূল লাভের হার হিসেবে ইতিমধ্যে যুক্ত আছে।"
                            } else if (extraRates.any { kotlin.math.abs(it - validExtra) < 0.001 }) {
                                formError = "এই অতিরিক্ত হারটি আগেই যোগ করা হয়েছে।"
                            } else if (extraRates.size >= 5) {
                                formError = "সর্বোচ্চ ৫টি অতিরিক্ত লাভের হার যোগ করা যাবে।"
                            } else {
                                extraRates = extraRates + validExtra
                                extraRateInput = ""
                                formError = null
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SomitiBluePrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("যোগ")
                    }
                }
                if (extraRates.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        extraRates.forEach { extra ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = SomitiBlueContainer,
                                border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = SavingsProfitCalculator.formatPercentBn(extra),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = SomitiBlueDeep
                                    )
                                    IconButton(
                                        onClick = { extraRates = extraRates.filterNot { kotlin.math.abs(it - extra) < 0.001 } },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "সরান",
                                            tint = SomitiBlueDeep,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. Notes
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("বিশেষ নোট / বিবরণ (ঐচ্ছিক)") },
                    maxLines = 3,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                // 7. Publish Status Selector
                Text(
                    text = "প্রকাশের অবস্থা (Publish Status)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = SomitiBlueDeep
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = publishImmediately,
                        onClick = { publishImmediately = true },
                        label = { Text("Published (প্রকাশিত)", fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SomitiBluePrimary,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("plan_status_published_chip")
                    )
                    FilterChip(
                        selected = !publishImmediately,
                        onClick = { publishImmediately = false },
                        label = { Text("Unpublished (খসড়া)", fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF475569),
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("plan_status_unpublished_chip")
                    )
                }

                // 7b. Audience Targeting (All / Selected Members / Single Member / Group)
                SavingsPlanAudienceSelector(
                    audienceType = audienceType,
                    selectedMemberIds = selectedMemberIds,
                    selectedGroupId = selectedGroupId,
                    selectedGroupName = selectedGroupName,
                    members = members,
                    areas = areas,
                    onAudienceTypeChange = { next ->
                        audienceType = next
                        formError = null
                        if (next == "SINGLE_MEMBER" && selectedMemberIds.size > 1) {
                            selectedMemberIds = selectedMemberIds.take(1)
                        }
                    },
                    onSelectedMemberIdsChange = { next ->
                        selectedMemberIds = next
                        formError = null
                    },
                    onGroupChange = { gId, gName ->
                        selectedGroupId = gId
                        selectedGroupName = gName
                        formError = null
                    }
                )

                // 8. Live Auto-Calculated Preview Box
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("plan_live_preview_box"),
                    shape = RoundedCornerShape(14.dp),
                    color = SomitiBlueContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "স্বয়ংক্রিয় হিসাব প্রিভিউ",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = SomitiBlueDeep
                        )
                        if (livePreview == null) {
                            Text(
                                text = "সঠিক মাসিক সঞ্চয়, মেয়াদ ও লাভের হার লিখলে এখানে স্বয়ংক্রিয় হিসাব দেখাবে।",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            DetailKeyValueRow(
                                "মোট জমার মাস সংখ্যা",
                                "${BengaliFormatters.formatCount(livePreview.totalMonths)} মাস (${livePreview.durationDisplayBn})"
                            )
                            DetailKeyValueRow(
                                "মোট আসল টাকা",
                                BengaliFormatters.formatTaka(livePreview.totalPrincipal, currencySymbol)
                            )
                            HorizontalDivider(color = SomitiBluePrimary.copy(alpha = 0.2f))
                            livePreview.rateTiers.forEachIndexed { idx, tier ->
                                val rateLbl = SavingsProfitCalculator.formatPercentBn(tier.ratePercent)
                                val titlePrefix = if (idx == 0) "মূল হার $rateLbl" else "অতিরিক্ত হার $rateLbl"
                                DetailKeyValueRow(
                                    "$titlePrefix • মোট লাভ",
                                    BengaliFormatters.formatTaka(tier.profitAmount, currencySymbol)
                                )
                                DetailKeyValueRow(
                                    "$titlePrefix • আসলসহ মোট",
                                    BengaliFormatters.formatTaka(tier.totalMaturityAmount, currencySymbol),
                                    highlight = idx == 0
                                )
                            }
                        }
                    }
                }

                formError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = planName.trim()
                    if (cleanName.length < 2) {
                        formError = "অনুগ্রহ করে পরিকল্পনার নাম কমপক্ষে ২ অক্ষরের লিখুন।"
                        return@Button
                    }
                    if (parsedMonthly == null || parsedMonthly <= 0.0) {
                        formError = "অনুগ্রহ করে শূন্যের চেয়ে বেশি মাসিক সঞ্চয়ের পরিমাণ লিখুন।"
                        return@Button
                    }
                    if (parsedDuration == null || parsedDuration <= 0) {
                        formError = "অনুগ্রহ করে সঠিক মেয়াদ সংখ্যা লিখুন।"
                        return@Button
                    }
                    if (durationUnit == SavingsDurationUnit.YEARS && parsedDuration > 100) {
                        formError = "মেয়াদ সর্বোচ্চ ১০০ বছর হতে পারবে।"
                        return@Button
                    }
                    if (durationUnit == SavingsDurationUnit.MONTHS && parsedDuration > 1200) {
                        formError = "মেয়াদ সর্বোচ্চ ১,২০০ মাস হতে পারবে।"
                        return@Button
                    }
                    if (parsedPrimaryRate == null) {
                        formError = "অনুগ্রহ করে ০.০১% থেকে ২০০%-এর মধ্যে মূল লাভের হার লিখুন।"
                        return@Button
                    }
                    when (audienceType) {
                        "SINGLE_MEMBER" -> if (selectedMemberIds.size != 1) {
                            formError = "অনুগ্রহ করে নির্দিষ্ট ১ জন সদস্য নির্বাচন করুন।"
                            return@Button
                        }
                        "SELECTED_MEMBERS" -> if (selectedMemberIds.isEmpty()) {
                            formError = "অনুগ্রহ করে কমপক্ষে ১ জন সদস্য নির্বাচন করুন।"
                            return@Button
                        }
                        "GROUP" -> if (selectedGroupId.isBlank() && selectedGroupName.isBlank()) {
                            formError = "অনুগ্রহ করে একটি গ্রুপ বা এলাকা নির্বাচন করুন।"
                            return@Button
                        }
                    }
                    onSubmit(
                        cleanName,
                        parsedMonthly,
                        parsedDuration,
                        durationUnit.name,
                        parsedPrimaryRate,
                        extraRates,
                        notes.trim(),
                        publishImmediately,
                        audienceType,
                        selectedMemberIds,
                        selectedGroupId,
                        selectedGroupName
                    )
                },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = SomitiBluePrimary),
                modifier = Modifier.testTag("save_savings_plan_button")
            ) {
                Text(
                    text = if (publishImmediately) "সংরক্ষণ ও প্রকাশ করুন" else "খসড়া সংরক্ষণ করুন",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল")
            }
        }
    )
}
