"use strict";

const { test } = require("node:test");
const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const { createAuthService, HttpError } = require("../src/authCore");

function createFakeHasher() {
  return {
    async hash(plain, rounds) {
      assert.equal(rounds, 12);
      const salt = crypto.randomBytes(8).toString("hex");
      const derived = crypto.scryptSync(plain, salt, 32).toString("hex");
      return `bcrypt$12$${salt}$${derived}`;
    },
    async compare(plain, stored) {
      if (!stored || !stored.startsWith("bcrypt$12$")) return false;
      const parts = stored.split("$");
      if (parts.length !== 4) return false;
      const [, , salt, hex] = parts;
      const derived = crypto.scryptSync(plain, salt, 32).toString("hex");
      return crypto.timingSafeEqual(Buffer.from(hex, "hex"), Buffer.from(derived, "hex"));
    },
  };
}

function createInMemoryEnv(initialDocs = {}) {
  const store = new Map();
  for (const [col, docs] of Object.entries(initialDocs)) {
    const map = new Map();
    for (const [id, data] of Object.entries(docs)) {
      map.set(id, { ...data });
    }
    store.set(col, map);
  }
  const getCol = (name) => {
    if (!store.has(name)) store.set(name, new Map());
    return store.get(name);
  };

  let uidSeq = 1;
  const authUsers = new Map();
  const revokedUids = new Set();

  const makeDocRef = (colName, docId) => ({
    id: docId,
    path: `${colName}/${docId}`,
    async get() {
      const data = getCol(colName).get(docId);
      return {
        id: docId,
        exists: Boolean(data),
        data: () => (data ? { ...data } : undefined),
        get: (field) => (data ? data[field] : undefined),
      };
    },
    async set(payload, opts) {
      const col = getCol(colName);
      if (opts && opts.merge && col.has(docId)) {
        col.set(docId, { ...col.get(docId), ...payload });
      } else {
        col.set(docId, { ...payload });
      }
    },
    async update(payload) {
      const col = getCol(colName);
      if (!col.has(docId)) throw new Error(`Missing doc ${colName}/${docId}`);
      col.set(docId, { ...col.get(docId), ...payload });
    },
    async delete() {
      getCol(colName).delete(docId);
    },
  });

  const db = {
    collection(colName) {
      return {
        doc(id) {
          const docId = id || `auto_${uidSeq++}`;
          return makeDocRef(colName, docId);
        },
        limit(n) {
          return {
            async get() {
              const entries = Array.from(getCol(colName).entries()).slice(0, n);
              return {
                empty: entries.length === 0,
                docs: entries.map(([id, d]) => ({
                  id,
                  exists: true,
                  data: () => ({ ...d }),
                  get: (f) => d[f],
                })),
              };
            },
          };
        },
        where(field, op, val) {
          return {
            limit(n) {
              return {
                async get() {
                  const entries = Array.from(getCol(colName).entries())
                    .filter(([, d]) => op === "==" && d[field] === val)
                    .slice(0, n);
                  return {
                    empty: entries.length === 0,
                    docs: entries.map(([id, d]) => ({
                      id,
                      exists: true,
                      data: () => ({ ...d }),
                      get: (f) => d[f],
                    })),
                  };
                },
              };
            },
          };
        },
      };
    },
    async runTransaction(fn) {
      const tx = {
        get: (ref) => ref.get(),
        set: (ref, payload, opts) => ref.set(payload, opts),
        update: (ref, payload) => ref.update(payload),
        delete: (ref) => ref.delete(),
      };
      return fn(tx);
    },
  };

  const auth = {
    async createUser({ uid, displayName }) {
      const resolvedUid = uid || `uid_${uidSeq++}`;
      const rec = { uid: resolvedUid, displayName, claims: {} };
      authUsers.set(resolvedUid, rec);
      return rec;
    },
    async getUser(uid) {
      if (!authUsers.has(uid)) throw new Error("User not found");
      return authUsers.get(uid);
    },
    async deleteUser(uid) {
      authUsers.delete(uid);
    },
    async setCustomUserClaims(uid, claims) {
      const rec = authUsers.get(uid) || { uid, claims: {} };
      rec.claims = { ...claims };
      authUsers.set(uid, rec);
    },
    async createCustomToken(uid, claims) {
      return `customToken:${uid}:${JSON.stringify(claims)}`;
    },
    async verifyIdToken(token) {
      if (!token.startsWith("idToken:")) throw new Error("Invalid token");
      const uid = token.slice("idToken:".length);
      const rec = authUsers.get(uid);
      if (!rec) throw new Error("Unknown uid");
      return { uid, ...(rec.claims || {}) };
    },
    async revokeRefreshTokens(uid) {
      revokedUids.add(uid);
    },
  };

  let nowMs = 1_750_000_000_000;
  let bootstrapUsername = "ahad";
  let bootstrapSecret = "TestInitPass99";
  const service = createAuthService({
    db,
    auth,
    hasher: createFakeHasher(),
    serverTimestamp: () => new Date(nowMs),
    getBootstrapAdminUsername: () => bootstrapUsername,
    getBootstrapAdminPassword: () => bootstrapSecret,
    nowProvider: () => nowMs,
  });

  return {
    store,
    authUsers,
    revokedUids,
    service,
    setNow: (ms) => { nowMs = ms; },
    setBootstrapUsername: (u) => { bootstrapUsername = u; },
    setSecret: (s) => { bootstrapSecret = s; },
  };
}

