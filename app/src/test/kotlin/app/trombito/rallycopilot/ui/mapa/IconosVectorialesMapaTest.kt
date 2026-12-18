package app.trombito.rallycopilot.ui.mapa

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.ui.alertas.ClaseRadar
import app.trombito.rallycopilot.ui.alertas.iconoRadar
import app.trombito.rallycopilot.ui.alertas.imagenesDeIncidencias
import app.trombito.rallycopilot.ui.navegacion.notas.iconoAviso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private const val LADO_PX = 240
private const val CALIDAD_PNG = 100
private const val MINIMO_OPACOS = 300
private const val LADO_ESPEJO = 96
private const val MAX_DISTINTOS_ESPEJO = 60
private val PREFIJOS = listOf("ic_alerta_", "ic_nota_", "ic_radar_", "ic_modo_")

/**
 * Pinta de verdad todos los iconos vectoriales de mapa, avisos, notas y canales de voz (comprueba que sus trazados se
 * leen y dibujan) y deja PNG en `build/tmp/iconos/` para revisarlos a ojo: cada icono suelto, la hoja de iconos y la
 * hoja de insignias del mapa sobre mapa claro, oscuro y satélite.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "xxhdpi")
class IconosVectorialesMapaTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()

    private val iconos: List<Pair<String, Int>> =
        R.drawable::class.java.fields
            .filter { campo -> PREFIJOS.any { campo.name.startsWith(it) } }
            .map { it.name to it.getInt(null) }
            .sortedBy { it.first }

    private fun carpeta() = File("build/tmp/iconos").apply { mkdirs() }

    private fun guardar(
        mapa: Bitmap,
        nombre: String,
    ) {
        File(carpeta(), "$nombre.png").outputStream().use { mapa.compress(Bitmap.CompressFormat.PNG, CALIDAD_PNG, it) }
    }

    private fun pintar(
        recurso: Int,
        lado: Int,
        color: Int = Color.WHITE,
    ): Bitmap {
        val dibujo = checkNotNull(contexto.getDrawable(recurso)).mutate()
        val mapa = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
        dibujo.setBounds(0, 0, lado, lado)
        dibujo.setTint(color)
        dibujo.draw(Canvas(mapa))
        return mapa
    }

    private fun opacos(mapa: Bitmap): Int {
        val pixeles = IntArray(mapa.width * mapa.height)
        mapa.getPixels(pixeles, 0, mapa.width, 0, 0, mapa.width, mapa.height)
        return pixeles.count { Color.alpha(it) > 0 }
    }

    @Test
    fun `hay iconos de todas las familias`() {
        val nombres = iconos.map { it.first }
        assertTrue(nombres.size >= 70)
        listOf("ic_radar_propio", "ic_alerta_averiado", "ic_nota_escuadra_der", "ic_nota_cambio_rasante").forEach {
            assertTrue(it, it in nombres)
        }
    }

    @Test
    fun `todos los iconos se pintan, con trazo y dentro de un lienzo cuadrado`() {
        iconos.forEach { (nombre, recurso) ->
            val dibujo = checkNotNull(contexto.getDrawable(recurso))
            assertEquals(nombre, dibujo.intrinsicWidth, dibujo.intrinsicHeight)
            val mapa = pintar(recurso, LADO_PX)
            assertTrue("$nombre se pinta (${opacos(mapa)} px)", opacos(mapa) > MINIMO_OPACOS)
            guardar(mapa, nombre)
        }
    }

    @Test
    fun `los iconos nuevos tienen el lienzo de 24`() {
        val densidad = contexto.resources.displayMetrics.density
        listOf(R.drawable.ic_radar_propio, R.drawable.ic_alerta_nieve, R.drawable.ic_nota_cambio_rasante).forEach {
            val dibujo = checkNotNull(contexto.getDrawable(it))
            assertEquals((24 * densidad).toInt(), dibujo.intrinsicWidth)
        }
    }

    @Test
    @Suppress("NestedBlockDepth") // recorre grados y píxeles comprobando cada espejo
    fun `la izquierda es el espejo de la derecha`() {
        for (grado in 1..6) {
            val derecha = pintar(derechas.getValue(grado), LADO_ESPEJO)
            val izquierda = pintar(izquierdas.getValue(grado), LADO_ESPEJO)
            var distintos = 0
            for (y in 0 until LADO_ESPEJO) {
                for (x in 0 until LADO_ESPEJO) {
                    val a = Color.alpha(derecha.getPixel(x, y)) > 0
                    val b = Color.alpha(izquierda.getPixel(LADO_ESPEJO - 1 - x, y)) > 0
                    if (a != b) distintos++
                }
            }
            // El suavizado de los bordes puede variar un píxel; la forma es la misma.
            assertTrue("grado $grado: $distintos píxeles distintos", distintos < MAX_DISTINTOS_ESPEJO)
        }
    }

    private val derechas =
        mapOf(
            1 to R.drawable.ic_nota_der_1,
            2 to R.drawable.ic_nota_der_2,
            3 to R.drawable.ic_nota_der_3,
            4 to R.drawable.ic_nota_der_4,
            5 to R.drawable.ic_nota_der_5,
            6 to R.drawable.ic_nota_der_6,
        )
    private val izquierdas =
        mapOf(
            1 to R.drawable.ic_nota_izq_1,
            2 to R.drawable.ic_nota_izq_2,
            3 to R.drawable.ic_nota_izq_3,
            4 to R.drawable.ic_nota_izq_4,
            5 to R.drawable.ic_nota_izq_5,
            6 to R.drawable.ic_nota_izq_6,
        )

    @Test
    fun `hoja de iconos para revisar a ojo`() {
        val celda = 120
        val columnas = 10
        val filas = (iconos.size + columnas - 1) / columnas
        val hoja = Bitmap.createBitmap(celda * columnas, celda * filas, Bitmap.Config.ARGB_8888)
        val lienzo = Canvas(hoja)
        lienzo.drawColor(0xFF0E0F12.toInt())
        val lado = 96
        iconos.forEachIndexed { i, (_, recurso) ->
            val x = (i % columnas) * celda + (celda - lado) / 2f
            val y = (i / columnas) * celda + (celda - lado) / 2f
            lienzo.drawBitmap(pintar(recurso, lado), x, y, null)
        }
        guardar(hoja, "hoja-iconos")
        assertTrue(opacos(hoja) > 0)
    }

    @Test
    fun `hoja de insignias del mapa sobre mapa claro, oscuro y satelite`() {
        val densidad = contexto.resources.displayMetrics.density
        val insignias = mutableListOf<Bitmap>()
        ClaseRadar.entries.forEach { insignias += placaRadar(contexto, iconoRadar(it)) }
        insignias += placaRadar(contexto, R.drawable.ic_radar_propio)
        imagenesDeIncidencias().forEach { insignias += romboIncidencia(contexto, it.icono, it.grave, it.programada) }
        TipoAviso.entries.forEach { insignias += insigniaAviso(contexto, iconoAviso(it), cuidado = it.esCuidado) }
        val celda = (46 * densidad).toInt()
        val columnas = 14
        val filas = (insignias.size + columnas - 1) / columnas
        val fondos = listOf(0xFFEDE8DA.toInt(), 0xFF1B1E24.toInt(), 0xFF3F5B3A.toInt())
        val hoja = Bitmap.createBitmap(celda * columnas, celda * filas * fondos.size, Bitmap.Config.ARGB_8888)
        val lienzo = Canvas(hoja)
        val pincel = Paint()
        fondos.forEachIndexed { banda, fondo ->
            pincel.color = fondo
            val arriba = (banda * celda * filas).toFloat()
            lienzo.drawRect(0f, arriba, hoja.width.toFloat(), arriba + celda * filas, pincel)
            insignias.forEachIndexed { i, insignia ->
                val x = (i % columnas) * celda + (celda - insignia.width) / 2f
                val y = (banda * filas + i / columnas) * celda + (celda - insignia.height) / 2f
                lienzo.drawBitmap(insignia, x, y, null)
            }
        }
        guardar(hoja, "hoja-insignias")
        val esperadas = ClaseRadar.entries.size + 1 + imagenesDeIncidencias().size + TipoAviso.entries.size
        assertEquals(esperadas, insignias.size)
    }
}
