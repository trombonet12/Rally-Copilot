package app.trombito.rallycopilot.motor.comunidad

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class Base64UrlTest {
    @Test
    fun `vectores de la RFC 4648 sin relleno`() {
        val casos =
            mapOf(
                "" to "",
                "f" to "Zg",
                "fo" to "Zm8",
                "foo" to "Zm9v",
                "foob" to "Zm9vYg",
                "fooba" to "Zm9vYmE",
                "foobar" to "Zm9vYmFy",
            )
        casos.forEach { (claro, b64) ->
            assertEquals(b64, Base64Url.codificar(claro.toByteArray()))
            assertArrayEquals(claro.toByteArray(), Base64Url.decodificar(b64))
        }
    }

    @Test
    fun `usa el alfabeto url con guion y guion bajo`() {
        val bytes = byteArrayOf(0xFB.toByte(), 0xFF.toByte())
        assertEquals("-_8", Base64Url.codificar(bytes))
        assertArrayEquals(bytes, Base64Url.decodificar("-_8"))
    }

    @Test
    fun `ida y vuelta de todos los bytes`() {
        val todos = ByteArray(256) { it.toByte() }
        assertArrayEquals(todos, Base64Url.decodificar(Base64Url.codificar(todos)))
    }

    @Test
    fun `rechaza relleno, alfabeto estandar, espacios y largo imposible`() {
        listOf("Zg==", "a+b/", "Zm 9v", "Zm9v\n", "A", "Zm9vY").forEach {
            assertThrows("«$it» debería rechazarse", IllegalArgumentException::class.java) { Base64Url.decodificar(it) }
            assertNull(Base64Url.decodificarONulo(it))
        }
    }

    @Test
    fun `rechaza los bits sobrantes distintos de cero (un solo texto por cada secuencia)`() {
        // «Zh» decodificaría como «f» con bits sobrantes no nulos; el canónico es «Zg».
        assertThrows(IllegalArgumentException::class.java) { Base64Url.decodificar("Zh") }
    }
}
