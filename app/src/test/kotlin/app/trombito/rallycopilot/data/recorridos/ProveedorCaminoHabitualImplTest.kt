package app.trombito.rallycopilot.data.recorridos

import app.trombito.rallycopilot.domain.diagnostico.NivelRegistro
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.TrazaViaje
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProveedorCaminoHabitualImplTest {
    private val plano = ProyeccionPlana(PuntoGeo(39.6, 2.9))
    private val casa = plano.aPunto(0.0, 0.0)
    private val destino = plano.aPunto(10_000.0, 0.0)

    private fun recta(): List<PuntoGeo> = (0..200).map { plano.aPunto(it * 50.0, 0.0) }

    private fun TestScope.proveedor(
        trazas: List<TrazaViaje>,
        registro: RegistroFalso,
    ) = ProveedorCaminoHabitualImpl(RecorridosFalso(trazas), StandardTestDispatcher(testScheduler), registro)

    private class RecorridosFalso(
        private val trazas: List<TrazaViaje>,
    ) : RepositorioRecorridos {
        override suspend fun empezar(destinoNombre: String?) = 0L

        override suspend fun anadirPuntos(
            id: Long,
            puntos: List<PuntoRecorrido>,
        ) = Unit

        override suspend fun terminar(id: Long): Recorrido? = null

        override suspend fun idsEnCurso(): List<Long> = emptyList()

        override fun listar(): Flow<List<Recorrido>> = emptyFlow()

        override suspend fun puntos(id: Long): List<PuntoRecorrido> = emptyList()

        override suspend fun trazasHacia(
            destino: PuntoGeo,
            radioM: Double,
            limite: Int,
        ): List<TrazaViaje> = trazas

        override suspend fun borrar(id: Long) = Unit
    }

    private class RegistroFalso : RegistroDiagnostico {
        val lineas = mutableListOf<String>()

        override fun registrar(
            nivel: NivelRegistro,
            etiqueta: String,
            mensaje: String,
        ) {
            lineas += mensaje
        }

        override fun registrarSincrono(
            nivel: NivelRegistro,
            etiqueta: String,
            mensaje: String,
        ) = registrar(nivel, etiqueta, mensaje)
    }

    @Test
    fun `con tres trazas por el mismo camino da el camino y anota las cifras`() =
        runTest {
            val registro = RegistroFalso()
            val trazas = (1L..3L).map { TrazaViaje(it, recta()) }
            val proveedor = proveedor(trazas, registro)
            assertNotNull(proveedor.camino(casa, destino, null))
            assertEquals(listOf("habitual trazas=3 validas=3 grupo=3"), registro.lineas)
        }

    @Test
    fun `con menos de tres trazas no hay camino y lo anota`() =
        runTest {
            val registro = RegistroFalso()
            val trazas = (1L..2L).map { TrazaViaje(it, recta()) }
            val proveedor = proveedor(trazas, registro)
            assertNull(proveedor.camino(casa, destino, null))
            assertEquals(listOf("habitual trazas=2 validas=0 grupo=0"), registro.lineas)
        }

    @Test
    fun `solo con la aproximacion anota los kilometros y nunca coordenadas`() =
        runTest {
            val registro = RegistroFalso()
            val trazas = (1L..3L).map { TrazaViaje(it, recta()) }
            val lejos = plano.aPunto(0.0, 6_000.0)
            val proveedor = proveedor(trazas, registro)
            assertNotNull(proveedor.camino(lejos, destino, null))
            val linea = registro.lineas.single()
            assertEquals("habitual trazas=3 validas=0 grupo=0 aprox=10.0km", linea)
            assertTrue(linea.none { it == ',' })
        }
}
