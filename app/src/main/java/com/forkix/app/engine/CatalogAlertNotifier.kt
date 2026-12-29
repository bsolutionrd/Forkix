package com.forkix.app.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.forkix.app.MainActivity
import com.forkix.app.R

/**
 * Publica avisos de catálogo, actualizaciones y nueva versión de FORKIX.
 * Usa canales con importancia alta para que se vean fuera de la app.
 */
object CatalogAlertNotifier {
    const val CHANNEL_UPDATES = "forkix_updates_alerts"
    const val CHANNEL_CATALOG = "forkix_catalog_alerts"
    const val CHANNEL_SELF_UPDATE = "forkix_self_update"

    const val NOTIFY_UPDATES = 1042
    const val NOTIFY_FEATURED = 1046
    const val NOTIFY_CATALOG = 1047
    const val NOTIFY_SELF_UPDATE = 1045

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_UPDATES,
                "Actualizaciones de apps",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Avisa cuando hay actualizaciones de apps instaladas, incluidas las parcheadas."
                enableVibration(true)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_CATALOG,
                "Novedades del catálogo",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Avisa cuando llega una app nueva al catálogo o a Apps de Perez Systems."
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SELF_UPDATE,
                "Nueva versión de FORKIX",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Avisa cuando hay una versión nueva de FORKIX para actualizar desde la app."
            },
        )
    }

    fun postUpdates(context: Context, updates: List<CatalogUpdateAlert>) {
        if (updates.isEmpty()) return
        if (!canNotify(context)) return
        ensureChannels(context)
        val title = CatalogAlertDetector.updatesNotificationTitle(updates.size)
        val text = CatalogAlertDetector.updatesNotificationText(updates)
        val intent = launchIntent(context).apply {
            putExtra(MainActivity.EXTRA_OPEN_UPDATES, true)
        }
        notify(
            context = context,
            channelId = CHANNEL_UPDATES,
            notifyId = NOTIFY_UPDATES,
            title = title,
            text = text,
            intent = intent,
            highPriority = true,
        )
    }

    fun postFeaturedApps(context: Context, apps: List<CatalogAlertApp>) {
        if (apps.isEmpty()) return
        if (!canNotify(context)) return
        ensureChannels(context)
        val title = CatalogAlertDetector.featuredNotificationTitle(apps.size)
        val text = CatalogAlertDetector.featuredNotificationText(apps)
        val intent = launchIntent(context).apply {
            putExtra(MainActivity.EXTRA_OPEN_HOME, true)
            if (apps.size == 1) {
                putExtra(MainActivity.EXTRA_OPEN_APP_ID, apps[0].id)
            }
        }
        notify(
            context = context,
            channelId = CHANNEL_CATALOG,
            notifyId = NOTIFY_FEATURED,
            title = title,
            text = text,
            intent = intent,
            highPriority = false,
        )
    }

    fun postCatalogApps(context: Context, apps: List<CatalogAlertApp>) {
        if (apps.isEmpty()) return
        if (!canNotify(context)) return
        ensureChannels(context)
        val title = CatalogAlertDetector.catalogNotificationTitle(apps.size)
        val text = CatalogAlertDetector.catalogNotificationText(apps)
        val intent = launchIntent(context).apply {
            putExtra(MainActivity.EXTRA_OPEN_HOME, true)
            if (apps.size == 1) {
                putExtra(MainActivity.EXTRA_OPEN_APP_ID, apps[0].id)
            }
        }
        notify(
            context = context,
            channelId = CHANNEL_CATALOG,
            notifyId = NOTIFY_CATALOG,
            title = title,
            text = text,
            intent = intent,
            highPriority = false,
        )
    }

    fun postPermissionPause(context: Context, appName: String, permissions: List<String>) {
        if (!canNotify(context)) return
        ensureChannels(context)
        val names = permissions.joinToString(", ") { it.substringAfterLast('.') }
        notify(
            context = context,
            channelId = CHANNEL_UPDATES,
            notifyId = 1051,
            title = "Actualización pausada: $appName",
            text = "Pide permisos sensibles nuevos: $names. Ábrela en FORKIX para revisarla.",
            intent = launchIntent(context).apply { putExtra(MainActivity.EXTRA_OPEN_UPDATES, true) },
            highPriority = true,
        )
    }

    fun postWishlistUpdate(context: Context, appName: String, appId: String) {
        if (!canNotify(context)) return
        ensureChannels(context)
        notify(
            context = context,
            channelId = CHANNEL_UPDATES,
            notifyId = 1052,
            title = "Nueva versión en Mis deseos",
            text = "$appName tiene una versión nueva.",
            intent = launchIntent(context).apply { putExtra(MainActivity.EXTRA_OPEN_APP_ID, appId) },
            highPriority = false,
        )
    }

    fun postSelfUpdate(context: Context, version: String, releaseNotes: String) {
        if (!canNotify(context)) return
        ensureChannels(context)
        val intent = launchIntent(context).apply {
            putExtra(MainActivity.EXTRA_OPEN_SELF_UPDATE, true)
        }
        val summary = SelfUpdateSupport.notificationSummary(releaseNotes)
        val bigText = SelfUpdateSupport.notificationBigText(releaseNotes)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val contentIntent = pendingActivity(context, NOTIFY_SELF_UPDATE, intent)
        val notif = NotificationCompat.Builder(context, CHANNEL_SELF_UPDATE)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setContentTitle(SelfUpdateSupport.notificationTitle(version))
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .build()
        runCatching { nm.notify(NOTIFY_SELF_UPDATE, notif) }
    }

    private fun canNotify(context: Context): Boolean =
        ForkixNotificationAccess.areSystemNotificationsEnabled(context)

    private fun notify(
        context: Context,
        channelId: String,
        notifyId: Int,
        title: String,
        text: String,
        intent: Intent,
        highPriority: Boolean,
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val contentIntent = pendingActivity(context, notifyId, intent)
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(
                if (highPriority) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT,
            )
        runCatching { nm.notify(notifyId, builder.build()) }
    }

    private fun launchIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

    private fun pendingActivity(context: Context, requestCode: Int, intent: Intent): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getActivity(context, requestCode, intent, flags)
    }
}
