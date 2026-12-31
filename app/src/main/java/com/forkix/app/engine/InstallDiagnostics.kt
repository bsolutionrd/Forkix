package com.forkix.app.engine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class InstallLogEntry(
    val timestampMs: Long,
    val appId: String,
    val appName: String,
    val version: String,
    val sessionId: Int,
    val status: String,
    val statusCode: Int,
    val message: String,
    val technical: String,
) {
    fun line(): String {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestampMs))
        return buildString {
            append(time)
            append(" · ").append(appName.ifBlank { appId.ifBlank { "?" } })
            if (version.isNotBlank()) append(" ").append(version)
            append(" · sesión ").append(if (sessionId >= 0) sessionId else "-")
            append(" · ").append(status)
            append(" · código ").append(statusCode)
            if (message.isNotBlank()) append(" · ").append(message)
            if (technical.isNotBlank()) append(" · ").append(technical)
        }
    }
}

/**
 * Últimas 50 instalaciones, para copiar o compartir si Android falla en silencio.
 */
object InstallDiagnostics {
    const val MAX_ENTRIES = 50
    private const val PREFS = "forkix_install_log"
    private const val KEY = "entries"

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    @Synchronized
    fun record(
        appId: String,
        appName: String,
        version: String,
        sessionId: Int,
        status: String,
        statusCode: Int,
        message: String,
        technical: String = "",
    ) {
        val context = appContext ?: return
        val next = (listOf(
            InstallLogEntry(
                timestampMs = System.currentTimeMillis(),
                appId = appId,
                appName = appName,
                version = version,
                sessionId = sessionId,
                status = status,
                statusCode = statusCode,
                message = message,
                technical = technical,
            ),
        ) + load(context)).take(MAX_ENTRIES)
        save(context, next)
    }

    @Synchronized
    fun entries(context: Context? = appContext): List<InstallLogEntry> {
        val ctx = context ?: return emptyList()
        return load(ctx)
    }

    fun exportText(context: Context? = appContext): String {
        val rows = entries(context)
        if (rows.isEmpty()) return "Registro de instalaciones vacío."
        return rows.joinToString("\n") { it.line() }
    }

    internal fun trim(entries: List<InstallLogEntry>, max: Int = MAX_ENTRIES): List<InstallLogEntry> =
        entries.take(max)

    private fun load(context: Context): List<InstallLogEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]").orEmpty()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(
                        InstallLogEntry(
                            timestampMs = obj.optLong("timestampMs"),
                            appId = obj.optString("appId"),
                            appName = obj.optString("appName"),
                            version = obj.optString("version"),
                            sessionId = obj.optInt("sessionId", -1),
                            status = obj.optString("status"),
                            statusCode = obj.optInt("statusCode"),
                            message = obj.optString("message"),
                            technical = obj.optString("technical"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun save(context: Context, entries: List<InstallLogEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("timestampMs", entry.timestampMs)
                    .put("appId", entry.appId)
                    .put("appName", entry.appName)
                    .put("version", entry.version)
                    .put("sessionId", entry.sessionId)
                    .put("status", entry.status)
                    .put("statusCode", entry.statusCode)
                    .put("message", entry.message)
                    .put("technical", entry.technical),
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, array.toString())
            .apply()
    }
}
