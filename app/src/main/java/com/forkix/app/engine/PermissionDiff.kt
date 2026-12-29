package com.forkix.app.engine

/**
 * Compara permisos de un APK nuevo con los de la app instalada
 * y marca los permisos sensibles que aparecen por primera vez.
 */
object PermissionDiff {

    data class Result(
        val added: List<String>,
        val removed: List<String>,
        val newSensitive: List<String>,
    ) {
        val hasNewSensitive: Boolean get() = newSensitive.isNotEmpty()
    }

    fun compare(
        installedPermissions: Collection<String>,
        incomingPermissions: Collection<String>,
        sensitive: Set<String> = PrivacyScore.SENSITIVE_PERMISSIONS,
    ): Result {
        val installed = installedPermissions.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val incoming = incomingPermissions.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val added = (incoming - installed).sorted()
        val removed = (installed - incoming).sorted()
        val newSensitive = added.filter { it in sensitive }
        return Result(added = added, removed = removed, newSensitive = newSensitive)
    }

    fun warningMessage(appName: String, newSensitive: List<String>): String {
        val names = newSensitive.joinToString(", ") { it.substringAfterLast('.') }
        return "$appName pide permisos sensibles nuevos: $names. Revisa antes de actualizar."
    }
}
