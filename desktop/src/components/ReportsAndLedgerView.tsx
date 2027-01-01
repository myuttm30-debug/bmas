import React, { useMemo, useState } from "react";
import { Download, Plus, Printer } from "lucide-react";
import { buildSavingsCsv, computeSavingsSummary, csvEscape, formatTaka, todayIsoDate } from "../lib/calculations.mjs";
import { createExpenseOrIncomeAdmin, reviewMemberRequestAdmin, submitMemberRequest, type SocietyDataBundle } from "../services/societyService";
import type { AuthSessionState } from "../types/society";

interface ReportsAndLedgerViewProps {
  session: AuthSessionState;
  data: SocietyDataBundle;
  onToast: (msg: string) => void;
}

export const ReportsAndLedgerView: React.FC<ReportsAndLedgerViewProps> = ({ session, data, onToast }) => {
  const [tab, setTab] = useState<"REPORTS" | "LEDGER" | "REQUESTS" | "LOGS">("REPORTS");
  const [busy, setBusy] = useState(false);

  const [entryType, setEntryType] = useState<"EXPENSE" | "INCOME">("EXPENSE");
  const [category, setCategory] = useState("OFFICE_RENT");
  const [amount, setAmount] = useState("");
  const [description, setDescription] = useState("");

  // Member request form
  const [reqType, setReqType] = useState<"LOAN" | "WITHDRAWAL" | "OTHER">("LOAN");
  const [reqAmount, setReqAmount] = useState("5000");
  const [reqReason, setReqReason] = useState("");

  const savingsSummary = useMemo(() => computeSavingsSummary(data.savings), [data.savings]);
  const totalExpenses = useMemo(
    () => data.expenses.filter((e) => (e.entryType || "EXPENSE") === "EXPENSE").reduce((s, e) => s + Number(e.amount || 0), 0),
    [data.expenses]
  );
  const totalOtherIncome = useMemo(
    () => data.expenses.filter((e) => e.entryType === "INCOME").reduce((s, e) => s + Number(e.amount || 0), 0),
    [data.expenses]
  );
  const totalLoanRepaid = useMemo(
    () => data.loans.reduce((s, l) => s + Number(l.paidAmount || 0), 0),
    [data.loans]
  );
  const totalLoanDisbursed = useMemo(
    () => data.loans.filter((l) => ["ACTIVE", "OVERDUE", "COMPLETED"].includes(l.status)).reduce((s, l) => s + Number(l.principalAmount || 0), 0),
    [data.loans]
  );

  async function saveCsv(defaultFileName: string, content: string) {
    if (window.bmasDesktop?.saveExport) {
      const res = await window.bmasDesktop.saveExport({ defaultFileName, content });
      if (res.ok) onToast(`রিপোর্ট সংরক্ষিত: ${res.filePath}`);
    } else {
      const blob = new Blob(["\uFEFF" + content], { type: "text/csv;charset=utf-8" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = defaultFileName;
      a.click();
      URL.revokeObjectURL(url);
    }
  }

  async function handlePrintPdf() {
    if (window.bmasDesktop?.printPage) {
      await window.bmasDesktop.printPage();
    } else {
      window.print();
    }
  }

  function exportMembersCsv() {
    const header = "Member Code,Name,Phone,Email,Status,Net Savings,Loan Taken,Loan Repaid\n";
    const rows = data.members.map((m) =>
      [
        csvEscape(m.memberCode),
        csvEscape(m.name),
        csvEscape(m.phone),
        csvEscape(m.email),
        csvEscape(m.status),
        savingsSummary.memberTotals.get(m.id)?.net ?? m.totalSavings,
        m.totalLoanTaken,
        m.totalLoanRepaid
      ].join(",")
    );
    saveCsv(`bmas-members-${todayIsoDate()}.csv`, header + rows.join("\n"));
  }

  async function handleAddLedger(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    try {
      const code = await createExpenseOrIncomeAdmin(session, {
        entryType,
        category,
        amount: Number(amount),
        expenseDate: todayIsoDate(),
        description
      });
      onToast(`হিসাব এন্ট্রি যুক্ত হয়েছে (${code})।`);
      setAmount("");
      setDescription("");
    } catch (err) {
      onToast(err instanceof Error ? err.message : "এন্ট্রি যোগ করা যায়নি।");
    } finally {
      setBusy(false);
    }
  }

  async function handleSubmitMemberReq(e: React.FormEvent) {
    e.preventDefault();
    if (!data.currentMember) {
      onToast("সদস্য প্রোফাইল পাওয়া যায়নি।");
      return;
    }
    setBusy(true);
    try {
      const code = await submitMemberRequest(session, data.currentMember, {
        requestType: reqType,
        amount: Number(reqAmount),
        durationMonths: 6,
        reason: reqReason
      });
      onToast(`আবেদন পাঠানো হয়েছে (${code})।`);
      setReqReason("");
    } catch (err) {
      onToast(err instanceof Error ? err.message : "আবেদন ব্যর্থ হয়েছে।");
    } finally {
      setBusy(false);
    }
  }

  return (
    <div>
      <div className="tab-strip no-print">
        <button type="button" className={`tab-btn ${tab === "REPORTS" ? "active" : ""}`} onClick={() => setTab("REPORTS")}>আর্থিক রিপোর্ট ও প্রিন্ট</button>
        {session.isAdmin && <button type="button" className={`tab-btn ${tab === "LEDGER" ? "active" : ""}`} onClick={() => setTab("LEDGER")}>আয়-ব্যয় ও মানি লেজার</button>}
        <button type="button" className={`tab-btn ${tab === "REQUESTS" ? "active" : ""}`} onClick={() => setTab("REQUESTS")}>সদস্য আবেদন ({data.requests.length})</button>
        {session.isAdmin && <button type="button" className={`tab-btn ${tab === "LOGS" ? "active" : ""}`} onClick={() => setTab("LOGS")}>অডিট লগ ({data.activityLogs.length})</button>}
      </div>

      {tab === "REPORTS" && (
        <div>
          <div className="toolbar no-print">
            <div style={{ fontWeight: 700, fontSize: 15 }}>সমিতির সমন্বিত আর্থিক বিবরণী</div>
            <div className="toolbar-group">
              <button type="button" className="btn btn-secondary" onClick={() => saveCsv(`bmas-savings-${todayIsoDate()}.csv`, buildSavingsCsv(data.savings, savingsSummary.memberTotals))}>
                <Download size={15} /> সঞ্চয় CSV
              </button>
              {session.isAdmin && (
                <button type="button" className="btn btn-secondary" onClick={exportMembersCsv}>
                  <Download size={15} /> সদস্য তালিকা CSV
                </button>
              )}
              <button type="button" className="btn btn-primary" onClick={handlePrintPdf}>
                <Printer size={15} /> প্রিন্ট / PDF সংরক্ষণ
              </button>
            </div>
          </div>

          <div className="card">
            <div style={{ display: "flex", justifyContent: "space-between", borderBottom: "2px solid var(--border)", paddingBottom: 12, marginBottom: 16 }}>
              <div>
                <h2 style={{ margin: 0, fontSize: 19 }}>{data.settings.societyNameBn}</h2>
                <div style={{ fontSize: 12.5, color: "var(--text-muted)" }}>{data.settings.address} • তারিখ: {todayIsoDate()}</div>
              </div>
              <div style={{ textAlign: "right", fontSize: 12.5, color: "var(--text-muted)" }}>
                ডেস্কটপ রিপোর্ট<br />{session.displayName}
              </div>
            </div>

            <div className="grid-kpi">
              <div className="card"><div className="kpi-label">মোট সঞ্চয় জমা</div><div className="kpi-value">{formatTaka(savingsSummary.totalDeposits, true)}</div></div>
              <div className="card"><div className="kpi-label">মোট সঞ্চয় উত্তোলন</div><div className="kpi-value">{formatTaka(savingsSummary.totalWithdrawals, true)}</div></div>
              <div className="card"><div className="kpi-label">বর্তমান নিট সঞ্চয়</div><div className="kpi-value" style={{ color: "var(--primary-dark)" }}>{formatTaka(savingsSummary.netSavings, true)}</div></div>
              <div className="card"><div className="kpi-label">মোট ঋণ বিতরণ / আদায়</div><div className="kpi-value">{formatTaka(totalLoanDisbursed, true)}</div><div className="kpi-sub">আদায়: {formatTaka(totalLoanRepaid, true)}</div></div>
              {session.isAdmin && (
                <div className="card"><div className="kpi-label">সমিতির ব্যয় / অন্যান্য আয়</div><div className="kpi-value">{formatTaka(totalExpenses, true)}</div><div className="kpi-sub">অন্যান্য আয়: {formatTaka(totalOtherIncome, true)}</div></div>
              )}
            </div>
          </div>
        </div>
      )}

      {tab === "LEDGER" && session.isAdmin && (
        <div className="grid-2">
          <div className="card">
            <h3 className="card-title" style={{ marginBottom: 12 }}>নতুন আয় বা ব্যয় লিখুন</h3>
            <form onSubmit={handleAddLedger} className="form-grid">
              <div className="form-field">
                <label className="form-label">ধরন</label>
                <select className="select" value={entryType} onChange={(e) => {
                  const val = e.target.value as "EXPENSE" | "INCOME";
                  setEntryType(val);
                  setCategory(val === "EXPENSE" ? "OFFICE_RENT" : "MEMBER_FEE");
                }}>
                  <option value="EXPENSE">ব্যয় (EXPENSE)</option>
                  <option value="INCOME">আয় (INCOME)</option>
                </select>
              </div>
              <div className="form-field">
                <label className="form-label">খাত</label>
                <select className="select" value={category} onChange={(e) => setCategory(e.target.value)}>
                  {entryType === "EXPENSE" ? (
                    <>
                      <option value="OFFICE_RENT">অফিস ভাড়া</option>
                      <option value="UTILITIES">বিদ্যুৎ ও ইন্টারনেট</option>
                      <option value="SALARY">বেতন</option>
                      <option value="EVENT">সভা ও অনুষ্ঠান</option>
                      <option value="OTHER">অন্যান্য ব্যয়</option>
                    </>
                  ) : (
                    <>
                      <option value="MEMBER_FEE">সদস্য ফি</option>
                      <option value="ADMISSION_FEE">ভর্তি ফি</option>
                      <option value="SERVICE_CHARGE">সার্ভিস চার্জ</option>
                      <option value="FINE">জরিমানা</option>
                      <option value="OTHER">অন্যান্য আয়</option>
                    </>
                  )}
                </select>
              </div>
              <div className="form-field"><label className="form-label">পরিমাণ (৳)</label><input className="input" type="number" min="1" value={amount} onChange={(e) => setAmount(e.target.value)} required /></div>
              <div className="form-field"><label className="form-label">বিবরণ</label><input className="input" value={description} onChange={(e) => setDescription(e.target.value)} required /></div>
              <div className="form-field full" style={{ flexDirection: "row", justifyContent: "flex-end" }}>
                <button type="submit" className="btn btn-primary" disabled={busy}><Plus size={15} /> যুক্ত করুন</button>
              </div>
            </form>
          </div>

          <div className="card">
            <h3 className="card-title" style={{ marginBottom: 12 }}>সাম্প্রতিক আয়-ব্যয় তালিকা</h3>
            <div className="table-wrap">
              <table>
                <thead><tr><th>তারিখ / খাত</th><th>বিবরণ</th><th style={{ textAlign: "right" }}>পরিমাণ</th></tr></thead>
                <tbody>
                  {data.expenses.slice(0, 20).map((ex) => (
                    <tr key={ex.id}>
                      <td><div>{ex.expenseDate}</div><div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>{ex.category}</div></td>
                      <td>{ex.description}</td>
                      <td style={{ textAlign: "right", fontWeight: 700, color: ex.entryType === "INCOME" ? "var(--success)" : "var(--danger)" }}>
                        {ex.entryType === "INCOME" ? "+" : "-"}{formatTaka(ex.amount, true)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {tab === "REQUESTS" && (
        <div className="grid-2">
          {!session.isAdmin && data.currentMember && (
            <div className="card">
              <h3 className="card-title" style={{ marginBottom: 12 }}>নতুন আবেদন পাঠান</h3>
              <form onSubmit={handleSubmitMemberReq} className="form-grid">
                <div className="form-field">
                  <label className="form-label">আবেদনের ধরন</label>
                  <select className="select" value={reqType} onChange={(e) => setReqType(e.target.value as "LOAN" | "WITHDRAWAL" | "OTHER")}>
                    <option value="LOAN">ঋণ আবেদন</option>
                    <option value="WITHDRAWAL">সঞ্চয় উত্তোলন</option>
                    <option value="OTHER">অন্যান্য</option>
                  </select>
                </div>
                <div className="form-field"><label className="form-label">টাকার পরিমাণ (৳)</label><input className="input" type="number" value={reqAmount} onChange={(e) => setReqAmount(e.target.value)} /></div>
                <div className="form-field full"><label className="form-label">কারণ / বিবরণ</label><textarea className="textarea" rows={3} value={reqReason} onChange={(e) => setReqReason(e.target.value)} required /></div>
                <div className="form-field full" style={{ flexDirection: "row", justifyContent: "flex-end" }}>
                  <button type="submit" className="btn btn-primary" disabled={busy}>আবেদন জমা দিন</button>
                </div>
              </form>
            </div>
          )}

          <div className="card" style={{ gridColumn: session.isAdmin ? "1 / -1" : undefined }}>
            <h3 className="card-title" style={{ marginBottom: 12 }}>সদস্যদের আবেদন তালিকা</h3>
            <div className="table-wrap">
              <table>
                <thead><tr><th>সদস্য</th><th>ধরন ও পরিমাণ</th><th>কারণ</th><th>স্ট্যাটাস</th>{session.isAdmin && <th>সিদ্ধান্ত</th>}</tr></thead>
                <tbody>
                  {data.requests.map((r) => (
                    <tr key={r.id}>
                      <td><strong>{r.memberName}</strong><div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>{r.requestCode}</div></td>
                      <td>{r.requestType} — {formatTaka(r.amount, true)}</td>
                      <td>{r.reason}</td>
                      <td><span className={`badge ${r.status === "APPROVED" ? "badge-success" : r.status === "REJECTED" ? "badge-danger" : "badge-warning"}`}>{r.status}</span></td>
                      {session.isAdmin && (
                        <td>
                          {r.status === "PENDING" && (
                            <div style={{ display: "flex", gap: 6 }}>
                              <button type="button" className="btn btn-primary btn-sm" onClick={() => reviewMemberRequestAdmin(session, r, "APPROVED", "ডেস্কটপ থেকে অনুমোদিত")}>অনুমোদন</button>
                              <button type="button" className="btn btn-danger btn-sm" onClick={() => reviewMemberRequestAdmin(session, r, "REJECTED", "ডেস্কটপ থেকে বাতিল")}>বাতিল</button>
                            </div>
                          )}
                        </td>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {tab === "LOGS" && session.isAdmin && (
        <div className="card">
          <h3 className="card-title" style={{ marginBottom: 12 }}>সিস্টেম অডিট লগ</h3>
          <div className="table-wrap">
            <table>
              <thead><tr><th>অ্যাকশন</th><th>বিস্তারিত</th><th>সম্পাদনকারী</th></tr></thead>
              <tbody>
                {data.activityLogs.slice(0, 40).map((log) => (
                  <tr key={log.id}>
                    <td><span className="badge badge-info">{log.action}</span></td>
                    <td>{log.details}</td>
                    <td>{log.actorName} ({log.actorRole})</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
};
