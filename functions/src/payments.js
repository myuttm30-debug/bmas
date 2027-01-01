"use strict";

const { HttpError } = require("./authCore");
const { sanitizeSafeText, validateBangladeshPhone, normalizeBangladeshPhone } = require("./validation");
const { formatBdCurrency, getTodayDateKey } = require("./notifications");

const VALID_PROVIDERS = ["BKASH", "NAGAD", "ROCKET", "BANK"];
const VALID_FLOW_TYPES = ["AUTO", "MANUAL"];
const PRIMARY_SUPER_ADMIN_EMAIL = "ahadsiren@gmail.com";
const REVOKED_LEGACY_ADMIN_EMAIL = "myuttm3.0@gmail.com";

async function isCallerSuperAdmin(db, decoded) {
  if (!decoded || !decoded.uid) return false;
  if (decoded.mustChangePassword === true) return false;
  const tokenEmail = String(decoded.email || "").trim().toLowerCase();
  if (tokenEmail === REVOKED_LEGACY_ADMIN_EMAIL) return false;
  if (decoded.role === "SUPER_ADMIN") return true;
  if (decoded.email_verified === true && tokenEmail === PRIMARY_SUPER_ADMIN_EMAIL) return true;
  const [credSnap, adminSnap] = await Promise.all([
    db.collection("auth_credentials").doc(decoded.uid).get(),
    db.collection("admins").doc(decoded.uid).get(),
  ]);
  if (credSnap.exists && credSnap.get("role") === "SUPER_ADMIN") {
    const credEmail = String(credSnap.get("email") || "").trim().toLowerCase();
    if (credEmail !== REVOKED_LEGACY_ADMIN_EMAIL) return true;
  }
  if (adminSnap.exists) {
    const adminEmail = String(adminSnap.get("email") || "").trim().toLowerCase();
    if (adminEmail !== REVOKED_LEGACY_ADMIN_EMAIL) return true;
  }
  return false;
}

function round2(value) {
  const num = Number(value || 0);
  if (!Number.isFinite(num)) return 0;
  return Math.round((num + Number.EPSILON) * 100) / 100;
}

function generatePaymentId(nowMs = Date.now()) {
  const rand = Math.floor(1000 + Math.random() * 9000);
  return `PAY-${nowMs}-${rand}`;
}

function generateSavingsTxId(nowMs = Date.now()) {
  const rand = Math.floor(100 + Math.random() * 900);
  return `SAV-${nowMs}-${rand}`;
}

function generateLoanRepaymentId(nowMs = Date.now()) {
  const rand = Math.floor(100 + Math.random() * 900);
  return `LPY-${nowMs}-${rand}`;
}

function generateFinePaymentId(nowMs = Date.now()) {
  const rand = Math.floor(100 + Math.random() * 900);
  return `FIN-${nowMs}-${rand}`;
}

function generateReceiptNumber(nowMs = Date.now()) {
  const d = new Date(nowMs);
  const ymd = d.toISOString().slice(0, 10).replace(/-/g, "");
  const rand = Math.floor(10000 + Math.random() * 90000);
  return `RCP-${ymd}-${rand}`;
}

const LOAN_PRIORITY = {
  OVERDUE: 0,
  ACTIVE: 1,
  APPROVED: 2,
};

function computeMemberPayableBreakdown({ member = {}, loans = [] }) {
  // Never treat member.totalSavings (accumulated savings balance) as a payable due.
  const configuredSavingsDue = round2(Math.max(0, Number(member?.scheduledSavingsDue || 0)));
  const configuredFineDue = round2(Math.max(0, Number(member?.pendingFineAmount || 0)));
  const fineReason = sanitizeSafeText(member?.fineReason || "", 200);

  const eligibleLoans = (Array.isArray(loans) ? loans : [])
    .map((loan) => {
      const status = String(loan?.status || "").trim().toUpperCase();
      const totalPayable = Number(loan?.totalPayable || 0);
      const paidAmount = Number(loan?.paidAmount || 0);
      const rawRemaining =
        loan?.remainingBalance != null
          ? Number(loan.remainingBalance)
          : Math.max(0, totalPayable - paidAmount);
      const remaining = round2(Math.max(0, rawRemaining));
      return {
        ...loan,
        _status: status,
        _rank: Object.prototype.hasOwnProperty.call(LOAN_PRIORITY, status) ? LOAN_PRIORITY[status] : 99,
        _remaining: remaining,
      };
    })
    .filter((l) => l._rank < 99 && l._remaining > 0.01)
    .sort((a, b) => {
      if (a._rank !== b._rank) return a._rank - b._rank;
      return String(a.loanCode || a.id || "").localeCompare(String(b.loanCode || b.id || ""));
    });

  const primaryLoan = eligibleLoans.length > 0 ? eligibleLoans[0] : null;
  const rawMonthly = primaryLoan ? round2(Math.max(0, Number(primaryLoan.monthlyInstallment || 0))) : 0;
  const configuredLoanDue = primaryLoan
    ? round2(Math.min(rawMonthly > 0 ? rawMonthly : primaryLoan._remaining, primaryLoan._remaining))
    : 0;

  const specialPayableEnabled = member?.specialPayableEnabled === true;
  const specialPayableAmount = round2(Math.max(0, Number(member?.specialPayableAmount || 0)));

  let savingsDue;
  let loanDue;
  let fineDue;
  let totalPayable;

  if (specialPayableEnabled) {
    totalPayable = specialPayableAmount;
    fineDue = round2(Math.min(totalPayable, configuredFineDue));
    const afterFine = round2(Math.max(0, totalPayable - fineDue));
    loanDue = round2(Math.min(afterFine, configuredLoanDue));
    savingsDue = round2(Math.max(0, totalPayable - fineDue - loanDue));
  } else {
    savingsDue = configuredSavingsDue;
    loanDue = configuredLoanDue;
    fineDue = configuredFineDue;
    totalPayable = round2(savingsDue + loanDue + fineDue);
  }

  return {
    savingsDue,
    configuredSavingsDue,
    loanDue,
    configuredLoanDue,
    fineDue,
    configuredFineDue,
    fineReason,
    specialPayableEnabled,
    specialPayableAmount,
    totalPayable,
    hasPayableDue: totalPayable > 0,
    targetLoanId: loanDue > 0 && primaryLoan ? String(primaryLoan.id || primaryLoan.docId || "") : "",
    targetLoanCode: loanDue > 0 && primaryLoan ? String(primaryLoan.loanCode || "") : "",
    targetLoanRemaining: primaryLoan ? primaryLoan._remaining : 0,
  };
}

function normalizeTxIdKey(provider, txId) {
  const cleanProvider = String(provider || "ONLINE").trim().toUpperCase().replace(/[^\w]/g, "");
  const cleanTx = String(txId || "").trim().toUpperCase().replace(/[^A-Z0-9._-]/g, "_");
  return `${cleanProvider}_${cleanTx}`.slice(0, 140);
}

