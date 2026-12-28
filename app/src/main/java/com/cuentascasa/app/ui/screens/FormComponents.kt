package com.cuentascasa.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cuentascasa.app.R
import com.cuentascasa.app.data.CardAccount
import com.cuentascasa.app.data.Category
import com.cuentascasa.app.data.CategoryEntity
import com.cuentascasa.app.data.PaymentMethod
import com.cuentascasa.app.data.TransactionType
import com.cuentascasa.app.domain.Money
import com.cuentascasa.app.ui.theme.AppColors
import com.cuentascasa.app.ui.theme.CategoryDot
import com.cuentascasa.app.ui.theme.CategoryPalette
import com.cuentascasa.app.ui.theme.OutlinedButton
import com.cuentascasa.app.ui.theme.categoryLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Formats a date using the user's current locale, e.g. `10 dic 2026`. */
fun formatDate(date: LocalDate): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(date)

/**
 * Editable fields shared by the transaction and recurring-rule forms.
 *
 * @param initialType type preselected in the form.
 */
@Stable
class EntryFormState(initialType: TransactionType = TransactionType.EXPENSE) {
    /** Expense or income. */
    var type by mutableStateOf(initialType)

    /** Raw text typed in the amount field. */
    var amountText by mutableStateOf("")

    /** Selected category id; always matches [type]. */
    var categoryId by mutableLongStateOf(Category.defaultFor(initialType).stableId)

    /** Free text note. */
    var note by mutableStateOf("")

    /** Transaction date, or first occurrence date for recurring rules. */
    var date by mutableStateOf(LocalDate.now())

    /** Changes [type] and resets [categoryId] if it no longer matches [categories]. */
    fun changeType(newType: TransactionType, categories: List<CategoryEntity>) {
        type = newType
        val current = categories.firstOrNull { it.id == categoryId }
        if (current == null || current.type != newType) {
            categoryId = categories.firstOrNull { it.type == newType }?.id ?: Category.defaultFor(newType).stableId
        }
    }
}

/** Standard top bar of the edit screens with a back arrow. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.ExtraBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
}

/** Type selector, amount, category, note and date inputs bound to [state]. */
@Composable
fun EntryFormFields(
    state: EntryFormState,
    categories: List<CategoryEntity>,
    dateLabel: String,
    amountError: Boolean,
    showDateField: Boolean = true,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TransactionType.entries.forEach { type ->
            FilterChip(
                selected = state.type == type,
                onClick = { state.changeType(type, categories) },
                label = {
                    Text(stringResource(if (type == TransactionType.EXPENSE) R.string.type_expense else R.string.type_income))
                },
            )
        }
    }
    OutlinedTextField(
        value = state.amountText,
        onValueChange = { state.amountText = Money.filterNumericInput(it) },
        label = { Text(stringResource(R.string.field_amount)) },
        suffix = { Text("€") },
        isError = amountError,
        supportingText = if (amountError) ({ Text(stringResource(R.string.error_amount)) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    val matching = categories.filter { it.type == state.type }
    val selectedCategory = matching.firstOrNull { it.id == state.categoryId } ?: matching.firstOrNull()
    val selectedText = selectedCategory?.let { categoryLabel(it) } ?: ""
    DropdownField(
        label = stringResource(R.string.field_category),
        selectedText = selectedText,
        options = matching.map { it.id to categoryLabel(it) },
        onSelect = { state.categoryId = it },
    )
    OutlinedTextField(
        value = state.note,
        onValueChange = { state.note = it },
        label = { Text(stringResource(R.string.field_note)) },
        modifier = Modifier.fillMaxWidth(),
    )
    if (showDateField) {
        DateField(label = dateLabel, date = state.date, onDateSelected = { state.date = it })
    }
}

/** Selector for Cash vs Card (plus which [CardAccount] when cards exist). */
@Composable
fun PaymentMethodSelector(
    paymentMethod: PaymentMethod,
    cardId: Long?,
    cards: List<CardAccount>,
    onMethodChange: (PaymentMethod) -> Unit,
    onCardChange: (Long?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = paymentMethod == PaymentMethod.CASH,
                onClick = { onMethodChange(PaymentMethod.CASH) },
                label = { Text(stringResource(R.string.pay_cash)) },
            )
            FilterChip(
                selected = paymentMethod == PaymentMethod.CARD,
                onClick = {
                    onMethodChange(PaymentMethod.CARD)
                    if (cardId == null && cards.isNotEmpty()) onCardChange(cards.first().id)
                },
                label = { Text(stringResource(R.string.pay_card)) },
            )
        }
        if (paymentMethod == PaymentMethod.CARD && cards.isNotEmpty()) {
            val selected = cards.firstOrNull { it.id == cardId } ?: cards.first()
            DropdownField(
                label = stringResource(R.string.field_card),
                selectedText = selected.name,
                options = cards.map { it.id to it.name },
                onSelect = { onCardChange(it) },
            )
        }
    }
}

