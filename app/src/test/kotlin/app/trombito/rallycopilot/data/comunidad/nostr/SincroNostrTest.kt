package app.trombito.rallycopilot.data.comunidad.nostr

import app.trombito.rallycopilot.data.comunidad.nostr.SincroNostr.Companion.MARGEN_LECTURA_S
import app.trombito.rallycopilot.data.comunidad.nostr.SincroNostr.Companion.REPUBLICAR_S
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dos móviles, varios relays falsos en memoria y la sincronización completa de punta a punta. */
class SincroNostrTest {
    private val reloj = MovilNostr.Reloj()
    private val relayA = RelayFalso { reloj.segundos }
    private val relayB = RelayFalso { reloj.segundos }
    private val todos get() = mapOf("wss://a" to relayA, "wss://b" to relayB)

    private fun movil(
        vararg grupos: GrupoNostr,
        mensajes: Map<String, Set<String>> = emptyMap(),
        relays: Map<String, RelayFalso> = todos,
    ) = MovilNostr(grupos.toList(), mensajes, relays, reloj)

    @Test
    fun `dos moviles del mismo grupo se sincronizan por los relays`() {
        val a = movil(grupo(), mensajes = mapOf(GRUPO_1 to setOf(texto("1"), texto("2"))))
        val b = movil(grupo(), mensajes = mapOf(GRUPO_1 to setOf(texto("3"))))

        assertEquals(ResultadoNostr(publicados = 2, recibidos = 0, fallos = 0), a.sincronizar())
        assertEquals(ResultadoNostr(publicados = 1, recibidos = 2, fallos = 0), b.sincronizar())
        assertEquals(ResultadoNostr(publicados = 0, recibidos = 1, fallos = 0), a.sincronizar())

        val todosLosTextos = setOf(texto("1"), texto("2"), texto("3"))
        assertEquals(todosLosTextos, a.fuente.mensajesDe(GRUPO_1))
        assertEquals(todosLosTextos, b.fuente.mensajesDe(GRUPO_1))
        assertEquals(3, relayA.guardados().size)
        assertEquals(3, relayB.guardados().size)
    }

    @Test
    fun `lo ya entregado a un relay no se repite`() {
        val a = movil(grupo(), mensajes = mapOf(GRUPO_1 to setOf(texto("1"), texto("2"))))
        a.sincronizar()
        val enviadosA = relayA.eventosRecibidos
        val enviadosB = relayB.eventosRecibidos

        val segunda = a.sincronizar()

        assertEquals(0, segunda.publicados)
        assertEquals(enviadosA, relayA.eventosRecibidos)
        assertEquals(enviadosB, relayB.eventosRecibidos)
    }

    @Test
    fun `a los 15 dias se vuelve a entregar para que no caduque en el relay`() {
        val a = movil(grupo(), mensajes = mapOf(GRUPO_1 to setOf(texto("1"))))
        a.sincronizar()
        val inicial = relayA.eventosRecibidos

        reloj.segundos += REPUBLICAR_S - 1
        a.sincronizar()
        assertEquals("antes de los 15 dias no se repite", inicial, relayA.eventosRecibidos)

        reloj.segundos += 1
        val resultado = a.sincronizar()
        assertEquals(1, resultado.publicados)
        assertEquals(inicial + 1, relayA.eventosRecibidos)
        assertEquals("reemplaza, no duplica", 1, relayA.guardados().size)
        assertEquals(reloj.segundos, relayA.guardados().single().createdAt)
    }

    @Test
    fun `un grupo distinto no ve nada de otro y sus eventos llevan otra identidad`() {
        val a = movil(grupo(), mensajes = mapOf(GRUPO_1 to setOf(texto("1"))))
        val b = movil(grupo(), mensajes = mapOf(GRUPO_1 to setOf(texto("2"))))
        val intruso = grupo(id = "00112233445566bb", semilla = 7)
        val c = movil(intruso, mensajes = mapOf(intruso.id to setOf(texto("9"))))
        a.sincronizar()
        b.sincronizar()

        val resultado = c.sincronizar()

        assertEquals(ResultadoNostr(publicados = 1, recibidos = 0, fallos = 0), resultado)
        assertEquals(setOf(texto("9")), c.fuente.mensajesDe(intruso.id))
        val identidades = relayA.guardados().map { it.pubkey }.toSet()
        assertEquals(setOf(grupo().nostr.clavePublica, intruso.nostr.clavePublica), identidades)
        a.sincronizar()
        assertEquals(setOf(texto("1"), texto("2")), a.fuente.mensajesDe(GRUPO_1))
    }

