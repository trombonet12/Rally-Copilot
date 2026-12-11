package app.trombito.rallycopilot.ui.perfil

import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.comun.etiquetaPrueba
import app.trombito.rallycopilot.ui.comun.pulsablesPequenos
import app.trombito.rallycopilot.ui.perfil.vitrina.ETIQUETA_ESTANTE_RESUMEN
import app.trombito.rallycopilot.ui.perfil.vitrina.ETIQUETA_ESTANTE_TROFEO
import app.trombito.rallycopilot.ui.perfil.vitrina.textosCortados
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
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
 * El perfil con todos los datos y cifras largas, a 440 dpi (el móvil de Joan) en tema oscuro y claro y en Todo y en
 * Este mes: el mapa de calor, las columnas de curvas, la rosa G rotulada, las vías, las carreteras, el estante y los
 * récords, sin textos cortados, con objetivos de 48 dp y con nombre para TalkBack.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h2400dp-440dpi")
class PerfilCompletoTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val estado =
        PerfilUiState(cargando = false, tablero = tableroRico(), temporada = temporadaRica())
    private val conduccion = conduccionRica()
    private val estilo = estiloRico()
    private val combinaciones = listOf(true, false).flatMap { oscuro -> PeriodoKpi.entries.map { oscuro to it } }

    private fun poner(
        oscuro: Boolean,
        periodo: PeriodoKpi = PeriodoKpi.TODO,
        acciones: AccionesPerfil = AccionesPerfil(),
    ) {
        banco.poner {
            RallyCopilotTheme(darkTheme = oscuro) {
                PerfilScreen(estado.copy(periodo = periodo), acciones, estilo = estilo, conduccion = conduccion)
            }
        }
    }

    @Test
    fun `se componen todos los bloques con sus partes en los dos temas`() {
        combinaciones.forEach { (oscuro, periodo) ->
            poner(oscuro, periodo)
            val donde = "oscuro=$oscuro, $periodo"
            listOf(
                ETIQUETA_PERFIL_CABECERA,
                ETIQUETA_PERFIL_ANILLO,
                ETIQUETA_PERFIL_NIVEL,
                ETIQUETA_PERFIL_FALTAN,
                ETIQUETA_PERFIL_RACHA,
                ETIQUETA_PERFIL_TROFEOS,
                ETIQUETA_PERFIL_ULTIMO_VIAJE,
                ETIQUETA_PERFIL_ACTIVIDAD,
                ETIQUETA_PERFIL_SEMANAS,
                ETIQUETA_PERFIL_CALOR,
                ETIQUETA_CONDUCE,
                ETIQUETA_CONDUCE_SUAVIDAD,
                ETIQUETA_CONDUCE_ROSA,
                ETIQUETA_CONDUCE_LIMITE,
                ETIQUETA_CONDUCE_VIAS,
                ETIQUETA_CONDUCE_CURVAS,
                ETIQUETA_PERFIL_VITRINA,
                ETIQUETA_ESTANTE_RESUMEN,
                ETIQUETA_PERFIL_RECORDS,
                ETIQUETA_PERFIL_CARRETERAS,
            ).forEach { assertTrue("$donde: falta $it", banco.hay(it)) }
            assertEquals(donde, 3, banco.etiquetas(ETIQUETA_CONDUCE_PICO).size)
            assertEquals(donde, 8, banco.etiquetas(ETIQUETA_CONDUCE_CURVAS_GRADO).size)
        }
    }

    @Test
    fun `los records son tres filas, las carreteras cinco y solo con referencia`() {
        poner(oscuro = true)
        assertEquals(3, banco.etiquetas(ETIQUETA_PERFIL_RECORD).size)
        val carreteras = banco.etiquetas(ETIQUETA_PERFIL_CARRETERA)
        assertEquals(5, carreteras.size)
        assertFalse(carreteras.any { "Carrer" in it })
        // El encabezado cuenta tramos con récord (5), como las filas: no los récords batidos.
        assertTrue("5" in banco.textos(banco.conEtiqueta(ETIQUETA_PERFIL_RECORDS)))
    }

    @Test
    fun `el mapa de calor lee a TalkBack cuando mas conduces`() {
        poner(oscuro = false)
        val lectura = banco.descripcion(banco.conEtiqueta(ETIQUETA_PERFIL_CALOR)).orEmpty()
        // La celda 12 es la franja de mediodía del sábado (franja 1, día 5): índice 12 = 1 * 7 + 5.
        assertTrue(lectura, "sábados" in lectura && "a mediodía" in lectura && "123" in lectura)
    }

    @Test
    fun `el contador de como conduces son los kilometros con G y no los viajes`() {
        poner(oscuro = true)
        val textos = banco.textos(banco.conEtiqueta(ETIQUETA_CONDUCE))
        assertTrue(textos.toString(), textos.any { it.endsWith("con G") && "km" in it })
        assertFalse(textos.toString(), textos.any { it.contains("viajes con G") })
    }

    @Test
    fun `la rosa va rotulada por maniobra y no es diminuta`() {
        poner(oscuro = true)
        val rosa = banco.conEtiqueta(ETIQUETA_CONDUCE_ROSA)
        assertTrue(banco.textos(rosa).isNotEmpty())
        assertTrue("ancho ${rosa.size}", rosa.size.width >= 200 * 2.75f * 0.99f)
    }

    @Test
    fun `ningun texto sale cortado con cifras largas`() {
        combinaciones.forEach { (oscuro, periodo) ->
            poner(oscuro, periodo)
            val cortados = banco.textosCortados()
            assertTrue("oscuro=$oscuro, $periodo: cortados $cortados", cortados.isEmpty())
        }
    }

    @Test
    fun `todo lo pulsable mide 48 dp y tiene nombre para TalkBack en los dos temas`() {
        combinaciones.forEach { (oscuro, periodo) ->
            poner(oscuro, periodo)
            val pequenos = banco.pulsablesPequenos()
            assertTrue("oscuro=$oscuro, $periodo: de menos de 48 dp $pequenos", pequenos.isEmpty())
            val sinNombre = banco.pulsablesSinNombre().map { it.etiquetaPrueba() }
            assertTrue("oscuro=$oscuro, $periodo: sin nombre $sinNombre", sinNombre.isEmpty())
        }
    }

    @Test
    fun `el estante tiene encabezado con Ver y cada trofeo abre su detalle`() {
        val vitrinas = mutableListOf<Unit>()
        val trofeos = mutableListOf<String>()
        poner(
            oscuro = true,
            acciones = AccionesPerfil(onVerVitrinas = { vitrinas += Unit }, onVerTrofeo = { trofeos += it }),
        )
        assertTrue(banco.hay(ETIQUETA_PERFIL_VER_VITRINAS))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_VER_VITRINAS))
        assertEquals(1, vitrinas.size)
        val primero = banco.etiquetas(ETIQUETA_ESTANTE_TROFEO).first()
        banco.pulsar(banco.conEtiqueta(primero))
        assertEquals(listOf(primero.removePrefix(ETIQUETA_ESTANTE_TROFEO)), trofeos)
    }

    @Test
    fun `los Ver de records y de carreteras abren su destino`() {
        var records = 0
        var carreteras = 0
        poner(
            oscuro = false,
            acciones = AccionesPerfil(onVerRecords = { records++ }, onVerCarreteras = { carreteras++ }),
        )
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_VER_RECORDS))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_VER_CARRETERAS_BLOQUE))
        assertEquals(listOf(1, 1), listOf(records, carreteras))
    }

    @Test
    fun `cambiar a Este mes con datos mensuales pone cifras reales y deltas`() {
        poner(oscuro = true, periodo = PeriodoKpi.MES)
        val horas = banco.textos(banco.conEtiqueta(ETIQUETA_PERFIL_KPI + "horas"))
        assertTrue(horas.toString(), "345,5" in horas)
        assertTrue("66" in banco.textos(banco.conEtiqueta(ETIQUETA_PERFIL_KPI + "ritmo")))
        // Las horas bajan de 1.234,5 a 345,5: un 72 % menos, en rojo.
        assertTrue(horas.toString(), "72 %" in horas)
    }
}
