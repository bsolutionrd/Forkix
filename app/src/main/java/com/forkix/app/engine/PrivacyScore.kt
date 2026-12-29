package com.forkix.app.engine

/**
 * Puntaje de privacidad A–F a partir de rastreadores y permisos sensibles.
 * Lógica pura, probable en JVM.
 */
object PrivacyScore {

    enum class Grade { A, B, C, D, E, F }

    data class Result(
        val grade: Grade,
        val score: Int,
        val trackerCount: Int,
        val sensitivePermissionCount: Int,
        val reasons: List<String>,
    ) {
        val label: String get() = grade.name
    }

    val SENSITIVE_PERMISSIONS: Set<String> = setOf(
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.ACCESS_COARSE_LOCATION",
        "android.permission.ACCESS_BACKGROUND_LOCATION",
        "android.permission.CAMERA",
        "android.permission.RECORD_AUDIO",
        "android.permission.READ_CONTACTS",
        "android.permission.WRITE_CONTACTS",
        "android.permission.READ_SMS",
        "android.permission.SEND_SMS",
        "android.permission.RECEIVE_SMS",
        "android.permission.READ_CALL_LOG",
        "android.permission.WRITE_CALL_LOG",
        "android.permission.READ_PHONE_STATE",
        "android.permission.CALL_PHONE",
        "android.permission.READ_CALENDAR",
        "android.permission.WRITE_CALENDAR",
        "android.permission.BODY_SENSORS",
        "android.permission.ACTIVITY_RECOGNITION",
        "android.permission.READ_EXTERNAL_STORAGE",
        "android.permission.WRITE_EXTERNAL_STORAGE",
        "android.permission.MANAGE_EXTERNAL_STORAGE",
        "android.permission.SYSTEM_ALERT_WINDOW",
        "android.permission.PACKAGE_USAGE_STATS",
        "android.permission.QUERY_ALL_PACKAGES",
        "android.permission.REQUEST_INSTALL_PACKAGES",
        "android.permission.BIND_ACCESSIBILITY_SERVICE",
        "android.permission.BIND_DEVICE_ADMIN",
        "android.permission.GET_ACCOUNTS",
        "android.permission.PROCESS_OUTGOING_CALLS",
    )

    fun evaluate(
        trackerCount: Int,
        permissions: Collection<String>,
    ): Result {
        val sensitive = permissions
            .map { it.trim() }
            .filter { it in SENSITIVE_PERMISSIONS }
            .distinct()
        val trackers = trackerCount.coerceAtLeast(0)
        var score = 100
        score -= trackers * 12
        score -= sensitive.size * 6
        if (sensitive.any { it.contains("BACKGROUND_LOCATION") }) score -= 8
        if (sensitive.any { it.contains("READ_SMS") || it.contains("READ_CALL_LOG") }) score -= 6
        score = score.coerceIn(0, 100)

        val grade = when {
            score >= 90 -> Grade.A
            score >= 80 -> Grade.B
            score >= 65 -> Grade.C
            score >= 50 -> Grade.D
            score >= 35 -> Grade.E
            else -> Grade.F
        }

        val reasons = buildList {
            if (trackers == 0) add("No se detectaron rastreadores conocidos.")
            else add("Se detectaron $trackers rastreadores.")
            if (sensitive.isEmpty()) add("No pide permisos sensibles.")
            else add("Pide ${sensitive.size} permisos sensibles.")
            add("Puntaje interno: $score / 100.")
        }
        return Result(
            grade = grade,
            score = score,
            trackerCount = trackers,
            sensitivePermissionCount = sensitive.size,
            reasons = reasons,
        )
    }

    fun explanation(result: Result): String = buildString {
        append("Privacidad ${result.label}. ")
        append(result.reasons.joinToString(" "))
        append(" El puntaje baja con cada rastreador y cada permiso sensible (ubicación, cámara, micrófono, contactos, SMS, etc.).")
    }
}
