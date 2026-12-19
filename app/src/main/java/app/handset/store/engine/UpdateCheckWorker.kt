package app.handset.store.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.handset.store.data.local.HandsetDatabase
import app.handset.store.data.repo.CatalogRepository
import java.util.concurrent.TimeUnit

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = HandsetDatabase.get(applicationContext)
        val repo = CatalogRepository(applicationContext, db.dao())
        val installedPkgs = DeviceScannerEngine.getInstalledPackagesMap(applicationContext)
        if (installedPkgs.isEmpty()) return Result.success()

        val cached = db.dao().getCachedApps()
        val hasSelf = cached.any { it.packageName == CatalogRepository.HANDSET_STORE_PACKAGE }
        val matchingIds = buildList {
            addAll(cached.filter { it.packageName in installedPkgs }.map { it.id })
            if (!hasSelf && CatalogRepository.HANDSET_STORE_PACKAGE in installedPkgs) {
                add(CatalogRepository.HANDSET_STORE_APP_ID)
            }
        }
        if (matchingIds.isEmpty()) return Result.success()

        val versions = repo.checkLatestVersions(matchingIds)
        val installedSelfVer = installedPkgs[CatalogRepository.HANDSET_STORE_PACKAGE]
        val selfHasUpdate = if (!hasSelf && installedSelfVer != null) {
            val latestSelf = versions[CatalogRepository.HANDSET_STORE_APP_ID].orEmpty()
            DeviceScannerEngine.computeUpdateState(latestSelf, installedSelfVer).first
        } else {
            false
        }
        val updatesCount = cached.count { row ->
            val inst = installedPkgs[row.packageName] ?: return@count false
            val latest = versions[row.id] ?: return@count false
            DeviceScannerEngine.computeUpdateState(latest, inst).first
        } + (if (selfHasUpdate) 1 else 0)

        if (updatesCount > 0) {
            postNotification(updatesCount)
        }
        return Result.success()
    }

    private fun postNotification(count: Int) {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channelId = "handset_updates"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "App Updates", NotificationManager.IMPORTANCE_LOW)
            nm.createNotificationChannel(ch)
        }
        val notif = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("handset. updates ready")
            .setContentText("$count open-source app updates available.")
            .setAutoCancel(true)
            .build()
        nm.notify(1042, notif)
    }

    companion object {
        fun scheduleDaily(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(1, TimeUnit.DAYS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "handset_daily_update_check",
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
