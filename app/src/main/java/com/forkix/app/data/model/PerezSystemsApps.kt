package com.forkix.app.data.model

/**
 * Apps propias de Perez Systems / Black Solution que la Tienda muestra
 * en el bloque destacado. El worker de avisos usa la misma lista.
 */
object PerezSystemsApps {
    val IDS: List<String> = listOf(
        "plavia",
        "neblixvpn",
        "baterion",
        "todovisor",
        "blackblockads",
        "todoconvierte",
        "klarityhd",
    )

    private val idSet: Set<String> = IDS.toSet()

    fun isFeatured(appId: String): Boolean = appId in idSet
}
