package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.data.vias.DatosVias
import app.trombito.rallycopilot.data.vias.FuenteVias
import app.trombito.rallycopilot.domain.diagnostico.NivelRegistro
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.ritmo.ProveedorPerfilRitmo
import app.trombito.rallycopilot.domain.ritmo.SinPerfilRitmo
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ProveedorIncidenciasRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.domain.ruta.SinParadasRuta
import app.trombito.rallycopilot.domain.ruta.ViasConocidas
import app.trombito.rallycopilot.motor.alertas.Incidencia
import app.trombito.rallycopilot.motor.alertas.TipoIncidencia
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.FrasesManiobra
import app.trombito.rallycopilot.motor.ruta.IdVia
import app.trombito.rallycopilot.motor.ruta.PasoPorConocida
import app.trombito.rallycopilot.motor.ruta.PerfilRitmo
import app.trombito.rallycopilot.motor.ruta.Polyline6
import app.trombito.rallycopilot.motor.ruta.RitmoVia
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.SentidoUnico
import app.trombito.rallycopilot.motor.vias.Via
import com.valhalla.valhalla.ErrorResponse
import com.valhalla.valhalla.ValhallaException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalCoroutinesApi::class)
class EnrutadorValhallaTest {
    @get:Rule val carpeta = TemporaryFolder()

    private val a = PuntoGeo(39.5696, 2.6502)
    private val b = PuntoGeo(39.7667, 2.7150)

    private class MotorFalso(
        val respuesta: (String) -> String,
    ) : MotorRutas {
        val peticiones = mutableListOf<String>()
        var cerrado = false

        override fun rutaJson(peticion: String): String {
            peticiones += peticion
            return respuesta(peticion)
        }

        override fun close() {
            cerrado = true
        }
    }

    private class FabricaFalsa(
        val respuesta: (String) -> String,
    ) : FabricaMotorRutas {
        val motores = mutableListOf<MotorFalso>()

        override fun crear(tar: File): MotorRutas = MotorFalso(respuesta).also { motores += it }
    }

    private fun rutaOk(medio: PuntoGeo = PuntoGeo(39.6, 2.66)): String {
        val shape = Polyline6.codificar(listOf(a, medio, b))
        return """{"trip":{"units":"kilometers","legs":[{"shape":"$shape","maneuvers":[
            {"type":1,"instruction":"Sal","street_names":["Ma-11"],"length":10.0,"time":600.0,
             "begin_shape_index":0,"end_shape_index":1},
            {"type":4,"instruction":"Llegas","length":0.0,"time":0.0,
             "begin_shape_index":2,"end_shape_index":2}]}]}}"""
    }

    private fun enrutador(
        tar: File,
        fabrica: FabricaMotorRutas,
    ) = EnrutadorValhalla(tar, fabrica, UnconfinedTestDispatcher(), System::nanoTime)

    private fun tarExistente(): File = carpeta.newFile("valhalla-mallorca.tar").also { it.writeText("x") }

    @Test
    fun `sin tar devuelve SinDatos y no abre el motor`() =
        runTest {
            val fabrica = FabricaFalsa { rutaOk() }
            val r = enrutador(File(carpeta.root, "no-existe.tar"), fabrica).ruta(a, b, PerfilRuta.MAS_RAPIDA)
            assertEquals(ResultadoRuta.SinDatos, r)
            assertTrue(fabrica.motores.isEmpty())
        }

    @Test
    fun `una ruta correcta se lee y se mide`() =
        runTest {
            val r = enrutador(tarExistente(), FabricaFalsa { rutaOk() }).ruta(a, b, PerfilRuta.SINUOSA)
            r as ResultadoRuta.Ok
            assertEquals(2, r.ruta.maniobras.size)
            assertEquals(10_000.0, r.ruta.longitudM, 0.001)
            assertTrue(r.calculoMs >= 0)
        }

    @Test
    fun `el motor se reutiliza entre peticiones`() =
        runTest {
            val fabrica = FabricaFalsa { rutaOk() }
            val e = enrutador(tarExistente(), fabrica)
            e.ruta(a, b, PerfilRuta.MAS_RAPIDA)
            e.ruta(b, a, PerfilRuta.MAS_RAPIDA)
            assertEquals(1, fabrica.motores.size)
            assertEquals(2, fabrica.motores[0].peticiones.size)
        }

    @Test
    fun `el rumbo de salida llega a todas las peticiones de Valhalla y sin rumbo no hay heading`() =
        runTest {
            val fabrica = FabricaFalsa { rutaOk() }
            val e = enrutador(tarExistente(), fabrica)

            e.rutaConParadas(a, emptyList(), b, PerfilRuta.SINUOSA, 80.0)
            val conRumbo = fabrica.motores[0].peticiones.toList()
            assertTrue(conRumbo.size > 1)
            assertTrue(conRumbo.all { "\"heading\":80" in it && "\"heading_tolerance\":45" in it })

            e.rutaConParadas(b, emptyList(), a, PerfilRuta.SINUOSA)
            val sinRumbo = fabrica.motores[0].peticiones.drop(conRumbo.size)
            assertTrue(sinRumbo.isNotEmpty())
            assertTrue(sinRumbo.none { "heading" in it })
        }

