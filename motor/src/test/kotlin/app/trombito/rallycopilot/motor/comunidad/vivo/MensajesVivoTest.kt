package app.trombito.rallycopilot.motor.comunidad.vivo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MensajesVivoTest {
    private val autor64 = "ab".repeat(32)

    @Test
    fun `la posicion completa tiene un JSON exacto y compacto`() {
        val p = PosicionCompartida("ab", 1_700_000_000_000L, 39.57123, 2.65, 123, 85, 4500, CeldaParcial("c1", 2300))
        assertEquals(
            """{"k":"p","a":"ab","t":1700000000000,"y":39.57123,"x":2.65,"r":123,"v":85,"p":4500,"c":"c1","m":2300}""",
            p.json(),
        )
    }

    @Test
    fun `la posicion sin progreso ni celda omite esos campos`() {
        val p = PosicionCompartida("ab", 5L, 39.5, -2.0, 0, 0)
        assertEquals("""{"k":"p","a":"ab","t":5,"y":39.5,"x":-2,"r":0,"v":0}""", p.json())
    }

    @Test
    fun `ida y vuelta de una posicion con todos los campos`() {
        val celda = CeldaParcial("celda", 98_765)
        val p = PosicionCompartida(autor64, 1_700_000_123_456L, 39.57123, 2.65012, 359, 132, 12_345, celda)
        assertEquals(p, MensajeVivo.desdeJson(p.json()))
    }

    @Test
    fun `ida y vuelta de una posicion minima y con coordenadas negativas`() {
        val p = PosicionCompartida("ab", 5L, -0.00001, -179.99999, 0, 0)
        assertEquals(p, MensajeVivo.desdeJson(p.json()))
    }

    @Test
    fun `lat y lon se envian con 5 decimales`() {
        val p = PosicionCompartida("ab", 5L, 39.5712349, 2.6501251, 10, 20)
        val leido = MensajeVivo.desdeJson(p.json()) as PosicionCompartida
        assertEquals(39.57123, leido.lat, 0.0)
        assertEquals(2.65013, leido.lon, 0.0)
    }

    @Test
    fun `un cero negativo tras redondear se escribe como cero`() {
        val p = PosicionCompartida("ab", 5L, -0.000001, 0.0, 10, 20)
        assertTrue(p.json().contains(""""y":0,"""))
    }

    @Test
    fun `la posicion con autor de 64 hex y todos los campos cabe en 200 bytes`() {
        val p =
            PosicionCompartida(
                autor64,
                1_700_000_123_456L,
                -39.57123,
                -179.99999,
                359,
                299,
                999_999,
                CeldaParcial("x".repeat(20), 9_999_999),
            )
        val bytes = p.json().toByteArray(Charsets.UTF_8).size
        assertTrue("ocupa $bytes bytes", bytes <= PosicionCompartida.MAX_BYTES)
    }

    @Test
    fun `una posicion fuera de rango no se puede construir`() {
        assertThrows(IllegalArgumentException::class.java) { PosicionCompartida("a", 1, 91.0, 0.0, 0, 0) }
        assertThrows(IllegalArgumentException::class.java) { PosicionCompartida("a", 1, 0.0, 181.0, 0, 0) }
        assertThrows(IllegalArgumentException::class.java) { PosicionCompartida("a", 1, 0.0, 0.0, 360, 0) }
        assertThrows(IllegalArgumentException::class.java) { PosicionCompartida("a", 1, 0.0, 0.0, 0, -1) }
        assertThrows(IllegalArgumentException::class.java) { PosicionCompartida("a", 1, 0.0, 0.0, 0, 0, -1) }
        assertThrows(IllegalArgumentException::class.java) { PosicionCompartida(" ", 1, 0.0, 0.0, 0, 0) }
    }

    @Test
    fun `ida y vuelta de la convocatoria con y sin ruta`() {
        val sinRuta = Convocatoria(SESION, "grupo-1", autor64)
        assertNull(sinRuta.rutaPolyline)
        assertEquals(sinRuta, MensajeVivo.desdeJson(sinRuta.json()))
        val conRuta = Convocatoria(SESION, "grupo-1", autor64, RUTA_NORTE)
        assertEquals(conRuta, MensajeVivo.desdeJson(conRuta.json()))
    }

    @Test
    fun `la ruta con barra invertida y comillas sobrevive al JSON`() {
        val ruta = "_p~iF~ps|U_ulLnnqC_mqNvxq`@\\\"x"
        val c = Convocatoria(SESION, "g", "l", ruta)
        assertEquals(c, MensajeVivo.desdeJson(c.json()))
    }

    @Test
    fun `ida y vuelta de union orden y fin`() {
        val union = Union(SESION, "ana")
        val orden = Orden(SESION, listOf("ana", "beto", "carla"))
        val fin = Fin(SESION, "ana")
        listOf(union, orden, fin).forEach { assertEquals(it, MensajeVivo.desdeJson(it.json())) }
        assertEquals("""{"k":"o","s":"$SESION","a":["ana","beto","carla"]}""", orden.json())
    }

    @Test
    fun `ida y vuelta de ceder el liderazgo con JSON exacto`() {
        val cesion = CederLiderazgo(SESION, "ana", autor64)
        assertEquals(cesion, MensajeVivo.desdeJson(cesion.json()))
        assertEquals("""{"k":"l","s":"$SESION","d":"ana","a":"$autor64"}""", cesion.json())
    }

    @Test
    fun `una cesion a uno mismo o con campos vacios no se puede construir`() {
        assertThrows(IllegalArgumentException::class.java) { CederLiderazgo(SESION, "ana", "ana") }
        assertThrows(IllegalArgumentException::class.java) { CederLiderazgo(SESION, " ", "ana") }
        assertThrows(IllegalArgumentException::class.java) { CederLiderazgo(SESION, "ana", "") }
        assertThrows(IllegalArgumentException::class.java) { CederLiderazgo("corto", "ana", "beto") }
    }

    @Test
    fun `una cesion mal formada se rechaza`() {
        listOf(
            """{"k":"l","s":"$SESION","a":"beto"}""",
            """{"k":"l","s":"$SESION","d":"ana"}""",
            """{"k":"l","s":"$SESION","d":"ana","a":"beto","x":1}""",
            """{"k":"l","s":"$SESION","d":"ana","a":"ana"}""",
            """{"k":"l","s":"$SESION","d":1,"a":"beto"}""",
        ).forEach { texto ->
            assertThrows("debía rechazar: $texto", MensajeVivoInvalido::class.java) { MensajeVivo.desdeJson(texto) }
        }
    }

    @Test
    fun `el id de sesion son 16 hex en minusculas`() {
        listOf("", "0123456789abcde", "0123456789abcdef0", "0123456789ABCDEF", "0123456789abcdeg").forEach {
            assertThrows(IllegalArgumentException::class.java) { Union(it, "a") }
        }
    }

    @Test
    fun `un orden vacio o con repetidos no vale`() {
        assertThrows(IllegalArgumentException::class.java) { Orden(SESION, emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { Orden(SESION, listOf("a", "a")) }
    }

    @Test
    fun `los textos mal formados se rechazan con MensajeVivoInvalido`() {
        val malos =
            listOf(
                "",
                "no es json",
                "[1,2]",
                "{}",
                """{"k":"z","s":"$SESION","a":"x"}""",
                """{"k":"u","s":"$SESION"}""",
                """{"k":"u","s":"$SESION","a":"x","extra":1}""",
                """{"k":"u","s":"corto","a":"x"}""",
                """{"k":"o","s":"$SESION","a":"x"}""",
                """{"k":"o","s":"$SESION","a":[1]}""",
                """{"k":"o","s":"$SESION","a":["a","a"]}""",
                """{"k":"c","s":"$SESION","g":"g"}""",
                """{"k":"p","a":"a","t":1,"y":39,"x":2,"r":0}""",
                """{"k":"p","a":"a","t":1,"y":39,"x":2,"r":360,"v":0}""",
                """{"k":"p","a":"a","t":1,"y":91,"x":2,"r":0,"v":0}""",
                """{"k":"p","a":"a","t":1,"y":"39","x":2,"r":0,"v":0}""",
                """{"k":"p","a":"a","t":1,"y":39,"x":2,"r":0.5,"v":0}""",
                """{"k":"p","a":"a","t":1,"y":39,"x":2,"r":0,"v":0,"c":"c1"}""",
                """{"k":"p","a":"a","t":1,"y":39,"x":2,"r":0,"v":0,"z":1}""",
                """{"k":"p","a":"a","t":1,"y":39,"x":2,"r":0,"v":99999999999}""",
                """{"k":"p","a":"a","t":1,"y":39,"x":2,"r":0,"v":0,"p":-5}""",
            )
        malos.forEach { texto ->
            assertThrows("debía rechazar: $texto", MensajeVivoInvalido::class.java) { MensajeVivo.desdeJson(texto) }
        }
    }
}
