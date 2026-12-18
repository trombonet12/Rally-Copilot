package app.trombito.rallycopilot.ui.edicion

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.Nota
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

/**
 * El editor del mapa en vivo: deshacer (botón sobre el mapa) y fusionar y dividir (hoja del editor) se componen, miden
 * al menos 48 dp, tienen nombre para TalkBack y se pulsan en el tema oscuro y en el claro, a 440 dpi.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class EdicionEnMapaTemasTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val curva = Nota(400.0, 440.0, Direccion.IZQUIERDA, 3)
    private val pedidas = mutableListOf<String>()
    private val acciones =
        AccionesEdicionMapa(
            onFusionar = { pedidas += "fusionar" },
            onDividir = { pedidas += "dividir" },
            onDeshacer = { pedidas += "deshacer" },
        )

    private fun poner(
        estado: EdicionMapaUiState,
        oscuro: Boolean,
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = oscuro) {
            Box(Modifier.fillMaxSize()) {
                EdicionEnMapa(estado, acciones, reconocimiento = false, escuchando = false, onEscuchar = {})
            }
        }
    }

    @Test
    fun `deshacer, fusionar y dividir se ven, miden 48 dp y se pulsan en los dos temas`() {
        listOf(true, false).forEach { oscuro ->
            pedidas.clear()
            poner(
                EdicionMapaUiState(
                    editor = EditorEnMapa(curva.posicionM, curva, simplificadas = false, puedeFusionar = true),
                    parado = true,
                    deshacibles = 2,
                ),
                oscuro,
            )
            mapOf(
                ETIQUETA_MAPA_DESHACER to "Deshacer la última edición",
                ETIQUETA_EDITOR_FUSIONAR to "Fusionar con la siguiente",
                ETIQUETA_EDITOR_DIVIDIR to "Dividir en dos",
            ).forEach { (etiqueta, descripcion) ->
                val boton = banco.conEtiqueta(etiqueta)
                assertEquals("descripción de $etiqueta (oscuro=$oscuro)", descripcion, banco.descripcion(boton))
                assertTrue("$etiqueta mide ${boton.size} (oscuro=$oscuro)", boton.size.width >= 48 * DENSIDAD - 1f)
                assertTrue("$etiqueta mide ${boton.size} (oscuro=$oscuro)", boton.size.height >= 48 * DENSIDAD - 1f)
                banco.pulsar(boton)
            }
            assertEquals(listOf("deshacer", "fusionar", "dividir"), pedidas)
        }
    }

    @Test
    fun `sin nada que deshacer o conduciendo no hay boton, y la ultima nota no se fusiona`() {
        poner(EdicionMapaUiState(parado = true, deshacibles = 0), oscuro = true)
        assertFalse(banco.hay(ETIQUETA_MAPA_DESHACER))
        poner(EdicionMapaUiState(parado = false, deshacibles = 3), oscuro = false)
        assertFalse(banco.hay(ETIQUETA_MAPA_DESHACER))

        poner(
            EdicionMapaUiState(
                editor = EditorEnMapa(curva.posicionM, curva, simplificadas = false, puedeFusionar = false),
                parado = true,
            ),
            oscuro = false,
        )
        assertFalse(banco.hay(ETIQUETA_EDITOR_FUSIONAR))
        assertTrue(banco.hay(ETIQUETA_EDITOR_DIVIDIR))
    }
}
