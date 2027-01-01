import test from "node:test";
import assert from "node:assert/strict";
import {
  buildSavingsCsv,
  calculateMaturityDate,
  calculateSavingsEndDate,
  computeFdrBreakdown,
  computeLoanTotals,
  computeSavingsSummary,
  formatSavingsTypeAndDurationBn,
  isCountableSavingsTx,
  parsePositiveSavingsDuration
} from "../src/lib/calculations.mjs";

test("excludes FAILED, PENDING, CANCELLED, REJECTED, and REVERSED from savings totals and deduplicates by id", () => {
  const transactions = [
    { id: "t1", transactionCode: "SAV-1", memberId: "m1", type: "DEPOSIT", amount: 1500, depositDate: "2026-12-18" },
    { id: "t1", transactionCode: "SAV-1", memberId: "m1", type: "DEPOSIT", amount: 1500, depositDate: "2026-12-18" },
    { id: "t2", transactionCode: "WDR-1", memberId: "m1", type: "WITHDRAWAL", amount: 300, depositDate: "2026-12-18" },
    { id: "t3", transactionCode: "SAV-2", memberId: "m1", type: "DEPOSIT", amount: 900, depositDate: "2026-12-18", status: "FAILED" },
    { id: "t4", transactionCode: "SAV-3", memberId: "m1", type: "DEPOSIT", amount: 500, depositDate: "2026-12-18", status: "PENDING" },
    { id: "t5", transactionCode: "SAV-4", memberId: "m2", type: "DEPOSIT", amount: 2000, depositDate: "2026-12-17", status: "CONFIRMED" }
  ];

  const summary = computeSavingsSummary(transactions, "2026-12-18");
  assert.equal(summary.totalDeposits, 3500);
  assert.equal(summary.totalWithdrawals, 300);
  assert.equal(summary.netSavings, 3200);
  assert.equal(summary.todayDeposits, 1500);
  assert.equal(summary.transactionCount, 3);
  assert.equal(summary.memberTotals.get("m1").net, 1200);
  assert.equal(summary.memberTotals.get("m2").net, 2000);
});

test("isCountableSavingsTx enforces valid type and positive amount", () => {
  assert.equal(isCountableSavingsTx({ type: "DEPOSIT", amount: 100 }), true);
  assert.equal(isCountableSavingsTx({ type: "DEPOSIT", amount: 100, status: "CANCELLED" }), false);
  assert.equal(isCountableSavingsTx({ type: "DEPOSIT", amount: 0 }), false);
});

test("computeLoanTotals mirrors Android SavingsLoanReconciliation logic", () => {
  const res = computeLoanTotals({
    principalAmount: 10000,
    interestRate: 10,
    durationMonths: 10,
    paidAmount: 2200
  });
  assert.equal(res.totalPayable, 11000);
  assert.equal(res.monthlyInstallment, 1100);
  assert.equal(res.remainingBalance, 8800);
});

test("computeFdrBreakdown and calculateMaturityDate match Android FdrCalculator", () => {
  const simple = computeFdrBreakdown({
    depositAmount: 100000,
    annualInterestRate: 12,
    durationMonths: 12,
    method: "SIMPLE"
  });
  assert.equal(simple.expectedProfit, 12000);
  assert.equal(simple.maturityAmount, 112000);

  const compound = computeFdrBreakdown({
    depositAmount: 100000,
    annualInterestRate: 12,
    durationMonths: 12,
    method: "COMPOUND_MONTHLY"
  });
  assert.ok(compound.expectedProfit > simple.expectedProfit);
  assert.equal(calculateMaturityDate("2026-01-15", 6), "2026-07-15");
});

test("buildSavingsCsv escapes commas and quotes properly", () => {
  const map = new Map([["m1", { deposits: 500, withdrawals: 0, net: 500, count: 1 }]]);
  const csv = buildSavingsCsv(
    [
      {
        transactionCode: "SAV-10",
        depositDate: "2026-12-18",
        memberCode: "MEM-1",
        memberName: 'Rahim, "Trader"',
        memberId: "m1",
        type: "DEPOSIT",
        paymentMethod: "CASH",
        amount: 500,
        description: "Monthly saving"
      }
    ],
    map
  );
  assert.ok(csv.includes('"Rahim, ""Trader"""'));
  assert.ok(csv.includes(",500,500,"));
});

test("savings type duration calculation and legacy handling match Android SavingsTermHelper", () => {
  assert.equal(parsePositiveSavingsDuration("২"), 2);
  assert.equal(parsePositiveSavingsDuration("12"), 12);
  assert.equal(parsePositiveSavingsDuration("0"), null);
  assert.equal(parsePositiveSavingsDuration("-3"), null);
  assert.equal(parsePositiveSavingsDuration("1.5"), null);
  assert.equal(parsePositiveSavingsDuration("abc"), null);

  assert.equal(calculateSavingsEndDate("2026-01-30", "DAILY", 5), "2026-02-04");
  assert.equal(calculateSavingsEndDate("2026-03-01", "WEEKLY", 2), "2026-03-15");
  assert.equal(calculateSavingsEndDate("2026-01-31", "MONTHLY", 1), "2026-02-28");
  assert.equal(calculateSavingsEndDate("2024-01-31", "MONTHLY", 1), "2024-02-29");
  assert.equal(calculateSavingsEndDate("2026-05-10", "MONTHLY", 2), "2026-07-10");

  assert.equal(formatSavingsTypeAndDurationBn("MONTHLY", 2), "মাসিক · ২ মাস");
  assert.equal(formatSavingsTypeAndDurationBn("WEEKLY", 4), "সাপ্তাহিক · ৪ সপ্তাহ");
  assert.equal(formatSavingsTypeAndDurationBn("DAILY", 30), "দৈনিক · ৩০ দিন");
  assert.equal(formatSavingsTypeAndDurationBn("", 0), "");
  assert.equal(formatSavingsTypeAndDurationBn(undefined, undefined), "");
});
