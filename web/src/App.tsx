import { useEffect, useMemo, useState } from 'react';
import type { User } from 'firebase/auth';
import {
  buildCsv,
  budgetCarryOverCents,
  cardBalanceCents,
  cardSpentInMonthCents,
  cashBalanceCents,
  colorHexToCss,
  currentBalance,
  dateToIso,
  daysInMonth,
  epochDayYearMonth,
  filterNumericInput,
  forecast6Months,
  formatDateShort,
  formatMoney,
  formatSignedMoney,
  isMonthActive,
  isoToEpochDay,
  monthLabel,
  parseBackupJson,
  parseTemplateFull,
  parseToCents,
  pendingRecurringInMonth,
  processDueRecurring,
  shiftYearMonth,
  summarize,
  todayEpochDay,
  toInputText,
  totalNetWorthCents,
  yearMonthKey,
} from './domain';
import { categoryLabel, frequencyLabel, T } from './i18n';
import {
  createSharedHousehold,
  isFirebaseConfigured,
  joinSharedHousehold,
  leaveSharedHousehold,
  loadLocalData,
  loginWithEmail,
  loginWithGoogle,
  logout,
  registerWithEmail,
  saveLocalData,
  saveWorkspaceData,
  subscribeAuth,
  subscribeUserHousehold,
  subscribeWorkspaceData,
} from './storage';
import {
  ALL_MONTHS_MASK,
  CATEGORY_PALETTE,
  type BudgetItem,
  type CardAccountItem,
  type CardBudgetItem,
  type CategoryItem,
  type Frequency,
  type MonthlyCardTotalBudgetItem,
  type NestData,
  type PaymentMethod,
  type PlannedExpenseItem,
  type RecurringItem,
  type SavingsGoalItem,
  type TransactionItem,
  type TransactionType,
} from './types';

type Tab = 'home' | 'moves' | 'fixed' | 'savings' | 'forecast' | 'closings' | 'settings';
type ThemeMode = 'dark' | 'light';

export function App() {
  const [theme, setTheme] = useState<ThemeMode>(() =>
    localStorage.getItem('nest_web_theme') === 'light' ? 'light' : 'dark',
  );
  const [preferDescTitle, setPreferDescTitle] = useState<boolean>(() =>
    localStorage.getItem('nest_web_title_mode') === 'description',
  );
  const [user, setUser] = useState<User | null>(null);
  const [householdId, setHouseholdId] = useState<string | null>(null);
  const [authReady, setAuthReady] = useState(!isFirebaseConfigured);
  const [localBypass, setLocalBypass] = useState(false);
  const [data, setData] = useState<NestData>(() => processDueRecurring(loadLocalData(), todayEpochDay()));
  const [tab, setTab] = useState<Tab>('home');
  const [toast, setToast] = useState<string | null>(null);

  const today = todayEpochDay();
  const todayYm = epochDayYearMonth(today);
  const [selYear, setSelYear] = useState(todayYm.year);
  const [selMonth, setSelMonth] = useState(todayYm.month);

  useEffect(() => {
    localStorage.setItem('nest_web_title_mode', preferDescTitle ? 'description' : 'category');
  }, [preferDescTitle]);

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem('nest_web_theme', theme);
    const meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', theme === 'light' ? '#F6F2EC' : '#1B1918');
  }, [theme]);

  useEffect(
    () =>
      subscribeAuth((u) => {
        setUser(u);
        setAuthReady(true);
        if (u) setLocalBypass(false);
      }),
    [],
  );

  useEffect(() => {
    if (!user) {
      setHouseholdId(null);
      return;
    }
    return subscribeUserHousehold(user.uid, setHouseholdId);
  }, [user]);

  useEffect(() => {
    if (!user) return;
    return subscribeWorkspaceData(user.uid, householdId, (cloud) => {
      const processed = processDueRecurring(cloud, todayEpochDay());
      setData(processed);
      saveLocalData(processed);
    });
  }, [user, householdId]);

  function updateData(updater: (prev: NestData) => NestData) {
    setData((prev) => {
      const next = updater(prev);
      saveLocalData(next);
      if (user) void saveWorkspaceData(user.uid, householdId, next);
      return next;
    });
  }

  function showToast(msg: string) {
    setToast(msg);
    setTimeout(() => setToast((cur) => (cur === msg ? null : cur)), 3200);
  }

  const catMap = useMemo(() => new Map(data.categories.map((c) => [c.id, c])), [data.categories]);

  if (!authReady) {
    return <div className="login-page"><div style={{ color: 'var(--muted)', fontWeight: 700 }}>Nest…</div></div>;
  }

  if (isFirebaseConfigured && !user && !localBypass) {
    return <LoginPage theme={theme} onToggleTheme={() => setTheme((t) => (t === 'dark' ? 'light' : 'dark'))} onContinueLocal={() => setLocalBypass(true)} />;
  }

  const navItems: [Tab, string, string, string][] = [
    ['home', T.navHome, T.navHome, '🏠'],
    ['moves', T.navMoves, T.navMoves, '📋'],
    ['fixed', T.navFixed, T.navFixed, '🔁'],
    ['savings', T.navSavings, T.navSavings, '🐷'],
    ['forecast', T.navForecast, T.navForecastShort, '📈'],
    ['closings', T.navClosings, T.navClosings, '✅'],
  ];

  return (
    <div className="layout-frame">
      <aside className="sidebar">
        <div>
          <div className="sidebar-brand">
            <img src="/icon-192.png" alt="Nest" />
            <strong style={{ fontSize: 20, fontWeight: 900, color: 'var(--purple)' }}>Nest</strong>
          </div>
          <div className="sidebar-nav">
            {navItems.map(([id, label, , icon]) => (
              <button key={id} className={`side-btn ${tab === id ? 'active' : ''}`} onClick={() => setTab(id)}>
                {icon} {label}
              </button>
            ))}
            <button className={`side-btn ${tab === 'settings' ? 'active' : ''}`} onClick={() => setTab('settings')}>
              ⚙ {T.navSettings}
            </button>
          </div>
        </div>
        <div className="sidebar-user">
          <div className="chip-row" style={{ marginBottom: user ? 10 : 0 }}>
            <button className={`chip ${theme === 'dark' ? 'active' : ''}`} onClick={() => setTheme('dark')}>{T.themeDark}</button>
            <button className={`chip ${theme === 'light' ? 'active' : ''}`} onClick={() => setTheme('light')}>{T.themeLight}</button>
          </div>
          {user && <div>{user.email ?? user.uid}</div>}
          {householdId && <div style={{ color: 'var(--purple)', fontWeight: 700, marginTop: 4 }}>{householdId}</div>}
        </div>
      </aside>

      <main className="app-shell">
        {tab === 'home' && (
          <HomeView
            data={data}
            catMap={catMap}
            selYear={selYear}
            selMonth={selMonth}
            onChangeMonth={(d) => {
              const s = shiftYearMonth(selYear, selMonth, d);
              setSelYear(s.year);
              setSelMonth(s.month);
            }}
            onOpenSettings={() => setTab('settings')}
            onOpenForecast={() => setTab('forecast')}
            updateData={updateData}
          />
        )}
        {tab === 'moves' && (
          <MovesView
            data={data}
            catMap={catMap}
            selYear={selYear}
            selMonth={selMonth}
            preferDescTitle={preferDescTitle}
            onChangeMonth={(d) => {
              const s = shiftYearMonth(selYear, selMonth, d);
              setSelYear(s.year);
              setSelMonth(s.month);
            }}
            updateData={updateData}
            showToast={showToast}
          />
        )}
        {tab === 'fixed' && <FixedView data={data} catMap={catMap} preferDescTitle={preferDescTitle} updateData={updateData} />}
        {tab === 'savings' && <SavingsView data={data} updateData={updateData} />}
        {tab === 'forecast' && (
          <ForecastView
            data={data}
            catMap={catMap}
            selYear={selYear}
            selMonth={selMonth}
            preferDescTitle={preferDescTitle}
            onChangeMonth={(d) => {
              const s = shiftYearMonth(selYear, selMonth, d);
              setSelYear(s.year);
              setSelMonth(s.month);
            }}
            updateData={updateData}
          />
        )}
        {tab === 'closings' && <ClosingsView data={data} catMap={catMap} />}
        {tab === 'settings' && (
          <SettingsView
            data={data}
            user={user}
            householdId={householdId}
            theme={theme}
            onChangeTheme={setTheme}
            preferDescTitle={preferDescTitle}
            onChangePreferDescTitle={setPreferDescTitle}
            updateData={updateData}
            showToast={showToast}
          />
        )}
      </main>

      {toast && <div className="toast">{toast}</div>}

      <nav className="bottom-nav">
        <div className="bottom-nav-inner">
          {navItems.map(([id, , shortLabel, icon]) => (
            <button key={id} className={`nav-btn ${tab === id ? 'active' : ''}`} onClick={() => setTab(id)}>
              <span style={{ fontSize: 15, lineHeight: 1 }}>{icon}</span>
              <span>{shortLabel}</span>
            </button>
          ))}
        </div>
      </nav>
    </div>
  );
}

function LoginPage({
  theme,
  onToggleTheme,
  onContinueLocal,
}: {
  theme: ThemeMode;
  onToggleTheme: () => void;
  onContinueLocal: () => void;
}) {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [err, setErr] = useState<string | null>(null);

  return (
    <div className="login-page">
      <div className="login-box">
        <div className="row-between" style={{ justifyContent: 'flex-end' }}>
          <button className="chip" onClick={onToggleTheme}>
            {theme === 'dark' ? T.themeLight : T.themeDark}
          </button>
        </div>
        <div className="login-brand">
          <img src="/icon-192.png" alt="Nest" />
          <div style={{ fontSize: 26, fontWeight: 900, color: 'var(--purple)' }}>Nest</div>
          <div style={{ fontSize: 13, color: 'var(--muted)' }}>{T.loginWelcome}</div>
        </div>
        <button className="btn-primary" onClick={() => void loginWithGoogle().catch((e) => setErr(String(e)))}>
          {T.signInGoogle}
        </button>
        <div style={{ height: 1, background: 'var(--divider)', margin: '4px 0' }} />
        <input className="input" type="email" placeholder={T.email} value={email} onChange={(e) => setEmail(e.target.value)} />
        <input className="input" type="password" placeholder={T.password} value={password} onChange={(e) => setPassword(e.target.value)} />
        {err && <div style={{ fontSize: 12, color: 'var(--salmon)' }}>{err}</div>}
        <div className="row-gap">
          <button
            className="btn-outline"
            onClick={() => void loginWithEmail(email, password).catch((e) => setErr(String(e)))}
          >
            {T.signIn}
          </button>
          <button
            className="btn-outline"
            onClick={() => void registerWithEmail(email, password).catch((e) => setErr(String(e)))}
          >
            {T.signUp}
          </button>
        </div>
        <button
          style={{ border: 0, background: 'transparent', color: 'var(--muted)', fontSize: 12, cursor: 'pointer', marginTop: 4 }}
          onClick={onContinueLocal}
        >
          {T.continueLocal}
        </button>
      </div>
    </div>
  );
}

const DEFAULT_HOME_CARD_ORDER = [
  'net_worth',
  'day_strip',
  'envelopes',
  'pending_recurring',
  'forecast_shortcut',
  'breakdown',
  'forecast_table',
  'monthly_summary',
] as const;

type HomeCardId = (typeof DEFAULT_HOME_CARD_ORDER)[number];

function loadHomeCardOrder(): HomeCardId[] {
  try {
    const raw = localStorage.getItem('nest_web_home_order');
    if (!raw) return [...DEFAULT_HOME_CARD_ORDER];
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [...DEFAULT_HOME_CARD_ORDER];
    const valid = parsed.filter((id): id is HomeCardId => (DEFAULT_HOME_CARD_ORDER as readonly string[]).includes(id));
    const missing = DEFAULT_HOME_CARD_ORDER.filter((id) => !valid.includes(id));
    return [...valid, ...missing];
  } catch {
    return [...DEFAULT_HOME_CARD_ORDER];
  }
}

