package app.trombito.rallycopilot.ui.mapa

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.di.DispatcherDefault
import app.trombito.rallycopilot.domain.ajustes.RepositorioAjustesConduccion
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.ruta.ProveedorTrazasHabituales
import app.trombito.rallycopilot.domain.vias.ProveedorExploracionVisual
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.ExploracionVisual
import app.trombito.rallycopilot.motor.ruta.PasilloExploracion
import app.trombito.rallycopilot.motor.ruta.SegmentoExploracion
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/** Lo máximo que se espera a calcular la exploración acotada al pasillo; pasado, la animación va sin ella. */
internal const val PREPARACION_MAX_MS = 1_500L

/** Topes de la exploración de la animación (vías distintas y metros por la red): sobra para recorrer una ruta larga. */
internal const val ANIMACION_MAX_VIAS = 1_000
internal const val ANIMACION_MAX_METROS = 150_000.0

/** El camino probable de la conducción libre se recalcula como mucho una vez por este tiempo. */
internal const val PERIODO_CAMINO_PROBABLE_MS = 1_000L

/** Por debajo de esta velocidad (m/s, ~7 km/h) el rumbo del GPS es ruido y no se predice el camino. */
internal const val VELOCIDAD_MIN_PROBABLE_MS = 2.0

/** En qué punto está la animación: sin nada, calculando la exploración (línea oculta) o animando (5 s). */
private enum class Fase { REPOSO, PREPARANDO, ANIMANDO }

/**
 * Decide qué enseña la animación «buscando camino» ([CapaExploracion]) a partir de lo que pasa en la navegación (ver
 * [situacionBusqueda]; la pantalla llama a [alCambiar] con cada cambio de navegación o de posición):
 *
 * - **Vista previa**: primero se calcula la ruta (sin animación). Al llegar las rutas la cámara las encuadra como
 *   siempre, la línea de la ruta queda oculta ([EntradaExploracion.ocultarRuta]) y se calcula, fuera del hilo
 *   principal, la exploración acotada al pasillo de las candidatas ([ExploracionVisual.explorar] con `pasillo`; como
 *   mucho [PREPARACION_MAX_MS]). Con ella lista, durante [DURACION_BUSQUEDA_MS] se anima: la exploración se abre
 *   desde el origen, aparecen las candidatas y se dibuja la elegida. Al acabar, [EntradaExploracion.VACIA]: la ruta
 *   vuelve a verse tal cual.
 * - **Saltar**: [saltar] (toque en el mapa) o salir de la vista previa («Empezar», cerrarla) la acaban al instante.
 * - **Recálculo en marcha**: sin animación (distrae conduciendo).
 * - En libre calcula el camino probable por delante con [ExploracionVisual.caminoProbable] como mucho una vez por
 *   [PERIODO_CAMINO_PROBABLE_MS]: las trazas habituales de la zona ([ProveedorTrazasHabituales]) y, si no hay, la
 *   continuación de la vía por la que se circula ([ExploracionVisual.viaSeguida]). Con el coche casi parado
 *   ([VELOCIDAD_MIN_PROBABLE_MS]) el rumbo no vale y no se predice nada.
 * - Con el ajuste «Búsqueda» apagado ([activada] a falso) no calcula nada y deja la animación vacía.
 *
 * Una misma vista previa (mismo destino) se anima una sola vez. Anota en el registro los tiempos y los fallos; una
 * animación nunca debe tumbar la app (ver [calcular]).
 */
