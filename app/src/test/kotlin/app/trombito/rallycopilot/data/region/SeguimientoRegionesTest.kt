package app.trombito.rallycopilot.data.region

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.region.Polilinea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Región activa por posición y aviso de regiones sin descargar (por posición y por ruta). */
@RunWith(RobolectricTestRunner::class)
class SeguimientoRegionesTest {
    @get:Rule val carpeta = TemporaryFolder()

    private val mapa get() = carpeta.root
    private lateinit var activa: RegionActiva
    private lateinit var seguimiento: SeguimientoRegiones

    private val palma = PuntoGeo(39.57, 2.65)
    private val barcelona = PuntoGeo(41.38, 2.17)
    private val sevilla = PuntoGeo(37.40, -5.99)

    @Suppress("LongParameterList") // fixture de prueba: cada parámetro tiene su valor por defecto
    private fun region(
        id: String,
        nombre: String,
        sur: Double,
        oeste: Double,
        norte: Double,
        este: Double,
    ): String {
        val contorno =
            Polilinea.codificar(
                listOf(PuntoGeo(sur, oeste), PuntoGeo(norte, oeste), PuntoGeo(norte, este), PuntoGeo(sur, este)),
            )
        return """{"id":"$id","nombre":"$nombre","bbox":[$oeste,$sur,$este,$norte],"contorno":"$contorno"}"""
    }

    private fun escribirIndice() {
        val regiones =
            listOf(
                region("es-ib", "Illes Balears", 38.6, 1.1, 40.1, 4.4),
                region("es-ct", "Cataluña", 40.5, 0.1, 42.9, 3.3),
                region("es-an", "Andalucía", 36.0, -7.6, 38.7, -1.6),
            )
        File(mapa, ManifestRegiones.NOMBRE).writeText("""{"v":1,"regiones":[${regiones.joinToString(",")}]}""")
    }

    private fun instalar(vararg ids: String) {
        val registro = RegistroRegiones(File(mapa, RegistroRegiones.NOMBRE))
        val actuales = registro.leer().toMutableMap()
        ids.forEach { actuales[it] = RegionRegistrada(emptyList(), 1L) }
        registro.guardar(actuales)
    }

    private fun ruta(
        desde: PuntoGeo,
        hasta: PuntoGeo,
        n: Int = 100,
    ) = (0..n).map { i ->
        PuntoGeo(desde.lat + (hasta.lat - desde.lat) * i / n, desde.lon + (hasta.lon - desde.lon) * i / n)
    }

    @Before
    fun preparar() {
        escribirIndice()
        instalar("es-ib", "es-ct")
        activa = RegionActiva(mapa)
        seguimiento = SeguimientoRegiones(activa)
    }

    @Test
    fun `la region instalada que contiene la posicion sale del contorno`() {
        assertEquals("es-ib", activa.regionEn(palma)?.id)
        assertEquals("es-ct", activa.regionEn(barcelona)?.id)
        assertNull("Andalucía no está instalada", activa.regionEn(sevilla))
        assertNull("el mar no es de nadie", activa.regionEn(PuntoGeo(39.0, 6.0)))
        assertEquals(listOf("es-ib", "es-ct"), activa.instaladas().map { it.id })
    }

    @Test
    fun `la region activa sigue a la posicion y avisa una vez al entrar en una no instalada`() {
        seguimiento.alPosicion(palma)
        assertEquals("es-ib", seguimiento.regionActiva.value?.id)
        assertNull(seguimiento.aviso.value)

        seguimiento.alPosicion(sevilla)
        assertNull(seguimiento.regionActiva.value)
        assertEquals(
            AvisoRegion(listOf(RegionAvisada("es-an", "Andalucía")), deRuta = false),
            seguimiento.aviso.value,
        )

        seguimiento.descartarAviso()
        seguimiento.alPosicion(PuntoGeo(sevilla.lat + 0.05, sevilla.lon))
        assertNull("no se repite mientras siga en la misma región", seguimiento.aviso.value)

        seguimiento.alPosicion(barcelona)
        assertEquals("es-ct", seguimiento.regionActiva.value?.id)
        seguimiento.alPosicion(sevilla)
        assertEquals(
            "es-an",
            seguimiento.aviso.value
                ?.regiones
                ?.single()
                ?.id,
        )
    }

