package app.trombito.rallycopilot.data.comunidad.nostr

import app.trombito.rallycopilot.motor.comunidad.nostr.EventoNostr
import app.trombito.rallycopilot.motor.comunidad.nostr.FiltroNostr
import app.trombito.rallycopilot.motor.comunidad.nostr.MensajeCliente
import app.trombito.rallycopilot.motor.comunidad.nostr.MensajeRelay
import app.trombito.rallycopilot.motor.comunidad.nostr.NostrInvalido
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * Lo que pasó en una sesión con un relay: ids de eventos [aceptados] (un `duplicate:` cuenta como aceptado), cuántos se
 * [rechazaron] o no se contestaron, los eventos [recibidos] y si el relay llegó a enviar todo lo almacenado
 * ([completo]: recibió el `EOSE` a tiempo).
 */
data class ResultadoRelay(
    val aceptados: Set<String>,
    val rechazados: Int,
    val recibidos: List<EventoNostr>,
    val completo: Boolean,
)

/**
 * Una sesión corta con un relay: abre, publica los eventos esperando su `OK`, se suscribe y recoge lo almacenado hasta
 * el `EOSE`, cierra la suscripción y la conexión. Si la conexión falla reintenta con backoff exponencial
 * ([retardoInicialMs] · 2ⁿ, [intentos] en total) y, agotados los intentos, lanza [IOException]. Un relay que rechaza un
 * evento (`OK false`) no es un fallo de conexión: se cuenta y se sigue. Nunca registra contenidos ni claves.
 */
class ClienteRelay(
    private val abridor: AbridorRelay,
    private val plazoMs: Long = PLAZO_MS,
    private val intentos: Int = INTENTOS,
    private val retardoInicialMs: Long = RETARDO_INICIAL_MS,
    private val esperar: suspend (Long) -> Unit = { delay(it) },
) {
    /** @throws IOException si no se logra una sesión tras todos los intentos. */
    suspend fun sincronizar(
        url: String,
        publicar: List<EventoNostr>,
        filtros: List<FiltroNostr>,
    ): ResultadoRelay {
        var ultimo: IOException? = null
        for (intento in 0 until intentos) {
            try {
                return sesion(url, publicar, filtros)
            } catch (e: IOException) {
                ultimo = e
                if (intento < intentos - 1) esperar(retardoInicialMs shl intento)
            }
        }
        throw IOException("Relay no disponible tras $intentos intentos", ultimo)
    }

    private suspend fun sesion(
        url: String,
        publicar: List<EventoNostr>,
        filtros: List<FiltroNostr>,
    ): ResultadoRelay {
        val enlace = abridor.abrir(url)
        try {
            val (aceptados, rechazados) = publicarEventos(enlace, publicar)
            val (recibidos, completo) = descargar(enlace, filtros)
            return ResultadoRelay(aceptados, rechazados, recibidos, completo)
        } finally {
            enlace.cerrar()
        }
    }

    private suspend fun publicarEventos(
        enlace: EnlaceRelay,
        eventos: List<EventoNostr>,
    ): Pair<Set<String>, Int> {
        if (eventos.isEmpty()) return emptySet<String>() to 0
        val pendientes = eventos.map { it.id }.toMutableSet()
        val aceptados = mutableSetOf<String>()
        var rechazados = 0
        for (evento in eventos) enlace.enviar(MensajeCliente.Publicar(evento).json())
        withTimeoutOrNull(plazoMs) {
            while (pendientes.isNotEmpty()) {
                val m = siguiente(enlace) ?: throw IOException("El relay cerró la conexión")
                if (m is MensajeRelay.Respuesta && pendientes.remove(m.id)) {
                    if (m.aceptado || m.motivo.startsWith(PREFIJO_DUPLICADO)) aceptados += m.id else rechazados++
                }
            }
        }
        return aceptados to (rechazados + pendientes.size) // sin respuesta a tiempo = no entregado
    }

    private suspend fun descargar(
        enlace: EnlaceRelay,
        filtros: List<FiltroNostr>,
    ): Pair<List<EventoNostr>, Boolean> {
        if (filtros.isEmpty()) return emptyList<EventoNostr>() to true
        val recibidos = mutableListOf<EventoNostr>()
        var completo = false
        enlace.enviar(MensajeCliente.Suscribir(SUSCRIPCION, filtros).json())
        withTimeoutOrNull(plazoMs) {
            var abierta = true
            while (abierta) {
                when (val m = siguiente(enlace) ?: throw IOException("El relay cerró la conexión")) {
                    is MensajeRelay.Evento -> {
                        if (m.suscripcion == SUSCRIPCION && recibidos.size < MAX_RECIBIDOS) recibidos += m.evento
                    }

                    is MensajeRelay.FinAlmacenados -> {
                        if (m.suscripcion == SUSCRIPCION) {
                            completo = true
                            abierta = false
                        }
                    }

                    is MensajeRelay.Cerrada -> {
                        if (m.suscripcion == SUSCRIPCION) abierta = false
                    }

                    else -> {
                        Unit
                    }
                }
            }
        }
        try {
            enlace.enviar(MensajeCliente.Cerrar(SUSCRIPCION).json())
        } catch (_: IOException) {
            // Ya está todo recogido: si la conexión se rompe al cerrar, no cambia nada.
        }
        return recibidos to completo
    }

    /** El siguiente mensaje bien formado; ignora basura (hasta [MAX_BASURA] seguidos) y devuelve null al cerrarse. */
    private suspend fun siguiente(enlace: EnlaceRelay): MensajeRelay? {
        var basura = 0
        while (true) {
            val texto = enlace.recibir() ?: return null
            try {
                return MensajeRelay.leer(texto)
            } catch (_: NostrInvalido) {
                if (++basura > MAX_BASURA) throw IOException("El relay envía mensajes ilegibles")
            }
        }
    }

    companion object {
        const val PLAZO_MS = 10_000L
        const val INTENTOS = 3
        const val RETARDO_INICIAL_MS = 1_000L
        const val MAX_RECIBIDOS = 1_000
        private const val MAX_BASURA = 50
        private const val SUSCRIPCION = "rc1"
        private const val PREFIJO_DUPLICADO = "duplicate"
    }
}
