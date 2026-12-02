package app.trombito.rallycopilot.data.comunidad.vivo

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.Polyline6
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class RutaDeLaSalidaTest {
    /** Una ruta sinuosa de [n] puntos (~10 m entre ellos) que sube hacia el norte, como una carretera de montaña. */
    private fun sinuosa(n: Int) =
        List(n) { i ->
            PuntoGeo(39.5 + i * 0.00009, 2.6 + 0.01 * sin(i / 40.0) + 0.002 * cos(i / 7.0))
        }

    @Test
    fun `una ruta larga se simplifica hasta caber en el limite y conserva los extremos`() {
        val puntos = sinuosa(20_000)
        val original = Polyline6.codificar(puntos)
        assertTrue("la ruta de partida no cabe", original.length > RutaConvocatoria.MAX_CARACTERES)

        val comprimida = checkNotNull(RutaConvocatoria.comprimir(original))

        assertTrue(comprimida.length <= RutaConvocatoria.MAX_CARACTERES)
        val decodificada = Polyline6.decodificar(comprimida)
        assertTrue(decodificada.size in 2 until puntos.size)
        assertEquals(puntos.first().lat, decodificada.first().lat, 1e-5)
        assertEquals(puntos.last().lat, decodificada.last().lat, 1e-5)
        assertEquals(puntos.last().lon, decodificada.last().lon, 1e-5)
    }

    @Test
    fun `una ruta corta se queda casi igual y una ilegible da null`() {
        val corta = Polyline6.codificar(listOf(PuntoGeo(39.6, 2.65), PuntoGeo(39.61, 2.65), PuntoGeo(39.61, 2.66)))
        assertEquals(3, Polyline6.decodificar(checkNotNull(RutaConvocatoria.comprimir(corta))).size)
        assertNull(RutaConvocatoria.comprimir(""))
        assertNull(RutaConvocatoria.comprimir(Polyline6.codificar(listOf(PuntoGeo(39.6, 2.65)))))
    }

    private val norte =
        Polyline6.codificar(listOf(PuntoGeo(39.60, 2.65), PuntoGeo(39.615, 2.65), PuntoGeo(39.63, 2.65)))

    @Test
    fun `el progreso sobre la ruta crece con el avance y vale 0 en la salida`() {
        val progreso = checkNotNull(ProgresoEnRuta.desde(norte))

        assertEquals(0, progreso.progreso(PuntoGeo(39.60, 2.65)))
        val mitad = checkNotNull(progreso.progreso(PuntoGeo(39.615, 2.65)))
        assertEquals(1_668.0, mitad.toDouble(), 5.0)
        val final = checkNotNull(progreso.progreso(PuntoGeo(39.63, 2.65)))
        assertEquals(3_336.0, final.toDouble(), 10.0)
        assertTrue(final > mitad)
    }

    @Test
    fun `a mas de 200 m de la ruta no hay progreso y el siguiente punto sobre ella lo recupera`() {
        val progreso = checkNotNull(ProgresoEnRuta.desde(norte))
        assertNotNull(progreso.progreso(PuntoGeo(39.61, 2.65)))

        assertNull(progreso.progreso(PuntoGeo(39.61, 2.66))) // ~860 m al este
        assertNotNull(progreso.progreso(PuntoGeo(39.612, 2.6501)))
    }

    @Test
    fun `en una ruta que pasa dos veces por el mismo sitio sigue la vuelta en curso`() {
        // Ida hacia el norte, un lazo y vuelta por el mismo tramo hacia el sur.
        val ida = listOf(PuntoGeo(39.60, 2.65), PuntoGeo(39.62, 2.65))
        val vuelta = listOf(PuntoGeo(39.62, 2.6501), PuntoGeo(39.60, 2.6501))
        val progreso = checkNotNull(ProgresoEnRuta.desde(Polyline6.codificar(ida + vuelta)))

        val enLaIda = checkNotNull(progreso.progreso(PuntoGeo(39.61, 2.65)))
        assertEquals(1_112.0, enLaIda.toDouble(), 10.0)
        progreso.progreso(PuntoGeo(39.619, 2.65))
        val enLaVuelta = checkNotNull(progreso.progreso(PuntoGeo(39.62, 2.6501)))
        assertTrue("avanza por la vuelta, no salta atrás", enLaVuelta > enLaIda)
    }

    @Test
    fun `sin ruta o con ruta vacia no hay seguidor`() {
        assertNull(ProgresoEnRuta.desde(null))
        assertNull(ProgresoEnRuta.desde(""))
    }
}
