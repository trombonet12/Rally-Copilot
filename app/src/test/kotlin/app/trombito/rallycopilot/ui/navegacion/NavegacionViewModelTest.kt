package app.trombito.rallycopilot.ui.navegacion

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import app.trombito.rallycopilot.data.ruta.ValoradorRuta
import app.trombito.rallycopilot.domain.busqueda.ResultadoBusqueda
import app.trombito.rallycopilot.domain.enlaces.ResultadoResolucion
import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ritmo.ProveedorPerfilRitmo
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.domain.ruta.ProveedorParadasRuta
import app.trombito.rallycopilot.domain.ruta.ResultadoRuta
import app.trombito.rallycopilot.domain.ruta.SinIncidenciasRuta
import app.trombito.rallycopilot.motor.ruta.ParadaEnRuta
import app.trombito.rallycopilot.motor.ruta.PerfilRitmo
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.motor.ruta.TipoParada
import app.trombito.rallycopilot.ui.comun.FalsoRepositorioAjustesConduccion
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class PerfilFijo(
    private val perfil: PerfilRitmo,
) : ProveedorPerfilRitmo {
    override suspend fun perfil() = perfil
}

// LargeClass: una sola clase de prueba comparte el escenario (buscador, ruta y sesión falsos) de todos los casos.
@Suppress("LargeClass")
@OptIn(ExperimentalCoroutinesApi::class)
class NavegacionViewModelTest {
    private val buscador = FalsoBuscador()
    private val enrutador = FalsoEnrutador()
    private val control = FalsoControlNavegacion()
    private val resolvedor = FalsoResolvedor()
    private val pendiente = FalsoGuiadoPendiente()
    private val soller = ResultadoBusqueda("Sóller", "pueblo", "Sóller", SOLLER)
    private val destino = Destino("Sóller", SOLLER)

    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private val ajustes = FalsoRepositorioAjustesConduccion()

    private fun crear() = NavegacionViewModel(buscador, enrutador, control, resolvedor, pendiente, ajustes)

    private fun TestScope.recoger(vm: NavegacionViewModel) =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

    private fun rutasOk() {
        enrutador.respuestas[PerfilRuta.MAS_RAPIDA] = ResultadoRuta.Ok(rutaDePrueba(18_400.0, 1_380.0), 10)
        enrutador.respuestas[PerfilRuta.EQUILIBRADA] = ResultadoRuta.Ok(rutaDePrueba(20_000.0, 1_600.0), 10)
        enrutador.respuestas[PerfilRuta.SINUOSA] = ResultadoRuta.Ok(rutaDePrueba(24_000.0, 2_100.0), 10)
    }

    @Test
    fun `al teclear espera unos 250 ms antes de buscar y busca con la ultima posicion`() =
        runTest {
            buscador.resultados = listOf(soller)
            val vm = crear()
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.onTexto("Sól")
            advanceTimeBy(200)
            assertTrue(buscador.consultas.isEmpty())
            advanceTimeBy(100)
            assertEquals(listOf("Sól" to PALMA), buscador.consultas)
            assertEquals(
                BusquedaDestino.Resultados(listOf(soller), listOf(PALMA.distanciaA(soller.punto))),
                vm.uiState.value.busqueda,
            )
        }

    @Test
    fun `varias teclas seguidas hacen una sola busqueda con el ultimo texto`() =
        runTest {
            val vm = crear()
            recoger(vm)
            vm.onTexto("So")
            advanceTimeBy(100)
            vm.onTexto("Sol")
            advanceTimeBy(100)
            vm.onTexto("Soll")
            advanceTimeBy(300)
            assertEquals(listOf("Soll"), buscador.consultas.map { it.first })
        }

    @Test
    fun `con menos de dos letras no hay busqueda ni lista`() =
        runTest {
            val vm = crear()
            recoger(vm)
            vm.onTexto("S")
            advanceTimeBy(400)
            assertTrue(buscador.consultas.isEmpty())
            assertEquals(BusquedaDestino.Inactiva, vm.uiState.value.busqueda)
        }

