package com.costcogoldalerts.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.costcogoldalerts.app.data.CostcoGoldParser
import com.costcogoldalerts.app.model.DayActivity
import com.costcogoldalerts.app.model.MetalSection
import com.costcogoldalerts.app.model.RestockEvent
import com.costcogoldalerts.app.model.WarehouseDetail
import com.costcogoldalerts.app.model.WarehouseProductSighting
import com.costcogoldalerts.app.model.WarehouseSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WarehouseDetailScreen(
    slug: String,
    detail: WarehouseDetail?,
    isLoading: Boolean,
    error: String?,
    isWatched: Boolean,
    watchedSlugs: Set<String>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onToggleWatch: (WarehouseDetail) -> Unit,
    onOpenUrl: (String) -> Unit,
    onCallPhone: (String) -> Unit,
    onOpenProduct: (String) -> Unit,
    onOpenNearbyWarehouse: (WarehouseSummary) -> Unit,
    onToggleWatchNearby: (WarehouseSummary) -> Unit
) {
    var selectedMetalIndex by remember { mutableIntStateOf(0) }
    var showAllTimeHistory by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = detail?.name ?: "Warehouse",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (detail != null) {
                            Text(
                                text = "Costco #${detail.storeNumber} · ${detail.cityState}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (detail != null) {
                        IconButton(onClick = { onToggleWatch(detail) }) {
                            Icon(
                                imageVector = if (isWatched) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                                contentDescription = if (isWatched) "Unwatch" else "Watch",
                                tint = if (isWatched) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { onOpenUrl("${CostcoGoldParser.BASE_URL}/warehouse-inventory/$slug") }) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "Open in browser")
                    }
                }
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isLoading && detail != null,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                isLoading && detail == null -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        CircularProgressIndicator()
                    }
                }

                error != null && detail == null -> {
                    Box(modifier = Modifier.padding(16.dp)) {
                        ErrorRetryCard(message = error, onRetry = onRefresh)
                    }
                }

                detail != null -> {
                    val activeSection = if (selectedMetalIndex == 0) detail.goldSection else detail.silverSection

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Store identity & quick actions
                        item(key = "identity") {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(width = 92.dp, height = 68.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        ) {
                                            if (!detail.photoUrl.isNullOrBlank()) {
                                                SubcomposeAsyncImage(
                                                    model = detail.photoUrl,
                                                    contentDescription = detail.name,
                                                    contentScale = ContentScale.Crop,
                                                    error = {
                                                        Icon(Icons.Outlined.Storefront, contentDescription = null)
                                                    },
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    Icons.Outlined.Storefront,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(30.dp)
                                                )
                                            }
                                        }

                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "${detail.name} (#${detail.storeNumber})",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            if (detail.address.isNotBlank()) {
                                                Text(
                                                    text = detail.address,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }

                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                            Text(
                                                text = "Last scanned: ${detail.lastScannedDisplay.ifBlank { "Recently" }}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                            if (detail.timezoneText.isNotBlank()) {
                                                Text(
                                                    text = detail.timezoneText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        if (!detail.directionsUrl.isNullOrBlank()) {
                                            FilledTonalButton(
                                                onClick = { onOpenUrl(detail.directionsUrl) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Directions,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text("Directions")
                                            }
                                        }
                                        if (!detail.phone.isNullOrBlank()) {
                                            OutlinedButton(
                                                onClick = { onCallPhone(detail.phone) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Call,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text("Call store")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Metal Segmented Selector (Gold / Silver)
                        item(key = "metal_toggle") {
                            val goldCount = detail.goldSection?.inStockCount ?: 0
                            val silverCount = detail.silverSection?.inStockCount ?: 0
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = selectedMetalIndex == 0,
                                    onClick = { selectedMetalIndex = 0 },
                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                                ) {
                                    Text("Gold ($goldCount)")
                                }
                                SegmentedButton(
                                    selected = selectedMetalIndex == 1,
                                    onClick = { selectedMetalIndex = 1 },
                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                                ) {
                                    Text("Silver ($silverCount)")
                                }
                            }
                        }

                        if (activeSection != null) {
                            item(key = "metal_summary_${activeSection.metal}") {
                                MetalSummaryHeaderCard(section = activeSection)
                            }

                            if (activeSection.sevenDayActivity.isNotEmpty()) {
                                item(key = "seven_day_${activeSection.metal}") {
                                    SevenDayStripCard(section = activeSection)
                                }
                            }

                            if (activeSection.recentSightings.isNotEmpty()) {
                                item(key = "recent_header_${activeSection.metal}") {
                                    Text(
                                        text = "${activeSection.metal} items seen (last 6 months)",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                items(
                                    items = activeSection.recentSightings,
                                    key = { "recent_${activeSection.metal}_${it.itemId ?: it.name}" }
                                ) { sighting ->
                                    ProductSightingCard(
                                        sighting = sighting,
                                        onClick = {
                                            val url = sighting.detailUrl
                                            if (sighting.itemId != null && (url == null || url.startsWith("/online-inventory"))) {
                                                onOpenProduct(sighting.itemId)
                                            } else if (!url.isNullOrBlank()) {
                                                val full = if (url.startsWith("http")) url else "${CostcoGoldParser.BASE_URL}$url"
                                                onOpenUrl(full)
                                            }
                                        }
                                    )
                                }
                            }

                            if (activeSection.latestRestocks.isNotEmpty()) {
                                item(key = "restocks_header_${activeSection.metal}") {
                                    Text(
                                        text = "Latest recorded ${activeSection.metal.lowercase()} restocks",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                items(
                                    items = activeSection.latestRestocks,
                                    key = { "restock_${activeSection.metal}_${it.productName}_${it.restockedDisplay}" }
                                ) { event ->
                                    RestockTimelineCard(event = event)
                                }
                            }

                            if (activeSection.allTimeHistory.isNotEmpty()) {
                                item(key = "all_time_toggle_${activeSection.metal}") {
                                    Card(
                                        onClick = { showAllTimeHistory = !showAllTimeHistory },
                                        shape = MaterialTheme.shapes.medium,
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                        ) {
                                            Text(
                                                text = "All-time ${activeSection.metal.lowercase()} history (${activeSection.allTimeHistory.size})",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Icon(
                                                imageVector = if (showAllTimeHistory) {
                                                    Icons.Outlined.ExpandLess
                                                } else {
                                                    Icons.Outlined.ExpandMore
                                                },
                                                contentDescription = null
                                            )
                                        }
                                    }
                                }

                                if (showAllTimeHistory) {
                                    items(
                                        items = activeSection.allTimeHistory,
                                        key = { "all_${activeSection.metal}_${it.itemId ?: it.name}_${it.lastSeenDisplay}" }
                                    ) { sighting ->
                                        ProductSightingCard(
                                            sighting = sighting,
                                            onClick = {
                                                val url = sighting.detailUrl
                                                if (sighting.itemId != null && (url == null || url.startsWith("/online-inventory"))) {
                                                    onOpenProduct(sighting.itemId)
                                                } else if (!url.isNullOrBlank()) {
                                                    val full = if (url.startsWith("http")) url else "${CostcoGoldParser.BASE_URL}$url"
                                                    onOpenUrl(full)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (detail.nearbyWarehouses.isNotEmpty()) {
                            item(key = "nearby_header") {
                                Text(
                                    text = "Nearby warehouses",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                            items(
                                items = detail.nearbyWarehouses,
                                key = { "nearby_${it.slug}" }
                            ) { nearby ->
                                WarehouseListCard(
                                    warehouse = nearby,
                                    isWatched = nearby.slug in watchedSlugs,
                                    onClick = { onOpenNearbyWarehouse(nearby) },
                                    onToggleWatch = { onToggleWatchNearby(nearby) }
                                )
                            }
                        }

                        item { Spacer(Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetalSummaryHeaderCard(section: MetalSection) {
    val hasStock = section.inStockCount > 0
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (hasStock) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = section.metal.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = if (hasStock) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Text(
                text = section.headline.ifBlank {
                    if (hasStock) "${section.inStockCount} items recorded in stock"
                    else "No ${section.metal.lowercase()} currently recorded"
                },
                style = MaterialTheme.typography.titleLarge,
                color = if (hasStock) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            if (!section.latestRestockDisplay.isNullOrBlank()) {
                Text(
                    text = "Latest recorded restock: ${section.latestRestockDisplay}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (hasStock) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@Composable
private fun SevenDayStripCard(section: MetalSection) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "7-Day Activity",
                style = MaterialTheme.typography.titleSmall
            )
            if (section.sevenDayLabel.isNotBlank()) {
                Text(
                    text = section.sevenDayLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                section.sevenDayActivity.forEach { day ->
                    DayPill(day = day, modifier = Modifier.weight(1f))
                }
            }
            if (section.activityNote.isNotBlank()) {
                Text(
                    text = section.activityNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DayPill(day: DayActivity, modifier: Modifier = Modifier) {
    Surface(
        color = if (day.hasStock) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp)
        ) {
            Text(
                text = day.dayShort,
                style = MaterialTheme.typography.labelSmall,
                color = if (day.hasStock) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(
                        if (day.hasStock) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant
                    )
            )
            Text(
                text = day.dateLabel.substringAfter(' '),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (day.hasStock) FontWeight.Bold else FontWeight.Normal,
                color = if (day.hasStock) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun ProductSightingCard(
    sighting: WarehouseProductSighting,
    onClick: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 48.dp, height = 60.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                if (!sighting.imageUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = sighting.imageUrl,
                        contentDescription = sighting.name,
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

            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = sighting.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (sighting.meta.isNotBlank()) {
                    Text(
                        text = sighting.meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (sighting.isOpenStockRecord) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "Open stock record",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (sighting.lastSeenDisplay.isNotBlank()) {
                        Text(
                            text = "Seen ${sighting.lastSeenDisplay}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RestockTimelineCard(event: RestockEvent) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Restocked ${event.restockedDisplay}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                if (!event.durationText.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = CircleShape
                    ) {
                        Text(
                            text = event.durationText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = event.productName,
                style = MaterialTheme.typography.titleSmall
            )
            if (event.soldOutDisplay.isNotBlank()) {
                Text(
                    text = event.soldOutDisplay,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
