package app.trombito.rallycopilot.motor.comunidad

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class InvitacionTest {
    private val clave = ByteArray(32) { it.toByte() }

    private fun conJson(json: String): String =
        Invitacion.PREFIJO + Base64Url.codificar(json.toByteArray(Charsets.UTF_8))

    private fun rechazo(entrada: String): String =
        assertThrows(InvitacionInvalida::class.java) { Invitacion.decodificar(entrada) }.message.orEmpty()

    private val jsonBueno =
        """{"v":1,"grupo":"0123456789abcdef","nombre":"Rutas","clave":"${Vectores.CLAVE_GRUPO_B64U}"}"""

    @Test
    fun `vector fijo de invitacion`() {
        val inv = Invitacion.decodificar(Vectores.INVITACION)
        assertEquals(Vectores.GRUPO, inv.grupo)
        assertEquals("Serra d'Alfàbia", inv.nombre)
        assertArrayEquals(clave, inv.clave)
        // La codificación del motor produce exactamente el vector (JSON con claves en orden fijo y UTF-8 literal).
        assertEquals(Vectores.INVITACION, inv.texto())
    }

    @Test
    fun `enlace y esquema llevan el texto en el fragmento`() {
        val inv = Invitacion.decodificar(Vectores.INVITACION)
        assertEquals("https://trombonet12.github.io/Rally-Copilot/unirse/#" + Vectores.INVITACION, inv.enlace())
        assertEquals("rallycopilot://unirse#" + Vectores.INVITACION, inv.esquema())
    }

    @Test
    fun `se decodifica desde el texto, el enlace y el esquema, con espacios alrededor`() {
        val esperado = Invitacion.decodificar(Vectores.INVITACION)
        assertEquals(esperado, Invitacion.decodificar("  ${esperado.texto()}\n"))
        assertEquals(esperado, Invitacion.decodificar(esperado.enlace()))
        assertEquals(esperado, Invitacion.decodificar(" ${esperado.esquema()} "))
    }

    @Test
    fun `ida y vuelta con caracteres que se escapan en JSON`() {
        val inv = Invitacion(Vectores.GRUPO, "Los \"mejores\" \\ ñ ☕", clave)
        assertEquals(inv, Invitacion.decodificar(inv.texto()))
    }

    @Test
    fun `texto ajeno da un mensaje claro`() {
        val ajenos = listOf("hola", "", "https://example.com/#abc", Invitacion.ENLACE + "hola")
        ajenos.forEach {
            assertTrue("«$it»", rechazo(it).contains("no es una invitación de Rally Copilot"))
        }
    }

    @Test
    fun `version desconocida pide actualizar`() {
        assertTrue(rechazo("rc2.abcd").contains("versión más nueva (rc2)"))
        assertTrue(rechazo("rc10.abcd").contains("rc10"))
        assertTrue(rechazo(conJson(jsonBueno.replace("\"v\":1", "\"v\":2"))).contains("versión desconocida"))
    }

    @Test
    fun `invitacion danada se rechaza`() {
        assertTrue(rechazo("rc1.").contains("dañada"))
        assertTrue(rechazo("rc1.@@@").contains("dañada"))
        assertTrue(rechazo("rc1.${Base64Url.codificar("no es json".toByteArray())}").contains("dañada"))
        assertTrue(rechazo(conJson("[]")).contains("dañada"))
    }

    @Test
    fun `campos invalidos se rechazan`() {
        val malos =
            listOf(
                jsonBueno.replace("0123456789abcdef", "0123456789ABCDEF"),
                jsonBueno.replace("0123456789abcdef", "0123"),
                jsonBueno.replace("\"nombre\":\"Rutas\"", "\"nombre\":\"  \""),
                jsonBueno.replace(Vectores.CLAVE_GRUPO_B64U, "AAEC"),
                jsonBueno.replace(Vectores.CLAVE_GRUPO_B64U, "no+valida="),
                jsonBueno.replace("\"v\":1,", ""),
                jsonBueno.replace("}", ",\"extra\":1}"),
                jsonBueno.replace("\"v\":1", "\"v\":\"1\""),
            )
        malos.forEach { assertTrue("«$it»", rechazo(conJson(it)).contains("dañada")) }
    }

    @Test
    fun `el nombre se sanea al leer`() {
        val inv = Invitacion.decodificar(conJson(jsonBueno.replace("Rutas", "  Ru\\u0000tas \\n de  Joan ")))
        assertEquals("Rutas de Joan", inv.nombre)
    }

    @Test
    fun `nueva con azar inyectado es determinista y nunca muestra la clave`() {
        val fijos = ArrayDeque(listOf(ByteArray(8) { (0xA0 + it).toByte() }, ByteArray(32) { 7 }))
        val inv = Invitacion.nueva("  Domingueros  ") { fijos.removeFirst() }
        assertEquals("a0a1a2a3a4a5a6a7", inv.grupo)
        assertEquals("Domingueros", inv.nombre)
        assertArrayEquals(ByteArray(32) { 7 }, inv.clave)
        assertFalse(inv.toString().contains(Base64Url.codificar(inv.clave)))
    }

    @Test
    fun `nueva con nombre vacio usa uno por defecto y con azar real da claves distintas`() {
        assertEquals("Grupo", Invitacion.nueva("   ").nombre)
        assertFalse(Invitacion.nueva("a").clave.contentEquals(Invitacion.nueva("a").clave))
    }

    @Test
    fun `la clave devuelta es una copia`() {
        val inv = Invitacion(Vectores.GRUPO, "G", clave)
        inv.clave[0] = 99
        assertEquals(0, inv.clave[0].toInt())
    }

    @Test
    fun `el constructor valida`() {
        assertThrows(IllegalArgumentException::class.java) { Invitacion("xyz", "G", clave) }
        assertThrows(IllegalArgumentException::class.java) { Invitacion(Vectores.GRUPO, "", clave) }
        assertThrows(IllegalArgumentException::class.java) { Invitacion(Vectores.GRUPO, "G", ByteArray(16)) }
        assertThrows(IllegalArgumentException::class.java) { Invitacion(Vectores.GRUPO, "x".repeat(41), clave) }
    }
}
