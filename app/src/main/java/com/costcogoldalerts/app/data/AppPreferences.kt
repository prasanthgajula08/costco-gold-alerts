package com.costcogoldalerts.app.data

import android.content.Context
import com.costcogoldalerts.app.model.AlertHistoryItem
import com.costcogoldalerts.app.model.AppSettings
import com.costcogoldalerts.app.model.ParserConfig
import com.costcogoldalerts.app.model.ParserHealthSnapshot
import com.costcogoldalerts.app.model.ParserMode
import com.costcogoldalerts.app.model.WatchedOnlineProduct
import com.costcogoldalerts.app.model.WatchedWarehouse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _watchedWarehouses = MutableStateFlow(loadWatchedWarehouses())
    val watchedWarehouses: StateFlow<List<WatchedWarehouse>> = _watchedWarehouses.asStateFlow()

    private val _watchedProducts = MutableStateFlow(loadWatchedProducts())
    val watchedProducts: StateFlow<List<WatchedOnlineProduct>> = _watchedProducts.asStateFlow()

    private val _alertHistory = MutableStateFlow(loadAlertHistory())
    val alertHistory: StateFlow<List<AlertHistoryItem>> = _alertHistory.asStateFlow()

    private val _parserConfig = MutableStateFlow(loadParserConfig())
    val parserConfig: StateFlow<ParserConfig> = _parserConfig.asStateFlow()

    private val _parserHealth = MutableStateFlow(loadParserHealth())
    val parserHealth: StateFlow<ParserHealthSnapshot> = _parserHealth.asStateFlow()

    fun saveParserConfig(config: ParserConfig, syncTimeMs: Long = System.currentTimeMillis()) {
        _parserConfig.value = config
        prefs.edit().putString(KEY_PARSER_CONFIG, json.encodeToString(config)).apply()
        updateParserHealth {
            it.copy(
                configVersion = config.schemaVersion,
                configUpdatedAt = config.updatedAt,
                lastOtaSyncMs = syncTimeMs
            )
        }
    }

    fun recordParseOutcome(surface: String, mode: ParserMode, detail: String) {
        val cfg = _parserConfig.value
        updateParserHealth {
            it.copy(
                mode = mode,
                lastSurface = surface,
                detail = detail,
                updatedAtMs = System.currentTimeMillis(),
                configVersion = cfg.schemaVersion,
                configUpdatedAt = cfg.updatedAt
            )
        }
    }

    private fun updateParserHealth(transform: (ParserHealthSnapshot) -> ParserHealthSnapshot) {
        val updated = transform(_parserHealth.value)
        _parserHealth.value = updated
        prefs.edit().putString(KEY_PARSER_HEALTH, json.encodeToString(updated)).apply()
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        prefs.edit().putString(KEY_SETTINGS, json.encodeToString(updated)).apply()
    }

    fun toggleWatchWarehouse(warehouse: WatchedWarehouse): Boolean {
        val current = _watchedWarehouses.value
        val exists = current.any { it.slug == warehouse.slug }
        val updated = if (exists) {
            current.filterNot { it.slug == warehouse.slug }
        } else {
            listOf(warehouse.copy(addedAtMs = System.currentTimeMillis())) + current
        }
        _watchedWarehouses.value = updated
        prefs.edit().putString(KEY_WATCHED_WAREHOUSES, json.encodeToString(updated)).apply()
        return !exists
    }

    fun updateWatchedWarehouseState(slug: String, goldCount: Int, scannedDisplay: String) {
        val updated = _watchedWarehouses.value.map { w ->
            if (w.slug == slug) {
                w.copy(lastKnownGoldCount = goldCount, lastKnownScannedDisplay = scannedDisplay)
            } else {
                w
            }
        }
        _watchedWarehouses.value = updated
        prefs.edit().putString(KEY_WATCHED_WAREHOUSES, json.encodeToString(updated)).apply()
    }

    fun toggleWatchProduct(product: WatchedOnlineProduct): Boolean {
        val current = _watchedProducts.value
        val exists = current.any { it.itemId == product.itemId }
        val updated = if (exists) {
            current.filterNot { it.itemId == product.itemId }
        } else {
            listOf(product.copy(addedAtMs = System.currentTimeMillis())) + current
        }
        _watchedProducts.value = updated
        prefs.edit().putString(KEY_WATCHED_PRODUCTS, json.encodeToString(updated)).apply()
        return !exists
    }

    fun updateWatchedProductState(itemId: String, inStock: Boolean, price: String, premium: String) {
        val updated = _watchedProducts.value.map { p ->
            if (p.itemId == itemId) {
                p.copy(
                    lastKnownInStock = inStock,
                    lastKnownPrice = price.ifBlank { p.lastKnownPrice },
                    lastKnownPremium = premium.ifBlank { p.lastKnownPremium }
                )
            } else {
                p
            }
        }
        _watchedProducts.value = updated
        prefs.edit().putString(KEY_WATCHED_PRODUCTS, json.encodeToString(updated)).apply()
    }

    fun recordAlert(item: AlertHistoryItem) {
        val updated = (listOf(item) + _alertHistory.value).take(50)
        _alertHistory.value = updated
        prefs.edit().putString(KEY_ALERT_HISTORY, json.encodeToString(updated)).apply()
    }

    fun clearAlertHistory() {
        _alertHistory.value = emptyList()
        prefs.edit().remove(KEY_ALERT_HISTORY).apply()
    }

    fun getLastLowPremiumNotifiedIds(): Set<String> {
        return prefs.getStringSet(KEY_LOW_PREMIUM_NOTIFIED, emptySet()).orEmpty()
    }

    fun setLastLowPremiumNotifiedIds(ids: Set<String>) {
        prefs.edit().putStringSet(KEY_LOW_PREMIUM_NOTIFIED, ids).apply()
    }

    private fun loadSettings(): AppSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return AppSettings()
        return runCatching { json.decodeFromString<AppSettings>(raw) }.getOrDefault(AppSettings())
    }

    private fun loadWatchedWarehouses(): List<WatchedWarehouse> {
        val raw = prefs.getString(KEY_WATCHED_WAREHOUSES, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<WatchedWarehouse>>(raw) }.getOrDefault(emptyList())
    }

    private fun loadWatchedProducts(): List<WatchedOnlineProduct> {
        val raw = prefs.getString(KEY_WATCHED_PRODUCTS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<WatchedOnlineProduct>>(raw) }.getOrDefault(emptyList())
    }

    private fun loadAlertHistory(): List<AlertHistoryItem> {
        val raw = prefs.getString(KEY_ALERT_HISTORY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<AlertHistoryItem>>(raw) }.getOrDefault(emptyList())
    }

    private fun loadParserConfig(): ParserConfig {
        val raw = prefs.getString(KEY_PARSER_CONFIG, null) ?: return ParserConfig()
        return runCatching { json.decodeFromString<ParserConfig>(raw) }.getOrDefault(ParserConfig())
    }

    private fun loadParserHealth(): ParserHealthSnapshot {
        val raw = prefs.getString(KEY_PARSER_HEALTH, null) ?: return ParserHealthSnapshot()
        return runCatching { json.decodeFromString<ParserHealthSnapshot>(raw) }.getOrDefault(ParserHealthSnapshot())
    }

    companion object {
        private const val PREFS_NAME = "costco_gold_alerts_prefs"
        private const val KEY_SETTINGS = "settings_json"
        private const val KEY_WATCHED_WAREHOUSES = "watched_warehouses_json"
        private const val KEY_WATCHED_PRODUCTS = "watched_products_json"
        private const val KEY_ALERT_HISTORY = "alert_history_json"
        private const val KEY_LOW_PREMIUM_NOTIFIED = "low_premium_notified_ids"
        private const val KEY_PARSER_CONFIG = "parser_config_json"
        private const val KEY_PARSER_HEALTH = "parser_health_json"
    }
}
