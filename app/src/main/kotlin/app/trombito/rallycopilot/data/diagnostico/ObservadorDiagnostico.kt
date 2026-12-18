package app.trombito.rallycopilot.data.diagnostico

import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.ubicacion.PosicionEstimada
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/** Lo que observa [ObservadorDiagnostico]: los flujos de navegación, cronómetro y GPS, y los ajustes de voz. */
class FuentesDiagnostico(
    val estado: Flow<EstadoNavegacion>,
    val crono: Flow<CronoEnCurso?>,
    val posiciones: () -> Flow<PosicionEstimada>,
    val ajustesVoz: suspend () -> AjustesConduccion? = { null },
)

/**
 * Anota en el [registro] lo que ya publican la sesión de navegación, el cronómetro y el GPS, sin tocar a sus
 * dueños: observa las [fuentes] desde [alcance] (de proceso). Las posiciones solo se recogen mientras hay una
 * conducción libre o guiada, que es cuando el servicio ya las está recogiendo (no enciende el GPS por su cuenta).
 * Nunca escribe coordenadas: km, segundos, deltas, nombres de tramo, precisiones y velocidades.
 *
 * Al empezar a navegar anota también los canales de voz activos (ver [AnotadorVoz]): sin eso no se distingue un
 * copiloto callado por ajuste de uno que falla.
 */
@Suppress("TooManyFunctions") // una función por tipo de cambio que se anota en el registro
class ObservadorDiagnostico(
    private val fuentes: FuentesDiagnostico,
    private val registro: RegistroDiagnostico,
    private val alcance: CoroutineScope,
    private val relojMonotonicoMs: () -> Long,
    /** La edad con que el mapa recibe cada lectura (la anota la canalización GPS; se resume con el GPS). */
    private val edadAlMapa: EdadPosicion = EdadPosicion(),
) {
    private val estado = fuentes.estado
    private val anotadorVoz = AnotadorVoz(registro, alcance, fuentes.ajustesVoz)

    fun iniciar() {
        alcance.launch {
            var anterior: EstadoNavegacion = EstadoNavegacion.Inactiva
            estado.collect { nuevo ->
                anotarNavegacion(anterior, nuevo)
                anterior = nuevo
            }
        }
        alcance.launch { vigilarGps() }
        val anotadorCrono = AnotadorCrono(registro)
        alcance.launch {
            var anterior: CronoEnCurso? = null
            fuentes.crono.collect { nuevo ->
                anotadorCrono.anotar(anterior, nuevo)
                anterior = nuevo
            }
        }
    }

    private fun anotarNavegacion(
        antes: EstadoNavegacion,
        ahora: EstadoNavegacion,
    ) {
        if (antes::class != ahora::class) {
            anotarCambioDeModo(antes, ahora)
        } else if (antes is EstadoNavegacion.Guiando && ahora is EstadoNavegacion.Guiando) {
            anotarGuiado(antes, ahora)
        }
    }

    private fun anotarCambioDeModo(
        antes: EstadoNavegacion,
        ahora: EstadoNavegacion,
    ) {
        when (ahora) {
            is EstadoNavegacion.Inactiva -> {
                registro.info(ETIQUETA, "navegacion fin modo=${modo(antes)}${resumenFin(antes)}")
            }

            is EstadoNavegacion.Libre -> {
                registro.info(ETIQUETA, "navegacion inicio modo=${modo(ahora)}")
                anotadorVoz.anotar()
            }

            is EstadoNavegacion.Guiando -> {
                registro.info(ETIQUETA, "navegacion inicio modo=guiado perfil=${ahora.perfil.name}")
                registro.info(ETIQUETA, descripcionRuta("ruta calculada", ahora))
                registro.info(ETIQUETA, ManiobraEnRegistro.linea(ahora.ruta, ahora.progreso))
                anotadorVoz.anotar()
            }

            is EstadoNavegacion.Llegada -> {
                registro.info(ETIQUETA, "navegacion llegada")
            }

            is EstadoNavegacion.Error -> {
                registro.error(ETIQUETA, "navegacion error motivo=${sinCoordenadas(ahora.motivo)}")
            }
        }
    }

    private fun anotarGuiado(
        antes: EstadoNavegacion.Guiando,
        ahora: EstadoNavegacion.Guiando,
    ) {
        if (ahora.recalculando && !antes.recalculando) registro.info(ETIQUETA, "navegacion recalculo iniciado")
        if (ahora.ruta !== antes.ruta) {
            registro.info(ETIQUETA, descripcionRuta("ruta recalculada", ahora))
            registro.info(ETIQUETA, ManiobraEnRegistro.linea(ahora.ruta, ahora.progreso))
        }
        if (ahora.paradasHechas > antes.paradasHechas) {
            registro.info(
                ETIQUETA,
                "navegacion parada alcanzada n=${ahora.paradasHechas} pendientes=${ahora.paradas.size}",
            )
        }
    }

    private fun descripcionRuta(
        titulo: String,
        guiado: EstadoNavegacion.Guiando,
    ): String =
        "navegacion $titulo km=${decimal(guiado.ruta.longitudM / METROS_POR_KM)} " +
            "maniobras=${guiado.ruta.maniobras.size} paradas=${guiado.paradas.size}"

    private fun modo(estado: EstadoNavegacion): String =
        when (estado) {
            is EstadoNavegacion.Libre -> if (estado.reconocimientoTramoId != null) "reconocimiento" else "libre"
            is EstadoNavegacion.Guiando -> "guiado"
            is EstadoNavegacion.Llegada -> "llegada"
            is EstadoNavegacion.Error -> "error"
            is EstadoNavegacion.Inactiva -> "inactiva"
        }

    private fun resumenFin(estado: EstadoNavegacion): String =
        if (estado is EstadoNavegacion.Libre) " km=${decimal(estado.distanciaM / METROS_POR_KM)}" else ""

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun vigilarGps() {
        estado
            .map { it is EstadoNavegacion.Libre || it is EstadoNavegacion.Guiando }
            .distinctUntilChanged()
            .collectLatest { conduciendo -> if (conduciendo) vigilarConduccion() }
    }

    private suspend fun vigilarConduccion() =
        coroutineScope {
            val monitor = MonitorGps(registro, alMapa = edadAlMapa)
            launch { fuentes.posiciones().collect { monitor.fijacion(it.cruda, relojMonotonicoMs()) } }
            while (isActive) {
                delay(TICK_GPS_MS)
                monitor.tick(relojMonotonicoMs())
            }
        }

    /** El motivo lo escribe el motor de rutas: se le quita todo número con decimales (una posible coordenada). */
    private fun sinCoordenadas(motivo: String): String = motivo.replace(COORDENADA, "#").take(MAX_MOTIVO)

    private fun decimal(valor: Double): String = String.format(Locale.ROOT, "%.2f", valor)

    private companion object {
        const val ETIQUETA = ETIQUETA_DIAGNOSTICO
        const val TICK_GPS_MS = 1_000L
        const val METROS_POR_KM = 1_000.0
        const val MAX_MOTIVO = 80
        val COORDENADA = Regex("""-?\d+[.,]\d{3,}""")
    }
}
