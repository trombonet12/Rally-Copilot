package app.trombito.rallycopilot.ui.ajustes

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import app.trombito.rallycopilot.motor.voz.CanalVoz
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import app.trombito.rallycopilot.ui.comun.BotonIcono
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.copiloto.AccionesAvisos
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_VOZ_OPCION_PREFIJO
import app.trombito.rallycopilot.ui.copiloto.ETIQUETA_VOZ_PROBAR_PREFIJO
import app.trombito.rallycopilot.ui.copiloto.InterruptoresAvisos
import app.trombito.rallycopilot.ui.copiloto.SelectorVelocidadHabla
import app.trombito.rallycopilot.ui.copiloto.clave
import app.trombito.rallycopilot.ui.copiloto.detalle
import app.trombito.rallycopilot.ui.copiloto.icono
import app.trombito.rallycopilot.ui.copiloto.nombre
import app.trombito.rallycopilot.ui.copiloto.rememberSolicitudMicrofono
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Radios

const val ETIQUETA_AJUSTES_MODO_PREFIJO = "ajustes-modo-"
const val ETIQUETA_AJUSTES_VOZ_SIN_ELEGIR = "ajustes-voz-sin-elegir"
const val ETIQUETA_VOZ_DESCARGAR_PREFIJO = "ajustes-voz-descargar-"
const val ETIQUETA_VOZ_ESTADO_PREFIJO = "ajustes-voz-estado-"
const val ETIQUETA_VOZ_PROBAR_PRIMERO = "ajustes-voz-probar-primero"
const val ETIQUETA_AJUSTES_ACTIVAR_COPILOTO = "ajustes-activar-con-copiloto"
const val ETIQUETA_AJUSTES_AUDIO_CASCO = "ajustes-audio-casco"
const val ETIQUETA_AJUSTES_ESCUCHA_CASCO = "ajustes-escucha-casco"
const val ETIQUETA_AJUSTES_EFECTO_WALKIE = "ajustes-efecto-walkie"
const val ETIQUETA_AJUSTES_OBRAS_PROGRAMADAS = "ajustes-obras-programadas"

/**
 * Copiloto: un interruptor por canal (Alertas, Notas, Ruta) con su icono y lo que dice, y dos atajos: Completo los
 * activa todos y Silencio los apaga. La vista previa de arriba enseña lo que queda.
 */
@Composable
internal fun ControlesCopiloto(
    ajustes: AjustesConduccion,
    acciones: AccionesAjustes,
) {
    val modo = ajustes.modoCopiloto
    Opcion(R.string.copiloto_modo_titulo, R.string.ajustes_modo_detalle) {
        Column(verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
            CanalVoz.entries.forEach { canal ->
                FilaCanal(
                    canal = canal,
                    activo = modo.activo(canal),
                    onCambio = { acciones.onModoCopiloto(modo.con(canal, it)) },
                )
            }
            FilaAtajo(
                clave = ModoCopiloto.COMPLETO.clave(),
                icono = ModoCopiloto.COMPLETO.icono(),
                nombre = R.string.copiloto_modo_completo,
                detalle = R.string.copiloto_atajo_completo_detalle,
                seleccionado = modo.completo,
                onElegir = { acciones.onModoCopiloto(ModoCopiloto.COMPLETO) },
            )
            FilaAtajo(
                clave = ModoCopiloto.SILENCIO.clave(),
                icono = ModoCopiloto.SILENCIO.icono(),
                nombre = R.string.copiloto_modo_silencio,
                detalle = R.string.copiloto_atajo_silencio_detalle,
                seleccionado = modo.silencio,
                onElegir = { acciones.onModoCopiloto(ModoCopiloto.SILENCIO) },
            )
        }
    }
}

/**
 * Voz: las voces del catálogo con ▶ para oírlas y el volumen propio del copiloto. Sharvard no va en el APK: la fila
 * enseña su tamaño y «Descargar», el progreso o «lista»; hasta que se baja, el ▶ pide descargarla primero. Cierra con
 * el aviso diario de obras programadas.
 */
