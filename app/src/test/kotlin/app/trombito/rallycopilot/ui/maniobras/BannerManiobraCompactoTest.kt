package app.trombito.rallycopilot.ui.maniobras

import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import app.trombito.rallycopilot.ui.navegacion.guiado.abreviarVias
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * El banner compacto del apaisado (640x360 dp, el móvil más pequeño en horizontal) va en una línea de altura fija, con
 * placa y con calle, sin partir palabras ni «…» en la frase, a letra 1,0 y 1,3 y en los dos temas.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w640dp-h360dp-440dpi")
class BannerManiobraCompactoTest : BannerTextoBase() {
    @Test
    fun `el banner compacto del apaisado va en una linea de altura fija, con calle, sin partir palabras`() {
        val conCalle =
            nombres.map {
                Caso(TipoManiobra.CERRADA_IZQUIERDA, "cruce, cerrada izquierda", "Ma-2141", "", abreviarVias(it))
            }
        val casos = listOf(corta) + glosario + conCalle
        for (letra in LETRAS) {
            for (oscuro in listOf(true, false)) {
                montar(casos, oscuro, letra, ANCHO_APAISADO_DP, compacto = true)
                val contexto = "compacto letra=$letra oscuro=$oscuro"
                alturasIguales(contexto, etiquetados(ETIQUETA_BANNER).map { it.size.height.toFloat() })
                etiquetados(ETIQUETA_BANNER_FRASE).forEachIndexed { i, nodo ->
                    val fallos = problemasDeAjuste(checkNotNull(disposicion(nodo)), maxLineas = 1)
                    assertTrue("$contexto: «${casos[i].frase}» (calle ${casos[i].calle}): $fallos", fallos.isEmpty())
                }
                // La calle se queda con lo que sobra: una línea, a lo sumo con «…».
                etiquetados(ETIQUETA_BANNER_CALLE).forEach {
                    assertEquals("$contexto: calle", 1, checkNotNull(disposicion(it)).lineCount)
                }
            }
        }
    }
}
