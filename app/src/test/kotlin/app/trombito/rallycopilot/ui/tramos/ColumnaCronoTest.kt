package app.trombito.rallycopilot.ui.tramos

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.PuestoProvisional
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.TipoCorte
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
import kotlin.math.abs

private const val DENSIDAD = 2.75f
private const val ETIQUETA_HUECO = "hueco-de-prueba"

/**
 * La columna del tramo de la ruta guiada a 392 dp y 440 dpi, en claro y oscuro: una línea fina con marcas de sector y
 * tu posición que ocupa casi todo el hueco y está centrada en él, sin caja ni cifras en reposo; al cerrar un sector
 * salen unos segundos su parcial, el delta con color y el puesto del grupo, y luego se retiran. También el panel del
 * modo libre y el HUD completo, que siguen como siempre.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class ColumnaCronoTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()
    private val conParciales =
        cronoConocido(parciales = listOf(sector(1, -300L), sector(2, 1_200L))).copy(deltaMediaMs = -400L)
    private val conTercero = cronoConocido(parciales = listOf(sector(1, -300L), sector(2, 1_200L), sector(3, 800L)))
    private var crono: CronoEnCurso? by mutableStateOf(null)

    @Suppress("LongParameterList") // las variantes de la prueba: estilo, tamaño, grupo, tema y alto del hueco
    private fun poner(
        inicial: CronoEnCurso?,
        estilo: EstiloCrono,
        compacto: Boolean = false,
        puesto: PuestoProvisional? = null,
        oscuro: Boolean = true,
        hueco: Dp = 500.dp,
    ) {
        crono = inicial
        banco.poner {
            RallyCopilotTheme(darkTheme = oscuro) {
                CompositionLocalProvider(
                    LocalEstiloCrono provides estilo,
                    LocalPuestoProvisional provides remember { mutableStateOf(puesto) },
                ) {
                    Box(Modifier.fillMaxWidth().height(hueco).testTag(ETIQUETA_HUECO)) {
                        CronoSuperior(crono, compacto = compacto, reloj = { AHORA_PRUEBA_MS })
                    }
                }
            }
        }
    }

    private fun textos(etiqueta: String) = banco.textos(banco.conEtiqueta(etiqueta))

    private fun hueco() = banco.conEtiqueta(ETIQUETA_HUECO).boundsInRoot

    private fun barra() = banco.conEtiqueta(ETIQUETA_CRONO_BARRA).boundsInRoot

    private fun comprobarBarraGrandeYCentrada(minimo: Float = 0.8f) {
        val hueco = hueco()
        val barra = barra()
        assertTrue("la barra ocupa casi todo el hueco: $barra vs $hueco", barra.height >= minimo * hueco.height)
        val cabe = barra.top >= hueco.top && barra.bottom <= hueco.bottom
        assertTrue("la barra cabe en el hueco: $barra vs $hueco", cabe)
        val descentrado = abs(barra.center.y - hueco.center.y)
        assertTrue("la barra está centrada en el hueco: $barra vs $hueco", descentrado <= 1.5f)
    }

    private fun sinCifras() {
        assertTrue("sin cifras en reposo: ${banco.todosLosTextos()}", banco.todosLosTextos().isEmpty())
        assertFalse(banco.hay(ETIQUETA_CRONO_TIEMPO))
        assertFalse(banco.hay(ETIQUETA_CRONO_DELTA))
        assertFalse(banco.hay(ETIQUETA_CRONO_PUESTO))
        assertFalse(banco.hay(ETIQUETA_CRONO_DATOS))
    }

    @Test
    fun `guiado en reposo es solo una linea con marcas, sin cifras ni HUD ancho ni parciales`() {
        poner(conParciales, EstiloCrono.GUIADO)
        assertTrue(banco.hay(ETIQUETA_CRONO_COLUMNA))
        assertTrue(banco.hay(ETIQUETA_CRONO_BARRA))
        assertFalse(banco.hay(ETIQUETA_CRONO_HUD))
        sinCifras()
        assertTrue(banco.etiquetas(ETIQUETA_CRONO_PARCIAL_PREFIJO).isEmpty())
        assertFalse(banco.hay(ETIQUETA_CRONO_DELTA_MEDIA))
        assertFalse(banco.hay(ETIQUETA_CRONO_ROTULO))
    }

    @Test
    fun `la barra mide casi todo el hueco y esta centrada en el, en oscuro y en claro`() {
        listOf(true, false).forEach { oscuro ->
            poner(conParciales, EstiloCrono.GUIADO, oscuro = oscuro)
            comprobarBarraGrandeYCentrada()
        }
    }

    @Test
    fun `con otro alto de hueco la barra sigue ocupandolo y centrada`() {
        poner(conParciales, EstiloCrono.GUIADO, hueco = 320.dp)
        comprobarBarraGrandeYCentrada()
    }

    @Test
    fun `la linea es fina y vertical, pegada al borde y sin caja`() {
        poner(conParciales, EstiloCrono.GUIADO)
        val columna = banco.conEtiqueta(ETIQUETA_CRONO_COLUMNA).boundsInRoot
        val barra = barra()
        assertTrue("fina: $barra", barra.width <= 28 * DENSIDAD)
        assertTrue("vertical: $barra", barra.height > barra.width * 10)
        assertTrue("estrecha en reposo: $columna", columna.width <= 28 * DENSIDAD)
        assertTrue("pegada a la izquierda: $columna", columna.left <= 4 * DENSIDAD)
        assertTrue("la columna ocupa el alto del hueco", columna.height >= 0.99f * hueco().height)
    }

    @Test
    fun `TalkBack lee el cronometro y el progreso de la columna`() {
        poner(conParciales, EstiloCrono.GUIADO)
        val lectura = banco.nodos().mapNotNull { banco.descripcion(it) }
        assertTrue(lectura.any { it.startsWith("Cronómetro del tramo: 2 minutos 30,4 segundos") })
        assertTrue(lectura.any { it.startsWith("Progreso del tramo") })
    }

    @Test
    fun `en apaisado el concepto es el mismo, adaptado a poca altura`() {
        poner(conParciales, EstiloCrono.GUIADO, compacto = true, hueco = 110.dp)
        comprobarBarraGrandeYCentrada()
        sinCifras()
        assertTrue("sigue siendo vertical", barra().height > barra().width * 3)
    }

    @Test
    fun `la salida pendiente no enseña nada de datos`() {
        poner(conParciales.copy(enMarcha = false), EstiloCrono.GUIADO)
        assertTrue(banco.hay(ETIQUETA_CRONO_BARRA))
        sinCifras()
        val lectura = banco.nodos().mapNotNull { banco.descripcion(it) }
        assertTrue(lectura.any { it.startsWith("Cronómetro de la conducción: listo") })
    }

    @Test
    fun `en libre el HUD es resumido, sin parciales ni media pero con delta y barra`() {
        poner(conParciales, EstiloCrono.LIBRE)
        assertTrue(banco.hay(ETIQUETA_CRONO_HUD))
        assertFalse(banco.hay(ETIQUETA_CRONO_COLUMNA))
        assertEquals(listOf("02:30,4"), textos(ETIQUETA_CRONO_TIEMPO))
        assertEquals(listOf("▲ +1,2"), textos(ETIQUETA_CRONO_DELTA))
        assertTrue(banco.hay(ETIQUETA_CRONO_BARRA))
        assertTrue(banco.etiquetas(ETIQUETA_CRONO_PARCIAL_PREFIJO).isEmpty())
        assertFalse(banco.hay(ETIQUETA_CRONO_DELTA_MEDIA))
    }

    @Test
    fun `el HUD completo de siempre sigue con parciales y media`() {
        poner(conParciales, EstiloCrono.COMPLETO)
        assertTrue(banco.hay(ETIQUETA_CRONO_HUD))
        assertTrue(banco.hay(ETIQUETA_CRONO_PARCIAL_PREFIJO + "S1"))
        assertTrue(banco.hay(ETIQUETA_CRONO_DELTA_MEDIA))
    }

    @Test
    fun `con un subtramo la columna dice de que trozo es`() {
        poner(cronoConSubtramo(), EstiloCrono.GUIADO)
        assertTrue(banco.hay(ETIQUETA_CRONO_COLUMNA))
        val lectura = banco.nodos().mapNotNull { banco.descripcion(it) }
        assertTrue(lectura.any { it.contains("Subtramo") })
        sinCifras()
    }

    @Test
    fun `sin tramo conocido no hay columna, solo el cronometro pequeno del panel`() {
        poner(cronoSinReferencia(), EstiloCrono.GUIADO)
        assertFalse(banco.hay(ETIQUETA_CRONO_COLUMNA))
    }

    @Test
    fun `se pintan tantas marcas como sectores y microsectores tiene el tramo`() {
        val segmento = checkNotNull(conParciales.segmento)
        val marcas = marcasDeLinea(segmento)
        assertEquals(3, marcas.count { it.tipo == TipoCorte.SECTOR })
        assertEquals(2, marcas.count { it.tipo == TipoCorte.MICROSECTOR })
        assertEquals(segmento.sectoresM.size + segmento.microsectoresM.size, marcas.size)
        // Los ya cerrados llevan el color de su delta; los pendientes, neutros.
        val sectores = marcas.filter { it.tipo == TipoCorte.SECTOR }
        assertEquals(listOf(SignoDelta.MEJOR, SignoDelta.PEOR), sectores.take(2).map { it.signo })
        assertEquals(null, sectores.last().signo)
    }

    @Test
    fun `un subtramo con referencia pinta tambien todos sus cortes`() {
        val segmento = checkNotNull(cronoConSubtramo().segmento)
        assertEquals(segmento.sectoresM.size + segmento.microsectoresM.size, marcasDeLinea(segmento).size)
        assertEquals(5, marcasDeLinea(segmento).size)
    }

    // Los datos del sector recién cerrado.

    @Test
    fun `al cerrar un sector salen junto a su marca el parcial y el delta con color, y luego se retiran`() {
        poner(conParciales, EstiloCrono.GUIADO)
        assertFalse("al montar no sale el que ya estaba", banco.hay(ETIQUETA_CRONO_DATOS))
        crono = conTercero
        banco.esperar(ENTRADA_DATOS_MS)
        assertTrue(banco.hay(ETIQUETA_CRONO_DATOS))
        assertEquals(listOf("S3", "00:40,0", "▲ +0,8"), textos(ETIQUETA_CRONO_DATOS))
        assertEquals(listOf("▲ +0,8"), textos(ETIQUETA_CRONO_DELTA))
        val lectura = banco.nodos().mapNotNull { banco.descripcion(it) }
        assertTrue(lectura.any { it.startsWith("Sector 3: más") })
        banco.esperar(DURACION_DATOS_SECTOR_MS - ENTRADA_DATOS_MS - 500L)
        assertTrue("sigue visible hasta los 4,5 s", banco.hay(ETIQUETA_CRONO_DATOS))
        banco.esperar(1_500L)
        assertFalse("se retira solo", banco.hay(ETIQUETA_CRONO_DATOS))
        sinCifras()
    }

    @Test
    fun `los datos salen a la derecha de la barra y a la altura de su marca, dentro del hueco`() {
        poner(conParciales, EstiloCrono.GUIADO)
        crono = conTercero
        banco.esperar(ENTRADA_DATOS_MS)
        val datos = banco.conEtiqueta(ETIQUETA_CRONO_DATOS).boundsInRoot
        val barra = barra()
        val hueco = hueco()
        assertTrue("a la derecha de la barra: $datos vs $barra", datos.left >= barra.right)
        assertTrue("dentro del hueco: $datos vs $hueco", datos.top >= hueco.top && datos.bottom <= hueco.bottom)
        // El sector 3 cierra a 3000 de 3990 m: tres cuartos hacia arriba de la barra.
        val marcaY = barra.bottom - barra.height * (3_000f / 3_990f)
        assertTrue("a la altura de su marca: $datos vs y=$marcaY", abs(datos.center.y - marcaY) <= 6 * DENSIDAD)
    }

    @Test
    fun `un microsector no saca datos, solo los sectores`() {
        poner(conParciales, EstiloCrono.GUIADO)
        crono = cronoConocido(parciales = conParciales.parciales + micro(1, 500L))
        banco.esperar(ENTRADA_DATOS_MS)
        assertFalse(banco.hay(ETIQUETA_CRONO_DATOS))
    }

    private val puestoProvisional =
        PuestoProvisional("c1", "Amigos", 2, 3, 1_400L, Miembro("autor-ana", "Ana", 0xFF2E7D32.toInt()))

    @Test
    fun `con grupo el puesto sale solo con los datos del sector, sin recuadro`() {
        poner(conParciales, EstiloCrono.GUIADO, puesto = puestoProvisional)
        assertFalse("en reposo no hay puesto", banco.hay(ETIQUETA_CRONO_PUESTO))
        crono = conTercero
        banco.esperar(ENTRADA_DATOS_MS)
        assertEquals(listOf("P2 ·", "+1,4"), textos(ETIQUETA_CRONO_PUESTO))
        val delta = banco.conEtiqueta(ETIQUETA_CRONO_DELTA).boundsInRoot
        val puesto = banco.conEtiqueta(ETIQUETA_CRONO_PUESTO).boundsInRoot
        assertTrue("el puesto va bajo el delta: $puesto vs $delta", puesto.top >= delta.bottom)
        banco.esperar(DURACION_DATOS_SECTOR_MS + 1_000L)
        assertFalse(banco.hay(ETIQUETA_CRONO_PUESTO))
    }

    @Test
    fun `sin grupo no hay puesto ni al cerrar un sector`() {
        poner(conParciales, EstiloCrono.GUIADO)
        crono = conTercero
        banco.esperar(ENTRADA_DATOS_MS)
        assertFalse(banco.hay(ETIQUETA_CRONO_PUESTO))
    }

    @Test
    fun `en claro y oscuro los datos salen igual y la columna no se mueve`() {
        listOf(true, false).forEach { oscuro ->
            poner(conParciales, EstiloCrono.GUIADO, oscuro = oscuro)
            val antes = barra()
            crono = conTercero
            banco.esperar(ENTRADA_DATOS_MS)
            assertTrue("oscuro=$oscuro", banco.hay(ETIQUETA_CRONO_DATOS))
            assertEquals("la barra no se mueve al salir los datos (oscuro=$oscuro)", antes, barra())
        }
    }

    @Test
    fun `con el puesto en apaisado los datos caben en el hueco`() {
        poner(conParciales, EstiloCrono.GUIADO, compacto = true, hueco = 110.dp, puesto = puestoProvisional)
        crono = conTercero
        banco.esperar(ENTRADA_DATOS_MS)
        val datos = banco.conEtiqueta(ETIQUETA_CRONO_DATOS).boundsInRoot
        val hueco = hueco()
        assertTrue("dentro del hueco: $datos vs $hueco", datos.top >= hueco.top && datos.bottom <= hueco.bottom)
    }
}

/** Lo que tarda en entrar la animación de los datos (con holgura). */
private const val ENTRADA_DATOS_MS = 400L
