package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.comunidad.AmigoEnCelda
import app.trombito.rallycopilot.domain.comunidad.MiembroEnCelda
import app.trombito.rallycopilot.domain.comunidad.MiembrosEnCelda
import app.trombito.rallycopilot.domain.comunidad.ProveedorFantasmaAmigo
import app.trombito.rallycopilot.domain.comunidad.ProveedorFantasmasGrupo
import app.trombito.rallycopilot.domain.tramos.AmigoFantasma
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.ParcialCrono
import app.trombito.rallycopilot.domain.tramos.ProveedorCrono
import app.trombito.rallycopilot.domain.tramos.ResultadoCrono
import app.trombito.rallycopilot.domain.tramos.TipoCorte
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.domain.tramos.TramoCronometrado
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.BASE_CHARLA_MS
import app.trombito.rallycopilot.motor.tramos.CharlaFantasma
import app.trombito.rallycopilot.motor.tramos.FrasesCharla
import app.trombito.rallycopilot.motor.tramos.MotivoCharla
import app.trombito.rallycopilot.motor.tramos.PosicionFantasma
import app.trombito.rallycopilot.motor.tramos.QuienHabla
import app.trombito.rallycopilot.motor.tramos.TOPE_CHARLA_MS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

private class ProveedorCronoFalso : ProveedorCrono {
    val estado = MutableStateFlow<CronoEnCurso?>(null)
    override val crono: StateFlow<CronoEnCurso?> = estado
}

private class ProveedorGrupoFalso : ProveedorFantasmasGrupo {
    val estado = MutableStateFlow<MiembrosEnCelda?>(null)
    override val miembros: StateFlow<MiembrosEnCelda?> = estado
}

private class ProveedorAmigoFalso : ProveedorFantasmaAmigo {
    val estado = MutableStateFlow<AmigoEnCelda?>(null)
    override val amigo: StateFlow<AmigoEnCelda?> = estado
}

