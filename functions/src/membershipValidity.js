"use strict";

const { HttpError } = require("./authCore");
const { isCallerSuperAdmin } = require("./payments");
const { getTodayDateKey } = require("./notifications");

const VALIDITY_TYPES = ["NONE", "MONTHS", "YEARS", "CUSTOM_DATE"];
const MAX_HISTORY_ENTRIES = 25;
const ISO_DATE_RE = /^\d{4}-\d{2}-\d{2}$/;

function parseIsoParts(iso) {
  const clean = String(iso || "").trim();
  if (!ISO_DATE_RE.test(clean)) return null;
  const [y, m, d] = clean.split("-").map((p) => Number(p));
  if (!Number.isInteger(y) || !Number.isInteger(m) || !Number.isInteger(d)) return null;
  if (m < 1 || m > 12 || d < 1 || d > 31) return null;
  const dt = new Date(Date.UTC(y, m - 1, d));
  if (
    dt.getUTCFullYear() !== y ||
    dt.getUTCMonth() !== m - 1 ||
    dt.getUTCDate() !== d
  ) {
    return null;
  }
  return { y, m, d, utcMs: dt.getTime() };
}

function isValidIsoDate(iso) {
  return parseIsoParts(iso) !== null;
}

function formatIsoUtc(y, m, d) {
  const mm = String(m).padStart(2, "0");
  const dd = String(d).padStart(2, "0");
  return `${y}-${mm}-${dd}`;
}

function daysInMonth(year, month1To12) {
  return new Date(Date.UTC(year, month1To12, 0)).getUTCDate();
}

function calculateExpiryDate(startDateIso, validityType, durationValue) {
  const type = String(validityType || "").trim().toUpperCase();
  const dur = Number(durationValue || 0);
  if (!type || type === "NONE" || !Number.isFinite(dur) || dur <= 0) return "";
  const parts = parseIsoParts(startDateIso);
  if (!parts) return "";
  const monthsToAdd =
    type === "MONTHS"
      ? Math.min(Math.max(Math.trunc(dur), 1), 1200)
      : type === "YEARS"
        ? Math.min(Math.max(Math.trunc(dur), 1), 100) * 12
        : 0;
  if (monthsToAdd <= 0) return "";
  const totalMonths = parts.y * 12 + (parts.m - 1) + monthsToAdd;
  const targetYear = Math.floor(totalMonths / 12);
  const targetMonth = (totalMonths % 12) + 1;
  const clampedDay = Math.min(parts.d, daysInMonth(targetYear, targetMonth));
  return formatIsoUtc(targetYear, targetMonth, clampedDay);
}

function daysBetweenIso(fromIso, toIso) {
  const fromParts = parseIsoParts(fromIso);
  const toParts = parseIsoParts(toIso);
  if (!fromParts || !toParts) return null;
  return Math.round((toParts.utcMs - fromParts.utcMs) / 86400000);
}

function evaluateMemberValidity(member, todayIso = getTodayDateKey()) {
  const rawStatus = String((member && member.status) || "ACTIVE").trim().toUpperCase() || "ACTIVE";
  const expiry = String((member && member.membershipExpiryDate) || "").trim();
  const hasValidity = isValidIsoDate(expiry);
  const cleanToday = isValidIsoDate(todayIso) ? todayIso.trim() : getTodayDateKey();
  const daysRemaining = hasValidity ? daysBetweenIso(cleanToday, expiry) : null;
  const expiredByDate = daysRemaining !== null && daysRemaining < 0;

  let effectiveStatus = rawStatus;
  if (rawStatus !== "PENDING" && rawStatus !== "REJECTED" && rawStatus !== "INACTIVE") {
    if (rawStatus === "EXPIRED" || expiredByDate) {
      effectiveStatus = "EXPIRED";
    }
  }

  return {
    rawStatus,
    effectiveStatus,
    hasValidity,
    expiryDate: hasValidity ? expiry : "",
    daysRemaining,
    isExpired: effectiveStatus === "EXPIRED" || expiredByDate,
    needsStatusSync: rawStatus === "ACTIVE" && expiredByDate,
  };
}

