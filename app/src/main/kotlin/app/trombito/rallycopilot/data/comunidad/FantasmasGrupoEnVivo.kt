package app.trombito.rallycopilot.data.comunidad

import app.trombito.rallycopilot.data.rejilla.FuenteRejilla
import app.trombito.rallycopilot.data.rejilla.nombreCorto
import app.trombito.rallycopilot.di.ApplicationScope
import app.trombito.rallycopilot.domain.comunidad.CeldaEnCurso
import app.trombito.rallycopilot.domain.comunidad.ClasificacionCelda
import app.trombito.rallycopilot.domain.comunidad.Grupo
import app.trombito.rallycopilot.domain.comunidad.MAX_MIEMBROS_FANTASMA
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.MiembroEnCelda
import app.trombito.rallycopilot.domain.comunidad.MiembrosEnCelda
import app.trombito.rallycopilot.domain.comunidad.ProveedorCeldaEnCurso
import app.trombito.rallycopilot.domain.comunidad.ProveedorFantasmasGrupo
import app.trombito.rallycopilot.domain.comunidad.PuestoCelda
import app.trombito.rallycopilot.domain.comunidad.RepositorioComunidad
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
 * Lectura de solo lectura sobre lo que ya hay: mientras recorro una celda de la rejilla, la clasificación de esa celda
 * en cada uno de mis grupos da la mejor pasada de cada miembro; de ahí salen sus fantasmas (hasta
 * [MAX_MIEMBROS_FANTASMA]), cada uno colocado a la distancia que llevaba con mi mismo tiempo parcial. Solo trabaja
 * mientras alguien lo observa y se apaga 5 s después; sin celda, sin identidad o sin pasadas, es null.
 */
@Singleton
class FantasmasGrupoEnVivo
    @Inject
    constructor(
        celdas: ProveedorCeldaEnCurso,
        comunidad: RepositorioComunidad,
        rejilla: FuenteRejilla,
        @ApplicationScope alcance: CoroutineScope,
    ) : ProveedorFantasmasGrupo {
        @OptIn(ExperimentalCoroutinesApi::class)
        override val miembros: StateFlow<MiembrosEnCelda?> =
            celdas.celda
                .map { it?.celdaId }
                .distinctUntilChanged()
                .flatMapLatest { id ->
                    if (id == null) {
                        flowOf<MiembrosEnCelda?>(null)
                    } else {
                        flow<MiembrosEnCelda?> {
                            val tramo =
                                rejilla
                                    .datos()
                                    ?.celdas
                                    ?.firstOrNull { it.id == id }
                                    ?.comoTramo()
                            if (tramo == null) {
                                emit(null)
                            } else {
                                val seguidor = SeguidorGrupo(tramo)
                                emitAll(
                                    combine(
                                        celdas.celda.filterNotNull().filter { it.celdaId == id },
                                        comunidad.clasificacionConCurvas(id),
                                        comunidad.estado.map { it.yo },
                                    ) { celda, clasificaciones, yo ->
                                        seguidor.calcular(celda, clasificaciones, yo, MAX_MIEMBROS_FANTASMA)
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
 * Un puesto por miembro con pasada en la celda: el de su mejor tiempo entre todos mis grupos (un miembro puede estar en
 * varios), sin contarme a mí ni a quien no tiene curva. De más rápido a más lento (a igualdad, por autor) y como mucho
 * [maximo]. Sin identidad ([yo] null) no se puede saber quién soy y no sale nadie.
 */
internal fun elegirMiembros(
    clasificaciones: Map<Grupo, ClasificacionCelda>,
    yo: Miembro?,
    maximo: Int = MAX_MIEMBROS_FANTASMA,
): List<PuestoCelda> {
    if (yo == null) return emptyList()
    return clasificaciones.values
        .flatMap { it.puestos }
        .filter { it.miembro.autor != yo.autor && it.curva.sirve() }
        .groupBy { it.miembro.autor }
        .values
        .map { puestos -> puestos.minWith(compareBy({ it.totalMs }, { it.puesto })) }
        .sortedWith(compareBy({ it.totalMs }, { it.miembro.autor }))
        .take(maximo)
}

/**
 * Coloca a los miembros del grupo sobre una celda: guarda el [Fantasma] de la curva de cada uno para no reconstruir la
 * traza en cada fijación. No es concurrente: lo usa una sola corrutina.
 */
internal class SeguidorGrupo(
    private val celda: Tramo,
) {
    private class Curva(
        val pasada: Pasada,
        val fantasma: Fantasma?,
    )

    private val curvas = HashMap<String, Curva>()

    fun calcular(
        enCurso: CeldaEnCurso,
        clasificaciones: Map<Grupo, ClasificacionCelda>,
        yo: Miembro?,
        maximo: Int = MAX_MIEMBROS_FANTASMA,
    ): MiembrosEnCelda? {
        val puestos = elegirMiembros(clasificaciones, yo, maximo)
        curvas.keys.retainAll(puestos.map { it.miembro.autor }.toSet())
        val miembros =
            puestos.mapNotNull { puesto ->
                val pasada = puesto.curva ?: return@mapNotNull null
                val posicion = fantasmaDe(puesto.miembro.autor, pasada)?.posicionEn(enCurso.parcialMs)
                posicion?.let {
                    val miembro = puesto.miembro
                    val amigo = AmigoFantasma(miembro.autor, nombreCorto(miembro.seudonimo), miembro.color)
                    MiembroEnCelda(FantasmaEnCurso(TipoFantasma.AMIGO, it, amigo), deltaCon(pasada, enCurso))
                }
            }
        return if (miembros.isEmpty()) null else MiembrosEnCelda(enCurso.celdaId, enCurso.distanciaM, miembros)
    }

    private fun fantasmaDe(
        autor: String,
        pasada: Pasada,
    ): Fantasma? {
        val guardada = curvas[autor]
        if (guardada != null && guardada.pasada === pasada) return guardada.fantasma
        val fantasma =
            try {
                Fantasma(celda, pasada.copy(tramoId = celda.id))
            } catch (_: IllegalArgumentException) {
                null
            }
        curvas[autor] = Curva(pasada, fantasma)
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
