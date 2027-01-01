import {
  collection,
  doc,
  getDoc,
  getDocs,
  increment,
  onSnapshot,
  orderBy,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  deleteDoc,
  where,
  writeBatch,
  type Unsubscribe
} from "firebase/firestore";
import { getDownloadURL, ref, uploadBytes } from "firebase/storage";
import { db, storage, getAuthBackendUrl, auth } from "../lib/firebase";
import {
  SAVINGS_TERM_META,
  calculateMaturityDate,
  calculateSavingsEndDate,
  computeFdrBreakdown,
  computeLoanTotals,
  currentIsoDateTime,
  generateCode,
  normalizeIsoDate,
  round2,
  todayIsoDate
} from "../lib/calculations.mjs";
import type {
  ActivityLog,
  AuthSessionState,
  DirectMessage,
  DirectThread,
  ExpenseRecord,
  FdrAccount,
  FdrOffer,
  LoanRecord,
  LoanRepayment,
  MediaGalleryPost,
  Member,
  MemberRequest,
  NotificationItem,
  PaymentMethod,
  SavingsProfitPlan,
  SavingsTransaction,
  SmsLogRecord,
  SocietySettings,
  SocietyUpdate
} from "../types/society";

export const DEFAULT_SOCIETY_SETTINGS: SocietySettings = {
  societyNameBn: "বন্ধু মহল আস্থা ক্ষুদ্র ব্যবসায়ী সমিতি",
  societyNameEn: "Bondhu Mohol Astha Khudro Babosayi Somiti",
  logoUri: "",
  contactPhone: "+880 1700-000000",
  contactEmail: "contact@asthasomiti.org",
  address: "ঢাকা, বাংলাদেশ",
  currencyCode: "BDT",
  currencySymbol: "৳",
  defaultInterestRate: 5,
  monthlySavingsTarget: 1000,
  allowMemberLoanRequests: true,
  allowMemberWithdrawals: true,
  memberHomepageEnabled: true,
  mediaCommentsEnabled: true,
  memberDirectChatEnabled: true,
  memberAutoSmsEnabled: true,
  savingsProfitRatePrimary: 10,
  savingsProfitRateSecondary: 12,
  savingsCalculatorRuleNote: "বার্ষিক মুনাফার হার ও সময়কাল অনুযায়ী প্রাপ্য মুনাফা হিসাব করা হয়।",
  appTaglineBn: "স্বচ্ছ সঞ্চয়, নিরাপদ ঋণ ও নির্ভরযোগ্য সমবায় সেবা",
  updatedBy: ""
};

export interface SocietyDataBundle {
  settings: SocietySettings;
  currentMember: Member | null;
  members: Member[];
  savings: SavingsTransaction[];
  loans: LoanRecord[];
  repayments: LoanRepayment[];
  fdrAccounts: FdrAccount[];
  fdrOffers: FdrOffer[];
  expenses: ExpenseRecord[];
  requests: MemberRequest[];
  notifications: NotificationItem[];
  updates: SocietyUpdate[];
  mediaPosts: MediaGalleryPost[];
  directThreads: DirectThread[];
  directMessages: DirectMessage[];
  savingsProfitPlans: SavingsProfitPlan[];
  smsLogs: SmsLogRecord[];
  activityLogs: ActivityLog[];
}

export const EMPTY_SOCIETY_BUNDLE: SocietyDataBundle = {
  settings: DEFAULT_SOCIETY_SETTINGS,
  currentMember: null,
  members: [],
  savings: [],
  loans: [],
  repayments: [],
  fdrAccounts: [],
  fdrOffers: [],
  expenses: [],
  requests: [],
  notifications: [],
  updates: [],
  mediaPosts: [],
  directThreads: [],
  directMessages: [],
  savingsProfitPlans: [],
  smsLogs: [],
  activityLogs: []
};

function tsToMs(val: unknown): number {
  if (val && typeof val === "object" && "toMillis" in val && typeof (val as { toMillis: () => number }).toMillis === "function") {
    return (val as { toMillis: () => number }).toMillis();
  }
  return 0;
}

function mapDocs<T>(docs: Array<{ id: string; data: () => Record<string, unknown> }>): T[] {
  return docs.map((d) => {
    const raw = d.data();
    return {
      ...raw,
      id: d.id,
      createdAtMs: tsToMs(raw.createdAt)
    } as T;
  });
}