    @Test
    fun `sin coincidencias la lista llega vacia`() =
        runTest {
            val vm = crear()
            recoger(vm)
            vm.onTexto("zzzz")
            advanceTimeBy(300)
            assertEquals(BusquedaDestino.Resultados(emptyList()), vm.uiState.value.busqueda)
        }

    @Test
    fun `unas coordenadas pegadas son el destino y no se consulta el indice`() =
        runTest {
            val vm = crear()
            recoger(vm)
            vm.onTexto("39.7667, 2.7154")
            advanceTimeBy(300)
            val busqueda = vm.uiState.value.busqueda as BusquedaDestino.Ubicacion
            assertEquals(SOLLER.lat, busqueda.destino.punto.lat, 1e-9)
            assertEquals(SOLLER.lon, busqueda.destino.punto.lon, 1e-9)
            assertTrue(busqueda.sinNombre)
            assertTrue(buscador.consultas.isEmpty())
        }

    @Test
    fun `un enlace con nombre usa ese nombre`() =
        runTest {
            val vm = crear()
            recoger(vm)
            vm.onTexto("geo:39.7667,2.7154?q=39.7667,2.7154(Port de Sóller)")
            advanceTimeBy(300)
            val busqueda = vm.uiState.value.busqueda as BusquedaDestino.Ubicacion
            assertEquals("Port de Sóller", busqueda.destino.nombre)
            assertFalse(busqueda.sinNombre)
        }

    private val enlaceCorto = "https://maps.app.goo.gl/AbCdEf"
    private val enlaceLargo =
        "https://www.google.com/maps/place/Port+de+S%C3%B3ller/@39.7948,2.6942,17z/data=!3d39.7948!4d2.6942"

    @Test
    fun `un enlace corto muestra resolviendo y al llegar la URL con coordenadas ofrece la ubicacion pegada`() =
        runTest {
            val espera = CompletableDeferred<Unit>()
            resolvedor.espera = espera
            resolvedor.respuesta = ResultadoResolucion.Url(enlaceLargo)
            val vm = crear()
            recoger(vm)
            vm.onTexto(enlaceCorto)
            advanceTimeBy(300)
            assertEquals(BusquedaDestino.Resolviendo, vm.uiState.value.busqueda)
            assertEquals(listOf(enlaceCorto), resolvedor.urls)
            espera.complete(Unit)
            val busqueda = vm.uiState.value.busqueda as BusquedaDestino.Ubicacion
            assertEquals("Port de Sóller", busqueda.destino.nombre)
            assertEquals(39.7948, busqueda.destino.punto.lat, 1e-9)
            assertTrue(buscador.consultas.isEmpty())
        }

    @Test
    fun `un enlace corto sin red avisa de que hace falta internet`() =
        runTest {
            resolvedor.respuesta = ResultadoResolucion.SinRed
            val vm = crear()
            recoger(vm)
            vm.onTexto(enlaceCorto)
            advanceTimeBy(300)
            assertEquals(BusquedaDestino.SinRed, vm.uiState.value.busqueda)
        }

    @Test
    fun `un enlace corto con error o no permitido dice que no se pudo abrir`() =
        runTest {
            val vm = crear()
            recoger(vm)
            resolvedor.respuesta = ResultadoResolucion.Error
            vm.onTexto(enlaceCorto)
            advanceTimeBy(300)
            assertEquals(BusquedaDestino.EnlaceNoAbierto, vm.uiState.value.busqueda)
            resolvedor.respuesta = ResultadoResolucion.NoPermitido
            vm.onTexto("$enlaceCorto?x=1")
            advanceTimeBy(300)
            assertEquals(BusquedaDestino.EnlaceNoAbierto, vm.uiState.value.busqueda)
        }

