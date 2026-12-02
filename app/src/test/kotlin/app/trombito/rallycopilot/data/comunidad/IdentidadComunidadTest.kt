package app.trombito.rallycopilot.data.comunidad

import app.trombito.rallycopilot.data.copia.DatosIdentidadCopia
import app.trombito.rallycopilot.motor.comunidad.Base64Url
import app.trombito.rallycopilot.motor.comunidad.FirmanteSoftware
import app.trombito.rallycopilot.motor.comunidad.PaletaMiembros
import app.trombito.rallycopilot.motor.comunidad.Verificador
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** El par de claves del móvil: archivo cifrado, restauración desde la copia y datos de identidad. */
@RunWith(RobolectricTestRunner::class)
class IdentidadComunidadTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    private fun archivo() = File(carpeta.root, "comunidad/identidad.bin")

    private fun almacen(cifrador: CifradorLocal = CifradorEnMemoria()) = AlmacenIdentidadArchivo(archivo(), cifrador)

    @Test
    fun `el par guardado se lee igual y la clave privada no esta en claro en el archivo`() {
        val almacen = almacen()
        val firmante = FirmanteSoftware.generar()

        almacen.guardar(firmante)
        val leido = almacen.leer()

        assertNotNull(leido)
        assertArrayEquals(firmante.clavePublicaSpki(), leido!!.clavePublicaSpki())
        val firma = leido.firmar("hola".toByteArray())
        assertTrue(Verificador.verificar(firmante.clavePublicaSpki(), "hola".toByteArray(), firma))
        val bytes = archivo().readBytes()
        assertFalse(contiene(bytes, firmante.clavePrivadaPkcs8()))
        assertFalse(contiene(bytes, firmante.clavePublicaSpki()))
    }

    @Test
    fun `sin archivo, con el archivo alterado o con otra clave local no hay identidad`() {
        val almacen = almacen()
        assertNull(almacen.leer())

        almacen.guardar(FirmanteSoftware.generar())
        assertNotNull(almacen.leer())
        assertNull(almacen(CifradorEnMemoria(ByteArray(32) { 7 })).leer())

        val bytes = archivo().readBytes()
        bytes[bytes.size / 2] = (bytes[bytes.size / 2] + 1).toByte()
        archivo().writeBytes(bytes)
        assertNull(almacen.leer())

        almacen.borrar()
        assertFalse(archivo().exists())
    }

    @Test
    fun `la identidad pone seudonimo saneado y color de la paleta o el del autor`() {
        val ajustes = AjustesComunidadMemoria()
        val gestor = GestorIdentidad(AlmacenIdentidadMemoria(), ajustes)
        assertNull(gestor.identidad())

        val inicial = gestor.cambiar("  Joan\u0000   López  ", PaletaMiembros.colores[3])
        assertEquals("Joan López", inicial.seudonimo)
        assertEquals(PaletaMiembros.colores[3], inicial.color)

        val ajeno = gestor.cambiar("", 0x12345678)
        assertEquals("Piloto", ajeno.seudonimo)
        assertEquals(PaletaMiembros.colorDe(ajeno.autor), ajeno.color)
        assertEquals(ajeno, gestor.identidad())
        // El par no cambia al cambiar el seudónimo.
        assertEquals(inicial.autor, ajeno.autor)
    }

    @Test
    fun `restaurar desde una copia deja la misma identidad en otro movil`() {
        val origen = GestorIdentidad(AlmacenIdentidadMemoria(), AjustesComunidadMemoria())
        val yo = origen.cambiar("Joan", PaletaMiembros.colores[1])
        val datos = origen.paraCopia()!!
        assertEquals("DatosIdentidadCopia(Joan)", datos.toString()) // sin la clave en el texto

        val ajustes = AjustesComunidadMemoria()
        val destino = GestorIdentidad(AlmacenIdentidadMemoria(), ajustes)
        destino.restaurar(datos)

        assertEquals(yo, destino.identidad())
        assertTrue(ajustes.normasAceptadas)
        val firma = destino.firmante()!!.firmar("x".toByteArray())
        assertTrue(Verificador.verificar(yo.clavePublicaSpki(), "x".toByteArray(), firma))
    }

    @Test
    fun `restaurar claves que no son pareja no toca nada`() {
        val ajustes = AjustesComunidadMemoria()
        val almacen = AlmacenIdentidadMemoria()
        val gestor = GestorIdentidad(almacen, ajustes)
        val uno = FirmanteSoftware.generar()
        val otro = FirmanteSoftware.generar()
        val mezcla =
            DatosIdentidadCopia(
                clavePublica = Base64Url.codificar(uno.clavePublicaSpki()),
                clavePrivada = Base64Url.codificar(otro.clavePrivadaPkcs8()),
                seudonimo = "X",
                color = PaletaMiembros.colores[0],
            )

        try {
            gestor.restaurar(mezcla)
            fail("las claves no forman pareja")
        } catch (e: IllegalArgumentException) {
            assertNotNull(e.message)
        }
        assertNull(almacen.guardado)
        assertFalse(ajustes.normasAceptadas)
    }

    private fun contiene(
        pajar: ByteArray,
        aguja: ByteArray,
    ): Boolean = (0..pajar.size - aguja.size).any { i -> aguja.indices.all { pajar[i + it] == aguja[it] } }
}
