package com.costcogoldalerts.app.data

import com.costcogoldalerts.app.model.DayActivity
import com.costcogoldalerts.app.model.LowestPremiumRecord
import com.costcogoldalerts.app.model.MarketplaceQuote
import com.costcogoldalerts.app.model.MetalSection
import com.costcogoldalerts.app.model.OnlineInventoryPage
import com.costcogoldalerts.app.model.OnlineProductDetail
import com.costcogoldalerts.app.model.OnlineProductSummary
import com.costcogoldalerts.app.model.ParserConfig
import com.costcogoldalerts.app.model.ParserMode
import com.costcogoldalerts.app.model.ProductStat
import com.costcogoldalerts.app.model.RestockEvent
import com.costcogoldalerts.app.model.WarehouseDetail
import com.costcogoldalerts.app.model.WarehouseProductSighting
import com.costcogoldalerts.app.model.WarehouseSearchPage
import com.costcogoldalerts.app.model.WarehouseSummary
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

data class ParseOutcome<T>(
    val data: T,
    val mode: ParserMode,
    val diagnostic: String
)

object CostcoGoldParser {
    const val BASE_URL = "https://costcogoldinventory.com"

    private val WAREHOUSE_SLUG_REGEX = Regex("^/?warehouse-inventory/(\\d+-[a-z0-9-]+)(?:[?#].*)?$", RegexOption.IGNORE_CASE)
    private val CITY_STATE_REGEX = Regex("([A-Z][A-Za-z .'-]+,\\s*[A-Z]{2})")
    private val STORE_NUM_REGEX = Regex("#(\\d+)")
    private val DOLLAR_REGEX = Regex("\\$[0-9,]+(?:\\.\\d{2})?")
    private val PERCENT_REGEX = Regex("([+-]?\\d+(?:\\.\\d+)?)\\s*%")

    fun parseWarehouseList(
        html: String,
        currentPage: Int = 1,
        config: ParserConfig = ParserConfig()
    ): WarehouseSearchPage = parseWarehouseListWithHealth(html, currentPage, config).data

    fun parseWarehouseListWithHealth(
        html: String,
        currentPage: Int = 1,
        config: ParserConfig = ParserConfig()
    ): ParseOutcome<WarehouseSearchPage> {
        val doc = Jsoup.parse(html, config.baseUrl)
        val sel = config.warehouseList

        val primaryCards = safeSelect(doc, sel.storeCard)
        val primaryWarehouses = primaryCards.mapNotNull { parseStoreCard(it, sel) }

        val (warehouses, mode, diagnostic) = if (primaryWarehouses.isNotEmpty()) {
            Triple(primaryWarehouses, ParserMode.PRIMARY_OK, "Primary warehouse selectors matched ${primaryWarehouses.size} store(s)")
        } else {
            val semantic = parseWarehouseCardsSemantically(doc)
            when {
                semantic.isNotEmpty() -> Triple(
                    semantic,
                    ParserMode.AUTO_ADAPTED,
                    "Primary storeCard selector '${sel.storeCard}' missed; auto-adapted semantically (${semantic.size} store(s))"
                )
                doc.text().contains("No warehouses", ignoreCase = true) ||
                    doc.text().contains("0 results", ignoreCase = true) ||
                    doc.text().contains("Warehouse results 0", ignoreCase = true) -> Triple(
                    emptyList(),
                    ParserMode.PRIMARY_OK,
                    "Empty search result"
                )
                else -> Triple(
                    emptyList(),
                    ParserMode.DEGRADED,
                    "Could not locate warehouse cards via primary selector or semantic heuristics"
                )
            }
        }

        val countHeading = safeSelectFirst(doc, sel.sectionHeading)
            ?: doc.select("h2").firstOrNull { it.text().contains("stock", ignoreCase = true) || it.text().contains("warehouse", ignoreCase = true) }
        val sectionTitle = countHeading?.ownText()?.trim().orEmpty().ifBlank { "Warehouses" }
        val badgeCount = countHeading?.selectFirst("span")?.text()?.filter(Char::isDigit)?.toIntOrNull()
            ?: Regex("(\\d+)").find(countHeading?.text().orEmpty())?.groupValues?.getOrNull(1)?.toIntOrNull()
        val totalCount = badgeCount ?: warehouses.size

        val nextPageHref = safeSelect(doc, sel.paginationLink).any { link ->
            val href = link.attr("href")
            val pageNum = Regex("page=(\\d+)").find(href)?.groupValues?.getOrNull(1)?.toIntOrNull()
            pageNum != null && pageNum > currentPage
        }

        return ParseOutcome(
            data = WarehouseSearchPage(
                warehouses = warehouses,
                totalMatchingCount = totalCount,
                currentPage = currentPage,
                hasNextPage = nextPageHref,
                sectionTitle = sectionTitle
            ),
            mode = mode,
            diagnostic = diagnostic
        )
    }

    fun parseWarehouseDetail(
        html: String,
        slug: String,
        config: ParserConfig = ParserConfig()
    ): WarehouseDetail = parseWarehouseDetailWithHealth(html, slug, config).data

