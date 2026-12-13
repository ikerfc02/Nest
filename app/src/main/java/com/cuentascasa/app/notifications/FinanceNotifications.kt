package com.cuentascasa.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.cuentascasa.app.MainActivity
import com.cuentascasa.app.R
import com.cuentascasa.app.data.AppDatabase
import com.cuentascasa.app.data.NotificationPrefs
import com.cuentascasa.app.domain.ForecastCalculator
import com.cuentascasa.app.domain.Money
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Background worker that runs once a day and posts:
 * - the weekly expense-entry reminder on Sundays, and
 * - the month-end summary on the last day of the month,
 * according to [NotificationPrefs].
 */
class FinanceNotificationWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!FinanceNotifications.canPost(context)) return Result.success()

        val prefs = NotificationPrefs(context)
        val today = LocalDate.now()

        if (prefs.weeklyReminderEnabled && today.dayOfWeek == DayOfWeek.SUNDAY) {
            val weekKey = "${today.year}-W${today.get(WeekFields.ISO.weekOfWeekBasedYear())}"
            if (prefs.lastWeeklySentKey != weekKey) {
                FinanceNotifications.postWeeklyReminder(context)
                prefs.lastWeeklySentKey = weekKey
            }
        }

        if (prefs.monthlySummaryEnabled && today.dayOfMonth == today.lengthOfMonth()) {
            val month = YearMonth.from(today)
            val monthKey = month.toString()
            if (prefs.lastMonthlySentKey != monthKey) {
                val all = AppDatabase.create(context).transactionDao().getAll()
                val monthItems = all.filter { YearMonth.from(it.localDate) == month }
                val summary = ForecastCalculator.summarize(monthItems)
                FinanceNotifications.postMonthlySummary(
                    context = context,
                    month = month,
                    incomeCents = summary.incomeCents,
                    expenseCents = summary.expenseCents,
                    balanceCents = summary.balanceCents,
                )
                prefs.lastMonthlySentKey = monthKey
            }
        }

        // End-of-month reminder (last 3 days of month) to set up next month's budgets.
        if (prefs.budgetReminderEnabled && today.dayOfMonth >= today.lengthOfMonth() - 2) {
            val nextMonth = YearMonth.from(today).plusMonths(1)
            val nextKey = nextMonth.toString()
            if (prefs.lastBudgetReminderSentKey != nextKey) {
                val nextBudgets = AppDatabase.create(context).budgetDao().getForMonth(nextKey)
                if (nextBudgets.isEmpty()) {
                    FinanceNotifications.postBudgetReminder(context, nextMonth)
                }
                prefs.lastBudgetReminderSentKey = nextKey
            }
        }

        return Result.success()
    }
}

/** Manages the notification channel, WorkManager scheduling, and posting notifications. */
object FinanceNotifications {
    private const val CHANNEL_ID = "nest_reminders"
    private const val WORK_NAME = "nest_daily_notification_check"
    private const val WEEKLY_NOTIFICATION_ID = 1001
    private const val MONTHLY_NOTIFICATION_ID = 1002
    private const val BUDGET_REMINDER_NOTIFICATION_ID = 1003

    /** Creates the notification channel (safe to call repeatedly). */
    fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notif_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }

    /** Returns true when the app is allowed to post notifications on this device. */
    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /**
     * Schedules the daily check if at least one notification type is enabled,
     * or cancels it when both are disabled.
     */
    fun syncSchedule(context: Context) {
        val prefs = NotificationPrefs(context)
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!prefs.weeklyReminderEnabled && !prefs.monthlySummaryEnabled && !prefs.budgetReminderEnabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }

        // Aim for 20:00 local time so reminders arrive in the evening.
        val now = LocalDateTime.now()
        var target = now.toLocalDate().atTime(LocalTime.of(20, 0))
        if (!target.isAfter(now)) target = target.plusDays(1)
        val initialDelayMinutes = Duration.between(now, target).toMinutes().coerceAtLeast(1)

        val request = PeriodicWorkRequestBuilder<FinanceNotificationWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
            .build()

        workManager.enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    /** Posts the Sunday reminder to log any pending expenses from the week. */
    fun postWeeklyReminder(context: Context) {
        createChannel(context)
        post(
            context = context,
            id = WEEKLY_NOTIFICATION_ID,
            title = context.getString(R.string.notif_weekly_title),
            text = context.getString(R.string.notif_weekly_body),
        )
    }

    /** Posts the end-of-month financial summary notification. */
    fun postMonthlySummary(
        context: Context,
        month: YearMonth,
        incomeCents: Long,
        expenseCents: Long,
        balanceCents: Long,
    ) {
        createChannel(context)
        val monthName = month.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
            .replaceFirstChar { it.uppercase() }
        val signedBalance = (if (balanceCents > 0) "+" else "") + Money.format(balanceCents)
        post(
            context = context,
            id = MONTHLY_NOTIFICATION_ID,
            title = context.getString(R.string.notif_monthly_title, monthName),
            text = context.getString(
                R.string.notif_monthly_body,
                signedBalance,
                Money.format(incomeCents),
                Money.format(expenseCents),
            ),
        )
    }

    /** Posts the end-of-month reminder to create next month's envelopes/budgets. */
    fun postBudgetReminder(context: Context, nextMonth: YearMonth) {
        createChannel(context)
        val monthName = nextMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
            .replaceFirstChar { it.uppercase() }
        post(
            context = context,
            id = BUDGET_REMINDER_NOTIFICATION_ID,
            title = context.getString(R.string.notif_budget_title, monthName),
            text = context.getString(R.string.notif_budget_body),
        )
    }

    private fun post(context: Context, id: Int, title: String, text: String) {
        if (!canPost(context)) return
        val launchIntent = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(launchIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(id, notification)
    }
}