    @Test
    fun `si el tar cambia se cierra el motor viejo y se abre otro`() =
        runTest {
            val tar = tarExistente()
            val fabrica = FabricaFalsa { rutaOk() }
            val e = enrutador(tar, fabrica)
            e.ruta(a, b, PerfilRuta.MAS_RAPIDA)
            tar.setLastModified(tar.lastModified() + 10_000)
            e.ruta(a, b, PerfilRuta.MAS_RAPIDA)
            assertEquals(2, fabrica.motores.size)
            assertTrue(fabrica.motores[0].cerrado)
        }

    @Test
    fun `un error de Valhalla pasa a Error con su mensaje`() =
        runTest {
            val fabrica =
                FabricaFalsa { _ ->
                    throw ValhallaException.Internal(ErrorResponse(171, "No suitable edges"))
                }
            val r = enrutador(tarExistente(), fabrica).ruta(a, b, PerfilRuta.MAS_RAPIDA)
            r as ResultadoRuta.Error
            assertTrue(r.motivo, "No suitable edges" in r.motivo)
        }

    @Test
    fun `una respuesta ilegible pasa a Error`() =
        runTest {
            val r = enrutador(tarExistente(), FabricaFalsa { _ -> "no es json" }).ruta(a, b, PerfilRuta.MAS_RAPIDA)
            assertTrue(r is ResultadoRuta.Error)
        }

    @Test
    fun `si el motor no se puede abrir pasa a Error`() =
        runTest {
            val fabrica = FabricaMotorRutas { error("no se pudo crear el actor") }
            val r = enrutador(tarExistente(), fabrica).ruta(a, b, PerfilRuta.MAS_RAPIDA)
            r as ResultadoRuta.Error
            assertTrue(r.motivo, "no se pudo crear el actor" in r.motivo)
        }

    private fun respuestaConLongitud(km: Double): String {
        val shape = Polyline6.codificar(listOf(a, b))
        return """{"trip":{"units":"kilometers","legs":[{"shape":"$shape","maneuvers":[
            {"type":1,"instruction":"Sal","street_names":["Ma-11"],"length":$km,"time":600.0,
             "begin_shape_index":0,"end_shape_index":1},
            {"type":4,"instruction":"Llegas","length":0.0,"time":0.0,
             "begin_shape_index":1,"end_shape_index":1}]}]}}"""
    }

    private fun sinuosa(
        kmExcluida: Double?,
        kmNormal: Double,
    ): Pair<ResultadoRuta, FabricaFalsa> {
        val fabrica =
            FabricaFalsa { peticion ->
                if ("exclude_tunnels" in peticion) {
                    kmExcluida?.let(::respuestaConLongitud)
                        ?: throw ValhallaException.Internal(ErrorResponse(442, "No path could be found"))
                } else {
                    respuestaConLongitud(kmNormal)
                }
            }
        var resultado: ResultadoRuta = ResultadoRuta.SinDatos
        runTest { resultado = enrutador(tarExistente(), fabrica).calcularConTuneles(a, b, VarianteRuta.SINUOSA) }
        return resultado to fabrica
    }

    @Test
    fun `sinuosa con exclusion correcta y corta devuelve la excluida`() {
        val (r, fabrica) = sinuosa(kmExcluida = 30.0, kmNormal = 25.0)
        assertEquals(30_000.0, (r as ResultadoRuta.Ok).ruta.longitudM, 0.001)
        assertEquals(2, fabrica.motores[0].peticiones.size)
    }

    @Test
    fun `sinuosa con exclusion en el limite exacto devuelve la excluida`() {
        val (r, _) = sinuosa(kmExcluida = 40.0, kmNormal = 25.0)
        assertEquals(40_000.0, (r as ResultadoRuta.Ok).ruta.longitudM, 0.001)
    }

    @Test
    fun `sinuosa con exclusion sin ruta devuelve la normal`() {
        val (r, fabrica) = sinuosa(kmExcluida = null, kmNormal = 25.0)
        assertEquals(25_000.0, (r as ResultadoRuta.Ok).ruta.longitudM, 0.001)
        assertTrue("exclude_tunnels" in fabrica.motores[0].peticiones[0])
        assertTrue("exclude_tunnels" !in fabrica.motores[0].peticiones[1])
    }

    @Test
    fun `sinuosa con exclusion mas de 1,6 veces mayor devuelve la normal`() {
        val (r, _) = sinuosa(kmExcluida = 41.0, kmNormal = 25.0)
        assertEquals(25_000.0, (r as ResultadoRuta.Ok).ruta.longitudM, 0.001)
    }

