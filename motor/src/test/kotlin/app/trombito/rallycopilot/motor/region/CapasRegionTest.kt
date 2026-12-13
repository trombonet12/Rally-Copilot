package app.trombito.rallycopilot.motor.region

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.EstimacionTamano
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.precarga.TeselasPrecarga
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapasRegionTest {
    private val caja = Rectangulo(oeste = 2.30, sur = 39.26, este = 3.50, norte = 39.97)

    /** La caja completa sin contorno: todo el recuadro cuenta como tierra. */
    private val sinContorno = Region(id = "es-xx", nombre = "Sin contorno", bbox = caja)

    /** La mitad izquierda de la caja como contorno: la mitad del recuadro es tierra. */
    private val mitad =
        Region(
            id = "es-yy",
            nombre = "Mitad",
            bbox = caja,
            anillos =
                listOf(
                    listOf(
                        PuntoGeo(caja.sur, caja.oeste),
                        PuntoGeo(caja.sur, 2.90),
                        PuntoGeo(caja.norte, 2.90),
                        PuntoGeo(caja.norte, caja.oeste),
                    ),
                ),
        )

    @Test
    fun `sin contorno todo el recuadro es tierra`() {
        assertEquals(1.0, EstimacionSatelite.fraccionTierra(sinContorno), 0.0)
    }

    @Test
    fun `con contorno la fraccion de tierra sigue al anillo`() {
        assertEquals(0.5, EstimacionSatelite.fraccionTierra(mitad), 0.05)
    }

    @Test
    fun `un contorno minusculo no da cero teselas`() {
        val punto =
            Region(
                id = "es-zz",
                nombre = "Islote",
                bbox = caja,
                anillos =
                    listOf(listOf(PuntoGeo(39.5, 2.9), PuntoGeo(39.5, 2.9001), PuntoGeo(39.5001, 2.9001))),
            )
        assertTrue(EstimacionSatelite.fraccionTierra(punto) > 0.0)
        assertTrue(EstimacionSatelite.teselas(punto, NivelSatelite.GENERAL) > 0)
    }

    @Test
    fun `sin satelite no hay teselas ni bytes`() {
        assertEquals(0L, EstimacionSatelite.teselas(sinContorno, NivelSatelite.NINGUNO))
        assertEquals(0L, EstimacionSatelite.bytes(sinContorno, NivelSatelite.NINGUNO))
    }

    @Test
    fun `el general suma las teselas del recuadro de z8 a z14`() {
        val esperado = (8..14).sumOf { TeselasPrecarga.contarRectangulo(caja, it, caja) }
        assertEquals(esperado, EstimacionSatelite.teselas(sinContorno, NivelSatelite.GENERAL))
        assertEquals(
            EstimacionTamano.bytes(esperado),
            EstimacionSatelite.bytes(sinContorno, NivelSatelite.GENERAL),
        )
    }

    @Test
    fun `el detallado cuesta mas que el general y lo suma`() {
        val general = EstimacionSatelite.teselas(sinContorno, NivelSatelite.GENERAL)
        val detallado = EstimacionSatelite.teselas(sinContorno, NivelSatelite.DETALLADO)
        val altos = (15..16).sumOf { TeselasPrecarga.contarRectangulo(caja, it, caja) }
        assertEquals(general + altos, detallado)
    }

    @Test
    fun `con el general ya instalado el detallado solo cuenta z15 y z16`() {
        val altos = (15..16).sumOf { TeselasPrecarga.contarRectangulo(caja, it, caja) }
        assertEquals(altos, EstimacionSatelite.teselas(sinContorno, NivelSatelite.DETALLADO, NivelSatelite.GENERAL))
    }

    @Test
    fun `pedir lo ya instalado o menos no falta nada`() {
        assertEquals(0L, EstimacionSatelite.teselas(sinContorno, NivelSatelite.GENERAL, NivelSatelite.GENERAL))
        assertEquals(0L, EstimacionSatelite.teselas(sinContorno, NivelSatelite.GENERAL, NivelSatelite.DETALLADO))
    }

    @Test
    fun `un contorno que cubre la mitad da la mitad de teselas`() {
        val completo = EstimacionSatelite.teselas(sinContorno, NivelSatelite.DETALLADO).toDouble()
        val parcial = EstimacionSatelite.teselas(mitad, NivelSatelite.DETALLADO).toDouble()
        assertEquals(0.5, parcial / completo, 0.06)
    }

    @Test
    fun `las teselas de un zoom solo son las que tocan el contorno`() {
        val todas = TeselasPrecarga.rectangulo(caja, 12, caja).size
        val dentro = EstimacionSatelite.teselasDeZoom(mitad, 12).size
        assertTrue("menos que el recuadro entero", dentro < todas)
        assertTrue("al menos la mitad", dentro >= todas / 2)
        assertEquals(todas, EstimacionSatelite.teselasDeZoom(sinContorno, 12).size)
    }

    @Test
    fun `los niveles llevan su zoom maximo`() {
        assertEquals(null, NivelSatelite.NINGUNO.zoomMaximo)
        assertEquals(14, NivelSatelite.GENERAL.zoomMaximo)
        assertEquals(16, NivelSatelite.DETALLADO.zoomMaximo)
    }
}
