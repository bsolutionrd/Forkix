package com.forkix.app.engine

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File

data class InstalledAppPrivacy(
    val packageName: String,
    val label: String,
    val versionName: String,
    val trackerCount: Int,
    val permissions: List<String>,
    val installerPackage: String?,
    val fromForkix: Boolean,
    val privacy: PrivacyScore.Result,
)

object InstalledAppInspector {

    fun inspectInstalled(context: Context, packageName: String): InstalledAppPrivacy? {
        val pm = context.packageManager
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(
                        (PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNING_CERTIFICATES).toLong(),
                    ),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
            }
        }.getOrNull() ?: return null
        val appInfo = info.applicationInfo ?: return null
        val label = pm.getApplicationLabel(appInfo).toString()
        val perms = info.requestedPermissions?.toList().orEmpty()
        val apk = appInfo.sourceDir?.let { File(it) }
        val trackers = if (apk != null && apk.exists()) {
            runCatching { ApkInsights.read(context, apk)?.trackers?.size ?: 0 }.getOrDefault(0)
        } else {
            0
        }
        val installer = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(packageName)
            }
        }.getOrNull()
        val privacy = PrivacyScore.evaluate(trackers, perms)
        return InstalledAppPrivacy(
            packageName = packageName,
            label = label,
            versionName = info.versionName.orEmpty(),
            trackerCount = trackers,
            permissions = perms,
            installerPackage = installer,
            fromForkix = installer == context.packageName,
            privacy = privacy,
        )
    }

    fun scanUserApps(context: Context, catalogPackages: Set<String>): List<InstalledAppPrivacy> {
        val pm = context.packageManager
        return DeviceScannerEngine.getInstalledPackagesInfo(context)
            .filter { info ->
                val flags = info.applicationInfo?.flags ?: 0
                val system = flags and ApplicationInfo.FLAG_SYSTEM != 0
                !system && info.packageName != context.packageName
            }
            .mapNotNull { inspectInstalled(context, it.packageName) }
            .sortedBy { it.privacy.score }
    }

    fun catalogPermissions(context: Context, apk: File): List<String> {
        val pm = context.packageManager
        val pkg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.GET_PERMISSIONS)
        }
        return pkg?.requestedPermissions?.toList().orEmpty()
    }

    fun installedPermissions(context: Context, packageName: String): List<String> {
        val pm = context.packageManager
        val pkg = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
            }
        }.getOrNull()
        return pkg?.requestedPermissions?.toList().orEmpty()
    }

    fun installedCertSha256(context: Context, packageName: String): String? =
        installedCerts(context, packageName)?.primarySha256?.ifBlank { null }

    fun installedCerts(context: Context, packageName: String): SignatureVerifier.ApkCerts? {
        val pm = context.packageManager
        return runCatching {
            val flags = SignatureVerifier.signingFlags()
            val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, flags)
            }
            SignatureVerifier.certsFromPackageInfo(pi)
        }.getOrNull()
    }
}
