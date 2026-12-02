package app.trombito.rallycopilot.data.comunidad.nostr

import app.trombito.rallycopilot.domain.comunidad.ResultadoSync
import app.trombito.rallycopilot.domain.diagnostico.NivelRegistro
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.motor.comunidad.PaqueteGrupo
import app.trombito.rallycopilot.motor.comunidad.nostr.EventoNostr
import app.trombito.rallycopilot.motor.comunidad.nostr.FiltroNostr
import app.trombito.rallycopilot.motor.comunidad.nostr.MensajeCliente
import app.trombito.rallycopilot.motor.comunidad.nostr.MensajeRelay
import app.trombito.rallycopilot.motor.comunidad.nostr.NostrDeGrupo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runTest
import java.io.IOException

const val GRUPO_1 = "00112233445566aa"
const val AHORA_INICIAL = 1_700_000_000L

/** Mensaje de grupo de prueba: solo tiene que ser base64url (la capa Nostr no lo abre). */
fun texto(nombre: String): String = "T$nombre"

/** Grupo con la clave `semilla, semilla+1, …` (32 bytes). */
fun grupo(
    id: String = GRUPO_1,
    semilla: Int = 1,
) = GrupoNostr(id, NostrDeGrupo(ByteArray(32) { (it + semilla).toByte() }))

/**
 * Un relay en memoria con las reglas de NIP-01 que importan: valida id y firma, reemplaza los eventos direccionables
 * (NIP-33) por `(pubkey, kind, d)`, respeta `expiration` (NIP-40) y contesta a `REQ` con lo almacenado y un `EOSE`.
 * Se le puede decir que rechace, calle o esté caído.
 */
class RelayFalso(
    private val ahoraS: () -> Long = { AHORA_INICIAL },
) : AbridorRelay {
    private val almacen = mutableMapOf<String, EventoNostr>()
    var caido = false
    var rechazaTodo = false
    var silencioso = false
    var cierraAlRecibirEvento = false
    val filtrosRecibidos = mutableListOf<List<FiltroNostr>>()
    var eventosRecibidos = 0
        private set
    var conexiones = 0
        private set
    var cerradas = 0
        private set

    @Synchronized
    fun guardados(): List<EventoNostr> = almacen.values.toList()

    /** Mete un evento tal cual, sin validar (para simular a un relay que entrega basura). */
    @Synchronized
    fun inyectar(evento: EventoNostr) {
        almacen["inyectado-${evento.id}"] = evento
    }

    override suspend fun abrir(url: String): EnlaceRelay {
        if (caido) throw IOException("Relay caído")
        synchronized(this) { conexiones++ }
        return Conexion()
    }

    @Synchronized
    private fun procesar(
        mensaje: MensajeCliente,
        responder: (MensajeRelay) -> Unit,
    ) {
        when (mensaje) {
            is MensajeCliente.Publicar -> {
                publicar(mensaje.evento, responder)
            }

            is MensajeCliente.Suscribir -> {
                filtrosRecibidos += mensaje.filtros
                val limite = mensaje.filtros.mapNotNull { it.limit }.minOrNull() ?: Int.MAX_VALUE
                almacen.values
                    .filter { e -> mensaje.filtros.any { it.coincide(e) } }
                    .sortedByDescending { it.createdAt }
                    .take(limite)
                    .forEach { responder(MensajeRelay.Evento(mensaje.suscripcion, it)) }
                responder(MensajeRelay.FinAlmacenados(mensaje.suscripcion))
            }

            is MensajeCliente.Cerrar -> {
                Unit
            }
        }
    }

    private fun publicar(
        evento: EventoNostr,
        responder: (MensajeRelay) -> Unit,
    ) {
        eventosRecibidos++
        if (silencioso) return
        val caduca = evento.etiqueta("expiration")?.toLongOrNull()
        when {
            rechazaTodo -> {
                responder(MensajeRelay.Respuesta(evento.id, false, "blocked: no admitimos escrituras"))
            }

            !evento.valido() -> {
                responder(MensajeRelay.Respuesta(evento.id, false, "invalid: firma o id"))
            }

            caduca != null && caduca <= ahoraS() -> {
                responder(MensajeRelay.Respuesta(evento.id, false, "invalid: caducado"))
            }

            else -> {
                responder(guardar(evento))
            }
        }
    }

    private fun guardar(evento: EventoNostr): MensajeRelay.Respuesta {
        val direccionable = evento.kind in RANGO_DIRECCIONABLE
        val clave = if (direccionable) "${evento.pubkey}|${evento.kind}|${evento.etiqueta("d")}" else evento.id
        val previo = almacen[clave]
        return when {
            previo?.id == evento.id -> {
                MensajeRelay.Respuesta(evento.id, true, "duplicate: ya lo tengo")
            }

            previo != null && previo.createdAt >= evento.createdAt -> {
                MensajeRelay.Respuesta(evento.id, false, "replaced: tengo uno más nuevo")
            }

            else -> {
                almacen[clave] = evento
                MensajeRelay.Respuesta(evento.id, true, "")
            }
        }
    }

    private inner class Conexion : EnlaceRelay {
        private val salida = Channel<String>(Channel.UNLIMITED)

        override suspend fun enviar(texto: String) {
            if (salida.isClosedForSend) throw IOException("Conexión cerrada")
            val mensaje = MensajeCliente.leer(texto)
            if (cierraAlRecibirEvento && mensaje is MensajeCliente.Publicar) {
                synchronized(this@RelayFalso) { eventosRecibidos++ }
                salida.close()
                return
            }
            procesar(mensaje) { salida.trySend(it.json()) }
        }

        override suspend fun recibir(): String? = salida.receiveCatching().getOrNull()

        override fun cerrar() {
            synchronized(this@RelayFalso) { cerradas++ }
            salida.close()
        }
    }

    private companion object {
        val RANGO_DIRECCIONABLE = 30_000..39_999
    }
}

