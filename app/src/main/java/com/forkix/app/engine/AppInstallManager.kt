package com.forkix.app.engine

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import java.io.File

sealed interface InstallEvent {
    val packageName: String
    val appId: String

    data class Success(override val packageName: String, override val appId: String = "") : InstallEvent
    data class PendingUserAction(
        override val packageName: String,
        override val appId: String = "",
        val backgroundNotificationPosted: Boolean = false,
    ) : InstallEvent

    data class Failure(
        override val packageName: String,
        val message: String,
        override val appId: String = "",
        val statusCode: Int = PackageInstaller.STATUS_FAILURE,
    ) : InstallEvent {
        val isSignatureConflict: Boolean
            get() = statusCode == PackageInstaller.STATUS_FAILURE_CONFLICT ||
                message.contains("INSTALL_FAILED_UPDATE_INCOMPATIBLE", ignoreCase = true) ||
                message.contains("INSTALL_FAILED_VERSION_DOWNGRADE", ignoreCase = true) ||
                message.contains("signatures do not match", ignoreCase = true) ||
                message.contains("already exists", ignoreCase = true)
    }
}

object InstallEvents {
    private val _events = MutableSharedFlow<InstallEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<InstallEvent> = _events.asSharedFlow()

    fun emit(event: InstallEvent) {
        _events.tryEmit(event)
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val pkg = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME).orEmpty()
        val appId = intent.getStringExtra(AppInstallManager.EXTRA_APP_ID).orEmpty()
        val appName = intent.getStringExtra(AppInstallManager.EXTRA_APP_NAME).orEmpty().ifBlank { pkg.ifBlank { appId } }
        val suppressUi = intent.getBooleanExtra(AppInstallManager.EXTRA_SUPPRESS_INSTALL_UI, false)
        try {
            when (status) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    }
                    if (suppressUi) {
                        InstallEvents.emit(
                            InstallEvent.PendingUserAction(
                                packageName = pkg,
                                appId = appId,
                                backgroundNotificationPosted = false,
                            ),
                        )
                        return
                    }
                    val opened = if (confirmIntent == null) {
                        false
                    } else {
                        runCatching {
                            confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(confirmIntent)
                        }.isSuccess
                    }
                    if (!opened && confirmIntent != null) {
                        DownloadForegroundService.showReadyToInstallNotification(
                            context = context,
                            appId = appId.ifBlank { pkg },
                            appName = appName,
                            versionTag = "Toca para confirmar la instalación",
                            confirmIntent = confirmIntent,
                        )
                        InstallEvents.emit(
                            InstallEvent.PendingUserAction(
                                packageName = pkg,
                                appId = appId,
                                backgroundNotificationPosted = true,
                            ),
                        )
                    } else if (!opened) {
                        InstallEvents.emit(
                            InstallEvent.Failure(
                                pkg,
                                "Android no abrió el instalador. Pulsa Instalar para abrirlo directamente.",
                                appId,
                                statusCode = PackageInstaller.STATUS_FAILURE_ABORTED,
                            ),
                        )
                    }
                }
                PackageInstaller.STATUS_SUCCESS -> {
                    DownloadForegroundService.clearReadyNotification(context, appId)
                    InstallEvents.emit(InstallEvent.Success(pkg, appId))
                }
                else -> {
                    val raw = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                    val msg = localizedInstallFailure(raw, status)
                    InstallEvents.emit(InstallEvent.Failure(pkg, msg, appId, statusCode = status))
                }
            }
        } catch (t: Throwable) {
            InstallEvents.emit(InstallEvent.Failure(pkg, t.message ?: "Falló la respuesta de instalación", appId))
        }
    }
}

/**
 * Supports single APKs, split bundles (XAPK / APKM / APKS / ZIP via Bundles), and optional
 * silent Shizuku installs with clean fallback to system PackageInstaller sessions.
 */