@HiltViewModel
@Suppress("TooManyFunctions") // una máquina de estados: un paso (empezar, terminar, retocar, vaciar...) por función
class ExploracionViewModel
    internal constructor(
        private val exploraciones: ProveedorExploracionVisual,
        private val trazas: ProveedorTrazasHabituales,
        activada: Flow<Boolean>,
        private val calculos: CoroutineDispatcher,
        private val registro: RegistroDiagnostico = RegistroDiagnostico.Nulo,
        private val reloj: () -> Long,
    ) : ViewModel() {
        @Inject
        constructor(
            exploraciones: ProveedorExploracionVisual,
            trazas: ProveedorTrazasHabituales,
            ajustes: RepositorioAjustesConduccion,
            @DispatcherDefault calculos: CoroutineDispatcher,
            registro: RegistroDiagnostico,
        ) : this(
            exploraciones,
            trazas,
            ajustes.ajustes.map { it.mostrarExploracion },
            calculos,
            registro,
            SystemClock::elapsedRealtime,
        )

        private val publicada = MutableStateFlow(EntradaExploracion.VACIA)

        /** Lo que la capa del mapa debe enseñar ahora. */
        internal val entrada: StateFlow<EntradaExploracion> = publicada.asStateFlow()

        private var activa = true
        private var fase = Fase.REPOSO
        private var trabajo: Job? = null
        private var limpieza: Job? = null
        private var ultimoProbableMs: Long? = null

        /** El destino de la última vista previa animada: no se repite mientras siga abierta. */
        private var animado: PuntoGeo? = null

        /** Las candidatas y la elegida más recientes (pueden cambiar mientras se prepara: llega «Tu camino»). */
        private var candidatasActuales: List<CandidataExploracion> = emptyList()
        private var elegidaActual: String? = null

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
                Fase.PREPARANDO, Fase.ANIMANDO -> {
                    // Salir de la vista previa («Empezar», cerrarla) acaba la animación al instante.
                    if (situacion.animable && situacion.candidatas.isNotEmpty()) retocar(situacion) else vaciar()
                }

                Fase.REPOSO -> {
                    when {
                        situacion.animable && situacion.candidatas.isNotEmpty() -> {
                            if (situacion.destino != animado) empezar(situacion)
                        }

                        situacion.libre -> {
                            caminoProbable(situacion)
                        }

                        else -> {
                            // Una vista previa que vuelve a cargar (o que se cierra) permite animar la siguiente.
                            if (!situacion.animable || situacion.calculando) animado = null
                            vaciar()
                        }
                    }
                }
            }
        }

        /** El usuario toca el mapa: si hay animación en curso, la ruta aparece al instante. */
        fun saltar() {
            if (fase != Fase.REPOSO) vaciar()
        }

        private fun empezar(situacion: SituacionBusqueda) {
            val ruta = situacion.candidatas.first().puntos
            val origen = ruta.firstOrNull() ?: return
            val destino = ruta.last()
            limpieza?.cancel()
            trabajo?.cancel()
            fase = Fase.PREPARANDO
            animado = situacion.destino
            candidatasActuales = situacion.candidatas
            elegidaActual = situacion.elegida
            // La línea de la ruta se oculta ya: la animación la dibuja (la cámara la encuadra como siempre).
            publicada.value = EntradaExploracion(ocultarRuta = true)
            val desdeMs = reloj()
            trabajo =
                viewModelScope.launch {
                    val pasillo = situacion.candidatas.map { it.puntos }
                    val segmentos =
                        withTimeoutOrNull(PREPARACION_MAX_MS) { explorar(origen, destino, ruta, pasillo) }.orEmpty()
                    registro.info(ETIQUETA, "exploracion segmentos_listos n=${segmentos.size} ms=${reloj() - desdeMs}")
                    if (fase == Fase.PREPARANDO && activa) animar(segmentos)
                }
        }

        private fun animar(segmentos: List<SegmentoExploracion>) {
            fase = Fase.ANIMANDO
            publicada.value =
                EntradaExploracion(
                    segmentos = segmentos,
                    candidatas = candidatasActuales,
                    elegida = elegidaActual,
                    ocultarRuta = true,
                )
            limpieza =
                viewModelScope.launch {
                    delay(DURACION_BUSQUEDA_MS)
                    vaciar()
                }
        }

        /** Los segmentos de [origen] a [destino] acotados al [pasillo]; null (anotado) si no hay vías o falla. */
        private suspend fun explorar(
            origen: PuntoGeo,
            destino: PuntoGeo,
            ruta: List<PuntoGeo>,
            pasillo: List<List<PuntoGeo>>,
        ): List<SegmentoExploracion>? =
            calcular {
                val contexto = currentCoroutineContext()
                val exploracion = exploraciones.delPasillo(ruta)
                if (exploracion == null) {
                    registro.info(ETIQUETA, "exploracion sin_vias")
                    null
                } else {
                    val segmentos =
                        exploracion.explorar(
                            origen,
                            destino,
                            maxVias = ANIMACION_MAX_VIAS,
                            maxMetros = ANIMACION_MAX_METROS,
                            cancelado = { !contexto.isActive },
                            pasillo = PasilloExploracion(pasillo),
                        )
                    if (segmentos.isEmpty() && contexto.isActive) registro.info(ETIQUETA, "exploracion sin_segmentos")
                    segmentos
                }
            }

        /** Con la animación en marcha, un cambio de candidatas o de elegida (llega «Tu camino») no reinicia nada. */
        private fun retocar(situacion: SituacionBusqueda) {
            candidatasActuales = situacion.candidatas
            elegidaActual = situacion.elegida
            if (fase != Fase.ANIMANDO) return
            publicada.update { actual ->
                val mismas = actual.candidatas.map { it.id } == situacion.candidatas.map { it.id }
                if (mismas && actual.elegida == situacion.elegida) {
                    actual
                } else {
                    actual.copy(candidatas = situacion.candidatas, elegida = situacion.elegida)
                }
            }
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
            } catch (e: OutOfMemoryError) {
                // Una animación nunca debe tumbar la app (los cierres de la 2.4 fueron un OutOfMemoryError).
                registro.aviso(ETIQUETA, "exploracion sin memoria")
                null
            } catch (e: Exception) {
                registro.aviso(ETIQUETA, "exploracion error=${e.javaClass.simpleName}")
                null
            }

        override fun onCleared() {
            trabajo?.cancel()
            limpieza?.cancel()
        }

        private companion object {
            const val ETIQUETA = "Exploracion"
        }
    }
