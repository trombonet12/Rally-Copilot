package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.EstadoSincroWifi
import app.trombito.rallycopilot.ui.comun.BotonIcono
import app.trombito.rallycopilot.ui.comun.EstadoBotonIcono
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.theme.AmbarSobreCarbon
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Titulo

const val ETIQUETA_GRUPO_BLOQUEAR_PREFIJO = "comunidad-grupo-bloquear-"
const val ETIQUETA_GRUPO_REGENERAR = "comunidad-grupo-regenerar"
const val ETIQUETA_GRUPO_MIEMBROS = "comunidad-grupo-miembros"

private val LADO_INSIGNIA = 44.dp
private val LADO_FLECHA_INSIGNIA = 28.dp
private val ICONO_ACCION = 24.dp
private val ICONO_BOTON = 20.dp
private const val OPACIDAD_BLOQUEADO = 0.55f
private const val OPACIDAD_FONDO_INSIGNIA = 0.2f

/** Lo que hacen los botones de la pestaña «Miembros»; el diálogo de bloqueo lo abre quien la usa. */
@Suppress("LongParameterList") // un callback por botón de la pestaña
internal class AccionesMiembros(
    val onPedirBloqueo: (autor: String) -> Unit,
    val onDesbloquear: (autor: String) -> Unit,
    val onEnviar: () -> Unit,
    val onRecibir: () -> Unit,
    val onWifi: () -> Unit,
    val onRegenerar: () -> Unit,
    val onSalir: () -> Unit,
)

/**
 * Pestaña «Miembros»: una tarjeta por piloto con su color, cuántos récords tiene y en cuántos tramos lidera, y el botón
 * de bloquearlo en este móvil (los bloqueados quedan al final, apagados, con el botón de desbloquear). Al final, la
 * gestión del grupo: enviar y recibir el archivo, Wi-Fi local, regenerar la invitación y salir.
 */
@Composable
internal fun PestanaMiembros(
    estadisticas: List<EstadisticaMiembro>,
    estado: GrupoUiState,
    acciones: AccionesMiembros,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth().testTag(ETIQUETA_GRUPO_MIEMBROS),
        contentPadding = PaddingValues(vertical = Espacio.s),
        verticalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        items(estadisticas.size, key = { estadisticas[it].miembro.autor }) { i ->
            val e = estadisticas[i]
            TarjetaMiembro(e, esYo = e.miembro.autor == estado.yoAutor, acciones)
        }
        item(key = "gestion-titulo") {
            Text(
                text = stringResource(R.string.comunidad_gestion_titulo),
                style = Titulo,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = Espacio.m).semantics { heading() },
            )
        }
        item(key = "gestion") { TarjetaGestion(estado, acciones) }
    }
}

