package app.trombito.rallycopilot.ui.comun

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.motor.fuerzas.AcumuladorPicos
import app.trombito.rallycopilot.motor.fuerzas.MuestraG
import app.trombito.rallycopilot.motor.fuerzas.PicoG
import app.trombito.rallycopilot.motor.fuerzas.TipoPicoG
import app.trombito.rallycopilot.motor.geo.PuntoGeo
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
import kotlin.math.abs
import app.trombito.rallycopilot.motor.fuerzas.RosaG as RosaMotor

/**
 * La rosa de fuerzas G: sectores, signo de las curvas (la rosa es de fuerza sentida), rótulos de maniobra, picos y
 * descripción para TalkBack. La rosa del motor es la fuente de verdad del lado de cada maniobra.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h2400dp-440dpi")
class RosaGTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private fun texto(id: Int) = RuntimeEnvironment.getApplication().getString(id)

    private fun picoDe(
        longitudinalG: Float,
        lateralG: Float,
    ): PicoG {
        val acumulador = AcumuladorPicos()
        acumulador.registrar(MuestraG(longitudinalG, lateralG, 0L), 0.0, PuntoGeo(39.6, 2.9))
        return acumulador.picos().single()
    }

    private val picos =
        listOf(
            PicoG(TipoPicoG.FRENADA_EN_CURVA_DERECHA, 0.43, 720.0, 39.61, 2.91),
            PicoG(TipoPicoG.CURVA_IZQUIERDA, 0.39, 1_620.0, 39.62, 2.93),
            PicoG(TipoPicoG.ACELERACION, 0.24, 180.0, 39.60, 2.90),
        )

    private val celdaCaliente = RosaMotor.FRENADA_IZQUIERDA * RosaMotor.NIVELES + 1
    private val rosa = RosaMotor(List(RosaMotor.CELDAS) { if (it == celdaCaliente) 30.0 else 0.0 })

    private fun frase(dir: Int) = texto(checkNotNull(textoManiobraDeSector(dir)))

    @Test
    fun `el sector de cada pico es el mismo en el que el motor cuenta esa fuerza`() {
        // Frenar es longitudinal negativa; el lateral positivo es hacia la derecha (curva a la izquierda).
        listOf(
            -0.3f to 0f,
            0.3f to 0f,
            0f to 0.3f,
            0f to -0.3f,
            -0.3f to 0.3f,
            -0.3f to -0.3f,
        ).forEach { (longitudinal, lateral) ->
            val pico = picoDe(longitudinal, lateral)
            val celda = checkNotNull(RosaMotor.indiceCelda(longitudinal.toDouble(), lateral.toDouble()))
            val dir = celda / RosaMotor.NIVELES
            assertEquals("$longitudinal, $lateral: ${pico.tipo}", dir, sectorDePico(pico.tipo))
            assertEquals(maniobrasDeSector(dir), maniobrasDePico(pico.tipo))
        }
    }

    @Test
    fun `el motor cuenta la curva a la izquierda a la derecha pero la rosa la pinta a la izquierda`() {
        // Marco de la maniobra: el sector del motor (G sentida) se espeja al dibujar; el eje longitudinal no cambia.
        val celda = checkNotNull(RosaMotor.indiceCelda(0.0, 0.3)) // curva a la izquierda: la fuerza empuja a la derecha
        assertEquals(RosaMotor.DERECHA, celda / RosaMotor.NIVELES)
        assertEquals(RosaMotor.IZQUIERDA, sectorDibujado(RosaMotor.DERECHA))
        assertEquals(RosaMotor.DERECHA, sectorDibujado(RosaMotor.IZQUIERDA))
        assertEquals(RosaMotor.FRENADA, sectorDibujado(RosaMotor.FRENADA))
        assertEquals(RosaMotor.ACELERACION, sectorDibujado(RosaMotor.ACELERACION))
        // Frenar con la fuerza sentida a la derecha (curva a la izquierda) va arriba a la izquierda.
        assertEquals(RosaMotor.FRENADA_IZQUIERDA, sectorDibujado(RosaMotor.FRENADA_DERECHA))
        assertEquals(RosaMotor.ACELERACION_DERECHA, sectorDibujado(RosaMotor.ACELERACION_IZQUIERDA))
        assertEquals(RosaMotor.IZQUIERDA, sectorDibujadoDePico(TipoPicoG.CURVA_IZQUIERDA))
        assertEquals(RosaMotor.DERECHA, sectorDibujadoDePico(TipoPicoG.CURVA_DERECHA))
    }

    @Test
    fun `los picos se pintan en el lado de su maniobra`() {
        val radio = 100f
        val rp = 11f

        fun donde(
            tipo: TipoPicoG,
            g: Double = 0.3,
        ) = posicionesPicos(listOf(PicoG(tipo, g, 0.0, 0.0, 0.0)), 0.6, radio, rp).single()

        val curvaIzq = donde(TipoPicoG.CURVA_IZQUIERDA)
        assertTrue("curva izq. a la izquierda: $curvaIzq", curvaIzq.x < -40f && abs(curvaIzq.y) < 1f)
        val curvaDcha = donde(TipoPicoG.CURVA_DERECHA)
        assertTrue("curva dcha. a la derecha: $curvaDcha", curvaDcha.x > 40f && abs(curvaDcha.y) < 1f)
        val frenada = donde(TipoPicoG.FRENADA)
        assertTrue("frenada arriba: $frenada", frenada.y < -40f && abs(frenada.x) < 1f)
        assertTrue("aceleración abajo", donde(TipoPicoG.ACELERACION).y > 40f)
        val frenadaCurvaDcha = donde(TipoPicoG.FRENADA_EN_CURVA_DERECHA)
        assertTrue("frenando en curva a derechas: arriba a la derecha", frenadaCurvaDcha.x > 0f)
        assertTrue("frenando en curva a derechas: arriba", frenadaCurvaDcha.y < 0f)
        val frenadaCurvaIzq = donde(TipoPicoG.FRENADA_EN_CURVA_IZQUIERDA)
        assertTrue("frenando en curva a izquierdas: arriba a la izquierda", frenadaCurvaIzq.x < 0f)
        assertTrue("frenando en curva a izquierdas: arriba", frenadaCurvaIzq.y < 0f)
        // A 0,3 g sobre un borde de 0,6 g, a media distancia.
        assertEquals(50f, curvaIzq.getDistance(), 0.01f)
        // Un pico fuerte no se sale del círculo de la rosa.
        assertTrue(donde(TipoPicoG.CURVA_IZQUIERDA, g = 5.0).getDistance() <= radio - rp + 0.01f)
    }

    @Test
    fun `dos picos del mismo sector no se tapan y el primero no se mueve`() {
        val radio = 100f
        val rp = 11f
        val iguales =
            listOf(
                PicoG(TipoPicoG.FRENADA, 0.40, 0.0, 0.0, 0.0),
                PicoG(TipoPicoG.FRENADA, 0.39, 100.0, 0.0, 0.0),
                PicoG(TipoPicoG.FRENADA, 0.38, 200.0, 0.0, 0.0),
            )
        val solo = posicionesPicos(iguales.take(1), 0.6, radio, rp).single()
        val juntos = posicionesPicos(iguales, 0.6, radio, rp)
        assertEquals(solo, juntos[0])
        for (a in juntos.indices) {
            for (b in a + 1 until juntos.size) {
                val distancia = (juntos[a] - juntos[b]).getDistance()
                assertTrue("picos $a y $b a $distancia", distancia >= 2 * rp)
            }
        }
    }

    @Test
    fun `la curva a la izquierda cae a la derecha de la rosa del motor y el rotulo sigue la maniobra`() {
        assertEquals(RosaMotor.DERECHA, sectorDePico(TipoPicoG.CURVA_IZQUIERDA))
        assertEquals(RosaMotor.IZQUIERDA, sectorDePico(TipoPicoG.CURVA_DERECHA))
        assertEquals(listOf(Maniobra.CURVA_IZQUIERDA), maniobrasDeSector(RosaMotor.DERECHA))
        assertEquals(listOf(Maniobra.CURVA_DERECHA), maniobrasDeSector(RosaMotor.IZQUIERDA))
        assertEquals("frenando en curva a izquierdas", frase(RosaMotor.FRENADA_DERECHA))
        assertEquals("frenando en curva a derechas", frase(RosaMotor.FRENADA_IZQUIERDA))
        assertEquals("acelerando en curva a derechas", frase(RosaMotor.ACELERACION_IZQUIERDA))
        assertEquals("acelerando en curva a izquierdas", frase(RosaMotor.ACELERACION_DERECHA))
        assertEquals("en curva a izquierdas", frase(RosaMotor.DERECHA))
        assertEquals("en curva a derechas", frase(RosaMotor.IZQUIERDA))
        assertEquals("frenando", frase(RosaMotor.FRENADA))
        assertEquals("acelerando", frase(RosaMotor.ACELERACION))
        assertEquals(null, textoManiobraDeSector(8))
    }

    @Test
    fun `el calor de cada celda es la raiz de su parte del tiempo de la mas cargada`() {
        val celdas = List(RosaMotor.CELDAS) { 0.0 }.toMutableList()
        celdas[0] = 40.0
        celdas[5] = 10.0
        celdas[31] = 40.0
        val calor = calorDeCeldas(RosaMotor(celdas))
        assertEquals(RosaMotor.CELDAS, calor.size)
        assertEquals(1f, calor[0], 1e-6f)
        assertEquals(0.5f, calor[5], 1e-6f)
        assertEquals(1f, calor[31], 1e-6f)
        assertEquals(0f, calor[1], 0f)
        assertTrue(calorDeCeldas(null).all { it == 0f })
        assertTrue(calorDeCeldas(RosaMotor.VACIA).all { it == 0f })
    }

    @Test
    fun `el borde es 0,6 g y sube a 1 g si un pico lo pasa`() {
        assertEquals(0.6, bordeRosaG(picos), 0.0)
        assertEquals(0.6, bordeRosaG(emptyList()), 0.0)
        assertEquals(1.0, bordeRosaG(picos + PicoG(TipoPicoG.FRENADA, 0.8, 5.0, 0.0, 0.0)), 0.0)
    }

    @Test
    fun `el color de calor va del fondo al laton y al rojo en claro y oscuro`() {
        assertEquals(Color(0xFF2C2F35), colorCalor(0f, oscuro = true))
        assertEquals(Color(0xFFE5AB46), colorCalor(0.5f, oscuro = true))
        assertEquals(Color(0xFFE02A32), colorCalor(1f, oscuro = true))
        assertEquals(Color(0xFFE3E2DD), colorCalor(0f, oscuro = false))
        assertEquals(Color(0xFFB3151B), colorCalor(1f, oscuro = false))
        assertEquals(colorCalor(1f, true), colorCalor(7f, true))
    }

    @Test
    fun `con etiquetas rotula las cuatro maniobras y la curva izquierda queda a la izquierda`() {
        listOf(true, false).forEach { oscuro ->
            banco.poner {
                RallyCopilotTheme(darkTheme = oscuro) {
                    RosaG(rosa, picos, 240.dp, conPicos = true, conEtiquetas = true)
                }
            }
            val frenando = banco.conEtiqueta(ETIQUETA_ROSA_G_FRENANDO)
            val acelerando = banco.conEtiqueta(ETIQUETA_ROSA_G_ACELERANDO)
            val curvaIzq = banco.conEtiqueta(ETIQUETA_ROSA_G_CURVA_IZQ)
            val curvaDcha = banco.conEtiqueta(ETIQUETA_ROSA_G_CURVA_DCHA)
            assertEquals(listOf("Frenando"), banco.textos(frenando))
            assertEquals(listOf("Acelerando"), banco.textos(acelerando))
            assertEquals(listOf("Curva izq."), banco.textos(curvaIzq))
            assertEquals(listOf("Curva dcha."), banco.textos(curvaDcha))
            val centro = banco.conEtiqueta(ETIQUETA_ROSA_G).boundsInRoot.center
            assertTrue("oscuro=$oscuro: izq. a la izquierda", curvaIzq.boundsInRoot.center.x < centro.x)
            assertTrue("oscuro=$oscuro: dcha. a la derecha", curvaDcha.boundsInRoot.center.x > centro.x)
            assertTrue("oscuro=$oscuro: frenando arriba", frenando.boundsInRoot.center.y < centro.y)
            assertTrue("oscuro=$oscuro: acelerando abajo", acelerando.boundsInRoot.center.y > centro.y)
        }
    }

    @Test
    fun `sin etiquetas la rosa pequena no pone rotulos y mide lo pedido`() {
        banco.poner { RallyCopilotTheme { RosaG(rosa, emptyList(), 120.dp, conPicos = false, conEtiquetas = false) } }
        assertFalse(banco.hay(ETIQUETA_ROSA_G_FRENANDO))
        assertFalse(banco.hay(ETIQUETA_ROSA_G_CURVA_IZQ))
        val limites = banco.conEtiqueta(ETIQUETA_ROSA_G).boundsInRoot
        assertEquals(330f, limites.width, 1f) // 120 dp a 440 dpi (2,75 px por dp)
        assertEquals(330f, limites.height, 1f)
    }

    @Test
    fun `la descripcion de TalkBack dice hacia donde fue la fuerza y el pico mayor`() {
        banco.poner {
            RallyCopilotTheme { RosaG(rosa, picos, 240.dp, conPicos = true, conEtiquetas = true) }
        }
        assertEquals(
            "Rosa de fuerzas G: la mayor parte del tiempo fuiste frenando en curva a derechas. " +
                "El pico mayor, frenada en curva a derechas, de 0,43 g.",
            banco.descripcion(banco.conEtiqueta(ETIQUETA_ROSA_G)),
        )
        banco.poner { RallyCopilotTheme { RosaG(rosa, picos, 120.dp, conPicos = false, conEtiquetas = false) } }
        assertEquals(
            "Rosa de fuerzas G: la mayor parte del tiempo fuiste frenando en curva a derechas.",
            banco.descripcion(banco.conEtiqueta(ETIQUETA_ROSA_G)),
        )
        banco.poner { RallyCopilotTheme { RosaG(null, emptyList(), 120.dp, conPicos = false, conEtiquetas = false) } }
        assertEquals(
            "Rosa de fuerzas G sin datos: conducción muy tranquila.",
            banco.descripcion(banco.conEtiqueta(ETIQUETA_ROSA_G)),
        )
    }

    @Test
    fun `la rosa se dibuja sin fallar con y sin picos, en claro y oscuro, y con un pico que pasa de 0,6 g`() {
        val fuerte = picos + PicoG(TipoPicoG.CURVA_DERECHA, 0.9, 60.0, 39.6, 2.9)
        listOf(true, false).forEach { oscuro ->
            banco.poner {
                RallyCopilotTheme(darkTheme = oscuro) {
                    RosaG(rosa, fuerte, 220.dp, conPicos = true, conEtiquetas = true)
                }
            }
            assertTrue(banco.hay(ETIQUETA_ROSA_G))
        }
    }
}
