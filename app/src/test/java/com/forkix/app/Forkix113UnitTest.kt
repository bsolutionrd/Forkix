package com.forkix.app

import com.forkix.app.engine.AppUpdateAction
import com.forkix.app.engine.CachedApkReuse
import com.forkix.app.engine.CatalogInstallState
import com.forkix.app.engine.InstallFailureMessages
import com.forkix.app.engine.LiveInstallPresence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Forkix113UnitTest {

    @Test
    fun stateMachine_installedSameSourceOpens() {
        val ui = CatalogInstallState.resolveUi(
            installedForCurrentUser = true,
            hasUpdate = false,
            signatureMismatch = false,
            presentForOtherUser = false,
        )
        assertEquals(LiveInstallPresence.INSTALLED, ui.presence)
        assertEquals(AppUpdateAction.OPEN, ui.action)
        assertFalse(ui.showOtherSourceBanner)
        assertFalse(ui.showFailureBanner)
    }

    @Test
    fun stateMachine_otherSourceOffersSwitchAndHidesCopyFailure() {
        val ui = CatalogInstallState.resolveUi(
            installedForCurrentUser = true,
            hasUpdate = false,
            signatureMismatch = true,
            presentForOtherUser = false,
            failedReason = InstallFailureMessages.OTHER_SOURCE,
        )
        assertEquals(LiveInstallPresence.OTHER_SOURCE, ui.presence)
        assertEquals(AppUpdateAction.SWITCH_TO_FORKIX, ui.action)
        assertEquals("Cambiar a la versión de FORKIX", com.forkix.app.engine.AppUpdateActionResolver.labelEs(ui.action))
        assertTrue(ui.showOtherSourceBanner)
        assertFalse(ui.showFailureBanner)
        assertTrue(ui.clearFailedState)
    }

    @Test
    fun stateMachine_uninstalledClearsStaleOtherSourceAndReturnsInstall() {
        val ui = CatalogInstallState.resolveUi(
            installedForCurrentUser = false,
            hasUpdate = false,
            signatureMismatch = false,
            presentForOtherUser = false,
            failedReason = InstallFailureMessages.OTHER_SOURCE,
        )
        assertEquals(LiveInstallPresence.ABSENT, ui.presence)
        assertEquals(AppUpdateAction.INSTALL, ui.action)
        assertEquals("Instalar", com.forkix.app.engine.AppUpdateActionResolver.labelEs(ui.action))
        assertFalse(ui.showOtherSourceBanner)
        assertFalse(ui.showFailureBanner)
        assertTrue(ui.clearFailedState)
        assertTrue(
            CatalogInstallState.shouldClearFailed(
                LiveInstallPresence.ABSENT,
                InstallFailureMessages.OTHER_SOURCE,
            ),
        )
    }

    @Test
    fun stateMachine_realFailureKeepsConcreteMessageAndRetry() {
        val reason = InstallFailureMessages.STORAGE
        val ui = CatalogInstallState.resolveUi(
            installedForCurrentUser = false,
            hasUpdate = false,
            signatureMismatch = false,
            presentForOtherUser = false,
            failedReason = reason,
        )
        assertEquals(AppUpdateAction.RETRY, ui.action)
        assertEquals("Reintentar", com.forkix.app.engine.AppUpdateActionResolver.labelEs(ui.action))
        assertTrue(ui.showFailureBanner)
        assertEquals(reason, ui.failureMessage)
        assertFalse(ui.showOtherSourceBanner)
        assertFalse(ui.clearFailedState)
    }

    @Test
    fun stateMachine_retryAfterUninstallUsesInstallWhenOtherSourceGone() {
        val afterUninstall = CatalogInstallState.resolveUi(
            installedForCurrentUser = false,
            hasUpdate = false,
            signatureMismatch = true,
            presentForOtherUser = false,
            failedReason = InstallFailureMessages.OTHER_SOURCE,
        )
        assertEquals(LiveInstallPresence.ABSENT, afterUninstall.presence)
        assertEquals(AppUpdateAction.INSTALL, afterUninstall.action)
        assertFalse(afterUninstall.showOtherSourceBanner)
    }

    @Test
    fun stateMachine_otherUserExplainsUninstallForAllUsers() {
        val ui = CatalogInstallState.resolveUi(
            installedForCurrentUser = false,
            hasUpdate = false,
            signatureMismatch = false,
            presentForOtherUser = true,
        )
        assertEquals(LiveInstallPresence.OTHER_USER, ui.presence)
        assertTrue(ui.showOtherUserBanner)
        assertEquals(AppUpdateAction.INSTALL, ui.action)
        assertTrue(InstallFailureMessages.OTHER_USER.contains("todos los usuarios"))
        assertEquals(
            InstallFailureMessages.OTHER_USER,
            InstallFailureMessages.localize("INSTALL_FAILED_ALREADY_EXISTS", InstallFailureMessages.STATUS_FAILURE),
        )
    }

    @Test
    fun cachedApk_reusesDownloadWhenHashMatches() {
        val hash = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        assertTrue(
            CachedApkReuse.canReuse(
                fileExists = true,
                fileLength = 151L * 1024L * 1024L,
                expectedSha256 = hash,
                actualSha256 = hash.uppercase(),
            ),
        )
        assertFalse(
            CachedApkReuse.canReuse(
                fileExists = true,
                fileLength = 151L * 1024L * 1024L,
                expectedSha256 = hash,
                actualSha256 = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
            ),
        )
        assertFalse(
            CachedApkReuse.canReuse(
                fileExists = false,
                fileLength = 0L,
                expectedSha256 = hash,
                actualSha256 = hash,
            ),
        )
    }
}
