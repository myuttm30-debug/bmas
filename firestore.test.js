const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_001";
const ADMIN_EMAIL = "ahadsiren@gmail.com";
const LEGACY_ADMIN_UID = "legacy_admin_uid_000";
const LEGACY_ADMIN_EMAIL = "myuttm3.0@gmail.com";
const MEMBER_A_UID = "member_alice_001";
const MEMBER_B_UID = "member_bob_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const pastDate = (offsetMs = 2000) => new Date(Date.now() - offsetMs);

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function spoofedAdminContext() {
  return testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
}

function legacyAdminContext() {
  return testEnv.authenticatedContext(LEGACY_ADMIN_UID, {
    email: LEGACY_ADMIN_EMAIL,
    email_verified: true,
  });
}

function memberAContext() {
  return testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "alice@example.com",
    email_verified: true,
  });
}

function memberBContext() {
  return testEnv.authenticatedContext(MEMBER_B_UID, {
    email: "bob@example.com",
    email_verified: true,
  });
}

function makeMemberPayload(uid, code = "BMAS-1001", role = "MEMBER", status = "PENDING") {
  const ts = pastDate(5000);
  return {
    userId: uid,
    memberCode: code,
    name: "রহিম উদ্দিন",
    email: "alice@example.com",
    phone: "01711000000",
    address: "ঢাকা, বাংলাদেশ",
    role,
    status,
    joiningDate: "2026-11-19",
    totalSavings: 0,
    totalLoanTaken: 0,
    totalLoanRepaid: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

async function seedSocietySettings(adminDb, memberHomepageEnabled = true, mediaCommentsEnabled = true, updatedByUid = ADMIN_UID) {
  await assertSucceeds(
    adminDb.collection("society_settings").doc("general").set({
      societyNameBn: "বন্ধু মহল আস্থা সমিতি",
      societyNameEn: "Bondhu Mohol Astha Somiti",
      logoUri: "",
      contactPhone: "+8801700000000",
      contactEmail: "info@asthasomiti.org",
      address: "ঢাকা, বাংলাদেশ",
      currencyCode: "BDT",
      currencySymbol: "৳",
      defaultInterestRate: 5,
      monthlySavingsTarget: 1000,
      allowMemberLoanRequests: true,
      allowMemberWithdrawals: true,
      memberHomepageEnabled,
      mediaCommentsEnabled,
      updatedBy: updatedByUid,
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    })
  );
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users are blocked from all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("members").get());
  await assertFails(unauthDb.collection("savings_transactions").get());
  await assertFails(unauthDb.collection("loans").get());
  await assertFails(unauthDb.collection("expenses").get());
  await assertFails(unauthDb.collection("updates").where("published", "==", true).get());
  await assertFails(unauthDb.collection("society_settings").doc("general").get());
});

test("Email spoofing test: unverified admin email is rejected", async () => {
  const spoofDb = spoofedAdminContext().firestore();
  await assertFails(spoofDb.collection("expenses").get());
  await assertFails(
    spoofDb.collection("members").doc("m_spoof").set(makeMemberPayload("m_spoof", "BMAS-9999", "SUPER_ADMIN", "ACTIVE"))
  );
});

test("Member self-registration, PII isolation, and permitted profile updates", async () => {
  const aliceDb = memberAContext().firestore();
  const bobDb = memberBContext().firestore();
  const adminDb = adminContext().firestore();

  // Member A registers themselves as PENDING MEMBER with 0 balance
  await assertSucceeds(
    aliceDb.collection("members").doc(MEMBER_A_UID).set(makeMemberPayload(MEMBER_A_UID))
  );

  // Member A CANNOT self-register as SUPER_ADMIN or with non-zero balance
  await assertFails(
    bobDb.collection("members").doc(MEMBER_B_UID).set(makeMemberPayload(MEMBER_B_UID, "BMAS-1002", "SUPER_ADMIN", "ACTIVE"))
  );
  await assertFails(
    bobDb.collection("members").doc(MEMBER_B_UID).set({
      ...makeMemberPayload(MEMBER_B_UID, "BMAS-1002"),
      totalSavings: 50000,
    })
  );

  // PII isolation: Member B cannot read or update Member A
  await assertFails(bobDb.collection("members").doc(MEMBER_A_UID).get());
  await assertFails(bobDb.collection("members").get());
  await assertSucceeds(aliceDb.collection("members").where("userId", "==", MEMBER_A_UID).get());

  // Member A can update permitted profile fields ONLY
  await assertSucceeds(
    aliceDb.collection("members").doc(MEMBER_A_UID).update({
      phone: "01812345678",
      address: "চট্টগ্রাম",
      updatedAt: pastDate(1000),
    })
  );

  // Member A CANNOT modify own savings balance, role, status, or add shadow field
  await assertFails(
    aliceDb.collection("members").doc(MEMBER_A_UID).update({
      totalSavings: 999999,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("members").doc(MEMBER_A_UID).update({
      role: "SUPER_ADMIN",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("members").doc(MEMBER_A_UID).update({
      ghostField: true,
      updatedAt: pastDate(1000),
    })
  );

  // Super Admin can read all members & approve Member A
  await assertSucceeds(adminDb.collection("members").get());
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_A_UID).update({
      status: "ACTIVE",
      updatedAt: pastDate(500),
    })
  );
});

test("Savings transactions: Admin write only, member scoped read only", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();
  const bobDb = memberBContext().firestore();

  await seedSocietySettings(adminDb, true, true);
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_A_UID).set(makeMemberPayload(MEMBER_A_UID, "BMAS-1001", "MEMBER", "ACTIVE"))
  );

  const txPayload = {
    transactionCode: "SAV-20261119-001",
    memberId: MEMBER_A_UID,
    memberUserId: MEMBER_A_UID,
    memberName: "রহিম উদ্দিন",
    memberCode: "BMAS-1001",
    type: "DEPOSIT",
    amount: 2500,
    paymentMethod: "BKASH",
    depositDate: "2026-11-19",
    description: "মাসিক সঞ্চয় জমা",
    recordedBy: ADMIN_UID,
    recordedByName: "সুপার এডমিন",
    createdAt: pastDate(2000),
    updatedAt: pastDate(2000),
  };

  // Member cannot forge savings deposit (even with term fields)
  await assertFails(aliceDb.collection("savings_transactions").doc("tx_1").set(txPayload));

  // Admin creates legacy/no-term savings deposit
  await assertSucceeds(adminDb.collection("savings_transactions").doc("tx_1").set(txPayload));

  // Admin creates savings deposit with valid MONTHLY/WEEKLY/DAILY term fields
  await assertSucceeds(
    adminDb.collection("savings_transactions").doc("tx_term_1").set({
      ...txPayload,
      transactionCode: "SAV-20261119-002",
      savingsType: "MONTHLY",
      durationCount: 2,
      durationUnit: "MONTH",
      startDate: "2026-11-19",
      endDate: "2027-01-19",
    })
  );

  // Invalid savingsType or non-positive durationCount rejected even for Admin
  await assertFails(
    adminDb.collection("savings_transactions").doc("tx_bad_type").set({
      ...txPayload,
      transactionCode: "SAV-20261119-003",
      savingsType: "YEARLY",
      durationCount: 1,
      durationUnit: "MONTH",
      startDate: "2026-11-19",
      endDate: "2026-12-19",
    })
  );
  await assertFails(
    adminDb.collection("savings_transactions").doc("tx_bad_dur").set({
      ...txPayload,
      transactionCode: "SAV-20261119-004",
      savingsType: "DAILY",
      durationCount: 0,
      durationUnit: "DAY",
      startDate: "2026-11-19",
      endDate: "2026-11-19",
    })
  );

  // Member A reads own transactions via scoped query (read-only); unfiltered fails; Member A cannot update term fields
  await assertSucceeds(
    aliceDb.collection("savings_transactions").where("memberUserId", "==", MEMBER_A_UID).get()
  );
  await assertFails(
    aliceDb.collection("savings_transactions").doc("tx_term_1").update({
      durationCount: 12,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(aliceDb.collection("savings_transactions").get());

  // Member B cannot read Member A's savings
  await assertFails(bobDb.collection("savings_transactions").doc("tx_1").get());
  await assertFails(bobDb.collection("savings_transactions").doc("tx_term_1").get());
});

test("Loans & Member Requests: Member submits PENDING only; only Admin approves", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();

  await seedSocietySettings(adminDb, true, true);
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_A_UID).set(makeMemberPayload(MEMBER_A_UID, "BMAS-1001", "MEMBER", "ACTIVE"))
  );

  const loanPayload = {
    loanCode: "LN-20261119-001",
    memberId: MEMBER_A_UID,
    memberUserId: MEMBER_A_UID,
    memberName: "রহিম উদ্দিন",
    memberCode: "BMAS-1001",
    principalAmount: 20000,
    interestRate: 5,
    durationMonths: 10,
    monthlyInstallment: 2100,
    totalPayable: 21000,
    paidAmount: 0,
    remainingBalance: 21000,
    purpose: "ব্যবসায়িক মূলধন",
    remarks: "",
    status: "PENDING",
    applicationDate: "2026-11-19",
    createdAt: pastDate(3000),
    updatedAt: pastDate(3000),
  };

  // Member cannot self-approve loan on creation
  await assertFails(
    aliceDb.collection("loans").doc("loan_bad").set({ ...loanPayload, status: "APPROVED" })
  );

  // Member can submit PENDING loan
  await assertSucceeds(aliceDb.collection("loans").doc("loan_1").set(loanPayload));

  // Member cannot approve their own loan
  await assertFails(
    aliceDb.collection("loans").doc("loan_1").update({ status: "APPROVED", updatedAt: pastDate(1000) })
  );

  // Admin approves & activates loan
  await assertSucceeds(
    adminDb.collection("loans").doc("loan_1").update({
      status: "ACTIVE",
      approvedBy: ADMIN_UID,
      updatedAt: pastDate(1000),
    })
  );

  // Admin records repayment
  await assertSucceeds(
    adminDb.collection("loan_repayments").doc("rep_1").set({
      repaymentCode: "REP-001",
      loanId: "loan_1",
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      memberName: "রহিম উদ্দিন",
      amount: 2100,
      paymentMethod: "CASH",
      paymentDate: "2026-11-19",
      remarks: "১ম কিস্তি",
      recordedBy: ADMIN_UID,
      createdAt: pastDate(500),
    })
  );

  // Member A queries own loans & repayments
  await assertSucceeds(aliceDb.collection("loans").where("memberUserId", "==", MEMBER_A_UID).get());
  await assertSucceeds(aliceDb.collection("loan_repayments").where("memberUserId", "==", MEMBER_A_UID).get());
});

