@file:Suppress("TooManyFunctions") // la pantalla del grupo agrupa cabecera, pestañas, avisos y los dos diseños

package app.trombito.rallycopilot.ui.comunidad

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.ClasificacionCelda
import app.trombito.rallycopilot.domain.comunidad.Miembro
import app.trombito.rallycopilot.domain.comunidad.ResumenGrupo
import app.trombito.rallycopilot.ui.comun.CargandoWrc
import app.trombito.rallycopilot.ui.comun.EstadoVacioWrc
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.OpcionSegmento
import app.trombito.rallycopilot.ui.comun.PantallaWrc
import app.trombito.rallycopilot.ui.comun.SelectorSegmentadoWrc
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.VarianteVacio
import app.trombito.rallycopilot.ui.theme.Ayuda
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.Medidas
import app.trombito.rallycopilot.ui.theme.Titulo

const val ETIQUETA_GRUPO_CARGANDO = "comunidad-grupo-cargando"
const val ETIQUETA_GRUPO_NO_EXISTE = "comunidad-grupo-no-existe"
const val ETIQUETA_GRUPO_ERROR = "comunidad-grupo-error"
const val ETIQUETA_GRUPO_CABECERA = "comunidad-grupo-cabecera"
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

private val ICONO_BOTON = 20.dp
private val ICONO_GRUPO = 32.dp
private const val FRACCION_CABECERA_HORIZONTAL = 0.4f

/** Las tres pestañas de un grupo, en el orden en que se ven. */
enum class PestanaGrupo { RANKING, MIEMBROS, ACTIVIDAD }

/** Callbacks de la pantalla de un grupo. */
@Suppress("LongParameterList") // un callback por acción de la pantalla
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
    /** Bloquea o desbloquea a un miembro en este móvil. */
    val onBloquear: (autor: String) -> Unit = {},
    val onDesbloquear: (autor: String) -> Unit = {},
    /** «Regenerar invitación»: crea el grupo nuevo; el conjunto son los autores a los que se la daré. */
    val onRegenerar: (invitar: Set<String>) -> Unit = {},
    val onCerrarRegenerado: () -> Unit = {},
    /** Abre otro grupo (el recién regenerado). */
    val onAbrirGrupo: (grupoId: String) -> Unit = {},
)

/**
 * Un grupo: arriba, su cabecera (nombre, miembros y los dos botones «Invitar» y «Salir juntos», que con una salida en
 * marcha pasa a «Terminar»); debajo, tres pestañas: Ranking (mapa con los tramos del color de su líder), Miembros
 * (con bloquear y la gestión del grupo) y Actividad (últimos récords). En horizontal, la cabecera va a la izquierda.
 * Los avisos (importación, fallos) salen en una barra que TalkBack anuncia.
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
                        icono = Iconos.Grupo,
                        titulo = stringResource(R.string.comunidad_grupo_error_titulo),
                        texto = stringResource(R.string.comunidad_grupo_error_texto),
                        etiqueta = ETIQUETA_GRUPO_ERROR,
                        variante = VarianteVacio.ERROR,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                resumen == null -> {
                    EstadoVacioWrc(
                        icono = Iconos.Grupo,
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

        AvisoGrupo.FalloImportar -> {
            stringResource(R.string.comunidad_sync_fallo_importar)
        }

        AvisoGrupo.FalloLeer -> {
            stringResource(R.string.comunidad_sync_fallo_leer)
        }

        AvisoGrupo.FalloExportar -> {
            stringResource(R.string.comunidad_sync_fallo_exportar)
        }

        AvisoGrupo.FalloSalir -> {
            stringResource(R.string.comunidad_fallo_salir)
        }

        AvisoGrupo.FalloSalirJuntos -> {
            stringResource(R.string.comunidad_fallo_salir_juntos)
        }

        AvisoGrupo.FalloBloquear -> {
            stringResource(R.string.comunidad_fallo_bloquear)
        }

        AvisoGrupo.FalloRegenerar -> {
            stringResource(R.string.comunidad_fallo_regenerar)
        }
    }

@Composable
private fun ContenidoGrupo(
    resumen: ResumenGrupo,
    estado: GrupoUiState,
    acciones: AccionesGrupo,
) {
    var dialogo by rememberSaveable { mutableStateOf<DialogoGrupo?>(null) }
    var autorElegido by rememberSaveable { mutableStateOf<String?>(null) }
    var pestana by rememberSaveable { mutableStateOf(PestanaGrupo.RANKING) }
    var celdaElegida by rememberSaveable { mutableStateOf<String?>(null) }
    val cabecera: @Composable (Modifier) -> Unit = { modificador ->
        CabeceraGrupo(
            resumen = resumen,
            estado = estado,
            onInvitar = { dialogo = DialogoGrupo.INVITAR },
            onJuntos = {
                val pregunta = dialogoAlSalirJuntos(estado)
                if (pregunta == null) acciones.onSalirJuntos(false) else dialogo = pregunta
            },
            modifier = modificador,
        )
    }
    val contenido: @Composable (Modifier) -> Unit = { modificador ->
        PestanasDelGrupo(
            resumen = resumen,
            estado = estado,
            pestana = pestana,
            onPestana = { pestana = it },
            celdaElegida = celdaElegida,
            onCelda = { celdaElegida = it },
            acciones =
                accionesDeMiembros(
                    acciones,
                    alAbrir = { abierto -> dialogo = abierto },
                    alPedirBloqueo = { autor -> autorElegido = autor },
                ),
            modifier = modificador,
        )
    }
    DisposicionDelGrupo(estado.ocupado, cabecera, contenido)
    DialogosDelGrupo(resumen, estado, acciones, dialogo, autorElegido) { dialogo = null }
}

/**
 * La cabecera y las pestañas: una encima de otra en vertical y, en apaisado, la cabecera a la izquierda (con su propio
 * desplazamiento) y las pestañas a la derecha. [ocupado] pone la barra de progreso arriba.
 */
