package app.trombito.rallycopilot.motor.rejilla

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.DetectorTramo
import app.trombito.rallycopilot.motor.tramos.EventoTramo
import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import kotlin.math.cos

/**
 * Una celda recorrida completa: su [pasada] (tiempos relativos a la salida de la celda, `tramoId` = id de la celda) y
 * el instante [inicioMs] en que se cruzó la salida, en el reloj de las fijaciones del recorrido.
 */
data class CeldaRecorrida(
    val celda: CeldaRejilla,
    val pasada: Pasada,
    val inicioMs: Long,
)

/**
 * Qué celdas de la rejilla recorrió un viaje de principio a fin y en su sentido. Cada celda es un tramo de referencia
 * (`CeldaRejilla.comoTramo`) y el recorrido se repite por el detector de tramos guardados ([DetectorTramo]): entra al
 * cruzar la salida con rumbo compatible, sigue la traza y solo da pasada si cruza la meta sin desviarse. Una celda a
 * medias (el viaje empieza o acaba dentro de ella) o recorrida al revés no cuenta. Si se pasa dos veces por una celda,
 * salen dos pasadas, en orden.
 */
object CeldasRecorridas {
    /** Margen (m) alrededor del recorrido para descartar de entrada las celdas que no pueden tocarlo. */
    private const val MARGEN_M = 200.0
    private const val METROS_POR_GRADO = 111_320.0
    private const val MIN_COS = 0.01

    /** Las celdas de [celdas] que [recorrido] (fijaciones en orden temporal) cubre entera, en orden de meta. */
    fun calcular(
        recorrido: List<Fijacion>,
        celdas: List<CeldaRejilla>,
    ): List<CeldaRecorrida> {
        val candidatas = candidatas(recorrido, celdas)
        return if (candidatas.isEmpty()) emptyList() else detectar(recorrido, candidatas)
    }

    private fun detectar(
        recorrido: List<Fijacion>,
        candidatas: List<CeldaRejilla>,
    ): List<CeldaRecorrida> {
        var ahora = 0L
        val detector = DetectorTramo(candidatas.map { it.comoTramo() }, reloj = { ahora })
        val porId = candidatas.associateBy { it.id }
        val inicios = HashMap<String, Long>()
        val resultado = ArrayList<CeldaRecorrida>()
        for (fijacion in recorrido) {
            ahora = fijacion.tiempoMs
            detector.alFijar(fijacion).forEach { registrar(it, porId, inicios, resultado) }
        }
        return resultado
    }

    /** Anota el [evento]: abre o cierra el inicio de una celda y, si se completó, añade su pasada a [resultado]. */
    private fun registrar(
        evento: EventoTramo,
        porId: Map<String, CeldaRejilla>,
        inicios: MutableMap<String, Long>,
        resultado: MutableList<CeldaRecorrida>,
    ) {
        when (evento) {
            is EventoTramo.Entrada -> {
                inicios[evento.tramoId] = evento.tInicioMs
            }

            is EventoTramo.Abandono -> {
                inicios.remove(evento.tramoId)
            }

            is EventoTramo.Completado -> {
                val celda = porId[evento.tramoId]
                val inicio = inicios.remove(evento.tramoId)
                if (celda != null && inicio != null) resultado += CeldaRecorrida(celda, evento.pasada, inicio)
            }

            is EventoTramo.Corte -> {
                Unit
            }
        }
    }

    /** Celdas sin id repetido cuya salida y meta caen dentro del recuadro del recorrido con un margen. */
    private fun candidatas(
        recorrido: List<Fijacion>,
        celdas: List<CeldaRejilla>,
    ): List<CeldaRejilla> {
        if (recorrido.size < 2) return emptyList()
        val latitudes = recorrido.map { it.punto.lat }
        val longitudes = recorrido.map { it.punto.lon }
        val latMin = latitudes.min()
        val latMax = latitudes.max()
        val lonMin = longitudes.min()
        val lonMax = longitudes.max()
        val dLat = MARGEN_M / METROS_POR_GRADO
        val dLon = MARGEN_M / (METROS_POR_GRADO * cos(Math.toRadians((latMin + latMax) / 2)).coerceAtLeast(MIN_COS))
        val dentro = { p: PuntoGeo ->
            p.lat in (latMin - dLat)..(latMax + dLat) && p.lon in (lonMin - dLon)..(lonMax + dLon)
        }
        return celdas.distinctBy { it.id }.filter { dentro(it.traza.first()) && dentro(it.traza.last()) }
    }
}
