package app.trombito.rallycopilot.data.comunidad.nostr

import android.content.Context
import android.util.Log
import app.trombito.rallycopilot.di.DispatcherIo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.io.IOException
import java.net.URI
import javax.inject.Inject

/** Los relays que se usan: los de `relays.json` (datos) si existe y vale; si no, [RelaysNostr.POR_DEFECTO]. */
fun interface FuenteRelays {
    suspend fun urls(): List<String>
}

/**
 * Lista de relays Nostr. La prueba real del 2026-12-02 (`docs/investigacion/relays.md`) dejó a `relay.primal.net`,
 * `relay.nostr.net` y `nos.lol` aceptando y entregando; `relay.damus.io`, `relay.nos.social` y `nostr.wine` rechazan.
 * El archivo `relays.json` de los datos (id `relays` del manifest) permite cambiarla sin sacar versión.
 */
object RelaysNostr {
    val POR_DEFECTO = listOf("wss://relay.primal.net", "wss://relay.nostr.net", "wss://nos.lol")

    /** Máximo de relays a la vez: cada uno es una conexión y publicar en todos. */
    const val MAX = 3

    /**
     * Lee `{"v":1,"relays":["wss://…",…]}` o una lista simple de URL. Solo `wss://` con host, sin credenciales; sin
     * repetidos y como mucho [MAX]. Devuelve null si el JSON no vale o no queda ninguna URL válida.
     */
    fun leer(json: String): List<String>? {
        val raiz =
            try {
                Json.parseToJsonElement(json)
            } catch (_: IllegalArgumentException) {
                return null
            }
        val lista: JsonElement? = if (raiz is JsonObject) raiz["relays"] else raiz
        val urls =
            (lista as? JsonArray)
                .orEmpty()
                .mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
                .mapNotNull(::normalizar)
                .distinct()
                .take(MAX)
        return urls.ifEmpty { null }
    }

    /** La URL en minúsculas de host y sin barra final, o null si no es un `wss://` aceptable. */
    internal fun normalizar(texto: String): String? {
        val uri =
            try {
                URI(texto.trim())
            } catch (_: java.net.URISyntaxException) {
                null
            }
        val host = uri?.host?.lowercase()
        val valida =
            uri != null &&
                uri.scheme.equals("wss", ignoreCase = true) &&
                !host.isNullOrEmpty() &&
                uri.userInfo == null &&
                uri.query == null &&
                uri.fragment == null
        return if (uri == null || !valida) {
            null
        } else {
            val puerto = if (uri.port == -1) "" else ":${uri.port}"
            "wss://$host$puerto${uri.rawPath.orEmpty().trimEnd('/')}"
        }
    }
}

/** [FuenteRelays] sobre `filesDir/mapa/relays.json`; si falta o es ilegible, devuelve la lista por defecto. */
class FuenteRelaysArchivo internal constructor(
    private val archivo: File,
    private val dispatcher: CoroutineDispatcher,
) : FuenteRelays {
    @Inject
    constructor(
        @ApplicationContext contexto: Context,
        @DispatcherIo dispatcher: CoroutineDispatcher,
    ) : this(File(contexto.filesDir, RUTA_RELATIVA), dispatcher)

    override suspend fun urls(): List<String> = withContext(dispatcher) { leerArchivo() ?: RelaysNostr.POR_DEFECTO }

    private fun leerArchivo(): List<String>? =
        try {
            if (archivo.isFile && archivo.length() <= MAX_BYTES) RelaysNostr.leer(archivo.readText()) else null
        } catch (e: IOException) {
            Log.w(ETIQUETA, "relays.json ilegible: ${e.javaClass.simpleName}")
            null
        }

    companion object {
        const val RUTA_RELATIVA = "mapa/relays.json"
        private const val MAX_BYTES = 16 * 1024L
        private const val ETIQUETA = "RelaysNostr"
    }
}
