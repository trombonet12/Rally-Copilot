package app.trombito.rallycopilot.data.region

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.region.Region
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class RegionActivaTest {
    @get:Rule val carpeta = TemporaryFolder()

    private val mapa get() = carpeta.root
    private val sha = "ab".repeat(32)
    private var escrituras = 1

    private fun escribir(
        nombre: String,
        texto: String = "x",
    ): File =
        File(mapa, nombre).also {
            it.writeText(texto)
            it.setLastModified(it.lastModified() + escrituras++ * 5_000)
        }

    private fun regiones(
        id: String = "es-ib",
        bbox: String = "[1.1,38.6,4.4,40.1]",
        archivos: String = "",
    ) = """{"v":1,"regiones":[{"id":"$id","nombre":"Illes Balears","bbox":$bbox,"archivos":[$archivos]}]}"""

    @Test
    fun `sin regiones json la region es Baleares con el recuadro de Mallorca de siempre`() {
        val activa = RegionActiva(mapa)
        assertEquals(Region.ES_IB_MALLORCA, activa.region())
        assertNull(ManifestRegiones(File(mapa, ManifestRegiones.NOMBRE)).indice())
    }

    @Test
    fun `sin ningun archivo el de Mallorca de siempre es el candidato`() {
        assertEquals(File(mapa, "vias-mallorca.tsv.gz"), RegionActiva(mapa).archivo("vias", "tsv.gz"))
        assertEquals(File(mapa, "pk-mallorca.tsv"), RegionActiva(mapa).archivo("pk", "tsv"))
        assertEquals(File(mapa, "valhalla-mallorca.tar"), RegionActiva(mapa).archivo("valhalla", "tar"))
        assertEquals(File(mapa, "busqueda-mallorca.sqlite"), RegionActiva(mapa).archivo("busqueda", "sqlite"))
    }

    @Test
    fun `los datos de Mallorca ya descargados se siguen usando sin redescargar`() {
        val legado = escribir("vias-mallorca.tsv.gz")
        assertEquals(legado, RegionActiva(mapa).archivo("vias", "tsv.gz"))
        // También con regiones.json instalado, mientras no haya archivos de la región nueva.
        escribir(ManifestRegiones.NOMBRE, regiones())
        assertEquals(legado, RegionActiva(mapa).archivo("vias", "tsv.gz"))
    }

    @Test
    fun `el archivo con nombre de region manda sobre el de Mallorca`() {
        escribir("vias-mallorca.tsv.gz")
        val nuevo = escribir("vias-es-ib.tsv.gz")
        assertEquals(nuevo, RegionActiva(mapa).archivo("vias", "tsv.gz"))
    }

    @Test
    fun `el nombre que lista regiones json manda sobre los demas`() {
        escribir("vias-mallorca.tsv.gz")
        escribir("vias-es-ib.tsv.gz")
        val listado = escribir("vias-es-ib-v2.tsv.gz")
        val archivos = """{"id":"vias","nombre":"vias-es-ib-v2.tsv.gz","bytes":10,"sha256":"$sha"}"""
        escribir(ManifestRegiones.NOMBRE, regiones(archivos = archivos))
        assertEquals(listado, RegionActiva(mapa).archivo("vias", "tsv.gz"))
    }

    @Test
    fun `la region sale de regiones json cuando esta instalado`() {
        escribir(ManifestRegiones.NOMBRE, regiones())
        val region = RegionActiva(mapa).region()
        assertEquals("es-ib", region.id)
        assertEquals(1.1, region.bbox.oeste, 0.0)
        assertEquals(40.1, region.bbox.norte, 0.0)
    }

    @Test
    fun `la region del indice tiene la capital de su comunidad como origen del PK`() {
        escribir(ManifestRegiones.NOMBRE, regiones())
        assertEquals(PuntoGeo(39.5696, 2.6502), RegionActiva(mapa).region().origenPk)
        // Una región que la tabla no conoce usa el centro de su recuadro, como antes.
        escribir(ManifestRegiones.NOMBRE, regiones(id = "es-xx", bbox = "[0.0,40.0,2.0,42.0]"))
        assertNull(CapitalesRegion.de("es-xx"))
    }

    @Test
    fun `un regiones json roto o sin Baleares deja la region de reserva`() {
        val activa = RegionActiva(mapa)
        escribir(ManifestRegiones.NOMBRE, "no es json")
        assertEquals(Region.ES_IB_MALLORCA, activa.region())
        escribir(ManifestRegiones.NOMBRE, regiones(id = "es-an", bbox = "[-7.6,36.0,-1.6,38.7]"))
        assertEquals(Region.ES_IB_MALLORCA, activa.region())
    }

    @Test
    fun `se relee regiones json cuando cambia y se olvida si desaparece`() {
        val activa = RegionActiva(mapa)
        val f = escribir(ManifestRegiones.NOMBRE, regiones(bbox = "[1.1,38.6,4.4,40.1]"))
        assertEquals(40.1, activa.region().bbox.norte, 0.0)
        escribir(ManifestRegiones.NOMBRE, regiones(bbox = "[1.1,38.6,4.4,40.3]"))
        assertEquals(40.3, activa.region().bbox.norte, 0.0)
        f.delete()
        assertEquals(Region.ES_IB_MALLORCA, activa.region())
        assertNotNull(activa.archivo("vias", "tsv.gz"))
    }
}
