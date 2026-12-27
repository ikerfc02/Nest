package com.cuentascasa.app.domain

import com.cuentascasa.app.data.CardAccount
import com.cuentascasa.app.data.CategoryBudget
import com.cuentascasa.app.data.PaymentMethod
import com.cuentascasa.app.data.RecurringRule
import com.cuentascasa.app.data.TransactionEntity
import com.cuentascasa.app.data.TransactionType
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Income / expense totals of a set of transactions.
 *
 * @property incomeCents sum of incomes.
 * @property expenseCents sum of expenses (positive number).
 */
data class MonthSummary(val incomeCents: Long, val expenseCents: Long) {
    /** Income minus expenses. */
    val balanceCents: Long get() = incomeCents - expenseCents
}

/**
 * Projection for one month.
 *
 * @property month the projected month.
 * @property recurringNetCents net effect of recurring rules still pending in the period.
 * @property variableExpenseCents estimated day-to-day spending in the period (positive number).
 * @property projectedBalanceCents estimated total balance at the end of [month].
 */
data class MonthForecast(
    val month: YearMonth,
    val recurringNetCents: Long,
    val variableExpenseCents: Long,
    val projectedBalanceCents: Long,
)

/**
 * Closing summary for a single month: money in vs money out, net profit/deficit,
 * and comparison against the total monthly budget (if any).
 *
 * @property month the summarized month.
 * @property incomeCents total income in [month].
 * @property expenseCents total expenses in [month] (positive).
 * @property budgetCents sum of configured category budgets, or null if none are set.
 * @property isCurrentMonth true when [month] is still in progress.
 */
data class MonthClosing(
    val month: YearMonth,
    val incomeCents: Long,
    val expenseCents: Long,
    val budgetCents: Long?,
    val isCurrentMonth: Boolean,
) {
    /** Net result of the month: positive = saved/profit, negative = deficit. */
    val netCents: Long get() = incomeCents - expenseCents

    /** Expense minus budget: negative = under budget, positive = overspent. Null if no budget. */
    val budgetDeltaCents: Long? get() = budgetCents?.let { expenseCents - it }
}

/**
 * One category row in the 12-month annual expense matrix.
 *
 * @property categoryId id of the expense category.
 * @property monthlyCents 12 elements (index 0 = January .. index 11 = December).
 * @property totalCents sum of all 12 months.
 */
data class AnnualCategoryRow(
    val categoryId: Long,
    val monthlyCents: List<Long>,
    val totalCents: Long,
)

/**
 * Full-year summary and category-by-month breakdown.
 *
 * @property year calendar year.
 * @property totalIncomeCents total income in [year].
 * @property totalExpenseCents total expenses in [year].
 * @property monthlyTotals 12 elements (index 0 = January .. index 11 = December) of total expenses.
 * @property rows one entry per expense category that had spending in [year], biggest first.
 */
data class AnnualBreakdown(
    val year: Int,
    val totalIncomeCents: Long,
    val totalExpenseCents: Long,
    val monthlyTotals: List<Long>,
    val rows: List<AnnualCategoryRow>,
) {
    /** Net balance of [year] (income minus expenses). */
    val netCents: Long get() = totalIncomeCents - totalExpenseCents
}

/** One upcoming recurring occurrence still pending in the current month. */
data class PendingRecurringItem(
    val rule: RecurringRule,
    val date: LocalDate,
)

/** Summary of all active recurring occurrences remaining in a month after [LocalDate]. */
data class PendingRecurringSummary(
    val items: List<PendingRecurringItem>,
    val netCents: Long,
)

/**
 * Pure (Android-free, unit-testable) calculations for summaries, rollovers,
 * annual breakdowns, and forecasts.
 */
object ForecastCalculator {
    /** Days of history used to estimate the daily variable spending. */
    const val HISTORY_WINDOW_DAYS = 90L

