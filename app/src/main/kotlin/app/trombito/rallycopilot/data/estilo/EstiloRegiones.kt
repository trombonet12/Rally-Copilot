package app.trombito.rallycopilot.data.estilo

import app.trombito.rallycopilot.motor.region.ArchivoRegion
import app.trombito.rallycopilot.motor.region.Region
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Una región (o el pack base nacional) con los PMTiles que aporta al mapa. [archivos] va de la fuente del estilo base
 * (`protomaps`, `relieve`, `curvas`) al nombre de archivo de esa región (sin ruta). [zoomMaximo] es el último nivel que
 * trae el archivo (el pack base solo llega a poco zoom): sus capas se ocultan por encima, para que MapLibre no estire
 * teselas de z7 sobre z15.
 */
internal data class RegionDeMapa(
    val id: String,
    val archivos: Map<String, String>,
    val zoomMaximo: Int? = null,
)

/**
 * Estilo del mapa con varias regiones instaladas (H44c). MapLibre Native no tiene una fuente «de varios archivos»: la
 * técnica es una fuente `vector` por PMTiles y las mismas capas repetidas por fuente. Aquí se toma el estilo del
 * paquete (pensado para una sola región: fuentes `protomaps`, `relieve`, `curvas`) y se produce el de N regiones:
 *
 * - **Fuentes**: la primera región que aporta una fuente conserva su nombre (`protomaps`); las demás la llevan con el
 *   sufijo `~<id de región>` (`protomaps~es-an`). La URL se rehace con el archivo de cada región, conservando el
 *   prefijo (`pmtiles://{{DIR}}/`).
 * - **Capas**: cada capa de una de esas fuentes se emite una vez por región, **intercaladas** (capa 1 de A, la 1 de B,
 *   capa 2 de A...) y no apiladas por región, para que el borde de una vía de B no quede sobre el relleno de la de A en
 *   la frontera. La primera región conserva el id de la capa; las demás, `<id>~<id de región>`. Las capas que no usan
 *   fuentes de regiones (fondo, satélite) se quedan donde estaban.
 * - Una fuente que ninguna región aporta (relieve sin descargar) desaparece con sus capas, como hacía `EstiloRelieve`.
 *
 * Con una sola región que aporta todas las fuentes el resultado es el mismo estilo (ver la prueba de equivalencia).
 * Un JSON ilegible se devuelve tal cual.
 */
@Suppress("TooManyFunctions") // un paso por función del reparto de fuentes y capas
internal object EstiloRegiones {
    /** Id con el que el pack base nacional entra en la lista de regiones del estilo. */
    const val ID_BASE = "base"

    private const val SEPARADOR = "~"
    private const val ESQUEMA = "pmtiles://"

    /** Fuente del estilo base para cada dato de región con PMTiles. */
    private val FUENTE_DE_DATO = listOf("mapa" to "protomaps", "relieve" to "relieve", "curvas" to "curvas")

    /** El [estilo] repartido en las [regiones] (en este orden: la primera queda debajo). */
    fun conRegiones(
        estilo: String,
        regiones: List<RegionDeMapa>,
    ): String =
        if (regiones.isEmpty()) {
            estilo
        } else {
            try {
                repartir(estilo, regiones)
            } catch (_: SerializationException) {
                estilo
            } catch (_: IllegalArgumentException) {
                estilo
            }
        }

    /**
     * Los [RegionDeMapa] de las regiones instaladas, con el archivo de cada dato que [existe] en disco. Nombres
     * probados por este orden: el de `regiones.json`, el del contrato (`mapa-es-ib.pmtiles`) y, en `es-ib`, el de las
     * releases anteriores (`mallorca.pmtiles`, `relieve-mallorca.pmtiles`). [base] y [zoomMaximoBase] añaden el pack
     * base nacional como primera entrada. Las regiones sin ningún archivo se omiten.
     */
    fun deRegiones(
        regiones: List<Region>,
        base: List<ArchivoRegion> = emptyList(),
        zoomMaximoBase: Int? = null,
        existe: (String) -> Boolean,
    ): List<RegionDeMapa> {
        val delBase =
            if (base.isEmpty()) {
                null
            } else {
                RegionDeMapa(ID_BASE, archivosDe(ID_BASE, base, esIb = false, existe), zoomMaximoBase)
            }
        val deRegiones =
            regiones.map {
                RegionDeMapa(it.id, archivosDe(it.id, it.archivos, it.id == Region.ID_ES_IB, existe))
            }
        return (listOfNotNull(delBase) + deRegiones).filter { it.archivos.isNotEmpty() }
    }

    private fun archivosDe(
        idRegion: String,
        listados: List<ArchivoRegion>,
        esIb: Boolean,
        existe: (String) -> Boolean,
    ): Map<String, String> =
        buildMap {
            for ((dato, fuente) in FUENTE_DE_DATO) {
                val candidatos =
                    buildList {
                        listados.firstOrNull { it.id == dato }?.let { add(it.nombre) }
                        add("$dato-$idRegion.pmtiles")
                        if (esIb) add(if (dato == "mapa") "mallorca.pmtiles" else "$dato-mallorca.pmtiles")
                    }.filter(::esNombreSimple).distinct()
                candidatos.firstOrNull(existe)?.let { put(fuente, it) }
            }
        }

