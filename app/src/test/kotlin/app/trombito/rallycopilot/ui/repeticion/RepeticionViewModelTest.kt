package app.trombito.rallycopilot.ui.repeticion

import androidx.lifecycle.SavedStateHandle
import app.trombito.rallycopilot.domain.repeticion.CalidadSatelite
import app.trombito.rallycopilot.domain.repeticion.EstadoTrabajoRepeticion
import app.trombito.rallycopilot.domain.repeticion.MotivoFalloRepeticion
import app.trombito.rallycopilot.domain.repeticion.PistaMusica
import app.trombito.rallycopilot.domain.repeticion.Preparacion
import app.trombito.rallycopilot.domain.repeticion.ProgresoRepeticion
import app.trombito.rallycopilot.domain.repeticion.RedDisponible
import app.trombito.rallycopilot.domain.repeticion.ZonaPrivadaGuardada
import app.trombito.rallycopilot.motor.repeticion.DuracionVideo
import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import app.trombito.rallycopilot.motor.repeticion.FormatoVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class RepeticionViewModelTest {
    private val generador = FalsoGeneradorRepeticion()
    private val almacen = FalsoAlmacenVideos()
    private val galeria = FalsaGaleria()
    private val zonas = FalsoRepositorioZonas()
    private val previa = FalsaPreviaMusica()
    private val segundoPlano = FalsoSegundoPlano()

    @Before
    fun preparar() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun crear() =
        RepeticionViewModel(
            SavedStateHandle(mapOf("idRecorrido" to 7L)),
            generador,
            almacen,
            galeria,
            zonas,
            previa,
            segundoPlano,
        )

    private fun TestScope.listo(vm: RepeticionViewModel): RepeticionViewModel {
        advanceUntilIdle()
        return vm
    }

    private fun zona(
        id: String,
        nombre: String = id,
    ) = ZonaPrivadaGuardada(id, nombre, 39.5712, 2.6502, 300, semilla = 5L)

    /** El trabajo en segundo plano pasa a [estado] (progreso, fin, fallo o cancelación). */
    private fun TestScope.trabajo(estado: EstadoTrabajoRepeticion) {
        segundoPlano.poner(estado)
        advanceUntilIdle()
    }

    private fun TestScope.paso(progreso: ProgresoRepeticion) = trabajo(EstadoTrabajoRepeticion.EnCurso(progreso))

    private fun TestScope.empezarAGenerar(vm: RepeticionViewModel) {
        vm.onGenerar()
        advanceUntilIdle()
    }

    // Opciones

    @Test
    fun `empieza con las opciones por defecto, sin recorte y con la musica epica`() =
        runTest {
            val vm = listo(crear())
            val o = vm.uiState.value.opciones
            assertEquals(FormatoVideo.VERTICAL_9_16, o.formato)
            assertEquals(DuracionVideo.AUTOMATICA, o.duracion)
            assertEquals(0.0, o.recorteInicioM, 0.0)
            assertEquals(0.0, o.recorteFinM, 0.0)
            assertTrue(o.mostrarVelocidad)
            assertTrue(o.logo)
            assertEquals(PistaMusica.EXHILARATE.id, o.musicaId)
            assertTrue(vm.uiState.value.editable)
        }

    @Test
    fun `cada opcion se cambia y se refleja en el estado`() =
        runTest {
            val vm = listo(crear())
            vm.onFormato(FormatoVideo.LOS_DOS)
            vm.onDuracion(DuracionVideo.LARGA_120)
            vm.onRecorteInicio(250.0)
            vm.onRecorteFin(1_500.0)
            vm.onMostrarVelocidad(false)
            vm.onLogo(false)
            vm.onExageracion(1.5)
            vm.onIntensidadDestacados(2.0)
            vm.onIntensidadOrbitas(0.0)
            vm.onMusica(PistaMusica.READY_AIM_FIRE.id)
            val o = vm.uiState.value.opciones
            assertEquals(FormatoVideo.LOS_DOS, o.formato)
            assertEquals(DuracionVideo.LARGA_120, o.duracion)
            assertEquals(250.0, o.recorteInicioM, 0.0)
            assertEquals(1_500.0, o.recorteFinM, 0.0)
            assertEquals(false, o.mostrarVelocidad)
            assertEquals(false, o.logo)
            assertEquals(1.5, o.exageracionVertical, 0.0)
            assertEquals(2.0, o.intensidadDestacados, 0.0)
            assertEquals(0.0, o.intensidadOrbitas, 0.0)
            assertEquals("ready_aim_fire", o.musicaId)
        }

    @Test
    fun `los valores fuera de rango se acotan y una pista desconocida es sin musica`() =
        runTest {
            val vm = listo(crear())
            vm.onExageracion(9.0)
            assertEquals(1.5, vm.uiState.value.opciones.exageracionVertical, 0.0)
            vm.onIntensidadOrbitas(-3.0)
            assertEquals(0.0, vm.uiState.value.opciones.intensidadOrbitas, 0.0)
            vm.onRecorteInicio(-10.0)
            assertEquals(0.0, vm.uiState.value.opciones.recorteInicioM, 0.0)
            vm.onMusica("no_existe")
            assertNull(vm.uiState.value.opciones.musicaId)
            vm.onMusica(null)
            assertNull(vm.uiState.value.opciones.musicaId)
        }

    @Test
    fun `tras cambiar opciones recalcula lo que falta una sola vez cuando se calma`() =
        runTest {
            val vm = listo(crear())
            val antes = generador.preparaciones.size
            vm.onFormato(FormatoVideo.HORIZONTAL_16_9)
            vm.onDuracion(DuracionVideo.CORTA_30)
            assertEquals(EstadoPreparacion.Calculando, vm.uiState.value.preparacion)
            advanceTimeBy(ESPERA_PREPARACION_MS + 1)
            assertEquals(antes + 1, generador.preparaciones.size)
            assertEquals(FormatoVideo.HORIZONTAL_16_9, generador.preparaciones.last().formato)
            assertEquals(DuracionVideo.CORTA_30, generador.preparaciones.last().duracion)
            assertTrue(vm.uiState.value.preparacion is EstadoPreparacion.Lista)
        }

    @Test
    fun `si falla el calculo de lo que falta lo dice pero deja generar`() =
        runTest {
            generador.errorAlPreparar = IOException("sin disco")
            val vm = listo(crear())
            assertEquals(EstadoPreparacion.Error, vm.uiState.value.preparacion)
            vm.onGenerar()
            assertTrue(vm.uiState.value.generando)
        }

    @Test
    fun `cualquier excepcion al calcular lo que falta lo deja en error sin cerrar la app`() =
        runTest {
            generador.errorAlPreparar = IllegalArgumentException("opciones raras")
            val vm = listo(crear())
            assertEquals(EstadoPreparacion.Error, vm.uiState.value.preparacion)
        }

    @Test
    fun `con el generador no disponible Generar no arranca nada`() =
        runTest {
            generador.preparacion =
                Preparacion(0, RedDisponible.SIN_RED, CalidadSatelite.SIN_SATELITE, disponible = false)
            val vm = listo(crear())
            assertTrue(!vm.uiState.value.puedeGenerar)
            vm.onGenerar()
            assertTrue(segundoPlano.lanzamientos.isEmpty())
            assertEquals(FaseRepeticion.Ajustando, vm.uiState.value.fase)
        }

    // Recorte contra la longitud del viaje

    private fun conViaje(metros: Double) {
        generador.preparacion =
            Preparacion(0, RedDisponible.WIFI, CalidadSatelite.DETALLE_Z18, longitudViajeM = metros)
    }

    @Test
    fun `el recorte no deja la ruta vacia en un viaje corto`() =
        runTest {
            conViaje(1_000.0)
            val vm = listo(crear())
            assertEquals(800.0, vm.uiState.value.limiteRecorteM ?: -1.0, 0.0)
            vm.onRecorteInicio(2_000.0)
            assertEquals(800.0, vm.uiState.value.opciones.recorteInicioM, 0.0)
            vm.onRecorteFin(500.0)
            assertEquals(0.0, vm.uiState.value.opciones.recorteFinM, 0.0)
            vm.onRecorteInicio(300.0)
            vm.onRecorteFin(1_000.0)
            assertEquals(500.0, vm.uiState.value.opciones.recorteFinM, 0.0)
        }

    @Test
    fun `un recorte que ya no cabe se acorta al saber la longitud del viaje`() =
        runTest {
            val vm = crear()
            vm.onRecorteInicio(1_500.0)
            vm.onRecorteFin(1_500.0)
            conViaje(2_000.0)
            vm.onMostrarVelocidad(false)
            advanceUntilIdle()
            val o = vm.uiState.value.opciones
            assertEquals(1_500.0, o.recorteInicioM, 0.0)
            assertEquals(300.0, o.recorteFinM, 0.0)
        }

    @Test
    fun `sin saber la longitud del viaje el recorte solo se acota por abajo`() =
        runTest {
            val vm = listo(crear())
            assertNull(vm.uiState.value.limiteRecorteM)
            vm.onRecorteInicio(1_800.0)
            assertEquals(1_800.0, vm.uiState.value.opciones.recorteInicioM, 0.0)
            vm.onRecorteFin(-5.0)
            assertEquals(0.0, vm.uiState.value.opciones.recorteFinM, 0.0)
        }

    // Limpieza y salida

    @Test
    fun `al abrir limpia los temporales huerfanos del viaje`() =
        runTest {
            listo(crear())
            assertEquals(listOf(7L), almacen.limpiezas)
        }

    @Test
    fun `con una generacion en curso al abrir no se borran los temporales en uso`() =
        runTest {
            segundoPlano.poner(EstadoTrabajoRepeticion.EnCurso(ProgresoRepeticion.Descargando(10, 3)))
            listo(crear())
            assertTrue(almacen.limpiezas.isEmpty())
        }

    @Test
    fun `salir de la pantalla a media generacion no cancela nada`() =
        runTest {
            val vm = listo(crear())
            empezarAGenerar(vm)
            vm.alLimpiarse()
            assertTrue(segundoPlano.cancelaciones.isEmpty())
            assertTrue(vm.uiState.value.generando)
        }

    @Test
    fun `salir sin generar no cancela nada`() =
        runTest {
            val vm = listo(crear())
            vm.alLimpiarse()
            assertTrue(segundoPlano.cancelaciones.isEmpty())
        }

    @Test
    fun `sin galeria en este Android lo dice el estado`() =
        runTest {
            val vm =
                RepeticionViewModel(
                    SavedStateHandle(mapOf("idRecorrido" to 7L)),
                    generador,
                    almacen,
                    FalsaGaleria(disponible = false),
                    zonas,
                    previa,
                    segundoPlano,
                )
            assertTrue(!vm.uiState.value.galeriaDisponible)
            assertTrue(listo(crear()).uiState.value.galeriaDisponible)
        }

    // Previa de la música

    @Test
    fun `pulsar escuchar suena la pista y volver a pulsar la para`() =
        runTest {
            val vm = listo(crear())
            vm.onPrevia(PistaMusica.READY_AIM_FIRE.id)
            assertEquals(PistaMusica.READY_AIM_FIRE.id, vm.uiState.value.pistaSonando)
            vm.onPrevia(PistaMusica.READY_AIM_FIRE.id)
            assertEquals(null, vm.uiState.value.pistaSonando)
        }

    @Test
    fun `escuchar otra pista corta la anterior y una pista desconocida no hace nada`() =
        runTest {
            val vm = listo(crear())
            vm.onPrevia(PistaMusica.READY_AIM_FIRE.id)
            vm.onPrevia(PistaMusica.BLOWN_AWAY.id)
            assertEquals(PistaMusica.BLOWN_AWAY.id, vm.uiState.value.pistaSonando)
            vm.onPrevia("no_existe")
            assertEquals(PistaMusica.BLOWN_AWAY.id, vm.uiState.value.pistaSonando)
        }

    @Test
    fun `elegir otra pista o ninguna para la previa, pero elegir la que suena no`() =
        runTest {
            val vm = listo(crear())
            vm.onPrevia(PistaMusica.READY_AIM_FIRE.id)
            vm.onMusica(PistaMusica.READY_AIM_FIRE.id)
            assertEquals(PistaMusica.READY_AIM_FIRE.id, vm.uiState.value.pistaSonando)
            vm.onMusica(PistaMusica.EXHILARATE.id)
            assertEquals(null, vm.uiState.value.pistaSonando)
            vm.onPrevia(PistaMusica.BLOWN_AWAY.id)
            vm.onMusica(null)
            assertEquals(null, vm.uiState.value.pistaSonando)
        }

    @Test
    fun `empezar a generar y salir de la pantalla paran la previa`() =
        runTest {
            val vm = listo(crear())
            vm.onPrevia(PistaMusica.EXHILARATE.id)
            empezarAGenerar(vm)
            assertEquals(null, vm.uiState.value.pistaSonando)
            vm.onPrevia(PistaMusica.EXHILARATE.id)
            vm.alLimpiarse()
            assertEquals(null, vm.uiState.value.pistaSonando)
        }

    // Zonas privadas

    @Test
    fun `las zonas guardadas entran en las opciones y se pueden dejar visibles en este video`() =
        runTest {
            zonas.guardar(zona("casa"))
            zonas.guardar(zona("trabajo"))
            val vm = listo(crear())
            assertEquals(2, vm.uiState.value.opciones.zonasPrivadas.size)
            vm.onZonaActiva("casa", false)
            assertEquals(1, vm.uiState.value.opciones.zonasPrivadas.size)
            assertEquals(setOf("casa"), vm.uiState.value.zonasExcluidas)
            vm.onZonaActiva("casa", true)
            assertEquals(2, vm.uiState.value.opciones.zonasPrivadas.size)
            assertTrue(
                vm.uiState.value.zonasExcluidas
                    .isEmpty(),
            )
        }

    @Test
    fun `una zona nueva o borrada en Ajustes se refleja en las opciones`() =
        runTest {
            val vm = listo(crear())
            assertTrue(
                vm.uiState.value.opciones.zonasPrivadas
                    .isEmpty(),
            )
            zonas.guardar(zona("casa"))
            advanceUntilIdle()
            assertEquals(1, vm.uiState.value.opciones.zonasPrivadas.size)
            zonas.borrar("casa")
            advanceUntilIdle()
            assertTrue(
                vm.uiState.value.opciones.zonasPrivadas
                    .isEmpty(),
            )
        }

    // Generación

    @Test
    fun `generar con wifi arranca sin preguntar y sigue el progreso hasta los videos`() =
        runTest {
            val nuevo = videoDe()
            val vm = listo(crear())
            almacen.guardados.value = listOf(nuevo)
            empezarAGenerar(vm)
            assertEquals(1, segundoPlano.lanzamientos.size)
            assertEquals(7L, segundoPlano.lanzamientos.single().idRecorrido)
            assertEquals(vm.uiState.value.opciones, segundoPlano.lanzamientos.single().opciones)
            assertEquals(false, segundoPlano.lanzamientos.single().permitirDatosMoviles)
            assertEquals(FaseRepeticion.Generando(ProgresoRepeticion.Preparando), vm.uiState.value.fase)

            paso(ProgresoRepeticion.Descargando(40, 12))
            assertEquals(FaseRepeticion.Generando(ProgresoRepeticion.Descargando(40, 12)), vm.uiState.value.fase)
            val render = ProgresoRepeticion.Renderizando(55, FormatoRender.VERTICAL_9_16)
            paso(render)
            assertEquals(FaseRepeticion.Generando(render), vm.uiState.value.fase)
            assertTrue(!vm.uiState.value.editable)

            trabajo(EstadoTrabajoRepeticion.Terminado(listOf(nuevo.ruta)))
            assertEquals(FaseRepeticion.Terminada(listOf(nuevo.ruta)), vm.uiState.value.fase)
            assertEquals(listOf(nuevo), vm.uiState.value.videos)
        }

    @Test
    fun `al abrir con una generacion en curso retoma el progreso y no limpia`() =
        runTest {
            val progreso = ProgresoRepeticion.Descargando(40, 12)
            segundoPlano.poner(EstadoTrabajoRepeticion.EnCurso(progreso))
            val vm = listo(crear())
            assertEquals(FaseRepeticion.Generando(progreso), vm.uiState.value.fase)
            assertTrue(!vm.uiState.value.editable)
            assertTrue(segundoPlano.lanzamientos.isEmpty())

            val rutas = listOf("/falso/repeticion/7/a.mp4")
            trabajo(EstadoTrabajoRepeticion.Terminado(rutas))
            assertEquals(FaseRepeticion.Terminada(rutas), vm.uiState.value.fase)
        }

    @Test
    fun `un terminado, fallido o cancelado viejo al abrir se ignora`() =
        runTest {
            listOf(
                EstadoTrabajoRepeticion.Terminado(listOf("/viejo.mp4")),
                EstadoTrabajoRepeticion.Fallido(MotivoFalloRepeticion.SIN_ESPACIO),
                EstadoTrabajoRepeticion.Cancelado,
                EstadoTrabajoRepeticion.Inactivo,
            ).forEach { viejo ->
                segundoPlano.poner(viejo)
                val vm = listo(crear())
                assertEquals(FaseRepeticion.Ajustando, vm.uiState.value.fase)
            }
            assertEquals(4, almacen.limpiezas.size)
        }

    @Test
    fun `un cancelado desde la notificacion vuelve a las opciones y recalcula`() =
        runTest {
            val vm = listo(crear())
            empezarAGenerar(vm)
            val antes = generador.preparaciones.size
            trabajo(EstadoTrabajoRepeticion.Cancelado)
            assertEquals(FaseRepeticion.Ajustando, vm.uiState.value.fase)
            assertTrue(generador.preparaciones.size > antes)
            assertTrue(segundoPlano.cancelaciones.isEmpty())
        }

    @Test
    fun `mientras genera no se cambian las opciones`() =
        runTest {
            val vm = listo(crear())
            empezarAGenerar(vm)
            vm.onFormato(FormatoVideo.LOS_DOS)
            vm.onMusica(null)
            assertEquals(FormatoVideo.VERTICAL_9_16, vm.uiState.value.opciones.formato)
            assertEquals(PistaMusica.EXHILARATE.id, vm.uiState.value.opciones.musicaId)
        }

    @Test
    fun `con datos moviles y satelite por bajar pregunta antes de generar`() =
        runTest {
            generador.preparacion = Preparacion(34, RedDisponible.DATOS_MOVILES, CalidadSatelite.BAJA_Z16)
            val vm = listo(crear())
            vm.onGenerar()
            assertEquals(FaseRepeticion.ConfirmandoDatos(34), vm.uiState.value.fase)
            assertTrue(segundoPlano.lanzamientos.isEmpty())

            vm.onConfirmarDatos(descargar = true)
            assertEquals(true, segundoPlano.lanzamientos.single().permitirDatosMoviles)
            assertTrue(vm.uiState.value.generando)
        }

    @Test
    fun `con datos moviles se puede generar sin descargar o cerrar el aviso`() =
        runTest {
            generador.preparacion = Preparacion(34, RedDisponible.DATOS_MOVILES, CalidadSatelite.BAJA_Z16)
            val vm = listo(crear())
            vm.onGenerar()
            vm.onCancelarConfirmacion()
            assertEquals(FaseRepeticion.Ajustando, vm.uiState.value.fase)
            assertTrue(segundoPlano.lanzamientos.isEmpty())

            vm.onGenerar()
            vm.onConfirmarDatos(descargar = false)
            assertEquals(false, segundoPlano.lanzamientos.single().permitirDatosMoviles)
        }

    @Test
    fun `si no falta nada no pregunta aunque haya datos moviles`() =
        runTest {
            generador.preparacion = Preparacion(0, RedDisponible.DATOS_MOVILES, CalidadSatelite.DETALLE_Z18)
            val vm = listo(crear())
            vm.onGenerar()
            assertTrue(vm.uiState.value.generando)
        }

    @Test
    fun `cancelar delega en el segundo plano y vuelve a las opciones`() =
        runTest {
            val vm = listo(crear())
            empezarAGenerar(vm)
            paso(ProgresoRepeticion.Renderizando(10, FormatoRender.VERTICAL_9_16))
            vm.onCancelar()
            assertEquals(listOf(7L), segundoPlano.cancelaciones)
            assertEquals(FaseRepeticion.Ajustando, vm.uiState.value.fase)

            // Lo que llegue después de cancelar ya no cuenta.
            trabajo(EstadoTrabajoRepeticion.Terminado(listOf("/x.mp4")))
            assertEquals(FaseRepeticion.Ajustando, vm.uiState.value.fase)
            assertTrue(vm.uiState.value.editable)
            trabajo(EstadoTrabajoRepeticion.Cancelado)
            assertEquals(FaseRepeticion.Ajustando, vm.uiState.value.fase)
        }

    @Test
    fun `cancelar sin estar generando no hace nada`() =
        runTest {
            val vm = listo(crear())
            vm.onCancelar()
            assertTrue(segundoPlano.cancelaciones.isEmpty())
        }

    @Test
    fun `un fallo del trabajo se enseña con su motivo y se puede volver a las opciones`() =
        runTest {
            val vm = listo(crear())
            empezarAGenerar(vm)
            trabajo(EstadoTrabajoRepeticion.Fallido(MotivoFalloRepeticion.SIN_ESPACIO))
            assertEquals(FaseRepeticion.Fallida(MotivoFalloRepeticion.SIN_ESPACIO), vm.uiState.value.fase)
            vm.onVolverAOpciones()
            assertEquals(FaseRepeticion.Ajustando, vm.uiState.value.fase)
        }

    @Test
    fun `una excepcion al lanzar el segundo plano acaba en fallo y no cierra la app`() =
        runTest {
            segundoPlano.errorAlLanzar = IllegalStateException("servicio no permitido")
            val vm = listo(crear())
            empezarAGenerar(vm)
            assertEquals(FaseRepeticion.Fallida(MotivoFalloRepeticion.DESCONOCIDO), vm.uiState.value.fase)
        }

    @Test
    fun `volver a las opciones tras terminar permite generar otro`() =
        runTest {
            val vm = listo(crear())
            empezarAGenerar(vm)
            trabajo(EstadoTrabajoRepeticion.Terminado(emptyList()))
            assertTrue(vm.uiState.value.fase is FaseRepeticion.Terminada)
            vm.onVolverAOpciones()
            assertTrue(vm.uiState.value.editable)
            vm.onGenerar()
            assertEquals(2, segundoPlano.lanzamientos.size)
        }

    // Videos

    @Test
    fun `lista los videos del viaje, mas recientes primero segun el almacen`() =
        runTest {
            val a = videoDe(creadoMs = 2L)
            val b = videoDe(FormatoRender.HORIZONTAL_16_9, creadoMs = 1L)
            almacen.guardados.value = listOf(a, b)
            val vm = listo(crear())
            assertEquals(listOf(a, b), vm.uiState.value.videos)
        }

    @Test
    fun `borrar un video lo quita de la lista y avisa`() =
        runTest {
            val a = videoDe(creadoMs = 2L)
            almacen.guardados.value = listOf(a, videoDe(creadoMs = 1L))
            val vm = listo(crear())
            vm.onBorrar(a)
            advanceUntilIdle()
            assertEquals(listOf(a), almacen.borrados)
            assertEquals(1, vm.uiState.value.videos.size)
            assertEquals(MensajeRepeticion.BORRADO, vm.uiState.value.mensaje)
            vm.onMensajeVisto()
            assertNull(vm.uiState.value.mensaje)
        }

    @Test
    fun `si no se puede borrar no cambia nada ni avisa`() =
        runTest {
            val a = videoDe()
            almacen.guardados.value = listOf(a)
            almacen.puedeBorrar = false
            val vm = listo(crear())
            vm.onBorrar(a)
            advanceUntilIdle()
            assertEquals(listOf(a), vm.uiState.value.videos)
            assertNull(vm.uiState.value.mensaje)
        }

    @Test
    fun `guardar en la galeria avisa del resultado`() =
        runTest {
            val a = videoDe()
            val vm = listo(crear())
            vm.onGuardarEnGaleria(a)
            advanceUntilIdle()
            assertEquals(listOf(a), galeria.guardados)
            assertEquals(MensajeRepeticion.GUARDADO, vm.uiState.value.mensaje)

            galeria.resultado = false
            vm.onGuardarEnGaleria(a)
            advanceUntilIdle()
            assertEquals(MensajeRepeticion.GUARDADO_ERROR, vm.uiState.value.mensaje)
        }
}
