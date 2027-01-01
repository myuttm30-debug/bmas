import React, { useMemo, useState } from "react";
import { Plus, Search, Upload, UserCheck, UserX } from "lucide-react";
import { computeSavingsSummary, formatTaka } from "../lib/calculations.mjs";
import {
  createMemberByAdmin,
  setMemberLoginViaBackend,
  syncMemberPhotoUpload,
  updateMemberProfileAdmin
} from "../services/societyService";
import type { SocietyDataBundle } from "../services/societyService";
import type { AuthSessionState, Member } from "../types/society";

interface MembersViewProps {
  session: AuthSessionState;
  data: SocietyDataBundle;
  onToast: (msg: string) => void;
}

export const MembersView: React.FC<MembersViewProps> = ({ session, data, onToast }) => {
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [selectedMember, setSelectedMember] = useState<Member | null>(null);
  const [showAddModal, setShowAddModal] = useState(false);
  const [busy, setBusy] = useState(false);

  // New Member form
  const [name, setName] = useState("");
  const [memberCode, setMemberCode] = useState("");
  const [phone, setPhone] = useState("");
  const [email, setEmail] = useState("");
  const [address, setAddress] = useState("");
  const [occupation, setOccupation] = useState("");
  const [nidNumber, setNidNumber] = useState("");
  const [initialDeposit, setInitialDeposit] = useState("0");

  const savingsSummary = useMemo(() => computeSavingsSummary(data.savings), [data.savings]);

  const filteredMembers = useMemo(() => {
    const q = search.trim().toLowerCase();
    return data.members.filter((m) => {
      if (statusFilter !== "ALL" && m.status !== statusFilter) return false;
      if (!q) return true;
      return (
        m.name.toLowerCase().includes(q) ||
        m.memberCode.toLowerCase().includes(q) ||
        m.phone.toLowerCase().includes(q) ||
        m.email.toLowerCase().includes(q)
      );
    });
  }, [data.members, search, statusFilter]);

  async function handleCreateMember(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    try {
      await createMemberByAdmin(session, {
        name,
        memberCode: memberCode || undefined,
        phone,
        email,
        address,
        occupation,
        nidNumber,
        initialDeposit: Number(initialDeposit) || 0
      });
      onToast("নতুন সদস্য সফলভাবে যোগ করা হয়েছে।");
      setShowAddModal(false);
      setName("");
      setMemberCode("");
      setPhone("");
      setEmail("");
      setAddress("");
      setOccupation("");
      setNidNumber("");
      setInitialDeposit("0");
    } catch (err) {
      onToast(err instanceof Error ? err.message : "সদস্য যোগ করা যায়নি।");
    } finally {
      setBusy(false);
    }
  }

  async function handlePhotoUpload(member: Member, file: File | undefined) {
    if (!file) return;
    setBusy(true);
    try {
      const url = await syncMemberPhotoUpload(session, member, file);
      setSelectedMember({ ...member, photoUrl: url });
      onToast("সদস্যের ছবি আপলোড সম্পন্ন হয়েছে।");
    } catch (err) {
      onToast(err instanceof Error ? err.message : "ছবি আপলোড ব্যর্থ হয়েছে।");
    } finally {
      setBusy(false);
    }
  }

  async function handleToggleLogin(member: Member) {
    setBusy(true);
    try {
      const next = !(member.loginEnabled ?? true);
      await setMemberLoginViaBackend(member, next);
      onToast(`${member.name}-এর লগইন ${next ? "চালু" : "বন্ধ"} করা হয়েছে।`);
    } catch (err) {
      onToast(err instanceof Error ? err.message : "আপডেট ব্যর্থ হয়েছে।");
    } finally {
      setBusy(false);
    }
  }

  async function handleUpdateSelectedStatus(member: Member, status: Member["status"]) {
    setBusy(true);
    try {
      await updateMemberProfileAdmin(session, member, { status });
      setSelectedMember({ ...member, status });
      onToast("সদস্যের স্ট্যাটাস হালনাগাদ হয়েছে।");
    } catch (err) {
      onToast(err instanceof Error ? err.message : "স্ট্যাটাস আপডেট ব্যর্থ হয়েছে।");
    } finally {
      setBusy(false);
    }
  }

  if (!session.isAdmin) {
    const me = data.currentMember;
    const netSavings = me ? savingsSummary.memberTotals.get(me.id)?.net ?? me.totalSavings : 0;
    return (
      <div className="card" style={{ maxWidth: 720 }}>
        <h3 className="card-title" style={{ marginBottom: 14 }}>আমার সদস্য প্রোফাইল</h3>
        {me ? (
          <div style={{ display: "grid", gridTemplateColumns: "140px 1fr", gap: 20, alignItems: "start" }}>
            <div>
              {me.photoUrl ? (
                <img
                  src={me.photoUrl}
                  alt={me.name}
                  style={{ width: 130, height: 130, borderRadius: 16, objectFit: "cover", border: "1px solid var(--border)" }}
                />
              ) : (
                <div style={{ width: 130, height: 130, borderRadius: 16, background: "var(--primary-soft)", display: "flex", alignItems: "center", justifyContent: "center", fontSize: 36, fontWeight: 800, color: "var(--primary-dark)" }}>
                  {me.name.slice(0, 1)}
                </div>
              )}
            </div>
            <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 12 }}>
              <div><div className="kpi-label">নাম</div><strong>{me.name}</strong></div>
              <div><div className="kpi-label">সদস্য আইডি</div><strong>{me.memberCode}</strong></div>
              <div><div className="kpi-label">মোবাইল</div><strong>{me.phone || "—"}</strong></div>
              <div><div className="kpi-label">ইমেইল</div><strong>{me.email || "—"}</strong></div>
              <div><div className="kpi-label">ঠিকানা</div><strong>{me.address || "—"}</strong></div>
              <div><div className="kpi-label">বর্তমান মোট সঞ্চয়</div><strong style={{ color: "var(--primary-dark)" }}>{formatTaka(netSavings, true)}</strong></div>
              <div><div className="kpi-label">সদস্যপদ মেয়াদ</div><strong>{me.membershipExpiryDate || "নিয়মিত"}</strong></div>
              <div><div className="kpi-label">স্ট্যাটাস</div><span className="badge badge-success">{me.status}</span></div>
            </div>
          </div>
        ) : (
          <p style={{ color: "var(--text-muted)" }}>আপনার ইমেইল বা অ্যাকাউন্টের সাথে কোনো অনুমোদিত সদস্য প্রোফাইল এখনো যুক্ত হয়নি।</p>
        )}
      </div>
    );
  }

  return (
    <div>
      <div className="toolbar">
        <div className="toolbar-group" style={{ flex: 1, minWidth: 280 }}>
          <div style={{ position: "relative", flex: 1, maxWidth: 380 }}>
            <Search size={15} style={{ position: "absolute", left: 11, top: 11, color: "var(--text-muted)" }} />
            <input
              className="input"
              style={{ paddingLeft: 34 }}
              placeholder="নাম, সদস্য কোড, ফোন বা ইমেইল খুঁজুন..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
          <select className="select" style={{ width: 170 }} value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
            <option value="ALL">সকল স্ট্যাটাস</option>
            <option value="ACTIVE">সক্রিয় (ACTIVE)</option>
            <option value="PENDING">পেন্ডিং</option>
            <option value="INACTIVE">নিষ্ক্রিয়</option>
            <option value="EXPIRED">মেয়াদোত্তীর্ণ</option>
          </select>
        </div>

        <button type="button" className="btn btn-primary" onClick={() => setShowAddModal(true)}>
          <Plus size={16} /> নতুন সদস্য যোগ করুন
        </button>
      </div>

      <div className="card">
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>সদস্য</th>
                <th>যোগাযোগ</th>
                <th>মোট সঞ্চয় (Ledger)</th>
                <th>মোট ঋণ / পরিশোধ</th>
                <th>স্ট্যাটাস</th>
                <th>অ্যাকশন</th>
              </tr>
            </thead>
            <tbody>
              {filteredMembers.map((m) => {
                const ledgerNet = savingsSummary.memberTotals.get(m.id)?.net;
                const displaySavings = ledgerNet !== undefined ? ledgerNet : m.totalSavings;
                return (
                  <tr key={m.id}>
                    <td>
                      <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
                        {m.photoUrl ? (
                          <img src={m.photoUrl} alt={m.name} style={{ width: 38, height: 38, borderRadius: 10, objectFit: "cover" }} />
                        ) : (
                          <div style={{ width: 38, height: 38, borderRadius: 10, background: "var(--primary-soft)", color: "var(--primary-dark)", display: "flex", alignItems: "center", justifyContent: "center", fontWeight: 800 }}>
                            {m.name.slice(0, 1)}
                          </div>
                        )}
                        <div>
                          <div style={{ fontWeight: 700 }}>{m.name}</div>
                          <div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>{m.memberCode} • যোগদান: {m.joiningDate}</div>
                        </div>
                      </div>
                    </td>
                    <td>
                      <div>{m.phone || "—"}</div>
                      <div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>{m.email || "ইমেইল নেই"}</div>
                    </td>
                    <td style={{ fontWeight: 800, color: "var(--primary-dark)" }}>{formatTaka(displaySavings, true)}</td>
                    <td>
                      <div>নেওয়া: {formatTaka(m.totalLoanTaken, true)}</div>
                      <div style={{ fontSize: 11.5, color: "var(--success)" }}>পরিশোধ: {formatTaka(m.totalLoanRepaid, true)}</div>
                    </td>
                    <td>
                      <span className={`badge ${m.status === "ACTIVE" ? "badge-success" : m.status === "PENDING" ? "badge-warning" : "badge-danger"}`}>
                        {m.status}
                      </span>
                    </td>
                    <td>
                      <div style={{ display: "flex", gap: 6 }}>
                        <button type="button" className="btn btn-secondary btn-sm" onClick={() => setSelectedMember(m)}>
                          বিস্তারিত
                        </button>
                        <button type="button" className="btn btn-secondary btn-sm" disabled={busy} onClick={() => handleToggleLogin(m)}>
                          {(m.loginEnabled ?? true) ? <UserX size={13} /> : <UserCheck size={13} />}
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })}
              {filteredMembers.length === 0 && (
                <tr>
                  <td colSpan={6} style={{ textAlign: "center", color: "var(--text-muted)", padding: 24 }}>
                    কোনো সদস্য পাওয়া যায়নি
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {selectedMember && (
        <div className="modal-backdrop" onClick={() => setSelectedMember(null)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <div className="card-header">
              <h3 className="card-title">{selectedMember.name} ({selectedMember.memberCode})</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setSelectedMember(null)}>বন্ধ</button>
            </div>
            <div style={{ display: "flex", gap: 16, alignItems: "center", marginBottom: 16 }}>
              {selectedMember.photoUrl ? (
                <img src={selectedMember.photoUrl} alt={selectedMember.name} style={{ width: 84, height: 84, borderRadius: 14, objectFit: "cover" }} />
              ) : (
                <div style={{ width: 84, height: 84, borderRadius: 14, background: "var(--primary-soft)", display: "flex", alignItems: "center", justifyContent: "center", fontSize: 28, fontWeight: 800 }}>
                  {selectedMember.name.slice(0, 1)}
                </div>
              )}
              <div>
                <label className="btn btn-secondary btn-sm" style={{ cursor: "pointer" }}>
                  <Upload size={14} /> প্রোফাইল ছবি আপলোড
                  <input
                    type="file"
                    accept="image/jpeg,image/png,image/webp"
                    style={{ display: "none" }}
                    onChange={(e) => handlePhotoUpload(selectedMember, e.target.files?.[0])}
                  />
                </label>
                <div style={{ fontSize: 11.5, color: "var(--text-muted)", marginTop: 6 }}>JPG/PNG/WebP সর্বোচ্চ ১৫ MB</div>
              </div>
            </div>
            <div className="form-grid">
              <div><div className="form-label">ফোন</div><strong>{selectedMember.phone || "—"}</strong></div>
              <div><div className="form-label">ইমেইল</div><strong>{selectedMember.email || "—"}</strong></div>
              <div className="full"><div className="form-label">ঠিকানা</div><strong>{selectedMember.address || "—"}</strong></div>
              <div><div className="form-label">পেশা / NID</div><strong>{selectedMember.occupation || "—"} / {selectedMember.nidNumber || "—"}</strong></div>
              <div><div className="form-label">বর্তমান সঞ্চয়</div><strong>{formatTaka(savingsSummary.memberTotals.get(selectedMember.id)?.net ?? selectedMember.totalSavings, true)}</strong></div>
            </div>
            <div style={{ marginTop: 18, display: "flex", gap: 8, flexWrap: "wrap" }}>
              {(["ACTIVE", "INACTIVE", "PENDING"] as const).map((st) => (
                <button
                  key={st}
                  type="button"
                  disabled={busy || selectedMember.status === st}
                  className={`btn btn-sm ${selectedMember.status === st ? "btn-primary" : "btn-secondary"}`}
                  onClick={() => handleUpdateSelectedStatus(selectedMember, st)}
                >
                  {st}
                </button>
              ))}
            </div>
          </div>
        </div>
      )}

      {showAddModal && (
        <div className="modal-backdrop" onClick={() => setShowAddModal(false)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <div className="card-header">
              <h3 className="card-title">নতুন সদস্য নিবন্ধন</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setShowAddModal(false)}>বাতিল</button>
            </div>
            <form onSubmit={handleCreateMember} className="form-grid">
              <div className="form-field full">
                <label className="form-label">পূর্ণ নাম *</label>
                <input className="input" value={name} onChange={(e) => setName(e.target.value)} required />
              </div>
              <div className="form-field">
                <label className="form-label">সদস্য কোড (ঐচ্ছিক)</label>
                <input className="input" value={memberCode} onChange={(e) => setMemberCode(e.target.value)} placeholder="স্বয়ংক্রিয় হবে" />
              </div>
              <div className="form-field">
                <label className="form-label">মোবাইল নম্বর *</label>
                <input className="input" value={phone} onChange={(e) => setPhone(e.target.value)} required />
              </div>
              <div className="form-field">
                <label className="form-label">ইমেইল (Google সাইন-ইনের জন্য)</label>
                <input className="input" type="email" value={email} onChange={(e) => setEmail(e.target.value)} />
              </div>
              <div className="form-field">
                <label className="form-label">প্রারম্ভিক জমা (৳)</label>
                <input className="input" type="number" min="0" value={initialDeposit} onChange={(e) => setInitialDeposit(e.target.value)} />
              </div>
              <div className="form-field">
                <label className="form-label">পেশা</label>
                <input className="input" value={occupation} onChange={(e) => setOccupation(e.target.value)} />
              </div>
              <div className="form-field">
                <label className="form-label">NID নম্বর</label>
                <input className="input" value={nidNumber} onChange={(e) => setNidNumber(e.target.value)} />
              </div>
              <div className="form-field full">
                <label className="form-label">ঠিকানা *</label>
                <input className="input" value={address} onChange={(e) => setAddress(e.target.value)} required />
              </div>
              <div className="form-field full" style={{ flexDirection: "row", justifyContent: "flex-end", marginTop: 6 }}>
                <button type="submit" className="btn btn-primary" disabled={busy}>
                  {busy ? "সংরক্ষণ হচ্ছে..." : "সদস্য সংরক্ষণ করুন"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
