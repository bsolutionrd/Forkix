package com.forkix.app.engine

/**
 * Estado de instalación calculado en vivo. No guarda la marca de «otra fuente»
 * ni un fallo anterior: la UI sale de PackageManager y del último intento real.
 */
enum class LiveInstallPresence {
    ABSENT,
    INSTALLED,
    OTHER_SOURCE,
    OTHER_USER,
}

data class CatalogInstallUi(
    val presence: LiveInstallPresence,
    val action: AppUpdateAction,
    val showOtherSourceBanner: Boolean,
    val showOtherUserBanner: Boolean,
    val showFailureBanner: Boolean,
    val failureMessage: String,
    val clearFailedState: Boolean,
)

object CatalogInstallState {

    fun presence(
        installedForCurrentUser: Boolean,
        signatureMismatch: Boolean,
        presentForOtherUser: Boolean,
    ): LiveInstallPresence = when {
        installedForCurrentUser && signatureMismatch -> LiveInstallPresence.OTHER_SOURCE
        installedForCurrentUser -> LiveInstallPresence.INSTALLED
        presentForOtherUser -> LiveInstallPresence.OTHER_USER
        else -> LiveInstallPresence.ABSENT
    }

    fun isOtherSourceFailure(reason: String): Boolean {
        val low = reason.lowercase()
        return low.contains("otra fuente") ||
            reason == InstallFailureMessages.OTHER_SOURCE ||
            reason == InstallFailureMessages.SIGNATURE_MISMATCH
    }

    fun isOtherUserFailure(reason: String): Boolean {
        val low = reason.lowercase()
        return reason == InstallFailureMessages.OTHER_USER ||
            low.contains("otro usuario") ||
            low.contains("otro perfil") ||
            InstallFailureMessages.isOtherUserConflict(reason)
    }

    fun isRealInstallFailure(reason: String?): Boolean {
        if (reason.isNullOrBlank()) return false
        return !isOtherSourceFailure(reason) && !isOtherUserFailure(reason)
    }

    fun shouldClearFailed(
        presence: LiveInstallPresence,
        failedReason: String?,
    ): Boolean {
        if (failedReason.isNullOrBlank()) return false
        // «Otra fuente» es un estado en vivo. Si la firma instalada sí coincide,
        // el mensaje se queda en la fila: no puede volver en silencio a Actualizar.
        if (isOtherSourceFailure(failedReason)) {
            return presence != LiveInstallPresence.INSTALLED
        }
        if (isOtherUserFailure(failedReason) && presence != LiveInstallPresence.OTHER_USER) {
            return true
        }
        return false
    }

    fun resolveUi(
        installedForCurrentUser: Boolean,
        hasUpdate: Boolean,
        signatureMismatch: Boolean,
        presentForOtherUser: Boolean,
        pendingBuild: Boolean = false,
        failedReason: String? = null,
        readyToInstall: Boolean = false,
        tapToInstall: Boolean = false,
    ): CatalogInstallUi {
        val live = presence(installedForCurrentUser, signatureMismatch, presentForOtherUser)
        val clearFailed = shouldClearFailed(live, failedReason)
        val effectiveFailure = if (clearFailed) null else failedReason
        val realFailure = isRealInstallFailure(effectiveFailure)
        val otherUserFailure = !effectiveFailure.isNullOrBlank() && isOtherUserFailure(effectiveFailure)
        val showOtherSource = live == LiveInstallPresence.OTHER_SOURCE && !realFailure
        val showOtherUser = (live == LiveInstallPresence.OTHER_USER || otherUserFailure) && !realFailure
        val showFailure = realFailure
        val action = when {
            pendingBuild -> AppUpdateAction.BUILDING
            tapToInstall || readyToInstall -> AppUpdateAction.TAP_TO_INSTALL
            realFailure -> AppUpdateAction.RETRY
            showOtherSource -> AppUpdateAction.SWITCH_TO_FORKIX
            live == LiveInstallPresence.INSTALLED && hasUpdate -> AppUpdateAction.UPDATE
            live == LiveInstallPresence.INSTALLED -> AppUpdateAction.OPEN
            else -> AppUpdateAction.INSTALL
        }
        return CatalogInstallUi(
            presence = live,
            action = action,
            showOtherSourceBanner = showOtherSource,
            showOtherUserBanner = showOtherUser,
            showFailureBanner = showFailure,
            failureMessage = if (showFailure) effectiveFailure.orEmpty() else "",
            clearFailedState = clearFailed,
        )
    }
}

object CachedApkReuse {
    fun canReuse(
        fileExists: Boolean,
        fileLength: Long,
        expectedSha256: String,
        actualSha256: String,
    ): Boolean {
        if (!fileExists || fileLength <= 0L) return false
        if (expectedSha256.isBlank()) return true
        return ApkIntegrity.hashesMatch(actualSha256, expectedSha256)
    }
}
