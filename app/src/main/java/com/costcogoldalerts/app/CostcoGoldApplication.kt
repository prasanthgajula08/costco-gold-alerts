package com.costcogoldalerts.app

import android.app.Application
import com.costcogoldalerts.app.data.AppPreferences
import com.costcogoldalerts.app.data.CostcoGoldRepository
import com.costcogoldalerts.app.update.GitHubAppUpdater
import com.costcogoldalerts.app.worker.AlertNotifier
import com.costcogoldalerts.app.worker.InventoryCheckWorker

class CostcoGoldApplication : Application() {
    lateinit var preferences: AppPreferences
        private set

    lateinit var repository: CostcoGoldRepository
        private set

    lateinit var appUpdater: GitHubAppUpdater
        private set

    override fun onCreate() {
        super.onCreate()
        preferences = AppPreferences(this)
        repository = CostcoGoldRepository(preferences)
        appUpdater = GitHubAppUpdater()

        AlertNotifier.ensureChannel(this)
        val settings = preferences.settings.value
        InventoryCheckWorker.syncSchedule(
            context = this,
            enabled = settings.backgroundAlertsEnabled,
            intervalMinutes = settings.pollIntervalMinutes
        )
    }
}
