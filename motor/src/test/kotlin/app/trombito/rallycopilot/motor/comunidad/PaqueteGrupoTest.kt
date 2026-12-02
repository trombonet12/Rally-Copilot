package app.trombito.rallycopilot.motor.comunidad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PaqueteGrupoTest {
    private val grupo = Vectores.GRUPO
    private val a = "AAAA"
    private val b = "BBBB"
    private val c = "CCCC"

    private fun invalido(json: String): PaqueteInvalido =
        assertThrows(PaqueteInvalido::class.java) { PaqueteGrupo.leer(json) }

    @Test
    fun `json canonico con mensajes unicos y ordenados`() {
        val p = PaqueteGrupo(grupo, listOf(c, a, b, a))
        assertEquals(listOf(a, b, c), p.mensajes)
        assertEquals("{\"v\":1,\"grupo\":\"$grupo\",\"mensajes\":[\"AAAA\",\"BBBB\",\"CCCC\"]}", p.json())
        assertEquals("{\"v\":1,\"grupo\":\"$grupo\",\"mensajes\":[]}", PaqueteGrupo(grupo, emptyList()).json())
    }

    @Test
    fun `leer es la inversa de json`() {
        val p = PaqueteGrupo(grupo, listOf(Vectores.MENSAJE_PASADA, a))
        assertEquals(p, PaqueteGrupo.leer(p.json()))
        assertEquals(p.hashCode(), PaqueteGrupo.leer(p.json()).hashCode())
    }

    @Test
    fun `fusionar es unir conjuntos - conmutativo, asociativo e idempotente`() {
        val x = PaqueteGrupo(grupo, listOf(a, b))
        val y = PaqueteGrupo(grupo, listOf(b, c))
        val z = PaqueteGrupo(grupo, listOf(c, "DDDD"))
        assertEquals(listOf(a, b, c), x.fusionar(y).mensajes)
        assertEquals(x.fusionar(y), y.fusionar(x))
        assertEquals(x.fusionar(y).json(), y.fusionar(x).json())
        assertEquals(x.fusionar(y).fusionar(z), x.fusionar(y.fusionar(z)))
        assertEquals(x, x.fusionar(x))
        assertEquals(x, x.fusionar(PaqueteGrupo(grupo, emptyList())))
    }

    @Test
    fun `un mensaje repetido se ignora y lo nuevo se detecta`() {
        val x = PaqueteGrupo(grupo, listOf(a, b))
        assertEquals(x, x.con(a))
        assertEquals(listOf(a, b, c), x.con(c).mensajes)
        assertEquals(listOf(c), x.nuevosDe(PaqueteGrupo(grupo, listOf(b, c))))
        assertTrue(x.nuevosDe(x).isEmpty())
    }

    @Test
    fun `no se fusionan grupos distintos`() {
        assertThrows(IllegalArgumentException::class.java) {
            PaqueteGrupo(grupo, listOf(a)).fusionar(PaqueteGrupo("fedcba9876543210", listOf(a)))
        }
    }

    @Test
    fun `el constructor valida el id y los mensajes`() {
        assertThrows(IllegalArgumentException::class.java) { PaqueteGrupo("corto", listOf(a)) }
        assertThrows(IllegalArgumentException::class.java) { PaqueteGrupo(grupo, listOf("no valido!")) }
        assertThrows(IllegalArgumentException::class.java) { PaqueteGrupo(grupo, listOf("")) }
    }

    @Test
    fun `leer rechaza lo que no es un paquete`() {
        listOf(
            "",
            "no es json",
            "[]",
            "{}",
            "{\"v\":2,\"grupo\":\"$grupo\",\"mensajes\":[]}",
            "{\"v\":1,\"grupo\":\"$grupo\"}",
            "{\"v\":1,\"grupo\":\"$grupo\",\"mensajes\":{}}",
            "{\"v\":1,\"grupo\":\"$grupo\",\"mensajes\":[1]}",
            "{\"v\":1,\"grupo\":\"$grupo\",\"mensajes\":[\"@@@\"]}",
            "{\"v\":1,\"grupo\":\"XYZ\",\"mensajes\":[]}",
            "{\"v\":1,\"grupo\":\"$grupo\",\"mensajes\":[],\"extra\":0}",
        ).forEach { invalido(it) }
    }

    @Test
    fun `un paquete con mensajes reales se sincroniza y se descifra`() {
        val local = PaqueteGrupo(grupo, listOf(Vectores.MENSAJE_PASADA))
        val presentacion = MiembroFirmado.desdeJson(Vectores.MIEMBRO_FIRMADO)
        val miembro = MensajeGrupo.DeMiembro(presentacion).cifrar(Vectores.CLAVE_GRUPO)
        val remoto = PaqueteGrupo.leer(PaqueteGrupo(grupo, listOf(miembro)).json())
        val fusionado = local.fusionar(remoto)
        assertEquals(2, fusionado.mensajes.size)
        val tipos = fusionado.mensajes.map { MensajeGrupo.descifrar(it, Vectores.CLAVE_GRUPO).tipo }.toSet()
        assertEquals(setOf(TipoMensaje.PASADA, TipoMensaje.MIEMBRO), tipos)
    }
}
