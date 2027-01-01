import React, { useEffect, useState } from "react";
import { KeyRound, Loader2, LogIn, ShieldCheck, Settings2, Users, X } from "lucide-react";
import {
  cancelDesktopGoogleSignIn,
  loginWithEmailPassword,
  loginWithGoogle,
  loginWithUsernamePassword,
  submitForgotPasswordRequest
} from "../services/authService";
import { getAuthBackendUrl, setAuthBackendUrl, SHARED_FIREBASE_PROJECT_ID } from "../lib/firebase";
import type { UserRole } from "../types/society";

interface LoginScreenProps {
  onToast: (msg: string) => void;
}

export const LoginScreen: React.FC<LoginScreenProps> = ({ onToast }) => {
  const [role, setRole] = useState<UserRole>("SUPER_ADMIN");
  const [mode, setMode] = useState<"USERNAME" | "EMAIL">("USERNAME");
  const [identifier, setIdentifier] = useState("");
  const [password, setPassword] = useState("");
  const [loading, setLoading] = useState(false);
  const [googleLoading, setGoogleLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState("");
  const [showForgot, setShowForgot] = useState(false);
  const [forgotName, setForgotName] = useState("");
  const [forgotNote, setForgotNote] = useState("");
  const [showBackendConfig, setShowBackendConfig] = useState(false);
  const [backendUrlInput, setBackendUrlInput] = useState(() => getAuthBackendUrl());
  const [oauthConfigured, setOauthConfigured] = useState<boolean | null>(null);
  const [oauthClientIdInput, setOauthClientIdInput] = useState("");
  const [oauthClientSecretInput, setOauthClientSecretInput] = useState("");
  const [hasStoredSecret, setHasStoredSecret] = useState(false);

  const isElectronDesktop = Boolean(window.bmasDesktop?.googleSignIn);

  useEffect(() => {
    let active = true;
    if (!window.bmasDesktop?.getOAuthConfig) return;
    window.bmasDesktop
      .getOAuthConfig()
      .then((cfg) => {
        if (!active) return;
        setOauthConfigured(cfg.configured);
        setOauthClientIdInput(cfg.clientId || "");
        setHasStoredSecret(cfg.hasClientSecret);
      })
      .catch(() => {
        if (active) setOauthConfigured(false);
      });
    return () => {
      active = false;
    };
  }, []);

  async function handleGoogleLogin() {
    setErrorMsg("");
    setGoogleLoading(true);
    try {
      await loginWithGoogle();
      onToast("Google অ্যাকাউন্টে সফলভাবে লগইন হয়েছে।");
    } catch (err) {
      const code = err && typeof err === "object" && "code" in err ? String((err as { code?: string }).code) : "";
      const message = err instanceof Error ? err.message : "Google সাইন-ইন ব্যর্থ হয়েছে।";
      if (code === "OAUTH_SUPERSEDED") {
        return;
      }
      if (code === "OAUTH_NOT_CONFIGURED") {
        setShowBackendConfig(true);
      }
      setErrorMsg(message);
    } finally {
      setGoogleLoading(false);
    }
  }

  async function handleCancelGoogleLogin() {
    await cancelDesktopGoogleSignIn();
    setGoogleLoading(false);
    setErrorMsg("Google সাইন-ইন বাতিল করা হয়েছে।");
  }

  async function handleSaveOAuthConfig() {
    if (!window.bmasDesktop?.saveOAuthConfig) return;
    setErrorMsg("");
    const res = await window.bmasDesktop.saveOAuthConfig({
      clientId: oauthClientIdInput,
      clientSecret: oauthClientSecretInput
    });
    if (!res.ok) {
      setErrorMsg(res.error || "Google OAuth সেটিং সংরক্ষণ করা যায়নি।");
      return;
    }
    setOauthConfigured(Boolean(res.configured));
    setHasStoredSecret(Boolean(res.hasClientSecret));
    setOauthClientSecretInput("");
    onToast("Google Desktop OAuth কনফিগারেশন সংরক্ষণ করা হয়েছে।");
  }

  async function handleCredentialLogin(e: React.FormEvent) {
    e.preventDefault();
    setErrorMsg("");
    setLoading(true);
    try {
      if (mode === "USERNAME") {
        await loginWithUsernamePassword(identifier, password, role);
      } else {
        await loginWithEmailPassword(identifier, password);
      }
      onToast("সফলভাবে লগইন সম্পন্ন হয়েছে।");
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : "লগইন করা যায়নি।");
    } finally {
      setLoading(false);
    }
  }

  async function handleForgotSubmit(e: React.FormEvent) {
    e.preventDefault();
    setErrorMsg("");
    setLoading(true);
    try {
      const msg = await submitForgotPasswordRequest(identifier, forgotName, forgotNote);
      onToast(msg);
      setShowForgot(false);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : "অনুরোধ পাঠানো যায়নি।");
    } finally {
      setLoading(false);
    }
  }

  function handleSaveBackendUrl() {
    setAuthBackendUrl(backendUrlInput);
    onToast("Auth সার্ভার URL সংরক্ষণ করা হয়েছে।");
    setShowBackendConfig(false);
  }

  return (
    <div className="login-page">
      <div className="login-hero">
        <div>
          <div style={{ display: "flex", alignItems: "center", gap: 14 }}>
            <img
              src="./app-icon.png"
              alt="Logo"
              style={{ width: 58, height: 58, borderRadius: 16, background: "#fff", padding: 3 }}
            />
            <div>
              <div style={{ fontSize: 13, opacity: 0.85, fontWeight: 600 }}>Windows 10 & 11 Desktop Edition</div>
              <h1 style={{ margin: "2px 0 0", fontSize: 24 }}>বন্ধু মহল আস্থা ক্ষুদ্র ব্যবসায়ী সমিতি</h1>
            </div>
          </div>
          <p style={{ marginTop: 22, fontSize: 15, lineHeight: 1.7, maxWidth: 480, opacity: 0.92 }}>
            একই লাইভ Firebase ডেটাবেস ব্যবহার করে কম্পিউটার থেকে সদস্য পরিচালনা, সঞ্চয় জমা-উত্তোলন, ঋণ ও কিস্তি হিসাব,
            এফডিআর, আর্থিক রিপোর্ট (CSV/PDF) এবং সদস্যদের সাথে সরাসরি যোগাযোগ পরিচালনা করুন।
          </p>
        </div>

        <div
          style={{
            borderRadius: 16,
            overflow: "hidden",
            border: "1px solid rgba(255,255,255,0.18)",
            background: "rgba(0,0,0,0.2)"
          }}
        >
          <img
            src="./hero-banner.jpg"
            alt="Somiti Banner"
            style={{ width: "100%", height: 185, objectFit: "cover", display: "block" }}
          />
          <div style={{ padding: "12px 16px", fontSize: 12.5, display: "flex", justifyContent: "space-between" }}>
            <span>Shared Firebase Project: {SHARED_FIREBASE_PROJECT_ID}</span>
            <span>Real-time Cloud Sync</span>
          </div>
        </div>
      </div>

      <div className="login-panel">
        <div className="login-box">
          <h2 style={{ margin: "0 0 6px", fontSize: 21 }}>ডেস্কটপ পোর্টালে সাইন-ইন</h2>
          <p style={{ margin: "0 0 18px", fontSize: 13, color: "var(--text-muted)" }}>
            অ্যাডমিন বা সাধারণ সদস্য হিসেবে আপনার অ্যাকাউন্টে প্রবেশ করুন
          </p>

          <div className="tab-strip" style={{ width: "100%", display: "grid", gridTemplateColumns: "1fr 1fr" }}>
            <button
              type="button"
              className={`tab-btn ${role === "SUPER_ADMIN" ? "active" : ""}`}
              onClick={() => setRole("SUPER_ADMIN")}
            >
              <ShieldCheck size={14} style={{ verticalAlign: "middle", marginRight: 5 }} />
              অ্যাডমিন (Admin)
            </button>
            <button
              type="button"
              className={`tab-btn ${role === "MEMBER" ? "active" : ""}`}
              onClick={() => setRole("MEMBER")}
            >
              <Users size={14} style={{ verticalAlign: "middle", marginRight: 5 }} />
              সদস্য (Member)
            </button>
          </div>

          <button
            type="button"
            className="btn btn-primary"
            style={{ width: "100%", padding: "11px 14px", marginBottom: googleLoading ? 8 : 14 }}
            disabled={loading || googleLoading}
            onClick={handleGoogleLogin}
          >
            {googleLoading ? <Loader2 size={16} className="spin" /> : <LogIn size={16} />}
            {googleLoading
              ? "ব্রাউজারে Google সাইন-ইন অপেক্ষা করছে..."
              : "Google অ্যাকাউন্ট দিয়ে সাইন-ইন করুন"}
          </button>

          {googleLoading && isElectronDesktop && (
            <div
              style={{
                display: "flex",
                alignItems: "center",
                justifyContent: "space-between",
                gap: 8,
                padding: "9px 12px",
                marginBottom: 14,
                borderRadius: 10,
                background: "var(--primary-soft)",
                color: "var(--primary-dark)",
                fontSize: 12.5
              }}
            >
              <span>সিস্টেম ব্রাউজার খুলেছে — লগইন শেষ হলে অ্যাপে ফিরে আসবে।</span>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={handleCancelGoogleLogin}
              >
                <X size={13} /> বাতিল
              </button>
            </div>
          )}

          {isElectronDesktop && oauthConfigured === false && !googleLoading && (
            <div
              style={{
                background: "var(--warning-soft)",
                color: "var(--warning)",
                padding: "8px 11px",
                borderRadius: 10,
                fontSize: 12,
                marginBottom: 12,
                fontWeight: 600
              }}
            >
              PC-তে Google সাইন-ইন চালু করতে নিচের <strong>Auth / OAuth সেটিং</strong> থেকে Desktop OAuth Client ID দিন।
            </div>
          )}

          <div
            style={{
              display: "flex",
              alignItems: "center",
              gap: 10,
              margin: "12px 0",
              fontSize: 12,
              color: "var(--text-muted)"
            }}
          >
            <div style={{ flex: 1, height: 1, background: "var(--border)" }} />
            <span>অথবা ইউজারনেম / ইমেইল দিয়ে</span>
            <div style={{ flex: 1, height: 1, background: "var(--border)" }} />
          </div>

          <div style={{ display: "flex", gap: 8, marginBottom: 12 }}>
            <button
              type="button"
              className={`btn btn-sm ${mode === "USERNAME" ? "btn-primary" : "btn-secondary"}`}
              onClick={() => setMode("USERNAME")}
            >
              ইউজারনেম ও পাসওয়ার্ড
            </button>
            <button
              type="button"
              className={`btn btn-sm ${mode === "EMAIL" ? "btn-primary" : "btn-secondary"}`}
              onClick={() => setMode("EMAIL")}
            >
              ইমেইল ও পাসওয়ার্ড
            </button>
          </div>

          <form onSubmit={handleCredentialLogin} style={{ display: "flex", flexDirection: "column", gap: 11 }}>
            <div className="form-field">
              <label className="form-label">{mode === "USERNAME" ? "ইউজারনেম" : "ইমেইল ঠিকানা"}</label>
              <input
                className="input"
                type={mode === "EMAIL" ? "email" : "text"}
                value={identifier}
                onChange={(e) => setIdentifier(e.target.value)}
                placeholder={mode === "USERNAME" ? "যেমন: admin বা mem101" : "name@example.com"}
                required
              />
            </div>

            <div className="form-field">
              <label className="form-label">পাসওয়ার্ড</label>
              <input
                className="input"
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="আপনার পাসওয়ার্ড লিখুন"
                required
              />
            </div>

            {errorMsg && (
              <div
                style={{
                  background: "var(--danger-soft)",
                  color: "var(--danger)",
                  padding: "10px 12px",
                  borderRadius: 10,
                  fontSize: 12.5,
                  fontWeight: 600
                }}
              >
                {errorMsg}
              </div>
            )}

            <button type="submit" className="btn btn-secondary" disabled={loading}>
              <KeyRound size={15} />
              {loading ? "যাচাই করা হচ্ছে..." : "লগইন করুন"}
            </button>
          </form>

          <div style={{ display: "flex", justifyContent: "space-between", marginTop: 14, fontSize: 12 }}>
            <button
              type="button"
              style={{ border: 0, background: "transparent", color: "var(--primary)", cursor: "pointer", fontWeight: 600 }}
              onClick={() => setShowForgot((v) => !v)}
            >
              পাসওয়ার্ড ভুলে গেছেন?
            </button>
            <button
              type="button"
              style={{ border: 0, background: "transparent", color: "var(--text-muted)", cursor: "pointer", display: "inline-flex", alignItems: "center", gap: 4 }}
              onClick={() => setShowBackendConfig((v) => !v)}
            >
              <Settings2 size={13} /> Auth / OAuth সেটিং
            </button>
          </div>

          {showForgot && (
            <form onSubmit={handleForgotSubmit} style={{ marginTop: 14, padding: 12, background: "var(--surface-alt)", borderRadius: 12, display: "flex", flexDirection: "column", gap: 8 }}>
              <div style={{ fontWeight: 700, fontSize: 13 }}>পাসওয়ার্ড রিসেট অনুরোধ</div>
              <input
                className="input"
                placeholder="সদস্যের পূর্ণ নাম"
                value={forgotName}
                onChange={(e) => setForgotName(e.target.value)}
                required
              />
              <input
                className="input"
                placeholder="মোবাইল নম্বর বা সদস্য কোড (ঐচ্ছিক)"
                value={forgotNote}
                onChange={(e) => setForgotNote(e.target.value)}
              />
              <button type="submit" className="btn btn-primary btn-sm" disabled={loading}>
                অ্যাডমিনের কাছে অনুরোধ পাঠান
              </button>
            </form>
          )}

          {showBackendConfig && (
            <div style={{ marginTop: 14, padding: 12, background: "var(--surface-alt)", borderRadius: 12, display: "flex", flexDirection: "column", gap: 10 }}>
              {isElectronDesktop && (
                <>
                  <div style={{ fontWeight: 700, fontSize: 12.5 }}>Google Desktop OAuth সেটিং (System Browser)</div>
                  <div style={{ fontSize: 11.5, color: "var(--text-muted)", lineHeight: 1.5 }}>
                    Google Cloud Console → APIs & Services → Credentials → Create OAuth client ID → Application type: <strong>Desktop app</strong>
                  </div>
                  <input
                    className="input"
                    value={oauthClientIdInput}
                    onChange={(e) => setOauthClientIdInput(e.target.value)}
                    placeholder="123456789-xxxx.apps.googleusercontent.com"
                  />
                  <input
                    className="input"
                    type="password"
                    value={oauthClientSecretInput}
                    onChange={(e) => setOauthClientSecretInput(e.target.value)}
                    placeholder={hasStoredSecret ? "Client Secret সংরক্ষিত আছে (পরিবর্তন করতে লিখুন)" : "Client Secret (Google Desktop app দিলে লিখুন)"}
                  />
                  <button type="button" className="btn btn-primary btn-sm" onClick={handleSaveOAuthConfig}>
                    OAuth সেটিং সংরক্ষণ করুন
                  </button>
                  <div style={{ height: 1, background: "var(--border)" }} />
                </>
              )}
              <div style={{ fontWeight: 700, fontSize: 12.5 }}>Cloud Functions URL (authApi)</div>
              <input
                className="input"
                value={backendUrlInput}
                onChange={(e) => setBackendUrlInput(e.target.value)}
                placeholder="https://asia-south1-gen-lang-client-0960187539.cloudfunctions.net/authApi"
              />
              <button type="button" className="btn btn-primary btn-sm" onClick={handleSaveBackendUrl}>
                সার্ভার URL সংরক্ষণ করুন
              </button>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
