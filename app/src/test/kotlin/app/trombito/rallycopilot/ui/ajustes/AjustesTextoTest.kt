package app.trombito.rallycopilot.ui.ajustes

import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.ajustes.TamanoTextoConduccion
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.maniobras.ETIQUETA_BANNER
import app.trombito.rallycopilot.ui.maniobras.ETIQUETA_BANNER_FRASE
import app.trombito.rallycopilot.ui.navegacion.notas.ETIQUETA_FRANJA_NOTAS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Ajustes > Mapa > Texto de conducción: tres botones (Normal, Grande y Muy grande; Grande marcado por defecto) y una
 * vista previa con el cartel de maniobra y las notas de verdad que cambia al tocarlos.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class AjustesTextoTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private fun previaActual() =
        PrevistaAjustes.entries.filter { banco.hay(ETIQUETA_SECCION_PREVISTA_PREFIJO + it.clave) }

    @Test
    fun `mapa lleva el tamano del texto con sus tres pasos y Grande es el elegido por defecto`() {
        banco.ponerAjustes(seccion = SeccionAjustes.MAPA)
        TamanoTextoConduccion.entries.forEach {
            assertTrue(it.name, banco.hay(ETIQUETA_TAMANO_TEXTO_PREFIJO + it.name.lowercase()))
        }
        assertTrue("Texto de conducción" in banco.todosLosTextos())
        assertEquals(TamanoTextoConduccion.GRANDE, AjustesConduccion().tamanoTexto)
    }

    @Test
    fun `tocar un paso lo guarda y la vista previa pasa a enseñar el cartel y las notas`() {
        val elegidos = mutableListOf<TamanoTextoConduccion>()
        banco.ponerAjustes(
            seccion = SeccionAjustes.MAPA,
            acciones = AccionesAjustes(onTamanoTexto = { elegidos += it }),
        )
        assertFalse(banco.hay(ETIQUETA_PREVISTA_TEXTO))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_TAMANO_TEXTO_PREFIJO + "muy_grande"))
        assertEquals(listOf(TamanoTextoConduccion.MUY_GRANDE), elegidos)
        assertEquals(listOf(PrevistaAjustes.TEXTO), previaActual())
        assertTrue(banco.hay(ETIQUETA_PREVISTA_TEXTO))
        assertTrue(banco.hay(ETIQUETA_BANNER))
        assertTrue(banco.hay(ETIQUETA_BANNER_FRASE))
        assertTrue(banco.hay(ETIQUETA_FRANJA_NOTAS))
    }

    @Test
    fun `la vista previa del texto se abre con su grupo y mide mas con Muy grande que con Normal`() {
        val alturas =
            TamanoTextoConduccion.entries.map { tamano ->
                val pantalla = BancoCompose()
                pantalla.ponerAjustes(
                    inicial = AjustesConduccion(tamanoTexto = tamano),
                    seccion = SeccionAjustes.MAPA,
                    previa = "texto",
                )
                pantalla.conEtiqueta(ETIQUETA_BANNER).size.height
            }
        assertTrue("el cartel no crece con el paso: $alturas", alturas[0] < alturas[1] && alturas[1] < alturas[2])
    }
}

/**
 * La vista previa del texto de conducción a 392 dp y 440 dpi (el móvil de Joan): con cada paso el cartel y las notas
 * caben enteros en la tarjeta (sin desplazarse ni cortarse, también «Muy grande») y quedan centrados, sin el hueco de
 * más que dejaba un alto pensado para otro paso.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class AjustesTextoPrevistaMovilTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    @Test
    fun `con cada paso el cartel y las notas caben enteros en la tarjeta y van centrados`() {
        TamanoTextoConduccion.entries.forEach { tamano ->
            banco.ponerAjustes(
                inicial = AjustesConduccion(tamanoTexto = tamano),
                seccion = SeccionAjustes.MAPA,
                previa = "texto",
            )
            val tarjeta = banco.conEtiqueta(ETIQUETA_SECCION_PREVISTA_PREFIJO + "texto").boundsInRoot
            val cartel = banco.conEtiqueta(ETIQUETA_BANNER).boundsInRoot
            val notas = banco.conEtiqueta(ETIQUETA_FRANJA_NOTAS).boundsInRoot
            assertTrue("$tamano: el cartel sale por arriba $cartel vs $tarjeta", cartel.top >= tarjeta.top)
            assertTrue("$tamano: las notas salen por abajo $notas vs $tarjeta", notas.bottom <= tarjeta.bottom)
            val arriba = cartel.top - tarjeta.top
            val abajo = tarjeta.bottom - notas.bottom
            assertEquals("$tamano: centrado ($arriba arriba, $abajo abajo)", arriba, abajo, 3f * DENSIDAD_MOVIL)
        }
    }

    private companion object {
        const val DENSIDAD_MOVIL = 2.75f
    }
}
