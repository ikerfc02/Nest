package com.cuentascasa.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cuentascasa.app.R
import com.cuentascasa.app.data.CardAccount
import com.cuentascasa.app.data.Category
import com.cuentascasa.app.data.CategoryEntity
import com.cuentascasa.app.data.PaymentMethod
import com.cuentascasa.app.data.PlannedExpense
import com.cuentascasa.app.data.TransactionType
import com.cuentascasa.app.domain.ForecastCalculator
import com.cuentascasa.app.domain.Money
import com.cuentascasa.app.ui.MainViewModel
import com.cuentascasa.app.ui.theme.AppColors
import com.cuentascasa.app.ui.theme.CategoryDot
import com.cuentascasa.app.ui.theme.OutlinedButton
import com.cuentascasa.app.ui.theme.categoryLabel
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

/**
 * Forecast ("Previsión") screen:
 * - Expected vs Actual comparison for the selected month (envelopes + cards vs real spending).
 * - Planned expenses ("gastos previstos") with optional date, confirm-with-exact-amount, or dismiss.
 * - 6-month balance projection.
 */
@Composable
fun ForecastScreen(viewModel: MainViewModel) {
    val selectedMonth by viewModel.month.collectAsStateWithLifecycle()
    val all by viewModel.allTransactions.collectAsStateWithLifecycle()
    val budgets by viewModel.budgets.collectAsStateWithLifecycle()
    val cards by viewModel.cards.collectAsStateWithLifecycle()
    val cardBudgets by viewModel.cardBudgets.collectAsStateWithLifecycle()
    val monthlyCardTotalBudgets by viewModel.monthlyCardTotalBudgets.collectAsStateWithLifecycle()
    val planned by viewModel.plannedExpenses.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val forecast by viewModel.forecast.collectAsStateWithLifecycle()
    val preferDescTitle by viewModel.preferDescriptionTitle.collectAsStateWithLifecycle()

    val catMap = remember(categories) { categories.associateBy { it.id } }
    val monthKey = selectedMonth.toString()
    val prevMonthKey = selectedMonth.minusMonths(1).toString()
    val monthPlanned = remember(planned, monthKey) { planned.filter { it.yearMonth == monthKey } }
    val hasPrevPlanned = remember(planned, prevMonthKey) { planned.any { it.yearMonth == prevMonthKey } }
    val monthBudgets = budgets.filter { it.yearMonth == monthKey }
    val monthItems = all.filter { YearMonth.from(it.localDate) == selectedMonth }
    val summary = ForecastCalculator.summarize(monthItems)

    val expectedCash = monthBudgets.sumOf {
        it.limitCents + ForecastCalculator.budgetCarryOverCents(it.categoryId, budgets, all, selectedMonth)
    }
    val expectedCards = remember(cardBudgets, monthlyCardTotalBudgets, monthKey) {
        val global = monthlyCardTotalBudgets.firstOrNull { it.yearMonth == monthKey }?.limitCents ?: 0L
        if (global > 0L) global else cardBudgets.filter { it.yearMonth == monthKey }.sumOf { it.limitCents }
    }
    val expectedTotal = expectedCash + expectedCards
    val plannedTotal = monthPlanned.sumOf { it.estimatedCents }

    var showNewPlanned by remember { mutableStateOf(false) }
    var editingPlanned by remember { mutableStateOf<PlannedExpense?>(null) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.nav_forecast),
                    fontSize = 24.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                )
            }

            // Expected vs Spent comparison
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.forecast_expected_vs_spent, monthName(selectedMonth.month)),
                            fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(stringResource(R.string.forecast_expected), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                                Text(Money.format(expectedTotal), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = AppColors.Purple)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(stringResource(R.string.forecast_spent), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                                Text(Money.format(summary.expenseCents), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = AppColors.Salmon)
                            }
                        }
                        if (expectedTotal > 0) {
                            val ratio = (summary.expenseCents.toFloat() / expectedTotal).coerceIn(0f, 1f)
                            Box(
                                Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(AppColors.SurfaceHigh),
                            ) {
                                Box(
                                    Modifier.fillMaxWidth(ratio).height(10.dp).clip(RoundedCornerShape(5.dp))
                                        .background(if (summary.expenseCents > expectedTotal) AppColors.Salmon else AppColors.Sage),
                                )
                            }
                        }
                        val plannedActualTotal = monthPlanned.sumOf { p ->
                            all.filter { it.plannedExpenseId == p.id }.sumOf { it.amountCents }
                        }
                        if (plannedTotal > 0 || plannedActualTotal > 0) {
                            Text(
                                stringResource(
                                    R.string.forecast_planned_summary_line,
                                    Money.format(plannedTotal),
                                    Money.format(plannedActualTotal),
                                    Money.format((plannedTotal - plannedActualTotal).coerceAtLeast(0L)),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Mustard,
                            )
                        }
                    }
                }
            }

            // Planned expenses header
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(stringResource(R.string.forecast_planned_title), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Text(stringResource(R.string.forecast_planned_hint), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                }
            }

            if (monthPlanned.isEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.forecast_planned_empty), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                        if (hasPrevPlanned) {
                            OutlinedButton(
                                onClick = { viewModel.copyPlannedFromPrevious(selectedMonth) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.forecast_copy_prev), color = AppColors.Purple)
                            }
                        }
                    }
                }
            } else {
                items(monthPlanned, key = { it.id }) { item ->
                    val cat = catMap[item.categoryId]
                    val linkedTxs = remember(all, item.id) {
                        all.filter { it.plannedExpenseId == item.id }.sortedByDescending { it.date }
                    }
                    val actualSpent = linkedTxs.sumOf { it.amountCents }
                    val remaining = item.estimatedCents - actualSpent
                    val ratio = if (item.estimatedCents > 0) (actualSpent.toFloat() / item.estimatedCents).coerceIn(0f, 1f) else 0f
                    val barColor = if (actualSpent > item.estimatedCents) AppColors.Salmon else AppColors.Purple
                    var expanded by remember(item.id) { mutableStateOf(false) }

                    Card(
                        Modifier.fillMaxWidth().clickable { editingPlanned = item },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    CategoryDot(cat, size = 10.dp)
                                    Column(Modifier.padding(start = 10.dp)) {
                                        val catLabel = cat?.let { categoryLabel(it) } ?: ""
                                        val titleText = if (preferDescTitle || catLabel.isBlank()) item.title else catLabel
                                        val subFirst = if (preferDescTitle || catLabel.isBlank()) catLabel else item.title
                                        Text(titleText, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val meta = buildList {
                                            if (subFirst.isNotBlank()) add(subFirst)
                                            add(item.targetDate?.let { formatDate(LocalDate.ofEpochDay(it)) } ?: stringResource(R.string.forecast_no_date))
                                            add(stringResource(if (item.paymentMethod == PaymentMethod.CASH) R.string.pay_cash else R.string.pay_card))
                                        }.joinToString(" · ")
                                        Text(meta, style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                                    }
                                }
                                Text(
                                    Money.format(item.estimatedCents),
                                    fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = AppColors.Mustard,
                                )
                            }
                            Box(
                                Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(AppColors.SurfaceHigh),
                            ) {
                                Box(Modifier.fillMaxWidth(ratio).height(8.dp).clip(RoundedCornerShape(4.dp)).background(barColor))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text(stringResource(R.string.forecast_estimated_short), style = MaterialTheme.typography.labelSmall, color = AppColors.Muted)
                                    Text(Money.format(item.estimatedCents), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AppColors.Mustard)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(stringResource(R.string.forecast_spent), style = MaterialTheme.typography.labelSmall, color = AppColors.Muted)
                                    Text(Money.format(actualSpent), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = barColor)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(stringResource(if (remaining >= 0) R.string.forecast_remaining_short else R.string.forecast_over_short), style = MaterialTheme.typography.labelSmall, color = AppColors.Muted)
                                    Text(
                                        Money.format(kotlin.math.abs(remaining)),
                                        fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                        color = if (remaining >= 0) AppColors.Sage else AppColors.Salmon,
                                    )
                                }
                            }
                            if (linkedTxs.isNotEmpty()) {
                                TextButton(onClick = { expanded = !expanded }, modifier = Modifier.align(Alignment.End)) {
                                    Text(stringResource(R.string.forecast_linked_count, linkedTxs.size) + if (expanded) " ▾" else " ▸", color = AppColors.Purple)
                                }
                                if (expanded) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        linkedTxs.forEach { tx ->
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(
                                                    "${formatDate(tx.localDate)}${if (tx.note.isNotBlank()) " · ${tx.note}" else ""}",
                                                    style = MaterialTheme.typography.bodySmall, color = AppColors.Muted,
                                                )
                                                Text(Money.format(tx.amountCents), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 6-month outlook
            if (forecast.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.home_forecast_title), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                }
                item {
                    val thisForecast = forecast.first()
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(stringResource(R.string.home_forecast_eom), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                            Text(
                                Money.format(thisForecast.projectedBalanceCents),
                                fontSize = 24.sp, fontWeight = FontWeight.ExtraBold,
                                color = if (thisForecast.projectedBalanceCents >= 0) AppColors.Sage else AppColors.Salmon,
                            )
                            val maxAbs = forecast.maxOf { kotlin.math.abs(it.projectedBalanceCents) }.coerceAtLeast(1L)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                forecast.forEach { item ->
                                    val ratio = (kotlin.math.abs(item.projectedBalanceCents).toFloat() / maxAbs).coerceIn(0.12f, 1f)
                                    val fillColor = if (item.projectedBalanceCents >= 0) AppColors.Sage else AppColors.Salmon
                                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                            Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(10.dp)).background(AppColors.SurfaceHigh),
                                            contentAlignment = Alignment.BottomCenter,
                                        ) {
                                            Box(Modifier.fillMaxWidth().height((72 * ratio).dp).background(fillColor))
                                        }
                                        Text(
                                            monthName(item.month.month, TextStyle.SHORT),
                                            style = MaterialTheme.typography.labelSmall, color = AppColors.Muted,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Box(Modifier.height(76.dp)) }
        }

        AddFab(onClick = { showNewPlanned = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp))
    }

    if (showNewPlanned || editingPlanned != null) {
        PlannedExpenseDialog(
            existing = editingPlanned,
            monthKey = monthKey,
            expenseCategories = categories.filter { it.type == TransactionType.EXPENSE },
            cards = cards,
            onSave = { item ->
                viewModel.savePlannedExpense(item)
                showNewPlanned = false
                editingPlanned = null
            },
            onDelete = editingPlanned?.let { current ->
                { viewModel.dismissPlannedExpense(current); editingPlanned = null }
            },
            onDismiss = { showNewPlanned = false; editingPlanned = null },
        )
    }
}

@Composable
private fun PlannedExpenseDialog(
    existing: PlannedExpense?,
    monthKey: String,
    expenseCategories: List<CategoryEntity>,
    cards: List<CardAccount>,
    onSave: (PlannedExpense) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var title by remember(existing) { mutableStateOf(existing?.title ?: "") }
    var amountText by remember(existing) { mutableStateOf(existing?.let { Money.toInputText(it.estimatedCents) } ?: "") }
    var categoryId by remember(existing) { mutableLongStateOf(existing?.categoryId ?: expenseCategories.firstOrNull()?.id ?: Category.OTHER_EXPENSE.stableId) }
    var targetDate by remember(existing) { mutableStateOf(existing?.targetDate?.let { LocalDate.ofEpochDay(it) }) }
    var paymentMethod by remember(existing) { mutableStateOf(existing?.paymentMethod ?: PaymentMethod.CARD) }
    var cardId by remember(existing) { mutableStateOf(existing?.cardId ?: cards.firstOrNull()?.id) }
    var error by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.forecast_new_title else R.string.forecast_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; error = false },
                    label = { Text(stringResource(R.string.cat_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = Money.filterNumericInput(it); error = false },
                    label = { Text(stringResource(R.string.forecast_estimated_amount)) },
                    suffix = { Text("€") },
                    isError = error,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                val selectedCat = expenseCategories.firstOrNull { it.id == categoryId }
                DropdownField(
                    label = stringResource(R.string.field_category),
                    selectedText = selectedCat?.let { categoryLabel(it) } ?: "",
                    options = expenseCategories.map { it.id to categoryLabel(it) },
                    onSelect = { categoryId = it },
                )
                PaymentMethodSelector(
                    paymentMethod = paymentMethod,
                    cardId = cardId,
                    cards = cards,
                    onMethodChange = { paymentMethod = it },
                    onCardChange = { cardId = it },
                )
                val d = targetDate
                if (d == null) {
                    OutlinedButton(onClick = { targetDate = LocalDate.now().plusDays(7) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.forecast_add_optional_date))
                    }
                } else {
                    DateField(label = stringResource(R.string.field_date), date = d, onDateSelected = { targetDate = it })
                    TextButton(onClick = { targetDate = null }) { Text(stringResource(R.string.forecast_remove_date)) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cents = Money.parseToCents(amountText)
                if (title.isBlank() || cents == null) {
                    error = true
                } else {
                    onSave(
                        PlannedExpense(
                            id = existing?.id ?: 0L,
                            title = title.trim(),
                            estimatedCents = cents,
                            categoryId = categoryId,
                            targetDate = targetDate?.toEpochDay(),
                            paymentMethod = paymentMethod,
                            cardId = if (paymentMethod == PaymentMethod.CARD) cardId else null,
                            yearMonth = existing?.yearMonth ?: monthKey,
                        ),
                    )
                }
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            Row {
                if (existing != null && onDelete != null) {
                    TextButton(onClick = onDelete) { Text(stringResource(R.string.action_delete), color = AppColors.Salmon) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}
