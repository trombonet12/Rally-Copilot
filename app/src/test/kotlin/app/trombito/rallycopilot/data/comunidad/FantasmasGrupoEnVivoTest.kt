package app.trombito.rallycopilot.data.comunidad

import app.trombito.rallycopilot.domain.comunidad.CeldaEnCurso
import app.trombito.rallycopilot.domain.comunidad.MAX_MIEMBROS_FANTASMA
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.PuestoCelda
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.longitudMetros
import app.trombito.rallycopilot.motor.rejilla.CeldaRejilla
import app.trombito.rallycopilot.motor.rejilla.SentidoCelda
import app.trombito.rallycopilot.motor.tramos.MarcaTiempo
import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.ui.comunidad.EjemploComunidad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los fantasmas de todos los miembros del grupo: uno por miembro con pasada, su mejor tiempo y el límite. */
class FantasmasGrupoEnVivoTest {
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
    private val pepe = EjemploComunidad.pepe
    private val grupo = EjemploComunidad.grupo(miembros = listOf(yo, ana, luis, pepe))
    private val otroGrupo = EjemploComunidad.grupo("fedcba9876543210", "Otros", listOf(yo, ana))

    private fun curva(totalMs: Long) =
        Pasada(celda.id, listOf(MarcaTiempo(0.0, 0), MarcaTiempo(celda.longitudM, totalMs)), totalMs)

    private fun puesto(
        miembro: Miembro,
        totalMs: Long,
        posicion: Int = 1,
        conCurva: Boolean = true,
    ) = PuestoCelda(posicion, miembro, totalMs, 0L, "2026-11-20", if (conCurva) curva(totalMs) else null)

    private fun clasificacion(vararg puestos: PuestoCelda) =
        EjemploComunidad.clasificacion(celda.id, celda.nombre, *puestos)

    private fun miembroNumero(n: Int) = Miembro("%016x".format(n), "Piloto$n", 0xFF000000.toInt() or n)

    private fun enCurso(
        distanciaM: Double = 500.0,
        parcialMs: Long = 50_000L,
    ) = CeldaEnCurso(celda.id, celda.nombre, distanciaM, celda.longitudM, parcialMs)

    @Test
    fun `sale un puesto por miembro con pasada y no yo`() {
        val clas = clasificacion(puesto(ana, 100_000L, 1), puesto(yo, 105_000L, 2), puesto(luis, 110_000L, 3))
        val elegidos = elegirMiembros(mapOf(grupo to clas), yo)
        assertEquals(listOf(ana, luis), elegidos.map { it.miembro })
    }

    @Test
    fun `un miembro sin curva no sale`() {
        val clas = clasificacion(puesto(ana, 100_000L, 1, conCurva = false), puesto(luis, 110_000L, 2))
        assertEquals(listOf(luis), elegirMiembros(mapOf(grupo to clas), yo).map { it.miembro })
    }

    @Test
    fun `de cada miembro se usa su mejor tiempo aunque este en varios grupos`() {
        val enUno = clasificacion(puesto(ana, 120_000L, 2), puesto(luis, 110_000L, 1))
        val enOtro = clasificacion(puesto(ana, 100_000L, 1))
        val elegidos = elegirMiembros(mapOf(grupo to enUno, otroGrupo to enOtro), yo)
        assertEquals(listOf(ana, luis), elegidos.map { it.miembro })
        assertEquals(100_000L, elegidos.first().totalMs)
        assertEquals(100_000L, elegidos.first().curva?.totalMs)
        assertEquals(1, elegidos.count { it.miembro == ana })
    }

    @Test
    fun `salen de mas rapido a mas lento`() {
        val clas = clasificacion(puesto(pepe, 130_000L, 3), puesto(ana, 100_000L, 1), puesto(luis, 110_000L, 2))
        assertEquals(listOf(ana, luis, pepe), elegirMiembros(mapOf(grupo to clas), yo).map { it.miembro })
    }

    @Test
    fun `el limite son ocho miembros y se quedan los mas rapidos`() {
        val miembros = (1..12).map(::miembroNumero)
        val puestos = miembros.mapIndexed { i, m -> puesto(m, 100_000L + i * 1_000L, i + 1) }
        val clas = clasificacion(*puestos.toTypedArray())
        val elegidos = elegirMiembros(mapOf(grupo to clas), yo)
        assertEquals(MAX_MIEMBROS_FANTASMA, elegidos.size)
        assertEquals(8, MAX_MIEMBROS_FANTASMA)
        assertEquals(miembros.take(8), elegidos.map { it.miembro })
        assertEquals(3, elegirMiembros(mapOf(grupo to clas), yo, maximo = 3).size)
    }

