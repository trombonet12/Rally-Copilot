package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import app.trombito.rallycopilot.ui.comun.ConLadoBotonMapa
import app.trombito.rallycopilot.ui.copiloto.BotonMicrofono
import app.trombito.rallycopilot.ui.copiloto.BotonModoCopiloto
import app.trombito.rallycopilot.ui.copiloto.BotonSilencio
import app.trombito.rallycopilot.ui.copiloto.CopilotoEnMapa
import app.trombito.rallycopilot.ui.copiloto.modoAlAlternarSilencio
import app.trombito.rallycopilot.ui.navegacion.NavegacionEnMapa
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.tutorial.ConPista
import app.trombito.rallycopilot.ui.tutorial.Pista

const val ETIQUETA_COLUMNA_BOTONES = "mapa-columna-botones"

/**
 * Los botones del mapa. A la derecha, siempre a la vista (también en marcha), solo [fijos]: capas, modo del copiloto y
 * brújula (o recentrar), con `null` donde falta el botón (su hueco queda reservado para que ninguno se desplace). Todo
 * lo demás son [acciones] del desplegable del panel inferior ([DesplegableConduccion]).
 */
internal class BotonesMapa(
    /** De arriba abajo: capas, modo del copiloto y brújula (o recentrar). */
    val fijos: List<(@Composable () -> Unit)?> = emptyList(),
    /**
     * Los botones de acción del desplegable, en orden: silencio, micrófono (solo guiando o en libre), notas grandes y
     * «Salir juntos» (solo con grupos y sin salida en marcha). La radio la añade el propio desplegable.
     */
    val acciones: List<@Composable () -> Unit> = emptyList(),
    /** El copiloto está en silencio: la línea plegada del desplegable lo recuerda con un icono. */
    val silenciado: Boolean = false,
)

/**
 * Los tres botones de la columna derecha, todos de 56 dp y siempre en su hueco. De abajo arriba: brújula (o «mi
 * ubicación» si el mapa se movió), modo del copiloto y capas. Sin mapa (modo de notas grandes) no hay capas ni brújula,
 * pero su hueco se respeta. Silencio, micrófono, notas grandes y «Salir juntos» van como [BotonesMapa.acciones] al
 * desplegable. [modoAnterior] es el último modo del copiloto con voz.
 */
@Suppress("LongParameterList") // estado, vista, acciones, navegación, copiloto y menú son los bloques de la pantalla
internal fun botonesDeLaColumna(
    estado: MapaUiState,
    vista: EstadoVistaMapa,
    acciones: AccionesMapa,
    navegacion: NavegacionEnMapa,
    copiloto: CopilotoEnMapa,
    menu: MenuAbierto,
    modoAnterior: ModoCopiloto,
    sesion: SesionEnMapa = SesionEnMapa(),
): BotonesMapa {
    val control = navegacion.estado.control
    val grandes = copiloto.estado.notasGrandes
    val hablar = control is EstadoNavegacion.Guiando || control is EstadoNavegacion.Libre
    val modo = copiloto.estado.modo
    val sigueAlCoche = vista.siguiendo || estado.posicion == null
    // Sin mapa (notas grandes) no hay capas ni brújula: su hueco queda vacío para que el modo no salte al cambiar.
    val fijos: List<(@Composable () -> Unit)?> =
        listOf(
            if (grandes) null else ({ BotonCapas(menu.actual == MenuMapa.CAPAS, { menu.alternar(MenuMapa.CAPAS) }) }),
            {
                ConPista(Pista.MAPA, stringResource(R.string.pista_mapa)) {
                    BotonModoCopiloto(modo, menu.actual == MenuMapa.COPILOTO, { menu.alternar(MenuMapa.COPILOTO) })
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
    val botonesAccion = botonesDeAccion(copiloto, sesion, modoAnterior, hablar)
    return BotonesMapa(fijos, botonesAccion, silenciado = modo == ModoCopiloto.SILENCIO)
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
 * Los botones de acción del desplegable: silencio, micrófono (solo guiando o en libre), notas grandes y «Salir juntos»
 * (con grupos y sin salida en marcha).
 */
private fun botonesDeAccion(
    copiloto: CopilotoEnMapa,
    sesion: SesionEnMapa,
    modoAnterior: ModoCopiloto,
    hablar: Boolean,
): List<@Composable () -> Unit> {
    val grandes = copiloto.estado.notasGrandes
    val modo = copiloto.estado.modo
    return listOfNotNull<@Composable () -> Unit>(
        {
            BotonSilencio(
                silenciado = modo == ModoCopiloto.SILENCIO,
                onClick = { copiloto.acciones.onModo(modoAlAlternarSilencio(modo, modoAnterior)) },
                etiqueta = stringResource(R.string.desplegable_silencio),
            )
        },
        if (hablar) {
            {
                BotonMicrofono(
                    copiloto.estado.escuchando,
                    copiloto.acciones.onEscuchar,
                    etiqueta = stringResource(R.string.desplegable_microfono),
                )
            }
        } else {
            null
        },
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
    )
}
