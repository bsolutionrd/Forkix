package com.forkix.app.engine

/**
 * Acción principal de una app ya conocida por el catálogo.
 */
enum class AppUpdateAction {
    INSTALL,
    OPEN,
    UPDATE,
    SWITCH_TO_FORKIX,
    RETRY,
    INSTALL_CACHED,
    BUILDING,
}

object AppUpdateActionResolver {

    fun resolve(
        installed: Boolean,
        hasUpdate: Boolean,
        signatureMismatch: Boolean,
        pendingBuild: Boolean = false,
        failed: Boolean = false,
        readyToInstall: Boolean = false,
    ): AppUpdateAction {
        if (pendingBuild) return AppUpdateAction.BUILDING
        if (readyToInstall) return AppUpdateAction.INSTALL_CACHED
        if (failed) return AppUpdateAction.RETRY
        if (installed && signatureMismatch) return AppUpdateAction.SWITCH_TO_FORKIX
        if (installed && hasUpdate) return AppUpdateAction.UPDATE
        if (installed) return AppUpdateAction.OPEN
        return AppUpdateAction.INSTALL
    }

    fun labelEs(action: AppUpdateAction): String = when (action) {
        AppUpdateAction.INSTALL -> "Instalar"
        AppUpdateAction.OPEN -> "Abrir"
        AppUpdateAction.UPDATE -> "Actualizar"
        AppUpdateAction.SWITCH_TO_FORKIX -> "Cambiar a la versión de FORKIX"
        AppUpdateAction.RETRY -> "Reintentar"
        AppUpdateAction.INSTALL_CACHED -> "Instalar"
        AppUpdateAction.BUILDING -> "Compilando"
    }
}
