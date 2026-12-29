package com.forkix.app.engine

/**
 * Decide si PackageInstaller puede pedir instalación sin diálogo.
 * Nunca exige ser el instalador de origen para actualizar: si otra tienda
 * instaló la app, se pide confirmación del usuario.
 */
object InstallUserActionPolicy {
    const val ANDROID_12_SDK = 31
    const val ANDROID_14_SDK = 34

    fun canRequestSilentUpdate(
        sdkInt: Int,
        alreadyInstalled: Boolean,
        installerPackage: String?,
        updateOwnerPackage: String?,
        selfPackage: String,
        isSelfUpdate: Boolean,
    ): Boolean {
        if (sdkInt < ANDROID_12_SDK) return false
        if (isSelfUpdate) return true
        if (!alreadyInstalled) return false
        if (sdkInt >= ANDROID_14_SDK && !updateOwnerPackage.isNullOrBlank()) {
            return updateOwnerPackage == selfPackage
        }
        return installerPackage == selfPackage
    }

    fun requireUserAction(
        sdkInt: Int,
        alreadyInstalled: Boolean,
        installerPackage: String?,
        updateOwnerPackage: String?,
        selfPackage: String,
        isSelfUpdate: Boolean,
    ): Boolean = !canRequestSilentUpdate(
        sdkInt = sdkInt,
        alreadyInstalled = alreadyInstalled,
        installerPackage = installerPackage,
        updateOwnerPackage = updateOwnerPackage,
        selfPackage = selfPackage,
        isSelfUpdate = isSelfUpdate,
    )
}
