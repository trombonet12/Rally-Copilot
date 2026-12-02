package app.trombito.rallycopilot.ui.comunidad

import android.graphics.Color
import app.trombito.rallycopilot.motor.comunidad.Invitacion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CodigoQrTest {
    private val enlace = EjemploComunidad.invitacion(nombre = "Los de Sóller").enlace()

    /** El QR como la luminancia de una cámara: cada módulo son [escala] píxeles y cada fila [relleno] bytes extra. */
    private fun luminancia(
        matriz: MatrizQr,
        escala: Int,
        relleno: Int,
    ): Triple<ByteArray, Int, Int> {
        val ancho = matriz.lado * escala
        val anchoDatos = ancho + relleno
        val datos = ByteArray(anchoDatos * ancho) { 0x7F }
        for (y in 0 until ancho) {
            for (x in 0 until ancho) {
                val oscuro = matriz.oscuro(x / escala, y / escala)
                datos[y * anchoDatos + x] = if (oscuro) 0 else 0xFF.toByte()
            }
        }
        return Triple(datos, anchoDatos, ancho)
    }

    @Test
    fun `la matriz es cuadrada, con margen blanco y marcas de esquina`() {
        val matriz = GeneradorQr.matriz(enlace)
        assertTrue(matriz.lado > 21)
        // El margen de 2 módulos es blanco por los cuatro lados.
        for (i in 0 until matriz.lado) {
            assertTrue(!matriz.oscuro(i, 0) && !matriz.oscuro(0, i) && !matriz.oscuro(i, matriz.lado - 1))
        }
        // La marca de esquina arriba a la izquierda empieza justo después del margen.
        assertTrue(matriz.oscuro(2, 2))
    }

    @Test
    fun `lo generado se lee de vuelta, con y sin relleno por fila`() {
        val matriz = GeneradorQr.matriz(enlace)
        listOf(0, 8).forEach { relleno ->
            val (datos, anchoDatos, ancho) = luminancia(matriz, escala = 6, relleno = relleno)
            assertEquals(enlace, LectorQr.decodificar(datos, anchoDatos, ancho, ancho))
        }
    }

    @Test
    fun `lo leido es una invitacion utilizable`() {
        val matriz = GeneradorQr.matriz(enlace)
        val (datos, anchoDatos, ancho) = luminancia(matriz, escala = 5, relleno = 0)
        val texto = checkNotNull(LectorQr.decodificar(datos, anchoDatos, ancho, ancho))
        assertEquals("Los de Sóller", Invitacion.decodificar(texto).nombre)
    }

    @Test
    fun `una imagen sin codigo no da nada`() {
        val datos = ByteArray(200 * 200) { 0x80.toByte() }
        assertNull(LectorQr.decodificar(datos, 200, 200))
    }

    @Test
    fun `el bitmap tiene un pixel por modulo en negro y blanco`() {
        val matriz = GeneradorQr.matriz(enlace)
        val bitmap = matriz.comoBitmap()
        assertEquals(matriz.lado, bitmap.width)
        assertEquals(matriz.lado, bitmap.height)
        assertEquals(Color.WHITE, bitmap.getPixel(0, 0))
        assertEquals(Color.BLACK, bitmap.getPixel(2, 2))
    }

    @Test
    fun `un texto demasiado largo para un QR no revienta la pantalla`() {
        assertNull(matrizQrONula("x".repeat(10_000)))
        assertNotNull(matrizQrONula(enlace))
    }
}
