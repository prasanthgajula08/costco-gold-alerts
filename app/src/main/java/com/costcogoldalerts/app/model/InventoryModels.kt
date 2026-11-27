package com.costcogoldalerts.app.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
data class WarehouseSummary(
    val slug: String,
    val storeNumber: String,
    val name: String,
    val cityState: String,
    val imageUrl: String?,
    val goldCount: Int,
    val silverCount: Int?,
    val goldStatusText: String,
    val silverStatusText: String?,
    val lastScannedIso: String,
    val lastScannedDisplay: String
)

@Immutable
data class WarehouseSearchPage(
    val warehouses: List<WarehouseSummary>,
    val totalMatchingCount: Int,
    val currentPage: Int,
    val hasNextPage: Boolean,
    val sectionTitle: String
)

@Immutable
data class WarehouseProductSighting(
    val itemId: String?,
    val name: String,
    val meta: String,
    val imageUrl: String?,
    val lastSeenDisplay: String,
    val lastSeenIso: String,
    val detailUrl: String?,
    val statusText: String? = null
) {
    val isOpenStockRecord: Boolean
        get() = statusText?.contains("open stock", ignoreCase = true) == true
}

@Immutable
data class DayActivity(
    val dayShort: String,
    val dateLabel: String,
    val hasStock: Boolean,
    val statusDescription: String
)

@Immutable
data class RestockEvent(
    val productName: String,
    val imageUrl: String?,
    val restockedDisplay: String,
    val durationText: String?,
    val soldOutDisplay: String
)

@Immutable
data class MetalSection(
    val metal: String,
    val headline: String,
    val inStockCount: Int,
    val latestRestockDisplay: String?,
    val recentSightings: List<WarehouseProductSighting>,
    val sevenDayLabel: String,
    val sevenDayActivity: List<DayActivity>,
    val activityNote: String,
    val latestRestocks: List<RestockEvent>,
    val allTimeHistory: List<WarehouseProductSighting>
)

@Immutable
data class WarehouseDetail(
    val slug: String,
    val storeNumber: String,
    val name: String,
    val cityState: String,
    val address: String,
    val phone: String?,
    val directionsUrl: String?,
    val photoUrl: String?,
    val lastScannedDisplay: String,
    val lastScannedIso: String,
    val timezoneText: String,
    val goldSection: MetalSection?,
    val silverSection: MetalSection?,
    val nearbyWarehouses: List<WarehouseSummary>
)

@Immutable
data class OnlineProductSummary(
    val itemId: String,
    val name: String,
    val meta: String,
    val imageUrl: String?,
    val priceDisplay: String,
    val priceValue: Double?,
    val premiumDisplay: String,
    val premiumPercent: Double?,
    val isInStock: Boolean,
    val soldOutDisplay: String? = null,
    val soldOutTooltip: String? = null
)

@Immutable
data class OnlineInventoryPage(
    val goldSpotDisplay: String,
    val goldSpotValue: Double?,
    val spotUpdatedDisplay: String,
    val spotUpdatedIso: String,
    val inStockCount: Int,
    val outOfStockCount: Int,
    val inStockItems: List<OnlineProductSummary>,
    val outOfStockItems: List<OnlineProductSummary>,
    val currentOutOfStockPage: Int,
    val hasMoreOutOfStock: Boolean
)

@Immutable
data class MarketplaceQuote(
    val providerUrl: String?,
    val highestBidDisplay: String,
    val highestBidValue: Double?,
    val bidPremiumPct: String,
    val bidPremiumDollar: String,
    val lowestAskDisplay: String,
    val lowestAskValue: Double?,
    val askPremiumPct: String,
    val askPremiumDollar: String,
    val footerNote: String
)

@Immutable
data class ProductStat(
    val value: String,
    val label: String
)

@Immutable
data class LowestPremiumRecord(
    val dateDisplay: String,
    val durationNote: String,
    val premiumDisplay: String,
    val priceDisplay: String
)

