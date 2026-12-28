package com.cuentascasa.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** Data access for [CategoryEntity]. */
@Dao
interface CategoryDao {
    /** Emits all categories ordered by type and creation order. */
    @Query("SELECT * FROM categories ORDER BY type ASC, id ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    /** One-shot read of all categories (used by export). */
    @Query("SELECT * FROM categories ORDER BY id ASC")
    suspend fun getAll(): List<CategoryEntity>

    /** Inserts or updates a category and returns its row id. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(category: CategoryEntity): Long

    /** Inserts many categories (used by import). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    /** Deletes a category. */
    @Delete
    suspend fun delete(category: CategoryEntity)

    /** Removes all categories. */
    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

/** Data access for [TransactionEntity]. Dates are epoch days. */
@Dao
interface TransactionDao {
    /** Emits transactions whose date is within [startDay]..[endDay] (inclusive), newest first. */
    @Query("SELECT * FROM transactions WHERE date BETWEEN :startDay AND :endDay ORDER BY date DESC, id DESC")
    fun observeBetween(startDay: Long, endDay: Long): Flow<List<TransactionEntity>>

    /** Emits every transaction; used for balances and forecasts. */
    @Query("SELECT * FROM transactions")
    fun observeAll(): Flow<List<TransactionEntity>>

    /** One-shot read of every transaction (used by export). */
    @Query("SELECT * FROM transactions")
    suspend fun getAll(): List<TransactionEntity>

    /** Finds a transaction by [id], or null if it does not exist. */
    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    /** Inserts one transaction and returns its new id. */
    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    /** Inserts many transactions keeping their ids (used by import). */
    @Insert
    suspend fun insertAll(transactions: List<TransactionEntity>)

    /** Updates an existing transaction (matched by id). */
    @Update
    suspend fun update(transaction: TransactionEntity)

    /** Deletes the given transaction. */
    @Delete
    suspend fun delete(transaction: TransactionEntity)

    /** Reassigns all transactions from [oldCategoryId] to [newCategoryId] when deleting a category. */
    @Query("UPDATE transactions SET categoryId = :newCategoryId WHERE categoryId = :oldCategoryId")
    suspend fun reassignCategory(oldCategoryId: Long, newCategoryId: Long)

    /** Removes all transactions. */
    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

/** Data access for [RecurringRule]. */
@Dao
interface RecurringDao {
    /** Emits all rules ordered by next occurrence. */
    @Query("SELECT * FROM recurring_rules ORDER BY nextDate ASC")
    fun observeAll(): Flow<List<RecurringRule>>

    /** One-shot read of every rule (used by export). */
    @Query("SELECT * FROM recurring_rules")
    suspend fun getAll(): List<RecurringRule>

    /** Rules that are currently enabled. */
    @Query("SELECT * FROM recurring_rules WHERE active = 1")
    suspend fun getActive(): List<RecurringRule>

    /** Finds a rule by [id], or null if it does not exist. */
    @Query("SELECT * FROM recurring_rules WHERE id = :id")
    suspend fun getById(id: Long): RecurringRule?

    /** Inserts one rule and returns its new id. */
    @Insert
    suspend fun insert(rule: RecurringRule): Long

    /** Inserts many rules keeping their ids (used by import). */
    @Insert
    suspend fun insertAll(rules: List<RecurringRule>)

    /** Updates an existing rule (matched by id). */
    @Update
    suspend fun update(rule: RecurringRule)

    /** Deletes the given rule. Previously generated transactions are kept. */
    @Delete
    suspend fun delete(rule: RecurringRule)

    /** Reassigns all rules from [oldCategoryId] to [newCategoryId] when deleting a category. */
    @Query("UPDATE recurring_rules SET categoryId = :newCategoryId WHERE categoryId = :oldCategoryId")
    suspend fun reassignCategory(oldCategoryId: Long, newCategoryId: Long)

    /** Removes all rules. */
    @Query("DELETE FROM recurring_rules")
    suspend fun deleteAll()
}

/** Data access for [CategoryBudget] envelopes. */
@Dao
interface BudgetDao {
    /** Emits all configured category envelopes, ordered by [CategoryBudget.sortOrder]. */
    @Query("SELECT * FROM category_budgets ORDER BY sortOrder ASC, categoryId ASC")
    fun observeAll(): Flow<List<CategoryBudget>>

    /** One-shot read of all budgets (used by export), ordered by [CategoryBudget.sortOrder]. */
    @Query("SELECT * FROM category_budgets ORDER BY sortOrder ASC, categoryId ASC")
    suspend fun getAll(): List<CategoryBudget>

    /** Inserts or replaces a category envelope. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: CategoryBudget)

    /** Inserts many budgets (used by import). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(budgets: List<CategoryBudget>)

    /** Removes the envelope for [categoryId] in [yearMonth]. */
    @Query("DELETE FROM category_budgets WHERE categoryId = :categoryId AND yearMonth = :yearMonth")
    suspend fun deleteByCategoryAndMonth(categoryId: Long, yearMonth: String)

    /** Removes all envelopes for [categoryId] across all months (used when deleting a category). */
    @Query("DELETE FROM category_budgets WHERE categoryId = :categoryId")
    suspend fun deleteByCategoryId(categoryId: Long)

    /** One-shot read of all budgets for [yearMonth]. */
    @Query("SELECT * FROM category_budgets WHERE yearMonth = :yearMonth ORDER BY sortOrder ASC, categoryId ASC")
    suspend fun getForMonth(yearMonth: String): List<CategoryBudget>

    /** Removes all envelopes. */
    @Query("DELETE FROM category_budgets")
    suspend fun deleteAll()
}

/** Data access for [CardAccount] bank cards. */
@Dao
interface CardDao {
    /** Emits all bank cards in creation order. */
    @Query("SELECT * FROM card_accounts ORDER BY id ASC")
    fun observeAll(): Flow<List<CardAccount>>

    /** One-shot read of all bank cards. */
    @Query("SELECT * FROM card_accounts ORDER BY id ASC")
    suspend fun getAll(): List<CardAccount>

    /** Inserts or updates a bank card. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(card: CardAccount): Long

    /** Inserts many bank cards (used by import). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(cards: List<CardAccount>)

    /** Deletes a bank card. */
    @Delete
    suspend fun delete(card: CardAccount)

    /** Removes all bank cards. */
    @Query("DELETE FROM card_accounts")
    suspend fun deleteAll()
}

/** Data access for monthly [CardBudget] entries. */
@Dao
interface CardBudgetDao {
    /** Emits all monthly card budgets. */
    @Query("SELECT * FROM card_budgets ORDER BY yearMonth DESC, cardId ASC")
    fun observeAll(): Flow<List<CardBudget>>

    /** One-shot read of all monthly card budgets. */
    @Query("SELECT * FROM card_budgets")
    suspend fun getAll(): List<CardBudget>

    /** Inserts or replaces a monthly card budget. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: CardBudget)

    /** Inserts many monthly card budgets (used by import). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(budgets: List<CardBudget>)

    /** Deletes the budget for [cardId] in [yearMonth] only. */
    @Query("DELETE FROM card_budgets WHERE cardId = :cardId AND yearMonth = :yearMonth")
    suspend fun deleteByCardAndMonth(cardId: Long, yearMonth: String)

    /** Deletes all monthly budgets for [cardId]. */
    @Query("DELETE FROM card_budgets WHERE cardId = :cardId")
    suspend fun deleteByCardId(cardId: Long)

    /** Removes all monthly card budgets. */
    @Query("DELETE FROM card_budgets")
    suspend fun deleteAll()
}

/** Data access for [MonthlyCardTotalBudget] global monthly card budgets. */
@Dao
interface MonthlyCardTotalBudgetDao {
    /** Emits all global monthly card budgets. */
    @Query("SELECT * FROM monthly_card_total_budgets ORDER BY yearMonth DESC")
    fun observeAll(): Flow<List<MonthlyCardTotalBudget>>

    /** One-shot read of all global monthly card budgets. */
    @Query("SELECT * FROM monthly_card_total_budgets")
    suspend fun getAll(): List<MonthlyCardTotalBudget>

    /** Inserts or replaces a global monthly card budget. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: MonthlyCardTotalBudget)

    /** Inserts many global monthly card budgets (used by import). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<MonthlyCardTotalBudget>)

    /** Deletes the global monthly card budget for [yearMonth]. */
    @Query("DELETE FROM monthly_card_total_budgets WHERE yearMonth = :yearMonth")
    suspend fun deleteByMonth(yearMonth: String)

    /** Removes all global monthly card budgets. */
    @Query("DELETE FROM monthly_card_total_budgets")
    suspend fun deleteAll()
}

/** Data access for [PlannedExpense] expected future expenses. */
@Dao
interface PlannedExpenseDao {
    /** Emits all planned expenses, dated ones first then undecided. */
    @Query("SELECT * FROM planned_expenses ORDER BY CASE WHEN targetDate IS NULL THEN 1 ELSE 0 END, targetDate ASC, id ASC")
    fun observeAll(): Flow<List<PlannedExpense>>

    /** One-shot read of all planned expenses. */
    @Query("SELECT * FROM planned_expenses ORDER BY id ASC")
    suspend fun getAll(): List<PlannedExpense>

    /** Inserts or updates a planned expense. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PlannedExpense): Long

    /** Inserts many planned expenses (used by import). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<PlannedExpense>)

    /** Deletes a planned expense. */
    @Delete
    suspend fun delete(item: PlannedExpense)

    /** Removes all planned expenses. */
    @Query("DELETE FROM planned_expenses")
    suspend fun deleteAll()
}

/** Data access for [SavingsGoal] piggy banks. */
@Dao
interface SavingsDao {
    /** Emits all savings goals in creation order. */
    @Query("SELECT * FROM savings_goals ORDER BY id ASC")
    fun observeAll(): Flow<List<SavingsGoal>>

    /** One-shot read of all savings goals (used by export). */
    @Query("SELECT * FROM savings_goals ORDER BY id ASC")
    suspend fun getAll(): List<SavingsGoal>

    /** Inserts or updates a savings goal. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(goal: SavingsGoal): Long

    /** Inserts many savings goals (used by import). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(goals: List<SavingsGoal>)

    /** Deletes a savings goal. */
    @Delete
    suspend fun delete(goal: SavingsGoal)

    /** Removes all savings goals. */
    @Query("DELETE FROM savings_goals")
    suspend fun deleteAll()
}

/** Room database holding all app data locally on the device. */
@Database(
    entities = [
        CategoryEntity::class,
        TransactionEntity::class,
        RecurringRule::class,
        CategoryBudget::class,
        SavingsGoal::class,
        CardAccount::class,
        CardBudget::class,
        MonthlyCardTotalBudget::class,
        PlannedExpense::class,
    ],
    version = 12,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    /** DAO for categories. */
    abstract fun categoryDao(): CategoryDao

    /** DAO for transactions. */
    abstract fun transactionDao(): TransactionDao

    /** DAO for recurring rules. */
    abstract fun recurringDao(): RecurringDao

    /** DAO for category budgets. */
    abstract fun budgetDao(): BudgetDao

    /** DAO for savings goals. */
    abstract fun savingsDao(): SavingsDao

    /** DAO for bank cards. */
    abstract fun cardDao(): CardDao

    /** DAO for planned expenses. */
    abstract fun plannedExpenseDao(): PlannedExpenseDao

    /** DAO for monthly card budgets. */
    abstract fun cardBudgetDao(): CardBudgetDao

    /** DAO for global monthly card budgets. */
    abstract fun monthlyCardTotalBudgetDao(): MonthlyCardTotalBudgetDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS category_budgets (category TEXT NOT NULL PRIMARY KEY, limitCents INTEGER NOT NULL)",
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, type TEXT NOT NULL, colorHex INTEGER NOT NULL, builtInKey TEXT, customName TEXT)",
                )
                seedBuiltInCategories(db)

                val caseExpr = buildString {
                    append("CASE category ")
                    Category.entries.forEach { append("WHEN '${it.name}' THEN ${it.stableId} ") }
                    append("ELSE ${Category.OTHER_EXPENSE.stableId} END")
                }

                db.execSQL(
                    "CREATE TABLE transactions_new (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, amountCents INTEGER NOT NULL, type TEXT NOT NULL, categoryId INTEGER NOT NULL, date INTEGER NOT NULL, note TEXT NOT NULL, recurringId INTEGER)",
                )
                db.execSQL(
                    "INSERT INTO transactions_new (id, amountCents, type, categoryId, date, note, recurringId) SELECT id, amountCents, type, $caseExpr, date, note, recurringId FROM transactions",
                )
                db.execSQL("DROP TABLE transactions")
                db.execSQL("ALTER TABLE transactions_new RENAME TO transactions")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_date ON transactions (date)")

                db.execSQL(
                    "CREATE TABLE recurring_rules_new (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, amountCents INTEGER NOT NULL, type TEXT NOT NULL, categoryId INTEGER NOT NULL, note TEXT NOT NULL, frequency TEXT NOT NULL, nextDate INTEGER NOT NULL, endDate INTEGER, active INTEGER NOT NULL)",
                )
                db.execSQL(
                    "INSERT INTO recurring_rules_new (id, amountCents, type, categoryId, note, frequency, nextDate, endDate, active) SELECT id, amountCents, type, $caseExpr, note, frequency, nextDate, endDate, active FROM recurring_rules",
                )
                db.execSQL("DROP TABLE recurring_rules")
                db.execSQL("ALTER TABLE recurring_rules_new RENAME TO recurring_rules")

                db.execSQL(
                    "CREATE TABLE category_budgets_new (categoryId INTEGER NOT NULL PRIMARY KEY, limitCents INTEGER NOT NULL, rollover INTEGER NOT NULL DEFAULT 0, rolloverStartMonth TEXT)",
                )
                db.execSQL(
                    "INSERT INTO category_budgets_new (categoryId, limitCents, rollover, rolloverStartMonth) SELECT $caseExpr, limitCents, 0, NULL FROM category_budgets",
                )
                db.execSQL("DROP TABLE category_budgets")
                db.execSQL("ALTER TABLE category_budgets_new RENAME TO category_budgets")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE category_budgets ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recurring_rules ADD COLUMN activeMonthsMask INTEGER NOT NULL DEFAULT 4095")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS savings_goals (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, targetCents INTEGER NOT NULL, savedCents INTEGER NOT NULL DEFAULT 0, colorHex INTEGER NOT NULL)",
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN receiptPath TEXT")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS card_accounts (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, initialBalanceCents INTEGER NOT NULL DEFAULT 0, monthlyBudgetCents INTEGER NOT NULL DEFAULT 0, colorHex INTEGER NOT NULL DEFAULT -7551512)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS planned_expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, estimatedCents INTEGER NOT NULL, categoryId INTEGER NOT NULL, targetDate INTEGER, paymentMethod TEXT NOT NULL DEFAULT 'CASH', cardId INTEGER)",
                )
                db.execSQL("ALTER TABLE transactions ADD COLUMN paymentMethod TEXT NOT NULL DEFAULT 'CASH'")
                db.execSQL("ALTER TABLE transactions ADD COLUMN cardId INTEGER")
                db.execSQL("ALTER TABLE recurring_rules ADD COLUMN paymentMethod TEXT NOT NULL DEFAULT 'CASH'")
                db.execSQL("ALTER TABLE recurring_rules ADD COLUMN cardId INTEGER")

