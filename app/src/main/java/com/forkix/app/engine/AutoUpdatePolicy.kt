package com.forkix.app.engine

import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.model.MorpheCatalog
import com.forkix.app.data.model.TrustTier

/**
 * Resultado de decidir cómo tratar una actualización ya descargada.
 */
enum class AutoInstallDecision {
    /** Instalar en silencio con Shizuku. */
    SILENT_SHIZUKU,

    /** Instalar en silencio con PackageInstaller (Android 12+, instalador = FORKIX). */
    SILENT_PACKAGE_INSTALLER,

    /** Dejar el APK en caché y avisar para que el usuario toque e instale. */
    NOTIFY_TAP_TO_INSTALL,

    /** No descargar ni instalar: app parcheada/Morphe sin consentimiento o con el interruptor apagado. */
    SKIP,
}

/**
 * Lógica pura de actualizaciones automáticas. No depende de Android para poder probarse en JVM.
 */
object AutoUpdatePolicy {
    const val ANDROID_12_SDK = 31

    fun isMorpheOrPatched(app: ForkixAppItem): Boolean =
        app.trustTier == TrustTier.UNOFFICIAL || MorpheCatalog.isStoreMorpheFilterMatch(app)

    fun isUnofficial(app: ForkixAppItem): Boolean =
        app.trustTier == TrustTier.UNOFFICIAL

    /**
     * Filtra si una actualización entra en el lote automático.
     * Las apps no oficiales exigen [unofficialAck]. Las de Morphe también exigen [includeMorphe].
     */
    fun shouldAutoProcess(
        app: ForkixAppItem,
        includeMorphe: Boolean,
        unofficialAck: Boolean,
    ): Boolean {
        if (isUnofficial(app) && !unofficialAck) return false
        if (isMorpheOrPatched(app) && !includeMorphe) return false
        return true
    }

    fun decideInstall(
        sdkInt: Int,
        shizukuAuthorized: Boolean,
        installedByThisStore: Boolean,
        isUnofficial: Boolean,
        unofficialAck: Boolean,
        isMorpheOrPatched: Boolean,
        includeMorphe: Boolean,
    ): AutoInstallDecision {
        if (isUnofficial && !unofficialAck) return AutoInstallDecision.SKIP
        if (isMorpheOrPatched && !includeMorphe) return AutoInstallDecision.SKIP
        if (shizukuAuthorized) return AutoInstallDecision.SILENT_SHIZUKU
        if (sdkInt >= ANDROID_12_SDK && installedByThisStore) {
            return AutoInstallDecision.SILENT_PACKAGE_INSTALLER
        }
        return AutoInstallDecision.NOTIFY_TAP_TO_INSTALL
    }

    fun decideInstall(
        app: ForkixAppItem,
        sdkInt: Int,
        shizukuAuthorized: Boolean,
        installedByThisStore: Boolean,
        unofficialAck: Boolean,
        includeMorphe: Boolean,
    ): AutoInstallDecision = decideInstall(
        sdkInt = sdkInt,
        shizukuAuthorized = shizukuAuthorized,
        installedByThisStore = installedByThisStore,
        isUnofficial = isUnofficial(app),
        unofficialAck = unofficialAck,
        isMorpheOrPatched = isMorpheOrPatched(app),
        includeMorphe = includeMorphe,
    )

    fun silentUpdatedMessage(count: Int): String = when {
        count <= 0 -> ""
        count == 1 -> "FORKIX actualizó 1 app en segundo plano"
        else -> "FORKIX actualizó $count apps en segundo plano"
    }

    fun availableUpdatesMessage(count: Int): String = when {
        count <= 0 -> ""
        count == 1 -> "1 actualización lista para instalar."
        else -> "$count actualizaciones listas para instalar."
    }
}
