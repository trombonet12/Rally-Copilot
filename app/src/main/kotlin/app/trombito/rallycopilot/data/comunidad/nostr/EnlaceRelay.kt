package app.trombito.rallycopilot.data.comunidad.nostr

import java.io.IOException

/**
 * Una conexión WebSocket abierta con un relay Nostr: texto en un sentido y en el otro. Es lo único que la
 * sincronización necesita del transporte, así que las pruebas lo sustituyen por un relay falso en memoria.
 */
interface EnlaceRelay {
    /** Envía un mensaje de texto. @throws IOException si la conexión está rota. */
    suspend fun enviar(texto: String)

    /** Espera el siguiente mensaje de texto; null si el relay cerró la conexión. @throws IOException si se rompe. */
    suspend fun recibir(): String?

    /** Cierra la conexión (cierre limpio). Se puede llamar varias veces. */
    fun cerrar()
}

/** Abre conexiones `wss://` con los relays. */
fun interface AbridorRelay {
    /** @throws IOException si no se puede conectar. */
    suspend fun abrir(url: String): EnlaceRelay
}
