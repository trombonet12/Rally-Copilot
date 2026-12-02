package app.trombito.rallycopilot.data.rejilla

import app.trombito.rallycopilot.domain.comunidad.AmigoEnCelda
import app.trombito.rallycopilot.domain.comunidad.CeldaEnCurso
import app.trombito.rallycopilot.domain.comunidad.EstadoComunidad
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.ProveedorCeldaEnCurso
import app.trombito.rallycopilot.domain.comunidad.PuestoCelda
import app.trombito.rallycopilot.domain.comunidad.claveRival
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.longitudMetros
import app.trombito.rallycopilot.motor.rejilla.CeldaRejilla
import app.trombito.rallycopilot.motor.rejilla.SentidoCelda
import app.trombito.rallycopilot.motor.tramos.MarcaTiempo
import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.ui.comunidad.EjemploComunidad
import app.trombito.rallycopilot.ui.comunidad.FalsoRepositorioComunidad
import app.trombito.rallycopilot.ui.comunidad.FalsoRivalesFijados
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** El fantasma del amigo en la celda en curso: a quién se elige, dónde va y cuándo existe. */
@OptIn(ExperimentalCoroutinesApi::class)
class FantasmaAmigoEnVivoTest {
    private val metrosPorGrado = Math.toRadians(PuntoGeo.RADIO_TIERRA_M)

    private fun enCarretera(metros: Double) = PuntoGeo(39.5 + metros / metrosPorGrado, 2.6)

    private val traza = (0..400).map { enCarretera(it * 5.0) }
    private val celda =
        CeldaRejilla(
            "es.07.ma-10.c.001",
            "Ma-10",
            SentidoCelda.CRECIENTE,
            "Ma-10 · km 1",
            null,
            null,
            traza.longitudMetros(),
            "h1",
            traza,
        )
    private val yo = EjemploComunidad.yo
    private val ana = EjemploComunidad.ana
    private val luis = EjemploComunidad.luis
    private val grupo = EjemploComunidad.grupo(miembros = listOf(yo, ana, luis))

    /** Una curva a ritmo constante: toda la celda en [totalMs]. */
    private fun curva(totalMs: Long) =
        Pasada(celda.id, listOf(MarcaTiempo(0.0, 0), MarcaTiempo(celda.longitudM, totalMs)), totalMs)

    private fun puesto(
        posicion: Int,
        miembro: Miembro,
        totalMs: Long,
        conCurva: Boolean = true,
    ) = PuestoCelda(posicion, miembro, totalMs, 0L, "2026-11-20", if (conCurva) curva(totalMs) else null)

    private fun clasificacion(vararg puestos: PuestoCelda) =
        EjemploComunidad.clasificacion(celda.id, celda.nombre, *puestos)

    private val clave = claveRival(celda.id, grupo.id)

    @Test
    fun `por defecto el rival es el lider del grupo si no soy yo`() {
        val clas = clasificacion(puesto(1, ana, 100_000L), puesto(2, yo, 110_000L), puesto(3, luis, 120_000L))
        assertEquals(ana, elegirAmigo(celda.id, mapOf(grupo to clas), yo, emptyMap())?.miembro)
    }

    @Test
    fun `si el lider soy yo o no tiene curva no hay amigo`() {
        val conmigoPrimero = clasificacion(puesto(1, yo, 90_000L), puesto(2, ana, 100_000L))
        assertNull(elegirAmigo(celda.id, mapOf(grupo to conmigoPrimero), yo, emptyMap()))
        val sinCurva = clasificacion(puesto(1, ana, 100_000L, conCurva = false), puesto(2, yo, 110_000L))
        assertNull(elegirAmigo(celda.id, mapOf(grupo to sinCurva), yo, emptyMap()))
        assertNull(elegirAmigo(celda.id, emptyMap(), yo, emptyMap()))
        assertNull(elegirAmigo(celda.id, mapOf(grupo to conmigoPrimero.copy(puestos = emptyList())), yo, emptyMap()))
    }

