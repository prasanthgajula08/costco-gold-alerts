package com.costcogoldalerts.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Token
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.costcogoldalerts.app.model.AlertHistoryItem
import com.costcogoldalerts.app.model.AppSettings
import com.costcogoldalerts.app.model.WatchedOnlineProduct
import com.costcogoldalerts.app.model.WatchedWarehouse
import java.text.DateFormat
import java.util.Date

@Composable
fun WatchlistScreen(
    watchedWarehouses: List<WatchedWarehouse>,
    watchedProducts: List<WatchedOnlineProduct>,
    alertHistory: List<AlertHistoryItem>,
    settings: AppSettings,
    isCheckingNow: Boolean,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onCheckNow: () -> Unit,
    onOpenWarehouse: (String) -> Unit,
    onRemoveWarehouse: (WatchedWarehouse) -> Unit,
    onOpenProduct: (String) -> Unit,
    onRemoveProduct: (WatchedOnlineProduct) -> Unit,
    onClearAlertHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val timeFormatter = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "watch_status_card") {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (settings.backgroundAlertsEnabled) {
                                    "Background watcher active (every ${settings.pollIntervalMinutes} min)"
                                } else {
                                    "Background watcher paused"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            val lastCheckText = if (settings.lastBackgroundCheckMs > 0L) {
                                "Last checked ${timeFormatter.format(Date(settings.lastBackgroundCheckMs))}" +
                                    if (settings.lastBackgroundSummary.isNotBlank()) " · ${settings.lastBackgroundSummary}" else ""
                            } else {
                                "Star warehouses or online items to receive free local restock alerts."
                            }
                            Text(
                                text = lastCheckText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onCheckNow,
                            enabled = !isCheckingNow
                        ) {
                            if (isCheckingNow) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (isCheckingNow) "Checking..." else "Check Watchlist Now")
                        }

                        if (!hasNotificationPermission) {
                            FilledTonalButton(onClick = onRequestNotificationPermission) {
                                Icon(
                                    Icons.Outlined.NotificationsActive,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Allow alerts")
                            }
                        }
                    }
                }
            }
        }

        // Watched Warehouses
        item(key = "watched_wh_header") {
            Text(
                text = "Watched Warehouses (${watchedWarehouses.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (watchedWarehouses.isEmpty()) {
            item(key = "empty_wh") {
                EmptyStateCard(
                    title = "No warehouses watched yet",
                    subtitle = "Tap the star icon on any Costco warehouse (like S Meridian or Chandler) to track its gold inventory and get notified on restocks."
                )
            }
        } else {
            items(watchedWarehouses, key = { "ww_${it.slug}" }) { wh ->
                val inStock = wh.lastKnownGoldCount > 0
                Card(
                    onClick = { onOpenWarehouse(wh.slug) },
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Surface(
                            color = if (inStock) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = CircleShape,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Storefront,
                                contentDescription = null,
                                tint = if (inStock) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(10.dp)
                            )
                        }

                        Spacer(Modifier.width(12.dp))

                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "${wh.name} (#${wh.storeNumber})",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = wh.cityState,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (inStock) {
                                    "${wh.lastKnownGoldCount} gold item(s) recorded"
                                } else {
                                    "0 gold items recorded"
                                } + if (wh.lastKnownScannedDisplay.isNotBlank()) " · ${wh.lastKnownScannedDisplay}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (inStock) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontWeight = if (inStock) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }

                        IconButton(onClick = { onRemoveWarehouse(wh) }) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "Unwatch warehouse",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Watched Online Products
        item(key = "watched_prod_header") {
            Text(
                text = "Watched Online Items (${watchedProducts.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (watchedProducts.isEmpty()) {
            item(key = "empty_prod") {
                EmptyStateCard(
                    title = "No online products watched yet",
                    subtitle = "Star any bar or coin in the Online tab to get a push notification the moment it restocks on Costco.com."
                )
            }
        } else {
            items(watchedProducts, key = { "wp_${it.itemId}" }) { prod ->
                Card(
                    onClick = { onOpenProduct(prod.itemId) },
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Surface(
                            color = if (prod.lastKnownInStock) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = CircleShape,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Token,
                                contentDescription = null,
                                tint = if (prod.lastKnownInStock) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(10.dp)
                            )
                        }

                        Spacer(Modifier.width(12.dp))

                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = prod.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Item #${prod.itemId}" +
                                    if (prod.lastKnownPrice.isNotBlank()) " · ${prod.lastKnownPrice}" else "" +
                                        if (prod.lastKnownPremium.isNotBlank()) " (${prod.lastKnownPremium})" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (prod.lastKnownInStock) "In stock on Costco.com" else "Currently out of stock",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (prod.lastKnownInStock) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontWeight = if (prod.lastKnownInStock) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }

                        IconButton(onClick = { onRemoveProduct(prod) }) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "Unwatch item",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Alert History
        if (alertHistory.isNotEmpty()) {
            item(key = "history_header") {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                ) {
                    Text(
                        text = "Recent Alerts (${alertHistory.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(onClick = onClearAlertHistory) {
                        Text("Clear")
                    }
                }
            }

            items(alertHistory, key = { it.id }) { alert ->
                Card(
                    onClick = {
                        if (alert.targetType == "warehouse") {
                            onOpenWarehouse(alert.targetId)
                        } else {
                            onOpenProduct(alert.targetId)
                        }
                    },
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Text(
                            text = alert.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = alert.body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = timeFormatter.format(Date(alert.timestampMs)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
