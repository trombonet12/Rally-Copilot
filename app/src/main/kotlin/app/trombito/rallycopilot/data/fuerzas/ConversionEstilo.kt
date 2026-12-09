package app.trombito.rallycopilot.data.fuerzas

import app.trombito.rallycopilot.data.db.EstiloRecorridoEntity
import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.motor.fuerzas.ResumenEstilo
import kotlin.math.roundToLong

internal fun ResumenEstilo.aEntidad(idRecorrido: Long) =
    EstiloRecorridoEntity(
        idRecorrido = idRecorrido,
        segundos = segundos,
        distanciaM = distanciaM,
        maxFrenadaG = maxFrenadaG,
        maxAceleracionG = maxAceleracionG,
        maxLateralG = maxLateralG,
        frenadasBruscas = frenadasBruscas,
        aceleracionesBruscas = aceleracionesBruscas,
        curvasBruscas = curvasBruscas,
        segundosConLimite = segundosConLimite,
        segundosSobreLimite = segundosSobreLimite,
        excesoKmhSegundos = excesoKmhSegundos,
        suavidad = suavidad,
    )

internal fun EstiloRecorridoEntity.aResumen() =
    ResumenEstilo(
        segundos = segundos,
        distanciaM = distanciaM,
        maxFrenadaG = maxFrenadaG,
        maxAceleracionG = maxAceleracionG,
        maxLateralG = maxLateralG,
        frenadasBruscas = frenadasBruscas,
        aceleracionesBruscas = aceleracionesBruscas,
        curvasBruscas = curvasBruscas,
        segundosConLimite = segundosConLimite,
        segundosSobreLimite = segundosSobreLimite,
        excesoKmhSegundos = excesoKmhSegundos,
        suavidad = suavidad,
    )

internal fun ResumenEstilo.aDominio() =
    EstiloConduccion(
        segundos = segundos.roundToLong(),
        distanciaM = distanciaM,
        maxFrenadaG = maxFrenadaG,
        maxAceleracionG = maxAceleracionG,
        maxLateralG = maxLateralG,
        frenadasBruscas = frenadasBruscas,
        aceleracionesBruscas = aceleracionesBruscas,
        curvasBruscas = curvasBruscas,
        fraccionSobreLimite = fraccionSobreLimite,
        excesoMedioKmh = excesoMedioKmh,
        suavidad = suavidad,
    )