    @Test
    fun `sin identidad no hay amigo`() {
        val clas = clasificacion(puesto(1, ana, 100_000L))
        assertNull(elegirAmigo(celda.id, mapOf(grupo to clas), null, emptyMap()))
    }

    @Test
    fun `el rival fijado manda sobre el lider si tiene curva`() {
        val clas = clasificacion(puesto(1, ana, 100_000L), puesto(2, luis, 105_000L), puesto(3, yo, 110_000L))
        val fijado = mapOf(clave to luis.autor)
        assertEquals(luis, elegirAmigo(celda.id, mapOf(grupo to clas), yo, fijado)?.miembro)
    }

    @Test
    fun `un rival fijado sin curva, o que soy yo, se ignora y vuelve el lider`() {
        val clas =
            clasificacion(
                puesto(1, ana, 100_000L),
                puesto(2, luis, 105_000L, conCurva = false),
                puesto(3, yo, 110_000L),
            )
        assertEquals(ana, elegirAmigo(celda.id, mapOf(grupo to clas), yo, mapOf(clave to luis.autor))?.miembro)
        assertEquals(ana, elegirAmigo(celda.id, mapOf(grupo to clas), yo, mapOf(clave to yo.autor))?.miembro)
    }

    @Test
    fun `un rival fijado en otro grupo o en otra celda no cuenta`() {
        val clas = clasificacion(puesto(1, ana, 100_000L), puesto(2, luis, 105_000L), puesto(3, yo, 110_000L))
        val otroGrupo = mapOf(claveRival(celda.id, "otro") to luis.autor)
        val otraCelda = mapOf(claveRival("es.07.ma-10.c.002", grupo.id) to luis.autor)
        assertEquals(ana, elegirAmigo(celda.id, mapOf(grupo to clas), yo, otroGrupo)?.miembro)
        assertEquals(ana, elegirAmigo(celda.id, mapOf(grupo to clas), yo, otraCelda)?.miembro)
    }

    @Test
    fun `con varios grupos manda el lider del que mas participantes tiene`() {
        val pequeno = EjemploComunidad.grupo(id = "1111111111111111", nombre = "Dos")
        val grande = EjemploComunidad.grupo(id = "2222222222222222", nombre = "Cuatro")
        val clasificaciones =
            mapOf(
                pequeno to clasificacion(puesto(1, ana, 100_000L), puesto(2, yo, 110_000L)),
                grande to clasificacion(puesto(1, luis, 95_000L), puesto(2, ana, 100_000L), puesto(3, yo, 110_000L)),
            )
        assertEquals(luis, elegirAmigo(celda.id, clasificaciones, yo, emptyMap())?.miembro)
    }

    @Test
    fun `el nombre corto es la primera palabra y como mucho diez caracteres`() {
        assertEquals("Pep", nombreCorto("Pep Garcia"))
        assertEquals("MuyLargoSe", nombreCorto("MuyLargoSeudonimo"))
        assertEquals("Ana", nombreCorto("  Ana "))
    }

    private val enCurso = CeldaEnCurso(celda.id, celda.nombre, 500.0, celda.longitudM, 30_000L)

    @Test
    fun `el amigo va donde estaba con mi mismo tiempo parcial y me saca la diferencia`() {
        // Ana hace los 2000 m en 100 s (20 m/s): a los 30 s iba por el metro 600; yo llevo 500 m en 30 s (+5 s).
        val clas = clasificacion(puesto(1, ana, 100_000L), puesto(2, yo, 110_000L))
        val amigo = SeguidorAmigo(celda.comoTramo()).calcular(enCurso, mapOf(grupo to clas), yo, emptyMap())

        val fantasma = amigo?.fantasma
        assertEquals(TipoFantasma.AMIGO, fantasma?.tipo)
        assertEquals(ana.autor, fantasma?.amigo?.autor)
        assertEquals("Ana", fantasma?.amigo?.nombre)
        assertEquals(ana.color, fantasma?.amigo?.color)
        assertEquals(600.0, fantasma?.posicion?.distanciaM ?: 0.0, 1.0)
        assertEquals(600.0, traza.first().distanciaA(fantasma!!.posicion.punto), 5.0)
        assertEquals(5_000L, amigo?.deltaMs)
        assertEquals(celda.id, amigo?.celdaId)
        assertEquals(30_000L, amigo?.parcialMs)
    }

