package app.trombito.rallycopilot.data.tramos

import android.util.Log
import app.trombito.rallycopilot.data.db.PasadaSectorEntity
import app.trombito.rallycopilot.data.db.RecorridosDao
import app.trombito.rallycopilot.data.db.TramosDao
import app.trombito.rallycopilot.data.recorridos.PuntoRecorrido
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.domain.tramos.DatosVia
import app.trombito.rallycopilot.domain.tramos.OrigenPasada
import app.trombito.rallycopilot.domain.tramos.RecorteTraza
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.TrazaMetros
import app.trombito.rallycopilot.motor.tramos.Tramo
import app.trombito.rallycopilot.motor.tramos.TramoDesdeRecorrido
import app.trombito.rallycopilot.motor.vias.EmparejadorTramosVia
import app.trombito.rallycopilot.motor.vias.GrupoFusionVia
import app.trombito.rallycopilot.motor.vias.TramoVia
import app.trombito.rallycopilot.motor.vias.nombreTramoVia
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Cómo acabó trocear un recorrido. */
enum class ResultadoTroceado {
    /** Troceado y guardado (aunque no saliera ningún tramo): se puede marcar como hecho. */
    HECHO,

    /** No hay vías instaladas: no se hizo nada y conviene reintentarlo cuando las haya. */
    SIN_DATOS,
}

/**
 * Trocea un viaje en tramos de vía (`TroceadorVias`) y los guarda: cada trozo de al menos un kilómetro de una
 * carretera y sentido. Si ya hay tramos `VIA` de esa carretera que coinciden por geometría ([EmparejadorTramosVia]:
 * solape de al menos [UMBRAL_SOLAPE] y rumbo compatible, sin depender del eje de OSM) con el trozo, no se crea otro: el
 * trozo se añade como pasada de cada uno por el que el cronómetro de la repetición llega a meta; si no hay ninguno, es
 * un tramo `VIA` nuevo (con el sentido coherente con los guardados) con su primera pasada y el nombre automático
 * [nombreTramoVia]. El
 * tiempo de cada pasada es relativo al inicio del trozo.
 *
 * Tramos que crecen (H34, [FusionadorTramosVia]): si el trozo alarga un tramo guardado de la misma carretera y sentido
 * (solape o hueco de hasta 500 m) o une varios, se funden en uno y el trozo se guarda ahí; si solo cubre parte de un
 * tramo, se guarda como pasada de sector de ese tramo. Las pasadas de sector viven en `pasada_sector` y nunca cuentan
 * como pasadas del tramo entero.
 *
 * Es idempotente: un tramo que ya tiene esa pasada del recorrido (p. ej. la detectó la conducción en vivo, mismo
 * intervalo de puntos), completa o de sector, no recibe otra; si se pasó dos veces por el trozo, se guardan las dos
 * pasadas. Lo que no se puede guardar (un trozo que no cruza ni su propia salida y meta) se registra con su motivo. Se
 * serializa con un candado para que dos recorridos no creen a la vez el mismo tramo. Nunca registra coordenadas.
 */
