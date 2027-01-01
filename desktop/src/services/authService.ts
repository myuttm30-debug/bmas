import {
  GoogleAuthProvider,
  signInWithCredential,
  signInWithPopup,
  signInWithCustomToken,
  signInWithEmailAndPassword,
  signOut,
  type User
} from "firebase/auth";
import { doc, getDoc, serverTimestamp, setDoc } from "firebase/firestore";
import { auth, db, googleProvider, getAuthBackendUrl } from "../lib/firebase";
import { todayIsoDate } from "../lib/calculations.mjs";
import type { AuthSessionState, UserRole } from "../types/society";

export const PRIMARY_ADMIN_EMAIL = "ahadsiren@gmail.com";
export const REVOKED_LEGACY_ADMIN_EMAIL = "myuttm3.0@gmail.com";

export async function cancelDesktopGoogleSignIn(): Promise<void> {
  if (window.bmasDesktop?.cancelGoogleSignIn) {
    await window.bmasDesktop.cancelGoogleSignIn().catch(() => {});
  }
}

export async function loginWithGoogle(): Promise<User> {
  let user: User;

  if (window.bmasDesktop?.googleSignIn) {
    // Electron Windows desktop app: strictly use system browser loopback OAuth 2.0 + PKCE (never embedded WebView).
    const res = await window.bmasDesktop.googleSignIn();
    if (!res.ok || !res.idToken) {
      const err = new Error(res.error || "Google সাইন-ইন সম্পন্ন করা যায়নি।") as Error & { code?: string };
      err.code = res.code;
      throw err;
    }
    const credential = GoogleAuthProvider.credential(res.idToken, res.accessToken || undefined);
    const signedIn = await signInWithCredential(auth, credential);
    user = signedIn.user;
  } else {
    // Standard browser fallback when running the web bundle outside Electron.
    const result = await signInWithPopup(auth, googleProvider);
    user = result.user;
  }

  const email = (user.email || "").trim().toLowerCase();

  if (email !== PRIMARY_ADMIN_EMAIL) {
    // Attempt trusted Cloud Function member account matching if configured
    const backendUrl = getAuthBackendUrl();
    if (backendUrl) {
      try {
        const idToken = await user.getIdToken();
        await fetch(`${backendUrl}/auth/google-member-login`, {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            Authorization: `Bearer ${idToken}`
          },
          body: JSON.stringify({})
        });
        await user.getIdToken(true);
      } catch {
        // Non-fatal: Firestore direct claim/rules still handle verified member email matching
      }
    }
  }
  return user;
}

export async function loginWithUsernamePassword(
  username: string,
  password: string,
  loginRole: UserRole
): Promise<User> {
  const cleanUser = username.trim().toLowerCase();
  if (!cleanUser || !password) {
    throw new Error("ইউজারনেম এবং পাসওয়ার্ড উভয়ই লিখুন।");
  }
  const backendUrl = getAuthBackendUrl();
  if (!backendUrl) {
    throw new Error("AUTH_BACKEND_URL সেট করা নেই। Google Sign-In ব্যবহার করুন বা Settings থেকে সার্ভার URL দিন।");
  }
  const response = await fetch(`${backendUrl}/auth/login`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      username: cleanUser,
      password,
      loginRole
    })
  });
  const payload = await response.json().catch(() => ({}));
  if (!response.ok || !payload.customToken) {
    throw new Error(payload.error || "ইউজারনেম বা পাসওয়ার্ড সঠিক নয়।");
  }
  const cred = await signInWithCustomToken(auth, payload.customToken);
  await cred.user.getIdToken(true);
  return cred.user;
}

export async function loginWithEmailPassword(email: string, password: string): Promise<User> {
  const cleanEmail = email.trim();
  if (!cleanEmail || !password) {
    throw new Error("ইমেইল এবং পাসওয়ার্ড লিখুন।");
  }
  const cred = await signInWithEmailAndPassword(auth, cleanEmail, password);
  await cred.user.getIdToken(true);
  return cred.user;
}

