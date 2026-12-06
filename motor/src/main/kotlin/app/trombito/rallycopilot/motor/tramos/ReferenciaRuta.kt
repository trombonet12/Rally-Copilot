package app.trombito.rallycopilot.motor.tramos

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Un trozo de tramo guardado que la ruta guiada recorre ([trozo]) y las pasadas que se tienen de él, en la distancia
 * del propio tramo: [record] (su mejor pasada) y [media] (la media de las suyas, si hay al menos dos). [esViaje] marca
 * el viaje elegido como referencia de la ruta; el resto son tramos de vía. [tramoMetaM] es la meta real del tramo (m
 * desde su salida): ahí se cierra su pasada.
 */
data class FuenteEnRuta(
    val trozo: TramoEnCamino,
    val record: Pasada,
    val media: Pasada? = null,
    val esViaje: Boolean = false,
    val tramoMetaM: Double = trozo.tramoHastaM,
)

private const val TOLERANCIA_MEDIA_MS = 1.0

/** Si la [media] coincide con el [record] (con holgura de redondeo): no aporta una referencia distinta. */
private fun igualARecord(
    media: Pasada,
    record: Pasada,
): Boolean =
    media.tiempos.all { m -> record.tiempoEn(m.distanciaM)?.let { abs(it - m.tMs) <= TOLERANCIA_MEDIA_MS } == true }

/**
 * La referencia de una ruta guiada: el tramo cronometrado «ruta» que va de [desdeM] a [hastaM] (metros desde el inicio
 * de la ruta), con su pasada récord [record] y, si distinta, la media [media]. Ambas están en la distancia del tramo
 * (0 en [desdeM]) y acaban en su meta (10 m antes de [hastaM]). [cortesVia] da, para cada tramo de vía de la ruta, los
 * metros desde [desdeM] donde se cierra su pasada (null si cae pegado a un extremo: sin parcial).
 */
class ReferenciaRuta(
    val id: String,
    val desdeM: Double,
    val hastaM: Double,
    val record: Pasada,
    val media: Pasada?,
    val cortesVia: Map<String, Double?>,
) {
    val longitudM: Double get() = hastaM - desdeM
}

/**
 * Construye el fantasma de una ruta guiada (siempre lo hay si se conoce algo de ella): el récord es lo mejor de lo
 * conocido por trozo, y la media su equivalente con las pasadas medias.
 *
 * - **Fuentes**: el viaje anterior que cubre más ruta ([elegirViaje]) y los tramos de vía conocidos. Cada una cubre un
 *   intervalo de la ruta ([TramoEnCamino.desdeM]..[TramoEnCamino.hastaM]) acotado a lo que su pasada llega a medir.
 * - **Mejor por trozo**: el camino se parte en los extremos de todos los intervalos; en cada trozo manda la fuente que
 *   lo recorrió en menos tiempo (a igualdad, el viaje). Los trozos seguidos de una misma fuente se unen.
 * - **Huecos**: lo que no cubre ninguna fuente entre dos conocidas se rellena a la velocidad media de las vecinas, sea
 *   cual sea su tamaño ([FantasmaIdeal.de]): el fantasma no se rompe. Antes de lo primero conocido y después de lo
 *   último no hay fantasma: el tramo «ruta» empieza y acaba en lo conocido.
 *
 * Pura y determinista.
 */
object ReferenciaDeRuta {
    /** Trozo mínimo (m) para contar como pieza o como hueco. */
    const val PIEZA_MIN_M = 1.0

    /** Diferencia (m) de cobertura bajo la cual dos viajes cubren «lo mismo» y decide el mejor tiempo. */
    const val TOLERANCIA_COBERTURA_M = 50.0

    /** Un corte de tramo de vía a menos de esto (m) de un extremo no da parcial: lo cierra la meta. */
    private const val EXTREMO_CORTE_M = 30.0

    private const val EPS_M = 1e-6
    private const val ID_MAX = 120

    /** Un trozo de ruta (metros desde su inicio) que recorre [fuente] como [util]. */
    private class Pieza(
        val util: Util,
        val desdeM: Double,
        val hastaM: Double,
    )

