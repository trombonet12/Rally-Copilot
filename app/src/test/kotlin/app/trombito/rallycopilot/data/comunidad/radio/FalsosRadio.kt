package app.trombito.rallycopilot.data.comunidad.radio

import app.trombito.rallycopilot.data.comunidad.nostr.AbridorRelay
import app.trombito.rallycopilot.data.comunidad.nostr.EnlaceRelay
import app.trombito.rallycopilot.data.escucha.PuertoMicrofono
import app.trombito.rallycopilot.motor.comunidad.nostr.EventoNostr
import app.trombito.rallycopilot.motor.comunidad.nostr.FiltroNostr
import app.trombito.rallycopilot.motor.comunidad.nostr.MensajeCliente
import app.trombito.rallycopilot.motor.comunidad.nostr.MensajeRelay
import kotlinx.coroutines.channels.Channel
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Un relay en vivo en memoria: reenvía cada evento publicado a todas las conexiones suscritas con un filtro que lo
 * admita (también a quien lo publicó, como un relay real) y no guarda nada (eventos efímeros). Puede rechazar o caerse.
 */
class RelayEnVivoFalso : AbridorRelay {
    val publicados = CopyOnWriteArrayList<EventoNostr>()
    var rechazaTodo = false
    var caido = false
    val filtrosRecibidos = CopyOnWriteArrayList<List<FiltroNostr>>()
    private val conexiones = CopyOnWriteArrayList<Conexion>()

    /** Conexiones abiertas ahora mismo. */
    val abiertas: Int get() = conexiones.size

    /** Entrega [evento] a los suscritos sin pasar por ninguna conexión (basura que mete un relay hostil). */
    fun inyectar(evento: EventoNostr) = conexiones.forEach { it.entregar(evento) }

    override suspend fun abrir(url: String): EnlaceRelay {
        if (caido) throw IOException("Relay caído")
        return Conexion().also { conexiones += it }
    }

    private inner class Conexion : EnlaceRelay {
        private val salida = Channel<String>(Channel.UNLIMITED)
        private var suscripcion: String? = null
        private var filtros: List<FiltroNostr> = emptyList()

        override suspend fun enviar(texto: String) {
            if (salida.isClosedForSend) throw IOException("Conexión cerrada")
            when (val mensaje = MensajeCliente.leer(texto)) {
                is MensajeCliente.Publicar -> {
                    publicar(mensaje.evento)
                }

                is MensajeCliente.Suscribir -> {
                    suscripcion = mensaje.suscripcion
                    filtros = mensaje.filtros
                    filtrosRecibidos += mensaje.filtros
                    salida.trySend(MensajeRelay.FinAlmacenados(mensaje.suscripcion).json())
                }

                is MensajeCliente.Cerrar -> {
                    suscripcion = null
                }
            }
        }

        private fun publicar(evento: EventoNostr) {
            publicados += evento
            if (rechazaTodo) {
                salida.trySend(MensajeRelay.Respuesta(evento.id, false, "blocked: no se admite").json())
                return
            }
            salida.trySend(MensajeRelay.Respuesta(evento.id, true, "").json())
            conexiones.forEach { it.entregar(evento) }
        }

        fun entregar(evento: EventoNostr) {
            val id = suscripcion ?: return
            if (filtros.any { it.coincide(evento) }) salida.trySend(MensajeRelay.Evento(id, evento).json())
        }

        override suspend fun recibir(): String? = salida.receiveCatching().getOrNull()

        override fun cerrar() {
            salida.close()
            conexiones.remove(this)
        }
    }
}

/** Reparte las conexiones entre relays falsos según la URL. */
class RedEnVivoFalsa(
    val relays: Map<String, RelayEnVivoFalso>,
) : AbridorRelay {
    override suspend fun abrir(url: String): EnlaceRelay = relays.getValue(url).abrir(url)
}

/** Una grabación falsa: dura lo que dice el [reloj] y da la amplitud que diga [amplitud]. */
class GrabacionFalsa(
    private val reloj: () -> Long,
    private val amplitudDe: () -> Int,
    private val audio: ByteArray,
) : GrabacionEnCurso {
    private val inicio = reloj()
    var terminada = false
        private set
    var cancelada = false
        private set

    override fun amplitud(): Int = amplitudDe()

    override fun terminar(): AudioGrabado? {
        terminada = true
        return AudioGrabado(audio, (reloj() - inicio).toInt())
    }

    override fun cancelar() {
        cancelada = true
    }
}

/** Micrófono falso: puede estar ocupado ([disponible] `false`) y da por defecto voz fuerte. */
class GrabadorFalso(
    private val reloj: () -> Long,
) : GrabadorNota {
    var disponible = true
    var amplitud: () -> Int = { VOZ }
    var audio: ByteArray = ByteArray(2_000) { (it * 7).toByte() }
    val grabaciones = mutableListOf<GrabacionFalsa>()

    override fun iniciar(): GrabacionEnCurso? =
        if (disponible) GrabacionFalsa(reloj, { amplitud() }, audio).also { grabaciones += it } else null

    companion object {
        const val VOZ = 6_000
    }
}

/** Reparto de micrófono falso: cuenta las reservas abiertas. */
class MicrofonoFalso : PuertoMicrofono {
    var reservas = 0
        private set
    var abiertas = 0
        private set

    override suspend fun reservar(): AutoCloseable {
        reservas++
        abiertas++
        var cerrada = false
        return AutoCloseable {
            if (!cerrada) {
                cerrada = true
                abiertas--
            }
        }
    }
}
