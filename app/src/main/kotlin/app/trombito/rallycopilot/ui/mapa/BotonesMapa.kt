package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import app.trombito.rallycopilot.ui.comun.BotonRedondoMapa
import app.trombito.rallycopilot.ui.comun.ConLadoBotonMapa
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.copiloto.BotonModoCopiloto
import app.trombito.rallycopilot.ui.copiloto.CopilotoEnMapa
import app.trombito.rallycopilot.ui.navegacion.ETIQUETA_BUSCAR_GUIANDO
import app.trombito.rallycopilot.ui.navegacion.NavegacionEnMapa
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.tutorial.ConPista
import app.trombito.rallycopilot.ui.tutorial.Pista

const val ETIQUETA_COLUMNA_BOTONES = "mapa-columna-botones"

/**
 * Los botones del mapa. A la derecha, siempre a la vista (también en marcha), solo [fijos]: capas, modo del copiloto y
 * brújula (o recentrar), con `null` donde falta el botón (su hueco queda reservado para que ninguno se desplace). Todo
 * lo demás son [acciones] del desplegable del panel inferior ([DesplegableConduccion]), con [queCanta] debajo.
 */
internal class BotonesMapa(
    /** De arriba abajo: capas, modo del copiloto y brújula (o recentrar). */
    val fijos: List<(@Composable () -> Unit)?> = emptyList(),
    /**
     * Los botones de acción del desplegable, en orden: notas grandes, «Salir juntos» (solo con grupos y sin salida en
     * marcha) y, guiando, buscar. La radio la añade el propio desplegable. El micrófono ya no está aquí: va en la fila
     * de la hoja.
     */
    val acciones: List<@Composable () -> Unit> = emptyList(),
    /** El copiloto está en silencio: la línea plegada del desplegable lo recuerda con un icono. */
    val silenciado: Boolean = false,
    /** «Qué canta»: los interruptores de lo que dice el copiloto, bajo los botones de acción ([SeccionQueCanta]). */
    val queCanta: (@Composable () -> Unit)? = null,
)

/**
 * Los tres botones de la columna derecha, todos de 56 dp y siempre en su hueco. De abajo arriba: brújula (o «mi
 * ubicación» si el mapa se movió), modo del copiloto (solo cambia de modo, con un menú a su izquierda) y capas. Sin
 * mapa (modo de notas grandes) no hay capas ni brújula, pero su hueco se respeta. Notas grandes, «Salir juntos» y
 * buscar (guiando) van como [BotonesMapa.acciones] al desplegable, con los chips de «Qué canta». En el mapa en reposo,
 * antes de pulsar la bandera ([esperandoBandera]), solo quedan capas y brújula: sin copiloto no hay modo ni acciones.
 */
@Suppress("LongParameterList") // estado, vista, acciones, navegación, copiloto y menú son los bloques de la pantalla
internal fun botonesDeLaColumna(
    estado: MapaUiState,
    vista: EstadoVistaMapa,
    acciones: AccionesMapa,
    navegacion: NavegacionEnMapa,
    copiloto: CopilotoEnMapa,
    menu: MenuAbierto,
    sesion: SesionEnMapa = SesionEnMapa(),
): BotonesMapa {
    val grandes = copiloto.estado.notasGrandes
    val modo = copiloto.estado.modo
    val sigueAlCoche = vista.siguiendo || estado.posicion == null
    // Sin mapa (notas grandes) no hay capas ni brújula: su hueco queda vacío para que el modo no salte al cambiar.
    val fijos: List<(@Composable () -> Unit)?> =
        listOf(
            if (grandes) null else ({ BotonCapas(menu.actual == MenuMapa.CAPAS, { menu.alternar(MenuMapa.CAPAS) }) }),
            {
                ConPista(Pista.MAPA, stringResource(R.string.pista_mapa)) {
                    BotonModoCopiloto(
                        modo = modo,
                        abierto = menu.actual == MenuMapa.COPILOTO,
                        onAbrir = { menu.cambiar(if (it) MenuMapa.COPILOTO else MenuMapa.NINGUNO) },
                        onModo = copiloto.acciones.onModo,
                    )
                }
            },
            if (grandes) {
                null
            } else {
                {
                    BotonOrientacion(
                        estado.orientacion,
                        acciones.onOrientacion,
                        siguiendo = sigueAlCoche,
                        onRecentrar = acciones.onRecentrar,
                    )
                }
            },
        )
    if (esperandoBandera(navegacion)) return BotonesMapa(fijos.mapIndexed { i, boton -> if (i == 1) null else boton })
    val botonesAccion = botonesDeAccion(copiloto, sesion, navegacion)
    return BotonesMapa(
        fijos,
        botonesAccion,
        silenciado = modo == ModoCopiloto.SILENCIO,
        queCanta = { SeccionQueCanta(copiloto) },
    )
}

