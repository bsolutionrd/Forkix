package com.forkix.app.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.forkix.app.MainActivity
import com.forkix.app.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Event bus allowing notification actions (e.g., "Stop") to control active downloads.
 */
object DownloadServiceControlBus {
    private val _stopAll = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val stopAll: SharedFlow<Unit> = _stopAll.asSharedFlow()

    fun emitStopAll() {
        _stopAll.tryEmit(Unit)
    }
}

/**
 * Keeps APK downloads alive cleanly when the user switches to other apps,
 * and posts ready-to-install notifications when downloads complete.
 */
class DownloadForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels(this)
        when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                isServiceForeground = false
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CANCEL_ALL_FROM_NOTIF -> {
                isServiceForeground = false
                DownloadServiceControlBus.emitStopAll()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Descargando APK…" }
        val subtitle = intent?.getStringExtra(EXTRA_SUBTITLE).orEmpty().ifBlank { "Trabajando en segundo plano" }
        val progressPct = intent?.getIntExtra(EXTRA_PROGRESS_PCT, -1) ?: -1
        val notification = buildProgressNotification(this, title, subtitle, progressPct)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFY_ID_PROGRESS,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIFY_ID_PROGRESS, notification)
        }
        isServiceForeground = true
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isServiceForeground = false
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun stopForegroundCompat() {
        isServiceForeground = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            stopForeground(true)
        }
    }

    companion object {
        const val CHANNEL_DOWNLOADS = "forkix_downloads"
        const val CHANNEL_INSTALLS = "forkix_installs"
        const val NOTIFY_ID_PROGRESS = 4011

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_SUBTITLE = "extra_subtitle"
        const val EXTRA_PROGRESS_PCT = "extra_progress_pct"
        const val EXTRA_INSTALL_APP_ID = "forkix_install_app_id"
        const val EXTRA_INSTALL_APK_PATH = "forkix_install_apk_path"

        private const val ACTION_UPDATE = "com.forkix.app.action.DOWNLOAD_UPDATE"
        private const val ACTION_STOP_SERVICE = "com.forkix.app.action.DOWNLOAD_STOP"
        private const val ACTION_CANCEL_ALL_FROM_NOTIF = "com.forkix.app.action.DOWNLOAD_CANCEL_ALL"

        @Volatile
        private var isServiceForeground: Boolean = false

        fun ensureChannels(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.deleteNotificationChannel("hand" + "set_downloads")
                nm.deleteNotificationChannel("hand" + "set_installs")
            }
            if (nm.getNotificationChannel(CHANNEL_DOWNLOADS) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_DOWNLOADS,
                        "Descargas de apps",
                        NotificationManager.IMPORTANCE_LOW,
                    ).apply {
                        description = "Progreso de descarga de APK en segundo plano"
                        setShowBadge(false)
                    },
                )
            }
            if (nm.getNotificationChannel(CHANNEL_INSTALLS) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_INSTALLS,
                        "Lista para instalar",
                        NotificationManager.IMPORTANCE_HIGH,
                    ).apply {
                        description = "Avisos cuando un APK descargado está listo para instalar"
                    },
                )
            }
        }

        fun updateProgress(
            context: Context,
            appName: String,
            downloadedBytes: Long,
            totalBytes: Long,
            activeCount: Int,
            bytesPerSecond: Long = 0L,
            etaSeconds: Long = -1L,
        ) {
            ensureChannels(context)
            val pct = if (totalBytes > 0L) {
                ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
            } else {
                -1
            }
            val title = if (activeCount > 1) {
                "Descargando $appName (+${activeCount - 1} en cola)"
            } else {
                "Descargando $appName"
            }
            val speed = ApkHttpDownloader.formatSpeed(bytesPerSecond)
            val eta = ApkHttpDownloader.formatEta(etaSeconds)
            val subtitle = when {
                pct >= 0 && totalBytes > 0L -> {
                    val doneMb = downloadedBytes / (1024f * 1024f)
                    val totalMb = totalBytes / (1024f * 1024f)
                    buildString {
                        append(String.format(java.util.Locale.US, "%d%% · %.1f / %.1f MB", pct, doneMb, totalMb))
                        if (speed.isNotBlank()) append(" · ").append(speed)
                        if (eta.isNotBlank()) append(" · ").append(eta)
                    }
                }
                downloadedBytes > 0L -> String.format(java.util.Locale.US, "%.1f MB descargados", downloadedBytes / (1024f * 1024f))
                else -> "Buscando la versión…"
            }
            if (isServiceForeground) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                runCatching { nm.notify(NOTIFY_ID_PROGRESS, buildProgressNotification(context, title, subtitle, pct)) }
                return
            }
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_PROGRESS_PCT, pct)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            isServiceForeground = false
            runCatching {
                context.stopService(Intent(context, DownloadForegroundService::class.java))
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(NOTIFY_ID_PROGRESS)
        }

        fun showReadyToInstallNotification(
            context: Context,
            appId: String,
            appName: String,
            versionTag: String,
            apkPath: String = "",
            confirmIntent: Intent? = null,
        ) {
            ensureChannels(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val notifId = 4100 + (appId.hashCode() and 0x0FFF)
            val immFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

            val requestCode = InstallSessionRegistry.nextRequestCode()
            val pending = if (confirmIntent != null) {
                confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                PendingIntent.getActivity(context, requestCode, confirmIntent, immFlags)
            } else {
                val tapIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(EXTRA_INSTALL_APP_ID, appId)
                    if (apkPath.isNotBlank()) putExtra(EXTRA_INSTALL_APK_PATH, apkPath)
                    data = android.net.Uri.parse("forkix://tap-install/$appId/$requestCode")
                }
                PendingIntent.getActivity(context, requestCode, tapIntent, immFlags)
            }

            val tapLabel = InstallSessionMachine.TAP_TO_INSTALL
            val verLabel = versionTag.takeIf {
                it.isNotBlank() && !it.equals("latest", true) && it != tapLabel
            }
            val text = when {
                versionTag == tapLabel -> "$tapLabel · abre el diálogo de Android"
                verLabel != null -> "$verLabel descargada · $tapLabel"
                else -> "APK en caché · $tapLabel"
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_INSTALLS)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("$tapLabel · $appName")
                .setContentText(text)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pending)
                .addAction(0, tapLabel, pending)
                .build()

            runCatching { nm.notify(notifId, notification) }
        }

        fun clearReadyNotification(context: Context, appId: String) {
            if (appId.isBlank()) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val notifId = 4100 + (appId.hashCode() and 0x0FFF)
            nm.cancel(notifId)
        }

        private fun buildProgressNotification(
            context: Context,
            title: String,
            subtitle: String,
            progressPct: Int,
        ): Notification {
            val immFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val openAppIntent = PendingIntent.getActivity(
                context,
                NOTIFY_ID_PROGRESS,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                immFlags,
            )
            val stopIntent = PendingIntent.getService(
                context,
                NOTIFY_ID_PROGRESS + 1,
                Intent(context, DownloadForegroundService::class.java).apply {
                    action = ACTION_CANCEL_ALL_FROM_NOTIF
                },
                immFlags,
            )
            return NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openAppIntent)
                .setProgress(100, progressPct.coerceIn(0, 100), progressPct < 0)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .addAction(0, "Detener", stopIntent)
                .build()
        }
    }
}
