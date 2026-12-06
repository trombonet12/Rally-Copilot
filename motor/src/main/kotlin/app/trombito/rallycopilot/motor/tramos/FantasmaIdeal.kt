package app.trombito.rallycopilot.motor.tramos

/**
 * Un trozo consecutivo de un tramo compuesto (sector de un tramo unido, tramo de una sección): mide [longitudM] y
 * [pasada] es la mejor pasada que se tenga de él, o null si no hay. La [pasada] está en su propia distancia: el trozo
 * ocupa `desdeM..desdeM + longitudM` de ella (por defecto desde 0, la salida del trozo; otro valor sirve para una
 * pasada de un tramo mayor que contiene el trozo).
 */
data class TrozoIdeal(
    val longitudM: Double,
    val pasada: Pasada?,
    val desdeM: Double = 0.0,
) {
    init {
        require(longitudM.isFinite() && longitudM > 0.0) { "Longitud de trozo inválida: $longitudM" }
        require(desdeM.isFinite() && desdeM >= 0.0) { "Inicio de trozo inválido: $desdeM" }
    }
}

/**
 * Fantasma ideal encadenado: una referencia continua sobre la distancia total de un tramo compuesto, sumando los
 * tiempos acumulados de la mejor pasada de cada trozo. Devuelve una [Pasada] normal, así que `Fantasma` y el delta la
 * usan igual que al récord.
 */
object FantasmaIdeal {
    /** Longitud máxima (m) de un trozo sin pasada que se rellena en lugar de invalidar la referencia. */
    const val HUECO_MAX_M = 500.0

    /**
     * Pasada ideal de [trozos] (consecutivos, de la salida a la meta) para el tramo compuesto [tramoId], con la
     * distancia acumulada de todos los trozos y la suma de sus tiempos.
     *
     * - **Falta la pasada de un trozo largo (más de [HUECO_MAX_M])**: null, no la parte hasta ese trozo. Una referencia
     *   que acaba a medias haría que el delta, tras ese punto, comparase contra una meta falsa; null deja claro que
     *   no hay fantasma ideal completo.
     * - **Hueco de hasta [HUECO_MAX_M] m sin pasada**: se interpola a la velocidad media de los trozos vecinos con
     *   pasada (el anterior y el siguiente más cercanos; solo uno si el hueco está en un extremo): la distancia
     *   total entre su tiempo total, no la media de las velocidades. Es un error pequeño y acotado, y mejor que
     *   descartar toda la referencia por unos metros sin datos.
     * - Null también si no hay trozos, ninguno tiene pasada, o alguna pasada no cubre su trozo.
     *
     * [huecoMaxM] sustituye a [HUECO_MAX_M]: la ruta guiada (siempre con fantasma) rellena huecos de cualquier tamaño.
     */
    fun de(
        tramoId: String,
        trozos: List<TrozoIdeal>,
        huecoMaxM: Double = HUECO_MAX_M,
    ): Pasada? {
        val duraciones = duracionesCompletas(trozos, huecoMaxM) ?: return null
        val marcas = ArrayList<MarcaTiempo>()
        var distanciaM = 0.0
        var tiempoMs = 0L
        marcas.add(MarcaTiempo(0.0, 0L))
        trozos.forEachIndexed { i, trozo ->
            val pasada = trozo.pasada
            if (pasada != null) {
                val t0 = Math.round(requireNotNull(pasada.tiempoEn(trozo.desdeM)))
                val fin = trozo.desdeM + trozo.longitudM
                for (marca in pasada.tiempos) {
                    if (marca.distanciaM <= trozo.desdeM || marca.distanciaM >= fin) continue
                    // El redondeo de los extremos puede sacar la marca 1 ms del trozo: se acota para ser monótona.
                    val local = (marca.tMs - t0).coerceIn(0L, duraciones[i])
                    marcas.add(MarcaTiempo(distanciaM + marca.distanciaM - trozo.desdeM, tiempoMs + local))
                }
            }
            distanciaM += trozo.longitudM
            tiempoMs += duraciones[i]
            marcas.add(MarcaTiempo(distanciaM, tiempoMs))
        }
        return Pasada(tramoId, marcas, tiempoMs)
    }

    /**
     * Duración (ms) de cada trozo (la de su pasada, o la interpolada si es un hueco admisible); null si no hay ninguna
     * pasada, alguna no cubre su trozo o algún hueco no se puede rellenar.
     */
    private fun duracionesCompletas(
        trozos: List<TrozoIdeal>,
        huecoMaxM: Double,
    ): List<Long>? {
        val propias = trozos.map { duracionMs(it) }
        // Una pasada que no cubre su trozo invalida la referencia (no se confunde con «sin pasada»).
        val validas =
            trozos.any { it.pasada != null } && trozos.indices.none { trozos[it].pasada != null && propias[it] == null }
        val completas =
            if (validas) {
                trozos.indices.map {
                    propias[it] ?: duracionHueco(
                        trozos,
                        propias,
                        it,
                        huecoMaxM,
                    )
                }
            } else {
                emptyList()
            }
        return if (!validas || completas.any { it == null }) null else completas.filterNotNull()
    }

    /** Duración (ms) de la pasada en su trozo; null sin pasada o si esta no cubre el trozo. */
    private fun duracionMs(trozo: TrozoIdeal): Long? {
        val pasada = trozo.pasada ?: return null
        val t0 = pasada.tiempoEn(trozo.desdeM)
        val t1 = pasada.tiempoEn(trozo.desdeM + trozo.longitudM)
        return if (t0 == null || t1 == null) null else Math.round(t1) - Math.round(t0)
    }

    /** Duración del trozo [i] sin pasada a la velocidad media de sus vecinos con pasada; null si no se puede. */
    private fun duracionHueco(
        trozos: List<TrozoIdeal>,
        duraciones: List<Long?>,
        i: Int,
        huecoMaxM: Double,
    ): Long? {
        val vecinos =
            if (trozos[i].longitudM > huecoMaxM) {
                emptyList<Int>()
            } else {
                listOfNotNull(
                    (i - 1 downTo 0).firstOrNull { duraciones[it] != null },
                    (i + 1 until trozos.size).firstOrNull { duraciones[it] != null },
                )
            }
        val metros = vecinos.sumOf { trozos[it].longitudM }
        val ms = vecinos.sumOf { requireNotNull(duraciones[it]) }
        return if (vecinos.isEmpty() || ms <= 0L) null else Math.round(trozos[i].longitudM * ms / metros)
    }
}