function HomeView({
  data,
  catMap,
  selYear,
  selMonth,
  onChangeMonth,
  onOpenSettings,
  onOpenForecast,
  updateData,
}: {
  data: NestData;
  catMap: Map<number, CategoryItem>;
  selYear: number;
  selMonth: number;
  onChangeMonth: (d: number) => void;
  onOpenSettings: () => void;
  onOpenForecast: () => void;
  updateData: (fn: (d: NestData) => NestData) => void;
}) {
  const [envOpen, setEnvOpen] = useState(true);
  const [reordering, setReordering] = useState(false);
  const [reorderingCards, setReorderingCards] = useState(false);
  const [cardOrder, setCardOrder] = useState<HomeCardId[]>(() => loadHomeCardOrder());
  const [pendingOpen, setPendingOpen] = useState(false);

  const moveHomeCard = (id: HomeCardId, delta: number) => {
    setCardOrder((prev) => {
      const idx = prev.indexOf(id);
      const tgt = idx + delta;
      if (idx < 0 || tgt < 0 || tgt >= prev.length) return prev;
      const next = [...prev];
      const [moved] = next.splice(idx, 1);
      next.splice(tgt, 0, moved);
      localStorage.setItem('nest_web_home_order', JSON.stringify(next));
      return next;
    });
  };

  const resetHomeCardOrder = () => {
    const next = [...DEFAULT_HOME_CARD_ORDER];
    localStorage.setItem('nest_web_home_order', JSON.stringify(next));
    setCardOrder(next);
  };

  const [quickTxOpen, setQuickTxOpen] = useState(false);
  const [pickCatOpen, setPickCatOpen] = useState(false);
  const [editBudgetCatId, setEditBudgetCatId] = useState<number | null>(null);
  const [editCard, setEditCard] = useState<CardAccountItem | null>(null);
  const [pickCardOpen, setPickCardOpen] = useState(false);
  const [globalCardModalOpen, setGlobalCardModalOpen] = useState(false);

  const today = todayEpochDay();
  const todayYm = epochDayYearMonth(today);
  const isCurrent = selYear === todayYm.year && selMonth === todayYm.month;
  const totalDays = daysInMonth(selYear, selMonth);
  const todayDom = isCurrent ? new Date().getDate() : null;

  const monthItems = data.transactions.filter((t) => {
    const ym = epochDayYearMonth(t.date);
    return ym.year === selYear && ym.month === selMonth;
  });
  const sum = summarize(monthItems);
  const spentByCat = new Map<number, number>();
  const spentDays = new Set<number>();
  let monthCashExpense = 0;
  let monthCardExpense = 0;
  for (const t of monthItems) {
    if (t.type === 'EXPENSE') {
      if ((t.paymentMethod ?? 'CARD') === 'CASH') {
        spentByCat.set(t.categoryId, (spentByCat.get(t.categoryId) ?? 0) + t.amountCents);
        monthCashExpense += t.amountCents;
      } else {
        monthCardExpense += t.amountCents;
      }
      spentDays.add(new Date(t.date * 86_400_000).getUTCDate());
    }
  }

  const monthKey = yearMonthKey(selYear, selMonth);
  const prevShifted = shiftYearMonth(selYear, selMonth, -1);
  const prevMonthKey = yearMonthKey(prevShifted.year, prevShifted.month);
  const budgets = data.budgets.filter((b) => b.yearMonth === monthKey).sort((a, b) => a.sortOrder - b.sortOrder);
  const prevBudgets = data.budgets.filter((b) => b.yearMonth === prevMonthKey).sort((a, b) => a.sortOrder - b.sortOrder);
  const hasBudgets = budgets.length > 0;
  const carryByCat = new Map(
    budgets.map((b) => [b.categoryId, budgetCarryOverCents(b.categoryId, data.budgets, data.transactions, selYear, selMonth)]),
  );
  const totalBudget = budgets.reduce((s, b) => s + b.limitCents + (carryByCat.get(b.categoryId) ?? 0), 0);

  const endOfSelDay = Math.floor(Date.UTC(selYear, selMonth - 1, totalDays) / 86_400_000);
  const prevEndDay = Math.floor(Date.UTC(selYear, selMonth - 1, 0) / 86_400_000);
  const prevMonthBal = currentBalance(data.transactions, prevEndDay);
  const refDay = isCurrent ? today : endOfSelDay;
  const balEnd = currentBalance(data.transactions, endOfSelDay);
  const allocatedEnvelopes = budgets.reduce((s, b) => s + b.limitCents, 0);
  const rawNetWorth = totalNetWorthCents(data.cards, data.transactions, refDay);
  const cashBal = cashBalanceCents(data.transactions, refDay);
  const cardsBal = rawNetWorth - cashBal - allocatedEnvelopes;
  const allCardBudgets = data.cardBudgets ?? [];
  const monthCardBudgets = allCardBudgets.filter((cb) => cb.yearMonth === monthKey);
  const cardBudgetMap = new Map(monthCardBudgets.map((cb) => [cb.cardId, cb.limitCents]));
  const hasPrevCardBudgets = allCardBudgets.some((cb) => cb.yearMonth === prevMonthKey);
  const globalCardBudgetCents = (data.monthlyCardTotalBudgets ?? []).find((m) => m.yearMonth === monthKey)?.limitCents ?? 0;
  const cardsBudgetTotal = globalCardBudgetCents > 0 ? globalCardBudgetCents : monthCardBudgets.reduce((s, cb) => s + cb.limitCents, 0);
  const monthCashIncome = monthItems.filter((t) => t.type === 'INCOME' && t.paymentMethod === 'CASH').reduce((s, t) => s + t.amountCents, 0);
  const monthCardIncome = monthItems.filter((t) => t.type === 'INCOME' && (t.paymentMethod ?? 'CARD') === 'CARD').reduce((s, t) => s + t.amountCents, 0);
  const bankBase = monthCardIncome > 0 ? monthCardIncome : cardsBudgetTotal;
  const realBankAfterEnvelopes = bankBase - monthCardExpense - allocatedEnvelopes;
  const cardsShown = realBankAfterEnvelopes < 0
    ? realBankAfterEnvelopes
    : cardsBudgetTotal > 0
      ? cardsBudgetTotal - monthCardExpense
      : monthCardIncome - monthCardExpense - allocatedEnvelopes;
  const monthCards = data.cards.filter((c) => cardBudgetMap.has(c.id) || cardSpentInMonthCents(c.id, monthItems) > 0);

  const masterSpent = hasBudgets ? monthCashExpense : sum.expenseCents;
  const refCents = hasBudgets ? Math.max(1, totalBudget) : Math.max(1, balEnd + sum.expenseCents);
  const remCents = hasBudgets ? totalBudget - monthCashExpense : balEnd;
  const cashShown = hasBudgets ? allocatedEnvelopes - monthCashExpense : monthCashIncome - monthCashExpense;
  const netWorth = realBankAfterEnvelopes < 0 ? realBankAfterEnvelopes - monthCashExpense : cashShown + cardsShown;
  const spentRatio = Math.min(1, Math.max(0, masterSpent / refCents));
  const dayMarker = isCurrent && todayDom ? todayDom / totalDays : selYear < todayYm.year || (selYear === todayYm.year && selMonth < todayYm.month) ? 1 : 0;
  const daysLeft = isCurrent && todayDom ? Math.max(1, totalDays - todayDom + 1) : totalDays;
  const dailyLeft = Math.floor(Math.max(0, remCents) / daysLeft);
  const aheadOfPace = isCurrent && spentRatio > dayMarker;

  const pending = isCurrent ? pendingRecurringInMonth(data.recurringRules, today, selYear, selMonth) : { items: [], netCents: 0 };

  function moveBudget(catId: number, delta: number) {
    const ids = budgets.map((b) => b.categoryId);
    const idx = ids.indexOf(catId);
    const tgt = idx + delta;
    if (idx < 0 || tgt < 0 || tgt >= ids.length) return;
    const [moved] = ids.splice(idx, 1);
    ids.splice(tgt, 0, moved);
    updateData((d) => ({
      ...d,
      budgets: d.budgets.map((b) => (b.yearMonth === monthKey ? { ...b, sortOrder: ids.indexOf(b.categoryId) } : b)),
    }));
  }

  function copyPrevBudgets() {
    if (prevBudgets.length === 0) return;
    updateData((d) => {
      const existingCats = new Set(d.budgets.filter((b) => b.yearMonth === monthKey).map((b) => b.categoryId));
      const copied = prevBudgets
        .filter((b) => !existingCats.has(b.categoryId))
        .map((b, idx) => ({ ...b, yearMonth: monthKey, sortOrder: idx }));
      return { ...d, budgets: [...d.budgets, ...copied] };
    });
  }

  return (
    <div className="stack">
      <div className="row-between">
        <button className="circle-btn" onClick={() => onChangeMonth(-1)}>‹</button>
        <div style={{ textAlign: 'center' }}>
          <div style={{ fontWeight: 800, fontSize: 17 }}>{monthLabel(selYear, selMonth)} {selYear}</div>
          <div style={{ fontSize: 12, color: 'var(--muted)' }}>
            {isCurrent && todayDom ? T.rangeToday(totalDays, todayDom) : T.rangeOther(totalDays)}
          </div>
        </div>
        <div className="row-gap">
          <button className="circle-btn" onClick={() => onChangeMonth(1)}>›</button>
          <button className="circle-btn" onClick={onOpenSettings} title={T.navSettings}>⚙</button>
        </div>
      </div>

      <div className="row-between" style={{ justifyContent: 'flex-end', gap: 8 }}>
        {reorderingCards && (
          <button className="chip" onClick={resetHomeCardOrder}>{T.homeResetOrder}</button>
        )}
        <button className={`chip ${reorderingCards ? 'active' : ''}`} onClick={() => setReorderingCards((v) => !v)}>
          {reorderingCards ? `✓ ${T.done}` : `⇅ ${T.homeReorderCards}`}
        </button>
      </div>

      {(() => {
        const activePlanned = data.plannedExpenses.filter((p) => !p.dismissed && p.yearMonth === monthKey);
        const plannedTotal = activePlanned.reduce((s, p) => s + p.estimatedCents, 0);
        const expectedTotal = totalBudget + plannedTotal;
        const eomForecast = forecast6Months(data.transactions, data.recurringRules, today)[0];
        const monthStartDay = isoToEpochDay(`${yearMonthKey(selYear, selMonth)}-01`);
        const activeFixed = data.recurringRules.filter(
          (r) =>
            r.active &&
            r.type === 'EXPENSE' &&
            isMonthActive(r.activeMonthsMask, selMonth) &&
            (r.endDate == null || r.endDate >= monthStartDay),
        );
        const fixedTotal = activeFixed.reduce((s, r) => s + r.amountCents, 0);
        const catTotalsMap = new Map<number, number>();
        for (const t of monthItems) {
          if (t.type === 'EXPENSE') {
            catTotalsMap.set(t.categoryId, (catTotalsMap.get(t.categoryId) ?? 0) + t.amountCents);
          }
        }
        const catTotals = Array.from(catTotalsMap.entries()).sort((a, b) => b[1] - a[1]);

        const visibleCards = cardOrder.filter((id) => {
          if (id === 'pending_recurring') return isCurrent && pending.items.length > 0;
          if (id === 'forecast_table') return activeFixed.length > 0 || activePlanned.length > 0;
          return true;
        });

        const cardTitle = (id: HomeCardId) => {
          switch (id) {
            case 'net_worth': return T.netWorth;
            case 'day_strip': return T.homeCardDayStrip;
            case 'envelopes': return hasBudgets ? T.envelopes : T.whereItGoes;
            case 'pending_recurring': return T.homeCardPending;
            case 'forecast_shortcut': return T.navForecast;
            case 'breakdown': return T.homeBreakdownTitle;
            case 'forecast_table': return T.homeForecastTableTitle;
            case 'monthly_summary': return T.homeMonthlySummaryTitle(monthLabel(selYear, selMonth));
          }
        };

        const renderCardBody = (id: HomeCardId) => {
          if (id === 'net_worth') {
            return (
          <div className="card stack" style={{ gap: 10 }}>
            <div className="row-between">
              <strong style={{ fontSize: 15 }}>{T.netWorth}</strong>
              <strong style={{ fontSize: 22, color: netWorth >= 0 ? 'var(--sage)' : 'var(--salmon)' }}>{formatMoney(netWorth)}</strong>
            </div>
            <div className="grid2">
              <div style={{ background: 'var(--surface-high)', borderRadius: 12, padding: 10 }}>
                <div style={{ fontSize: 11, color: 'var(--muted)' }}>💵 {T.cash}</div>
                <div style={{ fontWeight: 800, fontSize: 15 }}>{formatMoney(cashShown)}</div>
                <div style={{ fontSize: 11, color: 'var(--muted)' }}>{T.budgetShort(formatMoney(totalBudget))}</div>
              </div>
              <div
                style={{ background: 'var(--surface-high)', borderRadius: 12, padding: 10, cursor: 'pointer' }}
                onClick={() => setGlobalCardModalOpen(true)}
              >
                <div style={{ fontSize: 11, color: 'var(--muted)' }}>💳 {T.cards} ✎</div>
                <div style={{ fontWeight: 800, fontSize: 15 }}>{formatMoney(cardsShown)}</div>
                <div style={{ fontSize: 11, color: 'var(--muted)' }}>{T.budgetShort(formatMoney(cardsBudgetTotal))}</div>
              </div>
            </div>
            {(cardsBudgetTotal > 0 || monthCardExpense > 0) && (() => {
              const cRatio = cardsBudgetTotal > 0 ? Math.min(1, monthCardExpense / cardsBudgetTotal) : 1;
              const cColor = cardsBudgetTotal > 0 && monthCardExpense > cardsBudgetTotal ? 'var(--salmon)' : 'var(--purple)';
              return (
                <div className="stack" style={{ gap: 4 }}>
                  <div className="row-between" style={{ fontSize: 11, color: 'var(--muted)' }}>
                    <span>{T.cardsSpentVsBudget(formatMoney(monthCardExpense), formatMoney(cardsBudgetTotal))}</span>
                    {cardsBudgetTotal > 0 && <strong style={{ color: cColor }}>{Math.round(cRatio * 100)}%</strong>}
                  </div>
                  <div className="mini-bar" style={{ height: 7, background: 'var(--surface-high)' }}>
                    <div style={{ width: `${cRatio * 100}%`, background: cColor }} />
                  </div>
                </div>
              );
            })()}
            {monthCards.map((c) => {
              const cBudget = cardBudgetMap.get(c.id) ?? 0;
              const cSpent = cardSpentInMonthCents(c.id, monthItems);
              return (
                <div
                  key={c.id}
                  className="row-between"
                  style={{ fontSize: 13, cursor: 'pointer', padding: '4px 2px' }}
                  onClick={() => setEditCard(c)}
                >
                  <span style={{ fontWeight: 600 }}>💳 {c.name}</span>
                  <span style={{ color: 'var(--muted)' }}>
                    {T.homeCardSpent(formatMoney(cSpent))}{cBudget > 0 ? ` · ${T.budgetShort(formatMoney(cBudget))}` : ''}
                  </span>
                </div>
              );
            })}
            {monthCardBudgets.length === 0 && hasPrevCardBudgets && (
              <button
                className="btn-outline"
                style={{ color: 'var(--purple)' }}
                onClick={() => {
                  updateData((d) => {
                    const existing = d.cardBudgets ?? [];
                    const existingIds = new Set(existing.filter((cb) => cb.yearMonth === monthKey).map((cb) => cb.cardId));
                    const copied = existing
                      .filter((cb) => cb.yearMonth === prevMonthKey && !existingIds.has(cb.cardId))
                      .map((cb) => ({ ...cb, yearMonth: monthKey }));
                    return copied.length > 0 ? { ...d, cardBudgets: [...existing, ...copied] } : d;
                  });
                }}
              >
                {T.homeCopyPrevCards}
              </button>
            )}
            <div className="row-between">
              <button className="chip" style={{ color: 'var(--sage)' }} onClick={() => setGlobalCardModalOpen(true)}>✎ {T.homeSetGlobalCardBudget}</button>
              <button className="chip" onClick={() => setPickCardOpen(true)}>+ {T.homeAssignCardBudget}</button>
            </div>
          </div>
            );
          }
          if (id === 'day_strip') {
            return (
              <div className="stack" style={{ gap: 10 }}>

          <div>
            <div className="day-strip">
              {Array.from({ length: totalDays }, (_, i) => i + 1).map((d) => {
                const cls = [
                  'day-bar',
                  todayDom === d ? 'today' : todayDom == null || d < todayDom ? 'past' : '',
                  spentDays.has(d) ? 'spent' : '',
                ].join(' ');
                return <div key={d} className={cls} />;
              })}
            </div>
            <div className="row-between" style={{ fontSize: 11, color: 'var(--muted)', marginTop: 4 }}>
              <span>1</span><span>10</span><span>20</span><span>{totalDays}</span>
            </div>
          </div>

          <div className="grid2">
            <div className="card">
              <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.moneyIn}</div>
              <div style={{ fontSize: 20, fontWeight: 800, color: 'var(--sage)' }}>{formatSignedMoney(sum.incomeCents)}</div>
            </div>
            <div className="card">
              <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.moneyOut}</div>
              <div style={{ fontSize: 20, fontWeight: 800, color: 'var(--salmon)' }}>{formatMoney(-sum.expenseCents)}</div>
            </div>
          </div>

          <div className="grid2">
            <div className="card">
              <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.monthBalance}</div>
              <div style={{ fontSize: 20, fontWeight: 800, color: sum.balanceCents >= 0 ? 'var(--sage)' : 'var(--salmon)' }}>
                {formatSignedMoney(sum.balanceCents)}
              </div>
            </div>
            <div className="card">
              <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.prevMonthBalance}</div>
              <div style={{ fontSize: 20, fontWeight: 800, color: prevMonthBal >= 0 ? 'var(--sage)' : 'var(--salmon)' }}>
                {formatSignedMoney(prevMonthBal)}
              </div>
            </div>
          </div>
              </div>
            );
          }
          if (id === 'pending_recurring') {
            return (
            <div className="card" style={{ cursor: 'pointer' }} onClick={() => setPendingOpen((v) => !v)}>
              <div className="row-between">
                <div>
                  <div style={{ fontWeight: 700, fontSize: 14 }}>{T.pendingTitle(pending.items.length)} {pendingOpen ? '▾' : '▸'}</div>
                  <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.pendingHint}</div>
                </div>
                <div style={{ fontWeight: 800, color: pending.netCents >= 0 ? 'var(--sage)' : 'var(--salmon)' }}>
                  {formatSignedMoney(pending.netCents)}
                </div>
              </div>
              {pendingOpen && (
                <div className="stack" style={{ marginTop: 10, gap: 6 }}>
                  {pending.items.map((it, idx) => {
                    const cat = catMap.get(it.rule.categoryId);
                    return (
                      <div key={idx} className="row-between" style={{ fontSize: 12 }}>
                        <span style={{ color: 'var(--muted)' }}>
                          {formatDateShort(it.date)} · {[cat ? categoryLabel(cat) : '', it.rule.note].filter(Boolean).join(' · ')}
                        </span>
                        <span style={{ fontWeight: 700, color: it.rule.type === 'INCOME' ? 'var(--sage)' : 'var(--salmon)' }}>
                          {formatMoney(it.rule.type === 'INCOME' ? it.rule.amountCents : -it.rule.amountCents)}
                        </span>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
            );
          }
          if (id === 'envelopes') {
            return (
              <div className="stack">
          <div className="row-between">
            <span
              style={{ fontWeight: 800, fontSize: 15, cursor: 'pointer' }}
              onClick={() => {
                setEnvOpen((v) => !v);
                if (envOpen) setReordering(false);
              }}
            >
              {(hasBudgets ? T.envelopes : T.whereItGoes) + (envOpen ? ' ▾' : ' ▸')}
            </span>
            {budgets.length > 1 && envOpen && (
              <button className="chip active" onClick={() => setReordering((v) => !v)}>
                {reordering ? T.done : T.reorder}
              </button>
            )}
          </div>

          {envOpen && (
            <div className="stack">
              {!hasBudgets && (
                <div className="card-dashed stack" style={{ fontSize: 12, color: 'var(--muted)', fontWeight: 500, gap: 8 }} onClick={() => setPickCatOpen(true)}>
                  <div>{T.noBudgetsTip}</div>
                  {prevBudgets.length > 0 && (
                    <button
                      className="btn-outline"
                      onClick={(e) => {
                        e.stopPropagation();
                        copyPrevBudgets();
                      }}
                    >
                      {T.copyPrevBudgets}
                    </button>
                  )}
                </div>
              )}
              <div className="grid2">
                {hasBudgets
                  ? budgets.map((b, i) => {
                      const cat = catMap.get(b.categoryId);
                      const carry = carryByCat.get(b.categoryId) ?? 0;
                      const eff = b.limitCents + carry;
                      const spent = spentByCat.get(b.categoryId) ?? 0;
                      const left = eff - spent;
                      const ratio = eff > 0 ? Math.min(1, Math.max(0, spent / eff)) : 1;
                      return (
                        <div
                          key={b.categoryId}
                          className="env-card"
                          style={{ background: cat ? colorHexToCss(cat.colorHex) : 'var(--mustard)' }}
                          onClick={() => !reordering && setEditBudgetCatId(b.categoryId)}
                        >
                          <div className="row-between">
                            <div className="title">{cat ? categoryLabel(cat) : ''}</div>
                            {!reordering && ratio >= 0.85 && (
                              <span style={{ fontSize: 10, fontWeight: 800 }}>{left < 0 ? T.over : T.almost}</span>
                            )}
                          </div>
                          <div className="of">
                            {carry !== 0 ? T.ofRollover(formatMoney(b.limitCents), formatSignedMoney(carry)) : T.of(formatMoney(b.limitCents))}
                          </div>
                          {reordering ? (
                            <div className="hucha-btns" style={{ marginTop: 12 }}>
                              <button disabled={i === 0} onClick={(e) => { e.stopPropagation(); moveBudget(b.categoryId, -1); }}>←</button>
                              <button disabled={i === budgets.length - 1} onClick={(e) => { e.stopPropagation(); moveBudget(b.categoryId, 1); }}>→</button>
                            </div>
                          ) : (
                            <>
                              <div className="val">{formatMoney(left)}</div>
                              <div className="mini-bar"><div style={{ width: `${ratio * 100}%` }} /></div>
                            </>
                          )}
                        </div>
                      );
                    })
                  : Array.from(spentByCat.entries()).map(([catId, spent]) => {
                      const cat = catMap.get(catId);
                      return (
                        <div
                          key={catId}
                          className="env-card"
                          style={{ background: cat ? colorHexToCss(cat.colorHex) : 'var(--mustard)' }}
                          onClick={() => setEditBudgetCatId(catId)}
                        >
                          <div className="title">{cat ? categoryLabel(cat) : ''}</div>
                          <div className="val">{formatMoney(spent)}</div>
                        </div>
                      );
                    })}
                {!reordering && (
                  <div className="card-dashed" style={{ minHeight: 110 }} onClick={() => setPickCatOpen(true)}>
                    {T.newEnvelope}
                  </div>
                )}
              </div>
            </div>
          )}
              </div>
            );
          }
          if (id === 'forecast_shortcut') {
            return (
                <div className="card stack" style={{ gap: 6, cursor: 'pointer' }} onClick={onOpenForecast}>
                  <div className="row-between">
                    <strong style={{ fontSize: 15 }}>{T.navForecast}</strong>
                    <span style={{ fontSize: 18, fontWeight: 800, color: 'var(--purple)' }}>›</span>
                  </div>
                  <div className="row-between" style={{ fontSize: 13 }}>
                    <span style={{ color: 'var(--purple)', fontWeight: 700 }}>{T.expected}: {formatMoney(expectedTotal)}</span>
                    <span style={{ color: sum.expenseCents > expectedTotal && expectedTotal > 0 ? 'var(--salmon)' : 'var(--sage)', fontWeight: 700 }}>
                      {T.spent}: {formatMoney(sum.expenseCents)}
                    </span>
                  </div>
                  {plannedTotal > 0 && <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.plannedExtra(formatMoney(plannedTotal))}</div>}
                  {eomForecast && <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.forecastEom}: {formatMoney(eomForecast.projectedBalanceCents)}</div>}
                </div>
            );
          }
          if (id === 'breakdown') {
            const envelopesLeftToday = totalBudget - monthCashExpense;
            const cardsLeftToday = cardsBudgetTotal > 0 ? cardsBudgetTotal - monthCardExpense : sum.incomeCents - allocatedEnvelopes - monthCardExpense;
            const realBankLeft = sum.incomeCents - allocatedEnvelopes - monthCardExpense;
            return (
                    <div className="card stack" style={{ gap: 8 }}>
                      <strong style={{ fontSize: 15 }}>{T.homeBreakdownTitle}</strong>
                      <div className="row-between" style={{ fontSize: 13 }}>
                        <strong>{T.homeTotalIncome}</strong>
                        <strong style={{ color: 'var(--sage)' }}>{formatMoney(sum.incomeCents)}</strong>
                      </div>
                      <div style={{ height: 1, background: 'var(--surface-high)' }} />
                      <div className="row-between" style={{ fontSize: 12, fontWeight: 700, color: 'var(--purple)' }}>
                        <span>{T.homeAllocatedEnvelopes}</span>
                        <span>{formatMoney(totalBudget)}</span>
                      </div>
                      {budgets.map((b) => {
                        const cat = catMap.get(b.categoryId);
                        const envTotal = b.limitCents + (carryByCat.get(b.categoryId) ?? 0);
                        const envLeft = envTotal - (spentByCat.get(b.categoryId) ?? 0);
                        return (
                          <div key={b.categoryId} className="row-between" style={{ fontSize: 13 }}>
                            <span style={{ color: 'var(--muted)' }}>• {cat ? categoryLabel(cat) : '—'}</span>
                            <span>{formatMoney(envTotal)} ({T.homeRemainingToday}: {formatMoney(envLeft)})</span>
                          </div>
                        );
                      })}
                      <div className="row-between" style={{ fontSize: 13 }}>
                        <strong>{T.homeRemainingToday} ({T.cash})</strong>
                        <strong style={{ color: envelopesLeftToday >= 0 ? 'var(--sage)' : 'var(--salmon)' }}>{formatMoney(envelopesLeftToday)}</strong>
                      </div>
                      <div style={{ height: 1, background: 'var(--surface-high)' }} />
                      <div className="row-between" style={{ fontSize: 12, fontWeight: 700, color: 'var(--sage)' }}>
                        <span>{T.homeAllocatedCards}</span>
                        <span>{formatMoney(cardsBudgetTotal)}</span>
                      </div>
                      {monthCards.map((c) => {
                        const cBudget = cardBudgetMap.get(c.id) ?? 0;
                        const cSpent = cardSpentInMonthCents(c.id, monthItems);
                        const cLeft = cBudget - cSpent;
                        return (
                          <div key={c.id} className="row-between" style={{ fontSize: 13 }}>
                            <span style={{ color: 'var(--muted)' }}>• 💳 {c.name}</span>
                            <span>
                              {cBudget > 0
                                ? `${formatMoney(cBudget)} (${T.homeRemainingToday}: ${formatMoney(cLeft)})`
                                : T.homeCardSpent(formatMoney(cSpent))}
                            </span>
                          </div>
                        );
                      })}
                      <div className="row-between" style={{ fontSize: 13 }}>
                        <strong>{T.homeRemainingToday} ({T.bankCard})</strong>
                        <strong style={{ color: cardsLeftToday >= 0 ? 'var(--sage)' : 'var(--salmon)' }}>{formatMoney(cardsLeftToday)}</strong>
                      </div>
                      <div className="row-between" style={{ fontSize: 12, color: 'var(--muted)' }}>
                        <span>{T.homeRealBankLeft}</span>
                        <strong style={{ color: realBankLeft >= 0 ? 'var(--sage)' : 'var(--salmon)' }}>{formatMoney(realBankLeft)}</strong>
                      </div>
                    </div>
            );
          }
          if (id === 'forecast_table') {
            return (
              <div className="card stack" style={{ gap: 8 }}>
                    <strong style={{ fontSize: 15 }}>{T.homeForecastTableTitle}</strong>
                    {activeFixed.length > 0 && (
                      <>
                        <div className="row-between" style={{ fontSize: 12, fontWeight: 700, color: 'var(--purple)' }}>
                          <span>{T.homeForecastFixedAdded}</span>
                          <span>{formatMoney(fixedTotal)}</span>
                        </div>
                        {activeFixed.map((r) => {
                          const cat = catMap.get(r.categoryId);
                          const label = r.note.trim() || (cat ? categoryLabel(cat) : '—');
                          return (
                            <div key={r.id} className="row-between" style={{ fontSize: 13 }}>
                              <span style={{ color: 'var(--muted)' }}>🔁 {label}</span>
                              <strong>{formatMoney(r.amountCents)}</strong>
                            </div>
                          );
                        })}
                      </>
                    )}
                    {activeFixed.length > 0 && activePlanned.length > 0 && (
                      <div style={{ height: 1, background: 'var(--surface-high)' }} />
                    )}
                    {activePlanned.length > 0 && (
                      <>
                        <div className="row-between" style={{ fontSize: 12, fontWeight: 700, color: 'var(--mustard)' }}>
                          <span>{T.homeForecastPlannedAdded}</span>
                          <span>{formatMoney(plannedTotal)}</span>
                        </div>
                        {activePlanned.map((p) => {
                          const cat = catMap.get(p.categoryId);
                          const pSpent = data.transactions.filter((t) => t.plannedExpenseId === p.id).reduce((s, t) => s + t.amountCents, 0);
                          return (
                            <div key={p.id} className="row-between" style={{ fontSize: 13 }}>
                              <span style={{ color: 'var(--muted)' }}>📌 {p.title}</span>
                              <strong>{formatMoney(pSpent)} / {formatMoney(p.estimatedCents)}</strong>
                            </div>
                          );
                        })}
                      </>
                    )}
                    <div style={{ height: 1, background: 'var(--surface-high)' }} />
                    <div className="row-between" style={{ fontSize: 13 }}>
                      <strong>{T.homeForecastTotalEstimated}</strong>
                      <strong style={{ color: 'var(--salmon)' }}>{formatMoney(fixedTotal + plannedTotal)}</strong>
                    </div>
                  </div>
            );
          }
          if (id === 'monthly_summary') {
            return (
              <div className="card stack" style={{ gap: 8 }}>
                  <strong style={{ fontSize: 15 }}>{T.homeMonthlySummaryTitle(monthLabel(selYear, selMonth))}</strong>
                  <div style={{ fontSize: 12, fontWeight: 700, color: 'var(--purple)' }}>{T.homeSummaryByCategory}</div>
                  {catTotals.length === 0 ? (
                    <div style={{ fontSize: 13, color: 'var(--muted)' }}>{T.homeSummaryEmpty}</div>
                  ) : (
                    catTotals.map(([cid, cents]) => {
                      const cat = catMap.get(cid);
                      return (
                        <div key={cid} className="row-between" style={{ fontSize: 13 }}>
                          <span>{cat ? categoryLabel(cat) : '—'}</span>
                          <strong>{formatMoney(cents)}</strong>
                        </div>
                      );
                    })
                  )}
                  {monthCards.length > 0 && (
                    <>
                      <div style={{ height: 1, background: 'var(--surface-high)' }} />
                      <div style={{ fontSize: 12, fontWeight: 700, color: 'var(--sage)' }}>{T.homeSummaryByCard}</div>
                      {monthCards.map((c) => {
                        const cBudget = cardBudgetMap.get(c.id) ?? 0;
                        const cSpent = cardSpentInMonthCents(c.id, monthItems);
                        return (
                          <div key={c.id} className="row-between" style={{ fontSize: 13 }}>
                            <span>💳 {c.name}</span>
                            <strong>{formatMoney(cSpent)}{cBudget > 0 ? ` / ${formatMoney(cBudget)}` : ''}</strong>
                          </div>
                        );
                      })}
                    </>
                  )}
                </div>
            );
          }
          return null;
        };

        return (
          <div className="home-desktop-grid">
            {visibleCards.map((id, idx) => (
              <div key={id} className="stack" style={{ gap: 6 }}>
                {reorderingCards && (
                  <div className="row-between" style={{ background: 'var(--surface-high)', borderRadius: 10, padding: '4px 10px' }}>
                    <strong style={{ fontSize: 12, color: 'var(--purple)' }}>{cardTitle(id)}</strong>
                    <div className="row-gap">
                      <button className="chip" disabled={idx === 0} onClick={() => moveHomeCard(id, -1)}>↑</button>
                      <button className="chip" disabled={idx === visibleCards.length - 1} onClick={() => moveHomeCard(id, 1)}>↓</button>
                    </div>
                  </div>
                )}
                {renderCardBody(id)}
              </div>
            ))}
          </div>
        );
      })()}

      <button className="fab" onClick={() => setQuickTxOpen(true)}>+</button>

      {quickTxOpen && (
          <TxModal
          existing={null}
          categories={data.categories}
          cards={data.cards}
          budgets={data.budgets}
          transactions={data.transactions}
          cardBudgets={data.cardBudgets}
          monthlyCardTotalBudgets={data.monthlyCardTotalBudgets}
          plannedExpenses={data.plannedExpenses}
          onCreateBudget={(cId, ym, limitCents) => {
            updateData((d) => ({
              ...d,
              budgets: [...d.budgets, { categoryId: cId, yearMonth: ym, limitCents, rollover: false, sortOrder: d.budgets.filter((b) => b.yearMonth === ym).length }],
            }));
          }}
          onSave={(tx) => {
            updateData((d) => {
              const nextId = (d.transactions.reduce((m, t) => Math.max(m, t.id), 0) || 0) + 1;
              return { ...d, transactions: [...d.transactions, { ...tx, id: nextId }] };
            });
            setQuickTxOpen(false);
          }}
          onDelete={() => setQuickTxOpen(false)}
          onClose={() => setQuickTxOpen(false)}
        />
      )}

      {pickCardOpen && (() => {
        const unassigned = data.cards.filter((c) => !cardBudgetMap.has(c.id));
        const options = unassigned.length > 0 ? unassigned : data.cards;
        return (
          <Modal title={T.homePickCardTitle} onClose={() => setPickCardOpen(false)}>
            {data.cards.length === 0 ? (
              <div className="stack" style={{ gap: 10 }}>
                <div style={{ fontSize: 13, color: 'var(--muted)' }}>{T.homeNoCardsCreateInSettings}</div>
                <button className="btn-primary" onClick={() => { setPickCardOpen(false); onOpenSettings(); }}>
                  {T.homeGoToSettings}
                </button>
              </div>
            ) : (
              <div className="stack" style={{ gap: 6 }}>
                {options.map((c) => (
                  <button
                    key={c.id}
                    className="btn-outline"
                    style={{ textAlign: 'left' }}
                    onClick={() => { setPickCardOpen(false); setEditCard(c); }}
                  >
                    💳 {c.name}
                  </button>
                ))}
              </div>
            )}
            <button className="btn-outline" onClick={() => setPickCardOpen(false)}>{T.cancel}</button>
          </Modal>
        );
      })()}

      {editCard && (() => {
        const otherAssigned = monthCardBudgets.filter((cb) => cb.cardId !== editCard.id).reduce((s, cb) => s + cb.limitCents, 0);
        const maxForCard = globalCardBudgetCents > 0 ? Math.max(0, globalCardBudgetCents - otherAssigned) : null;
        return (
        <CardMonthlyBudgetModal
          card={editCard}
          currentCents={cardBudgetMap.get(editCard.id) ?? 0}
          hasExistingBudget={cardBudgetMap.has(editCard.id)}
          maxBudgetCents={maxForCard}
          onSave={(cents) => {
            updateData((d) => {
              const prevBudgets = d.cardBudgets ?? [];
              const filtered = prevBudgets.filter((cb) => !(cb.cardId === editCard.id && cb.yearMonth === monthKey));
              return {
                ...d,
                cardBudgets: [...filtered, { cardId: editCard.id, yearMonth: monthKey, limitCents: cents }],
              };
            });
            setEditCard(null);
          }}
          onDelete={() => {
            updateData((d) => ({
              ...d,
              cardBudgets: (d.cardBudgets ?? []).filter((cb) => !(cb.cardId === editCard.id && cb.yearMonth === monthKey)),
            }));
            setEditCard(null);
          }}
          onClose={() => setEditCard(null)}
        />
        );
      })()}

      {globalCardModalOpen && (
        <GlobalCardBudgetModal
          currentCents={globalCardBudgetCents}
          onSave={(cents) => {
            updateData((d) => {
              const prev = (d.monthlyCardTotalBudgets ?? []).filter((m) => m.yearMonth !== monthKey);
              return {
                ...d,
                monthlyCardTotalBudgets: cents > 0 ? [...prev, { yearMonth: monthKey, limitCents: cents }] : prev,
              };
            });
            setGlobalCardModalOpen(false);
          }}
          onClose={() => setGlobalCardModalOpen(false)}
        />
      )}

      {pickCatOpen && (
        <Modal onClose={() => setPickCatOpen(false)} title={T.category}>
          <div className="stack" style={{ gap: 6 }}>
            {data.categories.filter((c) => c.type === 'EXPENSE').map((c) => (
              <button
                key={c.id}
                className="btn-outline"
                style={{ textAlign: 'left', display: 'flex', alignItems: 'center', gap: 8 }}
                onClick={() => { setPickCatOpen(false); setEditBudgetCatId(c.id); }}
              >
                <span style={{ width: 10, height: 10, borderRadius: '50%', background: colorHexToCss(c.colorHex) }} />
                <span>{categoryLabel(c)}</span>
              </button>
            ))}
          </div>
        </Modal>
      )}

      {editBudgetCatId != null && (() => {
        const otherEnvelopes = budgets.filter((b) => b.categoryId !== editBudgetCatId).reduce((s, b) => s + b.limitCents, 0);
        const availableBank = bankBase - monthCardExpense - otherEnvelopes;
        return (
        <BudgetModal
          category={catMap.get(editBudgetCatId)}
          existing={budgets.find((b) => b.categoryId === editBudgetCatId)}
          availableBankCents={availableBank}
          onSave={(limitCents, rollover) => {
            updateData((d) => {
              const idx = d.budgets.findIndex((b) => b.categoryId === editBudgetCatId && b.yearMonth === monthKey);
              const nextOrder = idx >= 0 ? d.budgets[idx].sortOrder : budgets.length;
              const item: BudgetItem = { categoryId: editBudgetCatId, yearMonth: monthKey, limitCents, rollover, sortOrder: nextOrder };
              const nextBudgets = idx >= 0 ? d.budgets.map((b, i) => (i === idx ? item : b)) : [...d.budgets, item];
              return { ...d, budgets: nextBudgets };
            });
            setEditBudgetCatId(null);
          }}
          onDelete={() => {
            updateData((d) => ({
              ...d,
              budgets: d.budgets.filter((b) => !(b.categoryId === editBudgetCatId && b.yearMonth === monthKey)),
            }));
            setEditBudgetCatId(null);
          }}
          onClose={() => setEditBudgetCatId(null)}
        />
        );
      })()}
    </div>
  );
}

