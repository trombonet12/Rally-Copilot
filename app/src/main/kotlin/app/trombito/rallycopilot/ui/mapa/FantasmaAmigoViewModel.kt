package app.trombito.rallycopilot.ui.mapa

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.domain.comunidad.AmigoEnCelda
import app.trombito.rallycopilot.domain.comunidad.MAX_MIEMBROS_FANTASMA
import app.trombito.rallycopilot.domain.comunidad.MiembroEnCelda
import app.trombito.rallycopilot.domain.comunidad.MiembrosEnCelda
import app.trombito.rallycopilot.domain.comunidad.ProveedorFantasmaAmigo
import app.trombito.rallycopilot.domain.comunidad.ProveedorFantasmasGrupo
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Sin grupo (pruebas y valor por defecto): nunca hay miembros con pasada en la celda. */
private object SinFantasmasGrupo : ProveedorFantasmasGrupo {
    override val miembros: StateFlow<MiembrosEnCelda?> = MutableStateFlow(null)
}

/**
 * Los fantasmas del grupo para el mapa (H46): el de CADA miembro con pasada en la celda de la rejilla que se recorre
 * ([fantasmas], hasta [MAX_MIEMBROS_FANTASMA]; cada uno con color, inicial, nombre, velocidad y distancia, que se ven
 * en su tarjeta al tocarlo) y, aparte, el del líder o el rival fijado ([fantasma]). Todos ellos hablan en la charla,
 * firmados con su nombre y de uno en uno (ver [CharlaFantasmasViewModel]). Si el rival fijado no está entre los
 * mejores miembros, se suma igualmente. El mapa los añade a los fantasmas del tramo con [fantasmasConAmigos].
 * [referencia] trae lo que la tarjeta necesita del jugador (sus metros en la celda y la diferencia de tiempo con cada
 * miembro) y se suma con [ReferenciaJugador.mas] a la del récord y la media.
 */
@HiltViewModel
class FantasmaAmigoViewModel
    @Inject
    constructor(
        proveedor: ProveedorFantasmaAmigo,
        grupo: ProveedorFantasmasGrupo = SinFantasmasGrupo,
    ) : ViewModel() {
        /** El fantasma del líder o del rival fijado; null si no hay celda en curso, grupo o rival con curva. */
        val fantasma: StateFlow<FantasmaEnCurso?> =
            proveedor.amigo
                .map { it?.fantasma }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), null)

        /** Los fantasmas de todos los miembros del grupo con pasada en la celda (el líder o rival incluido). */
        val fantasmas: StateFlow<List<FantasmaEnCurso>> =
            combine(proveedor.amigo, grupo.miembros) { amigo, miembros -> fantasmasDelGrupo(amigo, miembros) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), emptyList())

        val referencia: StateFlow<ReferenciaJugador?> =
            combine(proveedor.amigo, grupo.miembros) { amigo, miembros -> referenciaDelGrupo(amigo, miembros) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), null)
    }

/**
 * Los fantasmas de los [miembros] con pasada en la celda y, si no está entre ellos (rival fijado fuera de los mejores),
 * el del [amigo] elegido para correr. El elegido se coloca el último, como hasta ahora.
 */
internal fun fantasmasDelGrupo(
    amigo: AmigoEnCelda?,
    miembros: MiembrosEnCelda?,
): List<FantasmaEnCurso> {
    val delGrupo = miembros?.miembros.orEmpty().map { it.fantasma }
    val elegido = amigo?.fantasma ?: return delGrupo
    val autor = elegido.amigo?.autor
    return delGrupo.filter { it.amigo?.autor != autor } + elegido
}

/**
 * Lo que necesitan el rótulo y la tarjeta de los miembros: mis metros en la celda (los mismos para todos) y la
 * diferencia de tiempo con cada uno por su autor; la del [amigo] elegido sigue también bajo el tipo AMIGO.
 */
internal fun referenciaDelGrupo(
    amigo: AmigoEnCelda?,
    miembros: MiembrosEnCelda?,
): ReferenciaJugador? {
    val distanciaM = amigo?.distanciaM ?: miembros?.distanciaM ?: return null
    val porAutor: Map<String, Long?> =
        miembros
            ?.miembros
            .orEmpty()
            .mapNotNull(::deltaDeMiembro)
            .toMap() +
            listOfNotNull(
                amigo?.let {
                    it.fantasma.amigo
                        ?.autor
                        ?.to(it.deltaMs)
                },
            )
    return ReferenciaJugador(
        progresoM = mapOf(TipoFantasma.AMIGO to distanciaM),
        deltaMs = if (amigo != null) mapOf(TipoFantasma.AMIGO to amigo.deltaMs) else emptyMap(),
        deltaPorAutor = porAutor,
    )
}

private fun deltaDeMiembro(miembro: MiembroEnCelda): Pair<String, Long?>? =
    miembro.fantasma.amigo
        ?.autor
        ?.let { it to miembro.deltaMs }

/** Los fantasmas del tramo ([delTramo]) más el del [amigo] (si lo hay), que se dibuja el último. */
internal fun fantasmasConAmigo(
    delTramo: List<FantasmaEnCurso>,
    amigo: FantasmaEnCurso?,
): List<FantasmaEnCurso> = if (amigo == null) delTramo else delTramo + amigo

/** Los fantasmas del tramo ([delTramo]) más los de los miembros del grupo ([miembros]), que se dibujan los últimos. */
internal fun fantasmasConAmigos(
    delTramo: List<FantasmaEnCurso>,
    miembros: List<FantasmaEnCurso>,
): List<FantasmaEnCurso> = delTramo + miembros
