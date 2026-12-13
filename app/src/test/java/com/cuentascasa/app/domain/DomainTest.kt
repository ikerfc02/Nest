package com.cuentascasa.app.domain

import com.cuentascasa.app.data.Category
import com.cuentascasa.app.data.CategoryBudget
import com.cuentascasa.app.data.CategoryEntity
import com.cuentascasa.app.data.Frequency
import com.cuentascasa.app.data.RecurringRule
import com.cuentascasa.app.data.TransactionEntity
import com.cuentascasa.app.data.TransactionType
import com.cuentascasa.app.data.backup.BackupCodec
import com.cuentascasa.app.data.backup.BackupFormatException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Unit tests for money parsing, forecast maths, rollovers, annual breakdown, and backups. */
class DomainTest {
    private val today = LocalDate.of(2026, 12, 10)

    private fun tx(
        cents: Long,
        type: TransactionType,
        date: LocalDate,
        categoryId: Long = Category.defaultFor(type).stableId,
        recurringId: Long? = null,
    ) = TransactionEntity(
        amountCents = cents, type = type, categoryId = categoryId,
        date = date.toEpochDay(), recurringId = recurringId,
    )

    @Test
    fun parseToCents_acceptsCommaAndDot() {
        assertEquals(1250L, Money.parseToCents("12,50"))
        assertEquals(1250L, Money.parseToCents("12.5"))
        assertNull(Money.parseToCents("abc"))
        assertNull(Money.parseToCents("0"))
        assertNull(Money.parseToCents("-3"))
    }

    @Test
    fun currentBalance_subtractsExpensesFromIncome() {
        val all = listOf(tx(100_000, TransactionType.INCOME, today), tx(30_000, TransactionType.EXPENSE, today))
        assertEquals(70_000L, ForecastCalculator.currentBalance(all, today))
    }

    @Test
    fun recurringNet_countsOccurrencesInRange() {
        val rent = RecurringRule(
            amountCents = 50_000, type = TransactionType.EXPENSE, categoryId = Category.HOUSING.stableId,
            frequency = Frequency.MONTHLY, nextDate = LocalDate.of(2026, 12, 20).toEpochDay(),
        )
        val net = ForecastCalculator.recurringNet(listOf(rent), today.plusDays(1), LocalDate.of(2027, 2, 28))
        assertEquals(-150_000L, net) // Dec 20, Jan 20, Feb 20
    }

    @Test
    fun forecast_endOfMonthUsesRecurringAndDailyAverage() {
        val all = listOf(
            tx(100_000, TransactionType.INCOME, today.minusDays(19)),
            tx(2_000, TransactionType.EXPENSE, today),
        )
        val forecast = ForecastCalculator.forecast(all, emptyList(), today, months = 1)
        assertEquals(2_100L, forecast[0].variableExpenseCents)
        assertEquals(98_000L - 2_100L, forecast[0].projectedBalanceCents)
    }

    @Test
    fun backup_roundTripKeepsData() {
        val cats = listOf(
            CategoryEntity(id = 14L, type = TransactionType.EXPENSE, colorHex = 0xFF8CC5E8L, customName = "Gasolina"),
        )
        val txs = listOf(tx(1_234, TransactionType.EXPENSE, today, categoryId = 14L).copy(id = 7, note = "diesel"))
        val rules = listOf(
            RecurringRule(
                id = 3, amountCents = 9_900, type = TransactionType.EXPENSE, categoryId = Category.ELECTRICITY.stableId,
                frequency = Frequency.BIMONTHLY, nextDate = today.toEpochDay(),
            ),
        )
        val budgets = listOf(
            CategoryBudget(Category.HOUSING.stableId, "2026-12", 80_000, rollover = true),
            CategoryBudget(14L, "2026-12", 12_000),
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(BackupCodec.toBackup(txs, rules, budgets, cats)))
        assertEquals(cats, BackupCodec.toCategories(decoded))
        assertEquals(txs, BackupCodec.toTransactions(decoded))
        assertEquals(rules, BackupCodec.toRules(decoded))
        assertEquals(budgets, BackupCodec.toBudgets(decoded))
    }

    @Test
    fun backup_rejectsGarbage() {
        assertThrows(BackupFormatException::class.java) { BackupCodec.decode("hello") }
    }

    @Test
    fun closings_computesNetAndBudgetDelta() {
        val nov = LocalDate.of(2026, 11, 15)
        val all = listOf(
            tx(180_000, TransactionType.INCOME, nov),
            tx(142_000, TransactionType.EXPENSE, nov),
            tx(120_000, TransactionType.INCOME, today),
            tx(98_000, TransactionType.EXPENSE, today),
        )
        val budgets = listOf(
            CategoryBudget(Category.HOUSING.stableId, "2026-11", 151_000),
            CategoryBudget(Category.HOUSING.stableId, "2026-12", 151_000),
        )
        val closings = ForecastCalculator.closings(all, budgets, today)
        assertEquals(2, closings.size)
        assertEquals(YearMonth.of(2026, 12), closings[0].month)
        assertEquals(22_000L, closings[0].netCents)
        assertEquals(true, closings[0].isCurrentMonth)
        assertEquals(YearMonth.of(2026, 11), closings[1].month)
        assertEquals(38_000L, closings[1].netCents)
        assertEquals(-9_000L, closings[1].budgetDeltaCents)
        assertEquals(false, closings[1].isCurrentMonth)
    }

