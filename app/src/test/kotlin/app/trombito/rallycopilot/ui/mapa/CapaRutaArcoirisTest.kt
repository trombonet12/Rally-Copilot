package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapaRutaArcoirisTest {
    @Test
    fun `empieza apagado y cada pulsacion larga sobre la ruta alterna`() {
        val estado = EstadoArcoiris()
        assertFalse(estado.activo)
        assertTrue(estado.alternar(0L))
        assertTrue(estado.activo)
        assertFalse(estado.alternar(1_000L))
        assertFalse(estado.activo)
        assertTrue(estado.alternar(2_000L))
    }

    @Test
    fun `apagado la fase es cero y encendido avanza con el tiempo`() {
        val estado = EstadoArcoiris()
        assertEquals(0.0, estado.fase(5_000L), 0.0)
        estado.alternar(10_000L)
        assertEquals(0.0, estado.fase(10_000L), 1e-9)
        assertTrue(estado.fase(10_500L) > 0.0)
        assertEquals(0.3, estado.fase(10_500L), 1e-9)
    }

    @Test
    fun `la fase da la vuelta cada ciclo y nunca llega a uno`() {
        val estado = EstadoArcoiris()
        estado.alternar(0L)
        val unCicloMs = (1_000.0 / CICLOS_POR_SEGUNDO).toLong()
        assertEquals(estado.fase(500L), estado.fase(500L + unCicloMs), 0.01)
        assertTrue((0..500).map { estado.fase(it * 137L) }.all { it >= 0.0 && it < 1.0 })
    }

    @Test
    fun `al reactivarlo la fase vuelve a empezar de cero`() {
        val estado = EstadoArcoiris()
        estado.alternar(0L)
        estado.alternar(3_000L)
        estado.alternar(9_000L)
        assertEquals(0.0, estado.fase(9_000L), 1e-9)
    }

    @Test
    fun `un tictac de 20 fps`() {
        assertEquals(20L, 1_000L / INTERVALO_ARCOIRIS_MS)
    }

    @Test
    fun `las paradas cubren de 0 a 1 en orden estrictamente creciente`() {
        listOf(0.0, 100.0, 5_000.0, 80_000.0).forEach { longitud ->
            val paradas = paradasArcoiris(longitud, 0.0, 0.0)
            assertTrue(paradas.size >= 2)
            assertEquals(0f, paradas.first().first, 0f)
            assertEquals(1f, paradas.last().first, 0f)
            assertTrue("longitud $longitud", paradas.zipWithNext().all { (a, b) -> a.first < b.first })
        }
    }

    @Test
    fun `una ruta larga no pasa de doce ciclos ni de unas docenas de paradas`() {
        val paradas = paradasArcoiris(500_000.0, 0.0, 0.0)
        assertTrue("paradas: ${paradas.size}", paradas.size <= MAX_CICLOS_ARCOIRIS.toInt() * PARADAS_POR_CICLO + 1)
    }

    @Test
    fun `una ruta corta tiene un ciclo cada 250 metros`() {
        val paradas = paradasArcoiris(1_000.0, 0.0, 0.0)
        // 4 ciclos × 12 paradas + 1.
        assertEquals(49, paradas.size)
        // El ciclo se repite: el color a 250 m es el del inicio.
        assertEquals(paradas[0].second, paradas[12].second)
        assertEquals(paradas[0].second, paradas[48].second)
    }

    @Test
    fun `los colores son opacos y cambian a lo largo del ciclo`() {
        val colores = paradasArcoiris(1_000.0, 0.0, 0.0).map { it.second }
        assertTrue(colores.all { (it ushr 24) == 0xFF })
        assertTrue(colores.take(12).toSet().size == 12)
    }

    @Test
    fun `no es un degradado estatico los colores avanzan con la fase`() {
        val a = paradasArcoiris(1_000.0, 0.0, 0.0).map { it.second }
        val b = paradasArcoiris(1_000.0, 0.0, 0.25).map { it.second }
        assertNotEquals(a, b)
        // Con un cuarto de ciclo, el color de la parada 3 (a 90°) pasa a verse en la parada 6 de un ciclo de 12 (cuarto
        // de vuelta = 3 paradas más adelante).
        assertCasiIguales(a[3], b[6])
    }

    @Test
    fun `una fase de un ciclo entero deja el dibujo igual`() {
        val a = paradasArcoiris(1_000.0, 0.0, 0.0)
        val b = paradasArcoiris(1_000.0, 0.0, 1.0)
        assertEquals(a.map { it.first }, b.map { it.first })
        a.zip(b).forEach { (x, y) -> assertCasiIguales(x.second, y.second) }
    }

    @Test
    fun `el dibujo queda fijo sobre el suelo aunque la ruta se acorte`() {
        // Ruta de 2 km; tras 500 m (dos ciclos) la línea restante empieza con el mismo color: el dibujo no se mueve.
        val entera = paradasArcoiris(2_000.0, 0.0, 0.0).map { it.second }
        val restante = paradasArcoiris(1_500.0, 500.0, 0.0).map { it.second }
        assertCasiIguales(entera[0], restante[0])
        // 250 m recorridos: un ciclo; el color del inicio coincide con el de 250 m de la ruta entera.
        assertCasiIguales(entera[12], paradasArcoiris(1_750.0, 250.0, 0.0).first().second)
    }

    @Test
    fun `en una ruta larga el dibujo tampoco se mueve al acortarse la linea`() {
        // 50 km: el ciclo sale de la ruta entera (4 166 m), no de lo que queda; a 12 500 m van tres ciclos justos.
        val entera = paradasArcoiris(50_000.0, 0.0, 0.0).map { it.second }
        val restante = paradasArcoiris(37_500.0, 12_500.0, 0.0, 50_000.0).map { it.second }
        assertCasiIguales(entera[36], restante[0])
        assertCasiIguales(entera[0], restante[0])
    }

    @Test
    fun `los tonos principales son los del arcoiris`() {
        val rojo = colorArcoiris(0.0)
        val verde = colorArcoiris(120.0)
        val azul = colorArcoiris(240.0)
        assertTrue((rojo shr 16 and 0xFF) == 255 && (rojo and 0xFF) < 40)
        assertTrue((verde shr 8 and 0xFF) == 255 && (verde shr 16 and 0xFF) < 40)
        assertTrue((azul and 0xFF) == 255 && (azul shr 16 and 0xFF) < 40)
    }

    @Test
    fun `el tono da la vuelta sin saltar`() {
        assertEquals(colorArcoiris(0.0), colorArcoiris(360.0))
        assertEquals(colorArcoiris(30.0), colorArcoiris(-330.0))
    }

    @Test
    fun `la longitud de una linea es la suma de sus tramos`() {
        assertEquals(0.0, longitudDe(emptyList()), 0.0)
        assertEquals(0.0, longitudDe(listOf(PuntoGeo(39.7, 2.9))), 0.0)
        val a = PuntoGeo(39.70, 2.90)
        val b = PuntoGeo(39.71, 2.90)
        val c = PuntoGeo(39.72, 2.90)
        assertEquals(a.distanciaA(b) + b.distanciaA(c), longitudDe(listOf(a, b, c)), 1e-6)
    }

    /** Dos colores iguales salvo un nivel de redondeo por canal (el tono sale de una resta de decimales). */
    private fun assertCasiIguales(
        esperado: Int,
        real: Int,
    ) {
        listOf(16, 8, 0).forEach { desplazamiento ->
            val diferencia = (esperado shr desplazamiento and 0xFF) - (real shr desplazamiento and 0xFF)
            assertTrue("canal $desplazamiento: $esperado vs $real", kotlin.math.abs(diferencia) <= 1)
        }
    }
}