@Composable
private fun TarjetaMiembro(
    e: EstadisticaMiembro,
    esYo: Boolean,
    acciones: AccionesMiembros,
) {
    val m = e.miembro
    val nombre = if (esYo) stringResource(R.string.comunidad_miembro_yo, m.seudonimo) else m.seudonimo
    val records =
        if (e.records == 0) {
            stringResource(R.string.comunidad_miembro_sin_tiempos)
        } else {
            pluralStringResource(R.plurals.comunidad_miembro_records, e.records, e.records)
        }
    val lidera = pluralStringResource(R.plurals.comunidad_miembro_lidera, e.lidera, e.lidera)
    val detalle =
        when {
            e.bloqueado -> stringResource(R.string.comunidad_miembro_bloqueado)
            e.lidera > 0 -> "$records · $lidera"
            else -> records
        }
    val descripcion = "$nombre. $detalle"
    TarjetaWrc(Modifier.fillMaxWidth(), relleno = Espacio.m) {
        Row(
            modifier = Modifier.alpha(if (e.bloqueado) OPACIDAD_BLOQUEADO else 1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        ) {
            InsigniaMiembro(m.color)
            Row(
                modifier =
                    Modifier
                        .weight(1f)
                        .testTag(ETIQUETA_MIEMBRO_PREFIJO + m.seudonimo)
                        .semantics(mergeDescendants = true) { contentDescription = descripcion },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Espacio.s),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = nombre,
                        style = Cuerpo.copy(fontWeight = if (esYo) FontWeight.Bold else FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(text = detalle, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (e.lidera > 0 && !e.bloqueado) InsigniaLidera(e.lidera)
            }
        }
        if (!esYo) BotonBloqueo(e, acciones, Modifier.align(Alignment.End))
    }
}

/** La estrella y cuántos tramos lidera; TalkBack ya lo lee en la descripción de la tarjeta. */
@Composable
private fun InsigniaLidera(lidera: Int) {
    Icon(
        imageVector = Iconos.Estrella,
        contentDescription = null,
        tint = AmbarSobreCarbon,
        modifier = Modifier.size(ICONO_BOTON).clearAndSetSemantics {},
    )
    Text(
        text = lidera.toString(),
        style = Cuerpo.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.clearAndSetSemantics {},
    )
}

/** Bloquear (abre su diálogo) o, si ya está bloqueado, desbloquear al momento. */
@Composable
private fun BotonBloqueo(
    e: EstadisticaMiembro,
    acciones: AccionesMiembros,
    modifier: Modifier,
) {
    val nombre = e.miembro.seudonimo
    val descripcion =
        stringResource(
            if (e.bloqueado) R.string.comunidad_desbloquear_descripcion else R.string.comunidad_bloquear_descripcion,
            nombre,
        )
    OutlinedButton(
        onClick = {
            if (e.bloqueado) acciones.onDesbloquear(e.miembro.autor) else acciones.onPedirBloqueo(e.miembro.autor)
        },
        modifier =
            modifier
                .heightIn(min = Medidas.zonaTactil)
                .testTag(ETIQUETA_GRUPO_BLOQUEAR_PREFIJO + e.miembro.autor)
                .semantics { contentDescription = descripcion },
    ) {
        Icon(IconosComunidad.Bloquear, contentDescription = null, modifier = Modifier.size(ICONO_BOTON))
        Text(
            text =
                stringResource(
                    if (e.bloqueado) R.string.comunidad_desbloquear else R.string.comunidad_bloquear,
                ),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = Espacio.s),
        )
    }
}

/** La flecha del coche del miembro, en su color, sobre un disco del mismo color apagado. */
@Composable
private fun InsigniaMiembro(color: Int) {
    Box(
        modifier =
            Modifier
                .size(LADO_INSIGNIA)
                .background(Color(color).copy(alpha = OPACIDAD_FONDO_INSIGNIA), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Iconos.Rumbo,
            contentDescription = null,
            tint = Color(color),
            modifier = Modifier.size(LADO_FLECHA_INSIGNIA).clearAndSetSemantics {},
        )
    }
}

@Composable
private fun TarjetaGestion(
    estado: GrupoUiState,
    acciones: AccionesMiembros,
) {
    TarjetaWrc(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            AccionIcono(
                IconosComunidad.Compartir,
                R.string.comunidad_sincronizar_enviar,
                R.string.comunidad_corto_enviar,
                ETIQUETA_GRUPO_ENVIAR,
                habilitada = !estado.ocupado,
                onClick = acciones.onEnviar,
            )
            AccionIcono(
                Iconos.Importar,
                R.string.comunidad_sincronizar_recibir,
                R.string.comunidad_corto_recibir,
                ETIQUETA_GRUPO_RECIBIR,
                habilitada = !estado.ocupado,
                onClick = acciones.onRecibir,
            )
            AccionIcono(
                IconosComunidad.Wifi,
                R.string.comunidad_wifi_descripcion,
                R.string.comunidad_corto_wifi,
                ETIQUETA_GRUPO_WIFI,
                habilitada = true,
                seleccionada = estado.wifiActivo,
                onClick = acciones.onWifi,
            )
        }
        if (estado.wifiActivo) EstadoWifi(estado.wifi)
        BotonGestion(
            icono = Iconos.Repetir,
            texto = R.string.comunidad_regenerar,
            etiqueta = ETIQUETA_GRUPO_REGENERAR,
            habilitado = !estado.ocupado,
            onClick = acciones.onRegenerar,
        )
        BotonGestion(
            icono = IconosComunidad.Salir,
            texto = R.string.comunidad_salir_grupo,
            etiqueta = ETIQUETA_GRUPO_SALIR,
            habilitado = !estado.ocupado,
            onClick = acciones.onSalir,
        )
    }
}

@Composable
private fun BotonGestion(
    icono: ImageVector,
    texto: Int,
    etiqueta: String,
    habilitado: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = habilitado,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = Espacio.s)
                .heightIn(min = Medidas.zonaTactil)
                .testTag(etiqueta),
    ) {
        Icon(icono, contentDescription = null, modifier = Modifier.size(ICONO_BOTON))
        Text(
            text = stringResource(texto),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = Espacio.s),
        )
    }
}

/** Un botón de icono de 48 dp con una palabra debajo; TalkBack lee la descripción larga. */
@Composable
@Suppress("LongParameterList") // icono, dos textos, etiqueta, estado y acción: son los datos de cada botón
internal fun AccionIcono(
    icono: ImageVector,
    descripcion: Int,
    corto: Int,
    etiqueta: String,
    habilitada: Boolean,
    onClick: () -> Unit,
    seleccionada: Boolean = false,
    estadoHablado: Int = R.string.comunidad_wifi_activado,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Espacio.xs),
    ) {
        BotonIcono(
            descripcion = stringResource(descripcion),
            onClick = onClick,
            modifier = Modifier.testTag(etiqueta),
            estado =
                EstadoBotonIcono(
                    seleccionado = seleccionada,
                    habilitado = habilitada,
                    descripcionEstado = if (seleccionada) stringResource(estadoHablado) else null,
                ),
        ) {
            Icon(icono, contentDescription = null, modifier = Modifier.size(ICONO_ACCION))
        }
        Text(
            text = stringResource(corto),
            style = EtiquetaIcono,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/** Una línea discreta con lo que hace la sincronización por Wi-Fi: buscando, sincronizado con N o el error. */
@Composable
private fun EstadoWifi(wifi: EstadoSincroWifi) {
    val texto =
        when (wifi) {
            EstadoSincroWifi.Inactivo, EstadoSincroWifi.Buscando -> {
                stringResource(R.string.comunidad_wifi_buscando)
            }

            is EstadoSincroWifi.Sincronizado -> {
                pluralStringResource(R.plurals.comunidad_wifi_sincronizado, wifi.pares, wifi.pares)
            }

            is EstadoSincroWifi.Error -> {
                wifi.mensaje
            }
        }
    val error = wifi is EstadoSincroWifi.Error
    Text(
        text = texto,
        style = Ayuda,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = Espacio.s)
                .testTag(ETIQUETA_GRUPO_WIFI_ESTADO)
                .semantics { liveRegion = LiveRegionMode.Polite },
    )
}
