package app.trombito.rallycopilot.data.recorridos

import app.trombito.rallycopilot.data.diagnostico.ETIQUETA_DIAGNOSTICO
import app.trombito.rallycopilot.di.DispatcherDefault
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.ruta.ProveedorCaminoHabitual
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.AnalisisHabitual
import app.trombito.rallycopilot.motor.ruta.CaminoHabitual
import app.trombito.rallycopilot.motor.ruta.RutaHabitual
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * «Tu camino» sobre los recorridos de Room: solo lee los que acaban cerca del destino
 * ([RepositorioRecorridos.trazasHacia]) y deja la comparación de trazas a [RutaHabitual] en [trabajo]. Anota en
 * el registro de diagnóstico, sin coordenadas, cuántas trazas leyó, cuántas valían y el grupo mayor
 * (`habitual trazas=N validas=N grupo=N`, más `aprox=Nkm` si solo hay un tramo final común): sin eso no se sabe por
 * qué «Tu camino» no sale.
 */
@Singleton
class ProveedorCaminoHabitualImpl
    @Inject
    constructor(
        private val recorridos: RepositorioRecorridos,
        @DispatcherDefault private val trabajo: CoroutineDispatcher,
        private val registro: RegistroDiagnostico,
    ) : ProveedorCaminoHabitual {
        override suspend fun camino(
            origen: PuntoGeo,
            destino: PuntoGeo,
            rapida: List<PuntoGeo>?,
        ): CaminoHabitual? {
            val trazas = recorridos.trazasHacia(destino, RutaHabitual.RADIO_DESTINO_M)
            val analisis =
                if (trazas.size < RutaHabitual.MIN_VIAJES) {
                    AnalisisHabitual(trazas.size, 0, 0, null)
                } else {
                    withContext(trabajo) { RutaHabitual.analizar(trazas, origen, destino, rapida) }
                }
            registro.info(ETIQUETA_DIAGNOSTICO, linea(analisis))
            return analisis.camino
        }

        private fun linea(analisis: AnalisisHabitual): String {
            val km = analisis.camino?.aproximacionM?.let { String.format(Locale.ROOT, " aprox=%.1fkm", it / METROS_KM) }
            val base = "habitual trazas=${analisis.trazas} validas=${analisis.validas} grupo=${analisis.grupo}"
            return base + km.orEmpty()
        }

        private companion object {
            const val METROS_KM = 1_000.0
        }
    }
