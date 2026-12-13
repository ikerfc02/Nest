package com.cuentascasa.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cuentascasa.app.R
import com.cuentascasa.app.data.CategoryEntity
import com.cuentascasa.app.domain.AnnualBreakdown
import com.cuentascasa.app.domain.MonthClosing
import com.cuentascasa.app.domain.Money
import com.cuentascasa.app.ui.MainViewModel
import com.cuentascasa.app.ui.theme.AppColors
import com.cuentascasa.app.ui.theme.CategoryDot
import com.cuentascasa.app.ui.theme.Hairline
import com.cuentascasa.app.ui.theme.categoryLabel
import java.time.Month
import java.time.format.TextStyle
import kotlin.math.max

/**
 * Month-end closings and Annual category-by-month breakdown screen.
 */
@Composable
fun ClosingsScreen(viewModel: MainViewModel) {
    var annualMode by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.closings_title), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = !annualMode,
                    onClick = { annualMode = false },
                    label = { Text(stringResource(R.string.closings_tab_monthly)) },
                )
                FilterChip(
                    selected = annualMode,
                    onClick = { annualMode = true },
                    label = { Text(stringResource(R.string.closings_tab_annual)) },
                )
            }
        }

        if (annualMode) {
            AnnualView(viewModel)
        } else {
            MonthlyClosingsView(viewModel)
        }
    }
}

@Composable
private fun MonthlyClosingsView(viewModel: MainViewModel) {
    val closings by viewModel.closings.collectAsStateWithLifecycle()

    val closed = closings.filter { !it.isCurrentMonth }
    val summaryWindow = (if (closed.isNotEmpty()) closed else closings).take(6)
    val totalSaved = summaryWindow.sumOf { it.netCents }
    val greenCount = summaryWindow.count { it.netCents >= 0 }
    val redCount = summaryWindow.size - greenCount

    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (totalSaved >= 0) AppColors.Sage else AppColors.Salmon,
                ),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        stringResource(R.string.closings_saved_window, summaryWindow.size).uppercase(),
                        color = AppColors.EnvelopeInk.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        (if (totalSaved > 0) "+" else "") + Money.format(totalSaved),
                        color = AppColors.EnvelopeInk,
                        fontSize = 30.sp, fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        stringResource(R.string.closings_green_red, greenCount, redCount),
                        color = AppColors.EnvelopeInk.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        val current = closings.firstOrNull { it.isCurrentMonth }
        if (current != null) {
            item {
                ClosingSectionLabel(stringResource(R.string.closings_in_progress), stringResource(R.string.closings_provisional))
            }
            item { ClosingCard(current, dashed = true) }
        }

        if (closed.isNotEmpty()) {
            item {
                ClosingSectionLabel(stringResource(R.string.closings_closed), "")
            }
            items(closed, key = { it.month.toString() }) { ClosingCard(it, dashed = false) }
        }

        item { Box(Modifier.height(16.dp)) }
    }
}

@Composable
private fun AnnualView(viewModel: MainViewModel) {
    val annual by viewModel.annualBreakdown.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val catMap = remember(categories) { categories.associateBy { it.id } }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Year switcher
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(AppColors.Surface).clickable { viewModel.changeYear(-1) },
                contentAlignment = Alignment.Center,
            ) { Text("‹", fontSize = 18.sp, color = AppColors.Muted, fontWeight = FontWeight.Bold) }
            Text("${annual.year}", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(AppColors.Surface).clickable { viewModel.changeYear(1) },
                contentAlignment = Alignment.Center,
            ) { Text("›", fontSize = 18.sp, color = AppColors.Muted, fontWeight = FontWeight.Bold) }
        }

        // Year totals card
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnnualSummaryTile(stringResource(R.string.home_in), Money.format(annual.totalIncomeCents), AppColors.Sage, Modifier.weight(1f))
            AnnualSummaryTile(stringResource(R.string.home_out), Money.format(annual.totalExpenseCents), AppColors.Salmon, Modifier.weight(1f))
            AnnualSummaryTile(
                stringResource(R.string.annual_net),
                (if (annual.netCents > 0) "+" else "") + Money.format(annual.netCents),
                if (annual.netCents >= 0) AppColors.Sage else AppColors.Salmon,
                Modifier.weight(1f),
            )
        }

        if (annual.rows.isEmpty()) {
            Text(stringResource(R.string.annual_empty), color = AppColors.Muted, modifier = Modifier.padding(top = 8.dp))
        } else {
            AnnualMatrixTable(annual, catMap)
        }
        Box(Modifier.height(16.dp))
    }
}

@Composable
private fun AnnualSummaryTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = AppColors.Surface)) {
        Column(Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = AppColors.Muted, maxLines = 1)
            Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = color, maxLines = 1)
        }
    }
}

/**
 * Sticky-left-column matrix: category names stay fixed on the left while
 * `Total` and `Jan..Dec` scroll horizontally.
 */
