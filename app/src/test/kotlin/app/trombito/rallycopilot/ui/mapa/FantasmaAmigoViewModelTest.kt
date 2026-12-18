package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.comunidad.AmigoEnCelda
import app.trombito.rallycopilot.domain.comunidad.MiembroEnCelda
import app.trombito.rallycopilot.domain.comunidad.MiembrosEnCelda
import app.trombito.rallycopilot.domain.comunidad.ProveedorFantasmaAmigo
import app.trombito.rallycopilot.domain.comunidad.ProveedorFantasmasGrupo
import app.trombito.rallycopilot.domain.tramos.AmigoFantasma
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.PosicionFantasma
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class AmigoFalso : ProveedorFantasmaAmigo {
    val estado = MutableStateFlow<AmigoEnCelda?>(null)
    override val amigo: StateFlow<AmigoEnCelda?> = estado
}

private class GrupoFalso : ProveedorFantasmasGrupo {
    val estado = MutableStateFlow<MiembrosEnCelda?>(null)
    override val miembros: StateFlow<MiembrosEnCelda?> = estado
}

@OptIn(ExperimentalCoroutinesApi::class)
class FantasmaAmigoViewModelTest {
    private companion object {
        const val COLOR = 0xFF112233.toInt()
    }

    private val dispatcher = UnconfinedTestDispatcher()
    private val amigo = AmigoFalso()
    private val grupo = GrupoFalso()

    @Before
    fun preparar() = Dispatchers.setMain(dispatcher)

    @After
    fun limpiar() = Dispatchers.resetMain()

    private fun posicion(metros: Double) = PosicionFantasma(PuntoGeo(39.5 + metros / 111_320.0, 2.6), 0.0, metros)

    private fun de(
        autor: String,
        metros: Double,
    ) = FantasmaEnCurso(TipoFantasma.AMIGO, posicion(metros), AmigoFantasma(autor, autor.uppercase(), COLOR))

    private fun enCelda(
        distanciaM: Double,
        vararg miembros: Pair<FantasmaEnCurso, Long?>,
    ) = MiembrosEnCelda("celda", distanciaM, miembros.map { (f, d) -> MiembroEnCelda(f, d) })

    private fun tresMiembros() =
        enCelda(300.0, de("ana", 500.0) to 4_000L, de("luis", 400.0) to -2_000L, de("pepe", 350.0) to null)

    private fun lider(
        fantasma: FantasmaEnCurso,
        deltaMs: Long? = 1_000L,
        distanciaM: Double = 300.0,
    ) = AmigoEnCelda("celda", fantasma, deltaMs, distanciaM, 1_000.0, 20_000L)

    @Test
    fun `sin celda ni grupo no hay fantasmas ni referencia`() {
        assertTrue(fantasmasDelGrupo(null, null).isEmpty())
        assertNull(referenciaDelGrupo(null, null))
    }

    @Test
    fun `sale un fantasma por miembro con pasada`() {
        val miembros = tresMiembros()
        assertEquals(listOf("ana", "luis", "pepe"), fantasmasDelGrupo(null, miembros).map { it.amigo?.autor })
    }

    @Test
    fun `el rival elegido que ya esta entre los miembros no se duplica y va el ultimo`() {
        val ana = de("ana", 500.0)
        val luis = de("luis", 400.0)
        val miembros = enCelda(300.0, ana to 1L, luis to 2L)
        val fantasmas = fantasmasDelGrupo(lider(ana), miembros)
        assertEquals(listOf("luis", "ana"), fantasmas.map { it.amigo?.autor })
    }

    @Test
    fun `el rival fijado fuera de los mejores se suma igualmente`() {
        val miembros = enCelda(300.0, de("ana", 500.0) to 1L)
        val fijado = de("zeta", 100.0)
        assertEquals(listOf("ana", "zeta"), fantasmasDelGrupo(lider(fijado), miembros).map { it.amigo?.autor })
    }

    @Test
    fun `solo con el lider sigue saliendo como hasta ahora`() {
        val ana = de("ana", 500.0)
        assertEquals(listOf(ana), fantasmasDelGrupo(lider(ana), null))
    }

