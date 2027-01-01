export const NON_COUNTABLE_TX_STATUSES = new Set([
  "FAILED",
  "PENDING",
  "CANCELLED",
  "REJECTED",
  "REVERSED"
]);

export function round2(value) {
  const n = Number(value);
  if (!Number.isFinite(n)) return 0;
  return Math.round(n * 100) / 100;
}

export function todayIsoDate(date = new Date()) {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, "0");
  const d = String(date.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

export function currentIsoDateTime(date = new Date()) {
  return `${todayIsoDate(date)} ${String(date.getHours()).padStart(2, "0")}:${String(
    date.getMinutes()
  ).padStart(2, "0")}`;
}

export function generateCode(prefix = "BM") {
  const now = new Date();
  const stamp = `${now.getFullYear().toString().slice(-2)}${String(now.getMonth() + 1).padStart(2, "0")}${String(
    now.getDate()
  ).padStart(2, "0")}`;
  const rand = Math.random().toString(36).slice(2, 7).toUpperCase();
  return `${prefix}-${stamp}-${rand}`.slice(0, 40);
}

const BN_DIGITS = ["০", "১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯"];

export function toBanglaDigits(input) {
  return String(input).replace(/\d/g, (d) => BN_DIGITS[Number(d)] ?? d);
}

export function formatTaka(amount, useBanglaDigits = false) {
  const val = round2(amount);
  const formatted = val.toLocaleString("en-IN", {
    minimumFractionDigits: val % 1 === 0 ? 0 : 2,
    maximumFractionDigits: 2
  });
  return `৳${useBanglaDigits ? toBanglaDigits(formatted) : formatted}`;
}

export function isCountableSavingsTx(tx) {
  if (!tx) return false;
  const status = String(tx.status ?? "").trim().toUpperCase();
  if (status && NON_COUNTABLE_TX_STATUSES.has(status)) return false;
  const type = String(tx.type ?? "").trim().toUpperCase();
  return (type === "DEPOSIT" || type === "WITHDRAWAL") && Number(tx.amount) > 0;
}

export function computeSavingsSummary(transactions, todayIso = todayIsoDate()) {
  const seenIds = new Set();
  const memberTotals = new Map();
  let totalDeposits = 0;
  let totalWithdrawals = 0;
  let todayDeposits = 0;
  let validCount = 0;

  for (const tx of transactions || []) {
    if (!tx || typeof tx !== "object") continue;
    const dedupeKey = tx.id ? `id:${tx.id}` : tx.transactionCode ? `code:${tx.transactionCode}` : "";
    if (dedupeKey) {
      if (seenIds.has(dedupeKey)) continue;
      seenIds.add(dedupeKey);
    }
    if (!isCountableSavingsTx(tx)) continue;

    const amount = round2(tx.amount);
    const type = String(tx.type).trim().toUpperCase();
    const memberId = String(tx.memberId ?? "").trim();

    validCount += 1;
    if (type === "DEPOSIT") {
      totalDeposits = round2(totalDeposits + amount);
      if (String(tx.depositDate ?? "").trim() === todayIso) {
        todayDeposits = round2(todayDeposits + amount);
      }
      if (memberId) {
        const cur = memberTotals.get(memberId) || { deposits: 0, withdrawals: 0, net: 0, count: 0 };
        cur.deposits = round2(cur.deposits + amount);
        cur.net = round2(cur.deposits - cur.withdrawals);
        cur.count += 1;
        memberTotals.set(memberId, cur);
      }
    } else if (type === "WITHDRAWAL") {
      totalWithdrawals = round2(totalWithdrawals + amount);
      if (memberId) {
        const cur = memberTotals.get(memberId) || { deposits: 0, withdrawals: 0, net: 0, count: 0 };
        cur.withdrawals = round2(cur.withdrawals + amount);
        cur.net = round2(cur.deposits - cur.withdrawals);
        cur.count += 1;
        memberTotals.set(memberId, cur);
      }
    }
  }

  return {
    totalDeposits,
    totalWithdrawals,
    netSavings: round2(totalDeposits - totalWithdrawals),
    todayDeposits,
    transactionCount: validCount,
    memberTotals
  };
}

export function computeLoanTotals({
  principalAmount,
  interestRate,
  durationMonths,
  customMonthlyInstallment = null,
  paidAmount = 0
}) {
  const safePrincipal = Math.max(0, Number(principalAmount) || 0);
  const safeRate = Math.max(0, Math.min(100, Number(interestRate) || 0));
  const safeMonths = Math.max(1, Math.min(120, Math.trunc(Number(durationMonths) || 1)));
  const totalPayable = round2(safePrincipal * (1 + safeRate / 100));
  const monthlyInstallment =
    customMonthlyInstallment !== null &&
    customMonthlyInstallment !== undefined &&
    Number(customMonthlyInstallment) >= 0
      ? round2(customMonthlyInstallment)
      : round2(totalPayable / safeMonths);
  const safePaid = Math.max(0, Number(paidAmount) || 0);
  const remainingBalance = round2(Math.max(0, totalPayable - safePaid));
  return { totalPayable, monthlyInstallment, remainingBalance };
}

export function computeFdrBreakdown({
  depositAmount,
  annualInterestRate,
  durationMonths,
  method = "SIMPLE"
}) {
  const safePrincipal = Math.max(0, Number(depositAmount) || 0);
  const safeRate = Math.max(0, Math.min(100, Number(annualInterestRate) || 0));
  const safeMonths = Math.max(1, Math.min(240, Math.trunc(Number(durationMonths) || 1)));
  const years = safeMonths / 12;
  const rateDecimal = safeRate / 100;

  let rawProfit = 0;
  switch (method) {
    case "COMPOUND_YEARLY":
      rawProfit = safePrincipal * (Math.pow(1 + rateDecimal, years) - 1);
      break;
    case "COMPOUND_HALF_YEARLY":
      rawProfit = safePrincipal * (Math.pow(1 + rateDecimal / 2, 2 * years) - 1);
      break;
    case "COMPOUND_QUARTERLY":
      rawProfit = safePrincipal * (Math.pow(1 + rateDecimal / 4, 4 * years) - 1);
      break;
    case "COMPOUND_MONTHLY":
      rawProfit = safePrincipal * (Math.pow(1 + rateDecimal / 12, safeMonths) - 1);
      break;
    default:
      rawProfit = safePrincipal * rateDecimal * years;
  }
  const expectedProfit = round2(Math.max(0, rawProfit));
  const maturityAmount = round2(safePrincipal + expectedProfit);
  const monthlyAverageProfit = round2(expectedProfit / safeMonths);
  const effectiveYieldPercent = safePrincipal > 0 ? round2((expectedProfit / safePrincipal) * 100) : 0;
  return {
    depositAmount: round2(safePrincipal),
    annualInterestRate: safeRate,
    durationMonths: safeMonths,
    method,
    expectedProfit,
    maturityAmount,
    monthlyAverageProfit,
    effectiveYieldPercent
  };
}

export const SAVINGS_TERM_META = {
  DAILY: {
    code: "DAILY",
    labelBn: "দৈনিক",
    unitCode: "DAY",
    unitLabelBn: "দিন",
    inputLabelBn: "কত দিন *",
    placeholderBn: "যেমন: ৩০"
  },
  WEEKLY: {
    code: "WEEKLY",
    labelBn: "সাপ্তাহিক",
    unitCode: "WEEK",
    unitLabelBn: "সপ্তাহ",
    inputLabelBn: "কত সপ্তাহ *",
    placeholderBn: "যেমন: ৪"
  },
  MONTHLY: {
    code: "MONTHLY",
    labelBn: "মাসিক",
    unitCode: "MONTH",
    unitLabelBn: "মাস",
    inputLabelBn: "কত মাস *",
    placeholderBn: "যেমন: ২"
  }
};

export function toEnglishDigits(input) {
  return String(input ?? "").replace(/[০-৯]/g, (ch) => String(BN_DIGITS.indexOf(ch)));
}

export function normalizeIsoDate(raw) {
  const clean = toEnglishDigits(raw).trim();
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(clean);
  if (!m) return "";
  const year = Number(m[1]);
  const month = Number(m[2]);
  const day = Number(m[3]);
  if (month < 1 || month > 12 || day < 1 || day > 31) return "";
  const check = new Date(year, month - 1, day);
  if (
    check.getFullYear() !== year ||
    check.getMonth() !== month - 1 ||
    check.getDate() !== day
  ) {
    return "";
  }
  return clean;
}

export function parsePositiveSavingsDuration(raw) {
  const eng = toEnglishDigits(raw).trim();
  if (!/^\d+$/.test(eng)) return null;
  const val = Number.parseInt(eng, 10);
  if (!Number.isInteger(val) || val < 1 || val > 10000) return null;
  return val;
}

export function calculateSavingsEndDate(startDateIso, savingsType, durationCount) {
  const meta = SAVINGS_TERM_META[String(savingsType || "").trim().toUpperCase()];
  if (!meta) return "";
  const count = Number(durationCount);
  if (!Number.isInteger(count) || count < 1 || count > 10000) return "";
  const cleanStart = normalizeIsoDate(startDateIso);
  if (!cleanStart) return "";
  const [yStr, mStr, dStr] = cleanStart.split("-");
  const year = Number(yStr);
  const monthIndex = Number(mStr) - 1;
  const day = Number(dStr);

  if (meta.code === "DAILY") {
    const dt = new Date(year, monthIndex, day + count);
    return todayIsoDate(dt);
  }
  if (meta.code === "WEEKLY") {
    const dt = new Date(year, monthIndex, day + count * 7);
    return todayIsoDate(dt);
  }
  // MONTHLY: match GregorianCalendar.add(Calendar.MONTH, count) by clamping day to target month's max day
  const targetTotalMonths = year * 12 + monthIndex + count;
  const targetYear = Math.floor(targetTotalMonths / 12);
  const targetMonthIndex = ((targetTotalMonths % 12) + 12) % 12;
  const daysInTargetMonth = new Date(targetYear, targetMonthIndex + 1, 0).getDate();
  const clampedDay = Math.min(day, daysInTargetMonth);
  return todayIsoDate(new Date(targetYear, targetMonthIndex, clampedDay));
}

export function formatSavingsTypeAndDurationBn(savingsType, durationCount) {
  const meta = SAVINGS_TERM_META[String(savingsType || "").trim().toUpperCase()];
  const count = Number(durationCount);
  if (!meta || !Number.isInteger(count) || count <= 0) return "";
  return `${meta.labelBn} · ${toBanglaDigits(count)} ${meta.unitLabelBn}`;
}

export function calculateMaturityDate(openingDateIso, durationMonths) {
  const clean = String(openingDateIso || "").trim();
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(clean);
  const date = match
    ? new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]))
    : new Date();
  date.setMonth(date.getMonth() + Math.max(1, Math.min(240, Math.trunc(Number(durationMonths) || 1))));
  return todayIsoDate(date);
}

