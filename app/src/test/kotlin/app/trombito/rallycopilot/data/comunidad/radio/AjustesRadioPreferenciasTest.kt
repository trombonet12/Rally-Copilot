package app.trombito.rallycopilot.data.comunidad.radio

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AjustesRadioPreferenciasTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun limpiar() {
        contexto
            .getSharedPreferences("radio_grupo", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `por defecto el efecto walkie esta activado`() =
        runTest {
            val ajustes = AjustesRadioPreferencias(contexto, backgroundScope, UnconfinedTestDispatcher(testScheduler))
            assertTrue(ajustes.efectoWalkie.value)
        }

    @Test
    fun `fijar actualiza el flujo y persiste para una instancia nueva`() =
        runTest {
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            val primero = AjustesRadioPreferencias(contexto, backgroundScope, dispatcher)
            primero.fijarEfectoWalkie(false)
            assertFalse(primero.efectoWalkie.value)
            val segundo = AjustesRadioPreferencias(contexto, backgroundScope, dispatcher)
            assertFalse(segundo.efectoWalkie.value)
            segundo.fijarEfectoWalkie(true)
            assertTrue(AjustesRadioPreferencias(contexto, backgroundScope, dispatcher).efectoWalkie.value)
        }

    @Test
    fun `un valor guardado no pisa lo que se fija antes de que acabe la carga`() =
        runTest {
            // Dispatcher que no ejecuta nada hasta que se avance: la carga queda pendiente.
            val dispatcher = StandardTestDispatcher(testScheduler)
            val preferencias = contexto.getSharedPreferences("radio_grupo", Context.MODE_PRIVATE)
            preferencias.edit().putBoolean("efecto_walkie", false).commit()
            val ajustes = AjustesRadioPreferencias(contexto, backgroundScope, dispatcher)
            ajustes.fijarEfectoWalkie(true)
            testScheduler.advanceUntilIdle()
            assertTrue(ajustes.efectoWalkie.value)
        }
}
