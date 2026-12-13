package com.cuentascasa.app

import android.app.Application
import com.cuentascasa.app.data.AppDatabase
import com.cuentascasa.app.data.FinanceRepository
import com.cuentascasa.app.data.cloud.CloudSync
import com.cuentascasa.app.notifications.FinanceNotifications

/**
 * Application class. Owns the app-wide singletons (manual dependency injection).
 * Language follows the system locale automatically (Spanish via `values-es`, English by default).
 */
class CuentasCasaApp : Application() {
    /** Lazily created repository shared by all screens. */
    val repository: FinanceRepository by lazy { FinanceRepository(AppDatabase.create(this)) }

    /** Lazily created optional Firebase sync manager. */
    val cloudSync: CloudSync by lazy { CloudSync(this) }

    override fun onCreate() {
        super.onCreate()
        FinanceNotifications.createChannel(this)
        FinanceNotifications.syncSchedule(this)
    }
}
