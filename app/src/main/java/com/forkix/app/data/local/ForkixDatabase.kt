package com.forkix.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.forkix.app.data.model.CurrencyCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Locale

private val Context.dataStore by preferencesDataStore(name = "forkix_prefs")

object PrefKeys {
    val CURRENCY = stringPreferencesKey("currency")
    val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
    val SOUND_EFFECTS = booleanPreferencesKey("sound_effects")
    val SOUND_VOLUME = floatPreferencesKey("sound_volume")
    val SOUND_RESPECT_SILENT = booleanPreferencesKey("sound_respect_silent")
    val SOUND_SCROLL_TICKS = booleanPreferencesKey("sound_scroll_ticks")
    val USE_SHIZUKU = booleanPreferencesKey("use_shizuku")
    val UNOFFICIAL_ACK = booleanPreferencesKey("unofficial_ack")
    val INCLUDE_UNOFFICIAL_IN_TOTAL = booleanPreferencesKey("include_unofficial_total")
    val VIRUSTOTAL_API_KEY = stringPreferencesKey("virustotal_api_key")
    val MORPHE_REPO_SLUG = stringPreferencesKey("morphe_repo_slug")
    val LAUNCH_COUNT = intPreferencesKey("launch_count")
    val FEEDBACK_HANDLED_ID = stringPreferencesKey("feedback_handled_id")
    val APP_LANGUAGE = stringPreferencesKey("app_language")
    val ONBOARDED_SETUP = booleanPreferencesKey("onboarded_setup")
    val TUTORIAL_SEEN = booleanPreferencesKey("tutorial_seen")
    val SATISFIED_UPDATES_JSON = stringPreferencesKey("satisfied_updates_json")
    val THEME_STYLE = stringPreferencesKey("theme_style")
    val ABI_PREFERENCE = stringPreferencesKey("abi_preference")
    val COLOR_MODE = stringPreferencesKey("color_mode")
    val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
    val AUTO_UPDATES_ENABLED = booleanPreferencesKey("auto_updates_enabled")
    val AUTO_UPDATE_MORPHE = booleanPreferencesKey("auto_update_morphe")
    val AUTO_UPDATES_WIFI_ONLY = booleanPreferencesKey("auto_updates_wifi_only")
    val LAST_NOTIFIED_SELF_UPDATE_VERSION = stringPreferencesKey("last_notified_self_update_version")
    val CATALOG_ALERTS_ENABLED = booleanPreferencesKey("catalog_alerts_enabled")
    val CATALOG_ALERTS_SEEDED = booleanPreferencesKey("catalog_alerts_seeded")
    val KNOWN_CATALOG_IDS = stringPreferencesKey("known_catalog_ids")
    val KNOWN_FEATURED_IDS = stringPreferencesKey("known_featured_ids")
    val NOTIFIED_UPDATE_KEYS = stringPreferencesKey("notified_update_keys")
    val AUTO_UPDATES_CHARGING_ONLY = booleanPreferencesKey("auto_updates_charging_only")
    val LAST_SEEN_WHATS_NEW_VERSION = stringPreferencesKey("last_seen_whats_new_version")
    val UPDATE_RULES_JSON = stringPreferencesKey("update_rules_json")
    val DEVICE_REVIEW_ID = stringPreferencesKey("device_review_id")
    val AUTO_CLEAN_APK_CACHE = booleanPreferencesKey("auto_clean_apk_cache")
    val LAST_CATALOG_SYNC_OK = booleanPreferencesKey("last_catalog_sync_ok")
    val MAX_CONCURRENT_DOWNLOADS = intPreferencesKey("max_concurrent_downloads")
}

class UserPreferences(private val context: Context) {
    private val defaultCurrency: String
        get() = CurrencyCatalog.defaultForLocale()

