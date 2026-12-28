import {
  ALL_MONTHS_MASK,
  DEFAULT_CATEGORIES,
  type BudgetItem,
  type CardAccountItem,
  type CategoryItem,
  type Frequency,
  type NestData,
  type PaymentMethod,
  type PlannedExpenseItem,
  type RecurringItem,
  type TransactionItem,
} from './types';

const MS_PER_DAY = 86_400_000;
const eurFormatter = new Intl.NumberFormat('es-ES', { style: 'currency', currency: 'EUR' });

export function formatMoney(cents: number): string {
  return eurFormatter.format(cents / 100);
}

export function formatSignedMoney(cents: number): string {
  return (cents > 0 ? '+' : '') + formatMoney(cents);
}

export function parseToCents(text: string): number | null {
  const normalized = text.trim().replace(',', '.');
  if (!/^\d+(\.\d{1,2})?$/.test(normalized)) return null;
  const val = Math.round(Number(normalized) * 100);
  return val > 0 ? val : null;
}

export function toInputText(cents: number): string {
  return (cents / 100).toFixed(2);
}

/** Filters text so only digits and at most one decimal separator (`.` or `,`, max 2 decimals) remain. */
export function filterNumericInput(raw: string, allowNegative = false): string {
  let out = '';
  let hasDecimal = false;
  let decimals = 0;
  for (let i = 0; i < raw.length; i++) {
    const ch = raw[i];
    if (ch === '-' && allowNegative && i === 0 && out.length === 0) {
      out += ch;
    } else if (ch >= '0' && ch <= '9') {
      if (!hasDecimal || decimals < 2) {
        out += ch;
        if (hasDecimal) decimals++;
      }
    } else if ((ch === '.' || ch === ',') && !hasDecimal) {
      hasDecimal = true;
      out += ch;
    }
  }
  return out;
}

export function todayEpochDay(): number {
  const d = new Date();
  return Math.floor(Date.UTC(d.getFullYear(), d.getMonth(), d.getDate()) / MS_PER_DAY);
}

export function epochDayToDate(day: number): Date {
  return new Date(day * MS_PER_DAY);
}

export function dateToIso(day: number): string {
  return epochDayToDate(day).toISOString().slice(0, 10);
}

export function isoToEpochDay(iso: string): number {
  const [y, m, d] = iso.split('-').map(Number);
  return Math.floor(Date.UTC(y, m - 1, d) / MS_PER_DAY);
}

export function epochDayYearMonth(day: number): { year: number; month: number } {
  const d = epochDayToDate(day);
  return { year: d.getUTCFullYear(), month: d.getUTCMonth() + 1 };
}

export function yearMonthKey(year: number, month: number): string {
  return `${year}-${String(month).padStart(2, '0')}`;
}

export function parseYearMonth(ym: string): { year: number; month: number } {
  const [y, m] = ym.split('-').map(Number);
  return { year: y, month: m };
}

export function daysInMonth(year: number, month: number): number {
  return new Date(Date.UTC(year, month, 0)).getUTCDate();
}

export function shiftYearMonth(year: number, month: number, delta: number): { year: number; month: number } {
  const d = new Date(Date.UTC(year, month - 1 + delta, 1));
  return { year: d.getUTCFullYear(), month: d.getUTCMonth() + 1 };
}

export function monthLabel(year: number, month: number, style: 'long' | 'short' = 'long'): string {
  const d = new Date(Date.UTC(year, month - 1, 15));
  const name = new Intl.DateTimeFormat(undefined, { month: style, timeZone: 'UTC' })
    .format(d)
    .replace('.', '');
  return name.charAt(0).toUpperCase() + name.slice(1);
}

export function formatDateShort(day: number): string {
  return new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeZone: 'UTC' }).format(epochDayToDate(day));
}

export function colorHexToCss(hex: number): string {
  return '#' + (hex & 0xffffff).toString(16).padStart(6, '0');
}

