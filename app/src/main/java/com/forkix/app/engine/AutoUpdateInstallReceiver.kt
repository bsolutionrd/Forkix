package com.forkix.app.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.forkix.app.MainActivity
import java.io.File

/**
 * El toque de la notificación abre el diálogo de PackageInstaller si ya hay
 * una sesión pendiente; si no, entra a FORKIX para crear una sesión nueva.
 */
class AutoUpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val apkPath = intent.getStringExtra(EXTRA_APK_PATH).orEmpty()
        val appId = intent.getStringExtra(EXTRA_APP_ID).orEmpty()
        if (appId.isNotBlank() && InstallConfirmationLauncher.launchStoredOrNull(context, appId)) {
            DownloadForegroundService.clearReadyNotification(context, appId)
            return
        }
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (appId.isNotBlank()) {
                putExtra(DownloadForegroundService.EXTRA_INSTALL_APP_ID, appId)
            }
            if (apkPath.isNotBlank()) {
                putExtra(DownloadForegroundService.EXTRA_INSTALL_APK_PATH, apkPath)
            }
        }
        runCatching { context.startActivity(open) }
        if (apkPath.isNotBlank()) {
            val file = File(apkPath)
            if (!file.exists() || file.length() <= 0L) return
        }
    }

    companion object {
        const val ACTION_INSTALL_CACHED = "com.forkix.app.action.INSTALL_CACHED_UPDATE"
        const val EXTRA_APK_PATH = "com.forkix.app.extra.AUTO_UPDATE_APK_PATH"
        const val EXTRA_APP_ID = "com.forkix.app.extra.AUTO_UPDATE_APP_ID"
        const val EXTRA_APP_NAME = "com.forkix.app.extra.AUTO_UPDATE_APP_NAME"
    }
}
