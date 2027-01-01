export declare const NON_COUNTABLE_TX_STATUSES: Set<string>;
export declare function round2(value: number | string | null | undefined): number;
export declare function todayIsoDate(date?: Date): string;
export declare function currentIsoDateTime(date?: Date): string;
export declare function generateCode(prefix?: string): string;
export declare function toBanglaDigits(input: number | string): string;
export declare function formatTaka(amount: number | string | null | undefined, useBanglaDigits?: boolean): string;
export declare function isCountableSavingsTx(tx: { status?: string; type?: string; amount?: number } | null | undefined): boolean;

export interface MemberSavingsTotal {
  deposits: number;
  withdrawals: number;
  net: number;
  count: number;
}

export interface SavingsSummaryResult {
  totalDeposits: number;
  totalWithdrawals: number;
  netSavings: number;
  todayDeposits: number;
  transactionCount: number;
  memberTotals: Map<string, MemberSavingsTotal>;
}

export declare function computeSavingsSummary(
  transactions: Array<{
    id?: string;
    transactionCode?: string;
    memberId?: string;
    type?: string;
    amount?: number;
    depositDate?: string;
    status?: string;
  }>,
  todayIso?: string
): SavingsSummaryResult;

export declare function computeLoanTotals(input: {
  principalAmount: number;
  interestRate: number;
  durationMonths: number;
  customMonthlyInstallment?: number | null;
  paidAmount?: number;
}): {
  totalPayable: number;
  monthlyInstallment: number;
  remainingBalance: number;
};

export declare function computeFdrBreakdown(input: {
  depositAmount: number;
  annualInterestRate: number;
  durationMonths: number;
  method?: string;
}): {
  depositAmount: number;
  annualInterestRate: number;
  durationMonths: number;
  method: string;
  expectedProfit: number;
  maturityAmount: number;
  monthlyAverageProfit: number;
  effectiveYieldPercent: number;
};

export type SavingsTermCode = "DAILY" | "WEEKLY" | "MONTHLY";
export type SavingsDurationUnitCode = "DAY" | "WEEK" | "MONTH";

export interface SavingsTermMetaItem {
  readonly code: SavingsTermCode;
  readonly labelBn: string;
  readonly unitCode: SavingsDurationUnitCode;
  readonly unitLabelBn: string;
  readonly inputLabelBn: string;
  readonly placeholderBn: string;
}

export declare const SAVINGS_TERM_META: Readonly<Record<SavingsTermCode, SavingsTermMetaItem>>;
export declare function toEnglishDigits(input: number | string | null | undefined): string;
export declare function normalizeIsoDate(raw: string | null | undefined): string;
export declare function parsePositiveSavingsDuration(raw: number | string | null | undefined): number | null;
export declare function calculateSavingsEndDate(
  startDateIso: string | null | undefined,
  savingsType: string | null | undefined,
  durationCount: number | null | undefined
): string;
export declare function formatSavingsTypeAndDurationBn(
  savingsType: string | null | undefined,
  durationCount: number | null | undefined
): string;

export declare function calculateMaturityDate(openingDateIso: string, durationMonths: number): string;
export declare function csvEscape(value: unknown): string;
export declare function buildSavingsCsv(
  transactions: Array<{
    transactionCode?: string;
    depositDate?: string;
    memberCode?: string;
    memberName?: string;
    memberId?: string;
    type?: string;
    paymentMethod?: string;
    amount?: number;
    receiptNumber?: string;
    description?: string;
    savingsType?: string;
    durationCount?: number;
    startDate?: string;
    endDate?: string;
  }>,
  memberTotals: Map<string, MemberSavingsTotal>
): string;
