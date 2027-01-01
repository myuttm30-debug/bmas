package com.example.data

import android.content.Context
import com.example.util.BengaliFormatters
import com.example.util.FdrCalculator
import com.example.util.PhoneAndInputValidator
import com.example.util.PhoneAuthValidator
import com.example.util.SavingsTermHelper
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToLong

data class SyncedSocietySnapshot(
    val settings: SocietySettings,
    val currentMember: Member?,
    val members: List<Member>? = null,
    val admins: List<AdminRecord>? = null,
    val memberApplications: List<MemberApplication>? = null,
    val passwordResetRequests: List<PasswordResetRequest>? = null,
    val savings: List<SavingsTransaction>,
    val loans: List<LoanRecord>,
    val repayments: List<LoanRepayment>,
    val expenses: List<Expense>? = null,
    val requests: List<MemberRequest>,
    val notifications: List<NotificationItem>,
    val updates: List<SocietyUpdate>,
    val activityLogs: List<ActivityLog>? = null,
    val fdrAccounts: List<FdrAccount>,
    val mediaPosts: List<MediaGalleryPost>,
    val mediaComments: List<MediaComment> = emptyList(),
    val smsLogs: List<SmsLogRecord>? = null,
    val societyMessages: List<SocietyMessage>? = null,
    val inboxNotifications: List<UserInboxNotification>,
    val deviceTokens: List<DeviceTokenRecord>,
    val deliveryStatuses: List<MessageDeliveryStatus>,
    val areas: List<AreaRecord> = emptyList(),
    val committeeMembers: List<CommitteeMemberRecord> = emptyList(),
    val products: List<SocietyProductRecord> = emptyList(),
    val welfareTransactions: List<WelfareTransaction> = emptyList(),
    val bankAccounts: List<BankAccountRecord> = emptyList(),
    val bankTransactions: List<BankTransactionRecord> = emptyList(),
    val staffSalaries: List<StaffSalaryRecord> = emptyList(),
    val financialAdjustments: List<FinancialAdjustmentRecord> = emptyList(),
    val payments: List<PaymentTransactionRecord> = emptyList(),
    val eReceipts: List<EReceiptRecord> = emptyList(),
    val nominees: List<NomineeRecord> = emptyList(),
    val adminNotifications: List<AdminNotificationRecord> = emptyList(),
    val finePayments: List<FinePaymentRecord> = emptyList(),
    val memberLedgerEntries: List<MemberLedgerEntry> = emptyList(),
    val savingsProfitPlans: List<SavingsProfitPlan> = emptyList(),
    val fdrOffers: List<FdrOffer> = emptyList(),
    val fdrOfferInterests: List<FdrOfferInterest> = emptyList()
)

sealed interface GoogleMemberClaimResult {
    data class Matched(val member: Member) : GoogleMemberClaimResult
    data object NotFound : GoogleMemberClaimResult
    data object DuplicateConflict : GoogleMemberClaimResult
    data object EmailNotVerified : GoogleMemberClaimResult
    data object LoginDisabled : GoogleMemberClaimResult
    data class AlreadyLinkedToOtherAccount(val linkedUid: String = "") : GoogleMemberClaimResult
    data class PermissionError(val detail: String = "") : GoogleMemberClaimResult
    data class NetworkError(val detail: String = "") : GoogleMemberClaimResult
}

sealed interface MemberApplicationSubmitOutcome {
    data class Submitted(val application: MemberApplication) : MemberApplicationSubmitOutcome
    data class ExistingMemberMatched(val member: Member) : MemberApplicationSubmitOutcome
}

object GoogleMemberMatcher {
    fun normalizeEmail(raw: String): String =
        PhoneAndInputValidator.normalizeEmail(raw).take(120)

    fun evaluateCandidates(
        uid: String,
        normalizedEmail: String,
        candidates: List<Member>
    ): GoogleMemberClaimResult {
        val targetEmail = normalizeEmail(normalizedEmail)
        if (uid.isBlank() || targetEmail.isBlank()) return GoogleMemberClaimResult.NotFound

        val matching = candidates
            .asSequence()
            .filter { !it.role.equals("SUPER_ADMIN", ignoreCase = true) }
            .distinctBy { it.id.ifBlank { it.memberCode } }
            .filter { candidate ->
                val stored = normalizeEmail(candidate.normalizedEmail.ifBlank { candidate.email })
                stored == targetEmail
            }
            .toList()

        if (matching.isEmpty()) return GoogleMemberClaimResult.NotFound
        if (matching.size > 1) return GoogleMemberClaimResult.DuplicateConflict

        val member = matching.first()
        if (!member.loginEnabled) return GoogleMemberClaimResult.LoginDisabled
        val existingUid = member.userId.trim()
        if (existingUid.isNotBlank() && existingUid != uid) {
            return GoogleMemberClaimResult.AlreadyLinkedToOtherAccount(existingUid)
        }
        return GoogleMemberClaimResult.Matched(member)
    }
}