    fun parseWarehouseDetailWithHealth(
        html: String,
        slug: String,
        config: ParserConfig = ParserConfig()
    ): ParseOutcome<WarehouseDetail> {
        val doc = Jsoup.parse(html, config.baseUrl)
        val main = doc.selectFirst("main") ?: doc.body()
        val sel = config.warehouseDetail

        val identity = safeSelectFirst(main, sel.identityContainer)
        var usedSemanticFallback = (identity == null)

        val heroEyebrow = safeSelectFirst(main, sel.heroEyebrow)?.text().orEmpty()
        val photoUrl = safeSelectFirst(identity ?: main, sel.photo)?.attr("src")?.takeIf { it.isNotBlank() }
            ?: main.selectFirst("img[src*='/warehouses/']")?.attr("src")?.takeIf { it.isNotBlank() }

        val h2 = safeSelectFirst(identity ?: main, sel.nameHeading)
            ?: main.selectFirst("h1, h2")
        val storeNumSpan = h2?.selectFirst("span")?.text().orEmpty()
        val storeNumber = STORE_NUM_REGEX.find(storeNumSpan)?.groupValues?.getOrNull(1)
            ?: STORE_NUM_REGEX.find(heroEyebrow)?.groupValues?.getOrNull(1)
            ?: slug.substringBefore('-').filter(Char::isDigit)

        val name = (if (identity != null) h2?.ownText()?.trim() else null)
            ?.takeIf { it.isNotBlank() }
            ?: main.selectFirst("h1")?.text()
                ?.replace(Regex("Gold and silver inventory at Costco\\s*", RegexOption.IGNORE_CASE), "")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            ?: slug.substringAfter('-').replace('-', ' ').replaceFirstChar { it.uppercase() }

        val addressEl = (identity ?: main).selectFirst("address")
        val address = addressEl?.let { el ->
            val lines = el.html()
                .split(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE))
                .map { Jsoup.parse(it).text().trim() }
                .filter { it.isNotBlank() }
            if (lines.isNotEmpty()) lines.joinToString("\n") else el.text().trim()
        }.orEmpty()

        val cityState = heroEyebrow.substringAfter("·", "").trim().ifBlank {
            CITY_STATE_REGEX.find(address)?.groupValues?.getOrNull(1).orEmpty()
        }

        val phone = (identity ?: main).selectFirst("a[href^=tel:]")?.text()?.trim()?.takeIf { it.isNotBlank() }
        val directionsUrl = (identity ?: main).selectFirst("a[href*=google.com/maps]")?.attr("href")?.takeIf { it.isNotBlank() }

        val freshness = safeSelectFirst(main, sel.freshnessContainer)
        val scannedTimeEl = freshness?.selectFirst("time") ?: main.selectFirst("time[datetime]")
        val lastScannedIso = scannedTimeEl?.attr("datetime").orEmpty()
        val lastScannedDisplay = scannedTimeEl?.text()?.trim().orEmpty()
        val timezoneText = freshness?.select("span")?.lastOrNull()?.text()?.trim().orEmpty()

        val summaryCards = safeSelect(main, sel.metalSummaryCard)
        val goldSummaryCard = summaryCards.firstOrNull {
            safeSelectFirst(it, sel.metalLabel)?.attr("data-metal").equals("gold", ignoreCase = true) ||
                it.text().startsWith("Gold", ignoreCase = true)
        }
        val silverSummaryCard = summaryCards.firstOrNull {
            safeSelectFirst(it, sel.metalLabel)?.attr("data-metal").equals("silver", ignoreCase = true) ||
                it.text().startsWith("Silver", ignoreCase = true)
        }

        var goldSection = parseMetalSection("Gold", goldSummaryCard, safeSelectFirst(main, sel.goldSection), sel)
        val silverSection = parseMetalSection("Silver", silverSummaryCard, safeSelectFirst(main, sel.silverSection), sel)

        // Semantic fallback if both primary metal sections missed
        if (goldSection == null && silverSection == null) {
            val semanticSightings = parseSightingsSemantically(main)
            if (semanticSightings.isNotEmpty() || address.isNotBlank() || lastScannedDisplay.isNotBlank()) {
                usedSemanticFallback = true
                val countMatch = Regex("(\\d+)\\s+(?:gold\\s+)?(?:product|item)s?\\s+recorded\\s+in\\s+stock", RegexOption.IGNORE_CASE)
                    .find(main.text())
                val count = countMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                goldSection = MetalSection(
                    metal = "Gold",
                    headline = if (count > 0) "$count product(s) recorded in stock" else "Check items seen recently",
                    inStockCount = count,
                    latestRestockDisplay = null,
                    recentSightings = semanticSightings,
                    sevenDayLabel = "",
                    sevenDayActivity = emptyList(),
                    activityNote = "Parsed via semantic auto-adaptation",
                    latestRestocks = emptyList(),
                    allTimeHistory = emptyList()
                )
            }
        }

        val primaryNearby = safeSelect(main, sel.nearbyStoreCard).mapNotNull { parseStoreCard(it, config.warehouseList) }
        val nearbyWarehouses = if (primaryNearby.isNotEmpty()) {
            primaryNearby
        } else {
            parseWarehouseCardsSemantically(main).filterNot { it.slug == slug }.take(8)
        }

