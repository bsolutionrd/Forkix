package com.forkix.app.engine

import java.util.Locale

/**
 * Pure helpers for FORKIX self-update: APK asset choice, changelog cleanup,
 * version comparison and notification copy.
 */
object SelfUpdateSupport {
    const val RELEASE_APK_NAME = "FORKIX-release.apk"
    const val DEBUG_APK_NAME = "FORKIX-debug.apk"
    const val FALLBACK_DOWNLOAD_URL =
        "https://github.com/bsolutionrd/Forkix/releases/latest/download/FORKIX-release.apk"
    const val DEFAULT_NOTIFY_TEXT = "Toca para ver las novedades y actualizar desde la app"
    const val UP_TO_DATE_MESSAGE_PREFIX = "Ya tienes la última versión de FORKIX"

    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    fun isNewer(latest: String, installed: String): Boolean =
        DeviceScannerEngine.computeUpdateState(latest, installed).first

    fun shouldNotify(latest: String, installed: String, lastNotified: String): Boolean {
        if (!isNewer(latest, installed)) return false
        if (lastNotified.isBlank()) return true
        return normalizeVersion(latest) != normalizeVersion(lastNotified)
    }

    fun upToDateMessage(installedVersion: String): String =
        "$UP_TO_DATE_MESSAGE_PREFIX (v${normalizeVersion(installedVersion)})"

    fun isReleaseApk(name: String): Boolean =
        name.substringAfterLast('/').equals(RELEASE_APK_NAME, ignoreCase = true)

    fun isDebugApk(name: String): Boolean {
        val low = name.substringAfterLast('/').lowercase(Locale.ROOT)
        return low == DEBUG_APK_NAME.lowercase(Locale.ROOT) || low.contains("debug")
    }

    /**
     * Picks `FORKIX-release.apk` and never a debug APK.
     * Returns null when the release asset is missing so callers can use [FALLBACK_DOWNLOAD_URL].
     */
    fun selectReleaseApkIndex(assetNames: List<String>): Int? {
        val exact = assetNames.indexOfFirst { isReleaseApk(it) }
        if (exact >= 0) return exact
        return assetNames.indexOfFirst { name ->
            val low = name.substringAfterLast('/').lowercase(Locale.ROOT)
            low.endsWith(".apk") && !isDebugApk(low) && low.contains("forkix") && low.contains("release")
        }.takeIf { it >= 0 }
    }

    fun changelogItems(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val items = ArrayList<String>()
        val seen = HashSet<String>()
        for (line in raw.replace("\r\n", "\n").replace('\r', '\n').lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            if (HEADING.matches(trimmed) || RULE.matches(trimmed)) continue
            val withoutMarker = trimmed
                .replace(BULLET_PREFIX, "")
                .replace(NUMBERED_PREFIX, "")
            val cleaned = stripMarkdown(withoutMarker)
            if (cleaned.isBlank()) continue
            val key = cleaned.lowercase(Locale.ROOT)
            if (seen.add(key)) items += cleaned
        }
        return items
    }

    fun cleanedNotes(raw: String): String =
        changelogItems(raw).joinToString("\n") { "• $it" }

    fun notificationSummary(rawNotes: String): String {
        val first = changelogItems(rawNotes).firstOrNull().orEmpty()
        if (first.isBlank()) return DEFAULT_NOTIFY_TEXT
        return if (first.length <= 120) first else first.take(117).trimEnd() + "…"
    }

    fun notificationBigText(rawNotes: String, maxItems: Int = 5): String {
        val items = changelogItems(rawNotes).take(maxItems.coerceAtLeast(1))
        if (items.isEmpty()) return DEFAULT_NOTIFY_TEXT
        return items.joinToString("\n") { "• $it" }
    }

    fun notificationTitle(version: String): String =
        "Nueva versión de FORKIX disponible (v${normalizeVersion(version)})"

    private fun stripMarkdown(input: String): String {
        var text = input
        text = IMAGE.replace(text, "$1")
        text = LINK.replace(text, "$1")
        text = INLINE_CODE.replace(text, "$1")
        text = BOLD.replace(text, "$1")
        text = BOLD_UNDERSCORE.replace(text, "$1")
        text = ITALIC.replace(text, "$1")
        text = BARE_URL.replace(text, "")
        return text.replace(WHITESPACE, " ").trim()
    }

    private val HEADING = Regex("^#{1,6}\\s+.*")
    private val RULE = Regex("^([-*_])\\1{2,}$")
    private val BULLET_PREFIX = Regex("^[-*+]\\s+")
    private val NUMBERED_PREFIX = Regex("^\\d+[.)]\\s+")
    private val IMAGE = Regex("!\\[([^\\]]*)]\\([^)]*\\)")
    private val LINK = Regex("\\[([^\\]]+)]\\([^)]*\\)")
    private val INLINE_CODE = Regex("`([^`]*)`")
    private val BOLD = Regex("\\*\\*([^*]+)\\*\\*")
    private val BOLD_UNDERSCORE = Regex("__([^_]+)__")
    private val ITALIC = Regex("(?<!\\*)\\*([^*]+)\\*(?!\\*)")
    private val BARE_URL = Regex("""https?://\S+""")
    private val WHITESPACE = Regex("\\s+")
}
