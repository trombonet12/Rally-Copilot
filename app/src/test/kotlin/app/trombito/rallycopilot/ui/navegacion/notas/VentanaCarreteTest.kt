package app.trombito.rallycopilot.ui.navegacion.notas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class VentanaCarreteTest {
    private fun estado(vararg distancias: Double) =
        NotasUiState(visibles = distancias.map { visible(deNota(nota(3)), it) })

    @Test
    fun `el carrete solo conserva las notas a 1000 m o menos`() {
        val ventana = estado(-3.0, 400.0, 1_000.0, 1_001.0, 1_800.0).enVentana()
        assertEquals(listOf(-3.0, 400.0, 1_000.0), ventana.visibles.map { it.distanciaM })
    }

    @Test
    fun `sin ninguna nota cercana el carrete queda vacio`() {
        assertTrue(estado(1_200.0, 1_500.0).enVentana().visibles.isEmpty())
    }

    @Test
    fun `si todas caben devuelve el mismo estado sin copiar`() {
        val completo = estado(100.0, 900.0)
        assertSame(completo, completo.enVentana())
    }
}
