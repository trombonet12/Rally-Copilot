package app.trombito.rallycopilot.motor.voz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Qué canales dejan hablar a qué tipo de frase: cada combinación de canales × los cinco tipos. */
@RunWith(Parameterized::class)
class ModoCopilotoTest(
    private val modo: ModoCopiloto,
    private val tipo: TipoFrase,
    private val esperado: Boolean,
) {
    @Test
    fun `el modo permite o calla el tipo segun la tabla`() {
        assertEquals("${modo.codigo()} permite $tipo", esperado, modo.permite(tipo))
    }

    companion object {
        private val A = TipoFrase.ALERTA
        private val V = TipoFrase.AVISO_VELOCIDAD
        private val M = TipoFrase.MANIOBRA
        private val N = TipoFrase.NOTA
        private val C = TipoFrase.CRONO

        private fun fila(
            modo: ModoCopiloto,
            vararg permitidos: TipoFrase,
        ): List<Array<Any>> = TipoFrase.entries.map { arrayOf(modo, it, it in permitidos) }

        @JvmStatic
        @Parameterized.Parameters(name = "{0} / {1} = {2}")
        fun casos(): List<Array<Any>> =
            fila(ModoCopiloto.SILENCIO) +
                fila(ModoCopiloto.SOLO_ALERTAS, A, V) +
                fila(ModoCopiloto.SOLO_NOTAS, N) +
                fila(ModoCopiloto.SOLO_RUTA, M) +
                fila(ModoCopiloto.ALERTAS_Y_RUTA, A, V, M) +
                fila(ModoCopiloto.de(CanalVoz.ALERTAS, CanalVoz.NOTAS), A, V, N) +
                fila(ModoCopiloto.de(CanalVoz.NOTAS, CanalVoz.RUTA), N, M) +
                fila(ModoCopiloto.COMPLETO, A, V, M, N, C)
    }
}

class ModoCopilotoCanalesTest {
    @Test
    fun `por defecto el modo es completo`() {
        assertEquals(ModoCopiloto.COMPLETO, ModoCopiloto.POR_DEFECTO)
        assertTrue(ModoCopiloto.COMPLETO.completo)
        assertFalse(ModoCopiloto.COMPLETO.silencio)
    }

    @Test
    fun `silencio es ningun canal y completo los tres`() {
        assertTrue(ModoCopiloto.SILENCIO.silencio)
        assertEquals(emptySet<CanalVoz>(), ModoCopiloto.SILENCIO.canales)
        assertEquals(CanalVoz.entries.toSet(), ModoCopiloto.COMPLETO.canales)
    }

    @Test
    fun `con y alternar activan y apagan un canal sin tocar los otros`() {
        val modo = ModoCopiloto.SILENCIO.con(CanalVoz.NOTAS, true).alternar(CanalVoz.RUTA)
        assertEquals(ModoCopiloto.de(CanalVoz.NOTAS, CanalVoz.RUTA), modo)
        assertEquals(ModoCopiloto.SOLO_NOTAS, modo.con(CanalVoz.RUTA, false))
        assertEquals(ModoCopiloto.COMPLETO, modo.alternar(CanalVoz.ALERTAS))
        assertEquals(ModoCopiloto.SILENCIO, ModoCopiloto.SOLO_RUTA.alternar(CanalVoz.RUTA))
    }

    @Test
    fun `un aviso suelto de tipo nota habla por alertas y no por notas`() {
        val aviso = Frase("puente", "puente", TipoFrase.NOTA, 10.0, canalPropio = CanalVoz.ALERTAS)
        assertTrue(ModoCopiloto.SOLO_ALERTAS.permite(aviso))
        assertFalse(ModoCopiloto.SOLO_NOTAS.permite(aviso))
        assertFalse(ModoCopiloto.SOLO_NOTAS.permite(TipoFrase.ALERTA))
    }

    @Test
    fun `el cronometraje no tiene canal y solo suena con los tres`() {
        val crono = Frase("c", "mas dos", TipoFrase.CRONO, null)
        assertNull(crono.canal)
        assertTrue(ModoCopiloto.COMPLETO.permite(crono))
        assertFalse(ModoCopiloto.ALERTAS_Y_RUTA.permite(crono))
    }

    @Test
    fun `el codigo se guarda en orden y se lee de vuelta`() {
        assertEquals("ALERTAS,RUTA", ModoCopiloto.ALERTAS_Y_RUTA.codigo())
        assertEquals("", ModoCopiloto.SILENCIO.codigo())
        val modos = listOf(ModoCopiloto.SILENCIO, ModoCopiloto.SOLO_NOTAS, ModoCopiloto.ALERTAS_Y_RUTA)
        for (modo in modos + ModoCopiloto.COMPLETO) {
            assertEquals(modo, ModoCopiloto.desdeCodigo(modo.codigo()))
        }
        assertNull(ModoCopiloto.desdeCodigo("ALERTAS,CHARLATAN"))
        assertNull(ModoCopiloto.desdeCodigo(null))
    }

    @Test
    fun `los modos antiguos se convierten a canales`() {
        assertEquals(ModoCopiloto.SILENCIO, ModoCopiloto.desdeLegado("SILENCIO"))
        assertEquals(ModoCopiloto.ALERTAS_Y_RUTA, ModoCopiloto.desdeLegado("SOLO_ALERTAS"))
        assertEquals(ModoCopiloto.COMPLETO, ModoCopiloto.desdeLegado("NOTAS"))
        assertEquals(ModoCopiloto.COMPLETO, ModoCopiloto.desdeLegado("COMPLETO"))
        assertNull(ModoCopiloto.desdeLegado("CHARLATAN"))
    }

    @Test
    fun `la prioridad va de alerta a crono`() {
        assertEquals(
            listOf(TipoFrase.ALERTA, TipoFrase.MANIOBRA, TipoFrase.NOTA, TipoFrase.AVISO_VELOCIDAD, TipoFrase.CRONO),
            TipoFrase.entries.sortedBy { it.prioridad },
        )
    }
}