    /** Un nombre de archivo suelto: sin ruta ni `..` (el validador del estilo lo exige igualmente). */
    private fun esNombreSimple(nombre: String): Boolean =
        nombre.isNotEmpty() && '/' !in nombre && '\\' !in nombre && ".." !in nombre

    private fun repartir(
        estilo: String,
        regiones: List<RegionDeMapa>,
    ): String {
        val raiz = Json.parseToJsonElement(estilo).jsonObject
        val fuentes = raiz["sources"]?.jsonObject
        val capas = raiz["layers"]?.jsonArray
        if (fuentes == null || capas == null) return estilo
        // Fuente base -> regiones que la aportan, con su archivo, en orden.
        val titulares =
            fuentes.keys
                .filter { nombre -> regiones.any { it.archivos[nombre]?.let(::esNombreSimple) == true } }
                .associateWith { nombre ->
                    regiones.filter { it.archivos[nombre]?.let(::esNombreSimple) == true }
                }
        val ausentes = fuentes.filter { (nombre, def) -> nombre !in titulares && esFuenteDeRegion(nombre, def) }.keys
        val nuevasFuentes = fuentesRepartidas(fuentes, titulares)
        val nuevasCapas = capasRepartidas(capas, titulares, ausentes)
        return JsonObject(raiz + ("sources" to nuevasFuentes) + ("layers" to nuevasCapas)).toString()
    }

    /** Fuente que alguna región podría aportar (aunque ahora ninguna lo haga). */
    private fun esFuenteDeRegion(
        nombre: String,
        definicion: JsonElement,
    ): Boolean =
        FUENTE_DE_DATO.any { it.second == nombre } &&
            definicion.jsonObject["url"]
                ?.jsonPrimitive
                ?.contentOrNull
                ?.startsWith(ESQUEMA) == true

    private fun nombreDe(
        fuente: String,
        titulares: List<RegionDeMapa>,
        region: RegionDeMapa,
    ): String = if (region == titulares.first()) fuente else "$fuente$SEPARADOR${region.id}"

    private fun fuentesRepartidas(
        fuentes: JsonObject,
        titulares: Map<String, List<RegionDeMapa>>,
    ): JsonObject {
        val resultado = LinkedHashMap<String, JsonElement>()
        for ((nombre, definicion) in fuentes) {
            val duenas = titulares[nombre]
            if (duenas == null) {
                if (!esFuenteDeRegion(nombre, definicion)) resultado[nombre] = definicion
            } else {
                for (region in duenas) {
                    val archivo = region.archivos.getValue(nombre)
                    resultado[nombreDe(nombre, duenas, region)] = conArchivo(definicion.jsonObject, archivo)
                }
            }
        }
        return JsonObject(resultado)
    }

    /** La fuente [definicion] apuntando a [archivo] en la misma carpeta que la URL de partida. */
    private fun conArchivo(
        definicion: JsonObject,
        archivo: String,
    ): JsonObject {
        val url = definicion["url"]?.jsonPrimitive?.contentOrNull
        return if (url == null || !url.startsWith(ESQUEMA)) {
            definicion
        } else {
            val prefijo = url.substring(0, url.lastIndexOf('/') + 1).ifEmpty { ESQUEMA }
            JsonObject(definicion + ("url" to JsonPrimitive(prefijo + archivo)))
        }
    }

    private fun capasRepartidas(
        capas: JsonArray,
        titulares: Map<String, List<RegionDeMapa>>,
        ausentes: Set<String>,
    ): JsonArray {
        val resultado = ArrayList<JsonElement>()
        for (capa in capas) {
            val objeto = capa.jsonObject
            val fuente = objeto["source"]?.jsonPrimitive?.contentOrNull
            val duenas = fuente?.let { titulares[it] }
            when {
                fuente != null && fuente in ausentes -> Unit
                duenas == null -> resultado += capa
                else -> duenas.forEach { resultado += copiaDeCapa(objeto, fuente, duenas, it) }
            }
        }
        return JsonArray(resultado)
    }

    private fun copiaDeCapa(
        capa: JsonObject,
        fuente: String,
        duenas: List<RegionDeMapa>,
        region: RegionDeMapa,
    ): JsonObject {
        val primera = region == duenas.first()
        val limite = region.zoomMaximo?.plus(1)
        val maxzoom = capa["maxzoom"]?.jsonPrimitive?.intOrNull
        var copia = capa
        if (!primera) {
            val id = capa["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
            copia = JsonObject(copia + ("id" to JsonPrimitive("$id$SEPARADOR${region.id}")))
        }
        if (!primera) copia = JsonObject(copia + ("source" to JsonPrimitive(nombreDe(fuente, duenas, region))))
        if (limite != null && (maxzoom == null || limite < maxzoom)) {
            copia = JsonObject(copia + ("maxzoom" to JsonPrimitive(limite)))
        }
        return copia
    }
}
