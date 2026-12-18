package app.trombito.rallycopilot.data.vias

import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.vias.ProveedorExploracionVisual
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.ExploracionVisual
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * La [ExploracionVisual] de las vías de [FuenteVias] alrededor del punto: un solo objeto por conjunto de vías (región
 * o zona), que solo se rehace cuando [FuenteVias] entrega otras.
 *
 * Es decoración: nunca debe tumbar la app ni quedarse esperando. Primero usa las vías que ya hay en memoria
 * ([FuenteVias.enMemoriaCerca], sin cerrojo); solo si no hay pide la carga y espera como mucho [ESPERA_MAX_MS] (si el
 * cerrojo lo tiene una carga larga, se queda sin animación y se anota). Un fallo o la falta de memoria al leer o al
 * montar el grafo se anotan y devuelven null.
 */
@Singleton
class ProveedorExploracionVisualOsm
    @Inject
    constructor(
        private val vias: FuenteVias,
        private val registro: RegistroDiagnostico,
    ) : ProveedorExploracionVisual {
        @Volatile
        private var cache: Pair<DatosVias, ExploracionVisual>? = null

        @Suppress("TooGenericExceptionCaught", "SwallowedException")
        override suspend fun cerca(punto: PuntoGeo): ExploracionVisual? =
            try {
                val datos = vias.enMemoriaCerca(punto) ?: pedir(punto)
                datos?.let { d -> cache?.takeIf { it.first === d }?.second ?: crear(d) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                cache = null
                registro.aviso(ETIQUETA, "exploracion sin memoria para las vias")
                null
            } catch (e: Exception) {
                registro.aviso(ETIQUETA, "exploracion error=${e.javaClass.simpleName}")
                null
            }

        @Suppress("TooGenericExceptionCaught", "SwallowedException")
        override suspend fun delPasillo(ruta: List<PuntoGeo>): ExploracionVisual? =
            try {
                val primero = ruta.firstOrNull()
                val datos =
                    if (primero == null) {
                        null
                    } else if (!vias.variasRegiones()) {
                        vias.enMemoriaCerca(primero) ?: pedir(primero)
                    } else {
                        withTimeoutOrNull(ESPERA_MAX_MS) { vias.datosRuta(ruta, MARGEN_PASILLO_M) }
                    }
                datos?.let { d -> cache?.takeIf { it.first === d }?.second ?: crear(d) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                cache = null
                registro.aviso(ETIQUETA, "exploracion sin memoria para las vias")
                null
            } catch (e: Exception) {
                registro.aviso(ETIQUETA, "exploracion error=${e.javaClass.simpleName}")
                null
            }

        private suspend fun pedir(punto: PuntoGeo): DatosVias? {
            val datos = withTimeoutOrNull(ESPERA_MAX_MS) { vias.datosParaSeguir(punto) }
            if (datos == null) {
                registro.info(ETIQUETA, "exploracion sin vias tras ${ESPERA_MAX_MS}ms (carga en curso o sin datos)")
            }
            return datos
        }

        private fun crear(datos: DatosVias) = ExploracionVisual(datos.indice, datos.grafo).also { cache = datos to it }

        private companion object {
            const val ETIQUETA = "Exploracion"

            /** Lo máximo que la animación espera a las vías si no están en memoria (la ruta tarda más o menos eso). */
            const val ESPERA_MAX_MS = 1_500L

            /** Las vías con las que se explora el pasillo de una ruta (a cada lado de ella). */
            const val MARGEN_PASILLO_M = 2_000.0
        }
    }