function MovesView({
  data,
  catMap,
  selYear,
  selMonth,
  preferDescTitle,
  onChangeMonth,
  updateData,
  showToast,
}: {
  data: NestData;
  catMap: Map<number, CategoryItem>;
  selYear: number;
  selMonth: number;
  preferDescTitle: boolean;
  onChangeMonth: (d: number) => void;
  updateData: (fn: (d: NestData) => NestData) => void;
  showToast: (m: string) => void;
}) {
  const [query, setQuery] = useState('');
  const [typeFilter, setTypeFilter] = useState<TransactionType | null>(null);
  const [catFilter, setCatFilter] = useState<number | null>(null);
  const [editing, setEditing] = useState<TransactionItem | 'new' | null>(null);

  const monthItems = data.transactions
    .filter((t) => {
      const ym = epochDayYearMonth(t.date);
      return ym.year === selYear && ym.month === selMonth;
    })
    .sort((a, b) => b.date - a.date || b.id - a.id);

  const q = query.trim().toLowerCase();
  const filtered = monthItems.filter((t) => {
    if (typeFilter && t.type !== typeFilter) return false;
    if (catFilter && t.categoryId !== catFilter) return false;
    if (!q) return true;
    const cName = catMap.get(t.categoryId) ? categoryLabel(catMap.get(t.categoryId)!).toLowerCase() : '';
    return t.note.toLowerCase().includes(q) || cName.includes(q);
  });

  function saveTx(item: TransactionItem) {
    updateData((d) => {
      const nextId = (d.transactions.reduce((m, t) => Math.max(m, t.id), 0) || 0) + 1;
      const saved = item.id === 0 ? { ...item, id: nextId } : item;
      const nextList =
        item.id === 0 ? [...d.transactions, saved] : d.transactions.map((t) => (t.id === item.id ? saved : t));

      if (saved.type === 'EXPENSE') {
        const todayYm = epochDayYearMonth(todayEpochDay());
        const nowYm = yearMonthKey(todayYm.year, todayYm.month);
        const txYm = epochDayYearMonth(saved.date);
        const budget = d.budgets.find((b) => b.categoryId === saved.categoryId && b.yearMonth === nowYm);
        if (budget && txYm.year === todayYm.year && txYm.month === todayYm.month) {
          const eff = budget.limitCents + budgetCarryOverCents(saved.categoryId, d.budgets, nextList, todayYm.year, todayYm.month);
          const total = nextList
            .filter((t) => t.type === 'EXPENSE' && t.categoryId === saved.categoryId && epochDayYearMonth(t.date).year === todayYm.year && epochDayYearMonth(t.date).month === todayYm.month)
            .reduce((s, t) => s + t.amountCents, 0);
          if (eff > 0 && total > eff) showToast(T.budgetOver);
          else if (eff > 0 && total * 100 >= eff * 85) showToast(T.budgetNear);
        }
      }
      return { ...d, transactions: nextList };
    });
    setEditing(null);
  }

  return (
    <div className="stack">
      <div className="row-between">
        <button className="circle-btn" onClick={() => onChangeMonth(-1)}>‹</button>
        <div style={{ fontWeight: 800, fontSize: 20 }}>{monthLabel(selYear, selMonth)} {selYear}</div>
        <button className="circle-btn" onClick={() => onChangeMonth(1)}>›</button>
      </div>

      <input className="input" placeholder={T.searchHint} value={query} onChange={(e) => setQuery(e.target.value)} />

      <div className="chip-row">
        <button className={`chip ${typeFilter === null ? 'active' : ''}`} onClick={() => setTypeFilter(null)}>{T.all}</button>
        <button className={`chip ${typeFilter === 'EXPENSE' ? 'active' : ''}`} onClick={() => setTypeFilter(typeFilter === 'EXPENSE' ? null : 'EXPENSE')}>{T.expense}</button>
        <button className={`chip ${typeFilter === 'INCOME' ? 'active' : ''}`} onClick={() => setTypeFilter(typeFilter === 'INCOME' ? null : 'INCOME')}>{T.income}</button>
        <select
          className="chip"
          value={catFilter ?? ''}
          onChange={(e) => setCatFilter(e.target.value ? Number(e.target.value) : null)}
        >
          <option value="">{T.allCategories}</option>
          {data.categories.map((c) => (
            <option key={c.id} value={c.id}>{categoryLabel(c)}</option>
          ))}
        </select>
      </div>

      {(() => {
        const estimatedRules = data.recurringRules.filter(
          (r) => r.active && (r.isEstimated || r.nextDate == null) && isMonthActive(r.activeMonthsMask, selMonth),
        );
        if (estimatedRules.length === 0) return null;
        return (
          <div className="stack" style={{ gap: 6 }}>
            <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.logEstimatedFixed}</div>
            <div className="chip-row">
              {estimatedRules.map((r) => {
                const cat = catMap.get(r.categoryId);
                const lbl = [cat ? categoryLabel(cat) : '', r.note].filter(Boolean).join(' · ');
                return (
                  <button
                    key={r.id}
                    className="chip"
                    onClick={() => setEditing({
                      id: 0,
                      amountCents: r.amountCents,
                      type: r.type,
                      categoryId: r.categoryId,
                      date: todayEpochDay(),
                      note: r.note,
                      recurringId: r.id,
                      paymentMethod: r.paymentMethod ?? 'CARD',
                      cardId: r.cardId ?? null,
                    })}
                  >
                    + {lbl} (~{formatMoney(r.amountCents)})
                  </button>
                );
              })}
            </div>
          </div>
        );
      })()}

      {filtered.length === 0 ? (
        <div style={{ color: 'var(--muted)', fontSize: 14 }}>{monthItems.length === 0 ? T.noMoves : T.noMatches}</div>
      ) : (
        <div className="stack" style={{ gap: 8 }}>
          {filtered.map((t) => {
            const cat = catMap.get(t.categoryId);
            const ym = epochDayYearMonth(t.date);
            const dom = String(new Date(t.date * 86_400_000).getUTCDate()).padStart(2, '0');
            return (
              <div key={t.id} className="card row-between" style={{ cursor: 'pointer' }} onClick={() => setEditing(t)}>
                <div className="row-gap" style={{ minWidth: 0, flex: 1 }}>
                  <div style={{ width: 42, textAlign: 'center', background: 'var(--surface-high)', borderRadius: 10, padding: '5px 0', flexShrink: 0 }}>
                    <div style={{ fontWeight: 800, fontSize: 15 }}>{dom}</div>
                    <div style={{ fontSize: 10, color: 'var(--muted)' }}>{monthLabel(ym.year, ym.month, 'short').toUpperCase()}</div>
                  </div>
                  <div style={{ minWidth: 0 }}>
                    {(() => {
                      const catName = cat ? categoryLabel(cat) : '';
                      const useDesc = preferDescTitle && t.note.trim().length > 0;
                      const primaryTitle = useDesc ? t.note : catName;
                      const secondaryText = useDesc ? catName : t.note;
                      const method = t.paymentMethod ?? 'CARD';
                      const card = data.cards.find((c) => c.id === t.cardId);
                      const badge = method === 'CASH' ? `💵 ${T.cash}` : `💳 ${card?.name ?? T.bankCard}`;
                      return (
                        <>
                          <div className="row-gap">
                            <span style={{ width: 9, height: 9, borderRadius: '50%', background: cat ? colorHexToCss(cat.colorHex) : 'var(--muted)', flexShrink: 0 }} />
                            <strong style={{ fontSize: 14, whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>{primaryTitle}</strong>
                          </div>
                          <div style={{ fontSize: 12, color: 'var(--muted)', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                            {secondaryText ? `${secondaryText} · ${badge}` : badge}
                          </div>
                        </>
                      );
                    })()}
                  </div>
                </div>
                <strong style={{ color: t.type === 'INCOME' ? 'var(--sage)' : 'var(--salmon)', flexShrink: 0 }}>
                  {formatSignedMoney(t.type === 'INCOME' ? t.amountCents : -t.amountCents)}
                </strong>
              </div>
            );
          })}
        </div>
      )}

      <button className="fab" onClick={() => setEditing('new')}>+</button>

      {editing && (
        <TxModal
          existing={editing === 'new' ? null : editing}
          categories={data.categories}
          cards={data.cards}
          budgets={data.budgets}
          transactions={data.transactions}
          cardBudgets={data.cardBudgets}
          monthlyCardTotalBudgets={data.monthlyCardTotalBudgets}
          plannedExpenses={data.plannedExpenses}
          onCreateBudget={(cId, ym, limitCents) => {
            updateData((d) => ({
              ...d,
              budgets: [...d.budgets, { categoryId: cId, yearMonth: ym, limitCents, rollover: false, sortOrder: d.budgets.filter((b) => b.yearMonth === ym).length }],
            }));
          }}
          onSave={saveTx}
          onDelete={(id) => {
            updateData((d) => ({ ...d, transactions: d.transactions.filter((t) => t.id !== id) }));
            setEditing(null);
          }}
          onClose={() => setEditing(null)}
        />
      )}
    </div>
  );
}

function FixedView({
  data,
  catMap,
  preferDescTitle,
  updateData,
}: {
  data: NestData;
  catMap: Map<number, CategoryItem>;
  preferDescTitle: boolean;
  updateData: (fn: (d: NestData) => NestData) => void;
}) {
  const [editing, setEditing] = useState<RecurringItem | 'new' | null>(null);

  return (
    <div className="stack">
      <div style={{ fontSize: 24, fontWeight: 800 }}>{T.navFixed}</div>
      {data.recurringRules.length === 0 ? (
        <div style={{ color: 'var(--muted)' }}>{T.noFixed}</div>
      ) : (
        <div className="stack" style={{ gap: 8 }}>
          {data.recurringRules.map((r) => {
            const cat = catMap.get(r.categoryId);
            return (
              <div key={r.id} className="card row-between" style={{ cursor: 'pointer' }} onClick={() => setEditing(r)}>
                <div style={{ minWidth: 0, flex: 1 }}>
                  <div className="row-gap">
                    <span style={{ width: 9, height: 9, borderRadius: '50%', background: cat ? colorHexToCss(cat.colorHex) : 'var(--muted)' }} />
                    <strong style={{ fontSize: 14 }}>
                      {(() => {
                        const catName = cat ? categoryLabel(cat) : '';
                        const parts = preferDescTitle && r.note.trim() ? [r.note, catName] : [catName, r.note];
                        return parts.filter(Boolean).join(' · ');
                      })()}
                    </strong>
                  </div>
                  <div style={{ fontSize: 12, color: 'var(--muted)' }}>
                    {frequencyLabel(r.frequency)} · {r.nextDate != null && !r.isEstimated ? T.next(formatDateShort(r.nextDate)) : T.estimatedBadge}
                  </div>
                </div>
                <div className="row-gap">
                  <strong style={{ color: r.type === 'INCOME' ? 'var(--sage)' : 'var(--salmon)' }}>
                    {formatSignedMoney(r.type === 'INCOME' ? r.amountCents : -r.amountCents)}
                  </strong>
                  <input
                    type="checkbox"
                    checked={r.active}
                    onClick={(e) => e.stopPropagation()}
                    onChange={(e) =>
                      updateData((d) => ({
                        ...d,
                        recurringRules: d.recurringRules.map((x) => (x.id === r.id ? { ...x, active: e.target.checked } : x)),
                      }))
                    }
                  />
                </div>
              </div>
            );
          })}
        </div>
      )}

      <button className="fab" onClick={() => setEditing('new')}>+</button>

      {editing && (
        <FixedModal
          existing={editing === 'new' ? null : editing}
          categories={data.categories}
          cards={data.cards}
          budgets={data.budgets}
          onSave={(rule, createEnvelope) => {
            updateData((d) => {
              const nextId = (d.recurringRules.reduce((m, r) => Math.max(m, r.id), 0) || 0) + 1;
              const saved = rule.id === 0 ? { ...rule, id: nextId } : rule;
              const rules = rule.id === 0 ? [...d.recurringRules, saved] : d.recurringRules.map((r) => (r.id === rule.id ? saved : r));
              let budgets = d.budgets;
              const tYm = epochDayYearMonth(todayEpochDay());
              const nowYm = yearMonthKey(tYm.year, tYm.month);
              if (createEnvelope && saved.type === 'EXPENSE') {
                const ex = budgets.find((b) => b.categoryId === saved.categoryId && b.yearMonth === nowYm);
                if (ex) {
                  budgets = budgets.map((b) =>
                    b.categoryId === saved.categoryId && b.yearMonth === nowYm ? { ...b, limitCents: b.limitCents + saved.amountCents } : b,
                  );
                } else {
                  const monthCount = budgets.filter((b) => b.yearMonth === nowYm).length;
                  budgets = [...budgets, { categoryId: saved.categoryId, yearMonth: nowYm, limitCents: saved.amountCents, rollover: false, sortOrder: monthCount }];
                }
              }
              return processDueRecurring({ ...d, recurringRules: rules, budgets }, todayEpochDay());
            });
            setEditing(null);
          }}
          onDelete={(id) => {
            updateData((d) => ({ ...d, recurringRules: d.recurringRules.filter((r) => r.id !== id) }));
            setEditing(null);
          }}
          onClose={() => setEditing(null)}
        />
      )}
    </div>
  );
}

function ClosingsView({ data, catMap }: { data: NestData; catMap: Map<number, CategoryItem> }) {
  const [annual, setAnnual] = useState(false);
  const todayYm = epochDayYearMonth(todayEpochDay());
  const [year, setYear] = useState(todayYm.year);

  const byYm = new Map<string, TransactionItem[]>();
  for (const t of data.transactions) {
    const ym = epochDayYearMonth(t.date);
    const k = yearMonthKey(ym.year, ym.month);
    const list = byYm.get(k) ?? [];
    list.push(t);
    byYm.set(k, list);
  }
  const allKeys = Array.from(new Set([...byYm.keys(), yearMonthKey(todayYm.year, todayYm.month)])).sort().reverse().slice(0, 12);
  const closings = allKeys.map((k) => {
    const [y, m] = k.split('-').map(Number);
    const s = summarize(byYm.get(k) ?? []);
    const mBudgets = data.budgets.filter((b) => b.yearMonth === k);
    const mBudget = mBudgets.length > 0 ? mBudgets.reduce((acc, b) => acc + b.limitCents, 0) : null;
    return { y, m, ...s, mBudget, isCurrent: y === todayYm.year && m === todayYm.month };
  });
  const closed = closings.filter((c) => !c.isCurrent);
  const win = (closed.length > 0 ? closed : closings).slice(0, 6);
  const totalSaved = win.reduce((s, c) => s + c.balanceCents, 0);

  // Annual matrix
  const yearItems = data.transactions.filter((t) => epochDayYearMonth(t.date).year === year);
  const yearSum = summarize(yearItems);
  const monthlyTotals = Array(12).fill(0) as number[];
  const byCatMonth = new Map<number, number[]>();
  for (const t of yearItems) {
    if (t.type !== 'EXPENSE') continue;
    const mIdx = epochDayYearMonth(t.date).month - 1;
    monthlyTotals[mIdx] += t.amountCents;
    const arr = byCatMonth.get(t.categoryId) ?? (Array(12).fill(0) as number[]);
    arr[mIdx] += t.amountCents;
    byCatMonth.set(t.categoryId, arr);
  }
  const annualRows = Array.from(byCatMonth.entries())
    .map(([catId, arr]) => ({ catId, arr, total: arr.reduce((a, b) => a + b, 0) }))
    .sort((a, b) => b.total - a.total);

  return (
    <div className="stack">
      <div className="row-between">
        <div style={{ fontSize: 24, fontWeight: 800 }}>{T.closingsTitle}</div>
        <div className="chip-row">
          <button className={`chip ${!annual ? 'active' : ''}`} onClick={() => setAnnual(false)}>{T.monthly}</button>
          <button className={`chip ${annual ? 'active' : ''}`} onClick={() => setAnnual(true)}>{T.annual}</button>
        </div>
      </div>

      {!annual ? (
        <>
          <div className="card" style={{ background: totalSaved >= 0 ? 'var(--sage)' : 'var(--salmon)', color: 'var(--ink)' }}>
            <div style={{ fontSize: 11, fontWeight: 800, opacity: 0.78 }}>{T.savedWindow(win.length)}</div>
            <div style={{ fontSize: 30, fontWeight: 900 }}>{formatSignedMoney(totalSaved)}</div>
            <div style={{ fontSize: 12, fontWeight: 700 }}>{T.greenRed(win.filter((w) => w.balanceCents >= 0).length, win.filter((w) => w.balanceCents < 0).length)}</div>
          </div>

          {closings.map((c) => {
            const maxV = Math.max(1, c.incomeCents, c.expenseCents);
            const delta = c.mBudget != null ? c.expenseCents - c.mBudget : null;
            return (
              <div key={`${c.y}-${c.m}`} className="card" style={c.isCurrent ? { border: '1px dashed var(--muted)' } : undefined}>
                <div className="row-between">
                  <strong>{monthLabel(c.y, c.m)} {c.y}</strong>
                  <strong style={{ color: c.balanceCents >= 0 ? 'var(--sage)' : 'var(--salmon)' }}>{formatSignedMoney(c.balanceCents)}</strong>
                </div>
                <div style={{ display: 'flex', gap: 8, alignItems: 'flex-end', height: 54, margin: '10px 0 6px' }}>
                  <div style={{ flex: 1, height: `${Math.max(36, Math.round((c.incomeCents / maxV) * 100))}%`, background: 'var(--sage)', color: 'var(--ink)', borderRadius: '8px 8px 4px 4px', display: 'flex', alignItems: 'flex-end', justifyContent: 'center', fontSize: 11, fontWeight: 800, paddingBottom: 4 }}>
                    {formatMoney(c.incomeCents)}
                  </div>
                  <div style={{ flex: 1, height: `${Math.max(36, Math.round((c.expenseCents / maxV) * 100))}%`, background: 'var(--salmon)', color: 'var(--ink)', borderRadius: '8px 8px 4px 4px', display: 'flex', alignItems: 'flex-end', justifyContent: 'center', fontSize: 11, fontWeight: 800, paddingBottom: 4 }}>
                    {formatMoney(c.expenseCents)}
                  </div>
                </div>
                <div className="row-between" style={{ fontSize: 12, color: 'var(--muted)' }}>
                  <span>{T.inVsOut}</span>
                  {c.mBudget != null && delta != null && (
                    <span>
                      {T.budgetRef(formatMoney(c.mBudget))}{' '}
                      <span style={{ background: delta < 0 ? 'var(--sage)' : delta === 0 ? 'var(--mustard)' : 'var(--salmon)', color: 'var(--ink)', borderRadius: 6, padding: '2px 6px', fontWeight: 800, fontSize: 11 }}>
                        {delta < 0 ? T.under(formatMoney(-delta)) : delta === 0 ? T.exact : T.overBudget(formatMoney(delta))}
                      </span>
                    </span>
                  )}
                </div>
              </div>
            );
          })}
        </>
      ) : (
        <>
          <div className="row-between">
            <button className="circle-btn" onClick={() => setYear((y) => y - 1)}>‹</button>
            <strong style={{ fontSize: 20 }}>{year}</strong>
            <button className="circle-btn" onClick={() => setYear((y) => y + 1)}>›</button>
          </div>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr', gap: 8 }}>
            <div className="card"><div style={{ fontSize: 11, color: 'var(--muted)' }}>{T.moneyIn}</div><strong style={{ color: 'var(--sage)', fontSize: 13 }}>{formatMoney(yearSum.incomeCents)}</strong></div>
            <div className="card"><div style={{ fontSize: 11, color: 'var(--muted)' }}>{T.moneyOut}</div><strong style={{ color: 'var(--salmon)', fontSize: 13 }}>{formatMoney(yearSum.expenseCents)}</strong></div>
            <div className="card"><div style={{ fontSize: 11, color: 'var(--muted)' }}>{T.monthBalance.split(' ')[0]}</div><strong style={{ color: yearSum.balanceCents >= 0 ? 'var(--sage)' : 'var(--salmon)', fontSize: 13 }}>{formatSignedMoney(yearSum.balanceCents)}</strong></div>
          </div>
          {annualRows.length === 0 ? (
            <div style={{ color: 'var(--muted)' }}>{T.noExpensesYear}</div>
          ) : (
            <div className="card matrix-wrap">
              <div className="matrix-left">
                <div className="matrix-cell" style={{ fontWeight: 700, color: 'var(--muted)' }}>{T.category}</div>
                {annualRows.map((r) => {
                  const cat = catMap.get(r.catId);
                  return (
                    <div key={r.catId} className="matrix-cell" style={{ gap: 6 }}>
                      <span style={{ width: 8, height: 8, borderRadius: '50%', background: cat ? colorHexToCss(cat.colorHex) : 'var(--muted)', flexShrink: 0 }} />
                      <span style={{ whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis', fontWeight: 600 }}>{cat ? categoryLabel(cat) : ''}</span>
                    </div>
                  );
                })}
                <div className="matrix-cell" style={{ fontWeight: 800, color: 'var(--purple)', borderBottom: 0 }}>{T.totalMonth}</div>
              </div>
              <div className="matrix-scroll">
                <div style={{ display: 'flex' }}>
                  <div className="matrix-cell matrix-num" style={{ fontWeight: 800, color: 'var(--purple)' }}>{T.total}</div>
                  {Array.from({ length: 12 }, (_, i) => (
                    <div key={i} className="matrix-cell matrix-num" style={{ fontWeight: 700, color: 'var(--muted)' }}>{monthLabel(year, i + 1, 'short')}</div>
                  ))}
                </div>
                {annualRows.map((r) => (
                  <div key={r.catId} style={{ display: 'flex' }}>
                    <div className="matrix-cell matrix-num" style={{ fontWeight: 700 }}>{formatMoney(r.total)}</div>
                    {r.arr.map((c, idx) => (
                      <div key={idx} className="matrix-cell matrix-num" style={{ color: c === 0 ? 'var(--muted)' : 'var(--cream)' }}>
                        {c === 0 ? '·' : formatMoney(c)}
                      </div>
                    ))}
                  </div>
                ))}
                <div style={{ display: 'flex' }}>
                  <div className="matrix-cell matrix-num" style={{ fontWeight: 800, color: 'var(--purple)', borderBottom: 0 }}>{formatMoney(yearSum.expenseCents)}</div>
                  {monthlyTotals.map((c, idx) => (
                    <div key={idx} className="matrix-cell matrix-num" style={{ fontWeight: 800, color: 'var(--purple)', borderBottom: 0 }}>
                      {c === 0 ? '·' : formatMoney(c)}
                    </div>
                  ))}
                </div>
              </div>
            </div>
          )}
        </>
      )}
    </div>
  );
}

function SavingsView({
  data,
  updateData,
}: {
  data: NestData;
  updateData: (fn: (d: NestData) => NestData) => void;
}) {
  const [editGoal, setEditGoal] = useState<SavingsGoalItem | 'new' | null>(null);
  const [adjustGoal, setAdjustGoal] = useState<{ goal: SavingsGoalItem; deposit: boolean } | null>(null);
  const totalSaved = data.savingsGoals.reduce((s, g) => s + g.savedCents, 0);
  const totalTarget = data.savingsGoals.reduce((s, g) => s + g.targetCents, 0);

  return (
    <div className="stack">
      <div style={{ fontSize: 24, fontWeight: 800 }}>{T.savingsTitle}</div>
      <div className="card row-between">
        <div>
          <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.savingsTotalSaved}</div>
          <div style={{ fontSize: 22, fontWeight: 800, color: 'var(--sage)' }}>{formatMoney(totalSaved)}</div>
        </div>
        <div style={{ textAlign: 'right' }}>
          <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.targetLabel}</div>
          <div style={{ fontSize: 18, fontWeight: 800, color: 'var(--purple)' }}>{formatMoney(totalTarget)}</div>
        </div>
      </div>
      <div className="grid2">
        {data.savingsGoals.map((g) => {
          const ratio = Math.min(1, Math.max(0, g.savedCents / Math.max(1, g.targetCents)));
          return (
            <div
              key={g.id}
              className="hucha-card"
              style={{ background: colorHexToCss(g.colorHex) }}
              onClick={() => setEditGoal(g)}
            >
              <div style={{ fontWeight: 800, fontSize: 13 }}>{g.name}</div>
              <div style={{ fontSize: 11, opacity: 0.72 }}>{T.of(formatMoney(g.targetCents))}</div>
              <div style={{ fontSize: 18, fontWeight: 800, marginTop: 4 }}>{formatMoney(g.savedCents)}</div>
              <div className="mini-bar"><div style={{ width: `${ratio * 100}%` }} /></div>
              <div className="hucha-btns">
                <button onClick={(e) => { e.stopPropagation(); setAdjustGoal({ goal: g, deposit: false }); }}>−</button>
                <button onClick={(e) => { e.stopPropagation(); setAdjustGoal({ goal: g, deposit: true }); }}>+</button>
              </div>
            </div>
          );
        })}
        <div className="card-dashed" style={{ minHeight: 116 }} onClick={() => setEditGoal('new')}>
          {T.newGoal}
        </div>
      </div>

      <button className="fab" onClick={() => setEditGoal('new')}>+</button>

      {editGoal && (
        <GoalModal
          existing={editGoal === 'new' ? null : editGoal}
          onSave={(goal) => {
            updateData((d) => {
              if (goal.id === 0) {
                const nextId = (d.savingsGoals.reduce((m, g) => Math.max(m, g.id), 0) || 0) + 1;
                return { ...d, savingsGoals: [...d.savingsGoals, { ...goal, id: nextId }] };
              }
              return { ...d, savingsGoals: d.savingsGoals.map((g) => (g.id === goal.id ? goal : g)) };
            });
            setEditGoal(null);
          }}
          onDelete={(id) => {
            updateData((d) => ({ ...d, savingsGoals: d.savingsGoals.filter((g) => g.id !== id) }));
            setEditGoal(null);
          }}
          onClose={() => setEditGoal(null)}
        />
      )}

      {adjustGoal && (
        <AdjustModal
          title={adjustGoal.deposit ? T.depositTitle(adjustGoal.goal.name) : T.withdrawTitle(adjustGoal.goal.name)}
          onConfirm={(cents) => {
            const delta = adjustGoal.deposit ? cents : -cents;
            updateData((d) => ({
              ...d,
              savingsGoals: d.savingsGoals.map((g) =>
                g.id === adjustGoal.goal.id ? { ...g, savedCents: Math.max(0, g.savedCents + delta) } : g,
              ),
            }));
            setAdjustGoal(null);
          }}
          onClose={() => setAdjustGoal(null)}
        />
      )}
    </div>
  );
}

function ForecastView({
  data,
  catMap,
  selYear,
  selMonth,
  preferDescTitle,
  onChangeMonth,
  updateData,
}: {
  data: NestData;
  catMap: Map<number, CategoryItem>;
  selYear: number;
  selMonth: number;
  preferDescTitle: boolean;
  onChangeMonth: (d: number) => void;
  updateData: (fn: (d: NestData) => NestData) => void;
}) {
  const [newPlannedOpen, setNewPlannedOpen] = useState(false);
  const [editPlanned, setEditPlanned] = useState<PlannedExpenseItem | null>(null);
  const [expandedIds, setExpandedIds] = useState<Set<number>>(new Set());

  const today = todayEpochDay();
  const monthKey = yearMonthKey(selYear, selMonth);
  const monthItems = data.transactions.filter((t) => {
    const ym = epochDayYearMonth(t.date);
    return ym.year === selYear && ym.month === selMonth;
  });
  const actualSpent = monthItems.filter((t) => t.type === 'EXPENSE').reduce((s, t) => s + t.amountCents, 0);
  const monthBudgets = data.budgets.filter((b) => b.yearMonth === monthKey);
  const totalBudget = monthBudgets.reduce((s, b) => s + b.limitCents, 0);
  const globalCardForMonth = (data.monthlyCardTotalBudgets ?? []).find((m) => m.yearMonth === monthKey)?.limitCents ?? 0;
  const monthCardBudgetTotal = globalCardForMonth > 0
    ? globalCardForMonth
    : (data.cardBudgets ?? []).filter((cb) => cb.yearMonth === monthKey).reduce((s, cb) => s + cb.limitCents, 0);

  const activePlanned = data.plannedExpenses.filter((p) => !p.dismissed);
  const prevYm = shiftYearMonth(selYear, selMonth, -1);
  const prevMonthKey = yearMonthKey(prevYm.year, prevYm.month);
  const plannedForMonth = activePlanned.filter((p) => p.yearMonth === monthKey);
  const hasPrevPlanned = activePlanned.some((p) => p.yearMonth === prevMonthKey);
  const plannedTotal = plannedForMonth.reduce((s, p) => s + p.estimatedCents, 0);
  const expectedTotal = totalBudget + monthCardBudgetTotal + plannedTotal;
  const maxRef = Math.max(1, expectedTotal, actualSpent);
  const forecast = forecast6Months(data.transactions, data.recurringRules, today);

  return (
    <div className="stack">
      <div className="row-between">
        <button className="circle-btn" onClick={() => onChangeMonth(-1)}>‹</button>
        <div style={{ textAlign: 'center' }}>
          <div style={{ fontWeight: 800, fontSize: 17 }}>{T.navForecast} · {monthLabel(selYear, selMonth)} {selYear}</div>
        </div>
        <button className="circle-btn" onClick={() => onChangeMonth(1)}>›</button>
      </div>

      <div className="card stack" style={{ gap: 10 }}>
        <strong style={{ fontSize: 15 }}>{T.expectedVsSpent}</strong>
        <div className="grid2">
          <div>
            <div style={{ fontSize: 11, color: 'var(--muted)' }}>{T.expected}</div>
            <div style={{ fontSize: 20, fontWeight: 800, color: 'var(--purple)' }}>{formatMoney(expectedTotal)}</div>
          </div>
          <div style={{ textAlign: 'right' }}>
            <div style={{ fontSize: 11, color: 'var(--muted)' }}>{T.spent}</div>
            <div style={{ fontSize: 20, fontWeight: 800, color: actualSpent > expectedTotal && expectedTotal > 0 ? 'var(--salmon)' : 'var(--sage)' }}>
              {formatMoney(actualSpent)}
            </div>
          </div>
        </div>
        <div className="mini-bar" style={{ height: 10, background: 'var(--surface-high)' }}>
          <div style={{ width: `${Math.min(100, Math.round((actualSpent / maxRef) * 100))}%`, background: actualSpent > expectedTotal && expectedTotal > 0 ? 'var(--salmon)' : 'var(--sage)' }} />
        </div>
        {(() => {
          const plannedActualTotal = plannedForMonth.reduce(
            (acc, p) => acc + data.transactions.filter((t) => t.plannedExpenseId === p.id).reduce((s, t) => s + t.amountCents, 0),
            0,
          );
          if (plannedTotal <= 0 && plannedActualTotal <= 0) return null;
          return (
            <div style={{ fontSize: 12, color: 'var(--mustard)' }}>
              {T.plannedSummaryLine(formatMoney(plannedTotal), formatMoney(plannedActualTotal), formatMoney(Math.max(0, plannedTotal - plannedActualTotal)))}
            </div>
          );
        })()}
      </div>

      <div className="row-between">
        <div>
          <div style={{ fontWeight: 800, fontSize: 15 }}>{T.plannedTitle}</div>
          <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.plannedHint}</div>
        </div>
      </div>

      {plannedForMonth.length === 0 ? (
        <div className="stack" style={{ gap: 8 }}>
          <div style={{ color: 'var(--muted)', fontSize: 14 }}>{T.plannedEmpty}</div>
          {hasPrevPlanned && (
            <button
              className="btn-outline"
              style={{ color: 'var(--purple)' }}
              onClick={() => {
                updateData((d) => {
                  const existingTitles = new Set(
                    d.plannedExpenses.filter((p) => !p.dismissed && p.yearMonth === monthKey).map((p) => p.title.trim().toLowerCase()),
                  );
                  let nextId = (d.plannedExpenses.reduce((m, p) => Math.max(m, p.id), 0) || 0) + 1;
                  const copied = d.plannedExpenses
                    .filter((p) => !p.dismissed && p.yearMonth === prevMonthKey && !existingTitles.has(p.title.trim().toLowerCase()))
                    .map((p) => ({
                      ...p,
                      id: nextId++,
                      plannedDate: null,
                      yearMonth: monthKey,
                    }));
                  return copied.length > 0 ? { ...d, plannedExpenses: [...d.plannedExpenses, ...copied] } : d;
                });
              }}
            >
              {T.forecastCopyPrev}
            </button>
          )}
        </div>
      ) : (
        <div className="stack" style={{ gap: 8 }}>
          {plannedForMonth.map((p) => {
            const cat = catMap.get(p.categoryId);
            const method = p.paymentMethod === 'CASH' ? `💵 ${T.cash}` : `💳 ${T.bankCard}`;
            const linkedTxs = data.transactions.filter((t) => t.plannedExpenseId === p.id).sort((a, b) => b.date - a.date);
            const actualSpent = linkedTxs.reduce((s, t) => s + t.amountCents, 0);
            const remaining = p.estimatedCents - actualSpent;
            const ratio = p.estimatedCents > 0 ? Math.min(1, actualSpent / p.estimatedCents) : 0;
            const barColor = actualSpent > p.estimatedCents ? 'var(--salmon)' : 'var(--purple)';
            const isExp = expandedIds.has(p.id);
            return (
              <div key={p.id} className="card stack" style={{ gap: 8, cursor: 'pointer' }} onClick={() => setEditPlanned(p)}>
                <div className="row-between">
                  <div>
                    {(() => {
                      const catName = cat ? categoryLabel(cat) : '';
                      const titleText = preferDescTitle || !catName ? p.title : catName;
                      const subFirst = preferDescTitle || !catName ? catName : p.title;
                      const subParts = [subFirst, p.plannedDate != null ? formatDateShort(p.plannedDate) : T.noDate, method].filter(Boolean);
                      return (
                        <>
                          <div style={{ fontWeight: 800, fontSize: 15 }}>{titleText}</div>
                          <div style={{ fontSize: 12, color: 'var(--muted)' }}>{subParts.join(' · ')}</div>
                        </>
                      );
                    })()}
                  </div>
                  <strong style={{ fontSize: 16, color: 'var(--mustard)' }}>{formatMoney(p.estimatedCents)}</strong>
                </div>
                <div className="mini-bar" style={{ height: 8, background: 'var(--surface-high)' }}>
                  <div style={{ width: `${ratio * 100}%`, background: barColor }} />
                </div>
                <div className="row-between" style={{ fontSize: 12 }}>
                  <div>
                    <div style={{ fontSize: 10, color: 'var(--muted)' }}>{T.estimatedShort}</div>
                    <strong style={{ color: 'var(--mustard)' }}>{formatMoney(p.estimatedCents)}</strong>
                  </div>
                  <div style={{ textAlign: 'center' }}>
                    <div style={{ fontSize: 10, color: 'var(--muted)' }}>{T.spent}</div>
                    <strong style={{ color: barColor }}>{formatMoney(actualSpent)}</strong>
                  </div>
                  <div style={{ textAlign: 'right' }}>
                    <div style={{ fontSize: 10, color: 'var(--muted)' }}>{remaining >= 0 ? T.remainingShort : T.overShort}</div>
                    <strong style={{ color: remaining >= 0 ? 'var(--sage)' : 'var(--salmon)' }}>{formatMoney(Math.abs(remaining))}</strong>
                  </div>
                </div>
                {linkedTxs.length > 0 && (
                  <>
                    <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
                      <button
                        className="chip"
                        onClick={(e) => {
                          e.stopPropagation();
                          setExpandedIds((prev) => {
                            const next = new Set(prev);
                            if (next.has(p.id)) next.delete(p.id);
                            else next.add(p.id);
                            return next;
                          });
                        }}
                      >
                        {T.linkedCount(linkedTxs.length)} {isExp ? '▾' : '▸'}
                      </button>
                    </div>
                    {isExp && (
                      <div className="stack" style={{ gap: 4 }}>
                        {linkedTxs.map((tx) => (
                          <div key={tx.id} className="row-between" style={{ fontSize: 12, color: 'var(--muted)' }}>
                            <span>{formatDateShort(tx.date)}{tx.note ? ` · ${tx.note}` : ''}</span>
                            <strong style={{ color: 'var(--cream)' }}>{formatMoney(tx.amountCents)}</strong>
                          </div>
                        ))}
                      </div>
                    )}
                  </>
                )}
              </div>
            );
          })}
        </div>
      )}

      <div className="row-between">
        <span style={{ fontWeight: 800, fontSize: 15 }}>{T.forecastTitle}</span>
        <span style={{ fontSize: 12, color: 'var(--muted)' }}>{T.forecastSub}</span>
      </div>
      <div className="card">
        <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.forecastEom}</div>
        <div style={{ fontSize: 24, fontWeight: 800, color: forecast[0].projectedBalanceCents >= 0 ? 'var(--sage)' : 'var(--salmon)', marginBottom: 10 }}>
          {formatMoney(forecast[0].projectedBalanceCents)}
        </div>
        <div style={{ display: 'flex', gap: 6 }}>
          {forecast.map((f) => {
            const maxAbs = Math.max(1, ...forecast.map((x) => Math.abs(x.projectedBalanceCents)));
            const pct = Math.max(12, Math.round((Math.abs(f.projectedBalanceCents) / maxAbs) * 100));
            return (
              <div key={`${f.year}-${f.month}`} style={{ flex: 1, textAlign: 'center' }}>
                <div style={{ height: 68, borderRadius: 10, background: 'var(--surface-high)', display: 'flex', alignItems: 'flex-end', overflow: 'hidden' }}>
                  <div style={{ width: '100%', height: `${pct}%`, background: f.projectedBalanceCents >= 0 ? 'var(--sage)' : 'var(--salmon)' }} />
                </div>
                <div style={{ fontSize: 11, color: 'var(--muted)', marginTop: 4 }}>{monthLabel(f.year, f.month, 'short')}</div>
              </div>
            );
          })}
        </div>
      </div>

      <button className="fab" onClick={() => setNewPlannedOpen(true)}>+</button>

      {(newPlannedOpen || editPlanned) && (
        <PlannedModal
          existing={editPlanned}
          monthKey={monthKey}
          categories={data.categories.filter((c) => c.type === 'EXPENSE')}
          cards={data.cards}
          onSave={(item) => {
            updateData((d) => {
              if (item.id === 0) {
                const nextId = (d.plannedExpenses.reduce((m, p) => Math.max(m, p.id), 0) || 0) + 1;
                return { ...d, plannedExpenses: [...d.plannedExpenses, { ...item, id: nextId }] };
              }
              return { ...d, plannedExpenses: d.plannedExpenses.map((p) => (p.id === item.id ? item : p)) };
            });
            setNewPlannedOpen(false);
            setEditPlanned(null);
          }}
          onDelete={(id) => {
            updateData((d) => ({ ...d, plannedExpenses: d.plannedExpenses.filter((x) => x.id !== id) }));
            setEditPlanned(null);
          }}
          onClose={() => { setNewPlannedOpen(false); setEditPlanned(null); }}
        />
      )}
    </div>
  );
}

function SettingsView({
  data,
  user,
  householdId,
  theme,
  onChangeTheme,
  preferDescTitle,
  onChangePreferDescTitle,
  updateData,
  showToast,
}: {
  data: NestData;
  user: User | null;
  householdId: string | null;
  theme: ThemeMode;
  onChangeTheme: (t: ThemeMode) => void;
  preferDescTitle: boolean;
  onChangePreferDescTitle: (v: boolean) => void;
  updateData: (fn: (d: NestData) => NestData) => void;
  showToast: (m: string) => void;
}) {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [joinCode, setJoinCode] = useState('');
  const [authErr, setAuthErr] = useState<string | null>(null);
  const [editCat, setEditCat] = useState<CategoryItem | 'new' | null>(null);
  const [editCard, setEditCard] = useState<CardAccountItem | 'new' | null>(null);
  const [templateOpen, setTemplateOpen] = useState(false);
  const [templateText, setTemplateText] = useState('');
  const [importDialog, setImportDialog] = useState<{ ok: boolean; msg: string } | null>(null);

  function download(filename: string, content: string, mime: string) {
    const blob = new Blob([content], { type: mime });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    a.click();
    URL.revokeObjectURL(url);
  }

  function handleImport(file: File | undefined) {
    if (!file) return;
    if (!window.confirm(T.importConfirm)) return;
    const reader = new FileReader();
    reader.onload = () => {
      try {
        const imported = parseBackupJson(String(reader.result));
        updateData(() => imported);
        setImportDialog({ ok: true, msg: T.importOk });
      } catch {
        setImportDialog({ ok: false, msg: T.importErr });
      }
    };
    reader.readAsText(file);
  }

  return (
    <div className="stack">
      <div style={{ fontSize: 24, fontWeight: 800 }}>{T.navSettings}</div>

      <div style={{ fontWeight: 800 }}>{T.themeTitle}</div>
      <div className="chip-row">
        <button className={`chip ${theme === 'dark' ? 'active' : ''}`} onClick={() => onChangeTheme('dark')}>{T.themeDark}</button>
        <button className={`chip ${theme === 'light' ? 'active' : ''}`} onClick={() => onChangeTheme('light')}>{T.themeLight}</button>
      </div>

      <div style={{ fontWeight: 800 }}>{T.listTitleHeader}</div>
      <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.listTitleHint}</div>
      <div className="chip-row">
        <button className={`chip ${!preferDescTitle ? 'active' : ''}`} onClick={() => onChangePreferDescTitle(false)}>{T.listTitleCategory}</button>
        <button className={`chip ${preferDescTitle ? 'active' : ''}`} onClick={() => onChangePreferDescTitle(true)}>{T.listTitleDescription}</button>
      </div>

      <div style={{ fontWeight: 800 }}>{T.cloudTitle}</div>
      {!isFirebaseConfigured ? (
        <div className="card" style={{ fontSize: 13, color: 'var(--muted)' }}>{T.cloudLocalOnly}</div>
      ) : user ? (
        <>
          <div className="card stack">
            <div style={{ fontSize: 13 }}>{T.signedInAs(user.email ?? user.uid)}</div>
            <button className="btn-outline" onClick={() => void logout()}>{T.signOut}</button>
          </div>

          <div style={{ fontWeight: 800 }}>{T.householdTitle}</div>
          {householdId ? (
            <div className="card stack">
              <div style={{ fontWeight: 800, color: 'var(--purple)', fontSize: 15 }}>{T.householdCodeLabel(householdId)}</div>
              <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.householdHint}</div>
              <button className="btn-outline" onClick={() => void leaveSharedHousehold(user.uid, householdId)}>
                {T.householdLeave}
              </button>
            </div>
          ) : (
            <div className="card stack">
              <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.householdHint}</div>
              <button
                className="btn-primary"
                onClick={() => void createSharedHousehold(user.uid, data).then((c) => showToast(T.householdJoined(c))).catch((e) => setAuthErr(String(e)))}
              >
                {T.householdCreate}
              </button>
              <div className="row-gap">
                <input
                  className="input"
                  placeholder={T.householdJoinPlaceholder}
                  value={joinCode}
                  onChange={(e) => setJoinCode(e.target.value.toUpperCase())}
                />
                <button
                  className="btn-outline"
                  style={{ width: 'auto', flexShrink: 0 }}
                  onClick={() =>
                    void joinSharedHousehold(user.uid, joinCode)
                      .then((c) => { setJoinCode(''); showToast(T.householdJoined(c)); })
                      .catch(() => showToast(T.householdNotFound))
                  }
                >
                  {T.householdJoin}
                </button>
              </div>
            </div>
          )}
        </>
      ) : (
        <div className="card stack">
          <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.cloudSignInHint}</div>
          <button className="btn-primary" onClick={() => void loginWithGoogle().catch((e) => setAuthErr(String(e)))}>
            {T.signInGoogle}
          </button>
          <input className="input" type="email" placeholder={T.email} value={email} onChange={(e) => setEmail(e.target.value)} />
          <input className="input" type="password" placeholder={T.password} value={password} onChange={(e) => setPassword(e.target.value)} />
          <div className="row-gap">
            <button className="btn-outline" onClick={() => void loginWithEmail(email, password).catch((e) => setAuthErr(String(e)))}>{T.signIn}</button>
            <button className="btn-outline" onClick={() => void registerWithEmail(email, password).catch((e) => setAuthErr(String(e)))}>{T.signUp}</button>
          </div>
          {authErr && <div style={{ fontSize: 12, color: 'var(--salmon)' }}>{authErr}</div>}
        </div>
      )}

      <div className="row-between">
        <span style={{ fontWeight: 800 }}>{T.cards}</span>
        <button className="chip active" onClick={() => setEditCard('new')}>+ {T.addCard}</button>
      </div>
      {data.cards.length === 0 ? (
        <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.cardsEmpty}</div>
      ) : (
        <div className="stack" style={{ gap: 8 }}>
          {data.cards.map((c) => (
            <div key={c.id} className="card row-between" style={{ cursor: 'pointer' }} onClick={() => setEditCard(c)}>
              <strong style={{ fontSize: 14 }}>💳 {c.name}</strong>
            </div>
          ))}
        </div>
      )}

      <div style={{ fontWeight: 800 }}>{T.backupTitle}</div>
      <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.backupHint}</div>
      <button
        className="btn-primary"
        onClick={() => download(`nest-${dateToIso(todayEpochDay())}.json`, JSON.stringify({ ...data, formatVersion: 5, exportedAt: new Date().toISOString() }, null, 2), 'application/json')}
      >
        {T.exportJson}
      </button>
      <button
        className="btn-outline"
        onClick={() => {
          const map = new Map(data.categories.map((c) => [c.id, categoryLabel(c)]));
          download(`nest-${dateToIso(todayEpochDay())}.csv`, buildCsv(data.transactions, map), 'text/csv');
        }}
      >
        {T.exportCsv}
      </button>
      <label className="btn-outline" style={{ textAlign: 'center', cursor: 'pointer' }}>
        {T.importJson}
        <input type="file" accept=".json,application/json" style={{ display: 'none' }} onChange={(e) => handleImport(e.target.files?.[0])} />
      </label>
      <button className="btn-outline" onClick={() => setTemplateOpen(true)}>
        {T.importTemplate}
      </button>

      <div className="row-between">
        <span style={{ fontWeight: 800 }}>{T.categoriesTitle}</span>
        <button className="chip active" onClick={() => setEditCat('new')}>{T.newCategory}</button>
      </div>
      <div className="stack" style={{ gap: 8 }}>
        {data.categories.map((c) => (
          <div key={c.id} className="card row-between" style={{ cursor: 'pointer' }} onClick={() => setEditCat(c)}>
            <div className="row-gap">
              <span style={{ width: 12, height: 12, borderRadius: '50%', background: colorHexToCss(c.colorHex) }} />
              <strong style={{ fontSize: 14 }}>{categoryLabel(c)}</strong>
            </div>
            <span style={{ fontSize: 12, color: 'var(--muted)' }}>{c.type === 'EXPENSE' ? T.expense : T.income}</span>
          </div>
        ))}
      </div>

      {editCat && (
        <CategoryModal
          existing={editCat === 'new' ? null : editCat}
          onSave={(cat) => {
            updateData((d) => {
              if (cat.id === 0) {
                const nextId = (d.categories.reduce((m, c) => Math.max(m, c.id), 0) || 0) + 1;
                return { ...d, categories: [...d.categories, { ...cat, id: nextId }] };
              }
              return { ...d, categories: d.categories.map((c) => (c.id === cat.id ? cat : c)) };
            });
            setEditCat(null);
          }}
          onDelete={(cat) => {
            const fallback = cat.type === 'EXPENSE' ? 11 : 13;
            updateData((d) => ({
              ...d,
              categories: d.categories.filter((c) => c.id !== cat.id),
              transactions: d.transactions.map((t) => (t.categoryId === cat.id ? { ...t, categoryId: fallback } : t)),
              recurringRules: d.recurringRules.map((r) => (r.categoryId === cat.id ? { ...r, categoryId: fallback } : r)),
              budgets: d.budgets.filter((b) => b.categoryId !== cat.id),
            }));
            setEditCat(null);
          }}
          onClose={() => setEditCat(null)}
        />
      )}

      {editCard && (
        <CardModal
          existing={editCard === 'new' ? null : editCard}
          showBudgetField={false}
          onSave={(card) => {
            updateData((d) => {
              if (card.id === 0) {
                const nextId = (d.cards.reduce((m, c) => Math.max(m, c.id), 0) || 0) + 1;
                return { ...d, cards: [...d.cards, { ...card, id: nextId }] };
              }
              return { ...d, cards: d.cards.map((c) => (c.id === card.id ? card : c)) };
            });
            setEditCard(null);
          }}
          onDelete={(id) => {
            updateData((d) => ({
              ...d,
              cards: d.cards.filter((c) => c.id !== id),
              cardBudgets: (d.cardBudgets ?? []).filter((cb) => cb.cardId !== id),
            }));
            setEditCard(null);
          }}
          onClose={() => setEditCard(null)}
        />
      )}

      {templateOpen && (
        <Modal title={T.importTemplate} onClose={() => setTemplateOpen(false)}>
          <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.templateHint}</div>
          <label className="btn-outline" style={{ textAlign: 'center', cursor: 'pointer' }}>
            {T.importJson.replace('.json', '.csv / .tsv')}
            <input
              type="file"
              accept=".csv,.tsv,.txt,text/csv,text/tab-separated-values"
              style={{ display: 'none' }}
              onChange={(e) => {
                const f = e.target.files?.[0];
                if (!f) return;
                const r = new FileReader();
                r.onload = () => setTemplateText(String(r.result ?? ''));
                r.readAsText(f);
              }}
            />
          </label>
          <textarea
            className="input"
            rows={6}
            placeholder={T.templatePaste}
            value={templateText}
            onChange={(e) => setTemplateText(e.target.value)}
          />
          <button
            className="btn-primary"
            onClick={() => {
              const parsed = parseTemplateFull(templateText);
              const isEmpty =
                parsed.transactions.length === 0 &&
                parsed.budgets.length === 0 &&
                parsed.plannedExpenses.length === 0 &&
                parsed.savingsGoals.length === 0;
              if (isEmpty) {
                setTemplateOpen(false);
                setImportDialog({ ok: false, msg: T.importResultErrBody });
                return;
              }
              updateData((d) => {
                const cats = [...d.categories];
                const lookup = new Map<string, number>();
                for (const c of cats) {
                  lookup.set(categoryLabel(c).toLowerCase(), c.id);
                  if (c.builtInKey) lookup.set(c.builtInKey.toLowerCase(), c.id);
                }
                let nextCatId = (cats.reduce((m, c) => Math.max(m, c.id), 0) || 0) + 1;
                let colorIdx = 0;
                const resolveOrCreateCat = (name: string, type: 'EXPENSE' | 'INCOME'): number => {
                  const k = name.trim().toLowerCase();
                  if (!k) return type === 'INCOME' ? 13 : 11;
                  const exact = lookup.get(k);
                  if (exact != null) return exact;
                  for (const [lk, lid] of lookup.entries()) {
                    if (lk.includes(k) || k.includes(lk)) return lid;
                  }
                  const created: CategoryItem = {
                    id: nextCatId++,
                    type,
                    colorHex: CATEGORY_PALETTE[colorIdx++ % CATEGORY_PALETTE.length],
                    builtInKey: null,
                    customName: name.trim(),
                  };
                  cats.push(created);
                  lookup.set(k, created.id);
                  return created.id;
                };

                let nextTxId = (d.transactions.reduce((m, t) => Math.max(m, t.id), 0) || 0) + 1;
                const addedTx: TransactionItem[] = parsed.transactions.map((t) => ({
                  id: nextTxId++,
                  amountCents: t.amountCents,
                  type: t.type,
                  categoryId: resolveOrCreateCat(t.categoryName, t.type),
                  date: t.date,
                  note: t.note,
                  paymentMethod: t.paymentMethod,
                }));

                const nextBudgets = [...d.budgets];
                for (const b of parsed.budgets) {
                  const cid = resolveOrCreateCat(b.categoryName, 'EXPENSE');
                  const idx = nextBudgets.findIndex((x) => x.categoryId === cid && x.yearMonth === b.yearMonth);
                  const item: BudgetItem = { categoryId: cid, yearMonth: b.yearMonth, limitCents: b.limitCents, rollover: false, sortOrder: idx >= 0 ? nextBudgets[idx].sortOrder : nextBudgets.length };
                  if (idx >= 0) nextBudgets[idx] = item;
                  else nextBudgets.push(item);
                }

                let nextPlannedId = (d.plannedExpenses.reduce((m, p) => Math.max(m, p.id), 0) || 0) + 1;
                const defaultYm = (() => { const ym = epochDayYearMonth(todayEpochDay()); return yearMonthKey(ym.year, ym.month); })();
                const addedPlanned: PlannedExpenseItem[] = parsed.plannedExpenses.map((p) => ({
                  id: nextPlannedId++,
                  title: p.title,
                  estimatedCents: p.estimatedCents,
                  categoryId: resolveOrCreateCat(p.categoryName, 'EXPENSE'),
                  plannedDate: p.plannedDate,
                  paymentMethod: 'CARD',
                  cardId: null,
                  note: '',
                  dismissed: false,
                  yearMonth: p.plannedDate != null ? (() => { const ym = epochDayYearMonth(p.plannedDate); return yearMonthKey(ym.year, ym.month); })() : defaultYm,
                }));

                let nextGoalId = (d.savingsGoals.reduce((m, g) => Math.max(m, g.id), 0) || 0) + 1;
                const addedGoals: SavingsGoalItem[] = parsed.savingsGoals.map((g, idx) => ({
                  id: nextGoalId++,
                  name: g.name,
                  savedCents: g.savedCents,
                  targetCents: g.targetCents,
                  colorHex: CATEGORY_PALETTE[idx % CATEGORY_PALETTE.length],
                }));

                return {
                  ...d,
                  categories: cats,
                  transactions: [...d.transactions, ...addedTx],
                  budgets: nextBudgets,
                  plannedExpenses: [...d.plannedExpenses, ...addedPlanned],
                  savingsGoals: [...d.savingsGoals, ...addedGoals],
                };
              });
              setTemplateText('');
              setTemplateOpen(false);
              setImportDialog({
                ok: true,
                msg: T.importResultOkBody(
                  parsed.transactions.length,
                  parsed.budgets.length,
                  parsed.plannedExpenses.length,
                  parsed.savingsGoals.length,
                ),
              });
            }}
          >
            {T.save}
          </button>
          <button className="btn-outline" onClick={() => setTemplateOpen(false)}>{T.cancel}</button>
        </Modal>
      )}

      {importDialog && (
        <Modal title={importDialog.ok ? T.importResultOkTitle : T.importResultErrTitle} onClose={() => setImportDialog(null)}>
          <div style={{ fontSize: 14 }}>{importDialog.msg}</div>
          <button className="btn-primary" onClick={() => setImportDialog(null)}>{T.ok}</button>
        </Modal>
      )}
    </div>
  );
}