@Singleton
@Suppress("LongParameterList", "TooManyFunctions") // colaboradores, reloj e ids de las pruebas; troceado y fusión
class GuardadorTramosVia
    internal constructor(
        private val tramos: TramosDao,
        private val recorridos: RecorridosDao,
        private val indices: FuenteIndicesVias,
        private val lugares: LugaresCercanos,
        private val dispatcher: CoroutineDispatcher,
        private val nuevoId: () -> String,
        private val reloj: () -> Long,
    ) {
        @Inject
        constructor(
            tramos: TramosDao,
            recorridos: RecorridosDao,
            indices: FuenteIndicesVias,
            lugares: LugaresCercanos,
            @DispatcherIo dispatcher: CoroutineDispatcher,
        ) : this(
            tramos,
            recorridos,
            indices,
            lugares,
            dispatcher,
            { UUID.randomUUID().toString() },
            System::currentTimeMillis,
        )

        private val candado = Mutex()
        private val emparejador = EmparejadorTramosVia()
        private val fusionador = FusionadorTramosVia(tramos, lugares)

        /** Trocea [puntos] (los del recorrido [recorridoId], en orden) y guarda lo que sale; no marca el recorrido. */
        suspend fun trocear(
            recorridoId: Long,
            puntos: List<PuntoRecorrido>,
        ): ResultadoTroceado =
            candado.withLock {
                withContext(dispatcher) {
                    val geo = puntos.map { PuntoGeo(it.lat, it.lon) }
                    val datos = indices.indicesParaRuta(geo) ?: return@withContext ResultadoTroceado.SIN_DATOS
                    val traza = RecorteTraza.conDistancias(geo)
                    for (tramo in datos.troceador().trocear(traza)) {
                        val trozo = puntos.filterIndexed { i, _ -> traza[i].distanciaM in tramo.desdeM..tramo.hastaM }
                        guardarTramo(recorridoId, tramo, trozo)
                    }
                    ResultadoTroceado.HECHO
                }
            }

        /** Como [trocear] y, si acaba bien, marca el recorrido como troceado. */
        suspend fun trocearYMarcar(
            recorridoId: Long,
            puntos: List<PuntoRecorrido>,
        ): ResultadoTroceado {
            val resultado = trocear(recorridoId, puntos)
            if (resultado == ResultadoTroceado.HECHO) withContext(dispatcher) { recorridos.marcarTroceado(recorridoId) }
            return resultado
        }

        private suspend fun guardarTramo(
            recorridoId: Long,
            tramo: TramoVia,
            trozo: List<PuntoRecorrido>,
        ) {
            val idVia = tramo.idVia
            if (idVia == null || trozo.size < 2) return
            try {
                val conDestino = tramo.copy(destino = destinoDe(tramo))
                val cargados = TramosViaCargados.de(tramos.tramosViaDeCualquierSentido(idVia))
                val unido = fusionador.plan(cargados, conDestino).grupoDelNuevo
                val grupo = unido?.takeIf { fusionador.hayQueFundir(it, cargados) }
                if (grupo != null) {
                    fundirYAnadir(recorridoId, grupo, cargados, trozo)
                } else {
                    anadirOCrear(recorridoId, idVia, conDestino, cargados, trozo)
                }
            } catch (e: IllegalArgumentException) {
                Log.w(ETIQUETA, "Trozo de vía descartado: ${e.javaClass.simpleName}")
            }
        }

        /**
         * Une los tramos de vía ya guardados que se solapan o están a ≤ 500 m (la migración de los datos anteriores a
         * la H34, ver [FusionadorTramosVia]); devuelve cuántos se fundieron en otro. Idempotente.
         */
        suspend fun unirExistentes(): Int = candado.withLock { withContext(dispatcher) { fusionador.unirExistentes() } }

        /** Hacia dónde va el trozo: el pueblo más cercano a su meta o, si no hay, el rumbo ([LugaresCercanos]). */
        private suspend fun destinoDe(tramo: TramoVia): String? {
            val salida = tramo.trazado.firstOrNull() ?: return null
            val meta = tramo.trazado.last()
            return lugares.destinoDe(salida, meta)
        }

        /**
         * El trozo alarga o une tramos guardados: se funden ([FusionadorTramosVia]) y la pasada del trozo se guarda en
         * el tramo unido: completa si cruza su salida y su meta (el trozo cubre el tramo unido entero) y, si no, como
         * pasada de sector en el lugar que ocupa el trozo (nunca cuenta como pasada del tramo entero).
         */
        private suspend fun fundirYAnadir(
            recorridoId: Long,
            grupo: GrupoFusionVia,
            cargados: TramosViaCargados,
            trozo: List<PuntoRecorrido>,
        ) {
            val fundido = fusionador.fundir(grupo, cargados)
            if (anadirSiCabe(recorridoId, fundido.entidad.id, fundido.tramo, trozo)) return
            val lugar = fundido.nuevo ?: return
            anadirComoSector(recorridoId, fundido.entidad.id, lugar.desplazamientoM, lugar.hastaM, trozo)
        }

        /**
         * Sin fundir nada: empareja el trozo por geometría con los tramos `VIA` guardados de esta carretera, de
         * cualquier sentido ([EmparejadorTramosVia]): el eje de la carretera cambia con los datos de OSM, así que ni el
         * sentido ni los PK deciden la identidad. Si coincide con alguno, el trozo se añade como pasada de cada uno que
         * cruce entero (el cronómetro de la repetición recorta la pasada a su salida y meta) y como pasada de sector de
         * los que cubre solo en parte (un trozo que cae dentro de un tramo ya no se pierde). Sin coincidencias, es un
         * tramo nuevo con el sentido coherente con los guardados.
         */
        private suspend fun anadirOCrear(
            recorridoId: Long,
            idVia: String,
            tramo: TramoVia,
            cargados: TramosViaCargados,
            trozo: List<PuntoRecorrido>,
        ) {
            val emparejo = emparejador.emparejar(tramo, cargados.guardados)
            if (emparejo.coincidencias.isEmpty()) {
                crearNuevo(recorridoId, idVia, tramo.copy(sentido = emparejo.sentido), trozo)
                return
            }
            for (coincidencia in emparejo.coincidencias) {
                val guardado = cargados.tramos[coincidencia.id] ?: continue
                anadirACoincidente(recorridoId, coincidencia.id, guardado, trozo)
            }
        }

        /** Añade el [trozo] al tramo guardado [tramoId]: como pasada si lo cruza entero y, si no, como de sector. */
        private suspend fun anadirACoincidente(
            recorridoId: Long,
            tramoId: String,
            guardado: Tramo,
            trozo: List<PuntoRecorrido>,
        ) {
            if (anadirSiCabe(recorridoId, tramoId, guardado, trozo)) return
            val sobre = TrazaMetros(guardado.traza)
            val desde = sobre.proyectar(PuntoGeo(trozo.first().lat, trozo.first().lon))?.metros
            val hasta = sobre.proyectar(PuntoGeo(trozo.last().lat, trozo.last().lon))?.metros
            if (desde != null && hasta != null) anadirComoSector(recorridoId, tramoId, desde, hasta, trozo)
        }

        /**
         * Verdadero si el tramo ya tenía esta pasada o se le ha añadido; falso si el trozo no cruza su salida y su meta
         * (y entonces el llamante lo guarda como pasada de sector). Una pasada es la misma si es del mismo recorrido y
         * ocupa casi el mismo intervalo de sus puntos (la conducción en vivo o un troceado anterior ya la guardaron);
         * otra pasada del mismo recorrido por el mismo trozo (se pasó dos veces) sí se guarda.
         */
        private suspend fun anadirSiCabe(
            recorridoId: Long,
            tramoId: String,
            guardado: Tramo,
            trozo: List<PuntoRecorrido>,
        ): Boolean {
            val repetida = RepeticionPasada.repetir(guardado, trozo) ?: return false
            if (!yaGuardada(tramoId, recorridoId, repetida)) {
                val origen = OrigenPasada(repetida.desdeMs, recorridoId, repetida.desdeMs, repetida.hastaMs)
                tramos.anadirPasada(repetida.pasada.aEntidad(origen, guardado.cortesExactosM()))
            }
            return true
        }

        /**
         * Guarda el [trozo] como pasada de sector del tramo [tramoId]: ocupa [desdeM]..[hastaM] metros de su traza y
         * sus marcas van en la distancia propia del trozo (cronometrado con un tramo hecho del propio trozo). No se
         * guarda dos veces la misma pasada ([yaGuardada]). Un trozo sin kilómetro útil o que no cruza su propia salida
         * y meta se registra (sin coordenadas) y no se guarda.
         */
        private suspend fun anadirComoSector(
            recorridoId: Long,
            tramoId: String,
            desdeM: Double,
            hastaM: Double,
            trozo: List<PuntoRecorrido>,
        ) {
            val propio = TramoDesdeRecorrido.crear(ID_TROZO, trozo.map { PuntoGeo(it.lat, it.lon) })
            val repetida = propio?.let { RepeticionPasada.repetir(it, trozo) }
            if (propio == null || repetida == null) {
                Log.w(ETIQUETA, "Trozo de vía sin añadir como sector: no cruza su propia salida y su meta")
                return
            }
            if (yaGuardada(tramoId, recorridoId, repetida)) return
            tramos.anadirPasadaSector(
                PasadaSectorEntity(
                    tramoId = tramoId,
                    desdeM = desdeM,
                    hastaM = if (hastaM > desdeM) hastaM else desdeM + propio.longitudM,
                    inicio = repetida.desdeMs,
                    totalMs = repetida.pasada.totalMs,
                    marcas = CodecTramos.codificarMarcas(CodecTramos.compactar(repetida.pasada.tiempos, emptyList())),
                    recorridoId = recorridoId,
                    puntosDesdeMs = repetida.desdeMs,
                    puntosHastaMs = repetida.hastaMs,
                ),
            )
        }

        /** El tramo ya tiene esta pasada, completa o de sector: mismo recorrido y casi el mismo intervalo de puntos. */
        private suspend fun yaGuardada(
            tramoId: String,
            recorridoId: Long,
            repetida: PasadaRepetida,
        ): Boolean =
            tramos.pasadas(tramoId).any {
                it.recorridoId == recorridoId && esLaMisma(it.puntosDesdeMs, it.puntosHastaMs, repetida)
            } ||
                tramos.pasadasSector(tramoId).any {
                    it.recorridoId == recorridoId && esLaMisma(it.puntosDesdeMs, it.puntosHastaMs, repetida)
                }

        /** Misma pasada: intervalos de puntos que solapan la mitad del más corto (sin intervalo, siempre la misma). */
        private fun esLaMisma(
            desde: Long?,
            hasta: Long?,
            otra: PasadaRepetida,
        ): Boolean {
            if (desde == null || hasta == null) return true // pasada antigua sin intervalo: una por recorrido
            val comun = minOf(hasta, otra.hastaMs) - maxOf(desde, otra.desdeMs)
            val corto = minOf(hasta - desde, otra.hastaMs - otra.desdeMs)
            return comun > 0 && comun >= corto * UMBRAL_SOLAPE
        }

        private suspend fun crearNuevo(
            recorridoId: Long,
            idVia: String,
            tramo: TramoVia,
            trozo: List<PuntoRecorrido>,
        ) {
            val nuevo = TramoDesdeRecorrido.crear(nuevoId(), trozo.map { PuntoGeo(it.lat, it.lon) })
            if (nuevo == null) {
                Log.w(ETIQUETA, "Trozo de vía sin guardar: menos de un kilómetro útil tras limpiar la traza")
                return
            }
            val repetida = RepeticionPasada.repetir(nuevo, trozo)
            if (repetida == null) {
                Log.w(ETIQUETA, "Trozo de vía sin guardar: su pasada no cruza la salida y la meta del tramo nuevo")
                return
            }
            val via = DatosVia(idVia, tramo.pkDesde, tramo.pkHasta, tramo.sentido, tramo.destino, recorridoId)
            val origen = OrigenPasada(repetida.desdeMs, recorridoId, repetida.desdeMs, repetida.hastaMs)
            tramos.crear(
                nuevo.aEntidad(null, reloj(), nombreTramoVia(tramo), via),
                repetida.pasada.aEntidad(origen, nuevo.cortesExactosM()),
            )
        }

        companion object {
            /** Solape (respecto al más corto) con un tramo `VIA` guardado a partir del cual es el mismo tramo. */
            const val UMBRAL_SOLAPE = 0.5
            private const val ID_TROZO = "trozo"
            private const val ETIQUETA = "GuardadorTramosVia"
        }
    }
