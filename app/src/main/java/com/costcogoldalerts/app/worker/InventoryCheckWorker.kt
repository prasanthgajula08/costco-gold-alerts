package com.costcogoldalerts.app.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.costcogoldalerts.app.CostcoGoldApplication
import com.costcogoldalerts.app.model.AlertHistoryItem
import java.util.concurrent.TimeUnit

class InventoryCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? CostcoGoldApplication ?: return Result.failure()
        val prefs = app.preferences
        val repo = app.repository
        val settings = prefs.settings.value

        val watchedWarehouses = prefs.watchedWarehouses.value
        val watchedProducts = prefs.watchedProducts.value
        val shouldCheckOnline = watchedProducts.isNotEmpty() || settings.notifyOnLowPremiumOnline

        if (watchedWarehouses.isEmpty() && !shouldCheckOnline) {
            prefs.updateSettings {
                it.copy(
                    lastBackgroundCheckMs = System.currentTimeMillis(),
                    lastBackgroundSummary = "No watched warehouses or items configured"
                )
            }
            return Result.success()
        }

        var alertsFired = 0
        var warehousesChecked = 0
        var onlineCheckedCount = 0

        // 1. Check watched warehouses efficiently via the public in-stock feed first
        if (watchedWarehouses.isNotEmpty()) {
            val feedResult = repo.fetchWarehouses()
            val inStockBySlug = feedResult.getOrNull()?.warehouses?.associateBy { it.slug }.orEmpty()

            for (watched in watchedWarehouses) {
                val fromFeed = inStockBySlug[watched.slug]
                val currentGoldCount: Int
                val scannedDisplay: String

                if (fromFeed != null) {
                    currentGoldCount = fromFeed.goldCount
                    scannedDisplay = fromFeed.lastScannedDisplay
                } else {
                    val detail = repo.fetchWarehouseDetail(watched.slug).getOrNull()
                    if (detail != null) {
                        currentGoldCount = detail.goldSection?.inStockCount ?: 0
                        scannedDisplay = detail.lastScannedDisplay
                    } else {
                        continue
                    }
                }

                warehousesChecked++
                if (currentGoldCount > watched.lastKnownGoldCount && currentGoldCount > 0) {
                    val noun = if (currentGoldCount == 1) "gold item" else "gold items"
                    val title = "Costco ${watched.name} has gold in stock"
                    val body = "$currentGoldCount $noun recorded in stock (${watched.cityState} · #${watched.storeNumber})"
                    val notifId = ("wh:${watched.slug}").hashCode()
                    AlertNotifier.sendRestockNotification(
                        context = applicationContext,
                        notificationId = notifId,
                        title = title,
                        body = body,
                        targetType = "warehouse",
                        targetId = watched.slug
                    )
                    prefs.recordAlert(
                        AlertHistoryItem(
                            id = "wh-${watched.slug}-${System.currentTimeMillis()}",
                            title = title,
                            body = body,
                            timestampMs = System.currentTimeMillis(),
                            targetType = "warehouse",
                            targetId = watched.slug
                        )
                    )
                    alertsFired++
                }
                prefs.updateWatchedWarehouseState(watched.slug, currentGoldCount, scannedDisplay)
            }
        }

        // 2. Check watched online SKUs and optional low-premium online alert
        if (shouldCheckOnline) {
            val onlinePage = repo.fetchOnlineInventory().getOrNull()
            if (onlinePage != null) {
                onlineCheckedCount = onlinePage.inStockItems.size
                val inStockById = onlinePage.inStockItems.associateBy { it.itemId }

                for (watched in watchedProducts) {
                    val live = inStockById[watched.itemId]
                    val nowInStock = live != null
                    if (nowInStock && !watched.lastKnownInStock) {
                        val title = "${live!!.name} back in stock!"
                        val body = "${live.priceDisplay} (${live.premiumDisplay}) on Costco.com"
                        val notifId = ("prod:${watched.itemId}").hashCode()
                        AlertNotifier.sendRestockNotification(
                            context = applicationContext,
                            notificationId = notifId,
                            title = title,
                            body = body,
                            targetType = "product",
                            targetId = watched.itemId
                        )
                        prefs.recordAlert(
                            AlertHistoryItem(
                                id = "prod-${watched.itemId}-${System.currentTimeMillis()}",
                                title = title,
                                body = body,
                                timestampMs = System.currentTimeMillis(),
                                targetType = "product",
                                targetId = watched.itemId
                            )
                        )
                        alertsFired++
                    }
                    prefs.updateWatchedProductState(
                        itemId = watched.itemId,
                        inStock = nowInStock,
                        price = live?.priceDisplay.orEmpty(),
                        premium = live?.premiumDisplay.orEmpty()
                    )
                }

                if (settings.notifyOnLowPremiumOnline) {
                    val threshold = settings.maxOnlinePremiumPercent
                    val matching = onlinePage.inStockItems.filter { item ->
                        val p = item.premiumPercent
                        p != null && p <= threshold
                    }
                    val prevIds = prefs.getLastLowPremiumNotifiedIds()
                    val newHits = matching.filterNot { it.itemId in prevIds }
                    for (item in newHits.take(3)) {
                        val title = "Low-premium gold online (${item.premiumDisplay})"
                        val body = "${item.name} — ${item.priceDisplay} on Costco.com"
                        AlertNotifier.sendRestockNotification(
                            context = applicationContext,
                            notificationId = ("low:${item.itemId}").hashCode(),
                            title = title,
                            body = body,
                            targetType = "product",
                            targetId = item.itemId
                        )
                        prefs.recordAlert(
                            AlertHistoryItem(
                                id = "low-${item.itemId}-${System.currentTimeMillis()}",
                                title = title,
                                body = body,
                                timestampMs = System.currentTimeMillis(),
                                targetType = "product",
                                targetId = item.itemId
                            )
                        )
                        alertsFired++
                    }
                    prefs.setLastLowPremiumNotifiedIds(matching.map { it.itemId }.toSet())
                }
            }
        }

        val summary = buildString {
            append("Checked $warehousesChecked warehouse(s)")
            if (shouldCheckOnline) append(" · $onlineCheckedCount online in-stock")
            if (alertsFired > 0) append(" · $alertsFired alert(s)")
        }
        prefs.updateSettings {
            it.copy(
                lastBackgroundCheckMs = System.currentTimeMillis(),
                lastBackgroundSummary = summary
            )
        }

        return Result.success()
    }

    companion object {
        private const val UNIQUE_PERIODIC_WORK = "costco_gold_periodic_inventory_check"

        fun syncSchedule(context: Context, enabled: Boolean, intervalMinutes: Int) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
                return
            }

            val safeMinutes = intervalMinutes.coerceAtLeast(15).toLong()
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<InventoryCheckWorker>(
                safeMinutes,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

            wm.enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun runNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<InventoryCheckWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueue(request)
        }
    }
}
