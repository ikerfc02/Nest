package com.cuentascasa.app.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cuentascasa.app.R
import com.cuentascasa.app.data.CardAccount
import com.cuentascasa.app.data.CategoryEntity
import com.cuentascasa.app.data.PaymentMethod
import com.cuentascasa.app.data.ReceiptStorage
import com.cuentascasa.app.data.RecurringRule
import com.cuentascasa.app.data.TransactionEntity
import com.cuentascasa.app.data.TransactionType
import com.cuentascasa.app.domain.Money
import com.cuentascasa.app.ui.MainViewModel
import com.cuentascasa.app.ui.theme.AppColors
import com.cuentascasa.app.ui.theme.Button
import com.cuentascasa.app.ui.theme.CategoryDot
import com.cuentascasa.app.ui.theme.OutlinedButton
import com.cuentascasa.app.ui.theme.categoryLabel
import com.cuentascasa.app.ui.theme.color
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

/** Sage for income, salmon for expense. */
@Composable
fun amountColor(type: TransactionType): Color = type.color

/** Rounded "+" floating action button shared by the list screens. */
@Composable
fun AddFab(onClick: () -> Unit, modifier: Modifier = Modifier) {
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        containerColor = AppColors.Purple,
        contentColor = AppColors.EnvelopeInk,
    ) { Text("+", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold) }
}

