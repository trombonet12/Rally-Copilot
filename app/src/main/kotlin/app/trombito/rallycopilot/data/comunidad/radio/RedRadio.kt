package app.trombito.rallycopilot.data.comunidad.radio

import app.trombito.rallycopilot.data.comunidad.nostr.AbridorRelay
import app.trombito.rallycopilot.data.comunidad.nostr.EnlaceRelay
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.motor.comunidad.nostr.EventoNostr
import app.trombito.rallycopilot.motor.comunidad.nostr.FiltroNostr
import app.trombito.rallycopilot.motor.comunidad.nostr.MensajeCliente
import app.trombito.rallycopilot.motor.comunidad.nostr.MensajeRelay
import app.trombito.rallycopilot.motor.comunidad.nostr.NostrInvalido
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Una conexión larga con un relay Nostr para la radio: abre, se suscribe a [filtro] y entrega cada evento recibido a
 * [alEvento]; por la misma conexión se publica ([publicar]) y se espera el `OK` del relay. Si se cae, reconecta con
 * backoff exponencial (1 s, 2 s… hasta 20 s) mientras no se cancele [correr]. Nunca registra contenidos ni claves.
 */
@Suppress("LongParameterList") // la conexión, el filtro y los relojes llegan inyectados para las pruebas
class ConexionRadio(
    private val url: String,
    private val abridor: AbridorRelay,
    private val filtro: FiltroNostr,
    private val alEvento: (EventoNostr) -> Unit,
    private val esperar: suspend (Long) -> Unit = { delay(it) },
    private val plazoOkMs: Long = PLAZO_OK_MS,
    private val registro: RegistroDiagnostico = RegistroDiagnostico.Nulo,
) {
    private val _conectada = MutableStateFlow(false)

    /** `true` con la conexión abierta y la suscripción enviada. */
    val conectada: StateFlow<Boolean> = _conectada.asStateFlow()

    @Volatile private var enlace: EnlaceRelay? = null
    private val respuestas = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    /** Mantiene la conexión hasta que se cancele; reconecta sola. */
    suspend fun correr() {
        var intento = 0
        while (true) {
            val abierta = sesion()
            intento = if (abierta) 0 else intento + 1
            esperar(retardo(intento))
        }
    }

    /** `true` si la sesión llegó a abrirse (y por tanto el backoff vuelve a empezar). */
    private suspend fun sesion(): Boolean {
        val nuevo =
            try {
                abridor.abrir(url)
            } catch (e: IOException) {
                traza("no conecta: ${e.javaClass.simpleName}")
                return false
            }
        try {
            nuevo.enviar(MensajeCliente.Suscribir(SUSCRIPCION, listOf(filtro)).json())
            enlace = nuevo
            _conectada.value = true
            leer(nuevo)
        } catch (e: IOException) {
            traza("conexión rota: ${e.javaClass.simpleName}")
        } finally {
            _conectada.value = false
            enlace = null
            respuestas.values.forEach { it.complete(false) }
            nuevo.cerrar()
        }
        return true
    }

    /** Lee hasta que el relay cierra la conexión o la suscripción. */
    private suspend fun leer(enlace: EnlaceRelay) {
        var basura = 0
        while (true) {
            val texto = enlace.recibir() ?: return
            val mensaje =
                try {
                    MensajeRelay.leer(texto)
                } catch (_: NostrInvalido) {
                    if (++basura > MAX_BASURA) throw IOException("El relay envía mensajes ilegibles")
                    continue
                }
            when (mensaje) {
                is MensajeRelay.Evento -> if (mensaje.suscripcion == SUSCRIPCION) alEvento(mensaje.evento)
                is MensajeRelay.Respuesta -> respuestas.remove(mensaje.id)?.complete(mensaje.aceptado)
                is MensajeRelay.Cerrada -> if (mensaje.suscripcion == SUSCRIPCION) return
                else -> Unit
            }
        }
    }

    /** Publica [evento] por la conexión abierta; `true` si el relay lo aceptó a tiempo. */
    suspend fun publicar(evento: EventoNostr): Boolean {
        val actual = enlace ?: return false
        val respuesta = CompletableDeferred<Boolean>()
        respuestas[evento.id] = respuesta
        return try {
            actual.enviar(MensajeCliente.Publicar(evento).json())
            withTimeoutOrNull(plazoOkMs) { respuesta.await() } ?: false
        } catch (e: IOException) {
            traza("no se pudo publicar: ${e.javaClass.simpleName}")
            false
        } finally {
            respuestas.remove(evento.id)
        }
    }

    private fun traza(texto: String) {
        registro.info(ETIQUETA, "radio ${hostDe(url)} $texto")
    }

    private fun retardo(intento: Int): Long =
        (RETARDO_INICIAL_MS shl (intento - 1).coerceIn(0, MAX_DOBLADOS)).coerceAtMost(RETARDO_MAX_MS)

    private companion object {
        const val SUSCRIPCION = "rcradio"
        const val PLAZO_OK_MS = 5_000L
        const val RETARDO_INICIAL_MS = 1_000L
        const val RETARDO_MAX_MS = 20_000L
        const val MAX_DOBLADOS = 5
        const val MAX_BASURA = 50
        const val ETIQUETA = "RadioGrupo"

        /** Solo el host: nunca la URL entera (un relay propio podría llevar la clave en la ruta). */
        fun hostDe(url: String): String = url.removePrefix("wss://").substringBefore('/').substringBefore(':')
    }
}

/**
 * Las conexiones de la radio de una salida con los [urls] de relays dados (los 2 primeros de `RelaysNostr`): recibe de
 * todos (el mismo evento llega duplicado; quien consume deduplica por id) y publica en todos a la vez.
 */
class RedRadio(
    urls: List<String>,
    abridor: AbridorRelay,
    filtro: FiltroNostr,
    registro: RegistroDiagnostico,
    alEvento: (EventoNostr) -> Unit,
) {
    private val conexiones = urls.map { ConexionRadio(it, abridor, filtro, alEvento, registro = registro) }

    /** `true` si al menos un relay está conectado. */
    val conectada: Flow<Boolean> =
        if (conexiones.isEmpty()) {
            flowOf(false)
        } else {
            combine(conexiones.map { it.conectada }) { estados -> estados.any { it } }
        }

    /** Conecta con todos y no vuelve hasta que se cancele. */
    suspend fun correr() =
        coroutineScope {
            conexiones.forEach { launch { it.correr() } }
        }

    /**
     * Publica [evento] en todos los relays conectados (espera hasta [ESPERA_CONEXION_MS] a que haya alguno);
     * `true` si algún relay lo aceptó.
     */
    suspend fun publicar(evento: EventoNostr): Boolean {
        withTimeoutOrNull(ESPERA_CONEXION_MS) { conectada.first { it } }
        return coroutineScope { conexiones.map { async { it.publicar(evento) } }.awaitAll().any { it } }
    }

    companion object {
        const val ESPERA_CONEXION_MS = 3_000L
    }
}
