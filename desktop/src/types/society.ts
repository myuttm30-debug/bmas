export type UserRole = "SUPER_ADMIN" | "MEMBER";
export type PaymentMethod = "CASH" | "BKASH" | "NAGAD" | "ROCKET" | "BANK";

export interface AuthSessionState {
  uid: string;
  email: string;
  displayName: string;
  photoUrl: string;
  role: UserRole;
  isAdmin: boolean;
  username: string;
  mustChangePassword: boolean;
  isEmailVerified: boolean;
}

export interface Member {
  id: string;
  userId: string;
  memberCode: string;
  name: string;
  email: string;
  normalizedEmail?: string;
  phone: string;
  normalizedPhone?: string;
  address: string;
  role: UserRole;
  status: "ACTIVE" | "PENDING" | "INACTIVE" | "REJECTED" | "EXPIRED";
  joiningDate: string;
  totalSavings: number;
  totalLoanTaken: number;
  totalLoanRepaid: number;
  photoUrl?: string;
  username?: string;
  loginEnabled?: boolean;
  mustChangePassword?: boolean;
  nameEn?: string;
  fatherName?: string;
  motherName?: string;
  occupation?: string;
  nidNumber?: string;
  dateOfBirth?: string;
  gender?: string;
  bloodGroup?: string;
  areaName?: string;
  accountNumber?: string;
  scheduledSavingsDue?: number;
  pendingFineAmount?: number;
  fineReason?: string;
  specialPayableEnabled?: boolean;
  specialPayableAmount?: number;
  membershipValidityType?: string;
  membershipExpiryDate?: string;
  notes?: string;
}

export interface SavingsTransaction {
  id: string;
  transactionCode: string;
  memberId: string;
  memberUserId: string;
  memberName: string;
  memberCode: string;
  type: "DEPOSIT" | "WITHDRAWAL";
  amount: number;
  paymentMethod: PaymentMethod;
  depositDate: string;
  description: string;
  recordedBy: string;
  recordedByName: string;
  receiptNumber?: string;
  paymentRecordId?: string;
  status?: string;
  savingsType?: "DAILY" | "WEEKLY" | "MONTHLY" | "";
  durationCount?: number;
  durationUnit?: "DAY" | "WEEK" | "MONTH" | "";
  startDate?: string;
  endDate?: string;
  createdAtMs?: number;
}

export interface LoanRecord {
  id: string;
  loanCode: string;
  memberId: string;
  memberUserId: string;
  memberName: string;
  memberCode: string;
  principalAmount: number;
  interestRate: number;
  durationMonths: number;
  monthlyInstallment: number;
  totalPayable: number;
  paidAmount: number;
  remainingBalance: number;
  purpose: string;
  remarks: string;
  status: "PENDING" | "APPROVED" | "REJECTED" | "ACTIVE" | "COMPLETED" | "OVERDUE";
  applicationDate: string;
  approvedBy?: string;
  policyNumber?: string;
  disbursementMethod?: string;
  disbursementDate?: string;
  endDate?: string;
  disbursementRemarks?: string;
  createdAtMs?: number;
}

export interface LoanRepayment {
  id: string;
  repaymentCode: string;
  loanId: string;
  memberId: string;
  memberUserId: string;
  memberName: string;
  amount: number;
  paymentMethod: PaymentMethod;
  paymentDate: string;
  remarks: string;
  recordedBy: string;
  receiptNumber?: string;
  createdAtMs?: number;
}

export interface FdrAccount {
  id: string;
  fdrAccountNumber: string;
  memberId: string;
  memberUserId: string;
  memberCode: string;
  memberName: string;
  depositAmount: number;
  openingDate: string;
  maturityDate: string;
  durationMonths: number;
  annualInterestRate: number;
  profitCalculationMethod:
    | "SIMPLE"
    | "COMPOUND_YEARLY"
    | "COMPOUND_HALF_YEARLY"
    | "COMPOUND_QUARTERLY"
    | "COMPOUND_MONTHLY";
  expectedProfit: number;
  maturityAmount: number;
  paymentMethod: PaymentMethod;
  notes: string;
  status: "ACTIVE" | "MATURED" | "CLOSED" | "CANCELLED";
  closedDate?: string;
  closureRemarks: string;
  createdBy: string;
  createdByName: string;
  createdAtMs?: number;
}

export interface FdrOffer {
  id: string;
  offerCode: string;
  title: string;
  description?: string;
  minDepositAmount: number;
  maxDepositAmount: number;
  durationValue: number;
  durationUnit: "MONTHS" | "YEARS";
  durationMonths: number;
  profitRateType: "FIXED" | "RANGE";
  profitRatePercent: number;
  profitRateMin: number;
  profitRateMax: number;
  profitCalculationMethod: FdrAccount["profitCalculationMethod"];
  startDate?: string;
  endDate?: string;
  termsAndConditions?: string;
  audienceType: string;
  publishedAudienceKeys: string[];
  published: boolean;
  status: "PUBLISHED" | "UNPUBLISHED" | "CANCELLED";
}