export function advanceFrequency(day: number, freq: Frequency): number {
  const d = epochDayToDate(day);
  const y = d.getUTCFullYear();
  const m = d.getUTCMonth();
  const dom = d.getUTCDate();
  if (freq === 'WEEKLY') return day + 7;
  const addMonths = freq === 'MONTHLY' ? 1 : freq === 'BIMONTHLY' ? 2 : freq === 'QUARTERLY' ? 3 : 12;
  const targetMonthIndex = m + addMonths;
  const targetYear = y + Math.floor(targetMonthIndex / 12);
  const targetMonth1Based = ((targetMonthIndex % 12) + 12) % 12 + 1;
  const clampedDom = Math.min(dom, daysInMonth(targetYear, targetMonth1Based));
  return Math.floor(Date.UTC(targetYear, targetMonth1Based - 1, clampedDom) / MS_PER_DAY);
}

export function isMonthActive(mask: number, month1Based: number): boolean {
  return (mask & (1 << (month1Based - 1))) !== 0;
}

export function advanceRuleActive(day: number, rule: RecurringItem): number {
  let next = advanceFrequency(day, rule.frequency);
  if (rule.activeMonthsMask === ALL_MONTHS_MASK || rule.activeMonthsMask === 0) return next;
  let guard = 0;
  while (!isMonthActive(rule.activeMonthsMask, epochDayYearMonth(next).month) && guard++ < 24) {
    next = advanceFrequency(next, rule.frequency);
  }
  return next;
}

export function alignRuleToActiveMonth(day: number, rule: RecurringItem): number {
  if (
    rule.activeMonthsMask === ALL_MONTHS_MASK ||
    rule.activeMonthsMask === 0 ||
    isMonthActive(rule.activeMonthsMask, epochDayYearMonth(day).month)
  ) {
    return day;
  }
  return advanceRuleActive(day, rule);
}

/** Generates due transactions for active rules up to [todayDay], returning an updated NestData. */
export function processDueRecurring(data: NestData, todayDay: number): NestData {
  let nextId = (data.transactions.reduce((m, t) => Math.max(m, t.id), 0) || 0) + 1;
  const newTransactions = [...data.transactions];
  const updatedRules = data.recurringRules.map((rule) => {
    if (!rule.active || rule.isEstimated || rule.nextDate == null) return rule;
    let next = alignRuleToActiveMonth(rule.nextDate, rule);
    let guard = 0;
    while (next <= todayDay && (rule.endDate == null || next <= rule.endDate) && guard++ < 1000) {
      newTransactions.push({
        id: nextId++,
        amountCents: rule.amountCents,
        type: rule.type,
        categoryId: rule.categoryId,
        date: next,
        note: rule.note,
        recurringId: rule.id,
        paymentMethod: rule.paymentMethod ?? 'CARD',
        cardId: rule.cardId ?? null,
      });
      next = advanceRuleActive(next, rule);
    }
    const finished = rule.endDate != null && next > rule.endDate;
    return { ...rule, nextDate: next, active: rule.active && !finished };
  });
  return { ...data, transactions: newTransactions, recurringRules: updatedRules };
}

export function summarize(items: TransactionItem[]): { incomeCents: number; expenseCents: number; balanceCents: number } {
  let incomeCents = 0;
  let expenseCents = 0;
  for (const t of items) {
    if (t.type === 'INCOME') incomeCents += t.amountCents;
    else expenseCents += t.amountCents;
  }
  return { incomeCents, expenseCents, balanceCents: incomeCents - expenseCents };
}

export function currentBalance(all: TransactionItem[], upToDay: number): number {
  let sum = 0;
  for (const t of all) {
    if (t.date <= upToDay) sum += t.type === 'INCOME' ? t.amountCents : -t.amountCents;
  }
  return sum;
}

export function cardBalanceCents(card: CardAccountItem, all: TransactionItem[], upToDay: number): number {
  let delta = 0;
  for (const t of all) {
    if (t.date <= upToDay && (t.paymentMethod ?? 'CARD') === 'CARD' && t.cardId === card.id) {
      delta += t.type === 'INCOME' ? t.amountCents : -t.amountCents;
    }
  }
  return delta;
}

