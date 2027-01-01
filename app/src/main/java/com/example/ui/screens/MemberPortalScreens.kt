package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CreditScore
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VerifiedUser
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FdrAccount
import com.example.data.LoanRecord
import com.example.data.MediaGalleryPost
import com.example.data.Member
import com.example.data.MemberPayableBreakdown
import com.example.data.SavingsPlanAudienceHelper
import com.example.data.SavingsProfitPlan
import com.example.data.SavingsTransaction
import com.example.data.SocietySettings
import com.example.data.SocietyUpdate
import com.example.data.SyncIndicatorState
import com.example.data.UserInboxNotification
import com.example.ui.components.AnimatedRefreshButton
import com.example.ui.components.ContactAdminQuickCard
import com.example.ui.components.DialConfirmationDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpandableDetailText
import com.example.ui.components.FullCompanyNameText
import com.example.ui.components.FullPersonNameText
import com.example.ui.components.FullScreenSingleImageDialog
import com.example.ui.components.KpiStatCard
import com.example.ui.components.MediaThumbnailImage
import com.example.ui.components.MemberAvatarImage
import com.example.ui.components.PlanAudienceBadge
import com.example.ui.components.QuickActionTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.SocietyLogoAvatar
import com.example.ui.components.StatusPill
import com.example.ui.components.ThreeDotTopBarMenu
import com.example.ui.components.launchPhoneDialer
import com.example.ui.components.rememberCallPermissionRequester
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBlueBright
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedContainer
import com.example.ui.theme.SomitiRedError
import com.example.ui.theme.SomitiSkyBlue
import com.example.util.BengaliFormatters
import com.example.util.SavingsTermHelper
import com.example.util.MembershipValidityCalculator