export async function changeOwnPasswordViaBackend(
  currentPassword: string,
  newPassword: string
): Promise<void> {
  const user = auth.currentUser;
  if (!user) throw new Error("লগইন করা নেই।");
  const backendUrl = getAuthBackendUrl();
  const idToken = await user.getIdToken(true);
  const res = await fetch(`${backendUrl}/auth/change-password`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${idToken}`
    },
    body: JSON.stringify({ currentPassword, newPassword })
  });
  const payload = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(payload.error || "পাসওয়ার্ড পরিবর্তন করা যায়নি।");
  }
  await user.getIdToken(true);
}

export async function submitForgotPasswordRequest(
  username: string,
  fullName: string,
  identityNote: string
): Promise<string> {
  const backendUrl = getAuthBackendUrl();
  const res = await fetch(`${backendUrl}/auth/forgot-password-request`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ username, fullName, identityNote })
  });
  const payload = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(payload.error || "পাসওয়ার্ড রিসেট অনুরোধ পাঠানো যায়নি।");
  }
  return payload.message || "পাসওয়ার্ড রিসেট অনুরোধ সফলভাবে জমা হয়েছে।";
}

export async function logoutDesktop(): Promise<void> {
  await signOut(auth);
}

export async function resolveAuthSession(user: User): Promise<AuthSessionState> {
  const tokenResult = await user.getIdTokenResult(true).catch(() => null);
  const claims = (tokenResult?.claims ?? {}) as Record<string, unknown>;
  const claimRole = String(claims.role ?? "");
  const username = String(claims.username ?? "");
  const mustChangePassword = claims.mustChangePassword === true;
  const email = (user.email || String(claims.email ?? "")).trim();
  const lowerEmail = email.toLowerCase();
  const hasGoogleProvider = user.providerData.some((p) => p.providerId === "google.com");
  const isEmailVerified = Boolean(user.emailVerified || claims.email_verified === true || hasGoogleProvider);

  let isAdmin = false;
  if (!mustChangePassword && lowerEmail !== REVOKED_LEGACY_ADMIN_EMAIL) {
    if (claimRole === "SUPER_ADMIN" || (lowerEmail === PRIMARY_ADMIN_EMAIL && isEmailVerified)) {
      isAdmin = true;
      await ensureDesktopAdminDocs(user.uid, email, username, user.displayName || "সুপার এডমিন").catch(() => {});
    } else {
      try {
        const adminSnap = await getDoc(doc(db, "admins", user.uid));
        if (adminSnap.exists()) {
          const docEmail = String(adminSnap.data()?.email ?? "").trim().toLowerCase();
          if (docEmail !== REVOKED_LEGACY_ADMIN_EMAIL) {
            isAdmin = true;
          }
        }
      } catch {
        isAdmin = false;
      }
    }
  }

  return {
    uid: user.uid,
    email,
    displayName: user.displayName || (isAdmin ? "সুপার এডমিন" : "সদস্য"),
    photoUrl: user.photoURL || "",
    role: isAdmin ? "SUPER_ADMIN" : "MEMBER",
    isAdmin,
    username,
    mustChangePassword,
    isEmailVerified
  };
}

async function ensureDesktopAdminDocs(
  uid: string,
  email: string,
  username: string,
  name: string
): Promise<void> {
  const adminRef = doc(db, "admins", uid);
  const adminSnap = await getDoc(adminRef);
  if (!adminSnap.exists()) {
    const payload: Record<string, unknown> = {
      uid,
      name: (name || "সুপার এডমিন").slice(0, 100),
      grantedBy: uid,
      createdAt: serverTimestamp()
    };
    if (email) payload.email = email.toLowerCase().slice(0, 120);
    if (username) payload.username = username.toLowerCase().slice(0, 32);
    else if (!email) payload.username = "admin";
    await setDoc(adminRef, payload);
  }

  const memberRef = doc(db, "members", uid);
  const memberSnap = await getDoc(memberRef);
  if (!memberSnap.exists()) {
    await setDoc(memberRef, {
      userId: uid,
      memberCode: "BMAS-ADMIN",
      name: (name || "সুপার এডমিন").slice(0, 100),
      username: username.toLowerCase().slice(0, 32),
      email,
      normalizedEmail: email.toLowerCase(),
      phone: "",
      normalizedPhone: "",
      address: "প্রধান কার্যালয়",
      role: "SUPER_ADMIN",
      status: "ACTIVE",
      mustChangePassword: false,
      loginEnabled: true,
      preCreated: false,
      accountLinked: true,
      commentsDisabled: false,
      joiningDate: todayIsoDate(),
      totalSavings: 0,
      totalLoanTaken: 0,
      totalLoanRepaid: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  }
}
