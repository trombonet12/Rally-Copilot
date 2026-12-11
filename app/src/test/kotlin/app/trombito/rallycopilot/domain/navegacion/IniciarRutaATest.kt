package app.trombito.rallycopilot.domain.navegacion

import app.trombito.rallycopilot.data.escucha.UbicacionFalsa
import app.trombito.rallycopilot.domain.ritmo.ProveedorPerfilRitmo
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ProveedorParadasRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.domain.ruta.ValoracionRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.ParadaEnRuta
import app.trombito.rallycopilot.motor.ruta.PerfilRitmo
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.motor.ruta.TipoParada
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import app.trombito.rallycopilot.ui.navegacion.FalsoControlNavegacion
import app.trombito.rallycopilot.ui.navegacion.FalsoEnrutador
import app.trombito.rallycopilot.ui.navegacion.PALMA
import app.trombito.rallycopilot.ui.navegacion.SOLLER
import app.trombito.rallycopilot.ui.navegacion.rutaDePrueba
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** «Ir a un destino» sin vista previa (lo que usan las órdenes de voz). */
class IniciarRutaATest {
    private val control = FalsoControlNavegacion().also { it.publicar(EstadoNavegacion.Libre(0L, 0.0)) }
    private val enrutador = FalsoEnrutador()
    private val ubicacion = UbicacionFalsa()
    private val iniciar = IniciarRutaA(control, enrutador, ubicacion)
    private val destino = Destino("Sóller", SOLLER)

    private fun ok(tiempoS: Double = 1_500.0) =
        ResultadoRuta.Ok(rutaDePrueba(longitudM = 18_000.0, tiempoS = tiempoS), 5L)

    @Test
    fun `en modo libre calcula la mas rapida desde la posicion y empieza el guiado`() =
        runBlocking {
            enrutador.respuestas[PerfilRuta.MAS_RAPIDA] = ok()

            val resultado = iniciar(destino)

            // Sin histórico: Valhalla × 1,12.
            assertEquals(ResultadoInicioRuta.Iniciada(1_500.0 * 1.12, 18_000.0), resultado)
            assertEquals(listOf(Triple(PuntoGeo(39.7, 2.9), SOLLER, PerfilRuta.MAS_RAPIDA)), enrutador.peticiones)
            assertEquals(destino, control.empezadas.single().first)
            assertEquals(PerfilRuta.MAS_RAPIDA, control.empezadas.single().second)
            assertTrue(control.ordenes.isEmpty())
        }

    @Test
    fun `en marcha pasa el rumbo al enrutador y parado no`() =
        runBlocking {
            val rumbos = mutableListOf<Double?>()
            val registrador =
                object : Enrutador {
                    override suspend fun ruta(
                        origen: PuntoGeo,
                        destino: PuntoGeo,
                        perfil: PerfilRuta,
                    ): ResultadoRuta = ok()

                    override suspend fun rutaConParadas(
                        origen: PuntoGeo,
                        paradas: List<PuntoGeo>,
                        destino: PuntoGeo,
                        perfil: PerfilRuta,
                        rumboOrigenGrados: Double?,
                    ): ResultadoRuta {
                        rumbos += rumboOrigenGrados
                        return ok()
                    }
                }

            // UbicacionFalsa por defecto: 15 m/s con rumbo 90.
            IniciarRutaA(control, registrador, ubicacion)(destino)
            ubicacion.fijacion = Fijacion(PuntoGeo(39.7, 2.9), 1L, 0.5, 90.0, 5.0)
            IniciarRutaA(control, registrador, ubicacion)(destino)

            assertEquals(listOf(90.0, null), rumbos)
        }

    @Test
    fun `el tiempo que devuelve es el estimado con el perfil de ritmo, no el de Valhalla`() =
        runBlocking {
            val perfil =
                object : ProveedorPerfilRitmo {
                    override suspend fun perfil() = PerfilRitmo(factorPersonal = 1.3)
                }
            enrutador.respuestas[PerfilRuta.MAS_RAPIDA] = ok()

            val resultado = IniciarRutaA(control, enrutador, ubicacion, perfil)(destino)

            assertEquals(ResultadoInicioRuta.Iniciada(1_500.0 * 1.3, 18_000.0), resultado)
        }

    @Test
    fun `el tiempo que devuelve suma la espera de los semaforos y stops de la ruta`() =
        runBlocking {
            val paradas =
                object : ProveedorParadasRuta {
                    override suspend fun paradas(ruta: Ruta) =
                        listOf(ParadaEnRuta(500.0, TipoParada.SEMAFORO), ParadaEnRuta(900.0, TipoParada.STOP))
                }
            enrutador.respuestas[PerfilRuta.MAS_RAPIDA] = ok()

            val resultado = IniciarRutaA(control, enrutador, ubicacion, paradasRuta = paradas)(destino)

            // Valhalla × 1,12 más (18 + 8) s de paradas por el mismo factor.
            val iniciada = resultado as ResultadoInicioRuta.Iniciada
            assertEquals((1_500.0 + 26.0) * 1.12, iniciada.tiempoS, 1e-6)
            assertEquals(18_000.0, iniciada.distanciaM, 0.0)
        }