    @Test
    fun `la mas rapida hace un solo calculo sin exclusion y sin medir curvas`() {
        val fabrica = FabricaFalsa { respuestaConLongitud(10.0) }
        runTest {
            val r = enrutador(tarExistente(), fabrica).ruta(a, b, PerfilRuta.MAS_RAPIDA) as ResultadoRuta.Ok
            assertNull(r.curvasM)
        }
        assertEquals(1, fabrica.motores[0].peticiones.size)
        assertTrue("exclude_tunnels" !in fabrica.motores[0].peticiones[0])
    }

    // --- Rápida / Equilibrada / Curvas: varias variantes de Valhalla y se elige por km de curvas -------------------

    /** Ruta de [serpentinaM] metros de serpiente (R ≈ 96 m) seguida de recta hasta sumar [totalM], hacia el norte. */
    private fun forma(
        serpentinaM: Double,
        totalM: Double = 4_000.0,
    ): List<PuntoGeo> {
        val grado = 1.0 / 111_194.9
        val gradoLon = grado / cos(Math.toRadians(a.lat))
        return (0..(totalM / 5.0).toInt()).map { i ->
            val y = i * 5.0
            PuntoGeo(a.lat + y * grado, a.lon + 150.0 * sin(minOf(y, serpentinaM) / 120.0) * gradoLon)
        }
    }

    private fun respuestaDe(
        puntos: List<PuntoGeo>,
        tiempoS: Double,
    ): String {
        val shape = Polyline6.codificar(puntos).replace("\\", "\\\\")
        val ultimo = puntos.lastIndex
        val km = (puntos.size - 1) * 5.0 / 1000.0
        return """{"trip":{"units":"kilometers","legs":[{"shape":"$shape","maneuvers":[
            {"type":1,"instruction":"Sal","length":$km,"time":$tiempoS,
             "begin_shape_index":0,"end_shape_index":$ultimo},
            {"type":4,"instruction":"Llegas","length":0.0,"time":0.0,
             "begin_shape_index":$ultimo,"end_shape_index":$ultimo}]}]}}"""
    }

    /** Rápida sin curvas (600 s); cada variante de Valhalla da una ruta con más serpiente y más lenta. */
    private fun fabricaDeVariantes() =
        FabricaFalsa { peticion ->
            when {
                "\"top_speed\":50" in peticion -> respuestaDe(forma(serpentinaM = 3_000.0), tiempoS = 1_300.0)
                "\"top_speed\":70" in peticion -> respuestaDe(forma(serpentinaM = 1_500.0), tiempoS = 800.0)
                "\"use_highways\":0.3" in peticion -> respuestaDe(forma(serpentinaM = 700.0), tiempoS = 650.0)
                else -> respuestaDe(forma(serpentinaM = 0.0), tiempoS = 600.0)
            }
        }

    @Test
    fun `curvas elige la mas revirada que no pase de 1,6 veces la rapida y equilibrada la de mejor relacion`() =
        runTest {
            val e = enrutador(tarExistente(), fabricaDeVariantes())
            val rapida = e.rutaMedida(a, emptyList(), b, PerfilRuta.MAS_RAPIDA) as ResultadoRuta.Ok
            val equilibrada = e.rutaMedida(a, emptyList(), b, PerfilRuta.EQUILIBRADA) as ResultadoRuta.Ok
            val curvas = e.rutaMedida(a, emptyList(), b, PerfilRuta.SINUOSA) as ResultadoRuta.Ok
            assertEquals(600.0, rapida.ruta.tiempoS, 0.0)
            assertEquals(650.0, equilibrada.ruta.tiempoS, 0.0) // 800 s pasa de 1,25 × 600 = 750 s
            assertEquals(800.0, curvas.ruta.tiempoS, 0.0) // 1300 s pasa de 1,6 × 600 = 960 s
            assertTrue(rapida.curvasM!! < 100.0)
            assertTrue("${equilibrada.curvasM}", equilibrada.curvasM!! > rapida.curvasM!! + 300.0)
            assertTrue("${curvas.curvasM}", curvas.curvasM!! > equilibrada.curvasM!! + 300.0)
        }

    private fun enrutadorConConocidas(conocidoSiTiempoS: Double) =
        EnrutadorValhalla(
            tarExistente(),
            fabricaDeVariantes(),
            UnconfinedTestDispatcher(),
            System::nanoTime,
            conocidas =
                object : ViasConocidas {
                    // El tiempo no viaja en los puntos: se reconoce cada ruta por su forma (serpiente → tiempo).
                    override suspend fun metrosConocidos(puntos: List<PuntoGeo>): Double {
                        val tiempos = mapOf(3_000.0 to 1_300.0, 1_500.0 to 800.0, 700.0 to 650.0, 0.0 to 600.0)
                        // La polilínea vuelve de Polyline6 redondeada: se elige la forma más parecida.
                        val tiempo =
                            tiempos.entries
                                .minBy { (serpentinaM, _) ->
                                    forma(serpentinaM).zip(puntos).sumOf { (x, y) -> kotlin.math.abs(x.lon - y.lon) }
                                }.value
                        return if (tiempo == conocidoSiTiempoS) 3_000.0 else 0.0
                    }
                },
        )

