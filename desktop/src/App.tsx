import React, { useEffect, useMemo, useState } from "react";
import { onAuthStateChanged } from "firebase/auth";
import {
  Bell,
  FileSpreadsheet,
  Landmark,
  LayoutDashboard,
  LogOut,
  PiggyBank,
  Printer,
  RefreshCw,
  Users,
  Wallet,
  WifiOff
} from "lucide-react";
import { auth, FIRESTORE_DATABASE_ID } from "./lib/firebase";
import {
  changeOwnPasswordViaBackend,
  logoutDesktop,
  resolveAuthSession
} from "./services/authService";
import {
  EMPTY_SOCIETY_BUNDLE,
  subscribeSocietyData,
  type SocietyDataBundle
} from "./services/societyService";
import type { AuthSessionState } from "./types/society";
import { LoginScreen } from "./components/LoginScreen";
import { DashboardView } from "./components/DashboardView";
import { MembersView } from "./components/MembersView";
import { SavingsView } from "./components/SavingsView";
import { LoansFdrView } from "./components/LoansFdrView";
import { ReportsAndLedgerView } from "./components/ReportsAndLedgerView";
import { CommunityAndCommsView } from "./components/CommunityAndCommsView";

type MainTab = "dashboard" | "members" | "savings" | "loans" | "reports" | "community";

