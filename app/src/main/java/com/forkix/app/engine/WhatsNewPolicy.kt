package com.forkix.app.engine

/**
 * Decide si hay que mostrar la hoja de novedades al abrir FORKIX
 * por primera vez después de actualizar.
 */
object WhatsNewPolicy {
    fun shouldShow(
        currentVersion: String,
        lastSeenVersion: String,
        previousInstalledVersion: String = "",
    ): Boolean {
        val current = SelfUpdateSupport.normalizeVersion(currentVersion)
        if (current.isBlank()) return false
        val seen = SelfUpdateSupport.normalizeVersion(lastSeenVersion)
        if (seen == current) return false
        if (seen.isBlank() && previousInstalledVersion.isBlank()) {
            // Primera instalación: también mostramos novedades de esta versión.
            return true
        }
        return true
    }
}
