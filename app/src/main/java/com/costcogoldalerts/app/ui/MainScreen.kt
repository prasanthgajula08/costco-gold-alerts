package com.costcogoldalerts.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.costcogoldalerts.app.model.AlertHistoryItem
import com.costcogoldalerts.app.model.AppSettings
import com.costcogoldalerts.app.model.OnlineProductSummary
import com.costcogoldalerts.app.model.ParserHealthSnapshot
import com.costcogoldalerts.app.model.ParserMode
import com.costcogoldalerts.app.model.WarehouseSummary
import com.costcogoldalerts.app.model.WatchedOnlineProduct
import com.costcogoldalerts.app.model.WatchedWarehouse
import com.costcogoldalerts.app.ui.screens.OnlineInventoryScreen
import com.costcogoldalerts.app.ui.screens.OnlineInventoryUiState
import com.costcogoldalerts.app.ui.screens.SettingsScreen
import com.costcogoldalerts.app.ui.screens.WarehousesScreen
import com.costcogoldalerts.app.ui.screens.WarehousesUiState
import com.costcogoldalerts.app.ui.screens.WatchlistScreen
import com.costcogoldalerts.app.update.UpdateStatus

enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    WAREHOUSES("Warehouses", Icons.Filled.Storefront, Icons.Outlined.Storefront),
    ONLINE("Online", Icons.Filled.Public, Icons.Outlined.Public),
    WATCHLIST("Watchlist", Icons.Filled.Notifications, Icons.Outlined.Notifications),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    activeTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    warehousesState: WarehousesUiState,
    onlineState: OnlineInventoryUiState,
    watchedWarehouses: List<WatchedWarehouse>,
    watchedProducts: List<WatchedOnlineProduct>,
    alertHistory: List<AlertHistoryItem>,
    settings: AppSettings,
    parserHealth: ParserHealthSnapshot,
    isSyncingParserRules: Boolean,
    updateStatus: UpdateStatus,
    isCheckingWatchlist: Boolean,
    hasNotificationPermission: Boolean,
    onQueryChange: (String) -> Unit,
    onSubmitWarehouseSearch: () -> Unit,
    onSelectState: (String) -> Unit,
    onToggleInStockOnly: () -> Unit,
    onRefreshWarehouses: () -> Unit,
    onLoadMoreWarehouses: () -> Unit,
    onOpenWarehouse: (String) -> Unit,
    onToggleWatchWarehouseSummary: (WarehouseSummary) -> Unit,
    onChangeOnlineSort: (String) -> Unit,
    onSoldQueryChange: (String) -> Unit,
    onSubmitSoldSearch: () -> Unit,
    onRefreshOnline: () -> Unit,
    onLoadMoreOutOfStock: () -> Unit,
    onOpenProduct: (String) -> Unit,
    onToggleWatchProductSummary: (OnlineProductSummary) -> Unit,
    onCheckWatchlistNow: () -> Unit,
    onRemoveWatchedWarehouse: (WatchedWarehouse) -> Unit,
    onRemoveWatchedProduct: (WatchedOnlineProduct) -> Unit,
    onClearAlertHistory: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onSyncParserRules: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSendTestNotification: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val watchedSlugs = watchedWarehouses.map { it.slug }.toSet()
    val watchedProductIds = watchedProducts.map { it.itemId }.toSet()
    val cashbackPercent = (if (settings.executiveRewardsEnabled) 2.0 else 0.0) +
        (if (settings.visaCashbackEnabled) 2.0 else 0.0)

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (activeTab) {
                            MainTab.WAREHOUSES -> "Costco Gold Warehouses"
                            MainTab.ONLINE -> "Costco.com Gold"
                            MainTab.WATCHLIST -> "Watchlist & Alerts"
                            MainTab.SETTINGS -> "Settings"
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                },
                scrollBehavior = scrollBehavior
            )
        },
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val watchCount = watchedWarehouses.size + watchedProducts.size
                    NavigationBarItem(
                        selected = selected,
                        onClick = { onSelectTab(tab) },
                        icon = {
                            if (tab == MainTab.WATCHLIST && watchCount > 0) {
                                BadgedBox(badge = { Badge { Text(watchCount.toString()) } }) {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                }
                            } else if (tab == MainTab.SETTINGS && updateStatus is UpdateStatus.Available) {
                                BadgedBox(badge = { Badge() }) {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            }
                        },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Non-intrusive Material You update banner whenever a new GitHub Release is found
            AnimatedVisibility(visible = updateStatus is UpdateStatus.Available && activeTab != MainTab.SETTINGS) {
                val available = updateStatus as? UpdateStatus.Available
                if (available != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Update ${available.info.tagName} ready",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "Tap to download and install via GitHub Releases",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            FilledTonalButton(onClick = onInstallUpdate) {
                                Icon(
                                    Icons.Outlined.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(" Install")
                            }
                        }
                    }
                }
            }

            // Layout drift warning banner if semantic fallback could not recover
            AnimatedVisibility(visible = parserHealth.mode == ParserMode.DEGRADED && activeTab != MainTab.SETTINGS) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Website layout changed",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "Tap Sync Rules to fetch updated OTA selectors",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                            )
                        }
                        FilledTonalButton(onClick = onSyncParserRules) {
                            Text("Sync Rules")
                        }
                    }
                }
            }

            when (activeTab) {
                MainTab.WAREHOUSES -> WarehousesScreen(
                    state = warehousesState,
                    watchedSlugs = watchedSlugs,
                    onQueryChange = onQueryChange,
                    onSubmitSearch = onSubmitWarehouseSearch,
                    onSelectState = onSelectState,
                    onToggleInStockOnly = onToggleInStockOnly,
                    onRefresh = onRefreshWarehouses,
                    onLoadMore = onLoadMoreWarehouses,
                    onOpenWarehouse = { onOpenWarehouse(it.slug) },
                    onToggleWatchWarehouse = onToggleWatchWarehouseSummary
                )

                MainTab.ONLINE -> OnlineInventoryScreen(
                    state = onlineState,
                    watchedProductIds = watchedProductIds,
                    cashbackPercent = cashbackPercent,
                    onChangeSort = onChangeOnlineSort,
                    onSoldQueryChange = onSoldQueryChange,
                    onSubmitSoldSearch = onSubmitSoldSearch,
                    onRefresh = onRefreshOnline,
                    onLoadMoreOutOfStock = onLoadMoreOutOfStock,
                    onOpenProduct = { onOpenProduct(it.itemId) },
                    onToggleWatchProduct = onToggleWatchProductSummary
                )

                MainTab.WATCHLIST -> WatchlistScreen(
                    watchedWarehouses = watchedWarehouses,
                    watchedProducts = watchedProducts,
                    alertHistory = alertHistory,
                    settings = settings,
                    isCheckingNow = isCheckingWatchlist,
                    hasNotificationPermission = hasNotificationPermission,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onCheckNow = onCheckWatchlistNow,
                    onOpenWarehouse = onOpenWarehouse,
                    onRemoveWarehouse = onRemoveWatchedWarehouse,
                    onOpenProduct = onOpenProduct,
                    onRemoveProduct = onRemoveWatchedProduct,
                    onClearAlertHistory = onClearAlertHistory
                )

                MainTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    parserHealth = parserHealth,
                    isSyncingParserRules = isSyncingParserRules,
                    updateStatus = updateStatus,
                    hasNotificationPermission = hasNotificationPermission,
                    onUpdateSettings = onUpdateSettings,
                    onSyncParserRules = onSyncParserRules,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onSendTestNotification = onSendTestNotification,
                    onCheckForUpdates = onCheckForUpdates,
                    onInstallUpdate = onInstallUpdate,
                    onOpenUrl = onOpenUrl
                )
            }
        }
    }
}