test("Expenses, Notifications, Recent Updates, Settings & Activity Logs", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();
  await seedSocietySettings(adminDb, true, true);

  // Expenses: Admin only
  await assertSucceeds(
    adminDb.collection("expenses").doc("exp_1").set({
      expenseCode: "EXP-001",
      category: "OFFICE_RENT",
      amount: 5000,
      expenseDate: "2026-11-19",
      description: "নভেম্বর মাসের অফিস ভাড়া",
      recordedBy: ADMIN_UID,
      recordedByName: "সুপার এডমিন",
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(aliceDb.collection("expenses").get());

  // Notifications: Broadcast & mark read by member
  await assertSucceeds(
    adminDb.collection("notifications").doc("noti_1").set({
      title: "মাসিক সভা",
      message: "আগামী শুক্রবার বিকেল ৪টায় মাসিক সভা অনুষ্ঠিত হবে।",
      targetType: "ALL",
      targetUserId: "ALL",
      targetMemberName: "সকল সদস্য",
      category: "ANNOUNCEMENT",
      readByUids: [],
      createdBy: ADMIN_UID,
      createdByName: "সুপার এডমিন",
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(aliceDb.collection("notifications").where("targetUserId", "==", "ALL").get());
  await assertSucceeds(
    aliceDb.collection("notifications").doc("noti_1").update({
      readByUids: [MEMBER_A_UID],
      updatedAt: pastDate(500),
    })
  );
  // Member cannot alter notification title
  await assertFails(
    aliceDb.collection("notifications").doc("noti_1").update({
      title: "Hacked",
      updatedAt: pastDate(500),
    })
  );

  // Updates: Published visible to members, draft admin-only
  await assertSucceeds(
    adminDb.collection("updates").doc("upd_1").set({
      title: "বার্ষিক মুনাফা ঘোষণা",
      content: "চলতি অর্থবছরের মুনাফা বিতরণ শুরু হয়েছে।",
      category: "DIVIDEND",
      published: true,
      authorId: ADMIN_UID,
      authorName: "সুপার এডমিন",
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(aliceDb.collection("updates").where("published", "==", true).get());
  await assertFails(aliceDb.collection("updates").get());

  // Society settings: Admin writes, signed-in member reads 'general' only
  await assertSucceeds(
    adminDb.collection("society_settings").doc("general").update({
      societyNameBn: "বন্ধু মহল আস্থা সমিতি",
      defaultInterestRate: 6,
      updatedBy: ADMIN_UID,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(aliceDb.collection("society_settings").doc("general").get());
  await assertFails(
    aliceDb.collection("society_settings").doc("general").update({
      societyNameBn: "Tampered",
      updatedAt: pastDate(500),
    })
  );

  // Activity logs: Append-only, admin read
  await assertSucceeds(
    adminDb.collection("activity_logs").doc("log_1").set({
      action: "SETTINGS_UPDATED",
      entityType: "society_settings",
      entityId: "general",
      details: "সমিতির সেটিংস হালনাগাদ করা হয়েছে",
      actorId: ADMIN_UID,
      actorName: "সুপার এডমিন",
      actorRole: "SUPER_ADMIN",
      createdAt: pastDate(1000),
    })
  );
  await assertFails(aliceDb.collection("activity_logs").get());
  await assertFails(adminDb.collection("activity_logs").doc("log_1").delete());
});

test("FDR Accounts: Admin creation, unique ID enforcement, member isolation, and financial immutability", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();
  const bobDb = memberBContext().firestore();

  // Seed settings & active member A
  await seedSocietySettings(adminDb, true, true);
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_A_UID).set(makeMemberPayload(MEMBER_A_UID, "BMAS-1001", "MEMBER", "ACTIVE"))
  );

  const fdrNumber = "FDR-261119-1001";
  const fdrPayload = {
    fdrAccountNumber: fdrNumber,
    memberId: MEMBER_A_UID,
    memberUserId: MEMBER_A_UID,
    memberCode: "BMAS-1001",
    memberName: "রহিম উদ্দিন",
    depositAmount: 100000,
    openingDate: "2026-11-19",
    maturityDate: "2027-11-19",
    durationMonths: 12,
    annualInterestRate: 10,
    profitCalculationMethod: "SIMPLE",
    expectedProfit: 10000,
    maturityAmount: 110000,
    paymentMethod: "BANK",
    notes: "১ বছর মেয়াদী ফিক্সড ডিপোজিট",
    status: "ACTIVE",
    closureRemarks: "",
    createdBy: ADMIN_UID,
    createdByName: "সুপার এডমিন",
    createdAt: pastDate(2000),
    updatedAt: pastDate(2000),
  };

  // Unauthenticated access blocked
  await assertFails(unauthDb.collection("fdr_accounts").get());

  // Member cannot create FDR account
  await assertFails(aliceDb.collection("fdr_accounts").doc(fdrNumber).set(fdrPayload));

  // Mismatched document ID vs fdrAccountNumber rejected (enforces account number uniqueness)
  await assertFails(adminDb.collection("fdr_accounts").doc("WRONG-ID").set(fdrPayload));

  // Admin creates valid FDR account
  await assertSucceeds(adminDb.collection("fdr_accounts").doc(fdrNumber).set(fdrPayload));

  // Member A reads ONLY own FDR accounts via scoped query; unfiltered list fails
  await assertSucceeds(
    aliceDb.collection("fdr_accounts").where("memberUserId", "==", MEMBER_A_UID).get()
  );
  await assertSucceeds(aliceDb.collection("fdr_accounts").doc(fdrNumber).get());
  await assertFails(aliceDb.collection("fdr_accounts").get());

  // Member B cannot read Member A's FDR
  await assertFails(bobDb.collection("fdr_accounts").doc(fdrNumber).get());

  // Member A cannot modify their own FDR notes or status
  await assertFails(
    aliceDb.collection("fdr_accounts").doc(fdrNumber).update({
      notes: "Hacked by member",
      updatedAt: pastDate(1000),
    })
  );

  // Admin can update permitted administrative notes
  await assertSucceeds(
    adminDb.collection("fdr_accounts").doc(fdrNumber).update({
      notes: "সদস্যের নমিনি তথ্য যাচাইকৃত",
      updatedAt: pastDate(1000),
    })
  );

  // Even Admin cannot tamper with immutable financial depositAmount after creation
  await assertFails(
    adminDb.collection("fdr_accounts").doc(fdrNumber).update({
      depositAmount: 500000,
      updatedAt: pastDate(900),
    })
  );

  // Admin can close an active/matured FDR with proper closure metadata
  await assertSucceeds(
    adminDb.collection("fdr_accounts").doc(fdrNumber).update({
      status: "CLOSED",
      closedDate: "2026-11-19",
      closureRemarks: "মেয়াদ শেষে সম্পূর্ণ টাকা পরিশোধ করা হয়েছে",
      closedBy: ADMIN_UID,
      updatedAt: pastDate(500),
    })
  );

  // Once CLOSED, FDR record is permanently locked against further updates; members cannot delete, Super Admin can cascade-delete during reset
  await assertFails(
    adminDb.collection("fdr_accounts").doc(fdrNumber).update({
      status: "ACTIVE",
      updatedAt: pastDate(100),
    })
  );
  await assertFails(aliceDb.collection("fdr_accounts").doc(fdrNumber).delete());
  await assertSucceeds(adminDb.collection("fdr_accounts").doc(fdrNumber).delete());
});

test("Direct SIM SMS Logs: Strictly Super Admin only, member blocked, immutable content, status updatable", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();

  const smsId = "SMS-261119-10001";
  const smsPayload = {
    smsCode: smsId,
    batchId: "BATCH-001",
    recipientMemberId: MEMBER_A_UID,
    recipientMemberCode: "BMAS-1001",
    recipientName: "রহিম উদ্দিন",
    phoneNumber: "01711000000",
    subject: "মাসিক সঞ্চয় রিমাইন্ডার",
    message: "সম্মানিত রহিম উদ্দিন, অনুগ্রহ করে চলতি মাসের সঞ্চয় জমা দিন।",
    simSlotIndex: 0,
    simDisplayName: "সিম ১ • Grameenphone",
    segmentCount: 1,
    status: "SENDING",
    errorMessage: "",
    attemptCount: 1,
    sentDateTime: "2026-11-19 10:30",
    sentBy: ADMIN_UID,
    sentByName: "সুপার এডমিন",
    createdAt: pastDate(2000),
    updatedAt: pastDate(2000),
  };

  // Unauthenticated & Member are strictly blocked from creating or reading SMS logs
  await assertFails(unauthDb.collection("sms_logs").get());
  await assertFails(aliceDb.collection("sms_logs").doc(smsId).set(smsPayload));
  await assertFails(aliceDb.collection("sms_logs").get());

  // Super Admin creates SMS log
  await assertSucceeds(adminDb.collection("sms_logs").doc(smsId).set(smsPayload));

  // Member still cannot read SMS log
  await assertFails(aliceDb.collection("sms_logs").doc(smsId).get());

  // Super Admin updates delivery status when SIM callback arrives
  await assertSucceeds(
    adminDb.collection("sms_logs").doc(smsId).update({
      status: "DELIVERED",
      updatedAt: pastDate(500),
    })
  );

  // Tampering with sent message body or phone number is blocked
  await assertFails(
    adminDb.collection("sms_logs").doc(smsId).update({
      message: "Altered message",
      updatedAt: pastDate(200),
    })
  );

  // Deletion of SMS audit history is blocked
  await assertFails(adminDb.collection("sms_logs").doc(smsId).delete());
});

test("Internet Messaging & Push Notifications: Strict member privacy isolation, read-mark-only updates, and own device token management", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();
  const bobDb = memberBContext().firestore();
  await seedSocietySettings(adminDb, true, true);

  // 1. Device token registration: Member A manages own token only; cannot hijack Member B's token
  const aliceTokenId = `${MEMBER_A_UID}_android_dev1`;
  const aliceTokenPayload = {
    userId: MEMBER_A_UID,
    memberCode: "BMAS-1001",
    userName: "রহিম উদ্দিন",
    userRole: "MEMBER",
    fcmToken: "fcm_sample_token_alice_1234567890",
    platform: "ANDROID",
    deviceModel: "Samsung Galaxy A55",
    notificationsEnabled: true,
    active: true,
    lastRefreshedDateTime: "2026-11-19 11:00:00",
    createdAt: pastDate(2000),
    updatedAt: pastDate(2000),
  };
  await assertFails(unauthDb.collection("device_tokens").get());
  await assertSucceeds(aliceDb.collection("device_tokens").doc(aliceTokenId).set(aliceTokenPayload));
  await assertFails(bobDb.collection("device_tokens").doc(aliceTokenId).get());
  await assertFails(bobDb.collection("device_tokens").doc(aliceTokenId).set(aliceTokenPayload));
  await assertSucceeds(adminDb.collection("device_tokens").get());

  // 2. Master Message: Admin only creates; private message hidden from unaddressed Member B
  const msgId = "MSG-261119-5501";
  const msgPayload = {
    messageCode: msgId,
    title: "ব্যক্তিগত সঞ্চয় নিশ্চিতকরণ",
    body: "প্রিয় রহিম উদ্দিন, আপনার চলতি মাসের সঞ্চয় সফলভাবে জমা হয়েছে।",
    targetType: "INDIVIDUAL",
    deliveryMode: "BOTH",
    recipientCount: 1,
    recipientUids: [MEMBER_A_UID],
    attachmentName: "",
    attachmentDataUri: "",
    senderId: ADMIN_UID,
    senderName: "সুপার এডমিন",
    sentDateTime: "2026-11-19 11:05:00",
    createdAt: pastDate(2000),
    updatedAt: pastDate(2000),
  };
  await assertFails(aliceDb.collection("messages").doc(msgId).set(msgPayload));
  await assertSucceeds(adminDb.collection("messages").doc(msgId).set(msgPayload));
  await assertSucceeds(aliceDb.collection("messages").doc(msgId).get());
  await assertFails(bobDb.collection("messages").doc(msgId).get());
  await assertFails(aliceDb.collection("messages").get());

  // 3. Per-Member Inbox Notification: Strict isolation + member can ONLY mark as read
  const notifId = `${msgId}_${MEMBER_A_UID}`;
  const notifPayload = {
    notificationCode: notifId,
    messageId: msgId,
    recipientUserId: MEMBER_A_UID,
    recipientMemberId: MEMBER_A_UID,
    recipientMemberCode: "BMAS-1001",
    recipientName: "রহিম উদ্দিন",
    title: "ব্যক্তিগত সঞ্চয় নিশ্চিতকরণ",
    body: "প্রিয় রহিম উদ্দিন, আপনার চলতি মাসের সঞ্চয় সফলভাবে জমা হয়েছে।",
    preview: "প্রিয় রহিম উদ্দিন, আপনার চলতি মাসের সঞ্চয়...",
    attachmentName: "",
    attachmentDataUri: "",
    senderId: ADMIN_UID,
    senderName: "সুপার এডমিন",
    targetType: "INDIVIDUAL",
    deliveryMode: "BOTH",
    read: false,
    readAtDateTime: "",
    sentDateTime: "2026-11-19 11:05:00",
    createdAt: pastDate(2000),
    updatedAt: pastDate(2000),
  };
  await assertFails(aliceDb.collection("user_notifications").doc(notifId).set(notifPayload));
  await assertSucceeds(adminDb.collection("user_notifications").doc(notifId).set(notifPayload));
  await assertSucceeds(
    aliceDb.collection("user_notifications").where("recipientUserId", "==", MEMBER_A_UID).get()
  );
  await assertFails(bobDb.collection("user_notifications").doc(notifId).get());
  await assertFails(bobDb.collection("user_notifications").get());

  // Member A marks own inbox message as read (allowed); tampering with body or deleting is blocked
  await assertSucceeds(
    aliceDb.collection("user_notifications").doc(notifId).update({
      read: true,
      readAtDateTime: "2026-11-19 11:06:00",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("user_notifications").doc(notifId).update({
      body: "Tampered body",
      updatedAt: pastDate(400),
    })
  );
  await assertFails(aliceDb.collection("user_notifications").doc(notifId).delete());

  // 4. Independent Delivery Status: Separate INTERNET_INBOX, FCM_PUSH, SIM_SMS tracking
  const inboxDeliveryId = `${msgId}_${MEMBER_A_UID}_INTERNET_INBOX`;
  const smsDeliveryId = `${msgId}_${MEMBER_A_UID}_SIM_SMS`;
  const inboxDeliveryPayload = {
    deliveryId: inboxDeliveryId,
    messageId: msgId,
    recipientUserId: MEMBER_A_UID,
    recipientMemberId: MEMBER_A_UID,
    recipientMemberCode: "BMAS-1001",
    recipientName: "রহিম উদ্দিন",
    phoneNumber: "01711000000",
    channel: "INTERNET_INBOX",
    status: "STORED_ON_SERVER",
    detailMessage: "সার্ভারে সংরক্ষিত হয়েছে",
    fcmTokenAvailable: true,
    updatedDateTime: "2026-11-19 11:05:00",
    createdAt: pastDate(2000),
    updatedAt: pastDate(2000),
  };
  const smsDeliveryPayload = {
    ...inboxDeliveryPayload,
    deliveryId: smsDeliveryId,
    channel: "SIM_SMS",
    status: "SENT_TO_NETWORK",
    detailMessage: "সিম নেটওয়ার্কে প্রেরিত",
  };
  await assertSucceeds(adminDb.collection("message_delivery_status").doc(inboxDeliveryId).set(inboxDeliveryPayload));
  await assertSucceeds(adminDb.collection("message_delivery_status").doc(smsDeliveryId).set(smsDeliveryPayload));

  // Member A can acknowledge receipt/read on INTERNET_INBOX row, CANNOT alter SIM_SMS row, Bob cannot read
  await assertSucceeds(
    aliceDb.collection("message_delivery_status").doc(inboxDeliveryId).update({
      status: "READ",
      detailMessage: "সদস্য বার্তাটি পড়েছেন",
      updatedDateTime: "2026-11-19 11:06:00",
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    aliceDb.collection("message_delivery_status").doc(smsDeliveryId).update({
      status: "DELIVERED",
      detailMessage: "Tampered",
      updatedDateTime: "2026-11-19 11:06:00",
      updatedAt: pastDate(300),
    })
  );
  await assertFails(bobDb.collection("message_delivery_status").doc(inboxDeliveryId).get());
  await assertFails(aliceDb.collection("message_delivery_status").doc(inboxDeliveryId).delete());
  await assertSucceeds(adminDb.collection("message_delivery_status").doc(inboxDeliveryId).delete());
});

test("Exclusive Super Admin handover: ahadsiren@gmail.com has full control, no duplicate admins, legacy admin immediately revoked while preserving financial records", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const seedDb = ctx.firestore();
    await seedDb.collection("admins").doc(LEGACY_ADMIN_UID).set({
      uid: LEGACY_ADMIN_UID,
      email: LEGACY_ADMIN_EMAIL,
      name: "পূর্ববর্তী এডমিন",
      grantedBy: LEGACY_ADMIN_UID,
      createdAt: pastDate(10000),
    });
    await seedDb.collection("members").doc(LEGACY_ADMIN_UID).set({
      ...makeMemberPayload(LEGACY_ADMIN_UID, "BMAS-0001", "MEMBER", "ACTIVE"),
      email: LEGACY_ADMIN_EMAIL,
      totalSavings: 45000,
    });
  });

  const adminDb = adminContext().firestore();
  const legacyDb = legacyAdminContext().firestore();
  const aliceDb = memberAContext().firestore();

  // Legacy admin is IMMEDIATELY blocked from admin collections even while legacy /admins doc exists
  await assertFails(legacyDb.collection("expenses").get());
  await assertFails(legacyDb.collection("members").get());
  await assertFails(legacyDb.collection("admins").doc(LEGACY_ADMIN_UID).set({
    uid: LEGACY_ADMIN_UID,
    email: LEGACY_ADMIN_EMAIL,
    name: "Retry",
    grantedBy: LEGACY_ADMIN_UID,
    createdAt: pastDate(1000),
  }));

  // Legacy admin still preserves access to own historical member record as a normal member
  await assertSucceeds(legacyDb.collection("members").doc(LEGACY_ADMIN_UID).get());

  // New exclusive Super Admin (ahadsiren@gmail.com) anchors own /admins/{ADMIN_UID} doc
  await assertSucceeds(
    adminDb.collection("admins").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: ADMIN_EMAIL,
      name: "নতুন সুপার এডমিন",
      grantedBy: ADMIN_UID,
      createdAt: pastDate(2000),
    })
  );

  // Duplicate admin creation is STRICTLY blocked even by Super Admin
  await assertFails(
    adminDb.collection("admins").doc(MEMBER_A_UID).set({
      uid: MEMBER_A_UID,
      email: "alice@example.com",
      name: "Duplicate Admin",
      grantedBy: ADMIN_UID,
      createdAt: pastDate(1000),
    })
  );

  // Super Admin can delete legacy /admins doc and read all historical records
  await assertSucceeds(adminDb.collection("admins").doc(LEGACY_ADMIN_UID).delete());
  await assertSucceeds(adminDb.collection("members").doc(LEGACY_ADMIN_UID).get());

  // Ordinary member cannot create /admins doc
  await assertFails(
    aliceDb.collection("admins").doc(MEMBER_A_UID).set({
      uid: MEMBER_A_UID,
      email: "alice@example.com",
      name: "Alice",
      grantedBy: MEMBER_A_UID,
      createdAt: pastDate(1000),
    })
  );
});

test("Admin Media Gallery & Global Announcement Images: Super Admin CRUD, Member read-only published audience isolation, drafts protected", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = adminContext().firestore();
  const legacyDb = legacyAdminContext().firestore();
  const aliceDb = memberAContext().firestore();
  const bobDb = memberBContext().firestore();
  await seedSocietySettings(adminDb, true, true);

  const publicMediaPayload = {
    mediaCode: "MED-261119-001",
    title: "বার্ষিক সাধারণ সভা ২০২৬",
    description: "সকল সদস্যের উপস্থিতি একান্ত কাম্য।",
    category: "ANNOUNCEMENT",
    status: "PUBLISHED",
    published: true,
    pinned: true,
    audienceType: "ALL",
    targetMemberUids: [],
    publishedAudienceKeys: ["ALL"],
    mediaUrls: ["https://firebasestorage.googleapis.com/v0/b/gen-lang-client-0960187539.firebasestorage.app/o/media_gallery%2Fimg1.jpg"],
    storagePaths: ["media_gallery/MED-261119-001/img1.jpg"],
    fileNames: ["img1.jpg"],
    mimeTypes: ["image/jpeg"],
    storageBackend: "FIREBASE_STORAGE",
    sendAnnouncement: true,
    authorId: ADMIN_UID,
    authorName: "সুপার এডমিন",
    uploadDate: "2026-11-19 12:00:00",
    createdAt: pastDate(3000),
    updatedAt: pastDate(3000),
  };

  const draftMediaPayload = {
    ...publicMediaPayload,
    mediaCode: "MED-261119-002",
    title: "অপ্রকাশিত খসড়া পোস্টার",
    status: "DRAFT",
    published: false,
    pinned: false,
    publishedAudienceKeys: [],
  };

  const privateMediaPayload = {
    ...publicMediaPayload,
    mediaCode: "MED-261119-003",
    title: "সদস্য ক-এর বিশেষ সার্টিফিকেট",
    audienceType: "SELECTED",
    targetMemberUids: [MEMBER_A_UID],
    publishedAudienceKeys: [MEMBER_A_UID],
  };

  // Unauthenticated, ordinary member, and legacy revoked admin are ALL blocked from writing media
  await assertFails(unauthDb.collection("media_gallery").get());
  await assertFails(aliceDb.collection("media_gallery").doc("MED-261119-001").set(publicMediaPayload));
  await assertFails(legacyDb.collection("media_gallery").doc("MED-261119-001").set(publicMediaPayload));

  // Super Admin creates public published, draft, and targeted media posts
  await assertSucceeds(adminDb.collection("media_gallery").doc("MED-261119-001").set(publicMediaPayload));
  await assertSucceeds(adminDb.collection("media_gallery").doc("MED-261119-002").set(draftMediaPayload));
  await assertSucceeds(adminDb.collection("media_gallery").doc("MED-261119-003").set(privateMediaPayload));

  // Super Admin cannot store invalid draft with non-empty publishedAudienceKeys (schema invariant)
  await assertFails(
    adminDb.collection("media_gallery").doc("MED-BAD").set({
      ...draftMediaPayload,
      mediaCode: "MED-BAD",
      publishedAudienceKeys: ["ALL"],
    })
  );

  // Members read ONLY published ALL or targeted posts via zero-composite-index array-contains queries
  await assertSucceeds(
    aliceDb.collection("media_gallery").where("publishedAudienceKeys", "array-contains", "ALL").get()
  );
  await assertSucceeds(
    aliceDb.collection("media_gallery").where("publishedAudienceKeys", "array-contains", MEMBER_A_UID).get()
  );
  await assertSucceeds(aliceDb.collection("media_gallery").doc("MED-261119-001").get());
  await assertSucceeds(aliceDb.collection("media_gallery").doc("MED-261119-003").get());

  // Unfiltered member read, draft read, and unauthorized private post read MUST FAIL
  await assertFails(aliceDb.collection("media_gallery").get());
  await assertFails(aliceDb.collection("media_gallery").doc("MED-261119-002").get());
  await assertFails(bobDb.collection("media_gallery").doc("MED-261119-003").get());

  // Members cannot edit or delete media
  await assertFails(
    aliceDb.collection("media_gallery").doc("MED-261119-001").update({
      title: "Tampered",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(aliceDb.collection("media_gallery").doc("MED-261119-001").delete());

  // Super Admin can edit, publish/unpublish, pin, and delete media
  await assertSucceeds(
    adminDb.collection("media_gallery").doc("MED-261119-002").update({
      published: true,
      status: "PUBLISHED",
      publishedAudienceKeys: ["ALL"],
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(adminDb.collection("media_gallery").doc("MED-261119-002").delete());

  // Global Announcement Update with optional imageUrl and storagePath
  await assertSucceeds(
    adminDb.collection("updates").doc("upd_img_1").set({
      title: "ঈদ পুনর্মিলনী পোস্টার",
      content: "আগামী শনিবার সমিতির ঈদ পুনর্মিলনী অনুষ্ঠিত হবে।",
      category: "EVENT",
      published: true,
      imageUrl: "https://firebasestorage.googleapis.com/v0/b/gen-lang-client-0960187539.firebasestorage.app/o/announcement_media%2Feid.jpg",
      storagePath: "announcement_media/upd_img_1/eid.jpg",
      authorId: ADMIN_UID,
      authorName: "সুপার এডমিন",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(aliceDb.collection("updates").where("published", "==", true).get());
});

test("Global Member Homepage Control: Disabled blocks all member data streams while Super Admin keeps 100% access", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();

  // Default state: society_settings/general does NOT exist yet -> Member Homepage is DISABLED
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_A_UID).set(makeMemberPayload(MEMBER_A_UID, "BMAS-1001", "MEMBER", "ACTIVE"))
  );
  await assertSucceeds(
    adminDb.collection("updates").doc("upd_setup").set({
      title: "প্রাইভেট সেটআপ আপডেট",
      content: "এডমিন সেটআপ সম্পন্ন করছেন।",
      category: "NOTICE",
      published: true,
      authorId: ADMIN_UID,
      authorName: "সুপার এডমিন",
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );

  // Member CAN read own profile & settings doc (needed for Waiting Screen), CANNOT read society data while disabled
  await assertSucceeds(aliceDb.collection("members").doc(MEMBER_A_UID).get());
  await assertSucceeds(aliceDb.collection("society_settings").doc("general").get());
  await assertFails(aliceDb.collection("updates").where("published", "==", true).get());
  await assertFails(aliceDb.collection("savings_transactions").where("memberUserId", "==", MEMBER_A_UID).get());
  await assertFails(aliceDb.collection("loans").where("memberUserId", "==", MEMBER_A_UID).get());
  await assertFails(aliceDb.collection("fdr_accounts").where("memberUserId", "==", MEMBER_A_UID).get());
  await assertFails(aliceDb.collection("media_gallery").where("publishedAudienceKeys", "array-contains", "ALL").get());
  await assertFails(aliceDb.collection("media_comments").get());

  // Explicitly disabled in society_settings/general
  await seedSocietySettings(adminDb, false, true);
  await assertFails(aliceDb.collection("updates").where("published", "==", true).get());
  // Super Admin STILL has 100% full access during Private Setup Period
  await assertSucceeds(adminDb.collection("updates").get());
  await assertSucceeds(adminDb.collection("members").get());

  // Admin activates Member Homepage -> Member immediately gets full scoped access
  await assertSucceeds(
    adminDb.collection("society_settings").doc("general").update({
      memberHomepageEnabled: true,
      updatedBy: ADMIN_UID,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(aliceDb.collection("updates").where("published", "==", true).get());
  await assertSucceeds(aliceDb.collection("savings_transactions").where("memberUserId", "==", MEMBER_A_UID).get());
});

test("Admin Pre-Created Member Accounts: Verified Phone (+880) or Gmail claims profile atomically without exposing to other users", async () => {
  const adminDb = adminContext().firestore();
  const bobDb = memberBContext().firestore();
  const phoneUserUid = "phone_user_uid_777";
  const phoneUserDb = testEnv.authenticatedContext(phoneUserUid, {
    phone_number: "+8801711223344",
  }).firestore();

  const preCreatedDocId = "precreated_member_001";
  await assertSucceeds(
    adminDb.collection("members").doc(preCreatedDocId).set({
      userId: "",
      memberCode: "BMAS-2050",
      name: "করিম সাহেব",
      email: "karim@gmail.com",
      phone: "01711-223344",
      address: "মিরপুর, ঢাকা",
      role: "MEMBER",
      status: "ACTIVE",
      joiningDate: "2026-11-19",
      totalSavings: 5000,
      totalLoanTaken: 0,
      totalLoanRepaid: 0,
      normalizedPhone: "+8801711223344",
      normalizedEmail: "karim@gmail.com",
      preCreated: true,
      accountLinked: false,
      commentsDisabled: false,
      createdAt: pastDate(3000),
      updatedAt: pastDate(3000),
    })
  );

  // Unrelated member Bob CANNOT read or claim Karim's pre-created profile
  await assertFails(bobDb.collection("members").doc(preCreatedDocId).get());
  await assertFails(
    bobDb.collection("members").doc(preCreatedDocId).update({
      userId: MEMBER_B_UID,
      accountLinked: true,
      updatedAt: pastDate(500),
    })
  );

  // Verified Bangladesh phone user (+8801711223344) queries & claims their own pre-created profile
  await assertSucceeds(
    phoneUserDb.collection("members")
      .where("normalizedPhone", "==", "+8801711223344")
      .where("userId", "==", "")
      .where("preCreated", "==", true)
      .where("accountLinked", "==", false)
      .get()
  );

  // Claiming user CANNOT tamper with totalSavings or role during claim
  await assertFails(
    phoneUserDb.collection("members").doc(preCreatedDocId).update({
      userId: phoneUserUid,
      accountLinked: true,
      totalSavings: 999999,
      updatedAt: pastDate(400),
    })
  );

  // Valid atomic claim succeeds and preserves existing balance & status
  await assertSucceeds(
    phoneUserDb.collection("members").doc(preCreatedDocId).update({
      userId: phoneUserUid,
      accountLinked: true,
      updatedAt: pastDate(400),
    })
  );
  await assertSucceeds(
    phoneUserDb.collection("members").where("userId", "==", phoneUserUid).get()
  );
});

test("Media Gallery Comment System: Own CRUD, fake Member ID & XSS rejection, per-member mute, global toggle, and Admin moderation", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();
  const bobDb = memberBContext().firestore();

  await seedSocietySettings(adminDb, true, true);
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_A_UID).set(makeMemberPayload(MEMBER_A_UID, "BMAS-1001", "MEMBER", "ACTIVE"))
  );
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_B_UID).set({
      ...makeMemberPayload(MEMBER_B_UID, "BMAS-1002", "MEMBER", "ACTIVE"),
      name: "কবির হোসেন",
      email: "bob@example.com",
    })
  );

  const mediaId = "MED-261119-900";
  await assertSucceeds(
    adminDb.collection("media_gallery").doc(mediaId).set({
      mediaCode: mediaId,
      title: "বার্ষিক পিকনিক ২০২৬",
      description: "সকল সদস্যের জন্য আনন্দ ভ্রমণ।",
      category: "EVENT",
      status: "PUBLISHED",
      published: true,
      pinned: false,
      audienceType: "ALL",
      targetMemberUids: [],
      publishedAudienceKeys: ["ALL"],
      mediaUrls: ["https://firebasestorage.googleapis.com/v0/b/gen-lang-client-0960187539.firebasestorage.app/o/media_gallery%2Fpic.jpg"],
      storagePaths: ["media_gallery/MED-261119-900/pic.jpg"],
      fileNames: ["pic.jpg"],
      mimeTypes: ["image/jpeg"],
      storageBackend: "FIREBASE_STORAGE",
      sendAnnouncement: false,
      authorId: ADMIN_UID,
      authorName: "সুপার এডমিন",
      uploadDate: "2026-11-19 12:00:00",
      createdAt: pastDate(3000),
      updatedAt: pastDate(3000),
    })
  );

  const validComment = {
    commentCode: "CMT-001",
    mediaId,
    mediaTitle: "বার্ষিক পিকনিক ২০২৬",
    authorId: MEMBER_A_UID,
    authorMemberDocId: MEMBER_A_UID,
    authorName: "রহিম উদ্দিন",
    authorMemberCode: "BMAS-1001",
    authorRole: "MEMBER",
    text: "অসাধারণ উদ্যোগ! আমি অবশ্যই অংশগ্রহণ করব।",
    edited: false,
    createdAt: pastDate(2000),
    updatedAt: pastDate(2000),
  };

  // Fake Member ID rejected
  await assertFails(
    aliceDb.collection("media_comments").doc("CMT-FAKE").set({
      ...validComment,
      commentCode: "CMT-FAKE",
      authorMemberCode: "BMAS-9999",
    })
  );

  // HTML / Script XSS injection rejected
  await assertFails(
    aliceDb.collection("media_comments").doc("CMT-XSS").set({
      ...validComment,
      commentCode: "CMT-XSS",
      text: "<script>alert('xss')</script>",
    })
  );

  // Valid member comment succeeds
  await assertSucceeds(aliceDb.collection("media_comments").doc("CMT-001").set(validComment));

  // Bob CANNOT edit or delete Alice's comment
  await assertFails(
    bobDb.collection("media_comments").doc("CMT-001").update({
      text: "Hacked by Bob",
      edited: true,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(bobDb.collection("media_comments").doc("CMT-001").delete());

  // Alice CAN edit her own comment
  await assertSucceeds(
    aliceDb.collection("media_comments").doc("CMT-001").update({
      text: "অসাধারণ উদ্যোগ! আমি পরিবারসহ অংশগ্রহণ করব।",
      edited: true,
      updatedAt: pastDate(500),
    })
  );

  // Admin mutes Bob -> Bob CANNOT post new comments
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_B_UID).update({
      commentsDisabled: true,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    bobDb.collection("media_comments").doc("CMT-BOB-1").set({
      ...validComment,
      commentCode: "CMT-BOB-1",
      authorId: MEMBER_B_UID,
      authorMemberDocId: MEMBER_B_UID,
      authorName: "কবির হোসেন",
      authorMemberCode: "BMAS-1002",
      text: "হ্যালো",
    })
  );

  // Admin disables comments globally -> Alice CANNOT post new comment, Admin CAN moderate/delete
  await assertSucceeds(
    adminDb.collection("society_settings").doc("general").update({
      mediaCommentsEnabled: false,
      updatedBy: ADMIN_UID,
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    aliceDb.collection("media_comments").doc("CMT-002").set({
      ...validComment,
      commentCode: "CMT-002",
      text: "আরেকটি মন্তব্য",
    })
  );
  await assertSucceeds(adminDb.collection("media_comments").doc("CMT-001").delete());
});

test("Multi-Method Account Linking: Member can sync verified linked email/phone on same UID without spoofing or role escalation", async () => {
  const adminDb = adminContext().firestore();

  // Seed Member A initially signed in with Phone OTP (no email yet)
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_A_UID).set({
      ...makeMemberPayload(MEMBER_A_UID, "BMAS-1001", "MEMBER", "ACTIVE"),
      email: "",
      normalizedEmail: "",
      phone: "+8801711223344",
      normalizedPhone: "+8801711223344",
    })
  );

  // Member A links verified Google/Email + verified Phone on the exact same Firebase UID
  const linkedAliceDb = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "rahim.verified@gmail.com",
    email_verified: true,
    phone_number: "+8801711223344",
  }).firestore();

  // Syncing verified linked email matching request.auth.token succeeds
  await assertSucceeds(
    linkedAliceDb.collection("members").doc(MEMBER_A_UID).update({
      email: "rahim.verified@gmail.com",
      normalizedEmail: "rahim.verified@gmail.com",
      phone: "+8801711223344",
      normalizedPhone: "+8801711223344",
      updatedAt: pastDate(500),
    })
  );

  // Spoofing another person's email is strictly rejected
  await assertFails(
    linkedAliceDb.collection("members").doc(MEMBER_A_UID).update({
      email: "ahadsiren@gmail.com",
      normalizedEmail: "ahadsiren@gmail.com",
      updatedAt: pastDate(400),
    })
  );

  // Unverified email token cannot overwrite member email
  const unverifiedEmailAliceDb = testEnv.authenticatedContext(MEMBER_A_UID, {
    email: "unverified@gmail.com",
    email_verified: false,
  }).firestore();
  await assertFails(
    unverifiedEmailAliceDb.collection("members").doc(MEMBER_A_UID).update({
      email: "unverified@gmail.com",
      normalizedEmail: "unverified@gmail.com",
      updatedAt: pastDate(300),
    })
  );

  // Attempting to escalate role during sync is strictly rejected
  await assertFails(
    linkedAliceDb.collection("members").doc(MEMBER_A_UID).update({
      email: "rahim.verified@gmail.com",
      normalizedEmail: "rahim.verified@gmail.com",
      role: "SUPER_ADMIN",
      updatedAt: pastDate(200),
    })
  );
});

test("Multi-Method Super Admin Access: Registered Super Admin UID retains admin rights when signing in via linked Phone OTP", async () => {
  const adminGoogleDb = adminContext().firestore();

  // Super Admin registers their exclusive /admins/{uid} record once via Google
  await assertSucceeds(
    adminGoogleDb.collection("admins").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: "ahadsiren@gmail.com",
      name: "সুপার এডমিন",
      grantedBy: ADMIN_UID,
      createdAt: pastDate(2000),
    })
  );

  // Same Super Admin UID signs in via linked Phone OTP (no email claim in token)
  const adminViaPhoneDb = testEnv.authenticatedContext(ADMIN_UID, {
    phone_number: "+8801700000001",
  }).firestore();

  await assertSucceeds(seedSocietySettings(adminViaPhoneDb, true, true));

  // Revoked legacy admin remains strictly blocked
  const revokedDb = testEnv.authenticatedContext("legacy_admin_uid", {
    email: "myuttm3.0@gmail.com",
    email_verified: true,
  }).firestore();
  await assertFails(revokedDb.collection("admins").get());
});

test("Complete App Reset & Cascading Member Deletion: Super Admin self/role deletion strictly blocked; Admin can cascade-delete regular member & all related records", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();

  await seedSocietySettings(adminDb, true, true);

  // Seed Super Admin's own member document and a regular member
  await assertSucceeds(
    adminDb.collection("members").doc(ADMIN_UID).set({
      ...makeMemberPayload(ADMIN_UID, "BMAS-ADMIN", "SUPER_ADMIN", "ACTIVE"),
      email: "ahadsiren@gmail.com",
      normalizedEmail: "ahadsiren@gmail.com",
      totalSavings: 1000,
    })
  );
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_A_UID).set(
      makeMemberPayload(MEMBER_A_UID, "BMAS-1001", "MEMBER", "ACTIVE")
    )
  );

  // Super Admin CANNOT delete their own /members/{ADMIN_UID} document
  await assertFails(adminDb.collection("members").doc(ADMIN_UID).delete());

  // Super Admin CANNOT delete any member doc with role == SUPER_ADMIN
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("members").doc("other_super_admin_doc").set({
      ...makeMemberPayload("other_super_admin_doc", "BMAS-SA2", "SUPER_ADMIN", "ACTIVE"),
      email: "other_sa@example.com",
    });
  });
  await assertFails(adminDb.collection("members").doc("other_super_admin_doc").delete());

  // Seed member-linked savings, user_notifications, and delivery status
  await assertSucceeds(
    adminDb.collection("savings_transactions").doc("TX-CAS-1").set({
      transactionCode: "TX-CAS-1",
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      memberCode: "BMAS-1001",
      memberName: "রহিম উদ্দিন",
      type: "DEPOSIT",
      amount: 1500,
      paymentMethod: "CASH",
      depositDate: "2026-11-19",
      description: "সঞ্চয়",
      recordedBy: ADMIN_UID,
      recordedByName: "সুপার এডমিন",
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    adminDb.collection("user_notifications").doc("UN-CAS-1").set({
      notificationCode: "UN-CAS-1",
      messageId: "MSG-CAS-1",
      recipientUserId: MEMBER_A_UID,
      recipientMemberId: MEMBER_A_UID,
      recipientMemberCode: "BMAS-1001",
      recipientName: "রহিম উদ্দিন",
      title: "রিমাইন্ডার",
      body: "টেস্ট বার্তা",
      preview: "টেস্ট বার্তা",
      attachmentName: "",
      attachmentDataUri: "",
      senderId: ADMIN_UID,
      senderName: "সুপার এডমিন",
      targetType: "INDIVIDUAL",
      deliveryMode: "INTERNET_ONLY",
      read: false,
      readAtDateTime: "",
      sentDateTime: "2026-11-19 10:00:00",
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );

  // Regular member CANNOT delete their own member profile or inbox notification
  await assertFails(aliceDb.collection("members").doc(MEMBER_A_UID).delete());
  await assertFails(aliceDb.collection("user_notifications").doc("UN-CAS-1").delete());

  // Super Admin CAN cascade-delete all regular member records and then the regular member profile
  await assertSucceeds(adminDb.collection("savings_transactions").doc("TX-CAS-1").delete());
  await assertSucceeds(adminDb.collection("user_notifications").doc("UN-CAS-1").delete());
  await assertSucceeds(adminDb.collection("members").doc(MEMBER_A_UID).delete());

  // Super Admin CAN reset own balance counters to 0 while keeping Super Admin doc intact
  await assertSucceeds(
    adminDb.collection("members").doc(ADMIN_UID).update({
      totalSavings: 0,
      totalLoanTaken: 0,
      totalLoanRepaid: 0,
      updatedAt: pastDate(200),
    })
  );
});

test("Phone/Password Auth Claims: SUPER_ADMIN claim grants access, mustChangePassword blocks writes, auth stores & reset requests locked", async () => {
  const claimAdminDb = testEnv.authenticatedContext("custom_admin_ahad", {
    role: "SUPER_ADMIN",
    phone: "+8801711000001",
    mustChangePassword: false,
  }).firestore();

  const pendingPasswordAdminDb = testEnv.authenticatedContext("custom_admin_ahad", {
    role: "SUPER_ADMIN",
    phone: "+8801711000001",
    mustChangePassword: true,
  }).firestore();

  const aliceDb = memberAContext().firestore();

  // Super Admin with resolved password change can read/write settings
  await seedSocietySettings(claimAdminDb, true, true, "custom_admin_ahad");

  // Super Admin with mustChangePassword=true is blocked from admin Firestore operations
  await assertFails(pendingPasswordAdminDb.collection("members").get());
  await assertFails(pendingPasswordAdminDb.collection("expenses").get());

  // Server-only auth stores reject ALL client reads & writes (even Super Admin!)
  await assertFails(claimAdminDb.collection("auth_credentials").doc("custom_admin_ahad").get());
  await assertFails(claimAdminDb.collection("auth_credentials").doc("custom_admin_ahad").set({ passwordHash: "x" }));
  await assertFails(claimAdminDb.collection("auth_phones").doc("+8801711000001").get());
  await assertFails(claimAdminDb.collection("auth_phones").doc("+8801711000001").set({ uid: "spoof" }));
  await assertFails(claimAdminDb.collection("auth_usernames").doc("ahad").get());
  await assertFails(claimAdminDb.collection("auth_rate_limits").doc("login_p_01711").get());
  await assertFails(aliceDb.collection("auth_credentials").doc(MEMBER_A_UID).get());
  await assertFails(aliceDb.collection("auth_phones").doc("+8801711223344").set({ uid: MEMBER_A_UID }));

  // member_applications: forged status, missing email, or cross-user access MUST fail; verified own PENDING application succeeds
  await assertFails(
    aliceDb.collection("member_applications").doc("APP-1").set({
      applicationCode: "APP-0001",
      applicantUid: MEMBER_A_UID,
      fullName: "Alice Forged",
      email: "alice@example.com",
      normalizedEmail: "alice@example.com",
      phone: "01711223344",
      normalizedPhone: "+8801711223344",
      status: "APPROVED",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("member_applications").doc("APP-WRONG-UID").set({
      applicationCode: "APP-0002",
      applicantUid: MEMBER_B_UID,
      fullName: "Alice Wrong UID",
      email: "alice@example.com",
      normalizedEmail: "alice@example.com",
      phone: "01711223344",
      normalizedPhone: "+8801711223344",
      status: "PENDING",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("member_applications").doc("APP-VALID-1").set({
      applicationCode: "APP-1001",
      applicantUid: MEMBER_A_UID,
      fullName: "Alice Applicant",
      email: "alice@example.com",
      normalizedEmail: "alice@example.com",
      phone: "01711223344",
      normalizedPhone: "+8801711223344",
      address: "ঢাকা",
      occupation: "ব্যবসা",
      notes: "",
      status: "PENDING",
      rejectionReason: "",
      approvedMemberUid: "",
      approvedMemberCode: "",
      reviewedBy: "",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  // Applicant can read their own application only, cannot self-update, and cannot read others
  await assertSucceeds(
    aliceDb.collection("member_applications").where("applicantUid", "==", MEMBER_A_UID).get()
  );
  await assertFails(aliceDb.collection("member_applications").get());
  await assertFails(
    aliceDb.collection("member_applications").doc("APP-VALID-1").update({
      status: "APPROVED",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    memberBContext().firestore().collection("member_applications").doc("APP-VALID-1").get()
  );
  await assertSucceeds(claimAdminDb.collection("member_applications").get());
  await assertSucceeds(
    claimAdminDb.collection("member_applications").doc("APP-VALID-1").update({
      status: "APPROVED",
      approvedMemberUid: MEMBER_A_UID,
      approvedMemberCode: "BMAS-1001",
      reviewedBy: "custom_admin_ahad",
      updatedAt: pastDate(400),
    })
  );

  await assertFails(
    aliceDb.collection("password_reset_requests").doc("PWR-1").set({ phone: "+8801711223344", status: "PENDING" })
  );
  await assertFails(aliceDb.collection("password_reset_requests").get());
  await assertSucceeds(claimAdminDb.collection("password_reset_requests").get());
});

test("Extended Member, Expense Income, Branding Settings, and Owner Privilege Escalation Lock", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();
  const ts = pastDate(5000);

  // Admin creates member with extended profile + area + permissions fields
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_A_UID).set({
      ...makeMemberPayload(MEMBER_A_UID, "BMAS-1099", "MEMBER", "ACTIVE"),
      nameEn: "Rahim Uddin",
      fatherName: "Karim Uddin",
      motherName: "Amena Begum",
      dateOfBirth: "1995-05-10",
      gender: "MALE",
      bloodGroup: "O+",
      occupation: "ব্যবসা",
      nidNumber: "1995123456789",
      presentAddress: "মিরপুর, ঢাকা",
      permanentAddress: "কুমিল্লা",
      areaId: "AREA-01",
      areaName: "মিরপুর জোন",
      accountNumber: "AC-1099",
      admissionFee: 500,
      initialDeposit: 2000,
      notes: "নোট",
      permissions: { canManageSavings: false },
      updatedBy: ADMIN_UID,
      clientMutationId: "op_member_1099",
    })
  );

  // Member cannot escalate permissions, areaId, or areaName via owner update
  await assertFails(
    aliceDb.collection("members").doc(MEMBER_A_UID).update({
      permissions: { canManageSavings: true },
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("members").doc(MEMBER_A_UID).update({
      areaId: "AREA-99",
      updatedAt: pastDate(1000),
    })
  );
  // Owner CAN update permitted own contact/photo fields while preserving area/permissions
  await assertSucceeds(
    aliceDb.collection("members").doc(MEMBER_A_UID).update({
      phone: "01799999999",
      updatedAt: pastDate(1000),
    })
  );

  // Expense collection accepts INCOME entries cleanly while preserving legacy expenses
  await assertSucceeds(
    adminDb.collection("expenses").doc("INC-001").set({
      expenseCode: "INC-001",
      category: "ADMISSION_FEE",
      entryType: "INCOME",
      source: "ভর্তি ফি - রহিম",
      amount: 500,
      expenseDate: "2026-11-22",
      description: "সদস্য ভর্তি ফি আয়",
      recordedBy: ADMIN_UID,
      recordedByName: "Admin",
      clientMutationId: "op_inc_001",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("expenses").doc("INC-002").set({
      expenseCode: "INC-002",
      category: "DONATION",
      entryType: "INCOME",
      amount: 500,
      expenseDate: "2026-11-22",
      description: "অনুদান",
      recordedBy: MEMBER_A_UID,
      recordedByName: "Alice",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // SocietySettings accepts larger data-URI logo (e.g. 80KB) + logoHistory + iconPreset + appTaglineBn
  const mediumDataUri = "data:image/png;base64," + "A".repeat(80000);
  await assertSucceeds(
    adminDb.collection("society_settings").doc("general").set({
      societyNameBn: "বন্ধু মহল আস্থা সমিতি",
      societyNameEn: "Bondhu Mohol Astha Somiti",
      logoUri: mediumDataUri,
      logoHistory: [mediumDataUri],
      iconPreset: "SHIELD_GROWTH",
      appTaglineBn: "বিশ্বস্ত সমবায় ও সঞ্চয়",
      contactPhone: "+8801700000000",
      contactEmail: "info@asthasomiti.org",
      address: "ঢাকা, বাংলাদেশ",
      currencyCode: "BDT",
      currencySymbol: "৳",
      defaultInterestRate: 5,
      monthlySavingsTarget: 1000,
      allowMemberLoanRequests: true,
      allowMemberWithdrawals: true,
      memberHomepageEnabled: true,
      mediaCommentsEnabled: true,
      updatedBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("society_settings").doc("general").get());
});

test("New 8 Cooperative Modules: Areas, Committee, Products, Welfare, Bank, Salaries, Adjustments", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();
  const bobDb = memberBContext().firestore();
  const ts = pastDate(5000);

  await seedSocietySettings(adminDb, true, true);
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_A_UID).set(
      makeMemberPayload(MEMBER_A_UID, "BMAS-2001", "MEMBER", "ACTIVE")
    )
  );

  // 1. Areas (Admin write, Member read when homepage enabled)
  await assertSucceeds(
    adminDb.collection("areas").doc("AREA-01").set({
      areaCode: "AR-01",
      name: "মিরপুর জোন",
      upazilaOrZone: "মিরপুর ১০",
      description: "সদর এলাকা",
      collectorName: "আহাদ",
      active: true,
      createdBy: ADMIN_UID,
      updatedBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("areas").get());
  await assertFails(
    aliceDb.collection("areas").doc("AREA-02").set({
      areaCode: "AR-02",
      name: "উত্তরা",
      active: true,
      createdBy: MEMBER_A_UID,
      updatedBy: MEMBER_A_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 2. Committee Members
  await assertSucceeds(
    adminDb.collection("committee_members").doc("CM-01").set({
      committeeCode: "CM-01",
      memberId: MEMBER_A_UID,
      memberCode: "BMAS-2001",
      name: "রহিম উদ্দিন",
      designation: "কোষাধ্যক্ষ",
      phone: "01711000000",
      termStart: "2026-01-01",
      termEnd: "2027-12-31",
      responsibilities: "হিসাব তদারকি",
      active: true,
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("committee_members").get());
  await assertFails(aliceDb.collection("committee_members").doc("CM-01").delete());

  // 3. Society Products
  await assertSucceeds(
    adminDb.collection("society_products").doc("PROD-01").set({
      productCode: "PROD-01",
      productType: "SAVINGS",
      name: "মাসিক সঞ্চয় স্কিম",
      interestOrProfitRate: 8.5,
      minAmount: 500,
      maxAmount: 50000,
      durationMonths: 24,
      active: true,
      description: "নিয়মিত সঞ্চয়",
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("society_products").get());
  await assertFails(
    aliceDb.collection("society_products").doc("PROD-02").set({
      productCode: "PROD-02",
      productType: "LOAN",
      name: "Fake",
      interestOrProfitRate: 5,
      minAmount: 100,
      maxAmount: 1000,
      durationMonths: 12,
      active: true,
      createdBy: MEMBER_A_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 4. Welfare Fund (Admin only)
  await assertSucceeds(
    adminDb.collection("welfare_fund").doc("WF-01").set({
      txCode: "WF-01",
      entryType: "CONTRIBUTION",
      memberId: MEMBER_A_UID,
      memberName: "রহিম উদ্দিন",
      memberCode: "BMAS-2001",
      amount: 1000,
      paymentMethod: "CASH",
      entryDate: "2026-11-22",
      purpose: "কল্যাণ অনুদান",
      recordedBy: ADMIN_UID,
      recordedByName: "Admin",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(aliceDb.collection("welfare_fund").get());

  // 5. Bank Accounts & Immutable Bank Transactions (Admin only, requires parent account)
  await assertSucceeds(
    adminDb.collection("bank_accounts").doc("BANK-01").set({
      accountCode: "BK-01",
      bankName: "ইসলামী ব্যাংক",
      branchName: "মিরপুর",
      accountNumber: "20501234567",
      accountHolderName: "বন্ধু মহল আস্থা সমিতি",
      accountType: "CURRENT",
      currentBalance: 50000,
      active: true,
      notes: "মূল ব্যাংক হিসাব",
      updatedBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(aliceDb.collection("bank_accounts").get());
  await assertSucceeds(
    adminDb.collection("bank_transactions").doc("BTX-01").set({
      txCode: "BTX-01",
      bankAccountId: "BANK-01",
      bankName: "ইসলামী ব্যাংক",
      accountNumber: "20501234567",
      entryType: "DEPOSIT",
      amount: 10000,
      entryDate: "2026-11-22",
      referenceNumber: "REF-11",
      description: "নগদ জমা",
      recordedBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Bank transaction cannot be mutated (immutable) or forged with missing parent bank account
  await assertFails(
    adminDb.collection("bank_transactions").doc("BTX-01").update({ amount: 99999 })
  );
  await assertFails(
    adminDb.collection("bank_transactions").doc("BTX-02").set({
      txCode: "BTX-02",
      bankAccountId: "MISSING-BANK",
      bankName: "ইসলামী ব্যাংক",
      accountNumber: "20501234567",
      entryType: "DEPOSIT",
      amount: 500,
      entryDate: "2026-11-22",
      description: "Invalid",
      recordedBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 6. Staff Salaries (Admin only)
  await assertSucceeds(
    adminDb.collection("staff_salaries").doc("SAL-01").set({
      salaryCode: "SAL-01",
      staffName: "মোঃ করিম",
      designation: "মাঠকর্মী",
      phone: "01811000000",
      salaryMonth: "2026-11",
      baseAmount: 12000,
      bonusAmount: 1000,
      deductionAmount: 0,
      netAmount: 13000,
      paymentMethod: "BKASH",
      paymentDate: "2026-11-22",
      status: "PAID",
      notes: "নভেম্বর বেতন",
      recordedBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(aliceDb.collection("staff_salaries").get());

  // 7. Financial Adjustments (Admin create only, immutable update:false, scoped member own-read)
  await assertSucceeds(
    adminDb.collection("financial_adjustments").doc("ADJ-01").set({
      adjustmentCode: "ADJ-01",
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      memberName: "রহিম উদ্দিন",
      memberCode: "BMAS-2001",
      targetBucket: "SAVINGS",
      direction: "INCREASE",
      amount: 500,
      reason: "প্রারম্ভিক হিসাব সমন্বয়",
      adjustedDate: "2026-11-22",
      approvedBy: ADMIN_UID,
      approvedByName: "Admin",
      createdAt: ts,
    })
  );
  await assertFails(
    adminDb.collection("financial_adjustments").doc("ADJ-01").update({ amount: 1000 })
  );
  await assertSucceeds(aliceDb.collection("financial_adjustments").doc("ADJ-01").get());
  await assertFails(bobDb.collection("financial_adjustments").doc("ADJ-01").get());
});

test("Online Payments, E-Receipts, Nominees, Loan Receipt Confirmation, and Admin Notification Security", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();
  const bobDb = memberBContext().firestore();
  const ts = pastDate(5000);

  await seedSocietySettings(adminDb, true, true);
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_A_UID).set({
      ...makeMemberPayload(MEMBER_A_UID, "BMAS-3001", "MEMBER", "ACTIVE"),
      policyNumber: "POL-3001",
    })
  );

  // Payment transactions cannot be forged or mutated from client SDKs
  await assertFails(
    aliceDb.collection("payment_transactions").doc("PAY-FAKE").set({
      paymentId: "PAY-FAKE",
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      amount: 5000,
      provider: "BKASH",
      status: "SUCCESS",
      credited: true,
    })
  );
  await assertFails(aliceDb.collection("used_payment_tx_ids").doc("BKASH_123").get());

  // E-Receipts: Admin can create, immutable afterwards; Member A reads own only
  await assertSucceeds(
    adminDb.collection("e_receipts").doc("RCP-2026-101").set({
      receiptNumber: "RCP-2026-101",
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      memberName: "Alice",
      memberCode: "BMAS-3001",
      category: "SAVINGS_DEPOSIT",
      transactionId: "TX-101",
      paymentMethod: "BKASH",
      amount: 2000,
      approvedByAdminName: "ahad",
      status: "CONFIRMED",
      issuedAtText: "2026-11-23",
      createdAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("e_receipts").doc("RCP-2026-101").get());
  await assertFails(bobDb.collection("e_receipts").doc("RCP-2026-101").get());
  await assertFails(adminDb.collection("e_receipts").doc("RCP-2026-101").update({ amount: 9000 }));

  // Nominees: Member A manages own nominee; Member B cannot read or modify Member A's nominee
  await assertSucceeds(
    aliceDb.collection("nominees").doc("NOM-3001-1").set({
      nomineeCode: "NOM-3001-1",
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      memberCode: "BMAS-3001",
      memberName: "Alice",
      fullName: "Fatema Begum",
      relation: "স্ত্রী",
      phone: "01711223344",
      address: "ঢাকা",
      sharePercentage: 100,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("nominees").doc("NOM-3001-1").get());
  await assertFails(bobDb.collection("nominees").doc("NOM-3001-1").get());
  await assertFails(
    bobDb.collection("nominees").doc("NOM-3001-1").update({ sharePercentage: 50, updatedAt: pastDate(1000) })
  );

  // Admin notifications are Super Admin ONLY; members cannot read or create
  await assertFails(aliceDb.collection("admin_notifications").get());
  await assertFails(
    aliceDb.collection("admin_notifications").doc("AN-1").set({ title: "Spoof", read: false })
  );

  // Member CAN confirm receipt on own ACTIVE loan (and ONLY those receipt-confirmation keys)
  await assertSucceeds(
    adminDb.collection("loans").doc("LOAN-3001").set({
      loanCode: "LN-3001",
      policyNumber: "POL-3001",
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      memberName: "Alice",
      memberCode: "BMAS-3001",
      principalAmount: 10000,
      interestRate: 5,
      durationMonths: 12,
      monthlyInstallment: 875,
      totalPayable: 10500,
      paidAmount: 0,
      remainingBalance: 10500,
      purpose: "ব্যবসা",
      remarks: "",
      status: "ACTIVE",
      applicationDate: "2026-11-23",
      disbursementMethod: "BKASH",
      memberReceiptConfirmed: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("loans").doc("LOAN-3001").update({
      memberReceiptConfirmed: true,
      memberReceiptConfirmedAt: "2026-11-23",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("loans").doc("LOAN-3001").update({
      remainingBalance: 0,
      updatedAt: pastDate(1000),
    })
  );
});

test("Admin Gmail Linking to Existing Member: Verified Google user claims linked account while spoofed or duplicate claims fail", async () => {
  const adminDb = adminContext().firestore();
  const bobDb = memberBContext().firestore();
  const ts = pastDate(6000);
  const memberDocId = "existing_unlinked_member_4001";
  const linkedEmail = "rahim.linked@gmail.com";
  const linkedUid = "google_rahim_uid_4001";

  const linkedUserDb = testEnv.authenticatedContext(linkedUid, {
    email: linkedEmail,
    email_verified: true,
  }).firestore();
  const unverifiedUserDb = testEnv.authenticatedContext("unverified_rahim_uid", {
    email: linkedEmail,
    email_verified: false,
  }).firestore();

  // 1. Admin initially created member without Gmail/UID
  await assertSucceeds(
    adminDb.collection("members").doc(memberDocId).set({
      userId: "",
      memberCode: "BMAS-4001",
      name: "রহিম মিয়া",
      email: "",
      normalizedEmail: "",
      phone: "01755001122",
      normalizedPhone: "+8801755001122",
      address: "কুমিল্লা",
      role: "MEMBER",
      status: "ACTIVE",
      joiningDate: "2026-11-20",
      totalSavings: 15500,
      totalLoanTaken: 5000,
      totalLoanRepaid: 2000,
      preCreated: true,
      accountLinked: false,
      commentsDisabled: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 2. Admin links Gmail to existing account while preserving memberCode & savings
  await assertSucceeds(
    adminDb.collection("members").doc(memberDocId).update({
      email: linkedEmail,
      normalizedEmail: linkedEmail,
      preCreated: true,
      accountLinked: false,
      updatedAt: pastDate(3000),
    })
  );

  // 3. Unverified email spoof or unrelated Bob cannot read or claim
  await assertFails(unverifiedUserDb.collection("members").doc(memberDocId).get());
  await assertFails(bobDb.collection("members").doc(memberDocId).get());
  await assertFails(
    unverifiedUserDb.collection("members").doc(memberDocId).update({
      userId: "unverified_rahim_uid",
      accountLinked: true,
      updatedAt: pastDate(1000),
    })
  );

  // 4. Verified Google user reads & claims the pre-created linked member atomically
  await assertSucceeds(
    linkedUserDb.collection("members")
      .where("normalizedEmail", "==", linkedEmail)
      .where("userId", "==", "")
      .where("preCreated", "==", true)
      .where("accountLinked", "==", false)
      .get()
  );
  await assertSucceeds(
    linkedUserDb.collection("members").doc(memberDocId).update({
      userId: linkedUid,
      accountLinked: true,
      updatedAt: pastDate(1000),
    })
  );

  // 5. Once claimed (userId != ''), a second claim attempt is strictly denied
  await assertFails(
    bobDb.collection("members").doc(memberDocId).update({
      userId: MEMBER_B_UID,
      accountLinked: true,
      updatedAt: pastDate(500),
    })
  );
});

test("Single-field Google email queries, legacy incomplete member docs, and member profile updates succeed without PERMISSION_DENIED", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();
  const bobDb = memberBContext().firestore();
  const ts = pastDate(8000);

  const legacyEmail = "Legacy.Member@gmail.com";
  const legacyNormEmail = "legacy.member@gmail.com";
  const legacyUid = "google_legacy_uid_5001";
  const legacyUserDb = testEnv.authenticatedContext(legacyUid, {
    email: legacyNormEmail,
    email_verified: true,
  }).firestore();
  const wrongUserDb = testEnv.authenticatedContext("wrong_google_uid", {
    email: "other@gmail.com",
    email_verified: true,
  }).firestore();
  const unverifiedSameEmailDb = testEnv.authenticatedContext("unverified_legacy_uid", {
    email: legacyNormEmail,
    email_verified: false,
  }).firestore();

  // Seed legacy incomplete member doc via securityRulesDisabled (no createdAt, null optional fields, preCreated=false)
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const rawDb = ctx.firestore();
    await rawDb.collection("members").doc("legacy_mem_5001").set({
      userId: "",
      memberCode: "BMAS-5001",
      name: "সালেহা বেগম",
      email: legacyEmail,
      normalizedEmail: legacyNormEmail,
      phone: null,
      address: null,
      role: "MEMBER",
      status: "ACTIVE",
      totalSavings: 22000,
      totalLoanTaken: 0,
      totalLoanRepaid: 0,
      preCreated: false,
      accountLinked: false,
      updatedAt: ts,
    });
    await rawDb.collection("members").doc("legacy_email_only_5002").set({
      userId: "",
      memberCode: "BMAS-5002",
      name: "করিম শেখ",
      email: legacyNormEmail,
      role: "MEMBER",
      status: "ACTIVE",
      totalSavings: 9000,
      updatedAt: ts,
    });
  });

  // Single-field query by normalizedEmail (zero composite index needed) works for matching verified Google user
  const singleFieldSnap = await assertSucceeds(
    legacyUserDb.collection("members").where("normalizedEmail", "==", legacyNormEmail).limit(10).get()
  );
  assert.equal(singleFieldSnap.docs.length, 1);
  assert.equal(singleFieldSnap.docs[0].id, "legacy_mem_5001");

  // Single-field query by legacy email field also works for matching verified Google user
  const emailOnlySnap = await assertSucceeds(
    legacyUserDb.collection("members").where("email", "==", legacyNormEmail).limit(10).get()
  );
  assert.equal(emailOnlySnap.docs.length, 1);
  assert.equal(emailOnlySnap.docs[0].id, "legacy_email_only_5002");

  // Non-matching verified email and unverified token are denied
  await assertFails(
    wrongUserDb.collection("members").where("normalizedEmail", "==", legacyNormEmail).limit(10).get()
  );
  await assertFails(
    unverifiedSameEmailDb.collection("members").where("normalizedEmail", "==", legacyNormEmail).limit(10).get()
  );

  // Admin can update legacy incomplete member doc (preserving memberCode & savings, resetting/saving fields)
  await assertSucceeds(
    adminDb.collection("members").doc("legacy_mem_5001").update({
      memberCode: "BMAS-5001",
      name: "সালেহা বেগম",
      phone: "01712345678",
      normalizedPhone: "+8801712345678",
      address: "ঢাকা",
      email: legacyNormEmail,
      normalizedEmail: legacyNormEmail,
      userId: "",
      preCreated: true,
      accountLinked: false,
      updatedAt: pastDate(2000),
    })
  );

  // Verified Google user claims legacy doc missing createdAt while preserving totalSavings
  await assertSucceeds(
    legacyUserDb.collection("members").doc("legacy_mem_5001").update({
      userId: legacyUid,
      accountLinked: true,
      preCreated: true,
      email: legacyNormEmail,
      normalizedEmail: legacyNormEmail,
      updatedAt: pastDate(1000),
    })
  );

  // Owner updates own profile on legacy doc (even with missing optional fields)
  await assertSucceeds(
    legacyUserDb.collection("members").doc("legacy_mem_5001").update({
      name: "সালেহা খাতুন",
      phone: "01712345678",
      normalizedPhone: "+8801712345678",
      address: "মিরপুর, ঢাকা",
      updatedAt: pastDate(500),
    })
  );

  // Other members (Alice/Bob) still cannot read legacy_mem_5001
  await assertFails(aliceDb.collection("members").doc("legacy_mem_5001").get());
  await assertFails(bobDb.collection("members").doc("legacy_mem_5001").get());
});

test("Membership Validity: Admin-only create/edit/renew/EXPIRED status and strict block on member tampering", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();
  const bobDb = memberBContext().firestore();

  await seedSocietySettings(adminDb, true, true);

  // Admin creates Member A with 1-year validity & initial history entry
  const initialMember = {
    ...makeMemberPayload(MEMBER_A_UID, "BMAS-6001", "MEMBER", "ACTIVE"),
    membershipValidityType: "YEARS",
    membershipDurationValue: 1,
    membershipStartDate: "2026-01-01",
    membershipExpiryDate: "2027-01-01",
    membershipRenewedCount: 0,
    membershipLastRenewedAt: "",
    membershipHistory: [
      {
        actionType: "INITIAL",
        validityType: "YEARS",
        durationValue: 1,
        startDate: "2026-01-01",
        previousExpiryDate: "",
        newExpiryDate: "2027-01-01",
        changedBy: ADMIN_UID,
        changedByName: "সুপার এডমিন",
        changedAt: "2026-01-01",
        notes: "নতুন সদস্য নিবন্ধন",
      },
    ],
  };
  await assertSucceeds(adminDb.collection("members").doc(MEMBER_A_UID).set(initialMember));

  // Member CANNOT self-register with pre-set membership expiry or EXPIRED status
  await assertFails(
    bobDb.collection("members").doc(MEMBER_B_UID).set({
      ...makeMemberPayload(MEMBER_B_UID, "BMAS-6002", "MEMBER", "PENDING"),
      membershipValidityType: "YEARS",
      membershipDurationValue: 5,
      membershipStartDate: "2026-01-01",
      membershipExpiryDate: "2031-01-01",
    })
  );

  // Member A CANNOT extend own membershipExpiryDate, status, or history
  await assertFails(
    aliceDb.collection("members").doc(MEMBER_A_UID).update({
      membershipExpiryDate: "2099-12-31",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("members").doc(MEMBER_A_UID).update({
      membershipValidityType: "NONE",
      membershipHistory: [],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("members").doc(MEMBER_A_UID).update({
      status: "EXPIRED",
      updatedAt: pastDate(1000),
    })
  );

  // Admin can mark member EXPIRED (preserving totalSavings) and then renew with history
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_A_UID).update({
      status: "EXPIRED",
      updatedAt: pastDate(800),
    })
  );
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_A_UID).update({
      status: "ACTIVE",
      membershipValidityType: "MONTHS",
      membershipDurationValue: 6,
      membershipStartDate: "2027-01-01",
      membershipExpiryDate: "2027-07-01",
      membershipRenewedCount: 1,
      membershipLastRenewedAt: "2027-01-02",
      membershipHistory: [
        ...initialMember.membershipHistory,
        {
          actionType: "RENEW",
          validityType: "MONTHS",
          durationValue: 6,
          startDate: "2027-01-01",
          previousExpiryDate: "2027-01-01",
          newExpiryDate: "2027-07-01",
          changedBy: ADMIN_UID,
          changedByName: "সুপার এডমিন",
          changedAt: "2027-01-02",
          notes: "৬ মাস নবায়ন",
        },
      ],
      updatedAt: pastDate(500),
    })
  );
});

test("Digital Money Ledger (member_ledger_entries): Admin CRUD with editHistory, strict member own-read isolation", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();
  const bobDb = memberBContext().firestore();

  await seedSocietySettings(adminDb, true, true);
  await adminDb.collection("members").doc(MEMBER_A_UID).set(makeMemberPayload(MEMBER_A_UID, "BMAS-7001", "MEMBER", "ACTIVE"));
  await adminDb.collection("members").doc(MEMBER_B_UID).set(makeMemberPayload(MEMBER_B_UID, "BMAS-7002", "MEMBER", "ACTIVE"));

  const entryId = "LDG-261129-1001";
  const payload = {
    entryCode: entryId,
    memberId: MEMBER_A_UID,
    memberUserId: MEMBER_A_UID,
    memberName: "সদস্য ক",
    memberCode: "BMAS-7001",
    entryKind: "OTHER",
    direction: "CREDIT",
    amount: 750,
    paymentMethod: "CASH",
    entryDate: "2026-11-29",
    description: "বার্ষিক মুনাফা বোনাস জমা",
    referenceId: "REF-701",
    recordedBy: ADMIN_UID,
    recordedByName: "সুপার এডমিন",
    updatedBy: ADMIN_UID,
    updatedByName: "সুপার এডমিন",
    editHistory: [],
    createdAt: pastDate(3000),
    updatedAt: pastDate(3000),
  };

  await assertFails(unauthDb.collection("member_ledger_entries").get());
  await assertFails(aliceDb.collection("member_ledger_entries").doc(entryId).set(payload));
  await assertSucceeds(adminDb.collection("member_ledger_entries").doc(entryId).set(payload));

  // Member A reads only own ledger entries; Member B and unfiltered list fail
  await assertSucceeds(aliceDb.collection("member_ledger_entries").where("memberUserId", "==", MEMBER_A_UID).get());
  await assertSucceeds(aliceDb.collection("member_ledger_entries").doc(entryId).get());
  await assertFails(bobDb.collection("member_ledger_entries").doc(entryId).get());
  await assertFails(bobDb.collection("member_ledger_entries").get());

  // Admin updates with editHistory; Member cannot update or delete
  await assertFails(aliceDb.collection("member_ledger_entries").doc(entryId).update({ amount: 99999, updatedAt: pastDate(1000) }));
  await assertFails(aliceDb.collection("member_ledger_entries").doc(entryId).delete());
  await assertSucceeds(
    adminDb.collection("member_ledger_entries").doc(entryId).update({
      amount: 900,
      description: "সংশোধিত বার্ষিক মুনাফা বোনাস",
      editHistory: ["৳৭৫০ -> ৳৯০০ (হিসাব সংশোধন)"],
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(adminDb.collection("member_ledger_entries").doc(entryId).delete());
});

test("Google Sign-In Provider Claim: sign_in_provider=google.com works even when email_verified=false, while non-google unverified fails", async () => {
  const adminDb = adminContext().firestore();
  const googleMemberUid = "google_claim_uid_1";
  const googleEmail = "precreated.member@gmail.com";

  await assertSucceeds(
    adminDb.collection("members").doc("MEM_PRE_G1").set({
      userId: "",
      memberCode: "BMAS-901",
      name: "Google Precreated Member",
      email: googleEmail,
      normalizedEmail: googleEmail,
      phone: "01755667788",
      address: "ঢাকা",
      role: "MEMBER",
      status: "ACTIVE",
      loginEnabled: true,
      joiningDate: "2026-11-29",
      totalSavings: 5000,
      totalLoanTaken: 0,
      totalLoanRepaid: 0,
      createdAt: pastDate(4000),
      updatedAt: pastDate(4000),
    })
  );

  // Non-Google token with email_verified: false MUST fail claim and application submit
  const unverifiedNonGoogleDb = testEnv.authenticatedContext(googleMemberUid, {
    email: googleEmail,
    email_verified: false,
    firebase: { sign_in_provider: "password" },
  }).firestore();

  await assertFails(
    unverifiedNonGoogleDb.collection("members").doc("MEM_PRE_G1").update({
      userId: googleMemberUid,
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    unverifiedNonGoogleDb.collection("member_applications").doc("APP-G1-FAIL").set({
      applicationCode: "APP-9001",
      applicantUid: googleMemberUid,
      fullName: "Blocked User",
      email: googleEmail,
      normalizedEmail: googleEmail,
      phone: "01755667788",
      normalizedPhone: "+8801755667788",
      address: "ঢাকা",
      occupation: "",
      notes: "",
      status: "PENDING",
      rejectionReason: "",
      approvedMemberUid: "",
      approvedMemberCode: "",
      reviewedBy: "",
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );

  // Google provider token (sign_in_provider == 'google.com') MUST succeed reading & claiming pre-saved profile and submitting application
  const googleProviderDb = testEnv.authenticatedContext(googleMemberUid, {
    email: googleEmail,
    email_verified: false,
    firebase: { sign_in_provider: "google.com" },
  }).firestore();

  await assertSucceeds(
    googleProviderDb.collection("members").where("normalizedEmail", "==", googleEmail).get()
  );
  await assertSucceeds(
    googleProviderDb.collection("members").doc("MEM_PRE_G1").update({
      userId: googleMemberUid,
      updatedAt: pastDate(1500),
    })
  );
  await assertSucceeds(
    googleProviderDb.collection("member_applications").doc("APP-G1-OK").set({
      applicationCode: "APP-9002",
      applicantUid: googleMemberUid,
      fullName: "Google Verified Applicant",
      email: googleEmail,
      normalizedEmail: googleEmail,
      phone: "01755667788",
      normalizedPhone: "+8801755667788",
      address: "ঢাকা",
      occupation: "ব্যবসা",
      notes: "",
      status: "PENDING",
      rejectionReason: "",
      approvedMemberUid: "",
      approvedMemberCode: "",
      reviewedBy: "",
      createdAt: pastDate(1500),
      updatedAt: pastDate(1500),
    })
  );
});

test("Pre-created member with userId=null and email=null claims cleanly without CEL null.lower() crash", async () => {
  const memberUid = "google_null_fields_uid";
  const memberEmail = "null.fields.member@gmail.com";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("members").doc("MEM_NULL_FIELDS").set({
      userId: null,
      memberCode: "BMAS-902",
      name: "Null Fields Member",
      email: null,
      normalizedEmail: memberEmail,
      phone: "01711009988",
      normalizedPhone: "+8801711009988",
      address: "ঢাকা",
      role: "MEMBER",
      status: "ACTIVE",
      loginEnabled: true,
      accountLinked: false,
      joiningDate: "2026-11-30",
      totalSavings: 3000,
      totalLoanTaken: 0,
      totalLoanRepaid: 0,
      createdAt: pastDate(4000),
      updatedAt: pastDate(4000),
    });
  });

  const memberDb = testEnv.authenticatedContext(memberUid, {
    email: memberEmail,
    email_verified: true,
    firebase: { sign_in_provider: "google.com" },
  }).firestore();

  const listSnap = await assertSucceeds(
    memberDb.collection("members").where("normalizedEmail", "==", memberEmail).get()
  );
  assert.equal(listSnap.size, 1);

  await assertSucceeds(memberDb.collection("members").doc("MEM_NULL_FIELDS").get());
  await assertSucceeds(
    memberDb.collection("members").doc("MEM_NULL_FIELDS").update({
      userId: memberUid,
      accountLinked: true,
      email: memberEmail,
      normalizedEmail: memberEmail,
      updatedAt: pastDate(1000),
    })
  );

  // Other user MUST still be denied reading or updating the claimed member doc
  const otherDb = testEnv.authenticatedContext("intruder_uid_902", {
    email: "intruder902@gmail.com",
    email_verified: true,
    firebase: { sign_in_provider: "google.com" },
  }).firestore();
  await assertFails(otherDb.collection("members").doc("MEM_NULL_FIELDS").get());
  await assertFails(
    otherDb.collection("members").doc("MEM_NULL_FIELDS").update({
      userId: "intruder_uid_902",
      updatedAt: pastDate(500),
    })
  );
});

test("Same-UID claim repair sets accountLinked=true and revoked legacy email can apply as member while blocked from admin", async () => {
  const adminDb = adminContext().firestore();
  const sameUid = "same_uid_repair_1";
  const sameEmail = "repair.member@gmail.com";

  await assertSucceeds(
    adminDb.collection("members").doc("MEM_REPAIR_1").set({
      userId: sameUid,
      memberCode: "BMAS-903",
      name: "Same UID Repair Member",
      email: sameEmail,
      normalizedEmail: "",
      phone: "01722334455",
      address: "ঢাকা",
      role: "MEMBER",
      status: "ACTIVE",
      loginEnabled: true,
      accountLinked: false,
      joiningDate: "2026-11-30",
      totalSavings: 2500,
      totalLoanTaken: 0,
      totalLoanRepaid: 0,
      createdAt: pastDate(4000),
      updatedAt: pastDate(4000),
    })
  );

  const sameUidDb = testEnv.authenticatedContext(sameUid, {
    email: sameEmail,
    email_verified: true,
    firebase: { sign_in_provider: "google.com" },
  }).firestore();

  await assertSucceeds(
    sameUidDb.collection("members").doc("MEM_REPAIR_1").update({
      userId: sameUid,
      accountLinked: true,
      email: sameEmail,
      normalizedEmail: sameEmail,
      updatedAt: pastDate(1000),
    })
  );

  // Revoked legacy admin email remains blocked from admin collections, but may submit own verified application
  const legacyDb = testEnv.authenticatedContext("legacy_user_uid", {
    email: "myuttm3.0@gmail.com",
    email_verified: true,
    firebase: { sign_in_provider: "google.com" },
  }).firestore();
  await assertFails(legacyDb.collection("admins").get());
  await assertFails(legacyDb.collection("members").get());
  await assertSucceeds(
    legacyDb.collection("member_applications").doc("APP-LEGACY-SELF").set({
      applicationCode: "APP-9003",
      applicantUid: "legacy_user_uid",
      fullName: "Legacy User As Member",
      email: "myuttm3.0@gmail.com",
      normalizedEmail: "myuttm3.0@gmail.com",
      phone: "01799887766",
      normalizedPhone: "+8801799887766",
      address: "ঢাকা",
      occupation: "ব্যবসা",
      notes: "",
      status: "PENDING",
      rejectionReason: "",
      approvedMemberUid: "",
      approvedMemberCode: "",
      reviewedBy: "",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
});

test("Savings & Profit Plans: Super Admin full CRUD + 4 audience targets; Members read ONLY targeted published plans + SAVINGS_PLAN notifications", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();
  const bobDb = memberBContext().firestore();
  await seedSocietySettings(adminDb, true, true);

  const publishedAllPlan = {
    planCode: "SPP-261130-001",
    planName: "৩ বছর মেয়াদী ১,০০০ টাকা মাসিক সঞ্চয়",
    monthlySavings: 1000,
    durationValue: 3,
    durationUnit: "YEARS",
    totalMonths: 36,
    totalPrincipal: 36000,
    profitRatePercent: 15,
    profitAmount: 5400,
    totalMaturityAmount: 41400,
    additionalRates: [20],
    notes: "নিয়মিত মাসিক সঞ্চয় পরিকল্পনা",
    audienceType: "ALL",
    targetMemberIds: [],
    targetMemberUids: [],
    targetMemberCodes: [],
    targetMemberNames: [],
    targetGroupId: "",
    targetGroupName: "",
    publishedAudienceKeys: ["ALL"],
    published: true,
    status: "PUBLISHED",
    createdBy: ADMIN_UID,
    createdByName: "সুপার এডমিন",
    updatedBy: ADMIN_UID,
    updatedByName: "সুপার এডমিন",
    createdAt: pastDate(3000),
    updatedAt: pastDate(3000),
  };

  const aliceOnlyPlan = {
    ...publishedAllPlan,
    planCode: "SPP-261130-003",
    planName: "শুধু Alice-এর জন্য বিশেষ পরিকল্পনা",
    audienceType: "SINGLE_MEMBER",
    targetMemberIds: [MEMBER_A_UID],
    targetMemberUids: [MEMBER_A_UID],
    targetMemberCodes: ["BMAS-001"],
    targetMemberNames: ["Alice"],
    publishedAudienceKeys: [MEMBER_A_UID],
  };

  const groupBobPlan = {
    ...publishedAllPlan,
    planCode: "SPP-261130-004",
    planName: "মিরপুর জোন বিশেষ পরিকল্পনা",
    audienceType: "GROUP",
    targetMemberIds: [MEMBER_B_UID],
    targetMemberUids: [MEMBER_B_UID],
    targetMemberCodes: ["BMAS-002"],
    targetMemberNames: ["Bob"],
    targetGroupId: "AREA-01",
    targetGroupName: "মিরপুর জোন",
    publishedAudienceKeys: [MEMBER_B_UID],
  };

  const unpublishedPlan = {
    ...publishedAllPlan,
    planCode: "SPP-261130-002",
    planName: "খসড়া ৫ বছর পরিকল্পনা",
    monthlySavings: 2000,
    durationValue: 5,
    durationUnit: "YEARS",
    totalMonths: 60,
    totalPrincipal: 120000,
    profitRatePercent: 25,
    profitAmount: 30000,
    totalMaturityAmount: 150000,
    additionalRates: [15, 20],
    publishedAudienceKeys: [],
    published: false,
    status: "UNPUBLISHED",
  };

  // Unauthenticated & Members cannot read unfiltered or write plans
  await assertFails(unauthDb.collection("savings_profit_plans").where("publishedAudienceKeys", "array-contains", "ALL").get());
  await assertFails(aliceDb.collection("savings_profit_plans").doc("SPP-261130-001").set(publishedAllPlan));

  // Super Admin creates ALL, SINGLE_MEMBER, GROUP, and UNPUBLISHED plans
  await assertSucceeds(adminDb.collection("savings_profit_plans").doc("SPP-261130-001").set(publishedAllPlan));
  await assertSucceeds(adminDb.collection("savings_profit_plans").doc("SPP-261130-002").set(unpublishedPlan));
  await assertSucceeds(adminDb.collection("savings_profit_plans").doc("SPP-261130-003").set(aliceOnlyPlan));
  await assertSucceeds(adminDb.collection("savings_profit_plans").doc("SPP-261130-004").set(groupBobPlan));

  // Mismatched published/status or unpublished non-empty publishedAudienceKeys MUST fail
  await assertFails(
    adminDb.collection("savings_profit_plans").doc("SPP-BAD-1").set({
      ...publishedAllPlan,
      planCode: "SPP-BAD-1",
      published: true,
      status: "UNPUBLISHED",
    })
  );
  await assertFails(
    adminDb.collection("savings_profit_plans").doc("SPP-BAD-2").set({
      ...unpublishedPlan,
      planCode: "SPP-BAD-2",
      published: false,
      status: "UNPUBLISHED",
      publishedAudienceKeys: ["ALL"],
    })
  );

  // Admin can list all and get unpublished
  const adminAllSnap = await assertSucceeds(adminDb.collection("savings_profit_plans").get());
  assert.equal(adminAllSnap.size, 4);
  await assertSucceeds(adminDb.collection("savings_profit_plans").doc("SPP-261130-002").get());

  // Alice sees ALL + her SINGLE_MEMBER plan, NOT Bob's GROUP plan or unpublished plan
  const aliceAllSnap = await assertSucceeds(
    aliceDb.collection("savings_profit_plans").where("publishedAudienceKeys", "array-contains", "ALL").get()
  );
  assert.equal(aliceAllSnap.size, 1);
  const aliceTargetedSnap = await assertSucceeds(
    aliceDb.collection("savings_profit_plans").where("publishedAudienceKeys", "array-contains", MEMBER_A_UID).get()
  );
  assert.equal(aliceTargetedSnap.size, 1);
  await assertSucceeds(aliceDb.collection("savings_profit_plans").doc("SPP-261130-003").get());
  await assertFails(aliceDb.collection("savings_profit_plans").doc("SPP-261130-004").get());
  await assertFails(bobDb.collection("savings_profit_plans").doc("SPP-261130-003").get());
  await assertSucceeds(bobDb.collection("savings_profit_plans").doc("SPP-261130-004").get());

  // Members CANNOT list all plans unfiltered, CANNOT get unpublished plan, CANNOT update or delete
  await assertFails(aliceDb.collection("savings_profit_plans").get());
  await assertFails(aliceDb.collection("savings_profit_plans").doc("SPP-261130-002").get());
  await assertFails(
    aliceDb.collection("savings_profit_plans").doc("SPP-261130-001").update({
      profitRatePercent: 50,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(aliceDb.collection("savings_profit_plans").doc("SPP-261130-001").delete());

  // Admin can send targeted SAVINGS_PLAN deep-link notification and publish/delete plan
  await assertSucceeds(
    adminDb.collection("notifications").doc("NOTI-PLAN-1").set({
      title: "নতুন সঞ্চয় ও মুনাফার পরিকল্পনা প্রকাশিত",
      message: "শুধু Alice-এর জন্য বিশেষ পরিকল্পনা",
      targetType: "MEMBER",
      targetUserId: MEMBER_A_UID,
      targetMemberName: "Alice",
      category: "SAVINGS_PLAN",
      deepLinkType: "SAVINGS_PLAN",
      deepLinkId: "SPP-261130-003",
      readByUids: [],
      createdBy: ADMIN_UID,
      createdByName: "সুপার এডমিন",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("savings_profit_plans").doc("SPP-261130-002").update({
      published: true,
      status: "PUBLISHED",
      publishedAudienceKeys: ["ALL"],
      updatedAt: pastDate(500),
    })
  );
  const afterPublishSnap = await assertSucceeds(
    aliceDb.collection("savings_profit_plans").where("publishedAudienceKeys", "array-contains", "ALL").get()
  );
  assert.equal(afterPublishSnap.size, 2);
  await assertSucceeds(adminDb.collection("savings_profit_plans").doc("SPP-261130-002").delete());
  await assertFails(aliceDb.collection("savings_profit_plans").doc("SPP-261130-002").get());
});

test("FDR Offers & Interest Requests: 4-mode targeting, member interest submission, strict fdr_accounts isolation & anti-forgery", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();
  const bobDb = memberBContext().firestore();
  await seedSocietySettings(adminDb, true, true);

  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_A_UID).set(makeMemberPayload(MEMBER_A_UID, "BMAS-1001", "MEMBER", "ACTIVE"))
  );
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_B_UID).set({
      ...makeMemberPayload(MEMBER_B_UID, "BMAS-1002", "MEMBER", "ACTIVE"),
      name: "Bob",
      email: "bob@example.com",
    })
  );

  // Seed a private FDR account for Alice so we re-verify zero cross-member leakage
  await assertSucceeds(
    adminDb.collection("fdr_accounts").doc("FDR-PRIV-001").set({
      fdrAccountNumber: "FDR-PRIV-001",
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      memberCode: "BMAS-1001",
      memberName: "Alice",
      depositAmount: 50000,
      openingDate: "2026-11-01",
      maturityDate: "2027-11-01",
      durationMonths: 12,
      annualInterestRate: 12,
      profitCalculationMethod: "SIMPLE",
      expectedProfit: 6000,
      maturityAmount: 56000,
      paymentMethod: "CASH",
      notes: "গোপনীয় অ্যাকাউন্ট",
      status: "ACTIVE",
      closureRemarks: "",
      createdBy: ADMIN_UID,
      createdByName: "সুপার এডমিন",
      createdAt: pastDate(3000),
      updatedAt: pastDate(3000),
    })
  );
  await assertSucceeds(aliceDb.collection("fdr_accounts").doc("FDR-PRIV-001").get());
  await assertFails(bobDb.collection("fdr_accounts").doc("FDR-PRIV-001").get());

  const baseOffer = {
    offerCode: "FDRO-001",
    title: "বিশেষ বার্ষিক FDR অফার",
    description: "সদস্যদের জন্য আকর্ষণীয় ফিক্সড ডিপোজিট অফার।",
    minDepositAmount: 10000,
    maxDepositAmount: 200000,
    durationValue: 1,
    durationUnit: "YEARS",
    durationMonths: 12,
    profitRateType: "FIXED",
    profitRatePercent: 12,
    profitRateMin: 12,
    profitRateMax: 12,
    profitCalculationMethod: "SIMPLE",
    startDate: "2026-11-01",
    endDate: "2027-12-31",
    termsAndConditions: "সম্ভাব্য মুনাফা মেয়াদ শেষে প্রযোজ্য।",
    bannerUrl: "",
    bannerStoragePath: "",
    audienceType: "ALL",
    targetMemberIds: [],
    targetMemberUids: [],
    targetMemberCodes: [],
    targetMemberNames: [],
    targetGroupId: "",
    targetGroupName: "",
    publishedAudienceKeys: ["ALL"],
    published: true,
    status: "PUBLISHED",
    cancelReason: "",
    createdBy: ADMIN_UID,
    createdByName: "সুপার এডমিন",
    updatedBy: ADMIN_UID,
    updatedByName: "সুপার এডমিন",
    createdAt: pastDate(3000),
    updatedAt: pastDate(3000),
  };

  const aliceOnlyOffer = {
    ...baseOffer,
    offerCode: "FDRO-002",
    title: "শুধু Alice-এর FDR অফার",
    profitRateType: "RANGE",
    profitRatePercent: 11,
    profitRateMin: 11,
    profitRateMax: 14,
    audienceType: "SINGLE_MEMBER",
    targetMemberIds: [MEMBER_A_UID],
    targetMemberUids: [MEMBER_A_UID],
    targetMemberCodes: ["BMAS-1001"],
    targetMemberNames: ["Alice"],
    publishedAudienceKeys: [MEMBER_A_UID],
  };

  const groupBobOffer = {
    ...baseOffer,
    offerCode: "FDRO-003",
    title: "গ্রুপ B-এর FDR অফার",
    audienceType: "GROUP",
    targetMemberIds: [MEMBER_B_UID],
    targetMemberUids: [MEMBER_B_UID],
    targetMemberCodes: ["BMAS-1002"],
    targetMemberNames: ["Bob"],
    targetGroupId: "AREA-B",
    targetGroupName: "মিরপুর",
    publishedAudienceKeys: [MEMBER_B_UID],
  };

  const draftOffer = {
    ...baseOffer,
    offerCode: "FDRO-004",
    title: "অপ্রকাশিত খসড়া অফার",
    publishedAudienceKeys: [],
    published: false,
    status: "UNPUBLISHED",
  };

  // Members and unauthenticated users CANNOT write offers
  await assertFails(unauthDb.collection("fdr_offers").where("publishedAudienceKeys", "array-contains", "ALL").get());
  await assertFails(aliceDb.collection("fdr_offers").doc("FDRO-001").set(baseOffer));

  // Admin creates ALL, SINGLE_MEMBER, GROUP, and UNPUBLISHED offers
  await assertSucceeds(adminDb.collection("fdr_offers").doc("FDRO-001").set(baseOffer));
  await assertSucceeds(adminDb.collection("fdr_offers").doc("FDRO-002").set(aliceOnlyOffer));
  await assertSucceeds(adminDb.collection("fdr_offers").doc("FDRO-003").set(groupBobOffer));
  await assertSucceeds(adminDb.collection("fdr_offers").doc("FDRO-004").set(draftOffer));

  // Visibility isolation
  const aliceAllSnap = await assertSucceeds(
    aliceDb.collection("fdr_offers").where("publishedAudienceKeys", "array-contains", "ALL").get()
  );
  assert.equal(aliceAllSnap.size, 1);
  const aliceTargetedSnap = await assertSucceeds(
    aliceDb.collection("fdr_offers").where("publishedAudienceKeys", "array-contains", MEMBER_A_UID).get()
  );
  assert.equal(aliceTargetedSnap.size, 1);
  await assertSucceeds(aliceDb.collection("fdr_offers").doc("FDRO-002").get());
  await assertFails(aliceDb.collection("fdr_offers").doc("FDRO-003").get());
  await assertFails(aliceDb.collection("fdr_offers").doc("FDRO-004").get());
  await assertFails(bobDb.collection("fdr_offers").doc("FDRO-002").get());
  await assertSucceeds(bobDb.collection("fdr_offers").doc("FDRO-003").get());

  // Valid member interest submission on visible offer
  const validInterest = {
    interestCode: "FOI-001",
    offerId: "FDRO-002",
    offerCode: "FDRO-002",
    offerTitle: "শুধু Alice-এর FDR অফার",
    offerRateSummary: "11% – 14%",
    offerDurationMonths: 12,
    offerProfitMethod: "SIMPLE",
    memberId: MEMBER_A_UID,
    memberUserId: MEMBER_A_UID,
    memberCode: "BMAS-1001",
    memberName: "Alice",
    memberPhone: "01711111111",
    intendedDepositAmount: 50000,
    memberNote: "আমি আগামী সপ্তাহে জমা দিতে চাই।",
    status: "PENDING",
    adminNote: "",
    openedFdrAccountNumber: "",
    reviewedBy: "",
    reviewedByName: "",
    createdAt: pastDate(1000),
    updatedAt: pastDate(1000),
  };
  await assertSucceeds(aliceDb.collection("fdr_offer_interests").doc("FOI-001").set(validInterest));

  // Bob CANNOT submit interest for Alice's targeted offer or read Alice's interest
  await assertFails(
    bobDb.collection("fdr_offer_interests").doc("FOI-BOB-1").set({
      ...validInterest,
      interestCode: "FOI-BOB-1",
      memberId: MEMBER_B_UID,
      memberUserId: MEMBER_B_UID,
      memberCode: "BMAS-1002",
      memberName: "Bob",
    })
  );
  await assertFails(bobDb.collection("fdr_offer_interests").doc("FOI-001").get());

  // Out-of-bounds deposit or fake status rejected
  await assertFails(
    aliceDb.collection("fdr_offer_interests").doc("FOI-BAD-1").set({
      ...validInterest,
      interestCode: "FOI-BAD-1",
      intendedDepositAmount: 500, // below min 10,000
    })
  );
  await assertFails(
    aliceDb.collection("fdr_offer_interests").doc("FOI-BAD-2").set({
      ...validInterest,
      interestCode: "FOI-BAD-2",
      status: "CONVERTED",
    })
  );

  // Member CANNOT create fdr_accounts directly even after submitting interest
  await assertFails(
    aliceDb.collection("fdr_accounts").doc("FDR-FORGED-1").set({
      fdrAccountNumber: "FDR-FORGED-1",
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      memberCode: "BMAS-1001",
      memberName: "Alice",
      depositAmount: 50000,
      openingDate: "2026-11-20",
      maturityDate: "2027-11-20",
      durationMonths: 12,
      annualInterestRate: 12,
      profitCalculationMethod: "SIMPLE",
      expectedProfit: 6000,
      maturityAmount: 56000,
      paymentMethod: "CASH",
      notes: "",
      status: "ACTIVE",
      closureRemarks: "",
      createdBy: MEMBER_A_UID,
      createdByName: "Alice",
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Admin can send targeted FDR_OFFER deep-link notification and review/convert interest
  await assertSucceeds(
    adminDb.collection("notifications").doc("NOTI-FDRO-1").set({
      title: "নতুন FDR অফার প্রকাশিত হয়েছে",
      message: "শুধু Alice-এর FDR অফার",
      targetType: "MEMBER",
      targetUserId: MEMBER_A_UID,
      targetMemberName: "Alice",
      category: "FDR_OFFER",
      deepLinkType: "FDR_OFFER",
      deepLinkId: "FDRO-002",
      readByUids: [],
      createdBy: ADMIN_UID,
      createdByName: "সুপার এডমিন",
      createdAt: pastDate(900),
      updatedAt: pastDate(900),
    })
  );
  await assertSucceeds(
    adminDb.collection("fdr_offer_interests").doc("FOI-001").update({
      status: "CONVERTED",
      adminNote: "FDR অ্যাকাউন্ট খোলা হয়েছে",
      openedFdrAccountNumber: "FDR-PRIV-001",
      reviewedBy: ADMIN_UID,
      reviewedByName: "সুপার এডমিন",
      updatedAt: pastDate(400),
    })
  );
  await assertSucceeds(
    adminDb.collection("fdr_offers").doc("FDRO-004").delete()
  );
});

test("Two-Way Direct Chat & Admin Call/Message Settings: Strict Member Isolation & Rules", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();
  const bobDb = memberBContext().firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    adminDb.collection("society_settings").doc("general").set({
      societyNameBn: "বন্ধু মহল আস্থা সমিতি",
      societyNameEn: "Bondhu Mohol Astha Somiti",
      logoUri: "",
      contactPhone: "+8801711111111",
      contactEmail: "info@asthasomiti.org",
      address: "ঢাকা",
      currencyCode: "BDT",
      currencySymbol: "৳",
      defaultInterestRate: 5,
      monthlySavingsTarget: 1000,
      allowMemberLoanRequests: true,
      allowMemberWithdrawals: true,
      memberHomepageEnabled: true,
      mediaCommentsEnabled: true,
      memberCallEnabled: true,
      memberDirectChatEnabled: true,
      adminContactHoursNote: "সকাল ৯টা থেকে রাত ৯টা",
      updatedBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin can toggle call/message off and back on; Member cannot mutate settings
  await assertSucceeds(
    adminDb.collection("society_settings").doc("general").update({
      memberCallEnabled: false,
      memberDirectChatEnabled: true,
      updatedAt: pastDate(4000),
    })
  );
  await assertFails(
    aliceDb.collection("society_settings").doc("general").update({
      memberCallEnabled: true,
      updatedAt: pastDate(3500),
    })
  );

  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_A_UID).set(
      makeMemberPayload(MEMBER_A_UID, "BMAS-1001", "MEMBER", "ACTIVE")
    )
  );
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_B_UID).set(
      makeMemberPayload(MEMBER_B_UID, "BMAS-1002", "MEMBER", "ACTIVE")
    )
  );

  // Alice checks her thread before creation (non-existent resource == null succeeds for owner)
  await assertSucceeds(aliceDb.collection("direct_threads").doc(MEMBER_A_UID).get());
  // Bob CANNOT check/create Alice's thread
  await assertFails(
    bobDb.collection("direct_threads").doc(MEMBER_A_UID).set({
      threadCode: MEMBER_A_UID,
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      memberCode: "BMAS-1001",
      memberName: "Alice",
      lastMessageText: "Spoof",
      lastSenderRole: "MEMBER",
      lastSenderName: "Bob",
      lastMessageAtIso: "2026-12-07 10:00:00",
      unreadForAdmin: 1,
      unreadForMember: 0,
      totalMessages: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice creates her own thread and first direct message to Admin
  await assertSucceeds(
    aliceDb.collection("direct_threads").doc(MEMBER_A_UID).set({
      threadCode: MEMBER_A_UID,
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      memberCode: "BMAS-1001",
      memberName: "Alice",
      memberPhone: "+8801711000001",
      memberPhotoUrl: "",
      lastMessageText: "হ্যালো এডমিন, সঞ্চয় হিসাব নিয়ে প্রশ্ন আছে।",
      lastSenderRole: "MEMBER",
      lastSenderName: "Alice",
      lastMessageAtIso: "2026-12-07 10:05:00",
      unreadForAdmin: 1,
      unreadForMember: 0,
      adminLastReadAtIso: "",
      memberLastReadAtIso: "2026-12-07 10:05:00",
      totalMessages: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("direct_messages").doc("DCM-001").set({
      messageCode: "DCM-001",
      threadId: MEMBER_A_UID,
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      memberCode: "BMAS-1001",
      memberName: "Alice",
      senderUid: MEMBER_A_UID,
      senderRole: "MEMBER",
      senderName: "Alice",
      text: "হ্যালো এডমিন, সঞ্চয় হিসাব নিয়ে প্রশ্ন আছে।",
      sentDateTimeIso: "2026-12-07 10:05:00",
      readByAdmin: false,
      readByMember: true,
      readAtIso: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Member CANNOT spoof ADMIN role in direct_messages
  await assertFails(
    aliceDb.collection("direct_messages").doc("DCM-SPOOF").set({
      messageCode: "DCM-SPOOF",
      threadId: MEMBER_A_UID,
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      senderUid: MEMBER_A_UID,
      senderRole: "ADMIN",
      senderName: "Fake Admin",
      text: "Approved!",
      sentDateTimeIso: "2026-12-07 10:06:00",
      readByAdmin: true,
      readByMember: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob CANNOT read Alice's thread or messages (direct get or broad query)
  await assertFails(bobDb.collection("direct_threads").doc(MEMBER_A_UID).get());
  await assertFails(bobDb.collection("direct_messages").doc("DCM-001").get());
  await assertFails(
    bobDb.collection("direct_messages").where("threadId", "==", MEMBER_A_UID).get()
  );

  // Alice CAN query her own thread and messages cleanly
  await assertSucceeds(
    aliceDb.collection("direct_threads").where("memberUserId", "==", MEMBER_A_UID).get()
  );
  await assertSucceeds(
    aliceDb
      .collection("direct_messages")
      .where("threadId", "==", MEMBER_A_UID)
      .where("memberUserId", "==", MEMBER_A_UID)
      .get()
  );

  // Admin marks Alice's message as read and sends a reply
  await assertSucceeds(
    adminDb.collection("direct_messages").doc("DCM-001").update({
      readByAdmin: true,
      readAtIso: "2026-12-07 10:07:00",
    })
  );
  await assertSucceeds(
    adminDb.collection("direct_messages").doc("DCM-002").set({
      messageCode: "DCM-002",
      threadId: MEMBER_A_UID,
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      memberCode: "BMAS-1001",
      memberName: "Alice",
      senderUid: ADMIN_UID,
      senderRole: "ADMIN",
      senderName: "সুপার এডমিন",
      text: "হ্যাঁ Alice, বলুন কী সাহায্য করতে পারি?",
      sentDateTimeIso: "2026-12-07 10:08:00",
      readByAdmin: true,
      readByMember: false,
      readAtIso: "",
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    adminDb.collection("direct_threads").doc(MEMBER_A_UID).update({
      lastMessageText: "হ্যাঁ Alice, বলুন কী সাহায্য করতে পারি?",
      lastSenderRole: "ADMIN",
      lastSenderName: "সুপার এডমিন",
      lastMessageAtIso: "2026-12-07 10:08:00",
      unreadForAdmin: 0,
      unreadForMember: 1,
      adminLastReadAtIso: "2026-12-07 10:08:00",
      totalMessages: 2,
      updatedAt: pastDate(2000),
    })
  );

  // Alice can mark Admin reply as read, and update her thread unread counter to 0; cannot alter text!
  await assertFails(
    aliceDb.collection("direct_messages").doc("DCM-002").update({
      text: "Tampered text",
      readByMember: true,
    })
  );
  await assertSucceeds(
    aliceDb.collection("direct_messages").doc("DCM-002").update({
      readByMember: true,
      readAtIso: "2026-12-07 10:09:00",
    })
  );
  await assertSucceeds(
    aliceDb.collection("direct_threads").doc(MEMBER_A_UID).update({
      unreadForMember: 0,
      memberLastReadAtIso: "2026-12-07 10:09:00",
    })
  );
});

test("Online WebRTC Call Signaling & History: zero-trust Admin <-> Member isolation, candidate privacy, and disabled toggle enforcement", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();
  const bobDb = memberBContext().firestore();
  const ts = pastDate(3000);

  await assertSucceeds(
    adminDb.collection("society_settings").doc("general").set({
      societyNameBn: "বন্ধু মহল আস্থা সমিতি",
      societyNameEn: "Bondhu Mohol Astha Somiti",
      logoUri: "",
      contactPhone: "+8801700000000",
      contactEmail: "info@asthasomiti.org",
      address: "ঢাকা",
      currencyCode: "BDT",
      currencySymbol: "৳",
      defaultInterestRate: 5,
      monthlySavingsTarget: 1000,
      allowMemberLoanRequests: true,
      allowMemberWithdrawals: true,
      memberHomepageEnabled: true,
      mediaCommentsEnabled: true,
      onlineCallEnabled: true,
      memberCallEnabled: true,
      turnServerUrl: "",
      turnUsername: "",
      turnPassword: "",
      updatedBy: ADMIN_UID,
      createdAt: pastDate(4000),
      updatedAt: pastDate(4000),
    })
  );

  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_A_UID).set(
      makeMemberPayload(MEMBER_A_UID, "BMAS-1001", "MEMBER", "ACTIVE")
    )
  );
  await assertSucceeds(
    adminDb.collection("members").doc(MEMBER_B_UID).set(
      makeMemberPayload(MEMBER_B_UID, "BMAS-1002", "MEMBER", "ACTIVE")
    )
  );

  const callId = "CALL-261209-101";
  // Member A starts an online video call to Super Admin
  await assertSucceeds(
    aliceDb.collection("call_sessions").doc(callId).set({
      callCode: callId,
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      memberCode: "BMAS-1001",
      memberName: "Alice",
      callerUid: MEMBER_A_UID,
      callerRole: "MEMBER",
      callerName: "Alice",
      calleeUid: "",
      calleeRole: "SUPER_ADMIN",
      calleeName: "সুপার এডমিন",
      callType: "VIDEO",
      status: "RINGING",
      offerSdp: "v=0\r\no=- 123456 2 IN IP4 127.0.0.1\r\ns=-\r\nt=0 0\r\n",
      offerType: "OFFER",
      answerSdp: "",
      answerType: "",
      startedAtIso: "2026-12-09 10:00:00",
      connectedAtIso: "",
      endedAtIso: "",
      durationSeconds: 0,
      endReason: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Member A adds caller ICE candidate
  await assertSucceeds(
    aliceDb.collection("call_sessions").doc(callId).collection("caller_candidates").doc("CAND-1").set({
      callId,
      memberUserId: MEMBER_A_UID,
      senderUid: MEMBER_A_UID,
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:1 1 UDP 2122252543 192.168.1.2 50000 typ host",
      createdAt: ts,
    })
  );

  // Bob CANNOT read Alice's call session, list call_sessions unfiltered, or access caller_candidates
  await assertFails(bobDb.collection("call_sessions").doc(callId).get());
  await assertFails(bobDb.collection("call_sessions").get());
  await assertFails(bobDb.collection("call_sessions").doc(callId).collection("caller_candidates").get());
  await assertFails(
    bobDb.collection("call_sessions").doc(callId).collection("callee_candidates").doc("CAND-BOB").set({
      callId,
      memberUserId: MEMBER_A_UID,
      senderUid: MEMBER_B_UID,
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:spoof",
      createdAt: ts,
    })
  );

  // Alice cannot spoof memberUserId or start a call as ADMIN
  await assertFails(
    aliceDb.collection("call_sessions").doc("CALL-SPOOF").set({
      callCode: "CALL-SPOOF",
      memberId: MEMBER_B_UID,
      memberUserId: MEMBER_B_UID,
      memberCode: "BMAS-1002",
      memberName: "Bob",
      callerUid: MEMBER_A_UID,
      callerRole: "ADMIN",
      callerName: "Fake Admin",
      calleeUid: MEMBER_B_UID,
      calleeRole: "MEMBER",
      calleeName: "Bob",
      callType: "AUDIO",
      status: "RINGING",
      offerSdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      offerType: "OFFER",
      startedAtIso: "2026-12-09 10:01:00",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin answers Alice's call and adds callee ICE candidate
  await assertSucceeds(
    adminDb.collection("call_sessions").doc(callId).update({
      calleeUid: ADMIN_UID,
      status: "ACTIVE",
      answerSdp: "v=0\r\no=- 654321 2 IN IP4 127.0.0.1\r\ns=-\r\nt=0 0\r\n",
      answerType: "ANSWER",
      connectedAtIso: "2026-12-09 10:00:05",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("call_sessions").doc(callId).collection("callee_candidates").doc("CAND-A1").set({
      callId,
      memberUserId: MEMBER_A_UID,
      senderUid: ADMIN_UID,
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:2 1 UDP 2122252543 192.168.1.3 50001 typ host",
      createdAt: pastDate(1000),
    })
  );

  // Alice reads her own call history and Admin's callee_candidates
  await assertSucceeds(aliceDb.collection("call_sessions").where("memberUserId", "==", MEMBER_A_UID).get());
  await assertSucceeds(aliceDb.collection("call_sessions").doc(callId).collection("callee_candidates").get());

  // Alice ends call with duration update (cannot tamper callType or callerUid)
  await assertSucceeds(
    aliceDb.collection("call_sessions").doc(callId).update({
      status: "ENDED",
      endedAtIso: "2026-12-09 10:01:05",
      durationSeconds: 60,
      endReason: "HANGUP",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("call_sessions").doc(callId).update({
      callType: "AUDIO",
      updatedAt: pastDate(200),
    })
  );

  // When Admin disables onlineCallEnabled, Member cannot initiate a new call, while Admin still can
  await assertSucceeds(
    adminDb.collection("society_settings").doc("general").update({
      onlineCallEnabled: false,
      updatedBy: ADMIN_UID,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    aliceDb.collection("call_sessions").doc("CALL-DISABLED").set({
      callCode: "CALL-DISABLED",
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      memberCode: "BMAS-1001",
      memberName: "Alice",
      callerUid: MEMBER_A_UID,
      callerRole: "MEMBER",
      callerName: "Alice",
      calleeRole: "SUPER_ADMIN",
      callType: "AUDIO",
      status: "RINGING",
      offerSdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      offerType: "OFFER",
      startedAtIso: "2026-12-09 10:05:00",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    adminDb.collection("call_sessions").doc("CALL-ADMIN-1").set({
      callCode: "CALL-ADMIN-1",
      memberId: MEMBER_A_UID,
      memberUserId: MEMBER_A_UID,
      memberCode: "BMAS-1001",
      memberName: "Alice",
      callerUid: ADMIN_UID,
      callerRole: "ADMIN",
      callerName: "সুপার এডমিন",
      calleeUid: MEMBER_A_UID,
      calleeRole: "MEMBER",
      calleeName: "Alice",
      callType: "AUDIO",
      status: "RINGING",
      offerSdp: "v=0\r\no=- 999 2 IN IP4 127.0.0.1\r\n",
      offerType: "OFFER",
      startedAtIso: "2026-12-09 10:06:00",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Admin private notification config and alert logs are strictly Admin-only and invisible to Members", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = memberAContext().firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await seedSocietySettings(adminDb, true, true, ADMIN_UID);
  const ts = pastDate(3000);

  // Admin can update online & SMS toggles on society_settings/general
  await assertSucceeds(
    adminDb.collection("society_settings").doc("general").update({
      adminOnlineNotificationEnabled: true,
      adminSmsNotificationEnabled: false,
      memberAutoSmsEnabled: true,
      updatedBy: ADMIN_UID,
      updatedAt: pastDate(1000),
    })
  );

  // Admin can store protected Admin Notification Phone Number in admin_private_config/notifications
  await assertSucceeds(
    adminDb.collection("admin_private_config").doc("notifications").set({
      adminNotificationPhone: "01711223344",
      updatedBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(adminDb.collection("admin_private_config").doc("notifications").get());

  // Signed-in Members and unauthenticated users CANNOT read, list, create, update, or delete Admin's private phone config
  await assertFails(aliceDb.collection("admin_private_config").doc("notifications").get());
  await assertFails(aliceDb.collection("admin_private_config").get());
  await assertFails(unauthDb.collection("admin_private_config").doc("notifications").get());
  await assertFails(
    aliceDb.collection("admin_private_config").doc("notifications").set({
      adminNotificationPhone: "01800000000",
      updatedBy: MEMBER_A_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(adminDb.collection("admin_private_config").doc("notifications").delete());

  // Admin-only alert logs are unreadable and unwritable by Members
  await assertSucceeds(
    adminDb.collection("admin_alert_logs").doc("SAV-2026-100").set({
      alertId: "SAV-2026-100",
      transactionId: "SAV-2026-100",
      entityDocId: "SAV_doc_100",
      memberName: "করিম",
      memberCode: "BMAS-1001",
      transactionType: "SAVINGS_DEPOSIT",
      amount: 1500,
      dateTimeText: "2026-12-15 10:30",
      channel: "OFFLINE_SMS",
      status: "PENDING_SMS",
      smsAttempted: false,
      needsOnlineDispatch: true,
      errorMessage: "সিম নেটওয়ার্ক নেই",
      recipientPhoneMasked: "017****3344",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(aliceDb.collection("admin_alert_logs").doc("SAV-2026-100").get());
  await assertFails(aliceDb.collection("admin_alert_logs").get());
});






