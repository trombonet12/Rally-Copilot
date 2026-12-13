package app.trombito.rallycopilot.ui.mapa

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.marca.PaletaMarca
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

private const val TOLERANCIA = 2

/**
 * Los contenedores del mapa dibujados de verdad con los gráficos nativos de Robolectric (xxhdpi, 3 px por dp): tamaño,
 * forma (esquinas transparentes), colores de cada familia y que el icono llega a pintarse dentro.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "xxhdpi")
class InsigniasMapaTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val dp = contexto.resources.displayMetrics.density

    private fun px(dp: Float) = (dp * this.dp).toInt()

    private fun cerca(
        pixel: Int,
        rgb: Int,
    ) = abs(Color.red(pixel) - Color.red(rgb)) <= TOLERANCIA &&
        abs(Color.green(pixel) - Color.green(rgb)) <= TOLERANCIA &&
        abs(Color.blue(pixel) - Color.blue(rgb)) <= TOLERANCIA

    private fun pixeles(mapa: Bitmap): IntArray {
        val salida = IntArray(mapa.width * mapa.height)
        mapa.getPixels(salida, 0, mapa.width, 0, 0, mapa.width, mapa.height)
        return salida
    }

    @Test
    fun `la densidad de la prueba es xxhdpi`() {
        assertEquals(3f, dp, 0.01f)
    }

    // ---- Radar: placa cuadrada ámbar de 32 dp con el dibujo en carbón

    @Test
    fun `la placa del radar mide 32 dp, tiene las esquinas redondeadas y es ambar`() {
        val placa = placaRadar(contexto, R.drawable.ic_alerta_radar)
        assertEquals(px(32f), placa.width)
        assertEquals(px(32f), placa.height)
        assertEquals("la esquina es transparente", 0, Color.alpha(placa.getPixel(0, 0)))
        val arriba = placa.getPixel(placa.width / 2, px(3f))
        assertEquals(255, Color.alpha(arriba))
        assertTrue("ámbar", cerca(arriba, PaletaMarca.AVISO))
    }

    @Test
    fun `el dibujo del radar es carbon sobre el ambar`() {
        val placa = placaRadar(contexto, R.drawable.ic_alerta_radar)
        val carbon = pixeles(placa).count { Color.alpha(it) == 255 && cerca(it, PaletaMarca.CARBON) }
        assertTrue("el icono se pinta en carbón ($carbon px)", carbon > px(8f) * px(2.5f))
    }

    // ---- Incidencia: rombo

    @Test
    fun `el rombo tiene las esquinas del bitmap transparentes y el relleno segun la gravedad`() {
        val normal = romboIncidencia(contexto, R.drawable.ic_alerta_obras, grave = false, programada = false)
        val grave = romboIncidencia(contexto, R.drawable.ic_alerta_corte, grave = true, programada = false)
        assertEquals(px(40f), normal.width)
        assertEquals(0, Color.alpha(normal.getPixel(0, 0)))
        assertEquals(0, Color.alpha(grave.getPixel(grave.width - 1, grave.height - 1)))
        // Un punto del interior del rombo fuera del dibujo: sobre el centro, a 14 dp.
        val x = normal.width / 2
        val y = normal.height / 2 - px(14f)
        val dentroNormal = normal.getPixel(x, y)
        assertTrue("carbón", cerca(dentroNormal, PaletaMarca.CARBON) && Color.alpha(dentroNormal) > 200)
        val dentroGrave = grave.getPixel(x, y)
        assertEquals(255, Color.alpha(dentroGrave))
        assertTrue("rojo de la marca", cerca(dentroGrave, PaletaMarca.ROJO_ACENTO))
    }

    @Test
    fun `el rombo pinta su borde ambar y el grave lo pinta blanco`() {
        fun colores(mapa: Bitmap) = pixeles(mapa).filter { Color.alpha(it) == 255 }
        val normal = romboIncidencia(contexto, R.drawable.ic_alerta_obras, grave = false, programada = false)
        val grave = romboIncidencia(contexto, R.drawable.ic_alerta_corte, grave = true, programada = false)
        assertTrue(colores(normal).count { cerca(it, PaletaMarca.AVISO) } > px(20f))
        assertFalse(colores(grave).any { cerca(it, PaletaMarca.AVISO) })
        assertTrue(colores(grave).count { cerca(it, Color.WHITE) } > px(20f))
    }

    @Test
    fun `una obra programada dibuja el borde discontinuo y no el continuo`() {
        val continuo = romboIncidencia(contexto, R.drawable.ic_alerta_obras, grave = false, programada = false)
        val discontinuo = romboIncidencia(contexto, R.drawable.ic_alerta_obras, grave = false, programada = true)
        assertFalse(pixeles(continuo).contentEquals(pixeles(discontinuo)))

        fun ambar(mapa: Bitmap) = pixeles(mapa).count { Color.alpha(it) == 255 && cerca(it, PaletaMarca.AVISO) }
        assertTrue("menos borde ámbar", ambar(discontinuo) < ambar(continuo))
        assertTrue(ambar(discontinuo) > 0)
    }

    @Test
    fun `el rombo es identico cuando se dibuja dos veces con lo mismo`() {
        val a = romboIncidencia(contexto, R.drawable.ic_alerta_accidente, grave = true, programada = false)
        val b = romboIncidencia(contexto, R.drawable.ic_alerta_accidente, grave = true, programada = false)
        assertArrayEquals(pixeles(a), pixeles(b))
    }

    // ---- Aviso de vía: disco

    @Test
    fun `el disco del aviso mide 28 dp y su borde es crema o ambar si es de cuidado`() {
        val corriente = insigniaAviso(contexto, R.drawable.ic_nota_puente, cuidado = false)
        val cuidado = insigniaAviso(contexto, R.drawable.ic_nota_bache, cuidado = true)
        assertEquals(px(28f), corriente.width)
        assertEquals(0, Color.alpha(corriente.getPixel(0, 0)))
        val bordeX = corriente.width / 2
        val bordeY = px(0.9f)
        assertTrue("crema", cerca(corriente.getPixel(bordeX, bordeY), COLOR_BORDE_AVISO))
        assertTrue("ámbar", cerca(cuidado.getPixel(bordeX, bordeY), PaletaMarca.AVISO))
    }

    @Test
    fun `el dibujo del aviso es blanco y ocupa unos 19 dp en el centro del disco`() {
        val disco = insigniaAviso(contexto, R.drawable.ic_nota_estrecha, cuidado = false)
        val c = disco.width / 2
        val blancos =
            (0 until disco.width)
                .flatMap { x -> (0 until disco.height).map { y -> x to y } }
                .filter { (x, y) -> disco.getPixel(x, y).let { Color.alpha(it) == 255 && cerca(it, Color.WHITE) } }
        assertTrue("el icono se pinta", blancos.size > px(10f))
        val medio = px(DIBUJO_DISCO_AVISO_DP) / 2 + px(0.5f)
        assertTrue("dentro de su caja de 19 dp", blancos.all { (x, y) -> abs(x - c) <= medio && abs(y - c) <= medio })
    }
}
