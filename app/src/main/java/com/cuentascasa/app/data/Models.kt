package com.cuentascasa.app.data

import androidx.annotation.StringRes
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.cuentascasa.app.R
import java.time.LocalDate

/** Whether a movement adds money (income) or removes it (expense). */
enum class TransactionType { EXPENSE, INCOME }

/** How a movement or planned expense is paid: cash (envelopes) or bank card. */
enum class PaymentMethod { CASH, CARD }

/**
 * A bank card / account holding bank money.
 *
 * @property id auto-generated primary key.
 * @property name display name (e.g. "Tarjeta principal", "Cuenta banco").
 * @property initialBalanceCents starting balance in euro cents.
 * @property monthlyBudgetCents optional monthly spending target on this card (0 = no specific limit).
 * @property colorHex ARGB pastel color for the card chip.
 */
@Entity(tableName = "card_accounts")
data class CardAccount(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val initialBalanceCents: Long = 0,
    val monthlyBudgetCents: Long = 0,
    val colorHex: Long = 0xFF8CC5E8L,
)

/**
 * Per-month spending budget for a [CardAccount].
 *
 * @property cardId referenced [CardAccount.id].
 * @property yearMonth ISO month (`YYYY-MM`).
 * @property limitCents monthly budget in cents.
 */
@Entity(
    tableName = "card_budgets",
    primaryKeys = ["cardId", "yearMonth"],
)
data class CardBudget(
    val cardId: Long,
    val yearMonth: String,
    val limitCents: Long,
)

/**
 * Global monthly card budget for a given [yearMonth].
 * Individual [CardBudget] limits for that month are adjusted within this total.
 */
@Entity(tableName = "monthly_card_total_budgets")
data class MonthlyCardTotalBudget(
    @PrimaryKey val yearMonth: String,
    val limitCents: Long,
)

/**
 * Built-in catalog of default categories. Used to seed the `categories` table
 * with localized names and default pastel colors, and to migrate v1/v2 backups.
 *
 * @property stableId fixed primary key in `categories` for the built-in row.
 * @property labelRes string resource with the localized display name.
 * @property type the kind of movement this category applies to.
 * @property defaultColorHex ARGB color for pastel badges and envelopes.
 */
enum class Category(
    val stableId: Long,
    @StringRes val labelRes: Int,
    val type: TransactionType,
    val defaultColorHex: Long,
) {
    HOUSING(1L, R.string.cat_housing, TransactionType.EXPENSE, 0xFFF4A28CL),
    ELECTRICITY(2L, R.string.cat_electricity, TransactionType.EXPENSE, 0xFFE9C46AL),
    WATER(3L, R.string.cat_water, TransactionType.EXPENSE, 0xFF8CC5E8L),
    GAS(4L, R.string.cat_gas, TransactionType.EXPENSE, 0xFFE7977CL),
    INTERNET_PHONE(5L, R.string.cat_internet_phone, TransactionType.EXPENSE, 0xFF9DD0C9L),
    GROCERIES(6L, R.string.cat_groceries, TransactionType.EXPENSE, 0xFF8FBF9FL),
    TRANSPORT(7L, R.string.cat_transport, TransactionType.EXPENSE, 0xFF8CC5E8L),
    LEISURE(8L, R.string.cat_leisure, TransactionType.EXPENSE, 0xFFB9A6E8L),
    HEALTH(9L, R.string.cat_health, TransactionType.EXPENSE, 0xFFE5A4B4L),
    SHOPPING(10L, R.string.cat_shopping, TransactionType.EXPENSE, 0xFFD8BE98L),
    OTHER_EXPENSE(11L, R.string.cat_other_expense, TransactionType.EXPENSE, 0xFFB5ACA3L),
    SALARY(12L, R.string.cat_salary, TransactionType.INCOME, 0xFF8FBF9FL),
    OTHER_INCOME(13L, R.string.cat_other_income, TransactionType.INCOME, 0xFFE9C46AL);

    companion object {
        /** Default category pre-selected in forms for the given [type]. */
        fun defaultFor(type: TransactionType): Category = entries.first { it.type == type }

        /** Fallback "Other" category for the given [type]. */
        fun otherFor(type: TransactionType): Category =
            if (type == TransactionType.EXPENSE) OTHER_EXPENSE else OTHER_INCOME

        /** Finds a built-in category by [name], or falls back to [otherFor]. */
        fun fromNameOrDefault(name: String, type: TransactionType): Category =
            entries.firstOrNull { it.name == name && it.type == type } ?: otherFor(type)

        /** Finds a built-in category by its persisted [builtInKey]. */
        fun byKey(key: String?): Category? = key?.let { k -> entries.firstOrNull { it.name == k } }
    }
}

