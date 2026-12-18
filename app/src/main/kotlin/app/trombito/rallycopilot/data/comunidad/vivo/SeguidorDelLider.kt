package app.trombito.rallycopilot.data.comunidad.vivo

import app.trombito.rallycopilot.domain.navegacion.ControlNavegacion
import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.motor.comunidad.vivo.SeguimientoLider
import app.trombito.rallycopilot.motor.geo.PuntoGeo

/**
 * La navegación del seguidor (DECISIONES § v2.2): una ruta guiada hacia el coche del líder, recalculada con el límite
 * de frecuencia de [SeguimientoLider]. Solo llama a la API pública de [ControlNavegacion]:
 *
 * - En libre (o tras llegar) calcula la ruta con el [enrutador] desde [miPosicion], saliendo hacia [miRumbo] (sin él,
 *   en una vía de doble sentido mandaría una media vuelta), y la empieza.
 * - Si ya guía hacia el líder, cambia el destino (el servicio recalcula desde donde estoy).
 * - Si guía a otro sitio, lo sustituye por el líder y quita sus paradas pendientes.
 * - Con la conducción parada, en un reconocimiento o con error no hace nada: no se arranca el servicio en segundo plano
 *   ni se pisa un reconocimiento.
 *
 * Los destinos propios llevan [PREFIJO_DESTINO] en el nombre para reconocerlos.
 */
@Suppress("LongParameterList") // las piezas se inyectan como lambdas para sustituirlas en las pruebas
class SeguidorDelLider(
    private val enrutador: Enrutador,
    private val control: () -> ControlNavegacion,
    private val miPosicion: () -> PuntoGeo?,
    reloj: () -> Long,
    private val regla: SeguimientoLider = SeguimientoLider(reloj),
    private val perfil: PerfilRuta = PerfilRuta.MAS_RAPIDA,
    /** Rumbo del coche (desde el norte) si va en marcha; null parado o sin rumbo fiable. */
    private val miRumbo: () -> Double? = { null },
) {
    /** El líder está ahora en [punto]: recalcula hacia él si toca. Llamar de uno en uno (no reentrante). */
    suspend fun alMoverseElLider(
        nombre: String,
        punto: PuntoGeo,
    ) {
        if (!regla.debeRecalcular(punto)) return
        val destino = Destino(PREFIJO_DESTINO + nombre, punto)
        val navegacion = control()
        when (val estado = navegacion.estado.value) {
            is EstadoNavegacion.Guiando -> {
                regla.registrar(punto)
                redirigir(navegacion, estado, destino)
            }

            is EstadoNavegacion.Libre -> {
                if (estado.reconocimientoTramoId == null) empezarGuiado(navegacion, destino)
            }

            is EstadoNavegacion.Llegada -> {
                empezarGuiado(navegacion, destino)
            }

            is EstadoNavegacion.Inactiva, is EstadoNavegacion.Error -> {
                Unit
            }
        }
    }

    /** Ya no se sigue (soy líder o acaba la sesión): si la guía era hacia el líder, vuelvo al modo libre. */
    fun parar() {
        regla.reiniciar()
        val navegacion = control()
        val estado = navegacion.estado.value
        if (estado is EstadoNavegacion.Guiando && estado.destino.nombre.startsWith(PREFIJO_DESTINO)) {
            navegacion.empezarLibre()
        }
    }

    private fun redirigir(
        navegacion: ControlNavegacion,
        estado: EstadoNavegacion.Guiando,
        destino: Destino,
    ) {
        if (estado.destino != destino) navegacion.cambiarDestino(destino)
        if (!estado.destino.nombre.startsWith(PREFIJO_DESTINO)) {
            repeat(estado.paradas.size) { navegacion.quitarParada(0) }
        }
    }

    private suspend fun empezarGuiado(
        navegacion: ControlNavegacion,
        destino: Destino,
    ) {
        val origen = miPosicion() ?: return
        // También si falla: el límite de frecuencia cuenta intentos, no éxitos.
        regla.registrar(destino.punto)
        val resultado = enrutador.rutaConParadas(origen, emptyList(), destino.punto, perfil, miRumbo())
        if (resultado is ResultadoRuta.Ok) navegacion.empezar(destino, perfil, resultado.ruta)
    }

    companion object {
        const val PREFIJO_DESTINO = "Siguiendo a "
    }
}
