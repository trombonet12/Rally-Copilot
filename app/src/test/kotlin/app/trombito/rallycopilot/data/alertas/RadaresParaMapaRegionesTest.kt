package app.trombito.rallycopilot.data.alertas

import app.trombito.rallycopilot.data.vias.CargadorVias
import app.trombito.rallycopilot.data.vias.DatosVias
import app.trombito.rallycopilot.data.vias.FuenteVias
import app.trombito.rallycopilot.motor.alertas.Radar
import app.trombito.rallycopilot.motor.alertas.TipoRadar
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.vias.IndiceVias
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Las vías con las que se trazan los tramos de radar: todas con una región, solo la zona con varias. */
class RadaresParaMapaRegionesTest {
    private val inicio = PuntoGeo(39.60, 2.90)
    private val fin = PuntoGeo(39.61, 2.91)
    private val radares =
        listOf(
            Radar("a", TipoRadar.TRAMO_INICIO, inicio, null, 80, "t1", null),
            Radar("b", TipoRadar.TRAMO_FIN, fin, null, 80, "t1", null),
        )
    private val fuenteRadares =
        object : FuenteRadares {
            override suspend fun radares() = radares
        }

    private class FuenteFalsa(
        private val varias: Boolean,
    ) : FuenteVias {
        private val datos = DatosVias(emptyList(), IndiceVias(emptyList(), latReferencia = 39.6))
        val llamadas = mutableListOf<String>()

        override suspend fun datos(): DatosVias {
            llamadas += "datos"
            return datos
        }

        override fun variasRegiones() = varias

        override suspend fun datosRuta(
            puntos: List<PuntoGeo>,
            margenM: Double,
        ): DatosVias {
            llamadas += "ruta:${puntos.size}"
            return datos
        }

        override suspend fun datosCerca(
            centro: PuntoGeo,
            radioM: Double,
        ): DatosVias {
            llamadas += "cerca:$radioM"
            return datos
        }
    }

    private fun proveedor(
        vias: FuenteVias,
        ruta: List<PuntoGeo>? = null,
        posicion: PuntoGeo? = null,
    ) = RadaresParaMapa(fuenteRadares, vias, UnconfinedTestDispatcher(), { ruta }, { posicion })

    @Test
    fun `con una sola region usa todas las vias como siempre`() =
        runTest {
            val vias = FuenteFalsa(varias = false)

            val mapa = proveedor(vias, ruta = listOf(inicio, fin)).radaresEnMapa()

            assertEquals(listOf("datos"), vias.llamadas)
            assertEquals("t1", mapa.tramos.single().id)
        }

    @Test
    fun `con varias regiones y ruta guiada pide el corredor de la ruta`() =
        runTest {
            val vias = FuenteFalsa(varias = true)

            proveedor(vias, ruta = listOf(inicio, fin), posicion = inicio).radaresEnMapa()

            assertEquals(listOf("ruta:2"), vias.llamadas)
        }

    @Test
    fun `con varias regiones y en libre pide los alrededores de la posicion`() =
        runTest {
            val vias = FuenteFalsa(varias = true)

            proveedor(vias, posicion = inicio).radaresEnMapa()

            assertEquals(listOf("cerca:${CargadorVias.RADIO_SEGUIR_M}"), vias.llamadas)
        }

    @Test
    fun `con varias regiones y sin ruta ni posicion los tramos salen en recta sin cargar vias`() =
        runTest {
            val vias = FuenteFalsa(varias = true)

            val mapa = proveedor(vias).radaresEnMapa()

            assertTrue(vias.llamadas.isEmpty())
            assertEquals(listOf(inicio, fin), mapa.tramos.single().trazado)
        }
}
