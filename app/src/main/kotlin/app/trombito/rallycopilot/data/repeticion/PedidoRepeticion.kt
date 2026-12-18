package app.trombito.rallycopilot.data.repeticion

import androidx.work.Data
import androidx.work.workDataOf
import app.trombito.rallycopilot.motor.repeticion.DuracionVideo
import app.trombito.rallycopilot.motor.repeticion.FormatoVideo
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import app.trombito.rallycopilot.motor.repeticion.ZonaPrivada
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/**
 * Lo que necesita el trabajo en segundo plano para generar el vídeo: el recorrido, las [opciones] (con las zonas
 * privadas) y si se permiten datos móviles. Se serializa a JSON para sobrevivir a la muerte del proceso: dentro de los
 * datos de entrada del trabajo si cabe ([LIMITE_JSON_BYTES]) y, si no (muchas zonas privadas), en un archivo del
 * directorio que se pasa a [aDatos], que el trabajo borra al acabar.
 */
data class PedidoRepeticion(
    val idRecorrido: Long,
    val opciones: OpcionesRepeticion,
    val permitirDatosMoviles: Boolean,
) {
    /** JSON del pedido (versionado para poder cambiar el formato sin romper pedidos ya encolados). */
    fun aJson(): String = FORMATO.encodeToString(PedidoDto.serializer(), PedidoDto.desde(this))

    /** Datos de entrada del trabajo; si el JSON no cabe, lo deja en un archivo dentro de [directorio]. */
    fun aDatos(directorio: File): Data {
        val json = aJson()
        if (json.toByteArray(Charsets.UTF_8).size <= LIMITE_JSON_BYTES) return workDataOf(CLAVE_JSON to json)
        directorio.mkdirs()
        val archivo = File(directorio, "repeticion-$idRecorrido.json")
        archivo.writeText(json, Charsets.UTF_8)
        return workDataOf(CLAVE_ARCHIVO to archivo.absolutePath)
    }

    companion object {
        const val CLAVE_JSON = "pedido-json"
        const val CLAVE_ARCHIVO = "pedido-archivo"

        /** Por encima de esto el JSON va a un archivo (los datos de un trabajo admiten 10 KB en total). */
        const val LIMITE_JSON_BYTES = 8 * 1024

        private val FORMATO =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            }

        /** El pedido de un [json], o null si está dañado o ya no cumple las reglas de [OpcionesRepeticion]. */
        fun deJson(json: String): PedidoRepeticion? =
            try {
                FORMATO.decodeFromString(PedidoDto.serializer(), json).aPedido()
            } catch (_: IllegalArgumentException) {
                // SerializationException es una IllegalArgumentException, igual que las `require` de las opciones.
                null
            }

        /** El pedido de los datos de entrada del trabajo (JSON dentro o archivo aparte), o null si no se puede leer. */
        fun deDatos(datos: Data): PedidoRepeticion? {
            val json =
                datos.getString(CLAVE_JSON)
                    ?: datos.getString(CLAVE_ARCHIVO)?.let(::leerArchivo)
            return json?.let(::deJson)
        }

        /** Borra el archivo del pedido, si los [datos] apuntaban a uno. */
        fun borrarArchivo(datos: Data) {
            datos.getString(CLAVE_ARCHIVO)?.let { File(it).delete() }
        }

        /** Borra los pedidos huérfanos (de trabajos cancelados antes de arrancar) con más de [antiguedadMs]. */
        fun limpiarAntiguos(
            directorio: File,
            ahoraMs: Long,
            antiguedadMs: Long,
        ) {
            directorio
                .listFiles()
                .orEmpty()
                .filter { it.isFile && ahoraMs - it.lastModified() > antiguedadMs }
                .forEach { it.delete() }
        }

        private fun leerArchivo(ruta: String): String? =
            try {
                File(ruta).readText(Charsets.UTF_8)
            } catch (_: IOException) {
                null
            }
    }
}

private const val VERSION_PEDIDO = 1

private fun PedidoDto.aPedido(): PedidoRepeticion? =
    if (version > VERSION_PEDIDO) {
        null
    } else {
        PedidoRepeticion(idRecorrido, opciones.aOpciones(), permitirDatosMoviles)
    }

@Serializable
private data class PedidoDto(
    val version: Int = 1,
    val idRecorrido: Long,
    val permitirDatosMoviles: Boolean = false,
    val opciones: OpcionesDto,
) {
    companion object {
        fun desde(pedido: PedidoRepeticion) =
            PedidoDto(
                idRecorrido = pedido.idRecorrido,
                permitirDatosMoviles = pedido.permitirDatosMoviles,
                opciones = OpcionesDto.desde(pedido.opciones),
            )
    }
}

@Serializable
private data class OpcionesDto(
    val formato: FormatoVideo = FormatoVideo.VERTICAL_9_16,
    val duracion: DuracionVideo = DuracionVideo.AUTOMATICA,
    val fps: Int = OpcionesRepeticion.FPS_POR_DEFECTO,
    val recorteInicioM: Double = 0.0,
    val recorteFinM: Double = 0.0,
    val zonasPrivadas: List<ZonaDto> = emptyList(),
    val mostrarVelocidad: Boolean = true,
    val exageracionVertical: Double = OpcionesRepeticion.EXAGERACION_POR_DEFECTO,
    val intensidadOrbitas: Double = 1.0,
    val intensidadDestacados: Double = 1.0,
    val musicaId: String? = null,
    val logo: Boolean = true,
    val vozCopiloto: Boolean = true,
) {
    fun aOpciones() =
        OpcionesRepeticion(
            formato = formato,
            duracion = duracion,
            fps = fps,
            recorteInicioM = recorteInicioM,
            recorteFinM = recorteFinM,
            zonasPrivadas = zonasPrivadas.map { it.aZona() },
            mostrarVelocidad = mostrarVelocidad,
            exageracionVertical = exageracionVertical,
            intensidadOrbitas = intensidadOrbitas,
            intensidadDestacados = intensidadDestacados,
            musicaId = musicaId,
            logo = logo,
            vozCopiloto = vozCopiloto,
        )

    companion object {
        fun desde(opciones: OpcionesRepeticion) =
            OpcionesDto(
                formato = opciones.formato,
                duracion = opciones.duracion,
                fps = opciones.fps,
                recorteInicioM = opciones.recorteInicioM,
                recorteFinM = opciones.recorteFinM,
                zonasPrivadas = opciones.zonasPrivadas.map(ZonaDto::desde),
                mostrarVelocidad = opciones.mostrarVelocidad,
                exageracionVertical = opciones.exageracionVertical,
                intensidadOrbitas = opciones.intensidadOrbitas,
                intensidadDestacados = opciones.intensidadDestacados,
                musicaId = opciones.musicaId,
                logo = opciones.logo,
                vozCopiloto = opciones.vozCopiloto,
            )
    }
}

@Serializable
private data class ZonaDto(
    val lat: Double,
    val lon: Double,
    val radioM: Double,
    val desfaseEsteM: Double = 0.0,
    val desfaseNorteM: Double = 0.0,
) {
    fun aZona() = ZonaPrivada(lat, lon, radioM, desfaseEsteM, desfaseNorteM)

    companion object {
        fun desde(zona: ZonaPrivada) =
            ZonaDto(zona.lat, zona.lon, zona.radioM, zona.desfaseEsteM, zona.desfaseNorteM)
    }
}