test("Super Admin bootstrap preserves existing UID & balances, enforces ADMIN role toggle, allows immediate Admin access, and never stores plaintext", async () => {
  const existingAdminUid = "existing_super_uid_77";
  const env = createInMemoryEnv({
    admins: {
      [existingAdminUid]: {
        uid: existingAdminUid,
        name: "আহাদ",
        grantedBy: existingAdminUid,
      },
    },
    members: {
      [existingAdminUid]: {
        userId: existingAdminUid,
        memberCode: "BMAS-ADMIN",
        name: "আহাদ",
        role: "SUPER_ADMIN",
        status: "ACTIVE",
        totalSavings: 25000,
        totalLoanTaken: 0,
        totalLoanRepaid: 0,
      },
    },
  });

  // Admin cannot log in using Customer toggle
  await assert.rejects(
    () => env.service.login({
      username: "ahad",
      password: "TestInitPass99",
      loginRole: "CUSTOMER",
      clientIp: "10.0.0.1",
    }),
    (err) => err instanceof HttpError && err.status === 403 && err.code === "role_mismatch"
  );

  // Admin logs in cleanly using ADMIN toggle & normalized lowercase username
  const loginRes = await env.service.login({
    username: " Ahad ",
    password: "TestInitPass99",
    loginRole: "ADMIN",
    clientIp: "10.0.0.1",
  });

  assert.equal(loginRes.uid, existingAdminUid);
  assert.equal(loginRes.role, "SUPER_ADMIN");
  assert.equal(loginRes.username, "ahad");
  assert.equal(loginRes.mustChangePassword, false);

  const savedMember = env.store.get("members").get(existingAdminUid);
  assert.equal(savedMember.totalSavings, 25000);
  assert.equal(savedMember.role, "SUPER_ADMIN");
  assert.equal(savedMember.username, "ahad");

  const cred = env.store.get("auth_credentials").get(existingAdminUid);
  assert.ok(cred.passwordHash.startsWith("bcrypt$12$"));
  assert.equal(JSON.stringify(cred).includes("TestInitPass99"), false);
  assert.equal(JSON.stringify(savedMember).includes("TestInitPass99"), false);

  // Admin can immediately manage members (with member mustChangePassword = true)
  const createdMem = await env.service.createMember(`idToken:${existingAdminUid}`, {
    fullName: "করিম",
    username: "karim_01",
    initialPassword: "Pass1234",
  });
  assert.equal(createdMem.username, "karim_01");
  assert.equal(createdMem.mustChangePassword, true);

  // Admin can also change own password voluntarily
  const cpRes = await env.service.changeOwnPassword(`idToken:${existingAdminUid}`, {
    currentPassword: "TestInitPass99",
    newPassword: "StrongPassword123",
  });
  assert.equal(cpRes.mustChangePassword, false);

  const login2 = await env.service.login({
    username: "ahad",
    password: "StrongPassword123",
    loginRole: "ADMIN",
    clientIp: "10.0.0.1",
  });
  assert.equal(login2.mustChangePassword, false);
});

