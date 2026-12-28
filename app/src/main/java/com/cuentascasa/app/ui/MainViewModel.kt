package com.cuentascasa.app.ui

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.cuentascasa.app.widget.MonthlyBalanceWidget
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cuentascasa.app.CuentasCasaApp
import com.cuentascasa.app.data.CardAccount
import com.cuentascasa.app.data.CategoryEntity
import com.cuentascasa.app.data.CategoryBudget
import com.cuentascasa.app.data.FinanceRepository
import com.cuentascasa.app.data.NotificationPrefs
import com.cuentascasa.app.data.PaymentMethod
import com.cuentascasa.app.data.PlannedExpense
import com.cuentascasa.app.data.ReceiptStorage
import com.cuentascasa.app.data.RecurringRule
import com.cuentascasa.app.data.SavingsGoal
import com.cuentascasa.app.data.TransactionEntity
import com.cuentascasa.app.data.TransactionType
import com.cuentascasa.app.data.backup.BackupCodec
import com.cuentascasa.app.data.cloud.CloudSync
import com.cuentascasa.app.domain.AnnualBreakdown
import com.cuentascasa.app.domain.ExcelTemplateImporter
import com.cuentascasa.app.domain.ForecastCalculator
import com.cuentascasa.app.domain.MonthClosing
import com.cuentascasa.app.domain.MonthForecast
import com.cuentascasa.app.domain.PendingRecurringSummary
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

/** One-off messages the UI shows in a snackbar. */
enum class UiMessage {
    EXPORT_OK,
    EXPORT_FAILED,
    IMPORT_OK,
    IMPORT_FAILED,
    BUDGET_NEAR,
    BUDGET_OVER,
}

/** Result of an import operation shown in a confirmation or error dialog. */
data class ImportFeedback(
    val success: Boolean,
    val transactions: Int = 0,
    val budgets: Int = 0,
    val planned: Int = 0,
    val goals: Int = 0,
    val isJsonBackup: Boolean = false,
)

