package app.trombito.rallycopilot.data.diagnostico

import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.tramos.ClaseCrono
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.ResultadoCrono
import app.trombito.rallycopilot.domain.tramos.TramoCronometrado
import app.trombito.rallycopilot.domain.ubicacion.PosicionEstimada
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ObservadorDiagnosticoTest {
    private val registro = RegistroEnMemoria()
    private val destino = Destino("Sóller", PuntoGeo(39.7, 2.7))
    private val ruta = Ruta(listOf(PuntoGeo(39.6, 2.6), PuntoGeo(39.7, 2.7)), emptyList(), 12_340.0, 900.0)

    private fun guiando(
        r: Ruta = ruta,
        recalculando: Boolean = false,
    ) = EstadoNavegacion.Guiando(destino, PerfilRuta.SINUOSA, r, null, recalculando)

    private fun observador(
        estado: MutableStateFlow<EstadoNavegacion>,
        crono: MutableStateFlow<CronoEnCurso?>,
        alcance: TestScope,
        ajustesVoz: suspend () -> AjustesConduccion? = { null },
    ) = ObservadorDiagnostico(
        fuentes =
            FuentesDiagnostico(
                estado = estado,
                crono = crono,
                posiciones = { emptyFlow<PosicionEstimada>() },
                ajustesVoz = ajustesVoz,
            ),
        registro = registro,
        alcance = alcance,
        relojMonotonicoMs = { 0L },
    )

    @Test
    fun `anota inicio ruta recalculo llegada y fin sin coordenadas`() {
        val alcance = TestScope(UnconfinedTestDispatcher())
        val estado = MutableStateFlow<EstadoNavegacion>(EstadoNavegacion.Inactiva)
        observador(estado, MutableStateFlow(null), alcance).iniciar()
        estado.value = guiando()
        estado.value = guiando(recalculando = true)
        estado.value = guiando(r = ruta.copy(longitudM = 9_000.0))
        estado.value = EstadoNavegacion.Llegada(destino)
        estado.value = EstadoNavegacion.Inactiva
        val texto = registro.lineas.joinToString("\n")
        assertTrue(texto, "navegacion inicio modo=guiado perfil=SINUOSA" in texto)
        assertTrue(texto, "ruta calculada km=12.34 maniobras=" in texto)
        assertTrue(texto, "navegacion maniobra_siguiente ninguna" in texto)
        assertTrue(texto, "recalculo iniciado" in texto)
        assertTrue(texto, "ruta recalculada km=9.00" in texto)
        assertTrue(texto, "navegacion llegada" in texto)
        assertTrue("el nombre del destino no se registra: $texto", "Sóller" !in texto)
        assertTrue(texto, "navegacion fin modo=llegada" in texto)
        assertTrue(registro.lineas.none { FiltroRegistro.sospechosa(it) })
        alcance.cancel()
    }

    @Test
    fun `el motivo de un error de ruta se anota sin coordenadas`() {
        val alcance = TestScope(UnconfinedTestDispatcher())
        val estado = MutableStateFlow<EstadoNavegacion>(EstadoNavegacion.Inactiva)
        observador(estado, MutableStateFlow(null), alcance).iniciar()
        estado.value = EstadoNavegacion.Error("No hay ruta desde 39.571234,2.650987 hasta -3.703790,40.416775")
        val texto = registro.lineas.joinToString("\n")
        assertTrue(texto, "navegacion error motivo=" in texto)
        assertTrue(texto, "39.571234" !in texto && "2.650987" !in texto && "40.416775" !in texto)
        alcance.cancel()
    }

    @Test
    fun `al iniciar anota los canales de voz activos y el silencio voluntario`() {
        val alcance = TestScope(UnconfinedTestDispatcher())
        val estado = MutableStateFlow<EstadoNavegacion>(EstadoNavegacion.Inactiva)
        var ajustes = AjustesConduccion(modoCopiloto = ModoCopiloto.SOLO_NOTAS, avisarResaltos = false)
        observador(estado, MutableStateFlow(null), alcance) { ajustes }.iniciar()
        estado.value = guiando()
        val texto = registro.lineas.joinToString("\n")
        assertTrue(texto, "navegacion voz canales=NOTAS silencio=false" in texto)
        assertTrue(texto, "avisos_apagados=puentes,resaltos" in texto)
        estado.value = EstadoNavegacion.Inactiva
        ajustes = AjustesConduccion(modoCopiloto = ModoCopiloto.SILENCIO)
        estado.value = EstadoNavegacion.Libre(0L, 0.0)
        assertTrue(registro.lineas.any { "navegacion voz canales=ninguno silencio=true" in it })
        assertTrue(registro.lineas.none { FiltroRegistro.sospechosa(it) })
        alcance.cancel()
    }

    @Test
    fun `anota el tramo completado con tiempo y delta`() =
        runTest {
            val alcance = TestScope(UnconfinedTestDispatcher(testScheduler))
            val crono = MutableStateFlow<CronoEnCurso?>(null)
            observador(MutableStateFlow(EstadoNavegacion.Inactiva), crono, alcance).iniciar()
            val tramo =
                TramoCronometrado("t1", null, 5_000.0, 5_000.0, emptyList(), emptyList(), ClaseCrono.VIAJE)
            crono.value = CronoEnCurso(tramo, 1_000, 0)
            crono.value =
                CronoEnCurso(tramo, 200_000, 0, resultado = ResultadoCrono(200_000, -1_500, true, 201_500))
            assertTrue(registro.lineas.any { "tramo iniciado id=t1 tipo=viaje largo_m=5000" in it })
            assertEquals(
                1,
                registro.lineas.count {
                    "tramo completado id=t1 tipo=viaje largo_m=5000 tiempo_ms=200000 delta_ms=-1500" in it
                },
            )
            // Ninguna línea del cronómetro debe caer en el filtro de coordenadas (con `longitud_m=` caía y se perdía).
            assertTrue(registro.lineas.joinToString("\n"), registro.lineas.none { FiltroRegistro.sospechosa(it) })
            alcance.cancel()
        }

    @Test
    fun `la seccion de una ruta anota su id y su tipo al iniciar y al completar`() =
        runTest {
            val alcance = TestScope(UnconfinedTestDispatcher(testScheduler))
            val crono = MutableStateFlow<CronoEnCurso?>(null)
            observador(MutableStateFlow(EstadoNavegacion.Inactiva), crono, alcance).iniciar()
            val seccion =
                TramoCronometrado("ruta-9", null, 8_000.0, 8_000.0, emptyList(), emptyList(), ClaseCrono.SECCION)
            crono.value = CronoEnCurso(seccion, 1_000, 0)
            crono.value =
                CronoEnCurso(seccion, 600_000, 0, resultado = ResultadoCrono(600_000, null, false, null))
            assertTrue(registro.lineas.any { "tramo iniciado id=ruta-9 tipo=seccion largo_m=8000" in it })
            val completado = "tramo completado id=ruta-9 tipo=seccion largo_m=8000 tiempo_ms=600000"
            assertTrue(registro.lineas.any { completado in it })
            assertTrue(registro.lineas.none { "sin nombre" in it })
            alcance.cancel()
        }

    @Test
    fun `no anota dos veces el tramo completado cuando solo llegan los ids de la pasada guardada`() =
        runTest {
            val alcance = TestScope(UnconfinedTestDispatcher(testScheduler))
            val crono = MutableStateFlow<CronoEnCurso?>(null)
            observador(MutableStateFlow(EstadoNavegacion.Inactiva), crono, alcance).iniciar()
            val tramo = TramoCronometrado("t1", null, 5_000.0, 5_000.0, emptyList(), emptyList(), ClaseCrono.VIA)
            val meta = ResultadoCrono(200_000, -1_500, true, 201_500)
            crono.value = CronoEnCurso(tramo, 1_000, 0)
            crono.value = CronoEnCurso(tramo, 200_000, 0, resultado = meta)
            crono.value = CronoEnCurso(tramo, 200_000, 5, resultado = meta.copy(tramoId = "t1", pasadaId = 7L))
            assertEquals(1, registro.lineas.count { "tramo completado id=t1 tipo=via" in it })
            alcance.cancel()
        }
}
