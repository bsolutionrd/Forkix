package com.forkix.app.engine

import java.util.Locale

/**
 * Comparación pura de certificados de firma, con soporte de rotación.
 * Android permite actualizar si el certificado actual de la APK nueva
 * está en el historial de la app instalada, o al revés.
 */
object SigningCertMatch {

    fun normalize(raw: String?): String =
        raw.orEmpty().trim().lowercase(Locale.ROOT).replace(":", "").replace(" ", "")

    fun hashesEqual(a: String?, b: String?): Boolean {
        val left = normalize(a)
        val right = normalize(b)
        return left.isNotBlank() && left == right
    }

    fun pinMatches(actualSha256: Collection<String>, expectedPin: String): Boolean {
        val pin = normalize(expectedPin)
        if (pin.isBlank()) return true
        val actual = actualSha256.map(::normalize).filter { it.isNotBlank() }
        if (actual.isEmpty()) return false
        return actual.any { hash ->
            hash == pin || hash.startsWith(pin) || pin.startsWith(hash)
        }
    }

    /**
     * Compatible para actualizar encima: hay intersección entre firmantes actuales
     * o el certificado actual de un lado aparece en el historial del otro.
     */
    fun canUpdate(
        apkCurrent: Collection<String>,
        installedCurrent: Collection<String>,
        apkHistory: Collection<String> = emptyList(),
        installedHistory: Collection<String> = emptyList(),
    ): Boolean {
        val apkNow = apkCurrent.map(::normalize).filter { it.isNotBlank() }.toSet()
        val instNow = installedCurrent.map(::normalize).filter { it.isNotBlank() }.toSet()
        if (apkNow.isEmpty() || instNow.isEmpty()) return false
        if (apkNow.any { it in instNow }) return true
        val apkHist = (apkHistory.map(::normalize) + apkNow).filter { it.isNotBlank() }.toSet()
        val instHist = (installedHistory.map(::normalize) + instNow).filter { it.isNotBlank() }.toSet()
        if (apkNow.any { it in instHist }) return true
        if (instNow.any { it in apkHist }) return true
        return false
    }
}