                // Migrate single-row budgets to monthly envelopes keyed by (categoryId, yearMonth).
                val currentYm = java.time.YearMonth.now().toString()
                db.execSQL(
                    "CREATE TABLE category_budgets_v7 (categoryId INTEGER NOT NULL, yearMonth TEXT NOT NULL, limitCents INTEGER NOT NULL, rollover INTEGER NOT NULL DEFAULT 0, sortOrder INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(categoryId, yearMonth))",
                )
                db.execSQL(
                    "INSERT INTO category_budgets_v7 (categoryId, yearMonth, limitCents, rollover, sortOrder) SELECT categoryId, '$currentYm', limitCents, rollover, sortOrder FROM category_budgets",
                )
                db.execSQL("DROP TABLE category_budgets")
                db.execSQL("ALTER TABLE category_budgets_v7 RENAME TO category_budgets")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE recurring_rules_v8 (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, amountCents INTEGER NOT NULL, type TEXT NOT NULL, categoryId INTEGER NOT NULL, note TEXT NOT NULL, frequency TEXT NOT NULL, nextDate INTEGER, endDate INTEGER, active INTEGER NOT NULL, activeMonthsMask INTEGER NOT NULL DEFAULT 4095, paymentMethod TEXT NOT NULL DEFAULT 'CASH', cardId INTEGER, isEstimated INTEGER NOT NULL DEFAULT 0)",
                )
                db.execSQL(
                    "INSERT INTO recurring_rules_v8 (id, amountCents, type, categoryId, note, frequency, nextDate, endDate, active, activeMonthsMask, paymentMethod, cardId, isEstimated) SELECT id, amountCents, type, categoryId, note, frequency, nextDate, endDate, active, activeMonthsMask, paymentMethod, cardId, 0 FROM recurring_rules",
                )
                db.execSQL("DROP TABLE recurring_rules")
                db.execSQL("ALTER TABLE recurring_rules_v8 RENAME TO recurring_rules")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN plannedExpenseId INTEGER")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val defaultYm = java.time.YearMonth.now().toString()
                db.execSQL("ALTER TABLE planned_expenses ADD COLUMN yearMonth TEXT NOT NULL DEFAULT '$defaultYm'")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS card_budgets (cardId INTEGER NOT NULL, yearMonth TEXT NOT NULL, limitCents INTEGER NOT NULL, PRIMARY KEY(cardId, yearMonth))",
                )
                val defaultYm = java.time.YearMonth.now().toString()
                db.execSQL(
                    "INSERT OR IGNORE INTO card_budgets (cardId, yearMonth, limitCents) SELECT id, '$defaultYm', monthlyBudgetCents FROM card_accounts WHERE monthlyBudgetCents > 0",
                )
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS monthly_card_total_budgets (yearMonth TEXT NOT NULL PRIMARY KEY, limitCents INTEGER NOT NULL)",
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO monthly_card_total_budgets (yearMonth, limitCents) SELECT yearMonth, SUM(limitCents) FROM card_budgets GROUP BY yearMonth HAVING SUM(limitCents) > 0",
                )
            }
        }

        private fun seedBuiltInCategories(db: SupportSQLiteDatabase) {
            Category.entries.forEach { cat ->
                db.execSQL(
                    "INSERT OR IGNORE INTO categories (id, type, colorHex, builtInKey, customName) VALUES (${cat.stableId}, '${cat.type.name}', ${cat.defaultColorHex}, '${cat.name}', NULL)",
                )
            }
        }

        /** Builds the on-device database file `cuentas_casa.db`. */
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "cuentas_casa.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12)
                .addCallback(
                    object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            seedBuiltInCategories(db)
                        }
                    },
                )
                .build()
    }
}