function getGatewayEnvConfig(env = process.env) {
  const bkashBaseUrl = String(env.BKASH_BASE_URL || "").trim();
  const bkashAppKey = String(env.BKASH_APP_KEY || "").trim();
  const bkashAppSecret = String(env.BKASH_APP_SECRET || "").trim();
  const bkashUsername = String(env.BKASH_USERNAME || "").trim();
  const bkashPassword = String(env.BKASH_PASSWORD || "").trim();

  const sslStoreId = String(env.SSLCOMMERZ_STORE_ID || "").trim();
  const sslStorePass = String(env.SSLCOMMERZ_STORE_PASS || "").trim();
  const sslSandbox = String(env.SSLCOMMERZ_SANDBOX || "true").trim().toLowerCase() !== "false";

  const bkashDirectConfigured = Boolean(
    bkashBaseUrl && bkashAppKey && bkashAppSecret && bkashUsername && bkashPassword
  );
  const sslcommerzConfigured = Boolean(sslStoreId && sslStorePass);

  return {
    bkashDirectConfigured,
    sslcommerzConfigured,
    bkash: {
      baseUrl: bkashBaseUrl.replace(/\/+$/, ""),
      appKey: bkashAppKey,
      appSecret: bkashAppSecret,
      username: bkashUsername,
      password: bkashPassword,
    },
    sslcommerz: {
      storeId: sslStoreId,
      storePass: sslStorePass,
      baseUrl: sslSandbox
        ? "https://sandbox.sslcommerz.com"
        : "https://securepay.sslcommerz.com",
    },
    publicCallbackBaseUrl: String(env.PAYMENT_CALLBACK_BASE_URL || "").trim().replace(/\/+$/, ""),
  };
}

