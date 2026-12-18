package app.trombito.rallycopilot.ui.perfil

import app.trombito.rallycopilot.data.carreteras.viaFalsa
import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.domain.perfil.AnalisisPerfil
import app.trombito.rallycopilot.domain.perfil.CarneCarreteras
import app.trombito.rallycopilot.domain.perfil.ConduccionPerfil
import app.trombito.rallycopilot.domain.perfil.MesPerfil
import app.trombito.rallycopilot.domain.perfil.TableroPiloto
import app.trombito.rallycopilot.domain.perfil.TemporadaPiloto
import app.trombito.rallycopilot.domain.perfil.UltimoViaje
import app.trombito.rallycopilot.motor.analisis.CurvasPorGrado
import app.trombito.rallycopilot.motor.analisis.PasadaRegistrada
import app.trombito.rallycopilot.motor.analisis.PasoCurvas
import app.trombito.rallycopilot.motor.analisis.RecorridoTemporada
import app.trombito.rallycopilot.motor.analisis.RitmoViaje
import app.trombito.rallycopilot.motor.analisis.Temporada
import app.trombito.rallycopilot.motor.analisis.TramoRegistrado
import app.trombito.rallycopilot.motor.analisis.UsoVia
import app.trombito.rallycopilot.motor.analisis.VelocidadPorGrado
import app.trombito.rallycopilot.motor.perfil.CarreteraUsada
import app.trombito.rallycopilot.motor.perfil.ResumenConduccion
import app.trombito.rallycopilot.motor.perfil.ResumenVias
import app.trombito.rallycopilot.motor.perfil.TipoVia
import app.trombito.rallycopilot.ui.comun.pasadaFalsa
import app.trombito.rallycopilot.ui.perfil.vitrina.estadosPrueba
import java.time.YearMonth
import java.time.ZoneOffset
import app.trombito.rallycopilot.motor.fuerzas.RosaG as RosaMotor

private const val MS_DIA = 86_400_000L
private const val SEMANAS = 14

/**
 * Un piloto con mucho de todo y cifras largas (12.345 km, 1.234 viajes, 123.456 curvas...): catorce semanas con
 * viaje, cinco tramos con récord y una carretera de referencia doble («Ma-3;Ma-10») para reventar el diseño.
 */
internal fun temporadaRica(): TemporadaPiloto {
    val ma10 = viaFalsa(1, "Ma-10", 0, 1_000)
    val ma2141 = viaFalsa(2, "Ma-2141", 0, 1_000)
    val calle = viaFalsa(3, null, 0, 1_000).copy(nombre = "Carrer Major")
    val curvas = CurvasPorGrado(horquillas = 5)
    val recorridos =
        (0 until SEMANAS).map { i ->
            val usos =
                listOf(UsoVia(ma10, 5_000.0, 40), UsoVia(ma2141, 1_000.0, 5)) +
                    if (i % 3 == 0) listOf(UsoVia(calle, 500.0, 2)) else emptyList()
            val metros = if (i == 0) 12_345_678.0 else 40_000.0 + i * 15_000.0
            RecorridoTemporada(AHORA_PRUEBA_MS - (SEMANAS - 1 - i) * 7 * MS_DIA, metros, curvas, usos)
        }
    val tramos =
        listOf(
            "Ma-10 · km ~0,0→~5,0 · hacia Sóller" to 250_000L,
            "Ma-2141 · km ~12,4→~3,1" to 410_000L,
            "Ma-13 · km ~20,0→~32,4" to 380_000L,
            "Ma-15 · km ~1,2→~9,9" to 300_000L,
            "Camí de sa Costa" to 120_000L,
        ).mapIndexed { n, (nombre, ms) ->
            TramoRegistrado(
                tramoId = "t$n",
                nombre = nombre,
                distanciaM = 5_000.0,
                pasadas =
                    listOf(
                        PasadaRegistrada("t$n-1", pasadaFalsa("t$n", ms), diaMs(2 + n)),
                        PasadaRegistrada("t$n-2", pasadaFalsa("t$n", ms - 9_800L - n * 17_000L), diaMs(12 + n)),
                    ),
            )
        }
    return TemporadaPiloto(
        temporada = Temporada.de(recorridos, tramos, ZoneOffset.UTC, AHORA_PRUEBA_MS),
        carne = CarneCarreteras.de(recorridos.map { it.usos }),
        vias = viasRicas(),
        tramosGuardados = tramos.size,
        curvas = 123_456,
    )
}