export function cardSpentInMonthCents(cardId: number, monthItems: TransactionItem[]): number {
  let sum = 0;
  for (const t of monthItems) {
    if (t.type === 'EXPENSE' && (t.paymentMethod ?? 'CARD') === 'CARD' && t.cardId === cardId) {
      sum += t.amountCents;
    }
  }
  return sum;
}

export function cashBalanceCents(all: TransactionItem[], upToDay: number): number {
  let sum = 0;
  for (const t of all) {
    if (t.date <= upToDay && t.paymentMethod === 'CASH') {
      sum += t.type === 'INCOME' ? t.amountCents : -t.amountCents;
    }
  }
  return sum;
}

export function totalNetWorthCents(_cards: CardAccountItem[], all: TransactionItem[], upToDay: number): number {
  return currentBalance(all, upToDay);
}

/**
 * Computes positive surplus carried over into (year, month) for [categoryId] across prior months
 * where rollover was enabled.
 */
export function budgetCarryOverCents(
  categoryId: number,
  allBudgets: BudgetItem[],
  all: TransactionItem[],
  year: number,
  month: number,
): number {
  const targetYm = yearMonthKey(year, month);
  const current = allBudgets.find((b) => b.categoryId === categoryId && b.yearMonth === targetYm);
  if (!current || !current.rollover) return 0;

  const priorBudgets = allBudgets
    .filter((b) => b.categoryId === categoryId && b.yearMonth < targetYm && b.rollover)
    .sort((a, b) => a.yearMonth.localeCompare(b.yearMonth));
  if (priorBudgets.length === 0) return 0;

  const spentByYm = new Map<string, number>();
  for (const t of all) {
    if (t.type === 'EXPENSE' && (t.paymentMethod ?? 'CARD') === 'CASH' && t.categoryId === categoryId) {
      const ym = epochDayYearMonth(t.date);
      const k = yearMonthKey(ym.year, ym.month);
      spentByYm.set(k, (spentByYm.get(k) ?? 0) + t.amountCents);
    }
  }

  let carry = 0;
  for (const b of priorBudgets) {
    const spent = spentByYm.get(b.yearMonth) ?? 0;
    const surplus = b.limitCents + carry - spent;
    carry = surplus > 0 ? surplus : 0;
  }
  return carry;
}

export function pendingRecurringInMonth(
  rules: RecurringItem[],
  todayDay: number,
  year: number,
  month: number,
): { items: { rule: RecurringItem; date: number }[]; netCents: number } {
  const from = todayDay + 1;
  const to = Math.floor(Date.UTC(year, month - 1, daysInMonth(year, month)) / MS_PER_DAY);
  if (to < from) return { items: [], netCents: 0 };
  const items: { rule: RecurringItem; date: number }[] = [];
  let netCents = 0;
  for (const rule of rules) {
    if (!rule.active || rule.isEstimated || rule.nextDate == null) continue;
    let date = alignRuleToActiveMonth(rule.nextDate, rule);
    let guard = 0;
    while (date <= to && (rule.endDate == null || date <= rule.endDate) && guard++ < 1000) {
      if (date >= from) {
        items.push({ rule, date });
        netCents += rule.type === 'INCOME' ? rule.amountCents : -rule.amountCents;
      }
      date = advanceRuleActive(date, rule);
    }
  }
  items.sort((a, b) => a.date - b.date);
  return { items, netCents };
}

