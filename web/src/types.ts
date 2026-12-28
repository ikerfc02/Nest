/** Whether a movement adds money (income) or removes it (expense). */
export type TransactionType = 'EXPENSE' | 'INCOME';

/** Whether a movement is paid in cash or via a bank card. */
export type PaymentMethod = 'CASH' | 'CARD';

/** Repetition period for a recurring rule. */
export type Frequency = 'WEEKLY' | 'MONTHLY' | 'BIMONTHLY' | 'QUARTERLY' | 'YEARLY';

/** Category stored in Nest (built-in or user-created). */
export interface CategoryItem {
  id: number;
  type: TransactionType;
  colorHex: number;
  builtInKey?: string | null;
  customName?: string | null;
}

/** Single money movement. Dates are stored as epoch days (UTC midnight / 86400000). */
export interface TransactionItem {
  id: number;
  amountCents: number;
  type: TransactionType;
  categoryId: number;
  date: number;
  note: string;
  recurringId?: number | null;
  paymentMethod?: PaymentMethod;
  cardId?: number | null;
  plannedExpenseId?: number | null;
}

/** Recurring rule template. */
export interface RecurringItem {
  id: number;
  amountCents: number;
  type: TransactionType;
  categoryId: number;
  note: string;
  frequency: Frequency;
  nextDate?: number | null;
  endDate?: number | null;
  active: boolean;
  activeMonthsMask: number;
  paymentMethod?: PaymentMethod;
  cardId?: number | null;
  isEstimated?: boolean;
}

/** Monthly envelope budget limit scoped to a specific yearMonth (YYYY-MM). */
export interface BudgetItem {
  categoryId: number;
  yearMonth: string;
  limitCents: number;
  rollover: boolean;
  sortOrder: number;
}

/** Bank card account with initial balance and optional monthly budget. */
export interface CardAccountItem {
  id: number;
  name: string;
  initialBalanceCents: number;
  monthlyBudgetCents: number;
  colorHex: number;
}

export interface CardBudgetItem {
  cardId: number;
  yearMonth: string;
  limitCents: number;
}

export interface MonthlyCardTotalBudgetItem {
  yearMonth: string;
  limitCents: number;
}

/** Future planned expense with estimated amount and optional date. */
export interface PlannedExpenseItem {
  id: number;
  title: string;
  estimatedCents: number;
  categoryId: number;
  plannedDate?: number | null;
  paymentMethod: PaymentMethod;
  cardId?: number | null;
  note: string;
  dismissed: boolean;
  yearMonth: string;
}

/** Savings goal ("hucha"). */
export interface SavingsGoalItem {
  id: number;
  name: string;
  targetCents: number;
  savedCents: number;
  colorHex: number;
}

/** Full app state snapshot (matches Android BackupData v5). */
export interface NestData {
  formatVersion: number;
  exportedAt: string;
  categories: CategoryItem[];
  transactions: TransactionItem[];
  recurringRules: RecurringItem[];
  budgets: BudgetItem[];
  savingsGoals: SavingsGoalItem[];
  cards: CardAccountItem[];
  cardBudgets?: CardBudgetItem[];
  monthlyCardTotalBudgets?: MonthlyCardTotalBudgetItem[];
  plannedExpenses: PlannedExpenseItem[];
}

export const ALL_MONTHS_MASK = 0xfff;

export const CATEGORY_PALETTE: number[] = [
  0xffb79ced,
  0xfff4a28c,
  0xffe9c46a,
  0xff8fbf9f,
  0xff8cc5e8,
  0xffb9a6e8,
  0xffe7977c,
  0xff9dd0c9,
  0xffe5a4b4,
  0xffd8be98,
  0xffb5aca3,
];

export const DEFAULT_CATEGORIES: CategoryItem[] = [
  { id: 1, type: 'EXPENSE', colorHex: 0xfff4a28c, builtInKey: 'HOUSING', customName: null },
  { id: 2, type: 'EXPENSE', colorHex: 0xffe9c46a, builtInKey: 'ELECTRICITY', customName: null },
  { id: 3, type: 'EXPENSE', colorHex: 0xff8cc5e8, builtInKey: 'WATER', customName: null },
  { id: 4, type: 'EXPENSE', colorHex: 0xffe7977c, builtInKey: 'GAS', customName: null },
  { id: 5, type: 'EXPENSE', colorHex: 0xff9dd0c9, builtInKey: 'INTERNET_PHONE', customName: null },
  { id: 6, type: 'EXPENSE', colorHex: 0xff8fbf9f, builtInKey: 'GROCERIES', customName: null },
  { id: 7, type: 'EXPENSE', colorHex: 0xff8cc5e8, builtInKey: 'TRANSPORT', customName: null },
  { id: 8, type: 'EXPENSE', colorHex: 0xffb9a6e8, builtInKey: 'LEISURE', customName: null },
  { id: 9, type: 'EXPENSE', colorHex: 0xffe5a4b4, builtInKey: 'HEALTH', customName: null },
  { id: 10, type: 'EXPENSE', colorHex: 0xffd8be98, builtInKey: 'SHOPPING', customName: null },
  { id: 11, type: 'EXPENSE', colorHex: 0xffb5aca3, builtInKey: 'OTHER_EXPENSE', customName: null },
  { id: 12, type: 'INCOME', colorHex: 0xff8fbf9f, builtInKey: 'SALARY', customName: null },
  { id: 13, type: 'INCOME', colorHex: 0xffe9c46a, builtInKey: 'OTHER_INCOME', customName: null },
];
