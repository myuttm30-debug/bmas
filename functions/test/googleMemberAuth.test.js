"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { createGoogleMemberAuthService } = require("../src/googleMemberAuth");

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
      async update(val) {
        const cur = store.get(path) || {};
        store.set(path, { ...cur, ...structuredClone(val) });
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
            const sliced = snap.docs.slice(0, n);
            return { docs: sliced, empty: sliced.length === 0 };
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

  return {
    _store: store,
    collection(colPath) {
      return {
        doc(docId) {
          return makeDocRef(`${colPath}/${docId}`);
        },
        where(field, op, value) {
          return makeQuery(colPath, [{ field, op, value }]);
        },
      };
    },
  };
}

test("Verified Google email matches pre-saved member, preserves balances, and triggers backfill", async () => {
  const db = createMockDb({
    "members/MEM-100": {
      userId: "",
      memberCode: "BMS0001",
      name: "শিরিন বেগম",
      email: "minity2026@gmail.com",
      normalizedEmail: "minity2026@gmail.com",
      role: "MEMBER",
      status: "ACTIVE",
      loginEnabled: true,
      preCreated: true,
      accountLinked: false,
      totalSavings: 16500,
    },
  });

  const backfilled = [];
  const service = createGoogleMemberAuthService({
    db,
    auth: {
      async verifyIdToken() {
        return { uid: "uid_shirin", email: "Minity2026@gmail.com", email_verified: true };
      },
      async getUser() {
        return { customClaims: {} };
      },
      async setCustomUserClaims() {},
    },
    serverTimestamp: () => "TS",
    backfillMemberUserId: async (memberId, uid) => {
      backfilled.push({ memberId, uid });
      return 1;
    },
  });

  const res = await service.verifyAndMatchGoogleMember("Bearer token123");
  assert.equal(res.matched, true);
  assert.equal(res.role, "MEMBER");
  assert.equal(res.memberCode, "BMS0001");
  assert.equal(res.totalSavings, 16500);
  assert.deepEqual(backfilled, [{ memberId: "MEM-100", uid: "uid_shirin" }]);
  assert.equal(db._store.get("members/MEM-100").userId, "uid_shirin");
  assert.equal(db._store.get("members/MEM-100").accountLinked, true);
});

test("Unregistered Gmail is rejected with MEMBER_NOT_FOUND and creates zero new members", async () => {
  const db = createMockDb({
    "members/MEM-100": {
      userId: "",
      memberCode: "BMS0001",
      normalizedEmail: "minity2026@gmail.com",
      role: "MEMBER",
    },
  });

  const service = createGoogleMemberAuthService({
    db,
    auth: {
      async verifyIdToken() {
        return { uid: "uid_stranger", email: "stranger@gmail.com", email_verified: true };
      },
    },
    serverTimestamp: () => "TS",
  });

  await assert.rejects(
    () => service.verifyAndMatchGoogleMember("Bearer token123"),
    (err) => err.status === 404 && err.code === "member_not_found"
  );
  assert.equal(db._store.size, 1);
});

test("Unverified Gmail is rejected with 403", async () => {
  const db = createMockDb({});
  const service = createGoogleMemberAuthService({
    db,
    auth: {
      async verifyIdToken() {
        return { uid: "uid_unverified", email: "minity2026@gmail.com", email_verified: false };
      },
    },
    serverTimestamp: () => "TS",
  });

  await assert.rejects(
    () => service.verifyAndMatchGoogleMember("Bearer token123"),
    (err) => err.status === 403 && err.code === "email_not_verified"
  );
});

test("Super Admin verified Gmail resolves to SUPER_ADMIN role", async () => {
  const db = createMockDb({});
  const service = createGoogleMemberAuthService({
    db,
    auth: {
      async verifyIdToken() {
        return { uid: "uid_admin", email: "ahadsiren@gmail.com", email_verified: true };
      },
    },
    serverTimestamp: () => "TS",
  });

  const res = await service.verifyAndMatchGoogleMember("Bearer admin_token");
  assert.equal(res.role, "SUPER_ADMIN");
  assert.equal(res.matched, true);
});