export function forecast6Months(
  all: TransactionItem[],
  rules: RecurringItem[],
  todayDay: number,
): { year: number; month: number; projectedBalanceCents: number }[] {
  const earliest = all.reduce((m, t) => Math.min(m, t.date), Infinity);
  let recentDaily = 0;
  if (Number.isFinite(earliest)) {
    const windowDays = Math.max(1, Math.min(90, todayDay - earliest + 1));
    const windowStart = todayDay - windowDays + 1;
    const totalVar = all
      .filter((t) => t.type === 'EXPENSE' && t.recurringId == null && t.date >= windowStart && t.date <= todayDay)
      .reduce((s, t) => s + t.amountCents, 0);
    recentDaily = totalVar / windowDays;
  }

  const varByYm = new Map<string, number>();
  for (const t of all) {
    if (t.type === 'EXPENSE' && t.recurringId == null && t.date <= todayDay) {
      const ym = epochDayYearMonth(t.date);
      const k = yearMonthKey(ym.year, ym.month);
      varByYm.set(k, (varByYm.get(k) ?? 0) + t.amountCents);
    }
  }

  const todayYm = epochDayYearMonth(todayDay);
  let balance = currentBalance(all, todayDay);
  const out: { year: number; month: number; projectedBalanceCents: number }[] = [];

  for (let i = 0; i < 6; i++) {
    const { year, month } = shiftYearMonth(todayYm.year, todayYm.month, i);
    const from = i === 0 ? todayDay + 1 : Math.floor(Date.UTC(year, month - 1, 1) / MS_PER_DAY);
    const to = Math.floor(Date.UTC(year, month - 1, daysInMonth(year, month)) / MS_PER_DAY);
    const days = to < from ? 0 : to - from + 1;

    let recurring = 0;
    if (days > 0) {
      for (const rule of rules) {
        if (!rule.active || rule.isEstimated || rule.nextDate == null) continue;
        let date = alignRuleToActiveMonth(rule.nextDate, rule);
        let guard = 0;
        while (date <= to && (rule.endDate == null || date <= rule.endDate) && guard++ < 1000) {
          if (date >= from) recurring += rule.type === 'INCOME' ? rule.amountCents : -rule.amountCents;
          date = advanceRuleActive(date, rule);
        }
      }
    }

    const prevYearTotal = varByYm.get(yearMonthKey(year - 1, month)) ?? 0;
    const daily =
      prevYearTotal > 0 ? (recentDaily + prevYearTotal / daysInMonth(year - 1, month)) / 2 : recentDaily;
    const variable = Math.round(daily * days);
    balance += recurring - variable;
    out.push({ year, month, projectedBalanceCents: balance });
  }
  return out;
}

export function createEmptyData(): NestData {
  return {
    formatVersion: 5,
    exportedAt: new Date().toISOString(),
    categories: DEFAULT_CATEGORIES,
    transactions: [],
    recurringRules: [],
    budgets: [],
    savingsGoals: [],
    cards: [],
    cardBudgets: [],
    monthlyCardTotalBudgets: [],
    plannedExpenses: [],
  };
}