    @Test
    fun `si el amigo ya acabo espera en la meta`() {
        val clas = clasificacion(puesto(1, ana, 100_000L), puesto(2, yo, 110_000L))
        val tarde = enCurso.copy(distanciaM = 1_000.0, parcialMs = 150_000L)
        val amigo = SeguidorAmigo(celda.comoTramo()).calcular(tarde, mapOf(grupo to clas), yo, emptyMap())

        assertEquals(celda.longitudM, amigo?.fantasma?.posicion?.distanciaM ?: 0.0, 1e-6)
        assertEquals(100_000L, amigo?.deltaMs)
    }

    @Test
    fun `sin amigo con curva no hay fantasma`() {
        val clas = clasificacion(puesto(1, yo, 100_000L), puesto(2, ana, 110_000L))
        assertNull(SeguidorAmigo(celda.comoTramo()).calcular(enCurso, mapOf(grupo to clas), yo, emptyMap()))
    }

    @Test
    fun `el flujo publica el fantasma mientras hay celda, sigue al rival fijado y se retira al salir`() =
        runTest {
            val celdas = FalsoCeldas()
            val comunidad =
                FalsoRepositorioComunidad(EstadoComunidad(normasAceptadas = true, yo = yo), listOf(grupo))
            val clas = clasificacion(puesto(1, ana, 100_000L), puesto(2, luis, 105_000L), puesto(3, yo, 110_000L))
            comunidad.clasificaciones.value = mapOf(celda.id to mapOf(grupo to clas))
            val rivales = FalsoRivalesFijados()
            val fuente =
                object : FuenteRejilla {
                    override suspend fun datos(): DatosRejilla? = DatosRejilla(listOf(celda))
                }
            val alcance = backgroundScope + UnconfinedTestDispatcher(testScheduler)
            val proveedor = FantasmaAmigoEnVivo(celdas, comunidad, fuente, rivales, alcance)
            var ultimo: AmigoEnCelda? = null
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { proveedor.amigo.collect { ultimo = it } }

            assertNull(ultimo)
            celdas.actual.value = enCurso
            assertEquals(ana.autor, ultimo?.fantasma?.amigo?.autor)

            rivales.fijar(celda.id, grupo.id, luis.autor)
            assertEquals(luis.autor, ultimo?.fantasma?.amigo?.autor)

            rivales.fijar(celda.id, grupo.id, null)
            assertEquals(ana.autor, ultimo?.fantasma?.amigo?.autor)

            celdas.actual.value = null
            assertNull(ultimo)
        }

    @Test
    fun `sin la celda en la rejilla no hay fantasma`() =
        runTest {
            val celdas = FalsoCeldas()
            val comunidad = FalsoRepositorioComunidad(EstadoComunidad(true, yo), listOf(grupo))
            comunidad.clasificaciones.value =
                mapOf(celda.id to mapOf(grupo to clasificacion(puesto(1, ana, 100_000L), puesto(2, yo, 110_000L))))
            val fuente =
                object : FuenteRejilla {
                    override suspend fun datos(): DatosRejilla? = null
                }
            val alcance = backgroundScope + UnconfinedTestDispatcher(testScheduler)
            val proveedor = FantasmaAmigoEnVivo(celdas, comunidad, fuente, FalsoRivalesFijados(), alcance)
            var ultimo: AmigoEnCelda? = null
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { proveedor.amigo.collect { ultimo = it } }

            celdas.actual.value = enCurso
            assertNull(ultimo)
        }

    private class FalsoCeldas : ProveedorCeldaEnCurso {
        val actual = MutableStateFlow<CeldaEnCurso?>(null)
        override val celda: StateFlow<CeldaEnCurso?> = actual
    }
}
