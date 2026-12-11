package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val DENSIDAD = 2.75f

/** La tarjeta de un fantasma o coche tocado: sus filas, su accesibilidad y su medida a 440 dpi en los dos temas. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class TarjetaMarcadorMapaTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val ficha =
        FichaMarcador(
            titulo = "Récord",
            inicial = "R",
            color = COLOR_FANTASMA_RECORD,
            filas =
                listOf(
                    FilaFicha("Distancia", "120 m por delante"),
                    FilaFicha("Diferencia", "+4,3 s"),
                    FilaFicha("Velocidad", "62 km/h"),
                ),
        )

    @Test
    fun `la tarjeta enseña el titulo y una fila por dato en los dos temas`() {
        listOf(true, false).forEach { oscuro ->
            banco.poner { RallyCopilotTheme(darkTheme = oscuro) { TarjetaMarcadorMapa(ficha, onCerrar = {}) } }
            assertTrue(banco.hay(ETIQUETA_MARCADOR_FICHA))
            assertEquals(listOf("Récord"), banco.textos(banco.conEtiqueta(ETIQUETA_MARCADOR_FICHA_TITULO)))
            assertEquals(3, banco.etiquetas(ETIQUETA_MARCADOR_FICHA_FILA).size)
            val todos = banco.todosLosTextos()
            listOf("120 m por delante", "+4,3 s", "62 km/h").forEach {
                assertTrue("falta «$it» (oscuro=$oscuro): $todos", it in todos)
            }
        }
    }

    @Test
    fun `TalkBack lee el titulo y los datos juntos`() {
        banco.poner { RallyCopilotTheme { TarjetaMarcadorMapa(ficha, onCerrar = {}) } }
        val leido = banco.nodos().mapNotNull { banco.descripcion(it) }
        assertTrue(
            leido.toString(),
            leido.contains("Récord. Distancia: 120 m por delante. Diferencia: +4,3 s. Velocidad: 62 km/h"),
        )
    }

    @Test
    fun `se cierra con una X de 48 dp con descripcion`() {
        var cierres = 0
        banco.poner { RallyCopilotTheme { TarjetaMarcadorMapa(ficha, onCerrar = { cierres++ }) } }
        val cerrar = banco.conEtiqueta(ETIQUETA_MARCADOR_FICHA_CERRAR)
        assertTrue("objetivo de 48 dp: ${cerrar.size}", cerrar.size.width >= 48 * DENSIDAD - 1f)
        assertTrue(cerrar.size.height >= 48 * DENSIDAD - 1f)
        banco.pulsar(cerrar)
        assertEquals(1, cierres)
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }

    @Test
    fun `cabe en el ancho del movil a 440 dpi aunque el nombre sea largo`() {
        val larga = ficha.copy(titulo = "Un nombre de amigo bastante largo de verdad")
        listOf(true, false).forEach { oscuro ->
            banco.poner { RallyCopilotTheme(darkTheme = oscuro) { TarjetaMarcadorMapa(larga, onCerrar = {}) } }
            val tarjeta = banco.conEtiqueta(ETIQUETA_MARCADOR_FICHA)
            assertTrue("ancho ${tarjeta.size.width} (oscuro=$oscuro)", tarjeta.size.width <= 392 * DENSIDAD + 1f)
            // El título largo se parte en líneas en lugar de cortarse: se conserva entero en el texto.
            assertEquals(listOf(larga.titulo), banco.textos(banco.conEtiqueta(ETIQUETA_MARCADOR_FICHA_TITULO)))
        }
    }

    @Test
    fun `una tarjeta sin datos solo trae el titulo`() {
        banco.poner { RallyCopilotTheme { TarjetaMarcadorMapa(ficha.copy(filas = emptyList()), onCerrar = {}) } }
        assertEquals(0, banco.etiquetas(ETIQUETA_MARCADOR_FICHA_FILA).size)
        assertTrue(banco.hay(ETIQUETA_MARCADOR_FICHA_TITULO))
    }
}
