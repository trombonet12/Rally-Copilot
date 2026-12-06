package app.trombito.rallycopilot.ui.miscarreteras

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.trombito.rallycopilot.domain.tramos.FiltroTramos
import app.trombito.rallycopilot.domain.tramos.ResumenTramo
import app.trombito.rallycopilot.motor.analisis.CurvasPorGrado
import app.trombito.rallycopilot.motor.analisis.FichaCarretera
import app.trombito.rallycopilot.ui.RutaMisCarreteras
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ETIQUETA_SEGMENTO
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.comun.resumenFalso
import app.trombito.rallycopilot.ui.mistramos.AccionesMisTramos
import app.trombito.rallycopilot.ui.mistramos.ETIQUETA_FILTRO_PREFIJO
import app.trombito.rallycopilot.ui.mistramos.ETIQUETA_TRAMOS_DIBUJAR
import app.trombito.rallycopilot.ui.mistramos.ETIQUETA_TRAMOS_IMPORTAR
import app.trombito.rallycopilot.ui.mistramos.ETIQUETA_TRAMOS_LISTA
import app.trombito.rallycopilot.ui.mistramos.ETIQUETA_TRAMOS_VACIO
import app.trombito.rallycopilot.ui.mistramos.MisTramosUiState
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

private const val ETIQUETA_MAPA_FALSO = "mapa-falso-pestanas"

