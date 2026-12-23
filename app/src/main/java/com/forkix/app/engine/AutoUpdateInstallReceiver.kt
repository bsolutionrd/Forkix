package com.forkix.app.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.io.File

/**
 * Abre el instalador del sistema con un APK ya descargado, sin pasar por la tienda.
 */
class AutoUpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val apkPath = intent.getStringExtra(EXTRA_APK_PATH).orEmpty()
        val appId = intent.getStringExtra(EXTRA_APP_ID).orEmpty()
        if (apkPath.isBlank()) return
        val file = File(apkPath)
        if (!file.exists() || file.length() <= 0L) return
        AppInstallManager.installWithSystemInstaller(context, file)
        if (appId.isNotBlank()) {
            DownloadForegroundService.clearReadyNotification(context, appId)
        }
    }

    companion object {
        const val ACTION_INSTALL_CACHED = "com.forkix.app.action.INSTALL_CACHED_UPDATE"
        const val EXTRA_APK_PATH = "com.forkix.app.extra.AUTO_UPDATE_APK_PATH"
        const val EXTRA_APP_ID = "com.forkix.app.extra.AUTO_UPDATE_APP_ID"
        const val EXTRA_APP_NAME = "com.forkix.app.extra.AUTO_UPDATE_APP_NAME"
    }
}