export function subscribeSocietyData(
  session: AuthSessionState,
  onUpdate: (patch: Partial<SocietyDataBundle>) => void,
  onError: (msg: string) => void
): () => void {
  const unsubs: Unsubscribe[] = [];
  const safeSub = (unsub: Unsubscribe) => unsubs.push(unsub);

  safeSub(
    onSnapshot(
      doc(db, "society_settings", "general"),
      (snap) => {
        if (snap.exists()) {
          onUpdate({ settings: { ...DEFAULT_SOCIETY_SETTINGS, ...(snap.data() as Partial<SocietySettings>) } });
        }
      },
      (err) => onError(`Settings sync: ${err.message}`)
    )
  );

  // Notifications & Updates (always safe for Admin and Member when enabled)
  safeSub(
    onSnapshot(
      query(collection(db, "updates"), orderBy("createdAt", "desc")),
      (snap) => onUpdate({ updates: mapDocs<SocietyUpdate>(snap.docs) }),
      () => {}
    )
  );
  safeSub(
    onSnapshot(
      query(collection(db, "notifications"), orderBy("createdAt", "desc")),
      (snap) => onUpdate({ notifications: mapDocs<NotificationItem>(snap.docs) }),
      () => {}
    )
  );
  safeSub(
    onSnapshot(
      query(collection(db, "media_gallery"), orderBy("createdAt", "desc")),
      (snap) => onUpdate({ mediaPosts: mapDocs<MediaGalleryPost>(snap.docs) }),
      () => {}
    )
  );
  safeSub(
    onSnapshot(
      query(collection(db, "savings_profit_plans"), orderBy("createdAt", "desc")),
      (snap) => onUpdate({ savingsProfitPlans: mapDocs<SavingsProfitPlan>(snap.docs) }),
      () => {}
    )
  );
  safeSub(
    onSnapshot(
      query(collection(db, "fdr_offers"), orderBy("createdAt", "desc")),
      (snap) => onUpdate({ fdrOffers: mapDocs<FdrOffer>(snap.docs) }),
      () => {}
    )
  );

  if (session.isAdmin) {
    safeSub(
      onSnapshot(
        query(collection(db, "members"), orderBy("createdAt", "desc")),
        (snap) => {
          const members = mapDocs<Member>(snap.docs);
          const currentMember = members.find((m) => m.userId === session.uid || m.id === session.uid) ?? null;
          onUpdate({ members, currentMember });
        },
        (err) => onError(`Members sync: ${err.message}`)
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "savings_transactions"), orderBy("createdAt", "desc")),
        (snap) => onUpdate({ savings: mapDocs<SavingsTransaction>(snap.docs) }),
        (err) => onError(`Savings sync: ${err.message}`)
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "loans"), orderBy("createdAt", "desc")),
        (snap) => onUpdate({ loans: mapDocs<LoanRecord>(snap.docs) }),
        () => {}
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "loan_repayments"), orderBy("createdAt", "desc")),
        (snap) => onUpdate({ repayments: mapDocs<LoanRepayment>(snap.docs) }),
        () => {}
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "fdr_accounts"), orderBy("createdAt", "desc")),
        (snap) => onUpdate({ fdrAccounts: mapDocs<FdrAccount>(snap.docs) }),
        () => {}
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "expenses"), orderBy("createdAt", "desc")),
        (snap) => onUpdate({ expenses: mapDocs<ExpenseRecord>(snap.docs) }),
        () => {}
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "member_requests"), orderBy("createdAt", "desc")),
        (snap) => onUpdate({ requests: mapDocs<MemberRequest>(snap.docs) }),
        () => {}
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "direct_threads"), orderBy("updatedAt", "desc")),
        (snap) => onUpdate({ directThreads: mapDocs<DirectThread>(snap.docs) }),
        () => {}
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "direct_messages"), orderBy("createdAt", "asc")),
        (snap) => onUpdate({ directMessages: mapDocs<DirectMessage>(snap.docs) }),
        () => {}
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "sms_logs"), orderBy("createdAt", "desc")),
        (snap) => onUpdate({ smsLogs: mapDocs<SmsLogRecord>(snap.docs) }),
        () => {}
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "activity_logs"), orderBy("createdAt", "desc")),
        (snap) => onUpdate({ activityLogs: mapDocs<ActivityLog>(snap.docs) }),
        () => {}
      )
    );
  } else {
    // Member-scoped queries matching firestore.rules zero-trust owner filters
    safeSub(
      onSnapshot(
        query(collection(db, "members"), where("userId", "==", session.uid)),
        (snap) => {
          const members = mapDocs<Member>(snap.docs);
          onUpdate({ members, currentMember: members[0] ?? null });
        },
        () => {}
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "savings_transactions"), where("memberUserId", "==", session.uid)),
        (snap) => {
          const rows = mapDocs<SavingsTransaction>(snap.docs).sort((a, b) => (b.createdAtMs ?? 0) - (a.createdAtMs ?? 0));
          onUpdate({ savings: rows });
        },
        () => {}
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "loans"), where("memberUserId", "==", session.uid)),
        (snap) => {
          const rows = mapDocs<LoanRecord>(snap.docs).sort((a, b) => (b.createdAtMs ?? 0) - (a.createdAtMs ?? 0));
          onUpdate({ loans: rows });
        },
        () => {}
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "loan_repayments"), where("memberUserId", "==", session.uid)),
        (snap) => onUpdate({ repayments: mapDocs<LoanRepayment>(snap.docs) }),
        () => {}
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "fdr_accounts"), where("memberUserId", "==", session.uid)),
        (snap) => onUpdate({ fdrAccounts: mapDocs<FdrAccount>(snap.docs) }),
        () => {}
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "member_requests"), where("memberUserId", "==", session.uid)),
        (snap) => onUpdate({ requests: mapDocs<MemberRequest>(snap.docs) }),
        () => {}
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "direct_threads"), where("memberUserId", "==", session.uid)),
        (snap) => onUpdate({ directThreads: mapDocs<DirectThread>(snap.docs) }),
        () => {}
      )
    );
    safeSub(
      onSnapshot(
        query(collection(db, "direct_messages"), where("memberUserId", "==", session.uid)),
        (snap) => {
          const rows = mapDocs<DirectMessage>(snap.docs).sort((a, b) => (a.createdAtMs ?? 0) - (b.createdAtMs ?? 0));
          onUpdate({ directMessages: rows });
        },
        () => {}
      )
    );
  }

  return () => {
    for (const unsub of unsubs) {
      try {
        unsub();
      } catch {
        // ignore cleanup error
      }
    }
  };
}

async function writeAuditLog(
  session: AuthSessionState,
  action: string,
  entityType: string,
  entityId: string,
  details: string
): Promise<void> {
  const logRef = doc(collection(db, "activity_logs"));
  await setDoc(logRef, {
    action: action.slice(0, 100),
    entityType: entityType.slice(0, 50),
    entityId: entityId.slice(0, 128),
    details: details.slice(0, 500),
    actorId: session.uid,
    actorName: (session.displayName || "ব্যবহারকারী").slice(0, 100),
    actorRole: session.isAdmin ? "SUPER_ADMIN" : "MEMBER",
    createdAt: serverTimestamp()
  });
}

