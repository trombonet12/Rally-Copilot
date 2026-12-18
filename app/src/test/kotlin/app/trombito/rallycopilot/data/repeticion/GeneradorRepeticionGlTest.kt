package app.trombito.rallycopilot.data.repeticion

import app.trombito.rallycopilot.data.repeticion.audio.FraseVoz
import app.trombito.rallycopilot.data.repeticion.corredor.PlanCorredor
import app.trombito.rallycopilot.data.repeticion.corredor.ResultadoCorredor
import app.trombito.rallycopilot.domain.repeticion.AlmacenVideosRepeticion
import app.trombito.rallycopilot.domain.repeticion.CalidadSatelite
import app.trombito.rallycopilot.domain.repeticion.MotivoFalloRepeticion
import app.trombito.rallycopilot.domain.repeticion.PistaMusica
import app.trombito.rallycopilot.domain.repeticion.ProgresoRepeticion
import app.trombito.rallycopilot.domain.repeticion.RedDisponible
import app.trombito.rallycopilot.domain.repeticion.VideoRepeticion
import app.trombito.rallycopilot.motor.geo.FuenteAltura
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Tesela
import app.trombito.rallycopilot.motor.repeticion.DatosViaje
import app.trombito.rallycopilot.motor.repeticion.DuracionVideo
import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import app.trombito.rallycopilot.motor.repeticion.FormatoVideo
import app.trombito.rallycopilot.motor.repeticion.GuionRepeticion
import app.trombito.rallycopilot.motor.repeticion.NotaViaje
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import app.trombito.rallycopilot.motor.repeticion.PuntoViaje
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.coroutines.coroutineContext

private class AlmacenFalso(
    private val carpeta: File,
) : AlmacenVideosRepeticion {
    override fun directorioDe(idRecorrido: Long): String = carpeta.absolutePath

    override suspend fun listar(idRecorrido: Long): List<VideoRepeticion> = emptyList()

    override suspend fun borrar(video: VideoRepeticion): Boolean = false
}

private class CargadorFalso(
    var viaje: ViajeParaVideo?,
) : CargadorViaje {
    override suspend fun puntos(idRecorrido: Long): List<PuntoViaje>? = viaje?.viaje?.puntos

    override suspend fun cargar(idRecorrido: Long): ViajeParaVideo? = viaje
}

private class CorredorFalso(
    var plan: PlanCorredor = PlanCorredor(emptyList(), 0L, emptyMap()),
) : CorredorSatelite {
    var descargas = 0
    var destacadosPedidos: List<PuntoGeo> = emptyList()
    var datosPermitidos: Boolean? = null
    var redActual = RedDisponible.WIFI

    override fun planificar(
        ruta: List<PuntoGeo>,
        destacados: List<PuntoGeo>,
    ): PlanCorredor {
        destacadosPedidos = destacados
        return plan
    }

    override fun calidadSinDescargar(plan: PlanCorredor): CalidadSatelite =
        if (plan.vacio) CalidadSatelite.DETALLE_Z18 else CalidadSatelite.BAJA_Z16

    override fun red(): RedDisponible = redActual

    override suspend fun descargar(
        plan: PlanCorredor,
        permitirDatosMoviles: Boolean,
        alProgreso: suspend (hechas: Int, totales: Int) -> Unit,
    ): ResultadoCorredor {
        descargas++
        datosPermitidos = permitirDatosMoviles
        for (i in 1..plan.faltantes.size) alProgreso(i, plan.faltantes.size)
        return ResultadoCorredor.Completo(plan.faltantes.size, 0)
    }
}

private class RenderFalso : RenderVideo {
    val escalas = ArrayList<Float>()
    val guiones = ArrayList<GuionRepeticion>()
    val relieves = ArrayList<File?>()
    var fallarA: ((Float) -> Throwable?) = { null }
    var alFotograma: (Int) -> Unit = {}

