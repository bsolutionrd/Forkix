package com.forkix.app.engine

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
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
        val awaitingTap: Boolean = false,
        val autoUpdate: Boolean = false,
    ) : InstallEvent

    data class Failure(
        override val packageName: String,
        val message: String,
        override val appId: String = "",
        val statusCode: Int = PackageInstaller.STATUS_FAILURE,
        val technicalDetail: String = "",
    ) : InstallEvent {
        val isSignatureConflict: Boolean
            get() = InstallFailureMessages.isSignatureConflict(message, statusCode) ||
                message.contains("INSTALL_FAILED_VERSION_DOWNGRADE", ignoreCase = true)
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
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val stored = (if (sessionId >= 0) InstallSessionRegistry.getBySession(sessionId) else null)
            ?: InstallSessionRegistry.getByPackage(
                intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME).orEmpty(),
            )
        val pkg = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
            .orEmpty()
            .ifBlank { stored?.snapshot?.packageName.orEmpty() }
        val appId = intent.getStringExtra(AppInstallManager.EXTRA_APP_ID)
            .orEmpty()
            .ifBlank { stored?.snapshot?.appId.orEmpty() }
        val appName = intent.getStringExtra(AppInstallManager.EXTRA_APP_NAME)
            .orEmpty()
            .ifBlank { stored?.appName.orEmpty() }
            .ifBlank { pkg.ifBlank { appId } }
        val suppressUi = stored?.snapshot?.autoUpdate == true ||
            stored?.snapshot?.userInitiated == false ||
            intent.getBooleanExtra(AppInstallManager.EXTRA_SUPPRESS_INSTALL_UI, false)
        val userInitiated = stored?.snapshot?.userInitiated
            ?: intent.getBooleanExtra(AppInstallManager.EXTRA_USER_INITIATED, !suppressUi)
        val autoUpdate = stored?.snapshot?.autoUpdate
            ?: intent.getBooleanExtra(AppInstallManager.EXTRA_AUTO_UPDATE, suppressUi)
        try {
            when (status) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    }
                    val decision = InstallSessionMachine.onPendingUserAction(
                        userInitiated = userInitiated,
                        autoUpdate = autoUpdate,
                        appInForeground = AppVisibility.inForeground,
                    )
                    if (sessionId >= 0 && stored != null) {
                        InstallSessionRegistry.update(sessionId) { current ->
                            current.copy(
                                snapshot = current.snapshot.copy(phase = decision.nextPhase),
                                confirmIntent = confirmIntent ?: current.confirmIntent,
                            )
                        }
                    }
                    if (confirmIntent == null) {
                        val abort = InstallSessionMachine.onFailed(
                            "Android no abrió el instalador. Pulsa Reintentar para crear otra sesión.",
                        )
                        val technical = "STATUS_PENDING_USER_ACTION sin Intent de confirmación · sesión $sessionId"
                        InstallDiagnostics.record(
                            appId = appId,
                            appName = appName,
                            version = "",
                            sessionId = sessionId,
                            status = "FAILURE",
                            statusCode = PackageInstaller.STATUS_FAILURE_ABORTED,
                            message = abort.message,
                            technical = technical,
                        )
                        InstallEvents.emit(
                            InstallEvent.Failure(
                                pkg,
                                abort.message,
                                appId,
                                statusCode = PackageInstaller.STATUS_FAILURE_ABORTED,
                                technicalDetail = technical,
                            ),
                        )
                        return
                    }
                    val openedFromActivity = decision.launch == InstallConfirmLaunch.FROM_ACTIVITY &&
                        InstallConfirmationLauncher.launchFromForegroundActivity(confirmIntent)
                    if (!openedFromActivity) {
                        DownloadForegroundService.showReadyToInstallNotification(
                            context = context,
                            appId = appId.ifBlank { pkg },
                            appName = appName,
                            versionTag = InstallSessionMachine.TAP_TO_INSTALL,
                            confirmIntent = confirmIntent,
                        )
                    }
                    InstallEvents.emit(
                        InstallEvent.PendingUserAction(
                            packageName = pkg,
                            appId = appId,
                            backgroundNotificationPosted = !openedFromActivity,
                            awaitingTap = !openedFromActivity,
                            autoUpdate = autoUpdate,
                        ),
                    )
                }
                PackageInstaller.STATUS_SUCCESS -> {
                    DownloadForegroundService.clearReadyNotification(context, appId)
                    if (sessionId >= 0) {
                        InstallSessionRegistry.update(sessionId) { current ->
                            current.copy(snapshot = current.snapshot.copy(phase = InstallAttemptPhase.SUCCEEDED))
                        }
                    }
                    InstallDiagnostics.record(
                        appId = appId,
                        appName = appName,
                        version = "",
                        sessionId = sessionId,
                        status = "SUCCESS",
                        statusCode = status,
                        message = "Instalada",
                    )
                    InstallEvents.emit(InstallEvent.Success(pkg, appId))
                }
                else -> {
                    val raw = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                    val aborted = status == PackageInstaller.STATUS_FAILURE_ABORTED
                    val spanish = localizedInstallFailure(raw, status)
                    val shown = InstallFailureMessages.withTechnicalDetail(spanish, raw, status)
                    val decision = if (aborted) {
                        InstallSessionMachine.onAborted(
                            shown.ifBlank { InstallSessionMachine.CANCELLED_MESSAGE },
                        )
                    } else {
                        InstallSessionMachine.onFailed(shown)
                    }
                    val technical = "status=$status EXTRA_STATUS_MESSAGE=${raw.ifBlank { "(vacío)" }} session=$sessionId package=$pkg"
                    if (sessionId >= 0) {
                        InstallSessionRegistry.update(sessionId) { current ->
                            current.copy(
                                snapshot = current.snapshot.copy(
                                    phase = decision.nextPhase,
                                    message = decision.message,
                                ),
                            )
                        }
                    }
                    DownloadForegroundService.clearReadyNotification(context, appId)
                    InstallDiagnostics.record(
                        appId = appId,
                        appName = appName,
                        version = "",
                        sessionId = sessionId,
                        status = if (aborted) "ABORTED" else "FAILURE",
                        statusCode = status,
                        message = decision.message,
                        technical = technical,
                    )
                    InstallEvents.emit(
                        InstallEvent.Failure(
                            pkg,
                            decision.message,
                            appId,
                            statusCode = status,
                            technicalDetail = technical,
                        ),
                    )
                }
            }
        } catch (t: Throwable) {
            val message = t.message ?: "Falló la respuesta de instalación"
            InstallDiagnostics.record(
                appId = appId,
                appName = appName,
                version = "",
                sessionId = sessionId,
                status = "FAILURE",
                statusCode = PackageInstaller.STATUS_FAILURE,
                message = message,
                technical = t.stackTraceToString().take(500),
            )
            InstallEvents.emit(
                InstallEvent.Failure(
                    pkg,
                    message,
                    appId,
                    technicalDetail = t.javaClass.simpleName,
                ),
            )
        }
    }
}

