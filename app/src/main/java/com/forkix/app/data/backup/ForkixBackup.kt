package com.forkix.app.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Copia de seguridad de apps instaladas desde FORKIX y de los ajustes.
 */
object ForkixBackup {
    const val FORMAT_VERSION = 2

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    @Serializable
    data class InstalledApp(
        val appId: String,
        val packageName: String,
        val name: String = "",
        val version: String = "",
    )

    @Serializable
    data class Settings(
        val currency: String = "",
        val languageTag: String = "es",
        val themeStyle: String = "material",
        val colorMode: String = "system",
        val dynamicColor: Boolean = false,
        val reducedMotion: Boolean = false,
        val soundEffects: Boolean = true,
        val soundVolume: Float = 0.72f,
        val useShizuku: Boolean = false,
        val autoUpdatesEnabled: Boolean = false,
        val autoUpdateMorphe: Boolean = false,
        val autoUpdatesWifiOnly: Boolean = true,
        val autoUpdatesChargingOnly: Boolean = false,
        val catalogAlertsEnabled: Boolean = true,
        val includeUnofficial: Boolean = true,
        val abiPreference: String = "auto",
    )

    @Serializable
    data class Payload(
        val formatVersion: Int = FORMAT_VERSION,
        val exportedAt: Long = 0L,
        val installedApps: List<InstalledApp> = emptyList(),
        val bookmarks: List<String> = emptyList(),
        val wishlist: List<String> = emptyList(),
        val planAppIds: List<String> = emptyList(),
        val completedAppIds: List<String> = emptyList(),
        val settings: Settings = Settings(),
    )

    fun encode(payload: Payload): String = json.encodeToString(payload)

    fun decode(raw: String): Payload {
        val payload = json.decodeFromString<Payload>(raw)
        require(payload.formatVersion in 1..FORMAT_VERSION) {
            "Versión de copia no compatible"
        }
        return payload
    }

    fun isValid(raw: String): Boolean = runCatching { decode(raw) }.isSuccess
}