/** Date badge shown on the left of a transaction row, e.g. `10` / `DIC`. */
@Composable
fun DateStamp(date: LocalDate) {
    Column(
        Modifier.width(44.dp).clip(RoundedCornerShape(12.dp)).background(AppColors.SurfaceHigh).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(date.dayOfMonth.toString().padStart(2, '0'), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        Text(
            monthName(date.month, TextStyle.SHORT).uppercase(),
            style = MaterialTheme.typography.labelSmall, color = AppColors.Muted,
        )
    }
}

/**
 * Month navigator plus the list of that month's transactions.
 * Tapping a row opens it for editing; the FAB adds a new one.
 */
@Composable
fun TransactionsScreen(viewModel: MainViewModel, onAdd: () -> Unit, onEdit: (Long) -> Unit) {
    val month by viewModel.month.collectAsStateWithLifecycle()
    val items by viewModel.monthTransactions.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val catMap = remember(categories) { categories.associateBy { it.id } }

    var searchQuery by remember { mutableStateOf("") }
    var filterType by remember { mutableStateOf<TransactionType?>(null) }
    var filterCategoryId by remember { mutableStateOf<Long?>(null) }
    var showCategoryMenu by remember { mutableStateOf(false) }

    // Resolve localized names once per composition for search matching.
    val catNames = categories.associate { it.id to categoryLabel(it) }
    val filtered = items.filter { tx ->
        val matchesType = filterType == null || tx.type == filterType
        val matchesCategory = filterCategoryId == null || tx.categoryId == filterCategoryId
        val q = searchQuery.trim()
        val matchesQuery = q.isEmpty() ||
            tx.note.contains(q, ignoreCase = true) ||
            (catNames[tx.categoryId]?.contains(q, ignoreCase = true) == true)
        matchesType && matchesCategory && matchesQuery
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(AppColors.Surface).clickable { viewModel.changeMonth(-1) },
                    contentAlignment = Alignment.Center,
                ) { Text("‹", fontSize = 18.sp, color = AppColors.Muted, fontWeight = FontWeight.Bold) }
                Text("${monthName(month.month)} ${month.year}", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(AppColors.Surface).clickable { viewModel.changeMonth(1) },
                    contentAlignment = Alignment.Center,
                ) { Text("›", fontSize = 18.sp, color = AppColors.Muted, fontWeight = FontWeight.Bold) }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.transactions_search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_cancel))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = filterType == null,
                    onClick = { filterType = null },
                    label = { Text(stringResource(R.string.filter_all)) },
                )
                FilterChip(
                    selected = filterType == TransactionType.EXPENSE,
                    onClick = { filterType = if (filterType == TransactionType.EXPENSE) null else TransactionType.EXPENSE },
                    label = { Text(stringResource(R.string.type_expense)) },
                )
                FilterChip(
                    selected = filterType == TransactionType.INCOME,
                    onClick = { filterType = if (filterType == TransactionType.INCOME) null else TransactionType.INCOME },
                    label = { Text(stringResource(R.string.type_income)) },
                )
                Box {
                    val catLabel = filterCategoryId?.let { catNames[it] } ?: stringResource(R.string.field_category)
                    FilterChip(
                        selected = filterCategoryId != null,
                        onClick = { showCategoryMenu = true },
                        label = { Text(catLabel) },
                    )
                    DropdownMenu(expanded = showCategoryMenu, onDismissRequest = { showCategoryMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.filter_all_categories)) },
                            onClick = { filterCategoryId = null; showCategoryMenu = false },
                        )
                        categories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(catNames[cat.id] ?: "") },
                                onClick = { filterCategoryId = cat.id; showCategoryMenu = false },
                            )
                        }
                    }
                }
            }

            val cards by viewModel.cards.collectAsStateWithLifecycle()
            val recurringRules by viewModel.recurringRules.collectAsStateWithLifecycle()
            val preferDescTitle by viewModel.preferDescriptionTitle.collectAsStateWithLifecycle()
            val estimatedRules = remember(recurringRules, month) {
                recurringRules.filter { it.active && (it.isEstimated || it.nextDate == null) && it.isMonthActive(month.monthValue) }
            }
            var loggingRule by remember { mutableStateOf<RecurringRule?>(null) }

            if (estimatedRules.isNotEmpty()) {
                Text(
                    stringResource(R.string.transactions_estimated_fixed),
                    style = MaterialTheme.typography.labelMedium,
                    color = AppColors.Muted,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    estimatedRules.forEach { rule ->
                        val label = listOf(catNames[rule.categoryId] ?: "", rule.note)
                            .filter { it.isNotBlank() }.joinToString(" · ")
                        FilterChip(
                            selected = false,
                            onClick = { loggingRule = rule },
                            label = { Text("+ $label (~${Money.format(rule.amountCents)})") },
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                val emptyRes = if (items.isEmpty()) R.string.transactions_empty else R.string.transactions_no_matches
                Text(stringResource(emptyRes), Modifier.padding(top = 8.dp), color = AppColors.Muted)
            } else {
                val cardMap = remember(cards) { cards.associateBy { it.id } }
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filtered, key = { it.id }) { tx ->
                        TransactionRow(tx, catMap[tx.categoryId], cardMap[tx.cardId], preferDescTitle, onClick = { onEdit(tx.id) })
                    }
                    item { Box(Modifier.padding(44.dp)) }
                }
            }

            loggingRule?.let { rule ->
                var realAmountText by remember(rule.id) { mutableStateOf(Money.toInputText(rule.amountCents)) }
                var realDate by remember(rule.id) { mutableStateOf(LocalDate.now()) }
                var pm by remember(rule.id) { mutableStateOf(rule.paymentMethod) }
                var cId by remember(rule.id) { mutableStateOf(rule.cardId ?: cards.firstOrNull()?.id) }
                var amtErr by remember(rule.id) { mutableStateOf(false) }
                val ruleTitle = listOf(catNames[rule.categoryId] ?: "", rule.note).filter { it.isNotBlank() }.joinToString(" · ")

                AlertDialog(
                    onDismissRequest = { loggingRule = null },
                    title = { Text(ruleTitle) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = realAmountText,
                                onValueChange = { realAmountText = Money.filterNumericInput(it); amtErr = false },
                                label = { Text(stringResource(R.string.forecast_exact_amount)) },
                                suffix = { Text("€") },
                                isError = amtErr,
                                supportingText = if (amtErr) ({ Text(stringResource(R.string.error_amount)) }) else null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            DateField(label = stringResource(R.string.field_date), date = realDate, onDateSelected = { realDate = it })
                            PaymentMethodSelector(
                                paymentMethod = pm,
                                cardId = cId,
                                cards = cards,
                                onMethodChange = { pm = it },
                                onCardChange = { cId = it },
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val cents = Money.parseToCents(realAmountText)
                            if (cents == null) {
                                amtErr = true
                            } else {
                                viewModel.saveTransaction(
                                    TransactionEntity(
                                        amountCents = cents,
                                        type = rule.type,
                                        categoryId = rule.categoryId,
                                        date = realDate.toEpochDay(),
                                        note = rule.note,
                                        recurringId = rule.id,
                                        paymentMethod = pm,
                                        cardId = if (pm == PaymentMethod.CARD) cId else null,
                                    ),
                                )
                                loggingRule = null
                            }
                        }) { Text(stringResource(R.string.action_save)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { loggingRule = null }) { Text(stringResource(R.string.action_cancel)) }
                    },
                )
            }
        }
        AddFab(onAdd, Modifier.align(Alignment.BottomEnd).padding(20.dp))
    }
}

