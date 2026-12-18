package app.trombito.rallycopilot.ui.comun

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import app.trombito.rallycopilot.ui.resumen.IconosFuerzas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private const val LADO_PX = 96
private const val CELDA_PX = 120
private const val COLUMNAS = 10
private const val CALIDAD_PNG = 100
private const val MINIMO_OPACOS = 60
private const val MINIMO_ICONOS = 80
private const val ALFA_MAXIMO = 255
private const val TAMANO_ROTULO = 11f
private val GROSORES_PERMITIDOS = listOf(GROSOR_INTERFAZ, 2.5f)

/**
 * Pinta de verdad todos los vectores propios de la interfaz (`Iconos` y los de fuerzas G) y deja en
 * `build/tmp/iconos-ui/` la hoja de iconos en tema claro y oscuro para revisarlos a ojo. Comprueba el sistema: solo
 * trazos de 2 o 2,5 con extremos y uniones redondos, rejilla de 24 y un dibujo distinto por significado.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "xxhdpi")
class IconosInterfazHojaTest {
    private val iconos: List<Pair<String, ImageVector>> by lazy {
        val deIconos =
            Iconos::class.java.methods
                .filter { it.parameterCount == 0 && it.returnType == ImageVector::class.java }
                .filter { it.name.startsWith("get") }
                .map { it.name.removePrefix("get") to it.invoke(Iconos) as ImageVector }
        val deFuerzas =
            listOf("CurvaIzquierda" to IconosFuerzas.CurvaIzquierda, "CurvaDerecha" to IconosFuerzas.CurvaDerecha)
        (deIconos + deFuerzas).sortedBy { it.first }
    }

    private fun carpeta() = File("build/tmp/iconos-ui").apply { mkdirs() }

    private fun dibujar(
        nodo: VectorNode,
        lienzo: Canvas,
        color: Int,
    ) {
        when (nodo) {
            is VectorGroup -> {
                nodo.forEach { dibujar(it, lienzo, color) }
            }

            is VectorPath -> {
                val trazado = nodo.pathData.toPath().asAndroidPath()
                if (nodo.fill != null) {
                    val relleno = Paint(Paint.ANTI_ALIAS_FLAG)
                    relleno.style = Paint.Style.FILL
                    relleno.color = color
                    relleno.alpha = (nodo.fillAlpha * ALFA_MAXIMO).toInt()
                    lienzo.drawPath(trazado, relleno)
                }
                if (nodo.stroke != null) {
                    val trazo = Paint(Paint.ANTI_ALIAS_FLAG)
                    trazo.style = Paint.Style.STROKE
                    trazo.color = color
                    trazo.alpha = (nodo.strokeAlpha * ALFA_MAXIMO).toInt()
                    trazo.strokeWidth = nodo.strokeLineWidth
                    trazo.strokeCap = if (nodo.strokeLineCap == StrokeCap.Round) Paint.Cap.ROUND else Paint.Cap.BUTT
                    trazo.strokeJoin =
                        if (nodo.strokeLineJoin == StrokeJoin.Round) Paint.Join.ROUND else Paint.Join.MITER
                    lienzo.drawPath(trazado, trazo)
                }
            }
        }
    }

    private fun pintar(
        icono: ImageVector,
        lado: Int,
        color: Int,
    ): Bitmap {
        val mapa = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
        val lienzo = Canvas(mapa)
        lienzo.scale(lado / icono.viewportWidth, lado / icono.viewportHeight)
        dibujar(icono.root, lienzo, color)
        return mapa
    }

    private fun opacos(mapa: Bitmap): Int {
        val pixeles = IntArray(mapa.width * mapa.height)
        mapa.getPixels(pixeles, 0, mapa.width, 0, 0, mapa.width, mapa.height)
        return pixeles.count { Color.alpha(it) > 0 }
    }

    private fun trazos(icono: ImageVector): List<VectorPath> {
        val salida = mutableListOf<VectorPath>()

        fun recorrer(nodo: VectorNode) {
            when (nodo) {
                is VectorGroup -> nodo.forEach { recorrer(it) }
                is VectorPath -> salida += nodo
            }
        }
        recorrer(icono.root)
        return salida
    }

    private fun hoja(
        fondo: Int,
        tinta: Int,
        nombre: String,
    ) {
        val filas = (iconos.size + COLUMNAS - 1) / COLUMNAS
        val mapa = Bitmap.createBitmap(COLUMNAS * CELDA_PX, filas * CELDA_PX, Bitmap.Config.ARGB_8888)
        val lienzo = Canvas(mapa)
        lienzo.drawColor(fondo)
        val rotulo =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tinta
                textSize = TAMANO_ROTULO
                textAlign = Paint.Align.CENTER
            }
        iconos.forEachIndexed { posicion, (nombreIcono, icono) ->
            val x = (posicion % COLUMNAS) * CELDA_PX
            val y = (posicion / COLUMNAS) * CELDA_PX
            val margen = (CELDA_PX - LADO_PX) / 2f
            lienzo.drawBitmap(pintar(icono, LADO_PX, tinta), x + margen, y + margen / 2f, null)
            lienzo.drawText(nombreIcono, x + CELDA_PX / 2f, y + CELDA_PX - 3f, rotulo)
        }
        File(carpeta(), "$nombre.png").outputStream().use { mapa.compress(Bitmap.CompressFormat.PNG, CALIDAD_PNG, it) }
    }

    @Test
    fun `la hoja de iconos de la interfaz se pinta en tema claro y oscuro`() {
        assertTrue("Solo ${iconos.size} iconos", iconos.size >= MINIMO_ICONOS)
        hoja(fondo = Color.rgb(0x0E, 0x0F, 0x12), tinta = Color.rgb(0xEC, 0xED, 0xEF), nombre = "hoja-oscuro")
        hoja(fondo = Color.rgb(0xF3, 0xF2, 0xEE), tinta = Color.rgb(0x1A, 0x1C, 0x1E), nombre = "hoja-claro")
        assertTrue(File(carpeta(), "hoja-oscuro.png").length() > 0)
        assertTrue(File(carpeta(), "hoja-claro.png").length() > 0)
    }

    @Test
    fun `cada icono se lee y se dibuja, en lienzo de 24`() {
        iconos.forEach { (nombre, icono) ->
            assertEquals("$nombre: lienzo", 24f, icono.viewportWidth, 0f)
            assertEquals("$nombre: lienzo", 24f, icono.viewportHeight, 0f)
            val pintados = opacos(pintar(icono, LADO_PX, Color.WHITE))
            assertTrue("$nombre se pinta ($pintados px)", pintados > MINIMO_OPACOS)
        }
    }

    @Test
    fun `todos los trazos son de 2 o 2,5 con extremos y uniones redondos`() {
        iconos.forEach { (nombre, icono) ->
            trazos(icono).filter { it.stroke != null }.forEach { trazo ->
                assertTrue("$nombre: grosor ${trazo.strokeLineWidth}", trazo.strokeLineWidth in GROSORES_PERMITIDOS)
                assertEquals("$nombre: extremos", StrokeCap.Round, trazo.strokeLineCap)
                assertEquals("$nombre: uniones", StrokeJoin.Round, trazo.strokeLineJoin)
            }
        }
    }

    @Test
    fun `no hay dos iconos con el mismo dibujo`() {
        val dibujos = iconos.map { (nombre, icono) -> nombre to pintar(icono, LADO_PX, Color.WHITE) }
        for (a in dibujos.indices) {
            for (b in a + 1 until dibujos.size) {
                assertTrue(
                    "${dibujos[a].first} y ${dibujos[b].first} son el mismo dibujo",
                    !dibujos[a].second.sameAs(dibujos[b].second),
                )
            }
        }
    }

    @Test
    fun `los duplicados de antes ya no existen en la interfaz`() {
        val nombres = iconos.map { it.first }.toSet()
        listOf("Compartir", "Candado", "Wifi", "Bandera", "BanderaSalida", "Velocimetro", "Empezar", "Pausa").forEach {
            assertEquals("$it debe existir una sola vez", 1, iconos.count { (nombre, _) -> nombre == it })
        }
        listOf("Reloj", "Regla", "Microfono", "Descarga").forEach { assertTrue(it, it in nombres) }
    }
}
