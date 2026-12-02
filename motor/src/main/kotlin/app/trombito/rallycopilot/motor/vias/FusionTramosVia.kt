package app.trombito.rallycopilot.motor.vias

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.TrazaMetros

/** Puente entre dos extremos separados por un hueco: los puntos intermedios de la carretera, o null si no se conocen. */
fun interface PuenteHueco {
    /** Puntos de la geometría de la vía entre [desde] y [hasta] (ambos excluidos), en el sentido de la marcha. */
    fun puntos(
        desde: PuntoGeo,
        hasta: PuntoGeo,
    ): List<PuntoGeo>?
}

/**
 * Un trozo original dentro del tramo unido. [desplazamientoM] es dónde empieza sobre la traza unida (sus pasadas se
 * reubican sumando este desplazamiento a sus metros) y [hastaM] dónde acaba. [id] es el del tramo guardado, o
 * [FusionTramosVia.ID_NUEVO] si es el trozo nuevo ([esNuevo]).
 */
data class SectorFusionVia(
    val id: String,
    val desplazamientoM: Double,
    val hastaM: Double,
    val esNuevo: Boolean,
) {
    val longitudM: Double get() = hastaM - desplazamientoM
}

/**
 * Un tramo unido: los trozos [sectores] (en orden de marcha) sobre la [traza] unida. [tramoUnido] es el tramo de vía
 * resultante (desde 0 hasta [longitudM], con el PK del primer y del último trozo) para nombrarlo con [nombreTramoVia].
 */
data class GrupoFusionVia(
    val idVia: String,
    val sentido: SentidoVia,
    val sectores: List<SectorFusionVia>,
    val traza: List<PuntoGeo>,
    val tramoUnido: TramoVia,
) {
    val longitudM: Double get() = tramoUnido.hastaM

    val ids: List<String> get() = sectores.map { it.id }

    val incluyeNuevo: Boolean get() = sectores.any { it.esNuevo }

    /**
     * Límites de sector en metros sobre la traza unida: uno por trozo, en orden; el sector i va de `limites[i-1]` (0 el
     * primero) a `limites[i]`, de modo que el hueco previo a un trozo cae en su sector. Si un trozo queda contenido en
     * otro, su límite repite el anterior (sector vacío). El último es siempre [longitudM].
     */
    val limitesSectorM: List<Double>
        get() {
            var maximo = 0.0
            return sectores.mapIndexed { i, s ->
                maximo = if (i == sectores.lastIndex) longitudM else maxOf(maximo, s.hastaM)
                maximo
            }
        }
}

/** Plan de fusión: los [grupos] (de al menos dos trozos) que hay que unir. Lo que no está en un grupo se queda como está. */
data class PlanFusionVia(
    val grupos: List<GrupoFusionVia>,
) {
    /** El grupo que absorbe el trozo nuevo; null si el trozo no se une a nada (es un tramo nuevo). */
    val grupoDelNuevo: GrupoFusionVia? get() = grupos.firstOrNull { it.incluyeNuevo }
}

/**
 * Fusión de tramos de vía «que crecen»: dos tramos de la misma carretera ([TramoVia.idVia]) y sentido que se solapan o
 * están separados por un hueco de como mucho [huecoMaxM] (rotondas sin ref, cruces) son uno solo, y un trozo nuevo que
 * alarga uno existente lo alarga. Los trozos originales pasan a ser sectores del tramo unido.
 *
 * - Todo es **geométrico** (como [EmparejadorTramosVia]): los PK no intervienen porque dependen del eje de OSM. Se
 *   supone que cada [TramoVia.trazado] está en el orden de marcha. Los tramos con menos de dos puntos de traza, sin
 *   idVia, o con sentido distinto ([SentidoVia] iguales; `DESCONOCIDO` solo se une con `DESCONOCIDO`) nunca se unen.
 * - Solape: un trozo se solapa con otro si algún vértice suyo queda a menos de 30 m del trazado del otro. La traza
 *   unida no duplica geometría: del trozo que alarga solo se añade la parte que no cae sobre lo ya cubierto
 *   (delante o detrás); uno contenido en otro no añade nada.
 * - Hueco: sin solape, si el extremo de uno está a ≤ [huecoMaxM] en línea recta del inicio del otro, se unen; el hueco
 *   se cierra con los puntos que dé [puente] (la geometría disponible de la carretera) o, si no los hay, con un segmento
 *   recto entre los dos extremos.
 * - La unión es transitiva (A-B y B-C unen A-B-C aunque A y C no se toquen) y no depende del orden de entrada.
 *
 * Pura y determinista: no toca disco ni Room.
 */
