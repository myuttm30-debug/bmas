import { initializeApp, getApps, getApp, type FirebaseApp } from "firebase/app";
import { getAuth, GoogleAuthProvider, type Auth } from "firebase/auth";
import { getFirestore, type Firestore } from "firebase/firestore";
import { getStorage, type FirebaseStorage } from "firebase/storage";

export const SHARED_FIREBASE_PROJECT_ID = "gen-lang-client-0960187539";
export const FIRESTORE_DATABASE_ID = "ai-studio-android-a60f0000-0df8-45aa-bb5f-eca3e7809b72";
export const DEFAULT_AUTH_BACKEND_URL =
  import.meta.env.VITE_AUTH_BACKEND_URL ||
  "https://asia-south1-gen-lang-client-0960187539.cloudfunctions.net/authApi";

const AUTH_BACKEND_STORAGE_KEY = "bmas_auth_backend_url";

export function getAuthBackendUrl(): string {
  try {
    const saved = window.localStorage.getItem(AUTH_BACKEND_STORAGE_KEY)?.trim();
    if (saved && /^https?:\/\//i.test(saved)) return saved.replace(/\/+$/, "");
  } catch {
    // ignore storage failures
  }
  return DEFAULT_AUTH_BACKEND_URL.replace(/\/+$/, "");
}

export function setAuthBackendUrl(url: string): void {
  const clean = url.trim().replace(/\/+$/, "");
  try {
    if (!clean) {
      window.localStorage.removeItem(AUTH_BACKEND_STORAGE_KEY);
    } else {
      window.localStorage.setItem(AUTH_BACKEND_STORAGE_KEY, clean);
    }
  } catch {
    // ignore
  }
}

const firebaseConfig = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY || "AIzaSyDB_RN_NrZW45jJanbdNDukRd3s4A_F5HU",
  authDomain: "gen-lang-client-0960187539.firebaseapp.com",
  projectId: SHARED_FIREBASE_PROJECT_ID,
  storageBucket: "gen-lang-client-0960187539.firebasestorage.app",
  messagingSenderId: "456553435378",
  appId: import.meta.env.VITE_FIREBASE_APP_ID || "1:456553435378:web:bmasdesktopapp01"
};

export const firebaseApp: FirebaseApp = getApps().length ? getApp() : initializeApp(firebaseConfig);
export const auth: Auth = getAuth(firebaseApp);
export const googleProvider = new GoogleAuthProvider();
googleProvider.setCustomParameters({ prompt: "select_account" });

// CRITICAL: Connect to the exact same Enterprise/Named Firestore Database used by the Android app.
export const db: Firestore = getFirestore(firebaseApp, FIRESTORE_DATABASE_ID);
export const storage: FirebaseStorage = getStorage(firebaseApp);