function createPaymentService({
  db,
  auth,
  notificationService,
  serverTimestamp,
  fetchImpl = (...args) => globalThis.fetch(...args),
  nowProvider = () => Date.now(),
  getEnv = () => process.env,
}) {
  const paymentsCol = () => db.collection("payment_transactions");
  const usedTxCol = () => db.collection("used_payment_tx_ids");
  const savingsCol = () => db.collection("savings_transactions");
  const loansCol = () => db.collection("loans");
  const loanRepaymentsCol = () => db.collection("loan_repayments");
  const finePaymentsCol = () => db.collection("fine_payments");
  const receiptsCol = () => db.collection("e_receipts");
  const membersCol = () => db.collection("members");
  const credentialsCol = () => db.collection("auth_credentials");
  const adminsCol = () => db.collection("admins");
  const settingsDoc = () => db.collection("society_settings").doc("general");
  const activityLogsCol = () => db.collection("activity_logs");

  async function requireVerifiedUser(bearerToken) {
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
      throw new HttpError(401, "সেশন মেয়াদোত্তীর্ণ হয়েছে। পুনরায় লগইন করুন।", "invalid_token");
    }
  }

  async function requireSuperAdmin(bearerToken) {
    const decoded = await requireVerifiedUser(bearerToken);
    const isAdmin = await isCallerSuperAdmin(db, decoded);
    if (!isAdmin) {
      throw new HttpError(403, "এই কাজের অনুমতি শুধুমাত্র সুপার এডমিনের রয়েছে।", "forbidden");
    }
    return decoded;
  }

  async function resolveMemberForCaller(uid, requestedMemberId = "") {
    const cleanReqId = String(requestedMemberId || "").trim();
    if (cleanReqId) {
      const mSnap = await membersCol().doc(cleanReqId).get();
      if (mSnap.exists) {
        return { docId: mSnap.id, data: mSnap.data() };
      }
    }
    const directSnap = await membersCol().doc(uid).get();
    if (directSnap.exists) {
      return { docId: directSnap.id, data: directSnap.data() };
    }
    const byUserSnap = await membersCol().where("userId", "==", uid).limit(1).get();
    if (!byUserSnap.empty) {
      const d = byUserSnap.docs[0];
      return { docId: d.id, data: d.data() };
    }
    throw new HttpError(404, "সদস্য প্রোফাইল খুঁজে পাওয়া যায়নি।", "member_not_found");
  }

  async function loadMemberLoans(memberId, memberUserId) {
    const seen = new Map();
    if (memberId) {
      const byMemberSnap = await loansCol().where("memberId", "==", memberId).get();
      byMemberSnap.docs.forEach((d) => seen.set(d.id, { id: d.id, ...d.data() }));
    }
    if (memberUserId && memberUserId !== memberId) {
      const byUserSnap = await loansCol().where("memberUserId", "==", memberUserId).get();
      byUserSnap.docs.forEach((d) => {
        if (!seen.has(d.id)) seen.set(d.id, { id: d.id, ...d.data() });
      });
    }
    return Array.from(seen.values());
  }

  async function getGatewayStatus(bearerToken) {
    await requireVerifiedUser(bearerToken);
    const cfg = getGatewayEnvConfig(getEnv());
    return {
      ok: true,
      bkashDirectConfigured: cfg.bkashDirectConfigured,
      sslcommerzConfigured: cfg.sslcommerzConfigured,
      nagadDirectConfigured: false,
      rocketDirectConfigured: false,
      autoGatewayProviders: [
        ...(cfg.bkashDirectConfigured || cfg.sslcommerzConfigured ? ["BKASH"] : []),
        ...(cfg.sslcommerzConfigured ? ["NAGAD", "ROCKET", "BANK"] : []),
      ],
    };
  }

  async function getPayableSummary(bearerToken, body = {}) {
    const decoded = await requireVerifiedUser(bearerToken);
    const { docId: memberId, data: member } = await resolveMemberForCaller(decoded.uid, body.memberId);
    if (
      member.userId &&
      member.userId !== decoded.uid &&
      memberId !== decoded.uid &&
      decoded.role !== "SUPER_ADMIN"
    ) {
      throw new HttpError(403, "অন্য সদস্যের প্রদেয় তথ্য দেখার অনুমতি নেই।", "forbidden");
    }
    const loans = await loadMemberLoans(memberId, String(member.userId || decoded.uid));
    const breakdown = computeMemberPayableBreakdown({ member, loans });
    return {
      ok: true,
      memberId,
      memberCode: String(member.memberCode || ""),
      memberName: String(member.name || ""),
      ...breakdown,
    };
  }

  async function initiateBkashGateway({ cfg, paymentId, amount, memberPhone, callbackBaseUrl }) {
    const tokenRes = await fetchImpl(`${cfg.bkash.baseUrl}/tokenized/checkout/token/grant`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Accept: "application/json",
        username: cfg.bkash.username,
        password: cfg.bkash.password,
      },
      body: JSON.stringify({
        app_key: cfg.bkash.appKey,
        app_secret: cfg.bkash.appSecret,
      }),
    });
    const tokenJson = await tokenRes.json().catch(() => ({}));
    if (!tokenRes.ok || !tokenJson.id_token) {
      throw new HttpError(502, tokenJson.statusMessage || "bKash গেটওয়ে টোকেন পাওয়া যায়নি।", "gateway_token_error");
    }

    const callbackUrl = `${callbackBaseUrl || "https://asthasomiti.app"}/payments/webhook/bkash?paymentId=${encodeURIComponent(paymentId)}`;
    const createRes = await fetchImpl(`${cfg.bkash.baseUrl}/tokenized/checkout/create`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Accept: "application/json",
        Authorization: tokenJson.id_token,
        "X-APP-Key": cfg.bkash.appKey,
      },
      body: JSON.stringify({
        mode: "0011",
        payerReference: memberPhone || paymentId,
        callbackURL: callbackUrl,
        amount: Number(amount).toFixed(2),
        currency: "BDT",
        intent: "sale",
        merchantInvoiceNumber: paymentId,
      }),
    });
    const createJson = await createRes.json().catch(() => ({}));
    if (!createRes.ok || !createJson.bkashURL || !createJson.paymentID) {
      throw new HttpError(
        502,
        createJson.statusMessage || "bKash পেমেন্ট সেশন তৈরি করা যায়নি।",
        "gateway_create_error"
      );
    }

    return {
      gatewaySessionId: String(createJson.paymentID),
      checkoutUrl: String(createJson.bkashURL),
      gatewayProvider: "BKASH_DIRECT",
    };
  }

  async function verifyBkashWithServer({ cfg, gatewaySessionId }) {
    const tokenRes = await fetchImpl(`${cfg.bkash.baseUrl}/tokenized/checkout/token/grant`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Accept: "application/json",
        username: cfg.bkash.username,
        password: cfg.bkash.password,
      },
      body: JSON.stringify({
        app_key: cfg.bkash.appKey,
        app_secret: cfg.bkash.appSecret,
      }),
    });
    const tokenJson = await tokenRes.json().catch(() => ({}));
    if (!tokenRes.ok || !tokenJson.id_token) {
      throw new HttpError(502, "bKash যাচাই টোকেন পাওয়া যায়নি।", "gateway_verify_token_error");
    }

    const execRes = await fetchImpl(`${cfg.bkash.baseUrl}/tokenized/checkout/execute`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Accept: "application/json",
        Authorization: tokenJson.id_token,
        "X-APP-Key": cfg.bkash.appKey,
      },
      body: JSON.stringify({ paymentID: gatewaySessionId }),
    });
    const execJson = await execRes.json().catch(() => ({}));
    if (execJson && execJson.transactionStatus === "Completed" && execJson.trxID) {
      return {
        verified: true,
        status: "SUCCESS",
        trxId: String(execJson.trxID),
        amount: Number(execJson.amount || 0),
        reason: "",
      };
    }

    const qRes = await fetchImpl(`${cfg.bkash.baseUrl}/tokenized/checkout/payment/status`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Accept: "application/json",
        Authorization: tokenJson.id_token,
        "X-APP-Key": cfg.bkash.appKey,
      },
      body: JSON.stringify({ paymentID: gatewaySessionId }),
    });
    const qJson = await qRes.json().catch(() => ({}));
    if (qJson && qJson.transactionStatus === "Completed" && qJson.trxID) {
      return {
        verified: true,
        status: "SUCCESS",
        trxId: String(qJson.trxID),
        amount: Number(qJson.amount || 0),
        reason: "",
      };
    }
    const txStatus = String(qJson.transactionStatus || execJson.transactionStatus || "").toUpperCase();
    return {
      verified: false,
      status: txStatus === "CANCELLED" ? "CANCELLED" : "FAILED",
      trxId: "",
      amount: 0,
      reason: qJson.statusMessage || execJson.statusMessage || "bKash পেমেন্ট সম্পন্ন হয়নি।",
    };
  }

  async function initiateSslCommerzGateway({
    cfg,
    paymentId,
    amount,
    member,
    provider,
    callbackBaseUrl,
  }) {
    const baseCallback = callbackBaseUrl || "https://asthasomiti.app";
    const form = new URLSearchParams({
      store_id: cfg.sslcommerz.storeId,
      store_passwd: cfg.sslcommerz.storePass,
      total_amount: Number(amount).toFixed(2),
      currency: "BDT",
      tran_id: paymentId,
      success_url: `${baseCallback}/payments/webhook/sslcommerz?status=SUCCESS&paymentId=${encodeURIComponent(paymentId)}`,
      fail_url: `${baseCallback}/payments/webhook/sslcommerz?status=FAILED&paymentId=${encodeURIComponent(paymentId)}`,
      cancel_url: `${baseCallback}/payments/webhook/sslcommerz?status=CANCELLED&paymentId=${encodeURIComponent(paymentId)}`,
      ipn_url: `${baseCallback}/payments/webhook/sslcommerz`,
      product_name: `Somiti Savings Deposit (${provider})`,
      product_category: "Savings",
      product_profile: "general",
      cus_name: String(member.name || "Somiti Member"),
      cus_email: String(member.email || "member@asthasomiti.app"),
      cus_add1: String(member.address || "Dhaka"),
      cus_city: "Dhaka",
      cus_country: "Bangladesh",
      cus_phone: String(member.phone || "01700000000"),
      shipping_method: "NO",
      num_of_item: "1",
    });

    const initRes = await fetchImpl(`${cfg.sslcommerz.baseUrl}/gwprocess/v4/api.php`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: form.toString(),
    });
    const initJson = await initRes.json().catch(() => ({}));
    if (!initRes.ok || initJson.status !== "SUCCESS" || !initJson.GatewayPageURL) {
      throw new HttpError(
        502,
        initJson.failedreason || "অনলাইন পেমেন্ট গেটওয়ে সেশন তৈরি করা যায়নি।",
        "ssl_init_error"
      );
    }

    return {
      gatewaySessionId: String(initJson.sessionkey || paymentId),
      checkoutUrl: String(initJson.GatewayPageURL),
      gatewayProvider: "SSLCOMMERZ",
    };
  }

  async function verifySslCommerzWithServer({ cfg, valId, expectedAmount }) {
    if (!valId) {
      return { verified: false, status: "FAILED", trxId: "", amount: 0, reason: "Validation ID অনুপস্থিত।" };
    }
    const url =
      `${cfg.sslcommerz.baseUrl}/validator/api/validationserverAPI.php` +
      `?val_id=${encodeURIComponent(valId)}` +
      `&store_id=${encodeURIComponent(cfg.sslcommerz.storeId)}` +
      `&store_passwd=${encodeURIComponent(cfg.sslcommerz.storePass)}` +
      `&format=json`;
    const res = await fetchImpl(url, { method: "GET" });
    const data = await res.json().catch(() => ({}));
    const validStatuses = ["VALID", "VALIDATED"];
    const paidAmount = Number(data.amount || data.currency_amount || 0);
    if (res.ok && validStatuses.includes(String(data.status || "").toUpperCase())) {
      if (Math.abs(paidAmount - Number(expectedAmount || 0)) > 1) {
        return {
          verified: false,
          status: "FAILED",
          trxId: String(data.bank_tran_id || valId),
          amount: paidAmount,
          reason: "পেমেন্টের টাকার পরিমাণ সঠিক নয়।",
        };
      }
      return {
        verified: true,
        status: "SUCCESS",
        trxId: String(data.bank_tran_id || data.tran_id || valId),
        amount: paidAmount,
        reason: "",
      };
    }
    return {
      verified: false,
      status: "FAILED",
      trxId: "",
      amount: paidAmount,
      reason: data.error || "পেমেন্ট গেটওয়ে থেকে অনুমোদন পাওয়া যায়নি।",
    };
  }

  async function settlePaymentAtomically({
    paymentId,
    verifiedTxId,
    gatewayValidationId = "",
    reviewedBy = "SYSTEM_GATEWAY",
    reviewedByName = "অটোমেটিক গেটওয়ে",
  }) {
    const nowMs = nowProvider();
    const nowTs = serverTimestamp();
    const cleanTxId = sanitizeSafeText(verifiedTxId, 100);
    if (!cleanTxId || cleanTxId.length < 4) {
      throw new HttpError(400, "বৈধ Transaction ID পাওয়া যায়নি।", "invalid_tx_id");
    }

    let resultPayload = null;
    await db.runTransaction(async (tx) => {
      // 1. All reads MUST happen before any writes
      const payRef = paymentsCol().doc(paymentId);
      const paySnap = await tx.get(payRef);
      if (!paySnap.exists) {
        throw new HttpError(404, "পেমেন্ট রেকর্ডটি পাওয়া যায়নি।", "payment_not_found");
      }
      const payData = paySnap.data();

      if (payData.status === "SUCCESS" && payData.credited === true) {
        resultPayload = {
          alreadyCredited: true,
          paymentId,
          status: "SUCCESS",
          receiptNumber: payData.receiptNumber || "",
          savingsTransactionId: payData.savingsTransactionId || "",
          loanRepaymentId: payData.loanRepaymentId || "",
          fineTransactionId: payData.fineTransactionId || "",
          amount: Number(payData.amount || 0),
          savingsAmount: Number(payData.savingsAmount || 0),
          loanRepaymentAmount: Number(payData.loanRepaymentAmount || 0),
          fineAmount: Number(payData.fineAmount || 0),
          memberUserId: payData.memberUserId || "",
          memberName: payData.memberName || "",
          provider: payData.provider || "",
          transactionId: payData.transactionId || cleanTxId,
        };
        return;
      }
      if (payData.status === "CANCELLED" || payData.status === "FAILED" || payData.status === "REFUNDED") {
        throw new HttpError(409, "বাতিল বা রিফান্ড হওয়া পেমেন্ট হিসাবে যুক্ত করা যাবে না।", "invalid_payment_state");
      }

      const txKey = normalizeTxIdKey(payData.provider, cleanTxId);
      const usedTxRef = usedTxCol().doc(txKey);
      const usedTxSnap = await tx.get(usedTxRef);
      if (usedTxSnap.exists && usedTxSnap.get("paymentId") !== paymentId) {
        throw new HttpError(
          409,
          "এই Transaction ID-টি ইতোমধ্যে অন্য একটি পেমেন্টে ব্যবহৃত হয়েছে। ডাবল এন্ট্রি অনুমোদিত নয়।",
          "duplicate_transaction_id"
        );
      }

      const memberDocId = String(payData.memberId || payData.memberUserId || "").trim();
      const memberRef = membersCol().doc(memberDocId);
      const memberSnap = await tx.get(memberRef);
      if (!memberSnap.exists) {
        throw new HttpError(404, "সংশ্লিষ্ট সদস্য প্রোফাইল খুঁজে পাওয়া যায়নি।", "member_not_found");
      }
      const member = memberSnap.data();

      const totalAmount = round2(Number(payData.amount || 0));
      if (!Number.isFinite(totalAmount) || totalAmount <= 0) {
        throw new HttpError(400, "অবৈধ পেমেন্ট পরিমাণ।", "invalid_amount");
      }

      const targetLoanId = String(payData.targetLoanId || "").trim();
      const intendedLoanRaw = round2(Math.max(0, Number(payData.loanRepaymentAmount || 0)));
      const targetLoanRef = intendedLoanRaw > 0 && targetLoanId ? loansCol().doc(targetLoanId) : null;
      const targetLoanSnap = targetLoanRef ? await tx.get(targetLoanRef) : null;

      // 2. Deterministic split allocation across fine -> loan -> savings
      const intendedFine = round2(Math.max(0, Number(payData.fineAmount || 0)));
      const hasExplicitSplit =
        payData.savingsAmount != null ||
        payData.loanRepaymentAmount != null ||
        payData.fineAmount != null;
      let intendedSavings = hasExplicitSplit
        ? round2(Math.max(0, Number(payData.savingsAmount || 0)))
        : totalAmount;

      if (Math.abs(intendedFine + intendedLoanRaw + intendedSavings - totalAmount) > 0.05) {
        intendedSavings = round2(Math.max(0, totalAmount - intendedFine - intendedLoanRaw));
      }

      let finalLoanCredit = 0;
      let leftoverLoanToSavings = intendedLoanRaw;
      let nextLoanPaid = 0;
      let nextLoanRemaining = 0;
      let nextLoanStatus = "";
      let targetLoanData = null;

      if (intendedLoanRaw > 0 && targetLoanSnap && targetLoanSnap.exists) {
        targetLoanData = targetLoanSnap.data();
        const curPaid = round2(Number(targetLoanData.paidAmount || 0));
        const loanTotalPayable = round2(Number(targetLoanData.totalPayable || 0));
        const curRemaining = round2(
          Math.max(
            0,
            targetLoanData.remainingBalance != null
              ? Number(targetLoanData.remainingBalance)
              : loanTotalPayable - curPaid
          )
        );
        finalLoanCredit = round2(Math.min(intendedLoanRaw, curRemaining));
        leftoverLoanToSavings = round2(Math.max(0, intendedLoanRaw - finalLoanCredit));
        nextLoanPaid = round2(curPaid + finalLoanCredit);
        nextLoanRemaining = round2(Math.max(0, curRemaining - finalLoanCredit));
        const prevStatus = String(targetLoanData.status || "ACTIVE").toUpperCase();
        nextLoanStatus = nextLoanRemaining <= 0.5 ? "COMPLETED" : prevStatus === "APPROVED" ? "ACTIVE" : prevStatus;
      }

      const finalFineCredit = intendedFine;
      const finalSavingsCredit = round2(intendedSavings + leftoverLoanToSavings);

      const receiptNumber = generateReceiptNumber(nowMs);
      const todayKey = getTodayDateKey(nowMs);
      const memberUserId = String(member.userId || payData.memberUserId || memberDocId);
      const memberName = String(member.name || payData.memberName || "");
      const memberCode = String(member.memberCode || payData.memberCode || "");

      let savingsTxId = "";
      let loanRepaymentId = "";
      let fineTransactionId = "";

      const currentSavings = round2(Number(member.totalSavings || 0));
      let newSavingsTotal = currentSavings;
      const memberUpdates = {
        updatedAt: nowTs,
      };

      // 3. Writes
      tx.set(usedTxRef, {
        paymentId,
        provider: payData.provider,
        transactionId: cleanTxId,
        memberId: memberDocId,
        amount: totalAmount,
        createdAt: nowTs,
      });

      if (finalSavingsCredit > 0) {
        savingsTxId = generateSavingsTxId(nowMs);
        newSavingsTotal = round2(currentSavings + finalSavingsCredit);
        const curScheduledDue = round2(Math.max(0, Number(member.scheduledSavingsDue || 0)));
        memberUpdates.totalSavings = newSavingsTotal;
        memberUpdates.scheduledSavingsDue = round2(Math.max(0, curScheduledDue - finalSavingsCredit));

        tx.set(savingsCol().doc(savingsTxId), {
          transactionCode: savingsTxId,
          memberId: memberDocId,
          memberUserId,
          memberName,
          memberCode,
          type: "DEPOSIT",
          amount: finalSavingsCredit,
          paymentMethod: String(payData.provider || "BKASH"),
          depositDate: todayKey,
          description: `অনলাইন সঞ্চয় জমা (${payData.provider}) • TX: ${cleanTxId}`.slice(0, 300),
          recordedBy: String(reviewedBy),
          recordedByName: String(reviewedByName || "অটোমেটিক গেটওয়ে").slice(0, 100),
          receiptNumber,
          paymentRecordId: paymentId,
          createdAt: nowTs,
          updatedAt: nowTs,
        });
      }

      if (finalLoanCredit > 0 && targetLoanSnap && targetLoanSnap.exists) {
        loanRepaymentId = generateLoanRepaymentId(nowMs);
        const curRepaid = round2(Number(member.totalLoanRepaid || 0));
        memberUpdates.totalLoanRepaid = round2(curRepaid + finalLoanCredit);

        tx.set(loanRepaymentsCol().doc(loanRepaymentId), {
          repaymentCode: loanRepaymentId,
          loanId: targetLoanSnap.id,
          memberId: memberDocId,
          memberUserId,
          memberName,
          amount: finalLoanCredit,
          paymentMethod: String(payData.provider || "BKASH"),
          paymentDate: todayKey,
          remarks: `অনলাইন ঋণের কিস্তি (${payData.provider}) • TX: ${cleanTxId}`.slice(0, 250),
          recordedBy: String(reviewedBy),
          receiptNumber,
          policyNumber: String(targetLoanData?.policyNumber || ""),
          createdAt: nowTs,
        });

        tx.update(targetLoanSnap.ref, {
          paidAmount: nextLoanPaid,
          remainingBalance: nextLoanRemaining,
          status: nextLoanStatus,
          updatedAt: nowTs,
        });
      }

      if (finalFineCredit > 0) {
        fineTransactionId = generateFinePaymentId(nowMs);
        const curFine = round2(Math.max(0, Number(member.pendingFineAmount || 0)));
        const nextFine = round2(Math.max(0, curFine - finalFineCredit));
        memberUpdates.pendingFineAmount = nextFine;
        if (nextFine <= 0) {
          memberUpdates.fineReason = "";
        }

        tx.set(finePaymentsCol().doc(fineTransactionId), {
          fineCode: fineTransactionId,
          memberId: memberDocId,
          memberUserId,
          memberName,
          memberCode,
          amount: finalFineCredit,
          paymentMethod: String(payData.provider || "BKASH"),
          paymentDate: todayKey,
          reason: sanitizeSafeText(payData.fineReason || member.fineReason || "বিলম্ব ফি / জরিমানা", 200),
          remarks: `অনলাইন জরিমানা পরিশোধ (${payData.provider}) • TX: ${cleanTxId}`.slice(0, 250),
          recordedBy: String(reviewedBy),
          recordedByName: String(reviewedByName || "অটোমেটিক গেটওয়ে").slice(0, 100),
          receiptNumber,
          paymentRecordId: paymentId,
          createdAt: nowTs,
          updatedAt: nowTs,
        });
      }

      if (payData.specialPayableApplied === true || member.specialPayableEnabled === true) {
        memberUpdates.specialPayableEnabled = false;
        memberUpdates.specialPayableAmount = 0;
      }

      tx.update(memberRef, memberUpdates);

      const nonZeroBuckets =
        (finalSavingsCredit > 0 ? 1 : 0) +
        (finalLoanCredit > 0 ? 1 : 0) +
        (finalFineCredit > 0 ? 1 : 0);
      const receiptCategory =
        nonZeroBuckets > 1
          ? "COMBINED_ONLINE_PAYMENT"
          : finalLoanCredit > 0
            ? "LOAN_INSTALLMENT"
            : finalFineCredit > 0
              ? "FINE_PAYMENT"
              : "SAVINGS_DEPOSIT";

      const parts = [];
      if (finalSavingsCredit > 0) parts.push(`সঞ্চয় ৳${formatBdCurrency(finalSavingsCredit)}`);
      if (finalLoanCredit > 0) parts.push(`কিস্তি ৳${formatBdCurrency(finalLoanCredit)}`);
      if (finalFineCredit > 0) parts.push(`জরিমানা ৳${formatBdCurrency(finalFineCredit)}`);
      const breakdownSummary = parts.join(", ");

      tx.set(receiptsCol().doc(receiptNumber), {
        receiptNumber,
        memberId: memberDocId,
        memberUserId,
        memberName,
        memberCode,
        category: receiptCategory,
        transactionId: cleanTxId,
        paymentMethod: String(payData.provider || "BKASH"),
        amount: totalAmount,
        approvedByAdminName: String(reviewedByName || "অটোমেটিক গেটওয়ে").slice(0, 100),
        status: "CONFIRMED",
        notes: `অনলাইন পেমেন্ট (${breakdownSummary}) • রেফ: ${paymentId}`.slice(0, 300),
        issuedAtText: todayKey,
        createdAt: nowTs,
      });

      tx.update(payRef, {
        status: "SUCCESS",
        credited: true,
        transactionId: cleanTxId,
        gatewayValidationId: sanitizeSafeText(gatewayValidationId, 120),
        receiptNumber,
        savingsTransactionId: savingsTxId,
        loanRepaymentId,
        fineTransactionId,
        savingsAmount: finalSavingsCredit,
        loanRepaymentAmount: finalLoanCredit,
        fineAmount: finalFineCredit,
        reviewedBy: String(reviewedBy),
        reviewedByName: String(reviewedByName),
        failureOrRejectReason: "",
        completedAt: nowTs,
        updatedAt: nowTs,
      });

      tx.set(activityLogsCol().doc(), {
        action: "ONLINE_PAYMENT_SETTLED",
        entityType: "payment_transactions",
        entityId: paymentId,
        details: `${memberName}-এর মোট ৳${formatBdCurrency(totalAmount)} (${breakdownSummary} • ${payData.provider}, TX: ${cleanTxId}) হিসাবে সমন্বয় হয়েছে।`,
        actorId: String(reviewedBy),
        actorName: String(reviewedByName),
        actorRole: reviewedBy === "SYSTEM_GATEWAY" ? "MEMBER" : "SUPER_ADMIN",
        createdAt: nowTs,
      });

      resultPayload = {
        alreadyCredited: false,
        paymentId,
        status: "SUCCESS",
        receiptNumber,
        savingsTransactionId: savingsTxId,
        loanRepaymentId,
        fineTransactionId,
        savingsAmount: finalSavingsCredit,
        loanRepaymentAmount: finalLoanCredit,
        fineAmount: finalFineCredit,
        newSavingsTotal,
        amount: totalAmount,
        memberUserId,
        memberName,
        provider: String(payData.provider || ""),
        transactionId: cleanTxId,
      };
    });

    if (notificationService && resultPayload && !resultPayload.alreadyCredited) {
      await notificationService.handlePaymentSucceeded(paymentId, {
        status: "SUCCESS",
        amount: resultPayload.amount,
        provider: resultPayload.provider,
        transactionId: resultPayload.transactionId,
        memberUserId: resultPayload.memberUserId,
        memberName: resultPayload.memberName,
      }).catch(() => {});
    }

    return { ok: true, ...resultPayload };
  }

  async function initiatePayment(bearerToken, body, defaultCallbackBaseUrl = "") {
    const decoded = await requireVerifiedUser(bearerToken);
    const provider = String(body.provider || "").trim().toUpperCase();
    if (!VALID_PROVIDERS.includes(provider)) {
      throw new HttpError(400, "সঠিক পেমেন্ট মাধ্যম নির্বাচন করুন (bKash, Nagad, Rocket বা Bank)।", "invalid_provider");
    }

    const flowTypeInput = String(body.flowType || "AUTO").trim().toUpperCase();
    const requestedFlow = VALID_FLOW_TYPES.includes(flowTypeInput) ? flowTypeInput : "AUTO";

    const { docId: memberId, data: member } = await resolveMemberForCaller(decoded.uid, body.memberId);
    if (
      member.userId &&
      member.userId !== decoded.uid &&
      memberId !== decoded.uid &&
      decoded.role !== "SUPER_ADMIN"
    ) {
      throw new HttpError(403, "অন্য সদস্যের পক্ষে পেমেন্ট শুরু করার অনুমতি নেই।", "forbidden");
    }
    if (decoded.role !== "SUPER_ADMIN") {
      const todayKey = new Date(Date.now() + 6 * 60 * 60 * 1000).toISOString().slice(0, 10);
      const expiryDate = String(member.membershipExpiryDate || "").trim();
      const isDateExpired = /^\d{4}-\d{2}-\d{2}$/.test(expiryDate) && todayKey > expiryDate;
      if (member.status === "EXPIRED" || (member.status === "ACTIVE" && isDateExpired)) {
        if (member.status === "ACTIVE" && isDateExpired) {
          await membersCol().doc(memberId).update({
            status: "EXPIRED",
            updatedAt: serverTimestamp(),
          }).catch(() => {});
        }
        throw new HttpError(
          403,
          "আপনার সদস্যপদের মেয়াদ শেষ হয়ে গেছে। পুনরায় সঞ্চয় জমা করতে অ্যাডমিনের মাধ্যমে মেয়াদ নবায়ন করুন।",
          "membership_expired"
        );
      }
      if (member.status !== "ACTIVE") {
        throw new HttpError(403, "শুধুমাত্র সক্রিয় সদস্যরা অনলাইন পেমেন্ট জমা দিতে পারবেন।", "member_inactive");
      }
    }

    // Recompute authoritative payable breakdown strictly from server Firestore records
    const loans = await loadMemberLoans(memberId, String(member.userId || decoded.uid));
    const breakdown = computeMemberPayableBreakdown({ member, loans });
    if (!breakdown.hasPayableDue || breakdown.totalPayable <= 0) {
      throw new HttpError(
        400,
        "বর্তমানে আপনার কোনো প্রদেয় টাকা (সঞ্চয়, ঋণের কিস্তি বা জরিমানা) নির্ধারিত নেই।",
        "no_payable_due"
      );
    }

    if (body.amount !== undefined && body.amount !== null && body.amount !== "") {
      const requestedAmount = Number(body.amount);
      if (!Number.isFinite(requestedAmount) || Math.abs(requestedAmount - breakdown.totalPayable) > 0.01) {
        throw new HttpError(
          400,
          `প্রদেয় টাকার পরিমাণ পরিবর্তন করা যাবে না। আপনার নির্ধারিত প্রদেয়: ৳${formatBdCurrency(breakdown.totalPayable)}।`,
          "amount_mismatch"
        );
      }
    }
    const amount = breakdown.totalPayable;

    const settingsSnap = await settingsDoc().get();
    const settings = settingsSnap.exists ? settingsSnap.data() : {};
    const receiverMobile = String(settings.adminMobileBankingNumber || "01791052364");

    const senderAccountRaw = String(body.senderAccount || "").trim();
    if (provider !== "BANK") {
      const pCheck = validateBangladeshPhone(senderAccountRaw || member.phone || "");
      if (!pCheck.ok) {
        throw new HttpError(400, "আপনার বৈধ ১১ ডিজিটের মোবাইল ব্যাংকিং নম্বর লিখুন।", "invalid_sender_phone");
      }
    } else if (senderAccountRaw.length < 4) {
      throw new HttpError(400, "আপনার ব্যাংক অ্যাকাউন্ট বা প্রেরকের তথ্য লিখুন।", "invalid_sender_bank");
    }

    const senderAccount = provider !== "BANK"
      ? normalizeBangladeshPhone(senderAccountRaw || member.phone || "")
      : sanitizeSafeText(senderAccountRaw, 80);
    const receiverAccount = sanitizeSafeText(
      body.receiverAccount || (provider === "BANK" ? "" : receiverMobile),
      100
    );
    const bankName = sanitizeSafeText(body.bankName || "", 100);
    const proofImageDataUri = typeof body.proofImageDataUri === "string"
      ? body.proofImageDataUri.trim()
      : "";
    if (proofImageDataUri.length > 250000) {
      throw new HttpError(400, "প্রমাণ ছবির আকার খুব বড়। ছোট ছবি নির্বাচন করুন।", "proof_too_large");
    }

    const paymentId = generatePaymentId(nowProvider());
    const todayKey = getTodayDateKey(nowProvider());
    const nowTs = serverTimestamp();
    const cfg = getGatewayEnvConfig(getEnv());
    const callbackBaseUrl = cfg.publicCallbackBaseUrl || defaultCallbackBaseUrl;

    const canAutoBkash = provider === "BKASH" && cfg.bkashDirectConfigured;
    const canAutoSsl = cfg.sslcommerzConfigured;
    const useGateway = requestedFlow === "AUTO" && (canAutoBkash || canAutoSsl);

    const commonBreakdownFields = {
      amount,
      savingsAmount: breakdown.savingsDue,
      loanRepaymentAmount: breakdown.loanDue,
      fineAmount: breakdown.fineDue,
      targetLoanId: breakdown.targetLoanId,
      targetLoanCode: breakdown.targetLoanCode,
      fineReason: breakdown.fineReason,
      specialPayableApplied: breakdown.specialPayableEnabled,
    };

    if (useGateway) {
      const gatewayInfo = canAutoBkash
        ? await initiateBkashGateway({
            cfg,
            paymentId,
            amount,
            memberPhone: senderAccount,
            callbackBaseUrl,
          })
        : await initiateSslCommerzGateway({
            cfg,
            paymentId,
            amount,
            member,
            provider,
            callbackBaseUrl,
          });

      await paymentsCol().doc(paymentId).set({
        paymentId,
        memberId,
        memberUserId: String(member.userId || decoded.uid),
        memberName: String(member.name || ""),
        memberCode: String(member.memberCode || ""),
        memberPhone: String(member.normalizedPhone || member.phone || ""),
        ...commonBreakdownFields,
        provider,
        methodType: provider === "BANK" ? "BANK" : "MOBILE_BANKING",
        flowType: "GATEWAY",
        senderAccount,
        receiverAccount,
        bankName,
        transactionId: paymentId,
        gatewaySessionId: gatewayInfo.gatewaySessionId,
        gatewayValidationId: "",
        checkoutUrl: gatewayInfo.checkoutUrl,
        proofImageDataUri: "",
        status: "INITIATED",
        failureOrRejectReason: "",
        reviewedBy: "",
        reviewedByName: "",
        receiptNumber: "",
        savingsTransactionId: "",
        loanRepaymentId: "",
        fineTransactionId: "",
        credited: false,
        dateKey: todayKey,
        createdAt: nowTs,
        updatedAt: nowTs,
      });

      return {
        ok: true,
        mode: "GATEWAY",
        paymentId,
        status: "INITIATED",
        checkoutUrl: gatewayInfo.checkoutUrl,
        gatewaySessionId: gatewayInfo.gatewaySessionId,
        gatewayProvider: gatewayInfo.gatewayProvider,
        amount,
        savingsAmount: breakdown.savingsDue,
        loanRepaymentAmount: breakdown.loanDue,
        fineAmount: breakdown.fineDue,
      };
    }

    const manualTxId = sanitizeSafeText(body.transactionId || "", 80).toUpperCase();
    if (manualTxId.length < 5) {
      throw new HttpError(
        400,
        "স্বয়ংক্রিয় গেটওয়ে সক্রিয় না থাকায় ম্যানুয়াল ভেরিফিকেশনের জন্য বৈধ Transaction ID (কমপক্ষে ৫ অক্ষর) দিন।",
        "manual_tx_required"
      );
    }

    const txKey = normalizeTxIdKey(provider, manualTxId);
    const usedSnap = await usedTxCol().doc(txKey).get();
    if (usedSnap.exists) {
      throw new HttpError(409, "এই Transaction ID-টি ইতোমধ্যে ব্যবহৃত হয়েছে।", "duplicate_transaction_id");
    }
    const existingPendingSnap = await paymentsCol()
      .where("provider", "==", provider)
      .where("transactionId", "==", manualTxId)
      .limit(3)
      .get();
    if (!existingPendingSnap.empty) {
      const activeDup = existingPendingSnap.docs.some((d) => {
        const st = d.get("status");
        return st === "PENDING_VERIFICATION" || st === "SUCCESS";
      });
      if (activeDup) {
        throw new HttpError(409, "এই Transaction ID দিয়ে একটি পেমেন্ট ইতোমধ্যে জমা আছে।", "duplicate_transaction_id");
      }
    }

    await paymentsCol().doc(paymentId).set({
      paymentId,
      memberId,
      memberUserId: String(member.userId || decoded.uid),
      memberName: String(member.name || ""),
      memberCode: String(member.memberCode || ""),
      memberPhone: String(member.normalizedPhone || member.phone || ""),
      ...commonBreakdownFields,
      provider,
      methodType: provider === "BANK" ? "BANK" : "MOBILE_BANKING",
      flowType: "MANUAL",
      senderAccount,
      receiverAccount,
      bankName,
      transactionId: manualTxId,
      gatewaySessionId: "",
      gatewayValidationId: "",
      checkoutUrl: "",
      proofImageDataUri,
      status: "PENDING_VERIFICATION",
      failureOrRejectReason: "",
      reviewedBy: "",
      reviewedByName: "",
      receiptNumber: "",
      savingsTransactionId: "",
      loanRepaymentId: "",
      fineTransactionId: "",
      credited: false,
      dateKey: todayKey,
      createdAt: nowTs,
      updatedAt: nowTs,
    });

    if (notificationService) {
      await notificationService.handlePaymentCreated(paymentId, {
        status: "PENDING_VERIFICATION",
        amount,
        provider,
        memberName: String(member.name || ""),
        memberUserId: String(member.userId || decoded.uid),
      }).catch(() => {});
    }

    return {
      ok: true,
      mode: "MANUAL",
      paymentId,
      status: "PENDING_VERIFICATION",
      transactionId: manualTxId,
      amount,
      savingsAmount: breakdown.savingsDue,
      loanRepaymentAmount: breakdown.loanDue,
      fineAmount: breakdown.fineDue,
      message: "আপনার পেমেন্ট তথ্য যাচাইয়ের জন্য পাঠানো হয়েছে। অ্যাডমিন অনুমোদন করলে স্বয়ংক্রিয়ভাবে আপনার হিসাবে যুক্ত হবে।",
    };
  }

  async function verifyPayment(bearerToken, body) {
    const decoded = await requireVerifiedUser(bearerToken);
    const paymentId = String(body.paymentId || "").trim();
    if (!paymentId) {
      throw new HttpError(400, "পেমেন্ট আইডি প্রয়োজন।", "invalid_input");
    }
    const payRef = paymentsCol().doc(paymentId);
    const paySnap = await payRef.get();
    if (!paySnap.exists) {
      throw new HttpError(404, "পেমেন্ট রেকর্ডটি পাওয়া যায়নি।", "payment_not_found");
    }
    const payData = paySnap.data();
    if (payData.memberUserId !== decoded.uid && !(await isCallerSuperAdmin(db, decoded))) {
      throw new HttpError(403, "অন্য সদস্যের পেমেন্ট যাচাই করার অনুমতি নেই।", "forbidden");
    }

    if (payData.status === "SUCCESS" && payData.credited === true) {
      return {
        ok: true,
        alreadyCredited: true,
        paymentId,
        status: "SUCCESS",
        receiptNumber: payData.receiptNumber || "",
        savingsTransactionId: payData.savingsTransactionId || "",
        loanRepaymentId: payData.loanRepaymentId || "",
        fineTransactionId: payData.fineTransactionId || "",
        amount: Number(payData.amount || 0),
        savingsAmount: Number(payData.savingsAmount || 0),
        loanRepaymentAmount: Number(payData.loanRepaymentAmount || 0),
        fineAmount: Number(payData.fineAmount || 0),
      };
    }

    if (payData.flowType !== "GATEWAY") {
      return {
        ok: true,
        paymentId,
        status: payData.status,
        message: "ম্যানুয়াল পেমেন্টটি অ্যাডমিনের যাচাইয়ের অপেক্ষায় রয়েছে।",
      };
    }

    const cfg = getGatewayEnvConfig(getEnv());
    let verification;
    if (payData.provider === "BKASH" && cfg.bkashDirectConfigured && payData.gatewaySessionId) {
      verification = await verifyBkashWithServer({
        cfg,
        gatewaySessionId: payData.gatewaySessionId,
      });
    } else if (cfg.sslcommerzConfigured) {
      verification = await verifySslCommerzWithServer({
        cfg,
        valId: String(body.valId || payData.gatewayValidationId || ""),
        expectedAmount: payData.amount,
      });
    } else {
      throw new HttpError(503, "পেমেন্ট গেটওয়ে কনফিগারেশন পাওয়া যায়নি।", "gateway_unconfigured");
    }

    if (!verification.verified || verification.status !== "SUCCESS") {
      const failStatus = verification.status === "CANCELLED" ? "CANCELLED" : "FAILED";
      await payRef.update({
        status: failStatus,
        failureOrRejectReason: sanitizeSafeText(verification.reason || "পেমেন্ট সম্পন্ন হয়নি।", 250),
        updatedAt: serverTimestamp(),
      });
      return {
        ok: false,
        paymentId,
        status: failStatus,
        message: verification.reason || "পেমেন্ট বাতিল বা ব্যর্থ হয়েছে। কোনো টাকা হিসাবে যুক্ত হয়নি।",
      };
    }

    return settlePaymentAtomically({
      paymentId,
      verifiedTxId: verification.trxId,
      gatewayValidationId: String(body.valId || payData.gatewayValidationId || ""),
      reviewedBy: "SYSTEM_GATEWAY",
      reviewedByName: "অটোমেটিক গেটওয়ে",
    });
  }

  async function handleGatewayWebhook(providerParam, query, body) {
    const provider = String(providerParam || "").trim().toUpperCase();
    const paymentId = String(query?.paymentId || body?.tran_id || body?.merchantInvoiceNumber || "").trim();
    if (!paymentId) {
      throw new HttpError(400, "Missing paymentId in webhook.", "invalid_webhook");
    }

    const payRef = paymentsCol().doc(paymentId);
    const paySnap = await payRef.get();
    if (!paySnap.exists) {
      throw new HttpError(404, "Payment record not found.", "payment_not_found");
    }
    const payData = paySnap.data();
    const cfg = getGatewayEnvConfig(getEnv());

    if (provider === "BKASH") {
      const qStatus = String(query?.status || "").toLowerCase();
      if (qStatus === "cancel" || qStatus === "failure") {
        await payRef.update({
          status: qStatus === "cancel" ? "CANCELLED" : "FAILED",
          failureOrRejectReason: `bKash callback: ${qStatus}`,
          updatedAt: serverTimestamp(),
        });
        return { ok: false, paymentId, status: qStatus === "cancel" ? "CANCELLED" : "FAILED" };
      }
      if (!cfg.bkashDirectConfigured) {
        throw new HttpError(503, "bKash gateway unconfigured.", "gateway_unconfigured");
      }
      const verification = await verifyBkashWithServer({
        cfg,
        gatewaySessionId: String(query?.paymentID || payData.gatewaySessionId || ""),
      });
      if (!verification.verified) {
        await payRef.update({
          status: verification.status,
          failureOrRejectReason: verification.reason,
          updatedAt: serverTimestamp(),
        });
        return { ok: false, paymentId, status: verification.status };
      }
      return settlePaymentAtomically({
        paymentId,
        verifiedTxId: verification.trxId,
        gatewayValidationId: String(query?.paymentID || ""),
        reviewedBy: "SYSTEM_GATEWAY",
        reviewedByName: "bKash গেটওয়ে",
      });
    }

    if (provider === "SSLCOMMERZ") {
      const incomingStatus = String(body?.status || query?.status || "").toUpperCase();
      if (incomingStatus === "FAILED" || incomingStatus === "CANCELLED") {
        await payRef.update({
          status: incomingStatus,
          failureOrRejectReason: sanitizeSafeText(body?.error || `SSLCommerz: ${incomingStatus}`, 200),
          updatedAt: serverTimestamp(),
        });
        return { ok: false, paymentId, status: incomingStatus };
      }
      const valId = String(body?.val_id || query?.val_id || "").trim();
      if (!cfg.sslcommerzConfigured || !valId) {
        throw new HttpError(400, "SSLCommerz val_id missing or gateway unconfigured.", "invalid_webhook");
      }
      const verification = await verifySslCommerzWithServer({
        cfg,
        valId,
        expectedAmount: payData.amount,
      });
      if (!verification.verified) {
        await payRef.update({
          status: verification.status,
          failureOrRejectReason: verification.reason,
          updatedAt: serverTimestamp(),
        });
        return { ok: false, paymentId, status: verification.status };
      }
      return settlePaymentAtomically({
        paymentId,
        verifiedTxId: verification.trxId,
        gatewayValidationId: valId,
        reviewedBy: "SYSTEM_GATEWAY",
        reviewedByName: "SSLCommerz গেটওয়ে",
      });
    }

    throw new HttpError(404, "Unsupported payment webhook provider.", "unsupported_provider");
  }

  async function adminReviewPayment(bearerToken, body) {
    const admin = await requireSuperAdmin(bearerToken);
    const paymentId = String(body.paymentId || "").trim();
    const action = String(body.action || "").trim().toUpperCase();
    const reason = sanitizeSafeText(body.reason || "", 250);
    const adminName = sanitizeSafeText(body.adminName || "সুপার এডমিন", 100) || "সুপার এডমিন";

    if (!paymentId || !["APPROVE", "REJECT", "MARK_REFUNDED"].includes(action)) {
      throw new HttpError(400, "সঠিক পেমেন্ট রিভিউ অ্যাকশন দিন।", "invalid_input");
    }

    const payRef = paymentsCol().doc(paymentId);
    const paySnap = await payRef.get();
    if (!paySnap.exists) {
      throw new HttpError(404, "পেমেন্ট রেকর্ডটি খুঁজে পাওয়া যায়নি।", "payment_not_found");
    }
    const payData = paySnap.data();

    if (action === "APPROVE") {
      return settlePaymentAtomically({
        paymentId,
        verifiedTxId: payData.transactionId || paymentId,
        reviewedBy: admin.uid,
        reviewedByName: adminName,
      });
    }

    if (action === "REJECT") {
      if (payData.status === "SUCCESS" && payData.credited === true) {
        throw new HttpError(409, "ইতোমধ্যে সফল পেমেন্ট রিজেক্ট করা যাবে না। প্রয়োজনে রিফান্ড চিহ্নিত করুন।", "already_credited");
      }
      await payRef.update({
        status: "FAILED",
        failureOrRejectReason: reason || "অ্যাডমিন কর্তৃক বাতিলকৃত",
        reviewedBy: admin.uid,
        reviewedByName: adminName,
        updatedAt: serverTimestamp(),
      });
      if (notificationService && payData.memberUserId) {
        await notificationService.dispatchMemberPush({
          eventKey: `member_pay_rej_${paymentId}`,
          targetUid: payData.memberUserId,
          title: "পেমেন্ট যাচাই ব্যর্থ হয়েছে",
          body: `আপনার ৳${formatBdCurrency(payData.amount)} (${payData.provider}) পেমেন্ট অনুমোদিত হয়নি। কারণ: ${reason || "তথ্য সঠিক নয়"}`,
          targetType: "ONLINE_DEPOSIT",
          targetId: paymentId,
          category: "SAVINGS_DEPOSIT_REJECTED",
        }).catch(() => {});
      }
      return { ok: true, paymentId, status: "FAILED" };
    }

    // MARK_REFUNDED
    const nowTs = serverTimestamp();
    await db.runTransaction(async (tx) => {
      const freshPay = await tx.get(payRef);
      const data = freshPay.data();
      if (!data) throw new HttpError(404, "পেমেন্ট রেকর্ডটি পাওয়া যায়নি।", "payment_not_found");
      if (data.status === "REFUNDED") return;

      const mRef = data.memberId ? membersCol().doc(data.memberId) : null;
      const mSnap = mRef ? await tx.get(mRef) : null;
      const targetLoanId = String(data.targetLoanId || "").trim();
      const refundedLoan = round2(Math.max(0, Number(data.loanRepaymentAmount || 0)));
      const loanRef = data.credited === true && refundedLoan > 0 && targetLoanId ? loansCol().doc(targetLoanId) : null;
      const loanSnap = loanRef ? await tx.get(loanRef) : null;

      if (data.credited === true && mSnap && mSnap.exists) {
        const hasSplit =
          data.savingsAmount != null || data.loanRepaymentAmount != null || data.fineAmount != null;
        const refundedSavings = hasSplit
          ? round2(Math.max(0, Number(data.savingsAmount || 0)))
          : round2(Math.max(0, Number(data.amount || 0)));
        const refundedFine = round2(Math.max(0, Number(data.fineAmount || 0)));

        const mData = mSnap.data();
        const memberUpdates = { updatedAt: nowTs };
        if (refundedSavings > 0) {
          memberUpdates.totalSavings = round2(Math.max(0, Number(mData.totalSavings || 0) - refundedSavings));
          const adjTxId = `REF-${nowProvider()}`;
          tx.set(savingsCol().doc(adjTxId), {
            transactionCode: adjTxId.slice(0, 40),
            memberId: data.memberId,
            memberUserId: String(data.memberUserId || data.memberId),
            memberName: String(data.memberName || ""),
            memberCode: String(data.memberCode || ""),
            type: "WITHDRAWAL",
            amount: refundedSavings,
            paymentMethod: String(data.provider || "BANK"),
            depositDate: getTodayDateKey(nowProvider()),
            description: `পেমেন্ট রিফান্ড সমন্বয় (${paymentId}): ${reason || "Refunded"}`.slice(0, 300),
            recordedBy: admin.uid,
            recordedByName: adminName.slice(0, 100),
            receiptNumber: String(data.receiptNumber || ""),
            paymentRecordId: paymentId,
            createdAt: nowTs,
            updatedAt: nowTs,
          });
        }
        if (refundedLoan > 0) {
          memberUpdates.totalLoanRepaid = round2(Math.max(0, Number(mData.totalLoanRepaid || 0) - refundedLoan));
          if (loanSnap && loanSnap.exists) {
            const lData = loanSnap.data();
            const prevPaid = round2(Number(lData.paidAmount || 0));
            const totalPay = round2(Number(lData.totalPayable || 0));
            const nextPaid = round2(Math.max(0, prevPaid - refundedLoan));
            const nextRem = round2(Math.max(0, totalPay - nextPaid));
            tx.update(loanSnap.ref, {
              paidAmount: nextPaid,
              remainingBalance: nextRem,
              status: nextRem > 0.5 && lData.status === "COMPLETED" ? "ACTIVE" : lData.status,
              updatedAt: nowTs,
            });
          }
        }
        if (refundedFine > 0) {
          memberUpdates.pendingFineAmount = round2(Number(mData.pendingFineAmount || 0) + refundedFine);
        }
        tx.update(mRef, memberUpdates);
      }

      tx.update(payRef, {
        status: "REFUNDED",
        credited: false,
        failureOrRejectReason: reason || "অ্যাডমিন কর্তৃক রিফান্ডেড",
        reviewedBy: admin.uid,
        reviewedByName: adminName,
        updatedAt: nowTs,
      });
    });

    if (notificationService && payData.memberUserId) {
      await notificationService.dispatchMemberPush({
        eventKey: `member_pay_ref_${paymentId}`,
        targetUid: payData.memberUserId,
        title: "পেমেন্ট রিফান্ড আপডেট",
        body: `আপনার ৳${formatBdCurrency(payData.amount)} পেমেন্ট রিফান্ড হিসেবে চিহ্নিত হয়েছে।`,
        targetType: "ONLINE_DEPOSIT",
        targetId: paymentId,
        category: "SAVINGS_DEPOSIT_REFUNDED",
      }).catch(() => {});
    }

    return { ok: true, paymentId, status: "REFUNDED" };
  }

  return {
    getGatewayStatus,
    getPayableSummary,
    initiatePayment,
    verifyPayment,
    handleGatewayWebhook,
    adminReviewPayment,
    settlePaymentAtomically,
    creditSavingsAtomically: settlePaymentAtomically,
  };
}

module.exports = {
  VALID_PROVIDERS,
  PRIMARY_SUPER_ADMIN_EMAIL,
  REVOKED_LEGACY_ADMIN_EMAIL,
  isCallerSuperAdmin,
  getGatewayEnvConfig,
  normalizeTxIdKey,
  computeMemberPayableBreakdown,
  createPaymentService,
};
