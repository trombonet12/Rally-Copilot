package app.trombito.rallycopilot.ui.mapa

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.di.DispatcherDefault
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.FuentePasadasCaos
import app.trombito.rallycopilot.domain.tramos.PasadasDeTramo
import app.trombito.rallycopilot.domain.tramos.ProveedorCrono
import app.trombito.rallycopilot.motor.tramos.CharlaCaos
import app.trombito.rallycopilot.motor.tramos.Fantasma
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Cada cuánto se renueva la charla del coro: más rápido que un bocadillo, para que no pare de hablar nadie. */
internal const val PERIODO_CHARLA_CAOS_MS = 600L

/** Reloj monotónico en milisegundos (no salta si cambia la hora del móvil). */
private fun relojMonotonico(): Long = System.nanoTime() / NANOS_POR_MS

private const val NANOS_POR_MS = 1_000_000L

/**
 * El modo caos de fantasmas (easter egg). [alTocarPuck] cuenta los toques sobre el coche propio (el mapa los avisa);
 * al quinto seguido (en menos de 2 s) se activa con TODAS las pasadas guardadas del tramo vivo (hasta
 * [MAX_FANTASMAS_CAOS], por [FuentePasadasCaos]) y, con otros cinco, se apaga. También se apaga solo al cruzar la meta
 * o al cambiar o acabar el tramo. Con el modo activo, [estado] lleva un fantasma por pasada (numerados desde 1 por
 * tiempo, con su color; ver [fantasmaCaos]) colocados con el cronómetro del tramo, y el coro de bocadillos de todos
 * ellos, que se renueva cada [PERIODO_CHARLA_CAOS_MS] sin tocar la charla normal. Solo funciona con un tramo guardado
 * vivo: en una sección de ruta (sin tramo propio) no hay pasadas que mostrar y avisa con [EventoCaos.SIN_PASADAS].
 */
@HiltViewModel
class ModoCaosViewModel(
    private val proveedor: ProveedorCrono,
    private val fuente: FuentePasadasCaos,
    private val motor: CharlaCaos = CharlaCaos(),
    private val reloj: () -> Long = ::relojMonotonico,
    private val periodoCharlaMs: Long = PERIODO_CHARLA_CAOS_MS,
    private val calculo: CoroutineDispatcher,
) : ViewModel() {
    /** Dagger no admite los parámetros por defecto del principal: este es el que inyecta Hilt. */
    @Inject
    constructor(
        proveedor: ProveedorCrono,
        fuente: FuentePasadasCaos,
        @DispatcherDefault calculo: CoroutineDispatcher,
    ) : this(proveedor, fuente, CharlaCaos(), ::relojMonotonico, PERIODO_CHARLA_CAOS_MS, calculo)

    private class Referencia(
        val numero: Int,
        val fantasma: Fantasma,
    )

    private val _estado = MutableStateFlow(EstadoCaos())

    /** Lo que el mapa pinta del modo caos; con `activo` false no hay que tocar nada. */
    val estado: StateFlow<EstadoCaos> = _estado.asStateFlow()

    private val _eventos = MutableSharedFlow<EventoCaos>(extraBufferCapacity = EVENTOS_PENDIENTES)

    /** Avisos para decir en voz baja: activado, apagado o sin pasadas. */
    val eventos: SharedFlow<EventoCaos> = _eventos.asSharedFlow()

    private val detector = DetectorToquesRapidos()
    private var tramoId: String? = null
    private var referencias: List<Referencia> = emptyList()
    private var carga: Job? = null
    private var charla: Job? = null

    init {
        viewModelScope.launch { proveedor.crono.collect(::alCambiarCrono) }
    }

    /** Un toque sobre el coche propio. Al quinto seguido, en menos de 2 s, se alterna el modo caos. */
    fun alTocarPuck() {
        if (!detector.toque(reloj())) return
        if (_estado.value.activo) {
            apagar()
            _eventos.tryEmit(EventoCaos.DESACTIVADO)
        } else {
            encender()
        }
    }

    private fun encender() {
        val id =
            proveedor.crono.value
                ?.takeIf { it.resultado == null }
                ?.tramo
                ?.id
        if (id == null) {
            _eventos.tryEmit(EventoCaos.SIN_PASADAS)
            return
        }
        carga?.cancel()
        carga =
            viewModelScope.launch {
                val datos = fuente.de(id, MAX_FANTASMAS_CAOS)
                // Cada fantasma recorre la traza del tramo al crearse: fuera del hilo principal.
                val refs = datos?.let { withContext(calculo) { referenciasDe(it) } }.orEmpty()
                val sigueVivo =
                    proveedor.crono.value
                        ?.takeIf { it.resultado == null }
                        ?.tramo
                        ?.id == id
                if (refs.isEmpty() || !sigueVivo) {
                    if (refs.isEmpty()) _eventos.tryEmit(EventoCaos.SIN_PASADAS)
                    return@launch
                }
                tramoId = id
                referencias = refs
                motor.reiniciar()
                _estado.value = EstadoCaos(activo = true)
                proveedor.crono.value?.let(::colocar)
                empezarCharla()
                _eventos.tryEmit(EventoCaos.ACTIVADO)
            }
    }

    private fun apagar() {
        carga?.cancel()
        charla?.cancel()
        charla = null
        tramoId = null
        referencias = emptyList()
        detector.reiniciar()
        _estado.value = EstadoCaos()
    }

    /** Una referencia por pasada, numerada desde 1 por tiempo (la fuente ya las da de la más rápida a la más lenta). */
    private fun referenciasDe(datos: PasadasDeTramo): List<Referencia> =
        datos.pasadas
            .mapIndexedNotNull { i, pasada ->
                try {
                    Referencia(i + 1, Fantasma(datos.tramo, pasada))
                } catch (_: IllegalArgumentException) {
                    null
                }
            }.take(MAX_FANTASMAS_CAOS)

    private fun alCambiarCrono(crono: CronoEnCurso?) {
        if (!_estado.value.activo) return
        if (crono == null || crono.resultado != null || crono.tramo?.id != tramoId) {
            apagar()
        } else {
            colocar(crono)
        }
    }

    /** Pone cada fantasma donde iba su pasada al tiempo del cronómetro del tramo (el que aún no ha salido no sale). */
    private fun colocar(crono: CronoEnCurso) {
        val fantasmas =
            referencias.mapNotNull { r ->
                r.fantasma.posicionEn(crono.transcurridoMs)?.let { fantasmaCaos(r.numero, it) }
            }
        _estado.update { it.copy(fantasmas = fantasmas) }
    }

    private fun empezarCharla() {
        charla?.cancel()
        charla =
            viewModelScope.launch {
                while (true) {
                    val dichos = motor.turno(reloj(), referencias.size)
                    val coro = dichos.map { ParlaCaos(it.indice + 1, it.texto) }
                    _estado.update { it.copy(charla = CharlaEnMapa.deCaos(coro)) }
                    delay(periodoCharlaMs)
                }
            }
    }

    private companion object {
        const val EVENTOS_PENDIENTES = 4
    }
}
