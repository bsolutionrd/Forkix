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

    val isFirstParty: Boolean = configuredBase.isNotEmpty()

    val baseUrl: String = configuredBase.trimEnd('/').let { if (it.isEmpty()) "" else "$it/" }

    val label: String = BuildConfig.HANDSET_CATALOG_NAME

    private val owned: List<String> = buildList {
        if (baseUrl.isNotEmpty()) {
            add(baseUrl)
            val jsdelivrMatch = Regex("""^https://cdn\.jsdelivr\.net/gh/([^/@]+)/([^/@]+)@([^/]+)/$""")
                .matchEntire(baseUrl)
            if (jsdelivrMatch != null) {
                val (owner, repo, branch) = jsdelivrMatch.destructured
                add("https://raw.githubusercontent.com/$owner/$repo/$branch/")
            }
        }
    }

    val dataMirrors: List<String> = owned

    val mainMirrors: List<String> = owned
}
