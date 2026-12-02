package app.trombito.rallycopilot.data.comunidad.wifi

import app.trombito.rallycopilot.domain.comunidad.EstadoSincroWifi
import app.trombito.rallycopilot.domain.comunidad.SincroWifi
import app.trombito.rallycopilot.motor.comunidad.ComunidadInvalida
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/** Tiempos de la sincronización por Wi-Fi local (en milisegundos); los tests los acortan. */
data class TiemposWifi(
    val vueltaMs: Long = 2_000,
    val intervaloMs: Long = 60_000,
    val graciaServidorMs: Long = 8_000,
    val reintentoMs: Long = 15_000,
    val conexionMs: Int = 5_000,
    val esperaLecturaMs: Int = 10_000,
    val sesionMs: Long = 60_000,
)

/**
 * [SincroWifi] con el protocolo de [ProtocoloWifi] sobre TCP en un puerto efímero y [DescubrimientoWifi] (en la app,
 * NSD). El nombre del servicio lleva solo un id aleatorio por activación: ni seudónimo ni grupo. Para no sincronizar
 * dos veces a la vez, se conecta el que tiene el id menor; el otro espera [TiemposWifi.graciaServidorMs] y, si el
 * descubrimiento solo funcionó en un sentido, conecta él. Cada [TiemposWifi.intervaloMs] se repite la sincronización
 * con quien siga a la vista, para intercambiar lo que se haya hecho entre medias. Solo con [activar]: nunca arranca
 * sola ni se queda en segundo plano.
 */