function createMembershipValidityService({
  db,
  auth,
  serverTimestamp,
  nowProvider = () => Date.now(),
}) {
  async function requireVerifiedAdmin(bearerToken) {
    const rawToken = String(bearerToken || "").replace(/^Bearer\s+/i, "").trim();
    if (!rawToken) {
      throw new HttpError(401, "অথরাইজেশন টোকেন প্রয়োজন।", "unauthorized");
    }
    let decoded;
    try {
      decoded = await auth.verifyIdToken(rawToken);
    } catch (_) {
      throw new HttpError(401, "সেশন মেয়াদোত্তীর্ণ হয়েছে। পুনরায় লগইন করুন।", "invalid_token");
    }
    const isAdmin = await isCallerSuperAdmin(db, decoded);
    if (!isAdmin) {
      throw new HttpError(403, "শুধুমাত্র সুপার অ্যাডমিন সদস্যের মেয়াদ পরিবর্তন বা যাচাই করতে পারবেন।", "forbidden");
    }
    return decoded;
  }

  async function syncExpiredMemberships(options = {}) {
    const todayKey = isValidIsoDate(options.todayIso) ? options.todayIso : getTodayDateKey(nowProvider());
    const actorUid = String(options.actorUid || "SYSTEM_SCHEDULER");
    const actorName = String(options.actorName || "স্বয়ংক্রিয় মেয়াদ যাচাই");

    const activeSnap = await db.collection("members").where("status", "==", "ACTIVE").get();
    const expiredDocs = [];
    for (const doc of activeSnap.docs) {
      const data = doc.data() || {};
      if (String(data.role || "MEMBER").toUpperCase() === "SUPER_ADMIN") continue;
      const evalResult = evaluateMemberValidity(data, todayKey);
      if (evalResult.needsStatusSync) {
        expiredDocs.push({ doc, data, evalResult });
      }
    }

    let updatedCount = 0;
    const updatedMemberIds = [];
    for (let i = 0; i < expiredDocs.length; i += 300) {
      const chunk = expiredDocs.slice(i, i + 300);
      const batch = db.batch();
      for (const { doc, data, evalResult } of chunk) {
        const existingHistory = Array.isArray(data.membershipHistory) ? data.membershipHistory : [];
        const nextEntry = {
          actionType: "AUTO_EXPIRE",
          validityType: String(data.membershipValidityType || "NONE"),
          durationValue: Number(data.membershipDurationValue || 0),
          startDate: String(data.membershipStartDate || ""),
          previousExpiryDate: evalResult.expiryDate,
          newExpiryDate: evalResult.expiryDate,
          changedBy: actorUid.slice(0, 128),
          changedByName: actorName.slice(0, 100),
          changedAt: todayKey,
          notes: `নির্ধারিত শেষ তারিখ (${evalResult.expiryDate}) অতিক্রান্ত হওয়ায় স্বয়ংক্রিয়ভাবে মেয়াদ শেষ হিসেবে চিহ্নিত`,
        };
        const boundedHistory = [...existingHistory, nextEntry].slice(-MAX_HISTORY_ENTRIES);
        batch.update(doc.ref, {
          status: "EXPIRED",
          membershipHistory: boundedHistory,
          updatedBy: actorUid.slice(0, 128),
          updatedAt: serverTimestamp(),
        });
        updatedMemberIds.push(doc.id);
      }
      await batch.commit();
      updatedCount += chunk.length;
    }

    if (updatedCount > 0) {
      await db.collection("activity_logs").add({
        action: "MEMBERSHIP_AUTO_EXPIRED",
        entityType: "members",
        entityId: updatedMemberIds.slice(0, 5).join(","),
        details: `${updatedCount} জন সদস্যের মেয়াদ শেষ হওয়ায় স্বয়ংক্রিয়ভাবে 'মেয়াদ শেষ' স্ট্যাটাসে হালনাগাদ করা হয়েছে।`,
        actorUid: actorUid.slice(0, 128),
        actorRole: "SUPER_ADMIN",
        timestamp: serverTimestamp(),
      }).catch(() => {});
    }

    return { ok: true, todayKey, checkedCount: activeSnap.size, updatedCount, updatedMemberIds };
  }

  async function adminVerifyMemberValidity(bearerToken, body = {}) {
    const admin = await requireVerifiedAdmin(bearerToken);
    return syncExpiredMemberships({
      todayIso: body.todayIso,
      actorUid: admin.uid,
      actorName: String(admin.name || admin.email || "সুপার এডমিন"),
    });
  }

  async function adminUpdateOrRenewMembership(bearerToken, body = {}) {
    const admin = await requireVerifiedAdmin(bearerToken);
    const memberId = String(body.memberId || "").trim();
    if (!memberId) {
      throw new HttpError(400, "সদস্য আইডি প্রয়োজন।", "invalid_member_id");
    }

    const actionType = String(body.actionType || "RENEW").trim().toUpperCase();
    const validityType = String(body.validityType || "YEARS").trim().toUpperCase();
    if (!VALIDITY_TYPES.includes(validityType)) {
      throw new HttpError(400, "সঠিক মেয়াদের ধরন নির্বাচন করুন।", "invalid_validity_type");
    }

    const todayKey = getTodayDateKey(nowProvider());
    const durationValue = Math.max(0, Math.trunc(Number(body.durationValue || 0)));
    const rawStart = String(body.startDate || "").trim();
    const startDate = isValidIsoDate(rawStart) ? rawStart : todayKey;
    const rawCustomExpiry = String(body.expiryDate || "").trim();
    const reactivateIfExpired = body.reactivateIfExpired !== false;
    const deactivateMember = body.deactivateMember === true || actionType === "DEACTIVATE";
    const notes = String(body.notes || "").trim().slice(0, 300);

    const memberRef = db.collection("members").doc(memberId);
    const result = await db.runTransaction(async (tx) => {
      const snap = await tx.get(memberRef);
      if (!snap.exists) {
        throw new HttpError(404, "সদস্য পাওয়া যায়নি।", "member_not_found");
      }
      const data = snap.data() || {};
      const previousExpiryDate = String(data.membershipExpiryDate || "").trim();
      const existingHistory = Array.isArray(data.membershipHistory) ? data.membershipHistory : [];

      if (deactivateMember) {
        const nextEntry = {
          actionType: "DEACTIVATE",
          validityType: String(data.membershipValidityType || "NONE"),
          durationValue: Number(data.membershipDurationValue || 0),
          startDate: String(data.membershipStartDate || ""),
          previousExpiryDate,
          newExpiryDate: previousExpiryDate,
          changedBy: admin.uid,
          changedByName: String(admin.name || admin.email || "সুপার এডমিন").slice(0, 100),
          changedAt: todayKey,
          notes: notes || "মেয়াদ শেষ হওয়ায় অ্যাডমিন কর্তৃক অ্যাকাউন্ট সাময়িকভাবে নিষ্ক্রিয়",
        };
        tx.update(memberRef, {
          status: "INACTIVE",
          loginEnabled: false,
          membershipHistory: [...existingHistory, nextEntry].slice(-MAX_HISTORY_ENTRIES),
          updatedBy: admin.uid,
          updatedAt: serverTimestamp(),
        });
        return {
          memberId,
          status: "INACTIVE",
          loginEnabled: false,
          membershipExpiryDate: previousExpiryDate,
          membershipRenewedCount: Number(data.membershipRenewedCount || 0),
        };
      }

      let resolvedExpiry = "";
      if (validityType === "NONE") {
        resolvedExpiry = "";
      } else if (isValidIsoDate(rawCustomExpiry)) {
        resolvedExpiry = rawCustomExpiry;
      } else if (validityType === "MONTHS" || validityType === "YEARS") {
        if (durationValue <= 0) {
          throw new HttpError(400, "মেয়াদের পরিমাণ শূন্যের চেয়ে বড় হতে হবে।", "invalid_duration");
        }
        resolvedExpiry = calculateExpiryDate(startDate, validityType, durationValue);
      } else {
        throw new HttpError(400, "সঠিক শেষ তারিখ (YYYY-MM-DD) দিন।", "invalid_expiry_date");
      }

      if (resolvedExpiry && isValidIsoDate(startDate) && resolvedExpiry < startDate) {
        throw new HttpError(400, "শেষ তারিখ শুরুর তারিখের আগে হতে পারবে না।", "expiry_before_start");
      }

      const isNowExpired = Boolean(resolvedExpiry && resolvedExpiry < todayKey);
      const currentStatus = String(data.status || "ACTIVE").toUpperCase();
      let nextStatus = currentStatus;
      let nextLoginEnabled = data.loginEnabled !== false;
      if (isNowExpired) {
        if (currentStatus === "ACTIVE") nextStatus = "EXPIRED";
      } else if (reactivateIfExpired && (currentStatus === "EXPIRED" || currentStatus === "INACTIVE")) {
        nextStatus = "ACTIVE";
        nextLoginEnabled = true;
      }

      const isRenew = actionType === "RENEW";
      const nextRenewCount = Number(data.membershipRenewedCount || 0) + (isRenew ? 1 : 0);
      const nextEntry = {
        actionType: isRenew ? "RENEW" : "EDIT",
        validityType,
        durationValue: validityType === "NONE" || validityType === "CUSTOM_DATE" ? 0 : durationValue,
        startDate: validityType === "NONE" ? "" : startDate,
        previousExpiryDate,
        newExpiryDate: resolvedExpiry,
        changedBy: admin.uid,
        changedByName: String(admin.name || admin.email || "সুপার এডমিন").slice(0, 100),
        changedAt: todayKey,
        notes,
      };
      const boundedHistory = [...existingHistory, nextEntry].slice(-MAX_HISTORY_ENTRIES);

      tx.update(memberRef, {
        membershipValidityType: validityType,
        membershipDurationValue: nextEntry.durationValue,
        membershipStartDate: nextEntry.startDate,
        membershipExpiryDate: resolvedExpiry,
        membershipRenewedCount: nextRenewCount,
        membershipLastRenewedAt: isRenew ? todayKey : String(data.membershipLastRenewedAt || ""),
        membershipHistory: boundedHistory,
        status: nextStatus,
        loginEnabled: nextLoginEnabled,
        updatedBy: admin.uid,
        updatedAt: serverTimestamp(),
      });

      return {
        memberId,
        status: nextStatus,
        loginEnabled: nextLoginEnabled,
        membershipValidityType: validityType,
        membershipDurationValue: nextEntry.durationValue,
        membershipStartDate: nextEntry.startDate,
        membershipExpiryDate: resolvedExpiry,
        membershipRenewedCount: nextRenewCount,
      };
    });

    await db.collection("activity_logs").add({
      action: deactivateMember
        ? "MEMBER_TEMPORARILY_DEACTIVATED"
        : actionType === "RENEW"
          ? "MEMBERSHIP_RENEWED"
          : "MEMBERSHIP_VALIDITY_UPDATED",
      entityType: "members",
      entityId: memberId,
      details: deactivateMember
        ? `অ্যাডমিন সদস্যকে সাময়িকভাবে নিষ্ক্রিয় করেছেন (পুরোনো সঞ্চয় ও ঋণ অক্ষুণ্ণ)`
        : `সদস্যের মেয়াদ হালনাগাদ (${result.membershipExpiryDate || "সীমাহীন"})`,
      actorUid: admin.uid,
      actorRole: "SUPER_ADMIN",
      timestamp: serverTimestamp(),
    }).catch(() => {});

    return { ok: true, ...result };
  }

  return {
    syncExpiredMemberships,
    adminVerifyMemberValidity,
    adminUpdateOrRenewMembership,
  };
}

module.exports = {
  VALIDITY_TYPES,
  isValidIsoDate,
  calculateExpiryDate,
  daysBetweenIso,
  evaluateMemberValidity,
  createMembershipValidityService,
};
