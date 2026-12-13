package app.trombito.rallycopilot.data.repeticion.rotulos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.repeticion.Camara
import app.trombito.rallycopilot.motor.repeticion.Destacado
import app.trombito.rallycopilot.motor.repeticion.EstadoRotulos
import app.trombito.rallycopilot.motor.repeticion.EstadoTramo
import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import app.trombito.rallycopilot.motor.repeticion.Fotograma
import app.trombito.rallycopilot.motor.repeticion.NotaVisible
import app.trombito.rallycopilot.motor.repeticion.TipoDestacado
import app.trombito.rallycopilot.motor.repeticion.TipoPlano
import app.trombito.rallycopilot.motor.repeticion.Vec3
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.sin

private const val DURACION_S = 50.0
private const val TARJETA_DESDE_S = 48.0
private const val TOLERANCIA_PX = 3
private const val NOMBRE_TRAMO = "Sóller - Deià"
private const val NOMBRE_LARGO =
    "Camí vell de Sa Calobra por el Coll dels Reis y la Carretera de Sóller (Ma-10) tramo completo"
private const val FONDO_REVISION = 0xFF4E5D45.toInt()

/**
 * Dibuja fotogramas reales de los rótulos con los gráficos nativos de Robolectric (vertical y horizontal), deja los PNG
 * en `build/tmp/rotulos/` para revisarlos a ojo y comprueba lo importante: no lanza, la velocidad no sale si no se
 * quiere, nada se pinta fuera de su caja ni de la zona segura aunque los valores sean los peores, y dibujar dos veces
 * el mismo fotograma da el mismo resultado (no queda estado de uno a otro).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RotulosVideoTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val formatos = FormatoRender.entries

    private fun perfil() =
        PerfilAltitud(
            DoubleArray(PUNTOS_PERFIL) { it * 720.0 },
            DoubleArray(PUNTOS_PERFIL) { 300.0 + 200.0 * sin(it / 8.0) },
            doubleArrayOf(5_000.0, 20_000.0),
        )

    private fun datos(
        formato: FormatoRender,
        mostrarVelocidad: Boolean = true,
        media: Double? = 17.5,
        resumen: ResumenFinal? = resumenNormal(media),
    ) = DatosRotulos(
        formato = formato,
        textos = TextosRotulos.desde(contexto.resources),
        perfil = perfil(),
        tramos =
            listOf(
                DatosTramo(
                    NOMBRE_TRAMO,
                    "Ma-10",
                    listOf(SectorRotulo(2, 8_000.0, 20_000.0, 62_300L, EstadoSector.MEJOR)),
                ),
                DatosTramo(
                    NOMBRE_LARGO,
                    "Ma-2141",
                    listOf(SectorRotulo(12, 8_000.0, 20_000.0, 3_599_999L, EstadoSector.PEOR)),
                ),
                DatosTramo("Otro tramo", "N-340"),
            ),
        resumen = resumen,
        estilo = EstiloRotulos(mostrarVelocidad, 45.0, contexto.getDrawable(R.drawable.mascota_rally)),
    )

    private fun resumenNormal(media: Double?) =
        ResumenFinal(36_200.0, 2_172_000L, media, 2, FuerzasG(0.62, 0.48, 0.31), TARJETA_DESDE_S)

    @Suppress("LongParameterList")
    private fun estado(
        velocidadMs: Double? = 25.0,
        tramo: EstadoTramo? = EstadoTramo(NOMBRE_TRAMO, 125_400L, -3_100L, false, false),
        nota: NotaVisible? = NotaVisible("izquierda tres larga", 3),
        destacado: Destacado? = null,
        logo: Boolean = true,
        distanciaM: Double = 12_345.0,
        alturaM: Double = 410.0,
    ) = EstadoRotulos(1_250_000L, distanciaM, velocidadMs, alturaM, tramo, nota, destacado, logo)

    private fun fotograma(
        rotulos: EstadoRotulos,
        tiempoS: Double = 20.0,
    ) = Fotograma(
        indice = 0,
        tiempoS = tiempoS,
        camara = Camara(Vec3(0.0, 0.0, 100.0), Vec3(0.0, 100.0, 0.0), 0.0, 45.0),
        progreso = 0.4,
        coche = Vec3(0.0, 0.0, 0.0),
        rumboCocheGrados = 0.0,
        plano = TipoPlano.PERSECUCION,
        rotulos = rotulos,
    )

    private fun pixeles(mapa: Bitmap): IntArray {
        val salida = IntArray(mapa.width * mapa.height)
        mapa.getPixels(salida, 0, mapa.width, 0, 0, mapa.width, mapa.height)
        return salida
    }

    private fun opacosEn(
        mapa: Bitmap,
        caja: Caja,
    ): Int {
        val px = pixeles(mapa)
        var total = 0
        for (y in caja.arriba.toInt().coerceAtLeast(0) until caja.abajo.toInt().coerceAtMost(mapa.height)) {
            for (x in caja.izq.toInt().coerceAtLeast(0) until caja.der.toInt().coerceAtMost(mapa.width)) {
                if (px[y * mapa.width + x] ushr ALFA_BITS != 0) total++
            }
        }
        return total
    }

    /** Píxeles con algo pintado que no caen dentro de ninguna de las [cajas] (con [TOLERANCIA_PX] de holgura). */
    private fun fueraDe(
        mapa: Bitmap,
        cajas: List<Caja>,
    ): Int {
        val px = pixeles(mapa)
        var fuera = 0
        for (y in 0 until mapa.height) {
            for (x in 0 until mapa.width) {
                if (px[y * mapa.width + x] ushr ALFA_BITS == 0) continue
                val dentro =
                    cajas.any {
                        x >= it.izq - TOLERANCIA_PX && x < it.der + TOLERANCIA_PX &&
                            y >= it.arriba - TOLERANCIA_PX && y < it.abajo + TOLERANCIA_PX
                    }
                if (!dentro) fuera++
            }
        }
        return fuera
    }

    private fun guardar(
        mapa: Bitmap,
        nombre: String,
    ) {
        // Sobre un fondo liso para poder revisarlo a ojo (el real es transparente).
        val revision = Bitmap.createBitmap(mapa.width, mapa.height, Bitmap.Config.ARGB_8888)
        val lienzo = Canvas(revision)
        lienzo.drawColor(FONDO_REVISION)
        lienzo.drawBitmap(mapa, 0f, 0f, null)
        val carpeta = File("build/tmp/rotulos").apply { mkdirs() }
        File(carpeta, "$nombre.png").outputStream().use {
            revision.compress(Bitmap.CompressFormat.PNG, CALIDAD_PNG, it)
        }
    }

    @Test
    fun `dibuja un fotograma de cada formato y guarda el PNG`() {
        for (formato in formatos) {
            val rotulos = RotulosVideo(datos(formato))
            val destacado = Destacado(TipoDestacado.PICO_G, "Horquilla", 0.62)
            val mapa = rotulos.dibujar(fotograma(estado(destacado = destacado)))
            assertEquals(formato.ancho, mapa.width)
            assertEquals(formato.alto, mapa.height)
            assertTrue("sin nada pintado en $formato", opacosEn(mapa, rotulos.geometria.zonaSegura) > 0)
            guardar(mapa, "juego_${formato.name.lowercase()}")
            assertEquals(0, rotulos.textosAcortados)
        }
    }

    @Test
    fun `las notas completas del copiloto caben sin acortarse, en una o dos lineas`() {
        val frases =
            listOf(
                "izquierda 2 abre" to 2,
                "derecha 4 larga" to 4,
                "horquilla derecha" to 1,
                "izquierda escuadra" to 1,
                "horquilla izquierda muy larga cierra" to 1,
                "derecha 1 muy larga abre" to 1,
            )
        for (formato in formatos) {
            for ((frase, grado) in frases) {
                val rotulos = RotulosVideo(datos(formato))
                val g = rotulos.geometria
                val mapa = rotulos.dibujar(fotograma(estado(nota = NotaVisible(frase, grado))))
                assertEquals("$formato «$frase» se acorto", 0, rotulos.textosAcortados)
                assertEquals("$formato «$frase» fuera de las cajas", 0, fueraDe(mapa, g.cajasDeJuego()))
                if (frase.length > 30) guardar(mapa, "nota_larga_${formato.name.lowercase()}")
            }
        }
    }

    @Test
    fun `dibuja la tarjeta final de cada formato y guarda el PNG`() {
        for (formato in formatos) {
            val rotulos = RotulosVideo(datos(formato))
            val mapa = rotulos.dibujar(fotograma(estado(tramo = null, nota = null), tiempoS = DURACION_S))
            val g = rotulos.geometria
            assertTrue("la tarjeta no se pinta en $formato", opacosEn(mapa, g.tarjeta) > 0)
            val izquierdaCrono = Caja(g.crono.izq, g.crono.arriba, g.crono.izq + CRONO_PARCIAL_PX, g.crono.abajo)
            assertEquals("los rótulos de juego siguen visibles bajo la tarjeta", 0, opacosEn(mapa, izquierdaCrono))
            assertEquals("la tarjeta se sale de su caja", 0, fueraDe(mapa, listOf(g.tarjeta)))
            guardar(mapa, "tarjeta_${formato.name.lowercase()}")
        }
    }

    @Test
    fun `sin velocidad no se pinta la velocidad ni la media de la tarjeta`() {
        for (formato in formatos) {
            val con = RotulosVideo(datos(formato))
            val sin = RotulosVideo(datos(formato, mostrarVelocidad = false))
            val caja = sin.geometria.velocidad
            assertTrue("con velocidad debe verse", opacosEn(con.dibujar(fotograma(estado())), caja) > 0)
            assertEquals("la velocidad no debe salir", 0, opacosEn(sin.dibujar(fotograma(estado())), caja))
            // El estado ya la trae a null cuando el usuario no la quiere; aun así no debe salir por la bandera.
            assertEquals(0, opacosEn(sin.dibujar(fotograma(estado(velocidadMs = null))), caja))
            val tarjetaSinMedia = pixeles(sin.dibujar(fotograma(estado(), DURACION_S))).copyOf()
            val otra = RotulosVideo(datos(formato, mostrarVelocidad = false, media = null))
            assertArrayEquals(tarjetaSinMedia, pixeles(otra.dibujar(fotograma(estado(), DURACION_S))))
        }
    }

    @Test
    fun `con los peores valores nada se pinta fuera de su caja`() {
        val peor =
            estado(
                velocidadMs = 82.0,
                tramo = EstadoTramo(NOMBRE_LARGO, 7_199_900L, 123_400L, true, false),
                nota = NotaVisible("izquierda tres larga cierra sobre el puente estrecho y se abre", 1),
                destacado = Destacado(TipoDestacado.PICO_G, "FRENADA EN CURVA DERECHA MUY LARGA", 1.234),
            )
        for (formato in formatos) {
            val rotulos = RotulosVideo(datos(formato))
            val g = rotulos.geometria
            val mapa = rotulos.dibujar(fotograma(peor))
            assertTrue("$formato: el tramo y la nota tan largos deben acortarse", rotulos.textosAcortados > 0)
            assertEquals("$formato: pintado fuera de las cajas", 0, fueraDe(mapa, g.cajasDeJuego()))
            assertEquals("$formato: pintado fuera de la zona segura", 0, fueraDe(mapa, listOf(g.zonaSegura)))
            guardar(mapa, "peor_${formato.name.lowercase()}")
        }
    }

    @Test
    fun `el tramo y el delta salen cuando toca y no sin tramo ni sin pasada previa`() {
        for (formato in formatos) {
            val rotulos = RotulosVideo(datos(formato))
            val g = rotulos.geometria
            val enTramo = rotulos.dibujar(fotograma(estado()))
            assertTrue("delta", opacosEn(enTramo, g.delta) > 0)
            assertTrue("tramo", opacosEn(enTramo, g.tramo) > 0)
            val sinTramo = rotulos.dibujar(fotograma(estado(tramo = null)))
            assertEquals("sin tramo no hay delta", 0, opacosEn(sinTramo, g.delta))
            val sinReferencia = rotulos.dibujar(fotograma(estado(tramo = EstadoTramo("T", 5_000L, null, false, false))))
            assertEquals("sin pasada previa no hay delta", 0, opacosEn(sinReferencia, g.delta))
        }
    }

    @Test
    fun `el logo y la marca dependen de la opcion`() {
        for (formato in formatos) {
            val rotulos = RotulosVideo(datos(formato))
            val marca = rotulos.geometria.marca
            assertTrue(opacosEn(rotulos.dibujar(fotograma(estado(logo = true))), marca) > 0)
            assertEquals(0, opacosEn(rotulos.dibujar(fotograma(estado(logo = false))), marca))
        }
    }

    @Test
    fun `las balizas quedan con su etiqueta dentro de la zona segura`() {
        for (formato in formatos) {
            val rotulos = RotulosVideo(datos(formato, resumen = null))
            val z = rotulos.geometria.zonaSegura
            val balizas = BalizasPantalla()
            balizas.anadir(TipoBaliza.SALIDA, z.izq + 25f, z.centroY)
            balizas.anadir(TipoBaliza.META, z.der - 25f, z.centroY + 150f)
            balizas.anadir(TipoBaliza.PICO_G, z.centroX, z.arriba + 30f, 1, 0.62)
            balizas.anadir(TipoBaliza.PICO_G, z.centroX + 200f, z.abajo - 30f, 12, 1.234)
            balizas.anadir(TipoBaliza.FANTASMA, z.centroX - 150f, z.centroY, -3_100)
            balizas.anadir(TipoBaliza.FANTASMA, z.centroX + 150f, z.centroY + 300f, 1_200)
            balizas.anadir(TipoBaliza.PICO_G, Float.NaN, 100f)
            balizas.anadir(TipoBaliza.PICO_G, -500f, 100f)
            val base = rotulos.dibujar(fotograma(estado()))
            val sin = pixeles(base).copyOf()
            val con = pixeles(rotulos.dibujar(fotograma(estado()), balizas))
            assertTrue("las balizas no cambian nada", !sin.contentEquals(con))
            val mapa = rotulos.bitmap
            assertEquals("$formato: pintado fuera de la zona segura", 0, fueraDe(mapa, listOf(z)))
            guardar(mapa, "balizas_${formato.name.lowercase()}")
        }
    }

    @Test
    fun `dibujar el mismo fotograma dos veces da lo mismo y devuelve el mismo mapa`() {
        for (formato in formatos) {
            val rotulos = RotulosVideo(datos(formato))
            val f = fotograma(estado(destacado = Destacado(TipoDestacado.CUMBRE, "Cota máx", 620.0)))
            val primero = pixeles(rotulos.dibujar(f)).copyOf()
            rotulos.dibujar(fotograma(estado(tramo = null, nota = null, velocidadMs = null), DURACION_S))
            val segundo = rotulos.dibujar(f)
            assertSame(rotulos.bitmap, segundo)
            assertArrayEquals(primero, pixeles(segundo))
        }
    }

    @Test
    fun `la escala ligera da un mapa mas pequeno con las mismas proporciones`() {
        val rotulos = RotulosVideo(datos(FormatoRender.VERTICAL_9_16), escala = 2f / 3f)
        val mapa = rotulos.dibujar(fotograma(estado()))
        assertEquals(720, mapa.width)
        assertEquals(1280, mapa.height)
        assertEquals(0, fueraDe(mapa, rotulos.geometria.cajasDeJuego()))
    }

    @Test
    fun `la meta con record, la entrada del tramo y la tarjeta extrema se quedan en su sitio`() {
        val record = EstadoTramo(NOMBRE_LARGO, 7_199_900L, -123_400L, true, true)
        val extremo = ResumenFinal(1_234_500.0, 359_999_000L, 83.0, 99, FuerzasG(12.34, 12.34, 12.34), TARJETA_DESDE_S)
        for (formato in formatos) {
            val rotulos = RotulosVideo(datos(formato))
            val g = rotulos.geometria
            val meta = rotulos.dibujar(fotograma(estado(tramo = record, velocidadMs = 82.0)))
            assertTrue("sello RÉCORD y META", opacosEn(meta, g.crono) > 0)
            assertEquals("$formato: la meta se sale de las cajas", 0, fueraDe(meta, g.cajasDeJuego()))
            guardar(meta, "meta_record_${formato.name.lowercase()}")
            val sinRecord = fotograma(estado(tramo = record.copy(esRecord = false)))
            val sinSello = RotulosVideo(datos(formato)).dibujar(sinRecord)
            assertTrue("el sello cambia el crono", !pixeles(meta).contentEquals(pixeles(sinSello)))
            val grande = RotulosVideo(datos(formato, resumen = extremo))
            val tarjeta = grande.dibujar(fotograma(estado(tramo = null, nota = null), tiempoS = DURACION_S))
            assertEquals("$formato: la tarjeta extrema se sale", 0, fueraDe(tarjeta, listOf(grande.geometria.tarjeta)))
            guardar(tarjeta, "tarjeta_extrema_${formato.name.lowercase()}")
        }
    }

    @Test
    fun `la entrada del tramo es transitoria y nunca sale de la zona segura`() {
        for (formato in formatos) {
            val rotulos = RotulosVideo(datos(formato))
            val g = rotulos.geometria
            val inicio = EstadoTramo(NOMBRE_TRAMO, 0L, -3_100L, false, false)
            val enCero = rotulos.dibujar(fotograma(estado(tramo = inicio)))
            assertEquals("$formato: en el instante 0 aún no se ve el crono", 0, opacosEn(enCero, g.crono))
            assertEquals("$formato: ni el tramo", 0, opacosEn(enCero, g.tramo))
            for (ms in listOf(60L, 150L, 300L)) {
                val mapa = rotulos.dibujar(fotograma(estado(tramo = inicio.copy(cronoMs = ms))))
                assertEquals("$formato $ms ms: fuera de la zona segura", 0, fueraDe(mapa, listOf(g.zonaSegura)))
            }
            // El mapa es siempre el mismo objeto: se cuenta justo después de dibujar cada fotograma.
            val medio = opacosEn(rotulos.dibujar(fotograma(estado(tramo = inicio.copy(cronoMs = 150L)))), g.crono)
            assertTrue("$formato: a mitad de la entrada el crono asoma", medio > 0)
            val dentro = opacosEn(rotulos.dibujar(fotograma(estado(tramo = inicio.copy(cronoMs = 5_000L)))), g.crono)
            assertTrue("$formato: pasada la entrada está entero", dentro > medio)
        }
    }

    @Test
    fun `el cursor del perfil sale de la curva y no depende de la altura del estado`() {
        for (formato in formatos) {
            val rotulos = RotulosVideo(datos(formato))
            val g = rotulos.geometria
            val base = pixeles(rotulos.dibujar(fotograma(estado(alturaM = 410.0)))).copyOf()
            val otra = pixeles(rotulos.dibujar(fotograma(estado(alturaM = 5_000.0))))
            assertArrayEquals("$formato: el cursor usa la curva del perfil", base, otra)
            // Distancias fuera del perfil y alturas absurdas: el cursor se acota y no se sale de su caja.
            for (d in listOf(-500.0, 0.0, 35_999.0, 99_999_999.0)) {
                val mapa = rotulos.dibujar(fotograma(estado(distanciaM = d, alturaM = -9_000.0)))
                assertEquals("$formato d=$d", 0, fueraDe(mapa, g.cajasDeJuego()))
            }
        }
    }

    @Test
    fun `una baliza deja de verse en el fotograma siguiente sin tocar el resto`() {
        for (formato in formatos) {
            val rotulos = RotulosVideo(datos(formato, resumen = null))
            val z = rotulos.geometria.zonaSegura
            val sin = pixeles(rotulos.dibujar(fotograma(estado()))).copyOf()
            val balizas = BalizasPantalla()
            balizas.anadir(TipoBaliza.PICO_G, z.centroX, z.centroY, 3, 0.62)
            val con = pixeles(rotulos.dibujar(fotograma(estado()), balizas)).copyOf()
            assertTrue("la baliza se ve", !sin.contentEquals(con))
            assertArrayEquals("la baliza no se borra", sin, pixeles(rotulos.dibujar(fotograma(estado()))))
        }
    }

    @Test
    fun `los textos no llevan creditos de datos`() {
        val prohibidos = listOf("openstreetmap", "osm", "ign", "dgt", "©", "odbl", "copyright")
        val campos = R.string::class.java.fields.filter { it.name.startsWith("rotulos_") }
        assertTrue("no encuentro los textos de los rótulos", campos.size > 10)
        for (campo in campos) {
            val texto = contexto.resources.getString(campo.getInt(null)).lowercase()
            for (p in prohibidos) assertTrue("${campo.name} contiene «$p»", !texto.contains(p))
        }
    }

    @Test
    fun `la mediana de muchos fotogramas cabe en el presupuesto`() {
        val rotulos = RotulosVideo(datos(FormatoRender.VERTICAL_9_16))
        val nota = NotaVisible("izquierda tres larga", 3)
        val destacado = Destacado(TipoDestacado.PICO_G, "Horquilla", 0.62)
        val fotogramas =
            List(MEDIDAS) {
                val tramo = EstadoTramo(NOMBRE_TRAMO, 125_400L + it * 33L, -3_100L + it * 10L, false, false)
                fotograma(
                    estado(
                        velocidadMs = 20.0 + it % 20,
                        tramo = tramo,
                        nota = nota.takeIf { _ -> it % 3 == 0 },
                        destacado = destacado.takeIf { _ -> it % 5 == 0 },
                        distanciaM = 500.0 * it,
                    ),
                    tiempoS = 20.0 + it / 30.0,
                )
            }
        repeat(CALENTAMIENTO) { rotulos.dibujar(fotogramas[it]) }
        val ms = DoubleArray(MEDIDAS)
        for (i in fotogramas.indices) {
            val inicio = System.nanoTime()
            rotulos.dibujar(fotogramas[i])
            ms[i] = (System.nanoTime() - inicio) / NS_POR_MS
        }
        ms.sort()
        val mediana = ms[MEDIDAS / 2]
        val p95 = ms[MEDIDAS * 95 / 100]
        println("Rótulos 1080 × 1920 (Robolectric, CPU de PC): mediana %.2f ms, p95 %.2f ms".format(mediana, p95))
        // Objetivo en el móvil: < 4 ms por fotograma a 1080p (dibujo por CPU, capas estáticas cacheadas, sin borrar
        // el mapa entero). Robolectric corre en la JVM del PC y con sombras, así que se exige una cota mucho más
        // holgada: sirve para cazar regresiones gordas, no para certificar los 4 ms (eso se mide en el dispositivo).
        assertTrue("mediana $mediana ms", mediana < MEDIANA_MAX_MS)
    }

    private companion object {
        const val PUNTOS_PERFIL = 50
        const val ALFA_BITS = 24
        const val CALIDAD_PNG = 100
        const val CRONO_PARCIAL_PX = 200f
        const val CALENTAMIENTO = 5
        const val MEDIDAS = 120
        const val NS_POR_MS = 1_000_000.0
        const val MEDIANA_MAX_MS = 40.0
    }
}