    val currencyFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.CURRENCY] ?: defaultCurrency
    }

    val unofficialAckFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.UNOFFICIAL_ACK] ?: false
    }

    val includeUnofficialFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.INCLUDE_UNOFFICIAL_IN_TOTAL] ?: true
    }

    val reducedMotionFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.REDUCED_MOTION] ?: false
    }

    val soundEffectsFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.SOUND_EFFECTS] ?: true
    }

    val soundVolumeFlow: Flow<Float> = context.dataStore.data.map { prefs ->
        (prefs[PrefKeys.SOUND_VOLUME] ?: 0.72f).coerceIn(0f, 1f)
    }

    val soundRespectSilentFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.SOUND_RESPECT_SILENT] ?: true
    }

    val soundScrollTicksFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.SOUND_SCROLL_TICKS] ?: true
    }

    val useShizukuFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.USE_SHIZUKU] ?: false
    }

    val virusTotalApiKeyFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.VIRUSTOTAL_API_KEY] ?: ""
    }

    val morpheRepoSlugFlow: Flow<String> = context.dataStore.data.map { prefs ->
        val raw = prefs[PrefKeys.MORPHE_REPO_SLUG]?.trim().orEmpty()
        if (raw.isBlank() || raw.equals("sunrakudev7/" + "hand" + "set-builds", ignoreCase = true)) {
            "X-Abhishek-X/Morphe-Automated-Build-Scripts"
        } else {
            raw
        }
    }

    val languageFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.APP_LANGUAGE] ?: "es"
    }

    val onboardedSetupFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.ONBOARDED_SETUP] ?: false
    }

    val themeStyleFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.THEME_STYLE] ?: "material"
    }

    val colorModeFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.COLOR_MODE] ?: "system"
    }

    val dynamicColorFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.DYNAMIC_COLOR] ?: false
    }

    val abiPreferenceFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.ABI_PREFERENCE] ?: "auto"
    }

    val maxConcurrentDownloadsFlow: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[PrefKeys.MAX_CONCURRENT_DOWNLOADS] ?: 2).coerceIn(1, 4)
    }

    val autoUpdatesEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.AUTO_UPDATES_ENABLED] ?: false
    }

    val autoUpdateMorpheFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.AUTO_UPDATE_MORPHE] ?: false
    }

    val autoUpdatesWifiOnlyFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.AUTO_UPDATES_WIFI_ONLY] ?: true
    }

    val autoUpdatesChargingOnlyFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.AUTO_UPDATES_CHARGING_ONLY] ?: false
    }

    val autoCleanApkCacheFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.AUTO_CLEAN_APK_CACHE] ?: true
    }

    val lastCatalogSyncOkFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.LAST_CATALOG_SYNC_OK] ?: true
    }

    val catalogAlertsEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.CATALOG_ALERTS_ENABLED] ?: true
    }

    suspend fun setCurrency(currency: String) {
        val code = CurrencyCatalog.find(currency).code
        context.dataStore.edit { it[PrefKeys.CURRENCY] = code }
    }

    suspend fun setLanguageAndCurrencyOnboarded(
        languageTag: String,
        currencyCode: String,
        themeStyleId: String? = null,
    ) {
        val code = CurrencyCatalog.find(currencyCode).code
        context.dataStore.edit {
            it[PrefKeys.APP_LANGUAGE] = languageTag.trim()
            it[PrefKeys.CURRENCY] = code
            if (!themeStyleId.isNullOrBlank()) {
                it[PrefKeys.THEME_STYLE] = themeStyleId
            }
            it[PrefKeys.ONBOARDED_SETUP] = true
        }
    }

    suspend fun setThemeStyle(themeStyleId: String) {
        context.dataStore.edit { it[PrefKeys.THEME_STYLE] = themeStyleId }
    }

    suspend fun setColorMode(colorModeId: String) {
        context.dataStore.edit { it[PrefKeys.COLOR_MODE] = colorModeId }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[PrefKeys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAbiPreference(abiId: String) {
        context.dataStore.edit { it[PrefKeys.ABI_PREFERENCE] = abiId }
    }

    suspend fun setMaxConcurrentDownloads(count: Int) {
        context.dataStore.edit { it[PrefKeys.MAX_CONCURRENT_DOWNLOADS] = count.coerceIn(1, 4) }
    }

    suspend fun setAutoUpdatesEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PrefKeys.AUTO_UPDATES_ENABLED] = enabled }
    }

    suspend fun setAutoUpdateMorphe(enabled: Boolean) {
        context.dataStore.edit { it[PrefKeys.AUTO_UPDATE_MORPHE] = enabled }
    }

    suspend fun setAutoUpdatesWifiOnly(enabled: Boolean) {
        context.dataStore.edit { it[PrefKeys.AUTO_UPDATES_WIFI_ONLY] = enabled }
    }

    suspend fun setAutoUpdatesChargingOnly(enabled: Boolean) {
        context.dataStore.edit { it[PrefKeys.AUTO_UPDATES_CHARGING_ONLY] = enabled }
    }

    suspend fun setAutoCleanApkCache(enabled: Boolean) {
        context.dataStore.edit { it[PrefKeys.AUTO_CLEAN_APK_CACHE] = enabled }
    }

    suspend fun setLastCatalogSyncOk(ok: Boolean) {
        context.dataStore.edit { it[PrefKeys.LAST_CATALOG_SYNC_OK] = ok }
    }

    suspend fun getLastSeenWhatsNewVersion(): String =
        context.dataStore.data.map { it[PrefKeys.LAST_SEEN_WHATS_NEW_VERSION].orEmpty() }.first()

    suspend fun markWhatsNewSeen(version: String) {
        context.dataStore.edit { it[PrefKeys.LAST_SEEN_WHATS_NEW_VERSION] = version.trim() }
    }

    suspend fun getOrCreateDeviceReviewId(): String {
        val existing = context.dataStore.data.map { it[PrefKeys.DEVICE_REVIEW_ID].orEmpty() }.first()
        if (existing.isNotBlank()) return existing
        val created = java.util.UUID.randomUUID().toString()
        context.dataStore.edit { it[PrefKeys.DEVICE_REVIEW_ID] = created }
        return created
    }

    suspend fun getUpdateRules(): Map<String, com.forkix.app.engine.UpdateIgnorePolicy.Rule> {
        val raw = context.dataStore.data.map { it[PrefKeys.UPDATE_RULES_JSON].orEmpty() }.first()
        return decodeUpdateRules(raw)
    }

    val updateRulesFlow: Flow<Map<String, com.forkix.app.engine.UpdateIgnorePolicy.Rule>> =
        context.dataStore.data.map { decodeUpdateRules(it[PrefKeys.UPDATE_RULES_JSON].orEmpty()) }

    suspend fun setUpdateRule(rule: com.forkix.app.engine.UpdateIgnorePolicy.Rule) {
        context.dataStore.edit { prefs ->
            val current = decodeUpdateRules(prefs[PrefKeys.UPDATE_RULES_JSON].orEmpty()).toMutableMap()
            if (!rule.frozen && rule.skippedVersion.isBlank()) current.remove(rule.packageName)
            else current[rule.packageName] = rule
            prefs[PrefKeys.UPDATE_RULES_JSON] = encodeUpdateRules(current)
        }
    }

    private fun decodeUpdateRules(raw: String): Map<String, com.forkix.app.engine.UpdateIgnorePolicy.Rule> {
        if (raw.isBlank()) return emptyMap()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size < 3) return@mapNotNull null
            val pkg = parts[0]
            val frozen = parts[1] == "1"
            val skipped = parts[2]
            pkg to com.forkix.app.engine.UpdateIgnorePolicy.Rule(pkg, frozen, skipped)
        }.toMap()
    }

    private fun encodeUpdateRules(map: Map<String, com.forkix.app.engine.UpdateIgnorePolicy.Rule>): String =
        map.values.joinToString("\n") { "${it.packageName}|${if (it.frozen) 1 else 0}|${it.skippedVersion.replace('\n', ' ')}" }

    suspend fun setCatalogAlertsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PrefKeys.CATALOG_ALERTS_ENABLED] = enabled }
    }

    suspend fun getCatalogAlertMemory(): com.forkix.app.engine.CatalogAlertMemory {
        val prefs = context.dataStore.data.first()
        return com.forkix.app.engine.CatalogAlertMemory(
            seeded = prefs[PrefKeys.CATALOG_ALERTS_SEEDED] ?: false,
            knownCatalogIds = decodeIdSet(prefs[PrefKeys.KNOWN_CATALOG_IDS].orEmpty()),
            knownFeaturedIds = decodeIdSet(prefs[PrefKeys.KNOWN_FEATURED_IDS].orEmpty()),
            notifiedUpdateKeys = decodeIdSet(prefs[PrefKeys.NOTIFIED_UPDATE_KEYS].orEmpty()),
        )
    }

    suspend fun saveCatalogAlertMemory(memory: com.forkix.app.engine.CatalogAlertMemory) {
        context.dataStore.edit { prefs ->
            prefs[PrefKeys.CATALOG_ALERTS_SEEDED] = memory.seeded
            prefs[PrefKeys.KNOWN_CATALOG_IDS] = encodeIdSet(memory.knownCatalogIds)
            prefs[PrefKeys.KNOWN_FEATURED_IDS] = encodeIdSet(memory.knownFeaturedIds)
            prefs[PrefKeys.NOTIFIED_UPDATE_KEYS] = encodeIdSet(memory.notifiedUpdateKeys)
        }
    }

    suspend fun rememberCatalogSeen(catalogIds: Set<String>, featuredIds: Set<String>) {
        context.dataStore.edit { prefs ->
            val knownCatalog = decodeIdSet(prefs[PrefKeys.KNOWN_CATALOG_IDS].orEmpty()) + catalogIds
            val knownFeatured = decodeIdSet(prefs[PrefKeys.KNOWN_FEATURED_IDS].orEmpty()) + featuredIds
            prefs[PrefKeys.CATALOG_ALERTS_SEEDED] = true
            prefs[PrefKeys.KNOWN_CATALOG_IDS] = encodeIdSet(knownCatalog)
            prefs[PrefKeys.KNOWN_FEATURED_IDS] = encodeIdSet(knownFeatured)
        }
    }

    suspend fun setLanguage(languageTag: String) {
        context.dataStore.edit { it[PrefKeys.APP_LANGUAGE] = languageTag.trim() }
    }

    suspend fun ackUnofficial() {
        context.dataStore.edit { it[PrefKeys.UNOFFICIAL_ACK] = true }
    }

    suspend fun setIncludeUnofficial(include: Boolean) {
        context.dataStore.edit { it[PrefKeys.INCLUDE_UNOFFICIAL_IN_TOTAL] = include }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.dataStore.edit { it[PrefKeys.REDUCED_MOTION] = enabled }
    }

    suspend fun setSoundEffects(enabled: Boolean) {
        context.dataStore.edit { it[PrefKeys.SOUND_EFFECTS] = enabled }
    }

    suspend fun setSoundVolume(vol: Float) {
        context.dataStore.edit { it[PrefKeys.SOUND_VOLUME] = vol.coerceIn(0f, 1f) }
    }

    suspend fun setSoundRespectSilent(respect: Boolean) {
        context.dataStore.edit { it[PrefKeys.SOUND_RESPECT_SILENT] = respect }
    }

    suspend fun setSoundScrollTicks(enabled: Boolean) {
        context.dataStore.edit { it[PrefKeys.SOUND_SCROLL_TICKS] = enabled }
    }

    suspend fun setUseShizuku(enabled: Boolean) {
        context.dataStore.edit { it[PrefKeys.USE_SHIZUKU] = enabled }
    }

    suspend fun setVirusTotalApiKey(key: String) {
        context.dataStore.edit { it[PrefKeys.VIRUSTOTAL_API_KEY] = key.trim() }
    }

    suspend fun setMorpheRepoSlug(slug: String) {
        val clean = slug.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trim('/')
            .ifBlank { "X-Abhishek-X/Morphe-Automated-Build-Scripts" }
        context.dataStore.edit { it[PrefKeys.MORPHE_REPO_SLUG] = clean }
    }

    suspend fun incrementLaunchCount(): Int {
        var updated = 1
        context.dataStore.edit { prefs ->
            updated = (prefs[PrefKeys.LAUNCH_COUNT] ?: 0) + 1
            prefs[PrefKeys.LAUNCH_COUNT] = updated
        }
        return updated
    }

    suspend fun getFeedbackHandledId(): String =
        context.dataStore.data.map { it[PrefKeys.FEEDBACK_HANDLED_ID].orEmpty() }.first()

    suspend fun markFeedbackHandled(promptId: String) {
        context.dataStore.edit { it[PrefKeys.FEEDBACK_HANDLED_ID] = promptId }
    }

    suspend fun getLastNotifiedSelfUpdateVersion(): String =
        context.dataStore.data.map { it[PrefKeys.LAST_NOTIFIED_SELF_UPDATE_VERSION].orEmpty() }.first()

    suspend fun markSelfUpdateNotified(version: String) {
        val clean = version.trim()
        if (clean.isBlank()) return
        context.dataStore.edit { it[PrefKeys.LAST_NOTIFIED_SELF_UPDATE_VERSION] = clean }
    }

    val tutorialSeenFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[PrefKeys.TUTORIAL_SEEN] ?: false
    }

    suspend fun markTutorialSeen() {
        context.dataStore.edit { it[PrefKeys.TUTORIAL_SEEN] = true }
    }

    val satisfiedUpdatesFlow: Flow<Map<String, String>> = context.dataStore.data.map { prefs ->
        decodeSatisfiedMap(prefs[PrefKeys.SATISFIED_UPDATES_JSON].orEmpty())
    }

    suspend fun getSatisfiedUpdates(): Map<String, String> =
        decodeSatisfiedMap(context.dataStore.data.map { it[PrefKeys.SATISFIED_UPDATES_JSON].orEmpty() }.first())

    suspend fun markUpdateSatisfied(packageName: String, versionTag: String) {
        if (packageName.isBlank() || versionTag.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = decodeSatisfiedMap(prefs[PrefKeys.SATISFIED_UPDATES_JSON].orEmpty()).toMutableMap()
            current[packageName] = versionTag
            prefs[PrefKeys.SATISFIED_UPDATES_JSON] = encodeSatisfiedMap(current)
        }
    }

    private fun decodeSatisfiedMap(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return raw.lineSequence()
            .mapNotNull { line ->
                val idx = line.indexOf('=')
                if (idx <= 0) null else line.substring(0, idx) to line.substring(idx + 1)
            }
            .toMap()
    }

    private fun encodeSatisfiedMap(map: Map<String, String>): String =
        map.entries.joinToString("\n") { (k, v) -> "${k.replace('\n', ' ')}=${v.replace('\n', ' ')}" }

    private fun decodeIdSet(raw: String): Set<String> {
        if (raw.isBlank()) return emptySet()
        return raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    private fun encodeIdSet(ids: Set<String>): String =
        ids.asSequence().map { it.replace('\n', ' ').trim() }.filter { it.isNotEmpty() }.sorted().joinToString("\n")
}

