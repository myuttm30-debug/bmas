package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import com.example.auth.AuthSessionSummary
import com.example.auth.GoogleAuthIntentHolder
import com.example.auth.GoogleAuthLaunchIntent
import com.example.auth.readTokenAuthClaims
import com.example.auth.resolveVerifiedGoogleSession
import com.example.data.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.example.media.MediaStorageManager
import com.example.messaging.FcmTokenManager
import com.example.messaging.SomitiNotificationHelper
import com.example.payment.GatewayAvailability
import com.example.payment.PayableCalculator
import com.example.payment.PaymentApiClient
import com.example.payment.PaymentInitResult
import com.example.payment.PaymentVerifyResult
import com.example.offline.MergedOfflineResult
import com.example.offline.OfflineBaseSnapshot
import com.example.offline.OfflineDao
import com.example.offline.OfflineEntityTypes
import com.example.offline.OfflineOpTypes
import com.example.offline.OfflineSnapshotEntity
import com.example.offline.OfflineSnapshotSerializer
import com.example.offline.OfflineStateMerger
import com.example.offline.OfflineSyncEngine
import com.example.offline.OfflineSyncStatuses
import com.example.offline.PendingOperationEntity
import com.example.offline.SomitiOfflineDatabase
import com.example.offline.SyncBatchResult
import com.example.sms.AdminAlertLogStore
import com.example.sms.DirectSmsEngine
import com.example.sms.LocalSmsStore
import com.example.sms.MemberTransactionSmsFormatter
import com.example.sms.SmsSegmentCalculator
import com.example.util.BengaliFormatters
import com.example.util.NetworkConnectivityMonitor
import com.example.util.PhoneAndInputValidator
import com.example.util.PhoneAuthValidator
import com.example.util.SavingsTermHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID

private data class MemberGateBundle(
    val member: Member?,
    val ownApplication: MemberApplication?,
    val settings: SocietySettings,
    val settingsReady: Boolean,
    val formRequested: Boolean
)

