package com.cuentascasa.app.ui.screens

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
import com.cuentascasa.app.data.SavingsGoal
import com.cuentascasa.app.domain.Money
import com.cuentascasa.app.ui.MainViewModel
import com.cuentascasa.app.ui.theme.AppColors
import com.cuentascasa.app.ui.theme.CategoryPalette

/**
 * Dedicated screen for savings goals ("Huchas").
 */
@Composable
fun SavingsScreen(viewModel: MainViewModel) {
    val savingsGoals by viewModel.savingsGoals.collectAsStateWithLifecycle()
    var editingSavingsGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var showNewSavingsDialog by remember { mutableStateOf(false) }
    var adjustingGoalPair by remember { mutableStateOf<Pair<SavingsGoal, Boolean>?>(null) }

    val totalSaved = savingsGoals.sumOf { it.savedCents }
    val totalTarget = savingsGoals.sumOf { it.targetCents }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                stringResource(R.string.home_savings_title),
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
            )

            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(stringResource(R.string.savings_total_saved), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                        Text(Money.format(totalSaved), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = AppColors.Sage)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(stringResource(R.string.savings_target_label), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                        Text(Money.format(totalTarget), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = AppColors.Purple)
                    }
                }
            }

            SavingsGoalGrid(
                goals = savingsGoals,
                onEditGoal = { editingSavingsGoal = it },
                onAdjustGoal = { goal, isDeposit -> adjustingGoalPair = goal to isDeposit },
                onAddGoal = { showNewSavingsDialog = true },
            )
            Spacer(Modifier.height(72.dp))
        }
        AddFab({ showNewSavingsDialog = true }, Modifier.align(Alignment.BottomEnd).padding(20.dp))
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
                val cents = Money.parseToCents(targetText)
                nameError = trimmed.isEmpty()
                amountError = cents == null
                if (!nameError && !amountError && cents != null) {
                    onSave(
                        SavingsGoal(
                            id = existing?.id ?: 0L,
                            name = trimmed,
                            targetCents = cents,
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
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
