package app.trombito.rallycopilot.ui.mapa.cuaderno

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.AccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.getOrNull
import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.NotaVisible
import app.trombito.rallycopilot.ui.alertas.AlertasUiState
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.mapa.ContenidoRoadbook
import app.trombito.rallycopilot.ui.mapa.ZonaRoadbook
import app.trombito.rallycopilot.ui.navegacion.notas.NotasUiState
import app.trombito.rallycopilot.ui.navegacion.notas.deNota
import app.trombito.rallycopilot.ui.navegacion.notas.nota
import app.trombito.rallycopilot.ui.navegacion.notas.visible
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val DENSIDAD_440 = 440 / 160f
private const val ESPERA_PAGINA_MS = 1_000L
private const val MINIMO_RENGLON_DP = 48

/**
 * El cuaderno del modo de solo notas: la nota actual subrayada, las páginas que se pasan deslizando y el aviso cuando
 * la nota actual no está en la página que se ve. Probado a 392 dp y 440 dpi (el móvil de Joan), vertical y apaisado.
 */
abstract class CuadernoNotasBase {
    @get:Rule val limpieza = LimpiezaCompose()

    protected val banco = BancoCompose()

    /** Catorce notas = tres páginas (6 + 6 + 2), todas ya por delante en la ventana. */
    private val hoja: List<ElementoHoja> =
        List(14) {
            deNota(
                nota(
                    grado = 1 + it % 6,
                    direccion = if (it % 2 == 0) Direccion.DERECHA else Direccion.IZQUIERDA,
                    posicionM = 100.0 * (it + 1),
                ),
            )
        }

    private var ventana by mutableStateOf(ventanaDesde(0))

    private fun ventanaDesde(actual: Int): List<NotaVisible> =
        hoja.drop(actual).take(VENTANA).mapIndexed { i, e -> visible(e, 100.0 * (i + 1), activa = i == 0) }