@Entity(tableName = "cached_apps")
data class CachedAppEntity(
    @PrimaryKey val id: String,
    val name: String,
    val packageName: String,
    val author: String,
    val description: String,
    val iconUrl: String,
    val category: String,
    val version: String,
    val size: String,
    val repo: String,
    val downloadUrl: String,
    val releaseKeyword: String,
    val cartridgeName: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "plan_items")
data class PlanItemEntity(
    @PrimaryKey val appId: String,
    val completed: Boolean = false,
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val appId: String,
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "cartridges")
data class CartridgeEntity(
    @PrimaryKey val url: String,
    val title: String,
    val enabled: Boolean = true,
    val appCount: Int = 0,
    val lastSyncedAt: Long = 0L,
)

@Entity(tableName = "fdroid_repos")
data class FdroidRepoEntity(
    @PrimaryKey val url: String,
    val name: String,
    val fingerprint: String = "",
    val enabled: Boolean = true,
    val appCount: Int = 0,
    val lastSyncedAt: Long = 0L,
)

@Entity(tableName = "radar_repos")
data class RadarRepoEntity(
    @PrimaryKey val id: String,
    val name: String,
    val author: String,
    val repoUrl: String,
    val sourceKind: String = "GITHUB",
    val packageName: String = "",
    val latestVersion: String = "Latest",
    val sizeLabel: String = "",
    val downloadUrl: String = "",
    val iconUrl: String = "",
    val description: String = "",
    val includePreReleases: Boolean = false,
    val releaseDate: String = "",
    val notes: String = "",
    val addedAt: Long = System.currentTimeMillis(),
    val lastCheckedAt: Long = 0L,
)