@Composable
fun MemberDashboardScreen(
    settings: SocietySettings,
    member: Member,
    savings: List<SavingsTransaction>,
    loans: List<LoanRecord>,
    updates: List<SocietyUpdate>,
    unreadNotifications: Int,
    isDarkMode: Boolean,
    onToggleDarkMode: () -> Unit,
    onNavigateSavings: () -> Unit,
    onNavigateLoans: () -> Unit,
    onNavigateRequests: () -> Unit,
    onNavigateNotifications: (Int) -> Unit,
    onNavigateProfile: () -> Unit,
    fdrAccounts: List<FdrAccount> = emptyList(),
    onNavigateFdr: () -> Unit = {},
    unreadMessagesCount: Int = 0,
    latestInboxMessage: UserInboxNotification? = null,
    onNavigateMessages: () -> Unit = {},
    mediaPosts: List<MediaGalleryPost> = emptyList(),
    onNavigateMediaGallery: () -> Unit = {},
    isRefreshing: Boolean = false,
    lastSyncedTimeLabel: String = "",
    onRefresh: () -> Unit = {},
    syncIndicatorState: SyncIndicatorState = SyncIndicatorState.ONLINE_ALL_SYNCED,
    pendingSyncCount: Int = 0,
    onOpenHelp: () -> Unit = {},
    onOpenAppInfo: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onNavigateOnlineDeposit: () -> Unit = {},
    onNavigateEReceipts: () -> Unit = {},
    onNavigatePolicyNominee: () -> Unit = {},
    onNavigateMoneyLedger: () -> Unit = {},
    onNavigateSavingsCalculator: () -> Unit = {},
    payableBreakdown: MemberPayableBreakdown = MemberPayableBreakdown(),
    savingsProfitPlans: List<SavingsProfitPlan> = emptyList(),
    onOpenSavingsPlan: (SavingsProfitPlan) -> Unit = {},
    unreadDirectChatCount: Int = 0,
    onOpenDirectChatWithAdmin: () -> Unit = onNavigateMessages,
    onStartOnlineCall: (Member?, String) -> Unit = { _, _ -> },
    onNavigateCallHistory: () -> Unit = {}
) {
    val context = LocalContext.current
    val currency = settings.currencySymbol
    var viewingUpdateImage by remember { mutableStateOf<SocietyUpdate?>(null) }
    var showCallAdminDialog by remember { mutableStateOf(false) }
    val requestOnlineCallPerms = rememberCallPermissionRequester { callType ->
        onStartOnlineCall(member, callType)
    }
    val activeLoans = remember(loans) {
        loans.filter { it.status in listOf("APPROVED", "ACTIVE", "OVERDUE") }
    }
    val activeLoanBalance = remember(activeLoans) {
        activeLoans.sumOf { it.remainingBalance }
    }
    val totalLoanAmount = remember(loans) {
        loans.filter { it.status in listOf("APPROVED", "ACTIVE", "OVERDUE", "COMPLETED") }.sumOf { it.principalAmount }
    }
    val totalDeposited = remember(savings) {
        savings.filter { it.type == "DEPOSIT" }.sumOf { it.amount }
    }
    val validityEval = remember(member) { MembershipValidityCalculator.evaluate(member) }
    val myPublishedPlans = remember(savingsProfitPlans, member.userId, member.id, member.areaId) {
        savingsProfitPlans.filter {
            SavingsPlanAudienceHelper.isPlanVisibleToMember(
                plan = it,
                uid = member.userId,
                memberId = member.id,
                memberAreaId = member.areaId
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(SomitiBlueDeep, SomitiBluePrimary, SomitiSkyBlue)))
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color.White.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "সদস্য: ${member.memberCode}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                if (validityEval.isExpired) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = SomitiRedError.copy(alpha = 0.9f)
                                    ) {
                                        Text(
                                            text = BengaliFormatters.memberStatusLabel("EXPIRED"),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AnimatedRefreshButton(
                                    isRefreshing = isRefreshing,
                                    onClick = onRefresh,
                                    tint = Color.White,
                                    contentDescription = "সকল তথ্য রিফ্রেশ করুন",
                                    tag = "member_dashboard_refresh_btn"
                                )
                                IconButton(
                                    onClick = onNavigateMessages,
                                    modifier = Modifier.testTag("member_header_messages_btn")
                                ) {
                                    val totalHeaderUnread = unreadMessagesCount + unreadDirectChatCount
                                    BadgedBox(
                                        badge = {
                                            if (totalHeaderUnread > 0) {
                                                Badge(containerColor = SomitiAmberPrimary) {
                                                    Text(BengaliFormatters.formatCount(totalHeaderUnread))
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Mail, contentDescription = "মেসেজ ইনবক্স", tint = Color.White)
                                    }
                                }
                                IconButton(onClick = { onNavigateNotifications(0) }) {
                                    BadgedBox(
                                        badge = {
                                            if (unreadNotifications > 0) {
                                                Badge(containerColor = SomitiAmberPrimary) {
                                                    Text(BengaliFormatters.formatCount(unreadNotifications))
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Notifications, contentDescription = "নোটিফিকেশন", tint = Color.White)
                                    }
                                }
                                ThreeDotTopBarMenu(
                                    isAdmin = false,
                                    isDarkMode = isDarkMode,
                                    pendingSyncCount = pendingSyncCount,
                                    tint = Color.White,
                                    onToggleDarkMode = onToggleDarkMode,
                                    onRefreshSync = onRefresh,
                                    onOpenSettings = onNavigateProfile,
                                    onOpenNotifications = { onNavigateNotifications(0) },
                                    onOpenProfile = onNavigateProfile,
                                    onOpenSyncQueue = null,
                                    onOpenHelp = onOpenHelp,
                                    onOpenAppInfo = onOpenAppInfo,
                                    onSignOut = onSignOut,
                                    tag = "member_dashboard_three_dot_menu"
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            MemberAvatarImage(
                                name = member.name,
                                photoUrl = member.photoUrl,
                                size = 48.dp,
                                modifier = Modifier
                                    .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                    .clickable { onNavigateProfile() }
                                    .testTag("member_dashboard_avatar")
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                FullPersonNameText(
                                    name = member.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                FullCompanyNameText(
                                    name = settings.societyNameBn,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White.copy(alpha = 0.88f)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Column {
                                    Text("বর্তমান সঞ্চয় ব্যালেন্স", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.86f))
                                    Text(
                                        text = BengaliFormatters.formatTaka(member.totalSavings, currency),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (validityEval.isExpired || validityEval.isExpiringSoon) {
            item {
                val isExp = validityEval.isExpired
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("member_validity_warning_banner"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isExp) SomitiRedContainer.copy(alpha = 0.45f)
                        else SomitiAmberPrimary.copy(alpha = 0.14f)
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isExp) SomitiRedError.copy(alpha = 0.65f) else SomitiAmberPrimary.copy(alpha = 0.6f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = if (isExp) Icons.Rounded.EventBusy else Icons.Rounded.Schedule,
                            contentDescription = if (isExp) "সদস্যপদের মেয়াদ শেষ" else "সদস্যপদের মেয়াদ সতর্কতা",
                            tint = if (isExp) SomitiRedError else SomitiAmberPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = if (isExp) "সদস্যপদের মেয়াদ শেষ হয়েছে" else "সদস্যপদের মেয়াদ শীঘ্রই শেষ হবে",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isExp) SomitiRedError else SomitiAmberPrimary
                            )
                            Text(
                                text = if (isExp) {
                                    "মেয়াদ শেষের তারিখ: ${BengaliFormatters.formatIsoDateBn(member.membershipExpiryDate)} (${validityEval.remainingDaysLabelBn})। আপনার পূর্বের সঞ্চয়, ঋণ ও সকল হিসাব সম্পূর্ণ নিরাপদ আছে। পুনরায় সক্রিয় করতে এডমিনের সাথে যোগাযোগ করুন।"
                                } else {
                                    "মেয়াদ শেষের তারিখ: ${BengaliFormatters.formatIsoDateBn(member.membershipExpiryDate)} (${validityEval.remainingDaysLabelBn})। নির্ধারিত সময়ের মধ্যে এডমিনের মাধ্যমে মেয়াদ নবায়ন করে নিন।"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Prominent Online Savings Deposit CTA (bKash / Nagad / Rocket / Bank)
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                    .clickable { onNavigateOnlineDeposit() }
                    .testTag("member_online_deposit_cta"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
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
                                .clip(RoundedCornerShape(11.dp))
                                .background(Brush.linearGradient(listOf(SomitiBlueDeep, SomitiBluePrimary))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalanceWallet,
                                contentDescription = "অনলাইন সঞ্চয় জমা",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "অনলাইন পেমেন্ট (bKash • Nagad • Rocket • Bank)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = SomitiBlueDeep
                            )
                            Text(
                                text = if (payableBreakdown.hasPayableDue) {
                                    "নির্ধারিত মোট প্রদেয়: ${BengaliFormatters.formatTaka(payableBreakdown.totalPayable, currency)}"
                                } else {
                                    "বর্তমানে আপনার কোনো প্রদেয় টাকা নেই"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (payableBreakdown.hasPayableDue) SomitiBluePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (payableBreakdown.hasPayableDue) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (payableBreakdown.hasPayableDue) SomitiBluePrimary else SomitiGreenPrimary
                    ) {
                        Text(
                            text = if (payableBreakdown.hasPayableDue) "পরিশোধ →" else "দেখুন →",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Prominent Digital Money Ledger Card (আমার টাকা হিসাব খাতা)
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SomitiGreenPrimary.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                    .clickable { onNavigateMoneyLedger() }
                    .testTag("member_money_ledger_cta"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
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
                                .clip(RoundedCornerShape(11.dp))
                                .background(SomitiGreenPrimary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MenuBook,
                                contentDescription = "আমার টাকা হিসাব খাতা",
                                tint = SomitiGreenPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "আমার ডিজিটাল টাকা হিসাব খাতা",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "সব জমা, উত্তোলন, কিস্তি, ঋণ, ব্যালেন্স ও PDF রিপোর্ট",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = SomitiGreenPrimary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "খুলুন →",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = SomitiGreenPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Prominent Savings & Profit Calculator Card (সঞ্চয় ও মুনাফার হিসাব - সবার জন্য উন্মুক্ত)
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SomitiBluePrimary.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                    .clickable { onNavigateSavingsCalculator() }
                    .testTag("member_savings_calc_cta"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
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
                                .clip(RoundedCornerShape(11.dp))
                                .background(Brush.linearGradient(listOf(SomitiBlueDeep, SomitiBluePrimary))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Calculate,
                                contentDescription = "সঞ্চয় ও মুনাফার হিসাব",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "সঞ্চয় ও মুনাফার পরিকল্পনা",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = SomitiBlueDeep
                            )
                            Text(
                                text = "অ্যাডমিন কর্তৃক প্রকাশিত DPS তুলনামূলক সারণি ও পরিকল্পনাসমূহ",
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
                            text = "দেখুন →",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        if (myPublishedPlans.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("member_published_plans_section"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = 0.22f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SectionHeader(
                            title = "আমার জন্য প্রকাশিত সঞ্চয় পরিকল্পনা",
                            actionLabel = "সব দেখুন",
                            onActionClick = onNavigateSavingsCalculator
                        )
                        myPublishedPlans.take(3).forEach { plan ->
                            val tiers = remember(plan) { com.example.util.SavingsProfitCalculator.buildPlanRateTiers(plan) }
                            val primaryTier = tiers.first()
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                                border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = 0.2f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenSavingsPlan(plan) }
                                    .testTag("member_dash_plan_${plan.planCode.ifBlank { plan.id }}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = plan.planName.ifBlank { "সঞ্চয় পরিকল্পনা" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = SomitiBlueDeep,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "সারণি দেখুন →",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = SomitiBluePrimary
                                        )
                                    }
                                    Text(
                                        text = "মাসিক ${BengaliFormatters.formatTaka(plan.monthlySavings, currency)} • ${com.example.util.SavingsProfitCalculator.formatPlanDurationBn(plan.durationValue, plan.durationUnit)} • লাভ ${com.example.util.SavingsProfitCalculator.formatPercentBn(primaryTier.ratePercent)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "মেয়াদান্তে প্রদেয়: ${BengaliFormatters.formatTaka(primaryTier.totalMaturityAmount, currency)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = SomitiBluePrimary
                                    )
                                    PlanAudienceBadge(plan = plan)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4 Compact Customer Banking KPIs (2x2 Grid)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiStatCard(
                        title = "মোট সঞ্চয়",
                        value = BengaliFormatters.formatTaka(totalDeposited, currency),
                        subtitle = "লেনদেন: ${BengaliFormatters.formatCount(savings.size)}টি",
                        icon = Icons.Rounded.Savings,
                        accentColor = SomitiBluePrimary,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateSavings
                    )
                    KpiStatCard(
                        title = "বর্তমান ব্যালেন্স",
                        value = BengaliFormatters.formatTaka(member.totalSavings, currency),
                        subtitle = "ব্যবহারযোগ্য তহবিল",
                        icon = Icons.Rounded.AccountBalanceWallet,
                        accentColor = SomitiSkyBlue,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateSavings
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiStatCard(
                        title = "মোট ঋণ",
                        value = BengaliFormatters.formatTaka(totalLoanAmount, currency),
                        subtitle = "মোট ঋণ: ${BengaliFormatters.formatCount(loans.size)}টি",
                        icon = Icons.Rounded.AccountBalance,
                        accentColor = SomitiBlueBright,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateLoans
                    )
                    KpiStatCard(
                        title = "বকেয়া কিস্তি",
                        value = BengaliFormatters.formatTaka(activeLoanBalance, currency),
                        subtitle = "সক্রিয় ঋণ: ${BengaliFormatters.formatCount(activeLoans.size)}টি",
                        icon = Icons.Rounded.CreditScore,
                        accentColor = SomitiAmberPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateLoans
                    )
                }
            }
        }

        // Compact Member Quick Actions (3x2 Grid)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    QuickActionTile("ঋণ আবেদন", Icons.Rounded.Inbox, SomitiBluePrimary, "member_qa_request", onNavigateRequests, Modifier.weight(1f))
                    QuickActionTile("আমার ঋণ", Icons.Rounded.AccountBalance, SomitiSkyBlue, "member_qa_loans", onNavigateLoans, Modifier.weight(1f))
                    QuickActionTile("নোটিশ/আপডেট", Icons.Rounded.Notifications, SomitiAmberPrimary, "member_qa_notices", { onNavigateNotifications(1) }, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    QuickActionTile("ই-রসিদ", Icons.Rounded.ReceiptLong, SomitiBluePrimary, "member_qa_ereceipts", onNavigateEReceipts, Modifier.weight(1f))
                    QuickActionTile("পলিসি ও নমিনি", Icons.Rounded.VerifiedUser, SomitiBlueDeep, "member_qa_policy_nominee", onNavigatePolicyNominee, Modifier.weight(1f))
                    QuickActionTile("প্রোফাইল", Icons.Rounded.Person, SomitiSkyBlue, "member_qa_profile", onNavigateProfile, Modifier.weight(1f))
                }
            }
        }

        // Contact Admin Quick Card (Online Audio/Video + Offline SIM + Direct Chat)
        item {
            ContactAdminQuickCard(
                settings = settings,
                unreadChatCount = unreadDirectChatCount,
                onRequestCallAdmin = { showCallAdminDialog = true },
                onOpenDirectChat = onOpenDirectChatWithAdmin,
                onStartOnlineAudioCall = { requestOnlineCallPerms("AUDIO") },
                onStartOnlineVideoCall = { requestOnlineCallPerms("VIDEO") },
                onOpenCallHistory = onNavigateCallHistory,
                modifier = Modifier.testTag("member_dashboard_contact_admin_card")
            )
        }

        // Personal In-App Message Inbox & Notification Center Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateMessages() }
                    .testTag("member_dashboard_inbox_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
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
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SomitiBluePrimary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mail,
                                contentDescription = "আমার মেসেজ ইনবক্স",
                                tint = SomitiBluePrimary
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "আমার মেসেজ ইনবক্স",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (unreadMessagesCount > 0) {
                                    StatusPill(
                                        text = "${BengaliFormatters.formatCount(unreadMessagesCount)} অপঠিত",
                                        statusKey = "UNREAD"
                                    )
                                }
                            }
                            Text(
                                text = latestInboxMessage?.let { "${it.title} — ${it.preview.ifBlank { it.body }}" }
                                    ?: "সমিতির পাঠানো সকল বার্তা ও পুশ নোটিফিকেশন এখানে স্থায়ীভাবে সংরক্ষিত থাকবে",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                softWrap = true
                            )
                        }
                    }
                    Text(
                        text = "দেখুন →",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Member Read-Only Media Gallery & Global Announcements Section
        item {
            MemberDashboardMediaSection(
                mediaPosts = mediaPosts,
                onOpenFullGallery = onNavigateMediaGallery
            )
        }

        // Personal FDR Section (Read-Only, Own Accounts Only)
        item {
            MemberDashboardFdrSection(
                fdrAccounts = fdrAccounts,
                currencySymbol = currency,
                onSeeAllFdr = onNavigateFdr
            )
        }

        // Published Recent Updates (Vertically Scrollable)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeader(
                        title = "সমিতির সাম্প্রতিক আপডেট",
                        actionLabel = "সব আপডেট দেখুন",
                        onActionClick = { onNavigateNotifications(1) }
                    )
                    if (updates.isEmpty()) {
                        EmptyStateCard(
                            icon = Icons.Rounded.Campaign,
                            title = "কোনো আপডেট নেই",
                            subtitle = "সমিতির নতুন আপডেট ও ঘোষণা প্রকাশিত হলে এখানে দেখা যাবে।"
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            updates.take(8).forEach { upd ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (!upd.imageUrl.isNullOrBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { viewingUpdateImage = upd }
                                            ) {
                                                MediaThumbnailImage(
                                                    url = upd.imageUrl,
                                                    contentDescription = upd.title,
                                                    contentScale = ContentScale.Fit,
                                                    maxDecodePx = 1080,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 140.dp, max = 280.dp)
                                                )
                                            }
                                        }
                                        Text(upd.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, softWrap = true)
                                        ExpandableDetailText(
                                            text = upd.content,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            collapsedLines = 3
                                        )
                                        Text(
                                            BengaliFormatters.formatTimestampBn(upd.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Personal Recent Transactions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = "আমার সাম্প্রতিক লেনদেন",
                    actionLabel = "সব দেখুন",
                    onActionClick = onNavigateSavings
                )
                if (savings.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Rounded.Savings,
                        title = "কোনো লেনদেন নেই",
                        subtitle = "আপনার সঞ্চয় জমা ও উত্তোলনের ইতিহাস এখানে দেখা যাবে।"
                    )
                } else {
                    savings.take(5).forEach { tx ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.transactionCode, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${BengaliFormatters.formatIsoDateBn(tx.depositDate)} • ${BengaliFormatters.paymentMethodLabel(tx.paymentMethod)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val termLabel = SavingsTermHelper.formatTypeAndDurationBn(tx)
                                    if (termLabel != null) {
                                        val endIso = SavingsTermHelper.resolveDisplayEndDate(tx)
                                        Text(
                                            text = if (endIso.isNotBlank()) {
                                                "$termLabel • শেষ: ${BengaliFormatters.formatIsoDateBn(endIso)}"
                                            } else {
                                                termLabel
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        "${if (tx.type == "DEPOSIT") "+" else "-"}${BengaliFormatters.formatTaka(tx.amount, currency)}",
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

        item { Spacer(Modifier.height(24.dp)) }
    }

    viewingUpdateImage?.let { upd ->
        val img = upd.imageUrl
        if (!img.isNullOrBlank()) {
            FullScreenSingleImageDialog(
                imageUrl = img,
                title = upd.title,
                description = upd.content,
                dateLabel = BengaliFormatters.formatTimestampBn(upd.createdAt),
                onDismiss = { viewingUpdateImage = null }
            )
        }
    }

    if (showCallAdminDialog) {
        DialConfirmationDialog(
            recipientName = settings.societyNameBn.ifBlank { "সমিতি এডমিন" },
            recipientRoleLabel = "সমিতি হেল্পলাইন",
            phoneNumber = settings.contactPhone,
            extraNote = settings.adminContactHoursNote,
            onDismiss = { showCallAdminDialog = false },
            onConfirmCall = { sanitized ->
                showCallAdminDialog = false
                launchPhoneDialer(context, sanitized) { err ->
                    Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

@Composable
fun MemberProfileScreen(
    member: Member,
    settings: SocietySettings,
    sessionSummary: com.example.auth.AuthSessionSummary,
    isDarkMode: Boolean,
    isBusy: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    onSaveProfile: (name: String, phone: String, address: String) -> Unit,
    onSignOut: () -> Unit,
    fcmTokenRegistered: Boolean = false,
    onNotificationPermissionEnabled: () -> Unit = {}
) {
    var name by remember(member.id) { mutableStateOf(member.name) }
    var phone by remember(member.id) { mutableStateOf(member.phone) }
    var address by remember(member.id) { mutableStateOf(member.address) }
    var error by remember(member.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(member.id, member.name, member.phone, member.address, member.updatedAt) {
        name = member.name
        phone = member.phone
        address = member.address
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("আমার প্রোফাইল", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                size = 68.dp,
                                modifier = Modifier
                                    .border(
                                        width = 2.dp,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                        shape = CircleShape
                                    )
                                    .testTag("member_profile_avatar")
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                FullPersonNameText(
                                    name = member.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "সদস্য আইডি: ${member.memberCode}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "যোগদান: ${BengaliFormatters.formatIsoDateBn(member.joiningDate)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        val memberValidityEval = remember(member) {
                            com.example.util.MembershipValidityCalculator.evaluate(member)
                        }
                        StatusPill(
                            BengaliFormatters.memberStatusLabel(memberValidityEval.effectiveStatus),
                            memberValidityEval.effectiveStatus
                        )
                    }
                    val profileValidityEval = remember(member) {
                        com.example.util.MembershipValidityCalculator.evaluate(member)
                    }
                    if (profileValidityEval.hasValidity || profileValidityEval.isExpired) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (profileValidityEval.isExpired) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (profileValidityEval.isExpired) "সদস্যপদের মেয়াদ শেষ" else "সদস্যপদের মেয়াদ",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (profileValidityEval.isExpired) SomitiRedError else MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "শেষ তারিখ: ${BengaliFormatters.formatIsoDateBn(member.membershipExpiryDate)} • ${profileValidityEval.remainingDaysLabelBn}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (profileValidityEval.isExpired) {
                                    Text(
                                        text = "সদস্যপদ নবায়ন করতে অনুগ্রহ করে সমিতির অ্যাডমিনের সাথে যোগাযোগ করুন। আপনার পূর্বের সঞ্চয় ও ঋণ সম্পূর্ণ সুরক্ষিত আছে।",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SomitiRedError
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; error = null },
                        label = { Text("পূর্ণ নাম *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_name_input")
                    )
                    val activeGoogleEmail = sessionSummary.email.ifBlank { member.email }
                    OutlinedTextField(
                        value = activeGoogleEmail.ifBlank { "সংযুক্ত" },
                        onValueChange = {},
                        enabled = false,
                        label = { Text("সংযুক্ত Google ইমেইল") },
                        supportingText = { Text("Google অ্যাকাউন্ট পরিবর্তন করতে লগআউট করে অন্য অ্যাকাউন্ট দিয়ে সাইন-ইন করুন।") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("যোগাযোগের মোবাইল নম্বর") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_phone_input")
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("ঠিকানা") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("profile_address_input")
                    )
                    if (error != null) {
                        Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Button(
                        onClick = {
                            if (name.trim().length < 2) error = "সঠিক নাম লিখুন।"
                            else onSaveProfile(name.trim(), phone.trim(), address.trim())
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("profile_save_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("প্রোফাইল হালনাগাদ করুন")
                    }
                }
            }
        }
        item {
            com.example.ui.components.AccountSignInMethodsCard(
                sessionSummary = sessionSummary,
                onSignOut = onSignOut
            )
        }
        item {
            com.example.ui.components.NotificationSettingsCard(
                fcmRegistered = fcmTokenRegistered,
                onNotificationEnabled = onNotificationPermissionEnabled
            )
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ডার্ক মোড", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = isDarkMode, onCheckedChange = onToggleDarkMode)
                    }
                    Text(
                        "সমিতির যোগাযোগ: ${settings.contactPhone} • ${settings.address}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider()
                    OutlinedButton(
                        onClick = onSignOut,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SomitiRedError),
                        modifier = Modifier.fillMaxWidth().testTag("member_signout_button")
                    ) {
                        Icon(Icons.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("লগআউট করুন")
                    }
                }
            }
        }
    }
}
