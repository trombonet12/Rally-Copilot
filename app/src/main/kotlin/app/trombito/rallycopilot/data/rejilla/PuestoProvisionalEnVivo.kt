package app.trombito.rallycopilot.data.rejilla

import app.trombito.rallycopilot.di.ApplicationScope
import app.trombito.rallycopilot.domain.comunidad.CeldaEnCurso
import app.trombito.rallycopilot.domain.comunidad.ClasificacionCelda
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.ProveedorCeldaEnCurso
import app.trombito.rallycopilot.domain.comunidad.ProveedorPuestoProvisional
import app.trombito.rallycopilot.domain.comunidad.PuestoProvisional
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.motor.rejilla.CurvaRival
import app.trombito.rallycopilot.motor.rejilla.PuestoProvisionalCelda
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Puesto provisional del HUD (H41): con la celda en curso y la clasificación de esa celda en mis grupos (curvas de los
 * demás miembros) dice cuántos iban más rápido a esta misma distancia. Solo trabaja mientras alguien lo observa (el
 * HUD) y se apaga 5 s después; sin grupos, sin celda o sin rivales con tiempo en ella, es null.
 */
@Singleton
class PuestoProvisionalEnVivo
    @Inject
    constructor(
        celdas: ProveedorCeldaEnCurso,
        comunidad: RepositorioComunidad,
        @ApplicationScope alcance: CoroutineScope,
    ) : ProveedorPuestoProvisional {
        @OptIn(ExperimentalCoroutinesApi::class)
        override val puesto: StateFlow<PuestoProvisional?> =
            celdas.celda
                .map { it?.celdaId }
                .distinctUntilChanged()
                .flatMapLatest { id ->
                    if (id == null) {
                        flowOf(null)
                    } else {
                        combine(
                            celdas.celda.filterNotNull().filter { it.celdaId == id },
                            comunidad.clasificacionConCurvas(id),
                            comunidad.estado.map { it.yo },
                        ) { celda, clasificaciones, yo -> puestoProvisional(celda, clasificaciones, yo) }
                    }
                }.distinctUntilChanged()
                .stateIn(alcance, SharingStarted.WhileSubscribed(PARADA_MS), null)

        private companion object {
            const val PARADA_MS = 5_000L
        }
    }

/**
 * El puesto de [yo] en [celda] frente a los demás miembros de cada grupo (el resto de pilotos con curva en la
 * clasificación de la celda); si hay varios grupos con rivales, el que más participantes tiene (empate: el primero).
 * Null sin identidad, sin grupos o sin rivales con tiempo en este punto.
 */
internal fun puestoProvisional(
    celda: CeldaEnCurso,
    clasificaciones: Map<Grupo, ClasificacionCelda>,
    yo: Miembro?,
): PuestoProvisional? {
    if (yo == null) return null
    return clasificaciones
        .mapNotNull { (grupo, clasificacion) -> puestoEnGrupo(celda, grupo, clasificacion, yo) }
        .maxByOrNull { it.participantes }
}

private fun puestoEnGrupo(
    celda: CeldaEnCurso,
    grupo: Grupo,
    clasificacion: ClasificacionCelda,
    yo: Miembro,
): PuestoProvisional? {
    val rivales =
        clasificacion.puestos
            .filter { it.miembro.autor != yo.autor }
            .mapNotNull { p -> p.curva?.let { CurvaRival(p.miembro.autor, it) } }
    val parcial = PuestoProvisionalCelda.calcular(celda.distanciaM, celda.parcialMs, rivales)
    val lider = parcial?.let { p -> clasificacion.puestos.firstOrNull { it.miembro.autor == p.liderAutor }?.miembro }
    return if (parcial == null || lider == null) {
        null
    } else {
        PuestoProvisional(
            celda.celdaId,
            grupo.nombre,
            parcial.puesto,
            parcial.participantes,
            parcial.diferenciaLiderMs,
            lider,
        )
    }
}
