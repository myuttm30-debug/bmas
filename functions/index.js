"use strict";

const { onRequest } = require("firebase-functions/v2/https");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const { defineSecret } = require("firebase-functions/params");
const { initializeApp, getApps } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const bcrypt = require("bcryptjs");
const { DEFAULT_DATABASE_ID, HttpError, createAuthService } = require("./src/authCore");
const { createNotificationService } = require("./src/notifications");
const { createPaymentService, isCallerSuperAdmin } = require("./src/payments");
const { createGoogleMemberAuthService } = require("./src/googleMemberAuth");
const { createMembershipValidityService } = require("./src/membershipValidity");

const adminBootstrapUsername = defineSecret("ADMIN_BOOTSTRAP_USERNAME");
const adminBootstrapPassword = defineSecret("ADMIN_BOOTSTRAP_PASSWORD");

const app = getApps().length ? getApps()[0] : initializeApp();
const databaseId = process.env.FIRESTORE_DATABASE_ID || DEFAULT_DATABASE_ID;
const db = getFirestore(app, databaseId);
const auth = getAuth(app);
const messaging = getMessaging(app);

const authService = createAuthService({
  db,
  auth,
  hasher: {
    hash: (plain, rounds) => bcrypt.hash(plain, rounds),
    compare: (plain, hash) => bcrypt.compare(plain, hash),
  },
  serverTimestamp: () => FieldValue.serverTimestamp(),
  getBootstrapAdminUsername: () => adminBootstrapUsername.value() || process.env.ADMIN_BOOTSTRAP_USERNAME || "",
  getBootstrapAdminPassword: () => adminBootstrapPassword.value() || process.env.ADMIN_BOOTSTRAP_PASSWORD || "",
  getBootstrapAdminName: () => process.env.ADMIN_BOOTSTRAP_NAME || "",
});

const notificationService = createNotificationService({
  db,
  messaging,
  serverTimestamp: () => FieldValue.serverTimestamp(),
});

const paymentService = createPaymentService({
  db,
  auth,
  notificationService,
  serverTimestamp: () => FieldValue.serverTimestamp(),
});

const membershipValidityService = createMembershipValidityService({
  db,
  auth,
  serverTimestamp: () => FieldValue.serverTimestamp(),
});

const googleMemberAuthService = createGoogleMemberAuthService({
  db,
  auth,
  serverTimestamp: () => FieldValue.serverTimestamp(),
  backfillMemberUserId: (memberDocId, newUserId) =>
    backfillMemberUserIdForLinkedAccount(memberDocId, newUserId),
});

function sendJson(res, status, payload) {
  res.status(status).set("Content-Type", "application/json; charset=utf-8").send(JSON.stringify(payload));
}

function getClientIp(req) {
  const fwd = req.headers["x-forwarded-for"];
  if (typeof fwd === "string" && fwd.trim()) {
    return fwd.split(",")[0].trim();
  }
  return req.ip || "unknown";
}

function getRequestBaseUrl(req) {
  const host = req.headers["x-forwarded-host"] || req.headers.host || "";
  const proto = req.headers["x-forwarded-proto"] || "https";
  return host ? `${proto}://${host}` : "";
}

