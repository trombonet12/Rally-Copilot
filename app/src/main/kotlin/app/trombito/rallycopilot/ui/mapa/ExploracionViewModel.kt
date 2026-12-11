package app.trombito.rallycopilot.ui.mapa

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.di.DispatcherDefault
import app.trombito.rallycopilot.domain.ajustes.RepositorioAjustesConduccion
import app.trombito.rallycopilot.domain.ruta.ProveedorTrazasHabituales
import app.trombito.rallycopilot.domain.vias.ProveedorExploracionVisual
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.ExploracionVisual
import app.trombito.rallycopilot.motor.ruta.SegmentoExploracion
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Tras acabar de revelarse la búsqueda, lo que la animación tarda en elegir y desvanecer las demás (1,2 s, ver
 * [LineaTiempoExploracion]) más 500 ms de margen: la capa arranca con el reloj de la interfaz y, con el hilo principal
 * ocupado, tarda algo en recibir la entrada.
 */
internal const val LIMPIEZA_TRAS_CANDIDATAS_MS = 1_700L

/** El camino probable de la conducción libre se recalcula como mucho una vez por este tiempo. */
internal const val PERIODO_CAMINO_PROBABLE_MS = 1_000L

/** Por debajo de esta velocidad (m/s, ~7 km/h) el rumbo del GPS es ruido y no se predice el camino. */
internal const val VELOCIDAD_MIN_PROBABLE_MS = 2.0

/** En qué punto está la animación: sin nada, buscando (cálculo en curso) o enseñando las rutas que llegaron. */
private enum class Fase { REPOSO, BUSCANDO, MOSTRANDO }

/**
 * Decide qué enseña la animación «buscando camino» ([CapaExploracion]) a partir de lo que pasa en la navegación (ver
 * [situacionBusqueda]; la pantalla llama a [alCambiar] con cada cambio de navegación o de posición):
 *
 * - Al empezar un cálculo (vista previa cargando o guiado recalculando) publica de inmediato
 *   `EntradaExploracion(calculando = true)` y, sin bloquear la interfaz, calcula con [ExploracionVisual.explorar] los
 *   segmentos que se abren desde el origen hacia el destino (fuera del hilo principal), que se suman a la entrada.
 * - Al llegar las rutas publica las candidatas (rápida, variantes y «Tu camino»), la elegida y `calculando = false`;
 *   [LIMPIEZA_TRAS_CANDIDATAS_MS] después de que acabe de revelarse la búsqueda, [EntradaExploracion.VACIA].
 * - En libre calcula el camino probable por delante con [ExploracionVisual.caminoProbable] como mucho una vez por
 *   [PERIODO_CAMINO_PROBABLE_MS]: las trazas habituales de la zona ([ProveedorTrazasHabituales]) y, si no hay, la
 *   continuación de la vía por la que se circula ([ExploracionVisual.viaSeguida]). Con el coche casi parado
 *   ([VELOCIDAD_MIN_PROBABLE_MS]) el rumbo no vale y no se predice nada.
 * - Con el ajuste «Búsqueda» apagado ([activada] a falso) no calcula nada y deja la animación vacía.
 *
 * El [ExploracionVisual] por conjunto de vías (región o zona) lo reutiliza el [ProveedorExploracionVisual].
 */