    @Test
    fun `rapida prefiere la conocida dentro del tope y curvas no cambia a una con menos curvas`() =
        runTest {
            val e = enrutadorConConocidas(conocidoSiTiempoS = 650.0)
            val curvas = e.rutaMedida(a, emptyList(), b, PerfilRuta.SINUOSA) as ResultadoRuta.Ok
            assertEquals(800.0, curvas.ruta.tiempoS, 0.0) // 650 es conocida pero tiene menos curvas que la de 800 s
            val rapida = e.rutaMedida(a, emptyList(), b, PerfilRuta.MAS_RAPIDA) as ResultadoRuta.Ok
            assertEquals(650.0, rapida.ruta.tiempoS, 0.0) // +8 %: dentro de +15 % y +8 min
        }

    @Test
    fun `una ruta conocida que pasa del tope de desvio no cambia la eleccion`() =
        runTest {
            val e = enrutadorConConocidas(conocidoSiTiempoS = 1_300.0)
            val curvas = e.rutaMedida(a, emptyList(), b, PerfilRuta.SINUOSA) as ResultadoRuta.Ok
            val equilibrada = e.rutaMedida(a, emptyList(), b, PerfilRuta.EQUILIBRADA) as ResultadoRuta.Ok
            assertEquals(800.0, curvas.ruta.tiempoS, 0.0)
            assertEquals(650.0, equilibrada.ruta.tiempoS, 0.0)
        }

    // --- Candidatas extra por vías conocidas (decisión de Joan, 2026-12-20) ---------------------------------------

    private val pasoConocido = PasoPorConocida(PuntoGeo(39.65, 2.70), 45.0, 3_000.0)

    /** La forma de la ruta que sale al forzar el paso por la vía conocida (serpiente de 190 m, 150 m de desvío). */
    private val formaConocida = forma(serpentinaM = 190.0)

    private fun fabricaConPasoConocido(tiempoConocidaS: Double) =
        FabricaFalsa { peticion ->
            if ("\"through\"" in peticion) {
                respuestaDe(formaConocida, tiempoS = tiempoConocidaS)
            } else {
                respuestaDe(forma(serpentinaM = 0.0), tiempoS = 600.0)
            }
        }

    /** Las vías conocidas son las de la ruta por el paso: la rápida normal no lleva ningún metro conocido. */
    private fun conocidasPorElPaso(pasos: List<PasoPorConocida> = listOf(pasoConocido)) =
        object : ViasConocidas {
            val consultas = mutableListOf<Int>()

            override suspend fun metrosConocidos(puntos: List<PuntoGeo>): Double {
                val distanciaA = { f: List<PuntoGeo> ->
                    f.zip(puntos).sumOf { (x, y) -> kotlin.math.abs(x.lon - y.lon) }
                }
                return if (distanciaA(formaConocida) < distanciaA(forma(serpentinaM = 0.0))) 3_000.0 else 0.0
            }

            override suspend fun pasosPorConocidas(rapida: List<PuntoGeo>): List<PasoPorConocida> {
                consultas += rapida.size
                return pasos
            }
        }

    @Test
    fun `una via conocida junto a la ruta genera una candidata forzada por ella con su rumbo y la rapida la elige`() =
        runTest {
            val fabrica = fabricaConPasoConocido(tiempoConocidaS = 640.0)
            val e =
                EnrutadorValhalla(
                    tarExistente(),
                    fabrica,
                    UnconfinedTestDispatcher(),
                    System::nanoTime,
                    conocidas = conocidasPorElPaso(),
                )

            val rapida = e.rutaMedida(a, emptyList(), b, PerfilRuta.MAS_RAPIDA) as ResultadoRuta.Ok

            assertEquals(640.0, rapida.ruta.tiempoS, 0.0)
            val forzada = fabrica.motores[0].peticiones.single { "\"through\"" in it }
            assertTrue(forzada, "\"heading\":45" in forzada)
        }

    @Test
    fun `una candidata por una via conocida que pasa del tope de desvio no se elige`() =
        runTest {
            // 760 s es un 26,7 % más que los 600 s de la rápida (tope +15 %), aunque toda su ruta sea conocida.
            val fabrica = fabricaConPasoConocido(tiempoConocidaS = 760.0)
            val e =
                EnrutadorValhalla(
                    tarExistente(),
                    fabrica,
                    UnconfinedTestDispatcher(),
                    System::nanoTime,
                    conocidas = conocidasPorElPaso(),
                )

            val rapida = e.rutaMedida(a, emptyList(), b, PerfilRuta.MAS_RAPIDA) as ResultadoRuta.Ok

            assertEquals(600.0, rapida.ruta.tiempoS, 0.0)
        }

