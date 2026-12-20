package app.handset.store.engine

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
    data class Failure(override val packageName: String, val message: String, override val appId: String = "") : InstallEvent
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
        try {
            when (status) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    }
                    val opened = if (confirmIntent == null) {
                        false
                    } else {
                        runCatching {
                            confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(confirmIntent)
                        }.isSuccess
                    }
                    if (!opened) {
                        InstallEvents.emit(
                            InstallEvent.Failure(
                                pkg,
                                "Android blocked the install prompt. Open Handset Store and tap Install again.",
                                appId,
                            ),
                        )
                    }
                }
                PackageInstaller.STATUS_SUCCESS -> {
                    InstallEvents.emit(InstallEvent.Success(pkg, appId))
                }
                else -> {
                    val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                        ?: "Installation cancelled or failed ($status)"
                    InstallEvents.emit(InstallEvent.Failure(pkg, msg, appId))
                }
            }
        } catch (t: Throwable) {
            InstallEvents.emit(InstallEvent.Failure(pkg, t.message ?: "Install callback failed", appId))
        }
    }
}

/**
 * Supports single APKs, split bundles (XAPK / APKM / APKS / ZIP via Bundles), and optional
 * silent Shizuku installs with clean fallback to system PackageInstaller sessions.
 */
object AppInstallManager {
    const val EXTRA_APP_ID = "app.handset.store.extra.APP_ID"

    suspend fun installApk(
        context: Context,
        apkFile: File,
        expectedPackage: String,
        useShizuku: Boolean = false,
        appId: String = "",
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val parts = Bundles.parts(context, apkFile).ifEmpty { listOf(apkFile) }
            if (useShizuku && ShizukuInstaller.hasPermission()) {
                val shizukuRes = ShizukuInstaller.installParts(context, parts)
                if (shizukuRes.isSuccess) {
                    if (expectedPackage.isNotBlank() || appId.isNotBlank()) {
                        InstallEvents.emit(InstallEvent.Success(expectedPackage, appId))
                    }
                    return@runCatching
                }
            }

            val pi = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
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