    @Test
    fun `sin identidad o sin clasificaciones no sale nadie`() {
        val clas = clasificacion(puesto(ana, 100_000L))
        assertTrue(elegirMiembros(mapOf(grupo to clas), null).isEmpty())
        assertTrue(elegirMiembros(emptyMap(), yo).isEmpty())
    }

    @Test
    fun `cada miembro lleva su color su nombre corto y es de tipo amigo`() {
        val clas = clasificacion(puesto(ana, 100_000L, 1), puesto(luis, 110_000L, 2))
        val grupal = SeguidorGrupo(celda.comoTramo()).calcular(enCurso(), mapOf(grupo to clas), yo)
        assertNotNull(grupal)
        assertEquals(celda.id, grupal!!.celdaId)
        assertEquals(500.0, grupal.distanciaM, 0.0)
        val fantasmas = grupal.miembros.map { it.fantasma }
        assertTrue(fantasmas.all { it.tipo == TipoFantasma.AMIGO })
        assertEquals(listOf(ana.autor, luis.autor), fantasmas.map { it.amigo?.autor })
        assertEquals(listOf("Ana", "Luis"), fantasmas.map { it.amigo?.nombre })
        assertEquals(listOf(ana.color, luis.color), fantasmas.map { it.amigo?.color })
    }

    @Test
    fun `cada uno va a la distancia que llevaba con mi mismo tiempo parcial`() {
        val clas = clasificacion(puesto(ana, 100_000L, 1), puesto(luis, 200_000L, 2))
        val grupal = SeguidorGrupo(celda.comoTramo()).calcular(enCurso(parcialMs = 50_000L), mapOf(grupo to clas), yo)!!
        val (deAna, deLuis) = grupal.miembros
        // Ana hace la celda en 100 s y Luis en 200 s: a los 50 s ella va por la mitad y él por la cuarta parte.
        assertEquals(celda.longitudM / 2, deAna.fantasma.posicion.distanciaM, 1.0)
        assertEquals(celda.longitudM / 4, deLuis.fantasma.posicion.distanciaM, 1.0)
        assertTrue(deAna.fantasma.posicion.distanciaM > deLuis.fantasma.posicion.distanciaM)
    }

    @Test
    fun `la diferencia es la mia menos la suya a mi distancia`() {
        val clas = clasificacion(puesto(ana, 100_000L, 1), puesto(luis, 200_000L, 2))
        val mitad = celda.longitudM / 2
        val grupal = SeguidorGrupo(celda.comoTramo()).calcular(enCurso(mitad, 60_000L), mapOf(grupo to clas), yo)!!
        // A mitad de celda Ana llevaba 50 s y Luis 100 s: voy 10 s por detrás de ella y 40 s por delante de él.
        assertEquals(10_000L, grupal.miembros[0].deltaMs)
        assertEquals(-40_000L, grupal.miembros[1].deltaMs)
    }

    @Test
    fun `sin ningun miembro con pasada no hay fantasmas`() {
        val soloYo = clasificacion(puesto(yo, 100_000L))
        assertNull(SeguidorGrupo(celda.comoTramo()).calcular(enCurso(), mapOf(grupo to soloYo), yo))
        assertNull(SeguidorGrupo(celda.comoTramo()).calcular(enCurso(), emptyMap(), yo))
    }

    @Test
    fun `una curva sin marcas suficientes se ignora sin romper a los demas`() {
        val sinMarcas = Pasada(celda.id, listOf(MarcaTiempo(0.0, 0)), 100_000L)
        val rota = PuestoCelda(1, ana, 100_000L, 0L, "2026-11-20", sinMarcas)
        val clas = clasificacion(rota, puesto(luis, 110_000L, 2))
        val grupal = SeguidorGrupo(celda.comoTramo()).calcular(enCurso(), mapOf(grupo to clas), yo)!!
        assertEquals(listOf(luis.autor), grupal.miembros.map { it.fantasma.amigo?.autor })
    }
}