/**
 * State holder shared by all screens. Exposes the data as [StateFlow]s and
 * forwards user actions to the [FinanceRepository].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: FinanceRepository,
    private val cloudSync: CloudSync,
    private val appContext: Context,
) : ViewModel() {

    /** True when `app/google-services.json` is present and Firebase is active. */
    val isCloudConfigured: Boolean get() = cloudSync.isConfigured

    /** Currently signed-in Firebase user, or null. */
    val currentUser: StateFlow<FirebaseUser?> = cloudSync.currentUser

    /** Active 6-character shared household code, or null for personal workspace. */
    val householdId: StateFlow<String?> = cloudSync.householdId

    private val prefs = NotificationPrefs(appContext)
    private val _preferDescriptionTitle = MutableStateFlow(prefs.preferDescriptionTitle)

    /** Whether list rows (Moves, Fixed, Forecast) prefer the description/note as primary title. */
    val preferDescriptionTitle: StateFlow<Boolean> = _preferDescriptionTitle.asStateFlow()

    /** Updates whether list rows show description or category name as their main title. */
    fun setPreferDescriptionTitle(preferDesc: Boolean) {
        prefs.preferDescriptionTitle = preferDesc
        _preferDescriptionTitle.value = preferDesc
    }

    private val _homeCardOrder = MutableStateFlow(prefs.homeCardOrder)

    /** User-configured order of Home screen cards. */
    val homeCardOrder: StateFlow<List<String>> = _homeCardOrder.asStateFlow()

    /** Moves [cardId] up (-1) or down (+1) in the Home screen card order. */
    fun moveHomeCard(cardId: String, delta: Int) {
        val list = _homeCardOrder.value.toMutableList()
        val idx = list.indexOf(cardId)
        val target = idx + delta
        if (idx < 0 || target !in list.indices) return
        list.removeAt(idx)
        list.add(target, cardId)
        prefs.homeCardOrder = list
        _homeCardOrder.value = list
    }

    /** Restores the default Home screen card order. */
    fun resetHomeCardOrder() {
        val defaults = NotificationPrefs.DEFAULT_HOME_CARD_ORDER
        prefs.homeCardOrder = defaults
        _homeCardOrder.value = defaults
    }

    private val _authError = MutableStateFlow<String?>(null)

    /** Last authentication error message to show in Settings, if any. */
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _month = MutableStateFlow(YearMonth.now())

    /** Month currently shown in the lists and summaries. */
    val month: StateFlow<YearMonth> = _month.asStateFlow()

    private val _selectedYear = MutableStateFlow(LocalDate.now().year)

    /** Year currently shown in the annual breakdown tab. */
    val selectedYear: StateFlow<Int> = _selectedYear.asStateFlow()

    /** All categories (built-in and custom). */
    val categories: StateFlow<List<CategoryEntity>> = repository.categories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Transactions of [month], newest first. */
    val monthTransactions: StateFlow<List<TransactionEntity>> = _month
        .flatMapLatest { repository.observeMonth(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** All transactions (for balance and forecast). */
    val allTransactions: StateFlow<List<TransactionEntity>> = repository.allTransactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** All recurring rules. */
    val recurringRules: StateFlow<List<RecurringRule>> = repository.recurringRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Configured monthly budgets per expense category. */
    val budgets: StateFlow<List<CategoryBudget>> = repository.budgets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** All savings goals ("huchas"). */
    val savingsGoals: StateFlow<List<SavingsGoal>> = repository.savingsGoals
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** All bank cards. */
    val cards: StateFlow<List<CardAccount>> = repository.cards
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** All monthly budgets for bank cards. */
    val cardBudgets: StateFlow<List<com.cuentascasa.app.data.CardBudget>> = repository.cardBudgets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** All global monthly card budgets. */
    val monthlyCardTotalBudgets: StateFlow<List<com.cuentascasa.app.data.MonthlyCardTotalBudget>> =
        repository.monthlyCardTotalBudgets
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** All pending planned expenses. */
    val plannedExpenses: StateFlow<List<PlannedExpense>> = repository.plannedExpenses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Recurring occurrences still pending in the currently selected month. */
    val pendingRecurring: StateFlow<PendingRecurringSummary> = combine(recurringRules, _month) { rules, m ->
        val today = LocalDate.now()
        if (m == YearMonth.from(today)) {
            ForecastCalculator.pendingRecurringInMonth(rules, today, m)
        } else {
            PendingRecurringSummary(emptyList(), 0L)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PendingRecurringSummary(emptyList(), 0L))

    /** Balance projection for the next months, recomputed when data changes. */
    val forecast: StateFlow<List<MonthForecast>> = combine(allTransactions, recurringRules) { all, rules ->
        ForecastCalculator.forecast(all, rules, LocalDate.now())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Month-by-month closing summaries (newest first). */
    val closings: StateFlow<List<MonthClosing>> = combine(allTransactions, budgets) { all, b ->
        ForecastCalculator.closings(all, b, LocalDate.now())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 12-month category-by-month breakdown for [selectedYear]. */
    val annualBreakdown: StateFlow<AnnualBreakdown> = combine(allTransactions, _selectedYear) { all, year ->
        ForecastCalculator.annualBreakdown(all, year)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        AnnualBreakdown(LocalDate.now().year, 0L, 0L, List(12) { 0L }, emptyList()),
    )

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 4)

    /** Stream of one-off messages (export/import results). */
    val messages: SharedFlow<UiMessage> = _messages

    private val _importFeedback = MutableStateFlow<ImportFeedback?>(null)

    /** Structured result of the latest file/template import for dialog display. */
    val importFeedback: StateFlow<ImportFeedback?> = _importFeedback.asStateFlow()

    /** Dismisses the import confirmation/error dialog. */
    fun clearImportFeedback() {
        _importFeedback.value = null
    }

    init {
        // Create the transactions of recurring rules that became due since the last run.
        viewModelScope.launch {
            val created = repository.processDueRecurring(LocalDate.now())
            MonthlyBalanceWidget.requestUpdate(appContext)
            if (created > 0) pushToCloud()
        }
        viewModelScope.launch {
            cloudSync.currentUser.collect { user ->
                if (user != null) {
                    cloudSync.startListening(
                        uid = user.uid,
                        onRemoteData = { remote ->
                            viewModelScope.launch {
                                repository.restoreBackup(remote)
                                MonthlyBalanceWidget.requestUpdate(appContext)
                            }
                        },
                        onCloudEmpty = { pushToCloud() },
                    )
                } else {
                    cloudSync.stopListening()
                }
            }
        }
    }

    private fun pushToCloud() {
        if (!cloudSync.isConfigured || cloudSync.currentUser.value == null) return
        viewModelScope.launch {
            runCatching { cloudSync.push(repository.createBackup()) }
        }
    }

    /** Signs in to Firebase Auth with email and password. */
    fun signInCloud(email: String, password: String) {
        viewModelScope.launch {
            _authError.value = null
            runCatching { cloudSync.signIn(email, password) }
                .onFailure { _authError.value = it.localizedMessage ?: "Auth error" }
        }
    }

    /** Signs in to Firebase Auth using a Google ID token. */
    fun signInWithGoogleToken(idToken: String) {
        viewModelScope.launch {
            _authError.value = null
            runCatching { cloudSync.signInWithGoogleToken(idToken) }
                .onFailure { _authError.value = it.localizedMessage ?: "Google Sign-In error" }
        }
    }

    /** Reports an authentication error from the UI (e.g. Google Sign-In intent failure). */
    fun setAuthError(message: String) {
        _authError.value = message
    }

    /** Registers a new Firebase Auth account with email and password. */
    fun registerCloud(email: String, password: String) {
        viewModelScope.launch {
            _authError.value = null
            runCatching { cloudSync.register(email, password) }
                .onFailure { _authError.value = it.localizedMessage ?: "Auth error" }
        }
    }

    /** Signs out of Firebase Auth (local Room data remains intact). */
    fun signOutCloud() {
        _authError.value = null
        cloudSync.signOut()
    }

    /** Manually pushes the local database snapshot to Firestore. */
    fun syncNow() = pushToCloud()

    /** Creates a shared household with a 6-character invite code using current local data. */
    fun createHousehold() {
        viewModelScope.launch {
            _authError.value = null
            runCatching { cloudSync.createHousehold(repository.createBackup()) }
                .onFailure { _authError.value = it.localizedMessage ?: "Error" }
        }
    }

    /** Joins an existing shared household by its 6-character [code]. */
    fun joinHousehold(code: String) {
        viewModelScope.launch {
            _authError.value = null
            runCatching { cloudSync.joinHousehold(code) }
                .onFailure { _authError.value = it.localizedMessage ?: "Code not found" }
        }
    }

    /** Leaves the shared household and returns to the user's personal workspace. */
    fun leaveHousehold() {
        viewModelScope.launch {
            _authError.value = null
            runCatching { cloudSync.leaveHousehold() }
        }
    }

    /** Moves the visible month by [delta] months (negative = past). */
    fun changeMonth(delta: Long) {
        _month.value = _month.value.plusMonths(delta)
    }

    /** Moves the visible annual breakdown year by [delta] years. */
    fun changeYear(delta: Int) {
        _selectedYear.value = _selectedYear.value + delta
    }

    /** Creates or updates a category. */
    fun saveCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repository.saveCategory(category)
            pushToCloud()
        }
    }

    /** Deletes a category, reassigning its items to the fallback "Other" category. */
    fun deleteCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repository.deleteCategory(category)
            pushToCloud()
        }
    }

    /** Loads a transaction for the edit form. */
    suspend fun getTransaction(id: Long): TransactionEntity? = repository.getTransaction(id)

    /** Saves (insert or update) a transaction and checks if its category envelope is near or over limit. */
    fun saveTransaction(transaction: TransactionEntity) {
        viewModelScope.launch {
            repository.saveTransaction(transaction)
            MonthlyBalanceWidget.requestUpdate(appContext)
            checkBudgetAlert(transaction)
            pushToCloud()
        }
    }

    private fun checkBudgetAlert(transaction: TransactionEntity) {
        if (transaction.type != TransactionType.EXPENSE) return
        val currentMonth = YearMonth.now()
        if (YearMonth.from(transaction.localDate) != currentMonth) return
        val ym = currentMonth.toString()
        val allBudgets = budgets.value
        val budget = allBudgets.firstOrNull { it.categoryId == transaction.categoryId && it.yearMonth == ym } ?: return
        val all = allTransactions.value
        val carryOver = ForecastCalculator.budgetCarryOverCents(transaction.categoryId, allBudgets, all, currentMonth)
        val effectiveLimit = budget.limitCents + carryOver
        if (effectiveLimit <= 0L) return

        // Sum existing month expenses for this category, accounting for insert vs update.
        val existingMonthTotal = all
            .filter {
                it.type == TransactionType.EXPENSE &&
                    it.categoryId == transaction.categoryId &&
                    YearMonth.from(it.localDate) == currentMonth &&
                    it.id != transaction.id
            }
            .sumOf { it.amountCents }
        val newTotal = existingMonthTotal + transaction.amountCents
        when {
            newTotal > effectiveLimit -> _messages.tryEmit(UiMessage.BUDGET_OVER)
            newTotal * 100 >= effectiveLimit * 85 -> _messages.tryEmit(UiMessage.BUDGET_NEAR)
        }
    }

    /** Deletes a transaction and any attached receipt file. */
    fun deleteTransaction(transaction: TransactionEntity) {
        viewModelScope.launch {
            ReceiptStorage.delete(transaction.receiptPath)
            repository.deleteTransaction(transaction)
            MonthlyBalanceWidget.requestUpdate(appContext)
            pushToCloud()
        }
    }

    /** Loads a recurring rule for the edit form. */
    suspend fun getRule(id: Long): RecurringRule? = repository.getRule(id)

    /** Saves (insert or update) a rule, then generates any occurrence already due. */
    fun saveRule(rule: RecurringRule) {
        viewModelScope.launch {
            repository.saveRule(rule)
            repository.processDueRecurring(LocalDate.now())
            MonthlyBalanceWidget.requestUpdate(appContext)
            pushToCloud()
        }
    }

    /** Deletes a rule; transactions it already generated are kept. */
    fun deleteRule(rule: RecurringRule) {
        viewModelScope.launch {
            repository.deleteRule(rule)
            MonthlyBalanceWidget.requestUpdate(appContext)
            pushToCloud()
        }
    }

    /** Saves or updates the monthly envelope budget for [categoryId] in [yearMonth]. */
    fun saveBudget(
        categoryId: Long,
        limitCents: Long,
        rollover: Boolean = false,
        yearMonth: String = _month.value.toString(),
    ) {
        viewModelScope.launch {
            repository.saveBudget(categoryId, yearMonth, limitCents, rollover)
            MonthlyBalanceWidget.requestUpdate(appContext)
            pushToCloud()
        }
    }

    /** Removes the monthly envelope budget for [categoryId] in [yearMonth]. */
    fun deleteBudget(categoryId: Long, yearMonth: String = _month.value.toString()) {
        viewModelScope.launch {
            repository.deleteBudget(categoryId, yearMonth)
            MonthlyBalanceWidget.requestUpdate(appContext)
            pushToCloud()
        }
    }

    /** Copies all envelopes from the previous month into [targetMonth]. */
    fun copyBudgetsFromPrevious(targetMonth: YearMonth = _month.value) {
        viewModelScope.launch {
            val copied = repository.copyBudgets(targetMonth.minusMonths(1).toString(), targetMonth.toString())
            if (copied > 0) {
                MonthlyBalanceWidget.requestUpdate(appContext)
                pushToCloud()
            }
        }
    }

    /** Moves an envelope one position earlier ([delta] = -1) or later ([delta] = +1) within [yearMonth]. */
    fun moveBudget(categoryId: Long, delta: Int, yearMonth: String = _month.value.toString()) {
        val currentIds = budgets.value.filter { it.yearMonth == yearMonth }.map { it.categoryId }.toMutableList()
        val index = currentIds.indexOf(categoryId)
        val target = index + delta
        if (index < 0 || target !in currentIds.indices) return
        val item = currentIds.removeAt(index)
        currentIds.add(target, item)
        viewModelScope.launch {
            repository.reorderBudgets(yearMonth, currentIds)
            pushToCloud()
        }
    }

    /** Creates or updates a bank card. */
    fun saveCard(card: CardAccount) {
        viewModelScope.launch {
            repository.saveCard(card)
            pushToCloud()
        }
    }

    /** Saves a bank card and its monthly budget for [yearMonth]. */
    fun saveCardWithMonthBudget(card: CardAccount, yearMonth: String, limitCents: Long) {
        viewModelScope.launch {
            repository.saveCardWithMonthBudget(card, yearMonth, limitCents)
            pushToCloud()
        }
    }

    /** Saves or clears the global monthly card budget for [yearMonth]. */
    fun saveMonthlyCardTotalBudget(yearMonth: String, limitCents: Long) {
        viewModelScope.launch {
            repository.saveMonthlyCardTotalBudget(yearMonth, limitCents)
            pushToCloud()
        }
    }

    /** Deletes only the card budget for [yearMonth], keeping the card and other months intact. */
    fun deleteCardBudget(cardId: Long, yearMonth: String) {
        viewModelScope.launch {
            repository.deleteCardBudget(cardId, yearMonth)
            pushToCloud()
        }
    }

    /** Copies card budgets from the previous month into [targetMonth]. */
    fun copyCardBudgetsFromPrevious(targetMonth: YearMonth) {
        viewModelScope.launch {
            val copied = repository.copyCardBudgetsFromPrevious(targetMonth)
            if (copied > 0) pushToCloud()
        }
    }

    /** Deletes a bank card. */
    fun deleteCard(card: CardAccount) {
        viewModelScope.launch {
            repository.deleteCard(card)
            pushToCloud()
        }
    }

    /** Creates or updates a planned expense. */
    fun savePlannedExpense(item: PlannedExpense) {
        viewModelScope.launch {
            repository.savePlannedExpense(item)
            pushToCloud()
        }
    }

    /** Dismisses a planned expense without creating a transaction. */
    fun dismissPlannedExpense(item: PlannedExpense) {
        viewModelScope.launch {
            repository.deletePlannedExpense(item)
            pushToCloud()
        }
    }

    /** Copies planned expenses from the previous month into [targetMonth]. */
    fun copyPlannedFromPrevious(targetMonth: YearMonth) {
        viewModelScope.launch {
            val copied = repository.copyPlannedFromPrevious(targetMonth)
            if (copied > 0) pushToCloud()
        }
    }

    /** Confirms a planned expense with its exact [exactCents] and [date], turning it into a real transaction. */
    fun confirmPlannedExpense(
        item: PlannedExpense,
        exactCents: Long,
        date: LocalDate,
        paymentMethod: PaymentMethod,
        cardId: Long?,
    ) {
        viewModelScope.launch {
            repository.confirmPlannedExpense(item, exactCents, date, paymentMethod, cardId)
            MonthlyBalanceWidget.requestUpdate(appContext)
            pushToCloud()
        }
    }

    /** Imports transactions, budgets, planned expenses, and savings goals from an Excel / Google Sheets template. */
    fun importTemplateText(rawText: String, categoryLookup: Map<String, Long>) {
        viewModelScope.launch {
            val parsed = ExcelTemplateImporter.parseFull(rawText)
            if (parsed.isEmpty) {
                _importFeedback.value = ImportFeedback(success = false)
                _messages.emit(UiMessage.IMPORT_FAILED)
                return@launch
            }
            val lookup = categoryLookup.toMutableMap()
            val palette = longArrayOf(0xFFB79CEDL, 0xFFF4A28CL, 0xFFE9C46AL, 0xFF8FBF9FL, 0xFF8CC5E8L, 0xFFE5A4B4L)
            var colorIdx = 0

            suspend fun resolveOrCreateCategory(name: String, type: TransactionType): Long {
                val key = name.trim().lowercase()
                if (key.isEmpty()) return ExcelTemplateImporter.findCategoryId("", type, lookup)
                lookup[key]?.let { return it }
                lookup.entries.firstOrNull { it.key.contains(key) || key.contains(it.key) }?.let { return it.value }
                val newId = repository.saveCategory(
                    CategoryEntity(
                        type = type,
                        colorHex = palette[colorIdx++ % palette.size],
                        customName = name.trim(),
                    ),
                )
                lookup[key] = newId
                return newId
            }

            parsed.transactions.forEach { t ->
                val catId = resolveOrCreateCategory(t.categoryName, t.type)
                repository.saveTransaction(
                    TransactionEntity(
                        amountCents = t.amountCents,
                        type = t.type,
                        categoryId = catId,
                        date = t.dateEpochDay,
                        note = t.note,
                        paymentMethod = t.paymentMethod,
                    ),
                )
            }
            parsed.budgets.forEach { b ->
                val catId = resolveOrCreateCategory(b.categoryName, TransactionType.EXPENSE)
                repository.saveBudget(categoryId = catId, yearMonth = b.yearMonth, limitCents = b.limitCents, rollover = false)
            }
            parsed.plannedExpenses.forEach { p ->
                val catId = resolveOrCreateCategory(p.categoryName, TransactionType.EXPENSE)
                repository.savePlannedExpense(
                    PlannedExpense(
                        title = p.title,
                        estimatedCents = p.estimatedCents,
                        categoryId = catId,
                        targetDate = p.targetDateEpochDay,
                        paymentMethod = PaymentMethod.CARD,
                        yearMonth = p.targetDateEpochDay?.let { YearMonth.from(LocalDate.ofEpochDay(it)).toString() }
                            ?: YearMonth.now().toString(),
                    ),
                )
            }
            parsed.savingsGoals.forEach { g ->
                repository.saveSavingsGoal(
                    SavingsGoal(
                        name = g.name,
                        targetCents = g.targetCents,
                        savedCents = g.savedCents,
                        colorHex = palette[colorIdx++ % palette.size],
                    ),
                )
            }

            MonthlyBalanceWidget.requestUpdate(appContext)
            pushToCloud()
            _importFeedback.value = ImportFeedback(
                success = true,
                transactions = parsed.transactions.size,
                budgets = parsed.budgets.size,
                planned = parsed.plannedExpenses.size,
                goals = parsed.savingsGoals.size,
            )
            _messages.emit(UiMessage.IMPORT_OK)
        }
    }

    /** Creates or updates a savings goal ("hucha"). */
    fun saveSavingsGoal(goal: SavingsGoal) {
        viewModelScope.launch {
            repository.saveSavingsGoal(goal)
            pushToCloud()
        }
    }

    /** Deposits (+[deltaCents]) or withdraws (-[deltaCents]) from a savings goal. */
    fun adjustSavingsGoal(goal: SavingsGoal, deltaCents: Long) {
        viewModelScope.launch {
            repository.adjustSavingsGoal(goal, deltaCents)
            pushToCloud()
        }
    }

    /** Deletes a savings goal. */
    fun deleteSavingsGoal(goal: SavingsGoal) {
        viewModelScope.launch {
            repository.deleteSavingsGoal(goal)
            pushToCloud()
        }
    }

    /** Writes a CSV export of all transactions to [uri]. */
    fun exportCsv(uri: Uri, resolver: ContentResolver, categoryNames: Map<Long, String>) {
        viewModelScope.launch {
            val ok = runCatching {
                val csv = repository.createCsv(categoryNames)
                withContext(Dispatchers.IO) {
                    val stream = resolver.openOutputStream(uri, "wt") ?: error("Cannot open $uri")
                    stream.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                }
            }.isSuccess
            _messages.emit(if (ok) UiMessage.EXPORT_OK else UiMessage.EXPORT_FAILED)
        }
    }

    /** Writes a JSON backup of all data to [uri] (chosen by the user via the system file picker). */
    fun exportBackup(uri: Uri, resolver: ContentResolver) {
        viewModelScope.launch {
            val ok = runCatching {
                val text = BackupCodec.encode(repository.createBackup())
                withContext(Dispatchers.IO) {
                    val stream = resolver.openOutputStream(uri, "wt") ?: error("Cannot open $uri")
                    stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
            }.isSuccess
            _messages.emit(if (ok) UiMessage.EXPORT_OK else UiMessage.EXPORT_FAILED)
        }
    }

    /** Reads a JSON backup from [uri] and replaces all current data with it. */
    fun importBackup(uri: Uri, resolver: ContentResolver) {
        viewModelScope.launch {
            val ok = runCatching {
                val text = withContext(Dispatchers.IO) {
                    val stream = resolver.openInputStream(uri) ?: error("Cannot open $uri")
                    stream.use { String(it.readBytes(), Charsets.UTF_8) }
                }
                repository.restoreBackup(BackupCodec.decode(text))
                MonthlyBalanceWidget.requestUpdate(appContext)
                pushToCloud()
            }.isSuccess
            _importFeedback.value = ImportFeedback(success = ok, isJsonBackup = true)
            _messages.emit(if (ok) UiMessage.IMPORT_OK else UiMessage.IMPORT_FAILED)
        }
    }

    companion object {
        /** Factory that injects the repository owned by [CuentasCasaApp]. */
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as CuentasCasaApp
                MainViewModel(app.repository, app.cloudSync, app.applicationContext)
            }
        }
    }
}
