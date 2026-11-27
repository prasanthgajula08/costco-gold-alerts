package com.costcogoldalerts.app

import com.costcogoldalerts.app.data.CostcoGoldParser
import com.costcogoldalerts.app.model.ParserMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CostcoGoldParserTest {

    @Test
    fun parseWarehouseList_handlesPhotosAndMissingPhotos() {
        val html = """
            <section>
              <h2>Gold reported in stock <span>111</span></h2>
              <div class="seo-store-grid">
                <a class="seo-card seo-store" href="/warehouse-inventory/1343-meridian-id">
                  <img src="https://oneshot-warehouse-images.s3.amazonaws.com/warehouses/1343.jpg" />
                  <div>
                    <span class="seo-eyebrow">MERIDIAN, ID · #1343</span>
                    <h3>Meridian</h3>
                    <p class="seo-store-status">1 gold item recorded in stock</p>
                    <span class="seo-eyebrow">Last scanned <time datetime="2026-11-27T18:36:46Z">Nov 27, 2026 · 11:36 AM</time> · local</span>
                  </div>
                </a>
                <a class="seo-card seo-store" href="/warehouse-inventory/1806-meridian-id">
                  <div>
                    <span class="seo-eyebrow">MERIDIAN, ID · #1806</span>
                    <h3>S Meridian</h3>
                    <p class="seo-store-status">2 gold items recorded in stock</p>
                    <span class="seo-eyebrow">Last scanned <time datetime="2026-11-27T18:39:51Z">Nov 27, 2026 · 11:39 AM</time> · local</span>
                  </div>
                </a>
              </div>
              <a href="/warehouse-inventory?page=2#more-warehouses">Next</a>
            </section>
        """.trimIndent()

        val page = CostcoGoldParser.parseWarehouseList(html, currentPage = 1)
        assertEquals(111, page.totalMatchingCount)
        assertTrue(page.hasNextPage)
        assertEquals(2, page.warehouses.size)

        val first = page.warehouses[0]
        assertEquals("1343-meridian-id", first.slug)
        assertEquals("1343", first.storeNumber)
        assertEquals("Meridian", first.name)
        assertEquals("MERIDIAN, ID", first.cityState)
        assertEquals(1, first.goldCount)
        assertNotNull(first.imageUrl)

        val second = page.warehouses[1]
        assertEquals("1806-meridian-id", second.slug)
        assertEquals("S Meridian", second.name)
        assertEquals(2, second.goldCount)
        assertNull(second.imageUrl)
    }

    @Test
    fun parseWarehouseDetail_extractsAddressMetalsRestocksAndNearby() {
        val html = """
            <main>
              <header class="seo-hero"><div><span class="seo-eyebrow">Costco #736 · Chandler, AZ</span></div></header>
              <aside class="seo-card seo-store-identity">
                <img class="seo-store-photo" src="https://oneshot-warehouse-images.s3.amazonaws.com/warehouses/736.jpg" />
                <div class="seo-store-address">
                  <h2>Chandler <span>Warehouse #736</span></h2>
                  <address>595 S GALLERIA WAY<br>CHANDLER, AZ 85226-4932</address>
                </div>
                <div class="seo-store-actions">
                  <a href="tel:(480) 375-2051">(480) 375-2051</a>
                  <a class="plain-action" href="https://www.google.com/maps/search/?api=1&query=Costco+Chandler">Get directions ↗</a>
                </div>
              </aside>
              <div class="seo-store-freshness">
                <span>Last scanned <time datetime="2026-11-27T18:31:00Z">Nov 27, 2026 · 11:31 AM</time></span>
                <span>All times local · America/Phoenix</span>
              </div>
              <div class="seo-metal-summary">
                <article class="seo-card">
                  <span class="seo-metal-label" data-metal="gold">Gold</span>
                  <h2>2 products recorded in stock</h2>
                  <p class="seo-note">Latest recorded restock <time datetime="2026-11-09T21:17:22Z">Nov 9, 2026 · 2:17 PM</time></p>
                  <ul class="seo-metal-sightings">
                    <li>
                      <img src="https://example.com/1943308.webp" />
                      <div>
                        <a href="/online-inventory/1943308">1 oz PAMP Lady Fortuna Veriscan</a>
                        <span>1 oz · Item 1943308</span>
                        <span>Last seen <time datetime="2026-11-20T23:12:42Z">Nov 20, 2026 · 4:12 PM</time></span>
                      </div>
                    </li>
                  </ul>
                </article>
              </div>
              <section id="gold">
                <div class="seo-section-head"><p>Seven days of activity · Nov 21–Nov 27</p></div>
                <div class="seo-weekly">
                  <div class="seo-activity-strip">
                    <div role="listitem" class="is-active"><span>Sat</span><b></b><span>Nov 21</span><span class="visually-hidden">Recorded stock</span></div>
                    <div role="listitem" class=""><span>Sun</span><b></b><span>Nov 22</span><span class="visually-hidden">No stock recorded</span></div>
                  </div>
                </div>
                <ol class="seo-restock-timeline">
                  <li>
                    <div class="seo-restock-start"><span>Restocked</span><time>Nov 9, 2026 · 2:17 PM</time></div>
                    <div class="seo-restock-product"><strong>1 oz PAMP Good Luck Crane</strong></div>
                    <div class="seo-restock-duration"><span>Recorded in stock for </span><strong>30 minutes</strong></div>
                    <div class="seo-restock-end">Sold out Nov 9, 2026 · 2:47 PM</div>
                  </li>
                </ol>
              </section>
              <section id="nearby-warehouses">
                <a class="seo-card seo-store" href="/warehouse-inventory/481-gilbert-az">
                  <div>
                    <span class="seo-eyebrow">GILBERT, AZ · #481</span>
                    <h3>Gilbert</h3>
                    <p class="seo-store-status">1 gold item recorded in stock</p>
                    <p class="seo-store-status">1 silver item recorded in stock</p>
                    <span class="seo-eyebrow">Last scanned <time datetime="2026-11-27T18:29:03Z">Nov 27, 2026 · 11:29 AM</time></span>
                  </div>
                </a>
              </section>
            </main>
        """.trimIndent()

        val detail = CostcoGoldParser.parseWarehouseDetail(html, "736-chandler-az")
        assertEquals("Chandler", detail.name)
        assertEquals("736", detail.storeNumber)
        assertEquals("(480) 375-2051", detail.phone)
        assertTrue(detail.address.contains("595 S GALLERIA WAY"))

        val gold = detail.goldSection!!
        assertEquals(2, gold.inStockCount)
        assertEquals(1, gold.recentSightings.size)
        assertEquals("1943308", gold.recentSightings[0].itemId)
        assertEquals(2, gold.sevenDayActivity.size)
        assertTrue(gold.sevenDayActivity[0].hasStock)
        assertFalse(gold.sevenDayActivity[1].hasStock)
        assertEquals(1, gold.latestRestocks.size)
        assertEquals("30 minutes", gold.latestRestocks[0].durationText)

        assertEquals(1, detail.nearbyWarehouses.size)
        assertEquals(1, detail.nearbyWarehouses[0].silverCount)
    }

    @Test
    fun parseOnlineInventoryAndProductDetail_extractsSpotPricesAndPureQuote() {
        val listHtml = """
            <div class="catalog-spot">
              <span>Gold spot / troy oz</span>
              <strong>$3,638.90</strong>
              <small><time datetime="2026-11-27T18:39:52Z">Nov 27, 1:39 PM ET</time></small>
            </div>
            <section id="in-stock">
              <h2>In stock on Costco.com <span class="catalog-count">10</span></h2>
              <ul class="catalog-shelf">
                <li>
                  <a class="catalog-card" href="/online-inventory/1801206">
                    <span class="catalog-image"><img src="https://example.com/1801206.webp" /></span>
                    <span class="catalog-identity">
                      <strong>100 g PAMP Lady Fortuna Veriscan</strong>
                      <small>100 g · Item 1801206</small>
                    </span>
                    <span class="catalog-figures">
                      <strong>$11,999.99</strong>
                      <span class="catalog-premium">+2.6% <span>over spot</span></span>
                    </span>
                  </a>
                </li>
              </ul>
            </section>
            <section id="out-of-stock">
              <h2>Out of stock <span class="catalog-count">74</span></h2>
              <table><tbody>
                <tr>
                  <th><a class="sold-product" href="/online-inventory/1943085"><span>1 oz Rand Refinery<small>1 oz · Item 1943085</small></span></a></th>
                  <td>$3,709.99</td>
                  <td>+2.7%</td>
                  <td><time title="Nov 26, 2026 9:22 PM ET">16h ago</time></td>
                </tr>
              </tbody></table>
            </section>
        """.trimIndent()

        val online = CostcoGoldParser.parseOnlineInventory(listHtml)
        assertEquals("$3,638.90", online.goldSpotDisplay)
        assertEquals(3638.90, online.goldSpotValue ?: 0.0, 0.01)
        assertEquals(10, online.inStockCount)
        assertEquals(1, online.inStockItems.size)
        assertEquals(2.6, online.inStockItems[0].premiumPercent ?: 0.0, 0.01)
        assertEquals(1, online.outOfStockItems.size)
        assertEquals("16h ago", online.outOfStockItems[0].soldOutDisplay)

        val detailHtml = """
            <main>
              <section class="hero">
                <figure class="product-portrait">
                  <span class="material">Gold · 1 oz</span>
                  <img src="https://example.com/full.webp" />
                </figure>
                <span class="stock-status available">In stock on Costco.com</span>
                <time class="timestamp">Checked Nov 27, 1:39 PM ET</time>
                <h1 id="product-name">1 oz PAMP Lady Fortuna Veriscan</h1>
                <p class="product-meta">1 oz gold · Item 1943308</p>
                <strong class="main-price">$3,749.99</strong>
                <div class="premium">+3.1% <span>over spot</span></div>
                <a class="plain-action" href="https://www.costco.com/p/-/1-oz-gold-bar/4000363990">View at Costco ↗</a>
              </section>
              <a class="pure-market-card" href="/go/collectpure/1943308/test">
                <dl class="pure-price-panels">
                  <div id="pure-bid"><dd>$3,667.65<div class="pure-premiums"><span class="pure-percent">+0.80%</span><span class="pure-dollar">+$28.95 / bar</span></div></dd></div>
                  <div id="pure-ask"><dd>$3,679.70<div class="pure-premiums"><span class="pure-percent">+1.04%</span><span class="pure-dollar">+$38.00 / bar</span></div></dd></div>
                </dl>
                <div class="pure-card-footer"><p>Per bar, before fees and shipping.</p></div>
              </a>
            </main>
        """.trimIndent()

        val detail = CostcoGoldParser.parseOnlineProductDetail(detailHtml, "1943308")
        assertTrue(detail.isInStock)
        assertEquals(3749.99, detail.priceValue ?: 0.0, 0.01)
        assertEquals(3.1, detail.premiumPercent ?: 0.0, 0.01)
        assertEquals("https://www.costco.com/p/-/1-oz-gold-bar/4000363990", detail.costcoUrl)
        assertNotNull(detail.marketplaceQuote)
        assertEquals(3667.65, detail.marketplaceQuote?.highestBidValue ?: 0.0, 0.01)
        assertEquals(3679.70, detail.marketplaceQuote?.lowestAskValue ?: 0.0, 0.01)
    }

    @Test
    fun semanticAutoAdaptation_recoversWhenAllCssClassesAreRenamed() {
        // Completely redesigned HTML with zero original .seo-* or .catalog-* classes
        val redesignedWarehousesHtml = """
            <div class="new-grid-v2">
              <a class="totally-new-tile" href="/warehouse-inventory/1806-meridian-id">
                <div>MERIDIAN, ID · #1806</div>
                <h4>S Meridian</h4>
                <span>3 gold items recorded in stock</span>
                <time datetime="2026-11-27T19:00:00Z">Nov 27, 2026 · 12:00 PM</time>
              </a>
            </div>
        """.trimIndent()

        val whOutcome = CostcoGoldParser.parseWarehouseListWithHealth(redesignedWarehousesHtml)
        assertEquals(ParserMode.AUTO_ADAPTED, whOutcome.mode)
        assertEquals(1, whOutcome.data.warehouses.size)
        assertEquals("1806-meridian-id", whOutcome.data.warehouses[0].slug)
        assertEquals("S Meridian", whOutcome.data.warehouses[0].name)
        assertEquals(3, whOutcome.data.warehouses[0].goldCount)

        val redesignedOnlineHtml = """
            <div class="header-v2">Live Gold Spot price: $3,655.40</div>
            <div class="cards-v2">
              <a class="item-v2" href="/online-inventory/1943308">
                <strong>1 oz PAMP Lady Fortuna</strong>
                <small>1 oz · Item 1943308</small>
                <span>$3,749.99</span>
                <span>+2.6% over spot</span>
              </a>
            </div>
            <table><tbody>
              <tr>
                <td><a href="/online-inventory/1943085"><strong>1 oz Rand Refinery</strong></a></td>
                <td>$3,709.99</td>
                <td>+2.7%</td>
                <td><time>4h ago</time></td>
              </tr>
            </tbody></table>
        """.trimIndent()

        val onlineOutcome = CostcoGoldParser.parseOnlineInventoryWithHealth(redesignedOnlineHtml)
        assertEquals(ParserMode.AUTO_ADAPTED, onlineOutcome.mode)
        assertEquals("$3,655.40", onlineOutcome.data.goldSpotDisplay)
        assertEquals(1, onlineOutcome.data.inStockItems.size)
        assertEquals("1943308", onlineOutcome.data.inStockItems[0].itemId)
        assertEquals(1, onlineOutcome.data.outOfStockItems.size)
        assertEquals("1943085", onlineOutcome.data.outOfStockItems[0].itemId)
    }
}
