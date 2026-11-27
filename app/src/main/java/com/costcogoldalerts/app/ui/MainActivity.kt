package com.costcogoldalerts.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.costcogoldalerts.app.BuildConfig
import com.costcogoldalerts.app.CostcoGoldApplication
import com.costcogoldalerts.app.model.OnlineProductDetail
import com.costcogoldalerts.app.model.OnlineProductSummary
import com.costcogoldalerts.app.model.WarehouseDetail
import com.costcogoldalerts.app.model.WarehouseSummary
import com.costcogoldalerts.app.model.WatchedOnlineProduct
import com.costcogoldalerts.app.model.WatchedWarehouse
import com.costcogoldalerts.app.ui.screens.OnlineInventoryUiState
import com.costcogoldalerts.app.ui.screens.OnlineProductDetailScreen
import com.costcogoldalerts.app.ui.screens.WarehouseDetailScreen
import com.costcogoldalerts.app.ui.screens.WarehousesUiState
import com.costcogoldalerts.app.ui.theme.CostcoGoldTheme
import com.costcogoldalerts.app.update.InstallLaunchResult
import com.costcogoldalerts.app.update.ReleaseUpdateInfo
import com.costcogoldalerts.app.update.UpdateStatus
import com.costcogoldalerts.app.worker.AlertNotifier
import com.costcogoldalerts.app.worker.InventoryCheckWorker
import kotlinx.coroutines.launch
import java.io.File

private sealed interface DetailRoute {
    data class Warehouse(val slug: String) : DetailRoute
    data class Product(val itemId: String) : DetailRoute
}

class MainActivity : ComponentActivity() {

    private var activeTab by mutableStateOf(MainTab.WAREHOUSES)
    private val detailBackStack = mutableStateListOf<DetailRoute>()

    private var warehousesState by mutableStateOf(WarehousesUiState())
    private var onlineState by mutableStateOf(OnlineInventoryUiState())

    private var warehouseDetailCache by mutableStateOf<Map<String, WarehouseDetail>>(emptyMap())
    private var loadingWarehouseSlug by mutableStateOf<String?>(null)
    private var warehouseDetailError by mutableStateOf<String?>(null)

    private var productDetailCache by mutableStateOf<Map<String, OnlineProductDetail>>(emptyMap())
    private var loadingProductId by mutableStateOf<String?>(null)
    private var productDetailError by mutableStateOf<String?>(null)

    private var isCheckingWatchlist by mutableStateOf(false)
    private var isSyncingParserRules by mutableStateOf(false)
    private var hasNotificationPermission by mutableStateOf(true)