test("Missing ADMIN_BOOTSTRAP_USERNAME or PASSWORD fails honestly without fallback", async () => {
  const env = createInMemoryEnv();
  env.setSecret("");
  await assert.rejects(
    () => env.service.login({
      username: "ahad",
      password: "0852963",
      loginRole: "ADMIN",
      clientIp: "10.0.0.2",
    }),
    (err) => err instanceof HttpError && err.status === 503 && err.code === "admin_bootstrap_unconfigured"
  );
});

test("Login rate limiting blocks brute force attempts after 5 failures", async () => {
  const env = createInMemoryEnv();
  await env.service.bootstrapSuperAdminIfMissing();

  for (let i = 0; i < 5; i++) {
    await assert.rejects(
      () => env.service.login({
        username: "ahad",
        password: "WrongPassword",
        loginRole: "ADMIN",
        clientIp: "1.2.3.4",
      }),
      (err) => err instanceof HttpError && err.status === 401 && err.code === "invalid_credentials"
    );
  }

  await assert.rejects(
    () => env.service.login({
      username: "ahad",
      password: "TestInitPass99",
      loginRole: "ADMIN",
      clientIp: "1.2.3.4",
    }),
    (err) => err instanceof HttpError && err.status === 429 && err.code === "rate_limited"
  );
});

