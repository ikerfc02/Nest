package com.cuentascasa.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.cuentascasa.app.MainActivity
import com.cuentascasa.app.R
import com.cuentascasa.app.data.AppDatabase
import com.cuentascasa.app.domain.ForecastCalculator
import com.cuentascasa.app.domain.Money
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/**
 * Home-screen widget showing the current month's net balance (income minus expenses),
 * income/expense totals, and remaining budget (or total balance when no budgets exist).
 */
class MonthlyBalanceWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val db = AppDatabase.create(context.applicationContext)
                val all = db.transactionDao().getAll()
                val budgets = db.budgetDao().getAll()

                val today = LocalDate.now()
                val currentMonth = YearMonth.from(today)
                val monthItems = all.filter { YearMonth.from(it.localDate) == currentMonth }
                val summary = ForecastCalculator.summarize(monthItems)

                val monthTitle = currentMonth.month
                    .getDisplayName(TextStyle.FULL, Locale.getDefault())
                    .replaceFirstChar { it.uppercase() } + " ${currentMonth.year}"

                val net = summary.balanceCents
                val netText = (if (net > 0) "+" else "") + Money.format(net)
                val netColor = if (net >= 0) COLOR_SAGE else COLOR_SALMON

                val monthBudgets = budgets.filter { it.yearMonth == currentMonth.toString() }
                val subtitle = if (monthBudgets.isNotEmpty()) {
                    val totalBudget = monthBudgets.sumOf {
                        it.limitCents + ForecastCalculator.budgetCarryOverCents(it.categoryId, budgets, all, currentMonth)
                    }
                    context.getString(R.string.widget_budget_left, Money.format(totalBudget - summary.expenseCents))
                } else {
                    val totalBalance = ForecastCalculator.currentBalance(all, today)
                    context.getString(R.string.widget_total_balance, Money.format(totalBalance))
                }

                val launchIntent = PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

                for (widgetId in appWidgetIds) {
                    val views = RemoteViews(context.packageName, R.layout.widget_monthly_balance).apply {
                        setTextViewText(R.id.widget_month, monthTitle)
                        setTextViewText(R.id.widget_balance, netText)
                        setTextColor(R.id.widget_balance, netColor)
                        setTextViewText(R.id.widget_subtitle, subtitle)
                        setTextViewText(R.id.widget_income, "↑ ${Money.format(summary.incomeCents)}")
                        setTextViewText(R.id.widget_expense, "↓ ${Money.format(summary.expenseCents)}")
                        setOnClickPendingIntent(R.id.widget_root, launchIntent)
                    }
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val COLOR_SAGE = Color.parseColor("#8FBF9F")
        private val COLOR_SALMON = Color.parseColor("#F4A28C")

        /** Triggers an immediate refresh of all active [MonthlyBalanceWidget] instances. */
        fun requestUpdate(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, MonthlyBalanceWidget::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val intent = Intent(context, MonthlyBalanceWidget::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            context.sendBroadcast(intent)
        }
    }
}