/**
 * Supports single APKs, split bundles (XAPK / APKM / APKS / ZIP via Bundles), and optional
 * silent Shizuku installs with clean fallback to system PackageInstaller sessions.
 */
internal fun localizedInstallFailure(raw: String, status: Int): String =
    InstallFailureMessages.localize(raw, status)

object AppInstallManager {
    const val EXTRA_APP_ID = "com.forkix.app.extra.APP_ID"
    const val EXTRA_APP_NAME = "com.forkix.app.extra.APP_NAME"
    const val EXTRA_SUPPRESS_INSTALL_UI = "com.forkix.app.extra.SUPPRESS_INSTALL_UI"
    const val EXTRA_USER_INITIATED = "com.forkix.app.extra.USER_INITIATED"
    const val EXTRA_AUTO_UPDATE = "com.forkix.app.extra.AUTO_UPDATE"
    const val EXTRA_ATTEMPT_TOKEN = "com.forkix.app.extra.ATTEMPT_TOKEN"

    fun isInstalledByThisStore(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return runCatching {
            val source = installSource(context, packageName)
            source.installerPackage == context.packageName ||
                source.updateOwnerPackage == context.packageName
        }.getOrDefault(false)
    }

    data class InstallSource(
        val installerPackage: String?,
        val updateOwnerPackage: String?,
        val installed: Boolean,
    )