    @Test
    fun `con valoracion el tiempo es el de la valoracion, no el de ritmo mas paradas`() =
        runBlocking {
            val perfil =
                object : ProveedorPerfilRitmo {
                    override suspend fun perfil() = PerfilRitmo(factorPersonal = 1.3)
                }
            val paradas =
                object : ProveedorParadasRuta {
                    override suspend fun paradas(ruta: Ruta) = listOf(ParadaEnRuta(500.0, TipoParada.SEMAFORO))
                }
            val recibidos = mutableListOf<Pair<Ruta, PerfilRitmo>>()
            val valoracion =
                ValoracionRuta { ruta, ritmo ->
                    recibidos += ruta to ritmo
                    2_222.0
                }
            val respuesta = ok()
            enrutador.respuestas[PerfilRuta.MAS_RAPIDA] = respuesta

            val resultado =
                IniciarRutaA(control, enrutador, ubicacion, perfil, paradas, valoracion)(destino)

            assertEquals(ResultadoInicioRuta.Iniciada(2_222.0, 18_000.0), resultado)
            // Recibe la ruta calculada y el perfil de ritmo de Joan: la misma cifra que la vista previa.
            assertEquals(listOf(respuesta.ruta to PerfilRitmo(factorPersonal = 1.3)), recibidos)
        }

    @Test
    fun `con valoracion y guiando tambien se usa su cifra al cambiar el destino`() =
        runBlocking {
            control.publicar(
                EstadoNavegacion.Guiando(
                    Destino("Palma", PALMA),
                    PerfilRuta.MAS_RAPIDA,
                    rutaDePrueba(),
                    progreso = null,
                    recalculando = false,
                ),
            )
            enrutador.respuestas[PerfilRuta.MAS_RAPIDA] = ok()

            val resultado =
                IniciarRutaA(control, enrutador, ubicacion, valoracion = ValoracionRuta { _, _ -> 1_800.0 })(destino)

            assertEquals(ResultadoInicioRuta.Iniciada(1_800.0, 18_000.0), resultado)
            assertEquals(listOf(OrdenParadas.CambiarDestino(destino)), control.ordenes)
        }

    @Test
    fun `sin valoracion se mantiene el calculo de ritmo mas paradas`() =
        runBlocking {
            enrutador.respuestas[PerfilRuta.MAS_RAPIDA] = ok()

            val resultado = IniciarRutaA(control, enrutador, ubicacion, valoracion = null)(destino)

            assertEquals(ResultadoInicioRuta.Iniciada(1_500.0 * 1.12, 18_000.0), resultado)
        }

    @Test
    fun `guiando cambia el destino conservando perfil y paradas`() =
        runBlocking {
            val parada = Destino("Inca", PuntoGeo(39.72, 2.91))
            control.publicar(
                EstadoNavegacion.Guiando(
                    Destino("Palma", PALMA),
                    PerfilRuta.SINUOSA,
                    rutaDePrueba(),
                    progreso = null,
                    recalculando = false,
                    paradas = listOf(parada),
                ),
            )
            enrutador.respuestas[PerfilRuta.SINUOSA] = ok(2_400.0)

            val resultado = iniciar(destino)

            assertEquals(ResultadoInicioRuta.Iniciada(2_400.0 * 1.12, 18_000.0), resultado)
            assertEquals(listOf(listOf(parada.punto)), enrutador.peticionesConParadas)
            assertEquals(listOf(OrdenParadas.CambiarDestino(destino)), control.ordenes)
            assertTrue(control.empezadas.isEmpty())
        }

    @Test
    fun `sin sesion de conduccion no hace nada`() =
        runBlocking {
            control.terminar()

            assertEquals(ResultadoInicioRuta.SinConduccion, iniciar(destino))
            assertTrue(enrutador.peticiones.isEmpty())
            assertTrue(control.empezadas.isEmpty())
        }

    @Test
    fun `sin posicion no calcula la ruta`() =
        runBlocking {
            ubicacion.fijacion = null

            assertEquals(ResultadoInicioRuta.SinPosicion, iniciar(destino))
            assertTrue(enrutador.peticiones.isEmpty())
        }

    @Test
    fun `sin datos de rutas o con error de calculo no empieza`() =
        runBlocking {
            assertEquals(ResultadoInicioRuta.SinDatos, iniciar(destino))

            enrutador.respuestas[PerfilRuta.MAS_RAPIDA] = ResultadoRuta.Error("sin camino")
            assertEquals(ResultadoInicioRuta.Error("sin camino"), iniciar(destino))
            assertTrue(control.empezadas.isEmpty())
        }
}