    override fun renderizar(
        guion: GuionRepeticion,
        datos: DatosRender,
        salida: File,
        escala: Float,
        alProgreso: (Int) -> Unit,
        cancelado: () -> Boolean,
    ) {
        escalas += escala
        guiones += guion
        relieves += datos.relieve
        fallarA(escala)?.let { throw it }
        salida.writeText("video $escala")
        for (pct in 0..100 step 10) {
            if (cancelado()) {
                salida.delete()
                throw CancellationException("Render cancelado")
            }
            alFotograma(pct)
            alProgreso(pct)
        }
    }
}

private class MezcladorFalso : MezcladorMusica {
    var llamadas = 0
    var ultimaPista: PistaMusica? = null
    var ultimaDuracion = 0.0
    var fallar = false
    var fallarConVoz = false

    var ultimasVoces: List<FraseVoz> = emptyList()

    override suspend fun mezclar(
        videoSinAudio: File,
        pista: PistaMusica?,
        voces: List<FraseVoz>,
        duracionS: Double,
        salida: File,
        cancelado: () -> Boolean,
    ) {
        llamadas++
        ultimaPista = pista
        ultimasVoces = voces
        ultimaDuracion = duracionS
        salida.writeText("mezcla ${videoSinAudio.readText()}")
        check(!fallar) { "no se pudo mezclar" }
        check(!(fallarConVoz && voces.isNotEmpty())) { "no se pudo sintetizar" }
    }
}

class GeneradorRepeticionGlTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    private lateinit var dir: File
    private val plano = FuenteAltura { _, _ -> 100.0 }
    private var relieveDisponible = true
    private var archivoRelieve: File? = null
    private val cargador = CargadorFalso(null)
    private val corredor = CorredorFalso()
    private val render = RenderFalso()
    private val mezclador = MezcladorFalso()
    private var reloj = 1_700_000_000_000L

    private val relieve =
        object : RelieveViaje {
            override fun abrir(ruta: List<PuntoGeo>): RelieveAbierto? =
                if (relieveDisponible) {
                    object : RelieveAbierto {
                        override val altura: FuenteAltura = plano
                        override val archivo: File? = archivoRelieve

                        override fun close() = Unit
                    }
                } else {
                    null
                }
        }

    private fun generador() =
        GeneradorRepeticionGl(
            cargador,
            relieve,
            corredor,
            render,
            mezclador,
            AlmacenFalso(dir),
            Dispatchers.Unconfined,
        ) {
            reloj++
        }

    /** 3 km casi rectos al norte de Mallorca, un punto cada 10 s a 10 m/s... (300 puntos). */
    private fun viaje(): ViajeParaVideo {
        val puntos =
            List(301) { PuntoViaje(39.7 + it * 10.0 / 111_320.0, 2.9 + it * 0.000_004, 1_000_000L + it * 1_000L, 10.0) }
        return ViajeParaVideo(DatosViaje(id = 7L, puntos = puntos), inicioEpochMs = 1_000_000L)
    }

    private val corta = OpcionesRepeticion(duracion = DuracionVideo.CORTA_30)

    @Before
    fun preparar() {
        dir = carpeta.newFolder("repeticion")
        cargador.viaje = viaje()
    }

    private fun generar(
        opciones: OpcionesRepeticion = corta,
        datos: Boolean = false,
    ) = runBlocking { generador().generar(7L, opciones, datos).toList() }

    private fun archivos() =
        dir
            .listFiles()
            .orEmpty()
            .map { it.name }
            .sorted()

    @Test
    fun `genera un video vertical y lo deja con su nombre sin temporales`() {
        val pasos = generar()
        assertEquals(ProgresoRepeticion.Preparando, pasos.first())
        val fin = pasos.last() as ProgresoRepeticion.Terminado
        assertEquals(1, fin.rutas.size)
        val nombre = File(fin.rutas.single()).name
        assertTrue(nombre, Regex("repeticion_vertical_\\d+\\.mp4").matches(nombre))
        assertEquals(listOf(nombre), archivos())
        val render = pasos.filterIsInstance<ProgresoRepeticion.Renderizando>()
        assertTrue(render.isNotEmpty())
        assertEquals(100, render.last().porcentaje)
        assertTrue(render.all { it.formato == FormatoRender.VERTICAL_9_16 && it.indice == 1 && it.total == 1 })
        assertEquals(render.map { it.porcentaje }, render.map { it.porcentaje }.sorted())
        assertEquals(listOf(1f), this.render.escalas)
    }

    @Test
    fun `los dos formatos generan dos videos en orden`() {
        val pasos = generar(corta.copy(formato = FormatoVideo.LOS_DOS))
        val fin = pasos.last() as ProgresoRepeticion.Terminado
        assertEquals(2, fin.rutas.size)
        val nombres = fin.rutas.map { File(it).name }
        assertTrue(nombres[0].startsWith("repeticion_vertical_"))
        assertTrue(nombres[1].startsWith("repeticion_horizontal_"))
        val render = pasos.filterIsInstance<ProgresoRepeticion.Renderizando>()
        assertEquals(setOf(1 to 2, 2 to 2), render.map { it.indice to it.total }.toSet())
        assertEquals(2, archivos().size)
        assertEquals(
            listOf(FormatoRender.VERTICAL_9_16, FormatoRender.HORIZONTAL_16_9),
            this.render.guiones.map { it.formato },
        )
    }

    @Test
    fun `descarga el corredor antes de renderizar y respeta los datos moviles`() {
        corredor.plan = PlanCorredor(List(4) { Tesela(18, it, 5) }, 8_000_000L, mapOf(18 to 4))
        val pasos = generar(datos = true)
        val descargas = pasos.filterIsInstance<ProgresoRepeticion.Descargando>()
        assertTrue(descargas.isNotEmpty())
        assertEquals(8, descargas.first().megabytesRestantes)
        assertEquals(100, descargas.last().porcentaje)
        assertEquals(0, descargas.last().megabytesRestantes)
        assertEquals(1, corredor.descargas)
        assertEquals(true, corredor.datosPermitidos)
        val primerRender = pasos.indexOfFirst { it is ProgresoRepeticion.Renderizando }
        assertTrue(pasos.indexOf(descargas.last()) < primerRender)
    }

    @Test
    fun `sin nada que descargar no emite descarga ni llama al descargador`() {
        val pasos = generar()
        assertTrue(pasos.none { it is ProgresoRepeticion.Descargando })
        assertEquals(0, corredor.descargas)
    }

    @Test
    fun `un viaje que no existe da fallo y no deja archivos`() {
        cargador.viaje = null
        assertEquals(
            listOf(ProgresoRepeticion.Preparando, ProgresoRepeticion.Fallo(MotivoFalloRepeticion.VIAJE_NO_ENCONTRADO)),
            generar(),
        )
        assertTrue(archivos().isEmpty())
    }

    @Test
    fun `sin relieve instalado da fallo de descarga`() {
        relieveDisponible = false
        assertEquals(ProgresoRepeticion.Fallo(MotivoFalloRepeticion.DESCARGA), generar().last())
        assertTrue(render.escalas.isEmpty())
    }

    @Test
    fun `un recorte que se come la ruta da fallo de viaje`() {
        val pasos = generar(corta.copy(recorteInicioM = 2_000.0, recorteFinM = 2_000.0))
        assertEquals(ProgresoRepeticion.Fallo(MotivoFalloRepeticion.VIAJE_NO_ENCONTRADO), pasos.last())
    }

    @Test
    fun `si el codificador falla a resolucion completa reintenta a 720p`() {
        render.fallarA = { if (it == 1f) IllegalStateException("codec") else null }
        val pasos = generar()
        assertTrue(pasos.last() is ProgresoRepeticion.Terminado)
        assertEquals(2, render.escalas.size)
        assertEquals(1f, render.escalas[0], 0f)
        assertEquals(2f / 3f, render.escalas[1], 0.001f)
        assertEquals(1, archivos().size)
    }

    @Test
    fun `si tambien falla el reintento da fallo de codificador y borra los temporales`() {
        render.fallarA = { IllegalStateException("codec") }
        val pasos = generar()
        assertEquals(ProgresoRepeticion.Fallo(MotivoFalloRepeticion.CODIFICADOR), pasos.last())
        assertTrue(archivos().isEmpty())
    }

    @Test
    fun `cancelar a mitad del render acaba el flujo sin resultado y sin archivos`() {
        val g = generador()
        render.alFotograma = { if (it == 40) g.cancelar() }
        val pasos = runBlocking { g.generar(7L, corta, false).toList() }
        assertTrue(pasos.none { it is ProgresoRepeticion.Terminado || it is ProgresoRepeticion.Fallo })
        assertTrue(pasos.last() is ProgresoRepeticion.Renderizando)
        assertTrue((pasos.last() as ProgresoRepeticion.Renderizando).porcentaje < 100)
        assertTrue(archivos().isEmpty())
    }

    @Test
    fun `cancelar el cobro del flujo detiene el render y borra los temporales`() {
        val g = generador()
        var ultimoPorcentaje = 0
        runBlocking {
            val cobro =
                launch(Dispatchers.Unconfined) {
                    val propio = coroutineContext.job
                    render.alFotograma = {
                        ultimoPorcentaje = it
                        if (it == 40) propio.cancel()
                    }
                    g.generar(7L, corta, false).toList()
                }
            cobro.join()
            assertTrue(cobro.isCancelled)
        }
        assertEquals(40, ultimoPorcentaje)
        assertTrue(archivos().isEmpty())
    }

    @Test
    fun `con musica mezcla la pista con la duracion del guion y renombra la mezcla`() {
        val pasos = generar(corta.copy(musicaId = PistaMusica.FLUX_ROCKER.id))
        val fin = pasos.last() as ProgresoRepeticion.Terminado
        assertEquals(1, mezclador.llamadas)
        assertEquals(PistaMusica.FLUX_ROCKER, mezclador.ultimaPista)
        assertEquals(30.0, mezclador.ultimaDuracion, 0.0)
        assertTrue(File(fin.rutas.single()).readText().startsWith("mezcla"))
        assertEquals(1, archivos().size)
    }

    @Test
    fun `si la musica no se puede mezclar el video sale sin ella`() {
        mezclador.fallar = true
        val pasos = generar(corta.copy(musicaId = PistaMusica.WAR_AROUND_US.id))
        val fin = pasos.last() as ProgresoRepeticion.Terminado
        assertTrue(File(fin.rutas.single()).readText().startsWith("video"))
        assertEquals(1, archivos().size)
    }

    private fun viajeConCurva(): ViajeParaVideo {
        val base = viaje()
        val nota = NotaViaje(tiempoMs = 1_150_000L, texto = "izquierda 1 larga", grado = 1)
        return ViajeParaVideo(base.viaje.copy(notas = listOf(nota)), base.inicioEpochMs)
    }

    @Test
    fun `con voz del copiloto y una curva destacada se mezcla la frase aunque no haya musica`() {
        cargador.viaje = viajeConCurva()
        generar()
        assertEquals(1, mezclador.llamadas)
        assertEquals(null, mezclador.ultimaPista)
        assertEquals(listOf("izquierda uno larga"), mezclador.ultimasVoces.map { it.texto })
    }

    @Test
    fun `sin la opcion de voz no se pide ninguna frase`() {
        cargador.viaje = viajeConCurva()
        generar(corta.copy(vozCopiloto = false))
        assertEquals(0, mezclador.llamadas)
    }

    @Test
    fun `si la voz falla pero hay musica se reintenta solo con la musica`() {
        cargador.viaje = viajeConCurva()
        mezclador.fallarConVoz = true
        val pasos = generar(corta.copy(musicaId = PistaMusica.WAR_AROUND_US.id))
        val fin = pasos.last() as ProgresoRepeticion.Terminado
        assertEquals(2, mezclador.llamadas)
        assertTrue(mezclador.ultimasVoces.isEmpty())
        assertTrue(File(fin.rutas.single()).readText().startsWith("mezcla"))
    }

    @Test
    fun `el render recibe el archivo de relieve con el que se hizo el guion`() {
        archivoRelieve = File(dir, "relieve-corredor.pmtiles")
        generar()
        assertEquals(listOf<File?>(archivoRelieve), render.relieves)
    }

    @Test
    fun `sin corredor el render recibe null y usa el relieve de Mallorca`() {
        generar()
        assertEquals(listOf<File?>(null), render.relieves)
    }

    @Test
    fun `sin musica no se llama al mezclador`() {
        generar()
        assertEquals(0, mezclador.llamadas)
    }

    @Test
    fun `los temporales nunca acaban en mp4 ni se confunden con un video`() {
        val vistos = ArrayList<String>()
        render.alFotograma = { vistos += dir.listFiles().orEmpty().map { it.name } }
        generar(corta.copy(musicaId = PistaMusica.HEROIC_CHARGE.id))
        val temporales = vistos.filter { !it.endsWith(".mp4") }
        assertTrue(temporales.isNotEmpty() && temporales.all { it.endsWith(".tmp") })
        assertTrue(vistos.none { it.endsWith(".mp4") })
    }

    @Test
    fun `preparar dice lo que falta, la red, la calidad y la duracion`() {
        corredor.plan = PlanCorredor(List(3) { Tesela(18, it, 5) }, 34_500_000L, mapOf(18 to 3))
        corredor.redActual = RedDisponible.DATOS_MOVILES
        val prep = runBlocking { generador().preparar(7L, corta) }
        assertEquals(35, prep.megabytesFaltantes)
        assertEquals(RedDisponible.DATOS_MOVILES, prep.red)
        assertEquals(CalidadSatelite.BAJA_Z16, prep.calidadSinRed)
        assertEquals(30, prep.duracionVideoS)
        assertNotNull(prep.longitudViajeM)
        assertEquals(3_000.0, prep.longitudViajeM!!, 60.0)
        assertTrue(prep.disponible)
    }

    @Test
    fun `preparar cuenta tambien el z19 de los destacados, uno cada 8 s de video por la intensidad`() {
        runBlocking { generador().preparar(7L, corta) }
        assertEquals(3, corredor.destacadosPedidos.size)
        runBlocking { generador().preparar(7L, corta.copy(intensidadDestacados = 2.0)) }
        assertEquals(7, corredor.destacadosPedidos.size)
        runBlocking { generador().preparar(7L, corta.copy(intensidadDestacados = 0.0)) }
        assertTrue(corredor.destacadosPedidos.isEmpty())
    }

    @Test
    fun `preparar sin faltantes no pide megas y con duracion automatica la saca de los km`() {
        val prep = runBlocking { generador().preparar(7L, OpcionesRepeticion()) }
        assertEquals(0, prep.megabytesFaltantes)
        assertEquals(CalidadSatelite.DETALLE_Z18, prep.calidadSinRed)
        assertEquals(30, prep.duracionVideoS) // 3 km: 20 + 0,8 x 3 = 22,4, acotado a 30
        assertFalse(prep.megabytesFaltantes > 0)
    }

    @Test
    fun `preparar de un viaje inexistente no inventa duracion ni longitud`() {
        cargador.viaje = null
        val prep = runBlocking { generador().preparar(7L, corta) }
        assertEquals(0, prep.megabytesFaltantes)
        assertEquals(null, prep.duracionVideoS)
        assertEquals(null, prep.longitudViajeM)
    }
}