// -----------------------------------------------------------------------------
// Storage Uploads (Compliant with storage.rules: <= 15 MB, jpg/png/webp/pdf)
// -----------------------------------------------------------------------------

export async function uploadMediaFileToStorage(
  folder: "media_gallery" | "announcement_media" | "society_branding" | "member_photos",
  file: File
): Promise<{ url: string; storagePath: string }> {
  const allowedTypes = new Set(["image/jpeg", "image/jpg", "image/png", "image/webp", "application/pdf"]);
  if (!allowedTypes.has(file.type)) {
    throw new Error("শুধুমাত্র JPG, PNG, WebP বা PDF ফাইল আপলোড করা যাবে।");
  }
  if (file.size <= 0 || file.size > 15 * 1024 * 1024) {
    throw new Error("ফাইলের আকার সর্বোচ্চ ১৫ MB হতে পারবে।");
  }
  const cleanName = file.name.replace(/[^a-zA-Z0-9._-]/g, "_").slice(-80);
  const storagePath = `${folder}/${Date.now()}_${cleanName}`;
  const storageRef = ref(storage, storagePath);
  await uploadBytes(storageRef, file, { contentType: file.type });
  const url = await getDownloadURL(storageRef);
  return { url, storagePath };
}

// -----------------------------------------------------------------------------
// Member Management
// -----------------------------------------------------------------------------

