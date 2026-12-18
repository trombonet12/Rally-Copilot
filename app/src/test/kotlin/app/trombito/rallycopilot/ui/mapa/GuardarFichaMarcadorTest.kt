package app.trombito.rallycopilot.ui.mapa

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La tarjeta de un marcador abierta sobrevive al giro de la pantalla (se guarda como lista plana). */
class GuardarFichaMarcadorTest {
    private val alcance = SaverScope { true }

    private fun guardar(ficha: FichaMarcador?): Any? = with(GuardarFichaMarcador) { alcance.save(ficha) }

    private fun restaurar(guardado: Any): FichaMarcador? = with(GuardarFichaMarcador) { restore(guardado) }

    @Test
    fun `una tarjeta con filas se restaura igual tras el giro`() {
        val ficha =
            FichaMarcador(
                titulo = "Ana",
                inicial = "A",
                color = 0xFFE5AB46.toInt(),
                filas = listOf(FilaFicha("Distancia", "120 m por delante"), FilaFicha("Velocidad", "50 km/h")),
                clave = "coche-b",
            )
        val guardado = checkNotNull(guardar(ficha))
        assertEquals(ficha, restaurar(guardado))
    }

    @Test
    fun `una tarjeta sin filas tambien se restaura`() {
        val ficha = FichaMarcador("Récord", "R", 0xFF112233.toInt(), emptyList(), "RECORD")
        assertEquals(ficha, restaurar(checkNotNull(guardar(ficha))))
    }

    @Test
    fun `sin tarjeta abierta no se restaura ninguna`() {
        val guardado = checkNotNull(guardar(null))
        assertTrue((guardado as List<*>).isEmpty())
        assertNull(restaurar(guardado))
    }

    @Test
    fun `un estado guardado incompleto o ajeno se descarta sin romper`() {
        assertNull(restaurar(listOf("solo", "dos")))
        assertNull(restaurar("no es una lista"))
    }
}