    @Test
    fun `la referencia lleva mis metros y la diferencia con cada miembro por autor`() {
        val miembros = tresMiembros()
        val referencia = referenciaDelGrupo(null, miembros)!!
        assertEquals(300.0, referencia.progresoM[TipoFantasma.AMIGO]!!, 0.0)
        assertEquals(mapOf("ana" to 4_000L, "luis" to -2_000L, "pepe" to null), referencia.deltaPorAutor)
    }

    @Test
    fun `la diferencia exacta de cada miembro manda sobre la del tipo`() {
        val ana = de("ana", 500.0)
        val luis = de("luis", 400.0)
        val grupal = enCelda(300.0, ana to 4_000L, luis to -2_000L)
        val referencia = referenciaDelGrupo(lider(ana, deltaMs = 4_000L), grupal)!!
        assertEquals(4_000L, referencia.deltaDe(ana))
        assertEquals(-2_000L, referencia.deltaDe(luis))
        // Un miembro cuya curva no cubre mi distancia no hereda la diferencia de otro.
        val pepe = de("pepe", 350.0)
        val sinDato = referenciaDelGrupo(lider(ana, 4_000L), enCelda(300.0, ana to 4_000L, pepe to null))!!
        assertNull(sinDato.deltaDe(pepe))
    }

    @Test
    fun `sin miembros la referencia sigue siendo la del lider`() {
        val ana = de("ana", 500.0)
        val referencia = referenciaDelGrupo(lider(ana, deltaMs = 4_000L, distanciaM = 250.0), null)!!
        assertEquals(250.0, referencia.progresoM[TipoFantasma.AMIGO]!!, 0.0)
        assertEquals(4_000L, referencia.deltaMs[TipoFantasma.AMIGO])
        assertEquals(4_000L, referencia.deltaDe(ana))
    }

    @Test
    fun `un fantasma que no es de un miembro usa la diferencia de su tipo`() {
        val referencia = ReferenciaJugador(deltaMs = mapOf(TipoFantasma.RECORD to 700L))
        assertEquals(700L, referencia.deltaDe(FantasmaEnCurso(TipoFantasma.RECORD, posicion(10.0))))
    }

    @Test
    fun `unir referencias suma las diferencias por autor`() {
        val a = ReferenciaJugador(deltaPorAutor = mapOf("ana" to 1L))
        val b = ReferenciaJugador(deltaPorAutor = mapOf("luis" to 2L))
        assertEquals(mapOf("ana" to 1L, "luis" to 2L), a.mas(b).deltaPorAutor)
    }

    @Test
    fun `el modelo publica los fantasmas de todos los miembros`() {
        val viewModel = FantasmaAmigoViewModel(amigo, grupo)
        val recolector = CoroutineScope(dispatcher).launch { viewModel.fantasmas.collect { } }
        val recolectorRef = CoroutineScope(dispatcher).launch { viewModel.referencia.collect { } }
        val ana = de("ana", 500.0)
        val luis = de("luis", 400.0)
        grupo.estado.value = enCelda(300.0, ana to 1L, luis to 2L)
        assertEquals(listOf("ana", "luis"), viewModel.fantasmas.value.map { it.amigo?.autor })
        assertEquals(300.0, viewModel.referencia.value!!.progresoM[TipoFantasma.AMIGO]!!, 0.0)
        grupo.estado.value = null
        assertTrue(viewModel.fantasmas.value.isEmpty())
        assertNull(viewModel.referencia.value)
        recolector.cancel()
        recolectorRef.cancel()
    }

    @Test
    fun `el modelo sigue dando el fantasma del lider por separado`() {
        val viewModel = FantasmaAmigoViewModel(amigo, grupo)
        val recolector = CoroutineScope(dispatcher).launch { viewModel.fantasma.collect { } }
        val ana = de("ana", 500.0)
        amigo.estado.value = lider(ana)
        assertEquals(ana, viewModel.fantasma.value)
        recolector.cancel()
    }

    @Test
    fun `se pueden pintar los fantasmas del grupo junto a los del tramo`() {
        val record = FantasmaEnCurso(TipoFantasma.RECORD, posicion(1.0))
        val ana = de("ana", 500.0)
        assertEquals(listOf(record, ana), fantasmasConAmigos(listOf(record), listOf(ana)))
        assertEquals(listOf(record), fantasmasConAmigos(listOf(record), emptyList()))
    }
}
