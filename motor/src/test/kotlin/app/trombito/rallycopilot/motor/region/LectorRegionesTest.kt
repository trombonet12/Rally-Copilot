package app.trombito.rallycopilot.motor.region

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LectorRegionesTest {
    private val sha = "0123456789abcdef".repeat(4)

    private val contorno = Polilinea.codificar(listOf(PuntoGeo(38.6, 1.1), PuntoGeo(40.1, 1.1), PuntoGeo(40.1, 4.4)))

    private fun archivo(
        id: String,
        nombre: String,
        extra: String = "",
    ) = """{"id":"$id","nombre":"$nombre","bytes":1234,"sha256":"$sha"$extra}"""

    private fun regionIb() =
        """{"id":"es-ib","nombre":"Illes Balears","bbox":[1.1,38.6,4.4,40.1],"contorno":"$contorno",""" +
            """"archivos":[${archivo("vias", "vias-es-ib.tsv.gz")},""" +
            """${archivo("relieve", "relieve-es-ib.pmtiles", ",\"opcional\":true")}]}"""

    private fun json(
        version: Int = 1,
        regiones: String = regionIb(),
    ) = """{"v":$version,"base":{"archivos":[${archivo("mapa-base", "mapa-es-base.pmtiles")}]},""" +
        """"regiones":[$regiones]}"""

    @Test
    fun `lee el contrato v1 completo`() {
        val indice = LectorRegiones.leer(json())
        assertEquals(listOf("mapa-base"), indice.base.map { it.id })
        val ib = checkNotNull(indice.region("es-ib"))
        assertEquals("Illes Balears", ib.nombre)
        assertEquals(1.1, ib.bbox.oeste, 0.0)
        assertEquals(38.6, ib.bbox.sur, 0.0)
        assertEquals(4.4, ib.bbox.este, 0.0)
        assertEquals(40.1, ib.bbox.norte, 0.0)
        assertEquals(3, ib.contorno.size)
        assertEquals("vias-es-ib.tsv.gz", ib.archivo("vias")?.nombre)
        assertFalse(ib.archivo("vias")!!.opcional)
        assertTrue(ib.archivo("relieve")!!.opcional)
        assertNull(indice.region("es-an"))
    }

    @Test
    fun `el contorno es opcional y se ignoran campos desconocidos`() {
        val texto =
            """{"v":1,"nuevo":true,"regiones":""" +
                """[{"id":"es-an","nombre":"Andalucia","bbox":[-7.6,36.0,-1.6,38.7],"x":1}]}"""
        val indice = LectorRegiones.leer(texto)
        assertTrue(indice.base.isEmpty())
        assertNotNull(indice.region("es-an"))
        assertTrue(indice.region("es-an")!!.contorno.isEmpty())
    }

    @Test
    fun `rechaza version desconocida json roto e ids repetidos`() {
        assertThrows(RegionesInvalidas::class.java) { LectorRegiones.leer(json(version = 2)) }
        assertThrows(RegionesInvalidas::class.java) { LectorRegiones.leer("no es json") }
        val repetidas =
            """{"id":"es-ib","nombre":"A","bbox":[1,38,4,40]},{"id":"es-ib","nombre":"B","bbox":[1,38,4,40]}"""
        assertThrows(RegionesInvalidas::class.java) { LectorRegiones.leer(json(regiones = repetidas)) }
    }

    private fun region(
        id: String = "es-ib",
        bbox: String = "[1,38,4,40]",
        contorno: String = "",
        archivos: String = "",
    ) = """{"id":"$id","nombre":"X","bbox":$bbox,"contorno":"$contorno","archivos":[$archivos]}"""

    @Test
    fun `rechaza ids bbox contornos y archivos no fiables`() {
        listOf(
            region(id = "Illes"),
            region(bbox = "[1,38,4]"),
            region(bbox = "[4,38,1,40]"),
            region(contorno = "\\u0001"),
            region(archivos = archivo("vias", "../vias.tsv.gz")),
            region(archivos = archivo("vias", "A B.tsv")),
            region(archivos = """{"id":"vias","nombre":"v.tsv","bytes":0,"sha256":"$sha"}"""),
            region(archivos = """{"id":"vias","nombre":"v.tsv","bytes":5,"sha256":"zz"}"""),
            region(archivos = archivo("vias", "a.tsv") + "," + archivo("vias", "b.tsv")),
        ).forEach { r ->
            assertThrows(r, RegionesInvalidas::class.java) { LectorRegiones.leer(json(regiones = r)) }
        }
    }
}
