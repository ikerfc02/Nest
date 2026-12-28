package com.cuentascasa.app.data.backup

import com.cuentascasa.app.data.CardAccount
import com.cuentascasa.app.data.CardBudget
import com.cuentascasa.app.data.MonthlyCardTotalBudget
import com.cuentascasa.app.data.Category
import com.cuentascasa.app.data.CategoryBudget
import com.cuentascasa.app.data.CategoryEntity
import com.cuentascasa.app.data.Frequency
import com.cuentascasa.app.data.PaymentMethod
import com.cuentascasa.app.data.PlannedExpense
import com.cuentascasa.app.data.RecurringRule
import com.cuentascasa.app.data.SavingsGoal
import com.cuentascasa.app.data.TransactionEntity
import com.cuentascasa.app.data.TransactionType
import com.cuentascasa.app.domain.Money
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/** Thrown when a file cannot be read as a valid backup of this app. */
class BackupFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Root of the exported JSON file. Enums are stored as plain strings and dates as
 * epoch days so the file is human readable and tolerant to future changes.
 *
 * @property formatVersion version of this file format; bump when making breaking changes.
 * @property exportedAt ISO-8601 timestamp of the export.
 */
@Serializable
data class BackupData(
    val formatVersion: Int = BackupCodec.CURRENT_VERSION,
    val exportedAt: String = Instant.now().toString(),
    val categories: List<CategoryBackup> = emptyList(),
    val transactions: List<TransactionBackup> = emptyList(),
    val recurringRules: List<RecurringBackup> = emptyList(),
    val budgets: List<BudgetBackup> = emptyList(),
    val savingsGoals: List<SavingsGoalBackup> = emptyList(),
    val cards: List<CardBackup> = emptyList(),
    val cardBudgets: List<CardBudgetBackup> = emptyList(),
    val monthlyCardTotalBudgets: List<MonthlyCardTotalBudgetBackup> = emptyList(),
    val plannedExpenses: List<PlannedExpenseBackup> = emptyList(),
)

/** Serializable mirror of [CategoryEntity]. */
@Serializable
data class CategoryBackup(
    val id: Long,
    val type: String,
    val colorHex: Long,
    val builtInKey: String? = null,
    val customName: String? = null,
)

/** Serializable mirror of [TransactionEntity]. */
@Serializable
data class TransactionBackup(
    val id: Long,
    val amountCents: Long,
    val type: String,
    val category: String = "",
    val categoryId: Long? = null,
    val date: Long,
    val note: String = "",
    val recurringId: Long? = null,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val cardId: Long? = null,
    val plannedExpenseId: Long? = null,
)

/** Serializable mirror of [RecurringRule]. */
@Serializable
data class RecurringBackup(
    val id: Long,
    val amountCents: Long,
    val type: String,
    val category: String = "",
    val categoryId: Long? = null,
    val note: String = "",
    val frequency: String,
    val nextDate: Long? = null,
    val endDate: Long? = null,
    val active: Boolean = true,
    val activeMonthsMask: Int = RecurringRule.ALL_MONTHS_MASK,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val cardId: Long? = null,
    val isEstimated: Boolean = false,
)

/** Serializable mirror of [CategoryBudget]. */
@Serializable
data class BudgetBackup(
    val category: String = "",
    val categoryId: Long? = null,
    val yearMonth: String? = null,
    val limitCents: Long,
    val rollover: Boolean = false,
    val rolloverStartMonth: String? = null,
    val sortOrder: Int = 0,
)

/** Serializable mirror of [SavingsGoal]. */
@Serializable
data class SavingsGoalBackup(
    val id: Long,
    val name: String,
    val targetCents: Long,
    val savedCents: Long = 0,
    val colorHex: Long,
)

