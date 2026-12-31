package com.forkix.app.engine

/**
 * Máquina de estados de un intento de PackageInstaller.
 * Sin dependencias de Android para poder probar cancelación, reintento,
 * sesión nueva y el camino de primer plano frente a segundo plano.
 */
enum class InstallAttemptPhase {
    IDLE,
    COMMITTING,
    AWAITING_USER,
    AWAITING_TAP,
    SUCCEEDED,
    CANCELLED,
    FAILED,
}

enum class InstallConfirmLaunch {
    /** La Activity en primer plano abre el diálogo con startActivity. */
    FROM_ACTIVITY,

    /** No abrir el diálogo ahora; la fila y la notificación quedan en «Toca para instalar». */
    NOTIFICATION_TAP,

    /** No hay diálogo que mostrar. */
    NONE,
}

data class InstallAttemptSnapshot(
    val appId: String,
    val packageName: String,
    val sessionId: Int,
    val attemptToken: Long,
    val requestCode: Int,
    val userInitiated: Boolean,
    val autoUpdate: Boolean,
    val phase: InstallAttemptPhase,
    val message: String = "",
) {
    val isPendingConfirmation: Boolean
        get() = phase == InstallAttemptPhase.AWAITING_USER || phase == InstallAttemptPhase.AWAITING_TAP

    val keepsRetryVisible: Boolean
        get() = phase == InstallAttemptPhase.CANCELLED || phase == InstallAttemptPhase.FAILED
}

data class InstallBeginDecision(
    val abandonPrevious: Boolean,
    val createNewSession: Boolean,
    val nextToken: Long,
)

data class InstallPendingDecision(
    val launch: InstallConfirmLaunch,
    val nextPhase: InstallAttemptPhase,
    val rowLabel: String,
    val changeIdleButtons: Boolean,
)

data class InstallAbortDecision(
    val nextPhase: InstallAttemptPhase,
    val message: String,
    val rowLabel: String,
    val silentIdle: Boolean,
)

object InstallSessionMachine {
    const val TAP_TO_INSTALL = "Toca para instalar"
    const val RETRY = "Reintentar"
    const val CANCELLED_MESSAGE = "Instalación cancelada"

    fun begin(
        previous: InstallAttemptSnapshot?,
        userInitiated: Boolean,
    ): InstallBeginDecision {
        val abandon = previous != null && previous.phase != InstallAttemptPhase.SUCCEEDED
        return InstallBeginDecision(
            abandonPrevious = abandon || previous?.isPendingConfirmation == true,
            createNewSession = true,
            nextToken = (previous?.attemptToken ?: 0L) + 1L,
        ).let { decision ->
            if (userInitiated && previous?.phase == InstallAttemptPhase.CANCELLED) {
                decision.copy(abandonPrevious = true, createNewSession = true)
            } else {
                decision
            }
        }
    }

    fun retryAfterCancel(previous: InstallAttemptSnapshot): InstallBeginDecision {
        require(previous.phase == InstallAttemptPhase.CANCELLED || previous.phase == InstallAttemptPhase.FAILED) {
            "El reintento parte de un intento cancelado o fallido"
        }
        return InstallBeginDecision(
            abandonPrevious = true,
            createNewSession = true,
            nextToken = previous.attemptToken + 1L,
        )
    }

    fun launchPolicy(
        userInitiated: Boolean,
        autoUpdate: Boolean,
        appInForeground: Boolean,
    ): InstallConfirmLaunch {
        if (autoUpdate || !userInitiated) return InstallConfirmLaunch.NOTIFICATION_TAP
        if (appInForeground) return InstallConfirmLaunch.FROM_ACTIVITY
        return InstallConfirmLaunch.NOTIFICATION_TAP
    }

    fun onPendingUserAction(
        userInitiated: Boolean,
        autoUpdate: Boolean,
        appInForeground: Boolean,
    ): InstallPendingDecision {
        val launch = launchPolicy(userInitiated, autoUpdate, appInForeground)
        val phase = if (launch == InstallConfirmLaunch.FROM_ACTIVITY) {
            InstallAttemptPhase.AWAITING_USER
        } else {
            InstallAttemptPhase.AWAITING_TAP
        }
        val autoMustNotFlipIdleButtons = autoUpdate || !userInitiated
        return InstallPendingDecision(
            launch = launch,
            nextPhase = phase,
            rowLabel = TAP_TO_INSTALL,
            changeIdleButtons = !autoMustNotFlipIdleButtons,
        )
    }

    fun onAborted(statusMessage: String = ""): InstallAbortDecision {
        val message = statusMessage.ifBlank { CANCELLED_MESSAGE }
        return InstallAbortDecision(
            nextPhase = InstallAttemptPhase.CANCELLED,
            message = message,
            rowLabel = RETRY,
            silentIdle = false,
        )
    }

    fun onFailed(message: String): InstallAbortDecision =
        InstallAbortDecision(
            nextPhase = InstallAttemptPhase.FAILED,
            message = message.ifBlank { InstallFailureMessages.GENERIC },
            rowLabel = RETRY,
            silentIdle = false,
        )

    fun notificationOpensDialog(fromBackground: Boolean, hasConfirmIntent: Boolean): Boolean =
        fromBackground && hasConfirmIntent

    fun pendingIntentIdentity(
        sessionId: Int,
        attemptToken: Long,
        requestCode: Int,
    ): String = "forkix-install-$sessionId-$attemptToken-$requestCode"

    fun shouldReusePendingIntent(
        previousRequestCode: Int,
        nextRequestCode: Int,
        previousToken: Long,
        nextToken: Long,
    ): Boolean = previousRequestCode == nextRequestCode && previousToken == nextToken
}
