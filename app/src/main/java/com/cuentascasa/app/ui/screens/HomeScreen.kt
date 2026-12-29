package com.cuentascasa.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cuentascasa.app.R
import com.cuentascasa.app.data.CardAccount
import com.cuentascasa.app.data.CategoryBudget
import com.cuentascasa.app.data.CategoryEntity
import com.cuentascasa.app.data.SavingsGoal
import com.cuentascasa.app.data.TransactionType
import com.cuentascasa.app.domain.ForecastCalculator
import com.cuentascasa.app.domain.Money
import com.cuentascasa.app.domain.PendingRecurringSummary
import com.cuentascasa.app.ui.MainViewModel
import com.cuentascasa.app.ui.theme.AppColors
import com.cuentascasa.app.ui.theme.Button
import com.cuentascasa.app.ui.theme.CategoryPalette
import com.cuentascasa.app.ui.theme.EnvelopeProgressTrack
import com.cuentascasa.app.ui.theme.EnvelopeSurface
import com.cuentascasa.app.ui.theme.MonthDayStrip
import com.cuentascasa.app.ui.theme.OutlinedButton
import com.cuentascasa.app.ui.theme.categoryLabel
import com.cuentascasa.app.ui.theme.color
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Capitalized month name in the current language, e.g. `Diciembre`. */
internal fun monthName(month: Month, style: TextStyle = TextStyle.FULL): String =
    month.getDisplayName(style, Locale.getDefault()).replace(".", "").replaceFirstChar { it.uppercase() }

/** Signed money text with an explicit `+` for positive values. */
private fun signedMoney(cents: Long): String = (if (cents > 0) "+" else "") + Money.format(cents)

