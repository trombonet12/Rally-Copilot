package app.trombito.rallycopilot.motor.notas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GruposAvisosTest {
    private fun aviso(
        posicionM: Double,
        tipo: TipoAviso,
    ) = ElementoHoja.DeAviso(Aviso(posicionM, tipo))

    private fun semaforos(vararg posiciones: Double) = posiciones.map { aviso(it, TipoAviso.SEMAFORO) }

    private fun curva(posicionM: Double) =
        ElementoHoja.DeNota(Nota(posicionM, posicionM + 20.0, Direccion.IZQUIERDA, 3, emptySet(), null, false, false))

    @Test
    fun `tres semaforos a 60 m forman un solo grupo que abarca 120 m`() {
        val hoja = semaforos(500.0, 560.0, 620.0)
        val grupo = GruposAvisos.de(hoja).single()
        assertEquals(hoja, grupo.avisos)
        assertEquals(TipoAviso.SEMAFORO, grupo.tipo)
        assertEquals(500.0, grupo.posicionM, 0.0)
        assertEquals(120.0, grupo.abarcaM, 0.0)
        assertEquals(hoja.first(), grupo.primero)
    }

    @Test
    fun `pasos de peatones a 120 m forman un grupo y a 300 m no`() {
        val juntos = listOf(100.0, 220.0, 340.0).map { aviso(it, TipoAviso.PASO_PEATONES) }
        val grupo = GruposAvisos.de(juntos).single()
        assertEquals(TipoAviso.PASO_PEATONES, grupo.tipo)
        assertEquals(240.0, grupo.abarcaM, 0.0)
        assertEquals("grupo de tres pasos de peatones", grupo.frase)
        assertEquals("3 pasos de peatones", grupo.fraseCorta)
        val lejos = listOf(aviso(100.0, TipoAviso.PASO_PEATONES), aviso(400.0, TipoAviso.PASO_PEATONES))
        assertTrue(GruposAvisos.de(lejos).isEmpty())
    }

    @Test
    fun `todo tipo que se agrupa dice cuantos hay en palabras y en forma corta`() {
        val esperado =
            mapOf(
                TipoAviso.BACHE to ("resaltos"),
                TipoAviso.BADEN to "badenes",
                TipoAviso.BANDAS_SONORAS to "bandas sonoras",
                TipoAviso.SEMAFORO to "semáforos",
                TipoAviso.PASO_PEATONES to "pasos de peatones",
                TipoAviso.CRUCE to "cruces",
            )
        val conCuidado = setOf(TipoAviso.BACHE, TipoAviso.BADEN, TipoAviso.BANDAS_SONORAS)
        assertEquals(esperado.keys, TipoAviso.entries.filter { it.plural != null }.toSet())
        for ((tipo, plural) in esperado) {
            val dos = GruposAvisos.de(listOf(aviso(0.0, tipo), aviso(50.0, tipo))).single()
            val cuidado = if (tipo in conCuidado) "cuidado, " else ""
            assertEquals("${cuidado}grupo de dos $plural", dos.frase)
            assertEquals("2 $plural", dos.fraseCorta)
            val cuatro = GruposAvisos.de((0..3).map { aviso(it * 60.0, tipo) }).single()
            assertEquals("${cuidado}grupo de cuatro $plural", cuatro.frase)
            assertEquals("4 $plural", cuatro.fraseCorta)
            assertEquals(4, cuatro.cantidad)
        }
    }

    @Test
    fun `las rasantes y los cambios de rasante nunca se agrupan`() {
        for (tipo in listOf(TipoAviso.RASANTE, TipoAviso.CAMBIO_RASANTE)) {
            assertNull(tipo.plural)
            assertTrue(GruposAvisos.de(listOf(aviso(0.0, tipo), aviso(50.0, tipo), aviso(100.0, tipo))).isEmpty())
        }
    }

    @Test
    fun `dos resaltos a 300 m no se agrupan`() {
        val hoja = listOf(aviso(300.0, TipoAviso.BACHE), aviso(600.0, TipoAviso.BACHE))
        assertTrue(GruposAvisos.de(hoja).isEmpty())
        assertNull(GruposAvisos.deAviso(hoja, hoja[0]))
    }

    @Test
    fun `dos resaltos a 80 m si se agrupan`() {
        val hoja = listOf(aviso(300.0, TipoAviso.BACHE), aviso(380.0, TipoAviso.BACHE))
        assertEquals(1, GruposAvisos.de(hoja).size)
    }

    @Test
    fun `tipos mezclados muy juntos no se agrupan`() {
        val hoja =
            listOf(
                aviso(100.0, TipoAviso.SEMAFORO),
                aviso(150.0, TipoAviso.BACHE),
                aviso(200.0, TipoAviso.SEMAFORO),
            )
        assertTrue(GruposAvisos.de(hoja).isEmpty())
    }

    @Test
    fun `un aviso de otro tipo en medio corta el grupo y deja dos grupos aparte`() {
        val hoja =
            semaforos(100.0, 160.0) + aviso(200.0, TipoAviso.BACHE) + semaforos(240.0, 300.0)
        val grupos = GruposAvisos.de(hoja)
        val posiciones = grupos.map { g -> g.avisos.map { it.posicionM } }
        assertEquals(listOf(listOf(100.0, 160.0), listOf(240.0, 300.0)), posiciones)
    }

    @Test
    fun `una curva entre dos semaforos corta el grupo`() {
        val hoja = semaforos(100.0) + curva(140.0) + semaforos(180.0)
        assertTrue(GruposAvisos.de(hoja).isEmpty())
    }

    @Test
    fun `la separacion maxima es de 250 m inclusive`() {
        assertEquals(1, GruposAvisos.de(semaforos(0.0, 250.0)).size)
        assertTrue(GruposAvisos.de(semaforos(0.0, 250.5)).isEmpty())
    }

    @Test
    fun `stop ceda y paso a nivel nunca se agrupan`() {
        listOf(TipoAviso.STOP, TipoAviso.CEDA, TipoAviso.PASO_A_NIVEL, TipoAviso.PUENTE, TipoAviso.CUIDADO).forEach {
            val hoja = listOf(aviso(100.0, it), aviso(140.0, it))
            assertTrue("$it", GruposAvisos.de(hoja).isEmpty())
        }
    }

    @Test
    fun `una cadena de semaforos cada 100 m se parte cada 500 m`() {
        val hoja = semaforos(0.0, 100.0, 200.0, 300.0, 400.0, 500.0, 600.0, 700.0)
        val grupos = GruposAvisos.de(hoja)
        assertEquals(listOf(6, 2), grupos.map { it.avisos.size })
        assertEquals(500.0, grupos[0].abarcaM, 0.0)
        assertEquals(600.0, grupos[1].posicionM, 0.0)
    }

    @Test
    fun `cada aviso del grupo conoce su grupo y uno suelto no tiene`() {
        val hoja = semaforos(0.0, 60.0, 120.0, 500.0) + curva(700.0)
        val grupos = hoja.filterIsInstance<ElementoHoja.DeAviso>().map { GruposAvisos.deAviso(hoja, it) }
        assertEquals(listOf(true, true, true, false), grupos.map { it != null })
        assertEquals(3, grupos[1]!!.avisos.size)
        assertEquals(hoja[0], grupos[2]!!.primero)
    }

    @Test
    fun `deAviso en una cadena partida devuelve el grupo del aviso`() {
        val hoja = semaforos(0.0, 100.0, 200.0, 300.0, 400.0, 500.0, 600.0, 700.0)
        assertEquals(600.0, GruposAvisos.deAviso(hoja, hoja.last())!!.posicionM, 0.0)
    }

    @Test
    fun `un aviso que no esta en la hoja no tiene grupo`() {
        val hoja = semaforos(0.0, 60.0)
        assertNull(GruposAvisos.deAviso(hoja, aviso(30.0, TipoAviso.SEMAFORO)))
    }
}
