import React, { useMemo, useState } from "react";
import { Download, Plus, Search, Trash2 } from "lucide-react";
import {
  SAVINGS_TERM_META,
  buildSavingsCsv,
  calculateSavingsEndDate,
  computeSavingsSummary,
  formatSavingsTypeAndDurationBn,
  formatTaka,
  parsePositiveSavingsDuration,
  todayIsoDate
} from "../lib/calculations.mjs";
import { deleteSavingsTransactionAdmin, recordSavingsTransaction, type SocietyDataBundle } from "../services/societyService";
import type { AuthSessionState, PaymentMethod, SavingsTransaction } from "../types/society";

interface SavingsViewProps {
  session: AuthSessionState;
  data: SocietyDataBundle;
  onToast: (msg: string) => void;
}

export const SavingsView: React.FC<SavingsViewProps> = ({ session, data, onToast }) => {
  const [search, setSearch] = useState("");
  const [typeFilter, setTypeFilter] = useState("ALL");
  const [showModal, setShowModal] = useState(false);
  const [busy, setBusy] = useState(false);

  const [memberId, setMemberId] = useState("");
  const [txType, setTxType] = useState<"DEPOSIT" | "WITHDRAWAL">("DEPOSIT");
  const [amount, setAmount] = useState("");
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>("CASH");
  const [depositDate, setDepositDate] = useState(() => todayIsoDate());
  const [savingsType, setSavingsType] = useState<"DAILY" | "WEEKLY" | "MONTHLY">("MONTHLY");
  const [durationInput, setDurationInput] = useState("");
  const [description, setDescription] = useState("");

  const todayIso = todayIsoDate();
  const summary = useMemo(() => computeSavingsSummary(data.savings, todayIso), [data.savings, todayIso]);

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    return data.savings.filter((tx) => {
      if (typeFilter !== "ALL" && tx.type !== typeFilter) return false;
      if (!q) return true;
      return (
        tx.memberName.toLowerCase().includes(q) ||
        tx.memberCode.toLowerCase().includes(q) ||
        tx.transactionCode.toLowerCase().includes(q) ||
        tx.description.toLowerCase().includes(q)
      );
    });
  }, [data.savings, search, typeFilter]);

  async function handleExportCsv() {
    const csv = buildSavingsCsv(filtered, summary.memberTotals);
    if (window.bmasDesktop?.saveExport) {
      const res = await window.bmasDesktop.saveExport({
        defaultFileName: `bmas-savings-${todayIso}.csv`,
        content: csv
      });
      if (res.ok) onToast(`CSV সংরক্ষণ সম্পন্ন: ${res.filePath}`);
    } else {
      const blob = new Blob(["\uFEFF" + csv], { type: "text/csv;charset=utf-8" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = `bmas-savings-${todayIso}.csv`;
      a.click();
      URL.revokeObjectURL(url);
    }
  }

  const parsedDuration = useMemo(() => parsePositiveSavingsDuration(durationInput), [durationInput]);
  const calculatedEndDate = useMemo(
    () => (txType === "DEPOSIT" && parsedDuration ? calculateSavingsEndDate(depositDate, savingsType, parsedDuration) : ""),
    [txType, depositDate, savingsType, parsedDuration]
  );

  async function handleCreateSavings(e: React.FormEvent) {
    e.preventDefault();
    const member = data.members.find((m) => m.id === memberId);
    if (!member) {
      onToast("একজন সদস্য নির্বাচন করুন।");
      return;
    }
    if (txType === "DEPOSIT" && !parsedDuration) {
      onToast("মেয়াদের ঘরে ১ বা তার বেশি ধনাত্মক পূর্ণসংখ্যা লিখুন।");
      return;
    }
    setBusy(true);
    try {
      const code = await recordSavingsTransaction(session, {
        member,
        type: txType,
        amount: Number(amount),
        paymentMethod,
        depositDate,
        description,
        savingsType: txType === "DEPOSIT" ? savingsType : undefined,
        durationCount: txType === "DEPOSIT" && parsedDuration ? parsedDuration : undefined,
        startDate: txType === "DEPOSIT" ? depositDate : undefined,
        endDate: txType === "DEPOSIT" ? calculatedEndDate : undefined
      });
      onToast(`সঞ্চয় লেনদেন সম্পন্ন (${code})।`);
      setShowModal(false);
      setAmount("");
      setDurationInput("");
      setDescription("");
    } catch (err) {
      onToast(err instanceof Error ? err.message : "লেনদেন সংরক্ষণ ব্যর্থ হয়েছে।");
    } finally {
      setBusy(false);
    }
  }

  async function handleDelete(tx: SavingsTransaction) {
    if (!window.confirm(`আপনি কি ${tx.memberName}-এর ${formatTaka(tx.amount, true)} লেনদেন (${tx.transactionCode}) মুছে ফেলতে চান?`)) {
      return;
    }
    setBusy(true);
    try {
      await deleteSavingsTransactionAdmin(session, tx);
      onToast("লেনদেন মুছে ফেলা হয়েছে এবং সদস্যের ব্যালেন্স সমন্বয় করা হয়েছে।");
    } catch (err) {
      onToast(err instanceof Error ? err.message : "মুছে ফেলা যায়নি।");
    } finally {
      setBusy(false);
    }
  }

  return (
    <div>
      <div className="card" style={{ marginBottom: 18, background: "linear-gradient(125deg, #0b4a43 0%, #0f766e 100%)", color: "#ffffff" }}>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 16 }}>
          <div>
            <div style={{ fontSize: 13, opacity: 0.88, fontWeight: 600 }}>
              {session.isAdmin ? "সঞ্চয় সারসংক্ষেপ (সকল সদস্য — লাইভ লেজার)" : "আমার মোট সঞ্চয় সারসংক্ষেপ"}
            </div>
            <div style={{ fontSize: 30, fontWeight: 800, marginTop: 4 }}>{formatTaka(summary.netSavings, true)}</div>
            <div style={{ fontSize: 12.5, opacity: 0.9, marginTop: 4 }}>বৈধ লেনদেন: {summary.transactionCount}টি</div>
          </div>

          <div style={{ display: "flex", gap: 16, flexWrap: "wrap" }}>
            <div style={{ background: "rgba(255,255,255,0.12)", padding: "10px 16px", borderRadius: 12 }}>
              <div style={{ fontSize: 11.5, opacity: 0.85 }}>মোট জমা</div>
              <div style={{ fontSize: 18, fontWeight: 800 }}>{formatTaka(summary.totalDeposits, true)}</div>
            </div>
            <div style={{ background: "rgba(255,255,255,0.12)", padding: "10px 16px", borderRadius: 12 }}>
              <div style={{ fontSize: 11.5, opacity: 0.85 }}>মোট উত্তোলন</div>
              <div style={{ fontSize: 18, fontWeight: 800 }}>{formatTaka(summary.totalWithdrawals, true)}</div>
            </div>
            <div style={{ background: "rgba(255,255,255,0.12)", padding: "10px 16px", borderRadius: 12 }}>
              <div style={{ fontSize: 11.5, opacity: 0.85 }}>আজকের জমা</div>
              <div style={{ fontSize: 18, fontWeight: 800 }}>{formatTaka(summary.todayDeposits, true)}</div>
            </div>
          </div>
        </div>
      </div>

      <div className="toolbar no-print">
        <div className="toolbar-group" style={{ flex: 1 }}>
          <div style={{ position: "relative", flex: 1, maxWidth: 340 }}>
            <Search size={15} style={{ position: "absolute", left: 11, top: 11, color: "var(--text-muted)" }} />
            <input
              className="input"
              style={{ paddingLeft: 34 }}
              placeholder="সদস্যের নাম, কোড বা লেনদেন আইডি..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
          <select className="select" style={{ width: 160 }} value={typeFilter} onChange={(e) => setTypeFilter(e.target.value)}>
            <option value="ALL">সকল ধরন</option>
            <option value="DEPOSIT">শুধু জমা</option>
            <option value="WITHDRAWAL">শুধু উত্তোলন</option>
          </select>
        </div>

        <div className="toolbar-group">
          <button type="button" className="btn btn-secondary" onClick={handleExportCsv}>
            <Download size={15} /> CSV এক্সপোর্ট
          </button>
          {session.isAdmin && (
            <button type="button" className="btn btn-primary" onClick={() => setShowModal(true)}>
              <Plus size={15} /> নতুন সঞ্চয় জমা / উত্তোলন
            </button>
          )}
        </div>
      </div>

      <div className="card">
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>সদস্য ও কোড</th>
                <th>লেনদেন আইডি / তারিখ</th>
                <th>বিবরণ</th>
                <th style={{ textAlign: "right" }}>পরিমাণ • মাধ্যম • মোট সঞ্চয়</th>
                {session.isAdmin && <th style={{ textAlign: "center" }}>মুছুন</th>}
              </tr>
            </thead>
            <tbody>
              {filtered.map((tx) => {
                const memberNet = summary.memberTotals.get(tx.memberId)?.net ?? 0;
                const termLabel = formatSavingsTypeAndDurationBn(tx.savingsType, tx.durationCount);
                const startDisp = termLabel ? (tx.startDate || tx.depositDate) : "";
                const endDisp = termLabel
                  ? (tx.endDate || calculateSavingsEndDate(startDisp, tx.savingsType, tx.durationCount))
                  : "";
                return (
                  <tr key={tx.id}>
                    <td>
                      <div style={{ fontWeight: 700 }}>{tx.memberName}</div>
                      <div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>{tx.memberCode}</div>
                    </td>
                    <td>
                      <div style={{ fontWeight: 600 }}>{tx.transactionCode}</div>
                      <div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>{tx.depositDate}</div>
                    </td>
                    <td>
                      <div>{tx.description || "—"}</div>
                      {termLabel && (
                        <div style={{ display: "flex", alignItems: "center", gap: 6, flexWrap: "wrap", marginTop: 4 }}>
                          <span className="badge badge-success">{termLabel}</span>
                          {endDisp && (
                            <span style={{ fontSize: 11.5, color: "var(--text-muted)" }}>
                              মেয়াদ: {startDisp} → {endDisp}
                            </span>
                          )}
                        </div>
                      )}
                      {tx.receiptNumber && (
                        <div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>রসিদ: {tx.receiptNumber}</div>
                      )}
                    </td>
                    <td className="amount-cell">
                      <div className="amount-main" style={{ color: tx.type === "DEPOSIT" ? "var(--success)" : "var(--danger)" }}>
                        {tx.type === "DEPOSIT" ? "+" : "-"}{formatTaka(tx.amount, true)}
                      </div>
                      <div style={{ marginTop: 3 }}>
                        <span className="badge badge-info">{tx.paymentMethod}</span>
                      </div>
                      <div className="amount-total-line">মোট সঞ্চয়: {formatTaka(memberNet, true)}</div>
                    </td>
                    {session.isAdmin && (
                      <td style={{ textAlign: "center" }}>
                        <button
                          type="button"
                          className="btn btn-danger btn-sm"
                          disabled={busy}
                          onClick={() => handleDelete(tx)}
                          title="মুছে ফেলুন"
                        >
                          <Trash2 size={14} />
                        </button>
                      </td>
                    )}
                  </tr>
                );
              })}
              {filtered.length === 0 && (
                <tr>
                  <td colSpan={session.isAdmin ? 5 : 4} style={{ textAlign: "center", color: "var(--text-muted)", padding: 24 }}>
                    কোনো লেনদেন পাওয়া যায়নি
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {showModal && (
        <div className="modal-backdrop" onClick={() => setShowModal(false)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <div className="card-header">
              <h3 className="card-title">নতুন সঞ্চয় লেনদেন</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setShowModal(false)}>বাতিল</button>
            </div>
            <form onSubmit={handleCreateSavings} className="form-grid">
              <div className="form-field full">
                <label className="form-label">সদস্য নির্বাচন *</label>
                <select className="select" value={memberId} onChange={(e) => setMemberId(e.target.value)} required>
                  <option value="">-- সদস্য বাছাই করুন --</option>
                  {data.members.filter((m) => m.role !== "SUPER_ADMIN" || m.memberCode !== "BMAS-ADMIN").map((m) => (
                    <option key={m.id} value={m.id}>
                      {m.name} ({m.memberCode}) — সঞ্চয়: {formatTaka(summary.memberTotals.get(m.id)?.net ?? m.totalSavings, true)}
                    </option>
                  ))}
                </select>
              </div>
              <div className="form-field">
                <label className="form-label">ধরন</label>
                <select className="select" value={txType} onChange={(e) => setTxType(e.target.value as "DEPOSIT" | "WITHDRAWAL")}>
                  <option value="DEPOSIT">জমা (DEPOSIT)</option>
                  <option value="WITHDRAWAL">উত্তোলন (WITHDRAWAL)</option>
                </select>
              </div>
              <div className="form-field">
                <label className="form-label">পেমেন্ট মাধ্যম</label>
                <select className="select" value={paymentMethod} onChange={(e) => setPaymentMethod(e.target.value as PaymentMethod)}>
                  <option value="CASH">নগদ (CASH)</option>
                  <option value="BKASH">বিকাশ (BKASH)</option>
                  <option value="NAGAD">নগদ (NAGAD)</option>
                  <option value="ROCKET">রকেট (ROCKET)</option>
                  <option value="BANK">ব্যাংক (BANK)</option>
                </select>
              </div>
              <div className="form-field">
                <label className="form-label">টাকার পরিমাণ (৳) *</label>
                <input className="input" type="number" min="1" step="0.01" value={amount} onChange={(e) => setAmount(e.target.value)} required />
              </div>
              <div className="form-field">
                <label className="form-label">{txType === "DEPOSIT" ? "শুরুর তারিখ *" : "তারিখ"}</label>
                <input className="input" type="date" value={depositDate} onChange={(e) => setDepositDate(e.target.value)} required />
              </div>
              {txType === "DEPOSIT" && (
                <>
                  <div className="form-field">
                    <label className="form-label">সঞ্চয়ের ধরন *</label>
                    <div style={{ display: "flex", gap: 6 }}>
                      {(["DAILY", "WEEKLY", "MONTHLY"] as const).map((key) => {
                        const meta = SAVINGS_TERM_META[key];
                        const active = savingsType === key;
                        return (
                          <button
                            key={key}
                            type="button"
                            className={`btn btn-sm ${active ? "btn-primary" : "btn-secondary"}`}
                            style={{ flex: 1 }}
                            onClick={() => setSavingsType(key)}
                          >
                            {meta.labelBn}
                          </button>
                        );
                      })}
                    </div>
                  </div>
                  <div className="form-field">
                    <label className="form-label">{SAVINGS_TERM_META[savingsType].inputLabelBn}</label>
                    <input
                      className="input"
                      type="text"
                      inputMode="numeric"
                      value={durationInput}
                      onChange={(e) => setDurationInput(e.target.value)}
                      placeholder={SAVINGS_TERM_META[savingsType].placeholderBn}
                      required
                    />
                  </div>
                  {calculatedEndDate && parsedDuration && (
                    <div
                      className="form-field full"
                      style={{
                        background: "rgba(15, 118, 110, 0.08)",
                        border: "1px solid rgba(15, 118, 110, 0.22)",
                        borderRadius: 10,
                        padding: "10px 12px"
                      }}
                    >
                      <div style={{ fontWeight: 700, color: "#0f766e", fontSize: 13 }}>
                        {formatSavingsTypeAndDurationBn(savingsType, parsedDuration)}
                      </div>
                      <div style={{ fontSize: 12.5, color: "var(--text-muted)", marginTop: 2 }}>
                        শুরুর তারিখ: {depositDate} • শেষের তারিখ: <strong>{calculatedEndDate}</strong>
                      </div>
                    </div>
                  )}
                </>
              )}
              <div className="form-field full">
                <label className="form-label">বিবরণ / মন্তব্য</label>
                <input className="input" value={description} onChange={(e) => setDescription(e.target.value)} placeholder="যেমন: মাসিক সঞ্চয় কিস্তি" />
              </div>
              <div className="form-field full" style={{ flexDirection: "row", justifyContent: "flex-end", marginTop: 6 }}>
                <button type="submit" className="btn btn-primary" disabled={busy}>
                  {busy ? "সংরক্ষণ হচ্ছে..." : "সংরক্ষণ করুন"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
