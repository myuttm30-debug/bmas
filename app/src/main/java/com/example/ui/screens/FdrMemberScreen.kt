package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.FdrAccount
import com.example.data.FdrOffer
import com.example.data.FdrOfferAudienceHelper
import com.example.data.FdrOfferInterest
import com.example.data.Member
import com.example.data.SocietySettings
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FdrOfferCard
import com.example.ui.components.FdrOfferDetailDialog
import com.example.ui.components.KpiStatCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiSkyContainer
import com.example.util.BengaliFormatters
import com.example.util.FdrCalculator

/**
 * Compact Read-Only FDR section embedded directly on the Member Dashboard.
 * Displays ONLY the authenticated member's own FDR records.
 */
@Composable
fun MemberDashboardFdrSection(
    fdrAccounts: List<FdrAccount>,
    currencySymbol: String,
    onSeeAllFdr: () -> Unit
) {
    val today = remember { BengaliFormatters.todayIsoDate() }
    var selectedFdr by remember { mutableStateOf<FdrAccount?>(null) }

    val validFdrs = remember(fdrAccounts, today) {
        fdrAccounts.filter { it.effectiveStatus(today) != "CANCELLED" }
    }
    val totalDeposit = remember(validFdrs) { validFdrs.sumOf { it.depositAmount } }
    val totalMaturity = remember(validFdrs) { validFdrs.sumOf { it.maturityAmount } }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeader(
            title = "আমার এফডিআর (FDR)",
            actionLabel = "সব দেখুন",
            onActionClick = onSeeAllFdr
        )

        if (fdrAccounts.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.AccountBalanceWallet,
                title = "কোনো এফডিআর অ্যাকাউন্ট নেই",
                subtitle = "আপনার নামে কোনো ফিক্সড ডিপোজিট (FDR) খোলা হলে এখানে দেখা যাবে।"
            )
        } else {
            // Compact Member FDR Summary Banner
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "মোট এফডিআর জমা (${BengaliFormatters.formatCount(fdrAccounts.size)}টি)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = BengaliFormatters.formatTaka(totalDeposit, currencySymbol),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "মেয়াদপূর্তি প্রাপ্য",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = BengaliFormatters.formatTaka(totalMaturity, currencySymbol),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SomitiGreenPrimary
                        )
                    }
                }
            }

            fdrAccounts.take(3).forEach { fdr ->
                FdrAccountCard(
                    fdr = fdr,
                    currencySymbol = currencySymbol,
                    today = today,
                    showMemberHeader = false,
                    onClick = { selectedFdr = fdr }
                )
            }
        }
    }

    selectedFdr?.let { fdr ->
        FdrDetailDialog(
            fdr = fdr,
            currencySymbol = currencySymbol,
            isAdmin = false,
            onDismiss = { selectedFdr = null }
        )
    }
}

/**
 * Full Member FDR Screen with two distinct tabs:
 * 1. FDR অফার (Admin-published promotional offers + Member interest requests)
 * 2. আমার FDR অ্যাকাউন্ট (Read-only member FDR accounts - 100% preserved)
 */
