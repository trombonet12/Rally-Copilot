package app.trombito.rallycopilot.ui.miscarreteras

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.trombito.rallycopilot.motor.analisis.CurvasPorGrado
import app.trombito.rallycopilot.motor.analisis.FichaCarretera
import app.trombito.rallycopilot.motor.analisis.Marcha
import app.trombito.rallycopilot.motor.analisis.OrdenCarreteras
import app.trombito.rallycopilot.motor.analisis.SentidoCarretera
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.RutaFichaCarretera
import app.trombito.rallycopilot.ui.RutaMisCarreteras
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ETIQUETA_CARGANDO
import app.trombito.rallycopilot.ui.comun.ETIQUETA_SEGMENTO
import app.trombito.rallycopilot.ui.comun.ETIQUETA_VOLVER
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.mapa.ModoCalor
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val ETIQUETA_MAPA_FALSO = "mapa-falso"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp-xxhdpi")
class MisCarreterasScreenTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val trazos =
        listOf(
            TrazoCarretera(listOf(PuntoGeo(39.6, 2.9), PuntoGeo(39.61, 2.92)), pasadas = 1),
            TrazoCarretera(listOf(PuntoGeo(39.61, 2.92), PuntoGeo(39.63, 2.95)), pasadas = 12, velMediaKmh = 62.0),
        )
    private val ma10 =
        FichaCarretera(
            id = "MA10",
            ref = "Ma-10",
            nombre = "Carretera de Valldemossa",
            viajes = 6,
            metros = 86_000.0,
            curvas = CurvasPorGrado(listOf(100, 200, 150, 90, 40, 20), escuadras = 3, horquillas = 5),
            ultimaVezMs = 1_700_000_000_000L,
            creciente = SentidoCarretera(4, Marcha(40_000.0, 2_400_000L)),
            decreciente = SentidoCarretera(3, Marcha(40_000.0, 2_700_000L)),
        )
    private val camino =
        FichaCarretera("~CAMIDESACALOBRA", null, "Camí de Sa Calobra", 1, 850.0, CurvasPorGrado.VACIO, null)
    private val lleno =
        MisCarreterasUiState(
            cargando = false,
            recorridos = 4,
            curvas = CurvasPorGrado(listOf(1, 2, 3, 4, 5, 6), escuadras = 2, horquillas = 7),
            trazos = trazos,
            fichas = listOf(ma10, camino),
        )

    private val mapaFalso: MapaDelCalor = { _, _, _, modificador ->
        Box(modificador.fillMaxSize().testTag(ETIQUETA_MAPA_FALSO))
    }

    private fun poner(
        estado: MisCarreterasUiState,
        acciones: AccionesMisCarreteras = AccionesMisCarreteras(),
    ) = banco.poner { RallyCopilotTheme { MisCarreterasScreen(estado, acciones, mapa = mapaFalso) } }

    private fun filaCurvas(clave: String) =
        banco.descripcion(banco.conEtiqueta("$ETIQUETA_CARRETERAS_CURVAS_FILA_PREFIJO$clave"))

    private fun fila(id: String) = banco.conEtiqueta("$ETIQUETA_CARRETERAS_TARJETA_PREFIJO$id")

    private fun tarjeta(id: String) = banco.textos(fila(id))

    @Test
    fun `sin estilo de mapa dibuja el mapa de calor sin base con su leyenda y el conmutador`() {
        poner(lleno)
        assertTrue(banco.hay(ETIQUETA_CARRETERAS_MAPA))
        assertFalse(banco.hay(ETIQUETA_CARRETERAS_MAPA_BASE))
        assertFalse(banco.hay(ETIQUETA_CARRETERAS_MAPA_AVISO))
        assertTrue(banco.hay(ETIQUETA_CARRETERAS_LEYENDA))
        assertTrue(banco.hay(ETIQUETA_CARRETERAS_MODO))
    }

    @Test
    fun `con estilo de mapa usa el mapa de MapLibre en lugar del dibujo sin base`() {
        poner(lleno.copy(estiloMapaJson = "{}"))
        assertTrue(banco.hay(ETIQUETA_CARRETERAS_MAPA_BASE))
        assertTrue(banco.hay(ETIQUETA_MAPA_FALSO))
        assertFalse(banco.hay(ETIQUETA_CARRETERAS_MAPA))
    }

    @Test
    fun `en modo velocidad la leyenda es la de velocidad`() {
        poner(lleno.copy(modoCalor = ModoCalor.VELOCIDAD))
        assertTrue(banco.hay(ETIQUETA_CARRETERAS_LEYENDA_VELOCIDAD))
        assertFalse(banco.hay(ETIQUETA_CARRETERAS_LEYENDA))
    }

    @Test
    fun `el conmutador del mapa avisa del modo elegido`() {
        val modos = mutableListOf<ModoCalor>()
        poner(lleno, AccionesMisCarreteras(onModo = { modos += it }))
        val modo = banco.conEtiqueta(ETIQUETA_CARRETERAS_MODO)
        banco.pulsar(banco.pulsableConTexto("Velocidad", dentroDe = modo))
        assertEquals(listOf(ModoCalor.VELOCIDAD), modos)
        assertTrue(banco.textos(modo).containsAll(listOf("Uso", "Velocidad")))
    }

    @Test
    fun `la fila de la carretera da placa, kilometros y pasadas sin frase de resumen`() {
        poner(lleno)
        val textos = tarjeta("MA10")
        assertTrue("Ma-10" in textos)
        assertTrue("86,0 km" in textos)
        assertTrue("×6" in textos)
        // Ni la frase larga de antes ni «Última vez» ni la línea del nombre: la placa ya dice cuál es.
        assertFalse(textos.any { it.contains(" en 6 viajes") || it.startsWith("Última vez") })
        assertFalse("Carretera de Valldemossa" in textos)
        val descripciones = banco.nodos().mapNotNull { banco.descripcion(it) }
        assertTrue("Ma-10 Carretera de Valldemossa, 86,0 km, 6 viajes" in descripciones)
    }

    @Test
    fun `la cifra destacada de la fila sigue al orden elegido`() {
        poner(lleno.copy(orden = OrdenCarreteras.CURVAS))
        // 608 curvas en 86 km = 7,1 curvas/km; los kilómetros pasan a ser la segunda cifra.
        assertTrue(tarjeta("MA10").containsAll(listOf("Ma-10", "7,1 c/km", "86,0 km")))
        assertFalse("×6" in tarjeta("MA10"))
        poner(lleno.copy(orden = OrdenCarreteras.RECIENTE))
        assertTrue(formatoFechaCorta(ma10.ultimaVezMs!!) in tarjeta("MA10"))
        assertTrue("86,0 km" in tarjeta("MA10"))
    }

    @Test
    fun `las calles van plegadas en un grupo con su contador y se despliegan al tocarlo`() {
        poner(lleno)
        assertFalse(banco.hay(ETIQUETA_CARRETERAS_TARJETA_PREFIJO + "~CAMIDESACALOBRA"))
        val grupo = banco.conEtiqueta(ETIQUETA_CARRETERAS_CALLES)
        assertTrue("Calles · 1" in banco.textos(grupo))
        assertEquals("Plegado", banco.descripcionEstado(ETIQUETA_CARRETERAS_CALLES))
        banco.pulsar(grupo)
        banco.esperar(500)
        val textos = tarjeta("~CAMIDESACALOBRA")
        assertTrue("Camí de Sa Calobra" in textos)
        assertTrue("850 m" in textos)
        assertEquals("Desplegado", banco.descripcionEstado(ETIQUETA_CARRETERAS_CALLES))
    }

    @Test
    fun `sin calles no hay grupo`() {
        poner(lleno.copy(fichas = listOf(ma10)))
        assertFalse(banco.hay(ETIQUETA_CARRETERAS_CALLES))
    }

    @Test
    fun `las carreteras con referencia van antes que las calles y la barra mide el orden activo`() {
        val calle = camino.copy(metros = 90_000.0)
        val (conRef, calles) = separarCalles(listOf(calle, ma10))
        assertEquals(listOf(ma10), conRef)
        assertEquals(listOf(calle), calles)
        val escala = EscalaFilas.de(listOf(ma10, calle))
        assertEquals(86_000.0 / 90_000.0, fraccionDeFila(ma10, OrdenCarreteras.USO, escala).toDouble(), 0.001)
        assertEquals(1f, fraccionDeFila(calle, OrdenCarreteras.USO, escala), 0f)
        // Sin curvas ni kilómetros suficientes, la barra de curvas queda vacía.
        assertEquals(0f, fraccionDeFila(calle, OrdenCarreteras.CURVAS, escala), 0f)
    }

    @Test
    fun `tocar la fila abre la ficha con el id de la carretera`() {
        val abiertas = mutableListOf<String>()
        poner(lleno, AccionesMisCarreteras(onFicha = { abiertas += it }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_CARRETERAS_TARJETA_PREFIJO + "MA10"))
        assertEquals(listOf("MA10"), abiertas)
    }

    @Test
    fun `el orden se elige con el selector y no hay frase de ayuda`() {
        val ordenes = mutableListOf<OrdenCarreteras>()
        poner(lleno, AccionesMisCarreteras(onOrden = { ordenes += it }))
        val todos = banco.todosLosTextos()
        assertFalse(todos.any { it.startsWith("Ordenadas por") })
        assertFalse("Tus carreteras" in todos)
        banco.pulsar(banco.pulsableConTexto("Curvas", dentroDe = banco.conEtiqueta(ETIQUETA_CARRETERAS_ORDEN)))
        assertEquals(listOf(OrdenCarreteras.CURVAS), ordenes)
    }

    @Test
    fun `no repite la distancia total ni los recorridos del perfil`() {
        poner(lleno)
        val textos = banco.todosLosTextos()
        assertFalse("Distancia total" in textos)
        assertFalse("Recorridos" in textos)
    }

    @Test
    fun `las ocho columnas de curvas describen cada categoria`() {
        poner(lleno)
        assertEquals("Grado 3: 3 curvas", filaCurvas("g3"))
        assertEquals("Escuadra: 2 curvas", filaCurvas("escuadra"))
        assertEquals("Horquilla: 7 curvas", filaCurvas("horquilla"))
        assertEquals(8, banco.etiquetas(ETIQUETA_CARRETERAS_CURVAS_FILA_PREFIJO).size)
        assertFalse("1 = la más cerrada · 6 = la más suave" in banco.todosLosTextos())
    }

    @Test
    fun `sin vias el mapa avisa en lugar de dibujar y no hay conmutador`() {
        poner(lleno.copy(trazos = emptyList(), fichas = emptyList(), hayVias = false))
        assertTrue(banco.hay(ETIQUETA_CARRETERAS_MAPA_AVISO))
        assertFalse(banco.hay(ETIQUETA_CARRETERAS_LEYENDA))
        assertFalse(banco.hay(ETIQUETA_CARRETERAS_MODO))
        val aviso = banco.textos(banco.conEtiqueta(ETIQUETA_CARRETERAS_MAPA)).first()
        assertTrue("Faltan los datos de carreteras de Mallorca" in aviso)
    }

    @Test
    fun `sin fichas no ensena la lista ni el selector de orden`() {
        poner(lleno.copy(fichas = emptyList()))
        assertFalse(banco.hay(ETIQUETA_CARRETERAS_ORDEN))
        assertTrue(banco.hay(ETIQUETA_CARRETERAS_CURVAS))
    }

    @Test
    fun `cargando ensena el indicador`() {
        poner(MisCarreterasUiState())
        assertTrue(banco.hay(ETIQUETA_CARGANDO))
        assertFalse(banco.hay(ETIQUETA_CARRETERAS_LISTA))
    }

    @Test
    fun `sin recorridos ensena el estado vacio`() {
        poner(MisCarreterasUiState(cargando = false))
        assertTrue(banco.hay(ETIQUETA_CARRETERAS_VACIO))
        assertFalse(banco.hay(ETIQUETA_CARRETERAS_LISTA))
    }

    @Test
    fun `un fallo ensena el estado de error`() {
        poner(MisCarreterasUiState(cargando = false, error = true))
        assertTrue(banco.hay(ETIQUETA_CARRETERAS_ERROR))
    }

    @Test
    fun `volver llama a la accion`() {
        var volvio = 0
        poner(lleno, AccionesMisCarreteras(onVolver = { volvio++ }))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOLVER))
        assertEquals(1, volvio)
    }

    @Test
    fun `todos los botones tienen nombre para TalkBack y los segmentos existen`() {
        poner(lleno)
        assertTrue(banco.pulsablesSinNombre().isEmpty())
        assertTrue(banco.hay("${ETIQUETA_SEGMENTO}0"))
    }

    @Test
    fun `los niveles de la escala parten en 1, 2, 5 y 10`() {
        assertEquals(NivelUso.UNA, NivelUso.de(1))
        assertEquals(NivelUso.POCAS, NivelUso.de(4))
        assertEquals(NivelUso.VARIAS, NivelUso.de(5))
        assertEquals(NivelUso.VARIAS, NivelUso.de(9))
        assertEquals(NivelUso.MUCHAS, NivelUso.de(10))
        assertEquals(NivelUso.MUCHAS, NivelUso.de(250))
    }

    @Test
    fun `en el dibujo sin base cada modo da su estilo y sin velocidad sale gris`() {
        val rapida = TrazoCarretera(emptyList(), pasadas = 1, velMediaKmh = 110.0)
        val lenta = TrazoCarretera(emptyList(), pasadas = 1, velMediaKmh = 20.0)
        val sinDato = TrazoCarretera(emptyList(), pasadas = 1)
        assertEquals(NivelUso.UNA.color, estiloDeTrazo(rapida, ModoCalor.USO).color)
        assertTrue(estiloDeTrazo(rapida, ModoCalor.VELOCIDAD).color != estiloDeTrazo(lenta, ModoCalor.VELOCIDAD).color)
        assertEquals(0, estiloDeTrazo(sinDato, ModoCalor.VELOCIDAD).orden)
        assertTrue(estiloDeTrazo(rapida, ModoCalor.VELOCIDAD).orden > estiloDeTrazo(lenta, ModoCalor.VELOCIDAD).orden)
    }

    @Composable
    private fun Navegacion() {
        val nav = rememberNavController()
        NavHost(nav, startDestination = RutaMisCarreteras()) {
            composable<RutaMisCarreteras> {
                MisCarreterasScreen(
                    lleno,
                    AccionesMisCarreteras(onFicha = { nav.navigate(RutaFichaCarretera(it)) }),
                    mapa = mapaFalso,
                )
            }
            composable<RutaFichaCarretera> {
                FichaCarreteraScreen(
                    FichaCarreteraUiState(cargando = false, ficha = ma10),
                    AccionesFichaCarretera(onVolver = { nav.popBackStack() }),
                    mapa = mapaFalso,
                )
            }
        }
    }

    @Test
    fun `la tarjeta de una carretera abre su ficha y volver regresa a la lista`() {
        banco.poner { RallyCopilotTheme { Navegacion() } }
        banco.pulsar(banco.conEtiqueta(ETIQUETA_CARRETERAS_TARJETA_PREFIJO + "MA10"))
        banco.esperar(1_000)
        assertTrue(banco.hay(ETIQUETA_FICHA_LISTA))
        assertFalse(banco.hay(ETIQUETA_CARRETERAS_LISTA))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_VOLVER))
        banco.esperar(1_000)
        assertTrue(banco.hay(ETIQUETA_CARRETERAS_LISTA))
    }
}
