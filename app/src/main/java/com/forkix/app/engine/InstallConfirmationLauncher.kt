package com.forkix.app.engine

import android.app.Activity
import android.content.Context
import android.content.Intent

/**
 * Abre el diálogo de PackageInstaller desde la Activity en primer plano.
 * El BroadcastReceiver no llama startActivity: en Android 14+ ese inicio
 * se descarta y el reintento vuelve a Actualizar sin ningún mensaje.
 */
object InstallConfirmationLauncher {
    fun launchFromActivity(activity: Activity, confirmIntent: Intent): Boolean =
        runCatching {
            activity.startActivity(Intent(confirmIntent))
            true
        }.getOrDefault(false)

    fun launchFromForegroundActivity(confirmIntent: Intent): Boolean {
        val activity = InstallSessionRegistry.foregroundActivity() ?: return false
        if (!AppVisibility.inForeground) return false
        return launchFromActivity(activity, confirmIntent)
    }

    fun launchStoredOrNull(context: Context, appId: String): Boolean {
        val confirm = InstallSessionRegistry.confirmIntentFor(appId) ?: return false
        val activity = (context as? Activity) ?: InstallSessionRegistry.foregroundActivity()
        return if (activity != null) {
            launchFromActivity(activity, confirm)
        } else {
            false
        }
    }
}