    @Test
    fun `una posicion cercana a la ultima evaluada no se reevalua hasta refrescar`() {
        seguimiento.alPosicion(palma)
        assertEquals("es-ib", seguimiento.regionActiva.value?.id)

        // Se borra es-ib del registro: a 100 m de la última evaluación no se mira otra vez.
        val soloCataluna = mapOf("es-ct" to RegionRegistrada(emptyList(), 1L))
        RegistroRegiones(File(mapa, RegistroRegiones.NOMBRE)).guardar(soloCataluna)
        seguimiento.alPosicion(PuntoGeo(palma.lat, palma.lon + 0.001))
        assertEquals("es-ib", seguimiento.regionActiva.value?.id)

        seguimiento.refrescar()
        assertNull(seguimiento.regionActiva.value)
        assertEquals(
            "es-ib",
            seguimiento.aviso.value
                ?.regiones
                ?.single()
                ?.id,
        )
    }

    @Test
    fun `una ruta que atraviesa solo regiones instaladas no avisa y las lista en orden`() {
        seguimiento.alRuta(ruta(palma, barcelona))

        assertEquals(listOf("es-ib", "es-ct"), seguimiento.regionesDeRuta.value.map { it.id })
        assertNull(seguimiento.aviso.value)
    }

    @Test
    fun `una ruta que pasa por una region no instalada avisa de ella`() {
        seguimiento.alRuta(ruta(palma, sevilla))

        assertEquals(listOf("es-ib"), seguimiento.regionesDeRuta.value.map { it.id })
        assertEquals(
            AvisoRegion(listOf(RegionAvisada("es-an", "Andalucía")), deRuta = true),
            seguimiento.aviso.value,
        )

        seguimiento.descartarAviso()
        assertNull(seguimiento.aviso.value)

        seguimiento.alRuta(ruta(palma, sevilla))
        assertEquals(
            "una ruta nueva vuelve a avisar",
            "es-an",
            seguimiento.aviso.value
                ?.regiones
                ?.single()
                ?.id,
        )

        seguimiento.sinRuta()
        assertNull(seguimiento.aviso.value)
        assertTrue(seguimiento.regionesDeRuta.value.isEmpty())
    }

    @Test
    fun `al instalar la region que faltaba el aviso desaparece y pasa a ser la activa`() {
        seguimiento.alPosicion(sevilla)
        seguimiento.alRuta(ruta(palma, sevilla))
        assertEquals(true, seguimiento.aviso.value?.deRuta)

        instalar("es-an")
        seguimiento.refrescar()

        assertNull(seguimiento.aviso.value)
        assertEquals("es-an", seguimiento.regionActiva.value?.id)
        assertEquals(listOf("es-ib", "es-an"), seguimiento.regionesDeRuta.value.map { it.id })
    }

    @Test
    fun `sin regiones json solo hay region activa si hay datos de Mallorca y nunca avisos`() {
        File(mapa, ManifestRegiones.NOMBRE).delete()
        File(mapa, RegistroRegiones.NOMBRE).delete()
        val nuevo = SeguimientoRegiones(RegionActiva(mapa))

        nuevo.alPosicion(palma)
        assertNull(nuevo.regionActiva.value)

        File(mapa, "vias-mallorca.tsv.gz").writeBytes(ByteArray(10))
        val conDatos = SeguimientoRegiones(RegionActiva(mapa))
        conDatos.alPosicion(palma)
        assertEquals("es-ib", conDatos.regionActiva.value?.id)
        conDatos.alPosicion(sevilla)
        assertNull(conDatos.regionActiva.value)
        assertNull(conDatos.aviso.value)
        conDatos.alRuta(ruta(palma, sevilla))
        assertNull(conDatos.aviso.value)
    }
}
