"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { createNotificationService } = require("../src/notifications");
const { createPaymentService, computeMemberPayableBreakdown } = require("../src/payments");

function createMockDb(initialDocs = {}) {
  const store = new Map();
  for (const [path, data] of Object.entries(initialDocs)) {
    store.set(path, structuredClone(data));
  }

  function makeDocSnap(path) {
    const exists = store.has(path);
    const data = exists ? structuredClone(store.get(path)) : undefined;
    return {
      id: path.split("/").pop(),
      exists,
      data: () => (exists ? structuredClone(data) : undefined),
      get: (field) => (exists && data ? data[field] : undefined),
      ref: makeDocRef(path),
    };
  }

  function makeDocRef(path) {
    return {
      id: path.split("/").pop(),
      path,
      async get() {
        return makeDocSnap(path);
      },
      async set(val, opts) {
        if (opts && opts.merge && store.has(path)) {
          store.set(path, { ...store.get(path), ...structuredClone(val) });
        } else {
          store.set(path, structuredClone(val));
        }
      },
      async create(val) {
        if (store.has(path)) {
          const err = new Error("ALREADY_EXISTS");
          err.code = 6;
          throw err;
        }
        store.set(path, structuredClone(val));
      },
      async update(val) {
        const cur = store.get(path) || {};
        store.set(path, { ...cur, ...structuredClone(val) });
      },
      async delete() {
        store.delete(path);
      },
    };
  }

  function makeQuery(colPath, filters = []) {
    return {
      where(field, op, value) {
        return makeQuery(colPath, [...filters, { field, op, value }]);
      },
      limit(n) {
        return {
          async get() {
            const snap = await makeQuery(colPath, filters).get();
            return { docs: snap.docs.slice(0, n), empty: snap.docs.slice(0, n).length === 0 };
          },
        };
      },
      async get() {
        const prefix = `${colPath}/`;
        const docs = [];
        for (const [p] of store.entries()) {
          if (p.startsWith(prefix) && !p.slice(prefix.length).includes("/")) {
            const snap = makeDocSnap(p);
            const matches = filters.every((f) => f.op === "==" && snap.get(f.field) === f.value);
            if (matches) docs.push(snap);
          }
        }
        return { docs, empty: docs.length === 0 };
      },
    };
  }

  let autoCounter = 1;
  return {
    _store: store,
    collection(colPath) {
      return {
        doc(docId) {
          const finalId = docId || `auto_${autoCounter++}`;
          return makeDocRef(`${colPath}/${finalId}`);
        },
        where(field, op, value) {
          return makeQuery(colPath, [{ field, op, value }]);
        },
        limit(n) {
          return makeQuery(colPath).limit(n);
        },
        async get() {
          return makeQuery(colPath).get();
        },
      };
    },
    async runTransaction(fn) {
      const tx = {
        get: (ref) => ref.get(),
        set: (ref, val, opts) => ref.set(val, opts),
        update: (ref, val) => ref.update(val),
        delete: (ref) => ref.delete(),
      };
      return fn(tx);
    },
  };
}

test("notifications: honors Admin preference toggles and prevents duplicate dispatch via idempotency", async () => {
  const db = createMockDb({
    "society_settings/general": {
      adminNotificationPrefs: {
        loanApplication: true,
        mediaReply: false,
      },
    },
    "device_tokens/tok1": { token: "fcm_admin_1", userRole: "SUPER_ADMIN", active: true },
    "device_tokens/tok2": { token: "fcm_admin_2", userRole: "SUPER_ADMIN", active: true },
    "device_tokens/tok_dead": { token: "fcm_dead_tok", userRole: "SUPER_ADMIN", active: true },
  });

  const sentBatches = [];
  const messaging = {
    async sendEachForMulticast(msg) {
      sentBatches.push(msg);
      return {
        successCount: 2,
        failureCount: 1,
        responses: msg.tokens.map((t) =>
          t === "fcm_dead_tok"
            ? { success: false, error: { code: "messaging/registration-token-not-registered" } }
            : { success: true }
        ),
      };
    },
  };

  const svc = createNotificationService({
    db,
    messaging,
    serverTimestamp: () => "SERVER_TS",
    nowProvider: () => 1700000000000,
  });

  const res1 = await svc.handleLoanCreated("L-101", {
    status: "PENDING",
    memberName: "রহিম",
    principalAmount: 15000,
  });
  assert.equal(res1.pushSent, true);
  assert.equal(sentBatches.length, 1);
  assert.equal(sentBatches[0].data.targetType, "LOAN");
  assert.equal(db._store.get("device_tokens/tok_dead").active, false);

  const resDup = await svc.handleLoanCreated("L-101", {
    status: "PENDING",
    memberName: "রহিম",
    principalAmount: 15000,
  });
  assert.equal(resDup.skipped, true);
  assert.equal(sentBatches.length, 1);

  const resDisabled = await svc.handleMediaCommentCreated("C-202", {
    authorName: "করিম",
    parentCommentId: "C-100",
    mediaId: "M-55",
    text: "দারুণ!",
  });
  assert.equal(resDisabled.pushSent, false);
  assert.equal(sentBatches.length, 1);
});