/** Serializable mirror of [CardAccount]. */
@Serializable
data class CardBackup(
    val id: Long,
    val name: String,
    val initialBalanceCents: Long = 0,
    val monthlyBudgetCents: Long = 0,
    val colorHex: Long = 0xFF8CC5E8L,
)

/** Serializable mirror of [CardBudget]. */
@Serializable
data class CardBudgetBackup(
    val cardId: Long,
    val yearMonth: String,
    val limitCents: Long,
)

/** Serializable mirror of [MonthlyCardTotalBudget]. */
@Serializable
data class MonthlyCardTotalBudgetBackup(
    val yearMonth: String,
    val limitCents: Long,
)

/** Serializable mirror of [PlannedExpense]. */
@Serializable
data class PlannedExpenseBackup(
    val id: Long,
    val title: String,
    val estimatedCents: Long,
    val categoryId: Long,
    val targetDate: Long? = null,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val cardId: Long? = null,
    val yearMonth: String = java.time.YearMonth.now().toString(),
)

/** Converts between database entities, [BackupData] and its JSON text. */
object BackupCodec {
    /** Highest backup format version this build can read. */
    const val CURRENT_VERSION = 5

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    /** Builds a [BackupData] snapshot from database contents. */
    fun toBackup(
        transactions: List<TransactionEntity>,
        rules: List<RecurringRule>,
        budgets: List<CategoryBudget> = emptyList(),
        categories: List<CategoryEntity> = emptyList(),
        savingsGoals: List<SavingsGoal> = emptyList(),
        cards: List<CardAccount> = emptyList(),
        cardBudgets: List<CardBudget> = emptyList(),
        monthlyCardTotalBudgets: List<MonthlyCardTotalBudget> = emptyList(),
        plannedExpenses: List<PlannedExpense> = emptyList(),
    ): BackupData =
        BackupData(
            categories = categories.map {
                CategoryBackup(it.id, it.type.name, it.colorHex, it.builtInKey, it.customName)
            },
            transactions = transactions.map {
                TransactionBackup(
                    id = it.id,
                    amountCents = it.amountCents,
                    type = it.type.name,
                    categoryId = it.categoryId,
                    date = it.date,
                    note = it.note,
                    recurringId = it.recurringId,
                    paymentMethod = it.paymentMethod.name,
                    cardId = it.cardId,
                    plannedExpenseId = it.plannedExpenseId,
                )
            },
            recurringRules = rules.map {
                RecurringBackup(
                    id = it.id,
                    amountCents = it.amountCents,
                    type = it.type.name,
                    categoryId = it.categoryId,
                    note = it.note,
                    frequency = it.frequency.name,
                    nextDate = it.nextDate,
                    endDate = it.endDate,
                    active = it.active,
                    activeMonthsMask = it.activeMonthsMask,
                    paymentMethod = it.paymentMethod.name,
                    cardId = it.cardId,
                    isEstimated = it.isEstimated,
                )
            },
            budgets = budgets.map {
                BudgetBackup(
                    categoryId = it.categoryId,
                    yearMonth = it.yearMonth,
                    limitCents = it.limitCents,
                    rollover = it.rollover,
                    sortOrder = it.sortOrder,
                )
            },
            savingsGoals = savingsGoals.map {
                SavingsGoalBackup(it.id, it.name, it.targetCents, it.savedCents, it.colorHex)
            },
            cards = cards.map {
                CardBackup(it.id, it.name, it.initialBalanceCents, it.monthlyBudgetCents, it.colorHex)
            },
            cardBudgets = cardBudgets.map {
                CardBudgetBackup(it.cardId, it.yearMonth, it.limitCents)
            },
            monthlyCardTotalBudgets = monthlyCardTotalBudgets.map {
                MonthlyCardTotalBudgetBackup(it.yearMonth, it.limitCents)
            },
            plannedExpenses = plannedExpenses.map {
                PlannedExpenseBackup(it.id, it.title, it.estimatedCents, it.categoryId, it.targetDate, it.paymentMethod.name, it.cardId, it.yearMonth)
            },
        )