internal fun localizedInstallFailure(raw: String, status: Int): String {
    val low = raw.lowercase()
    if (low.contains("install_failed_update_incompatible") ||
        low.contains("signatures do not match") ||
        status == PackageInstaller.STATUS_FAILURE_CONFLICT
    ) {
        return "La firma de la versión nueva no coincide con la app instalada. Desinstala la copia anterior y vuelve a instalar."
    }
    if (low.contains("install_failed_version_downgrade")) {
        return "La versión descargada es anterior a la instalada."
    }
    if (raw.isNotBlank() && raw.any { it.code > 127 }) return raw
    if (raw.isNotBlank() && !low.contains("install_failed") && !low.contains("signatures do not match")) {
        return raw
    }
    return when (status) {
        PackageInstaller.STATUS_FAILURE_CONFLICT ->
            "Hay un conflicto de firma con la app instalada (Play Store u otro origen). Desinstala la copia anterior y vuelve a instalar."
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
            "Este APK no es compatible con tu versión de Android o la ABI del procesador. Prueba otra ABI en Ajustes."
        PackageInstaller.STATUS_FAILURE_STORAGE ->
            "No hay suficiente espacio libre para instalar."
        PackageInstaller.STATUS_FAILURE_ABORTED ->
            "La instalación se canceló."
        else -> if (raw.isNotBlank()) {
            "La instalación se canceló o falló."
        } else {
            "La instalación se canceló o falló ($status)"
        }
    }
}

object AppInstallManager {
    const val EXTRA_APP_ID = "com.forkix.app.extra.APP_ID"
    const val EXTRA_APP_NAME = "com.forkix.app.extra.APP_NAME"
    const val EXTRA_SUPPRESS_INSTALL_UI = "com.forkix.app.extra.SUPPRESS_INSTALL_UI"

    fun isInstalledByThisStore(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return runCatching {
            val pm = context.packageManager
            val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(packageName)
            }
            installer == context.packageName
        }.getOrDefault(false)
    }

    /**
     * Launches Android's standard Package Installer activity via FileProvider for a single APK.
     * Useful when PackageInstaller sessions are suppressed or fail silently on some OEM ROMs.
     */
    fun installWithSystemInstaller(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists() || apkFile.length() <= 0L) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    suspend fun installApk(
        context: Context,
        apkFile: File,
        expectedPackage: String,
        useShizuku: Boolean = false,
        appId: String = "",
        appName: String = "",
        preferSystemUi: Boolean = false,
        suppressUserPrompt: Boolean = false,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val parts = Bundles.parts(context, apkFile).ifEmpty { listOf(apkFile) }
            if (useShizuku && ShizukuInstaller.hasPermission()) {
                val shizukuRes = ShizukuInstaller.installParts(context, parts)
                if (shizukuRes.isSuccess) {
                    DownloadForegroundService.clearReadyNotification(context, appId)
                    if (expectedPackage.isNotBlank() || appId.isNotBlank()) {
                        InstallEvents.emit(InstallEvent.Success(expectedPackage, appId))
                    }
                    return@runCatching
                }
            }

            if (preferSystemUi && parts.size == 1 && apkFile.name.endsWith(".apk", ignoreCase = true)) {
                if (installWithSystemInstaller(context, apkFile)) {
                    return@runCatching
                }
            }

            val pi = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val selfOwned = isInstalledByThisStore(context, expectedPackage)
                params.setRequireUserAction(
                    if (selfOwned) {
                        PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED
                    } else {
                        PackageInstaller.SessionParams.USER_ACTION_REQUIRED
                    },
                )
            }
            if (expectedPackage.isNotBlank()) {
                params.setAppPackageName(expectedPackage)
            }
            params.setSize(parts.sumOf { it.length() })

            val sessionId = pi.createSession(params)
            pi.openSession(sessionId).use { session ->
                parts.forEachIndexed { i, part ->
                    val entryName = if (i == 0) "base.apk" else "split$i.apk"
                    session.openWrite(entryName, 0, part.length()).use { out ->
                        part.inputStream().use { input ->
                            input.copyTo(out, bufferSize = 64 * 1024)
                        }
                        session.fsync(out)
                    }
                }

                val callbackIntent = Intent(context, InstallResultReceiver::class.java).apply {
                    putExtra(EXTRA_APP_ID, appId)
                    putExtra(EXTRA_APP_NAME, appName)
                    putExtra(EXTRA_SUPPRESS_INSTALL_UI, suppressUserPrompt)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val pendingIntent = PendingIntent.getBroadcast(context, sessionId, callbackIntent, flags)
                session.commit(pendingIntent.intentSender)
            }
        }
    }

    fun openApp(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    fun uninstallApp(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openAppSettings(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