/** Normalizes any v1..v5 object (localStorage, Firestore, or JSON backup) into [NestData]. */
export function normalizeNestData(rawObj: unknown): NestData {
  const parsed = rawObj as Record<string, unknown> | null;
  if (!parsed || typeof parsed !== 'object' || Number(parsed.formatVersion ?? 1) > 5) {
    throw new Error('Invalid backup');
  }
  const byBuiltIn = new Map(DEFAULT_CATEGORIES.map((c) => [c.builtInKey, c.id]));
  const categories: CategoryItem[] =
    Array.isArray(parsed.categories) && parsed.categories.length > 0 ? parsed.categories : DEFAULT_CATEGORIES;

  const rawTx = Array.isArray(parsed.transactions) ? parsed.transactions : [];
  const transactions: TransactionItem[] = rawTx.map((t: Record<string, unknown>) => ({
    id: Number(t.id),
    amountCents: Number(t.amountCents),
    type: t.type as TransactionItem['type'],
    categoryId:
      typeof t.categoryId === 'number'
        ? t.categoryId
        : (byBuiltIn.get(String(t.category ?? '')) ?? (t.type === 'INCOME' ? 13 : 11)),
    date: Number(t.date),
    note: String(t.note ?? ''),
    recurringId: t.recurringId != null ? Number(t.recurringId) : null,
    paymentMethod: t.paymentMethod === 'CASH' ? 'CASH' : 'CARD',
    cardId: t.cardId != null ? Number(t.cardId) : null,
    plannedExpenseId: t.plannedExpenseId != null ? Number(t.plannedExpenseId) : null,
  }));

  const rawRules = Array.isArray(parsed.recurringRules) ? parsed.recurringRules : [];
  const recurringRules: RecurringItem[] = rawRules.map((r: Record<string, unknown>) => ({
    id: Number(r.id),
    amountCents: Number(r.amountCents),
    type: r.type as RecurringItem['type'],
    categoryId:
      typeof r.categoryId === 'number'
        ? r.categoryId
        : (byBuiltIn.get(String(r.category ?? '')) ?? (r.type === 'INCOME' ? 13 : 11)),
    note: String(r.note ?? ''),
    frequency: r.frequency as Frequency,
    nextDate: r.nextDate != null ? Number(r.nextDate) : null,
    endDate: r.endDate != null ? Number(r.endDate) : null,
    active: r.active !== false,
    activeMonthsMask: typeof r.activeMonthsMask === 'number' ? r.activeMonthsMask : ALL_MONTHS_MASK,
    paymentMethod: r.paymentMethod === 'CASH' ? 'CASH' : 'CARD',
    cardId: r.cardId != null ? Number(r.cardId) : null,
    isEstimated: Boolean(r.isEstimated),
  }));

  const nowYm = (() => {
    const d = new Date();
    return yearMonthKey(d.getFullYear(), d.getMonth() + 1);
  })();

  const rawBudgets = Array.isArray(parsed.budgets) ? parsed.budgets : [];
  const budgets: BudgetItem[] = rawBudgets.map((b: Record<string, unknown>, idx: number) => ({
    categoryId:
      typeof b.categoryId === 'number' ? b.categoryId : (byBuiltIn.get(String(b.category ?? '')) ?? 11),
    yearMonth: typeof b.yearMonth === 'string' && b.yearMonth ? b.yearMonth : nowYm,
    limitCents: Number(b.limitCents),
    rollover: Boolean(b.rollover),
    sortOrder: typeof b.sortOrder === 'number' ? b.sortOrder : idx,
  }));

  const savingsGoals = (Array.isArray(parsed.savingsGoals) ? parsed.savingsGoals : []) as NestData['savingsGoals'];
  const rawCards = Array.isArray(parsed.cards) ? parsed.cards : [];
  const cards: CardAccountItem[] = rawCards.map((c: Record<string, unknown>) => ({
    id: Number(c.id),
    name: String(c.name ?? ''),
    initialBalanceCents: Number(c.initialBalanceCents ?? 0),
    monthlyBudgetCents: Number(c.monthlyBudgetCents ?? 0),
    colorHex: Number(c.colorHex ?? 0xffb79ced),
  }));
  const todayYm = epochDayYearMonth(todayEpochDay());
  const defaultPlannedYm = yearMonthKey(todayYm.year, todayYm.month);
  const rawCardBudgets = Array.isArray(parsed.cardBudgets) ? parsed.cardBudgets : [];
  const cardBudgets: NestData['cardBudgets'] =
    rawCardBudgets.length > 0
      ? rawCardBudgets.map((cb: Record<string, unknown>) => ({
          cardId: Number(cb.cardId),
          yearMonth: String(cb.yearMonth ?? defaultPlannedYm),
          limitCents: Number(cb.limitCents ?? 0),
        }))
      : cards
          .filter((c) => c.monthlyBudgetCents > 0)
          .map((c) => ({ cardId: c.id, yearMonth: defaultPlannedYm, limitCents: c.monthlyBudgetCents }));
  const rawMonthlyCardTotals = Array.isArray(parsed.monthlyCardTotalBudgets) ? parsed.monthlyCardTotalBudgets : [];
  const monthlyCardTotalBudgets: NestData['monthlyCardTotalBudgets'] =
    rawMonthlyCardTotals.length > 0
      ? rawMonthlyCardTotals.map((m: Record<string, unknown>) => ({
          yearMonth: String(m.yearMonth ?? defaultPlannedYm),
          limitCents: Number(m.limitCents ?? 0),
        }))
      : (() => {
          const byYm = new Map<string, number>();
          for (const cb of cardBudgets) {
            byYm.set(cb.yearMonth, (byYm.get(cb.yearMonth) ?? 0) + cb.limitCents);
          }
          return Array.from(byYm.entries())
            .filter(([, sum]) => sum > 0)
            .map(([yearMonth, limitCents]) => ({ yearMonth, limitCents }));
        })();
  const rawPlanned = Array.isArray(parsed.plannedExpenses) ? parsed.plannedExpenses : [];
  const plannedExpenses: PlannedExpenseItem[] = rawPlanned.map((p: Record<string, unknown>) => {
    const pDate = p.plannedDate != null ? Number(p.plannedDate) : null;
    const rawYm = typeof p.yearMonth === 'string' && p.yearMonth.trim() ? p.yearMonth.trim() : '';
    const derivedYm = pDate != null ? (() => { const ym = epochDayYearMonth(pDate); return yearMonthKey(ym.year, ym.month); })() : defaultPlannedYm;
    return {
      id: Number(p.id),
      title: String(p.title ?? ''),
      estimatedCents: Number(p.estimatedCents ?? 0),
      categoryId: Number(p.categoryId ?? 11),
      plannedDate: pDate,
      paymentMethod: p.paymentMethod === 'CASH' ? 'CASH' : 'CARD',
      cardId: p.cardId != null ? Number(p.cardId) : null,
      note: String(p.note ?? ''),
      dismissed: Boolean(p.dismissed),
      yearMonth: rawYm || derivedYm,
    };
  });

  return {
    formatVersion: 5,
    exportedAt: String(parsed.exportedAt ?? new Date().toISOString()),
    categories,
    transactions,
    recurringRules,
    budgets,
    savingsGoals,
    cards,
    cardBudgets,
    monthlyCardTotalBudgets,
    plannedExpenses,
  };
}