test("payments: manual deposit -> pending verification -> admin approve credits atomically and blocks double credit", async () => {
  const db = createMockDb({
    "members/uid_m1": {
      userId: "uid_m1",
      memberCode: "BMAS-1001",
      name: "মোঃ করিম",
      phone: "01711112222",
      normalizedPhone: "01711112222",
      role: "MEMBER",
      status: "ACTIVE",
      totalSavings: 5000,
      scheduledSavingsDue: 2500,
    },
    "auth_credentials/uid_admin": { uid: "uid_admin", role: "SUPER_ADMIN" },
    "device_tokens/m_tok": { token: "fcm_member_1", userId: "uid_m1", userRole: "MEMBER", active: true },
    "device_tokens/a_tok": { token: "fcm_admin_1", userRole: "SUPER_ADMIN", active: true },
    "society_settings/general": { adminMobileBankingNumber: "01791052364" },
  });

  const pushes = [];
  const messaging = {
    async sendEachForMulticast(msg) {
      pushes.push(msg);
      return { successCount: msg.tokens.length, failureCount: 0, responses: [] };
    },
  };
  const auth = {
    async verifyIdToken(tok) {
      if (tok === "member_tok") return { uid: "uid_m1", role: "MEMBER" };
      if (tok === "admin_tok") return { uid: "uid_admin", role: "SUPER_ADMIN" };
      throw new Error("bad token");
    },
  };

  const notifSvc = createNotificationService({
    db,
    messaging,
    serverTimestamp: () => "TS",
    nowProvider: () => 1700000000000,
  });

  const paySvc = createPaymentService({
    db,
    auth,
    notificationService: notifSvc,
    serverTimestamp: () => "TS",
    nowProvider: () => 1700000000000,
    getEnv: () => ({}),
  });

  const initRes = await paySvc.initiatePayment("Bearer member_tok", {
    amount: 2500,
    provider: "BKASH",
    flowType: "MANUAL",
    senderAccount: "01711112222",
    transactionId: "BKX998877",
  });
  assert.equal(initRes.status, "PENDING_VERIFICATION");
  assert.equal(db._store.get("members/uid_m1").totalSavings, 5000);

  await assert.rejects(
    () =>
      paySvc.initiatePayment("Bearer member_tok", {
        amount: 2500,
        provider: "BKASH",
        flowType: "MANUAL",
        senderAccount: "01711112222",
        transactionId: "BKX998877",
      }),
    (err) => err.code === "duplicate_transaction_id"
  );

  const approveRes = await paySvc.adminReviewPayment("Bearer admin_tok", {
    paymentId: initRes.paymentId,
    action: "APPROVE",
    adminName: "ahad",
  });
  assert.equal(approveRes.status, "SUCCESS");
  assert.equal(approveRes.newSavingsTotal, 7500);
  assert.equal(db._store.get("members/uid_m1").totalSavings, 7500);
  assert.equal(db._store.get("members/uid_m1").scheduledSavingsDue, 0);
  assert.ok(db._store.get(`e_receipts/${approveRes.receiptNumber}`));

  const secondApprove = await paySvc.adminReviewPayment("Bearer admin_tok", {
    paymentId: initRes.paymentId,
    action: "APPROVE",
    adminName: "ahad",
  });
  assert.equal(secondApprove.alreadyCredited, true);
  assert.equal(db._store.get("members/uid_m1").totalSavings, 7500);

  const memberPush = pushes.find((p) => p.tokens.includes("fcm_member_1"));
  assert.ok(memberPush);
  assert.ok(memberPush.notification.body.includes("আপনার সঞ্চয় জমা সফল হয়েছে।"));
});

