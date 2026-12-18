package app.trombito.rallycopilot.data.region

import app.trombito.rallycopilot.motor.region.NivelSatelite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SateliteRegionArchivosTest {
    @get:Rule val carpeta = TemporaryFolder()

    private fun mapa(): File = carpeta.newFolder("mapa")

    @Test
    fun `sin archivo o sin nivel anotado no hay satelite instalado`() {
        val dir = mapa()
        assertEquals(NivelSatelite.NINGUNO, SateliteRegionArchivos.nivelInstalado(dir, "es-an"))

        SateliteRegionArchivos.mbtiles(dir, "es-an").writeBytes(ByteArray(10))
        val nivel = SateliteRegionArchivos.nivelInstalado(dir, "es-an")
        assertEquals("una descarga a medias no cuenta", NivelSatelite.NINGUNO, nivel)
        assertTrue(SateliteRegionArchivos.instalados(dir).isEmpty())
    }

    @Test
    fun `el nivel anotado con el archivo es el instalado`() {
        val dir = mapa()
        SateliteRegionArchivos.mbtiles(dir, "es-an").writeBytes(ByteArray(10))

        SateliteRegionArchivos.escribirNivel(dir, "es-an", NivelSatelite.GENERAL)
        assertEquals(NivelSatelite.GENERAL, SateliteRegionArchivos.nivelInstalado(dir, "es-an"))

        SateliteRegionArchivos.escribirNivel(dir, "es-an", NivelSatelite.DETALLADO)
        assertEquals(NivelSatelite.DETALLADO, SateliteRegionArchivos.nivelInstalado(dir, "es-an"))
    }

    @Test
    fun `un nivel anotado que no existe o sin el mbtiles no cuenta`() {
        val dir = mapa()
        File(dir, "satelite-es-an.nivel").writeText("MUCHISIMO")
        SateliteRegionArchivos.mbtiles(dir, "es-an").writeBytes(ByteArray(10))
        assertEquals(NivelSatelite.NINGUNO, SateliteRegionArchivos.nivelInstalado(dir, "es-an"))

        File(dir, "satelite-es-ct.nivel").writeText("GENERAL")
        assertEquals(NivelSatelite.NINGUNO, SateliteRegionArchivos.nivelInstalado(dir, "es-ct"))
    }

    @Test
    fun `instalados lista solo las comunidades completas y no el detalle de Mallorca`() {
        val dir = mapa()
        listOf("es-an" to NivelSatelite.GENERAL, "es-ct" to NivelSatelite.DETALLADO).forEach { (id, nivel) ->
            SateliteRegionArchivos.mbtiles(dir, id).writeBytes(ByteArray(10))
            SateliteRegionArchivos.escribirNivel(dir, id, nivel)
        }
        SateliteRegionArchivos.mbtiles(dir, "es-ar").writeBytes(ByteArray(10)) // a medias
        File(dir, "satelite-detalle.mbtiles").writeBytes(ByteArray(10)) // el detalle z18-19 de siempre
        File(dir, "mapa-es-an.pmtiles").writeBytes(ByteArray(10))

        val lista = SateliteRegionArchivos.instalados(dir)

        assertEquals(listOf("es-an", "es-ct"), lista.map { it.id })
        assertEquals(listOf(NivelSatelite.GENERAL, NivelSatelite.DETALLADO), lista.map { it.nivel })
        assertEquals(SateliteRegionArchivos.mbtiles(dir, "es-an"), lista.first().archivo)
    }

    @Test
    fun `borrar quita el mbtiles, su diario y el nivel`() {
        val dir = mapa()
        SateliteRegionArchivos.mbtiles(dir, "es-an").writeBytes(ByteArray(10))
        File(dir, "satelite-es-an.mbtiles-journal").writeBytes(ByteArray(5))
        SateliteRegionArchivos.escribirNivel(dir, "es-an", NivelSatelite.GENERAL)
        assertEquals(15L, SateliteRegionArchivos.bytes(dir, "es-an"))

        SateliteRegionArchivos.borrar(dir, "es-an")

        assertFalse(SateliteRegionArchivos.mbtiles(dir, "es-an").exists())
        assertEquals(0L, SateliteRegionArchivos.bytes(dir, "es-an"))
        assertEquals(emptyList<String>(), dir.list()!!.toList())
    }

    @Test
    fun `borrar una comunidad no toca la de al lado`() {
        val dir = mapa()
        listOf("es-an", "es-ct").forEach {
            SateliteRegionArchivos.mbtiles(dir, it).writeBytes(ByteArray(10))
            SateliteRegionArchivos.escribirNivel(dir, it, NivelSatelite.GENERAL)
        }

        SateliteRegionArchivos.borrar(dir, "es-an")

        assertEquals(listOf("es-ct"), SateliteRegionArchivos.instalados(dir).map { it.id })
    }
}
