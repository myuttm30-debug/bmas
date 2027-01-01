"use strict";

/**
 * CLI Script to securely provision the Super Admin account with Username + Password
 * from the Trusted Backend without embedding any credentials in client or source code.
 *
 * Usage:
 *   ADMIN_BOOTSTRAP_USERNAME=ahad ADMIN_BOOTSTRAP_PASSWORD=<password> node scripts/bootstrap-admin.js
 */

const { initializeApp, getApps } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const bcrypt = require("bcryptjs");
const { DEFAULT_DATABASE_ID, createAuthService } = require("../src/authCore");

async function main() {
  if (!process.env.ADMIN_BOOTSTRAP_USERNAME || !process.env.ADMIN_BOOTSTRAP_PASSWORD) {
    console.error("ERROR: Set ADMIN_BOOTSTRAP_USERNAME and ADMIN_BOOTSTRAP_PASSWORD in environment before running this script.");
    process.exit(1);
  }

  const app = getApps().length ? getApps()[0] : initializeApp();
  const databaseId = process.env.FIRESTORE_DATABASE_ID || DEFAULT_DATABASE_ID;
  const db = getFirestore(app, databaseId);
  const auth = getAuth(app);

  const authService = createAuthService({
    db,
    auth,
    hasher: {
      hash: (plain, rounds) => bcrypt.hash(plain, rounds),
      compare: (plain, hash) => bcrypt.compare(plain, hash),
    },
    serverTimestamp: () => FieldValue.serverTimestamp(),
    getBootstrapAdminUsername: () => process.env.ADMIN_BOOTSTRAP_USERNAME,
    getBootstrapAdminPassword: () => process.env.ADMIN_BOOTSTRAP_PASSWORD,
    getBootstrapAdminName: () => process.env.ADMIN_BOOTSTRAP_NAME || "",
  });

  const result = await authService.bootstrapSuperAdminIfMissing();
  console.log("Super Admin bootstrap result:", result);
}

main().catch((err) => {
  console.error("Bootstrap failed:", err);
  process.exit(1);
});
