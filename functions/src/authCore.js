"use strict";

const {
  normalizeUsername,
  validateUsername,
  normalizeBangladeshPhone,
  validateLoginRole,
  validateCustomerPassword,
  validateInitialPassword,
  validateStrongPassword,
  sanitizeSafeText,
  isValidSafeText,
} = require("./validation");

const DEFAULT_DATABASE_ID = "ai-studio-android-a60f0000-0df8-45aa-bb5f-eca3e7809b72";
const BCRYPT_ROUNDS = 12;
const MAX_LOGIN_ATTEMPTS = 5;
const RATE_LIMIT_WINDOW_MS = 15 * 60 * 1000;
const DUMMY_BCRYPT_HASH = "$2a$12$R9h/cIPz0gi.URNNX3kh2OPST9/PgBkqquzi.Ss7KIUgO2t0jWMUW";

class HttpError extends Error {
  constructor(status, message, code = "error") {
    super(message);
    this.status = status;
    this.code = code;
  }
}

function todayIsoDate(now = new Date()) {
  return now.toISOString().slice(0, 10);
}

function generateMemberCode(seedNumber = Date.now()) {
  const suffix = String(Math.abs(Number(seedNumber)) % 9000 + 1000);
  return `BMAS-${suffix}`;
}

function generateApplicationCode(now = new Date()) {
  const ymd = now.toISOString().slice(0, 10).replace(/-/g, "");
  const rand = Math.floor(1000 + Math.random() * 9000);
  return `APP-${ymd}-${rand}`;
}

function generateResetRequestCode(now = new Date()) {
  const ymd = now.toISOString().slice(0, 10).replace(/-/g, "");
  const rand = Math.floor(1000 + Math.random() * 9000);
  return `PWR-${ymd}-${rand}`;
}

