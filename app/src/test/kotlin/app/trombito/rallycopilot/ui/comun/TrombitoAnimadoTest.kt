package app.trombito.rallycopilot.ui.comun

import android.provider.Settings
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val CICLO_MS = 3_200L

/** [TrombitoAnimado]: se compone con cada pose, por capas y en movimiento, o quieto con las animaciones apagadas. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class TrombitoAnimadoTest {
    @get:Rule val limpieza = LimpiezaCompose()

    private val banco = BancoCompose()

    private fun escalaDeAnimacion(valor: Float) {
        val contexto = ApplicationProvider.getApplicationContext<android.content.Context>()
        Settings.Global.putFloat(contexto.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, valor)
    }

    private fun comprobarAnimada(pose: PoseMascota) {
        banco.poner { TrombitoAnimado(pose, animar = true) }
        assertTrue("$pose sin capas", banco.hay(ETIQUETA_TROMBITO_ANIMADO))
        assertFalse("$pose quieta", banco.hay(ETIQUETA_TROMBITO_ESTATICO))
        // Un ciclo entero de cada bucle: no debe romperse ni quedarse colgado.
        banco.esperar(CICLO_MS)
        assertTrue("$pose se perdió al animar", banco.hay(ETIQUETA_TROMBITO_ANIMADO))
    }

    private fun comprobarQuieta(pose: PoseMascota) {
        escalaDeAnimacion(0f)
        banco.poner { TrombitoAnimado(pose) }
        assertTrue("$pose debería ir quieta", banco.hay(ETIQUETA_TROMBITO_ESTATICO))
        assertFalse("$pose animada con animaciones apagadas", banco.hay(ETIQUETA_TROMBITO_ANIMADO))
    }

    @Test
    fun `saludando se compone por capas y sigue viva con el paso del tiempo`() = comprobarAnimada(PoseMascota.SALUDANDO)

    @Test
    fun `bandera se compone por capas y sigue viva con el paso del tiempo`() = comprobarAnimada(PoseMascota.BANDERA)

    @Test
    fun `dormido se compone por capas y sigue vivo con el paso del tiempo`() = comprobarAnimada(PoseMascota.DORMIDO)

    @Test
    fun `saludando con las animaciones del sistema desactivadas va quieto`() = comprobarQuieta(PoseMascota.SALUDANDO)

    @Test
    fun `bandera con las animaciones del sistema desactivadas va quieta`() = comprobarQuieta(PoseMascota.BANDERA)

    @Test
    fun `dormido con las animaciones del sistema desactivadas va quieto`() = comprobarQuieta(PoseMascota.DORMIDO)

    @Test
    fun `el lado pedido es el tamano del cuadrado`() {
        banco.poner { TrombitoAnimado(PoseMascota.SALUDANDO, lado = 80.dp, animar = true) }

        val caja = banco.conEtiqueta(ETIQUETA_TROMBITO_ANIMADO).size
        assertEquals(caja.width, caja.height)
        assertTrue("Cuadrado vacío", caja.width > 0)
    }

    @Test
    fun `con las animaciones normales anima por defecto`() {
        escalaDeAnimacion(1f)

        banco.poner { TrombitoAnimado(PoseMascota.DORMIDO) }

        assertTrue(banco.hay(ETIQUETA_TROMBITO_ANIMADO))
    }
}