class SocietyViewModel(
    internal val repository: SocietyRepository,
    val currentUserId: String,
    val currentUserDisplayName: String?,
    internal val appContext: Context? = null
) : ViewModel() {

    private val _accessState = MutableStateFlow(UserAccessState.LOADING)
    val accessState: StateFlow<UserAccessState> = _accessState.asStateFlow()

    private val _loadingStage = MutableStateFlow(LoadingStageState())
    val loadingStage: StateFlow<LoadingStageState> = _loadingStage.asStateFlow()

    internal val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private val _memberGateDiagnostic = MutableStateFlow<MemberGateDiagnostic?>(null)
    val memberGateDiagnostic: StateFlow<MemberGateDiagnostic?> = _memberGateDiagnostic.asStateFlow()

    internal val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isQuotaExceeded = MutableStateFlow(false)
    val isQuotaExceeded: StateFlow<Boolean> = _isQuotaExceeded.asStateFlow()

    // Live Data Synchronization & Manual Refresh State
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    internal val _isOnline = MutableStateFlow(
        appContext?.let { NetworkConnectivityMonitor.isCurrentlyOnline(it) } ?: true
    )
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _lastSyncedTimeLabel = MutableStateFlow("")
    val lastSyncedTimeLabel: StateFlow<String> = _lastSyncedTimeLabel.asStateFlow()

    internal val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    // Offline Room Database & FIFO Sync Engine
    internal val offlineDao: OfflineDao? = appContext?.let {
        SomitiOfflineDatabase.getInstance(it).offlineDao()
    }
    internal val offlineSyncEngine: OfflineSyncEngine? = offlineDao?.let {
        OfflineSyncEngine(it, repository)
    }

    private val _isSyncingQueue = MutableStateFlow(false)
    val pendingOperations: StateFlow<List<PendingOperationEntity>> =
        (offlineDao?.observePendingQueue() ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val syncIndicatorState: StateFlow<SyncIndicatorState> = combine(
        _isOnline,
        _isSyncingQueue,
        _isRefreshing,
        pendingOperations
    ) { online, syncingQueue, refreshing, queue ->
        when {
            !online -> SyncIndicatorState.OFFLINE
            syncingQueue || refreshing -> SyncIndicatorState.SYNCING
            queue.isNotEmpty() -> SyncIndicatorState.SYNC_PENDING
            else -> SyncIndicatorState.ONLINE_ALL_SYNCED
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SyncIndicatorState.ONLINE_ALL_SYNCED)

    internal val baseSnapshot = MutableStateFlow(OfflineBaseSnapshot())

    val mergedOfflineState: StateFlow<MergedOfflineResult> = combine(
        baseSnapshot,
        pendingOperations
    ) { base, queue ->
        OfflineStateMerger.merge(base, queue)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        MergedOfflineResult(OfflineBaseSnapshot(), emptySet(), 0, false)
    )

    val pendingEntityIds: StateFlow<Set<String>> = mergedOfflineState
        .map { it.pendingEntityIds }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val pendingSyncCount: StateFlow<Int> = mergedOfflineState
        .map { it.pendingOperationsCount }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val settings: StateFlow<SocietySettings> = mergedOfflineState
        .map { it.snapshot.settings }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SocietySettings())

    internal val _currentMember = MutableStateFlow<Member?>(null)
    val currentMember: StateFlow<Member?> = _currentMember.asStateFlow()

    val members: StateFlow<List<Member>> = mergedOfflineState
        .map { it.snapshot.members }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _admins = MutableStateFlow<List<AdminRecord>>(emptyList())
    val admins: StateFlow<List<AdminRecord>> = _admins.asStateFlow()

    private val _memberApplications = MutableStateFlow<List<MemberApplication>>(emptyList())
    val memberApplications: StateFlow<List<MemberApplication>> = _memberApplications.asStateFlow()

    private val _ownMemberApplication = MutableStateFlow<MemberApplication?>(null)
    val ownMemberApplication: StateFlow<MemberApplication?> = _ownMemberApplication.asStateFlow()

    private val _applicationFormRequested = MutableStateFlow(
        GoogleAuthIntentHolder.peek() == GoogleAuthLaunchIntent.APPLY_AS_MEMBER
    )
    private val _applicationSubmitBusy = MutableStateFlow(false)
    val applicationSubmitBusy: StateFlow<Boolean> = _applicationSubmitBusy.asStateFlow()

    private val _passwordResetRequests = MutableStateFlow<List<PasswordResetRequest>>(emptyList())
    val passwordResetRequests: StateFlow<List<PasswordResetRequest>> = _passwordResetRequests.asStateFlow()

    val savings: StateFlow<List<SavingsTransaction>> = mergedOfflineState
        .map { it.snapshot.savings }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val loans: StateFlow<List<LoanRecord>> = mergedOfflineState
        .map { it.snapshot.loans }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val repayments: StateFlow<List<LoanRepayment>> = mergedOfflineState
        .map { it.snapshot.repayments }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val expenses: StateFlow<List<Expense>> = mergedOfflineState
        .map { it.snapshot.expenses }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val areas: StateFlow<List<AreaRecord>> = mergedOfflineState
        .map { it.snapshot.areas }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val committeeMembers: StateFlow<List<CommitteeMemberRecord>> = mergedOfflineState
        .map { it.snapshot.committeeMembers }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val products: StateFlow<List<SocietyProductRecord>> = mergedOfflineState
        .map { it.snapshot.products }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val welfareTransactions: StateFlow<List<WelfareTransaction>> = mergedOfflineState
        .map { it.snapshot.welfareTransactions }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val bankAccounts: StateFlow<List<BankAccountRecord>> = mergedOfflineState
        .map { it.snapshot.bankAccounts }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val bankTransactions: StateFlow<List<BankTransactionRecord>> = mergedOfflineState
        .map { it.snapshot.bankTransactions }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val staffSalaries: StateFlow<List<StaffSalaryRecord>> = mergedOfflineState
        .map { it.snapshot.staffSalaries }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val financialAdjustments: StateFlow<List<FinancialAdjustmentRecord>> = mergedOfflineState
        .map { it.snapshot.financialAdjustments }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _requests = MutableStateFlow<List<MemberRequest>>(emptyList())
    val requests: StateFlow<List<MemberRequest>> = _requests.asStateFlow()

    private val _notifications = MutableStateFlow<List<NotificationItem>>(emptyList())
    val notifications: StateFlow<List<NotificationItem>> = _notifications.asStateFlow()

    private val _updates = MutableStateFlow<List<SocietyUpdate>>(emptyList())
    val updates: StateFlow<List<SocietyUpdate>> = _updates.asStateFlow()

    private val _activityLogs = MutableStateFlow<List<ActivityLog>>(emptyList())
    val activityLogs: StateFlow<List<ActivityLog>> = _activityLogs.asStateFlow()

    private val _fdrAccounts = MutableStateFlow<List<FdrAccount>>(emptyList())
    val fdrAccounts: StateFlow<List<FdrAccount>> = _fdrAccounts.asStateFlow()

    // Direct SIM SMS state (Strictly Super Admin ONLY)
    internal val localSmsStore: LocalSmsStore? = appContext?.let { LocalSmsStore(it) }
    internal val directSmsEngine: DirectSmsEngine? = appContext?.let { DirectSmsEngine(it) }
    internal val adminAlertLogStore: AdminAlertLogStore? = appContext?.let { AdminAlertLogStore(it) }
    private var bulkSmsJob: Job? = null

    internal val _adminNotificationPhone = MutableStateFlow("")
    val adminNotificationPhone: StateFlow<String> = _adminNotificationPhone.asStateFlow()

    internal val _localAdminAlertLogs = MutableStateFlow<List<AdminTransactionAlertRecord>>(emptyList())
    internal val _cloudAdminAlertLogs = MutableStateFlow<List<AdminTransactionAlertRecord>>(emptyList())
    val adminTransactionAlerts: StateFlow<List<AdminTransactionAlertRecord>> = combine(
        _localAdminAlertLogs,
        _cloudAdminAlertLogs
    ) { local, cloud ->
        mergeAdminTransactionAlerts(local, cloud)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _cachedSmsMembers = MutableStateFlow<List<Member>>(emptyList())
    internal val _localSmsHistory = MutableStateFlow<List<SmsLogRecord>>(emptyList())
    internal val _cloudSmsHistory = MutableStateFlow<List<SmsLogRecord>>(emptyList())
    private val _availableSims = MutableStateFlow<List<SimCardInfo>>(listOf(SimCardInfo()))
    val availableSims: StateFlow<List<SimCardInfo>> = _availableSims.asStateFlow()

    internal val _pendingAccountSmsConsentPrompt = MutableStateFlow<SmsLogRecord?>(null)
    val pendingAccountSmsConsentPrompt: StateFlow<SmsLogRecord?> = _pendingAccountSmsConsentPrompt.asStateFlow()

    internal val _memberAccountSmsEnabled = MutableStateFlow(
        adminAlertLogStore?.isMemberAccountSmsEnabled() ?: true
    )
    val memberAccountSmsEnabled: StateFlow<Boolean> = _memberAccountSmsEnabled.asStateFlow()

    private val _smsBulkProgress = MutableStateFlow(SmsBulkProgress())
    val smsBulkProgress: StateFlow<SmsBulkProgress> = _smsBulkProgress.asStateFlow()

    val smsSelectableMembers: StateFlow<List<Member>> = combine(members, _cachedSmsMembers) { live, cached ->
        if (live.isNotEmpty()) live else cached
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val smsHistory: StateFlow<List<SmsLogRecord>> = combine(_localSmsHistory, _cloudSmsHistory) { local, cloud ->
        val merged = LinkedHashMap<String, SmsLogRecord>()
        cloud.forEach { rec ->
            val key = rec.smsCode.ifBlank { rec.id }
            if (key.isNotBlank()) merged[key] = rec.copy(isSyncedToCloud = true)
        }
        local.forEach { localRec ->
            val key = localRec.smsCode.ifBlank { localRec.id }
            if (key.isNotBlank()) {
                val existing = merged[key]
                if (existing == null) {
                    merged[key] = localRec
                } else {
                    val preferLocal = !localRec.isSyncedToCloud ||
                        localRec.attemptCount > existing.attemptCount ||
                        smsStatusPriority(localRec.status) > smsStatusPriority(existing.status)
                    merged[key] = if (preferLocal) {
                        localRec.copy(isSyncedToCloud = localRec.isSyncedToCloud && existing.status == localRec.status)
                    } else {
                        existing.copy(isSyncedToCloud = true)
                    }
                }
            }
        }
        merged.values.sortedByDescending { it.effectiveSortMillis() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val syncedMaturedFdrIds = mutableSetOf<String>()
    private val syncedExpiredMemberIds = mutableSetOf<String>()
    private var backendExpiryCheckTriggered = false

    // Internet Messaging, Push Notifications & Independent Delivery Tracking
    private val _societyMessages = MutableStateFlow<List<SocietyMessage>>(emptyList())
    val societyMessages: StateFlow<List<SocietyMessage>> = _societyMessages.asStateFlow()

    private val _inboxNotifications = MutableStateFlow<List<UserInboxNotification>>(emptyList())
    val inboxNotifications: StateFlow<List<UserInboxNotification>> = _inboxNotifications.asStateFlow()

    private val _deviceTokens = MutableStateFlow<List<DeviceTokenRecord>>(emptyList())
    val deviceTokens: StateFlow<List<DeviceTokenRecord>> = _deviceTokens.asStateFlow()

    private val _deliveryStatuses = MutableStateFlow<List<MessageDeliveryStatus>>(emptyList())
    val deliveryStatuses: StateFlow<List<MessageDeliveryStatus>> = _deliveryStatuses.asStateFlow()

    private val _fcmTokenRegistered = MutableStateFlow(false)
    val fcmTokenRegistered: StateFlow<Boolean> = _fcmTokenRegistered.asStateFlow()

    // Active Google Auth Session State
    private val _authSessionSummary = MutableStateFlow(AuthSessionSummary(uid = currentUserId))
    val authSessionSummary: StateFlow<AuthSessionSummary> = _authSessionSummary.asStateFlow()

    // Admin Media Gallery & Global Announcement Images (real-time synced to members)
    private val _mediaPosts = MutableStateFlow<List<MediaGalleryPost>>(emptyList())
    val mediaPosts: StateFlow<List<MediaGalleryPost>> = _mediaPosts.asStateFlow()

    private val _mediaComments = MutableStateFlow<List<MediaComment>>(emptyList())
    val mediaComments: StateFlow<List<MediaComment>> = _mediaComments.asStateFlow()

    private val _mediaUploadProgress = MutableStateFlow(MediaUploadProgress())
    val mediaUploadProgress: StateFlow<MediaUploadProgress> = _mediaUploadProgress.asStateFlow()

    // Firebase Storage HD Diagnostic State (Super Admin)
    private val _storageHealthStatus = MutableStateFlow(StorageHealthStatus())
    val storageHealthStatus: StateFlow<StorageHealthStatus> = _storageHealthStatus.asStateFlow()

    // Complete App Reset Audit, Cascading Member Deletion Preview & Verification Report
    private val _financialResetPreview = MutableStateFlow<FinancialResetPreview?>(null)
    val financialResetPreview: StateFlow<FinancialResetPreview?> = _financialResetPreview.asStateFlow()

    private val _memberDeletionPreview = MutableStateFlow<MemberDeletionPreview?>(null)
    val memberDeletionPreview: StateFlow<MemberDeletionPreview?> = _memberDeletionPreview.asStateFlow()

    private val _isLoadingDeletionPreview = MutableStateFlow(false)
    val isLoadingDeletionPreview: StateFlow<Boolean> = _isLoadingDeletionPreview.asStateFlow()

    // Online Payments, E-Receipts, Nominees, and Real-Time Admin Notifications
    internal val paymentApiClient = PaymentApiClient()

    internal val _payments = MutableStateFlow<List<PaymentTransactionRecord>>(emptyList())
    val payments: StateFlow<List<PaymentTransactionRecord>> = _payments.asStateFlow()

    internal val _eReceipts = MutableStateFlow<List<EReceiptRecord>>(emptyList())
    val eReceipts: StateFlow<List<EReceiptRecord>> = _eReceipts.asStateFlow()

    internal val _nominees = MutableStateFlow<List<NomineeRecord>>(emptyList())
    val nominees: StateFlow<List<NomineeRecord>> = _nominees.asStateFlow()

    internal val _finePayments = MutableStateFlow<List<FinePaymentRecord>>(emptyList())
    val finePayments: StateFlow<List<FinePaymentRecord>> = _finePayments.asStateFlow()

    internal val _memberLedgerEntries = MutableStateFlow<List<MemberLedgerEntry>>(emptyList())
    val memberLedgerEntries: StateFlow<List<MemberLedgerEntry>> = _memberLedgerEntries.asStateFlow()

    internal val _savingsProfitPlans = MutableStateFlow<List<SavingsProfitPlan>>(emptyList())
    val savingsProfitPlans: StateFlow<List<SavingsProfitPlan>> = _savingsProfitPlans.asStateFlow()

    internal val _fdrOffers = MutableStateFlow<List<FdrOffer>>(emptyList())
    val fdrOffers: StateFlow<List<FdrOffer>> = _fdrOffers.asStateFlow()

    internal val _fdrOfferInterests = MutableStateFlow<List<FdrOfferInterest>>(emptyList())
    val fdrOfferInterests: StateFlow<List<FdrOfferInterest>> = _fdrOfferInterests.asStateFlow()

    val memberPayableBreakdown: StateFlow<MemberPayableBreakdown> = combine(
        _currentMember,
        loans
    ) { member, loanList ->
        PayableCalculator.calculate(member, loanList)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, MemberPayableBreakdown())

    internal val _adminNotifications = MutableStateFlow<List<AdminNotificationRecord>>(emptyList())
    val adminNotifications: StateFlow<List<AdminNotificationRecord>> = _adminNotifications.asStateFlow()

    val unreadAdminNotificationCount: StateFlow<Int> = _adminNotifications
        .map { list -> list.count { !it.read } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val adminPaymentSummary: StateFlow<AdminPaymentSummary> = _payments
        .map { list ->
            val today = BengaliFormatters.todayIsoDate()
            val thisMonth = BengaliFormatters.currentYearMonth()
            val succeeded = list.filter { it.status == "SUCCESS" }
            val datePrefixOf: (PaymentTransactionRecord) -> String = { rec ->
                rec.completedAt?.toDate()?.let { d ->
                    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(d)
                } ?: rec.createdAt?.toDate()?.let { d ->
                    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(d)
                } ?: rec.dateKey
            }
            AdminPaymentSummary(
                totalOnlineAmount = succeeded.sumOf { it.amount },
                todayAmount = succeeded.filter { datePrefixOf(it).startsWith(today) }.sumOf { it.amount },
                monthlyAmount = succeeded.filter { datePrefixOf(it).startsWith(thisMonth) }.sumOf { it.amount },
                bkashTotal = succeeded.filter { it.provider == "BKASH" }.sumOf { it.amount },
                nagadTotal = succeeded.filter { it.provider == "NAGAD" }.sumOf { it.amount },
                rocketTotal = succeeded.filter { it.provider == "ROCKET" }.sumOf { it.amount },
                bankTotal = succeeded.filter { it.provider == "BANK" }.sumOf { it.amount },
                pendingCount = list.count { it.status == "PENDING" || it.status == "PENDING_VERIFICATION" },
                successCount = succeeded.size,
                failedOrCancelledCount = list.count { it.status == "FAILED" || it.status == "CANCELLED" },
                refundedCount = list.count { it.status == "REFUNDED" }
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AdminPaymentSummary())

    internal val _gatewayAvailability = MutableStateFlow(GatewayAvailability())
    val gatewayAvailability: StateFlow<GatewayAvailability> = _gatewayAvailability.asStateFlow()

    internal val _isSubmittingPayment = MutableStateFlow(false)
    val isSubmittingPayment: StateFlow<Boolean> = _isSubmittingPayment.asStateFlow()

    internal val _lastPaymentInitResult = MutableStateFlow<PaymentInitResult?>(null)
    val lastPaymentInitResult: StateFlow<PaymentInitResult?> = _lastPaymentInitResult.asStateFlow()

    internal val _lastPaymentVerifyResult = MutableStateFlow<PaymentVerifyResult?>(null)
    val lastPaymentVerifyResult: StateFlow<PaymentVerifyResult?> = _lastPaymentVerifyResult.asStateFlow()

    private val _lastCleanupReport = MutableStateFlow<CascadeCleanupReport?>(null)
    val lastCleanupReport: StateFlow<CascadeCleanupReport?> = _lastCleanupReport.asStateFlow()

    private val _settingsLoaded = MutableStateFlow(false)

    private val acknowledgedDeliveryIds = mutableSetOf<String>()

    internal val _directThreads = MutableStateFlow<List<DirectMessageThread>>(emptyList())
    val directThreads: StateFlow<List<DirectMessageThread>> = _directThreads.asStateFlow()

    internal val _activeDirectChatMemberId = MutableStateFlow("")
    val activeDirectChatMemberId: StateFlow<String> = _activeDirectChatMemberId.asStateFlow()

    internal val _activeChatMessages = MutableStateFlow<List<DirectChatMessage>>(emptyList())
    val activeChatMessages: StateFlow<List<DirectChatMessage>> = _activeChatMessages.asStateFlow()

    internal val _directChatSending = MutableStateFlow(false)
    val directChatSending: StateFlow<Boolean> = _directChatSending.asStateFlow()

    internal var activeChatListenerJob: Job? = null

    // Online WebRTC Audio/Video Calls State & Resources
    internal val _callSessions = MutableStateFlow<List<CallSessionRecord>>(emptyList())
    val callSessions: StateFlow<List<CallSessionRecord>> = _callSessions.asStateFlow()

    internal val _deepLinkedIncomingCall = MutableStateFlow<CallSessionRecord?>(null)
    internal val _dismissedIncomingCallIds = MutableStateFlow<Set<String>>(emptySet())
    internal val _activeCallUiState = MutableStateFlow(ActiveCallUiState())
    val activeCallUiState: StateFlow<ActiveCallUiState> = _activeCallUiState.asStateFlow()

    val incomingRingingCall: StateFlow<CallSessionRecord?> = combine(
        _callSessions,
        _deepLinkedIncomingCall,
        _activeCallUiState,
        _dismissedIncomingCallIds,
        _accessState
    ) { list, deepLinked, activeCall, dismissed, access ->
        resolveIncomingRingingCall(
            sessions = list,
            deepLinked = deepLinked,
            activeCallCode = activeCall.session?.callCode.orEmpty(),
            dismissedCodes = dismissed,
            currentUid = currentUserId,
            isAdmin = access == UserAccessState.SUPER_ADMIN
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    internal var activeWebRtcClient: com.example.calling.WebRtcCallClient? = null
    internal var activeCallSessionJob: Job? = null
    internal var activeIceCandidatesJob: Job? = null
    internal var callTimerJob: Job? = null
    internal var callRingTimeoutJob: Job? = null
    internal val processedRemoteIceIds = mutableSetOf<String>()
    internal val pendingLocalIceCandidates = mutableListOf<org.webrtc.IceCandidate>()
    internal val localIceLock = Any()
    internal var currentSignalingCallId: String = ""
    internal var currentCallMemberUid: String = ""
    internal var currentCallIsOutgoing: Boolean = false
    internal var remoteAnswerApplied: Boolean = false
    internal var callEndingInProgress: Boolean = false

    val unreadInboxMessageCount: StateFlow<Int> = _inboxNotifications
        .map { list -> list.count { !it.read } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val totalUnreadDirectMessagesForAdmin: StateFlow<Int> = _directThreads
        .map { list -> list.sumOf { it.unreadForAdmin.coerceAtLeast(0) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val memberUnreadDirectChatCount: StateFlow<Int> = _directThreads
        .map { list -> list.sumOf { it.unreadForMember.coerceAtLeast(0) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val totalMemberMessageBadgeCount: StateFlow<Int> = combine(
        unreadInboxMessageCount,
        memberUnreadDirectChatCount
    ) { inboxUnread, directUnread -> inboxUnread + directUnread }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val messagingAnalytics: StateFlow<MessagingAnalyticsSummary> = combine(
        _societyMessages,
        _inboxNotifications,
        _deliveryStatuses,
        _deviceTokens
    ) { campaigns, inboxList, deliveries, tokens ->
        val inboxRows = deliveries.filter { it.channel == "INTERNET_INBOX" }
        val pushRows = deliveries.filter { it.channel == "FCM_PUSH" }
        val simRows = deliveries.filter { it.channel == "SIM_SMS" }
        MessagingAnalyticsSummary(
            totalCampaigns = campaigns.size,
            totalInboxDeliveries = inboxRows.size,
            readCount = inboxList.count { it.read },
            unreadCount = inboxList.count { !it.read },
            pushAcceptedOrQueued = pushRows.count { it.status in listOf("QUEUED_FOR_PUSH", "FCM_ACCEPTED", "PUSH_DISPLAYED") },
            pushDisplayedCount = pushRows.count { it.status == "PUSH_DISPLAYED" },
            pushFailedOrNoToken = pushRows.count { it.status in listOf("PUSH_FAILED", "NO_FCM_TOKEN") },
            simDispatchedCount = simRows.count { it.status in listOf("SENT_TO_NETWORK", "DELIVERED") },
            simFailedCount = simRows.count { it.status in listOf("FAILED", "NO_PHONE") },
            activeRegisteredDevices = tokens.count { it.active && it.fcmToken.isNotBlank() }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), MessagingAnalyticsSummary())

    val fdrSummaryStats: StateFlow<FdrSummaryStats> = _fdrAccounts
        .map { list ->
            val today = BengaliFormatters.todayIsoDate()
            val validForTotals = list.filter { it.effectiveStatus(today) != "CANCELLED" }
            FdrSummaryStats(
                totalAccounts = list.size,
                activeAccounts = list.count { it.effectiveStatus(today) == "ACTIVE" },
                maturedAccounts = list.count { it.effectiveStatus(today) == "MATURED" },
                closedAccounts = list.count { it.effectiveStatus(today) == "CLOSED" },
                cancelledAccounts = list.count { it.effectiveStatus(today) == "CANCELLED" },
                totalDeposits = validForTotals.sumOf { it.depositAmount },
                totalExpectedProfit = validForTotals.sumOf { it.expectedProfit },
                totalMaturityAmount = validForTotals.sumOf { it.maturityAmount }
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), FdrSummaryStats())

    val unreadNotificationCount: StateFlow<Int> = _notifications
        .combine(_accessState) { list, _ ->
            list.count { currentUserId !in it.readByUids }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    /**
     * Real-time calculated Dashboard Statistics directly from live Firestore collections.
     * Zero fake or hardcoded financial numbers.
     */
    val dashboardStats: StateFlow<DashboardStats> = combine(
        mergedOfflineState,
        _requests
    ) { merged, requestList ->
        val snap = merged.snapshot
        val memberList = snap.members
        val savingsList = snap.savings
        val loanList = snap.loans
        val financeEntries = snap.expenses
        val repaymentList = snap.repayments
        val currentMonth = BengaliFormatters.currentYearMonth()

        val totalDeposits = savingsList.filter { it.type == "DEPOSIT" }.sumOf { it.amount }
        val totalWithdrawals = savingsList.filter { it.type == "WITHDRAWAL" }.sumOf { it.amount }
        val totalSavings = (totalDeposits - totalWithdrawals).coerceAtLeast(0.0)

        val disbursedLoans = loanList.filter { it.status in listOf("APPROVED", "ACTIVE", "OVERDUE", "COMPLETED") }
        val totalLoanDistribution = disbursedLoans.sumOf { it.principalAmount }
        val totalLoanRepaid = loanList.sumOf { it.paidAmount }
        val totalOutstandingLoans = loanList
            .filter { it.status in listOf("APPROVED", "ACTIVE", "OVERDUE") }
            .sumOf { it.remainingBalance }

        val pureExpenses = financeEntries.filter { !it.entryType.equals("INCOME", ignoreCase = true) }
        val pureIncomes = financeEntries.filter { it.entryType.equals("INCOME", ignoreCase = true) }
        val totalExpenses = pureExpenses.sumOf { it.amount }
        val totalOtherIncome = pureIncomes.sumOf { it.amount }
        val availableBalance = totalSavings + totalLoanRepaid + totalOtherIncome - totalLoanDistribution - totalExpenses

        val monthlyDeposits = savingsList
            .filter { it.type == "DEPOSIT" && it.depositDate.startsWith(currentMonth) }
            .sumOf { it.amount }
        val monthlyWithdrawals = savingsList
            .filter { it.type == "WITHDRAWAL" && it.depositDate.startsWith(currentMonth) }
            .sumOf { it.amount }
        val monthlyLoansDisbursed = disbursedLoans
            .filter { it.applicationDate.startsWith(currentMonth) }
            .sumOf { it.principalAmount }
        val monthlyExpenses = pureExpenses
            .filter { it.expenseDate.startsWith(currentMonth) }
            .sumOf { it.amount }
        val monthlyOtherIncome = pureIncomes
            .filter { it.expenseDate.startsWith(currentMonth) }
            .sumOf { it.amount }
        val monthlyRep = repaymentList
            .filter { it.paymentDate.startsWith(currentMonth) }
            .sumOf { it.amount }

        val regularMembers = memberList.filter { !it.role.equals("SUPER_ADMIN", ignoreCase = true) }

        DashboardStats(
            totalMembers = regularMembers.size,
            activeMembers = regularMembers.count { it.status == "ACTIVE" },
            pendingMembers = regularMembers.count { it.status == "PENDING" },
            totalSavings = totalSavings,
            totalDeposits = totalDeposits,
            totalWithdrawals = totalWithdrawals,
            totalLoanDistribution = totalLoanDistribution,
            totalLoanRepaid = totalLoanRepaid,
            totalOutstandingLoans = totalOutstandingLoans,
            totalExpenses = totalExpenses,
            availableBalance = availableBalance,
            pendingRequestsCount = requestList.count { it.status == "PENDING" },
            pendingLoansCount = loanList.count { it.status == "PENDING" },
            monthlyDeposits = monthlyDeposits,
            monthlyWithdrawals = monthlyWithdrawals,
            monthlyLoansDisbursed = monthlyLoansDisbursed,
            monthlyRepayments = monthlyRep,
            monthlyExpenses = monthlyExpenses,
            totalOtherIncome = totalOtherIncome,
            monthlyOtherIncome = monthlyOtherIncome,
            isPendingLocalBalance = merged.hasPendingFinancialBalance,
            pendingSyncCount = merged.pendingOperationsCount
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DashboardStats())

    private val listenerJobs = mutableListOf<Job>()
    private val activeAdminSecondaryKeys = mutableSetOf<String>()
    private val memberDataStreamJobs = mutableListOf<Job>()
    private var memberDataStreamsActive = false
    private var networkMonitorJob: Job? = null
    private var lastForegroundSyncMs: Long = 0L
    private var lastManualSyncMs: Long = 0L
    private var wasOffline: Boolean = !_isOnline.value
    private var childBackfillTriggered: Boolean = false
    private var memoryChildRepairTriggered: Boolean = false
    private var legacyPlansBackfillTriggered: Boolean = false

    init {
        loadSnapshotsFromRoom()
        startNetworkMonitor()
        initializeSession()
    }

    private fun loadSnapshotsFromRoom() {
        val dao = offlineDao ?: return
        viewModelScope.launch {
            val all = withContext(Dispatchers.IO) { dao.getAllSnapshots() }
            if (all.isEmpty()) return@launch
            val byKey = all.associateBy { it.collectionKey }
            baseSnapshot.update { prev ->
                prev.copy(
                    settings = byKey[OfflineSnapshotSerializer.KEY_SETTINGS]?.payloadJson
                        ?.let { OfflineSnapshotSerializer.deserializeSettings(it) } ?: prev.settings,
                    members = byKey[OfflineSnapshotSerializer.KEY_MEMBERS]?.payloadJson
                        ?.let { OfflineSnapshotSerializer.deserializeMembers(it) } ?: prev.members,
                    savings = byKey[OfflineSnapshotSerializer.KEY_SAVINGS]?.payloadJson
                        ?.let { OfflineSnapshotSerializer.deserializeSavings(it) } ?: prev.savings,
                    loans = byKey[OfflineSnapshotSerializer.KEY_LOANS]?.payloadJson
                        ?.let { OfflineSnapshotSerializer.deserializeLoans(it) } ?: prev.loans,
                    repayments = byKey[OfflineSnapshotSerializer.KEY_REPAYMENTS]?.payloadJson
                        ?.let { OfflineSnapshotSerializer.deserializeRepayments(it) } ?: prev.repayments,
                    expenses = byKey[OfflineSnapshotSerializer.KEY_EXPENSES]?.payloadJson
                        ?.let { OfflineSnapshotSerializer.deserializeExpenses(it) } ?: prev.expenses,
                    fdrAccounts = byKey[OfflineSnapshotSerializer.KEY_FDR]?.payloadJson
                        ?.let { OfflineSnapshotSerializer.deserializeFdr(it) } ?: prev.fdrAccounts,
                    areas = byKey[OfflineSnapshotSerializer.KEY_AREAS]?.payloadJson
                        ?.let { OfflineSnapshotSerializer.deserializeAreas(it) } ?: prev.areas,
                    committeeMembers = byKey[OfflineSnapshotSerializer.KEY_COMMITTEE]?.payloadJson
                        ?.let { OfflineSnapshotSerializer.deserializeCommittee(it) } ?: prev.committeeMembers,
                    products = byKey[OfflineSnapshotSerializer.KEY_PRODUCTS]?.payloadJson
                        ?.let { OfflineSnapshotSerializer.deserializeProducts(it) } ?: prev.products,
                    welfareTransactions = byKey[OfflineSnapshotSerializer.KEY_WELFARE]?.payloadJson
                        ?.let { OfflineSnapshotSerializer.deserializeWelfare(it) } ?: prev.welfareTransactions,
                    bankAccounts = byKey[OfflineSnapshotSerializer.KEY_BANK_ACCOUNTS]?.payloadJson
                        ?.let { OfflineSnapshotSerializer.deserializeBankAccounts(it) } ?: prev.bankAccounts,
                    bankTransactions = byKey[OfflineSnapshotSerializer.KEY_BANK_TX]?.payloadJson
                        ?.let { OfflineSnapshotSerializer.deserializeBankTx(it) } ?: prev.bankTransactions,
                    staffSalaries = byKey[OfflineSnapshotSerializer.KEY_SALARIES]?.payloadJson
                        ?.let { OfflineSnapshotSerializer.deserializeSalaries(it) } ?: prev.staffSalaries,
                    financialAdjustments = byKey[OfflineSnapshotSerializer.KEY_ADJUSTMENTS]?.payloadJson
                        ?.let { OfflineSnapshotSerializer.deserializeAdjustments(it) } ?: prev.financialAdjustments
                )
            }
            byKey[OfflineSnapshotSerializer.KEY_UPDATES]?.payloadJson?.let {
                val list = OfflineSnapshotSerializer.deserializeUpdates(it)
                if (list.isNotEmpty() && _updates.value.isEmpty()) _updates.value = list
            }
            byKey[OfflineSnapshotSerializer.KEY_NOTIFICATIONS]?.payloadJson?.let {
                val list = OfflineSnapshotSerializer.deserializeNotifications(it)
                if (list.isNotEmpty() && _notifications.value.isEmpty()) _notifications.value = list
            }
            byKey[OfflineSnapshotSerializer.KEY_ACTIVITY_LOGS]?.payloadJson?.let {
                val list = OfflineSnapshotSerializer.deserializeActivityLogs(it)
                if (list.isNotEmpty() && _activityLogs.value.isEmpty()) _activityLogs.value = list
            }
            byKey[OfflineSnapshotSerializer.KEY_FDR]?.payloadJson?.let {
                val list = OfflineSnapshotSerializer.deserializeFdr(it)
                if (list.isNotEmpty() && _fdrAccounts.value.isEmpty()) _fdrAccounts.value = list
            }
        }
    }

    internal fun persistSnapshotKey(key: String, payload: String) {
        val dao = offlineDao ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                dao.upsertSnapshot(
                    OfflineSnapshotEntity(
                        collectionKey = key,
                        payloadJson = payload,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    internal fun markSyncedNow() {
        val hhmm = BengaliFormatters.currentIsoDateTime().substringAfter(" ").take(5)
        _lastSyncedTimeLabel.value = BengaliFormatters.toBengaliDigits(hhmm)
    }

    private fun startNetworkMonitor() {
        val ctx = appContext ?: return
        networkMonitorJob?.cancel()
        networkMonitorJob = viewModelScope.launch {
            NetworkConnectivityMonitor.observeIsOnline(ctx).collect { online ->
                val previouslyOffline = wasOffline
                _isOnline.value = online
                wasOffline = !online
                if (online && previouslyOffline) {
                    val state = _accessState.value
                    when (state) {
                        UserAccessState.SUPER_ADMIN, UserAccessState.ACTIVE_MEMBER -> {
                            // Snapshot listeners resume automatically over Firestore wire; avoid Source.SERVER burst
                            repository.ensureNetworkEnabled()
                            syncAllPendingNow(showToast = false)
                            if (state == UserAccessState.SUPER_ADMIN && pendingOperations.value.isEmpty()) {
                                syncPendingAdminTransactionAlertsNow(showToast = false)
                            }
                        }
                        UserAccessState.PENDING_APPROVAL,
                        UserAccessState.ACCOUNT_INACTIVE,
                        UserAccessState.ERROR -> {
                            retryInitialization()
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    fun syncAllPendingNow(showToast: Boolean = true) {
        val engine = offlineSyncEngine ?: return
        if (!_isOnline.value) {
            if (showToast) {
                _snackbarEvents.tryEmit("ইন্টারনেট সংযোগ নেই। সংযোগ ফিরলে অফলাইন কাজগুলো স্বয়ংক্রিয়ভাবে সিঙ্ক হবে।")
            }
            return
        }
        viewModelScope.launch {
            _isSyncingQueue.value = true
            try {
                syncPreOfflineSmsSentAlertLogsBeforeSync()
                val res = engine.syncAllPending()
                if (res.syncedCount > 0) markSyncedNow()
                onOfflineOperationsSyncedForAdminAlerts(res.syncedEntityIds)
                if (showToast) {
                    val msg = when {
                        res.conflictCount > 0 ->
                            "${BengaliFormatters.formatCount(res.syncedCount)}টি সিঙ্ক হয়েছে, ${BengaliFormatters.formatCount(res.conflictCount)}টি কনফ্লিক্ট সমাধান প্রয়োজন।"
                        res.failedCount > 0 ->
                            "${BengaliFormatters.formatCount(res.syncedCount)}টি সিঙ্ক হয়েছে, ${BengaliFormatters.formatCount(res.failedCount)}টি ব্যর্থ হয়েছে।"
                        res.syncedCount > 0 ->
                            "অফলাইনে সংরক্ষিত ${BengaliFormatters.formatCount(res.syncedCount)}টি কাজ সার্ভারে সিঙ্ক হয়েছে!"
                        else -> "সব তথ্য ইতিমধ্যেই সিঙ্ক করা আছে।"
                    }
                    _snackbarEvents.tryEmit(msg)
                }
            } finally {
                _isSyncingQueue.value = false
            }
        }
    }

    fun retryPendingOperation(operationId: String) {
        val engine = offlineSyncEngine ?: return
        if (!_isOnline.value) {
            _snackbarEvents.tryEmit("পুনরায় সিঙ্ক করতে ইন্টারনেট সংযোগ চালু করুন।")
            return
        }
        viewModelScope.launch {
            _isSyncingQueue.value = true
            try {
                syncPreOfflineSmsSentAlertLogsBeforeSync()
                val res = engine.retryOperation(operationId)
                if (res.syncedCount > 0) {
                    markSyncedNow()
                    onOfflineOperationsSyncedForAdminAlerts(res.syncedEntityIds)
                    _snackbarEvents.tryEmit("অপারেশন সফলভাবে সিঙ্ক হয়েছে!")
                } else if (res.lastError != null) {
                    _snackbarEvents.tryEmit(res.lastError)
                }
            } finally {
                _isSyncingQueue.value = false
            }
        }
    }

    fun discardPendingOperation(operationId: String) {
        val engine = offlineSyncEngine ?: return
        viewModelScope.launch {
            engine.discardOperation(operationId)
            _snackbarEvents.tryEmit("অফলাইন কিউ থেকে কাজটি বাতিল করা হয়েছে।")
        }
    }

    fun resolveConflictKeepServer(operationId: String) {
        val engine = offlineSyncEngine ?: return
        viewModelScope.launch {
            engine.resolveConflictKeepServer(operationId)
            _snackbarEvents.tryEmit("সার্ভারের তথ্য রাখা হয়েছে।")
            performServerSync(isManual = false, showToastOnSuccess = false)
        }
    }

    fun resolveConflictApplyLocal(operationId: String) {
        val engine = offlineSyncEngine ?: return
        if (!_isOnline.value) {
            _snackbarEvents.tryEmit("কনফ্লিক্ট সমাধান করতে ইন্টারনেট সংযোগ প্রয়োজন।")
            return
        }
        viewModelScope.launch {
            _isSyncingQueue.value = true
            try {
                val res = engine.resolveConflictApplyLocal(operationId)
                if (res.syncedCount > 0) {
                    markSyncedNow()
                    onOfflineOperationsSyncedForAdminAlerts(res.syncedEntityIds)
                    _snackbarEvents.tryEmit("আপনার স্থানীয় পরিবর্তন সার্ভারে সংরক্ষণ করা হয়েছে!")
                }
            } finally {
                _isSyncingQueue.value = false
            }
        }
    }

    /**
     * Triggered on Lifecycle.Event.ON_RESUME: only updates connectivity and flushes
     * pending offline Room operations without issuing expensive Source.SERVER reads.
     */
    fun onAppForegrounded() {
        val online = appContext?.let { NetworkConnectivityMonitor.isCurrentlyOnline(it) } ?: _isOnline.value
        _isOnline.value = online
        if (!online) return
        val now = System.currentTimeMillis()
        if (now - lastForegroundSyncMs < 15_000L) return
        lastForegroundSyncMs = now
        val state = _accessState.value
        if (state == UserAccessState.SUPER_ADMIN || state == UserAccessState.ACTIVE_MEMBER) {
            if (pendingOperations.value.isNotEmpty()) {
                syncAllPendingNow(showToast = false)
            }
        }
    }

    /**
     * Manual Refresh button & Pull-to-Refresh handler.
     * Enforces a 15s cooldown to protect Firestore read quota while syncing core collections.
     */
    fun refreshAllData(sectionLabel: String = "") {
        if (_isRefreshing.value) return
        val online = appContext?.let { NetworkConnectivityMonitor.isCurrentlyOnline(it) } ?: _isOnline.value
        _isOnline.value = online
        if (!online) {
            _snackbarEvents.tryEmit("ইন্টারনেট সংযোগ নেই। সর্বশেষ সংরক্ষিত তথ্য দেখানো হচ্ছে।")
            return
        }
        val state = _accessState.value
        if (state == UserAccessState.PENDING_APPROVAL ||
            state == UserAccessState.APPLICATION_REJECTED ||
            state == UserAccessState.ACCOUNT_INACTIVE ||
            state == UserAccessState.NEEDS_REGISTRATION ||
            state == UserAccessState.MEMBER_APPLICATION_FORM ||
            state == UserAccessState.WAITING_HOMEPAGE_ACTIVATION
        ) {
            viewModelScope.launch {
                _isRefreshing.value = true
                try {
                    repository.ensureNetworkEnabled()
                    clearListeners()
                    initializeSession()
                    delay(450L)
                    markSyncedNow()
                    _snackbarEvents.tryEmit("অ্যাকাউন্টের সর্বশেষ অবস্থা যাচাই করা হয়েছে।")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val classified = classifyFirestoreError(e, "রিফ্রেশ করতে সমস্যা হয়েছে।")
                    _isQuotaExceeded.value = classified.kind == ClassifiedErrorKind.QUOTA_EXCEEDED
                    _snackbarEvents.tryEmit(classified.userMessageBn)
                } finally {
                    _isRefreshing.value = false
                }
            }
            return
        }
        if (state != UserAccessState.SUPER_ADMIN && state != UserAccessState.ACTIVE_MEMBER) return
        performServerSync(isManual = true, showToastOnSuccess = true, sectionLabel = sectionLabel)
    }

    private fun performServerSync(
        isManual: Boolean,
        showToastOnSuccess: Boolean,
        reconnectedBanner: Boolean = false,
        sectionLabel: String = ""
    ) {
        if (_isRefreshing.value) return
        val isAdmin = _accessState.value == UserAccessState.SUPER_ADMIN
        if (!isAdmin && _accessState.value != UserAccessState.ACTIVE_MEMBER) return

        val now = System.currentTimeMillis()
        if (isManual && !_isQuotaExceeded.value && now - lastManualSyncMs < 15_000L) {
            if (showToastOnSuccess) {
                _snackbarEvents.tryEmit("সব তথ্য ইতিমধ্যেই সাম্প্রতিক অবস্থায় রয়েছে।")
            }
            return
        }

        viewModelScope.launch {
            _isRefreshing.value = true
            if (isManual) {
                _errorBanner.value = null
            }
            try {
                if (isManual) {
                    lastManualSyncMs = System.currentTimeMillis()
                    runCatching { appContext?.imageLoader?.memoryCache?.clear() }
                }
                val result = repository.fetchFreshServerData(
                    isAdmin = isAdmin,
                    uid = currentUserId,
                    includeSecondary = false
                )
                result.fold(
                    onSuccess = { snapshot ->
                        _isQuotaExceeded.value = false
                        applyFreshServerSnapshot(snapshot = snapshot, isAdmin = isAdmin, includeSecondary = false)
                        markSyncedNow()
                        lastForegroundSyncMs = System.currentTimeMillis()
                        if (listenerJobs.isEmpty()) {
                            restartActiveListeners(isAdmin = isAdmin)
                        }
                        if (isAdmin) {
                            localSmsStore?.let { store ->
                                syncUnsyncedSmsRecords(store.loadSmsRecords())
                            }
                        }
                        if (showToastOnSuccess) {
                            val msg = when {
                                reconnectedBanner -> "ইন্টারনেট সংযোগ ফিরে এসেছে — সকল তথ্য সিঙ্ক হয়েছে!"
                                sectionLabel.isNotBlank() -> "$sectionLabel সফলভাবে হালনাগাদ হয়েছে!"
                                else -> "সকল তথ্য সফলভাবে হালনাগাদ হয়েছে!"
                            }
                            _snackbarEvents.tryEmit(msg)
                        }
                    },
                    onFailure = { error ->
                        val classified = classifyFirestoreError(
                            error,
                            "সার্ভার থেকে তথ্য রিফ্রেশ করা যায়নি। পুনরায় চেষ্টা করুন।"
                        )
                        _isQuotaExceeded.value = classified.kind == ClassifiedErrorKind.QUOTA_EXCEEDED
                        // Keep all locally cached data intact; never clear UI lists or log the user out
                        if (isManual || classified.kind == ClassifiedErrorKind.QUOTA_EXCEEDED) {
                            _errorBanner.value = classified.userMessageBn
                            _snackbarEvents.tryEmit(classified.userMessageBn)
                        }
                    }
                )
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private suspend fun applyFreshServerSnapshot(
        snapshot: SyncedSocietySnapshot,
        isAdmin: Boolean,
        includeSecondary: Boolean = false
    ) {
        _settingsLoaded.value = true
        _currentMember.value = snapshot.currentMember
        _requests.value = snapshot.requests
        _notifications.value = snapshot.notifications
        _updates.value = snapshot.updates
        _mediaPosts.value = snapshot.mediaPosts
        _inboxNotifications.value = snapshot.inboxNotifications
        _payments.value = snapshot.payments
        if (snapshot.fdrAccounts.isNotEmpty() || includeSecondary) _fdrAccounts.value = snapshot.fdrAccounts
        if (snapshot.mediaComments.isNotEmpty() || includeSecondary) _mediaComments.value = snapshot.mediaComments
        if (snapshot.deviceTokens.isNotEmpty() || includeSecondary) _deviceTokens.value = snapshot.deviceTokens
        if (snapshot.deliveryStatuses.isNotEmpty() || includeSecondary) _deliveryStatuses.value = snapshot.deliveryStatuses
        if (snapshot.eReceipts.isNotEmpty() || includeSecondary) _eReceipts.value = snapshot.eReceipts
        if (snapshot.nominees.isNotEmpty() || includeSecondary) _nominees.value = snapshot.nominees
        if (snapshot.finePayments.isNotEmpty() || includeSecondary) _finePayments.value = snapshot.finePayments
        if (snapshot.memberLedgerEntries.isNotEmpty() || includeSecondary) _memberLedgerEntries.value = snapshot.memberLedgerEntries
        if (snapshot.savingsProfitPlans.isNotEmpty() || includeSecondary) _savingsProfitPlans.value = snapshot.savingsProfitPlans
        if (snapshot.fdrOffers.isNotEmpty() || includeSecondary) _fdrOffers.value = snapshot.fdrOffers
        if (snapshot.fdrOfferInterests.isNotEmpty() || includeSecondary) _fdrOfferInterests.value = snapshot.fdrOfferInterests
        if (isAdmin) {
            _adminNotifications.value = snapshot.adminNotifications
        }

        baseSnapshot.update { prev ->
            prev.copy(
                settings = snapshot.settings,
                members = snapshot.members ?: prev.members,
                savings = snapshot.savings,
                loans = snapshot.loans,
                repayments = snapshot.repayments,
                expenses = snapshot.expenses ?: prev.expenses,
                fdrAccounts = if (snapshot.fdrAccounts.isNotEmpty() || includeSecondary) snapshot.fdrAccounts else prev.fdrAccounts,
                areas = if (snapshot.areas.isNotEmpty() || includeSecondary) snapshot.areas else prev.areas,
                committeeMembers = if (snapshot.committeeMembers.isNotEmpty() || includeSecondary) snapshot.committeeMembers else prev.committeeMembers,
                products = if (snapshot.products.isNotEmpty() || includeSecondary) snapshot.products else prev.products,
                welfareTransactions = if (isAdmin && (snapshot.welfareTransactions.isNotEmpty() || includeSecondary)) snapshot.welfareTransactions else prev.welfareTransactions,
                bankAccounts = if (isAdmin && (snapshot.bankAccounts.isNotEmpty() || includeSecondary)) snapshot.bankAccounts else prev.bankAccounts,
                bankTransactions = if (isAdmin && (snapshot.bankTransactions.isNotEmpty() || includeSecondary)) snapshot.bankTransactions else prev.bankTransactions,
                staffSalaries = if (isAdmin && (snapshot.staffSalaries.isNotEmpty() || includeSecondary)) snapshot.staffSalaries else prev.staffSalaries,
                financialAdjustments = if (snapshot.financialAdjustments.isNotEmpty() || includeSecondary) snapshot.financialAdjustments else prev.financialAdjustments
            )
        }
        persistSnapshotKey(OfflineSnapshotSerializer.KEY_SETTINGS, OfflineSnapshotSerializer.serializeSettings(snapshot.settings))
        persistSnapshotKey(OfflineSnapshotSerializer.KEY_SAVINGS, OfflineSnapshotSerializer.serializeSavings(snapshot.savings))
        persistSnapshotKey(OfflineSnapshotSerializer.KEY_LOANS, OfflineSnapshotSerializer.serializeLoans(snapshot.loans))
        persistSnapshotKey(OfflineSnapshotSerializer.KEY_REPAYMENTS, OfflineSnapshotSerializer.serializeRepayments(snapshot.repayments))
        persistSnapshotKey(OfflineSnapshotSerializer.KEY_FDR, OfflineSnapshotSerializer.serializeFdr(snapshot.fdrAccounts))
        persistSnapshotKey(OfflineSnapshotSerializer.KEY_AREAS, OfflineSnapshotSerializer.serializeAreas(snapshot.areas))
        persistSnapshotKey(OfflineSnapshotSerializer.KEY_COMMITTEE, OfflineSnapshotSerializer.serializeCommittee(snapshot.committeeMembers))
        persistSnapshotKey(OfflineSnapshotSerializer.KEY_PRODUCTS, OfflineSnapshotSerializer.serializeProducts(snapshot.products))
        persistSnapshotKey(OfflineSnapshotSerializer.KEY_ADJUSTMENTS, OfflineSnapshotSerializer.serializeAdjustments(snapshot.financialAdjustments))
        persistSnapshotKey(OfflineSnapshotSerializer.KEY_UPDATES, OfflineSnapshotSerializer.serializeUpdates(snapshot.updates))
        persistSnapshotKey(OfflineSnapshotSerializer.KEY_NOTIFICATIONS, OfflineSnapshotSerializer.serializeNotifications(snapshot.notifications))

        if (isAdmin) {
            snapshot.members?.let { list ->
                persistSnapshotKey(OfflineSnapshotSerializer.KEY_MEMBERS, OfflineSnapshotSerializer.serializeMembers(list))
                if (list.isNotEmpty()) {
                    localSmsStore?.saveCachedMembers(list)
                }
            }
            snapshot.admins?.let { _admins.value = it }
            snapshot.memberApplications?.let { _memberApplications.value = it }
            snapshot.passwordResetRequests?.let { _passwordResetRequests.value = it }
            snapshot.expenses?.let {
                persistSnapshotKey(OfflineSnapshotSerializer.KEY_EXPENSES, OfflineSnapshotSerializer.serializeExpenses(it))
            }
            snapshot.activityLogs?.let {
                _activityLogs.value = it
                persistSnapshotKey(OfflineSnapshotSerializer.KEY_ACTIVITY_LOGS, OfflineSnapshotSerializer.serializeActivityLogs(it))
            }
            snapshot.smsLogs?.let { _cloudSmsHistory.value = it }
            snapshot.societyMessages?.let { _societyMessages.value = it }
            persistSnapshotKey(OfflineSnapshotSerializer.KEY_WELFARE, OfflineSnapshotSerializer.serializeWelfare(snapshot.welfareTransactions))
            persistSnapshotKey(OfflineSnapshotSerializer.KEY_BANK_ACCOUNTS, OfflineSnapshotSerializer.serializeBankAccounts(snapshot.bankAccounts))
            persistSnapshotKey(OfflineSnapshotSerializer.KEY_BANK_TX, OfflineSnapshotSerializer.serializeBankTx(snapshot.bankTransactions))
            persistSnapshotKey(OfflineSnapshotSerializer.KEY_SALARIES, OfflineSnapshotSerializer.serializeSalaries(snapshot.staffSalaries))
        } else {
            val session = resolveVerifiedGoogleSession(forceRefresh = false, fallbackDisplayName = currentUserDisplayName)
            val signedInNormEmail = session.normalizedEmail.ifBlank {
                PhoneAndInputValidator.normalizeEmail(_authSessionSummary.value.email)
            }
            val isEmailVerified = session.isEmailVerified
            val rawMember = snapshot.currentMember
            val memberNormEmail = rawMember?.let {
                it.normalizedEmail.ifBlank { PhoneAndInputValidator.normalizeEmail(it.email) }
            }.orEmpty()
            val member = when {
                !isEmailVerified || signedInNormEmail.isBlank() -> null
                rawMember == null -> null
                memberNormEmail.isNotBlank() && memberNormEmail != signedInNormEmail -> null
                else -> rawMember
            }
            _currentMember.value = member
            val ownApp = if (member == null && isEmailVerified) {
                repository.findOwnLatestMemberApplication(currentUserId, signedInNormEmail)?.also {
                    _ownMemberApplication.value = it
                }
            } else null
            when {
                member == null && ownApp?.status == "PENDING" -> {
                    clearMemberDataStreams()
                    _accessState.value = UserAccessState.PENDING_APPROVAL
                }
                member == null && ownApp?.status == "REJECTED" -> {
                    clearMemberDataStreams()
                    _accessState.value = UserAccessState.APPLICATION_REJECTED
                }
                member == null && _applicationFormRequested.value && isEmailVerified -> {
                    clearMemberDataStreams()
                    _accessState.value = UserAccessState.MEMBER_APPLICATION_FORM
                }
                member == null -> {
                    clearMemberDataStreams()
                    _accessState.value = UserAccessState.NEEDS_REGISTRATION
                }
                !member.loginEnabled -> {
                    clearMemberDataStreams()
                    _accessState.value = UserAccessState.ACCOUNT_INACTIVE
                }
                member.status == "PENDING" -> {
                    clearMemberDataStreams()
                    _accessState.value = UserAccessState.PENDING_APPROVAL
                }
                member.status == "REJECTED" -> {
                    clearMemberDataStreams()
                    _accessState.value = UserAccessState.APPLICATION_REJECTED
                }
                member.status == "INACTIVE" -> {
                    clearMemberDataStreams()
                    _accessState.value = UserAccessState.ACCOUNT_INACTIVE
                }
                !snapshot.settings.memberHomepageEnabled -> {
                    clearMemberDataStreams()
                    _accessState.value = UserAccessState.WAITING_HOMEPAGE_ACTIVATION
                }
                else -> {
                    _applicationFormRequested.value = false
                    GoogleAuthIntentHolder.reset()
                    _accessState.value = UserAccessState.ACTIVE_MEMBER
                    handleIncomingMemberInboxMessages(snapshot.inboxNotifications)
                    notifyMemberForNewAnnouncementMedia(snapshot.mediaPosts)
                }
            }
        }
    }

    private fun restartActiveListeners(isAdmin: Boolean) {
        clearListeners()
        observeSettingsStream()
        if (isAdmin) {
            startAdminStreams(skipLocalReload = true)
        } else {
            startMemberProfileGate()
        }
    }

    fun retryInitialization() {
        clearListeners()
        _errorBanner.value = null
        _memberGateDiagnostic.value = null
        _accessState.value = UserAccessState.LOADING
        initializeSession()
    }

    private fun clearListeners() {
        clearMemberDataStreams()
        closeDirectChat()
        _directThreads.value = emptyList()
        _callSessions.value = emptyList()
        _adminNotificationPhone.value = ""
        _localAdminAlertLogs.value = emptyList()
        _cloudAdminAlertLogs.value = emptyList()
        releaseActiveCallResources(resetUi = true)
        listenerJobs.forEach { it.cancel() }
        listenerJobs.clear()
        activeAdminSecondaryKeys.clear()
    }

    private fun clearMemberDataStreams() {
        closeDirectChat()
        _directThreads.value = emptyList()
        _callSessions.value = emptyList()
        releaseActiveCallResources(resetUi = true)
        memberDataStreamJobs.forEach { it.cancel() }
        memberDataStreamJobs.clear()
        memberDataStreamsActive = false
    }

    private fun initializeSession() {
        viewModelScope.launch {
            _loadingStage.value = LoadingStageState(
                stepIndex = 0,
                titleBn = "বন্ধু মহল আস্থা সমিতিতে স্বাগতম",
                subtitleEn = "Welcome to Bondhu Mohol Astha Somiti",
                progress = 0.22f
            )
            _loadingStage.value = LoadingStageState(
                stepIndex = 1,
                titleBn = "আপনার অ্যাকাউন্ট ও অনুমতি যাচাই হচ্ছে...",
                subtitleEn = "Loading Your Account...",
                progress = 0.45f
            )
            val activeAuthUid = Firebase.auth.currentUser?.uid.orEmpty()
            if (currentUserId.isBlank() || (activeAuthUid.isNotBlank() && activeAuthUid != currentUserId)) {
                _errorBanner.value = "সেশন মেয়াদোত্তীর্ণ হয়েছে বা মিলছে না। অনুগ্রহ করে পুনরায় সাইন-ইন করুন।"
                _accessState.value = UserAccessState.ERROR
                return@launch
            }
            val session = resolveVerifiedGoogleSession(
                forceRefresh = true,
                fallbackDisplayName = currentUserDisplayName
            )
            val userEmail = session.email
            val emailVerified = session.isEmailVerified
            val displayName = session.displayName.ifBlank {
                currentUserDisplayName?.takeIf { it.isNotBlank() }.orEmpty()
            }
            val photoUrl = session.photoUrl
            val claims = readTokenAuthClaims(forceRefresh = false)
            _authSessionSummary.value = AuthSessionSummary(
                uid = currentUserId,
                email = userEmail,
                displayName = displayName,
                photoUrl = photoUrl,
                role = claims.role
            )

            observeSettingsStream()

            val adminCheck = repository.isUserAdmin(
                uid = currentUserId,
                claimRole = claims.role,
                claimUsername = claims.username,
                email = userEmail,
                isEmailVerified = emailVerified
            )
            adminCheck.fold(
                onSuccess = { isAdmin ->
                    _loadingStage.value = LoadingStageState(
                        stepIndex = 2,
                        titleBn = "সমিতির তথ্য ও সেটিংস সিঙ্ক হচ্ছে...",
                        subtitleEn = "Synchronizing Data...",
                        progress = 0.72f
                    )
                    if (isAdmin) {
                        _authSessionSummary.update { it.copy(role = "SUPER_ADMIN") }
                        _loadingStage.value = LoadingStageState(
                            stepIndex = 3,
                            titleBn = "আপনার ড্যাশবোর্ড প্রস্তুত হচ্ছে...",
                            subtitleEn = "Preparing Your Dashboard...",
                            progress = 0.94f
                        )
                        startAdminStreams(skipLocalReload = false)
                        _loadingStage.value = LoadingStageState(
                            stepIndex = 4,
                            titleBn = "প্রায় প্রস্তুত...",
                            subtitleEn = "Almost Ready...",
                            progress = 1.0f
                        )
                        _accessState.value = UserAccessState.SUPER_ADMIN
                    } else {
                        _loadingStage.value = LoadingStageState(
                            stepIndex = 3,
                            titleBn = "আপনার ড্যাশবোর্ড প্রস্তুত হচ্ছে...",
                            subtitleEn = "Preparing Your Dashboard...",
                            progress = 0.88f
                        )
                        startMemberProfileGate()
                    }
                    if (_isOnline.value) {
                        markSyncedNow()
                    }
                },
                onFailure = { error ->
                    val classified = classifyFirestoreError(error, "সেশন যাচাই করা যায়নি।")
                    if (classified.kind == ClassifiedErrorKind.PERMISSION) {
                        _memberGateDiagnostic.value = MemberGateDiagnostic(
                            reason = MemberGateFailureReason.PERMISSION_DENIED,
                            signedInEmail = userEmail,
                            detailMessage = classified.userMessageBn
                        )
                    }
                    _errorBanner.value = classified.userMessageBn
                    _accessState.value = UserAccessState.ERROR
                }
            )
        }
    }

    private fun observeSettingsStream() {
        listenerJobs += viewModelScope.launch {
            repository.observeSocietySettings()
                .catch { error ->
                    _settingsLoaded.value = true
                    handleStreamException(error, "সমিতির সেটিংস লোড করা যায়নি")
                }
                .collect { s ->
                    baseSnapshot.update { it.copy(settings = s) }
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_SETTINGS, OfflineSnapshotSerializer.serializeSettings(s))
                    _settingsLoaded.value = true
                    if (_isOnline.value) markSyncedNow()
                }
        }
    }

    private fun startMemberProfileGate() {
        _adminNotificationPhone.value = ""
        _localAdminAlertLogs.value = emptyList()
        _cloudAdminAlertLogs.value = emptyList()
        adminAlertLogStore?.clearPrivateConfig()
        var attemptedEmailClaim = false
        val sessionEmailHint = _authSessionSummary.value.email
        listenerJobs += viewModelScope.launch {
            combine(
                repository.observeOwnMemberProfile(currentUserId),
                repository.observeOwnMemberApplications(currentUserId, sessionEmailHint),
                settings,
                _settingsLoaded,
                _applicationFormRequested
            ) { member, ownApplication, currentSettings, isSettingsReady, formRequested ->
                MemberGateBundle(member, ownApplication, currentSettings, isSettingsReady, formRequested)
            }
                .catch { error ->
                    val rootError = extractFirestoreRootError(error)
                    if (rootError == null && error is CancellationException) throw error
                    val classified = classifyFirestoreError(error, "সদস্য প্রোফাইল লোড করা যায়নি")
                    val signedInEmail = _authSessionSummary.value.email
                    _memberGateDiagnostic.value = MemberGateDiagnostic(
                        reason = if (classified.kind == ClassifiedErrorKind.PERMISSION) {
                            MemberGateFailureReason.PERMISSION_DENIED
                        } else {
                            MemberGateFailureReason.NETWORK_ERROR
                        },
                        signedInEmail = signedInEmail,
                        detailMessage = classified.userMessageBn
                    )
                    _errorBanner.value = classified.userMessageBn
                    if (_currentMember.value == null) {
                        _accessState.value = UserAccessState.ERROR
                    }
                }
                .collect { (observedMember, observedApplication, currentSettings, isSettingsReady, formRequested) ->
                    val session = resolveVerifiedGoogleSession(
                        forceRefresh = false,
                        fallbackDisplayName = currentUserDisplayName
                    )
                    val userEmail = session.email.ifBlank { _authSessionSummary.value.email }
                    val signedInNormEmail = PhoneAndInputValidator.normalizeEmail(userEmail)
                    val isEmailVerified = session.isEmailVerified ||
                        (signedInNormEmail.isNotBlank() && Firebase.auth.currentUser?.providerData?.any {
                            it.providerId == com.google.firebase.auth.GoogleAuthProvider.PROVIDER_ID
                        } == true)

                    if (userEmail.isNotBlank() && _authSessionSummary.value.email != userEmail) {
                        _authSessionSummary.update {
                            it.copy(
                                email = userEmail,
                                displayName = session.displayName.ifBlank { it.displayName },
                                photoUrl = session.photoUrl ?: it.photoUrl
                            )
                        }
                    }

                    val observedNormEmail = observedMember?.let {
                        it.normalizedEmail.ifBlank { PhoneAndInputValidator.normalizeEmail(it.email) }
                    }.orEmpty()

                    // If Admin updated a member's saved Gmail to someone else, revoke access immediately
                    var member = if (observedMember != null &&
                        observedNormEmail.isNotBlank() &&
                        observedNormEmail != signedInNormEmail
                    ) {
                        null
                    } else {
                        observedMember
                    }

                    if (member == null && !attemptedEmailClaim) {
                        attemptedEmailClaim = true
                        if (userEmail.isBlank()) {
                            _memberGateDiagnostic.value = MemberGateDiagnostic(
                                reason = MemberGateFailureReason.NOT_FOUND,
                                signedInEmail = "",
                                detailMessage = "Google অ্যাকাউন্ট থেকে কোনো ইমেইল পাওয়া যায়নি।"
                            )
                        } else if (!isEmailVerified) {
                            _memberGateDiagnostic.value = MemberGateDiagnostic(
                                reason = MemberGateFailureReason.EMAIL_NOT_VERIFIED,
                                signedInEmail = userEmail,
                                detailMessage = "আপনার Google ইমেইলটি ($userEmail) যাচাইকৃত (Verified) নয়।"
                            )
                        } else {
                            when (
                                val claimRes = repository.findAndClaimPreCreatedMemberByEmail(
                                    uid = currentUserId,
                                    email = userEmail,
                                    isEmailVerified = isEmailVerified
                                )
                            ) {
                                is GoogleMemberClaimResult.Matched -> {
                                    _memberGateDiagnostic.value = null
                                    _errorBanner.value = null
                                    _applicationFormRequested.value = false
                                    GoogleAuthIntentHolder.reset()
                                    _currentMember.value = claimRes.member
                                    return@collect
                                }
                                GoogleMemberClaimResult.NotFound -> {
                                    _memberGateDiagnostic.value = MemberGateDiagnostic(
                                        reason = MemberGateFailureReason.NOT_FOUND,
                                        signedInEmail = userEmail,
                                        detailMessage = "আপনার এই Gmail ($userEmail) এখনো কোনো সদস্য প্রোফাইলে সংরক্ষণ করা হয়নি।"
                                    )
                                }
                                GoogleMemberClaimResult.DuplicateConflict -> {
                                    _memberGateDiagnostic.value = MemberGateDiagnostic(
                                        reason = MemberGateFailureReason.DUPLICATE_EMAIL,
                                        signedInEmail = userEmail,
                                        detailMessage = "এই Gmail ($userEmail) একাধিক সদস্যের প্রোফাইলে পাওয়া গেছে। অনুগ্রহ করে অ্যাডমিনকে ডুপ্লিকেট ইমেইল ঠিক করতে বলুন।"
                                    )
                                }
                                GoogleMemberClaimResult.EmailNotVerified -> {
                                    _memberGateDiagnostic.value = MemberGateDiagnostic(
                                        reason = MemberGateFailureReason.EMAIL_NOT_VERIFIED,
                                        signedInEmail = userEmail,
                                        detailMessage = "আপনার Google অ্যাকাউন্টের ইমেইল ($userEmail) ভেরিফাইড নয়।"
                                    )
                                }
                                GoogleMemberClaimResult.LoginDisabled -> {
                                    _memberGateDiagnostic.value = null
                                    clearMemberDataStreams()
                                    _accessState.value = UserAccessState.ACCOUNT_INACTIVE
                                    return@collect
                                }
                                is GoogleMemberClaimResult.AlreadyLinkedToOtherAccount -> {
                                    _memberGateDiagnostic.value = MemberGateDiagnostic(
                                        reason = MemberGateFailureReason.ALREADY_LINKED_OTHER_UID,
                                        signedInEmail = userEmail,
                                        detailMessage = "এই Gmail ($userEmail) ইতিমধ্যেই অন্য একটি ডিভাইস বা Google সেশনের সাথে যুক্ত আছে। অ্যাডমিন প্রোফাইল থেকে Google সংযোগ রিসেট করে নিন।"
                                    )
                                }
                                is GoogleMemberClaimResult.PermissionError -> {
                                    _memberGateDiagnostic.value = MemberGateDiagnostic(
                                        reason = MemberGateFailureReason.PERMISSION_DENIED,
                                        signedInEmail = userEmail,
                                        detailMessage = claimRes.detail
                                    )
                                    _errorBanner.value = claimRes.detail
                                    clearMemberDataStreams()
                                    _accessState.value = UserAccessState.ERROR
                                    return@collect
                                }
                                is GoogleMemberClaimResult.NetworkError -> {
                                    attemptedEmailClaim = false
                                    _memberGateDiagnostic.value = MemberGateDiagnostic(
                                        reason = MemberGateFailureReason.NETWORK_ERROR,
                                        signedInEmail = userEmail,
                                        detailMessage = claimRes.detail
                                    )
                                    _errorBanner.value = claimRes.detail
                                    clearMemberDataStreams()
                                    _accessState.value = UserAccessState.ERROR
                                    return@collect
                                }
                            }
                        }
                    }
                    if (!isEmailVerified || signedInNormEmail.isBlank()) {
                        member = null
                    }
                    if (member != null) {
                        _memberGateDiagnostic.value = null
                        _applicationFormRequested.value = false
                        GoogleAuthIntentHolder.reset()
                    }
                    _currentMember.value = member
                    _ownMemberApplication.value = observedApplication
                    if (_isOnline.value) markSyncedNow()

                    val diagReason = _memberGateDiagnostic.value?.reason
                    val blockedByAccountConflict = diagReason == MemberGateFailureReason.DUPLICATE_EMAIL ||
                        diagReason == MemberGateFailureReason.ALREADY_LINKED_OTHER_UID ||
                        diagReason == MemberGateFailureReason.EMAIL_NOT_VERIFIED

                    // Strictly respect loginEnabled, application status, and member approval status
                    when {
                        member != null && !member.loginEnabled -> {
                            clearMemberDataStreams()
                            _accessState.value = UserAccessState.ACCOUNT_INACTIVE
                        }
                        member != null && member.status == "PENDING" -> {
                            clearMemberDataStreams()
                            _accessState.value = UserAccessState.PENDING_APPROVAL
                        }
                        member != null && member.status == "REJECTED" -> {
                            clearMemberDataStreams()
                            _accessState.value = UserAccessState.APPLICATION_REJECTED
                        }
                        member != null && member.status == "INACTIVE" -> {
                            clearMemberDataStreams()
                            _accessState.value = UserAccessState.ACCOUNT_INACTIVE
                        }
                        member == null && observedApplication?.status == "PENDING" -> {
                            clearMemberDataStreams()
                            _accessState.value = UserAccessState.PENDING_APPROVAL
                        }
                        member == null && observedApplication?.status == "REJECTED" && !formRequested -> {
                            clearMemberDataStreams()
                            _accessState.value = UserAccessState.APPLICATION_REJECTED
                        }
                        member == null && formRequested && !blockedByAccountConflict && isEmailVerified -> {
                            clearMemberDataStreams()
                            _accessState.value = UserAccessState.MEMBER_APPLICATION_FORM
                        }
                        member == null -> {
                            clearMemberDataStreams()
                            _accessState.value = UserAccessState.NEEDS_REGISTRATION
                        }
                        !isSettingsReady -> {
                            _loadingStage.value = LoadingStageState(
                                stepIndex = 3,
                                titleBn = "সমিতির তথ্য ও সেটিংস সিঙ্ক হচ্ছে...",
                                subtitleEn = "Synchronizing Data...",
                                progress = 0.84f
                            )
                            _accessState.value = UserAccessState.LOADING
                        }
                        !currentSettings.memberHomepageEnabled -> {
                            clearMemberDataStreams()
                            _accessState.value = UserAccessState.WAITING_HOMEPAGE_ACTIVATION
                            registerCurrentDeviceFcmToken(isAdmin = false)
                        }
                        else -> {
                            _loadingStage.value = LoadingStageState(
                                stepIndex = 4,
                                titleBn = "প্রায় প্রস্তুত...",
                                subtitleEn = "Almost Ready...",
                                progress = 1.0f
                            )
                            _accessState.value = UserAccessState.ACTIVE_MEMBER
                            if (!memberDataStreamsActive) {
                                memberDataStreamsActive = true
                                startScopedMemberStreams()
                            }
                        }
                    }
                }
        }
    }

    private fun startAdminStreams(skipLocalReload: Boolean = false) {
        listenerJobs += viewModelScope.launch {
            repository.observeOwnMemberProfile(currentUserId)
                .catch { error -> handleStreamException(error, "প্রোফাইল লোড করা যায়নি") }
                .collect { m ->
                    _currentMember.value = m
                }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeAllMembers()
                .catch { error -> handleStreamException(error, "সদস্য তালিকা লোড করা যায়নি") }
                .collect { memberList ->
                    _isQuotaExceeded.value = false
                    baseSnapshot.update { it.copy(members = memberList) }
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_MEMBERS, OfflineSnapshotSerializer.serializeMembers(memberList))
                    if (_isOnline.value) markSyncedNow()
                    if (memberList.isNotEmpty()) {
                        localSmsStore?.saveCachedMembers(memberList)
                        if (!childBackfillTriggered) {
                            childBackfillTriggered = true
                            val prefs = appContext?.getSharedPreferences("somiti_quota_guard_prefs", Context.MODE_PRIVATE)
                            val lastBackfillMs = prefs?.getLong("last_child_backfill_ms", 0L) ?: 0L
                            val now = System.currentTimeMillis()
                            if (now - lastBackfillMs >= 24L * 60L * 60L * 1000L) {
                                viewModelScope.launch {
                                    repository.backfillChildMemberUserIds(memberList)
                                    prefs?.edit()?.putLong("last_child_backfill_ms", System.currentTimeMillis())?.apply()
                                }
                            }
                        }
                        if (_isOnline.value) {
                            if (!backendExpiryCheckTriggered && isPaymentBackendConfigured) {
                                backendExpiryCheckTriggered = true
                                viewModelScope.launch {
                                    paymentApiClient.verifyExpiredMemberships()
                                }
                            }
                            val today = BengaliFormatters.todayIsoDate()
                            memberList.filter {
                                !it.role.equals("SUPER_ADMIN", ignoreCase = true) &&
                                    it.status == "ACTIVE" &&
                                    com.example.util.MembershipValidityCalculator.evaluate(it, today).isExpired &&
                                    it.id !in syncedExpiredMemberIds
                            }.forEach { expiredMember ->
                                syncedExpiredMemberIds.add(expiredMember.id)
                                viewModelScope.launch {
                                    repository.syncExpiredMembership(expiredMember)
                                }
                            }
                        }
                    }
                }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeAdmins()
                .catch { error -> handleStreamException(error, "এডমিন তালিকা লোড করা যায়নি") }
                .collect { _admins.value = it }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeMemberApplications()
                .catch { _ -> }
                .collect { _memberApplications.value = it }
        }
        listenerJobs += viewModelScope.launch {
            repository.observePasswordResetRequests()
                .catch { _ -> }
                .collect { _passwordResetRequests.value = it }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeSavingsTransactions(isAdmin = true, uid = currentUserId)
                .catch { error -> handleStreamException(error, "সঞ্চয় লেনদেন লোড করা যায়নি") }
                .collect { list ->
                    baseSnapshot.update { it.copy(savings = list) }
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_SAVINGS, OfflineSnapshotSerializer.serializeSavings(list))
                    maybeRunZeroReadMemoryChildRepair()
                }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeLoans(isAdmin = true, uid = currentUserId)
                .catch { error -> handleStreamException(error, "ঋণের তালিকা লোড করা যায়নি") }
                .collect { list ->
                    baseSnapshot.update { it.copy(loans = list) }
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_LOANS, OfflineSnapshotSerializer.serializeLoans(list))
                    maybeRunZeroReadMemoryChildRepair()
                }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeLoanRepayments(isAdmin = true, uid = currentUserId)
                .catch { error -> handleStreamException(error, "ঋণ পরিশোধ তালিকা লোড করা যায়নি") }
                .collect { list ->
                    baseSnapshot.update { it.copy(repayments = list) }
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_REPAYMENTS, OfflineSnapshotSerializer.serializeRepayments(list))
                    maybeRunZeroReadMemoryChildRepair()
                }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeExpenses()
                .catch { error -> handleStreamException(error, "আয়-ব্যয় তালিকা লোড করা যায়নি") }
                .collect { list ->
                    baseSnapshot.update { it.copy(expenses = list) }
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_EXPENSES, OfflineSnapshotSerializer.serializeExpenses(list))
                }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeMemberRequests(isAdmin = true, uid = currentUserId)
                .catch { error -> handleStreamException(error, "আবেদন তালিকা লোড করা যায়নি") }
                .collect { _requests.value = it }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeNotifications(isAdmin = true, uid = currentUserId)
                .catch { error -> handleStreamException(error, "নোটিফিকেশন লোড করা যায়নি") }
                .collect {
                    _notifications.value = it
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_NOTIFICATIONS, OfflineSnapshotSerializer.serializeNotifications(it))
                }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeUpdates(isAdmin = true)
                .catch { error -> handleStreamException(error, "সাম্প্রতিক আপডেট লোড করা যায়নি") }
                .collect {
                    _updates.value = it
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_UPDATES, OfflineSnapshotSerializer.serializeUpdates(it))
                }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeAdminNotifications()
                .catch { _ -> }
                .collect { _adminNotifications.value = it }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeDirectThreads(isAdmin = true, uid = currentUserId)
                .catch { _ -> }
                .collect { threads ->
                    _directThreads.value = threads
                    handleIncomingDirectThreads(threads, isAdmin = true)
                }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeCallSessions(isAdmin = true, uid = currentUserId)
                .catch { _ -> }
                .collect { sessions ->
                    _callSessions.value = sessions
                    handleIncomingCallAlertCheck(sessions, isAdmin = true)
                }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeAdminPrivateNotificationPhone()
                .catch { _ -> }
                .collect { phone ->
                    _adminNotificationPhone.value = phone
                    adminAlertLogStore?.saveAdminNotificationPhone(phone)
                }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeAdminAlertLogs()
                .catch { _ -> }
                .collect { _cloudAdminAlertLogs.value = it }
        }
        if (!skipLocalReload) {
            viewModelScope.launch {
                localSmsStore?.let { store ->
                    _cachedSmsMembers.value = store.loadCachedMembers()
                    val localRecords = store.loadSmsRecords()
                    _localSmsHistory.value = localRecords
                }
                adminAlertLogStore?.let { alertStore ->
                    _adminNotificationPhone.value = alertStore.loadAdminNotificationPhone()
                    _localAdminAlertLogs.value = alertStore.loadAlerts()
                }
                refreshSimCards()
                if (_isOnline.value) {
                    syncPendingAdminTransactionAlertsNow(showToast = false)
                }
            }
            registerCurrentDeviceFcmToken(isAdmin = true)
        }
    }

    private fun maybeRunZeroReadMemoryChildRepair() {
        if (memoryChildRepairTriggered) return
        val memberList = baseSnapshot.value.members
        val savList = baseSnapshot.value.savings
        val loanList = baseSnapshot.value.loans
        if (memberList.isEmpty() || (savList.isEmpty() && loanList.isEmpty())) return
        memoryChildRepairTriggered = true
        viewModelScope.launch {
            repository.repairMismatchedChildMemberUserIdsFromMemory(
                members = memberList,
                savings = savList,
                loans = loanList,
                repayments = baseSnapshot.value.repayments,
                requests = _requests.value
            )
        }
    }

    /**
     * Attaches secondary Admin Firestore listeners strictly on demand per visited screen
     * so startup doesn't open 36 eager streams and exhaust daily Firestore read quota.
     */
    fun ensureAdminSecondaryStreams(destKey: String) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return

        fun attachOnce(key: String, block: () -> Unit) {
            if (key in activeAdminSecondaryKeys) return
            activeAdminSecondaryKeys.add(key)
            block()
        }

        when (destKey) {
            "MEMBERS", "AREAS", "MORE", "REPORTS", "DASHBOARD" -> {
                attachOnce("areas") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeAreas().catch { _ -> }.collect { list ->
                            baseSnapshot.update { it.copy(areas = list) }
                            persistSnapshotKey(OfflineSnapshotSerializer.KEY_AREAS, OfflineSnapshotSerializer.serializeAreas(list))
                        }
                    }
                }
            }
            "SAVINGS_CALCULATOR" -> {
                attachOnce("areas") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeAreas().catch { _ -> }.collect { list ->
                            baseSnapshot.update { it.copy(areas = list) }
                            persistSnapshotKey(OfflineSnapshotSerializer.KEY_AREAS, OfflineSnapshotSerializer.serializeAreas(list))
                        }
                    }
                }
                attachOnce("savings_profit_plans") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeSavingsProfitPlans(isAdmin = true, uid = currentUserId)
                            .catch { _ -> }
                            .collect { list ->
                                _savingsProfitPlans.value = list
                                if (!legacyPlansBackfillTriggered && list.isNotEmpty()) {
                                    legacyPlansBackfillTriggered = true
                                    viewModelScope.launch {
                                        repository.backfillLegacySavingsPlansAudienceKeysIfNeeded(list)
                                    }
                                }
                            }
                    }
                }
            }
            "FDR" -> {
                attachOnce("fdr_accounts") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeFdrAccounts(isAdmin = true, uid = currentUserId)
                            .catch { error -> handleStreamException(error, "এফডিআর তালিকা লোড করা যায়নি") }
                            .collect { list ->
                                _fdrAccounts.value = list
                                baseSnapshot.update { it.copy(fdrAccounts = list) }
                                persistSnapshotKey(OfflineSnapshotSerializer.KEY_FDR, OfflineSnapshotSerializer.serializeFdr(list))
                                val today = BengaliFormatters.todayIsoDate()
                                list.filter {
                                    it.status == "ACTIVE" &&
                                        it.maturityDate.isNotBlank() &&
                                        it.maturityDate <= today &&
                                        it.id !in syncedMaturedFdrIds
                                }.forEach { matured ->
                                    syncedMaturedFdrIds.add(matured.id)
                                    viewModelScope.launch { repository.syncFdrMaturityStatus(matured) }
                                }
                            }
                    }
                }
                attachOnce("fdr_offers") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeFdrOffers(isAdmin = true, uid = currentUserId)
                            .catch { error -> handleStreamException(error, "এফডিআর অফার লোড করা যায়নি") }
                            .collect { _fdrOffers.value = it }
                    }
                }
                attachOnce("fdr_offer_interests") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeFdrOfferInterests(isAdmin = true, uid = currentUserId)
                            .catch { _ -> }
                            .collect { _fdrOfferInterests.value = it }
                    }
                }
                attachOnce("areas") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeAreas().catch { _ -> }.collect { list ->
                            baseSnapshot.update { it.copy(areas = list) }
                            persistSnapshotKey(OfflineSnapshotSerializer.KEY_AREAS, OfflineSnapshotSerializer.serializeAreas(list))
                        }
                    }
                }
            }
            "MEDIA_GALLERY" -> {
                attachOnce("media_gallery") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeMediaPosts(isAdmin = true, uid = currentUserId)
                            .catch { error -> handleStreamException(error, "মিডিয়া গ্যালারি লোড করা যায়নি") }
                            .collect { _mediaPosts.value = it }
                    }
                }
                attachOnce("media_comments") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeMediaComments().catch { _ -> }.collect { _mediaComments.value = it }
                    }
                }
            }
            "AUDIT_SYNC" -> {
                attachOnce("activity_logs") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeActivityLogs()
                            .catch { error -> handleStreamException(error, "কার্যক্রম লগ লোড করা যায়নি") }
                            .collect {
                                _activityLogs.value = it
                                persistSnapshotKey(OfflineSnapshotSerializer.KEY_ACTIVITY_LOGS, OfflineSnapshotSerializer.serializeActivityLogs(it))
                            }
                    }
                }
                attachOnce("financial_adjustments") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeFinancialAdjustments(isAdmin = true, uid = currentUserId)
                            .catch { _ -> }
                            .collect { list ->
                                baseSnapshot.update { it.copy(financialAdjustments = list) }
                                persistSnapshotKey(OfflineSnapshotSerializer.KEY_ADJUSTMENTS, OfflineSnapshotSerializer.serializeAdjustments(list))
                            }
                    }
                }
            }
            "ONLINE_PAYMENTS", "ADMIN_NOTIFICATIONS" -> {
                attachOnce("payment_transactions") {
                    listenerJobs += viewModelScope.launch {
                        repository.observePayments(isAdmin = true, uid = currentUserId)
                            .catch { _ -> }
                            .collect { _payments.value = it }
                    }
                }
            }
            "E_RECEIPTS" -> {
                attachOnce("e_receipts") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeEReceipts(isAdmin = true, uid = currentUserId)
                            .catch { _ -> }
                            .collect { _eReceipts.value = it }
                    }
                }
            }
            "POLICY_NOMINEE" -> {
                attachOnce("nominees") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeNominees(isAdmin = true, uid = currentUserId)
                            .catch { _ -> }
                            .collect { _nominees.value = it }
                    }
                }
                attachOnce("fine_payments") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeFinePayments(isAdmin = true, uid = currentUserId)
                            .catch { _ -> }
                            .collect { _finePayments.value = it }
                    }
                }
                attachOnce("member_ledger_entries") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeMemberLedgerEntries(isAdmin = true, uid = currentUserId)
                            .catch { _ -> }
                            .collect { _memberLedgerEntries.value = it }
                    }
                }
            }
            "MEMBER_LEDGER", "MONEY_LEDGER" -> {
                attachOnce("member_ledger_entries") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeMemberLedgerEntries(isAdmin = true, uid = currentUserId)
                            .catch { _ -> }
                            .collect { _memberLedgerEntries.value = it }
                    }
                }
                attachOnce("financial_adjustments") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeFinancialAdjustments(isAdmin = true, uid = currentUserId)
                            .catch { _ -> }
                            .collect { list ->
                                baseSnapshot.update { it.copy(financialAdjustments = list) }
                                persistSnapshotKey(OfflineSnapshotSerializer.KEY_ADJUSTMENTS, OfflineSnapshotSerializer.serializeAdjustments(list))
                            }
                    }
                }
                attachOnce("fine_payments") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeFinePayments(isAdmin = true, uid = currentUserId)
                            .catch { _ -> }
                            .collect { _finePayments.value = it }
                    }
                }
            }
            "ACCOUNTS", "FINANCE", "COLLECTION_FINANCE",
            "COMMITTEE", "PRODUCTS", "WELFARE_FUND", "BANKING", "STAFF_SALARIES" -> {
                attachOnce("committee_members") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeCommitteeMembers().catch { _ -> }.collect { list ->
                            baseSnapshot.update { it.copy(committeeMembers = list) }
                            persistSnapshotKey(OfflineSnapshotSerializer.KEY_COMMITTEE, OfflineSnapshotSerializer.serializeCommittee(list))
                        }
                    }
                }
                attachOnce("society_products") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeSocietyProducts().catch { _ -> }.collect { list ->
                            baseSnapshot.update { it.copy(products = list) }
                            persistSnapshotKey(OfflineSnapshotSerializer.KEY_PRODUCTS, OfflineSnapshotSerializer.serializeProducts(list))
                        }
                    }
                }
                attachOnce("welfare_fund") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeWelfareTransactions().catch { _ -> }.collect { list ->
                            baseSnapshot.update { it.copy(welfareTransactions = list) }
                            persistSnapshotKey(OfflineSnapshotSerializer.KEY_WELFARE, OfflineSnapshotSerializer.serializeWelfare(list))
                        }
                    }
                }
                attachOnce("bank_accounts") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeBankAccounts().catch { _ -> }.collect { list ->
                            baseSnapshot.update { it.copy(bankAccounts = list) }
                            persistSnapshotKey(OfflineSnapshotSerializer.KEY_BANK_ACCOUNTS, OfflineSnapshotSerializer.serializeBankAccounts(list))
                        }
                    }
                }
                attachOnce("bank_transactions") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeBankTransactions().catch { _ -> }.collect { list ->
                            baseSnapshot.update { it.copy(bankTransactions = list) }
                            persistSnapshotKey(OfflineSnapshotSerializer.KEY_BANK_TX, OfflineSnapshotSerializer.serializeBankTx(list))
                        }
                    }
                }
                attachOnce("staff_salaries") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeStaffSalaries().catch { _ -> }.collect { list ->
                            baseSnapshot.update { it.copy(staffSalaries = list) }
                            persistSnapshotKey(OfflineSnapshotSerializer.KEY_SALARIES, OfflineSnapshotSerializer.serializeSalaries(list))
                        }
                    }
                }
                attachOnce("financial_adjustments") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeFinancialAdjustments(isAdmin = true, uid = currentUserId)
                            .catch { _ -> }
                            .collect { list ->
                                baseSnapshot.update { it.copy(financialAdjustments = list) }
                                persistSnapshotKey(OfflineSnapshotSerializer.KEY_ADJUSTMENTS, OfflineSnapshotSerializer.serializeAdjustments(list))
                            }
                    }
                }
            }
            "DIRECT_SMS", "INTERNET_MESSAGING", "MESSAGES", "NOTIFICATIONS" -> {
                attachOnce("sms_messaging") {
                    startAdminSmsSubsystems(skipLocalReload = false)
                }
            }
            "SETTINGS" -> {
                attachOnce("activity_logs") {
                    listenerJobs += viewModelScope.launch {
                        repository.observeActivityLogs().catch { _ -> }.collect {
                            _activityLogs.value = it
                            persistSnapshotKey(OfflineSnapshotSerializer.KEY_ACTIVITY_LOGS, OfflineSnapshotSerializer.serializeActivityLogs(it))
                        }
                    }
                }
            }
        }
    }

    private fun startAdminSmsSubsystems(skipLocalReload: Boolean = false) {
        if (!skipLocalReload) {
            // Load offline-first cached members and local SMS history immediately (works with zero internet)
            viewModelScope.launch {
                localSmsStore?.let { store ->
                    _cachedSmsMembers.value = store.loadCachedMembers()
                    val localRecords = store.loadSmsRecords()
                    _localSmsHistory.value = localRecords
                    syncUnsyncedSmsRecords(localRecords)
                }
                refreshSimCards()
            }
        }

        // Observe cloud sms_logs for Super Admin
        listenerJobs += viewModelScope.launch {
            repository.observeSmsLogs()
                .catch { _ ->
                    // Offline mode: local SMS store remains fully functional without blocking UI
                }
                .collect { cloudList ->
                    _cloudSmsHistory.value = cloudList
                }
        }

        // Observe Internet Messaging & Push Delivery collections (Super Admin)
        listenerJobs += viewModelScope.launch {
            repository.observeSocietyMessages()
                .catch { _ -> }
                .collect { _societyMessages.value = it }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeUserInboxNotifications(isAdmin = true, uid = currentUserId)
                .catch { _ -> }
                .collect { _inboxNotifications.value = it }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeDeviceTokens(isAdmin = true, uid = currentUserId)
                .catch { _ -> }
                .collect { _deviceTokens.value = it }
        }
        listenerJobs += viewModelScope.launch {
            repository.observeMessageDeliveryStatuses(isAdmin = true, uid = currentUserId)
                .catch { _ -> }
                .collect { _deliveryStatuses.value = it }
        }

        if (!skipLocalReload) {
            registerCurrentDeviceFcmToken(isAdmin = true)
        }
    }

    private fun startScopedMemberStreams() {
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeSavingsTransactions(isAdmin = false, uid = currentUserId)
                .catch { error -> handleStreamException(error, "আপনার সঞ্চয় লেনদেন লোড করা যায়নি") }
                .collect { list ->
                    baseSnapshot.update { it.copy(savings = list) }
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_SAVINGS, OfflineSnapshotSerializer.serializeSavings(list))
                    if (_isOnline.value) markSyncedNow()
                }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeLoans(isAdmin = false, uid = currentUserId)
                .catch { error -> handleStreamException(error, "আপনার ঋণের তথ্য লোড করা যায়নি") }
                .collect { list ->
                    baseSnapshot.update { it.copy(loans = list) }
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_LOANS, OfflineSnapshotSerializer.serializeLoans(list))
                }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeLoanRepayments(isAdmin = false, uid = currentUserId)
                .catch { error -> handleStreamException(error, "আপনার কিস্তির ইতিহাস লোড করা যায়নি") }
                .collect { list ->
                    baseSnapshot.update { it.copy(repayments = list) }
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_REPAYMENTS, OfflineSnapshotSerializer.serializeRepayments(list))
                }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeMemberRequests(isAdmin = false, uid = currentUserId)
                .catch { error -> handleStreamException(error, "আপনার আবেদন তালিকা লোড করা যায়নি") }
                .collect { _requests.value = it }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeNotifications(isAdmin = false, uid = currentUserId)
                .catch { error -> handleStreamException(error, "নোটিফিকেশন লোড করা যায়নি") }
                .collect {
                    _notifications.value = it
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_NOTIFICATIONS, OfflineSnapshotSerializer.serializeNotifications(it))
                    if (_isOnline.value) markSyncedNow()
                }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeUpdates(isAdmin = false)
                .catch { error -> handleStreamException(error, "আপডেট লোড করা যায়নি") }
                .collect {
                    _updates.value = it
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_UPDATES, OfflineSnapshotSerializer.serializeUpdates(it))
                    if (_isOnline.value) markSyncedNow()
                }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeFdrAccounts(isAdmin = false, uid = currentUserId)
                .catch { error -> handleStreamException(error, "আপনার এফডিআর তথ্য লোড করা যায়নি") }
                .collect { list ->
                    _fdrAccounts.value = list
                    baseSnapshot.update { it.copy(fdrAccounts = list) }
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_FDR, OfflineSnapshotSerializer.serializeFdr(list))
                }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeAreas()
                .catch { _ -> }
                .collect { list ->
                    baseSnapshot.update { it.copy(areas = list) }
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_AREAS, OfflineSnapshotSerializer.serializeAreas(list))
                }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeCommitteeMembers()
                .catch { _ -> }
                .collect { list ->
                    baseSnapshot.update { it.copy(committeeMembers = list) }
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_COMMITTEE, OfflineSnapshotSerializer.serializeCommittee(list))
                }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeSocietyProducts()
                .catch { _ -> }
                .collect { list ->
                    baseSnapshot.update { it.copy(products = list) }
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_PRODUCTS, OfflineSnapshotSerializer.serializeProducts(list))
                }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeFinancialAdjustments(isAdmin = false, uid = currentUserId)
                .catch { _ -> }
                .collect { list ->
                    baseSnapshot.update { it.copy(financialAdjustments = list) }
                    persistSnapshotKey(OfflineSnapshotSerializer.KEY_ADJUSTMENTS, OfflineSnapshotSerializer.serializeAdjustments(list))
                }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeUserInboxNotifications(isAdmin = false, uid = currentUserId)
                .catch { _ -> }
                .collect { list ->
                    _inboxNotifications.value = list
                    if (_isOnline.value) markSyncedNow()
                    handleIncomingMemberInboxMessages(list)
                }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeDeviceTokens(isAdmin = false, uid = currentUserId)
                .catch { _ -> }
                .collect { _deviceTokens.value = it }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeMessageDeliveryStatuses(isAdmin = false, uid = currentUserId)
                .catch { _ -> }
                .collect { _deliveryStatuses.value = it }
        }

        memberDataStreamJobs += viewModelScope.launch {
            repository.observeMediaPosts(isAdmin = false, uid = currentUserId)
                .catch { _ -> }
                .collect { list ->
                    _mediaPosts.value = list
                    if (_isOnline.value) markSyncedNow()
                    notifyMemberForNewAnnouncementMedia(list)
                }
        }

        memberDataStreamJobs += viewModelScope.launch {
            repository.observeMediaComments()
                .catch { _ -> }
                .collect { _mediaComments.value = it }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observePayments(isAdmin = false, uid = currentUserId)
                .catch { _ -> }
                .collect { _payments.value = it }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeEReceipts(isAdmin = false, uid = currentUserId)
                .catch { _ -> }
                .collect { _eReceipts.value = it }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeNominees(isAdmin = false, uid = currentUserId)
                .catch { _ -> }
                .collect { _nominees.value = it }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeFinePayments(isAdmin = false, uid = currentUserId)
                .catch { _ -> }
                .collect { _finePayments.value = it }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeMemberLedgerEntries(isAdmin = false, uid = currentUserId)
                .catch { _ -> }
                .collect { _memberLedgerEntries.value = it }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeSavingsProfitPlans(isAdmin = false, uid = currentUserId)
                .catch { _ -> }
                .collect { _savingsProfitPlans.value = it }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeFdrOffers(isAdmin = false, uid = currentUserId)
                .catch { _ -> }
                .collect { _fdrOffers.value = it }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeFdrOfferInterests(isAdmin = false, uid = currentUserId)
                .catch { _ -> }
                .collect { _fdrOfferInterests.value = it }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeDirectThreads(isAdmin = false, uid = currentUserId)
                .catch { _ -> }
                .collect { threads ->
                    _directThreads.value = threads
                    handleIncomingDirectThreads(threads, isAdmin = false)
                }
        }
        memberDataStreamJobs += viewModelScope.launch {
            repository.observeCallSessions(isAdmin = false, uid = currentUserId)
                .catch { _ -> }
                .collect { sessions ->
                    _callSessions.value = sessions
                    handleIncomingCallAlertCheck(sessions, isAdmin = false)
                }
        }

        registerCurrentDeviceFcmToken(isAdmin = false)
    }

    private fun notifyMemberForNewAnnouncementMedia(posts: List<MediaGalleryPost>) {
        val context = appContext ?: return
        posts.filter { it.published && (it.sendAnnouncement || it.pinned || it.category == "ANNOUNCEMENT") }
            .take(3)
            .forEach { post ->
                val alertKey = "media_${post.mediaCode.ifBlank { post.id }}"
                if (!SomitiNotificationHelper.wasAlreadyAlerted(context, alertKey)) {
                    SomitiNotificationHelper.showMessageNotification(
                        context = context,
                        notificationCode = alertKey,
                        messageId = post.mediaCode.ifBlank { post.id },
                        title = "নতুন ছবি ও ঘোষণা: ${post.title}",
                        preview = post.description.ifBlank { "সমিতির নতুন ছবি ও ঘোষণা দেখতে ট্যাপ করুন।" }.take(140),
                        senderName = post.authorName.ifBlank { "সুপার এডমিন" },
                        sentDateTime = post.uploadDate
                    )
                }
            }
    }

    private fun handleIncomingMemberInboxMessages(inboxList: List<UserInboxNotification>) {
        val context = appContext ?: return
        val safeKey = currentUserId.replace(Regex("[^A-Za-z0-9_-]"), "").take(48)
        val deliveryById = _deliveryStatuses.value.associateBy { it.id }

        inboxList.filter { !it.read }.forEach { msg ->
            val notifCode = msg.notificationCode.ifBlank { msg.id }
            val inboxDeliveryId = "${msg.messageId}_${safeKey}_INTERNET_INBOX".take(128)
            val pushDeliveryId = "${msg.messageId}_${safeKey}_FCM_PUSH".take(128)

            val existingInboxDelivery = deliveryById[inboxDeliveryId]
            if (existingInboxDelivery != null &&
                existingInboxDelivery.recipientUserId == currentUserId &&
                existingInboxDelivery.status !in listOf("DELIVERED_TO_APP", "READ") &&
                inboxDeliveryId !in acknowledgedDeliveryIds
            ) {
                acknowledgedDeliveryIds.add(inboxDeliveryId)
                viewModelScope.launch {
                    repository.updateMessageDeliveryStatus(
                        deliveryId = inboxDeliveryId,
                        status = "DELIVERED_TO_APP",
                        detailMessage = "সদস্যের অ্যাপ ইনবক্সে পৌঁছেছে"
                    )
                }
            }

            // Show real Android notification banner once per unread message if permitted
            if (!SomitiNotificationHelper.wasAlreadyAlerted(context, notifCode)) {
                val displayed = SomitiNotificationHelper.showMessageNotification(
                    context = context,
                    notificationCode = notifCode,
                    messageId = msg.messageId,
                    title = msg.title,
                    preview = msg.preview.ifBlank { msg.body.take(140) },
                    senderName = msg.senderName,
                    sentDateTime = msg.sentDateTime
                )
                val existingPushDelivery = deliveryById[pushDeliveryId]
                if (displayed &&
                    existingPushDelivery != null &&
                    existingPushDelivery.recipientUserId == currentUserId &&
                    existingPushDelivery.status != "PUSH_DISPLAYED" &&
                    pushDeliveryId !in acknowledgedDeliveryIds
                ) {
                    acknowledgedDeliveryIds.add(pushDeliveryId)
                    viewModelScope.launch {
                        repository.updateMessageDeliveryStatus(
                            deliveryId = pushDeliveryId,
                            status = "PUSH_DISPLAYED",
                            detailMessage = "সদস্যের ফোনের নোটিফিকেশন প্যানেলে প্রদর্শিত হয়েছে"
                        )
                    }
                }
            }
        }
    }

    fun registerCurrentDeviceFcmToken(isAdmin: Boolean = _accessState.value == UserAccessState.SUPER_ADMIN) {
        val context = appContext ?: return
        viewModelScope.launch {
            val member = _currentMember.value
            val result = FcmTokenManager.registerDeviceToken(
                context = context,
                repository = repository,
                userId = currentUserId,
                memberCode = member?.memberCode.orEmpty(),
                userName = member?.name ?: currentUserDisplayName ?: _authSessionSummary.value.email.takeIf { it.isNotBlank() } ?: "ব্যবহারকারী",
                userRole = if (isAdmin) "SUPER_ADMIN" else "MEMBER",
                subscribeToMemberTopic = !isAdmin
            )
            _fcmTokenRegistered.value = result.isSuccess
        }
    }

    private fun handleStreamException(error: Throwable, fallbackMessage: String) {
        val rootError = extractFirestoreRootError(error)
        if (rootError == null && error is CancellationException) throw error
        val classified = classifyFirestoreError(error, fallbackMessage)
        val active = _accessState.value
        if (classified.kind == ClassifiedErrorKind.PERMISSION &&
            active != UserAccessState.SUPER_ADMIN &&
            active != UserAccessState.ACTIVE_MEMBER
        ) {
            return
        }
        if (classified.kind == ClassifiedErrorKind.QUOTA_EXCEEDED) {
            _isQuotaExceeded.value = true
        }
        _errorBanner.value = classified.userMessageBn
    }

    fun dismissError() {
        _errorBanner.value = null
    }

    internal fun runAction(
        successMessage: (Any?) -> String,
        block: suspend () -> Result<Any?>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = block()
                result.fold(
                    onSuccess = { value ->
                        _isQuotaExceeded.value = false
                        _snackbarEvents.tryEmit(successMessage(value))
                    },
                    onFailure = { error ->
                        val classified = classifyFirestoreError(error, "অপারেশন ব্যর্থ হয়েছে।")
                        if (classified.kind == ClassifiedErrorKind.QUOTA_EXCEEDED) {
                            _isQuotaExceeded.value = true
                            _errorBanner.value = classified.userMessageBn
                        }
                        _snackbarEvents.tryEmit(classified.userMessageBn)
                    }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    // -------------------------------------------------------------------------
    // Actions
    // -------------------------------------------------------------------------

    fun createMemberByAdmin(
        name: String,
        customMemberCode: String,
        email: String,
        phone: String,
        address: String,
        status: String,
        photoUri: Uri? = null
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            try {
                val cleanName = name.trim()
                val cleanEmail = email.trim()
                if (cleanEmail.isNotBlank() && !PhoneAndInputValidator.isValidEmail(cleanEmail)) {
                    val msg = "সঠিক Google ইমেইল ঠিকানা লিখুন।"
                    _errorBanner.value = msg
                    _snackbarEvents.tryEmit(msg)
                    return@launch
                }
                val cleanPhone = phone.trim()
                if (cleanPhone.isNotBlank() && !PhoneAndInputValidator.isValidBangladeshPhone(cleanPhone)) {
                    val msg = "সঠিক ১১ সংখ্যার বাংলাদেশি মোবাইল নম্বর লিখুন।"
                    _errorBanner.value = msg
                    _snackbarEvents.tryEmit(msg)
                    return@launch
                }

                var uploadedPhotoUrl: String? = null
                if (photoUri != null && appContext != null) {
                    val photoKey = customMemberCode.trim().ifBlank { "MEM_${System.currentTimeMillis()}" }
                    val photoRes = MediaStorageManager.uploadMemberProfilePhoto(
                        context = appContext,
                        uri = photoUri,
                        memberKey = photoKey
                    )
                    if (photoRes.isFailure) {
                        val msg = photoRes.exceptionOrNull()?.localizedMessage
                            ?: "সদস্যের ছবি আপলোড ব্যর্থ হয়েছে।"
                        _errorBanner.value = msg
                        _snackbarEvents.tryEmit(msg)
                        return@launch
                    }
                    uploadedPhotoUrl = photoRes.getOrNull()
                }

                val createRes = repository.createMemberByAdmin(
                    name = cleanName,
                    customMemberCode = customMemberCode,
                    email = cleanEmail,
                    phone = cleanPhone,
                    address = address,
                    status = status,
                    userId = "",
                    preCreated = true,
                    accountLinked = false,
                    photoUrl = uploadedPhotoUrl
                )
                createRes.fold(
                    onSuccess = { created ->
                        _snackbarEvents.tryEmit("নতুন সদস্য তৈরি হয়েছে (${created.memberCode})")
                        if (created.status.equals("ACTIVE", ignoreCase = true)) {
                            triggerMemberAccountActivatedSms(created)
                        }
                    },
                    onFailure = { err ->
                        val msg = err.localizedMessage ?: "নতুন সদস্য তৈরি ব্যর্থ হয়েছে।"
                        _errorBanner.value = msg
                        _snackbarEvents.tryEmit(msg)
                    }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun setMemberLoginAccess(
        member: Member,
        loginEnabled: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.setMemberLoginAccess(member = member, loginEnabled = loginEnabled).fold(
                    onSuccess = {
                        _snackbarEvents.tryEmit(
                            if (loginEnabled) "সদস্যের লগইন অ্যাক্সেস চালু করা হয়েছে।"
                            else "সদস্যের লগইন অ্যাক্সেস বন্ধ করা হয়েছে।"
                        )
                    },
                    onFailure = { err ->
                        _snackbarEvents.tryEmit(err.localizedMessage ?: "অপারেশন ব্যর্থ হয়েছে।")
                    }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updateMember(
        memberId: String,
        name: String,
        email: String = "",
        updateEmail: Boolean = false,
        forceResetGoogleLink: Boolean = false,
        phone: String,
        address: String,
        joiningDate: String,
        status: String,
        newPhotoUri: Uri? = null,
        removeExistingPhoto: Boolean = false
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            try {
                var uploadedPhotoUrl: String? = null
                val shouldUpdatePhoto = newPhotoUri != null || removeExistingPhoto
                if (newPhotoUri != null && appContext != null) {
                    val photoRes = MediaStorageManager.uploadMemberProfilePhoto(
                        context = appContext,
                        uri = newPhotoUri,
                        memberKey = memberId
                    )
                    if (photoRes.isFailure) {
                        val msg = photoRes.exceptionOrNull()?.localizedMessage
                            ?: "সদস্যের ছবি আপলোড ব্যর্থ হয়েছে।"
                        _errorBanner.value = msg
                        _snackbarEvents.tryEmit(msg)
                        return@launch
                    }
                    uploadedPhotoUrl = photoRes.getOrNull()
                }
                val result = repository.updateMemberByAdmin(
                    memberId = memberId,
                    name = name,
                    email = email,
                    updateEmail = updateEmail,
                    forceResetGoogleLink = forceResetGoogleLink,
                    phone = phone,
                    address = address,
                    joiningDate = joiningDate,
                    status = status,
                    photoUrl = if (removeExistingPhoto) null else uploadedPhotoUrl,
                    updatePhoto = shouldUpdatePhoto
                )
                result.fold(
                    onSuccess = {
                        _snackbarEvents.tryEmit(
                            if (forceResetGoogleLink) "সদস্যের তথ্য হালনাগাদ ও Google সংযোগ রিসেট হয়েছে।"
                            else "সদস্যের তথ্য হালনাগাদ হয়েছে।"
                        )
                    },
                    onFailure = { err ->
                        val msg = err.localizedMessage ?: "সদস্যের তথ্য হালনাগাদ ব্যর্থ হয়েছে।"
                        _errorBanner.value = msg
                        _snackbarEvents.tryEmit(msg)
                    }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updateOwnProfile(name: String, phone: String, address: String) {
        val memberId = _currentMember.value?.id ?: currentUserId
        runAction({ "আপনার প্রোফাইল সফলভাবে হালনাগাদ হয়েছে।" }) {
            repository.updateOwnProfile(memberId, name, phone, address)
        }
    }

    fun changeMemberStatus(member: Member, newStatus: String, rejectionReason: String = "") {
        val activatingPendingMember = member.status.equals("PENDING", ignoreCase = true) &&
            newStatus.equals("ACTIVE", ignoreCase = true)
        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            try {
                val res = repository.updateMemberStatus(member, newStatus, rejectionReason)
                res.fold(
                    onSuccess = {
                        _snackbarEvents.tryEmit(
                            "সদস্যের স্ট্যাটাস '${BengaliFormatters.memberStatusLabel(newStatus)}' করা হয়েছে।"
                        )
                        if (activatingPendingMember) {
                            triggerMemberAccountActivatedSms(member.copy(status = "ACTIVE"))
                        }
                    },
                    onFailure = { e ->
                        val errMsg = e.localizedMessage ?: "অপারেশন সম্পন্ন করা যায়নি।"
                        _errorBanner.value = errMsg
                        _snackbarEvents.tryEmit(errMsg)
                    }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun openMemberApplicationForm() {
        GoogleAuthIntentHolder.set(GoogleAuthLaunchIntent.APPLY_AS_MEMBER)
        _applicationFormRequested.value = true
    }

    fun closeMemberApplicationForm() {
        GoogleAuthIntentHolder.reset()
        _applicationFormRequested.value = false
    }

    fun submitGoogleMemberApplication(
        fullName: String,
        phone: String,
        address: String,
        occupation: String,
        notes: String,
        onResult: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            _applicationSubmitBusy.value = true
            _errorBanner.value = null
            try {
                val session = resolveVerifiedGoogleSession(
                    forceRefresh = false,
                    fallbackDisplayName = currentUserDisplayName
                )
                val email = session.email.ifBlank { _authSessionSummary.value.email }
                val res = repository.submitGoogleMemberApplication(
                    uid = currentUserId,
                    fullName = fullName,
                    email = email,
                    phone = phone,
                    address = address,
                    occupation = occupation,
                    notes = notes,
                    photoUrl = session.photoUrl ?: _authSessionSummary.value.photoUrl
                )
                res.fold(
                    onSuccess = { outcome ->
                        _applicationFormRequested.value = false
                        GoogleAuthIntentHolder.reset()
                        when (outcome) {
                            is MemberApplicationSubmitOutcome.ExistingMemberMatched -> {
                                _memberGateDiagnostic.value = null
                                _currentMember.value = outcome.member
                                _snackbarEvents.tryEmit("আপনার পূর্বের সদস্য প্রোফাইল (${outcome.member.memberCode}) সফলভাবে যুক্ত হয়েছে!")
                                onResult(true, null)
                                clearListeners()
                                initializeSession()
                            }
                            is MemberApplicationSubmitOutcome.Submitted -> {
                                _ownMemberApplication.value = outcome.application
                                _accessState.value = UserAccessState.PENDING_APPROVAL
                                _snackbarEvents.tryEmit("আপনার সদস্য আবেদন সফলভাবে জমা হয়েছে!")
                                onResult(true, null)
                            }
                        }
                    },
                    onFailure = { err ->
                        val msg = err.localizedMessage ?: "সদস্য আবেদন জমা দেওয়া যায়নি।"
                        _snackbarEvents.tryEmit(msg)
                        onResult(false, msg)
                    }
                )
            } finally {
                _applicationSubmitBusy.value = false
            }
        }
    }

    fun approveMemberApplication(application: MemberApplication) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        val wasAlreadyApproved = application.status.equals("APPROVED", ignoreCase = true)
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.approveMemberApplication(application).fold(
                    onSuccess = { member ->
                        _snackbarEvents.tryEmit("${member.name} (${member.memberCode}) অনুমোদিত ও সক্রিয় হয়েছেন।")
                        if (!wasAlreadyApproved && member.status.equals("ACTIVE", ignoreCase = true)) {
                            triggerMemberAccountActivatedSms(
                                member.copy(
                                    phone = member.phone.ifBlank { application.phone },
                                    normalizedPhone = member.normalizedPhone.ifBlank { application.normalizedPhone }
                                )
                            )
                        }
                    },
                    onFailure = { err ->
                        val msg = err.localizedMessage ?: "আবেদন অনুমোদন করা যায়নি।"
                        _errorBanner.value = msg
                        _snackbarEvents.tryEmit(msg)
                    }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun rejectMemberApplication(application: MemberApplication, reason: String) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.rejectMemberApplication(application, reason).fold(
                    onSuccess = {
                        _snackbarEvents.tryEmit("আবেদনটি প্রত্যাখ্যান করা হয়েছে।")
                    },
                    onFailure = { err ->
                        val msg = err.localizedMessage ?: "আবেদন প্রত্যাখ্যান করা যায়নি।"
                        _errorBanner.value = msg
                        _snackbarEvents.tryEmit(msg)
                    }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun toggleMemberAdmin(member: Member, grantAdmin: Boolean) =
        runAction({ if (grantAdmin) "সুপার এডমিন অনুমতি দেওয়া হয়েছে।" else "সুপার এডমিন অনুমতি বাতিল করা হয়েছে।" }) {
            repository.setMemberAdminRole(member, grantAdmin)
        }

    fun loadMemberDeletionPreview(member: Member) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        viewModelScope.launch {
            _isLoadingDeletionPreview.value = true
            _memberDeletionPreview.value = null
            repository.previewMemberDeletion(member).fold(
                onSuccess = { preview ->
                    _memberDeletionPreview.value = preview
                },
                onFailure = { err ->
                    _errorBanner.value = err.localizedMessage ?: "সদস্যের লেনদেন যাচাই করতে সমস্যা হয়েছে।"
                    _snackbarEvents.tryEmit(_errorBanner.value ?: "সদস্যের লেনদেন যাচাই করতে সমস্যা হয়েছে।")
                }
            )
            _isLoadingDeletionPreview.value = false
        }
    }

    fun clearMemberDeletionPreview() {
        _memberDeletionPreview.value = null
        _isLoadingDeletionPreview.value = false
    }

    fun dismissCleanupReport() {
        _lastCleanupReport.value = null
    }

    fun deleteMember(member: Member) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            _memberDeletionPreview.value = null
            val result = repository.deleteMemberWithAllRelatedData(member)
            result.fold(
                onSuccess = { report ->
                    _lastCleanupReport.value = report
                    if (!report.success) {
                        _errorBanner.value = report.summaryMessage
                    }
                    _snackbarEvents.tryEmit(report.summaryMessage)
                },
                onFailure = { err ->
                    val classified = classifyFirestoreError(err, "সদস্য ও সংশ্লিষ্ট লেনদেন মুছতে ব্যর্থ হয়েছে।")
                    _errorBanner.value = classified.userMessageBn
                    _snackbarEvents.tryEmit(classified.userMessageBn)
                }
            )
            _isBusy.value = false
        }
    }

    fun recordSavings(
        member: Member,
        type: String,
        amount: Double,
        paymentMethod: String,
        depositDate: String,
        description: String,
        customTransactionCode: String = "",
        savingsType: String = "",
        durationCount: Int = 0,
        startDate: String = "",
        endDate: String = "",
        onResult: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        if (amount <= 0 || amount > 100_000_000) {
            val msg = "সঠিক টাকার পরিমাণ লিখুন।"
            _snackbarEvents.tryEmit(msg)
            onResult(false, msg)
            return
        }
        if (type == "WITHDRAWAL" && amount > member.totalSavings) {
            val msg = "পর্যাপ্ত সঞ্চয় ব্যালেন্স নেই (বর্তমান: ${BengaliFormatters.formatTaka(member.totalSavings)})।"
            _snackbarEvents.tryEmit(msg)
            onResult(false, msg)
            return
        }
        val cleanCustomCode = customTransactionCode.trim().take(40)
        if (cleanCustomCode.isNotBlank() && !PhoneAndInputValidator.isValidCustomCode(cleanCustomCode)) {
            val msg = "সঠিক কাস্টম Transaction ID লিখুন (৩-৪০ অক্ষর, শুধু ইংরেজি বর্ণ, সংখ্যা, '-' বা '_')।"
            _snackbarEvents.tryEmit(msg)
            onResult(false, msg)
            return
        }
        val cleanDepositDate = SavingsTermHelper.normalizeIsoDate(depositDate).ifBlank {
            BengaliFormatters.todayIsoDate()
        }
        val normSavingsType = SavingsTermHelper.normalizeType(savingsType)
        val hasTerm = normSavingsType.isNotEmpty() || durationCount > 0
        if (hasTerm) {
            if (normSavingsType.isEmpty()) {
                val msg = "অনুগ্রহ করে সঞ্চয়ের ধরন নির্বাচন করুন।"
                _snackbarEvents.tryEmit(msg)
                onResult(false, msg)
                return
            }
            if (durationCount !in SavingsTermHelper.MIN_DURATION..SavingsTermHelper.MAX_DURATION) {
                val msg = "মেয়াদ কমপক্ষে ১ বা তার বেশি ধনাত্মক পূর্ণসংখ্যা হতে হবে।"
                _snackbarEvents.tryEmit(msg)
                onResult(false, msg)
                return
            }
            val candidateStart = SavingsTermHelper.normalizeIsoDate(startDate).ifBlank { cleanDepositDate }
            if (!SavingsTermHelper.isValidIsoDate(candidateStart)) {
                val msg = "সঠিক শুরুর তারিখ লিখুন (YYYY-MM-DD)।"
                _snackbarEvents.tryEmit(msg)
                onResult(false, msg)
                return
            }
        }
        val resolvedStartDate = if (normSavingsType.isNotEmpty() && durationCount > 0) {
            SavingsTermHelper.normalizeIsoDate(startDate).ifBlank { cleanDepositDate }
        } else {
            ""
        }
        val resolvedEndDate = if (normSavingsType.isNotEmpty() && durationCount > 0) {
            SavingsTermHelper.calculateEndDate(resolvedStartDate, normSavingsType, durationCount)
                .ifBlank { SavingsTermHelper.normalizeIsoDate(endDate) }
        } else {
            ""
        }
        val resolvedUnit = if (normSavingsType.isNotEmpty() && durationCount > 0) {
            SavingsTermHelper.unitForType(normSavingsType)
        } else {
            ""
        }

        val deterministicDocId = "SAV_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val mutationId = "MUT_${deterministicDocId}"
        if (!_isOnline.value && offlineDao != null) {
            val txCode = cleanCustomCode.ifBlank {
                BengaliFormatters.generateCode(if (type == "DEPOSIT") "SAV" else "WDR")
            }
            val json = JSONObject().apply {
                put("memberId", member.id)
                put("memberUserId", member.userId)
                put("memberName", member.name)
                put("memberCode", member.memberCode)
                put("transactionCode", txCode)
                put("type", type)
                put("amount", amount)
                put("paymentMethod", paymentMethod)
                put("depositDate", cleanDepositDate)
                put("description", description.trim())
                if (normSavingsType.isNotEmpty() && durationCount > 0) {
                    put("savingsType", normSavingsType)
                    put("durationCount", durationCount)
                    put("durationUnit", resolvedUnit)
                    put("startDate", resolvedStartDate)
                    put("endDate", resolvedEndDate)
                }
            }.toString()
            enqueueOfflineOp(
                entityType = OfflineEntityTypes.SAVINGS,
                operationType = OfflineOpTypes.CREATE,
                entityId = deterministicDocId,
                displayTitle = "${member.name} • ${BengaliFormatters.txTypeLabel(type)} (${BengaliFormatters.formatTaka(amount)})",
                amountDelta = if (type == "DEPOSIT") amount else -amount,
                payloadJson = json
            )
            val updatedTotalForSms = computeUpdatedMemberTotalSavingsForSms(
                member = member,
                txType = type,
                amount = amount,
                txCode = txCode,
                docId = deterministicDocId
            )
            handleAdminTransactionAlertAfterWrite(
                entityDocId = deterministicDocId,
                transactionId = txCode,
                member = member,
                transactionType = if (type == "WITHDRAWAL") {
                    AdminTransactionAlertType.SAVINGS_WITHDRAWAL
                } else {
                    AdminTransactionAlertType.SAVINGS_DEPOSIT
                },
                amount = amount,
                dateTimeText = "${cleanDepositDate} ${BengaliFormatters.currentIsoDateTime().substringAfter(' ', "")}".trim(),
                createdOnline = false
            )
            triggerMemberSavingsSms(
                member = member,
                type = type,
                amount = amount,
                transactionCode = txCode,
                updatedTotalSavings = updatedTotalForSms
            )
            onResult(true, null)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            try {
                val result = repository.recordSavingsTransaction(
                    member = member,
                    type = type,
                    amount = amount,
                    paymentMethod = paymentMethod,
                    depositDate = cleanDepositDate,
                    description = description,
                    docIdOverride = deterministicDocId,
                    clientMutationId = mutationId,
                    customTransactionCode = cleanCustomCode,
                    isOfflineReplay = false,
                    savingsType = normSavingsType,
                    durationCount = durationCount,
                    startDate = resolvedStartDate,
                    endDate = resolvedEndDate
                )
                result.fold(
                    onSuccess = { code ->
                        _isQuotaExceeded.value = false
                        val updatedTotalForSms = computeUpdatedMemberTotalSavingsForSms(
                            member = member,
                            txType = type,
                            amount = amount,
                            txCode = code,
                            docId = deterministicDocId
                        )
                        handleAdminTransactionAlertAfterWrite(
                            entityDocId = deterministicDocId,
                            transactionId = code,
                            member = member,
                            transactionType = if (type == "WITHDRAWAL") {
                                AdminTransactionAlertType.SAVINGS_WITHDRAWAL
                            } else {
                                AdminTransactionAlertType.SAVINGS_DEPOSIT
                            },
                            amount = amount,
                            dateTimeText = "${depositDate.ifBlank { BengaliFormatters.todayIsoDate() }} ${BengaliFormatters.currentIsoDateTime().substringAfter(' ', "")}".trim(),
                            createdOnline = true
                        )
                        triggerMemberSavingsSms(
                            member = member,
                            type = type,
                            amount = amount,
                            transactionCode = code,
                            updatedTotalSavings = updatedTotalForSms
                        )
                        _snackbarEvents.tryEmit("${BengaliFormatters.txTypeLabel(type)} সফল ($code)")
                        onResult(true, null)
                    },
                    onFailure = { error ->
                        val classified = classifyFirestoreError(error, "সঞ্চয় সংরক্ষণ করা যায়নি।")
                        if (classified.kind == ClassifiedErrorKind.QUOTA_EXCEEDED) {
                            _isQuotaExceeded.value = true
                            _errorBanner.value = classified.userMessageBn
                        }
                        _snackbarEvents.tryEmit(classified.userMessageBn)
                        onResult(false, classified.userMessageBn)
                    }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun createLoan(
        member: Member,
        principalAmount: Double,
        interestRate: Double,
        durationMonths: Int,
        purpose: String,
        remarks: String,
        initialStatus: String = "PENDING",
        isAdminCreating: Boolean = false,
        policyNumber: String = "",
        disbursementMethod: String = "CASH",
        disbursementReference: String = "",
        disbursementDate: String = "",
        endDate: String = "",
        disbursementRemarks: String = "",
        onResult: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        if (principalAmount <= 0 || purpose.trim().length < 2) {
            val msg = "সঠিক ঋণের পরিমাণ ও উদ্দেশ্য লিখুন।"
            _snackbarEvents.tryEmit(msg)
            onResult(false, msg)
            return
        }
        val cleanPolicy = policyNumber.trim().take(40)
        if (cleanPolicy.isNotBlank() && !PhoneAndInputValidator.isValidCustomCode(cleanPolicy)) {
            val msg = "সঠিক Policy Number লিখুন (৩-৪০ অক্ষর, শুধু ইংরেজি বর্ণ, সংখ্যা, '-' বা '_')।"
            _snackbarEvents.tryEmit(msg)
            onResult(false, msg)
            return
        }
        val deterministicLoanId = "LN_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val mutationId = "MUT_${deterministicLoanId}"
        if (!_isOnline.value && offlineDao != null) {
            val loanCode = BengaliFormatters.generateCode("LN")
            val totalPayable = kotlin.math.round((principalAmount * (1.0 + interestRate / 100.0)) * 100.0) / 100.0
            val monthly = kotlin.math.round((totalPayable / durationMonths.coerceAtLeast(1)) * 100.0) / 100.0
            val finalStatus = if (isAdminCreating) initialStatus else "PENDING"
            val resolvedUserId = (if (isAdminCreating) member.userId else member.userId.ifBlank { currentUserId }).trim()
            val json = JSONObject().apply {
                put("loanCode", loanCode)
                put("memberId", member.id)
                put("memberUserId", resolvedUserId)
                put("memberName", member.name.trim().ifBlank { "সদস্য" })
                put("memberCode", member.memberCode.trim().ifBlank { "BMAS-MEM" })
                put("principalAmount", principalAmount)
                put("interestRate", interestRate)
                put("durationMonths", durationMonths)
                put("monthlyInstallment", monthly)
                put("totalPayable", totalPayable)
                put("purpose", purpose.trim())
                put("remarks", remarks.trim())
                put("initialStatus", finalStatus)
                put("isAdminCreating", isAdminCreating)
                put("applicationDate", BengaliFormatters.todayIsoDate())
                put("policyNumber", cleanPolicy)
                put("disbursementMethod", disbursementMethod)
                put("disbursementReference", disbursementReference.trim())
                put("disbursementDate", disbursementDate.trim())
                put("endDate", endDate.trim())
                put("disbursementRemarks", disbursementRemarks.trim())
            }.toString()
            enqueueOfflineOp(
                entityType = OfflineEntityTypes.LOAN,
                operationType = OfflineOpTypes.CREATE,
                entityId = deterministicLoanId,
                displayTitle = "${member.name} • নতুন ঋণ (${BengaliFormatters.formatTaka(principalAmount)})",
                amountDelta = principalAmount,
                payloadJson = json
            )
            if (isAdminCreating) {
                handleAdminTransactionAlertAfterWrite(
                    entityDocId = deterministicLoanId,
                    transactionId = loanCode,
                    member = member,
                    transactionType = AdminTransactionAlertType.LOAN,
                    amount = principalAmount,
                    dateTimeText = BengaliFormatters.currentIsoDateTime(),
                    createdOnline = false
                )
                if (finalStatus.uppercase() in setOf("ACTIVE", "APPROVED")) {
                    triggerMemberLoanGrantedSms(
                        member = member,
                        principalAmount = principalAmount,
                        totalPayable = totalPayable,
                        monthlyInstallment = monthly,
                        loanCode = loanCode
                    )
                }
            }
            onResult(true, null)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            try {
                val result = repository.createLoanApplication(
                    member = member,
                    principalAmount = principalAmount,
                    interestRate = interestRate,
                    durationMonths = durationMonths,
                    purpose = purpose,
                    remarks = remarks,
                    initialStatus = initialStatus,
                    isAdminCreating = isAdminCreating,
                    docIdOverride = deterministicLoanId,
                    clientMutationId = mutationId,
                    policyNumber = cleanPolicy,
                    disbursementMethod = disbursementMethod,
                    disbursementReference = disbursementReference,
                    disbursementDate = disbursementDate,
                    endDate = endDate,
                    disbursementRemarks = disbursementRemarks,
                    isOfflineReplay = false
                )
                result.fold(
                    onSuccess = { code ->
                        _isQuotaExceeded.value = false
                        if (isAdminCreating) {
                            handleAdminTransactionAlertAfterWrite(
                                entityDocId = deterministicLoanId,
                                transactionId = code,
                                member = member,
                                transactionType = AdminTransactionAlertType.LOAN,
                                amount = principalAmount,
                                dateTimeText = BengaliFormatters.currentIsoDateTime(),
                                createdOnline = true
                            )
                            if (initialStatus.uppercase() in setOf("ACTIVE", "APPROVED")) {
                                val totals = SavingsLoanReconciliation.computeLoanTotals(
                                    principalAmount = principalAmount,
                                    interestRate = interestRate,
                                    durationMonths = durationMonths,
                                    customMonthlyInstallment = null,
                                    paidAmount = 0.0
                                )
                                triggerMemberLoanGrantedSms(
                                    member = member,
                                    principalAmount = principalAmount,
                                    totalPayable = totals.totalPayable,
                                    monthlyInstallment = totals.monthlyInstallment,
                                    loanCode = code
                                )
                            }
                        }
                        _snackbarEvents.tryEmit(
                            if (isAdminCreating) "ঋণের রেকর্ড তৈরি হয়েছে ($code)"
                            else "আপনার ঋণের আবেদন সফলভাবে জমা হয়েছে ($code)!"
                        )
                        onResult(true, null)
                    },
                    onFailure = { err ->
                        val classified = classifyFirestoreError(err, "ঋণের আবেদন জমা দেওয়া যায়নি। আবার চেষ্টা করুন।")
                        if (classified.kind == ClassifiedErrorKind.QUOTA_EXCEEDED) {
                            _isQuotaExceeded.value = true
                        }
                        _errorBanner.value = classified.userMessageBn
                        _snackbarEvents.tryEmit(classified.userMessageBn)
                        onResult(false, classified.userMessageBn)
                    }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updateLoanStatus(
        loan: LoanRecord,
        newStatus: String,
        remarks: String,
        disbursementMethod: String = loan.disbursementMethod,
        disbursementReference: String = loan.disbursementReference,
        disbursementDate: String = loan.disbursementDate,
        endDate: String = loan.endDate,
        disbursementRemarks: String = loan.disbursementRemarks,
        policyNumber: String = loan.policyNumber
    ) {
        if (!_isOnline.value && offlineDao != null) {
            val json = JSONObject().apply {
                put("loanCode", loan.loanCode)
                put("memberId", loan.memberId)
                put("memberUserId", loan.memberUserId)
                put("memberName", loan.memberName)
                put("principalAmount", loan.principalAmount)
                put("newStatus", newStatus)
                put("remarks", remarks.trim())
                put("disbursementMethod", disbursementMethod)
                put("disbursementReference", disbursementReference.trim())
                put("disbursementDate", disbursementDate.trim())
                put("endDate", endDate.trim())
                put("disbursementRemarks", disbursementRemarks.trim())
                put("policyNumber", policyNumber.trim())
            }.toString()
            val shouldSendLoanGrantSms = newStatus.uppercase() in setOf("ACTIVE", "APPROVED") &&
                loan.status.uppercase() !in setOf("ACTIVE", "APPROVED", "OVERDUE", "COMPLETED")
            enqueueOfflineOp(
                entityType = OfflineEntityTypes.LOAN,
                operationType = OfflineOpTypes.UPDATE_STATUS,
                entityId = loan.id,
                displayTitle = "${loan.memberName} (${loan.loanCode}) • ${BengaliFormatters.loanStatusLabel(newStatus)}",
                payloadJson = json,
                baseUpdatedAtMillis = loan.updatedAt?.toDate()?.time ?: 0L
            )
            if (shouldSendLoanGrantSms) {
                triggerMemberLoanGrantedSms(
                    member = Member(
                        id = loan.memberId,
                        userId = loan.memberUserId,
                        name = loan.memberName,
                        memberCode = loan.memberCode
                    ),
                    principalAmount = loan.principalAmount,
                    totalPayable = loan.totalPayable,
                    monthlyInstallment = loan.monthlyInstallment,
                    loanCode = loan.loanCode
                )
            }
            return
        }
        val shouldSendLoanGrantSms = newStatus.uppercase() in setOf("ACTIVE", "APPROVED") &&
            loan.status.uppercase() !in setOf("ACTIVE", "APPROVED", "OVERDUE", "COMPLETED")
        runAction({ "ঋণের অবস্থা '${BengaliFormatters.loanStatusLabel(newStatus)}' করা হয়েছে।" }) {
            repository.updateLoanStatus(
                loan = loan,
                newStatus = newStatus,
                remarks = remarks,
                disbursementMethod = disbursementMethod,
                disbursementReference = disbursementReference,
                disbursementDate = disbursementDate,
                endDate = endDate,
                disbursementRemarks = disbursementRemarks,
                policyNumber = policyNumber
            ).also { res ->
                if (res.isSuccess && shouldSendLoanGrantSms) {
                    triggerMemberLoanGrantedSms(
                        member = Member(
                            id = loan.memberId,
                            userId = loan.memberUserId,
                            name = loan.memberName,
                            memberCode = loan.memberCode
                        ),
                        principalAmount = loan.principalAmount,
                        totalPayable = loan.totalPayable,
                        monthlyInstallment = loan.monthlyInstallment,
                        loanCode = loan.loanCode
                    )
                }
            }
        }
    }

    fun recordLoanRepayment(
        loan: LoanRecord,
        amount: Double,
        paymentMethod: String,
        paymentDate: String,
        remarks: String,
        customRepaymentCode: String = "",
        onResult: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        if (amount <= 0 || amount > loan.remainingBalance + 1.0) {
            val msg = "সঠিক কিস্তির পরিমাণ লিখুন (বকেয়া: ${BengaliFormatters.formatTaka(loan.remainingBalance)})।"
            _snackbarEvents.tryEmit(msg)
            onResult(false, msg)
            return
        }
        val cleanCustomCode = customRepaymentCode.trim().take(40)
        if (cleanCustomCode.isNotBlank() && !PhoneAndInputValidator.isValidCustomCode(cleanCustomCode)) {
            val msg = "সঠিক কাস্টম Repayment ID লিখুন (৩-৪০ অক্ষর, শুধু ইংরেজি বর্ণ, সংখ্যা, '-' বা '_')।"
            _snackbarEvents.tryEmit(msg)
            onResult(false, msg)
            return
        }
        val deterministicRepId = "REP_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val mutationId = "MUT_${deterministicRepId}"
        if (!_isOnline.value && offlineDao != null) {
            val repCode = cleanCustomCode.ifBlank { BengaliFormatters.generateCode("LPY") }
            val json = JSONObject().apply {
                put("repaymentCode", repCode)
                put("loanId", loan.id)
                put("loanCode", loan.loanCode)
                put("memberId", loan.memberId)
                put("memberUserId", loan.memberUserId)
                put("memberName", loan.memberName)
                put("totalPayable", loan.totalPayable)
                put("amount", amount)
                put("paymentMethod", paymentMethod)
                put("paymentDate", paymentDate.ifBlank { BengaliFormatters.todayIsoDate() })
                put("remarks", remarks.trim())
            }.toString()
            val updatedRemaining = SavingsLoanReconciliation.round2((loan.remainingBalance - amount).coerceAtLeast(0.0))
            enqueueOfflineOp(
                entityType = OfflineEntityTypes.REPAYMENT,
                operationType = OfflineOpTypes.CREATE,
                entityId = deterministicRepId,
                displayTitle = "${loan.memberName} • কিস্তি (${BengaliFormatters.formatTaka(amount)})",
                amountDelta = amount,
                payloadJson = json
            )
            triggerMemberLoanRepaymentSms(
                memberHint = Member(
                    id = loan.memberId,
                    userId = loan.memberUserId,
                    name = loan.memberName,
                    memberCode = loan.memberCode
                ),
                loanCode = loan.loanCode,
                paidAmount = amount,
                remainingBalance = updatedRemaining,
                repaymentCode = repCode
            )
            onResult(true, null)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            try {
                val result = repository.recordLoanRepayment(
                    loan = loan,
                    amount = amount,
                    paymentMethod = paymentMethod,
                    paymentDate = paymentDate,
                    remarks = remarks,
                    docIdOverride = deterministicRepId,
                    clientMutationId = mutationId,
                    customRepaymentCode = cleanCustomCode,
                    isOfflineReplay = false
                )
                result.fold(
                    onSuccess = { code ->
                        _isQuotaExceeded.value = false
                        val updatedRemaining = SavingsLoanReconciliation.round2((loan.remainingBalance - amount).coerceAtLeast(0.0))
                        triggerMemberLoanRepaymentSms(
                            memberHint = Member(
                                id = loan.memberId,
                                userId = loan.memberUserId,
                                name = loan.memberName,
                                memberCode = loan.memberCode
                            ),
                            loanCode = loan.loanCode,
                            paidAmount = amount,
                            remainingBalance = updatedRemaining,
                            repaymentCode = code
                        )
                        _snackbarEvents.tryEmit("কিস্তি পরিশোধ সফল ($code)")
                        onResult(true, null)
                    },
                    onFailure = { error ->
                        val classified = classifyFirestoreError(error, "কিস্তি পরিশোধ করা যায়নি।")
                        if (classified.kind == ClassifiedErrorKind.QUOTA_EXCEEDED) {
                            _isQuotaExceeded.value = true
                            _errorBanner.value = classified.userMessageBn
                        }
                        _snackbarEvents.tryEmit(classified.userMessageBn)
                        onResult(false, classified.userMessageBn)
                    }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun addExpense(category: String, amount: Double, expenseDate: String, description: String) =
        addIncomeOrExpense("EXPENSE", category, "", amount, expenseDate, description)

    fun addIncomeOrExpense(
        entryType: String,
        category: String,
        source: String,
        amount: Double,
        entryDate: String,
        description: String
    ) {
        if (amount <= 0 || description.trim().length < 2) {
            _snackbarEvents.tryEmit("সঠিক টাকার পরিমাণ এবং কমপক্ষে ২ অক্ষরের বিবরণ দিন।")
            return
        }
        val safeType = if (entryType.equals("INCOME", true)) "INCOME" else "EXPENSE"
        if (!_isOnline.value && offlineDao != null) {
            val docId = "FIN-${System.currentTimeMillis()}"
            val code = BengaliFormatters.generateCode(if (safeType == "INCOME") "INC" else "EXP")
            val json = JSONObject().apply {
                put("expenseCode", code)
                put("entryType", safeType)
                put("category", category)
                put("source", source.trim())
                put("amount", amount)
                put("expenseDate", entryDate.ifBlank { BengaliFormatters.todayIsoDate() })
                put("description", description.trim())
            }.toString()
            val label = if (safeType == "INCOME") "আয়" else "খরচ"
            enqueueOfflineOp(
                entityType = OfflineEntityTypes.EXPENSE,
                operationType = OfflineOpTypes.CREATE,
                entityId = docId,
                displayTitle = "$label • ${BengaliFormatters.expenseCategoryLabel(category)} (${BengaliFormatters.formatTaka(amount)})",
                amountDelta = if (safeType == "INCOME") amount else -amount,
                payloadJson = json
            )
            return
        }
        runAction({ code -> "${if (safeType == "INCOME") "আয়" else "খরচ"} সংরক্ষিত হয়েছে ($code)" }) {
            repository.addIncomeOrExpense(safeType, category, source, amount, entryDate, description)
        }
    }

    fun deleteExpense(expense: Expense) {
        if (!_isOnline.value && offlineDao != null) {
            val json = JSONObject().apply {
                put("expenseCode", expense.expenseCode)
                put("amount", expense.amount)
            }.toString()
            enqueueOfflineOp(
                entityType = OfflineEntityTypes.EXPENSE,
                operationType = OfflineOpTypes.DELETE,
                entityId = expense.id,
                displayTitle = "মুছে ফেলা: ${expense.expenseCode}",
                payloadJson = json
            )
            return
        }
        runAction({ "আয়-ব্যয় রেকর্ড মুছে ফেলা হয়েছে।" }) {
            repository.deleteExpense(expense)
        }
    }

    fun submitMemberRequest(
        requestType: String,
        amount: Double,
        durationMonths: Int,
        reason: String,
        onResult: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        val member = _currentMember.value
        if (member == null) {
            val msg = "সদস্য প্রোফাইল পাওয়া যায়নি।"
            _snackbarEvents.tryEmit(msg)
            onResult(false, msg)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            try {
                val result = repository.submitMemberRequest(member, requestType, amount, durationMonths, reason)
                result.fold(
                    onSuccess = { code ->
                        _snackbarEvents.tryEmit("আপনার আবেদন জমা হয়েছে ($code)")
                        onResult(true, null)
                    },
                    onFailure = { err ->
                        val msg = err.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "আবেদন জমা দেওয়া যায়নি। আবার চেষ্টা করুন।"
                        _errorBanner.value = msg
                        _snackbarEvents.tryEmit(msg)
                        onResult(false, msg)
                    }
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun reviewMemberRequest(
        request: MemberRequest,
        approve: Boolean,
        adminComment: String,
        autoSyncFinancial: Boolean = true
    ) = runAction({ if (approve) "আবেদন অনুমোদিত হয়েছে।" else "আবেদন প্রত্যাখ্যাত হয়েছে।" }) {
        repository.reviewMemberRequest(
            request = request,
            approve = approve,
            adminComment = adminComment,
            defaultInterestRate = settings.value.defaultInterestRate,
            autoSyncFinancial = autoSyncFinancial
        )
    }

    fun sendNotification(
        title: String,
        message: String,
        targetType: String,
        targetUserId: String,
        targetMemberName: String,
        category: String = "ANNOUNCEMENT"
    ) = runAction({ "নোটিফিকেশন সফলভাবে পাঠানো হয়েছে!" }) {
        repository.sendNotification(title, message, targetType, targetUserId, targetMemberName, category)
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationAsRead(notificationId)
        }
    }

    fun deleteNotification(notificationId: String) =
        runAction({ "নোটিফিকেশন মুছে ফেলা হয়েছে।" }) {
            repository.deleteNotification(notificationId)
        }

    fun createUpdate(
        title: String,
        content: String,
        category: String,
        published: Boolean,
        imageUri: Uri? = null
    ) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) {
            _snackbarEvents.tryEmit("শুধুমাত্র সুপার এডমিন আপডেট প্রকাশ করতে পারবেন।")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            var uploadedUrl: String? = null
            var uploadedPath: String? = null
            if (imageUri != null && appContext != null) {
                val updateRefId = BengaliFormatters.generateCode("UPD")
                val uploadRes = MediaStorageManager.uploadMediaFiles(
                    context = appContext,
                    uris = listOf(imageUri),
                    folderName = "updates",
                    postCode = updateRefId
                )
                uploadRes.fold(
                    onSuccess = { uploadedList ->
                        val first = uploadedList.firstOrNull()
                        uploadedUrl = first?.downloadUrl
                        uploadedPath = first?.storagePath?.takeIf { it.isNotBlank() }
                    },
                    onFailure = { err ->
                        _isBusy.value = false
                        val msg = err.localizedMessage ?: "ঘোষণার ছবি আপলোড ব্যর্থ হয়েছে।"
                        _errorBanner.value = msg
                        _snackbarEvents.tryEmit(msg)
                        return@launch
                    }
                )
            }
            val result = repository.createUpdate(
                title = title,
                content = content,
                category = category,
                published = published,
                imageUrl = uploadedUrl,
                storagePath = uploadedPath
            )
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    if (published && uploadedUrl != null) {
                        runCatching {
                            repository.sendNotification(
                                title = title.trim(),
                                message = content.trim().take(900),
                                targetType = "ALL",
                                targetUserId = "ALL",
                                targetMemberName = "সকল সদস্য",
                                category = "ANNOUNCEMENT"
                            )
                        }
                    }
                    _snackbarEvents.tryEmit("নতুন আপডেট সংরক্ষিত হয়েছে।")
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "আপডেট সংরক্ষণ ব্যর্থ হয়েছে।"
                    _errorBanner.value = msg
                    _snackbarEvents.tryEmit(msg)
                }
            )
        }
    }

    fun editUpdate(
        updateId: String,
        title: String,
        content: String,
        category: String,
        published: Boolean,
        newImageUri: Uri? = null,
        removeExistingImage: Boolean = false
    ) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            var uploadedUrl: String? = null
            var uploadedPath: String? = null
            val updateImageFields = newImageUri != null || removeExistingImage
            if (newImageUri != null && appContext != null) {
                val uploadRes = MediaStorageManager.uploadMediaFiles(
                    context = appContext,
                    uris = listOf(newImageUri),
                    folderName = "updates",
                    postCode = updateId
                )
                uploadRes.fold(
                    onSuccess = { uploadedList ->
                        val first = uploadedList.firstOrNull()
                        uploadedUrl = first?.downloadUrl
                        uploadedPath = first?.storagePath?.takeIf { it.isNotBlank() }
                    },
                    onFailure = { err ->
                        _isBusy.value = false
                        val msg = err.localizedMessage ?: "ছবি আপলোড ব্যর্থ হয়েছে।"
                        _errorBanner.value = msg
                        _snackbarEvents.tryEmit(msg)
                        return@launch
                    }
                )
            }
            val result = repository.editUpdate(
                updateId = updateId,
                title = title,
                content = content,
                category = category,
                published = published,
                imageUrl = if (removeExistingImage) null else uploadedUrl,
                storagePath = if (removeExistingImage) null else uploadedPath,
                updateImageFields = updateImageFields
            )
            _isBusy.value = false
            result.fold(
                onSuccess = { _snackbarEvents.tryEmit("আপডেট হালনাগাদ হয়েছে।") },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "আপডেট হালনাগাদ ব্যর্থ হয়েছে।"
                    _errorBanner.value = msg
                    _snackbarEvents.tryEmit(msg)
                }
            )
        }
    }

    fun deleteUpdate(updateId: String, title: String) =
        runAction({ "আপডেট মুছে ফেলা হয়েছে।" }) {
            repository.deleteUpdate(updateId, title)
        }

    fun saveSocietySettings(newSettings: SocietySettings) {
        if (!_isOnline.value && offlineDao != null) {
            val payload = OfflineSnapshotSerializer.settingsToJson(newSettings).toString()
            enqueueOfflineOp(
                entityType = OfflineEntityTypes.SETTINGS,
                operationType = OfflineOpTypes.UPDATE,
                entityId = "general",
                displayTitle = "সমিতির সেটিংস হালনাগাদ",
                payloadJson = payload
            )
            return
        }
        runAction({ "সমিতির সেটিংস সফলভাবে সংরক্ষিত হয়েছে।" }) {
            repository.saveSocietySettings(newSettings)
        }
    }

    fun createFdrAccount(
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
    ) = runAction({ accNo -> "এফডিআর অ্যাকাউন্ট তৈরি হয়েছে ($accNo)" }) {
        repository.createFdrAccount(
            member = member,
            fdrAccountNumber = fdrAccountNumber,
            depositAmount = depositAmount,
            openingDate = openingDate,
            maturityDate = maturityDate,
            durationMonths = durationMonths,
            annualInterestRate = annualInterestRate,
            profitCalculationMethod = profitCalculationMethod,
            paymentMethod = paymentMethod,
            notes = notes
        )
    }

    fun updateFdrPermittedInfo(fdr: FdrAccount, notes: String) =
        runAction({ "এফডিআর তথ্য সফলভাবে হালনাগাদ হয়েছে।" }) {
            repository.updateFdrPermittedInfo(fdr, notes)
        }

    fun closeOrCancelFdr(fdr: FdrAccount, newStatus: String, closureRemarks: String) =
        runAction({ "এফডিআর '${BengaliFormatters.fdrStatusLabel(newStatus)}' করা হয়েছে।" }) {
            repository.closeOrCancelFdrAccount(fdr, newStatus, closureRemarks)
        }

    // -------------------------------------------------------------------------
    // Direct SIM SMS Actions (Strictly Super Admin ONLY)
    // -------------------------------------------------------------------------

    fun refreshSimCards() {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        val engine = directSmsEngine ?: return
        _availableSims.value = engine.detectActiveSims()
    }

    fun syncUnsyncedSmsLogsNow() {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        viewModelScope.launch {
            val syncedCount = syncUnsyncedSmsRecords(_localSmsHistory.value)
            if (syncedCount > 0) {
                _snackbarEvents.tryEmit("${BengaliFormatters.formatCount(syncedCount)}টি এসএমএস রেকর্ড ক্লাউডে সিঙ্ক হয়েছে।")
            }
        }
    }

    fun cancelRemainingBulkSms() {
        if (bulkSmsJob?.isActive == true) {
            bulkSmsJob?.cancel()
            _smsBulkProgress.value = _smsBulkProgress.value.copy(
                isRunning = false,
                cancelled = true
            )
            _snackbarEvents.tryEmit("অবশিষ্ট বাল্ক এসএমএস পাঠানো বাতিল করা হয়েছে।")
        }
    }

    fun dispatchDirectSmsBatch(
        recipients: List<SmsRecipientDraft>,
        subject: String,
        messageTemplate: String,
        simCard: SimCardInfo
    ) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) {
            _snackbarEvents.tryEmit("শুধুমাত্র সুপার এডমিন সরাসরি এসএমএস পাঠাতে পারবেন।")
            return
        }
        val context = appContext
        val engine = directSmsEngine
        val store = localSmsStore
        if (context == null || engine == null || store == null) {
            _snackbarEvents.tryEmit("সিম এসএমএস ইঞ্জিন প্রস্তুত নয়।")
            return
        }
        if (_smsBulkProgress.value.isRunning) {
            _snackbarEvents.tryEmit("বর্তমানে একটি এসএমএস ব্যাচ পাঠানো হচ্ছে। অনুগ্রহ করে অপেক্ষা করুন।")
            return
        }
        if (!DirectSmsEngine.hasSendSmsPermission(context)) {
            _snackbarEvents.tryEmit("এসএমএস পাঠানোর অনুমতি (SEND_SMS) প্রয়োজন।")
            return
        }
        val readinessError = DirectSmsEngine.checkCellularReadiness(context)
        if (readinessError != null) {
            _snackbarEvents.tryEmit(readinessError)
            return
        }

        val cleanTemplate = messageTemplate.trim()
        if (cleanTemplate.isEmpty()) {
            _snackbarEvents.tryEmit("অনুগ্রহ করে এসএমএস বার্তা লিখুন।")
            return
        }

        val validRecipients = recipients
            .mapNotNull { draft ->
                val normalized = SmsSegmentCalculator.normalizePhoneNumber(draft.phoneNumber)
                if (SmsSegmentCalculator.isValidPhoneNumber(normalized)) {
                    draft.copy(phoneNumber = normalized)
                } else {
                    null
                }
            }
            .distinctBy { it.phoneNumber }

        if (validRecipients.isEmpty()) {
            _snackbarEvents.tryEmit("কোনো সঠিক মোবাইল নম্বর পাওয়া যায়নি।")
            return
        }

        val batchId = if (validRecipients.size > 1) BengaliFormatters.generateBatchId() else ""
        val cleanSubject = subject.trim().take(120)
        val senderName = (_currentMember.value?.name ?: currentUserDisplayName ?: _authSessionSummary.value.email.takeIf { it.isNotBlank() } ?: "সুপার এডমিন").take(100)

        bulkSmsJob = viewModelScope.launch {
            _smsBulkProgress.value = SmsBulkProgress(
                isRunning = true,
                batchId = batchId,
                totalCount = validRecipients.size,
                processedCount = 0,
                sentCount = 0,
                failedCount = 0,
                currentRecipientName = validRecipients.first().recipientName,
                cancelled = false
            )

            try {
                for ((index, recipient) in validRecipients.withIndex()) {
                    val personalizedText = SmsSegmentCalculator.personalizeMessage(
                        template = cleanTemplate,
                        recipientName = recipient.recipientName,
                        memberCode = recipient.recipientMemberCode
                    ).take(1600)
                    val metrics = SmsSegmentCalculator.calculateMetrics(personalizedText)
                    val smsCode = BengaliFormatters.generateSmsCode()
                    val nowIso = BengaliFormatters.currentIsoDateTime()

                    _smsBulkProgress.value = _smsBulkProgress.value.copy(
                        currentRecipientName = recipient.recipientName
                    )

                    val initialRecord = SmsLogRecord(
                        id = smsCode,
                        smsCode = smsCode,
                        batchId = batchId,
                        recipientMemberId = recipient.recipientMemberId.take(128),
                        recipientMemberCode = recipient.recipientMemberCode.take(32),
                        recipientName = recipient.recipientName.ifBlank { recipient.phoneNumber }.take(100),
                        phoneNumber = recipient.phoneNumber,
                        subject = cleanSubject,
                        message = personalizedText,
                        simSlotIndex = simCard.slotIndex.coerceIn(-1, 4),
                        simDisplayName = simCard.displayName.take(100),
                        segmentCount = metrics.segmentCount.coerceIn(1, 30),
                        status = "SENDING",
                        errorMessage = "",
                        attemptCount = 1,
                        sentDateTime = nowIso,
                        sentBy = currentUserId,
                        sentByName = senderName,
                        isSyncedToCloud = false,
                        localCreatedAtMs = System.currentTimeMillis()
                    )

                    _localSmsHistory.value = store.upsertSmsRecord(initialRecord)

                    var currentRecordRef = initialRecord
                    engine.sendDirectSms(
                        smsCode = smsCode,
                        phoneNumber = recipient.phoneNumber,
                        message = personalizedText,
                        simCard = simCard
                    ) { newStatus, errorMsg ->
                        viewModelScope.launch {
                            val updated = currentRecordRef.copy(
                                status = newStatus,
                                errorMessage = errorMsg.take(300),
                                isSyncedToCloud = false
                            )
                            currentRecordRef = updated
                            _localSmsHistory.value = store.upsertSmsRecord(updated)

                            // Update active batch live counters cleanly
                            val prog = _smsBulkProgress.value
                            if (prog.batchId == batchId && prog.totalCount > 0) {
                                when (newStatus) {
                                    "SENT_TO_NETWORK" -> {
                                        _smsBulkProgress.value = prog.copy(
                                            sentCount = (prog.sentCount + 1).coerceAtMost(prog.totalCount)
                                        )
                                    }
                                    "FAILED" -> {
                                        _smsBulkProgress.value = prog.copy(
                                            failedCount = (prog.failedCount + 1).coerceAtMost(prog.totalCount)
                                        )
                                    }
                                }
                            }
                            trySyncSingleSmsRecord(updated)
                        }
                    }

                    _smsBulkProgress.value = _smsBulkProgress.value.copy(
                        processedCount = index + 1
                    )

                    // Rate-limit sequential bulk SMS dispatch to protect carrier queue & prevent Android throttling
                    if (index < validRecipients.lastIndex) {
                        delay(1500L)
                    }
                }

                // Log summary audit event when online
                if (DirectSmsEngine.isInternetConnected(context)) {
                    val summary = if (validRecipients.size == 1) {
                        "সরাসরি সিম এসএমএস পাঠানো হয়েছে: ${validRecipients.first().recipientName} (${validRecipients.first().phoneNumber}) • ${simCard.displayName}"
                    } else {
                        "বাল্ক সরাসরি সিম এসএমএস (${BengaliFormatters.formatCount(validRecipients.size)} জন প্রাপক) • ${simCard.displayName}"
                    }
                    repository.logSmsAuditEvent(
                        details = summary,
                        entityId = batchId.ifBlank { validRecipients.first().phoneNumber }
                    )
                }

                _snackbarEvents.tryEmit(
                    if (validRecipients.size == 1) {
                        "সিমের মাধ্যমে এসএমএস পাঠানো শুরু হয়েছে (${simCard.displayName})।"
                    } else {
                        "${BengaliFormatters.formatCount(validRecipients.size)} জন প্রাপকের কাছে সিম এসএমএস পাঠানো সম্পন্ন হয়েছে।"
                    }
                )
            } finally {
                _smsBulkProgress.value = _smsBulkProgress.value.copy(isRunning = false)
            }
        }
    }

    /**
     * Manual retry strictly for FAILED or PENDING SMS records only. Never auto-resends SENT/DELIVERED SMS.
     */
    fun retryFailedSms(record: SmsLogRecord, simCard: SimCardInfo) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) {
            _snackbarEvents.tryEmit("শুধুমাত্র সুপার এডমিন পুনরায় এসএমএস পাঠাতে পারবেন।")
            return
        }
        if (record.status !in listOf("FAILED", "PENDING")) {
            _snackbarEvents.tryEmit("ইতিমধ্যে প্রেরিত বা চলমান এসএমএস পুনরায় পাঠানো যাবে না।")
            return
        }
        val context = appContext
        val engine = directSmsEngine
        val store = localSmsStore
        if (context == null || engine == null || store == null) return

        if (MemberTransactionSmsFormatter.isAccountActivationSmsCode(record.smsCode) &&
            (adminAlertLogStore?.isMemberAutoSmsConsentAccepted() != true ||
                !DirectSmsEngine.hasSendSmsPermission(context))
        ) {
            _pendingAccountSmsConsentPrompt.value = record
            return
        }

        if (!DirectSmsEngine.hasSendSmsPermission(context)) {
            _snackbarEvents.tryEmit("এসএমএস পাঠানোর অনুমতি (SEND_SMS) প্রয়োজন।")
            return
        }
        val readinessError = DirectSmsEngine.checkCellularReadiness(context)
        if (readinessError != null) {
            _snackbarEvents.tryEmit(readinessError)
            return
        }

        val rawCandidatePhone = if (SmsSegmentCalculator.isValidPhoneNumber(record.phoneNumber)) {
            record.phoneNumber
        } else if (record.recipientMemberId.isNotBlank()) {
            members.value.firstOrNull { it.id == record.recipientMemberId }?.phone.orEmpty()
                .ifBlank { record.phoneNumber }
        } else {
            record.phoneNumber
        }
        val cleanPhone = SmsSegmentCalculator.normalizePhoneNumber(rawCandidatePhone)
        if (!SmsSegmentCalculator.isValidPhoneNumber(cleanPhone)) {
            _snackbarEvents.tryEmit("সঠিক মোবাইল নম্বর না থাকায় পুনরায় পাঠানো যাচ্ছে না।")
            return
        }
        val isMemberTxSms = record.smsCode.startsWith("MEM_")
        if (isMemberTxSms) {
            val alertStore = adminAlertLogStore
            if (alertStore != null) {
                if (alertStore.isMemberSmsAlreadySent(record.smsCode)) {
                    _snackbarEvents.tryEmit("ডুপ্লিকেট এড়াতে একই Transaction ID-তে দ্বিতীয়বার SMS পাঠানো হবে না।")
                    return
                }
                if (!alertStore.tryAcquireMemberSmsDispatch(record.smsCode)) {
                    _snackbarEvents.tryEmit("এই লেনদেনের SMS ইতিমধ্যেই পাঠানো হচ্ছে।")
                    return
                }
            }
        }

        viewModelScope.launch {
            val nextAttempt = (record.attemptCount + 1).coerceAtMost(50)
            var currentRecordRef = record.copy(
                phoneNumber = cleanPhone,
                simSlotIndex = simCard.slotIndex.coerceIn(-1, 4),
                simDisplayName = simCard.displayName.take(100),
                status = "SENDING",
                errorMessage = "",
                attemptCount = nextAttempt,
                sentDateTime = BengaliFormatters.currentIsoDateTime(),
                isSyncedToCloud = false
            )
            _localSmsHistory.value = store.upsertSmsRecord(currentRecordRef)

            engine.sendDirectSms(
                smsCode = currentRecordRef.smsCode,
                phoneNumber = cleanPhone,
                message = currentRecordRef.message,
                simCard = simCard
            ) { newStatus, errorMsg ->
                viewModelScope.launch {
                    if (isMemberTxSms) {
                        when (newStatus) {
                            "SENT_TO_NETWORK", "DELIVERED" -> adminAlertLogStore?.markMemberSmsSent(currentRecordRef.smsCode)
                            "FAILED" -> adminAlertLogStore?.clearMemberSmsSentForRetry(currentRecordRef.smsCode)
                            else -> adminAlertLogStore?.markMemberSmsNotSent(currentRecordRef.smsCode)
                        }
                    }
                    val updated = currentRecordRef.copy(
                        status = newStatus,
                        errorMessage = errorMsg.take(300),
                        isSyncedToCloud = false
                    )
                    currentRecordRef = updated
                    _localSmsHistory.value = store.upsertSmsRecord(updated)
                    trySyncSingleSmsRecord(updated)
                }
            }
            _snackbarEvents.tryEmit("পুনরায় সিমের মাধ্যমে এসএমএস পাঠানো হচ্ছে (${record.recipientName})...")
        }
    }

    internal suspend fun trySyncSingleSmsRecord(record: SmsLogRecord) {
        val context = appContext ?: return
        val store = localSmsStore ?: return
        if (!SmsSegmentCalculator.isValidPhoneNumber(record.phoneNumber)) return
        if (!DirectSmsEngine.isInternetConnected(context)) return
        val result = repository.upsertSmsLog(record)
        if (result.isSuccess) {
            _localSmsHistory.value = store.markSynced(record.smsCode)
        }
    }

    private suspend fun syncUnsyncedSmsRecords(records: List<SmsLogRecord>): Int {
        val context = appContext ?: return 0
        val store = localSmsStore ?: return 0
        if (!DirectSmsEngine.isInternetConnected(context)) return 0
        var syncedCount = 0
        records.filter { !it.isSyncedToCloud }.forEach { rec ->
            val result = repository.upsertSmsLog(rec)
            if (result.isSuccess) {
                _localSmsHistory.value = store.markSynced(rec.smsCode)
                syncedCount += 1
            }
        }
        return syncedCount
    }

    private fun smsStatusPriority(status: String): Int = when (status.uppercase()) {
        "PENDING" -> 1
        "SENDING" -> 2
        "FAILED" -> 3
        "SENT_TO_NETWORK" -> 4
        "DELIVERED" -> 5
        else -> 0
    }

    // -------------------------------------------------------------------------
    // Combined Internet + SIM Messaging Actions
    // -------------------------------------------------------------------------

    fun markInboxNotificationRead(notification: UserInboxNotification) {
        viewModelScope.launch {
            repository.markUserInboxMessageRead(notification)
        }
    }

    fun markAllInboxNotificationsRead() {
        val unread = _inboxNotifications.value.filter { !it.read }
        if (unread.isEmpty()) return
        viewModelScope.launch {
            unread.forEach { repository.markUserInboxMessageRead(it) }
            _snackbarEvents.tryEmit("সকল বার্তা পঠিত হিসেবে চিহ্নিত হয়েছে।")
        }
    }

    /**
     * Dispatches a message using the chosen delivery mode:
     * - SIM_SMS_ONLY: Uses existing physical SIM SMS system (works offline too)
     * - INTERNET_ONLY: Stores in Firestore inbox + queues FCM push notifications (requires internet)
     * - BOTH: Executes BOTH independently with separate per-channel delivery tracking & duplicate prevention
     */
    fun sendCombinedMessage(
        recipients: List<Member>,
        targetType: String,
        deliveryMode: String,
        title: String,
        bodyTemplate: String,
        attachmentName: String,
        attachmentDataUri: String,
        selectedSim: SimCardInfo
    ) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) {
            _snackbarEvents.tryEmit("শুধুমাত্র সুপার এডমিন মেসেজ পাঠাতে পারবেন।")
            return
        }
        val context = appContext ?: return
        val distinctRecipients = recipients.distinctBy { it.id.ifBlank { it.userId.ifBlank { it.phone } } }
        if (distinctRecipients.isEmpty()) {
            _snackbarEvents.tryEmit("কমপক্ষে একজন সদস্য নির্বাচন করুন।")
            return
        }

        val includeInternet = deliveryMode == "INTERNET_ONLY" || deliveryMode == "BOTH"
        val includeSim = deliveryMode == "SIM_SMS_ONLY" || deliveryMode == "BOTH"

        if (includeInternet && !DirectSmsEngine.isInternetConnected(context)) {
            _snackbarEvents.tryEmit("ইন্টারনেট মেসেজ পাঠাতে ওয়াই-ফাই বা মোবাইল ডেটা চালু থাকা প্রয়োজন।")
            return
        }

        if (includeSim) {
            if (!DirectSmsEngine.hasSendSmsPermission(context)) {
                _snackbarEvents.tryEmit("সিম এসএমএস পাঠানোর অনুমতি (SEND_SMS) প্রদান করুন।")
                return
            }
            val readinessError = DirectSmsEngine.checkCellularReadiness(context)
            if (readinessError != null) {
                _snackbarEvents.tryEmit(readinessError)
                return
            }
        }

        val messageCode = BengaliFormatters.generateMessageCode()
        val activeTokenUids = _deviceTokens.value
            .filter { it.active && it.fcmToken.isNotBlank() }
            .map { it.userId }
            .toSet()

        viewModelScope.launch {
            _isBusy.value = true
            try {
                // Step 1: Internet & Campaign Tracking (when online or Internet mode selected)
                if (includeInternet || DirectSmsEngine.isInternetConnected(context)) {
                    val campaignResult = repository.createMessageCampaign(
                        messageCode = messageCode,
                        title = title,
                        bodyTemplate = bodyTemplate,
                        targetType = targetType,
                        deliveryMode = deliveryMode,
                        recipients = distinctRecipients,
                        attachmentName = attachmentName,
                        attachmentDataUri = attachmentDataUri,
                        activeDeviceTokenUids = activeTokenUids
                    )
                    if (campaignResult.isFailure && includeInternet) {
                        _snackbarEvents.tryEmit(
                            campaignResult.exceptionOrNull()?.localizedMessage
                                ?: "ইন্টারনেট মেসেজ সংরক্ষণ করা যায়নি।"
                        )
                        return@launch
                    }
                }

                // Step 2: Independent Physical SIM SMS Dispatch (when SIM_SMS_ONLY or BOTH)
                if (includeSim) {
                    val simDrafts = distinctRecipients
                        .filter { SmsSegmentCalculator.isValidPhoneNumber(it.phone) }
                        .map { m ->
                            SmsRecipientDraft(
                                recipientMemberId = m.id,
                                recipientMemberCode = m.memberCode,
                                recipientName = m.name,
                                phoneNumber = SmsSegmentCalculator.normalizePhoneNumber(m.phone)
                            )
                        }
                    if (simDrafts.isNotEmpty()) {
                        val combinedSmsBody = if (title.isNotBlank()) {
                            "${title.trim()}\n${bodyTemplate.trim()}"
                        } else {
                            bodyTemplate.trim()
                        }
                        dispatchDirectSmsBatchWithCampaignTracking(
                            messageCode = messageCode,
                            recipients = distinctRecipients.filter { SmsSegmentCalculator.isValidPhoneNumber(it.phone) },
                            subject = title,
                            messageTemplate = combinedSmsBody,
                            simCard = selectedSim
                        )
                    } else if (!includeInternet) {
                        _snackbarEvents.tryEmit("নির্বাচিত সদস্যদের সঠিক মোবাইল নম্বর পাওয়া যায়নি।")
                        return@launch
                    }
                }

                val summaryMsg = when (deliveryMode) {
                    "INTERNET_ONLY" -> "${BengaliFormatters.formatCount(distinctRecipients.size)} জন সদস্যের অ্যাপ ইনবক্সে বার্তা পাঠানো হয়েছে!"
                    "SIM_SMS_ONLY" -> "সিম কার্ডের মাধ্যমে এসএমএস পাঠানো শুরু হয়েছে (${selectedSim.displayName})।"
                    else -> "ইন্টারনেট নোটিফিকেশন ও সিম এসএমএস উভয় মাধ্যমে স্বাধীনভাবে পাঠানো শুরু হয়েছে!"
                }
                _snackbarEvents.tryEmit(summaryMsg)
            } finally {
                _isBusy.value = false
            }
        }
    }

    private fun dispatchDirectSmsBatchWithCampaignTracking(
        messageCode: String,
        recipients: List<Member>,
        subject: String,
        messageTemplate: String,
        simCard: SimCardInfo
    ) {
        val context = appContext ?: return
        val engine = directSmsEngine ?: return
        val store = localSmsStore ?: return
        if (_smsBulkProgress.value.isRunning) return

        val senderName = (_currentMember.value?.name ?: currentUserDisplayName ?: _authSessionSummary.value.email.takeIf { it.isNotBlank() } ?: "সুপার এডমিন").take(100)
        bulkSmsJob = viewModelScope.launch {
            _smsBulkProgress.value = SmsBulkProgress(
                isRunning = true,
                batchId = messageCode,
                totalCount = recipients.size,
                processedCount = 0,
                sentCount = 0,
                failedCount = 0,
                currentRecipientName = recipients.firstOrNull()?.name.orEmpty(),
                cancelled = false
            )
            try {
                for ((index, member) in recipients.withIndex()) {
                    val normalizedPhone = SmsSegmentCalculator.normalizePhoneNumber(member.phone)
                    if (!SmsSegmentCalculator.isValidPhoneNumber(normalizedPhone)) continue
                    val targetUid = member.userId.ifBlank { member.id }.take(128)
                    val safeKey = targetUid.replace(Regex("[^A-Za-z0-9_-]"), "").take(48).ifBlank { "m_${member.id.take(24)}" }
                    val simDeliveryDocId = "${messageCode}_${safeKey}_SIM_SMS".take(128)

                    val personalizedText = SmsSegmentCalculator.personalizeMessage(
                        template = messageTemplate,
                        recipientName = member.name,
                        memberCode = member.memberCode
                    ).take(1600)
                    val metrics = SmsSegmentCalculator.calculateMetrics(personalizedText)
                    val smsCode = BengaliFormatters.generateSmsCode()
                    val nowIso = BengaliFormatters.currentIsoDateTime()

                    _smsBulkProgress.value = _smsBulkProgress.value.copy(currentRecipientName = member.name)

                    val initialRecord = SmsLogRecord(
                        id = smsCode,
                        smsCode = smsCode,
                        batchId = messageCode,
                        recipientMemberId = member.id.take(128),
                        recipientMemberCode = member.memberCode.take(32),
                        recipientName = member.name.ifBlank { normalizedPhone }.take(100),
                        phoneNumber = normalizedPhone,
                        subject = subject.trim().take(120),
                        message = personalizedText,
                        simSlotIndex = simCard.slotIndex.coerceIn(-1, 4),
                        simDisplayName = simCard.displayName.take(100),
                        segmentCount = metrics.segmentCount.coerceIn(1, 30),
                        status = "SENDING",
                        errorMessage = "",
                        attemptCount = 1,
                        sentDateTime = nowIso,
                        sentBy = currentUserId,
                        sentByName = senderName,
                        isSyncedToCloud = false,
                        localCreatedAtMs = System.currentTimeMillis()
                    )
                    _localSmsHistory.value = store.upsertSmsRecord(initialRecord)

                    var currentRecordRef = initialRecord
                    engine.sendDirectSms(
                        smsCode = smsCode,
                        phoneNumber = normalizedPhone,
                        message = personalizedText,
                        simCard = simCard
                    ) { newStatus, errorMsg ->
                        viewModelScope.launch {
                            val updated = currentRecordRef.copy(
                                status = newStatus,
                                errorMessage = errorMsg.take(300),
                                isSyncedToCloud = false
                            )
                            currentRecordRef = updated
                            _localSmsHistory.value = store.upsertSmsRecord(updated)
                            trySyncSingleSmsRecord(updated)

                            // Mirror live SIM status independently into message_delivery_status
                            if (DirectSmsEngine.isInternetConnected(context)) {
                                repository.updateMessageDeliveryStatus(
                                    deliveryId = simDeliveryDocId,
                                    status = newStatus,
                                    detailMessage = errorMsg.ifBlank {
                                        "${simCard.displayName} • ${BengaliFormatters.smsStatusLabel(newStatus)}"
                                    }
                                )
                            }

                            val prog = _smsBulkProgress.value
                            if (prog.batchId == messageCode && prog.totalCount > 0) {
                                when (newStatus) {
                                    "SENT_TO_NETWORK" -> _smsBulkProgress.value = prog.copy(sentCount = (prog.sentCount + 1).coerceAtMost(prog.totalCount))
                                    "FAILED" -> _smsBulkProgress.value = prog.copy(failedCount = (prog.failedCount + 1).coerceAtMost(prog.totalCount))
                                }
                            }
                        }
                    }

                    _smsBulkProgress.value = _smsBulkProgress.value.copy(processedCount = index + 1)
                    if (index < recipients.lastIndex) delay(1500L)
                }
            } finally {
                _smsBulkProgress.value = _smsBulkProgress.value.copy(isRunning = false)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Admin Media Gallery & Global Announcement Images (Strictly Super Admin)
    // -------------------------------------------------------------------------

    fun uploadAndSaveMediaPost(
        title: String,
        description: String,
        category: String,
        uris: List<Uri>,
        publishImmediately: Boolean,
        pinned: Boolean,
        audienceType: String,
        targetMemberUids: List<String>,
        sendAnnouncement: Boolean
    ) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) {
            _snackbarEvents.tryEmit("শুধুমাত্র সুপার এডমিন মিডিয়া আপলোড করতে পারবেন।")
            return
        }
        val context = appContext ?: run {
            _snackbarEvents.tryEmit("অ্যাপ কনটেক্সট পাওয়া যায়নি।")
            return
        }
        if (uris.isEmpty()) {
            _snackbarEvents.tryEmit("কমপক্ষে একটি ছবি বা মিডিয়া ফাইল নির্বাচন করুন।")
            return
        }
        if (title.trim().length < 2) {
            _snackbarEvents.tryEmit("শিরোনাম কমপক্ষে ২ অক্ষরের হতে হবে।")
            return
        }
        if (audienceType == "SELECTED" && targetMemberUids.isEmpty()) {
            _snackbarEvents.tryEmit("নির্দিষ্ট সদস্য নির্বাচন করলে কমপক্ষে একজন সদস্য বাছাই করুন।")
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            val mediaCode = BengaliFormatters.generateCode("MED")
            _mediaUploadProgress.value = MediaUploadProgress(
                isUploading = true,
                currentFileIndex = 1,
                totalFiles = uris.size.coerceAtMost(6),
                fraction = 0.05f,
                statusLabel = "Firebase Storage-এ আপলোড হচ্ছে..."
            )

            val uploadResult = MediaStorageManager.uploadMediaFiles(
                context = context,
                uris = uris,
                folderName = "media_gallery",
                postCode = mediaCode
            ) { idx, total, frac, label ->
                _mediaUploadProgress.value = MediaUploadProgress(
                    isUploading = true,
                    currentFileIndex = idx,
                    totalFiles = total,
                    fraction = frac,
                    statusLabel = label.ifBlank { "ফাইল $idx/$total আপলোড হচ্ছে (${(frac * 100).toInt()}%)..." }
                )
            }

            uploadResult.fold(
                onSuccess = { assets ->
                    val mediaUrls = assets.map { it.downloadUrl }
                    val storagePaths = assets.map { it.storagePath }
                    val fileNames = assets.map { it.fileName }
                    val mimeTypes = assets.map { it.mimeType }
                    val usedFallback = assets.any { it.storageBackend == "FIRESTORE_INLINE_FALLBACK" }
                    val storageBackend = if (usedFallback) "FIRESTORE_INLINE_FALLBACK" else "FIREBASE_STORAGE"

                    _mediaUploadProgress.value = _mediaUploadProgress.value.copy(
                        fraction = 0.95f,
                        statusLabel = "ডেটাবেসে সংরক্ষণ হচ্ছে..."
                    )
                    val saveResult = repository.createMediaPost(
                        mediaCode = mediaCode,
                        title = title,
                        description = description,
                        category = category,
                        publishImmediately = publishImmediately,
                        pinned = pinned,
                        audienceType = audienceType,
                        targetMemberUids = targetMemberUids,
                        mediaUrls = mediaUrls,
                        storagePaths = storagePaths,
                        fileNames = fileNames,
                        mimeTypes = mimeTypes,
                        storageBackend = storageBackend,
                        sendAnnouncement = sendAnnouncement
                    )
                    _mediaUploadProgress.value = MediaUploadProgress()
                    _isBusy.value = false

                    saveResult.fold(
                        onSuccess = {
                            if (publishImmediately && sendAnnouncement) {
                                broadcastMediaAnnouncementNotification(
                                    title = title.trim(),
                                    description = description.trim(),
                                    audienceType = audienceType,
                                    targetMemberUids = targetMemberUids
                                )
                            }
                            val baseMsg = if (publishImmediately) {
                                "মিডিয়া সফলভাবে প্রকাশিত হয়েছে!"
                            } else {
                                "মিডিয়া খসড়া (Draft) হিসেবে সংরক্ষিত হয়েছে।"
                            }
                            val suffix = if (usedFallback) {
                                " (Firebase Storage সক্রিয় না থাকায় কমপ্যাক্ট প্রিভিউ সংরক্ষিত)"
                            } else ""
                            _snackbarEvents.tryEmit(baseMsg + suffix)
                        },
                        onFailure = { err ->
                            // Rollback uploaded Storage files if Firestore metadata save failed
                            MediaStorageManager.deleteStoragePaths(storagePaths)
                            val msg = err.localizedMessage ?: "মিডিয়া সংরক্ষণ ব্যর্থ হয়েছে।"
                            _errorBanner.value = msg
                            _snackbarEvents.tryEmit(msg)
                        }
                    )
                },
                onFailure = { err ->
                    _mediaUploadProgress.value = MediaUploadProgress()
                    _isBusy.value = false
                    val msg = err.localizedMessage ?: "মিডিয়া আপলোড ব্যর্থ হয়েছে।"
                    _errorBanner.value = msg
                    _snackbarEvents.tryEmit(msg)
                }
            )
        }
    }

    fun editMediaPost(
        post: MediaGalleryPost,
        title: String,
        description: String,
        category: String,
        published: Boolean,
        pinned: Boolean,
        audienceType: String,
        targetMemberUids: List<String>,
        sendAnnouncement: Boolean
    ) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        val wasDraft = !post.published
        val docId = post.id.ifBlank { post.mediaCode }
        runAction({
            if (published && wasDraft) "মিডিয়া প্রকাশিত হয়েছে!" else "মিডিয়া পোস্ট হালনাগাদ হয়েছে।"
        }) {
            val res = repository.updateMediaPost(
                mediaId = docId,
                title = title,
                description = description,
                category = category,
                published = published,
                pinned = pinned,
                audienceType = audienceType,
                targetMemberUids = targetMemberUids,
                sendAnnouncement = sendAnnouncement
            )
            if (res.isSuccess && wasDraft && published && sendAnnouncement) {
                broadcastMediaAnnouncementNotification(
                    title = title.trim(),
                    description = description.trim(),
                    audienceType = audienceType,
                    targetMemberUids = targetMemberUids
                )
            }
            res
        }
    }

    fun toggleMediaPostPinned(post: MediaGalleryPost) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        val nextPinned = !post.pinned
        runAction({ if (nextPinned) "ঘোষণাটি পিন করা হয়েছে।" else "পিন সরানো হয়েছে।" }) {
            repository.updateMediaPost(
                mediaId = post.id.ifBlank { post.mediaCode },
                title = post.title,
                description = post.description,
                category = post.category,
                published = post.published,
                pinned = nextPinned,
                audienceType = post.audienceType,
                targetMemberUids = post.targetMemberUids,
                sendAnnouncement = post.sendAnnouncement
            )
        }
    }

    fun toggleMediaPostPublished(post: MediaGalleryPost) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        val nextPublished = !post.published
        runAction({ if (nextPublished) "মিডিয়া সদস্যদের জন্য প্রকাশিত হয়েছে।" else "মিডিয়া খসড়ায় (Draft) সরানো হয়েছে।" }) {
            val res = repository.updateMediaPost(
                mediaId = post.id.ifBlank { post.mediaCode },
                title = post.title,
                description = post.description,
                category = post.category,
                published = nextPublished,
                pinned = post.pinned,
                audienceType = post.audienceType,
                targetMemberUids = post.targetMemberUids,
                sendAnnouncement = post.sendAnnouncement
            )
            if (res.isSuccess && nextPublished && post.sendAnnouncement) {
                broadcastMediaAnnouncementNotification(
                    title = post.title,
                    description = post.description,
                    audienceType = post.audienceType,
                    targetMemberUids = post.targetMemberUids
                )
            }
            res
        }
    }

    fun deleteMediaPost(post: MediaGalleryPost) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            val deleteResult = repository.deleteMediaPost(post)
            if (deleteResult.isSuccess) {
                MediaStorageManager.deleteStoragePaths(post.storagePaths)
                _snackbarEvents.tryEmit("মিডিয়া পোস্ট ও ফাইল মুছে ফেলা হয়েছে।")
            } else {
                val msg = deleteResult.exceptionOrNull()?.localizedMessage ?: "মিডিয়া মুছতে সমস্যা হয়েছে।"
                _errorBanner.value = msg
                _snackbarEvents.tryEmit(msg)
            }
            _isBusy.value = false
        }
    }

    private suspend fun broadcastMediaAnnouncementNotification(
        title: String,
        description: String,
        audienceType: String,
        targetMemberUids: List<String>
    ) {
        val body = description.ifBlank { "সমিতির মিডিয়া গ্যালারিতে নতুন ছবি/ঘোষণা প্রকাশিত হয়েছে। অ্যাপের মিডিয়া গ্যালারি থেকে বিস্তারিত দেখুন।" }.take(950)
        if (audienceType == "ALL") {
            runCatching {
                repository.sendNotification(
                    title = title.take(150),
                    message = body,
                    targetType = "ALL",
                    targetUserId = "ALL",
                    targetMemberName = "সকল সদস্য",
                    category = "ANNOUNCEMENT"
                )
            }
        } else {
            val selectedMembers = members.value.filter { it.userId in targetMemberUids }
            selectedMembers.take(25).forEach { member ->
                runCatching {
                    repository.sendNotification(
                        title = title.take(150),
                        message = body,
                        targetType = "MEMBER",
                        targetUserId = member.userId,
                        targetMemberName = member.name,
                        category = "ANNOUNCEMENT"
                    )
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Global Member Homepage Control (Super Admin Only)
    // -------------------------------------------------------------------------

    fun setMemberHomepageEnabled(enabled: Boolean) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) {
            _snackbarEvents.tryEmit("শুধুমাত্র সুপার এডমিন সদস্য হোমপেজ নিয়ন্ত্রণ করতে পারবেন।")
            return
        }
        runAction({
            if (enabled) "সদস্য হোমপেজ সফলভাবে চালু হয়েছে! সকল সদস্য এখন ড্যাশবোর্ড দেখতে পারবেন।"
            else "সদস্য হোমপেজ সাময়িকভাবে বন্ধ করা হয়েছে।"
        }) {
            repository.setMemberHomepageEnabled(enabled)
        }
    }

    // -------------------------------------------------------------------------
    // Media Gallery Comments & Moderation
    // -------------------------------------------------------------------------

    fun setGlobalMediaCommentsEnabled(enabled: Boolean) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        runAction({
            if (enabled) "মিডিয়া গ্যালারিতে সদস্য মন্তব্য চালু করা হয়েছে।"
            else "মিডিয়া গ্যালারিতে সদস্য মন্তব্য বন্ধ করা হয়েছে।"
        }) {
            repository.setGlobalMediaCommentsEnabled(enabled)
        }
    }

    fun setMemberCommentsDisabled(member: Member, disabled: Boolean) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        runAction({
            if (disabled) "${member.name}-এর গ্যালারি মন্তব্য অনুমতি বন্ধ করা হয়েছে।"
            else "${member.name}-এর গ্যালারি মন্তব্য অনুমতি পুনরায় চালু করা হয়েছে।"
        }) {
            repository.setMemberCommentsDisabled(member, disabled)
        }
    }

    fun addMediaComment(
        post: MediaGalleryPost,
        rawText: String,
        parentCommentId: String = "",
        replyToAuthorName: String = ""
    ) {
        val isAdmin = _accessState.value == UserAccessState.SUPER_ADMIN
        runAction({
            if (parentCommentId.isNotBlank()) "মন্তব্যের উত্তর যোগ হয়েছে।"
            else "আপনার মন্তব্য যোগ হয়েছে।"
        }) {
            repository.addMediaComment(
                post = post,
                member = _currentMember.value,
                isAdmin = isAdmin,
                rawText = rawText,
                parentCommentId = parentCommentId,
                replyToAuthorName = replyToAuthorName
            )
        }
    }

    fun editMediaComment(comment: MediaComment, rawText: String) {
        runAction({ "মন্তব্য সম্পাদনা সংরক্ষিত হয়েছে।" }) {
            repository.editMediaComment(comment = comment, newRawText = rawText)
        }
    }

    fun deleteMediaComment(comment: MediaComment) {
        val isAdmin = _accessState.value == UserAccessState.SUPER_ADMIN
        runAction({ "মন্তব্য মুছে ফেলা হয়েছে।" }) {
            repository.deleteMediaComment(comment = comment, isAdmin = isAdmin)
        }
    }

    // -------------------------------------------------------------------------
    // Firebase Storage HD Diagnostic (Super Admin)
    // -------------------------------------------------------------------------

    fun checkFirebaseStorageHealth() {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        viewModelScope.launch {
            _storageHealthStatus.value = _storageHealthStatus.value.copy(
                isChecking = true,
                detailMessage = "Firebase Storage বাকেট যাচাই হচ্ছে..."
            )
            val status = MediaStorageManager.checkStorageBucketStatus()
            _storageHealthStatus.value = status
            _snackbarEvents.tryEmit(status.detailMessage)
        }
    }

    // -------------------------------------------------------------------------
    // Read-Only Historical Financial Audit & JSON Backup (ZERO live deletion)
    // -------------------------------------------------------------------------

    fun loadFinancialResetPreview() {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.previewFinancialTransactionCounts()
            result.fold(
                onSuccess = { preview ->
                    _financialResetPreview.value = preview
                    _snackbarEvents.tryEmit("সম্পূর্ণ ডেটাবেস অডিট রিপোর্ট লোড হয়েছে।")
                },
                onFailure = { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "অডিট রিপোর্ট লোড করা যায়নি।")
                }
            )
            _isBusy.value = false
        }
    }

    fun exportFinancialBackupJson(onReady: (String) -> Unit) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.buildFinancialBackupJson()
            result.fold(
                onSuccess = { json ->
                    _snackbarEvents.tryEmit("সকল সদস্য ও আর্থিক ডেটার পূর্ণ JSON ব্যাকআপ তৈরি হয়েছে!")
                    onReady(json)
                },
                onFailure = { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "ব্যাকআপ তৈরি ব্যর্থ হয়েছে।")
                }
            )
            _isBusy.value = false
        }
    }

    /**
     * Triggered ONLY after Super Admin explicitly confirms the 2-step reset dialog inside SettingsScreen.
     */
    fun executeCompleteAppReset() {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) return
        viewModelScope.launch {
            _isBusy.value = true
            _errorBanner.value = null
            val result = repository.executeCompleteAppReset(isClaimSuperAdmin = true)
            result.fold(
                onSuccess = { report ->
                    // Clear stale local cached SMS member list so deleted members never reappear offline
                    _cachedSmsMembers.value = emptyList()
                    runCatching { localSmsStore?.saveCachedMembers(emptyList()) }
                    viewModelScope.launch(Dispatchers.IO) {
                        runCatching { offlineDao?.clearAllPendingOperations() }
                    }
                    _lastCleanupReport.value = report
                    if (!report.success) {
                        _errorBanner.value = report.summaryMessage
                    }
                    _snackbarEvents.tryEmit(report.summaryMessage)
                    // Refresh preview & all live collections so Dashboard immediately shows 0
                    repository.previewFinancialTransactionCounts().onSuccess { updatedPreview ->
                        _financialResetPreview.value = updatedPreview
                    }
                },
                onFailure = { err ->
                    val classified = classifyFirestoreError(err, "সম্পূর্ণ অ্যাপ রিসেট ব্যর্থ হয়েছে।")
                    _errorBanner.value = classified.userMessageBn
                    _snackbarEvents.tryEmit(classified.userMessageBn)
                }
            )
            _isBusy.value = false
        }
    }

    // -------------------------------------------------------------------------
    // Admin-Managed Savings & Profit Plans CRUD (4 Audience Targets + Notifications)
    // -------------------------------------------------------------------------

    fun upsertSavingsProfitPlanByAdmin(
        existingPlan: SavingsProfitPlan?,
        planName: String,
        monthlySavings: Double,
        durationValue: Int,
        durationUnit: String,
        profitRatePercent: Double,
        additionalRates: List<Double>,
        notes: String,
        publishImmediately: Boolean,
        audienceType: String = existingPlan?.audienceType ?: "ALL",
        selectedMemberIds: List<String> = existingPlan?.targetMemberIds ?: emptyList(),
        targetGroupId: String = existingPlan?.targetGroupId ?: "",
        targetGroupName: String = existingPlan?.targetGroupName ?: ""
    ) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) {
            _snackbarEvents.tryEmit("শুধুমাত্র সুপার এডমিন সঞ্চয় ও মুনাফার পরিকল্পনা তৈরি বা সম্পাদনা করতে পারবেন।")
            return
        }
        runAction({
            if (existingPlan == null) {
                if (publishImmediately) "নতুন সঞ্চয় পরিকল্পনা তৈরি ও প্রকাশিত হয়েছে!" else "নতুন সঞ্চয় পরিকল্পনা খসড়া হিসেবে সংরক্ষিত হয়েছে।"
            } else {
                "সঞ্চয় পরিকল্পনা সফলভাবে আপডেট করা হয়েছে।"
            }
        }) {
            repository.upsertSavingsProfitPlanByAdmin(
                existingPlan = existingPlan,
                planName = planName,
                monthlySavings = monthlySavings,
                durationValue = durationValue,
                durationUnit = durationUnit,
                profitRatePercent = profitRatePercent,
                additionalRates = additionalRates,
                notes = notes,
                publishImmediately = publishImmediately,
                audienceType = audienceType,
                selectedMemberIds = selectedMemberIds,
                targetGroupId = targetGroupId,
                targetGroupName = targetGroupName,
                allMembers = members.value,
                allAreas = areas.value
            )
        }
    }

    fun toggleSavingsProfitPlanPublishedByAdmin(plan: SavingsProfitPlan, publish: Boolean) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) {
            _snackbarEvents.tryEmit("শুধুমাত্র সুপার এডমিন প্রকাশনা অবস্থা পরিবর্তন করতে পারবেন।")
            return
        }
        runAction({
            if (publish) "পরিকল্পনাটি নির্বাচিত সদস্যদের জন্য প্রকাশিত হয়েছে।" else "পরিকল্পনাটি সদস্যদের তালিকা থেকে অপ্রকাশিত করা হয়েছে।"
        }) {
            repository.setSavingsProfitPlanPublishedByAdmin(
                plan = plan,
                publish = publish,
                allMembers = members.value,
                allAreas = areas.value
            )
        }
    }

    fun deleteSavingsProfitPlanByAdmin(plan: SavingsProfitPlan) {
        if (_accessState.value != UserAccessState.SUPER_ADMIN) {
            _snackbarEvents.tryEmit("শুধুমাত্র সুপার এডমিন পরিকল্পনা মুছে ফেলতে পারবেন।")
            return
        }
        runAction({ "সঞ্চয় পরিকল্পনা সফলভাবে মুছে ফেলা হয়েছে।" }) {
            repository.deleteSavingsProfitPlanByAdmin(plan)
        }
    }

    override fun onCleared() {
        super.onCleared()
        networkMonitorJob?.cancel()
        bulkSmsJob?.cancel()
        directSmsEngine?.release()
        releaseActiveCallResources(resetUi = true)
        clearListeners()
    }
}

