@file:Suppress("TooManyFunctions") // un grupo de opciones y sus filas por función

package app.trombito.rallycopilot.ui.repeticion

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.repeticion.PistaMusica
import app.trombito.rallycopilot.domain.repeticion.ZonaPrivadaGuardada
import app.trombito.rallycopilot.motor.repeticion.DuracionVideo
import app.trombito.rallycopilot.motor.repeticion.FormatoVideo
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import app.trombito.rallycopilot.ui.comun.BotonIcono
import app.trombito.rallycopilot.ui.comun.ChipIconoWrc
import app.trombito.rallycopilot.ui.comun.EstadoBotonIcono
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.OpcionSegmento
import app.trombito.rallycopilot.ui.comun.SelectorSegmentadoWrc
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import kotlin.math.roundToInt

const val ETIQUETA_REPETICION_FORMATO = "repeticion-formato"
const val ETIQUETA_REPETICION_DURACION = "repeticion-duracion"
const val ETIQUETA_REPETICION_RECORTE_INICIO = "repeticion-recorte-inicio"
const val ETIQUETA_REPETICION_RECORTE_FIN = "repeticion-recorte-fin"
const val ETIQUETA_REPETICION_RECORTE_LIMITE = "repeticion-recorte-limite"
const val ETIQUETA_REPETICION_VELOCIDAD = "repeticion-velocidad"
const val ETIQUETA_REPETICION_LOGO = "repeticion-logo"
const val ETIQUETA_REPETICION_RELIEVE = "repeticion-relieve"
const val ETIQUETA_REPETICION_DESTACADOS = "repeticion-destacados"
const val ETIQUETA_REPETICION_ORBITAS = "repeticion-orbitas"
const val ETIQUETA_REPETICION_MUSICA_PREFIJO = "repeticion-musica-"
const val ETIQUETA_REPETICION_VOZ_COPILOTO = "repeticion-voz-copiloto"
const val ETIQUETA_REPETICION_PREVIA_PREFIJO = "repeticion-previa-musica-"
const val ETIQUETA_REPETICION_ZONA_PREFIJO = "repeticion-zona-"
const val ETIQUETA_REPETICION_EDITAR_ZONAS = "repeticion-editar-zonas"

private const val RECORTE_MAX_M = 2_000
private const val PASO_RECORTE_M = 50
private const val RELIEVE_SUAVE = 1.0
private const val RELIEVE_NORMAL = 1.25
private const val RELIEVE_ALTO = 1.5
private const val INTENSIDAD_NADA = 0.0
private const val INTENSIDAD_NORMAL = 1.0
private const val INTENSIDAD_MUCHO = 2.0

/** Un grupo de opciones: título con icono y los controles dentro de una tarjeta. */
@Composable
internal fun GrupoOpciones(
    @StringRes titulo: Int,
    icono: ImageVector,
    modifier: Modifier = Modifier,
    contenido: @Composable () -> Unit,
) {
    TarjetaWrc(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.s),
            modifier = Modifier.padding(bottom = Espacio.m),
        ) {
            Icon(icono, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                text = stringResource(titulo),
                style = Cuerpo,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(Espacio.m)) { contenido() }
    }
}

@Composable
private fun <T> SelectorOpcion(
    etiqueta: String,
    opciones: List<OpcionSegmento<T>>,
    seleccionada: T,
    onSeleccion: (T) -> Unit,
) {
    Box(Modifier.testTag(etiqueta)) { SelectorSegmentadoWrc(opciones, seleccionada, onSeleccion) }
}

/** Formato y duración, los dos ajustes que más cambian el vídeo. */
@Composable
internal fun OpcionesFormatoDuracion(
    opciones: OpcionesRepeticion,
    acciones: AccionesRepeticion,
) {
    GrupoOpciones(R.string.repeticion_grupo_formato, Iconos.Claqueta) {
        SelectorOpcion(
            etiqueta = ETIQUETA_REPETICION_FORMATO,
            opciones =
                listOf(
                    OpcionSegmento(FormatoVideo.VERTICAL_9_16, stringResource(R.string.repeticion_formato_vertical)),
                    OpcionSegmento(
                        FormatoVideo.HORIZONTAL_16_9,
                        stringResource(R.string.repeticion_formato_horizontal),
                    ),
                    OpcionSegmento(FormatoVideo.LOS_DOS, stringResource(R.string.repeticion_formato_dos)),
                ),
            seleccionada = opciones.formato,
            onSeleccion = acciones.onFormato,
        )
    }
    GrupoOpciones(R.string.repeticion_grupo_duracion, Iconos.Cronometro) {
        SelectorOpcion(
            etiqueta = ETIQUETA_REPETICION_DURACION,
            opciones =
                listOf(
                    OpcionSegmento(DuracionVideo.CORTA_30, stringResource(R.string.repeticion_duracion_30)),
                    OpcionSegmento(DuracionVideo.NORMAL_60, stringResource(R.string.repeticion_duracion_60)),
                    OpcionSegmento(DuracionVideo.LARGA_120, stringResource(R.string.repeticion_duracion_120)),
                    OpcionSegmento(DuracionVideo.AUTOMATICA, stringResource(R.string.repeticion_duracion_auto)),
                ),
            seleccionada = opciones.duracion,
            onSeleccion = acciones.onDuracion,
        )
    }
}

