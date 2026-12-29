package com.forkix.app.engine

/**
 * Texto de versión para listas y fichas. Nunca dibuja una flecha hacia atrás.
 */
object VersionLabels {

    fun normalize(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    fun looksLikeBuildTag(version: String): Boolean {
        val clean = normalize(version)
        return clean.isNotEmpty() && clean.all(Char::isDigit) && clean.length >= 5
    }

    fun looksLikeDottedVersion(version: String): Boolean =
        normalize(version).contains('.')

    fun displayLine(
        installedVersion: String,
        catalogVersion: String,
        hasUpdate: Boolean,
        pendingBuild: Boolean = false,
    ): String {
        val installed = installedVersion.trim().ifBlank { "instalada" }
        val catalog = catalogVersion.trim()
        if (pendingBuild) return "$installed → pendiente"
        if (catalog.isBlank() || catalog.equals(installed, ignoreCase = true)) return installed
        if (looksLikeBuildTag(catalog) && looksLikeDottedVersion(installed)) {
            return installed
        }
        val catalogNewer = DeviceScannerEngine.computeUpdateState(catalog, installed).first
        val installedNewer = DeviceScannerEngine.computeUpdateState(installed, catalog).first
        return when {
            hasUpdate && catalogNewer -> "$installed → $catalog"
            installedNewer -> "Instalada $installed · catálogo $catalog"
            else -> installed
        }
    }

    fun isCatalogOlder(installedVersion: String, catalogVersion: String): Boolean =
        DeviceScannerEngine.computeUpdateState(installedVersion, catalogVersion).first
}
