package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.diagnostico.NivelRegistro
import app.trombito.rallycopilot.domain.diagnostico.RegistroDiagnostico
import app.trombito.rallycopilot.domain.ruta.ProveedorTrazasHabituales
import app.trombito.rallycopilot.domain.vias.ProveedorExploracionVisual
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.ExploracionVisual
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.SentidoUnico
import app.trombito.rallycopilot.motor.vias.Via
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.cos

/** La máquina de estados de la animación «buscando camino»: cuándo se enseña, qué se enseña y cuándo se limpia. */
@OptIn(ExperimentalCoroutinesApi::class)
class ExploracionViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private var llamadas = 0
    private var ahoraMs = 0L

    // Sin vías instaladas: la animación se queda solo con las candidatas (que es lo que se comprueba aquí).
    private val sinVias =
        ProveedorExploracionVisual {
            llamadas++
            null
        }

    private val origen = PuntoGeo(39.60, 2.90)
    private val destino = PuntoGeo(39.70, 3.00)

    @Before
    fun preparar() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private val activada = MutableStateFlow(true)
    private var consultasDeTrazas = 0
    private val sinTrazas =
        ProveedorTrazasHabituales {
            consultasDeTrazas++
            emptyList()
        }

    private val registro = RegistroEnMemoria()

    private fun crear(exploraciones: ProveedorExploracionVisual = sinVias) =
        ExploracionViewModel(exploraciones, sinTrazas, activada, dispatcher, registro) { ahoraMs }

    private val metrosPorGradoLon = 111_194.9 * cos(Math.toRadians(39.6))

    private fun alEste(metros: Double) = PuntoGeo(39.60, 2.90 + metros / metrosPorGradoLon)

    /** Tres vias de 1 km seguidas hacia el este desde [origen]: una red conectada y util (se crea una vez). */
    private val redEste =
        ExploracionVisual(
            IndiceVias(
                (0..2).map { i ->
                    val desde = i * 1_000.0
                    val puntos = listOf(alEste(desde), alEste(desde + 500.0), alEste(desde + 1_000.0))
                    Via(i + 1L, "secondary", null, null, null, SentidoUnico.NO, "MA-1", null, puntos)
                },
            ),
        )
    private val conVias =
        ProveedorExploracionVisual {
            llamadas++
            redEste
        }

    /** La vista previa con sus rutas ya calculadas desde el origen de la red hacia su final (la animación). */
    private val rutaEste = listOf(alEste(0.0), alEste(1_000.0), alEste(2_000.0), alEste(2_900.0))
    private val candidatasEste =
        listOf(
            CandidataExploracion("MAS_RAPIDA", TipoCandidata.RAPIDA, rutaEste),
            CandidataExploracion("MAS_CURVAS", TipoCandidata.VARIANTE, rutaEste.toList()),
        )

    private fun conRutas(
        elegida: String? = "MAS_RAPIDA",
        destino: PuntoGeo = alEste(2_900.0),
        animable: Boolean = true,
    ) = SituacionBusqueda(
        origen = alEste(0.0),
        destino = destino,
        candidatas = candidatasEste,
        elegida = elegida,
        animable = animable,
    )

    private fun cargando() =
        SituacionBusqueda(calculando = true, origen = alEste(0.0), destino = alEste(2_900.0), animable = true)

    @Test
    fun `mientras se calcula la vista previa no hay animacion ni linea oculta`() =
        runTest(dispatcher) {
            val vm = crear(conVias)
            vm.alCambiar(cargando())
            runCurrent()
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
            assertEquals(0, llamadas)
        }

    @Test
    fun `al llegar las rutas la linea se oculta de inmediato y se prepara la exploracion`() =
        runTest(dispatcher) {
            val vm = crear(conVias)
            vm.alCambiar(conRutas())
            // Aún sin calcular la exploración: la línea de la ruta ya está oculta y no hay nada animándose.
            assertTrue(vm.entrada.value.ocultarRuta)
            assertTrue(
                vm.entrada.value.candidatas
                    .isEmpty(),
            )
            assertTrue(
                vm.entrada.value.segmentos
                    .isEmpty(),
            )
        }

    @Test
    fun `con la exploracion lista dura 5 segundos con todo y luego deja la ruta a la vista`() =
        runTest(dispatcher) {
            val vm = crear(conVias)
            vm.alCambiar(conRutas())
            runCurrent()

            val entrada = vm.entrada.value
            assertTrue(entrada.ocultarRuta)
            assertTrue(entrada.segmentos.isNotEmpty())
            assertEquals(candidatasEste, entrada.candidatas)
            assertEquals("MAS_RAPIDA", entrada.elegida)

            advanceTimeBy(DURACION_BUSQUEDA_MS - 1)
            assertTrue(vm.entrada.value.ocultarRuta)
            advanceTimeBy(2)
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
            assertFalse(vm.entrada.value.ocultarRuta)
        }

    @Test
    fun `la exploracion se pide para el pasillo de la ruta y se acota a las candidatas`() =
        runTest(dispatcher) {
            var pedida: List<PuntoGeo>? = null
            val proveedor =
                object : ProveedorExploracionVisual {
                    override suspend fun cerca(punto: PuntoGeo) = redEste

                    override suspend fun delPasillo(ruta: List<PuntoGeo>): ExploracionVisual? {
                        pedida = ruta
                        return redEste
                    }
                }
            val vm = crear(proveedor)
            vm.alCambiar(conRutas())
            runCurrent()
            assertEquals(rutaEste, pedida)
            assertTrue(
                vm.entrada.value.segmentos
                    .isNotEmpty(),
            )
        }

    @Test
    fun `tocar el mapa salta la animacion y la ruta aparece al instante`() =
        runTest(dispatcher) {
            val vm = crear(conVias)
            vm.alCambiar(conRutas())
            runCurrent()
            assertTrue(vm.entrada.value.ocultarRuta)

            vm.saltar()

            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
            // Y no vuelve a empezar por el mismo destino.
            vm.alCambiar(conRutas())
            runCurrent()
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
        }

    @Test
    fun `saltar mientras se prepara tambien muestra la ruta y no anima despues`() =
        runTest(dispatcher) {
            val vm = crear(conVias)
            vm.alCambiar(conRutas())
            vm.saltar()
            runCurrent()
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
        }

    @Test
    fun `empezar la ruta durante la animacion la acaba al instante`() =
        runTest(dispatcher) {
            val vm = crear(conVias)
            vm.alCambiar(conRutas())
            runCurrent()
            assertTrue(vm.entrada.value.ocultarRuta)

            // «Empezar»: la navegación pasa a guiado y deja de haber vista previa.
            vm.alCambiar(conRutas(animable = false))

            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
        }

    @Test
    fun `en el recalculo en marcha no hay animacion`() =
        runTest(dispatcher) {
            val vm = crear(conVias)
            vm.alCambiar(SituacionBusqueda(calculando = true, origen = alEste(0.0), destino = alEste(2_900.0)))
            runCurrent()
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
            vm.alCambiar(conRutas(animable = false))
            runCurrent()
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
            assertEquals(0, llamadas)
        }

    @Test
    fun `una vista previa se anima una vez y otra ruta o una nueva carga la anima otra vez`() =
        runTest(dispatcher) {
            val vm = crear(conVias)
            vm.alCambiar(conRutas())
            runCurrent()
            advanceTimeBy(DURACION_BUSQUEDA_MS + 1)
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)

            // Cambiar de ruta elegida con la vista previa abierta no repite la animación.
            vm.alCambiar(conRutas(elegida = "MAS_CURVAS"))
            runCurrent()
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)

            // Volver a cargar (p. ej. al añadir una parada) y llegar de nuevo, sí.
            vm.alCambiar(cargando())
            vm.alCambiar(conRutas())
            assertTrue(vm.entrada.value.ocultarRuta)
        }

    @Test
    fun `con la animacion en marcha un cambio de elegida no la reinicia`() =
        runTest(dispatcher) {
            val vm = crear(conVias)
            vm.alCambiar(conRutas())
            runCurrent()
            val segmentos = vm.entrada.value.segmentos
            advanceTimeBy(1_000)
            vm.alCambiar(conRutas(elegida = "MAS_CURVAS"))
            assertEquals("MAS_CURVAS", vm.entrada.value.elegida)
            assertEquals(segmentos, vm.entrada.value.segmentos)
            // La limpieza sigue contando desde el principio: 5 s en total.
            advanceTimeBy(DURACION_BUSQUEDA_MS - 1_000 + 1)
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
        }

    @Test
    fun `sin vias la animacion va solo con las candidatas`() =
        runTest(dispatcher) {
            val vm = crear(sinVias)
            vm.alCambiar(conRutas())
            runCurrent()
            val entrada = vm.entrada.value
            assertTrue(entrada.ocultarRuta)
            assertTrue(entrada.segmentos.isEmpty())
            assertEquals(candidatasEste, entrada.candidatas)
        }

    @Test
    fun `si la exploracion tarda mas de lo razonable la animacion va sin ella`() =
        runTest(dispatcher) {
            val lento =
                ProveedorExploracionVisual {
                    delay(60_000)
                    redEste
                }
            val vm = crear(lento)
            vm.alCambiar(conRutas())
            runCurrent()
            assertTrue(
                vm.entrada.value.candidatas
                    .isEmpty(),
            )
            advanceTimeBy(PREPARACION_MAX_MS + 1)
            val entrada = vm.entrada.value
            assertEquals(candidatasEste, entrada.candidatas)
            assertTrue(entrada.segmentos.isEmpty())
        }

    @Test
    fun `en libre el camino probable se calcula como mucho una vez por segundo`() =
        runTest(dispatcher) {
            val vm = crear()
            val libre = SituacionBusqueda(origen = origen, libre = true, rumbo = 90.0)
            vm.alCambiar(libre)
            runCurrent()
            assertEquals(1, llamadas)

            ahoraMs += PERIODO_CAMINO_PROBABLE_MS - 1
            vm.alCambiar(libre)
            runCurrent()
            assertEquals(1, llamadas)

            ahoraMs += 1
            vm.alCambiar(libre)
            runCurrent()
            assertEquals(2, llamadas)
        }

    @Test
    fun `en libre sin rumbo no se calcula nada y sin buscar ni libre queda vacia`() =
        runTest(dispatcher) {
            val vm = crear()
            vm.alCambiar(SituacionBusqueda(origen = origen, libre = true, rumbo = null))
            runCurrent()
            assertEquals(0, llamadas)
            vm.alCambiar(SituacionBusqueda())
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
        }

    @Test
    fun `con el ajuste apagado no se calcula nada y la animacion queda vacia`() =
        runTest(dispatcher) {
            activada.value = false
            val vm = crear(conVias)
            runCurrent()
            vm.alCambiar(conRutas())
            vm.alCambiar(SituacionBusqueda(origen = origen, libre = true, rumbo = 90.0, velocidadMs = 15.0))
            runCurrent()
            assertEquals(0, llamadas)
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
        }

    @Test
    fun `apagar el ajuste a mitad limpia lo que se enseñaba`() =
        runTest(dispatcher) {
            val vm = crear(conVias)
            runCurrent()
            vm.alCambiar(conRutas())
            runCurrent()
            assertTrue(vm.entrada.value.ocultarRuta)
            activada.value = false
            runCurrent()
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
        }

    @Test
    fun `en libre con el coche casi parado no se predice el camino`() =
        runTest(dispatcher) {
            val vm = crear()
            vm.alCambiar(SituacionBusqueda(origen = origen, libre = true, rumbo = 90.0, velocidadMs = 0.5))
            runCurrent()
            assertEquals(0, llamadas)
            assertEquals(EntradaExploracion.VACIA, vm.entrada.value)
        }

    @Test
    fun `en libre el camino probable sigue la via por delante y consulta las trazas`() =
        runTest(dispatcher) {
            val vm = crear(conVias)
            vm.alCambiar(SituacionBusqueda(origen = alEste(1_500.0), libre = true, rumbo = 90.0, velocidadMs = 15.0))
            runCurrent()
            val camino = vm.entrada.value.caminoProbable
            assertTrue(camino.size >= 2)
            assertEquals(1_500.0, camino.first().distanciaA(camino.last()), 30.0)
            assertEquals(1, consultasDeTrazas)
        }

    /** Registro de diagnóstico en memoria: guarda «ETIQUETA mensaje» de cada línea. */
    private class RegistroEnMemoria : RegistroDiagnostico {
        val lineas = mutableListOf<String>()

        override fun registrar(
            nivel: NivelRegistro,
            etiqueta: String,
            mensaje: String,
        ) {
            lineas.add("$etiqueta $mensaje")
        }

        override fun registrarSincrono(
            nivel: NivelRegistro,
            etiqueta: String,
            mensaje: String,
        ) = registrar(nivel, etiqueta, mensaje)
    }

    @Test
    fun `una animacion sin memoria no tumba la app y queda anotada`() =
        runTest(dispatcher) {
            val sinMemoria = ProveedorExploracionVisual { throw OutOfMemoryError("prueba") }
            val vm = crear(sinMemoria)
            vm.alCambiar(conRutas())
            runCurrent()

            // Sigue con las candidatas, sin segmentos, y sin haber propagado el error al hilo principal.
            assertEquals(candidatasEste, vm.entrada.value.candidatas)
            assertTrue(
                vm.entrada.value.segmentos
                    .isEmpty(),
            )
            assertTrue(registro.lineas.any { it.contains("sin memoria") })
        }

    @Test
    fun `los segmentos listos se anotan con su tiempo en el registro`() =
        runTest(dispatcher) {
            val vm = crear(conVias)
            vm.alCambiar(conRutas())
            runCurrent()
            assertTrue(registro.lineas.any { it.contains("segmentos_listos") })
        }
}
