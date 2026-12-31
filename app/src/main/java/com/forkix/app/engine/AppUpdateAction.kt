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
    TAP_TO_INSTALL,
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
        tapToInstall: Boolean = false,
    ): AppUpdateAction {
        if (pendingBuild) return AppUpdateAction.BUILDING
        if (tapToInstall || readyToInstall) return AppUpdateAction.TAP_TO_INSTALL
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
        AppUpdateAction.TAP_TO_INSTALL -> InstallSessionMachine.TAP_TO_INSTALL
        AppUpdateAction.BUILDING -> "Compilando"
    }
}
