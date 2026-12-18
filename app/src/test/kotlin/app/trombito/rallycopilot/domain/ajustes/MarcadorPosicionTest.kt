package app.trombito.rallycopilot.domain.ajustes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarcadorPosicionTest {
    @Test
    fun `hay once iconos y el de por defecto es la flecha`() {
        assertEquals(11, IconoPosicion.entries.size)
        assertEquals(IconoPosicion.FLECHA, AjustesConduccion().icono)
    }

    @Test
    fun `los valores antiguos se mapean a los dibujos nuevos`() {
        assertEquals(IconoPosicion.FLECHA, IconoPosicion.desdeCodigo("FLECHA"))
        assertEquals(IconoPosicion.GALONES, IconoPosicion.desdeCodigo("FLECHA_WRC"))
        assertEquals(IconoPosicion.COCHE_RALLY, IconoPosicion.desdeCodigo("COCHE_RALLY"))
        assertEquals(IconoPosicion.CASCO, IconoPosicion.desdeCodigo("CASCO"))
        assertNull(IconoPosicion.desdeCodigo("FARO"))
        assertNull(IconoPosicion.desdeCodigo("DORSAL"))
        IconoPosicion.entries.forEach { assertEquals(it, IconoPosicion.desdeCodigo(it.name)) }
    }

    @Test
    fun `la paleta tiene ocho colores distintos y los de fabrica salen de ella`() {
        assertEquals(8, ColorMarcador.entries.size)
        assertEquals(
            8,
            ColorMarcador.entries
                .map { it.argb }
                .toSet()
                .size,
        )
        assertTrue(ColorMarcador.entries.all { (it.argb ushr 24) == 0xFF })
        // La flecha en latón es la de siempre: #E5AB46.
        assertEquals(0xFFE5AB46.toInt(), IconoPosicion.FLECHA.principalDeFabrica.argb)
        assertEquals(ColorMarcador.ROJO, IconoPosicion.CASCO.principalDeFabrica)
        assertEquals(ColorMarcador.ROJO, IconoPosicion.COCHE_RALLY.principalDeFabrica)
    }

    @Test
    fun `solo coche de rally monoplaza clasico y kart admiten dorsal`() {
        val conDorsal = IconoPosicion.entries.filter { it.admiteDorsal }.toSet()
        assertEquals(
            setOf(IconoPosicion.COCHE_RALLY, IconoPosicion.MONOPLAZA, IconoPosicion.CLASICO, IconoPosicion.KART),
            conDorsal,
        )
    }

    @Test
    fun `el dorsal solo se pinta donde se admite`() {
        val opciones = OpcionesMarcador(dorsal = "7")
        assertEquals("7", opciones.dorsalDe(IconoPosicion.KART))
        assertEquals("", opciones.dorsalDe(IconoPosicion.FLECHA))
        assertEquals("", opciones.dorsalDe(IconoPosicion.HELICOPTERO))
    }

    @Test
    fun `sin colores elegidos valen los de fabrica del icono y al elegirlos mandan los elegidos`() {
        val fabrica = OpcionesMarcador()
        assertEquals(ColorMarcador.AZUL, fabrica.principalDe(IconoPosicion.GOTA))
        assertEquals(ColorMarcador.BLANCO, fabrica.acentoDe(IconoPosicion.GOTA))
        val elegidos = OpcionesMarcador(principal = ColorMarcador.VERDE, acento = ColorMarcador.NARANJA)
        assertEquals(ColorMarcador.VERDE, elegidos.principalDe(IconoPosicion.GOTA))
        assertEquals(ColorMarcador.NARANJA, elegidos.acentoDe(IconoPosicion.GOTA))
        assertEquals(fabrica, elegidos.conColoresDeFabrica())
    }

    @Test
    fun `la flecha solo lleva el color principal`() {
        assertFalse(IconoPosicion.FLECHA.usaAcento)
        assertTrue(IconoPosicion.entries.filter { it != IconoPosicion.FLECHA }.all { it.usaAcento })
    }

    @Test
    fun `el dorsal se limpia a letras y numeros en mayusculas de hasta dos caracteres`() {
        assertEquals("12", OpcionesMarcador.limpiarDorsal("123"))
        assertEquals("AB", OpcionesMarcador.limpiarDorsal("ab"))
        assertEquals("J", OpcionesMarcador.limpiarDorsal(" j "))
        assertEquals("7", OpcionesMarcador.limpiarDorsal("<7>"))
        assertEquals("", OpcionesMarcador.limpiarDorsal("  "))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `un dorsal de tres caracteres no es valido`() {
        OpcionesMarcador(dorsal = "123")
    }

    @Test
    fun `los valores por defecto son contorno oscuro sin halo y 68 dp`() {
        val defecto = OpcionesMarcador()
        assertEquals(ContornoMarcador.OSCURO, defecto.contorno)
        assertFalse(defecto.halo)
        assertEquals(TamanoMarcador.NORMAL, defecto.tamano)
        assertEquals(listOf(56, 68, 80, 96), TamanoMarcador.entries.map { it.dp })
        assertEquals("", defecto.dorsal)
    }

    @Test
    fun `los tamanos van de menor a mayor y el minimo es el antiguo grande (56 dp)`() {
        val dps = TamanoMarcador.entries.map { it.dp }
        assertEquals(dps.sorted(), dps)
        assertEquals(dps.distinct(), dps)
        assertTrue("el mínimo baja del antiguo «grande»", dps.first() >= ANTIGUO_GRANDE_DP)
        assertTrue("el defecto baja del antiguo «grande»", OpcionesMarcador().tamano.dp >= ANTIGUO_GRANDE_DP)
        assertTrue("hay un escalón mayor que el antiguo «grande»", dps.last() > ANTIGUO_GRANDE_DP)
    }

    @Test
    fun `los tamanos antiguos en dp se leen como el escalon del mismo nombre`() {
        assertEquals(TamanoMarcador.PEQUENO, TamanoMarcador.desdeDpAntiguo(40))
        assertEquals(TamanoMarcador.NORMAL, TamanoMarcador.desdeDpAntiguo(48))
        assertEquals(TamanoMarcador.GRANDE, TamanoMarcador.desdeDpAntiguo(56))
        assertNull(TamanoMarcador.desdeDpAntiguo(68))
    }

    @Test
    fun `los codigos guardados que no existen no se interpretan`() {
        assertNull(ColorMarcador.desdeCodigo("FUCSIA"))
        assertNull(ColorMarcador.desdeCodigo(null))
        assertEquals(ColorMarcador.CARBON, ColorMarcador.desdeCodigo("CARBON"))
        assertNull(ContornoMarcador.desdeCodigo("DOBLE"))
        assertEquals(ContornoMarcador.NINGUNO, ContornoMarcador.desdeCodigo("NINGUNO"))
        assertNull(TamanoMarcador.desdeDp(44))
        assertEquals(TamanoMarcador.PEQUENO, TamanoMarcador.desdeDp(56))
        assertEquals(TamanoMarcador.GRANDE, TamanoMarcador.desdeDp(80))
    }

    @Test
    fun `las preferencias en memoria publican lo que se guarda`() {
        val preferencias = PreferenciasMarcadorMemoria()
        assertEquals(OpcionesMarcador(), preferencias.opciones.value)
        val nuevas = OpcionesMarcador(principal = ColorMarcador.VIOLETA, halo = true, dorsal = "7")
        preferencias.guardar(nuevas)
        assertEquals(nuevas, preferencias.opciones.value)
    }

    private companion object {
        /** Alto del tamaño «grande» antes de la 2.6, que es ahora el mínimo. */
        const val ANTIGUO_GRANDE_DP = 56
    }
}
