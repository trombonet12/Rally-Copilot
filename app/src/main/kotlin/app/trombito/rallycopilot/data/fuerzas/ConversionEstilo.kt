package app.trombito.rallycopilot.data.fuerzas

import app.trombito.rallycopilot.data.db.EstiloRecorridoEntity
import app.trombito.rallycopilot.domain.fuerzas.EstiloConduccion
import app.trombito.rallycopilot.motor.fuerzas.MAXIMO_PICOS_G
import app.trombito.rallycopilot.motor.fuerzas.PicoG
import app.trombito.rallycopilot.motor.fuerzas.ResumenEstilo
import app.trombito.rallycopilot.motor.fuerzas.RosaG
import app.trombito.rallycopilot.motor.fuerzas.codificarPicos
import app.trombito.rallycopilot.motor.fuerzas.decodificarPicos
import kotlin.math.roundToLong

/** La fila del recorrido [idRecorrido] con el resumen completo, rosa y picos G incluidos (mejores [MAXIMO_PICOS_G]). */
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
        rosaG = rosa.codificar(),
        picosG =
            picos
                .sortedByDescending { it.g }
                .take(MAXIMO_PICOS_G)
                .takeIf { it.isNotEmpty() }
                ?.codificarPicos(),
    )

internal fun EstiloRecorridoEntity.aResumen(rosaGuardada: RosaG? = rosa()) =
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
        rosa = rosaGuardada ?: RosaG.VACIA,
        picos = picos(),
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
        rosa = rosa,
        picos = picos,
    )

/** La rosa G guardada, o `null` si no hay o el texto no se entiende (copia dañada). */
internal fun EstiloRecorridoEntity.rosa(): RosaG? = rosaG?.let { RosaG.decodificar(it) }

/** Los picos G guardados, de mayor a menor; vacío si no hay o el texto no se entiende. */
internal fun EstiloRecorridoEntity.picos(): List<PicoG> =
    picosG?.let { decodificarPicos(it) }.orEmpty().sortedByDescending { it.g }

/** El estilo de un viaje; la rosa es `null` en los viajes anteriores a la v30 (no tienen). */
internal fun EstiloRecorridoEntity.aEstilo(): EstiloConduccion {
    val rosa = rosa()
    return aResumen(rosa).aDominio().copy(rosa = rosa)
}

/**
 * El estilo de todos los viajes, combinado con [ResumenEstilo.combinar] (rosas sumadas, mejores picos de todos).
 * La rosa es `null` si ningún viaje la tiene. `null` sin viajes.
 */
internal fun List<EstiloRecorridoEntity>.aEstiloTotal(): EstiloConduccion? {
    val rosas = map { it.rosa() }
    val resumenes = mapIndexed { i, fila -> fila.aResumen(rosas[i]) }
    val combinado = ResumenEstilo.combinar(resumenes)?.aDominio() ?: return null
    return if (rosas.any { it != null }) combinado else combinado.copy(rosa = null)
}
