package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.data.comunidad.wifi.EstadoSincroWifi
import app.trombito.rallycopilot.domain.comunidad.ClasificacionCelda
import app.trombito.rallycopilot.domain.comunidad.ResumenGrupo
import app.trombito.rallycopilot.motor.comunidad.PasadaCompartida
import app.trombito.rallycopilot.ui.comun.BotonIcono
import app.trombito.rallycopilot.ui.comun.CargandoWrc
import app.trombito.rallycopilot.ui.comun.EstadoBotonIcono
import app.trombito.rallycopilot.ui.comun.EstadoVacioWrc
import app.trombito.rallycopilot.ui.comun.FormatoEs
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.PantallaWrc
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.VarianteVacio
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Cuerpo
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.EtiquetaIcono
import app.trombito.rallycopilot.ui.theme.Titulo

const val ETIQUETA_GRUPO_CARGANDO = "comunidad-grupo-cargando"
const val ETIQUETA_GRUPO_NO_EXISTE = "comunidad-grupo-no-existe"
const val ETIQUETA_GRUPO_ERROR = "comunidad-grupo-error"
const val ETIQUETA_GRUPO_LISTA = "comunidad-grupo-lista"
const val ETIQUETA_GRUPO_INVITAR = "comunidad-grupo-invitar"
const val ETIQUETA_GRUPO_ENVIAR = "comunidad-grupo-enviar"
const val ETIQUETA_GRUPO_RECIBIR = "comunidad-grupo-recibir"
const val ETIQUETA_GRUPO_WIFI = "comunidad-grupo-wifi"
const val ETIQUETA_GRUPO_WIFI_ESTADO = "comunidad-grupo-wifi-estado"
const val ETIQUETA_GRUPO_SALIR_JUNTOS = "comunidad-grupo-salir-juntos"
const val ETIQUETA_GRUPO_SALIR = "comunidad-grupo-salir"
const val ETIQUETA_GRUPO_JUNTOS_CON_RUTA = "comunidad-grupo-juntos-con-ruta"
const val ETIQUETA_GRUPO_JUNTOS_SIN_RUTA = "comunidad-grupo-juntos-sin-ruta"
const val ETIQUETA_GRUPO_SALIR_CONFIRMAR = "comunidad-grupo-salir-confirmar"
const val ETIQUETA_GRUPO_LIDERES_VACIO = "comunidad-grupo-lideres-vacio"
const val ETIQUETA_GRUPO_LIDER_PREFIJO = "comunidad-grupo-lider-"
const val ETIQUETA_GRUPO_ULTIMO_PREFIJO = "comunidad-grupo-ultimo-"
const val ETIQUETA_GRUPO_OCUPADO = "comunidad-grupo-ocupado"

private val ICONO_ACCION = 24.dp
private const val MAX_ULTIMOS = 10

/** Callbacks de la pantalla de un grupo. */
class AccionesGrupo(
    val onVolver: () -> Unit = {},
    val onCompartirEnlace: (nombre: String, enlace: String) -> Unit = { _, _ -> },
    val onCompartirArchivo: () -> Unit = {},
    val onImportar: () -> Unit = {},
    val onAlternarWifi: () -> Unit = {},
    val onSalir: () -> Unit = {},
    /** «Salir juntos»; el booleano es «con mi ruta guiada» (solo se ofrece si hay una). */
    val onSalirJuntos: (conRuta: Boolean) -> Unit = {},
    val onTerminarSesion: () -> Unit = {},
    val onAvisoVisto: () -> Unit = {},
)

/**
 * Un grupo: arriba, cuatro acciones con icono (invitar con QR o enlace, enviar el archivo del grupo, recibir uno y
 * «Salir juntos», que con una salida en marcha pasa a «Terminar»); debajo, los miembros con su flecha de color, el líder de cada tramo, los
 * últimos récords y «Salir del grupo». Los avisos (importación, fallos) salen en una barra que TalkBack anuncia.
 */
