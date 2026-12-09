package app.trombito.rallycopilot.ui.perfil

import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.domain.perfil.TableroPiloto
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.fuerzas.estiloDePrueba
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

class EstiloPerfilLogicaTest {
    @Test
    fun `la etiqueta de suavidad corta en 75 y en 50`() {
        assertEquals(EtiquetaSuavidad.SUAVE, etiquetaSuavidad(100))
        assertEquals(EtiquetaSuavidad.SUAVE, etiquetaSuavidad(75))
        assertEquals(EtiquetaSuavidad.NORMAL, etiquetaSuavidad(74))
        assertEquals(EtiquetaSuavidad.NORMAL, etiquetaSuavidad(50))
        assertEquals(EtiquetaSuavidad.BRUSCO, etiquetaSuavidad(49))
        assertEquals(EtiquetaSuavidad.BRUSCO, etiquetaSuavidad(0))
    }

    @Test
    fun `la frase del limite respeta hasta el 5 por ciento y avisa por encima del 20`() {
        assertEquals(FraseLimite.RESPETAS, fraseLimite(0f))
        assertEquals(FraseLimite.RESPETAS, fraseLimite(0.05f))
        assertNull(fraseLimite(0.06f))
        assertNull(fraseLimite(0.20f))
        assertEquals(FraseLimite.POR_ENCIMA, fraseLimite(0.21f))
    }

    @Test
    fun `las maniobras por 100 km necesitan al menos un kilometro`() {
        assertEquals(2.0, porCienKm(5, 250_000.0)!!, 1e-9)
        assertNull(porCienKm(1, 999.0))
        assertEquals(0.0, porCienKm(0, 1_000.0)!!, 1e-9)
    }
}

/** La sección «Estilo de conducción» del perfil a 392 dp y 440 dpi, en tema oscuro y claro. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h2400dp-440dpi")
class EstiloPerfilTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val estado =
        PerfilUiState(
            cargando = false,
            tablero = TableroPiloto(viajes = 3, kmTotales = 42.0, primerViajeMs = 1_000L),
            temporada = temporadaDePrueba(),
        )

    private fun poner(
        estilo: EstiloConduccion?,
        oscuro: Boolean,
    ) = banco.poner {
        RallyCopilotTheme(darkTheme = oscuro) {
            PerfilScreen(estado, AccionesPerfil(), pestanaInicial = PestanaPerfil.TEMPORADA, estilo = estilo)
        }
    }

    private fun textos(etiqueta: String) = banco.textos(banco.conEtiqueta(etiqueta))

    @Test
    fun `con datos enseña la suavidad en grande y su etiqueta`() {
        listOf(true, false).forEach { oscuro ->
            poner(estiloDePrueba(suavidad = 82), oscuro)
            assertEquals(listOf("82"), textos(ETIQUETA_ESTILO_SUAVIDAD))
            assertEquals(listOf("Suave"), textos(ETIQUETA_ESTILO_ETIQUETA))
            assertFalse(banco.hay(ETIQUETA_ESTILO_VACIO))
        }
    }

    @Test
    fun `la etiqueta cambia a Normal y a Brusco`() {
        poner(estiloDePrueba(suavidad = 60), oscuro = true)
        assertEquals(listOf("Normal"), textos(ETIQUETA_ESTILO_ETIQUETA))
        poner(estiloDePrueba(suavidad = 30), oscuro = false)
        assertEquals(listOf("Brusco"), textos(ETIQUETA_ESTILO_ETIQUETA))
    }

    @Test
    fun `enseña las maniobras por 100 km y los picos de G`() {
        poner(estiloDePrueba(), oscuro = true)
        assertEquals(listOf("2,0"), textos(ETIQUETA_ESTILO_FRENADAS))
        assertEquals(listOf("0,8"), textos(ETIQUETA_ESTILO_ACELERACIONES))
        assertEquals(listOf("4,0"), textos(ETIQUETA_ESTILO_CURVAS))
        assertEquals(listOf("0,52 g"), textos(ETIQUETA_ESTILO_PICO_FRENADA))
        assertEquals(listOf("0,31 g"), textos(ETIQUETA_ESTILO_PICO_ACELERACION))
        assertEquals(listOf("0,60 g"), textos(ETIQUETA_ESTILO_PICO_CURVA))
    }

    @Test
    fun `enseña el tiempo sobre el limite con su exceso medio y sin frase entre el 5 y el 20 por ciento`() {
        poner(estiloDePrueba(fraccionSobreLimite = 0.12f), oscuro = true)
        assertEquals(listOf("12 % del tiempo por encima del límite"), textos(ETIQUETA_ESTILO_LIMITE))
        assertEquals(listOf("Exceso medio: 7 km/h"), textos(ETIQUETA_ESTILO_EXCESO))
        assertFalse(banco.hay(ETIQUETA_ESTILO_FRASE))
    }

    @Test
    fun `con el 5 por ciento o menos dice que respetas los limites`() {
        poner(estiloDePrueba(fraccionSobreLimite = 0.03f), oscuro = false)
        assertEquals(listOf("Respetas los límites"), textos(ETIQUETA_ESTILO_FRASE))
    }

    @Test
    fun `con mas del 20 por ciento dice que sueles ir por encima`() {
        poner(estiloDePrueba(fraccionSobreLimite = 0.35f), oscuro = true)
        assertEquals(listOf("Sueles ir por encima del límite"), textos(ETIQUETA_ESTILO_FRASE))
        assertEquals(listOf("35 % del tiempo por encima del límite"), textos(ETIQUETA_ESTILO_LIMITE))
    }

    @Test
    fun `sin datos avisa de que hay que conducir un poco`() {
        listOf(true, false).forEach { oscuro ->
            poner(null, oscuro)
            assertTrue(banco.hay(ETIQUETA_ESTILO))
            assertEquals(listOf("Aún no hay datos: conduce un poco"), textos(ETIQUETA_ESTILO_VACIO))
            assertFalse(banco.hay(ETIQUETA_ESTILO_SUAVIDAD))
        }
    }

    @Test
    fun `la seccion va despues de la temporada`() {
        poner(estiloDePrueba(), oscuro = true)
        assertTrue(banco.hay(ETIQUETA_TEMPORADA_FICHA))
        val ficha = banco.conEtiqueta(ETIQUETA_TEMPORADA_FICHA).boundsInRoot
        val estilo = banco.conEtiqueta(ETIQUETA_ESTILO).boundsInRoot
        assertTrue("$estilo no va debajo de $ficha", estilo.top > ficha.top)
    }
}