/**
 * Persisted category (either a seeded built-in one or created by the user).
 *
 * When [builtInKey] is set and [customName] is null/blank, the UI renders the
 * localized string resource so switching the system language stays automatic.
 *
 * @property id auto-generated primary key (1..13 are reserved for built-in defaults).
 * @property type expense or income.
 * @property colorHex ARGB color value used in envelopes and category dots.
 * @property builtInKey enum name if this row originated from [Category], else null.
 * @property customName user-defined name (overrides [builtInKey] when non-blank).
 */
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TransactionType,
    val colorHex: Long,
    val builtInKey: String? = null,
    val customName: String? = null,
) {
    /** True when this is one of the two fallback "Other" categories that cannot be deleted. */
    val isProtectedFallback: Boolean
        get() = builtInKey == Category.OTHER_EXPENSE.name || builtInKey == Category.OTHER_INCOME.name
}

/**
 * How often a [RecurringRule] generates a transaction.
 *
 * @property labelRes string resource with the localized display name.
 */
enum class Frequency(@StringRes val labelRes: Int) {
    WEEKLY(R.string.freq_weekly),
    MONTHLY(R.string.freq_monthly),
    BIMONTHLY(R.string.freq_bimonthly),
    QUARTERLY(R.string.freq_quarterly),
    YEARLY(R.string.freq_yearly);

    /**
     * Returns the date of the occurrence that follows [date].
     *
     * Month-based frequencies use [LocalDate.plusMonths], which clamps to the last
     * valid day of the month (Jan 31 -> Feb 28 -> Mar 28).
     */
    fun advance(date: LocalDate): LocalDate = when (this) {
        WEEKLY -> date.plusWeeks(1)
        MONTHLY -> date.plusMonths(1)
        BIMONTHLY -> date.plusMonths(2)
        QUARTERLY -> date.plusMonths(3)
        YEARLY -> date.plusYears(1)
    }
}

/**
 * A single money movement.
 *
 * @property id auto-generated primary key (0 means "not saved yet").
 * @property amountCents always positive amount in euro cents; the sign is given by [type].
 * @property type expense or income.
 * @property categoryId id of the [CategoryEntity] for this movement.
 * @property date day of the movement, stored as [LocalDate.toEpochDay].
 * @property note optional free text.
 * @property recurringId id of the [RecurringRule] that generated it, or null if entered manually.
 * @property receiptPath optional local file path to an attached receipt/invoice photo.
 * @property paymentMethod paid in [PaymentMethod.CASH] or [PaymentMethod.CARD].
 * @property cardId id of the [CardAccount] when [paymentMethod] is [PaymentMethod.CARD], else null.
 */
@Entity(tableName = "transactions", indices = [Index("date")])
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountCents: Long,
    val type: TransactionType,
    val categoryId: Long,
    val date: Long,
    val note: String = "",
    val recurringId: Long? = null,
    val receiptPath: String? = null,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val cardId: Long? = null,
    val plannedExpenseId: Long? = null,
) {
    /** The movement amount with sign: positive for income, negative for expense. */
    val signedCents: Long get() = if (type == TransactionType.INCOME) amountCents else -amountCents

    /** [date] as a [LocalDate]. */
    val localDate: LocalDate get() = LocalDate.ofEpochDay(date)
}

/**
 * A template that automatically creates a transaction every [frequency]
 * (rent, electricity bill, subscriptions, salary...).
 *
 * @property id auto-generated primary key.
 * @property amountCents positive amount in euro cents.
 * @property type expense or income.
 * @property categoryId id of the [CategoryEntity] for generated transactions.
 * @property note text copied into generated transactions.
 * @property frequency repetition period.
 * @property nextDate epoch day of the next occurrence that has not been generated yet.
 * @property endDate optional epoch day after which no more occurrences are generated.
 * @property active inactive rules are kept but ignored.
 * @property activeMonthsMask 12-bit mask (bit 0 = Jan .. bit 11 = Dec) of months when this rule applies.
 * @property paymentMethod whether generated transactions use cash or a card.
 * @property cardId optional [CardAccount] id when [paymentMethod] is [PaymentMethod.CARD].
 */
