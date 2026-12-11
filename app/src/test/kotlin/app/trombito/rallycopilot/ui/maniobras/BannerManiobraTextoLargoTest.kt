package app.trombito.rallycopilot.ui.maniobras

import androidx.compose.foundation.layout.width
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import app.trombito.rallycopilot.ui.comun.sinSaltoEnGuion
import app.trombito.rallycopilot.ui.navegacion.guiado.abreviarVias
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * El banner de maniobra tiene letra fija y altura fija: la frase se parte solo entre palabras, en dos líneas como
 * máximo, sin «…» ni desplazarse; la calle va aparte y es lo único que puede acabar en «…». Se recorren todas las
 * frases que genera `FrasesManiobra` (todos los tipos, salidas de rotonda, vías con placa y sin ella, con y sin
 * «cruce»), por el mismo camino que el panel guiado (separar la placa), a 440 dpi, en el ancho más estrecho y en
 * 393 dp, con letra del sistema 1,0 y 1,3, en tema claro y oscuro.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h851dp-440dpi")
class BannerManiobraTextoLargoTest : BannerTextoBase() {
    @Test
    fun `todas las frases del glosario caben en dos lineas sin partir palabras ni elipsis con altura constante`() {
        assertTrue("el glosario debería dar decenas de frases: ${glosario.size}", glosario.size > 30)
        val casos = listOf(corta) + glosario
        for (ancho in ANCHOS_BANNER_DP) {
            for (letra in LETRAS) {
                for (oscuro in listOf(true, false)) {
                    montar(casos, oscuro, letra, ancho)
                    val contexto = "ancho=$ancho letra=$letra oscuro=$oscuro"
                    val frases = etiquetados(ETIQUETA_BANNER_FRASE)
                    val fichas = etiquetados(ETIQUETA_BANNER_SIGUIENTE)
                    assertEquals("$contexto: frases", casos.size, frases.size)
                    assertEquals("$contexto: fichas", casos.size, fichas.size)
                    alturasIguales("$contexto banners", etiquetados(ETIQUETA_BANNER).map { it.size.height.toFloat() })
                    alturasIguales("$contexto fichas", fichas.map { it.size.height.toFloat() })
                    casos.forEachIndexed { i, caso ->
                        val d = checkNotNull(disposicion(frases[i])) { "$contexto: sin texto de «${caso.frase}»" }
                        val fallos = problemasDeAjuste(d, maxLineas = 2)
                        assertTrue("$contexto: «${caso.frase}» (placa ${caso.via}): $fallos", fallos.isEmpty())
                        val df = checkNotNull(disposicion(textoDeFicha(fichas[i])))
                        val fallosFicha = problemasDeAjuste(df, maxLineas = 2)
                        assertTrue("$contexto: ficha «${caso.siguiente}»: $fallosFicha", fallosFicha.isEmpty())
                    }
                }
            }
        }
    }