        val mode = when {
            !usedSemanticFallback && (goldSection != null || silverSection != null) -> ParserMode.PRIMARY_OK
            address.isNotBlank() || goldSection != null || nearbyWarehouses.isNotEmpty() -> ParserMode.AUTO_ADAPTED
            else -> ParserMode.DEGRADED
        }
        val diag = when (mode) {
            ParserMode.PRIMARY_OK -> "Primary warehouse detail selectors matched"
            ParserMode.AUTO_ADAPTED -> "Warehouse detail layout shifted; auto-adapted via semantic selectors"
            ParserMode.DEGRADED -> "Unable to extract warehouse detail sections"
        }

        return ParseOutcome(
            data = WarehouseDetail(
                slug = slug,
                storeNumber = storeNumber,
                name = name,
                cityState = cityState,
                address = address,
                phone = phone,
                directionsUrl = directionsUrl,
                photoUrl = photoUrl,
                lastScannedDisplay = lastScannedDisplay,
                lastScannedIso = lastScannedIso,
                timezoneText = timezoneText,
                goldSection = goldSection,
                silverSection = silverSection,
                nearbyWarehouses = nearbyWarehouses
            ),
            mode = mode,
            diagnostic = diag
        )
    }

    fun parseOnlineInventory(
        html: String,
        currentPage: Int = 1,
        config: ParserConfig = ParserConfig()
    ): OnlineInventoryPage = parseOnlineInventoryWithHealth(html, currentPage, config).data

    fun parseOnlineInventoryWithHealth(
        html: String,
        currentPage: Int = 1,
        config: ParserConfig = ParserConfig()
    ): ParseOutcome<OnlineInventoryPage> {
        val doc = Jsoup.parse(html, config.baseUrl)
        val sel = config.onlineInventory

        val spotBlock = safeSelectFirst(doc, sel.spotContainer)
        var goldSpotDisplay = spotBlock?.selectFirst("strong")?.text()?.trim().orEmpty()
        var usedSemanticFallback = false

        if (goldSpotDisplay.isBlank()) {
            // Semantic spot price extraction near "spot"
            val spotRegex = Regex("spot[^\\$]{0,60}(\\$[0-9,]+\\.\\d{2})", RegexOption.IGNORE_CASE)
            goldSpotDisplay = spotRegex.find(doc.text())?.groupValues?.getOrNull(1).orEmpty()
            if (goldSpotDisplay.isNotBlank()) usedSemanticFallback = true
        }

        val spotTimeEl = spotBlock?.selectFirst("time") ?: doc.selectFirst("header time[datetime], time[datetime]")
        val spotUpdatedDisplay = spotTimeEl?.text()?.trim().orEmpty()
        val spotUpdatedIso = spotTimeEl?.attr("datetime").orEmpty()

        val inStockSection = safeSelectFirst(doc, sel.inStockSection)
        val inStockCount = inStockSection?.let { safeSelectFirst(it, sel.countBadge) }?.text()?.filter(Char::isDigit)?.toIntOrNull()
        var inStockItems = inStockSection?.let { safeSelect(it, sel.inStockCard) }?.mapNotNull { card ->
            parsePrimaryOnlineInStockCard(card)
        }.orEmpty()

        val outSection = safeSelectFirst(doc, sel.outOfStockSection)
        val outOfStockCount = outSection?.let { safeSelectFirst(it, sel.countBadge) }?.text()?.filter(Char::isDigit)?.toIntOrNull()
        var outOfStockItems = outSection?.let { safeSelect(it, sel.outOfStockRow) }?.mapNotNull { row ->
            parsePrimaryOnlineSoldRow(row, sel.soldProductLink)
        }.orEmpty()

        // Semantic fallback if both primary shelves missed
        if (inStockItems.isEmpty() && outOfStockItems.isEmpty()) {
            val (semIn, semOut) = parseOnlineItemsSemantically(doc)
            if (semIn.isNotEmpty() || semOut.isNotEmpty()) {
                inStockItems = semIn
                outOfStockItems = semOut
                usedSemanticFallback = true
            }
        }

        val hasMoreOut = (outSection ?: doc).select("a[href*='page=']").any { link ->
            val pageNum = Regex("page=(\\d+)").find(link.attr("href"))?.groupValues?.getOrNull(1)?.toIntOrNull()
            pageNum != null && pageNum > currentPage
        }

        val mode = when {
            !usedSemanticFallback && (inStockItems.isNotEmpty() || outOfStockItems.isNotEmpty() || goldSpotDisplay.isNotBlank()) -> ParserMode.PRIMARY_OK
            inStockItems.isNotEmpty() || outOfStockItems.isNotEmpty() || goldSpotDisplay.isNotBlank() -> ParserMode.AUTO_ADAPTED
            else -> ParserMode.DEGRADED
        }
        val diag = when (mode) {
            ParserMode.PRIMARY_OK -> "Primary online selectors matched (${inStockItems.size} in-stock, ${outOfStockItems.size} sold-out)"
            ParserMode.AUTO_ADAPTED -> "Online layout shifted; auto-adapted via semantic product links (${inStockItems.size} in-stock, ${outOfStockItems.size} sold-out)"
            ParserMode.DEGRADED -> "Unable to parse online inventory listings"
        }

        return ParseOutcome(
            data = OnlineInventoryPage(
                goldSpotDisplay = goldSpotDisplay,
                goldSpotValue = parseDollarAmount(goldSpotDisplay),
                spotUpdatedDisplay = spotUpdatedDisplay,
                spotUpdatedIso = spotUpdatedIso,
                inStockCount = inStockCount ?: inStockItems.size,
                outOfStockCount = outOfStockCount ?: outOfStockItems.size,
                inStockItems = inStockItems,
                outOfStockItems = outOfStockItems,
                currentOutOfStockPage = currentPage,
                hasMoreOutOfStock = hasMoreOut
            ),
            mode = mode,
            diagnostic = diag
        )
    }

    fun parseOnlineProductDetail(
        html: String,
        itemId: String,
        config: ParserConfig = ParserConfig()
    ): OnlineProductDetail = parseOnlineProductDetailWithHealth(html, itemId, config).data

    fun parseOnlineProductDetailWithHealth(
        html: String,
        itemId: String,
        config: ParserConfig = ParserConfig()
    ): ParseOutcome<OnlineProductDetail> {
        val doc = Jsoup.parse(html, config.baseUrl)
        val main = doc.selectFirst("main") ?: doc.body()
        val sel = config.productDetail
        val hero = safeSelectFirst(main, sel.heroSection)
        var usedSemanticFallback = (hero == null)
        val scope = hero ?: main

        val materialBadge = safeSelectFirst(scope, sel.materialBadge)?.text()?.trim().orEmpty()
        val imageUrl = safeSelectFirst(scope, sel.portraitImage)?.attr("src")?.takeIf { it.isNotBlank() }
            ?: main.selectFirst("img[src*='$itemId'], img[src*='costco.com']")?.attr("src")?.takeIf { it.isNotBlank() }

        val statusEl = safeSelectFirst(scope, sel.stockStatus)
        val statusLabel = statusEl?.text()?.trim().orEmpty().ifBlank {
            when {
                main.text().contains("In stock on Costco.com", ignoreCase = true) -> "In stock on Costco.com"
                main.text().contains("Out of stock", ignoreCase = true) -> "Out of stock"
                else -> ""
            }
        }
        val isInStock = statusEl?.hasClass("available") == true ||
            statusLabel.startsWith("In stock", ignoreCase = true)

        val checkedDisplay = safeSelectFirst(scope, sel.checkedTime)?.text()?.trim().orEmpty()
            .ifBlank { scope.selectFirst("time")?.text()?.trim().orEmpty() }

        val name = safeSelectFirst(scope, sel.productName)?.text()?.trim().orEmpty()
            .ifBlank { main.selectFirst("h1")?.text()?.trim().orEmpty() }

        val meta = safeSelectFirst(scope, sel.productMeta)?.text()?.trim().orEmpty()
            .ifBlank { Regex("(?:\\d+(?:\\.\\d+)?\\s*(?:oz|g|kg)[^\\n]{0,30}Item\\s+$itemId)", RegexOption.IGNORE_CASE).find(main.text())?.value.orEmpty() }

        var priceDisplay = safeSelectFirst(scope, sel.mainPrice)?.text()?.trim().orEmpty()
        if (priceDisplay.isBlank()) {
            priceDisplay = DOLLAR_REGEX.find(scope.text())?.value.orEmpty()
            if (priceDisplay.isNotBlank()) usedSemanticFallback = true
        }

        var premiumDisplay = safeSelectFirst(scope, sel.premium)?.text()?.trim().orEmpty()
        if (premiumDisplay.isBlank()) {
            premiumDisplay = Regex("[+-]?\\d+(?:\\.\\d+)?%\\s*(?:over|under)\\s*spot", RegexOption.IGNORE_CASE)
                .find(scope.text())?.value.orEmpty()
            if (premiumDisplay.isNotBlank()) usedSemanticFallback = true
        }

        val costcoUrl = scope.selectFirst("a[href*=costco.com]")?.attr("href")?.takeIf { it.isNotBlank() }
            ?: main.selectFirst("a[href*=costco.com]")?.attr("href")?.takeIf { it.isNotBlank() }

        val recordSection = safeSelectFirst(main, sel.recordSection)
        val recordSummaries = recordSection?.let { safeSelect(it, sel.recordSummary) }
            ?.map { it.text().trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()
        val stats = recordSection?.let { safeSelect(it, sel.recordStat) }?.mapNotNull { statDiv ->
            val v = statDiv.selectFirst("strong")?.text()?.trim().orEmpty()
            val l = statDiv.selectFirst("span")?.text()?.trim().orEmpty()
            if (v.isBlank() && l.isBlank()) null else ProductStat(v, l)
        }.orEmpty()

        val pureCard = safeSelectFirst(main, sel.pureCard)
            ?: main.selectFirst("a[href*=collectpure]")
        val marketplaceQuote = pureCard?.let { card ->
            val href = card.attr("href").takeIf { it.isNotBlank() }?.let { raw ->
                if (raw.startsWith("http")) raw else "${config.baseUrl}$raw"
            }
            val bidEl = safeSelectFirst(card, sel.pureBid)
            val askEl = safeSelectFirst(card, sel.pureAsk)
            val bidPrice = bidEl?.ownText()?.trim().orEmpty().ifBlank {
                Regex("Highest bid[^\\$]{0,30}(\\$[0-9,]+\\.\\d{2})", RegexOption.IGNORE_CASE)
                    .find(card.text())?.groupValues?.getOrNull(1).orEmpty()
            }
            val askPrice = askEl?.ownText()?.trim().orEmpty().ifBlank {
                Regex("Lowest ask[^\\$]{0,30}(\\$[0-9,]+\\.\\d{2})", RegexOption.IGNORE_CASE)
                    .find(card.text())?.groupValues?.getOrNull(1).orEmpty()
            }
            if (bidPrice.isBlank() && askPrice.isBlank()) {
                null
            } else {
                MarketplaceQuote(
                    providerUrl = href,
                    highestBidDisplay = bidPrice,
                    highestBidValue = parseDollarAmount(bidPrice),
                    bidPremiumPct = bidEl?.selectFirst(".pure-percent")?.text()?.trim().orEmpty(),
                    bidPremiumDollar = bidEl?.selectFirst(".pure-dollar")?.text()?.trim().orEmpty(),
                    lowestAskDisplay = askPrice,
                    lowestAskValue = parseDollarAmount(askPrice),
                    askPremiumPct = askEl?.selectFirst(".pure-percent")?.text()?.trim().orEmpty(),
                    askPremiumDollar = askEl?.selectFirst(".pure-dollar")?.text()?.trim().orEmpty(),
                    footerNote = card.selectFirst(".pure-card-footer")?.text()?.trim().orEmpty()
                )
            }
        }

        val lowestPremiums = safeSelect(main, sel.lowestPremiumRow).mapNotNull { row ->
            val spans = row.select("> span")
            val left = spans.getOrNull(0) ?: return@mapNotNull null
            val right = spans.getOrNull(1) ?: return@mapNotNull null
            LowestPremiumRecord(
                dateDisplay = left.selectFirst("strong")?.text()?.trim().orEmpty(),
                durationNote = left.selectFirst("small")?.text()?.trim().orEmpty(),
                premiumDisplay = right.selectFirst("strong")?.text()?.trim().orEmpty(),
                priceDisplay = right.selectFirst("small")?.text()?.trim().orEmpty()
            )
        }

        val mode = when {
            !usedSemanticFallback && name.isNotBlank() && priceDisplay.isNotBlank() -> ParserMode.PRIMARY_OK
            name.isNotBlank() || priceDisplay.isNotBlank() -> ParserMode.AUTO_ADAPTED
            else -> ParserMode.DEGRADED
        }
        val diag = when (mode) {
            ParserMode.PRIMARY_OK -> "Primary product detail selectors matched"
            ParserMode.AUTO_ADAPTED -> "Product detail layout shifted; auto-adapted semantically"
            ParserMode.DEGRADED -> "Unable to parse product detail fields"
        }

        return ParseOutcome(
            data = OnlineProductDetail(
                itemId = itemId,
                name = name.ifBlank { "Costco Gold Item #$itemId" },
                materialBadge = materialBadge,
                meta = meta,
                imageUrl = imageUrl,
                isInStock = isInStock,
                statusLabel = statusLabel.ifBlank { if (isInStock) "In stock" else "Out of stock" },
                checkedDisplay = checkedDisplay,
                priceDisplay = priceDisplay,
                priceValue = parseDollarAmount(priceDisplay),
                premiumDisplay = premiumDisplay,
                premiumPercent = parsePercent(premiumDisplay),
                costcoUrl = costcoUrl,
                recordSummaries = recordSummaries,
                stats = stats,
                marketplaceQuote = marketplaceQuote,
                lowestPremiums = lowestPremiums
            ),
            mode = mode,
            diagnostic = diag
        )
    }

    private fun parseStoreCard(
        card: Element,
        sel: com.costcogoldalerts.app.model.WarehouseListSelectors
    ): WarehouseSummary? {
        val href = card.attr("href")
        val slug = href.substringAfter("/warehouse-inventory/", "").substringBefore('?').substringBefore('#').trim()
        if (slug.isBlank()) return null

        val imageUrl = card.selectFirst("img")?.attr("src")?.takeIf { it.isNotBlank() }
        val eyebrows = safeSelect(card, sel.eyebrow)
        val headerEyebrow = eyebrows.firstOrNull()?.text()?.trim().orEmpty()
        val storeNumber = STORE_NUM_REGEX.find(headerEyebrow)?.groupValues?.getOrNull(1)
            ?: slug.substringBefore('-').filter(Char::isDigit)
        val cityState = headerEyebrow.substringBefore("·").trim()
        val name = safeSelectFirst(card, sel.storeName)?.text()?.trim().orEmpty().ifBlank { slug }

        val statuses = safeSelect(card, sel.statusText).map { it.text().trim() }
        val goldStatusText = statuses.firstOrNull { it.contains("gold", ignoreCase = true) }
            ?: statuses.firstOrNull().orEmpty()
        val silverStatusText = statuses.firstOrNull { it.contains("silver", ignoreCase = true) }

        val goldCount = Regex("(\\d+)").find(goldStatusText)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val silverCount = silverStatusText?.let { Regex("(\\d+)").find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }

        val timeEl = card.selectFirst("time")
        val lastScannedIso = timeEl?.attr("datetime").orEmpty()
        val lastScannedDisplay = timeEl?.text()?.trim().orEmpty()

        return WarehouseSummary(
            slug = slug,
            storeNumber = storeNumber,
            name = name,
            cityState = cityState,
            imageUrl = imageUrl,
            goldCount = goldCount,
            silverCount = silverCount,
            goldStatusText = goldStatusText,
            silverStatusText = silverStatusText,
            lastScannedIso = lastScannedIso,
            lastScannedDisplay = lastScannedDisplay
        )
    }

    /**
     * Class-name-agnostic semantic extractor for warehouse cards.
     * Works even if all CSS classes on /warehouse-inventory are completely renamed.
     */
    private fun parseWarehouseCardsSemantically(root: Element): List<WarehouseSummary> {
        val seenSlugs = LinkedHashSet<String>()
        val results = mutableListOf<WarehouseSummary>()

        for (anchor in root.select("a[href*='/warehouse-inventory/']")) {
            val href = anchor.attr("href").trim()
            val path = href.substringAfter("costcogoldinventory.com", href)
            val match = WAREHOUSE_SLUG_REGEX.find(path) ?: continue
            val slug = match.groupValues[1]
            if (!seenSlugs.add(slug)) continue

            val text = anchor.text().trim()
            if (text.length < 3) continue

            val storeNumber = STORE_NUM_REGEX.find(text)?.groupValues?.getOrNull(1)
                ?: slug.substringBefore('-').filter(Char::isDigit)
            val cityState = CITY_STATE_REGEX.find(text)?.groupValues?.getOrNull(1).orEmpty()
            val heading = anchor.selectFirst("h2, h3, h4, strong")?.text()?.trim().orEmpty()
            val name = heading.ifBlank {
                slug.substringAfter('-').substringBeforeLast('-')
                    .split('-').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
            }

            val goldMatch = Regex("(\\d+)\\s+gold\\s+item", RegexOption.IGNORE_CASE).find(text)
            val goldCount = goldMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val silverMatch = Regex("(\\d+)\\s+silver\\s+item", RegexOption.IGNORE_CASE).find(text)
            val silverCount = silverMatch?.groupValues?.getOrNull(1)?.toIntOrNull()

            val timeEl = anchor.selectFirst("time")
            val imageUrl = anchor.selectFirst("img")?.attr("src")?.takeIf { it.isNotBlank() }

            results.add(
                WarehouseSummary(
                    slug = slug,
                    storeNumber = storeNumber,
                    name = name,
                    cityState = cityState,
                    imageUrl = imageUrl,
                    goldCount = goldCount,
                    silverCount = silverCount,
                    goldStatusText = "$goldCount gold item(s) recorded",
                    silverStatusText = silverCount?.let { "$it silver item(s) recorded" },
                    lastScannedIso = timeEl?.attr("datetime").orEmpty(),
                    lastScannedDisplay = timeEl?.text()?.trim().orEmpty()
                )
            )
        }
        return results
    }

    private fun parseSightingsSemantically(root: Element): List<WarehouseProductSighting> {
        val seen = LinkedHashSet<String>()
        val list = mutableListOf<WarehouseProductSighting>()
        for (a in root.select("a[href*='/online-inventory/']")) {
            val href = a.attr("href")
            val id = extractItemIdFromPath(href) ?: continue
            if (!seen.add(id)) continue
            val container = a.parent()?.parent() ?: a
            val timeEl = container.selectFirst("time")
            val name = a.text().trim().ifBlank { "Item #$id" }
            list.add(
                WarehouseProductSighting(
                    itemId = id,
                    name = name,
                    meta = "Item $id",
                    imageUrl = container.selectFirst("img")?.attr("src")?.takeIf { it.isNotBlank() },
                    lastSeenDisplay = timeEl?.text()?.trim().orEmpty(),
                    lastSeenIso = timeEl?.attr("datetime").orEmpty(),
                    detailUrl = href
                )
            )
        }
        return list
    }

    private fun parsePrimaryOnlineInStockCard(card: Element): OnlineProductSummary? {
        val href = card.attr("href")
        val itemId = extractItemIdFromPath(href) ?: return null
        val img = card.selectFirst(".catalog-image img, img")?.attr("src")?.takeIf { it.isNotBlank() }
        val title = card.selectFirst(".catalog-identity strong, strong")?.text()?.trim().orEmpty()
        val meta = card.selectFirst(".catalog-identity small, small")?.text()?.trim().orEmpty()
        val priceDisplay = card.selectFirst(".catalog-figures strong")?.text()?.trim().orEmpty()
            .ifBlank { DOLLAR_REGEX.find(card.text())?.value.orEmpty() }
        val premiumDisplay = card.selectFirst(".catalog-premium")?.text()?.trim().orEmpty()
            .ifBlank { PERCENT_REGEX.find(card.text())?.value.orEmpty() }

        return OnlineProductSummary(
            itemId = itemId,
            name = title.ifBlank { "Item #$itemId" },
            meta = meta,
            imageUrl = img,
            priceDisplay = priceDisplay,
            priceValue = parseDollarAmount(priceDisplay),
            premiumDisplay = premiumDisplay,
            premiumPercent = parsePercent(premiumDisplay),
            isInStock = true
        )
    }

    private fun parsePrimaryOnlineSoldRow(row: Element, soldLinkSelector: String): OnlineProductSummary? {
        val link = safeSelectFirst(row, soldLinkSelector) ?: row.selectFirst("a[href*='/online-inventory/']") ?: return null
        val href = link.attr("href")
        val itemId = extractItemIdFromPath(href) ?: return null
        val img = link.selectFirst("img")?.attr("src")?.takeIf { it.isNotBlank() }
        val smallMeta = link.selectFirst("small")?.text()?.trim().orEmpty()
        val nameEl = link.selectFirst("strong")
            ?: link.select("span").firstOrNull { !it.hasClass("sold-image") }
        val title = (nameEl?.ownText()?.trim().orEmpty()).ifBlank {
            link.text().replace(smallMeta, "").trim()
        }

        val tds = row.select("td")
        val priceDisplay = tds.getOrNull(0)?.text()?.trim().orEmpty()
        val premiumDisplay = tds.getOrNull(1)?.text()?.trim().orEmpty()
        val soldTimeEl = tds.getOrNull(2)?.selectFirst("time")
        val soldOutDisplay = soldTimeEl?.text()?.trim() ?: tds.getOrNull(2)?.text()?.trim().orEmpty()
        val soldOutTooltip = soldTimeEl?.attr("title")?.takeIf { it.isNotBlank() }

        return OnlineProductSummary(
            itemId = itemId,
            name = title.ifBlank { "Item #$itemId" },
            meta = smallMeta,
            imageUrl = img,
            priceDisplay = priceDisplay,
            priceValue = parseDollarAmount(priceDisplay),
            premiumDisplay = premiumDisplay,
            premiumPercent = parsePercent(premiumDisplay),
            isInStock = false,
            soldOutDisplay = soldOutDisplay,
            soldOutTooltip = soldOutTooltip
        )
    }

    /**
     * Class-name-agnostic semantic extractor for /online-inventory.
     */
    private fun parseOnlineItemsSemantically(doc: Document): Pair<List<OnlineProductSummary>, List<OnlineProductSummary>> {
        val inStock = mutableListOf<OnlineProductSummary>()
        val outOfStock = mutableListOf<OnlineProductSummary>()
        val seen = LinkedHashSet<String>()

        for (anchor in doc.select("a[href*='/online-inventory/']")) {
            val href = anchor.attr("href")
            val itemId = extractItemIdFromPath(href) ?: continue
            if (!seen.add(itemId)) continue

            val rowParent = anchor.closest("tr")
            val container = rowParent ?: anchor
            val fullText = container.text()
            val priceDisplay = DOLLAR_REGEX.find(fullText)?.value.orEmpty()
            val premiumDisplay = Regex("[+-]?\\d+(?:\\.\\d+)?%\\s*(?:over spot)?", RegexOption.IGNORE_CASE)
                .find(fullText)?.value?.trim().orEmpty()
            if (priceDisplay.isBlank()) continue

            val isTableSoldRow = rowParent != null || fullText.contains("ago", ignoreCase = true)
            val meta = anchor.selectFirst("small")?.text()?.trim().orEmpty()
            val title = anchor.selectFirst("strong")?.text()?.trim()
                ?.takeIf { !it.startsWith("$") }
                ?: anchor.text().replace(priceDisplay, "").replace(premiumDisplay, "").replace(meta, "").trim()
            val img = container.selectFirst("img")?.attr("src")?.takeIf { it.isNotBlank() }
            val soldOutDisplay = if (isTableSoldRow) container.selectFirst("time")?.text()?.trim() else null

            val item = OnlineProductSummary(
                itemId = itemId,
                name = title.ifBlank { "Item #$itemId" },
                meta = meta.ifBlank { "Item $itemId" },
                imageUrl = img,
                priceDisplay = priceDisplay,
                priceValue = parseDollarAmount(priceDisplay),
                premiumDisplay = premiumDisplay,
                premiumPercent = parsePercent(premiumDisplay),
                isInStock = !isTableSoldRow,
                soldOutDisplay = soldOutDisplay
            )
            if (isTableSoldRow) outOfStock.add(item) else inStock.add(item)
        }
        return inStock to outOfStock
    }

    private fun parseMetalSection(
        metal: String,
        summaryCard: Element?,
        detailSection: Element?,
        sel: com.costcogoldalerts.app.model.WarehouseDetailSelectors
    ): MetalSection? {
        if (summaryCard == null && detailSection == null) return null

        val headline = summaryCard?.selectFirst("h2")?.text()?.trim().orEmpty()
        val inStockCount = Regex("(\\d+)").find(headline)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val latestRestockDisplay = summaryCard?.selectFirst("p.seo-note time, time")?.text()?.trim()

        val recentSightings = summaryCard?.let { safeSelect(it, sel.sightingItem) }?.mapNotNull { li ->
            val link = li.selectFirst("a")
            val name = link?.text()?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            val href = link?.attr("href")?.takeIf { it.isNotBlank() }
            val spans = li.select("div > span")
            val meta = spans.getOrNull(0)?.text()?.trim().orEmpty()
            val timeEl = li.selectFirst("time")
            WarehouseProductSighting(
                itemId = extractItemIdFromPath(href.orEmpty()) ?: Regex("Item\\s+(\\d+)").find(meta)?.groupValues?.getOrNull(1),
                name = name,
                meta = meta,
                imageUrl = li.selectFirst("img")?.attr("src")?.takeIf { it.isNotBlank() },
                lastSeenDisplay = timeEl?.text()?.trim().orEmpty(),
                lastSeenIso = timeEl?.attr("datetime").orEmpty(),
                detailUrl = href
            )
        }.orEmpty()

        val sevenDayLabel = detailSection?.selectFirst(".seo-section-head p, p")?.text()?.trim().orEmpty()
        val sevenDayActivity = detailSection?.let { safeSelect(it, sel.activityDay) }?.map { dayEl ->
            val spans = dayEl.select("span")
            val dayShort = spans.getOrNull(0)?.text()?.trim().orEmpty()
            val dateLabel = spans.getOrNull(1)?.text()?.trim().orEmpty()
            val desc = dayEl.selectFirst(".visually-hidden")?.text()?.trim().orEmpty()
            val hasStock = dayEl.className().isNotBlank() ||
                (desc.isNotBlank() && !desc.contains("no stock", ignoreCase = true))
            DayActivity(dayShort, dateLabel, hasStock, desc)
        }.orEmpty()

        val activityNote = detailSection?.selectFirst(".seo-weekly p.seo-note")?.text()?.trim().orEmpty()

        val latestRestocks = detailSection?.let { safeSelect(it, sel.restockItem) }?.mapNotNull { li ->
            val productName = li.selectFirst(".seo-restock-product strong, strong")?.text()?.trim().orEmpty()
            if (productName.isBlank()) return@mapNotNull null
            val imageUrl = li.selectFirst(".seo-restock-product img, img")?.attr("src")?.takeIf { it.isNotBlank() }
            val restocked = li.selectFirst(".seo-restock-start time, time")?.text()?.trim().orEmpty()
            val duration = li.selectFirst(".seo-restock-duration strong")?.text()?.trim()?.takeIf { it.isNotBlank() }
            val endText = li.selectFirst(".seo-restock-end")?.text()?.trim().orEmpty()
            RestockEvent(
                productName = productName,
                imageUrl = imageUrl,
                restockedDisplay = restocked,
                durationText = duration,
                soldOutDisplay = endText
            )
        }.orEmpty()

        val allTimeHistory = detailSection?.let { safeSelect(it, sel.allTimeRow) }?.mapNotNull { tr ->
            val link = tr.selectFirst("th a, a")
            val meta = link?.selectFirst("small")?.text()?.trim().orEmpty()
            val titleSpan = link?.selectFirst("span")
            val name = titleSpan?.ownText()?.trim().orEmpty().ifBlank {
                link?.text()?.replace(meta, "")?.trim().orEmpty()
            }
            if (name.isBlank()) return@mapNotNull null
            val href = link?.attr("href")?.takeIf { it.isNotBlank() }
            val tds = tr.select("td")
            val statusTd = tds.getOrNull(0)
            val statusClean = statusTd?.clone()?.apply { select(".seo-cell-label").remove() }?.text()?.trim().orEmpty()
            val timeEl = tds.getOrNull(1)?.selectFirst("time")
            WarehouseProductSighting(
                itemId = extractItemIdFromPath(href.orEmpty()) ?: Regex("Item\\s+(\\d+)").find(meta)?.groupValues?.getOrNull(1),
                name = name,
                meta = meta,
                imageUrl = link?.selectFirst("img")?.attr("src")?.takeIf { it.isNotBlank() },
                lastSeenDisplay = timeEl?.text()?.trim().orEmpty(),
                lastSeenIso = timeEl?.attr("datetime").orEmpty(),
                detailUrl = href,
                statusText = statusClean.ifBlank { null }
            )
        }.orEmpty()

        return MetalSection(
            metal = metal,
            headline = headline,
            inStockCount = inStockCount,
            latestRestockDisplay = latestRestockDisplay,
            recentSightings = recentSightings,
            sevenDayLabel = sevenDayLabel,
            sevenDayActivity = sevenDayActivity,
            activityNote = activityNote,
            latestRestocks = latestRestocks,
            allTimeHistory = allTimeHistory
        )
    }

    private fun safeSelect(root: Element, cssQuery: String): List<Element> {
        if (cssQuery.isBlank()) return emptyList()
        return runCatching { root.select(cssQuery) }.getOrDefault(emptyList())
    }

    private fun safeSelectFirst(root: Element, cssQuery: String): Element? {
        if (cssQuery.isBlank()) return null
        return runCatching { root.selectFirst(cssQuery) }.getOrNull()
    }

    internal fun extractItemIdFromPath(path: String): String? {
        return Regex("/online-inventory/(\\d+)").find(path)?.groupValues?.getOrNull(1)
    }

    internal fun parseDollarAmount(raw: String): Double? {
        val cleaned = raw.replace(Regex("[^0-9.]"), "")
        return cleaned.toDoubleOrNull()
    }

    internal fun parsePercent(raw: String): Double? {
        val match = PERCENT_REGEX.find(raw) ?: return null
        return match.groupValues[1].toDoubleOrNull()
    }
}