/**
 * Home ("Mes"): always starts on day 1 of the selected month.
 *
 * When category budgets ("envelopes") are configured, the master envelope tracks
 * remaining budget against their sum (including any active rollover carry-over).
 * Otherwise it falls back to the general total balance available in the month.
 */
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onAddTransaction: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenForecast: () -> Unit = {},
) {
    val selectedMonth by viewModel.month.collectAsStateWithLifecycle()
    val all by viewModel.allTransactions.collectAsStateWithLifecycle()
    val budgets by viewModel.budgets.collectAsStateWithLifecycle()
    val cards by viewModel.cards.collectAsStateWithLifecycle()
    val cardBudgets by viewModel.cardBudgets.collectAsStateWithLifecycle()
    val monthlyCardTotalBudgets by viewModel.monthlyCardTotalBudgets.collectAsStateWithLifecycle()
    val homeCardOrder by viewModel.homeCardOrder.collectAsStateWithLifecycle()
    val plannedExpenses by viewModel.plannedExpenses.collectAsStateWithLifecycle()
    val recurringRules by viewModel.recurringRules.collectAsStateWithLifecycle()
    val forecast by viewModel.forecast.collectAsStateWithLifecycle()
    val savingsGoals by viewModel.savingsGoals.collectAsStateWithLifecycle()
    val pendingRecurring by viewModel.pendingRecurring.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()

    val catMap = remember(categories) { categories.associateBy { it.id } }
    val today = LocalDate.now()
    val currentMonth = YearMonth.from(today)
    val isCurrentMonth = selectedMonth == currentMonth
    val daysInMonth = selectedMonth.lengthOfMonth()
    val todayDay = if (isCurrentMonth) today.dayOfMonth else null

    val monthItems = all.filter { YearMonth.from(it.localDate) == selectedMonth }
    val summary = ForecastCalculator.summarize(monthItems)
    val byCategory = ForecastCalculator.cashExpensesByCategory(monthItems)
    val spentByCategory = byCategory.toMap()
    val monthCashExpenseCents = ForecastCalculator.cashExpenseCents(monthItems)
    val monthCardExpenseCents = ForecastCalculator.cardExpenseCents(monthItems)
    val spentDays = monthItems.filter { it.type == TransactionType.EXPENSE }.map { it.localDate.dayOfMonth }.toSet()

    var editingBudgetCategoryId by remember { mutableStateOf<Long?>(null) }
    var showNewBudgetPicker by remember { mutableStateOf(false) }
    var showNewCategoryDialog by remember { mutableStateOf(false) }
    var envelopesExpanded by rememberSaveable { mutableStateOf(true) }
    var savingsExpanded by rememberSaveable { mutableStateOf(true) }
    var reorderingEnvelopes by remember { mutableStateOf(false) }
    var reorderingHomeCards by rememberSaveable { mutableStateOf(false) }
    var editingSavingsGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var showNewSavingsDialog by remember { mutableStateOf(false) }
    var adjustingGoalPair by remember { mutableStateOf<Pair<SavingsGoal, Boolean>?>(null) }
    var editingCard by remember { mutableStateOf<CardAccount?>(null) }
    var showCardBudgetPicker by remember { mutableStateOf(false) }
    var showGlobalCardBudgetDialog by remember { mutableStateOf(false) }

    val monthKey = selectedMonth.toString()
    val monthBudgets = remember(budgets, monthKey) { budgets.filter { it.yearMonth == monthKey } }
    val prevMonthKey = selectedMonth.minusMonths(1).toString()
    val hasPrevBudgets = remember(budgets, prevMonthKey) { budgets.any { it.yearMonth == prevMonthKey } }

    val carryOverByCategory = remember(budgets, monthBudgets, all, selectedMonth) {
        monthBudgets.associate {
            it.categoryId to ForecastCalculator.budgetCarryOverCents(it.categoryId, budgets, all, selectedMonth)
        }
    }

    val hasBudgets = monthBudgets.isNotEmpty()
    val totalBudgetCents = monthBudgets.sumOf { it.limitCents + (carryOverByCategory[it.categoryId] ?: 0L) }
    val allocatedCashEnvelopesCents = monthBudgets.sumOf { it.limitCents }
    val prevMonthEndBalance = ForecastCalculator.currentBalance(all, selectedMonth.minusMonths(1).atEndOfMonth())
    val balanceAtEndOfSelected = ForecastCalculator.currentBalance(all, selectedMonth.atEndOfMonth())
    val refDate = if (isCurrentMonth) today else selectedMonth.atEndOfMonth()
    val rawCardsPlusCash = remember(cards, all, refDate) { ForecastCalculator.totalNetWorthCents(cards, all, refDate) }
    val cashBalanceRawCents = remember(all, refDate) { ForecastCalculator.cashBalanceCents(all, refDate) }
    val totalCardsBalanceCents = rawCardsPlusCash - cashBalanceRawCents - allocatedCashEnvelopesCents
    val monthCardBudgets = remember(cardBudgets, monthKey) { cardBudgets.filter { it.yearMonth == monthKey } }
    val cardBudgetMap = remember(monthCardBudgets) { monthCardBudgets.associate { it.cardId to it.limitCents } }
    val hasPrevCardBudgets = remember(cardBudgets, prevMonthKey) { cardBudgets.any { it.yearMonth == prevMonthKey } }
    val globalCardBudgetCents = remember(monthlyCardTotalBudgets, monthKey) {
        monthlyCardTotalBudgets.firstOrNull { it.yearMonth == monthKey }?.limitCents ?: 0L
    }
    val totalCardsBudgetCents = if (globalCardBudgetCents > 0L) globalCardBudgetCents else monthCardBudgets.sumOf { it.limitCents }
    val monthCashIncomeCents = remember(monthItems) {
        monthItems.filter { it.type == TransactionType.INCOME && it.paymentMethod == com.cuentascasa.app.data.PaymentMethod.CASH }.sumOf { it.amountCents }
    }
    val monthCardIncomeCents = remember(monthItems) {
        monthItems.filter { it.type == TransactionType.INCOME && it.paymentMethod == com.cuentascasa.app.data.PaymentMethod.CARD }.sumOf { it.amountCents }
    }
    val bankBaseCents = if (monthCardIncomeCents > 0L) monthCardIncomeCents else totalCardsBudgetCents
    val realBankAfterEnvelopesCents = bankBaseCents - monthCardExpenseCents - allocatedCashEnvelopesCents
    val cardsShownCents = if (realBankAfterEnvelopesCents < 0L) {
        realBankAfterEnvelopesCents
    } else if (totalCardsBudgetCents > 0L) {
        totalCardsBudgetCents - monthCardExpenseCents
    } else {
        monthCardIncomeCents - monthCardExpenseCents - allocatedCashEnvelopesCents
    }
    val monthCards = remember(cards, cardBudgetMap, monthItems) {
        cards.filter { cardBudgetMap.containsKey(it.id) || ForecastCalculator.cardSpentInMonthCents(it.id, monthItems) > 0L }
    }

    // New month starts at 0: no leftover from prior months in Patrimonio total.
    val masterSpentCents = if (hasBudgets) monthCashExpenseCents else summary.expenseCents
    val referenceCents = if (hasBudgets) totalBudgetCents.coerceAtLeast(1L) else (balanceAtEndOfSelected + summary.expenseCents).coerceAtLeast(1L)
    val remainingCents = if (hasBudgets) totalBudgetCents - monthCashExpenseCents else balanceAtEndOfSelected
    val cashShownCents = if (hasBudgets) allocatedCashEnvelopesCents - monthCashExpenseCents else monthCashIncomeCents - monthCashExpenseCents
    val netWorthCents = if (realBankAfterEnvelopesCents < 0L) {
        realBankAfterEnvelopesCents - monthCashExpenseCents
    } else {
        cashShownCents + cardsShownCents
    }
    val spentRatio = (masterSpentCents.toFloat() / referenceCents).coerceIn(0f, 1f)
    val dayMarker = when {
        isCurrentMonth -> today.dayOfMonth.toFloat() / daysInMonth
        selectedMonth.isBefore(currentMonth) -> 1f
        else -> 0f
    }
    val daysLeft = if (isCurrentMonth) (daysInMonth - today.dayOfMonth + 1).coerceAtLeast(1) else daysInMonth
    val dailyAllowanceCents = remainingCents.coerceAtLeast(0L) / daysLeft
    val aheadOfPace = isCurrentMonth && spentRatio > dayMarker

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Month header (always day 1..end of month) + Settings button
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                CircleArrow("‹") { viewModel.changeMonth(-1) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${monthName(selectedMonth.month)} ${selectedMonth.year}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    val sub = if (isCurrentMonth) {
                        stringResource(R.string.home_month_range_today, daysInMonth, today.dayOfMonth)
                    } else {
                        stringResource(R.string.home_month_range, daysInMonth)
                    }
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CircleArrow("›") { viewModel.changeMonth(1) }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.nav_settings), tint = AppColors.Muted)
                    }
                }
            }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (reorderingHomeCards) {
                TextButton(onClick = { viewModel.resetHomeCardOrder() }) {
                    Text(stringResource(R.string.home_reset_order), color = AppColors.Muted, fontSize = 12.sp)
                }
            }
            androidx.compose.material3.FilterChip(
                selected = reorderingHomeCards,
                onClick = { reorderingHomeCards = !reorderingHomeCards },
                label = {
                    Text(
                        if (reorderingHomeCards) "✓ ${stringResource(R.string.action_done)}" else "⇅ ${stringResource(R.string.home_reorder_cards)}",
                        fontSize = 12.sp,
                    )
                },
            )
        }

        val activePlanned = remember(plannedExpenses, monthKey) {
            plannedExpenses.filter { it.yearMonth == monthKey }
        }
        val plannedTotalCents = activePlanned.sumOf { it.estimatedCents }
        val expectedTotalCents = totalBudgetCents + plannedTotalCents
        val thisForecast = forecast.firstOrNull()
        val monthStartDay = selectedMonth.atDay(1).toEpochDay()
        val activeFixedExpenses = remember(recurringRules, selectedMonth) {
            recurringRules.filter { rule ->
                rule.active &&
                    rule.type == TransactionType.EXPENSE &&
                    rule.isMonthActive(selectedMonth.monthValue) &&
                    (rule.endDate == null || rule.endDate >= monthStartDay)
            }
        }
        val visibleCardIds = homeCardOrder.filter { id ->
            when (id) {
                "pending_recurring" -> isCurrentMonth && pendingRecurring.items.isNotEmpty()
                "forecast_table" -> activeFixedExpenses.isNotEmpty() || activePlanned.isNotEmpty()
                else -> true
            }
        }

        visibleCardIds.forEachIndexed { cardIdx, cardId ->
            if (reorderingHomeCards) {
                val cardTitle = when (cardId) {
                    "net_worth" -> stringResource(R.string.home_net_worth)
                    "day_strip" -> stringResource(R.string.home_card_day_strip)
                    "envelopes" -> stringResource(if (hasBudgets) R.string.home_envelopes else R.string.home_where_it_goes)
                    "pending_recurring" -> stringResource(R.string.home_card_pending)
                    "forecast_shortcut" -> stringResource(R.string.nav_forecast)
                    "breakdown" -> stringResource(R.string.home_breakdown_title)
                    "forecast_table" -> stringResource(R.string.home_forecast_table_title)
                    "monthly_summary" -> stringResource(R.string.home_monthly_summary_title, monthName(selectedMonth.month))
                    else -> cardId
                }
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppColors.SurfaceHigh)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(cardTitle, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AppColors.Purple)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = { viewModel.moveHomeCard(cardId, -1) },
                            enabled = cardIdx > 0,
                            modifier = Modifier.height(28.dp),
                        ) { Text("↑", fontWeight = FontWeight.Bold) }
                        TextButton(
                            onClick = { viewModel.moveHomeCard(cardId, 1) },
                            enabled = cardIdx < visibleCardIds.lastIndex,
                            modifier = Modifier.height(28.dp),
                        ) { Text("↓", fontWeight = FontWeight.Bold) }
                    }
                }
            }
            when (cardId) {
                "net_worth" -> {

        // Net worth & cash vs card budgets (replaces general master envelopes)
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.home_net_worth), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Text(
                        Money.format(netWorthCents),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (netWorthCents >= 0) AppColors.Sage else AppColors.Salmon,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(AppColors.SurfaceHigh).padding(10.dp)) {
                        Text("💵 ${stringResource(R.string.home_cash_label)}", style = MaterialTheme.typography.labelSmall, color = AppColors.Muted)
                        Text(Money.format(cashShownCents), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            stringResource(R.string.home_budget_short, Money.format(totalBudgetCents)),
                            style = MaterialTheme.typography.labelSmall,
                            color = AppColors.Muted,
                        )
                    }
                    Column(
                        Modifier.weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AppColors.SurfaceHigh)
                            .clickable { showGlobalCardBudgetDialog = true }
                            .padding(10.dp),
                    ) {
                        Text("💳 ${stringResource(R.string.home_cards_label)} ✎", style = MaterialTheme.typography.labelSmall, color = AppColors.Muted)
                        Text(Money.format(cardsShownCents), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            stringResource(R.string.home_budget_short, Money.format(totalCardsBudgetCents)),
                            style = MaterialTheme.typography.labelSmall,
                            color = AppColors.Muted,
                        )
                    }
                }
                if (totalCardsBudgetCents > 0 || monthCardExpenseCents > 0) {
                    val cardRatio = if (totalCardsBudgetCents > 0) (monthCardExpenseCents.toFloat() / totalCardsBudgetCents).coerceIn(0f, 1f) else 1f
                    val barColor = if (totalCardsBudgetCents > 0 && monthCardExpenseCents > totalCardsBudgetCents) AppColors.Salmon else AppColors.Purple
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                stringResource(R.string.home_cards_spent_vs_budget, Money.format(monthCardExpenseCents), Money.format(totalCardsBudgetCents)),
                                style = MaterialTheme.typography.labelSmall,
                                color = AppColors.Muted,
                            )
                            if (totalCardsBudgetCents > 0) {
                                Text("${(cardRatio * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = barColor)
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)).background(AppColors.SurfaceHigh)) {
                            Box(Modifier.fillMaxWidth(cardRatio).height(7.dp).clip(RoundedCornerShape(999.dp)).background(barColor))
                        }
                    }
                }
                monthCards.forEach { card ->
                    val cardBudget = cardBudgetMap[card.id] ?: 0L
                    val cardSpent = ForecastCalculator.cardSpentInMonthCents(card.id, monthItems)
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { editingCard = card }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("💳 ${card.name}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (cardBudget > 0) "${stringResource(R.string.home_card_spent, Money.format(cardSpent))} · ${stringResource(R.string.home_budget_short, Money.format(cardBudget))}" else stringResource(R.string.home_card_spent, Money.format(cardSpent)),
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Muted,
                        )
                    }
                }
                if (monthCardBudgets.isEmpty() && hasPrevCardBudgets) {
                    OutlinedButton(
                        onClick = { viewModel.copyCardBudgetsFromPrevious(selectedMonth) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.home_copy_prev_cards), color = AppColors.Purple)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { showGlobalCardBudgetDialog = true }) {
                        Text("✎ ${stringResource(R.string.home_set_global_card_budget)}", color = AppColors.Sage)
                    }
                    TextButton(onClick = { showCardBudgetPicker = true }) {
                        Text("+ ${stringResource(R.string.home_assign_card_budget)}", color = AppColors.Purple)
                    }
                }
            }
        }
        }
        "day_strip" -> {
        // Day strip of the month + In / Out + Month balance + Previous month
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            MonthDayStrip(daysInMonth = daysInMonth, todayDay = todayDay, spentDays = spentDays)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("1", style = MaterialTheme.typography.labelSmall, color = AppColors.Muted)
                Text("10", style = MaterialTheme.typography.labelSmall, color = AppColors.Muted)
                Text("20", style = MaterialTheme.typography.labelSmall, color = AppColors.Muted)
                Text("$daysInMonth", style = MaterialTheme.typography.labelSmall, color = AppColors.Muted)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryTile(stringResource(R.string.home_in), signedMoney(summary.incomeCents), AppColors.Sage, Modifier.weight(1f))
            SummaryTile(stringResource(R.string.home_out), Money.format(-summary.expenseCents), AppColors.Salmon, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryTile(
                stringResource(R.string.home_month_balance),
                signedMoney(summary.balanceCents),
                if (summary.balanceCents >= 0) AppColors.Sage else AppColors.Salmon,
                Modifier.weight(1f),
            )
            SummaryTile(
                stringResource(R.string.home_prev_month_balance),
                signedMoney(prevMonthEndBalance),
                if (prevMonthEndBalance >= 0) AppColors.Sage else AppColors.Salmon,
                Modifier.weight(1f),
            )
        }
        }
        }
        "envelopes" -> {
        // Envelopes grid (collapsible by tapping the header, with optional reorder mode)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val baseTitle = stringResource(if (hasBudgets) R.string.home_envelopes else R.string.home_where_it_goes)
            val arrow = if (envelopesExpanded) "▾" else "▸"
            Text(
                "$baseTitle $arrow",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .clickable {
                        envelopesExpanded = !envelopesExpanded
                        if (!envelopesExpanded) reorderingEnvelopes = false
                    }
                    .padding(vertical = 4.dp, horizontal = 2.dp),
            )
            if (monthBudgets.size > 1 && envelopesExpanded) {
                Text(
                    stringResource(if (reorderingEnvelopes) R.string.home_reorder_done else R.string.home_reorder),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.Purple,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                        .background(AppColors.Surface)
                        .clickable { reorderingEnvelopes = !reorderingEnvelopes }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            } else {
                Text(
                    stringResource(if (hasBudgets) R.string.home_envelopes_hint else R.string.home_by_category_hint),
                    style = MaterialTheme.typography.bodySmall, color = AppColors.Muted,
                )
            }
        }
        AnimatedVisibility(visible = envelopesExpanded) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!hasBudgets) {
                    Card(
                        Modifier.fillMaxWidth().clickable { showNewBudgetPicker = true },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
                        border = BorderStroke(1.dp, AppColors.Muted.copy(alpha = 0.45f)),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stringResource(R.string.home_no_budgets_tip),
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Muted,
                            )
                            if (hasPrevBudgets) {
                                OutlinedButton(
                                    onClick = { viewModel.copyBudgetsFromPrevious(selectedMonth) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.action_copy_prev_budgets))
                                }
                            }
                        }
                    }
                }

                EnvelopeGrid(
                    budgets = monthBudgets,
                    catMap = catMap,
                    carryOverByCategory = carryOverByCategory,
                    spentByCategory = spentByCategory,
                    byCategory = byCategory,
                    reordering = reorderingEnvelopes,
                    onMoveBudget = { id, delta -> viewModel.moveBudget(id, delta, monthKey) },
                    onEditBudget = { editingBudgetCategoryId = it },
                    onAddEnvelope = { showNewBudgetPicker = true },
                )
            }
        }
        }
        "pending_recurring" -> {
        // Pending recurring bills/income for the rest of the current month
        if (isCurrentMonth && pendingRecurring.items.isNotEmpty()) {
            PendingRecurringCard(pendingRecurring, catMap)
        }
        }
        "forecast_shortcut" -> {
        // Forecast shortcut & summary
        Card(
            Modifier.fillMaxWidth().clickable(onClick = onOpenForecast),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.nav_forecast), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Text("›", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = AppColors.Purple)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "${stringResource(R.string.forecast_expected)}: ${Money.format(expectedTotalCents)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.Purple,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "${stringResource(R.string.forecast_spent)}: ${Money.format(summary.expenseCents)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (summary.expenseCents > expectedTotalCents && expectedTotalCents > 0) AppColors.Salmon else AppColors.Sage,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (plannedTotalCents > 0) {
                    Text(
                        stringResource(R.string.forecast_planned_extra, Money.format(plannedTotalCents)),
                        style = MaterialTheme.typography.labelSmall,
                        color = AppColors.Muted,
                    )
                }
                if (thisForecast != null) {
                    Text(
                        "${stringResource(R.string.home_forecast_eom)}: ${Money.format(thisForecast.projectedBalanceCents)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppColors.Muted,
                    )
                }
            }
        }

        }
        "breakdown" -> {
        // Monthly breakdown (Income -> Envelopes -> Accounts/Cards -> Remaining today)
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.home_breakdown_title), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.home_total_income), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    Text(Money.format(summary.incomeCents), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.ExtraBold, color = AppColors.Sage)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.SurfaceHigh))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.home_allocated_envelopes), style = MaterialTheme.typography.labelMedium, color = AppColors.Purple, fontWeight = FontWeight.Bold)
                    Text(Money.format(totalBudgetCents), style = MaterialTheme.typography.labelMedium, color = AppColors.Purple, fontWeight = FontWeight.Bold)
                }
                monthBudgets.forEach { b ->
                    val cat = catMap[b.categoryId]
                    val carry = carryOverByCategory[b.categoryId] ?: 0L
                    val envTotal = b.limitCents + carry
                    val envLeft = envTotal - (spentByCategory[b.categoryId] ?: 0L)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("  • ${cat?.let { categoryLabel(it) } ?: "—"}", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                        Text("${Money.format(envTotal)} (${stringResource(R.string.home_remaining_today)}: ${Money.format(envLeft)})", style = MaterialTheme.typography.bodySmall)
                    }
                }
                val envelopesLeftToday = totalBudgetCents - monthCashExpenseCents
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${stringResource(R.string.home_remaining_today)} (${stringResource(R.string.pay_cash)})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    Text(
                        Money.format(envelopesLeftToday),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (envelopesLeftToday >= 0) AppColors.Sage else AppColors.Salmon,
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.SurfaceHigh))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.home_allocated_cards), style = MaterialTheme.typography.labelMedium, color = AppColors.Sage, fontWeight = FontWeight.Bold)
                    Text(Money.format(totalCardsBudgetCents), style = MaterialTheme.typography.labelMedium, color = AppColors.Sage, fontWeight = FontWeight.Bold)
                }
                monthCards.forEach { card ->
                    val cardBudget = cardBudgetMap[card.id] ?: 0L
                    val cardSpent = ForecastCalculator.cardSpentInMonthCents(card.id, monthItems)
                    val cardLeft = cardBudget - cardSpent
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("  • 💳 ${card.name}", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                        Text(
                            if (cardBudget > 0) {
                                "${Money.format(cardBudget)} (${stringResource(R.string.home_remaining_today)}: ${Money.format(cardLeft)})"
                            } else {
                                stringResource(R.string.home_card_spent, Money.format(cardSpent))
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                val cardsLeftToday = if (totalCardsBudgetCents > 0L) totalCardsBudgetCents - monthCardExpenseCents else summary.incomeCents - allocatedCashEnvelopesCents - monthCardExpenseCents
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${stringResource(R.string.home_remaining_today)} (${stringResource(R.string.pay_card)})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    Text(
                        Money.format(cardsLeftToday),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (cardsLeftToday >= 0) AppColors.Sage else AppColors.Salmon,
                    )
                }
                val realBankLeft = summary.incomeCents - allocatedCashEnvelopesCents - monthCardExpenseCents
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.home_real_bank_left), style = MaterialTheme.typography.labelSmall, color = AppColors.Muted)
                    Text(
                        Money.format(realBankLeft),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (realBankLeft >= 0) AppColors.Sage else AppColors.Salmon,
                    )
                }
            }
        }

        }
        "forecast_table" -> {
        // Forecast overview table (added fixed + planned expenses)
        if (activeFixedExpenses.isNotEmpty() || activePlanned.isNotEmpty()) {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.home_forecast_table_title), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    if (activeFixedExpenses.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.home_forecast_fixed_added), style = MaterialTheme.typography.labelMedium, color = AppColors.Purple, fontWeight = FontWeight.Bold)
                            Text(Money.format(activeFixedExpenses.sumOf { it.amountCents }), style = MaterialTheme.typography.labelMedium, color = AppColors.Purple, fontWeight = FontWeight.Bold)
                        }
                        activeFixedExpenses.forEach { rule ->
                            val cat = catMap[rule.categoryId]
                            val label = rule.note.ifBlank { cat?.let { categoryLabel(it) } ?: "—" }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("🔁 $label", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                                Text(Money.format(rule.amountCents), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (activeFixedExpenses.isNotEmpty() && activePlanned.isNotEmpty()) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.SurfaceHigh))
                    }
                    if (activePlanned.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.home_forecast_planned_added), style = MaterialTheme.typography.labelMedium, color = AppColors.Mustard, fontWeight = FontWeight.Bold)
                            Text(Money.format(plannedTotalCents), style = MaterialTheme.typography.labelMedium, color = AppColors.Mustard, fontWeight = FontWeight.Bold)
                        }
                        activePlanned.forEach { p ->
                            val spentOnPlanned = all.filter { it.plannedExpenseId == p.id }.sumOf { it.amountCents }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("📌 ${p.title}", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                                Text("${Money.format(spentOnPlanned)} / ${Money.format(p.estimatedCents)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    val totalEstimatedExpensesCents = activeFixedExpenses.sumOf { it.amountCents } + plannedTotalCents
                    Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.SurfaceHigh))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.home_forecast_total_estimated), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.ExtraBold)
                        Text(Money.format(totalEstimatedExpensesCents), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.ExtraBold, color = AppColors.Salmon)
                    }
                }
            }
        }

        }
        "monthly_summary" -> {
        // Monthly summary by category & by card
        val allCategoryExpenses = remember(monthItems) { ForecastCalculator.expensesByCategory(monthItems) }
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.home_monthly_summary_title, monthName(selectedMonth.month)),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                )
                Text(stringResource(R.string.home_summary_by_category), style = MaterialTheme.typography.labelMedium, color = AppColors.Purple, fontWeight = FontWeight.Bold)
                if (allCategoryExpenses.isEmpty()) {
                    Text(stringResource(R.string.home_summary_empty), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                } else {
                    allCategoryExpenses.forEach { (catId, cents) ->
                        val cat = catMap[catId]
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(cat?.let { categoryLabel(it) } ?: "—", style = MaterialTheme.typography.bodySmall)
                            Text(Money.format(cents), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (monthCards.isNotEmpty()) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.SurfaceHigh))
                    Text(stringResource(R.string.home_summary_by_card), style = MaterialTheme.typography.labelMedium, color = AppColors.Sage, fontWeight = FontWeight.Bold)
                    monthCards.forEach { card ->
                        val cardBudget = cardBudgetMap[card.id] ?: 0L
                        val cardSpent = ForecastCalculator.cardSpentInMonthCents(card.id, monthItems)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("💳 ${card.name}", style = MaterialTheme.typography.bodySmall)
                            Text(
                                if (cardBudget > 0) "${Money.format(cardSpent)} / ${Money.format(cardBudget)}" else Money.format(cardSpent),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
            }
        }
        }

        Spacer(Modifier.height(72.dp))
    }
    AddFab(onAddTransaction, Modifier.align(Alignment.BottomEnd).padding(20.dp))
    }

    if (showCardBudgetPicker) {
        val unassigned = cards.filter { !cardBudgetMap.containsKey(it.id) }
        val options = unassigned.ifEmpty { cards }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showCardBudgetPicker = false },
            title = { Text(stringResource(R.string.home_pick_card_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (cards.isEmpty()) {
                        Text(stringResource(R.string.home_no_cards_create_in_settings), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                    } else {
                        options.forEach { card ->
                            OutlinedButton(
                                onClick = {
                                    showCardBudgetPicker = false
                                    editingCard = card
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("💳 ${card.name}")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (cards.isEmpty()) {
                    TextButton(onClick = { showCardBudgetPicker = false; onOpenSettings() }) {
                        Text(stringResource(R.string.home_go_to_settings), color = AppColors.Purple)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showCardBudgetPicker = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    editingCard?.let { currentCard ->
        val existingCents = cardBudgetMap[currentCard.id] ?: 0L
        val otherCardsAssigned = monthCardBudgets.filter { it.cardId != currentCard.id }.sumOf { it.limitCents }
        val maxForCard = if (globalCardBudgetCents > 0L) (globalCardBudgetCents - otherCardsAssigned).coerceAtLeast(0L) else null
        var budgetText by remember(currentCard.id, monthKey, existingCents) {
            mutableStateOf(if (existingCents > 0L) Money.toInputText(existingCents) else "")
        }
        var budgetError by remember { mutableStateOf(false) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { editingCard = null },
            title = { Text("💳 ${currentCard.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.material3.OutlinedTextField(
                        value = budgetText,
                        onValueChange = { budgetText = Money.filterNumericInput(it); budgetError = false },
                        label = { Text(stringResource(R.string.card_monthly_budget)) },
                        suffix = { Text("€") },
                        isError = budgetError,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (maxForCard != null) {
                        Text(
                            text = if (budgetError) {
                                stringResource(R.string.card_exceeds_global, Money.format(maxForCard))
                            } else {
                                stringResource(R.string.card_global_available, Money.format(maxForCard))
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (budgetError) AppColors.Salmon else AppColors.Muted,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cents = Money.parseToCents(budgetText) ?: 0L
                    if (maxForCard != null && cents > maxForCard) {
                        budgetError = true
                    } else {
                        viewModel.saveCardWithMonthBudget(currentCard, monthKey, cents)
                        editingCard = null
                    }
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                Row {
                    if (cardBudgetMap.containsKey(currentCard.id)) {
                        TextButton(onClick = {
                            viewModel.deleteCardBudget(currentCard.id, monthKey)
                            editingCard = null
                        }) { Text(stringResource(R.string.action_delete), color = AppColors.Salmon) }
                    }
                    TextButton(onClick = { editingCard = null }) { Text(stringResource(R.string.action_cancel)) }
                }
            },
        )
    }

    if (showGlobalCardBudgetDialog) {
        var globalText by remember(monthKey, globalCardBudgetCents) {
            mutableStateOf(if (globalCardBudgetCents > 0L) Money.toInputText(globalCardBudgetCents) else "")
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showGlobalCardBudgetDialog = false },
            title = { Text(stringResource(R.string.card_global_budget_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.card_global_budget_hint), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                    androidx.compose.material3.OutlinedTextField(
                        value = globalText,
                        onValueChange = { globalText = Money.filterNumericInput(it) },
                        label = { Text(stringResource(R.string.card_monthly_budget)) },
                        suffix = { Text("€") },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cents = Money.parseToCents(globalText) ?: 0L
                    viewModel.saveMonthlyCardTotalBudget(monthKey, cents)
                    showGlobalCardBudgetDialog = false
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                Row {
                    if (globalCardBudgetCents > 0L) {
                        TextButton(onClick = {
                            viewModel.saveMonthlyCardTotalBudget(monthKey, 0L)
                            showGlobalCardBudgetDialog = false
                        }) { Text(stringResource(R.string.action_delete), color = AppColors.Salmon) }
                    }
                    TextButton(onClick = { showGlobalCardBudgetDialog = false }) { Text(stringResource(R.string.action_cancel)) }
                }
            },
        )
    }

    if (showNewBudgetPicker) {
        CategoryPickerDialog(
            expenseCategories = categories.filter { it.type == TransactionType.EXPENSE },
            configuredIds = monthBudgets.map { it.categoryId }.toSet(),
            onSelect = { showNewBudgetPicker = false; editingBudgetCategoryId = it },
            onNewCategory = { showNewBudgetPicker = false; showNewCategoryDialog = true },
            onDismiss = { showNewBudgetPicker = false },
        )
    }

    if (showNewCategoryDialog) {
        CategoryEditorDialog(
            existing = null,
            initialType = TransactionType.EXPENSE,
            onSave = { viewModel.saveCategory(it); showNewCategoryDialog = false },
            onDismiss = { showNewCategoryDialog = false },
        )
    }

    editingBudgetCategoryId?.let { catId ->
        val cat = catMap[catId]
        if (cat != null) {
            val existingBudget = monthBudgets.firstOrNull { it.categoryId == catId }
            val otherEnvelopesCents = monthBudgets.filter { it.categoryId != catId }.sumOf { it.limitCents }
            val availableBankForEnvelope = bankBaseCents - monthCardExpenseCents - otherEnvelopesCents
            BudgetEditDialog(
                category = cat,
                existingBudget = existingBudget,
                availableBankCents = availableBankForEnvelope,
                onSave = { cents, rollover ->
                    viewModel.saveBudget(catId, cents, rollover, monthKey)
                    editingBudgetCategoryId = null
                },
                onDelete = { viewModel.deleteBudget(catId, monthKey); editingBudgetCategoryId = null },
                onDismiss = { editingBudgetCategoryId = null },
            )
        }
    }

    if (showNewSavingsDialog || editingSavingsGoal != null) {
        SavingsGoalEditDialog(
            existing = editingSavingsGoal,
            onSave = { goal ->
                viewModel.saveSavingsGoal(goal)
                showNewSavingsDialog = false
                editingSavingsGoal = null
            },
            onDelete = { goal ->
                viewModel.deleteSavingsGoal(goal)
                editingSavingsGoal = null
            },
            onDismiss = {
                showNewSavingsDialog = false
                editingSavingsGoal = null
            },
        )
    }

    adjustingGoalPair?.let { (goal, isDeposit) ->
        SavingsAdjustDialog(
            goal = goal,
            isDeposit = isDeposit,
            onConfirm = { amountCents ->
                val delta = if (isDeposit) amountCents else -amountCents
                viewModel.adjustSavingsGoal(goal, delta)
                adjustingGoalPair = null
            },
            onDismiss = { adjustingGoalPair = null },
        )
    }
}

@Composable
private fun CircleArrow(symbol: String, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(AppColors.Surface).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(symbol, fontSize = 18.sp, color = AppColors.Muted, fontWeight = FontWeight.Bold) }
}

@Composable
private fun SectionTitleRow(title: String, hint: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        Text(hint, style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
    }
}

@Composable
private fun SummaryTile(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = AppColors.Surface)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = valueColor)
        }
    }
}

private sealed interface EnvelopeCell {
    data class Budget(
        val budget: CategoryBudget,
        val category: CategoryEntity?,
        val carryOverCents: Long,
        val spentCents: Long,
        val canMoveEarlier: Boolean,
        val canMoveLater: Boolean,
    ) : EnvelopeCell

    data class Spent(val categoryId: Long, val category: CategoryEntity?, val spentCents: Long) : EnvelopeCell
    data object Add : EnvelopeCell
}

@Composable
private fun EnvelopeGrid(
    budgets: List<CategoryBudget>,
    catMap: Map<Long, CategoryEntity>,
    carryOverByCategory: Map<Long, Long>,
    spentByCategory: Map<Long, Long>,
    byCategory: List<Pair<Long, Long>>,
    reordering: Boolean,
    onMoveBudget: (Long, Int) -> Unit,
    onEditBudget: (Long) -> Unit,
    onAddEnvelope: () -> Unit,
) {
    val cells: List<EnvelopeCell> = buildList {
        if (budgets.isNotEmpty()) {
            budgets.forEachIndexed { index, budget ->
                add(
                    EnvelopeCell.Budget(
                        budget = budget,
                        category = catMap[budget.categoryId],
                        carryOverCents = carryOverByCategory[budget.categoryId] ?: 0L,
                        spentCents = spentByCategory[budget.categoryId] ?: 0L,
                        canMoveEarlier = index > 0,
                        canMoveLater = index < budgets.lastIndex,
                    ),
                )
            }
        } else {
            byCategory.forEach { (catId, spent) -> add(EnvelopeCell.Spent(catId, catMap[catId], spent)) }
        }
        if (!reordering) add(EnvelopeCell.Add)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        cells.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EnvelopeCellView(pair[0], Modifier.weight(1f), reordering, onMoveBudget, onEditBudget, onAddEnvelope)
                if (pair.size > 1) {
                    EnvelopeCellView(pair[1], Modifier.weight(1f), reordering, onMoveBudget, onEditBudget, onAddEnvelope)
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun EnvelopeCellView(
    cell: EnvelopeCell,
    modifier: Modifier,
    reordering: Boolean,
    onMoveBudget: (Long, Int) -> Unit,
    onEditBudget: (Long) -> Unit,
    onAddEnvelope: () -> Unit,
) {
    when (cell) {
        is EnvelopeCell.Budget -> {
            val budget = cell.budget
            val effectiveLimit = budget.limitCents + cell.carryOverCents
            val left = effectiveLimit - cell.spentCents
            val ratio = if (effectiveLimit > 0) (cell.spentCents.toFloat() / effectiveLimit).coerceIn(0f, 1f) else 1f
            val almostOut = ratio >= 0.85f
            EnvelopeSurface(
                backgroundColor = cell.category?.color ?: AppColors.Mustard,
                modifier = if (reordering) modifier else modifier.clickable { onEditBudget(budget.categoryId) },
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        cell.category?.let { categoryLabel(it) } ?: "",
                        color = AppColors.EnvelopeInk, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (almostOut && !reordering) {
                        Text(
                            stringResource(if (left < 0) R.string.envelope_over else R.string.envelope_almost),
                            color = AppColors.EnvelopeInk, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
                val limitText = if (cell.carryOverCents != 0L) {
                    stringResource(R.string.envelope_of_rollover, Money.format(budget.limitCents), signedMoney(cell.carryOverCents))
                } else {
                    stringResource(R.string.envelope_of, Money.format(budget.limitCents))
                }
                Text(
                    limitText,
                    color = AppColors.EnvelopeInk.copy(alpha = 0.72f), style = MaterialTheme.typography.labelSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                if (reordering) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        ReorderArrow("←", enabled = cell.canMoveEarlier) { onMoveBudget(budget.categoryId, -1) }
                        ReorderArrow("→", enabled = cell.canMoveLater) { onMoveBudget(budget.categoryId, +1) }
                    }
                } else {
                    Text(Money.format(left), color = AppColors.EnvelopeInk, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    Box(
                        Modifier.fillMaxWidth().padding(top = 6.dp).height(7.dp)
                            .clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.18f)),
                    ) {
                        Box(
                            Modifier.fillMaxWidth(ratio).height(7.dp)
                                .clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.62f)),
                        )
                    }
                }
            }
        }
        is EnvelopeCell.Spent -> {
            EnvelopeSurface(
                backgroundColor = cell.category?.color ?: AppColors.Mustard,
                modifier = modifier.clickable { onEditBudget(cell.categoryId) },
            ) {
                Text(
                    cell.category?.let { categoryLabel(it) } ?: "",
                    color = AppColors.EnvelopeInk, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(12.dp))
                Text(Money.format(cell.spentCents), color = AppColors.EnvelopeInk, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        EnvelopeCell.Add -> AddEnvelopeCard(modifier, onAddEnvelope)
    }
}

@Composable
private fun ReorderArrow(symbol: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 48.dp, height = 34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = if (enabled) 0.18f else 0.06f))
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            symbol,
            color = AppColors.EnvelopeInk.copy(alpha = if (enabled) 1f else 0.3f),
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
private fun AddEnvelopeCard(modifier: Modifier, onClick: () -> Unit) {
    Card(
        modifier.height(114.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
        border = BorderStroke(1.5.dp, AppColors.Muted.copy(alpha = 0.5f)),
    ) {
        Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.envelope_new), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = AppColors.Cream)
        }
    }
}

@Composable
private fun CategoryPickerDialog(
    expenseCategories: List<CategoryEntity>,
    configuredIds: Set<Long>,
    onSelect: (Long) -> Unit,
    onNewCategory: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.envelope_pick_category)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                expenseCategories.forEach { cat ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(AppColors.SurfaceHigh)
                            .clickable { onSelect(cat.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(cat.color))
                            Text(categoryLabel(cat), Modifier.padding(start = 10.dp))
                        }
                        if (cat.id in configuredIds) {
                            Text(stringResource(R.string.envelope_configured), style = MaterialTheme.typography.labelSmall, color = AppColors.Muted)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onNewCategory) { Text(stringResource(R.string.cat_add_button)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun BudgetEditDialog(
    category: CategoryEntity,
    existingBudget: CategoryBudget?,
    availableBankCents: Long,
    onSave: (limitCents: Long, rollover: Boolean) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember(category.id) { mutableStateOf(existingBudget?.let { Money.toInputText(it.limitCents) } ?: "") }
    var rollover by remember(category.id) { mutableStateOf(existingBudget?.rollover ?: false) }
    var error by remember { mutableStateOf(false) }
    var pendingOverdraft by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }

    pendingOverdraft?.let { (cents, roll) ->
        AlertDialog(
            onDismissRequest = { pendingOverdraft = null },
            title = { Text(stringResource(R.string.insufficient_balance_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.insufficient_balance_body,
                        Money.format(availableBankCents),
                        Money.format(availableBankCents - cents),
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { pendingOverdraft = null; onSave(cents, roll) }) {
                    Text(stringResource(R.string.action_continue_anyway), color = AppColors.Salmon)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingOverdraft = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(categoryLabel(category)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = Money.filterNumericInput(it); error = false },
                    label = { Text(stringResource(R.string.envelope_limit_label)) },
                    suffix = { Text("€") },
                    isError = error,
                    supportingText = if (error) ({ Text(stringResource(R.string.error_amount)) }) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(stringResource(R.string.envelope_rollover_label), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(stringResource(R.string.envelope_rollover_hint), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                    }
                    Switch(checked = rollover, onCheckedChange = { rollover = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cents = Money.parseToCents(text)
                if (cents == null) {
                    error = true
                } else if (cents > availableBankCents) {
                    pendingOverdraft = cents to rollover
                } else {
                    onSave(cents, rollover)
                }
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            Row {
                if (existingBudget != null) {
                    TextButton(onClick = onDelete) { Text(stringResource(R.string.action_delete), color = AppColors.Salmon) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

@Composable
private fun PendingRecurringCard(
    pending: PendingRecurringSummary,
    catMap: Map<Long, CategoryEntity>,
) {
    var expanded by remember { mutableStateOf(false) }
    val netColor = if (pending.netCents >= 0) AppColors.Sage else AppColors.Salmon
    Card(
        Modifier.fillMaxWidth().clickable { expanded = !expanded },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.home_pending_title, pending.items.size) + if (expanded) " ▾" else " ▸",
                        fontWeight = FontWeight.Bold, fontSize = 14.sp,
                    )
                    Text(stringResource(R.string.home_pending_hint), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                }
                Text(signedMoney(pending.netCents), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = netColor)
            }
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    pending.items.forEach { item ->
                        val catName = catMap[item.rule.categoryId]?.let { categoryLabel(it) } ?: ""
                        val label = listOf(catName, item.rule.note).filter { it.isNotBlank() }.joinToString(" · ")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "${formatDate(item.date)} · $label",
                                style = MaterialTheme.typography.bodySmall, color = AppColors.Muted,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            Text(
                                Money.format(item.rule.signedCents),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = item.rule.type.color,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavingsGoalGrid(
    goals: List<SavingsGoal>,
    onEditGoal: (SavingsGoal) -> Unit,
    onAdjustGoal: (SavingsGoal, Boolean) -> Unit,
    onAddGoal: () -> Unit,
) {
    val cells: List<SavingsGoal?> = goals + listOf<SavingsGoal?>(null)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        cells.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SavingsGoalCell(pair[0], Modifier.weight(1f), onEditGoal, onAdjustGoal, onAddGoal)
                if (pair.size > 1) {
                    SavingsGoalCell(pair[1], Modifier.weight(1f), onEditGoal, onAdjustGoal, onAddGoal)
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SavingsGoalCell(
    goal: SavingsGoal?,
    modifier: Modifier,
    onEditGoal: (SavingsGoal) -> Unit,
    onAdjustGoal: (SavingsGoal, Boolean) -> Unit,
    onAddGoal: () -> Unit,
) {
    if (goal == null) {
        Card(
            modifier.height(126.dp).clickable(onClick = onAddGoal),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
            border = BorderStroke(1.5.dp, AppColors.Muted.copy(alpha = 0.5f)),
        ) {
            Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.savings_new), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = AppColors.Cream)
            }
        }
        return
    }
    val ratio = (goal.savedCents.toFloat() / goal.targetCents.coerceAtLeast(1L)).coerceIn(0f, 1f)
    Card(
        modifier.clickable { onEditGoal(goal) },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(goal.colorHex)),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                goal.name,
                color = AppColors.EnvelopeInk, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.savings_of, Money.format(goal.targetCents)),
                color = AppColors.EnvelopeInk.copy(alpha = 0.72f), style = MaterialTheme.typography.labelSmall,
            )
            Text(Money.format(goal.savedCents), color = AppColors.EnvelopeInk, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            Box(
                Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.18f)),
            ) {
                Box(
                    Modifier.fillMaxWidth(ratio).height(7.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.62f)),
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SavingsMiniButton("−", Modifier.weight(1f)) { onAdjustGoal(goal, false) }
                SavingsMiniButton("+", Modifier.weight(1f)) { onAdjustGoal(goal, true) }
            }
        }
    }
}

@Composable
private fun SavingsMiniButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(28.dp).clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.16f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = AppColors.EnvelopeInk, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavingsGoalEditDialog(
    existing: SavingsGoal?,
    onSave: (SavingsGoal) -> Unit,
    onDelete: (SavingsGoal) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var targetText by remember(existing) { mutableStateOf(existing?.let { Money.toInputText(it.targetCents) } ?: "") }
    var colorHex by remember(existing) { mutableLongStateOf(existing?.colorHex ?: CategoryPalette[3]) }
    var nameError by remember { mutableStateOf(false) }
    var amountError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.savings_new_title else R.string.savings_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; nameError = false },
                    label = { Text(stringResource(R.string.cat_name_label)) },
                    isError = nameError,
                    supportingText = if (nameError) ({ Text(stringResource(R.string.cat_name_error)) }) else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = Money.filterNumericInput(it); amountError = false },
                    label = { Text(stringResource(R.string.savings_target_label)) },
                    suffix = { Text("€") },
                    isError = amountError,
                    supportingText = if (amountError) ({ Text(stringResource(R.string.error_amount)) }) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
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
                val targetCents = Money.parseToCents(targetText)
                nameError = trimmed.isEmpty()
                amountError = targetCents == null
                if (!nameError && targetCents != null) {
                    onSave(
                        SavingsGoal(
                            id = existing?.id ?: 0L,
                            name = trimmed,
                            targetCents = targetCents,
                            savedCents = existing?.savedCents ?: 0L,
                            colorHex = colorHex,
                        ),
                    )
                }
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            Row {
                if (existing != null) {
                    TextButton(onClick = { onDelete(existing) }) { Text(stringResource(R.string.action_delete), color = AppColors.Salmon) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

@Composable
private fun SavingsAdjustDialog(
    goal: SavingsGoal,
    isDeposit: Boolean,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (isDeposit) R.string.savings_deposit_title else R.string.savings_withdraw_title, goal.name))
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = Money.filterNumericInput(it); error = false },
                label = { Text(stringResource(R.string.field_amount)) },
                suffix = { Text("€") },
                isError = error,
                supportingText = if (error) ({ Text(stringResource(R.string.error_amount)) }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val cents = Money.parseToCents(text)
                if (cents == null) error = true else onConfirm(cents)
            }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
