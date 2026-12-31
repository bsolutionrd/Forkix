package com.forkix.app.engine

import android.content.Context
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.forkix.app.BuildConfig
import com.forkix.app.R
import com.forkix.app.data.local.ForkixDatabase
import com.forkix.app.data.local.UserPreferences
import com.forkix.app.data.model.AbiChoice
import com.forkix.app.data.model.MorpheCatalog
import com.forkix.app.data.model.PerezSystemsApps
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

        CatalogAlertNotifier.ensureChannels(applicationContext)

        val alertsEnabled = prefs.catalogAlertsEnabledFlow.first()
        val canAlert = ForkixNotificationAccess.canPostAlerts(applicationContext, alertsEnabled)
        val inForeground = AppVisibility.inForeground

        checkAndNotifySelfUpdate(repo, prefs, canAlert && !inForeground)

        runCatching { repo.syncCatalogData(fullCatalog = true) }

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

        val catalogSnapshot = apps
            .filter { it.cartridgeName == null && it.id.isNotBlank() }
            .map { item ->
                CatalogAlertApp(
                    id = item.id,
                    name = item.name,
                    featuredPerez = PerezSystemsApps.isFeatured(item.id),
                )
            }
        val memory = prefs.getCatalogAlertMemory()
        val newApps = CatalogAlertDetector.detectNewApps(memory, catalogSnapshot)
        if (canAlert && !inForeground) {
            CatalogAlertNotifier.postFeaturedApps(applicationContext, newApps.featured)
            CatalogAlertNotifier.postCatalogApps(applicationContext, newApps.catalog)
        }

        val installedPkgs = DeviceScannerEngine.getInstalledPackagesMap(applicationContext)
        val matchingIds = apps.filter { app ->
            InstalledCatalogLookup.candidatePackages(app).any { it in installedPkgs }
        }.map { it.id }
        val versions = if (matchingIds.isEmpty()) {
            emptyMap()
        } else {
            repo.checkLatestVersions(matchingIds)
        }
        val satisfied = prefs.getSatisfiedUpdates()
        val matches = if (installedPkgs.isEmpty()) {
            emptyList()
        } else {
            DeviceScannerEngine.matchInstalledCatalogApps(
                context = applicationContext,
                catalogApps = apps,
                latestVersions = versions,
                satisfiedUpdates = satisfied,
            )
        }
        val ignoreRules = prefs.getUpdateRules()
        val pendingMatches = UpdateIgnorePolicy.filterMatches(matches, ignoreRules).filter { it.hasUpdate && !it.isPendingBuild }
        val pendingAlerts = pendingMatches.map { match ->
            CatalogUpdateAlert(
                packageName = match.app.packageName,
                appId = match.app.id,
                appName = match.app.name,
                latestVersion = match.latestVersion,
                isMorphe = AutoUpdatePolicy.isMorpheOrPatched(match.app) ||
                    MorpheCatalog.isStoreMorpheFilterMatch(match.app),
            )
        }
        val freshUpdates = CatalogAlertDetector.detectFreshUpdates(memory.notifiedUpdateKeys, pendingAlerts)

        val autoUpdates = prefs.autoUpdatesEnabledFlow.first()
        val includeMorphe = prefs.autoUpdateMorpheFlow.first()
        val unofficialAck = prefs.unofficialAckFlow.first()
        val useShizuku = prefs.useShizukuFlow.first()
        val shizukuAuthorized = useShizuku && ShizukuInstaller.hasPermission()
        val wifiOnly = prefs.autoUpdatesWifiOnlyFlow.first()
        val chargingOnly = prefs.autoUpdatesChargingOnlyFlow.first()
        applicationContext.getSharedPreferences("forkix_worker_flags", Context.MODE_PRIVATE).edit()
            .putBoolean("wifi_only", wifiOnly)
            .putBoolean("charging_only", chargingOnly)
            .apply()
        val chargingOk = !chargingOnly || isCharging()
        val downloadsAllowed = autoUpdates && (!wifiOnly || !isActiveNetworkMetered()) && chargingOk

        var notifiedUpdates = emptyList<CatalogUpdateAlert>()
        if (freshUpdates.isNotEmpty() && canAlert && !inForeground) {
            CatalogAlertNotifier.postUpdates(applicationContext, freshUpdates)
            notifiedUpdates = freshUpdates
        } else if (freshUpdates.isNotEmpty() && inForeground) {
            notifiedUpdates = freshUpdates
        }

        val rememberCatalog = !memory.seeded || canAlert || inForeground
        prefs.saveCatalogAlertMemory(
            CatalogAlertMemory(
                seeded = true,
                knownCatalogIds = if (rememberCatalog) newApps.nextKnownCatalogIds else memory.knownCatalogIds,
                knownFeaturedIds = if (rememberCatalog) newApps.nextKnownFeaturedIds else memory.knownFeaturedIds,
                notifiedUpdateKeys = CatalogAlertDetector.nextNotifiedUpdateKeys(
                    previous = memory.notifiedUpdateKeys,
                    currentUpdates = pendingAlerts,
                    newlyNotified = notifiedUpdates,
                ),
            ),
        )

        runCatching {
            val wishes = db.dao().getBookmarks().map { it.appId }.toSet()
            pendingMatches.filter { it.app.id in wishes }.forEach { match ->
                CatalogAlertNotifier.postWishlistUpdate(
                    applicationContext,
                    match.app.name.removeSuffix("*"),
                    match.app.id,
                )
            }
        }

        if (pendingMatches.isEmpty() || !downloadsAllowed) {
            return Result.success()
        }

        runCatching { setForeground(createForegroundInfo("Buscando actualizaciones…")) }

        val downloader = ApkDownloadManager(applicationContext, repo).apply {
            this.useShizuku = shizukuAuthorized
            this.maxConcurrentDownloads = prefs.maxConcurrentDownloadsFlow.first()
        }

        var silentCount = 0
        var notifiedCount = 0
        var skippedCount = 0
        var processed = 0

        for (match in pendingMatches) {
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
            val incomingPerms = InstalledAppInspector.catalogPermissions(applicationContext, apk)
            val installedPerms = InstalledAppInspector.installedPermissions(applicationContext, app.packageName)
            val permDiff = PermissionDiff.compare(installedPerms, incomingPerms)
            if (permDiff.hasNewSensitive) {
                CatalogAlertNotifier.postPermissionPause(applicationContext, app.name.removeSuffix("*"), permDiff.newSensitive)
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
                        // La sesión automática que pidió confirmación no debe quedar viva:
                        // el toque del usuario crea una sesión nueva y abre el diálogo.
                        InstallSessionRegistry.abandonPrevious(applicationContext, app.packageName, app.id)
                        postTapToInstallNotification(app.id, app.name.removeSuffix("*"), apk)
                        notifiedCount++
                    }
                }
            }
        }

        if (silentCount > 0) {
            postSilentSummaryNotification(silentCount)
        }
        if (skippedCount > 0 && notifiedCount == 0 && silentCount == 0 && freshUpdates.isEmpty()) {
            if (canAlert && !inForeground) {
                CatalogAlertNotifier.postUpdates(applicationContext, pendingAlerts)
            }
        }

        return Result.success()
    }

    private fun isActiveNetworkMetered(): Boolean {
        val cm = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        return cm.isActiveNetworkMetered
    }

    private fun isCharging(): Boolean {
        val intent = applicationContext.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        val status = intent?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == android.os.BatteryManager.BATTERY_STATUS_CHARGING ||
            status == android.os.BatteryManager.BATTERY_STATUS_FULL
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
            userInitiated = false,
            autoUpdate = true,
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
        canAlert: Boolean,
    ) {
        val info = runCatching { repo.fetchSelfUpdateReleaseInfo() }.getOrNull() ?: return
        val lastNotified = prefs.getLastNotifiedSelfUpdateVersion()
        if (!SelfUpdateSupport.shouldNotify(info.versionTag, BuildConfig.VERSION_NAME, lastNotified)) {
            return
        }
        if (canAlert) {
            CatalogAlertNotifier.postSelfUpdate(applicationContext, info.version, info.releaseNotes)
            prefs.markSelfUpdateNotified(info.version)
        } else if (AppVisibility.inForeground) {
            prefs.markSelfUpdateNotified(info.version)
        }
    }

    private fun postSilentSummaryNotification(count: Int) {
        if (!ForkixNotificationAccess.areSystemNotificationsEnabled(applicationContext)) return
        DownloadForegroundService.ensureChannels(applicationContext)
        CatalogAlertNotifier.ensureChannels(applicationContext)
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
            ?: return
        val launchIntent = android.content.Intent(applicationContext, com.forkix.app.MainActivity::class.java).apply {
            flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(com.forkix.app.MainActivity.EXTRA_OPEN_UPDATES, true)
        }
        val piFlags = android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        val contentIntent = android.app.PendingIntent.getActivity(
            applicationContext,
            NOTIFY_SILENT,
            launchIntent,
            piFlags,
        )
        val message = AutoUpdatePolicy.silentUpdatedMessage(count)
        val notif = NotificationCompat.Builder(applicationContext, CatalogAlertNotifier.CHANNEL_UPDATES)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setContentTitle(message)
            .setContentText("Las apps se instalaron sin abrir FORKIX.")
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        nm.notify(NOTIFY_SILENT, notif)
    }

    private fun postTapToInstallNotification(appId: String, appName: String, apk: File) {
        if (!ForkixNotificationAccess.areSystemNotificationsEnabled(applicationContext)) return
        DownloadForegroundService.ensureChannels(applicationContext)
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
            ?: return
        val notifId = 4100 + (appId.hashCode() and 0x0FFF)
        val requestCode = InstallSessionRegistry.nextRequestCode()
        val flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        val open = android.content.Intent(applicationContext, com.forkix.app.MainActivity::class.java).apply {
            this.flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(DownloadForegroundService.EXTRA_INSTALL_APP_ID, appId)
            putExtra(DownloadForegroundService.EXTRA_INSTALL_APK_PATH, apk.absolutePath)
            data = android.net.Uri.parse("forkix://tap-install/$appId/$requestCode")
        }
        val pending = android.app.PendingIntent.getActivity(applicationContext, requestCode, open, flags)
        val notification = NotificationCompat.Builder(applicationContext, DownloadForegroundService.CHANNEL_INSTALLS)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setContentTitle("Toca para instalar · $appName")
            .setContentText(appName)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .addAction(0, "Toca para instalar", pending)
            .build()
        runCatching { nm.notify(notifId, notification) }
    }

    private fun createForegroundInfo(text: String): ForegroundInfo {
        DownloadForegroundService.ensureChannels(applicationContext)
        val notification = NotificationCompat.Builder(applicationContext, DownloadForegroundService.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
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

    companion object {
        const val UNIQUE_WORK_NAME = "forkix_daily_update_check"
        const val IMMEDIATE_WORK_NAME = "forkix_update_check_now"
        private val LEGACY_WORK_NAME = "hand" + "set_daily_update_check"
        private const val NOTIFY_SILENT = 1043
        private const val FOREGROUND_ID = 1044
        private const val INSTALL_WAIT_MS = 90_000L
        private const val MAX_AUTO_UPDATES_PER_RUN = 12
        const val CHECK_INTERVAL_HOURS = 6L

        suspend fun scheduleFromPreferences(context: Context, replace: Boolean) {
            schedulePeriodic(context, replace = replace)
        }

        fun schedulePeriodic(
            context: Context,
            replace: Boolean = false,
        ) {
            val constraints = constraintsFromPrefs(context)

            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(CHECK_INTERVAL_HOURS, TimeUnit.HOURS)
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

        fun enqueueImmediateCheck(context: Context) {
            val constraints = constraintsFromPrefs(context)
            val request = OneTimeWorkRequestBuilder<UpdateCheckWorker>()
                .setConstraints(constraints)
                .setInitialDelay(20, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request,
            )
        }

        fun scheduleAndKickoff(context: Context, replacePeriodic: Boolean) {
            schedulePeriodic(context, replace = replacePeriodic)
            enqueueImmediateCheck(context)
        }

        private fun constraintsFromPrefs(context: Context): Constraints {
            val prefs = context.getSharedPreferences("forkix_worker_flags", Context.MODE_PRIVATE)
            // DataStore is async; WorkManager constraints are refined again inside doWork.
            val wifiOnly = prefs.getBoolean("wifi_only", true)
            val chargingOnly = prefs.getBoolean("charging_only", false)
            return Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresCharging(chargingOnly)
                .build()
        }
    }
}