@Composable
internal fun ControlesVoz(
    ajustes: AjustesConduccion,
    acciones: AccionesAjustes,
    vozSharvard: EstadoVozDescarga = EstadoVozDescarga(),
    efectoWalkie: Boolean = true,
    obrasProgramadas: Boolean = true,
) {
    Opcion(R.string.copiloto_voz_titulo, R.string.ajustes_voz_detalle) {
        Column(verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
            if (ajustes.voz == null) {
                Text(
                    text = stringResource(R.string.copiloto_voz_sin_elegir),
                    style = Ayuda,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(ETIQUETA_AJUSTES_VOZ_SIN_ELEGIR),
                )
            }
            VozCopiloto.entries.forEach { voz ->
                FilaVoz(
                    voz = voz,
                    seleccionada = voz == ajustes.voz,
                    acciones = acciones,
                    descarga = vozSharvard.takeIf { voz == VozCopiloto.SHARVARD },
                )
            }
        }
    }
    Opcion(R.string.ajustes_volumen_titulo, R.string.ajustes_volumen_aviso) {
        ControlVolumen(ajustes.volumenVoz, acciones.onVolumenVoz)
    }
    ControlIntercom()
    ControlesCasco(ajustes, acciones)
    FilaInterruptor(
        titulo = stringResource(R.string.ajustes_efecto_walkie_titulo),
        marcado = efectoWalkie,
        onCambio = acciones.onEfectoWalkie,
        etiqueta = ETIQUETA_AJUSTES_EFECTO_WALKIE,
        detalle = stringResource(R.string.ajustes_efecto_walkie_corto),
        info = stringResource(R.string.ajustes_efecto_walkie_info),
        icono = Iconos.Radio,
    )
    Opcion(R.string.habla_titulo, R.string.habla_detalle) {
        SelectorVelocidadHabla(ajustes.velocidadHabla, acciones.onVelocidadHabla)
    }
    Opcion(R.string.avisos_titulo, R.string.avisos_detalle) {
        val avisos = AccionesAvisos(acciones.onAvisarRadares, acciones.onAvisarIncidencias, acciones.onAvisarVelocidad)
        InterruptoresAvisos(ajustes.avisarRadares, ajustes.avisarIncidencias, ajustes.avisarVelocidad, avisos)
    }
    FilaObrasProgramadas(obrasProgramadas, acciones.onObrasProgramadas)
}

/** «Obras programadas por la mañana»: la notificación diaria de las obras en las carreteras habituales de Joan. */
@Composable
private fun FilaObrasProgramadas(
    marcado: Boolean,
    onCambio: (Boolean) -> Unit,
) {
    FilaInterruptor(
        titulo = stringResource(R.string.obras_ajuste_titulo),
        marcado = marcado,
        onCambio = onCambio,
        etiqueta = ETIQUETA_AJUSTES_OBRAS_PROGRAMADAS,
        detalle = stringResource(R.string.obras_ajuste_corto),
        info = stringResource(R.string.obras_ajuste_descripcion),
        icono = ImageVector.vectorResource(R.drawable.ic_alerta_obras),
    )
}

/** Escucha: activar la palabra «Copiloto» durante la conducción (pide el micrófono antes de activarla). */
@Composable
internal fun ControlesEscucha(
    ajustes: AjustesConduccion,
    acciones: AccionesAjustes,
) {
    val pedirMicrofono = rememberSolicitudMicrofono { acciones.onActivarConCopiloto(true) }
    FilaInterruptor(
        titulo = stringResource(R.string.ajustes_copiloto_palabra),
        marcado = ajustes.activarConCopiloto,
        onCambio = { activar -> if (activar) pedirMicrofono() else acciones.onActivarConCopiloto(false) },
        etiqueta = ETIQUETA_AJUSTES_ACTIVAR_COPILOTO,
        detalle = stringResource(R.string.ajustes_copiloto_palabra_corto),
        info = stringResource(R.string.ajustes_copiloto_palabra_detalle),
    )
}

/**
 * «Audio por el casco» (automático o apagado) y «Escucha con casco» (siempre o solo al pulsar). Valen con o sin el
 * permiso de Bluetooth y también antes de Android 12 (allí el intercom no lo necesita), así que no dependen de él.
 */
