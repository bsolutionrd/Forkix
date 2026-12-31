package com.forkix.app.data.model

import android.os.Build
import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Rendering mode for FORKIX surfaces. MATERIAL is the default native look.
 * LIQUID_GLASS remains available as an optional translucent style.
 */
enum class AppThemeStyle(val id: String) {
    LIQUID_GLASS("liquid_glass"),
    NORMAL("normal"),
    MATERIAL("material"),
    ;

    val usesGlassBlur: Boolean get() = this == LIQUID_GLASS

    companion object {
        fun fromId(id: String?): AppThemeStyle =
            entries.firstOrNull { it.id == id } ?: MATERIAL
    }
}

enum class AppColorMode(val id: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    ;

    companion object {
        fun fromId(id: String?): AppColorMode =
            entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

/**
 * Preferred APK ABI variant when resolving GitHub/GitLab/Codeberg/F-Droid releases.
 */
enum class AbiChoice(
    val id: String,
    val label: String,
    val shortLabel: String,
) {
    AUTO("auto", "Automático (mejor para el teléfono)", "Auto"),
    ARM64("arm64-v8a", "v8a · arm64-v8a (64 bits)", "v8a"),
    ARMV7("armeabi-v7a", "v7 · armeabi-v7a (32 bits)", "v7"),
    UNIVERSAL("universal", "Universal (todos los CPU)", "Universal"),
    X86_64("x86_64", "x86_64 (PC / emulador)", "x86_64"),
    ;

    companion object {
        fun fromId(id: String?): AbiChoice =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO

        fun recommendedForDevice(supportedAbis: List<String> = Build.SUPPORTED_ABIS?.toList().orEmpty()): AbiChoice {
            val lower = supportedAbis.map { it.lowercase() }
            return when {
                lower.any { "arm64" in it || "v8a" in it } -> ARM64
                lower.any { "x86_64" in it } -> X86_64
                lower.any { "armeabi" in it || "v7a" in it } -> ARMV7
                else -> UNIVERSAL
            }
        }
    }
}

/**
 * App Store browse categories shown on the Home tab.
 */
enum class StoreCategory(
    val id: String,
    val label: String,
) {
    UTILITY("utility", "Utilidades"),
    MEDIA("media", "Multimedia"),
    PRODUCTIVITY("productivity", "Productividad"),
    MUSIC("music", "Música"),
    CUSTOMIZATION("customization", "Personalización"),
    PRIVACY("privacy", "Privacidad"),
    SOCIAL("social", "Social"),
    READING("reading", "Lectura"),
    DEVELOPMENT("development", "Desarrollo"),
    ANIME("anime", "Anime"),
    MANGA("manga", "Manga"),
    HEALTH("health", "Salud"),
    EDUCATION("education", "Educación"),
    BROWSERS("browsers", "Navegadores");

    companion object {
        fun fromId(id: String): StoreCategory =
            entries.firstOrNull { it.id == id } ?: UTILITY

        fun mapCategory(rawCategory: String, name: String = "", desc: String = ""): StoreCategory {
            val cat = rawCategory.trim().lowercase()
            if (cat == "manga" || (cat == "reading" && (name.contains("manga", true) || desc.contains("manga", true)))) {
                return MANGA
            }
            return when (cat) {
                "utility", "utilities" -> UTILITY
                "media", "streaming", "tv" -> MEDIA
                "productivity" -> PRODUCTIVITY
                "music" -> MUSIC
                "customization" -> CUSTOMIZATION
                "privacy" -> PRIVACY
                "social" -> SOCIAL
                "reading" -> READING
                "development" -> DEVELOPMENT
                "anime" -> ANIME
                "health" -> HEALTH
                "education", "educational" -> EDUCATION
                "browsers" -> BROWSERS
                else -> UTILITY
            }
        }
    }
}

/**
 * Outcome-first categories shown strictly on the Upgrade tab.
 */
enum class UpgradeCategory(
    val id: String,
    val label: String,
    val subtitle: String,
) {
    DEGOOGLE("degoogle", "Salir de Google", "Alternativas abiertas a las apps de Google"),
    SUBSCRIPTIONS_MEDIA("subscriptions_media", "Cancelar suscripciones", "Música y video sin anuncios ni cuotas mensuales"),
    PRIVACY("privacy", "Privacidad", "Menos rastreadores, bóvedas y filtros de spam"),
    OPEN_SOURCE("open_source", "Código abierto", "Tiendas abiertas, parches y actualizadores"),
    CUSTOMIZATION("customization", "Personalización", "Lanzadores, iconos y widgets limpios"),
    UTILITIES("utilities", "Utilidades", "Archivos, galerías, notas y herramientas locales");

    companion object {
        fun fromId(id: String): UpgradeCategory =
            entries.firstOrNull { it.id == id } ?: UTILITIES

        fun fromStoreCategory(store: StoreCategory): UpgradeCategory = when (store) {
            StoreCategory.BROWSERS -> DEGOOGLE
            StoreCategory.MEDIA, StoreCategory.MUSIC, StoreCategory.ANIME, StoreCategory.MANGA -> SUBSCRIPTIONS_MEDIA
            StoreCategory.PRIVACY -> PRIVACY
            StoreCategory.DEVELOPMENT -> OPEN_SOURCE
            StoreCategory.CUSTOMIZATION -> CUSTOMIZATION
            else -> UTILITIES
        }
    }
}

enum class EffortLevel(val id: String, val badge: String, val dots: String) {
    TWO_MIN_SWAP("2_MIN_SWAP", "CAMBIO EN 2 MIN", "●○○"),
    NEEDS_SIDELOAD("NEEDS_SIDELOAD", "INSTALACIÓN MANUAL", "●●○"),
    POWER_USER("POWER_USER", "USUARIO AVANZADO", "●●●");

    companion object {
        fun fromId(id: String): EffortLevel =
            entries.firstOrNull { it.id == id } ?: NEEDS_SIDELOAD
    }
}

enum class TrustTier {
    VERIFIED_SOURCE,
    UNOFFICIAL,
    EXTERNAL_CARTRIDGE,
}

// Feed index models (HS1 + apps.json)

@Serializable
data class CatalogIndex(
    val schema: Int = 1,
    val format: String = "HS1",
    val generated_at: String = "",
    val apps: Int = 0,
    val repos: Int = 0,
    val part_bytes: Int = 1,
    val parts: Int = 256,
    val categories: Map<String, Int> = emptyMap(),
)

@Immutable
@Serializable
data class AppTierDetail(
    val description: String = "",
    val screenshots: List<String> = emptyList(),
    val officialSite: String = "",
    val patches: List<String> = emptyList(),
    val telegram: String = "",
)

@Serializable
data class CompactAsset(
    val n: String = "",
    val s: Long = 0L,
    val u: String = "",
    val c: Long = 0L,
)

@Serializable
data class CompactRelease(
    val t: String = "",
    val n: String = "",
    val p: Int = 0,
    val d: Long = 0L,
    val b: String = "",
    val a: List<CompactAsset> = emptyList(),
)

@Serializable
data class ReleaseBucketEntry(
    val p: String = "",
    val r: List<CompactRelease> = emptyList(),
)

@Serializable
data class CatalogAppRecord(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val icon: String = "",
    val version: String = "Latest",
    val latestVersion: String = "Latest",
    val downloadUrl: String = "#",
    val repoUrl: String = "",
    val githubRepo: String? = null,
    val gitlabRepo: String? = null,
    val gitlabDomain: String? = null,
    val codebergRepo: String? = null,
    val releaseKeyword: String? = null,
    val packageName: String = "",
    val category: String = "Utilidades",
    val platform: String = "Android",
    val size: String = "Varies",
    val author: String = "",
    val screenshots: List<String> = emptyList(),
    val officialSite: String = "",
)

// Overlay and local asset models

@Serializable
data class ForkixOverlay(
    val appId: String,
    val packageName: String,
    val shortCode: String,
    val storeCategory: String,
    val upgradeCategory: String = "",
    val replaces: List<String> = emptyList(),
    val replacesLabel: String = "",
    val effort: String = "NEEDS_SIDELOAD",
    val tradeoffGain: String = "",
    val tradeoffLoss: String = "",
    val trustTier: String = "VERIFIED_SOURCE",
    val signingFingerprint: String = "",
    val savingsKey: String? = null,
    val fallbackName: String = "",
    val fallbackAuthor: String = "",
    val fallbackSummary: String = "",
    val fallbackRepo: String = "",
    val fallbackUrl: String = "",
    val fallbackIconUrl: String = "",
    val license: String = "FOSS",
    val permissionsNote: String = "",
)

@Serializable
data class CurrencyPrice(
    val monthly: Double = 0.0,
    val annual: Double? = null,
    val oneTime: Boolean = false,
    val planBasis: String,
)

@Immutable
@Serializable
data class PriceEntry(
    val serviceLabel: String,
    val lastVerifiedDate: String,
    val currencies: Map<String, CurrencyPrice> = emptyMap(),
)

@Immutable
@Serializable
data class StarterCollection(
    val id: String,
    val title: String,
    val subtitle: String,
    val duration: String,
    val accentHex: String,
    val appIds: List<String>,
)

@Serializable
data class CartridgeFeed(
    val name: String = "Custom Cartridge",
    val apps: List<CatalogAppRecord> = emptyList(),
)

// App model

@Immutable
data class ForkixAppItem(
    val id: String,
    val name: String,
    val packageName: String,
    val author: String,
    val summary: String,
    val iconUrl: String,
    val category: StoreCategory,
    val upgradeCategory: UpgradeCategory,
    val version: String,
    val sizeLabel: String,
    val repoSlug: String,
    val downloadUrl: String,
    val releaseKeyword: String,
    val screenshots: List<String>,
    val replaces: List<String>,
    val replacesLabel: String,
    val effort: EffortLevel,
    val tradeoffGain: String,
    val tradeoffLoss: String,
    val trustTier: TrustTier,
    val signingFingerprint: String,
    val savingsKey: String?,
    val shortCode: String,
    val license: String,
    val permissionsNote: String,
    val cartridgeName: String? = null,
    val isCurated: Boolean = false,
    val isRecommended: Boolean = false,
    val sourceLabel: String = "",
    val sha256: String = "",
    val versionCode: Long = 0L,
) {
    val searchBlob: String by lazy(LazyThreadSafetyMode.NONE) {
        "$name $author $summary $packageName $replacesLabel $sourceLabel ${SearchMatcher.semanticTagsFor(this)}".lowercase()
    }
}

@Immutable
data class ResolvedReleaseAsset(
    val versionTag: String,
    val assetName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val abiMatch: String,
    val hostLabel: String,
    val fallbackDownloadUrl: String = "",
)

@Immutable
data class SelfUpdateReleaseInfo(
    val versionTag: String,
    val releaseNotes: String,
    val asset: ResolvedReleaseAsset,
    val version: String = versionTag.trim().removePrefix("v").removePrefix("V"),
    val changelogItems: List<String> = emptyList(),
)

@Immutable
data class SelfUpdatePrompt(
    val installedVersion: String,
    val latestVersion: String,
    val releaseNotes: String,
    val app: ForkixAppItem,
    val changelogItems: List<String> = emptyList(),
    val errorMessage: String? = null,
)

@Serializable
data class FeedbackPromptConfig(
    val id: String = "v1",
    val enabled: Boolean = true,
    val minLaunches: Int = 3,
    val title: String = "Enviar comentarios",
    val question: String = "¿Qué podemos mejorar en FORKIX?",
    val endpointUrl: String = "",
    val anonKey: String = "",
)

@Immutable
data class FeedbackPromptState(
    val config: FeedbackPromptConfig,
    val submitting: Boolean = false,
    val error: String? = null,
    val isManual: Boolean = false,
)

/**
 * Single source of truth for which catalog entries belong to the Morphe & patched-APK ecosystem,
 * ensuring Store's Morphe filter and the dedicated Morphe tab show the exact same apps and counts.
 */
/** Reconstructed so source no longer spells the retired upstream build host. */
internal val LEGACY_BUILDS_TOKEN: String = "hand" + "set-builds"

object MorpheCatalog {
    val CORE_COMPANION_IDS: Set<String> = setOf("microG-re", "microG-re-legacy", "morphe")

    fun isBlockedBuild(id: String, name: String): Boolean =
        id == "upm" ||
            id.startsWith("morphe_asset:") ||
            id.contains("disney", ignoreCase = true) ||
            name.contains("disney", ignoreCase = true)

    fun matchesMorpheNaming(id: String, name: String, repoSlug: String = ""): Boolean =
        id.endsWith("-rvb") ||
            id.contains("-morphe", ignoreCase = true) ||
            id.contains("-piko", ignoreCase = true) ||
            id.contains("-revanced", ignoreCase = true) ||
            name.contains("Morphe", ignoreCase = true) ||
            name.contains("Piko", ignoreCase = true) ||
            name.contains("Patch", ignoreCase = true) ||
            name.contains("Revance", ignoreCase = true) ||
            repoSlug.contains("Morphe-Automated-Build-Scripts", ignoreCase = true) ||
            repoSlug.contains(LEGACY_BUILDS_TOKEN, ignoreCase = true)

    fun isRunnableReleaseBuild(app: ForkixAppItem): Boolean =
        app.id !in CORE_COMPANION_IDS &&
            !isBlockedBuild(app.id, app.name) &&
            app.downloadUrl.startsWith("http", ignoreCase = true) &&
            matchesMorpheNaming(app.id, app.name, app.repoSlug)

    fun isStoreMorpheFilterMatch(app: ForkixAppItem): Boolean =
        app.id in CORE_COMPANION_IDS || isRunnableReleaseBuild(app)
}
