package app.trombito.rallycopilot.domain.perfil

import app.trombito.rallycopilot.data.carreteras.viaFalsa
import app.trombito.rallycopilot.motor.analisis.AnalisisMarcha
import app.trombito.rallycopilot.motor.analisis.AnalisisRecorrido
import app.trombito.rallycopilot.motor.analisis.CurvasPorGrado
import app.trombito.rallycopilot.motor.analisis.Marcha
import app.trombito.rallycopilot.motor.analisis.UsoViaMarcha
import app.trombito.rallycopilot.motor.analisis.ViajeParaFichas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class AnalisisHistorialTest {
    private val utc = ZoneOffset.UTC
    private val madrid = ZoneId.of("Europe/Madrid")

    private fun epoch(
        anio: Int,
        mes: Int,
        dia: Int,
        hora: Int,
        zona: ZoneId = utc,
    ) = ZonedDateTime.of(anio, mes, dia, hora, 0, 0, 0, zona).toInstant().toEpochMilli()

    @Test
    fun `las franjas cambian a las 5 11 17 y 22 horas`() {
        val esperadas = mapOf(0 to 3, 4 to 3, 5 to 0, 10 to 0, 11 to 1, 16 to 1, 17 to 2, 21 to 2, 22 to 3, 23 to 3)
        esperadas.forEach { (hora, franja) -> assertEquals("a las $hora h", franja, AnalisisHistorial.franja(hora)) }
    }

    @Test
    fun `sin viajes las 28 celdas estan a cero`() {
        val salidas = AnalisisHistorial.salidas(emptyList(), utc)
        assertEquals(FRANJAS_CALOR * DIAS_CALOR, salidas.size)
        assertEquals(0, salidas.sum())
    }

    @Test
    fun `cada salida cae en franja por siete mas dia con el lunes primero`() {
        val iniciosMs =
            listOf(
                // Lunes 2 de noviembre de 2026 a las 5 h: franja 0, día 0.
                epoch(2026, 11, 2, 5),
                // Domingo 8 a las 18 h: franja 2, día 6.
                epoch(2026, 11, 8, 18),
                epoch(2026, 11, 8, 17),
                // Miércoles 4 a las 3 h: franja 3, día 2.
                epoch(2026, 11, 4, 3),
            )
        val salidas = AnalisisHistorial.salidas(iniciosMs, utc)
        assertEquals(1, salidas[0])
        assertEquals(2, salidas[2 * DIAS_CALOR + 6])
        assertEquals(1, salidas[3 * DIAS_CALOR + 2])
        assertEquals(4, salidas.sum())
    }

    @Test
    fun `las salidas usan la zona horaria y no UTC`() {
        // 23:30 UTC del lunes son las 00:30 del martes en Madrid (invierno): franja 3, día 1.
        val ms = ZonedDateTime.of(2026, 11, 2, 23, 30, 0, 0, utc).toInstant().toEpochMilli()
        assertEquals(1, AnalisisHistorial.salidas(listOf(ms), madrid)[3 * DIAS_CALOR + 1])
        assertEquals(1, AnalisisHistorial.salidas(listOf(ms), utc)[3 * DIAS_CALOR + 0])
    }

    private fun viaje(
        inicioMs: Long,
        curvas: Int,
        kmEnMarcha: Double,
        kmh: Double = 36.0,
    ): ViajeParaFichas {
        val metros = kmEnMarcha * 1_000.0
        val marcha = Marcha(metros, (metros / (kmh / 3.6) * 1_000.0).toLong())
        val via = viaFalsa(1, "Ma-10", 0, 1_000)
        val usos = if (kmEnMarcha > 0.0) listOf(UsoViaMarcha(via, marcha, Marcha())) else emptyList()
        return ViajeParaFichas(
            inicioMs,
            AnalisisRecorrido(metros, emptyList(), CurvasPorGrado(porGrado = listOf(curvas, 0, 0, 0, 0, 0))),
            AnalisisMarcha(usos),
        )
    }

    @Test
    fun `cada mes suma sus horas curvas y ritmo y salen en orden cronologico`() {
        val duraciones =
            listOf(
                DuracionViaje(epoch(2026, 11, 3, 10), 3_600_000L),
                DuracionViaje(epoch(2026, 10, 20, 10), 1_800_000L),
                DuracionViaje(epoch(2026, 11, 9, 10), 5_400_000L),
            )
        val viajes =
            listOf(
                viaje(epoch(2026, 11, 3, 10), curvas = 10, kmEnMarcha = 6.0, kmh = 60.0),
                viaje(epoch(2026, 10, 20, 10), curvas = 7, kmEnMarcha = 8.0),
                viaje(epoch(2026, 11, 9, 10), curvas = 5, kmEnMarcha = 6.0, kmh = 30.0),
            )
        val meses = AnalisisHistorial.meses(duraciones, viajes, utc)
        assertEquals(listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 11)), meses.map { it.mes })
        assertEquals(MesPerfil(YearMonth.of(2026, 10), 0.5, 36, 7), meses[0])
        // Noviembre: 2,5 h al volante; 6 km a 60 y 6 km a 30 son 12 km en 0,3 h: 40 km/h.
        assertEquals(2.5, meses[1].horas, 1e-9)
        assertEquals(15, meses[1].curvas)
        assertEquals(40, meses[1].ritmoKmh)
    }

    @Test
    fun `con menos de 5 km en marcha el ritmo del mes no se sabe`() {
        val viajes = listOf(viaje(epoch(2026, 11, 3, 10), curvas = 3, kmEnMarcha = 4.0))
        val mes = AnalisisHistorial.meses(emptyList(), viajes, utc).single()
        assertNull(mes.ritmoKmh)
        assertEquals(3, mes.curvas)
        assertEquals(0.0, mes.horas, 0.0)
    }

    @Test
    fun `sin tiempos de marcha no hay ritmo y una duracion negativa no resta horas`() {
        val duraciones =
            listOf(
                DuracionViaje(epoch(2026, 11, 3, 10), -5L),
                DuracionViaje(epoch(2026, 11, 4, 10), 3_600_000L),
            )
        val viajes = listOf(viaje(epoch(2026, 11, 3, 10), curvas = 0, kmEnMarcha = 0.0))
        val mes = AnalisisHistorial.meses(duraciones, viajes, utc).single()
        assertNull(mes.ritmoKmh)
        assertEquals(1.0, mes.horas, 1e-9)
    }

    @Test
    fun `sin viajes no hay meses`() {
        assertEquals(emptyList<MesPerfil>(), AnalisisHistorial.meses(emptyList(), emptyList(), utc))
    }

    @Test
    fun `el analisis da el mes pedido o nada y exige 28 celdas`() {
        val noviembre = MesPerfil(YearMonth.of(2026, 11), 1.0, 50, 10)
        val analisis = AnalisisPerfil(meses = listOf(noviembre))
        assertEquals(noviembre, analisis.delMes(YearMonth.of(2026, 11)))
        assertNull(analisis.delMes(YearMonth.of(2026, 10)))
        assertThrows(IllegalArgumentException::class.java) { AnalisisPerfil(salidas = listOf(1, 2, 3)) }
    }
}
