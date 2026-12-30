package com.forkix.app.engine

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build

/**
 * Consulta PackageManager en vivo, incluido el paquete que sigue en otro
 * usuario o perfil (Carpeta segura, Dual Messenger) vía MATCH_UNINSTALLED_PACKAGES.
 */
object PackagePresence {

    fun installedForCurrentUser(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return packageInfo(context, packageName, includeUninstalled = false) != null
    }

    fun presentForOtherUser(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        if (installedForCurrentUser(context, packageName)) return false
        return packageInfo(context, packageName, includeUninstalled = true) != null
    }

    fun anyCandidateInstalledForCurrentUser(context: Context, packages: Collection<String>): Boolean =
        packages.any { installedForCurrentUser(context, it) }

    fun anyCandidatePresentForOtherUser(context: Context, packages: Collection<String>): Boolean =
        packages.any { presentForOtherUser(context, it) }

    private fun packageInfo(
        context: Context,
        packageName: String,
        includeUninstalled: Boolean,
    ): PackageInfo? {
        val pm = context.packageManager
        val extra = if (includeUninstalled) PackageManager.MATCH_UNINSTALLED_PACKAGES else 0
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(extra.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, extra)
            }
        }.getOrNull()
    }
}