test("payments: failed/cancelled gateway verification NEVER credits savings", async () => {
  const db = createMockDb({
    "members/uid_m1": {
      userId: "uid_m1",
      memberCode: "BMAS-1001",
      name: "করিম",
      phone: "01711112222",
      role: "MEMBER",
      status: "ACTIVE",
      totalSavings: 3000,
      scheduledSavingsDue: 1000,
    },
    "society_settings/general": { adminMobileBankingNumber: "01791052364" },
  });
  const auth = {
    async verifyIdToken() {
      return { uid: "uid_m1", role: "MEMBER" };
    },
  };
  const fetchMock = async (url) => {
    if (url.includes("/token/grant")) {
      return { ok: true, json: async () => ({ id_token: "bkash_tok" }) };
    }
    if (url.includes("/create")) {
      return { ok: true, json: async () => ({ paymentID: "BK_SESS_1", bkashURL: "https://pay.bkash/1" }) };
    }
    return {
      ok: true,
      json: async () => ({ transactionStatus: "Cancelled", statusMessage: "User cancelled" }),
    };
  };

  const paySvc = createPaymentService({
    db,
    auth,
    notificationService: null,
    serverTimestamp: () => "TS",
    fetchImpl: fetchMock,
    getEnv: () => ({
      BKASH_BASE_URL: "https://bkash.test",
      BKASH_APP_KEY: "k",
      BKASH_APP_SECRET: "s",
      BKASH_USERNAME: "u",
      BKASH_PASSWORD: "p",
    }),
  });

  const initRes = await paySvc.initiatePayment("Bearer tok", {
    amount: 1000,
    provider: "BKASH",
    flowType: "AUTO",
    senderAccount: "01711112222",
  });
  assert.equal(initRes.mode, "GATEWAY");
  assert.equal(initRes.status, "INITIATED");

  const verRes = await paySvc.verifyPayment("Bearer tok", { paymentId: initRes.paymentId });
  assert.equal(verRes.ok, false);
  assert.equal(verRes.status, "CANCELLED");
  assert.equal(db._store.get("members/uid_m1").totalSavings, 3000);
  assert.equal(db._store.get("members/uid_m1").scheduledSavingsDue, 1000);
});

test("payable calculator: computes savings, prioritized loan installment, fine, and special override without counting totalSavings", () => {
  // Even with huge accumulated totalSavings, if dues/loans/fines are 0 -> totalPayable is 0
  const zeroRes = computeMemberPayableBreakdown({
    member: { totalSavings: 95000, scheduledSavingsDue: 0, pendingFineAmount: 0 },
    loans: [{ id: "L-DONE", status: "COMPLETED", monthlyInstallment: 2000, remainingBalance: 0 }],
  });
  assert.equal(zeroRes.totalPayable, 0);
  assert.equal(zeroRes.hasPayableDue, false);

  // Prioritizes OVERDUE over ACTIVE
  const combinedRes = computeMemberPayableBreakdown({
    member: {
      totalSavings: 50000,
      scheduledSavingsDue: 1000,
      pendingFineAmount: 150,
      fineReason: "বিলম্ব ফি",
    },
    loans: [
      { id: "L-ACT", loanCode: "LN-01", status: "ACTIVE", monthlyInstallment: 1200, remainingBalance: 6000 },
      { id: "L-OVR", loanCode: "LN-02", status: "OVERDUE", monthlyInstallment: 2200, remainingBalance: 1500 },
    ],
  });
  assert.equal(combinedRes.savingsDue, 1000);
  assert.equal(combinedRes.loanDue, 1500); // min(2200, 1500)
  assert.equal(combinedRes.fineDue, 150);
  assert.equal(combinedRes.totalPayable, 2650);
  assert.equal(combinedRes.targetLoanId, "L-OVR");

  // Special payable override allocates deterministically: fine -> loan -> savings
  const specialRes = computeMemberPayableBreakdown({
    member: {
      scheduledSavingsDue: 1000,
      pendingFineAmount: 200,
      specialPayableEnabled: true,
      specialPayableAmount: 1600,
    },
    loans: [
      { id: "L-1", loanCode: "LN-01", status: "ACTIVE", monthlyInstallment: 900, remainingBalance: 4500 },
    ],
  });
  assert.equal(specialRes.totalPayable, 1600);
  assert.equal(specialRes.fineDue, 200);
  assert.equal(specialRes.loanDue, 900);
  assert.equal(specialRes.savingsDue, 500);
});

