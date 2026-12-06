package app.trombito.rallycopilot.ui.tramos

import app.trombito.rallycopilot.domain.tramos.ParcialCrono
import app.trombito.rallycopilot.domain.tramos.ResultadoCrono
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * El resumen final de la tarjeta de meta: sectores con su diferencia y delta contra la media, solo si el resultado
 * los trae.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class TarjetaMetaResumenTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private fun resultado(
        parciales: List<ParcialCrono> = emptyList(),
        deltaMediaMs: Long? = null,
    ) = ResultadoCrono(
        totalMs = 148_100L,
        deltaMs = -2_300L,
        nuevoMejor = true,
        mejorAnteriorMs = 150_400L,
        parcialesSector = parciales,
        mediaMs = deltaMediaMs?.let { 150_000L },
        deltaMediaMs = deltaMediaMs,
    )

    private fun poner(resultado: ResultadoCrono) =
        banco.poner {
            RallyCopilotTheme(darkTheme = true) {
                CronoSuperior(cronoTerminado(resultado), reloj = { AHORA_PRUEBA_MS })
            }
        }

    @Test
    fun `con sectores y media la tarjeta los enseña con su color y los lee TalkBack`() {
        poner(resultado(listOf(sector(1, -300L), sector(2, 1_200L), micro(1, 50L)), deltaMediaMs = -400L))
        assertEquals(listOf("S1", "▼ −0,3"), textos(ETIQUETA_CRONO_META_PARCIAL_PREFIJO + "S1"))
        assertEquals(listOf("S2", "▲ +1,2"), textos(ETIQUETA_CRONO_META_PARCIAL_PREFIJO + "S2"))
        assertFalse("los microsectores no entran", banco.hay(ETIQUETA_CRONO_META_PARCIAL_PREFIJO + "M1"))
        assertTrue(banco.hay(ETIQUETA_CRONO_DELTA_MEDIA))
        val lectura = banco.nodos().mapNotNull { banco.descripcion(it) }
        assertTrue(lectura.any { it.contains("Sector 1:") && it.contains("Respecto a tu media") })
    }

    @Test
    fun `sin sectores ni media la tarjeta no pinta resumen`() {
        poner(resultado())
        assertTrue(banco.hay(ETIQUETA_CRONO_META))
        assertTrue(banco.etiquetas(ETIQUETA_CRONO_META_PARCIAL_PREFIJO).isEmpty())
        assertFalse(banco.hay(ETIQUETA_CRONO_DELTA_MEDIA))
    }

    private fun textos(etiqueta: String) = banco.textos(banco.conEtiqueta(etiqueta))
}
