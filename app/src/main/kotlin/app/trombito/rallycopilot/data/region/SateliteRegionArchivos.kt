package app.trombito.rallycopilot.data.region

import app.trombito.rallycopilot.motor.region.NivelSatelite
import java.io.File

/** El satélite bajo demanda de una comunidad ya instalado: su MBTiles y hasta qué nivel está completo. */
data class SateliteInstalado(
    val id: String,
    val archivo: File,
    val nivel: NivelSatelite,
)

/**
 * Dónde se guarda el satélite PNOA de cada comunidad (no hay satélite publicado por región): `satelite-<id>.mbtiles`
 * en la carpeta del mapa (un MBTiles escribible, como el detalle z18–19) y, al lado, `satelite-<id>.nivel` con el nivel
 * completo (`GENERAL` o `DETALLADO`). Sin el `.nivel` el MBTiles es una descarga a medias: no se pinta, y volver a
 * pedirla reanuda sin repetir teselas. Sin Android: solo archivos.
 */
object SateliteRegionArchivos {
    private const val PREFIJO = "satelite-"
    private const val EXT_MBTILES = ".mbtiles"
    private const val EXT_NIVEL = ".nivel"
    private const val PREFIJO_ID_REGION = "es-"

    fun mbtiles(
        carpeta: File,
        id: String,
    ): File = File(carpeta, "$PREFIJO$id$EXT_MBTILES")

    private fun archivoNivel(
        carpeta: File,
        id: String,
    ): File = File(carpeta, "$PREFIJO$id$EXT_NIVEL")

    /** El nivel completo de [id], o [NivelSatelite.NINGUNO] si no hay o es una descarga a medias. */
    fun nivelInstalado(
        carpeta: File,
        id: String,
    ): NivelSatelite {
        val anotado = archivoNivel(carpeta, id).takeIf { mbtiles(carpeta, id).isFile && it.isFile }?.readText()?.trim()
        return NivelSatelite.entries.firstOrNull { it.name == anotado } ?: NivelSatelite.NINGUNO
    }

    /** Anota que [id] está completo hasta [nivel]. */
    fun escribirNivel(
        carpeta: File,
        id: String,
        nivel: NivelSatelite,
    ) {
        carpeta.mkdirs()
        archivoNivel(carpeta, id).writeText(nivel.name)
    }

    /** Borra el MBTiles de [id], su diario y su nivel. */
    fun borrar(
        carpeta: File,
        id: String,
    ) {
        val archivo = mbtiles(carpeta, id)
        archivo.delete()
        File(archivo.path + "-journal").delete()
        archivoNivel(carpeta, id).delete()
    }

    /** Las comunidades con satélite completo en [carpeta], por orden de id. */
    fun instalados(carpeta: File): List<SateliteInstalado> {
        val archivos = carpeta.listFiles { f -> f.isFile && f.name.startsWith("$PREFIJO$PREFIJO_ID_REGION") }
        return archivos
            .orEmpty()
            .filter { it.name.endsWith(EXT_MBTILES) }
            .mapNotNull { archivo ->
                val id = archivo.name.removePrefix(PREFIJO).removeSuffix(EXT_MBTILES)
                val nivel = nivelInstalado(carpeta, id)
                if (nivel == NivelSatelite.NINGUNO) null else SateliteInstalado(id, archivo, nivel)
            }.sortedBy { it.id }
    }

    /** Bytes que ocupan los archivos de satélite de [id] (el MBTiles y su diario). */
    fun bytes(
        carpeta: File,
        id: String,
    ): Long {
        val archivo = mbtiles(carpeta, id)
        return listOf(archivo, File(archivo.path + "-journal")).filter { it.isFile }.sumOf { it.length() }
    }
}