@Suppress("TooManyFunctions", "LongParameterList") // orquestador con sus colaboradores inyectables para los tests
class SincroWifiLocal(
    private val fuente: FuenteGruposWifi,
    private val descubrimiento: DescubrimientoWifi,
    private val ambito: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val ahoraMs: () -> Long = System::currentTimeMillis,
    private val tiempos: TiemposWifi = TiemposWifi(),
    private val abrirServidor: () -> ServerSocket = { ServerSocket(0) },
    private val azar: (Int) -> ByteArray = { n -> ByteArray(n).also(SecureRandom()::nextBytes) },
    private val maxSesiones: Int = MAX_SESIONES,
) : SincroWifi {
    private class Visto(
        val par: ParWifi,
        var proximoMs: Long,
    )

    private val _estado = MutableStateFlow<EstadoSincroWifi>(EstadoSincroWifi.Inactivo)
    override val estado: StateFlow<EstadoSincroWifi> = _estado

    private val cerrojo = Any()
    private var trabajo: Job? = null
    private var generacion = 0

    @Volatile
    private var miId = ""
    private val vistos = HashMap<String, Visto>()
    private val enCurso = HashSet<String>()
    private val sincronizados = HashSet<String>()
    private var nuevosTotales = 0
    private var servidor: ServerSocket? = null
    private val sockets: MutableSet<Socket> = Collections.newSetFromMap(ConcurrentHashMap())

    override fun activar() {
        synchronized(cerrojo) {
            if (trabajo?.isActive == true) return
            vistos.clear()
            enCurso.clear()
            sincronizados.clear()
            nuevosTotales = 0
            _estado.value = EstadoSincroWifi.Buscando
            val mia = ++generacion
            trabajo = ambito.launch(dispatcher) { ejecutar(mia) }
        }
    }

    override fun desactivar() {
        val actual =
            synchronized(cerrojo) {
                _estado.value = EstadoSincroWifi.Inactivo
                generacion++
                trabajo.also { trabajo = null }
            }
        actual?.cancel()
        cerrarRecursos()
    }

    private suspend fun ejecutar(mia: Int) {
        try {
            if (fuente.grupos().isEmpty()) {
                fallar("No hay grupos que sincronizar")
                return
            }
            val escuchando = abrirServidor()
            val vigente = synchronized(cerrojo) { (generacion == mia).also { if (it) servidor = escuchando } }
            if (!vigente) {
                escuchando.close()
                return
            }
            val id = azar(LARGO_ID).joinToString("") { "%02x".format(it) }
            miId = id
            coroutineScope {
                val limite = Semaphore(maxSesiones)
                launch(dispatcher) { aceptar(escuchando, limite) }
                descubrimiento.iniciar(id, escuchando.localPort, escucha)
                while (isActive) {
                    revisar(limite)
                    delay(tiempos.vueltaMs)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            fallar("No se pudo abrir la red local: ${e.message.orEmpty()}")
        } catch (e: IllegalStateException) {
            fallar("La red local no está disponible: ${e.message.orEmpty()}")
        } catch (e: SecurityException) {
            fallar("Falta un permiso para usar la red local: ${e.message.orEmpty()}")
        } finally {
            // Si se desactivó (o se reactivó) entre medias, los recursos ya no son de esta sesión.
            if (synchronized(cerrojo) { generacion == mia }) cerrarRecursos()
        }
    }

    private val escucha =
        object : DescubrimientoWifi.Escucha {
            override fun encontrado(par: ParWifi) {
                if (par.id == miId) return
                synchronized(cerrojo) {
                    val ya = vistos[par.id]
                    val proximo = ahoraMs() + if (soyCliente(par.id)) 0 else tiempos.graciaServidorMs
                    vistos[par.id] = Visto(par, ya?.proximoMs ?: proximo)
                }
            }

            override fun perdido(id: String) {
                synchronized(cerrojo) { vistos.remove(id) }
            }

            override fun fallo(mensaje: String) = fallar(mensaje)
        }

    private fun soyCliente(idPar: String): Boolean = miId < idPar

    private suspend fun CoroutineScope.aceptar(
        escuchando: ServerSocket,
        limite: Semaphore,
    ) {
        while (currentCoroutineContext().isActive && !escuchando.isClosed) {
            val socket = aceptarONulo(escuchando)
            if (socket != null) atenderConLimite(socket, limite)
        }
    }

    /** Un socket nuevo, o null si falló `accept` (cerrado al parar, o un error pasajero: se espera un poco). */
    private suspend fun aceptarONulo(escuchando: ServerSocket): Socket? =
        try {
            escuchando.accept()
        } catch (_: IOException) {
            if (!escuchando.isClosed) delay(PAUSA_ERROR_MS)
            null
        }

    /** Atiende [socket] en su corrutina si queda sitio en el [limite] de conexiones; si no, lo cierra. */
    private fun CoroutineScope.atenderConLimite(
        socket: Socket,
        limite: Semaphore,
    ) {
        if (limite.tryAcquire()) {
            launch(dispatcher) {
                try {
                    atender(socket)
                } finally {
                    limite.release()
                }
            }
        } else {
            socket.cerrarSilencioso()
        }
    }

    private suspend fun atender(socket: Socket) {
        val resultado =
            conSesion(socket) {
                ProtocoloWifi(fuente, miId, azar).comoServidor(socket.getInputStream(), socket.getOutputStream())
            }
        if (resultado != null) {
            val clave = resultado.idPar ?: socket.inetAddress?.hostAddress.orEmpty()
            resultado.idPar?.let { reprogramar(it, soyCliente(it)) }
            registrarExito(clave, resultado)
        }
    }

    private fun CoroutineScope.revisar(limite: Semaphore) {
        val ahora = ahoraMs()
        val debidos =
            synchronized(cerrojo) {
                vistos.values
                    .filter { it.proximoMs <= ahora && it.par.id !in enCurso }
                    .map { it.par }
                    .also { pares -> pares.forEach { enCurso += it.id } }
            }
        for (par in debidos) {
            launch(dispatcher) {
                try {
                    if (limite.tryAcquire()) {
                        try {
                            conectar(par)
                        } finally {
                            limite.release()
                        }
                    }
                } finally {
                    synchronized(cerrojo) { enCurso -= par.id }
                }
            }
        }
    }

    private suspend fun conectar(par: ParWifi) {
        val socket =
            try {
                withContext(dispatcher) {
                    Socket().also { nuevo ->
                        sockets += nuevo
                        nuevo.connect(InetSocketAddress(par.host, par.puerto), tiempos.conexionMs)
                    }
                }
            } catch (e: IOException) {
                reprogramarTrasFallo(par.id)
                registrarFallo(e)
                return
            }
        val resultado =
            conSesion(socket) {
                ProtocoloWifi(fuente, miId, azar).comoCliente(socket.getInputStream(), socket.getOutputStream())
            }
        if (resultado == null) {
            reprogramarTrasFallo(par.id)
        } else {
            reprogramar(par.id, soyCliente(par.id))
            registrarExito(par.id, resultado)
        }
    }

    /**
     * Ejecuta [bloque] sobre [socket] con el tiempo de lectura y un límite global de la sesión (un vigía cierra el
     * socket si se alarga). Devuelve null si falla (el fallo ya queda registrado); nunca propaga errores de un
     * compañero: uno que corta, miente o se cuelga no debe tumbar la app.
     */
    @Suppress("TooGenericExceptionCaught") // lo que haga mal un compañero (o la importación) no debe cerrar la app
    private suspend fun conSesion(
        socket: Socket,
        bloque: suspend () -> ResultadoSesionWifi,
    ): ResultadoSesionWifi? {
        sockets += socket
        return coroutineScope {
            val vigia =
                launch {
                    delay(tiempos.sesionMs)
                    socket.cerrarSilencioso()
                }
            try {
                socket.soTimeout = tiempos.esperaLecturaMs
                bloque()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                registrarFallo(e)
                null
            } finally {
                vigia.cancel()
                socket.cerrarSilencioso()
                sockets -= socket
            }
        }
    }

    private fun reprogramar(
        idPar: String,
        cliente: Boolean,
    ) {
        synchronized(cerrojo) {
            vistos[idPar]?.proximoMs =
                ahoraMs() + tiempos.intervaloMs + if (cliente) 0 else tiempos.graciaServidorMs
        }
    }

    private fun reprogramarTrasFallo(idPar: String) {
        synchronized(cerrojo) { vistos[idPar]?.proximoMs = ahoraMs() + tiempos.reintentoMs }
    }

    private fun registrarExito(
        clave: String,
        resultado: ResultadoSesionWifi,
    ) {
        if (resultado.grupos == 0) return // un móvil de otros grupos: ni se cuenta ni se avisa
        synchronized(cerrojo) {
            if (trabajo == null) return // ya desactivada
            sincronizados += clave
            nuevosTotales += resultado.nuevos
            _estado.value = EstadoSincroWifi.Sincronizado(sincronizados.size, nuevosTotales)
        }
    }

    private fun registrarFallo(causa: Exception) {
        val mensaje =
            when (causa) {
                is SocketTimeoutException -> "Un compañero tardó demasiado en responder"
                is ErrorProtocoloWifi, is ComunidadInvalida -> "Un compañero envió datos que no son válidos"
                else -> "Falló la conexión con un compañero"
            }
        synchronized(cerrojo) {
            // Un fallo suelto no tapa una sincronización que ya se logró.
            if (trabajo != null && sincronizados.isEmpty()) _estado.value = EstadoSincroWifi.Error(mensaje)
        }
    }

    private fun fallar(mensaje: String) {
        synchronized(cerrojo) { if (trabajo != null) _estado.value = EstadoSincroWifi.Error(mensaje) }
    }

    /** Idempotente: cierra el servidor, las conexiones abiertas y el descubrimiento. */
    private fun cerrarRecursos() {
        val cerrar = synchronized(cerrojo) { servidor.also { servidor = null } }
        try {
            cerrar?.close()
        } catch (_: IOException) {
            // ya cerrado
        }
        sockets.toList().forEach { it.cerrarSilencioso() }
        sockets.clear()
        descubrimiento.detener()
    }

    private fun Socket.cerrarSilencioso() {
        try {
            close()
        } catch (_: IOException) {
            // ya cerrado
        }
    }

    private companion object {
        const val MAX_SESIONES = 4
        const val LARGO_ID = 8
        const val PAUSA_ERROR_MS = 200L
    }
}
