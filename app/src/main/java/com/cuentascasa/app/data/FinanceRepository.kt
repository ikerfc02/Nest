package com.cuentascasa.app.data

import androidx.room.withTransaction
import com.cuentascasa.app.data.backup.BackupCodec
import com.cuentascasa.app.data.backup.BackupData
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.YearMonth

/**
 * Single entry point to the app data. Hides Room from the UI layer and
 * hosts the business operations that touch several tables.
 */
class FinanceRepository(private val db: AppDatabase) {
    private val categoryDao = db.categoryDao()
    private val transactionDao = db.transactionDao()
    private val recurringDao = db.recurringDao()
    private val budgetDao = db.budgetDao()
    private val savingsDao = db.savingsDao()
    private val cardDao = db.cardDao()
    private val cardBudgetDao = db.cardBudgetDao()
    private val monthlyCardTotalBudgetDao = db.monthlyCardTotalBudgetDao()
    private val plannedDao = db.plannedExpenseDao()

    /** All categories (built-in and user-created). */
    val categories: Flow<List<CategoryEntity>> = categoryDao.observeAll()

    /** Every transaction ever saved. */
    val allTransactions: Flow<List<TransactionEntity>> = transactionDao.observeAll()

    /** Every recurring rule, ordered by next occurrence. */
    val recurringRules: Flow<List<RecurringRule>> = recurringDao.observeAll()

    /** All configured monthly budgets across months. */
    val budgets: Flow<List<CategoryBudget>> = budgetDao.observeAll()

    /** All savings goals ("huchas"). */
    val savingsGoals: Flow<List<SavingsGoal>> = savingsDao.observeAll()

    /** All bank cards. */
    val cards: Flow<List<CardAccount>> = cardDao.observeAll()

    /** All monthly budgets for bank cards. */
    val cardBudgets: Flow<List<CardBudget>> = cardBudgetDao.observeAll()

    /** All global monthly card budgets. */
    val monthlyCardTotalBudgets: Flow<List<MonthlyCardTotalBudget>> = monthlyCardTotalBudgetDao.observeAll()

    /** All pending planned expenses. */
    val plannedExpenses: Flow<List<PlannedExpense>> = plannedDao.observeAll()

    /** Transactions of the given [month], newest first. */
    fun observeMonth(month: YearMonth): Flow<List<TransactionEntity>> =
        transactionDao.observeBetween(month.atDay(1).toEpochDay(), month.atEndOfMonth().toEpochDay())

    /** Inserts or updates a category. */
    suspend fun saveCategory(category: CategoryEntity): Long = categoryDao.upsert(category)

    /**
     * Deletes a category and reassigns its existing transactions and recurring rules
     * to the fallback "Other" category of the same [TransactionType].
     * Protected fallback categories cannot be deleted.
     */
    suspend fun deleteCategory(category: CategoryEntity) {
        if (category.isProtectedFallback) return
        val fallbackId = Category.otherFor(category.type).stableId
        db.withTransaction {
            transactionDao.reassignCategory(category.id, fallbackId)
            recurringDao.reassignCategory(category.id, fallbackId)
            budgetDao.deleteByCategoryId(category.id)
            categoryDao.delete(category)
        }
    }

    /** Loads a transaction for editing. */
    suspend fun getTransaction(id: Long): TransactionEntity? = transactionDao.getById(id)

    /** Inserts the transaction, or updates it if it already has an id. */
    suspend fun saveTransaction(transaction: TransactionEntity) {
        if (transaction.id == 0L) transactionDao.insert(transaction) else transactionDao.update(transaction)
    }

    /** Deletes a transaction. */
    suspend fun deleteTransaction(transaction: TransactionEntity) = transactionDao.delete(transaction)

    /** Loads a recurring rule for editing. */
    suspend fun getRule(id: Long): RecurringRule? = recurringDao.getById(id)

    /** Inserts the rule, or updates it if it already has an id. */
    suspend fun saveRule(rule: RecurringRule) {
        if (rule.id == 0L) recurringDao.insert(rule) else recurringDao.update(rule)
    }

    /** Deletes a rule (already generated transactions are kept). */
    suspend fun deleteRule(rule: RecurringRule) = recurringDao.delete(rule)

    /** Saves or updates the monthly envelope for [categoryId] in [yearMonth]. */
    suspend fun saveBudget(
        categoryId: Long,
        yearMonth: String,
        limitCents: Long,
        rollover: Boolean = false,
    ) = db.withTransaction {
        val current = budgetDao.getForMonth(yearMonth)
        val existing = current.firstOrNull { it.categoryId == categoryId }
        val order = existing?.sortOrder ?: ((current.maxOfOrNull { it.sortOrder } ?: -1) + 1)
        budgetDao.upsert(CategoryBudget(categoryId, yearMonth, limitCents, rollover, order))
    }