@Composable
private fun DisposicionDelGrupo(
    ocupado: Boolean,
    cabecera: @Composable (Modifier) -> Unit,
    contenido: @Composable (Modifier) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        if (ocupado) LinearProgressIndicator(Modifier.fillMaxWidth().testTag(ETIQUETA_GRUPO_OCUPADO))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val anchoCabecera = maxWidth * FRACCION_CABECERA_HORIZONTAL
            if (maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Espacio.l)) {
                    cabecera(
                        Modifier
                            .width(anchoCabecera)
                            .verticalScroll(rememberScrollState())
                            .padding(start = Espacio.l, bottom = Espacio.l),
                    )
                    contenido(Modifier.weight(1f).padding(end = Espacio.l, bottom = Espacio.l))
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = Espacio.l),
                    verticalArrangement = Arrangement.spacedBy(Espacio.m),
                ) {
                    cabecera(Modifier)
                    contenido(Modifier.weight(1f))
                }
            }
        }
    }
}

/** El diálogo que pregunta antes de «Salir juntos» (terminar la salida o con/sin ruta), o null si se sale directo. */
private fun dialogoAlSalirJuntos(estado: GrupoUiState): DialogoGrupo? =
    when {
        estado.sesionActiva -> DialogoGrupo.TERMINAR_SESION
        estado.rutaGuiada -> DialogoGrupo.SALIR_JUNTOS
        else -> null
    }

/** Los botones de la pestaña «Miembros»; los que piden confirmación abren su diálogo con [alAbrir]. */
private fun accionesDeMiembros(
    acciones: AccionesGrupo,
    alAbrir: (DialogoGrupo) -> Unit,
    alPedirBloqueo: (autor: String) -> Unit,
) = AccionesMiembros(
    onPedirBloqueo = {
        alPedirBloqueo(it)
        alAbrir(DialogoGrupo.BLOQUEAR)
    },
    onDesbloquear = acciones.onDesbloquear,
    onEnviar = acciones.onCompartirArchivo,
    onRecibir = acciones.onImportar,
    onWifi = acciones.onAlternarWifi,
    onRegenerar = { alAbrir(DialogoGrupo.REGENERAR) },
    onSalir = { alAbrir(DialogoGrupo.SALIR) },
)

/** El selector de pestañas y, debajo, la que toca. */
@Composable
@Suppress("LongParameterList") // pestaña elegida, tramo abierto y las acciones: el estado de la pantalla que sube
private fun PestanasDelGrupo(
    resumen: ResumenGrupo,
    estado: GrupoUiState,
    pestana: PestanaGrupo,
    onPestana: (PestanaGrupo) -> Unit,
    celdaElegida: String?,
    onCelda: (String?) -> Unit,
    acciones: AccionesMiembros,
    modifier: Modifier = Modifier,
) {
    val opciones =
        listOf(
            OpcionSegmento(PestanaGrupo.RANKING, stringResource(R.string.comunidad_pestana_ranking)),
            OpcionSegmento(PestanaGrupo.MIEMBROS, stringResource(R.string.comunidad_miembros_titulo)),
            OpcionSegmento(PestanaGrupo.ACTIVIDAD, stringResource(R.string.comunidad_pestana_actividad)),
        )
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
        SelectorSegmentadoWrc(opciones, pestana, onPestana)
        val cuerpo = Modifier.weight(1f).fillMaxWidth()
        when (pestana) {
            PestanaGrupo.RANKING -> {
                PestanaRanking(resumen, estado.yoAutor, estado.bloqueados, celdaElegida, onCelda, cuerpo)
            }

            PestanaGrupo.MIEMBROS -> {
                val bloqueados = estado.bloqueados
                val estadisticas = remember(resumen, bloqueados) { estadisticasMiembros(resumen, bloqueados) }
                PestanaMiembros(estadisticas, estado, acciones, cuerpo)
            }

            PestanaGrupo.ACTIVIDAD -> {
                PestanaActividad(resumen, cuerpo)
            }
        }
    }
}

