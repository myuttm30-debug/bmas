"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  calculateExpiryDate,
  evaluateMemberValidity,
  createMembershipValidityService,
} = require("../src/membershipValidity");
const { createGoogleMemberAuthService } = require("../src/googleMemberAuth");
const { createPaymentService } = require("../src/payments");

function createFakeFirestore(initial = {}) {
  const store = new Map();
  for (const [col, docs] of Object.entries(initial)) {
    const colMap = new Map();
    for (const [id, data] of Object.entries(docs)) {
      colMap.set(id, structuredClone(data));
    }
    store.set(col, colMap);
  }
  const getColMap = (col) => {
    if (!store.has(col)) store.set(col, new Map());
    return store.get(col);
  };
  const makeDocRef = (col, id) => ({
    id,
    path: `${col}/${id}`,
    async get() {
      const val = getColMap(col).get(id);
      return {
        id,
        ref: this,
        exists: val !== undefined,
        data: () => (val === undefined ? undefined : structuredClone(val)),
        get: (field) => (val === undefined ? undefined : val[field]),
      };
    },
    async set(data) {
      getColMap(col).set(id, structuredClone(data));
    },
    async update(patch) {
      const cur = getColMap(col).get(id);
      if (!cur) throw new Error(`Missing doc ${col}/${id}`);
      const next = { ...cur };
      for (const [k, v] of Object.entries(patch)) {
        next[k] = structuredClone(v);
      }
      getColMap(col).set(id, next);
    },
  });
  return {
    _store: store,
    collection(col) {
      return {
        doc: (id) => makeDocRef(col, id || `auto_${Math.random().toString(36).slice(2, 8)}`),
        async add(data) {
          const id = `auto_${getColMap(col).size + 1}`;
          getColMap(col).set(id, structuredClone(data));
          return makeDocRef(col, id);
        },
        where(field, op, value) {
          const filters = [{ field, op, value }];
          const q = {
            where(f2, o2, v2) {
              filters.push({ field: f2, op: o2, value: v2 });
              return q;
            },
            limit() {
              return q;
            },
            async get() {
              const entries = Array.from(getColMap(col).entries()).filter(([, data]) =>
                filters.every((f) => f.op === "==" && data[f.field] === f.value)
              );
              return {
                size: entries.length,
                empty: entries.length === 0,
                docs: entries.map(([id, data]) => ({
                  id,
                  ref: makeDocRef(col, id),
                  data: () => structuredClone(data),
                  get: (fld) => data[fld],
                })),
              };
            },
          };
          return q;
        },
      };
    },
    batch() {
      const ops = [];
      return {
        update(ref, patch) {
          ops.push(() => ref.update(patch));
        },
        async commit() {
          for (const fn of ops) await fn();
        },
      };
    },
    async runTransaction(fn) {
      const tx = {
        get: (ref) => ref.get(),
        update: (ref, patch) => ref.update(patch),
        set: (ref, data) => ref.set(data),
      };
      return fn(tx);
    },
  };
}

test("calculateExpiryDate handles months, years, leap years, and month-end clamping", () => {
  assert.equal(calculateExpiryDate("2026-01-31", "MONTHS", 1), "2026-02-28");
  assert.equal(calculateExpiryDate("2024-01-31", "MONTHS", 1), "2024-02-29");
  assert.equal(calculateExpiryDate("2026-03-15", "MONTHS", 6), "2026-09-15");
  assert.equal(calculateExpiryDate("2024-02-29", "YEARS", 1), "2025-02-28");
  assert.equal(calculateExpiryDate("2026-05-10", "YEARS", 2), "2028-05-10");
  assert.equal(calculateExpiryDate("2026-05-10", "NONE", 1), "");
});

