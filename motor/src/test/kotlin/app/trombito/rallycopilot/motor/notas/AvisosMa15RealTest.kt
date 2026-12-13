package app.trombito.rallycopilot.motor.notas

import app.trombito.rallycopilot.motor.vias.Via
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La Ma-15 hacia Palma (`docs/rutas/ma-20-via-cintura-tramo.gpx`, recorte real de 3,9 a 4,9 km) pasa por debajo de una
 * rotonda elevada y de pasos superiores. La app cantaba ahí avisos que no son de la autovía: el MDT05 lee el
 * tablero del puente (escalones de 2–3 m en 5 m de ruta) y de ahí salía un «salto» a los 4367 m.
 */
class AvisosMa15RealTest {
    private val contexto get() = FixturesVias.contextoMa15
    private val ruta by lazy { TrazasDePrueba.cargarGpx("ma-20-via-cintura-tramo.gpx") }
    private val avisos by lazy { ExtractorAvisos(contexto).extraer(ruta).avisos }

    private fun enBajoElPuente() = avisos.filter { it.posicionM in 4200.0..4600.0 }

    @Test
    fun `bajo la rotonda elevada la autovia no recibe rasantes ni saltos del tablero`() {
        val rasantes = setOf(TipoAviso.RASANTE, TipoAviso.CAMBIO_RASANTE, TipoAviso.SALTO, TipoAviso.COMPRESION)
        val falsos = enBajoElPuente().filter { it.tipo in rasantes }
        assertTrue("avisos de rasante bajo el puente: $falsos", falsos.isEmpty())
    }

    @Test
    fun `bajo la rotonda elevada la autovia no recibe resaltos ni badenes de la via de arriba`() {
        val falsos = enBajoElPuente().filter { it.tipo == TipoAviso.BACHE || it.tipo == TipoAviso.BADEN }
        assertTrue("resaltos bajo el puente: $falsos", falsos.isEmpty())
    }

    @Test
    fun `las muestras de la autovia bajo el puente siguen en vias de nivel cero`() {
        val seguidor = AlturasRuta.ViaDeMuestras(contexto.indice, grafo = contexto.grafo)
        val vias = AlturasRuta.muestrear(ruta).map { seguidor.siguiente(it)?.via }
        val bajoPuente = vias.filterIndexed { k, _ -> k * AlturasRuta.PASO_M in 4300.0..4420.0 }.filterNotNull()
        assertTrue(bajoPuente.isNotEmpty())
        assertEquals(emptyList<Via>(), bajoPuente.filter { it.nivel != 0 })
    }
}
