package app.trombito.rallycopilot.motor.region

import app.trombito.rallycopilot.motor.precarga.Rectangulo
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** `regiones.json` no es utilizable (JSON roto, versión desconocida o datos que no son de fiar). */
class RegionesInvalidas(
    mensaje: String,
    causa: Throwable? = null,
) : Exception(mensaje, causa)

/** Lo que publica `regiones.json`: archivos del pack [base] nacional y las [regiones]. */
data class IndiceRegiones(
    val base: List<ArchivoRegion>,
    val regiones: List<Region>,
) {
    fun region(id: String): Region? = regiones.firstOrNull { it.id == id }
}

@Serializable
private data class ParteDto(
    val nombre: String,
    val bytes: Long,
    val sha256: String,
)

@Serializable
private data class ArchivoDto(
    val id: String,
    val nombre: String,
    val bytes: Long,
    val sha256: String,
    val opcional: Boolean = false,
    val partes: List<ParteDto> = emptyList(),
)

@Serializable
private data class BaseDto(
    val archivos: List<ArchivoDto> = emptyList(),
)

@Serializable
private data class RegionDto(
    val id: String,
    val nombre: String,
    val bbox: List<Double>,
    val contorno: String = "",
    val archivos: List<ArchivoDto> = emptyList(),
    val disponible: Boolean = true,
)

@Serializable
private data class RegionesDto(
    val v: Int,
    val base: BaseDto = BaseDto(),
    val regiones: List<RegionDto> = emptyList(),
)

/**
 * Lee y valida `regiones.json` (contrato de regiones v1, `docs/investigacion/espana.md`):
 * `{"v":1,"base":{"archivos":[…]},"regiones":[{"id","nombre","bbox":[oeste,sur,este,norte],"contorno",
 * "archivos","disponible"}]}`. `disponible` (true si falta) es false en las comunidades que el índice lista pero aún
 * no publican datos: sin archivos.
 * El `contorno` son los anillos (uno por isla o parte) como polilíneas 1e5 separadas por `;`.
 */
object LectorRegiones {
    private const val VERSION_SOPORTADA = 1
    private const val CAMPOS_BBOX = 4
    private const val SEPARADOR_ANILLOS = ";"
    private const val BBOX_OESTE = 0
    private const val BBOX_SUR = 1
    private const val BBOX_ESTE = 2
    private const val BBOX_NORTE = 3
    private val ID_REGION = Regex("^[a-z]{2}-[a-z0-9]{1,3}$")
    private val NOMBRE_ARCHIVO = Regex("^[a-z0-9][a-z0-9._-]*$")
    private val SHA256 = Regex("^[0-9a-f]{64}$")
    private val formato = Json { ignoreUnknownKeys = true }

    /** @throws RegionesInvalidas si el JSON no se puede leer o incumple alguna regla. */
    fun leer(json: String): IndiceRegiones {
        val dto = decodificar(json)
        exigir(dto.v == VERSION_SOPORTADA) { "Versión de regiones no soportada: ${dto.v}" }
        val ids = dto.regiones.map { it.id }
        exigir(ids.size == ids.toSet().size) { "Ids de región repetidos" }
        return IndiceRegiones(
            base = archivos(dto.base.archivos, "base"),
            regiones = dto.regiones.map(::region),
        )
    }

    private fun decodificar(texto: String): RegionesDto =
        try {
            formato.decodeFromString<RegionesDto>(texto)
        } catch (e: SerializationException) {
            throw RegionesInvalidas("Regiones ilegibles: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw RegionesInvalidas("Regiones ilegibles: ${e.message}", e)
        }

    private fun region(dto: RegionDto): Region {
        exigir(ID_REGION.matches(dto.id)) { "Id de región no válido: ${dto.id}" }
        exigir(dto.nombre.isNotBlank()) { "Región sin nombre: ${dto.id}" }
        exigir(dto.bbox.size == CAMPOS_BBOX) { "bbox de ${dto.id} debe tener 4 números" }
        val caja =
            try {
                Rectangulo(
                    dto.bbox[BBOX_OESTE],
                    dto.bbox[BBOX_SUR],
                    dto.bbox[BBOX_ESTE],
                    dto.bbox[BBOX_NORTE],
                )
            } catch (e: IllegalArgumentException) {
                throw RegionesInvalidas("bbox invertido en ${dto.id}", e)
            }
        val anillos =
            try {
                dto.contorno
                    .split(SEPARADOR_ANILLOS)
                    .filter { it.isNotEmpty() }
                    .map(Polilinea::decodificar)
            } catch (e: IllegalArgumentException) {
                throw RegionesInvalidas("Contorno ilegible en ${dto.id}: ${e.message}", e)
            }
        return Region(
            id = dto.id,
            nombre = dto.nombre,
            bbox = caja,
            anillos = anillos,
            archivos = archivos(dto.archivos, dto.id),
            disponible = dto.disponible,
        )
    }

    private fun archivos(
        dtos: List<ArchivoDto>,
        donde: String,
    ): List<ArchivoRegion> {
        val ids = dtos.map { it.id }
        exigir(ids.size == ids.toSet().size) { "Ids de archivo repetidos en $donde" }
        return dtos.map {
            exigir(it.bytes > 0) { "bytes no positivo en '${it.id}' ($donde)" }
            exigir(SHA256.matches(it.sha256)) { "sha256 mal formado en '${it.id}' ($donde)" }
            exigir(NOMBRE_ARCHIVO.matches(it.nombre) && ".." !in it.nombre) { "nombre no permitido: ${it.nombre}" }
            ArchivoRegion(it.id, it.nombre, it.bytes, it.sha256, it.opcional, partes(it, donde))
        }
    }

    private fun partes(
        archivo: ArchivoDto,
        donde: String,
    ): List<ParteArchivo> {
        val nombres = archivo.partes.map { it.nombre }
        exigir(nombres.size == nombres.toSet().size) { "Partes repetidas en '${archivo.id}' ($donde)" }
        archivo.partes.forEach {
            exigir(it.bytes > 0) { "bytes no positivo en una parte de '${archivo.id}' ($donde)" }
            exigir(SHA256.matches(it.sha256)) { "sha256 mal formado en una parte de '${archivo.id}' ($donde)" }
            exigir(NOMBRE_ARCHIVO.matches(it.nombre) && ".." !in it.nombre) { "nombre no permitido: ${it.nombre}" }
        }
        exigir(archivo.partes.isEmpty() || archivo.partes.sumOf { it.bytes } == archivo.bytes) {
            "Las partes de '${archivo.id}' ($donde) no suman los bytes del archivo"
        }
        return archivo.partes.map { ParteArchivo(it.nombre, it.bytes, it.sha256) }
    }

    private fun exigir(
        condicion: Boolean,
        mensaje: () -> String,
    ) {
        if (!condicion) throw RegionesInvalidas(mensaje())
    }
}
