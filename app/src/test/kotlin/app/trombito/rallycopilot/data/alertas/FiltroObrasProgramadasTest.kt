package app.trombito.rallycopilot.data.alertas

import app.trombito.rallycopilot.domain.alertas.esObraProgramada
import app.trombito.rallycopilot.motor.alertas.Incidencia
import app.trombito.rallycopilot.motor.alertas.TipoIncidencia
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class FiltroObrasProgramadasTest {
    private val ahora = Instant.parse("2026-12-11T06:00:00Z")
    private val manana = ahora.plusSeconds(86_400)
    private val ayer = ahora.minusSeconds(86_400)

    /** Traza recta de unos 2,2 km hacia el norte por la longitud 2,90. */
    private fun traza(lon: Double = 2.90) = (0..20).map { PuntoGeo(39.600 + it * 0.001, lon) }

    /** Obra en 39,610 N; cada 0,0001° de longitud son unos 8,6 m de la traza de lon 2,90 (0,0005° = 43 m). */
    private fun obra(
        id: String,
        lon: Double = 2.9003,
        tipo: TipoIncidencia = TipoIncidencia.OBRAS,
        inicio: Instant? = ayer,
        fin: Instant? = manana,
    ) = Incidencia(id, tipo, listOf(PuntoGeo(39.610, lon)), "Ma-10", "Obras en Ma-10", inicio, fin, null)

    @Test
    fun `una obra con fin previsto o inicio futuro es programada y una en curso sin fin no`() {
        assertTrue(obra("a", inicio = ayer, fin = manana).esObraProgramada(ahora))
        assertTrue(obra("b", inicio = manana, fin = null).esObraProgramada(ahora))
        assertFalse(obra("c", inicio = ayer, fin = null).esObraProgramada(ahora))
        assertFalse(obra("d", inicio = null, fin = null).esObraProgramada(ahora))
    }

    @Test
    fun `una obra caducada o de otro tipo no es programada`() {
        assertFalse(obra("a", inicio = ayer, fin = ahora).esObraProgramada(ahora))
        assertFalse(obra("b", tipo = TipoIncidencia.ACCIDENTE).esObraProgramada(ahora))
        assertFalse(obra("c", tipo = TipoIncidencia.CORTE).esObraProgramada(ahora))
    }

    @Test
    fun `una obra a menos de 50 m de la traza afecta y a mas de 50 m no`() {
        val cerca = obra("cerca", lon = 2.9003)
        val lejos = obra("lejos", lon = 2.9100)
        val casi = obra("casi", lon = 2.9005)
        val pasado = obra("pasado", lon = 2.9007)
        val resultado = FiltroObrasProgramadas(listOf(traza())).afectan(listOf(cerca, lejos, casi, pasado), ahora)
        assertEquals(listOf("cerca", "casi"), resultado.map { it.id })
    }

    @Test
    fun `solo cuentan las obras programadas`() {
        val enCurso = obra("curso", inicio = ayer, fin = null)
        val accidente = obra("choque", tipo = TipoIncidencia.ACCIDENTE)
        val programada = obra("plan", inicio = manana, fin = null)
        val resultado = FiltroObrasProgramadas(listOf(traza())).afectan(listOf(enCurso, accidente, programada), ahora)
        assertEquals(listOf("plan"), resultado.map { it.id })
    }

    @Test
    fun `una obra en varias trazas sale una sola vez y se mira cada traza`() {
        val enLaSegunda = obra("b", lon = 2.9503)
        val trazas = listOf(traza(2.90), traza(2.95))
        val resultado = FiltroObrasProgramadas(trazas).afectan(listOf(obra("a"), enLaSegunda), ahora)
        assertEquals(listOf("a", "b"), resultado.map { it.id })
        val repetida = FiltroObrasProgramadas(listOf(traza(), traza())).afectan(listOf(obra("a")), ahora)
        assertEquals(1, repetida.size)
    }

    @Test
    fun `sin trazas o con trazas de un solo punto no afecta ninguna`() {
        assertTrue(FiltroObrasProgramadas(emptyList()).afectan(listOf(obra("a")), ahora).isEmpty())
        val solo = listOf(listOf(PuntoGeo(39.610, 2.90)))
        assertTrue(FiltroObrasProgramadas(solo).afectan(listOf(obra("a")), ahora).isEmpty())
    }

    @Test
    fun `una obra de un tramo cuyo extremo toca la traza afecta`() {
        val tramo =
            Incidencia(
                "tramo",
                TipoIncidencia.OBRAS,
                listOf(PuntoGeo(39.6101, 2.9001), PuntoGeo(39.6300, 2.9400)),
                "Ma-10",
                "Obras",
                ayer,
                manana,
                null,
            )
        assertEquals(1, FiltroObrasProgramadas(listOf(traza())).afectan(listOf(tramo), ahora).size)
    }
}