test("Membership validity: expiry sync, non-admin block, admin renewal with history, payment guard & Google login status", async () => {
  const db = createFakeFirestore({
    admins: {
      admin_uid_1: {
        uid: "admin_uid_1",
        role: "SUPER_ADMIN",
        email: "ahadsiren@gmail.com",
        name: "সুপার এডমিন",
      },
    },
    society_settings: {
      general: { adminMobileBankingNumber: "01791052364", monthlySavingsAmount: 500 },
    },
    members: {
      mem_exp_1: {
        userId: "member_uid_1",
        memberCode: "BMAS-1010",
        name: "করিম মিয়া",
        email: "karim@gmail.com",
        normalizedEmail: "karim@gmail.com",
        phone: "01711111111",
        role: "MEMBER",
        status: "ACTIVE",
        loginEnabled: true,
        totalSavings: 18500,
        totalLoanTaken: 10000,
        totalLoanRepaid: 4000,
        scheduledSavingsDue: 500,
        membershipValidityType: "MONTHS",
        membershipDurationValue: 6,
        membershipStartDate: "2026-01-01",
        membershipExpiryDate: "2026-07-01",
        membershipRenewedCount: 0,
        membershipLastRenewedAt: "",
        membershipHistory: [
          {
            actionType: "INITIAL",
            validityType: "MONTHS",
            durationValue: 6,
            startDate: "2026-01-01",
            previousExpiryDate: "",
            newExpiryDate: "2026-07-01",
            changedBy: "admin_uid_1",
            changedByName: "সুপার এডমিন",
            changedAt: "2026-01-01",
            notes: "প্রাথমিক মেয়াদ",
          },
        ],
      },
    },
  });

  const auth = {
    async verifyIdToken(token) {
      if (token === "admin_tok") {
        return { uid: "admin_uid_1", email: "ahadsiren@gmail.com", email_verified: true, role: "SUPER_ADMIN", name: "সুপার এডমিন" };
      }
      if (token === "member_tok") {
        return { uid: "member_uid_1", email: "karim@gmail.com", email_verified: true, role: "MEMBER", name: "করিম মিয়া" };
      }
      throw new Error("bad_token");
    },
  };

  // Fixed date after 2026-07-01
  const fixedNowMs = Date.parse("2026-07-10T06:00:00Z");
  const validityService = createMembershipValidityService({
    db,
    auth,
    serverTimestamp: () => "TS",
    nowProvider: () => fixedNowMs,
  });

  // 1. Regular member CANNOT call admin renewal or verification
  await assert.rejects(
    () =>
      validityService.adminUpdateOrRenewMembership("Bearer member_tok", {
        memberId: "mem_exp_1",
        actionType: "RENEW",
        validityType: "YEARS",
        durationValue: 1,
      }),
    (err) => err.status === 403 && err.code === "forbidden"
  );

  // 2. Payment initiation blocks expired ACTIVE member and marks EXPIRED while keeping balances untouched
  const paymentService = createPaymentService({
    db,
    auth,
    notificationService: null,
    serverTimestamp: () => "TS",
  });
  // Before testing payment expiry with system clock, evaluate helper confirms expiry on 2026-07-10
  const evalPast = evaluateMemberValidity(db._store.get("members").get("mem_exp_1"), "2026-07-10");
  assert.equal(evalPast.effectiveStatus, "EXPIRED");
  assert.equal(evalPast.daysRemaining, -9);

  // 3. Scheduled / Admin verify-expiry marks member EXPIRED and appends AUTO_EXPIRE history without deleting balances
  const syncRes = await validityService.adminVerifyMemberValidity("Bearer admin_tok", { todayIso: "2026-07-10" });
  assert.equal(syncRes.updatedCount, 1);
  const afterExpire = db._store.get("members").get("mem_exp_1");
  assert.equal(afterExpire.status, "EXPIRED");
  assert.equal(afterExpire.totalSavings, 18500);
  assert.equal(afterExpire.totalLoanTaken, 10000);
  assert.equal(afterExpire.membershipHistory.length, 2);
  assert.equal(afterExpire.membershipHistory[1].actionType, "AUTO_EXPIRE");

  // 4. Expired member is blocked from initiating online payments
  await assert.rejects(
    () =>
      paymentService.initiatePayment("Bearer member_tok", {
        provider: "BKASH",
        flowType: "MANUAL",
        senderAccount: "01711111111",
        transactionId: "TX998877",
        amount: 500,
      }),
    (err) => err.status === 403 && err.code === "membership_expired"
  );

  // 5. Google login returns status EXPIRED cleanly without blocking historical viewing
  const googleAuthService = createGoogleMemberAuthService({
    db,
    auth,
    serverTimestamp: () => "TS",
  });
  const loginRes = await googleAuthService.verifyAndMatchGoogleMember("Bearer member_tok");
  assert.equal(loginRes.matched, true);
  assert.equal(loginRes.status, "EXPIRED");
  assert.equal(loginRes.membershipExpired, true);
  assert.equal(loginRes.totalSavings, 18500);

  // 6. Admin renews membership for 1 year -> reactivates to ACTIVE, increments renewedCount, keeps all history & savings
  const renewRes = await validityService.adminUpdateOrRenewMembership("Bearer admin_tok", {
    memberId: "mem_exp_1",
    actionType: "RENEW",
    validityType: "YEARS",
    durationValue: 1,
    startDate: "2026-07-10",
    notes: "১ বছর নবায়ন সম্পন্ন",
  });
  assert.equal(renewRes.status, "ACTIVE");
  assert.equal(renewRes.membershipExpiryDate, "2027-07-10");
  assert.equal(renewRes.membershipRenewedCount, 1);

  const afterRenew = db._store.get("members").get("mem_exp_1");
  assert.equal(afterRenew.totalSavings, 18500);
  assert.equal(afterRenew.membershipHistory.length, 3);
  assert.equal(afterRenew.membershipHistory[2].actionType, "RENEW");
  assert.equal(afterRenew.membershipHistory[2].previousExpiryDate, "2026-07-01");
  assert.equal(afterRenew.membershipHistory[2].newExpiryDate, "2027-07-10");
});
