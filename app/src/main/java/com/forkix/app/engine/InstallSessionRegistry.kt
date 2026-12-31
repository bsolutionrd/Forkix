package com.forkix.app.engine

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Guarda el intento vivo por sessionId. El callback de PackageInstaller en
 * Samsung puede perder extras propios; el sessionId del sistema sí llega.
 */
object InstallSessionRegistry {
    data class Record(
        val snapshot: InstallAttemptSnapshot,
        val appName: String,
        val confirmIntent: Intent? = null,
    )

    private val bySession = ConcurrentHashMap<Int, Record>()
    private val byAppId = ConcurrentHashMap<String, Int>()
    private val tokens = AtomicLong(0L)
    private val requestCodes = AtomicInteger(7100)
    private val mainActivity = WeakReferenceHolder()

    fun nextToken(): Long = tokens.incrementAndGet()

    fun nextRequestCode(): Int = requestCodes.incrementAndGet()

    fun remember(record: Record) {
        bySession[record.snapshot.sessionId] = record
        if (record.snapshot.appId.isNotBlank()) {
            byAppId[record.snapshot.appId] = record.snapshot.sessionId
        }
    }

    fun update(sessionId: Int, transform: (Record) -> Record) {
        val current = bySession[sessionId] ?: return
        remember(transform(current))
    }

    fun getBySession(sessionId: Int): Record? = bySession[sessionId]

    fun getByAppId(appId: String): Record? {
        val sessionId = byAppId[appId] ?: return null
        return bySession[sessionId]
    }

    fun getByPackage(packageName: String): Record? {
        if (packageName.isBlank()) return null
        return bySession.values.firstOrNull { it.snapshot.packageName == packageName }
    }

    fun confirmIntentFor(appId: String): Intent? = getByAppId(appId)?.confirmIntent

    fun attachActivity(activity: Activity?) {
        mainActivity.ref = WeakReference(activity)
    }

    fun foregroundActivity(): Activity? = mainActivity.ref?.get()

    fun abandonPrevious(
        context: Context,
        packageName: String,
        appId: String,
    ) {
        val installer = context.packageManager.packageInstaller
        val known = getByAppId(appId)
        if (known != null) {
            runCatching { installer.abandonSession(known.snapshot.sessionId) }
            bySession.remove(known.snapshot.sessionId)
            byAppId.remove(appId)
        }
        installer.mySessions.forEach { info ->
            val samePackage = packageName.isNotBlank() && info.appPackageName == packageName
            val sameApp = appId.isNotBlank() && bySession[info.sessionId]?.snapshot?.appId == appId
            if (samePackage || sameApp) {
                runCatching { installer.abandonSession(info.sessionId) }
                bySession.remove(info.sessionId)
            }
        }
    }

    fun callbackIntent(
        context: Context,
        sessionId: Int,
        attemptToken: Long,
        appId: String,
        appName: String,
        suppressUi: Boolean,
        userInitiated: Boolean,
        autoUpdate: Boolean,
    ): Intent = Intent(context, InstallResultReceiver::class.java).apply {
        action = "com.forkix.app.INSTALL_RESULT.$sessionId.$attemptToken"
        data = Uri.parse("forkix://install-result/$sessionId/$attemptToken")
        putExtra(AppInstallManager.EXTRA_APP_ID, appId)
        putExtra(AppInstallManager.EXTRA_APP_NAME, appName)
        putExtra(AppInstallManager.EXTRA_SUPPRESS_INSTALL_UI, suppressUi)
        putExtra(AppInstallManager.EXTRA_USER_INITIATED, userInitiated)
        putExtra(AppInstallManager.EXTRA_AUTO_UPDATE, autoUpdate)
        putExtra(AppInstallManager.EXTRA_ATTEMPT_TOKEN, attemptToken)
        putExtra(PackageInstaller.EXTRA_SESSION_ID, sessionId)
    }

    private class WeakReferenceHolder {
        @Volatile
        var ref: WeakReference<Activity>? = null
    }
}
