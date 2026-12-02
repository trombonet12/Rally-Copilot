package app.trombito.rallycopilot.data.region

import android.content.Context
import app.trombito.rallycopilot.data.region.CapitalesRegion.conCapital
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.region.IndiceRegiones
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
@Suppress("TooManyFunctions") // consultas de la región activa y de las instaladas, sobre un solo registro
class RegionActiva internal constructor(
    private val directorioMapa: File,
) {
    @Inject
    constructor(
        @ApplicationContext contexto: Context,
    ) : this(File(contexto.filesDir, DIRECTORIO_MAPA))

    private val manifest = ManifestRegiones(File(directorioMapa, ManifestRegiones.NOMBRE))
    private val registro = RegistroRegiones(File(directorioMapa, RegistroRegiones.NOMBRE))

    /** La región activa. */
    fun region(): Region = manifest.indice()?.region(Region.ID_ES_IB)?.conCapital() ?: Region.ES_IB_MALLORCA

    /** El índice de regiones instalado (`regiones.json`), o null si aún no se ha bajado o no es válido. */
    fun indice(): IndiceRegiones? = manifest.indice()

    /** Qué ha instalado el gestor de regiones. */
    internal fun registro(): RegistroRegiones = registro

    /**
     * Las regiones con datos instalados: las que ha bajado el gestor más `es-ib` si hay datos de Mallorca de antes
     * (`vias-mallorca.tsv.gz`, `mallorca.pmtiles`), que cuentan como instalados sin redescargar. Cada una con el
     * recuadro y el contorno de `regiones.json`; sin él, solo Illes Balears con el recuadro de Mallorca.
     */
    fun instaladas(): List<Region> {
        val ids = LinkedHashSet<String>(registro.leer().keys - RegistroRegiones.ID_BASE)
        if (hayDatosDeMallorca()) ids += Region.ID_ES_IB
        val indice = manifest.indice()
        return ids.mapNotNull { id ->
            indice?.region(id)?.conCapital() ?: Region.ES_IB_MALLORCA.takeIf { id == Region.ID_ES_IB }
        }
    }

    /** True si `es-ib` consta como instalada solo por los datos de Mallorca de antes (no por el gestor). */
    fun esLegadoMallorca(): Boolean = Region.ID_ES_IB !in registro.leer() && hayDatosDeMallorca()

    /** La región instalada que contiene [punto] (el contorno si lo hay), o null si ninguna. */
    fun regionEn(punto: PuntoGeo): Region? = instaladas().firstOrNull { it.contiene(punto) }

    /** Las regiones instaladas que atraviesa la ruta [puntos], en orden de aparición. */
    fun regionesDeRuta(puntos: List<PuntoGeo>): List<Region> = regionesQueCruza(instaladas(), puntos)

    private fun hayDatosDeMallorca(): Boolean =
        listOf("vias-$SUFIJO_LEGADO.tsv.gz", "$SUFIJO_LEGADO.pmtiles").any { File(directorioMapa, it).isFile }

    /**
     * Archivo del dato [idDato] (`vias`, `pk`, `rejilla`...) con la [extension] dada (`tsv.gz`, `sqlite`...) para la
     * región activa. Si no existe ninguna variante devuelve la primera candidata (en `es-ib`, la de siempre,
     * `<id>-mallorca.<ext>`), que tampoco existe: quien llama trata el archivo ausente como hoy.
     */
    fun archivo(
        idDato: String,
        extension: String,
    ): File = archivo(region(), idDato, extension)

    /** Igual que [archivo] pero para una región concreta (las que hay instaladas son varias). */
    fun archivo(
        region: Region,
        idDato: String,
        extension: String,
    ): File {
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

/** Separación mínima entre los puntos de una ruta que se comparan con los contornos (un cruce dura más). */
private const val PASO_CRUCE_M = 500.0

/**
 * Las [regiones] que atraviesa la ruta [puntos], en orden de aparición. Mira un punto cada [PASO_CRUCE_M] metros (y
 * el último) para no recorrer los contornos con cada punto de una ruta larga.
 */
internal fun regionesQueCruza(
    regiones: List<Region>,
    puntos: List<PuntoGeo>,
): List<Region> {
    val pendientes = regiones.toMutableList()
    val cruzadas = ArrayList<Region>()
    var ultimo: PuntoGeo? = null
    for ((i, punto) in puntos.withIndex()) {
        val previo = ultimo
        val demasiadoCerca = previo != null && i != puntos.lastIndex && previo.distanciaA(punto) < PASO_CRUCE_M
        if (!demasiadoCerca) {
            ultimo = punto
            val tocadas = pendientes.filter { it.contiene(punto) }
            cruzadas += tocadas
            pendientes.removeAll(tocadas)
        }
        if (pendientes.isEmpty()) break
    }
    return cruzadas
}