exports.authApi = onRequest(
  {
    region: "asia-south1",
    secrets: [adminBootstrapUsername, adminBootstrapPassword],
    cors: true,
  },
  async (req, res) => {
    const rawPath = (req.path || "/").replace(/\/+$/, "") || "/";
    const body = req.body && typeof req.body === "object" ? req.body : {};
    const bearer = req.headers.authorization || "";
    const clientIp = getClientIp(req);

    try {
      if (req.method === "GET" && rawPath === "/health") {
        return sendJson(res, 200, { ok: true, service: "somiti-username-auth", databaseId });
      }

      if (rawPath.startsWith("/payments/webhook/")) {
        const providerParam = rawPath.slice("/payments/webhook/".length).split("/")[0];
        const result = await paymentService.handleGatewayWebhook(providerParam, req.query || {}, body);
        if (req.method === "GET") {
          const statusLabel = result.status === "SUCCESS" ? "সফল" : "ব্যর্থ / বাতিল";
          return res
            .status(200)
            .set("Content-Type", "text/html; charset=utf-8")
            .send(
              `<!DOCTYPE html><html><body style="font-family:sans-serif;text-align:center;padding:32px;background:#f5fbf8;color:#065f46;">` +
              `<h2>পেমেন্ট স্ট্যাটাস: ${statusLabel}</h2>` +
              `<p>আপনি এখন এই উইন্ডোটি বন্ধ করে অ্যাপে ফিরে যেতে পারেন।</p>` +
              `</body></html>`
            );
        }
        return sendJson(res, 200, result);
      }

      if (req.method !== "POST") {
        return sendJson(res, 405, { error: "অনুমোদিত নয় (Method Not Allowed)" });
      }

      switch (rawPath) {
        case "/auth/google-member-login": {
          const result = await googleMemberAuthService.verifyAndMatchGoogleMember(bearer);
          return sendJson(res, 200, result);
        }
        case "/auth/login": {
          const result = await authService.login({
            username: body.username,
            password: body.password,
            loginRole: body.loginRole,
            clientIp,
          });
          return sendJson(res, 200, result);
        }
        case "/auth/register-customer": {
          const result = await authService.registerCustomer({
            fullName: body.fullName,
            username: body.username,
            address: body.address,
            password: body.password,
            confirmPassword: body.confirmPassword,
            clientIp,
          });
          return sendJson(res, 201, result);
        }
        case "/auth/forgot-password-request": {
          const result = await authService.submitPasswordResetRequest({
            username: body.username,
            fullName: body.fullName,
            identityNote: body.identityNote || "",
            clientIp,
          });
          return sendJson(res, 201, result);
        }
        case "/auth/change-password": {
          const result = await authService.changeOwnPassword(bearer, body);
          return sendJson(res, 200, result);
        }
        case "/admin/create-member": {
          const result = await authService.createMember(bearer, body);
          return sendJson(res, 201, result);
        }
        case "/admin/update-member-username": {
          const result = await authService.updateMemberUsername(bearer, body);
          return sendJson(res, 200, result);
        }
        case "/admin/approve-application": {
          const result = await authService.approveApplication(bearer, body);
          return sendJson(res, 200, result);
        }
        case "/admin/reject-application": {
          const result = await authService.rejectApplication(bearer, body);
          return sendJson(res, 200, result);
        }
        case "/admin/reset-member-password": {
          const result = await authService.resetMemberPassword(bearer, body);
          return sendJson(res, 200, result);
        }
        case "/admin/reject-password-reset": {
          const result = await authService.rejectPasswordResetRequest(bearer, body);
          return sendJson(res, 200, result);
        }
        case "/admin/set-member-login-access": {
          const result = await authService.setMemberLoginAccess(bearer, body);
          return sendJson(res, 200, result);
        }
        case "/admin/delete-member-auth": {
          const result = await authService.deleteMemberAuth(bearer, body);
          return sendJson(res, 200, result);
        }
        case "/admin/members/verify-expiry": {
          const result = await membershipValidityService.adminVerifyMemberValidity(bearer, body);
          return sendJson(res, 200, result);
        }
        case "/admin/members/update-validity": {
          const result = await membershipValidityService.adminUpdateOrRenewMembership(bearer, body);
          return sendJson(res, 200, result);
        }
        case "/payments/gateway-status": {
          const result = await paymentService.getGatewayStatus(bearer);
          return sendJson(res, 200, result);
        }
        case "/payments/payable-summary": {
          const result = await paymentService.getPayableSummary(bearer, body);
          return sendJson(res, 200, result);
        }
        case "/payments/initiate": {
          const result = await paymentService.initiatePayment(bearer, body, getRequestBaseUrl(req));
          return sendJson(res, 201, result);
        }
        case "/payments/verify": {
          const result = await paymentService.verifyPayment(bearer, body);
          return sendJson(res, 200, result);
        }
        case "/payments/admin-review": {
          const result = await paymentService.adminReviewPayment(bearer, body);
          return sendJson(res, 200, result);
        }
        case "/notifications/admin-test": {
          const rawToken = (bearer.startsWith("Bearer ") ? bearer.slice(7) : bearer).trim();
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
            throw new HttpError(403, "শুধুমাত্র সুপার এডমিন টেস্ট পুশ পাঠাতে পারবেন।", "forbidden");
          }
          const result = await notificationService.dispatchAdminNotification({
            eventKey: `admin_test_${Date.now()}`,
            prefKey: "",
            category: "TEST_PUSH",
            title: "টেস্ট অ্যাডমিন নোটিফিকেশন সফল",
            body: "রিয়েল-টাইম FCM মোবাইল পুশ নোটিফিকেশন সক্রিয়ভাবে কাজ করছে।",
            targetType: "ADMIN_NOTIFICATIONS",
            targetId: "",
            actorName: "সিস্টেম টেস্ট",
            allowDuplicate: true,
          });
          return sendJson(res, 200, { ok: true, ...result });
        }
        case "/notifications/admin-transaction-alert": {
          const rawToken = (bearer.startsWith("Bearer ") ? bearer.slice(7) : bearer).trim();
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
            throw new HttpError(403, "শুধুমাত্র সুপার এডমিন এই নোটিফিকেশন সিঙ্ক করতে পারবেন।", "forbidden");
          }
          const txType = String(body.transactionType || "SAVINGS_DEPOSIT").toUpperCase();
          const entityDocId = String(body.entityDocId || body.transactionId || "").trim();
          const txId = String(body.transactionId || entityDocId).trim();
          if (!entityDocId || !txId) {
            throw new HttpError(400, "Transaction ID প্রয়োজন।", "missing_transaction_id");
          }
          const memberName = String(body.memberName || "সদস্য").trim() || "সদস্য";
          const memberCode = String(body.memberCode || "").trim();
          const amount = Number(body.amount || 0);
          const dateTime = String(body.dateTimeText || "").trim();
          const allowDup = Boolean(body.forceRetry === true);
          const isLoan = txType === "LOAN";
          const isWithdrawal = txType === "SAVINGS_WITHDRAWAL" || txType === "WITHDRAWAL";
          const typeLabel = isLoan ? "ঋণ" : (isWithdrawal ? "উত্তোলন" : "সঞ্চয় জমা");
          const eventKey = isLoan ? `loan_created_${entityDocId}` : `savings_tx_${entityDocId}`;
          const memberPart = memberCode ? `${memberName} (${memberCode})` : memberName;

          const result = await notificationService.dispatchAdminNotification({
            eventKey,
            prefKey: isLoan ? "loanApplication" : (isWithdrawal ? "savingsWithdrawal" : "savingsDeposit"),
            category: isLoan ? "LOAN_APPLICATION" : (isWithdrawal ? "SAVINGS_WITHDRAWAL" : "SAVINGS_DEPOSIT"),
            title: isLoan ? "নতুন ঋণ লেনদেন" : (isWithdrawal ? "নতুন সঞ্চয় উত্তোলন" : "নতুন সঞ্চয় জমা"),
            body: `সদস্য: ${memberPart} • ধরন: ${typeLabel} • পরিমাণ: ৳${Math.round(amount).toLocaleString("en-US")} • TX: ${txId}${dateTime ? ` • সময়: ${dateTime}` : ""}`,
            targetType: isLoan ? "LOAN" : "SAVINGS",
            targetId: entityDocId,
            actorName: memberName,
            amount,
            allowDuplicate: allowDup,
            extraData: {
              transactionId: txId,
              memberCode,
              transactionType: txType,
              dateTime,
            },
          });
          return sendJson(res, 200, { ok: true, ...result });
        }
        default:
          return sendJson(res, 404, { error: "সার্ভিস এন্ডপয়েন্ট পাওয়া যায়নি।" });
      }
    } catch (err) {
      if (err instanceof HttpError) {
        return sendJson(res, err.status, { error: err.message, code: err.code });
      }
      console.error("Backend API error:", err);
      return sendJson(res, 500, { error: "সার্ভারে অপ্রত্যাশিত ত্রুটি হয়েছে। পরে আবার চেষ্টা করুন।" });
    }
  }
);

