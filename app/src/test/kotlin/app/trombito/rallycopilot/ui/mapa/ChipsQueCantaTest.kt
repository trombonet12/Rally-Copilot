package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import app.trombito.rallycopilot.domain.datos.DatosInstalados
import app.trombito.rallycopilot.domain.datos.EstadoDatosMapa
import app.trombito.rallycopilot.domain.datos.EstilosMapa
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.copiloto.AccionesCopiloto
import app.trombito.rallycopilot.ui.copiloto.CopilotoEnMapa
import app.trombito.rallycopilot.ui.copiloto.CopilotoUiState
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_AVISAR_INCIDENCIAS
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_AVISAR_RADARES
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_AVISAR_VELOCIDAD
import app.trombito.rallycopilot.ui.navegacion.NavegacionEnMapa
import app.trombito.rallycopilot.ui.navegacion.NavegacionUiState
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * La rejilla de iconos de «Qué canta» en la hoja subida a 392 dp y 440 dpi (el móvil de Joan): un chip por cada
 * tipo de aviso del cuaderno más autopista, radares, incidencias y velocidad, repartidos en grupos con título corto;
 * todos dentro de la hoja, pulsables (48 dp), con nombre y sin textos cortados, en tema oscuro y claro y con la
 * letra normal y a 1,3.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class ChipsQueCantaTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val datos = EstadoDatosMapa(instalados = DatosInstalados("2026.10.1", 1_000_000, conSatelite = false))
    private var copiloto by mutableStateOf(
        CopilotoUiState(cargado = true, voz = VozCopiloto.DAVEFX, modo = ModoCopiloto.SOLO_NOTAS),
    )
    private val avisos = mutableListOf<Pair<TipoAviso, Boolean>>()
    private val radaresMapa = mutableListOf<Boolean>()

    private val acciones =
        AccionesCopiloto(
            onAvisoVisible = { tipo, visible ->
                avisos += tipo to visible
                copiloto =
                    copiloto.copy(
                        tiposAvisoOcultos =
                            if (visible) copiloto.tiposAvisoOcultos - tipo else copiloto.tiposAvisoOcultos + tipo,
                    )
            },
            onAvisarRadares = { copiloto = copiloto.copy(avisarRadares = it) },
            onOcultarRadaresMapa = {
                radaresMapa += it
                copiloto = copiloto.copy(ocultarRadaresMapa = it)
            },
        )

    private fun abrir(
        oscuro: Boolean = true,
        letra: Float = 1f,
    ) {
        banco.poner {
            val densidad = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(densidad.density, fontScale = letra)) {
                RallyCopilotTheme(darkTheme = oscuro) {
                    MapaScreen(
                        estado = MapaUiState(cargando = false, datos = datos, estilos = EstilosMapa("{}", null)),
                        vista = EstadoVistaMapa(),
                        acciones = AccionesMapa(),
                        mapa = { _, m -> Box(m.fillMaxSize().testTag("mapa-falso")) },
                        navegacion = NavegacionEnMapa(NavegacionUiState(control = EstadoNavegacion.Libre(0L, 0.0))),
                        copiloto = CopilotoEnMapa(copiloto, acciones),
                    )
                }
            }
        }
        banco.pulsar(banco.conEtiqueta(ETIQUETA_DESPLEGABLE_ASA))
    }

    private fun etiquetasDeChips(): List<String> =
        banco.etiquetas(ETIQUETA_AVISO_TIPO_PREFIJO) +
            listOf(
                ETIQUETA_AVISAR_CRUCES,
                ETIQUETA_AVISAR_PUENTES,
                ETIQUETA_AVISAR_RESALTOS,
                ETIQUETA_AVISAR_RASANTES,
                ETIQUETA_AVISAR_ROTONDAS,
                ETIQUETA_AVISAR_SALIDAS_AUTOPISTA,
                ETIQUETA_AVISAR_RADARES,
                ETIQUETA_AVISAR_INCIDENCIAS,
                ETIQUETA_AVISAR_VELOCIDAD,
                ETIQUETA_MOSTRAR_EXPLORACION,
            )

    /** Los nombres se parten en dos líneas a propósito: cortado es perder líneas o llevar elipsis. */
    private fun corta(t: TextLayoutResult): Boolean =
        t.multiParagraph.didExceedMaxLines || (0 until t.lineCount).any { t.isLineEllipsized(it) }

    private fun textosCortados(): List<String> =
        banco
            .nodos()
            .filter { it.config.contains(SemanticsActions.GetTextLayoutResult) }
            .filter { nodo ->
                val resultados = mutableListOf<TextLayoutResult>()
                nodo.config
                    .getOrNull(SemanticsActions.GetTextLayoutResult)
                    ?.action
                    ?.invoke(resultados)
                resultados.any { corta(it) }
            }.map { banco.textos(it).toString() }

    /** Comprueba los chips que están dentro de la hoja ahora y devuelve los que aún quedan fuera de ella. */
    private fun comprobarVisibles(
        etiquetas: List<String>,
        raiz: Rect,
    ): List<String> {
        val hoja = banco.conEtiqueta(ETIQUETA_HOJA).boundsInRoot
        return etiquetas.filter { etiqueta ->
            val nodo = banco.conEtiqueta(etiqueta)
            val dentro = hoja.contains(nodo.boundsInRoot.center)
            if (dentro) {
                val caja = nodo.boundsInRoot
                assertTrue("$etiqueta sale de la pantalla", caja.left >= raiz.left && caja.right <= raiz.right)
                assertTrue("$etiqueta mide ${nodo.size}", nodo.size.width >= 132 && nodo.size.height >= 132)
                assertTrue("$etiqueta sin nombre", !banco.descripcion(nodo).isNullOrBlank())
            }
            !dentro
        }
    }

    @Test
    fun `hay un chip por cada tipo de aviso y estan todos dentro de la hoja con tamano tactil`() {
        listOf(true, false).forEach { oscuro ->
            abrir(oscuro)
            // Cinco tipos conservan su interruptor de siempre; el resto usa el prefijo de tipo.
            val porTipo = banco.etiquetas(ETIQUETA_AVISO_TIPO_PREFIJO).size
            assertEquals("oscuro=$oscuro", TipoAviso.entries.size - 5, porTipo)
            val raiz = banco.raiz().boundsInRoot
            val cabeza = banco.conEtiqueta(ETIQUETA_HOJA).boundsInRoot
            assertTrue("oscuro=$oscuro: la hoja sale de la pantalla: $cabeza vs $raiz", cabeza.top >= raiz.top)
            // El desplegable se desplaza dentro de la hoja: los chips de abajo se comprueban tras bajar.
            var pendientes = etiquetasDeChips()
            repeat(2) {
                pendientes = comprobarVisibles(pendientes, raiz)
                if (pendientes.isNotEmpty()) banco.desplazarAlFinal()
            }
            assertTrue("oscuro=$oscuro: fuera de la hoja incluso desplazando: $pendientes", pendientes.isEmpty())
            assertTrue("oscuro=$oscuro: cortados ${textosCortados()}", textosCortados().isEmpty())
            assertTrue(banco.pulsablesSinNombre().isEmpty())
        }
    }

    /** Una palabra partida entre dos líneas: la línea no acaba en espacio ni en salto. */
    private fun partida(t: TextLayoutResult): Boolean {
        val texto = t.layoutInput.text.text
        return (0 until t.lineCount - 1).any { texto.getOrNull(t.getLineEnd(it) - 1)?.isWhitespace() == false }
    }

    private fun palabrasPartidas(): List<String> =
        banco
            .nodos()
            .filter { it.config.contains(SemanticsActions.GetTextLayoutResult) }
            .filter { nodo ->
                val resultados = mutableListOf<TextLayoutResult>()
                nodo.config
                    .getOrNull(SemanticsActions.GetTextLayoutResult)
                    ?.action
                    ?.invoke(resultados)
                resultados.any { partida(it) }
            }.map { banco.textos(it).toString() }

    /** Los chips que debe haber bajo cada grupo, con las etiquetas de siempre de cada interruptor. */
    private fun chipsEsperados(): Map<GrupoQueCanta, List<String>> {
        fun tipo(t: TipoAviso) = ETIQUETA_AVISO_TIPO_PREFIJO + t.name.lowercase()
        return mapOf(
            GrupoQueCanta.VIGILANCIA to
                listOf(ETIQUETA_AVISAR_RADARES, ETIQUETA_AVISAR_INCIDENCIAS, ETIQUETA_AVISAR_VELOCIDAD),
            GrupoQueCanta.CARRETERA to
                listOf(
                    ETIQUETA_AVISAR_PUENTES,
                    tipo(TipoAviso.TUNEL),
                    ETIQUETA_AVISAR_ROTONDAS,
                    tipo(TipoAviso.ESTRECHA),
                    ETIQUETA_AVISAR_CRUCES,
                    ETIQUETA_AVISAR_SALIDAS_AUTOPISTA,
                ),
            GrupoQueCanta.SENALES to
                listOf(
                    tipo(TipoAviso.PASO_A_NIVEL),
                    tipo(TipoAviso.STOP),
                    tipo(TipoAviso.CEDA),
                    tipo(TipoAviso.SEMAFORO),
                    tipo(TipoAviso.PASO_PEATONES),
                    tipo(TipoAviso.CUIDADO),
                ),
            GrupoQueCanta.FIRME to
                listOf(
                    ETIQUETA_AVISAR_RESALTOS,
                    tipo(TipoAviso.BADEN),
                    tipo(TipoAviso.BANDAS_SONORAS),
                    ETIQUETA_AVISAR_RASANTES,
                    tipo(TipoAviso.CAMBIO_RASANTE),
                    tipo(TipoAviso.SALTO),
                    tipo(TipoAviso.COMPRESION),
                ),
            GrupoQueCanta.MAPA to listOf(ETIQUETA_MOSTRAR_EXPLORACION),
        )
    }

    private val titulos =
        mapOf(
            GrupoQueCanta.VIGILANCIA to "Vigilancia",
            GrupoQueCanta.CARRETERA to "Carretera",
            GrupoQueCanta.SENALES to "Señales",
            GrupoQueCanta.FIRME to "Firme y relieve",
            GrupoQueCanta.MAPA to "Mapa",
        )

    /** La caja del nodo sin el recorte de la hoja que se desplaza (`boundsInRoot` solo da lo que se ve ahora). */
    private fun cajaSinRecortar(nodo: SemanticsNode): Rect =
        Rect(nodo.positionInRoot, Size(nodo.size.width.toFloat(), nodo.size.height.toFloat()))

    private fun comprobarGrupos(
        oscuro: Boolean,
        letra: Float,
    ) {
        abrir(oscuro, letra)
        val esperados = chipsEsperados()
        val contexto = "oscuro=$oscuro letra=$letra"
        // Todos los chips están en un grupo, una sola vez, y no sobra ni falta ninguno.
        assertEquals(contexto, etiquetasDeChips().sorted(), esperados.values.flatten().sorted())
        assertEquals(contexto, GrupoQueCanta.entries.toSet(), esperados.keys)
        GrupoQueCanta.entries.forEach { grupo ->
            assertTrue("$contexto: falta el grupo $grupo", banco.hay(grupo.etiqueta))
            val caja = cajaSinRecortar(banco.conEtiqueta(grupo.etiqueta))
            assertTrue(
                "$contexto: el título de $grupo",
                titulos.getValue(grupo) in banco.textos(banco.conEtiqueta(grupo.etiqueta)),
            )
            esperados.getValue(grupo).forEach { etiqueta ->
                val centro = cajaSinRecortar(banco.conEtiqueta(etiqueta)).center
                assertTrue("$contexto: $etiqueta fuera de su grupo $grupo", caja.contains(centro))
            }
        }
        val grupos = GrupoQueCanta.entries.map { cajaSinRecortar(banco.conEtiqueta(it.etiqueta)) }
        grupos.zipWithNext().forEach { (arriba, abajo) ->
            assertTrue("$contexto: los grupos se pisan: $arriba vs $abajo", arriba.bottom <= abajo.top + 1f)
        }
        val raiz = banco.raiz().boundsInRoot
        grupos.forEach {
            assertTrue("$contexto: sale de la pantalla: $it", it.left >= raiz.left && it.right <= raiz.right)
        }
        assertTrue("$contexto: cortados ${textosCortados()}", textosCortados().isEmpty())
        assertTrue("$contexto: palabras partidas ${palabrasPartidas()}", palabrasPartidas().isEmpty())
        assertTrue(banco.pulsablesSinNombre().isEmpty())
    }

    @Test
    fun `cada grupo sale con su titulo y sus chips dentro, en oscuro y claro`() {
        comprobarGrupos(oscuro = true, letra = 1f)
        comprobarGrupos(oscuro = false, letra = 1f)
    }

    @Test
    fun `con la letra a 1,3 los grupos y sus chips siguen sin cortes en oscuro y claro`() {
        comprobarGrupos(oscuro = true, letra = 1.3f)
        comprobarGrupos(oscuro = false, letra = 1.3f)
    }

    @Test
    fun `agruparChips respeta el orden de los grupos y descarta los vacios`() {
        fun chip(
            etiqueta: String,
            grupo: GrupoQueCanta,
        ) = ChipQueCanta(etiqueta, IconoChip(), etiqueta, etiqueta, true, {}, grupo)

        val chips =
            listOf(
                chip("a", GrupoQueCanta.MAPA),
                chip("b", GrupoQueCanta.CARRETERA),
                chip("c", GrupoQueCanta.VIGILANCIA),
                chip("d", GrupoQueCanta.CARRETERA),
            )
        val grupos = agruparChips(chips)
        val orden = listOf(GrupoQueCanta.VIGILANCIA, GrupoQueCanta.CARRETERA, GrupoQueCanta.MAPA)
        assertEquals(orden, grupos.map { it.first })
        assertEquals(listOf("b", "d"), grupos[1].second.map { it.etiqueta })
    }

    @Test
    fun `cada tipo de aviso del cuaderno tiene grupo y ninguno cae en vigilancia ni en mapa`() {
        TipoAviso.entries.forEach {
            val grupo = grupoDeTipo(it)
            assertTrue("$it en $grupo", grupo != GrupoQueCanta.VIGILANCIA && grupo != GrupoQueCanta.MAPA)
        }
    }

    @Test
    fun `tocar un chip de tipo llama a onAvisoVisible y lo deja desactivado y otra vez activado`() {
        abrir()
        val etiqueta = ETIQUETA_AVISO_TIPO_PREFIJO + TipoAviso.TUNEL.name.lowercase()
        assertEquals("Activado", banco.descripcionEstado(etiqueta))
        banco.pulsar(banco.conEtiqueta(etiqueta))
        assertEquals(listOf(TipoAviso.TUNEL to false), avisos)
        assertEquals("Desactivado", banco.descripcionEstado(etiqueta))
        banco.pulsar(banco.conEtiqueta(etiqueta))
        assertEquals(listOf(TipoAviso.TUNEL to false, TipoAviso.TUNEL to true), avisos)
        assertEquals("Activado", banco.descripcionEstado(etiqueta))
    }

    @Test
    fun `con las rasantes apagadas los chips de cambio de rasante y salto salen apagados`() {
        copiloto = copiloto.copy(avisarRasantes = false)
        abrir()
        listOf(TipoAviso.CAMBIO_RASANTE, TipoAviso.SALTO).forEach {
            val etiqueta = ETIQUETA_AVISO_TIPO_PREFIJO + it.name.lowercase()
            assertEquals("$it", "Desactivado", banco.descripcionEstado(etiqueta))
        }
        assertEquals("Desactivado", banco.descripcionEstado(ETIQUETA_AVISAR_RASANTES))
    }

    @Test
    fun `el chip de radares apaga la voz y la capa del mapa juntas`() {
        abrir()
        banco.pulsar(banco.conEtiqueta(ETIQUETA_AVISAR_RADARES))
        assertEquals(listOf(true), radaresMapa)
        assertTrue(!copiloto.avisarRadares)
        assertEquals("Desactivado", banco.descripcionEstado(ETIQUETA_AVISAR_RADARES))
        banco.pulsar(banco.conEtiqueta(ETIQUETA_AVISAR_RADARES))
        assertEquals(listOf(true, false), radaresMapa)
        assertEquals("Activado", banco.descripcionEstado(ETIQUETA_AVISAR_RADARES))
    }
}
