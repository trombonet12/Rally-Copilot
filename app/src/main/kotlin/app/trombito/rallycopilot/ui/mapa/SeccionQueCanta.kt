package app.trombito.rallycopilot.ui.mapa

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.ui.ajustes.ETIQUETA_NOTAS_SIMPLIFICADAS
import app.trombito.rallycopilot.ui.ajustes.FilaInterruptor
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.copiloto.CopilotoEnMapa
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono

/** La sección «Qué canta» de la hoja de conducción subida. */
const val ETIQUETA_QUE_CANTA = "mapa-que-canta"

/** Prefijo de la etiqueta del grupo de «Qué canta» (más el nombre del [GrupoQueCanta] en minúsculas). */
const val ETIQUETA_GRUPO_QUE_CANTA_PREFIJO = "mapa-que-canta-grupo-"

private val LADO_ICONO_GRUPO = 16.dp

/**
 * Los grupos en que «Qué canta» reparte sus chips, en el orden en que se pintan: primero lo que más se toca
 * conduciendo (la vigilancia: radares, incidencias y velocidad). [titulo] es corto; [icono] acompaña al título.
 */
internal enum class GrupoQueCanta(
    @StringRes val titulo: Int,
    val icono: IconoChip,
) {
    VIGILANCIA(R.string.conduccion_grupo_vigilancia, IconoChip(dibujo = R.drawable.ic_alerta_radar)),
    CARRETERA(R.string.conduccion_grupo_carretera, IconoChip(vector = Iconos.Curvas)),
    SENALES(R.string.conduccion_grupo_senales, IconoChip(vector = Iconos.Semaforo)),
    FIRME(R.string.conduccion_grupo_firme, IconoChip(vector = Iconos.Relieve)),
    MAPA(R.string.conduccion_grupo_mapa, IconoChip(vector = Iconos.Mapa)),
    ;

    /** La etiqueta de prueba del grupo. */
    val etiqueta: String get() = ETIQUETA_GRUPO_QUE_CANTA_PREFIJO + name.lowercase()
}

/** Los chips repartidos por grupo en el orden de [GrupoQueCanta]; los grupos sin chips no salen. */
internal fun agruparChips(chips: List<ChipQueCanta>): List<Pair<GrupoQueCanta, List<ChipQueCanta>>> =
    GrupoQueCanta.entries
        .map { grupo -> grupo to chips.filter { it.grupo == grupo } }
        .filter { (_, deGrupo) -> deGrupo.isNotEmpty() }

/**
 * Lo que el copiloto dice, en la hoja de conducción debajo de las acciones, en dos bloques con título corto. «Qué
 * canta»: los chips con el icono real del mapa de cada tipo de aviso (los 18, la salida de autopista, los radares, las
 * incidencias y la velocidad; radares e incidencias también ocultan su capa del mapa) agrupados bajo un título corto
 * con icono ([GrupoQueCanta]). «Lectura»: el interruptor de las notas simplificadas. Cada cambio se guarda y vale al
 * momento, sin cerrar la hoja ni parar la conducción. Colores del tema de la hoja.
 */
@Composable
internal fun SeccionQueCanta(
    copiloto: CopilotoEnMapa,
    modifier: Modifier = Modifier,
) {
    val estado = copiloto.estado
    val acciones = copiloto.acciones
    Column(
        modifier = modifier.fillMaxWidth().testTag(ETIQUETA_QUE_CANTA),
        verticalArrangement = Arrangement.spacedBy(Espacio.l),
    ) {
        BloqueConduccion(stringResource(R.string.desplegable_que_canta)) {
            GruposQueCanta(chipsQueCanta(estado, acciones))
        }
        BloqueConduccion(stringResource(R.string.conduccion_bloque_notas)) {
            FilaInterruptor(
                titulo = stringResource(R.string.ajustes_notas_simplificadas),
                marcado = estado.notasSimplificadas,
                onCambio = acciones.onNotasSimplificadas,
                etiqueta = ETIQUETA_NOTAS_SIMPLIFICADAS,
            )
        }
    }
}

/** Los chips de «Qué canta» en grupos: la cabecera de cada uno (icono y título) y debajo su rejilla. */
@Composable
internal fun GruposQueCanta(
    chips: List<ChipQueCanta>,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Espacio.m)) {
        agruparChips(chips).forEach { (grupo, deGrupo) ->
            Column(
                Modifier.fillMaxWidth().testTag(grupo.etiqueta),
                verticalArrangement = Arrangement.spacedBy(Espacio.xs),
            ) {
                CabeceraDeGrupo(grupo)
                RejillaQueCanta(deGrupo)
            }
        }
    }
}

/** El icono pequeño y el título corto de un grupo; el título es un encabezado para TalkBack. */
@Composable
private fun CabeceraDeGrupo(grupo: GrupoQueCanta) {
    val color = MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier.padding(horizontal = Espacio.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.xs),
    ) {
        IconoDeChip(grupo.icono, color, LADO_ICONO_GRUPO)
        Text(
            text = stringResource(grupo.titulo),
            style = EtiquetaIcono,
            color = color,
            modifier = Modifier.semantics { heading() },
        )
    }
}
