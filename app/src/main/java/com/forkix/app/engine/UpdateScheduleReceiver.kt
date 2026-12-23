package com.forkix.app.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reprograma el trabajo periódico de actualizaciones tras un reinicio o al actualizar FORKIX.
 * WorkManager ya persiste el trabajo; este receptor lo vuelve a encolar de forma explícita.
 */
class UpdateScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action.orEmpty()
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != Intent.ACTION_LOCKED_BOOT_COMPLETED
        ) {
            return
        }
        val pending = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                UpdateCheckWorker.scheduleAndKickoff(appContext, replacePeriodic = true)
            } finally {
                pending.finish()
            }
        }
    }
}