@Composable
fun MemberFdrScreen(
    settings: SocietySettings,
    fdrAccounts: List<FdrAccount>,
    fdrOffers: List<FdrOffer> = emptyList(),
    fdrOfferInterests: List<FdrOfferInterest> = emptyList(),
    currentMember: Member? = null,
    isBusy: Boolean = false,
    initialTab: Int = 0,
    initialOpenOfferId: String? = null,
    onConsumeInitialOpenOffer: () -> Unit = {},
    onSubmitOfferInterest: (
        offer: FdrOffer,
        intendedDepositAmount: Double,
        memberNote: String,
        onResult: (Result<String>) -> Unit
    ) -> Unit = { _, _, _, _ -> }
) {
    val currency = settings.currencySymbol
    val today = remember { BengaliFormatters.todayIsoDate() }

    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    LaunchedEffect(initialTab) {
        selectedTab = initialTab.coerceIn(0, 1)
    }

    // Tab 0 (FDR Offers) state
    var offerFilter by remember { mutableStateOf("ALL") } // ALL | ACTIVE | MY_INTERESTS
    var detailOffer by remember { mutableStateOf<FdrOffer?>(null) }

    val visibleOffers = remember(fdrOffers, currentMember) {
        val uid = currentMember?.userId.orEmpty()
        val mId = currentMember?.id.orEmpty()
        val areaId = currentMember?.areaId.orEmpty()
        fdrOffers.filter { offer ->
            FdrOfferAudienceHelper.isOfferVisibleToMember(
                offer = offer,
                uid = uid,
                memberId = mId,
                memberAreaId = areaId
            )
        }
    }

    LaunchedEffect(initialOpenOfferId, visibleOffers) {
        val targetId = initialOpenOfferId?.trim().orEmpty()
        if (targetId.isNotBlank()) {
            selectedTab = 0
            val matched = visibleOffers.firstOrNull { it.id == targetId || it.offerCode == targetId }
            if (matched != null) {
                detailOffer = matched
                onConsumeInitialOpenOffer()
            }
        }
    }

    val filteredOffers = remember(visibleOffers, offerFilter, today) {
        when (offerFilter) {
            "ACTIVE" -> visibleOffers.filter {
                FdrCalculator.evaluateOfferLifecycle(it.published, it.status, it.startDate, it.endDate, today).canAcceptInterest
            }
            else -> visibleOffers
        }
    }

    // Tab 1 (My FDR Accounts) state
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var detailFdr by remember { mutableStateOf<FdrAccount?>(null) }

    val validFdrs = remember(fdrAccounts, today) {
        fdrAccounts.filter { it.effectiveStatus(today) != "CANCELLED" }
    }
    val totalDeposit = remember(validFdrs) { validFdrs.sumOf { it.depositAmount } }
    val totalExpectedProfit = remember(validFdrs) { validFdrs.sumOf { it.expectedProfit } }
    val totalMaturity = remember(validFdrs) { validFdrs.sumOf { it.maturityAmount } }

    val filteredAccounts = remember(fdrAccounts, searchQuery, statusFilter, today) {
        val q = searchQuery.trim().lowercase()
        fdrAccounts.filter { fdr ->
            val eff = fdr.effectiveStatus(today)
            val matchStatus = statusFilter == "ALL" || eff == statusFilter
            val matchSearch = q.isEmpty() ||
                fdr.fdrAccountNumber.lowercase().contains(q) ||
                fdr.openingDate.contains(q) ||
                fdr.maturityDate.contains(q)
            matchStatus && matchSearch
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = {
                    val activeCount = visibleOffers.count {
                        FdrCalculator.evaluateOfferLifecycle(it.published, it.status, it.startDate, it.endDate, today).canAcceptInterest
                    }
                    Text(
                        text = if (activeCount > 0) "FDR অফার (${BengaliFormatters.formatCount(activeCount)})" else "FDR অফার",
                        fontWeight = FontWeight.SemiBold
                    )
                },
                modifier = Modifier.testTag("member_fdr_tab_offers")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("আমার FDR অ্যাকাউন্ট", fontWeight = FontWeight.SemiBold) },
                modifier = Modifier.testTag("member_fdr_tab_accounts")
            )
        }

        if (selectedTab == 0) {
            // TAB 0: FDR OFFERS
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SomitiSkyContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalOffer,
                                    contentDescription = null,
                                    tint = SomitiBluePrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "${settings.societyNameBn.ifBlank { "বন্ধু মহল আস্থা সমিতি" }} — FDR অফার",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SomitiBlueDeep
                                )
                            }
                            Text(
                                text = "পছন্দের FDR অফার দেখে সম্ভাব্য মুনাফা যাচাই করুন এবং সরাসরি 'আমি এই FDR নিতে আগ্রহী' অনুরোধ পাঠান।",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = offerFilter == "ALL",
                            onClick = { offerFilter = "ALL" },
                            label = { Text("সব অফার (${BengaliFormatters.formatCount(visibleOffers.size)})") },
                            modifier = Modifier.testTag("member_fdr_offer_filter_all")
                        )
                        FilterChip(
                            selected = offerFilter == "ACTIVE",
                            onClick = { offerFilter = "ACTIVE" },
                            label = { Text("চলমান অফার") },
                            modifier = Modifier.testTag("member_fdr_offer_filter_active")
                        )
                        FilterChip(
                            selected = offerFilter == "MY_INTERESTS",
                            onClick = { offerFilter = "MY_INTERESTS" },
                            label = { Text("আমার আগ্রহ (${BengaliFormatters.formatCount(fdrOfferInterests.size)})") },
                            modifier = Modifier.testTag("member_fdr_offer_filter_interests")
                        )
                    }
                }

                if (offerFilter != "MY_INTERESTS") {
                    if (filteredOffers.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.LocalOffer,
                                title = "কোনো FDR অফার পাওয়া যায়নি",
                                subtitle = "এডমিন নতুন কোনো FDR অফার প্রকাশ করলে এখানে দেখতে পাবেন।"
                            )
                        }
                    } else {
                        items(filteredOffers, key = { it.id.ifBlank { it.offerCode } }) { offer ->
                            val latestInterest = fdrOfferInterests.firstOrNull {
                                it.offerId == offer.id || it.offerCode == offer.offerCode
                            }
                            FdrOfferCard(
                                offer = offer,
                                currencySymbol = currency,
                                isAdmin = false,
                                memberInterest = latestInterest,
                                onOpenDetails = { detailOffer = offer }
                            )
                        }
                    }
                }

                if (fdrOfferInterests.isNotEmpty() && (offerFilter == "MY_INTERESTS" || offerFilter == "ALL")) {
                    item {
                        SectionHeader(title = "আমার পাঠানো আগ্রহ অনুরোধ (${BengaliFormatters.formatCount(fdrOfferInterests.size)}টি)")
                    }
                    items(fdrOfferInterests, key = { "int_${it.id.ifBlank { it.interestCode }}" }) { interest ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = interest.offerTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = SomitiBlueDeep,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatusPill(
                                        text = BengaliFormatters.fdrOfferInterestStatusLabel(interest.status),
                                        statusKey = when (interest.status.uppercase()) {
                                            "CONVERTED", "APPROVED" -> "ACTIVE"
                                            "REJECTED" -> "REJECTED"
                                            "CONTACTED" -> "CLOSED"
                                            else -> "PENDING"
                                        }
                                    )
                                }
                                Text(
                                    text = "${interest.interestCode} • ${BengaliFormatters.formatTimestampBn(interest.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (interest.intendedDepositAmount > 0.0) {
                                    Text(
                                        text = "প্রস্তাবিত জমা: ${BengaliFormatters.formatTaka(interest.intendedDepositAmount, currency)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = SomitiBluePrimary
                                    )
                                }
                                if (interest.memberNote.isNotBlank()) {
                                    Text(
                                        text = "আপনার নোট: ${interest.memberNote}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (interest.adminNote.isNotBlank()) {
                                    Text(
                                        text = "এডমিনের মন্তব্য: ${interest.adminNote}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SomitiBlueDeep
                                    )
                                }
                                if (interest.openedFdrAccountNumber.isNotBlank()) {
                                    Text(
                                        text = "চালুকৃত FDR অ্যাকাউন্ট: ${interest.openedFdrAccountNumber}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = SomitiGreenPrimary
                                    )
                                }
                            }
                        }
                    }
                } else if (offerFilter == "MY_INTERESTS" && fdrOfferInterests.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.LocalOffer,
                            title = "এখনো কোনো আগ্রহ অনুরোধ পাঠাননি",
                            subtitle = "পছন্দের FDR অফারে 'বিস্তারিত দেখুন ও আগ্রহ জানান' বাটনে ট্যাপ করে আগ্রহ পাঠাতে পারবেন।"
                        )
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        } else {
            // TAB 1: EXISTING MY FDR ACCOUNTS (100% Preserved)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Column {
                        Text(
                            text = "আমার এফডিআর (FDR) অ্যাকাউন্ট",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "ফিক্সড ডিপোজিট ও মেয়াদপূর্তির বিবরণ (শুধুমাত্র দেখার জন্য)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiStatCard(
                            title = "মোট এফডিআর জমা",
                            value = BengaliFormatters.formatTaka(totalDeposit, currency),
                            subtitle = "অ্যাকাউন্ট: ${BengaliFormatters.formatCount(fdrAccounts.size)}টি",
                            icon = Icons.Rounded.AccountBalanceWallet,
                            accentColor = SomitiBluePrimary,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "মেয়াদপূর্তি প্রাপ্য",
                            value = BengaliFormatters.formatTaka(totalMaturity, currency),
                            subtitle = "মুনাফা: ${BengaliFormatters.formatTaka(totalExpectedProfit, currency)}",
                            icon = Icons.Rounded.TrendingUp,
                            accentColor = SomitiGreenPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SomitiSearchField(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            placeholder = "এফডিআর নম্বর বা তারিখ খুঁজুন...",
                            tag = "member_fdr_search_input"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "ALL" to "সব",
                                "ACTIVE" to "চলমান",
                                "MATURED" to "মেয়াদোত্তীর্ণ",
                                "CLOSED" to "বন্ধ"
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = statusFilter == key,
                                    onClick = { statusFilter = key },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }

                if (filteredAccounts.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.AccountBalanceWallet,
                            title = "কোনো এফডিআর রেকর্ড পাওয়া যায়নি",
                            subtitle = "আপনার নামে কোনো ফিক্সড ডিপোজিট তৈরি করা হলে এখানে বিস্তারিত দেখতে পাবেন।"
                        )
                    }
                } else {
                    items(filteredAccounts, key = { it.id }) { fdr ->
                        FdrAccountCard(
                            fdr = fdr,
                            currencySymbol = currency,
                            today = today,
                            showMemberHeader = false,
                            onClick = { detailFdr = fdr }
                        )
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "নিরাপত্তা নোট: এফডিআর সংক্রান্ত কোনো তথ্য পরিবর্তনের জন্য অনুগ্রহ করে সমিতির সুপার এডমিনের সাথে যোগাযোগ করুন।",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    detailOffer?.let { selected ->
        val latestOffer = visibleOffers.firstOrNull { it.id == selected.id || it.offerCode == selected.offerCode } ?: selected
        val existingInt = fdrOfferInterests.firstOrNull {
            it.offerId == latestOffer.id || it.offerCode == latestOffer.offerCode
        }
        FdrOfferDetailDialog(
            offer = latestOffer,
            currencySymbol = currency,
            isAdmin = false,
            isBusy = isBusy,
            existingInterest = existingInt,
            onDismiss = { detailOffer = null },
            onSubmitInterest = { intendedDeposit, note ->
                onSubmitOfferInterest(latestOffer, intendedDeposit, note) { res ->
                    if (res.isSuccess) {
                        detailOffer = null
                    }
                }
            }
        )
    }

    detailFdr?.let { selected ->
        FdrDetailDialog(
            fdr = selected,
            currencySymbol = currency,
            isAdmin = false,
            onDismiss = { detailFdr = null }
        )
    }
}
