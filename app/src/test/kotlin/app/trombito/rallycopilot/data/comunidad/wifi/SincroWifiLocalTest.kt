package app.trombito.rallycopilot.data.comunidad.wifi

import app.trombito.rallycopilot.domain.comunidad.EstadoSincroWifi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** El orquestador con sockets reales en la propia máquina y un descubrimiento en memoria (sin NsdManager). */
class SincroWifiLocalTest {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activas = mutableListOf<SincroWifiLocal>()
    private val tiempos =
        TiemposWifi(vueltaMs = 50, intervaloMs = 60_000, graciaServidorMs = 200, reintentoMs = 100, sesionMs = 10_000)

    @After
    fun limpiar() {
        activas.forEach { it.desactivar() }
        ambito.cancel()
    }

    private fun sincro(
        fuente: FuenteFalsa,
        red: Red,
        descubrimiento: DescubrimientoFalso = DescubrimientoFalso(red),
    ): SincroWifiLocal =
        SincroWifiLocal(fuente, descubrimiento, ambito, Dispatchers.IO, tiempos = tiempos).also { activas += it }

    @Test
    fun `dos moviles del mismo grupo se encuentran y se sincronizan solos`() =
        runBlocking {
            val red = Red()
            val a = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A)), mapOf(GRUPO_A to setOf(mensaje("1"))))
            val b = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A)), mapOf(GRUPO_A to setOf(mensaje("2"))))
            val sa = sincro(a, red)
            val sb = sincro(b, red)

            sa.activar()
            sb.activar()

            withTimeout(ESPERA_MS) {
                val ea = sa.estado.first { it is EstadoSincroWifi.Sincronizado }
                val eb = sb.estado.first { it is EstadoSincroWifi.Sincronizado }
                assertEquals(1, (ea as EstadoSincroWifi.Sincronizado).pares)
                assertEquals(1, (eb as EstadoSincroWifi.Sincronizado).pares)
            }
            assertEquals(setOf(mensaje("1"), mensaje("2")), a.mensajesDe(GRUPO_A))
            assertEquals(setOf(mensaje("1"), mensaje("2")), b.mensajesDe(GRUPO_A))
        }

    @Test
    fun `un movil de otro grupo se ve pero no cuenta como sincronizado ni recibe nada`() =
        runBlocking {
            val red = Red()
            val a = FuenteFalsa(listOf(grupoDePrueba(GRUPO_A)), mapOf(GRUPO_A to setOf(mensaje("1"))))
            val b = FuenteFalsa(listOf(grupoDePrueba(GRUPO_B)), mapOf(GRUPO_B to setOf(mensaje("2"))))
            val sa = sincro(a, red)
            val sb = sincro(b, red)

            sa.activar()
            sb.activar()
            delay(1_500)

            assertEquals(EstadoSincroWifi.Buscando, sa.estado.value)
            assertEquals(EstadoSincroWifi.Buscando, sb.estado.value)
            assertEquals(0, a.importaciones + b.importaciones)
        }

    @Test
    fun `desactivar para el descubrimiento y deja el estado inactivo`() =
        runBlocking {
            val red = Red()
            val descubrimiento = DescubrimientoFalso(red)
            val sa = sincro(FuenteFalsa(listOf(grupoDePrueba(GRUPO_A))), red, descubrimiento)

            assertEquals(EstadoSincroWifi.Inactivo, sa.estado.value)
            sa.activar()
            withTimeout(ESPERA_MS) { while (descubrimiento.iniciado == 0) delay(20) }
            assertEquals(EstadoSincroWifi.Buscando, sa.estado.value)

            sa.desactivar()

            assertEquals(EstadoSincroWifi.Inactivo, sa.estado.value)
            // Se puede volver a activar tras desactivar.
            sa.activar()
            withTimeout(ESPERA_MS) { while (descubrimiento.iniciado < 2) delay(20) }
            assertEquals(2, descubrimiento.iniciado)
        }

    @Test
    fun `sin grupos no se anuncia nada y el estado explica por que`() =
        runBlocking {
            val red = Red()
            val descubrimiento = DescubrimientoFalso(red)
            val sa = sincro(FuenteFalsa(emptyList()), red, descubrimiento)

            sa.activar()

            val estado = withTimeout(ESPERA_MS) { sa.estado.first { it is EstadoSincroWifi.Error } }
            assertTrue((estado as EstadoSincroWifi.Error).mensaje.isNotBlank())
            assertEquals(0, descubrimiento.iniciado)
        }

    private companion object {
        const val ESPERA_MS = 10_000L
    }
}
