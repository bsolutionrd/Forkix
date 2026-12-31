package com.forkix.app

import com.forkix.app.engine.AppUpdateAction
import com.forkix.app.engine.CatalogInstallState
import com.forkix.app.engine.InstallAttemptPhase
import com.forkix.app.engine.InstallAttemptSnapshot
import com.forkix.app.engine.InstallConfirmLaunch
import com.forkix.app.engine.InstallFailureMessages
import com.forkix.app.engine.InstallSessionMachine
import com.forkix.app.engine.VersionLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Forkix114UnitTest {

    private fun cancelledAttempt(): InstallAttemptSnapshot = InstallAttemptSnapshot(
        appId = "microG-re",
        packageName = "app.revanced.android.gms",
        sessionId = 17,
        attemptToken = 4L,
        requestCode = 7104,
        userInitiated = true,
        autoUpdate = false,
        phase = InstallAttemptPhase.CANCELLED,
        message = InstallSessionMachine.CANCELLED_MESSAGE,
    )

    @Test
    fun cancelThenRetry_createsNewSessionAndAbandonsPrevious() {
        val previous = cancelledAttempt()
        val abort = InstallSessionMachine.onAborted()
        assertEquals(InstallAttemptPhase.CANCELLED, abort.nextPhase)
        assertEquals("Instalación cancelada", abort.message)
        assertEquals("Reintentar", abort.rowLabel)
        assertFalse(abort.silentIdle)

        val retry = InstallSessionMachine.retryAfterCancel(previous)
        assertTrue(retry.abandonPrevious)
        assertTrue(retry.createNewSession)
        assertEquals(previous.attemptToken + 1L, retry.nextToken)
        assertFalse(
            InstallSessionMachine.shouldReusePendingIntent(
                previousRequestCode = previous.requestCode,
                nextRequestCode = previous.requestCode + 1,
                previousToken = previous.attemptToken,
                nextToken = retry.nextToken,
            ),
        )
    }

    @Test
    fun userUpdateInForeground_launchesConfirmFromActivity() {
        val pending = InstallSessionMachine.onPendingUserAction(
            userInitiated = true,
            autoUpdate = false,
            appInForeground = true,
        )
        assertEquals(InstallConfirmLaunch.FROM_ACTIVITY, pending.launch)
        assertEquals(InstallAttemptPhase.AWAITING_USER, pending.nextPhase)
        assertEquals(InstallSessionMachine.TAP_TO_INSTALL, pending.rowLabel)
    }

    @Test
    fun userUpdateInBackground_notificationTapOpensDialog() {
        val pending = InstallSessionMachine.onPendingUserAction(
            userInitiated = true,
            autoUpdate = false,
            appInForeground = false,
        )
        assertEquals(InstallConfirmLaunch.NOTIFICATION_TAP, pending.launch)
        assertEquals(InstallAttemptPhase.AWAITING_TAP, pending.nextPhase)
        assertTrue(InstallSessionMachine.notificationOpensDialog(fromBackground = true, hasConfirmIntent = true))
        assertFalse(InstallSessionMachine.notificationOpensDialog(fromBackground = true, hasConfirmIntent = false))
    }

    @Test
    fun autoUpdate_doesNotOpenDialogOrFlipIdleButtons() {
        val pending = InstallSessionMachine.onPendingUserAction(
            userInitiated = false,
            autoUpdate = true,
            appInForeground = true,
        )
        assertEquals(InstallConfirmLaunch.NOTIFICATION_TAP, pending.launch)
        assertEquals(InstallAttemptPhase.AWAITING_TAP, pending.nextPhase)
        assertEquals("Toca para instalar", pending.rowLabel)
        assertFalse(pending.changeIdleButtons)

        val ui = CatalogInstallState.resolveUi(
            installedForCurrentUser = true,
            hasUpdate = true,
            signatureMismatch = false,
            presentForOtherUser = false,
            tapToInstall = true,
        )
        assertEquals(AppUpdateAction.TAP_TO_INSTALL, ui.action)
        assertEquals("Toca para instalar", com.forkix.app.engine.AppUpdateActionResolver.labelEs(ui.action))
    }

    @Test
    fun cancelledInstall_neverReturnsSilentlyToIdleUpdateButton() {
        val ui = CatalogInstallState.resolveUi(
            installedForCurrentUser = true,
            hasUpdate = true,
            signatureMismatch = false,
            presentForOtherUser = false,
            failedReason = InstallFailureMessages.ABORTED,
        )
        assertEquals(AppUpdateAction.RETRY, ui.action)
        assertTrue(ui.showFailureBanner)
        assertEquals("Instalación cancelada", ui.failureMessage)
        assertEquals("Reintentar", com.forkix.app.engine.AppUpdateActionResolver.labelEs(ui.action))
    }

    @Test
    fun microGVersion_keepsDevSuffixInsteadOfTruncating() {
        assertEquals(
            "8.0.2-dev.11",
            VersionLabels.completeFromAsset(
                "8.0.2",
                "https://github.com/MorpheApp/MicroG-RE/releases/download/8.0.2-dev.11/microg-8.0.2-dev.11-icon-arm64-v8a.apk",
            ),
        )
        assertEquals(
            "8.0.2-dev.11",
            VersionLabels.moreComplete("8.0.2", "8.0.2-dev.11"),
        )
        assertEquals(
            "7.6.3-dev.6 → 8.0.2-dev.11",
            VersionLabels.displayLine(
                installedVersion = "7.6.3-dev.6",
                catalogVersion = "8.0.2-dev.11",
                hasUpdate = true,
            ),
        )
        assertEquals(
            "8.0.2",
            VersionLabels.completeFromAsset(
                "8.0.2",
                "microg-8.0.2-icon-arm64-v8a.apk",
            ),
        )
    }

    @Test
    fun pendingIntentIdentity_changesWithSessionAndToken() {
        val first = InstallSessionMachine.pendingIntentIdentity(17, 4L, 7104)
        val retry = InstallSessionMachine.pendingIntentIdentity(18, 5L, 7105)
        assertTrue(first != retry)
        assertTrue(
            InstallSessionMachine.shouldReusePendingIntent(7104, 7104, 4L, 4L),
        )
        assertFalse(
            InstallSessionMachine.shouldReusePendingIntent(7104, 7105, 4L, 5L),
        )
    }
}
