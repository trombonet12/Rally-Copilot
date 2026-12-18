package app.trombito.rallycopilot.ui.mapa

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.copiloto.AccionesCopiloto
import app.trombito.rallycopilot.ui.copiloto.CopilotoUiState
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_AVISAR_INCIDENCIAS
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_AVISAR_RADARES
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_AVISAR_VELOCIDAD
import app.trombito.rallycopilot.ui.navegacion.notas.iconoAviso
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.LocalColoresRally
import app.trombito.rallycopilot.ui.theme.Medidas

const val ETIQUETA_AVISAR_CRUCES = "rapidos-avisar-cruces"
const val ETIQUETA_AVISAR_PUENTES = "rapidos-avisar-puentes"
const val ETIQUETA_AVISAR_RESALTOS = "rapidos-avisar-resaltos"
const val ETIQUETA_AVISAR_RASANTES = "rapidos-avisar-rasantes"
const val ETIQUETA_AVISAR_SALIDAS_AUTOPISTA = "rapidos-avisar-salidas-autopista"
const val ETIQUETA_AVISAR_ROTONDAS = "rapidos-avisar-rotondas"
const val ETIQUETA_MOSTRAR_EXPLORACION = "rapidos-mostrar-exploracion"

/** Prefijo de la etiqueta del chip de cada [TipoAviso] sin interruptor propio (más su nombre en minúsculas). */
const val ETIQUETA_AVISO_TIPO_PREFIJO = "avisos-tipo-"

private val LADO_ICONO_CHIP = Medidas.iconoLista
private val ALTO_CHIP = 64.dp
private val ANCHO_HOJA_ESTRECHA = 300.dp
private const val COLUMNAS_ANCHO = 4
private const val COLUMNAS_ESTRECHO = 3
private const val OPACIDAD_APAGADO = 0.38f

/**
 * El icono de un chip: un dibujo del mapa ([dibujo]) o un vector ([vector]). [cuidado] lo pinta con el color de aviso,
 * como en el mapa.
 */
internal class IconoChip(
    @DrawableRes val dibujo: Int? = null,
    val vector: ImageVector? = null,
    val cuidado: Boolean = false,
)

/**
 * Un chip de «Qué canta»: el icono de una familia de avisos, su nombre corto y si se canta ([activo]); [onCambio]
 * recibe el valor nuevo. [grupo] es el bloque de la hoja bajo cuyo título se pinta.
 */
@Suppress("LongParameterList") // datos de presentación de un chip: agruparlos solo movería los campos a otra clase
internal class ChipQueCanta(
    val etiqueta: String,
    val icono: IconoChip,
    val nombre: String,
    val descripcion: String,
    val activo: Boolean,
    val onCambio: (Boolean) -> Unit,
    val grupo: GrupoQueCanta,
)

/** El nombre corto de un tipo de aviso: su palabra («resalto», «badén») o, sin ella, su frase; con mayúscula. */
internal fun nombreChip(tipo: TipoAviso): String =
    tipo.palabra.ifBlank { tipo.frase }.replaceFirstChar { it.uppercase() }

/**
 * Los chips de «Qué canta», en este orden: los 18 tipos de aviso con el icono que lleva cada uno en el mapa, la salida
 * de autopista, los tres avisos por voz (radares e incidencias, que además ocultan su capa del mapa, y velocidad) y la
 * animación «buscando camino». Cada chip lleva su [GrupoQueCanta] (la hoja los pinta agrupados, ver
 * [GruposQueCanta]).
 * Cruces, puentes, resaltos, rasantes y rotondas siguen con sus interruptores de siempre; el resto de tipos se
 * silencian con [CopilotoUiState.tiposAvisoOcultos].
 */
@Composable
internal fun chipsQueCanta(
    estado: CopilotoUiState,
    acciones: AccionesCopiloto,
): List<ChipQueCanta> {
    val porTipo =
        TipoAviso.entries.map { tipo ->
            val (etiqueta, activo, cambio) = interruptorDeTipo(tipo, estado, acciones)
            val nombre = nombreChip(tipo)
            ChipQueCanta(
                etiqueta = etiqueta,
                icono = IconoChip(iconoAviso(tipo), cuidado = tipo.esCuidado),
                nombre = nombre,
                descripcion = stringResource(R.string.conduccion_aviso_descripcion, nombre.lowercase()),
                activo = activo,
                onCambio = cambio,
                grupo = grupoDeTipo(tipo),
            )
        }
    return porTipo + chipsDeFamilias(estado, acciones)
}

/**
 * El grupo de la hoja de cada tipo de aviso. El `when` es exhaustivo a propósito: un tipo nuevo no compila hasta que
 * se le da grupo.
 */