/** One transaction card: date stamp, category + note + payment method, signed amount. */
@Composable
private fun TransactionRow(
    transaction: TransactionEntity,
    category: CategoryEntity?,
    card: CardAccount?,
    preferDescriptionTitle: Boolean,
    onClick: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DateStamp(transaction.localDate)
            Column(Modifier.weight(1f)) {
                val catLabel = category?.let { categoryLabel(it) } ?: ""
                val useDesc = preferDescriptionTitle && transaction.note.isNotBlank()
                val primaryTitle = if (useDesc) transaction.note else catLabel
                val secondaryText = if (useDesc) catLabel else transaction.note
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryDot(category)
                    Text(
                        primaryTitle,
                        Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold, maxLines = 1,
                    )
                    if (!transaction.receiptPath.isNullOrBlank()) {
                        Text(" 📎", fontSize = 12.sp)
                    }
                }
                val methodLabel = if (transaction.paymentMethod == PaymentMethod.CASH) {
                    "💵 ${stringResource(R.string.payment_cash)}"
                } else {
                    "💳 ${card?.name ?: stringResource(R.string.payment_card)}"
                }
                val subtitle = if (secondaryText.isNotBlank()) "$secondaryText · $methodLabel" else methodLabel
                Text(subtitle, color = AppColors.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            Text(
                Money.format(transaction.signedCents),
                fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                color = amountColor(transaction.type), textAlign = TextAlign.End,
            )
        }
    }
}

/**
 * Form to create ([transactionId] == null) or edit a transaction.
 * When editing, a delete button is shown.
 */
