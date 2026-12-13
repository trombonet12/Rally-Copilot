package app.trombito.rallycopilot.motor.teselas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class CacheLruTest {
    @Test
    fun `guarda lo calculado y no lo repite`() {
        val cache = CacheLru<Int, String>(capacidadBytes = 100) { it.length.toLong() }
        val llamadas = AtomicInteger()
        repeat(3) { assertEquals("a", cache.obtenerO(1) { llamadas.incrementAndGet().let { "a" } }) }
        assertEquals(1, llamadas.get())
    }

    @Test
    fun `varios hilos pidiendo la misma clave la calculan una sola vez`() {
        val cache = CacheLru<Int, String>(capacidadBytes = 100) { it.length.toLong() }
        val llamadas = AtomicInteger()
        val hilos = 8
        val salida = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(hilos)
        try {
            val resultados =
                (1..hilos).map {
                    pool.submit<String> {
                        salida.await()
                        cache.obtenerO(7) {
                            llamadas.incrementAndGet()
                            Thread.sleep(150)
                            "tesela"
                        }
                    }
                }
            salida.countDown()
            resultados.forEach { assertEquals("tesela", it.get(5, TimeUnit.SECONDS)) }
        } finally {
            pool.shutdownNow()
        }
        assertEquals(1, llamadas.get())
        assertEquals(1, cache.tamano)
        assertEquals(6L, cache.bytes)
    }

    @Test
    fun `claves distintas se calculan a la vez sin esperarse`() {
        val cache = CacheLru<Int, String>(capacidadBytes = 100) { it.length.toLong() }
        val dentro = CountDownLatch(2)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val resultados =
                (1..2).map { clave ->
                    pool.submit<String> {
                        cache.obtenerO(clave) {
                            // Si una esperase a la otra, nunca llegarían las dos aquí.
                            dentro.countDown()
                            assertTrue(dentro.await(5, TimeUnit.SECONDS))
                            "v$clave"
                        }
                    }
                }
            assertEquals(listOf("v1", "v2"), resultados.map { it.get(10, TimeUnit.SECONDS) })
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun `si el calculo falla el siguiente lo intenta de nuevo`() {
        val cache = CacheLru<Int, String>(capacidadBytes = 100) { it.length.toLong() }
        val fallo =
            runCatching { cache.obtenerO(1) { error("sin red") } }.exceptionOrNull()
        assertEquals("sin red", fallo?.message)
        assertEquals(0, cache.tamano)
        assertEquals("ok", cache.obtenerO(1) { "ok" })
    }

    @Test
    fun `guarda tambien los nulos y se pueden olvidar`() {
        val cache = CacheLru<Int, String?>(capacidadBytes = 100) { (it?.length ?: 1).toLong() }
        val llamadas = AtomicInteger()
        repeat(2) { assertNull(cache.obtenerO(1) { llamadas.incrementAndGet().let { null } }) }
        assertEquals(1, llamadas.get())
        cache.eliminarSi { it == null }
        assertNull(cache.obtenerO(1) { llamadas.incrementAndGet().let { null } })
        assertEquals(2, llamadas.get())
    }

    @Test
    fun `expulsa lo mas antiguo al pasarse y conserva al menos la ultima entrada`() {
        val cache = CacheLru<Int, String>(capacidadBytes = 4) { it.length.toLong() }
        cache.obtenerO(1) { "aa" }
        cache.obtenerO(2) { "bb" }
        cache.obtenerO(3) { "cc" }
        assertEquals(2, cache.tamano)
        assertEquals(4L, cache.bytes)
        val grande = CacheLru<Int, String>(capacidadBytes = 1) { it.length.toLong() }
        grande.obtenerO(1) { "muy largo" }
        assertEquals(1, grande.tamano)
    }
}