/** Parses Android v1..v5 JSON backups into normalized [NestData]. */
export function parseBackupJson(raw: string): NestData {
  return normalizeNestData(JSON.parse(raw));
}

export interface TemplateImportResult {
  transactions: {
    amountCents: number;
    type: 'EXPENSE' | 'INCOME';
    categoryName: string;
    date: number;
    note: string;
    paymentMethod: PaymentMethod;
  }[];
  budgets: { categoryName: string; yearMonth: string; limitCents: number }[];
  plannedExpenses: { title: string; estimatedCents: number; categoryName: string; plannedDate: number | null }[];
  savingsGoals: { name: string; savedCents: number; targetCents: number }[];
}

function splitCsvLine(line: string): string[] {
  if (line.includes('\t')) return line.split('\t').map((c) => c.trim());
  const semiCount = (line.match(/;/g) ?? []).length;
  const commaCount = (line.match(/,/g) ?? []).length;
  const sep = semiCount > commaCount ? ';' : ',';
  const out: string[] = [];
  let cur = '';
  let inQuotes = false;
  for (let i = 0; i < line.length; i++) {
    const ch = line[i];
    if (ch === '"') {
      inQuotes = !inQuotes;
    } else if (ch === sep && !inQuotes) {
      out.push(cur.trim());
      cur = '';
    } else {
      cur += ch;
    }
  }
  out.push(cur.trim());
  return out;
}