/**
 * Columna de botones redondos de 56 dp con 12 dp de hueco, anclada abajo a la derecha: capas, modo y brújula, siempre
 * a la vista y cada uno en su hueco (si falta uno se reserva el espacio).
 */
@Composable
internal fun ColumnaBotonesMapa(
    botones: BotonesMapa,
    modifier: Modifier = Modifier,
) {
    ConLadoBotonMapa(Medidas.botonMapa) {
        Column(
            modifier.testTag(ETIQUETA_COLUMNA_BOTONES),
            verticalArrangement = Arrangement.spacedBy(Espacio.m),
            horizontalAlignment = Alignment.End,
        ) {
            botones.fijos.forEach { boton -> boton?.invoke() ?: Spacer(Modifier.size(Medidas.botonMapa)) }
        }
    }
}

/**
 * El mapa en reposo antes de la bandera: sin conducir (ni libre ni guiando) y con el callback de la bandera conectado
 * ([app.trombito.rallycopilot.ui.navegacion.AccionesNavegacion.onEmpezarLibre]). Entonces no hay hoja de conducción,
 * avisos ni acciones: solo la barra «¿A dónde?» y la bandera. Sin el callback (las pantallas que no lo conectan) el
 * mapa se comporta como siempre.
 */
internal fun esperandoBandera(navegacion: NavegacionEnMapa): Boolean =
    navegacion.acciones.onEmpezarLibre != null && navegacion.estado.control is EstadoNavegacion.Inactiva

/**
 * Los botones de acción del desplegable: notas grandes, «Salir juntos» (con grupos y sin salida en marcha) y, guiando,
 * buscar (abre la búsqueda sobre el mapa). El silencio es un modo más del menú del casco y el micrófono va en la fila
 * de la hoja.
 */
private fun botonesDeAccion(
    copiloto: CopilotoEnMapa,
    sesion: SesionEnMapa,
    navegacion: NavegacionEnMapa,
): List<@Composable () -> Unit> {
    val grandes = copiloto.estado.notasGrandes
    val guiando = navegacion.estado.control is EstadoNavegacion.Guiando
    return listOfNotNull<@Composable () -> Unit>(
        {
            BotonNotasGrandes(
                grandes,
                { copiloto.acciones.onNotasGrandes(!grandes) },
                etiqueta = stringResource(R.string.desplegable_notas),
            )
        },
        // Sin salida en marcha y con grupos creados: «Salir juntos». Con salida va el panel de la salida.
        if (sesion.activa == null && sesion.salirJuntos.visible) {
            {
                BotonSalirJuntos(
                    sesion.salirJuntos,
                    sesion.accionesSalirJuntos,
                    etiqueta = stringResource(R.string.desplegable_salir_juntos),
                )
            }
        } else {
            null
        },
        // Buscar destino en libre es la barra «¿A dónde?»; guiando no hay barra y es una acción más.
        if (guiando) {
            {
                BotonRedondoMapa(
                    descripcion = stringResource(R.string.navegacion_ui_buscar_guiando),
                    onClick = navegacion.acciones.onAbrirBusqueda,
                    modifier = Modifier.testTag(ETIQUETA_BUSCAR_GUIANDO),
                    etiqueta = stringResource(R.string.conduccion_buscar),
                ) {
                    Icon(Iconos.Lupa, contentDescription = null, modifier = Modifier.size(Medidas.iconoBotonMapa))
                }
            }
        } else {
            null
        },
    )
}
