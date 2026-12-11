package app.trombito.rallycopilot.data.comunidad.radio

import app.trombito.rallycopilot.data.voz.ErrorSintesis
import app.trombito.rallycopilot.data.voz.FocoAudio
import app.trombito.rallycopilot.data.voz.ReproductorPcm
import app.trombito.rallycopilot.motor.voz.EfectoWalkie
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private class FocoFalso(
    var concede: Boolean = true,
) : FocoAudio {
    var pedidos = 0
    var soltados = 0

    override fun pedir(): Boolean {
        pedidos++
        return concede
    }

    override fun soltar() {
        soltados++
    }
}

private class ReproductorFalso(
    var falla: Boolean = false,
) : ReproductorPcm {
    val sonados = mutableListOf<Pair<ShortArray, Int>>()

    override suspend fun reproducir(
        muestras: ShortArray,
        frecuenciaHz: Int,
    ) {
        if (falla) throw ErrorSintesis("falso")
        sonados += muestras to frecuenciaHz
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SalidaRadioAndroidTest {
    private val voz = ShortArray(1_600) { (it % 100 * 100 - 5_000).toShort() }
    private val foco = FocoFalso()
    private val reproductor = ReproductorFalso()
    private var decodificado: PcmDecodificado? = PcmDecodificado(voz, FRECUENCIA)
    private var efecto = true

    private fun salida(dispatcher: CoroutineDispatcher) =
        SalidaRadioAndroid(
            decodificador = { decodificado },
            reproductor = reproductor,
            foco = foco,
            dispatcher = dispatcher,
            efectoWalkie = { efecto },
        )

    @Test
    fun `con el efecto apagado suena el PCM tal cual y pide y suelta el foco`() =
        runTest {
            efecto = false
            salida(UnconfinedTestDispatcher(testScheduler)).reproducir(nota())
            assertEquals(1, reproductor.sonados.size)
            assertArrayEquals(voz, reproductor.sonados.single().first)
            assertEquals(FRECUENCIA, reproductor.sonados.single().second)
            assertEquals(1, foco.pedidos)
            assertEquals(1, foco.soltados)
        }

    @Test
    fun `con el efecto encendido suena con bip de apertura, voz filtrada y cierre`() =
        runTest {
            salida(UnconfinedTestDispatcher(testScheduler)).reproducir(nota())
            val sonado = reproductor.sonados.single().first
            assertArrayEquals(EfectoWalkie.conMarcos(voz, FRECUENCIA), sonado)
            val extra = (EfectoWalkie.DURACION_INICIO_MS + EfectoWalkie.DURACION_FIN_MS) * FRECUENCIA / 1000
            assertEquals(voz.size + extra, sonado.size)
            assertEquals(1, foco.soltados)
        }

    @Test
    fun `lee el interruptor en cada nota y no lo congela`() =
        runTest {
            val sal = salida(UnconfinedTestDispatcher(testScheduler))
            efecto = true
            sal.reproducir(nota("a"))
            efecto = false
            sal.reproducir(nota("b"))
            efecto = true
            sal.reproducir(nota("c"))
            val tamanos = reproductor.sonados.map { it.first.size }
            assertTrue(tamanos[0] > voz.size)
            assertEquals(voz.size, tamanos[1])
            assertTrue(tamanos[2] > voz.size)
        }

    @Test
    fun `sin foco no suena y una nota ilegible ni pide el foco`() =
        runTest {
            val sal = salida(UnconfinedTestDispatcher(testScheduler))
            foco.concede = false
            sal.reproducir(nota())
            assertTrue(reproductor.sonados.isEmpty())
            assertEquals(0, foco.soltados)
            decodificado = null
            foco.concede = true
            val pedidosAntes = foco.pedidos
            sal.reproducir(nota())
            assertEquals(pedidosAntes, foco.pedidos)
            assertTrue(reproductor.sonados.isEmpty())
        }

    @Test
    fun `si el reproductor falla suelta el foco igualmente`() =
        runTest {
            reproductor.falla = true
            salida(UnconfinedTestDispatcher(testScheduler)).reproducir(nota())
            assertEquals(1, foco.pedidos)
            assertEquals(1, foco.soltados)
        }

    private fun nota(id: String = "n") = NotaRecibida(id, ANA, ByteArray(10), 1_000, 0L)

    private companion object {
        const val FRECUENCIA = 16_000
    }
}
