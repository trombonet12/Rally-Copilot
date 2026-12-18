package app.trombito.rallycopilot.ui.mapasoffline

import app.trombito.rallycopilot.domain.region.EstadoRegion
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.region.Region
import kotlin.math.cos
import kotlin.math.hypot

/** Cómo se pinta una comunidad en el mapa y en la lista según su descarga. */
enum class EstadoVisualRegion(
    val clave: String,
) {
    NO_INSTALADA("no_instalada"),
    INSTALADA("instalada"),
    ACTUALIZABLE("actualizable"),
    DESCARGANDO("descargando"),

    /** Está en el índice pero aún sin datos publicados: atenuada y sin descarga. */
    PRONTO("pronto"),
}

/** El estado visual: descargar manda sobre todo; luego la actualización y si está instalada. */
fun EstadoRegion.estadoVisual(): EstadoVisualRegion =
    when {
        descargandoAlgo -> EstadoVisualRegion.DESCARGANDO
        instalada && actualizable -> EstadoVisualRegion.ACTUALIZABLE
        instalada -> EstadoVisualRegion.INSTALADA
        !disponible -> EstadoVisualRegion.PRONTO
        else -> EstadoVisualRegion.NO_INSTALADA
    }

/** Porcentaje entero 0..100 de la descarga en curso, o null si no se descarga. */
fun EstadoRegion.porcentaje(): Int? = progreso?.let { (it.coerceIn(0f, 1f) * PORCIENTO).toInt() }

private const val PORCIENTO = 100

/**
 * Geometría del mapa de comunidades, sin Android: los anillos de cada comunidad como se dibuja (Canarias en un recuadro
 * aparte, como en los mapas oficiales) y el toque inverso, de un punto del mapa a la comunidad tocada.
 */
internal object GeometriaRegiones {
    /** Canarias se dibuja desplazada al Atlántico, bajo el suroeste de la península (grados de lat. y lon.). */
    const val DESPLAZAMIENTO_CANARIAS_LAT = 6.2
    const val DESPLAZAMIENTO_CANARIAS_LON = 6.8
    private const val MARGEN_RECUADRO = 0.5
    private const val MIN_PUNTOS = 3

    /** Un toque a menos de esto (grados) del centro de una comunidad la elige aunque caiga fuera de su contorno. */
    internal const val TOLERANCIA_TOQUE_GRADOS = 0.45

    private fun esCanarias(region: EstadoRegion) = region.id == Region.ID_CANARIAS

    private fun desplazar(
        punto: PuntoGeo,
        region: EstadoRegion,
    ) = if (esCanarias(region)) {
        PuntoGeo(punto.lat + DESPLAZAMIENTO_CANARIAS_LAT, punto.lon + DESPLAZAMIENTO_CANARIAS_LON)
    } else {
        punto
    }

    /** El recuadro de la región tal como se dibuja. */
    fun cajaEnMapa(region: EstadoRegion): Rectangulo {
        val b = region.bbox
        val a = desplazar(PuntoGeo(b.sur, b.oeste), region)
        val z = desplazar(PuntoGeo(b.norte, b.este), region)
        return Rectangulo(oeste = a.lon, sur = a.lat, este = z.lon, norte = z.lat)
    }

    /**
     * Los anillos del contorno, cada uno cerrado (primer punto repetido al final, como pide GeoJSON) tal como se
     * dibujan (un MultiPolygon: una isla o parte por anillo). Sin contorno conocido (ningún anillo de tres puntos)
     * se pinta el recuadro.
     */
    fun anillosEnMapa(region: EstadoRegion): List<List<PuntoGeo>> {
        val validos = region.anillos.filter { it.size >= MIN_PUNTOS }
        val bases =
            validos.ifEmpty {
                val b = region.bbox
                listOf(
                    listOf(
                        PuntoGeo(b.sur, b.oeste),
                        PuntoGeo(b.sur, b.este),
                        PuntoGeo(b.norte, b.este),
                        PuntoGeo(b.norte, b.oeste),
                    ),
                )
            }
        return bases.map { base ->
            val puntos = base.map { desplazar(it, region) }
            if (puntos.first() == puntos.last()) puntos else puntos + puntos.first()
        }
    }

    /** El marco punteado que rodea a Canarias desplazada; null si no hay Canarias entre [regiones]. */
    fun recuadroCanarias(regiones: List<EstadoRegion>): List<PuntoGeo>? {
        val canarias = regiones.firstOrNull(::esCanarias) ?: return null
        val c = cajaEnMapa(canarias)
        val sur = c.sur - MARGEN_RECUADRO
        val norte = c.norte + MARGEN_RECUADRO
        val oeste = c.oeste - MARGEN_RECUADRO
        val este = c.este + MARGEN_RECUADRO
        return listOf(
            PuntoGeo(sur, oeste),
            PuntoGeo(sur, este),
            PuntoGeo(norte, este),
            PuntoGeo(norte, oeste),
            PuntoGeo(sur, oeste),
        )
    }

    /** Todos los puntos que se dibujan (para encuadrar la cámara). */
    fun puntosDelMapa(regiones: List<EstadoRegion>): List<PuntoGeo> =
        regiones.flatMap { anillosEnMapa(it).flatten() } + recuadroCanarias(regiones).orEmpty()

    private fun superficie(caja: Rectangulo) = (caja.este - caja.oeste) * (caja.norte - caja.sur)

    /**
     * La comunidad bajo [punto] (en coordenadas del mapa dibujado): la de menor recuadro entre las que lo contienen
     * (Madrid dentro de Castilla-La Mancha) y, si ninguna, la de centro más cercano dentro de [TOLERANCIA_TOQUE_GRADOS]
     * (Ceuta, Melilla o La Rioja no se acertarían con el dedo). Null en el mar.
     */
    fun regionEnPunto(
        regiones: List<EstadoRegion>,
        punto: PuntoGeo,
    ): String? {
        val dentro =
            regiones
                .filter { forma(it).contiene(punto) }
                .minByOrNull { superficie(cajaEnMapa(it)) }
        if (dentro != null) return dentro.id
        return regiones
            .map { it to distanciaAlCentro(it, punto) }
            .filter { it.second <= TOLERANCIA_TOQUE_GRADOS }
            .minByOrNull { it.second }
            ?.first
            ?.id
    }

    private fun forma(region: EstadoRegion): Region {
        val anillos = region.anillos.map { anillo -> anillo.map { desplazar(it, region) } }
        return Region(id = region.id, nombre = region.nombre, bbox = cajaEnMapa(region), anillos = anillos)
    }

    private fun distanciaAlCentro(
        region: EstadoRegion,
        punto: PuntoGeo,
    ): Double {
        val c = cajaEnMapa(region)
        val lat = (c.sur + c.norte) / 2.0
        val lon = (c.oeste + c.este) / 2.0
        return hypot(punto.lat - lat, (punto.lon - lon) * cos(Math.toRadians(lat)))
    }
}
