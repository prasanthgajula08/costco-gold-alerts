package com.costcogoldalerts.app.data

import com.costcogoldalerts.app.model.DayActivity
import com.costcogoldalerts.app.model.LowestPremiumRecord
import com.costcogoldalerts.app.model.MarketplaceQuote
import com.costcogoldalerts.app.model.MetalSection
import com.costcogoldalerts.app.model.OnlineInventoryPage
import com.costcogoldalerts.app.model.OnlineProductDetail
import com.costcogoldalerts.app.model.OnlineProductSummary
import com.costcogoldalerts.app.model.ProductStat
import com.costcogoldalerts.app.model.RestockEvent
import com.costcogoldalerts.app.model.WarehouseDetail
import com.costcogoldalerts.app.model.WarehouseProductSighting
import com.costcogoldalerts.app.model.WarehouseSearchPage
import com.costcogoldalerts.app.model.WarehouseSummary
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

object CostcoGoldParser {
    const val BASE_URL = "https://costcogoldinventory.com"

    fun parseWarehouseList(html: String, currentPage: Int = 1): WarehouseSearchPage {
        val doc = Jsoup.parse(html, BASE_URL)
        val cards = doc.select("a.seo-card.seo-store")
        val warehouses = cards.mapNotNull { parseStoreCard(it) }

        val countHeading = doc.selectFirst("section h2, .seo-section-head h2")
        val sectionTitle = countHeading?.ownText()?.trim().orEmpty().ifBlank { "Warehouses" }
        val badgeCount = countHeading?.selectFirst("span")?.text()?.filter(Char::isDigit)?.toIntOrNull()
        val totalCount = badgeCount ?: warehouses.size

        val nextPageHref = doc.select("a[href*='page=']").any { link ->
            val href = link.attr("href")
            val pageNum = Regex("page=(\\d+)").find(href)?.groupValues?.getOrNull(1)?.toIntOrNull()
            pageNum != null && pageNum > currentPage
        }

        return WarehouseSearchPage(
            warehouses = warehouses,
            totalMatchingCount = totalCount,
            currentPage = currentPage,
            hasNextPage = nextPageHref,
            sectionTitle = sectionTitle
        )
    }

    fun parseWarehouseDetail(html: String, slug: String): WarehouseDetail {
        val doc = Jsoup.parse(html, BASE_URL)
        val main = doc.selectFirst("main") ?: doc.body()

        val heroEyebrow = main.selectFirst(".seo-hero .seo-eyebrow")?.text().orEmpty()
        val identity = main.selectFirst(".seo-store-identity")
        val photoUrl = identity?.selectFirst("img.seo-store-photo")?.attr("src")?.takeIf { it.isNotBlank() }
        val h2 = identity?.selectFirst(".seo-store-address h2")
        val storeNumSpan = h2?.selectFirst("span")?.text().orEmpty()
        val storeNumber = Regex("#(\\d+)").find(storeNumSpan)?.groupValues?.getOrNull(1)
            ?: Regex("#(\\d+)").find(heroEyebrow)?.groupValues?.getOrNull(1)
            ?: slug.substringBefore('-').filter(Char::isDigit)
        val name = h2?.ownText()?.trim().orEmpty().ifBlank {
            slug.substringAfter('-').replace('-', ' ').replaceFirstChar { it.uppercase() }
        }
        val cityState = heroEyebrow.substringAfter("·", "").trim().ifBlank {
            identity?.selectFirst("address")?.text()?.substringAfterLast('\n')?.trim().orEmpty()
        }

        val addressEl = identity?.selectFirst("address")
        val address = addressEl?.html()
            ?.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            ?.let { Jsoup.parse(it).text().replace(" ,", ",") }
            ?.let { raw ->
                // Preserve street / city newline if <br> was present
                val lines = addressEl.html()
                    .split(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE))
                    .map { Jsoup.parse(it).text().trim() }
                    .filter { it.isNotBlank() }
                if (lines.isNotEmpty()) lines.joinToString("\n") else raw
            }
            .orEmpty()

        val phone = identity?.selectFirst("a[href^=tel:]")?.text()?.trim()?.takeIf { it.isNotBlank() }
        val directionsUrl = identity?.selectFirst("a[href*=google.com/maps]")?.attr("href")?.takeIf { it.isNotBlank() }

        val freshness = main.selectFirst(".seo-store-freshness")
        val scannedTimeEl = freshness?.selectFirst("time")
        val lastScannedIso = scannedTimeEl?.attr("datetime").orEmpty()
        val lastScannedDisplay = scannedTimeEl?.text()?.trim().orEmpty()
        val timezoneText = freshness?.select("span")?.lastOrNull()?.text()?.trim().orEmpty()