class FusionTramosVia(
    private val huecoMaxM: Double = HUECO_MAX_M,
    private val puente: PuenteHueco? = null,
) {
    private class Pieza(
        val id: String,
        val tramo: TramoVia,
        val esNuevo: Boolean,
    )

    /** Plan para unir los [guardados] entre sí y con el [nuevo] trozo (que aparece como [ID_NUEVO]). */
    fun fusionar(
        guardados: List<TramoViaGuardado>,
        nuevo: TramoVia? = null,
    ): PlanFusionVia {
        val piezas =
            guardados.map { Pieza(it.id, it.tramo, false) } + listOfNotNull(nuevo?.let { Pieza(ID_NUEVO, it, true) })
        val grupos =
            piezas
                .filter { it.tramo.idVia != null && it.tramo.trazado.size >= 2 }
                .groupBy { Pair(it.tramo.idVia, it.tramo.sentido) }
                .values
                .flatMap { agrupar(it) }
        return PlanFusionVia(grupos)
    }

    private fun agrupar(piezas: List<Pieza>): List<GrupoFusionVia> {
        val pendientes = piezas.toMutableList()
        val grupos = mutableListOf<GrupoFusionVia>()
        while (pendientes.isNotEmpty()) {
            val semilla = pendientes.removeAt(0)
            var traza = semilla.tramo.trazado
            val miembros = mutableListOf(semilla)
            while (true) {
                val (pieza, unida) =
                    pendientes.firstNotNullOfOrNull { p -> unir(traza, p.tramo.trazado)?.let { p to it } } ?: break
                pendientes.remove(pieza)
                miembros += pieza
                traza = unida
            }
            if (miembros.size >= 2) grupos += construirGrupo(miembros, traza)
        }
        return grupos
    }

    /** Traza unida de [u] (lo ya unido) y [q]; null si no se solapan ni están a ≤ [huecoMaxM]. */
    private fun unir(
        u: List<PuntoGeo>,
        q: List<PuntoGeo>,
    ): List<PuntoGeo>? {
        val sobreU = TrazaMetros(u)
        val cubiertos = q.map { cerca(sobreU, it) }
        val primero = cubiertos.indexOf(true)
        if (primero < 0) {
            val sobreQ = TrazaMetros(q)
            return if (cerca(sobreQ, u.first()) && cerca(sobreQ, u.last())) q else unirPorHueco(u, q)
        }
        val porDelante = primero > 0
        val ultimo = cubiertos.lastIndexOf(true)
        val porDetras = ultimo < q.lastIndex
        return when {
            porDelante && porDetras -> q
            porDetras -> u + q.subList(ultimo + 1, q.size)
            porDelante -> q.subList(0, primero) + u
            else -> u
        }
    }

    private fun unirPorHueco(
        u: List<PuntoGeo>,
        q: List<PuntoGeo>,
    ): List<PuntoGeo>? {
        val huecoDetras = u.last().distanciaA(q.first())
        val huecoDelante = q.last().distanciaA(u.first())
        return when {
            minOf(huecoDetras, huecoDelante) > huecoMaxM -> null
            huecoDetras <= huecoDelante -> u + cierre(u.last(), q.first()) + q
            else -> q + cierre(q.last(), u.first()) + u
        }
    }

    private fun cierre(
        desde: PuntoGeo,
        hasta: PuntoGeo,
    ): List<PuntoGeo> = puente?.puntos(desde, hasta).orEmpty()

    private fun cerca(
        traza: TrazaMetros,
        punto: PuntoGeo,
    ): Boolean = (traza.proyectar(punto)?.distanciaM ?: Double.POSITIVE_INFINITY) <= CERCANIA_M

    private fun construirGrupo(
        miembros: List<Pieza>,
        traza: List<PuntoGeo>,
    ): GrupoFusionVia {
        val unida = TrazaMetros(traza)
        val ordenados =
            miembros
                .map { p ->
                    val desde = unida.proyectar(p.tramo.trazado.first())?.metros ?: 0.0
                    val hasta = unida.proyectar(p.tramo.trazado.last())?.metros ?: desde
                    p to SectorFusionVia(p.id, desde, maxOf(desde, hasta), p.esNuevo)
                }.sortedWith(compareBy({ it.second.desplazamientoM }, { it.second.hastaM }))
        val tramos = ordenados.map { it.first.tramo }
        val sectores = ordenados.map { it.second }
        val primero = tramos.first()
        val ultimo = ordenados.maxBy { it.second.hastaM }.first.tramo
        val sinPk = primero.pkDesde == null || ultimo.pkHasta == null
        val unido =
            TramoVia(
                ref = tramos.firstNotNullOfOrNull { it.ref },
                nombreVia = tramos.firstNotNullOfOrNull { it.nombreVia },
                desdeM = 0.0,
                hastaM = unida.longitudM,
                pkDesde = if (sinPk) null else primero.pkDesde,
                pkHasta = if (sinPk) null else ultimo.pkHasta,
                sentido = primero.sentido,
                destino = ultimo.destino ?: tramos.asReversed().firstNotNullOfOrNull { it.destino },
                trazado = traza,
                pkEstimado = tramos.any { it.pkEstimado },
            )
        return GrupoFusionVia(requireNotNull(unido.idVia), unido.sentido, sectores, traza, unido)
    }

    companion object {
        /** Id con el que aparece el trozo nuevo en el plan. */
        const val ID_NUEVO = "<nuevo>"

        /** Hueco máximo (m, en línea recta) entre dos trozos para unirlos. */
        const val HUECO_MAX_M = 500.0

        /** Distancia a la que un punto cuenta como sobre el trazado de otro trozo. */
        private const val CERCANIA_M = 30.0
    }
}
