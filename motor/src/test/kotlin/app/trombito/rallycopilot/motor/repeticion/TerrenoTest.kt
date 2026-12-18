package app.trombito.rallycopilot.motor.repeticion

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TerrenoTest {
    private val proyeccion = ProyeccionPlana(ORIGEN_PRUEBA)
    private val sierra = SierraGaussiana(0.0, 0.0, alturaM = 600.0, sigmaM = 500.0, baseM = 0.0)
    private val terreno = Terreno(proyeccion, sierra, 1.5)

    @Test
    fun `la altura interpolada sigue al relieve y lleva la exageracion`() {
        for ((x, y) in listOf(0.0 to 0.0, 130.0 to -75.0, 400.0 to 400.0, -900.0 to 50.0)) {
            val p = proyeccion.aPunto(x, y)
            val real = sierra.altura(p.lat, p.lon) * 1.5
            assertEquals(real, terreno.altura(x, y), 1.5, "en ($x, $y)")
        }
    }

    @Test
    fun `una fuente sin dato o no finita cuenta como cero`() {
        val vacio = Terreno(proyeccion, { _, _ -> null }, 1.0)
        val roto = Terreno(proyeccion, { _, _ -> Double.NaN }, 1.0)
        assertEquals(0.0, vacio.altura(10.0, 10.0), 0.0)
        assertEquals(0.0, roto.altura(10.0, 10.0), 0.0)
    }

    @Test
    fun `la linea de vision se tapa tras la cumbre`() {
        val detras = Vec3(-800.0, 0.0, terreno.altura(-800.0, 0.0) + 2.0)
        val otroLado = Vec3(3_000.0, 0.0, terreno.altura(3_000.0, 0.0) + 2.0)
        assertFalse(terreno.despejada(detras, otroLado))
        val alta = Vec3(-800.0, 0.0, 2_000.0)
        assertTrue(terreno.despejada(alta, otroLado))
    }

    @Test
    fun `el maximo en radio ve la ladera cercana`() {
        val llano = terreno.altura(-1_500.0, 0.0)
        assertTrue(terreno.maximoEnRadio(-1_500.0, 0.0, 100.0) >= llano)
        assertTrue(terreno.maximoEnRadio(-300.0, 0.0, 100.0) > terreno.altura(-300.0, 0.0))
    }

    @Test
    fun `la posicion de camara respeta distancia acimut y elevacion`() {
        val objetivo = Vec3(100.0, 200.0, 50.0)
        val camara = Camara(terreno.posicionCamara(objetivo, 90.0, 500.0, 30.0), objetivo, 0.0, 40.0)
        assertEquals(500.0, camara.distanciaM, 1e-6)
        assertEquals(90.0, camara.acimutGrados, 1e-6)
        assertEquals(30.0, camara.elevacionGrados, 1e-6)
        assertTrue(camara.posicion.x > objetivo.x)
    }

    @Test
    fun `la elevacion minima sube cuando una cresta tapa al coche`() {
        val coche = Vec3(-300.0, 0.0, terreno.altura(-300.0, 0.0) + 2.0)
        val libre = Vec3(-3_000.0, 0.0, terreno.altura(-3_000.0, 0.0) + 2.0)
        val tapado = terreno.elevacionMinima(coche, coche, 90.0, 400.0)
        val despejado = terreno.elevacionMinima(libre, libre, 270.0, 400.0)
        assertTrue(tapado > despejado, "tapado $tapado, despejado $despejado")
        assertTrue(tapado <= ELEVACION_MAX_GRADOS && despejado >= ELEVACION_MIN_GRADOS)
    }

    @Test
    fun `una camara a elevacion minima cumple suelo libre y vision`() {
        val coche = Vec3(-300.0, 0.0, terreno.altura(-300.0, 0.0) + 2.0)
        val e = terreno.elevacionMinima(coche, coche, 90.0, 400.0)
        val camara = terreno.posicionCamara(coche, 90.0, 400.0, e)
        if (e < ELEVACION_MAX_GRADOS) assertTrue(terreno.camaraValida(camara, coche, coche))
    }
}
