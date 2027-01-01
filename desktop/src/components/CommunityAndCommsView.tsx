import React, { useMemo, useState } from "react";
import { ImagePlus, Send, Trash2 } from "lucide-react";
import {
  createMediaGalleryPostAdmin,
  createNotification,
  createSocietyUpdateAdmin,
  deleteMediaPostAdmin,
  markNotificationRead,
  sendDirectMessage,
  updateSocietySettingsAdmin,
  type SocietyDataBundle
} from "../services/societyService";
import { getAuthBackendUrl, setAuthBackendUrl } from "../lib/firebase";
import type { AuthSessionState, MediaGalleryPost, SocietyUpdate } from "../types/society";

interface CommunityAndCommsViewProps {
  session: AuthSessionState;
  data: SocietyDataBundle;
  initialSubTab?: "NOTICES" | "MEDIA" | "CHAT" | "SETTINGS";
  onToast: (msg: string) => void;
}

export const CommunityAndCommsView: React.FC<CommunityAndCommsViewProps> = ({
  session,
  data,
  initialSubTab = "NOTICES",
  onToast
}) => {
  const [subTab, setSubTab] = useState<"NOTICES" | "MEDIA" | "CHAT" | "SETTINGS">(initialSubTab);
  const [busy, setBusy] = useState(false);

  // Notification & Update forms
  const [notifTitle, setNotifTitle] = useState("");
  const [notifMessage, setNotifMessage] = useState("");
  const [notifTargetUid, setNotifTargetUid] = useState("ALL");

  const [updTitle, setUpdTitle] = useState("");
  const [updContent, setUpdContent] = useState("");
  const [updCat, setUpdCat] = useState<SocietyUpdate["category"]>("NOTICE");
  const [updFile, setUpdFile] = useState<File | null>(null);

  // Media gallery upload
  const [mediaTitle, setMediaTitle] = useState("");
  const [mediaDesc, setMediaDesc] = useState("");
  const [mediaCat, setMediaCat] = useState<MediaGalleryPost["category"]>("PHOTO");
  const [mediaFile, setMediaFile] = useState<File | null>(null);

  // Direct chat
  const [selectedMemberId, setSelectedMemberId] = useState("");
  const [chatText, setChatText] = useState("");

  // Settings
  const [settingsDraft, setSettingsDraft] = useState(() => ({ ...data.settings }));
  const [backendUrlDraft, setBackendUrlDraft] = useState(() => getAuthBackendUrl());

  const activeChatMember = useMemo(() => {
    if (!session.isAdmin) return data.currentMember;
    return data.members.find((m) => m.id === selectedMemberId) ?? data.members[0] ?? null;
  }, [session.isAdmin, data.currentMember, data.members, selectedMemberId]);

  const activeMessages = useMemo(() => {
    if (!activeChatMember) return [];
    return data.directMessages.filter((m) => m.threadId === activeChatMember.id || m.memberId === activeChatMember.id);
  }, [data.directMessages, activeChatMember]);

  async function handleSendNotification(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    try {
      const targetMember = data.members.find((m) => m.userId === notifTargetUid);
      await createNotification(session, {
        title: notifTitle,
        message: notifMessage,
        targetType: notifTargetUid === "ALL" ? "ALL" : "MEMBER",
        targetUserId: notifTargetUid,
        targetMemberName: targetMember?.name ?? "সকল সদস্য",
        category: "ANNOUNCEMENT"
      });
      onToast("নোটিফিকেশন পাঠানো হয়েছে।");
      setNotifTitle("");
      setNotifMessage("");
    } catch (err) {
      onToast(err instanceof Error ? err.message : "নোটিফিকেশন ব্যর্থ হয়েছে।");
    } finally {
      setBusy(false);
    }
  }

  async function handleCreateUpdate(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    try {
      await createSocietyUpdateAdmin(session, {
        title: updTitle,
        content: updContent,
        category: updCat,
        imageFile: updFile
      });
      onToast("সমিতির আপডেট প্রকাশিত হয়েছে।");
      setUpdTitle("");
      setUpdContent("");
      setUpdFile(null);
    } catch (err) {
      onToast(err instanceof Error ? err.message : "আপডেট প্রকাশ ব্যর্থ হয়েছে।");
    } finally {
      setBusy(false);
    }
  }

  async function handleMediaUpload(e: React.FormEvent) {
    e.preventDefault();
    if (!mediaFile) {
      onToast("একটি ছবি বা PDF ফাইল নির্বাচন করুন।");
      return;
    }
    setBusy(true);
    try {
      const code = await createMediaGalleryPostAdmin(session, {
        title: mediaTitle,
        description: mediaDesc,
        category: mediaCat,
        file: mediaFile
      });
      onToast(`মিডিয়া আপলোড সফল (${code})।`);
      setMediaTitle("");
      setMediaDesc("");
      setMediaFile(null);
    } catch (err) {
      onToast(err instanceof Error ? err.message : "মিডিয়া আপলোড ব্যর্থ হয়েছে।");
    } finally {
      setBusy(false);
    }
  }

  async function handleSendChat(e: React.FormEvent) {
    e.preventDefault();
    if (!activeChatMember || !chatText.trim()) return;
    setBusy(true);
    try {
      await sendDirectMessage(session, activeChatMember, chatText);
      setChatText("");
    } catch (err) {
      onToast(err instanceof Error ? err.message : "বার্তা পাঠানো যায়নি।");
    } finally {
      setBusy(false);
    }
  }

  async function handleSaveSettings(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    try {
      await updateSocietySettingsAdmin(session, settingsDraft);
      setAuthBackendUrl(backendUrlDraft);
      onToast("সমিতির সেটিংস সংরক্ষণ করা হয়েছে।");
    } catch (err) {
      onToast(err instanceof Error ? err.message : "সেটিংস সংরক্ষণ ব্যর্থ হয়েছে।");
    } finally {
      setBusy(false);
    }
  }

  return (
    <div>
      <div className="tab-strip no-print">
        <button type="button" className={`tab-btn ${subTab === "NOTICES" ? "active" : ""}`} onClick={() => setSubTab("NOTICES")}>
          নোটিশ ও নোটিফিকেশন ({data.notifications.length})
        </button>
        <button type="button" className={`tab-btn ${subTab === "MEDIA" ? "active" : ""}`} onClick={() => setSubTab("MEDIA")}>
          মিডিয়া গ্যালারি ({data.mediaPosts.length})
        </button>
        <button type="button" className={`tab-btn ${subTab === "CHAT" ? "active" : ""}`} onClick={() => setSubTab("CHAT")}>
          সরাসরি চ্যাট ({data.directThreads.length})
        </button>
        {session.isAdmin && (
          <button type="button" className={`tab-btn ${subTab === "SETTINGS" ? "active" : ""}`} onClick={() => { setSettingsDraft({ ...data.settings }); setSubTab("SETTINGS"); }}>
            সেটিংস ও SMS লগ
          </button>
        )}
      </div>

      {subTab === "NOTICES" && (
        <div className="grid-2">
          {session.isAdmin && (
            <div style={{ display: "flex", flexDirection: "column", gap: 16 }}>
              <div className="card">
                <h3 className="card-title" style={{ marginBottom: 12 }}>নোটিফিকেশন পাঠান</h3>
                <form onSubmit={handleSendNotification} className="form-grid">
                  <div className="form-field full">
                    <label className="form-label">প্রাপক</label>
                    <select className="select" value={notifTargetUid} onChange={(e) => setNotifTargetUid(e.target.value)}>
                      <option value="ALL">সকল সদস্য (Broadcast)</option>
                      {data.members.filter((m) => m.userId).map((m) => (
                        <option key={m.id} value={m.userId}>{m.name} ({m.memberCode})</option>
                      ))}
                    </select>
                  </div>
                  <div className="form-field full"><label className="form-label">শিরোনাম *</label><input className="input" value={notifTitle} onChange={(e) => setNotifTitle(e.target.value)} required /></div>
                  <div className="form-field full"><label className="form-label">বার্তা *</label><textarea className="textarea" rows={3} value={notifMessage} onChange={(e) => setNotifMessage(e.target.value)} required /></div>
                  <div className="form-field full" style={{ flexDirection: "row", justifyContent: "flex-end" }}>
                    <button type="submit" className="btn btn-primary" disabled={busy}><Send size={14} /> পাঠান</button>
                  </div>
                </form>
              </div>

              <div className="card">
                <h3 className="card-title" style={{ marginBottom: 12 }}>সমিতির আপডেট / পোস্ট প্রকাশ</h3>
                <form onSubmit={handleCreateUpdate} className="form-grid">
                  <div className="form-field"><label className="form-label">শিরোনাম *</label><input className="input" value={updTitle} onChange={(e) => setUpdTitle(e.target.value)} required /></div>
                  <div className="form-field">
                    <label className="form-label">ক্যাটাগরি</label>
                    <select className="select" value={updCat} onChange={(e) => setUpdCat(e.target.value as SocietyUpdate["category"])}>
                      <option value="NOTICE">NOTICE</option>
                      <option value="MEETING">MEETING</option>
                      <option value="POLICY">POLICY</option>
                      <option value="DIVIDEND">DIVIDEND</option>
                      <option value="EVENT">EVENT</option>
                    </select>
                  </div>
                  <div className="form-field full"><label className="form-label">বিস্তারিত *</label><textarea className="textarea" rows={3} value={updContent} onChange={(e) => setUpdContent(e.target.value)} required /></div>
                  <div className="form-field full">
                    <label className="form-label">ব্যানার ছবি (ঐচ্ছিক)</label>
                    <input type="file" accept="image/jpeg,image/png,image/webp" onChange={(e) => setUpdFile(e.target.files?.[0] ?? null)} />
                  </div>
                  <div className="form-field full" style={{ flexDirection: "row", justifyContent: "flex-end" }}>
                    <button type="submit" className="btn btn-primary" disabled={busy}>প্রকাশ করুন</button>
                  </div>
                </form>
              </div>
            </div>
          )}

          <div className="card" style={{ gridColumn: session.isAdmin ? undefined : "1 / -1" }}>
            <h3 className="card-title" style={{ marginBottom: 12 }}>নোটিফিকেশন ও ঘোষণা ইনবক্স</h3>
            <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
              {data.notifications.slice(0, 20).map((n) => {
                const isRead = n.readByUids?.includes(session.uid);
                return (
                  <div
                    key={n.id}
                    onClick={() => markNotificationRead(session.uid, n)}
                    style={{
                      padding: 12,
                      borderRadius: 12,
                      border: "1px solid var(--border)",
                      background: isRead ? "var(--surface-alt)" : "#eefaf5",
                      cursor: "pointer"
                    }}
                  >
                    <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
                      <strong>{n.title}</strong>
                      <span className={`badge ${isRead ? "badge-info" : "badge-warning"}`}>{isRead ? "পঠিত" : "নতুন"}</span>
                    </div>
                    <p style={{ margin: "6px 0 0", fontSize: 13, color: "var(--text-muted)" }}>{n.message}</p>
                  </div>
                );
              })}
              {data.notifications.length === 0 && <div style={{ color: "var(--text-muted)", padding: 20 }}>কোনো নোটিফিকেশন নেই</div>}
            </div>
          </div>
        </div>
      )}

      {subTab === "MEDIA" && (
        <div>
          {session.isAdmin && (
            <div className="card" style={{ marginBottom: 18 }}>
              <h3 className="card-title" style={{ marginBottom: 12 }}>নতুন ছবি / ডকুমেন্ট আপলোড (Firebase Storage)</h3>
              <form onSubmit={handleMediaUpload} className="form-grid">
                <div className="form-field"><label className="form-label">শিরোনাম *</label><input className="input" value={mediaTitle} onChange={(e) => setMediaTitle(e.target.value)} required /></div>
                <div className="form-field">
                  <label className="form-label">ধরন</label>
                  <select className="select" value={mediaCat} onChange={(e) => setMediaCat(e.target.value as MediaGalleryPost["category"])}>
                    <option value="PHOTO">PHOTO</option>
                    <option value="NOTICE">NOTICE</option>
                    <option value="EVENT">EVENT</option>
                    <option value="DOCUMENT">DOCUMENT</option>
                  </select>
                </div>
                <div className="form-field full"><label className="form-label">বিবরণ</label><input className="input" value={mediaDesc} onChange={(e) => setMediaDesc(e.target.value)} /></div>
                <div className="form-field full">
                  <label className="form-label">ফাইল নির্বাচন (JPG, PNG, WebP, PDF সর্বোচ্চ ১৫ MB) *</label>
                  <input type="file" accept="image/jpeg,image/png,image/webp,application/pdf" onChange={(e) => setMediaFile(e.target.files?.[0] ?? null)} required />
                </div>
                <div className="form-field full" style={{ flexDirection: "row", justifyContent: "flex-end" }}>
                  <button type="submit" className="btn btn-primary" disabled={busy}><ImagePlus size={15} /> আপলোড করুন</button>
                </div>
              </form>
            </div>
          )}

          <div className="media-grid">
            {data.mediaPosts.map((post) => {
              const firstUrl = post.mediaUrls?.[0] || "";
              const isPdf = post.mimeTypes?.[0] === "application/pdf";
              return (
                <div key={post.id} className="card" style={{ padding: 14 }}>
                  {firstUrl && !isPdf && (
                    <img
                      src={firstUrl}
                      alt={post.title}
                      style={{ width: "100%", height: 175, objectFit: "cover", borderRadius: 10, marginBottom: 10 }}
                    />
                  )}
                  {firstUrl && isPdf && (
                    <div style={{ padding: 18, borderRadius: 10, background: "var(--surface-alt)", textAlign: "center", marginBottom: 10 }}>
                      PDF ডকুমেন্ট: <a href={firstUrl} target="_blank" rel="noreferrer">{post.fileNames?.[0] || "খুলুন"}</a>
                    </div>
                  )}
                  <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
                    <strong style={{ fontSize: 14 }}>{post.title}</strong>
                    <span className="badge badge-info">{post.category}</span>
                  </div>
                  <p style={{ margin: "6px 0", fontSize: 12.5, color: "var(--text-muted)" }}>{post.description}</p>
                  {session.isAdmin && (
                    <button type="button" className="btn btn-danger btn-sm" onClick={() => deleteMediaPostAdmin(post.id)}>
                      <Trash2 size={13} /> মুছুন
                    </button>
                  )}
                </div>
              );
            })}
          </div>
        </div>
      )}

      {subTab === "CHAT" && (
        <div className="chat-layout">
          {session.isAdmin && (
            <div className="card" style={{ overflowY: "auto", maxHeight: 560 }}>
              <h3 className="card-title" style={{ marginBottom: 10 }}>সদস্য তালিকা</h3>
              <div style={{ display: "flex", flexDirection: "column", gap: 6 }}>
                {data.members.filter((m) => m.role !== "SUPER_ADMIN").map((m) => (
                  <button
                    key={m.id}
                    type="button"
                    className={`btn btn-sm ${activeChatMember?.id === m.id ? "btn-primary" : "btn-secondary"}`}
                    style={{ justifyContent: "space-between" }}
                    onClick={() => setSelectedMemberId(m.id)}
                  >
                    <span>{m.name}</span>
                    <span style={{ opacity: 0.75 }}>{m.memberCode}</span>
                  </button>
                ))}
              </div>
            </div>
          )}

          <div className="card" style={{ display: "flex", flexDirection: "column", minHeight: 520, gridColumn: session.isAdmin ? undefined : "1 / -1" }}>
            <div className="card-header">
              <h3 className="card-title">
                {activeChatMember ? `সরাসরি কথোপকথন — ${activeChatMember.name} (${activeChatMember.memberCode})` : "সদস্য নির্বাচন করুন"}
              </h3>
            </div>
            <div style={{ flex: 1, overflowY: "auto", display: "flex", flexDirection: "column", gap: 8, padding: "8px 0" }}>
              {activeMessages.map((msg) => {
                const mine = msg.senderUid === session.uid;
                return (
                  <div
                    key={msg.id}
                    style={{
                      alignSelf: mine ? "flex-end" : "flex-start",
                      background: mine ? "var(--primary)" : "var(--surface-alt)",
                      color: mine ? "#ffffff" : "var(--text)",
                      padding: "9px 13px",
                      borderRadius: 12,
                      maxWidth: "75%",
                      border: mine ? "none" : "1px solid var(--border)"
                    }}
                  >
                    <div style={{ fontSize: 11, opacity: 0.8, marginBottom: 3 }}>{msg.senderName}</div>
                    <div style={{ fontSize: 13.5 }}>{msg.text}</div>
                  </div>
                );
              })}
              {activeMessages.length === 0 && (
                <div style={{ color: "var(--text-muted)", textAlign: "center", marginTop: 40 }}>কোনো বার্তা এখনো নেই</div>
              )}
            </div>
            {activeChatMember && (
              <form onSubmit={handleSendChat} style={{ display: "flex", gap: 8, marginTop: 12 }}>
                <input
                  className="input"
                  value={chatText}
                  onChange={(e) => setChatText(e.target.value)}
                  placeholder="বার্তা লিখুন..."
                />
                <button type="submit" className="btn btn-primary" disabled={busy}>
                  <Send size={15} /> পাঠান
                </button>
              </form>
            )}
          </div>
        </div>
      )}

      {subTab === "SETTINGS" && session.isAdmin && (
        <div className="grid-2">
          <div className="card">
            <h3 className="card-title" style={{ marginBottom: 12 }}>সমিতির সাধারণ সেটিংস</h3>
            <form onSubmit={handleSaveSettings} className="form-grid">
              <div className="form-field full"><label className="form-label">সমিতির নাম (বাংলা)</label><input className="input" value={settingsDraft.societyNameBn} onChange={(e) => setSettingsDraft({ ...settingsDraft, societyNameBn: e.target.value })} required /></div>
              <div className="form-field full"><label className="form-label">সমিতির নাম (ইংরেজি)</label><input className="input" value={settingsDraft.societyNameEn} onChange={(e) => setSettingsDraft({ ...settingsDraft, societyNameEn: e.target.value })} required /></div>
              <div className="form-field"><label className="form-label">ফোন নম্বর</label><input className="input" value={settingsDraft.contactPhone} onChange={(e) => setSettingsDraft({ ...settingsDraft, contactPhone: e.target.value })} /></div>
              <div className="form-field"><label className="form-label">ডিফল্ট ঋণ হার (%)</label><input className="input" type="number" step="0.1" value={settingsDraft.defaultInterestRate} onChange={(e) => setSettingsDraft({ ...settingsDraft, defaultInterestRate: Number(e.target.value) })} /></div>
              <div className="form-field full"><label className="form-label">Cloud Functions Auth URL</label><input className="input" value={backendUrlDraft} onChange={(e) => setBackendUrlDraft(e.target.value)} /></div>
              <div className="form-field full" style={{ flexDirection: "row", gap: 18, alignItems: "center" }}>
                <label><input type="checkbox" checked={settingsDraft.memberHomepageEnabled} onChange={(e) => setSettingsDraft({ ...settingsDraft, memberHomepageEnabled: e.target.checked })} /> মেম্বার পোর্টাল সক্রিয়</label>
                <label><input type="checkbox" checked={settingsDraft.allowMemberLoanRequests} onChange={(e) => setSettingsDraft({ ...settingsDraft, allowMemberLoanRequests: e.target.checked })} /> সদস্য ঋণ আবেদন চালু</label>
              </div>
              <div className="form-field full" style={{ flexDirection: "row", justifyContent: "flex-end" }}>
                <button type="submit" className="btn btn-primary" disabled={busy}>সেটিংস সংরক্ষণ করুন</button>
              </div>
            </form>
          </div>

          <div className="card">
            <h3 className="card-title" style={{ marginBottom: 8 }}>মোবাইল SIM SMS হিস্ট্রি (শুধু দেখার জন্য)</h3>
            <p style={{ fontSize: 12, color: "var(--text-muted)", marginTop: 0 }}>
              সরাসরি SIM SMS পাঠানো শুধুমাত্র Android মোবাইল অ্যাপের মাধ্যমে পরিচালিত হয়। Windows পিসি থেকে অনলাইন নোটিফিকেশন ও সরাসরি চ্যাট ব্যবহার করুন।
            </p>
            <div className="table-wrap">
              <table>
                <thead><tr><th>সদস্য</th><th>নম্বর</th><th>স্ট্যাটাস</th></tr></thead>
                <tbody>
                  {data.smsLogs.slice(0, 12).map((s) => (
                    <tr key={s.id}>
                      <td>{s.recipientName}</td>
                      <td>{s.phoneNumber}</td>
                      <td><span className={`badge ${s.status === "DELIVERED" ? "badge-success" : s.status === "FAILED" ? "badge-danger" : "badge-info"}`}>{s.status}</span></td>
                    </tr>
                  ))}
                  {data.smsLogs.length === 0 && (
                    <tr><td colSpan={3} style={{ textAlign: "center", color: "var(--text-muted)", padding: 18 }}>কোনো SMS লগ নেই</td></tr>
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