    /** Intervalo de ruta que [fuente] cubre de verdad y cómo pasar de metros de ruta a metros de su pasada. */
    private class Util(
        val fuente: FuenteEnRuta,
        val desdeM: Double,
        val hastaM: Double,
        val k: Double,
    ) {
        private val primera =
            fuente.record.tiempos
                .first()
                .distanciaM
        private val ultima =
            fuente.record.tiempos
                .last()
                .distanciaM - EPS_M

        /** Metros de la pasada de [fuente] al llegar a [rutaM] (acotado a lo que cubre). */
        fun enPasada(rutaM: Double): Double =
            (fuente.trozo.tramoDesdeM + (rutaM - fuente.trozo.desdeM) * k).coerceIn(primera, ultima)

        /** Tiempo (ms) que tardó en [desdeM]..[hastaM] de la ruta; null si la pasada no lo cubre. */
        fun duracionMs(
            desdeM: Double,
            hastaM: Double,
        ): Double? {
            val t0 = fuente.record.tiempoEn(enPasada(desdeM))
            val t1 = fuente.record.tiempoEn(enPasada(hastaM))
            return if (t0 == null || t1 == null) null else t1 - t0
        }

        /** Si [media] cubre el trozo [a]..[b] de la pasada (con holgura de redondeo). */
        fun mediaCubre(
            a: Double,
            b: Double,
        ): Boolean {
            val m = fuente.media ?: return false
            return m.tiempos.size >= 2 && m.tiempos.first().distanciaM <= a && m.tiempos.last().distanciaM - EPS_M >= b
        }
    }

    /**
     * El id del viaje que cubre más ruta entre los [candidatos] (los de `TramosEnCamino.sobre`; solo cuentan los que
     * tienen pasada, [mejor]); null si ninguno. Con una cobertura equivalente (± [TOLERANCIA_COBERTURA_M]) gana el que
     * la recorrió en menos tiempo y, a igualdad, el de menor id.
     */
    fun elegirViaje(
        candidatos: List<TramoEnCamino>,
        mejor: (String) -> Pasada?,
    ): String? {
        val porId = candidatos.groupBy { it.tramoId }.filterKeys { mejor(it) != null }
        val cobertura = porId.mapValues { (_, trozos) -> trozos.sumOf { it.longitudM } }
        val maxima = cobertura.values.maxOrNull() ?: return null
        val empatados = porId.keys.filter { cobertura.getValue(it) >= maxima - TOLERANCIA_COBERTURA_M }
        return empatados.minWithOrNull(
            compareBy({ tiempoEnSusTrozos(porId.getValue(it), mejor(it)) }, { it }),
        )
    }

    private fun tiempoEnSusTrozos(
        trozos: List<TramoEnCamino>,
        pasada: Pasada?,
    ): Double {
        if (pasada == null) return Double.MAX_VALUE
        return trozos.sumOf { t ->
            val t0 = pasada.tiempoEn(t.tramoDesdeM.coerceIn(0.0, pasada.tiempos.last().distanciaM))
            val t1 = pasada.tiempoEn(t.tramoHastaM.coerceIn(0.0, pasada.tiempos.last().distanciaM))
            if (t0 == null || t1 == null) Double.MAX_VALUE / trozos.size else t1 - t0
        }
    }

    /** La referencia de la ruta con las [fuentes] dadas (en cualquier orden); null si no sirve ninguna. */
    fun construir(fuentes: List<FuenteEnRuta>): ReferenciaRuta? {
        val utiles = fuentes.mapNotNull(::util)
        val piezas = unir(partir(utiles))
        val id = idDe(piezas)
        val record = piezas.takeIf { it.isNotEmpty() }?.let { cadena(id, it, usarMedia = false) } ?: return null
        val desdeM = piezas.first().desdeM
        val hastaM = piezas.last().hastaM
        val media = cadena(id, piezas, usarMedia = true)
        val factor = (hastaM - desdeM) / record.tiempos.last().distanciaM
        val metaM = Tramo.metaDe(hastaM - desdeM)
        val recordFinal = ajustar(record, factor, metaM)
        val mediaFinal = media?.let { ajustar(it, factor, metaM) }?.takeUnless { m -> igualARecord(m, recordFinal) }
        return ReferenciaRuta(
            id = id,
            desdeM = desdeM,
            hastaM = hastaM,
            record = recordFinal,
            media = mediaFinal,
            cortesVia = cortes(utiles, desdeM, factor, metaM),
        )
    }

    private fun util(f: FuenteEnRuta): Util? {
        val t = f.trozo
        val propiaM = t.tramoHastaM - t.tramoDesdeM
        val rutaM = t.hastaM - t.desdeM
        val k = if (propiaM > 0.0 && rutaM > 0.0) propiaM / rutaM else 1.0
        val marcas = f.record.tiempos
        if (marcas.size < 2) return null
        val desde = max(t.desdeM, t.desdeM + (marcas.first().distanciaM - t.tramoDesdeM) / k)
        val hasta = min(t.hastaM, t.desdeM + (marcas.last().distanciaM - EPS_M - t.tramoDesdeM) / k)
        return if (hasta - desde >= PIEZA_MIN_M) Util(f, desde, hasta, k) else null
    }

