package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.data.vias.FuenteVias
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.notas.PrediccionVia
import javax.inject.Inject

/**
 * Dónde estará el coche si sigue por la vía en la que va: sirve a un recálculo para probar también la ruta que no
 * abandona esa vía (paso por un punto unos 1,5 km por delante) y elegir entre las dos por tiempo personal.
 */
fun interface ViaPorDelante {
    /**
     * Un punto de la vía por la que circula el coche ([posicion] con [rumbo], desde el norte) a unos [distanciaM]
     * metros por delante, o null si no hay vías cargadas, el coche no está sobre ninguna o la vía no sigue lo bastante.
     */
    suspend fun puntoPorDelante(
        posicion: PuntoGeo,
        rumbo: Double,
        distanciaM: Double,
    ): PuntoGeo?
}

/** Sin vías: nunca hay punto por delante (el recálculo no prueba la vía actual). */
object SinViaPorDelante : ViaPorDelante {
    override suspend fun puntoPorDelante(
        posicion: PuntoGeo,
        rumbo: Double,
        distanciaM: Double,
    ): PuntoGeo? = null
}

/**
 * [ViaPorDelante] sobre las vías de OSM instaladas: busca la vía bajo el coche con su rumbo y la predice por delante
 * con [PrediccionVia] (la de las notas en modo libre: en cada cruce sigue el mismo `ref` o, si no, el menor giro).
 */
class ViaPorDelanteDeVias
    @Inject
    constructor(
        private val vias: FuenteVias,
    ) : ViaPorDelante {
        override suspend fun puntoPorDelante(
            posicion: PuntoGeo,
            rumbo: Double,
            distanciaM: Double,
        ): PuntoGeo? {
            val datos = vias.datosCerca(posicion, distanciaM + MARGEN_CARGA_M) ?: return null
            return datos.indice.cercana(posicion, rumbo, RADIO_VIA_M)?.let { coincidencia ->
                val prediccion =
                    PrediccionVia(datos.grafo).predecir(
                        coincidencia.via,
                        coincidencia.posicionEnViaM,
                        coincidencia.adelante,
                        distanciaM,
                    )
                puntoA(prediccion.puntos, distanciaM)
            }
        }

        internal companion object {
            /** Radio (m) con que se busca la vía bajo el coche. */
            const val RADIO_VIA_M = 25.0

            /** Margen (m) sobre la distancia pedida al cargar las vías de alrededor. */
            private const val MARGEN_CARGA_M = 1_000.0

            /** Con menos de esto (m) de predicción no vale la pena forzar el paso. */
            const val MIN_PREDICCION_M = 600.0

            /**
             * El primer punto de [puntos] a [distanciaM] o más del primero; si la predicción es más corta, el último,
             * siempre que dé al menos [MIN_PREDICCION_M]. Null si no.
             */
            fun puntoA(
                puntos: List<PuntoGeo>,
                distanciaM: Double,
            ): PuntoGeo? {
                var acumulada = 0.0
                val alcanzado =
                    (1 until puntos.size).firstOrNull { i ->
                        acumulada += puntos[i - 1].distanciaA(puntos[i])
                        acumulada >= distanciaM
                    }
                return when {
                    alcanzado != null -> puntos[alcanzado]
                    acumulada >= MIN_PREDICCION_M -> puntos.last()
                    else -> null
                }
            }
        }
    }