    /** Serializes [data] to pretty-printed JSON. */
    fun encode(data: BackupData): String = json.encodeToString(BackupData.serializer(), data)

    /**
     * Parses and validates [text].
     *
     * @throws BackupFormatException if the text is not valid JSON, has an unsupported
     * version, or contains invalid values (non positive amounts, unknown enums).
     */
    fun decode(text: String): BackupData {
        val data = try {
            json.decodeFromString(BackupData.serializer(), text)
        } catch (e: SerializationException) {
            throw BackupFormatException("Not a valid backup file", e)
        } catch (e: IllegalArgumentException) {
            throw BackupFormatException("Not a valid backup file", e)
        }
        if (data.formatVersion > CURRENT_VERSION) {
            throw BackupFormatException("Backup was created by a newer app version")
        }
        data.categories.forEach {
            if (enumOrNull<TransactionType>(it.type) == null) {
                throw BackupFormatException("Invalid category #${it.id}")
            }
        }
        data.transactions.forEach {
            if (it.amountCents <= 0 || enumOrNull<TransactionType>(it.type) == null) {
                throw BackupFormatException("Invalid transaction #${it.id}")
            }
        }
        data.recurringRules.forEach {
            if (it.amountCents <= 0 || enumOrNull<TransactionType>(it.type) == null ||
                enumOrNull<Frequency>(it.frequency) == null
            ) {
                throw BackupFormatException("Invalid recurring rule #${it.id}")
            }
        }
        data.budgets.forEach {
            if (it.limitCents <= 0) {
                throw BackupFormatException("Invalid budget")
            }
        }
        data.savingsGoals.forEach {
            if (it.targetCents <= 0 || it.savedCents < 0) {
                throw BackupFormatException("Invalid savings goal #${it.id}")
            }
        }
        return data
    }

    /**
     * Converts validated category rows back to entities.
     * For v1/v2 backups without [BackupData.categories], seeds the default built-in categories.
     */
    fun toCategories(data: BackupData): List<CategoryEntity> =
        if (data.categories.isNotEmpty()) {
            data.categories.map {
                CategoryEntity(it.id, TransactionType.valueOf(it.type), it.colorHex, it.builtInKey, it.customName)
            }
        } else {
            Category.entries.map {
                CategoryEntity(it.stableId, it.type, it.defaultColorHex, it.name, null)
            }
        }

    /** Converts validated transaction rows back to entities (supports v1..v5). */
    fun toTransactions(data: BackupData): List<TransactionEntity> = data.transactions.map {
        val type = TransactionType.valueOf(it.type)
        val catId = it.categoryId ?: Category.fromNameOrDefault(it.category, type).stableId
        val pm = enumOrNull<PaymentMethod>(it.paymentMethod) ?: PaymentMethod.CASH
        TransactionEntity(it.id, it.amountCents, type, catId, it.date, it.note, it.recurringId, paymentMethod = pm, cardId = it.cardId, plannedExpenseId = it.plannedExpenseId)
    }

    /** Converts validated recurring rows back to entities (supports v1..v5). */
    fun toRules(data: BackupData): List<RecurringRule> = data.recurringRules.map {
        val type = TransactionType.valueOf(it.type)
        val catId = it.categoryId ?: Category.fromNameOrDefault(it.category, type).stableId
        val pm = enumOrNull<PaymentMethod>(it.paymentMethod) ?: PaymentMethod.CASH
        RecurringRule(
            it.id, it.amountCents, type, catId, it.note,
            Frequency.valueOf(it.frequency), it.nextDate, it.endDate, it.active, it.activeMonthsMask, pm, it.cardId, it.isEstimated,
        )
    }