    protected fun poner(
        horizontal: Boolean,
        oscuro: Boolean = true,
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = oscuro) {
            ZonaRoadbook(
                ContenidoRoadbook(
                    notas = NotasUiState(ventana),
                    guiando = null,
                    alertas = AlertasUiState(),
                    crono = null,
                    ventana = ventana,
                ),
                horizontal = horizontal,
            )
        }
    }

    /** La nota [indice] de la hoja pasa a ser la actual (se ha avanzado hasta ella). */
    protected fun avanzarHasta(indice: Int) {
        ventana = ventanaDesde(indice)
        banco.reposo()
    }

    protected fun bounds(etiqueta: String) = banco.conEtiqueta(etiqueta).boundsInRoot

    private fun renglon(indice: Int) = ETIQUETA_CUADERNO_RENGLON_PREFIJO + indice

    protected fun paginaVista(): Int =
        banco
            .etiquetas(
                ETIQUETA_CUADERNO_NUMERO_PREFIJO,
            ).single()
            .removePrefix(ETIQUETA_CUADERNO_NUMERO_PREFIJO)
            .toInt()

    private var haciaAdelante = SemanticsActions.PageRight
    private var haciaAtras = SemanticsActions.PageLeft

    /**
     * Pasa la hoja con el gesto de paginar del propio pager (el mismo que usa TalkBack al deslizar). Qué acción es
     * adelante depende del sentido de lectura: se prueba la esperada y, si no movió la página, se cambian.
     */
    protected fun pasarHoja(adelante: Boolean) {
        val pager: SemanticsNode = banco.nodos().first { it.config.contains(haciaAdelante) }
        val antes = paginaVista()
        invocar(pager, if (adelante) haciaAdelante else haciaAtras)
        if (paginaVista() == antes) {
            haciaAdelante = haciaAtras.also { haciaAtras = haciaAdelante }
            invocar(pager, if (adelante) haciaAdelante else haciaAtras)
        }
    }

    private fun invocar(
        pager: SemanticsNode,
        accion: SemanticsPropertyKey<AccessibilityAction<() -> Boolean>>,
    ) {
        pager.config
            .getOrNull(accion)
            ?.action
            ?.invoke()
        banco.esperar(ESPERA_PAGINA_MS)
    }

    @Test
    fun `la nota actual se marca con el subrayado y las demas no`() {
        poner(horizontal())
        assertEquals(1, banco.etiquetas(ETIQUETA_CUADERNO_ACTUAL).size)
        assertTrue(bounds(ETIQUETA_CUADERNO_ACTUAL).overlaps(bounds(renglon(0))))
        assertFalse(bounds(ETIQUETA_CUADERNO_ACTUAL).overlaps(bounds(renglon(1))))
        assertEquals("Ahora", banco.descripcionEstado(renglon(0)))
    }

    @Test
    fun `en tema claro el cuaderno compone la hoja, el subrayado y los seis renglones`() {
        poner(horizontal(), oscuro = false)
        assertEquals(RENGLONES_POR_PAGINA, banco.etiquetas(ETIQUETA_CUADERNO_RENGLON_PREFIJO).size)
        assertEquals(1, banco.etiquetas(ETIQUETA_CUADERNO_ACTUAL).size)
        assertTrue(bounds(ETIQUETA_CUADERNO_ACTUAL).overlaps(bounds(renglon(0))))
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }

    @Test
    fun `cada pagina enseña seis notas legibles con su numero de pagina`() {
        poner(horizontal())
        assertEquals(RENGLONES_POR_PAGINA, banco.etiquetas(ETIQUETA_CUADERNO_RENGLON_PREFIJO).size)
        assertEquals("Página 1 de 3", banco.textos(banco.conEtiqueta(ETIQUETA_CUADERNO_NUMERO_PREFIJO + 0)).single())
        val minimo = MINIMO_RENGLON_DP * DENSIDAD_440
        (0 until RENGLONES_POR_PAGINA).forEach {
            val b = bounds(renglon(it))
            assertTrue("el renglón $it es bajo: ${b.height} < $minimo", b.height >= minimo)
        }
        val cuaderno = bounds(ETIQUETA_CUADERNO)
        assertTrue(bounds(renglon(5)).bottom <= cuaderno.bottom)
        assertTrue(bounds(renglon(5)).right <= cuaderno.right)
    }

    @Test
    fun `al avanzar el subrayado baja por la pagina y la hoja no cambia sola`() {
        poner(horizontal())
        avanzarHasta(2)
        assertTrue(bounds(ETIQUETA_CUADERNO_ACTUAL).overlaps(bounds(renglon(2))))
        assertEquals(0, paginaVista())
        assertFalse(banco.hay(ETIQUETA_CUADERNO_PASA_PAGINA))
        assertFalse(banco.hay(ETIQUETA_CUADERNO_VUELVE))
    }

    @Test
    fun `las notas ya cantadas se quedan en su renglon sin distancia`() {
        poner(horizontal())
        avanzarHasta(3)
        assertEquals(RENGLONES_POR_PAGINA, banco.etiquetas(ETIQUETA_CUADERNO_RENGLON_PREFIJO).size)
        assertTrue(banco.textos(banco.conEtiqueta(renglon(0))).none { it.endsWith("m") })
        assertTrue(banco.textos(banco.conEtiqueta(renglon(3))).any { it.endsWith("m") })
    }

    @Test
    fun `se pasa la pagina deslizando y se ve la siguiente`() {
        poner(horizontal())
        pasarHoja(adelante = true)
        assertEquals(1, paginaVista())
        assertEquals("Página 2 de 3", banco.textos(banco.conEtiqueta(ETIQUETA_CUADERNO_NUMERO_PREFIJO + 1)).single())
        assertTrue(banco.hay(renglon(6)))
        assertFalse(banco.hay(renglon(0)))
        pasarHoja(adelante = false)
        assertEquals(0, paginaVista())
        assertTrue(banco.hay(renglon(0)))
    }

    @Test
    fun `si te quedas atras sale Pasa pagina, no pasa sola y al tocarlo pasa la hoja`() {
        poner(horizontal())
        avanzarHasta(7)
        assertEquals(0, paginaVista())
        assertTrue(banco.hay(ETIQUETA_CUADERNO_PASA_PAGINA))
        assertFalse(banco.hay(ETIQUETA_CUADERNO_VUELVE))
        assertEquals("Pasa página →", banco.textos(banco.conEtiqueta(ETIQUETA_CUADERNO_PASA_PAGINA)).single())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_CUADERNO_PASA_PAGINA))
        banco.esperar(ESPERA_PAGINA_MS)
        assertEquals(1, paginaVista())
        assertTrue(banco.hay(ETIQUETA_CUADERNO_ACTUAL))
        assertFalse(banco.hay(ETIQUETA_CUADERNO_PASA_PAGINA))
    }

    @Test
    fun `si ojeas por delante sale el aviso para volver a la nota y al tocarlo vuelve`() {
        poner(horizontal())
        pasarHoja(adelante = true)
        assertTrue(banco.hay(ETIQUETA_CUADERNO_VUELVE))
        assertEquals("← Vuelve a la nota", banco.textos(banco.conEtiqueta(ETIQUETA_CUADERNO_VUELVE)).single())
        assertFalse(banco.hay(ETIQUETA_CUADERNO_ACTUAL))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_CUADERNO_VUELVE))
        banco.esperar(ESPERA_PAGINA_MS)
        assertEquals(0, paginaVista())
        assertTrue(banco.hay(ETIQUETA_CUADERNO_ACTUAL))
        assertFalse(banco.hay(ETIQUETA_CUADERNO_VUELVE))
    }

    @Test
    fun `los avisos de pagina son pulsables de 48 dp y tienen descripcion`() {
        poner(horizontal())
        avanzarHasta(7)
        val aviso = banco.conEtiqueta(ETIQUETA_CUADERNO_PASA_PAGINA)
        assertTrue(banco.esPulsable(aviso))
        assertTrue(aviso.boundsInRoot.height >= MINIMO_RENGLON_DP * DENSIDAD_440)
        assertTrue(banco.descripcion(aviso).orEmpty().startsWith("Pasa página"))
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }

    protected abstract fun horizontal(): Boolean

    private companion object {
        const val VENTANA = 14
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h808dp-440dpi")
class CuadernoNotasVerticalTest : CuadernoNotasBase() {
    override fun horizontal() = false
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w872dp-h392dp-land-440dpi")
class CuadernoNotasHorizontalTest : CuadernoNotasBase() {
    override fun horizontal() = true
}