/** Cinco tipos de vía y siete carreteras con referencia (una doble) más una calle. */
internal fun viasRicas(): ResumenVias =
    ResumenVias(
        kmPorTipo =
            mapOf(
                TipoVia.SECUNDARIA to 6_100.0,
                TipoVia.PRINCIPAL to 3_200.0,
                TipoVia.AUTOVIA to 1_800.0,
                TipoVia.URBANA to 900.0,
                TipoVia.OTRAS to 345.0,
            ),
        carreteras =
            listOf(
                CarreteraUsada("Ma-10", 5_210.5, TipoVia.SECUNDARIA),
                CarreteraUsada("Ma-3;Ma-10", 2_100.0, TipoVia.PRINCIPAL),
                CarreteraUsada("Carrer de la Constitució", 1_200.0, TipoVia.URBANA, conReferencia = false),
                CarreteraUsada("Ma-2141", 740.0, TipoVia.SECUNDARIA),
                CarreteraUsada("Ma-13", 310.0, TipoVia.SECUNDARIA),
                CarreteraUsada("Ma-15", 99.5, TipoVia.SECUNDARIA),
                CarreteraUsada("Ma-11", 41.0, TipoVia.SECUNDARIA),
                CarreteraUsada("AP-7", 12.0, TipoVia.AUTOVIA),
            ),
    )

/** Estilo con rosa G llena (frenada, aceleración y curvas a los dos lados) y los picos en sus tres escalas. */
internal fun estiloRico(): EstiloConduccion {
    val celdas =
        List(RosaMotor.CELDAS) { i ->
            when (i / RosaMotor.NIVELES) {
                RosaMotor.FRENADA, RosaMotor.FRENADA_IZQUIERDA, RosaMotor.FRENADA_DERECHA -> 1_200.0 - (i % 4) * 300
                RosaMotor.DERECHA, RosaMotor.IZQUIERDA -> 3_400.0 / (1 + i % 4)
                else -> 90.0 * (1 + i % 4)
            }
        }
    return EstiloConduccion(
        segundos = 3_600_000L,
        distanciaM = 12_345_000.0,
        maxFrenadaG = 0.61f,
        maxAceleracionG = 0.28f,
        maxLateralG = 0.40f,
        frenadasBruscas = 300,
        aceleracionesBruscas = 100,
        curvasBruscas = 200,
        fraccionSobreLimite = 0.12f,
        excesoMedioKmh = 7f,
        suavidad = 100,
        rosa = RosaMotor(celdas),
    )
}

/** Salidas de los 28 huecos del mapa de calor con de todo: celdas vacías, flojas y la más cargada con tres cifras. */
internal fun salidasRicas(): List<Int> = List(28) { if (it == 12) 123 else (it * 7) % 11 }

/** Curvas con cifras de cinco dígitos en los primeros grados y velocidad de paso para cada grado. */
internal fun analisisRico(): AnalisisPerfil =
    AnalisisPerfil(
        salidas = salidasRicas(),
        curvas =
            CurvasPorGrado(
                porGrado = listOf(12_345, 8_100, 4_200, 2_900, 1_100, 350),
                escuadras = 980,
                horquillas = 1_234,
            ),
        velocidad =
            VelocidadPorGrado(
                porGrado = List(6) { PasoCurvas(100, (110.0 - it * 15) * 100) },
                horquillas = PasoCurvas(50, 25.0 * 50),
            ),
        viajesConG = 1_234,
        meses =
            listOf(
                MesPerfil(YearMonth.of(2026, 10), horas = 1_234.5, ritmoKmh = 61, curvas = 12_345),
                MesPerfil(YearMonth.of(2026, 11), horas = 345.5, ritmoKmh = 66, curvas = 9_876),
            ),
    )

internal fun tableroRico(): TableroPiloto =
    TableroPiloto(
        viajes = 1_234,
        kmTotales = 12_345.6,
        primerViajeMs = diaMs(3, mes = 1),
        ultimoViaje = UltimoViaje(7L, diaMs(17), 123_400.0, "Sóller"),
        ritmoKmh = 66,
        ritmoUltimoViaje = RitmoViaje(62, 66, -4),
        analisis = analisisRico(),
    )

internal fun conduccionRica(): ConduccionPerfil =
    ConduccionPerfil(
        resumen =
            ResumenConduccion(
                kmTotales = 12_345.6,
                viajes = 1_234,
                horas = 1_580.0,
                vias = viasRicas(),
                tramos = 5,
                records = 5,
                curvas = 123_456,
                horquillas = 64,
                mejorRachaSemanas = 14,
                viajeMasLargoKm = 180.0,
            ),
        medallas = estadosPrueba(),
    )
