"use strict";

const USERNAME_REGEX = /^[a-z0-9][a-z0-9_.-]{2,31}$/;
const BD_PHONE_REGEX = /^\+8801[3-9]\d{8}$/;
const UNSAFE_HTML_REGEX = /(<|>|javascript:|vbscript:|data\s*:|on\w+\s*=|<\s*script|<\s*iframe|<\s*img)/i;

const BANGLA_DIGIT_MAP = {
  "০": "0", "১": "1", "২": "2", "৩": "3", "৪": "4",
  "৫": "5", "৬": "6", "৭": "7", "৮": "8", "৯": "9",
};

function toEnglishDigits(input) {
  if (typeof input !== "string" || !input) return "";
  return Array.from(input, (ch) => BANGLA_DIGIT_MAP[ch] || ch).join("");
}

function normalizeUsername(raw) {
  if (typeof raw !== "string") return "";
  return raw.trim().toLowerCase();
}

function validateUsername(raw) {
  const normalized = normalizeUsername(raw);
  if (!normalized || !USERNAME_REGEX.test(normalized)) {
    return {
      ok: false,
      error: "ইউজারনেম ৩ থেকে ৩২ অক্ষরের হতে হবে এবং শুধু ছোট হাতের ইংরেজি অক্ষর, সংখ্যা, '.', '_' বা '-' ব্যবহার করা যাবে।",
    };
  }
  return { ok: true, value: normalized };
}

function normalizeBangladeshPhone(raw) {
  const ascii = toEnglishDigits(String(raw || "")).trim();
  if (!ascii) return "";
  const cleaned = ascii.replace(/[\s\-().]/g, "");
  if (!cleaned || !/^[+\d]+$/.test(cleaned)) return "";
  let digits = cleaned.replace(/\+/g, "");
  if (digits.startsWith("00880")) digits = digits.slice(2);
  while (digits.startsWith("880880")) digits = digits.slice(3);
  if (digits.startsWith("88001") && digits.length === 14) {
    digits = "880" + digits.slice(4);
  }
  let candidate = "";
  if (digits.startsWith("8801") && digits.length === 13) candidate = `+${digits}`;
  else if (digits.startsWith("01") && digits.length === 11) candidate = `+88${digits}`;
  else if (digits.startsWith("1") && digits.length === 10) candidate = `+880${digits}`;
  return BD_PHONE_REGEX.test(candidate) ? candidate : "";
}

function validateBangladeshPhone(raw) {
  const normalized = normalizeBangladeshPhone(raw);
  if (!normalized) {
    return {
      ok: false,
      error: "সঠিক ১১ সংখ্যার বাংলাদেশি মোবাইল নম্বর লিখুন (যেমন: 017XXXXXXXX বা +88017XXXXXXXX)।",
    };
  }
  return { ok: true, value: normalized };
}

function validateLoginRole(raw) {
  const normalized = String(raw || "").trim().toUpperCase();
  if (normalized === "ADMIN" || normalized === "CUSTOMER") {
    return { ok: true, value: normalized };
  }
  return {
    ok: false,
    error: "লগইন ধরন হিসেবে 'Admin' অথবা 'Customer' নির্বাচন করুন।",
  };
}

function validateCustomerPassword(password) {
  if (typeof password !== "string" || password.length < 6 || password.length > 72) {
    return {
      ok: false,
      error: "পাসওয়ার্ড কমপক্ষে ৬ থেকে ৭২ অক্ষরের মধ্যে হতে হবে।",
    };
  }
  if (/\s/.test(password)) {
    return {
      ok: false,
      error: "পাসওয়ার্ডে ফাঁকা স্থান (Space) রাখা যাবে না।",
    };
  }
  return { ok: true, value: password };
}

function validateInitialPassword(password) {
  if (typeof password !== "string" || password.length < 6 || password.length > 72) {
    return {
      ok: false,
      error: "প্রাথমিক বা অস্থায়ী পাসওয়ার্ড কমপক্ষে ৬ থেকে ৭২ অক্ষরের মধ্যে হতে হবে।",
    };
  }
  if (/\s/.test(password)) {
    return {
      ok: false,
      error: "পাসওয়ার্ডে ফাঁকা স্থান (Space) রাখা যাবে না।",
    };
  }
  return { ok: true, value: password };
}

function validateStrongPassword(password, identifier = "") {
  if (typeof password !== "string" || password.length < 8 || password.length > 72) {
    return {
      ok: false,
      error: "নতুন পাসওয়ার্ড কমপক্ষে ৮ অক্ষরের (সর্বোচ্চ ৭২) হতে হবে।",
    };
  }
  if (/\s/.test(password)) {
    return {
      ok: false,
      error: "পাসওয়ার্ডে ফাঁকা স্থান (Space) রাখা যাবে না।",
    };
  }
  if (!/[A-Z]/.test(password) || !/[a-z]/.test(password) || !/[0-9]/.test(password)) {
    return {
      ok: false,
      error: "নিরাপদ পাসওয়ার্ডে কমপক্ষে একটি বড় হাতের অক্ষর (A-Z), একটি ছোট হাতের অক্ষর (a-z) এবং একটি সংখ্যা (0-9) থাকতে হবে।",
    };
  }
  const lower = password.toLowerCase();
  const normId = String(identifier || "").trim().toLowerCase();
  const weakSet = new Set(["12345678", "password", "password1", "qwerty12", "admin123"]);
  if (weakSet.has(lower) || (normId && lower === normId)) {
    return {
      ok: false,
      error: "সহজ বা অনুমানযোগ্য পাসওয়ার্ড ব্যবহার করা যাবে না। অনুগ্রহ করে আরও শক্তিশালী পাসওয়ার্ড দিন।",
    };
  }
  return { ok: true, value: password };
}

function sanitizeSafeText(raw, maxLen = 250) {
  if (typeof raw !== "string") return "";
  const trimmed = raw.trim().slice(0, maxLen);
  if (UNSAFE_HTML_REGEX.test(trimmed)) return "";
  return trimmed;
}

function isValidSafeText(raw, minLen = 2, maxLen = 250) {
  if (typeof raw !== "string") return false;
  const trimmed = raw.trim();
  if (trimmed.length < minLen || trimmed.length > maxLen) return false;
  return !UNSAFE_HTML_REGEX.test(trimmed);
}

module.exports = {
  normalizeUsername,
  validateUsername,
  normalizeBangladeshPhone,
  validateBangladeshPhone,
  validateLoginRole,
  validateCustomerPassword,
  validateInitialPassword,
  validateStrongPassword,
  sanitizeSafeText,
  isValidSafeText,
  toEnglishDigits,
};
