package com.forkix.app.data.network

import com.forkix.app.BuildConfig

/**
 * Catalog origin configuration.
 *
 * `forkix.data.baseUrl` sets the repo URL (for example
 * `https://cdn.jsdelivr.net/gh/bsolutionrd/Forkix@data/`) serving `apps.json`,
 * `index.json`, `catalog/<pp>.hs1`, `versions/<pp>.json`, `detail/<aa>/<bb>.json`,
 * and `releases/<aa>/<bb>.json` for [com.forkix.app.data.catalog.CatalogDataPlane].
 */
object CatalogSource {
    private val configuredBase: String = BuildConfig.FORKIX_DATA_BASE_URL.trim()
    private val configuredBackup: String = BuildConfig.FORKIX_DATA_BACKUP_BASE_URL.trim()
    private val configuredLegacy: String = BuildConfig.FORKIX_DATA_LEGACY_BASE_URL.trim()

    val isFirstParty: Boolean = configuredBase.isNotEmpty()

    val baseUrl: String = normalizeBase(configuredBase)

    val label: String = BuildConfig.FORKIX_CATALOG_NAME

    private fun normalizeBase(raw: String): String =
        raw.trim().trimEnd('/').let { if (it.isEmpty()) "" else "$it/" }

    private fun expandGitHubMirrors(url: String): List<String> = buildList {
        val norm = normalizeBase(url)
        if (norm.isNotEmpty()) {
            add(norm)
            val jsdelivrMatch = Regex("""^https://cdn\.jsdelivr\.net/gh/([^/@]+)/([^/@]+)@([^/]+)/$""")
                .matchEntire(norm)
            if (jsdelivrMatch != null) {
                val (owner, repo, branch) = jsdelivrMatch.destructured
                add("https://raw.githubusercontent.com/$owner/$repo/$branch/")
            }
        }
    }

    private val owned: List<String> = linkedSetOf<String>().apply {
        addAll(expandGitHubMirrors(configuredBase))
        normalizeBase(configuredBackup).takeIf { it.isNotEmpty() }?.let(::add)
        addAll(expandGitHubMirrors(configuredLegacy))
    }.toList()

    val dataMirrors: List<String> = owned

    val mainMirrors: List<String> = owned
}
