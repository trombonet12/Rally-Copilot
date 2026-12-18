package app.trombito.rallycopilot.data.ajustes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.trombito.rallycopilot.domain.ajustes.ColorMarcador
import app.trombito.rallycopilot.domain.ajustes.ContornoMarcador
import app.trombito.rallycopilot.domain.ajustes.OpcionesMarcador
import app.trombito.rallycopilot.domain.ajustes.TamanoMarcador
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PreferenciasMarcadorPreferenciasTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun limpiar() {
        contexto
            .getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `sin nada guardado valen los valores por defecto`() {
        assertEquals(OpcionesMarcador(), PreferenciasMarcadorPreferencias(contexto).opciones.value)
    }

    @Test
    fun `lo guardado se publica al instante y sobrevive a crear otra instancia`() {
        val preferencias = PreferenciasMarcadorPreferencias(contexto)
        val opciones =
            OpcionesMarcador(
                principal = ColorMarcador.AZUL,
                acento = ColorMarcador.NARANJA,
                contorno = ContornoMarcador.CLARO,
                halo = true,
                tamano = TamanoMarcador.GRANDE,
                dorsal = "J7",
            )
        preferencias.guardar(opciones)
        assertEquals(opciones, preferencias.opciones.value)
        assertEquals(opciones, PreferenciasMarcadorPreferencias(contexto).opciones.value)
    }

    @Test
    fun `los colores de fabrica se guardan como ausentes y vuelven como ausentes`() {
        val preferencias = PreferenciasMarcadorPreferencias(contexto)
        preferencias.guardar(OpcionesMarcador(principal = ColorMarcador.ROJO, acento = ColorMarcador.VERDE))
        preferencias.guardar(OpcionesMarcador(halo = true))
        val leidas = PreferenciasMarcadorPreferencias(contexto).opciones.value
        assertEquals(null, leidas.principal)
        assertEquals(null, leidas.acento)
        assertEquals(true, leidas.halo)
    }

    @Test
    fun `un valor danado o desconocido vale el de por defecto`() {
        contexto
            .getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
            .edit()
            .putString("principal", "FUCSIA")
            .putString("acento", "AZUL")
            .putString("contorno", "DOBLE")
            .putInt("tamano_dp", 44)
            .putString("dorsal", "<123>")
            .commit()
        val leidas = PreferenciasMarcadorPreferencias(contexto).opciones.value
        assertEquals(null, leidas.principal)
        assertEquals(ColorMarcador.AZUL, leidas.acento)
        assertEquals(ContornoMarcador.OSCURO, leidas.contorno)
        assertEquals(TamanoMarcador.NORMAL, leidas.tamano)
        assertEquals("12", leidas.dorsal)
    }

    private companion object {
        const val ARCHIVO = "marcador_posicion"
    }
}
