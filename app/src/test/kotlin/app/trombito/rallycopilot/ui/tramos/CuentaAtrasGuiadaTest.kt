package app.trombito.rallycopilot.ui.tramos

import androidx.compose.runtime.CompositionLocalProvider
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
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

/** La ruta guiada lanza sola la cuenta atrás (luces, voz y salida) y el modo libre no. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class CuentaAtrasGuiadaTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val dichas = mutableListOf<String>()
    private var salidas = 0

    private fun listo(guiado: Boolean) =
        cronoSinTramo(0L).copy(enMarcha = false, esperaSalidaManual = true, cuentaAtrasAlEmpezar = guiado)

    private fun poner(crono: CronoEnCurso?) =
        banco.poner {
            RallyCopilotTheme {
                CompositionLocalProvider(
                    LocalAccionesSalidaCrono provides AccionesSalidaCrono({ dichas += it }, { salidas++ }),
                ) { CuentaAtrasGuiada(crono) }
            }
        }

    @Test
    fun `con la conduccion guiada lista las luces se encienden solas, suena la cuenta y da la salida`() {
        poner(listo(guiado = true))
        banco.esperar(300)

        assertTrue(banco.hay(ETIQUETA_CUENTA_ATRAS))
        assertTrue(banco.hay(ETIQUETA_CUENTA_ATRAS_LUZ_PREFIJO + 1))
        assertEquals(listOf("cinco"), dichas)
        assertEquals(0, salidas)

        banco.esperar(LUCES_CUENTA_ATRAS * PASO_CUENTA_ATRAS_MS)
        assertEquals(1, salidas)
        assertEquals("vamos", dichas.last())
        banco.esperar(DURACION_YA_MS + 100)
        assertFalse(banco.hay(ETIQUETA_CUENTA_ATRAS))
    }

    @Test
    fun `en modo libre no hay cuenta atras sola`() {
        poner(listo(guiado = false))
        banco.esperar(300)

        assertFalse(banco.hay(ETIQUETA_CUENTA_ATRAS))
        assertTrue(dichas.isEmpty())
        assertEquals(0, salidas)
    }

    @Test
    fun `sin cronometro no hay cuenta atras sola`() {
        poner(null)
        banco.esperar(300)

        assertFalse(banco.hay(ETIQUETA_CUENTA_ATRAS))
    }

    @Test
    fun `con la salida ya dada no hay cuenta atras sola`() {
        poner(listo(guiado = true).copy(enMarcha = true, esperaSalidaManual = false))
        banco.esperar(300)

        assertFalse(banco.hay(ETIQUETA_CUENTA_ATRAS))
    }
}