function Modal({ title, onClose, children }: { title: string; onClose: () => void; children: React.ReactNode }) {
  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-card stack" onClick={(e) => e.stopPropagation()}>
        <div style={{ fontWeight: 800, fontSize: 18 }}>{title}</div>
        {children}
      </div>
    </div>
  );
}

function TxModal({
  existing,
  categories,
  cards,
  budgets,
  transactions,
  cardBudgets,
  monthlyCardTotalBudgets,
  plannedExpenses,
  onCreateBudget,
  onSave,
  onDelete,
  onClose,
}: {
  existing: TransactionItem | null;
  categories: CategoryItem[];
  cards: CardAccountItem[];
  budgets?: BudgetItem[];
  transactions?: TransactionItem[];
  cardBudgets?: CardBudgetItem[];
  monthlyCardTotalBudgets?: MonthlyCardTotalBudgetItem[];
  plannedExpenses?: PlannedExpenseItem[];
  onCreateBudget?: (catId: number, ym: string, limitCents: number) => void;
  onSave: (item: TransactionItem) => void;
  onDelete: (id: number) => void;
  onClose: () => void;
}) {
  const [cur, setCur] = useState(existing);
  const [type, setType] = useState<TransactionType>(existing?.type ?? 'EXPENSE');
  const [amount, setAmount] = useState(existing ? toInputText(existing.amountCents) : '');
  const [catId, setCatId] = useState(existing?.categoryId ?? categories.find((c) => c.type === type)?.id ?? 1);
  const [date, setDate] = useState(existing ? dateToIso(existing.date) : dateToIso(todayEpochDay()));
  const [note, setNote] = useState(existing?.note ?? '');
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>(existing?.paymentMethod ?? 'CARD');
  const [cardId, setCardId] = useState<number | null>(existing?.cardId ?? cards[0]?.id ?? null);
  const [plannedExpenseId, setPlannedExpenseId] = useState<number | null>(existing?.plannedExpenseId ?? null);
  const [missingEnvPrompt, setMissingEnvPrompt] = useState(false);
  const [envLimit, setEnvLimit] = useState('');
  const [overdraftPrompt, setOverdraftPrompt] = useState<{ avail: number; res: number; item: TransactionItem } | null>(null);

  const matching = categories.filter((c) => c.type === type);

  return (
    <Modal title={cur ? T.editMove : T.newMove} onClose={onClose}>
      <div className="chip-row">
        {(['EXPENSE', 'INCOME'] as TransactionType[]).map((t) => (
          <button
            key={t}
            className={`chip ${type === t ? 'active' : ''}`}
            onClick={() => {
              setType(t);
              const first = categories.find((c) => c.type === t);
              if (first) setCatId(first.id);
            }}
          >
            {t === 'EXPENSE' ? T.expense : T.income}
          </button>
        ))}
      </div>
      <input className="input" inputMode="decimal" placeholder={T.amount} value={amount} onChange={(e) => setAmount(filterNumericInput(e.target.value))} />
      <select className="input" value={catId} onChange={(e) => setCatId(Number(e.target.value))}>
        {matching.map((c) => <option key={c.id} value={c.id}>{categoryLabel(c)}</option>)}
      </select>
      <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.paymentMethod}</div>
      <div className="chip-row">
        <button className={`chip ${paymentMethod === 'CARD' ? 'active' : ''}`} onClick={() => setPaymentMethod('CARD')}>💳 {T.bankCard}</button>
        <button className={`chip ${paymentMethod === 'CASH' ? 'active' : ''}`} onClick={() => setPaymentMethod('CASH')}>💵 {T.cash}</button>
      </div>
      {paymentMethod === 'CARD' && cards.length > 0 && (
        <select className="input" value={cardId ?? ''} onChange={(e) => setCardId(e.target.value ? Number(e.target.value) : null)}>
          {cards.map((c) => <option key={c.id} value={c.id}>💳 {c.name}</option>)}
        </select>
      )}
      <input className="input" placeholder={T.note} value={note} onChange={(e) => setNote(e.target.value)} />
      {type === 'EXPENSE' && (plannedExpenses ?? []).filter((p) => !p.dismissed && p.yearMonth === date.slice(0, 7)).length > 0 && (
        <div className="stack" style={{ gap: 6 }}>
          <label className="row-between" style={{ fontSize: 13 }}>
            <div>
              <div style={{ fontWeight: 700 }}>{T.txIsPlanned}</div>
              <div style={{ fontSize: 11, color: 'var(--muted)' }}>{T.txIsPlannedHint}</div>
            </div>
            <input
              type="checkbox"
              checked={plannedExpenseId != null}
              onChange={(e) => {
                const activeList = (plannedExpenses ?? []).filter((p) => !p.dismissed && p.yearMonth === date.slice(0, 7));
                if (e.target.checked && activeList.length > 0) {
                  setPlannedExpenseId(activeList[0].id);
                  if (!cur) setCatId(activeList[0].categoryId);
                } else {
                  setPlannedExpenseId(null);
                }
              }}
            />
          </label>
          {plannedExpenseId != null && (
            <select
              className="input"
              value={plannedExpenseId}
              onChange={(e) => {
                const id = Number(e.target.value);
                setPlannedExpenseId(id);
                const picked = (plannedExpenses ?? []).find((p) => p.id === id);
                if (picked && !cur) setCatId(picked.categoryId);
              }}
            >
              {(plannedExpenses ?? []).filter((p) => !p.dismissed && p.yearMonth === date.slice(0, 7)).map((p) => (
                <option key={p.id} value={p.id}>{p.title} ({formatMoney(p.estimatedCents)})</option>
              ))}
            </select>
          )}
        </div>
      )}
      <input className="input" type="date" value={date} onChange={(e) => setDate(e.target.value)} />
      <button
        className="btn-primary"
        onClick={() => {
          const cents = parseToCents(amount);
          if (!cents) return;
          const day = isoToEpochDay(date);
          const dYm = epochDayYearMonth(day);
          const ymKey = yearMonthKey(dYm.year, dYm.month);
          const hasEnv = (budgets ?? []).some((b) => b.categoryId === catId && b.yearMonth === ymKey);
          if (type === 'EXPENSE' && paymentMethod === 'CASH' && !hasEnv) {
            setEnvLimit(amount);
            setMissingEnvPrompt(true);
            return;
          }
          const txItem: TransactionItem = {
            id: cur?.id ?? 0,
            amountCents: cents,
            type,
            categoryId: catId,
            date: day,
            note: note.trim(),
            recurringId: cur?.recurringId ?? null,
            paymentMethod,
            cardId: paymentMethod === 'CARD' ? cardId : null,
            plannedExpenseId: type === 'EXPENSE' ? plannedExpenseId : null,
          };
          if (type === 'EXPENSE') {
            const monthTxs = (transactions ?? []).filter((t) => {
              const ym = epochDayYearMonth(t.date);
              return ym.year === dYm.year && ym.month === dYm.month && t.id !== cur?.id;
            });
            let available = 0;
            if (paymentMethod === 'CASH') {
              const envLimitCents = (budgets ?? []).find((b) => b.categoryId === catId && b.yearMonth === ymKey)?.limitCents ?? 0;
              const spentInEnv = monthTxs
                .filter((t) => t.type === 'EXPENSE' && t.paymentMethod === 'CASH' && t.categoryId === catId)
                .reduce((s, t) => s + t.amountCents, 0);
              available = envLimitCents - spentInEnv;
            } else {
              const specCardBudget = cardId != null
                ? ((cardBudgets ?? []).find((cb) => cb.cardId === cardId && cb.yearMonth === ymKey)?.limitCents ?? 0)
                : 0;
              const globCardBudget = (monthlyCardTotalBudgets ?? []).find((m) => m.yearMonth === ymKey)?.limitCents ?? 0;
              const mCardIncome = monthTxs.filter((t) => t.type === 'INCOME' && (t.paymentMethod ?? 'CARD') === 'CARD').reduce((s, t) => s + t.amountCents, 0);
              const mCardSpent = monthTxs.filter((t) => t.type === 'EXPENSE' && (t.paymentMethod ?? 'CARD') === 'CARD').reduce((s, t) => s + t.amountCents, 0);
              const envSum = (budgets ?? []).filter((b) => b.yearMonth === ymKey).reduce((s, b) => s + b.limitCents, 0);
              if (specCardBudget > 0 && cardId != null) {
                const cSpent = monthTxs.filter((t) => t.type === 'EXPENSE' && (t.paymentMethod ?? 'CARD') === 'CARD' && t.cardId === cardId).reduce((s, t) => s + t.amountCents, 0);
                available = specCardBudget - cSpent;
              } else if (globCardBudget > 0) {
                available = globCardBudget - mCardSpent;
              } else {
                available = mCardIncome - mCardSpent - envSum;
              }
            }
            if (cents > available) {
              setOverdraftPrompt({ avail: available, res: available - cents, item: txItem });
              return;
            }
          }
          onSave(txItem);
        }}
      >
        {T.save}
      </button>
      {overdraftPrompt && (
        <div className="card stack" style={{ border: '1px solid var(--salmon)', gap: 8 }}>
          <strong style={{ fontSize: 13, color: 'var(--salmon)' }}>{T.insufficientBalanceTitle}</strong>
          <div style={{ fontSize: 12, color: 'var(--muted)' }}>
            {T.insufficientBalanceBody(formatMoney(overdraftPrompt.avail), formatMoney(overdraftPrompt.res))}
          </div>
          <div className="row-gap">
            <button
              className="btn-primary"
              style={{ flex: 1, background: 'var(--salmon)', color: 'var(--ink)' }}
              onClick={() => { const it = overdraftPrompt.item; setOverdraftPrompt(null); onSave(it); }}
            >
              {T.continueAnyway}
            </button>
            <button className="btn-outline" style={{ flex: 1 }} onClick={() => setOverdraftPrompt(null)}>{T.cancel}</button>
          </div>
        </div>
      )}
      {missingEnvPrompt && (
        <div className="card stack" style={{ border: '1px solid var(--salmon)', gap: 8 }}>
          <strong style={{ fontSize: 13, color: 'var(--salmon)' }}>{T.cashNoEnvelopeTitle}</strong>
          <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.cashNoEnvelopeBody}</div>
          <input className="input" inputMode="decimal" placeholder={T.limitLabel} value={envLimit} onChange={(e) => setEnvLimit(filterNumericInput(e.target.value))} />
          <div className="row-gap">
            <button
              className="btn-primary"
              style={{ flex: 1 }}
              onClick={() => {
                const cents = parseToCents(amount);
                const limit = parseToCents(envLimit);
                if (!cents || !limit) return;
                const day = isoToEpochDay(date);
                const dYm = epochDayYearMonth(day);
                const ymKey = yearMonthKey(dYm.year, dYm.month);
                onCreateBudget?.(catId, ymKey, limit);
                setMissingEnvPrompt(false);
                onSave({
                  id: cur?.id ?? 0,
                  amountCents: cents,
                  type,
                  categoryId: catId,
                  date: day,
                  note: note.trim(),
                  recurringId: cur?.recurringId ?? null,
                  paymentMethod: 'CASH',
                  cardId: null,
                  plannedExpenseId: type === 'EXPENSE' ? plannedExpenseId : null,
                });
              }}
            >
              {T.cashCreateEnvelopeAndSave}
            </button>
            <button
              className="btn-outline"
              style={{ flex: 1 }}
              onClick={() => {
                setPaymentMethod('CARD');
                setMissingEnvPrompt(false);
              }}
            >
              {T.cashSwitchToCard}
            </button>
          </div>
        </div>
      )}
      {cur && (
        <>
          <button className="btn-outline" onClick={() => { setCur(null); setDate(dateToIso(todayEpochDay())); }}>{T.duplicate}</button>
          <button className="btn-outline" style={{ color: 'var(--salmon)' }} onClick={() => onDelete(cur.id)}>{T.delete}</button>
        </>
      )}
      <button className="btn-outline" onClick={onClose}>{T.cancel}</button>
    </Modal>
  );
}

