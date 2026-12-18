package app.trombito.rallycopilot.ui.mapa

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import app.trombito.rallycopilot.domain.ajustes.ColorMarcador
import app.trombito.rallycopilot.domain.ajustes.ContornoMarcador
import app.trombito.rallycopilot.domain.ajustes.IconoPosicion
import app.trombito.rallycopilot.domain.ajustes.OpcionesMarcador
import app.trombito.rallycopilot.domain.ajustes.TamanoMarcador
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

private const val DENSIDAD = 3f
private const val CALIDAD_PNG = 100
private const val MINIMO_OPACOS = 300
private const val MARGEN_UNIDADES = 6f
private const val UNIDADES_POR_ICONO = 48f

/**
 * Pinta de verdad el marcador de posición (los once iconos, estilo «Miniatura») y comprueba su tamaño, que lleva
 * dentro todo lo que gira con él (el dorsal solo donde se admite) y que solo se repinta cuando algo cambia. Deja una
 * hoja de contacto en `build/tmp/marcador/` para revisarla a ojo: los once iconos con sus colores de fábrica, en los
 * tres contornos y con halo, y los cuatro con dorsal.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "xxhdpi")
class MarcadorPosicionTest {
    private fun pixeles(mapa: Bitmap): IntArray {
        val datos = IntArray(mapa.width * mapa.height)
        mapa.getPixels(datos, 0, mapa.width, 0, 0, mapa.width, mapa.height)
        return datos
    }

    private fun opacos(mapa: Bitmap): Int = pixeles(mapa).count { Color.alpha(it) > 0 }

    private fun girado(
        mapa: Bitmap,
        grados: Float,
    ): Bitmap =
        Bitmap.createBitmap(
            mapa,
            0,
            0,
            mapa.width,
            mapa.height,
            Matrix().apply { postRotate(grados) },
            true,
        )

    /** Los píxeles que cambian entre dos bitmaps del mismo tamaño: (x, y) de cada uno. */
    private fun diferencias(
        a: Bitmap,
        b: Bitmap,
    ): List<Pair<Int, Int>> {
        assertEquals(a.width, b.width)
        assertEquals(a.height, b.height)
        val pa = pixeles(a)
        val pb = pixeles(b)
        return pa.indices.filter { pa[it] != pb[it] }.map { (it % a.width) to (it / a.width) }
    }

    private fun guardar(
        mapa: Bitmap,
        nombre: String,
    ) {
        val carpeta = File("build/tmp/marcador").apply { mkdirs() }
        File(carpeta, "$nombre.png").outputStream().use { mapa.compress(Bitmap.CompressFormat.PNG, CALIDAD_PNG, it) }
    }

    @Test
    fun `el bitmap mide el tamano elegido mas el margen del halo y la sombra`() {
        TamanoMarcador.entries.forEach { tamano ->
            val mapa = bitmapMarcador(IconoPosicion.FLECHA, OpcionesMarcador(tamano = tamano), DENSIDAD)
            val esperado = Math.round(tamano.dp * 60f / 48f * DENSIDAD)
            assertEquals("ancho de ${tamano.dp} dp", esperado, mapa.width)
            assertEquals("alto de ${tamano.dp} dp", esperado, mapa.height)
            assertEquals(ladoBitmapMarcadorDp(tamano) * DENSIDAD, mapa.width.toFloat(), 1f)
        }
        // 68 dp -> 85 dp de bitmap: 8,5 dp de margen por lado.
        assertEquals(85f, ladoBitmapMarcadorDp(TamanoMarcador.NORMAL), 0.001f)
    }

    @Test
    fun `los once iconos se pintan con trazo visible y apuntan hacia arriba`() {
        IconoPosicion.entries.forEach { icono ->
            val mapa = bitmapMarcador(icono, OpcionesMarcador(), DENSIDAD)
            assertTrue("$icono casi vacío: ${opacos(mapa)} píxeles", opacos(mapa) > MINIMO_OPACOS)
            // El centro de giro es el centro del lienzo: el dibujo está dentro y no toca los bordes sin halo.
            assertEquals("$icono borde superior", 0, filaOpaca(mapa, 0))
            assertEquals("$icono borde inferior", 0, filaOpaca(mapa, mapa.height - 1))
        }
    }

    private fun filaOpaca(
        mapa: Bitmap,
        fila: Int,
    ): Int = (0 until mapa.width).count { Color.alpha(mapa.getPixel(it, fila)) > 0 }

    @Test
    fun `el icono tiene morro y cola distintos y por eso su giro se nota`() {
        IconoPosicion.entries.forEach { icono ->
            val mapa = bitmapMarcador(icono, OpcionesMarcador(), DENSIDAD)
            val vuelta = girado(mapa, 180f)
            assertNotEquals("$icono es simétrico arriba-abajo", pixeles(mapa).toList(), pixeles(vuelta).toList())
        }
    }

    @Test
    fun `el dorsal va dentro del bitmap y gira con el icono`() {
        val sin = bitmapMarcador(IconoPosicion.COCHE_RALLY, OpcionesMarcador(), DENSIDAD)
        val con = bitmapMarcador(IconoPosicion.COCHE_RALLY, OpcionesMarcador(dorsal = "12"), DENSIDAD)
        val cambios = diferencias(sin, con)
        assertTrue("el dorsal debe cambiar píxeles", cambios.size > 50)
        val centroX = cambios.map { it.first }.average()
        val centroY = cambios.map { it.second }.average()
        // El dorsal queda sobre el eje del coche y por debajo del centro del lienzo (la caja del dorsal).
        assertEquals(con.width / 2.0, centroX, con.width * 0.06)
        assertTrue("el dorsal queda en la mitad de atrás", centroY > con.height / 2.0)
        // Girado 180°, el dorsal también gira: la mancha pasa a estar por encima del centro y en el mismo eje.
        val cambiosGirados = diferencias(girado(sin, 180f), girado(con, 180f))
        assertTrue(cambiosGirados.size > 50)
        assertTrue(cambiosGirados.map { it.second }.average() < con.height / 2.0)
        assertEquals(con.width / 2.0, cambiosGirados.map { it.first }.average(), con.width * 0.06)
    }

    @Test
    fun `el dorsal solo sale en los iconos que lo admiten`() {
        IconoPosicion.entries.forEach { icono ->
            val sin = bitmapMarcador(icono, OpcionesMarcador(), DENSIDAD)
            val con = bitmapMarcador(icono, OpcionesMarcador(dorsal = "7"), DENSIDAD)
            val cambios = diferencias(sin, con).size
            if (icono.admiteDorsal) {
                assertTrue("$icono admite dorsal y no cambia", cambios > 0)
            } else {
                assertEquals("$icono no admite dorsal y cambia", 0, cambios)
            }
        }
    }

    @Test
    fun `los colores elegidos se ven y los de fabrica los pone el icono`() {
        val fabrica = bitmapMarcador(IconoPosicion.DELTA, OpcionesMarcador(), DENSIDAD)
        val verde = bitmapMarcador(IconoPosicion.DELTA, OpcionesMarcador(principal = ColorMarcador.VERDE), DENSIDAD)
        assertNotEquals(pixeles(fabrica).toList(), pixeles(verde).toList())
        // Un punto del ala izquierda de la delta (unidad 21, 12; sin sombra ni acento) es el color principal.
        // Desde la 2.6 el tamaño por defecto es de 68 dp y una unidad del dibujo (48 por icono) mide dp / 48 dp.
        val unidadPx = OpcionesMarcador().tamano.dp * DENSIDAD / UNIDADES_POR_ICONO
        val px = ((21f + MARGEN_UNIDADES) * unidadPx).toInt()
        val py = ((12f + MARGEN_UNIDADES) * unidadPx).toInt()
        val ala = verde.getPixel(px, py)
        assertTrue("principal verde: ${Integer.toHexString(ala)}", casi(ala, ColorMarcador.VERDE))
        val alaFabrica = fabrica.getPixel(px, py)
        val mensaje = "principal de fábrica blanco: ${Integer.toHexString(alaFabrica)}"
        assertTrue(mensaje, casi(alaFabrica, ColorMarcador.BLANCO))
    }

    private fun casi(
        pixel: Int,
        color: ColorMarcador,
        margen: Int = 40,
    ): Boolean =
        abs(Color.red(pixel) - Color.red(color.argb)) <= margen &&
            abs(Color.green(pixel) - Color.green(color.argb)) <= margen &&
            abs(Color.blue(pixel) - Color.blue(color.argb)) <= margen

    @Test
    fun `el contorno y el halo cambian el dibujo y sin contorno hay menos pixeles opacos`() {
        val oscuro = bitmapMarcador(IconoPosicion.GOTA, OpcionesMarcador(), DENSIDAD)
        val claro = bitmapMarcador(IconoPosicion.GOTA, OpcionesMarcador(contorno = ContornoMarcador.CLARO), DENSIDAD)
        val sinContorno = OpcionesMarcador(contorno = ContornoMarcador.NINGUNO)
        val ninguno = bitmapMarcador(IconoPosicion.GOTA, sinContorno, DENSIDAD)
        val halo = bitmapMarcador(IconoPosicion.GOTA, OpcionesMarcador(halo = true), DENSIDAD)
        assertNotEquals(pixeles(oscuro).toList(), pixeles(claro).toList())
        assertTrue(opacos(ninguno) < opacos(oscuro))
        assertTrue(opacos(halo) > opacos(oscuro))
    }

    @Test
    fun `el generador solo repinta cuando algo cambia`() {
        val generador = GeneradorMarcador()
        val primero = generador.bitmap(IconoPosicion.KART, OpcionesMarcador(), DENSIDAD)
        assertEquals(1, generador.pintados)
        // Lo mismo: el mismo bitmap, sin repintar.
        assertSame(primero, generador.bitmap(IconoPosicion.KART, OpcionesMarcador(), DENSIDAD))
        // Poner un color que ya es el de fábrica no cambia nada.
        val comoFabrica = OpcionesMarcador(principal = IconoPosicion.KART.principalDeFabrica)
        assertSame(primero, generador.bitmap(IconoPosicion.KART, comoFabrica, DENSIDAD))
        assertEquals(1, generador.pintados)
        // Cambia algo que se ve: se repinta.
        val halo = generador.bitmap(IconoPosicion.KART, OpcionesMarcador(halo = true), DENSIDAD)
        assertNotSame(primero, halo)
        assertEquals(2, generador.pintados)
        val grande = OpcionesMarcador(halo = true, tamano = TamanoMarcador.GRANDE)
        generador.bitmap(IconoPosicion.KART, grande, DENSIDAD)
        generador.bitmap(IconoPosicion.KART, grande.copy(dorsal = "7"), DENSIDAD)
        assertEquals(4, generador.pintados)
    }

    @Test
    fun `un cambio que no se ve no repinta ni cambia el nombre de la imagen`() {
        val generador = GeneradorMarcador()
        val base = OpcionesMarcador()
        generador.bitmap(IconoPosicion.FLECHA, base, DENSIDAD)
        // El dorsal en la flecha (no lo admite) y el acento de la flecha (no lo usa) no se ven.
        val invisibles = base.copy(dorsal = "7", acento = ColorMarcador.VIOLETA)
        generador.bitmap(IconoPosicion.FLECHA, invisibles, DENSIDAD)
        assertEquals(1, generador.pintados)
        assertEquals(
            generador.nombre(IconoPosicion.FLECHA, base, DENSIDAD),
            generador.nombre(IconoPosicion.FLECHA, invisibles, DENSIDAD),
        )
        assertNotEquals(
            generador.nombre(IconoPosicion.FLECHA, base, DENSIDAD),
            generador.nombre(IconoPosicion.FLECHA, base.copy(halo = true), DENSIDAD),
        )
        assertFalse(generador.nombre(IconoPosicion.KART, base, DENSIDAD).isEmpty())
    }

    @Test
    fun `hoja de contacto de los once iconos para revisarla a ojo`() {
        val celda = 180
        val iconos = IconoPosicion.entries
        val filas =
            listOf(
                OpcionesMarcador(),
                OpcionesMarcador(contorno = ContornoMarcador.CLARO),
                OpcionesMarcador(halo = true),
                OpcionesMarcador(dorsal = "7"),
            )
        val hoja = Bitmap.createBitmap(celda * iconos.size, celda * filas.size, Bitmap.Config.ARGB_8888)
        val lienzo = Canvas(hoja)
        lienzo.drawColor(0xFF6F6C62.toInt())
        iconos.forEachIndexed { columna, icono ->
            filas.forEachIndexed { fila, opciones ->
                val mapa = bitmapMarcador(icono, opciones, DENSIDAD)
                lienzo.drawBitmap(mapa, (columna * celda).toFloat(), (fila * celda).toFloat(), null)
            }
        }
        guardar(hoja, "hoja-iconos")
        assertTrue(opacos(hoja) > 0)
    }
}
