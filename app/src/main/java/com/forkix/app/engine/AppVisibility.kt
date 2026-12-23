package com.forkix.app.engine

/**
 * MainActivity marca si FORKIX está en primer plano.
 * El worker evita avisos duplicados cuando el usuario ya está dentro de la app.
 */
object AppVisibility {
    @Volatile
    var inForeground: Boolean = false
}