    @Test
    fun `sin pasos por conocidas no se piden rutas extra y con paradas ni se preguntan`() =
        runTest {
            val tar = tarExistente()
            val sinPasos = fabricaConPasoConocido(tiempoConocidaS = 640.0)
            val conocidasSin = conocidasPorElPaso(pasos = emptyList())
            val e =
                EnrutadorValhalla(
                    tar,
                    sinPasos,
                    UnconfinedTestDispatcher(),
                    System::nanoTime,
                    conocidas = conocidasSin,
                )
            e.rutaMedida(a, emptyList(), b, PerfilRuta.MAS_RAPIDA)
            assertTrue(sinPasos.motores[0].peticiones.none { "\"through\"" in it })

            val conParadas = fabricaConPasoConocido(tiempoConocidaS = 640.0)
            val conocidas = conocidasPorElPaso()
            val e2 =
                EnrutadorValhalla(
                    tar,
                    conParadas,
                    UnconfinedTestDispatcher(),
                    System::nanoTime,
                    conocidas = conocidas,
                )
            e2.rutaConParadas(a, listOf(PuntoGeo(39.65, 2.69)), b, PerfilRuta.MAS_RAPIDA)
            assertTrue(conParadas.motores[0].peticiones.none { "\"through\"" in it })
            assertTrue(conocidas.consultas.isEmpty())
        }

    /** Ruta de [puntos] que dura [tiempoS] y va entera por la vía [via] (el ritmo de Joan se aprende por vía). */
    private fun respuestaPorVia(
        puntos: List<PuntoGeo>,
        tiempoS: Double,
        via: String,
    ): String {
        val shape = Polyline6.codificar(puntos).replace("\\", "\\\\")
        val ultimo = puntos.lastIndex
        val km = (puntos.size - 1) * 5.0 / 1000.0
        return """{"trip":{"units":"kilometers","legs":[{"shape":"$shape","maneuvers":[
            {"type":1,"instruction":"Sal","street_names":["$via"],"length":$km,"time":$tiempoS,
             "begin_shape_index":0,"end_shape_index":$ultimo},
            {"type":4,"instruction":"Llegas","length":0.0,"time":0.0,
             "begin_shape_index":$ultimo,"end_shape_index":$ultimo}]}]}}"""
    }

    /** Valhalla da por más rápida la Ma-11 (600 s) que la Ma-13 (650 s, la variante de pocas autovías). */
    private fun fabricaMa11Ma13() =
        FabricaFalsa { peticion ->
            if ("\"use_highways\":0.3" in peticion) {
                respuestaPorVia(forma(serpentinaM = 700.0), tiempoS = 650.0, via = "Ma-13")
            } else {
                respuestaPorVia(forma(serpentinaM = 0.0), tiempoS = 600.0, via = "Ma-11")
            }
        }

    private fun enrutadorConRitmo(perfil: PerfilRitmo?) =
        EnrutadorValhalla(
            tarExistente(),
            fabricaMa11Ma13(),
            UnconfinedTestDispatcher(),
            System::nanoTime,
            conocidas =
                object : ViasConocidas {
                    override suspend fun metrosConocidos(puntos: List<PuntoGeo>): Double = 0.0
                },
            perfilRitmo =
                perfil?.let { aprendido ->
                    object : ProveedorPerfilRitmo {
                        override suspend fun perfil(): PerfilRitmo = aprendido
                    }
                } ?: SinPerfilRitmo,
        )

    @Test
    fun `rapida elige por el tiempo personal de Joan y no por el de Valhalla`() =
        runTest {
            // Joan rueda la Ma-13 a 30 km/h de media (Valhalla da unos 22): 650 s de Valhalla son para él unos 480 s,
            // y la Ma-11, sin histórico, 600 × 1,12 = 672 s.
            val perfil = PerfilRitmo(vias = mapOf(IdVia("Ma-13") to RitmoVia(30.0, pasadas = 5, km = 20.0)))
            val e = enrutadorConRitmo(perfil)
            val suya = e.rutaMedida(a, emptyList(), b, PerfilRuta.MAS_RAPIDA) as ResultadoRuta.Ok
            assertEquals(650.0, suya.ruta.tiempoS, 0.0)
            assertEquals(
                "Ma-13",
                suya.ruta.maniobras
                    .first()
                    .vias
                    .first(),
            )
        }

    @Test
    fun `sin ritmo aprendido rapida sigue siendo la de Valhalla`() =
        runTest {
            val rapida =
                enrutadorConRitmo(null).rutaMedida(a, emptyList(), b, PerfilRuta.MAS_RAPIDA) as ResultadoRuta.Ok
            assertEquals(600.0, rapida.ruta.tiempoS, 0.0)
        }

