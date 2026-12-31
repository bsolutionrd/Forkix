package com.forkix.app.engine

import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.model.MorpheCatalog
import com.forkix.app.data.model.TrustTier

/**
 * Localiza la copia instalada de una app del catálogo, incluido el caso
 * Morphe/Manager en el que el parche conserva el package original.
 */
object InstalledCatalogLookup {

    fun candidatePackages(app: ForkixAppItem): List<String> {
        val pkgs = LinkedHashSet<String>()
        if (app.packageName.isNotBlank()) pkgs += app.packageName
        if (app.id.equals("microG-re-legacy", true) || app.packageName == "app.revanced.android.gms") {
            pkgs += "app.revanced.android.gms"
        }
        if (app.id.equals("microG-re", true) || app.packageName == "app.morphe.android.gms") {
            pkgs += "app.morphe.android.gms"
        }
        val morpheOrUnofficial = app.trustTier == TrustTier.UNOFFICIAL ||
            MorpheCatalog.isStoreMorpheFilterMatch(app)
        if (morpheOrUnofficial) {
            app.replaces.filter { it.isNotBlank() }.forEach { pkgs += it }
        }
        return pkgs.toList()
    }

    fun resolveInstalledPackage(
        app: ForkixAppItem,
        installedPackages: Set<String>,
        stockCollisionPackages: Set<String> = emptySet(),
    ): String? {
        for (pkg in candidatePackages(app)) {
            if (pkg in installedPackages && pkg !in stockCollisionPackages) return pkg
        }
        return null
    }
}