@Composable
private fun AnnualMatrixTable(annual: AnnualBreakdown, catMap: Map<Long, CategoryEntity>) {
    val scrollState = rememberScrollState()
    val rowHeight = 40.dp
    val colWidth = 76.dp
    val leftColWidth = 128.dp

    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp)) {
            // Sticky left column (Category names)
            Column(Modifier.width(leftColWidth)) {
                Box(Modifier.height(rowHeight), contentAlignment = Alignment.CenterStart) {
                    Text(stringResource(R.string.field_category), style = MaterialTheme.typography.labelSmall, color = AppColors.Muted, fontWeight = FontWeight.Bold)
                }
                Hairline()
                annual.rows.forEach { row ->
                    val cat = catMap[row.categoryId]
                    Row(Modifier.height(rowHeight).fillMaxWidth().padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        CategoryDot(cat, size = 8.dp)
                        Text(
                            cat?.let { categoryLabel(it) } ?: "",
                            Modifier.padding(start = 6.dp),
                            fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Hairline()
                }
                Box(Modifier.height(rowHeight), contentAlignment = Alignment.CenterStart) {
                    Text(stringResource(R.string.annual_total_month), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = AppColors.Purple)
                }
            }

            // Horizontally scrollable data columns (Total + Jan..Dec)
            Column(Modifier.weight(1f).horizontalScroll(scrollState)) {
                Row(Modifier.height(rowHeight), verticalAlignment = Alignment.CenterVertically) {
                    MatrixCell(stringResource(R.string.annual_total), colWidth, color = AppColors.Purple, bold = true)
                    Month.entries.forEach { m ->
                        MatrixCell(monthName(m, TextStyle.SHORT), colWidth, color = AppColors.Muted, bold = true)
                    }
                }
                Hairline()
                annual.rows.forEach { row ->
                    Row(Modifier.height(rowHeight), verticalAlignment = Alignment.CenterVertically) {
                        MatrixCell(Money.format(row.totalCents), colWidth, bold = true)
                        row.monthlyCents.forEach { cents ->
                            MatrixCell(if (cents == 0L) "·" else Money.format(cents), colWidth, color = if (cents == 0L) AppColors.Muted else AppColors.Cream)
                        }
                    }
                    Hairline()
                }
                Row(Modifier.height(rowHeight), verticalAlignment = Alignment.CenterVertically) {
                    MatrixCell(Money.format(annual.totalExpenseCents), colWidth, color = AppColors.Purple, bold = true)
                    annual.monthlyTotals.forEach { cents ->
                        MatrixCell(if (cents == 0L) "·" else Money.format(cents), colWidth, color = AppColors.Purple, bold = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun MatrixCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    color: Color = AppColors.Cream,
    bold: Boolean = false,
) {
    Text(
        text,
        Modifier.width(width).padding(horizontal = 4.dp),
        color = color,
        fontSize = 12.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.End,
        maxLines = 1,
    )
}

@Composable
private fun ClosingSectionLabel(title: String, hint: String) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
        if (hint.isNotEmpty()) Text(hint, style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
    }
}

@Composable
private fun ClosingCard(item: MonthClosing, dashed: Boolean) {
    val maxVal = max(item.incomeCents, item.expenseCents).coerceAtLeast(1L)
    val inRatio = (item.incomeCents.toFloat() / maxVal).coerceIn(0.08f, 1f)
    val outRatio = (item.expenseCents.toFloat() / maxVal).coerceIn(0.08f, 1f)
    val netColor = if (item.netCents >= 0) AppColors.Sage else AppColors.Salmon

    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
        border = if (dashed) BorderStroke(1.dp, AppColors.Muted.copy(alpha = 0.5f)) else null,
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${monthName(item.month.month)} ${item.month.year}", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                Text(
                    (if (item.netCents > 0) "+" else "") + Money.format(item.netCents),
                    fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = netColor,
                )
            }

            Row(Modifier.fillMaxWidth().height(58.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                ClosingBar(Money.format(item.incomeCents), inRatio, AppColors.Sage, Modifier.weight(1f))
                ClosingBar(Money.format(item.expenseCents), outRatio, AppColors.Salmon, Modifier.weight(1f))
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.closings_in_vs_out), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                item.budgetCents?.let { budget ->
                    val delta = item.budgetDeltaCents ?: 0L
                    val chipColor = when {
                        delta < 0 -> AppColors.Sage
                        delta == 0L -> AppColors.Mustard
                        else -> AppColors.Salmon
                    }
                    val chipText = when {
                        delta < 0 -> stringResource(R.string.closings_under, Money.format(-delta))
                        delta == 0L -> stringResource(R.string.closings_exact)
                        else -> stringResource(R.string.closings_over, Money.format(delta))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            stringResource(R.string.closings_budget_ref, Money.format(budget)),
                            style = MaterialTheme.typography.bodySmall, color = AppColors.Muted,
                        )
                        Text(
                            chipText,
                            color = AppColors.EnvelopeInk, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(chipColor).padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClosingBar(label: String, ratio: Float, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.height((58 * ratio).coerceAtLeast(22f).dp)
            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
            .background(color),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Text(
            label,
            color = AppColors.EnvelopeInk,
            fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            modifier = Modifier.padding(bottom = 4.dp, start = 4.dp, end = 4.dp),
        )
    }
}
