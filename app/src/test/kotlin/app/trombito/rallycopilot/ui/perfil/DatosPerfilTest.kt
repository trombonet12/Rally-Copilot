package app.trombito.rallycopilot.ui.perfil

import app.trombito.rallycopilot.data.carreteras.viaFalsa
import app.trombito.rallycopilot.domain.perfil.AnalisisPerfil
import app.trombito.rallycopilot.domain.perfil.CarneCarreteras
import app.trombito.rallycopilot.domain.perfil.CarreteraCarne
import app.trombito.rallycopilot.domain.perfil.ConduccionPerfil
import app.trombito.rallycopilot.domain.perfil.MesPerfil
import app.trombito.rallycopilot.domain.perfil.TemporadaPiloto
import app.trombito.rallycopilot.motor.analisis.CurvasPorGrado
import app.trombito.rallycopilot.motor.analisis.RecordBatido
import app.trombito.rallycopilot.motor.analisis.RecorridoTemporada
import app.trombito.rallycopilot.motor.analisis.Temporada
import app.trombito.rallycopilot.motor.analisis.UsoVia
import app.trombito.rallycopilot.motor.perfil.CarreteraUsada
import app.trombito.rallycopilot.motor.perfil.ResumenConduccion
import app.trombito.rallycopilot.motor.perfil.ResumenVias
import app.trombito.rallycopilot.motor.perfil.TipoVia
import app.trombito.rallycopilot.ui.comun.SentidoDelta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth
import java.time.ZoneOffset

/** Cifras y filas del perfil sin pantalla: Todo y Este mes, ritmos, récords sin filtrar y carreteras sin calles. */
class DatosPerfilTest {
    private fun kpi(
        lista: List<KpiPerfil>,
        tipo: TipoKpi,
    ) = lista.single { it.tipo == tipo }

    /** Octubre (100 km, 1 viaje) y noviembre (120 y 200 km, 2 viajes) de 2026, «hoy» el 23 de noviembre. */
    private fun conMesAnterior(): TemporadaPiloto {
        val ma10 = viaFalsa(1, "Ma-10", 0, 1_000)
        val ma2141 = viaFalsa(2, "Ma-2141", 0, 1_000)
        val calle = viaFalsa(3, null, 0, 1_000).copy(nombre = "Carrer Major")
        val curvas = CurvasPorGrado(horquillas = 5)
        val recorridos =
            listOf(
                RecorridoTemporada(diaMs(10, mes = 10), 100_000.0, curvas, listOf(UsoVia(ma10, 5_000.0, 40))),
                RecorridoTemporada(
                    diaMs(3),
                    120_000.0,
                    curvas,
                    listOf(UsoVia(ma10, 5_000.0, 40), UsoVia(calle, 500.0, 2)),
                ),
                RecorridoTemporada(diaMs(17), 200_000.0, curvas, listOf(UsoVia(ma2141, 5_000.0, 40))),
            )
        val temporada = Temporada.de(recorridos, emptyList(), ZoneOffset.UTC, AHORA_PRUEBA_MS)
        return TemporadaPiloto(
            temporada = temporada,
            carne = CarneCarreteras.de(recorridos.map { it.usos }),
            vias = ResumenVias.de(recorridos.map { it.usos }),
            curvas = recorridos.sumOf { it.curvas.total },
        )
    }

    private fun conduccion(vias: ResumenVias? = null) =
        ConduccionPerfil(
            ResumenConduccion(
                kmTotales = 420.0,
                viajes = 3,
                horas = 14.3,
                vias = vias,
                curvas = 1_540,
            ),
            emptyList(),
        )

