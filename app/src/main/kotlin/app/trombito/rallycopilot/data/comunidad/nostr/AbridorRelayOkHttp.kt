package app.trombito.rallycopilot.data.comunidad.nostr

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * [AbridorRelay] sobre el WebSocket de OkHttp. Comparte un solo [OkHttpClient] (hilos y conexiones) entre todos los
 * relays y todas las sesiones. Cada [abrir] espera al `101` del servidor; los mensajes entrantes van a un canal sin
 * límite que lee [EnlaceRelay.recibir]. Nunca se registran URLs con credenciales ni contenidos.
 */
class AbridorRelayOkHttp(
    private val cliente: OkHttpClient = clientePorDefecto(),
) : AbridorRelay {
    override suspend fun abrir(url: String): EnlaceRelay {
        val abierto = CompletableDeferred<Unit>()
        val entrantes = Channel<String>(Channel.UNLIMITED)
        val peticion =
            try {
                Request.Builder().url(url).build()
            } catch (e: IllegalArgumentException) {
                throw IOException("URL de relay no válida", e)
            }
        val socket = cliente.newWebSocket(peticion, Escucha(abierto, entrantes))
        try {
            abierto.await()
        } catch (e: CancellationException) {
            socket.cancel()
            throw e
        } catch (e: IOException) {
            socket.cancel()
            throw e
        }
        return EnlaceOkHttp(socket, entrantes)
    }

    private class Escucha(
        private val abierto: CompletableDeferred<Unit>,
        private val entrantes: Channel<String>,
    ) : WebSocketListener() {
        override fun onOpen(
            webSocket: WebSocket,
            response: Response,
        ) {
            abierto.complete(Unit)
        }

        override fun onMessage(
            webSocket: WebSocket,
            text: String,
        ) {
            entrantes.trySend(text)
        }

        override fun onClosing(
            webSocket: WebSocket,
            code: Int,
            reason: String,
        ) {
            webSocket.close(CIERRE_NORMAL, null)
            entrantes.close()
        }

        override fun onClosed(
            webSocket: WebSocket,
            code: Int,
            reason: String,
        ) {
            entrantes.close()
        }

        override fun onFailure(
            webSocket: WebSocket,
            t: Throwable,
            response: Response?,
        ) {
            val fallo = IOException("WebSocket: ${t.javaClass.simpleName}", t)
            abierto.completeExceptionally(fallo)
            entrantes.close(fallo)
        }
    }

    private class EnlaceOkHttp(
        private val socket: WebSocket,
        private val entrantes: Channel<String>,
    ) : EnlaceRelay {
        override suspend fun enviar(texto: String) {
            if (!socket.send(texto)) throw IOException("No se pudo enviar: conexión cerrada o cola llena")
        }

        override suspend fun recibir(): String? {
            val resultado = entrantes.receiveCatching()
            val causa = resultado.exceptionOrNull()
            if (causa != null) throw if (causa is IOException) causa else IOException(causa)
            return resultado.getOrNull()
        }

        override fun cerrar() {
            socket.close(CIERRE_NORMAL, null)
            entrantes.close()
        }
    }

    companion object {
        private const val CIERRE_NORMAL = 1000
        private const val CONEXION_S = 10L
        private const val PING_S = 20L

        /**
         * Cliente para relays: conexión en 10 s, `ping` cada 20 s (detecta cortes y mantiene el NAT del móvil) y sin
         * límite de lectura (un WebSocket está horas callado entre mensajes; el ping cubre los cortes).
         */
        fun clientePorDefecto(): OkHttpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(CONEXION_S, TimeUnit.SECONDS)
                .writeTimeout(CONEXION_S, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .pingInterval(PING_S, TimeUnit.SECONDS)
                .build()
    }
}
