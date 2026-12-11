package app.trombito.rallycopilot.motor.teselas

/**
 * Caché LRU acotada por **peso** (bytes estimados, según [peso]) y segura entre hilos. Siempre conserva al menos la
 * última entrada, aunque ella sola supere [capacidadBytes]. Guarda también los valores `null` (p. ej. «tesela
 * inexistente»), con el peso que les dé [peso].
 */
internal class CacheLru<K, V>(
    private val capacidadBytes: Long,
    private val peso: (V) -> Long,
) {
    init {
        require(capacidadBytes > 0) { "La capacidad de la caché debe ser positiva: $capacidadBytes" }
    }

    private val mapa = LinkedHashMap<K, V>(MAPA_INICIAL, FACTOR_CARGA, true)
    private var total = 0L

    val tamano: Int get() = synchronized(mapa) { mapa.size }

    /** Peso estimado de todo lo guardado. */
    val bytes: Long get() = synchronized(mapa) { total }

    /** Devuelve el valor de [clave] o lo calcula con [crear] y lo guarda. El cálculo se hace fuera del cerrojo. */
    @Suppress("UNCHECKED_CAST")
    fun obtenerO(
        clave: K,
        crear: () -> V,
    ): V {
        val acierto = synchronized(mapa) { if (mapa.containsKey(clave)) Acierto(mapa[clave]) else null }
        if (acierto != null) return acierto.valor as V
        val nuevo = crear()
        synchronized(mapa) {
            if (mapa.containsKey(clave)) total -= peso(mapa[clave] as V)
            mapa[clave] = nuevo
            total += peso(nuevo)
            recortar()
        }
        return nuevo
    }

    /** Olvida las entradas que cumplen [condicion] (p. ej. las ausentes, para volver a pedirlas). */
    fun eliminarSi(condicion: (V) -> Boolean) {
        synchronized(mapa) {
            val it = mapa.entries.iterator()
            while (it.hasNext()) {
                val entrada = it.next()
                if (condicion(entrada.value)) {
                    total -= peso(entrada.value)
                    it.remove()
                }
            }
        }
    }

    /** Expulsa las entradas más antiguas hasta caber; debe llamarse con el cerrojo tomado. */
    private fun recortar() {
        val it = mapa.entries.iterator()
        while (total > capacidadBytes && mapa.size > 1 && it.hasNext()) {
            total -= peso(it.next().value)
            it.remove()
        }
    }

    private class Acierto(
        val valor: Any?,
    )

    private companion object {
        const val MAPA_INICIAL = 16
        const val FACTOR_CARGA = 0.75f
    }
}
