package app.trombito.rallycopilot.data.estilo

import app.trombito.rallycopilot.data.datosmapa.ValidadorEstilo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EstiloSateliteRegionesTest {
    /** El estilo de satélite del paquete: la foto de Mallorca debajo y las etiquetas del mapa encima. */
    private val estilo =
        """
        {"version":8,"name":"sat",
         "sources":{
           "pnoa":{"type":"raster","url":"pmtiles://{{DIR}}/pnoa-mallorca-z16.pmtiles","attribution":"PNOA"},
           "pnoa-z17":{"type":"raster","url":"pmtiles://{{DIR}}/pnoa-mallorca-z17.pmtiles"},
           "pnoa-detalle":{"type":"raster","url":"mbtiles:///x/satelite-detalle.mbtiles"},
           "protomaps":{"type":"vector","url":"pmtiles://{{DIR}}/mallorca.pmtiles"}},
         "layers":[
           {"id":"pnoa","type":"raster","source":"pnoa"},
           {"id":"pnoa-z17","type":"raster","source":"pnoa-z17"},
           {"id":"pnoa-detalle","type":"raster","source":"pnoa-detalle"},
           {"id":"etiquetas","type":"symbol","source":"protomaps"}]}
        """.trimIndent()

    private val sinMallorca =
        """
        {"version":8,"name":"sat",
         "sources":{"protomaps":{"type":"vector","url":"pmtiles://{{DIR}}/mallorca.pmtiles"}},
         "layers":[
           {"id":"fondo","type":"background"},
           {"id":"etiquetas","type":"symbol","source":"protomaps"}]}
        """.trimIndent()

    private val andalucia = SateliteDeRegion("es-an", "/data/files/mapa/satelite-es-an.mbtiles", 14)
    private val cataluna = SateliteDeRegion("es-ct", "/data/files/mapa/satelite-es-ct.mbtiles", 16)

    private fun raiz(texto: String) = Json.parseToJsonElement(texto).jsonObject

    private fun ids(texto: String) =
        raiz(texto)["layers"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content }

    private fun fuentes(texto: String) = raiz(texto)["sources"]!!.jsonObject

    @Test
    fun `cada comunidad anade una fuente mbtiles con su zoom maximo y su capa`() {
        val resultado = EstiloSateliteRegiones.conRegiones(estilo, listOf(andalucia, cataluna))

        val fuente = fuentes(resultado)["pnoa-es-an"]!!.jsonObject
        assertEquals("raster", fuente["type"]!!.jsonPrimitive.content)
        assertEquals("mbtiles:///data/files/mapa/satelite-es-an.mbtiles", fuente["url"]!!.jsonPrimitive.content)
        assertEquals(8, fuente["minzoom"]!!.jsonPrimitive.int)
        assertEquals(14, fuente["maxzoom"]!!.jsonPrimitive.int)
        assertEquals(16, fuentes(resultado)["pnoa-es-ct"]!!.jsonObject["maxzoom"]!!.jsonPrimitive.int)
        assertEquals("PNOA", fuente["attribution"]!!.jsonPrimitive.content)
        assertTrue("pnoa" in fuentes(resultado))
    }

    @Test
    fun `las capas de las comunidades van debajo de las de Mallorca y encima de nada mas`() {
        val resultado = EstiloSateliteRegiones.conRegiones(estilo, listOf(andalucia, cataluna))

        assertEquals(
            listOf("pnoa-es-an", "pnoa-es-ct", "pnoa", "pnoa-z17", "pnoa-detalle", "etiquetas"),
            ids(resultado),
        )
    }

    @Test
    fun `sin la foto de Mallorca la capa entra tras el fondo y antes de las etiquetas`() {
        val resultado = EstiloSateliteRegiones.conRegiones(sinMallorca, listOf(andalucia))

        assertEquals(listOf("fondo", "pnoa-es-an", "etiquetas"), ids(resultado))
        val fuente = fuentes(resultado)["pnoa-es-an"]!!.jsonObject
        assertFalse("sin pnoa no hay atribución que copiar", "attribution" in fuente)
    }

    @Test
    fun `sin la foto de Mallorca instalada se quitan sus fuentes y capas`() {
        val resultado = EstiloSateliteRegiones.sinPnoaDeMallorca(estilo)

        assertEquals(listOf("protomaps"), fuentes(resultado).keys.toList())
        assertEquals(listOf("etiquetas"), ids(resultado))
    }

    @Test
    fun `quitar la foto de Mallorca y anadir comunidades deja un estilo valido sin salir de la carpeta`() {
        val sinFoto = EstiloSateliteRegiones.sinPnoaDeMallorca(estilo)
        val conRegion = EstiloSateliteRegiones.conRegiones(sinFoto, listOf(andalucia))
        val resultado = conRegion.replace("{{DIR}}", "file:///data/files/mapa")

        assertEquals(listOf("pnoa-es-an", "etiquetas"), ids(resultado))
        assertTrue(ValidadorEstilo.esValido(resultado, "file:///data/files/mapa"))
    }

    @Test
    fun `una ruta fuera de la carpeta del mapa no pasa el validador`() {
        val fuera = SateliteDeRegion("es-an", "/otra/carpeta/satelite-es-an.mbtiles", 14)
        val conRegion = EstiloSateliteRegiones.conRegiones(estilo, listOf(fuera))
        val resultado = conRegion.replace("{{DIR}}", "file:///data/files/mapa")

        assertFalse(ValidadorEstilo.esValido(resultado, "file:///data/files/mapa"))
    }

    @Test
    fun `repetir la operacion no duplica nada`() {
        val una = EstiloSateliteRegiones.conRegiones(estilo, listOf(andalucia))

        assertEquals(una, EstiloSateliteRegiones.conRegiones(una, listOf(andalucia)))
    }

    @Test
    fun `sin comunidades o con un json ilegible el estilo queda como estaba`() {
        assertEquals(estilo, EstiloSateliteRegiones.conRegiones(estilo, emptyList()))
        assertEquals("no es json", EstiloSateliteRegiones.conRegiones("no es json", listOf(andalucia)))
        assertEquals("no es json", EstiloSateliteRegiones.sinPnoaDeMallorca("no es json"))
        val sinFuentes = """{"version":8,"layers":[]}"""
        assertEquals(sinFuentes, EstiloSateliteRegiones.conRegiones(sinFuentes, listOf(andalucia)))
    }
}