@Entity(tableName = "recurring_rules")
data class RecurringRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountCents: Long,
    val type: TransactionType,
    val categoryId: Long,
    val note: String = "",
    val frequency: Frequency,
    val nextDate: Long? = null,
    val endDate: Long? = null,
    val active: Boolean = true,
    val activeMonthsMask: Int = ALL_MONTHS_MASK,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val cardId: Long? = null,
    val isEstimated: Boolean = false,
) {
    /** [nextDate] as a [LocalDate], or null if this recurring rule has no fixed date. */
    val nextLocalDate: LocalDate? get() = nextDate?.let { LocalDate.ofEpochDay(it) }

    /** The amount with sign: positive for income, negative for expense. */
    val signedCents: Long get() = if (type == TransactionType.INCOME) amountCents else -amountCents

    /** Returns true if [monthValue] (1..12) is enabled in [activeMonthsMask]. */
    fun isMonthActive(monthValue: Int): Boolean =
        (activeMonthsMask and (1 shl (monthValue - 1))) != 0

    /**
     * Advances [date] by [frequency], skipping any inactive months in [activeMonthsMask].
     */
    fun advanceActive(date: LocalDate): LocalDate {
        var next = frequency.advance(date)
        if (activeMonthsMask == ALL_MONTHS_MASK || activeMonthsMask == 0) return next
        var guard = 0
        while (!isMonthActive(next.monthValue) && guard++ < 24) {
            next = frequency.advance(next)
        }
        return next
    }

    /** Returns [date] if its month is active, otherwise the first active occurrence after it. */
    fun alignToActiveMonth(date: LocalDate): LocalDate {
        if (activeMonthsMask == ALL_MONTHS_MASK || activeMonthsMask == 0 || isMonthActive(date.monthValue)) {
            return date
        }
        return advanceActive(date)
    }

    companion object {
        /** Bitmask with all 12 months enabled. */
        const val ALL_MONTHS_MASK = 0xFFF
    }
}

/**
 * Monthly spending limit ("envelope") assigned to an expense [CategoryEntity] for a specific [yearMonth].
 * Each month is independent, and unspent amounts can optionally carry over from the previous month.
 *
 * @property categoryId id of the expense category.
 * @property yearMonth `"YYYY-MM"` month this envelope belongs to.
 * @property limitCents positive monthly budget in euro cents.
 * @property rollover if true, unspent remainder from the previous month is added to this envelope.
 * @property sortOrder display position in the envelopes grid (lower comes first).
 */
@Entity(
    tableName = "category_budgets",
    primaryKeys = ["categoryId", "yearMonth"],
)
data class CategoryBudget(
    val categoryId: Long,
    val yearMonth: String,
    val limitCents: Long,
    val rollover: Boolean = false,
    val sortOrder: Int = 0,
)

/**
 * A planned / expected future expense whose exact price or date is not fixed yet
 * (e.g. "Hairdresser ~35 €"). Can later be confirmed with the exact amount or dismissed.
 *
 * @property id auto-generated primary key.
 * @property title description of the expected expense.
 * @property estimatedCents expected cost in euro cents.
 * @property categoryId expense category id.
 * @property targetDate optional epoch day when it is expected (null if undecided).
 * @property paymentMethod expected payment method (cash or card).
 * @property cardId optional [CardAccount] id when [paymentMethod] is [PaymentMethod.CARD].
 */
@Entity(tableName = "planned_expenses")
data class PlannedExpense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val estimatedCents: Long,
    val categoryId: Long,
    val targetDate: Long? = null,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val cardId: Long? = null,
    val yearMonth: String = java.time.YearMonth.now().toString(),
)

/**
 * A savings goal ("hucha" / sinking fund) independent of monthly spending envelopes,
 * e.g. Car Insurance 500 €, Emergency Fund 3,000 €.
 *
 * @property id auto-generated primary key.
 * @property name display name of the goal.
 * @property targetCents target amount in euro cents (> 0).
 * @property savedCents currently saved amount in euro cents (>= 0).
 * @property colorHex ARGB pastel color for the goal card.
 */
@Entity(tableName = "savings_goals")
data class SavingsGoal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetCents: Long,
    val savedCents: Long = 0,
    val colorHex: Long,
)
