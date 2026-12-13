package app.trombito.rallycopilot.motor.teselas

import java.util.concurrent.CompletableFuture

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

    /** Claves que algún hilo está calculando ahora, para que los demás esperen en vez de repetirlo. */
    private val enCurso = HashMap<K, CompletableFuture<Acierto?>>()

    val tamano: Int get() = synchronized(mapa) { mapa.size }

    /** Peso estimado de todo lo guardado. */
    val bytes: Long get() = synchronized(mapa) { total }

    /**
     * Devuelve el valor de [clave] o lo calcula con [crear] y lo guarda. El cálculo se hace fuera del cerrojo y una
     * sola vez por clave a la vez: si otro hilo ya la está calculando, este espera su resultado en vez de repetir el
     * trabajo (y duplicar su memoria). Si ese cálculo falla, quien esperaba lo intenta él.
     */
    @Suppress("UNCHECKED_CAST")
    fun obtenerO(
        clave: K,
        crear: () -> V,
    ): V {
        var resultado: Acierto? = null
        while (resultado == null) {
            val turno = synchronized(mapa) { turnoDe(clave) }
            resultado = turno.guardado ?: turno.ajeno?.join() ?: turno.propio?.let { calcular(clave, it, crear) }
        }
        return resultado.valor as V
    }

    /** Calcula [clave] como dueño de [propio]: lo guarda y avisa a quien esperaba, también si [crear] falla. */
    @Suppress("UNCHECKED_CAST")
    private fun calcular(
        clave: K,
        propio: CompletableFuture<Acierto?>,
        crear: () -> V,
    ): Acierto {
        var hecho: Acierto? = null
        try {
            val nuevo = crear()
            synchronized(mapa) {
                if (mapa.containsKey(clave)) total -= peso(mapa[clave] as V)
                mapa[clave] = nuevo
                total += peso(nuevo)
                recortar()
            }
            hecho = Acierto(nuevo)
            return hecho
        } finally {
            synchronized(mapa) { enCurso.remove(clave) }
            propio.complete(hecho)
        }
    }

    /** Qué toca hacer con [clave]: usar lo guardado, esperar a otro hilo o calcularlo; con el cerrojo tomado. */
    private fun turnoDe(clave: K): Turno {
        val enMarcha = enCurso[clave]
        return when {
            mapa.containsKey(clave) -> {
                Turno(guardado = Acierto(mapa[clave]))
            }

            enMarcha != null -> {
                Turno(ajeno = enMarcha)
            }

            else -> {
                val propio = CompletableFuture<Acierto?>()
                enCurso[clave] = propio
                Turno(propio = propio)
            }
        }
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

    private class Turno(
        val guardado: Acierto? = null,
        val ajeno: CompletableFuture<Acierto?>? = null,
        val propio: CompletableFuture<Acierto?>? = null,
    )

    private companion object {
        const val MAPA_INICIAL = 16
        const val FACTOR_CARGA = 0.75f
    }
}
