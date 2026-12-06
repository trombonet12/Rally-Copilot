package app.trombito.rallycopilot.data.comunidad.vivo

import app.trombito.rallycopilot.data.comunidad.nostr.AbridorRelay
import app.trombito.rallycopilot.data.comunidad.nostr.EnlaceRelay
import app.trombito.rallycopilot.domain.ubicacion.FuenteUbicacion
import app.trombito.rallycopilot.domain.ubicacion.PosicionEstimada
import app.trombito.rallycopilot.motor.comunidad.nostr.EventoNostr
import app.trombito.rallycopilot.motor.comunidad.nostr.FiltroNostr
import app.trombito.rallycopilot.motor.comunidad.nostr.MensajeCliente
import app.trombito.rallycopilot.motor.comunidad.nostr.MensajeRelay
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs

/** Hora del sistema de las pruebas (ms), compartida entre móviles y relay. */
class RelojFalso(
    @Volatile var ms: Long = 1_800_000_000_000L,
)

/**
 * Un relay Nostr efímero en memoria: reenvía cada evento a las conexiones suscritas cuyo filtro coincide (a todas si
 * [ignoraFiltros]: un relay torpe u hostil) y no guarda nada. Rechaza con `invalid:` los eventos de `created_at` a más
 * de 60 s de su hora, como `strfry` con los efímeros.
 */
class RelayVivoFalso(
    private val reloj: RelojFalso,
    @Volatile var ignoraFiltros: Boolean = false,
) : AbridorRelay {
    private val conexiones = CopyOnWriteArrayList<Conexion>()
    val publicados = CopyOnWriteArrayList<EventoNostr>()

    @Volatile var totalConexiones = 0
        private set

    val abiertas: Int get() = conexiones.count { !it.cerrada }

    /** El relay corta todas las conexiones abiertas (el cliente lo ve como un cierre del servidor). */
    fun caerTodas() = conexiones.forEach { it.cerrar() }

    override suspend fun abrir(url: String): EnlaceRelay {
        totalConexiones++
        return Conexion().also { conexiones += it }
    }

    private fun publicado(
        origen: Conexion,
        evento: EventoNostr,
    ) {
        val desfase = abs(reloj.ms / MS_POR_S - evento.createdAt)
        if (evento.kind !in RANGO_EFIMERO || !evento.idCorrecto() || desfase > MAX_DESFASE_S) {
            origen.salida.trySend(MensajeRelay.Respuesta(evento.id, false, "invalid: efimero rechazado").json())
            return
        }
        publicados += evento
        origen.salida.trySend(MensajeRelay.Respuesta(evento.id, true, "").json())
        for (c in conexiones) {
            val sub = c.suscripcion ?: continue
            if (!c.cerrada && (ignoraFiltros || c.filtros.any { it.coincide(evento) })) {
                c.salida.trySend(MensajeRelay.Evento(sub, evento).json())
            }
        }
    }

    private inner class Conexion : EnlaceRelay {
        val salida = Channel<String>(Channel.UNLIMITED)

        @Volatile var cerrada = false

        @Volatile var suscripcion: String? = null

        @Volatile var filtros: List<FiltroNostr> = emptyList()

        override suspend fun enviar(texto: String) {
            if (cerrada) throw IOException("Conexión cerrada")
            when (val mensaje = MensajeCliente.leer(texto)) {
                is MensajeCliente.Suscribir -> {
                    filtros = mensaje.filtros
                    suscripcion = mensaje.suscripcion
                }

                is MensajeCliente.Publicar -> {
                    publicado(this, mensaje.evento)
                }

                is MensajeCliente.Cerrar -> {
                    suscripcion = null
                }
            }
        }

        override suspend fun recibir(): String? = salida.receiveCatching().getOrNull()

        override fun cerrar() {
            cerrada = true
            salida.close()
        }
    }

    private companion object {
        const val MS_POR_S = 1_000L
        const val MAX_DESFASE_S = 60L
        val RANGO_EFIMERO = 20_000..29_999
    }
}

/** Ubicación que emite lo que se le diga; el último valor se entrega al suscriptor tardío. */
class UbicacionFalsa : FuenteUbicacion {
    private val flujo = MutableSharedFlow<PosicionEstimada>(replay = 1, extraBufferCapacity = 16)

    fun emitir(
        punto: PuntoGeo,
        tiempoMs: Long,
        kmh: Double,
        rumbo: Double,
    ) {
        val ms = kmh / KMH_POR_MS
        flujo.tryEmit(PosicionEstimada(Fijacion(punto, tiempoMs, ms, rumbo, PRECISION_M), ms, rumbo))
    }

    override fun fijaciones(): Flow<Fijacion> = flujo.map { it.cruda }

    override fun posiciones(): Flow<PosicionEstimada> = flujo

    override fun tienePermiso(): Boolean = true

    private companion object {
        const val KMH_POR_MS = 3.6
        const val PRECISION_M = 5.0
    }
}