/** Reparte las conexiones entre varios relays falsos según la URL. */
class RedRelays(
    private val relays: Map<String, RelayFalso>,
) : AbridorRelay {
    override suspend fun abrir(url: String): EnlaceRelay = relays.getValue(url).abrir(url)
}

/** Fuente de grupos en memoria de un móvil: sus mensajes por grupo; [importar] los une sin duplicar. */
class FuenteGruposNostrFalsa(
    private val grupos: List<GrupoNostr>,
    inicial: Map<String, Set<String>> = emptyMap(),
) : FuenteGruposNostr {
    private val mensajes: MutableMap<String, MutableSet<String>> =
        inicial.mapValues { it.value.toMutableSet() }.toMutableMap()
    var falloAlExportar: RuntimeException? = null

    override suspend fun grupos(): List<GrupoNostr> = grupos

    override suspend fun exportar(grupoId: String): String {
        falloAlExportar?.let { throw it }
        return synchronized(this) { PaqueteGrupo(grupoId, mensajes[grupoId].orEmpty()).json() }
    }

    override suspend fun importar(paquete: String): ResultadoSync =
        synchronized(this) {
            val leido = PaqueteGrupo.leer(paquete)
            val conjunto = mensajes.getOrPut(leido.grupo) { mutableSetOf() }
            ResultadoSync(nuevos = leido.mensajes.count { conjunto.add(it) }, rechazados = 0)
        }

    fun mensajesDe(grupo: String): Set<String> = synchronized(this) { mensajes[grupo].orEmpty().toSet() }
}

class AlmacenNostrEnMemoria : AlmacenNostr {
    private val publicados = mutableMapOf<String, MutableMap<String, Long>>()
    private val vistos = mutableMapOf<String, Long>()

    @Synchronized
    override fun publicados(
        relay: String,
        grupo: String,
    ): Map<String, Long> = publicados["$relay|$grupo"].orEmpty().toMap()

    @Synchronized
    override fun marcarPublicados(
        relay: String,
        grupo: String,
        etiquetas: Map<String, Long>,
    ) {
        publicados.getOrPut("$relay|$grupo") { mutableMapOf() }.putAll(etiquetas)
    }

    @Synchronized
    override fun visto(
        relay: String,
        grupo: String,
    ): Long? = vistos["$relay|$grupo"]

    @Synchronized
    override fun guardarVisto(
        relay: String,
        grupo: String,
        instanteS: Long,
    ) {
        vistos["$relay|$grupo"] = instanteS
    }
}

class RegistroEnMemoria : RegistroDiagnostico {
    val lineas = mutableListOf<String>()

    @Synchronized
    override fun registrar(
        nivel: NivelRegistro,
        etiqueta: String,
        mensaje: String,
    ) {
        lineas += mensaje
    }

    override fun registrarSincrono(
        nivel: NivelRegistro,
        etiqueta: String,
        mensaje: String,
    ) = registrar(nivel, etiqueta, mensaje)
}

/**
 * Un móvil de prueba: su fuente de grupos, su almacén y su [SincroNostr] sobre los relays dados. Corre en tiempo
 * virtual: los plazos del cliente (`withTimeoutOrNull`) no dependen de la velocidad del equipo.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MovilNostr(
    grupos: List<GrupoNostr>,
    mensajes: Map<String, Set<String>>,
    relays: Map<String, RelayFalso>,
    private val reloj: Reloj,
    intentos: Int = 1,
) {
    class Reloj(
        var segundos: Long = AHORA_INICIAL,
    )

    val fuente = FuenteGruposNostrFalsa(grupos, mensajes)
    val almacen = AlmacenNostrEnMemoria()
    val registro = RegistroEnMemoria()
    var programaciones = 0
        private set
    private val planificador = TestCoroutineScheduler()
    private val cliente = ClienteRelay(RedRelays(relays), plazoMs = 2_000, intentos = intentos, esperar = {})
    private val sincro =
        SincroNostr(
            fuente = fuente,
            relays = { relays.keys.toList() },
            cliente = cliente,
            almacen = almacen,
            programador = { programaciones++ },
            registro = registro,
            dispatcher = StandardTestDispatcher(planificador),
            ahoraS = { reloj.segundos },
        )

    fun sincronizar(): ResultadoNostr {
        lateinit var resultado: ResultadoNostr
        runTest(StandardTestDispatcher(planificador)) { resultado = sincro.sincronizar() }
        return resultado
    }
}
