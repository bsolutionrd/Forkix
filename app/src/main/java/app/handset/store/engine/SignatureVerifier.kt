package app.handset.store.engine

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest

object SignatureVerifier {

    data class VerificationResult(
        val actualSha256: String,
        val matchesExpected: Boolean,
        val hasExpectedPin: Boolean,
    )

    fun extractApkSha256(context: Context, apkFile: File): String? {
        return runCatching {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }
            val pkgInfo: PackageInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            }
            val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo?.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION")
                pkgInfo?.signatures?.firstOrNull()?.toByteArray()
            }
            if (certBytes == null) return@runCatching null
            val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        }.getOrNull()
    }

    fun verify(context: Context, apkFile: File, expectedFingerprint: String): VerificationResult {
        val actual = extractApkSha256(context, apkFile) ?: "UNREADABLE"
        val cleanExpected = expectedFingerprint.trim().uppercase()
        if (cleanExpected.isBlank()) {
            return VerificationResult(actualSha256 = actual, matchesExpected = true, hasExpectedPin = false)
        }
        // Prefix or full SHA-256 match
        val cleanActual = actual.replace(":", "")
        val cleanExpHex = cleanExpected.replace(":", "")
        val matches = cleanActual.startsWith(cleanExpHex) || cleanExpHex.startsWith(cleanActual)
        return VerificationResult(actualSha256 = actual, matchesExpected = matches, hasExpectedPin = true)
    }
}
