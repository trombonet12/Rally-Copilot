package app.trombito.rallycopilot.data.comunidad.radio

import app.trombito.rallycopilot.domain.comunidad.Miembro
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sonido falso: cada nota dura lo que dice y anota si empezó, acabó entera o la cortaron. */
internal class SalidaFalsa : SalidaRadio {
    val iniciadas = mutableListOf<String>()
    val notas = mutableListOf<NotaRecibida>()
    val completas = mutableListOf<String>()
    val cortadas = mutableListOf<String>()

    override suspend fun reproducir(nota: NotaRecibida) {
        iniciadas += nota.id
        notas += nota
        try {
            delay(nota.duracionMs.toLong())
            completas += nota.id
        } catch (e: CancellationException) {
            cortadas += nota.id
            throw e
        }
    }
}

internal val ANA = Miembro(autor = "aaaaaaaaaaaaaaaa", seudonimo = "Ana", color = 0xFF2E7D32.toInt())
internal val BEL = Miembro(autor = "bbbbbbbbbbbbbbbb", seudonimo = "Bel", color = 0xFFD81B60.toInt())

internal fun notaFalsa(
    id: String,
    duracionMs: Int = 2_000,
    quien: Miembro = ANA,
    recibidaEnMs: Long = 0L,
) = NotaRecibida(id, quien, ByteArray(10), duracionMs, recibidaEnMs)

@OptIn(ExperimentalCoroutinesApi::class)
class ReproductorRadioTest {
    private val copiloto = MutableStateFlow(false)
    private val grabando = MutableStateFlow(false)
    private val salida = SalidaFalsa()

    private fun TestScope.reproductor(
        ambito: CoroutineScope = backgroundScope,
        caducaMs: Long = ReproductorRadio.CADUCA_MS,
        bloqueados: () -> Set<String> = { emptySet() },
    ) = ReproductorRadio(
        copiloto,
        grabando,
        salida,
        ambito,
        ahoraMs = { currentTime },
        caducaMs = caducaMs,
        bloqueados = bloqueados,
    )