@Composable
fun GrupoScreen(
    estado: GrupoUiState,
    acciones: AccionesGrupo,
    modifier: Modifier = Modifier,
) {
    val avisos = remember { SnackbarHostState() }
    val mensaje = estado.aviso?.let { textoAviso(it) }
    LaunchedEffect(estado.aviso) {
        if (mensaje != null) {
            avisos.showSnackbar(mensaje)
            acciones.onAvisoVisto()
        }
    }
    val resumen = estado.resumen
    PantallaWrc(
        titulo = resumen?.grupo?.nombre ?: stringResource(R.string.comunidad_grupos_titulo),
        onVolver = acciones.onVolver,
        modifier = modifier,
    ) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                estado.cargando -> {
                    CargandoWrc(
                        stringResource(R.string.comunidad_grupo_cargando),
                        Modifier.fillMaxSize().testTag(ETIQUETA_GRUPO_CARGANDO),
                    )
                }

                estado.error -> {
                    EstadoVacioWrc(
                        icono = IconosComunidad.Grupo,
                        titulo = stringResource(R.string.comunidad_grupo_error_titulo),
                        texto = stringResource(R.string.comunidad_grupo_error_texto),
                        etiqueta = ETIQUETA_GRUPO_ERROR,
                        variante = VarianteVacio.ERROR,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                resumen == null -> {
                    EstadoVacioWrc(
                        icono = IconosComunidad.Grupo,
                        titulo = stringResource(R.string.comunidad_grupo_no_existe_titulo),
                        texto = stringResource(R.string.comunidad_grupo_no_existe_texto),
                        etiqueta = ETIQUETA_GRUPO_NO_EXISTE,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                else -> {
                    ContenidoGrupo(resumen, estado, acciones)
                }
            }
            SnackbarHost(avisos, Modifier.align(Alignment.BottomCenter).padding(Espacio.l))
        }
    }
}

@Composable
private fun textoAviso(aviso: AvisoGrupo): String =
    when (aviso) {
        is AvisoGrupo.Importado -> {
            if (aviso.rechazados == 0) {
                stringResource(R.string.comunidad_sync_importado, aviso.nuevos)
            } else {
                stringResource(R.string.comunidad_sync_importado_rechazados, aviso.nuevos, aviso.rechazados)
            }
        }

        AvisoGrupo.FalloImportar -> stringResource(R.string.comunidad_sync_fallo_importar)
        AvisoGrupo.FalloLeer -> stringResource(R.string.comunidad_sync_fallo_leer)
        AvisoGrupo.FalloExportar -> stringResource(R.string.comunidad_sync_fallo_exportar)
        AvisoGrupo.FalloSalir -> stringResource(R.string.comunidad_fallo_salir)
        AvisoGrupo.FalloSalirJuntos -> stringResource(R.string.comunidad_fallo_salir_juntos)
    }

@Composable
private fun ContenidoGrupo(
    resumen: ResumenGrupo,
    estado: GrupoUiState,
    acciones: AccionesGrupo,
) {
    var invitando by rememberSaveable { mutableStateOf(false) }
    var saliendo by rememberSaveable { mutableStateOf(false) }
    var eligiendoRuta by rememberSaveable { mutableStateOf(false) }
    var terminandoSesion by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        if (estado.ocupado) LinearProgressIndicator(Modifier.fillMaxWidth().testTag(ETIQUETA_GRUPO_OCUPADO))
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().testTag(ETIQUETA_GRUPO_LISTA),
            contentPadding = PaddingValues(Espacio.l),
            verticalArrangement = Arrangement.spacedBy(Espacio.m),
        ) {
            item(key = "cabecera") { Cabecera(resumen) }
            item(key = "acciones") {
                AccionesDelGrupo(
                    ocupado = estado.ocupado,
                    wifiActivo = estado.wifiActivo,
                    sesionActiva = estado.sesionActiva,
                    onJuntos = {
                        when {
                            estado.sesionActiva -> terminandoSesion = true
                            estado.rutaGuiada -> eligiendoRuta = true
                            else -> acciones.onSalirJuntos(false)
                        }
                    },
                    onInvitar = { invitando = true },
                    onEnviar = acciones.onCompartirArchivo,
                    onRecibir = acciones.onImportar,
                    onWifi = acciones.onAlternarWifi,
                )
            }
            if (estado.wifiActivo) item(key = "wifi-estado") { EstadoWifi(estado.wifi) }
            seccionMiembros(resumen, estado.yoAutor)
            seccionLideres(resumen, estado.yoAutor)
            seccionUltimos(resumen)
            item(key = "salir") {
                OutlinedButton(
                    onClick = { saliendo = true },
                    enabled = !estado.ocupado,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(ETIQUETA_GRUPO_SALIR),
                ) {
                    Icon(IconosComunidad.Salir, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(
                        text = stringResource(R.string.comunidad_salir_grupo),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = Espacio.s),
                    )
                }
            }
        }
    }
    if (invitando) {
        DialogoInvitar(
            nombre = resumen.grupo.nombre,
            enlace = resumen.grupo.invitacion.enlace(),
            onCompartir = { acciones.onCompartirEnlace(resumen.grupo.nombre, resumen.grupo.invitacion.enlace()) },
            onCerrar = { invitando = false },
        )
    }
    if (eligiendoRuta) {
        DialogoSalirJuntos(
            nombre = resumen.grupo.nombre,
            onElegir = { conRuta ->
                eligiendoRuta = false
                acciones.onSalirJuntos(conRuta)
            },
            onCancelar = { eligiendoRuta = false },
        )
    }
    if (terminandoSesion) {
        DialogoTerminarSesion(
            onConfirmar = {
                terminandoSesion = false
                acciones.onTerminarSesion()
            },
            onCancelar = { terminandoSesion = false },
        )
    }
    if (saliendo) {
        AlertDialog(
            onDismissRequest = { saliendo = false },
            title = { Text(stringResource(R.string.comunidad_salir_titulo, resumen.grupo.nombre)) },
            text = { Text(stringResource(R.string.comunidad_salir_texto)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        saliendo = false
                        acciones.onSalir()
                    },
                    modifier = Modifier.testTag(ETIQUETA_GRUPO_SALIR_CONFIRMAR),
                ) { Text(stringResource(R.string.comunidad_salir_confirmar)) }
            },
            dismissButton = {
                TextButton(onClick = { saliendo = false }) { Text(stringResource(R.string.comunidad_cancelar)) }
            },
        )
    }
}

