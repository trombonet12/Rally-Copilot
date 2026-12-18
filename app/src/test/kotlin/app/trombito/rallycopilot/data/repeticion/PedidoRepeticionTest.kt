package app.trombito.rallycopilot.data.repeticion

import androidx.work.Data
import app.trombito.rallycopilot.motor.repeticion.DuracionVideo
import app.trombito.rallycopilot.motor.repeticion.FormatoVideo
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import app.trombito.rallycopilot.motor.repeticion.ZonaPrivada
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class PedidoRepeticionTest {
    @get:Rule val carpeta = TemporaryFolder()

    private val zona = ZonaPrivada(39.6953, 3.0176, 250.0, desfaseEsteM = 31.5, desfaseNorteM = -62.25)

    private val opciones =
        OpcionesRepeticion(
            formato = FormatoVideo.LOS_DOS,
            duracion = DuracionVideo.LARGA_120,
            fps = 24,
            recorteInicioM = 120.5,
            recorteFinM = 80.0,
            zonasPrivadas = listOf(zona, ZonaPrivada(39.5, 2.9, 100.0)),
            mostrarVelocidad = false,
            exageracionVertical = 1.4,
            intensidadOrbitas = 0.5,
            intensidadDestacados = 2.0,
            musicaId = "pista_3",
            logo = false,
            vozCopiloto = false,
        )

    @Test
    fun `el JSON ida y vuelta conserva opciones y zonas privadas con su desfase secreto`() {
        val pedido = PedidoRepeticion(idRecorrido = 42L, opciones = opciones, permitirDatosMoviles = true)

        val leido = PedidoRepeticion.deJson(pedido.aJson())

        assertEquals(pedido, leido)
        assertEquals(zona, leido?.opciones?.zonasPrivadas?.first())
    }

    @Test
    fun `las opciones por defecto tambien sobreviven`() {
        val pedido = PedidoRepeticion(7L, OpcionesRepeticion(), permitirDatosMoviles = false)

        assertEquals(pedido, PedidoRepeticion.deJson(pedido.aJson()))
    }

    @Test
    fun `un JSON dañado o con opciones invalidas da null`() {
        assertNull(PedidoRepeticion.deJson("esto no es json"))
        assertNull(PedidoRepeticion.deJson("""{"idRecorrido":1,"opciones":{"fps":5}}"""))
        assertNull(PedidoRepeticion.deJson("""{"version":99,"idRecorrido":1,"opciones":{}}"""))
    }

    @Test
    fun `un pedido pequeño viaja dentro de los datos y no crea archivos`() {
        val directorio = File(carpeta.root, "pedidos")
        val pedido = PedidoRepeticion(1L, opciones, true)

        val datos = pedido.aDatos(directorio)

        assertNotNull(datos.getString(PedidoRepeticion.CLAVE_JSON))
        assertNull(datos.getString(PedidoRepeticion.CLAVE_ARCHIVO))
        assertFalse(directorio.exists())
        assertEquals(pedido, PedidoRepeticion.deDatos(datos))
    }

    @Test
    fun `un pedido grande va a un archivo que se lee y se borra`() {
        val directorio = File(carpeta.root, "pedidos")
        val muchasZonas = List(400) { ZonaPrivada(39.0 + it / 1000.0, 3.0, 100.0 + it, 1.5, -2.5) }
        val pedido = PedidoRepeticion(9L, opciones.copy(zonasPrivadas = muchasZonas), false)
        assertTrue(pedido.aJson().toByteArray().size > PedidoRepeticion.LIMITE_JSON_BYTES)

        val datos = pedido.aDatos(directorio)

        val ruta = datos.getString(PedidoRepeticion.CLAVE_ARCHIVO)
        assertNotNull(ruta)
        assertNull(datos.getString(PedidoRepeticion.CLAVE_JSON))
        assertTrue(File(ruta!!).isFile)
        assertEquals(directorio.absolutePath, File(ruta).parentFile?.absolutePath)
        assertEquals(pedido, PedidoRepeticion.deDatos(datos))

        PedidoRepeticion.borrarArchivo(datos)
        assertFalse(File(ruta).exists())
        assertNull("Sin archivo no hay pedido", PedidoRepeticion.deDatos(datos))
    }

    @Test
    fun `sin datos de pedido da null`() {
        assertNull(PedidoRepeticion.deDatos(Data.EMPTY))
    }

    @Test
    fun `limpiarAntiguos borra solo los pedidos viejos`() {
        val directorio = carpeta.newFolder("huerfanos")
        val viejo = File(directorio, "viejo.json").apply { writeText("{}") }
        val nuevo = File(directorio, "nuevo.json").apply { writeText("{}") }
        viejo.setLastModified(1_000L)
        nuevo.setLastModified(10_000_000L)

        PedidoRepeticion.limpiarAntiguos(directorio, ahoraMs = 10_001_000L, antiguedadMs = 5_000_000L)

        assertFalse(viejo.exists())
        assertTrue(nuevo.exists())
    }
}