        val summaryCards = main.select(".seo-metal-summary article.seo-card")
        val goldSummaryCard = summaryCards.firstOrNull {
            it.selectFirst(".seo-metal-label")?.attr("data-metal").equals("gold", ignoreCase = true)
        }
        val silverSummaryCard = summaryCards.firstOrNull {
            it.selectFirst(".seo-metal-label")?.attr("data-metal").equals("silver", ignoreCase = true)
        }

        val goldSection = parseMetalSection("Gold", goldSummaryCard, main.selectFirst("section#gold"))
        val silverSection = parseMetalSection("Silver", silverSummaryCard, main.selectFirst("section#silver"))

        val nearbyWarehouses = main.select("section#nearby-warehouses a.seo-card.seo-store")
            .mapNotNull { parseStoreCard(it) }

        return WarehouseDetail(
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
        )
    }

    fun parseOnlineInventory(html: String, currentPage: Int = 1): OnlineInventoryPage {
        val doc = Jsoup.parse(html, BASE_URL)
        val spotBlock = doc.selectFirst(".catalog-spot")
        val goldSpotDisplay = spotBlock?.selectFirst("strong")?.text()?.trim().orEmpty()
        val spotTimeEl = spotBlock?.selectFirst("time")
        val spotUpdatedDisplay = spotTimeEl?.text()?.trim().orEmpty()
        val spotUpdatedIso = spotTimeEl?.attr("datetime").orEmpty()

        val inStockSection = doc.selectFirst("section#in-stock")
        val inStockCount = inStockSection?.selectFirst(".catalog-count")?.text()?.filter(Char::isDigit)?.toIntOrNull()
        val inStockItems = inStockSection?.select("ul.catalog-shelf li a.catalog-card")?.mapNotNull { card ->
            val href = card.attr("href")
            val itemId = extractItemIdFromPath(href) ?: return@mapNotNull null
            val img = card.selectFirst(".catalog-image img")?.attr("src")?.takeIf { it.isNotBlank() }
            val title = card.selectFirst(".catalog-identity strong")?.text()?.trim().orEmpty()
            val meta = card.selectFirst(".catalog-identity small")?.text()?.trim().orEmpty()
            val priceDisplay = card.selectFirst(".catalog-figures strong")?.text()?.trim().orEmpty()
            val premiumDisplay = card.selectFirst(".catalog-premium")?.text()?.trim().orEmpty()

            OnlineProductSummary(
                itemId = itemId,
                name = title,
                meta = meta,
                imageUrl = img,
                priceDisplay = priceDisplay,
                priceValue = parseDollarAmount(priceDisplay),
                premiumDisplay = premiumDisplay,
                premiumPercent = parsePercent(premiumDisplay),
                isInStock = true
            )
        }.orEmpty()

        val outSection = doc.selectFirst("section#out-of-stock")
        val outOfStockCount = outSection?.selectFirst(".catalog-count")?.text()?.filter(Char::isDigit)?.toIntOrNull()
        val outOfStockItems = outSection?.select("table tbody tr")?.mapNotNull { row ->
            val link = row.selectFirst("a.sold-product") ?: return@mapNotNull null
            val href = link.attr("href")
            val itemId = extractItemIdFromPath(href) ?: return@mapNotNull null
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

            OnlineProductSummary(
                itemId = itemId,
                name = title,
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
        }.orEmpty()

        val hasMoreOut = outSection?.select("a[href*='page=']")?.any { link ->
            val pageNum = Regex("page=(\\d+)").find(link.attr("href"))?.groupValues?.getOrNull(1)?.toIntOrNull()
            pageNum != null && pageNum > currentPage
        } == true

        return OnlineInventoryPage(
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
        )
    }

    fun parseOnlineProductDetail(html: String, itemId: String): OnlineProductDetail {
        val doc = Jsoup.parse(html, BASE_URL)
        val main = doc.selectFirst("main") ?: doc.body()
        val hero = main.selectFirst("section.hero")

        val materialBadge = hero?.selectFirst(".material")?.text()?.trim().orEmpty()
        val imageUrl = hero?.selectFirst(".product-portrait img")?.attr("src")?.takeIf { it.isNotBlank() }
        val statusEl = hero?.selectFirst(".stock-status")
        val statusLabel = statusEl?.text()?.trim().orEmpty()
        val isInStock = statusEl?.hasClass("available") == true ||
            statusLabel.startsWith("In stock", ignoreCase = true)
        val checkedDisplay = hero?.selectFirst("time.timestamp")?.text()?.trim().orEmpty()
        val name = hero?.selectFirst("h1#product-name")?.text()?.trim().orEmpty()
        val meta = hero?.selectFirst(".product-meta")?.text()?.trim().orEmpty()
        val priceDisplay = hero?.selectFirst(".main-price")?.text()?.trim().orEmpty()
        val premiumDisplay = hero?.selectFirst(".premium")?.text()?.trim().orEmpty()
        val costcoUrl = hero?.selectFirst("a[href*=costco.com]")?.attr("href")?.takeIf { it.isNotBlank() }

        val recordSection = main.selectFirst("section#record")
        val recordSummaries = recordSection?.select("p.record-summary")
            ?.map { it.text().trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()
        val stats = recordSection?.select(".record-stats > div")?.mapNotNull { statDiv ->
            val v = statDiv.selectFirst("strong")?.text()?.trim().orEmpty()
            val l = statDiv.selectFirst("span")?.text()?.trim().orEmpty()
            if (v.isBlank() && l.isBlank()) null else ProductStat(v, l)
        }.orEmpty()

        val pureCard = main.selectFirst("a.pure-market-card")
        val marketplaceQuote = pureCard?.let { card ->
            val href = card.attr("href").takeIf { it.isNotBlank() }?.let { raw ->
                if (raw.startsWith("http")) raw else "$BASE_URL$raw"
            }
            val bidEl = card.selectFirst("#pure-bid dd")
            val askEl = card.selectFirst("#pure-ask dd")
            val bidPrice = bidEl?.ownText()?.trim().orEmpty()
            val askPrice = askEl?.ownText()?.trim().orEmpty()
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

        val lowestPremiums = main.select(".best-window-facts").mapNotNull { row ->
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

        return OnlineProductDetail(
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
        )
    }

    private fun parseStoreCard(card: Element): WarehouseSummary? {
        val href = card.attr("href")
        val slug = href.substringAfter("/warehouse-inventory/", "").substringBefore('?').substringBefore('#').trim()
        if (slug.isBlank()) return null

        val imageUrl = card.selectFirst("img")?.attr("src")?.takeIf { it.isNotBlank() }
        val eyebrows = card.select("span.seo-eyebrow")
        val headerEyebrow = eyebrows.firstOrNull()?.text()?.trim().orEmpty()
        val storeNumber = Regex("#(\\d+)").find(headerEyebrow)?.groupValues?.getOrNull(1)
            ?: slug.substringBefore('-').filter(Char::isDigit)
        val cityState = headerEyebrow.substringBefore("·").trim()
        val name = card.selectFirst("h3")?.text()?.trim().orEmpty().ifBlank { slug }

        val statuses = card.select("p.seo-store-status").map { it.text().trim() }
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

    private fun parseMetalSection(
        metal: String,
        summaryCard: Element?,
        detailSection: Element?
    ): MetalSection? {
        if (summaryCard == null && detailSection == null) return null

        val headline = summaryCard?.selectFirst("h2")?.text()?.trim().orEmpty()
        val inStockCount = Regex("(\\d+)").find(headline)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val latestRestockDisplay = summaryCard?.selectFirst("p.seo-note time")?.text()?.trim()

        val recentSightings = summaryCard?.select("ul.seo-metal-sightings li")?.mapNotNull { li ->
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

        val sevenDayLabel = detailSection?.selectFirst(".seo-section-head p")?.text()?.trim().orEmpty()
        val sevenDayActivity = detailSection?.select(".seo-activity-strip > div[role=listitem]")?.map { dayEl ->
            val spans = dayEl.select("span")
            val dayShort = spans.getOrNull(0)?.text()?.trim().orEmpty()
            val dateLabel = spans.getOrNull(1)?.text()?.trim().orEmpty()
            val desc = dayEl.selectFirst(".visually-hidden")?.text()?.trim().orEmpty()
            val hasStock = dayEl.className().isNotBlank() ||
                (desc.isNotBlank() && !desc.contains("no stock", ignoreCase = true))
            DayActivity(dayShort, dateLabel, hasStock, desc)
        }.orEmpty()

        val activityNote = detailSection?.selectFirst(".seo-weekly p.seo-note")?.text()?.trim().orEmpty()

        val latestRestocks = detailSection?.select("ol.seo-restock-timeline li")?.mapNotNull { li ->
            val productName = li.selectFirst(".seo-restock-product strong")?.text()?.trim().orEmpty()
            if (productName.isBlank()) return@mapNotNull null
            val imageUrl = li.selectFirst(".seo-restock-product img")?.attr("src")?.takeIf { it.isNotBlank() }
            val restocked = li.selectFirst(".seo-restock-start time")?.text()?.trim().orEmpty()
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

        val allTimeHistory = detailSection?.select(".seo-product-roster table tbody tr")?.mapNotNull { tr ->
            val link = tr.selectFirst("th a")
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

    internal fun extractItemIdFromPath(path: String): String? {
        return Regex("/online-inventory/(\\d+)").find(path)?.groupValues?.getOrNull(1)
    }

    internal fun parseDollarAmount(raw: String): Double? {
        val cleaned = raw.replace(Regex("[^0-9.]"), "")
        return cleaned.toDoubleOrNull()
    }

    internal fun parsePercent(raw: String): Double? {
        val match = Regex("([+-]?\\d+(?:\\.\\d+)?)\\s*%").find(raw) ?: return null
        return match.groupValues[1].toDoubleOrNull()
    }
}
