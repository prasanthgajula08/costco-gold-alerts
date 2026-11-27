package com.costcogoldalerts.app.data

import com.costcogoldalerts.app.model.OnlineInventoryPage
import com.costcogoldalerts.app.model.OnlineProductDetail
import com.costcogoldalerts.app.model.ParserConfig
import com.costcogoldalerts.app.model.ParserMode
import com.costcogoldalerts.app.model.WarehouseDetail
import com.costcogoldalerts.app.model.WarehouseSearchPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class CostcoGoldRepository(
    private val preferences: AppPreferences? = null,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }
    @Volatile
    private var lastAutoOtaAttemptMs: Long = 0L

    private fun currentConfig(): ParserConfig = preferences?.parserConfig?.value ?: ParserConfig()

    suspend fun syncRemoteParserConfig(repoSlug: String): Result<ParserConfig> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRepo = repoSlug.trim().removePrefix("https://github.com/").trim('/')
            require(cleanRepo.contains("/")) { "Invalid GitHub repo slug" }
            val url = "https://raw.githubusercontent.com/$cleanRepo/main/config/parser-config.json"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "CostcoGoldAlertsAndroid")
                .header("Cache-Control", "no-cache")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("OTA config HTTP ${response.code}")
                }
                val raw = response.body?.string().orEmpty()
                val parsed = json.decodeFromString<ParserConfig>(raw)
                preferences?.saveParserConfig(parsed)
                parsed
            }
        }
    }

    suspend fun fetchWarehouses(
        query: String = "",
        state: String = "",
        page: Int = 1
    ): Result<WarehouseSearchPage> = withContext(Dispatchers.IO) {
        runCatching {
            val cfg = currentConfig()
            val urlBuilder = "${cfg.baseUrl}${cfg.warehousesPath}".toHttpUrl().newBuilder()
            if (query.isNotBlank()) urlBuilder.addQueryParameter("q", query.trim())
            if (state.isNotBlank()) urlBuilder.addQueryParameter("state", state.trim().uppercase())
            if (page > 1) urlBuilder.addQueryParameter("page", page.toString())

            val html = fetchHtml(urlBuilder.build().toString())
            val outcome = parseWithSelfHeal("Warehouses", html, cfg) { c ->
                CostcoGoldParser.parseWarehouseListWithHealth(html, currentPage = page, config = c)
            }
            outcome.data
        }
    }

    suspend fun fetchWarehouseDetail(slug: String): Result<WarehouseDetail> = withContext(Dispatchers.IO) {
        runCatching {
            val cfg = currentConfig()
            val cleanSlug = slug.trim().trim('/')
            val url = "${cfg.baseUrl}${cfg.warehousesPath}/$cleanSlug"
            val html = fetchHtml(url)
            val outcome = parseWithSelfHeal("Warehouse detail", html, cfg) { c ->
                CostcoGoldParser.parseWarehouseDetailWithHealth(html, cleanSlug, config = c)
            }
            outcome.data
        }
    }

    suspend fun fetchOnlineInventory(
        availableSort: String = "premium",
        soldQuery: String = "",
        soldSort: String = "recent",
        page: Int = 1
    ): Result<OnlineInventoryPage> = withContext(Dispatchers.IO) {
        runCatching {
            val cfg = currentConfig()
            val urlBuilder = "${cfg.baseUrl}${cfg.onlinePath}".toHttpUrl().newBuilder()
            if (availableSort.isNotBlank() && availableSort != "premium") {
                urlBuilder.addQueryParameter("availableSort", availableSort)
            }
            if (soldQuery.isNotBlank()) {
                urlBuilder.addQueryParameter("q", soldQuery.trim())
            }
            if (soldSort.isNotBlank() && soldSort != "recent") {
                urlBuilder.addQueryParameter("soldSort", soldSort)
            }
            if (page > 1) {
                urlBuilder.addQueryParameter("page", page.toString())
            }

            val html = fetchHtml(urlBuilder.build().toString())
            val outcome = parseWithSelfHeal("Online inventory", html, cfg) { c ->
                CostcoGoldParser.parseOnlineInventoryWithHealth(html, currentPage = page, config = c)
            }
            outcome.data
        }
    }

    suspend fun fetchOnlineProductDetail(itemId: String): Result<OnlineProductDetail> = withContext(Dispatchers.IO) {
        runCatching {
            val cfg = currentConfig()
            val cleanId = itemId.filter(Char::isDigit)
            require(cleanId.isNotBlank()) { "Invalid item ID" }
            val url = "${cfg.baseUrl}${cfg.onlinePath}/$cleanId"
            val html = fetchHtml(url)
            val outcome = parseWithSelfHeal("Product detail", html, cfg) { c ->
                CostcoGoldParser.parseOnlineProductDetailWithHealth(html, cleanId, config = c)
            }
            outcome.data
        }
    }

    /**
     * Parses with the active config. If primary selectors missed (AUTO_ADAPTED or DEGRADED),
     * automatically tries to pull fresh OTA selector rules from GitHub (rate-limited to once per 10 min)
     * and re-parses the already-fetched HTML with the updated selectors!
     */
    private suspend fun <T> parseWithSelfHeal(
        surface: String,
        html: String,
        initialConfig: ParserConfig,
        parseFn: (ParserConfig) -> ParseOutcome<T>
    ): ParseOutcome<T> {
        var outcome = parseFn(initialConfig)
        if (outcome.mode != ParserMode.PRIMARY_OK && preferences != null) {
            val now = System.currentTimeMillis()
            if (now - lastAutoOtaAttemptMs > 10 * 60_000L) {
                lastAutoOtaAttemptMs = now
                val repo = preferences.settings.value.updateRepoSlug
                val refreshed = syncRemoteParserConfig(repo).getOrNull()
                if (refreshed != null && refreshed != initialConfig) {
                    outcome = parseFn(refreshed)
                }
            }
        }
        preferences?.recordParseOutcome(surface, outcome.mode, outcome.diagnostic)
        return outcome
    }

    private fun fetchHtml(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"
            )
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} loading inventory")
            }
            return response.body?.string().orEmpty()
        }
    }
}