/**
 * Recorte de inicio y fin en metros: 0 (nada) a 2 km de 50 en 50, sin pasar de lo que deja el viaje ([limiteM], null si
 * no se sabe): entre los dos extremos nunca se quita toda la ruta.
 */
@Composable
internal fun OpcionesRecorte(
    opciones: OpcionesRepeticion,
    limiteM: Double?,
    acciones: AccionesRepeticion,
) {
    val tope = limiteM?.roundToInt() ?: Int.MAX_VALUE
    GrupoOpciones(R.string.repeticion_grupo_recorte, Iconos.Tijeras) {
        DeslizadorRecorte(
            titulo = stringResource(R.string.repeticion_recorte_inicio),
            metros = opciones.recorteInicioM,
            maximoM = maximoDelDeslizador(tope - opciones.recorteFinM.roundToInt()),
            onMetros = acciones.onRecorteInicio,
            etiqueta = ETIQUETA_REPETICION_RECORTE_INICIO,
        )
        DeslizadorRecorte(
            titulo = stringResource(R.string.repeticion_recorte_fin),
            metros = opciones.recorteFinM,
            maximoM = maximoDelDeslizador(tope - opciones.recorteInicioM.roundToInt()),
            onMetros = acciones.onRecorteFin,
            etiqueta = ETIQUETA_REPETICION_RECORTE_FIN,
        )
        if (limiteM != null && limiteM < RECORTE_MAX_M * 2) {
            Text(
                text = stringResource(R.string.repeticion_recorte_limite, limiteM.roundToInt()),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(ETIQUETA_REPETICION_RECORTE_LIMITE),
            )
        }
    }
}

/** Lo máximo que llega el deslizador con [libreM] metros por quitar: múltiplo de 50, entre 0 y 2 km. */
private fun maximoDelDeslizador(libreM: Int): Int = libreM.coerceIn(0, RECORTE_MAX_M) / PASO_RECORTE_M * PASO_RECORTE_M

@Composable
private fun DeslizadorRecorte(
    titulo: String,
    metros: Double,
    maximoM: Int,
    onMetros: (Double) -> Unit,
    etiqueta: String,
) {
    val entero = metros.roundToInt().coerceAtMost(maximoM)
    val valor =
        if (entero == 0) {
            stringResource(R.string.repeticion_recorte_cero)
        } else {
            stringResource(R.string.repeticion_recorte_metros, entero)
        }
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(titulo, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = valor,
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("$etiqueta-valor"),
            )
        }
        Slider(
            value = entero.toFloat(),
            onValueChange = { onMetros((it / PASO_RECORTE_M).roundToInt() * PASO_RECORTE_M.toDouble()) },
            enabled = maximoM >= PASO_RECORTE_M,
            valueRange = 0f..maxOf(maximoM, PASO_RECORTE_M).toFloat(),
            steps = maxOf(maximoM, PASO_RECORTE_M) / PASO_RECORTE_M - 1,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = Medidas.zonaTactil)
                    .testTag(etiqueta)
                    .semantics {
                        contentDescription = titulo
                        stateDescription = valor
                    },
        )
    }
}

/** Qué cifras salen en el vídeo: velocidad y logo, con su interruptor. */
@Composable
internal fun OpcionesPantalla(
    opciones: OpcionesRepeticion,
    acciones: AccionesRepeticion,
) {
    GrupoOpciones(R.string.repeticion_grupo_pantalla, Iconos.Velocimetro) {
        FilaConmutador(
            titulo = stringResource(R.string.repeticion_velocidad),
            marcado = opciones.mostrarVelocidad,
            onCambio = acciones.onMostrarVelocidad,
            etiqueta = ETIQUETA_REPETICION_VELOCIDAD,
        )
        FilaConmutador(
            titulo = stringResource(R.string.repeticion_logo),
            marcado = opciones.logo,
            onCambio = acciones.onLogo,
            etiqueta = ETIQUETA_REPETICION_LOGO,
        )
    }
}

