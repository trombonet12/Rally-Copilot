package app.trombito.rallycopilot.ui.mapa

import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.ComparadorRutas
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import app.trombito.rallycopilot.ui.navegacion.NavegacionUiState
import app.trombito.rallycopilot.ui.navegacion.OpcionRuta
import app.trombito.rallycopilot.ui.navegacion.VistaPrevia

/** Id de la candidata «Tu camino» (las demás llevan el nombre de su perfil). */
internal const val ID_CANDIDATA_HABITUAL = "habitual"

/** Id de la ruta que sale de un recálculo en marcha (una sola candidata: la nueva ruta del guiado). */
internal const val ID_CANDIDATA_RECALCULADA = "recalculada"

/**
 * Lo que la animación «buscando camino» necesita saber de la navegación en un instante, ya sin tipos de pantalla:
 * - [calculando]: hay un cálculo de ruta en curso hacia [destino] desde [origen] (vista previa cargando o guiado
 *   recalculando).
 * - [candidatas] y [elegida]: las rutas ya calculadas (vacías mientras se calcula) y la que se queda.
 * - [libre]: conducción libre con su [rumbo] y [velocidadMs] (si se conoce); ahí se enseña el camino probable por
 *   delante.
 * - [animable]: es la vista previa de una ruta (cargando o ya con rutas): ahí, al llegar las rutas, se hace la
 *   animación de 5 s. Guiando (incluido el recálculo en marcha, que no se anima para no distraer) no es animable.
 */
internal data class SituacionBusqueda(
    val calculando: Boolean = false,
    val origen: PuntoGeo? = null,
    val destino: PuntoGeo? = null,
    val candidatas: List<CandidataExploracion> = emptyList(),
    val elegida: String? = null,
    val libre: Boolean = false,
    val rumbo: Double? = null,
    val velocidadMs: Double? = null,
    val animable: Boolean = false,
) {
    /** Hay con qué empezar una búsqueda: un cálculo en curso con origen y destino conocidos. */
    val buscable: Boolean get() = calculando && origen != null && destino != null
}

/**
 * La [SituacionBusqueda] de la navegación y la [posicion] actuales. Guiando solo hay búsqueda al recalcular; en reposo,
 * con vista previa, mientras alguna ruta carga; en libre, el camino probable (necesita origen y rumbo).
 */
internal fun situacionBusqueda(
    navegacion: NavegacionUiState,
    posicion: Fijacion?,
): SituacionBusqueda {
    val origen = posicion?.punto
    val control = navegacion.control
    val previa = navegacion.vistaPrevia
    return when {
        control is EstadoNavegacion.Guiando -> {
            situacionGuiando(control, origen)
        }

        navegacion.enReposo && previa != null -> {
            situacionVistaPrevia(previa, origen)
        }

        control is EstadoNavegacion.Libre -> {
            SituacionBusqueda(
                origen = origen,
                libre = true,
                rumbo = posicion?.rumboGrados,
                velocidadMs = posicion?.velocidadMs,
            )
        }

        else -> {
            SituacionBusqueda()
        }
    }
}

private fun situacionGuiando(
    guiado: EstadoNavegacion.Guiando,
    origen: PuntoGeo?,
): SituacionBusqueda {
    val destino = guiado.destino.punto
    if (guiado.recalculando) return SituacionBusqueda(calculando = true, origen = origen, destino = destino)
    val nueva = CandidataExploracion(ID_CANDIDATA_RECALCULADA, TipoCandidata.RAPIDA, guiado.ruta.puntos)
    return SituacionBusqueda(origen = origen, destino = destino, candidatas = listOf(nueva), elegida = nueva.id)
}

private fun situacionVistaPrevia(
    previa: VistaPrevia,
    origen: PuntoGeo?,
): SituacionBusqueda {
    val destino = previa.destino.punto
    val calculando = !previa.sinPosicion && previa.opciones.values.any { it is OpcionRuta.Cargando }
    if (calculando) return SituacionBusqueda(calculando = true, origen = origen, destino = destino, animable = true)
    val rutas = candidatasDe(previa)
    val elegida = previa.rutaElegida?.let { ruta -> rutas.firstOrNull { it.second.esLa(ruta) }?.first?.id }
    return SituacionBusqueda(
        origen = origen,
        destino = destino,
        candidatas = rutas.map { it.first },
        elegida = elegida,
        animable = true,
    )
}

/**
 * Las rutas de la vista previa que se enseñan como chip, en este orden: la rápida, las variantes y «Tu camino». Cada
 * una con su ruta para poder emparejar la elegida (una repetida detrás de otra no tiene chip).
 */
private fun candidatasDe(previa: VistaPrevia): List<Pair<CandidataExploracion, Ruta>> {
    val porPerfil =
        previa.perfilesVisibles.mapNotNull { perfil ->
            (previa.opciones[perfil] as? OpcionRuta.Lista)?.let { opcion ->
                val tipo = if (perfil == PerfilRuta.MAS_RAPIDA) TipoCandidata.RAPIDA else TipoCandidata.VARIANTE
                CandidataExploracion(perfil.name, tipo, opcion.ruta.puntos) to opcion.ruta
            }
        }
    val habitual =
        previa.habitual?.let {
            CandidataExploracion(ID_CANDIDATA_HABITUAL, TipoCandidata.TU_CAMINO, it.ruta.puntos) to it.ruta
        }
    return porPerfil + listOfNotNull(habitual)
}

/** Es la misma ruta que [otra]: la misma instancia o la misma geometría. */
private fun Ruta.esLa(otra: Ruta): Boolean = this === otra || ComparadorRutas.sonIguales(this, otra)