    /** Copies all envelopes from [fromMonth] into [toMonth] when [toMonth] has none yet. */
    suspend fun copyBudgets(fromMonth: String, toMonth: String): Int = db.withTransaction {
        if (budgetDao.getForMonth(toMonth).isNotEmpty()) return@withTransaction 0
        val source = budgetDao.getForMonth(fromMonth)
        if (source.isEmpty()) return@withTransaction 0
        budgetDao.insertAll(source.map { it.copy(yearMonth = toMonth) })
        source.size
    }

    /** Updates the display order of envelopes in [yearMonth] according to [orderedCategoryIds]. */
    suspend fun reorderBudgets(yearMonth: String, orderedCategoryIds: List<Long>) = db.withTransaction {
        val byId = budgetDao.getForMonth(yearMonth).associateBy { it.categoryId }
        val updated = orderedCategoryIds.mapIndexedNotNull { index, id ->
            byId[id]?.copy(sortOrder = index)
        }
        budgetDao.insertAll(updated)
    }

    /** Removes the monthly envelope for [categoryId] in [yearMonth]. */
    suspend fun deleteBudget(categoryId: Long, yearMonth: String) =
        budgetDao.deleteByCategoryAndMonth(categoryId, yearMonth)

    /** Saves or updates a bank card. */
    suspend fun saveCard(card: CardAccount): Long = cardDao.upsert(card)

    /** Saves a bank card and its monthly budget for [yearMonth] atomically. */
    suspend fun saveCardWithMonthBudget(card: CardAccount, yearMonth: String, limitCents: Long) = db.withTransaction {
        val cardId = cardDao.upsert(card.copy(monthlyBudgetCents = 0L))
        val effectiveId = if (card.id > 0L) card.id else cardId
        cardBudgetDao.upsert(CardBudget(cardId = effectiveId, yearMonth = yearMonth, limitCents = limitCents))
    }

    /** Saves or removes the global monthly card budget for [yearMonth]. */
    suspend fun saveMonthlyCardTotalBudget(yearMonth: String, limitCents: Long) {
        if (limitCents <= 0L) {
            monthlyCardTotalBudgetDao.deleteByMonth(yearMonth)
        } else {
            monthlyCardTotalBudgetDao.upsert(MonthlyCardTotalBudget(yearMonth = yearMonth, limitCents = limitCents))
        }
    }

    /** Deletes a card budget only for [yearMonth], keeping the card and other months intact. */
    suspend fun deleteCardBudget(cardId: Long, yearMonth: String) =
        cardBudgetDao.deleteByCardAndMonth(cardId, yearMonth)

    /** Copies card budgets from the previous month into [targetMonth]. */
    suspend fun copyCardBudgetsFromPrevious(targetMonth: YearMonth): Int = db.withTransaction {
        val prevKey = targetMonth.minusMonths(1).toString()
        val targetKey = targetMonth.toString()
        val allBudgets = cardBudgetDao.getAll()
        val existingCardIds = allBudgets.filter { it.yearMonth == targetKey }.map { it.cardId }.toSet()
        val toCopy = allBudgets.filter { it.yearMonth == prevKey && it.cardId !in existingCardIds }
        toCopy.forEach { cardBudgetDao.upsert(it.copy(yearMonth = targetKey)) }
        toCopy.size
    }

    /** Deletes a bank card (unlinks its transactions/rules/planned items). */
    suspend fun deleteCard(card: CardAccount) = db.withTransaction {
        transactionDao.getAll().filter { it.cardId == card.id }.forEach { transactionDao.update(it.copy(cardId = null)) }
        recurringDao.getAll().filter { it.cardId == card.id }.forEach { recurringDao.update(it.copy(cardId = null)) }
        plannedDao.getAll().filter { it.cardId == card.id }.forEach { plannedDao.upsert(it.copy(cardId = null)) }
        cardBudgetDao.deleteByCardId(card.id)
        cardDao.delete(card)
    }

    /** Saves or updates a planned expense. */
    suspend fun savePlannedExpense(item: PlannedExpense): Long = plannedDao.upsert(item)

    /** Deletes/dismisses a planned expense. */
    suspend fun deletePlannedExpense(item: PlannedExpense) = plannedDao.delete(item)

    /**
     * Copies planned expenses from the month prior to [targetMonth] into [targetMonth],
     * skipping any whose title (case-insensitive) already exists in [targetMonth].
     */
    suspend fun copyPlannedFromPrevious(targetMonth: YearMonth): Int = db.withTransaction {
        val prevKey = targetMonth.minusMonths(1).toString()
        val targetKey = targetMonth.toString()
        val all = plannedDao.getAll()
        val existingTitles = all
            .filter { it.yearMonth == targetKey }
            .map { it.title.trim().lowercase() }
            .toSet()
        val toCopy = all.filter {
            it.yearMonth == prevKey && it.title.trim().lowercase() !in existingTitles
        }
        toCopy.forEach { src ->
            plannedDao.upsert(
                src.copy(
                    id = 0L,
                    targetDate = null,
                    yearMonth = targetKey,
                ),
            )
        }
        toCopy.size
    }

