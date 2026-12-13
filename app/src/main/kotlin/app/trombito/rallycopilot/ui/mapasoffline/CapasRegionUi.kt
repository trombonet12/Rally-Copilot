package app.trombito.rallycopilot.ui.mapasoffline

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.region.EstadoRegion
import app.trombito.rallycopilot.motor.region.CapaRegion
import app.trombito.rallycopilot.motor.region.NivelSatelite
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.OpcionSegmento
import app.trombito.rallycopilot.ui.comun.SelectorSegmentadoWrc
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas

const val ETIQUETA_CAPA_RELIEVE = "mapas-capa-relieve"
const val ETIQUETA_CAPA_RELIEVE_QUITAR = "mapas-capa-relieve-quitar"
const val ETIQUETA_CAPA_SATELITE = "mapas-capa-satelite"
const val ETIQUETA_CAPA_SATELITE_QUITAR = "mapas-capa-satelite-quitar"
const val ETIQUETA_CAPA_SATELITE_NO_CABE = "mapas-capa-satelite-no-cabe"
const val ETIQUETA_CAPA_QUITAR_CONFIRMAR = "mapas-capa-quitar-confirmar"
const val ETIQUETA_CAPA_PROGRESO_PREFIJO = "mapas-capa-progreso-"
const val ETIQUETA_REGION_TOTAL = "mapas-region-total"
const val ETIQUETA_REGION_CANCELAR = "mapas-region-cancelar"
const val ETIQUETA_REGION_CONFIRMAR_DESCARGA = "mapas-region-confirmar-descarga"
const val ETIQUETA_REGION_CONFIRMAR_CANCELAR = "mapas-region-confirmar-cancelar"

private val ICONO_BOTON = 20.dp

/**
 * Las capas de una comunidad en su hoja (descarga por capas): mapas y vías (siempre), relieve (sí o no) y satélite
 * (sin satélite, general o detallado), cada una con su tamaño a la vista. Debajo, el total, «Descargar» (o
 * «Actualizar») y «Borrar». Lo instalado se puede quitar capa a capa; lo que falta se puede añadir cuando se quiera.
 * Las capas extra grandes piden confirmar (con WiFi mejor); el satélite que no cabe en el límite de espacio avisa y no
 * se puede pedir.
 */
@Composable
internal fun SeleccionDeCapas(
    region: EstadoRegion,
    espacioSatelite: Long,
    acciones: AccionesMapasOffline,
    onBorrar: () -> Unit,
) {
    var relieve by rememberSaveable(region.id) { mutableStateOf(false) }
    var satelite by rememberSaveable(region.id) { mutableStateOf(NivelSatelite.NINGUNO.name) }
    var confirmando by rememberSaveable(region.id) { mutableStateOf(false) }
    var quitando by rememberSaveable(region.id) { mutableStateOf<String?>(null) }
    val nivelElegido = NivelSatelite.entries.firstOrNull { it.name == satelite } ?: NivelSatelite.NINGUNO
    // Un nivel que ya no mejora lo instalado (acaba de terminar la descarga) no cuenta como elegido.
    val nivel = nivelElegido.takeIf { it in region.nivelesOfrecidos() } ?: NivelSatelite.NINGUNO
    val seleccion = SeleccionCapas(relieve, nivel)
    val pedir = { acciones.pedirCapas(region.id, seleccion) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
        Text(
            text = stringResource(R.string.regiones_hoja_capas_titulo),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        FilaTamano(R.string.regiones_hoja_datos, region.bytes, R.string.regiones_capa_datos_ayuda)
        if (region.bytesRelieve > 0 || region.relieveInstalado) {
            FilaRelieve(
                region = region,
                marcado = relieve,
                onMarcar = { relieve = it },
                onQuitar = { quitando = CapaRegion.RELIEVE.name },
            )
        }
        if (region.bytesSatelite.isNotEmpty() || region.sateliteInstalado != NivelSatelite.NINGUNO) {
            FilaSatelite(
                region = region,
                seleccion = seleccion,
                espacioSatelite = espacioSatelite,
                onNivel = { satelite = it.name },
                onQuitar = { quitando = CapaRegion.SATELITE.name },
            )
        }
        BotonesDeDescarga(
            region = region,
            seleccion = seleccion,
            cabe = region.cabeSatelite(seleccion, espacioSatelite),
            onDescargar = { if (region.pideConfirmar(seleccion)) confirmando = true else pedir() },
            onBorrar = onBorrar,
        )
    }
    DialogosDeCapas(
        confirmando = confirmando,
        bytesExtra = region.bytesExtra(seleccion),
        capaAQuitar = CapaRegion.entries.firstOrNull { it.name == quitando },
        onConfirmar = {
            confirmando = false
            pedir()
        },
        onNoConfirmar = { confirmando = false },
        onQuitar = { capa ->
            quitando = null
            acciones.onQuitarCapa(region.id, capa)
        },
        onNoQuitar = { quitando = null },
    )
}

/** Una fila «nombre · tamaño» con una línea de ayuda opcional. */
@Composable
private fun FilaTamano(
    texto: Int,
    bytes: Long,
    ayuda: Int? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = Medidas.zonaTactil / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(texto), style = Cuerpo, color = MaterialTheme.colorScheme.onSurface)
            if (ayuda != null) {
                Text(stringResource(ayuda), style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            FormatoEs.tamano(bytes),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** Relieve: interruptor con su tamaño; si ya está instalado, «Instalado» y quitarlo. */
@Composable
private fun FilaRelieve(
    region: EstadoRegion,
    marcado: Boolean,
    onMarcar: (Boolean) -> Unit,
    onQuitar: () -> Unit,
) {
    if (region.relieveInstalado) {
        FilaInstalada(
            titulo = R.string.regiones_hoja_relieve,
            estado = stringResource(R.string.regiones_capa_instalada, FormatoEs.tamano(region.bytesRelieve)),
            descripcionQuitar = stringResource(R.string.regiones_capa_quitar_relieve_descripcion, region.nombre),
            etiquetaQuitar = ETIQUETA_CAPA_RELIEVE_QUITAR,
            onQuitar = onQuitar,
            modifier = Modifier.testTag(ETIQUETA_CAPA_RELIEVE),
        )
        return
    }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Medidas.zonaTactil)
                .testTag(ETIQUETA_CAPA_RELIEVE)
                .toggleable(value = marcado, role = Role.Switch, onValueChange = onMarcar),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.regiones_hoja_relieve), style = Cuerpo, fontWeight = FontWeight.SemiBold)
            Text(
                text = stringResource(R.string.regiones_capa_relieve_ayuda),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            FormatoEs.tamano(region.bytesRelieve),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Switch(checked = marcado, onCheckedChange = null)
    }
}