/** Parses pasted Excel/Google Sheets rows or full monthly CSV templates. */
export function parseTemplateFull(rawText: string): TemplateImportResult {
  const parsePrice = (raw: string): number | null => {
    let cleaned = raw.replace(/[€$\s]/g, '').trim();
    if (!cleaned) return null;
    const neg = cleaned.startsWith('-');
    cleaned = cleaned.replace(/^[-+]/, '');
    if (cleaned.includes(',') && cleaned.includes('.')) {
      cleaned = cleaned.replace(/\./g, '').replace(',', '.');
    } else if (cleaned.includes(',')) {
      cleaned = cleaned.replace(',', '.');
    }
    const val = Number(cleaned);
    if (!Number.isFinite(val)) return null;
    const cents = Math.round(val * 100);
    return neg ? -cents : cents;
  };
  const parseDate = (raw: string): number | null => {
    const s = raw.trim();
    if (/^\d{4}-\d{2}-\d{2}$/.test(s)) return isoToEpochDay(s);
    const m = /^(\d{1,2})[/\-.](\d{1,2})[/\-.](\d{2,4})$/.exec(s);
    if (!m) return null;
    const d = Number(m[1]);
    const mo = Number(m[2]);
    let y = Number(m[3]);
    if (y < 100) y += 2000;
    return Math.floor(Date.UTC(y, mo - 1, d) / MS_PER_DAY);
  };

  const rows = rawText
    .split(/\r?\n/)
    .filter((l) => l.trim().length > 0)
    .map(splitCsvLine);

  const todayYm = epochDayYearMonth(todayEpochDay());
  let monthDate = Math.floor(Date.UTC(todayYm.year, todayYm.month - 1, 1) / MS_PER_DAY);
  for (const cols of rows.slice(0, 3)) {
    if (cols.length >= 2 && cols[0].toLowerCase() === 'mes') {
      const parsed = parseDate(cols[1]);
      if (parsed != null) monthDate = parsed;
    }
  }
  const mYm = epochDayYearMonth(monthDate);
  const ymKey = yearMonthKey(mYm.year, mYm.month);

  const transactions: TemplateImportResult['transactions'] = [];
  const budgetsMap = new Map<string, TemplateImportResult['budgets'][number]>();
  const plannedExpenses: TemplateImportResult['plannedExpenses'] = [];
  const savingsGoals: TemplateImportResult['savingsGoals'] = [];

  let leftSection: 'NONE' | 'FIXED' | 'PLANNED' | 'ENVELOPES' = 'NONE';
  let inIncome = false;
  let inDist = false;
  let inGoals = false;

  for (const cols of rows) {
    const col0 = (cols[0] ?? '').trim();
    const col6 = (cols[6] ?? '').trim();
    const col7 = (cols[7] ?? '').trim();
    const col11 = (cols[11] ?? '').trim();
    const col12 = (cols[12] ?? '').trim();
    const col14 = (cols[14] ?? '').trim();
    const col19 = (cols[19] ?? '').trim();

    // 1. Daily expenses or Nest CSV
    const firstDate = parseDate(col0);
    const col0Low = col0.toLowerCase();
    const isDailyHeader = col0Low === 'día' || col0Low === 'dia' || col0Low === 'date' || cols.join(' ').toLowerCase().startsWith('día fecha descripción');
    if (!isDailyHeader) {
      if (firstDate != null && cols.length >= 4 && (cols[1]?.toUpperCase() === 'EXPENSE' || cols[1]?.toUpperCase() === 'INCOME')) {
        const type = cols[1].toUpperCase() as 'EXPENSE' | 'INCOME';
        const signed = parsePrice(cols[3] ?? '');
        if (signed != null && signed !== 0) {
          transactions.push({
            amountCents: Math.abs(signed),
            type: signed < 0 ? 'EXPENSE' : type,
            categoryName: (cols[2] ?? '').trim(),
            date: firstDate,
            note: (cols[4] ?? '').trim(),
            paymentMethod: 'CARD',
          });
        }
      } else {
        const offset = firstDate != null ? 0 : cols.length >= 4 && parseDate(cols[1] ?? '') != null ? 1 : -1;
        if (offset >= 0) {
          const d = parseDate(cols[offset] ?? '');
          const desc = (cols[offset + 1] ?? '').trim();
          const cents = parsePrice(cols[offset + 2] ?? '');
          const catRaw = (cols[offset + 3] ?? '').trim();
          if (d != null && cents != null && cents !== 0) {
            transactions.push({
              amountCents: Math.abs(cents),
              type: 'EXPENSE',
              categoryName: catRaw,
              date: d,
              note: desc,
              paymentMethod: 'CASH',
            });
          }
        }
      }
    }

    // 2. Orzamento mensual / Gastos previstos / Sobres efectivo (cols 6..7)
    if (col6.toLowerCase() === 'categoría' && col7.toLowerCase().includes('presupuesto')) {
      leftSection = 'FIXED';
    } else if (col6.toLowerCase().includes('gastos previstos')) {
      leftSection = 'PLANNED';
    } else if (col6.toLowerCase() === 'sobres efectivo') {
      leftSection = 'ENVELOPES';
    } else if (col6.toLowerCase().includes('sobres aforro')) {
      leftSection = 'NONE';
    } else if (leftSection === 'FIXED' || leftSection === 'ENVELOPES') {
      const cents = parsePrice(col7);
      if (col6 && cents != null && cents > 0) {
        const k = col6.toLowerCase();
        const prev = budgetsMap.get(k);
        budgetsMap.set(k, { categoryName: col6, yearMonth: ymKey, limitCents: Math.max(prev?.limitCents ?? 0, cents) });
      }
    } else if (leftSection === 'PLANNED') {
      const cents = parsePrice(col7);
      if (col6 && cents != null && cents > 0) {
        plannedExpenses.push({ title: col6, estimatedCents: cents, categoryName: col6, plannedDate: monthDate });
      }
    }

    // 3. Ingresos (cols 11..12)
    if (col11.toLowerCase() === 'ingresos') {
      inIncome = true;
    } else if (inIncome) {
      if (col11.toLowerCase().startsWith('total') || col11.toLowerCase().startsWith('diñeiro') || col11.toLowerCase().startsWith('dinero')) {
        inIncome = false;
      } else {
        const cents = parsePrice(col12);
        if (col11 && cents != null && cents > 0) {
          transactions.push({
            amountCents: cents,
            type: 'INCOME',
            categoryName: 'SALARY',
            date: monthDate,
            note: col11,
            paymentMethod: 'CARD',
          });
        }
      }
    }

    // 4. Sobres efectivo distribución mes (cols 14..17)
    if ((cols[15] ?? '').trim().toLowerCase() === 'hai' && (cols[17] ?? '').trim().toLowerCase() === 'total') {
      inDist = true;
    } else if (inDist) {
      if (col14.toLowerCase().startsWith('total') || col14.toLowerCase().startsWith('deixar')) {
        inDist = false;
      } else if (col14) {
        const total = parsePrice(cols[17] ?? '') ?? ((parsePrice(cols[15] ?? '') ?? 0) + (parsePrice(cols[16] ?? '') ?? 0));
        if (total > 0) {
          const k = col14.toLowerCase();
          const prev = budgetsMap.get(k);
          budgetsMap.set(k, { categoryName: col14, yearMonth: ymKey, limitCents: Math.max(prev?.limitCents ?? 0, total) });
        }
      }
    }

    // 5. Sobres aforro (cols 19..24)
    if ((cols[20] ?? '').trim().toLowerCase() === 'hai' && (cols[24] ?? '').trim().toLowerCase().includes('obxetivo')) {
      inGoals = true;
    } else if (inGoals) {
      if (col19.toLowerCase().includes('total sobres aforro') || col14.toLowerCase().includes('total sobres aforro')) {
        inGoals = false;
      } else if (col19 && col19.toLowerCase() !== 'sobra') {
        const hai = parsePrice(cols[20] ?? '') ?? 0;
        const add = parsePrice(cols[21] ?? '') ?? 0;
        const sub = parsePrice(cols[22] ?? '') ?? 0;
        const finalMes = parsePrice(cols[23] ?? '') ?? Math.max(0, hai + add - sub);
        const target = parsePrice(cols[24] ?? '') ?? 0;
        if (target > 0 || finalMes > 0) {
          savingsGoals.push({ name: col19, savedCents: Math.max(0, finalMes), targetCents: Math.max(target, finalMes) });
        }
      }
    }
  }

  return {
    transactions,
    budgets: Array.from(budgetsMap.values()),
    plannedExpenses,
    savingsGoals,
  };
}

export function buildCsv(transactions: TransactionItem[], catNames: Map<number, string>): string {
  const escape = (v: string) => {
    const clean = v.replace(/\r?\n/g, ' ');
    return clean.includes(',') || clean.includes('"') ? `"${clean.replace(/"/g, '""')}"` : clean;
  };
  const lines = ['Date,Type,Category,AmountEUR,Note'];
  for (const t of [...transactions].sort((a, b) => b.date - a.date)) {
    const amount = (t.type === 'EXPENSE' ? '-' : '') + toInputText(t.amountCents);
    lines.push(`${dateToIso(t.date)},${t.type},${escape(catNames.get(t.categoryId) ?? '')},${amount},${escape(t.note)}`);
  }
  return lines.join('\n');
}