function createAuthService({
  db,
  auth,
  hasher,
  serverTimestamp,
  getBootstrapAdminUsername = () => process.env.ADMIN_BOOTSTRAP_USERNAME || "",
  getBootstrapAdminPassword = () => process.env.ADMIN_BOOTSTRAP_PASSWORD || "",
  getBootstrapAdminName = () => process.env.ADMIN_BOOTSTRAP_NAME || "",
  nowProvider = () => Date.now(),
}) {
  const credentialsCol = () => db.collection("auth_credentials");
  const phonesCol = () => db.collection("auth_phones");
  const usernamesCol = () => db.collection("auth_usernames");
  const rateLimitsCol = () => db.collection("auth_rate_limits");
  const passwordResetRequestsCol = () => db.collection("password_reset_requests");
  const membersCol = () => db.collection("members");
  const adminsCol = () => db.collection("admins");
  const applicationsCol = () => db.collection("member_applications");
  const activityLogsCol = () => db.collection("activity_logs");

  async function writeActivityLog(action, entityType, entityId, details, actorId, actorName, actorRole) {
    try {
      await activityLogsCol().doc().set({
        action: String(action).slice(0, 100),
        entityType: String(entityType).slice(0, 50),
        entityId: String(entityId).slice(0, 128),
        details: String(details).slice(0, 500),
        actorId: String(actorId).slice(0, 128),
        actorName: String(actorName || "সিস্টেম").slice(0, 100),
        actorRole: actorRole === "SUPER_ADMIN" ? "SUPER_ADMIN" : "MEMBER",
        createdAt: serverTimestamp(),
      });
    } catch (_) {
      // Audit log write failure must never crash primary auth path
    }
  }

  /**
   * Provisions the sole Super Admin with Username + Password from Secrets/ENV
   * without storing plaintext passwords or hardcoding credentials in source code.
   * Preserves any existing Super Admin UID and all financial balances/ledgers.
   */
  async function bootstrapSuperAdminIfMissing() {
    const rawAdminUsername = String(getBootstrapAdminUsername() || "").trim();
    const uCheck = validateUsername(rawAdminUsername);
    const bootstrapUsername = uCheck.ok ? uCheck.value : "";
    const bootstrapPassword = String(getBootstrapAdminPassword() || "").trim();
    const bootstrapName = sanitizeSafeText(getBootstrapAdminName() || "", 100);

    if (bootstrapUsername) {
      const existingUsernameSnap = await usernamesCol().doc(bootstrapUsername).get();
      if (existingUsernameSnap.exists) {
        const existingUid = existingUsernameSnap.get("uid");
        if (existingUid) {
          const credSnap = await credentialsCol().doc(existingUid).get();
          if (credSnap.exists && credSnap.get("role") === "SUPER_ADMIN") {
            return { bootstrapped: false, uid: existingUid, username: bootstrapUsername };
          }
        }
      }
    }

    if (!bootstrapUsername || !bootstrapPassword) {
      throw new HttpError(
        503,
        "সুপার এডমিন অ্যাকাউন্ট এখনও প্রোভিশন করা হয়নি। Firebase Secret Manager-এ ADMIN_BOOTSTRAP_USERNAME এবং ADMIN_BOOTSTRAP_PASSWORD সেট করুন।",
        "admin_bootstrap_unconfigured"
      );
    }

    let adminUid = "";
    let existingAdminName = bootstrapName || "সুপার এডমিন";
    const existingAdminsSnap = await adminsCol().limit(5).get();
    if (!existingAdminsSnap.empty) {
      const preferred = existingAdminsSnap.docs[0];
      adminUid = preferred.id;
      existingAdminName = bootstrapName || preferred.get("name") || existingAdminName;
    }

    if (!adminUid) {
      const superMembersSnap = await membersCol().where("role", "==", "SUPER_ADMIN").limit(1).get();
      if (!superMembersSnap.empty) {
        const doc = superMembersSnap.docs[0];
        adminUid = doc.get("userId") || doc.id;
        existingAdminName = bootstrapName || doc.get("name") || existingAdminName;
      }
    }

    if (!adminUid) {
      const userRecord = await auth.createUser({
        displayName: existingAdminName,
      });
      adminUid = userRecord.uid;
    } else {
      try {
        await auth.getUser(adminUid);
      } catch (_) {
        await auth.createUser({
          uid: adminUid,
          displayName: existingAdminName,
        });
      }
    }

    const passwordHash = await hasher.hash(bootstrapPassword, BCRYPT_ROUNDS);
    const nowTs = serverTimestamp();
    const usernameRef = usernamesCol().doc(bootstrapUsername);

    await db.runTransaction(async (tx) => {
      const uSnap = await tx.get(usernameRef);
      if (uSnap.exists && uSnap.get("uid") && uSnap.get("uid") !== adminUid) {
        throw new HttpError(
          409,
          "সুপার এডমিনের নির্ধারিত ইউজারনেমটি ইতোমধ্যে অন্য অ্যাকাউন্টে ব্যবহৃত হয়েছে।",
          "username_conflict"
        );
      }
      const adminRef = adminsCol().doc(adminUid);
      const memberRef = membersCol().doc(adminUid);
      const credRef = credentialsCol().doc(adminUid);

      const adminDocSnap = await tx.get(adminRef);
      const memberDocSnap = await tx.get(memberRef);
      const existingCredSnap = await tx.get(credRef);
      const oldUsername = existingCredSnap.exists ? normalizeUsername(existingCredSnap.get("username") || "") : "";

      if (oldUsername && oldUsername !== bootstrapUsername) {
        tx.delete(usernamesCol().doc(oldUsername));
      }

      if (!adminDocSnap.exists) {
        tx.set(adminRef, {
          uid: adminUid,
          username: bootstrapUsername,
          name: existingAdminName,
          grantedBy: adminUid,
          createdAt: nowTs,
        });
      } else {
        tx.set(
          adminRef,
          {
            uid: adminUid,
            username: bootstrapUsername,
          },
          { merge: true }
        );
      }

      if (!memberDocSnap.exists) {
        tx.set(memberRef, {
          userId: adminUid,
          memberCode: "BMAS-ADMIN",
          name: existingAdminName,
          username: bootstrapUsername,
          email: "",
          normalizedEmail: "",
          phone: "",
          normalizedPhone: "",
          address: "প্রধান কার্যালয়",
          role: "SUPER_ADMIN",
          status: "ACTIVE",
          mustChangePassword: false,
          loginEnabled: true,
          joiningDate: todayIsoDate(new Date(nowProvider())),
          totalSavings: 0,
          totalLoanTaken: 0,
          totalLoanRepaid: 0,
          createdAt: nowTs,
          updatedAt: nowTs,
        });
      } else {
        // Strictly preserve existing financial totals & role = SUPER_ADMIN
        tx.update(memberRef, {
          userId: adminUid,
          username: bootstrapUsername,
          role: "SUPER_ADMIN",
          status: "ACTIVE",
          mustChangePassword: false,
          loginEnabled: true,
          updatedAt: nowTs,
        });
      }

      tx.set(credRef, {
        uid: adminUid,
        username: bootstrapUsername,
        passwordHash,
        role: "SUPER_ADMIN",
        status: "ACTIVE",
        mustChangePassword: false,
        loginEnabled: true,
        createdAt: nowTs,
        updatedAt: nowTs,
      });

      tx.set(usernameRef, {
        uid: adminUid,
        username: bootstrapUsername,
        role: "SUPER_ADMIN",
        createdAt: nowTs,
        updatedAt: nowTs,
      });
    });

    await auth.setCustomUserClaims(adminUid, {
      role: "SUPER_ADMIN",
      username: bootstrapUsername,
      mustChangePassword: false,
    });

    await writeActivityLog(
      "SUPER_ADMIN_USERNAME_BOOTSTRAPPED",
      "admins",
      adminUid,
      `সুপার এডমিন ইউজারনেম (${bootstrapUsername}) ও পাসওয়ার্ড প্রমাণীকরণ সিস্টেমে নিরাপদে প্রস্তুত হয়েছে।`,
      adminUid,
      existingAdminName,
      "SUPER_ADMIN"
    );

    return { bootstrapped: true, uid: adminUid, username: bootstrapUsername };
  }

  function sanitizeRateLimitKey(rawKey) {
    return String(rawKey || "unknown").replace(/[^a-zA-Z0-9_.-]/g, "_").slice(0, 96);
  }

  async function checkAndIncrementRateLimit(keyPrefix, identifier) {
    const key = sanitizeRateLimitKey(`${keyPrefix}_${identifier}`);
    const ref = rateLimitsCol().doc(key);
    const now = nowProvider();
    let blocked = false;
    await db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      const data = snap.exists ? snap.data() : null;
      const windowStart = data && typeof data.windowStartMs === "number" ? data.windowStartMs : now;
      const expired = now - windowStart > RATE_LIMIT_WINDOW_MS;
      const attempts = expired ? 1 : Number(data?.attempts || 0) + 1;
      if (attempts > MAX_LOGIN_ATTEMPTS) {
        blocked = true;
      } else {
        tx.set(ref, {
          attempts,
          windowStartMs: expired ? now : windowStart,
          updatedAtMs: now,
        });
      }
    });
    if (blocked) {
      throw new HttpError(
        429,
        "অতিরিক্ত প্রচেষ্টার কারণে সাময়িকভাবে অনুরোধ স্থগিত করা হয়েছে। ১৫ মিনিট পর আবার চেষ্টা করুন।",
        "rate_limited"
      );
    }
  }

  async function clearRateLimit(keyPrefix, identifier) {
    const key = sanitizeRateLimitKey(`${keyPrefix}_${identifier}`);
    try {
      await rateLimitsCol().doc(key).delete();
    } catch (_) {
      // ignore
    }
  }

  async function login({ username, password, loginRole, clientIp = "unknown" }) {
    const roleCheck = validateLoginRole(loginRole);
    if (!roleCheck.ok) {
      throw new HttpError(400, roleCheck.error, "invalid_role");
    }
    const requestedRole = roleCheck.value;

    const uCheck = validateUsername(username);
    if (!uCheck.ok || typeof password !== "string" || password.length === 0 || password.length > 128) {
      await hasher.compare(String(password || ""), DUMMY_BCRYPT_HASH);
      throw new HttpError(401, "ইউজারনেম বা পাসওয়ার্ড সঠিক নয়।", "invalid_credentials");
    }
    const normalizedUsername = uCheck.value;

    const rateKeyUser = sanitizeRateLimitKey(`login_u_${normalizedUsername}`);
    const rateKeyIp = sanitizeRateLimitKey(`login_ip_${clientIp}`);
    const now = nowProvider();
    for (const key of [rateKeyUser, rateKeyIp]) {
      const snap = await rateLimitsCol().doc(key).get();
      if (snap.exists) {
        const d = snap.data();
        if (now - Number(d.windowStartMs || 0) <= RATE_LIMIT_WINDOW_MS && Number(d.attempts || 0) >= MAX_LOGIN_ATTEMPTS) {
          throw new HttpError(
            429,
            "অতিরিক্ত ব্যর্থ লগইন প্রচেষ্টার কারণে সাময়িকভাবে লগইন স্থগিত করা হয়েছে। ১৫ মিনিট পর আবার চেষ্টা করুন।",
            "rate_limited"
          );
        }
      }
    }

    let usernameSnap = await usernamesCol().doc(normalizedUsername).get();
    if (!usernameSnap.exists) {
      const configuredAdminUsername = normalizeUsername(getBootstrapAdminUsername() || "");
      const shouldBootstrapAdmin =
        (configuredAdminUsername && configuredAdminUsername === normalizedUsername) ||
        (requestedRole === "ADMIN" && (await credentialsCol().where("role", "==", "SUPER_ADMIN").limit(1).get()).empty);
      if (shouldBootstrapAdmin) {
        await bootstrapSuperAdminIfMissing();
        usernameSnap = await usernamesCol().doc(normalizedUsername).get();
      }
    }

    if (!usernameSnap.exists) {
      await hasher.compare(password, DUMMY_BCRYPT_HASH);
      await checkAndIncrementRateLimit("login_u", normalizedUsername);
      await checkAndIncrementRateLimit("login_ip", clientIp);
      throw new HttpError(401, "ইউজারনেম বা পাসওয়ার্ড সঠিক নয়।", "invalid_credentials");
    }

    const uid = usernameSnap.get("uid");
    const credSnap = await credentialsCol().doc(uid).get();
    if (!credSnap.exists) {
      await hasher.compare(password, DUMMY_BCRYPT_HASH);
      await checkAndIncrementRateLimit("login_u", normalizedUsername);
      throw new HttpError(401, "ইউজারনেম বা পাসওয়ার্ড সঠিক নয়।", "invalid_credentials");
    }

    const cred = credSnap.data();
    const passwordMatch = await hasher.compare(password, cred.passwordHash || DUMMY_BCRYPT_HASH);
    if (!passwordMatch) {
      await checkAndIncrementRateLimit("login_u", normalizedUsername);
      await checkAndIncrementRateLimit("login_ip", clientIp);
      throw new HttpError(401, "ইউজারনেম বা পাসওয়ার্ড সঠিক নয়।", "invalid_credentials");
    }

    const memberSnap = await membersCol().doc(uid).get();
    const member = memberSnap.exists ? memberSnap.data() : null;
    const isAccountAdmin = cred.role === "SUPER_ADMIN" || member?.role === "SUPER_ADMIN";

    // Strict role toggle verification BEFORE entering the app
    if (requestedRole === "ADMIN" && !isAccountAdmin) {
      throw new HttpError(
        403,
        "এই ইউজারনেমটি অ্যাডমিন অ্যাকাউন্ট নয়। অনুগ্রহ করে 'Customer' নির্বাচন করে লগইন করুন।",
        "role_mismatch"
      );
    }
    if (requestedRole === "CUSTOMER" && isAccountAdmin) {
      throw new HttpError(
        403,
        "অ্যাডমিন অ্যাকাউন্ট দিয়ে প্রবেশ করতে 'Admin' নির্বাচন করুন।",
        "role_mismatch"
      );
    }

    // Check login access & member approval status
    if (cred.loginEnabled === false || member?.loginEnabled === false) {
      throw new HttpError(
        403,
        "আপনার লগইন সুবিধা সাময়িকভাবে বন্ধ করা হয়েছে। অনুগ্রহ করে অ্যাডমিনের সাথে যোগাযোগ করুন।",
        "login_disabled"
      );
    }

    if (!isAccountAdmin) {
      const accountStatus = String(member?.status || cred.status || "").toUpperCase();
      if (accountStatus === "PENDING") {
        throw new HttpError(
          403,
          "আপনার রেজিস্ট্রেশন আবেদনটি এখনও অ্যাডমিনের অনুমোদনের অপেক্ষায় রয়েছে।",
          "account_pending"
        );
      }
      if (accountStatus === "REJECTED") {
        throw new HttpError(
          403,
          "আপনার রেজিস্ট্রেশন আবেদনটি প্রত্যাখ্যান করা হয়েছে। বিস্তারিত জানতে অ্যাডমিনের সাথে যোগাযোগ করুন।",
          "account_rejected"
        );
      }
      if (!member || accountStatus !== "ACTIVE") {
        throw new HttpError(
          403,
          "আপনার অ্যাকাউন্টটি সক্রিয় নয় বা স্থগিত রয়েছে। অনুগ্রহ করে অ্যাডমিনের সাথে যোগাযোগ করুন।",
          "account_suspended"
        );
      }
    }

    await clearRateLimit("login_u", normalizedUsername);
    await clearRateLimit("login_ip", clientIp);

    const role = isAccountAdmin ? "SUPER_ADMIN" : "MEMBER";
    const mustChangePassword = Boolean(cred.mustChangePassword);
    const claims = {
      role,
      username: normalizedUsername,
      mustChangePassword,
    };

    await auth.setCustomUserClaims(uid, claims);
    const customToken = await auth.createCustomToken(uid, claims);

    await writeActivityLog(
      "USER_LOGGED_IN",
      "auth",
      uid,
      `${normalizedUsername} (${requestedRole}) সফলভাবে লগইন করেছেন।`,
      uid,
      member?.name || normalizedUsername,
      role
    );

    return {
      customToken,
      uid,
      username: normalizedUsername,
      role,
      loginRole: requestedRole,
      mustChangePassword,
    };
  }

  async function registerCustomer({
    fullName,
    username,
    address,
    password,
    confirmPassword,
    clientIp = "unknown",
  }) {
    if (!isValidSafeText(fullName, 2, 100)) {
      throw new HttpError(400, "অনুগ্রহ করে আপনার সম্পূর্ণ নাম (কমপক্ষে ২ অক্ষর) লিখুন।", "invalid_name");
    }
    const uCheck = validateUsername(username);
    if (!uCheck.ok) {
      throw new HttpError(400, uCheck.error, "invalid_username");
    }
    const normalizedUsername = uCheck.value;
    if (!isValidSafeText(address, 3, 250)) {
      throw new HttpError(400, "অনুগ্রহ করে আপনার সম্পূর্ণ ঠিকানা লিখুন।", "invalid_address");
    }
    const passCheck = validateCustomerPassword(password);
    if (!passCheck.ok) {
      throw new HttpError(400, passCheck.error, "invalid_password");
    }
    if (password !== confirmPassword) {
      throw new HttpError(400, "পাসওয়ার্ড এবং Confirm Password এক নয়।", "password_mismatch");
    }

    await checkAndIncrementRateLimit("reg_ip", clientIp);

    const configuredAdminUsername = normalizeUsername(getBootstrapAdminUsername() || "");
    if (configuredAdminUsername && normalizedUsername === configuredAdminUsername) {
      throw new HttpError(409, "এই ইউজারনেমটি ইতোমধ্যে ব্যবহৃত হয়েছে। অন্য ইউজারনেম দিন।", "username_taken");
    }

    const usernameRef = usernamesCol().doc(normalizedUsername);
    const existingUsernameSnap = await usernameRef.get();
    if (existingUsernameSnap.exists) {
      throw new HttpError(409, "এই ইউজারনেমটি ইতোমধ্যে ব্যবহৃত হয়েছে। অনুগ্রহ করে অন্য ইউজারনেম দিন।", "username_taken");
    }
    const existingMemberByUsername = await membersCol().where("username", "==", normalizedUsername).limit(1).get();
    if (!existingMemberByUsername.empty) {
      throw new HttpError(409, "এই ইউজারনেমটি ইতোমধ্যে ব্যবহৃত হয়েছে।", "username_taken");
    }

    const passwordHash = await hasher.hash(passCheck.value, BCRYPT_ROUNDS);
    const cleanName = fullName.trim().slice(0, 100);
    const cleanAddress = address.trim().slice(0, 250);
    const memberCode = generateMemberCode(nowProvider());
    const applicationCode = generateApplicationCode(new Date(nowProvider()));

    const userRecord = await auth.createUser({
      displayName: cleanName,
    });
    const uid = userRecord.uid;
    const nowTs = serverTimestamp();

    try {
      await db.runTransaction(async (tx) => {
        const uSnap = await tx.get(usernameRef);
        if (uSnap.exists) {
          throw new HttpError(409, "এই ইউজারনেমটি ইতোমধ্যে ব্যবহৃত হয়েছে।", "username_taken");
        }
        tx.set(membersCol().doc(uid), {
          userId: uid,
          memberCode,
          name: cleanName,
          username: normalizedUsername,
          email: "",
          normalizedEmail: "",
          phone: "",
          normalizedPhone: "",
          address: cleanAddress,
          presentAddress: cleanAddress,
          role: "MEMBER",
          status: "PENDING",
          preCreated: false,
          accountLinked: true,
          mustChangePassword: false,
          loginEnabled: true,
          commentsDisabled: false,
          joiningDate: todayIsoDate(new Date(nowProvider())),
          totalSavings: 0,
          totalLoanTaken: 0,
          totalLoanRepaid: 0,
          createdAt: nowTs,
          updatedAt: nowTs,
        });
        tx.set(credentialsCol().doc(uid), {
          uid,
          username: normalizedUsername,
          passwordHash,
          role: "MEMBER",
          status: "PENDING",
          mustChangePassword: false,
          loginEnabled: true,
          createdAt: nowTs,
          updatedAt: nowTs,
        });
        tx.set(usernameRef, {
          uid,
          username: normalizedUsername,
          role: "MEMBER",
          createdAt: nowTs,
          updatedAt: nowTs,
        });
        tx.set(applicationsCol().doc(applicationCode), {
          applicationCode,
          applicantUid: uid,
          fullName: cleanName,
          username: normalizedUsername,
          normalizedUsername,
          phone: "",
          normalizedPhone: "",
          address: cleanAddress,
          occupation: "",
          notes: "গ্রাহক নিজে ইউজারনেম ও পাসওয়ার্ড দিয়ে রেজিস্ট্রেশন করেছেন",
          status: "PENDING",
          rejectionReason: "",
          approvedMemberUid: uid,
          approvedMemberCode: memberCode,
          reviewedBy: "",
          createdAt: nowTs,
          updatedAt: nowTs,
        });
      });
    } catch (err) {
      try {
        await auth.deleteUser(uid);
      } catch (_) {}
      throw err;
    }

    await auth.setCustomUserClaims(uid, {
      role: "MEMBER",
      username: normalizedUsername,
      mustChangePassword: false,
    });

    await writeActivityLog(
      "CUSTOMER_SELF_REGISTERED",
      "member_applications",
      applicationCode,
      `নতুন গ্রাহক রেজিস্ট্রেশন করেছেন: ${cleanName} (@${normalizedUsername}) — অনুমোদনের অপেক্ষায়।`,
      uid,
      cleanName,
      "MEMBER"
    );

    return {
      ok: true,
      applicationCode,
      memberCode,
      username: normalizedUsername,
      status: "PENDING",
      message: "রেজিস্ট্রেশন সফল হয়েছে! আপনার অ্যাকাউন্টটি অ্যাডমিনের অনুমোদনের অপেক্ষায় রয়েছে। অনুমোদিত হলে আপনার ইউজারনেম ও পাসওয়ার্ড দিয়ে লগইন করতে পারবেন।",
    };
  }

  async function submitPasswordResetRequest({
    username,
    fullName,
    identityNote = "",
    clientIp = "unknown",
  }) {
    const uCheck = validateUsername(username);
    if (!uCheck.ok) {
      throw new HttpError(400, uCheck.error, "invalid_username");
    }
    const normalizedUsername = uCheck.value;
    if (!isValidSafeText(fullName, 2, 100)) {
      throw new HttpError(400, "পরিচয় যাচাইয়ের জন্য আপনার সম্পূর্ণ নাম লিখুন।", "invalid_name");
    }

    await checkAndIncrementRateLimit("pwreset_ip", clientIp);

    const usernameSnap = await usernamesCol().doc(normalizedUsername).get();
    let targetUid = usernameSnap.exists ? String(usernameSnap.get("uid") || "") : "";
    let memberCode = "";
    if (targetUid) {
      const mSnap = await membersCol().doc(targetUid).get();
      if (mSnap.exists) {
        memberCode = String(mSnap.get("memberCode") || "");
      }
    } else {
      const mQuery = await membersCol().where("username", "==", normalizedUsername).limit(1).get();
      if (!mQuery.empty) {
        const mDoc = mQuery.docs[0];
        targetUid = String(mDoc.get("userId") || mDoc.id || "");
        memberCode = String(mDoc.get("memberCode") || "");
      }
    }

    const requestCode = generateResetRequestCode(new Date(nowProvider()));
    const nowTs = serverTimestamp();

    await passwordResetRequestsCol().doc(requestCode).set({
      requestCode,
      targetUid,
      memberCode,
      fullName: fullName.trim().slice(0, 100),
      username: normalizedUsername,
      normalizedUsername,
      phone: "",
      normalizedPhone: "",
      identityNote: sanitizeSafeText(identityNote, 250),
      status: "PENDING",
      rejectionReason: "",
      handledBy: "",
      createdAt: nowTs,
      updatedAt: nowTs,
    });

    return {
      ok: true,
      requestCode,
      status: "PENDING",
      message: "আপনার পাসওয়ার্ড রিসেট অনুরোধ অ্যাডমিনের কাছে পাঠানো হয়েছে। পরিচয় যাচাই করে অ্যাডমিন নতুন অস্থায়ী পাসওয়ার্ড সেট করে দেবেন।",
    };
  }

  async function requireVerifiedCaller(bearerToken) {
    if (!bearerToken || typeof bearerToken !== "string") {
      throw new HttpError(401, "অথরাইজেশন টোকেন প্রয়োজন।", "unauthorized");
    }
    const token = bearerToken.startsWith("Bearer ") ? bearerToken.slice(7).trim() : bearerToken.trim();
    if (!token) {
      throw new HttpError(401, "অথরাইজেশন টোকেন সঠিক নয়।", "unauthorized");
    }
    try {
      return await auth.verifyIdToken(token);
    } catch (_) {
      throw new HttpError(401, "সেশন মেয়াদোত্তীর্ণ হয়েছে। অনুগ্রহ করে পুনরায় লগইন করুন।", "invalid_token");
    }
  }

  async function requireSuperAdminCaller(bearerToken) {
    const decoded = await requireVerifiedCaller(bearerToken);
    const credSnap = await credentialsCol().doc(decoded.uid).get();
    const adminSnap = await adminsCol().doc(decoded.uid).get();
    const isAdmin =
      decoded.role === "SUPER_ADMIN" ||
      (credSnap.exists && credSnap.get("role") === "SUPER_ADMIN") ||
      adminSnap.exists;

    if (!isAdmin) {
      throw new HttpError(403, "এই কাজের অনুমতি শুধুমাত্র সুপার এডমিনের রয়েছে।", "forbidden");
    }
    if (credSnap.exists && credSnap.get("mustChangePassword") === true) {
      throw new HttpError(
        403,
        "প্রথমে আপনার প্রাথমিক পাসওয়ার্ড পরিবর্তন করে নতুন শক্তিশালী পাসওয়ার্ড সেট করুন।",
        "must_change_password"
      );
    }
    return {
      uid: decoded.uid,
      username: credSnap.exists ? (credSnap.get("username") || decoded.username || "") : (decoded.username || ""),
    };
  }

  async function changeOwnPassword(bearerToken, { currentPassword, newPassword }) {
    const decoded = await requireVerifiedCaller(bearerToken);
    const uid = decoded.uid;
    const credRef = credentialsCol().doc(uid);
    const credSnap = await credRef.get();
    if (!credSnap.exists) {
      throw new HttpError(404, "লগইন প্রোফাইল পাওয়া যায়নি।", "not_found");
    }
    const cred = credSnap.data();

    if (typeof currentPassword !== "string" || !currentPassword) {
      throw new HttpError(400, "বর্তমান পাসওয়ার্ড লিখুন।", "invalid_input");
    }
    const currentMatches = await hasher.compare(currentPassword, cred.passwordHash);
    if (!currentMatches) {
      throw new HttpError(401, "বর্তমান পাসওয়ার্ড সঠিক নয়।", "wrong_password");
    }
    if (currentPassword === newPassword) {
      throw new HttpError(400, "নতুন পাসওয়ার্ড অবশ্যই বর্তমান পাসওয়ার্ড থেকে ভিন্ন হতে হবে।", "same_password");
    }

    const username = normalizeUsername(cred.username || decoded.username || "");
    const strongCheck = validateStrongPassword(newPassword, username);
    if (!strongCheck.ok) {
      throw new HttpError(400, strongCheck.error, "weak_password");
    }

    const newHash = await hasher.hash(strongCheck.value, BCRYPT_ROUNDS);
    const nowTs = serverTimestamp();
    await credRef.update({
      passwordHash: newHash,
      mustChangePassword: false,
      passwordUpdatedAt: nowTs,
      updatedAt: nowTs,
    });

    const memberRef = membersCol().doc(uid);
    const memberSnap = await memberRef.get();
    if (memberSnap.exists) {
      await memberRef.update({
        mustChangePassword: false,
        updatedAt: nowTs,
      });
    }

    const role = cred.role === "SUPER_ADMIN" ? "SUPER_ADMIN" : "MEMBER";
    const updatedClaims = {
      role,
      username,
      mustChangePassword: false,
    };
    await auth.setCustomUserClaims(uid, updatedClaims);
    const customToken = await auth.createCustomToken(uid, updatedClaims);

    await writeActivityLog(
      "PASSWORD_CHANGED",
      "auth",
      uid,
      `${username || uid} নিজেদের পাসওয়ার্ড নিরাপদে পরিবর্তন করেছেন।`,
      uid,
      memberSnap.exists ? memberSnap.get("name") : username,
      role
    );

    return {
      ok: true,
      customToken,
      mustChangePassword: false,
    };
  }

  async function provisionMemberAccount({
    callerUid,
    fullName,
    memberCode,
    username,
    phone = "",
    initialPassword,
    address = "",
    joiningDate = "",
    status = "ACTIVE",
  }) {
    if (!isValidSafeText(fullName, 2, 100)) {
      throw new HttpError(400, "সদস্যের পূর্ণ নাম কমপক্ষে ২ অক্ষরের হতে হবে।", "invalid_name");
    }
    const uCheck = validateUsername(username);
    if (!uCheck.ok) {
      throw new HttpError(400, uCheck.error, "invalid_username");
    }
    const normalizedUsername = uCheck.value;

    const pwdCheck = validateInitialPassword(initialPassword);
    if (!pwdCheck.ok) {
      throw new HttpError(400, pwdCheck.error, "invalid_password");
    }

    const configuredAdminUsername = normalizeUsername(getBootstrapAdminUsername() || "");
    if (configuredAdminUsername && normalizedUsername === configuredAdminUsername) {
      throw new HttpError(409, "এই ইউজারনেমটি ইতোমধ্যে ব্যবহৃত হয়েছে। অন্য ইউজারনেম দিন।", "username_taken");
    }

    const usernameRef = usernamesCol().doc(normalizedUsername);
    if ((await usernameRef.get()).exists) {
      throw new HttpError(409, "এই ইউজারনেমটি ইতোমধ্যে ব্যবহৃত হয়েছে। অন্য ইউজারনেম দিন।", "username_taken");
    }
    const existingMemberByUsername = await membersCol().where("username", "==", normalizedUsername).limit(1).get();
    if (!existingMemberByUsername.empty) {
      throw new HttpError(409, "এই ইউজারনেমটি ইতোমধ্যে ব্যবহৃত হয়েছে।", "username_taken");
    }

    const passwordHash = await hasher.hash(pwdCheck.value, BCRYPT_ROUNDS);
    const cleanName = fullName.trim().slice(0, 100);
    const cleanPhone = String(phone || "").trim().slice(0, 30);
    const normalizedPhone = cleanPhone ? normalizeBangladeshPhone(cleanPhone) : "";
    const cleanAddress = sanitizeSafeText(address, 250) || "নির্ধারিত নয়";
    const cleanCode = sanitizeSafeText(memberCode, 32).length >= 2
      ? sanitizeSafeText(memberCode, 32)
      : generateMemberCode(nowProvider());
    const safeStatus = ["ACTIVE", "INACTIVE"].includes(status) ? status : "ACTIVE";
    const userRecord = await auth.createUser({ displayName: cleanName });
    const uid = userRecord.uid;
    const nowTs = serverTimestamp();

    try {
      await db.runTransaction(async (tx) => {
        const uSnap = await tx.get(usernameRef);
        if (uSnap.exists) {
          throw new HttpError(409, "এই ইউজারনেমটি ইতোমধ্যে ব্যবহৃত হয়েছে।", "username_taken");
        }
        tx.set(membersCol().doc(uid), {
          userId: uid,
          memberCode: cleanCode,
          name: cleanName,
          username: normalizedUsername,
          email: "",
          normalizedEmail: "",
          phone: cleanPhone,
          normalizedPhone,
          preCreated: false,
          accountLinked: true,
          mustChangePassword: true,
          loginEnabled: true,
          commentsDisabled: false,
          address: cleanAddress,
          presentAddress: cleanAddress,
          role: "MEMBER",
          status: safeStatus,
          joiningDate: sanitizeSafeText(joiningDate, 20) || todayIsoDate(new Date(nowProvider())),
          totalSavings: 0,
          totalLoanTaken: 0,
          totalLoanRepaid: 0,
          createdAt: nowTs,
          updatedAt: nowTs,
        });
        tx.set(credentialsCol().doc(uid), {
          uid,
          username: normalizedUsername,
          passwordHash,
          role: "MEMBER",
          status: safeStatus,
          mustChangePassword: true,
          loginEnabled: true,
          createdAt: nowTs,
          updatedAt: nowTs,
        });
        tx.set(usernameRef, {
          uid,
          username: normalizedUsername,
          role: "MEMBER",
          createdAt: nowTs,
          updatedAt: nowTs,
        });
      });
    } catch (err) {
      try {
        await auth.deleteUser(uid);
      } catch (_) {}
      throw err;
    }

    await auth.setCustomUserClaims(uid, {
      role: "MEMBER",
      username: normalizedUsername,
      mustChangePassword: true,
    });

    await writeActivityLog(
      "MEMBER_ACCOUNT_CREATED",
      "members",
      uid,
      `অ্যাডমিন নতুন সদস্য অ্যাকাউন্ট তৈরি করেছেন: ${cleanName} (${cleanCode}, @${normalizedUsername})`,
      callerUid,
      "সুপার এডমিন",
      "SUPER_ADMIN"
    );

    return {
      ok: true,
      uid,
      memberCode: cleanCode,
      username: normalizedUsername,
      phone: cleanPhone,
      mustChangePassword: true,
    };
  }

  async function createMember(bearerToken, body) {
    const caller = await requireSuperAdminCaller(bearerToken);
    return provisionMemberAccount({
      callerUid: caller.uid,
      fullName: body.fullName,
      memberCode: body.memberCode || "",
      username: body.username,
      phone: body.phone || "",
      initialPassword: body.initialPassword,
      address: body.address || "",
      joiningDate: body.joiningDate || "",
      status: body.status || "ACTIVE",
    });
  }

  async function updateMemberUsername(bearerToken, { memberUid, newUsername }) {
    const caller = await requireSuperAdminCaller(bearerToken);
    const uid = String(memberUid || "").trim();
    if (!uid) {
      throw new HttpError(400, "সদস্যের আইডি প্রয়োজন।", "invalid_input");
    }
    const uCheck = validateUsername(newUsername);
    if (!uCheck.ok) {
      throw new HttpError(400, uCheck.error, "invalid_username");
    }
    const targetUsername = uCheck.value;

    const existingMemberWithTarget = await membersCol().where("username", "==", targetUsername).limit(2).get();
    if (!existingMemberWithTarget.empty) {
      const conflict = existingMemberWithTarget.docs.find((d) => d.id !== uid && d.get("userId") !== uid);
      if (conflict) {
        throw new HttpError(409, "এই ইউজারনেমটি ইতোমধ্যে অন্য সদস্যের জন্য ব্যবহৃত হয়েছে।", "username_taken");
      }
    }

    const credRef = credentialsCol().doc(uid);
    const memberRef = membersCol().doc(uid);
    const adminRef = adminsCol().doc(uid);
    const newUsernameRef = usernamesCol().doc(targetUsername);
    const nowTs = serverTimestamp();

    let resolvedRole = "MEMBER";
    let mustChangePassword = false;
    let oldUsername = "";
    let unchanged = false;

    await db.runTransaction(async (tx) => {
      const credSnap = await tx.get(credRef);
      const memberSnap = await tx.get(memberRef);
      const adminSnap = await tx.get(adminRef);
      const targetIdxSnap = await tx.get(newUsernameRef);

      if (!credSnap.exists && !memberSnap.exists) {
        throw new HttpError(404, "সদস্যের লগইন প্রোফাইল পাওয়া যায়নি।", "not_found");
      }

      if (targetIdxSnap.exists && targetIdxSnap.get("uid") && targetIdxSnap.get("uid") !== uid) {
        throw new HttpError(409, "এই ইউজারনেমটি ইতোমধ্যে অন্য অ্যাকাউন্টে ব্যবহৃত হয়েছে।", "username_taken");
      }

      oldUsername = normalizeUsername(
        (credSnap.exists ? credSnap.get("username") : "") ||
        (memberSnap.exists ? memberSnap.get("username") : "") ||
        ""
      );
      resolvedRole = (credSnap.exists && credSnap.get("role") === "SUPER_ADMIN") ||
        (memberSnap.exists && memberSnap.get("role") === "SUPER_ADMIN") ||
        adminSnap.exists
        ? "SUPER_ADMIN"
        : "MEMBER";
      mustChangePassword = Boolean(credSnap.exists && credSnap.get("mustChangePassword"));

      if (oldUsername === targetUsername && targetIdxSnap.exists && targetIdxSnap.get("uid") === uid) {
        unchanged = true;
        return;
      }

      if (oldUsername && oldUsername !== targetUsername) {
        tx.delete(usernamesCol().doc(oldUsername));
      }

      tx.set(newUsernameRef, {
        uid,
        username: targetUsername,
        role: resolvedRole,
        createdAt: nowTs,
        updatedAt: nowTs,
      });

      if (credSnap.exists) {
        tx.update(credRef, {
          username: targetUsername,
          updatedAt: nowTs,
        });
      }
      if (memberSnap.exists) {
        tx.update(memberRef, {
          username: targetUsername,
          updatedAt: nowTs,
        });
      }
      if (adminSnap.exists) {
        tx.update(adminRef, {
          username: targetUsername,
        });
      }
    });

    if (unchanged) {
      return { ok: true, uid, oldUsername, username: targetUsername, unchanged: true };
    }

    try {
      await auth.getUser(uid);
      await auth.setCustomUserClaims(uid, {
        role: resolvedRole,
        username: targetUsername,
        mustChangePassword,
      });
      if (uid !== caller.uid) {
        await auth.revokeRefreshTokens(uid);
      }
    } catch (_) {
      // Pre-created Firestore-only member may not have an Auth UID yet
    }

    await writeActivityLog(
      "MEMBER_USERNAME_UPDATED",
      "members",
      uid,
      `সুপার এডমিন ইউজারনেম পরিবর্তন করেছেন: ${oldUsername ? `@${oldUsername} -> ` : ""}@${targetUsername}`,
      caller.uid,
      "সুপার এডমিন",
      "SUPER_ADMIN"
    );

    return { ok: true, uid, oldUsername, username: targetUsername };
  }

  async function approveApplication(bearerToken, body) {
    const caller = await requireSuperAdminCaller(bearerToken);
    const appId = String(body.applicationId || "").trim();
    if (!appId) {
      throw new HttpError(400, "আবেদন আইডি প্রয়োজন।", "invalid_input");
    }
    const appRef = applicationsCol().doc(appId);
    const appSnap = await appRef.get();
    if (!appSnap.exists) {
      throw new HttpError(404, "সদস্যপদের আবেদনটি খুঁজে পাওয়া যায়নি।", "not_found");
    }
    const appData = appSnap.data();
    if (appData.status !== "PENDING") {
      throw new HttpError(409, "এই আবেদনটি ইতোমধ্যে পর্যালোচনা করা হয়েছে।", "already_reviewed");
    }

    const applicantUid = String(appData.applicantUid || "").trim();
    if (applicantUid) {
      const customCode = sanitizeSafeText(body.memberCode || "", 32);
      const finalCode = customCode.length >= 2
        ? customCode
        : (appData.approvedMemberCode || generateMemberCode(nowProvider()));
      const normUsername = normalizeUsername(appData.normalizedUsername || appData.username || "");
      const nowTs = serverTimestamp();

      await db.runTransaction(async (tx) => {
        const mRef = membersCol().doc(applicantUid);
        const cRef = credentialsCol().doc(applicantUid);
        const mSnap = await tx.get(mRef);
        const cSnap = await tx.get(cRef);
        if (!mSnap.exists || !cSnap.exists) {
          throw new HttpError(404, "আবেদনকারীর অ্যাকাউন্ট রেকর্ড পাওয়া যায়নি।", "not_found");
        }
        tx.update(mRef, {
          status: "ACTIVE",
          memberCode: finalCode,
          loginEnabled: true,
          updatedAt: nowTs,
        });
        tx.update(cRef, {
          status: "ACTIVE",
          loginEnabled: true,
          updatedAt: nowTs,
        });
        tx.update(appRef, {
          status: "APPROVED",
          approvedMemberUid: applicantUid,
          approvedMemberCode: finalCode,
          reviewedBy: caller.uid,
          updatedAt: nowTs,
        });
      });

      await auth.setCustomUserClaims(applicantUid, {
        role: "MEMBER",
        username: normUsername,
        mustChangePassword: false,
      });

      await writeActivityLog(
        "MEMBER_APPLICATION_APPROVED",
        "member_applications",
        appId,
        `${appData.fullName}-এর গ্রাহক নিবন্ধন অনুমোদিত হয়েছে (@${normUsername || applicantUid}, ${finalCode})`,
        caller.uid,
        "সুপার এডমিন",
        "SUPER_ADMIN"
      );

      return {
        ok: true,
        uid: applicantUid,
        memberCode: finalCode,
        username: normUsername,
        mustChangePassword: false,
      };
    }

    // Legacy fallback if an application did not pre-register a uid
    const created = await provisionMemberAccount({
      callerUid: caller.uid,
      fullName: appData.fullName,
      memberCode: body.memberCode || "",
      username: body.username || appData.username || "",
      phone: appData.phone || "",
      initialPassword: body.initialPassword,
      address: appData.address || "",
      status: "ACTIVE",
    });

    await appRef.update({
      status: "APPROVED",
      approvedMemberUid: created.uid,
      approvedMemberCode: created.memberCode,
      reviewedBy: caller.uid,
      updatedAt: serverTimestamp(),
    });

    return created;
  }

  async function rejectApplication(bearerToken, { applicationId, reason = "" }) {
    const caller = await requireSuperAdminCaller(bearerToken);
    const appId = String(applicationId || "").trim();
    if (!appId) {
      throw new HttpError(400, "আবেদন আইডি প্রয়োজন।", "invalid_input");
    }
    const appRef = applicationsCol().doc(appId);
    const appSnap = await appRef.get();
    if (!appSnap.exists) {
      throw new HttpError(404, "আবেদনটি খুঁজে পাওয়া যায়নি।", "not_found");
    }
    const appData = appSnap.data();
    if (appData.status !== "PENDING") {
      throw new HttpError(409, "এই আবেদনটি ইতোমধ্যে পর্যালোচনা করা হয়েছে।", "already_reviewed");
    }

    const nowTs = serverTimestamp();
    await appRef.update({
      status: "REJECTED",
      rejectionReason: sanitizeSafeText(reason, 250),
      reviewedBy: caller.uid,
      updatedAt: nowTs,
    });

    const applicantUid = String(appData.applicantUid || "").trim();
    if (applicantUid) {
      const mRef = membersCol().doc(applicantUid);
      if ((await mRef.get()).exists) {
        await mRef.update({ status: "REJECTED", updatedAt: nowTs });
      }
      const cRef = credentialsCol().doc(applicantUid);
      if ((await cRef.get()).exists) {
        await cRef.update({ status: "REJECTED", updatedAt: nowTs });
      }
    }

    await writeActivityLog(
      "MEMBER_APPLICATION_REJECTED",
      "member_applications",
      appId,
      `${appData.fullName}-এর গ্রাহক নিবন্ধন আবেদন প্রত্যাখ্যান করা হয়েছে।`,
      caller.uid,
      "সুপার এডমিন",
      "SUPER_ADMIN"
    );

    return { ok: true, status: "REJECTED" };
  }

  async function resetMemberPassword(bearerToken, { memberUid = "", username = "", newInitialPassword, resetRequestId = "" }) {
    const caller = await requireSuperAdminCaller(bearerToken);
    let uid = String(memberUid || "").trim();
    if (!uid && username) {
      const normU = normalizeUsername(username);
      const uSnap = normU ? await usernamesCol().doc(normU).get() : null;
      if (uSnap && uSnap.exists) {
        uid = String(uSnap.get("uid") || "").trim();
      }
    }
    if (!uid) throw new HttpError(400, "সদস্যের আইডি প্রয়োজন।", "invalid_input");

    const pCheck = validateInitialPassword(newInitialPassword);
    if (!pCheck.ok) throw new HttpError(400, pCheck.error, "invalid_password");

    const credRef = credentialsCol().doc(uid);
    const credSnap = await credRef.get();
    if (!credSnap.exists) {
      throw new HttpError(404, "সদস্যের লগইন প্রোফাইল পাওয়া যায়নি।", "not_found");
    }
    if (credSnap.get("role") === "SUPER_ADMIN") {
      throw new HttpError(403, "সুপার এডমিনের পাসওয়ার্ড মেম্বার রিসেট টুল থেকে পরিবর্তন করা যাবে না।", "forbidden");
    }

    const newHash = await hasher.hash(pCheck.value, BCRYPT_ROUNDS);
    const nowTs = serverTimestamp();
    await credRef.update({
      passwordHash: newHash,
      mustChangePassword: true,
      updatedAt: nowTs,
    });
    const memberRef = membersCol().doc(uid);
    if ((await memberRef.get()).exists) {
      await memberRef.update({
        mustChangePassword: true,
        updatedAt: nowTs,
      });
    }
    const normUsername = normalizeUsername(credSnap.get("username") || "");
    await auth.setCustomUserClaims(uid, {
      role: "MEMBER",
      username: normUsername,
      mustChangePassword: true,
    });
    await auth.revokeRefreshTokens(uid);

    const reqId = String(resetRequestId || "").trim();
    if (reqId) {
      const reqRef = passwordResetRequestsCol().doc(reqId);
      if ((await reqRef.get()).exists) {
        await reqRef.update({
          status: "COMPLETED",
          handledBy: caller.uid,
          updatedAt: nowTs,
        });
      }
    }

    await writeActivityLog(
      "MEMBER_PASSWORD_RESET",
      "members",
      uid,
      `সুপার এডমিন সদস্য (@${normUsername || uid})-এর জন্য অস্থায়ী পাসওয়ার্ড রিসেট করেছেন।`,
      caller.uid,
      "সুপার এডমিন",
      "SUPER_ADMIN"
    );

    return { ok: true, uid, mustChangePassword: true };
  }

  async function rejectPasswordResetRequest(bearerToken, { resetRequestId, reason = "" }) {
    const caller = await requireSuperAdminCaller(bearerToken);
    const reqId = String(resetRequestId || "").trim();
    if (!reqId) {
      throw new HttpError(400, "অনুরোধ আইডি প্রয়োজন।", "invalid_input");
    }
    const reqRef = passwordResetRequestsCol().doc(reqId);
    const reqSnap = await reqRef.get();
    if (!reqSnap.exists) {
      throw new HttpError(404, "পাসওয়ার্ড রিসেট অনুরোধটি খুঁজে পাওয়া যায়নি।", "not_found");
    }
    await reqRef.update({
      status: "REJECTED",
      rejectionReason: sanitizeSafeText(reason, 250),
      handledBy: caller.uid,
      updatedAt: serverTimestamp(),
    });
    return { ok: true, status: "REJECTED" };
  }

  async function setMemberLoginAccess(bearerToken, { memberUid, loginEnabled, status }) {
    const caller = await requireSuperAdminCaller(bearerToken);
    const uid = String(memberUid || "").trim();
    if (!uid || typeof loginEnabled !== "boolean") {
      throw new HttpError(400, "সঠিক তথ্য প্রদান করুন।", "invalid_input");
    }
    const credRef = credentialsCol().doc(uid);
    const credSnap = await credRef.get();
    if (!credSnap.exists) {
      throw new HttpError(404, "সদস্যের লগইন প্রোফাইল পাওয়া যায়নি।", "not_found");
    }
    if (credSnap.get("role") === "SUPER_ADMIN") {
      throw new HttpError(403, "সুপার এডমিনের লগইন অনুমতি বন্ধ করা যাবে না।", "forbidden");
    }

    const nowTs = serverTimestamp();
    const safeStatus = ["ACTIVE", "INACTIVE"].includes(String(status || "").toUpperCase())
      ? String(status).toUpperCase()
      : null;

    const credUpdate = { loginEnabled, updatedAt: nowTs };
    if (safeStatus) credUpdate.status = safeStatus;
    await credRef.update(credUpdate);

    const memberRef = membersCol().doc(uid);
    if ((await memberRef.get()).exists) {
      const memUpdate = { loginEnabled, updatedAt: nowTs };
      if (safeStatus) memUpdate.status = safeStatus;
      await memberRef.update(memUpdate);
    }
    if (!loginEnabled || safeStatus === "INACTIVE") {
      await auth.revokeRefreshTokens(uid);
    }

    const normUsername = normalizeUsername(credSnap.get("username") || "");
    await writeActivityLog(
      loginEnabled ? "MEMBER_LOGIN_ENABLED" : "MEMBER_LOGIN_DISABLED",
      "members",
      uid,
      `সদস্য (@${normUsername || uid})-এর লগইন প্রবেশাধিকার ${loginEnabled ? "চালু" : "বন্ধ"} করা হয়েছে।`,
      caller.uid,
      "সুপার এডমিন",
      "SUPER_ADMIN"
    );

    return { ok: true, uid, loginEnabled, ...(safeStatus ? { status: safeStatus } : {}) };
  }

  async function deleteMemberAuth(bearerToken, { memberUid }) {
    const caller = await requireSuperAdminCaller(bearerToken);
    const uid = String(memberUid || "").trim();
    if (!uid || uid === caller.uid) {
      throw new HttpError(403, "সুপার এডমিনের অ্যাকাউন্ট মুছে ফেলা যাবে না।", "forbidden");
    }
    const credRef = credentialsCol().doc(uid);
    const credSnap = await credRef.get();
    if (credSnap.exists && credSnap.get("role") === "SUPER_ADMIN") {
      throw new HttpError(403, "সুপার এডমিনের অ্যাকাউন্ট মুছে ফেলা যাবে না।", "forbidden");
    }
    const normPhone = credSnap.exists ? (credSnap.get("normalizedPhone") || "") : "";
    const username = credSnap.exists ? normalizeUsername(credSnap.get("username") || "") : "";
    if (normPhone) {
      await phonesCol().doc(normPhone).delete().catch(() => {});
    }
    if (username) {
      await usernamesCol().doc(username).delete().catch(() => {});
    }
    await credRef.delete().catch(() => {});
    await auth.deleteUser(uid).catch(() => {});
    return { ok: true, uid };
  }

  return {
    bootstrapSuperAdminIfMissing,
    login,
    registerCustomer,
    submitPasswordResetRequest,
    changeOwnPassword,
    createMember,
    updateMemberUsername,
    approveApplication,
    rejectApplication,
    resetMemberPassword,
    rejectPasswordResetRequest,
    setMemberLoginAccess,
    deleteMemberAuth,
  };
}

module.exports = {
  DEFAULT_DATABASE_ID,
  BCRYPT_ROUNDS,
  MAX_LOGIN_ATTEMPTS,
  RATE_LIMIT_WINDOW_MS,
  HttpError,
  createAuthService,
};
