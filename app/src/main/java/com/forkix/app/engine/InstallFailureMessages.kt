package com.forkix.app.engine

/**
 * Mensajes en español para fallos de PackageInstaller.
 * Los códigos coinciden con [android.content.pm.PackageInstaller] para poder probarlos en JVM.
 */
object InstallFailureMessages {
    const val STATUS_FAILURE = 1
    const val STATUS_FAILURE_BLOCKED = 2
    const val STATUS_FAILURE_ABORTED = 3
    const val STATUS_FAILURE_INVALID = 4
    const val STATUS_FAILURE_CONFLICT = 5
    const val STATUS_FAILURE_STORAGE = 6
    const val STATUS_FAILURE_INCOMPATIBLE = 7
    const val STATUS_FAILURE_TIMEOUT = 8

    const val SIGNATURE_MISMATCH =
        "La firma de la versión nueva no coincide con la app instalada. Android no permite actualizarla encima."
    const val OTHER_SOURCE =
        "Instalada desde otra fuente. Para usar la versión de FORKIX hay que desinstalar la actual; puedes perder sus datos."
    const val DOWNGRADE =
        "La versión descargada es anterior a la instalada."
    const val STORAGE =
        "No hay suficiente espacio libre para instalar."
    const val ABORTED =
        "Instalación cancelada"
    const val BLOCKED =
        "Otra tienda es dueña de las actualizaciones de esta app. Confirma el aviso de Android para continuar."
    const val INCOMPATIBLE =
        "Este APK no es compatible con tu versión de Android o la ABI del procesador. Prueba otra ABI en Ajustes."
    const val INVALID =
        "El APK no es válido o está incompleto."
    const val GENERIC =
        "La instalación se canceló o falló."
    const val PACKAGE_MISMATCH =
        "El paquete del APK no coincide con esta ficha. No se instaló."
    const val TIMEOUT =
        "Android no confirmó la instalación a tiempo."
    const val OTHER_USER =
        "Esta app sigue instalada para otro usuario o perfil (Carpeta segura, Dual Messenger u otro perfil de Android). Desinstálala para todos los usuarios: Ajustes → Aplicaciones → la app → menú ⋮ → Desinstalar para todos los usuarios. Luego vuelve a FORKIX e instala."

    fun localize(raw: String, status: Int): String {
        val low = raw.lowercase()
        if (isPackageMismatch(raw)) {
            return PACKAGE_MISMATCH
        }
        if (low.contains("install_failed_update_incompatible") ||
            low.contains("signatures do not match") ||
            low.contains("install_failed_shared_user_incompatible") ||
            (status == STATUS_FAILURE_CONFLICT && (low.contains("signature") || low.contains("firma") || raw.isBlank()))
        ) {
            return SIGNATURE_MISMATCH
        }
        if (isOtherUserConflict(raw)) {
            return OTHER_USER
        }
        if (low.contains("install_failed_version_downgrade") || low.contains("downgrade")) {
            return DOWNGRADE
        }
        if (low.contains("install_failed_insufficient_storage") || low.contains("enospc")) {
            return STORAGE
        }
        if (low.contains("install_failed_aborted") || low.contains("user rejected") || low.contains("cancelled")) {
            return ABORTED
        }
        if (low.contains("update ownership") ||
            low.contains("installer of record") ||
            low.contains("not the update owner") ||
            status == STATUS_FAILURE_BLOCKED
        ) {
            return BLOCKED
        }
        if (raw.isNotBlank() && raw.any { it.code > 127 } && !low.contains("install_failed")) {
            return raw
        }
        return when (status) {
            STATUS_FAILURE_CONFLICT -> SIGNATURE_MISMATCH
            STATUS_FAILURE_INCOMPATIBLE -> INCOMPATIBLE
            STATUS_FAILURE_STORAGE -> STORAGE
            STATUS_FAILURE_ABORTED -> ABORTED
            STATUS_FAILURE_BLOCKED -> BLOCKED
            STATUS_FAILURE_INVALID -> INVALID
            STATUS_FAILURE_TIMEOUT -> TIMEOUT
            STATUS_FAILURE -> if (raw.isNotBlank()) "$GENERIC $raw" else GENERIC
            else -> if (raw.isNotBlank()) "$GENERIC $raw" else GENERIC
        }
    }

    fun withTechnicalDetail(spanish: String, raw: String, status: Int): String {
        val detail = buildString {
            append("código ").append(status)
            if (raw.isNotBlank()) append(" · ").append(raw)
        }
        return if (spanish.contains(detail)) spanish else "$spanish ($detail)"
    }

    fun isPackageMismatch(raw: String): Boolean {
        val low = raw.lowercase()
        return (low.contains("package name") && (low.contains("mismatch") || low.contains("does not match") || low.contains("diferente"))) ||
            low.contains("apk package") ||
            low.contains("paquete del apk") ||
            raw == PACKAGE_MISMATCH ||
            raw.startsWith("El APK descargado es ")
    }

    fun isSignatureConflict(raw: String, status: Int): Boolean {
        if (isPackageMismatch(raw)) return false
        val low = raw.lowercase()
        return status == STATUS_FAILURE_CONFLICT ||
            low.contains("install_failed_update_incompatible") ||
            low.contains("signatures do not match") ||
            low.contains("otra fuente") ||
            low.contains("firma")
    }

    fun isOtherUserConflict(raw: String): Boolean {
        val low = raw.lowercase()
        return low.contains("install_failed_already_exists") ||
            low.contains("install_failed_duplicate_package") ||
            low.contains("install_failed_user_restricted") ||
            low.contains("installed for another user") ||
            low.contains("otro usuario") ||
            low.contains("otro perfil") ||
            (low.contains("already exists") && low.contains("package"))
    }
}
