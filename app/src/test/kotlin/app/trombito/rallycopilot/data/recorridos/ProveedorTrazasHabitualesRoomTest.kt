package app.trombito.rallycopilot.data.recorridos

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.TrazaViaje
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ProveedorTrazasHabitualesRoomTest {
    private var lecturas = 0
    private var ahoraMs = 0L

    private val recorridos =
        object : RecorridosVacios() {
            override suspend fun trazasPorZona(
                centro: PuntoGeo,
                radioM: Double,
                limite: Int,
            ): List<TrazaViaje> {
                lecturas++
                return listOf(TrazaViaje(1L, listOf(centro, PuntoGeo(centro.lat + 0.01, centro.lon))))
            }
        }

    private val proveedor = ProveedorTrazasHabitualesRoom(recorridos) { ahoraMs }
    private val aqui = PuntoGeo(39.6, 2.9)

    @Test
    fun `devuelve los puntos de las trazas de la zona`() =
        runBlocking {
            val trazas = proveedor.cerca(aqui)
            assertEquals(1, trazas.size)
            assertEquals(aqui, trazas.single().first())
        }

    @Test
    fun `reutiliza la lectura cerca y la repite lejos o pasado el tiempo`() =
        runBlocking {
            proveedor.cerca(aqui)
            proveedor.cerca(PuntoGeo(39.602, 2.9)) // a ~220 m
            assertEquals(1, lecturas)
            proveedor.cerca(PuntoGeo(39.61, 2.9)) // a ~1,1 km
            assertEquals(2, lecturas)
            ahoraMs += ProveedorTrazasHabitualesRoom.CADUCIDAD_MS
            proveedor.cerca(PuntoGeo(39.61, 2.9))
            assertEquals(3, lecturas)
        }
}

private abstract class RecorridosVacios : RepositorioRecorridos {
    override suspend fun empezar(destinoNombre: String?) = 1L

    override suspend fun anadirPuntos(
        id: Long,
        puntos: List<PuntoRecorrido>,
    ) = Unit

    override suspend fun terminar(id: Long): Recorrido? = null

    override suspend fun idsEnCurso() = emptyList<Long>()

    override fun listar() = emptyFlow<List<Recorrido>>()

    override suspend fun puntos(id: Long) = emptyList<PuntoRecorrido>()

    override suspend fun borrar(id: Long) = Unit
}
