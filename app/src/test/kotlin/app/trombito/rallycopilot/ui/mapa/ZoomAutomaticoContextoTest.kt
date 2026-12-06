package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.motor.mapa.ContextoZoom
import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomAutomaticoContextoTest {
    private val cerrada = ContextoZoom(null, 200.0, 200.0)

    @Test
    fun `sin contexto el zoom es el de la velocidad`() {
        val zoom = ZoomAutomatico()
        assertEquals(15.0, zoom.actualizar(90, 0L, 0)!!, 1e-9)
        assertEquals(15.0, zoom.actualizar(90, 1_000L, 0)!!, 1e-9)
    }

    @Test
    fun `una curva cerrada cerca acerca la camara poco a poco hasta 1,5 niveles`() {
        val zoom = ZoomAutomatico()
        assertEquals(15.0, zoom.actualizar(90, 0L, 0)!!, 1e-9)
        var ultimo = 0.0
        for (s in 1..5) ultimo = zoom.actualizar(90, s * 1_000L, 0, cerrada)!!
        assertEquals(16.5, ultimo, 1e-9)
    }

    @Test
    fun `un pellizco congela el zoom aunque el contexto pida acercar`() {
        val zoom = ZoomAutomatico()
        zoom.actualizar(90, 0L, 0)
        zoom.pausar(14.0, 500L)
        assertEquals(14.0, zoom.actualizar(90, 1_000L, 0, cerrada)!!, 1e-9)
    }
}
