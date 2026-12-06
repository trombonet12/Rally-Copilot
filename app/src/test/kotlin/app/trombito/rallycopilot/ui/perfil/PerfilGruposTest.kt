package app.trombito.rallycopilot.ui.perfil

import app.trombito.rallycopilot.domain.perfil.TableroPiloto
import app.trombito.rallycopilot.domain.perfil.UltimoViaje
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

/** La entrada a los grupos de amigos desde el perfil, con y sin viajes. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp-xxhdpi")
class PerfilGruposTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    @Test
    fun `con viajes el tablero lleva la entrada a los grupos y la abre`() {
        var abiertos = 0
        val tablero =
            TableroPiloto(
                viajes = 3,
                kmTotales = 40.0,
                primerViajeMs = 1_762_000_000_000L,
                ultimoViaje = UltimoViaje(7L, 1_762_500_000_000L, 12_400.0, "Sóller"),
            )
        banco.poner {
            RallyCopilotTheme {
                PerfilScreen(
                    PerfilUiState(cargando = false, tablero = tablero),
                    AccionesPerfil(onVerGrupos = { abiertos++ }),
                    pestanaInicial = PestanaPerfil.TABLERO,
                )
            }
        }
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_VER_GRUPOS))
        assertEquals(1, abiertos)
        assertTrue("Grupos de amigos" in banco.textos(banco.conEtiqueta(ETIQUETA_PERFIL_VER_GRUPOS)))
    }

    @Test
    fun `sin viajes tambien se llega a los grupos`() {
        var abiertos = 0
        banco.poner {
            RallyCopilotTheme {
                PerfilScreen(PerfilUiState(cargando = false), AccionesPerfil(onVerGrupos = { abiertos++ }))
            }
        }
        assertTrue(banco.hay(ETIQUETA_PERFIL_VACIO))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_VER_GRUPOS))
        assertEquals(1, abiertos)
    }
}