export interface ExpenseRecord {
  id: string;
  expenseCode: string;
  category: string;
  amount: number;
  expenseDate: string;
  description: string;
  entryType?: "EXPENSE" | "INCOME";
  source?: string;
  recordedBy: string;
  recordedByName: string;
  createdAtMs?: number;
}

export interface MemberRequest {
  id: string;
  requestCode: string;
  memberId: string;
  memberUserId: string;
  memberName: string;
  memberCode: string;
  requestType: "LOAN" | "WITHDRAWAL" | "OTHER";
  amount: number;
  durationMonths: number;
  reason: string;
  status: "PENDING" | "APPROVED" | "REJECTED";
  adminComment: string;
  reviewedBy?: string;
  requestDate: string;
}

export interface NotificationItem {
  id: string;
  title: string;
  message: string;
  targetType: "ALL" | "MEMBER";
  targetUserId: string;
  targetMemberName: string;
  category: string;
  readByUids: string[];
  createdBy: string;
  createdByName: string;
  createdAtMs?: number;
}

export interface SocietyUpdate {
  id: string;
  title: string;
  content: string;
  category: "MEETING" | "POLICY" | "DIVIDEND" | "EVENT" | "NOTICE";
  published: boolean;
  authorId: string;
  authorName: string;
  imageUrl?: string;
  storagePath?: string;
  createdAtMs?: number;
}

export interface MediaGalleryPost {
  id: string;
  mediaCode: string;
  title: string;
  description: string;
  category: "PHOTO" | "POSTER" | "NOTICE" | "EVENT" | "ANNOUNCEMENT" | "DOCUMENT";
  status: "PUBLISHED" | "DRAFT";
  published: boolean;
  pinned: boolean;
  audienceType: "ALL" | "SELECTED";
  targetMemberUids: string[];
  publishedAudienceKeys: string[];
  mediaUrls: string[];
  storagePaths: string[];
  fileNames: string[];
  mimeTypes: string[];
  storageBackend: "FIREBASE_STORAGE" | "FIRESTORE_INLINE_FALLBACK";
  sendAnnouncement: boolean;
  authorId: string;
  authorName: string;
  uploadDate: string;
  createdAtMs?: number;
}

export interface DirectThread {
  id: string;
  threadCode: string;
  memberId: string;
  memberUserId: string;
  memberCode: string;
  memberName: string;
  memberPhone?: string;
  memberPhotoUrl?: string;
  lastMessageText: string;
  lastSenderRole: "ADMIN" | "MEMBER";
  lastSenderName: string;
  lastMessageAtIso: string;
  unreadForAdmin: number;
  unreadForMember: number;
  totalMessages: number;
}

export interface DirectMessage {
  id: string;
  messageCode: string;
  threadId: string;
  memberId: string;
  memberUserId: string;
  senderUid: string;
  senderRole: "ADMIN" | "MEMBER";
  senderName: string;
  text: string;
  sentDateTimeIso: string;
  readByAdmin: boolean;
  readByMember: boolean;
  createdAtMs?: number;
}

export interface SavingsProfitPlan {
  id: string;
  planCode: string;
  planName: string;
  monthlySavings: number;
  durationValue: number;
  durationUnit: "MONTHS" | "YEARS";
  totalMonths: number;
  totalPrincipal: number;
  profitRatePercent: number;
  profitAmount: number;
  totalMaturityAmount: number;
  published: boolean;
  status: "PUBLISHED" | "UNPUBLISHED";
}

export interface SocietySettings {
  societyNameBn: string;
  societyNameEn: string;
  logoUri: string;
  contactPhone: string;
  contactEmail: string;
  address: string;
  currencyCode: string;
  currencySymbol: string;
  defaultInterestRate: number;
  monthlySavingsTarget: number;
  allowMemberLoanRequests: boolean;
  allowMemberWithdrawals: boolean;
  memberHomepageEnabled: boolean;
  mediaCommentsEnabled: boolean;
  memberDirectChatEnabled: boolean;
  memberAutoSmsEnabled: boolean;
  savingsProfitRatePrimary: number;
  savingsProfitRateSecondary: number;
  savingsCalculatorRuleNote: string;
  appTaglineBn: string;
  updatedBy: string;
}

export interface SmsLogRecord {
  id: string;
  smsCode: string;
  recipientMemberId: string;
  recipientMemberCode: string;
  recipientName: string;
  phoneNumber: string;
  subject: string;
  message: string;
  simDisplayName: string;
  status: string;
  errorMessage: string;
  sentDateTime: string;
}

export interface ActivityLog {
  id: string;
  action: string;
  entityType: string;
  entityId: string;
  details: string;
  actorId: string;
  actorName: string;
  actorRole: UserRole;
  createdAtMs?: number;
}
