package app.trombito.rallycopilot.data.comunidad.vivo

import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.ui.navegacion.FalsoControlNavegacion
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeguidorDelLiderTest {
    private val yo = PuntoGeo(39.60, 2.90)
    private val lider = PuntoGeo(39.65, 2.95)
    private val ruta = Ruta(listOf(yo, lider), emptyList(), 7_000.0, 480.0)

    /** Apunta el rumbo con el que se pide cada ruta. */
    private class EnrutadorFalso(
        private val resultado: ResultadoRuta,
    ) : Enrutador {
        val rumbos = mutableListOf<Double?>()

        override suspend fun ruta(
            origen: PuntoGeo,
            destino: PuntoGeo,
            perfil: PerfilRuta,
        ): ResultadoRuta = resultado

        override suspend fun rutaConParadas(
            origen: PuntoGeo,
            paradas: List<PuntoGeo>,
            destino: PuntoGeo,
            perfil: PerfilRuta,
            rumboOrigenGrados: Double?,
        ): ResultadoRuta {
            rumbos += rumboOrigenGrados
            return resultado
        }
    }

    private fun seguidor(
        enrutador: Enrutador,
        control: FalsoControlNavegacion,
        rumbo: Double?,
    ) = SeguidorDelLider(enrutador, { control }, { yo }, { 0L }, miRumbo = { rumbo })

    @Test
    fun `al empezar a seguir en libre la ruta sale hacia donde mira el coche`() =
        runTest {
            val enrutador = EnrutadorFalso(ResultadoRuta.Ok(ruta, 10))
            val control = FalsoControlNavegacion().also { it.publicar(EstadoNavegacion.Libre(0L, 0.0)) }
            seguidor(enrutador, control, rumbo = 135.0).alMoverseElLider("Ana", lider)
            assertEquals(listOf<Double?>(135.0), enrutador.rumbos)
            assertEquals(1, control.empezadas.size)
            assertTrue(control.estado.value is EstadoNavegacion.Guiando)
        }

    @Test
    fun `con el coche parado no hay rumbo`() =
        runTest {
            val enrutador = EnrutadorFalso(ResultadoRuta.Ok(ruta, 10))
            val control = FalsoControlNavegacion().also { it.publicar(EstadoNavegacion.Libre(0L, 0.0)) }
            seguidor(enrutador, control, rumbo = null).alMoverseElLider("Ana", lider)
            assertEquals(listOf<Double?>(null), enrutador.rumbos)
            assertEquals(1, control.empezadas.size)
        }
}
