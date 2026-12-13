package app.trombito.rallycopilot.motor.region

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.EstimacionTamano
import app.trombito.rallycopilot.motor.precarga.MercatorTesela
import app.trombito.rallycopilot.motor.precarga.Tesela
import app.trombito.rallycopilot.motor.precarga.TeselasPrecarga

/**
 * Cuánto satélite PNOA se baja de una comunidad, bajo demanda y por recuadro (no hay satélite publicado por región):
 * [GENERAL] llega a z14 y [DETALLADO] a z16. Los niveles son acumulativos: el detallado incluye el general. Todos
 * parten de [EstimacionSatelite.ZOOM_MINIMO] para que el mapa no quede en blanco al alejar.
 */
enum class NivelSatelite(
    /** Último zoom que se baja; null si no se baja satélite. */
    val zoomMaximo: Int?,
) {
    NINGUNO(null),
    GENERAL(ZOOM_GENERAL),
    DETALLADO(ZOOM_DETALLADO),
}

private const val ZOOM_GENERAL = 14
private const val ZOOM_DETALLADO = 16

/** Las capas que se eligen al descargar una comunidad. Mapa y vías van siempre y no se eligen. */
data class CapasRegion(
    val relieve: Boolean = false,
    val satelite: NivelSatelite = NivelSatelite.NINGUNO,
)

/** Las capas de una comunidad que se pueden añadir o quitar después de instalada. */
enum class CapaRegion {
    DATOS,
    RELIEVE,
    SATELITE,
}

/**
 * Tamaño estimado del satélite de una comunidad con la matemática de teselas de `motor/precarga`: las teselas de cada
 * zoom que cubre el recuadro, por la fracción del recuadro que es tierra según el contorno (el mar no se guarda), a
 * [EstimacionTamano.BYTES_MEDIOS_POR_TESELA]. Es una cifra de orden de magnitud, como la de la zona de detalle.
 */
object EstimacionSatelite {
    /** Primer zoom que se baja (por debajo de él la imagen sería un borrón en un mapa de comunidad). */
    const val ZOOM_MINIMO = 8

    private const val MUESTRAS_POR_LADO = 24
    private const val CENTRO_DE_CELDA = 0.5

    /** Fracción mínima de tierra (un contorno pequeño que las muestras no pillan no debe dar 0 teselas). */
    private const val FRACCION_MINIMA = 1.0 / (MUESTRAS_POR_LADO * MUESTRAS_POR_LADO)

    /**
     * Fracción 0..1 del recuadro de [region] que cae dentro de su contorno, por una rejilla de muestras. Sin contorno
     * vale 1 (todo el recuadro).
     */
    fun fraccionTierra(region: Region): Double {
        if (region.anillos.none { it.size >= MIN_PUNTOS }) return 1.0
        val b = region.bbox
        var dentro = 0
        for (i in 0 until MUESTRAS_POR_LADO) {
            val lat = b.sur + (b.norte - b.sur) * (i + CENTRO_DE_CELDA) / MUESTRAS_POR_LADO
            for (j in 0 until MUESTRAS_POR_LADO) {
                val lon = b.oeste + (b.este - b.oeste) * (j + CENTRO_DE_CELDA) / MUESTRAS_POR_LADO
                if (region.contiene(PuntoGeo(lat, lon))) dentro++
            }
        }
        return (dentro.toDouble() / (MUESTRAS_POR_LADO * MUESTRAS_POR_LADO)).coerceAtLeast(FRACCION_MINIMA)
    }

    /**
     * Teselas que faltan por bajar de [region] para llegar a [nivel] si ya hay [instalado] (los niveles son
     * acumulativos). 0 si [nivel] es [NivelSatelite.NINGUNO] o no pasa de lo instalado.
     */
    fun teselas(
        region: Region,
        nivel: NivelSatelite,
        instalado: NivelSatelite = NivelSatelite.NINGUNO,
    ): Long = teselas(region, nivel, instalado, fraccionTierra(region))

    /** Como [teselas] con la [fraccion] de tierra ya calculada (para pedir varios niveles sin repetir la rejilla). */
    fun teselas(
        region: Region,
        nivel: NivelSatelite,
        instalado: NivelSatelite,
        fraccion: Double,
    ): Long {
        val maximo = nivel.zoomMaximo ?: return 0L
        val desde = (instalado.zoomMaximo?.plus(1) ?: ZOOM_MINIMO).coerceAtLeast(ZOOM_MINIMO)
        return (desde..maximo).sumOf { zoom ->
            Math.round(TeselasPrecarga.contarRectangulo(region.bbox, zoom, region.bbox) * fraccion)
        }
    }

    /** Bytes estimados de [teselas] teselas. */
    fun bytes(teselas: Long): Long = EstimacionTamano.bytes(teselas)

    /** Bytes estimados que faltan por bajar para llegar a [nivel] (ver [teselas]). */
    fun bytes(
        region: Region,
        nivel: NivelSatelite,
        instalado: NivelSatelite = NivelSatelite.NINGUNO,
    ): Long = bytes(teselas(region, nivel, instalado))

    /**
     * Las teselas de [zoom] de [region] que hay que bajar: las del recuadro cuyo centro o alguna esquina cae dentro del
     * contorno (el mar y las demás regiones del recuadro no se piden). Sin contorno, todas las del recuadro.
     */
    fun teselasDeZoom(
        region: Region,
        zoom: Int,
    ): List<Tesela> {
        val todas = TeselasPrecarga.rectangulo(region.bbox, zoom, region.bbox)
        if (region.anillos.none { it.size >= MIN_PUNTOS }) return todas
        return todas.filter { tocaElContorno(region, it) }
    }

    /** El centro y las cuatro esquinas de la tesela: cinco puntos para no dejar huecos en la costa ni la frontera. */
    private fun tocaElContorno(
        region: Region,
        tesela: Tesela,
    ): Boolean {
        val oeste = MercatorTesela.longitudOeste(tesela.x, tesela.z)
        val este = MercatorTesela.longitudOeste(tesela.x + 1, tesela.z)
        val norte = MercatorTesela.latitudNorte(tesela.y, tesela.z)
        val sur = MercatorTesela.latitudNorte(tesela.y + 1, tesela.z)
        return region.contiene(PuntoGeo((sur + norte) / 2.0, (oeste + este) / 2.0)) ||
            region.contiene(PuntoGeo(sur, oeste)) ||
            region.contiene(PuntoGeo(sur, este)) ||
            region.contiene(PuntoGeo(norte, oeste)) ||
            region.contiene(PuntoGeo(norte, este))
    }

    private const val MIN_PUNTOS = 3
}