function FixedModal({
  existing,
  categories,
  cards,
  budgets,
  onSave,
  onDelete,
  onClose,
}: {
  existing: RecurringItem | null;
  categories: CategoryItem[];
  cards: CardAccountItem[];
  budgets: BudgetItem[];
  onSave: (item: RecurringItem, createEnvelope: boolean) => void;
  onDelete: (id: number) => void;
  onClose: () => void;
}) {
  const [type, setType] = useState<TransactionType>(existing?.type ?? 'EXPENSE');
  const [amount, setAmount] = useState(existing ? toInputText(existing.amountCents) : '');
  const [catId, setCatId] = useState(existing?.categoryId ?? categories.find((c) => c.type === type)?.id ?? 1);
  const [note, setNote] = useState(existing?.note ?? '');
  const [freq, setFreq] = useState<Frequency>(existing?.frequency ?? 'MONTHLY');
  const [hasDate, setHasDate] = useState(existing ? existing.nextDate != null : true);
  const [isEstimated, setIsEstimated] = useState(existing?.isEstimated ?? false);
  const [nextDate, setNextDate] = useState(existing?.nextDate != null ? dateToIso(existing.nextDate) : dateToIso(todayEpochDay()));
  const [mask, setMask] = useState(existing?.activeMonthsMask ?? ALL_MONTHS_MASK);
  const [createEnv, setCreateEnv] = useState(!existing && freq === 'MONTHLY');
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>(existing?.paymentMethod ?? 'CARD');
  const [cardId, setCardId] = useState<number | null>(existing?.cardId ?? cards[0]?.id ?? null);

  const matching = categories.filter((c) => c.type === type);
  const tYm = epochDayYearMonth(todayEpochDay());
  const nowYm = yearMonthKey(tYm.year, tYm.month);
  const hasBudget = budgets.some((b) => b.categoryId === catId && b.yearMonth === nowYm);

  return (
    <Modal title={existing ? T.editFixed : T.newFixed} onClose={onClose}>
      <div className="chip-row">
        {(['EXPENSE', 'INCOME'] as TransactionType[]).map((t) => (
          <button
            key={t}
            className={`chip ${type === t ? 'active' : ''}`}
            onClick={() => {
              setType(t);
              const first = categories.find((c) => c.type === t);
              if (first) setCatId(first.id);
            }}
          >
            {t === 'EXPENSE' ? T.expense : T.income}
          </button>
        ))}
      </div>
      <input className="input" inputMode="decimal" placeholder={T.amount} value={amount} onChange={(e) => setAmount(filterNumericInput(e.target.value))} />
      <select className="input" value={catId} onChange={(e) => setCatId(Number(e.target.value))}>
        {matching.map((c) => <option key={c.id} value={c.id}>{categoryLabel(c)}</option>)}
      </select>
      <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.paymentMethod}</div>
      <div className="chip-row">
        <button className={`chip ${paymentMethod === 'CARD' ? 'active' : ''}`} onClick={() => setPaymentMethod('CARD')}>💳 {T.bankCard}</button>
        <button className={`chip ${paymentMethod === 'CASH' ? 'active' : ''}`} onClick={() => setPaymentMethod('CASH')}>💵 {T.cash}</button>
      </div>
      {paymentMethod === 'CARD' && cards.length > 0 && (
        <select className="input" value={cardId ?? ''} onChange={(e) => setCardId(e.target.value ? Number(e.target.value) : null)}>
          {cards.map((c) => <option key={c.id} value={c.id}>💳 {c.name}</option>)}
        </select>
      )}
      <input className="input" placeholder={T.note} value={note} onChange={(e) => setNote(e.target.value)} />
      {hasDate && <input className="input" type="date" value={nextDate} onChange={(e) => setNextDate(e.target.value)} />}
      <button
        className="btn-outline"
        onClick={() => {
          const next = !hasDate;
          setHasDate(next);
          if (!next) setIsEstimated(true);
        }}
      >
        {hasDate ? T.removeDate : T.addDate}
      </button>
      <label className="row-between" style={{ fontSize: 13 }}>
        <div>
          <div style={{ fontWeight: 700 }}>{T.estimatedLabel}</div>
          <div style={{ fontSize: 11, color: 'var(--muted)' }}>{T.estimatedHint}</div>
        </div>
        <input type="checkbox" checked={isEstimated} onChange={(e) => setIsEstimated(e.target.checked)} />
      </label>
      <select className="input" value={freq} onChange={(e) => setFreq(e.target.value as Frequency)}>
        {(['WEEKLY', 'MONTHLY', 'BIMONTHLY', 'QUARTERLY', 'YEARLY'] as Frequency[]).map((f) => (
          <option key={f} value={f}>{frequencyLabel(f)}</option>
        ))}
      </select>
      <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.activeMonths}</div>
      <div className="chip-row">
        {Array.from({ length: 12 }, (_, i) => i + 1).map((m) => {
          const active = (mask & (1 << (m - 1))) !== 0;
          return (
            <button
              key={m}
              className={`chip ${active ? 'active' : ''}`}
              onClick={() => {
                const next = mask ^ (1 << (m - 1));
                if (next !== 0) setMask(next);
              }}
            >
              {monthLabel(2026, m, 'short')}
            </button>
          );
        })}
      </div>
      {type === 'EXPENSE' && paymentMethod === 'CASH' && (
        <label className="row-between" style={{ fontSize: 13 }}>
          <span>{hasBudget ? T.addEnvelope : T.createEnvelope}</span>
          <input type="checkbox" checked={createEnv} onChange={(e) => setCreateEnv(e.target.checked)} />
        </label>
      )}
      <button
        className="btn-primary"
        onClick={() => {
          const cents = parseToCents(amount);
          if (!cents) return;
          onSave(
            {
              id: existing?.id ?? 0,
              amountCents: cents,
              type,
              categoryId: catId,
              note: note.trim(),
              frequency: freq,
              nextDate: hasDate ? isoToEpochDay(nextDate) : null,
              endDate: existing?.endDate ?? null,
              active: existing?.active ?? true,
              activeMonthsMask: mask,
              paymentMethod,
              cardId: paymentMethod === 'CARD' ? cardId : null,
              isEstimated: isEstimated || !hasDate,
            },
            createEnv,
          );
        }}
      >
        {T.save}
      </button>
      {existing && <button className="btn-outline" style={{ color: 'var(--salmon)' }} onClick={() => onDelete(existing.id)}>{T.delete}</button>}
      <button className="btn-outline" onClick={onClose}>{T.cancel}</button>
    </Modal>
  );
}