@OptIn(ExperimentalCoroutinesApi::class)
class CharlaFantasmasViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val proveedor = ProveedorCronoFalso()
    private lateinit var viewModel: CharlaFantasmasViewModel
    private val posicionRecord = PosicionFantasma(PuntoGeo(39.7, 2.9), 90.0, 500.0)

    @Before
    fun preparar() {
        Dispatchers.setMain(dispatcher)
        viewModel = CharlaFantasmasViewModel(proveedor, CharlaFantasma(Random(1)))
    }

    @After
    fun limpiar() {
        Dispatchers.resetMain()
    }

    private fun crono(
        tiempoMs: Long = 10_000L,
        enMarcha: Boolean = true,
        deltaMs: Long? = -1_000L,
        fantasmas: List<FantasmaEnCurso> = listOf(FantasmaEnCurso(TipoFantasma.RECORD, posicionRecord)),
        parciales: List<ParcialCrono> = emptyList(),
    ) = CronoEnCurso(
        tramo = TramoCronometrado("t1", null, 4_000.0, 3_990.0, emptyList(), emptyList()),
        transcurridoMs = tiempoMs,
        actualizadoEnMs = 1L,
        progresoM = 100.0,
        deltaMs = deltaMs,
        parciales = parciales,
        hayMejorPasada = true,
        resultado = null,
        enMarcha = enMarcha,
        fantasmas = fantasmas,
    )

    private fun avanzar(ms: Long) {
        dispatcher.scheduler.advanceTimeBy(ms)
        dispatcher.scheduler.runCurrent()
    }

    @Test
    fun `sin cronometro no habla nadie`() {
        assertNull(viewModel.charla.value)
        proveedor.estado.value = crono().copy(tramo = null)
        assertNull(viewModel.charla.value)
    }

    @Test
    fun `al dar la salida habla el record anclado a su posicion`() {
        proveedor.estado.value = crono(tiempoMs = 0L, enMarcha = false)
        assertNull(viewModel.charla.value)
        proveedor.estado.value = crono(tiempoMs = 0L)
        val charla = viewModel.charla.value
        assertNotNull(charla)
        assertEquals(TipoFantasma.RECORD, charla?.tipo)
        assertEquals(posicionRecord.punto, charla?.ancla)
        assertTrue(charla!!.texto in FrasesCharla.de(QuienHabla.RECORD, MotivoCharla.SALIDA, false))
    }

    @Test
    fun `el bocadillo se retira solo al acabar su duracion`() {
        proveedor.estado.value = crono(tiempoMs = 0L, enMarcha = false)
        proveedor.estado.value = crono(tiempoMs = 0L)
        assertNotNull(viewModel.charla.value)
        avanzar(BASE_CHARLA_MS - 100)
        assertNotNull(viewModel.charla.value)
        avanzar(TOPE_CHARLA_MS)
        assertNull(viewModel.charla.value)
    }

    @Test
    fun `un adelantamiento sustituye al bocadillo anterior sin que haya dos`() {
        proveedor.estado.value = crono(tiempoMs = 0L, enMarcha = false)
        proveedor.estado.value = crono(tiempoMs = 0L)
        val salida = viewModel.charla.value
        proveedor.estado.value = crono(tiempoMs = 5_000L, deltaMs = -800L)
        // Pasados 20 s desde que habló en la salida, el récord vuelve a poder hablar: al pasarte, lo dice.
        proveedor.estado.value = crono(tiempoMs = 25_000L, deltaMs = 600L)
        val adelanta = viewModel.charla.value
        assertNotNull(adelanta)
        assertTrue(adelanta!!.texto in FrasesCharla.de(QuienHabla.RECORD, MotivoCharla.TE_ADELANTA, false))
        assertTrue(salida != adelanta)
    }

    @Test
    fun `al cerrar un sector habla un fantasma`() {
        proveedor.estado.value = crono(tiempoMs = 5_000L)
        val sector = ParcialCrono(TipoCorte.SECTOR, 1, 1_000.0, 60_000L, 60_000L, -500L, -500L)
        proveedor.estado.value = crono(tiempoMs = 6_000L, parciales = listOf(sector))
        val charla = viewModel.charla.value
        assertNotNull(charla)
        assertTrue(charla!!.texto in FrasesCharla.de(QuienHabla.RECORD, MotivoCharla.SECTOR, true))
    }

    @Test
    fun `en la meta habla aunque el fantasma ya no este y queda anclado donde se vio`() {
        proveedor.estado.value = crono(tiempoMs = 100_000L, deltaMs = -400L)
        val meta = ResultadoCrono(150_000L, -300L, true, 150_300L)
        proveedor.estado.value = crono(tiempoMs = 150_000L, fantasmas = emptyList()).copy(resultado = meta)
        val charla = viewModel.charla.value
        assertNotNull(charla)
        assertTrue(charla!!.texto in FrasesCharla.de(QuienHabla.RECORD, MotivoCharla.META, true))
        assertEquals(posicionRecord.punto, charla.ancla)
    }

    @Test
    fun `un bocadillo sin fantasma visible recibe su ancla cuando aparece`() {
        proveedor.estado.value = crono(tiempoMs = 0L, enMarcha = false, fantasmas = emptyList())
        proveedor.estado.value = crono(tiempoMs = 0L, fantasmas = emptyList())
        assertNull(viewModel.charla.value?.ancla)
        assertNotNull(viewModel.charla.value)
        proveedor.estado.value = crono(tiempoMs = 1_000L)
        assertEquals(posicionRecord.punto, viewModel.charla.value?.ancla)
    }

    @Test
    fun `sin conduccion se cierra el bocadillo`() {
        proveedor.estado.value = crono(tiempoMs = 0L, enMarcha = false)
        proveedor.estado.value = crono(tiempoMs = 0L)
        assertNotNull(viewModel.charla.value)
        proveedor.estado.value = null
        assertNull(viewModel.charla.value)
    }

    // --- El fantasma del amigo (celda de la rejilla en curso) --------------------------------------------------------

    private val amigos = ProveedorAmigoFalso()
    private val colorPep = 0xFF3366CC.toInt()
    private val posicionAmigo = PuntoGeo(39.6, 2.7)

    private fun conAmigos() =
        CharlaFantasmasViewModel(proveedor, CharlaFantasma(Random(1)), amigos, CharlaFantasma(Random(2)))

    private fun amigoEn(
        distanciaM: Double,
        parcialMs: Long,
        deltaMs: Long? = -1_000L,
    ) = AmigoEnCelda(
        celdaId = "es.07.ma-10.c.001",
        fantasma =
            FantasmaEnCurso(
                TipoFantasma.AMIGO,
                PosicionFantasma(posicionAmigo, 90.0, distanciaM + 100.0),
                AmigoFantasma("bbbbbbbbbbbbbbbb", "Pep", colorPep),
            ),
        deltaMs = deltaMs,
        distanciaM = distanciaM,
        longitudM = 2_000.0,
        parcialMs = parcialMs,
    )

    @Test
    fun `un amigo que aparece al empezar la celda saluda con su nombre, su color y anclado a el`() {
        val vm = conAmigos()
        amigos.estado.value = amigoEn(50.0, 5_000L)
        val charla = vm.charla.value
        assertNotNull(charla)
        assertEquals(TipoFantasma.AMIGO, charla?.tipo)
        assertEquals(colorPep, charla?.color)
        assertEquals(posicionAmigo, charla?.ancla)
        assertTrue(charla!!.texto.endsWith(" —Pep"))
        val frase = charla.texto.removeSuffix(" —Pep")
        assertTrue(frase in FrasesCharla.de(QuienHabla.AMIGO, MotivoCharla.SALIDA, false))
    }

    @Test
    fun `un amigo que aparece a mitad de celda no saluda y el bocadillo se retira solo`() {
        val vm = conAmigos()
        amigos.estado.value = amigoEn(1_500.0, 60_000L)
        assertNull(vm.charla.value)
        amigos.estado.value = null
        assertNull(vm.charla.value)

        amigos.estado.value = amigoEn(50.0, 5_000L)
        assertNotNull(vm.charla.value)
        avanzar(TOPE_CHARLA_MS + 100)
        assertNull(vm.charla.value)
    }

    @Test
    fun `el amigo no pisa un bocadillo que ya esta en el mapa`() {
        val vm = conAmigos()
        proveedor.estado.value = crono(tiempoMs = 0L, enMarcha = false)
        proveedor.estado.value = crono(tiempoMs = 0L)
        assertEquals(TipoFantasma.RECORD, vm.charla.value?.tipo)
        amigos.estado.value = amigoEn(50.0, 5_000L)
        assertEquals(TipoFantasma.RECORD, vm.charla.value?.tipo)
    }

    @Test
    fun `al acabar la celda el amigo habla en la meta desde donde se le vio`() {
        val vm = conAmigos()
        amigos.estado.value = amigoEn(1_000.0, 50_000L)
        avanzar(TOPE_CHARLA_MS + 100)
        amigos.estado.value = amigoEn(1_950.0, 98_000L, deltaMs = -400L)
        amigos.estado.value = null
        val charla = vm.charla.value
        assertNotNull(charla)
        assertEquals(TipoFantasma.AMIGO, charla?.tipo)
        assertEquals(posicionAmigo, charla?.ancla)
        assertTrue(charla!!.texto.removeSuffix(" —Pep") in FrasesCharla.de(QuienHabla.AMIGO, MotivoCharla.META, true))
    }

    // --- Los demás miembros del grupo: hablan con su propio motor, firmados, de uno en uno ---------------------------

    private val grupo = ProveedorGrupoFalso()
    private var ahoraMs = 1_000L
    private val colorAna = 0xFFCC6633.toInt()
    private val posicionAna = PuntoGeo(39.5, 2.6)
    private val posicionLuis = PuntoGeo(39.4, 2.5)

    private fun conGrupo() =
        CharlaFantasmasViewModel(
            proveedor,
            CharlaFantasma(Random(1)),
            amigos,
            CharlaFantasma(Random(2)),
            grupo,
            CharlaMiembros(reloj = { ahoraMs }, nuevoMotor = { CharlaFantasma(Random(3), historial = it) }),
        )

    private fun miembro(
        autor: String,
        nombre: String,
        punto: PuntoGeo,
        deltaMs: Long? = -1_000L,
        color: Int = colorAna,
    ) = MiembroEnCelda(
        FantasmaEnCurso(
            TipoFantasma.AMIGO,
            PosicionFantasma(punto, 90.0, 700.0),
            AmigoFantasma(autor, nombre, color),
        ),
        deltaMs,
    )

    private fun celda(
        distanciaM: Double,
        vararg miembros: MiembroEnCelda,
    ) = MiembrosEnCelda("es.07.ma-10.c.001", distanciaM, miembros.toList())

    private fun ana(deltaMs: Long? = -1_000L) = miembro("aaaaaaaaaaaaaaaa", "Ana", posicionAna, deltaMs)

    private fun luis(deltaMs: Long? = -1_000L) =
        miembro("cccccccccccccccc", "Luis", posicionLuis, deltaMs, color = 0xFF22AA55.toInt())

    @Test
    fun `un miembro del grupo habla con su nombre, su color y anclado a el`() {
        val vm = conGrupo()
        grupo.estado.value = celda(50.0, ana())
        val charla = vm.charla.value
        assertNotNull(charla)
        assertEquals(TipoFantasma.AMIGO, charla?.tipo)
        assertEquals("aaaaaaaaaaaaaaaa", charla?.autor)
        assertEquals(colorAna, charla?.color)
        assertEquals(posicionAna, charla?.ancla)
        assertTrue(charla!!.texto.endsWith(" —Ana"))
        val frases = FrasesCharla.de(QuienHabla.AMIGO, MotivoCharla.SALIDA, false)
        assertTrue(charla.texto.removeSuffix(" —Ana") in frases)
    }

    @Test
    fun `varios miembros hablan de uno en uno, sin pisarse, y cada uno con lo suyo`() {
        val vm = conGrupo()
        grupo.estado.value = celda(50.0, ana(), luis())
        // Solo habla uno (el primero): el otro se queda callado aunque también salude.
        assertEquals("aaaaaaaaaaaaaaaa", vm.charla.value?.autor)
        val texto = vm.charla.value?.texto
        // Con el bocadillo de Ana en el mapa, Luis pasa a Ana pero no lo pisa.
        grupo.estado.value = celda(60.0, ana(), luis(800L))
        assertEquals(texto, vm.charla.value?.texto)
        // Al retirarse y pasar el respiro, Luis habla (cruza de nuevo) y Ana, que habló antes, no.
        avanzar(TOPE_CHARLA_MS + 100)
        assertNull(vm.charla.value)
        ahoraMs += 30_000L
        grupo.estado.value = celda(70.0, ana(), luis(-800L))
        val deLuis = vm.charla.value
        assertEquals("cccccccccccccccc", deLuis?.autor)
        assertEquals(posicionLuis, deLuis?.ancla)
        assertTrue(deLuis!!.texto.endsWith(" —Luis"))
        val frases = FrasesCharla.de(QuienHabla.AMIGO, MotivoCharla.LO_ADELANTAS, true)
        assertTrue(deLuis.texto.removeSuffix(" —Luis") in frases)
    }

    @Test
    fun `tras retirarse un bocadillo los miembros esperan un respiro antes de hablar`() {
        val vm = conGrupo()
        grupo.estado.value = celda(50.0, ana(), luis())
        avanzar(TOPE_CHARLA_MS + 100)
        assertNull(vm.charla.value)
        // Justo al retirarse otro, Luis cruza pero se calla.
        grupo.estado.value = celda(60.0, ana(), luis(800L))
        assertNull(vm.charla.value)
        ahoraMs += 4_000L
        grupo.estado.value = celda(70.0, ana(), luis(-800L))
        assertEquals("cccccccccccccccc", vm.charla.value?.autor)
    }

    @Test
    fun `el lider o rival no habla dos veces por estar tambien en el grupo`() {
        val vm = conGrupo()
        amigos.estado.value = amigoEn(50.0, 5_000L)
        assertEquals("bbbbbbbbbbbbbbbb", vm.charla.value?.autor)
        avanzar(TOPE_CHARLA_MS + 100)
        ahoraMs += 30_000L
        // Pep ya habla por su camino: el grupo, con solo él dentro, no lo duplica.
        grupo.estado.value = celda(60.0, miembro("bbbbbbbbbbbbbbbb", "Pep", posicionAmigo))
        assertNull(vm.charla.value)
    }

    @Test
    fun `cada miembro habla anclado a si mismo y al acabar la celda se les olvida`() {
        val vm = conGrupo()
        grupo.estado.value = celda(50.0, luis())
        assertEquals(posicionLuis, vm.charla.value?.ancla)
        avanzar(TOPE_CHARLA_MS + 100)
        grupo.estado.value = null
        ahoraMs += 30_000L
        // Otra celda: Luis vuelve a saludar (empieza de cero).
        grupo.estado.value = celda(40.0, luis()).copy(celdaId = "es.07.ma-10.c.002")
        assertEquals("cccccccccccccccc", vm.charla.value?.autor)
    }

    @Test
    fun `el fantasma comenta una frenada fuerte que se deduce de su posicion`() {
        fun conDistancia(
            tiempoMs: Long,
            distanciaM: Double,
        ) = crono(
            tiempoMs = tiempoMs,
            fantasmas = listOf(FantasmaEnCurso(TipoFantasma.RECORD, PosicionFantasma(posicionAmigo, 90.0, distanciaM))),
        )
        proveedor.estado.value = conDistancia(10_000L, 500.0)
        // 90 km/h, 90 km/h y, de golpe, unos 29 km/h.
        proveedor.estado.value = conDistancia(11_000L, 525.0)
        proveedor.estado.value = conDistancia(12_000L, 550.0)
        assertNull(viewModel.charla.value)
        proveedor.estado.value = conDistancia(13_000L, 558.0)
        val charla = viewModel.charla.value
        assertNotNull(charla)
        assertEquals(TipoFantasma.RECORD, charla?.tipo)
        assertTrue(charla!!.texto in FrasesCharla.de(QuienHabla.RECORD, MotivoCharla.FRENADA, false))
    }

    @Test
    fun `si la celda se acaba lejos de la meta el amigo se calla`() {
        val vm = conAmigos()
        amigos.estado.value = amigoEn(500.0, 25_000L)
        amigos.estado.value = null
        assertNull(vm.charla.value)
    }
}
