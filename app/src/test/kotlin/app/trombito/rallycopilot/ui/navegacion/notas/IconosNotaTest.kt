package app.trombito.rallycopilot.ui.navegacion.notas

import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.Modificador
import app.trombito.rallycopilot.motor.notas.TipoAviso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconosNotaTest {
    @Test
    fun `cada grado y direccion tiene su icono y las horquillas el suyo`() {
        val iconos =
            Direccion.entries.flatMap { dir -> (1..6).map { iconoCurva(nota(it, dir), simplificada = false) } } +
                Direccion.entries.map { iconoCurva(nota(null, it), simplificada = false) }
        assertEquals(14, iconos.toSet().size)
    }

    @Test
    fun `las notas simplificadas dibujan un icono por categoria`() {
        val muyCerrada = iconoCurva(nota(1), simplificada = true)
        val cerrada = iconoCurva(nota(2), simplificada = true)
        val media = iconoCurva(nota(3), simplificada = true)
        val suave = iconoCurva(nota(5), simplificada = true)
        assertEquals(4, setOf(muyCerrada, cerrada, media, suave).size)
        assertEquals(iconoCurva(nota(4), simplificada = true), media)
        assertEquals(iconoCurva(nota(6), simplificada = true), suave)
        assertNotEquals(iconoCurva(nota(null), simplificada = true), cerrada)
    }

    @Test
    fun `la muy cerrada simplificada dibuja el icono del grado 1 y la cerrada el del 2`() {
        assertEquals(iconoCurva(nota(1), simplificada = false), iconoCurva(nota(1), simplificada = true))
        assertEquals(iconoCurva(nota(2), simplificada = false), iconoCurva(nota(2), simplificada = true))
        assertEquals(
            iconoCurva(nota(1, Direccion.IZQUIERDA), simplificada = false),
            iconoCurva(nota(1, Direccion.IZQUIERDA), simplificada = true),
        )
    }

    @Test
    fun `la compresion tiene su propio icono distinto del de la rasante`() {
        assertEquals(R.drawable.ic_nota_compresion, iconoAviso(TipoAviso.COMPRESION))
        assertNotEquals(iconoAviso(TipoAviso.RASANTE), iconoAviso(TipoAviso.COMPRESION))
        assertEquals("compresión", TipoAviso.COMPRESION.frase)
    }

    @Test
    fun `todo tipo de aviso tiene icono y frase`() {
        TipoAviso.entries.forEach {
            assertTrue("icono de $it", iconoAviso(it) != 0)
            assertTrue("frase de $it", it.frase.isNotEmpty())
        }
        // Un dibujo por significado: ningún tipo de aviso comparte icono con otro.
        val distintos =
            TipoAviso.entries
                .map { iconoAviso(it) }
                .toSet()
                .size
        assertEquals(TipoAviso.entries.size, distintos)
    }

    @Test
    fun `el cambio de rasante, la rasante y el salto tienen cada uno su icono`() {
        assertEquals(R.drawable.ic_nota_cambio_rasante, iconoAviso(TipoAviso.CAMBIO_RASANTE))
        assertEquals(R.drawable.ic_nota_rasante, iconoAviso(TipoAviso.RASANTE))
        assertEquals(R.drawable.ic_nota_salto, iconoAviso(TipoAviso.SALTO))
        assertNotEquals(iconoAviso(TipoAviso.CAMBIO_RASANTE), iconoAviso(TipoAviso.RASANTE))
    }

    @Test
    fun `el paso de peatones tiene su icono propio`() {
        assertEquals(R.drawable.ic_nota_paso_peatones, iconoAviso(TipoAviso.PASO_PEATONES))
    }

    @Test
    fun `el triangulo de cuidado solo es el icono de cuidado`() {
        assertEquals(R.drawable.ic_nota_cuidado, iconoAviso(TipoAviso.CUIDADO))
        val otros = TipoAviso.entries.filter { it != TipoAviso.CUIDADO }.map { iconoAviso(it) }
        assertTrue(R.drawable.ic_nota_cuidado !in otros)
    }

    @Test
    fun `la escuadra tiene su icono y no se confunde con la curva de grado 3`() {
        val derecha = iconoCurva(nota(3, Direccion.DERECHA, setOf(Modificador.ESCUADRA)), simplificada = false)
        val izquierda = iconoCurva(nota(3, Direccion.IZQUIERDA, setOf(Modificador.ESCUADRA)), simplificada = false)
        assertEquals(R.drawable.ic_nota_escuadra_der, derecha)
        assertEquals(R.drawable.ic_nota_escuadra_izq, izquierda)
        assertNotEquals(iconoCurva(nota(3), simplificada = false), derecha)
        assertEquals(derecha, iconoCurva(nota(3, modificadores = setOf(Modificador.ESCUADRA)), simplificada = true))
    }

    @Test
    fun `el resalto se llama resalto y conserva el icono del bache`() {
        assertEquals("cuidado, resalto", TipoAviso.BACHE.frase)
        assertTrue(TipoAviso.BACHE.esCuidado)
        assertTrue(iconoAviso(TipoAviso.BACHE) != 0)
    }
}
