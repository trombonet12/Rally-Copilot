package app.trombito.rallycopilot.data.comunidad

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.IntentCompat
import app.trombito.rallycopilot.di.ApplicationScope
import app.trombito.rallycopilot.di.DispatcherIo
import app.trombito.rallycopilot.domain.comunidad.InvitacionesEntrantes
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.motor.comunidad.ComunidadInvalida
import app.trombito.rallycopilot.motor.comunidad.Invitacion
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Lee los bytes de un `content://` recibido (a lo sumo [MAX_ARCHIVO] + 1); null si no se puede abrir. */
fun interface LectorUriEntrante {
    fun leer(uri: Uri): ByteArray?

    /** Los primeros [TAMANO_CABECERA] bytes (para reconocer el tipo sin leer un archivo grande); null si no se abre. */
    fun cabecera(uri: Uri): ByteArray? = leer(uri)?.let { it.copyOf(minOf(it.size, TAMANO_CABECERA)) }

    /**
     * El nombre visible del archivo según su proveedor (`OpenableColumns.DISPLAY_NAME`); null si no lo da. Los
     * `content://` de WhatsApp o de Descargas no llevan la extensión en la ruta, pero sí en este nombre.
     */
    fun nombre(uri: Uri): String? = null

    companion object {
        const val TAMANO_CABECERA = 256
    }
}

/**
 * Lo que llega a la app desde fuera para los grupos (H38): la invitación (`rallycopilot://unirse#rc1.…`, de la página
 * de invitación o de un QR) y los archivos `.rcgrupo` (ACTION_VIEW o ACTION_SEND con `application/json` o
 * [MIME_GRUPO], con la extensión `.rcgrupo` en la ruta o en el nombre que da el proveedor, o de tipo genérico con
 * cabecera de paquete de grupo; nunca un GPX o KML). `MainActivity` llama a [recibir] con cada intent; la interfaz
 * consume [invitacion] (para ofrecer unirse) y [avisos] (texto para un aviso breve: resultado de una importación o
 * un error). La invitación lleva la clave del grupo: nunca se registra.
 */