    @Test
    fun `en Todo son los acumulados y el delta es lo que se sumo este mes`() {
        val kpis = kpisPerfil(conMesAnterior(), conduccion(), ritmoKmh = 66, PeriodoKpi.TODO)
        assertEquals(TipoKpi.entries, kpis.map { it.tipo })
        assertEquals("420", kpi(kpis, TipoKpi.KM).valor)
        assertEquals(DeltaKpi("320", SentidoDelta.SUBE, true), kpi(kpis, TipoKpi.KM).delta)
        assertEquals("3", kpi(kpis, TipoKpi.VIAJES).valor)
        assertEquals("2", kpi(kpis, TipoKpi.VIAJES).delta?.texto)
        assertEquals("14,3", kpi(kpis, TipoKpi.HORAS).valor)
        assertEquals("66", kpi(kpis, TipoKpi.RITMO).valor)
        assertEquals("1540", kpi(kpis, TipoKpi.CURVAS).valor)
    }

    @Test
    fun `las carreteras de las cifras no cuentan las calles`() {
        val kpis = kpisPerfil(conMesAnterior(), null, ritmoKmh = null, PeriodoKpi.TODO)
        // Ma-10 y Ma-2141; «Carrer Major» es una calle.
        assertEquals("2", kpi(kpis, TipoKpi.CARRETERAS).valor)
        // En noviembre se estrenó la Ma-2141: la calle tampoco cuenta como nueva.
        assertEquals("1", kpi(kpis, TipoKpi.CARRETERAS).delta?.texto)
    }

    @Test
    fun `lo que aun no se sabe sale sin valor en vez de inventado`() {
        val kpis = kpisPerfil(conMesAnterior(), null, ritmoKmh = null, PeriodoKpi.TODO)
        assertNull(kpi(kpis, TipoKpi.HORAS).valor)
        assertNull(kpi(kpis, TipoKpi.RITMO).valor)
        // Sin la conducción, las curvas salen de la temporada.
        assertEquals("15", kpi(kpis, TipoKpi.CURVAS).valor)
    }

    @Test
    fun `en Este mes son las del mes y el delta es frente al mes anterior`() {
        val kpis = kpisPerfil(conMesAnterior(), conduccion(), ritmoKmh = 66, PeriodoKpi.MES)
        assertEquals("320", kpi(kpis, TipoKpi.KM).valor)
        // De 100 a 320 km: sube un 220 %.
        assertEquals(DeltaKpi("220 %", SentidoDelta.SUBE, true), kpi(kpis, TipoKpi.KM).delta)
        assertEquals("2", kpi(kpis, TipoKpi.VIAJES).valor)
        assertEquals(DeltaKpi("1", SentidoDelta.SUBE, true), kpi(kpis, TipoKpi.VIAJES).delta)
        // Sin análisis por mes, las horas, el ritmo y las curvas del mes salen sin valor.
        listOf(TipoKpi.HORAS, TipoKpi.RITMO, TipoKpi.CURVAS).forEach { assertNull(kpi(kpis, it).valor) }
    }

    @Test
    fun `sin mes anterior no hay delta que inventar`() {
        val kpis = kpisPerfil(temporadaDePrueba(), null, ritmoKmh = null, PeriodoKpi.MES)
        assertNull(kpi(kpis, TipoKpi.KM).delta)
        assertNull(kpi(kpis, TipoKpi.VIAJES).delta)
    }

    @Test
    fun `un mes peor baja en rojo`() {
        val ma10 = viaFalsa(1, "Ma-10", 0, 1_000)
        val usos = listOf(UsoVia(ma10, 5_000.0, 40))
        val recorridos =
            listOf(
                RecorridoTemporada(diaMs(10, mes = 10), 200_000.0, CurvasPorGrado(), usos),
                RecorridoTemporada(diaMs(3), 50_000.0, CurvasPorGrado(), usos),
            )
        val temporada = Temporada.de(recorridos, emptyList(), ZoneOffset.UTC, AHORA_PRUEBA_MS)
        val datos = TemporadaPiloto(temporada, CarneCarreteras.de(recorridos.map { it.usos }))
        val delta = kpi(kpisPerfil(datos, null, null, PeriodoKpi.MES), TipoKpi.KM).delta
        assertEquals(DeltaKpi("75 %", SentidoDelta.BAJA, false), delta)
    }