/** Dialog to create ([existing] == null) or edit/delete a [CardAccount]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardEditorDialog(
    existing: CardAccount?,
    showBudgetField: Boolean = true,
    maxBudgetCents: Long? = null,
    onSave: (CardAccount) -> Unit,
    onDelete: ((CardAccount) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var budgetText by remember(existing) {
        mutableStateOf(
            if (existing != null && existing.monthlyBudgetCents > 0) Money.toInputText(existing.monthlyBudgetCents) else "",
        )
    }
    var colorHex by remember(existing) { mutableLongStateOf(existing?.colorHex ?: CategoryPalette[4]) }
    var error by remember { mutableStateOf(false) }
    var budgetError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.card_new_title else R.string.card_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = false },
                    label = { Text(stringResource(R.string.cat_name_label)) },
                    isError = error,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (showBudgetField) {
                    OutlinedTextField(
                        value = budgetText,
                        onValueChange = { budgetText = Money.filterNumericInput(it); budgetError = false },
                        label = { Text(stringResource(R.string.card_monthly_budget)) },
                        suffix = { Text("€") },
                        isError = budgetError,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (maxBudgetCents != null) {
                        Text(
                            text = if (budgetError) {
                                stringResource(R.string.card_exceeds_global, Money.format(maxBudgetCents))
                            } else {
                                stringResource(R.string.card_global_available, Money.format(maxBudgetCents))
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (budgetError) AppColors.Salmon else AppColors.Muted,
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryPalette.forEach { hex ->
                        val selected = hex == colorHex
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(Color(hex))
                                .then(if (selected) Modifier.border(2.5.dp, Color.White, CircleShape) else Modifier)
                                .clickable { colorHex = hex },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val trimmed = name.trim()
                val budgetCents = if (showBudgetField) (Money.parseToCents(budgetText) ?: 0L) else (existing?.monthlyBudgetCents ?: 0L)
                if (trimmed.isEmpty()) {
                    error = true
                } else if (showBudgetField && maxBudgetCents != null && budgetCents > maxBudgetCents) {
                    budgetError = true
                } else {
                    onSave(
                        CardAccount(
                            id = existing?.id ?: 0L,
                            name = trimmed,
                            initialBalanceCents = 0L,
                            monthlyBudgetCents = budgetCents,
                            colorHex = colorHex,
                        ),
                    )
                }
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            Row {
                if (existing != null && onDelete != null) {
                    TextButton(onClick = { onDelete(existing) }) {
                        Text(stringResource(R.string.action_delete), color = AppColors.Salmon)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

private fun parseSignedCentsOrZero(text: String): Long {
    val clean = text.trim()
    val neg = clean.startsWith("-")
    val abs = Money.parseToCents(clean.removePrefix("-").removePrefix("+")) ?: return 0L
    return if (neg) -abs else abs
}

/**
 * Dialog to create ([existing] == null) or edit/delete a [CategoryEntity].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryEditorDialog(
    existing: CategoryEntity?,
    initialType: TransactionType = TransactionType.EXPENSE,
    onSave: (CategoryEntity) -> Unit,
    onDelete: ((CategoryEntity) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val initialName = existing?.let { categoryLabel(it) } ?: ""
    var name by remember(existing) { mutableStateOf(initialName) }
    var type by remember(existing) { mutableStateOf(existing?.type ?: initialType) }
    var colorHex by remember(existing) { mutableLongStateOf(existing?.colorHex ?: CategoryPalette.first()) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (existing == null) R.string.cat_new_title else R.string.cat_edit_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (existing == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TransactionType.entries.forEach { t ->
                            FilterChip(
                                selected = type == t,
                                onClick = { type = t },
                                label = {
                                    Text(stringResource(if (t == TransactionType.EXPENSE) R.string.type_expense else R.string.type_income))
                                },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; showError = false },
                    label = { Text(stringResource(R.string.cat_name_label)) },
                    isError = showError,
                    supportingText = if (showError) ({ Text(stringResource(R.string.cat_name_error)) }) else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.cat_color_label), style = MaterialTheme.typography.labelMedium, color = AppColors.Muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryPalette.forEach { hex ->
                        val selected = hex == colorHex
                        Box(
                            Modifier.size(30.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .then(if (selected) Modifier.border(2.5.dp, Color.White, CircleShape) else Modifier)
                                .clickable { colorHex = hex },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val trimmed = name.trim()
                if (trimmed.isEmpty()) {
                    showError = true
                } else {
                    val updated = if (existing == null) {
                        CategoryEntity(type = type, colorHex = colorHex, customName = trimmed)
                    } else {
                        // Keep builtInKey localization intact if the user didn't change the displayed name.
                        val keepBuiltInName = existing.builtInKey != null && trimmed == initialName && existing.customName == null
                        existing.copy(
                            colorHex = colorHex,
                            customName = if (keepBuiltInName) null else trimmed,
                        )
                    }
                    onSave(updated)
                }
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            Row {
                if (existing != null && !existing.isProtectedFallback && onDelete != null) {
                    TextButton(onClick = { onDelete(existing) }) {
                        Text(stringResource(R.string.action_delete), color = AppColors.Salmon)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

/**
 * Read-only field that opens a dropdown with [options] (value + display text).
 */
@Composable
fun <T> DropdownField(label: String, selectedText: String, options: List<Pair<T, String>>, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: $selectedText", style = MaterialTheme.typography.bodyLarge)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(text = { Text(text) }, onClick = { onSelect(value); expanded = false })
            }
        }
    }
}

/** Button that shows [date] and opens a Material date picker dialog when tapped. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, date: LocalDate, onDateSelected: (LocalDate) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
        Text("$label: ${formatDate(date)}", style = MaterialTheme.typography.bodyLarge)
    }
    if (showPicker) {
        // The picker works with UTC midnight milliseconds.
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        onDateSelected(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    showPicker = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        ) { DatePicker(state = pickerState) }
    }
}