function BudgetModal({
  category,
  existing,
  availableBankCents,
  onSave,
  onDelete,
  onClose,
}: {
  category?: CategoryItem;
  existing?: BudgetItem;
  availableBankCents: number;
  onSave: (limitCents: number, rollover: boolean) => void;
  onDelete: () => void;
  onClose: () => void;
}) {
  const [amount, setAmount] = useState(existing ? toInputText(existing.limitCents) : '');
  const [rollover, setRollover] = useState(existing?.rollover ?? false);
  const [overdraftCents, setOverdraftCents] = useState<number | null>(null);

  return (
    <Modal title={category ? categoryLabel(category) : T.category} onClose={onClose}>
      <input className="input" inputMode="decimal" placeholder={T.limitLabel} value={amount} onChange={(e) => { setAmount(filterNumericInput(e.target.value)); setOverdraftCents(null); }} />
      <label className="row-between" style={{ fontSize: 13 }}>
        <div>
          <div style={{ fontWeight: 700 }}>{T.rolloverLabel}</div>
          <div style={{ fontSize: 11, color: 'var(--muted)' }}>{T.rolloverHint}</div>
        </div>
        <input type="checkbox" checked={rollover} onChange={(e) => setRollover(e.target.checked)} />
      </label>
      <button
        className="btn-primary"
        onClick={() => {
          const cents = parseToCents(amount);
          if (!cents) return;
          if (cents > availableBankCents) {
            setOverdraftCents(cents);
            return;
          }
          onSave(cents, rollover);
        }}
      >
        {T.save}
      </button>
      {overdraftCents != null && (
        <div className="card stack" style={{ border: '1px solid var(--salmon)', gap: 8 }}>
          <strong style={{ fontSize: 13, color: 'var(--salmon)' }}>{T.insufficientBalanceTitle}</strong>
          <div style={{ fontSize: 12, color: 'var(--muted)' }}>
            {T.insufficientBalanceBody(formatMoney(availableBankCents), formatMoney(availableBankCents - overdraftCents))}
          </div>
          <div className="row-gap">
            <button
              className="btn-primary"
              style={{ flex: 1, background: 'var(--salmon)', color: 'var(--ink)' }}
              onClick={() => { const c = overdraftCents; setOverdraftCents(null); onSave(c, rollover); }}
            >
              {T.continueAnyway}
            </button>
            <button className="btn-outline" style={{ flex: 1 }} onClick={() => setOverdraftCents(null)}>{T.cancel}</button>
          </div>
        </div>
      )}
      {existing && <button className="btn-outline" style={{ color: 'var(--salmon)' }} onClick={onDelete}>{T.delete}</button>}
      <button className="btn-outline" onClick={onClose}>{T.cancel}</button>
    </Modal>
  );
}

