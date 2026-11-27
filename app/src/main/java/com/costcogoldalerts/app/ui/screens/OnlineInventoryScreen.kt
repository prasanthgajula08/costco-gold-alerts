package com.costcogoldalerts.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.costcogoldalerts.app.model.OnlineInventoryPage
import com.costcogoldalerts.app.model.OnlineProductSummary
import java.text.NumberFormat
import java.util.Locale

data class OnlineInventoryUiState(
    val page: OnlineInventoryPage? = null,
    val availableSort: String = "premium",
    val soldQuery: String = "",
    val outOfStockItems: List<OnlineProductSummary> = emptyList(),
    val outOfStockPage: Int = 1,
    val hasMoreOutOfStock: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineInventoryScreen(
    state: OnlineInventoryUiState,
    watchedProductIds: Set<String>,
    cashbackPercent: Double,
    onChangeSort: (String) -> Unit,
    onSoldQueryChange: (String) -> Unit,
    onSubmitSoldSearch: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMoreOutOfStock: () -> Unit,
    onOpenProduct: (OnlineProductSummary) -> Unit,
    onToggleWatchProduct: (OnlineProductSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current

    PullToRefreshBox(
        isRefreshing = state.isLoading,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            val page = state.page
            if (page != null) {
                item(key = "spot_hero") {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "GOLD SPOT / TROY OZ",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = page.goldSpotDisplay.ifBlank { "—" },
                                    style = MaterialTheme.typography.displaySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = buildString {
                                        if (page.spotUpdatedDisplay.isNotBlank()) {
                                            append("Updated ${page.spotUpdatedDisplay} · ")
                                        }
                                        append("Costco.com scanned every 30s")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                                if (cashbackPercent > 0.0) {
                                    Text(
                                        text = "Net prices include ${cashbackPercent.toInt()}% Costco rewards",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            IconButton(onClick = onRefresh) {
                                Icon(
                                    Icons.Outlined.Refresh,
                                    contentDescription = "Refresh online inventory",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                item(key = "in_stock_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "In stock on Costco.com",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = page.inStockCount.toString(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                                )
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val sorts = listOf(
                                "premium" to "Lowest premium",
                                "price" to "Lowest price",
                                "name" to "Name"
                            )
                            items(sorts) { (key, label) ->
                                FilterChip(
                                    selected = state.availableSort == key,
                                    onClick = { onChangeSort(key) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }

                if (page.inStockItems.isEmpty()) {
                    item(key = "no_online_stock") {
                        EmptyStateCard(
                            title = "No gold currently in stock online",
                            subtitle = "Star any out-of-stock item below or enable low-premium alerts in Settings to get notified when Costco.com restocks."
                        )
                    }
                } else {
                    items(
                        items = page.inStockItems,
                        key = { "in_${it.itemId}" }
                    ) { item ->
                        OnlineProductCard(
                            item = item,
                            isWatched = item.itemId in watchedProductIds,
                            cashbackPercent = cashbackPercent,
                            onClick = { onOpenProduct(item) },
                            onToggleWatch = { onToggleWatchProduct(item) }
                        )
                    }
                }

                item(key = "out_of_stock_header") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Recently sold out",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = page.outOfStockCount.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = state.soldQuery,
                            onValueChange = onSoldQueryChange,
                            placeholder = { Text("Filter sold-out products (e.g. Buffalo, Rand)") },
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                            trailingIcon = {
                                if (state.soldQuery.isNotEmpty()) {
                                    IconButton(onClick = {
                                        onSoldQueryChange("")
                                        focusManager.clearFocus()
                                        onSubmitSoldSearch()
                                    }) {
                                        Icon(Icons.Outlined.Clear, contentDescription = "Clear")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    focusManager.clearFocus()
                                    onSubmitSoldSearch()
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                items(
                    items = state.outOfStockItems,
                    key = { "out_${it.itemId}" }
                ) { item ->
                    OnlineProductCard(
                        item = item,
                        isWatched = item.itemId in watchedProductIds,
                        cashbackPercent = 0.0,
                        onClick = { onOpenProduct(item) },
                        onToggleWatch = { onToggleWatchProduct(item) }
                    )
                }

                if (state.hasMoreOutOfStock) {
                    item(key = "load_more_oos") {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        ) {
                            if (state.isLoadingMore) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            } else {
                                FilledTonalButton(onClick = onLoadMoreOutOfStock) {
                                    Text("Load more sold-out items")
                                }
                            }
                        }
                    }
                }
            } else if (state.error != null) {
                item(key = "online_error") {
                    ErrorRetryCard(message = state.error, onRetry = onRefresh)
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun OnlineProductCard(
    item: OnlineProductSummary,
    isWatched: Boolean,
    cashbackPercent: Double,
    onClick: () -> Unit,
    onToggleWatch: () -> Unit
) {
    val currency = NumberFormat.getCurrencyInstance(Locale.US)
    val netPrice = item.priceValue?.takeIf { item.isInStock && cashbackPercent > 0.0 }?.let {
        it * (1.0 - cashbackPercent / 100.0)
    }

    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (item.isInStock) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (item.isInStock) 1.dp else 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 50.dp, height = 64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                if (!item.imageUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = item.imageUrl,
                        contentDescription = item.name,
                        contentScale = ContentScale.Fit,
                        error = {
                            Icon(Icons.Outlined.Inventory2, contentDescription = null)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Outlined.Inventory2, contentDescription = null)
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.meta.isNotBlank()) {
                    Text(
                        text = item.meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.priceDisplay,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (item.premiumDisplay.isNotBlank()) {
                        val isLowPremium = (item.premiumPercent ?: 99.0) <= 3.5
                        Surface(
                            color = if (item.isInStock && isLowPremium) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else if (item.isInStock) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = CircleShape
                        ) {
                            Text(
                                text = item.premiumDisplay,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (item.isInStock && isLowPremium) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else if (item.isInStock) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (netPrice != null) {
                    Text(
                        text = "Est. net after ${cashbackPercent.toInt()}% back: ${currency.format(netPrice)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else if (!item.isInStock && !item.soldOutDisplay.isNullOrBlank()) {
                    Text(
                        text = "Sold out ${item.soldOutDisplay}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(onClick = onToggleWatch) {
                Icon(
                    imageVector = if (isWatched) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (isWatched) "Unwatch item" else "Watch item",
                    tint = if (isWatched) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
