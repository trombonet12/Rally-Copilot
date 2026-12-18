package app.trombito.rallycopilot.domain.navegacion

import app.trombito.rallycopilot.domain.ritmo.ProveedorPerfilRitmo
import app.trombito.rallycopilot.domain.ritmo.SinPerfilRitmo
import app.trombito.rallycopilot.domain.ritmo.tiempoEstimadoS
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ProveedorParadasRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.domain.ruta.RumboDeSalida
import app.trombito.rallycopilot.domain.ruta.SinParadasRuta
import app.trombito.rallycopilot.domain.ruta.ValoracionRuta
import app.trombito.rallycopilot.domain.ubicacion.FuenteUbicacion
import app.trombito.rallycopilot.domain.ubicacion.posicionEstimadaActual
import app.trombito.rallycopilot.motor.ruta.PenalizacionParadas
import app.trombito.rallycopilot.motor.ruta.PerfilRitmo
import app.trombito.rallycopilot.motor.ruta.Ruta
import kotlinx.coroutines.withTimeoutOrNull

/** Qué pasó al pedir una ruta a un destino sin pasar por la vista previa (por ejemplo, por voz). */
sealed interface ResultadoInicioRuta {
    /**
     * Guiando hacia el destino; [tiempoS] es el tiempo estimado con el ritmo aprendido (no el de Valhalla) y [distanciaM]
     * la de la ruta calculada (con las paradas pendientes).
     */
    data class Iniciada(
        val tiempoS: Double,
        val distanciaM: Double,
    ) : ResultadoInicioRuta

    /** No hay sesión de conducción abierta (el servicio solo se arranca desde el mapa). */
    data object SinConduccion : ResultadoInicioRuta

    /** Sin fijación GPS a tiempo. */
    data object SinPosicion : ResultadoInicioRuta

    /** No están instalados los datos de rutas. */
    data object SinDatos : ResultadoInicioRuta

    data class Error(
        val motivo: String,
    ) : ResultadoInicioRuta
}

/**
 * «Ir a [destino]» sin vista previa: calcula la ruta desde la posición actual (la más rápida; guiando, con el perfil y
 * las paradas pendientes del guiado) y empieza el guiado, o, si ya se guía, cambia el destino final conservando las
 * paradas ([ControlNavegacion.cambiarDestino]). Lo usan las órdenes de voz; la vista previa del mapa tiene su propio
 * flujo en la UI. El tiempo que devuelve (y que dice la voz) es el estimado con el [perfilRitmo] más la espera
 * esperada en semáforos, stops, cedas y rotondas ([paradasRuta]), como en la vista previa.
 */
class IniciarRutaA(
    private val control: ControlNavegacion,
    private val enrutador: Enrutador,
    private val ubicacion: FuenteUbicacion,
    private val perfilRitmo: ProveedorPerfilRitmo = SinPerfilRitmo,
    private val paradasRuta: ProveedorParadasRuta = SinParadasRuta,
    /**
     * El tiempo personal total (ritmo, factor, paradas e incidencias), la misma cifra con la que se elige la ruta; sin
     * él se usa [perfilRitmo] más [paradasRuta].
     */
    private val valoracion: ValoracionRuta? = null,
) {
    @Suppress("ReturnCount") // cada salida temprana es un resultado distinto (sin sesión, sin posición)
    suspend operator fun invoke(destino: Destino): ResultadoInicioRuta {
        val estado = control.estado.value
        if (estado is EstadoNavegacion.Inactiva) return ResultadoInicioRuta.SinConduccion
        val posicion = ubicacion.posicionEstimadaActual() ?: return ResultadoInicioRuta.SinPosicion
        val origen = posicion.cruda.punto
        // Si ya se va en marcha, la ruta sale hacia delante (sin media vuelta en una vía de doble sentido).
        val rumbo = RumboDeSalida.de(posicion.velocidadMs ?: posicion.cruda.velocidadMs, posicion.rumboGrados)
        val guiando = estado as? EstadoNavegacion.Guiando
        val perfil = guiando?.perfil ?: PerfilRuta.MAS_RAPIDA
        val paradas = guiando?.paradas.orEmpty()
        return when (
            val resultado =
                enrutador.rutaConParadas(
                    origen,
                    paradas.map { it.punto },
                    destino.punto,
                    perfil,
                    rumbo,
                )
        ) {
            is ResultadoRuta.Ok -> {
                if (guiando != null) {
                    control.cambiarDestino(destino)
                } else {
                    control.empezar(destino, perfil, resultado.ruta)
                }
                val ritmo = withTimeoutOrNull(ESPERA_PERFIL_MS) { perfilRitmo.perfil() } ?: PerfilRitmo()
                val tiempoS =
                    valoracion?.tiempoPersonalS(resultado.ruta, ritmo)
                        ?: resultado.ruta.tiempoEstimadoS(ritmo, esperaDeParadasS(resultado.ruta))
                ResultadoInicioRuta.Iniciada(tiempoS, resultado.ruta.longitudM)
            }

            ResultadoRuta.SinDatos -> {
                ResultadoInicioRuta.SinDatos
            }

            is ResultadoRuta.Error -> {
                ResultadoInicioRuta.Error(resultado.motivo)
            }
        }
    }

    private suspend fun esperaDeParadasS(ruta: Ruta): Double =
        withTimeoutOrNull(ESPERA_PARADAS_MS) { PenalizacionParadas.segundos(paradasRuta.paradas(ruta), 0.0) } ?: 0.0
}

/** Lo máximo que se espera al perfil de ritmo; pasado, el tiempo se estima con el perfil de partida. */
private const val ESPERA_PERFIL_MS = 1_500L

/** Lo máximo que se espera a las paradas de la ruta; pasado, el tiempo se dice sin ellas. */
private const val ESPERA_PARADAS_MS = 1_500L