@Composable
private fun Cabecera(resumen: ResumenGrupo) {
    val miembros = resumen.grupo.miembros.size
    TarjetaWrc(Modifier.fillMaxWidth(), acentoRojo = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espacio.m)) {
            Icon(
                imageVector = IconosComunidad.Grupo,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(resumen.grupo.nombre, style = Titulo, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    text = pluralStringResource(R.plurals.comunidad_miembros, miembros, miembros),
                    style = Ayuda,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * «Salir juntos» con una ruta guiada en curso: ofrece compartirla (serás el líder) o salir sin ruta. Tocar fuera cancela.
 */
@Composable
private fun DialogoSalirJuntos(
    nombre: String,
    onElegir: (conRuta: Boolean) -> Unit,
    onCancelar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(stringResource(R.string.comunidad_salir_juntos_titulo, nombre)) },
        text = {
            Text(
                text =
                    stringResource(R.string.comunidad_salir_juntos_ruta_texto) +
                        " " + stringResource(R.string.comunidad_salir_juntos_texto),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(
                    onClick = { onElegir(true) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag(ETIQUETA_GRUPO_JUNTOS_CON_RUTA),
                ) { Text(stringResource(R.string.comunidad_salir_juntos_con_ruta)) }
                TextButton(
                    onClick = { onElegir(false) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag(ETIQUETA_GRUPO_JUNTOS_SIN_RUTA),
                ) { Text(stringResource(R.string.comunidad_salir_juntos_sin_ruta)) }
                TextButton(onClick = onCancelar, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.comunidad_cancelar))
                }
            }
        },
    )
}

/** Las cuatro acciones del grupo: icono de 48 dp con una palabra debajo; TalkBack lee la descripción larga. */
@Composable
@Suppress("LongParameterList") // una acción por botón más el estado de ocupado y de Wi-Fi
private fun AccionesDelGrupo(
    ocupado: Boolean,
    wifiActivo: Boolean,
    sesionActiva: Boolean,
    onJuntos: () -> Unit,
    onInvitar: () -> Unit,
    onEnviar: () -> Unit,
    onRecibir: () -> Unit,
    onWifi: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        AccionIcono(
            IconosComunidad.Qr,
            R.string.comunidad_invitar,
            R.string.comunidad_corto_invitar,
            ETIQUETA_GRUPO_INVITAR,
            habilitada = !ocupado,
            onClick = onInvitar,
        )
        AccionIcono(
            IconosComunidad.Compartir,
            R.string.comunidad_sincronizar_enviar,
            R.string.comunidad_corto_enviar,
            ETIQUETA_GRUPO_ENVIAR,
            habilitada = !ocupado,
            onClick = onEnviar,
        )
        AccionIcono(
            Iconos.Importar,
            R.string.comunidad_sincronizar_recibir,
            R.string.comunidad_corto_recibir,
            ETIQUETA_GRUPO_RECIBIR,
            habilitada = !ocupado,
            onClick = onRecibir,
        )
        AccionIcono(
            IconosComunidad.Wifi,
            R.string.comunidad_wifi_descripcion,
            R.string.comunidad_corto_wifi,
            ETIQUETA_GRUPO_WIFI,
            habilitada = true,
            seleccionada = wifiActivo,
            onClick = onWifi,
        )
        AccionIcono(
            Iconos.Semaforo,
            if (sesionActiva) {
                R.string.comunidad_terminar_sesion_descripcion
            } else {
                R.string.comunidad_salir_juntos_descripcion
            },
            if (sesionActiva) R.string.comunidad_corto_terminar_sesion else R.string.comunidad_corto_salir_juntos,
            ETIQUETA_GRUPO_SALIR_JUNTOS,
            habilitada = !ocupado,
            seleccionada = sesionActiva,
            estadoHablado = R.string.comunidad_sesion_en_marcha,
            onClick = onJuntos,
        )
    }
}

