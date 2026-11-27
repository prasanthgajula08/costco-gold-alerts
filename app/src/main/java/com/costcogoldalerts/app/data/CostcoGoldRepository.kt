package com.costcogoldalerts.app.data

import com.costcogoldalerts.app.model.OnlineInventoryPage
import com.costcogoldalerts.app.model.OnlineProductDetail
import com.costcogoldalerts.app.model.WarehouseDetail
import com.costcogoldalerts.app.model.WarehouseSearchPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class CostcoGoldRepository(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    suspend fun fetchWarehouses(
        query: String = "",
        state: String = "",
        page: Int = 1
    ): Result<WarehouseSearchPage> = withContext(Dispatchers.IO) {
        runCatching {
            val urlBuilder = "${CostcoGoldParser.BASE_URL}/warehouse-inventory".toHttpUrl().newBuilder()
            if (query.isNotBlank()) urlBuilder.addQueryParameter("q", query.trim())
            if (state.isNotBlank()) urlBuilder.addQueryParameter("state", state.trim().uppercase())
            if (page > 1) urlBuilder.addQueryParameter("page", page.toString())

            val html = fetchHtml(urlBuilder.build().toString())
            CostcoGoldParser.parseWarehouseList(html, currentPage = page)
        }
    }

    suspend fun fetchWarehouseDetail(slug: String): Result<WarehouseDetail> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanSlug = slug.trim().trim('/')
            val url = "${CostcoGoldParser.BASE_URL}/warehouse-inventory/$cleanSlug"
            val html = fetchHtml(url)
            CostcoGoldParser.parseWarehouseDetail(html, cleanSlug)
        }
    }

    suspend fun fetchOnlineInventory(
        availableSort: String = "premium",
        soldQuery: String = "",
        soldSort: String = "recent",
        page: Int = 1
    ): Result<OnlineInventoryPage> = withContext(Dispatchers.IO) {
        runCatching {
            val urlBuilder = "${CostcoGoldParser.BASE_URL}/online-inventory".toHttpUrl().newBuilder()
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
            CostcoGoldParser.parseOnlineInventory(html, currentPage = page)
        }
    }

    suspend fun fetchOnlineProductDetail(itemId: String): Result<OnlineProductDetail> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanId = itemId.filter(Char::isDigit)
            require(cleanId.isNotBlank()) { "Invalid item ID" }
            val url = "${CostcoGoldParser.BASE_URL}/online-inventory/$cleanId"
            val html = fetchHtml(url)
            CostcoGoldParser.parseOnlineProductDetail(html, cleanId)
        }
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