@Composable
internal fun ControlesCasco(
    ajustes: AjustesConduccion,
    acciones: AccionesAjustes,
) {
    FilaInterruptor(
        titulo = stringResource(R.string.ajustes_audio_casco_titulo),
        marcado = ajustes.audioCasco,
        onCambio = acciones.onAudioCasco,
        etiqueta = ETIQUETA_AJUSTES_AUDIO_CASCO,
        detalle =
            stringResource(
                if (ajustes.audioCasco) R.string.ajustes_audio_casco_auto else R.string.ajustes_audio_casco_apagado,
            ),
        info = stringResource(R.string.ajustes_audio_casco_info),
    )
    FilaInterruptor(
        titulo = stringResource(R.string.ajustes_escucha_casco_titulo),
        marcado = ajustes.escuchaCascoSiempre,
        onCambio = acciones.onEscuchaCascoSiempre,
        etiqueta = ETIQUETA_AJUSTES_ESCUCHA_CASCO,
        detalle =
            stringResource(
                if (ajustes.escuchaCascoSiempre) {
                    R.string.ajustes_escucha_casco_siempre
                } else {
                    R.string.ajustes_escucha_casco_pulsar
                },
            ),
        info = stringResource(R.string.ajustes_escucha_casco_info),
    )
}

/** Un canal de voz: icono, nombre, lo que dice y un interruptor; toda la fila conmuta. */
@Composable
private fun FilaCanal(
    canal: CanalVoz,
    activo: Boolean,
    onCambio: (Boolean) -> Unit,
) {
    val colores = MaterialTheme.colorScheme
    Surface(
        color = if (activo) colores.primaryContainer else colores.surfaceContainerHigh,
        shape = Radios.formaTarjeta,
        border = if (activo) BorderStroke(Medidas.bordeActivo, colores.primary) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag(ETIQUETA_AJUSTES_MODO_PREFIJO + canal.name.lowercase())
                    .toggleable(value = activo, role = Role.Switch, onValueChange = onCambio)
                    .heightIn(min = Medidas.accionPrincipal)
                    .padding(horizontal = Espacio.l, vertical = Espacio.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        ) {
            Icon(painterResource(canal.icono()), contentDescription = null, modifier = Modifier.size(ICONO_CANAL))
            Column(Modifier.weight(1f)) {
                Text(text = stringResource(canal.nombre()), style = Cuerpo, color = colores.onSurface)
                Text(
                    text = stringResource(canal.detalle()),
                    style = Ayuda,
                    color = colores.onSurfaceVariant,
                    maxLines = 3,
                )
            }
            Switch(checked = activo, onCheckedChange = null)
        }
    }
}

/** Un atajo (Completo o Silencio): se marca cuando el estado de los canales coincide con él. */
@Composable
@Suppress("LongParameterList") // clave de pruebas, icono, dos textos, estado y acción
private fun FilaAtajo(
    clave: String,
    @DrawableRes icono: Int,
    @StringRes nombre: Int,
    @StringRes detalle: Int,
    seleccionado: Boolean,
    onElegir: () -> Unit,
) {
    val colores = MaterialTheme.colorScheme
    Surface(
        color = if (seleccionado) colores.primaryContainer else colores.surfaceContainerHigh,
        shape = Radios.formaTarjeta,
        border = if (seleccionado) BorderStroke(Medidas.bordeActivo, colores.primary) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag(ETIQUETA_AJUSTES_MODO_PREFIJO + clave)
                    .selectable(selected = seleccionado, role = Role.RadioButton, onClick = onElegir)
                    .heightIn(min = Medidas.accionPrincipal)
                    .padding(horizontal = Espacio.l, vertical = Espacio.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espacio.m),
        ) {
            Icon(painterResource(icono), contentDescription = null, modifier = Modifier.size(ICONO_CANAL))
            Column(Modifier.weight(1f)) {
                Text(text = stringResource(nombre), style = Cuerpo, color = colores.onSurface)
                Text(
                    text = stringResource(detalle),
                    style = Ayuda,
                    color = colores.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            RadioButton(selected = seleccionado, onClick = null)
        }
    }
}

/**
 * Una voz con su nombre del catálogo («Dave», «Sharvard»), radio para elegirla y ▶ aparte para oírla. Si es
 * una voz que se descarga ([descarga] no es null) y aún no está, debajo va su tamaño con «Descargar» y el ▶ pide
 * descargarla primero en vez de sonar.
 */
@Composable
private fun FilaVoz(
    voz: VozCopiloto,
    seleccionada: Boolean,
    acciones: AccionesAjustes,
    descarga: EstadoVozDescarga? = null,
) {
    val colores = MaterialTheme.colorScheme
    val nombre = stringResource(voz.nombreCatalogo())
    val clave = voz.name.lowercase()
    val sinInstalar = descarga != null && !descarga.instalada
    var probarSinVoz by remember { mutableStateOf(false) }
    Surface(
        color = if (seleccionada) colores.primaryContainer else colores.surfaceContainerHigh,
        shape = Radios.formaTarjeta,
        border = if (seleccionada) BorderStroke(Medidas.bordeActivo, colores.primary) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(Modifier.padding(start = Espacio.l, end = Espacio.s), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier =
                        Modifier
                            .weight(1f)
                            .testTag(ETIQUETA_VOZ_OPCION_PREFIJO + clave)
                            .selectable(
                                selected = seleccionada,
                                role = Role.RadioButton,
                                onClick = { acciones.onVozCopiloto(voz) },
                            ).heightIn(min = Medidas.accionPrincipal),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Espacio.m),
                ) {
                    RadioButton(selected = seleccionada, onClick = null)
                    Text(text = nombre, style = Cuerpo, color = colores.onSurface)
                }
                BotonIcono(
                    descripcion = stringResource(R.string.copiloto_voz_probar, nombre),
                    onClick = { if (sinInstalar) probarSinVoz = true else acciones.onProbarVoz(voz) },
                    modifier = Modifier.testTag(ETIQUETA_VOZ_PROBAR_PREFIJO + clave),
                ) { Icon(Iconos.Empezar, contentDescription = null) }
            }
            if (descarga != null) {
                EstadoDescargaVoz(descarga, clave, avisarDeProbar = probarSinVoz && sinInstalar) {
                    acciones.onDescargarVoz(voz)
                }
            }
        }
    }
}