/** Una capa ya instalada: su nombre, «Instalado · tamaño» y el botón para quitarla. */
@Composable
@Suppress("LongParameterList") // título, estado, el botón de quitar (nombre, etiqueta y acción) y el modificador
private fun FilaInstalada(
    titulo: Int,
    estado: String,
    descripcionQuitar: String,
    etiquetaQuitar: String,
    onQuitar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = Medidas.zonaTactil),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(titulo), style = Cuerpo, fontWeight = FontWeight.SemiBold)
            Text(estado, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(
            onClick = onQuitar,
            modifier =
                Modifier
                    .heightIn(min = Medidas.zonaTactil)
                    .testTag(etiquetaQuitar)
                    .semantics { contentDescription = descripcionQuitar },
        ) { Text(stringResource(R.string.regiones_capa_quitar), color = MaterialTheme.colorScheme.error) }
    }
}

/**
 * Satélite: lo instalado (con «Quitar») y, si se puede mejorar, el selector Sin satélite / General / Detallado con el
 * tamaño estimado de cada nivel; avisa si el nivel elegido no cabe en el límite de espacio.
 */
@Composable
private fun FilaSatelite(
    region: EstadoRegion,
    seleccion: SeleccionCapas,
    espacioSatelite: Long,
    onNivel: (NivelSatelite) -> Unit,
    onQuitar: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().testTag(ETIQUETA_CAPA_SATELITE),
        verticalArrangement = Arrangement.spacedBy(Espacio.xs),
    ) {
        if (region.sateliteInstalado != NivelSatelite.NINGUNO) {
            val detallado = region.sateliteInstalado == NivelSatelite.DETALLADO
            val textoEstado =
                if (detallado) {
                    R.string.regiones_satelite_instalado_detallado
                } else {
                    R.string.regiones_satelite_instalado_general
                }
            FilaInstalada(
                titulo = R.string.regiones_capa_satelite,
                estado = stringResource(textoEstado, FormatoEs.tamano(region.bytesSateliteInstalado)),
                descripcionQuitar = stringResource(R.string.regiones_capa_quitar_satelite_descripcion, region.nombre),
                etiquetaQuitar = ETIQUETA_CAPA_SATELITE_QUITAR,
                onQuitar = onQuitar,
            )
        } else {
            Text(stringResource(R.string.regiones_capa_satelite), style = Cuerpo, fontWeight = FontWeight.SemiBold)
            Text(
                text = stringResource(R.string.regiones_capa_satelite_ayuda),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val niveles = region.nivelesOfrecidos()
        if (niveles.size > 1) {
            SelectorNivel(region, niveles, seleccion.satelite, onNivel)
            AyudaDeNiveles(region, niveles)
            if (!region.cabeSatelite(seleccion, espacioSatelite)) {
                Text(
                    text = stringResource(R.string.regiones_satelite_no_cabe, FormatoEs.tamano(espacioSatelite)),
                    style = Ayuda,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag(ETIQUETA_CAPA_SATELITE_NO_CABE),
                )
            }
        }
    }
}

@Composable
private fun SelectorNivel(
    region: EstadoRegion,
    niveles: List<NivelSatelite>,
    elegido: NivelSatelite,
    onNivel: (NivelSatelite) -> Unit,
) {
    val sinCambios = region.sateliteInstalado != NivelSatelite.NINGUNO
    val opciones =
        niveles.map { nivel ->
            val texto =
                when (nivel) {
                    NivelSatelite.NINGUNO -> {
                        val ninguno =
                            if (sinCambios) {
                                R.string.regiones_satelite_sin_cambios
                            } else {
                                R.string.regiones_satelite_ninguno
                            }
                        stringResource(ninguno)
                    }

                    NivelSatelite.GENERAL -> {
                        stringResource(R.string.regiones_satelite_general)
                    }

                    NivelSatelite.DETALLADO -> {
                        stringResource(R.string.regiones_satelite_detallado)
                    }
                }
            OpcionSegmento(nivel, texto)
        }
    SelectorSegmentadoWrc(opciones = opciones, seleccionada = elegido, onSeleccion = onNivel)
}

/** Una línea por nivel que se puede elegir, con lo que costaría bajarlo, y la nota de que es una estimación. */
@Composable
private fun AyudaDeNiveles(
    region: EstadoRegion,
    niveles: List<NivelSatelite>,
) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    if (NivelSatelite.GENERAL in niveles) {
        val tamano = FormatoEs.tamano(region.bytesParaSatelite(NivelSatelite.GENERAL))
        Text(stringResource(R.string.regiones_satelite_general_tamano, tamano), style = Ayuda, color = color)
    }
    if (NivelSatelite.DETALLADO in niveles) {
        val tamano = FormatoEs.tamano(region.bytesParaSatelite(NivelSatelite.DETALLADO))
        Text(stringResource(R.string.regiones_satelite_detallado_tamano, tamano), style = Ayuda, color = color)
    }
    Text(stringResource(R.string.regiones_satelite_estimado), style = Ayuda, color = color)
}