    @Test
    fun rollover_carriesOverUnspentFromPreviousMonths() {
        val budgets = listOf(
            CategoryBudget(Category.GROCERIES.stableId, "2026-10", 30_000, rollover = true),
            CategoryBudget(Category.GROCERIES.stableId, "2026-11", 30_000, rollover = true),
            CategoryBudget(Category.GROCERIES.stableId, "2026-12", 30_000, rollover = true),
        )
        val all = listOf(
            tx(20_000, TransactionType.EXPENSE, LocalDate.of(2026, 10, 12), Category.GROCERIES.stableId), // +10k surplus
            tx(35_000, TransactionType.EXPENSE, LocalDate.of(2026, 11, 5), Category.GROCERIES.stableId),  // 40k - 35k = +5k surplus
        )
        assertEquals(5_000L, ForecastCalculator.budgetCarryOverCents(Category.GROCERIES.stableId, budgets, all, YearMonth.of(2026, 12)))
        assertEquals(0L, ForecastCalculator.budgetCarryOverCents(Category.GROCERIES.stableId, budgets, all, YearMonth.of(2026, 10)))
    }

    @Test
    fun annualBreakdown_aggregatesByMonthAndCategory() {
        val all = listOf(
            tx(150_000, TransactionType.INCOME, LocalDate.of(2026, 1, 2)),
            tx(10_000, TransactionType.EXPENSE, LocalDate.of(2026, 1, 5), Category.GROCERIES.stableId),
            tx(20_000, TransactionType.EXPENSE, LocalDate.of(2026, 3, 5), Category.GROCERIES.stableId),
            tx(50_000, TransactionType.EXPENSE, LocalDate.of(2026, 1, 10), Category.HOUSING.stableId),
        )
        val annual = ForecastCalculator.annualBreakdown(all, 2026)
        assertEquals(150_000L, annual.totalIncomeCents)
        assertEquals(80_000L, annual.totalExpenseCents)
        assertEquals(60_000L, annual.monthlyTotals[0]) // Jan
        assertEquals(20_000L, annual.monthlyTotals[2]) // Mar
        assertEquals(Category.HOUSING.stableId, annual.rows[0].categoryId)
        assertEquals(50_000L, annual.rows[0].totalCents)
        assertEquals(Category.GROCERIES.stableId, annual.rows[1].categoryId)
        assertEquals(30_000L, annual.rows[1].totalCents)
    }

    @Test
    fun activeMonthsMask_skipsSummerMonths() {
        // Every month except July (bit 6) and August (bit 7).
        val maskNoSummer = RecurringRule.ALL_MONTHS_MASK and (1 shl 6).inv() and (1 shl 7).inv()
        val rule = RecurringRule(
            amountCents = 20_000,
            type = TransactionType.EXPENSE,
            categoryId = Category.OTHER_EXPENSE.stableId,
            frequency = Frequency.MONTHLY,
            nextDate = LocalDate.of(2026, 6, 10).toEpochDay(),
            activeMonthsMask = maskNoSummer,
        )
        assertEquals(LocalDate.of(2026, 9, 10), rule.advanceActive(LocalDate.of(2026, 6, 10)))
    }

    @Test
    fun pendingRecurringInMonth_listsUpcomingItems() {
        val rules = listOf(
            RecurringRule(
                amountCents = 40_000, type = TransactionType.EXPENSE, categoryId = Category.HOUSING.stableId,
                frequency = Frequency.MONTHLY, nextDate = LocalDate.of(2026, 12, 20).toEpochDay(),
            ),
            RecurringRule(
                amountCents = 10_000, type = TransactionType.INCOME, categoryId = Category.SALARY.stableId,
                frequency = Frequency.MONTHLY, nextDate = LocalDate.of(2026, 12, 25).toEpochDay(),
            ),
        )
        val pending = ForecastCalculator.pendingRecurringInMonth(rules, today, YearMonth.of(2026, 12))
        assertEquals(2, pending.items.size)
        assertEquals(-30_000L, pending.netCents)
    }

    @Test
    fun forecast_blendsSeasonalHistoryFromPreviousYear() {
        // Last December had 31,000 cents (1,000/day). Recent 90 days has 0 variable spending.
        // Blended daily rate for December = (0 + 1,000) / 2 = 500 cents/day.
        val all = listOf(
            tx(100_000, TransactionType.INCOME, LocalDate.of(2025, 12, 1)),
            tx(31_000, TransactionType.EXPENSE, LocalDate.of(2025, 12, 15)),
        )
        val forecast = ForecastCalculator.forecast(all, emptyList(), today, months = 1)
        // 21 remaining days in Dec * 500 = 10,500 cents.
        assertEquals(10_500L, forecast[0].variableExpenseCents)
    }

    @Test
    fun excelImporter_parsesTabSeparatedTemplateRows() {
        val sample = "10\t10/12/2026\tSupermercado Gadis\t45,80 €\tAlimentación"
        val lookup = mapOf("alimentación" to Category.GROCERIES.stableId)
        val parsed = ExcelTemplateImporter.parse(sample, lookup)
        assertEquals(1, parsed.size)
        assertEquals(4580L, parsed[0].amountCents)
        assertEquals("Supermercado Gadis", parsed[0].note)
        assertEquals(Category.GROCERIES.stableId, parsed[0].categoryId)
    }
}