@Immutable
data class OnlineProductDetail(
    val itemId: String,
    val name: String,
    val materialBadge: String,
    val meta: String,
    val imageUrl: String?,
    val isInStock: Boolean,
    val statusLabel: String,
    val checkedDisplay: String,
    val priceDisplay: String,
    val priceValue: Double?,
    val premiumDisplay: String,
    val premiumPercent: Double?,
    val costcoUrl: String?,
    val recordSummaries: List<String>,
    val stats: List<ProductStat>,
    val marketplaceQuote: MarketplaceQuote?,
    val lowestPremiums: List<LowestPremiumRecord>
)

@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Serializable
@Immutable
data class WatchedWarehouse(
    val slug: String,
    val storeNumber: String,
    val name: String,
    val cityState: String,
    val lastKnownGoldCount: Int = 0,
    val lastKnownScannedDisplay: String = "",
    val addedAtMs: Long = 0L
)

@Serializable
@Immutable
data class WatchedOnlineProduct(
    val itemId: String,
    val name: String,
    val lastKnownInStock: Boolean = false,
    val lastKnownPrice: String = "",
    val lastKnownPremium: String = "",
    val addedAtMs: Long = 0L
)

@Serializable
@Immutable
data class AlertHistoryItem(
    val id: String,
    val title: String,
    val body: String,
    val timestampMs: Long,
    val targetType: String, // "warehouse" or "product"
    val targetId: String
)

@Serializable
@Immutable
data class AppSettings(
    val useDynamicColor: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val backgroundAlertsEnabled: Boolean = true,
    val pollIntervalMinutes: Int = 30,
    val notifyOnLowPremiumOnline: Boolean = false,
    val maxOnlinePremiumPercent: Double = 3.5,
    val executiveRewardsEnabled: Boolean = true,
    val visaCashbackEnabled: Boolean = true,
    val autoCheckUpdates: Boolean = true,
    val updateRepoSlug: String = "prasanthgajula08/costco-gold-alerts",
    val lastBackgroundCheckMs: Long = 0L,
    val lastBackgroundSummary: String = ""
)

val US_STATES: List<Pair<String, String>> = listOf(
    "" to "All States",
    "AK" to "Alaska",
    "AL" to "Alabama",
    "AR" to "Arkansas",
    "AZ" to "Arizona",
    "CA" to "California",
    "CO" to "Colorado",
    "CT" to "Connecticut",
    "DC" to "Washington, DC",
    "DE" to "Delaware",
    "FL" to "Florida",
    "GA" to "Georgia",
    "HI" to "Hawaii",
    "IA" to "Iowa",
    "ID" to "Idaho",
    "IL" to "Illinois",
    "IN" to "Indiana",
    "KS" to "Kansas",
    "KY" to "Kentucky",
    "LA" to "Louisiana",
    "MA" to "Massachusetts",
    "MD" to "Maryland",
    "ME" to "Maine",
    "MI" to "Michigan",
    "MN" to "Minnesota",
    "MO" to "Missouri",
    "MS" to "Mississippi",
    "MT" to "Montana",
    "NC" to "North Carolina",
    "ND" to "North Dakota",
    "NE" to "Nebraska",
    "NH" to "New Hampshire",
    "NJ" to "New Jersey",
    "NM" to "New Mexico",
    "NV" to "Nevada",
    "NY" to "New York",
    "OH" to "Ohio",
    "OK" to "Oklahoma",
    "OR" to "Oregon",
    "PA" to "Pennsylvania",
    "PR" to "Puerto Rico",
    "SC" to "South Carolina",
    "SD" to "South Dakota",
    "TN" to "Tennessee",
    "TX" to "Texas",
    "UT" to "Utah",
    "VA" to "Virginia",
    "VT" to "Vermont",
    "WA" to "Washington",
    "WI" to "Wisconsin"
)
