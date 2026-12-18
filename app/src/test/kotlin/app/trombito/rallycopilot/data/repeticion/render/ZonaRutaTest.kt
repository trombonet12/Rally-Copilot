package app.trombito.rallycopilot.data.repeticion.render

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.vias.SentidoUnico
import app.trombito.rallycopilot.motor.vias.Via
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.GZIPOutputStream

/** El vídeo solo carga las vías que toca la ruta (la región entera agotaba el montón de 192 MB del emulador). */
class ZonaRutaTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    private val ruta = listOf(PuntoGeo(39.60, 2.90), PuntoGeo(39.60, 2.95), PuntoGeo(39.62, 3.00))

    private fun via(
        id: Long,
        vararg puntos: PuntoGeo,
    ) = Via(id, "secondary", null, null, null, SentidoUnico.NO, null, null, puntos.toList())

    @Test
    fun `una via sobre la ruta o a 100 m de ella toca la zona`() {
        val zona = ZonaRuta(ruta)
        assertTrue(zona.toca(via(1, PuntoGeo(39.60, 2.91), PuntoGeo(39.60, 2.92))))
        assertTrue(zona.toca(via(2, PuntoGeo(39.601, 2.93), PuntoGeo(39.601, 2.931))))
    }

    @Test
    fun `una via a varios kilometros no toca la zona`() {
        val zona = ZonaRuta(ruta)
        assertFalse(zona.toca(via(3, PuntoGeo(39.80, 3.30), PuntoGeo(39.81, 3.31))))
        assertFalse(zona.toca(via(4, PuntoGeo(39.55, 2.90), PuntoGeo(39.55, 2.95))))
    }

    @Test
    fun `una via larga con solo dos nodos que cruza la ruta toca la zona`() {
        val zona = ZonaRuta(ruta)
        // Cruza la ruta de sur a norte con sus dos únicos nodos a unos 6 km de ella.
        assertTrue(zona.toca(via(5, PuntoGeo(39.55, 2.92), PuntoGeo(39.65, 2.92))))
    }

    @Test
    fun `una ruta con tramos largos entre puntos cubre todo su recorrido`() {
        val zona = ZonaRuta(listOf(PuntoGeo(39.60, 2.80), PuntoGeo(39.60, 3.00)))
        assertTrue(zona.toca(via(6, PuntoGeo(39.60, 2.90), PuntoGeo(39.60, 2.9001))))
    }

    private fun gz(
        nombre: String,
        vararg lineas: String,
    ) {
        GZIPOutputStream(File(carpeta.root, nombre).outputStream()).bufferedWriter().use { w ->
            lineas.forEach { w.write(it + "\n") }
        }
    }

    private fun lineaVia(
        id: Long,
        lat: Int,
        lon: Int,
    ) = listOf(id, "secondary", "", "", "", "", "", "", "$lat,$lon;$lat,${lon + 10_000}").joinToString("\t")

    @Test
    fun `cargar solo usa las vias y los perfiles de la zona de la ruta`() {
        gz(
            "vias-mallorca.tsv.gz",
            "#vias-mallorca v1",
            lineaVia(10, 39_600_000, 2_900_000),
            lineaVia(11, 39_900_000, 3_400_000),
        )
        gz(
            "vias-notas-mallorca.tsv.gz",
            "#vias-notas v1",
            "P\t10\t5\t1000,0,0,0,0,0,0,0,0,0,0,0",
            "P\t11\t5\t3000,0,0,0,0,0,0,0,0,0,0,0",
        )
        val rutaCorta = listOf(PuntoGeo(39.60, 2.9000), PuntoGeo(39.60, 2.9100))
        val perfil = PerfilRutaVia.cargar(carpeta.root, rutaCorta)
        assertNotNull(perfil)
        // La vía de 100 m de altura es la de la ruta; la de 300 m queda lejos y ni se lee.
        assertEquals(100.0, perfil!!.alturaEn(0.0)!!, 1.0)
    }

    @Test
    fun `sin ninguna via cerca de la ruta no hay perfil`() {
        gz("vias-mallorca.tsv.gz", "#vias-mallorca v1", lineaVia(11, 39_900_000, 3_400_000))
        gz("vias-notas-mallorca.tsv.gz", "#vias-notas v1", "P\t11\t5\t3000,0,0,0,0")
        val rutaCorta = listOf(PuntoGeo(39.60, 2.9000), PuntoGeo(39.60, 2.9100))
        assertNull(PerfilRutaVia.cargar(carpeta.root, rutaCorta))
    }
}