/** Debajo de una voz que se descarga: lista, descargando con barra, esperando red, o su tamaño con «Descargar». */
@Composable
internal fun EstadoDescargaVoz(
    descarga: EstadoVozDescarga,
    clave: String,
    avisarDeProbar: Boolean,
    onDescargar: () -> Unit,
) {
    val colores = MaterialTheme.colorScheme
    val tamano = FormatoEs.tamano(descarga.bytes)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = Espacio.l, end = Espacio.l, bottom = Espacio.s)
                .testTag(ETIQUETA_VOZ_ESTADO_PREFIJO + clave),
        verticalArrangement = Arrangement.spacedBy(Espacio.xs),
    ) {
        when {
            descarga.instalada -> {
                Text(stringResource(R.string.voz_lista), style = Ayuda, color = colores.onSurfaceVariant)
            }

            descarga.descargando -> {
                val porcentaje = descarga.porcentaje
                Text(
                    text =
                        if (porcentaje != null) {
                            stringResource(R.string.voz_descargando, porcentaje)
                        } else {
                            stringResource(R.string.voz_esperando_red)
                        },
                    style = Ayuda,
                    color = colores.onSurfaceVariant,
                )
                LinearProgressIndicator(
                    progress = { (porcentaje ?: 0) / PORCIENTO },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            else -> {
                OfertaDescargaVoz(descarga, avisarDeProbar, tamano, clave, onDescargar)
            }
        }
    }
}

/** Sharvard sin descargar: el aviso del tamaño, el «descarga primero» del ▶, el error y el botón. */
@Composable
private fun OfertaDescargaVoz(
    descarga: EstadoVozDescarga,
    avisarDeProbar: Boolean,
    tamano: String,
    clave: String,
    onDescargar: () -> Unit,
) {
    val colores = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(Espacio.xs)) {
        Text(
            text = stringResource(R.string.voz_descarga_aviso, tamano),
            style = Ayuda,
            color = colores.onSurfaceVariant,
        )
        if (avisarDeProbar) {
            Text(
                text = stringResource(R.string.voz_probar_primero),
                style = Ayuda,
                color = colores.primary,
                modifier = Modifier.testTag(ETIQUETA_VOZ_PROBAR_PRIMERO),
            )
        }
        if (descarga.error) {
            Text(stringResource(R.string.voz_descarga_error), style = Ayuda, color = colores.error)
        }
        Button(
            onClick = onDescargar,
            modifier = Modifier.heightIn(min = Medidas.zonaTactil).testTag(ETIQUETA_VOZ_DESCARGAR_PREFIJO + clave),
        ) { Text(stringResource(R.string.voz_descargar, tamano)) }
    }
}

private const val PORCIENTO = 100f

private val ICONO_CANAL = 28.dp