@Composable
@Suppress("LongParameterList") // icono, dos textos, etiqueta, estado y acción: son los datos de cada botón
private fun AccionIcono(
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
            EstadoSincroWifi.Inactivo, EstadoSincroWifi.Buscando -> stringResource(R.string.comunidad_wifi_buscando)
            is EstadoSincroWifi.Sincronizado -> {
                pluralStringResource(R.plurals.comunidad_wifi_sincronizado, wifi.pares, wifi.pares)
            }

            is EstadoSincroWifi.Error -> wifi.mensaje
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
                .testTag(ETIQUETA_GRUPO_WIFI_ESTADO)
                .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun Encabezado(texto: String) {
    Text(
        text = texto,
        style = Titulo,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = Espacio.s).semantics { heading() },
    )
}

private fun LazyListScope.seccionMiembros(
    resumen: ResumenGrupo,
    yoAutor: String?,
) {
    item(key = "miembros-titulo") { Encabezado(stringResource(R.string.comunidad_miembros_titulo)) }
    item(key = "miembros") {
        TarjetaWrc(Modifier.fillMaxWidth()) {
            resumen.grupo.miembros.forEach { FilaMiembro(it, esYo = it.autor == yoAutor) }
        }
    }
}

private fun LazyListScope.seccionLideres(
    resumen: ResumenGrupo,
    yoAutor: String?,
) {
    item(key = "lideres-titulo") { Encabezado(stringResource(R.string.comunidad_lideres_titulo)) }
    if (resumen.lideres.isEmpty()) {
        item(key = "lideres-vacio") {
            Text(
                text = stringResource(R.string.comunidad_lideres_vacio),
                style = Ayuda,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(ETIQUETA_GRUPO_LIDERES_VACIO),
            )
        }
    }
    resumen.lideres.forEach { clasificacion ->
        val lider = clasificacion.puestos.firstOrNull() ?: return@forEach
        item(key = "lider-${clasificacion.celdaId}") {
            TarjetaWrc(Modifier.fillMaxWidth().testTag(ETIQUETA_GRUPO_LIDER_PREFIJO + clasificacion.celdaId)) {
                Text(
                    text = nombreDeTramo(clasificacion),
                    style = Cuerpo.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FilaPuesto(lider, esYo = lider.miembro.autor == yoAutor)
            }
        }
    }
}

/** El nombre del tramo de la rejilla; «Tramo sin nombre» si la rejilla no lo trae (o no está descargada). */
@Composable
internal fun nombreDeTramo(clasificacion: ClasificacionCelda): String =
    clasificacion.nombre?.takeIf { it.isNotBlank() } ?: stringResource(R.string.comunidad_tramo_sin_nombre)

private fun LazyListScope.seccionUltimos(resumen: ResumenGrupo) {
    if (resumen.ultimos.isEmpty()) return
    item(key = "ultimos-titulo") { Encabezado(stringResource(R.string.comunidad_ultimos_titulo)) }
    val ultimos = resumen.ultimos.take(MAX_ULTIMOS)
    item(key = "ultimos") {
        val nombres = resumen.lideres.associate { it.celdaId to it.nombre }
        TarjetaWrc(Modifier.fillMaxWidth()) {
            ultimos.forEachIndexed { i, pasada -> FilaUltimo(i, pasada, nombres[pasada.celda]) }
        }
    }
}

@Composable
private fun FilaUltimo(
    indice: Int,
    pasada: PasadaCompartida,
    nombreTramo: String?,
) {
    val tramo = nombreTramo?.takeIf { it.isNotBlank() } ?: stringResource(R.string.comunidad_tramo_sin_nombre)
    val tiempo = FormatoEs.tiempo(pasada.totalMs)
    val linea = stringResource(R.string.comunidad_ultimo_fila, pasada.seudonimo, tiempo, pasada.dia)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag(ETIQUETA_GRUPO_ULTIMO_PREFIJO + indice)
                .semantics(mergeDescendants = true) { contentDescription = "$linea, $tramo" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        FlechaMiembro(pasada.color)
        Column {
            Text(linea, style = Cuerpo, color = MaterialTheme.colorScheme.onSurface)
            Text(tramo, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