    @Test
    fun `una URL final sin coordenadas dice que no se pudo abrir`() =
        runTest {
            resolvedor.respuesta = ResultadoResolucion.Url("https://www.google.com/maps")
            val vm = crear()
            recoger(vm)
            vm.onTexto(enlaceCorto)
            advanceTimeBy(300)
            assertEquals(BusquedaDestino.EnlaceNoAbierto, vm.uiState.value.busqueda)
        }

    @Test
    fun `cambiar el texto cancela la resolucion y su resultado no se muestra`() =
        runTest {
            val espera = CompletableDeferred<Unit>()
            resolvedor.espera = espera
            resolvedor.respuesta = ResultadoResolucion.Url(enlaceLargo)
            val vm = crear()
            recoger(vm)
            vm.onTexto(enlaceCorto)
            advanceTimeBy(300)
            vm.onTexto("")
            assertEquals(1, resolvedor.canceladas)
            espera.complete(Unit)
            advanceTimeBy(300)
            assertEquals(BusquedaDestino.Inactiva, vm.uiState.value.busqueda)
        }

    @Test
    fun `borrar la busqueda cancela la resolucion`() =
        runTest {
            resolvedor.espera = CompletableDeferred()
            val vm = crear()
            recoger(vm)
            vm.onTexto(enlaceCorto)
            advanceTimeBy(300)
            vm.cancelar()
            assertEquals(1, resolvedor.canceladas)
            assertEquals(BusquedaDestino.Inactiva, vm.uiState.value.busqueda)
        }

    @Test
    fun `elegir destino abre la vista previa y calcula las tres rutas desde la ultima fijacion`() =
        runTest {
            rutasOk()
            val vm = crear()
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            val previa = vm.uiState.value.vistaPrevia!!
            assertEquals(PerfilRuta.MAS_RAPIDA, previa.perfil)
            val pedidos = enrutador.peticiones.map { it.third }.toSet()
            assertEquals(setOf(PerfilRuta.MAS_RAPIDA, PerfilRuta.EQUILIBRADA, PerfilRuta.SINUOSA), pedidos)
            assertTrue(enrutador.peticiones.all { it.first == PALMA && it.second == SOLLER })
            assertTrue(previa.opciones.values.all { it is OpcionRuta.Lista })
            assertTrue(previa.puedeEmpezar)
            assertEquals("Sóller", vm.uiState.value.texto)
            assertEquals(BusquedaDestino.Inactiva, vm.uiState.value.busqueda)
        }

    @Test
    fun `cada opcion ensena el tiempo estimado con el perfil de ritmo y la ruta conserva el de Valhalla`() =
        runTest {
            rutasOk()
            val perfil = PerfilFijo(PerfilRitmo(factorPersonal = 1.25))
            val vm = NavegacionViewModel(buscador, enrutador, control, resolvedor, pendiente, ajustes, perfil)
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)

