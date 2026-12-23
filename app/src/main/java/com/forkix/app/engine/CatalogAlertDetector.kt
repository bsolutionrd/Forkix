package com.forkix.app.engine

import com.forkix.app.data.model.PerezSystemsApps
import java.util.Locale

data class CatalogAlertApp(
    val id: String,
    val name: String,
    val featuredPerez: Boolean = PerezSystemsApps.isFeatured(id),
)

data class CatalogUpdateAlert(
    val packageName: String,
    val appId: String,
    val appName: String,
    val latestVersion: String,
    val isMorphe: Boolean = false,
)

data class CatalogAlertMemory(
    val seeded: Boolean = false,
    val knownCatalogIds: Set<String> = emptySet(),
    val knownFeaturedIds: Set<String> = emptySet(),
    val notifiedUpdateKeys: Set<String> = emptySet(),
)

data class NewCatalogApps(
    val featured: List<CatalogAlertApp>,
    val catalog: List<CatalogAlertApp>,
    val nextKnownCatalogIds: Set<String>,
    val nextKnownFeaturedIds: Set<String>,
    val seeded: Boolean,
)

/**
 * Lógica pura de detección y deduplicación de avisos de catálogo.
 * No depende de Android para poder probarse en JVM.
 */
object CatalogAlertDetector {

    fun updateKey(packageName: String, version: String): String {
        val pkg = packageName.trim().lowercase(Locale.ROOT)
        val ver = version.trim().removePrefix("v").removePrefix("V").lowercase(Locale.ROOT)
        return "$pkg|$ver"
    }

    /**
     * En la primera pasada solo siembra los IDs conocidos y no avisa:
     * el catálogo incluido ya estaba en el teléfono.
     */
    fun detectNewApps(
        memory: CatalogAlertMemory,
        catalog: List<CatalogAlertApp>,
    ): NewCatalogApps {
        val catalogIds = catalog.map { it.id }.filter { it.isNotBlank() }.toSet()
        val featuredIds = catalog.filter { it.featuredPerez && it.id.isNotBlank() }.map { it.id }.toSet()
        if (!memory.seeded) {
            return NewCatalogApps(
                featured = emptyList(),
                catalog = emptyList(),
                nextKnownCatalogIds = catalogIds,
                nextKnownFeaturedIds = featuredIds,
                seeded = true,
            )
        }
        val newFeatured = catalog.filter { app ->
            app.featuredPerez && app.id.isNotBlank() && app.id !in memory.knownFeaturedIds
        }
        val featuredNewIds = newFeatured.map { it.id }.toSet()
        val newCatalog = catalog.filter { app ->
            app.id.isNotBlank() &&
                app.id !in memory.knownCatalogIds &&
                app.id !in featuredNewIds
        }
        return NewCatalogApps(
            featured = newFeatured,
            catalog = newCatalog,
            nextKnownCatalogIds = memory.knownCatalogIds + catalogIds,
            nextKnownFeaturedIds = memory.knownFeaturedIds + featuredIds,
            seeded = true,
        )
    }

    fun detectFreshUpdates(
        notifiedKeys: Set<String>,
        updates: List<CatalogUpdateAlert>,
    ): List<CatalogUpdateAlert> {
        if (updates.isEmpty()) return emptyList()
        return updates.filter { update ->
            update.packageName.isNotBlank() &&
                update.latestVersion.isNotBlank() &&
                updateKey(update.packageName, update.latestVersion) !in notifiedKeys
        }
    }

    fun currentUpdateKeys(updates: List<CatalogUpdateAlert>): Set<String> =
        updates.mapNotNull { update ->
            if (update.packageName.isBlank() || update.latestVersion.isBlank()) null
            else updateKey(update.packageName, update.latestVersion)
        }.toSet()

    /**
     * Conserva solo claves que siguen pendientes y añade las que se acaban de avisar.
     * Así una versión ya avisada no se repite, y una versión más nueva sí dispara otro aviso.
     */
    fun nextNotifiedUpdateKeys(
        previous: Set<String>,
        currentUpdates: List<CatalogUpdateAlert>,
        newlyNotified: List<CatalogUpdateAlert>,
    ): Set<String> {
        val current = currentUpdateKeys(currentUpdates)
        val kept = previous.intersect(current)
        val added = currentUpdateKeys(newlyNotified)
        return kept + added
    }

    fun featuredNotificationTitle(count: Int): String = when {
        count <= 0 -> ""
        count == 1 -> "Nueva app de Perez Systems"
        else -> "Nuevas apps de Perez Systems"
    }

    fun featuredNotificationText(apps: List<CatalogAlertApp>): String {
        if (apps.isEmpty()) return ""
        val names = apps.map { it.name.removeSuffix("*").trim() }.filter { it.isNotBlank() }
        return when (names.size) {
            0 -> ""
            1 -> "${names[0]} ya está en Apps de Perez Systems."
            2 -> "${names[0]} y ${names[1]} ya están en Apps de Perez Systems."
            else -> "${names[0]}, ${names[1]} y ${names.size - 2} más ya están en Apps de Perez Systems."
        }
    }

    fun catalogNotificationTitle(count: Int): String = when {
        count <= 0 -> ""
        count == 1 -> "Nueva app en el catálogo"
        else -> "Nuevas apps en el catálogo"
    }

    fun catalogNotificationText(apps: List<CatalogAlertApp>): String {
        if (apps.isEmpty()) return ""
        val names = apps.map { it.name.removeSuffix("*").trim() }.filter { it.isNotBlank() }
        return when (names.size) {
            0 -> ""
            1 -> "${names[0]} se agregó al catálogo de FORKIX."
            2 -> "${names[0]} y ${names[1]} se agregaron al catálogo de FORKIX."
            else -> "${names.size} apps nuevas se agregaron al catálogo de FORKIX."
        }
    }

    fun updatesNotificationTitle(count: Int): String = when {
        count <= 0 -> ""
        count == 1 -> "Actualización disponible"
        else -> "Actualizaciones disponibles"
    }

    fun updatesNotificationText(updates: List<CatalogUpdateAlert>): String {
        if (updates.isEmpty()) return ""
        val names = updates.map { it.appName.removeSuffix("*").trim() }.filter { it.isNotBlank() }
        val morpheCount = updates.count { it.isMorphe }
        val base = when (names.size) {
            0 -> AutoUpdatePolicy.availableUpdatesMessage(updates.size)
            1 -> "${names[0]} tiene una actualización lista."
            2 -> "${names[0]} y ${names[1]} tienen actualizaciones listas."
            else -> "${updates.size} apps instaladas tienen actualizaciones listas."
        }
        return if (morpheCount > 0 && updates.size > 1) {
            "$base Incluye apps parcheadas (Morphe)."
        } else {
            base
        }
    }
}
