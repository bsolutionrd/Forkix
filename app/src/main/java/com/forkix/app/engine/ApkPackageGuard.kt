package com.forkix.app.engine

/**
 * Comprueba que el APK descargado pertenece a la app esperada.
 * Sin dependencias de Android para poder probar el desajuste en JVM.
 */
object ApkPackageGuard {
    const val UNREADABLE =
        "No se pudo leer el paquete del APK descargado. No se instaló."

    fun packagesMatch(expected: String, actual: String): Boolean {
        val want = expected.trim()
        val got = actual.trim()
        if (want.isBlank() || got.isBlank()) return false
        return want == got
    }

    fun mismatchMessage(expected: String, actual: String): String =
        "El APK descargado es $actual, pero esta ficha espera $expected. No se instaló para no mezclar paquetes distintos."

    fun technicalDetail(
        expected: String,
        actual: String,
        versionCode: Long,
        versionName: String = "",
    ): String = buildString {
        append("expectedPackage=").append(expected.ifBlank { "?" })
        append(" apkPackage=").append(actual.ifBlank { "?" })
        append(" versionCode=").append(versionCode)
        if (versionName.isNotBlank()) {
            append(" versionName=").append(versionName)
        }
    }

    /**
     * PackageInstaller solo puede declarar el paquete real del APK.
     * Si el catálogo pide otro, no hay sesión válida.
     */
    fun sessionPackageName(expected: String, apkPackage: String): String {
        if (apkPackage.isBlank()) {
            throw IllegalStateException(UNREADABLE)
        }
        if (expected.isNotBlank() && !packagesMatch(expected, apkPackage)) {
            throw IllegalStateException(mismatchMessage(expected, apkPackage))
        }
        return apkPackage
    }
}
