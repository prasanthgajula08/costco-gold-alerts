package com.costcogoldalerts.app.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
@Immutable
data class WarehouseListSelectors(
    val storeCard: String = "a.seo-card.seo-store",
    val sectionHeading: String = "section h2, .seo-section-head h2",
    val eyebrow: String = "span.seo-eyebrow",
    val storeName: String = "h3",
    val statusText: String = "p.seo-store-status",
    val paginationLink: String = "a[href*='page=']"
)

@Serializable
@Immutable
data class WarehouseDetailSelectors(
    val heroEyebrow: String = ".seo-hero .seo-eyebrow",
    val identityContainer: String = ".seo-store-identity",
    val photo: String = "img.seo-store-photo",
    val nameHeading: String = ".seo-store-address h2",
    val freshnessContainer: String = ".seo-store-freshness",
    val metalSummaryCard: String = ".seo-metal-summary article.seo-card",
    val metalLabel: String = ".seo-metal-label",
    val sightingItem: String = "ul.seo-metal-sightings li",
    val goldSection: String = "section#gold",
    val silverSection: String = "section#silver",
    val activityDay: String = ".seo-activity-strip > div[role=listitem]",
    val restockItem: String = "ol.seo-restock-timeline li",
    val allTimeRow: String = ".seo-product-roster table tbody tr",
    val nearbyStoreCard: String = "section#nearby-warehouses a.seo-card.seo-store"
)

@Serializable
@Immutable
data class OnlineInventorySelectors(
    val spotContainer: String = ".catalog-spot",
    val inStockSection: String = "section#in-stock",
    val countBadge: String = ".catalog-count",
    val inStockCard: String = "ul.catalog-shelf li a.catalog-card",
    val outOfStockSection: String = "section#out-of-stock",
    val outOfStockRow: String = "table tbody tr",
    val soldProductLink: String = "a.sold-product"
)

@Serializable
@Immutable
data class ProductDetailSelectors(
    val heroSection: String = "section.hero",
    val materialBadge: String = ".material",
    val portraitImage: String = ".product-portrait img",
    val stockStatus: String = ".stock-status",
    val checkedTime: String = "time.timestamp",
    val productName: String = "h1#product-name",
    val productMeta: String = ".product-meta",
    val mainPrice: String = ".main-price",
    val premium: String = ".premium",
    val recordSection: String = "section#record",
    val recordSummary: String = "p.record-summary",
    val recordStat: String = ".record-stats > div",
    val pureCard: String = "a.pure-market-card",
    val pureBid: String = "#pure-bid dd",
    val pureAsk: String = "#pure-ask dd",
    val lowestPremiumRow: String = ".best-window-facts"
)

@Serializable
@Immutable
data class ParserConfig(
    val schemaVersion: Int = 1,
    val updatedAt: String = "built-in",
    val baseUrl: String = "https://costcogoldinventory.com",
    val warehousesPath: String = "/warehouse-inventory",
    val onlinePath: String = "/online-inventory",
    val warehouseList: WarehouseListSelectors = WarehouseListSelectors(),
    val warehouseDetail: WarehouseDetailSelectors = WarehouseDetailSelectors(),
    val onlineInventory: OnlineInventorySelectors = OnlineInventorySelectors(),
    val productDetail: ProductDetailSelectors = ProductDetailSelectors()
)

@Serializable
enum class ParserMode {
    PRIMARY_OK,
    AUTO_ADAPTED,
    DEGRADED
}

@Serializable
@Immutable
data class ParserHealthSnapshot(
    val mode: ParserMode = ParserMode.PRIMARY_OK,
    val lastSurface: String = "",
    val detail: String = "Primary selectors matching normally",
    val updatedAtMs: Long = 0L,
    val configVersion: Int = 1,
    val configUpdatedAt: String = "built-in",
    val lastOtaSyncMs: Long = 0L
)
