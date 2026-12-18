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
 * Con la hoja subida a media altura, la línea ocupa al menos esta parte del hueco que le queda. «Qué canta» ahora es
 * una rejilla de unos 20 chips: la media llega a su tope (el 55 % de lo que sube la hoja) y el hueco baja a ~90 dp,
 * donde los márgenes fijos de la línea pesan más (algo más de la mitad del hueco).
 */
private const val MINIMO_CON_HOJA = 0.5f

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
    ) {
        val barra = bounds(ETIQUETA_CRONO_BARRA)
        val arriba = techo()
        val fondo = suelo(abajo)
        val alto = fondo - arriba
        assertTrue("hay hueco: $arriba..$fondo", alto > 0f)
        assertTrue("la línea cabe en el hueco: $barra vs $arriba..$fondo", barra.top >= arriba && barra.bottom <= fondo)
        assertTrue("casi todo el hueco: ${barra.height} de $alto", barra.height >= minimo * alto)
        val descentrado = abs(barra.center.y - (arriba + fondo) / 2)
        assertTrue("centrada en el hueco: $barra vs $arriba..$fondo", descentrado <= 10 * DENSIDAD)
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
        comprobarLineaEnElHueco(abajoVertical, minimo = MINIMO_CON_HOJA)
        val abierto = bounds(ETIQUETA_CRONO_BARRA).height
        assertTrue("el hueco se acorta: $abierto vs $plegado", abierto < plegado)
    }

    @Test
    fun `con el desplegable abierto la linea no lo pisa`() {
        poner(conSesion = false, conGrupos = true)
        abrirDesplegable()
        comprobarLineaEnElHueco(
            listOf(ETIQUETA_DESPLEGABLE, ETIQUETA_VELOCIDAD, ETIQUETA_HOJA),
            minimo = MINIMO_CON_HOJA,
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