    private val octubre = YearMonth.of(2026, 10)
    private val noviembre = YearMonth.of(2026, 11)

    private fun analisisDeMeses() =
        AnalisisPerfil(
            meses =
                listOf(
                    MesPerfil(octubre, horas = 2.0, ritmoKmh = 60, curvas = 400),
                    MesPerfil(noviembre, horas = 3.5, ritmoKmh = 66, curvas = 500),
                ),
        )

    @Test
    fun `en Este mes las horas el ritmo y las curvas son las del mes con su delta`() {
        val kpis = kpisPerfil(conMesAnterior(), conduccion(), ritmoKmh = 64, PeriodoKpi.MES, analisisDeMeses())
        assertEquals("3,5", kpi(kpis, TipoKpi.HORAS).valor)
        // De 2 a 3,5 horas: sube un 75 %.
        assertEquals(DeltaKpi("75 %", SentidoDelta.SUBE, true), kpi(kpis, TipoKpi.HORAS).delta)
        // El ritmo del mes (66), no el de todos (64); de 60 a 66 son 6 km/h más.
        assertEquals("66", kpi(kpis, TipoKpi.RITMO).valor)
        assertEquals(DeltaKpi("6", SentidoDelta.SUBE, true), kpi(kpis, TipoKpi.RITMO).delta)
        assertEquals("500", kpi(kpis, TipoKpi.CURVAS).valor)
        assertEquals(DeltaKpi("25 %", SentidoDelta.SUBE, true), kpi(kpis, TipoKpi.CURVAS).delta)
    }

    @Test
    fun `un ritmo mas lento que el mes anterior baja en rojo`() {
        val analisis =
            AnalisisPerfil(
                meses =
                    listOf(
                        MesPerfil(octubre, horas = 2.0, ritmoKmh = 70, curvas = 400),
                        MesPerfil(noviembre, horas = 1.0, ritmoKmh = 66, curvas = 100),
                    ),
            )
        val kpis = kpisPerfil(conMesAnterior(), null, ritmoKmh = null, PeriodoKpi.MES, analisis)
        assertEquals(DeltaKpi("4", SentidoDelta.BAJA, false), kpi(kpis, TipoKpi.RITMO).delta)
        assertEquals(DeltaKpi("50 %", SentidoDelta.BAJA, false), kpi(kpis, TipoKpi.HORAS).delta)
    }

    @Test
    fun `sin ritmo de un mes no hay delta de ritmo que inventar`() {
        val analisis =
            AnalisisPerfil(
                meses =
                    listOf(
                        MesPerfil(octubre, horas = 2.0, ritmoKmh = null, curvas = 400),
                        MesPerfil(noviembre, horas = 3.0, ritmoKmh = 66, curvas = 500),
                    ),
            )
        val kpis = kpisPerfil(conMesAnterior(), null, ritmoKmh = null, PeriodoKpi.MES, analisis)
        assertEquals("66", kpi(kpis, TipoKpi.RITMO).valor)
        assertNull(kpi(kpis, TipoKpi.RITMO).delta)
    }

    @Test
    fun `en Todo el delta de horas y curvas es lo que se sumo este mes y el ritmo no lo lleva`() {
        val kpis = kpisPerfil(conMesAnterior(), conduccion(), ritmoKmh = 64, PeriodoKpi.TODO, analisisDeMeses())
        assertEquals(DeltaKpi("3,5", SentidoDelta.SUBE, true), kpi(kpis, TipoKpi.HORAS).delta)
        assertEquals(DeltaKpi("500", SentidoDelta.SUBE, true), kpi(kpis, TipoKpi.CURVAS).delta)
        assertEquals("64", kpi(kpis, TipoKpi.RITMO).valor)
        assertNull(kpi(kpis, TipoKpi.RITMO).delta)
    }

