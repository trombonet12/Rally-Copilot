package app.trombito.rallycopilot.data.repeticion

import app.trombito.rallycopilot.data.db.EstiloDao
import app.trombito.rallycopilot.data.db.TramosDao
import app.trombito.rallycopilot.data.recorridos.RepositorioRecorridos
import app.trombito.rallycopilot.data.repeticion.render.MarcadorRender
import app.trombito.rallycopilot.data.resumen.NombreTramoHecho
import app.trombito.rallycopilot.data.tramos.aPasada
import app.trombito.rallycopilot.data.tramos.aTramo
import app.trombito.rallycopilot.data.tramos.cortesExactosM
import app.trombito.rallycopilot.di.DispatcherDefault
import app.trombito.rallycopilot.domain.ajustes.PreferenciasMarcador
import app.trombito.rallycopilot.domain.ajustes.RepositorioAjustesConduccion
import app.trombito.rallycopilot.domain.tramos.FiltroTramos
import app.trombito.rallycopilot.domain.tramos.RepositorioTramos
import app.trombito.rallycopilot.domain.tramos.SubtramoGuardado
import app.trombito.rallycopilot.motor.fuerzas.decodificarPicos
import app.trombito.rallycopilot.motor.repeticion.DatosViaje
import app.trombito.rallycopilot.motor.repeticion.PicoViaje
import app.trombito.rallycopilot.motor.repeticion.PuntoViaje
import app.trombito.rallycopilot.motor.repeticion.TramoViaje
import app.trombito.rallycopilot.motor.repeticion.aPicoViaje
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * [CargadorViaje] sobre Room: los puntos del recorrido, los tramos que se cronometraron en él (con el delta en vivo
 * contra el récord que había antes del viaje), los picos G guardados y las notas de pacenote regeneradas sobre su
 * geometría. Solo lee.
 */
@Suppress("LongParameterList") // un colaborador por tabla que se lee
class CargadorViajeRoom
    @Inject
    constructor(
        private val recorridos: RepositorioRecorridos,
        private val tramos: RepositorioTramos,
        private val tramosDao: TramosDao,
        private val estiloDao: EstiloDao,
        private val ajustesConduccion: RepositorioAjustesConduccion,
        private val preferenciasMarcador: PreferenciasMarcador,
        @DispatcherDefault private val dispatcher: CoroutineDispatcher,
    ) : CargadorViaje {
        override suspend fun puntos(idRecorrido: Long): List<PuntoViaje>? =
            withContext(dispatcher) {
                recorridos
                    .puntos(idRecorrido)
                    .map { PuntoViaje(it.lat, it.lon, it.tiempoMs, it.velocidadMs ?: 0.0) }
                    .takeIf { it.size >= MIN_PUNTOS }
            }

        override suspend fun cargar(idRecorrido: Long): ViajeParaVideo? =
            withContext(dispatcher) {
                val recorrido = recorridos.listar().first().firstOrNull { it.id == idRecorrido }
                val puntos = if (recorrido == null) null else puntos(idRecorrido)
                if (recorrido == null || puntos == null) return@withContext null
                val estilo = estiloDao.observar(idRecorrido).first()
                val picos: List<PicoViaje> =
                    estilo
                        ?.picosG
                        ?.let { decodificarPicos(it) }
                        .orEmpty()
                        .map { it.aPicoViaje() }
                ViajeParaVideo(
                    viaje =
                        DatosViaje(
                            id = idRecorrido,
                            puntos = puntos,
                            tramos = tramosHechos(idRecorrido, puntos),
                            picos = picos,
                            notas = ConstructorDatosViaje.notas(puntos),
                        ),
                    inicioEpochMs = recorrido.inicioMs,
                    marcador =
                        MarcadorRender(
                            ajustesConduccion.ajustes.first().icono,
                            preferenciasMarcador.opciones.value,
                        ),
                    gCurva = estilo?.maxLateralG?.toDouble()?.takeIf { it > 0.0 },
                    gFrenada = estilo?.maxFrenadaG?.toDouble()?.takeIf { it > 0.0 },
                    gAceleracion = estilo?.maxAceleracionG?.toDouble()?.takeIf { it > 0.0 },
                )
            }

        /** Los subtramos cronometrados del viaje, por hora de salida, con su delta en vivo. */
        private suspend fun tramosHechos(
            idRecorrido: Long,
            puntos: List<PuntoViaje>,
        ): List<TramoViaje> {
            val subtramos = tramos.observarSubtramosDeRecorrido(idRecorrido).first()
            if (subtramos.isEmpty()) return emptyList()
            val resumenes = tramos.observarResumenes(FiltroTramos.TODOS).first().associateBy { it.id }
            return subtramos.sortedBy { it.inicio }.mapNotNull { s ->
                val resumen = resumenes[s.tramoRefId] ?: return@mapNotNull null
                val desde = s.inicio
                val hasta = s.inicio + s.tiempoMs
                if (puntos.none { it.tiempoMs in desde..hasta }) return@mapNotNull null
                val previo = recordAnterior(s, idRecorrido)
                TramoViaje(
                    nombre = NombreTramoHecho.de(resumen, s),
                    desdeMs = desde,
                    hastaMs = hasta,
                    esRecord = s.mejorMs != null && s.tiempoMs < s.mejorMs,
                    deltas =
                        ConstructorDatosViaje.deltas(
                            puntos,
                            desde,
                            hasta,
                            s.hastaM - s.desdeM,
                            s.desdeM,
                            previo,
                            s.mejorMs,
                        ),
                    fantasma = ConstructorDatosViaje.fantasma(s.hastaM - s.desdeM, s.desdeM, previo, s.mejorMs),
                )
            }
        }

        /** La pasada más rápida del tramo anterior a este viaje (la que era el récord al salir), si la hay. */
        private suspend fun recordAnterior(
            s: SubtramoGuardado,
            idRecorrido: Long,
        ) = tramosDao.tramo(s.tramoRefId)?.aTramo()?.let { tramo ->
            val cortes = tramo.cortesExactosM()
            tramosDao
                .pasadas(s.tramoRefId)
                .filter { it.recorridoId != idRecorrido && it.inicio < s.inicio }
                .sortedBy { it.totalMs }
                .firstNotNullOfOrNull { it.aPasada(cortes)?.takeIf { p -> p.tiempos.size >= 2 } }
        }

        private companion object {
            const val MIN_PUNTOS = 2
        }
    }
