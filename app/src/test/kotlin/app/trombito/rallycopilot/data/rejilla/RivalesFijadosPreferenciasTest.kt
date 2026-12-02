package app.trombito.rallycopilot.data.rejilla

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.domain.comunidad.claveRival
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RivalesFijadosPreferenciasTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()

    private fun nuevo() = RivalesFijadosPreferencias(contexto)

    @Test
    fun `fijar guarda al rival por celda y grupo y sobrevive a un reinicio`() {
        val rivales = nuevo()
        assertTrue(rivales.fijados.value.isEmpty())

        rivales.fijar("es.07.ma-10.c.001", "g1", "bbbbbbbbbbbbbbbb")
        rivales.fijar("es.07.ma-10.c.001", "g2", "cccccccccccccccc")

        assertEquals("bbbbbbbbbbbbbbbb", rivales.fijados.value[claveRival("es.07.ma-10.c.001", "g1")])
        assertEquals("cccccccccccccccc", rivales.fijados.value[claveRival("es.07.ma-10.c.001", "g2")])
        // Otra instancia (tras reiniciar la app) lee lo mismo.
        assertEquals(rivales.fijados.value, nuevo().fijados.value)
    }

    @Test
    fun `cambiar de rival lo sustituye y quitarlo vuelve al lider`() {
        val rivales = nuevo()
        rivales.fijar("es.07.ma-10.c.002", "g1", "bbbbbbbbbbbbbbbb")
        rivales.fijar("es.07.ma-10.c.002", "g1", "cccccccccccccccc")
        assertEquals(1, rivales.fijados.value.size)
        assertEquals("cccccccccccccccc", rivales.fijados.value[claveRival("es.07.ma-10.c.002", "g1")])

        rivales.fijar("es.07.ma-10.c.002", "g1", null)
        assertTrue(rivales.fijados.value.isEmpty())
        assertTrue(nuevo().fijados.value.isEmpty())
    }
}