    /** Una incidencia de [tipo] sobre la Ma-11 (la recta de 4 km), a 3 km de la salida; la Ma-13 pasa a unos 67 m. */
    private fun enrutadorConIncidenciaEnMa11(
        tipo: TipoIncidencia,
        registro: RegistroDiagnostico = RegistroDiagnostico.Nulo,
    ): EnrutadorValhalla {
        val grado = 1.0 / 111_194.9
        val incidente =
            Incidencia("i", tipo, listOf(PuntoGeo(a.lat + 3_000.0 * grado, a.lon)), "Ma-11", "x", null, null, null)
        val valorador =
            ValoradorRuta(SinParadasRuta, ProveedorIncidenciasRuta { listOf(incidente) }) {
                Instant.parse("2026-12-10T10:00:00Z")
            }
        return EnrutadorValhalla(
            tarExistente(),
            fabricaMa11Ma13(),
            UnconfinedTestDispatcher(),
            System::nanoTime,
            valorador = valorador,
            registro = registro,
        )
    }

    @Test
    fun `una retencion en la ruta mas rapida hace que rapida elija la alternativa sin historial`() =
        runTest {
            // Sin incidencia gana la Ma-11 (600 s); con 5 min de retención, la Ma-13 (650 s) sale mejor.
            val e = enrutadorConIncidenciaEnMa11(TipoIncidencia.RETENCION)
            val elegida = e.rutaMedida(a, emptyList(), b, PerfilRuta.MAS_RAPIDA) as ResultadoRuta.Ok
            assertEquals(
                "Ma-13",
                elegida.ruta.maniobras
                    .first()
                    .vias
                    .first(),
            )
        }

