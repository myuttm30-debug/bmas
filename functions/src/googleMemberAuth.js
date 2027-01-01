"use strict";

const { HttpError } = require("./authCore");
const { isCallerSuperAdmin } = require("./payments");
const { evaluateMemberValidity } = require("./membershipValidity");

const REVOKED_LEGACY_ADMIN_EMAIL = "myuttm3.0@gmail.com";

function normalizeEmail(raw) {
  return String(raw || "").trim().toLowerCase().slice(0, 120);
}

function createGoogleMemberAuthService({
  db,
  auth,
  serverTimestamp,
  backfillMemberUserId = async () => 0,
}) {
  async function verifyAndMatchGoogleMember(bearer) {
    const rawToken = String(bearer || "")
      .replace(/^Bearer\s+/i, "")
      .trim();
    if (!rawToken) {
      throw new HttpError(401, "অথরাইজেশন টোকেন প্রয়োজন।", "unauthorized");
    }

    let decoded;
    try {
      decoded = await auth.verifyIdToken(rawToken);
    } catch (_) {
      throw new HttpError(401, "সেশন মেয়াদোত্তীর্ণ হয়েছে। পুনরায় লগইন করুন।", "invalid_token");
    }

    const rawEmail = String(decoded.email || "").trim().slice(0, 120);
    const normalizedEmail = normalizeEmail(rawEmail);
    const isGoogleProvider = decoded.firebase?.sign_in_provider === "google.com";
    if ((decoded.email_verified !== true && !isGoogleProvider) || !normalizedEmail) {
      throw new HttpError(
        403,
        "শুধুমাত্র যাচাইকৃত (Verified) Google Gmail অ্যাকাউন্ট দিয়ে প্রবেশ করা যাবে।",
        "email_not_verified"
      );
    }

    if (normalizedEmail === REVOKED_LEGACY_ADMIN_EMAIL) {
      throw new HttpError(403, "এই অ্যাকাউন্টের অ্যাক্সেস বাতিল করা হয়েছে।", "revoked_account");
    }

    const isAdmin = await isCallerSuperAdmin(db, decoded);
    if (isAdmin) {
      return {
        ok: true,
        matched: true,
        role: "SUPER_ADMIN",
        uid: decoded.uid,
        email: rawEmail,
        normalizedEmail,
      };
    }

    // Revoke any stale binding if an admin previously changed a member's Gmail away from this UID
    const staleByUidSnap = await db.collection("members").where("userId", "==", decoded.uid).get();
    for (const staleDoc of staleByUidSnap.docs) {
      const staleData = staleDoc.data() || {};
      if (String(staleData.role || "").toUpperCase() === "SUPER_ADMIN") continue;
      const staleNormEmail = normalizeEmail(staleData.normalizedEmail || staleData.email || "");
      if (staleNormEmail && staleNormEmail !== normalizedEmail) {
        await staleDoc.ref.update({
          userId: "",
          preCreated: true,
          accountLinked: false,
          updatedAt: serverTimestamp(),
        });
      }
    }

    const candidateMap = new Map();
    const normSnap = await db
      .collection("members")
      .where("normalizedEmail", "==", normalizedEmail)
      .limit(10)
      .get();
    for (const doc of normSnap.docs) {
      candidateMap.set(doc.id, doc);
    }

    const emailLowerSnap = await db
      .collection("members")
      .where("email", "==", normalizedEmail)
      .limit(10)
      .get();
    for (const doc of emailLowerSnap.docs) {
      candidateMap.set(doc.id, doc);
    }

    if (rawEmail && rawEmail !== normalizedEmail) {
      const emailRawSnap = await db
        .collection("members")
        .where("email", "==", rawEmail)
        .limit(10)
        .get();
      for (const doc of emailRawSnap.docs) {
        candidateMap.set(doc.id, doc);
      }
    }

    const candidates = Array.from(candidateMap.values()).filter((doc) => {
      const data = doc.data() || {};
      return String(data.role || "MEMBER").toUpperCase() !== "SUPER_ADMIN";
    });

    if (candidates.length === 0) {
      throw new HttpError(
        404,
        `আপনার এই Gmail (${normalizedEmail}) কোনো সদস্য প্রোফাইলের সাথে যুক্ত নেই। নতুন অ্যাকাউন্ট তৈরি করা হয় না। অনুগ্রহ করে অ্যাডমিনের সাথে যোগাযোগ করুন।`,
        "member_not_found"
      );
    }

    if (candidates.length > 1) {
      throw new HttpError(
        409,
        "এই Gmail ঠিকানায় একাধিক সদস্য রেকর্ড পাওয়া গেছে। অনুগ্রহ করে অ্যাডমিনের সাথে যোগাযোগ করুন।",
        "duplicate_member_email"
      );
    }

    const memberDoc = candidates[0];
    const memberData = memberDoc.data() || {};
    if (memberData.loginEnabled === false) {
      throw new HttpError(
        403,
        "আপনার অ্যাকাউন্টের লগইন অ্যাক্সেস সাময়িকভাবে বন্ধ আছে। অ্যাডমিনের সাথে যোগাযোগ করুন।",
        "login_disabled"
      );
    }

    const previousUid = String(memberData.userId || "").trim();
    if (previousUid && previousUid !== decoded.uid) {
      throw new HttpError(
        409,
        "এই Gmail-এর সাথে ইতিমধ্যেই অন্য একটি Google অ্যাকাউন্ট যুক্ত আছে। অনুগ্রহ করে অ্যাডমিনকে প্রোফাইল থেকে Google সংযোগ রিসেট করতে বলুন।",
        "already_linked_other_account"
      );
    }

    const validityEval = evaluateMemberValidity(memberData);
    const needsUidBind =
      previousUid !== decoded.uid ||
      memberData.accountLinked !== true ||
      normalizeEmail(memberData.normalizedEmail || "") !== normalizedEmail;
    const memberUpdatePayload = {};
    if (needsUidBind) {
      memberUpdatePayload.userId = decoded.uid;
      memberUpdatePayload.accountLinked = true;
      memberUpdatePayload.preCreated = true;
      memberUpdatePayload.email = String(memberData.email || "").trim() || rawEmail;
      memberUpdatePayload.normalizedEmail = normalizedEmail;
    }
    if (validityEval.needsStatusSync) {
      memberUpdatePayload.status = "EXPIRED";
    }
    if (Object.keys(memberUpdatePayload).length > 0) {
      memberUpdatePayload.updatedAt = serverTimestamp();
      await memberDoc.ref.update(memberUpdatePayload);
    }

    await backfillMemberUserId(memberDoc.id, decoded.uid);

    if (typeof auth.getUser === "function" && typeof auth.setCustomUserClaims === "function") {
      try {
        const userRec = await auth.getUser(decoded.uid);
        const existingClaims = userRec?.customClaims || {};
        if (existingClaims.role !== "SUPER_ADMIN" && existingClaims.role !== "MEMBER") {
          await auth.setCustomUserClaims(decoded.uid, { ...existingClaims, role: "MEMBER" });
        }
      } catch (_) {
        // Non-fatal: Firestore member lookup does not depend on custom claim propagation delay
      }
    }

    return {
      ok: true,
      matched: true,
      role: "MEMBER",
      uid: decoded.uid,
      memberId: memberDoc.id,
      memberCode: String(memberData.memberCode || ""),
      name: String(memberData.name || ""),
      email: String(memberData.email || rawEmail),
      normalizedEmail,
      status: validityEval.effectiveStatus,
      loginEnabled: memberData.loginEnabled !== false,
      membershipExpired: validityEval.isExpired,
      membershipExpiryDate: validityEval.expiryDate,
      totalSavings: Number(memberData.totalSavings || 0),
    };
  }

  return {
    verifyAndMatchGoogleMember,
  };
}

module.exports = {
  createGoogleMemberAuthService,
  normalizeEmail,
};
