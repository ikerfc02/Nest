package com.cuentascasa.app.data

import android.content.Context

/**
 * Lightweight local preferences for reminder notifications.
 */
class NotificationPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("nest_prefs", Context.MODE_PRIVATE)

    /** Whether the Sunday weekly expense-entry reminder is enabled. */
    var weeklyReminderEnabled: Boolean
        get() = prefs.getBoolean(KEY_WEEKLY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_WEEKLY_ENABLED, value).apply()

    /** Whether the end-of-month financial summary notification is enabled. */
    var monthlySummaryEnabled: Boolean
        get() = prefs.getBoolean(KEY_MONTHLY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_MONTHLY_ENABLED, value).apply()

    /** ISO week key (e.g. `"2026-W50"`) of the last sent weekly reminder. */
    var lastWeeklySentKey: String?
        get() = prefs.getString(KEY_LAST_WEEKLY, null)
        set(value) = prefs.edit().putString(KEY_LAST_WEEKLY, value).apply()

    /** YearMonth key (e.g. `"2026-12"`) of the last sent monthly summary. */
    var lastMonthlySentKey: String?
        get() = prefs.getString(KEY_LAST_MONTHLY, null)
        set(value) = prefs.edit().putString(KEY_LAST_MONTHLY, value).apply()

    /** Whether biometric / device PIN lock is required when opening the app. */
    var biometricLockEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC_LOCK, false)
        set(value) = prefs.edit().putBoolean(KEY_BIOMETRIC_LOCK, value).apply()

    /** Whether the end-of-month reminder to create next month's budgets is enabled. */
    var budgetReminderEnabled: Boolean
        get() = prefs.getBoolean(KEY_BUDGET_REMINDER, false)
        set(value) = prefs.edit().putBoolean(KEY_BUDGET_REMINDER, value).apply()

    /** YearMonth key (e.g. `"2026-12"`) of the last sent budget-creation reminder. */
    var lastBudgetReminderSentKey: String?
        get() = prefs.getString(KEY_LAST_BUDGET_REMINDER, null)
        set(value) = prefs.edit().putString(KEY_LAST_BUDGET_REMINDER, value).apply()

    /** Whether list rows (Movements, Fixed, Forecast) show the description as the primary title. */
    var preferDescriptionTitle: Boolean
        get() = prefs.getBoolean(KEY_PREFER_DESC_TITLE, false)
        set(value) = prefs.edit().putBoolean(KEY_PREFER_DESC_TITLE, value).apply()

    /** Persisted order of home screen card IDs. */
    var homeCardOrder: List<String>
        get() {
            val raw = prefs.getString(KEY_HOME_CARD_ORDER, null).orEmpty()
            val saved = raw.split(',').map { it.trim() }.filter { it in DEFAULT_HOME_CARD_ORDER }
            return saved + DEFAULT_HOME_CARD_ORDER.filter { it !in saved }
        }
        set(value) {
            val clean = value.filter { it in DEFAULT_HOME_CARD_ORDER }.distinct()
            prefs.edit().putString(KEY_HOME_CARD_ORDER, clean.joinToString(",")).apply()
        }

    companion object {
        val DEFAULT_HOME_CARD_ORDER = listOf(
            "net_worth",
            "day_strip",
            "envelopes",
            "pending_recurring",
            "forecast_shortcut",
            "breakdown",
            "forecast_table",
            "monthly_summary",
        )
        private const val KEY_WEEKLY_ENABLED = "weekly_reminder_enabled"
        private const val KEY_MONTHLY_ENABLED = "monthly_summary_enabled"
        private const val KEY_LAST_WEEKLY = "last_weekly_sent_key"
        private const val KEY_LAST_MONTHLY = "last_monthly_sent_key"
        private const val KEY_BIOMETRIC_LOCK = "biometric_lock_enabled"
        private const val KEY_BUDGET_REMINDER = "budget_reminder_enabled"
        private const val KEY_LAST_BUDGET_REMINDER = "last_budget_reminder_sent_key"
        private const val KEY_PREFER_DESC_TITLE = "prefer_description_title"
        private const val KEY_HOME_CARD_ORDER = "home_card_order"
    }
}
