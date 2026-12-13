package app.trombito.rallycopilot.data.repeticion.corredor

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Tesela
import app.trombito.rallycopilot.motor.teselas.CorredorTeselas
import app.trombito.rallycopilot.motor.teselas.NivelCorredor

/** Teselas de satélite que faltan para renderizar una ruta y lo que pesan (estimado). */
class PlanCorredor(
    val faltantes: List<Tesela>,
    val bytesEstimados: Long,
    val porZoom: Map<Int, Int>,
) {
    val vacio: Boolean get() = faltantes.isEmpty()

    /** «z18: 2 100 · z16: 590…» para el registro y el aviso previo. */
    fun resumen(): String = porZoom.entries.sortedBy { it.key }.joinToString(" · ") { "z${it.key}: ${it.value}" }
}

/**
 * Qué teselas hay que bajar para un vídeo (docs/investigacion/repeticion-3d.md § 3.3). Con el paquete de satélite de la
 * región instalado (z16 en Mallorca) solo hace falta el detalle z18 a ±400 m de la ruta; sin paquete, la pirámide a
 * medida de [CorredorTeselas.NIVELES_REPETICION] (z12 del recuadro, z14 ±10 km, z16 ±2 km y z18 ±400 m). Lo que ya
 * está resuelto (guardado o de mar) no se vuelve a pedir. Puro: sin disco ni red.
 */
object PlanificadorCorredor {
    private val SOLO_DETALLE: List<NivelCorredor> =
        CorredorTeselas.NIVELES_REPETICION.filter { it.zoom == ZOOM_DETALLE }

    private const val ZOOM_DETALLE = 18

    /**
     * [destacados] son los puntos de los momentos destacados del vídeo: alrededor de cada uno se pide también el z19
     * (círculos de 300 m, dentro del corredor de la ruta). Sin ellos, el plan es el de siempre.
     */
    fun planificar(
        ruta: List<PuntoGeo>,
        hayPaqueteSatelite: Boolean,
        destacados: List<PuntoGeo> = emptyList(),
        resuelta: (Tesela) -> Boolean,
    ): PlanCorredor {
        val niveles = if (hayPaqueteSatelite) SOLO_DETALLE else CorredorTeselas.NIVELES_REPETICION
        val faltan = CorredorTeselas.seleccionar(ruta, niveles).faltantes(resuelta)
        val faltanDestacados = CorredorTeselas.seleccionarDestacados(destacados).faltantes(resuelta)
        val teselas = (faltan.teselas + faltanDestacados.teselas).sortedWith(compareBy({ it.z }, { it.x }, { it.y }))
        return PlanCorredor(
            teselas,
            faltan.bytesEstimados + faltanDestacados.bytesEstimados,
            (faltan.teselasPorZoom.keys + faltanDestacados.teselasPorZoom.keys).associateWith {
                (faltan.teselasPorZoom[it] ?: 0) + (faltanDestacados.teselasPorZoom[it] ?: 0)
            },
        )
    }
}