@Dao
interface ForkixDao {
    @Query("SELECT * FROM cached_apps")
    fun observeCachedApps(): Flow<List<CachedAppEntity>>

    @Query("SELECT * FROM cached_apps")
    suspend fun getCachedApps(): List<CachedAppEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApps(items: List<CachedAppEntity>)

    @Query("DELETE FROM cached_apps WHERE cartridgeName IS NULL")
    suspend fun clearPrimaryCatalogApps()

    @Query(
        """
        DELETE FROM plan_items WHERE appId = 'netflix-mod' OR appId IN (
            SELECT id FROM cached_apps WHERE
                lower(repo) LIKE '%grininja%' OR
                lower(repo) LIKE '%community-builds%' OR
                lower(downloadUrl) LIKE '%grininja%' OR
                lower(downloadUrl) LIKE '%community-builds%'
        )
        """,
    )
    suspend fun removeLegacyPlanItems()

    @Query(
        """
        DELETE FROM cached_apps WHERE
            lower(repo) LIKE '%grininja%' OR
            lower(repo) LIKE '%community-builds%' OR
            lower(downloadUrl) LIKE '%grininja%' OR
            lower(downloadUrl) LIKE '%community-builds%'
        """,
    )
    suspend fun purgeLegacyUpstreamRows()