test("payments: rejects zero payable and tampered client amount; settles split ledgers atomically and reverts cleanly on refund", async () => {
  const db = createMockDb({
    "members/uid_m2": {
      userId: "uid_m2",
      memberCode: "BMAS-2002",
      name: "রহিম উদ্দিন",
      phone: "01822223333",
      role: "MEMBER",
      status: "ACTIVE",
      totalSavings: 4000,
      totalLoanTaken: 10000,
      totalLoanRepaid: 8500,
      scheduledSavingsDue: 1000,
      pendingFineAmount: 200,
      fineReason: "মাসিক বিলম্ব জরিমানা",
    },
    "loans/LN-101": {
      loanCode: "LN-101",
      memberId: "uid_m2",
      memberUserId: "uid_m2",
      status: "ACTIVE",
      monthlyInstallment: 1800,
      totalPayable: 10000,
      paidAmount: 8500,
      remainingBalance: 1500,
      policyNumber: "POL-101",
    },
    "auth_credentials/uid_admin": { uid: "uid_admin", role: "SUPER_ADMIN" },
    "society_settings/general": { adminMobileBankingNumber: "01791052364" },
  });

  const auth = {
    async verifyIdToken(tok) {
      if (tok === "m2_tok") return { uid: "uid_m2", role: "MEMBER" };
      if (tok === "admin_tok") return { uid: "uid_admin", role: "SUPER_ADMIN" };
      throw new Error("bad tok");
    },
  };

  const paySvc = createPaymentService({
    db,
    auth,
    notificationService: null,
    serverTimestamp: () => "TS",
    nowProvider: () => 1700000005000,
    getEnv: () => ({}),
  });

  // 1. Check /payments/payable-summary: 1000 savings + min(1800, 1500)=1500 loan + 200 fine = 2700
  const summary = await paySvc.getPayableSummary("Bearer m2_tok");
  assert.equal(summary.totalPayable, 2700);
  assert.equal(summary.savingsDue, 1000);
  assert.equal(summary.loanDue, 1500);
  assert.equal(summary.fineDue, 200);
  assert.equal(summary.targetLoanId, "LN-101");

  // 2. Reject tampered client amount
  await assert.rejects(
    () =>
      paySvc.initiatePayment("Bearer m2_tok", {
        amount: 500,
        provider: "NAGAD",
        flowType: "MANUAL",
        senderAccount: "01822223333",
        transactionId: "NGD556677",
      }),
    (err) => err.code === "amount_mismatch"
  );

  // 3. Submit exact amount 2700 and approve
  const initRes = await paySvc.initiatePayment("Bearer m2_tok", {
    amount: 2700,
    provider: "NAGAD",
    flowType: "MANUAL",
    senderAccount: "01822223333",
    transactionId: "NGD556677",
  });
  assert.equal(initRes.status, "PENDING_VERIFICATION");

  const approveRes = await paySvc.adminReviewPayment("Bearer admin_tok", {
    paymentId: initRes.paymentId,
    action: "APPROVE",
    adminName: "Super Admin",
  });
  assert.equal(approveRes.status, "SUCCESS");
  assert.equal(approveRes.savingsAmount, 1000);
  assert.equal(approveRes.loanRepaymentAmount, 1500);
  assert.equal(approveRes.fineAmount, 200);

  const memberAfter = db._store.get("members/uid_m2");
  assert.equal(memberAfter.totalSavings, 5000);
  assert.equal(memberAfter.scheduledSavingsDue, 0);
  assert.equal(memberAfter.totalLoanRepaid, 10000);
  assert.equal(memberAfter.pendingFineAmount, 0);
  assert.equal(memberAfter.fineReason, "");

  const loanAfter = db._store.get("loans/LN-101");
  assert.equal(loanAfter.paidAmount, 10000);
  assert.equal(loanAfter.remainingBalance, 0);
  assert.equal(loanAfter.status, "COMPLETED");

  assert.ok(db._store.get(`savings_transactions/${approveRes.savingsTransactionId}`));
  assert.ok(db._store.get(`loan_repayments/${approveRes.loanRepaymentId}`));
  assert.ok(db._store.get(`fine_payments/${approveRes.fineTransactionId}`));
  const receipt = db._store.get(`e_receipts/${approveRes.receiptNumber}`);
  assert.equal(receipt.category, "COMBINED_ONLINE_PAYMENT");
  assert.equal(receipt.amount, 2700);

  // 4. Subsequent attempt with 0 payable due must be rejected
  await assert.rejects(
    () =>
      paySvc.initiatePayment("Bearer m2_tok", {
        provider: "NAGAD",
        flowType: "MANUAL",
        senderAccount: "01822223333",
        transactionId: "NGD000000",
      }),
    (err) => err.code === "no_payable_due"
  );

  // 5. Refund reverts savings, loan repayment, and fine cleanly
  const refRes = await paySvc.adminReviewPayment("Bearer admin_tok", {
    paymentId: initRes.paymentId,
    action: "MARK_REFUNDED",
    reason: "Test refund",
    adminName: "Super Admin",
  });
  assert.equal(refRes.status, "REFUNDED");
  const memberRefunded = db._store.get("members/uid_m2");
  assert.equal(memberRefunded.totalSavings, 4000);
  assert.equal(memberRefunded.totalLoanRepaid, 8500);
  assert.equal(memberRefunded.pendingFineAmount, 200);
  const loanRefunded = db._store.get("loans/LN-101");
  assert.equal(loanRefunded.remainingBalance, 1500);
  assert.equal(loanRefunded.status, "ACTIVE");
});

