import React, { useMemo, useState } from "react";
import { Calculator, Plus } from "lucide-react";
import {
  computeFdrBreakdown,
  computeLoanTotals,
  formatTaka,
  todayIsoDate
} from "../lib/calculations.mjs";
import {
  closeFdrAccountAdmin,
  createFdrAccountAdmin,
  createFdrOfferAdmin,
  createLoanByAdminOrMember,
  recordLoanRepaymentAdmin,
  type SocietyDataBundle,
  updateLoanStatusAdmin
} from "../services/societyService";
import type { AuthSessionState, FdrAccount, LoanRecord, PaymentMethod } from "../types/society";

interface LoansFdrViewProps {
  session: AuthSessionState;
  data: SocietyDataBundle;
  initialSubTab?: "LOANS" | "FDR" | "CALCULATOR";
  onToast: (msg: string) => void;
}

export const LoansFdrView: React.FC<LoansFdrViewProps> = ({
  session,
  data,
  initialSubTab = "LOANS",
  onToast
}) => {
  const [subTab, setSubTab] = useState<"LOANS" | "FDR" | "CALCULATOR">(initialSubTab);
  const [busy, setBusy] = useState(false);

  // Loan creation modal
  const [showLoanModal, setShowLoanModal] = useState(false);
  const [loanMemberId, setLoanMemberId] = useState("");
  const [loanPrincipal, setLoanPrincipal] = useState("10000");
  const [loanRate, setLoanRate] = useState(String(data.settings.defaultInterestRate || 5));
  const [loanMonths, setLoanMonths] = useState("12");
  const [loanPurpose, setLoanPurpose] = useState("");

  // Repayment modal
  const [repayLoan, setRepayLoan] = useState<LoanRecord | null>(null);
  const [repayAmount, setRepayAmount] = useState("");
  const [repayMethod, setRepayMethod] = useState<PaymentMethod>("CASH");

  // FDR creation modal
  const [showFdrModal, setShowFdrModal] = useState(false);
  const [fdrMemberId, setFdrMemberId] = useState("");
  const [fdrAmount, setFdrAmount] = useState("50000");
  const [fdrMonths, setFdrMonths] = useState("12");
  const [fdrRate, setFdrRate] = useState("10");
  const [fdrMethod, setFdrMethod] = useState<FdrAccount["profitCalculationMethod"]>("SIMPLE");
  const [fdrPayMethod, setFdrPayMethod] = useState<PaymentMethod>("CASH");

  // FDR Offer modal
  const [showOfferModal, setShowOfferModal] = useState(false);
  const [offerTitle, setOfferTitle] = useState("");
  const [offerMin, setOfferMin] = useState("10000");
  const [offerMax, setOfferMax] = useState("500000");
  const [offerMonths, setOfferMonths] = useState("12");
  const [offerRate, setOfferRate] = useState("11");

  // Financial calculators
  const [calcMonthlySavings, setCalcMonthlySavings] = useState("1000");
  const [calcMonths, setCalcMonths] = useState("12");
  const [calcProfitRate, setCalcProfitRate] = useState(String(data.settings.savingsProfitRatePrimary || 10));

  const loanPreview = useMemo(
    () =>
      computeLoanTotals({
        principalAmount: Number(loanPrincipal) || 0,
        interestRate: Number(loanRate) || 0,
        durationMonths: Number(loanMonths) || 1
      }),
    [loanPrincipal, loanRate, loanMonths]
  );

  const fdrPreview = useMemo(
    () =>
      computeFdrBreakdown({
        depositAmount: Number(fdrAmount) || 0,
        annualInterestRate: Number(fdrRate) || 0,
        durationMonths: Number(fdrMonths) || 1,
        method: fdrMethod
      }),
    [fdrAmount, fdrRate, fdrMonths, fdrMethod]
  );

  const savingsCalcResult = useMemo(() => {
    const monthly = Math.max(0, Number(calcMonthlySavings) || 0);
    const months = Math.max(1, Math.trunc(Number(calcMonths) || 1));
    const rate = Math.max(0, Number(calcProfitRate) || 0);
    const principal = monthly * months;
    const profit = Math.round(principal * (rate / 100) * (months / 12) * 100) / 100;
    return { principal, profit, total: Math.round((principal + profit) * 100) / 100 };
  }, [calcMonthlySavings, calcMonths, calcProfitRate]);

  async function handleCreateLoan(e: React.FormEvent) {
    e.preventDefault();
    const targetMember = session.isAdmin
      ? data.members.find((m) => m.id === loanMemberId)
      : data.currentMember;
    if (!targetMember) {
      onToast("সদস্য প্রোফাইল নির্বাচন করুন।");
      return;
    }
    setBusy(true);
    try {
      const code = await createLoanByAdminOrMember(session, {
        member: targetMember,
        principalAmount: Number(loanPrincipal),
        interestRate: Number(loanRate),
        durationMonths: Number(loanMonths),
        purpose: loanPurpose,
        initialStatus: session.isAdmin ? "ACTIVE" : "PENDING"
      });
      onToast(`ঋণ রেকর্ড সংরক্ষিত (${code})।`);
      setShowLoanModal(false);
      setLoanPurpose("");
    } catch (err) {
      onToast(err instanceof Error ? err.message : "ঋণ তৈরি করা যায়নি।");
    } finally {
      setBusy(false);
    }
  }

  async function handleRepayment(e: React.FormEvent) {
    e.preventDefault();
    if (!repayLoan) return;
    setBusy(true);
    try {
      const code = await recordLoanRepaymentAdmin(session, {
        loan: repayLoan,
        amount: Number(repayAmount),
        paymentMethod: repayMethod,
        paymentDate: todayIsoDate()
      });
      onToast(`কিস্তি পরিশোধ সফল (${code})।`);
      setRepayLoan(null);
      setRepayAmount("");
    } catch (err) {
      onToast(err instanceof Error ? err.message : "কিস্তি পরিশোধ ব্যর্থ হয়েছে।");
    } finally {
      setBusy(false);
    }
  }

  async function handleCreateFdr(e: React.FormEvent) {
    e.preventDefault();
    const member = data.members.find((m) => m.id === fdrMemberId);
    if (!member) {
      onToast("সদস্য নির্বাচন করুন।");
      return;
    }
    setBusy(true);
    try {
      const code = await createFdrAccountAdmin(session, {
        member,
        depositAmount: Number(fdrAmount),
        openingDate: todayIsoDate(),
        durationMonths: Number(fdrMonths),
        annualInterestRate: Number(fdrRate),
        profitCalculationMethod: fdrMethod,
        paymentMethod: fdrPayMethod
      });
      onToast(`নতুন এফডিআর খোলা হয়েছে (${code})।`);
      setShowFdrModal(false);
    } catch (err) {
      onToast(err instanceof Error ? err.message : "এফডিআর তৈরি করা যায়নি।");
    } finally {
      setBusy(false);
    }
  }

  async function handleCreateOffer(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    try {
      const code = await createFdrOfferAdmin(session, {
        title: offerTitle,
        description: "সমিতির নির্ধারিত মেয়াদি সঞ্চয় অফার",
        minDepositAmount: Number(offerMin),
        maxDepositAmount: Number(offerMax),
        durationMonths: Number(offerMonths),
        profitRatePercent: Number(offerRate),
        profitCalculationMethod: "SIMPLE"
      });
      onToast(`এফডিআর অফার প্রকাশিত (${code})।`);
      setShowOfferModal(false);
      setOfferTitle("");
    } catch (err) {
      onToast(err instanceof Error ? err.message : "অফার প্রকাশ করা যায়নি।");
    } finally {
      setBusy(false);
    }
  }

  return (
    <div>
      <div className="tab-strip no-print">
        <button type="button" className={`tab-btn ${subTab === "LOANS" ? "active" : ""}`} onClick={() => setSubTab("LOANS")}>
          ঋণ ব্যবস্থাপনা ({data.loans.length})
        </button>
        <button type="button" className={`tab-btn ${subTab === "FDR" ? "active" : ""}`} onClick={() => setSubTab("FDR")}>
          এফডিআর ও অফার ({data.fdrAccounts.length})
        </button>
        <button type="button" className={`tab-btn ${subTab === "CALCULATOR" ? "active" : ""}`} onClick={() => setSubTab("CALCULATOR")}>
          <Calculator size={13} style={{ verticalAlign: "middle", marginRight: 5 }} />
          আর্থিক ক্যালকুলেটর
        </button>
      </div>

      {subTab === "LOANS" && (
        <div>
          <div className="toolbar no-print">
            <div style={{ fontWeight: 700, fontSize: 15 }}>সকল ঋণ তালিকা ও কিস্তি আদায়</div>
            {(session.isAdmin || (data.settings.allowMemberLoanRequests && data.currentMember)) && (
              <button type="button" className="btn btn-primary" onClick={() => setShowLoanModal(true)}>
                <Plus size={15} /> {session.isAdmin ? "নতুন ঋণ বিতরণ" : "ঋণের আবেদন"}
              </button>
            )}
          </div>

          <div className="card">
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>সদস্য ও ঋণ আইডি</th>
                    <th>মূলধন / মোট প্রদেয়</th>
                    <th>পরিশোধ / বকেয়া</th>
                    <th>মাসিক কিস্তি</th>
                    <th>স্ট্যাটাস</th>
                    {session.isAdmin && <th>অ্যাকশন</th>}
                  </tr>
                </thead>
                <tbody>
                  {data.loans.map((loan) => (
                    <tr key={loan.id}>
                      <td>
                        <div style={{ fontWeight: 700 }}>{loan.memberName}</div>
                        <div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>{loan.loanCode} • {loan.purpose}</div>
                      </td>
                      <td>
                        <div>মূল: {formatTaka(loan.principalAmount, true)} ({loan.interestRate}%)</div>
                        <div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>মোট: {formatTaka(loan.totalPayable, true)}</div>
                      </td>
                      <td>
                        <div style={{ color: "var(--success)", fontWeight: 700 }}>জমা: {formatTaka(loan.paidAmount, true)}</div>
                        <div style={{ color: "var(--danger)", fontWeight: 700 }}>বকেয়া: {formatTaka(loan.remainingBalance, true)}</div>
                      </td>
                      <td>{formatTaka(loan.monthlyInstallment, true)} / {loan.durationMonths} মাস</td>
                      <td>
                        <span className={`badge ${loan.status === "COMPLETED" ? "badge-success" : loan.status === "PENDING" ? "badge-warning" : loan.status === "REJECTED" ? "badge-danger" : "badge-info"}`}>
                          {loan.status}
                        </span>
                      </td>
                      {session.isAdmin && (
                        <td>
                          <div style={{ display: "flex", gap: 6, flexWrap: "wrap" }}>
                            {loan.status === "PENDING" && (
                              <>
                                <button type="button" className="btn btn-primary btn-sm" disabled={busy} onClick={() => updateLoanStatusAdmin(session, loan, "ACTIVE")}>
                                  অনুমোদন
                                </button>
                                <button type="button" className="btn btn-danger btn-sm" disabled={busy} onClick={() => updateLoanStatusAdmin(session, loan, "REJECTED")}>
                                  বাতিল
                                </button>
                              </>
                            )}
                            {(loan.status === "ACTIVE" || loan.status === "OVERDUE") && (
                              <button
                                type="button"
                                className="btn btn-primary btn-sm"
                                onClick={() => {
                                  setRepayLoan(loan);
                                  setRepayAmount(String(loan.monthlyInstallment || ""));
                                }}
                              >
                                কিস্তি নিন
                              </button>
                            )}
                          </div>
                        </td>
                      )}
                    </tr>
                  ))}
                  {data.loans.length === 0 && (
                    <tr><td colSpan={6} style={{ textAlign: "center", padding: 24, color: "var(--text-muted)" }}>কোনো ঋণ রেকর্ড নেই</td></tr>
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {subTab === "FDR" && (
        <div>
          <div className="toolbar no-print">
            <div style={{ fontWeight: 700, fontSize: 15 }}>এফডিআর (FDR) হিসাব ও অফার</div>
            {session.isAdmin && (
              <div className="toolbar-group">
                <button type="button" className="btn btn-secondary" onClick={() => setShowOfferModal(true)}>
                  <Plus size={15} /> নতুন এফডিআর অফার
                </button>
                <button type="button" className="btn btn-primary" onClick={() => setShowFdrModal(true)}>
                  <Plus size={15} /> নতুন এফডিআর হিসাব
                </button>
              </div>
            )}
          </div>

          <div className="card" style={{ marginBottom: 18 }}>
            <div className="card-header"><h3 className="card-title">মূল এফডিআর অ্যাকাউন্টসমূহ</h3></div>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>হিসাব নম্বর ও সদস্য</th>
                    <th>জমার পরিমাণ</th>
                    <th>মেয়াদ ও হার</th>
                    <th>প্রাপ্য মুনাফা ও পরিপক্কতা</th>
                    <th>স্ট্যাটাস</th>
                    {session.isAdmin && <th>অ্যাকশন</th>}
                  </tr>
                </thead>
                <tbody>
                  {data.fdrAccounts.map((fdr) => (
                    <tr key={fdr.id}>
                      <td>
                        <div style={{ fontWeight: 700 }}>{fdr.fdrAccountNumber}</div>
                        <div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>{fdr.memberName} ({fdr.memberCode})</div>
                      </td>
                      <td style={{ fontWeight: 700 }}>{formatTaka(fdr.depositAmount, true)}</td>
                      <td>
                        <div>{fdr.durationMonths} মাস ({fdr.annualInterestRate}%)</div>
                        <div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>{fdr.openingDate} → {fdr.maturityDate}</div>
                      </td>
                      <td>
                        <div style={{ color: "var(--success)", fontWeight: 700 }}>মোট: {formatTaka(fdr.maturityAmount, true)}</div>
                        <div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>মুনাফা: {formatTaka(fdr.expectedProfit, true)}</div>
                      </td>
                      <td><span className={`badge ${fdr.status === "ACTIVE" ? "badge-info" : fdr.status === "MATURED" ? "badge-success" : "badge-warning"}`}>{fdr.status}</span></td>
                      {session.isAdmin && (
                        <td>
                          {(fdr.status === "ACTIVE" || fdr.status === "MATURED") && (
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              disabled={busy}
                              onClick={() => closeFdrAccountAdmin(session, fdr, "CLOSED", "মেয়াদ শেষে ডেস্কটপ থেকে নিষ্পত্তি")}
                            >
                              হিসাব বন্ধ
                            </button>
                          )}
                        </td>
                      )}
                    </tr>
                  ))}
                  {data.fdrAccounts.length === 0 && (
                    <tr><td colSpan={6} style={{ textAlign: "center", padding: 20, color: "var(--text-muted)" }}>কোনো এফডিআর হিসাব নেই</td></tr>
                  )}
                </tbody>
              </table>
            </div>
          </div>

          <div className="card">
            <div className="card-header"><h3 className="card-title">প্রকাশিত এফডিআর অফার ({data.fdrOffers.length})</h3></div>
            <div className="media-grid">
              {data.fdrOffers.map((of) => (
                <div key={of.id} style={{ padding: 14, borderRadius: 12, border: "1px solid var(--border)", background: "var(--surface-alt)" }}>
                  <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
                    <strong>{of.title}</strong>
                    <span className="badge badge-success">{of.profitRatePercent}%</span>
                  </div>
                  <div style={{ fontSize: 12.5, color: "var(--text-muted)", marginTop: 6 }}>
                    মেয়াদ: {of.durationMonths} মাস • সীমা: {formatTaka(of.minDepositAmount, true)} - {of.maxDepositAmount > 0 ? formatTaka(of.maxDepositAmount, true) : "সীমাহীন"}
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {subTab === "CALCULATOR" && (
        <div className="grid-2">
          <div className="card">
            <h3 className="card-title" style={{ marginBottom: 12 }}>সঞ্চয় ও মুনাফা ক্যালকুলেটর</h3>
            <div className="form-grid">
              <div className="form-field">
                <label className="form-label">মাসিক সঞ্চয় (৳)</label>
                <input className="input" type="number" value={calcMonthlySavings} onChange={(e) => setCalcMonthlySavings(e.target.value)} />
              </div>
              <div className="form-field">
                <label className="form-label">সময়কাল (মাস)</label>
                <input className="input" type="number" value={calcMonths} onChange={(e) => setCalcMonths(e.target.value)} />
              </div>
              <div className="form-field full">
                <label className="form-label">বার্ষিক মুনাফার হার (%)</label>
                <input className="input" type="number" step="0.1" value={calcProfitRate} onChange={(e) => setCalcProfitRate(e.target.value)} />
              </div>
            </div>
            <div style={{ marginTop: 16, padding: 14, borderRadius: 12, background: "var(--primary-soft)" }}>
              <div>মোট মূল জমা: <strong>{formatTaka(savingsCalcResult.principal, true)}</strong></div>
              <div style={{ marginTop: 4 }}>আনুমানিক মুনাফা: <strong style={{ color: "var(--success)" }}>{formatTaka(savingsCalcResult.profit, true)}</strong></div>
              <div style={{ marginTop: 4, fontSize: 16 }}>মোট প্রাপ্য: <strong>{formatTaka(savingsCalcResult.total, true)}</strong></div>
            </div>
          </div>

          <div className="card">
            <h3 className="card-title" style={{ marginBottom: 12 }}>ঋণ ও কিস্তি ক্যালকুলেটর</h3>
            <div className="form-grid">
              <div className="form-field">
                <label className="form-label">ঋণের পরিমাণ (৳)</label>
                <input className="input" type="number" value={loanPrincipal} onChange={(e) => setLoanPrincipal(e.target.value)} />
              </div>
              <div className="form-field">
                <label className="form-label">সার্ভিস চার্জ (%)</label>
                <input className="input" type="number" step="0.1" value={loanRate} onChange={(e) => setLoanRate(e.target.value)} />
              </div>
              <div className="form-field full">
                <label className="form-label">মেয়াদ (মাস)</label>
                <input className="input" type="number" value={loanMonths} onChange={(e) => setLoanMonths(e.target.value)} />
              </div>
            </div>
            <div style={{ marginTop: 16, padding: 14, borderRadius: 12, background: "var(--surface-alt)", border: "1px solid var(--border)" }}>
              <div>মোট পরিশোধযোগ্য: <strong>{formatTaka(loanPreview.totalPayable, true)}</strong></div>
              <div style={{ marginTop: 4 }}>মাসিক কিস্তি: <strong style={{ color: "var(--primary-dark)" }}>{formatTaka(loanPreview.monthlyInstallment, true)}</strong></div>
            </div>
          </div>
        </div>
      )}

      {showLoanModal && (
        <div className="modal-backdrop" onClick={() => setShowLoanModal(false)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <div className="card-header">
              <h3 className="card-title">{session.isAdmin ? "নতুন ঋণ তৈরি" : "ঋণের আবেদন"}</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setShowLoanModal(false)}>বাতিল</button>
            </div>
            <form onSubmit={handleCreateLoan} className="form-grid">
              {session.isAdmin && (
                <div className="form-field full">
                  <label className="form-label">সদস্য *</label>
                  <select className="select" value={loanMemberId} onChange={(e) => setLoanMemberId(e.target.value)} required>
                    <option value="">-- সদস্য বাছাই করুন --</option>
                    {data.members.map((m) => <option key={m.id} value={m.id}>{m.name} ({m.memberCode})</option>)}
                  </select>
                </div>
              )}
              <div className="form-field"><label className="form-label">মূল টাকা (৳)</label><input className="input" type="number" min="1" value={loanPrincipal} onChange={(e) => setLoanPrincipal(e.target.value)} required /></div>
              <div className="form-field"><label className="form-label">সার্ভিস চার্জ (%)</label><input className="input" type="number" min="0" step="0.1" value={loanRate} onChange={(e) => setLoanRate(e.target.value)} required /></div>
              <div className="form-field"><label className="form-label">মেয়াদ (মাস)</label><input className="input" type="number" min="1" max="120" value={loanMonths} onChange={(e) => setLoanMonths(e.target.value)} required /></div>
              <div className="form-field"><label className="form-label">আনুমানিক কিস্তি</label><div className="input" style={{ background: "var(--surface-alt)" }}>{formatTaka(loanPreview.monthlyInstallment, true)}</div></div>
              <div className="form-field full"><label className="form-label">উদ্দেশ্য *</label><input className="input" value={loanPurpose} onChange={(e) => setLoanPurpose(e.target.value)} required placeholder="যেমন: ক্ষুদ্র ব্যবসা সম্প্রসারণ" /></div>
              <div className="form-field full" style={{ flexDirection: "row", justifyContent: "flex-end" }}>
                <button type="submit" className="btn btn-primary" disabled={busy}>সংরক্ষণ করুন</button>
              </div>
            </form>
          </div>
        </div>
      )}

      {repayLoan && (
        <div className="modal-backdrop" onClick={() => setRepayLoan(null)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <div className="card-header">
              <h3 className="card-title">কিস্তি গ্রহণ — {repayLoan.memberName} ({repayLoan.loanCode})</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setRepayLoan(null)}>বাতিল</button>
            </div>
            <form onSubmit={handleRepayment} className="form-grid">
              <div className="form-field full">বকেয়া: <strong>{formatTaka(repayLoan.remainingBalance, true)}</strong></div>
              <div className="form-field"><label className="form-label">জমার পরিমাণ (৳)</label><input className="input" type="number" step="0.01" value={repayAmount} onChange={(e) => setRepayAmount(e.target.value)} required /></div>
              <div className="form-field">
                <label className="form-label">মাধ্যম</label>
                <select className="select" value={repayMethod} onChange={(e) => setRepayMethod(e.target.value as PaymentMethod)}>
                  <option value="CASH">CASH</option><option value="BKASH">BKASH</option><option value="NAGAD">NAGAD</option><option value="ROCKET">ROCKET</option><option value="BANK">BANK</option>
                </select>
              </div>
              <div className="form-field full" style={{ flexDirection: "row", justifyContent: "flex-end" }}>
                <button type="submit" className="btn btn-primary" disabled={busy}>কিস্তি জমা করুন</button>
              </div>
            </form>
          </div>
        </div>
      )}

      {showFdrModal && (
        <div className="modal-backdrop" onClick={() => setShowFdrModal(false)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <div className="card-header">
              <h3 className="card-title">নতুন এফডিআর (FDR) হিসাব খুলুন</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setShowFdrModal(false)}>বাতিল</button>
            </div>
            <form onSubmit={handleCreateFdr} className="form-grid">
              <div className="form-field full">
                <label className="form-label">সদস্য *</label>
                <select className="select" value={fdrMemberId} onChange={(e) => setFdrMemberId(e.target.value)} required>
                  <option value="">-- সদস্য বাছাই করুন --</option>
                  {data.members.map((m) => <option key={m.id} value={m.id}>{m.name} ({m.memberCode})</option>)}
                </select>
              </div>
              <div className="form-field"><label className="form-label">জমা (৳)</label><input className="input" type="number" min="1" value={fdrAmount} onChange={(e) => setFdrAmount(e.target.value)} required /></div>
              <div className="form-field"><label className="form-label">মেয়াদ (মাস)</label><input className="input" type="number" min="1" max="240" value={fdrMonths} onChange={(e) => setFdrMonths(e.target.value)} required /></div>
              <div className="form-field"><label className="form-label">বার্ষিক হার (%)</label><input className="input" type="number" min="0" step="0.1" value={fdrRate} onChange={(e) => setFdrRate(e.target.value)} required /></div>
              <div className="form-field">
                <label className="form-label">পদ্ধতি</label>
                <select className="select" value={fdrMethod} onChange={(e) => setFdrMethod(e.target.value as FdrAccount["profitCalculationMethod"])}>
                  <option value="SIMPLE">সরল মুনাফা</option>
                  <option value="COMPOUND_YEARLY">বার্ষিক চক্রবৃদ্ধি</option>
                  <option value="COMPOUND_MONTHLY">মাসিক চক্রবৃদ্ধি</option>
                </select>
              </div>
              <div className="form-field">
                <label className="form-label">পেমেন্ট মাধ্যম</label>
                <select className="select" value={fdrPayMethod} onChange={(e) => setFdrPayMethod(e.target.value as PaymentMethod)}>
                  <option value="CASH">CASH</option><option value="BANK">BANK</option><option value="BKASH">BKASH</option><option value="NAGAD">NAGAD</option>
                </select>
              </div>
              <div className="form-field full" style={{ background: "var(--primary-soft)", padding: 10, borderRadius: 10 }}>
                প্রাপ্য মুনাফা: <strong>{formatTaka(fdrPreview.expectedProfit, true)}</strong> • মেয়াদপূর্তিতে মোট: <strong>{formatTaka(fdrPreview.maturityAmount, true)}</strong>
              </div>
              <div className="form-field full" style={{ flexDirection: "row", justifyContent: "flex-end" }}>
                <button type="submit" className="btn btn-primary" disabled={busy}>এফডিআর খুলুন</button>
              </div>
            </form>
          </div>
        </div>
      )}

      {showOfferModal && (
        <div className="modal-backdrop" onClick={() => setShowOfferModal(false)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <div className="card-header">
              <h3 className="card-title">নতুন এফডিআর অফার প্রকাশ</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setShowOfferModal(false)}>বাতিল</button>
            </div>
            <form onSubmit={handleCreateOffer} className="form-grid">
              <div className="form-field full"><label className="form-label">অফার শিরোনাম *</label><input className="input" value={offerTitle} onChange={(e) => setOfferTitle(e.target.value)} required /></div>
              <div className="form-field"><label className="form-label">সর্বনিম্ন জমা (৳)</label><input className="input" type="number" value={offerMin} onChange={(e) => setOfferMin(e.target.value)} required /></div>
              <div className="form-field"><label className="form-label">সর্বোচ্চ জমা (৳)</label><input className="input" type="number" value={offerMax} onChange={(e) => setOfferMax(e.target.value)} required /></div>
              <div className="form-field"><label className="form-label">মেয়াদ (মাস)</label><input className="input" type="number" value={offerMonths} onChange={(e) => setOfferMonths(e.target.value)} required /></div>
              <div className="form-field"><label className="form-label">মুনাফার হার (%)</label><input className="input" type="number" step="0.1" value={offerRate} onChange={(e) => setOfferRate(e.target.value)} required /></div>
              <div className="form-field full" style={{ flexDirection: "row", justifyContent: "flex-end" }}>
                <button type="submit" className="btn btn-primary" disabled={busy}>প্রকাশ করুন</button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