function CardMonthlyBudgetModal({
  card,
  currentCents,
  hasExistingBudget,
  maxBudgetCents,
  onSave,
  onDelete,
  onClose,
}: {
  card: CardAccountItem;
  currentCents: number;
  hasExistingBudget: boolean;
  maxBudgetCents: number | null;
  onSave: (cents: number) => void;
  onDelete: () => void;
  onClose: () => void;
}) {
  const [amount, setAmount] = useState(currentCents > 0 ? toInputText(currentCents) : '');
  const [budgetError, setBudgetError] = useState(false);

  return (
    <Modal title={`💳 ${card.name}`} onClose={onClose}>
      <input
        className="input"
        inputMode="decimal"
        placeholder={T.cardMonthlyBudget}
        value={amount}
        onChange={(e) => { setAmount(filterNumericInput(e.target.value)); setBudgetError(false); }}
      />
      {maxBudgetCents != null && (
        <div style={{ fontSize: 11, color: budgetError ? 'var(--salmon)' : 'var(--muted)' }}>
          {budgetError ? T.cardExceedsGlobal(formatMoney(maxBudgetCents)) : T.cardGlobalAvailable(formatMoney(maxBudgetCents))}
        </div>
      )}
      <button
        className="btn-primary"
        onClick={() => {
          const clean = amount.trim().replace(',', '.');
          const n = clean ? Number(clean) : 0;
          const cents = Number.isFinite(n) && n > 0 ? Math.round(n * 100) : 0;
          if (maxBudgetCents != null && cents > maxBudgetCents) {
            setBudgetError(true);
            return;
          }
          onSave(cents);
        }}
      >
        {T.save}
      </button>
      {hasExistingBudget && (
        <button className="btn-outline" style={{ color: 'var(--salmon)' }} onClick={onDelete}>{T.delete}</button>
      )}
      <button className="btn-outline" onClick={onClose}>{T.cancel}</button>
    </Modal>
  );
}