export async function createMemberByAdmin(
  session: AuthSessionState,
  input: {
    name: string;
    memberCode?: string;
    phone: string;
    email?: string;
    address: string;
    occupation?: string;
    nidNumber?: string;
    areaName?: string;
    initialDeposit?: number;
    joiningDate?: string;
  }
): Promise<string> {
  const name = input.name.trim().slice(0, 100);
  if (name.length < 2) throw new Error("সদস্যের নাম কমপক্ষে ২ অক্ষরের হতে হবে।");
  const memberCode = (input.memberCode?.trim() || generateCode("MEM")).toUpperCase().slice(0, 32);
  const email = (input.email || "").trim().slice(0, 120);
  const phone = input.phone.trim().slice(0, 30);
  const address = (input.address.trim() || "বাংলাদেশ").slice(0, 250);
  const joiningDate = (input.joiningDate || todayIsoDate()).slice(0, 20);
  const initialSavings = Math.max(0, round2(input.initialDeposit ?? 0));

  const memberRef = doc(collection(db, "members"));
  await setDoc(memberRef, {
    userId: "",
    memberCode,
    name,
    email,
    normalizedEmail: email.toLowerCase(),
    phone,
    normalizedPhone: phone.replace(/\s+/g, ""),
    address,
    occupation: (input.occupation || "").trim().slice(0, 100),
    nidNumber: (input.nidNumber || "").trim().slice(0, 40),
    areaName: (input.areaName || "").trim().slice(0, 100),
    role: "MEMBER",
    status: "ACTIVE",
    joiningDate,
    totalSavings: initialSavings,
    totalLoanTaken: 0,
    totalLoanRepaid: 0,
    preCreated: true,
    accountLinked: false,
    loginEnabled: true,
    commentsDisabled: false,
    updatedBy: session.uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  if (initialSavings > 0) {
    const txCode = generateCode("SAV");
    const txRef = doc(collection(db, "savings_transactions"));
    await setDoc(txRef, {
      transactionCode: txCode,
      memberId: memberRef.id,
      memberUserId: "",
      memberName: name,
      memberCode,
      type: "DEPOSIT",
      amount: initialSavings,
      paymentMethod: "CASH",
      depositDate: joiningDate,
      description: "সদস্য ভর্তিকালীন প্রারম্ভিক সঞ্চয় জমা",
      recordedBy: session.uid,
      recordedByName: (session.displayName || "সুপার এডমিন").slice(0, 100),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  }

  await writeAuditLog(
    session,
    "MEMBER_CREATED",
    "members",
    memberRef.id,
    `নতুন সদস্য যোগ: ${name} (${memberCode})`
  );
  return memberRef.id;
}

export async function updateMemberProfileAdmin(
  session: AuthSessionState,
  member: Member,
  patch: Partial<Member>
): Promise<void> {
  const memberRef = doc(db, "members", member.id);
  const cleanEmail = (patch.email ?? member.email ?? "").trim().slice(0, 120);
  const cleanPhone = (patch.phone ?? member.phone ?? "").trim().slice(0, 30);
  await updateDoc(memberRef, {
    name: (patch.name ?? member.name).trim().slice(0, 100),
    memberCode: (patch.memberCode ?? member.memberCode).trim().slice(0, 32),
    phone: cleanPhone,
    normalizedPhone: cleanPhone.replace(/\s+/g, ""),
    email: cleanEmail,
    normalizedEmail: cleanEmail.toLowerCase(),
    address: (patch.address ?? member.address).trim().slice(0, 250),
    status: patch.status ?? member.status,
    occupation: (patch.occupation ?? member.occupation ?? "").trim().slice(0, 100),
    nidNumber: (patch.nidNumber ?? member.nidNumber ?? "").trim().slice(0, 40),
    areaName: (patch.areaName ?? member.areaName ?? "").trim().slice(0, 100),
    photoUrl: (patch.photoUrl ?? member.photoUrl ?? "").slice(0, 140000),
    loginEnabled: patch.loginEnabled ?? member.loginEnabled ?? true,
    updatedBy: session.uid,
    updatedAt: serverTimestamp()
  });
  await writeAuditLog(session, "MEMBER_UPDATED", "members", member.id, `সদস্য তথ্য হালনাগাদ: ${member.name} (${member.memberCode})`);
}

export async function setMemberLoginViaBackend(
  member: Member,
  loginEnabled: boolean
): Promise<void> {
  const backendUrl = getAuthBackendUrl();
  const token = await auth.currentUser?.getIdToken(true);
  if (backendUrl && token && member.userId) {
    const res = await fetch(`${backendUrl}/admin/set-member-login-access`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${token}`
      },
      body: JSON.stringify({ memberId: member.id, userId: member.userId, loginEnabled })
    });
    if (!res.ok) {
      const payload = await res.json().catch(() => ({}));
      throw new Error(payload.error || "লগইন স্ট্যাটাস পরিবর্তন ব্যর্থ হয়েছে।");
    }
    return;
  }
  await updateDoc(doc(db, "members", member.id), {
    loginEnabled,
    updatedAt: serverTimestamp()
  });
}

// -----------------------------------------------------------------------------
// Savings Transactions (Deposits / Withdrawals / Edit / Delete)
// -----------------------------------------------------------------------------

export async function recordSavingsTransaction(
  session: AuthSessionState,
  input: {
    member: Member;
    type: "DEPOSIT" | "WITHDRAWAL";
    amount: number;
    paymentMethod: PaymentMethod;
    depositDate: string;
    description: string;
    customCode?: string;
    savingsType?: "DAILY" | "WEEKLY" | "MONTHLY" | "";
    durationCount?: number;
    startDate?: string;
    endDate?: string;
  }
): Promise<string> {
  const amount = round2(input.amount);
  if (amount <= 0 || amount > 100_000_000) {
    throw new Error("সঠিক টাকার পরিমাণ লিখুন।");
  }
  if (input.type === "WITHDRAWAL" && amount > input.member.totalSavings) {
    throw new Error(`পর্যাপ্ত সঞ্চয় ব্যালেন্স নেই (বর্তমান: ৳${input.member.totalSavings})।`);
  }
  const normalizedDepositDate = normalizeIsoDate(input.depositDate || todayIsoDate()) || todayIsoDate();
  const normalizedTypeKey = String(input.savingsType || "").trim().toUpperCase() as keyof typeof SAVINGS_TERM_META;
  const termMeta = normalizedTypeKey ? SAVINGS_TERM_META[normalizedTypeKey] : undefined;
  const rawDurationCount = Number(input.durationCount ?? 0);

  if (termMeta || rawDurationCount > 0) {
    if (!termMeta) {
      throw new Error("সঞ্চয়ের সঠিক ধরন (দৈনিক, সাপ্তাহিক বা মাসিক) নির্বাচন করুন।");
    }
    if (!Number.isInteger(rawDurationCount) || rawDurationCount < 1 || rawDurationCount > 10000) {
      throw new Error("মেয়াদের সংখ্যা ১ বা তার বেশি পূর্ণসংখ্যা লিখুন।");
    }
  }

  const normalizedStart = termMeta
    ? (normalizeIsoDate(input.startDate || normalizedDepositDate) || "")
    : "";
  if (termMeta && !normalizedStart) {
    throw new Error("সঠিক শুরুর তারিখ (YYYY-MM-DD) দিন।");
  }
  const calculatedEnd = termMeta
    ? calculateSavingsEndDate(normalizedStart, termMeta.code, rawDurationCount)
    : "";
  if (termMeta && !calculatedEnd) {
    throw new Error("শেষের তারিখ হিসাব করা যায়নি।");
  }

  const txCode = (input.customCode?.trim() || generateCode(input.type === "DEPOSIT" ? "SAV" : "WDR")).slice(0, 40);
  const receiptNo = input.type === "DEPOSIT" ? generateCode("RCP") : "";
  const txRef = doc(collection(db, "savings_transactions"));
  const memberRef = doc(db, "members", input.member.id);
  const actorName = (session.displayName || "সুপার এডমিন").slice(0, 100);
  const safeCode = input.member.memberCode.length >= 2 ? input.member.memberCode.slice(0, 32) : "BMAS-MEM";

  const payload: Record<string, unknown> = {
    transactionCode: txCode,
    memberId: input.member.id,
    memberUserId: (input.member.userId || "").slice(0, 128),
    memberName: input.member.name.slice(0, 100),
    memberCode: safeCode,
    type: input.type,
    amount,
    paymentMethod: input.paymentMethod,
    depositDate: normalizedDepositDate.slice(0, 20),
    description: (input.description.trim() || (input.type === "DEPOSIT" ? "সঞ্চয় জমা" : "সঞ্চয় উত্তোলন")).slice(0, 300),
    recordedBy: session.uid,
    recordedByName: actorName,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (receiptNo) payload.receiptNumber = receiptNo;
  if (termMeta && rawDurationCount > 0) {
    payload.savingsType = termMeta.code;
    payload.durationCount = rawDurationCount;
    payload.durationUnit = termMeta.unitCode;
    payload.startDate = normalizedStart;
    payload.endDate = calculatedEnd;
  }

  const batch = writeBatch(db);
  batch.set(txRef, payload);
  batch.update(memberRef, {
    totalSavings: increment(input.type === "DEPOSIT" ? amount : -amount),
    updatedAt: serverTimestamp()
  });

  if (receiptNo) {
    batch.set(doc(db, "e_receipts", receiptNo), {
      receiptNumber: receiptNo,
      memberId: input.member.id,
      memberUserId: input.member.userId || "",
      memberName: input.member.name.slice(0, 100),
      memberCode: safeCode,
      category: "SAVINGS_DEPOSIT",
      transactionId: txCode,
      paymentMethod: input.paymentMethod,
      amount,
      approvedByAdminName: actorName,
      status: "CONFIRMED",
      notes: String(payload.description).slice(0, 300),
      issuedAtText: currentIsoDateTime(),
      createdAt: serverTimestamp()
    });
  }

  await batch.commit();

  if (input.member.userId) {
    const actionLabel = input.type === "DEPOSIT" ? "সঞ্চয় জমা হয়েছে" : "সঞ্চয় উত্তোলন হয়েছে";
    await createNotification(session, {
      title: actionLabel,
      message: `৳${amount} ${actionLabel} (${input.paymentMethod})। লেনদেন আইডি: ${txCode}`,
      targetType: "MEMBER",
      targetUserId: input.member.userId,
      targetMemberName: input.member.name,
      category: "SAVINGS"
    }).catch(() => {});
  }

  await writeAuditLog(
    session,
    input.type === "DEPOSIT" ? "SAVINGS_DEPOSIT" : "SAVINGS_WITHDRAWAL",
    "savings_transactions",
    txRef.id,
    `${input.member.name} (${safeCode}): ৳${amount} [${txCode}]`
  );

  return txCode;
}

export async function deleteSavingsTransactionAdmin(
  session: AuthSessionState,
  tx: SavingsTransaction
): Promise<void> {
  if (tx.paymentRecordId || tx.transactionCode.startsWith("PAY-")) {
    throw new Error("অনলাইন গেটওয়ে পেমেন্টের মূল রেকর্ড সরাসরি মুছে ফেলা যাবে না।");
  }
  const txRef = doc(db, "savings_transactions", tx.id);
  const memberRef = doc(db, "members", tx.memberId);

  await runTransaction(db, async (trx) => {
    const txSnap = await trx.get(txRef);
    if (!txSnap.exists()) throw new Error("লেনদেনটি পাওয়া যায়নি।");
    const memberSnap = await trx.get(memberRef);
    if (memberSnap.exists()) {
      const current = Number(memberSnap.data()?.totalSavings ?? 0);
      const effect = tx.type === "DEPOSIT" ? tx.amount : -tx.amount;
      const next = round2(current - effect);
      if (next < 0) throw new Error("এই লেনদেন মুছলে সদস্যের সঞ্চয় ব্যালেন্স ঋণাত্মক হয়ে যাবে।");
      trx.update(memberRef, {
        totalSavings: next,
        updatedBy: session.uid,
        updatedAt: serverTimestamp()
      });
    }
    if (tx.receiptNumber) {
      trx.delete(doc(db, "e_receipts", tx.receiptNumber));
    }
    trx.delete(txRef);
  });

  await writeAuditLog(
    session,
    "SAVINGS_DELETED_BY_ADMIN",
    "savings_transactions",
    tx.id,
    `মুছে ফেলা হয়েছে: ${tx.memberName} ৳${tx.amount} [${tx.transactionCode}]`
  );
}

// -----------------------------------------------------------------------------
// Loans & Repayments
// -----------------------------------------------------------------------------

export async function createLoanByAdminOrMember(
  session: AuthSessionState,
  input: {
    member: Member;
    principalAmount: number;
    interestRate: number;
    durationMonths: number;
    purpose: string;
    remarks?: string;
    initialStatus?: "PENDING" | "ACTIVE" | "APPROVED";
    disbursementMethod?: PaymentMethod;
  }
): Promise<string> {
  const principal = round2(input.principalAmount);
  if (principal <= 0) throw new Error("ঋণের পরিমাণ সঠিক নয়।");
  const { totalPayable, monthlyInstallment } = computeLoanTotals({
    principalAmount: principal,
    interestRate: input.interestRate,
    durationMonths: input.durationMonths
  });
  const finalStatus = session.isAdmin ? (input.initialStatus ?? "ACTIVE") : "PENDING";
  const loanCode = generateCode("LN");
  const loanRef = doc(collection(db, "loans"));
  const safeCode = input.member.memberCode.length >= 2 ? input.member.memberCode.slice(0, 32) : "BMAS-MEM";

  const payload: Record<string, unknown> = {
    loanCode,
    memberId: input.member.id,
    memberUserId: session.isAdmin ? (input.member.userId || "") : session.uid,
    memberName: input.member.name.slice(0, 100),
    memberCode: safeCode,
    principalAmount: principal,
    interestRate: round2(input.interestRate),
    durationMonths: Math.trunc(input.durationMonths),
    monthlyInstallment,
    totalPayable,
    paidAmount: 0,
    remainingBalance: totalPayable,
    purpose: input.purpose.trim().slice(0, 200),
    remarks: (input.remarks || "").trim().slice(0, 300),
    status: finalStatus,
    applicationDate: todayIsoDate(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };

  if (session.isAdmin && finalStatus !== "PENDING") {
    payload.approvedBy = session.uid;
    payload.disbursementMethod = input.disbursementMethod || "CASH";
    payload.disbursementDate = todayIsoDate();
  }

  const batch = writeBatch(db);
  batch.set(loanRef, payload);
  if (session.isAdmin && finalStatus === "ACTIVE") {
    batch.update(doc(db, "members", input.member.id), {
      totalLoanTaken: increment(principal),
      updatedAt: serverTimestamp()
    });
  }
  await batch.commit();

  await writeAuditLog(
    session,
    session.isAdmin ? "LOAN_CREATED_ADMIN" : "LOAN_APPLIED",
    "loans",
    loanRef.id,
    `${input.member.name} — ৳${principal} (${finalStatus}) [${loanCode}]`
  );
  return loanCode;
}

export async function updateLoanStatusAdmin(
  session: AuthSessionState,
  loan: LoanRecord,
  newStatus: LoanRecord["status"]
): Promise<void> {
  const loanRef = doc(db, "loans", loan.id);
  const memberRef = doc(db, "members", loan.memberId);

  const wasDisbursed = ["ACTIVE", "OVERDUE", "COMPLETED"].includes(loan.status);
  const nowDisbursed = ["ACTIVE", "OVERDUE", "COMPLETED"].includes(newStatus);
  const batch = writeBatch(db);
  batch.update(loanRef, {
    status: newStatus,
    approvedBy: session.uid,
    disbursementDate: loan.disbursementDate || (nowDisbursed ? todayIsoDate() : ""),
    updatedAt: serverTimestamp()
  });
  if (!wasDisbursed && nowDisbursed) {
    batch.update(memberRef, {
      totalLoanTaken: increment(loan.principalAmount),
      updatedAt: serverTimestamp()
    });
  }
  await batch.commit();
  await writeAuditLog(session, "LOAN_STATUS_UPDATED", "loans", loan.id, `${loan.loanCode} -> ${newStatus}`);
}

export async function recordLoanRepaymentAdmin(
  session: AuthSessionState,
  input: {
    loan: LoanRecord;
    amount: number;
    paymentMethod: PaymentMethod;
    paymentDate: string;
    remarks?: string;
  }
): Promise<string> {
  const amount = round2(input.amount);
  if (amount <= 0) throw new Error("কিস্তির পরিমাণ ০-এর বেশি হতে হবে।");
  if (input.loan.totalPayable > 0 && amount > input.loan.remainingBalance + 1) {
    throw new Error(`বকেয়া পরিমাণ ৳${input.loan.remainingBalance}-এর বেশি পরিশোধ করা যাবে না।`);
  }

  const repCode = generateCode("LPY");
  const receiptNo = generateCode("RCP");
  const repRef = doc(collection(db, "loan_repayments"));
  const loanRef = doc(db, "loans", input.loan.id);
  const totalPay = Math.max(input.loan.totalPayable, input.loan.paidAmount + amount);
  const newPaid = Math.min(totalPay, round2(input.loan.paidAmount + amount));
  const newRemaining = Math.max(0, round2(totalPay - newPaid));
  const newStatus = newRemaining <= 0.5 ? "COMPLETED" : "ACTIVE";
  const actorName = (session.displayName || "সুপার এডমিন").slice(0, 100);

  const batch = writeBatch(db);
  batch.set(repRef, {
    repaymentCode: repCode,
    loanId: input.loan.id,
    memberId: input.loan.memberId,
    memberUserId: input.loan.memberUserId || "",
    memberName: input.loan.memberName.slice(0, 100),
    amount,
    paymentMethod: input.paymentMethod,
    paymentDate: (input.paymentDate || todayIsoDate()).slice(0, 20),
    remarks: (input.remarks || "").trim().slice(0, 250),
    recordedBy: session.uid,
    receiptNumber: receiptNo,
    createdAt: serverTimestamp()
  });
  batch.update(loanRef, {
    paidAmount: newPaid,
    remainingBalance: newRemaining,
    status: newStatus,
    updatedAt: serverTimestamp()
  });
  if (input.loan.memberId) {
    batch.update(doc(db, "members", input.loan.memberId), {
      totalLoanRepaid: increment(amount),
      updatedAt: serverTimestamp()
    });
  }
  batch.set(doc(db, "e_receipts", receiptNo), {
    receiptNumber: receiptNo,
    memberId: input.loan.memberId,
    memberUserId: input.loan.memberUserId || "",
    memberName: input.loan.memberName.slice(0, 100),
    memberCode: input.loan.memberCode || "MEM",
    category: "LOAN_INSTALLMENT",
    transactionId: repCode,
    paymentMethod: input.paymentMethod,
    amount,
    approvedByAdminName: actorName,
    status: "CONFIRMED",
    notes: `ঋণ (${input.loan.loanCode}) কিস্তি পরিশোধ`.slice(0, 300),
    issuedAtText: currentIsoDateTime(),
    createdAt: serverTimestamp()
  });
  await batch.commit();

  await writeAuditLog(
    session,
    "LOAN_REPAYMENT",
    "loan_repayments",
    repRef.id,
    `${input.loan.memberName} (${input.loan.loanCode}): ৳${amount} [${repCode}]`
  );
  return repCode;
}

// -----------------------------------------------------------------------------
// FDR Accounts & Offers
// -----------------------------------------------------------------------------

export async function createFdrAccountAdmin(
  session: AuthSessionState,
  input: {
    member: Member;
    fdrAccountNumber?: string;
    depositAmount: number;
    openingDate: string;
    durationMonths: number;
    annualInterestRate: number;
    profitCalculationMethod: FdrAccount["profitCalculationMethod"];
    paymentMethod: PaymentMethod;
    notes?: string;
  }
): Promise<string> {
  const fdrNo = (input.fdrAccountNumber?.trim() || generateCode("FDR")).toUpperCase().slice(0, 40);
  const openingDate = (input.openingDate || todayIsoDate()).slice(0, 20);
  const maturityDate = calculateMaturityDate(openingDate, input.durationMonths);
  const calc = computeFdrBreakdown({
    depositAmount: input.depositAmount,
    annualInterestRate: input.annualInterestRate,
    durationMonths: input.durationMonths,
    method: input.profitCalculationMethod
  });
  const initialStatus = maturityDate <= todayIsoDate() ? "MATURED" : "ACTIVE";
  const fdrRef = doc(db, "fdr_accounts", fdrNo);
  const existing = await getDoc(fdrRef);
  if (existing.exists()) {
    throw new Error(`এই এফডিআর নম্বর (${fdrNo}) আগেই ব্যবহৃত হয়েছে।`);
  }

  await setDoc(fdrRef, {
    fdrAccountNumber: fdrNo,
    memberId: input.member.id,
    memberUserId: input.member.userId || "",
    memberCode: input.member.memberCode.slice(0, 32),
    memberName: input.member.name.slice(0, 100),
    depositAmount: calc.depositAmount,
    openingDate,
    maturityDate,
    durationMonths: calc.durationMonths,
    annualInterestRate: calc.annualInterestRate,
    profitCalculationMethod: calc.method,
    expectedProfit: calc.expectedProfit,
    maturityAmount: calc.maturityAmount,
    paymentMethod: input.paymentMethod,
    notes: (input.notes || "").trim().slice(0, 400),
    status: initialStatus,
    closureRemarks: "",
    createdBy: session.uid,
    createdByName: (session.displayName || "সুপার এডমিন").slice(0, 100),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  await writeAuditLog(
    session,
    "FDR_CREATED",
    "fdr_accounts",
    fdrNo,
    `${input.member.name} — ৳${calc.depositAmount} (${calc.durationMonths} মাস) [${fdrNo}]`
  );
  return fdrNo;
}

export async function closeFdrAccountAdmin(
  session: AuthSessionState,
  fdr: FdrAccount,
  closureStatus: "CLOSED" | "CANCELLED",
  closureRemarks: string
): Promise<void> {
  await updateDoc(doc(db, "fdr_accounts", fdr.id), {
    status: closureStatus,
    closedDate: todayIsoDate(),
    closureRemarks: closureRemarks.trim().slice(0, 300),
    closedBy: session.uid,
    updatedAt: serverTimestamp()
  });
  await writeAuditLog(session, `FDR_${closureStatus}`, "fdr_accounts", fdr.id, `${fdr.fdrAccountNumber} (${closureStatus})`);
}

export async function createFdrOfferAdmin(
  session: AuthSessionState,
  input: {
    title: string;
    description: string;
    minDepositAmount: number;
    maxDepositAmount: number;
    durationMonths: number;
    profitRatePercent: number;
    profitCalculationMethod: FdrAccount["profitCalculationMethod"];
    endDate?: string;
  }
): Promise<string> {
  const offerCode = generateCode("FDROF");
  await setDoc(doc(db, "fdr_offers", offerCode), {
    offerCode,
    title: input.title.trim().slice(0, 120),
    description: input.description.trim().slice(0, 800),
    minDepositAmount: round2(input.minDepositAmount),
    maxDepositAmount: round2(input.maxDepositAmount),
    durationValue: input.durationMonths,
    durationUnit: "MONTHS",
    durationMonths: Math.trunc(input.durationMonths),
    profitRateType: "FIXED",
    profitRatePercent: round2(input.profitRatePercent),
    profitRateMin: round2(input.profitRatePercent),
    profitRateMax: round2(input.profitRatePercent),
    profitCalculationMethod: input.profitCalculationMethod,
    startDate: todayIsoDate(),
    endDate: (input.endDate || "").trim().slice(0, 20),
    audienceType: "ALL",
    publishedAudienceKeys: ["ALL"],
    published: true,
    status: "PUBLISHED",
    createdBy: session.uid,
    createdByName: (session.displayName || "সুপার এডমিন").slice(0, 100),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  return offerCode;
}

// -----------------------------------------------------------------------------
// Money Ledger / Expenses, Requests, Notifications, Updates, Media & Chat
// -----------------------------------------------------------------------------

export async function createExpenseOrIncomeAdmin(
  session: AuthSessionState,
  input: {
    entryType: "EXPENSE" | "INCOME";
    category: string;
    amount: number;
    expenseDate: string;
    description: string;
    source?: string;
  }
): Promise<string> {
  const expenseCode = generateCode(input.entryType === "INCOME" ? "INC" : "EXP");
  const refDoc = doc(collection(db, "expenses"));
  await setDoc(refDoc, {
    expenseCode,
    category: input.category,
    amount: round2(input.amount),
    expenseDate: (input.expenseDate || todayIsoDate()).slice(0, 20),
    description: input.description.trim().slice(0, 300),
    entryType: input.entryType,
    source: (input.source || "").trim().slice(0, 120),
    recordedBy: session.uid,
    recordedByName: (session.displayName || "সুপার এডমিন").slice(0, 100),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  return expenseCode;
}

export async function createNotification(
  session: AuthSessionState,
  input: {
    title: string;
    message: string;
    targetType: "ALL" | "MEMBER";
    targetUserId: string;
    targetMemberName: string;
    category: string;
  }
): Promise<void> {
  const refDoc = doc(collection(db, "notifications"));
  await setDoc(refDoc, {
    title: input.title.trim().slice(0, 150),
    message: input.message.trim().slice(0, 1000),
    targetType: input.targetType,
    targetUserId: input.targetType === "ALL" ? "ALL" : input.targetUserId.slice(0, 128),
    targetMemberName: input.targetMemberName.slice(0, 100),
    category: input.category || "ANNOUNCEMENT",
    readByUids: [],
    createdBy: session.uid,
    createdByName: (session.displayName || "সুপার এডমিন").slice(0, 100),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

export async function markNotificationRead(uid: string, item: NotificationItem): Promise<void> {
  if (item.readByUids.includes(uid)) return;
  await updateDoc(doc(db, "notifications", item.id), {
    readByUids: [...item.readByUids, uid].slice(0, 500),
    updatedAt: serverTimestamp()
  });
}

export async function createSocietyUpdateAdmin(
  session: AuthSessionState,
  input: {
    title: string;
    content: string;
    category: SocietyUpdate["category"];
    imageFile?: File | null;
  }
): Promise<void> {
  let imageUrl = "";
  let storagePath = "";
  if (input.imageFile) {
    const uploaded = await uploadMediaFileToStorage("announcement_media", input.imageFile);
    imageUrl = uploaded.url;
    storagePath = uploaded.storagePath;
  }
  const refDoc = doc(collection(db, "updates"));
  await setDoc(refDoc, {
    title: input.title.trim().slice(0, 150),
    content: input.content.trim().slice(0, 1500),
    category: input.category,
    published: true,
    authorId: session.uid,
    authorName: (session.displayName || "সুপার এডমিন").slice(0, 100),
    ...(imageUrl ? { imageUrl, storagePath } : {}),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

export async function createMediaGalleryPostAdmin(
  session: AuthSessionState,
  input: {
    title: string;
    description: string;
    category: MediaGalleryPost["category"];
    file: File;
    pinned?: boolean;
  }
): Promise<string> {
  const uploaded = await uploadMediaFileToStorage("media_gallery", input.file);
  const mediaCode = generateCode("MED");
  await setDoc(doc(db, "media_gallery", mediaCode), {
    mediaCode,
    title: input.title.trim().slice(0, 150),
    description: input.description.trim().slice(0, 2000),
    category: input.category,
    status: "PUBLISHED",
    published: true,
    pinned: Boolean(input.pinned),
    audienceType: "ALL",
    targetMemberUids: [],
    publishedAudienceKeys: ["ALL"],
    mediaUrls: [uploaded.url],
    storagePaths: [uploaded.storagePath],
    fileNames: [input.file.name.slice(0, 120)],
    mimeTypes: [input.file.type || "image/jpeg"],
    storageBackend: "FIREBASE_STORAGE",
    sendAnnouncement: true,
    authorId: session.uid,
    authorName: (session.displayName || "সুপার এডমিন").slice(0, 100),
    uploadDate: todayIsoDate(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  return mediaCode;
}

export async function deleteMediaPostAdmin(mediaId: string): Promise<void> {
  await deleteDoc(doc(db, "media_gallery", mediaId));
}

export async function submitMemberRequest(
  session: AuthSessionState,
  member: Member,
  input: { requestType: "LOAN" | "WITHDRAWAL" | "OTHER"; amount: number; durationMonths: number; reason: string }
): Promise<string> {
  const requestCode = generateCode("REQ");
  const refDoc = doc(collection(db, "member_requests"));
  await setDoc(refDoc, {
    requestCode,
    memberId: member.id,
    memberUserId: session.uid,
    memberName: member.name.slice(0, 100),
    memberCode: member.memberCode.slice(0, 32),
    requestType: input.requestType,
    amount: Math.max(0, round2(input.amount)),
    durationMonths: Math.max(0, Math.trunc(input.durationMonths)),
    reason: input.reason.trim().slice(0, 400),
    status: "PENDING",
    adminComment: "",
    requestDate: todayIsoDate(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  return requestCode;
}

export async function reviewMemberRequestAdmin(
  session: AuthSessionState,
  reqItem: MemberRequest,
  status: "APPROVED" | "REJECTED",
  adminComment: string
): Promise<void> {
  await updateDoc(doc(db, "member_requests", reqItem.id), {
    status,
    adminComment: adminComment.trim().slice(0, 300),
    reviewedBy: session.uid,
    updatedAt: serverTimestamp()
  });
}

export async function sendDirectMessage(
  session: AuthSessionState,
  member: Member,
  text: string
): Promise<void> {
  const cleanText = text.trim().slice(0, 1500);
  if (!cleanText) return;
  const threadId = member.id;
  const threadRef = doc(db, "direct_threads", threadId);
  const msgCode = generateCode("MSG");
  const msgRef = doc(db, "direct_messages", msgCode);
  const nowIso = new Date().toISOString().slice(0, 32);
  const senderRole = session.isAdmin ? "ADMIN" : "MEMBER";
  const senderName = (session.displayName || (session.isAdmin ? "সুপার এডমিন" : member.name)).slice(0, 100);
  const threadSnap = await getDoc(threadRef);
  const batch = writeBatch(db);

  if (!threadSnap.exists()) {
    batch.set(threadRef, {
      threadCode: threadId,
      memberId: member.id,
      memberUserId: member.userId || "",
      memberCode: member.memberCode.slice(0, 40),
      memberName: member.name.slice(0, 120),
      memberPhone: (member.phone || "").slice(0, 40),
      lastMessageText: cleanText.slice(0, 300),
      lastSenderRole: senderRole,
      lastSenderName: senderName,
      lastMessageAtIso: nowIso,
      unreadForAdmin: senderRole === "MEMBER" ? 1 : 0,
      unreadForMember: senderRole === "ADMIN" ? 1 : 0,
      totalMessages: 1,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  } else {
    const existing = threadSnap.data();
    const prevTotal = Number(existing?.totalMessages ?? 0);
    batch.update(threadRef, {
      lastMessageText: cleanText.slice(0, 300),
      lastSenderRole: senderRole,
      lastSenderName: senderName,
      lastMessageAtIso: nowIso,
      unreadForAdmin: senderRole === "MEMBER" ? Number(existing?.unreadForAdmin ?? 0) + 1 : 0,
      unreadForMember: senderRole === "ADMIN" ? Number(existing?.unreadForMember ?? 0) + 1 : 0,
      totalMessages: prevTotal + 1,
      updatedAt: serverTimestamp()
    });
  }

  batch.set(msgRef, {
    messageCode: msgCode,
    threadId,
    memberId: member.id,
    memberUserId: member.userId || "",
    memberCode: member.memberCode.slice(0, 40),
    memberName: member.name.slice(0, 120),
    senderUid: session.uid,
    senderRole,
    senderName,
    text: cleanText,
    sentDateTimeIso: nowIso,
    readByAdmin: session.isAdmin,
    readByMember: !session.isAdmin,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  await batch.commit();
}

export async function updateSocietySettingsAdmin(
  session: AuthSessionState,
  nextSettings: SocietySettings
): Promise<void> {
  const settingsRef = doc(db, "society_settings", "general");
  const existing = await getDoc(settingsRef);
  await setDoc(settingsRef, {
    ...nextSettings,
    updatedBy: session.uid,
    createdAt: existing.exists() ? existing.data()?.createdAt ?? serverTimestamp() : serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

export async function syncMemberPhotoUpload(
  session: AuthSessionState,
  member: Member,
  file: File
): Promise<string> {
  const { url } = await uploadMediaFileToStorage("member_photos", file);
  await updateDoc(doc(db, "members", member.id), {
    photoUrl: url.slice(0, 140000),
    updatedBy: session.uid,
    updatedAt: serverTimestamp()
  });
  return url;
}

export async function readCollectionCount(name: string): Promise<number> {
  const snap = await getDocs(collection(db, name));
  return snap.size;
}