/** Nombre del grupo, cuántos sois y cuántos tramos tienen tiempos, más «Invitar» y «Salir juntos» (o «Terminar»). */
@Composable
private fun CabeceraGrupo(
    resumen: ResumenGrupo,
    estado: GrupoUiState,
    onInvitar: () -> Unit,
    onJuntos: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val miembros = resumen.grupo.miembros.size
    val tramos = resumen.tramosConTiempos
    val resumenTexto =
        pluralStringResource(R.plurals.comunidad_miembros, miembros, miembros) +
            " · " + pluralStringResource(R.plurals.comunidad_grupo_tramos, tramos, tramos)
    TarjetaWrc(modifier.fillMaxWidth().testTag(ETIQUETA_GRUPO_CABECERA), acentoRojo = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espacio.m)) {
            Icon(
                imageVector = Iconos.Grupo,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(ICONO_GRUPO),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = resumen.grupo.nombre,
                    style = Titulo,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                )
                Text(text = resumenTexto, style = Ayuda, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlechasApiladas(resumen.grupo.miembros)
        }
        BotonesDeCabecera(estado, onInvitar, onJuntos)
    }
}

/** «Invitar» y «Salir juntos» (que con una salida en marcha pasa a «Terminar»); ocupado, ninguno se puede tocar. */
@Composable
private fun BotonesDeCabecera(
    estado: GrupoUiState,
    onInvitar: () -> Unit,
    onJuntos: () -> Unit,
) {
    val ocupado = estado.ocupado
    val sesionActiva = estado.sesionActiva
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = Espacio.m),
        horizontalArrangement = Arrangement.spacedBy(Espacio.m),
    ) {
        BotonCabecera(
            texto = R.string.comunidad_corto_invitar,
            descripcion = R.string.comunidad_invitar,
            icono = Iconos.Qr,
            etiqueta = ETIQUETA_GRUPO_INVITAR,
            habilitado = !ocupado,
            principal = false,
            onClick = onInvitar,
            modifier = Modifier.weight(1f),
        )
        BotonCabecera(
            texto =
                if (sesionActiva) {
                    R.string.comunidad_corto_terminar_sesion
                } else {
                    R.string.comunidad_corto_salir_juntos
                },
            descripcion =
                if (sesionActiva) {
                    R.string.comunidad_terminar_sesion_descripcion
                } else {
                    R.string.comunidad_salir_juntos_descripcion
                },
            icono = Iconos.BanderaSalida,
            etiqueta = ETIQUETA_GRUPO_SALIR_JUNTOS,
            habilitado = !ocupado,
            principal = true,
            onClick = onJuntos,
            modifier = Modifier.weight(1f),
            estadoHablado = if (sesionActiva) stringResource(R.string.comunidad_sesion_en_marcha) else null,
        )
    }
}

/** Las flechas de los primeros miembros, solapadas: el grupo de un vistazo (decorativas; el recuento va al lado). */
@Composable
internal fun FlechasApiladas(
    miembros: List<Miembro>,
    maximo: Int = MAX_FLECHAS,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(-ICONO_BOTON / 2)) {
        miembros.take(maximo).forEach { FlechaMiembro(it.color) }
    }
}

private const val MAX_FLECHAS = 4

@Composable
@Suppress("LongParameterList") // texto, descripción, icono, etiqueta, estado y acción: los datos de cada botón
private fun BotonCabecera(
    texto: Int,
    descripcion: Int,
    icono: ImageVector,
    etiqueta: String,
    habilitado: Boolean,
    principal: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    estadoHablado: String? = null,
) {
    val largo = stringResource(descripcion)
    val boton =
        modifier
            .heightIn(min = Medidas.accionPrincipal)
            .testTag(etiqueta)
            .semantics {
                contentDescription = largo
                estadoHablado?.let { stateDescription = it }
            }
    val contenido: @Composable () -> Unit = {
        Icon(icono, contentDescription = null, modifier = Modifier.size(ICONO_BOTON))
        Text(
            text = stringResource(texto),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = Espacio.s),
        )
    }
    if (principal) {
        Button(onClick = onClick, enabled = habilitado, modifier = boton) { contenido() }
    } else {
        OutlinedButton(onClick = onClick, enabled = habilitado, modifier = boton) { contenido() }
    }
}

/** El nombre del tramo de la rejilla; «Tramo sin nombre» si la rejilla no lo trae (o no está descargada). */
@Composable
internal fun nombreDeTramo(clasificacion: ClasificacionCelda): String =
    clasificacion.nombre?.takeIf { it.isNotBlank() } ?: stringResource(R.string.comunidad_tramo_sin_nombre)
