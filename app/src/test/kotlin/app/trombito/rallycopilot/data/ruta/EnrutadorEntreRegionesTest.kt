package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Rectangulo
import app.trombito.rallycopilot.motor.region.Region
import app.trombito.rallycopilot.motor.ruta.Polyline6
import app.trombito.rallycopilot.motor.ruta.TipoManiobra
import com.valhalla.valhalla.ErrorResponse
import com.valhalla.valhalla.ValhallaException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Rutas que cruzan de una región a otra: el camino por el pack base (`valhalla-es-base.tar`) dice por dónde se cruza y
 * cada región calcula su trozo con su tar. Tres regiones contiguas en una franja (de oeste a este): Alfa (lon 0–2),
 * Beta (2–4) y Gamma (4–6), todas entre las latitudes 40 y 41; los motores son falsos y trazan una recta entre las
 * localizaciones que reciben.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EnrutadorEntreRegionesTest {
    @get:Rule val carpeta = TemporaryFolder()

    private val enAlfa = PuntoGeo(40.5, 0.5)
    private val enBeta = PuntoGeo(40.5, 3.5)
    private val enGamma = PuntoGeo(40.5, 5.5)

    private val alfa = Region("es-aa", "Alfa", Rectangulo(oeste = 0.0, sur = 40.0, este = 2.0, norte = 41.0))
    private val beta = Region("es-bb", "Beta", Rectangulo(oeste = 2.0, sur = 40.0, este = 4.0, norte = 41.0))
    private val gamma = Region("es-cc", "Gamma", Rectangulo(oeste = 4.0, sur = 40.0, este = 6.0, norte = 41.0))

    private class MotorTrazador(
        val nombre: String,
        private val fallo: ValhallaException?,
    ) : MotorRutas {
        val peticiones = mutableListOf<JsonObject>()
        var cerrado = false

        override fun rutaJson(peticion: String): String {
            val json = Json.parseToJsonElement(peticion).jsonObject
            peticiones += json
            fallo?.let { throw it }
            return respuesta(localizaciones(json).map { PuntoGeo(it.lat, it.lon) })
        }

        override fun close() {
            cerrado = true
        }

        private fun respuesta(puntos: List<PuntoGeo>): String {
            val legs =
                puntos.zipWithNext().joinToString(",") { (a, b) ->
                    val medio = PuntoGeo((a.lat + b.lat) / 2, (a.lon + b.lon) / 2)
                    val shape = Polyline6.codificar(listOf(a, medio, b))
                    val km = a.distanciaA(b) / METROS_POR_KM
                    """{"shape":"$shape","maneuvers":[
                    {"type":1,"instruction":"Sal","street_names":["N-1"],"length":${km / 2},"time":${km * 30},
                     "begin_shape_index":0,"end_shape_index":1},
                    {"type":4,"instruction":"Llegas","length":0.0,"time":0.0,
                     "begin_shape_index":2,"end_shape_index":2}]}"""
                }
            return """{"trip":{"units":"kilometers","legs":[$legs]}}"""
        }

        private companion object {
            const val METROS_POR_KM = 1000.0
        }
    }

    private class FabricaFalsa(
        private val fallosPorTar: Map<String, ValhallaException> = emptyMap(),
    ) : FabricaMotorRutas {
        val creados = mutableListOf<MotorTrazador>()

        override fun crear(tar: File): MotorRutas =
            MotorTrazador(tar.name, fallosPorTar[tar.name]).also { creados += it }

        fun peticiones(tar: String): List<JsonObject> = creados.filter { it.nombre == tar }.flatMap { it.peticiones }

        fun motor(tar: String): MotorTrazador = creados.last { it.nombre == tar }
    }

    private class FuenteFalsa(
        private val instaladas: List<TarRegional>,
        private val todas: List<Region>,
        private val base: File?,
    ) : FuenteTarsRegionales {
        override fun instalados() = instaladas

        override fun catalogo() = todas

        override fun base() = base
    }

    private fun tar(nombre: String): File = carpeta.newFile(nombre).also { it.writeText("x") }

    private fun enrutador(
        fabrica: FabricaFalsa,
        instaladas: List<Region>,
        conBase: Boolean = true,
    ): EnrutadorPorRegiones {
        val regionales = instaladas.map { TarRegional(it, tar("valhalla-${it.id}.tar")) }
        val fuente = FuenteFalsa(regionales, listOf(alfa, beta, gamma), if (conBase) tar(BASE) else null)
        return EnrutadorPorRegiones(fuente) { tar ->
            EnrutadorValhalla(tar, fabrica, UnconfinedTestDispatcher(), System::nanoTime)
        }
    }

    @Test
    fun `una ruta de una region a la contigua se une por el cruce del camino base`() =
        runTest {
            val fabrica = FabricaFalsa()
            val e = enrutador(fabrica, listOf(alfa, beta))

            val r = e.ruta(enAlfa, enBeta, PerfilRuta.MAS_RAPIDA)

            val ruta = (r as ResultadoRuta.Ok).ruta
            assertEquals(enAlfa, ruta.puntos.first())
            assertEquals(enBeta, ruta.puntos.last())
            // La región de origen acaba en la frontera y la siguiente empieza ahí, en la misma carretera.
            val hastaElCruce = localizaciones(fabrica.peticiones("valhalla-es-aa.tar").single()).last()
            val desdeElCruce = localizaciones(fabrica.peticiones("valhalla-es-bb.tar").single()).first()
            assertEquals(2.0, hastaElCruce.lon, TOLERANCIA_GRADOS)
            assertEquals(2.0, desdeElCruce.lon, TOLERANCIA_GRADOS)
            assertTrue(hastaElCruce.lon <= 2.0 && desdeElCruce.lon > 2.0)
            assertEquals(enBeta.lon, localizaciones(fabrica.peticiones("valhalla-es-bb.tar").single()).last().lon, 0.0)
            // El cruce no es una parada: una sola salida y una sola llegada, sin índices de parada.
            assertEquals(listOf(TipoManiobra.SALIDA, TipoManiobra.DESTINO), ruta.maniobras.map { it.tipo })
            assertTrue(ruta.indicesParadas.isEmpty())
            assertTrue(ruta.longitudM > 0.0 && ruta.tiempoS > 0.0)
        }

    @Test
    fun `solo un tar queda abierto a la vez y el camino base se calcula una vez aunque se repita la ruta`() =
        runTest {
            val fabrica = FabricaFalsa()
            val e = enrutador(fabrica, listOf(alfa, beta))

            e.ruta(enAlfa, enBeta, PerfilRuta.MAS_RAPIDA)

            assertTrue(fabrica.motor(BASE).cerrado)
            assertTrue(fabrica.motor("valhalla-es-aa.tar").cerrado)
            assertFalse(fabrica.motor("valhalla-es-bb.tar").cerrado)

            e.ruta(enAlfa, enBeta, PerfilRuta.MAS_RAPIDA)

            assertEquals(1, fabrica.peticiones(BASE).size)
        }

    @Test
    fun `con una region en medio cada una calcula su trozo de cruce a cruce`() =
        runTest {
            val fabrica = FabricaFalsa()
            val e = enrutador(fabrica, listOf(alfa, beta, gamma))

            val r = e.ruta(enAlfa, enGamma, PerfilRuta.MAS_RAPIDA)

            val ruta = (r as ResultadoRuta.Ok).ruta
            assertEquals(enGamma, ruta.puntos.last())
            val enMedio = localizaciones(fabrica.peticiones("valhalla-es-bb.tar").single())
            assertEquals(2.0, enMedio.first().lon, TOLERANCIA_GRADOS)
            assertEquals(4.0, enMedio.last().lon, TOLERANCIA_GRADOS)
            assertEquals(listOf(TipoManiobra.SALIDA, TipoManiobra.DESTINO), ruta.maniobras.map { it.tipo })
        }

    @Test
    fun `el trozo siguiente sale con el rumbo del camino y el primero con el del coche`() =
        runTest {
            val fabrica = FabricaFalsa()
            val e = enrutador(fabrica, listOf(alfa, beta))

            e.rutaConParadas(enAlfa, emptyList(), enBeta, PerfilRuta.MAS_RAPIDA, 45.0)

            assertEquals(45, localizaciones(fabrica.peticiones("valhalla-es-aa.tar").single()).first().rumbo)
            // Camino de oeste a este: el trozo de la región siguiente sale hacia el este.
            assertEquals(90, localizaciones(fabrica.peticiones("valhalla-es-bb.tar").single()).first().rumbo)
        }

    @Test
    fun `una parada se conserva con su llegada en la ruta unida`() =
        runTest {
            val fabrica = FabricaFalsa()
            val e = enrutador(fabrica, listOf(alfa, beta))
            val parada = PuntoGeo(40.6, 3.0)

            val r = e.rutaConParadas(enAlfa, listOf(parada), enBeta, PerfilRuta.MAS_RAPIDA)

            val ruta = (r as ResultadoRuta.Ok).ruta
            assertEquals(1, ruta.indicesParadas.size)
            assertEquals(parada, ruta.puntos[ruta.indicesParadas.single()])
            assertEquals(
                listOf(TipoManiobra.SALIDA, TipoManiobra.DESTINO, TipoManiobra.SALIDA, TipoManiobra.DESTINO),
                ruta.maniobras.map { it.tipo },
            )
            // La parada va dentro del trozo de su región, no de la frontera.
            assertEquals(3, localizaciones(fabrica.peticiones("valhalla-es-bb.tar").single()).size)
        }

    @Test
    fun `el camino habitual tambien cruza de una region a otra`() =
        runTest {
            val fabrica = FabricaFalsa()
            val e = enrutador(fabrica, listOf(alfa, beta))

            val r = e.rutaPorCamino(enAlfa, emptyList(), enBeta, null)

            assertTrue("$r", r is ResultadoRuta.Ok)
        }

    @Test
    fun `si falta una region de en medio el aviso dice cual descargar y no abre los tars regionales`() =
        runTest {
            val fabrica = FabricaFalsa()
            val e = enrutador(fabrica, listOf(alfa, gamma))

            val r = e.ruta(enAlfa, enGamma, PerfilRuta.MAS_RAPIDA)

            val motivo = (r as ResultadoRuta.Error).motivo
            assertTrue(motivo, "Beta" in motivo && "descárgala" in motivo)
            assertTrue(fabrica.peticiones("valhalla-es-aa.tar").isEmpty())
            assertTrue(fabrica.peticiones("valhalla-es-cc.tar").isEmpty())
        }

    @Test
    fun `si faltan la de en medio y el destino se avisa de las dos en orden`() =
        runTest {
            val fabrica = FabricaFalsa()
            val e = enrutador(fabrica, listOf(alfa))

            val r = e.ruta(enAlfa, enGamma, PerfilRuta.MAS_RAPIDA)

            val motivo = (r as ResultadoRuta.Error).motivo
            assertTrue(motivo, "Beta y Gamma" in motivo && "descárgalas" in motivo)
        }

    @Test
    fun `con una sola region instalada un destino en otra conocida da el aviso de la que falta`() =
        runTest {
            val fabrica = FabricaFalsa()
            val e = enrutador(fabrica, listOf(alfa), conBase = false)

            val r = e.ruta(enAlfa, enBeta, PerfilRuta.MAS_RAPIDA)

            val motivo = (r as ResultadoRuta.Error).motivo
            assertTrue(motivo, "Beta" in motivo && "descárgala" in motivo)
            assertTrue(fabrica.creados.isEmpty())
        }

    @Test
    fun `sin el pack base las regiones instaladas avisan de que falta`() =
        runTest {
            val fabrica = FabricaFalsa()
            val e = enrutador(fabrica, listOf(alfa, beta), conBase = false)

            val r = e.ruta(enAlfa, enBeta, PerfilRuta.MAS_RAPIDA)

            val motivo = (r as ResultadoRuta.Error).motivo
            assertTrue(motivo, "pack base" in motivo && "Alfa y Beta" in motivo)
            assertTrue(fabrica.creados.isEmpty())
        }

    @Test
    fun `sin camino por la red principal el error lo explica y no calcula los trozos`() =
        runTest {
            val sinCamino = ValhallaException.Internal(ErrorResponse(442, "No path could be found"))
            val fabrica = FabricaFalsa(mapOf(BASE to sinCamino))
            val e = enrutador(fabrica, listOf(alfa, beta))

            val r = e.ruta(enAlfa, enBeta, PerfilRuta.MAS_RAPIDA)

            val motivo = (r as ResultadoRuta.Error).motivo
            assertTrue(motivo, "red principal" in motivo && "No path" in motivo)
            assertTrue(fabrica.peticiones("valhalla-es-aa.tar").isEmpty())
        }

    @Test
    fun `si falla un trozo el error dice por que region`() =
        runTest {
            val sinCamino = ValhallaException.Internal(ErrorResponse(442, "No path could be found"))
            val fabrica = FabricaFalsa(mapOf("valhalla-es-bb.tar" to sinCamino))
            val e = enrutador(fabrica, listOf(alfa, beta))

            val r = e.ruta(enAlfa, enBeta, PerfilRuta.MAS_RAPIDA)

            val motivo = (r as ResultadoRuta.Error).motivo
            assertTrue(motivo, motivo.startsWith("Tramo por Beta"))
        }

    @Test
    fun `una ruta dentro de una region no usa el pack base`() =
        runTest {
            val fabrica = FabricaFalsa()
            val e = enrutador(fabrica, listOf(alfa, beta))

            val r = e.ruta(enAlfa, PuntoGeo(40.2, 1.5), PerfilRuta.MAS_RAPIDA)

            assertTrue("$r", r is ResultadoRuta.Ok)
            assertTrue(fabrica.peticiones(BASE).isEmpty())
            assertNull(fabrica.creados.firstOrNull { it.nombre == "valhalla-es-bb.tar" })
        }

    private companion object {
        const val BASE = "valhalla-es-base.tar"
        const val TOLERANCIA_GRADOS = 0.001
    }
}

private class Localizacion(
    val lat: Double,
    val lon: Double,
    val rumbo: Int?,
)

private fun localizaciones(peticion: JsonObject): List<Localizacion> =
    peticion.getValue("locations").jsonArray.map {
        val o = it.jsonObject
        Localizacion(
            o.getValue("lat").jsonPrimitive.double,
            o.getValue("lon").jsonPrimitive.double,
            o["heading"]?.jsonPrimitive?.int,
        )
    }
