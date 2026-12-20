package app.handset.store.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.handset.store.MainActivity
import app.handset.store.data.local.HandsetDatabase
import app.handset.store.data.local.UserPreferences
import app.handset.store.data.repo.CatalogRepository
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = HandsetDatabase.get(applicationContext)
        val repo = CatalogRepository(applicationContext, db.dao())
        val prefs = UserPreferences(applicationContext)
        val installedPkgs = DeviceScannerEngine.getInstalledPackagesMap(applicationContext)
        if (installedPkgs.isEmpty()) return Result.success()

        val cached = repo.observeAllApps().first()
        val hasSelf = cached.any { it.packageName == CatalogRepository.HANDSET_STORE_PACKAGE }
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
        val updatesCount = matches.count { it.hasUpdate && !it.isPendingBuild }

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
        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val contentIntent = PendingIntent.getActivity(applicationContext, 1042, launchIntent, piFlags)
        val notif = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("handset. updates ready")
            .setContentText("$count app update${if (count == 1) "" else "s"} ready to install.")
            .setContentIntent(contentIntent)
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