test("payments: verified primary Google Super Admin is authorized and revoked legacy admin is rejected", async () => {
  const db = createMockDb({
    "members/uid_m3": {
      userId: "uid_m3",
      memberCode: "BMAS-3003",
      name: "করিম মিয়া",
      phone: "01733334444",
      role: "MEMBER",
      status: "ACTIVE",
      totalSavings: 1500,
      scheduledSavingsDue: 500,
    },
    "society_settings/general": { adminMobileBankingNumber: "01791052364" },
  });

  const auth = {
    async verifyIdToken(tok) {
      if (tok === "m3_tok") return { uid: "uid_m3", email: "karim@gmail.com", email_verified: true };
      if (tok === "google_admin_tok") return { uid: "google_admin_uid", email: "ahadsiren@gmail.com", email_verified: true };
      if (tok === "unverified_admin_tok") return { uid: "spoof_uid", email: "ahadsiren@gmail.com", email_verified: false };
      if (tok === "revoked_admin_tok") return { uid: "legacy_uid", email: "myuttm3.0@gmail.com", email_verified: true, role: "SUPER_ADMIN" };
      throw new Error("bad tok");
    },
  };

  const paySvc = createPaymentService({
    db,
    auth,
    notificationService: null,
    serverTimestamp: () => "TS",
    nowProvider: () => 1700000009000,
    getEnv: () => ({}),
  });

  const initRes = await paySvc.initiatePayment("Bearer m3_tok", {
    amount: 500,
    provider: "ROCKET",
    flowType: "MANUAL",
    senderAccount: "01733334444",
    transactionId: "RKT889900",
  });
  assert.equal(initRes.status, "PENDING_VERIFICATION");

  await assert.rejects(
    () =>
      paySvc.adminReviewPayment("Bearer unverified_admin_tok", {
        paymentId: initRes.paymentId,
        action: "APPROVE",
      }),
    (err) => err.status === 403
  );

  await assert.rejects(
    () =>
      paySvc.adminReviewPayment("Bearer revoked_admin_tok", {
        paymentId: initRes.paymentId,
        action: "APPROVE",
      }),
    (err) => err.status === 403
  );

  const okRes = await paySvc.adminReviewPayment("Bearer google_admin_tok", {
    paymentId: initRes.paymentId,
    action: "APPROVE",
    adminName: "Super Admin Google",
  });
  assert.equal(okRes.status, "SUCCESS");
  assert.equal(db._store.get("members/uid_m3").totalSavings, 2000);
});

