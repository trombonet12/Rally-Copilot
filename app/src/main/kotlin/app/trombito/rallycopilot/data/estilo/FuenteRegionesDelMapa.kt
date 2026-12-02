package app.trombito.rallycopilot.data.estilo

import app.trombito.rallycopilot.data.region.RegionActiva
import app.trombito.rallycopilot.data.region.SeguimientoRegiones
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.region.ArchivoRegion
import app.trombito.rallycopilot.motor.region.Region
import javax.inject.Inject
import javax.inject.Singleton

/** Las regiones que entran en el estilo del mapa y los archivos del pack base nacional (poco zoom). */
class RegionesDelMapa(
    val regiones: List<Region>,
    val base: List<ArchivoRegion> = emptyList(),
) {
    companion object {
        /** Sin regiones: el estilo de siempre. */
        val Ninguna = RegionesDelMapa(emptyList())
    }
}

/**
 * Qué regiones monta el estilo del mapa ([EstiloRegiones]). Cada región añade sus fuentes y repite las capas, y
 * MapLibre se resiente por encima de unas 300 capas: con más de [MAX_REGIONES] instaladas solo entran las más cercanas
 * a la última posición (las demás quedan fuera del estilo hasta que se vuelva a pedir). Sin posición, las primeras.
 */
@Singleton
class FuenteRegionesDelMapa
    @Inject
    constructor(
        private val activa: RegionActiva,
        private val seguimiento: SeguimientoRegiones,
    ) {
        fun regiones(): RegionesDelMapa =
            RegionesDelMapa(
                elegir(activa.instaladas(), seguimiento.ultimaPosicion()),
                activa.indice()?.base.orEmpty(),
            )

        companion object {
            /** Regiones máximas en el estilo (con el pack base, unas 4 fuentes de capas repetidas). */
            const val MAX_REGIONES = 3

            /** Hasta [maximo] de [instaladas]: las más cercanas a [posicion], en el orden en que estaban. */
            fun elegir(
                instaladas: List<Region>,
                posicion: PuntoGeo?,
                maximo: Int = MAX_REGIONES,
            ): List<Region> =
                when {
                    instaladas.size <= maximo -> {
                        instaladas
                    }

                    posicion == null -> {
                        instaladas.take(maximo)
                    }

                    else -> {
                        val cercanas = instaladas.sortedBy { distancia(it, posicion) }.take(maximo).toSet()
                        instaladas.filter { it in cercanas }
                    }
                }

            /** Metros de [punto] al recuadro de [region] (0 si está dentro). */
            private fun distancia(
                region: Region,
                punto: PuntoGeo,
            ): Double {
                val lat = punto.lat.coerceIn(region.bbox.sur, region.bbox.norte)
                val lon = punto.lon.coerceIn(region.bbox.oeste, region.bbox.este)
                return PuntoGeo(lat, lon).distanciaA(punto)
            }
        }
    }
