package app.trombito.rallycopilot.data.estilo

import app.trombito.rallycopilot.data.datosmapa.EstiloRelieve
import app.trombito.rallycopilot.data.datosmapa.ValidadorEstilo
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.region.ArchivoRegion
import app.trombito.rallycopilot.motor.region.Region
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EstiloRegionesTest {
    /** Estilo al estilo del paquete: fondo, tierra, vías, hillshade y curvas, con las URL del paquete de Mallorca. */
    private val estilo =
        """
        {"version":8,"name":"x","glyphs":"{{DIR}}/fuentes/{fontstack}/{range}.pbf",
         "sources":{
           "protomaps":{"type":"vector","url":"pmtiles://{{DIR}}/mallorca.pmtiles","attribution":"OSM"},
           "relieve":{"type":"raster-dem","url":"pmtiles://{{DIR}}/relieve-mallorca.pmtiles","tileSize":512},
           "curvas":{"type":"vector","url":"pmtiles://{{DIR}}/curvas-mallorca.pmtiles","minzoom":11,"maxzoom":14},
           "pnoa":{"type":"raster","url":"pmtiles://{{DIR}}/pnoa-mallorca-z16.pmtiles"}},
         "layers":[
           {"id":"fondo","type":"background","paint":{"background-color":"#000"}},
           {"id":"tierra","type":"fill","source":"protomaps","source-layer":"earth"},
           {"id":"sombra","type":"hillshade","source":"relieve"},
           {"id":"vias","type":"line","source":"protomaps","source-layer":"roads","maxzoom":20},
           {"id":"curvas-indice","type":"line","source":"curvas","source-layer":"curvas"},
           {"id":"satelite","type":"raster","source":"pnoa"}]}
        """.trimIndent()

    private val mallorca =
        RegionDeMapa(
            "es-ib",
            mapOf(
                "protomaps" to "mallorca.pmtiles",
                "relieve" to "relieve-mallorca.pmtiles",
                "curvas" to "curvas-mallorca.pmtiles",
            ),
        )
    private val andalucia = RegionDeMapa("es-an", mapOf("protomaps" to "mapa-es-an.pmtiles"))

    private fun json(texto: String) = Json.parseToJsonElement(texto).jsonObject

    private fun capas(estilo: String) = json(estilo)["layers"]!!.jsonArray.map { it.jsonObject }

    private fun ids(estilo: String) = capas(estilo).map { it["id"]!!.jsonPrimitive.content }

    private fun capa(
        estilo: String,
        id: String,
    ) = capas(estilo).first { it["id"]!!.jsonPrimitive.content == id }

    private fun archivoDe(
        estilo: String,
        fuente: String,
    ) = fuentes(estilo)
        .getValue(fuente)
        .jsonObject["url"]!!
        .jsonPrimitive.content
        .substringAfterLast('/')

    private fun fuentes(estilo: String) = json(estilo)["sources"]!!.jsonObject

    @Test
    fun `con una sola region el estilo es el mismo`() {
        val resultado = EstiloRegiones.conRegiones(estilo, listOf(mallorca))

        assertEquals(json(estilo), json(resultado))
        assertEquals(ids(estilo), ids(resultado))
    }

    @Test
    fun `con una region con otros nombres de archivo solo cambian las URL`() {
        val region =
            RegionDeMapa("es-ib", mapOf("protomaps" to "mapa-es-ib.pmtiles", "relieve" to "relieve-es-ib.pmtiles"))

        val resultado = EstiloRegiones.conRegiones(estilo, listOf(region))

        assertEquals(
            "pmtiles://{{DIR}}/mapa-es-ib.pmtiles",
            fuentes(resultado)
                .getValue("protomaps")
                .jsonObject["url"]!!
                .jsonPrimitive.content,
        )
        assertEquals(
            "pmtiles://{{DIR}}/relieve-es-ib.pmtiles",
            fuentes(resultado)
                .getValue("relieve")
                .jsonObject["url"]!!
                .jsonPrimitive.content,
        )
        // Sin curvas instaladas, la fuente y su capa desaparecen (lo que hacía EstiloRelieve).
        assertNull(fuentes(resultado)["curvas"])
        assertEquals(listOf("fondo", "tierra", "sombra", "vias", "satelite"), ids(resultado))
        assertEquals(fuentes(estilo).getValue("pnoa"), fuentes(resultado).getValue("pnoa"))
    }

    @Test
    fun `sin relieve ni curvas instalados equivale a quitar las fuentes ausentes de siempre`() {
        val solo = RegionDeMapa("es-ib", mapOf("protomaps" to "mallorca.pmtiles"))
        val esperado =
            EstiloRelieve.sinAusentes(estilo) { it == "mallorca.pmtiles" }

        // `sinAusentes` espera los nombres `relieve-mallorca.pmtiles`/`curvas-mallorca.pmtiles`: ausentes aquí también.
        assertEquals(json(esperado), json(EstiloRegiones.conRegiones(estilo, listOf(solo))))
    }

    @Test
    fun `con dos regiones hay una fuente por region y las capas se intercalan`() {
        val resultado = EstiloRegiones.conRegiones(estilo, listOf(mallorca, andalucia))

        val f = fuentes(resultado)
        assertEquals(
            "pmtiles://{{DIR}}/mapa-es-an.pmtiles",
            f
                .getValue("protomaps~es-an")
                .jsonObject["url"]!!
                .jsonPrimitive.content,
        )
        assertEquals("mallorca.pmtiles", archivoDe(resultado, "protomaps"))
        assertEquals(
            "OSM",
            f
                .getValue("protomaps~es-an")
                .jsonObject["attribution"]!!
                .jsonPrimitive.content,
        )
        assertEquals(
            listOf(
                "fondo",
                "tierra",
                "tierra~es-an",
                "sombra",
                "vias",
                "vias~es-an",
                "curvas-indice",
                "satelite",
            ),
            ids(resultado),
        )
        val viasAn = capa(resultado, "vias~es-an")
        assertEquals("protomaps~es-an", viasAn["source"]!!.jsonPrimitive.content)
        assertEquals("roads", viasAn["source-layer"]!!.jsonPrimitive.content)
        assertEquals("20", viasAn["maxzoom"]!!.jsonPrimitive.content)
    }

    @Test
    fun `una fuente que solo aporta la segunda region conserva su nombre en ella`() {
        val sinRelieve = RegionDeMapa("es-ib", mapOf("protomaps" to "mallorca.pmtiles"))
        val conCurvas = RegionDeMapa("es-an", mapOf("protomaps" to "m.pmtiles", "curvas" to "curvas-es-an.pmtiles"))

        val resultado = EstiloRegiones.conRegiones(estilo, listOf(sinRelieve, conCurvas))

        assertTrue(fuentes(resultado).containsKey("curvas"))
        assertFalse(fuentes(resultado).containsKey("curvas~es-an"))
        assertEquals(
            "pmtiles://{{DIR}}/curvas-es-an.pmtiles",
            fuentes(resultado)
                .getValue("curvas")
                .jsonObject["url"]!!
                .jsonPrimitive.content,
        )
    }

    @Test
    fun `el pack base se limita al zoom que trae y va debajo de las regiones`() {
        val base = RegionDeMapa(EstiloRegiones.ID_BASE, mapOf("protomaps" to "mapa-es-base.pmtiles"), zoomMaximo = 7)

        val resultado = EstiloRegiones.conRegiones(estilo, listOf(base, mallorca))

        assertEquals(
            listOf("fondo", "tierra", "tierra~es-ib", "sombra", "vias", "vias~es-ib", "curvas-indice", "satelite"),
            ids(resultado),
        )
        assertEquals("8", capa(resultado, "tierra")["maxzoom"]!!.jsonPrimitive.content)
        // Un tope mayor (20) se rebaja al del pack base.
        assertEquals("8", capa(resultado, "vias")["maxzoom"]!!.jsonPrimitive.content)
        assertNull(capa(resultado, "tierra~es-ib")["maxzoom"])
        assertEquals("mapa-es-base.pmtiles", archivoDe(resultado, "protomaps"))
    }

    @Test
    fun `los ids de capa y de fuente no se repiten`() {
        val cataluna = RegionDeMapa("es-ct", mapOf("protomaps" to "c.pmtiles"))

        val resultado = EstiloRegiones.conRegiones(estilo, listOf(mallorca, andalucia, cataluna))

        assertEquals(ids(resultado).size, ids(resultado).toSet().size)
        val f = fuentes(resultado)
        capas(resultado).mapNotNull { it.jsonObject["source"]?.jsonPrimitive?.content }.forEach { assertTrue(it in f) }
    }

    @Test
    fun `el estilo resultante pasa el validador de la carpeta del mapa`() {
        val raiz = "file:///data/app/mapa"
        val resultado =
            EstiloRegiones
                .conRegiones(estilo, listOf(mallorca, andalucia))
                .replace("{{DIR}}", raiz)

        assertTrue(ValidadorEstilo.esValido(resultado, raiz))
    }

    @Test
    fun `un archivo con ruta no se acepta como fuente`() {
        val malo = RegionDeMapa("es-xx", mapOf("protomaps" to "../fuera.pmtiles"))

        val resultado = EstiloRegiones.conRegiones(estilo, listOf(mallorca, malo))

        assertFalse(fuentes(resultado).containsKey("protomaps~es-xx"))
        assertEquals(listOf("fondo", "tierra", "sombra", "vias", "curvas-indice", "satelite"), ids(resultado))
    }

    @Test
    fun `sin regiones o con un JSON roto devuelve el estilo tal cual`() {
        assertEquals(estilo, EstiloRegiones.conRegiones(estilo, emptyList()))
        assertEquals("no es json", EstiloRegiones.conRegiones("no es json", listOf(mallorca)))
        val sinFuentes = """{"version":8}"""
        assertEquals(sinFuentes, EstiloRegiones.conRegiones(sinFuentes, listOf(mallorca)))
    }

    private fun region(
        id: String,
        vararg archivos: ArchivoRegion,
    ) = Region(id, id, Rectangulo(oeste = 0.0, sur = 0.0, este = 1.0, norte = 1.0), archivos = archivos.toList())

    private fun archivo(
        id: String,
        nombre: String,
    ) = ArchivoRegion(id, nombre, bytes = 1, sha256 = "x")

    @Test
    fun `deRegiones usa el nombre de regiones json, el del contrato y el heredado de es-ib`() {
        val instalados =
            setOf("mapa-especial.pmtiles", "relieve-es-ib.pmtiles", "curvas-mallorca.pmtiles", "mapa-es-an.pmtiles")
        val ib = region(Region.ID_ES_IB, archivo("mapa", "mapa-especial.pmtiles"))
        val an = region("es-an")
        val sinNada = region("es-ct")

        val lista = EstiloRegiones.deRegiones(listOf(ib, an, sinNada), existe = { it in instalados })

        assertEquals(
            listOf(
                RegionDeMapa(
                    "es-ib",
                    mapOf(
                        "protomaps" to "mapa-especial.pmtiles",
                        "relieve" to "relieve-es-ib.pmtiles",
                        "curvas" to "curvas-mallorca.pmtiles",
                    ),
                ),
                RegionDeMapa("es-an", mapOf("protomaps" to "mapa-es-an.pmtiles")),
            ),
            lista,
        )
    }

    @Test
    fun `deRegiones reconoce los archivos de las releases anteriores en es-ib y mete el base primero`() {
        val instalados = setOf("mallorca.pmtiles", "relieve-mallorca.pmtiles", "mapa-es-base.pmtiles")

        val lista =
            EstiloRegiones.deRegiones(
                listOf(region(Region.ID_ES_IB)),
                base = listOf(archivo("mapa", "mapa-es-base.pmtiles")),
                zoomMaximoBase = 7,
                existe = { it in instalados },
            )

        assertEquals(listOf("base", "es-ib"), lista.map { it.id })
        assertEquals(7, lista.first().zoomMaximo)
        val esperados = mapOf("protomaps" to "mallorca.pmtiles", "relieve" to "relieve-mallorca.pmtiles")
        assertEquals(esperados, lista.last().archivos)
    }
}
