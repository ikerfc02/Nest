package com.cuentascasa.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cuentascasa.app.R
import com.cuentascasa.app.data.Frequency
import com.cuentascasa.app.data.PaymentMethod
import com.cuentascasa.app.data.RecurringRule
import com.cuentascasa.app.data.TransactionType
import com.cuentascasa.app.domain.Money
import com.cuentascasa.app.ui.MainViewModel
import com.cuentascasa.app.ui.theme.AppColors
import com.cuentascasa.app.ui.theme.Button
import com.cuentascasa.app.ui.theme.CategoryDot
import com.cuentascasa.app.ui.theme.OutlinedButton
import com.cuentascasa.app.ui.theme.categoryLabel
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle

/** List of recurring rules with an on/off switch each. The FAB creates a new rule. */
@Composable
fun RecurringScreen(viewModel: MainViewModel, onAdd: () -> Unit, onEdit: (Long) -> Unit) {
    val rules by viewModel.recurringRules.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val preferDescTitle by viewModel.preferDescriptionTitle.collectAsStateWithLifecycle()
    val catMap = remember(categories) { categories.associateBy { it.id } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Text(
                stringResource(R.string.nav_recurring),
                fontSize = 24.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
            )
            if (rules.isEmpty()) {
                Text(stringResource(R.string.recurring_empty), color = AppColors.Muted)
            } else {
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(rules, key = { it.id }) { rule ->
                        val cat = catMap[rule.categoryId]
                        Card(
                            Modifier.fillMaxWidth().clickable { onEdit(rule.id) },
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CategoryDot(cat)
                                        val catLabel = cat?.let { categoryLabel(it) } ?: ""
                                        val parts = if (preferDescTitle && rule.note.isNotBlank()) {
                                            listOf(rule.note, catLabel)
                                        } else {
                                            listOf(catLabel, rule.note)
                                        }
                                        Text(
                                            parts.filter { it.isNotBlank() }.joinToString(" · "),
                                            Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold, maxLines = 2,
                                        )
                                    }
                                    val nextLocal = rule.nextLocalDate
                                    val subText = if (nextLocal != null && !rule.isEstimated) {
                                        "${stringResource(rule.frequency.labelRes)} · ${stringResource(R.string.recurring_next, formatDate(nextLocal))}"
                                    } else {
                                        "${stringResource(rule.frequency.labelRes)} · ${stringResource(R.string.recurring_estimated_badge)}"
                                    }
                                    Text(subText, style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                                }
                                Text(
                                    Money.format(rule.signedCents),
                                    fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                                    color = amountColor(rule.type), modifier = Modifier.padding(horizontal = 10.dp),
                                )
                                Switch(checked = rule.active, onCheckedChange = { viewModel.saveRule(rule.copy(active = it)) })
                            }
                        }
                    }
                    item { Box(Modifier.padding(44.dp)) }
                }
            }
        }
        AddFab(onAdd, Modifier.align(Alignment.BottomEnd).padding(20.dp))
    }
}

/**
 * Form to create ([ruleId] == null) or edit a recurring rule.
 * The date field is the first (or next) occurrence; past dates are generated immediately on save.
 */