exports.onSavingsTransactionCreatedTrigger = onDocumentCreated(
  { document: "savings_transactions/{docId}", database: databaseId, region: "asia-south1" },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    await notificationService.handleSavingsTransactionCreated(event.params.docId, snap.data());
  }
);

exports.onLoanCreatedTrigger = onDocumentCreated(
  { document: "loans/{docId}", database: databaseId, region: "asia-south1" },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    await notificationService.handleLoanCreated(event.params.docId, snap.data());
  }
);

exports.onMediaCommentCreatedTrigger = onDocumentCreated(
  { document: "media_comments/{docId}", database: databaseId, region: "asia-south1" },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    await notificationService.handleMediaCommentCreated(event.params.docId, snap.data());
  }
);

exports.onMemberApplicationCreatedTrigger = onDocumentCreated(
  { document: "member_applications/{docId}", database: databaseId, region: "asia-south1" },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    await notificationService.handleMemberApplicationCreated(event.params.docId, snap.data());
  }
);

exports.onPaymentCreatedTrigger = onDocumentCreated(
  { document: "payment_transactions/{docId}", database: databaseId, region: "asia-south1" },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    await notificationService.handlePaymentCreated(event.params.docId, snap.data());
  }
);

exports.onPaymentUpdatedTrigger = onDocumentUpdated(
  { document: "payment_transactions/{docId}", database: databaseId, region: "asia-south1" },
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    if (!after) return;
    if ((!before || before.status !== "SUCCESS") && after.status === "SUCCESS") {
      await notificationService.handlePaymentSucceeded(event.params.docId, after);
    }
  }
);

