package com.forkix.app

import com.forkix.app.data.model.EffortLevel
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.model.StoreCategory
import com.forkix.app.data.model.TrustTier
import com.forkix.app.data.model.UpgradeCategory
import com.forkix.app.engine.ApkIntegrity
import com.forkix.app.engine.AppUpdateAction
import com.forkix.app.engine.AppUpdateActionResolver
import com.forkix.app.engine.DeviceScannerEngine
import com.forkix.app.engine.InstallFailureMessages
import com.forkix.app.engine.InstallUserActionPolicy
import com.forkix.app.engine.InstalledCatalogLookup
import com.forkix.app.engine.SigningCertMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Forkix111UnitTest {

    @Test
    fun signingCertMatch_acceptsRotationAndRejectsForeignKeys() {
        assertTrue(
            SigningCertMatch.canUpdate(
                apkCurrent = listOf("bbbb"),
                installedCurrent = listOf("aaaa"),
                apkHistory = listOf("bbbb", "aaaa"),
                installedHistory = listOf("aaaa"),
            ),
        )
        assertTrue(
            SigningCertMatch.canUpdate(
                apkCurrent = listOf("AAAA"),
                installedCurrent = listOf("aa:aa"),
            ),
        )
        assertFalse(
            SigningCertMatch.canUpdate(
                apkCurrent = listOf("1894fee4df44d1823f3666db4743566d043dd72cbc13566433c1908270a4be10"),
                installedCurrent = listOf("f7ebda591f43fb2c3b9258d92b791f8c46b25d4b42293e5c7f27f3cbe1bbbe5a"),
            ),
        )
        assertTrue(
            SigningCertMatch.pinMatches(
                actualSha256 = listOf("CB84069BD68116BAFAE5EE4EE5B08A567AA6D898404E7CB12F9E756DF5CF5CAB"),
                expectedPin = "CB:84:06:9B:D6:81:16:BA:FA:E5:EE:4E:E5:B0:8A:56:7A:A6:D8:98:40:4E:7C:B1:2F:9E:75:6D:F5:CF:5C:AB",
            ),
        )
        assertFalse(
            SigningCertMatch.pinMatches(
                actualSha256 = listOf("CB84069BD68116BAFAE5EE4EE5B08A567AA6D898404E7CB12F9E756DF5CF5CAB"),
                expectedPin = "CB:84:0D:A7:22:19:5E:8C:41:F0:33:7B:6A:92:1D:E5",
            ),
        )
    }

    @Test
    fun installedSignature_allowsSameKeyFromAnotherStore() {
        val same = ApkIntegrity.verifyInstalledSignature(
            apkCurrent = listOf("aabbcc"),
            installedCurrent = listOf("aa:bb:cc"),
        )
        assertTrue(same.matched)
        assertFalse(same.blocked)

        val other = ApkIntegrity.verifyInstalledSignature(
            apkCurrent = listOf("ffff"),
            installedCurrent = listOf("0000"),
        )
        assertTrue(other.blocked)
        assertTrue(other.reason.contains("otra fuente"))
    }

    @Test
    fun buttonState_prefersVersionCodeAndAvoidsFalseReinstall() {
        val (sameCode, _) = DeviceScannerEngine.computeUpdateState(
            latestVersion = "1.2",
            installedVersion = "1.2.0-dev",
            latestVersionCode = 12,
            installedVersionCode = 12,
        )
        assertFalse(sameCode)

        val (newerCode, _) = DeviceScannerEngine.computeUpdateState(
            latestVersion = "1.2.0",
            installedVersion = "1.2.0",
            latestVersionCode = 13,
            installedVersionCode = 12,
        )
        assertTrue(newerCode)

        assertEquals(
            AppUpdateAction.OPEN,
            AppUpdateActionResolver.resolve(installed = true, hasUpdate = false, signatureMismatch = false),
        )
        assertEquals(
            AppUpdateAction.UPDATE,
            AppUpdateActionResolver.resolve(installed = true, hasUpdate = true, signatureMismatch = false),
        )
        assertEquals(
            AppUpdateAction.SWITCH_TO_FORKIX,
            AppUpdateActionResolver.resolve(installed = true, hasUpdate = true, signatureMismatch = true),
        )
        assertEquals("Abrir", AppUpdateActionResolver.labelEs(AppUpdateAction.OPEN))
        assertEquals("Actualizar", AppUpdateActionResolver.labelEs(AppUpdateAction.UPDATE))
    }

    @Test
    fun installErrors_mapPackageInstallerCodesToSpanish() {
        assertEquals(
            InstallFailureMessages.SIGNATURE_MISMATCH,
            InstallFailureMessages.localize("INSTALL_FAILED_UPDATE_INCOMPATIBLE", InstallFailureMessages.STATUS_FAILURE_CONFLICT),
        )
        assertEquals(
            InstallFailureMessages.STORAGE,
            InstallFailureMessages.localize("", InstallFailureMessages.STATUS_FAILURE_STORAGE),
        )
        assertEquals(
            InstallFailureMessages.DOWNGRADE,
            InstallFailureMessages.localize("INSTALL_FAILED_VERSION_DOWNGRADE", InstallFailureMessages.STATUS_FAILURE),
        )
        assertEquals(
            InstallFailureMessages.ABORTED,
            InstallFailureMessages.localize("", InstallFailureMessages.STATUS_FAILURE_ABORTED),
        )
        assertEquals(
            InstallFailureMessages.BLOCKED,
            InstallFailureMessages.localize("not the update owner", InstallFailureMessages.STATUS_FAILURE_BLOCKED),
        )
        assertTrue(InstallFailureMessages.isSignatureConflict("signatures do not match", 1))
    }

    @Test
    fun installerPolicy_asksUserWhenAnotherStoreOwnsUpdates() {
        assertTrue(
            InstallUserActionPolicy.requireUserAction(
                sdkInt = 34,
                alreadyInstalled = true,
                installerPackage = "com.android.vending",
                updateOwnerPackage = "com.android.vending",
                selfPackage = "com.forkix.app",
                isSelfUpdate = false,
            ),
        )
        assertFalse(
            InstallUserActionPolicy.requireUserAction(
                sdkInt = 34,
                alreadyInstalled = true,
                installerPackage = "com.forkix.app",
                updateOwnerPackage = "com.forkix.app",
                selfPackage = "com.forkix.app",
                isSelfUpdate = false,
            ),
        )
        assertTrue(
            InstallUserActionPolicy.canRequestSilentUpdate(
                sdkInt = 31,
                alreadyInstalled = true,
                installerPackage = "com.forkix.app",
                updateOwnerPackage = null,
                selfPackage = "com.forkix.app",
                isSelfUpdate = false,
            ),
        )
        assertFalse(
            InstallUserActionPolicy.canRequestSilentUpdate(
                sdkInt = 34,
                alreadyInstalled = false,
                installerPackage = null,
                updateOwnerPackage = null,
                selfPackage = "com.forkix.app",
                isSelfUpdate = false,
            ),
        )
    }

    @Test
    fun morpheLookup_matchesManagerPackageAndIgnoresStockPlayCollision() {
        val yt = ForkixAppItem(
            id = "youtube-revanced",
            name = "YouTube Morphe",
            packageName = "app.morphe.android.youtube",
            author = "Morphe",
            summary = "",
            iconUrl = "",
            category = StoreCategory.MEDIA,
            upgradeCategory = UpgradeCategory.SUBSCRIPTIONS_MEDIA,
            version = "21.50.524",
            sizeLabel = "",
            repoSlug = "krvstek/uni-apks",
            downloadUrl = "https://example.org/yt.apk",
            releaseKeyword = "youtube-morphe",
            screenshots = emptyList(),
            replaces = listOf("com.google.android.youtube"),
            replacesLabel = "YouTube",
            effort = EffortLevel.NEEDS_SIDELOAD,
            tradeoffGain = "",
            tradeoffLoss = "",
            trustTier = TrustTier.UNOFFICIAL,
            signingFingerprint = "",
            savingsKey = null,
            shortCode = "2a",
            license = "GPL",
            permissionsNote = "",
        )
        assertEquals(
            "com.google.android.youtube",
            InstalledCatalogLookup.resolveInstalledPackage(
                app = yt,
                installedPackages = setOf("com.google.android.youtube"),
            ),
        )
        assertEquals(
            null,
            InstalledCatalogLookup.resolveInstalledPackage(
                app = yt,
                installedPackages = setOf("com.google.android.youtube"),
                stockCollisionPackages = setOf("com.google.android.youtube"),
            ),
        )
        assertEquals(
            "app.morphe.android.youtube",
            InstalledCatalogLookup.resolveInstalledPackage(
                app = yt,
                installedPackages = setOf("app.morphe.android.youtube", "com.google.android.youtube"),
            ),
        )
    }
}