test("direct chat notifications: member message notifies admin with DIRECT_CHAT deep link and admin reply pushes member", async () => {
  const db = createMockDb({
    "society_settings/general": {
      adminNotificationPrefs: { directMessage: true },
    },
    "device_tokens/tok_admin": {
      userId: "uid_admin",
      userRole: "SUPER_ADMIN",
      token: "fcm_admin_1",
      active: true,
    },
    "device_tokens/tok_member": {
      userId: "uid_m1",
      userRole: "MEMBER",
      token: "fcm_member_1",
      active: true,
    },
  });
  const pushes = [];
  const messaging = {
    async sendEachForMulticast(payload) {
      pushes.push(payload);
      return { successCount: payload.tokens.length, failureCount: 0, responses: [] };
    },
  };
  const svc = createNotificationService({
    db,
    messaging,
    serverTimestamp: () => "TS",
    nowProvider: () => 1700000010000,
  });

  const adminNotifRes = await svc.handleDirectMessageCreated("msg_m1", {
    threadId: "MEM-1",
    memberId: "MEM-1",
    memberUserId: "uid_m1",
    memberName: "করিম",
    senderRole: "MEMBER",
    senderName: "করিম",
    text: "আসসালামু আলাইকুম, আমার কিস্তি সম্পর্কে জানতে চাই।",
  });
  assert.equal(adminNotifRes.saved, true);
  assert.equal(adminNotifRes.pushSent, true);
  const storedNotif = db._store.get("admin_notifications/direct_msg_admin_msg_m1");
  assert.ok(storedNotif);
  assert.equal(storedNotif.targetType, "DIRECT_CHAT");
  assert.equal(storedNotif.targetId, "MEM-1");

  const memberPushRes = await svc.handleDirectMessageCreated("msg_a1", {
    threadId: "MEM-1",
    memberId: "MEM-1",
    memberUserId: "uid_m1",
    memberName: "করিম",
    senderRole: "ADMIN",
    senderName: "সুপার এডমিন",
    text: "ওয়ালাইকুমুস সালাম, আপনার কিস্তি হালনাগাদ আছে।",
  });
  assert.equal(memberPushRes.pushSent, true);
  const mPush = pushes.find((p) => p.tokens.includes("fcm_member_1"));
  assert.ok(mPush);
  assert.equal(mPush.data.targetType, "DIRECT_CHAT");
  assert.equal(mPush.data.targetId, "MEM-1");
});

test("online call notifications: incoming call pushes high-priority call channel and missed call records admin + member alerts", async () => {
  const db = createMockDb({
    "society_settings/general": {
      adminNotificationPrefs: { missedCall: true },
    },
    "device_tokens/tok_admin": {
      userId: "uid_admin",
      userRole: "SUPER_ADMIN",
      fcmToken: "fcm_admin_real_field",
      active: true,
    },
    "device_tokens/tok_member": {
      userId: "uid_m1",
      userRole: "MEMBER",
      fcmToken: "fcm_member_real_field",
      active: true,
    },
  });
  const pushes = [];
  const messaging = {
    async sendEachForMulticast(payload) {
      pushes.push(payload);
      return { successCount: payload.tokens.length, failureCount: 0, responses: [] };
    },
  };
  const svc = createNotificationService({
    db,
    messaging,
    serverTimestamp: () => "TS",
    nowProvider: () => 1700000020000,
  });

  // 1. Member initiates video call to Super Admin -> high-priority INCOMING_CALL push
  const incomingAdmin = await svc.handleCallSessionCreated("CALL-101", {
    callCode: "CALL-101",
    memberId: "MEM-1",
    memberUserId: "uid_m1",
    memberCode: "BMAS-1001",
    callerRole: "MEMBER",
    callerName: "করিম",
    calleeRole: "SUPER_ADMIN",
    callType: "VIDEO",
    status: "RINGING",
  });
  assert.equal(incomingAdmin.pushSent, true);
  const adminCallPush = pushes.find((p) => p.tokens.includes("fcm_admin_real_field"));
  assert.ok(adminCallPush);
  assert.equal(adminCallPush.data.targetType, "INCOMING_CALL");
  assert.equal(adminCallPush.data.targetId, "CALL-101");
  assert.equal(adminCallPush.android.notification.channelId, "somiti_calls_channel");

  // 2. Call transitions RINGING -> MISSED -> Admin notification + push
  const missedAdmin = await svc.handleCallSessionUpdated(
    "CALL-101",
    { status: "RINGING" },
    {
      callCode: "CALL-101",
      memberId: "MEM-1",
      memberUserId: "uid_m1",
      memberCode: "BMAS-1001",
      callerName: "করিম",
      calleeRole: "SUPER_ADMIN",
      callType: "VIDEO",
      status: "MISSED",
    }
  );
  assert.equal(missedAdmin.saved, true);
  assert.equal(missedAdmin.pushSent, true);
  const storedAdminMissed = db._store.get("admin_notifications/missed_call_admin_CALL-101");
  assert.ok(storedAdminMissed);
  assert.equal(storedAdminMissed.category, "MISSED_CALL");
  assert.equal(storedAdminMissed.targetType, "CALL_HISTORY");

  // 3. Admin calls Member and Member misses -> Member user_notifications inbox + FCM push
  const missedMember = await svc.handleCallSessionUpdated(
    "CALL-102",
    { status: "RINGING" },
    {
      callCode: "CALL-102",
      memberId: "MEM-1",
      memberUserId: "uid_m1",
      memberCode: "BMAS-1001",
      memberName: "করিম",
      callerUid: "uid_admin",
      callerName: "সুপার এডমিন",
      calleeRole: "MEMBER",
      callType: "AUDIO",
      status: "MISSED",
    }
  );
  assert.equal(missedMember.pushSent, true);
  const storedMemberMissed = db._store.get("user_notifications/MISSED-CALL-CALL-102");
  assert.ok(storedMemberMissed);
  assert.equal(storedMemberMissed.recipientUserId, "uid_m1");
});