            val previa = vm.uiState.value.vistaPrevia!!
            val opciones = previa.opciones
            val rapida = opciones.getValue(PerfilRuta.MAS_RAPIDA) as OpcionRuta.Lista
            assertEquals(1_380.0 * 1.25, rapida.tiempoS, 1e-9)
            assertEquals(1_380.0, rapida.ruta.tiempoS, 0.0)
            val sinuosa = opciones.getValue(PerfilRuta.SINUOSA) as OpcionRuta.Lista
            assertEquals(2_100.0 * 1.25, sinuosa.tiempoS, 1e-9)
        }

    @Test
    fun `la vista previa suma la espera de los semaforos y stops de cada ruta`() =
        runTest {
            rutasOk()
            val paradas =
                object : ProveedorParadasRuta {
                    override suspend fun paradas(ruta: Ruta) =
                        listOf(ParadaEnRuta(300.0, TipoParada.SEMAFORO), ParadaEnRuta(600.0, TipoParada.STOP))
                }
            val vm =
                NavegacionViewModel(
                    buscador,
                    enrutador,
                    control,
                    resolvedor,
                    pendiente,
                    ajustes,
                    PerfilFijo(PerfilRitmo(factorPersonal = 1.25)),
                    valorador = ValoradorRuta(paradas, SinIncidenciasRuta),
                )
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)

            val rapida =
                vm.uiState.value.vistaPrevia!!
                    .opciones
                    .getValue(PerfilRuta.MAS_RAPIDA) as OpcionRuta.Lista
            // Valhalla × 1,25 más (18 + 8) s de paradas por el mismo factor, como al guiar.
            assertEquals((1_380.0 + 26.0) * 1.25, rapida.tiempoS, 1e-9)
        }

    @Test
    fun `sin historico la vista previa ya no es optimista Valhalla por 1,12`() =
        runTest {
            rutasOk()
            val vm = crear()
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)

            val previa = vm.uiState.value.vistaPrevia!!
            val opciones = previa.opciones
            val rapida = opciones.getValue(PerfilRuta.MAS_RAPIDA) as OpcionRuta.Lista
            assertEquals(1_380.0 * 1.12, rapida.tiempoS, 1e-9)
        }

    @Test
    fun `mientras calcula cada perfil esta cargando y se resuelve por separado`() =
        runTest {
            rutasOk()
            val sinuosa = enrutador.esperar(PerfilRuta.SINUOSA)
            val vm = crear()
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            var previa = vm.uiState.value.vistaPrevia!!
            assertTrue(previa.opciones[PerfilRuta.MAS_RAPIDA] is OpcionRuta.Lista)
            assertEquals(OpcionRuta.Cargando, previa.opciones[PerfilRuta.SINUOSA])
            sinuosa.complete(Unit)
            previa = vm.uiState.value.vistaPrevia!!
            assertTrue(previa.opciones[PerfilRuta.SINUOSA] is OpcionRuta.Lista)
        }

    @Test
    fun `los km de curvas medidos por el enrutador llegan a cada opcion`() =
        runTest {
            enrutador.respuestas[PerfilRuta.MAS_RAPIDA] = ResultadoRuta.Ok(rutaDePrueba(18_400.0, 1_380.0), 10, 2_000.0)
            enrutador.respuestas[PerfilRuta.EQUILIBRADA] =
                ResultadoRuta.Ok(rutaDePrueba(20_000.0, 1_600.0), 10, 5_000.0)
            enrutador.respuestas[PerfilRuta.SINUOSA] = ResultadoRuta.Ok(rutaDePrueba(24_000.0, 2_100.0), 10, 9_000.0)
            val vm = crear()
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            val previa = vm.uiState.value.vistaPrevia!!
            val curvas = PerfilRuta.entries.map { (previa.opciones.getValue(it) as OpcionRuta.Lista).curvasM }
            assertEquals(listOf(2_000.0, 5_000.0, 9_000.0), curvas)
        }

    @Test
    fun `dos perfiles con la misma ruta se marcan como iguales al anterior y se ocultan`() =
        runTest {
            val misma = ResultadoRuta.Ok(rutaDePrueba(18_400.0, 1_380.0), 10)
            enrutador.respuestas[PerfilRuta.MAS_RAPIDA] = misma
            enrutador.respuestas[PerfilRuta.EQUILIBRADA] = misma
            enrutador.respuestas[PerfilRuta.SINUOSA] =
                ResultadoRuta.Ok(rutaDePruebaDistinta(24_000.0, 2_100.0, 0.05), 10)
            val vm = crear()
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            val previa = vm.uiState.value.vistaPrevia!!
            assertEquals(null, previa.igualA(PerfilRuta.MAS_RAPIDA))
            assertEquals(PerfilRuta.MAS_RAPIDA, previa.igualA(PerfilRuta.EQUILIBRADA))
            assertEquals(null, previa.igualA(PerfilRuta.SINUOSA))
            assertEquals(listOf(PerfilRuta.MAS_RAPIDA, PerfilRuta.SINUOSA), previa.perfilesVisibles)
        }

    @Test
    fun `sin datos de rutas ninguna opcion permite empezar`() =
        runTest {
            val vm = crear()
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            val previa = vm.uiState.value.vistaPrevia!!
            assertTrue(previa.opciones.values.all { it == OpcionRuta.SinDatos })
            assertFalse(previa.puedeEmpezar)
            vm.empezar()
            assertTrue(control.empezadas.isEmpty())
        }

    @Test
    fun `un error de ruta se refleja y la otra ruta sigue siendo valida`() =
        runTest {
            enrutador.respuestas[PerfilRuta.MAS_RAPIDA] = ResultadoRuta.Error("sin camino")
            enrutador.respuestas[PerfilRuta.SINUOSA] = ResultadoRuta.Ok(rutaDePrueba(), 10)
            val vm = crear()
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            val previa = vm.uiState.value.vistaPrevia!!
            assertEquals(OpcionRuta.Error("sin camino"), previa.opciones[PerfilRuta.MAS_RAPIDA])
            // La elegida falló y la otra no: pasa a la buena para no dejar «Empezar» desactivado.
            assertEquals(PerfilRuta.SINUOSA, previa.perfil)
            assertTrue(previa.puedeEmpezar)
        }

    @Test
    fun `sin fijacion se avisa y las rutas se calculan al llegar la primera`() =
        runTest {
            rutasOk()
            val vm = crear()
            recoger(vm)
            vm.elegirDestino(destino)
            assertTrue(
                vm.uiState.value.vistaPrevia!!
                    .sinPosicion,
            )
            assertTrue(enrutador.peticiones.isEmpty())
            vm.onPosicion(PALMA)
            val previa = vm.uiState.value.vistaPrevia!!
            assertFalse(previa.sinPosicion)
            assertTrue(previa.puedeEmpezar)
            assertEquals(3, enrutador.peticiones.size)
        }

    @Test
    fun `elegir la sinuosa y empezar lanza el guiado con esa ruta`() =
        runTest {
            rutasOk()
            val vm = crear()
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            vm.elegirPerfil(PerfilRuta.SINUOSA)
            vm.empezar()
            val (d, perfil, ruta) = control.empezadas.single()
            assertEquals(destino, d)
            assertEquals(PerfilRuta.SINUOSA, perfil)
            assertEquals(24_000.0, ruta.longitudM, 0.0)
            val estado = vm.uiState.value
            assertTrue(estado.control is EstadoNavegacion.Guiando)
            assertNull(estado.vistaPrevia)
            assertEquals(ruta, estado.rutaEnMapa)
            assertEquals(SOLLER, estado.destinoEnMapa)
            assertFalse(estado.encuadrar)
            assertTrue(estado.conduciendo)
        }

    @Test
    fun `por defecto se empieza con la ruta mas rapida`() =
        runTest {
            rutasOk()
            val vm = crear()
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            vm.empezar()
            assertEquals(PerfilRuta.MAS_RAPIDA, control.empezadas.single().second)
        }

    @Test
    fun `la vista previa preselecciona siempre la rapida y solo ofrece perfiles`() =
        runTest {
            rutasOk()
            val vm = crear()
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)

            val previa = vm.uiState.value.vistaPrevia!!
            assertEquals(PerfilRuta.MAS_RAPIDA, previa.perfil)
            assertFalse(previa.elegidaAMano)
            assertEquals(PerfilRuta.MAS_RAPIDA, previa.perfilesVisibles.first())
            assertTrue(PerfilRuta.entries.containsAll(previa.perfilesVisibles))
            assertEquals(previa.opciones.getValue(PerfilRuta.MAS_RAPIDA), previa.opciones[previa.perfil])
        }

    @Test
    fun `la ruta de la vista previa se dibuja y se encuadra`() =
        runTest {
            rutasOk()
            val vm = crear()
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            val estado = vm.uiState.value
            assertNotNull(estado.rutaEnMapa)
            assertEquals(SOLLER, estado.destinoEnMapa)
            assertTrue(estado.encuadrar)
        }

    @Test
    fun `cancelar cierra la vista previa y borra el texto`() =
        runTest {
            rutasOk()
            val vm = crear()
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            vm.cancelar()
            val estado = vm.uiState.value
            assertNull(estado.vistaPrevia)
            assertEquals("", estado.texto)
            assertNull(estado.rutaEnMapa)
            assertTrue(control.empezadas.isEmpty())
        }

    @Test
    fun `editar el texto durante la vista previa busca sin perder la ruta`() =
        runTest {
            rutasOk()
            val vm = crear()
            recoger(vm)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            vm.onTexto("Valldemossa")
            assertNotNull(vm.uiState.value.vistaPrevia)
            advanceTimeBy(300)
            assertEquals(listOf("Valldemossa"), buscador.consultas.map { it.first })
        }

    @Test
    fun `al abrir el mapa con permiso no arranca ninguna sesion hasta la bandera`() =
        runTest {
            val vm = crear()
            recoger(vm)
            vm.onPermisoUbicacion(true)
            // «Nada hasta la bandera» (Joan, 2026-12-11): sin copiloto, avisos ni cronómetro.
            assertEquals(0, control.libres)
            assertEquals(0, control.banderas)
            assertEquals(EstadoNavegacion.Inactiva, vm.uiState.value.control)
            assertTrue(vm.uiState.value.enReposo)
            assertNull(vm.uiState.value.rutaEnMapa)
        }

    @Test
    fun `la bandera empieza el modo libre con cuenta atras`() =
        runTest {
            val vm = crear()
            recoger(vm)
            vm.onPermisoUbicacion(true)
            vm.empezarLibreConBandera()
            assertEquals(1, control.banderas)
            assertEquals(0, control.libres)
            assertTrue(vm.uiState.value.control is EstadoNavegacion.Libre)
            // Un segundo toque, con la sesión ya en marcha, no la reinicia.
            vm.empezarLibreConBandera()
            assertEquals(1, control.banderas)
        }

    @Test
    fun `la bandera sin permiso de ubicacion no hace nada y con el permiso concedido despues si`() =
        runTest {
            val vm = crear()
            recoger(vm)
            vm.empezarLibreConBandera()
            vm.onPermisoUbicacion(false)
            vm.empezarLibreConBandera()
            assertEquals(0, control.banderas)
            assertEquals(EstadoNavegacion.Inactiva, vm.uiState.value.control)
            vm.onPermisoUbicacion(true)
            assertEquals(0, control.banderas)
            vm.empezarLibreConBandera()
            assertEquals(1, control.banderas)
        }

    @Test
    fun `tras un error la bandera vuelve a intentarlo`() =
        runTest {
            control.publicar(EstadoNavegacion.Error("viejo"))
            val vm = crear()
            recoger(vm)
            vm.onPermisoUbicacion(true)
            assertEquals(0, control.banderas)
            vm.empezarLibreConBandera()
            assertEquals(1, control.banderas)
            assertTrue(vm.uiState.value.control is EstadoNavegacion.Libre)
        }

    @Test
    fun `girar la pantalla no reinicia ni para la sesion de la bandera`() =
        runTest {
            val vm = crear()
            recoger(vm)
            vm.onPermisoUbicacion(true)
            vm.empezarLibreConBandera()
            // La actividad se recrea: la composición nueva repite el aviso de permiso y el ViewModel sigue vivo.
            recoger(vm)
            vm.onPermisoUbicacion(true)
            assertEquals(1, control.banderas)
            assertEquals(0, control.terminadas)
            assertTrue(vm.uiState.value.control is EstadoNavegacion.Libre)
        }

    @Test
    fun `girar la pantalla con un error visible no lo borra`() =
        runTest {
            val vm = crear()
            recoger(vm)
            vm.onPermisoUbicacion(true)
            control.publicar(EstadoNavegacion.Error("Se ha perdido la señal GPS."))
            vm.onPermisoUbicacion(true)
            assertEquals(0, control.libres)
            assertEquals(EstadoNavegacion.Error("Se ha perdido la señal GPS."), vm.uiState.value.control)
        }

    @Test
    fun `empezar un destino desde el modo libre lo sustituye por el guiado`() =
        runTest {
            rutasOk()
            val vm = crear()
            recoger(vm)
            vm.onPermisoUbicacion(true)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            // En libre se ve la vista previa de rutas.
            assertNotNull(vm.uiState.value.vistaPrevia)
            assertTrue(vm.uiState.value.encuadrar)
            vm.empezar()
            assertEquals(1, control.empezadas.size)
            assertTrue(vm.uiState.value.control is EstadoNavegacion.Guiando)
            assertNull(vm.uiState.value.vistaPrevia)
            assertTrue(vm.uiState.value.conduciendo)
            assertEquals(0, control.terminadas)
        }

    @Test
    fun `terminar el guiado deja el mapa en reposo y no arranca el modo libre`() =
        runTest {
            rutasOk()
            val vm = crear()
            recoger(vm)
            vm.onPermisoUbicacion(true)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            vm.empezar()
            vm.terminar()
            assertEquals(0, control.libres)
            assertEquals(1, control.terminadas)
            assertEquals(EstadoNavegacion.Inactiva, vm.uiState.value.control)
            assertFalse(vm.uiState.value.conduciendo)
        }

    @Test
    fun `cerrar la llegada deja el mapa en reposo`() =
        runTest {
            val vm = crear()
            recoger(vm)
            vm.onPermisoUbicacion(true)
            control.publicar(EstadoNavegacion.Llegada(destino))
            vm.terminar()
            assertEquals(EstadoNavegacion.Inactiva, vm.uiState.value.control)
            assertEquals(0, control.libres)
        }

    @Test
    fun `la tarjeta de llegada mide el tiempo del trayecto con el reloj inyectado`() =
        runTest {
            var ahora = 100_000L
            val vm = NavegacionViewModel(buscador, enrutador, control, resolvedor, pendiente, ajustes) { ahora }
            recoger(vm)
            val ruta = rutaDePrueba(18_400.0, 1_380.0)
            control.publicar(EstadoNavegacion.Guiando(destino, PerfilRuta.MAS_RAPIDA, ruta, null, false))
            ahora += 90_000L
            control.publicar(EstadoNavegacion.Llegada(destino))

            val resumen = checkNotNull(vm.uiState.value.resumenLlegada)
            assertEquals(90.0, resumen.tiempoS, 1e-9)
            assertEquals(18_400.0, resumen.distanciaM, 1e-9)
        }

    @Test
    fun `terminar en reposo no arranca el modo libre aunque haya permiso`() =
        runTest {
            val vm = crear()
            recoger(vm)
            vm.onPermisoUbicacion(true)
            vm.terminar()
            assertEquals(0, control.libres)
            assertEquals(0, control.banderas)
        }

    @Test
    fun `terminar sin permiso para todo`() =
        runTest {
            val vm = crear()
            recoger(vm)
            control.publicar(EstadoNavegacion.Error("x"))
            vm.terminar()
            assertEquals(1, control.terminadas)
            assertEquals(0, control.libres)
            assertEquals(EstadoNavegacion.Inactiva, vm.uiState.value.control)
        }

    @Test
    fun `al salir del mapa se para el modo libre`() =
        runTest {
            val almacen = ViewModelStore()
            val vm = ViewModelProvider(almacen, fabrica()).get(NavegacionViewModel::class.java)
            recoger(vm)
            vm.onPermisoUbicacion(true)
            // El modo libre ya no arranca solo al abrir el mapa: hace falta la bandera de «Conducir».
            vm.empezarLibreConBandera()
            almacen.clear()
            assertEquals(1, control.terminadas)
            assertEquals(EstadoNavegacion.Inactiva, control.estado.value)
        }

    @Test
    fun `al salir del mapa tambien se para el guiado`() =
        runTest {
            rutasOk()
            val almacen = ViewModelStore()
            val vm = ViewModelProvider(almacen, fabrica()).get(NavegacionViewModel::class.java)
            recoger(vm)
            vm.onPermisoUbicacion(true)
            vm.onPosicion(PALMA)
            vm.elegirDestino(destino)
            vm.empezar()
            almacen.clear()
            assertEquals(1, control.terminadas)
            assertEquals(EstadoNavegacion.Inactiva, control.estado.value)
        }

    @Test
    fun `al salir del mapa sin nada en marcha no se toca el control`() =
        runTest {
            val almacen = ViewModelStore()
            ViewModelProvider(almacen, fabrica()).get(NavegacionViewModel::class.java)
            almacen.clear()
            assertEquals(0, control.terminadas)
        }

    private fun fabrica() =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = crear() as T
        }

    @Test
    fun `la llegada y el error del control se reflejan sin busqueda ni vista previa`() =
        runTest {
            val vm = crear()
            recoger(vm)
            control.publicar(EstadoNavegacion.Llegada(destino))
            assertEquals(EstadoNavegacion.Llegada(destino), vm.uiState.value.control)
            assertFalse(vm.uiState.value.enReposo)
            control.publicar(EstadoNavegacion.Error("Se ha perdido la señal GPS."))
            assertEquals(EstadoNavegacion.Error("Se ha perdido la señal GPS."), vm.uiState.value.control)
        }

    @Test
    fun `Casa en la tarjeta del punto guarda la casa, cierra la tarjeta y avisa`() =
        runTest {
            val vm = crear()
            recoger(vm)
            val avisos = mutableListOf<Unit>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.casaGuardada.collect { avisos += it } }
            vm.onMantenerPulsado(SOLLER, "Port de Sóller")
            assertEquals(null, vm.uiState.value.casa)

            vm.fijarCasaDelPunto()

            assertEquals(SOLLER, ajustes.mutable.value.casa)
            assertEquals(SOLLER, vm.uiState.value.casa)
            assertEquals(null, vm.uiState.value.puntoElegido)
            assertEquals(1, avisos.size)
        }

    @Test
    fun `sin punto elegido Casa no hace nada`() =
        runTest {
            val vm = crear()
            recoger(vm)
            vm.fijarCasaDelPunto()
            assertEquals(null, ajustes.mutable.value.casa)
        }

    @Test
    fun `Trabajo en la tarjeta del punto guarda el trabajo y cierra la tarjeta sin tocar la casa`() =
        runTest {
            val vm = crear()
            recoger(vm)
            vm.onMantenerPulsado(SOLLER, "Port de Sóller")
            assertEquals(null, vm.uiState.value.trabajo)

            vm.fijarTrabajoDelPunto()

            assertEquals(SOLLER, ajustes.mutable.value.trabajo)
            assertEquals(SOLLER, vm.uiState.value.trabajo)
            assertEquals(null, vm.uiState.value.casa)
            assertEquals(null, vm.uiState.value.puntoElegido)
        }

    @Test
    fun `sin punto elegido Trabajo no hace nada y el trabajo no sale entre los recientes`() =
        runTest {
            val vm = crear()
            recoger(vm)
            vm.fijarTrabajoDelPunto()
            assertEquals(null, ajustes.mutable.value.trabajo)
        }
}
