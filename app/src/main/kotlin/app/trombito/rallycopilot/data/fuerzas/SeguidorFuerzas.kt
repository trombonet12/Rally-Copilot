package app.trombito.rallycopilot.data.fuerzas

import app.trombito.rallycopilot.domain.fuerzas.FuerzaG
import app.trombito.rallycopilot.domain.fuerzas.FuerzasEnVivo
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ubicacion.PosicionEstimada
import app.trombito.rallycopilot.motor.fuerzas.AcumuladorEstilo
import app.trombito.rallycopilot.motor.fuerzas.CalculadorFuerzas
import app.trombito.rallycopilot.motor.fuerzas.ResumenEstilo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Las fuerzas G de la conducción, calculadas con el GPS (no con el acelerómetro: no dependen de cómo vaya el móvil).
 * Mientras [estado] es libre o guiado recoge las [posiciones] (que ya recoge el servicio de navegación y se comparten:
 * no enciende el GPS por su cuenta), calcula la fuerza de cada fijación precisa con [CalculadorFuerzas] y la publica
 * en [actual] (null fuera de la conducción). Si hay un viaje abierto con [abrirViaje], además le acumula el estilo
 * ([AcumuladorEstilo]) con el límite de velocidad que da [limiteKmh] (el que ya enseña el mapa; null si no se sabe).
 * El viaje lo abre y cierra [RepositorioRecorridosConEstilo] al empezar y terminar el recorrido.
 */
class SeguidorFuerzas(
    estado: Flow<EstadoNavegacion>,
    private val posiciones: () -> Flow<PosicionEstimada>,
    private val limiteKmh: () -> Int?,
    alcance: CoroutineScope,
) : FuerzasEnVivo {
    private val fuerza = MutableStateFlow<FuerzaG?>(null)
    override val actual: StateFlow<FuerzaG?> = fuerza.asStateFlow()

    /** Protege el calculador, el viaje y el acumulador: los tocan el colector y quien abre o cierra el viaje. */
    private val candado = Any()
    private val calculador = CalculadorFuerzas()
    private var viajeId: Long? = null
    private var acumulador: AcumuladorEstilo? = null

    init {
        alcance.launch { vigilar(estado) }
    }

    /**
     * Empieza a acumular el estilo del recorrido [idRecorrido] (descarta lo de un viaje anterior sin cerrar) y el
     * cálculo de fuerzas parte de cero: la primera fijación del viaje solo da referencia.
     */
    fun abrirViaje(idRecorrido: Long) {
        synchronized(candado) {
            calculador.reiniciar()
            viajeId = idRecorrido
            acumulador = AcumuladorEstilo()
        }
    }

    /** Cierra el viaje [idRecorrido] y devuelve su estilo; null si no era el viaje abierto o no hay ninguno. */
    fun cerrarViaje(idRecorrido: Long): ResumenEstilo? =
        synchronized(candado) {
            if (viajeId != idRecorrido) return null
            val resumen = acumulador?.resumen()
            viajeId = null
            acumulador = null
            resumen
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun vigilar(estado: Flow<EstadoNavegacion>) {
        estado
            .map { it is EstadoNavegacion.Libre || it is EstadoNavegacion.Guiando }
            .distinctUntilChanged()
            .collectLatest { conduciendo -> if (conduciendo) conducir() }
    }

    private suspend fun conducir() {
        synchronized(candado) { calculador.reiniciar() }
        try {
            posiciones().collect { posicion ->
                if (posicion.precisa) alFijar(posicion)
            }
        } finally {
            fuerza.value = null
        }
    }

    private fun alFijar(posicion: PosicionEstimada) {
        val tiempoMs = posicion.cruda.tiempoMs
        val limite = limiteKmh()
        val punto = posicion.cruda.punto
        val muestra =
            synchronized(candado) {
                calculador.actualizar(tiempoMs, posicion.velocidadMs, posicion.rumboGrados).also {
                    acumulador?.anadir(tiempoMs, posicion.velocidadMs, it, limite, punto)
                }
            }
        if (muestra != null) fuerza.value = FuerzaG(muestra.longitudinalG, muestra.lateralG, muestra.tiempoMs)
    }
}
