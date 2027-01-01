package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CreditScore
import androidx.compose.material.icons.rounded.Diversity3
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.data.DashboardStats
import com.example.data.FdrSummaryStats
import com.example.data.Member
import com.example.data.MemberRequest
import com.example.data.SavingsTransaction
import com.example.data.SocietySettings
import com.example.data.SocietyUpdate
import com.example.data.SyncIndicatorState
import com.example.ui.components.AnimatedRefreshButton
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpandableDetailText
import com.example.ui.components.FullPersonNameText
import com.example.ui.components.KpiStatCard
import com.example.ui.components.QuickActionTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.SocietyBrandingHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.ThreeDotTopBarMenu
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBlueBright
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.ui.theme.SomitiSkyBlue
import com.example.util.BengaliFormatters
import com.example.util.SavingsTermHelper

@Composable
fun AdminDashboardScreen(
    settings: SocietySettings,
    stats: DashboardStats,
    recentMembers: List<Member>,
    recentTransactions: List<SavingsTransaction>,
    recentUpdates: List<SocietyUpdate>,
    pendingRequests: List<MemberRequest>,
    unreadNotifications: Int,
    isDarkMode: Boolean,
    onToggleDarkMode: () -> Unit,
    onNavigateMembers: (openAddDialog: Boolean) -> Unit,
    onNavigateSavings: (openDepositDialog: Boolean) -> Unit,
    onNavigateLoans: () -> Unit,
    onNavigateExpenses: (openAddDialog: Boolean) -> Unit,
    onNavigateRequests: () -> Unit,
    onNavigateReports: () -> Unit,
    onNavigateNotifications: (initialTab: Int) -> Unit,
    onNavigateSettings: () -> Unit,
    fdrStats: FdrSummaryStats = FdrSummaryStats(),
    onNavigateFdr: (openCreateDialog: Boolean) -> Unit = {},
    smsHistoryCount: Int = 0,
    onNavigateDirectSms: () -> Unit = {},
    internetMessagesCount: Int = 0,
    unreadDirectChatsCount: Int = 0,
    registeredDevicesCount: Int = 0,
    onNavigateInternetMessaging: () -> Unit = {},
    mediaPostsCount: Int = 0,
    publishedMediaCount: Int = 0,
    draftMediaCount: Int = 0,
    onNavigateMediaGallery: (openUpload: Boolean) -> Unit = {},
    isRefreshing: Boolean = false,
    lastSyncedTimeLabel: String = "",
    onRefresh: () -> Unit = {},
    isBusy: Boolean = false,
    onSetMemberHomepageEnabled: (Boolean) -> Unit = {},
    syncIndicatorState: SyncIndicatorState = SyncIndicatorState.ONLINE_ALL_SYNCED,
    pendingSyncCount: Int = 0,
    onNavigateCommittee: () -> Unit = {},
    onNavigateUserManagement: () -> Unit = {},
    onNavigateAreas: () -> Unit = {},
    onNavigateProducts: () -> Unit = {},
    onNavigateAccounts: () -> Unit = {},
    onNavigateWelfare: () -> Unit = {},
    onNavigateBanking: () -> Unit = {},
    onNavigateSalaries: () -> Unit = {},
    onNavigateBranding: () -> Unit = onNavigateSettings,
    onNavigateAuditSync: () -> Unit = {},
    unreadAdminNotifications: Int = 0,
    pendingPaymentsCount: Int = 0,
    onNavigateAdminNotifications: () -> Unit = {},
    onNavigateOnlinePayments: () -> Unit = {},
    onNavigateEReceipts: () -> Unit = {},
    onNavigatePolicyNominee: () -> Unit = {},
    onNavigateSavingsWithdrawal: () -> Unit = { onNavigateSavings(true) },
    onNavigateLoanCreate: () -> Unit = onNavigateLoans,
    onNavigateLoanInstallment: () -> Unit = onNavigateLoans,
    onNavigateMoneyLedger: () -> Unit = {},
    onNavigateSavingsCalculator: () -> Unit = {},
    onOpenHelp: () -> Unit = {},
    onOpenAppInfo: () -> Unit = {},
    onSignOut: () -> Unit = {},
    missedCallsCount: Int = 0,
    onNavigateCallHistory: () -> Unit = {}
) {
    val currency = settings.currencySymbol
    val todayIso = remember { BengaliFormatters.todayIsoDate() }
    val todayDeposits = remember(recentTransactions, todayIso) {
        recentTransactions.filter { it.type == "DEPOSIT" && it.depositDate == todayIso }.sumOf { it.amount }
    }
    val todayWithdrawals = remember(recentTransactions, todayIso) {
        recentTransactions.filter { it.type == "WITHDRAWAL" && it.depositDate == todayIso }.sumOf { it.amount }
    }
    val totalIncome = remember(stats) {
        stats.totalDeposits + stats.totalLoanRepaid + stats.totalOtherIncome
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Compact Royal Blue Executive Banking Header
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(SomitiBlueDeep, SomitiBluePrimary, SomitiSkyBlue)
                            )
                        )
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color.White.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = "সুপার এডমিন",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = onNavigateBranding,
                                    modifier = Modifier.size(36.dp).testTag("dashboard_profile_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = "প্রোফাইল ও ব্র্যান্ডিং",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                AnimatedRefreshButton(
                                    isRefreshing = isRefreshing,
                                    onClick = onRefresh,
                                    tint = Color.White,
                                    contentDescription = "সকল তথ্য রিফ্রেশ করুন",
                                    tag = "admin_dashboard_refresh_btn"
                                )
                                IconButton(
                                    onClick = onNavigateAdminNotifications,
                                    modifier = Modifier.size(36.dp).testTag("dashboard_admin_notifications_btn")
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (unreadAdminNotifications + unreadNotifications > 0) {
                                                Badge(containerColor = SomitiRedError) {
                                                    Text(BengaliFormatters.formatCount(unreadAdminNotifications + unreadNotifications))
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.NotificationsActive,
                                            contentDescription = "নোটিফিকেশন বেল",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                ThreeDotTopBarMenu(
                                    isAdmin = true,
                                    isDarkMode = isDarkMode,
                                    pendingSyncCount = pendingSyncCount,
                                    tint = Color.White,
                                    onToggleDarkMode = onToggleDarkMode,
                                    onRefreshSync = onRefresh,
                                    onOpenSettings = onNavigateSettings,
                                    onOpenNotifications = { onNavigateNotifications(0) },
                                    onOpenProfile = onNavigateBranding,
                                    onOpenBranding = onNavigateBranding,
                                    onOpenSyncQueue = onNavigateAuditSync,
                                    onOpenBackup = onNavigateSettings,
                                    onOpenHelp = onOpenHelp,
                                    onOpenAppInfo = onOpenAppInfo,
                                    onSignOut = onSignOut,
                                    tag = "admin_dashboard_three_dot_menu"
                                )
                            }
                        }

                        SocietyBrandingHeader(
                            settings = settings,
                            logoSize = 42.dp,
                            showTagline = false
                        )

                        // Compact Available Balance Pill
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.15f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "বর্তমান ব্যবহারযোগ্য তহবিল",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.86f)
                                    )
                                    Text(
                                        text = BengaliFormatters.formatTaka(stats.availableBalance, currency),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color.White.copy(alpha = 0.22f)
                                    ) {
                                        Text(
                                            text = "সক্রিয়: ${BengaliFormatters.formatCount(stats.activeMembers)} জন",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 1B. Compact Member Homepage Activation Control
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                    .testTag("admin_dashboard_member_home_control_card"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier.padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HomeWork,
                                contentDescription = null,
                                tint = if (settings.memberHomepageEnabled) SomitiBluePrimary else SomitiAmberPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "সদস্য হোমপেজ নিয়ন্ত্রণ",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (settings.memberHomepageEnabled) "অনুমোদিত সদস্যদের হোমপেজ চালু আছে" else "বন্ধ আছে • প্রস্তুত হলে চালু করুন",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        StatusPill(
                            text = if (settings.memberHomepageEnabled) "চালু" else "বন্ধ",
                            color = if (settings.memberHomepageEnabled) SomitiGreenPrimary else SomitiAmberPrimary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onSetMemberHomepageEnabled(true) },
                            enabled = !isBusy && !settings.memberHomepageEnabled,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SomitiBluePrimary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .testTag("dashboard_activate_member_home_btn")
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("চালু করুন", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onSetMemberHomepageEnabled(false) },
                            enabled = !isBusy && settings.memberHomepageEnabled,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SomitiRedError),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .testTag("dashboard_disable_member_home_btn")
                        ) {
                            Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("বন্ধ করুন", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // 2. Pending Alert Strip
        val totalPendingActionItems = stats.pendingRequestsCount + stats.pendingMembers + stats.pendingLoansCount + pendingPaymentsCount
        if (totalPendingActionItems > 0) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateRequests() }
                        .testTag("pending_requests_banner"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Inbox,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "${BengaliFormatters.formatCount(totalPendingActionItems)}টি অপেক্ষমাণ অনুমোদন",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "আবেদন: ${BengaliFormatters.formatCount(stats.pendingRequestsCount)} • ঋণ: ${BengaliFormatters.formatCount(stats.pendingLoansCount)} • পেমেন্ট: ${BengaliFormatters.formatCount(pendingPaymentsCount)} • সদস্য: ${BengaliFormatters.formatCount(stats.pendingMembers)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(
                            text = "দেখুন →",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        }

        // 3. 8 Compact Financial Summary Cards (2x4 Banking Density)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                SectionHeader(title = "সমিতির আর্থিক সারসংক্ষেপ", actionLabel = "রিপোর্ট", onActionClick = onNavigateReports)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiStatCard(
                        title = "মোট সদস্য",
                        value = "${BengaliFormatters.formatCount(stats.totalMembers)} জন",
                        subtitle = "অপেক্ষমাণ: ${BengaliFormatters.formatCount(stats.pendingMembers)}",
                        icon = Icons.Rounded.Group,
                        accentColor = SomitiBluePrimary,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateMembers(false) }
                    )
                    KpiStatCard(
                        title = "মোট সঞ্চয়",
                        value = BengaliFormatters.formatTaka(stats.totalSavings, currency),
                        subtitle = "মাসিক জমা: ${BengaliFormatters.formatTaka(stats.monthlyDeposits, currency)}",
                        icon = Icons.Rounded.Savings,
                        accentColor = SomitiSkyBlue,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateSavings(false) }
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiStatCard(
                        title = "মোট ঋণ",
                        value = BengaliFormatters.formatTaka(stats.totalLoanDistribution, currency),
                        subtitle = "আদায়: ${BengaliFormatters.formatTaka(stats.totalLoanRepaid, currency)}",
                        icon = Icons.Rounded.AccountBalance,
                        accentColor = SomitiBlueBright,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateLoans
                    )
                    KpiStatCard(
                        title = "মোট বকেয়া",
                        value = BengaliFormatters.formatTaka(stats.totalOutstandingLoans, currency),
                        subtitle = "অপেক্ষমাণ ঋণ: ${BengaliFormatters.formatCount(stats.pendingLoansCount)}টি",
                        icon = Icons.Rounded.CreditScore,
                        accentColor = SomitiAmberPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateLoans
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiStatCard(
                        title = "আজকের জমা",
                        value = BengaliFormatters.formatTaka(todayDeposits, currency),
                        subtitle = "সর্বমোট জমা: ${BengaliFormatters.formatTaka(stats.totalDeposits, currency)}",
                        icon = Icons.Rounded.ArrowDownward,
                        accentColor = SomitiGreenPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateSavings(true) }
                    )
                    KpiStatCard(
                        title = "আজকের উত্তোলন",
                        value = BengaliFormatters.formatTaka(todayWithdrawals, currency),
                        subtitle = "মোট উত্তোলন: ${BengaliFormatters.formatTaka(stats.totalWithdrawals, currency)}",
                        icon = Icons.Rounded.ArrowUpward,
                        accentColor = SomitiAmberPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateSavingsWithdrawal
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiStatCard(
                        title = "মোট আয়",
                        value = BengaliFormatters.formatTaka(totalIncome, currency),
                        subtitle = "অন্যান্য: ${BengaliFormatters.formatTaka(stats.totalOtherIncome, currency)}",
                        icon = Icons.AutoMirrored.Rounded.TrendingUp,
                        accentColor = SomitiBluePrimary,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateExpenses(false) }
                    )
                    KpiStatCard(
                        title = "মোট ব্যয়",
                        value = BengaliFormatters.formatTaka(stats.totalExpenses, currency),
                        subtitle = "চলতি মাস: ${BengaliFormatters.formatTaka(stats.monthlyExpenses, currency)}",
                        icon = Icons.Rounded.TrendingDown,
                        accentColor = SomitiRedError,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateExpenses(false) }
                    )
                }
            }
        }

        // 4. Quick Action & Fast Navigation (4-Column x 2-Row Compact Grid)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                SectionHeader(title = "দ্রুত কার্যক্রম (Quick Actions)")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    QuickActionTile("নতুন সদস্য", Icons.Rounded.PersonAdd, SomitiBluePrimary, "qa_add_member", { onNavigateMembers(true) }, Modifier.weight(1f))
                    QuickActionTile("সঞ্চয় জমা", Icons.Rounded.Savings, SomitiSkyBlue, "qa_deposit_savings", { onNavigateSavings(true) }, Modifier.weight(1f))
                    QuickActionTile("সঞ্চয় উত্তোলন", Icons.Rounded.ArrowUpward, SomitiAmberPrimary, "qa_withdraw_savings", onNavigateSavingsWithdrawal, Modifier.weight(1f))
                    QuickActionTile("ঋণ আবেদন", Icons.Rounded.AccountBalance, SomitiBlueBright, "qa_loan_records", onNavigateLoanCreate, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    QuickActionTile("কিস্তি আদায়", Icons.Rounded.Payments, SomitiBlueDeep, "qa_loan_installment", onNavigateLoanInstallment, Modifier.weight(1f))
                    QuickActionTile("অনলাইন পেমেন্ট", Icons.Rounded.AccountBalanceWallet, if (pendingPaymentsCount > 0) SomitiAmberPrimary else SomitiBluePrimary, "qa_online_payment", onNavigateOnlinePayments, Modifier.weight(1f))
                    QuickActionTile("আর্থিক রিপোর্ট", Icons.Rounded.Assessment, SomitiSkyBlue, "qa_financial_reports", onNavigateReports, Modifier.weight(1f))
                    QuickActionTile("আয়-ব্যয়", Icons.Rounded.ReceiptLong, SomitiRedError, "qa_add_expense", { onNavigateExpenses(true) }, Modifier.weight(1f))
                }
            }
        }

        // 4-Pre. Dedicated Digital Money Ledger Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SomitiGreenPrimary.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                    .clickable { onNavigateMoneyLedger() }
                    .testTag("admin_dashboard_money_ledger_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SomitiGreenPrimary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.MenuBook, contentDescription = "ডিজিটাল হিসাব খাতা", tint = SomitiGreenPrimary, modifier = Modifier.size(20.dp))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("সদস্যদের ডিজিটাল হিসাব খাতা", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "প্রত্যেক সদস্যের আলাদা জমা, উত্তোলন, কিস্তি, ব্যালেন্স ও PDF খাতা",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "খুলুন →",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = SomitiGreenPrimary
                    )
                }
            }
        }

        // 4-Pre2. Dedicated Savings & Profit Calculator Card (Blue Theme)
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SomitiBluePrimary.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                    .clickable { onNavigateSavingsCalculator() }
                    .testTag("admin_dashboard_savings_calc_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Brush.linearGradient(listOf(SomitiBlueDeep, SomitiBluePrimary))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Calculate, contentDescription = "সঞ্চয় ও মুনাফার পরিকল্পনা", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("সঞ্চয় ও মুনাফার পরিকল্পনা", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = SomitiBlueDeep)
                            Text(
                                text = "সদস্যদের জন্য DPS টেবিলসহ সঞ্চয় ও মুনাফার পরিকল্পনা তৈরি, লক্ষ্য নির্ধারণ ও প্রকাশ করুন",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = SomitiBluePrimary
                    ) {
                        Text(
                            text = "হিসাব →",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // 4A. Compact 18+ Cooperative Modules Directory (4-Column Grid)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                SectionHeader(title = "সমিতির সকল ব্যবস্থাপনা মডিউল")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    QuickActionTile("সদস্যবৃন্দ", Icons.Rounded.Group, SomitiBluePrimary, "mod_members", { onNavigateMembers(false) }, Modifier.weight(1f))
                    QuickActionTile("কমিটি", Icons.Rounded.Diversity3, SomitiSkyBlue, "mod_committee", onNavigateCommittee, Modifier.weight(1f))
                    QuickActionTile("ইউজার/অনুমতি", Icons.Rounded.AdminPanelSettings, SomitiBlueBright, "mod_users", onNavigateUserManagement, Modifier.weight(1f))
                    QuickActionTile("এলাকা", Icons.Rounded.LocationOn, SomitiBlueDeep, "mod_areas", onNavigateAreas, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    QuickActionTile("পণ্য/স্কিম", Icons.Rounded.Category, SomitiBluePrimary, "mod_products", onNavigateProducts, Modifier.weight(1f))
                    QuickActionTile("অ্যাকাউন্টস", Icons.Rounded.AccountBalanceWallet, SomitiSkyBlue, "mod_accounts", onNavigateAccounts, Modifier.weight(1f))
                    QuickActionTile("কল্যাণ তহবিল", Icons.Rounded.VolunteerActivism, SomitiAmberPrimary, "mod_welfare", onNavigateWelfare, Modifier.weight(1f))
                    QuickActionTile("ব্যাংকিং", Icons.Rounded.AccountBalance, SomitiBlueDeep, "mod_banking", onNavigateBanking, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    QuickActionTile("কর্মচারী বেতন", Icons.Rounded.Payments, SomitiRedError, "mod_salaries", onNavigateSalaries, Modifier.weight(1f))
                    QuickActionTile("ই-রসিদ", Icons.Rounded.ReceiptLong, SomitiBluePrimary, "mod_e_receipts", onNavigateEReceipts, Modifier.weight(1f))
                    QuickActionTile("পলিসি ও নমিনি", Icons.Rounded.VerifiedUser, SomitiSkyBlue, "mod_policy_nominee", onNavigatePolicyNominee, Modifier.weight(1f))
                    QuickActionTile("আবেদনসমূহ", Icons.Rounded.Inbox, SomitiAmberPrimary, "qa_member_requests", onNavigateRequests, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    QuickActionTile("পুশ সেন্টার", Icons.Rounded.NotificationsActive, if (unreadAdminNotifications > 0) SomitiRedError else SomitiBluePrimary, "mod_admin_push_center", onNavigateAdminNotifications, Modifier.weight(1f))
                    QuickActionTile("ব্র্যান্ডিং", Icons.Rounded.Brush, SomitiSkyBlue, "mod_branding", onNavigateBranding, Modifier.weight(1f))
                    QuickActionTile("অডিট ও সিঙ্ক", Icons.Rounded.CloudSync, SomitiAmberPrimary, "mod_audit_sync", onNavigateAuditSync, Modifier.weight(1f))
                    QuickActionTile("সেটিংস", Icons.Rounded.Settings, SomitiBlueDeep, "mod_settings", onNavigateSettings, Modifier.weight(1f))
                }
            }
        }

        // 4b. Dedicated FDR Management Summary Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                    .clickable { onNavigateFdr(false) }
                    .testTag("dashboard_fdr_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SomitiBluePrimary.copy(alpha = 0.13f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = "এফডিআর", tint = SomitiBluePrimary, modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text("এফডিআর ব্যবস্থাপনা (FDR)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "চলমান: ${BengaliFormatters.formatCount(fdrStats.activeAccounts)}টি • মেয়াদোত্তীর্ণ: ${BengaliFormatters.formatCount(fdrStats.maturedAccounts)}টি",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SomitiBluePrimary.copy(alpha = 0.12f),
                            modifier = Modifier.clickable { onNavigateFdr(true) }.testTag("qa_create_fdr")
                        ) {
                            Text(
                                text = "+ নতুন এফডিআর",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = SomitiBluePrimary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("মোট এফডিআর", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(BengaliFormatters.formatTaka(fdrStats.totalDeposits, currency), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = SomitiBluePrimary)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("প্রত্যাশিত মুনাফা", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(BengaliFormatters.formatTaka(fdrStats.totalExpectedProfit, currency), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = SomitiGreenPrimary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("মোট প্রাপ্য", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(BengaliFormatters.formatTaka(fdrStats.totalMaturityAmount, currency), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // 4c, 4d, 4e: Compact Messaging & Media Strip Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactFeatureRowCard(
                    title = "সরাসরি সিম এসএমএস (Direct SMS)",
                    subtitle = "SIM 1/2 • অফলাইন সাপোর্ট • রেকর্ড: ${BengaliFormatters.formatCount(smsHistoryCount)}টি",
                    actionText = "পাঠান →",
                    icon = Icons.Rounded.Sms,
                    accent = SomitiSkyBlue,
                    tag = "dashboard_direct_sms_card",
                    onClick = onNavigateDirectSms
                )
                CompactFeatureRowCard(
                    title = "ইন্টারনেট মেসেজিং, চ্যাট ও পুশ",
                    subtitle = if (unreadDirectChatsCount > 0) {
                        "অপঠিত চ্যাট: ${BengaliFormatters.formatCount(unreadDirectChatsCount)}টি • ডিভাইস: ${BengaliFormatters.formatCount(registeredDevicesCount)} • বার্তা: ${BengaliFormatters.formatCount(internetMessagesCount)}টি"
                    } else {
                        "সক্রিয় ডিভাইস: ${BengaliFormatters.formatCount(registeredDevicesCount)} • বার্তা: ${BengaliFormatters.formatCount(internetMessagesCount)}টি"
                    },
                    actionText = if (unreadDirectChatsCount > 0) "${BengaliFormatters.formatCount(unreadDirectChatsCount)} নতুন →" else "খুলুন →",
                    icon = Icons.Rounded.Forum,
                    accent = SomitiBluePrimary,
                    tag = "dashboard_internet_messaging_card",
                    onClick = onNavigateInternetMessaging
                )
                CompactFeatureRowCard(
                    title = "অনলাইন অডিও/ভিডিও কল ও ইতিহাস",
                    subtitle = if (missedCallsCount > 0) {
                        "মিসড অনলাইন কল: ${BengaliFormatters.formatCount(missedCallsCount)}টি • সদস্যদের সাথে অডিও/ভিডিও কল"
                    } else {
                        "সদস্যদের সাথে WebRTC অডিও/ভিডিও কল ও কল ইতিহাস"
                    },
                    actionText = if (missedCallsCount > 0) "${BengaliFormatters.formatCount(missedCallsCount)} মিসড →" else "ইতিহাস →",
                    icon = Icons.Rounded.PhoneInTalk,
                    accent = if (missedCallsCount > 0) SomitiRedError else SomitiGreenPrimary,
                    tag = "dashboard_call_history_card",
                    onClick = onNavigateCallHistory
                )
                CompactFeatureRowCard(
                    title = "মিডিয়া গ্যালারি ও ঘোষণা",
                    subtitle = "মোট: ${BengaliFormatters.formatCount(mediaPostsCount)}টি • প্রকাশিত: ${BengaliFormatters.formatCount(publishedMediaCount)}টি • খসড়া: ${BengaliFormatters.formatCount(draftMediaCount)}টি",
                    actionText = "+ আপলোড",
                    icon = Icons.Rounded.PhotoLibrary,
                    accent = SomitiAmberPrimary,
                    tag = "dashboard_media_gallery_card",
                    onClick = { onNavigateMediaGallery(false) },
                    onActionClick = { onNavigateMediaGallery(true) },
                    actionTag = "qa_upload_media"
                )
            }
        }

        // 5. Compact Monthly Financial Summary Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    SectionHeader(title = "চলতি মাসের আর্থিক হিসাব", actionLabel = "বিস্তারিত", onActionClick = onNavigateReports)
                    MonthlySummaryRow("মাসিক সঞ্চয় জমা", BengaliFormatters.formatTaka(stats.monthlyDeposits, currency), SomitiGreenPrimary)
                    MonthlySummaryRow("মাসিক উত্তোলন", BengaliFormatters.formatTaka(stats.monthlyWithdrawals, currency), SomitiAmberPrimary)
                    MonthlySummaryRow("মাসিক ঋণ বিতরণ", BengaliFormatters.formatTaka(stats.monthlyLoansDisbursed, currency), SomitiBlueBright)
                    MonthlySummaryRow("মাসিক কিস্তি আদায়", BengaliFormatters.formatTaka(stats.monthlyRepayments, currency), SomitiSkyBlue)
                    MonthlySummaryRow("মাসিক অন্যান্য আয়", BengaliFormatters.formatTaka(stats.monthlyOtherIncome, currency), SomitiBluePrimary)
                    MonthlySummaryRow("মাসিক মোট ব্যয়", BengaliFormatters.formatTaka(stats.monthlyExpenses, currency), SomitiRedError)
                    HorizontalDivider()
                    val monthlyNet = stats.monthlyDeposits + stats.monthlyRepayments + stats.monthlyOtherIncome - stats.monthlyWithdrawals - stats.monthlyLoansDisbursed - stats.monthlyExpenses
                    MonthlySummaryRow("মাসিক নিট প্রবাহ", BengaliFormatters.formatTaka(monthlyNet, currency), MaterialTheme.colorScheme.primary, bold = true)
                }
            }
        }

        // 6. Recent Updates
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(title = "সাম্প্রতিক নোটিশ ও আপডেট", actionLabel = "সব দেখুন", onActionClick = { onNavigateNotifications(1) })
                    if (recentUpdates.isEmpty()) {
                        EmptyStateCard(icon = Icons.Rounded.Campaign, title = "কোনো আপডেট নেই", subtitle = "নতুন নোটিশ প্রকাশ করতে 'সব দেখুন' চাপুন।")
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            recentUpdates.take(8).forEach { update ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(update.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                            Spacer(Modifier.width(6.dp))
                                            StatusPill(BengaliFormatters.updateCategoryLabel(update.category), if (update.published) "PUBLISHED" else "DRAFT")
                                        }
                                        ExpandableDetailText(update.content, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, collapsedLines = 2)
                                        Text("${BengaliFormatters.formatTimestampBn(update.createdAt)} • ${update.authorName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7. Pending Requests Preview
        if (pendingRequests.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader(title = "অপেক্ষমাণ আবেদন", actionLabel = "সব দেখুন", onActionClick = onNavigateRequests)
                    pendingRequests.take(3).forEach { req ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { onNavigateRequests() },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    FullPersonNameText("${req.memberName} (${req.memberCode})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${BengaliFormatters.requestTypeLabel(req.requestType)} • ${if (req.amount > 0) BengaliFormatters.formatTaka(req.amount, currency) else req.reason}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(BengaliFormatters.requestStatusLabel(req.status), req.status)
                            }
                        }
                    }
                }
            }
        }

        // 8. Recent Transactions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionHeader(title = "সাম্প্রতিক লেনদেন", actionLabel = "সব লেনদেন", onActionClick = { onNavigateSavings(false) })
                if (recentTransactions.isEmpty()) {
                    EmptyStateCard(icon = Icons.Rounded.Savings, title = "কোনো লেনদেন নেই", subtitle = "'সঞ্চয় জমা' থেকে এন্ট্রি শুরু করুন।")
                } else {
                    recentTransactions.take(5).forEach { tx ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f), RoundedCornerShape(12.dp)),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.memberName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    val termLabel = SavingsTermHelper.formatTypeAndDurationBn(tx)
                                    Text(
                                        buildString {
                                            append("${tx.transactionCode} • ${BengaliFormatters.paymentMethodLabel(tx.paymentMethod)} • ${BengaliFormatters.formatIsoDateBn(tx.depositDate)}")
                                            if (termLabel != null) append(" • $termLabel")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${if (tx.type == "DEPOSIT") "+" else "-"}${BengaliFormatters.formatTaka(tx.amount, currency)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (tx.type == "DEPOSIT") SomitiGreenPrimary else SomitiRedError
                                    )
                                    StatusPill(BengaliFormatters.txTypeLabel(tx.type), tx.type)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 9. Recent Members
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionHeader(title = "সাম্প্রতিক সদস্যবৃন্দ", actionLabel = "সব সদস্য", onActionClick = { onNavigateMembers(false) })
                if (recentMembers.isEmpty()) {
                    EmptyStateCard(icon = Icons.Rounded.Group, title = "কোনো সদস্য নেই", subtitle = "'নতুন সদস্য' বাটন থেকে সদস্য যোগ করুন।")
                } else {
                    recentMembers.take(5).forEach { member ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f), RoundedCornerShape(12.dp)),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier.size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(member.name.take(1).uppercase(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    }
                                    Column {
                                        Text(member.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text("${member.memberCode} • সঞ্চয়: ${BengaliFormatters.formatTaka(member.totalSavings, currency)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                StatusPill(BengaliFormatters.memberStatusLabel(member.status), member.status)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun CompactFeatureRowCard(
    title: String,
    subtitle: String,
    actionText: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
    onActionClick: (() -> Unit)? = null,
    actionTag: String? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(18.dp))
                }
                Column {
                    Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.12f),
                modifier = Modifier
                    .then(if (onActionClick != null) Modifier.clickable(onClick = onActionClick) else Modifier)
                    .then(if (actionTag != null) Modifier.testTag(actionTag) else Modifier)
            ) {
                Text(
                    text = actionText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun MonthlySummaryRow(
    label: String,
    value: String,
    color: Color,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}
