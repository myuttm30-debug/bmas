package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TrendingUp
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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AreaRecord
import com.example.data.FdrAccount
import com.example.data.FdrOffer
import com.example.data.FdrOfferAudienceHelper
import com.example.data.FdrOfferInterest
import com.example.data.FdrSummaryStats
import com.example.data.Member
import com.example.data.SocietySettings
import com.example.ui.components.ChartBarItem
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FdrOfferCard
import com.example.ui.components.FdrOfferDetailDialog
import com.example.ui.components.FdrOfferEditorDialog
import com.example.ui.components.FdrOfferInterestCard
import com.example.ui.components.FinancialBarChart
import com.example.ui.components.FinancialDonutChart
import com.example.ui.components.FullPersonNameText
import com.example.ui.components.KpiStatCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBlueBright
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters
import com.example.util.FdrCalculator
import com.example.util.ReportExporter

@Composable
fun FdrAdminScreen(
    settings: SocietySettings,
    members: List<Member>,
    fdrAccounts: List<FdrAccount>,
    fdrStats: FdrSummaryStats,
    isBusy: Boolean,
    openCreateImmediately: Boolean = false,
    onConsumeOpenCreate: () -> Unit = {},
    onCreateFdr: (
        member: Member,
        fdrAccountNumber: String,
        depositAmount: Double,
        openingDate: String,
        maturityDate: String,
        durationMonths: Int,
        annualInterestRate: Double,
        profitCalculationMethod: String,
        paymentMethod: String,
        notes: String
    ) -> Unit,
    onUpdateFdrNotes: (FdrAccount, String) -> Unit,
    onCloseOrCancelFdr: (FdrAccount, String, String) -> Unit,
    onExportFeedback: (String) -> Unit,
    areas: List<AreaRecord> = emptyList(),
    fdrOffers: List<FdrOffer> = emptyList(),
    fdrOfferInterests: List<FdrOfferInterest> = emptyList(),
    initialTab: Int? = null,
    onConsumeInitialTab: () -> Unit = {},
    onUpsertFdrOffer: (
        existingOffer: FdrOffer?,
        title: String,
        description: String,
        minDeposit: Double,
        maxDeposit: Double,
        durationValue: Int,
        durationUnit: String,
        profitRateType: String,
        profitRatePercent: Double,
        profitRateMin: Double,
        profitRateMax: Double,
        profitMethod: String,
        startDate: String,
        endDate: String,
        terms: String,
        newBannerUri: Uri?,
        removeExistingBanner: Boolean,
        publishImmediately: Boolean,
        audienceType: String,
        selectedMemberIds: List<String>,
        targetGroupId: String,
        targetGroupName: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onSetFdrOfferStatus: (FdrOffer, String, String) -> Unit = { _, _, _ -> },
    onDeleteFdrOffer: (FdrOffer) -> Unit = {},
    onReviewOfferInterest: (FdrOfferInterest, String, String) -> Unit = { _, _, _ -> },
    onApproveInterestAndCreateFdr: (
        interest: FdrOfferInterest,
        member: Member,
        fdrAccountNumber: String,
        depositAmount: Double,
        openingDate: String,
        maturityDate: String,
        durationMonths: Int,
        annualInterestRate: Double,
        profitCalculationMethod: String,
        paymentMethod: String,
        notes: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> }
) {
    val context = LocalContext.current
    val currency = settings.currencySymbol
    val today = remember { BengaliFormatters.todayIsoDate() }

    var selectedTab by remember { mutableIntStateOf((initialTab ?: 0).coerceIn(0, 2)) }
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }

    var showCreateDialog by remember { mutableStateOf(false) }
    var detailFdr by remember { mutableStateOf<FdrAccount?>(null) }
    var editNotesFdr by remember { mutableStateOf<FdrAccount?>(null) }
    var closeFdrTarget by remember { mutableStateOf<FdrAccount?>(null) }

    // FDR Offers & Interests UI states
    var offerFilter by remember { mutableStateOf("ALL") } // ALL | PUBLISHED | UNPUBLISHED | CANCELLED | INTERESTS
    var showCreateOfferDialog by remember { mutableStateOf(false) }
    var editingOffer by remember { mutableStateOf<FdrOffer?>(null) }
    var detailOffer by remember { mutableStateOf<FdrOffer?>(null) }
    var cancellingOfferTarget by remember { mutableStateOf<FdrOffer?>(null) }
    var cancelOfferReason by remember { mutableStateOf("") }
    var deletingOfferTarget by remember { mutableStateOf<FdrOffer?>(null) }

    var rejectingInterestTarget by remember { mutableStateOf<FdrOfferInterest?>(null) }
    var rejectInterestReason by remember { mutableStateOf("") }
    var convertingInterestTarget by remember { mutableStateOf<FdrOfferInterest?>(null) }

    LaunchedEffect(initialTab) {
        val tabReq = initialTab
        if (tabReq != null && tabReq in 0..2) {
            selectedTab = tabReq
            onConsumeInitialTab()
        }
    }

    LaunchedEffect(openCreateImmediately) {
        if (openCreateImmediately) {
            selectedTab = 1
            showCreateDialog = true
            onConsumeOpenCreate()
        }
    }

    val pendingInterestCount = remember(fdrOfferInterests) {
        fdrOfferInterests.count { it.status.equals("PENDING", ignoreCase = true) }
    }
    val publishedOfferCount = remember(fdrOffers) {
        fdrOffers.count { it.published && it.status == "PUBLISHED" }
    }
    val filteredOffers = remember(fdrOffers, offerFilter) {
        when (offerFilter) {
            "PUBLISHED" -> fdrOffers.filter { it.published && it.status == "PUBLISHED" }
            "UNPUBLISHED" -> fdrOffers.filter { it.status == "UNPUBLISHED" }
            "CANCELLED" -> fdrOffers.filter { it.status == "CANCELLED" }
            else -> fdrOffers
        }
    }

    val filteredFdrs = remember(fdrAccounts, searchQuery, statusFilter, today) {
        val q = searchQuery.trim().lowercase()
        fdrAccounts.filter { fdr ->
            val effStatus = fdr.effectiveStatus(today)
            val matchesStatus = statusFilter == "ALL" || effStatus == statusFilter
            val matchesSearch = q.isEmpty() ||
                fdr.memberName.lowercase().contains(q) ||
                fdr.memberCode.lowercase().contains(q) ||
                fdr.fdrAccountNumber.lowercase().contains(q)
            matchesStatus && matchesSearch
        }
    }

    fun buildFdrReportTable(records: List<FdrAccount>): ReportExporter.ReportTable {
        val valid = records.filter { it.effectiveStatus(today) != "CANCELLED" }
        val deposits = valid.sumOf { it.depositAmount }
        val profit = valid.sumOf { it.expectedProfit }
        val maturity = valid.sumOf { it.maturityAmount }
        val activeCnt = records.count { it.effectiveStatus(today) == "ACTIVE" }
        val maturedCnt = records.count { it.effectiveStatus(today) == "MATURED" }
        val closedCnt = records.count { it.effectiveStatus(today) == "CLOSED" }

        return ReportExporter.ReportTable(
            titleBn = "এফডিআর (FDR) আর্থিক রিপোর্ট",
            subtitle = "তারিখ: ${BengaliFormatters.formatIsoDateBn(today)} • ফিল্টার: ${if (statusFilter == "ALL") "সকল" else BengaliFormatters.fdrStatusLabel(statusFilter)}",
            societyNameBn = settings.societyNameBn,
            societyNameEn = settings.societyNameEn,
            summaryLines = listOf(
                "মোট এফডিআর অ্যাকাউন্ট" to "${BengaliFormatters.formatCount(records.size)}টি",
                "চলমান এফডিআর" to "${BengaliFormatters.formatCount(activeCnt)}টি",
                "মেয়াদোত্তীর্ণ এফডিআর" to "${BengaliFormatters.formatCount(maturedCnt)}টি",
                "বন্ধ এফডিআর" to "${BengaliFormatters.formatCount(closedCnt)}টি",
                "মোট এফডিআর জমা" to BengaliFormatters.formatTaka(deposits, currency),
                "মোট প্রত্যাশিত মুনাফা" to BengaliFormatters.formatTaka(profit, currency),
                "মোট মেয়াদপূর্তি প্রাপ্য" to BengaliFormatters.formatTaka(maturity, currency)
            ),
            headers = listOf("এফডিআর নং", "সদস্য", "জমা", "হার", "মেয়াদপূর্তি", "মোট প্রাপ্য", "অবস্থা"),
            rows = records.map { fdr ->
                listOf(
                    fdr.fdrAccountNumber,
                    "${fdr.memberName} (${fdr.memberCode})",
                    BengaliFormatters.formatTaka(fdr.depositAmount, currency),
                    BengaliFormatters.formatPercentBn(fdr.annualInterestRate),
                    fdr.maturityDate,
                    BengaliFormatters.formatTaka(fdr.maturityAmount, currency),
                    BengaliFormatters.fdrStatusLabel(fdr.effectiveStatus(today))
                )
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 8.dp) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = {
                    Text(
                        text = if (pendingInterestCount > 0) {
                            "FDR অফার (${BengaliFormatters.formatCount(pendingInterestCount)})"
                        } else {
                            "FDR অফার"
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                },
                modifier = Modifier.testTag("fdr_tab_offers")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("এফডিআর অ্যাকাউন্ট", fontWeight = FontWeight.SemiBold) },
                modifier = Modifier.testTag("fdr_tab_accounts")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("এফডিআর রিপোর্ট", fontWeight = FontWeight.SemiBold) },
                modifier = Modifier.testTag("fdr_tab_reports")
            )
        }

        when (selectedTab) {
            0 -> {
                // TAB 0: FDR OFFERS & INTEREST REQUESTS
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "FDR অফার ব্যবস্থাপনা",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "প্রচারমূলক অফার প্রকাশ ও সদস্যদের আগ্রহ অনুরোধ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { showCreateOfferDialog = true },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SomitiBluePrimary),
                                modifier = Modifier.testTag("fdr_offer_create_btn")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("নতুন অফার")
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KpiStatCard(
                                title = "প্রকাশিত অফার",
                                value = "${BengaliFormatters.formatCount(publishedOfferCount)}টি",
                                subtitle = "মোট অফার: ${BengaliFormatters.formatCount(fdrOffers.size)}টি",
                                icon = Icons.Rounded.LocalOffer,
                                accentColor = SomitiBluePrimary,
                                modifier = Modifier.weight(1f)
                            )
                            KpiStatCard(
                                title = "অপেক্ষমাণ আগ্রহ",
                                value = "${BengaliFormatters.formatCount(pendingInterestCount)}টি",
                                subtitle = "মোট অনুরোধ: ${BengaliFormatters.formatCount(fdrOfferInterests.size)}টি",
                                icon = Icons.Rounded.NotificationsActive,
                                accentColor = if (pendingInterestCount > 0) SomitiAmberPrimary else SomitiGreenPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "ALL" to "সব (${BengaliFormatters.formatCount(fdrOffers.size)})",
                                "PUBLISHED" to "প্রকাশিত ($publishedOfferCount)",
                                "UNPUBLISHED" to "খসড়া",
                                "CANCELLED" to "বাতিল",
                                "INTERESTS" to "আগ্রহ অনুরোধ (${BengaliFormatters.formatCount(fdrOfferInterests.size)})"
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = offerFilter == key,
                                    onClick = { offerFilter = key },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("fdr_offer_admin_filter_${key.lowercase()}")
                                )
                            }
                        }
                    }

                    if (offerFilter != "INTERESTS") {
                        if (filteredOffers.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.LocalOffer,
                                    title = "কোনো FDR অফার নেই",
                                    subtitle = "'নতুন অফার' বাটনে ট্যাপ করে প্রথম FDR অফার তৈরি ও প্রকাশ করুন।"
                                )
                            }
                        } else {
                            items(filteredOffers, key = { it.id.ifBlank { it.offerCode } }) { offer ->
                                val pendingForOffer = fdrOfferInterests.count {
                                    (it.offerId == offer.id || it.offerCode == offer.offerCode) &&
                                        it.status.equals("PENDING", ignoreCase = true)
                                }
                                FdrOfferCard(
                                    offer = offer,
                                    currencySymbol = currency,
                                    isAdmin = true,
                                    pendingInterestCount = pendingForOffer,
                                    onOpenDetails = { detailOffer = offer },
                                    onEdit = { editingOffer = offer },
                                    onTogglePublish = {
                                        val next = if (offer.published) "UNPUBLISHED" else "PUBLISHED"
                                        onSetFdrOfferStatus(offer, next, "")
                                    },
                                    onCancelOffer = {
                                        cancelOfferReason = ""
                                        cancellingOfferTarget = offer
                                    },
                                    onDelete = { deletingOfferTarget = offer }
                                )
                            }
                        }
                    }

                    if (offerFilter == "INTERESTS" || (offerFilter == "ALL" && fdrOfferInterests.isNotEmpty())) {
                        item {
                            SectionHeader(
                                title = "সদস্যদের আগ্রহ অনুরোধ (${BengaliFormatters.formatCount(fdrOfferInterests.size)}টি)"
                            )
                        }
                        if (fdrOfferInterests.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.NotificationsActive,
                                    title = "কোনো আগ্রহ অনুরোধ নেই",
                                    subtitle = "সদস্যরা কোনো FDR অফারে 'আমি এই FDR নিতে আগ্রহী' বাটনে ক্লিক করলে এখানে দেখাবে।"
                                )
                            }
                        } else {
                            items(fdrOfferInterests, key = { "adm_int_${it.id.ifBlank { it.interestCode }}" }) { interest ->
                                FdrOfferInterestCard(
                                    interest = interest,
                                    currencySymbol = currency,
                                    isBusy = isBusy,
                                    onMarkContacted = {
                                        onReviewOfferInterest(interest, "CONTACTED", "সদস্যের সাথে যোগাযোগ করা হয়েছে।")
                                    },
                                    onReject = {
                                        rejectInterestReason = ""
                                        rejectingInterestTarget = interest
                                    },
                                    onApproveAndOpenFdr = {
                                        convertingInterestTarget = interest
                                    }
                                )
                            }
                        }
                    }

                    item { Spacer(Modifier.height(24.dp)) }
                }
            }

            1 -> {
                // TAB 1: EXISTING FDR ACCOUNTS MANAGEMENT (100% Preserved)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "এফডিআর ব্যবস্থাপনা",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Fixed Deposit Receipt (FDR)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { showCreateDialog = true },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.testTag("fdr_open_create_btn")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("নতুন এফডিআর")
                            }
                        }
                    }

                    // Quick Overview KPI Row
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KpiStatCard(
                                title = "মোট এফডিআর জমা",
                                value = BengaliFormatters.formatTaka(fdrStats.totalDeposits, currency),
                                subtitle = "মোট অ্যাকাউন্ট: ${BengaliFormatters.formatCount(fdrStats.totalAccounts)}টি",
                                icon = Icons.Rounded.AccountBalanceWallet,
                                accentColor = SomitiBluePrimary,
                                modifier = Modifier.weight(1f)
                            )
                            KpiStatCard(
                                title = "মোট মেয়াদপূর্তি প্রাপ্য",
                                value = BengaliFormatters.formatTaka(fdrStats.totalMaturityAmount, currency),
                                subtitle = "মুনাফা: ${BengaliFormatters.formatTaka(fdrStats.totalExpectedProfit, currency)}",
                                icon = Icons.Rounded.TrendingUp,
                                accentColor = SomitiGreenPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Search & Status Filter
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SomitiSearchField(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                placeholder = "সদস্যের নাম, আইডি বা এফডিআর নম্বর খুঁজুন...",
                                tag = "fdr_search_input"
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val filterOptions = listOf(
                                    "ALL" to "সব (${BengaliFormatters.formatCount(fdrStats.totalAccounts)})",
                                    "ACTIVE" to "চলমান (${BengaliFormatters.formatCount(fdrStats.activeAccounts)})",
                                    "MATURED" to "মেয়াদোত্তীর্ণ (${BengaliFormatters.formatCount(fdrStats.maturedAccounts)})",
                                    "CLOSED" to "বন্ধ (${BengaliFormatters.formatCount(fdrStats.closedAccounts)})",
                                    "CANCELLED" to "বাতিল (${BengaliFormatters.formatCount(fdrStats.cancelledAccounts)})"
                                )
                                filterOptions.forEach { (key, label) ->
                                    FilterChip(
                                        selected = statusFilter == key,
                                        onClick = { statusFilter = key },
                                        label = { Text(label) },
                                        modifier = Modifier.testTag("fdr_filter_${key.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    if (filteredFdrs.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.AccountBalanceWallet,
                                title = if (fdrAccounts.isEmpty()) "কোনো এফডিআর অ্যাকাউন্ট নেই" else "কোনো ফলাফল পাওয়া যায়নি",
                                subtitle = if (fdrAccounts.isEmpty()) {
                                    "'নতুন এফডিআর' বাটনে ট্যাপ করে প্রথম ফিক্সড ডিপোজিট অ্যাকাউন্ট তৈরি করুন।"
                                } else {
                                    "অন্য নাম, অ্যাকাউন্ট নম্বর বা স্ট্যাটাস ফিল্টার চেষ্টা করুন।"
                                }
                            )
                        }
                    } else {
                        items(filteredFdrs, key = { it.id }) { fdr ->
                            FdrAccountCard(
                                fdr = fdr,
                                currencySymbol = currency,
                                today = today,
                                showMemberHeader = true,
                                onClick = { detailFdr = fdr }
                            )
                        }
                    }

                    item { Spacer(Modifier.height(24.dp)) }
                }
            }

            else -> {
                // TAB 2: EXISTING FDR REPORTS & EXPORT (100% Preserved)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Text(
                            text = "এফডিআর (FDR) রিপোর্ট ও বিশ্লেষণ",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // 6 Required Report KPIs (2x3)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                KpiStatCard(
                                    title = "মোট এফডিআর অ্যাকাউন্ট",
                                    value = "${BengaliFormatters.formatCount(fdrStats.totalAccounts)}টি",
                                    subtitle = "বন্ধ: ${BengaliFormatters.formatCount(fdrStats.closedAccounts)}টি",
                                    icon = Icons.Rounded.Assessment,
                                    accentColor = SomitiBluePrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiStatCard(
                                    title = "মোট এফডিআর জমা",
                                    value = BengaliFormatters.formatTaka(fdrStats.totalDeposits, currency),
                                    subtitle = "বাতিল বাদে মূলধন",
                                    icon = Icons.Rounded.Savings,
                                    accentColor = SomitiBlueBright,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                KpiStatCard(
                                    title = "মোট প্রত্যাশিত মুনাফা",
                                    value = BengaliFormatters.formatTaka(fdrStats.totalExpectedProfit, currency),
                                    subtitle = "হিসাবকৃত মুনাফা",
                                    icon = Icons.Rounded.TrendingUp,
                                    accentColor = SomitiGreenPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiStatCard(
                                    title = "মোট মেয়াদপূর্তি প্রাপ্য",
                                    value = BengaliFormatters.formatTaka(fdrStats.totalMaturityAmount, currency),
                                    subtitle = "জমা + মুনাফা",
                                    icon = Icons.Rounded.AccountBalanceWallet,
                                    accentColor = SomitiGreenPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                KpiStatCard(
                                    title = "চলমান এফডিআর",
                                    value = "${BengaliFormatters.formatCount(fdrStats.activeAccounts)}টি",
                                    subtitle = "সক্রিয় আমানত",
                                    icon = Icons.Rounded.CheckCircle,
                                    accentColor = SomitiGreenPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiStatCard(
                                    title = "মেয়াদোত্তীর্ণ এফডিআর",
                                    value = "${BengaliFormatters.formatCount(fdrStats.maturedAccounts)}টি",
                                    subtitle = "পরিশোধযোগ্য",
                                    icon = Icons.Rounded.EventAvailable,
                                    accentColor = SomitiAmberPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Export Actions (PDF + Excel CSV)
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    val res = ReportExporter.exportPdfAndShare(
                                        context = context,
                                        fileNamePrefix = "fdr_report",
                                        table = buildFdrReportTable(filteredFdrs)
                                    )
                                    onExportFeedback(
                                        res.fold(
                                            onSuccess = { "এফডিআর পিডিএফ (PDF) রিপোর্ট তৈরি হয়েছে!" },
                                            onFailure = { "PDF তৈরিতে ত্রুটি: ${it.localizedMessage}" }
                                        )
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).testTag("fdr_export_pdf_btn")
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("PDF এক্সপোর্ট")
                            }
                            OutlinedButton(
                                onClick = {
                                    val res = ReportExporter.exportExcelCsvAndShare(
                                        context = context,
                                        fileNamePrefix = "fdr_report",
                                        table = buildFdrReportTable(filteredFdrs)
                                    )
                                    onExportFeedback(
                                        res.fold(
                                            onSuccess = { "এফডিআর এক্সেল (CSV) রিপোর্ট তৈরি হয়েছে!" },
                                            onFailure = { "Excel তৈরিতে ত্রুটি: ${it.localizedMessage}" }
                                        )
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).testTag("fdr_export_excel_btn")
                            ) {
                                Icon(Icons.Rounded.TableChart, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Excel এক্সপোর্ট")
                            }
                        }
                    }

                    // Visual Financial Chart
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "এফডিআর আর্থিক তুলনামূলক চিত্র",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                FinancialBarChart(
                                    items = listOf(
                                        ChartBarItem("মোট জমা", fdrStats.totalDeposits, SomitiBluePrimary),
                                        ChartBarItem("প্রত্যাশিত মুনাফা", fdrStats.totalExpectedProfit, SomitiGreenPrimary),
                                        ChartBarItem("মেয়াদপূর্তি প্রাপ্য", fdrStats.totalMaturityAmount, SomitiAmberPrimary)
                                    ),
                                    currencySymbol = currency
                                )
                            }
                        }
                    }

                    // Status Distribution Donut Chart
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "এফডিআর স্ট্যাটাস বিভাজন",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                FinancialDonutChart(
                                    items = listOf(
                                        ChartBarItem("চলমান", fdrStats.activeAccounts.toDouble(), SomitiGreenPrimary),
                                        ChartBarItem("মেয়াদোত্তীর্ণ", fdrStats.maturedAccounts.toDouble(), SomitiAmberPrimary),
                                        ChartBarItem("বন্ধ", fdrStats.closedAccounts.toDouble(), SomitiBluePrimary),
                                        ChartBarItem("বাতিল", fdrStats.cancelledAccounts.toDouble(), SomitiRedError)
                                    ),
                                    centerLabel = "মোট",
                                    centerValue = "${BengaliFormatters.formatCount(fdrStats.totalAccounts)}টি"
                                )
                            }
                        }
                    }

                    // Search & Filtered Report Records
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeader(title = "রিপোর্টে অন্তর্ভুক্ত এফডিআর তালিকা (${BengaliFormatters.formatCount(filteredFdrs.size)}টি)")
                            SomitiSearchField(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                placeholder = "রিপোর্টে সদস্য বা এফডিআর নম্বর খুঁজুন...",
                                tag = "fdr_report_search_input"
                            )
                        }
                    }

                    if (filteredFdrs.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.Assessment,
                                title = "রিপোর্টের জন্য কোনো এফডিআর নেই",
                                subtitle = "নতুন এফডিআর তৈরি হলে এখানে বিস্তারিত রিপোর্ট দেখা যাবে।"
                            )
                        }
                    } else {
                        items(filteredFdrs, key = { "rep_${it.id}" }) { fdr ->
                            FdrAccountCard(
                                fdr = fdr,
                                currencySymbol = currency,
                                today = today,
                                showMemberHeader = true,
                                onClick = { detailFdr = fdr }
                            )
                        }
                    }

                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }

    if (showCreateOfferDialog || editingOffer != null) {
        val target = editingOffer
        FdrOfferEditorDialog(
            existingOffer = target,
            currencySymbol = currency,
            members = members,
            areas = areas,
            isBusy = isBusy,
            onDismiss = {
                showCreateOfferDialog = false
                editingOffer = null
            },
            onSave = { title, desc, minDep, maxDep, durVal, durUnit, rateType, ratePct, minR, maxR, method, startD, endD, terms, bannerUri, rmBanner, publish, audType, selIds, grpId, grpName ->
                onUpsertFdrOffer(
                    target, title, desc, minDep, maxDep, durVal, durUnit, rateType,
                    ratePct, minR, maxR, method, startD, endD, terms, bannerUri, rmBanner,
                    publish, audType, selIds, grpId, grpName
                )
                showCreateOfferDialog = false
                editingOffer = null
            }
        )
    }

    detailOffer?.let { selected ->
        val latest = fdrOffers.firstOrNull { it.id == selected.id || it.offerCode == selected.offerCode } ?: selected
        FdrOfferDetailDialog(
            offer = latest,
            currencySymbol = currency,
            isAdmin = true,
            isBusy = isBusy,
            onDismiss = { detailOffer = null }
        )
    }

    cancellingOfferTarget?.let { offer ->
        AlertDialog(
            onDismissRequest = { if (!isBusy) cancellingOfferTarget = null },
            title = { Text("FDR অফার বাতিল করবেন?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("'${offer.title}' অফারটি বাতিল করলে সদস্যরা আর এই অফারে আগ্রহ প্রকাশ করতে পারবেন না।")
                    OutlinedTextField(
                        value = cancelOfferReason,
                        onValueChange = { cancelOfferReason = it.take(300) },
                        label = { Text("বাতিলের কারণ (ঐচ্ছিক)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = SomitiAmberPrimary),
                    onClick = {
                        onSetFdrOfferStatus(offer, "CANCELLED", cancelOfferReason)
                        cancellingOfferTarget = null
                    }
                ) {
                    Text("অফার বাতিল করুন")
                }
            },
            dismissButton = {
                TextButton(enabled = !isBusy, onClick = { cancellingOfferTarget = null }) {
                    Text("ফিরে যান")
                }
            }
        )
    }

    deletingOfferTarget?.let { offer ->
        ConfirmationDialog(
            title = "FDR অফার মুছে ফেলবেন?",
            message = "'${offer.title}' (${offer.offerCode}) স্থায়ীভাবে মুছে ফেলতে চান? বিদ্যমান কোনো FDR অ্যাকাউন্ট প্রভাবিত হবে না।",
            confirmLabel = "মুছে ফেলুন",
            isDestructive = true,
            onConfirm = {
                onDeleteFdrOffer(offer)
                deletingOfferTarget = null
            },
            onDismiss = { deletingOfferTarget = null }
        )
    }

    rejectingInterestTarget?.let { interest ->
        AlertDialog(
            onDismissRequest = { if (!isBusy) rejectingInterestTarget = null },
            title = { Text("আগ্রহ অনুরোধ প্রত্যাখ্যান", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${interest.memberName} (${interest.memberCode})-এর '${interest.offerTitle}' অনুরোধটি প্রত্যাখ্যান করতে চান?")
                    OutlinedTextField(
                        value = rejectInterestReason,
                        onValueChange = { rejectInterestReason = it.take(300) },
                        label = { Text("কারণ / মন্তব্য (ঐচ্ছিক)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = SomitiRedError),
                    onClick = {
                        onReviewOfferInterest(interest, "REJECTED", rejectInterestReason)
                        rejectingInterestTarget = null
                    }
                ) {
                    Text("প্রত্যাখ্যান করুন")
                }
            },
            dismissButton = {
                TextButton(enabled = !isBusy, onClick = { rejectingInterestTarget = null }) {
                    Text("বাতিল")
                }
            }
        )
    }

    convertingInterestTarget?.let { interest ->
        val matchedOffer = fdrOffers.firstOrNull { it.id == interest.offerId || it.offerCode == interest.offerCode }
        val matchedMember = members.firstOrNull {
            it.id == interest.memberId || it.userId == interest.memberUserId || it.memberCode == interest.memberCode
        }
        val prefillDeposit = interest.intendedDepositAmount.takeIf { it > 0.0 }
            ?: matchedOffer?.minDepositAmount
        val prefillMonths = interest.offerDurationMonths.takeIf { it > 0 }
            ?: matchedOffer?.durationMonths
            ?: 12
        val prefillRate = matchedOffer?.let {
            if (it.profitRateType.equals("RANGE", ignoreCase = true)) it.profitRateMin else it.profitRatePercent
        }
        val prefillMethod = interest.offerProfitMethod.ifBlank { matchedOffer?.profitCalculationMethod ?: "SIMPLE" }
        val hintText = if (matchedOffer != null) {
            "অফার থেকে অনুমোদন (${interest.interestCode}): '${matchedOffer.title}' • সম্ভাব্য হার: ${FdrOfferAudienceHelper.rateSummaryBn(matchedOffer)}"
        } else {
            "অফার আগ্রহ (${interest.interestCode}): '${interest.offerTitle}'"
        }
        CreateFdrDialog(
            members = members,
            currencySymbol = currency,
            isBusy = isBusy,
            initialMember = matchedMember,
            initialDepositAmount = prefillDeposit,
            initialDurationMonths = prefillMonths,
            initialAnnualRate = prefillRate,
            initialProfitMethod = prefillMethod,
            initialNotes = "অফার: ${interest.offerTitle} (${interest.offerCode})",
            offerBannerHint = hintText,
            onDismiss = { convertingInterestTarget = null },
            onCreate = { member, accNo, deposit, openDate, matDate, dur, rate, method, payMethod, notes ->
                onApproveInterestAndCreateFdr(
                    interest, member, accNo, deposit, openDate, matDate, dur, rate, method, payMethod, notes
                )
                convertingInterestTarget = null
            }
        )
    }

    if (showCreateDialog) {
        CreateFdrDialog(
            members = members,
            currencySymbol = currency,
            isBusy = isBusy,
            onDismiss = { showCreateDialog = false },
            onCreate = { member, accNo, deposit, openDate, matDate, dur, rate, method, payMethod, notes ->
                onCreateFdr(member, accNo, deposit, openDate, matDate, dur, rate, method, payMethod, notes)
                showCreateDialog = false
            }
        )
    }

    detailFdr?.let { selected ->
        val latest = fdrAccounts.firstOrNull { it.id == selected.id } ?: selected
        FdrDetailDialog(
            fdr = latest,
            currencySymbol = currency,
            isAdmin = true,
            onDismiss = { detailFdr = null },
            onEditPermittedInfo = {
                detailFdr = null
                editNotesFdr = latest
            },
            onCloseOrCancel = {
                detailFdr = null
                closeFdrTarget = latest
            }
        )
    }

    editNotesFdr?.let { target ->
        EditFdrNotesDialog(
            fdr = target,
            currencySymbol = currency,
            isBusy = isBusy,
            onDismiss = { editNotesFdr = null },
            onSave = { updatedNotes ->
                onUpdateFdrNotes(target, updatedNotes)
                editNotesFdr = null
            }
        )
    }

    closeFdrTarget?.let { target ->
        CloseFdrAuthorizationDialog(
            fdr = target,
            currencySymbol = currency,
            isBusy = isBusy,
            onDismiss = { closeFdrTarget = null },
            onConfirm = { newStatus, remarks ->
                onCloseOrCancelFdr(target, newStatus, remarks)
                closeFdrTarget = null
            }
        )
    }
}

@Composable
fun FdrAccountCard(
    fdr: FdrAccount,
    currencySymbol: String,
    today: String = BengaliFormatters.todayIsoDate(),
    showMemberHeader: Boolean = true,
    onClick: () -> Unit
) {
    val effectiveStatus = fdr.effectiveStatus(today)
    val daysLeft = FdrCalculator.daysUntilMaturity(fdr.maturityDate, today)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("fdr_card_${fdr.fdrAccountNumber}"),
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
                        text = fdr.fdrAccountNumber,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (showMemberHeader) {
                        FullPersonNameText(
                            name = "${fdr.memberName} (${fdr.memberCode})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    text = BengaliFormatters.fdrStatusLabel(effectiveStatus),
                    statusKey = effectiveStatus
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("জমা", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = BengaliFormatters.formatTaka(fdr.depositAmount, currencySymbol),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("প্রত্যাশিত মুনাফা", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "+${BengaliFormatters.formatTaka(fdr.expectedProfit, currencySymbol)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = SomitiGreenPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text("মেয়াদপূর্তি প্রাপ্য", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = BengaliFormatters.formatTaka(fdr.maturityAmount, currencySymbol),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${BengaliFormatters.formatIsoDateBn(fdr.openingDate)} → ${BengaliFormatters.formatIsoDateBn(fdr.maturityDate)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = when {
                        effectiveStatus == "ACTIVE" && daysLeft > 0 ->
                            "${BengaliFormatters.formatPercentBn(fdr.annualInterestRate)} • বাকি ${BengaliFormatters.formatLongCount(daysLeft)} দিন"
                        effectiveStatus == "MATURED" ->
                            "${BengaliFormatters.formatPercentBn(fdr.annualInterestRate)} • মেয়াদ পূর্ণ"
                        else ->
                            "${BengaliFormatters.formatPercentBn(fdr.annualInterestRate)} • ${BengaliFormatters.formatLongCount(fdr.durationMonths)} মাস"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (effectiveStatus == "MATURED") SomitiAmberPrimary else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