    @Test
    fun `una carretera tiene referencia si parece una placa`() {
        listOf("Ma-10", "Ma-2141", "A-7", "AP-7", "N-340a", "N-VI", "CV-35").forEach {
            assertTrue(it, tieneReferencia(it))
        }
        listOf("Carrer Major", "Passeig Mallorca", "Camí de Sa Pobla", "Ma", "10", "").forEach {
            assertFalse(it, tieneReferencia(it))
        }
    }

    @Test
    fun `faltan los puntos hasta el siguiente nivel y nada en el ultimo`() {
        assertEquals(1_330, puntosQueFaltan(1_670, 3_000))
        assertEquals(0, puntosQueFaltan(3_100, 3_000))
        assertNull(puntosQueFaltan(12_000, null))
    }

    @Test
    fun `los enteros llevan punto de millar desde las cinco cifras`() {
        assertEquals("999", entero(999))
        assertEquals("1540", entero(1_540))
        assertEquals("12.345", entero(12_345))
    }

    private fun record(
        tramo: String,
        pasada: String,
        dia: Int,
        tiempoMs: Long,
        anteriorMs: Long,
    ) = RecordBatido(tramo, "Ma-10 · km ~0,0→~5,0", pasada, diaMs(dia), tiempoMs, anteriorMs, anteriorMs - tiempoMs)

    @Test
    fun `los records enseñan el ultimo de cada tramo y sin filtrar mejoras enormes`() {
        val records =
            listOf(
                // El más reciente primero, como los entrega la temporada.
                record("a", "a3", 20, 231_000, 252_000),
                record("b", "b1", 18, 20_000, 300_000),
                record("a", "a2", 12, 252_000, 258_000),
                record("a", "a1", 5, 258_000, 270_000),
            )
        val filas = filasRecords(records, max = 3)
        assertEquals(listOf("a", "b"), filas.map { it.tramoId })
        assertEquals(21_000L, filas[0].mejoraMs)
        // La mejora de 4 min 40 s en un tramo de 20 s sigue ahí: no se filtra nada.
        assertEquals(280_000L, filas[1].mejoraMs)
    }

    @Test
    fun `como mucho las filas pedidas`() {
        val records = (1..6).map { record("t$it", "p$it", it, 100_000, 110_000) }
        assertEquals(3, filasRecords(records, max = 3).size)
    }

    @Test
    fun `la mejora se escribe en segundos o en minutos`() {
        assertEquals("9,8 s", formatoMejora(9_800))
        assertEquals("59,9 s", formatoMejora(59_900))
        assertEquals("1:12", formatoMejora(72_000))
        assertEquals("0,0 s", formatoMejora(-5))
    }

    @Test
    fun `el nombre de un tramo de via se parte en placa y rango con sentido`() {
        val sube = tramoLegible("Ma-15 · km ~20,1→~32,4 · hacia Manacor")
        assertEquals("Ma-15", sube.ref)
        assertEquals("km 20,1–32,4", sube.rango)
        assertEquals(true, sube.ascendente)
        val baja = tramoLegible("Ma-10 · km ~5,0→~0,0")
        assertEquals("km 5–0", baja.rango)
        assertEquals(false, baja.ascendente)
        val libre = tramoLegible("Tramo de la sierra")
        assertNull(libre.ref)
        assertNull(libre.rango)
        assertNull(libre.ascendente)
        assertEquals("Tramo de la sierra", libre.nombre)
    }

