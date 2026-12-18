package app.trombito.rallycopilot.ui.perfil

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.domain.perfil.TableroPiloto
import app.trombito.rallycopilot.domain.perfil.UltimoViaje
import app.trombito.rallycopilot.motor.analisis.ResumenMes
import app.trombito.rallycopilot.motor.analisis.RitmoViaje
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ETIQUETA_SEGMENTO
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.perfil.vitrina.textosCortados
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.YearMonth

/**
 * El perfil único a 440 dpi (el móvil de Joan) en tema oscuro y claro: todos los bloques, el conmutador Todo / Este
 * mes, compartir como icono de la barra con su hoja, los estados y que no haya textos cortados ni objetivos pequeños.
 * Pantalla alta: la lista perezosa solo compone lo que cabe.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h2400dp-440dpi")
class PerfilUnicoTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val tablero =
        TableroPiloto(
            viajes = 3,
            kmTotales = 420.0,
            primerViajeMs = diaMs(3),
            ultimoViaje = UltimoViaje(7L, diaMs(17), 12_400.0, "Sóller"),
            ritmoKmh = 66,
            ritmoUltimoViaje = RitmoViaje(62, 66, -4),
        )
    private val conDatos = PerfilUiState(cargando = false, tablero = tablero, temporada = temporadaDePrueba())

    private val estilo =
        EstiloConduccion(
            segundos = 3_600L,
            distanciaM = 42_000.0,
            maxFrenadaG = 0.42f,
            maxAceleracionG = 0.28f,
            maxLateralG = 0.40f,
            frenadasBruscas = 3,
            aceleracionesBruscas = 1,
            curvasBruscas = 2,
            fraccionSobreLimite = 0.12f,
            excesoMedioKmh = 7f,
            suavidad = 82,
        )

    private val resumenMes = checkNotNull(conDatos.temporada).temporada.resumenMes

    private val temas = listOf(true, false)

    private fun poner(
        oscuro: Boolean,
        estado: PerfilUiState = conDatos,
        acciones: AccionesPerfil = AccionesPerfil(),
        estiloConduccion: EstiloConduccion? = estilo,
    ) {
        banco.poner {
            RallyCopilotTheme(darkTheme = oscuro) { PerfilScreen(estado, acciones, estilo = estiloConduccion) }
        }
    }

    private fun etiqueta(nodo: SemanticsNode) = nodo.config.getOrNull(SemanticsProperties.TestTag).orEmpty()

    @Test
    fun `una sola pantalla con todos los bloques en los dos temas`() {
        temas.forEach { oscuro ->
            poner(oscuro)
            listOf(
                ETIQUETA_PERFIL_CABECERA,
                ETIQUETA_PERFIL_PERIODO,
                ETIQUETA_PERFIL_ULTIMO_VIAJE,
                ETIQUETA_PERFIL_ACTIVIDAD,
                ETIQUETA_CONDUCE,
                ETIQUETA_PERFIL_RECORDS,
                ETIQUETA_PERFIL_VER_VIAJES,
                ETIQUETA_PERFIL_VER_CARRETERAS,
                ETIQUETA_PERFIL_VER_GRUPOS,
            ).forEach { assertTrue("oscuro=$oscuro: falta $it", banco.hay(it)) }
            TipoKpi.entries.forEach {
                assertTrue("oscuro=$oscuro: falta la cifra $it", banco.hay(ETIQUETA_PERFIL_KPI + it.name.lowercase()))
            }
            // Ya no hay pestañas Temporada / Tablero: el único selector es el de Todo / Este mes.
            assertEquals(2, banco.etiquetas(ETIQUETA_SEGMENTO).size)
        }
    }

    @Test
    fun `la cabecera dice el nivel y las cifras de Todo son los acumulados`() {
        poner(oscuro = true)
        assertTrue(banco.textos(banco.conEtiqueta(ETIQUETA_PERFIL_NIVEL)).single().isNotBlank())
        assertTrue("420" in banco.textos(banco.conEtiqueta(ETIQUETA_PERFIL_KPI + "km")))
        assertTrue("3" in banco.textos(banco.conEtiqueta(ETIQUETA_PERFIL_KPI + "viajes")))
        assertTrue("66" in banco.textos(banco.conEtiqueta(ETIQUETA_PERFIL_KPI + "ritmo")))
    }

    @Test
    fun `el conmutador avisa del periodo elegido`() {
        val elegidos = mutableListOf<PeriodoKpi>()
        poner(oscuro = true, acciones = AccionesPerfil(onPeriodo = { elegidos += it }))
        val todo = banco.conEtiqueta("${ETIQUETA_SEGMENTO}0")
        assertEquals(true, todo.config.getOrNull(SemanticsProperties.Selected))
        banco.pulsar(banco.conEtiqueta("${ETIQUETA_SEGMENTO}1"))
        assertEquals(listOf(PeriodoKpi.MES), elegidos)
    }

    @Test
    fun `en Este mes lo que aun no se mide sale con un guion y no inventado`() {
        temas.forEach { oscuro ->
            poner(oscuro, estado = conDatos.copy(periodo = PeriodoKpi.MES))
            val sinDato = "–"
            listOf("horas", "ritmo", "curvas").forEach {
                assertTrue("oscuro=$oscuro: $it", sinDato in banco.textos(banco.conEtiqueta(ETIQUETA_PERFIL_KPI + it)))
            }
            assertEquals(
                true,
                banco.conEtiqueta("${ETIQUETA_SEGMENTO}1").config.getOrNull(SemanticsProperties.Selected),
            )
        }
    }

    @Test
    fun `el ultimo viaje abre su resumen`() {
        val abiertos = mutableListOf<Long>()
        poner(oscuro = true, acciones = AccionesPerfil(onVerViaje = { abiertos += it }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_ULTIMO_VIAJE))
        assertEquals(listOf(7L), abiertos)
    }

    @Test
    fun `los accesos abren viajes, carreteras y grupos`() {
        var viajes = 0
        var carreteras = 0
        var grupos = 0
        poner(
            oscuro = false,
            acciones =
                AccionesPerfil(
                    onVerViajes = { viajes++ },
                    onVerCarreteras = { carreteras++ },
                    onVerGrupos = { grupos++ },
                ),
        )
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_VER_VIAJES))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_VER_CARRETERAS))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_VER_GRUPOS))
        assertEquals(listOf(1, 1, 1), listOf(viajes, carreteras, grupos))
    }

    @Test
    fun `los records abren los tramos desde su Ver`() {
        var abiertos = 0
        poner(oscuro = true, acciones = AccionesPerfil(onVerRecords = { abiertos++ }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_VER_RECORDS))
        assertEquals(1, abiertos)
    }

    @Test
    fun `compartir es un icono de la barra que abre la hoja con el mes`() {
        val compartidos = mutableListOf<ResumenMes>()
        temas.forEach { oscuro ->
            compartidos.clear()
            poner(oscuro, acciones = AccionesPerfil(onCompartirMes = { compartidos += it }))
            val icono = banco.conEtiqueta(ETIQUETA_PERFIL_COMPARTIR)
            assertEquals("Compartir el resumen del mes", banco.descripcion(icono))
            assertFalse(banco.hay(ETIQUETA_PERFIL_HOJA_COMPARTIR))
            banco.pulsar(icono)
            assertTrue("oscuro=$oscuro: no abre la hoja", banco.hay(ETIQUETA_PERFIL_HOJA_COMPARTIR))
            banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_HOJA_BOTON))
            assertEquals(listOf(resumenMes), compartidos)
        }
    }

    @Test
    fun `la hoja deja elegir el mes y comparte el mes elegido`() {
        val octubre = YearMonth.of(2026, 10)
        val estado = conDatos.copy(temporada = temporadaDosMeses())
        val elegidos = mutableListOf<YearMonth>()
        val compartidos = mutableListOf<ResumenMes>()
        banco.poner {
            RallyCopilotTheme {
                PerfilScreen(
                    estado.copy(mesPoster = octubre),
                    AccionesPerfil(onMesPoster = { elegidos += it }, onCompartirMes = { compartidos += it }),
                    estilo = estilo,
                )
            }
        }
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_COMPARTIR))
        assertTrue(banco.textos(banco.conEtiqueta(ETIQUETA_PERFIL_HOJA_MES)).single().startsWith("octubre"))
        // Octubre es el primer mes: no hay anterior y sí siguiente (noviembre).
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_HOJA_MES_ANTERIOR))
        assertTrue(elegidos.isEmpty())
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_HOJA_MES_SIGUIENTE))
        assertEquals(listOf(YearMonth.of(2026, 11)), elegidos)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_HOJA_BOTON))
        assertEquals(listOf(octubre), compartidos.map { it.mes })
    }

    @Test
    fun `con un solo mes la hoja no enseña selector`() {
        poner(oscuro = true)
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_COMPARTIR))
        assertTrue(banco.hay(ETIQUETA_PERFIL_HOJA_COMPARTIR))
        assertFalse(banco.hay(ETIQUETA_PERFIL_HOJA_MES))
    }

    @Test
    fun `en la hoja un fallo de imagen se avisa`() {
        banco.poner {
            RallyCopilotTheme { PerfilScreen(conDatos, AccionesPerfil(), falloCompartir = true, estilo = estilo) }
        }
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_COMPARTIR))
        assertTrue(banco.hay(ETIQUETA_PERFIL_HOJA_FALLO))
    }

    @Test
    fun `sin viajes, cargando o con error no hay nada que compartir`() {
        listOf(
            PerfilUiState(cargando = true) to ETIQUETA_PERFIL_CARGANDO,
            PerfilUiState(cargando = false) to ETIQUETA_PERFIL_VACIO,
            PerfilUiState(cargando = false, error = true) to ETIQUETA_PERFIL_ERROR,
            PerfilUiState(cargando = false, tablero = tablero, temporadaError = true) to
                ETIQUETA_PERFIL_TEMPORADA_ERROR,
        ).forEach { (estado, esperada) ->
            temas.forEach { oscuro ->
                poner(oscuro, estado = estado)
                assertTrue("oscuro=$oscuro: falta $esperada", banco.hay(esperada))
                assertFalse("oscuro=$oscuro: $esperada comparte", banco.hay(ETIQUETA_PERFIL_COMPARTIR))
            }
        }
    }

    @Test
    fun `el perfil vacio sigue dando entrada a los grupos`() {
        var grupos = 0
        poner(
            oscuro = true,
            estado = PerfilUiState(cargando = false),
            acciones = AccionesPerfil(onVerGrupos = { grupos++ }),
        )
        banco.pulsar(banco.conEtiqueta(ETIQUETA_PERFIL_VER_GRUPOS))
        assertEquals(1, grupos)
    }

    @Test
    fun `sin estilo de conduccion el bloque lo dice en una linea`() {
        poner(oscuro = true, estiloConduccion = null)
        assertTrue(banco.hay(ETIQUETA_CONDUCE_VACIO))
        poner(oscuro = true)
        assertFalse(banco.hay(ETIQUETA_CONDUCE_VACIO))
        assertEquals(listOf("82"), banco.textos(banco.conEtiqueta(ETIQUETA_CONDUCE_SUAVIDAD)))
    }

    @Test
    fun `ningun texto sale cortado en los dos temas`() {
        temas.forEach { oscuro ->
            listOf(PeriodoKpi.TODO, PeriodoKpi.MES).forEach { periodo ->
                poner(oscuro, estado = conDatos.copy(periodo = periodo))
                val cortados = banco.textosCortados()
                assertTrue("oscuro=$oscuro, $periodo: cortados $cortados", cortados.isEmpty())
            }
        }
    }

    @Test
    fun `todo lo pulsable mide al menos 48 dp y tiene nombre para TalkBack`() {
        val densidad =
            RuntimeEnvironment
                .getApplication()
                .resources.displayMetrics.density
        val minimoPx = 48 * densidad
        temas.forEach { oscuro ->
            poner(oscuro)
            val pequenos =
                banco.nodos().filter { banco.esPulsable(it) && it.size.height < minimoPx - 1 }.map(::etiqueta)
            assertTrue("oscuro=$oscuro: objetivos de menos de 48 dp $pequenos", pequenos.isEmpty())
            val sinNombre = banco.pulsablesSinNombre().map(::etiqueta)
            assertTrue("oscuro=$oscuro: sin nombre para TalkBack $sinNombre", sinNombre.isEmpty())
        }
    }
}
