package app.trombito.rallycopilot.ui.mapa

import androidx.compose.ui.geometry.Rect
import app.trombito.rallycopilot.ui.maniobras.ETIQUETA_BANNER
import app.trombito.rallycopilot.ui.navegacion.notas.ETIQUETA_FRANJA_NOTAS
import app.trombito.rallycopilot.ui.tramos.ETIQUETA_CRONO_BARRA
import app.trombito.rallycopilot.ui.tramos.ETIQUETA_CRONO_COLUMNA
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

private const val DENSIDAD = 2.75f

/**
 * Con la hoja subida a media altura, el hueco de la línea baja a unos 40 dp: «Qué canta» es una rejilla de unos 20
 * chips en cinco grupos con título y, desde la 2.6, el cartel de la maniobra mide ×1,4 con el texto por defecto.
 * Ahí los márgenes fijos de la línea (8 dp por lado) se comen el hueco y la línea puede quedarse en nada: solo se
 * exige que no pise lo de alrededor y que se acorte respecto a la hoja plegada.
 */
private const val MINIMO_VISIBLE_PX = 24f

/**
 * La línea del tramo de la ruta guiada dentro de la pantalla del mapa, a 392 dp y 440 dpi: ocupa casi todo el hueco
 * que queda entre la maniobra (arriba) y la velocidad, el desplegable o la hoja (abajo), centrada en él, y no pisa
 * nada. Con el desplegable abierto el hueco se acorta y la línea con él.
 */
abstract class MapaScreenColumnaBase : MapaScreenSolapesBase() {
    /** Arriba del hueco: lo más bajo de la maniobra y la franja de notas. */
    private fun techo(): Float =
        listOf(ETIQUETA_BANNER, ETIQUETA_FRANJA_NOTAS).filter { banco.hay(it) }.maxOf { bounds(it).bottom }

    /** Abajo del hueco: lo más alto de lo que hay en la esquina izquierda de abajo. */
    private fun suelo(etiquetas: List<String>): Float = etiquetas.filter { banco.hay(it) }.minOf { bounds(it).top }

    protected fun comprobarLineaEnElHueco(
        abajo: List<String>,
        minimo: Float = 0.75f,
        puedeCerrarse: Boolean = false,
    ) {
        val barra = bounds(ETIQUETA_CRONO_BARRA)
        val arriba = techo()
        val fondo = suelo(abajo)
        val alto = fondo - arriba
        assertTrue("hay hueco: $arriba..$fondo", alto > 0f)
        // Con el hueco muy pequeño la línea puede quedarse en nada (sus márgenes fijos se lo comen), pero sin pisar.
        val cerrada = puedeCerrarse && barra.height < MINIMO_VISIBLE_PX
        if (!cerrada) {
            assertTrue(
                "la línea cabe en el hueco: $barra vs $arriba..$fondo",
                barra.top >= arriba && barra.bottom <= fondo,
            )
        }
        if (!puedeCerrarse) {
            assertTrue("casi todo el hueco: ${barra.height} de $alto", barra.height >= minimo * alto)
            val descentrado = abs(barra.center.y - (arriba + fondo) / 2)
            assertTrue("centrada en el hueco: $barra vs $arriba..$fondo", descentrado <= 10 * DENSIDAD)
        }
        val columna: Rect = bounds(ETIQUETA_CRONO_COLUMNA)
        listOf(ETIQUETA_BANNER, ETIQUETA_HOJA, ETIQUETA_VELOCIDAD, ETIQUETA_COLUMNA_BOTONES, ETIQUETA_PANEL_SESION)
            .filter { banco.hay(it) }
            .forEach { assertFalse("la columna pisa $it: $columna vs ${bounds(it)}", columna.overlaps(bounds(it))) }
        assertTrue("sin caja: la columna es estrecha: $columna", columna.width <= 32 * DENSIDAD)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class MapaScreenColumnaVerticalTest : MapaScreenColumnaBase() {
    private val abajoVertical = listOf(ETIQUETA_PANEL_SESION, ETIQUETA_VELOCIDAD, ETIQUETA_HOJA)

    @Test
    fun `parado y plegado la linea ocupa casi todo el hueco y esta centrada`() {
        poner()
        comprobarLineaEnElHueco(abajoVertical)
    }

    @Test
    fun `en marcha la linea sigue ocupando el hueco`() {
        poner(enMarcha = true)
        comprobarLineaEnElHueco(abajoVertical)
    }

    @Test
    fun `con el panel de la salida desplegado la linea se acorta y no lo pisa`() {
        poner()
        val plegado = bounds(ETIQUETA_CRONO_BARRA).height
        abrirPanel()
        // Con la hoja a media altura el hueco es pequeño (~120 dp) y los márgenes fijos de la línea pesan más.
        comprobarLineaEnElHueco(abajoVertical, puedeCerrarse = true)
        val abierto = bounds(ETIQUETA_CRONO_BARRA).height
        assertTrue("el hueco se acorta: $abierto vs $plegado", abierto < plegado)
    }

    @Test
    fun `con el desplegable abierto la linea no lo pisa`() {
        poner(conSesion = false, conGrupos = true)
        abrirDesplegable()
        comprobarLineaEnElHueco(
            listOf(ETIQUETA_DESPLEGABLE, ETIQUETA_VELOCIDAD, ETIQUETA_HOJA),
            puedeCerrarse = true,
        )
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w851dp-h392dp-land-440dpi")
class MapaScreenColumnaHorizontalTest : MapaScreenColumnaBase() {
    @Test
    fun `en apaisado la linea esta sobre la hoja y la velocidad y no pisa nada`() {
        poner()
        comprobarLineaEnElHueco(listOf(ETIQUETA_VELOCIDAD, ETIQUETA_HOJA), minimo = 0.6f)
    }

    @Test
    fun `en apaisado y en marcha tampoco`() {
        poner(enMarcha = true)
        comprobarLineaEnElHueco(listOf(ETIQUETA_VELOCIDAD, ETIQUETA_HOJA), minimo = 0.6f)
    }
}