test("notifications: savings DEPOSIT, WITHDRAWAL, and ACTIVE/PENDING loans send required metadata and block duplicates", async () => {
  const db = createMockDb({
    "society_settings/general": {
      adminOnlineNotificationEnabled: true,
      adminNotificationPrefs: {
        savingsDeposit: true,
        savingsWithdrawal: true,
        loanApplication: true,
      },
    },
    "device_tokens/tok_admin": {
      userId: "uid_admin",
      userRole: "SUPER_ADMIN",
      fcmToken: "fcm_admin_real",
      active: true,
    },
    "device_tokens/tok_dead": {
      userId: "uid_admin",
      userRole: "SUPER_ADMIN",
      fcmToken: "fcm_admin_dead",
      active: true,
    },
  });

  const pushes = [];
  const messaging = {
    async sendEachForMulticast(payload) {
      pushes.push(payload);
      return {
        successCount: 1,
        failureCount: 1,
        responses: payload.tokens.map((t) =>
          t === "fcm_admin_dead"
            ? { success: false, error: { code: "messaging/registration-token-not-registered" } }
            : { success: true }
        ),
      };
    },
  };

  const svc = createNotificationService({
    db,
    messaging,
    serverTimestamp: () => "TS",
    nowProvider: () => 1700000030000,
  });

  const depRes = await svc.handleSavingsTransactionCreated("SAV_DOC_1", {
    memberName: "মোঃ করিম",
    memberCode: "BMAS-1001",
    type: "DEPOSIT",
    amount: 2500,
    transactionCode: "SAV-2026-001",
    depositDate: "2026-12-15",
  });
  assert.equal(depRes.saved, true);
  assert.equal(depRes.pushSent, true);
  assert.equal(db._store.get("device_tokens/tok_dead").active, false);

  const depPush = pushes[0];
  assert.ok(depPush.notification.body.includes("মোঃ করিম"));
  assert.ok(depPush.notification.body.includes("BMAS-1001"));
  assert.ok(depPush.notification.body.includes("সঞ্চয় জমা"));
  assert.ok(depPush.notification.body.includes("2,500"));
  assert.ok(depPush.notification.body.includes("SAV-2026-001"));
  assert.ok(depPush.notification.body.includes("2026-12-15"));
  assert.equal(depPush.data.transactionId, "SAV-2026-001");
  assert.equal(depPush.data.memberCode, "BMAS-1001");

  // Duplicate savings doc must be blocked
  const depDup = await svc.handleSavingsTransactionCreated("SAV_DOC_1", {
    memberName: "মোঃ করিম",
    memberCode: "BMAS-1001",
    type: "DEPOSIT",
    amount: 2500,
    transactionCode: "SAV-2026-001",
  });
  assert.equal(depDup.skipped, true);
  assert.equal(pushes.length, 1);

  // Withdrawal notification
  const wdrRes = await svc.handleSavingsTransactionCreated("SAV_DOC_2", {
    memberName: "রহিম উদ্দিন",
    memberCode: "BMAS-1002",
    type: "WITHDRAWAL",
    amount: 1200,
    transactionCode: "WDR-2026-002",
    depositDate: "2026-12-15",
  });
  assert.equal(wdrRes.pushSent, true);
  assert.ok(pushes[1].notification.body.includes("উত্তোলন"));
  assert.ok(pushes[1].notification.body.includes("WDR-2026-002"));

  // Admin-created ACTIVE loan must also notify (not skipped!)
  const loanRes = await svc.handleLoanCreated("LN_DOC_1", {
    status: "ACTIVE",
    memberName: "সালমা আক্তার",
    memberCode: "BMAS-1003",
    principalAmount: 25000,
    loanCode: "LN-2026-003",
    disbursementDate: "2026-12-15",
  });
  assert.equal(loanRes.pushSent, true);
  assert.ok(pushes[2].notification.body.includes("সালমা আক্তার"));
  assert.ok(pushes[2].notification.body.includes("BMAS-1003"));
  assert.ok(pushes[2].notification.body.includes("ঋণ"));
  assert.ok(pushes[2].notification.body.includes("LN-2026-003"));

  // When adminOnlineNotificationEnabled is false, no FCM push is sent
  await db.collection("society_settings").doc("general").update({
    adminOnlineNotificationEnabled: false,
  });
  const disabledRes = await svc.handleSavingsTransactionCreated("SAV_DOC_3", {
    memberName: "কামাল",
    memberCode: "BMAS-1004",
    type: "DEPOSIT",
    amount: 500,
    transactionCode: "SAV-2026-004",
  });
  assert.equal(disabledRes.saved, true);
  assert.equal(disabledRes.pushSent, false);
  assert.equal(disabledRes.reason, "online_disabled");
  assert.equal(pushes.length, 3);
});