@Singleton
class ProveedorInvitacionEntrante internal constructor(
    private val repositorio: Lazy<RepositorioComunidad>,
    private val alcance: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val lector: LectorUriEntrante,
) : InvitacionesEntrantes {
    @Inject
    constructor(
        @ApplicationContext contexto: Context,
        repositorio: Lazy<RepositorioComunidad>,
        @ApplicationScope alcance: CoroutineScope,
        @DispatcherIo dispatcher: CoroutineDispatcher,
    ) : this(repositorio, alcance, dispatcher, LectorContentResolver(contexto))

    private val _invitacion = MutableStateFlow<Invitacion?>(null)
    private val _avisos = MutableStateFlow<String?>(null)

    /** La última invitación recibida y aún sin atender. */
    override val invitacion: StateFlow<Invitacion?> = _invitacion.asStateFlow()

    /** Aviso pendiente para el usuario (resultado de importar un `.rcgrupo` o un error de lectura). */
    override val avisos: StateFlow<String?> = _avisos.asStateFlow()

    override fun consumirInvitacion() {
        _invitacion.value = null
    }

    override fun consumirAviso() {
        _avisos.value = null
    }

    /** Atiende [intent] si es de grupos y devuelve true (así no se trata como GPX); false si no es cosa nuestra. */
    fun recibir(intent: Intent): Boolean {
        val datos = intent.data
        return when {
            intent.action == Intent.ACTION_VIEW && datos?.scheme == ESQUEMA && datos.host == HOST_UNIRSE -> {
                recibirInvitacion(datos.toString())
                true
            }

            else -> {
                val archivo = uriDeArchivo(intent)
                if (archivo != null) importarArchivo(archivo)
                archivo != null
            }
        }
    }

    private fun recibirInvitacion(texto: String) {
        try {
            _invitacion.value = Invitacion.decodificar(texto)
        } catch (e: ComunidadInvalida) {
            _avisos.value = e.message ?: "La invitación no es válida."
        }
    }

    private fun uriDeArchivo(intent: Intent): Uri? {
        val uri =
            when (intent.action) {
                Intent.ACTION_VIEW -> intent.data
                Intent.ACTION_SEND -> uriDeEnvio(intent)
                else -> null
            }?.takeIf { it.scheme == "content" } ?: return null
        return uri.takeIf { esPaqueteDeGrupo(intent, it) }
    }

    /** El [uri] es un paquete de grupo por su tipo, su ruta, el nombre que da el proveedor o su contenido. */
    private fun esPaqueteDeGrupo(
        intent: Intent,
        uri: Uri,
    ): Boolean {
        val porTipo = intent.type in MIMES_GRUPO
        val porRuta = uri.lastPathSegment?.endsWith(EXTENSION, ignoreCase = true) == true
        if (porTipo || porRuta) return true
        // El proveedor puede dar el nombre con extensión aunque la ruta no la lleve (WhatsApp, Descargas).
        val nombre = lector.nombre(uri).orEmpty().lowercase()
        return nombre.endsWith(EXTENSION) || porContenido(intent.type, uri, nombre)
    }

    /**
     * Un archivo de tipo genérico (p. ej. `application/octet-stream` al compartir desde otra app) cuyo contenido es un
     * paquete de grupo (JSON con `grupo` y `mensajes`): se atiende aquí antes de que se trate como GPX. Solo se mira
     * la cabecera, nunca el archivo entero. Un GPX o KML (por tipo o por nombre) no se lee siquiera.
     */
    private fun porContenido(
        tipo: String?,
        uri: Uri,
        nombreVisible: String,
    ): Boolean {
        val nombres = listOf(uri.lastPathSegment.orEmpty().lowercase(), nombreVisible)
        val generico = tipo == null || tipo in TIPOS_GENERICOS
        val esMapa = nombres.any { n -> EXTENSIONES_MAPA.any { n.endsWith(it) } }
        return generico && !esMapa && esPaqueteDeGrupo(lector.cabecera(uri))
    }

    /** El archivo de un «Compartir»: `EXTRA_STREAM` o, si la app lo pone solo ahí, el primero del `ClipData`. */
    private fun uriDeEnvio(intent: Intent): Uri? =
        IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            ?: intent.clipData
                ?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)
                ?.uri

    @Suppress("TooGenericExceptionCaught") // lo recibido de fuera nunca debe tumbar la app: se avisa y ya
    private fun importarArchivo(uri: Uri) {
        alcance.launch(dispatcher) {
            _avisos.value =
                try {
                    val bytes = lector.leer(uri)
                    when {
                        bytes == null -> {
                            "No se pudo leer el archivo del grupo."
                        }

                        bytes.size > MAX_ARCHIVO -> {
                            "El archivo del grupo es demasiado grande."
                        }

                        else -> {
                            val r = repositorio.get().importar(bytes.toString(Charsets.UTF_8))
                            "Grupo actualizado: ${r.nuevos} nuevos, ${r.rechazados} rechazados."
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ComunidadInvalida) {
                    e.message ?: "El archivo no es un paquete de grupo."
                } catch (e: RuntimeException) {
                    Log.w(ETIQUETA, "Archivo de grupo sin importar: ${e.javaClass.simpleName}")
                    "No se pudo importar el archivo del grupo."
                }
        }
    }

    companion object {
        /**
         * Tipo MIME propio para compartir un `.rcgrupo` (ver [app.trombito.rallycopilot.domain.comunidad.MIME_GRUPO]).
         */
        const val MIME_GRUPO = app.trombito.rallycopilot.domain.comunidad.MIME_GRUPO
        const val EXTENSION = ".rcgrupo"
        const val MAX_ARCHIVO = 16 * 1024 * 1024
        private const val ESQUEMA = "rallycopilot"
        private const val HOST_UNIRSE = "unirse"
        private const val ETIQUETA = "InvitacionEntrante"
        private val MIMES_GRUPO = setOf("application/json", MIME_GRUPO)
        private const val BOM_CODIGO = 0xFEFF
        private val TIPOS_GENERICOS = setOf("application/octet-stream", "text/plain", "*/*")
        private val EXTENSIONES_MAPA = listOf(".gpx", ".kml", ".kmz")

        /** La cabecera [bytes] de un archivo es la de un paquete de grupo: un objeto JSON con `grupo` y `mensajes`. */
        internal fun esPaqueteDeGrupo(bytes: ByteArray?): Boolean {
            val texto =
                bytes?.toString(Charsets.UTF_8)?.trimStart { it.isWhitespace() || it.code == BOM_CODIGO }
                    ?: return false
            return texto.startsWith("{") && "\"grupo\"" in texto && "\"mensajes\"" in texto
        }
    }
}

/** [LectorUriEntrante] con el `ContentResolver`; corta la lectura en [ProveedorInvitacionEntrante.MAX_ARCHIVO] + 1. */
private class LectorContentResolver(
    private val contexto: Context,
) : LectorUriEntrante {
    override fun leer(uri: Uri): ByteArray? = abrir(uri, "Archivo de grupo", ::leerHastaElTope)

    override fun cabecera(uri: Uri): ByteArray? = abrir(uri, "Cabecera", ::leerCabecera)

    override fun nombre(uri: Uri): String? =
        try {
            contexto.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        } catch (e: SecurityException) {
            Log.w("InvitacionEntrante", "Nombre sin permiso: ${e.javaClass.simpleName}")
            null
        } catch (e: IllegalArgumentException) {
            Log.w("InvitacionEntrante", "Nombre no disponible: ${e.javaClass.simpleName}")
            null
        } catch (e: UnsupportedOperationException) {
            Log.w("InvitacionEntrante", "Nombre no disponible: ${e.javaClass.simpleName}")
            null
        }

    private fun leerHastaElTope(entrada: InputStream): ByteArray {
        val salida = ByteArrayOutputStream()
        val bloque = ByteArray(TAMANO_BLOQUE)
        var n = 0
        while (n >= 0 && salida.size() <= ProveedorInvitacionEntrante.MAX_ARCHIVO) {
            n = entrada.read(bloque)
            if (n >= 0) salida.write(bloque, 0, n)
        }
        return salida.toByteArray()
    }

    private fun leerCabecera(entrada: InputStream): ByteArray {
        val cabecera = ByteArray(LectorUriEntrante.TAMANO_CABECERA)
        var total = 0
        var n = 0
        while (total < cabecera.size && n >= 0) {
            n = entrada.read(cabecera, total, cabecera.size - total)
            if (n > 0) total += n
        }
        return cabecera.copyOf(total)
    }

    /** Abre [uri] y aplica [lectura]; un archivo ilegible o sin permiso es null (se registra solo el tipo de fallo). */
    private fun abrir(
        uri: Uri,
        que: String,
        lectura: (InputStream) -> ByteArray,
    ): ByteArray? =
        try {
            contexto.contentResolver.openInputStream(uri)?.use(lectura)
        } catch (e: IOException) {
            Log.w("InvitacionEntrante", "$que ilegible: ${e.javaClass.simpleName}")
            null
        } catch (e: SecurityException) {
            Log.w("InvitacionEntrante", "$que sin permiso: ${e.javaClass.simpleName}")
            null
        }

    private companion object {
        const val TAMANO_BLOQUE = 8 * 1024
    }
}
