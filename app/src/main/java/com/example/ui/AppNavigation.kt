package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CreditScore
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Diversity3
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Settings
import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SimCard
import com.example.data.SimCardInfo
import com.example.data.SmsLogRecord
import com.example.sms.DirectSmsEngine
import com.example.sms.SmsPermissionHelper
import com.example.sms.SmsPermissionStatus
import com.example.viewmodel.completePendingAccountSmsPromptAndRetry
import com.example.viewmodel.dismissAccountSmsConsentPrompt
import com.example.viewmodel.setMemberAccountSmsEnabledImmediate
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.PendingNotificationDeepLink
import com.example.R
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import com.example.data.SocietyRepository
import com.example.data.UserAccessState
import com.example.viewmodel.acceptMemberAutoSmsConsent
import com.example.viewmodel.isMemberAutoSmsConsentAccepted
import com.example.viewmodel.setMemberAutoSmsEnabledImmediate
import com.example.ui.components.ActiveOnlineCallOverlay
import com.example.ui.components.AnimatedRefreshButton
import com.example.ui.components.AppInfoDialog
import com.example.ui.components.BottomNavPanelState
import com.example.ui.components.CollapsedNavTab
import com.example.ui.components.ContactAdminQuickCard
import com.example.ui.components.DialConfirmationDialog
import com.example.ui.components.ExpandableBottomNavPanel
import com.example.ui.components.FirstOpenNotificationPermissionDialog
import com.example.ui.components.FullCompanyNameText
import com.example.ui.components.HelpSupportDialog
import com.example.ui.components.IncomingCallOverlay
import com.example.ui.components.NavMenuEntry
import com.example.ui.components.OfflineSyncStatusBanner
import com.example.ui.components.PremiumLoadingScreen
import com.example.ui.components.ThreeDotTopBarMenu
import com.example.ui.components.isAppNotificationPermissionGranted
import com.example.ui.components.launchPhoneDialer
import com.example.ui.components.rememberCallPermissionRequester
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiSkyBlue
import com.example.ui.screens.AccountsSummaryScreen
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AdminMediaGalleryScreen
import com.example.ui.screens.AdminNotificationCenterScreen
import com.example.ui.screens.AdminPaymentManagementScreen
import com.example.ui.screens.AppBrandingScreen
import com.example.ui.screens.AreasScreen
import com.example.ui.screens.AuditAndSyncQueueScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BankingScreen
import com.example.ui.screens.CallHistoryScreen
import com.example.ui.screens.CommitteeScreen
import com.example.ui.screens.DirectSmsScreen
import com.example.ui.screens.EReceiptPortalScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.FdrAdminScreen
import com.example.ui.screens.GoogleMemberApplicationFormScreen
import com.example.ui.screens.InternetMessagingAdminScreen
import com.example.ui.screens.LoansScreen
import com.example.ui.screens.MemberDashboardScreen
import com.example.ui.screens.MemberDetailProfileScreen
import com.example.ui.screens.MemberFdrScreen
import com.example.ui.screens.MemberMediaGalleryScreen
import com.example.ui.screens.MemberMessagesScreen
import com.example.ui.screens.MemberProfileMissingScreen
import com.example.ui.screens.MemberProfileScreen
import com.example.ui.screens.MemberStatusNoticeScreen
import com.example.ui.screens.MembersScreen
import com.example.ui.screens.MoneyLedgerScreen
import com.example.ui.screens.NotificationsAndUpdatesScreen
import com.example.ui.screens.OnlinePaymentDepositScreen
import com.example.ui.screens.PolicyAndNomineeScreen
import com.example.ui.screens.ProductsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.RequestsScreen
import com.example.ui.screens.SavingsProfitCalculatorScreen
import com.example.ui.screens.SavingsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StaffSalariesScreen
import com.example.ui.screens.UserPermissionsScreen
import com.example.ui.screens.WaitingForActivationScreen
import com.example.ui.screens.WelfareFundScreen
import com.example.util.BengaliFormatters
import com.example.viewmodel.SocietyViewModel
import com.example.viewmodel.adminUpdateMemberPayableSettings
import com.example.viewmodel.assignMemberPolicy
import com.example.viewmodel.assignMemberToAreaOfflineAware
import com.example.viewmodel.cancelLoanSafelyByAdmin
import com.example.viewmodel.clearLastPaymentResults
import com.example.viewmodel.closeDirectChat
import com.example.viewmodel.confirmLoanReceiptByMember
import com.example.viewmodel.createFinancialAdjustmentOfflineAware
import com.example.viewmodel.createMemberFull
import com.example.viewmodel.createOtherEReceipt
import com.example.viewmodel.deleteAdminNotification
import com.example.viewmodel.deleteAreaOfflineAware
import com.example.viewmodel.deleteBankAccountOfflineAware
import com.example.viewmodel.deleteBankTransactionOfflineAware
import com.example.viewmodel.deleteCommitteeOfflineAware
import com.example.viewmodel.deleteLoanByAdmin
import com.example.viewmodel.deleteLoanRepaymentByAdmin
import com.example.viewmodel.deleteMemberLedgerEntryByAdmin
import com.example.viewmodel.deleteNominee
import com.example.viewmodel.deleteProductOfflineAware
import com.example.viewmodel.deleteSavingsTransactionByAdmin
import com.example.viewmodel.deleteStaffSalaryOfflineAware
import com.example.viewmodel.deleteWelfareOfflineAware
import com.example.viewmodel.editLoanByAdmin
import com.example.viewmodel.editLoanRepaymentByAdmin
import com.example.viewmodel.editSavingsTransactionByAdmin
import com.example.viewmodel.initiateOnlineDeposit
import com.example.viewmodel.isPaymentBackendConfigured
import com.example.viewmodel.loadPaymentGatewayStatus
import com.example.viewmodel.markAdminNotificationRead
import com.example.viewmodel.markAllAdminNotificationsRead
import com.example.viewmodel.openDirectChat
import com.example.viewmodel.recordBankTransactionOfflineAware
import com.example.viewmodel.reverseOnlineSavingsTransactionByAdmin
import com.example.viewmodel.reviewPaymentByAdmin
import com.example.viewmodel.approveInterestAndCreateFdrAccount
import com.example.viewmodel.deleteFdrOfferByAdmin
import com.example.viewmodel.reviewFdrOfferInterestByAdmin
import com.example.viewmodel.saveBrandingOfflineAware
import com.example.viewmodel.sendAdminTestPushNotification
import com.example.viewmodel.sendDirectChatMessage
import com.example.viewmodel.setFdrOfferStatusByAdmin
import com.example.viewmodel.setMemberPermissionsOfflineAware
import com.example.viewmodel.submitFdrOfferInterestByMember
import com.example.viewmodel.temporarilyDeactivateExpiredMember
import com.example.viewmodel.upsertFdrOfferByAdmin
import com.example.viewmodel.updateLoanInstallmentByAdmin
import com.example.viewmodel.updateMemberSectionOfflineAware
import com.example.viewmodel.updateOrRenewMemberValidity
import com.example.viewmodel.upsertAreaOfflineAware
import com.example.viewmodel.upsertBankAccountOfflineAware
import com.example.viewmodel.upsertCommitteeOfflineAware
import com.example.viewmodel.upsertMemberLedgerEntryByAdmin
import com.example.viewmodel.upsertNomineeWithPhoto
import com.example.viewmodel.upsertProductOfflineAware
import com.example.viewmodel.upsertStaffSalaryOfflineAware
import com.example.viewmodel.upsertWelfareOfflineAware
import com.example.viewmodel.verifyOnlinePayment
import com.example.viewmodel.acceptIncomingCall
import com.example.viewmodel.endCurrentCall
import com.example.viewmodel.openIncomingCallById
import com.example.viewmodel.rejectIncomingCall
import com.example.viewmodel.startOnlineCall
import com.example.viewmodel.switchCallCamera
import com.example.viewmodel.toggleCallCamera
import com.example.viewmodel.toggleCallMute
import com.example.viewmodel.toggleCallSpeaker
import com.example.viewmodel.deleteAdminTransactionAlert
import com.example.viewmodel.retryAdminTransactionAlert
import com.example.viewmodel.saveSocietySettingsWithNotificationConfig
import com.example.viewmodel.syncPendingAdminTransactionAlertsNow
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class AdminDest(val titleBn: String, val icon: ImageVector) {
    DASHBOARD("ড্যাশবোর্ড", Icons.Rounded.Dashboard),
    COMMITTEE("কমিটি", Icons.Rounded.Diversity3),
    USER_MANAGEMENT("ইউজার ও অনুমতি", Icons.Rounded.AdminPanelSettings),
    AREAS("এলাকা", Icons.Rounded.LocationOn),
    MEMBERS("সদস্য", Icons.Rounded.Group),
    PRODUCTS("পণ্য / স্কিম", Icons.Rounded.Category),
    SAVINGS("সঞ্চয়", Icons.Rounded.Savings),
    ONLINE_PAYMENTS("অনলাইন পেমেন্ট", Icons.Rounded.AccountBalanceWallet),
    LOANS("ঋণ", Icons.Rounded.AccountBalance),
    FDR("এফডিআর (FDR)", Icons.Rounded.AccountBalanceWallet),
    E_RECEIPTS("ই-রসিদ", Icons.Rounded.ReceiptLong),
    POLICY_NOMINEE("পলিসি ও নমিনি", Icons.Rounded.VerifiedUser),
    ACCOUNTS("অ্যাকাউন্টস", Icons.Rounded.AccountBalanceWallet),
    WELFARE_FUND("কল্যাণ তহবিল", Icons.Rounded.VolunteerActivism),
    BANKING("ব্যাংকিং", Icons.Rounded.AccountBalance),
    EXPENSES("আয়-ব্যয়", Icons.Rounded.ReceiptLong),
    STAFF_SALARIES("কর্মচারীদের বেতন", Icons.Rounded.Payments),
    DIRECT_SMS("সরাসরি এসএমএস", Icons.Rounded.Sms),
    INTERNET_MESSAGING("ইন্টারনেট মেসেজিং", Icons.Rounded.Forum),
    CALL_HISTORY("কল ইতিহাস", Icons.Rounded.PhoneInTalk),
    MEDIA_GALLERY("মিডিয়া গ্যালারি", Icons.Rounded.PhotoLibrary),
    REQUESTS("আবেদন", Icons.Rounded.Inbox),
    MONEY_LEDGER("হিসাব খাতা", Icons.Rounded.MenuBook),
    SAVINGS_CALCULATOR("সঞ্চয় ও মুনাফার পরিকল্পনা", Icons.Rounded.Calculate),
    REPORTS("রিপোর্ট", Icons.Rounded.Assessment),
    NOTIFICATIONS("নোটিশ", Icons.Rounded.Notifications),
    ADMIN_NOTIFICATIONS("পুশ সেন্টার", Icons.Rounded.NotificationsActive),
    APP_BRANDING("অ্যাপ ব্র্যান্ডিং", Icons.Rounded.Brush),
    AUDIT_SYNC("অডিট ও সিঙ্ক কিউ", Icons.Rounded.CloudSync),
    SETTINGS("সেটিংস", Icons.Rounded.Settings)
}

private enum class MemberDest(val titleBn: String, val icon: ImageVector) {
    DASHBOARD("ড্যাশবোর্ড", Icons.Rounded.Dashboard),
    MONEY_LEDGER("হিসাব খাতা", Icons.Rounded.MenuBook),
    SAVINGS_CALCULATOR("সঞ্চয় ও মুনাফার পরিকল্পনা", Icons.Rounded.Calculate),
    SAVINGS("সঞ্চয়", Icons.Rounded.Savings),
    ONLINE_DEPOSIT("অনলাইন জমা", Icons.Rounded.AccountBalanceWallet),
    LOANS("ঋণ", Icons.Rounded.AccountBalance),
    FDR("আমার এফডিআর", Icons.Rounded.AccountBalanceWallet),
    E_RECEIPTS("ই-রসিদ", Icons.Rounded.ReceiptLong),
    POLICY_NOMINEE("পলিসি ও নমিনি", Icons.Rounded.VerifiedUser),
    MESSAGES("মেসেজ", Icons.Rounded.Mail),
    CALL_HISTORY("কল ইতিহাস", Icons.Rounded.PhoneInTalk),
    MEDIA_GALLERY("মিডিয়া গ্যালারি", Icons.Rounded.PhotoLibrary),
    REQUESTS("আবেদন", Icons.Rounded.Inbox),
    NOTIFICATIONS("নোটিশ", Icons.Rounded.Notifications),
    PROFILE("প্রোফাইল", Icons.Rounded.Person)
}

