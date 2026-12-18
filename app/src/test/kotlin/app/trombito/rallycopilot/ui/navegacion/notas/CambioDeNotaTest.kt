package app.trombito.rallycopilot.ui.navegacion.notas

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Al cambiar de nota: la siguiente pasa a ser la principal (con su texto) y entra la nueva siguiente; sin siguiente, la
 * principal ocupa todo el ancho; sin animaciones el cambio es directo y, si llegan varias notas seguidas, no se pierde
 * ninguna (se salta al estado final).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class CambioDeNotaTest : CarreteNotasBase() {
    private val a = visible(deNota(nota(1, Direccion.IZQUIERDA)), 100.0)
    private val b = visible(deNota(nota(2, Direccion.DERECHA)), 200.0)
    private val c = visible(deNota(nota(3, Direccion.IZQUIERDA)), 300.0)
    private val d = visible(deNota(nota(4, Direccion.DERECHA)), 400.0)
    private val e = visible(deNota(nota(5, Direccion.IZQUIERDA)), 500.0)

    private var estado by mutableStateOf(NotasUiState(listOf(a, b, c)))

    private fun montar(animar: Boolean) {
        estado = NotasUiState(listOf(a, b, c))
        banco.poner { RallyCopilotTheme { CarreteNotas(estado, animar = animar) } }
    }

    private fun terminar() {
        banco.esperar(DURACION_CAMBIO_NOTA_MS + 200L)
        banco.reposo()
    }

    @Test
    fun `la siguiente pasa a ser la principal con su texto y entra la nueva siguiente`() {
        montar(animar = true)
        assertEquals("IZQUIERDA 1", textoFila(0))
        estado = NotasUiState(listOf(b, c, d))
        terminar()
        assertEquals("DERECHA 2", textoFila(0))
        assertEquals("3", textoFila(1))
        assertEquals(1, banco.etiquetas(ETIQUETA_NOTA_PREFIJO + "0").size)
        assertEquals(1, banco.etiquetas(ETIQUETA_NOTA_PREFIJO + "1").size)
        val principal = fila(0).boundsInRoot
        val siguiente = fila(1).boundsInRoot
        assertEquals(PESO_ACTUAL, principal.width / (principal.width + siguiente.width), 0.01f)
        assertTrue(siguiente.left >= principal.right)
    }

    @Test
    fun `sin siguiente la principal ocupa todo el ancho`() {
        montar(animar = true)
        estado = NotasUiState(listOf(b))
        terminar()
        assertEquals("DERECHA 2", textoFila(0))
        assertFalse(banco.hay(ETIQUETA_NOTA_PREFIJO + 1))
        val franja = banco.conEtiqueta(ETIQUETA_FRANJA_NOTAS).boundsInRoot
        assertEquals(franja.width, fila(0).boundsInRoot.width, 2f)
    }

    @Test
    fun `con la siguiente que desaparece tras el avance la principal tambien llena el ancho`() {
        montar(animar = true)
        estado = NotasUiState(listOf(b, c))
        terminar()
        assertEquals("DERECHA 2", textoFila(0))
        assertEquals("3", textoFila(1))
        estado = NotasUiState(listOf(c))
        terminar()
        assertEquals("IZQUIERDA 3", textoFila(0))
        val franja = banco.conEtiqueta(ETIQUETA_FRANJA_NOTAS).boundsInRoot
        assertEquals(franja.width, fila(0).boundsInRoot.width, 2f)
    }

    @Test
    fun `sin animaciones el cambio es directo`() {
        montar(animar = false)
        estado = NotasUiState(listOf(b, c, d))
        banco.reposo()
        assertEquals("DERECHA 2", textoFila(0))
        assertEquals("3", textoFila(1))
        assertEquals(1, banco.etiquetas(ETIQUETA_NOTA_PREFIJO + "0").size)
    }

    @Test
    fun `durante la animacion hay dos tarjetas a la vez y al acabar una sola`() {
        montar(animar = true)
        estado = NotasUiState(listOf(b, c, d))
        banco.esperar(DURACION_CAMBIO_NOTA_MS / 3L)
        assertTrue(
            "en pleno cambio hay más de una tarjeta principal",
            banco.etiquetas(ETIQUETA_NOTA_PREFIJO + "0").size > 1,
        )
        terminar()
        assertEquals(1, banco.etiquetas(ETIQUETA_NOTA_PREFIJO + "0").size)
    }

    @Test
    fun `si llegan varias notas seguidas no se pierde ninguna y se acaba en la ultima`() {
        montar(animar = true)
        estado = NotasUiState(listOf(b, c, d))
        banco.esperar(60L)
        estado = NotasUiState(listOf(c, d, e))
        banco.esperar(60L)
        estado = NotasUiState(listOf(d, e))
        terminar()
        assertEquals("DERECHA 4", textoFila(0))
        assertEquals("5", textoFila(1))
        assertEquals(1, banco.etiquetas(ETIQUETA_NOTA_PREFIJO + "0").size)
        assertEquals(1, banco.etiquetas(ETIQUETA_NOTA_PREFIJO + "1").size)
    }

    @Test
    fun `la duracion total es corta`() {
        assertTrue(DURACION_CAMBIO_NOTA_MS in 300..450)
    }
}
