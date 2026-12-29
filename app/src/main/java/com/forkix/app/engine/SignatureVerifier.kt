package com.forkix.app.engine

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File
import java.security.MessageDigest

object SignatureVerifier {

    data class VerificationResult(
        val actualSha256: String,
        val matchesExpected: Boolean,
        val hasExpectedPin: Boolean,
        val certSha256s: List<String> = emptyList(),
    )

    data class ApkCerts(
        val currentSha256: List<String>,
        val historySha256: List<String>,
    ) {
        val primarySha256: String get() = currentSha256.firstOrNull().orEmpty()
        val allSha256: List<String> get() = (currentSha256 + historySha256).distinct()
    }

    fun extractApkCerts(context: Context, apkFile: File): ApkCerts? {
        return runCatching {
            val pkgInfo = readArchive(context, apkFile) ?: return@runCatching null
            certsFromPackageInfo(pkgInfo)
        }.getOrNull()
    }

    fun extractApkSha256(context: Context, apkFile: File): String? =
        extractApkCerts(context, apkFile)?.primarySha256?.ifBlank { null }

    fun verify(context: Context, apkFile: File, expectedFingerprint: String): VerificationResult {
        val certs = extractApkCerts(context, apkFile)
        val actualList = certs?.allSha256.orEmpty()
        val actual = actualList.firstOrNull() ?: "UNREADABLE"
        val cleanExpected = expectedFingerprint.trim()
        if (cleanExpected.isBlank()) {
            return VerificationResult(
                actualSha256 = actual,
                matchesExpected = true,
                hasExpectedPin = false,
                certSha256s = actualList,
            )
        }
        val matches = actualList.isNotEmpty() && SigningCertMatch.pinMatches(actualList, cleanExpected)
        return VerificationResult(
            actualSha256 = actual,
            matchesExpected = matches,
            hasExpectedPin = true,
            certSha256s = actualList,
        )
    }

    internal fun readArchive(context: Context, apkFile: File): PackageInfo? {
        val pm = context.packageManager
        val flags = signingFlags()
        val pkgInfo: PackageInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        }
        pkgInfo?.applicationInfo?.apply {
            sourceDir = apkFile.absolutePath
            publicSourceDir = apkFile.absolutePath
        }
        return pkgInfo
    }

    internal fun signingFlags(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES or
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
    }

    internal fun certsFromPackageInfo(pkgInfo: PackageInfo): ApkCerts {
        val current = mutableListOf<String>()
        val history = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo
            signingInfo?.apkContentsSigners?.forEach { sig ->
                sha256Of(sig)?.let(current::add)
            }
            if (signingInfo != null && !signingInfo.hasMultipleSigners()) {
                signingInfo.signingCertificateHistory?.forEach { sig ->
                    sha256Of(sig)?.let(history::add)
                }
            }
        }
        if (current.isEmpty()) {
            @Suppress("DEPRECATION")
            pkgInfo.signatures?.forEach { sig ->
                sha256Of(sig)?.let(current::add)
            }
        }
        return ApkCerts(currentSha256 = current.distinct(), historySha256 = history.distinct())
    }

    internal fun sha256Of(signature: Signature): String? {
        val bytes = signature.toByteArray() ?: return null
        return sha256Hex(bytes)
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