    fun installSource(context: Context, packageName: String): InstallSource {
        if (packageName.isBlank()) return InstallSource(null, null, false)
        val pm = context.packageManager
        val installed = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            true
        }.getOrDefault(false)
        if (!installed) return InstallSource(null, null, false)
        val installer = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(packageName)
            }
        }.getOrNull()
        val owner = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { pm.getInstallSourceInfo(packageName).updateOwnerPackageName }.getOrNull()
        } else {
            null
        }
        return InstallSource(installer, owner, true)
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
        userInitiated: Boolean = !suppressUserPrompt,
        autoUpdate: Boolean = suppressUserPrompt,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val parts = Bundles.parts(context, apkFile).ifEmpty { listOf(apkFile) }
            val archive = SignatureVerifier.readArchive(context, parts.first())
            val apkPackage = archive?.packageName.orEmpty()
            val apkVersionCode = if (archive != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) archive.longVersionCode else {
                    @Suppress("DEPRECATION")
                    archive.versionCode.toLong()
                }
            } else {
                0L
            }
            val sessionPackage = try {
                ApkPackageGuard.sessionPackageName(expectedPackage, apkPackage)
            } catch (mismatch: IllegalStateException) {
                val technical = ApkPackageGuard.technicalDetail(
                    expected = expectedPackage,
                    actual = apkPackage,
                    versionCode = apkVersionCode,
                    versionName = archive?.versionName.orEmpty(),
                )
                InstallDiagnostics.record(
                    appId = appId,
                    appName = appName,
                    version = archive?.versionName.orEmpty(),
                    sessionId = -1,
                    status = "PACKAGE_MISMATCH",
                    statusCode = PackageInstaller.STATUS_FAILURE_INVALID,
                    message = mismatch.message ?: InstallFailureMessages.PACKAGE_MISMATCH,
                    technical = technical,
                )
                InstallEvents.emit(
                    InstallEvent.Failure(
                        packageName = expectedPackage.ifBlank { apkPackage },
                        message = mismatch.message ?: InstallFailureMessages.PACKAGE_MISMATCH,
                        appId = appId,
                        statusCode = PackageInstaller.STATUS_FAILURE_INVALID,
                        technicalDetail = technical,
                    ),
                )
                throw mismatch
            }

            if (useShizuku && ShizukuInstaller.hasPermission()) {
                val shizukuRes = ShizukuInstaller.installParts(context, parts)
                if (shizukuRes.isSuccess) {
                    DownloadForegroundService.clearReadyNotification(context, appId)
                    if (sessionPackage.isNotBlank() || appId.isNotBlank()) {
                        InstallEvents.emit(InstallEvent.Success(sessionPackage, appId))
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
            val previous = InstallSessionRegistry.getByAppId(appId)
            val begin = if (previous?.snapshot?.phase == InstallAttemptPhase.CANCELLED ||
                previous?.snapshot?.phase == InstallAttemptPhase.FAILED
            ) {
                InstallSessionMachine.retryAfterCancel(previous.snapshot)
            } else {
                InstallSessionMachine.begin(previous?.snapshot, userInitiated = userInitiated)
            }
            if (begin.abandonPrevious) {
                InstallSessionRegistry.abandonPrevious(context, sessionPackage, appId)
            }
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            val source = installSource(context, sessionPackage)
            val isSelfUpdate = expectedPackage == context.packageName
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val silent = InstallUserActionPolicy.canRequestSilentUpdate(
                    sdkInt = Build.VERSION.SDK_INT,
                    alreadyInstalled = source.installed,
                    installerPackage = source.installerPackage,
                    updateOwnerPackage = source.updateOwnerPackage,
                    selfPackage = context.packageName,
                    isSelfUpdate = isSelfUpdate,
                )
                params.setRequireUserAction(
                    if (silent) {
                        PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED
                    } else {
                        PackageInstaller.SessionParams.USER_ACTION_REQUIRED
                    },
                )
            }
            // Nunca declarar un paquete distinto al del APK: Android rechaza la sesión.
            params.setAppPackageName(sessionPackage)
            runCatching { params.setInstallerPackageName(context.packageName) }
            params.setSize(parts.sumOf { it.length() })

            val sessionId = pi.createSession(params)
            val attemptToken = begin.nextToken.coerceAtLeast(InstallSessionRegistry.nextToken())
            val requestCode = InstallSessionRegistry.nextRequestCode()
            InstallSessionRegistry.remember(
                InstallSessionRegistry.Record(
                    snapshot = InstallAttemptSnapshot(
                        appId = appId,
                        packageName = sessionPackage,
                        sessionId = sessionId,
                        attemptToken = attemptToken,
                        requestCode = requestCode,
                        userInitiated = userInitiated,
                        autoUpdate = autoUpdate,
                        phase = InstallAttemptPhase.COMMITTING,
                    ),
                    appName = appName,
                ),
            )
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

                val callbackIntent = InstallSessionRegistry.callbackIntent(
                    context = context,
                    sessionId = sessionId,
                    attemptToken = attemptToken,
                    appId = appId,
                    appName = appName,
                    suppressUi = suppressUserPrompt,
                    userInitiated = userInitiated,
                    autoUpdate = autoUpdate,
                )
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val pendingIntent = PendingIntent.getBroadcast(context, requestCode, callbackIntent, flags)
                session.commit(pendingIntent.intentSender)
            }
            InstallDiagnostics.record(
                appId = appId,
                appName = appName,
                version = archive?.versionName.orEmpty(),
                sessionId = sessionId,
                status = "COMMITTED",
                statusCode = 0,
                message = "Sesión enviada a Android",
                technical = "package=$sessionPackage versionCode=$apkVersionCode",
            )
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