    @Test
    fun `las carreteras son las cinco con referencia mas conducidas y las calles quedan fuera`() {
        val vias =
            ResumenVias(
                kmPorTipo = mapOf(TipoVia.SECUNDARIA to 600.0),
                carreteras =
                    listOf(
                        CarreteraUsada("Ma-10", 310.0, TipoVia.SECUNDARIA),
                        CarreteraUsada("Carrer de la Constitució", 120.0, TipoVia.URBANA, conReferencia = false),
                        CarreteraUsada("Ma-1101", 74.0, TipoVia.SECUNDARIA),
                        CarreteraUsada("Ma-2141", 41.0, TipoVia.SECUNDARIA),
                        CarreteraUsada("Ma-13", 30.0, TipoVia.SECUNDARIA),
                        CarreteraUsada("Ma-15", 20.0, TipoVia.SECUNDARIA),
                        CarreteraUsada("Ma-11", 10.0, TipoVia.SECUNDARIA),
                    ),
            )
        val carne = listOf(CarreteraCarne("Ma-10", 18), CarreteraCarne("ma-1101", 12))
        val (filas, total) = carreterasConReferencia(vias, carne, max = 5)
        assertEquals(listOf("Ma-10", "Ma-1101", "Ma-2141", "Ma-13", "Ma-15"), filas.map { it.nombre })
        assertEquals(6, total)
        assertEquals(18, filas[0].viajes)
        assertEquals(12, filas[1].viajes)
        assertNull(filas[2].viajes)
        assertTrue(carreterasConReferencia(null, carne, 5).first.isEmpty())
    }

    @Test
    fun `el reparto por tipo de via va de mayor a menor y omite lo que redondea a cero`() {
        val vias =
            ResumenVias(
                kmPorTipo =
                    mapOf(
                        TipoVia.SECUNDARIA to 480.0,
                        TipoVia.PRINCIPAL to 270.0,
                        TipoVia.AUTOVIA to 150.0,
                        TipoVia.URBANA to 99.0,
                        TipoVia.OTRAS to 1.0,
                    ),
                carreteras = emptyList(),
            )
        assertEquals(
            listOf(TipoVia.SECUNDARIA to 48, TipoVia.PRINCIPAL to 27, TipoVia.AUTOVIA to 15, TipoVia.URBANA to 10),
            repartoPorTipo(vias),
        )
    }

    @Test
    fun `el encabezado de records cuenta tramos, como sus filas, no records batidos`() {
        val records =
            listOf(
                record("a", "a3", 20, 231_000, 252_000),
                record("a", "a2", 12, 252_000, 258_000),
                record("b", "b1", 18, 20_000, 300_000),
            )
        assertEquals(2, tramosConRecord(records))
        assertEquals(0, tramosConRecord(emptyList()))
    }

    @Test
    fun `las carreteras nuevas son solo las que tienen referencia, para cifras, hoja y poster`() {
        val resumen =
            temporadaDePrueba().temporada.resumenMes.copy(
                carreterasNuevas = listOf("Ma-10", "Carrer de Sant Miquel", "A-11", "Passeig del Born"),
            )
        assertEquals(listOf("Ma-10", "A-11"), carreterasNuevasConReferencia(resumen))
    }

    @Test
    fun `un cambio que redondea a cero por ciento no pinta chip`() {
        val ma10 = viaFalsa(1, "Ma-10", 0, 1_000)
        val usos = listOf(UsoVia(ma10, 5_000.0, 40))
        val recorridos =
            listOf(
                RecorridoTemporada(diaMs(10, mes = 10), 100_000.0, CurvasPorGrado(), usos),
                RecorridoTemporada(diaMs(3), 100_200.0, CurvasPorGrado(), usos),
            )
        val temporada = Temporada.de(recorridos, emptyList(), ZoneOffset.UTC, AHORA_PRUEBA_MS)
        val datos = TemporadaPiloto(temporada, CarneCarreteras.de(recorridos.map { it.usos }))
        assertNull(kpi(kpisPerfil(datos, null, null, PeriodoKpi.MES), TipoKpi.KM).delta)
    }

    @Test
    fun `los kilometros llevan un decimal por debajo de cien`() {
        assertEquals("42,5", kilometrosSinUnidad(42.46))
        assertEquals("420", kilometrosSinUnidad(420.0))
    }
}
