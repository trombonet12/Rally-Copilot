package app.trombito.rallycopilot.domain.ritmo

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.IdVia
import app.trombito.rallycopilot.motor.ruta.Maniobra
import app.trombito.rallycopilot.motor.ruta.PerfilRitmo
import app.trombito.rallycopilot.motor.ruta.RitmoVia
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TiempoEstimadoRutaTest {
    /** 1 000 m por la Ma-13 en 100 s (36 km/h para Valhalla) y 500 m sin vía en 50 s. */
    private val ruta =
        Ruta(
            puntos = listOf(PuntoGeo(39.6, 2.9), PuntoGeo(39.61, 2.9), PuntoGeo(39.62, 2.9)),
            maniobras =
                listOf(
                    Maniobra(TipoManiobra.SALIDA, "salida", listOf("Ma-13"), 0, 1, 1000.0, 100.0, null),
                    Maniobra(TipoManiobra.IZQUIERDA, "izquierda", emptyList(), 1, 2, 500.0, 50.0, null),
                    Maniobra(TipoManiobra.DESTINO, "destino", emptyList(), 2, 2, 0.0, 0.0, null),
                ),
            longitudM = 1500.0,
            tiempoS = 150.0,
        )

    @Test
    fun `sin historico es el tiempo de Valhalla por el factor personal de partida`() {
        assertEquals(150.0 * 1.0, ruta.tiempoEstimadoS(PerfilRitmo()), 1e-9)
    }

    @Test
    fun `la espera de las paradas se suma multiplicada por el factor personal`() {
        assertEquals(150.0 * 1.2 + 26.0 * 1.2, ruta.tiempoEstimadoS(PerfilRitmo(factorPersonal = 1.2), 26.0), 1e-9)
        val sinManiobras = ruta.copy(maniobras = emptyList())
        assertEquals(150.0 * 1.0 + 10.0 * 1.0, sinManiobras.tiempoEstimadoS(PerfilRitmo(), 10.0), 1e-9)
    }

    @Test
    fun `una via conocida y lenta alarga el tiempo`() {
        val lenta = PerfilRitmo(mapOf(IdVia("Ma-13") to RitmoVia(25.0, pasadas = 3, km = 9.0)))

        val estimado = ruta.tiempoEstimadoS(lenta)

        // Ma-13: 100 s / (25 / 36) = 144 s; el resto, 50 s × 1,0.
        assertEquals(144.0 + 56.0, estimado, 0.01)
        assertTrue(estimado > ruta.tiempoEstimadoS(PerfilRitmo()))
    }

    @Test
    fun `un factor calibrado por los viajes reales sube una ruta que el ritmo por via deja corta`() {
        // Ma-13 a 100 s sería 100 s con una vía rápida; el resto, 50 s. Con factor 1,25 la ruta no baja de 150 × 1,25.
        val rapida = PerfilRitmo(mapOf(IdVia("Ma-13") to RitmoVia(72.0, pasadas = 5, km = 50.0)), factorPersonal = 1.25)
        assertEquals(150.0 * 1.25, ruta.tiempoEstimadoS(rapida), 1e-6)
        // Sin calibrar (factor 1) manda el ritmo por vía, que es menor que Valhalla.
        val sinCalibrar = PerfilRitmo(mapOf(IdVia("Ma-13") to RitmoVia(72.0, pasadas = 5, km = 50.0)))
        assertTrue(ruta.tiempoEstimadoS(sinCalibrar) < 150.0)
    }

    @Test
    fun `sin maniobras aplica el factor personal al tiempo de la ruta`() {
        val sinManiobras = ruta.copy(maniobras = emptyList())

        assertEquals(150.0 * 1.2, sinManiobras.tiempoEstimadoS(PerfilRitmo(factorPersonal = 1.2)), 1e-9)
    }

    @Test
    fun `SinPerfilRitmo da el perfil de partida`() =
        runTest {
            assertEquals(PerfilRitmo(), SinPerfilRitmo.perfil())
        }
}