internal fun grupoDeTipo(tipo: TipoAviso): GrupoQueCanta =
    when (tipo) {
        TipoAviso.PUENTE,
        TipoAviso.TUNEL,
        TipoAviso.ROTONDA,
        TipoAviso.ESTRECHA,
        TipoAviso.CRUCE,
        -> GrupoQueCanta.CARRETERA

        TipoAviso.PASO_A_NIVEL,
        TipoAviso.STOP,
        TipoAviso.CEDA,
        TipoAviso.SEMAFORO,
        TipoAviso.PASO_PEATONES,
        TipoAviso.CUIDADO,
        -> GrupoQueCanta.SENALES

        TipoAviso.BACHE,
        TipoAviso.BADEN,
        TipoAviso.BANDAS_SONORAS,
        TipoAviso.RASANTE,
        TipoAviso.CAMBIO_RASANTE,
        TipoAviso.SALTO,
        TipoAviso.COMPRESION,
        -> GrupoQueCanta.FIRME
    }

/** Los tipos que el interruptor de rasantes silencia además de la propia rasante (ver el filtro de indicaciones). */
private val TipoAviso.dependeDeRasantes: Boolean
    get() = this == TipoAviso.CAMBIO_RASANTE || this == TipoAviso.SALTO

/** Etiqueta, valor y cambio del chip de un [tipo]: su interruptor de siempre o la lista de tipos silenciados. */
private fun interruptorDeTipo(
    tipo: TipoAviso,
    estado: CopilotoUiState,
    acciones: AccionesCopiloto,
): Triple<String, Boolean, (Boolean) -> Unit> =
    when (tipo) {
        TipoAviso.CRUCE -> {
            Triple(ETIQUETA_AVISAR_CRUCES, estado.avisarCruces, acciones.onAvisarCruces)
        }

        TipoAviso.PUENTE -> {
            Triple(ETIQUETA_AVISAR_PUENTES, estado.avisarPuentes, acciones.onAvisarPuentes)
        }

        TipoAviso.BACHE -> {
            Triple(ETIQUETA_AVISAR_RESALTOS, estado.avisarResaltos, acciones.onAvisarResaltos)
        }

        TipoAviso.RASANTE -> {
            Triple(ETIQUETA_AVISAR_RASANTES, estado.avisarRasantes, acciones.onAvisarRasantes)
        }

        TipoAviso.ROTONDA -> {
            Triple(ETIQUETA_AVISAR_ROTONDAS, estado.avisarRotondas, acciones.onAvisarRotondas)
        }

        else -> {
            val cambio: (Boolean) -> Unit = { visible -> acciones.onAvisoVisible(tipo, visible) }
            val silenciado = tipo in estado.tiposAvisoOcultos || (tipo.dependeDeRasantes && !estado.avisarRasantes)
            Triple(ETIQUETA_AVISO_TIPO_PREFIJO + tipo.name.lowercase(), !silenciado, cambio)
        }
    }

/** Autopista, radares, incidencias y velocidad: las familias que no son un [TipoAviso] del cuaderno. */
@Composable
private fun chipsDeFamilias(
    estado: CopilotoUiState,
    acciones: AccionesCopiloto,
): List<ChipQueCanta> {
    val radaresVisibles = estado.avisarRadares && !estado.ocultarRadaresMapa
    val incidenciasVisibles = estado.avisarIncidencias && !estado.ocultarIncidenciasMapa
    return listOf(
        ChipQueCanta(
            etiqueta = ETIQUETA_AVISAR_SALIDAS_AUTOPISTA,
            icono = IconoChip(R.drawable.ic_nota_salida_autopista),
            nombre = stringResource(R.string.conduccion_aviso_autopista),
            descripcion = stringResource(R.string.conduccion_aviso_autopista_descripcion),
            activo = estado.avisarSalidasAutopista,
            onCambio = acciones.onAvisarSalidasAutopista,
            grupo = GrupoQueCanta.CARRETERA,
        ),
        // Radares e incidencias: la voz y la capa del mapa van juntas.
        ChipQueCanta(
            etiqueta = ETIQUETA_AVISAR_RADARES,
            icono = IconoChip(R.drawable.ic_alerta_radar),
            nombre = stringResource(R.string.avisos_radares),
            descripcion = stringResource(R.string.conduccion_radares_mapa_descripcion),
            activo = radaresVisibles,
            onCambio = { visible ->
                acciones.onAvisarRadares(visible)
                acciones.onOcultarRadaresMapa(!visible)
            },
            grupo = GrupoQueCanta.VIGILANCIA,
        ),
        ChipQueCanta(
            etiqueta = ETIQUETA_AVISAR_INCIDENCIAS,
            icono = IconoChip(R.drawable.ic_alerta_otra),
            nombre = stringResource(R.string.avisos_incidencias),
            descripcion = stringResource(R.string.conduccion_incidencias_mapa_descripcion),
            activo = incidenciasVisibles,
            onCambio = { visible ->
                acciones.onAvisarIncidencias(visible)
                acciones.onOcultarIncidenciasMapa(!visible)
            },
            grupo = GrupoQueCanta.VIGILANCIA,
        ),
        ChipQueCanta(
            etiqueta = ETIQUETA_AVISAR_VELOCIDAD,
            icono = IconoChip(vector = Iconos.Velocimetro),
            nombre = stringResource(R.string.avisos_velocidad),
            descripcion = stringResource(R.string.avisos_velocidad_descripcion),
            activo = estado.avisarVelocidad,
            onCambio = acciones.onAvisarVelocidad,
            grupo = GrupoQueCanta.VIGILANCIA,
        ),
        // La animación «buscando camino» del mapa: no es un aviso, pero se apaga junto a ellos.
        ChipQueCanta(
            etiqueta = ETIQUETA_MOSTRAR_EXPLORACION,
            icono = IconoChip(vector = Iconos.Explorar),
            nombre = stringResource(R.string.conduccion_exploracion),
            descripcion = stringResource(R.string.conduccion_exploracion_descripcion),
            activo = estado.mostrarExploracion,
            onCambio = acciones.onMostrarExploracion,
            grupo = GrupoQueCanta.MAPA,
        ),
    )
}

