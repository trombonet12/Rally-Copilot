package app.trombito.rallycopilot.motor.rejilla

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.DetectorTramo
import app.trombito.rallycopilot.motor.tramos.EventoTramo
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import kotlin.math.cos

/** La celda que se recorre ahora: [progresoM] metros desde su salida y [parcialMs] tiempo desde que se cruzó. */
data class CeldaSiguiendo(
    val celda: CeldaRejilla,
    val progresoM: Double,
    val parcialMs: Long,
)

/**
 * Sigue en vivo, durante una conducción, por cuál celda de la rejilla se va (la versión en directo de
 * [CeldasRecorridas]). Cada celda es un tramo de referencia del [DetectorTramo]: se entra al cruzar su salida con rumbo
 * compatible, se avanza sobre su traza y se sale al cruzar la meta o al desviarse (sin pasada). Solo se vigilan las
 * celdas cuya salida cae en un recuadro de [VENTANA_M] alrededor de la posición: el detector se rehace cuando la
 * conducción se aleja más de [RECONSTRUIR_M] del centro del recuadro y no hay ninguna celda en curso, y también al
 * cruzar la meta de una celda (las siguientes empiezan donde acaba esta y pueden estar lejos de la ventana vieja).
 * No es concurrente. Nunca guarda ni registra coordenadas más allá del último centro de ventana.
 */
class SeguidorCeldas(
    celdas: List<CeldaRejilla>,
) {
    private val unicas: List<CeldaRejilla> = celdas.distinctBy { it.id }
    private var ahoraMs = 0L
    private var detector: DetectorTramo? = null
    private var centro: PuntoGeo? = null
    private var previa: Fijacion? = null
    private var celdasEnVentana: Map<String, CeldaRejilla> = emptyMap()

    /** Ids de las celdas en curso (entradas y sin cerrar), la más reciente al final. */
    private val enCurso = LinkedHashSet<String>()

    /** Incorpora una fijación (en orden temporal) y devuelve la celda en curso (la última en que se entró) o null. */
    fun alFijar(f: Fijacion): CeldaSiguiendo? {
        ahoraMs = f.tiempoMs
        var actual = detector
        if (actual == null || (actual.idsActivos.isEmpty() && lejosDelCentro(f.punto))) {
            actual = abrirVentana(f, emptySet())
        }
        val terminadas = procesar(actual.alFijar(f))
        if (terminadas.isNotEmpty() && enCurso.isEmpty() && actual.idsActivos.isEmpty()) {
            // Meta cruzada: la ventana se recentra aquí, sin volver a ofrecer las celdas recién terminadas.
            actual = abrirVentana(f, terminadas)
            procesar(actual.alFijar(f))
        }
        previa = f
        return actual()
    }

    private fun lejosDelCentro(punto: PuntoGeo): Boolean = centro?.let { it.distanciaA(punto) > RECONSTRUIR_M } ?: true

    private fun abrirVentana(
        f: Fijacion,
        excluidas: Set<String>,
    ): DetectorTramo {
        centro = f.punto
        val cercanas = cercanas(f.punto).filter { it.id !in excluidas }
        celdasEnVentana = cercanas.associateBy { it.id }
        val nuevo = DetectorTramo(cercanas.map { it.comoTramo() }, reloj = { ahoraMs })
        detector = nuevo
        // El detector nuevo necesita la fijación anterior para conocer el rumbo de marcha al entrar.
        previa?.let { p -> procesar(nuevo.alFijar(p)) }
        return nuevo
    }

    /** Celdas cuya salida cae en el recuadro de [VENTANA_M] alrededor de [punto]. */
    private fun cercanas(punto: PuntoGeo): List<CeldaRejilla> {
        val dLat = VENTANA_M / METROS_POR_GRADO
        val dLon = VENTANA_M / (METROS_POR_GRADO * cos(Math.toRadians(punto.lat)).coerceAtLeast(MIN_COS))
        return unicas.filter {
            val salida = it.traza.first()
            salida.lat in (punto.lat - dLat)..(punto.lat + dLat) && salida.lon in (punto.lon - dLon)..(punto.lon + dLon)
        }
    }

    /** Anota entradas y salidas; devuelve los ids de las celdas cuya meta se cruzó. */
    private fun procesar(eventos: List<EventoTramo>): Set<String> {
        val terminadas = HashSet<String>()
        for (evento in eventos) {
            when (evento) {
                is EventoTramo.Entrada -> {
                    enCurso.remove(evento.tramoId)
                    enCurso.add(evento.tramoId)
                }

                is EventoTramo.Abandono -> {
                    enCurso.remove(evento.tramoId)
                }

                is EventoTramo.Completado -> {
                    enCurso.remove(evento.tramoId)
                    terminadas += evento.tramoId
                }

                is EventoTramo.Corte -> {
                    Unit
                }
            }
        }
        return terminadas
    }

    private fun actual(): CeldaSiguiendo? {
        val id = enCurso.lastOrNull()
        val celda = id?.let { celdasEnVentana[it] }
        val cronometro = id?.let { detector?.cronometro(it) }
        return if (celda == null || cronometro == null) {
            null
        } else {
            CeldaSiguiendo(celda, cronometro.progresoM, cronometro.transcurridoMs())
        }
    }

    companion object {
        /** Semilado (m) del recuadro alrededor de la posición con las celdas vigiladas. */
        const val VENTANA_M = 4000.0

        /** Distancia (m) al centro de la ventana a partir de la cual se rehace (si no hay celda en curso). */
        const val RECONSTRUIR_M = 1000.0

        private const val METROS_POR_GRADO = 111_320.0
        private const val MIN_COS = 0.01
    }
}