class SocietyRepository(
    internal val db: FirebaseFirestore,
    internal val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirestoreProvider.getDatabase(context.applicationContext)
    )

    internal val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    internal fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("লগইন ছাড়া ডেটাবেস অ্যাক্সেস করা যাবে না।")
    }

    internal fun currentActorName(): String {
        return auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: "ব্যবহারকারী"
    }

    companion object {
        const val PRIMARY_ADMIN_EMAIL = "ahadsiren@gmail.com"
        const val REVOKED_LEGACY_ADMIN_EMAIL = "myuttm3.0@gmail.com"
        private val bootstrappedAdminUids = ConcurrentHashMap.newKeySet<String>()
    }

    // -------------------------------------------------------------------------
    // Role & Bootstrap Resolution (Google Super Admin Email + Custom Claims + /admins/{uid})
    // -------------------------------------------------------------------------

    suspend fun isUserAdmin(
        uid: String,
        claimRole: String? = null,
        claimUsername: String = "",
        email: String? = null,
        isEmailVerified: Boolean = false
    ): Result<Boolean> {
        val docPath = "admins/$uid"
        return try {
            val currentUser = auth.currentUser
            val effectiveEmail = (email ?: currentUser?.email).orEmpty().trim().lowercase()
            val hasGoogleProvider = currentUser?.providerData?.any {
                it.providerId == GoogleAuthProvider.PROVIDER_ID
            } == true
            val verified = isEmailVerified || (currentUser?.isEmailVerified == true) || hasGoogleProvider

            if (effectiveEmail == REVOKED_LEGACY_ADMIN_EMAIL) {
                return Result.success(false)
            }

            val isPrimaryGoogleAdmin = effectiveEmail == PRIMARY_ADMIN_EMAIL && verified
            if (isPrimaryGoogleAdmin || claimRole.equals("SUPER_ADMIN", ignoreCase = true)) {
                try {
                    ensureExclusiveSuperAdminDocuments(
                        uid = uid,
                        email = effectiveEmail,
                        username = claimUsername,
                        name = currentActorName()
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Allow verified Super Admin to operate even when temporarily offline
                }
                return Result.success(true)
            }

            val existingAdminSnap = try {
                val adminDocRef = db.collection("admins").document(uid)
                runCatching { adminDocRef.get(Source.CACHE).await() }
                    .getOrNull()
                    ?.takeIf { it.exists() }
                    ?: adminDocRef.get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (existingAdminSnap != null && existingAdminSnap.exists()) {
                val docEmail = existingAdminSnap.getString("email").orEmpty().trim().lowercase()
                if (docEmail != REVOKED_LEGACY_ADMIN_EMAIL) {
                    return Result.success(true)
                }
            }

            Result.success(false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    private suspend fun getDocumentCacheFirst(ref: DocumentReference): DocumentSnapshot {
        val cached = runCatching { ref.get(Source.CACHE).await() }.getOrNull()
        if (cached != null && cached.exists()) return cached
        return ref.get().await()
    }

    /**
     * Ensures the sole Super Admin is anchored under their exact Firebase UID
     * and preserves any existing member financial balances/records.
     */
    private suspend fun ensureExclusiveSuperAdminDocuments(
        uid: String,
        email: String,
        username: String,
        name: String
    ) {
        if (uid in bootstrappedAdminUids) return
        val cleanEmail = email.trim().take(120)
        val normEmail = PhoneAndInputValidator.normalizeEmail(cleanEmail)
        val normUsername = PhoneAuthValidator.normalizeUsername(username).take(32)
        val photoUrl = auth.currentUser?.photoUrl?.toString()?.trim()?.takeIf { it.isNotBlank() }?.take(140000)

        val adminRef = db.collection("admins").document(uid)
        val adminSnap = getDocumentCacheFirst(adminRef)
        if (!adminSnap.exists()) {
            val adminData = mutableMapOf<String, Any>(
                "uid" to uid,
                "name" to name.ifBlank { "সুপার এডমিন" }.take(100),
                "grantedBy" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (normEmail.isNotBlank()) {
                adminData["email"] = normEmail
            }
            if (normUsername.isNotBlank()) {
                adminData["username"] = normUsername
            } else if (normEmail.isBlank()) {
                adminData["username"] = "admin"
            }
            adminRef.set(adminData).await()
        } else {
            val adminUpdates = mutableMapOf<String, Any>()
            if (normEmail.isNotBlank() && adminSnap.getString("email").orEmpty() != normEmail) {
                adminUpdates["email"] = normEmail
            }
            if (normUsername.isNotBlank() && adminSnap.getString("username").orEmpty() != normUsername) {
                adminUpdates["username"] = normUsername
            }
            if (adminUpdates.isNotEmpty()) {
                adminRef.update(adminUpdates).await()
            }
        }

        val memberRef = db.collection("members").document(uid)
        val memberSnap = getDocumentCacheFirst(memberRef)
        if (!memberSnap.exists()) {
            val memberData = mutableMapOf<String, Any?>(
                "userId" to uid,
                "memberCode" to "BMAS-ADMIN",
                "name" to name.ifBlank { "সুপার এডমিন" }.take(100),
                "username" to normUsername,
                "email" to cleanEmail,
                "normalizedEmail" to normEmail,
                "phone" to "",
                "normalizedPhone" to "",
                "address" to "প্রধান কার্যালয়",
                "role" to "SUPER_ADMIN",
                "status" to "ACTIVE",
                "mustChangePassword" to false,
                "loginEnabled" to true,
                "preCreated" to false,
                "accountLinked" to true,
                "commentsDisabled" to false,
                "joiningDate" to BengaliFormatters.todayIsoDate(),
                "totalSavings" to 0.0,
                "totalLoanTaken" to 0.0,
                "totalLoanRepaid" to 0.0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (photoUrl != null) memberData["photoUrl"] = photoUrl
            memberRef.set(memberData).await()
        } else {
            val memberUpdates = mutableMapOf<String, Any>()
            if (memberSnap.getString("role").orEmpty() != "SUPER_ADMIN") {
                memberUpdates["role"] = "SUPER_ADMIN"
            }
            if (memberSnap.getString("status").orEmpty() != "ACTIVE") {
                memberUpdates["status"] = "ACTIVE"
            }
            if (normEmail.isNotBlank() && memberSnap.getString("normalizedEmail").orEmpty() != normEmail) {
                memberUpdates["email"] = cleanEmail
                memberUpdates["normalizedEmail"] = normEmail
            }
            if (normUsername.isNotBlank() && memberSnap.getString("username").orEmpty() != normUsername) {
                memberUpdates["username"] = normUsername
            }
            if (memberSnap.getBoolean("loginEnabled") != true) {
                memberUpdates["loginEnabled"] = true
            }
            if (memberSnap.getBoolean("accountLinked") != true) {
                memberUpdates["accountLinked"] = true
            }
            if (memberUpdates.isNotEmpty()) {
                memberUpdates["updatedAt"] = FieldValue.serverTimestamp()
                memberRef.update(memberUpdates).await()
            }
        }

        val settingsRef = db.collection("society_settings").document("general")
        val settingsSnap = getDocumentCacheFirst(settingsRef)
        if (!settingsSnap.exists()) {
            settingsRef.set(
                mapOf(
                    "societyNameBn" to "বন্ধু মহল আস্থা সমিতি",
                    "societyNameEn" to "Bondhu Mohol Astha Somiti",
                    "logoUri" to "",
                    "contactPhone" to "+880 1700-000000",
                    "contactEmail" to "contact@asthasomiti.org",
                    "address" to "ঢাকা, বাংলাদেশ",
                    "currencyCode" to "BDT",
                    "currencySymbol" to "৳",
                    "defaultInterestRate" to 5.0,
                    "monthlySavingsTarget" to 1000.0,
                    "allowMemberLoanRequests" to true,
                    "allowMemberWithdrawals" to true,
                    "memberHomepageEnabled" to false,
                    "mediaCommentsEnabled" to true,
                    "updatedBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        bootstrappedAdminUids.add(uid)
    }

    // -------------------------------------------------------------------------
    // Real-Time Streams (Self-Healing, Strictly Role-Scoped to firestore.rules)
    // -------------------------------------------------------------------------

    suspend fun ensureNetworkEnabled() {
        runCatching { db.enableNetwork().await() }
    }

    internal fun <T> Flow<T>.resilientStream(op: OperationType, path: String): Flow<T> {
        return this.retryWhen { cause, attempt ->
            val firestoreError = generateSequence(cause) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && cause is CancellationException) {
                return@retryWhen false
            }
            if (auth.currentUser == null) {
                return@retryWhen false
            }
            if (isQuotaExceededError(cause)) {
                // Never hammer an exhausted daily Firestore quota with tight 15s retries across 30+ listeners
                logStreamError(cause, op, path)
                return@retryWhen false
            }
            val isPermissionDenied = firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            if (isPermissionDenied) {
                if (attempt >= 1L) {
                    logStreamError(cause, op, path)
                    return@retryWhen false
                }
                runCatching { auth.currentUser?.getIdToken(true)?.await() }
                delay(1500L)
                return@retryWhen true
            }
            if (attempt >= 6L) {
                logStreamError(cause, op, path)
                return@retryWhen false
            }
            // Auto-recover from transient network drops with bounded exponential backoff
            val shift = attempt.toInt().coerceAtMost(4)
            val backoffMs = (2000L * (1L shl shift)).coerceAtMost(30_000L)
            delay(backoffMs)
            true
        }.catch { error ->
            logStreamError(error, op, path)
            throw error
        }
    }

    fun observeSocietySettings(): Flow<SocietySettings> {
        val path = "society_settings/general"
        return db.collection("society_settings").document("general")
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(SocietySettings::class.java, estimate) ?: SocietySettings()
                } else {
                    SocietySettings()
                }
            }
            .resilientStream(OperationType.GET, path)
    }

    fun observeOwnMemberProfile(uid: String): Flow<Member?> {
        val path = "members"
        return db.collection("members")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Member::class.java, estimate)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    .firstOrNull()
            }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeAllMembers(): Flow<List<Member>> {
        val path = "members"
        return db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(Member::class.java, estimate)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeAdmins(): Flow<List<AdminRecord>> {
        val path = "admins"
        return db.collection(path)
            .snapshots()
            .map { snap -> snap.toObjects(AdminRecord::class.java, estimate) }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeMemberApplications(): Flow<List<MemberApplication>> {
        val path = "member_applications"
        return db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(MemberApplication::class.java, estimate)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeOwnMemberApplications(uid: String, email: String): Flow<MemberApplication?> {
        val path = "member_applications"
        val cleanUid = uid.trim()
        val normEmail = GoogleMemberMatcher.normalizeEmail(email)
        val byUidFlow = db.collection(path)
            .whereEqualTo("applicantUid", cleanUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(MemberApplication::class.java, estimate)
            }
            .catch { emit(emptyList()) }

        return if (normEmail.isBlank()) {
            byUidFlow.map { list ->
                list.sortedWith(
                    compareByDescending<MemberApplication> { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                        .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                ).firstOrNull()
            }
        } else {
            val byEmailFlow = db.collection(path)
                .whereEqualTo("normalizedEmail", normEmail)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MemberApplication::class.java, estimate)
                }
                .catch { emit(emptyList()) }

            combine(byUidFlow, byEmailFlow) { byUid, byEmail ->
                (byUid + byEmail)
                    .distinctBy { it.id.ifBlank { it.applicationCode } }
                    .sortedWith(
                        compareByDescending<MemberApplication> { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                            .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                    )
                    .firstOrNull()
            }
        }
    }

    fun observePasswordResetRequests(): Flow<List<PasswordResetRequest>> {
        val path = "password_reset_requests"
        return db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(PasswordResetRequest::class.java, estimate)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeSavingsTransactions(isAdmin: Boolean, uid: String): Flow<List<SavingsTransaction>> {
        val path = "savings_transactions"
        val query = if (isAdmin) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("memberUserId", uid)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(SavingsTransaction::class.java, estimate)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeLoans(isAdmin: Boolean, uid: String): Flow<List<LoanRecord>> {
        val path = "loans"
        val query = if (isAdmin) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("memberUserId", uid)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(LoanRecord::class.java, estimate)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeLoanRepayments(isAdmin: Boolean, uid: String): Flow<List<LoanRepayment>> {
        val path = "loan_repayments"
        val query = if (isAdmin) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("memberUserId", uid)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(LoanRepayment::class.java, estimate)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeExpenses(): Flow<List<Expense>> {
        val path = "expenses"
        return db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(Expense::class.java, estimate)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeMemberRequests(isAdmin: Boolean, uid: String): Flow<List<MemberRequest>> {
        val path = "member_requests"
        val query = if (isAdmin) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("memberUserId", uid)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(MemberRequest::class.java, estimate)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeNotifications(isAdmin: Boolean, uid: String): Flow<List<NotificationItem>> {
        val path = "notifications"
        if (isAdmin) {
            return db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(NotificationItem::class.java, estimate)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .resilientStream(OperationType.LIST, path)
        }
        // Independent resilient sub-streams with onStart so neither branch can block or kill the other
        val personalFlow = db.collection(path)
            .whereEqualTo("targetUserId", uid)
            .snapshots()
            .map { it.toObjects(NotificationItem::class.java, estimate) }
            .resilientStream(OperationType.LIST, path)
            .onStart { emit(emptyList()) }
        val broadcastFlow = db.collection(path)
            .whereEqualTo("targetUserId", "ALL")
            .snapshots()
            .map { it.toObjects(NotificationItem::class.java, estimate) }
            .resilientStream(OperationType.LIST, path)
            .onStart { emit(emptyList()) }

        return combine(personalFlow, broadcastFlow) { personal, broadcast ->
            (personal + broadcast)
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }.catch { error ->
            logStreamError(error, OperationType.LIST, path)
            throw error
        }
    }

    fun observeUpdates(isAdmin: Boolean): Flow<List<SocietyUpdate>> {
        val path = "updates"
        val query = if (isAdmin) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("published", true)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(SocietyUpdate::class.java, estimate)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeActivityLogs(): Flow<List<ActivityLog>> {
        val path = "activity_logs"
        return db.collection(path)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(150)
            .snapshots()
            .map { snap ->
                snap.toObjects(ActivityLog::class.java, estimate)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeFdrAccounts(isAdmin: Boolean, uid: String): Flow<List<FdrAccount>> {
        val path = "fdr_accounts"
        val query = if (isAdmin) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("memberUserId", uid)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(FdrAccount::class.java, estimate)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeSmsLogs(): Flow<List<SmsLogRecord>> {
        val path = "sms_logs"
        return db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(SmsLogRecord::class.java, estimate)
                    .map { it.copy(isSyncedToCloud = true) }
                    .sortedByDescending { it.effectiveSortMillis() }
            }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeSocietyMessages(): Flow<List<SocietyMessage>> {
        val path = "messages"
        return db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(SocietyMessage::class.java, estimate)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeUserInboxNotifications(isAdmin: Boolean, uid: String): Flow<List<UserInboxNotification>> {
        val path = "user_notifications"
        val query = if (isAdmin) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("recipientUserId", uid)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(UserInboxNotification::class.java, estimate)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeDeviceTokens(isAdmin: Boolean, uid: String): Flow<List<DeviceTokenRecord>> {
        val path = "device_tokens"
        val query = if (isAdmin) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("userId", uid)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(DeviceTokenRecord::class.java, estimate)
                    .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }

    fun observeMessageDeliveryStatuses(isAdmin: Boolean, uid: String): Flow<List<MessageDeliveryStatus>> {
        val path = "message_delivery_status"
        val query = if (isAdmin) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("recipientUserId", uid)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(MessageDeliveryStatus::class.java, estimate)
                    .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }

    /**
     * Explicit server-forced full data synchronization (Source.SERVER) for Manual Refresh & Reconnect.
     * Bypasses stale local cache so newly added, edited, and deleted records reflect immediately
     * without clearing offline disk cache when offline or logging out the user.
     */
    suspend fun fetchFreshServerData(
        isAdmin: Boolean,
        uid: String,
        includeSecondary: Boolean = false
    ): Result<SyncedSocietySnapshot> {
        return try {
            requireUserId()
            ensureNetworkEnabled()
            val server = Source.SERVER
            val secondarySource = if (includeSecondary) Source.SERVER else Source.CACHE

            coroutineScope {
                val settingsSnap = db.collection("society_settings").document("general").get(server).await()
                val resolvedSettings = if (settingsSnap.exists()) {
                    settingsSnap.toObject(SocietySettings::class.java, estimate) ?: SocietySettings()
                } else {
                    SocietySettings()
                }
                val ownMemberSnap = db.collection("members")
                    .whereEqualTo("userId", uid)
                    .limit(1)
                    .get(server)
                    .await()
                val resolvedOwnMember = ownMemberSnap.documents.firstOrNull()
                    ?.toObject(Member::class.java, estimate)

                // If non-admin and Member Homepage is globally disabled, do not issue gated member reads
                if (!isAdmin && !resolvedSettings.memberHomepageEnabled) {
                    return@coroutineScope Result.success(
                        SyncedSocietySnapshot(
                            settings = resolvedSettings,
                            currentMember = resolvedOwnMember,
                            savings = emptyList(),
                            loans = emptyList(),
                            repayments = emptyList(),
                            requests = emptyList(),
                            notifications = emptyList(),
                            updates = emptyList(),
                            fdrAccounts = emptyList(),
                            mediaPosts = emptyList(),
                            mediaComments = emptyList(),
                            inboxNotifications = emptyList(),
                            deviceTokens = emptyList(),
                            deliveryStatuses = emptyList()
                        )
                    )
                }

                val settingsDeferred = async { resolvedSettings }
                val ownMemberDeferred = async { resolvedOwnMember }
                val allMembersDeferred = if (isAdmin) async {
                    db.collection("members").get(server).await()
                        .toObjects(Member::class.java, estimate)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                } else null
                val adminsDeferred = if (isAdmin) async {
                    runCatching {
                        db.collection("admins").get(secondarySource).await()
                            .toObjects(AdminRecord::class.java, estimate)
                    }.getOrNull()
                } else null
                val applicationsDeferred = if (isAdmin) async {
                    runCatching {
                        db.collection("member_applications").get(server).await()
                            .toObjects(MemberApplication::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                } else null
                val resetRequestsDeferred = if (isAdmin) async {
                    runCatching {
                        db.collection("password_reset_requests").get(secondarySource).await()
                            .toObjects(PasswordResetRequest::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                } else null
                val savingsDeferred = async {
                    val q = if (isAdmin) db.collection("savings_transactions")
                    else db.collection("savings_transactions").whereEqualTo("memberUserId", uid)
                    q.get(server).await()
                        .toObjects(SavingsTransaction::class.java, estimate)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                val loansDeferred = async {
                    val q = if (isAdmin) db.collection("loans")
                    else db.collection("loans").whereEqualTo("memberUserId", uid)
                    q.get(server).await()
                        .toObjects(LoanRecord::class.java, estimate)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                val repaymentsDeferred = async {
                    val q = if (isAdmin) db.collection("loan_repayments")
                    else db.collection("loan_repayments").whereEqualTo("memberUserId", uid)
                    q.get(server).await()
                        .toObjects(LoanRepayment::class.java, estimate)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                val expensesDeferred = if (isAdmin) async {
                    db.collection("expenses").get(server).await()
                        .toObjects(Expense::class.java, estimate)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                } else null
                val requestsDeferred = async {
                    val q = if (isAdmin) db.collection("member_requests")
                    else db.collection("member_requests").whereEqualTo("memberUserId", uid)
                    q.get(server).await()
                        .toObjects(MemberRequest::class.java, estimate)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                val notificationsDeferred = async {
                    if (isAdmin) {
                        db.collection("notifications").get(server).await()
                            .toObjects(NotificationItem::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    } else {
                        val personal = db.collection("notifications")
                            .whereEqualTo("targetUserId", uid).get(server).await()
                            .toObjects(NotificationItem::class.java, estimate)
                        val broadcast = db.collection("notifications")
                            .whereEqualTo("targetUserId", "ALL").get(server).await()
                            .toObjects(NotificationItem::class.java, estimate)
                        (personal + broadcast)
                            .distinctBy { it.id }
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }
                }
                val updatesDeferred = async {
                    val q = if (isAdmin) db.collection("updates")
                    else db.collection("updates").whereEqualTo("published", true)
                    q.get(server).await()
                        .toObjects(SocietyUpdate::class.java, estimate)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                val activityLogsDeferred = if (isAdmin) async {
                    runCatching {
                        db.collection("activity_logs")
                            .orderBy("createdAt", Query.Direction.DESCENDING)
                            .limit(150)
                            .get(secondarySource)
                            .await()
                            .toObjects(ActivityLog::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrNull()
                } else null
                val fdrDeferred = async {
                    val q = if (isAdmin) db.collection("fdr_accounts")
                    else db.collection("fdr_accounts").whereEqualTo("memberUserId", uid)
                    q.get(server).await()
                        .toObjects(FdrAccount::class.java, estimate)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                val mediaDeferred = async {
                    if (isAdmin) {
                        db.collection("media_gallery").get(server).await()
                            .toObjects(MediaGalleryPost::class.java, estimate)
                            .sortedWith(
                                compareByDescending<MediaGalleryPost> { it.pinned }
                                    .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                            )
                    } else {
                        val pub = db.collection("media_gallery")
                            .whereArrayContains("publishedAudienceKeys", "ALL").get(server).await()
                            .toObjects(MediaGalleryPost::class.java, estimate)
                        val targeted = db.collection("media_gallery")
                            .whereArrayContains("publishedAudienceKeys", uid).get(server).await()
                            .toObjects(MediaGalleryPost::class.java, estimate)
                        (pub + targeted)
                            .distinctBy { it.id }
                            .filter { it.published }
                            .sortedWith(
                                compareByDescending<MediaGalleryPost> { it.pinned }
                                    .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                            )
                    }
                }
                val smsDeferred = if (isAdmin) async {
                    runCatching {
                        db.collection("sms_logs").get(secondarySource).await()
                            .toObjects(SmsLogRecord::class.java, estimate)
                            .map { it.copy(isSyncedToCloud = true) }
                            .sortedByDescending { it.effectiveSortMillis() }
                    }.getOrNull()
                } else null
                val societyMsgDeferred = if (isAdmin) async {
                    runCatching {
                        db.collection("messages").get(secondarySource).await()
                            .toObjects(SocietyMessage::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrNull()
                } else null
                val inboxDeferred = async {
                    runCatching {
                        val q = if (isAdmin) db.collection("user_notifications")
                        else db.collection("user_notifications").whereEqualTo("recipientUserId", uid)
                        val src = if (isAdmin) secondarySource else server
                        q.get(src).await()
                            .toObjects(UserInboxNotification::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                }
                val tokensDeferred = async {
                    runCatching {
                        val q = if (isAdmin) db.collection("device_tokens")
                        else db.collection("device_tokens").whereEqualTo("userId", uid)
                        q.get(secondarySource).await()
                            .toObjects(DeviceTokenRecord::class.java, estimate)
                            .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                }
                val deliveriesDeferred = async {
                    runCatching {
                        val q = if (isAdmin) db.collection("message_delivery_status")
                        else db.collection("message_delivery_status").whereEqualTo("recipientUserId", uid)
                        q.get(secondarySource).await()
                            .toObjects(MessageDeliveryStatus::class.java, estimate)
                            .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                }
                val commentsDeferred = async {
                    runCatching {
                        db.collection("media_comments").get(secondarySource).await()
                            .toObjects(MediaComment::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                }

                val areasDeferred = async {
                    runCatching {
                        db.collection("areas").get(secondarySource).await()
                            .toObjects(AreaRecord::class.java, estimate)
                    }.getOrDefault(emptyList())
                }
                val committeeDeferred = async {
                    runCatching {
                        db.collection("committee_members").get(secondarySource).await()
                            .toObjects(CommitteeMemberRecord::class.java, estimate)
                    }.getOrDefault(emptyList())
                }
                val productsDeferred = async {
                    runCatching {
                        db.collection("society_products").get(secondarySource).await()
                            .toObjects(SocietyProductRecord::class.java, estimate)
                    }.getOrDefault(emptyList())
                }
                val welfareDeferred = if (isAdmin) async {
                    runCatching {
                        db.collection("welfare_fund").get(secondarySource).await()
                            .toObjects(WelfareTransaction::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                } else null
                val bankAccDeferred = if (isAdmin) async {
                    runCatching {
                        db.collection("bank_accounts").get(secondarySource).await()
                            .toObjects(BankAccountRecord::class.java, estimate)
                    }.getOrDefault(emptyList())
                } else null
                val bankTxDeferred = if (isAdmin) async {
                    runCatching {
                        db.collection("bank_transactions").get(secondarySource).await()
                            .toObjects(BankTransactionRecord::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                } else null
                val salariesDeferred = if (isAdmin) async {
                    runCatching {
                        db.collection("staff_salaries").get(secondarySource).await()
                            .toObjects(StaffSalaryRecord::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                } else null
                val adjustmentsDeferred = async {
                    runCatching {
                        val q = if (isAdmin) db.collection("financial_adjustments")
                        else db.collection("financial_adjustments").whereEqualTo("memberUserId", uid)
                        q.get(secondarySource).await()
                            .toObjects(FinancialAdjustmentRecord::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                }
                val paymentsDeferred = async {
                    runCatching {
                        val q = if (isAdmin) db.collection("payment_transactions")
                        else db.collection("payment_transactions").whereEqualTo("memberUserId", uid)
                        q.get(server).await()
                            .toObjects(PaymentTransactionRecord::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                }
                val receiptsDeferred = async {
                    runCatching {
                        val q = if (isAdmin) db.collection("e_receipts")
                        else db.collection("e_receipts").whereEqualTo("memberUserId", uid)
                        q.get(secondarySource).await()
                            .toObjects(EReceiptRecord::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                }
                val nomineesDeferred = async {
                    runCatching {
                        val q = if (isAdmin) db.collection("nominees")
                        else db.collection("nominees").whereEqualTo("memberUserId", uid)
                        q.get(secondarySource).await()
                            .toObjects(NomineeRecord::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                }
                val adminNotifsDeferred = if (isAdmin) async {
                    runCatching {
                        db.collection("admin_notifications").get(server).await()
                            .toObjects(AdminNotificationRecord::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                } else null
                val finePaymentsDeferred = async {
                    runCatching {
                        val q = if (isAdmin) db.collection("fine_payments")
                        else db.collection("fine_payments").whereEqualTo("memberUserId", uid)
                        q.get(secondarySource).await()
                            .toObjects(FinePaymentRecord::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                }
                val ledgerEntriesDeferred = async {
                    runCatching {
                        val q = if (isAdmin) db.collection("member_ledger_entries")
                        else db.collection("member_ledger_entries").whereEqualTo("memberUserId", uid)
                        q.get(secondarySource).await()
                            .toObjects(MemberLedgerEntry::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                }
                val savingsPlansDeferred = async {
                    runCatching {
                        if (isAdmin) {
                            db.collection("savings_profit_plans")
                                .get(secondarySource)
                                .await()
                                .toObjects(SavingsProfitPlan::class.java, estimate)
                                .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                        } else {
                            val pub = db.collection("savings_profit_plans")
                                .whereArrayContains("publishedAudienceKeys", "ALL")
                                .get(secondarySource)
                                .await()
                                .toObjects(SavingsProfitPlan::class.java, estimate)
                            val targeted = db.collection("savings_profit_plans")
                                .whereArrayContains("publishedAudienceKeys", uid)
                                .get(secondarySource)
                                .await()
                                .toObjects(SavingsProfitPlan::class.java, estimate)
                            (pub + targeted)
                                .distinctBy { it.id }
                                .filter { it.published }
                                .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                        }
                    }.getOrDefault(emptyList())
                }
                val fdrOffersDeferred = async {
                    runCatching {
                        if (isAdmin) {
                            db.collection("fdr_offers")
                                .get(secondarySource)
                                .await()
                                .toObjects(FdrOffer::class.java, estimate)
                                .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                        } else {
                            val pub = db.collection("fdr_offers")
                                .whereArrayContains("publishedAudienceKeys", "ALL")
                                .get(secondarySource)
                                .await()
                                .toObjects(FdrOffer::class.java, estimate)
                            val targeted = db.collection("fdr_offers")
                                .whereArrayContains("publishedAudienceKeys", uid)
                                .get(secondarySource)
                                .await()
                                .toObjects(FdrOffer::class.java, estimate)
                            (pub + targeted)
                                .distinctBy { it.id }
                                .filter { it.published && it.status == "PUBLISHED" }
                                .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                        }
                    }.getOrDefault(emptyList())
                }
                val fdrInterestsDeferred = async {
                    runCatching {
                        val q = if (isAdmin) db.collection("fdr_offer_interests")
                        else db.collection("fdr_offer_interests").whereEqualTo("memberUserId", uid)
                        q.get(secondarySource).await()
                            .toObjects(FdrOfferInterest::class.java, estimate)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }.getOrDefault(emptyList())
                }

                Result.success(
                    SyncedSocietySnapshot(
                        settings = settingsDeferred.await(),
                        currentMember = ownMemberDeferred.await(),
                        members = allMembersDeferred?.await(),
                        admins = adminsDeferred?.await(),
                        memberApplications = applicationsDeferred?.await(),
                        passwordResetRequests = resetRequestsDeferred?.await(),
                        savings = savingsDeferred.await(),
                        loans = loansDeferred.await(),
                        repayments = repaymentsDeferred.await(),
                        expenses = expensesDeferred?.await(),
                        requests = requestsDeferred.await(),
                        notifications = notificationsDeferred.await(),
                        updates = updatesDeferred.await(),
                        activityLogs = activityLogsDeferred?.await(),
                        fdrAccounts = fdrDeferred.await(),
                        mediaPosts = mediaDeferred.await(),
                        mediaComments = commentsDeferred.await(),
                        smsLogs = smsDeferred?.await(),
                        societyMessages = societyMsgDeferred?.await(),
                        inboxNotifications = inboxDeferred.await(),
                        deviceTokens = tokensDeferred.await(),
                        deliveryStatuses = deliveriesDeferred.await(),
                        areas = areasDeferred.await(),
                        committeeMembers = committeeDeferred.await(),
                        products = productsDeferred.await(),
                        welfareTransactions = welfareDeferred?.await().orEmpty(),
                        bankAccounts = bankAccDeferred?.await().orEmpty(),
                        bankTransactions = bankTxDeferred?.await().orEmpty(),
                        staffSalaries = salariesDeferred?.await().orEmpty(),
                        financialAdjustments = adjustmentsDeferred.await(),
                        payments = paymentsDeferred.await(),
                        eReceipts = receiptsDeferred.await(),
                        nominees = nomineesDeferred.await(),
                        adminNotifications = adminNotifsDeferred?.await().orEmpty(),
                        finePayments = finePaymentsDeferred.await(),
                        memberLedgerEntries = ledgerEntriesDeferred.await(),
                        savingsProfitPlans = savingsPlansDeferred.await(),
                        fdrOffers = fdrOffersDeferred.await(),
                        fdrOfferInterests = fdrInterestsDeferred.await()
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "server_refresh")
            Result.failure(e)
        }
    }

    private fun logStreamError(error: Throwable, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val toLog = firestoreError ?: (error as? Exception) ?: return
        if (auth.currentUser != null) {
            handleFirestoreError(toLog, op, path)
        }
    }

    // -------------------------------------------------------------------------
    // Member Profile Management, Verified Claiming & Registration
    // -------------------------------------------------------------------------

    private suspend fun getQueryServerOrCache(query: Query): QuerySnapshot {
        return try {
            query.get(Source.SERVER).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                e.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION
            ) {
                throw e
            }
            query.get().await()
        }
    }

    private suspend fun hasDuplicateMemberEmail(normEmail: String, excludeMemberId: String): Boolean {
        if (normEmail.isBlank()) return false
        val normalizedMatches = db.collection("members")
            .whereEqualTo("normalizedEmail", normEmail)
            .limit(10)
            .get()
            .await()
        if (normalizedMatches.documents.any { it.id != excludeMemberId }) {
            return true
        }
        val rawMatches = db.collection("members")
            .whereEqualTo("email", normEmail)
            .limit(10)
            .get()
            .await()
        return rawMatches.documents.any { it.id != excludeMemberId }
    }

    /**
     * Automatically matches and claims an existing member profile whose saved `normalizedEmail`
     * (or legacy `email`) matches the signed-in Google user's verified email address.
     * Never creates duplicate member records or overwrites balances/codes.
     */
    suspend fun findAndClaimPreCreatedMemberByEmail(
        uid: String,
        email: String,
        isEmailVerified: Boolean = true
    ): GoogleMemberClaimResult {
        val rawEmail = email.trim().take(120)
        val normEmail = GoogleMemberMatcher.normalizeEmail(rawEmail)
        if (uid.isBlank() || normEmail.isBlank()) return GoogleMemberClaimResult.NotFound
        if (!isEmailVerified) return GoogleMemberClaimResult.EmailNotVerified

        val backendClient = com.example.payment.PaymentApiClient()
        if (backendClient.isConfigured()) {
            val apiRes = backendClient.verifyGoogleMemberLogin(auth)
            if (apiRes.isSuccess) {
                val payload = apiRes.getOrNull()
                if (payload != null && payload.matched && payload.memberId.isNotBlank()) {
                    val docSnap = runCatching {
                        db.collection("members").document(payload.memberId).get(Source.SERVER).await()
                    }.recoverCatching {
                        db.collection("members").document(payload.memberId).get().await()
                    }.getOrNull()
                    if (docSnap != null && docSnap.exists()) {
                        val loaded = docSnap.toObject(Member::class.java, estimate)
                        if (loaded != null) return GoogleMemberClaimResult.Matched(loaded)
                    }
                }
            } else {
                val err = apiRes.exceptionOrNull() as? com.example.payment.PaymentApiException
                if (err != null) {
                    when (err.code) {
                        "email_not_verified" -> return GoogleMemberClaimResult.EmailNotVerified
                        "login_disabled" -> return GoogleMemberClaimResult.LoginDisabled
                        "duplicate_member_email" -> return GoogleMemberClaimResult.DuplicateConflict
                        "already_linked_other_account" -> return GoogleMemberClaimResult.AlreadyLinkedToOtherAccount()
                        "member_not_found" -> return GoogleMemberClaimResult.NotFound
                    }
                    when (err.statusCode) {
                        403 -> return GoogleMemberClaimResult.LoginDisabled
                        404 -> return GoogleMemberClaimResult.NotFound
                        409 -> return GoogleMemberClaimResult.DuplicateConflict
                    }
                }
            }
        }

        return try {
            ensureNetworkEnabled()
            var tokenRefreshed = false
            suspend fun runQueryWithTokenRetry(query: Query): Result<QuerySnapshot> {
                return try {
                    Result.success(getQueryServerOrCache(query))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED && !tokenRefreshed) {
                        tokenRefreshed = true
                        runCatching { auth.currentUser?.getIdToken(true)?.await() }
                        try {
                            Result.success(getQueryServerOrCache(query))
                        } catch (retryErr: CancellationException) {
                            throw retryErr
                        } catch (retryErr: Exception) {
                            Result.failure(retryErr)
                        }
                    } else {
                        Result.failure(e)
                    }
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }

            val queryList = buildList {
                add(db.collection("members").whereEqualTo("normalizedEmail", normEmail).limit(10))
                add(db.collection("members").whereEqualTo("userId", uid).limit(5))
                add(db.collection("members").whereEqualTo("email", normEmail).limit(10))
                if (rawEmail.isNotBlank() && rawEmail != normEmail) {
                    add(db.collection("members").whereEqualTo("email", rawEmail).limit(10))
                }
            }

            val mergedDocs = LinkedHashMap<String, DocumentSnapshot>()
            var anyQuerySucceeded = false
            var firstPermissionError: Exception? = null
            var firstOtherError: Exception? = null

            for (q in queryList) {
                val res = runQueryWithTokenRetry(q)
                res.fold(
                    onSuccess = { snap ->
                        anyQuerySucceeded = true
                        snap.documents.forEach { mergedDocs.putIfAbsent(it.id, it) }
                    },
                    onFailure = { err ->
                        val ex = err as? Exception ?: Exception(err)
                        val classified = classifyFirestoreError(ex, "Google ইমেইল যাচাই করা যায়নি।")
                        if (classified.kind == ClassifiedErrorKind.PERMISSION) {
                            if (firstPermissionError == null) firstPermissionError = ex
                        } else if (firstOtherError == null) {
                            firstOtherError = ex
                        }
                    }
                )
            }

            if (mergedDocs.isEmpty() && !anyQuerySucceeded) {
                val primaryErr = firstPermissionError ?: firstOtherError
                if (primaryErr != null) throw primaryErr
            }

            val candidates = mergedDocs.values.mapNotNull { snap ->
                snap.toObject(Member::class.java, estimate)?.let { m ->
                    if (m.id.isBlank()) m.copy(id = snap.id) else m
                }
            }

            when (val eval = GoogleMemberMatcher.evaluateCandidates(uid, normEmail, candidates)) {
                is GoogleMemberClaimResult.Matched -> {
                    val member = eval.member
                    val docId = member.id
                    val candidateDoc = mergedDocs[docId]
                    val alreadyLinkedToSameUid = member.userId.trim() == uid
                    val needsClaimUpdate = !alreadyLinkedToSameUid ||
                        !member.accountLinked ||
                        GoogleMemberMatcher.normalizeEmail(member.normalizedEmail) != normEmail

                    if (needsClaimUpdate && candidateDoc != null) {
                        val updatePayload = mapOf(
                            "userId" to uid,
                            "accountLinked" to true,
                            "email" to member.email.trim().ifBlank { rawEmail }.take(120),
                            "normalizedEmail" to normEmail,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        val updateOutcome = try {
                            candidateDoc.reference.update(updatePayload).await()
                            Result.success(Unit)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: FirebaseFirestoreException) {
                            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED && !tokenRefreshed) {
                                tokenRefreshed = true
                                runCatching { auth.currentUser?.getIdToken(true)?.await() }
                                runCatching { candidateDoc.reference.update(updatePayload).await() }
                            } else {
                                Result.failure(e)
                            }
                        } catch (e: Exception) {
                            Result.failure(e)
                        }

                        if (updateOutcome.isFailure) {
                            if (alreadyLinkedToSameUid) {
                                return GoogleMemberClaimResult.Matched(
                                    member.copy(
                                        userId = uid,
                                        accountLinked = true,
                                        normalizedEmail = normEmail
                                    )
                                )
                            }
                            throw updateOutcome.exceptionOrNull()!!
                        }

                        val updatedSnap = runCatching {
                            candidateDoc.reference.get(Source.SERVER).await()
                        }.getOrElse {
                            runCatching { candidateDoc.reference.get().await() }.getOrNull()
                        }
                        val claimedMember = updatedSnap?.toObject(Member::class.java, estimate) ?: member.copy(
                            userId = uid,
                            accountLinked = true,
                            normalizedEmail = normEmail
                        )
                        GoogleMemberClaimResult.Matched(claimedMember)
                    } else {
                        GoogleMemberClaimResult.Matched(member)
                    }
                }
                else -> eval
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "members")
            val classified = classifyFirestoreError(e, "Google ইমেইল যাচাই করা যায়নি।")
            if (classified.kind == ClassifiedErrorKind.PERMISSION) {
                GoogleMemberClaimResult.PermissionError(classified.userMessageBn)
            } else {
                GoogleMemberClaimResult.NetworkError(classified.userMessageBn)
            }
        }
    }

    /**
     * Repairs `memberUserId` using already-loaded in-memory lists from active streams
     * so normal Admin startups execute ZERO full-collection backfill reads.
     */
    suspend fun repairMismatchedChildMemberUserIdsFromMemory(
        members: List<Member>,
        savings: List<SavingsTransaction>,
        loans: List<LoanRecord>,
        repayments: List<LoanRepayment>,
        requests: List<MemberRequest>
    ): Int {
        val linkedByMemberId = members
            .asSequence()
            .filter { !it.role.equals("SUPER_ADMIN", ignoreCase = true) && it.id.isNotBlank() && it.userId.isNotBlank() }
            .associate { it.id to it.userId.trim() }
        if (linkedByMemberId.isEmpty()) return 0

        var updatedCount = 0
        for (tx in savings) {
            val targetUid = linkedByMemberId[tx.memberId] ?: continue
            if (tx.id.isNotBlank() && tx.memberUserId.trim() != targetUid) {
                val ok = runCatching {
                    db.collection("savings_transactions").document(tx.id).update(
                        mapOf("memberUserId" to targetUid, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }.isSuccess
                if (ok) updatedCount++
            }
        }
        for (loan in loans) {
            val targetUid = linkedByMemberId[loan.memberId] ?: continue
            if (loan.id.isNotBlank() && loan.memberUserId.trim() != targetUid) {
                val ok = runCatching {
                    db.collection("loans").document(loan.id).update(
                        mapOf("memberUserId" to targetUid, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }.isSuccess
                if (ok) updatedCount++
            }
        }
        for (req in requests) {
            val targetUid = linkedByMemberId[req.memberId] ?: continue
            if (req.id.isNotBlank() && req.memberUserId.trim() != targetUid) {
                val ok = runCatching {
                    db.collection("member_requests").document(req.id).update(
                        mapOf("memberUserId" to targetUid, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }.isSuccess
                if (ok) updatedCount++
            }
        }
        // loan_repayments rules prohibit `updatedAt` field; update `memberUserId` only.
        for (rep in repayments) {
            val targetUid = linkedByMemberId[rep.memberId] ?: continue
            if (rep.id.isNotBlank() && rep.memberUserId.trim() != targetUid) {
                val ok = runCatching {
                    db.collection("loan_repayments").document(rep.id).update("memberUserId", targetUid).await()
                }.isSuccess
                if (ok) updatedCount++
            }
        }
        return updatedCount
    }

    /**
     * Backfills `memberUserId` only on unlinked historical documents (`memberUserId == ""`)
     * with bounded `.limit(50)` queries instead of full-collection scans.
     */
    suspend fun backfillChildMemberUserIds(members: List<Member>): Int {
        val linkedByMemberId = members
            .asSequence()
            .filter { !it.role.equals("SUPER_ADMIN", ignoreCase = true) && it.id.isNotBlank() && it.userId.isNotBlank() }
            .associate { it.id to it.userId.trim() }
        if (linkedByMemberId.isEmpty()) return 0

        var updatedCount = 0
        val collectionsWithUpdatedAt = listOf("savings_transactions", "loans", "member_requests", "direct_threads", "direct_messages")
        for (col in collectionsWithUpdatedAt) {
            val snap = runCatching {
                db.collection(col)
                    .whereEqualTo("memberUserId", "")
                    .limit(50)
                    .get()
                    .await()
            }.getOrNull() ?: continue
            for (doc in snap.documents) {
                val targetUid = linkedByMemberId[doc.getString("memberId").orEmpty()] ?: continue
                val currentUid = doc.getString("memberUserId").orEmpty()
                if (currentUid != targetUid) {
                    val ok = runCatching {
                        doc.reference.update(
                            mapOf(
                                "memberUserId" to targetUid,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }.isSuccess
                    if (ok) updatedCount++
                }
            }
        }
        // loan_repayments rules prohibit `updatedAt` field; update `memberUserId` only.
        val repaySnap = runCatching {
            db.collection("loan_repayments")
                .whereEqualTo("memberUserId", "")
                .limit(50)
                .get()
                .await()
        }.getOrNull()
        if (repaySnap != null) {
            for (doc in repaySnap.documents) {
                val targetUid = linkedByMemberId[doc.getString("memberId").orEmpty()] ?: continue
                val currentUid = doc.getString("memberUserId").orEmpty()
                if (currentUid != targetUid) {
                    val ok = runCatching {
                        doc.reference.update("memberUserId", targetUid).await()
                    }.isSuccess
                    if (ok) updatedCount++
                }
            }
        }
        return updatedCount
    }

    suspend fun createMemberByAdmin(
        name: String,
        customMemberCode: String,
        email: String,
        phone: String,
        address: String,
        status: String,
        userId: String = "",
        preCreated: Boolean = true,
        accountLinked: Boolean = false,
        photoUrl: String? = null,
        username: String = "",
        nameEn: String = "",
        fatherName: String = "",
        motherName: String = "",
        dateOfBirth: String = "",
        gender: String = "",
        bloodGroup: String = "",
        occupation: String = "",
        nidNumber: String = "",
        presentAddress: String = "",
        permanentAddress: String = "",
        areaId: String = "",
        areaName: String = "",
        joiningDate: String = "",
        accountNumber: String = "",
        admissionFee: Double = 0.0,
        initialDeposit: Double = 0.0,
        notes: String = "",
        permissions: Map<String, Boolean> = emptyMap(),
        membershipValidityType: String = "",
        membershipDurationValue: Int = 0,
        membershipStartDate: String = "",
        membershipExpiryDate: String = "",
        docIdOverride: String? = null,
        clientMutationId: String = ""
    ): Result<Member> {
        val docId = docIdOverride?.trim()?.takeIf { it.isNotBlank() } ?: "MEM-${System.currentTimeMillis()}"
        val docPath = "members/$docId"
        return try {
            val adminUid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.length in 2..100 && !PhoneAndInputValidator.containsUnsafeMarkup(cleanName)) {
                "সদস্যের নাম কমপক্ষে ২ অক্ষরের হতে হবে।"
            }
            val normUsername = com.example.util.PhoneAuthValidator.normalizeUsername(username).take(32)
            val rawEmail = email.trim().take(120)
            val normalizedEmail = PhoneAndInputValidator.normalizeEmail(rawEmail)
            val cleanPhone = phone.trim().take(30)
            val normalizedPhone = PhoneAndInputValidator.normalizeBangladeshPhone(cleanPhone)
            val cleanAddress = address.trim().ifBlank { presentAddress.trim() }.take(250)
            val memberCode = customMemberCode.trim()
                .ifBlank { "BMAS-${(System.currentTimeMillis() % 100000).toString().padStart(4, '0')}" }
                .take(32)
            val today = joiningDate.trim().ifBlank { BengaliFormatters.todayIsoDate() }.take(20)
            val cleanPhotoUrl = photoUrl?.trim()?.takeIf { it.isNotBlank() }?.take(140000)
            val safeInitialDeposit = initialDeposit.coerceIn(0.0, 100_000_000.0)
            val safeAdmissionFee = admissionFee.coerceIn(0.0, 10_000_000.0)
            val cleanAccountNo = accountNumber.trim().take(40)

            val rawValidityType = membershipValidityType.trim().uppercase()
            val safeValidityType = if (rawValidityType in listOf("MONTHS", "YEARS", "CUSTOM_DATE", "NONE")) {
                rawValidityType
            } else {
                ""
            }
            val safeDurationValue = if (safeValidityType in listOf("MONTHS", "YEARS")) {
                membershipDurationValue.coerceIn(0, 1200)
            } else {
                0
            }
            val safeValidityStart = if (safeValidityType.isNotBlank() && safeValidityType != "NONE") {
                membershipStartDate.trim().ifBlank { today }.take(20)
            } else {
                ""
            }
            val safeValidityExpiry = when {
                safeValidityType == "" || safeValidityType == "NONE" -> ""
                membershipExpiryDate.trim().isNotBlank() -> membershipExpiryDate.trim().take(20)
                else -> com.example.util.MembershipValidityCalculator.calculateExpiryDate(
                    startDateIso = safeValidityStart,
                    validityType = safeValidityType,
                    durationValue = safeDurationValue
                )
            }
            if (safeValidityExpiry.isNotBlank()) {
                require(com.example.util.MembershipValidityCalculator.isValidIsoDate(safeValidityExpiry)) {
                    "সঠিক সদস্য মেয়াদ শেষ তারিখ (YYYY-MM-DD) দিন।"
                }
                if (com.example.util.MembershipValidityCalculator.isValidIsoDate(safeValidityStart)) {
                    require(safeValidityExpiry >= safeValidityStart) {
                        "মেয়াদ শেষ তারিখ যোগদানের তারিখের আগে হতে পারবে না।"
                    }
                }
            }
            val todaySys = BengaliFormatters.todayIsoDate()
            val baseStatus = if (status in listOf("ACTIVE", "PENDING", "INACTIVE", "EXPIRED")) status else "ACTIVE"
            val safeStatus = if (baseStatus == "ACTIVE" && safeValidityExpiry.isNotBlank() && todaySys > safeValidityExpiry) {
                "EXPIRED"
            } else {
                baseStatus
            }
            val initialHistory = if (safeValidityType.isNotBlank() && safeValidityType != "NONE" && safeValidityExpiry.isNotBlank()) {
                listOf(
                    com.example.util.MembershipValidityCalculator.buildHistoryEntry(
                        actionType = com.example.util.MembershipValidityCalculator.ACTION_INITIAL,
                        validityType = safeValidityType,
                        durationValue = safeDurationValue,
                        startDate = safeValidityStart,
                        previousExpiryDate = "",
                        newExpiryDate = safeValidityExpiry,
                        changedBy = adminUid,
                        changedByName = currentActorName(),
                        changedAt = todaySys,
                        notes = "নতুন সদস্য যোগ করার সময় নির্ধারিত মেয়াদ"
                    )
                )
            } else {
                emptyList()
            }

            val memberRef = db.collection("members").document(docId)
            if (docIdOverride != null) {
                val existingSnap = memberRef.get().await()
                if (existingSnap.exists()) {
                    val existing = existingSnap.toObject(Member::class.java)
                    if (existing != null) return Result.success(existing)
                }
            }

            if (hasDuplicateMemberEmail(normalizedEmail, docId)) {
                throw IllegalStateException("এই Google ইমেইলটি ($normalizedEmail) ইতিমধ্যেই অন্য একজন সদস্যের সাথে যুক্ত রয়েছে।")
            }

            val payload = mutableMapOf<String, Any?>(
                "userId" to userId.trim().take(128),
                "memberCode" to memberCode,
                "name" to cleanName,
                "username" to normUsername,
                "email" to rawEmail,
                "normalizedEmail" to normalizedEmail,
                "phone" to cleanPhone,
                "normalizedPhone" to normalizedPhone,
                "address" to cleanAddress,
                "role" to "MEMBER",
                "status" to safeStatus,
                "mustChangePassword" to false,
                "loginEnabled" to true,
                "preCreated" to preCreated,
                "accountLinked" to accountLinked,
                "commentsDisabled" to false,
                "joiningDate" to today,
                "totalSavings" to safeInitialDeposit,
                "totalLoanTaken" to 0.0,
                "totalLoanRepaid" to 0.0,
                "nameEn" to nameEn.trim().take(120),
                "fatherName" to fatherName.trim().take(100),
                "motherName" to motherName.trim().take(100),
                "dateOfBirth" to dateOfBirth.trim().take(24),
                "gender" to gender.trim().take(24),
                "bloodGroup" to bloodGroup.trim().take(16),
                "occupation" to occupation.trim().take(100),
                "nidNumber" to nidNumber.trim().take(40),
                "presentAddress" to presentAddress.trim().take(250),
                "permanentAddress" to permanentAddress.trim().take(250),
                "areaId" to areaId.trim().take(128),
                "areaName" to areaName.trim().take(100),
                "accountNumber" to cleanAccountNo,
                "admissionFee" to safeAdmissionFee,
                "initialDeposit" to safeInitialDeposit,
                "notes" to notes.trim().take(500),
                "permissions" to permissions,
                "membershipValidityType" to safeValidityType,
                "membershipDurationValue" to safeDurationValue,
                "membershipStartDate" to safeValidityStart,
                "membershipExpiryDate" to safeValidityExpiry,
                "membershipRenewedCount" to 0,
                "membershipLastRenewedAt" to "",
                "membershipHistory" to initialHistory.map { h ->
                    mapOf(
                        "actionType" to h.actionType,
                        "validityType" to h.validityType,
                        "durationValue" to h.durationValue,
                        "startDate" to h.startDate,
                        "previousExpiryDate" to h.previousExpiryDate,
                        "newExpiryDate" to h.newExpiryDate,
                        "changedBy" to h.changedBy,
                        "changedByName" to h.changedByName,
                        "changedAt" to h.changedAt,
                        "notes" to h.notes
                    )
                },
                "updatedBy" to adminUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (clientMutationId.isNotBlank()) {
                payload["clientMutationId"] = clientMutationId.take(128)
            }
            if (cleanPhotoUrl != null) {
                payload["photoUrl"] = cleanPhotoUrl
            }

            val batch = db.batch()
            batch.set(memberRef, payload)

            if (safeInitialDeposit > 0.0) {
                val savId = "${docId}_init"
                val txCode = "SAV-${memberCode.take(12)}".take(36)
                val savRef = db.collection("savings_transactions").document(savId)
                batch.set(
                    savRef,
                    mapOf(
                        "transactionCode" to txCode,
                        "memberId" to docId,
                        "memberUserId" to userId.trim().take(128),
                        "memberName" to cleanName.take(100),
                        "memberCode" to memberCode,
                        "type" to "DEPOSIT",
                        "amount" to safeInitialDeposit,
                        "paymentMethod" to "CASH",
                        "depositDate" to today,
                        "description" to "নতুন সদস্য প্রারম্ভিক জমা",
                        "recordedBy" to adminUid,
                        "recordedByName" to currentActorName().take(100),
                        "clientMutationId" to clientMutationId.ifBlank { docId }.take(128),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (safeAdmissionFee > 0.0) {
                val feeId = "${docId}_fee"
                val feeCode = "ADM-${memberCode.take(12)}".take(36)
                val feeRef = db.collection("expenses").document(feeId)
                batch.set(
                    feeRef,
                    mapOf(
                        "expenseCode" to feeCode,
                        "category" to "ADMISSION_FEE",
                        "entryType" to "INCOME",
                        "source" to "ভর্তি ফি - $cleanName".take(120),
                        "amount" to safeAdmissionFee,
                        "expenseDate" to today,
                        "description" to "নতুন সদস্য ভর্তি ফি ($cleanName - $memberCode)".take(300),
                        "recordedBy" to adminUid,
                        "recordedByName" to currentActorName().take(100),
                        "clientMutationId" to clientMutationId.ifBlank { docId }.take(128),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()

            writeActivityLog(
                action = "MEMBER_CREATED",
                entityType = "members",
                entityId = docId,
                details = "অ্যাডমিন নতুন সদস্য যোগ করেছেন: $cleanName ($memberCode)",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(
                Member(
                    id = docId,
                    userId = userId.trim().take(128),
                    memberCode = memberCode,
                    name = cleanName,
                    username = normUsername,
                    nameEn = nameEn.trim(),
                    email = rawEmail,
                    normalizedEmail = normalizedEmail,
                    phone = cleanPhone,
                    normalizedPhone = normalizedPhone,
                    address = cleanAddress,
                    presentAddress = presentAddress.trim(),
                    permanentAddress = permanentAddress.trim(),
                    fatherName = fatherName.trim(),
                    motherName = motherName.trim(),
                    dateOfBirth = dateOfBirth.trim(),
                    gender = gender.trim(),
                    bloodGroup = bloodGroup.trim(),
                    occupation = occupation.trim(),
                    nidNumber = nidNumber.trim(),
                    areaId = areaId.trim(),
                    areaName = areaName.trim(),
                    accountNumber = cleanAccountNo,
                    admissionFee = safeAdmissionFee,
                    initialDeposit = safeInitialDeposit,
                    notes = notes.trim(),
                    permissions = permissions,
                    role = "MEMBER",
                    status = safeStatus,
                    photoUrl = cleanPhotoUrl,
                    preCreated = preCreated,
                    accountLinked = accountLinked,
                    joiningDate = today,
                    totalSavings = safeInitialDeposit,
                    membershipValidityType = safeValidityType,
                    membershipDurationValue = safeDurationValue,
                    membershipStartDate = safeValidityStart,
                    membershipExpiryDate = safeValidityExpiry,
                    membershipRenewedCount = 0,
                    membershipLastRenewedAt = "",
                    membershipHistory = initialHistory
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMemberSection(
        memberId: String,
        sectionTitle: String,
        rawUpdates: Map<String, Any?>,
        clientMutationId: String = ""
    ): Result<Unit> {
        val docPath = "members/$memberId"
        return try {
            val adminUid = requireUserId()
            require(memberId.isNotBlank()) { "সদস্য আইডি পাওয়া যায়নি।" }
            val safeUpdates = rawUpdates.toMutableMap()
            val rawEmail = (safeUpdates["email"] as? String)?.trim()
            val normEmail = ((safeUpdates["normalizedEmail"] as? String) ?: rawEmail.orEmpty())
                .let { PhoneAndInputValidator.normalizeEmail(it).take(120) }
            if (safeUpdates.containsKey("email") || safeUpdates.containsKey("normalizedEmail")) {
                if (!rawEmail.isNullOrBlank() && !PhoneAndInputValidator.isValidEmail(rawEmail)) {
                    throw IllegalArgumentException("সঠিক Google ইমেইল ঠিকানা লিখুন।")
                }
                safeUpdates["email"] = rawEmail.orEmpty().take(120)
                safeUpdates["normalizedEmail"] = normEmail
                if (hasDuplicateMemberEmail(normEmail, memberId)) {
                    throw IllegalStateException("এই Google ইমেইলটি ($normEmail) ইতিমধ্যেই অন্য একজন সদস্যের সাথে যুক্ত রয়েছে।")
                }
                val currentSnap = db.collection("members").document(memberId).get().await()
                val existingUid = currentSnap.getString("userId").orEmpty()
                val existingNormEmail = PhoneAndInputValidator.normalizeEmail(
                    currentSnap.getString("normalizedEmail").orEmpty()
                        .ifBlank { currentSnap.getString("email").orEmpty() }
                )
                val forceReset = safeUpdates["userId"] == "" || safeUpdates["accountLinked"] == false
                if (forceReset || normEmail != existingNormEmail || existingUid.isBlank()) {
                    // When Admin assigns/changes Gmail or requests a Google connection reset,
                    // re-anchor for direct Gmail sign-in without altering memberCode or financial balances.
                    safeUpdates["userId"] = ""
                    safeUpdates["preCreated"] = true
                    safeUpdates["accountLinked"] = false
                }
            }
            safeUpdates["updatedBy"] = adminUid
            safeUpdates["updatedAt"] = FieldValue.serverTimestamp()
            if (clientMutationId.isNotBlank()) {
                safeUpdates["clientMutationId"] = clientMutationId.take(128)
            }
            db.collection("members").document(memberId).update(safeUpdates).await()
            writeActivityLog(
                action = "MEMBER_SECTION_UPDATED",
                entityType = "members",
                entityId = memberId,
                details = "সদস্য প্রোফাইলের '$sectionTitle' অংশ হালনাগাদ করা হয়েছে",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setMemberPermissions(
        member: Member,
        permissions: Map<String, Boolean>
    ): Result<Unit> {
        return updateMemberSection(
            memberId = member.id,
            sectionTitle = "ব্যবহারকারীর অনুমতি (${member.memberCode})",
            rawUpdates = mapOf("permissions" to permissions)
        )
    }

    suspend fun setMemberLoginAccess(member: Member, loginEnabled: Boolean): Result<Unit> {
        val docPath = "members/${member.id}"
        return try {
            requireUserId()
            db.collection("members").document(member.id).update(
                mapOf(
                    "loginEnabled" to loginEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeActivityLog(
                action = if (loginEnabled) "MEMBER_LOGIN_ENABLED" else "MEMBER_LOGIN_DISABLED",
                entityType = "members",
                entityId = member.id,
                details = "${member.name} (${member.memberCode})-এর অ্যাপ লগইন অ্যাক্সেস ${if (loginEnabled) "চালু" else "বন্ধ"} করা হয়েছে",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMemberByAdmin(
        memberId: String,
        name: String,
        email: String = "",
        updateEmail: Boolean = false,
        forceResetGoogleLink: Boolean = false,
        phone: String,
        address: String,
        joiningDate: String,
        status: String,
        photoUrl: String? = null,
        updatePhoto: Boolean = false
    ): Result<Unit> {
        val docPath = "members/$memberId"
        return try {
            requireUserId()
            require(memberId.isNotBlank()) { "সদস্য আইডি পাওয়া যায়নি।" }
            require(name.trim().length in 2..100) { "নাম কমপক্ষে ২ অক্ষরের হতে হবে।" }
            val cleanPhone = phone.trim().take(30)
            val updates = mutableMapOf<String, Any?>(
                "name" to name.trim(),
                "phone" to cleanPhone,
                "normalizedPhone" to PhoneAndInputValidator.normalizeBangladeshPhone(cleanPhone),
                "address" to address.trim().take(250),
                "joiningDate" to joiningDate.ifBlank { BengaliFormatters.todayIsoDate() },
                "status" to status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (updateEmail || forceResetGoogleLink) {
                val cleanEmail = email.trim().take(120)
                if (cleanEmail.isNotBlank() && !PhoneAndInputValidator.isValidEmail(cleanEmail)) {
                    throw IllegalArgumentException("সঠিক Google ইমেইল ঠিকানা লিখুন।")
                }
                val normEmail = PhoneAndInputValidator.normalizeEmail(cleanEmail)
                if (hasDuplicateMemberEmail(normEmail, memberId)) {
                    throw IllegalStateException("এই Google ইমেইলটি ($normEmail) ইতিমধ্যেই অন্য একজন সদস্যের সাথে যুক্ত রয়েছে।")
                }
                val currentSnap = db.collection("members").document(memberId).get().await()
                val existingUid = currentSnap.getString("userId").orEmpty()
                val existingNormEmail = PhoneAndInputValidator.normalizeEmail(
                    currentSnap.getString("normalizedEmail").orEmpty()
                        .ifBlank { currentSnap.getString("email").orEmpty() }
                )
                updates["email"] = cleanEmail
                updates["normalizedEmail"] = normEmail
                if (forceResetGoogleLink || normEmail != existingNormEmail || existingUid.isBlank()) {
                    updates["userId"] = ""
                    updates["preCreated"] = true
                    updates["accountLinked"] = false
                }
            }
            if (updatePhoto) {
                updates["photoUrl"] = photoUrl?.trim()?.takeIf { it.isNotBlank() }?.take(140000)
            }
            db.collection("members").document(memberId).update(updates).await()
            writeActivityLog(
                action = "MEMBER_UPDATED",
                entityType = "members",
                entityId = memberId,
                details = "সদস্যের তথ্য হালনাগাদ করা হয়েছে: ${name.trim()} (${BengaliFormatters.memberStatusLabel(status)})",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setMemberCommentsDisabled(member: Member, disabled: Boolean): Result<Unit> {
        val docPath = "members/${member.id}"
        return try {
            requireUserId()
            db.collection("members").document(member.id).update(
                mapOf(
                    "commentsDisabled" to disabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeActivityLog(
                action = if (disabled) "MEMBER_COMMENTS_DISABLED" else "MEMBER_COMMENTS_ENABLED",
                entityType = "members",
                entityId = member.id,
                details = "${member.name} (${member.memberCode})-এর গ্যালারি মন্তব্য অনুমতি ${if (disabled) "বন্ধ" else "চালু"} করা হয়েছে",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateOwnProfile(
        memberId: String,
        name: String,
        phone: String,
        address: String
    ): Result<Unit> {
        val docPath = "members/$memberId"
        return try {
            val uid = requireUserId()
            require(name.trim().length in 2..100) { "নাম কমপক্ষে ২ অক্ষরের হতে হবে।" }
            val cleanPhone = phone.trim().take(30)
            db.collection("members").document(memberId).update(
                mapOf(
                    "name" to name.trim(),
                    "phone" to cleanPhone,
                    "normalizedPhone" to PhoneAndInputValidator.normalizeBangladeshPhone(cleanPhone),
                    "address" to address.trim().take(250),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeActivityLog(
                action = "PROFILE_UPDATED",
                entityType = "members",
                entityId = uid,
                details = "${name.trim()} নিজের প্রোফাইল তথ্য হালনাগাদ করেছেন",
                actorRole = "MEMBER"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMemberStatus(
        member: Member,
        newStatus: String,
        rejectionReason: String = ""
    ): Result<Unit> {
        val docPath = "members/${member.id}"
        return try {
            requireUserId()
            val cleanReason = when (newStatus) {
                "REJECTED", "INACTIVE" -> rejectionReason.trim().take(300)
                else -> ""
            }
            db.collection("members").document(member.id).update(
                mapOf(
                    "status" to newStatus,
                    "rejectionReason" to cleanReason,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (member.userId.isNotBlank()) {
                val reasonSuffix = if (cleanReason.isNotBlank()) " কারণ: $cleanReason" else ""
                sendNotificationInternal(
                    title = "সদস্যপদ স্ট্যাটাস আপডেট",
                    message = "আপনার সদস্যপদ স্ট্যাটাস '${BengaliFormatters.memberStatusLabel(newStatus)}' করা হয়েছে।$reasonSuffix",
                    targetType = "MEMBER",
                    targetUserId = member.userId,
                    targetMemberName = member.name,
                    category = "GENERAL"
                )
            }
            writeActivityLog(
                action = "MEMBER_STATUS_CHANGED",
                entityType = "members",
                entityId = member.id,
                details = "${member.name} (${member.memberCode}) এর স্ট্যাটাস ${BengaliFormatters.memberStatusLabel(newStatus)} করা হয়েছে",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun findOwnLatestMemberApplication(uid: String, email: String): MemberApplication? {
        val cleanUid = uid.trim()
        val normEmail = GoogleMemberMatcher.normalizeEmail(email)
        val merged = LinkedHashMap<String, MemberApplication>()
        if (cleanUid.isNotBlank()) {
            val uidSnap = runCatching {
                getQueryServerOrCache(db.collection("member_applications").whereEqualTo("applicantUid", cleanUid))
            }.getOrNull()
            uidSnap?.toObjects(MemberApplication::class.java, estimate)?.forEach { app ->
                val key = app.id.ifBlank { app.applicationCode }
                if (key.isNotBlank()) merged[key] = app
            }
        }
        if (normEmail.isNotBlank()) {
            val emailSnap = runCatching {
                getQueryServerOrCache(db.collection("member_applications").whereEqualTo("normalizedEmail", normEmail))
            }.getOrNull()
            emailSnap?.toObjects(MemberApplication::class.java, estimate)?.forEach { app ->
                val key = app.id.ifBlank { app.applicationCode }
                if (key.isNotBlank()) merged.putIfAbsent(key, app)
            }
        }
        return merged.values
            .sortedWith(
                compareByDescending<MemberApplication> { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
            )
            .firstOrNull()
    }

    suspend fun submitGoogleMemberApplication(
        uid: String,
        fullName: String,
        email: String,
        phone: String,
        address: String,
        occupation: String,
        notes: String,
        photoUrl: String?
    ): Result<MemberApplicationSubmitOutcome> {
        var docPath = "member_applications"
        return try {
            val activeUid = uid.trim().ifBlank { requireUserId() }
            val cleanName = fullName.trim()
            require(cleanName.length in 2..100 && !PhoneAndInputValidator.containsUnsafeMarkup(cleanName)) {
                "সদস্যের পূর্ণ নাম কমপক্ষে ২ অক্ষরের হতে হবে।"
            }
            val rawEmail = email.trim().take(120)
            val normEmail = GoogleMemberMatcher.normalizeEmail(rawEmail)
            require(normEmail.isNotBlank() && PhoneAndInputValidator.isValidEmail(rawEmail)) {
                "যাচাইকৃত Google ইমেইল পাওয়া যায়নি। পুনরায় Google অ্যাকাউন্ট নির্বাচন করুন।"
            }
            val cleanPhone = phone.trim().take(30)
            val normPhone = PhoneAndInputValidator.normalizeBangladeshPhone(cleanPhone)
            require(normPhone.isNotBlank()) {
                "সঠিক ১১ সংখ্যার বাংলাদেশি মোবাইল নম্বর লিখুন (যেমন: 017XXXXXXXX)।"
            }
            val cleanAddress = address.trim().take(250)
            require(cleanAddress.length >= 2 && !PhoneAndInputValidator.containsUnsafeMarkup(cleanAddress)) {
                "অনুগ্রহ করে আপনার বর্তমান ঠিকানা লিখুন।"
            }
            val cleanOccupation = occupation.trim().take(100)
            val cleanNotes = notes.trim().take(500)
            val cleanPhoto = photoUrl?.trim()?.takeIf { it.isNotBlank() }?.take(2048).orEmpty()

            ensureNetworkEnabled()

            // First prevent duplicate member creation: if Admin already created a profile with this Gmail, link it directly
            when (
                val claimRes = findAndClaimPreCreatedMemberByEmail(
                    uid = activeUid,
                    email = rawEmail,
                    isEmailVerified = true
                )
            ) {
                is GoogleMemberClaimResult.Matched -> {
                    return Result.success(MemberApplicationSubmitOutcome.ExistingMemberMatched(claimRes.member))
                }
                is GoogleMemberClaimResult.AlreadyLinkedToOtherAccount -> {
                    throw IllegalStateException("এই Gmail ঠিকানাটি ইতিমধ্যেই অন্য একটি সদস্য অ্যাকাউন্টের সাথে যুক্ত আছে। অ্যাডমিনের সাথে যোগাযোগ করুন।")
                }
                GoogleMemberClaimResult.LoginDisabled -> {
                    throw IllegalStateException("এই Gmail প্রোফাইলের লগইন অ্যাক্সেস বন্ধ আছে। অ্যাডমিনের সাথে যোগাযোগ করুন।")
                }
                GoogleMemberClaimResult.DuplicateConflict -> {
                    throw IllegalStateException("এই Gmail ঠিকানায় একাধিক প্রোফাইল পাওয়া গেছে। অনুগ্রহ করে অ্যাডমিনের সাথে যোগাযোগ করুন।")
                }
                else -> Unit
            }

            // Avoid duplicate PENDING application for the same applicant/Gmail
            val existingApp = findOwnLatestMemberApplication(activeUid, normEmail)
            if (existingApp != null && existingApp.status == "PENDING") {
                return Result.success(MemberApplicationSubmitOutcome.Submitted(existingApp))
            }

            val appId = "APP-${System.currentTimeMillis()}"
            val appCode = BengaliFormatters.generateCode("APP").take(40)
            docPath = "member_applications/$appId"
            val docRef = db.collection("member_applications").document(appId)
            val payload = mapOf(
                "applicationCode" to appCode,
                "applicantUid" to activeUid.take(128),
                "fullName" to cleanName,
                "username" to "",
                "normalizedUsername" to "",
                "email" to rawEmail,
                "normalizedEmail" to normEmail,
                "phone" to cleanPhone,
                "normalizedPhone" to normPhone,
                "photoUrl" to cleanPhoto,
                "authProvider" to "GOOGLE",
                "address" to cleanAddress,
                "occupation" to cleanOccupation,
                "notes" to cleanNotes,
                "status" to "PENDING",
                "rejectionReason" to "",
                "approvedMemberUid" to "",
                "approvedMemberCode" to "",
                "reviewedBy" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()

            val savedApp = runCatching {
                docRef.get(Source.SERVER).await().toObject(MemberApplication::class.java, estimate)
            }.getOrNull() ?: MemberApplication(
                id = appId,
                applicationCode = appCode,
                applicantUid = activeUid,
                fullName = cleanName,
                email = rawEmail,
                normalizedEmail = normEmail,
                phone = cleanPhone,
                normalizedPhone = normPhone,
                photoUrl = cleanPhoto,
                authProvider = "GOOGLE",
                address = cleanAddress,
                occupation = cleanOccupation,
                notes = cleanNotes,
                status = "PENDING"
            )
            Result.success(MemberApplicationSubmitOutcome.Submitted(savedApp))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun approveMemberApplication(application: MemberApplication): Result<Member> {
        val docPath = "member_applications/${application.id}"
        return try {
            val adminUid = requireUserId()
            require(application.id.isNotBlank()) { "আবেদন আইডি পাওয়া যায়নি।" }
            val rawEmail = application.email.trim().take(120)
            val normEmail = GoogleMemberMatcher.normalizeEmail(application.normalizedEmail.ifBlank { rawEmail })
            require(normEmail.isNotBlank()) { "আবেদনকারীর Google ইমেইল পাওয়া যায়নি।" }

            // Look up existing member records matching this Gmail (by normalizedEmail or email)
            val byNorm = db.collection("members").whereEqualTo("normalizedEmail", normEmail).limit(10).get().await()
            val byEmail = db.collection("members").whereEqualTo("email", normEmail).limit(10).get().await()
            val byRaw = if (rawEmail.isNotBlank() && rawEmail != normEmail) {
                db.collection("members").whereEqualTo("email", rawEmail).limit(10).get().await()
            } else null

            val candidateDocs = LinkedHashMap<String, DocumentSnapshot>()
            byNorm.documents.forEach { candidateDocs[it.id] = it }
            byEmail.documents.forEach { candidateDocs.putIfAbsent(it.id, it) }
            byRaw?.documents?.forEach { candidateDocs.putIfAbsent(it.id, it) }

            val matchingNonAdmins = candidateDocs.values.filter { snap ->
                !snap.getString("role").orEmpty().equals("SUPER_ADMIN", ignoreCase = true)
            }
            if (matchingNonAdmins.size > 1) {
                throw IllegalStateException("এই Gmail ($normEmail) একাধিক সদস্য প্রোফাইলে রয়েছে। অনুগ্রহ করে প্রথমে ডুপ্লিকেট ইমেইল সমাধান করুন।")
            }

            val existingSnap = matchingNonAdmins.firstOrNull()
            val appRef = db.collection("member_applications").document(application.id)
            val applicantUid = application.applicantUid.trim().take(128)
            val cleanName = application.fullName.trim().ifBlank { "নতুন সদস্য" }.take(100)
            val cleanPhone = application.phone.trim().take(30)
            val normPhone = PhoneAndInputValidator.normalizeBangladeshPhone(application.normalizedPhone.ifBlank { cleanPhone })
            val cleanAddress = application.address.trim().take(250)
            val cleanOccupation = application.occupation.trim().take(100)
            val cleanNotes = application.notes.trim().take(500)
            val cleanPhoto = application.photoUrl.trim().takeIf { it.isNotBlank() }?.take(140000)
            val today = BengaliFormatters.todayIsoDate()

            val resultMember: Member = if (existingSnap != null) {
                val existingMember = existingSnap.toObject(Member::class.java, estimate)
                    ?: throw IllegalStateException("বিদ্যমান সদস্য প্রোফাইল পড়া যায়নি।")
                val existingUid = existingMember.userId.trim()
                if (existingUid.isNotBlank() && applicantUid.isNotBlank() && existingUid != applicantUid) {
                    throw IllegalStateException("এই Gmail-এর বিদ্যমান সদস্য প্রোফাইল (${existingMember.memberCode}) অন্য একটি Google UID-তে যুক্ত আছে।")
                }
                val resolvedUid = existingUid.ifBlank { applicantUid }
                val memberRef = existingSnap.reference
                db.runTransaction { tx ->
                    val appSnap = tx.get(appRef)
                    val curStatus = appSnap.getString("status").orEmpty()
                    if (curStatus == "APPROVED") {
                        return@runTransaction
                    }
                    val updates = mutableMapOf<String, Any?>(
                        "userId" to resolvedUid,
                        "email" to existingMember.email.trim().ifBlank { rawEmail },
                        "normalizedEmail" to normEmail,
                        "status" to "ACTIVE",
                        "loginEnabled" to true,
                        "accountLinked" to resolvedUid.isNotBlank(),
                        "preCreated" to false,
                        "rejectionReason" to "",
                        "updatedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (existingMember.phone.isBlank() && cleanPhone.isNotBlank()) {
                        updates["phone"] = cleanPhone
                        updates["normalizedPhone"] = normPhone
                    }
                    if (existingMember.address.isBlank() && cleanAddress.isNotBlank()) {
                        updates["address"] = cleanAddress
                    }
                    if (existingMember.occupation.isBlank() && cleanOccupation.isNotBlank()) {
                        updates["occupation"] = cleanOccupation
                    }
                    if (existingMember.photoUrl.isNullOrBlank() && cleanPhoto != null) {
                        updates["photoUrl"] = cleanPhoto
                    }
                    tx.update(memberRef, updates)
                    tx.update(
                        appRef,
                        mapOf(
                            "status" to "APPROVED",
                            "rejectionReason" to "",
                            "approvedMemberUid" to resolvedUid,
                            "approvedMemberCode" to existingMember.memberCode,
                            "reviewedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }.await()
                existingMember.copy(
                    userId = resolvedUid,
                    email = existingMember.email.trim().ifBlank { rawEmail },
                    normalizedEmail = normEmail,
                    phone = existingMember.phone.ifBlank { cleanPhone },
                    normalizedPhone = existingMember.normalizedPhone.ifBlank { normPhone },
                    status = "ACTIVE",
                    loginEnabled = true,
                    accountLinked = resolvedUid.isNotBlank(),
                    preCreated = false,
                    rejectionReason = ""
                )
            } else {
                val newMemberId = applicantUid.takeIf { it.isNotBlank() }?.let { "MEM-$it" }?.take(128)
                    ?: "MEM-${System.currentTimeMillis()}"
                val memberCode = "BMAS-${(System.currentTimeMillis() % 100000).toString().padStart(4, '0')}"
                val memberRef = db.collection("members").document(newMemberId)
                db.runTransaction { tx ->
                    val appSnap = tx.get(appRef)
                    if (appSnap.getString("status") == "APPROVED") {
                        return@runTransaction
                    }
                    val existingNewDoc = tx.get(memberRef)
                    if (!existingNewDoc.exists()) {
                        val memberData = mutableMapOf<String, Any?>(
                            "userId" to applicantUid,
                            "memberCode" to memberCode,
                            "name" to cleanName,
                            "username" to "",
                            "email" to rawEmail,
                            "normalizedEmail" to normEmail,
                            "phone" to cleanPhone,
                            "normalizedPhone" to normPhone,
                            "address" to cleanAddress,
                            "presentAddress" to cleanAddress,
                            "occupation" to cleanOccupation,
                            "notes" to cleanNotes,
                            "role" to "MEMBER",
                            "status" to "ACTIVE",
                            "mustChangePassword" to false,
                            "loginEnabled" to true,
                            "preCreated" to false,
                            "accountLinked" to applicantUid.isNotBlank(),
                            "commentsDisabled" to false,
                            "joiningDate" to today,
                            "totalSavings" to 0.0,
                            "totalLoanTaken" to 0.0,
                            "totalLoanRepaid" to 0.0,
                            "rejectionReason" to "",
                            "updatedBy" to adminUid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (cleanPhoto != null) {
                            memberData["photoUrl"] = cleanPhoto
                        }
                        tx.set(memberRef, memberData)
                    } else {
                        tx.update(
                            memberRef,
                            mapOf(
                                "userId" to applicantUid,
                                "email" to rawEmail,
                                "normalizedEmail" to normEmail,
                                "status" to "ACTIVE",
                                "loginEnabled" to true,
                                "accountLinked" to applicantUid.isNotBlank(),
                                "rejectionReason" to "",
                                "updatedBy" to adminUid,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    tx.update(
                        appRef,
                        mapOf(
                            "status" to "APPROVED",
                            "rejectionReason" to "",
                            "approvedMemberUid" to applicantUid,
                            "approvedMemberCode" to memberCode,
                            "reviewedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }.await()
                Member(
                    id = newMemberId,
                    userId = applicantUid,
                    memberCode = memberCode,
                    name = cleanName,
                    email = rawEmail,
                    normalizedEmail = normEmail,
                    phone = cleanPhone,
                    normalizedPhone = normPhone,
                    address = cleanAddress,
                    occupation = cleanOccupation,
                    notes = cleanNotes,
                    role = "MEMBER",
                    status = "ACTIVE",
                    loginEnabled = true,
                    accountLinked = applicantUid.isNotBlank(),
                    photoUrl = cleanPhoto,
                    joiningDate = today
                )
            }

            if (resultMember.userId.isNotBlank()) {
                sendNotificationInternal(
                    title = "সদস্য আবেদন অনুমোদিত হয়েছে",
                    message = "অভিনন্দন ${resultMember.name}! আপনার সদস্য আবেদন (${application.applicationCode}) অনুমোদিত হয়েছে। সদস্য আইডি: ${resultMember.memberCode}।",
                    targetType = "MEMBER",
                    targetUserId = resultMember.userId,
                    targetMemberName = resultMember.name,
                    category = "GENERAL"
                )
            }
            writeActivityLog(
                action = "MEMBER_APPLICATION_APPROVED",
                entityType = "member_applications",
                entityId = application.id,
                details = "${resultMember.name} (${resultMember.memberCode}, $normEmail)-এর সদস্য আবেদন অনুমোদন করা হয়েছে",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(resultMember)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun rejectMemberApplication(
        application: MemberApplication,
        reason: String
    ): Result<Unit> {
        val docPath = "member_applications/${application.id}"
        return try {
            val adminUid = requireUserId()
            require(application.id.isNotBlank()) { "আবেদন আইডি পাওয়া যায়নি।" }
            val cleanReason = reason.trim()
                .ifBlank { "সুপার এডমিন কর্তৃক আপনার সদস্য আবেদন প্রত্যাখ্যান করা হয়েছে।" }
                .take(300)
            db.collection("member_applications").document(application.id).update(
                mapOf(
                    "status" to "REJECTED",
                    "rejectionReason" to cleanReason,
                    "reviewedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeActivityLog(
                action = "MEMBER_APPLICATION_REJECTED",
                entityType = "member_applications",
                entityId = application.id,
                details = "${application.fullName} (${application.normalizedEmail.ifBlank { application.email }})-এর সদস্য আবেদন প্রত্যাখ্যান করা হয়েছে: $cleanReason",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateOrRenewMemberValidityByAdmin(
        member: Member,
        actionType: String,
        validityType: String,
        durationValue: Int,
        startDate: String,
        customExpiryDate: String,
        notes: String = "",
        reactivateIfExpired: Boolean = true,
        deactivateMember: Boolean = false
    ): Result<Unit> {
        val docPath = "members/${member.id}"
        return try {
            val adminUid = requireUserId()
            val actorName = currentActorName()
            val today = BengaliFormatters.todayIsoDate()
            val cleanAction = actionType.trim().uppercase()
            val cleanType = validityType.trim().uppercase().ifBlank {
                com.example.util.MembershipValidityCalculator.VALIDITY_TYPE_NONE
            }
            val cleanNotes = notes.trim().take(300)
            val memberRef = db.collection("members").document(member.id)

            var finalExpiry = ""
            var finalStatus = member.status

            db.runTransaction { tx ->
                val snap = tx.get(memberRef)
                if (!snap.exists()) {
                    throw IllegalStateException("সদস্য রেকর্ড পাওয়া যায়নি।")
                }
                val current = snap.toObject(Member::class.java) ?: member
                val prevExpiry = current.membershipExpiryDate.trim()

                if (deactivateMember || cleanAction == com.example.util.MembershipValidityCalculator.ACTION_DEACTIVATE) {
                    val entry = com.example.util.MembershipValidityCalculator.buildHistoryEntry(
                        actionType = com.example.util.MembershipValidityCalculator.ACTION_DEACTIVATE,
                        validityType = current.membershipValidityType,
                        durationValue = current.membershipDurationValue,
                        startDate = current.membershipStartDate,
                        previousExpiryDate = prevExpiry,
                        newExpiryDate = prevExpiry,
                        changedBy = adminUid,
                        changedByName = actorName,
                        changedAt = today,
                        notes = cleanNotes.ifBlank { "মেয়াদ শেষ হওয়ায় অ্যাডমিন কর্তৃক সাময়িক নিষ্ক্রিয়" }
                    )
                    val nextHistory = com.example.util.MembershipValidityCalculator.appendHistoryBounded(
                        current.membershipHistory,
                        entry
                    )
                    finalExpiry = prevExpiry
                    finalStatus = "INACTIVE"
                    tx.update(
                        memberRef,
                        mapOf(
                            "status" to "INACTIVE",
                            "loginEnabled" to false,
                            "membershipHistory" to nextHistory.map { historyEntryToMap(it) },
                            "updatedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    return@runTransaction
                }

                val safeStart = startDate.trim().ifBlank { today }.take(20)
                val resolvedExpiry = when (cleanType) {
                    com.example.util.MembershipValidityCalculator.VALIDITY_TYPE_NONE -> ""
                    com.example.util.MembershipValidityCalculator.VALIDITY_TYPE_CUSTOM_DATE -> customExpiryDate.trim().take(20)
                    else -> {
                        if (customExpiryDate.trim().isNotBlank()) customExpiryDate.trim().take(20)
                        else com.example.util.MembershipValidityCalculator.calculateExpiryDate(safeStart, cleanType, durationValue)
                    }
                }
                if (cleanType != com.example.util.MembershipValidityCalculator.VALIDITY_TYPE_NONE) {
                    require(com.example.util.MembershipValidityCalculator.isValidIsoDate(resolvedExpiry)) {
                        "সঠিক মেয়াদ শেষ তারিখ (YYYY-MM-DD) দিন।"
                    }
                    if (com.example.util.MembershipValidityCalculator.isValidIsoDate(safeStart)) {
                        require(resolvedExpiry >= safeStart) {
                            "শেষ তারিখ শুরুর তারিখের আগে হতে পারবে না।"
                        }
                    }
                }

                val isExpiredNow = resolvedExpiry.isNotBlank() && today > resolvedExpiry
                var nextStatus = current.status.ifBlank { "ACTIVE" }
                var nextLoginEnabled = current.loginEnabled
                if (isExpiredNow) {
                    if (nextStatus == "ACTIVE") nextStatus = "EXPIRED"
                } else if (reactivateIfExpired && (nextStatus == "EXPIRED" || nextStatus == "INACTIVE")) {
                    nextStatus = "ACTIVE"
                    nextLoginEnabled = true
                }

                val isRenew = cleanAction == com.example.util.MembershipValidityCalculator.ACTION_RENEW
                val safeDuration = if (cleanType in listOf("MONTHS", "YEARS")) durationValue.coerceIn(1, 1200) else 0
                val entry = com.example.util.MembershipValidityCalculator.buildHistoryEntry(
                    actionType = if (isRenew) com.example.util.MembershipValidityCalculator.ACTION_RENEW
                    else com.example.util.MembershipValidityCalculator.ACTION_EDIT,
                    validityType = cleanType,
                    durationValue = safeDuration,
                    startDate = if (cleanType == "NONE") "" else safeStart,
                    previousExpiryDate = prevExpiry,
                    newExpiryDate = resolvedExpiry,
                    changedBy = adminUid,
                    changedByName = actorName,
                    changedAt = today,
                    notes = cleanNotes
                )
                val nextHistory = com.example.util.MembershipValidityCalculator.appendHistoryBounded(
                    current.membershipHistory,
                    entry
                )
                val nextRenewCount = current.membershipRenewedCount + (if (isRenew) 1 else 0)

                finalExpiry = resolvedExpiry
                finalStatus = nextStatus
                tx.update(
                    memberRef,
                    mapOf(
                        "membershipValidityType" to cleanType,
                        "membershipDurationValue" to safeDuration,
                        "membershipStartDate" to (if (cleanType == "NONE") "" else safeStart),
                        "membershipExpiryDate" to resolvedExpiry,
                        "membershipRenewedCount" to nextRenewCount,
                        "membershipLastRenewedAt" to (if (isRenew) today else current.membershipLastRenewedAt),
                        "membershipHistory" to nextHistory.map { historyEntryToMap(it) },
                        "status" to nextStatus,
                        "loginEnabled" to nextLoginEnabled,
                        "updatedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            if (member.userId.isNotBlank()) {
                val msg = when {
                    deactivateMember || cleanAction == com.example.util.MembershipValidityCalculator.ACTION_DEACTIVATE ->
                        "সদস্যপদের মেয়াদ শেষ হওয়ায় আপনার অ্যাকাউন্ট সাময়িকভাবে নিষ্ক্রিয় করা হয়েছে। পূর্বের সঞ্চয় ও ঋণ সম্পূর্ণ অক্ষুণ্ণ রয়েছে।"
                    cleanAction == com.example.util.MembershipValidityCalculator.ACTION_RENEW ->
                        "আপনার সদস্যপদ নবায়ন করা হয়েছে। নতুন মেয়াদ শেষ তারিখ: ${BengaliFormatters.formatIsoDateBn(finalExpiry)}।"
                    else ->
                        "আপনার সদস্যপদের মেয়াদ হালনাগাদ করা হয়েছে (${BengaliFormatters.formatIsoDateBn(finalExpiry)})।"
                }
                sendNotificationInternal(
                    title = "সদস্যপদ মেয়াদ আপডেট",
                    message = msg,
                    targetType = "MEMBER",
                    targetUserId = member.userId,
                    targetMemberName = member.name,
                    category = "GENERAL"
                )
            }

            writeActivityLog(
                action = when {
                    deactivateMember || cleanAction == com.example.util.MembershipValidityCalculator.ACTION_DEACTIVATE ->
                        "MEMBER_TEMPORARILY_DEACTIVATED"
                    cleanAction == com.example.util.MembershipValidityCalculator.ACTION_RENEW ->
                        "MEMBERSHIP_RENEWED"
                    else -> "MEMBERSHIP_VALIDITY_UPDATED"
                },
                entityType = "members",
                entityId = member.id,
                details = if (deactivateMember) {
                    "${member.name} (${member.memberCode}) সাময়িক নিষ্ক্রিয় (সঞ্চয় ও ঋণ অক্ষুণ্ণ)"
                } else {
                    "${member.name} (${member.memberCode}) মেয়াদ: ${finalExpiry.ifBlank { "সীমাহীন" }} • স্ট্যাটাস: ${BengaliFormatters.memberStatusLabel(finalStatus)}"
                },
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncExpiredMembership(member: Member): Result<Unit> {
        val docPath = "members/${member.id}"
        return try {
            val adminUid = requireUserId()
            val today = BengaliFormatters.todayIsoDate()
            val eval = com.example.util.MembershipValidityCalculator.evaluate(member, today)
            if (member.status != "ACTIVE" || !eval.isExpired) return Result.success(Unit)
            val memberRef = db.collection("members").document(member.id)
            var didUpdate = false
            db.runTransaction { tx ->
                val snap = tx.get(memberRef)
                val current = snap.toObject(Member::class.java) ?: return@runTransaction
                val currentEval = com.example.util.MembershipValidityCalculator.evaluate(current, today)
                if (current.status == "ACTIVE" && currentEval.isExpired) {
                    val entry = com.example.util.MembershipValidityCalculator.buildHistoryEntry(
                        actionType = com.example.util.MembershipValidityCalculator.ACTION_AUTO_EXPIRE,
                        validityType = current.membershipValidityType,
                        durationValue = current.membershipDurationValue,
                        startDate = current.membershipStartDate,
                        previousExpiryDate = current.membershipExpiryDate,
                        newExpiryDate = current.membershipExpiryDate,
                        changedBy = adminUid,
                        changedByName = "স্বয়ংক্রিয় মেয়াদ যাচাই",
                        changedAt = today,
                        notes = "মেয়াদ শেষ তারিখ অতিক্রান্ত"
                    )
                    val nextHistory = com.example.util.MembershipValidityCalculator.appendHistoryBounded(
                        current.membershipHistory,
                        entry
                    )
                    tx.update(
                        memberRef,
                        mapOf(
                            "status" to "EXPIRED",
                            "membershipHistory" to nextHistory.map { historyEntryToMap(it) },
                            "updatedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    didUpdate = true
                }
            }.await()
            if (didUpdate) {
                writeActivityLog(
                    action = "MEMBERSHIP_AUTO_EXPIRED",
                    entityType = "members",
                    entityId = member.id,
                    details = "${member.name} (${member.memberCode})-এর সদস্যপদের মেয়াদ শেষ হয়েছে (${member.membershipExpiryDate})",
                    actorRole = "SUPER_ADMIN"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private fun historyEntryToMap(h: MembershipValidityHistoryEntry): Map<String, Any?> = mapOf(
        "actionType" to h.actionType,
        "validityType" to h.validityType,
        "durationValue" to h.durationValue,
        "startDate" to h.startDate,
        "previousExpiryDate" to h.previousExpiryDate,
        "newExpiryDate" to h.newExpiryDate,
        "changedBy" to h.changedBy,
        "changedByName" to h.changedByName,
        "changedAt" to h.changedAt,
        "notes" to h.notes
    )

    suspend fun setMemberAdminRole(member: Member, grantAdmin: Boolean): Result<Unit> {
        val uid = requireUserId()
        val targetUid = member.userId.ifBlank { member.id }
        val docPath = "admins/$targetUid"
        return try {
            require(targetUid != uid) { "নিজের সুপার এডমিন অনুমতি পরিবর্তন করা যাবে না।" }
            if (grantAdmin) {
                return Result.failure(
                    IllegalStateException("নিরাপত্তা নীতি অনুযায়ী শুধুমাত্র একজন সুপার এডমিন অনুমোদিত। সাধারণ সদস্যকে সুপার এডমিন করা যাবে না।")
                )
            }
            val batch = db.batch()
            val memberRef = db.collection("members").document(member.id)
            val adminRef = db.collection("admins").document(targetUid)
            batch.delete(adminRef)
            batch.update(memberRef, mapOf("role" to "MEMBER", "updatedAt" to FieldValue.serverTimestamp()))
            batch.commit().await()
            writeActivityLog(
                action = "ADMIN_REVOKED",
                entityType = "admins",
                entityId = targetUid,
                details = "${member.name} এর পূর্বের সুপার এডমিন অনুমতি বাতিল করা হয়েছে",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun isProtectedSuperAdminMember(member: Member, currentAdminUid: String): Boolean {
        return member.id == currentAdminUid ||
            (member.userId.isNotBlank() && member.userId == currentAdminUid) ||
            member.role.equals("SUPER_ADMIN", ignoreCase = true)
    }

    private fun isDocProtectedSuperAdmin(doc: DocumentSnapshot, currentAdminUid: String): Boolean {
        val userId = doc.getString("userId").orEmpty()
        val role = doc.getString("role").orEmpty()
        return doc.id == currentAdminUid ||
            (userId.isNotBlank() && userId == currentAdminUid) ||
            role.equals("SUPER_ADMIN", ignoreCase = true)
    }

    private suspend fun safeQueryDocs(
        collection: String,
        field: String,
        value: String,
        preferServer: Boolean = false
    ): List<DocumentSnapshot> {
        if (value.isBlank()) return emptyList()
        val query = db.collection(collection).whereEqualTo(field, value)
        return if (preferServer) {
            try {
                query.get(Source.SERVER).await().documents
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                query.get().await().documents
            }
        } else {
            query.get().await().documents
        }
    }

    internal suspend fun safeGetAllDocs(
        collection: String,
        preferServer: Boolean = false
    ): List<DocumentSnapshot> {
        val ref = db.collection(collection)
        return if (preferServer) {
            try {
                ref.get(Source.SERVER).await().documents
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ref.get().await().documents
            }
        } else {
            ref.get().await().documents
        }
    }

    private fun mergeUniqueDocs(vararg lists: List<DocumentSnapshot>): List<DocumentSnapshot> {
        val map = LinkedHashMap<String, DocumentSnapshot>()
        lists.forEach { list ->
            list.forEach { doc -> map[doc.id] = doc }
        }
        return map.values.toList()
    }

    private suspend fun collectMemberRelatedDocs(
        member: Member,
        preferServer: Boolean = false
    ): Map<String, List<DocumentSnapshot>> = coroutineScope {
        val mId = member.id.trim()
        val mUid = member.userId.trim()
        val mCode = member.memberCode.trim()

        val savingsDef = async {
            mergeUniqueDocs(
                safeQueryDocs("savings_transactions", "memberId", mId, preferServer),
                safeQueryDocs("savings_transactions", "memberUserId", mUid, preferServer),
                safeQueryDocs("savings_transactions", "memberCode", mCode, preferServer)
            )
        }
        val loansDef = async {
            mergeUniqueDocs(
                safeQueryDocs("loans", "memberId", mId, preferServer),
                safeQueryDocs("loans", "memberUserId", mUid, preferServer),
                safeQueryDocs("loans", "memberCode", mCode, preferServer)
            )
        }
        val fdrDef = async {
            mergeUniqueDocs(
                safeQueryDocs("fdr_accounts", "memberId", mId, preferServer),
                safeQueryDocs("fdr_accounts", "memberUserId", mUid, preferServer),
                safeQueryDocs("fdr_accounts", "memberCode", mCode, preferServer)
            )
        }
        val requestsDef = async {
            mergeUniqueDocs(
                safeQueryDocs("member_requests", "memberId", mId, preferServer),
                safeQueryDocs("member_requests", "memberUserId", mUid, preferServer),
                safeQueryDocs("member_requests", "memberCode", mCode, preferServer)
            )
        }
        val notificationsDef = async {
            if (mUid.isBlank()) emptyList()
            else safeQueryDocs("notifications", "targetUserId", mUid, preferServer)
                .filter { it.getString("targetType") == "MEMBER" }
        }
        val inboxDef = async {
            mergeUniqueDocs(
                safeQueryDocs("user_notifications", "recipientMemberId", mId, preferServer),
                safeQueryDocs("user_notifications", "recipientUserId", mUid, preferServer),
                safeQueryDocs("user_notifications", "recipientMemberCode", mCode, preferServer)
            )
        }
        val deliveryDef = async {
            mergeUniqueDocs(
                safeQueryDocs("message_delivery_status", "recipientMemberId", mId, preferServer),
                safeQueryDocs("message_delivery_status", "recipientUserId", mUid, preferServer),
                safeQueryDocs("message_delivery_status", "recipientMemberCode", mCode, preferServer)
            )
        }
        val tokensDef = async {
            if (mUid.isBlank()) emptyList()
            else safeQueryDocs("device_tokens", "userId", mUid, preferServer)
        }
        val commentsDef = async {
            mergeUniqueDocs(
                safeQueryDocs("media_comments", "authorMemberDocId", mId, preferServer),
                safeQueryDocs("media_comments", "authorId", mUid, preferServer),
                safeQueryDocs("media_comments", "authorMemberCode", mCode, preferServer)
            )
        }

        val paymentsDef = async {
            mergeUniqueDocs(
                safeQueryDocs("payment_transactions", "memberId", mId, preferServer),
                safeQueryDocs("payment_transactions", "memberUserId", mUid, preferServer),
                safeQueryDocs("payment_transactions", "memberCode", mCode, preferServer)
            )
        }
        val receiptsDef = async {
            mergeUniqueDocs(
                safeQueryDocs("e_receipts", "memberId", mId, preferServer),
                safeQueryDocs("e_receipts", "memberUserId", mUid, preferServer),
                safeQueryDocs("e_receipts", "memberCode", mCode, preferServer)
            )
        }
        val nomineesDef = async {
            mergeUniqueDocs(
                safeQueryDocs("nominees", "memberId", mId, preferServer),
                safeQueryDocs("nominees", "memberUserId", mUid, preferServer),
                safeQueryDocs("nominees", "memberCode", mCode, preferServer)
            )
        }
        val finesDef = async {
            mergeUniqueDocs(
                safeQueryDocs("fine_payments", "memberId", mId, preferServer),
                safeQueryDocs("fine_payments", "memberUserId", mUid, preferServer),
                safeQueryDocs("fine_payments", "memberCode", mCode, preferServer)
            )
        }
        val ledgerEntriesDef = async {
            mergeUniqueDocs(
                safeQueryDocs("member_ledger_entries", "memberId", mId, preferServer),
                safeQueryDocs("member_ledger_entries", "memberUserId", mUid, preferServer),
                safeQueryDocs("member_ledger_entries", "memberCode", mCode, preferServer)
            )
        }
        val fdrInterestsDef = async {
            mergeUniqueDocs(
                safeQueryDocs("fdr_offer_interests", "memberId", mId, preferServer),
                safeQueryDocs("fdr_offer_interests", "memberUserId", mUid, preferServer),
                safeQueryDocs("fdr_offer_interests", "memberCode", mCode, preferServer)
            )
        }
        val directThreadsDef = async {
            mergeUniqueDocs(
                safeQueryDocs("direct_threads", "memberId", mId, preferServer),
                safeQueryDocs("direct_threads", "memberUserId", mUid, preferServer),
                safeQueryDocs("direct_threads", "memberCode", mCode, preferServer)
            )
        }
        val directMessagesDef = async {
            mergeUniqueDocs(
                safeQueryDocs("direct_messages", "memberId", mId, preferServer),
                safeQueryDocs("direct_messages", "memberUserId", mUid, preferServer),
                safeQueryDocs("direct_messages", "memberCode", mCode, preferServer)
            )
        }

        val matchedLoans = loansDef.await()
        val loanIds = matchedLoans.map { it.id }.distinct()
        val repaymentsFromMember = mergeUniqueDocs(
            safeQueryDocs("loan_repayments", "memberId", mId, preferServer),
            safeQueryDocs("loan_repayments", "memberUserId", mUid, preferServer)
        )
        val repaymentsFromLoans = loanIds.flatMap { loanId ->
            safeQueryDocs("loan_repayments", "loanId", loanId, preferServer)
        }
        val matchedRepayments = mergeUniqueDocs(repaymentsFromMember, repaymentsFromLoans)

        linkedMapOf(
            "savings_transactions" to savingsDef.await(),
            "loans" to matchedLoans,
            "loan_repayments" to matchedRepayments,
            "fdr_accounts" to fdrDef.await(),
            "fdr_offer_interests" to fdrInterestsDef.await(),
            "member_requests" to requestsDef.await(),
            "notifications" to notificationsDef.await(),
            "user_notifications" to inboxDef.await(),
            "message_delivery_status" to deliveryDef.await(),
            "device_tokens" to tokensDef.await(),
            "media_comments" to commentsDef.await(),
            "payment_transactions" to paymentsDef.await(),
            "e_receipts" to receiptsDef.await(),
            "nominees" to nomineesDef.await(),
            "fine_payments" to finesDef.await(),
            "member_ledger_entries" to ledgerEntriesDef.await(),
            "direct_threads" to directThreadsDef.await(),
            "direct_messages" to directMessagesDef.await()
        )
    }

    internal suspend fun deleteDocRefsInBatches(
        refs: List<DocumentReference>,
        collectionLabel: String
    ): Pair<Int, String?> {
        val uniqueRefs = refs.distinctBy { it.path }
        if (uniqueRefs.isEmpty()) return 0 to null
        var deletedCount = 0
        for (chunk in uniqueRefs.chunked(400)) {
            try {
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
                deletedCount += chunk.size
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, collectionLabel)
                return deletedCount to "$collectionLabel: ${e.localizedMessage ?: "মুছতে ব্যর্থ"}"
            }
        }
        return deletedCount to null
    }

    suspend fun previewMemberDeletion(member: Member): Result<MemberDeletionPreview> {
        return try {
            val adminUid = requireUserId()
            require(!isProtectedSuperAdminMember(member, adminUid)) {
                "সুপার এডমিন অ্যাকাউন্ট কখনোই মুছে ফেলা যাবে না।"
            }
            val related = collectMemberRelatedDocs(member, preferServer = true)
            val samples = mutableListOf<String>()
            related["savings_transactions"].orEmpty().take(3).forEach { doc ->
                val type = if (doc.getString("type") == "WITHDRAWAL") "উত্তোলন" else "সঞ্চয় জমা"
                val amount = doc.getDouble("amount") ?: 0.0
                val date = doc.getString("depositDate").orEmpty()
                samples.add("$type: ${BengaliFormatters.formatTaka(amount)} ($date)")
            }
            related["loans"].orEmpty().take(2).forEach { doc ->
                val code = doc.getString("loanCode").orEmpty().ifBlank { doc.id }
                val amount = doc.getDouble("principalAmount") ?: 0.0
                samples.add("ঋণ ($code): ${BengaliFormatters.formatTaka(amount)}")
            }
            related["fdr_accounts"].orEmpty().take(2).forEach { doc ->
                val code = doc.getString("fdrAccountNumber").orEmpty().ifBlank { doc.id }
                val amount = doc.getDouble("depositAmount") ?: 0.0
                samples.add("এফডিআর ($code): ${BengaliFormatters.formatTaka(amount)}")
            }
            Result.success(
                MemberDeletionPreview(
                    memberId = member.id,
                    memberUserId = member.userId,
                    memberCode = member.memberCode,
                    memberName = member.name,
                    savingsCount = related["savings_transactions"].orEmpty().size,
                    loansCount = related["loans"].orEmpty().size,
                    repaymentsCount = related["loan_repayments"].orEmpty().size,
                    fdrCount = related["fdr_accounts"].orEmpty().size,
                    requestsCount = related["member_requests"].orEmpty().size,
                    notificationsCount = related["notifications"].orEmpty().size,
                    inboxNotificationsCount = related["user_notifications"].orEmpty().size,
                    deliveryStatusCount = related["message_delivery_status"].orEmpty().size,
                    deviceTokensCount = related["device_tokens"].orEmpty().size,
                    commentsCount = related["media_comments"].orEmpty().size,
                    sampleRecords = samples
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "member_deletion_preview/${member.id}")
            Result.failure(e)
        }
    }

    suspend fun deleteMemberWithAllRelatedData(member: Member): Result<CascadeCleanupReport> {
        val docPath = "members/${member.id}"
        return try {
            val adminUid = requireUserId()
            require(!isProtectedSuperAdminMember(member, adminUid)) {
                "সুপার এডমিন অ্যাকাউন্ট কখনোই মুছে ফেলা যাবে না।"
            }

            val related = collectMemberRelatedDocs(member, preferServer = true)
            val deletedByCollection = linkedMapOf<String, Int>()
            val failedCollections = mutableListOf<String>()
            var totalDeleted = 0

            // Delete all member-linked records across every collection in safe batches
            for ((colName, docs) in related) {
                if (docs.isEmpty()) continue
                val (count, err) = deleteDocRefsInBatches(docs.map { it.reference }, colName)
                if (count > 0) {
                    deletedByCollection[colName] = count
                    totalDeleted += count
                }
                if (err != null) {
                    failedCollections.add(err)
                }
            }

            // Delete the member profile document itself
            val (memberDelCount, memberErr) = deleteDocRefsInBatches(
                listOf(db.collection("members").document(member.id)),
                "members"
            )
            if (memberDelCount > 0) {
                deletedByCollection["members"] = memberDelCount
                totalDeleted += memberDelCount
            }
            if (memberErr != null) {
                failedCollections.add(memberErr)
            }

            // Member documents and all related collections have been cascade deleted above.

            // Mandatory Post-Deletion Verification (Never hide incomplete cleanup)
            val remainingAfter = collectMemberRelatedDocs(member, preferServer = true)
            val memberDocStillExists = try {
                db.collection("members").document(member.id).get(Source.SERVER).await().exists()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                db.collection("members").document(member.id).get().await().exists()
            }

            val remainingDetails = mutableListOf<String>()
            var remainingTotal = 0
            if (memberDocStillExists) {
                remainingTotal += 1
                remainingDetails.add("সদস্য প্রোফাইল (members): ১টি অবশিষ্ট")
            }
            remainingAfter.forEach { (colName, docs) ->
                if (docs.isNotEmpty()) {
                    remainingTotal += docs.size
                    remainingDetails.add("$colName: ${BengaliFormatters.formatCount(docs.size)}টি অবশিষ্ট")
                }
            }

            val cleanSuccess = failedCollections.isEmpty() && remainingTotal == 0
            val summary = if (cleanSuccess) {
                "${member.name} (${member.memberCode}) এবং সংশ্লিষ্ট সকল ${BengaliFormatters.formatCount(totalDeleted)}টি রেকর্ড সম্পূর্ণভাবে মুছে ফেলা হয়েছে। কোনো অবশিষ্ট ডেটা নেই।"
            } else {
                "আংশিক মুছে ফেলা হয়েছে: ${BengaliFormatters.formatCount(totalDeleted)}টি রেকর্ড মুছেছে, কিন্তু ${BengaliFormatters.formatCount(remainingTotal)}টি অবশিষ্ট বা ত্রুটি রয়েছে। বিস্তারিত রিপোর্ট দেখুন।"
            }

            writeActivityLog(
                action = "MEMBER_CASCADE_DELETED",
                entityType = "members",
                entityId = member.id,
                details = "${member.name} (${member.memberCode}) ক্যাসকেড ডিলিট: $totalDeleted টি মুছেছে, অবশিষ্ট $remainingTotal টি",
                actorRole = "SUPER_ADMIN"
            )

            Result.success(
                CascadeCleanupReport(
                    operationTitle = "সদস্য ও সংশ্লিষ্ট লেনদেন মুছে ফেলার রিপোর্ট (${member.name})",
                    success = cleanSuccess,
                    totalDeletedCount = totalDeleted,
                    deletedByCollection = deletedByCollection,
                    failedCollections = failedCollections,
                    remainingCountAfterVerify = remainingTotal,
                    remainingDetails = remainingDetails,
                    summaryMessage = summary
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMember(member: Member): Result<Unit> {
        return deleteMemberWithAllRelatedData(member).map { report ->
            if (!report.success) {
                throw IllegalStateException(report.summaryMessage)
            }
        }
    }

    internal suspend fun hasFieldConflict(
        collection: String,
        field: String,
        value: String,
        excludeDocId: String? = null
    ): Boolean {
        val query = db.collection(collection)
            .whereEqualTo(field, value)
            .limit(2)
        val snap = try {
            query.get().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ||
                e.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                e.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
            ) {
                runCatching { query.get(Source.CACHE).await() }.getOrNull() ?: return false
            } else {
                throw e
            }
        }
        val cleanExclude = excludeDocId?.trim().orEmpty()
        return snap.documents.any { cleanExclude.isBlank() || it.id != cleanExclude }
    }

    // -------------------------------------------------------------------------
    // Savings Management (Zero-Read Atomic WriteBatch + FieldValue.increment)
    // -------------------------------------------------------------------------

    suspend fun recordSavingsTransaction(
        member: Member,
        type: String,
        amount: Double,
        paymentMethod: String,
        depositDate: String,
        description: String,
        docIdOverride: String? = null,
        clientMutationId: String = "",
        customTransactionCode: String = "",
        isOfflineReplay: Boolean = false,
        savingsType: String = "",
        durationCount: Int = 0,
        startDate: String = "",
        endDate: String = ""
    ): Result<String> {
        var docPath = "savings_transactions"
        return try {
            val adminUid = requireUserId()
            require(member.id.isNotBlank()) { "সদস্য পাওয়া যায়নি।" }
            require(amount > 0 && amount <= 100_000_000) { "সঠিক টাকার পরিমাণ লিখুন।" }
            require(type in listOf("DEPOSIT", "WITHDRAWAL")) { "অবৈধ লেনদেনের ধরন।" }
            require(paymentMethod in SocietyConstants.PAYMENT_METHODS) { "অবৈধ পেমেন্ট মাধ্যম।" }
            if (!isOfflineReplay && type == "WITHDRAWAL" && member.totalSavings < amount) {
                throw IllegalStateException(
                    "পর্যাপ্ত সঞ্চয় ব্যালেন্স নেই (বর্তমান: ${BengaliFormatters.formatTaka(member.totalSavings)})।"
                )
            }

            val cleanDepositDate = SavingsTermHelper.normalizeIsoDate(depositDate).ifBlank {
                BengaliFormatters.todayIsoDate()
            }.take(20)
            val normalizedSavingsType = SavingsTermHelper.normalizeType(savingsType)
            val hasTermInput = normalizedSavingsType.isNotEmpty() || durationCount > 0
            if (hasTermInput) {
                require(normalizedSavingsType.isNotEmpty()) { "সঠিক সঞ্চয়ের ধরন নির্বাচন করুন।" }
                require(durationCount in SavingsTermHelper.MIN_DURATION..SavingsTermHelper.MAX_DURATION) {
                    "সঞ্চয়ের মেয়াদ ১ বা তার বেশি ধনাত্মক পূর্ণসংখ্যা হতে হবে।"
                }
            }
            val resolvedStartDate = if (normalizedSavingsType.isNotEmpty() && durationCount > 0) {
                val candidateStart = SavingsTermHelper.normalizeIsoDate(startDate).ifBlank { cleanDepositDate }
                require(SavingsTermHelper.isValidIsoDate(candidateStart)) {
                    "সঠিক শুরুর তারিখ লিখুন (YYYY-MM-DD)।"
                }
                candidateStart.take(20)
            } else {
                ""
            }
            val resolvedEndDate = if (normalizedSavingsType.isNotEmpty() && durationCount > 0) {
                val calc = SavingsTermHelper.calculateEndDate(resolvedStartDate, normalizedSavingsType, durationCount)
                if (calc.isNotBlank()) calc else SavingsTermHelper.normalizeIsoDate(endDate).take(20)
            } else {
                ""
            }
            val resolvedUnit = if (normalizedSavingsType.isNotEmpty() && durationCount > 0) {
                SavingsTermHelper.unitForType(normalizedSavingsType)
            } else {
                ""
            }

            val txCode = if (customTransactionCode.isNotBlank()) {
                val clean = customTransactionCode.trim()
                require(PhoneAndInputValidator.isValidCustomCode(clean)) {
                    "সঠিক Savings Transaction ID লিখুন (৩-৪০ অক্ষর, শুধু ইংরেজি বর্ণ, সংখ্যা, '-' বা '_')।"
                }
                val conflict = hasFieldConflict("savings_transactions", "transactionCode", clean, docIdOverride)
                require(!conflict) { "এই Savings Transaction ID ($clean) আগেই ব্যবহৃত হয়েছে।" }
                clean
            } else {
                BengaliFormatters.generateCode(if (type == "DEPOSIT") "SAV" else "WDR")
            }

            val receiptNo = if (type == "DEPOSIT") BengaliFormatters.generateCode("RCP") else ""
            val cleanDocOverride = docIdOverride?.trim()?.takeIf { it.isNotBlank() }
            val txRef = if (cleanDocOverride != null) {
                db.collection("savings_transactions").document(cleanDocOverride)
            } else {
                db.collection("savings_transactions").document()
            }
            val memberRef = db.collection("members").document(member.id)
            docPath = txRef.path
            val actorName = currentActorName().take(100).ifBlank { "সুপার এডমিন" }

            val payload = mutableMapOf<String, Any>(
                "transactionCode" to txCode,
                "memberId" to member.id,
                "memberUserId" to member.userId,
                "memberName" to member.name.take(100),
                "memberCode" to member.memberCode.take(32),
                "type" to type,
                "amount" to amount,
                "paymentMethod" to paymentMethod,
                "depositDate" to cleanDepositDate,
                "description" to description.trim().take(300),
                "recordedBy" to adminUid,
                "recordedByName" to actorName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (receiptNo.isNotBlank()) {
                payload["receiptNumber"] = receiptNo
            }
            if (clientMutationId.isNotBlank()) {
                payload["clientMutationId"] = clientMutationId.take(128)
            }
            if (normalizedSavingsType.isNotEmpty() && durationCount > 0 && resolvedUnit.isNotEmpty()) {
                payload["savingsType"] = normalizedSavingsType
                payload["durationCount"] = durationCount
                payload["durationUnit"] = resolvedUnit
                payload["startDate"] = resolvedStartDate
                if (resolvedEndDate.isNotBlank()) {
                    payload["endDate"] = resolvedEndDate
                }
            }

            val receiptPayload = if (receiptNo.isNotBlank()) {
                mapOf(
                    "receiptNumber" to receiptNo,
                    "memberId" to member.id,
                    "memberUserId" to member.userId,
                    "memberName" to member.name.take(100),
                    "memberCode" to member.memberCode.take(32),
                    "category" to "SAVINGS_DEPOSIT",
                    "transactionId" to txCode,
                    "paymentMethod" to paymentMethod,
                    "amount" to amount,
                    "approvedByAdminName" to actorName,
                    "status" to "CONFIRMED",
                    "notes" to description.trim().ifBlank { "সঞ্চয় জমা ই-রসিদ" }.take(300),
                    "issuedAtText" to BengaliFormatters.currentIsoDateTime(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            } else null

            suspend fun commitAtomicBatch(): Unit {
                val signedDelta = if (type == "DEPOSIT") amount else -amount
                val batch = db.batch()
                batch.set(txRef, payload)
                batch.update(
                    memberRef,
                    mapOf(
                        "totalSavings" to FieldValue.increment(signedDelta),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (receiptPayload != null) {
                    batch.set(db.collection("e_receipts").document(receiptNo), receiptPayload)
                }
                batch.commit().await()
            }

            var alreadyExists = false
            if (cleanDocOverride != null) {
                val cachedExisting = runCatching { txRef.get(Source.CACHE).await() }.getOrNull()
                if (cachedExisting != null && cachedExisting.exists()) {
                    return Result.success(txCode)
                }
            }
            if (isOfflineReplay && cleanDocOverride != null) {
                // Offline replay idempotency: transaction if quota permits, batch fallback if exhausted
                try {
                    db.runTransaction { transaction ->
                        if (transaction.get(txRef).exists()) {
                            alreadyExists = true
                            return@runTransaction
                        }
                        val memberSnap = transaction.get(memberRef)
                        if (!memberSnap.exists()) throw IllegalStateException("সদস্য পাওয়া যায়নি।")
                        val currentSavings = memberSnap.getDouble("totalSavings") ?: 0.0
                        val newSavings = if (type == "DEPOSIT") {
                            currentSavings + amount
                        } else {
                            if (currentSavings < amount) {
                                throw IllegalStateException("পর্যাপ্ত সঞ্চয় ব্যালেন্স নেই (বর্তমান: ${BengaliFormatters.formatTaka(currentSavings)})।")
                            }
                            currentSavings - amount
                        }
                        transaction.set(txRef, payload)
                        transaction.update(
                            memberRef,
                            mapOf("totalSavings" to newSavings, "updatedAt" to FieldValue.serverTimestamp())
                        )
                        if (receiptPayload != null) {
                            transaction.set(db.collection("e_receipts").document(receiptNo), receiptPayload)
                        }
                    }.await()
                } catch (txErr: Exception) {
                    if (isQuotaExceededError(txErr)) {
                        commitAtomicBatch()
                    } else {
                        throw txErr
                    }
                }
            } else {
                // Normal live savings deposit/withdrawal: 0 client reads via WriteBatch + FieldValue.increment!
                commitAtomicBatch()
            }

            if (alreadyExists) return Result.success(txCode)

            if (member.userId.isNotBlank()) {
                val actionText = if (type == "DEPOSIT") "সঞ্চয় জমা হয়েছে" else "সঞ্চয় উত্তোলন হয়েছে"
                runCatching {
                    sendNotificationInternal(
                        title = actionText,
                        message = "${BengaliFormatters.formatTaka(amount)} $actionText (${BengaliFormatters.paymentMethodLabel(paymentMethod)})। লেনদেন আইডি: $txCode",
                        targetType = "MEMBER",
                        targetUserId = member.userId,
                        targetMemberName = member.name,
                        category = "SAVINGS"
                    )
                }
            }

            writeActivityLog(
                action = if (type == "DEPOSIT") "SAVINGS_DEPOSIT" else "SAVINGS_WITHDRAWAL",
                entityType = "savings_transactions",
                entityId = txRef.id,
                details = "${member.name} (${member.memberCode}) - ${BengaliFormatters.txTypeLabel(type)}: ${BengaliFormatters.formatTaka(amount)} [$txCode]",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(txCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Loan Management & Repayments
    // -------------------------------------------------------------------------

    suspend fun createLoanApplication(
        member: Member,
        principalAmount: Double,
        interestRate: Double,
        durationMonths: Int,
        purpose: String,
        remarks: String,
        initialStatus: String = "PENDING",
        isAdminCreating: Boolean = false,
        docIdOverride: String? = null,
        clientMutationId: String = "",
        policyNumber: String = "",
        disbursementMethod: String = "CASH",
        disbursementReference: String = "",
        disbursementDate: String = "",
        endDate: String = "",
        disbursementRemarks: String = "",
        isOfflineReplay: Boolean = false,
        customLoanCode: String = ""
    ): Result<String> {
        var docPath = "loans"
        return try {
            val uid = requireUserId()
            require(member.id.isNotBlank()) { "সদস্য প্রোফাইল পাওয়া যায়নি। অনুগ্রহ করে রিফ্রেশ করে আবার চেষ্টা করুন।" }
            require(principalAmount > 0 && principalAmount <= 100_000_000) { "সঠিক ঋণের পরিমাণ লিখুন।" }
            require(interestRate in 0.0..100.0) { "সার্ভিস চার্জ ০ থেকে ১০০% এর মধ্যে হতে হবে।" }
            require(durationMonths in 1..120) { "মেয়াদ ১ থেকে ১২০ মাসের মধ্যে হতে হবে।" }
            require(purpose.trim().length in 2..200) { "ঋণের উদ্দেশ্য কমপক্ষে ২ অক্ষরের হতে হবে।" }

            val resolvedPolicyNo = if (isAdminCreating && policyNumber.isNotBlank()) {
                val cleanPol = policyNumber.trim().take(40)
                require(PhoneAndInputValidator.isValidCustomCode(cleanPol)) {
                    "সঠিক Policy Number লিখুন (৩-৪০ অক্ষর, শুধু ইংরেজি বর্ণ, সংখ্যা, '-' বা '_')।"
                }
                val conflict = hasFieldConflict("loans", "policyNumber", cleanPol, docIdOverride)
                require(!conflict) { "এই ঋণের Policy Number ($cleanPol) আগেই ব্যবহৃত হয়েছে।" }
                cleanPol
            } else {
                val basePol = member.policyNumber.trim()
                    .replace(Regex("[^A-Za-z0-9_-]"), "")
                    .take(35)
                if (basePol.length >= 3) {
                    "${basePol}-L${(10..99).random()}".take(40)
                } else {
                    BengaliFormatters.generateCode("LPOL").take(40)
                }
            }

            val totalPayable = ((principalAmount * (1.0 + interestRate / 100.0)) * 100.0).roundToLong() / 100.0
            require(totalPayable > 0) { "সঠিক ঋণের পরিমাণ লিখুন।" }
            val monthlyInstallment = ((totalPayable / durationMonths) * 100.0).roundToLong() / 100.0
            val finalStatus = if (isAdminCreating) initialStatus else "PENDING"
            val effectiveMemberUserId = (if (isAdminCreating) member.userId.ifBlank { uid } else uid).trim().take(128)
            val safeMemberName = member.name.trim().ifBlank { "সদস্য" }.take(100)
            val safeMemberCode = member.memberCode.trim().let { if (it.length >= 2) it else "BMAS-MEM" }.take(32)
            val loanCode = customLoanCode.trim().take(40).ifBlank { BengaliFormatters.generateCode("LN") }
            val cleanDocOverride = docIdOverride?.trim()?.takeIf { it.isNotBlank() }
            val loanRef = if (cleanDocOverride != null) {
                db.collection("loans").document(cleanDocOverride)
            } else {
                db.collection("loans").document()
            }
            docPath = loanRef.path

            val safeDisburseDate = disbursementDate.trim()
                .ifBlank { if (isAdminCreating && finalStatus == "ACTIVE") BengaliFormatters.todayIsoDate() else "" }
            val safeMethod = disbursementMethod.trim().ifBlank { "CASH" }.take(24)

            val payload = mutableMapOf<String, Any?>(
                "loanCode" to loanCode,
                "memberId" to member.id.trim(),
                "memberUserId" to effectiveMemberUserId,
                "memberName" to safeMemberName,
                "memberCode" to safeMemberCode,
                "principalAmount" to principalAmount,
                "interestRate" to interestRate,
                "durationMonths" to durationMonths.toLong(),
                "monthlyInstallment" to monthlyInstallment,
                "totalPayable" to totalPayable,
                "paidAmount" to 0.0,
                "remainingBalance" to totalPayable,
                "purpose" to purpose.trim().take(200),
                "remarks" to remarks.trim().take(300),
                "status" to finalStatus,
                "applicationDate" to BengaliFormatters.todayIsoDate(),
                "policyNumber" to resolvedPolicyNo,
                "disbursementMethod" to safeMethod,
                "disbursementReference" to disbursementReference.trim().take(100),
                "disbursementDate" to safeDisburseDate.take(24),
                "endDate" to endDate.trim().take(24),
                "disbursementRemarks" to disbursementRemarks.trim().take(300),
                "memberReceiptConfirmed" to false,
                "memberReceiptConfirmedAt" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isAdminCreating && finalStatus in listOf("APPROVED", "ACTIVE", "OVERDUE")) {
                payload["approvedBy"] = uid
            }
            if (clientMutationId.isNotBlank()) {
                payload["clientMutationId"] = clientMutationId.take(128)
            }

            if (cleanDocOverride != null) {
                val cachedExisting = runCatching { loanRef.get(Source.CACHE).await() }.getOrNull()
                if (cachedExisting != null && cachedExisting.exists()) return Result.success(loanCode)
            }
            if (isAdminCreating && finalStatus in listOf("ACTIVE", "OVERDUE")) {
                val memberRef = db.collection("members").document(member.id)
                suspend fun commitLoanBatch() {
                    val batch = db.batch()
                    batch.set(loanRef, payload.filterValues { it != null })
                    batch.update(
                        memberRef,
                        mapOf(
                            "totalLoanTaken" to FieldValue.increment(principalAmount),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.commit().await()
                }
                if (!isOfflineReplay || cleanDocOverride == null) {
                    commitLoanBatch()
                } else {
                    var alreadyExists = false
                    try {
                        db.runTransaction { tx ->
                            if (tx.get(loanRef).exists()) {
                                alreadyExists = true
                                return@runTransaction
                            }
                            val mSnap = tx.get(memberRef)
                            val curLoan = mSnap.getDouble("totalLoanTaken") ?: 0.0
                            tx.set(loanRef, payload.filterValues { it != null })
                            tx.update(
                                memberRef,
                                mapOf(
                                    "totalLoanTaken" to (curLoan + principalAmount),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }.await()
                        if (alreadyExists) return Result.success(loanCode)
                    } catch (txErr: Exception) {
                        if (isQuotaExceededError(txErr)) {
                            commitLoanBatch()
                        } else {
                            throw txErr
                        }
                    }
                }
            } else {
                loanRef.set(payload.filterValues { it != null }).await()
            }

            writeActivityLog(
                action = "LOAN_CREATED",
                entityType = "loans",
                entityId = loanRef.id,
                details = "$safeMemberName এর ঋণের আবেদন (${BengaliFormatters.formatTaka(principalAmount)}, $durationMonths মাস, পলিসি: $resolvedPolicyNo) [$loanCode]",
                actorRole = if (isAdminCreating) "SUPER_ADMIN" else "MEMBER"
            )
            Result.success(loanCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            val classified = classifyFirestoreError(e, "ঋণের আবেদন জমা দেওয়া যায়নি। আবার চেষ্টা করুন।")
            val friendly = when (classified.kind) {
                ClassifiedErrorKind.PERMISSION ->
                    IllegalStateException("ঋণের আবেদন সার্ভারে অনুমোদিত হয়নি। অনুগ্রহ করে তথ্য যাচাই করে আবার চেষ্টা করুন।", e)
                ClassifiedErrorKind.NETWORK,
                ClassifiedErrorKind.QUOTA_EXCEEDED ->
                    IllegalStateException(classified.userMessageBn, e)
                else -> e
            }
            Result.failure(friendly)
        }
    }

    suspend fun updateLoanStatus(
        loan: LoanRecord,
        newStatus: String,
        remarks: String,
        disbursementMethod: String = loan.disbursementMethod,
        disbursementReference: String = loan.disbursementReference,
        disbursementDate: String = loan.disbursementDate,
        endDate: String = loan.endDate,
        disbursementRemarks: String = loan.disbursementRemarks,
        policyNumber: String = loan.policyNumber
    ): Result<Unit> {
        val docPath = "loans/${loan.id}"
        return try {
            val adminUid = requireUserId()
            require(newStatus in SocietyConstants.LOAN_STATUSES) { "অবৈধ ঋণ স্ট্যাটাস।" }

            val cleanPolicy = policyNumber.trim().take(40)
            if (cleanPolicy.isNotBlank() && cleanPolicy != loan.policyNumber) {
                require(PhoneAndInputValidator.isValidCustomCode(cleanPolicy)) {
                    "সঠিক Policy Number লিখুন।"
                }
                val conflict = hasFieldConflict("loans", "policyNumber", cleanPolicy, loan.id)
                require(!conflict) {
                    "এই ঋণের Policy Number ($cleanPolicy) আগেই ব্যবহৃত হয়েছে।"
                }
            }

            val loanRef = db.collection("loans").document(loan.id)
            val memberRef = db.collection("members").document(loan.memberId)

            val resolvedDisburseDate = disbursementDate.trim()
                .ifBlank { if (newStatus == "ACTIVE" && loan.disbursementDate.isBlank()) BengaliFormatters.todayIsoDate() else loan.disbursementDate }

            val loanUpdates = mapOf(
                "status" to newStatus,
                "remarks" to remarks.trim().take(300),
                "approvedBy" to adminUid,
                "policyNumber" to cleanPolicy.ifBlank { loan.policyNumber },
                "disbursementMethod" to disbursementMethod.trim().ifBlank { "CASH" }.take(24),
                "disbursementReference" to disbursementReference.trim().take(100),
                "disbursementDate" to resolvedDisburseDate.take(24),
                "endDate" to endDate.trim().take(24),
                "disbursementRemarks" to disbursementRemarks.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            try {
                db.runTransaction { tx ->
                    val lSnap = tx.get(loanRef)
                    val oldStatus = lSnap.getString("status") ?: "PENDING"
                    val wasDisbursed = oldStatus in listOf("ACTIVE", "OVERDUE", "COMPLETED")
                    val willBeDisbursed = newStatus in listOf("ACTIVE", "OVERDUE", "COMPLETED")

                    if (!wasDisbursed && willBeDisbursed) {
                        val mSnap = tx.get(memberRef)
                        if (mSnap.exists()) {
                            val currentLoanTaken = mSnap.getDouble("totalLoanTaken") ?: 0.0
                            tx.update(
                                memberRef,
                                mapOf(
                                    "totalLoanTaken" to (currentLoanTaken + loan.principalAmount),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }

                    tx.update(loanRef, loanUpdates)
                }.await()
            } catch (txErr: Exception) {
                if (isQuotaExceededError(txErr)) {
                    val wasDisbursed = loan.status in listOf("ACTIVE", "OVERDUE", "COMPLETED")
                    val willBeDisbursed = newStatus in listOf("ACTIVE", "OVERDUE", "COMPLETED")
                    val batch = db.batch()
                    if (!wasDisbursed && willBeDisbursed && loan.memberId.isNotBlank()) {
                        batch.update(
                            memberRef,
                            mapOf(
                                "totalLoanTaken" to FieldValue.increment(loan.principalAmount),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    batch.update(loanRef, loanUpdates)
                    batch.commit().await()
                } else {
                    throw txErr
                }
            }

            if (loan.memberUserId.isNotBlank()) {
                runCatching {
                    sendNotificationInternal(
                        title = "ঋণ স্ট্যাটাস আপডেট (${loan.loanCode})",
                        message = "আপনার ${BengaliFormatters.formatTaka(loan.principalAmount)} ঋণের অবস্থা এখন '${BengaliFormatters.loanStatusLabel(newStatus)}'।" +
                            if (remarks.isNotBlank()) " মন্তব্য: ${remarks.trim()}" else "",
                        targetType = "MEMBER",
                        targetUserId = loan.memberUserId,
                        targetMemberName = loan.memberName,
                        category = "LOAN"
                    )
                }
            }

            writeActivityLog(
                action = "LOAN_STATUS_$newStatus",
                entityType = "loans",
                entityId = loan.id,
                details = "${loan.memberName} (${loan.loanCode}) এর ঋণ ${BengaliFormatters.loanStatusLabel(newStatus)} করা হয়েছে",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordLoanRepayment(
        loan: LoanRecord,
        amount: Double,
        paymentMethod: String,
        paymentDate: String,
        remarks: String,
        docIdOverride: String? = null,
        clientMutationId: String = "",
        customRepaymentCode: String = "",
        isOfflineReplay: Boolean = false
    ): Result<String> {
        var docPath = "loan_repayments"
        return try {
            val adminUid = requireUserId()
            require(amount > 0 && amount <= 100_000_000) { "সঠিক কিস্তির পরিমাণ লিখুন।" }
            require(paymentMethod in SocietyConstants.PAYMENT_METHODS) { "অবৈধ পেমেন্ট মাধ্যম।" }
            if (!isOfflineReplay && loan.totalPayable > 0.0 && amount > loan.remainingBalance + 1.0) {
                throw IllegalStateException("বকেয়া পরিমাণের (${BengaliFormatters.formatTaka(loan.remainingBalance)}) বেশি পরিশোধ করা যাবে না।")
            }

            val repCode = if (customRepaymentCode.isNotBlank()) {
                val clean = customRepaymentCode.trim()
                require(PhoneAndInputValidator.isValidCustomCode(clean)) {
                    "সঠিক Loan Payment ID লিখুন (৩-৪০ অক্ষর, শুধু ইংরেজি বর্ণ, সংখ্যা, '-' বা '_')।"
                }
                val conflict = hasFieldConflict("loan_repayments", "repaymentCode", clean, docIdOverride)
                require(!conflict) { "এই Loan Payment ID ($clean) আগেই ব্যবহৃত হয়েছে।" }
                clean
            } else {
                BengaliFormatters.generateCode("LPY")
            }

            val receiptNo = BengaliFormatters.generateCode("RCP")
            val cleanDocOverride = docIdOverride?.trim()?.takeIf { it.isNotBlank() }
            val repRef = if (cleanDocOverride != null) {
                db.collection("loan_repayments").document(cleanDocOverride)
            } else {
                db.collection("loan_repayments").document()
            }
            val loanRef = db.collection("loans").document(loan.id)
            val memberRef = db.collection("members").document(loan.memberId)
            docPath = repRef.path
            val actorName = currentActorName().take(100).ifBlank { "সুপার এডমিন" }

            fun buildRepaymentPayload(policyNo: String): Map<String, Any> {
                val payload = mutableMapOf<String, Any>(
                    "repaymentCode" to repCode,
                    "loanId" to loan.id,
                    "memberId" to loan.memberId,
                    "memberUserId" to loan.memberUserId,
                    "memberName" to loan.memberName.take(100),
                    "amount" to amount,
                    "paymentMethod" to paymentMethod,
                    "paymentDate" to paymentDate.ifBlank { BengaliFormatters.todayIsoDate() },
                    "remarks" to remarks.trim().take(250),
                    "recordedBy" to adminUid,
                    "receiptNumber" to receiptNo,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                if (policyNo.isNotBlank()) {
                    payload["policyNumber"] = policyNo
                }
                if (clientMutationId.isNotBlank()) {
                    payload["clientMutationId"] = clientMutationId.take(128)
                }
                return payload
            }

            val receiptPayload = mapOf(
                "receiptNumber" to receiptNo,
                "memberId" to loan.memberId,
                "memberUserId" to loan.memberUserId,
                "memberName" to loan.memberName.take(100),
                "memberCode" to loan.memberCode.take(32).ifBlank { "MEM" },
                "category" to "LOAN_INSTALLMENT",
                "transactionId" to repCode,
                "paymentMethod" to paymentMethod,
                "amount" to amount,
                "approvedByAdminName" to actorName,
                "status" to "CONFIRMED",
                "notes" to "ঋণ (${loan.loanCode}) কিস্তি পরিশোধ${if (remarks.isNotBlank()) " — ${remarks.trim()}" else ""}".take(300),
                "issuedAtText" to BengaliFormatters.currentIsoDateTime(),
                "createdAt" to FieldValue.serverTimestamp()
            )

            suspend fun commitRepaymentBatch() {
                val totalPay = loan.totalPayable.coerceAtLeast(loan.paidAmount + amount)
                val newPaid = (loan.paidAmount + amount).coerceAtMost(totalPay)
                val newRemaining = (totalPay - newPaid).coerceAtLeast(0.0)
                val newStatus = if (newRemaining <= 0.5) "COMPLETED" else "ACTIVE"
                val batch = db.batch()
                batch.set(repRef, buildRepaymentPayload(loan.policyNumber))
                batch.update(
                    loanRef,
                    mapOf(
                        "paidAmount" to newPaid,
                        "remainingBalance" to newRemaining,
                        "status" to newStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (loan.memberId.isNotBlank()) {
                    batch.update(
                        memberRef,
                        mapOf(
                            "totalLoanRepaid" to FieldValue.increment(amount),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.set(db.collection("e_receipts").document(receiptNo), receiptPayload)
                batch.commit().await()
            }

            if (cleanDocOverride != null) {
                val cachedExisting = runCatching { repRef.get(Source.CACHE).await() }.getOrNull()
                if (cachedExisting != null && cachedExisting.exists()) return Result.success(repCode)
            }

            var alreadyExists = false
            if (!isOfflineReplay) {
                // Live online repayment uses 0-read WriteBatch + FieldValue.increment
                commitRepaymentBatch()
            } else {
                try {
                    db.runTransaction { tx ->
                        if (cleanDocOverride != null && tx.get(repRef).exists()) {
                            alreadyExists = true
                            return@runTransaction
                        }
                        val loanSnap = tx.get(loanRef)
                        if (!loanSnap.exists()) throw IllegalStateException("ঋণের তথ্য পাওয়া যায়নি।")
                        val curPaid = loanSnap.getDouble("paidAmount") ?: 0.0
                        val totalPayable = loanSnap.getDouble("totalPayable") ?: loan.totalPayable
                        val curRemaining = (totalPayable - curPaid).coerceAtLeast(0.0)
                        if (amount > curRemaining + 1.0) {
                            throw IllegalStateException("বকেয়া পরিমাণের (${BengaliFormatters.formatTaka(curRemaining)}) বেশি পরিশোধ করা যাবে না।")
                        }

                        val newPaid = (curPaid + amount).coerceAtMost(totalPayable)
                        val newRemaining = (totalPayable - newPaid).coerceAtLeast(0.0)
                        val newStatus = if (newRemaining <= 0.5) "COMPLETED" else "ACTIVE"

                        val memberSnap = tx.get(memberRef)
                        val currentRepaid = if (memberSnap.exists()) memberSnap.getDouble("totalLoanRepaid") ?: 0.0 else 0.0
                        val policyNo = loanSnap.getString("policyNumber").orEmpty().ifBlank { loan.policyNumber }

                        tx.set(repRef, buildRepaymentPayload(policyNo))
                        tx.update(
                            loanRef,
                            mapOf(
                                "paidAmount" to newPaid,
                                "remainingBalance" to newRemaining,
                                "status" to newStatus,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        if (memberSnap.exists()) {
                            tx.update(
                                memberRef,
                                mapOf(
                                    "totalLoanRepaid" to (currentRepaid + amount),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        tx.set(db.collection("e_receipts").document(receiptNo), receiptPayload)
                    }.await()
                } catch (txErr: Exception) {
                    if (isQuotaExceededError(txErr)) {
                        commitRepaymentBatch()
                    } else {
                        throw txErr
                    }
                }
            }

            if (alreadyExists) return Result.success(repCode)

            if (loan.memberUserId.isNotBlank()) {
                runCatching {
                    sendNotificationInternal(
                        title = "ঋণের কিস্তি জমা হয়েছে",
                        message = "${loan.loanCode} ঋণের বিপরীতে ${BengaliFormatters.formatTaka(amount)} পরিশোধ গৃহীত হয়েছে। রসিদ: $receiptNo ($repCode)",
                        targetType = "MEMBER",
                        targetUserId = loan.memberUserId,
                        targetMemberName = loan.memberName,
                        category = "LOAN"
                    )
                }
            }

            writeActivityLog(
                action = "LOAN_REPAYMENT",
                entityType = "loan_repayments",
                entityId = repRef.id,
                details = "${loan.memberName} এর ঋণ (${loan.loanCode}) কিস্তি পরিশোধ: ${BengaliFormatters.formatTaka(amount)} [$repCode]",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(repCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Income & Expense Management
    // -------------------------------------------------------------------------

    suspend fun addExpense(
        category: String,
        amount: Double,
        expenseDate: String,
        description: String
    ): Result<String> = addIncomeOrExpense(
        entryType = "EXPENSE",
        category = category,
        source = "",
        amount = amount,
        entryDate = expenseDate,
        description = description
    )

    suspend fun addIncomeOrExpense(
        entryType: String,
        category: String,
        source: String,
        amount: Double,
        entryDate: String,
        description: String,
        docIdOverride: String? = null,
        clientMutationId: String = ""
    ): Result<String> {
        var docPath = "expenses"
        return try {
            val adminUid = requireUserId()
            val safeEntryType = if (entryType.equals("INCOME", ignoreCase = true)) "INCOME" else "EXPENSE"
            val allowedCategories = if (safeEntryType == "INCOME") {
                SocietyConstants.INCOME_CATEGORIES
            } else {
                SocietyConstants.EXPENSE_CATEGORIES
            }
            require(category in allowedCategories) { "অবৈধ খাত নির্বাচিত হয়েছে।" }
            require(amount > 0 && amount <= 100_000_000) { "সঠিক টাকার পরিমাণ লিখুন।" }
            require(description.trim().length in 2..300) { "বিবরণ কমপক্ষে ২ অক্ষরের হতে হবে।" }

            val expCode = BengaliFormatters.generateCode(if (safeEntryType == "INCOME") "INC" else "EXP")
            val docRef = if (!docIdOverride.isNullOrBlank()) {
                db.collection("expenses").document(docIdOverride.trim())
            } else {
                db.collection("expenses").document()
            }
            docPath = docRef.path

            if (!docIdOverride.isNullOrBlank() && docRef.get().await().exists()) {
                return Result.success(expCode)
            }

            val payload = mutableMapOf<String, Any>(
                "expenseCode" to expCode,
                "category" to category,
                "entryType" to safeEntryType,
                "source" to source.trim().take(120),
                "amount" to amount,
                "expenseDate" to entryDate.ifBlank { BengaliFormatters.todayIsoDate() },
                "description" to description.trim().take(300),
                "recordedBy" to adminUid,
                "recordedByName" to currentActorName().take(100),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (clientMutationId.isNotBlank()) {
                payload["clientMutationId"] = clientMutationId.take(128)
            }

            docRef.set(payload).await()

            val actionLabel = if (safeEntryType == "INCOME") "আয় যোগ হয়েছে" else "খরচ যোগ হয়েছে"
            writeActivityLog(
                action = if (safeEntryType == "INCOME") "INCOME_ADDED" else "EXPENSE_ADDED",
                entityType = "expenses",
                entityId = docRef.id,
                details = "$actionLabel (${BengaliFormatters.expenseCategoryLabel(category)}): ${BengaliFormatters.formatTaka(amount)} - ${description.trim()}",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(expCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(expense: Expense): Result<Unit> {
        val docPath = "expenses/${expense.id}"
        return try {
            requireUserId()
            db.collection("expenses").document(expense.id).delete().await()
            writeActivityLog(
                action = "EXPENSE_DELETED",
                entityType = "expenses",
                entityId = expense.id,
                details = "খরচ মুছে ফেলা হয়েছে: ${expense.expenseCode} (${BengaliFormatters.formatTaka(expense.amount)})",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Member Requests Management
    // -------------------------------------------------------------------------

    suspend fun submitMemberRequest(
        member: Member,
        requestType: String,
        amount: Double,
        durationMonths: Int,
        reason: String
    ): Result<String> {
        var docPath = "member_requests"
        return try {
            val uid = requireUserId()
            require(member.id.isNotBlank()) { "সদস্য প্রোফাইল পাওয়া যায়নি। অনুগ্রহ করে রিফ্রেশ করে আবার চেষ্টা করুন।" }
            require(requestType in SocietyConstants.REQUEST_TYPES) { "অবৈধ আবেদনের ধরন।" }
            require(reason.trim().length in 2..400) { "আবেদনের বিবরণ কমপক্ষে ২ অক্ষরের হতে হবে।" }
            if (requestType == "LOAN" || requestType == "WITHDRAWAL") {
                require(amount > 0) { "সঠিক টাকার পরিমাণ লিখুন।" }
            }
            if (requestType == "WITHDRAWAL" && amount > member.totalSavings) {
                throw IllegalArgumentException("আপনার বর্তমান সঞ্চয় ব্যালেন্সের (${BengaliFormatters.formatTaka(member.totalSavings)}) বেশি উত্তোলনের আবেদন করা যাবে না।")
            }

            val reqCode = BengaliFormatters.generateCode("REQ")
            val docRef = db.collection("member_requests").document()
            docPath = docRef.path
            val safeMemberName = member.name.trim().ifBlank { "সদস্য" }.take(100)
            val safeMemberCode = member.memberCode.trim().let { if (it.length >= 2) it else "BMAS-MEM" }.take(32)

            docRef.set(
                mapOf(
                    "requestCode" to reqCode,
                    "memberId" to member.id.trim(),
                    "memberUserId" to uid,
                    "memberName" to safeMemberName,
                    "memberCode" to safeMemberCode,
                    "requestType" to requestType,
                    "amount" to amount.coerceAtLeast(0.0),
                    "durationMonths" to durationMonths.coerceIn(0, 120).toLong(),
                    "reason" to reason.trim().take(400),
                    "status" to "PENDING",
                    "adminComment" to "",
                    "requestDate" to BengaliFormatters.todayIsoDate(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            writeActivityLog(
                action = "MEMBER_REQUEST_SUBMITTED",
                entityType = "member_requests",
                entityId = docRef.id,
                details = "$safeMemberName একটি ${BengaliFormatters.requestTypeLabel(requestType)} জমা দিয়েছেন ($reqCode)",
                actorRole = "MEMBER"
            )
            Result.success(reqCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            val friendly = when ((e as? com.google.firebase.firestore.FirebaseFirestoreException)?.code) {
                com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    IllegalStateException("আবেদন সার্ভারে অনুমোদিত হয়নি। অনুগ্রহ করে তথ্য যাচাই করে আবার চেষ্টা করুন।", e)
                com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAVAILABLE ->
                    IllegalStateException("ইন্টারনেট সংযোগের সমস্যার কারণে আবেদন জমা হয়নি। আবার চেষ্টা করুন।", e)
                else -> e
            }
            Result.failure(friendly)
        }
    }

    suspend fun reviewMemberRequest(
        request: MemberRequest,
        approve: Boolean,
        adminComment: String,
        defaultInterestRate: Double,
        autoSyncFinancial: Boolean = true
    ): Result<Unit> {
        val docPath = "member_requests/${request.id}"
        return try {
            val adminUid = requireUserId()
            val newStatus = if (approve) "APPROVED" else "REJECTED"

            // If approved WITHDRAWAL and autoSyncFinancial, process atomic savings deduction first
            if (approve && autoSyncFinancial && request.requestType == "WITHDRAWAL" && request.amount > 0) {
                val memberSnap = db.collection("members").document(request.memberId).get().await()
                val member = memberSnap.toObject(Member::class.java, estimate)
                    ?: throw IllegalStateException("সদস্য পাওয়া যায়নি।")
                recordSavingsTransaction(
                    member = member,
                    type = "WITHDRAWAL",
                    amount = request.amount,
                    paymentMethod = "CASH",
                    depositDate = BengaliFormatters.todayIsoDate(),
                    description = "আবেদন অনুমোদন (${request.requestCode}): ${request.reason}"
                ).getOrThrow()
            }

            // If approved LOAN and autoSyncFinancial, create an APPROVED loan record
            if (approve && autoSyncFinancial && request.requestType == "LOAN" && request.amount > 0) {
                val memberSnap = db.collection("members").document(request.memberId).get().await()
                val member = memberSnap.toObject(Member::class.java, estimate)
                    ?: throw IllegalStateException("সদস্য পাওয়া যায়নি।")
                createLoanApplication(
                    member = member,
                    principalAmount = request.amount,
                    interestRate = defaultInterestRate,
                    durationMonths = request.durationMonths.toInt().coerceAtLeast(1),
                    purpose = request.reason,
                    remarks = "সদস্য আবেদন ${request.requestCode} থেকে অনুমোদিত। $adminComment",
                    initialStatus = "APPROVED",
                    isAdminCreating = true
                ).getOrThrow()
            }

            db.collection("member_requests").document(request.id).update(
                mapOf(
                    "status" to newStatus,
                    "adminComment" to adminComment.trim().take(300),
                    "reviewedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (request.memberUserId.isNotBlank()) {
                sendNotificationInternal(
                    title = "আবেদন ${BengaliFormatters.requestStatusLabel(newStatus)} (${request.requestCode})",
                    message = "আপনার ${BengaliFormatters.requestTypeLabel(request.requestType)} ${BengaliFormatters.requestStatusLabel(newStatus)} করা হয়েছে।" +
                        if (adminComment.isNotBlank()) " মন্তব্য: ${adminComment.trim()}" else "",
                    targetType = "MEMBER",
                    targetUserId = request.memberUserId,
                    targetMemberName = request.memberName,
                    category = "REQUEST_UPDATE"
                )
            }

            writeActivityLog(
                action = if (approve) "REQUEST_APPROVED" else "REQUEST_REJECTED",
                entityType = "member_requests",
                entityId = request.id,
                details = "${request.memberName} এর ${BengaliFormatters.requestTypeLabel(request.requestType)} (${request.requestCode}) ${BengaliFormatters.requestStatusLabel(newStatus)}",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Notifications & Announcements
    // -------------------------------------------------------------------------

    suspend fun sendNotification(
        title: String,
        message: String,
        targetType: String,
        targetUserId: String,
        targetMemberName: String,
        category: String = "ANNOUNCEMENT"
    ): Result<Unit> {
        var docPath = "notifications"
        return try {
            require(title.trim().length in 2..150) { "শিরোনাম ২ থেকে ১৫০ অক্ষরের মধ্যে হতে হবে।" }
            require(message.trim().length in 2..1000) { "বার্তা কমপক্ষে ২ অক্ষরের হতে হবে।" }
            docPath = sendNotificationInternal(title, message, targetType, targetUserId, targetMemberName, category)
            writeActivityLog(
                action = "NOTIFICATION_SENT",
                entityType = "notifications",
                entityId = docPath.substringAfterLast("/"),
                details = "নোটিফিকেশন পাঠানো হয়েছে ($targetMemberName): ${title.trim()}",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    internal suspend fun sendNotificationInternal(
        title: String,
        message: String,
        targetType: String,
        targetUserId: String,
        targetMemberName: String,
        category: String,
        deepLinkType: String = "",
        deepLinkId: String = ""
    ): String {
        val adminUid = requireUserId()
        val docRef = db.collection("notifications").document()
        val payload = mutableMapOf<String, Any>(
            "title" to title.trim().take(150),
            "message" to message.trim().take(1000),
            "targetType" to targetType,
            "targetUserId" to targetUserId.ifBlank { "ALL" },
            "targetMemberName" to targetMemberName.take(100),
            "category" to category,
            "readByUids" to emptyList<String>(),
            "createdBy" to adminUid,
            "createdByName" to currentActorName().take(100),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val cleanDlType = deepLinkType.trim().take(40)
        val cleanDlId = deepLinkId.trim().take(128)
        if (cleanDlType.isNotBlank()) payload["deepLinkType"] = cleanDlType
        if (cleanDlId.isNotBlank()) payload["deepLinkId"] = cleanDlId
        docRef.set(payload).await()
        return docRef.path
    }

    suspend fun markNotificationAsRead(notificationId: String): Result<Unit> {
        val docPath = "notifications/$notificationId"
        return try {
            val uid = requireUserId()
            db.collection("notifications").document(notificationId).update(
                mapOf(
                    "readByUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteNotification(notificationId: String): Result<Unit> {
        val docPath = "notifications/$notificationId"
        return try {
            requireUserId()
            db.collection("notifications").document(notificationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Recent Updates Section
    // -------------------------------------------------------------------------

    suspend fun createUpdate(
        title: String,
        content: String,
        category: String,
        published: Boolean,
        imageUrl: String? = null,
        storagePath: String? = null
    ): Result<Unit> {
        var docPath = "updates"
        return try {
            val adminUid = requireUserId()
            require(title.trim().length in 2..150) { "আপডেটের শিরোনাম ২ থেকে ১৫০ অক্ষরের হতে হবে।" }
            require(content.trim().length in 2..1500) { "আপডেটের বিবরণ কমপক্ষে ২ অক্ষরের হতে হবে।" }
            require(category in SocietyConstants.UPDATE_CATEGORIES) { "অবৈধ ক্যাটাগরি।" }

            val docRef = db.collection("updates").document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "title" to title.trim().take(150),
                "content" to content.trim().take(1500),
                "category" to category,
                "published" to published,
                "authorId" to adminUid,
                "authorName" to currentActorName().take(100),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!imageUrl.isNullOrBlank()) {
                payload["imageUrl"] = imageUrl.take(140_000)
            }
            if (!storagePath.isNullOrBlank()) {
                payload["storagePath"] = storagePath.take(300)
            }
            docRef.set(payload).await()

            writeActivityLog(
                action = "UPDATE_CREATED",
                entityType = "updates",
                entityId = docRef.id,
                details = "নতুন আপডেট প্রকাশিত হয়েছে: ${title.trim()}",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun editUpdate(
        updateId: String,
        title: String,
        content: String,
        category: String,
        published: Boolean,
        imageUrl: String? = null,
        storagePath: String? = null,
        updateImageFields: Boolean = false
    ): Result<Unit> {
        val docPath = "updates/$updateId"
        return try {
            requireUserId()
            require(title.trim().length in 2..150) { "শিরোনাম ২ থেকে ১৫০ অক্ষরের হতে হবে।" }
            require(content.trim().length in 2..1500) { "বিবরণ কমপক্ষে ২ অক্ষরের হতে হবে।" }

            val updates = mutableMapOf<String, Any?>(
                "title" to title.trim().take(150),
                "content" to content.trim().take(1500),
                "category" to category,
                "published" to published,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (updateImageFields) {
                updates["imageUrl"] = imageUrl?.takeIf { it.isNotBlank() }?.take(140_000)
                updates["storagePath"] = storagePath?.takeIf { it.isNotBlank() }?.take(300)
            }

            db.collection("updates").document(updateId).update(updates).await()

            writeActivityLog(
                action = "UPDATE_EDITED",
                entityType = "updates",
                entityId = updateId,
                details = "আপডেট সম্পাদনা করা হয়েছে: ${title.trim()}",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteUpdate(updateId: String, title: String): Result<Unit> {
        val docPath = "updates/$updateId"
        return try {
            requireUserId()
            db.collection("updates").document(updateId).delete().await()
            writeActivityLog(
                action = "UPDATE_DELETED",
                entityType = "updates",
                entityId = updateId,
                details = "আপডেট মুছে ফেলা হয়েছে: $title",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Society Settings (Super Admin Only)
    // -------------------------------------------------------------------------

    suspend fun saveSocietySettings(settings: SocietySettings): Result<Unit> {
        val docPath = "society_settings/general"
        return try {
            val adminUid = requireUserId()
            require(settings.societyNameBn.trim().length in 2..120) { "বাংলা নাম সঠিক নয়।" }
            require(settings.societyNameEn.trim().length in 2..120) { "ইংরেজি নাম সঠিক নয়।" }
            require(settings.defaultInterestRate in 0.0..100.0) { "সার্ভিস চার্জ ০-১০০% এর মধ্যে হতে হবে।" }

            val cleanLogo = settings.logoUri.trim().take(140_000)
            val cleanHistory = settings.logoHistory.map { it.trim().take(140_000) }
                .filter { it.isNotBlank() }
                .distinct()
                .take(10)
            val cleanPreset = settings.iconPreset.trim().ifBlank { "DEFAULT" }.take(40)
            val cleanTagline = settings.appTaglineBn.trim().take(160)
            val cleanAdminPayPhone = settings.adminMobileBankingNumber.trim().take(30)
            val serializedBankAccounts = settings.bankDepositAccounts.take(12).map { acc ->
                mapOf(
                    "bankName" to acc.bankName.trim().take(100),
                    "accountHolderName" to acc.accountHolderName.trim().take(100),
                    "accountNumber" to acc.accountNumber.trim().take(50),
                    "branchName" to acc.branchName.trim().take(100),
                    "routingNumber" to acc.routingNumber.trim().take(40),
                    "accountType" to acc.accountType.trim().ifBlank { "CURRENT" }.take(24),
                    "active" to acc.active
                )
            }
            val cleanNotifPrefs = SocietyConstants.DEFAULT_ADMIN_NOTIFICATION_PREFS.mapValues { (k, def) ->
                settings.adminNotificationPrefs[k] ?: def
            }

            val cleanCalcRate1 = settings.savingsProfitRatePrimary.coerceIn(0.0, 200.0)
            val cleanCalcRate2 = settings.savingsProfitRateSecondary.coerceIn(0.0, 200.0)
            val cleanCalcRuleNote = settings.savingsCalculatorRuleNote.trim().take(400)

            val docRef = db.collection("society_settings").document("general")
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "societyNameBn" to settings.societyNameBn.trim(),
                        "societyNameEn" to settings.societyNameEn.trim(),
                        "logoUri" to cleanLogo,
                        "logoHistory" to cleanHistory,
                        "iconPreset" to cleanPreset,
                        "appTaglineBn" to cleanTagline,
                        "contactPhone" to settings.contactPhone.trim().take(40),
                        "contactEmail" to settings.contactEmail.trim().take(120),
                        "address" to settings.address.trim().take(250),
                        "currencyCode" to settings.currencyCode.trim().ifBlank { "BDT" }.take(10),
                        "currencySymbol" to settings.currencySymbol.trim().ifBlank { "৳" }.take(5),
                        "defaultInterestRate" to settings.defaultInterestRate,
                        "monthlySavingsTarget" to settings.monthlySavingsTarget.coerceAtLeast(0.0),
                        "allowMemberLoanRequests" to settings.allowMemberLoanRequests,
                        "allowMemberWithdrawals" to settings.allowMemberWithdrawals,
                        "memberHomepageEnabled" to settings.memberHomepageEnabled,
                        "mediaCommentsEnabled" to settings.mediaCommentsEnabled,
                        "adminMobileBankingNumber" to cleanAdminPayPhone,
                        "bkashEnabled" to settings.bkashEnabled,
                        "nagadEnabled" to settings.nagadEnabled,
                        "rocketEnabled" to settings.rocketEnabled,
                        "bankDepositEnabled" to settings.bankDepositEnabled,
                        "bankDepositAccounts" to serializedBankAccounts,
                        "adminNotificationPrefs" to cleanNotifPrefs,
                        "adminOnlineNotificationEnabled" to settings.adminOnlineNotificationEnabled,
                        "adminSmsNotificationEnabled" to settings.adminSmsNotificationEnabled,
                        "memberAutoSmsEnabled" to settings.memberAutoSmsEnabled,
                        "savingsProfitRatePrimary" to cleanCalcRate1,
                        "savingsProfitRateSecondary" to cleanCalcRate2,
                        "savingsCalculatorRuleNote" to cleanCalcRuleNote,
                        "memberCallEnabled" to settings.memberCallEnabled,
                        "memberDirectChatEnabled" to settings.memberDirectChatEnabled,
                        "adminContactHoursNote" to settings.adminContactHoursNote.trim().take(200),
                        "onlineCallEnabled" to settings.onlineCallEnabled,
                        "turnServerUrl" to settings.turnServerUrl.trim().take(300),
                        "turnUsername" to settings.turnUsername.trim().take(120),
                        "turnPassword" to settings.turnPassword.trim().take(120),
                        "updatedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "societyNameBn" to settings.societyNameBn.trim(),
                        "societyNameEn" to settings.societyNameEn.trim(),
                        "logoUri" to cleanLogo,
                        "logoHistory" to cleanHistory,
                        "iconPreset" to cleanPreset,
                        "appTaglineBn" to cleanTagline,
                        "contactPhone" to settings.contactPhone.trim().take(40),
                        "contactEmail" to settings.contactEmail.trim().take(120),
                        "address" to settings.address.trim().take(250),
                        "currencyCode" to settings.currencyCode.trim().ifBlank { "BDT" }.take(10),
                        "currencySymbol" to settings.currencySymbol.trim().ifBlank { "৳" }.take(5),
                        "defaultInterestRate" to settings.defaultInterestRate,
                        "monthlySavingsTarget" to settings.monthlySavingsTarget.coerceAtLeast(0.0),
                        "allowMemberLoanRequests" to settings.allowMemberLoanRequests,
                        "allowMemberWithdrawals" to settings.allowMemberWithdrawals,
                        "memberHomepageEnabled" to settings.memberHomepageEnabled,
                        "mediaCommentsEnabled" to settings.mediaCommentsEnabled,
                        "adminMobileBankingNumber" to cleanAdminPayPhone,
                        "bkashEnabled" to settings.bkashEnabled,
                        "nagadEnabled" to settings.nagadEnabled,
                        "rocketEnabled" to settings.rocketEnabled,
                        "bankDepositEnabled" to settings.bankDepositEnabled,
                        "bankDepositAccounts" to serializedBankAccounts,
                        "adminNotificationPrefs" to cleanNotifPrefs,
                        "adminOnlineNotificationEnabled" to settings.adminOnlineNotificationEnabled,
                        "adminSmsNotificationEnabled" to settings.adminSmsNotificationEnabled,
                        "memberAutoSmsEnabled" to settings.memberAutoSmsEnabled,
                        "savingsProfitRatePrimary" to cleanCalcRate1,
                        "savingsProfitRateSecondary" to cleanCalcRate2,
                        "savingsCalculatorRuleNote" to cleanCalcRuleNote,
                        "memberCallEnabled" to settings.memberCallEnabled,
                        "memberDirectChatEnabled" to settings.memberDirectChatEnabled,
                        "adminContactHoursNote" to settings.adminContactHoursNote.trim().take(200),
                        "onlineCallEnabled" to settings.onlineCallEnabled,
                        "turnServerUrl" to settings.turnServerUrl.trim().take(300),
                        "turnUsername" to settings.turnUsername.trim().take(120),
                        "turnPassword" to settings.turnPassword.trim().take(120),
                        "updatedBy" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            writeActivityLog(
                action = "SETTINGS_UPDATED",
                entityType = "society_settings",
                entityId = "general",
                details = "সমিতির অ্যাপ্লিকেশন সেটিংস ও ব্র্যান্ডিং হালনাগাদ করা হয়েছে",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveBrandingSettings(
        currentSettings: SocietySettings,
        societyNameBn: String,
        societyNameEn: String,
        appTaglineBn: String,
        logoUri: String,
        iconPreset: String
    ): Result<Unit> {
        val cleanLogo = logoUri.trim().take(140_000)
        val mergedHistory = buildList {
            if (cleanLogo.isNotBlank()) add(cleanLogo)
            currentSettings.logoHistory.forEach { if (it.isNotBlank() && it != cleanLogo) add(it) }
        }.take(10)
        return saveSocietySettings(
            currentSettings.copy(
                societyNameBn = societyNameBn.trim(),
                societyNameEn = societyNameEn.trim(),
                appTaglineBn = appTaglineBn.trim(),
                logoUri = cleanLogo,
                logoHistory = mergedHistory,
                iconPreset = iconPreset.trim().ifBlank { "DEFAULT" }
            )
        )
    }

    // -------------------------------------------------------------------------
    // FDR (Fixed Deposit Receipt) Management
    // -------------------------------------------------------------------------

    suspend fun createFdrAccount(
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
    ): Result<String> {
        var docPath = "fdr_accounts"
        return try {
            val adminUid = requireUserId()
            val cleanAccountNo = fdrAccountNumber.trim().uppercase()
            require(cleanAccountNo.length in 4..40 && Regex("^[A-Z0-9_\\-]+$").matches(cleanAccountNo)) {
                "সঠিক ইউনিক এফডিআর অ্যাকাউন্ট নম্বর প্রয়োজন।"
            }
            require(depositAmount > 0.0 && depositAmount <= 500_000_000.0) {
                "সঠিক জমার পরিমাণ লিখুন।"
            }
            require(durationMonths in 1..240) {
                "মেয়াদ ১ থেকে ২৪০ মাসের মধ্যে হতে হবে।"
            }
            require(annualInterestRate in 0.0..100.0) {
                "বার্ষিক মুনাফার হার ০ থেকে ১০০% এর মধ্যে হতে হবে।"
            }
            require(profitCalculationMethod in SocietyConstants.FDR_PROFIT_METHODS) {
                "অবৈধ মুনাফা গণনা পদ্ধতি।"
            }
            require(paymentMethod in SocietyConstants.PAYMENT_METHODS) {
                "অবৈধ পেমেন্ট মাধ্যম।"
            }
            val safeOpeningDate = openingDate.trim().ifBlank { BengaliFormatters.todayIsoDate() }
            require(FdrCalculator.isValidIsoDate(safeOpeningDate)) {
                "খোলার তারিখ YYYY-MM-DD ফরম্যাটে হতে হবে।"
            }
            val safeMaturityDate = maturityDate.trim().ifBlank {
                FdrCalculator.calculateMaturityDate(safeOpeningDate, durationMonths)
            }
            require(FdrCalculator.isValidIsoDate(safeMaturityDate) && safeMaturityDate >= safeOpeningDate) {
                "মেয়াদপূর্তির তারিখ খোলার তারিখের সমান বা পরের হতে হবে।"
            }

            val calc = FdrCalculator.calculate(
                depositAmount = depositAmount,
                annualInterestRate = annualInterestRate,
                durationMonths = durationMonths,
                method = profitCalculationMethod
            )
            val initialStatus = if (safeMaturityDate <= BengaliFormatters.todayIsoDate()) "MATURED" else "ACTIVE"

            val fdrRef = db.collection("fdr_accounts").document(cleanAccountNo)
            val memberRef = db.collection("members").document(member.id)
            docPath = fdrRef.path

            val payload = mapOf(
                "fdrAccountNumber" to cleanAccountNo,
                "memberId" to member.id,
                "memberUserId" to member.userId,
                "memberCode" to member.memberCode.take(32),
                "memberName" to member.name.take(100),
                "depositAmount" to calc.depositAmount,
                "openingDate" to safeOpeningDate,
                "maturityDate" to safeMaturityDate,
                "durationMonths" to durationMonths.toLong(),
                "annualInterestRate" to annualInterestRate,
                "profitCalculationMethod" to profitCalculationMethod,
                "expectedProfit" to calc.expectedProfit,
                "maturityAmount" to calc.maturityAmount,
                "paymentMethod" to paymentMethod,
                "notes" to notes.trim().take(400),
                "status" to initialStatus,
                "closureRemarks" to "",
                "createdBy" to adminUid,
                "createdByName" to currentActorName().take(100),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.runTransaction { tx ->
                val memberSnap = tx.get(memberRef)
                if (!memberSnap.exists()) {
                    throw IllegalStateException("নির্বাচিত সদস্য পাওয়া যায়নি।")
                }
                val existingFdr = tx.get(fdrRef)
                if (existingFdr.exists()) {
                    throw IllegalStateException("এই এফডিআর নম্বরটি ($cleanAccountNo) ইতিমধ্যে ব্যবহৃত হয়েছে। নতুন নম্বর তৈরি করে চেষ্টা করুন।")
                }
                tx.set(fdrRef, payload)
            }.await()

            if (member.userId.isNotBlank()) {
                sendNotificationInternal(
                    title = "নতুন এফডিআর (FDR) অ্যাকাউন্ট খোলা হয়েছে",
                    message = "আপনার নামে এফডিআর ($cleanAccountNo) খোলা হয়েছে। জমা: ${BengaliFormatters.formatTaka(calc.depositAmount)}, মেয়াদপূর্তি: ${BengaliFormatters.formatIsoDateBn(safeMaturityDate)}, প্রাপ্য মোট: ${BengaliFormatters.formatTaka(calc.maturityAmount)}।",
                    targetType = "MEMBER",
                    targetUserId = member.userId,
                    targetMemberName = member.name,
                    category = "FDR"
                )
            }

            writeActivityLog(
                action = "FDR_CREATED",
                entityType = "fdr_accounts",
                entityId = cleanAccountNo,
                details = "${member.name} (${member.memberCode}) এর জন্য এফডিআর তৈরি: ${BengaliFormatters.formatTaka(calc.depositAmount)} ($durationMonths মাস, ${BengaliFormatters.formatPercentBn(annualInterestRate)}) [$cleanAccountNo]",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(cleanAccountNo)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateFdrPermittedInfo(
        fdr: FdrAccount,
        notes: String
    ): Result<Unit> {
        val docPath = "fdr_accounts/${fdr.id}"
        return try {
            requireUserId()
            require(fdr.status in listOf("ACTIVE", "MATURED")) {
                "বন্ধ বা বাতিল এফডিআর রেকর্ড সম্পাদনা করা যাবে না।"
            }
            db.collection("fdr_accounts").document(fdr.id).update(
                mapOf(
                    "notes" to notes.trim().take(400),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeActivityLog(
                action = "FDR_NOTES_UPDATED",
                entityType = "fdr_accounts",
                entityId = fdr.id,
                details = "${fdr.memberName} এর এফডিআর (${fdr.fdrAccountNumber}) এর মন্তব্য হালনাগাদ করা হয়েছে",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncFdrMaturityStatus(fdr: FdrAccount): Result<Unit> {
        val docPath = "fdr_accounts/${fdr.id}"
        return try {
            requireUserId()
            val fdrRef = db.collection("fdr_accounts").document(fdr.id)
            var updated = false
            db.runTransaction { tx ->
                val snap = tx.get(fdrRef)
                if (snap.exists() && snap.getString("status") == "ACTIVE") {
                    tx.update(
                        fdrRef,
                        mapOf(
                            "status" to "MATURED",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    updated = true
                }
            }.await()

            if (updated) {
                if (fdr.memberUserId.isNotBlank()) {
                    sendNotificationInternal(
                        title = "এফডিআর মেয়াদ পূর্ণ হয়েছে (${fdr.fdrAccountNumber})",
                        message = "আপনার এফডিআর (${fdr.fdrAccountNumber}) মেয়াদোত্তীর্ণ হয়েছে। মোট প্রাপ্য পরিমাণ: ${BengaliFormatters.formatTaka(fdr.maturityAmount)}।",
                        targetType = "MEMBER",
                        targetUserId = fdr.memberUserId,
                        targetMemberName = fdr.memberName,
                        category = "FDR"
                    )
                }
                writeActivityLog(
                    action = "FDR_MATURED",
                    entityType = "fdr_accounts",
                    entityId = fdr.id,
                    details = "${fdr.memberName} এর এফডিআর (${fdr.fdrAccountNumber}) মেয়াদ পূর্ণ হওয়ায় মেয়াদোত্তীর্ণ হিসেবে আপডেট হয়েছে",
                    actorRole = "SUPER_ADMIN"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun closeOrCancelFdrAccount(
        fdr: FdrAccount,
        newStatus: String,
        closureRemarks: String
    ): Result<Unit> {
        val docPath = "fdr_accounts/${fdr.id}"
        return try {
            val adminUid = requireUserId()
            require(newStatus in listOf("CLOSED", "CANCELLED")) { "অবৈধ এফডিআর স্ট্যাটাস।" }
            require(closureRemarks.trim().length in 3..300) {
                "অনুগ্রহ করে কমপক্ষে ৩ অক্ষরের কারণ/মন্তব্য লিখুন।"
            }

            val fdrRef = db.collection("fdr_accounts").document(fdr.id)
            val today = BengaliFormatters.todayIsoDate()

            db.runTransaction { tx ->
                val snap = tx.get(fdrRef)
                if (!snap.exists()) {
                    throw IllegalStateException("এফডিআর রেকর্ড পাওয়া যায়নি।")
                }
                val currentStatus = snap.getString("status") ?: "ACTIVE"
                if (currentStatus !in listOf("ACTIVE", "MATURED")) {
                    throw IllegalStateException("এই এফডিআর অ্যাকাউন্টটি ইতিমধ্যে '${BengaliFormatters.fdrStatusLabel(currentStatus)}' অবস্থায় রয়েছে।")
                }
                tx.update(
                    fdrRef,
                    mapOf(
                        "status" to newStatus,
                        "closedDate" to today,
                        "closureRemarks" to closureRemarks.trim().take(300),
                        "closedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            if (fdr.memberUserId.isNotBlank()) {
                val statusBn = BengaliFormatters.fdrStatusLabel(newStatus)
                sendNotificationInternal(
                    title = "এফডিআর অ্যাকাউন্ট $statusBn (${fdr.fdrAccountNumber})",
                    message = "আপনার এফডিআর (${fdr.fdrAccountNumber}) সুপার এডমিনের অনুমোদনে '$statusBn' করা হয়েছে। মন্তব্য: ${closureRemarks.trim()}",
                    targetType = "MEMBER",
                    targetUserId = fdr.memberUserId,
                    targetMemberName = fdr.memberName,
                    category = "FDR"
                )
            }

            writeActivityLog(
                action = "FDR_$newStatus",
                entityType = "fdr_accounts",
                entityId = fdr.id,
                details = "${fdr.memberName} এর এফডিআর (${fdr.fdrAccountNumber}) ${BengaliFormatters.fdrStatusLabel(newStatus)} করা হয়েছে। কারণ: ${closureRemarks.trim()}",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Direct SIM SMS Logs (Strictly Super Admin ONLY)
    // -------------------------------------------------------------------------

    suspend fun upsertSmsLog(record: SmsLogRecord): Result<Unit> {
        val cleanCode = record.smsCode.trim().take(48)
        val docPath = "sms_logs/$cleanCode"
        return try {
            val adminUid = requireUserId()
            require(cleanCode.length >= 4) { "অবৈধ এসএমএস কোড।" }
            val docRef = db.collection("sms_logs").document(cleanCode)
            val snap = docRef.get().await()
            val safeStatus = if (record.status in SocietyConstants.SMS_STATUSES) record.status else "PENDING"

            if (!snap.exists()) {
                val payload = mapOf(
                    "smsCode" to cleanCode,
                    "batchId" to record.batchId.trim().take(48),
                    "recipientMemberId" to record.recipientMemberId.trim().take(128),
                    "recipientMemberCode" to record.recipientMemberCode.trim().take(32),
                    "recipientName" to record.recipientName.trim().ifBlank { "অজানা প্রাপক" }.take(100),
                    "phoneNumber" to record.phoneNumber.trim().take(30),
                    "subject" to record.subject.trim().take(120),
                    "message" to record.message.trim().take(1600),
                    "simSlotIndex" to record.simSlotIndex.coerceIn(-1, 4),
                    "simDisplayName" to record.simDisplayName.trim().ifBlank { "ডিফল্ট সিম" }.take(100),
                    "segmentCount" to record.segmentCount.coerceIn(1, 30),
                    "status" to safeStatus,
                    "errorMessage" to record.errorMessage.trim().take(300),
                    "attemptCount" to record.attemptCount.coerceIn(0, 50),
                    "sentDateTime" to record.sentDateTime.ifBlank { BengaliFormatters.currentIsoDateTime() }.take(40),
                    "sentBy" to adminUid,
                    "sentByName" to record.sentByName.ifBlank { currentActorName() }.take(100),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "simSlotIndex" to record.simSlotIndex.coerceIn(-1, 4),
                        "simDisplayName" to record.simDisplayName.trim().ifBlank { "ডিফল্ট সিম" }.take(100),
                        "status" to safeStatus,
                        "errorMessage" to record.errorMessage.trim().take(300),
                        "attemptCount" to record.attemptCount.coerceIn(0, 50),
                        "sentDateTime" to record.sentDateTime.ifBlank { BengaliFormatters.currentIsoDateTime() }.take(40),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun logSmsAuditEvent(details: String, entityId: String): Result<Unit> {
        return try {
            requireUserId()
            writeActivityLog(
                action = "DIRECT_SIM_SMS",
                entityType = "sms_logs",
                entityId = entityId.ifBlank { "direct_sms" },
                details = details.take(500),
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Internet Messaging, Push Device Tokens & Independent Delivery Tracking
    // -------------------------------------------------------------------------

    suspend fun upsertDeviceToken(
        tokenDocId: String,
        memberCode: String,
        userName: String,
        userRole: String,
        fcmToken: String,
        deviceModel: String,
        notificationsEnabled: Boolean,
        active: Boolean
    ): Result<Unit> {
        val cleanDocId = tokenDocId.trim().take(120)
        val docPath = "device_tokens/$cleanDocId"
        return try {
            val uid = requireUserId()
            require(fcmToken.trim().length >= 10) { "অবৈধ FCM টোকেন।" }
            val docRef = db.collection("device_tokens").document(cleanDocId)
            val snap = docRef.get().await()
            val nowIso = BengaliFormatters.currentIsoDateTime()
            val safeRole = if (userRole == "SUPER_ADMIN") "SUPER_ADMIN" else "MEMBER"

            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "memberCode" to memberCode.trim().take(32),
                        "userName" to userName.trim().ifBlank { currentActorName() }.take(100),
                        "userRole" to safeRole,
                        "fcmToken" to fcmToken.trim().take(512),
                        "platform" to "ANDROID",
                        "deviceModel" to deviceModel.trim().take(120),
                        "notificationsEnabled" to notificationsEnabled,
                        "active" to active,
                        "lastRefreshedDateTime" to nowIso,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "memberCode" to memberCode.trim().take(32),
                        "userName" to userName.trim().ifBlank { currentActorName() }.take(100),
                        "userRole" to safeRole,
                        "fcmToken" to fcmToken.trim().take(512),
                        "deviceModel" to deviceModel.trim().take(120),
                        "notificationsEnabled" to notificationsEnabled,
                        "active" to active,
                        "lastRefreshedDateTime" to nowIso,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createMessageCampaign(
        messageCode: String,
        title: String,
        bodyTemplate: String,
        targetType: String,
        deliveryMode: String,
        recipients: List<Member>,
        attachmentName: String,
        attachmentDataUri: String,
        activeDeviceTokenUids: Set<String>
    ): Result<String> {
        val cleanCode = messageCode.trim().take(48)
        val docPath = "messages/$cleanCode"
        return try {
            val adminUid = requireUserId()
            val cleanTitle = title.trim().take(150)
            val cleanBody = bodyTemplate.trim().take(2000)
            require(cleanCode.length >= 4) { "অবৈধ মেসেজ কোড।" }
            require(cleanTitle.isNotEmpty()) { "অনুগ্রহ করে বার্তার শিরোনাম লিখুন।" }
            require(cleanBody.isNotEmpty()) { "অনুগ্রহ করে বার্তার বিবরণ লিখুন।" }
            require(recipients.isNotEmpty()) { "কমপক্ষে একজন প্রাপক নির্বাচন করুন।" }
            require(targetType in SocietyConstants.MESSAGE_TARGET_TYPES) { "অবৈধ প্রাপক ধরন।" }
            require(deliveryMode in SocietyConstants.MESSAGE_DELIVERY_MODES) { "অবৈধ ডেলিভারি মাধ্যম।" }

            val nowIso = BengaliFormatters.currentIsoDateTime()
            val senderName = currentActorName().take(100)
            val distinctRecipients = recipients.distinctBy { it.id.ifBlank { it.userId.ifBlank { it.phone } } }
            val recipientUids = distinctRecipients
                .map { it.userId.ifBlank { it.id } }
                .filter { it.isNotBlank() }
                .distinct()
                .take(500)

            val includeInternet = deliveryMode == "INTERNET_ONLY" || deliveryMode == "BOTH"
            val includeSim = deliveryMode == "SIM_SMS_ONLY" || deliveryMode == "BOTH"

            // 1. Write Master Message Record (deterministic messageCode prevents duplicates)
            db.collection("messages").document(cleanCode).set(
                mapOf(
                    "messageCode" to cleanCode,
                    "title" to cleanTitle,
                    "body" to cleanBody,
                    "targetType" to targetType,
                    "deliveryMode" to deliveryMode,
                    "recipientCount" to distinctRecipients.size.coerceIn(1, 1000),
                    "recipientUids" to recipientUids,
                    "attachmentName" to attachmentName.trim().take(160),
                    "attachmentDataUri" to attachmentDataUri.take(120000),
                    "senderId" to adminUid,
                    "senderName" to senderName,
                    "sentDateTime" to nowIso,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 2. Write Per-Recipient Inbox & Independent Delivery Status Documents in safe chunks (<= 100 ops/batch)
            val pendingWrites = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()

            distinctRecipients.forEach { member ->
                val targetUid = member.userId.ifBlank { member.id }.take(128)
                val safeKey = targetUid.replace(Regex("[^A-Za-z0-9_-]"), "").take(48).ifBlank { "m_${member.id.take(24)}" }
                val personalizedBody = com.example.sms.SmsSegmentCalculator.personalizeMessage(
                    template = cleanBody,
                    recipientName = member.name,
                    memberCode = member.memberCode
                ).take(2000)
                val preview = personalizedBody.replace("\n", " ").take(140)
                val hasToken = targetUid in activeDeviceTokenUids

                if (includeInternet && targetUid.isNotBlank()) {
                    val notifId = "${cleanCode}_${safeKey}".take(128)
                    val notifRef = db.collection("user_notifications").document(notifId)
                    pendingWrites.add(
                        notifRef to mapOf(
                            "notificationCode" to notifId,
                            "messageId" to cleanCode,
                            "recipientUserId" to targetUid,
                            "recipientMemberId" to member.id.take(128),
                            "recipientMemberCode" to member.memberCode.take(32),
                            "recipientName" to member.name.ifBlank { "সদস্য" }.take(100),
                            "title" to cleanTitle,
                            "body" to personalizedBody,
                            "preview" to preview,
                            "attachmentName" to attachmentName.trim().take(160),
                            "attachmentDataUri" to attachmentDataUri.take(120000),
                            "senderId" to adminUid,
                            "senderName" to senderName,
                            "targetType" to targetType,
                            "deliveryMode" to deliveryMode,
                            "read" to false,
                            "readAtDateTime" to "",
                            "sentDateTime" to nowIso,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )

                    val inboxDeliveryId = "${cleanCode}_${safeKey}_INTERNET_INBOX".take(128)
                    pendingWrites.add(
                        db.collection("message_delivery_status").document(inboxDeliveryId) to mapOf(
                            "deliveryId" to inboxDeliveryId,
                            "messageId" to cleanCode,
                            "recipientUserId" to targetUid,
                            "recipientMemberId" to member.id.take(128),
                            "recipientMemberCode" to member.memberCode.take(32),
                            "recipientName" to member.name.ifBlank { "সদস্য" }.take(100),
                            "phoneNumber" to member.phone.take(30),
                            "channel" to "INTERNET_INBOX",
                            "status" to "STORED_ON_SERVER",
                            "detailMessage" to "সার্ভারে সংরক্ষিত হয়েছে — সদস্য অনলাইন হলে অ্যাপ ইনবক্সে দেখা যাবে",
                            "fcmTokenAvailable" to hasToken,
                            "updatedDateTime" to nowIso,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )

                    val pushDeliveryId = "${cleanCode}_${safeKey}_FCM_PUSH".take(128)
                    pendingWrites.add(
                        db.collection("message_delivery_status").document(pushDeliveryId) to mapOf(
                            "deliveryId" to pushDeliveryId,
                            "messageId" to cleanCode,
                            "recipientUserId" to targetUid,
                            "recipientMemberId" to member.id.take(128),
                            "recipientMemberCode" to member.memberCode.take(32),
                            "recipientName" to member.name.ifBlank { "সদস্য" }.take(100),
                            "phoneNumber" to member.phone.take(30),
                            "channel" to "FCM_PUSH",
                            "status" to if (hasToken) "QUEUED_FOR_PUSH" else "NO_FCM_TOKEN",
                            "detailMessage" to if (hasToken) {
                                "ডিভাইসে FCM টোকেন নিবন্ধিত আছে — পুশ নোটিফিকেশন ডেলিভারির জন্য প্রস্তুত"
                            } else {
                                "এই সদস্যের ডিভাইসে এখনও FCM পুশ টোকেন নিবন্ধিত হয়নি (অ্যাপ ইনবক্সে বার্তা সংরক্ষিত আছে)"
                            },
                            "fcmTokenAvailable" to hasToken,
                            "updatedDateTime" to nowIso,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (includeSim) {
                    val simDeliveryId = "${cleanCode}_${safeKey}_SIM_SMS".take(128)
                    val validPhone = com.example.sms.SmsSegmentCalculator.isValidPhoneNumber(member.phone)
                    pendingWrites.add(
                        db.collection("message_delivery_status").document(simDeliveryId) to mapOf(
                            "deliveryId" to simDeliveryId,
                            "messageId" to cleanCode,
                            "recipientUserId" to targetUid,
                            "recipientMemberId" to member.id.take(128),
                            "recipientMemberCode" to member.memberCode.take(32),
                            "recipientName" to member.name.ifBlank { "সদস্য" }.take(100),
                            "phoneNumber" to com.example.sms.SmsSegmentCalculator.normalizePhoneNumber(member.phone).take(30),
                            "channel" to "SIM_SMS",
                            "status" to if (validPhone) "PENDING" else "NO_PHONE",
                            "detailMessage" to if (validPhone) {
                                "সিম কার্ড থেকে পাঠানোর জন্য সারিবদ্ধ"
                            } else {
                                "সঠিক মোবাইল নম্বর নেই — সিম এসএমএস পাঠানো সম্ভব নয়"
                            },
                            "fcmTokenAvailable" to hasToken,
                            "updatedDateTime" to nowIso,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            pendingWrites.chunked(300).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, data) -> batch.set(ref, data) }
                batch.commit().await()
            }

            writeActivityLog(
                action = "INTERNET_MESSAGE_SENT",
                entityType = "messages",
                entityId = cleanCode,
                details = "${BengaliFormatters.deliveryModeLabel(deliveryMode)} • শিরোনাম: $cleanTitle (${BengaliFormatters.formatCount(distinctRecipients.size)} জন)",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(cleanCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMessageDeliveryStatus(
        deliveryId: String,
        status: String,
        detailMessage: String
    ): Result<Unit> {
        val cleanId = deliveryId.trim().take(128)
        val docPath = "message_delivery_status/$cleanId"
        return try {
            requireUserId()
            db.collection("message_delivery_status").document(cleanId).update(
                mapOf(
                    "status" to status,
                    "detailMessage" to detailMessage.trim().take(300),
                    "updatedDateTime" to BengaliFormatters.currentIsoDateTime(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markUserInboxMessageRead(notification: UserInboxNotification): Result<Unit> {
        val docId = notification.id.ifBlank { notification.notificationCode }
        val docPath = "user_notifications/$docId"
        return try {
            val uid = requireUserId()
            val nowIso = BengaliFormatters.currentIsoDateTime()
            if (!notification.read) {
                db.collection("user_notifications").document(docId).update(
                    mapOf(
                        "read" to true,
                        "readAtDateTime" to nowIso,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val safeKey = uid.replace(Regex("[^A-Za-z0-9_-]"), "").take(48)
            val deliveryDocId = "${notification.messageId}_${safeKey}_INTERNET_INBOX".take(128)
            runCatching {
                db.collection("message_delivery_status").document(deliveryDocId).update(
                    mapOf(
                        "status" to "READ",
                        "detailMessage" to "সদস্য ইনবক্সে বার্তাটি পড়েছেন",
                        "updatedDateTime" to nowIso,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // (Legacy Gmail email-change sync removed — replaced by Username + Password Trusted Auth)

    // -------------------------------------------------------------------------
    // Admin Media Gallery & Global Announcement Images
    // -------------------------------------------------------------------------

    fun observeMediaPosts(isAdmin: Boolean, uid: String): Flow<List<MediaGalleryPost>> {
        val path = "media_gallery"
        if (isAdmin) {
            return db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MediaGalleryPost::class.java, estimate)
                        .sortedWith(
                            compareByDescending<MediaGalleryPost> { it.pinned }
                                .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                        )
                }
                .resilientStream(OperationType.LIST, path)
        }
        // Single-field whereArrayContains queries (zero composite indexes, independent self-healing branches)
        val publicFlow = db.collection(path)
            .whereArrayContains("publishedAudienceKeys", "ALL")
            .snapshots()
            .map { it.toObjects(MediaGalleryPost::class.java, estimate) }
            .resilientStream(OperationType.LIST, path)
            .onStart { emit(emptyList()) }
        val targetedFlow = db.collection(path)
            .whereArrayContains("publishedAudienceKeys", uid)
            .snapshots()
            .map { it.toObjects(MediaGalleryPost::class.java, estimate) }
            .resilientStream(OperationType.LIST, path)
            .onStart { emit(emptyList()) }

        return combine(publicFlow, targetedFlow) { pubList, targetedList ->
            (pubList + targetedList)
                .distinctBy { it.id }
                .filter { it.published }
                .sortedWith(
                    compareByDescending<MediaGalleryPost> { it.pinned }
                        .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                )
        }.catch { error ->
            logStreamError(error, OperationType.LIST, path)
            throw error
        }
    }

    suspend fun createMediaPost(
        mediaCode: String,
        title: String,
        description: String,
        category: String,
        publishImmediately: Boolean,
        pinned: Boolean,
        audienceType: String,
        targetMemberUids: List<String>,
        mediaUrls: List<String>,
        storagePaths: List<String>,
        fileNames: List<String>,
        mimeTypes: List<String>,
        storageBackend: String,
        sendAnnouncement: Boolean
    ): Result<String> {
        val cleanCode = mediaCode.trim().take(48)
        val docPath = "media_gallery/$cleanCode"
        return try {
            val adminUid = requireUserId()
            val cleanTitle = title.trim()
            val cleanDesc = description.trim()
            require(cleanCode.length in 4..48) { "অবৈধ মিডিয়া কোড।" }
            require(cleanTitle.length in 2..150) { "শিরোনাম ২ থেকে ১৫০ অক্ষরের হতে হবে।" }
            require(cleanDesc.length <= 2000) { "বিবরণ সর্বোচ্চ ২০০০ অক্ষরের হতে হবে।" }
            require(category in SocietyConstants.MEDIA_CATEGORIES) { "অবৈধ মিডিয়া ক্যাটাগরি।" }
            require(audienceType in SocietyConstants.MEDIA_AUDIENCE_TYPES) { "অবৈধ দর্শক ধরন।" }
            require(mediaUrls.isNotEmpty() && mediaUrls.size <= 6) { "১ থেকে ৬টি মিডিয়া ফাইল অনুমোদিত।" }

            val cleanedTargets = targetMemberUids.map { it.trim() }.filter { it.isNotBlank() && it != "ALL" }.distinct().take(500)
            if (audienceType == "SELECTED" && cleanedTargets.isEmpty()) {
                return Result.failure(IllegalArgumentException("নির্দিষ্ট সদস্য নির্বাচন করলে কমপক্ষে একজন সক্রিয় অ্যাপ-অ্যাকাউন্টধারী সদস্য বাছাই করুন।"))
            }

            val status = if (publishImmediately) "PUBLISHED" else "DRAFT"
            val audienceKeys = computePublishedAudienceKeys(publishImmediately, audienceType, cleanedTargets)

            val payload = mapOf(
                "mediaCode" to cleanCode,
                "title" to cleanTitle.take(150),
                "description" to cleanDesc.take(2000),
                "category" to category,
                "status" to status,
                "published" to publishImmediately,
                "pinned" to pinned,
                "audienceType" to audienceType,
                "targetMemberUids" to if (audienceType == "SELECTED") cleanedTargets else emptyList(),
                "publishedAudienceKeys" to audienceKeys,
                "mediaUrls" to mediaUrls.take(6),
                "storagePaths" to storagePaths.take(6),
                "fileNames" to fileNames.take(6),
                "mimeTypes" to mimeTypes.take(6),
                "storageBackend" to storageBackend,
                "sendAnnouncement" to sendAnnouncement,
                "authorId" to adminUid,
                "authorName" to currentActorName().take(100),
                "uploadDate" to BengaliFormatters.currentIsoDateTime(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("media_gallery").document(cleanCode).set(payload).await()

            writeActivityLog(
                action = if (publishImmediately) "MEDIA_PUBLISHED" else "MEDIA_DRAFT_SAVED",
                entityType = "media_gallery",
                entityId = cleanCode,
                details = "${if (publishImmediately) "মিডিয়া প্রকাশিত" else "মিডিয়া খসড়া সংরক্ষিত"}: $cleanTitle (${mediaUrls.size} ফাইল)",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(cleanCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMediaPost(
        mediaId: String,
        title: String,
        description: String,
        category: String,
        published: Boolean,
        pinned: Boolean,
        audienceType: String,
        targetMemberUids: List<String>,
        sendAnnouncement: Boolean
    ): Result<Unit> {
        val docPath = "media_gallery/$mediaId"
        return try {
            requireUserId()
            val cleanTitle = title.trim()
            val cleanDesc = description.trim()
            require(cleanTitle.length in 2..150) { "শিরোনাম ২ থেকে ১৫০ অক্ষরের হতে হবে।" }
            require(cleanDesc.length <= 2000) { "বিবরণ সর্বোচ্চ ২০০০ অক্ষরের হতে হবে।" }
            require(category in SocietyConstants.MEDIA_CATEGORIES) { "অবৈধ ক্যাটাগরি।" }
            require(audienceType in SocietyConstants.MEDIA_AUDIENCE_TYPES) { "অবৈধ দর্শক ধরন।" }

            val cleanedTargets = targetMemberUids.map { it.trim() }.filter { it.isNotBlank() && it != "ALL" }.distinct().take(500)
            if (audienceType == "SELECTED" && cleanedTargets.isEmpty()) {
                return Result.failure(IllegalArgumentException("কমপক্ষে একজন সদস্য নির্বাচন করুন।"))
            }

            val status = if (published) "PUBLISHED" else "DRAFT"
            val audienceKeys = computePublishedAudienceKeys(published, audienceType, cleanedTargets)

            db.collection("media_gallery").document(mediaId).update(
                mapOf(
                    "title" to cleanTitle.take(150),
                    "description" to cleanDesc.take(2000),
                    "category" to category,
                    "status" to status,
                    "published" to published,
                    "pinned" to pinned,
                    "audienceType" to audienceType,
                    "targetMemberUids" to if (audienceType == "SELECTED") cleanedTargets else emptyList(),
                    "publishedAudienceKeys" to audienceKeys,
                    "sendAnnouncement" to sendAnnouncement,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            writeActivityLog(
                action = "MEDIA_UPDATED",
                entityType = "media_gallery",
                entityId = mediaId,
                details = "মিডিয়া পোস্ট হালনাগাদ হয়েছে: $cleanTitle ($status)",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMediaPost(post: MediaGalleryPost): Result<Unit> {
        val docId = post.id.ifBlank { post.mediaCode }
        val docPath = "media_gallery/$docId"
        return try {
            requireUserId()
            require(docId.isNotBlank()) { "অবৈধ মিডিয়া আইডি।" }
            db.collection("media_gallery").document(docId).delete().await()
            writeActivityLog(
                action = "MEDIA_DELETED",
                entityType = "media_gallery",
                entityId = docId,
                details = "মিডিয়া পোস্ট মুছে ফেলা হয়েছে: ${post.title}",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun computePublishedAudienceKeys(
        published: Boolean,
        audienceType: String,
        targetMemberUids: List<String>
    ): List<String> {
        if (!published) return emptyList()
        return if (audienceType == "ALL") {
            listOf("ALL")
        } else {
            targetMemberUids.distinct()
        }
    }

    // -------------------------------------------------------------------------
    // Global Member Homepage Control & Media Comment System Controls
    // -------------------------------------------------------------------------

    suspend fun setMemberHomepageEnabled(enabled: Boolean): Result<Unit> {
        val docPath = "society_settings/general"
        return try {
            val adminUid = requireUserId()
            val docRef = db.collection("society_settings").document("general")
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "memberHomepageEnabled" to enabled,
                        "updatedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val defaults = SocietySettings(memberHomepageEnabled = enabled)
                saveSocietySettings(defaults).getOrThrow()
            }

            if (enabled) {
                runCatching {
                    db.collection("notifications").document().set(
                        mapOf(
                            "title" to "সদস্যদের হোমপেজ চালু হয়েছে",
                            "message" to "বন্ধু মহল আস্থা সমিতির সদস্য ড্যাশবোর্ড এখন সবার জন্য উন্মুক্ত করা হয়েছে। আপনি আপনার সঞ্চয়, ঋণ, এফডিআর এবং মিডিয়া গ্যালারি দেখতে পারবেন।",
                            "targetType" to "ALL",
                            "targetUserId" to "ALL",
                            "targetMemberName" to "সকল সদস্য",
                            "category" to "ANNOUNCEMENT",
                            "readByUids" to emptyList<String>(),
                            "createdBy" to adminUid,
                            "createdByName" to currentActorName().take(100),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            writeActivityLog(
                action = if (enabled) "MEMBER_HOMEPAGE_ACTIVATED" else "MEMBER_HOMEPAGE_DISABLED",
                entityType = "society_settings",
                entityId = "general",
                details = if (enabled) "সুপার এডমিন সদস্যদের হোমপেজ চালু (Activate) করেছেন" else "সুপার এডমিন সদস্যদের হোমপেজ বন্ধ (Disable) করেছেন",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setGlobalMediaCommentsEnabled(enabled: Boolean): Result<Unit> {
        val docPath = "society_settings/general"
        return try {
            val adminUid = requireUserId()
            val docRef = db.collection("society_settings").document("general")
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "mediaCommentsEnabled" to enabled,
                        "updatedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                saveSocietySettings(SocietySettings(mediaCommentsEnabled = enabled)).getOrThrow()
            }
            writeActivityLog(
                action = if (enabled) "MEDIA_COMMENTS_ENABLED" else "MEDIA_COMMENTS_DISABLED",
                entityType = "society_settings",
                entityId = "general",
                details = "মিডিয়া গ্যালারি মন্তব্য ব্যবস্থা ${if (enabled) "চালু" else "বন্ধ"} করা হয়েছে",
                actorRole = "SUPER_ADMIN"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Media Gallery Comment System (Real-Time)
    // -------------------------------------------------------------------------

    fun observeMediaComments(): Flow<List<MediaComment>> {
        val path = "media_comments"
        return db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(MediaComment::class.java, estimate)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }

    suspend fun addMediaComment(
        post: MediaGalleryPost,
        member: Member?,
        isAdmin: Boolean,
        rawText: String,
        parentCommentId: String = "",
        replyToAuthorName: String = ""
    ): Result<MediaComment> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("মন্তব্য করতে লগইন প্রয়োজন।"))
        val cleaned = PhoneAndInputValidator.validateAndCleanComment(rawText)
            .getOrElse { return Result.failure(it) }
        val mediaId = post.id.ifBlank { post.mediaCode }
        if (mediaId.isBlank()) {
            return Result.failure(IllegalArgumentException("পোস্ট আইডি পাওয়া যায়নি।"))
        }
        val authorRole = if (isAdmin) "SUPER_ADMIN" else "MEMBER"
        val authorMemberDocId = member?.id.orEmpty().ifBlank { uid }
        val authorName = member?.name?.takeIf { it.isNotBlank() }
            ?: currentActorName()
        val authorMemberCode = member?.memberCode?.takeIf { it.isNotBlank() }
            ?: if (isAdmin) "BMAS-ADMIN" else ""

        if (!isAdmin && authorMemberCode.length < 2) {
            return Result.failure(IllegalStateException("আপনার সদস্য আইডি যাচাই হয়নি।"))
        }

        val commentCode = "CMT-${System.currentTimeMillis()}-${(100..999).random()}"
        val docPath = "media_comments/$commentCode"
        return try {
            val payload = mutableMapOf<String, Any>(
                "commentCode" to commentCode,
                "mediaId" to mediaId,
                "mediaTitle" to post.title.take(160),
                "authorId" to uid,
                "authorMemberDocId" to authorMemberDocId,
                "authorName" to authorName.take(100),
                "authorMemberCode" to authorMemberCode.take(32),
                "authorRole" to authorRole,
                "text" to cleaned,
                "edited" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (parentCommentId.isNotBlank()) {
                payload["parentCommentId"] = parentCommentId.trim().take(64)
            }
            if (replyToAuthorName.isNotBlank()) {
                payload["replyToAuthorName"] = replyToAuthorName.trim().take(100)
            }
            db.collection("media_comments").document(commentCode).set(payload).await()
            writeActivityLog(
                action = if (parentCommentId.isNotBlank()) "MEDIA_COMMENT_REPLY" else "MEDIA_COMMENT_POSTED",
                entityType = "media_comments",
                entityId = commentCode,
                details = "$authorName ($authorMemberCode) '${post.title.take(50)}' পোস্টে মন্তব্য করেছেন: ${cleaned.take(120)}",
                actorRole = authorRole
            )
            Result.success(
                MediaComment(
                    id = commentCode,
                    commentCode = commentCode,
                    mediaId = mediaId,
                    mediaTitle = post.title.take(160),
                    authorId = uid,
                    authorMemberDocId = authorMemberDocId,
                    authorName = authorName.take(100),
                    authorMemberCode = authorMemberCode.take(32),
                    authorRole = authorRole,
                    text = cleaned,
                    edited = false,
                    parentCommentId = parentCommentId.trim(),
                    replyToAuthorName = replyToAuthorName.trim()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun editMediaComment(comment: MediaComment, newRawText: String): Result<Unit> {
        val commentId = comment.id.ifBlank { comment.commentCode }
        val docPath = "media_comments/$commentId"
        val cleaned = PhoneAndInputValidator.validateAndCleanComment(newRawText)
            .getOrElse { return Result.failure(it) }
        return try {
            requireUserId()
            db.collection("media_comments").document(commentId).update(
                mapOf(
                    "text" to cleaned,
                    "edited" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMediaComment(comment: MediaComment, isAdmin: Boolean): Result<Unit> {
        val commentId = comment.id.ifBlank { comment.commentCode }
        val docPath = "media_comments/$commentId"
        return try {
            requireUserId()
            db.collection("media_comments").document(commentId).delete().await()
            writeActivityLog(
                action = "MEDIA_COMMENT_DELETED",
                entityType = "media_comments",
                entityId = commentId,
                details = "${if (isAdmin) "সুপার এডমিন" else comment.authorName} মন্তব্য মুছে ফেলেছেন (${comment.authorMemberCode})",
                actorRole = if (isAdmin) "SUPER_ADMIN" else "MEMBER"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Super Admin Complete App Reset Audit, Full JSON Backup & Confirmed Reset
    // -------------------------------------------------------------------------

    suspend fun previewFinancialTransactionCounts(): Result<FinancialResetPreview> {
        return try {
            val adminUid = requireUserId()
            coroutineScope {
                val savingsDef = async { safeGetAllDocs("savings_transactions", preferServer = true).size }
                val loansDef = async { safeGetAllDocs("loans", preferServer = true).size }
                val repayDef = async { safeGetAllDocs("loan_repayments", preferServer = true).size }
                val fdrDef = async { safeGetAllDocs("fdr_accounts", preferServer = true).size }
                val expDef = async { safeGetAllDocs("expenses", preferServer = true).size }
                val reqDocsDef = async { safeGetAllDocs("member_requests", preferServer = true) }
                val membersDocsDef = async { safeGetAllDocs("members", preferServer = true) }
                val notifDocsDef = async { safeGetAllDocs("notifications", preferServer = true) }
                val inboxDef = async { safeGetAllDocs("user_notifications", preferServer = true).size }
                val deliveryDef = async { safeGetAllDocs("message_delivery_status", preferServer = true).size }
                val tokensDocsDef = async { safeGetAllDocs("device_tokens", preferServer = true) }
                val commentsDocsDef = async { safeGetAllDocs("media_comments", preferServer = true) }

                val reqDocs = reqDocsDef.await()
                val financialReqCount = reqDocs.count { doc ->
                    val type = doc.getString("requestType").orEmpty()
                    type == "LOAN" || type == "WITHDRAWAL"
                }

                val memberDocs = membersDocsDef.await()
                val superAdminDocs = memberDocs.filter { isDocProtectedSuperAdmin(it, adminUid) }
                val regularMemberDocs = memberDocs.filterNot { isDocProtectedSuperAdmin(it, adminUid) }

                val nonZero = memberDocs.count { doc ->
                    (doc.getDouble("totalSavings") ?: 0.0) > 0.0 ||
                        (doc.getDouble("totalLoanTaken") ?: 0.0) > 0.0 ||
                        (doc.getDouble("totalLoanRepaid") ?: 0.0) > 0.0
                }

                val memberNotificationsCount = notifDocsDef.await().count { doc ->
                    doc.getString("targetType") == "MEMBER" && doc.getString("targetUserId") != adminUid
                }
                val nonAdminTokensCount = tokensDocsDef.await().count { doc ->
                    doc.getString("userId") != adminUid
                }
                val nonAdminCommentsCount = commentsDocsDef.await().count { doc ->
                    doc.getString("authorId") != adminUid &&
                        !doc.getString("authorRole").equals("SUPER_ADMIN", ignoreCase = true)
                }

                Result.success(
                    FinancialResetPreview(
                        savingsCount = savingsDef.await(),
                        loansCount = loansDef.await(),
                        repaymentsCount = repayDef.await(),
                        fdrCount = fdrDef.await(),
                        expensesCount = expDef.await(),
                        financialRequestsCount = financialReqCount,
                        allRequestsCount = reqDocs.size,
                        membersWithNonZeroBalance = nonZero,
                        preservedMembersCount = memberDocs.size,
                        regularMembersCount = regularMemberDocs.size,
                        preservedSuperAdminsCount = superAdminDocs.size.coerceAtLeast(1),
                        memberNotificationsCount = memberNotificationsCount,
                        inboxNotificationsCount = inboxDef.await(),
                        deliveryStatusCount = deliveryDef.await(),
                        nonAdminTokensCount = nonAdminTokensCount,
                        nonAdminCommentsCount = nonAdminCommentsCount
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "complete_reset_preview")
            Result.failure(e)
        }
    }

    suspend fun buildFinancialBackupJson(): Result<String> {
        return try {
            requireUserId()
            val collections = listOf(
                "members",
                "savings_transactions",
                "loans",
                "loan_repayments",
                "fdr_accounts",
                "expenses",
                "member_requests",
                "notifications",
                "user_notifications",
                "message_delivery_status",
                "media_comments",
                "areas",
                "committee_members",
                "society_products",
                "welfare_fund",
                "bank_accounts",
                "bank_transactions",
                "staff_salaries",
                "financial_adjustments",
                "payment_transactions",
                "fine_payments",
                "e_receipts",
                "society_settings"
            )
            val root = org.json.JSONObject()
            root.put("society", "বন্ধু মহল আস্থা সমিতি")
            root.put("backupType", "COMPLETE_SOCIETY_PRE_RESET_BACKUP")
            root.put("firebaseProjectId", "gen-lang-client-0960187539")
            root.put("exportedAt", BengaliFormatters.currentIsoDateTime())
            for (col in collections) {
                val docs = safeGetAllDocs(col, preferServer = true)
                val arr = org.json.JSONArray()
                docs.forEach { doc ->
                    val obj = org.json.JSONObject()
                    obj.put("_id", doc.id)
                    doc.data?.forEach { (k, v) ->
                        obj.put(k, v?.toString() ?: "")
                    }
                    arr.put(obj)
                }
                root.put(col, arr)
            }
            Result.success(root.toString(2))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "complete_backup_json")
            Result.failure(e)
        }
    }

    /**
     * Executes a Super Admin-confirmed Complete App Reset:
     * - Permanently deletes ALL regular (non-Super-Admin) members
     * - Permanently deletes ALL financial & member-linked records across all collections
     * - Resets Super Admin's own member balance counters to 0 while keeping Super Admin UID, email, role & permissions 100% intact
     * - Preserves society_settings, media_gallery, updates, sms_logs, messages, and activity_logs
     * - Runs mandatory post-reset verification and reports any partial failure honestly
     */
    suspend fun executeCompleteAppReset(isClaimSuperAdmin: Boolean = false): Result<CascadeCleanupReport> {
        return try {
            val adminUid = requireUserId()
            val adminDocExists = try {
                db.collection("admins").document(adminUid).get(Source.SERVER).await().exists()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                db.collection("admins").document(adminUid).get().await().exists()
            }
            require(adminDocExists || isClaimSuperAdmin) {
                "শুধুমাত্র সুপার এডমিন সম্পূর্ণ অ্যাপ রিসেট করতে পারবেন।"
            }

            // Collect targets in strict order (child financial/member records first, then regular member profiles)
            val targetCollections = linkedMapOf<String, List<DocumentReference>>()
            targetCollections["savings_transactions"] = safeGetAllDocs("savings_transactions", true).map { it.reference }
            targetCollections["loan_repayments"] = safeGetAllDocs("loan_repayments", true).map { it.reference }
            targetCollections["loans"] = safeGetAllDocs("loans", true).map { it.reference }
            targetCollections["fdr_accounts"] = safeGetAllDocs("fdr_accounts", true).map { it.reference }
            targetCollections["fdr_offer_interests"] = safeGetAllDocs("fdr_offer_interests", true).map { it.reference }
            targetCollections["expenses"] = safeGetAllDocs("expenses", true).map { it.reference }
            targetCollections["financial_adjustments"] = safeGetAllDocs("financial_adjustments", true).map { it.reference }
            targetCollections["welfare_fund"] = safeGetAllDocs("welfare_fund", true).map { it.reference }
            targetCollections["bank_transactions"] = safeGetAllDocs("bank_transactions", true).map { it.reference }
            targetCollections["staff_salaries"] = safeGetAllDocs("staff_salaries", true).map { it.reference }
            targetCollections["payment_transactions"] = safeGetAllDocs("payment_transactions", true).map { it.reference }
            targetCollections["fine_payments"] = safeGetAllDocs("fine_payments", true).map { it.reference }
            targetCollections["e_receipts"] = safeGetAllDocs("e_receipts", true).map { it.reference }
            targetCollections["nominees"] = safeGetAllDocs("nominees", true).map { it.reference }
            targetCollections["admin_notifications"] = safeGetAllDocs("admin_notifications", true).map { it.reference }
            targetCollections["member_requests"] = safeGetAllDocs("member_requests", true).map { it.reference }
            targetCollections["user_notifications"] = safeGetAllDocs("user_notifications", true).map { it.reference }
            targetCollections["message_delivery_status"] = safeGetAllDocs("message_delivery_status", true).map { it.reference }
            targetCollections["direct_messages"] = safeGetAllDocs("direct_messages", true).map { it.reference }
            targetCollections["direct_threads"] = safeGetAllDocs("direct_threads", true).map { it.reference }
            targetCollections["call_sessions"] = safeGetAllDocs("call_sessions", true).map { it.reference }
            targetCollections["notifications"] = safeGetAllDocs("notifications", true)
                .filter { it.getString("targetType") == "MEMBER" && it.getString("targetUserId") != adminUid }
                .map { it.reference }
            targetCollections["device_tokens"] = safeGetAllDocs("device_tokens", true)
                .filter { it.getString("userId") != adminUid }
                .map { it.reference }
            targetCollections["media_comments"] = safeGetAllDocs("media_comments", true)
                .filter {
                    it.getString("authorId") != adminUid &&
                        !it.getString("authorRole").equals("SUPER_ADMIN", ignoreCase = true)
                }
                .map { it.reference }
            targetCollections["members"] = safeGetAllDocs("members", true)
                .filterNot { isDocProtectedSuperAdmin(it, adminUid) }
                .map { it.reference }

            val deletedByCollection = linkedMapOf<String, Int>()
            val failedCollections = mutableListOf<String>()
            var totalDeleted = 0

            for ((colName, refs) in targetCollections) {
                if (refs.isEmpty()) continue
                val (deleted, err) = deleteDocRefsInBatches(refs, colName)
                if (deleted > 0) {
                    deletedByCollection[colName] = deleted
                    totalDeleted += deleted
                }
                if (err != null) {
                    failedCollections.add(err)
                }
            }

            // Reset Super Admin's own member doc financial balances to 0 while keeping UID/role/email intact
            try {
                val adminMemberSnap = db.collection("members").document(adminUid).get(Source.SERVER).await()
                if (adminMemberSnap.exists()) {
                    db.collection("members").document(adminUid).update(
                        mapOf(
                            "totalSavings" to 0.0,
                            "totalLoanTaken" to 0.0,
                            "totalLoanRepaid" to 0.0,
                            "scheduledSavingsDue" to 0.0,
                            "pendingFineAmount" to 0.0,
                            "fineReason" to "",
                            "specialPayableEnabled" to false,
                            "specialPayableAmount" to 0.0,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failedCollections.add("Super Admin ব্যালেন্স রিসেট: ${e.localizedMessage ?: "ব্যর্থ"}")
            }

            // Mandatory Post-Reset Verification against Firestore Server
            val remainingDetails = mutableListOf<String>()
            var remainingTotal = 0
            val verifyChecks = listOf(
                "members (সাধারণ সদস্য)" to safeGetAllDocs("members", true).count { !isDocProtectedSuperAdmin(it, adminUid) },
                "savings_transactions" to safeGetAllDocs("savings_transactions", true).size,
                "loans" to safeGetAllDocs("loans", true).size,
                "loan_repayments" to safeGetAllDocs("loan_repayments", true).size,
                "fdr_accounts" to safeGetAllDocs("fdr_accounts", true).size,
                "expenses" to safeGetAllDocs("expenses", true).size,
                "financial_adjustments" to safeGetAllDocs("financial_adjustments", true).size,
                "welfare_fund" to safeGetAllDocs("welfare_fund", true).size,
                "bank_transactions" to safeGetAllDocs("bank_transactions", true).size,
                "staff_salaries" to safeGetAllDocs("staff_salaries", true).size,
                "member_requests" to safeGetAllDocs("member_requests", true).size,
                "user_notifications" to safeGetAllDocs("user_notifications", true).size,
                "message_delivery_status" to safeGetAllDocs("message_delivery_status", true).size
            )
            verifyChecks.forEach { (label, count) ->
                if (count > 0) {
                    remainingTotal += count
                    remainingDetails.add("$label: ${BengaliFormatters.formatCount(count)}টি অবশিষ্ট")
                }
            }

            val cleanSuccess = failedCollections.isEmpty() && remainingTotal == 0
            val summary = if (cleanSuccess) {
                "সম্পূর্ণ অ্যাপ রিসেট সফল হয়েছে! মোট ${BengaliFormatters.formatCount(totalDeleted)}টি পুরোনো সদস্য ও লেনদেন রেকর্ড মুছে ফেলা হয়েছে। সুপার এডমিন অ্যাকাউন্ট সম্পূর্ণ অক্ষত রয়েছে এবং ড্যাশবোর্ড ০ থেকে নতুনভাবে প্রস্তুত।"
            } else {
                "সম্পূর্ণ রিসেট আংশিকভাবে সম্পন্ন হয়েছে: ${BengaliFormatters.formatCount(totalDeleted)}টি মুছেছে, তবে ${BengaliFormatters.formatCount(remainingTotal)}টি রেকর্ড অবশিষ্ট বা ত্রুটি রয়েছে।"
            }

            writeActivityLog(
                action = "COMPLETE_APP_RESET",
                entityType = "society",
                entityId = "complete_reset",
                details = "সুপার এডমিন সম্পূর্ণ অ্যাপ রিসেট সম্পন্ন করেছেন: $totalDeleted টি রেকর্ড মুছেছে, অবশিষ্ট $remainingTotal টি",
                actorRole = "SUPER_ADMIN"
            )

            Result.success(
                CascadeCleanupReport(
                    operationTitle = "সম্পূর্ণ অ্যাপ রিসেট ভেরিফিকেশন রিপোর্ট",
                    success = cleanSuccess,
                    totalDeletedCount = totalDeleted,
                    deletedByCollection = deletedByCollection,
                    failedCollections = failedCollections,
                    remainingCountAfterVerify = remainingTotal,
                    remainingDetails = remainingDetails,
                    summaryMessage = summary
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "complete_app_reset")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Audit Trail Helper
    // -------------------------------------------------------------------------

    internal suspend fun writeActivityLog(
        action: String,
        entityType: String,
        entityId: String,
        details: String,
        actorRole: String
    ) {
        val uid = auth.currentUser?.uid ?: return
        try {
            db.collection("activity_logs").document().set(
                mapOf(
                    "action" to action.take(100),
                    "entityType" to entityType.take(50),
                    "entityId" to entityId.take(128),
                    "details" to details.take(500),
                    "actorId" to uid,
                    "actorName" to currentActorName().take(100),
                    "actorRole" to actorRole,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            handleFirestoreError(e, OperationType.CREATE, "activity_logs")
        }
    }
}
