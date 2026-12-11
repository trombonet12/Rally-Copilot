package app.trombito.rallycopilot.data.navegacion

import app.trombito.rallycopilot.data.ruta.ValoradorRuta
import app.trombito.rallycopilot.data.ruta.ViaPorDelante
import app.trombito.rallycopilot.domain.diagnostico.NivelRegistro
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.ruta.Enrutador
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ProveedorIncidenciasRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.domain.ruta.SinParadasRuta
import app.trombito.rallycopilot.motor.alertas.Incidencia
import app.trombito.rallycopilot.motor.alertas.TipoIncidencia
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.PerfilRitmo
import app.trombito.rallycopilot.motor.ruta.Ruta
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class EleccionRutaRecalculoTest {
    private val origen = PuntoGeo(39.60, 2.90)
    private val destino = Destino("Casa", PuntoGeo(39.65, 2.95))
    private val porDelante = PuntoGeo(39.61, 2.91)
    private val via1 = PuntoGeo(39.62, 2.92)
    private val via2 = PuntoGeo(39.63, 2.93)

    /** Una ruta sin maniobras que dura [tiempoS] (el tiempo personal es entonces tiempoS por el factor personal). */
    private fun ruta(
        tiempoS: Double,
        desvio: Double = 0.0,
    ) = Ruta(listOf(origen, PuntoGeo(39.65 + desvio, 2.95)), emptyList(), 5_000.0, tiempoS)

    private class EnrutadorFalso(
        val normal: ResultadoRuta,
        val porCamino: (List<PuntoGeo>) -> ResultadoRuta = { ResultadoRuta.Error("sin soporte") },
    ) : Enrutador {
        val paradasPedidas = mutableListOf<List<PuntoGeo>>()
        val caminosPedidos = mutableListOf<List<PuntoGeo>>()
        val rumbosPedidos = mutableListOf<Double?>()

        override suspend fun ruta(
            origen: PuntoGeo,
            destino: PuntoGeo,
            perfil: PerfilRuta,
        ): ResultadoRuta = normal

        override suspend fun rutaConParadas(
            origen: PuntoGeo,
            paradas: List<PuntoGeo>,
            destino: PuntoGeo,
            perfil: PerfilRuta,
            rumboOrigenGrados: Double?,
        ): ResultadoRuta {
            paradasPedidas += paradas
            rumbosPedidos += rumboOrigenGrados
            return normal
        }

        override suspend fun rutaPorCamino(
            origen: PuntoGeo,
            pasoPor: List<PuntoGeo>,
            destino: PuntoGeo,
            rumboOrigenGrados: Double?,
        ): ResultadoRuta {
            caminosPedidos += pasoPor
            return porCamino(pasoPor)
        }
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

    private fun peticion(
        rumbo: Double? = 90.0,
        paradas: List<Destino> = emptyList(),
        vias: List<PuntoGeo> = emptyList(),
    ) = PeticionRecalculo(origen, rumbo, destino, paradas, PerfilRuta.MAS_RAPIDA, vias, PerfilRitmo())

    private fun eleccion(
        enrutador: Enrutador,
        registro: RegistroDiagnostico = RegistroDiagnostico.Nulo,
        via: ViaPorDelante = ViaPorDelante { _, _, _ -> null },
        valorador: ValoradorRuta = ValoradorRuta.SOLO_RITMO,
    ) = EleccionRutaRecalculo(enrutador, via, registro, valorador)

    /** Un incidente de [tipo] sobre el final de la ruta de siempre (39,65 / 2,95), que la de la vía actual no toca. */
    private fun conIncidente(tipo: TipoIncidencia): ValoradorRuta {
        val incidente = Incidencia("i", tipo, listOf(PuntoGeo(39.65, 2.95)), "Ma-13", "x", null, null, null)
        return ValoradorRuta(SinParadasRuta, ProveedorIncidenciasRuta { listOf(incidente) }) {
            Instant.parse("2026-12-10T10:00:00Z")
        }
    }

    @Test
    fun `sin tu camino ni via por delante usa la ruta del perfil con el rumbo`() =
        runTest {
            val normal = ruta(600.0)
            val enrutador = EnrutadorFalso(ResultadoRuta.Ok(normal, 10))
            val elegida = eleccion(enrutador).elegir(peticion())
            assertEquals(normal, elegida)
            assertTrue(enrutador.caminosPedidos.isEmpty())
            assertEquals(listOf<Double?>(90.0), enrutador.rumbosPedidos)
        }

    @Test
    fun `conserva tu camino con los puntos de paso que quedan`() =
        runTest {
            val habitual = ruta(700.0, desvio = 0.01)
            val enrutador =
                EnrutadorFalso(ResultadoRuta.Ok(ruta(600.0), 10)) { ResultadoRuta.Ok(habitual, 10) }
            val registro = RegistroFalso()
            val elegida = eleccion(enrutador, registro).elegir(peticion(rumbo = null, vias = listOf(via1, via2)))
            assertEquals(habitual, elegida)
            assertEquals(listOf(listOf(via1, via2)), enrutador.caminosPedidos)
            assertTrue(enrutador.paradasPedidas.isEmpty())
            assertEquals("navegacion recalculo elegida=habitual vias=2 candidatas=habitual", registro.lineas.first())
        }

    @Test
    fun `con paradas pendientes los puntos de tu camino no se usan`() =
        runTest {
            val normal = ruta(600.0)
            val enrutador = EnrutadorFalso(ResultadoRuta.Ok(normal, 10)) { ResultadoRuta.Ok(ruta(700.0), 10) }
            val parada = Destino("Parada", PuntoGeo(39.62, 2.93))
            val pedida = peticion(rumbo = null, paradas = listOf(parada), vias = listOf(via1))
            val elegida = eleccion(enrutador).elegir(pedida)
            assertEquals(normal, elegida)
            assertTrue(enrutador.caminosPedidos.isEmpty())
            assertEquals(listOf(listOf(parada.punto)), enrutador.paradasPedidas)
        }

    @Test
    fun `si tu camino falla cae a la ruta del perfil`() =
        runTest {
            val normal = ruta(600.0)
            val enrutador = EnrutadorFalso(ResultadoRuta.Ok(normal, 10)) { ResultadoRuta.Error("no path") }
            assertEquals(normal, eleccion(enrutador).elegir(peticion(rumbo = null, vias = listOf(via1))))
        }

    @Test
    fun `gana la ruta por la via actual si es mas rapida para Joan`() =
        runTest {
            val deSiempre = ruta(900.0)
            val porLaVia = ruta(700.0, desvio = 0.01)
            val enrutador = EnrutadorFalso(ResultadoRuta.Ok(deSiempre, 10)) { ResultadoRuta.Ok(porLaVia, 10) }
            val registro = RegistroFalso()
            val elegida = eleccion(enrutador, registro, { _, _, _ -> porDelante }).elegir(peticion())
            assertEquals(porLaVia, elegida)
            // La de la vía actual pasa por el punto de delante, solo por él.
            assertEquals(listOf(listOf(porDelante)), enrutador.caminosPedidos)
            val esperada = "navegacion recalculo elegida=via_actual vias=0 candidatas=via_actual,perfil"
            assertEquals(esperada, registro.lineas.first())
            // Cada parte del tiempo personal queda en el registro: 700 s de Valhalla por el factor 1,12 = 784.
            val partes = "personal_s=784 factor=1.12 paradas_s=0 incidencias_s=0"
            assertEquals("eleccion candidatas=2 elegida=via_actual $partes", registro.lineas.last())
        }

    @Test
    fun `gana la de siempre si es mas rapida que la de la via actual`() =
        runTest {
            val deSiempre = ruta(600.0)
            val enrutador =
                EnrutadorFalso(ResultadoRuta.Ok(deSiempre, 10)) { ResultadoRuta.Ok(ruta(900.0, desvio = 0.01), 10) }
            assertEquals(deSiempre, eleccion(enrutador, via = { _, _, _ -> porDelante }).elegir(peticion()))
        }

    @Test
    fun `a igualdad de tiempo gana la que sigue la via actual`() =
        runTest {
            val porLaVia = ruta(600.0, desvio = 0.01)
            val enrutador = EnrutadorFalso(ResultadoRuta.Ok(ruta(600.0), 10)) { ResultadoRuta.Ok(porLaVia, 10) }
            assertEquals(porLaVia, eleccion(enrutador, via = { _, _, _ -> porDelante }).elegir(peticion()))
        }

    @Test
    fun `la de siempre solo sustituye a la via actual si la gana por mas de un 2 por ciento`() =
        runTest {
            val porLaVia = ruta(600.0, desvio = 0.01)
            val via = ViaPorDelante { _, _, _ -> porDelante }
            val casiIgual = EnrutadorFalso(ResultadoRuta.Ok(ruta(590.0), 10)) { ResultadoRuta.Ok(porLaVia, 10) }
            // 590 s es un 1,7 % menos que 600: no compensa cambiar de ruta.
            assertEquals(porLaVia, eleccion(casiIgual, via = via).elegir(peticion()))
            val mejor = ruta(580.0)
            val claramente = EnrutadorFalso(ResultadoRuta.Ok(mejor, 10)) { ResultadoRuta.Ok(porLaVia, 10) }
            // 580 s es un 3,3 % menos: gana la de siempre.
            assertEquals(mejor, eleccion(claramente, via = via).elegir(peticion()))
        }

    @Test
    fun `tu camino y la via actual compiten por tiempo personal`() =
        runTest {
            val habitual = ruta(800.0, desvio = 0.02)
            val porLaVia = ruta(650.0, desvio = 0.01)
            val enrutador =
                EnrutadorFalso(ResultadoRuta.Ok(ruta(500.0), 10)) { pasoPor ->
                    ResultadoRuta.Ok(if (pasoPor == listOf(porDelante)) porLaVia else habitual, 10)
                }
            val elegida = eleccion(enrutador, via = { _, _, _ -> porDelante }).elegir(peticion(vias = listOf(via1)))
            assertEquals(porLaVia, elegida)
        }

    @Test
    fun `una retencion en la ruta de siempre hace ganar a la de la via actual aunque sea mas lenta`() =
        runTest {
            val deSiempre = ruta(600.0)
            val porLaVia = ruta(700.0, desvio = 0.01)
            val enrutador = EnrutadorFalso(ResultadoRuta.Ok(deSiempre, 10)) { ResultadoRuta.Ok(porLaVia, 10) }
            val registro = RegistroFalso()
            val valorador = conIncidente(TipoIncidencia.RETENCION)
            val elegida = eleccion(enrutador, registro, { _, _, _ -> porDelante }, valorador).elegir(peticion())
            assertEquals(porLaVia, elegida)
            // La de siempre habría hecho 672 s; el registro dice cuánto aporta la vía elegida (sin incidencias).
            assertTrue(registro.lineas.last().endsWith("incidencias_s=0"))
        }

    @Test
    fun `sin incidencias la de siempre mas rapida sigue ganando`() =
        runTest {
            val deSiempre = ruta(600.0)
            val enrutador =
                EnrutadorFalso(ResultadoRuta.Ok(deSiempre, 10)) { ResultadoRuta.Ok(ruta(700.0, desvio = 0.01), 10) }
            val elegida = eleccion(enrutador, via = { _, _, _ -> porDelante }).elegir(peticion())
            assertEquals(deSiempre, elegida)
        }

    @Test
    fun `una carretera cortada descarta la ruta aunque sea la mas rapida`() =
        runTest {
            val deSiempre = ruta(600.0)
            val porLaVia = ruta(900.0, desvio = 0.01)
            val enrutador = EnrutadorFalso(ResultadoRuta.Ok(deSiempre, 10)) { ResultadoRuta.Ok(porLaVia, 10) }
            val valorador = conIncidente(TipoIncidencia.CORTE)
            val via = ViaPorDelante { _, _, _ -> porDelante }
            val elegida = eleccion(enrutador, via = via, valorador = valorador).elegir(peticion())
            assertEquals(porLaVia, elegida)
        }

    @Test
    fun `si solo hay una ruta y esta cortada se devuelve igualmente`() =
        runTest {
            val deSiempre = ruta(600.0)
            val enrutador = EnrutadorFalso(ResultadoRuta.Ok(deSiempre, 10))
            val valorador = conIncidente(TipoIncidencia.CORTE)
            assertEquals(deSiempre, eleccion(enrutador, valorador = valorador).elegir(peticion()))
        }

    @Test
    fun `sin rumbo no se prueba la via actual`() =
        runTest {
            var preguntada = false
            val normal = ruta(600.0)
            val enrutador = EnrutadorFalso(ResultadoRuta.Ok(normal, 10))
            val via = ViaPorDelante { _, _, _ -> porDelante.also { preguntada = true } }
            val elegida = eleccion(enrutador, via = via).elegir(peticion(rumbo = null))
            assertEquals(normal, elegida)
            assertTrue(!preguntada)
        }

    @Test
    fun `un fallo leyendo las vias solo quita esa candidata y queda anotado`() =
        runTest {
            val normal = ruta(600.0)
            val registro = RegistroFalso()
            val via = ViaPorDelante { _, _, _ -> throw IOException("sin disco") }
            val elegida = eleccion(EnrutadorFalso(ResultadoRuta.Ok(normal, 10)), registro, via).elegir(peticion())
            assertEquals(normal, elegida)
            assertTrue(registro.lineas.any { it == "navegacion via actual error=IOException" })
        }

    @Test
    fun `si ninguna candidata da ruta devuelve null`() =
        runTest {
            val enrutador = EnrutadorFalso(ResultadoRuta.Error("sin datos")) { ResultadoRuta.Error("no path") }
            assertNull(eleccion(enrutador, via = { _, _, _ -> porDelante }).elegir(peticion(vias = listOf(via1))))
        }
}