/** «Mis carreteras» con pestañas Mapa, Tramos y Viajes: qué se ve en cada una y qué filtro pide a la lista. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp-xxhdpi")
class PestanasCarreterasTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val mapaFalso: MapaDelCalor = { _, _, _, modificador ->
        Box(modificador.fillMaxSize().testTag(ETIQUETA_MAPA_FALSO))
    }
    private val ma10 =
        FichaCarretera("MA10", "Ma-10", "Carretera de Valldemossa", 6, 86_000.0, CurvasPorGrado.VACIO, null)
    private val carreteras =
        MisCarreterasUiState(cargando = false, recorridos = 4, fichas = listOf(ma10))
    private val escorca = resumenFalso("a", "Ma-2141 · Escorca", favorito = true)
    private val viaje = resumenFalso("j1", "Palma → Manacor")

    private fun tramos(
        filtro: FiltroTramos,
        vararg lista: ResumenTramo,
    ) = MisTramosUiState(cargando = false, filtro = filtro, tramos = lista.toList())

    private fun poner(
        pestana: PestanaCarreteras,
        tramos: MisTramosUiState,
        accionesTramos: AccionesMisTramos = AccionesMisTramos(onImportar = {}, onDibujar = {}),
        accionesCarreteras: AccionesMisCarreteras = AccionesMisCarreteras(),
        onPestana: (PestanaCarreteras) -> Unit = {},
    ) = banco.poner {
        RallyCopilotTheme {
            MisCarreterasPestanasScreen(
                pestana = pestana,
                onPestana = onPestana,
                carreteras = carreteras,
                accionesCarreteras = accionesCarreteras,
                tramos = tramos,
                accionesTramos = accionesTramos,
                mapa = mapaFalso,
            )
        }
    }

    private fun seleccionada(indice: Int) =
        banco.conEtiqueta("$ETIQUETA_SEGMENTO$indice").config.getOrNull(SemanticsProperties.Selected)

    @Test
    fun `hay tres pestanas en orden Mapa Tramos Viajes y el titulo es Mis carreteras`() {
        poner(PestanaCarreteras.MAPA, tramos(FiltroTramos.TODOS))
        listOf("Mapa", "Tramos", "Viajes").forEachIndexed { indice, texto ->
            assertTrue(texto in banco.textos(banco.conEtiqueta("$ETIQUETA_SEGMENTO$indice")))
        }
        assertEquals(true, seleccionada(0))
        assertEquals(false, seleccionada(1))
        assertTrue("MIS CARRETERAS" in banco.todosLosTextos())
        assertFalse("MIS TRAMOS" in banco.todosLosTextos())
    }

    @Test
    fun `la pestana Mapa lleva el mapa de calor y la ficha de cada carretera y no los botones de crear`() {
        poner(PestanaCarreteras.MAPA, tramos(FiltroTramos.TODOS))
        assertTrue(banco.hay(ETIQUETA_CARRETERAS_LISTA))
        assertTrue(banco.hay(ETIQUETA_CARRETERAS_TARJETA_PREFIJO + "MA10"))
        assertFalse(banco.hay(ETIQUETA_TRAMOS_LISTA))
        assertFalse(banco.hay(ETIQUETA_TRAMOS_IMPORTAR))
        assertFalse(banco.hay(ETIQUETA_TRAMOS_DIBUJAR))
    }

    @Test
    fun `la pestana Tramos lleva la lista, solo Todos y Favoritos y los botones de importar y dibujar`() {
        poner(PestanaCarreteras.TRAMOS, tramos(FiltroTramos.TODOS, escorca))
        assertEquals(true, seleccionada(1))
        assertTrue(banco.hay(ETIQUETA_TRAMOS_LISTA))
        assertFalse(banco.hay(ETIQUETA_CARRETERAS_LISTA))
        assertEquals(
            listOf("tramos-filtro-todos", "tramos-filtro-favoritos"),
            banco.etiquetas(ETIQUETA_FILTRO_PREFIJO),
        )
        assertTrue(banco.hay(ETIQUETA_TRAMOS_IMPORTAR))
        assertTrue(banco.hay(ETIQUETA_TRAMOS_DIBUJAR))
    }

    @Test
    fun `la pestana Viajes lleva los viajes sin filtros ni botones de crear`() {
        poner(PestanaCarreteras.VIAJES, tramos(FiltroTramos.VIAJES, viaje))
        assertEquals(true, seleccionada(2))
        assertTrue(banco.hay(ETIQUETA_TRAMOS_LISTA))
        assertTrue(banco.etiquetas(ETIQUETA_FILTRO_PREFIJO).isEmpty())
        assertFalse(banco.hay(ETIQUETA_TRAMOS_IMPORTAR))
        assertFalse(banco.hay(ETIQUETA_TRAMOS_DIBUJAR))
    }

    @Test
    fun `sin viajes la pestana Viajes lo cuenta con su estado vacio`() {
        poner(PestanaCarreteras.VIAJES, tramos(FiltroTramos.VIAJES))
        assertTrue(banco.hay(ETIQUETA_TRAMOS_VACIO))
        assertTrue("Aún no tienes viajes" in banco.todosLosTextos())
    }

    @Test
    fun `mientras la lista cambia de filtro la pestana se ve cargando y no la lista de la otra`() {
        // Pestaña Viajes, pero la lista aún trae el filtro Todos: no se enseña (sería la de los tramos).
        poner(PestanaCarreteras.VIAJES, tramos(FiltroTramos.TODOS, escorca))
        assertFalse(banco.hay(ETIQUETA_TRAMOS_LISTA))
        assertFalse(banco.hay("tramo-fila-a"))
    }

    @Test
    fun `tocar una pestana la notifica y un tramo o una carretera abren su pantalla`() {
        val pestanas = mutableListOf<PestanaCarreteras>()
        val fichas = mutableListOf<String>()
        poner(
            PestanaCarreteras.MAPA,
            tramos(FiltroTramos.TODOS),
            accionesCarreteras = AccionesMisCarreteras(onFicha = { fichas += it }),
            onPestana = { pestanas += it },
        )
        banco.pulsar(banco.conEtiqueta("${ETIQUETA_SEGMENTO}1"))
        banco.pulsar(banco.conEtiqueta("${ETIQUETA_SEGMENTO}2"))
        assertEquals(listOf(PestanaCarreteras.TRAMOS, PestanaCarreteras.VIAJES), pestanas)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_CARRETERAS_TARJETA_PREFIJO + "MA10"))
        assertEquals(listOf("MA10"), fichas)
    }

    @Test
    fun `cambiar de pestana en la pantalla enseña el contenido de cada una`() {
        var pestana by mutableStateOf(PestanaCarreteras.MAPA)
        var filtro by mutableStateOf(FiltroTramos.TODOS)
        banco.poner {
            RallyCopilotTheme {
                MisCarreterasPestanasScreen(
                    pestana = pestana,
                    onPestana = {
                        pestana = it
                        filtroAlElegirPestana(it, filtro)?.let { nuevo -> filtro = nuevo }
                    },
                    carreteras = carreteras,
                    accionesCarreteras = AccionesMisCarreteras(),
                    tramos = tramos(filtro, escorca, viaje),
                    accionesTramos = AccionesMisTramos(),
                    mapa = mapaFalso,
                )
            }
        }
        assertTrue(banco.hay(ETIQUETA_CARRETERAS_LISTA))
        banco.pulsar(banco.conEtiqueta("${ETIQUETA_SEGMENTO}2"))
        banco.esperar(500)
        assertEquals(FiltroTramos.VIAJES, filtro)
        assertTrue(banco.hay(ETIQUETA_TRAMOS_LISTA))
        banco.pulsar(banco.conEtiqueta("${ETIQUETA_SEGMENTO}1"))
        banco.esperar(500)
        assertEquals(FiltroTramos.TODOS, filtro)
        assertEquals(listOf("tramos-filtro-todos", "tramos-filtro-favoritos"), banco.etiquetas(ETIQUETA_FILTRO_PREFIJO))
    }

    @Test
    fun `el filtro que pide cada pestana a la lista de tramos`() {
        assertNull(filtroAlElegirPestana(PestanaCarreteras.MAPA, FiltroTramos.VIAJES))
        assertEquals(FiltroTramos.VIAJES, filtroAlElegirPestana(PestanaCarreteras.VIAJES, FiltroTramos.TODOS))
        assertEquals(FiltroTramos.VIAJES, filtroAlElegirPestana(PestanaCarreteras.VIAJES, FiltroTramos.FAVORITOS))
        assertNull(filtroAlElegirPestana(PestanaCarreteras.VIAJES, FiltroTramos.VIAJES))
        assertEquals(FiltroTramos.TODOS, filtroAlElegirPestana(PestanaCarreteras.TRAMOS, FiltroTramos.VIAJES))
        assertEquals(FiltroTramos.TODOS, filtroAlElegirPestana(PestanaCarreteras.TRAMOS, FiltroTramos.REPETIDOS))
        assertNull(filtroAlElegirPestana(PestanaCarreteras.TRAMOS, FiltroTramos.FAVORITOS))
        assertNull(filtroAlElegirPestana(PestanaCarreteras.TRAMOS, FiltroTramos.TODOS))
    }

    @Composable
    private fun Navegacion(inicial: RutaMisCarreteras) {
        val nav = rememberNavController()
        NavHost(nav, startDestination = inicial) {
            composable<RutaMisCarreteras> { entrada ->
                val pestana = entrada.toRoute<RutaMisCarreteras>().pestana
                MisCarreterasPestanasScreen(
                    pestana = pestana,
                    onPestana = { nav.navigate(RutaMisCarreteras(it)) },
                    carreteras = carreteras,
                    accionesCarreteras = AccionesMisCarreteras(),
                    tramos =
                        tramos(
                            if (pestana == PestanaCarreteras.VIAJES) FiltroTramos.VIAJES else FiltroTramos.TODOS,
                            escorca,
                        ),
                    accionesTramos = AccionesMisTramos(),
                    mapa = mapaFalso,
                )
            }
        }
    }

    @Test
    fun `la ruta lleva la pestana con la que se abre, por defecto el mapa`() {
        assertEquals(PestanaCarreteras.MAPA, RutaMisCarreteras().pestana)
        banco.poner { RallyCopilotTheme { Navegacion(RutaMisCarreteras(PestanaCarreteras.VIAJES)) } }
        assertEquals(true, seleccionada(2))
        assertTrue(banco.hay(ETIQUETA_TRAMOS_LISTA))
    }

    @Test
    fun `navegar a otra pestana por la ruta abre esa pestana`() {
        banco.poner { RallyCopilotTheme { Navegacion(RutaMisCarreteras()) } }
        assertTrue(banco.hay(ETIQUETA_CARRETERAS_LISTA))
        banco.pulsar(banco.conEtiqueta("${ETIQUETA_SEGMENTO}1"))
        banco.esperar(1_000)
        assertEquals(true, seleccionada(1))
        assertTrue(banco.hay(ETIQUETA_TRAMOS_LISTA))
    }
}