test("Customer registration by username, duplicate username block, pending enforcement, Admin approval, username change, password reset, access toggle & delete", async () => {
  const env = createInMemoryEnv();
  const adminBoot = await env.service.bootstrapSuperAdminIfMissing();
  const adminUid = adminBoot.uid;

  // 1. Customer registers with Full Name, Username, Address, Password + Confirm Password
  const regRes = await env.service.registerCustomer({
    fullName: "জামাল হোসেন",
    username: "Jamal.Hossain",
    address: "মিরপুর, ঢাকা",
    password: "jamal786",
    confirmPassword: "jamal786",
    clientIp: "5.5.5.5",
  });
  assert.equal(regRes.status, "PENDING");
  assert.equal(regRes.username, "jamal.hossain");
  const appId = regRes.applicationCode;

  // Duplicate username registration (case-insensitive) is strictly rejected
  await assert.rejects(
    () => env.service.registerCustomer({
      fullName: "অন্য ব্যক্তি",
      username: "jamal.hossain",
      address: "বনানী, ঢাকা",
      password: "other999",
      confirmPassword: "other999",
      clientIp: "5.5.5.6",
    }),
    (err) => err instanceof HttpError && err.status === 409 && err.code === "username_taken"
  );

  // Pending customer cannot log in yet
  await assert.rejects(
    () => env.service.login({
      username: "jamal.hossain",
      password: "jamal786",
      loginRole: "CUSTOMER",
      clientIp: "5.5.5.5",
    }),
    (err) => err instanceof HttpError && err.status === 403 && err.code === "account_pending"
  );

  // 2. Super Admin approves application -> Customer becomes ACTIVE
  const approved = await env.service.approveApplication(`idToken:${adminUid}`, {
    applicationId: appId,
    memberCode: "BMAS-205",
  });
  assert.equal(approved.username, "jamal.hossain");
  assert.equal(approved.memberCode, "BMAS-205");
  assert.equal(approved.mustChangePassword, false);

  // Approved Customer CANNOT log in as ADMIN
  await assert.rejects(
    () => env.service.login({
      username: "jamal.hossain",
      password: "jamal786",
      loginRole: "ADMIN",
      clientIp: "5.5.5.5",
    }),
    (err) => err instanceof HttpError && err.status === 403 && err.code === "role_mismatch"
  );

  // Approved Customer logs in as CUSTOMER cleanly
  const custLogin = await env.service.login({
    username: "jamal.hossain",
    password: "jamal786",
    loginRole: "CUSTOMER",
    clientIp: "5.5.5.5",
  });
  assert.equal(custLogin.role, "MEMBER");
  assert.equal(custLogin.loginRole, "CUSTOMER");
  assert.equal(custLogin.mustChangePassword, false);

  // Customer cannot call Admin endpoints
  await assert.rejects(
    () => env.service.createMember(`idToken:${custLogin.uid}`, {
      fullName: "হ্যাক",
      username: "hacker_user",
      initialPassword: "Pass9999",
    }),
    (err) => err instanceof HttpError && err.status === 403
  );

  // 2b. Super Admin updates member username -> enforces uniqueness & frees old username
  await assert.rejects(
    () => env.service.updateMemberUsername(`idToken:${adminUid}`, {
      memberUid: custLogin.uid,
      newUsername: "ahad",
    }),
    (err) => err instanceof HttpError && err.status === 409 && err.code === "username_taken"
  );

  const uUpdateRes = await env.service.updateMemberUsername(`idToken:${adminUid}`, {
    memberUid: custLogin.uid,
    newUsername: "jamal_updated",
  });
  assert.equal(uUpdateRes.username, "jamal_updated");
  assert.equal(env.store.get("auth_usernames").has("jamal.hossain"), false);
  assert.equal(env.store.get("auth_usernames").has("jamal_updated"), true);

  // Login works with updated username
  const loginUpdated = await env.service.login({
    username: "jamal_updated",
    password: "jamal786",
    loginRole: "CUSTOMER",
    clientIp: "5.5.5.5",
  });
  assert.equal(loginUpdated.username, "jamal_updated");

  // 3. Forgot password request by username -> Admin verifies & sets temporary reset password
  const resetReq = await env.service.submitPasswordResetRequest({
    username: "jamal_updated",
    fullName: "জামাল হোসেন",
    identityNote: "সদস্য কোড BMAS-205",
    clientIp: "5.5.5.5",
  });
  assert.equal(resetReq.status, "PENDING");
  assert.equal(env.store.get("password_reset_requests").get(resetReq.requestCode).username, "jamal_updated");

  await env.service.resetMemberPassword(`idToken:${adminUid}`, {
    memberUid: custLogin.uid,
    newInitialPassword: "TempReset77",
    resetRequestId: resetReq.requestCode,
  });
  assert.equal(env.store.get("password_reset_requests").get(resetReq.requestCode).status, "COMPLETED");

  // Old password no longer works
  await assert.rejects(
    () => env.service.login({
      username: "jamal_updated",
      password: "jamal786",
      loginRole: "CUSTOMER",
      clientIp: "5.5.5.7",
    }),
    (err) => err instanceof HttpError && err.status === 401
  );

  // New temporary password logs in and flags mustChangePassword = true
  const afterReset = await env.service.login({
    username: "jamal_updated",
    password: "TempReset77",
    loginRole: "CUSTOMER",
    clientIp: "5.5.5.7",
  });
  assert.equal(afterReset.mustChangePassword, true);

  // Customer sets new strong password
  await env.service.changeOwnPassword(`idToken:${custLogin.uid}`, {
    currentPassword: "TempReset77",
    newPassword: "JamalStrong88",
  });

  // 4. Super Admin disables customer login access / suspends -> blocked cleanly
  await env.service.setMemberLoginAccess(`idToken:${adminUid}`, {
    memberUid: custLogin.uid,
    loginEnabled: false,
  });
  await assert.rejects(
    () => env.service.login({
      username: "jamal_updated",
      password: "JamalStrong88",
      loginRole: "CUSTOMER",
      clientIp: "5.5.5.8",
    }),
    (err) => err instanceof HttpError && err.status === 403 && err.code === "login_disabled"
  );

  // 5. Rejected customer application blocks login
  const reg2 = await env.service.registerCustomer({
    fullName: "রহিম",
    username: "rahim_user",
    address: "উত্তরা, ঢাকা",
    password: "rahim123",
    confirmPassword: "rahim123",
    clientIp: "5.5.5.9",
  });
  await env.service.rejectApplication(`idToken:${adminUid}`, {
    applicationId: reg2.applicationCode,
    reason: "ঠিকানা অসম্পূর্ণ",
  });
  await assert.rejects(
    () => env.service.login({
      username: "rahim_user",
      password: "rahim123",
      loginRole: "CUSTOMER",
      clientIp: "5.5.5.9",
    }),
    (err) => err instanceof HttpError && err.status === 403 && err.code === "account_rejected"
  );

  // 6. Deleting member auth frees the username
  await env.service.deleteMemberAuth(`idToken:${adminUid}`, {
    memberUid: custLogin.uid,
  });
  assert.equal(env.store.get("auth_usernames").has("jamal_updated"), false);
});