    private suspend fun TestScope.pasar(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    @Test
    fun `una nota suena sola cuando el copiloto calla, tras un margen de silencio`() =
        runTest {
            val r = reproductor()
            r.encolar(notaFalsa("a", duracionMs = 1_000))
            pasar(ReproductorRadio.MARGEN_MS - 1)
            assertTrue("aún dentro del margen", salida.iniciadas.isEmpty())
            pasar(2)
            assertEquals(listOf("a"), salida.iniciadas)
            assertEquals(
                "Ana",
                r.sonando.value
                    ?.miembro
                    ?.seudonimo,
            )
            assertEquals(0, r.pendientes.value)
            pasar(1_000)
            assertEquals(listOf("a"), salida.completas)
            assertNull(r.sonando.value)
        }

    @Test
    fun `las notas de un bloqueado no se encolan y las que esperaban se tiran sin sonar`() =
        runTest {
            val bloqueados = mutableSetOf<String>()
            copiloto.value = true
            val r = reproductor(bloqueados = { bloqueados })
            r.encolar(notaFalsa("a", quien = ANA))
            r.encolar(notaFalsa("b", quien = BEL))
            bloqueados += ANA.autor
            r.encolar(notaFalsa("c", quien = ANA))
            assertEquals("la nueva de Ana ni entra", 2, r.pendientes.value)
            copiloto.value = false
            pasar(ReproductorRadio.MARGEN_MS + 5_000)
            assertEquals("solo suena la de Bel", listOf("b"), salida.iniciadas)
        }

    @Test
    fun `mientras habla el copiloto no suena nada, ni siquiera tras mucho tiempo`() =
        runTest {
            copiloto.value = true
            val r = reproductor()
            r.encolar(notaFalsa("a"))
            pasar(30_000)
            assertTrue(salida.iniciadas.isEmpty())
            assertEquals(1, r.pendientes.value)
            copiloto.value = false
            pasar(ReproductorRadio.MARGEN_MS + 1)
            assertEquals(listOf("a"), salida.iniciadas)
        }

    @Test
    fun `entre dos frases del copiloto no se cuela una nota`() =
        runTest {
            copiloto.value = true
            val r = reproductor()
            r.encolar(notaFalsa("a"))
            runCurrent()
            copiloto.value = false
            pasar(ReproductorRadio.MARGEN_MS / 2)
            copiloto.value = true // la siguiente frase del copiloto empieza antes del margen
            pasar(ReproductorRadio.MARGEN_MS)
            assertTrue(salida.iniciadas.isEmpty())
            copiloto.value = false
            pasar(ReproductorRadio.MARGEN_MS + 1)
            assertEquals(listOf("a"), salida.iniciadas)
        }

    @Test
    fun `si el copiloto empieza a hablar con una nota sonando, la nota se corta y se repite entera despues`() =
        runTest {
            val r = reproductor()
            r.encolar(notaFalsa("a", duracionMs = 5_000))
            pasar(ReproductorRadio.MARGEN_MS + 1_000)
            assertEquals(listOf("a"), salida.iniciadas)
            copiloto.value = true
            runCurrent()
            assertEquals("la nota se corta al instante", listOf("a"), salida.cortadas)
            assertNull(r.sonando.value)
            assertEquals("vuelve a la cola", 1, r.pendientes.value)
            pasar(10_000)
            assertEquals("el copiloto habla: no se reintenta", 1, salida.iniciadas.size)
            copiloto.value = false
            pasar(ReproductorRadio.MARGEN_MS + 1)
            assertEquals(listOf("a", "a"), salida.iniciadas)
            pasar(5_000)
            assertEquals("suena entera la segunda vez", listOf("a"), salida.completas)
        }

    @Test
    fun `la nota cortada pasa por delante de las que esperan`() =
        runTest {
            val r = reproductor()
            r.encolar(notaFalsa("a", duracionMs = 5_000))
            r.encolar(notaFalsa("b", duracionMs = 1_000))
            pasar(ReproductorRadio.MARGEN_MS + 500)
            copiloto.value = true
            runCurrent()
            copiloto.value = false
            pasar(ReproductorRadio.MARGEN_MS + 6_000)
            assertEquals(listOf("a", "a"), salida.iniciadas.take(2))
            pasar(2_000)
            assertEquals(listOf("a", "b"), salida.completas)
        }

    @Test
    fun `si yo empiezo a grabar tambien se corta y espera`() =
        runTest {
            val r = reproductor()
            r.encolar(notaFalsa("a", duracionMs = 5_000))
            pasar(ReproductorRadio.MARGEN_MS + 500)
            grabando.value = true
            runCurrent()
            assertEquals(listOf("a"), salida.cortadas)
            grabando.value = false
            pasar(ReproductorRadio.MARGEN_MS + 5_001)
            assertEquals(listOf("a"), salida.completas)
        }

    @Test
    fun `una nota que el copiloto corta demasiadas veces se descarta`() =
        runTest {
            val r = reproductor()
            r.encolar(notaFalsa("a", duracionMs = 5_000))
            repeat(ReproductorRadio.MAX_INTERRUPCIONES + 1) {
                pasar(ReproductorRadio.MARGEN_MS + 500)
                copiloto.value = true
                runCurrent()
                copiloto.value = false
            }
            assertEquals(ReproductorRadio.MAX_INTERRUPCIONES + 1, salida.cortadas.size)
            pasar(60_000)
            assertEquals("no se reintenta más", ReproductorRadio.MAX_INTERRUPCIONES + 1, salida.iniciadas.size)
            assertEquals(0, r.pendientes.value)
        }

    @Test
    fun `las notas suenan por orden de llegada y una despues de otra`() =
        runTest {
            val r = reproductor()
            r.encolar(notaFalsa("a", duracionMs = 1_000, quien = ANA))
            r.encolar(notaFalsa("b", duracionMs = 1_000, quien = BEL))
            pasar(ReproductorRadio.MARGEN_MS + 1)
            assertEquals(
                "Ana",
                r.sonando.value
                    ?.miembro
                    ?.seudonimo,
            )
            assertEquals(1, r.pendientes.value)
            pasar(1_000)
            pasar(ReproductorRadio.MARGEN_MS + 1)
            assertEquals(
                "Bel",
                r.sonando.value
                    ?.miembro
                    ?.seudonimo,
            )
            pasar(1_000)
            assertEquals(listOf("a", "b"), salida.completas)
            assertEquals(0, r.pendientes.value)
        }

    @Test
    fun `una nota que esperó demasiado se tira sin sonar`() =
        runTest {
            copiloto.value = true
            val r = reproductor(caducaMs = 60_000)
            r.encolar(notaFalsa("vieja", recibidaEnMs = currentTime))
            pasar(30_000)
            r.encolar(notaFalsa("nueva", recibidaEnMs = currentTime))
            pasar(40_000)
            copiloto.value = false
            pasar(ReproductorRadio.MARGEN_MS + 3_000)
            assertEquals(listOf("nueva"), salida.iniciadas)
        }

    @Test
    fun `solo se guardan las ultimas notas y las mas antiguas se pierden`() =
        runTest {
            copiloto.value = true
            val r = reproductor()
            (1..8).forEach { r.encolar(notaFalsa("n$it", duracionMs = 100)) }
            assertEquals(ReproductorRadio.MAX_COLA, r.pendientes.value)
            copiloto.value = false
            pasar(10_000)
            assertEquals(listOf("n3", "n4", "n5", "n6", "n7", "n8"), salida.completas)
        }

    @Test
    fun `el mismo evento de varios relays suena una sola vez`() =
        runTest {
            val r = reproductor()
            r.encolar(notaFalsa("igual", duracionMs = 100))
            assertTrue(r.conocida("igual"))
            assertFalse(r.conocida("otra"))
            r.encolar(notaFalsa("igual", duracionMs = 100))
            pasar(10_000)
            assertEquals(listOf("igual"), salida.completas)
        }

    @Test
    fun `vaciar tira lo que espera pero no lo que ya suena`() =
        runTest {
            copiloto.value = true
            val r = reproductor()
            r.encolar(notaFalsa("a"))
            r.encolar(notaFalsa("b"))
            pasar(100)
            r.vaciar()
            assertEquals(0, r.pendientes.value)
            assertFalse(r.conocida("a"))
            copiloto.value = false
            pasar(10_000)
            assertTrue(salida.iniciadas.isEmpty())
        }
}
