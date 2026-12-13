package app.trombito.rallycopilot.ui.mapa

import androidx.compose.runtime.mutableStateOf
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

private const val DENSIDAD = 2.75f

/** Duración corta del cierre automático para los tests (esperan en reloj real). */
private const val DURACION_CORTA_MS = 600L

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

    /** Una tarjeta abierta con su cierre automático (como en el mapa), con el estado a la vista del test. */
    private fun ponerConCierreAutomatico(
        abierta: androidx.compose.runtime.MutableState<FichaMarcador?>,
        duracionMs: Long = DURACION_CORTA_MS,
    ) {
        banco.poner {
            RallyCopilotTheme {
                abierta.value?.let { TarjetaMarcadorMapa(it, onCerrar = { abierta.value = null }) }
                CierreAutomaticoFicha(abierta.value, onCerrar = { abierta.value = null }, duracionMs = duracionMs)
            }
        }
    }

    @Test
    fun `la tarjeta se cierra sola pasada su duracion y no antes`() {
        // La duración de verdad es de 4 s; el test usa una corta porque Compose cuenta en reloj real.
        assertEquals(4_000L, DURACION_FICHA_MARCADOR_MS)
        val abierta = mutableStateOf<FichaMarcador?>(ficha.copy(clave = "RECORD"))
        ponerConCierreAutomatico(abierta)
        assertTrue(banco.hay(ETIQUETA_MARCADOR_FICHA))
        banco.esperarEnReal(DURACION_CORTA_MS / 2)
        assertTrue("sigue abierta antes de tiempo", banco.hay(ETIQUETA_MARCADOR_FICHA))
        banco.esperarEnReal(DURACION_CORTA_MS)
        assertFalse("se cierra sola pasado el tiempo", banco.hay(ETIQUETA_MARCADOR_FICHA))
        assertEquals(null, abierta.value)
    }

    @Test
    fun `rehacer la tarjeta con datos nuevos no reinicia la cuenta pero abrir otra marcador si`() {
        val abierta = mutableStateOf<FichaMarcador?>(ficha.copy(clave = "RECORD"))
        ponerConCierreAutomatico(abierta)
        banco.esperarEnReal(DURACION_CORTA_MS * 2 / 3)
        // El mapa la rehace cada segundo con la distancia y la velocidad vigentes: mismo marcador, misma cuenta.
        abierta.value = ficha.copy(clave = "RECORD", filas = listOf(FilaFicha("Velocidad", "70 km/h")))
        banco.esperarEnReal(DURACION_CORTA_MS * 2 / 3)
        assertFalse(banco.hay(ETIQUETA_MARCADOR_FICHA))

        // Tocar otro marcador abre su tarjeta con su propia cuenta.
        abierta.value = ficha.copy(clave = "MEDIA")
        banco.esperarEnReal(DURACION_CORTA_MS * 2 / 3)
        abierta.value = ficha.copy(clave = "AMIGO-pep")
        banco.esperarEnReal(DURACION_CORTA_MS * 2 / 3)
        assertTrue("la del otro marcador empieza su cuenta", banco.hay(ETIQUETA_MARCADOR_FICHA))
        banco.esperarEnReal(DURACION_CORTA_MS)
        assertFalse(banco.hay(ETIQUETA_MARCADOR_FICHA))
    }

    @Test
    fun `cerrada con la X no queda nada pendiente y sin tarjeta no hay cuenta`() {
        val abierta = mutableStateOf<FichaMarcador?>(null)
        ponerConCierreAutomatico(abierta)
        banco.esperar(10_000)
        assertFalse(banco.hay(ETIQUETA_MARCADOR_FICHA))
        abierta.value = ficha.copy(clave = "RECORD")
        banco.reposo()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_MARCADOR_FICHA_CERRAR))
        assertEquals(null, abierta.value)
        banco.esperar(10_000)
        assertFalse(banco.hay(ETIQUETA_MARCADOR_FICHA))
    }

    @Test
    fun `una tarjeta sin datos solo trae el titulo`() {
        banco.poner { RallyCopilotTheme { TarjetaMarcadorMapa(ficha.copy(filas = emptyList()), onCerrar = {}) } }
        assertEquals(0, banco.etiquetas(ETIQUETA_MARCADOR_FICHA_FILA).size)
        assertTrue(banco.hay(ETIQUETA_MARCADOR_FICHA_TITULO))
    }
}
