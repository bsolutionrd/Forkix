package com.forkix.app.engine

/**
 * Apps congeladas en su versión actual o con una versión concreta saltada.
 */
object UpdateIgnorePolicy {

    data class Rule(
        val packageName: String,
        val frozen: Boolean = false,
        val skippedVersion: String = "",
    )

    fun normalize(version: String): String =
        version.trim().removePrefix("v").removePrefix("V")

    fun shouldHideUpdate(
        packageName: String,
        latestVersion: String,
        rules: Map<String, Rule>,
    ): Boolean {
        val rule = rules[packageName] ?: return false
        if (rule.frozen) return true
        val skipped = normalize(rule.skippedVersion)
        if (skipped.isBlank()) return false
        return skipped.equals(normalize(latestVersion), ignoreCase = true)
    }

    fun filterMatches(
        matches: List<InstalledAppMatch>,
        rules: Map<String, Rule>,
    ): List<InstalledAppMatch> = matches.map { match ->
        if (match.hasUpdate && shouldHideUpdate(match.app.packageName, match.latestVersion, rules)) {
            match.copy(hasUpdate = false)
        } else {
            match
        }
    }
}
