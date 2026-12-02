package app.trombito.rallycopilot.data.rejilla

import android.util.Log
import app.trombito.rallycopilot.data.db.PasadaCeldaEntity
import app.trombito.rallycopilot.data.db.RejillaDao
import app.trombito.rallycopilot.data.recorridos.PuntoRecorrido
import app.trombito.rallycopilot.data.tramos.CodecTramos
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.rejilla.CeldaRecorrida
import app.trombito.rallycopilot.motor.rejilla.CeldasRecorridas
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Al cerrar un viaje, cronometra por debajo las celdas de la rejilla de tramos compartidos que recorrió de salida a
 * meta y en su sentido ([CeldasRecorridas]) y guarda una pasada por cada una en `pasada_celda`. No toca los tramos
 * locales: en marcha se siguen viendo los tramos de vía y las secciones, y las celdas solo alimentan el ranking del
 * grupo. Sin la rejilla descargada no hace nada. Es idempotente: una pasada de la misma celda con el mismo inicio no se
 * guarda dos veces. Nunca registra coordenadas.
 */
@Singleton
class GuardadorCeldas
    @Inject
    constructor(
        private val rejilla: FuenteRejilla,
        private val dao: RejillaDao,
        @DispatcherIo private val dispatcher: CoroutineDispatcher,
    ) {
        /**
         * Calcula y guarda las celdas recorridas por los [puntos] del viaje [recorridoId]; devuelve cuántas pasadas
         * nuevas se guardaron (0 sin rejilla, sin celdas completas o si ya estaban). Un fallo de la base o del motor se
         * registra y no se propaga: es accesorio y no debe romper el cierre del viaje.
         */
        @Suppress("TooGenericExceptionCaught") // accesorio del cierre del viaje: ni la base ni el motor lo impiden
        suspend fun guardar(
            recorridoId: Long,
            puntos: List<PuntoRecorrido>,
        ): Int =
            try {
                withContext(dispatcher) { guardarCeldas(recorridoId, puntos) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: RuntimeException) {
                Log.w(ETIQUETA, "Celdas de la rejilla sin guardar: ${e.javaClass.simpleName}")
                0
            }

        private suspend fun guardarCeldas(
            recorridoId: Long,
            puntos: List<PuntoRecorrido>,
        ): Int {
            val celdas = rejilla.datos()?.celdas.orEmpty()
            if (celdas.isEmpty() || puntos.size < 2) return 0
            val fijaciones = puntos.map { Fijacion(PuntoGeo(it.lat, it.lon), it.tiempoMs, it.velocidadMs, null, null) }
            val recorridas = CeldasRecorridas.calcular(fijaciones, celdas)
            return recorridas.count { dao.insertar(it.aEntidad(recorridoId)) != YA_GUARDADA }
        }

        private fun CeldaRecorrida.aEntidad(recorridoId: Long) =
            PasadaCeldaEntity(
                celdaId = celda.id,
                huella = celda.huella,
                inicio = inicioMs,
                totalMs = pasada.totalMs,
                marcas = CodecTramos.codificarMarcas(CodecTramos.compactar(pasada.tiempos, emptyList())),
                recorridoId = recorridoId,
            )

        private companion object {
            const val ETIQUETA = "GuardadorCeldas"
            const val YA_GUARDADA = -1L
        }
    }