    private var updateStatus by mutableStateOf<UpdateStatus>(UpdateStatus.Idle)
    private var pendingDownloadedApk: File? = null
    private var awaitingInstallPermission: Boolean = false
    private var lastAutoUpdateCheckMs: Long = 0L

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        Toast.makeText(
            this,
            if (granted) "Restock notifications enabled" else "Notifications denied — enable in system settings",
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        hasNotificationPermission = AlertNotifier.hasNotificationPermission(this)
        handleDeepLinkIntent(intent)

        val app = application as CostcoGoldApplication

        // Silently sync OTA parser rules on launch so selector fixes roll out without APK updates
        lifecycleScope.launch {
            app.repository.syncRemoteParserConfig(app.preferences.settings.value.updateRepoSlug)
        }

        // Kick off initial live loads in parallel
        loadWarehouses(page = 1, append = false)
        loadOnlineInventory(page = 1, append = false)

        setContent {
            val settings by app.preferences.settings.collectAsState()
            val parserHealth by app.preferences.parserHealth.collectAsState()
            val watchedWarehouses by app.preferences.watchedWarehouses.collectAsState()
            val watchedProducts by app.preferences.watchedProducts.collectAsState()
            val alertHistory by app.preferences.alertHistory.collectAsState()

            CostcoGoldTheme(
                themeMode = settings.themeMode,
                useDynamicColor = settings.useDynamicColor
            ) {
                BackHandler(enabled = detailBackStack.isNotEmpty()) {
                    detailBackStack.removeAt(detailBackStack.lastIndex)
                }

                val currentDetail = detailBackStack.lastOrNull()
                if (currentDetail != null) {
                    when (currentDetail) {
                        is DetailRoute.Warehouse -> {
                            val slug = currentDetail.slug
                            WarehouseDetailScreen(
                                slug = slug,
                                detail = warehouseDetailCache[slug],
                                isLoading = loadingWarehouseSlug == slug,
                                error = warehouseDetailError,
                                isWatched = watchedWarehouses.any { it.slug == slug },
                                watchedSlugs = watchedWarehouses.map { it.slug }.toSet(),
                                onBack = { detailBackStack.removeAt(detailBackStack.lastIndex) },
                                onRefresh = { loadWarehouseDetail(slug, force = true) },
                                onToggleWatch = { d ->
                                    val added = app.preferences.toggleWatchWarehouse(
                                        WatchedWarehouse(
                                            slug = d.slug,
                                            storeNumber = d.storeNumber,
                                            name = d.name,
                                            cityState = d.cityState,
                                            lastKnownGoldCount = d.goldSection?.inStockCount ?: 0,
                                            lastKnownScannedDisplay = d.lastScannedDisplay
                                        )
                                    )
                                    Toast.makeText(
                                        this,
                                        if (added) "Watching ${d.name}" else "Removed ${d.name} from watchlist",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onOpenUrl = { openExternalUrl(it) },
                                onCallPhone = { dialPhone(it) },
                                onOpenProduct = { openProductDetail(it) },
                                onOpenNearbyWarehouse = { openWarehouseDetail(it.slug) },
                                onToggleWatchNearby = { toggleWatchWarehouseSummary(it) }
                            )
                        }

                        is DetailRoute.Product -> {
                            val itemId = currentDetail.itemId
                            OnlineProductDetailScreen(
                                itemId = itemId,
                                detail = productDetailCache[itemId],
                                isLoading = loadingProductId == itemId,
                                error = productDetailError,
                                isWatched = watchedProducts.any { it.itemId == itemId },
                                defaultExecRewards = settings.executiveRewardsEnabled,
                                defaultVisaCashback = settings.visaCashbackEnabled,
                                onBack = { detailBackStack.removeAt(detailBackStack.lastIndex) },
                                onRefresh = { loadProductDetail(itemId, force = true) },
                                onToggleWatch = { d ->
                                    val added = app.preferences.toggleWatchProduct(
                                        WatchedOnlineProduct(
                                            itemId = d.itemId,
                                            name = d.name,
                                            lastKnownInStock = d.isInStock,
                                            lastKnownPrice = d.priceDisplay,
                                            lastKnownPremium = d.premiumDisplay
                                        )
                                    )
                                    Toast.makeText(
                                        this,
                                        if (added) "Watching ${d.name}" else "Removed from watchlist",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onOpenUrl = { openExternalUrl(it) }
                            )
                        }
                    }
                } else {
                    MainScreen(
                        activeTab = activeTab,
                        onSelectTab = { activeTab = it },
                        warehousesState = warehousesState,
                        onlineState = onlineState,
                        watchedWarehouses = watchedWarehouses,
                        watchedProducts = watchedProducts,
                        alertHistory = alertHistory,
                        settings = settings,
                        parserHealth = parserHealth,
                        isSyncingParserRules = isSyncingParserRules,
                        updateStatus = updateStatus,
                        isCheckingWatchlist = isCheckingWatchlist,
                        hasNotificationPermission = hasNotificationPermission,
                        onQueryChange = { q ->
                            warehousesState = warehousesState.copy(query = q)
                        },
                        onSubmitWarehouseSearch = {
                            loadWarehouses(page = 1, append = false)
                        },
                        onSelectState = { stateCode ->
                            warehousesState = warehousesState.copy(selectedState = stateCode)
                            loadWarehouses(page = 1, append = false)
                        },
                        onToggleInStockOnly = {
                            warehousesState = warehousesState.copy(
                                inStockOnlyLocalFilter = !warehousesState.inStockOnlyLocalFilter
                            )
                        },
                        onRefreshWarehouses = {
                            loadWarehouses(page = 1, append = false)
                        },
                        onLoadMoreWarehouses = {
                            loadWarehouses(page = warehousesState.currentPage + 1, append = true)
                        },
                        onOpenWarehouse = { openWarehouseDetail(it) },
                        onToggleWatchWarehouseSummary = { toggleWatchWarehouseSummary(it) },
                        onChangeOnlineSort = { sort ->
                            onlineState = onlineState.copy(availableSort = sort)
                            loadOnlineInventory(page = 1, append = false)
                        },
                        onSoldQueryChange = { q ->
                            onlineState = onlineState.copy(soldQuery = q)
                        },
                        onSubmitSoldSearch = {
                            loadOnlineInventory(page = 1, append = false)
                        },
                        onRefreshOnline = {
                            loadOnlineInventory(page = 1, append = false)
                        },
                        onLoadMoreOutOfStock = {
                            loadOnlineInventory(page = onlineState.outOfStockPage + 1, append = true)
                        },
                        onOpenProduct = { openProductDetail(it) },
                        onToggleWatchProductSummary = { toggleWatchProductSummary(it) },
                        onCheckWatchlistNow = { runManualWatchlistCheck() },
                        onRemoveWatchedWarehouse = { w ->
                            app.preferences.toggleWatchWarehouse(w)
                        },
                        onRemoveWatchedProduct = { p ->
                            app.preferences.toggleWatchProduct(p)
                        },
                        onClearAlertHistory = {
                            app.preferences.clearAlertHistory()
                        },
                        onUpdateSettings = { transform ->
                            app.preferences.updateSettings(transform)
                            val updated = app.preferences.settings.value
                            InventoryCheckWorker.syncSchedule(
                                context = this,
                                enabled = updated.backgroundAlertsEnabled,
                                intervalMinutes = updated.pollIntervalMinutes
                            )
                        },
                        onSyncParserRules = { syncParserRulesManually() },
                        onRequestNotificationPermission = { requestNotifications() },
                        onSendTestNotification = { sendTestNotification() },
                        onCheckForUpdates = { checkForUpdates(manual = true) },
                        onInstallUpdate = { downloadAndInstallUpdate() },
                        onOpenUrl = { openExternalUrl(it) }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDeepLinkIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        hasNotificationPermission = AlertNotifier.hasNotificationPermission(this)
        resumePendingInstallIfPermitted()
        val app = application as CostcoGoldApplication
        if (app.preferences.settings.value.autoCheckUpdates) {
            checkForUpdates(manual = false)
        }
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val targetType = intent?.getStringExtra(AlertNotifier.EXTRA_TARGET_TYPE) ?: return
        val targetId = intent.getStringExtra(AlertNotifier.EXTRA_TARGET_ID) ?: return
        when (targetType) {
            "warehouse" -> openWarehouseDetail(targetId)
            "product" -> openProductDetail(targetId)
        }
    }

    private fun openWarehouseDetail(slug: String) {
        detailBackStack.add(DetailRoute.Warehouse(slug))
        loadWarehouseDetail(slug, force = false)
    }

    private fun openProductDetail(itemId: String) {
        detailBackStack.add(DetailRoute.Product(itemId))
        loadProductDetail(itemId, force = false)
    }

    private fun loadWarehouses(page: Int, append: Boolean) {
        val app = application as CostcoGoldApplication
        val query = warehousesState.query
        val stateCode = warehousesState.selectedState

        warehousesState = if (append) {
            warehousesState.copy(isLoadingMore = true, error = null)
        } else {
            warehousesState.copy(isLoading = true, error = null)
        }

        lifecycleScope.launch {
            val result = app.repository.fetchWarehouses(query = query, state = stateCode, page = page)
            result.onSuccess { data ->
                val merged = if (append) {
                    (warehousesState.warehouses + data.warehouses).distinctBy { it.slug }
                } else {
                    data.warehouses
                }
                warehousesState = warehousesState.copy(
                    warehouses = merged,
                    totalCount = data.totalMatchingCount,
                    currentPage = data.currentPage,
                    hasNextPage = data.hasNextPage,
                    sectionTitle = data.sectionTitle,
                    isLoading = false,
                    isLoadingMore = false,
                    error = null
                )
            }.onFailure { err ->
                warehousesState = warehousesState.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    error = err.message ?: "Network error"
                )
            }
        }
    }

    private fun loadWarehouseDetail(slug: String, force: Boolean) {
        if (!force && warehouseDetailCache.containsKey(slug)) return
        val app = application as CostcoGoldApplication
        loadingWarehouseSlug = slug
        warehouseDetailError = null

        lifecycleScope.launch {
            val result = app.repository.fetchWarehouseDetail(slug)
            if (loadingWarehouseSlug == slug) loadingWarehouseSlug = null
            result.onSuccess { detail ->
                warehouseDetailCache = warehouseDetailCache + (slug to detail)
                // Keep watched store metadata fresh
                if (app.preferences.watchedWarehouses.value.any { it.slug == slug }) {
                    app.preferences.updateWatchedWarehouseState(
                        slug = slug,
                        goldCount = detail.goldSection?.inStockCount ?: 0,
                        scannedDisplay = detail.lastScannedDisplay
                    )
                }
            }.onFailure { err ->
                warehouseDetailError = err.message ?: "Could not load warehouse details"
            }
        }
    }

    private fun loadOnlineInventory(page: Int, append: Boolean) {
        val app = application as CostcoGoldApplication
        val sort = onlineState.availableSort
        val soldQuery = onlineState.soldQuery

        onlineState = if (append) {
            onlineState.copy(isLoadingMore = true, error = null)
        } else {
            onlineState.copy(isLoading = true, error = null)
        }

        lifecycleScope.launch {
            val result = app.repository.fetchOnlineInventory(
                availableSort = sort,
                soldQuery = soldQuery,
                page = page
            )
            result.onSuccess { data ->
                val mergedOos = if (append) {
                    (onlineState.outOfStockItems + data.outOfStockItems).distinctBy { it.itemId }
                } else {
                    data.outOfStockItems
                }
                onlineState = onlineState.copy(
                    page = data,
                    outOfStockItems = mergedOos,
                    outOfStockPage = data.currentOutOfStockPage,
                    hasMoreOutOfStock = data.hasMoreOutOfStock,
                    isLoading = false,
                    isLoadingMore = false,
                    error = null
                )
            }.onFailure { err ->
                onlineState = onlineState.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    error = err.message ?: "Network error"
                )
            }
        }
    }

    private fun loadProductDetail(itemId: String, force: Boolean) {
        if (!force && productDetailCache.containsKey(itemId)) return
        val app = application as CostcoGoldApplication
        loadingProductId = itemId
        productDetailError = null

        lifecycleScope.launch {
            val result = app.repository.fetchOnlineProductDetail(itemId)
            if (loadingProductId == itemId) loadingProductId = null
            result.onSuccess { detail ->
                productDetailCache = productDetailCache + (itemId to detail)
                if (app.preferences.watchedProducts.value.any { it.itemId == itemId }) {
                    app.preferences.updateWatchedProductState(
                        itemId = itemId,
                        inStock = detail.isInStock,
                        price = detail.priceDisplay,
                        premium = detail.premiumDisplay
                    )
                }
            }.onFailure { err ->
                productDetailError = err.message ?: "Could not load product details"
            }
        }
    }

    private fun toggleWatchWarehouseSummary(warehouse: WarehouseSummary) {
        val app = application as CostcoGoldApplication
        val added = app.preferences.toggleWatchWarehouse(
            WatchedWarehouse(
                slug = warehouse.slug,
                storeNumber = warehouse.storeNumber,
                name = warehouse.name,
                cityState = warehouse.cityState,
                lastKnownGoldCount = warehouse.goldCount,
                lastKnownScannedDisplay = warehouse.lastScannedDisplay
            )
        )
        Toast.makeText(
            this,
            if (added) "Watching ${warehouse.name} for restocks" else "Removed ${warehouse.name}",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun toggleWatchProductSummary(item: OnlineProductSummary) {
        val app = application as CostcoGoldApplication
        val added = app.preferences.toggleWatchProduct(
            WatchedOnlineProduct(
                itemId = item.itemId,
                name = item.name,
                lastKnownInStock = item.isInStock,
                lastKnownPrice = item.priceDisplay,
                lastKnownPremium = item.premiumDisplay
            )
        )
        Toast.makeText(
            this,
            if (added) "Watching ${item.name}" else "Removed ${item.name}",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun syncParserRulesManually() {
        val app = application as CostcoGoldApplication
        val repo = app.preferences.settings.value.updateRepoSlug
        isSyncingParserRules = true
        lifecycleScope.launch {
            val res = app.repository.syncRemoteParserConfig(repo)
            isSyncingParserRules = false
            res.onSuccess { cfg ->
                Toast.makeText(
                    this@MainActivity,
                    "Synced parser rules (v${cfg.schemaVersion} · ${cfg.updatedAt})",
                    Toast.LENGTH_SHORT
                ).show()
                loadWarehouses(page = 1, append = false)
                loadOnlineInventory(page = 1, append = false)
            }.onFailure { err ->
                Toast.makeText(
                    this@MainActivity,
                    "Using built-in + semantic rules (${err.message})",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun runManualWatchlistCheck() {
        val app = application as CostcoGoldApplication
        isCheckingWatchlist = true
        InventoryCheckWorker.runNow(this)
        lifecycleScope.launch {
            // Also refresh watched stores immediately in foreground for snappy feedback
            val watched = app.preferences.watchedWarehouses.value
            val feed = app.repository.fetchWarehouses().getOrNull()?.warehouses?.associateBy { it.slug }.orEmpty()
            for (wh in watched) {
                val fromFeed = feed[wh.slug]
                if (fromFeed != null) {
                    app.preferences.updateWatchedWarehouseState(wh.slug, fromFeed.goldCount, fromFeed.lastScannedDisplay)
                } else {
                    val detail = app.repository.fetchWarehouseDetail(wh.slug).getOrNull()
                    if (detail != null) {
                        app.preferences.updateWatchedWarehouseState(
                            wh.slug,
                            detail.goldSection?.inStockCount ?: 0,
                            detail.lastScannedDisplay
                        )
                    }
                }
            }
            val online = app.repository.fetchOnlineInventory().getOrNull()
            if (online != null) {
                val byId = online.inStockItems.associateBy { it.itemId }
                for (prod in app.preferences.watchedProducts.value) {
                    val live = byId[prod.itemId]
                    app.preferences.updateWatchedProductState(
                        itemId = prod.itemId,
                        inStock = live != null,
                        price = live?.priceDisplay.orEmpty(),
                        premium = live?.premiumDisplay.orEmpty()
                    )
                }
            }
            isCheckingWatchlist = false
            Toast.makeText(this@MainActivity, "Watchlist refreshed", Toast.LENGTH_SHORT).show()
        }
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            hasNotificationPermission = true
        }
    }

    private fun sendTestNotification() {
        if (!AlertNotifier.hasNotificationPermission(this)) {
            requestNotifications()
            return
        }
        val sent = AlertNotifier.sendRestockNotification(
            context = this,
            notificationId = 9001,
            title = "Costco Gold Alerts Test",
            body = "Local restock alerts are active and ready to notify you!",
            targetType = "warehouse",
            targetId = "1806-meridian-id"
        )
        Toast.makeText(
            this,
            if (sent) "Test notification sent" else "Could not send notification",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun openExternalUrl(url: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(this, "Could not open link", Toast.LENGTH_SHORT).show()
        }
    }

    private fun dialPhone(phone: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
        }.onFailure {
            Toast.makeText(this, "Could not open dialer", Toast.LENGTH_SHORT).show()
        }
    }

    private fun checkForUpdates(manual: Boolean) {
        val app = application as CostcoGoldApplication
        val repo = app.preferences.settings.value.updateRepoSlug.trim()
        if (repo.isBlank()) {
            if (manual) updateStatus = UpdateStatus.Error("Set a GitHub repo (owner/repo) first")
            return
        }

        val now = System.currentTimeMillis()
        if (!manual && (now - lastAutoUpdateCheckMs) < 2 * 60_000L) {
            return
        }
        lastAutoUpdateCheckMs = now

        if (manual) {
            updateStatus = UpdateStatus.Checking
        }

        lifecycleScope.launch {
            val result = app.appUpdater.checkForUpdate(repo, BuildConfig.VERSION_NAME)
            result.onSuccess { info ->
                if (info != null) {
                    updateStatus = UpdateStatus.Available(info)
                } else if (manual) {
                    updateStatus = UpdateStatus.UpToDate
                    Toast.makeText(
                        this@MainActivity,
                        "Costco Gold Alerts v${BuildConfig.VERSION_NAME} is up to date",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }.onFailure { err ->
                if (manual) {
                    updateStatus = UpdateStatus.Error(err.message ?: "Could not check GitHub Releases")
                }
            }
        }
    }

    private fun downloadAndInstallUpdate(info: ReleaseUpdateInfo? = null) {
        val targetInfo = info ?: when (val s = updateStatus) {
            is UpdateStatus.Available -> s.info
            else -> return
        }

        val existingApk = pendingDownloadedApk
        if (existingApk != null && existingApk.exists()) {
            launchDownloadedApk(existingApk, targetInfo)
            return
        }

        val app = application as CostcoGoldApplication
        lifecycleScope.launch {
            updateStatus = UpdateStatus.Downloading(targetInfo, 0)
            val result = app.appUpdater.downloadApk(app, targetInfo) { pct ->
                updateStatus = UpdateStatus.Downloading(targetInfo, pct)
            }
            result.onSuccess { apkFile ->
                pendingDownloadedApk = apkFile
                launchDownloadedApk(apkFile, targetInfo)
            }.onFailure { err ->
                updateStatus = UpdateStatus.Error(err.message ?: "Download failed")
                Toast.makeText(
                    this@MainActivity,
                    "Update download failed: ${err.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun resumePendingInstallIfPermitted() {
        if (!awaitingInstallPermission) return
        val apk = pendingDownloadedApk ?: return
        val info = (updateStatus as? UpdateStatus.Available)?.info ?: return
        if (apk.exists() && packageManager.canRequestPackageInstalls()) {
            awaitingInstallPermission = false
            launchDownloadedApk(apk, info)
        }
    }

    private fun launchDownloadedApk(apkFile: File, info: ReleaseUpdateInfo) {
        val app = application as CostcoGoldApplication
        when (app.appUpdater.launchInstaller(this, apkFile)) {
            InstallLaunchResult.LAUNCHED_INSTALLER -> {
                awaitingInstallPermission = false
                updateStatus = UpdateStatus.Available(info)
            }

            InstallLaunchResult.NEEDS_INSTALL_PERMISSION -> {
                awaitingInstallPermission = true
                updateStatus = UpdateStatus.Available(info)
                Toast.makeText(
                    this,
                    "Enable \"Allow from this source\" for Costco Gold Alerts, then return to install",
                    Toast.LENGTH_LONG
                ).show()
            }

            InstallLaunchResult.FAILED -> {
                awaitingInstallPermission = false
                updateStatus = UpdateStatus.Error("Could not launch Android installer")
            }
        }
    }
}
