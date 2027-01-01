import React, { useMemo } from "react";
import { computeSavingsSummary, formatSavingsTypeAndDurationBn, formatTaka, todayIsoDate } from "../lib/calculations.mjs";
import type { SocietyDataBundle } from "../services/societyService";
import type { AuthSessionState } from "../types/society";

interface DashboardViewProps {
  session: AuthSessionState;
  data: SocietyDataBundle;
  onNavigate: (tab: string) => void;
}

export const DashboardView: React.FC<DashboardViewProps> = ({ session, data, onNavigate }) => {
  const todayIso = todayIsoDate();

  const savingsSummary = useMemo(
    () => computeSavingsSummary(data.savings, todayIso),
    [data.savings, todayIso]
  );

  const activeLoans = useMemo(
    () => data.loans.filter((l) => l.status === "ACTIVE" || l.status === "OVERDUE"),
    [data.loans]
  );

  const totalLoanOutstanding = useMemo(
    () => activeLoans.reduce((acc, l) => acc + (Number(l.remainingBalance) || 0), 0),
    [activeLoans]
  );

  const activeFdrs = useMemo(
    () => data.fdrAccounts.filter((f) => f.status === "ACTIVE" || f.status === "MATURED"),
    [data.fdrAccounts]
  );

  const totalFdrDeposit = useMemo(
    () => activeFdrs.reduce((acc, f) => acc + (Number(f.depositAmount) || 0), 0),
    [activeFdrs]
  );

  const pendingRequests = useMemo(
    () => data.requests.filter((r) => r.status === "PENDING"),
    [data.requests]
  );

  const activeMembersCount = useMemo(
    () => data.members.filter((m) => m.status === "ACTIVE").length,
    [data.members]
  );

  return (
    <div>
      <div className="grid-kpi">
        <div className="card">
          <div className="kpi-label">{session.isAdmin ? "সকল সদস্যের নিট সঞ্চয়" : "আমার বর্তমান নিট সঞ্চয়"}</div>
          <div className="kpi-value" style={{ color: "var(--primary-dark)" }}>
            {formatTaka(savingsSummary.netSavings, true)}
          </div>
          <div className="kpi-sub">
            মোট জমা {formatTaka(savingsSummary.totalDeposits, true)} • উত্তোলন {formatTaka(savingsSummary.totalWithdrawals, true)}
          </div>
        </div>

        <div className="card">
          <div className="kpi-label">আজকের সঞ্চয় জমা</div>
          <div className="kpi-value" style={{ color: "var(--success)" }}>
            {formatTaka(savingsSummary.todayDeposits, true)}
          </div>
          <div className="kpi-sub">বৈধ লেনদেন সংখ্যা: {savingsSummary.transactionCount}টি</div>
        </div>

        <div className="card">
          <div className="kpi-label">চলমান ঋণ বকেয়া</div>
          <div className="kpi-value" style={{ color: "var(--warning)" }}>
            {formatTaka(totalLoanOutstanding, true)}
          </div>
          <div className="kpi-sub">সক্রিয় ঋণ: {activeLoans.length}টি</div>
        </div>

        <div className="card">
          <div className="kpi-label">মোট এফডিআর (FDR)</div>
          <div className="kpi-value" style={{ color: "var(--accent)" }}>
            {formatTaka(totalFdrDeposit, true)}
          </div>
          <div className="kpi-sub">সক্রিয় হিসাব: {activeFdrs.length}টি</div>
        </div>

        {session.isAdmin && (
          <div className="card">
            <div className="kpi-label">সদস্য ও পেন্ডিং আবেদন</div>
            <div className="kpi-value">{activeMembersCount} জন</div>
            <div className="kpi-sub">পেন্ডিং রিকোয়েস্ট: {pendingRequests.length}টি</div>
          </div>
        )}
      </div>

      <div className="grid-2">
        <div className="card">
          <div className="card-header">
            <h3 className="card-title">সাম্প্রতিক সঞ্চয় লেনদেন</h3>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => onNavigate("savings")}>
              সব দেখুন
            </button>
          </div>
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>সদস্য</th>
                  <th>তারিখ</th>
                  <th>ধরন</th>
                  <th style={{ textAlign: "right" }}>পরিমাণ ও মোট সঞ্চয়</th>
                </tr>
              </thead>
              <tbody>
                {data.savings.slice(0, 6).map((tx) => {
                  const memberNet = savingsSummary.memberTotals.get(tx.memberId)?.net ?? 0;
                  const termLabel = formatSavingsTypeAndDurationBn(tx.savingsType, tx.durationCount);
                  return (
                    <tr key={tx.id}>
                      <td>
                        <div style={{ fontWeight: 700 }}>{tx.memberName}</div>
                        <div style={{ fontSize: 11.5, color: "var(--text-muted)" }}>{tx.memberCode}</div>
                      </td>
                      <td>{tx.depositDate}</td>
                      <td>
                        <span className={`badge ${tx.type === "DEPOSIT" ? "badge-success" : "badge-danger"}`}>
                          {tx.type === "DEPOSIT" ? "জমা" : "উত্তোলন"}
                        </span>
                        {termLabel && (
                          <div style={{ marginTop: 4 }}>
                            <span className="badge badge-info">{termLabel}</span>
                          </div>
                        )}
                      </td>
                      <td className="amount-cell">
                        <div className="amount-main" style={{ color: tx.type === "DEPOSIT" ? "var(--success)" : "var(--danger)" }}>
                          {tx.type === "DEPOSIT" ? "+" : "-"}{formatTaka(tx.amount, true)}
                        </div>
                        <div className="amount-total-line">মোট সঞ্চয়: {formatTaka(memberNet, true)}</div>
                      </td>
                    </tr>
                  );
                })}
                {data.savings.length === 0 && (
                  <tr>
                    <td colSpan={4} style={{ textAlign: "center", color: "var(--text-muted)", padding: 24 }}>
                      এখনো কোনো সঞ্চয় লেনদেন নেই
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </div>

        <div className="card">
          <div className="card-header">
            <h3 className="card-title">সমিতির আপডেট ও নোটিশ</h3>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => onNavigate("community")}>
              নোটিশ বোর্ড
            </button>
          </div>
          <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
            {data.updates.slice(0, 4).map((upd) => (
              <div
                key={upd.id}
                style={{
                  padding: "10px 12px",
                  borderRadius: 10,
                  background: "var(--surface-alt)",
                  border: "1px solid var(--border)"
                }}
              >
                <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: 8 }}>
                  <strong style={{ fontSize: 13.5 }}>{upd.title}</strong>
                  <span className="badge badge-info">{upd.category}</span>
                </div>
                <p style={{ margin: "6px 0 0", fontSize: 12.5, color: "var(--text-muted)", lineHeight: 1.45 }}>
                  {upd.content}
                </p>
              </div>
            ))}
            {data.updates.length === 0 && (
              <div style={{ padding: 24, textAlign: "center", color: "var(--text-muted)" }}>
                কোনো সাম্প্রতিক নোটিশ নেই
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