@Composable
fun AppNavigation(
    isDarkMode: Boolean,
    onSetDarkMode: (Boolean) -> Unit,
    notificationPromptHandled: Boolean = true,
    onMarkNotificationPromptHandled: () -> Unit = {},
    pendingOpenNotificationId: String? = null,
    onConsumePendingNotification: () -> Unit = {},
    pendingDeepLink: PendingNotificationDeepLink? = null,
    onConsumePendingDeepLink: () -> Unit = {},
    auth: FirebaseAuth = Firebase.auth
) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(
            isDarkMode = isDarkMode,
            onToggleDarkMode = { onSetDarkMode(!isDarkMode) },
            onAuthSuccess = { }
        )
    } else {
        key(user.uid) {
            val viewModel: SocietyViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        SocietyViewModel(
                            repository = SocietyRepository(db),
                            currentUserId = user.uid,
                            currentUserDisplayName = user.displayName,
                            appContext = app.applicationContext
                        )
                    }
                }
            )
            AuthenticatedAppShell(
                viewModel = viewModel,
                isDarkMode = isDarkMode,
                onSetDarkMode = onSetDarkMode,
                notificationPromptHandled = notificationPromptHandled,
                onMarkNotificationPromptHandled = onMarkNotificationPromptHandled,
                pendingOpenNotificationId = pendingOpenNotificationId,
                onConsumePendingNotification = onConsumePendingNotification,
                pendingDeepLink = pendingDeepLink,
                onConsumePendingDeepLink = onConsumePendingDeepLink
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedAppShell(
    viewModel: SocietyViewModel,
    isDarkMode: Boolean,
    onSetDarkMode: (Boolean) -> Unit,
    notificationPromptHandled: Boolean = true,
    onMarkNotificationPromptHandled: () -> Unit = {},
    pendingOpenNotificationId: String? = null,
    onConsumePendingNotification: () -> Unit = {},
    pendingDeepLink: PendingNotificationDeepLink? = null,
    onConsumePendingDeepLink: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val accessState by viewModel.accessState.collectAsStateWithLifecycle()
    val memberGateDiagnostic by viewModel.memberGateDiagnostic.collectAsStateWithLifecycle()
    val loadingStage by viewModel.loadingStage.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val isQuotaExceeded by viewModel.isQuotaExceeded.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val lastSyncedTimeLabel by viewModel.lastSyncedTimeLabel.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val currentMember by viewModel.currentMember.collectAsStateWithLifecycle()
    val ownMemberApplication by viewModel.ownMemberApplication.collectAsStateWithLifecycle()
    val applicationSubmitBusy by viewModel.applicationSubmitBusy.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    val memberApplications by viewModel.memberApplications.collectAsStateWithLifecycle()
    val admins by viewModel.admins.collectAsStateWithLifecycle()
    val savings by viewModel.savings.collectAsStateWithLifecycle()
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val repayments by viewModel.repayments.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val requests by viewModel.requests.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val updates by viewModel.updates.collectAsStateWithLifecycle()
    val activityLogs by viewModel.activityLogs.collectAsStateWithLifecycle()
    val fdrAccounts by viewModel.fdrAccounts.collectAsStateWithLifecycle()
    val fdrStats by viewModel.fdrSummaryStats.collectAsStateWithLifecycle()
    val fdrOffers by viewModel.fdrOffers.collectAsStateWithLifecycle()
    val fdrOfferInterests by viewModel.fdrOfferInterests.collectAsStateWithLifecycle()
    val smsSelectableMembers by viewModel.smsSelectableMembers.collectAsStateWithLifecycle()
    val availableSims by viewModel.availableSims.collectAsStateWithLifecycle()
    val smsHistory by viewModel.smsHistory.collectAsStateWithLifecycle()
    val smsBulkProgress by viewModel.smsBulkProgress.collectAsStateWithLifecycle()
    val pendingAccountSmsConsentPrompt by viewModel.pendingAccountSmsConsentPrompt.collectAsStateWithLifecycle()
    val memberAccountSmsEnabled by viewModel.memberAccountSmsEnabled.collectAsStateWithLifecycle()
    val societyMessages by viewModel.societyMessages.collectAsStateWithLifecycle()
    val inboxNotifications by viewModel.inboxNotifications.collectAsStateWithLifecycle()
    val deviceTokens by viewModel.deviceTokens.collectAsStateWithLifecycle()
    val deliveryStatuses by viewModel.deliveryStatuses.collectAsStateWithLifecycle()
    val fcmTokenRegistered by viewModel.fcmTokenRegistered.collectAsStateWithLifecycle()
    val unreadInboxCount by viewModel.unreadInboxMessageCount.collectAsStateWithLifecycle()
    val messagingAnalytics by viewModel.messagingAnalytics.collectAsStateWithLifecycle()
    val authSessionSummary by viewModel.authSessionSummary.collectAsStateWithLifecycle()
    val mediaPosts by viewModel.mediaPosts.collectAsStateWithLifecycle()
    val mediaComments by viewModel.mediaComments.collectAsStateWithLifecycle()
    val mediaUploadProgress by viewModel.mediaUploadProgress.collectAsStateWithLifecycle()
    val storageHealthStatus by viewModel.storageHealthStatus.collectAsStateWithLifecycle()
    val financialResetPreview by viewModel.financialResetPreview.collectAsStateWithLifecycle()
    val memberDeletionPreview by viewModel.memberDeletionPreview.collectAsStateWithLifecycle()
    val isLoadingDeletionPreview by viewModel.isLoadingDeletionPreview.collectAsStateWithLifecycle()
    val lastCleanupReport by viewModel.lastCleanupReport.collectAsStateWithLifecycle()
    val stats by viewModel.dashboardStats.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()

    val areas by viewModel.areas.collectAsStateWithLifecycle()
    val committeeMembers by viewModel.committeeMembers.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val welfareTransactions by viewModel.welfareTransactions.collectAsStateWithLifecycle()
    val bankAccounts by viewModel.bankAccounts.collectAsStateWithLifecycle()
    val bankTransactions by viewModel.bankTransactions.collectAsStateWithLifecycle()
    val staffSalaries by viewModel.staffSalaries.collectAsStateWithLifecycle()
    val financialAdjustments by viewModel.financialAdjustments.collectAsStateWithLifecycle()
    val pendingOperations by viewModel.pendingOperations.collectAsStateWithLifecycle()
    val syncIndicatorState by viewModel.syncIndicatorState.collectAsStateWithLifecycle()
    val pendingEntityIds by viewModel.pendingEntityIds.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()

    val payments by viewModel.payments.collectAsStateWithLifecycle()
    val finePayments by viewModel.finePayments.collectAsStateWithLifecycle()
    val memberLedgerEntries by viewModel.memberLedgerEntries.collectAsStateWithLifecycle()
    val savingsProfitPlans by viewModel.savingsProfitPlans.collectAsStateWithLifecycle()
    val memberPayableBreakdown by viewModel.memberPayableBreakdown.collectAsStateWithLifecycle()
    val eReceipts by viewModel.eReceipts.collectAsStateWithLifecycle()
    val nominees by viewModel.nominees.collectAsStateWithLifecycle()
    val adminNotifications by viewModel.adminNotifications.collectAsStateWithLifecycle()
    val unreadAdminNotificationCount by viewModel.unreadAdminNotificationCount.collectAsStateWithLifecycle()
    val adminNotificationPhone by viewModel.adminNotificationPhone.collectAsStateWithLifecycle()
    val adminTransactionAlerts by viewModel.adminTransactionAlerts.collectAsStateWithLifecycle()
    val adminPaymentSummary by viewModel.adminPaymentSummary.collectAsStateWithLifecycle()
    val gatewayAvailability by viewModel.gatewayAvailability.collectAsStateWithLifecycle()
    val isSubmittingPayment by viewModel.isSubmittingPayment.collectAsStateWithLifecycle()
    val lastPaymentInitResult by viewModel.lastPaymentInitResult.collectAsStateWithLifecycle()
    val lastPaymentVerifyResult by viewModel.lastPaymentVerifyResult.collectAsStateWithLifecycle()
    val directThreads by viewModel.directThreads.collectAsStateWithLifecycle()
    val activeDirectChatMemberId by viewModel.activeDirectChatMemberId.collectAsStateWithLifecycle()
    val activeChatMessages by viewModel.activeChatMessages.collectAsStateWithLifecycle()
    val directChatSending by viewModel.directChatSending.collectAsStateWithLifecycle()
    val totalUnreadDirectChats by viewModel.totalUnreadDirectMessagesForAdmin.collectAsStateWithLifecycle()
    val memberUnreadDirectChatCount by viewModel.memberUnreadDirectChatCount.collectAsStateWithLifecycle()
    val totalMemberMessageBadgeCount by viewModel.totalMemberMessageBadgeCount.collectAsStateWithLifecycle()
    val callSessions by viewModel.callSessions.collectAsStateWithLifecycle()
    val activeCallUiState by viewModel.activeCallUiState.collectAsStateWithLifecycle()
    val incomingRingingCall by viewModel.incomingRingingCall.collectAsStateWithLifecycle()

    var showAppInfoDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }

    // Automatic First-Open Notification Permission Popup (shown once; never nags after dismissal)
    var showFirstOpenNotifDialog by remember { mutableStateOf(false) }
    LaunchedEffect(accessState, notificationPromptHandled) {
        val readyForPrompt = accessState == UserAccessState.SUPER_ADMIN ||
            accessState == UserAccessState.ACTIVE_MEMBER ||
            accessState == UserAccessState.WAITING_HOMEPAGE_ACTIVATION
        if (readyForPrompt && !notificationPromptHandled && !isAppNotificationPermissionGranted(context)) {
            showFirstOpenNotifDialog = true
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAppForegrounded()
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val performSignOut: () -> Unit = {
        signOutUser(context = context, scope = scope)
    }

    if (showAppInfoDialog) {
        AppInfoDialog(
            settings = settings,
            isOnline = isOnline,
            pendingSyncCount = pendingSyncCount,
            lastSyncedTimeLabel = lastSyncedTimeLabel,
            onDismiss = { showAppInfoDialog = false }
        )
    }

    if (showHelpDialog) {
        HelpSupportDialog(
            settings = settings,
            onDismiss = { showHelpDialog = false }
        )
    }

    if (showFirstOpenNotifDialog) {
        FirstOpenNotificationPermissionDialog(
            onPermissionResult = { granted ->
                showFirstOpenNotifDialog = false
                onMarkNotificationPromptHandled()
                if (granted) {
                    viewModel.registerCurrentDeviceFcmToken(
                        isAdmin = accessState == UserAccessState.SUPER_ADMIN
                    )
                    scope.launch {
                        snackbarHostState.showSnackbar("নোটিফিকেশন সফলভাবে চালু হয়েছে!")
                    }
                }
            },
            onDismissNotNow = {
                showFirstOpenNotifDialog = false
                onMarkNotificationPromptHandled()
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
    AnimatedContent(
        targetState = accessState,
        transitionSpec = {
            fadeIn(animationSpec = tween(durationMillis = 360)) togetherWith
                fadeOut(animationSpec = tween(durationMillis = 280))
        },
        label = "access_state_fade_transition"
    ) { resolvedAccessState ->
    when (resolvedAccessState) {
        UserAccessState.LOADING -> {
            PremiumLoadingScreen(
                societyNameBn = settings.societyNameBn,
                societyNameEn = settings.societyNameEn,
                logoUri = settings.logoUri,
                loadingStage = loadingStage,
                isOnline = isOnline,
                signedInEmail = authSessionSummary.email
            )
        }

        UserAccessState.ERROR -> {
            PremiumLoadingScreen(
                societyNameBn = settings.societyNameBn,
                societyNameEn = settings.societyNameEn,
                logoUri = settings.logoUri,
                loadingStage = loadingStage,
                isOnline = isOnline,
                signedInEmail = authSessionSummary.email,
                errorMessage = errorBanner ?: "অনুগ্রহ করে ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।",
                onRetry = { viewModel.retryInitialization() },
                onSignOut = performSignOut
            )
        }

        UserAccessState.NEEDS_REGISTRATION -> {
            MemberProfileMissingScreen(
                settings = settings,
                email = authSessionSummary.email,
                diagnostic = memberGateDiagnostic,
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.retryInitialization() },
                onApplyAsMember = { viewModel.openMemberApplicationForm() },
                onSignOut = performSignOut
            )
        }

        UserAccessState.MEMBER_APPLICATION_FORM -> {
            GoogleMemberApplicationFormScreen(
                settings = settings,
                email = authSessionSummary.email,
                displayName = authSessionSummary.displayName.ifBlank { viewModel.currentUserDisplayName ?: "" },
                isSubmitting = applicationSubmitBusy,
                onSubmit = viewModel::submitGoogleMemberApplication,
                onCancel = { viewModel.closeMemberApplicationForm() },
                onSignOut = performSignOut
            )
        }

        UserAccessState.PENDING_APPROVAL -> {
            MemberStatusNoticeScreen(
                member = currentMember,
                isPending = true,
                settings = settings,
                onSignOut = performSignOut,
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.refreshAllData() },
                application = ownMemberApplication
            )
        }

        UserAccessState.APPLICATION_REJECTED -> {
            MemberStatusNoticeScreen(
                member = currentMember,
                isPending = false,
                settings = settings,
                onSignOut = performSignOut,
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.refreshAllData() },
                application = ownMemberApplication,
                isRejected = true,
                onReapply = { viewModel.openMemberApplicationForm() }
            )
        }

        UserAccessState.ACCOUNT_INACTIVE -> {
            MemberStatusNoticeScreen(
                member = currentMember,
                isPending = false,
                settings = settings,
                onSignOut = performSignOut,
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.refreshAllData() },
                application = ownMemberApplication
            )
        }

        UserAccessState.WAITING_HOMEPAGE_ACTIVATION -> {
            WaitingForActivationScreen(
                member = currentMember,
                settings = settings,
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.refreshAllData() },
                onSignOut = performSignOut
            )
        }

        UserAccessState.SUPER_ADMIN -> {
            var currentDest by remember { mutableStateOf(AdminDest.DASHBOARD) }
            var selectedMemberIdForDetail by remember { mutableStateOf<String?>(null) }
            var ledgerInitialMemberId by remember { mutableStateOf<String?>(null) }
            var auditSyncInitialTab by remember { mutableIntStateOf(0) }
            var openAddMemberFlag by remember { mutableStateOf(false) }
            var openDepositFlag by remember { mutableStateOf(false) }
            var openWithdrawalFlag by remember { mutableStateOf(false) }
            var openLoanCreateFlag by remember { mutableStateOf(false) }
            var openLoanInstallmentFlag by remember { mutableStateOf(false) }
            var openAddExpenseFlag by remember { mutableStateOf(false) }
            var openCreateFdrFlag by remember { mutableStateOf(false) }
            var openUploadMediaFlag by remember { mutableStateOf(false) }
            var adminFdrRequestedTab by remember { mutableStateOf<Int?>(null) }
            var adminChatInitialMemberId by remember { mutableStateOf<String?>(null) }
            var directSmsInitialTab by remember { mutableStateOf<Int?>(null) }
            var notiInitialTab by remember { mutableIntStateOf(0) }
            var adminPanelState by remember { mutableStateOf(BottomNavPanelState.COLLAPSED) }
            val drawerState = rememberDrawerState(DrawerValue.Closed)

            LaunchedEffect(currentDest) {
                viewModel.ensureAdminSecondaryStreams(currentDest.name)
                if (currentDest != AdminDest.INTERNET_MESSAGING) {
                    viewModel.closeDirectChat()
                }
            }

            LaunchedEffect(pendingDeepLink) {
                val dl = pendingDeepLink ?: return@LaunchedEffect
                if (dl.notificationId.isNotBlank()) {
                    viewModel.markAdminNotificationRead(dl.notificationId)
                }
                selectedMemberIdForDetail = null
                currentDest = when (dl.targetType.uppercase()) {
                    "SAVINGS", "SAVINGS_DEPOSIT", "SAVINGS_WITHDRAWAL" -> AdminDest.SAVINGS
                    "LOAN", "LOAN_APPLICATION" -> AdminDest.LOANS
                    "MEDIA_COMMENT", "COMMENT_REPLY", "MEDIA" -> AdminDest.MEDIA_GALLERY
                    "PAYMENT", "PAYMENT_REQUEST", "PAYMENT_SUCCESS" -> AdminDest.ONLINE_PAYMENTS
                    "MEMBER_APPLICATION", "MEMBER_REQUEST", "PASSWORD_RESET", "SUPPORT" -> AdminDest.REQUESTS
                    "MEMBER", "PROFILE_UPDATE" -> AdminDest.MEMBERS
                    "SAVINGS_PLAN", "SAVINGS_PROFIT_PLAN" -> AdminDest.SAVINGS_CALCULATOR
                    "FDR_OFFER", "FDR_OFFER_INTEREST" -> {
                        adminFdrRequestedTab = 0
                        AdminDest.FDR
                    }
                    "DIRECT_CHAT", "DIRECT_MESSAGE" -> {
                        adminChatInitialMemberId = dl.targetId.takeIf { it.isNotBlank() }
                        AdminDest.INTERNET_MESSAGING
                    }
                    "INCOMING_CALL" -> {
                        viewModel.openIncomingCallById(dl.targetId)
                        AdminDest.CALL_HISTORY
                    }
                    "CALL_HISTORY", "MISSED_CALL", "CALL_SESSION" -> AdminDest.CALL_HISTORY
                    else -> AdminDest.ADMIN_NOTIFICATIONS
                }
                onConsumePendingDeepLink()
            }

            BackHandler(enabled = selectedMemberIdForDetail != null || currentDest != AdminDest.DASHBOARD) {
                if (selectedMemberIdForDetail != null) {
                    selectedMemberIdForDetail = null
                } else {
                    currentDest = AdminDest.DASHBOARD
                }
            }

            // Show immediate honest post-deletion verification report after member cascade deletion
            val activeCleanupReport = lastCleanupReport
            if (activeCleanupReport != null && currentDest != AdminDest.SETTINGS) {
                AlertDialog(
                    onDismissRequest = { viewModel.dismissCleanupReport() },
                    title = {
                        Text(
                            text = activeCleanupReport.operationTitle,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(activeCleanupReport.summaryMessage, style = MaterialTheme.typography.bodyMedium)
                            if (activeCleanupReport.deletedByCollection.isNotEmpty()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Text(
                                    text = "মুছে ফেলা রেকর্ডের বিবরণ:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                activeCleanupReport.deletedByCollection.forEach { (col, count) ->
                                    Text("• $col: ${BengaliFormatters.formatCount(count)}টি", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (activeCleanupReport.remainingDetails.isNotEmpty()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Text(
                                    text = "অবশিষ্ট রেকর্ড (সতর্কতা):",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                                activeCleanupReport.remainingDetails.forEach { rem ->
                                    Text("• $rem", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                            if (activeCleanupReport.failedCollections.isNotEmpty()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                activeCleanupReport.failedCollections.forEach { err ->
                                    Text("• ত্রুটি: $err", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(onClick = { viewModel.dismissCleanupReport() }) {
                            Text("ঠিক আছে")
                        }
                    }
                )
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWide = maxWidth >= 840.dp

                val renderAdminContent: @Composable (Modifier) -> Unit = { contentModifier ->
                    Column(modifier = contentModifier.fillMaxSize()) {
                        OfflineSyncStatusBanner(
                            isOnline = isOnline,
                            isRefreshing = isRefreshing,
                            lastSyncedTimeLabel = lastSyncedTimeLabel,
                            pendingSyncCount = pendingSyncCount,
                            syncIndicatorState = syncIndicatorState,
                            onRetrySync = {
                                if (pendingSyncCount > 0) viewModel.syncAllPendingNow()
                                else viewModel.refreshAllData(currentDest.titleBn)
                            },
                            onOpenSyncQueue = {
                                selectedMemberIdForDetail = null
                                auditSyncInitialTab = 1
                                currentDest = AdminDest.AUDIT_SYNC
                            }
                        )
                        if (isBusy) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        if (errorBanner != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth().testTag("admin_error_banner")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = errorBanner!!,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        if (isQuotaExceeded) {
                                            Text(
                                                text = "পূর্বের লেনদেন ও ক্যাশ করা তথ্য নিরাপদে সংরক্ষিত আছে।",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = { viewModel.refreshAllData(currentDest.titleBn) },
                                        modifier = Modifier.testTag("admin_error_retry_btn")
                                    ) {
                                        Text("আবার চেষ্টা")
                                    }
                                    TextButton(onClick = { viewModel.dismissError() }) {
                                        Text("বন্ধ")
                                    }
                                }
                            }
                        }

                        PullToRefreshBox(
                            isRefreshing = isRefreshing,
                            onRefresh = { viewModel.refreshAllData(currentDest.titleBn) },
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                        val detailMember = selectedMemberIdForDetail?.let { targetId ->
                            members.firstOrNull { it.id == targetId }
                        }
                        if (detailMember != null) {
                            val adminUidSet = remember(admins) { admins.map { it.uid }.toSet() }
                            val isDetailAdmin = detailMember.role.equals("SUPER_ADMIN", ignoreCase = true) || detailMember.userId in adminUidSet
                            val isDetailSelf = detailMember.userId == viewModel.currentUserId || detailMember.id == viewModel.currentUserId
                            val otherMemberEmails = remember(members, detailMember.id) {
                                members.filter { it.id != detailMember.id }
                                    .mapNotNull {
                                        it.normalizedEmail.ifBlank {
                                            com.example.util.PhoneAndInputValidator.normalizeEmail(it.email)
                                        }.takeIf { e -> e.isNotBlank() }
                                    }
                                    .toSet()
                            }
                            MemberDetailProfileScreen(
                                member = detailMember,
                                settings = settings,
                                areas = areas,
                                isAdminUser = isDetailAdmin,
                                isSelf = isDetailSelf,
                                isPendingLocalSync = detailMember.id in pendingEntityIds,
                                savings = savings,
                                loans = loans,
                                repayments = repayments,
                                fdrAccounts = fdrAccounts,
                                adjustments = financialAdjustments,
                                onBack = { selectedMemberIdForDetail = null },
                                onUpdateSection = viewModel::updateMemberSectionOfflineAware,
                                onSetLoginAccess = viewModel::setMemberLoginAccess,
                                onToggleComments = viewModel::setMemberCommentsDisabled,
                                onToggleAdmin = viewModel::toggleMemberAdmin,
                                onSetPermissions = viewModel::setMemberPermissionsOfflineAware,
                                onCreateAdjustment = viewModel::createFinancialAdjustmentOfflineAware,
                                finePayments = finePayments,
                                onUpdatePayableSettings = viewModel::adminUpdateMemberPayableSettings,
                                onUpdateOrRenewValidity = { m, act, vType, dur, start, exp, note, reactivate ->
                                    viewModel.updateOrRenewMemberValidity(
                                        member = m,
                                        actionType = act,
                                        validityType = vType,
                                        durationValue = dur,
                                        startDate = start,
                                        customExpiryDate = exp,
                                        notes = note,
                                        reactivateIfExpired = reactivate
                                    )
                                },
                                onTemporarilyDeactivateExpired = viewModel::temporarilyDeactivateExpiredMember,
                                onOpenMoneyLedger = { m ->
                                    ledgerInitialMemberId = m.id
                                    selectedMemberIdForDetail = null
                                    currentDest = AdminDest.MONEY_LEDGER
                                },
                                onMessageMember = { m ->
                                    adminChatInitialMemberId = m.id
                                    selectedMemberIdForDetail = null
                                    currentDest = AdminDest.INTERNET_MESSAGING
                                },
                                otherMemberEmails = otherMemberEmails,
                                onStartOnlineCall = viewModel::startOnlineCall
                            )
                        } else {
                        AnimatedContent(
                            targetState = currentDest,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(durationMillis = 180)) togetherWith
                                    fadeOut(animationSpec = tween(durationMillis = 130))
                            },
                            label = "admin_dest_transition"
                        ) { activeDest ->
                        when (activeDest) {
                            AdminDest.DASHBOARD -> AdminDashboardScreen(
                                settings = settings,
                                stats = stats,
                                recentMembers = members.filter { !it.role.equals("SUPER_ADMIN", ignoreCase = true) },
                                recentTransactions = savings,
                                recentUpdates = updates,
                                pendingRequests = requests.filter { it.status == "PENDING" },
                                unreadNotifications = unreadCount,
                                isDarkMode = isDarkMode,
                                onToggleDarkMode = { onSetDarkMode(!isDarkMode) },
                                onNavigateMembers = { openAdd ->
                                    openAddMemberFlag = openAdd
                                    currentDest = AdminDest.MEMBERS
                                },
                                onNavigateSavings = { openDep ->
                                    openDepositFlag = openDep
                                    currentDest = AdminDest.SAVINGS
                                },
                                onNavigateLoans = { currentDest = AdminDest.LOANS },
                                onNavigateExpenses = { openExp ->
                                    openAddExpenseFlag = openExp
                                    currentDest = AdminDest.EXPENSES
                                },
                                onNavigateRequests = { currentDest = AdminDest.REQUESTS },
                                onNavigateReports = { currentDest = AdminDest.REPORTS },
                                onNavigateNotifications = { tab ->
                                    notiInitialTab = tab
                                    currentDest = AdminDest.NOTIFICATIONS
                                },
                                onNavigateSettings = { currentDest = AdminDest.SETTINGS },
                                fdrStats = fdrStats,
                                onNavigateFdr = { openCreate ->
                                    openCreateFdrFlag = openCreate
                                    currentDest = AdminDest.FDR
                                },
                                smsHistoryCount = smsHistory.size,
                                onNavigateDirectSms = { currentDest = AdminDest.DIRECT_SMS },
                                internetMessagesCount = societyMessages.size,
                                registeredDevicesCount = messagingAnalytics.activeRegisteredDevices,
                                unreadDirectChatsCount = totalUnreadDirectChats,
                                onNavigateInternetMessaging = { currentDest = AdminDest.INTERNET_MESSAGING },
                                mediaPostsCount = mediaPosts.size,
                                publishedMediaCount = mediaPosts.count { it.published },
                                draftMediaCount = mediaPosts.count { !it.published },
                                onNavigateMediaGallery = { openUpload ->
                                    openUploadMediaFlag = openUpload
                                    currentDest = AdminDest.MEDIA_GALLERY
                                },
                                isRefreshing = isRefreshing,
                                lastSyncedTimeLabel = lastSyncedTimeLabel,
                                onRefresh = { viewModel.refreshAllData("ড্যাশবোর্ড") },
                                isBusy = isBusy,
                                onSetMemberHomepageEnabled = viewModel::setMemberHomepageEnabled,
                                syncIndicatorState = syncIndicatorState,
                                pendingSyncCount = pendingSyncCount,
                                onNavigateCommittee = { currentDest = AdminDest.COMMITTEE },
                                onNavigateUserManagement = { currentDest = AdminDest.USER_MANAGEMENT },
                                onNavigateAreas = { currentDest = AdminDest.AREAS },
                                onNavigateProducts = { currentDest = AdminDest.PRODUCTS },
                                onNavigateAccounts = { currentDest = AdminDest.ACCOUNTS },
                                onNavigateWelfare = { currentDest = AdminDest.WELFARE_FUND },
                                onNavigateBanking = { currentDest = AdminDest.BANKING },
                                onNavigateSalaries = { currentDest = AdminDest.STAFF_SALARIES },
                                onNavigateBranding = { currentDest = AdminDest.APP_BRANDING },
                                onNavigateAuditSync = {
                                    auditSyncInitialTab = 1
                                    currentDest = AdminDest.AUDIT_SYNC
                                },
                                unreadAdminNotifications = unreadAdminNotificationCount,
                                pendingPaymentsCount = adminPaymentSummary.pendingCount,
                                onNavigateAdminNotifications = { currentDest = AdminDest.ADMIN_NOTIFICATIONS },
                                onNavigateOnlinePayments = { currentDest = AdminDest.ONLINE_PAYMENTS },
                                onNavigateEReceipts = { currentDest = AdminDest.E_RECEIPTS },
                                onNavigatePolicyNominee = { currentDest = AdminDest.POLICY_NOMINEE },
                                onNavigateSavingsWithdrawal = {
                                    openWithdrawalFlag = true
                                    currentDest = AdminDest.SAVINGS
                                },
                                onNavigateLoanCreate = {
                                    openLoanCreateFlag = true
                                    currentDest = AdminDest.LOANS
                                },
                                onNavigateLoanInstallment = {
                                    openLoanInstallmentFlag = true
                                    currentDest = AdminDest.LOANS
                                },
                                onNavigateMoneyLedger = {
                                    ledgerInitialMemberId = null
                                    currentDest = AdminDest.MONEY_LEDGER
                                },
                                onNavigateSavingsCalculator = {
                                    currentDest = AdminDest.SAVINGS_CALCULATOR
                                },
                                onOpenHelp = { showHelpDialog = true },
                                onOpenAppInfo = { showAppInfoDialog = true },
                                onSignOut = performSignOut,
                                missedCallsCount = callSessions.count { it.status == "MISSED" },
                                onNavigateCallHistory = { currentDest = AdminDest.CALL_HISTORY }
                            )

                            AdminDest.COMMITTEE -> CommitteeScreen(
                                committeeMembers = committeeMembers,
                                members = members,
                                onUpsertCommittee = viewModel::upsertCommitteeOfflineAware,
                                onDeleteCommittee = viewModel::deleteCommitteeOfflineAware
                            )

                            AdminDest.USER_MANAGEMENT -> UserPermissionsScreen(
                                members = members,
                                admins = admins,
                                currentUserId = viewModel.currentUserId,
                                onSetLoginAccess = viewModel::setMemberLoginAccess,
                                onToggleComments = viewModel::setMemberCommentsDisabled,
                                onToggleAdmin = viewModel::toggleMemberAdmin,
                                onSetPermissions = viewModel::setMemberPermissionsOfflineAware,
                                onOpenMemberDetail = { m -> selectedMemberIdForDetail = m.id }
                            )

                            AdminDest.AREAS -> AreasScreen(
                                areas = areas,
                                members = members,
                                currencySymbol = settings.currencySymbol,
                                pendingEntityIds = pendingEntityIds,
                                onUpsertArea = viewModel::upsertAreaOfflineAware,
                                onDeleteArea = viewModel::deleteAreaOfflineAware,
                                onAssignMemberToArea = viewModel::assignMemberToAreaOfflineAware,
                                onOpenMemberDetail = { m -> selectedMemberIdForDetail = m.id }
                            )

                            AdminDest.MEMBERS -> MembersScreen(
                                members = members,
                                admins = admins,
                                currentUserId = viewModel.currentUserId,
                                currencySymbol = settings.currencySymbol,
                                openAddImmediately = openAddMemberFlag,
                                onConsumeOpenAdd = { openAddMemberFlag = false },
                                areas = areas,
                                pendingEntityIds = pendingEntityIds,
                                onOpenMemberDetail = { m -> selectedMemberIdForDetail = m.id },
                                onCreateMemberByAdmin = viewModel::createMemberByAdmin,
                                onCreateMemberFull = { name, nameEn, code, email, phone, fatherName, motherName, dob, gender, bloodGroup, occupation, nid, presentAddr, permAddr, areaId, areaName, joinDate, accNo, admFee, initDep, status, notes, photoUri, vType, vDur, vStart, vExpiry ->
                                    viewModel.createMemberFull(
                                        name = name,
                                        nameEn = nameEn,
                                        customMemberCode = code,
                                        email = email,
                                        phone = phone,
                                        fatherName = fatherName,
                                        motherName = motherName,
                                        dateOfBirth = dob,
                                        gender = gender,
                                        bloodGroup = bloodGroup,
                                        occupation = occupation,
                                        nidNumber = nid,
                                        presentAddress = presentAddr,
                                        permanentAddress = permAddr,
                                        areaId = areaId,
                                        areaName = areaName,
                                        joiningDate = joinDate,
                                        accountNumber = accNo,
                                        admissionFee = admFee,
                                        initialDeposit = initDep,
                                        status = status,
                                        notes = notes,
                                        photoUri = photoUri,
                                        membershipValidityType = vType,
                                        membershipDurationValue = vDur,
                                        membershipStartDate = vStart,
                                        membershipExpiryDate = vExpiry
                                    )
                                },
                                onSetMemberLoginAccess = viewModel::setMemberLoginAccess,
                                onUpdateMember = viewModel::updateMember,
                                onChangeStatus = viewModel::changeMemberStatus,
                                onToggleAdmin = viewModel::toggleMemberAdmin,
                                onDeleteMember = viewModel::deleteMember,
                                onToggleMemberComments = viewModel::setMemberCommentsDisabled,
                                onUpdateOrRenewValidity = { m, act, vType, dur, start, exp, note, reactivate ->
                                    viewModel.updateOrRenewMemberValidity(
                                        member = m,
                                        actionType = act,
                                        validityType = vType,
                                        durationValue = dur,
                                        startDate = start,
                                        customExpiryDate = exp,
                                        notes = note,
                                        reactivateIfExpired = reactivate
                                    )
                                },
                                onTemporarilyDeactivateExpired = viewModel::temporarilyDeactivateExpiredMember,
                                memberDeletionPreview = memberDeletionPreview,
                                isLoadingDeletionPreview = isLoadingDeletionPreview,
                                onRequestMemberDeletionPreview = viewModel::loadMemberDeletionPreview,
                                onClearMemberDeletionPreview = viewModel::clearMemberDeletionPreview,
                                smsHistory = smsHistory,
                                onRetryWelcomeSms = { rec ->
                                    val defaultSim = availableSims.firstOrNull { it.isDefault }
                                        ?: availableSims.firstOrNull()
                                        ?: SimCardInfo()
                                    viewModel.retryFailedSms(rec, defaultSim)
                                },
                                onOpenSmsHistory = {
                                    directSmsInitialTab = 1
                                    currentDest = AdminDest.DIRECT_SMS
                                }
                            )

                            AdminDest.PRODUCTS -> ProductsScreen(
                                products = products,
                                currencySymbol = settings.currencySymbol,
                                onUpsertProduct = viewModel::upsertProductOfflineAware,
                                onDeleteProduct = viewModel::deleteProductOfflineAware
                            )

                            AdminDest.ACCOUNTS -> AccountsSummaryScreen(
                                stats = stats,
                                savings = savings,
                                loans = loans,
                                repayments = repayments,
                                fdrAccounts = fdrAccounts,
                                expenses = expenses,
                                welfareTransactions = welfareTransactions,
                                bankAccounts = bankAccounts,
                                staffSalaries = staffSalaries,
                                currencySymbol = settings.currencySymbol,
                                onNavigateBanking = { currentDest = AdminDest.BANKING },
                                onNavigateWelfare = { currentDest = AdminDest.WELFARE_FUND },
                                onNavigateExpenses = { currentDest = AdminDest.EXPENSES },
                                onNavigateSalaries = { currentDest = AdminDest.STAFF_SALARIES },
                                onNavigateReports = { currentDest = AdminDest.REPORTS }
                            )

                            AdminDest.WELFARE_FUND -> WelfareFundScreen(
                                transactions = welfareTransactions,
                                members = members,
                                currencySymbol = settings.currencySymbol,
                                onUpsertWelfare = viewModel::upsertWelfareOfflineAware,
                                onDeleteWelfare = viewModel::deleteWelfareOfflineAware
                            )

                            AdminDest.BANKING -> BankingScreen(
                                bankAccounts = bankAccounts,
                                bankTransactions = bankTransactions,
                                currencySymbol = settings.currencySymbol,
                                onUpsertAccount = viewModel::upsertBankAccountOfflineAware,
                                onDeleteAccount = viewModel::deleteBankAccountOfflineAware,
                                onRecordTransaction = viewModel::recordBankTransactionOfflineAware,
                                onDeleteTransaction = viewModel::deleteBankTransactionOfflineAware
                            )

                            AdminDest.STAFF_SALARIES -> StaffSalariesScreen(
                                salaries = staffSalaries,
                                currencySymbol = settings.currencySymbol,
                                onUpsertSalary = viewModel::upsertStaffSalaryOfflineAware,
                                onDeleteSalary = viewModel::deleteStaffSalaryOfflineAware
                            )

                            AdminDest.SAVINGS -> SavingsScreen(
                                settings = settings,
                                members = members,
                                transactions = savings,
                                isAdmin = true,
                                isBusy = isBusy,
                                loans = loans,
                                onNavigateLoans = { currentDest = AdminDest.LOANS },
                                openDepositImmediately = openDepositFlag,
                                onConsumeOpenDeposit = { openDepositFlag = false },
                                openWithdrawalImmediately = openWithdrawalFlag,
                                onConsumeOpenWithdrawal = { openWithdrawalFlag = false },
                                onRecordTransaction = { member, type, amount, paymentMethod, depositDate, description, customCode, savingsType, durationCount, startDate, endDate, onResult ->
                                    viewModel.recordSavings(
                                        member = member,
                                        type = type,
                                        amount = amount,
                                        paymentMethod = paymentMethod,
                                        depositDate = depositDate,
                                        description = description,
                                        customTransactionCode = customCode,
                                        savingsType = savingsType,
                                        durationCount = durationCount,
                                        startDate = startDate,
                                        endDate = endDate,
                                        onResult = onResult
                                    )
                                },
                                onEditTransaction = { existingTx, newMember, newType, newAmount, newMethod, newDate, newCode, newDesc, newSavingsType, newDurationCount, newStartDate, newEndDate, onResult ->
                                    viewModel.editSavingsTransactionByAdmin(
                                        existingTx = existingTx,
                                        newMember = newMember,
                                        newType = newType,
                                        newAmount = newAmount,
                                        newPaymentMethod = newMethod,
                                        newDepositDate = newDate,
                                        newTransactionCode = newCode,
                                        newDescription = newDesc,
                                        newSavingsType = newSavingsType,
                                        newDurationCount = newDurationCount,
                                        newStartDate = newStartDate,
                                        newEndDate = newEndDate,
                                        onResult = onResult
                                    )
                                },
                                onDeleteTransaction = viewModel::deleteSavingsTransactionByAdmin,
                                onReverseOnlineTransaction = viewModel::reverseOnlineSavingsTransactionByAdmin,
                                onExportMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )

                            AdminDest.ONLINE_PAYMENTS -> AdminPaymentManagementScreen(
                                settings = settings,
                                payments = payments,
                                summary = adminPaymentSummary,
                                isBusy = isBusy,
                                onReviewPayment = viewModel::reviewPaymentByAdmin
                            )

                            AdminDest.LOANS -> LoansScreen(
                                settings = settings,
                                members = members,
                                currentMember = currentMember,
                                loans = loans,
                                repayments = repayments,
                                isAdmin = true,
                                isBusy = isBusy,
                                onCreateLoan = { m, p, r, d, purpose, remarks, st, policyNo, disbMethod, disbRef, disbDate, endDate, disbRemarks, onResult ->
                                    viewModel.createLoan(
                                        member = m,
                                        principalAmount = p,
                                        interestRate = r,
                                        durationMonths = d,
                                        purpose = purpose,
                                        remarks = remarks,
                                        initialStatus = st,
                                        isAdminCreating = true,
                                        policyNumber = policyNo,
                                        disbursementMethod = disbMethod,
                                        disbursementReference = disbRef,
                                        disbursementDate = disbDate,
                                        endDate = endDate,
                                        disbursementRemarks = disbRemarks,
                                        onResult = onResult
                                    )
                                },
                                onUpdateLoanStatus = viewModel::updateLoanStatus,
                                onRecordRepayment = viewModel::recordLoanRepayment,
                                onNavigateSavings = { currentDest = AdminDest.SAVINGS },
                                openCreateImmediately = openLoanCreateFlag,
                                onConsumeOpenCreate = { openLoanCreateFlag = false },
                                openRepaymentImmediately = openLoanInstallmentFlag,
                                onConsumeOpenRepayment = { openLoanInstallmentFlag = false },
                                onUpdateLoanInstallment = viewModel::updateLoanInstallmentByAdmin,
                                onEditLoan = viewModel::editLoanByAdmin,
                                onDeleteLoan = viewModel::deleteLoanByAdmin,
                                onCancelLoanSafely = viewModel::cancelLoanSafelyByAdmin
                            )

                            AdminDest.E_RECEIPTS -> EReceiptPortalScreen(
                                settings = settings,
                                receipts = eReceipts,
                                members = members.filter { !it.role.equals("SUPER_ADMIN", ignoreCase = true) },
                                isAdmin = true,
                                onCreateOtherReceipt = viewModel::createOtherEReceipt,
                                onExportMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )

                            AdminDest.POLICY_NOMINEE -> PolicyAndNomineeScreen(
                                settings = settings,
                                members = members,
                                currentMember = currentMember,
                                loans = loans,
                                nominees = nominees,
                                eReceipts = eReceipts,
                                isAdmin = true,
                                isBusy = isBusy,
                                onAssignPolicy = viewModel::assignMemberPolicy,
                                onUpsertNominee = viewModel::upsertNomineeWithPhoto,
                                onDeleteNominee = viewModel::deleteNominee,
                                onExportFeedback = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )

                            AdminDest.FDR -> FdrAdminScreen(
                                settings = settings,
                                members = members,
                                fdrAccounts = fdrAccounts,
                                fdrStats = fdrStats,
                                isBusy = isBusy,
                                openCreateImmediately = openCreateFdrFlag,
                                onConsumeOpenCreate = { openCreateFdrFlag = false },
                                onCreateFdr = viewModel::createFdrAccount,
                                onUpdateFdrNotes = viewModel::updateFdrPermittedInfo,
                                onCloseOrCancelFdr = viewModel::closeOrCancelFdr,
                                onExportFeedback = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                                areas = areas,
                                fdrOffers = fdrOffers,
                                fdrOfferInterests = fdrOfferInterests,
                                initialTab = adminFdrRequestedTab,
                                onConsumeInitialTab = { adminFdrRequestedTab = null },
                                onUpsertFdrOffer = viewModel::upsertFdrOfferByAdmin,
                                onSetFdrOfferStatus = viewModel::setFdrOfferStatusByAdmin,
                                onDeleteFdrOffer = viewModel::deleteFdrOfferByAdmin,
                                onReviewOfferInterest = viewModel::reviewFdrOfferInterestByAdmin,
                                onApproveInterestAndCreateFdr = viewModel::approveInterestAndCreateFdrAccount
                            )

                            AdminDest.DIRECT_SMS -> DirectSmsScreen(
                                settings = settings,
                                members = smsSelectableMembers,
                                availableSims = availableSims,
                                smsHistory = smsHistory,
                                bulkProgress = smsBulkProgress,
                                initialTab = directSmsInitialTab,
                                onConsumeInitialTab = { directSmsInitialTab = null },
                                onRefreshSims = viewModel::refreshSimCards,
                                onSendSmsBatch = viewModel::dispatchDirectSmsBatch,
                                onRetryFailedSms = viewModel::retryFailedSms,
                                onCancelBulkSms = viewModel::cancelRemainingBulkSms,
                                onSyncNow = viewModel::syncUnsyncedSmsLogsNow
                            )

                            AdminDest.INTERNET_MESSAGING -> InternetMessagingAdminScreen(
                                settings = settings,
                                members = members,
                                societyMessages = societyMessages,
                                inboxNotifications = inboxNotifications,
                                deliveryStatuses = deliveryStatuses,
                                deviceTokens = deviceTokens,
                                analytics = messagingAnalytics,
                                availableSims = availableSims,
                                smsBulkProgress = smsBulkProgress,
                                isBusy = isBusy,
                                onRefreshSims = viewModel::refreshSimCards,
                                onCancelBulkSms = viewModel::cancelRemainingBulkSms,
                                onSendCombinedMessage = viewModel::sendCombinedMessage,
                                directThreads = directThreads,
                                activeChatMemberId = activeDirectChatMemberId,
                                activeChatMessages = activeChatMessages,
                                isSendingDirectChat = directChatSending,
                                totalUnreadDirectChats = totalUnreadDirectChats,
                                initialChatMemberId = adminChatInitialMemberId,
                                onConsumeInitialChatMemberId = { adminChatInitialMemberId = null },
                                onOpenDirectChat = viewModel::openDirectChat,
                                onCloseDirectChat = viewModel::closeDirectChat,
                                onSendDirectChatMessage = viewModel::sendDirectChatMessage,
                                onStartOnlineCall = viewModel::startOnlineCall
                            )

                            AdminDest.CALL_HISTORY -> {
                                var dialTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) }
                                CallHistoryScreen(
                                    callSessions = callSessions,
                                    members = members,
                                    settings = settings,
                                    isAdmin = true,
                                    onStartOnlineCall = viewModel::startOnlineCall,
                                    onDialOfflinePhone = { name, role, phone ->
                                        dialTarget = Triple(name, role, phone)
                                    },
                                    onOpenDirectChat = { m ->
                                        adminChatInitialMemberId = m.id
                                        currentDest = AdminDest.INTERNET_MESSAGING
                                    }
                                )
                                dialTarget?.let { (name, role, phone) ->
                                    DialConfirmationDialog(
                                        recipientName = name,
                                        recipientRoleLabel = role,
                                        phoneNumber = phone,
                                        onDismiss = { dialTarget = null },
                                        onConfirmCall = { sanitized ->
                                            dialTarget = null
                                            launchPhoneDialer(context, sanitized) { err ->
                                                Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    )
                                }
                            }

                            AdminDest.MEDIA_GALLERY -> AdminMediaGalleryScreen(
                                mediaPosts = mediaPosts,
                                members = members,
                                uploadProgress = mediaUploadProgress,
                                isBusy = isBusy,
                                openUploadImmediately = openUploadMediaFlag,
                                onConsumeOpenUpload = { openUploadMediaFlag = false },
                                onUploadAndSave = viewModel::uploadAndSaveMediaPost,
                                onEditPost = viewModel::editMediaPost,
                                onTogglePinned = viewModel::toggleMediaPostPinned,
                                onTogglePublished = viewModel::toggleMediaPostPublished,
                                onDeletePost = viewModel::deleteMediaPost,
                                currentUserId = viewModel.currentUserId,
                                mediaComments = mediaComments,
                                globalCommentsEnabled = settings.mediaCommentsEnabled,
                                onToggleGlobalComments = viewModel::setGlobalMediaCommentsEnabled,
                                onAddComment = viewModel::addMediaComment,
                                onEditComment = viewModel::editMediaComment,
                                onDeleteComment = viewModel::deleteMediaComment,
                                onToggleMemberMute = viewModel::setMemberCommentsDisabled,
                                storageHealthStatus = storageHealthStatus,
                                onCheckStorageHealth = viewModel::checkFirebaseStorageHealth
                            )

                            AdminDest.EXPENSES -> ExpensesScreen(
                                expenses = expenses,
                                currencySymbol = settings.currencySymbol,
                                openAddImmediately = openAddExpenseFlag,
                                onConsumeOpenAdd = { openAddExpenseFlag = false },
                                onAddExpense = viewModel::addExpense,
                                onAddIncomeOrExpense = viewModel::addIncomeOrExpense,
                                onDeleteExpense = viewModel::deleteExpense
                            )

                            AdminDest.REQUESTS -> RequestsScreen(
                                settings = settings,
                                currentMember = currentMember,
                                requests = requests,
                                isAdmin = true,
                                members = members,
                                memberApplications = memberApplications,
                                onSubmitRequest = viewModel::submitMemberRequest,
                                onReviewRequest = viewModel::reviewMemberRequest,
                                onChangeMemberStatus = viewModel::changeMemberStatus,
                                onApproveMemberApplication = viewModel::approveMemberApplication,
                                onRejectMemberApplication = viewModel::rejectMemberApplication,
                                smsHistory = smsHistory,
                                onRetryWelcomeSms = { rec ->
                                    val defaultSim = availableSims.firstOrNull { it.isDefault }
                                        ?: availableSims.firstOrNull()
                                        ?: SimCardInfo()
                                    viewModel.retryFailedSms(rec, defaultSim)
                                },
                                onOpenSmsHistory = {
                                    directSmsInitialTab = 1
                                    currentDest = AdminDest.DIRECT_SMS
                                }
                            )

                            AdminDest.MONEY_LEDGER -> MoneyLedgerScreen(
                                settings = settings,
                                isAdmin = true,
                                isBusy = isBusy,
                                members = members,
                                currentMember = currentMember,
                                initialMemberId = ledgerInitialMemberId,
                                savings = savings,
                                loans = loans,
                                repayments = repayments,
                                adjustments = financialAdjustments,
                                finePayments = finePayments,
                                customEntries = memberLedgerEntries,
                                activityLogs = activityLogs,
                                onRecordSavings = { member, type, amount, paymentMethod, depositDate, description, customCode, savingsType, durationCount, startDate, endDate ->
                                    viewModel.recordSavings(
                                        member = member,
                                        type = type,
                                        amount = amount,
                                        paymentMethod = paymentMethod,
                                        depositDate = depositDate,
                                        description = description,
                                        customTransactionCode = customCode,
                                        savingsType = savingsType,
                                        durationCount = durationCount,
                                        startDate = startDate,
                                        endDate = endDate
                                    )
                                },
                                onRecordRepayment = viewModel::recordLoanRepayment,
                                onUpsertCustomEntry = viewModel::upsertMemberLedgerEntryByAdmin,
                                onDeleteCustomEntry = viewModel::deleteMemberLedgerEntryByAdmin,
                                onEditSavings = { existingTx, newMember, newType, newAmount, newMethod, newDate, newCode, newDesc, newSavingsType, newDurationCount, newStartDate, newEndDate, onResult ->
                                    viewModel.editSavingsTransactionByAdmin(
                                        existingTx = existingTx,
                                        newMember = newMember,
                                        newType = newType,
                                        newAmount = newAmount,
                                        newPaymentMethod = newMethod,
                                        newDepositDate = newDate,
                                        newTransactionCode = newCode,
                                        newDescription = newDesc,
                                        newSavingsType = newSavingsType,
                                        newDurationCount = newDurationCount,
                                        newStartDate = newStartDate,
                                        newEndDate = newEndDate,
                                        onResult = onResult
                                    )
                                },
                                onDeleteSavings = viewModel::deleteSavingsTransactionByAdmin,
                                onReverseOnlineSavings = viewModel::reverseOnlineSavingsTransactionByAdmin,
                                onEditLoan = viewModel::editLoanByAdmin,
                                onDeleteLoan = viewModel::deleteLoanByAdmin,
                                onCancelLoanSafely = viewModel::cancelLoanSafelyByAdmin,
                                onEditRepayment = viewModel::editLoanRepaymentByAdmin,
                                onDeleteRepayment = viewModel::deleteLoanRepaymentByAdmin,
                                onExportMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )

                            AdminDest.SAVINGS_CALCULATOR -> SavingsProfitCalculatorScreen(
                                plans = savingsProfitPlans,
                                settings = settings,
                                isAdmin = true,
                                isBusy = isBusy,
                                members = members,
                                areas = areas,
                                onUpsertPlan = viewModel::upsertSavingsProfitPlanByAdmin,
                                onTogglePublish = viewModel::toggleSavingsProfitPlanPublishedByAdmin,
                                onDeletePlan = viewModel::deleteSavingsProfitPlanByAdmin,
                                onFeedbackMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )

                            AdminDest.REPORTS -> ReportsScreen(
                                settings = settings,
                                members = members,
                                savings = savings,
                                loans = loans,
                                repayments = repayments,
                                expenses = expenses,
                                onExportFeedback = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                                fdrAccounts = fdrAccounts
                            )

                            AdminDest.NOTIFICATIONS -> NotificationsAndUpdatesScreen(
                                currentUserId = viewModel.currentUserId,
                                isAdmin = true,
                                initialTab = notiInitialTab,
                                members = members,
                                notifications = notifications,
                                updates = updates,
                                activityLogs = activityLogs,
                                onSendNotification = { t, m, type, uid, name ->
                                    viewModel.sendNotification(t, m, type, uid, name)
                                },
                                onMarkRead = viewModel::markNotificationRead,
                                onDeleteNotification = viewModel::deleteNotification,
                                onCreateUpdate = viewModel::createUpdate,
                                onEditUpdate = viewModel::editUpdate,
                                onDeleteUpdate = viewModel::deleteUpdate,
                                onOpenNotificationTarget = { noti ->
                                    if (noti.deepLinkType == "SAVINGS_PLAN" || noti.category == "SAVINGS_PLAN") {
                                        currentDest = AdminDest.SAVINGS_CALCULATOR
                                    } else if (noti.deepLinkType == "FDR_OFFER" || noti.category == "FDR_OFFER") {
                                        adminFdrRequestedTab = 0
                                        currentDest = AdminDest.FDR
                                    }
                                }
                            )

                            AdminDest.ADMIN_NOTIFICATIONS -> AdminNotificationCenterScreen(
                                notifications = adminNotifications,
                                onMarkRead = viewModel::markAdminNotificationRead,
                                onMarkAllRead = viewModel::markAllAdminNotificationsRead,
                                onDelete = viewModel::deleteAdminNotification,
                                transactionAlerts = adminTransactionAlerts,
                                isOnline = isOnline,
                                onSyncPendingAlerts = { viewModel.syncPendingAdminTransactionAlertsNow(showToast = true) },
                                onRetryTransactionAlert = viewModel::retryAdminTransactionAlert,
                                onDeleteTransactionAlert = viewModel::deleteAdminTransactionAlert,
                                onOpenTarget = { targetType, targetId, notifId ->
                                    viewModel.markAdminNotificationRead(notifId)
                                    currentDest = when (targetType.uppercase()) {
                                        "SAVINGS", "SAVINGS_DEPOSIT", "SAVINGS_WITHDRAWAL" -> AdminDest.SAVINGS
                                        "LOAN", "LOAN_APPLICATION" -> AdminDest.LOANS
                                        "MEDIA_COMMENT", "COMMENT_REPLY", "MEDIA" -> AdminDest.MEDIA_GALLERY
                                        "PAYMENT", "PAYMENT_REQUEST", "PAYMENT_SUCCESS" -> AdminDest.ONLINE_PAYMENTS
                                        "MEMBER_APPLICATION", "MEMBER_REQUEST", "PASSWORD_RESET", "SUPPORT" -> AdminDest.REQUESTS
                                        "MEMBER", "PROFILE_UPDATE" -> AdminDest.MEMBERS
                                        "SAVINGS_PLAN", "SAVINGS_PROFIT_PLAN" -> AdminDest.SAVINGS_CALCULATOR
                                        "FDR_OFFER", "FDR_OFFER_INTEREST" -> {
                                            adminFdrRequestedTab = 0
                                            AdminDest.FDR
                                        }
                                        "DIRECT_CHAT", "DIRECT_MESSAGE" -> {
                                            adminChatInitialMemberId = targetId.takeIf { it.isNotBlank() }
                                            AdminDest.INTERNET_MESSAGING
                                        }
                                        "INCOMING_CALL" -> {
                                            viewModel.openIncomingCallById(targetId)
                                            AdminDest.CALL_HISTORY
                                        }
                                        "CALL_HISTORY", "MISSED_CALL", "CALL_SESSION" -> AdminDest.CALL_HISTORY
                                        else -> AdminDest.ADMIN_NOTIFICATIONS
                                    }
                                }
                            )

                            AdminDest.APP_BRANDING -> AppBrandingScreen(
                                settings = settings,
                                isBusy = isBusy,
                                onSaveBranding = viewModel::saveBrandingOfflineAware
                            )

                            AdminDest.AUDIT_SYNC -> AuditAndSyncQueueScreen(
                                activityLogs = activityLogs,
                                financialAdjustments = financialAdjustments,
                                pendingOperations = pendingOperations,
                                isOnline = isOnline,
                                isSyncing = isRefreshing,
                                currencySymbol = settings.currencySymbol,
                                initialTab = auditSyncInitialTab,
                                onSyncAllPendingNow = { viewModel.syncAllPendingNow(showToast = true) },
                                onRetryOperation = viewModel::retryPendingOperation,
                                onDiscardOperation = viewModel::discardPendingOperation,
                                onResolveConflictKeepServer = viewModel::resolveConflictKeepServer,
                                onResolveConflictApplyLocal = viewModel::resolveConflictApplyLocal
                            )

                            AdminDest.SETTINGS -> SettingsScreen(
                                settings = settings,
                                adminName = currentMember?.name ?: viewModel.currentUserDisplayName ?: "সুপার এডমিন",
                                sessionSummary = authSessionSummary,
                                isDarkMode = isDarkMode,
                                isBusy = isBusy,
                                onToggleDarkMode = onSetDarkMode,
                                onSaveSettings = viewModel::saveSocietySettings,
                                onSignOut = performSignOut,
                                onSetMemberHomepageEnabled = viewModel::setMemberHomepageEnabled,
                                onSetGlobalMediaCommentsEnabled = viewModel::setGlobalMediaCommentsEnabled,
                                fcmTokenRegistered = fcmTokenRegistered,
                                onNotificationPermissionEnabled = {
                                    viewModel.registerCurrentDeviceFcmToken(isAdmin = true)
                                },
                                financialResetPreview = financialResetPreview,
                                onLoadFinancialResetPreview = viewModel::loadFinancialResetPreview,
                                onExportFinancialBackup = viewModel::exportFinancialBackupJson,
                                lastCleanupReport = lastCleanupReport,
                                onExecuteCompleteAppReset = viewModel::executeCompleteAppReset,
                                onDismissCleanupReport = viewModel::dismissCleanupReport,
                                pendingSyncCount = pendingSyncCount,
                                onOpenBrandingScreen = { currentDest = AdminDest.APP_BRANDING },
                                onOpenAuditSyncQueue = {
                                    auditSyncInitialTab = 0
                                    currentDest = AdminDest.AUDIT_SYNC
                                },
                                onSendTestAdminPush = viewModel::sendAdminTestPushNotification,
                                isPaymentBackendConfigured = viewModel.isPaymentBackendConfigured,
                                gatewayAvailability = gatewayAvailability,
                                onRetryPaymentGatewayCheck = {
                                    viewModel.loadPaymentGatewayStatus(showFeedback = true)
                                },
                                adminNotificationPhone = adminNotificationPhone,
                                onSaveSettingsWithNotificationConfig = viewModel::saveSocietySettingsWithNotificationConfig,
                                pendingTransactionAlertsCount = adminTransactionAlerts.count { it.isPendingBucket() },
                                failedTransactionAlertsCount = adminTransactionAlerts.count { it.isFailedBucket() },
                                onOpenAdminAlertCenter = { currentDest = AdminDest.ADMIN_NOTIFICATIONS },
                                onOpenDirectSmsHistory = {
                                    directSmsInitialTab = 1
                                    currentDest = AdminDest.DIRECT_SMS
                                },
                                memberAutoSmsConsentAccepted = viewModel.isMemberAutoSmsConsentAccepted(),
                                onAcceptMemberAutoSmsConsent = viewModel::acceptMemberAutoSmsConsent,
                                onToggleMemberAutoSmsImmediate = viewModel::setMemberAutoSmsEnabledImmediate,
                                memberAccountSmsEnabled = memberAccountSmsEnabled,
                                onToggleMemberAccountSmsImmediate = viewModel::setMemberAccountSmsEnabledImmediate
                            )
                        }
                        }
                        }
                        }
                    }
                }

                if (isWide) {
                    Scaffold(
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            TopAppBar(
                                title = {
                                    Text(currentDest.titleBn, fontWeight = FontWeight.Bold)
                                },
                                actions = {
                                    AnimatedRefreshButton(
                                        isRefreshing = isRefreshing,
                                        onClick = { viewModel.refreshAllData(currentDest.titleBn) },
                                        contentDescription = "সকল তথ্য রিফ্রেশ করুন",
                                        tag = "admin_tablet_topbar_refresh_btn"
                                    )
                                    ThreeDotTopBarMenu(
                                        isAdmin = true,
                                        isDarkMode = isDarkMode,
                                        pendingSyncCount = pendingSyncCount,
                                        onToggleDarkMode = { onSetDarkMode(!isDarkMode) },
                                        onRefreshSync = { viewModel.refreshAllData(currentDest.titleBn) },
                                        onOpenSettings = { selectedMemberIdForDetail = null; currentDest = AdminDest.SETTINGS },
                                        onOpenNotifications = { selectedMemberIdForDetail = null; notiInitialTab = 0; currentDest = AdminDest.NOTIFICATIONS },
                                        onOpenProfile = { selectedMemberIdForDetail = null; currentDest = AdminDest.USER_MANAGEMENT },
                                        onOpenBranding = { selectedMemberIdForDetail = null; currentDest = AdminDest.APP_BRANDING },
                                        onOpenSyncQueue = { selectedMemberIdForDetail = null; auditSyncInitialTab = 1; currentDest = AdminDest.AUDIT_SYNC },
                                        onOpenBackup = { selectedMemberIdForDetail = null; currentDest = AdminDest.SETTINGS },
                                        onOpenHelp = { showHelpDialog = true },
                                        onOpenAppInfo = { showAppInfoDialog = true },
                                        onSignOut = performSignOut,
                                        tag = "admin_tablet_three_dot_menu"
                                    )
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                )
                            )
                        }
                    ) { innerPadding ->
                        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                            NavigationRail(
                                modifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState())
                            ) {
                                AdminDest.entries.forEach { dest ->
                                    NavigationRailItem(
                                        selected = currentDest == dest && selectedMemberIdForDetail == null,
                                        onClick = { selectedMemberIdForDetail = null; currentDest = dest },
                                        icon = {
                                            when {
                                                dest == AdminDest.ADMIN_NOTIFICATIONS && unreadAdminNotificationCount > 0 -> {
                                                    BadgedBox(badge = { Badge { Text(BengaliFormatters.formatCount(unreadAdminNotificationCount)) } }) {
                                                        Icon(dest.icon, contentDescription = dest.titleBn)
                                                    }
                                                }
                                                dest == AdminDest.ONLINE_PAYMENTS && adminPaymentSummary.pendingCount > 0 -> {
                                                    BadgedBox(badge = { Badge { Text(BengaliFormatters.formatCount(adminPaymentSummary.pendingCount)) } }) {
                                                        Icon(dest.icon, contentDescription = dest.titleBn)
                                                    }
                                                }
                                                dest == AdminDest.NOTIFICATIONS && unreadCount > 0 -> {
                                                    BadgedBox(badge = { Badge { Text(BengaliFormatters.formatCount(unreadCount)) } }) {
                                                        Icon(dest.icon, contentDescription = dest.titleBn)
                                                    }
                                                }
                                                dest == AdminDest.INTERNET_MESSAGING && totalUnreadDirectChats > 0 -> {
                                                    BadgedBox(badge = { Badge { Text(BengaliFormatters.formatCount(totalUnreadDirectChats)) } }) {
                                                        Icon(dest.icon, contentDescription = dest.titleBn)
                                                    }
                                                }
                                                else -> {
                                                    Icon(dest.icon, contentDescription = dest.titleBn)
                                                }
                                            }
                                        },
                                        label = { Text(dest.titleBn, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            renderAdminContent(Modifier.weight(1f))
                        }
                    }
                } else {
                    val adminCollapsedTabs = listOf(
                        CollapsedNavTab(
                            id = "dashboard",
                            titleBn = "ড্যাশবোর্ড",
                            icon = AdminDest.DASHBOARD.icon,
                            isSelected = currentDest == AdminDest.DASHBOARD && selectedMemberIdForDetail == null,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.DASHBOARD }
                        ),
                        CollapsedNavTab(
                            id = "members",
                            titleBn = "সদস্য",
                            icon = AdminDest.MEMBERS.icon,
                            badgeCount = members.count { it.status == "PENDING" },
                            isSelected = currentDest == AdminDest.MEMBERS && selectedMemberIdForDetail == null,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.MEMBERS }
                        ),
                        CollapsedNavTab(
                            id = "savings",
                            titleBn = "সঞ্চয়",
                            icon = AdminDest.SAVINGS.icon,
                            isSelected = currentDest == AdminDest.SAVINGS && selectedMemberIdForDetail == null,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.SAVINGS }
                        ),
                        CollapsedNavTab(
                            id = "loans",
                            titleBn = "ঋণ",
                            icon = AdminDest.LOANS.icon,
                            badgeCount = loans.count { it.status == "PENDING" },
                            isSelected = currentDest == AdminDest.LOANS && selectedMemberIdForDetail == null,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.LOANS }
                        )
                    )

                    val adminAllMenuEntries = listOf(
                        NavMenuEntry(
                            id = "dashboard",
                            titleBn = "ড্যাশবোর্ড",
                            keywords = "dashboard home overview",
                            category = "FINANCE",
                            icon = Icons.Rounded.Dashboard,
                            accentColor = SomitiBluePrimary,
                            isSelected = currentDest == AdminDest.DASHBOARD,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.DASHBOARD }
                        ),
                        NavMenuEntry(
                            id = "members_list",
                            titleBn = "সদস্য তালিকা",
                            keywords = "members list sodosso",
                            category = "MEMBERS",
                            icon = Icons.Rounded.Group,
                            accentColor = SomitiSkyBlue,
                            isSelected = currentDest == AdminDest.MEMBERS,
                            onClick = { selectedMemberIdForDetail = null; openAddMemberFlag = false; currentDest = AdminDest.MEMBERS }
                        ),
                        NavMenuEntry(
                            id = "add_member",
                            titleBn = "নতুন সদস্য",
                            keywords = "add member registration notun",
                            category = "MEMBERS",
                            icon = Icons.Rounded.PersonAdd,
                            accentColor = SomitiBluePrimary,
                            onClick = { selectedMemberIdForDetail = null; openAddMemberFlag = true; currentDest = AdminDest.MEMBERS }
                        ),
                        NavMenuEntry(
                            id = "savings_deposit",
                            titleBn = "সঞ্চয় জমা",
                            keywords = "savings deposit sonchoy joma",
                            category = "FINANCE",
                            icon = Icons.Rounded.ArrowDownward,
                            accentColor = SomitiGreenPrimary,
                            isSelected = currentDest == AdminDest.SAVINGS,
                            onClick = { selectedMemberIdForDetail = null; openDepositFlag = true; currentDest = AdminDest.SAVINGS }
                        ),
                        NavMenuEntry(
                            id = "savings_withdrawal",
                            titleBn = "সঞ্চয় উত্তোলন",
                            keywords = "withdraw uttolon savings",
                            category = "FINANCE",
                            icon = Icons.Rounded.ArrowUpward,
                            accentColor = SomitiAmberPrimary,
                            onClick = { selectedMemberIdForDetail = null; openWithdrawalFlag = true; currentDest = AdminDest.SAVINGS }
                        ),
                        NavMenuEntry(
                            id = "loan_apply",
                            titleBn = "ঋণ আবেদন",
                            keywords = "loan apply abedon create",
                            category = "FINANCE",
                            icon = Icons.Rounded.CreditScore,
                            accentColor = SomitiBlueDeep,
                            onClick = { selectedMemberIdForDetail = null; openLoanCreateFlag = true; currentDest = AdminDest.LOANS }
                        ),
                        NavMenuEntry(
                            id = "loan_manage",
                            titleBn = "ঋণ ব্যবস্থাপনা",
                            keywords = "loan management rin",
                            category = "FINANCE",
                            icon = Icons.Rounded.AccountBalance,
                            accentColor = SomitiBluePrimary,
                            isSelected = currentDest == AdminDest.LOANS,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.LOANS }
                        ),
                        NavMenuEntry(
                            id = "loan_installment",
                            titleBn = "কিস্তি আদায়",
                            keywords = "installment kisti repayment",
                            category = "FINANCE",
                            icon = Icons.Rounded.Payments,
                            accentColor = SomitiSkyBlue,
                            onClick = { selectedMemberIdForDetail = null; openLoanInstallmentFlag = true; currentDest = AdminDest.LOANS }
                        ),
                        NavMenuEntry(
                            id = "fdr",
                            titleBn = "FDR ব্যবস্থাপনা",
                            keywords = "fdr fixed deposit",
                            category = "FINANCE",
                            icon = Icons.Rounded.AccountBalanceWallet,
                            accentColor = SomitiBluePrimary,
                            isSelected = currentDest == AdminDest.FDR,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.FDR }
                        ),
                        NavMenuEntry(
                            id = "expenses",
                            titleBn = "আয়-ব্যয়",
                            keywords = "income expense ay bay",
                            category = "FINANCE",
                            icon = Icons.AutoMirrored.Rounded.TrendingUp,
                            accentColor = SomitiAmberPrimary,
                            isSelected = currentDest == AdminDest.EXPENSES,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.EXPENSES }
                        ),
                        NavMenuEntry(
                            id = "online_payments",
                            titleBn = "Payment Management",
                            keywords = "online payment gateway bkash nagad",
                            category = "FINANCE",
                            icon = Icons.Rounded.AccountBalanceWallet,
                            accentColor = SomitiBluePrimary,
                            badgeCount = adminPaymentSummary.pendingCount,
                            isSelected = currentDest == AdminDest.ONLINE_PAYMENTS,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.ONLINE_PAYMENTS }
                        ),
                        NavMenuEntry(
                            id = "bank_account",
                            titleBn = "Bank Account",
                            keywords = "bank account banking হিসাব",
                            category = "FINANCE",
                            icon = Icons.Rounded.AccountBalance,
                            accentColor = SomitiBlueDeep,
                            isSelected = currentDest == AdminDest.BANKING,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.BANKING }
                        ),
                        NavMenuEntry(
                            id = "mobile_banking",
                            titleBn = "Mobile Banking",
                            keywords = "mobile banking bkash nagad rocket settings",
                            category = "FINANCE",
                            icon = Icons.Rounded.PhoneAndroid,
                            accentColor = SomitiSkyBlue,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.SETTINGS }
                        ),
                        NavMenuEntry(
                            id = "accounts_summary",
                            titleBn = "অ্যাকাউন্টস সারসংক্ষেপ",
                            keywords = "accounts summary ledger balance",
                            category = "FINANCE",
                            icon = Icons.Rounded.Savings,
                            accentColor = SomitiBluePrimary,
                            isSelected = currentDest == AdminDest.ACCOUNTS,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.ACCOUNTS }
                        ),
                        NavMenuEntry(
                            id = "e_receipts",
                            titleBn = "ই-রসিদ পোর্টাল",
                            keywords = "receipt e-receipt রসিদ",
                            category = "FINANCE",
                            icon = Icons.Rounded.ReceiptLong,
                            accentColor = SomitiSkyBlue,
                            isSelected = currentDest == AdminDest.E_RECEIPTS,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.E_RECEIPTS }
                        ),
                        NavMenuEntry(
                            id = "welfare_fund",
                            titleBn = "কল্যাণ তহবিল",
                            keywords = "welfare kallyan fund",
                            category = "FINANCE",
                            icon = Icons.Rounded.VolunteerActivism,
                            accentColor = SomitiGreenPrimary,
                            isSelected = currentDest == AdminDest.WELFARE_FUND,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.WELFARE_FUND }
                        ),
                        NavMenuEntry(
                            id = "staff_salaries",
                            titleBn = "কর্মচারী বেতন",
                            keywords = "salary staff বেতন",
                            category = "FINANCE",
                            icon = Icons.Rounded.Payments,
                            accentColor = SomitiAmberPrimary,
                            isSelected = currentDest == AdminDest.STAFF_SALARIES,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.STAFF_SALARIES }
                        ),
                        NavMenuEntry(
                            id = "money_ledger",
                            titleBn = "ডিজিটাল হিসাব খাতা",
                            keywords = "money ledger khata statement হিসাব খাতা",
                            category = "FINANCE",
                            icon = Icons.Rounded.MenuBook,
                            accentColor = SomitiGreenPrimary,
                            isSelected = currentDest == AdminDest.MONEY_LEDGER,
                            onClick = { selectedMemberIdForDetail = null; ledgerInitialMemberId = null; currentDest = AdminDest.MONEY_LEDGER }
                        ),
                        NavMenuEntry(
                            id = "savings_calculator",
                            titleBn = "সঞ্চয় ও মুনাফার পরিকল্পনা",
                            keywords = "savings profit calculator dps plan ক্যালকুলেটর মুনাফা লাভ পরিকল্পনা",
                            category = "FINANCE",
                            icon = Icons.Rounded.Calculate,
                            accentColor = SomitiBluePrimary,
                            isSelected = currentDest == AdminDest.SAVINGS_CALCULATOR,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.SAVINGS_CALCULATOR }
                        ),
                        NavMenuEntry(
                            id = "reports",
                            titleBn = "Reports",
                            keywords = "reports financial pdf statement",
                            category = "FINANCE",
                            icon = Icons.Rounded.Assessment,
                            accentColor = SomitiBluePrimary,
                            isSelected = currentDest == AdminDest.REPORTS,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.REPORTS }
                        ),
                        NavMenuEntry(
                            id = "areas",
                            titleBn = "Area Management",
                            keywords = "area zone elaka",
                            category = "MEMBERS",
                            icon = Icons.Rounded.LocationOn,
                            accentColor = SomitiSkyBlue,
                            isSelected = currentDest == AdminDest.AREAS,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.AREAS }
                        ),
                        NavMenuEntry(
                            id = "committee",
                            titleBn = "কমিটি",
                            keywords = "committee leadership board",
                            category = "MEMBERS",
                            icon = Icons.Rounded.Diversity3,
                            accentColor = SomitiBlueDeep,
                            isSelected = currentDest == AdminDest.COMMITTEE,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.COMMITTEE }
                        ),
                        NavMenuEntry(
                            id = "user_management",
                            titleBn = "User Management",
                            keywords = "user permissions admin role",
                            category = "MEMBERS",
                            icon = Icons.Rounded.AdminPanelSettings,
                            accentColor = SomitiBluePrimary,
                            isSelected = currentDest == AdminDest.USER_MANAGEMENT,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.USER_MANAGEMENT }
                        ),
                        NavMenuEntry(
                            id = "policy_nominee",
                            titleBn = "পলিসি ও নমিনি",
                            keywords = "policy nominee নমিনি",
                            category = "MEMBERS",
                            icon = Icons.Rounded.VerifiedUser,
                            accentColor = SomitiSkyBlue,
                            isSelected = currentDest == AdminDest.POLICY_NOMINEE,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.POLICY_NOMINEE }
                        ),
                        NavMenuEntry(
                            id = "products",
                            titleBn = "পণ্য / স্কিম",
                            keywords = "products scheme স্কিম",
                            category = "MEMBERS",
                            icon = Icons.Rounded.Category,
                            accentColor = SomitiBluePrimary,
                            isSelected = currentDest == AdminDest.PRODUCTS,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.PRODUCTS }
                        ),
                        NavMenuEntry(
                            id = "requests",
                            titleBn = "আবেদন",
                            keywords = "requests approval abedon",
                            category = "MEMBERS",
                            icon = Icons.Rounded.Inbox,
                            accentColor = SomitiAmberPrimary,
                            badgeCount = requests.count { it.status == "PENDING" } +
                                memberApplications.count { it.status == "PENDING" } +
                                members.count { it.status == "PENDING" },
                            isSelected = currentDest == AdminDest.REQUESTS,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.REQUESTS }
                        ),
                        NavMenuEntry(
                            id = "notices",
                            titleBn = "নোটিশ",
                            keywords = "notice update announcement",
                            category = "SYSTEM",
                            icon = Icons.Rounded.Notifications,
                            accentColor = SomitiBluePrimary,
                            badgeCount = unreadCount,
                            isSelected = currentDest == AdminDest.NOTIFICATIONS,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.NOTIFICATIONS }
                        ),
                        NavMenuEntry(
                            id = "push_notifications",
                            titleBn = "Notification",
                            keywords = "push notification alert fcm",
                            category = "SYSTEM",
                            icon = Icons.Rounded.NotificationsActive,
                            accentColor = SomitiSkyBlue,
                            badgeCount = unreadAdminNotificationCount,
                            isSelected = currentDest == AdminDest.ADMIN_NOTIFICATIONS,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.ADMIN_NOTIFICATIONS }
                        ),
                        NavMenuEntry(
                            id = "direct_sms",
                            titleBn = "সরাসরি এসএমএস",
                            keywords = "sms bulk message",
                            category = "SYSTEM",
                            icon = Icons.Rounded.Sms,
                            accentColor = SomitiBluePrimary,
                            isSelected = currentDest == AdminDest.DIRECT_SMS,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.DIRECT_SMS }
                        ),
                        NavMenuEntry(
                            id = "internet_messaging",
                            titleBn = "ইন্টারনেট মেসেজিং ও চ্যাট",
                            keywords = "internet push messaging direct chat চ্যাট কল",
                            category = "SYSTEM",
                            icon = Icons.Rounded.Forum,
                            accentColor = SomitiSkyBlue,
                            badgeCount = totalUnreadDirectChats,
                            isSelected = currentDest == AdminDest.INTERNET_MESSAGING,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.INTERNET_MESSAGING }
                        ),
                        NavMenuEntry(
                            id = "call_history",
                            titleBn = "অনলাইন কল ও ইতিহাস",
                            keywords = "call history webrtc audio video missed কল ইতিহাস অডিও ভিডিও",
                            category = "SYSTEM",
                            icon = Icons.Rounded.PhoneInTalk,
                            accentColor = SomitiGreenPrimary,
                            badgeCount = callSessions.count { it.status == "MISSED" },
                            isSelected = currentDest == AdminDest.CALL_HISTORY,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.CALL_HISTORY }
                        ),
                        NavMenuEntry(
                            id = "media_gallery",
                            titleBn = "মিডিয়া গ্যালারি",
                            keywords = "media gallery photo video",
                            category = "SYSTEM",
                            icon = Icons.Rounded.PhotoLibrary,
                            accentColor = SomitiBluePrimary,
                            isSelected = currentDest == AdminDest.MEDIA_GALLERY,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.MEDIA_GALLERY }
                        ),
                        NavMenuEntry(
                            id = "branding",
                            titleBn = "অ্যাপ ব্র্যান্ডিং",
                            keywords = "branding logo name",
                            category = "SYSTEM",
                            icon = Icons.Rounded.Brush,
                            accentColor = SomitiBlueDeep,
                            isSelected = currentDest == AdminDest.APP_BRANDING,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.APP_BRANDING }
                        ),
                        NavMenuEntry(
                            id = "audit_sync",
                            titleBn = "অডিট ও সিঙ্ক",
                            keywords = "audit sync queue backup",
                            category = "SYSTEM",
                            icon = Icons.Rounded.CloudSync,
                            accentColor = SomitiSkyBlue,
                            badgeCount = pendingSyncCount,
                            isSelected = currentDest == AdminDest.AUDIT_SYNC,
                            onClick = { selectedMemberIdForDetail = null; auditSyncInitialTab = 1; currentDest = AdminDest.AUDIT_SYNC }
                        ),
                        NavMenuEntry(
                            id = "settings",
                            titleBn = "Settings",
                            keywords = "settings config backup",
                            category = "SYSTEM",
                            icon = Icons.Rounded.Settings,
                            accentColor = SomitiBlueDeep,
                            isSelected = currentDest == AdminDest.SETTINGS,
                            onClick = { selectedMemberIdForDetail = null; currentDest = AdminDest.SETTINGS }
                        )
                    )

                    Box(modifier = Modifier.fillMaxSize()) {
                        ModalNavigationDrawer(
                            drawerState = drawerState,
                            drawerContent = {
                                ModalDrawerSheet {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .verticalScroll(rememberScrollState())
                                            .padding(12.dp)
                                    ) {
                                        FullCompanyNameText(
                                            name = settings.societyNameBn,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                        Text(
                                            text = "সুপার এডমিন মেনু",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                        )
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                                        AdminDest.entries.forEach { dest ->
                                            NavigationDrawerItem(
                                                label = { Text(dest.titleBn) },
                                                selected = currentDest == dest && selectedMemberIdForDetail == null,
                                                onClick = {
                                                    selectedMemberIdForDetail = null
                                                    currentDest = dest
                                                    scope.launch { drawerState.close() }
                                                },
                                                icon = { Icon(dest.icon, contentDescription = dest.titleBn) },
                                                badge = {
                                                    val totalPendingApprovals = stats.pendingRequestsCount +
                                                        memberApplications.count { it.status == "PENDING" } +
                                                        members.count { it.status == "PENDING" }
                                                    when {
                                                        dest == AdminDest.ADMIN_NOTIFICATIONS && unreadAdminNotificationCount > 0 ->
                                                            Badge { Text(BengaliFormatters.formatCount(unreadAdminNotificationCount)) }
                                                        dest == AdminDest.ONLINE_PAYMENTS && adminPaymentSummary.pendingCount > 0 ->
                                                            Badge { Text(BengaliFormatters.formatCount(adminPaymentSummary.pendingCount)) }
                                                        dest == AdminDest.REQUESTS && totalPendingApprovals > 0 ->
                                                            Badge { Text(BengaliFormatters.formatCount(totalPendingApprovals)) }
                                                        dest == AdminDest.NOTIFICATIONS && unreadCount > 0 ->
                                                            Badge { Text(BengaliFormatters.formatCount(unreadCount)) }
                                                        dest == AdminDest.INTERNET_MESSAGING && totalUnreadDirectChats > 0 ->
                                                            Badge { Text(BengaliFormatters.formatCount(totalUnreadDirectChats)) }
                                                        dest == AdminDest.AUDIT_SYNC && pendingSyncCount > 0 ->
                                                            Badge { Text(BengaliFormatters.formatCount(pendingSyncCount)) }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        ) {
                            Scaffold(
                                contentWindowInsets = WindowInsets.safeDrawing,
                                snackbarHost = {
                                    Box(modifier = Modifier.padding(bottom = 84.dp)) {
                                        SnackbarHost(snackbarHostState)
                                    }
                                },
                                topBar = {
                                    if (currentDest != AdminDest.DASHBOARD && selectedMemberIdForDetail == null) {
                                        TopAppBar(
                                            title = { Text(currentDest.titleBn, fontWeight = FontWeight.Bold) },
                                            navigationIcon = {
                                                IconButton(
                                                    onClick = { currentDest = AdminDest.DASHBOARD },
                                                    modifier = Modifier.testTag("nav_back_button")
                                                ) {
                                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "পিছনে")
                                                }
                                            },
                                            actions = {
                                                AnimatedRefreshButton(
                                                    isRefreshing = isRefreshing,
                                                    onClick = { viewModel.refreshAllData(currentDest.titleBn) },
                                                    contentDescription = "তথ্য রিফ্রেশ করুন",
                                                    tag = "admin_topbar_refresh_btn"
                                                )
                                                IconButton(
                                                    onClick = { scope.launch { drawerState.open() } },
                                                    modifier = Modifier.testTag("nav_drawer_button")
                                                ) {
                                                    Icon(Icons.Rounded.Menu, contentDescription = "মেনু")
                                                }
                                                ThreeDotTopBarMenu(
                                                    isAdmin = true,
                                                    isDarkMode = isDarkMode,
                                                    pendingSyncCount = pendingSyncCount,
                                                    onToggleDarkMode = { onSetDarkMode(!isDarkMode) },
                                                    onRefreshSync = { viewModel.refreshAllData(currentDest.titleBn) },
                                                    onOpenSettings = { currentDest = AdminDest.SETTINGS },
                                                    onOpenNotifications = { notiInitialTab = 0; currentDest = AdminDest.NOTIFICATIONS },
                                                    onOpenProfile = { currentDest = AdminDest.USER_MANAGEMENT },
                                                    onOpenBranding = { currentDest = AdminDest.APP_BRANDING },
                                                    onOpenSyncQueue = { auditSyncInitialTab = 1; currentDest = AdminDest.AUDIT_SYNC },
                                                    onOpenBackup = { currentDest = AdminDest.SETTINGS },
                                                    onOpenHelp = { showHelpDialog = true },
                                                    onOpenAppInfo = { showAppInfoDialog = true },
                                                    onSignOut = performSignOut,
                                                    tag = "admin_mobile_three_dot_menu"
                                                )
                                            },
                                            colors = TopAppBarDefaults.topAppBarColors(
                                                containerColor = MaterialTheme.colorScheme.surface
                                            )
                                        )
                                    }
                                }
                            ) { innerPadding ->
                                renderAdminContent(Modifier.padding(innerPadding).padding(bottom = 80.dp))
                            }
                        }

                        ExpandableBottomNavPanel(
                            collapsedTabs = adminCollapsedTabs,
                            allMenuEntries = adminAllMenuEntries,
                            roleLabel = "সুপার অ্যাডমিন প্যানেল",
                            panelState = adminPanelState,
                            onPanelStateChange = { adminPanelState = it }
                        )
                    }
                }
            }

            pendingAccountSmsConsentPrompt?.let { pendingRecord ->
                AccountActivationSmsConsentDialog(
                    record = pendingRecord,
                    onConfirmAndRetry = {
                        val defaultSim = availableSims.firstOrNull { it.isDefault }
                            ?: availableSims.firstOrNull()
                            ?: SimCardInfo()
                        viewModel.completePendingAccountSmsPromptAndRetry(pendingRecord, defaultSim)
                    },
                    onKeepPending = {
                        viewModel.dismissAccountSmsConsentPrompt()
                    }
                )
            }
        }

        UserAccessState.ACTIVE_MEMBER -> {
            val member = currentMember
            if (member == null) {
                PremiumLoadingScreen(
                    societyNameBn = settings.societyNameBn,
                    societyNameEn = settings.societyNameEn,
                    logoUri = settings.logoUri,
                    loadingStage = loadingStage,
                    isOnline = isOnline
                )
            } else {
                var currentDest by remember { mutableStateOf(MemberDest.DASHBOARD) }
                var openSavingsPlanId by remember { mutableStateOf<String?>(null) }
                var openFdrOfferId by remember { mutableStateOf<String?>(null) }
                var memberFdrInitialTab by remember { mutableIntStateOf(0) }
                var memberMessagesInitialTab by remember { mutableStateOf<Int?>(null) }
                var showContactAdminMenuDialog by remember { mutableStateOf(false) }
                var showCallAdminFromMenuDialog by remember { mutableStateOf(false) }
                var notiTab by remember { mutableIntStateOf(0) }
                var memberPanelState by remember { mutableStateOf(BottomNavPanelState.COLLAPSED) }

                LaunchedEffect(currentDest) {
                    if (currentDest != MemberDest.MESSAGES) {
                        viewModel.closeDirectChat()
                    }
                }

                LaunchedEffect(pendingOpenNotificationId) {
                    if (!pendingOpenNotificationId.isNullOrBlank()) {
                        memberMessagesInitialTab = 1
                        currentDest = MemberDest.MESSAGES
                    }
                }

                LaunchedEffect(pendingDeepLink) {
                    val dl = pendingDeepLink ?: return@LaunchedEffect
                    currentDest = when (dl.targetType.uppercase()) {
                        "SAVINGS", "SAVINGS_DEPOSIT", "SAVINGS_WITHDRAWAL" -> MemberDest.SAVINGS
                        "PAYMENT", "PAYMENT_REQUEST", "PAYMENT_SUCCESS" -> MemberDest.ONLINE_DEPOSIT
                        "E_RECEIPT", "RECEIPT" -> MemberDest.E_RECEIPTS
                        "LOAN", "LOAN_APPLICATION" -> MemberDest.LOANS
                        "MEDIA", "MEDIA_COMMENT" -> MemberDest.MEDIA_GALLERY
                        "SAVINGS_PLAN", "SAVINGS_PROFIT_PLAN" -> {
                            openSavingsPlanId = dl.targetId.takeIf { it.isNotBlank() }
                            MemberDest.SAVINGS_CALCULATOR
                        }
                        "FDR_OFFER" -> {
                            openFdrOfferId = dl.targetId.takeIf { it.isNotBlank() }
                            memberFdrInitialTab = 0
                            MemberDest.FDR
                        }
                        "DIRECT_CHAT", "DIRECT_MESSAGE" -> {
                            memberMessagesInitialTab = 0
                            viewModel.openDirectChat(member.id)
                            MemberDest.MESSAGES
                        }
                        "INCOMING_CALL" -> {
                            viewModel.openIncomingCallById(dl.targetId)
                            MemberDest.CALL_HISTORY
                        }
                        "CALL_HISTORY", "MISSED_CALL", "CALL_SESSION" -> MemberDest.CALL_HISTORY
                        else -> {
                            memberMessagesInitialTab = 1
                            MemberDest.MESSAGES
                        }
                    }
                    onConsumePendingDeepLink()
                }

                BackHandler(enabled = currentDest != MemberDest.DASHBOARD) {
                    currentDest = MemberDest.DASHBOARD
                }

                val memberSubDests = setOf(
                    MemberDest.MONEY_LEDGER,
                    MemberDest.SAVINGS_CALCULATOR,
                    MemberDest.ONLINE_DEPOSIT,
                    MemberDest.E_RECEIPTS,
                    MemberDest.POLICY_NOMINEE,
                    MemberDest.NOTIFICATIONS,
                    MemberDest.FDR,
                    MemberDest.MESSAGES,
                    MemberDest.CALL_HISTORY,
                    MemberDest.MEDIA_GALLERY
                )

                val memberTopBarTitle: (MemberDest) -> String = { dest ->
                    when (dest) {
                        MemberDest.MONEY_LEDGER -> "আমার টাকা হিসাব খাতা"
                        MemberDest.SAVINGS_CALCULATOR -> "সঞ্চয় ও মুনাফার পরিকল্পনা"
                        MemberDest.ONLINE_DEPOSIT -> "অনলাইন সঞ্চয় জমা"
                        MemberDest.E_RECEIPTS -> "আমার ই-রসিদ পোর্টাল"
                        MemberDest.POLICY_NOMINEE -> "পলিসি ও নমিনি"
                        MemberDest.FDR -> "আমার এফডিআর (FDR)"
                        MemberDest.MESSAGES -> "মেসেজ ও পুশ ইনবক্স"
                        MemberDest.CALL_HISTORY -> "কল ইতিহাস ও অনলাইন কল"
                        MemberDest.MEDIA_GALLERY -> "সমিতির মিডিয়া গ্যালারি"
                        MemberDest.NOTIFICATIONS -> "নোটিফিকেশন ও আপডেট"
                        else -> dest.titleBn
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isWideMember = maxWidth >= 840.dp

                    val renderMemberContent: @Composable (Modifier) -> Unit = { contentModifier ->
                        Column(modifier = contentModifier.fillMaxSize()) {
                            OfflineSyncStatusBanner(
                                isOnline = isOnline,
                                isRefreshing = isRefreshing,
                                lastSyncedTimeLabel = lastSyncedTimeLabel,
                                pendingSyncCount = pendingSyncCount,
                                syncIndicatorState = syncIndicatorState,
                                onRetrySync = { viewModel.refreshAllData(memberTopBarTitle(currentDest)) }
                            )
                            if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            if (errorBanner != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth().testTag("member_error_banner")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = errorBanner!!,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                            if (isQuotaExceeded) {
                                                Text(
                                                    text = "পূর্বের লেনদেন ও ক্যাশ করা তথ্য নিরাপদে সংরক্ষিত আছে।",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                                                )
                                            }
                                        }
                                        TextButton(
                                            onClick = { viewModel.refreshAllData(memberTopBarTitle(currentDest)) },
                                            modifier = Modifier.testTag("member_error_retry_btn")
                                        ) {
                                            Text("আবার চেষ্টা")
                                        }
                                        TextButton(onClick = { viewModel.dismissError() }) {
                                            Text("বন্ধ")
                                        }
                                    }
                                }
                            }

                            PullToRefreshBox(
                                isRefreshing = isRefreshing,
                                onRefresh = { viewModel.refreshAllData(memberTopBarTitle(currentDest)) },
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            ) {
                                AnimatedContent(
                                    targetState = currentDest,
                                    transitionSpec = {
                                        fadeIn(animationSpec = tween(durationMillis = 180)) togetherWith
                                            fadeOut(animationSpec = tween(durationMillis = 130))
                                    },
                                    label = "member_dest_transition"
                                ) { activeMemberDest ->
                                when (activeMemberDest) {
                                    MemberDest.DASHBOARD -> MemberDashboardScreen(
                                        settings = settings,
                                        member = member,
                                        savings = savings,
                                        loans = loans,
                                        updates = updates,
                                        unreadNotifications = unreadCount,
                                        isDarkMode = isDarkMode,
                                        onToggleDarkMode = { onSetDarkMode(!isDarkMode) },
                                        onNavigateSavings = { currentDest = MemberDest.SAVINGS },
                                        onNavigateLoans = { currentDest = MemberDest.LOANS },
                                        onNavigateRequests = { currentDest = MemberDest.REQUESTS },
                                        onNavigateNotifications = { tab ->
                                            notiTab = tab
                                            currentDest = MemberDest.NOTIFICATIONS
                                        },
                                        onNavigateProfile = { currentDest = MemberDest.PROFILE },
                                        fdrAccounts = fdrAccounts,
                                        onNavigateFdr = {
                                            memberFdrInitialTab = 1
                                            currentDest = MemberDest.FDR
                                        },
                                        unreadMessagesCount = unreadInboxCount,
                                        latestInboxMessage = inboxNotifications.firstOrNull(),
                                        onNavigateMessages = {
                                            memberMessagesInitialTab = if (unreadInboxCount > 0) 1 else 0
                                            currentDest = MemberDest.MESSAGES
                                        },
                                        mediaPosts = mediaPosts,
                                        onNavigateMediaGallery = { currentDest = MemberDest.MEDIA_GALLERY },
                                        isRefreshing = isRefreshing,
                                        lastSyncedTimeLabel = lastSyncedTimeLabel,
                                        onRefresh = { viewModel.refreshAllData("ড্যাশবোর্ড") },
                                        syncIndicatorState = syncIndicatorState,
                                        pendingSyncCount = pendingSyncCount,
                                        onOpenHelp = { showHelpDialog = true },
                                        onOpenAppInfo = { showAppInfoDialog = true },
                                        onSignOut = performSignOut,
                                        onNavigateOnlineDeposit = { currentDest = MemberDest.ONLINE_DEPOSIT },
                                        onNavigateEReceipts = { currentDest = MemberDest.E_RECEIPTS },
                                        onNavigatePolicyNominee = { currentDest = MemberDest.POLICY_NOMINEE },
                                        onNavigateMoneyLedger = { currentDest = MemberDest.MONEY_LEDGER },
                                        onNavigateSavingsCalculator = { currentDest = MemberDest.SAVINGS_CALCULATOR },
                                        payableBreakdown = memberPayableBreakdown,
                                        savingsProfitPlans = savingsProfitPlans,
                                        onOpenSavingsPlan = { plan ->
                                            openSavingsPlanId = plan.id
                                            currentDest = MemberDest.SAVINGS_CALCULATOR
                                        },
                                        unreadDirectChatCount = memberUnreadDirectChatCount,
                                        onOpenDirectChatWithAdmin = {
                                            memberMessagesInitialTab = 0
                                            currentDest = MemberDest.MESSAGES
                                        },
                                        onStartOnlineCall = viewModel::startOnlineCall,
                                        onNavigateCallHistory = { currentDest = MemberDest.CALL_HISTORY }
                                    )

                                    MemberDest.MONEY_LEDGER -> MoneyLedgerScreen(
                                        settings = settings,
                                        isAdmin = false,
                                        isBusy = isBusy,
                                        members = listOf(member),
                                        currentMember = member,
                                        initialMemberId = member.id,
                                        savings = savings,
                                        loans = loans,
                                        repayments = repayments,
                                        adjustments = financialAdjustments,
                                        finePayments = finePayments,
                                        customEntries = memberLedgerEntries,
                                        onExportMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                                    )

                                    MemberDest.SAVINGS_CALCULATOR -> SavingsProfitCalculatorScreen(
                                        plans = savingsProfitPlans,
                                        settings = settings,
                                        isAdmin = false,
                                        isBusy = isBusy,
                                        initialOpenPlanId = openSavingsPlanId,
                                        onConsumeInitialOpenPlan = { openSavingsPlanId = null },
                                        onFeedbackMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                                    )

                                    MemberDest.SAVINGS -> SavingsScreen(
                                        settings = settings,
                                        members = listOf(member),
                                        transactions = savings,
                                        isAdmin = false,
                                        loans = loans,
                                        onNavigateLoans = { currentDest = MemberDest.LOANS },
                                        onRecordTransaction = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
                                        onExportMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                                    )

                                    MemberDest.ONLINE_DEPOSIT -> OnlinePaymentDepositScreen(
                                        settings = settings,
                                        member = member,
                                        payments = payments,
                                        gatewayAvailability = gatewayAvailability,
                                        isOnline = isOnline,
                                        isSubmitting = isSubmittingPayment,
                                        lastInitResult = lastPaymentInitResult,
                                        lastVerifyResult = lastPaymentVerifyResult,
                                        onLoadGatewayStatus = viewModel::loadPaymentGatewayStatus,
                                        onInitiatePayment = { amount, provider, flowType, senderAcc, receiverAcc, bankName, txId, proofUri ->
                                            viewModel.initiateOnlineDeposit(
                                                amount = amount,
                                                provider = provider,
                                                flowType = flowType,
                                                senderAccount = senderAcc,
                                                receiverAccount = receiverAcc,
                                                bankName = bankName,
                                                transactionId = txId,
                                                proofImageUri = proofUri,
                                                targetMemberId = member.id
                                            )
                                        },
                                        onVerifyPayment = viewModel::verifyOnlinePayment,
                                        onClearLastResults = viewModel::clearLastPaymentResults,
                                        payableBreakdown = memberPayableBreakdown,
                                        isBackendConfigured = viewModel.isPaymentBackendConfigured,
                                        onRetryGatewayStatus = {
                                            viewModel.loadPaymentGatewayStatus(showFeedback = true)
                                        }
                                    )

                                    MemberDest.LOANS -> LoansScreen(
                                        settings = settings,
                                        members = listOf(member),
                                        currentMember = member,
                                        loans = loans,
                                        repayments = repayments,
                                        isAdmin = false,
                                        isBusy = isBusy,
                                        onCreateLoan = { m, p, r, d, purpose, remarks, _, _, _, _, _, _, _, onResult ->
                                            viewModel.createLoan(
                                                member = m,
                                                principalAmount = p,
                                                interestRate = r,
                                                durationMonths = d,
                                                purpose = purpose,
                                                remarks = remarks,
                                                initialStatus = "PENDING",
                                                isAdminCreating = false,
                                                onResult = onResult
                                            )
                                        },
                                        onUpdateLoanStatus = { _, _, _, _, _, _, _, _, _ -> },
                                        onRecordRepayment = { _, _, _, _, _, _, _ -> },
                                        onConfirmLoanReceipt = viewModel::confirmLoanReceiptByMember,
                                        onNavigateSavings = { currentDest = MemberDest.SAVINGS }
                                    )

                                    MemberDest.FDR -> MemberFdrScreen(
                                        settings = settings,
                                        fdrAccounts = fdrAccounts,
                                        fdrOffers = fdrOffers,
                                        fdrOfferInterests = fdrOfferInterests,
                                        currentMember = member,
                                        isBusy = isBusy,
                                        initialTab = memberFdrInitialTab,
                                        initialOpenOfferId = openFdrOfferId,
                                        onConsumeInitialOpenOffer = { openFdrOfferId = null },
                                        onSubmitOfferInterest = viewModel::submitFdrOfferInterestByMember
                                    )

                                    MemberDest.E_RECEIPTS -> EReceiptPortalScreen(
                                        settings = settings,
                                        receipts = eReceipts,
                                        members = listOf(member),
                                        isAdmin = false,
                                        onCreateOtherReceipt = { _, _, _, _, _ -> },
                                        onExportMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                                    )

                                    MemberDest.POLICY_NOMINEE -> PolicyAndNomineeScreen(
                                        settings = settings,
                                        members = listOf(member),
                                        currentMember = member,
                                        loans = loans,
                                        nominees = nominees,
                                        eReceipts = eReceipts,
                                        isAdmin = false,
                                        isBusy = isBusy,
                                        onAssignPolicy = { _, _, _, _, _ -> },
                                        onUpsertNominee = viewModel::upsertNomineeWithPhoto,
                                        onDeleteNominee = viewModel::deleteNominee,
                                        onExportFeedback = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                                    )

                                    MemberDest.MESSAGES -> MemberMessagesScreen(
                                        inboxNotifications = inboxNotifications,
                                        fcmTokenRegistered = fcmTokenRegistered,
                                        initialOpenNotificationId = pendingOpenNotificationId,
                                        onConsumeInitialNotification = onConsumePendingNotification,
                                        onMarkAsRead = viewModel::markInboxNotificationRead,
                                        onMarkAllRead = viewModel::markAllInboxNotificationsRead,
                                        onRefreshFcmRegistration = { viewModel.registerCurrentDeviceFcmToken(isAdmin = false) },
                                        settings = settings,
                                        currentMember = member,
                                        directChatMessages = activeChatMessages,
                                        isSendingDirectChat = directChatSending,
                                        unreadDirectChatCount = memberUnreadDirectChatCount,
                                        initialTab = memberMessagesInitialTab,
                                        onConsumeInitialTab = { memberMessagesInitialTab = null },
                                        onEnsureDirectChatOpen = viewModel::openDirectChat,
                                        onCloseDirectChat = viewModel::closeDirectChat,
                                        onSendDirectChatMessage = viewModel::sendDirectChatMessage,
                                        onStartOnlineCall = viewModel::startOnlineCall
                                    )

                                    MemberDest.CALL_HISTORY -> CallHistoryScreen(
                                        callSessions = callSessions,
                                        members = listOf(member),
                                        settings = settings,
                                        isAdmin = false,
                                        currentMember = member,
                                        onStartOnlineCall = viewModel::startOnlineCall,
                                        onDialOfflinePhone = { _, _, _ ->
                                            showCallAdminFromMenuDialog = true
                                        },
                                        onOpenDirectChat = {
                                            memberMessagesInitialTab = 0
                                            currentDest = MemberDest.MESSAGES
                                        }
                                    )

                                    MemberDest.MEDIA_GALLERY -> MemberMediaGalleryScreen(
                                        mediaPosts = mediaPosts,
                                        mediaComments = mediaComments,
                                        currentUserId = viewModel.currentUserId,
                                        globalCommentsEnabled = settings.mediaCommentsEnabled,
                                        isCurrentMemberMuted = member.commentsDisabled,
                                        onAddComment = viewModel::addMediaComment,
                                        onEditComment = viewModel::editMediaComment,
                                        onDeleteComment = viewModel::deleteMediaComment
                                    )

                                    MemberDest.REQUESTS -> RequestsScreen(
                                        settings = settings,
                                        currentMember = member,
                                        requests = requests,
                                        isAdmin = false,
                                        onSubmitRequest = viewModel::submitMemberRequest,
                                        onReviewRequest = { _, _, _, _ -> }
                                    )

                                    MemberDest.NOTIFICATIONS -> NotificationsAndUpdatesScreen(
                                        currentUserId = viewModel.currentUserId,
                                        isAdmin = false,
                                        initialTab = notiTab,
                                        members = emptyList(),
                                        notifications = notifications,
                                        updates = updates,
                                        activityLogs = emptyList(),
                                        onSendNotification = { _, _, _, _, _ -> },
                                        onMarkRead = viewModel::markNotificationRead,
                                        onDeleteNotification = {},
                                        onCreateUpdate = { _, _, _, _, _ -> },
                                        onEditUpdate = { _, _, _, _, _, _, _ -> },
                                        onDeleteUpdate = { _, _ -> },
                                        onOpenNotificationTarget = { noti ->
                                            if (noti.deepLinkType == "SAVINGS_PLAN" || noti.category == "SAVINGS_PLAN") {
                                                openSavingsPlanId = noti.deepLinkId.takeIf { it.isNotBlank() }
                                                currentDest = MemberDest.SAVINGS_CALCULATOR
                                            } else if (noti.deepLinkType == "FDR_OFFER" || noti.category == "FDR_OFFER") {
                                                openFdrOfferId = noti.deepLinkId.takeIf { it.isNotBlank() }
                                                memberFdrInitialTab = 0
                                                currentDest = MemberDest.FDR
                                            }
                                        }
                                    )

                                    MemberDest.PROFILE -> MemberProfileScreen(
                                        member = member,
                                        settings = settings,
                                        sessionSummary = authSessionSummary,
                                        isDarkMode = isDarkMode,
                                        isBusy = isBusy,
                                        onToggleDarkMode = onSetDarkMode,
                                        onSaveProfile = viewModel::updateOwnProfile,
                                        onSignOut = performSignOut,
                                        fcmTokenRegistered = fcmTokenRegistered,
                                        onNotificationPermissionEnabled = {
                                            viewModel.registerCurrentDeviceFcmToken(isAdmin = false)
                                        }
                                    )
                                }
                                }
                            }
                        }
                    }

                    if (isWideMember) {
                        Scaffold(
                            contentWindowInsets = WindowInsets.safeDrawing,
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            topBar = {
                                TopAppBar(
                                    title = {
                                        Text(memberTopBarTitle(currentDest), fontWeight = FontWeight.Bold)
                                    },
                                    navigationIcon = {
                                        if (currentDest in memberSubDests) {
                                            IconButton(onClick = { currentDest = MemberDest.DASHBOARD }) {
                                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "পিছনে")
                                            }
                                        }
                                    },
                                    actions = {
                                        AnimatedRefreshButton(
                                            isRefreshing = isRefreshing,
                                            onClick = { viewModel.refreshAllData(memberTopBarTitle(currentDest)) },
                                            contentDescription = "সকল তথ্য রিফ্রেশ করুন",
                                            tag = "member_tablet_topbar_refresh_btn"
                                        )
                                        ThreeDotTopBarMenu(
                                            isAdmin = false,
                                            isDarkMode = isDarkMode,
                                            pendingSyncCount = pendingSyncCount,
                                            onToggleDarkMode = { onSetDarkMode(!isDarkMode) },
                                            onRefreshSync = { viewModel.refreshAllData(memberTopBarTitle(currentDest)) },
                                            onOpenSettings = { currentDest = MemberDest.PROFILE },
                                            onOpenNotifications = { notiTab = 0; currentDest = MemberDest.NOTIFICATIONS },
                                            onOpenProfile = { currentDest = MemberDest.PROFILE },
                                            onOpenSyncQueue = null,
                                            onOpenHelp = { showHelpDialog = true },
                                            onOpenAppInfo = { showAppInfoDialog = true },
                                            onSignOut = performSignOut,
                                            tag = "member_tablet_three_dot_menu"
                                        )
                                    },
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    )
                                )
                            }
                        ) { innerPadding ->
                            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                                NavigationRail(
                                    modifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState())
                                ) {
                                    MemberDest.entries.forEach { dest ->
                                        NavigationRailItem(
                                            selected = currentDest == dest,
                                            onClick = { currentDest = dest },
                                            icon = {
                                                when {
                                                    dest == MemberDest.MESSAGES && totalMemberMessageBadgeCount > 0 ->
                                                        BadgedBox(badge = { Badge { Text(BengaliFormatters.formatCount(totalMemberMessageBadgeCount)) } }) {
                                                            Icon(dest.icon, contentDescription = dest.titleBn)
                                                        }
                                                    dest == MemberDest.NOTIFICATIONS && unreadCount > 0 ->
                                                        BadgedBox(badge = { Badge { Text(BengaliFormatters.formatCount(unreadCount)) } }) {
                                                            Icon(dest.icon, contentDescription = dest.titleBn)
                                                        }
                                                    else -> Icon(dest.icon, contentDescription = dest.titleBn)
                                                }
                                            },
                                            label = { Text(dest.titleBn, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                                renderMemberContent(Modifier.weight(1f))
                            }
                        }
                    } else {
                        val memberCollapsedTabs = listOf(
                            CollapsedNavTab(
                                id = "dashboard",
                                titleBn = "ড্যাশবোর্ড",
                                icon = MemberDest.DASHBOARD.icon,
                                isSelected = currentDest == MemberDest.DASHBOARD,
                                onClick = { currentDest = MemberDest.DASHBOARD }
                            ),
                            CollapsedNavTab(
                                id = "savings",
                                titleBn = "সঞ্চয়",
                                icon = MemberDest.SAVINGS.icon,
                                isSelected = currentDest == MemberDest.SAVINGS,
                                onClick = { currentDest = MemberDest.SAVINGS }
                            ),
                            CollapsedNavTab(
                                id = "online_deposit",
                                titleBn = "অনলাইন জমা",
                                icon = MemberDest.ONLINE_DEPOSIT.icon,
                                isSelected = currentDest == MemberDest.ONLINE_DEPOSIT,
                                onClick = { currentDest = MemberDest.ONLINE_DEPOSIT }
                            ),
                            CollapsedNavTab(
                                id = "loans",
                                titleBn = "ঋণ",
                                icon = MemberDest.LOANS.icon,
                                isSelected = currentDest == MemberDest.LOANS,
                                onClick = { currentDest = MemberDest.LOANS }
                            )
                        )

                        val memberAllMenuEntries = listOf(
                            NavMenuEntry(
                                id = "m_dashboard",
                                titleBn = "ড্যাশবোর্ড",
                                keywords = "dashboard home",
                                category = "FINANCE",
                                icon = MemberDest.DASHBOARD.icon,
                                accentColor = SomitiBluePrimary,
                                isSelected = currentDest == MemberDest.DASHBOARD,
                                onClick = { currentDest = MemberDest.DASHBOARD }
                            ),
                            NavMenuEntry(
                                id = "m_money_ledger",
                                titleBn = "আমার হিসাব খাতা",
                                keywords = "money ledger khata statement হিসাব খাতা",
                                category = "FINANCE",
                                icon = MemberDest.MONEY_LEDGER.icon,
                                accentColor = SomitiGreenPrimary,
                                isSelected = currentDest == MemberDest.MONEY_LEDGER,
                                onClick = { currentDest = MemberDest.MONEY_LEDGER }
                            ),
                            NavMenuEntry(
                                id = "m_savings_calculator",
                                titleBn = "সঞ্চয় ও মুনাফার পরিকল্পনা",
                                keywords = "savings profit calculator dps plan ক্যালকুলেটর মুনাফা লাভ পরিকল্পনা",
                                category = "FINANCE",
                                icon = MemberDest.SAVINGS_CALCULATOR.icon,
                                accentColor = SomitiBluePrimary,
                                isSelected = currentDest == MemberDest.SAVINGS_CALCULATOR,
                                onClick = { currentDest = MemberDest.SAVINGS_CALCULATOR }
                            ),
                            NavMenuEntry(
                                id = "m_savings",
                                titleBn = "আমার সঞ্চয়",
                                keywords = "savings deposit ledger",
                                category = "FINANCE",
                                icon = MemberDest.SAVINGS.icon,
                                accentColor = SomitiBluePrimary,
                                isSelected = currentDest == MemberDest.SAVINGS,
                                onClick = { currentDest = MemberDest.SAVINGS }
                            ),
                            NavMenuEntry(
                                id = "m_online_deposit",
                                titleBn = "অনলাইন জমা",
                                keywords = "online deposit bkash nagad rocket bank",
                                category = "FINANCE",
                                icon = MemberDest.ONLINE_DEPOSIT.icon,
                                accentColor = SomitiGreenPrimary,
                                isSelected = currentDest == MemberDest.ONLINE_DEPOSIT,
                                onClick = { currentDest = MemberDest.ONLINE_DEPOSIT }
                            ),
                            NavMenuEntry(
                                id = "m_loans",
                                titleBn = "আমার ঋণ",
                                keywords = "loans installment kisti",
                                category = "FINANCE",
                                icon = MemberDest.LOANS.icon,
                                accentColor = SomitiAmberPrimary,
                                isSelected = currentDest == MemberDest.LOANS,
                                onClick = { currentDest = MemberDest.LOANS }
                            ),
                            NavMenuEntry(
                                id = "m_fdr",
                                titleBn = "আমার এফডিআর",
                                keywords = "fdr fixed deposit",
                                category = "FINANCE",
                                icon = MemberDest.FDR.icon,
                                accentColor = SomitiSkyBlue,
                                isSelected = currentDest == MemberDest.FDR,
                                onClick = { currentDest = MemberDest.FDR }
                            ),
                            NavMenuEntry(
                                id = "m_e_receipts",
                                titleBn = "ই-রসিদ পোর্টাল",
                                keywords = "e-receipt voucher slip",
                                category = "FINANCE",
                                icon = MemberDest.E_RECEIPTS.icon,
                                accentColor = SomitiBluePrimary,
                                isSelected = currentDest == MemberDest.E_RECEIPTS,
                                onClick = { currentDest = MemberDest.E_RECEIPTS }
                            ),
                            NavMenuEntry(
                                id = "m_requests",
                                titleBn = "ঋণ / উত্তোলন আবেদন",
                                keywords = "requests application withdraw loan",
                                category = "MEMBERS",
                                icon = MemberDest.REQUESTS.icon,
                                accentColor = SomitiBlueDeep,
                                isSelected = currentDest == MemberDest.REQUESTS,
                                onClick = { currentDest = MemberDest.REQUESTS }
                            ),
                            NavMenuEntry(
                                id = "m_policy_nominee",
                                titleBn = "পলিসি ও নমিনি",
                                keywords = "policy nominee নমিনি",
                                category = "MEMBERS",
                                icon = MemberDest.POLICY_NOMINEE.icon,
                                accentColor = SomitiSkyBlue,
                                isSelected = currentDest == MemberDest.POLICY_NOMINEE,
                                onClick = { currentDest = MemberDest.POLICY_NOMINEE }
                            ),
                            NavMenuEntry(
                                id = "m_profile",
                                titleBn = "আমার প্রোফাইল",
                                keywords = "profile account settings",
                                category = "MEMBERS",
                                icon = MemberDest.PROFILE.icon,
                                accentColor = SomitiBluePrimary,
                                isSelected = currentDest == MemberDest.PROFILE,
                                onClick = { currentDest = MemberDest.PROFILE }
                            ),
                            NavMenuEntry(
                                id = "m_contact_admin",
                                titleBn = "যোগাযোগ করুন (Admin)",
                                keywords = "contact admin call message phone support যোগাযোগ কল মেসেজ",
                                category = "SYSTEM",
                                icon = Icons.Rounded.SupportAgent,
                                accentColor = SomitiBlueDeep,
                                badgeCount = memberUnreadDirectChatCount,
                                onClick = { showContactAdminMenuDialog = true }
                            ),
                            NavMenuEntry(
                                id = "m_messages",
                                titleBn = "মেসেজ ও চ্যাট",
                                keywords = "messages push inbox chat চ্যাট",
                                category = "SYSTEM",
                                icon = MemberDest.MESSAGES.icon,
                                accentColor = SomitiBluePrimary,
                                badgeCount = totalMemberMessageBadgeCount,
                                isSelected = currentDest == MemberDest.MESSAGES,
                                onClick = {
                                    memberMessagesInitialTab = if (memberUnreadDirectChatCount > 0) 0 else if (unreadInboxCount > 0) 1 else 0
                                    currentDest = MemberDest.MESSAGES
                                }
                            ),
                            NavMenuEntry(
                                id = "m_call_history",
                                titleBn = "কল ইতিহাস ও অনলাইন কল",
                                keywords = "call history online audio video phone কল ইতিহাস",
                                category = "SYSTEM",
                                icon = MemberDest.CALL_HISTORY.icon,
                                accentColor = SomitiGreenPrimary,
                                isSelected = currentDest == MemberDest.CALL_HISTORY,
                                onClick = { currentDest = MemberDest.CALL_HISTORY }
                            ),
                            NavMenuEntry(
                                id = "m_media",
                                titleBn = "মিডিয়া গ্যালারি",
                                keywords = "media gallery photo video",
                                category = "SYSTEM",
                                icon = MemberDest.MEDIA_GALLERY.icon,
                                accentColor = SomitiSkyBlue,
                                isSelected = currentDest == MemberDest.MEDIA_GALLERY,
                                onClick = { currentDest = MemberDest.MEDIA_GALLERY }
                            ),
                            NavMenuEntry(
                                id = "m_notifications",
                                titleBn = "নোটিশ ও আপডেট",
                                keywords = "notice updates alert",
                                category = "SYSTEM",
                                icon = MemberDest.NOTIFICATIONS.icon,
                                accentColor = SomitiAmberPrimary,
                                badgeCount = unreadCount,
                                isSelected = currentDest == MemberDest.NOTIFICATIONS,
                                onClick = { currentDest = MemberDest.NOTIFICATIONS }
                            )
                        )

                        Box(modifier = Modifier.fillMaxSize()) {
                            Scaffold(
                                contentWindowInsets = WindowInsets.safeDrawing,
                                snackbarHost = {
                                    Box(modifier = Modifier.padding(bottom = 84.dp)) {
                                        SnackbarHost(snackbarHostState)
                                    }
                                },
                                topBar = {
                                    if (currentDest != MemberDest.DASHBOARD) {
                                        TopAppBar(
                                            title = { Text(memberTopBarTitle(currentDest), fontWeight = FontWeight.Bold) },
                                            navigationIcon = {
                                                if (currentDest in memberSubDests || currentDest != MemberDest.DASHBOARD) {
                                                    IconButton(onClick = { currentDest = MemberDest.DASHBOARD }) {
                                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "পিছনে")
                                                    }
                                                }
                                            },
                                            actions = {
                                                AnimatedRefreshButton(
                                                    isRefreshing = isRefreshing,
                                                    onClick = { viewModel.refreshAllData(memberTopBarTitle(currentDest)) },
                                                    contentDescription = "তথ্য রিফ্রেশ করুন",
                                                    tag = "member_topbar_refresh_btn"
                                                )
                                                ThreeDotTopBarMenu(
                                                    isAdmin = false,
                                                    isDarkMode = isDarkMode,
                                                    pendingSyncCount = pendingSyncCount,
                                                    onToggleDarkMode = { onSetDarkMode(!isDarkMode) },
                                                    onRefreshSync = { viewModel.refreshAllData(memberTopBarTitle(currentDest)) },
                                                    onOpenSettings = { currentDest = MemberDest.PROFILE },
                                                    onOpenNotifications = { notiTab = 0; currentDest = MemberDest.NOTIFICATIONS },
                                                    onOpenProfile = { currentDest = MemberDest.PROFILE },
                                                    onOpenSyncQueue = null,
                                                    onOpenHelp = { showHelpDialog = true },
                                                    onOpenAppInfo = { showAppInfoDialog = true },
                                                    onSignOut = performSignOut,
                                                    tag = "member_mobile_three_dot_menu"
                                                )
                                            },
                                            colors = TopAppBarDefaults.topAppBarColors(
                                                containerColor = MaterialTheme.colorScheme.surface
                                            )
                                        )
                                    }
                                }
                            ) { innerPadding ->
                                renderMemberContent(Modifier.padding(innerPadding).padding(bottom = 80.dp))
                            }

                            ExpandableBottomNavPanel(
                                collapsedTabs = memberCollapsedTabs,
                                allMenuEntries = memberAllMenuEntries,
                                roleLabel = "সদস্য পোর্টাল • ${member.memberCode}",
                                panelState = memberPanelState,
                                onPanelStateChange = { memberPanelState = it }
                            )
                        }
                    }

                    if (showContactAdminMenuDialog) {
                        val requestMenuOnlineCallPerms = rememberCallPermissionRequester { callType ->
                            showContactAdminMenuDialog = false
                            viewModel.startOnlineCall(member, callType)
                        }
                        Dialog(onDismissRequest = { showContactAdminMenuDialog = false }) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ContactAdminQuickCard(
                                        settings = settings,
                                        unreadChatCount = memberUnreadDirectChatCount,
                                        onRequestCallAdmin = {
                                            showContactAdminMenuDialog = false
                                            showCallAdminFromMenuDialog = true
                                        },
                                        onOpenDirectChat = {
                                            showContactAdminMenuDialog = false
                                            memberMessagesInitialTab = 0
                                            currentDest = MemberDest.MESSAGES
                                        },
                                        onStartOnlineAudioCall = { requestMenuOnlineCallPerms("AUDIO") },
                                        onStartOnlineVideoCall = { requestMenuOnlineCallPerms("VIDEO") },
                                        onOpenCallHistory = {
                                            showContactAdminMenuDialog = false
                                            currentDest = MemberDest.CALL_HISTORY
                                        },
                                        modifier = Modifier.testTag("member_menu_contact_admin_card")
                                    )
                                    TextButton(
                                        onClick = { showContactAdminMenuDialog = false },
                                        modifier = Modifier.align(Alignment.End)
                                    ) {
                                        Text("বন্ধ করুন")
                                    }
                                }
                            }
                        }
                    }

                    if (showCallAdminFromMenuDialog) {
                        DialConfirmationDialog(
                            recipientName = settings.societyNameBn.ifBlank { "সমিতি এডমিন" },
                            recipientRoleLabel = "সমিতি হেল্পলাইন",
                            phoneNumber = settings.contactPhone,
                            extraNote = settings.adminContactHoursNote,
                            onDismiss = { showCallAdminFromMenuDialog = false },
                            onConfirmCall = { sanitized ->
                                showCallAdminFromMenuDialog = false
                                launchPhoneDialer(context, sanitized) { err ->
                                    Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
    }

        val isAdminOverlayViewer = accessState == UserAccessState.SUPER_ADMIN
        if (activeCallUiState.session != null) {
            ActiveOnlineCallOverlay(
                uiState = activeCallUiState,
                isAdminViewer = isAdminOverlayViewer,
                onToggleMute = viewModel::toggleCallMute,
                onToggleCamera = viewModel::toggleCallCamera,
                onSwitchCamera = viewModel::switchCallCamera,
                onToggleSpeaker = viewModel::toggleCallSpeaker,
                onEndCall = viewModel::endCurrentCall
            )
        } else if (incomingRingingCall != null) {
            IncomingCallOverlay(
                call = incomingRingingCall!!,
                isAdminViewer = isAdminOverlayViewer,
                onAccept = { viewModel.acceptIncomingCall(incomingRingingCall!!) },
                onReject = { viewModel.rejectIncomingCall(incomingRingingCall!!) }
            )
        }
    }
}

@Composable
private fun AccountActivationSmsConsentDialog(
    record: SmsLogRecord,
    onConfirmAndRetry: () -> Unit,
    onKeepPending: () -> Unit
) {
    val context = LocalContext.current
    var showRestrictedGuide by remember { mutableStateOf(false) }

    val sendSmsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        SmsPermissionHelper.markPermissionRequested(context, Manifest.permission.SEND_SMS)
        if (granted) {
            onConfirmAndRetry()
        } else {
            val status = SmsPermissionHelper.evaluateSendSmsStatus(context)
            if (status == SmsPermissionStatus.PERMANENTLY_DENIED_OR_RESTRICTED) {
                showRestrictedGuide = true
            } else {
                onKeepPending()
            }
        }
    }

    if (showRestrictedGuide) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                showRestrictedGuide = false
                onKeepPending()
            },
            icon = { Icon(Icons.Rounded.Settings, contentDescription = null, tint = SomitiBluePrimary) },
            title = { Text("SMS অনুমতি সেটিংস থেকে চালু করুন", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "নতুন সদস্যের অ্যাকাউন্ট সক্রিয় হয়েছে এবং স্বাগত SMS অপেক্ষমাণ রাখা হয়েছে। আপনার ফোনে SMS অনুমতি বন্ধ থাকলে App Info → (⋮) Allow restricted settings → Permissions → SMS Allow দিয়ে SMS ইতিহাস থেকে 'আবার পাঠান' ট্যাপ করুন।",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        showRestrictedGuide = false
                        onKeepPending()
                        SmsPermissionHelper.openAppInfoSettings(context)
                    }
                ) {
                    Text("অ্যাপ সেটিংস খুলুন")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRestrictedGuide = false
                        onKeepPending()
                    }
                ) {
                    Text("অপেক্ষমাণ রাখুন")
                }
            }
        )
        return
    }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onKeepPending,
        icon = { Icon(Icons.Rounded.SimCard, contentDescription = null, tint = SomitiBluePrimary) },
        title = { Text("নতুন সদস্যের স্বাগত SMS পাঠান", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "সদস্য ${record.recipientName} (${record.phoneNumber})-এর অ্যাকাউন্ট সক্রিয় হয়েছে। আপনার অনুমতি ও সম্মতি দিলে ফোনের সিম কার্ড থেকে স্বয়ংক্রিয়ভাবে নিচের বাংলা স্বাগত SMS-টি পাঠানো হবে এবং পরবর্তী নতুন সদস্য তৈরির সময়েও স্বয়ংক্রিয়ভাবে যাবে:",
                    style = MaterialTheme.typography.bodySmall
                )
                androidx.compose.material3.Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = record.message,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Text(
                    text = "• স্বাভাবিক সিম SMS চার্জ প্রযোজ্য • পাসওয়ার্ড কখনোই SMS-এ পাঠানো হয় না।",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.Button(
                onClick = {
                    if (DirectSmsEngine.hasSendSmsPermission(context)) {
                        onConfirmAndRetry()
                    } else if (SmsPermissionHelper.evaluateSendSmsStatus(context) == SmsPermissionStatus.PERMANENTLY_DENIED_OR_RESTRICTED) {
                        showRestrictedGuide = true
                    } else {
                        sendSmsLauncher.launch(Manifest.permission.SEND_SMS)
                    }
                },
                modifier = Modifier.testTag("account_sms_consent_confirm_btn")
            ) {
                Text("সম্মতি দিচ্ছি ও পাঠান")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onKeepPending,
                modifier = Modifier.testTag("account_sms_consent_later_btn")
            ) {
                Text("পরে পাঠাবো (অপেক্ষমাণ রাখুন)")
            }
        }
    )
}