@Composable
fun RecurringEditScreen(viewModel: MainViewModel, ruleId: Long?, onDone: () -> Unit) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val budgets by viewModel.budgets.collectAsStateWithLifecycle()
    val cards by viewModel.cards.collectAsStateWithLifecycle()
    val form = remember { EntryFormState() }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CARD) }
    var cardId by remember { mutableStateOf<Long?>(null) }
    var frequency by remember { mutableStateOf(Frequency.MONTHLY) }
    var hasDate by remember { mutableStateOf(true) }
    var isEstimated by remember { mutableStateOf(false) }
    var endDate by remember { mutableStateOf<LocalDate?>(null) }
    var activeMonthsMask by remember { mutableIntStateOf(RecurringRule.ALL_MONTHS_MASK) }
    var existing by remember { mutableStateOf<RecurringRule?>(null) }
    var showError by remember { mutableStateOf(false) }
    var createOrAddEnvelope by remember { mutableStateOf(false) }
    var userTouchedEnvelopeSwitch by remember { mutableStateOf(false) }

    val currentYearMonth = remember { YearMonth.now().toString() }
    val existingBudget = budgets.firstOrNull { it.categoryId == form.categoryId && it.yearMonth == currentYearMonth }

    LaunchedEffect(ruleId, form.type, frequency, paymentMethod, existingBudget) {
        if (ruleId == null && !userTouchedEnvelopeSwitch) {
            createOrAddEnvelope = form.type == TransactionType.EXPENSE &&
                paymentMethod == PaymentMethod.CASH &&
                frequency == Frequency.MONTHLY &&
                existingBudget == null
        }
        if (paymentMethod != PaymentMethod.CASH) {
            createOrAddEnvelope = false
        }
    }

    LaunchedEffect(ruleId, categories) {
        if (ruleId != null && existing == null) {
            viewModel.getRule(ruleId)?.let {
                existing = it
                form.type = it.type
                form.categoryId = it.categoryId
                form.amountText = Money.toInputText(it.amountCents)
                form.note = it.note
                it.nextLocalDate?.let { d -> form.date = d }
                hasDate = it.nextDate != null
                isEstimated = it.isEstimated
                frequency = it.frequency
                endDate = it.endDate?.let { day -> LocalDate.ofEpochDay(day) }
                activeMonthsMask = it.activeMonthsMask
                paymentMethod = it.paymentMethod
                cardId = it.cardId
            }
        }
    }
    LaunchedEffect(cards, paymentMethod) {
        if (paymentMethod == PaymentMethod.CARD && cardId == null && cards.isNotEmpty()) {
            cardId = cards.first().id
        }
    }

    EditScaffold(
        title = stringResource(if (ruleId == null) R.string.title_new_recurring else R.string.title_edit_recurring),
        onBack = onDone,
    ) {
        EntryFormFields(
            form,
            categories,
            dateLabel = stringResource(R.string.field_first_date),
            amountError = showError,
            showDateField = hasDate,
        )
        OutlinedButton(
            onClick = {
                hasDate = !hasDate
                if (!hasDate) isEstimated = true
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(if (hasDate) R.string.forecast_remove_date else R.string.forecast_add_optional_date))
        }
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.recurring_estimated_label), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.recurring_estimated_hint), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                }
                Switch(checked = isEstimated, onCheckedChange = { isEstimated = it })
            }
        }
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
        DropdownField(
            label = stringResource(R.string.field_frequency),
            selectedText = stringResource(frequency.labelRes),
            options = Frequency.entries.map { it to stringResource(it.labelRes) },
            onSelect = { frequency = it },
        )
        ActiveMonthsSelector(
            mask = activeMonthsMask,
            onToggle = { monthNumber ->
                val bit = 1 shl (monthNumber - 1)
                val next = activeMonthsMask xor bit
                // Keep at least one active month selected.
                if (next != 0) activeMonthsMask = next
            },
        )
        val end = endDate
        if (end == null) {
            OutlinedButton(onClick = { endDate = form.date.plusYears(1) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.field_set_end_date))
            }
        } else {
            DateField(label = stringResource(R.string.field_end_date), date = end, onDateSelected = { endDate = it })
            OutlinedButton(onClick = { endDate = null }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.field_remove_end_date))
            }
        }
        if (form.type == TransactionType.EXPENSE && paymentMethod == PaymentMethod.CASH) {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(
                                if (existingBudget == null) R.string.recurring_envelope_create else R.string.recurring_envelope_add,
                            ),
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            if (existingBudget == null) {
                                stringResource(R.string.recurring_envelope_create_hint)
                            } else {
                                stringResource(R.string.recurring_envelope_add_hint, Money.format(existingBudget.limitCents))
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Muted,
                        )
                    }
                    Switch(
                        checked = createOrAddEnvelope,
                        onCheckedChange = {
                            userTouchedEnvelopeSwitch = true
                            createOrAddEnvelope = it
                        },
                    )
                }
            }
        }
        Button(
            onClick = {
                val cents = Money.parseToCents(form.amountText)
                if (cents == null) {
                    showError = true
                } else {
                    viewModel.saveRule(
                        RecurringRule(
                            id = existing?.id ?: 0L,
                            amountCents = cents,
                            type = form.type,
                            categoryId = form.categoryId,
                            note = form.note.trim(),
                            frequency = frequency,
                            nextDate = if (hasDate) form.date.toEpochDay() else null,
                            endDate = endDate?.toEpochDay(),
                            active = existing?.active ?: true,
                            activeMonthsMask = activeMonthsMask,
                            paymentMethod = paymentMethod,
                            cardId = if (paymentMethod == PaymentMethod.CARD) cardId else null,
                            isEstimated = isEstimated || !hasDate,
                        ),
                    )
                    if (form.type == TransactionType.EXPENSE && paymentMethod == PaymentMethod.CASH && createOrAddEnvelope) {
                        if (existingBudget == null) {
                            viewModel.saveBudget(form.categoryId, cents, yearMonth = currentYearMonth)
                        } else {
                            viewModel.saveBudget(
                                categoryId = form.categoryId,
                                limitCents = existingBudget.limitCents + cents,
                                rollover = existingBudget.rollover,
                                yearMonth = currentYearMonth,
                            )
                        }
                    }
                    onDone()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.action_save)) }
        existing?.let { current ->
            OutlinedButton(
                onClick = { viewModel.deleteRule(current); onDone() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.action_delete)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveMonthsSelector(mask: Int, onToggle: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.field_active_months), style = MaterialTheme.typography.labelMedium, color = AppColors.Muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Month.entries.forEach { m ->
                val selected = (mask and (1 shl (m.value - 1))) != 0
                FilterChip(
                    selected = selected,
                    onClick = { onToggle(m.value) },
                    label = { Text(monthName(m, TextStyle.SHORT)) },
                )
            }
        }
    }
}