    /** Trozos entre los extremos de todos los intervalos, cada uno con la fuente que lo hizo en menos tiempo. */
    private fun partir(utiles: List<Util>): List<Pieza> {
        val extremos = utiles.flatMap { listOf(it.desdeM, it.hastaM) }.distinct().sorted()
        val piezas = ArrayList<Pieza>()
        for ((a, b) in extremos.zipWithNext()) {
            if (b - a < PIEZA_MIN_M) continue
            val candidatas = utiles.filter { it.desdeM <= a + EPS_M && it.hastaM >= b - EPS_M }
            val mejor =
                candidatas
                    .withIndex()
                    .filter { it.value.duracionMs(a, b) != null }
                    .minWithOrNull(
                        compareBy<IndexedValue<Util>>(
                            { it.value.duracionMs(a, b) ?: Double.MAX_VALUE },
                            { !it.value.fuente.esViaje },
                            { it.index },
                        ),
                    )?.value
            if (mejor != null) piezas += Pieza(mejor, a, b)
        }
        return piezas
    }

    /** Une las piezas seguidas de una misma fuente. */
    private fun unir(piezas: List<Pieza>): List<Pieza> {
        val unidas = ArrayList<Pieza>()
        for (p in piezas) {
            val previa = unidas.lastOrNull()
            if (previa != null && previa.util === p.util && abs(p.desdeM - previa.hastaM) < EPS_M) {
                unidas[unidas.lastIndex] = Pieza(previa.util, previa.desdeM, p.hastaM)
            } else {
                unidas += p
            }
        }
        return unidas
    }

    /** Ids de los tramos usados en orden, con «+»; si es muy largo, un resumen estable. */
    private fun idDe(piezas: List<Pieza>): String {
        val unido = piezas.map { it.util.fuente.trozo.tramoId }.distinct().joinToString("+")
        return if (unido.length <= ID_MAX) unido else "ruta:" + Integer.toHexString(unido.hashCode())
    }

    /** La pasada encadenada de las piezas, en metros de pasada (los huecos, en metros de ruta); null si no sale. */
    private fun cadena(
        id: String,
        piezas: List<Pieza>,
        usarMedia: Boolean,
    ): Pasada? {
        val trozos = ArrayList<TrozoIdeal>()
        var cursorM = piezas.first().desdeM
        var conMedia = false
        for (p in piezas) {
            if (p.desdeM - cursorM >= PIEZA_MIN_M) trozos += TrozoIdeal(p.desdeM - cursorM, null)
            val a = p.util.enPasada(p.desdeM)
            val b = p.util.enPasada(p.hastaM)
            if (b - a > 0.0) {
                val delMedia = usarMedia && p.util.mediaCubre(a, b)
                conMedia = conMedia || delMedia
                trozos += TrozoIdeal(b - a, if (delMedia) p.util.fuente.media else p.util.fuente.record, a)
            }
            cursorM = p.hastaM
        }
        val sirve = trozos.any { it.pasada != null } && (!usarMedia || conMedia)
        return if (sirve) FantasmaIdeal.de(id, trozos, huecoMaxM = Double.POSITIVE_INFINITY) else null
    }

    /** Escala las distancias de [p] a metros de ruta y la corta en la meta [metaM]. */
    private fun ajustar(
        p: Pasada,
        factor: Double,
        metaM: Double,
    ): Pasada {
        val escalada = Pasada(p.tramoId, p.tiempos.map { MarcaTiempo(it.distanciaM * factor, it.tMs) }, p.totalMs)
        val t = escalada.tiempoEn(metaM) ?: return escalada
        val total = Math.round(t)
        val marcas = escalada.tiempos.filter { it.distanciaM < metaM - EPS_M } + MarcaTiempo(metaM, total)
        return Pasada(p.tramoId, marcas, total)
    }

    /** Dónde se cierra la pasada de cada tramo de vía: metros desde el inicio de la ruta recorrida. */
    private fun cortes(
        utiles: List<Util>,
        desdeM: Double,
        factor: Double,
        metaM: Double,
    ): Map<String, Double?> =
        utiles
            .filter { !it.fuente.esViaje }
            .associate { u ->
                val t = u.fuente.trozo
                val corteM = (t.desdeM + (u.fuente.tramoMetaM - t.tramoDesdeM) / u.k - desdeM) * factor
                val dentro = t.acabaEnMeta && corteM > EXTREMO_CORTE_M && corteM < metaM - EXTREMO_CORTE_M
                t.tramoId to (if (dentro) corteM else null)
            }
}
