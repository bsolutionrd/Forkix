package com.forkix.app

import com.forkix.app.data.model.AbiChoice
import com.forkix.app.data.repo.CatalogRepository
import com.forkix.app.engine.ApkPackageGuard
import com.forkix.app.engine.AppUpdateAction
import com.forkix.app.engine.CatalogInstallState
import com.forkix.app.engine.InstallDiagnostics
import com.forkix.app.engine.InstallFailureMessages
import com.forkix.app.engine.InstallLogEntry
import com.forkix.app.engine.LiveInstallPresence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Forkix115UnitTest {

    @Test
    fun apkPackageGuard_rejectsMorphePackageWhenCatalogStillExpectsLegacy() {
        assertFalse(
            ApkPackageGuard.packagesMatch(
                expected = "app.revanced.android.gms",
                actual = "app.morphe.android.gms",
            ),
        )
        val message = ApkPackageGuard.mismatchMessage(
            "app.revanced.android.gms",
            "app.morphe.android.gms",
        )
        assertTrue(message.contains("app.morphe.android.gms"))
        assertTrue(message.contains("app.revanced.android.gms"))
        assertTrue(message.contains("No se instaló"))
        try {
            ApkPackageGuard.sessionPackageName(
                expected = "app.revanced.android.gms",
                apkPackage = "app.morphe.android.gms",
            )
            throw AssertionError("La sesión no debe aceptar un paquete distinto")
        } catch (error: IllegalStateException) {
            assertTrue(error.message.orEmpty().contains("app.morphe.android.gms"))
        }
        assertEquals(
            "app.morphe.android.gms",
            ApkPackageGuard.sessionPackageName(
                expected = "app.morphe.android.gms",
                apkPackage = "app.morphe.android.gms",
            ),
        )
    }

    @Test
    fun installErrors_mapInvalidIncompatibleConflictStorageAndKeepTechnicalDetail() {
        assertEquals(
            InstallFailureMessages.INVALID,
            InstallFailureMessages.localize("", InstallFailureMessages.STATUS_FAILURE_INVALID),
        )
        assertEquals(
            InstallFailureMessages.INCOMPATIBLE,
            InstallFailureMessages.localize("", InstallFailureMessages.STATUS_FAILURE_INCOMPATIBLE),
        )
        assertEquals(
            InstallFailureMessages.SIGNATURE_MISMATCH,
            InstallFailureMessages.localize("", InstallFailureMessages.STATUS_FAILURE_CONFLICT),
        )
        assertEquals(
            InstallFailureMessages.STORAGE,
            InstallFailureMessages.localize("", InstallFailureMessages.STATUS_FAILURE_STORAGE),
        )
        assertEquals(
            InstallFailureMessages.PACKAGE_MISMATCH,
            InstallFailureMessages.localize(
                "Package name mismatch: expected app.revanced.android.gms",
                InstallFailureMessages.STATUS_FAILURE_INVALID,
            ),
        )
        val shown = InstallFailureMessages.withTechnicalDetail(
            InstallFailureMessages.INVALID,
            "INSTALL_FAILED_INVALID_APK",
            InstallFailureMessages.STATUS_FAILURE_INVALID,
        )
        assertTrue(shown.contains(InstallFailureMessages.INVALID))
        assertTrue(shown.contains("código 4"))
        assertTrue(shown.contains("INSTALL_FAILED_INVALID_APK"))
        assertFalse(
            InstallFailureMessages.isSignatureConflict(
                "Package name mismatch",
                InstallFailureMessages.STATUS_FAILURE_INVALID,
            ),
        )
    }

    @Test
    fun failedInstall_doesNotReturnSilentlyToUpdateWhenSignatureStillMatches() {
        val ui = CatalogInstallState.resolveUi(
            installedForCurrentUser = true,
            hasUpdate = true,
            signatureMismatch = false,
            presentForOtherUser = false,
            failedReason = InstallFailureMessages.INVALID,
        )
        assertEquals(LiveInstallPresence.INSTALLED, ui.presence)
        assertEquals(AppUpdateAction.RETRY, ui.action)
        assertTrue(ui.showFailureBanner)
        assertFalse(ui.clearFailedState)

        val kept = CatalogInstallState.shouldClearFailed(
            LiveInstallPresence.INSTALLED,
            InstallFailureMessages.SIGNATURE_MISMATCH,
        )
        assertFalse(kept)
    }

    @Test
    fun microGAssets_preferIconVariantForDeviceAbi() {
        val ranked = CatalogRepository.rankApkAssets(
            assets = listOf(
                CatalogRepository.CandidateAsset("microg-8.0.2-noicon-arm64-v8a.apk", 1, "noicon-arm"),
                CatalogRepository.CandidateAsset("microg-8.0.2-icon-arm64-v8a.apk", 1, "icon-arm"),
                CatalogRepository.CandidateAsset("microg-8.0.2-noicon.apk", 1, "noicon"),
                CatalogRepository.CandidateAsset("microg-8.0.2.apk", 1, "icon"),
            ),
            keyword = "",
            abiPreference = AbiChoice.ARM64,
            deviceAbis = listOf("arm64-v8a"),
        )
        assertEquals("microg-8.0.2-icon-arm64-v8a.apk", ranked.first().name)
    }

    @Test
    fun installLog_keepsLastFiftyEntries() {
        val entries = (1..60).map { index ->
            InstallLogEntry(
                timestampMs = index.toLong(),
                appId = "microG-re",
                appName = "MicroG-RE (Morphe)",
                version = "8.0.2",
                sessionId = index,
                status = "FAILURE",
                statusCode = 4,
                message = "fallo $index",
                technical = "código 4",
            )
        }
        val trimmed = InstallDiagnostics.trim(entries)
        assertEquals(50, trimmed.size)
        assertEquals(1L, trimmed.first().timestampMs)
        assertTrue(trimmed.first().line().contains("MicroG-RE (Morphe)"))
    }
}
