package app.trombito.rallycopilot.data.rejilla

import app.trombito.rallycopilot.di.ApplicationScope
import app.trombito.rallycopilot.domain.comunidad.AmigoEnCelda
import app.trombito.rallycopilot.domain.comunidad.CeldaEnCurso
import app.trombito.rallycopilot.domain.comunidad.ClasificacionCelda
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.ProveedorCeldaEnCurso
import app.trombito.rallycopilot.domain.comunidad.ProveedorFantasmaAmigo
import app.trombito.rallycopilot.domain.comunidad.PuestoCelda
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
import app.trombito.rallycopilot.domain.comunidad.RivalesFijados
import app.trombito.rallycopilot.domain.comunidad.claveRival
import app.trombito.rallycopilot.domain.tramos.AmigoFantasma
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.motor.tramos.Fantasma
import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.motor.tramos.Tramo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

/**
 * El fantasma del amigo en la celda en curso (H46): mientras hay una [ProveedorCeldaEnCurso] y la clasificación de esa
 * celda en mis grupos da un rival con curva (el líder si no soy yo, o el rival fijado), lo coloca sobre la traza de la
 * celda a la distancia que llevaba él con mi mismo tiempo parcial. Solo trabaja mientras alguien lo observa (el mapa o
 * la charla) y se apaga 5 s después; sin celda, sin grupos o sin rival con curva, es null.
 */
@Singleton
class FantasmaAmigoEnVivo
    @Inject
    constructor(
        celdas: ProveedorCeldaEnCurso,
        comunidad: RepositorioComunidad,
        rejilla: FuenteRejilla,
        rivales: RivalesFijados,
        @ApplicationScope alcance: CoroutineScope,
    ) : ProveedorFantasmaAmigo {
        @OptIn(ExperimentalCoroutinesApi::class)
        override val amigo: StateFlow<AmigoEnCelda?> =
            celdas.celda
                .map { it?.celdaId }
                .distinctUntilChanged()
                .flatMapLatest { id ->
                    if (id == null) {
                        flowOf<AmigoEnCelda?>(null)
                    } else {
                        flow<AmigoEnCelda?> {
                            val tramo =
                                rejilla
                                    .datos()
                                    ?.celdas
                                    ?.firstOrNull { it.id == id }
                                    ?.comoTramo()
                            if (tramo == null) {
                                emit(null)
                            } else {
                                val seguidor = SeguidorAmigo(tramo)
                                emitAll(
                                    combine(
                                        celdas.celda.filterNotNull().filter { it.celdaId == id },
                                        comunidad.clasificacionConCurvas(id),
                                        comunidad.estado.map { it.yo },
                                        rivales.fijados,
                                    ) { celda, clasificaciones, yo, fijados ->
                                        seguidor.calcular(celda, clasificaciones, yo, fijados)
                                    },
                                )
                            }
                        }
                    }
                }.distinctUntilChanged()
                .stateIn(alcance, SharingStarted.WhileSubscribed(PARADA_MS), null)

        private companion object {
            const val PARADA_MS = 5_000L
        }
    }

/** Una curva con la que se puede correr: al menos dos marcas. */
private fun Pasada?.sirve() = this != null && tiempos.size >= 2

/**
 * El puesto contra el que se corre en [celdaId]: el rival fijado en alguno de mis grupos si tiene curva; si no, el
 * líder (puesto 1) del grupo con más participantes entre los que lideran otros y no yo. Null sin identidad, sin grupos
 * o si el líder soy yo o no tiene curva.
 */
internal fun elegirAmigo(
    celdaId: String,
    clasificaciones: Map<Grupo, ClasificacionCelda>,
    yo: Miembro?,
    fijados: Map<String, String>,
): PuestoCelda? {
    if (yo == null) return null
    val fijado =
        clasificaciones.firstNotNullOfOrNull { (grupo, clasificacion) ->
            val autor = fijados[claveRival(celdaId, grupo.id)]?.takeIf { it != yo.autor }
            clasificacion.puestos.firstOrNull { it.miembro.autor == autor && it.curva.sirve() }
        }
    return fijado ?: liderDeOtros(clasificaciones.values, yo)
}

/**
 * El líder de la celda en el grupo con más participantes, entre los grupos que no lidero yo y cuyo líder tiene curva.
 */
private fun liderDeOtros(
    clasificaciones: Collection<ClasificacionCelda>,
    yo: Miembro,
): PuestoCelda? =
    clasificaciones
        .mapNotNull { clasificacion ->
            val lider = clasificacion.puestos.minByOrNull { it.puesto }
            if (lider == null || lider.miembro.autor == yo.autor || !lider.curva.sirve()) {
                null
            } else {
                clasificacion.puestos.size to lider
            }
        }.maxByOrNull { it.first }
        ?.second

/** El nombre corto de un seudónimo para el mapa: su primera palabra, de hasta [MAX_NOMBRE_CORTO] caracteres. */
internal fun nombreCorto(seudonimo: String): String =
    seudonimo
        .trim()
        .substringBefore(' ')
        .take(MAX_NOMBRE_CORTO)
        .ifBlank { seudonimo.take(MAX_NOMBRE_CORTO) }

private const val MAX_NOMBRE_CORTO = 10

/**
 * Calcula el fantasma del amigo sobre una celda: guarda el [Fantasma] de la última curva para no reconstruir la traza
 * en cada fijación. No es concurrente: lo usa una sola corrutina.
 */
internal class SeguidorAmigo(
    private val celda: Tramo,
) {
    private var curva: Pasada? = null
    private var fantasma: Fantasma? = null

    fun calcular(
        enCurso: CeldaEnCurso,
        clasificaciones: Map<Grupo, ClasificacionCelda>,
        yo: Miembro?,
        fijados: Map<String, String>,
    ): AmigoEnCelda? {
        val puesto = elegirAmigo(enCurso.celdaId, clasificaciones, yo, fijados)
        val pasada = puesto?.curva?.takeIf { it.sirve() }
        val posicion = pasada?.let(::fantasmaDe)?.posicionEn(enCurso.parcialMs)
        if (puesto == null || pasada == null || posicion == null) return null
        val amigo = AmigoFantasma(puesto.miembro.autor, nombreCorto(puesto.miembro.seudonimo), puesto.miembro.color)
        return AmigoEnCelda(
            celdaId = enCurso.celdaId,
            fantasma = FantasmaEnCurso(TipoFantasma.AMIGO, posicion, amigo),
            deltaMs = deltaCon(pasada, enCurso),
            distanciaM = enCurso.distanciaM,
            longitudM = enCurso.longitudM,
            parcialMs = enCurso.parcialMs,
        )
    }

    private fun fantasmaDe(pasada: Pasada): Fantasma? {
        if (pasada !== curva) {
            curva = pasada
            fantasma =
                try {
                    Fantasma(celda, pasada.copy(tramoId = celda.id))
                } catch (_: IllegalArgumentException) {
                    null
                }
        }
        return fantasma
    }

    /** Mi tiempo parcial menos el suyo a mi distancia (acotada a lo que cubre su curva); null si no tiene marcas. */
    private fun deltaCon(
        pasada: Pasada,
        enCurso: CeldaEnCurso,
    ): Long? {
        val primera = pasada.tiempos.first().distanciaM
        val ultima = pasada.tiempos.last().distanciaM
        val suyo = pasada.tiempoEn(enCurso.distanciaM.coerceIn(primera, ultima)) ?: return null
        return enCurso.parcialMs - suyo.roundToLong()
    }
}