    /** Converts validated budget rows back to entities (supports v2..v5). */
    fun toBudgets(data: BackupData): List<CategoryBudget> {
        val fallbackYm = YearMonth.now().toString()
        return data.budgets.mapNotNull { row ->
            val catId = row.categoryId
                ?: enumOrNull<Category>(row.category)?.takeIf { it.type == TransactionType.EXPENSE }?.stableId
            val order = if (row.sortOrder != 0) row.sortOrder else 0
            val ym = row.yearMonth?.takeIf { it.isNotBlank() } ?: fallbackYm
            catId?.let { CategoryBudget(it, ym, row.limitCents, row.rollover, order) }
        }
    }

    /** Converts validated savings goals back to entities. */
    fun toSavingsGoals(data: BackupData): List<SavingsGoal> = data.savingsGoals.map {
        SavingsGoal(it.id, it.name, it.targetCents, it.savedCents, it.colorHex)
    }

    /** Converts validated card accounts back to entities. */
    fun toCards(data: BackupData): List<CardAccount> = data.cards.map {
        CardAccount(it.id, it.name, it.initialBalanceCents, it.monthlyBudgetCents, it.colorHex)
    }

    /** Converts validated monthly card budgets back to entities, seeding legacy budgets if absent. */
    fun toCardBudgets(data: BackupData): List<CardBudget> {
        if (data.cardBudgets.isNotEmpty()) {
            return data.cardBudgets.map { CardBudget(it.cardId, it.yearMonth, it.limitCents) }
        }
        val defaultYm = java.time.YearMonth.now().toString()
        return data.cards.filter { it.monthlyBudgetCents > 0 }.map {
            CardBudget(it.id, defaultYm, it.monthlyBudgetCents)
        }
    }

    /** Converts validated global monthly card budgets back to entities. */
    fun toMonthlyCardTotalBudgets(data: BackupData): List<MonthlyCardTotalBudget> {
        if (data.monthlyCardTotalBudgets.isNotEmpty()) {
            return data.monthlyCardTotalBudgets.map { MonthlyCardTotalBudget(it.yearMonth, it.limitCents) }
        }
        return toCardBudgets(data)
            .groupBy { it.yearMonth }
            .mapValues { (_, list) -> list.sumOf { it.limitCents } }
            .filterValues { it > 0L }
            .map { (ym, sum) -> MonthlyCardTotalBudget(ym, sum) }
    }

    /** Converts validated planned expenses back to entities. */
    fun toPlannedExpenses(data: BackupData): List<PlannedExpense> = data.plannedExpenses.map {
        val pm = enumOrNull<PaymentMethod>(it.paymentMethod) ?: PaymentMethod.CASH
        val ym = it.yearMonth.ifBlank { java.time.YearMonth.now().toString() }
        PlannedExpense(it.id, it.title, it.estimatedCents, it.categoryId, it.targetDate, pm, it.cardId, ym)
    }

    /** Formats all [transactions] into a standard CSV string for spreadsheet export. */
    fun toCsv(
        transactions: List<TransactionEntity>,
        categoryNames: Map<Long, String>,
    ): String = buildString {
        appendLine("Date,Type,Category,AmountEUR,Note")
        transactions.sortedByDescending { it.date }.forEach { tx ->
            val date = LocalDate.ofEpochDay(tx.date).toString()
            val type = tx.type.name
            val cat = csvEscape(categoryNames[tx.categoryId] ?: "")
            val amount = (if (tx.type == TransactionType.EXPENSE) "-" else "") + Money.toInputText(tx.amountCents)
            val note = csvEscape(tx.note)
            appendLine("$date,$type,$cat,$amount,$note")
        }
    }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\r\n", " ").replace('\n', ' ')
        return if (clean.contains(',') || clean.contains('"')) {
            "\"" + clean.replace("\"", "\"\"") + "\""
        } else {
            clean
        }
    }

    private inline fun <reified E : Enum<E>> enumOrNull(name: String): E? =
        enumValues<E>().firstOrNull { it.name == name }
}