@Composable
private fun FilaConmutador(
    titulo: String,
    marcado: Boolean,
    onCambio: (Boolean) -> Unit,
    etiqueta: String,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Medidas.zonaTactil)
                .toggleable(value = marcado, role = Role.Switch, onValueChange = onCambio)
                .testTag(etiqueta),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        Text(titulo, style = Cuerpo, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Switch(checked = marcado, onCheckedChange = null)
    }
}

/** Exageración del relieve y cuánto se enseñan los destacados y las órbitas. */
@Composable
internal fun OpcionesAspecto(
    opciones: OpcionesRepeticion,
    acciones: AccionesRepeticion,
) {
    GrupoOpciones(R.string.repeticion_grupo_aspecto, Iconos.Relieve) {
        EtiquetaSelector(R.string.repeticion_relieve)
        SelectorOpcion(
            etiqueta = ETIQUETA_REPETICION_RELIEVE,
            opciones =
                listOf(
                    OpcionSegmento(RELIEVE_SUAVE, stringResource(R.string.repeticion_relieve_1)),
                    OpcionSegmento(RELIEVE_NORMAL, stringResource(R.string.repeticion_relieve_2)),
                    OpcionSegmento(RELIEVE_ALTO, stringResource(R.string.repeticion_relieve_3)),
                ),
            seleccionada = opciones.exageracionVertical,
            onSeleccion = acciones.onExageracion,
        )
        EtiquetaSelector(R.string.repeticion_destacados)
        SelectorOpcion(
            etiqueta = ETIQUETA_REPETICION_DESTACADOS,
            opciones = opcionesIntensidad(),
            seleccionada = opciones.intensidadDestacados,
            onSeleccion = acciones.onIntensidadDestacados,
        )
        EtiquetaSelector(R.string.repeticion_orbitas)
        SelectorOpcion(
            etiqueta = ETIQUETA_REPETICION_ORBITAS,
            opciones = opcionesIntensidad(),
            seleccionada = opciones.intensidadOrbitas,
            onSeleccion = acciones.onIntensidadOrbitas,
        )
    }
}

