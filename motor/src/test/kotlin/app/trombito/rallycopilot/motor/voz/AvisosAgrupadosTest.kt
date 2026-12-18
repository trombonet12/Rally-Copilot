package app.trombito.rallycopilot.motor.voz

import app.trombito.rallycopilot.motor.notas.Aviso
import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.GruposAvisos
import app.trombito.rallycopilot.motor.notas.HojaNotas
import app.trombito.rallycopilot.motor.notas.Nota
import app.trombito.rallycopilot.motor.notas.NotaVisible
import app.trombito.rallycopilot.motor.notas.TipoAviso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los avisos del mismo tipo muy seguidos se cantan una sola vez como grupo (ver [GruposAvisos]). */
class AvisosAgrupadosTest {
    private fun aviso(
        posicionM: Double,
        tipo: TipoAviso,
    ) = ElementoHoja.DeAviso(Aviso(posicionM, tipo))

    private fun llamadas(
        vararg elementos: ElementoHoja,
        simplificada: Boolean = false,
    ): List<LlamadaNota> {
        val hoja = HojaNotas(elementos.toList())
        val visibles = hoja.elementos.map { NotaVisible(it, 50.0, activa = true) }
        return LlamadasNotas.de(hoja, visibles, EstadoLlamadas(0.0, simplificada))
    }

    @Test
    fun `tres semaforos a 60 m se cantan una sola vez como grupo en el punto del primero`() {
        val llamada =
            llamadas(
                aviso(500.0, TipoAviso.SEMAFORO),
                aviso(560.0, TipoAviso.SEMAFORO),
                aviso(620.0, TipoAviso.SEMAFORO),
            ).single()
        assertEquals("grupo de tres semáforos, en ciento veinte", llamada.frase.texto)
        assertEquals("nota-500.0", llamada.frase.id)
        assertEquals(500.0, requireNotNull(llamada.frase.puntoM), 0.0)
        assertEquals(listOf("nota-500.0", "nota-560.0", "nota-620.0"), llamada.frase.cubre)
        assertEquals(TipoFrase.NOTA, llamada.frase.tipo)
    }

    @Test
    fun `un paso de peatones suelto se canta con su frase y varios seguidos como grupo`() {
        assertEquals("paso de peatones", llamadas(aviso(300.0, TipoAviso.PASO_PEATONES)).single().frase.texto)
        val grupo = llamadas(aviso(300.0, TipoAviso.PASO_PEATONES), aviso(400.0, TipoAviso.PASO_PEATONES)).single()
        assertEquals("grupo de dos pasos de peatones, en cien", grupo.frase.texto)
    }

    @Test
    fun `cuatro resaltos a 100 m dicen la distancia que abarcan`() {
        val llamada = llamadas(*(1..4).map { aviso(it * 100.0, TipoAviso.BACHE) }.toTypedArray()).single()
        assertEquals("cuidado, grupo de cuatro resaltos, en trescientos", llamada.frase.texto)
        assertEquals(4, llamada.frase.cubre.size)
    }

    @Test
    fun `dos resaltos a 300 m se cantan por separado`() {
        val salen = llamadas(aviso(300.0, TipoAviso.BACHE), aviso(600.0, TipoAviso.BACHE))
        assertEquals(listOf("cuidado, resalto", "cuidado, resalto"), salen.map { it.frase.texto })
        assertEquals(listOf("nota-300.0", "nota-600.0"), salen.map { it.frase.id })
        assertTrue(salen.all { it.frase.cubre.isEmpty() })
    }

    @Test
    fun `tipos mezclados muy juntos se cantan por separado`() {
        val salen =
            llamadas(
                aviso(100.0, TipoAviso.SEMAFORO),
                aviso(150.0, TipoAviso.BACHE),
                aviso(200.0, TipoAviso.SEMAFORO),
            )
        assertEquals(listOf("semáforo", "cuidado, resalto", "semáforo"), salen.map { it.frase.texto })
    }

    @Test
    fun `los stops seguidos no se agrupan`() {
        val salen = llamadas(aviso(100.0, TipoAviso.STOP), aviso(150.0, TipoAviso.STOP))
        assertEquals(listOf("stop", "stop"), salen.map { it.frase.texto })
    }

    @Test
    fun `el grupo tambien se canta en el modo simplificado`() {
        val salen =
            llamadas(aviso(100.0, TipoAviso.SEMAFORO), aviso(160.0, TipoAviso.SEMAFORO), simplificada = true)
        assertEquals(listOf("grupo de dos semáforos, en sesenta"), salen.map { it.frase.texto })
    }

    @Test
    fun `una curva entre dos semaforos corta el grupo`() {
        val curva = ElementoHoja.DeNota(Nota(140.0, 160.0, Direccion.IZQUIERDA, 3, emptySet(), null, false, false))
        val salen = llamadas(aviso(100.0, TipoAviso.SEMAFORO), curva, aviso(180.0, TipoAviso.SEMAFORO))
        assertEquals(3, salen.size)
        assertEquals("semáforo", salen.first().frase.texto)
    }

    @Test
    fun `si el primer aviso del grupo no esta activo los demas no se cantan solos`() {
        val hoja =
            HojaNotas(listOf(aviso(100.0, TipoAviso.SEMAFORO), aviso(160.0, TipoAviso.SEMAFORO)))
        val visibles = hoja.elementos.mapIndexed { i, e -> NotaVisible(e, 50.0, activa = i == 1) }
        assertTrue(LlamadasNotas.de(hoja, visibles, EstadoLlamadas(0.0, false)).isEmpty())
    }

    @Test
    fun `fraseGrupo sin distancia si abarca menos de 10 m`() {
        val grupo =
            GruposAvisos.de(listOf(aviso(100.0, TipoAviso.CRUCE), aviso(105.0, TipoAviso.CRUCE))).single()
        assertEquals("grupo de dos cruces", CandidatasNotas.fraseGrupo(grupo))
    }
}
