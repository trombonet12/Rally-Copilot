package app.trombito.rallycopilot.ui.maniobras

import app.trombito.rallycopilot.domain.ajustes.TamanoTextoConduccion
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val FRASE_NORMAL_DP = 14f
private const val TOLERANCIA_DP = 0.05f

/**
 * Cada paso del ajuste «Tamaño del texto de conducción» en el banner de maniobra: con Normal las letras son las de
 * la 2.5 (frase de 14 dp); con Grande y Muy grande crecen (nunca bajan al subir el paso), y en el peor caso —las frases
 * más largas del glosario, la ficha «Luego» y la cifra de la distancia junto a una placa—, a 440 dpi, en los tres
 * anchos, con letra del sistema 1,0 y 1,3 y en claro y oscuro, no se corta nada: la frase cabe en dos líneas partidas
 * solo entre palabras, la ficha en una, la distancia en una línea dentro de su caja, y el banner mide lo mismo con
 * cualquier frase.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h851dp-440dpi")
class BannerManiobraTamanoTextoTest : BannerTextoBase() {
    /** Las frases más largas del glosario (las que fijan la letra) más la corta, para no montar cientos de banners. */
    private val peores: List<Caso> =
        listOf(corta) + glosario.sortedByDescending { it.siguiente.length }.distinctBy { it.frase }.take(12)

    /** La letra de la frase en dp reales (el estilo va en sp: dp = sp × escala de la letra del sistema). */
    private fun frasesDp(letra: Float): List<Float> =
        etiquetados(ETIQUETA_BANNER_FRASE).map {
            val estilo = checkNotNull(disposicion(it)).layoutInput.style
            estilo.fontSize.value * letra
        }

    @Test
    fun `cada paso del ajuste cabe sin cortes en el peor caso y no baja al subir el paso`() {
        for (ancho in ANCHOS_BANNER_DP) {
            for (letra in LETRAS) {
                for (oscuro in listOf(true, false)) comprobarPasos(ancho, letra, oscuro)
            }
        }
    }

    private fun comprobarPasos(
        ancho: Int,
        letra: Float,
        oscuro: Boolean,
    ) {
        val frasePorPaso = mutableListOf<Float>()
        for (tamano in TamanoTextoConduccion.entries) {
            montar(peores, oscuro, letra, ancho, tamano = tamano)
            val contexto = "ancho=$ancho letra=$letra oscuro=$oscuro tamano=$tamano"
            comprobarSinCortes(contexto, peores)
            val tamanos = frasesDp(letra).distinct()
            assertEquals("$contexto: la letra de la frase cambia con el texto: $tamanos", 1, tamanos.size)
            frasePorPaso += tamanos.first()
        }
        val contexto = "ancho=$ancho letra=$letra oscuro=$oscuro: frase por paso $frasePorPaso"
        assertEquals("Normal es la letra de la 2.5. $contexto", FRASE_NORMAL_DP, frasePorPaso[0], TOLERANCIA_DP)
        frasePorPaso.zipWithNext().forEach { (menor, mayor) ->
            assertTrue("la letra baja al subir el paso. $contexto", mayor >= menor - TOLERANCIA_DP)
        }
    }

    private fun comprobarSinCortes(
        contexto: String,
        casos: List<Caso>,
    ) {
        val frases = etiquetados(ETIQUETA_BANNER_FRASE)
        val fichas = etiquetados(ETIQUETA_BANNER_SIGUIENTE)
        assertEquals("$contexto: frases", casos.size, frases.size)
        assertEquals("$contexto: fichas", casos.size, fichas.size)
        alturasPorCalle(contexto, casos, etiquetados(ETIQUETA_BANNER))
        alturasIguales("$contexto fichas", fichas.map { it.size.height.toFloat() })
        casos.forEachIndexed { i, caso ->
            val fallos = problemasDeAjuste(checkNotNull(disposicion(frases[i])), maxLineas = LINEAS_FRASE)
            assertTrue("$contexto: «${caso.frase}»: $fallos", fallos.isEmpty())
            val fallosFicha = problemasDeAjuste(checkNotNull(disposicion(textoDeFicha(fichas[i]))), maxLineas = 1)
            assertTrue("$contexto: ficha «${caso.siguiente}»: $fallosFicha", fallosFicha.isEmpty())
        }
    }

    @Test
    fun `la distancia cabe en una linea junto a la placa con cualquier paso`() {
        val casos =
            listOf(null, "Ma-10", "Ma-1110", "AP-1").map {
                Caso(TipoManiobra.DERECHA, "cruce, derecha", it, "cruce, izquierda")
            }
        for (ancho in ANCHOS_BANNER_DP) {
            for (letra in LETRAS) {
                for (tamano in TamanoTextoConduccion.entries) {
                    montar(casos, oscuro = true, letra = letra, anchoDp = ancho, tamano = tamano)
                    val contexto = "ancho=$ancho letra=$letra tamano=$tamano"
                    val distancias = etiquetados(ETIQUETA_BANNER_DISTANCIA)
                    assertEquals("$contexto: distancias", casos.size, distancias.size)
                    distancias.forEachIndexed { i, nodo ->
                        val d = checkNotNull(disposicion(nodo))
                        assertEquals("$contexto (placa ${casos[i].via}): en una línea", 1, d.lineCount)
                        assertTrue(
                            "$contexto (placa ${casos[i].via}): la cifra sale de su caja",
                            d.getLineRight(0) <= d.size.width + 1f,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `la ficha de luego y el banner apaisado crecen menos que el cartel`() {
        val f = 1.4f
        assertTrue(factorFicha(f) in 1f..f)
        assertTrue(factorCompacto(f) in factorFicha(f)..f)
        assertEquals(1f, factorFicha(1f), 0f)
        assertEquals(1f, factorCompacto(1f), 0f)
    }
}