@Composable
private fun EtiquetaSelector(
    @StringRes texto: Int,
) {
    Text(stringResource(texto), style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun opcionesIntensidad() =
    listOf(
        OpcionSegmento(INTENSIDAD_NADA, stringResource(R.string.repeticion_intensidad_nada)),
        OpcionSegmento(INTENSIDAD_NORMAL, stringResource(R.string.repeticion_intensidad_normal)),
        OpcionSegmento(INTENSIDAD_MUCHO, stringResource(R.string.repeticion_intensidad_mucho)),
    )

@StringRes
internal fun PistaMusica.titulo(): Int =
    when (this) {
        PistaMusica.EXHILARATE -> R.string.repeticion_pista_exhilarate
        PistaMusica.READY_AIM_FIRE -> R.string.repeticion_pista_ready_aim_fire
        PistaMusica.BLOWN_AWAY -> R.string.repeticion_pista_blown_away
        PistaMusica.EIGHTIES_ACTION -> R.string.repeticion_pista_eighties_action
        PistaMusica.NEOLITH -> R.string.repeticion_pista_neolith
        PistaMusica.ARPANAUTS -> R.string.repeticion_pista_arpanauts
    }

@StringRes
private fun PistaMusica.estilo(): Int =
    when (this) {
        PistaMusica.EXHILARATE -> R.string.repeticion_pista_exhilarate_estilo
        PistaMusica.READY_AIM_FIRE -> R.string.repeticion_pista_ready_aim_fire_estilo
        PistaMusica.BLOWN_AWAY -> R.string.repeticion_pista_blown_away_estilo
        PistaMusica.EIGHTIES_ACTION -> R.string.repeticion_pista_eighties_action_estilo
        PistaMusica.NEOLITH -> R.string.repeticion_pista_neolith_estilo
        PistaMusica.ARPANAUTS -> R.string.repeticion_pista_arpanauts_estilo
    }

/**
 * Las seis pistas y «Sin música», como opciones de radio de al menos 48 dp. Cada pista lleva su ▶/■ para
 * escuchar un fragmento ([pistaSonando] es la que suena ahora).
 */
@Composable
internal fun OpcionesMusica(
    opciones: OpcionesRepeticion,
    acciones: AccionesRepeticion,
    pistaSonando: String? = null,
) {
    GrupoOpciones(R.string.repeticion_grupo_musica, Iconos.Musica) {
        Column(Modifier.selectableGroup()) {
            FilaMusica(
                titulo = stringResource(R.string.repeticion_musica_ninguna),
                estilo = null,
                seleccionada = opciones.musicaId == null,
                onClick = { acciones.onMusica(null) },
                etiqueta = ETIQUETA_REPETICION_MUSICA_PREFIJO + "ninguna",
            )
            PistaMusica.entries.forEach { pista ->
                FilaMusica(
                    titulo = stringResource(pista.titulo()),
                    estilo = stringResource(pista.estilo()),
                    seleccionada = opciones.musicaId == pista.id,
                    onClick = { acciones.onMusica(pista.id) },
                    etiqueta = ETIQUETA_REPETICION_MUSICA_PREFIJO + pista.id,
                    previa = PrevisualizacionPista(pista.id, stringResource(pista.titulo()), pistaSonando == pista.id),
                    onPrevia = { acciones.onPrevia(pista.id) },
                )
            }
        }
        FilaConmutador(
            titulo = stringResource(R.string.repeticion_voz_copiloto),
            marcado = opciones.vozCopiloto,
            onCambio = acciones.onVozCopiloto,
            etiqueta = ETIQUETA_REPETICION_VOZ_COPILOTO,
        )
    }
}

/** Datos del botón ▶/■ de una pista: su [id] (para la etiqueta de pruebas), su [titulo] y si [sonando]. */
private class PrevisualizacionPista(
    val id: String,
    val titulo: String,
    val sonando: Boolean,
)

@Suppress("LongParameterList")
@Composable
private fun FilaMusica(
    titulo: String,
    estilo: String?,
    seleccionada: Boolean,
    onClick: () -> Unit,
    etiqueta: String,
    previa: PrevisualizacionPista? = null,
    onPrevia: () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Medidas.zonaTactil),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        // La selección y el ▶/■ son dos objetivos separados: pulsar el botón escucha, no elige.
        Row(
            modifier =
                Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = Medidas.zonaTactil)
                    .selectable(selected = seleccionada, role = Role.RadioButton, onClick = onClick)
                    .testTag(etiqueta),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        ) {
            RadioButton(selected = seleccionada, onClick = null)
            Text(titulo, style = Cuerpo, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            if (estilo != null) {
                Text(estilo, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (previa != null) {
            val descripcion =
                stringResource(
                    if (previa.sonando) R.string.repeticion_previa_parar else R.string.repeticion_previa_escuchar,
                    previa.titulo,
                )
            BotonIcono(
                descripcion = descripcion,
                onClick = onPrevia,
                modifier = Modifier.testTag(ETIQUETA_REPETICION_PREVIA_PREFIJO + previa.id),
                estado = EstadoBotonIcono(seleccionado = previa.sonando),
            ) {
                Icon(if (previa.sonando) Iconos.Parar else Iconos.Empezar, contentDescription = null)
            }
        }
    }
}

/**
 * Zonas privadas de este vídeo: cada zona guardada es un chip (marcado = oculta en el vídeo; todas marcadas por
 * defecto) y un enlace para editarlas en Ajustes.
 */
@Composable
internal fun OpcionesPrivacidad(
    zonas: List<ZonaPrivadaGuardada>,
    excluidas: Set<String>,
    acciones: AccionesRepeticion,
) {
    GrupoOpciones(R.string.repeticion_grupo_privacidad, Iconos.Candado) {
        if (zonas.isEmpty()) {
            Text(
                text = stringResource(R.string.repeticion_zonas_ninguna),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
                zonas.forEach { zona ->
                    ChipZona(zona, activa = zona.id !in excluidas, onCambio = { acciones.onZonaActiva(zona.id, it) })
                }
            }
        }
        ChipIconoWrc(
            icono = Iconos.Editar,
            texto = stringResource(R.string.repeticion_zonas_editar),
            onClick = acciones.onEditarZonas,
            modifier = Modifier.testTag(ETIQUETA_REPETICION_EDITAR_ZONAS),
        )
    }
}

@Composable
private fun ChipZona(
    zona: ZonaPrivadaGuardada,
    activa: Boolean,
    onCambio: (Boolean) -> Unit,
) {
    val estado =
        stringResource(if (activa) R.string.repeticion_zona_estado_on else R.string.repeticion_zona_estado_off)
    Box(
        Modifier
            .testTag(ETIQUETA_REPETICION_ZONA_PREFIJO + zona.id)
            .semantics(mergeDescendants = true) { stateDescription = estado },
    ) {
        ChipIconoWrc(
            icono = Iconos.Candado,
            texto = zona.nombre,
            seleccionado = activa,
            onClick = { onCambio(!activa) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
