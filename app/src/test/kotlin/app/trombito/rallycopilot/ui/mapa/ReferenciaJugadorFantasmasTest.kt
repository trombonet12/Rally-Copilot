package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.domain.tramos.TramoCronometrado
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La referencia del jugador que el mapa da a los rótulos y tarjetas de los fantasmas. */
class ReferenciaJugadorFantasmasTest {
    private val punto = PuntoGeo(39.6, 2.9)
    private val posicion = Fijacion(punto, 1_000L, 20.0, 90.0, 5.0)

    private fun crono(progresoM: Double = 450.0) =
        CronoEnCurso(
            tramo = TramoCronometrado("t1", null, 1_112.0, 1_102.0, emptyList(), emptyList()),
            transcurridoMs = 30_000L,
            actualizadoEnMs = 1L,
            progresoM = progresoM,
            deltaMs = -1_200L,
            deltaMediaMs = 800L,
            hayMejorPasada = true,
        )

    @Test
    fun `sin tramo vivo solo lleva la posicion y el rumbo`() {
        val referencia = referenciaJugadorFantasmas(null, posicion, null)
        assertEquals(punto, referencia.punto)
        assertEquals(90.0, referencia.rumboGrados)
        assertTrue(referencia.progresoM.isEmpty())
        assertTrue(referencia.deltaMs.isEmpty())
    }

    @Test
    fun `sin posicion ni tramo la referencia esta vacia`() {
        val referencia = referenciaJugadorFantasmas(null, null, null)
        assertNull(referencia.punto)
        assertNull(referencia.rumboGrados)
    }

    @Test
    fun `con tramo el record y la media comparten los metros y cada uno trae su diferencia`() {
        val referencia = referenciaJugadorFantasmas(crono(), posicion, null)
        assertEquals(450.0, referencia.progresoM[TipoFantasma.RECORD]!!, 0.0)
        assertEquals(450.0, referencia.progresoM[TipoFantasma.MEDIA]!!, 0.0)
        assertEquals(-1_200L, referencia.deltaMs[TipoFantasma.RECORD])
        assertEquals(800L, referencia.deltaMs[TipoFantasma.MEDIA])
    }

    @Test
    fun `lo del grupo manda donde existe y lo propio se conserva donde no`() {
        val grupo =
            ReferenciaJugador(
                progresoM = mapOf(TipoFantasma.AMIGO to 300.0),
                deltaPorAutor = mapOf("ana" to 2_000L),
            )
        val referencia = referenciaJugadorFantasmas(crono(), posicion, grupo)
        assertEquals(punto, referencia.punto)
        assertEquals(450.0, referencia.progresoM[TipoFantasma.RECORD]!!, 0.0)
        assertEquals(300.0, referencia.progresoM[TipoFantasma.AMIGO]!!, 0.0)
        assertEquals(2_000L, referencia.deltaPorAutor["ana"])
    }
}
