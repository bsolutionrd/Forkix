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

    /**
     * Conserva sufijos como `-dev.11`. Si una fuente recorta `8.0.2-dev.11` a `8.0.2`
     * y la otra todavía trae el valor completo, se muestra el completo.
     */
    fun moreComplete(primary: String, secondary: String): String {
        val a = normalize(primary)
        val b = normalize(secondary)
        if (a.isBlank()) return secondary.trim().ifBlank { primary }
        if (b.isBlank()) return primary.trim().ifBlank { secondary }
        if (a.equals(b, ignoreCase = true)) return primary.trim().ifBlank { a }
        val aCore = a.substringBefore('-')
        val bCore = b.substringBefore('-')
        if (!aCore.equals(bCore, ignoreCase = true)) {
            return primary.trim().ifBlank { a }
        }
        val aHasSuffix = a.contains('-')
        val bHasSuffix = b.contains('-')
        return when {
            aHasSuffix && !bHasSuffix && b.equals(aCore, ignoreCase = true) -> primary.trim().ifBlank { a }
            bHasSuffix && !aHasSuffix && a.equals(bCore, ignoreCase = true) -> secondary.trim().ifBlank { b }
            b.length > a.length && b.startsWith(a, ignoreCase = true) -> secondary.trim().ifBlank { b }
            a.length > b.length && a.startsWith(b, ignoreCase = true) -> primary.trim().ifBlank { a }
            else -> primary.trim().ifBlank { a }
        }
    }

    fun completeFromAsset(version: String, assetOrUrl: String): String {
        val fromAsset = CatalogRepositoryExtract.versionFromAsset(assetOrUrl)
        if (fromAsset.isBlank()) return version
        if (version.isBlank()) return fromAsset
        val versionCore = normalize(version).substringBefore('-')
        val assetCore = normalize(fromAsset).substringBefore('-')
        // El nombre del APK es la fuente de verdad: si el mapa de versiones recortó
        // `8.0.2-dev.11` a `8.0.2`, se recupera el sufijo. Si el APK es otra versión, no se mezcla.
        return if (versionCore.equals(assetCore, ignoreCase = true)) fromAsset else version
    }
}

/** Evita un ciclo de imports con el repositorio; replica la extracción de versión del APK. */
internal object CatalogRepositoryExtract {
    fun versionFromAsset(assetOrUrl: String): String {
        val stem = assetOrUrl.substringBefore('?').substringAfterLast('/')
            .replace(Regex("""\.apk$""", RegexOption.IGNORE_CASE), "")
        Regex("""[vV](\d+(?:\.\d+)+(?:-(?:dev|alpha|beta|rc|prod)(?:\.\d+)*)?)""")
            .find(stem)?.groupValues?.get(1)?.let { return it.trimEnd('.', '-') }
        Regex("""(\d+\.\d+(?:\.\d+)*(?:-(?:dev|alpha|beta|rc|prod)(?:\.\d+)*)?)""")
            .find(stem)?.groupValues?.get(1)?.let { return it.trimEnd('.', '-') }
        return ""
    }
}