    @Test
    fun `un relay que rechaza o esta caido no bloquea a los demas`() {
        val rechaza = RelayFalso { reloj.segundos }.apply { rechazaTodo = true }
        val caido = RelayFalso { reloj.segundos }.apply { caido = true }
        val red = mapOf("wss://a" to relayA, "wss://rechaza" to rechaza, "wss://caido" to caido)
        val a = movil(grupo(), mensajes = mapOf(GRUPO_1 to setOf(texto("1"), texto("2"))), relays = red)
        val b = movil(grupo(), relays = red)

        val resultadoA = a.sincronizar()
        val resultadoB = b.sincronizar()

        assertEquals("2 mensajes entregados al relay bueno", 2, resultadoA.publicados)
        assertEquals("2 rechazos + 1 relay caido", 3, resultadoA.fallos)
        assertEquals(2, resultadoB.recibidos)
        assertEquals(setOf(texto("1"), texto("2")), b.fuente.mensajesDe(GRUPO_1))
        assertTrue(rechaza.guardados().isEmpty())

        // El relay que rechazó no queda marcado como entregado: se vuelve a intentar en la siguiente.
        val antes = rechaza.eventosRecibidos
        a.sincronizar()
        assertEquals(antes + 2, rechaza.eventosRecibidos)
    }

    @Test
    fun `todos los relays caidos no rompe nada y se cuenta como fallo`() {
        relayA.caido = true
        relayB.caido = true
        val a = movil(grupo(), mensajes = mapOf(GRUPO_1 to setOf(texto("1"))))

        val resultado = a.sincronizar()

        assertEquals(ResultadoNostr(publicados = 0, recibidos = 0, fallos = 2), resultado)
        assertEquals(setOf(texto("1")), a.fuente.mensajesDe(GRUPO_1))
        relayA.caido = false
        relayB.caido = false
        assertEquals(1, a.sincronizar().publicados)
    }

    @Test
    fun `la segunda lectura pide desde lo ultimo visto con margen`() {
        val a = movil(grupo(), mensajes = mapOf(GRUPO_1 to setOf(texto("1"))))
        val b = movil(grupo())
        a.sincronizar()
        b.sincronizar()
        assertNull(
            "la primera lectura pide todo",
            relayA.filtrosRecibidos
                .last()
                .single()
                .since,
        )

        reloj.segundos += 100
        b.sincronizar()

        assertEquals(
            AHORA_INICIAL - MARGEN_LECTURA_S,
            relayA.filtrosRecibidos
                .last()
                .single()
                .since,
        )
    }

    @Test
    fun `sin grupos no se conecta a nada ni se programa ni se registra`() {
        val sinGrupos = MovilNostr(emptyList(), emptyMap(), todos, reloj)

        assertEquals(ResultadoNostr(0, 0, 0), sinGrupos.sincronizar())

        assertEquals(0, relayA.conexiones + relayB.conexiones)
        assertEquals(0, sinGrupos.programaciones)
        assertTrue(sinGrupos.registro.lineas.isEmpty())
    }

    @Test
    fun `con grupos programa la sincronizacion periodica`() {
        val a = movil(grupo())
        a.sincronizar()
        assertEquals(1, a.programaciones)
    }

    @Test
    fun `registra el diagnostico sin datos personales`() {
        val a = movil(grupo(), mensajes = mapOf(GRUPO_1 to setOf(texto("1"), texto("2"))))
        a.sincronizar()

        assertEquals(listOf("Diagnostico nostr publicados=2 recibidos=0 fallos=0"), a.registro.lineas)
    }

    @Test
    fun `los eventos manipulados de un relay no se importan`() {
        val g = grupo()
        val bueno = g.nostr.evento(texto("bueno"), reloj.segundos)
        relayA.inyectar(bueno)
        relayA.inyectar(g.nostr.evento(texto("firmaMala"), reloj.segundos).copy(sig = "0".repeat(128)))
        relayA.inyectar(g.nostr.evento(texto("x"), reloj.segundos).copy(content = texto("otroContenido")))
        relayA.inyectar(g.nostr.evento(texto("caducado"), reloj.segundos - 31 * 24 * 3600))
        val b = movil(g, relays = mapOf("wss://a" to relayA))

        val resultado = b.sincronizar()

        assertEquals(1, resultado.recibidos)
        assertEquals(setOf(texto("bueno")), b.fuente.mensajesDe(GRUPO_1))
    }

    @Test
    fun `un fallo inesperado de la fuente no lo lanza hacia fuera`() {
        val a = movil(grupo(), mensajes = mapOf(GRUPO_1 to setOf(texto("1"))))
        a.fuente.falloAlExportar = IllegalStateException("base cerrada")

        val resultado = a.sincronizar()

        assertEquals(ResultadoNostr(0, 0, 1), resultado)
    }
}