    @Test
    fun `una carretera cortada en la ruta mas rapida se descarta y queda en el registro`() =
        runTest {
            val lineas = mutableListOf<String>()
            val registro =
                object : RegistroDiagnostico {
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
            val e = enrutadorConIncidenciaEnMa11(TipoIncidencia.CORTE, registro)
            val elegida = e.rutaMedida(a, emptyList(), b, PerfilRuta.MAS_RAPIDA) as ResultadoRuta.Ok
            assertEquals(
                "Ma-13",
                elegida.ruta.maniobras
                    .first()
                    .vias
                    .first(),
            )
            val linea = lineas.single { it.startsWith("eleccion ") }
            assertTrue(linea, linea.startsWith("eleccion candidatas=2 elegida=1 perfil=MAS_RAPIDA personal_s=728"))
            assertTrue(linea, linea.endsWith("incidencias_s=0"))
        }

    @Test
    fun `los tres perfiles de una peticion comparten las variantes y cada una se pide una sola vez`() =
        runTest {
            val fabrica = fabricaDeVariantes()
            val e = enrutador(tarExistente(), fabrica)
            PerfilRuta.entries.forEach { e.rutaMedida(a, emptyList(), b, it) }
            // rápida + autovías 0,3 + sinuosa con y sin túneles + muy sinuosa
            assertEquals(5, fabrica.motores[0].peticiones.size)
            assertEquals(1, fabrica.motores.size)
        }

    @Test
    fun `si todas las variantes dan la misma ruta los tres perfiles devuelven la misma`() =
        runTest {
            val unica = respuestaDe(forma(serpentinaM = 700.0), tiempoS = 600.0)
            val fabrica = FabricaFalsa { unica }
            val e = enrutador(tarExistente(), fabrica)
            val rutas =
                PerfilRuta.entries.map {
                    val r = e.rutaMedida(a, emptyList(), b, it)
                    assertTrue("$it $r", r is ResultadoRuta.Ok)
                    r as ResultadoRuta.Ok
                }
            assertEquals(1, rutas.map { it.ruta }.toSet().size)
            assertEquals(1, rutas.map { it.curvasM }.toSet().size)
            assertEquals(5, fabrica.motores[0].peticiones.size)
        }

    @Test
    fun `la rapida medida lleva curvas y no calcula las otras variantes`() =
        runTest {
            val fabrica = fabricaDeVariantes()
            val e = enrutador(tarExistente(), fabrica)
            val r = e.rutaMedida(a, emptyList(), b, PerfilRuta.MAS_RAPIDA) as ResultadoRuta.Ok
            assertNotNull(r.curvasM)
            assertEquals(1, fabrica.motores[0].peticiones.size)
        }

    @Test
    fun `una peticion nueva recalcula las candidatas`() =
        runTest {
            val fabrica = fabricaDeVariantes()
            val e = enrutador(tarExistente(), fabrica)
            e.rutaMedida(a, emptyList(), b, PerfilRuta.SINUOSA)
            e.rutaMedida(b, emptyList(), a, PerfilRuta.SINUOSA)
            assertEquals(10, fabrica.motores[0].peticiones.size)
        }

    @Test
    fun `sin la rapida curvas y equilibrada devuelven su resultado`() =
        runTest {
            val e = enrutador(File(carpeta.root, "no-existe.tar"), FabricaFalsa { rutaOk() })
            assertEquals(ResultadoRuta.SinDatos, e.rutaMedida(a, emptyList(), b, PerfilRuta.SINUOSA))
            assertEquals(ResultadoRuta.SinDatos, e.rutaMedida(a, emptyList(), b, PerfilRuta.EQUILIBRADA))
        }

    @Test
    fun `si una variante falla se elige entre las que salieron`() =
        runTest {
            val fabrica =
                FabricaFalsa { peticion ->
                    if ("\"top_speed\"" in peticion) {
                        throw ValhallaException.Internal(ErrorResponse(442, "No path could be found"))
                    }
                    respuestaDe(forma(serpentinaM = if ("use_highways" in peticion) 700.0 else 0.0), tiempoS = 650.0)
                }
            val e = enrutador(tarExistente(), fabrica)
            val curvas = e.rutaMedida(a, emptyList(), b, PerfilRuta.SINUOSA) as ResultadoRuta.Ok
            assertTrue(curvas.curvasM!! > 300.0)
        }

    @Test
    fun `con una parada pide tres locations y la ruta marca la parada entre las dos legs`() {
        val medio = PuntoGeo(39.65, 2.68)
        val tramoA = Polyline6.codificar(listOf(a, medio))
        val tramoB = Polyline6.codificar(listOf(medio, b))
        val respuesta =
            """{"trip":{"units":"kilometers","legs":[
            {"shape":"$tramoA","maneuvers":[
              {"type":1,"instruction":"Sal","length":5.0,"time":300.0,"begin_shape_index":0,"end_shape_index":1},
              {"type":4,"instruction":"Parada","length":0.0,"time":0.0,"begin_shape_index":1,"end_shape_index":1}]},
            {"shape":"$tramoB","maneuvers":[
              {"type":1,"instruction":"Sal","length":5.0,"time":300.0,"begin_shape_index":0,"end_shape_index":1},
              {"type":4,"instruction":"Llegas","length":0.0,"time":0.0,
               "begin_shape_index":1,"end_shape_index":1}]}]}}"""
        val fabrica = FabricaFalsa { respuesta }
        runTest {
            val e = enrutador(tarExistente(), fabrica)
            val r = e.rutaConParadas(a, listOf(medio), b, PerfilRuta.MAS_RAPIDA)
            r as ResultadoRuta.Ok
            assertEquals(listOf(1), r.ruta.indicesParadas)
            assertEquals(3, r.ruta.puntos.size)
            assertEquals(10_000.0, r.ruta.longitudM, 0.001)
        }
        assertEquals(3, Regex("\"lat\"").findAll(fabrica.motores[0].peticiones[0]).count())
    }

    // --- Número de salida de las rotondas: Valhalla 3.9.1 da siempre 2, se cuenta sobre el grafo local -------------

    private fun enPlano(
        este: Double,
        norte: Double,
    ) = PuntoGeo(39.6 + norte / 111_194.9, 2.9 + este / (111_194.9 * Math.cos(Math.toRadians(39.6))))

    private fun nodoAnillo(k: Int) =
        enPlano(
            30 * Math.cos(Math.toRadians(45.0 * k)),
            30 * Math.sin(Math.toRadians(45.0 * k)),
        )

    private fun lejosAnillo(k: Int) =
        enPlano(
            100 * Math.cos(Math.toRadians(45.0 * k)),
            100 * Math.sin(Math.toRadians(45.0 * k)),
        )

    private fun viaSintetica(
        id: Long,
        junction: String?,
        puntos: List<PuntoGeo>,
    ) = Via(id, "tertiary", null, null, null, SentidoUnico.NO, null, null, puntos, junction = junction)

    private val viasConRotonda =
        listOf(viaSintetica(100, "roundabout", (0..8).map { nodoAnillo(it % 8) })) +
            listOf(6, 0, 2, 4).map { viaSintetica(200L + it, null, listOf(nodoAnillo(it), lejosAnillo(it))) }

    private fun fuenteVias(vias: List<Via>?) =
        object : FuenteVias {
            override suspend fun datos() = vias?.let { DatosVias(it, IndiceVias(it)) }
        }

    /** Ruta que entra por el sur y sale por el nodo [salida]; Valhalla dice siempre `roundabout_exit_count` 2. */
    private fun rutaRotonda(salida: Int): String {
        val shape = Polyline6.codificar(listOf(lejosAnillo(6), nodoAnillo(6), nodoAnillo(salida), lejosAnillo(salida)))
        return """{"trip":{"units":"kilometers","legs":[{"shape":"$shape","maneuvers":[
            {"type":26,"instruction":"Entra en la rotonda.","length":0.05,"time":5.0,
             "begin_shape_index":1,"end_shape_index":2,"roundabout_exit_count":2},
            {"type":27,"instruction":"Sal de la rotonda por Ma-11.","street_names":["Ma-11"],"length":0.07,"time":6.0,
             "begin_shape_index":2,"end_shape_index":3},
            {"type":4,"instruction":"Llegas","length":0.0,"time":0.0,"begin_shape_index":3,"end_shape_index":3}]}]}}"""
    }

    private fun enrutadorConVias(
        salida: Int,
        vias: List<Via>?,
    ) = EnrutadorValhalla(
        File(carpeta.root, "valhalla-mallorca.tar").also { if (!it.exists()) it.writeText("x") },
        FabricaFalsa { rutaRotonda(salida) },
        UnconfinedTestDispatcher(),
        System::nanoTime,
        vias = fuenteVias(vias),
    )

    @Test
    fun `la tercera salida se canta tercera aunque Valhalla diga siempre dos`() =
        runTest {
            val esperadas = mapOf(0 to "primera", 2 to "segunda", 4 to "tercera", 6 to "cuarta")
            esperadas.forEach { (salida, ordinal) ->
                val r = enrutadorConVias(salida, viasConRotonda).ruta(a, b, PerfilRuta.MAS_RAPIDA) as ResultadoRuta.Ok
                assertEquals("rotonda, $ordinal salida, Ma-11", FrasesManiobra.frase(r.ruta.maniobras[0]))
            }
        }

    @Test
    fun `sin vias o sin anillo la rotonda se canta sin ordinal y no con el de Valhalla`() =
        runTest {
            val sinVias = enrutadorConVias(4, null).ruta(a, b, PerfilRuta.MAS_RAPIDA) as ResultadoRuta.Ok
            assertEquals("en la rotonda, sal hacia Ma-11", FrasesManiobra.frase(sinVias.ruta.maniobras[0]))
            val otras = listOf(viaSintetica(1, null, listOf(enPlano(0.0, 0.0), enPlano(500.0, 0.0))))
            val sinAnillo = enrutadorConVias(4, otras).ruta(a, b, PerfilRuta.MAS_RAPIDA) as ResultadoRuta.Ok
            assertEquals("en la rotonda, sal hacia Ma-11", FrasesManiobra.frase(sinAnillo.ruta.maniobras[0]))
        }

    /** Con varias regiones, `datos()` (todas en RAM) agotó el heap de 256 MB al calcular una ruta con rotonda. */
    private fun fuenteVariasRegiones(
        vias: List<Via>,
        alPedirTodo: () -> Unit,
        alPedirRuta: (Double) -> Unit = {},
    ) = object : FuenteVias {
        override suspend fun datos(): DatosVias? {
            alPedirTodo()
            return DatosVias(vias, IndiceVias(vias))
        }

        override fun variasRegiones() = true

        override suspend fun datosRuta(
            puntos: List<PuntoGeo>,
            margenM: Double,
        ): DatosVias? {
            alPedirRuta(margenM)
            return DatosVias(vias, IndiceVias(vias))
        }
    }

    @Test
    fun `con varias regiones la rotonda se numera con las vias de la ruta y no con todas las regiones en RAM`() =
        runTest {
            var todas = 0
            var margen = 0.0
            val enrutador =
                EnrutadorValhalla(
                    File(carpeta.root, "valhalla-mallorca.tar").also { if (!it.exists()) it.writeText("x") },
                    FabricaFalsa { rutaRotonda(4) },
                    UnconfinedTestDispatcher(),
                    System::nanoTime,
                    vias = fuenteVariasRegiones(viasConRotonda, { todas++ }, { margen = it }),
                )
            val r = enrutador.ruta(a, b, PerfilRuta.MAS_RAPIDA) as ResultadoRuta.Ok
            assertEquals("rotonda, tercera salida, Ma-11", FrasesManiobra.frase(r.ruta.maniobras[0]))
            assertEquals("no debe cargar todas las regiones (datos())", 0, todas)
            assertTrue("pide solo el pasillo de la ruta", margen > 0.0)
        }

    @Test
    fun `si faltara memoria para las vias la ruta sale igual y la rotonda sin ordinal`() =
        runTest {
            val sinMemoria =
                object : FuenteVias {
                    override suspend fun datos(): DatosVias? = throw OutOfMemoryError("prueba")
                }
            val enrutador =
                EnrutadorValhalla(
                    File(carpeta.root, "valhalla-mallorca.tar").also { if (!it.exists()) it.writeText("x") },
                    FabricaFalsa { rutaRotonda(4) },
                    UnconfinedTestDispatcher(),
                    System::nanoTime,
                    vias = sinMemoria,
                )
            val r = enrutador.ruta(a, b, PerfilRuta.MAS_RAPIDA) as ResultadoRuta.Ok
            assertEquals("en la rotonda, sal hacia Ma-11", FrasesManiobra.frase(r.ruta.maniobras[0]))
        }
}
