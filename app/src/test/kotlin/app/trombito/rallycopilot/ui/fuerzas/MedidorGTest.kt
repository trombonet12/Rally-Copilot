package app.trombito.rallycopilot.ui.fuerzas

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import app.trombito.rallycopilot.domain.fuerzas.FuerzaG
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private fun g(
    longitudinal: Float = 0f,
    lateral: Float = 0f,
) = FuerzaG(longitudinalG = longitudinal, lateralG = lateral, instanteMs = 0L)

class PosicionBolitaTest {
    @Test
    fun `al frenar la bolita sube y al acelerar baja`() {
        assertTrue(posicionBolita(g(longitudinal = -0.5f)).y < 0f)
        assertTrue(posicionBolita(g(longitudinal = 0.5f)).y > 0f)
    }

    @Test
    fun `la fuerza lateral hacia la derecha mueve la bolita a la derecha`() {
        val derecha = posicionBolita(g(lateral = 0.4f))
        assertEquals(0.4f, derecha.x, 1e-6f)
        assertEquals(0f, derecha.y, 1e-6f)
        assertTrue(posicionBolita(g(lateral = -0.4f)).x < 0f)
    }

    @Test
    fun `una fuerza mayor de 1 g se queda en el borde`() {
        val p = posicionBolita(g(longitudinal = -2f, lateral = 2f))
        assertEquals(1f, Offset(p.x, p.y).getDistance(), 1e-5f)
        assertTrue(p.x > 0f && p.y < 0f)
    }

    @Test
    fun `una fuerza no finita deja la bolita en el centro`() {
        assertEquals(Offset.Zero, posicionBolita(g(longitudinal = Float.NaN, lateral = Float.POSITIVE_INFINITY)))
    }

    @Test
    fun `el acento rojo llega desde 0,35 g de modulo`() {
        assertFalse(enAcento(g(longitudinal = -0.34f)))
        assertTrue(enAcento(g(longitudinal = -0.35f)))
        assertTrue(enAcento(g(longitudinal = 0.3f, lateral = 0.3f)))
        assertFalse(enAcento(g()))
    }
}

/** El medidor de G a 392 dp y 440 dpi (el móvil de Joan), en tema oscuro y claro. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class MedidorGTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val estado = mutableStateOf<FuerzaG?>(g())

    private fun poner(
        fuerza: FuerzaG,
        oscuro: Boolean,
    ) {
        banco.poner { RallyCopilotTheme(darkTheme = oscuro) { MedidorG(fuerza) } }
        banco.esperar(ESPERA_ANIMACION_MS)
    }

    /** Desplazamiento del centro de la bolita respecto al centro del medidor, en px. */
    private fun desplazamiento(): Offset {
        val bolita = banco.conEtiqueta(ETIQUETA_MEDIDOR_G_BOLITA).boundsInRoot.center
        val medidor = banco.conEtiqueta(ETIQUETA_MEDIDOR_G).boundsInRoot.center
        return bolita - medidor
    }

    @Test
    fun `parado la bolita esta en el centro y el medidor mide 36 dp`() {
        listOf(true, false).forEach { oscuro ->
            poner(g(), oscuro)
            val d = desplazamiento()
            assertEquals("oscuro=$oscuro", 0f, d.x, 1f)
            assertEquals("oscuro=$oscuro", 0f, d.y, 1f)
            val caja = banco.conEtiqueta(ETIQUETA_MEDIDOR_G).boundsInRoot
            assertEquals(36f * 440f / 160f, caja.width, 1f)
            assertEquals(caja.width, caja.height, 1f)
        }
    }

    @Test
    fun `al frenar la bolita sube y sin fuerza lateral no se desvia`() {
        listOf(true, false).forEach { oscuro ->
            poner(g(longitudinal = -0.6f), oscuro)
            val d = desplazamiento()
            assertTrue("oscuro=$oscuro: $d", d.y < -10f)
            assertEquals("oscuro=$oscuro", 0f, d.x, 1f)
        }
    }

    @Test
    fun `al acelerar la bolita baja`() {
        listOf(true, false).forEach { oscuro ->
            poner(g(longitudinal = 0.6f), oscuro)
            assertTrue("oscuro=$oscuro", desplazamiento().y > 10f)
        }
    }

    @Test
    fun `con fuerza hacia la derecha la bolita va a la derecha`() {
        listOf(true, false).forEach { oscuro ->
            poner(g(lateral = 0.6f), oscuro)
            val d = desplazamiento()
            assertTrue("oscuro=$oscuro: $d", d.x > 10f)
            assertEquals("oscuro=$oscuro", 0f, d.y, 1f)
        }
    }

    @Test
    fun `la bolita no sale del medidor ni con mas de 1 g`() {
        poner(g(longitudinal = -3f, lateral = 3f), oscuro = true)
        val caja = banco.conEtiqueta(ETIQUETA_MEDIDOR_G).boundsInRoot
        val bolita = banco.conEtiqueta(ETIQUETA_MEDIDOR_G_BOLITA).boundsInRoot
        assertTrue("$bolita fuera de $caja", bolita.left >= caja.left - 1f && bolita.right <= caja.right + 1f)
        assertTrue("$bolita fuera de $caja", bolita.top >= caja.top - 1f && bolita.bottom <= caja.bottom + 1f)
    }

    @Test
    fun `se mueve al cambiar la fuerza`() {
        banco.poner {
            RallyCopilotTheme {
                CompositionLocalProvider(LocalFuerzaG provides estado) { MedidorGEnVivo() }
            }
        }
        banco.esperar(ESPERA_ANIMACION_MS)
        assertEquals(0f, desplazamiento().y, 1f)
        estado.value = g(longitudinal = -0.8f)
        banco.esperar(ESPERA_ANIMACION_MS)
        assertTrue(desplazamiento().y < -10f)
    }

    @Test
    fun `sin fuerza no se pinta nada`() {
        estado.value = null
        banco.poner {
            RallyCopilotTheme {
                CompositionLocalProvider(LocalFuerzaG provides estado) { MedidorGEnVivo() }
            }
        }
        assertFalse(banco.hay(ETIQUETA_MEDIDOR_G))
    }

    @Test
    fun `TalkBack lee la fuerza en g sin region viva`() {
        poner(g(longitudinal = -0.4f, lateral = 0.3f), oscuro = true)
        val nodo = banco.conEtiqueta(ETIQUETA_MEDIDOR_G)
        assertEquals("Fuerza G: 0,5 g", banco.descripcion(nodo))
        assertNull(nodo.config.getOrNull(SemanticsProperties.LiveRegion))
    }

    private companion object {
        const val ESPERA_ANIMACION_MS = 600L
    }
}
