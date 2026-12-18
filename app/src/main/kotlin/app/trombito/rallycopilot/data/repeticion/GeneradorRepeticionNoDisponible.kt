package app.trombito.rallycopilot.data.repeticion

import app.trombito.rallycopilot.domain.repeticion.CalidadSatelite
import app.trombito.rallycopilot.domain.repeticion.GeneradorRepeticion
import app.trombito.rallycopilot.domain.repeticion.MotivoFalloRepeticion
import app.trombito.rallycopilot.domain.repeticion.Preparacion
import app.trombito.rallycopilot.domain.repeticion.ProgresoRepeticion
import app.trombito.rallycopilot.domain.repeticion.RedDisponible
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

/**
 * Sustituto provisional de [GeneradorRepeticion] mientras no exista el render real (`GeneradorRepeticionGl`, en
 * `data/repeticion/render`): no genera nada y dice que la función no está disponible. `RepeticionModule` lo enlaza
 * hasta que se cambie por el real.
 */
class GeneradorRepeticionNoDisponible
    @Inject
    constructor() : GeneradorRepeticion {
        override suspend fun preparar(
            idRecorrido: Long,
            opciones: OpcionesRepeticion,
        ): Preparacion = Preparacion(0, RedDisponible.SIN_RED, CalidadSatelite.SIN_SATELITE, disponible = false)

        override fun generar(
            idRecorrido: Long,
            opciones: OpcionesRepeticion,
            permitirDatosMoviles: Boolean,
        ): Flow<ProgresoRepeticion> = flowOf(ProgresoRepeticion.Fallo(MotivoFalloRepeticion.NO_DISPONIBLE))

        override fun cancelar() = Unit
    }
