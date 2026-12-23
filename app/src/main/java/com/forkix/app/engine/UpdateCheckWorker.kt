package com.forkix.app.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.forkix.app.BuildConfig
import com.forkix.app.MainActivity
import com.forkix.app.R
import com.forkix.app.data.local.ForkixDatabase
import com.forkix.app.data.local.UserPreferences
import com.forkix.app.data.model.AbiChoice
import com.forkix.app.data.repo.CatalogRepository
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.TimeUnit

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = ForkixDatabase.get(applicationContext)
        val repo = CatalogRepository(applicationContext, db.dao())
        val prefs = UserPreferences(applicationContext)
        repo.morpheRepoSlug = prefs.morpheRepoSlugFlow.first()
        repo.abiPreference = AbiChoice.fromId(prefs.abiPreferenceFlow.first())

        checkAndNotifySelfUpdate(repo, prefs)

        val autoUpdates = prefs.autoUpdatesEnabledFlow.first()
        val includeMorphe = prefs.autoUpdateMorpheFlow.first()
        val unofficialAck = prefs.unofficialAckFlow.first()
        val useShizuku = prefs.useShizukuFlow.first()
        val shizukuAuthorized = useShizuku && ShizukuInstaller.hasPermission()

        val installedPkgs = DeviceScannerEngine.getInstalledPackagesMap(applicationContext)
        if (installedPkgs.isEmpty()) return Result.success()

        var cached = repo.observeAllApps().first()
        if (cached.isEmpty()) {
            runCatching { repo.syncCatalogData(fullCatalog = true) }
            cached = repo.observeAllApps().first()
        }
        val hasSelf = cached.any { it.packageName == CatalogRepository.FORKIX_PACKAGE }
        val apps = if (hasSelf) {
            cached
        } else {
            cached + repo.selfStoreFallbackItem()
        }
        val matchingIds = apps.filter { it.packageName in installedPkgs }.map { it.id }
        if (matchingIds.isEmpty()) return Result.success()

        val versions = repo.checkLatestVersions(matchingIds)
        val satisfied = prefs.getSatisfiedUpdates()
        val matches = DeviceScannerEngine.matchInstalledCatalogApps(
            context = applicationContext,
            catalogApps = apps,
            latestVersions = versions,
            satisfiedUpdates = satisfied,
        )
        val pendingUpdates = matches.filter { it.hasUpdate && !it.isPendingBuild }
        if (pendingUpdates.isEmpty()) return Result.success()

        if (!autoUpdates) {
            postAvailableUpdatesNotification(pendingUpdates.size)
            return Result.success()
        }

        runCatching { setForeground(createForegroundInfo("Buscando actualizaciones…")) }

        val downloader = ApkDownloadManager(applicationContext, repo).apply {
            this.useShizuku = shizukuAuthorized
        }

        var silentCount = 0
        var notifiedCount = 0
        var skippedCount = 0
        var processed = 0

        for (match in pendingUpdates) {
            if (isStopped) break
            if (processed >= MAX_AUTO_UPDATES_PER_RUN) break
            val app = match.app
            if (!AutoUpdatePolicy.shouldAutoProcess(app, includeMorphe, unofficialAck)) {
                skippedCount++
                continue
            }

            runCatching {
                setForeground(createForegroundInfo("Descargando ${app.name.removeSuffix("*")}…"))
            }

            processed++
            val downloaded = downloader.downloadApkAwait(
                app = app,
                expectedVersion = match.latestVersion,
            )
            val apk = downloaded.getOrNull()
            if (apk == null || !apk.exists()) {
                notifiedCount++
                continue
            }

            val installedByStore = AppInstallManager.isInstalledByThisStore(
                applicationContext,
                app.packageName,
            )
            val decision = AutoUpdatePolicy.decideInstall(
                app = app,
                sdkInt = Build.VERSION.SDK_INT,
                shizukuAuthorized = shizukuAuthorized,
                installedByThisStore = installedByStore,
                unofficialAck = unofficialAck,
                includeMorphe = includeMorphe,
            )

            when (decision) {
                AutoInstallDecision.SKIP -> skippedCount++
                AutoInstallDecision.NOTIFY_TAP_TO_INSTALL -> {
                    postTapToInstallNotification(app.id, app.name.removeSuffix("*"), apk)
                    notifiedCount++
                }
                AutoInstallDecision.SILENT_SHIZUKU,
                AutoInstallDecision.SILENT_PACKAGE_INSTALLER,
                -> {
                    val outcome = installSilentlyAndAwait(
                        apk = apk,
                        packageName = app.packageName,
                        appId = app.id,
                        appName = app.name.removeSuffix("*"),
                        useShizuku = decision == AutoInstallDecision.SILENT_SHIZUKU,
                    )
                    if (outcome is InstallEvent.Success) {
                        silentCount++
                        downloader.findCachedApk(app.id)?.let { cachedApk ->
                            runCatching { cachedApk.delete() }
                        }
                    } else {
                        postTapToInstallNotification(app.id, app.name.removeSuffix("*"), apk)
                        notifiedCount++
                    }
                }
            }
        }

        if (silentCount > 0) {
            postSilentSummaryNotification(silentCount)
        }
        if (skippedCount > 0 && notifiedCount == 0 && silentCount == 0) {
            postAvailableUpdatesNotification(pendingUpdates.size)
        } else if (skippedCount > 0) {
            postAvailableUpdatesNotification(skippedCount)
        }

        return Result.success()
    }

    private suspend fun installSilentlyAndAwait(
        apk: File,
        packageName: String,
        appId: String,
        appName: String,
        useShizuku: Boolean,
    ): InstallEvent = coroutineScope {
        val eventDeferred = async(start = CoroutineStart.UNDISPATCHED) {
            InstallEvents.events.first { ev ->
                (ev.appId.isNotBlank() && ev.appId == appId) ||
                    (packageName.isNotBlank() && ev.packageName == packageName)
            }
        }
        val started = AppInstallManager.installApk(
            context = applicationContext,
            apkFile = apk,
            expectedPackage = packageName,
            useShizuku = useShizuku,
            appId = appId,
            appName = appName,
            preferSystemUi = false,
            suppressUserPrompt = true,
        )
        if (started.isFailure) {
            eventDeferred.cancel()
            return@coroutineScope InstallEvent.Failure(
                packageName = packageName,
                message = started.exceptionOrNull()?.message ?: "No se pudo iniciar la instalación",
                appId = appId,
            )
        }
        withTimeoutOrNull(INSTALL_WAIT_MS) { eventDeferred.await() }
            ?: InstallEvent.PendingUserAction(packageName = packageName, appId = appId).also {
                eventDeferred.cancel()
            }
    }

    private suspend fun checkAndNotifySelfUpdate(
        repo: CatalogRepository,
        prefs: UserPreferences,
    ) {
        val info = runCatching { repo.fetchSelfUpdateReleaseInfo() }.getOrNull() ?: return
        val lastNotified = prefs.getLastNotifiedSelfUpdateVersion()
        if (!SelfUpdateSupport.shouldNotify(info.versionTag, BuildConfig.VERSION_NAME, lastNotified)) {
            return
        }
        postSelfUpdateNotification(info.version, info.releaseNotes)
        prefs.markSelfUpdateNotified(info.version)
    }

    private fun postSelfUpdateNotification(version: String, releaseNotes: String) {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureSelfUpdateChannel(nm)
        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_SELF_UPDATE, true)
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val contentIntent = PendingIntent.getActivity(applicationContext, NOTIFY_SELF_UPDATE, launchIntent, piFlags)
        val summary = SelfUpdateSupport.notificationSummary(releaseNotes)
        val bigText = SelfUpdateSupport.notificationBigText(releaseNotes)
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_SELF_UPDATE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(SelfUpdateSupport.notificationTitle(version))
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        nm.notify(NOTIFY_SELF_UPDATE, notif)
    }

    private fun postAvailableUpdatesNotification(count: Int) {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureUpdatesChannel(nm)
        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val contentIntent = PendingIntent.getActivity(applicationContext, 1042, launchIntent, piFlags)
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("FORKIX: actualizaciones listas")
            .setContentText(AutoUpdatePolicy.availableUpdatesMessage(count))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIFY_AVAILABLE, notif)
    }

    private fun postSilentSummaryNotification(count: Int) {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureUpdatesChannel(nm)
        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentIntent = PendingIntent.getActivity(applicationContext, NOTIFY_SILENT, launchIntent, piFlags)
        val message = AutoUpdatePolicy.silentUpdatedMessage(count)
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(message)
            .setContentText("Las apps se instalaron sin abrir FORKIX.")
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        nm.notify(NOTIFY_SILENT, notif)
    }

    private fun postTapToInstallNotification(appId: String, appName: String, apk: File) {
        DownloadForegroundService.ensureChannels(applicationContext)
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notifId = 4100 + (appId.hashCode() and 0x0FFF)
        val installIntent = Intent(applicationContext, AutoUpdateInstallReceiver::class.java).apply {
            action = AutoUpdateInstallReceiver.ACTION_INSTALL_CACHED
            putExtra(AutoUpdateInstallReceiver.EXTRA_APK_PATH, apk.absolutePath)
            putExtra(AutoUpdateInstallReceiver.EXTRA_APP_ID, appId)
            putExtra(AutoUpdateInstallReceiver.EXTRA_APP_NAME, appName)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pending = PendingIntent.getBroadcast(applicationContext, notifId, installIntent, flags)
        val notification = NotificationCompat.Builder(applicationContext, DownloadForegroundService.CHANNEL_INSTALLS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Actualización lista · Toca para instalar")
            .setContentText(appName)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .addAction(0, "Instalar", pending)
            .build()
        runCatching { nm.notify(notifId, notification) }
    }

    private fun createForegroundInfo(text: String): ForegroundInfo {
        DownloadForegroundService.ensureChannels(applicationContext)
        val notification = NotificationCompat.Builder(applicationContext, DownloadForegroundService.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("FORKIX actualiza en segundo plano")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                FOREGROUND_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(FOREGROUND_ID, notification)
        }
    }

    private fun ensureUpdatesChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_UPDATES,
                "Actualizaciones de FORKIX",
                NotificationManager.IMPORTANCE_LOW,
            )
            nm.createNotificationChannel(ch)
        }
    }

    private fun ensureSelfUpdateChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_SELF_UPDATE,
                "Nueva versión de FORKIX",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Avisa cuando hay una versión nueva de FORKIX para actualizar desde la app."
            }
            nm.createNotificationChannel(ch)
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "forkix_daily_update_check"
        private const val LEGACY_WORK_NAME = "handset_daily_update_check"
        private const val CHANNEL_UPDATES = "forkix_updates"
        private const val CHANNEL_SELF_UPDATE = "forkix_self_update"
        private const val NOTIFY_AVAILABLE = 1042
        private const val NOTIFY_SILENT = 1043
        private const val FOREGROUND_ID = 1044
        private const val NOTIFY_SELF_UPDATE = 1045
        private const val INSTALL_WAIT_MS = 90_000L
        private const val MAX_AUTO_UPDATES_PER_RUN = 12

        suspend fun scheduleFromPreferences(context: Context, replace: Boolean) {
            val prefs = UserPreferences(context)
            val wifiOnly = prefs.autoUpdatesWifiOnlyFlow.first()
            scheduleDaily(context, wifiOnly = wifiOnly, replace = replace)
        }

        fun scheduleDaily(
            context: Context,
            wifiOnly: Boolean = true,
            replace: Boolean = false,
        ) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(1, TimeUnit.DAYS)
                .setConstraints(constraints)
                .build()

            val wm = WorkManager.getInstance(context)
            wm.cancelUniqueWork(LEGACY_WORK_NAME)
            wm.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
