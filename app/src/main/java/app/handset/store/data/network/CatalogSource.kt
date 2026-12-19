package app.handset.store.data.network

import app.handset.store.BuildConfig

/**
 * Catalog origin configuration.
 *
 * `handset.data.baseUrl` sets the repo URL (for example
 * `https://cdn.jsdelivr.net/gh/you/handset-store@data/`) serving `apps.json`,
 * `index.json`, `catalog/<pp>.bin`, `versions/<pp>.bin`, `detail/<aa>/<bb>.json`,
 * and `releases/<aa>/<bb>.json` for [app.handset.store.data.catalog.CatalogDataPlane].
 */
object CatalogSource {
    private val configuredBase: String = BuildConfig.HANDSET_DATA_BASE_URL.trim()
    private val configuredBackup: String = BuildConfig.HANDSET_DATA_BACKUP_BASE_URL.trim()
    private val configuredLegacy: String = BuildConfig.HANDSET_DATA_LEGACY_BASE_URL.trim()

    val isFirstParty: Boolean = configuredBase.isNotEmpty()

    val baseUrl: String = normalizeBase(configuredBase)

    val label: String = BuildConfig.HANDSET_CATALOG_NAME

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
