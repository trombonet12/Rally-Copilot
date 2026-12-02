package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.data.region.ManifestRegiones
import app.trombito.rallycopilot.data.region.RegionActiva
import app.trombito.rallycopilot.data.region.RegionRegistrada
import app.trombito.rallycopilot.data.region.RegistroRegiones
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.Ruta
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Cada ruta calculada llega al seguimiento de regiones; las regiones instaladas aportan su tar de rutas. */
@RunWith(RobolectricTestRunner::class)
class EnrutadorConAvisoDeRegionesTest {
    @get:Rule val carpeta = TemporaryFolder()

    private val a = PuntoGeo(39.57, 2.65)
    private val b = PuntoGeo(39.77, 2.72)
    private val ruta = Ruta(listOf(a, b), emptyList(), 1_000.0, 100.0)

    private class EnrutadorFalso(
        private val resultado: ResultadoRuta,
    ) : Enrutador {
        override suspend fun ruta(
            origen: PuntoGeo,
            destino: PuntoGeo,
            perfil: PerfilRuta,
        ) = resultado
    }

    @Test
    fun `una ruta calculada se da al seguimiento con sus puntos, en las tres formas de pedirla`() =
        runTest {
            val avisos = mutableListOf<List<PuntoGeo>>()
            val enrutador = EnrutadorConAvisoDeRegiones(EnrutadorFalso(ResultadoRuta.Ok(ruta, 5L))) { avisos += it }

            enrutador.ruta(a, b, PerfilRuta.MAS_RAPIDA)
            enrutador.rutaConParadas(a, emptyList(), b, PerfilRuta.MAS_RAPIDA)
            enrutador.rutaMedida(a, emptyList(), b, PerfilRuta.MAS_RAPIDA)

            assertEquals(List(3) { ruta.puntos }, avisos)
        }

    @Test
    fun `un error o la falta de datos no avisa y el resultado pasa tal cual`() =
        runTest {
            val avisos = mutableListOf<List<PuntoGeo>>()
            val error = ResultadoRuta.Error("fuera")

            assertEquals(
                error,
                EnrutadorConAvisoDeRegiones(EnrutadorFalso(error)) { avisos += it }.ruta(a, b, PerfilRuta.MAS_RAPIDA),
            )
            assertEquals(
                ResultadoRuta.SinDatos,
                EnrutadorConAvisoDeRegiones(EnrutadorFalso(ResultadoRuta.SinDatos)) { avisos += it }
                    .ruta(a, b, PerfilRuta.MAS_RAPIDA),
            )
            assertTrue(avisos.isEmpty())
        }

    @Test
    fun `todas las regiones instaladas aportan su tar y sin ninguna sale el de la activa`() {
        val mapa = carpeta.root
        val activa = RegionActiva(mapa)
        val sinNinguna = TarsDeRegionesInstaladas(activa).instalados().map { it.tar }
        assertEquals(listOf(File(mapa, "valhalla-mallorca.tar")), sinNinguna)

        val indice =
            """{"v":1,"regiones":[
            {"id":"es-ib","nombre":"Illes Balears","bbox":[1.1,38.6,4.4,40.1]},
            {"id":"es-an","nombre":"Andalucía","bbox":[-7.6,36.0,-1.6,38.7]}]}"""
        File(mapa, ManifestRegiones.NOMBRE).writeText(indice)
        val registro = RegistroRegiones(File(mapa, RegistroRegiones.NOMBRE))
        registro.guardar(
            mapOf("es-ib" to RegionRegistrada(emptyList(), 1L), "es-an" to RegionRegistrada(emptyList(), 1L)),
        )

        val tars = TarsDeRegionesInstaladas(RegionActiva(mapa)).instalados()

        assertEquals(listOf("es-ib", "es-an"), tars.map { it.region.id })
        assertEquals(
            // es-ib sin archivo propio conserva el nombre heredado de Mallorca (RegionActiva.archivo).
            listOf(File(mapa, "valhalla-mallorca.tar"), File(mapa, "valhalla-es-an.tar")),
            tars.map { it.tar },
        )
    }
}