function GlobalCardBudgetModal({
  currentCents,
  onSave,
  onClose,
}: {
  currentCents: number;
  onSave: (cents: number) => void;
  onClose: () => void;
}) {
  const [amount, setAmount] = useState(currentCents > 0 ? toInputText(currentCents) : '');
  return (
    <Modal title={T.cardGlobalBudgetTitle} onClose={onClose}>
      <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.cardGlobalBudgetHint}</div>
      <input
        className="input"
        inputMode="decimal"
        placeholder={T.cardMonthlyBudget}
        value={amount}
        onChange={(e) => setAmount(filterNumericInput(e.target.value))}
      />
      <button
        className="btn-primary"
        onClick={() => {
          const clean = amount.trim().replace(',', '.');
          const n = clean ? Number(clean) : 0;
          onSave(Number.isFinite(n) && n > 0 ? Math.round(n * 100) : 0);
        }}
      >
        {T.save}
      </button>
      {currentCents > 0 && (
        <button className="btn-outline" style={{ color: 'var(--salmon)' }} onClick={() => onSave(0)}>{T.delete}</button>
      )}
      <button className="btn-outline" onClick={onClose}>{T.cancel}</button>
    </Modal>
  );
}

function CardModal({
  existing,
  showBudgetField = true,
  maxBudgetCents = null,
  onSave,
  onDelete,
  onClose,
}: {
  existing: CardAccountItem | null;
  showBudgetField?: boolean;
  maxBudgetCents?: number | null;
  onSave: (card: CardAccountItem) => void;
  onDelete: (id: number) => void;
  onClose: () => void;
}) {
  const [name, setName] = useState(existing?.name ?? '');
  const [monthlyBudget, setMonthlyBudget] = useState(existing && existing.monthlyBudgetCents > 0 ? toInputText(existing.monthlyBudgetCents) : '');
  const [budgetError, setBudgetError] = useState(false);

  const parseOptionalCents = (txt: string) => {
    const clean = txt.trim().replace(',', '.');
    if (!clean) return 0;
    const n = Number(clean);
    return Number.isFinite(n) ? Math.round(n * 100) : 0;
  };

  return (
    <Modal title={existing ? T.editCard : T.newCard} onClose={onClose}>
      <input className="input" placeholder={T.nameLabel} value={name} onChange={(e) => setName(e.target.value)} />
      {showBudgetField && (
        <>
          <input
            className="input"
            inputMode="decimal"
            placeholder={T.cardMonthlyBudget}
            value={monthlyBudget}
            onChange={(e) => { setMonthlyBudget(filterNumericInput(e.target.value)); setBudgetError(false); }}
          />
          {maxBudgetCents != null && (
            <div style={{ fontSize: 11, color: budgetError ? 'var(--salmon)' : 'var(--muted)' }}>
              {budgetError ? T.cardExceedsGlobal(formatMoney(maxBudgetCents)) : T.cardGlobalAvailable(formatMoney(maxBudgetCents))}
            </div>
          )}
        </>
      )}
      <button
        className="btn-primary"
        onClick={() => {
          if (!name.trim()) return;
          const budgetCents = showBudgetField ? Math.max(0, parseOptionalCents(monthlyBudget)) : (existing?.monthlyBudgetCents ?? 0);
          if (showBudgetField && maxBudgetCents != null && budgetCents > maxBudgetCents) {
            setBudgetError(true);
            return;
          }
          onSave({
            id: existing?.id ?? 0,
            name: name.trim(),
            initialBalanceCents: 0,
            monthlyBudgetCents: budgetCents,
            colorHex: existing?.colorHex ?? CATEGORY_PALETTE[0],
          });
        }}
      >
        {T.save}
      </button>
      {existing && <button className="btn-outline" style={{ color: 'var(--salmon)' }} onClick={() => onDelete(existing.id)}>{T.delete}</button>}
      <button className="btn-outline" onClick={onClose}>{T.cancel}</button>
    </Modal>
  );
}

function PlannedModal({
  existing,
  monthKey,
  categories,
  cards,
  onSave,
  onDelete,
  onClose,
}: {
  existing: PlannedExpenseItem | null;
  monthKey: string;
  categories: CategoryItem[];
  cards: CardAccountItem[];
  onSave: (item: PlannedExpenseItem) => void;
  onDelete?: (id: number) => void;
  onClose: () => void;
}) {
  const [title, setTitle] = useState(existing?.title ?? '');
  const [amount, setAmount] = useState(existing ? toInputText(existing.estimatedCents) : '');
  const [catId, setCatId] = useState(existing?.categoryId ?? categories[0]?.id ?? 11);
  const [date, setDate] = useState(existing?.plannedDate != null ? dateToIso(existing.plannedDate) : '');
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>(existing?.paymentMethod ?? 'CARD');
  const [cardId, setCardId] = useState<number | null>(existing?.cardId ?? cards[0]?.id ?? null);

  return (
    <Modal title={existing ? T.editPlanned : T.newPlanned} onClose={onClose}>
      <input className="input" placeholder={T.nameLabel} value={title} onChange={(e) => setTitle(e.target.value)} />
      <input className="input" inputMode="decimal" placeholder={T.estimatedAmount} value={amount} onChange={(e) => setAmount(filterNumericInput(e.target.value))} />
      <select className="input" value={catId} onChange={(e) => setCatId(Number(e.target.value))}>
        {categories.map((c) => <option key={c.id} value={c.id}>{categoryLabel(c)}</option>)}
      </select>
      <div style={{ fontSize: 12, color: 'var(--muted)' }}>{T.optionalDate}</div>
      <input className="input" type="date" value={date} onChange={(e) => setDate(e.target.value)} />
      <div className="chip-row">
        <button className={`chip ${paymentMethod === 'CARD' ? 'active' : ''}`} onClick={() => setPaymentMethod('CARD')}>💳 {T.bankCard}</button>
        <button className={`chip ${paymentMethod === 'CASH' ? 'active' : ''}`} onClick={() => setPaymentMethod('CASH')}>💵 {T.cash}</button>
      </div>
      {paymentMethod === 'CARD' && cards.length > 0 && (
        <select className="input" value={cardId ?? ''} onChange={(e) => setCardId(e.target.value ? Number(e.target.value) : null)}>
          {cards.map((c) => <option key={c.id} value={c.id}>💳 {c.name}</option>)}
        </select>
      )}
      <button
        className="btn-primary"
        onClick={() => {
          const cents = parseToCents(amount);
          if (!title.trim() || !cents) return;
          onSave({
            id: existing?.id ?? 0,
            title: title.trim(),
            estimatedCents: cents,
            categoryId: catId,
            plannedDate: date ? isoToEpochDay(date) : null,
            paymentMethod,
            cardId: paymentMethod === 'CARD' ? cardId : null,
            note: existing?.note ?? '',
            dismissed: false,
            yearMonth: existing?.yearMonth ?? monthKey,
          });
        }}
      >
        {T.save}
      </button>
      {existing && onDelete && <button className="btn-outline" style={{ color: 'var(--salmon)' }} onClick={() => onDelete(existing.id)}>{T.delete}</button>}
      <button className="btn-outline" onClick={onClose}>{T.cancel}</button>
    </Modal>
  );
}

function GoalModal({
  existing,
  onSave,
  onDelete,
  onClose,
}: {
  existing: SavingsGoalItem | null;
  onSave: (g: SavingsGoalItem) => void;
  onDelete: (id: number) => void;
  onClose: () => void;
}) {
  const [name, setName] = useState(existing?.name ?? '');
  const [target, setTarget] = useState(existing ? toInputText(existing.targetCents) : '');
  const [colorHex, setColorHex] = useState(existing?.colorHex ?? CATEGORY_PALETTE[3]);

  return (
    <Modal title={existing ? T.savingsTitle : T.newGoal} onClose={onClose}>
      <input className="input" placeholder={T.nameLabel} value={name} onChange={(e) => setName(e.target.value)} />
      <input className="input" inputMode="decimal" placeholder={T.targetLabel} value={target} onChange={(e) => setTarget(filterNumericInput(e.target.value))} />
      <div className="chip-row">
        {CATEGORY_PALETTE.map((hex) => (
          <div
            key={hex}
            onClick={() => setColorHex(hex)}
            style={{ width: 28, height: 28, borderRadius: '50%', background: colorHexToCss(hex), border: colorHex === hex ? '2.5px solid #fff' : 'none', cursor: 'pointer' }}
          />
        ))}
      </div>
      <button
        className="btn-primary"
        onClick={() => {
          const cents = parseToCents(target);
          if (!name.trim() || !cents) return;
          onSave({ id: existing?.id ?? 0, name: name.trim(), targetCents: cents, savedCents: existing?.savedCents ?? 0, colorHex });
        }}
      >
        {T.save}
      </button>
      {existing && <button className="btn-outline" style={{ color: 'var(--salmon)' }} onClick={() => onDelete(existing.id)}>{T.delete}</button>}
      <button className="btn-outline" onClick={onClose}>{T.cancel}</button>
    </Modal>
  );
}

function AdjustModal({ title, onConfirm, onClose }: { title: string; onConfirm: (cents: number) => void; onClose: () => void }) {
  const [amount, setAmount] = useState('');
  return (
    <Modal title={title} onClose={onClose}>
      <input className="input" inputMode="decimal" placeholder={T.amount} value={amount} onChange={(e) => setAmount(filterNumericInput(e.target.value))} />
      <button className="btn-primary" onClick={() => { const c = parseToCents(amount); if (c) onConfirm(c); }}>{T.ok}</button>
      <button className="btn-outline" onClick={onClose}>{T.cancel}</button>
    </Modal>
  );
}

function CategoryModal({
  existing,
  onSave,
  onDelete,
  onClose,
}: {
  existing: CategoryItem | null;
  onSave: (c: CategoryItem) => void;
  onDelete: (c: CategoryItem) => void;
  onClose: () => void;
}) {
  const initialName = existing ? categoryLabel(existing) : '';
  const [name, setName] = useState(initialName);
  const [type, setType] = useState<TransactionType>(existing?.type ?? 'EXPENSE');
  const [colorHex, setColorHex] = useState(existing?.colorHex ?? CATEGORY_PALETTE[0]);
  const isProtected = existing?.builtInKey === 'OTHER_EXPENSE' || existing?.builtInKey === 'OTHER_INCOME';

  return (
    <Modal title={T.categoriesTitle} onClose={onClose}>
      {!existing && (
        <div className="chip-row">
          {(['EXPENSE', 'INCOME'] as TransactionType[]).map((t) => (
            <button key={t} className={`chip ${type === t ? 'active' : ''}`} onClick={() => setType(t)}>
              {t === 'EXPENSE' ? T.expense : T.income}
            </button>
          ))}
        </div>
      )}
      <input className="input" placeholder={T.nameLabel} value={name} onChange={(e) => setName(e.target.value)} />
      <div className="chip-row">
        {CATEGORY_PALETTE.map((hex) => (
          <div
            key={hex}
            onClick={() => setColorHex(hex)}
            style={{ width: 28, height: 28, borderRadius: '50%', background: colorHexToCss(hex), border: colorHex === hex ? '2.5px solid #fff' : 'none', cursor: 'pointer' }}
          />
        ))}
      </div>
      <button
        className="btn-primary"
        onClick={() => {
          const trimmed = name.trim();
          if (!trimmed) return;
          if (!existing) {
            onSave({ id: 0, type, colorHex, builtInKey: null, customName: trimmed });
          } else {
            const keepBuiltIn = existing.builtInKey && trimmed === initialName && !existing.customName;
            onSave({ ...existing, colorHex, customName: keepBuiltIn ? null : trimmed });
          }
        }}
      >
        {T.save}
      </button>
      {existing && !isProtected && <button className="btn-outline" style={{ color: 'var(--salmon)' }} onClick={() => onDelete(existing)}>{T.delete}</button>}
      <button className="btn-outline" onClick={onClose}>{T.cancel}</button>
    </Modal>
  );
}
