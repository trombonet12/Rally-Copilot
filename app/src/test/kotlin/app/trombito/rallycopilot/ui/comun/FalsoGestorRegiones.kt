package app.trombito.rallycopilot.ui.comun

import app.trombito.rallycopilot.domain.region.EstadoRegion
import app.trombito.rallycopilot.domain.region.EstadoRegiones
import app.trombito.rallycopilot.domain.region.GestorRegiones
import app.trombito.rallycopilot.domain.region.ProgresoCapas
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.region.CapaRegion
import app.trombito.rallycopilot.motor.region.CapasRegion
import app.trombito.rallycopilot.motor.region.NivelSatelite
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Gestor de regiones de pruebas: el estado se cambia a mano y recuerda lo que se le pidió. */
class FalsoGestorRegiones(
    inicial: List<EstadoRegion> = emptyList(),
) : GestorRegiones {
    val estadoMutable = MutableStateFlow(EstadoRegiones(inicial))
    override val estado: StateFlow<EstadoRegiones> = estadoMutable

    val descargadas = mutableListOf<String>()
    val borradas = mutableListOf<String>()
    val capasPedidas = mutableListOf<Pair<String, CapasRegion>>()
    val capasQuitadas = mutableListOf<Pair<String, CapaRegion>>()
    val canceladas = mutableListOf<String>()

    override fun descargar(id: String) {
        descargadas += id
    }

    override fun descargarCapas(
        id: String,
        capas: CapasRegion,
    ) {
        capasPedidas += id to capas
    }

    override fun quitarCapa(
        id: String,
        capa: CapaRegion,
    ) {
        capasQuitadas += id to capa
    }

    override fun cancelarDescarga(id: String) {
        canceladas += id
    }

    override fun borrar(id: String) {
        borradas += id
    }

    /** Cuántas veces se pidió bajar el índice de regiones. */
    var indicesPedidos = 0
        private set

    override fun refrescarIndice() {
        indicesPedidos++
    }
}

/** Un cuadrado de [lado] grados con la esquina sur-oeste en ([sur], [oeste]) como región de pruebas. */
@Suppress("LongParameterList") // fixture de prueba: cada parámetro tiene su valor por defecto
fun regionCuadrada(
    id: String,
    nombre: String,
    sur: Double,
    oeste: Double,
    lado: Double = 2.0,
    conContorno: Boolean = true,
    bytes: Long = 100_000_000L,
    bytesRelieve: Long = 0L,
    instalada: Boolean = false,
    actualizable: Boolean = false,
    progreso: Float? = null,
    relieveInstalado: Boolean = false,
    sateliteInstalado: NivelSatelite = NivelSatelite.NINGUNO,
    bytesSatelite: Map<NivelSatelite, Long> = emptyMap(),
    bytesSateliteInstalado: Long = 0L,
    capas: ProgresoCapas = ProgresoCapas(),
): EstadoRegion {
    val norte = sur + lado
    val este = oeste + lado
    return EstadoRegion(
        id = id,
        nombre = nombre,
        bbox = Rectangulo(oeste = oeste, sur = sur, este = este, norte = norte),
        anillos =
            if (conContorno) {
                listOf(listOf(PuntoGeo(sur, oeste), PuntoGeo(sur, este), PuntoGeo(norte, este), PuntoGeo(norte, oeste)))
            } else {
                emptyList()
            },
        bytes = bytes,
        bytesRelieve = bytesRelieve,
        instalada = instalada,
        actualizable = actualizable,
        progreso = progreso,
        relieveInstalado = relieveInstalado,
        sateliteInstalado = sateliteInstalado,
        bytesSatelite = bytesSatelite,
        bytesSateliteInstalado = bytesSateliteInstalado,
        capas = capas,
    )
}