export const App: React.FC = () => {
  const [authLoading, setAuthLoading] = useState(true);
  const [session, setSession] = useState<AuthSessionState | null>(null);
  const [data, setData] = useState<SocietyDataBundle>(EMPTY_SOCIETY_BUNDLE);
  const [activeTab, setActiveTab] = useState<MainTab>("dashboard");
  const [toast, setToast] = useState("");
  const [syncError, setSyncError] = useState("");
  const [isOnline, setIsOnline] = useState<boolean>(() =>
    typeof navigator !== "undefined" ? navigator.onLine : true
  );

  // Mandatory password change state
  const [curPw, setCurPw] = useState("");
  const [newPw, setNewPw] = useState("");
  const [pwBusy, setPwBusy] = useState(false);

  function showToast(msg: string) {
    setToast(msg);
  }

  useEffect(() => {
    if (!toast) return;
    const id = window.setTimeout(() => setToast(""), 3800);
    return () => window.clearTimeout(id);
  }, [toast]);

  useEffect(() => {
    const handleOnline = () => {
      setIsOnline(true);
      setSyncError("");
      setToast("ইন্টারনেট সংযোগ ফিরে এসেছে — Firebase সিঙ্ক চালু।");
    };
    const handleOffline = () => {
      setIsOnline(false);
      setToast("অফলাইন মোড — ইন্টারনেট ফিরলে পরিবর্তন স্বয়ংক্রিয়ভাবে সিঙ্ক হবে।");
    };
    window.addEventListener("online", handleOnline);
    window.addEventListener("offline", handleOffline);
    return () => {
      window.removeEventListener("online", handleOnline);
      window.removeEventListener("offline", handleOffline);
    };
  }, []);

  useEffect(() => {
    const unsub = onAuthStateChanged(auth, async (user) => {
      if (!user) {
        setSession(null);
        setData(EMPTY_SOCIETY_BUNDLE);
        setAuthLoading(false);
        return;
      }
      setAuthLoading(true);
      try {
        const resolved = await resolveAuthSession(user);
        setSession(resolved);
      } catch (err) {
        setSession(null);
        showToast(err instanceof Error ? err.message : "সেশন যাচাই করা যায়নি।");
      } finally {
        setAuthLoading(false);
      }
    });
    return () => unsub();
  }, []);

  useEffect(() => {
    if (!session || session.mustChangePassword) return;
    const unsub = subscribeSocietyData(
      session,
      (patch) => {
        setData((prev) => ({ ...prev, ...patch }));
        setSyncError("");
      },
      (errMsg) => setSyncError(errMsg)
    );
    return () => unsub();
  }, [session]);

  const unreadNotifCount = useMemo(() => {
    if (!session) return 0;
    return data.notifications.filter((n) => !n.readByUids?.includes(session.uid)).length;
  }, [data.notifications, session]);

  async function handleMandatoryPwChange(e: React.FormEvent) {
    e.preventDefault();
    setPwBusy(true);
    try {
      await changeOwnPasswordViaBackend(curPw, newPw);
      if (auth.currentUser) {
        setSession(await resolveAuthSession(auth.currentUser));
      }
      showToast("নতুন পাসওয়ার্ড সফলভাবে সংরক্ষণ করা হয়েছে।");
      setCurPw("");
      setNewPw("");
    } catch (err) {
      showToast(err instanceof Error ? err.message : "পাসওয়ার্ড পরিবর্তন ব্যর্থ হয়েছে।");
    } finally {
      setPwBusy(false);
    }
  }

  if (authLoading) {
    return (
      <div style={{ height: "100vh", display: "flex", alignItems: "center", justifyContent: "center", flexDirection: "column", gap: 12 }}>
        <RefreshCw size={28} color="#0f766e" />
        <div style={{ fontWeight: 700, fontSize: 16 }}>লোড হচ্ছে — বন্ধু মহল আস্থা সমিতি ডেস্কটপ...</div>
      </div>
    );
  }

  if (!session) {
    return (
      <>
        <LoginScreen onToast={showToast} />
        {toast && <div className="toast-banner">{toast}</div>}
      </>
    );
  }

  if (session.mustChangePassword) {
    return (
      <div style={{ minHeight: "100vh", display: "flex", alignItems: "center", justifyContent: "center", padding: 24 }}>
        <div className="login-box">
          <h2 style={{ marginTop: 0 }}>প্রাথমিক পাসওয়ার্ড পরিবর্তন প্রয়োজন</h2>
          <p style={{ fontSize: 13, color: "var(--text-muted)" }}>
            নিরাপত্তার জন্য প্রথমবার লগইনে আপনার নিজস্ব পাসওয়ার্ড সেট করুন।
          </p>
          <form onSubmit={handleMandatoryPwChange} style={{ display: "flex", flexDirection: "column", gap: 12 }}>
            <input className="input" type="password" placeholder="বর্তমান পাসওয়ার্ড" value={curPw} onChange={(e) => setCurPw(e.target.value)} required />
            <input className="input" type="password" placeholder="নতুন পাসওয়ার্ড (কমপক্ষে ৮ অক্ষর)" value={newPw} onChange={(e) => setNewPw(e.target.value)} required minLength={8} />
            <div style={{ display: "flex", gap: 8 }}>
              <button type="submit" className="btn btn-primary" disabled={pwBusy} style={{ flex: 1 }}>পাসওয়ার্ড সংরক্ষণ</button>
              <button type="button" className="btn btn-secondary" onClick={() => logoutDesktop()}>লগআউট</button>
            </div>
          </form>
        </div>
        {toast && <div className="toast-banner">{toast}</div>}
      </div>
    );
  }

  const navItems: Array<{ id: MainTab; label: string; icon: React.ReactNode; badge?: number }> = [
    { id: "dashboard", label: "ড্যাশবোর্ড", icon: <LayoutDashboard size={18} /> },
    { id: "members", label: session.isAdmin ? "সদস্য ব্যবস্থাপনা" : "আমার প্রোফাইল", icon: <Users size={18} /> },
    { id: "savings", label: "সঞ্চয় ও লেনদেন", icon: <PiggyBank size={18} /> },
    { id: "loans", label: "ঋণ ও এফডিআর", icon: <Landmark size={18} /> },
    { id: "reports", label: "রিপোর্ট ও লেজার", icon: <FileSpreadsheet size={18} /> },
    { id: "community", label: "নোটিশ, মিডিয়া ও চ্যাট", icon: <Bell size={18} />, badge: unreadNotifCount || undefined }
  ];

  const tabTitles: Record<MainTab, string> = {
    dashboard: "ড্যাশবোর্ড ও সারসংক্ষেপ",
    members: session.isAdmin ? "সদস্য তালিকা ও প্রোফাইল" : "আমার সদস্য প্রোফাইল",
    savings: "সঞ্চয় ও লেনদেন খাতা",
    loans: "ঋণ, এফডিআর ও ক্যালকুলেটর",
    reports: "আর্থিক রিপোর্ট, লেজার ও আবেদন",
    community: "নোটিশ, মিডিয়া গ্যালারি, চ্যাট ও সেটিংস"
  };

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand-card">
          <img src="./app-icon.png" alt="Logo" />
          <div className="brand-text">
            <div className="brand-title">{data.settings.societyNameBn}</div>
            <div className="brand-sub">Windows Desktop • লাইভ সিঙ্ক</div>
          </div>
        </div>

        <nav className="nav-list">
          {navItems.map((item) => (
            <button
              key={item.id}
              type="button"
              aria-label={item.label}
              title={item.label}
              className={`nav-item ${activeTab === item.id ? "active" : ""}`}
              onClick={() => setActiveTab(item.id)}
            >
              {item.icon}
              <span className="nav-label">{item.label}</span>
              {item.badge ? <span className="nav-badge">{item.badge}</span> : null}
            </button>
          ))}
        </nav>

        <div className="sidebar-footer">
          <div className="user-pill brand-text">
            <div style={{ fontWeight: 700 }}>{session.displayName}</div>
            <div style={{ opacity: 0.85, fontSize: 11, marginTop: 2 }}>
              {session.isAdmin ? "সুপার এডমিন" : "সাধারণ সদস্য"} • {session.email || session.username || session.uid.slice(0, 8)}
            </div>
          </div>
          <button
            type="button"
            className="nav-item"
            style={{ background: "rgba(239, 68, 68, 0.2)", color: "#fecaca" }}
            onClick={() => logoutDesktop()}
          >
            <LogOut size={17} />
            <span className="nav-label">লগআউট করুন</span>
          </button>
        </div>
      </aside>

      <div className="main-area">
        <header className="topbar">
          <div>
            <h1>{tabTitles[activeTab]}</h1>
            {syncError && <div style={{ color: "var(--danger)", fontSize: 12 }}>{syncError}</div>}
          </div>

          <div className="topbar-meta">
            <span
              className={`sync-chip ${isOnline ? "" : "sync-chip-offline"}`}
              title={`Firestore DB: ${FIRESTORE_DATABASE_ID}`}
            >
              {isOnline ? <Wallet size={13} /> : <WifiOff size={13} />}
              {isOnline ? "Firebase Live Sync" : "অফলাইন"}
            </span>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => (window.bmasDesktop?.printPage ? window.bmasDesktop.printPage() : window.print())}
            >
              <Printer size={14} /> প্রিন্ট
            </button>
          </div>
        </header>

        <main className="content-scroll">
          {activeTab === "dashboard" && (
            <DashboardView session={session} data={data} onNavigate={(t) => setActiveTab(t as MainTab)} />
          )}
          {activeTab === "members" && (
            <MembersView session={session} data={data} onToast={showToast} />
          )}
          {activeTab === "savings" && (
            <SavingsView session={session} data={data} onToast={showToast} />
          )}
          {activeTab === "loans" && (
            <LoansFdrView session={session} data={data} onToast={showToast} />
          )}
          {activeTab === "reports" && (
            <ReportsAndLedgerView session={session} data={data} onToast={showToast} />
          )}
          {activeTab === "community" && (
            <CommunityAndCommsView session={session} data={data} onToast={showToast} />
          )}
        </main>
      </div>

      {toast && <div className="toast-banner">{toast}</div>}
    </div>
  );
};