    /** Sums incomes and expenses of [transactions]. */
    fun summarize(transactions: List<TransactionEntity>): MonthSummary = MonthSummary(
        incomeCents = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountCents },
        expenseCents = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents },
    )

    /** Expense totals per category id, biggest first. Incomes are ignored. */
    fun expensesByCategory(transactions: List<TransactionEntity>): List<Pair<Long, Long>> =
        transactions.filter { it.type == TransactionType.EXPENSE }
            .groupBy { it.categoryId }
            .map { (categoryId, items) -> categoryId to items.sumOf { it.amountCents } }
            .sortedByDescending { it.second }

    /** Cash-only expense totals per category id, biggest first (used by cash envelopes). */
    fun cashExpensesByCategory(transactions: List<TransactionEntity>): List<Pair<Long, Long>> =
        transactions.filter { it.type == TransactionType.EXPENSE && it.paymentMethod == com.cuentascasa.app.data.PaymentMethod.CASH }
            .groupBy { it.categoryId }
            .map { (categoryId, items) -> categoryId to items.sumOf { it.amountCents } }
            .sortedByDescending { it.second }

    /** Sum of cash expenses in [transactions]. */
    fun cashExpenseCents(transactions: List<TransactionEntity>): Long =
        transactions.filter { it.type == TransactionType.EXPENSE && it.paymentMethod == com.cuentascasa.app.data.PaymentMethod.CASH }
            .sumOf { it.amountCents }

    /** Sum of card/bank expenses in [transactions]. */
    fun cardExpenseCents(transactions: List<TransactionEntity>): Long =
        transactions.filter { it.type == TransactionType.EXPENSE && it.paymentMethod == com.cuentascasa.app.data.PaymentMethod.CARD }
            .sumOf { it.amountCents }

    /** Total balance (all incomes minus all expenses) of transactions dated up to [today]. */
    fun currentBalance(all: List<TransactionEntity>, today: LocalDate): Long =
        all.filter { it.date <= today.toEpochDay() }.sumOf { it.signedCents }

    /**
     * Computes the carried-over surplus from previous months for [categoryId] entering [month].
     *
     * Walks backward through consecutive prior months that had a budget with `rollover = true`
     * and accumulates any unspent surplus (`> 0`).
     */
    fun budgetCarryOverCents(
        categoryId: Long,
        allBudgets: List<CategoryBudget>,
        allTransactions: List<TransactionEntity>,
        month: YearMonth,
    ): Long {
        val currentBudget = allBudgets.firstOrNull {
            it.categoryId == categoryId && it.yearMonth == month.toString()
        } ?: return 0L
        if (!currentBudget.rollover) return 0L

        val budgetsByYm = allBudgets.filter { it.categoryId == categoryId }.associateBy { it.yearMonth }
        val spentByYm = allTransactions
            .filter {
                it.type == TransactionType.EXPENSE &&
                    it.paymentMethod == com.cuentascasa.app.data.PaymentMethod.CASH &&
                    it.categoryId == categoryId
            }
            .groupBy { YearMonth.from(it.localDate).toString() }
            .mapValues { (_, list) -> list.sumOf { it.amountCents } }

        // Collect contiguous prior months that have a budget with rollover enabled (up to 24 months).
        val chain = ArrayList<CategoryBudget>()
        var cursor = month.minusMonths(1)
        var guard = 0
        while (guard++ < 24) {
            val prev = budgetsByYm[cursor.toString()] ?: break
            chain.add(prev)
            if (!prev.rollover) break
            cursor = cursor.minusMonths(1)
        }
        var carry = 0L
        for (b in chain.asReversed()) {
            val spent = spentByYm[b.yearMonth] ?: 0L
            carry = (b.limitCents + carry - spent).coerceAtLeast(0L)
        }
        return carry
    }

    /** Current balance of [card] up to [today] (initial balance + card income - card expenses). */
    fun cardBalanceCents(card: CardAccount, all: List<TransactionEntity>, today: LocalDate): Long {
        val todayDay = today.toEpochDay()
        return all
            .filter { it.date <= todayDay && it.paymentMethod == PaymentMethod.CARD && it.cardId == card.id }
            .sumOf { it.signedCents }
    }

    /**
     * Computes total expenses (in cents) charged to [cardId] within [monthItems].
     */
    fun cardSpentInMonthCents(cardId: Long, monthItems: List<TransactionEntity>): Long =
        monthItems
            .filter { it.type == TransactionType.EXPENSE && it.paymentMethod == PaymentMethod.CARD && it.cardId == cardId }
            .sumOf { it.amountCents }

    /** Cash balance up to [today] (all CASH income minus CASH expenses). */
    fun cashBalanceCents(all: List<TransactionEntity>, today: LocalDate): Long {
        val todayDay = today.toEpochDay()
        return all.filter { it.date <= todayDay && it.paymentMethod == PaymentMethod.CASH }.sumOf { it.signedCents }
    }

    /** Total net worth = sum of all card initial balances + all transactions (cash & card) up to [today]. */
    fun totalNetWorthCents(cards: List<CardAccount>, all: List<TransactionEntity>, today: LocalDate): Long =
        currentBalance(all, today)

    /**
     * Builds the 12-month expense matrix and yearly totals for [year].
     */
    fun annualBreakdown(all: List<TransactionEntity>, year: Int): AnnualBreakdown {
        val yearItems = all.filter { it.localDate.year == year }
        val summary = summarize(yearItems)
        val expenses = yearItems.filter { it.type == TransactionType.EXPENSE }

        val monthlyTotals = LongArray(12)
        val byCategory = HashMap<Long, LongArray>()
        for (tx in expenses) {
            val idx = tx.localDate.monthValue - 1
            monthlyTotals[idx] += tx.amountCents
            val arr = byCategory.getOrPut(tx.categoryId) { LongArray(12) }
            arr[idx] += tx.amountCents
        }

        val rows = byCategory.map { (catId, arr) ->
            AnnualCategoryRow(catId, arr.toList(), arr.sum())
        }.sortedByDescending { it.totalCents }

        return AnnualBreakdown(
            year = year,
            totalIncomeCents = summary.incomeCents,
            totalExpenseCents = summary.expenseCents,
            monthlyTotals = monthlyTotals.toList(),
            rows = rows,
        )
    }

    /**
     * Average daily spending on non-recurring expenses, in cents (fractional).
     *
     * The window is the last [HISTORY_WINDOW_DAYS] days, shortened when the first
     * transaction is more recent, so new users are not under-estimated.
     * Returns 0 when there are no transactions.
     */
    fun averageDailyVariableExpense(all: List<TransactionEntity>, today: LocalDate): Double {
        val earliest = all.minOfOrNull { it.date } ?: return 0.0
        val todayDay = today.toEpochDay()
        val windowDays = minOf(HISTORY_WINDOW_DAYS, todayDay - earliest + 1).coerceAtLeast(1)
        val windowStart = todayDay - windowDays + 1
        val total = all.filter {
            it.type == TransactionType.EXPENSE && it.recurringId == null && it.date in windowStart..todayDay
        }.sumOf { it.amountCents }
        return total.toDouble() / windowDays
    }

    /**
     * Net signed amount of all active [rules] occurring within [from]..[to] (both inclusive).
     * Income counts positive, expenses negative. Respects each rule's end date and active months.
     */
    fun recurringNet(rules: List<RecurringRule>, from: LocalDate, to: LocalDate): Long {
        var net = 0L
        for (rule in rules.filter { it.active }) {
            val baseDate = rule.nextLocalDate ?: continue
            if (rule.isEstimated) continue
            val end = rule.endDate?.let { LocalDate.ofEpochDay(it) }
            var date = rule.alignToActiveMonth(baseDate)
            var guard = 0
            while (!date.isAfter(to) && (end == null || !date.isAfter(end)) && guard++ < 1000) {
                if (!date.isBefore(from)) net += rule.signedCents
                date = rule.advanceActive(date)
            }
        }
        return net
    }

    /**
     * Lists all active recurring occurrences scheduled between [fromExclusive] + 1 day
     * and the end of [month] (inclusive), ordered by date.
     */
    fun pendingRecurringInMonth(
        rules: List<RecurringRule>,
        fromExclusive: LocalDate,
        month: YearMonth,
    ): PendingRecurringSummary {
        val from = fromExclusive.plusDays(1)
        val to = month.atEndOfMonth()
        if (to.isBefore(from)) return PendingRecurringSummary(emptyList(), 0L)
        val items = ArrayList<PendingRecurringItem>()
        var net = 0L
        for (rule in rules.filter { it.active }) {
            val baseDate = rule.nextLocalDate ?: continue
            if (rule.isEstimated) continue
            val end = rule.endDate?.let { LocalDate.ofEpochDay(it) }
            var date = rule.alignToActiveMonth(baseDate)
            var guard = 0
            while (!date.isAfter(to) && (end == null || !date.isAfter(end)) && guard++ < 1000) {
                if (!date.isBefore(from)) {
                    items.add(PendingRecurringItem(rule, date))
                    net += rule.signedCents
                }
                date = rule.advanceActive(date)
            }
        }
        items.sortBy { it.date }
        return PendingRecurringSummary(items, net)
    }

    /**
     * Projects the balance at the end of the current month and the following months.
     *
     * Uses the recent [HISTORY_WINDOW_DAYS] daily variable spending average, blended 50/50
     * with the same month of the previous year whenever seasonal history exists.
     *
     * @param months how many months to project, starting with the current one.
     * @return one [MonthForecast] per month, in chronological order.
     */
    fun forecast(
        all: List<TransactionEntity>,
        rules: List<RecurringRule>,
        today: LocalDate,
        months: Int = 6,
    ): List<MonthForecast> {
        val recentDaily = averageDailyVariableExpense(all, today)
        val variableByMonth = all
            .filter { it.type == TransactionType.EXPENSE && it.recurringId == null && it.date <= today.toEpochDay() }
            .groupBy { YearMonth.from(it.localDate) }
            .mapValues { (_, list) -> list.sumOf { it.amountCents } }

        var balance = currentBalance(all, today)
        val result = ArrayList<MonthForecast>(months)
        for (i in 0 until months) {
            val month = YearMonth.from(today).plusMonths(i.toLong())
            val from = if (i == 0) today.plusDays(1) else month.atDay(1)
            val to = month.atEndOfMonth()
            val days = if (to.isBefore(from)) 0L else ChronoUnit.DAYS.between(from, to) + 1
            val recurring = if (days == 0L) 0L else recurringNet(rules, from, to)

            val lastYearSameMonth = month.minusYears(1)
            val lastYearTotal = variableByMonth[lastYearSameMonth] ?: 0L
            val dailyForMonth = if (lastYearTotal > 0L) {
                val seasonalDaily = lastYearTotal.toDouble() / lastYearSameMonth.lengthOfMonth()
                (recentDaily + seasonalDaily) / 2.0
            } else {
                recentDaily
            }

            val variable = Math.round(dailyForMonth * days)
            balance += recurring - variable
            result.add(MonthForecast(month, recurring, variable, balance))
        }
        return result
    }

    /**
     * Builds month-by-month closing summaries (newest first), starting from the
     * current month back to the earliest recorded month (capped at [maxMonths]).
     */
    fun closings(
        all: List<TransactionEntity>,
        budgets: List<CategoryBudget>,
        today: LocalDate,
        maxMonths: Int = 12,
    ): List<MonthClosing> {
        val currentMonth = YearMonth.from(today)
        val earliestMonth = all.minOfOrNull { YearMonth.from(it.localDate) } ?: currentMonth
        val budgetsByMonth = budgets.groupBy { it.yearMonth }
        val byMonth = all.groupBy { YearMonth.from(it.localDate) }

        val result = ArrayList<MonthClosing>()
        var cursor = currentMonth
        while (!cursor.isBefore(earliestMonth) && result.size < maxMonths) {
            val summary = summarize(byMonth[cursor].orEmpty())
            val monthBudgets = budgetsByMonth[cursor.toString()].orEmpty()
            val totalBudget = monthBudgets.sumOf { it.limitCents }.takeIf { monthBudgets.isNotEmpty() }
            result.add(
                MonthClosing(
                    month = cursor,
                    incomeCents = summary.incomeCents,
                    expenseCents = summary.expenseCents,
                    budgetCents = totalBudget,
                    isCurrentMonth = cursor == currentMonth,
                ),
            )
            cursor = cursor.minusMonths(1)
        }
        return result
    }
}