test("Admin changing member Gmail away from previous UID revokes stale UID on next login", async () => {
  const db = createMockDb({
    "members/MEM-100": {
      userId: "uid_old",
      memberCode: "BMS0001",
      email: "newuser@gmail.com",
      normalizedEmail: "newuser@gmail.com",
      role: "MEMBER",
      status: "ACTIVE",
      loginEnabled: true,
    },
  });

  const service = createGoogleMemberAuthService({
    db,
    auth: {
      async verifyIdToken() {
        return { uid: "uid_old", email: "olduser@gmail.com", email_verified: true };
      },
    },
    serverTimestamp: () => "TS",
  });

  await assert.rejects(
    () => service.verifyAndMatchGoogleMember("Bearer old_token"),
    (err) => err.status === 404 && err.code === "member_not_found"
  );
  assert.equal(db._store.get("members/MEM-100").userId, "");
  assert.equal(db._store.get("members/MEM-100").accountLinked, false);
});

test("Legacy member without normalizedEmail field matches via email fallback and normalizes doc", async () => {
  const db = createMockDb({
    "members/MEM-LEGACY": {
      userId: "",
      memberCode: "BMAS-0077",
      name: "করিম মিয়া",
      email: "legacy.karim@gmail.com",
      role: "MEMBER",
      status: "ACTIVE",
      totalSavings: 45000,
    },
  });

  const service = createGoogleMemberAuthService({
    db,
    auth: {
      async verifyIdToken() {
        return { uid: "uid_karim", email: "Legacy.Karim@gmail.com", email_verified: true };
      },
    },
    serverTimestamp: () => "TS",
  });

  const res = await service.verifyAndMatchGoogleMember("Bearer legacy_token");
  assert.equal(res.matched, true);
  assert.equal(res.memberCode, "BMAS-0077");
  assert.equal(res.totalSavings, 45000);
  assert.equal(db._store.get("members/MEM-LEGACY").userId, "uid_karim");
  assert.equal(db._store.get("members/MEM-LEGACY").normalizedEmail, "legacy.karim@gmail.com");
});

test("Duplicate Gmail across multiple members returns 409 duplicate_member_email", async () => {
  const db = createMockDb({
    "members/MEM-1": {
      userId: "",
      memberCode: "BMAS-001",
      email: "dup@gmail.com",
      normalizedEmail: "dup@gmail.com",
      role: "MEMBER",
    },
    "members/MEM-2": {
      userId: "",
      memberCode: "BMAS-002",
      email: "dup@gmail.com",
      role: "MEMBER",
    },
  });

  const service = createGoogleMemberAuthService({
    db,
    auth: {
      async verifyIdToken() {
        return { uid: "uid_dup", email: "dup@gmail.com", email_verified: true };
      },
    },
    serverTimestamp: () => "TS",
  });

  await assert.rejects(
    () => service.verifyAndMatchGoogleMember("Bearer dup_token"),
    (err) => err.status === 409 && err.code === "duplicate_member_email"
  );
});

test("Member already linked to a different Google UID rejects with 409 already_linked_other_account", async () => {
  const db = createMockDb({
    "members/MEM-LOCKED": {
      userId: "uid_first_owner",
      memberCode: "BMAS-0099",
      email: "locked@gmail.com",
      normalizedEmail: "locked@gmail.com",
      role: "MEMBER",
      accountLinked: true,
    },
  });

  const service = createGoogleMemberAuthService({
    db,
    auth: {
      async verifyIdToken() {
        return { uid: "uid_second_account", email: "locked@gmail.com", email_verified: true };
      },
    },
    serverTimestamp: () => "TS",
  });

  await assert.rejects(
    () => service.verifyAndMatchGoogleMember("Bearer second_token"),
    (err) => err.status === 409 && err.code === "already_linked_other_account"
  );
});

test("Google provider sign-in token matches member even when email_verified flag is false in token payload", async () => {
  const db = createMockDb({
    "members/MEM-GP": {
      userId: "",
      memberCode: "BMAS-0123",
      name: "করিম উদ্দিন",
      email: "karim.provider@gmail.com",
      normalizedEmail: "karim.provider@gmail.com",
      role: "MEMBER",
      status: "ACTIVE",
      loginEnabled: true,
      totalSavings: 12000,
    },
  });

  const service = createGoogleMemberAuthService({
    db,
    auth: {
      async verifyIdToken() {
        return {
          uid: "uid_karim_provider",
          email: "Karim.Provider@gmail.com",
          email_verified: false,
          firebase: { sign_in_provider: "google.com" },
        };
      },
      async getUser() {
        return { customClaims: {} };
      },
      async setCustomUserClaims() {},
    },
    serverTimestamp: () => "TS",
  });

  const res = await service.verifyAndMatchGoogleMember("Bearer gp_token");
  assert.equal(res.matched, true);
  assert.equal(res.memberCode, "BMAS-0123");
  assert.equal(db._store.get("members/MEM-GP").userId, "uid_karim_provider");
});


