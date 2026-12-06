package app.trombito.rallycopilot.ui.maniobras

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.res.vectorResource
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import app.trombito.rallycopilot.ui.comun.BancoCompose
import app.trombito.rallycopilot.ui.comun.ETIQUETA_PLACA
import app.trombito.rallycopilot.ui.comun.LimpiezaCompose
import app.trombito.rallycopilot.ui.theme.RallyCopilotTheme
import app.trombito.rallycopilot.ui.theme.SobreMapa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val DENSIDAD = 2.75f
private const val ANCHO_DP = 392
private const val CONTRASTE_TEXTO = 4.5
private const val CONTRASTE_ICONO = 3.0

/**
 * El banner de maniobra sigue el tema: en oscuro es el de siempre (carbón, ámbar) y en claro lleva superficie clara,
 * texto oscuro y latón. Se prueba a 392 dp y 440 dpi (el móvil de Joan) en los dos temas, con todos los tipos de
 * maniobra, y se comprueban los contrastes del texto (4,5:1) y de los iconos (3:1).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h851dp-440dpi")
class BannerManiobraTemasTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private val temas = listOf(true, false)

    private fun contraste(
        a: Color,
        b: Color,
    ): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun colores(nodo: VectorNode): List<Color> =
        when (nodo) {
            is VectorPath -> {
                listOfNotNull(
                    (nodo.fill as? SolidColor)?.value,
                    (nodo.stroke as? SolidColor)?.value,
                )
            }

            is VectorGroup -> {
                nodo.flatMap { colores(it) }
            }
        }

    private fun rutas(nodo: VectorNode): Int =
        when (nodo) {
            is VectorPath -> 1
            is VectorGroup -> nodo.sumOf { rutas(it) }
        }

    @Test
    fun `todos los tipos de maniobra se componen en los dos temas a 392 dp y 440 dpi`() {
        val casos =
            TipoManiobra.entries.map { it to (if (esRotonda(it)) 2 else null) } +
                (TipoManiobra.ROTONDA_ENTRADA to 4)
        for (oscuro in temas) {
            for ((tipo, salida) in casos) {
                banco.poner {
                    RallyCopilotTheme(darkTheme = oscuro) {
                        BannerManiobra(
                            tipo = tipo,
                            distanciaM = 350.0,
                            frase = "Gira a la izquierda",
                            siguiente = TipoManiobra.DERECHA to "derecha",
                            salidaRotonda = salida,
                            via = "Ma-19",
                        )
                    }
                }
                val banner = banco.conEtiqueta(ETIQUETA_BANNER).boundsInRoot
                val ctx = "oscuro=$oscuro tipo=$tipo salida=$salida"
                assertTrue("cabe en 392 dp ($ctx): $banner", banner.right <= ANCHO_DP * DENSIDAD + 1f)
                assertTrue("a todo el ancho ($ctx)", banner.width >= (ANCHO_DP - 24) * DENSIDAD)
                assertTrue(banco.hay(ETIQUETA_PLACA))
                assertTrue(banco.hay(ETIQUETA_BANNER_SIGUIENTE))
                assertEquals(listOf("350 m"), banco.textos(banco.conEtiqueta(ETIQUETA_BANNER_DISTANCIA)))
                assertEquals(
                    listOf("Gira a la izquierda"),
                    banco.textos(banco.conEtiqueta(ETIQUETA_BANNER_FRASE)),
                )
                // Robolectric mide el texto con anchos de fuente de pega: se comprueba que cada pieza queda dentro
                // del banner (nada se sale por la derecha ni por abajo).
                listOf(ETIQUETA_BANNER_DISTANCIA, ETIQUETA_BANNER_FRASE, ETIQUETA_BANNER_SIGUIENTE, ETIQUETA_PLACA)
                    .forEach {
                        val caja = banco.conEtiqueta(it).boundsInRoot
                        assertTrue("$it dentro del banner ($ctx): $caja", caja.right <= banner.right + 1f)
                        assertTrue("$it dentro del banner ($ctx): $caja", caja.bottom <= banner.bottom + 1f)
                    }
            }
        }
    }

    @Test
    fun `el banner compacto del apaisado se compone en los dos temas`() {
        for (oscuro in temas) {
            banco.poner {
                RallyCopilotTheme(darkTheme = oscuro) {
                    BannerManiobra(
                        TipoManiobra.ROTONDA_ENTRADA,
                        120.0,
                        "rotonda",
                        null,
                        salidaRotonda = 3,
                        compacto = true,
                    )
                }
            }
            assertTrue(banco.hay(ETIQUETA_BANNER))
            assertFalse(banco.hay(ETIQUETA_BANNER_SIGUIENTE))
            assertTrue("3" in banco.textos(banco.raiz()))
        }
    }

    @Test
    fun `los textos del banner cumplen 4,5 a 1 y los iconos 3 a 1 en los dos temas`() {
        for (oscuro in temas) {
            var panel = Color.Unspecified
            var texto = Color.Unspecified
            var secundario = Color.Unspecified
            var acento = Color.Unspecified
            var paleta: PaletaIconoManiobra? = null
            banco.poner {
                RallyCopilotTheme(darkTheme = oscuro) {
                    panel = SobreMapa.panelOpaco
                    texto = SobreMapa.texto
                    secundario = SobreMapa.textoSecundario
                    acento = SobreMapa.acento
                    paleta = paletaIconoManiobra()
                }
            }
            val p = checkNotNull(paleta)
            for ((nombre, color) in listOf("texto" to texto, "secundario" to secundario, "acento" to acento)) {
                val c = contraste(color, panel)
                assertTrue("$nombre sobre el panel (oscuro=$oscuro): $c", c >= CONTRASTE_TEXTO)
            }
            val iconos = listOf("flecha" to p.principal, "carretera" to p.secundario, "anillo" to p.anillo)
            for ((nombre, color) in iconos) {
                val c = contraste(color, panel)
                assertTrue("$nombre sobre el panel (oscuro=$oscuro): $c", c >= CONTRASTE_ICONO)
            }
            // La flecha y el borde que la separa de la carretera tampoco se confunden entre sí.
            assertTrue("flecha y halo (oscuro=$oscuro)", contraste(p.principal, p.halo) >= CONTRASTE_ICONO)
        }
    }

    @Test
    fun `en oscuro los iconos son los originales y en claro no queda ningun color de carbon y ambar`() {
        val ids =
            TipoManiobra.entries.map { iconoManiobra(it, VarianteManiobra.CHEVRON_HUD, null) }.toSet() +
                (1..4).map { iconoManiobra(TipoManiobra.ROTONDA_ENTRADA, VarianteManiobra.CHEVRON_HUD, it) }
        val originales = PaletaIconoManiobra.ORIGINAL.let { setOf(it.halo, it.principal, it.secundario, it.anillo) }
        for (oscuro in temas) {
            val resultados = mutableListOf<Triple<ImageVector, ImageVector, PaletaIconoManiobra>>()
            banco.poner {
                RallyCopilotTheme(darkTheme = oscuro) {
                    val paleta = paletaIconoManiobra()
                    ids.forEach {
                        resultados += Triple(ImageVector.vectorResource(it), vectorManiobra(it, paleta), paleta)
                    }
                }
            }
            assertEquals(ids.size, resultados.size)
            for ((original, final, paleta) in resultados) {
                val usados = final.root.flatMap { colores(it) }.toSet()
                assertEquals("mismas rutas", original.root.sumOf { rutas(it) }, final.root.sumOf { rutas(it) })
                if (oscuro) {
                    assertTrue("en oscuro es el original", paleta.esOriginal && final == original)
                } else {
                    val permitidos = setOf(paleta.halo, paleta.principal, paleta.secundario, paleta.anillo)
                    assertTrue("solo colores del tema claro: $usados", usados.all { it in permitidos })
                    assertTrue("sin colores del carbón: $usados", usados.none { it in originales })
                }
            }
        }
    }

    @Test
    fun `el panel del banner es claro en el tema claro y oscuro en el oscuro`() {
        val luminancias = mutableMapOf<Boolean, Float>()
        for (oscuro in temas) {
            banco.poner {
                RallyCopilotTheme(darkTheme = oscuro) { luminancias[oscuro] = SobreMapa.panelOpaco.luminance() }
            }
        }
        assertTrue("oscuro: ${luminancias[true]}", checkNotNull(luminancias[true]) < 0.05f)
        assertTrue("claro: ${luminancias[false]}", checkNotNull(luminancias[false]) > 0.8f)
    }
}