/** El total a bajar, el botón principal (Descargar, Descargar capas o Actualizar) y Borrar. */
@Composable
private fun BotonesDeDescarga(
    region: EstadoRegion,
    seleccion: SeleccionCapas,
    cabe: Boolean,
    onDescargar: () -> Unit,
    onBorrar: () -> Unit,
) {
    val hayQueBajar = region.hayQueDescargar(seleccion)
    val total = region.bytesADescargar(seleccion)
    if (hayQueBajar && total > 0 && !seleccion.vacia) {
        Text(
            text = stringResource(R.string.regiones_total, FormatoEs.tamano(total)),
            style = Ayuda,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(ETIQUETA_REGION_TOTAL),
        )
    }
    val principal =
        when {
            !region.instalada -> ETIQUETA_REGION_DESCARGAR to R.string.regiones_descargar_con_tamano
            region.actualizable -> ETIQUETA_REGION_ACTUALIZAR to R.string.regiones_actualizar
            hayQueBajar -> ETIQUETA_REGION_DESCARGAR to R.string.regiones_descargar_capas_con_tamano
            else -> null
        }
    if (principal != null) {
        Button(
            onClick = onDescargar,
            enabled = cabe,
            modifier = Modifier.fillMaxWidth().heightIn(min = Medidas.zonaTactil).testTag(principal.first),
        ) {
            Icon(Iconos.Descarga, contentDescription = null, modifier = Modifier.size(ICONO_BOTON))
            val texto =
                if (principal.first == ETIQUETA_REGION_ACTUALIZAR) {
                    stringResource(principal.second)
                } else {
                    stringResource(principal.second, FormatoEs.tamano(total))
                }
            Text(texto, modifier = Modifier.padding(start = Espacio.s))
        }
    }
    if (region.instalada) BotonBorrar(R.string.regiones_borrar, ETIQUETA_REGION_BORRAR, onBorrar)
}
