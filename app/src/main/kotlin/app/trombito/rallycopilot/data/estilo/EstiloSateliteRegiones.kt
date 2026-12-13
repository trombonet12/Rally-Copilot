package app.trombito.rallycopilot.data.estilo

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** El satélite bajo demanda de una comunidad: su MBTiles (ruta absoluta) y el zoom más alto que trae. */
internal data class SateliteDeRegion(
    val id: String,
    val rutaAbsoluta: String,
    val zoomMaximo: Int,
)

/**
 * Pinta en el estilo de satélite el satélite que cada comunidad bajó bajo demanda (H48): una fuente ráster `mbtiles://`
 * por comunidad (`pnoa-<id>`) y su capa justo debajo de las capas PNOA de Mallorca (que son más nítidas a z17+), o al
 * principio si no hay ninguna.
 * Las fuentes y capas PNOA de Mallorca (`pnoa`, `pnoa-z17`, `pnoa-detalle`) se quitan con [sinPnoaDeMallorca] cuando
 * sus archivos no están instalados, para que MapLibre no busque un PMTiles que no existe. Un JSON ilegible se devuelve
 * tal cual.
 */
internal object EstiloSateliteRegiones {
    private const val PREFIJO_FUENTE = "pnoa-"
    private const val FUENTE_MALLORCA = "pnoa"
    private const val ZOOM_MINIMO = 8
    private const val TAMANO_TESELA = 256
    private val FUENTES_DE_MALLORCA = setOf("pnoa-z17", "pnoa-detalle")

    /** El [estilo] sin las fuentes ni capas PNOA de Mallorca (las que no son de comunidades). */
    fun sinPnoaDeMallorca(estilo: String): String =
        transformar(estilo) { raiz, fuentes, capas ->
            val quitar = setOf(FUENTE_MALLORCA) + FUENTES_DE_MALLORCA
            val nuevasFuentes = JsonObject(fuentes.filterKeys { it !in quitar })
            val nuevasCapas = JsonArray(capas.filter { fuenteDe(it) !in quitar })
            JsonObject(raiz + ("sources" to nuevasFuentes) + ("layers" to nuevasCapas))
        }

    /** El [estilo] con una fuente y una capa de satélite por cada una de las [regiones] (por orden). */
    fun conRegiones(
        estilo: String,
        regiones: List<SateliteDeRegion>,
    ): String =
        if (regiones.isEmpty()) {
            estilo
        } else {
            transformar(estilo) { raiz, fuentes, capas -> anadir(raiz, fuentes, capas, regiones) }
        }

    private fun anadir(
        raiz: JsonObject,
        fuentes: JsonObject,
        capas: JsonArray,
        regiones: List<SateliteDeRegion>,
    ): JsonObject {
        val nuevas = regiones.filter { "$PREFIJO_FUENTE${it.id}" !in fuentes }
        if (nuevas.isEmpty()) return raiz
        val atribucion = fuentes[FUENTE_MALLORCA]?.jsonObject?.get("attribution")
        val fuentesNuevas =
            nuevas.associate { "$PREFIJO_FUENTE${it.id}" to fuenteDe(it, atribucion) }
        val capasNuevas =
            nuevas.map { region ->
                buildJsonObject {
                    put("id", "$PREFIJO_FUENTE${region.id}")
                    put("type", "raster")
                    put("source", "$PREFIJO_FUENTE${region.id}")
                    put("minzoom", ZOOM_MINIMO)
                }
            }
        val primeraPnoa = capas.indexOfFirst { fuenteDe(it)?.startsWith(FUENTE_MALLORCA) == true }
        val primeraNoFondo = capas.indexOfFirst { it.jsonObject["type"]?.jsonPrimitive?.content != "background" }
        val indice =
            when {
                primeraPnoa >= 0 -> primeraPnoa
                primeraNoFondo >= 0 -> primeraNoFondo
                else -> capas.size
            }
        val todas = capas.toMutableList().apply { addAll(indice, capasNuevas) }
        return JsonObject(raiz + ("sources" to JsonObject(fuentes + fuentesNuevas)) + ("layers" to JsonArray(todas)))
    }

    private fun fuenteDe(
        region: SateliteDeRegion,
        atribucion: JsonElement?,
    ): JsonObject =
        buildJsonObject {
            put("type", "raster")
            put("url", "mbtiles://${region.rutaAbsoluta}")
            put("tileSize", TAMANO_TESELA)
            put("minzoom", ZOOM_MINIMO)
            put("maxzoom", region.zoomMaximo)
            atribucion?.let { put("attribution", it) }
        }

    private fun fuenteDe(capa: JsonElement): String? = capa.jsonObject["source"]?.jsonPrimitive?.content

    private fun transformar(
        estilo: String,
        cambio: (JsonObject, JsonObject, JsonArray) -> JsonObject,
    ): String =
        try {
            val raiz = Json.parseToJsonElement(estilo).jsonObject
            val fuentes = raiz["sources"]?.jsonObject
            val capas = raiz["layers"]?.jsonArray
            if (fuentes == null || capas == null) {
                estilo
            } else {
                Json.encodeToString(JsonObject.serializer(), cambio(raiz, fuentes, capas))
            }
        } catch (_: SerializationException) {
            estilo
        } catch (_: IllegalArgumentException) {
            estilo
        }
}