    @Test
    fun `la calle va aparte, puede acabar en puntos suspensivos y el banner mide siempre lo mismo`() {
        val bases = listOf("rotonda, décima salida", "cruce, cerrada izquierda")
        val casos =
            listOf(corta) +
                nombres.flatMap { nombre ->
                    bases.map { Caso(TipoManiobra.CERRADA_IZQUIERDA, it, null, it, abreviarVias(nombre)) }
                }
        for (ancho in ANCHOS_BANNER_DP) {
            for (letra in LETRAS) {
                for (oscuro in listOf(true, false)) {
                    montar(casos, oscuro, letra, ancho)
                    val contexto = "ancho=$ancho letra=$letra oscuro=$oscuro"
                    alturasIguales("$contexto banners", etiquetados(ETIQUETA_BANNER).map { it.size.height.toFloat() })
                    val fichas = etiquetados(ETIQUETA_BANNER_SIGUIENTE)
                    alturasIguales("$contexto fichas", fichas.map { it.size.height.toFloat() })
                    etiquetados(ETIQUETA_BANNER_FRASE).forEachIndexed { i, nodo ->
                        val fallos = problemasDeAjuste(checkNotNull(disposicion(nodo)), maxLineas = 2)
                        assertTrue("$contexto: «${casos[i].frase}»: $fallos", fallos.isEmpty())
                    }
                    val calles = etiquetados(ETIQUETA_BANNER_CALLE)
                    assertEquals("$contexto: calles", casos.size - 1, calles.size)
                    calles.forEachIndexed { i, nodo ->
                        val d = checkNotNull(disposicion(nodo))
                        assertEquals("$contexto: «${casos[i + 1].calle}» en una línea", 1, d.lineCount)
                        assertTrue("$contexto: la calle sale de su caja", d.getLineRight(0) <= d.size.width + 1f)
                        // Los cuatro nombres habituales (2 casos por nombre) caben sin puntos suspensivos.
                        if (i < NOMBRES_HABITUALES * bases.size) {
                            assertTrue("$contexto: «${casos[i + 1].calle}» no debería cortarse", !d.isLineEllipsized(0))
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `la instruccion libre de Valhalla corta entre palabras, mide lo mismo y solo ella puede acabar en puntos`() {
        val libres =
            listOf(
                "Gira a la izquierda",
                "Gira a la derecha para tomar la rampa hacia Palma de Mallorca por la carretera Ma-20",
                "Continúa recto por el Camí Vell de Sóller y toma la tercera salida de la rotonda de Inca",
            )
        val casos =
            listOf(corta) +
                libres.map { Caso(TipoManiobra.OTRA, it, null, it, tipoSiguiente = TipoManiobra.OTRA) }
        for (ancho in ANCHOS_BANNER_DP) {
            for (letra in LETRAS) {
                for (oscuro in listOf(true, false)) {
                    montar(casos, oscuro, letra, ancho)
                    val contexto = "ancho=$ancho letra=$letra oscuro=$oscuro"
                    alturasIguales("$contexto banners", etiquetados(ETIQUETA_BANNER).map { it.size.height.toFloat() })
                    val fichas = etiquetados(ETIQUETA_BANNER_SIGUIENTE)
                    alturasIguales("$contexto fichas", fichas.map { it.size.height.toFloat() })
                    val frases = etiquetados(ETIQUETA_BANNER_FRASE)
                    casos.forEachIndexed { i, caso ->
                        val textos = listOf(disposicion(frases[i]), disposicion(textoDeFicha(fichas[i])))
                        textos.forEach {
                            val d = checkNotNull(it)
                            assertTrue("$contexto: «${caso.frase}» ${d.lineCount} líneas", d.lineCount <= 2)
                            (1 until d.lineCount).forEach { l ->
                                val antes = d.layoutInput.text.text[d.getLineStart(l) - 1]
                                assertTrue("$contexto: «${caso.frase}» parte una palabra", antes == ' ')
                            }
                        }
                        // La instrucción corta cabe entera, sin «…».
                        if (i <= 1) {
                            val corte = checkNotNull(textos[0]).isLineEllipsized(0)
                            assertTrue("$contexto: «${caso.frase}» no debería cortarse", !corte)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `la ficha de luego con una rotonda cabe en dos lineas con cualquier salida y con placa`() {
        val casos =
            listOf(corta) +
                (1..10).flatMap { salida ->
                    listOf(null, "AP-1234a").map {
                        Caso(
                            TipoManiobra.DERECHA,
                            "recto",
                            null,
                            "rotonda",
                            tipoSiguiente = TipoManiobra.ROTONDA_ENTRADA,
                            siguienteSalida = salida,
                            siguienteVia = it,
                        )
                    }
                }
        for (ancho in ANCHOS_BANNER_DP) {
            for (letra in LETRAS) {
                for (oscuro in listOf(true, false)) {
                    montar(casos, oscuro, letra, ancho)
                    val contexto = "ancho=$ancho letra=$letra oscuro=$oscuro"
                    val fichas = etiquetados(ETIQUETA_BANNER_SIGUIENTE)
                    alturasIguales("$contexto fichas", fichas.map { it.size.height.toFloat() })
                    alturasIguales("$contexto banners", etiquetados(ETIQUETA_BANNER).map { it.size.height.toFloat() })
                    casos.forEachIndexed { i, caso ->
                        val d = checkNotNull(disposicion(textoDeFicha(fichas[i])))
                        val fallos = problemasDeAjuste(d, maxLineas = 2)
                        val cual = "${caso.siguienteSalida}/${caso.siguienteVia}"
                        assertTrue("$contexto: rotonda $cual: $fallos", fallos.isEmpty())
                    }
                }
            }
        }
    }

    @Test
    fun `el guion de una referencia pasa a no separable y el resto del texto queda igual`() {
        assertEquals("cruce, izquierda, Ma\u201110", sinSaltoEnGuion("cruce, izquierda, Ma-10"))
        assertEquals("recto - ahora", sinSaltoEnGuion("recto - ahora"))
    }
}
