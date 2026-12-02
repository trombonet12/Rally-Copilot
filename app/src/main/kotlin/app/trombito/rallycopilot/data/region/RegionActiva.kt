package app.trombito.rallycopilot.data.region

import android.content.Context
import app.trombito.rallycopilot.motor.region.Region
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * La región con la que trabaja la app y dónde están sus archivos. Hasta H44 solo se usa una: `es-ib` (Illes Balears,
 * con Mallorca dentro). Sale de `regiones.json` si está instalado; si no, de la región de reserva
 * ([Region.ES_IB_MALLORCA]), que reproduce el comportamiento de antes de H42.
 *
 * Los archivos de datos se buscan por este orden (el primero que exista): el nombre que lista `regiones.json`, el
 * nombre del contrato (`vias-es-ib.tsv.gz`) y, solo en `es-ib`, el nombre de las releases anteriores
 * (`vias-mallorca.tsv.gz`). Así los datos de Mallorca ya descargados siguen valiendo sin redescargar nada.
 */
@Singleton
class RegionActiva internal constructor(
    private val directorioMapa: File,
) {
    @Inject
    constructor(
        @ApplicationContext contexto: Context,
    ) : this(File(contexto.filesDir, DIRECTORIO_MAPA))

    private val manifest = ManifestRegiones(File(directorioMapa, ManifestRegiones.NOMBRE))

    /** La región activa. */
    fun region(): Region = manifest.indice()?.region(Region.ID_ES_IB) ?: Region.ES_IB_MALLORCA

    /**
     * Archivo del dato [idDato] (`vias`, `pk`, `rejilla`...) con la [extension] dada (`tsv.gz`, `sqlite`...) para la
     * región activa. Si no existe ninguna variante devuelve la primera candidata (en `es-ib`, la de siempre,
     * `<id>-mallorca.<ext>`), que tampoco existe: quien llama trata el archivo ausente como hoy.
     */
    fun archivo(
        idDato: String,
        extension: String,
    ): File {
        val region = region()
        val candidatos = nombresCandidatos(region, idDato, extension).map { File(directorioMapa, it) }
        return candidatos.firstOrNull { it.isFile } ?: candidatos.last()
    }

    private fun nombresCandidatos(
        region: Region,
        idDato: String,
        extension: String,
    ): List<String> =
        buildList {
            region.archivo(idDato)?.let { add(it.nombre) }
            add("$idDato-${region.id}.$extension")
            if (region.id == Region.ID_ES_IB) add("$idDato-$SUFIJO_LEGADO.$extension")
        }.distinct()

    private companion object {
        const val DIRECTORIO_MAPA = "mapa"

        /** Sufijo de los archivos publicados antes del contrato de regiones. */
        const val SUFIJO_LEGADO = "mallorca"
    }
}