@HiltViewModel
@Suppress("TooManyFunctions") // una máquina de estados: un paso (empezar, terminar, retocar, vaciar...) por función
class ExploracionViewModel
    internal constructor(
        private val exploraciones: ProveedorExploracionVisual,
        private val trazas: ProveedorTrazasHabituales,
        activada: Flow<Boolean>,
        private val calculos: CoroutineDispatcher,
        private val reloj: () -> Long,
    ) : ViewModel() {
        @Inject
        constructor(
            exploraciones: ProveedorExploracionVisual,
            trazas: ProveedorTrazasHabituales,
            ajustes: RepositorioAjustesConduccion,
            @DispatcherDefault calculos: CoroutineDispatcher,
        ) : this(
            exploraciones,
            trazas,
            ajustes.ajustes.map { it.mostrarExploracion },
            calculos,
            SystemClock::elapsedRealtime,
        )

        private val publicada = MutableStateFlow(EntradaExploracion.VACIA)

        /** Lo que la capa del mapa debe enseñar ahora. */
        internal val entrada: StateFlow<EntradaExploracion> = publicada.asStateFlow()

        private var activa = true
        private var fase = Fase.REPOSO
        private var trabajo: Job? = null
        private var limpieza: Job? = null
        private var segmentosDesdeMs: Long? = null
        private var ultimoProbableMs: Long? = null

        init {
            viewModelScope.launch {
                activada.distinctUntilChanged().collect { encendida ->
                    activa = encendida
                    if (!encendida) vaciar()
                }
            }
        }

        /** La navegación o la posición cambiaron: pone la animación al día. */
        internal fun alCambiar(situacion: SituacionBusqueda) {
            if (!activa) return
            when (fase) {
                Fase.BUSCANDO -> {
                    if (!situacion.calculando) terminarBusqueda(situacion)
                }

                Fase.MOSTRANDO -> {
                    if (situacion.buscable) empezarBusqueda(situacion) else retocarMostrada(situacion)
                }

                Fase.REPOSO -> {
                    when {
                        situacion.buscable -> empezarBusqueda(situacion)
                        situacion.libre -> caminoProbable(situacion)
                        else -> vaciar()
                    }
                }
            }
        }

        private fun empezarBusqueda(situacion: SituacionBusqueda) {
            val origen = situacion.origen ?: return
            val destino = situacion.destino ?: return
            limpieza?.cancel()
            trabajo?.cancel()
            fase = Fase.BUSCANDO
            segmentosDesdeMs = null
            publicada.value = EntradaExploracion(calculando = true)
            trabajo =
                viewModelScope.launch {
                    val segmentos = calcular { exploraciones.cerca(origen)?.explorar(origen, destino) }.orEmpty()
                    // Si las rutas ya llegaron, enseñar la búsqueda tarde no aporta nada.
                    if (fase == Fase.BUSCANDO && activa && segmentos.isNotEmpty()) publicarSegmentos(segmentos)
                }
        }

        private fun publicarSegmentos(segmentos: List<SegmentoExploracion>) {
            segmentosDesdeMs = reloj()
            publicada.update { it.copy(segmentos = segmentos) }
        }

        private fun terminarBusqueda(situacion: SituacionBusqueda) {
            trabajo?.cancel()
            if (situacion.candidatas.isEmpty()) {
                // Sin rutas (error o vista previa cerrada): no hay nada que elegir.
                vaciar()
                return
            }
            val actual = publicada.value
            publicada.value =
                EntradaExploracion(
                    calculando = false,
                    segmentos = actual.segmentos,
                    candidatas = situacion.candidatas,
                    elegida = situacion.elegida,
                )
            fase = Fase.MOSTRANDO
            val espera = reveladoRestanteMs(actual.segmentos.size) + LIMPIEZA_TRAS_CANDIDATAS_MS
            limpieza =
                viewModelScope.launch {
                    delay(espera)
                    vaciar()
                }
        }

        /** Con las rutas a la vista, un cambio de candidatas o de elegida (llega «Tu camino») no reinicia nada. */
        private fun retocarMostrada(situacion: SituacionBusqueda) {
            if (situacion.candidatas.isEmpty()) return
            publicada.update { actual ->
                val mismas = actual.candidatas.map { it.id } == situacion.candidatas.map { it.id }
                if (mismas && actual.elegida == situacion.elegida) {
                    actual
                } else {
                    actual.copy(candidatas = situacion.candidatas, elegida = situacion.elegida)
                }
            }
        }

        /** Lo que falta de revelarse la búsqueda de [segmentos] segmentos; las candidatas esperan a que acabe. */
        private fun reveladoRestanteMs(segmentos: Int): Long {
            val desde = segmentosDesdeMs ?: return 0L
            val duracion = (segmentos * REVELADO_POR_SEGMENTO_MS).coerceIn(REVELADO_MIN_MS, REVELADO_MAX_MS)
            return (desde + duracion - reloj()).coerceAtLeast(0L)
        }

        private fun caminoProbable(situacion: SituacionBusqueda) {
            val posicion = situacion.origen
            val rumbo = situacion.rumbo
            val lento = situacion.velocidadMs?.let { it < VELOCIDAD_MIN_PROBABLE_MS } == true
            if (posicion == null || rumbo == null || lento) {
                vaciar()
                return
            }
            val ahora = reloj()
            val ultimo = ultimoProbableMs
            if (ultimo != null && ahora - ultimo < PERIODO_CAMINO_PROBABLE_MS) return
            ultimoProbableMs = ahora
            trabajo?.cancel()
            trabajo =
                viewModelScope.launch {
                    val camino = calcular { caminoDe(posicion, rumbo) }.orEmpty()
                    if (fase == Fase.REPOSO && activa) publicada.value = EntradaExploracion(caminoProbable = camino)
                }
        }

        /** El camino probable en [posicion]: las trazas habituales de la zona o la continuación de la vía seguida. */
        private suspend fun caminoDe(
            posicion: PuntoGeo,
            rumbo: Double,
        ): List<PuntoGeo>? {
            val exploracion = exploraciones.cerca(posicion) ?: return null
            val via = exploracion.viaSeguida(posicion, rumbo)
            return exploracion.caminoProbable(posicion, rumbo, via, trazas.cerca(posicion))
        }

        /** Todo a cero: nada que enseñar (la capa limpia sus líneas). */
        private fun vaciar() {
            trabajo?.cancel()
            limpieza?.cancel()
            fase = Fase.REPOSO
            segmentosDesdeMs = null
            if (publicada.value != EntradaExploracion.VACIA) publicada.value = EntradaExploracion.VACIA
        }

        /**
         * Corre [bloque] fuera del hilo principal. La animación es decoración: un fallo al leer las vías o al buscar no
         * debe tumbar la app, y se queda sin animación.
         */
        @Suppress("TooGenericExceptionCaught", "SwallowedException")
        private suspend fun <T> calcular(bloque: suspend () -> T?): T? =
            try {
                withContext(calculos) { bloque() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }

        override fun onCleared() {
            trabajo?.cancel()
            limpieza?.cancel()
        }
    }
