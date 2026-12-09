package app.trombito.rallycopilot.data.notas

import app.trombito.rallycopilot.di.DispatcherDefault
import app.trombito.rallycopilot.domain.ruta.ProveedorParadasRuta
import app.trombito.rallycopilot.motor.notas.ExtractorAvisos
import app.trombito.rallycopilot.motor.ruta.ParadaEnRuta
import app.trombito.rallycopilot.motor.ruta.PenalizacionParadas
import app.trombito.rallycopilot.motor.ruta.Ruta
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Paradas de una ruta a partir de los avisos que extrae [ExtractorAvisos] de las vías (los del copiloto:
 * `traffic_signals`, `stop`, `give_way` y rotondas). Sin datos de `vias-notas` instalados no hay avisos y devuelve
 * vacío. Recuerda la última ruta consultada: la vista previa, el guiado y la voz piden la misma ruta seguidas. El
 * extractor es pesado, así que corre en [trabajo].
 */
@Singleton
class ProveedorParadasRutaImpl
    @Inject
    constructor(
        private val contexto: FuenteContextoNotas,
        @DispatcherDefault private val trabajo: CoroutineDispatcher,
    ) : ProveedorParadasRuta {
        private class Calculada(
            val ruta: Ruta,
            val paradas: List<ParadaEnRuta>,
        )

        @Volatile private var ultima: Calculada? = null

        override suspend fun paradas(ruta: Ruta): List<ParadaEnRuta> =
            ultima?.takeIf { it.ruta === ruta }?.paradas ?: calcular(ruta)

        private suspend fun calcular(ruta: Ruta): List<ParadaEnRuta> {
            val datos = ruta.puntos.takeIf { it.size >= 2 }?.let { contexto.contextoParaRuta(it) }
            val vias = datos?.contextoVias ?: return emptyList()
            val paradas =
                withContext(trabajo) {
                    PenalizacionParadas.desdeAvisos(ExtractorAvisos(vias).extraer(ruta.puntos).avisos)
                }
            ultima = Calculada(ruta, paradas)
            return paradas
        }
    }
