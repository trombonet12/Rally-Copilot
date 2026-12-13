package app.trombito.rallycopilot.data.repeticion

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.longitudMetros
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import app.trombito.rallycopilot.motor.repeticion.ZonaPrivada
import kotlin.math.cos

/**
 * La ruta del vídeo calculada a ojo, sin generar el guion: sirve para estimar el satélite que falta y la duración en
 * `preparar`. Quita el recorte de inicio y fin y lo que cae dentro de una zona privada (con el desfase secreto y un
 * margen); el guion real hace el corte fino, aquí basta con que no se pida satélite de lo que se va a ocultar.
 */
internal object RutaAproximada {
    private const val MARGEN_ZONA_M = 50.0
    private const val M_POR_GRADO = 111_320.0
    private const val PASO_CORREDOR_M = 20.0

    fun longitudM(ruta: List<PuntoGeo>): Double = ruta.longitudMetros()

    @Suppress("ReturnCount")
    fun recortada(
        puntos: List<PuntoGeo>,
        opciones: OpcionesRepeticion,
    ): List<PuntoGeo> {
        if (puntos.size < 2) return puntos
        val fuera = puntos.filterNot { p -> opciones.zonasPrivadas.any { dentro(it, p) } }
        if (fuera.size < 2) return emptyList()
        val acumulado = DoubleArray(fuera.size)
        for (i in 1 until fuera.size) acumulado[i] = acumulado[i - 1] + fuera[i - 1].distanciaA(fuera[i])
        val total = acumulado.last()
        val desde = opciones.recorteInicioM
        val hasta = total - opciones.recorteFinM
        if (hasta - desde < 1.0) return emptyList()
        return fuera.filterIndexed { i, _ -> acumulado[i] in desde..hasta }
    }

    /** Un punto cada [PASO_CORREDOR_M] metros (como mínimo): basta para elegir teselas y abarata el plan. */
    fun muestreada(ruta: List<PuntoGeo>): List<PuntoGeo> {
        if (ruta.size < 2) return ruta
        val salida = ArrayList<PuntoGeo>()
        var ultimo = ruta.first()
        salida += ultimo
        for (i in 1 until ruta.lastIndex) {
            if (ultimo.distanciaA(ruta[i]) >= PASO_CORREDOR_M) {
                ultimo = ruta[i]
                salida += ultimo
            }
        }
        salida += ruta.last()
        return salida
    }

    private fun dentro(
        zona: ZonaPrivada,
        p: PuntoGeo,
    ): Boolean {
        val lat = zona.lat + zona.desfaseNorteM / M_POR_GRADO
        val lon = zona.lon + zona.desfaseEsteM / (M_POR_GRADO * cos(Math.toRadians(zona.lat)))
        return PuntoGeo(lat.coerceIn(-LAT_MAX, LAT_MAX), lon.coerceIn(-LON_MAX, LON_MAX)).distanciaA(p) <=
            zona.radioM + zona.desfaseM + MARGEN_ZONA_M
    }

    private const val LAT_MAX = 90.0
    private const val LON_MAX = 180.0
}
