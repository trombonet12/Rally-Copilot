package app.trombito.rallycopilot.motor.tramos

/** Trecho de camino sin tramo conocido entre dos tramos de una sección: metros desde el inicio del camino. */
data class HuecoEnCamino(
    val desdeM: Double,
    val hastaM: Double,
) {
    val longitudM: Double get() = hastaM - desdeM
}

/**
 * Sección de la ruta guiada: tramos conocidos consecutivos que se cronometran como uno solo. [tramos] van ordenados por
 * [TramoEnCamino.desdeM], sin solaparse; [desdeM] es la salida del primero y [hastaM] la meta del último (metros desde
 * el inicio del camino). Lo desconocido antes, después o entre secciones queda fuera.
 *
 * [id] es estable (ids de los tramos unidos con «+»): sirve para guardar más adelante la pasada real de la sección
 * completa. Una sección de un solo tramo tiene como id el del tramo.
 */
data class SeccionEnCamino(
    val tramos: List<TramoEnCamino>,
) {
    init {
        require(tramos.isNotEmpty()) { "Una sección tiene al menos un tramo" }
    }

    val desdeM: Double get() = tramos.first().desdeM
    val hastaM: Double get() = tramos.last().hastaM
    val longitudM: Double get() = hastaM - desdeM

    val id: String get() = tramos.joinToString("+") { it.tramoId }

    /** Huecos sin tramo conocido entre tramos consecutivos (de longitud mayor que 0), en orden. */
    val huecos: List<HuecoEnCamino>
        get() =
            tramos
                .zipWithNext { previo, siguiente -> HuecoEnCamino(previo.hastaM, siguiente.desdeM) }
                .filter { it.longitudM > 0.0 }
}

/**
 * Agrupa [tramos] (los de `TramosEnCamino.sobre`, en cualquier orden) en secciones continuas.
 *
 * Regla de unión: un tramo se une al anterior de la sección si
 * - no se solapa con él más de [SOLAPE_TOLERADO_M] (el muestreo cada 10 m deja solapes de unos metros entre tramos
 *   contiguos) y el hueco entre ambos es de [huecoMaxM] m o menos, y
 * - el anterior acaba en su meta real ([TramoEnCamino.acabaEnMeta]) y el siguiente empieza en su salida real
 *   ([TramoEnCamino.empiezaEnSalida]): solo así la pasada de la sección encadena tramos completos.
 *
 * Por tanto el primero de una sección puede no empezar en su salida (la ruta entra por mitad del tramo) y el último
 * puede no acabar en su meta; los de en medio, ambas. Un tramo solo es una sección válida. Ordena por `desdeM` y, a
 * igualdad, por id: determinista. Pura.
 */
fun secciones(
    tramos: List<TramoEnCamino>,
    huecoMaxM: Double = FantasmaIdeal.HUECO_MAX_M,
): List<SeccionEnCamino> {
    val resultado = mutableListOf<SeccionEnCamino>()
    var actual = mutableListOf<TramoEnCamino>()
    for (t in tramos.sortedWith(compareBy({ it.desdeM }, { it.tramoId }))) {
        val previo = actual.lastOrNull()
        if (previo != null && !unibles(previo, t, huecoMaxM)) {
            resultado += SeccionEnCamino(actual)
            actual = mutableListOf()
        }
        actual += t
    }
    if (actual.isNotEmpty()) resultado += SeccionEnCamino(actual)
    return resultado
}

private fun unibles(
    previo: TramoEnCamino,
    siguiente: TramoEnCamino,
    huecoMaxM: Double,
): Boolean {
    val huecoM = siguiente.desdeM - previo.hastaM
    return huecoM in -SOLAPE_TOLERADO_M..huecoMaxM && previo.acabaEnMeta && siguiente.empiezaEnSalida
}

/** Solape entre dos tramos contiguos que aún se considera «seguidos» (como `EXTREMO_TOLERANCIA_M` de [TramosEnCamino]). */
const val SOLAPE_TOLERADO_M = 30.0

/**
 * Trozos de [seccion] para [FantasmaIdeal.de]: cada tramo con su mejor pasada (`mejores(tramoId)`, null si no hay) y,
 * entre tramos, cada hueco como trozo sin pasada de su longitud.
 *
 * El trozo de un tramo mide lo que la ruta recorre de él en su propia distancia (`tramoHastaM - tramoDesdeM`) y
 * arranca en `tramoDesdeM` de su pasada, de modo que un tramo recortado usa solo el trozo recorrido. Si esa
 * extensión no es positiva se usa la longitud sobre el camino.
 */
fun trozosIdeales(
    seccion: SeccionEnCamino,
    mejores: (tramoId: String) -> Pasada?,
): List<TrozoIdeal> {
    val trozos = mutableListOf<TrozoIdeal>()
    seccion.tramos.forEachIndexed { i, t ->
        if (i > 0) {
            val huecoM = t.desdeM - seccion.tramos[i - 1].hastaM
            if (huecoM > 0.0) trozos += TrozoIdeal(huecoM, null)
        }
        val propiaM = t.tramoHastaM - t.tramoDesdeM
        trozos +=
            TrozoIdeal(
                longitudM = if (propiaM > 0.0) propiaM else t.longitudM,
                pasada = mejores(t.tramoId),
                desdeM = t.tramoDesdeM.coerceAtLeast(0.0),
            )
    }
    return trozos
}