export function csvEscape(value) {
  const str = String(value ?? "");
  if (/[",\n\r]/.test(str)) {
    return `"${str.replace(/"/g, '""')}"`;
  }
  return str;
}

export function buildSavingsCsv(transactions, memberTotals) {
  const header = [
    "Transaction Code",
    "Date",
    "Member Code",
    "Member Name",
    "Type",
    "Payment Method",
    "Amount (BDT)",
    "Member Current Total Savings (BDT)",
    "Receipt No",
    "Description",
    "Savings Term",
    "Start Date",
    "End Date"
  ].join(",");
  const rows = (transactions || []).map((t) => {
    const memberNet = memberTotals?.get(t.memberId)?.net ?? 0;
    const termLabel = formatSavingsTypeAndDurationBn(t.savingsType, t.durationCount);
    const startDate = termLabel ? (t.startDate || t.depositDate || "") : "";
    const endDate = termLabel ? (t.endDate || calculateSavingsEndDate(startDate, t.savingsType, t.durationCount)) : "";
    return [
      csvEscape(t.transactionCode),
      csvEscape(t.depositDate),
      csvEscape(t.memberCode),
      csvEscape(t.memberName),
      csvEscape(t.type),
      csvEscape(t.paymentMethod),
      round2(t.amount),
      round2(memberNet),
      csvEscape(t.receiptNumber || ""),
      csvEscape(t.description || ""),
      csvEscape(termLabel),
      csvEscape(startDate),
      csvEscape(endDate)
    ].join(",");
  });
  return [header, ...rows].join("\n");
}