    /** Converts a planned expense into a real transaction with [exactCents] and [date], then deletes it. */
    suspend fun confirmPlannedExpense(
        item: PlannedExpense,
        exactCents: Long,
        date: LocalDate,
        paymentMethod: PaymentMethod,
        cardId: Long?,
    ) = db.withTransaction {
        transactionDao.insert(
            TransactionEntity(
                amountCents = exactCents,
                type = TransactionType.EXPENSE,
                categoryId = item.categoryId,
                date = date.toEpochDay(),
                note = item.title,
                paymentMethod = paymentMethod,
                cardId = if (paymentMethod == PaymentMethod.CARD) cardId else null,
            ),
        )
        plannedDao.delete(item)
    }

    /** Saves or updates a savings goal. */
    suspend fun saveSavingsGoal(goal: SavingsGoal): Long = savingsDao.upsert(goal)

    /** Adds or subtracts [deltaCents] from a savings goal, clamping at 0. */
    suspend fun adjustSavingsGoal(goal: SavingsGoal, deltaCents: Long) {
        val updated = (goal.savedCents + deltaCents).coerceAtLeast(0L)
        savingsDao.upsert(goal.copy(savedCents = updated))
    }

    /** Deletes a savings goal. */
    suspend fun deleteSavingsGoal(goal: SavingsGoal) = savingsDao.delete(goal)

    /** Creates a transaction for every occurrence of every active rule that is due
     * on or before [today], then moves each rule's `nextDate` forward. Rules whose
     * end date has been passed are deactivated.
     *
     * Runs in a single database transaction and is idempotent: calling it twice
     * on the same day creates nothing new.
     *
     * @return number of transactions created.
     */
    suspend fun processDueRecurring(today: LocalDate): Int = db.withTransaction {
        var created = 0
        for (rule in recurringDao.getActive()) {
            val baseDate = rule.nextLocalDate ?: continue
            if (rule.isEstimated) continue
            var next = rule.alignToActiveMonth(baseDate)
            val end = rule.endDate?.let { LocalDate.ofEpochDay(it) }
            var guard = 0 // protects against runaway loops on corrupted dates
            while (!next.isAfter(today) && (end == null || !next.isAfter(end)) && guard++ < MAX_CATCH_UP) {
                transactionDao.insert(
                    TransactionEntity(
                        amountCents = rule.amountCents,
                        type = rule.type,
                        categoryId = rule.categoryId,
                        date = next.toEpochDay(),
                        note = rule.note,
                        recurringId = rule.id,
                        paymentMethod = rule.paymentMethod,
                        cardId = rule.cardId,
                    ),
                )
                created++
                next = rule.advanceActive(next)
            }
            val finished = end != null && next.isAfter(end)
            recurringDao.update(rule.copy(nextDate = next.toEpochDay(), active = rule.active && !finished))
        }
        created
    }

    /** Reads the whole database into a [BackupData] snapshot for export. */
    suspend fun createBackup(): BackupData = db.withTransaction {
        BackupCodec.toBackup(
            transactions = transactionDao.getAll(),
            rules = recurringDao.getAll(),
            budgets = budgetDao.getAll(),
            categories = categoryDao.getAll(),
            savingsGoals = savingsDao.getAll(),
            cards = cardDao.getAll(),
            cardBudgets = cardBudgetDao.getAll(),
            monthlyCardTotalBudgets = monthlyCardTotalBudgetDao.getAll(),
            plannedExpenses = plannedDao.getAll(),
        )
    }

    /** Exports all transactions as a CSV string using localized [categoryNames]. */
    suspend fun createCsv(categoryNames: Map<Long, String>): String =
        BackupCodec.toCsv(transactionDao.getAll(), categoryNames)

    /**
     * Replaces **all** current data with the contents of [data].
     * Done atomically: if anything fails the previous data stays untouched.
     */
    suspend fun restoreBackup(data: BackupData) = db.withTransaction {
        transactionDao.deleteAll()
        recurringDao.deleteAll()
        budgetDao.deleteAll()
        savingsDao.deleteAll()
        cardDao.deleteAll()
        cardBudgetDao.deleteAll()
        monthlyCardTotalBudgetDao.deleteAll()
        plannedDao.deleteAll()
        categoryDao.deleteAll()
        categoryDao.insertAll(BackupCodec.toCategories(data))
        cardDao.insertAll(BackupCodec.toCards(data))
        cardBudgetDao.insertAll(BackupCodec.toCardBudgets(data))
        monthlyCardTotalBudgetDao.insertAll(BackupCodec.toMonthlyCardTotalBudgets(data))
        recurringDao.insertAll(BackupCodec.toRules(data))
        transactionDao.insertAll(BackupCodec.toTransactions(data))
        budgetDao.insertAll(BackupCodec.toBudgets(data))
        plannedDao.insertAll(BackupCodec.toPlannedExpenses(data))
        savingsDao.insertAll(BackupCodec.toSavingsGoals(data))
    }

    private companion object {
        /** Max occurrences created per rule in one run (about 20 years of weekly entries). */
        const val MAX_CATCH_UP = 1000
    }
}