    @Transaction
    suspend fun replacePrimaryCatalog(items: List<CachedAppEntity>) {
        removeLegacyPlanItems()
        clearPrimaryCatalogApps()
        upsertApps(items)
        purgeLegacyUpstreamRows()
    }

    @Query("DELETE FROM cached_apps WHERE cartridgeName = :cartridge")
    suspend fun clearCartridgeApps(cartridge: String)

    @Query("SELECT * FROM plan_items ORDER BY addedAt ASC")
    fun observePlan(): Flow<List<PlanItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlanItem(item: PlanItemEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlanItems(items: List<PlanItemEntity>)

    @Query("UPDATE plan_items SET completed = :completed WHERE appId = :appId")
    suspend fun setPlanCompleted(appId: String, completed: Boolean)

    @Query("DELETE FROM plan_items WHERE appId = :appId")
    suspend fun removePlanItem(appId: String)

    @Query("DELETE FROM plan_items")
    suspend fun clearPlan()

    @Query("SELECT * FROM bookmarks ORDER BY addedAt DESC")
    fun observeBookmarks(): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addBookmark(item: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE appId = :appId")
    suspend fun removeBookmark(appId: String)

    @Query("SELECT * FROM cartridges")
    fun observeCartridges(): Flow<List<CartridgeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCartridge(cartridge: CartridgeEntity)

    @Query("DELETE FROM cartridges WHERE url = :url")
    suspend fun deleteCartridge(url: String)

    @Query("SELECT * FROM radar_repos ORDER BY addedAt DESC")
    fun observeRadarRepos(): Flow<List<RadarRepoEntity>>

    @Query("SELECT * FROM radar_repos ORDER BY addedAt DESC")
    suspend fun getRadarRepos(): List<RadarRepoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRadarRepo(repo: RadarRepoEntity)

    @Query("DELETE FROM radar_repos WHERE id = :id")
    suspend fun deleteRadarRepo(id: String)

    @Query("SELECT * FROM fdroid_repos ORDER BY name ASC")
    fun observeFdroidRepos(): Flow<List<FdroidRepoEntity>>

    @Query("SELECT * FROM fdroid_repos")
    suspend fun getFdroidRepos(): List<FdroidRepoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFdroidRepo(repo: FdroidRepoEntity)

    @Query("DELETE FROM fdroid_repos WHERE url = :url")
    suspend fun deleteFdroidRepo(url: String)

    @Query("SELECT * FROM bookmarks")
    suspend fun getBookmarks(): List<BookmarkEntity>

    @Query("SELECT * FROM plan_items")
    suspend fun getPlanItems(): List<PlanItemEntity>
}

@Database(
    entities = [
        CachedAppEntity::class,
        PlanItemEntity::class,
        BookmarkEntity::class,
        CartridgeEntity::class,
        RadarRepoEntity::class,
        FdroidRepoEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class ForkixDatabase : RoomDatabase() {
    abstract fun dao(): ForkixDao

    companion object {
        @Volatile private var instance: ForkixDatabase? = null

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `radar_repos` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `name` TEXT NOT NULL,
                        `author` TEXT NOT NULL,
                        `repoUrl` TEXT NOT NULL,
                        `sourceKind` TEXT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `latestVersion` TEXT NOT NULL,
                        `sizeLabel` TEXT NOT NULL,
                        `downloadUrl` TEXT NOT NULL,
                        `iconUrl` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `includePreReleases` INTEGER NOT NULL,
                        `releaseDate` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `addedAt` INTEGER NOT NULL,
                        `lastCheckedAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                val cursor = db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='orbit_repos'")
                val hasLegacy = cursor.use { it.moveToFirst() }
                if (hasLegacy) {
                    db.execSQL(
                        """
                        INSERT OR IGNORE INTO `radar_repos`
                        SELECT
                            CASE WHEN `id` LIKE 'orbit:%' THEN 'radar:' || substr(`id`, 7) ELSE `id` END,
                            `name`, `author`, `repoUrl`, `sourceKind`, `packageName`,
                            `latestVersion`, `sizeLabel`, `downloadUrl`, `iconUrl`, `description`,
                            `includePreReleases`, `releaseDate`, `notes`, `addedAt`, `lastCheckedAt`
                        FROM `orbit_repos`
                        """.trimIndent(),
                    )
                    db.execSQL("DROP TABLE IF EXISTS `orbit_repos`")
                }
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `fdroid_repos` (
                        `url` TEXT NOT NULL PRIMARY KEY,
                        `name` TEXT NOT NULL,
                        `fingerprint` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `appCount` INTEGER NOT NULL,
                        `lastSyncedAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        fun get(context: Context): ForkixDatabase =
            instance ?: synchronized(this) {
                instance ?: run {
                    migrateLegacyDatabaseFile(context.applicationContext)
                    Room.databaseBuilder(
                        context.applicationContext,
                        ForkixDatabase::class.java,
                        "forkix.db",
                    ).addMigrations(MIGRATION_3_4, MIGRATION_4_5)
                        .fallbackToDestructiveMigration(true)
                        .build()
                        .also { db ->
                            runCatching { rewriteLegacySelfStoreRows(db) }
                            instance = db
                        }
                }
            }

        private fun migrateLegacyDatabaseFile(context: Context) {
            val legacyName = "hand" + "set_store.db"
            val legacy = context.getDatabasePath(legacyName)
            val target = context.getDatabasePath("forkix.db")
            if (!legacy.exists() || target.exists()) return
            legacy.renameTo(target)
            for (suffix in listOf("-wal", "-shm", "-journal")) {
                val from = java.io.File(legacy.path + suffix)
                val to = java.io.File(target.path + suffix)
                if (from.exists() && !to.exists()) from.renameTo(to)
            }
        }

        private fun rewriteLegacySelfStoreRows(db: ForkixDatabase) {
            val legacyId = "hand" + "set-store"
            val sql = db.openHelper.writableDatabase
            sql.execSQL("UPDATE OR IGNORE cached_apps SET id = 'forkix', name = 'FORKIX' WHERE packageName = 'com.forkix.app' OR id = ?", arrayOf(legacyId))
            sql.execSQL("DELETE FROM cached_apps WHERE id = ?", arrayOf(legacyId))
            sql.execSQL("UPDATE cached_apps SET name = 'FORKIX' WHERE id = 'forkix' OR packageName = 'com.forkix.app'")
            sql.execSQL("UPDATE OR IGNORE plan_items SET appId = 'forkix' WHERE appId = ?", arrayOf(legacyId))
            sql.execSQL("DELETE FROM plan_items WHERE appId = ?", arrayOf(legacyId))
            sql.execSQL("UPDATE OR IGNORE bookmarks SET appId = 'forkix' WHERE appId = ?", arrayOf(legacyId))
            sql.execSQL("DELETE FROM bookmarks WHERE appId = ?", arrayOf(legacyId))
        }
    }
}
