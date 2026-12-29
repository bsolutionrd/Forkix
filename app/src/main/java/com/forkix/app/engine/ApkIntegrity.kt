package com.forkix.app.engine

import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * Verificación de integridad: SHA-256 del APK y coincidencia de certificado
 * con la app ya instalada, incluida la rotación de claves.
 */
object ApkIntegrity {

    data class HashCheck(
        val actualSha256: String,
        val expectedSha256: String,
        val matched: Boolean,
        val skipped: Boolean,
    )

    data class SignatureCheck(
        val apkCertSha256: String,
        val installedCertSha256: String,
        val matched: Boolean,
        val blocked: Boolean,
        val reason: String,
    )

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun normalizeHash(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(":", "").replace(" ", "")

    fun hashesMatch(actual: String, expected: String): Boolean {
        val a = normalizeHash(actual)
        val e = normalizeHash(expected)
        if (a.isBlank() || e.isBlank()) return false
        return a == e
    }

    fun verifyHash(file: File, expectedSha256: String?, knownSha256: String = ""): HashCheck {
        val actual = knownSha256.trim().ifBlank { sha256Hex(file) }
        val expected = expectedSha256.orEmpty().trim()
        if (expected.isBlank()) {
            return HashCheck(actualSha256 = actual, expectedSha256 = "", matched = true, skipped = true)
        }
        return HashCheck(
            actualSha256 = actual,
            expectedSha256 = normalizeHash(expected),
            matched = hashesMatch(actual, expected),
            skipped = false,
        )
    }

    /**
     * Parsea un SHA256SUMS.txt clásico: `<hash>  <nombre>` o `<hash> *<nombre>`.
     */
    fun hashFromSumsFile(sumsText: String, apkFileName: String): String? {
        val target = apkFileName.substringAfterLast('/').lowercase(Locale.ROOT)
        for (line in sumsText.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val parts = trimmed.split(Regex("\\s+"), limit = 2)
            if (parts.size < 2) continue
            val hash = parts[0]
            val name = parts[1].removePrefix("*").substringAfterLast('/').lowercase(Locale.ROOT)
            if (name == target && normalizeHash(hash).length >= 64) {
                return normalizeHash(hash)
            }
        }
        return null
    }

    fun verifyInstalledSignature(
        apkCertSha256: String?,
        installedCertSha256: String?,
    ): SignatureCheck = verifyInstalledSignature(
        apkCurrent = listOfNotNull(apkCertSha256?.takeIf { it.isNotBlank() }),
        installedCurrent = listOfNotNull(installedCertSha256?.takeIf { it.isNotBlank() }),
    )

    fun verifyInstalledSignature(
        apkCurrent: Collection<String>,
        installedCurrent: Collection<String>,
        apkHistory: Collection<String> = emptyList(),
        installedHistory: Collection<String> = emptyList(),
    ): SignatureCheck {
        val apk = apkCurrent.map(::normalizeHash).firstOrNull { it.isNotBlank() }.orEmpty()
        val installed = installedCurrent.map(::normalizeHash).firstOrNull { it.isNotBlank() }.orEmpty()
        if (installedCurrent.none { normalizeHash(it).isNotBlank() }) {
            return SignatureCheck(
                apkCertSha256 = apk,
                installedCertSha256 = installed,
                matched = true,
                blocked = false,
                reason = "La app no está instalada; no hay firma previa que comparar.",
            )
        }
        if (apkCurrent.none { normalizeHash(it).isNotBlank() }) {
            return SignatureCheck(
                apkCertSha256 = apk,
                installedCertSha256 = installed,
                matched = false,
                blocked = true,
                reason = "No se pudo leer el certificado del APK.",
            )
        }
        val matched = SigningCertMatch.canUpdate(
            apkCurrent = apkCurrent,
            installedCurrent = installedCurrent,
            apkHistory = apkHistory,
            installedHistory = installedHistory,
        )
        return SignatureCheck(
            apkCertSha256 = apk,
            installedCertSha256 = installed,
            matched = matched,
            blocked = !matched,
            reason = if (matched) {
                "La firma coincide con la app instalada."
            } else {
                "Instalada desde otra fuente: la firma no coincide con la versión de FORKIX."
            },
        )
    }
}