@Composable
fun TransactionEditScreen(viewModel: MainViewModel, transactionId: Long?, onDone: () -> Unit) {
    val context = LocalContext.current
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val allTransactions by viewModel.allTransactions.collectAsStateWithLifecycle()
    val cards by viewModel.cards.collectAsStateWithLifecycle()
    val cardBudgets by viewModel.cardBudgets.collectAsStateWithLifecycle()
    val monthlyCardTotalBudgets by viewModel.monthlyCardTotalBudgets.collectAsStateWithLifecycle()
    val budgets by viewModel.budgets.collectAsStateWithLifecycle()
    val plannedExpenses by viewModel.plannedExpenses.collectAsStateWithLifecycle()
    val form = remember { EntryFormState() }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CARD) }
    var cardId by remember { mutableStateOf<Long?>(null) }
    var plannedExpenseId by remember { mutableStateOf<Long?>(null) }
    var existing by remember { mutableStateOf<TransactionEntity?>(null) }
    var receiptPath by remember { mutableStateOf<String?>(null) }
    var showReceiptViewer by remember { mutableStateOf(false) }
    var showError by remember { mutableStateOf(false) }
    var showMissingEnvelopeDialog by remember { mutableStateOf(false) }
    var newEnvelopeLimitText by remember { mutableStateOf("") }
    var overdraftConfirm by remember { mutableStateOf<Pair<Long, Long>?>(null) }

    fun performSave(cents: Long) {
        val oldPath = existing?.receiptPath
        if (oldPath != null && oldPath != receiptPath) {
            ReceiptStorage.delete(oldPath)
        }
        viewModel.saveTransaction(
            TransactionEntity(
                id = existing?.id ?: 0L,
                amountCents = cents,
                type = form.type,
                categoryId = form.categoryId,
                date = form.date.toEpochDay(),
                note = form.note.trim(),
                recurringId = existing?.recurringId,
                receiptPath = receiptPath,
                paymentMethod = paymentMethod,
                cardId = if (paymentMethod == PaymentMethod.CARD) cardId else null,
                plannedExpenseId = if (form.type == TransactionType.EXPENSE) plannedExpenseId else null,
            ),
        )
        onDone()
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val saved = ReceiptStorage.saveFromUri(context, uri)
            if (saved != null) {
                if (receiptPath != null && receiptPath != existing?.receiptPath) {
                    ReceiptStorage.delete(receiptPath)
                }
                receiptPath = saved
            }
        }
    }

    LaunchedEffect(transactionId, categories) {
        if (transactionId != null && existing == null) {
            viewModel.getTransaction(transactionId)?.let {
                existing = it
                form.type = it.type
                form.categoryId = it.categoryId
                form.amountText = Money.toInputText(it.amountCents)
                form.note = it.note
                form.date = it.localDate
                receiptPath = it.receiptPath
                paymentMethod = it.paymentMethod
                cardId = it.cardId
                plannedExpenseId = it.plannedExpenseId
            }
        }
    }
    LaunchedEffect(cards, paymentMethod) {
        if (paymentMethod == PaymentMethod.CARD && cardId == null && cards.isNotEmpty()) {
            cardId = cards.first().id
        }
    }

    EditScaffold(
        title = stringResource(if (existing == null) R.string.title_new_transaction else R.string.title_edit_transaction),
        onBack = onDone,
    ) {
        EntryFormFields(form, categories, dateLabel = stringResource(R.string.field_date), amountError = showError)
        PaymentMethodSelector(
            paymentMethod = paymentMethod,
            cardId = cardId,
            cards = cards,
            onMethodChange = {
                paymentMethod = it
                if (it == PaymentMethod.CARD && cardId == null) cardId = cards.firstOrNull()?.id
            },
            onCardChange = { cardId = it },
        )
        val dateMonthKey = YearMonth.from(form.date).toString()
        val monthPlanned = plannedExpenses.filter { it.yearMonth == dateMonthKey }
        if (form.type == TransactionType.EXPENSE && monthPlanned.isNotEmpty()) {
            val selectedPlanned = monthPlanned.firstOrNull { it.id == plannedExpenseId }
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.tx_is_planned_label), fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.tx_is_planned_hint), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                        }
                        androidx.compose.material3.Switch(
                            checked = plannedExpenseId != null,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    val first = monthPlanned.first()
                                    plannedExpenseId = first.id
                                    if (existing == null) form.categoryId = first.categoryId
                                } else {
                                    plannedExpenseId = null
                                }
                            },
                        )
                    }
                    if (plannedExpenseId != null) {
                        DropdownField(
                            label = stringResource(R.string.tx_planned_select),
                            selectedText = selectedPlanned?.title ?: "",
                            options = monthPlanned.map { it.id to "${it.title} (${Money.format(it.estimatedCents)})" },
                            onSelect = { id ->
                                plannedExpenseId = id
                                monthPlanned.firstOrNull { it.id == id }?.let { picked ->
                                    if (existing == null) form.categoryId = picked.categoryId
                                }
                            },
                        )
                    }
                }
            }
        }

        // Receipt / invoice photo
        val currentBitmap = remember(receiptPath) {
            receiptPath?.let { path -> runCatching { BitmapFactory.decodeFile(path) }.getOrNull() }
        }
        if (currentBitmap != null) {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Image(
                        bitmap = currentBitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.field_receipt),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp))
                            .clickable { showReceiptViewer = true },
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { imagePicker.launch("image/*") }) {
                            Text(stringResource(R.string.receipt_change))
                        }
                        TextButton(onClick = {
                            if (receiptPath != existing?.receiptPath) ReceiptStorage.delete(receiptPath)
                            receiptPath = null
                        }) {
                            Text(stringResource(R.string.receipt_remove), color = AppColors.Salmon)
                        }
                    }
                }
            }
        } else {
            OutlinedButton(onClick = { imagePicker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.receipt_attach))
            }
        }

        Button(
            onClick = {
                val cents = Money.parseToCents(form.amountText)
                if (cents == null) {
                    showError = true
                } else {
                    val txYm = YearMonth.from(form.date).toString()
                    val hasEnvelope = budgets.any { it.categoryId == form.categoryId && it.yearMonth == txYm }
                    if (form.type == TransactionType.EXPENSE && paymentMethod == PaymentMethod.CASH && !hasEnvelope) {
                        newEnvelopeLimitText = form.amountText
                        showMissingEnvelopeDialog = true
                        return@Button
                    }
                    if (form.type == TransactionType.EXPENSE) {
                        val ymObj = YearMonth.from(form.date)
                        val monthTxs = allTransactions.filter {
                            YearMonth.from(it.localDate) == ymObj && it.id != existing?.id
                        }
                        val availableCents = if (paymentMethod == PaymentMethod.CASH) {
                            val envLimit = budgets.firstOrNull { it.categoryId == form.categoryId && it.yearMonth == txYm }?.limitCents ?: 0L
                            val spentInEnv = monthTxs.filter {
                                it.type == TransactionType.EXPENSE && it.paymentMethod == PaymentMethod.CASH && it.categoryId == form.categoryId
                            }.sumOf { it.amountCents }
                            envLimit - spentInEnv
                        } else {
                            val specificCardBudget = cardId?.let { cid ->
                                cardBudgets.firstOrNull { it.cardId == cid && it.yearMonth == txYm }?.limitCents
                            } ?: 0L
                            val globalCardBudget = monthlyCardTotalBudgets.firstOrNull { it.yearMonth == txYm }?.limitCents ?: 0L
                            val monthCardIncome = monthTxs.filter { it.type == TransactionType.INCOME && it.paymentMethod == PaymentMethod.CARD }.sumOf { it.amountCents }
                            val monthCardSpent = monthTxs.filter { it.type == TransactionType.EXPENSE && it.paymentMethod == PaymentMethod.CARD }.sumOf { it.amountCents }
                            val envSum = budgets.filter { it.yearMonth == txYm }.sumOf { it.limitCents }
                            when {
                                specificCardBudget > 0L && cardId != null -> {
                                    val cSpent = monthTxs.filter { it.type == TransactionType.EXPENSE && it.paymentMethod == PaymentMethod.CARD && it.cardId == cardId }.sumOf { it.amountCents }
                                    specificCardBudget - cSpent
                                }
                                globalCardBudget > 0L -> globalCardBudget - monthCardSpent
                                else -> monthCardIncome - monthCardSpent - envSum
                            }
                        }
                        if (cents > availableCents) {
                            overdraftConfirm = availableCents to (availableCents - cents)
                            return@Button
                        }
                    }
                    performSave(cents)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.action_save)) }

        overdraftConfirm?.let { (availCents, resultingCents) ->
            AlertDialog(
                onDismissRequest = { overdraftConfirm = null },
                title = { Text(stringResource(R.string.insufficient_balance_title)) },
                text = {
                    Text(
                        stringResource(
                            R.string.insufficient_balance_body,
                            Money.format(availCents),
                            Money.format(resultingCents),
                        ),
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val cents = Money.parseToCents(form.amountText) ?: return@TextButton
                        overdraftConfirm = null
                        performSave(cents)
                    }) { Text(stringResource(R.string.action_continue_anyway), color = AppColors.Salmon) }
                },
                dismissButton = {
                    TextButton(onClick = { overdraftConfirm = null }) { Text(stringResource(R.string.action_cancel)) }
                },
            )
        }

        existing?.let { current ->
            OutlinedButton(
                onClick = {
                    existing = null
                    form.date = LocalDate.now()
                    receiptPath = null
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.action_duplicate)) }
            OutlinedButton(
                onClick = { viewModel.deleteTransaction(current); onDone() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.action_delete)) }
        }
    }

    if (showReceiptViewer) {
        val fullBitmap = remember(receiptPath) {
            receiptPath?.let { path -> runCatching { BitmapFactory.decodeFile(path) }.getOrNull() }
        }
        if (fullBitmap != null) {
            AlertDialog(
                onDismissRequest = { showReceiptViewer = false },
                text = {
                    Image(
                        bitmap = fullBitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.field_receipt),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
                    )
                },
                confirmButton = {
                    TextButton(onClick = { showReceiptViewer = false }) { Text(stringResource(R.string.action_ok)) }
                },
            )
        }
    }

    if (showMissingEnvelopeDialog) {
        val txCents = Money.parseToCents(form.amountText) ?: 0L
        val txYm = YearMonth.from(form.date).toString()
        AlertDialog(
            onDismissRequest = { showMissingEnvelopeDialog = false },
            title = { Text(stringResource(R.string.cash_no_envelope_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.cash_no_envelope_body))
                    OutlinedTextField(
                        value = newEnvelopeLimitText,
                        onValueChange = { newEnvelopeLimitText = Money.filterNumericInput(it) },
                        label = { Text(stringResource(R.string.envelope_limit_label)) },
                        suffix = { Text("€") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val limit = Money.parseToCents(newEnvelopeLimitText) ?: return@TextButton
                    viewModel.saveBudget(form.categoryId, limit, rollover = false, yearMonth = txYm)
                    viewModel.saveTransaction(
                        TransactionEntity(
                            id = existing?.id ?: 0L,
                            amountCents = txCents,
                            type = form.type,
                            categoryId = form.categoryId,
                            date = form.date.toEpochDay(),
                            note = form.note.trim(),
                            recurringId = existing?.recurringId,
                            receiptPath = receiptPath,
                            paymentMethod = PaymentMethod.CASH,
                            cardId = null,
                            plannedExpenseId = if (form.type == TransactionType.EXPENSE) plannedExpenseId else null,
                        ),
                    )
                    showMissingEnvelopeDialog = false
                    onDone()
                }) { Text(stringResource(R.string.cash_create_envelope_and_save)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    paymentMethod = PaymentMethod.CARD
                    if (cardId == null) cardId = cards.firstOrNull()?.id
                    showMissingEnvelopeDialog = false
                }) { Text(stringResource(R.string.cash_switch_to_card)) }
            },
        )
    }
}