/** El dibujo o el vector de un [IconoChip] con un [tinte] y un [lado] cuadrado; decorativo (el nombre va aparte). */
@Composable
internal fun IconoDeChip(
    icono: IconoChip,
    tinte: Color,
    lado: Dp,
    modifier: Modifier = Modifier,
) {
    val dibujo = icono.dibujo
    val vector = icono.vector
    if (dibujo != null) {
        Icon(painterResource(dibujo), null, modifier.size(lado), tint = tinte)
    } else if (vector != null) {
        Icon(vector, null, modifier.size(lado), tint = tinte)
    }
}

/**
 * La rejilla de chips de «Qué canta»: 4 columnas (3 en una hoja estrecha, como la de apaisado) de celdas iguales; la
 * última fila se completa con huecos para que los chips no se estiren.
 */
@Composable
internal fun RejillaQueCanta(
    chips: List<ChipQueCanta>,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Con la letra del sistema grande los nombres («Incidencias») ya no caben en cuatro columnas sin partirse: el
        // ancho cuenta dividido por la escala de la letra.
        val anchoEfectivo = maxWidth / LocalDensity.current.fontScale
        val columnas = if (anchoEfectivo < ANCHO_HOJA_ESTRECHA) COLUMNAS_ESTRECHO else COLUMNAS_ANCHO
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
            chips.chunked(columnas).forEach { fila ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Espacio.s)) {
                    fila.forEach { chip -> ChipDeAviso(chip, Modifier.weight(1f)) }
                    repeat(columnas - fila.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * Un chip: celda redondeada con el icono arriba y el nombre debajo. Cantando se resalta (fondo y borde del acento);
 * silenciado, el icono y el nombre se apagan. Es un interruptor para TalkBack y toda la celda se toca.
 */
@Composable
private fun ChipDeAviso(
    chip: ChipQueCanta,
    modifier: Modifier = Modifier,
) {
    val colores = MaterialTheme.colorScheme
    val textoEstado = if (chip.activo) R.string.indicaciones_estado_activo else R.string.indicaciones_estado_inactivo
    val estado = stringResource(textoEstado)
    val tinte =
        when {
            !chip.activo -> colores.onSurface.copy(alpha = OPACIDAD_APAGADO)
            chip.icono.cuidado -> LocalColoresRally.current.aviso
            else -> colores.onSurface
        }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (chip.activo) colores.primaryContainer else colores.surfaceContainerHighest,
        contentColor = if (chip.activo) colores.onPrimaryContainer else colores.onSurface,
        border = if (chip.activo) BorderStroke(Medidas.bordeActivo, colores.primary) else null,
        modifier =
            modifier
                .heightIn(min = ALTO_CHIP)
                .testTag(chip.etiqueta)
                .toggleable(value = chip.activo, role = Role.Switch, onValueChange = chip.onCambio)
                .semantics {
                    contentDescription = chip.descripcion
                    stateDescription = estado
                    selected = chip.activo
                },
    ) {
        Column(
            modifier = Modifier.padding(Espacio.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            IconoDeChip(chip.icono, tinte, LADO_ICONO_CHIP)
            Text(
                text = chip.nombre,
                style = EtiquetaIcono,
                color = if (chip.activo) colores.onPrimaryContainer else colores.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}