exports.onMemberRequestCreatedTrigger = onDocumentCreated(
  { document: "member_requests/{docId}", database: databaseId, region: "asia-south1" },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    await notificationService.handleMemberRequestCreated(event.params.docId, snap.data());
  }
);

exports.onPasswordResetCreatedTrigger = onDocumentCreated(
  { document: "password_reset_requests/{docId}", database: databaseId, region: "asia-south1" },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    await notificationService.handlePasswordResetCreated(event.params.docId, snap.data());
  }
);

exports.onFdrOfferInterestCreatedTrigger = onDocumentCreated(
  { document: "fdr_offer_interests/{docId}", database: databaseId, region: "asia-south1" },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    await notificationService.handleFdrOfferInterestCreated(event.params.docId, snap.data());
  }
);

exports.onDirectMessageCreatedTrigger = onDocumentCreated(
  { document: "direct_messages/{docId}", database: databaseId, region: "asia-south1" },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    await notificationService.handleDirectMessageCreated(event.params.docId, snap.data());
  }
);

exports.onCallSessionCreatedTrigger = onDocumentCreated(
  { document: "call_sessions/{docId}", database: databaseId, region: "asia-south1" },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    await notificationService.handleCallSessionCreated(event.params.docId, snap.data());
  }
);

exports.onCallSessionUpdatedTrigger = onDocumentUpdated(
  { document: "call_sessions/{docId}", database: databaseId, region: "asia-south1" },
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    if (!before || !after) return;
    await notificationService.handleCallSessionUpdated(event.params.docId, before, after);
  }
);

async function backfillMemberUserIdForLinkedAccount(memberDocId, newUserId) {
  const cleanMemberId = String(memberDocId || "").trim();
  const cleanUid = String(newUserId || "").trim();
  if (!cleanMemberId || !cleanUid) return 0;

  const memberFieldCollections = [
    "savings_transactions",
    "loans",
    "loan_repayments",
    "fdr_accounts",
    "fdr_offer_interests",
    "nominees",
    "e_receipts",
    "fine_payments",
    "financial_adjustments",
    "payment_transactions",
    "member_requests",
    "direct_threads",
    "direct_messages",
    "call_sessions",
  ];
  const recipientFieldCollections = [
    "user_notifications",
    "message_delivery_status",
  ];

  const pendingRefs = [];
  for (const col of memberFieldCollections) {
    const snap = await db.collection(col).where("memberId", "==", cleanMemberId).get();
    snap.docs.forEach((doc) => {
      if (String(doc.get("memberUserId") || "").trim() !== cleanUid) {
        pendingRefs.push({ ref: doc.ref, field: "memberUserId" });
      }
    });
  }
  for (const col of recipientFieldCollections) {
    const snap = await db.collection(col).where("recipientMemberId", "==", cleanMemberId).get();
    snap.docs.forEach((doc) => {
      if (String(doc.get("recipientUserId") || "").trim() !== cleanUid) {
        pendingRefs.push({ ref: doc.ref, field: "recipientUserId" });
      }
    });
  }

  let updatedCount = 0;
  for (let i = 0; i < pendingRefs.length; i += 400) {
    const chunk = pendingRefs.slice(i, i + 400);
    const batch = db.batch();
    chunk.forEach(({ ref, field }) => {
      batch.update(ref, { [field]: cleanUid, updatedAt: FieldValue.serverTimestamp() });
    });
    await batch.commit();
    updatedCount += chunk.length;
  }
  return updatedCount;
}

exports.onMemberUpdatedTrigger = onDocumentUpdated(
  { document: "members/{docId}", database: databaseId, region: "asia-south1" },
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    if (!before || !after) return;

    const prevUid = String(before.userId || "").trim();
    const nextUid = String(after.userId || "").trim();
    if (nextUid && nextUid !== prevUid) {
      await backfillMemberUserIdForLinkedAccount(event.params.docId, nextUid).catch((err) => {
        console.error("Failed to backfill memberUserId on account claim:", err);
      });
    }

    await notificationService.handleMemberProfileUpdated(event.params.docId, before, after);
  }
);

exports.syncExpiredMembershipsScheduled = onSchedule(
  {
    schedule: "5 0 * * *",
    timeZone: "Asia/Dhaka",
    region: "asia-south1",
  },
  async () => {
    await membershipValidityService.syncExpiredMemberships({
      actorUid: "SYSTEM_SCHEDULER",
      actorName: "দৈনিক স্বয়ংক্রিয় মেয়াদ যাচাই",
    });
  }
);