test("notifications: suppresses duplicate online FCM push when offline SMS already sent for the same transaction", async () => {
  const db = createMockDb({
    "society_settings/general": {
      adminOnlineNotificationEnabled: true,
      adminNotificationPrefs: {
        savingsDeposit: true,
        loanApplication: true,
      },
    },
    "device_tokens/tok_admin": {
      userId: "uid_admin",
      userRole: "SUPER_ADMIN",
      fcmToken: "fcm_admin_real",
      active: true,
    },
    "admin_alert_logs/SAV-OFF-001": {
      alertId: "SAV-OFF-001",
      transactionId: "SAV-OFF-001",
      entityDocId: "SAV_OFFLINE_DOC_1",
      status: "SENT_SMS",
    },
    "admin_alert_logs/LN-OFF-002": {
      alertId: "LN-OFF-002",
      transactionId: "LN-OFF-002",
      entityDocId: "LN_OFFLINE_DOC_2",
      status: "DELIVERED_SMS",
    },
  });

  const pushes = [];
  const messaging = {
    async sendEachForMulticast(payload) {
      pushes.push(payload);
      return { successCount: payload.tokens.length, failureCount: 0, responses: [] };
    },
  };

  const svc = createNotificationService({
    db,
    messaging,
    serverTimestamp: () => "TS",
    nowProvider: () => 1700000040000,
  });

  const savRes = await svc.handleSavingsTransactionCreated("SAV_OFFLINE_DOC_1", {
    memberName: "করিম",
    memberCode: "BMAS-1001",
    type: "DEPOSIT",
    amount: 1500,
    transactionCode: "SAV-OFF-001",
    depositDate: "2026-12-15",
  });
  assert.equal(savRes.saved, true);
  assert.equal(savRes.pushSent, false);
  assert.equal(savRes.reason, "already_sent_via_offline_sms");

  const loanRes = await svc.handleLoanCreated("LN_OFFLINE_DOC_2", {
    status: "ACTIVE",
    memberName: "রহিম",
    memberCode: "BMAS-1002",
    principalAmount: 10000,
    loanCode: "LN-OFF-002",
    disbursementDate: "2026-12-15",
  });
  assert.equal(loanRes.saved, true);
  assert.equal(loanRes.pushSent, false);
  assert.equal(loanRes.reason, "already_sent_via_offline_sms");
  assert.equal(pushes.length, 0);
});



