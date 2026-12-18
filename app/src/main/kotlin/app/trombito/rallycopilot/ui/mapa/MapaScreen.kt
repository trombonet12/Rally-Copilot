@file:Suppress("TooManyFunctions") // la pantalla del mapa agrupa sus zonas (mapa, roadbook, cabecera, pie y avisos)

package app.trombito.rallycopilot.ui.mapa

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.ajustes.Orientacion
import app.trombito.rallycopilot.domain.datos.CapaMapa
import app.trombito.rallycopilot.domain.navegacion.Destino
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.motor.datos.Complemento
import app.trombito.rallycopilot.ui.alertas.AlertasUiState
import app.trombito.rallycopilot.ui.alertas.BannerAlerta
import app.trombito.rallycopilot.ui.comun.BandaSinGps
import app.trombito.rallycopilot.ui.comun.CargandoWrc
import app.trombito.rallycopilot.ui.comun.ChipIconoWrc
import app.trombito.rallycopilot.ui.comun.DegradadoSuperiorMapa
import app.trombito.rallycopilot.ui.comun.EstadoVacioWrc
import app.trombito.rallycopilot.ui.comun.Iconos
import app.trombito.rallycopilot.ui.comun.LocalSinSenalGps
import app.trombito.rallycopilot.ui.comun.MantenerPantallaEncendida
import app.trombito.rallycopilot.ui.comun.TarjetaWrc
import app.trombito.rallycopilot.ui.comun.VarianteTarjeta
import app.trombito.rallycopilot.ui.comun.VarianteVacio
import app.trombito.rallycopilot.ui.copiloto.BurbujaEscucha
import app.trombito.rallycopilot.ui.copiloto.CopilotoEnMapa
import app.trombito.rallycopilot.ui.fuerzas.EstadoMedidorG
import app.trombito.rallycopilot.ui.fuerzas.LADO_MEDIDOR_G_AMPLIADO
import app.trombito.rallycopilot.ui.fuerzas.LADO_MEDIDOR_G_AMPLIADO_APAISADO
import app.trombito.rallycopilot.ui.fuerzas.LocalEstadoMedidorG
import app.trombito.rallycopilot.ui.fuerzas.MedidorGAmpliado
import app.trombito.rallycopilot.ui.mapa.cuaderno.ConduccionRoadbook
import app.trombito.rallycopilot.ui.navegacion.AccesosDestino
import app.trombito.rallycopilot.ui.navegacion.AccionesNavegacion
import app.trombito.rallycopilot.ui.navegacion.BannerParada
import app.trombito.rallycopilot.ui.navegacion.BusquedaDestino
import app.trombito.rallycopilot.ui.navegacion.BusquedaGuiando
import app.trombito.rallycopilot.ui.navegacion.CabeceraBusqueda
import app.trombito.rallycopilot.ui.navegacion.ListaDestinos
import app.trombito.rallycopilot.ui.navegacion.ListaParadas
import app.trombito.rallycopilot.ui.navegacion.NavegacionEnMapa
import app.trombito.rallycopilot.ui.navegacion.NavegacionUiState
import app.trombito.rallycopilot.ui.navegacion.OpcionesPunto
import app.trombito.rallycopilot.ui.navegacion.PanelInferiorNavegacion
import app.trombito.rallycopilot.ui.navegacion.TarjetaPunto
import app.trombito.rallycopilot.ui.navegacion.TarjetaSeguir
import app.trombito.rallycopilot.ui.navegacion.notas.CarreteNotas
import app.trombito.rallycopilot.ui.theme.Espacio
import app.trombito.rallycopilot.ui.theme.SobreMapa
import app.trombito.rallycopilot.ui.tramos.CronoSuperior
import app.trombito.rallycopilot.ui.tramos.EstiloCrono
import app.trombito.rallycopilot.ui.tramos.LocalEstiloCrono
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

const val ETIQUETA_CARGANDO = "mapa-cargando"
const val ETIQUETA_IR_A_CASA = "mapa-ir-a-casa"
const val ETIQUETA_IR_AL_TRABAJO = "mapa-ir-al-trabajo"
const val ETIQUETA_SIN_DATOS = "mapa-sin-datos"
const val ETIQUETA_DANADOS = "mapa-danados"
const val ETIQUETA_AVISO = "mapa-aviso"
const val ETIQUETA_AVISO_CERRAR = "mapa-aviso-cerrar"
const val ETIQUETA_CAPA_MAPA = "mapa-capa-mapa"
const val ETIQUETA_CAPA_SATELITE = "mapa-capa-satelite"
const val ETIQUETA_RECENTRAR = "mapa-recentrar"
const val ETIQUETA_PERMISO = "mapa-permiso"
const val ETIQUETA_PERMISO_PEDIR = "mapa-permiso-pedir"
const val ETIQUETA_PERMISO_AJUSTES = "mapa-permiso-ajustes"

private val ALTO_MINIMO_TACTIL = 48.dp
private const val DURACION_AVISO_MS = 4_000L
internal val ANCHO_BANNER_PARADA = 520.dp

// Lados de los insets del sistema que respeta cada zona. Nunca el teclado: solo la búsqueda es consciente de él.
private val LADOS_MAPA_HORIZONTAL = WindowInsetsSides.Top + WindowInsetsSides.Horizontal
private val LADOS_MAPA_VERTICAL = WindowInsetsSides.Top + WindowInsetsSides.Horizontal

/** Insets del sistema (barras y recorte de pantalla) sin el teclado: la hoja de abajo no sube con él. */
@Composable
internal fun insetsSinTeclado(): WindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)

/** Estado de la vista del mapa que no sale del ViewModel: permiso de ubicación y si la cámara sigue al coche. */
data class EstadoVistaMapa(
    val permiso: EstadoPermisoUbicacion = EstadoPermisoUbicacion.CONCEDIDO,
    val siguiendo: Boolean = true,
    /** Pantalla apaisada: la hoja va abajo a la izquierda y los botones a la derecha. Lo fija [MapaScreen]. */
    val horizontal: Boolean = false,
)

/** Callbacks de la pantalla de mapa. */
data class AccionesMapa(
    val onCapa: (CapaMapa) -> Unit = {},
    val onRelieve: (Boolean) -> Unit = {},
    val onOrientacion: (Orientacion) -> Unit = {},
    val onRecentrar: () -> Unit = {},
    val onPedirPermiso: () -> Unit = {},
    val onAbrirAjustes: () -> Unit = {},
    val onDescartarAviso: () -> Unit = {},
    val onAbrirMapasOffline: () -> Unit = {},
    /** Cierra la tarjeta de la incidencia tocada en el mapa. */
    val onCerrarIncidencia: () -> Unit = {},
    /** Enciende o apaga la capa de calor de las carreteras conducidas. */
    val onCalor: (Boolean) -> Unit = {},
    /** Cambia el modo de la capa de calor (uso o velocidad media). */
    val onModoCalor: (ModoCalor) -> Unit = {},
    /** Cierra la ficha de la carretera de la capa de calor tocada en el mapa. */
    val onCerrarCalor: () -> Unit = {},
    /** Cierra la tarjeta del fantasma o del coche del grupo tocado en el mapa. */
    val onCerrarMarcador: () -> Unit = {},
    /** La ✕ de la hoja en modo libre: sale del mapa. */
    val onSalir: () -> Unit = {},
    /** Píxeles que tapa la tarjeta del punto elegido (su alto más el margen; 0 sin tarjeta): el mapa los reserva. */
    val onReservaInferiorPunto: (Int) -> Unit = {},
)

/**
 * Mapa a pantalla completa con la hoja de conducción abajo (96-112 dp; en horizontal, abajo a la izquierda, 320 dp).
 * Sobre la hoja van la píldora de velocidad y límite (a la izquierda) y la columna de botones redondos (a la
 * derecha): fijos el micrófono, el copiloto y silenciar (64 dp, para conducir) y la brújula; capas, notas grandes y
 * recentrar se esconden por encima de 20 km/h y vuelven al parar. No hay flecha de volver (se usa el atrás del
 * sistema). El mapa en sí lo pone
 * [mapa] (en producción
 * [VistaMapa]) para poder probar la pantalla sin MapLibre. [navegacion] trae la barra «¿A dónde?», la vista previa de
 * rutas y el hueco del panel de guiado (banner a todo el ancho arriba). [copiloto] trae el modo y el diálogo de la voz
 * del primer uso. [alertas] trae el banner de radar o incidencia, la velocidad pasada de límite, la media del radar de
 * tramo y la tarjeta de la incidencia tocada en el mapa. [crono] trae el cronómetro: el HUD arriba si el tramo es
 * conocido y la tarjeta de meta; con un tramo nuevo o sin tramo, un cronómetro en la hoja. [superposicion] pinta encima
 * de todo lo demás (editor de notas y micrófono grande del reconocimiento). [enMarcha] es el único «en marcha» de la
 * pantalla (más de 20 km/h con histéresis, ver [rememberMarchaRapida]): esconde los botones secundarios y la barra de
 * destino; por defecto se calcula aquí con la velocidad, y [MapaRoute] lo pasa ya calculado porque la capa de calor,
 * que se decide más arriba, lo comparte.
 */
@Composable
@Suppress("LongParameterList") // estado, vista, acciones, mapa y navegación son los bloques de la pantalla
fun MapaScreen(
    estado: MapaUiState,
    vista: EstadoVistaMapa,
    acciones: AccionesMapa,
    mapa: @Composable (estiloJson: String, modifier: Modifier) -> Unit,
    modifier: Modifier = Modifier,
    navegacion: NavegacionEnMapa = NavegacionEnMapa(),
    copiloto: CopilotoEnMapa = CopilotoEnMapa(),
    alertas: AlertasUiState = AlertasUiState(),
    crono: CronoEnCurso? = null,
    enMarcha: Boolean = rememberMarchaRapida(estado.velocidadKmh),
    sesion: SesionEnMapa = SesionEnMapa(),
    superposicion: @Composable BoxScope.() -> Unit = {},
) {
    // Solo conduciendo: en reposo la pantalla se apaga con el tiempo normal del móvil.
    val conduciendo = navegacion.estado.control.let { it is EstadoNavegacion.Libre || it is EstadoNavegacion.Guiando }
    if (conduciendo) MantenerPantallaEncendida()
    var abierto by rememberSaveable { mutableStateOf(MenuMapa.NINGUNO) }
    val menu = MenuAbierto(abierto) { abierto = it }
    DialogoVozSiToca(copiloto)
    val rapido = enMarcha
    // La hoja de conducción que sube (acciones y salida debajo de su fila): arrastrarla hacia arriba la abre.
    var desplegado by rememberSaveable { mutableStateOf(false) }
    val botones =
        if (estado.hayDatos || copiloto.estado.notasGrandes) {
            botonesDeLaColumna(estado, vista, acciones, navegacion, copiloto, menu, sesion)
        } else {
            BotonesMapa()
        }
    val zona =
        ZonaMapaContenido(
            estado,
            vista,
            acciones,
            navegacion,
            menu,
            copiloto,
            alertas,
            crono,
            botones,
            enMarcha = rapido,
            sesion = sesion,
            desplegable = ControlDesplegable(desplegado, botones.silenciado, sesion) { desplegado = it },
        )
    // El mapa coloca el coche por encima de la zona inferior; la medida baja solo si se mantiene (ver [sinRebotes]).
    val zonaInferior = remember { ZonaInferiorMedida() }
    LaunchedEffect(zonaInferior) {
        snapshotFlow { zonaInferior.medidaPx.intValue }.sinRebotes().collect { zonaInferior.establePx.intValue = it }
    }
    // El medidor G ampliado lo conmuta el medidor de la hoja y lo pinta la zona de abajo sobre ella.
    val medidorG = remember { EstadoMedidorG() }
    CompositionLocalProvider(
        LocalSinSenalGps provides estado.sinSenalGps,
        LocalZonaInferior provides zonaInferior,
        LocalEstadoMedidorG provides medidorG,
    ) {
        BoxWithConstraints(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            val horizontal = maxWidth > maxHeight
            ZonaMapa(zona.orientada(horizontal), mapa, Modifier.fillMaxSize())
            // Encima de todo: el editor de notas (parado) y el micrófono grande del reconocimiento.
            superposicion()
        }
    }
}

/** Lo que pinta la zona del mapa, agrupado. */
@Suppress("LongParameterList") // los bloques de la pantalla, agrupados para no pasarlos uno a uno
internal class ZonaMapaContenido(
    val estado: MapaUiState,
    val vista: EstadoVistaMapa,
    val acciones: AccionesMapa,
    val navegacion: NavegacionEnMapa,
    val menu: MenuAbierto,
    val copiloto: CopilotoEnMapa,
    val alertas: AlertasUiState,
    val crono: CronoEnCurso?,
    val botones: BotonesMapa,
    /** Se va en marcha (el único estado de la pantalla; ver [rememberMarchaRapida]). */
    val enMarcha: Boolean = false,
    /** La salida en vivo: con notas grandes va compacta arriba del roadbook y la radio en la columna de botones. */
    val sesion: SesionEnMapa = SesionEnMapa(),
    /** El desplegable del panel inferior: abierto, silencio y cómo se abre o se cierra. */
    val desplegable: ControlDesplegable = ControlDesplegable(),
) {
    /** El mismo contenido con la zona en vertical o en apaisado. */
    fun orientada(horizontal: Boolean) =
        ZonaMapaContenido(
            estado,
            vista.copy(horizontal = horizontal),
            acciones,
            navegacion,
            menu,
            copiloto,
            alertas,
            crono,
            botones,
            enMarcha,
            sesion,
            desplegable,
        )
}

@Composable
private fun ZonaMapa(
    contenido: ZonaMapaContenido,
    mapa: @Composable (String, Modifier) -> Unit,
    modifier: Modifier,
) {
    if (contenido.copiloto.estado.notasGrandes) {
        RoadbookEnZona(contenido, modifier)
    } else {
        ZonaConMapa(contenido, mapa, modifier)
    }
}

@Composable
private fun ZonaConMapa(
    contenido: ZonaMapaContenido,
    mapa: @Composable (String, Modifier) -> Unit,
    modifier: Modifier,
) {
    val estado = contenido.estado
    val vista = contenido.vista
    val acciones = contenido.acciones
    val navegacion = contenido.navegacion
    val lados = if (vista.horizontal) LADOS_MAPA_HORIZONTAL else LADOS_MAPA_VERTICAL
    val barra = remember { EstadoBarraDestino() }
    val buscar by rememberUpdatedState(estado.hayDatos && navegacion.estado.enReposo)
    // Sin tarjeta de punto el mapa no reserva nada por abajo.
    val sinPunto = navegacion.estado.puntoElegido == null
    LaunchedEffect(sinPunto) { if (sinPunto) acciones.onReservaInferiorPunto(0) }
    // La hoja arrastrable vive aquí: con ella casi arriba del todo, lo de arriba del mapa se aparta (ver más abajo).
    val alcanceHoja = rememberCoroutineScope()
    val estadoHoja = remember { EstadoHoja(alcanceHoja) }
    Box(modifier.alTocar(barra) { if (buscar) barra.tocar() }) {
        val json = estado.estiloJson
        when {
            estado.cargando -> {
                Cargando()
            }

            json == null -> {
                TarjetaMapas(estado.datosDanados, acciones.onAbrirMapasOffline, Modifier.align(Alignment.Center))
            }

            else -> {
                mapa(json, Modifier.fillMaxSize())
                // Bajo la barra de estado: los rótulos y escudos del mapa no chocan con la hora ni los iconos.
                DegradadoSuperiorMapa(Modifier.align(Alignment.TopCenter))
            }
        }
        // Con la hoja casi arriba del todo ya tapa el banner y las notas, y la píldora de velocidad (que siempre
        // queda a la vista) los recortaría: se funden y vuelven al plegarla.
        AnimatedVisibility(
            visible = !estadoHoja.compacta,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(DURACION_FUNDIDO_CABECERA_MS)),
            exit = fadeOut(tween(DURACION_FUNDIDO_CABECERA_MS)),
        ) { CapaSuperiorMapa(contenido, barra, lados) }
        // Con la hoja subida, tocar el mapa la pliega (el fondo va bajo la zona de abajo y los menús).
        if (contenido.desplegableAbierto()) FondoQueCierraElDesplegable { contenido.desplegable.onAbrir(false) }
        ZonaInferior(contenido, estadoHoja)
    }
}

/** Lo que se pinta arriba del mapa: la cabecera (búsqueda, notas, alertas) y, guiando, el banner y el tramo. */
@Composable
private fun CapaSuperiorMapa(
    contenido: ZonaMapaContenido,
    barra: EstadoBarraDestino,
    lados: WindowInsetsSides,
) {
    val estado = contenido.estado
    val navegacion = contenido.navegacion
    val horizontal = contenido.vista.horizontal
    Box(Modifier.fillMaxSize().windowInsetsPadding(insetsSinTeclado().only(lados)).padding(Espacio.s)) {
        CabeceraMapa(
            ContenidoCabecera(
                estado,
                contenido.acciones,
                navegacion,
                contenido.alertas,
                contenido.crono,
                contenido.enMarcha,
            ),
            barra,
            horizontal,
            Modifier.align(Alignment.TopStart),
        )
        if (estado.hayDatos) {
            (navegacion.estado.control as? EstadoNavegacion.Guiando)?.let {
                // En ruta guiada el panel del tramo es la columna mínima del borde izquierdo (no tapa la maniobra).
                CompositionLocalProvider(LocalEstiloCrono provides EstiloCrono.GUIADO) {
                    navegacion.panelGuiado(this, it, horizontal, navegacion.notas, contenido.alertas, contenido.crono)
                }
            }
            // La búsqueda abierta con la lupa tapa el banner de arriba; los menús del panel siguen encima.
            if (navegacion.estado.buscando) {
                BusquedaGuiando(
                    navegacion.estado,
                    navegacion.acciones,
                    horizontal,
                    Modifier.align(Alignment.TopStart),
                )
            }
        }
    }
}

private const val DURACION_FUNDIDO_CABECERA_MS = 150

/** Hay algo que desplegar: botones de acción, «Qué canta» o una salida en vivo. */
private fun ZonaMapaContenido.hayDesplegable(): Boolean =
    sesion.activa != null || botones.acciones.isNotEmpty() || botones.queCanta != null

/**
 * El desplegable está a la vista: está abierto y existe su asa (la hoja de conducción). Con una tarjeta de punto,
 * ruta o llegada en lugar de la hoja no hay asa: se pliega.
 */
private fun ZonaMapaContenido.desplegableAbierto(): Boolean =
    desplegable.abierto && hayDesplegable() && !hayFaseInferior(navegacion.estado) && !esperandoBandera(navegacion)

/**
 * El modo de notas grandes en lugar del mapa: el cuaderno a pantalla casi completa, sin hoja de conducción ni columna
 * de botones ni nada flotante ([ZonaRoadbook]). Se vuelve al mapa con el botón discreto de su cabecera. El «atrás» del
 * sistema pide el mismo segundo toque que la ✕ de la hoja con el cronómetro o la grabación en marcha; su aviso sale en
 * el flujo, bajo la cabecera.
 */
@Composable
private fun RoadbookEnZona(
    contenido: ZonaMapaContenido,
    modifier: Modifier,
) {
    val vista = contenido.vista
    val estado = contenido.estado
    val navegacion = contenido.navegacion
    val lados = WindowInsetsSides.Bottom + (if (vista.horizontal) LADOS_MAPA_HORIZONTAL else LADOS_MAPA_VERTICAL)
    val confirmacion = rememberConfirmacionTerminar()
    val requiere = terminarPideConfirmacion(navegacion.estado.control, contenido.crono)
    BackHandler(enabled = requiere) { confirmacion.pulsar(requiere, contenido.acciones.onSalir) }
    Box(modifier) {
        ZonaRoadbook(
            ContenidoRoadbook(
                notas = navegacion.notas,
                guiando = navegacion.estado.control as? EstadoNavegacion.Guiando,
                alertas = contenido.alertas,
                crono = contenido.crono,
                ventana = navegacion.notas.cuaderno,
                conduccion =
                    ConduccionRoadbook(
                        velocidadKmh = estado.velocidadKmh,
                        limiteKmh = estado.limiteKmh,
                        limiteDesconocido = estado.limiteDesconocido,
                        sinSenal = estado.sinSenalGps,
                    ),
                onSalirModo = { contenido.copiloto.acciones.onNotasGrandes(false) },
                aviso = { AvisoToqueOtraVez(confirmacion) },
            ),
            horizontal = vista.horizontal,
            modifier = Modifier.windowInsetsPadding(insetsSinTeclado().only(lados)),
        )
    }
}

// Zona de abajo: avisos, píldora de velocidad, columna de botones y hoja de conducción (o la tarjeta de la fase).

private val ANCHO_HOJA_LATERAL = 320.dp
private val ANCHO_FASE_LATERAL = 440.dp

/** Hay una tarjeta de planificación o de fin (punto elegido, vista previa, llegada o error) que sustituye a la hoja. */
internal fun hayFaseInferior(nav: NavegacionUiState): Boolean =
    nav.puntoElegido != null ||
        nav.control is EstadoNavegacion.Llegada ||
        nav.control is EstadoNavegacion.Error ||
        (nav.enReposo && nav.vistaPrevia != null)

/**
 * Abajo del mapa. En vertical: la hoja de conducción pegada abajo a todo el ancho y, sobre ella, la píldora de
 * velocidad (izquierda) y los botones (derecha) con los avisos encima. En horizontal: la hoja de 320 dp abajo a la
 * izquierda con la píldora y los avisos encima y los botones a la derecha. La hoja es arrastrable: su borde sube con
 * el dedo hasta casi arriba del todo y descubre las acciones y la salida en vivo ([ZonaInferiorElastica]); la píldora
 * sube con ella y siempre queda a la vista. Cuando hay una tarjeta de punto, vista previa, llegada o error, ella
 * ocupa el sitio de la hoja; en reposo, antes de la bandera, no hay hoja y la tarjeta es la bandera verde.
 */
@Composable
private fun BoxScope.ZonaInferior(
    contenido: ZonaMapaContenido,
    estadoHoja: EstadoHoja,
) {
    val vista = contenido.vista
    val estado = contenido.estado
    val nav = contenido.navegacion.estado
    // Sin hoja ni con una tarjeta de fase ni en reposo antes de la bandera.
    val hoja = !hayFaseInferior(nav) && !esperandoBandera(contenido.navegacion)
    val confirmacion = rememberConfirmacionTerminar()
    // El «atrás» del sistema también pide el segundo toque con el crono o la grabación en marcha, como la ✕.
    val requiere = terminarPideConfirmacion(nav.control, contenido.crono)
    BackHandler(enabled = requiere) { confirmacion.pulsar(requiere, contenido.acciones.onSalir) }
    val avisos: @Composable () -> Unit = {
        if (estado.hayDatos) AvisosDelPie(contenido)
        AvisoSalirJuntosFallo(contenido.sesion.salirJuntos, contenido.sesion.accionesSalirJuntos)
        AvisoToqueOtraVez(confirmacion)
    }
    val pildora: @Composable () -> Unit = { PildoraDelPie(contenido) }
    // La fase (punto, vista previa, llegada o error) sustituye a la hoja.
    val fase: @Composable () -> Unit = { if (estado.hayDatos) FaseInferior(contenido) }
    // La hoja arrastrable: solo si hay hoja y algo que descubrir al subirla. Con ella subida, el atrás la pliega.
    val abierto = contenido.desplegableAbierto()
    val control = contenido.desplegable.conAbierto(abierto)
    BackHandler(enabled = abierto) { control.onAbrir(false) }
    SincronizarHoja(estadoHoja, abierto)
    val desplegable =
        if (hoja && contenido.hayDesplegable()) {
            HojaDesplegable(control, estadoHoja) { ExtrasDeLaHoja(contenido, control) }
        } else {
            null
        }
    val laHoja: @Composable () -> Unit = { HojaDeLaZona(contenido, confirmacion, desplegable) }
    // El medidor G ampliado crece sobre la hoja; en apaisado, más pequeño porque sobra menos alto.
    val ladoMedidor = if (vista.horizontal) LADO_MEDIDOR_G_AMPLIADO_APAISADO else LADO_MEDIDOR_G_AMPLIADO
    val medidor: @Composable () -> Unit = { MedidorGAmpliado(lado = ladoMedidor) }
    val laterales = insetsSinTeclado().only(WindowInsetsSides.Horizontal)
    val partes = PartesInferiores(hoja, avisos, pildora, fase, laHoja, estadoHoja, medidor)
    if (vista.horizontal) {
        ZonaInferiorApaisada(contenido, partes, laterales)
    } else {
        ZonaInferiorVertical(contenido, partes, laterales)
    }
}

/**
 * Lleva la hoja a donde dice el estado de la pantalla: al tocar el asa o al volver a abrir sube a su anclaje (el de
 * su contenido, o el completo si no cabe) en cuanto se ha medido; al plegarse desde fuera (tocar el mapa, el atrás,
 * una tarjeta de fase) baja. Lo que deja la hoja soltada con el dedo ya está en su sitio.
 */
@Composable
internal fun SincronizarHoja(
    estado: EstadoHoja,
    abierto: Boolean,
) {
    val medida = estado.maxExtraPx > 0f
    LaunchedEffect(abierto, medida) {
        if (!medida) return@LaunchedEffect
        if (abierto && estado.destino == Anclaje.PLEGADA) {
            snapshotFlow { estado.contenidoPx }.first { it > 0f }
            estado.irA(estado.anclaAlAbrir())
        } else if (!abierto && estado.destino != Anclaje.PLEGADA) {
            estado.irA(Anclaje.PLEGADA)
        }
    }
}

/** Lo que se pinta abajo del mapa, ya preparado: [hoja] dice si la hoja sustituye a la tarjeta de fase. */
@Suppress("LongParameterList") // un hueco por cada zona de abajo, agrupados para no pasarlos uno a uno
private class PartesInferiores(
    val hoja: Boolean,
    val avisos: @Composable () -> Unit,
    val pildora: @Composable () -> Unit,
    val fase: @Composable () -> Unit,
    val laHoja: @Composable () -> Unit,
    val estadoHoja: EstadoHoja,
    val medidor: @Composable () -> Unit,
)

/**
 * En horizontal: la hoja a la izquierda con los avisos y la píldora encima, y los botones a la derecha. Con una
 * tarjeta de fase en lugar de la hoja, esta ocupa su sitio bajo los avisos y la píldora.
 */
@Composable
private fun ZonaInferiorApaisada(
    contenido: ZonaMapaContenido,
    partes: PartesInferiores,
    laterales: WindowInsets,
) {
    val hoja = partes.hoja
    val medida = medidorZonaInferior(apaisado = true)
    val bordes = laterales.union(insetsSinTeclado().only(WindowInsetsSides.Top))
    Row(Modifier.fillMaxSize().windowInsetsPadding(bordes), verticalAlignment = Alignment.Bottom) {
        if (hoja) {
            val piezas = PiezasZonaInferior(partes.avisos, partes.pildora, null, partes.laHoja, partes.medidor)
            ZonaInferiorElastica(piezas, Modifier.width(ANCHO_HOJA_LATERAL).then(medida.fondo), medida.pildora)
        } else {
            Column(Modifier.width(ANCHO_FASE_LATERAL).then(medida.fondo)) {
                Column(
                    Modifier.padding(horizontal = Espacio.s),
                    verticalArrangement = Arrangement.spacedBy(Espacio.s),
                ) {
                    partes.avisos()
                    Box(Modifier.then(medida.pildora)) { partes.pildora() }
                    Box(Modifier.navigationBarsPadding().padding(bottom = Espacio.s)) { Column { partes.fase() } }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        GrupoDerecho(contenido, Modifier.navigationBarsPadding().padding(end = Espacio.s, bottom = Espacio.s))
    }
}

/**
 * En vertical: la hoja abajo a todo el ancho; sobre ella la píldora con los botones y los avisos. La columna de botones
 * y los avisos se esconden cuando la hoja sube tanto que ya no caben.
 */
@Composable
private fun BoxScope.ZonaInferiorVertical(
    contenido: ZonaMapaContenido,
    partes: PartesInferiores,
    laterales: WindowInsets,
) {
    val hoja = partes.hoja
    val medida = medidorZonaInferior()
    val bordes = laterales.union(insetsSinTeclado().only(WindowInsetsSides.Top))
    val columna = Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(bordes)
    val zona = LocalZonaInferior.current
    if (hoja) {
        val compacta = partes.estadoHoja.compacta
        val botones: (@Composable () -> Unit)? =
            if (compacta || contenido.botones.fijos.isEmpty()) null else ({ GrupoDerecho(contenido, Modifier) })
        val piezas =
            PiezasZonaInferior(
                if (compacta) ({}) else partes.avisos,
                partes.pildora,
                botones,
                partes.laHoja,
                partes.medidor,
            )
        ZonaInferiorElastica(
            piezas,
            columna.then(medida.fondo),
            medida.pildora,
            // Los botones no suben sobre el banner ni el carrete de notas: si no caben sobre la hoja, se esconden.
            topeColumnaPx = { zona?.topeSuperiorPx() ?: 0 },
        )
    } else {
        Column(columna.then(medida.fondo)) {
            Column(Modifier.padding(horizontal = Espacio.s), verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
                partes.avisos()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    // La píldora (con su burbuja) pegada abajo a la izquierda; el coche se mide sobre ella.
                    Box(Modifier.weight(1f).then(medida.pildora), contentAlignment = Alignment.BottomStart) {
                        partes.pildora()
                    }
                    GrupoDerecho(contenido, Modifier)
                }
                Box(Modifier.navigationBarsPadding().padding(bottom = Espacio.s)) { Column { partes.fase() } }
            }
        }
    }
}

/** Lo que la hoja descubre al subir; solo parado se reordena la fila de la salida o se cede el liderazgo. */
@Composable
private fun ExtrasDeLaHoja(
    contenido: ZonaMapaContenido,
    control: ControlDesplegable,
) {
    val horizontal = contenido.vista.horizontal
    // En apaisado no sobra alto: el contenido se desplaza dentro de la hoja.
    val modificador = if (horizontal) Modifier.verticalScroll(rememberScrollState()) else Modifier
    Box(modificador) {
        DesplegableConduccion(
            botones = contenido.botones,
            control = control,
            parado = !contenido.enMarcha,
            compacto = horizontal,
            modifier = Modifier.padding(top = Espacio.xs),
        )
    }
}

/** La burbuja de escucha, justo sobre la píldora de velocidad, que va pegada abajo a la izquierda. */
@Composable
private fun PildoraDelPie(contenido: ZonaMapaContenido) {
    val estado = contenido.estado
    Column(verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
        BurbujaEscucha(contenido.copiloto.estado.escuchando, contenido.copiloto.estado.dialogo)
        PildoraConduccion(
            velocidadKmh = estado.velocidadKmh,
            limiteKmh = estado.limiteKmh,
            alertas = contenido.alertas.panel,
            sinSenal = estado.sinSenalGps,
            limiteDesconocido = estado.limiteDesconocido,
        )
    }
}

/** La hoja de conducción con lo que hace cada uno de sus botones (buscar destino lo hace la barra «¿A dónde?»). */
@Composable
private fun HojaDeLaZona(
    contenido: ZonaMapaContenido,
    confirmacion: ConfirmacionTerminar,
    desplegable: HojaDesplegable?,
) {
    val nav = contenido.navegacion.estado
    // Con el cronómetro o la grabación en marcha la ✕ pide un segundo toque; si no, un toque basta.
    val requiere = terminarPideConfirmacion(nav.control, contenido.crono)
    HojaConduccion(
        DatosHoja(
            contenido.estado,
            nav.control,
            contenido.crono,
            cierreArmado = confirmacion.armada,
            escuchando = contenido.copiloto.estado.escuchando,
        ),
        AccionesHoja(
            onSalir = { confirmacion.pulsar(requiere, contenido.acciones.onSalir) },
            onTerminar = { confirmacion.pulsar(requiere, contenido.navegacion.acciones.onTerminar) },
            onEscuchar = contenido.copiloto.acciones.onEscuchar,
            onTripACero = contenido.navegacion.acciones.onTripACero,
        ),
        desplegable = desplegable,
    )
}

/** El panel de capas (si está abierto) a la izquierda de la columna de botones redondos. */
@Composable
private fun GrupoDerecho(
    contenido: ZonaMapaContenido,
    modifier: Modifier,
) {
    val botones = contenido.botones
    if (botones.fijos.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Espacio.s), verticalAlignment = Alignment.Bottom) {
        if (contenido.menu.actual == MenuMapa.CAPAS) PanelCapas(contenido.estado, contenido.acciones)
        ColumnaBotonesMapa(botones)
    }
}

/**
 * Lo que flota sobre la píldora: el permiso de ubicación si falta, las paradas del
 * guiado, el aviso de mapas actualizados y el de descarga del relieve. Las atribuciones están solo en Ajustes >
 * Acerca de.
 */
@Composable
private fun AvisosDelPie(contenido: ZonaMapaContenido) {
    val vista = contenido.vista
    val acciones = contenido.acciones
    val navegacion = contenido.navegacion
    val nav = navegacion.estado
    val guiando = nav.control as? EstadoNavegacion.Guiando
    var paradasAbiertas by rememberSaveable { mutableStateOf(false) }
    val fichaCalor = contenido.estado.calor.ficha
    if (fichaCalor != null) TarjetaCalor(fichaCalor, acciones.onCerrarCalor)
    contenido.estado.marcador?.let { TarjetaMarcadorMapa(it, acciones.onCerrarMarcador) }
    if (vista.permiso != EstadoPermisoUbicacion.CONCEDIDO) {
        TarjetaPermiso(vista.permiso, acciones.onPedirPermiso, acciones.onAbrirAjustes)
    }
    if (guiando != null && guiando.paradas.isNotEmpty()) {
        ParadasDelGuiado(guiando, navegacion.acciones, paradasAbiertas, vista.horizontal) {
            paradasAbiertas = !paradasAbiertas
        }
    }
    AvisoDelPie(contenido.estado, nav.conduciendo, acciones.onDescartarAviso)
    AvisoRelieveDescargando(
        contenido.estado.datos
            .complemento(Complemento.RELIEVE)
            .descarga,
    )
}

/** Lo que sustituye a la hoja: la tarjeta del punto elegido y la vista previa de rutas, la llegada o el error. */
@Composable
private fun FaseInferior(contenido: ZonaMapaContenido) {
    val navegacion = contenido.navegacion
    val nav = navegacion.estado
    val acciones = contenido.acciones
    val densidad = LocalDensity.current
    val barraInferior = WindowInsets.navigationBars.getBottom(densidad)
    val margen = with(densidad) { (Espacio.s + MARGEN_PUNTO_SOBRE_TARJETA).roundToPx() }
    Column(verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
        nav.puntoElegido?.let {
            val opciones = OpcionesPunto(puedeAnadir = !nav.paradasLlenas)
            TarjetaPunto(
                it,
                opciones,
                navegacion.acciones,
                Modifier.onSizeChanged { tamano ->
                    acciones.onReservaInferiorPunto(tamano.height + barraInferior + margen)
                },
            )
        }
        PanelInferiorNavegacion(nav, navegacion.acciones, contenido.vista.horizontal)
        // Mapa en reposo (sin tarjeta de punto ni vista previa): la bandera verde arranca la conducción.
        val sinFase = esperandoBandera(navegacion) && !hayFaseInferior(nav)
        // Sin permiso de ubicación la bandera no arranca nada: pide el permiso (o abre los ajustes si está bloqueado).
        val permiso = contenido.vista.permiso
        val bandera =
            when {
                !sinFase -> null
                permiso == EstadoPermisoUbicacion.CONCEDIDO -> navegacion.acciones.onEmpezarLibre
                permiso == EstadoPermisoUbicacion.DENEGADO_PERMANENTE -> acciones.onAbrirAjustes
                else -> acciones.onPedirPermiso
            }
        bandera?.let {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { BanderaDeSalida(it) }
        }
    }
}

/** Margen entre el pin del punto elegido y la tarjeta que lo podría tapar. */
private val MARGEN_PUNTO_SOBRE_TARJETA = 24.dp

@Composable
private fun Cargando() {
    Box(Modifier.fillMaxSize().testTag(ETIQUETA_CARGANDO), contentAlignment = Alignment.Center) {
        CargandoWrc(stringResource(R.string.mapa_cargando))
    }
}

/**
 * Sin mapas (o dañados): una tarjeta de carbón, como el resto de tarjetas del mapa, con el estado vacío común
 * (icono ámbar, título, frase y un botón de 48 dp que lleva a Mapas offline).
 */
@Composable
private fun TarjetaMapas(
    danados: Boolean,
    onAbrirMapasOffline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val titulo = if (danados) R.string.mapa_danados_titulo else R.string.mapa_sin_datos_titulo
    val texto = if (danados) R.string.mapa_danados_texto else R.string.mapa_sin_datos_texto
    TarjetaWrc(
        modifier = modifier.padding(Espacio.xl).widthIn(max = ANCHO_MAXIMO_TARJETA_MAPAS),
        variante = VarianteTarjeta.MAPA,
        relleno = 0.dp,
    ) {
        EstadoVacioWrc(
            icono = Iconos.Descarga,
            titulo = stringResource(titulo),
            texto = stringResource(texto),
            etiqueta = if (danados) ETIQUETA_DANADOS else ETIQUETA_SIN_DATOS,
            etiquetaAccion = stringResource(R.string.mapa_sin_datos_boton),
            onAccion = onAbrirMapasOffline,
            variante = if (danados) VarianteVacio.ERROR else VarianteVacio.SIN_MAPAS,
        )
    }
}

private val ANCHO_MAXIMO_TARJETA_MAPAS = 480.dp

/** Lo que pinta la cabecera del mapa, agrupado. */
private class ContenidoCabecera(
    val estado: MapaUiState,
    val acciones: AccionesMapa,
    val navegacion: NavegacionEnMapa,
    val alertas: AlertasUiState,
    val crono: CronoEnCurso?,
    val enMarcha: Boolean,
)

/** Publica el borde de abajo de la cabecera ([coordenadas]) en la medida de la zona inferior, si la hay. */
private fun publicarBorde(
    zona: ZonaInferiorMedida?,
    coordenadas: LayoutCoordinates,
) {
    zona?.cabeceraPx?.intValue = (coordenadas.positionInRoot().y + coordenadas.size.height).roundToInt()
}

/**
 * Arriba: en reposo, la barra «¿A dónde?» a todo el ancho con su lista de resultados; debajo, el carrete de notas de
 * la carretera y el banner de alerta (modo libre) y «Seguir a <destino>» si hay un guiado a medias. Mientras se guía,
 * el banner de maniobra, el carrete de notas y el banner de alerta ocupan esa franja. Con notas en el carrete o en
 * marcha (más de 20 km/h) la barra se esconde (el carrete sube a su sitio): reaparece al tocar el mapa y se vuelve a
 * esconder a los 8 s sin
 * toques, nunca con el campo enfocado, texto escrito, resultados o vista previa abiertos. El aviso de mapas
 * actualizados va abajo ([PieMapa]).
 */
@Composable
private fun CabeceraMapa(
    contenido: ContenidoCabecera,
    barra: EstadoBarraDestino,
    horizontal: Boolean,
    modifier: Modifier = Modifier,
) {
    val estado = contenido.estado
    val navegacion = contenido.navegacion
    val buscar = estado.hayDatos && navegacion.estado.enReposo
    val hayNotas = navegacion.notas.visibles.isNotEmpty()
    // En marcha (el mismo estado que los botones secundarios) la barra no sale sola: solo al tocar el mapa.
    val enMarcha = contenido.enMarcha
    val retenida =
        barraDestinoRetenida(
            enfocada = barra.enfocada,
            hayTexto = navegacion.estado.texto.isNotEmpty(),
            hayBusqueda = navegacion.estado.busqueda !is BusquedaDestino.Inactiva,
            hayVistaPrevia = navegacion.estado.vistaPrevia != null,
        )
    OcultarBarraTrasInactividad(barra, buscar && barraDestinoCuentaAtras(hayNotas, barra.reclamada, retenida, enMarcha))
    LaunchedEffect(buscar) { if (!buscar) barra.ocultar() }
    // Lo que llega esta cabecera de abajo se publica: los botones de la derecha no suben sobre ella.
    val zona = LocalZonaInferior.current
    DisposableEffect(zona) { onDispose { zona?.cabeceraPx?.intValue = 0 } }
    Column(
        modifier
            .fillMaxWidth()
            .onGloballyPositioned { publicarBorde(zona, it) },
        verticalArrangement = Arrangement.spacedBy(Espacio.s),
    ) {
        if (buscar) {
            if (barraDestinoVisible(hayNotas, barra.reclamada, retenida, enMarcha)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    CabeceraBusqueda(
                        navegacion.estado,
                        navegacion.acciones,
                        pedirFoco = barra.focoPendiente,
                        onFocoPedido = { barra.focoPendiente = false },
                    ) { barra.enfocada = it }
                }
                AccesosDestino(
                    estado = navegacion.estado,
                    onElegir = navegacion.acciones.onElegirDestino,
                    inicio = { AccesosCasaYTrabajo(navegacion) },
                )
            }
            ListaDestinos(
                busqueda = navegacion.estado.busqueda,
                onElegir = navegacion.acciones.onElegirDestino,
                horizontal = horizontal,
                anadirParada =
                    navegacion.acciones.onAnadirParada.takeIf {
                        navegacion.estado.puedeAnadirParada && !navegacion.estado.paradasLlenas
                    },
            )
            // Sin búsqueda ni vista previa abiertas: lo que importa de la carretera y, si toca, retomar el guiado.
            if (navegacion.estado.busqueda is BusquedaDestino.Inactiva && navegacion.estado.vistaPrevia == null) {
                CarreteLibre(contenido, horizontal)
            }
            navegacion.estado.seguir?.let {
                TarjetaSeguir(it, navegacion.acciones.onSeguir, navegacion.acciones.onDescartarSeguir)
            }
        }
    }
}

/** Carrete de notas, alerta, cronómetro y aviso sin GPS de la cabecera en reposo. */
@Composable
private fun CarreteLibre(
    contenido: ContenidoCabecera,
    horizontal: Boolean,
) {
    CarreteNotas(contenido.navegacion.notas, compacta = horizontal)
    BannerAlerta(contenido.alertas.aviso, contenido.alertas.frescura, compacto = horizontal)
    CronoSuperior(contenido.crono, compacto = horizontal, estilo = EstiloCrono.LIBRE)
    BandaSinGps()
}

/**
 * Primeros accesos rápidos bajo la barra «¿A dónde?»: «Ir a casa» y «Ir al trabajo», cada uno si está fijado y no hay
 * nada escrito ni abierto.
 */
@Composable
private fun AccesosCasaYTrabajo(navegacion: NavegacionEnMapa) {
    val estado = navegacion.estado
    if (estado.texto.isNotEmpty() || estado.busqueda !is BusquedaDestino.Inactiva || estado.vistaPrevia != null) return
    if (estado.casa == null && estado.trabajo == null) return
    Row(horizontalArrangement = Arrangement.spacedBy(Espacio.s), verticalAlignment = Alignment.CenterVertically) {
        estado.casa?.let { casa ->
            val nombre = stringResource(R.string.navegacion_ui_casa_nombre)
            ChipIconoWrc(
                Iconos.Casa,
                stringResource(R.string.navegacion_ui_ir_a_casa),
                modifier = Modifier.testTag(ETIQUETA_IR_A_CASA),
                onClick = { navegacion.acciones.onElegirDestino(Destino(nombre, casa)) },
            )
        }
        estado.trabajo?.let { trabajo ->
            val nombre = stringResource(R.string.navegacion_ui_trabajo_nombre)
            ChipIconoWrc(
                Iconos.Trabajo,
                stringResource(R.string.navegacion_ui_ir_al_trabajo),
                modifier = Modifier.testTag(ETIQUETA_IR_AL_TRABAJO),
                onClick = { navegacion.acciones.onElegirDestino(Destino(nombre, trabajo)) },
            )
        }
    }
}

/**
 * Aviso de mapas actualizados: tarjeta de carbón abajo, sobre el panel y debajo de todo lo demás (no tapa las notas),
 * que se descarta sola a los 4 s; la X lo cierra antes.
 */
@Composable
private fun AvisoActualizado(
    version: String,
    onCerrar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val alCerrar by rememberUpdatedState(onCerrar)
    LaunchedEffect(version) {
        // Por fotogramas (no con `delay`): el reloj de los fotogramas es el que se adelanta en las pruebas.
        val inicio = withFrameMillis { it }
        var transcurrido = 0L
        while (transcurrido < DURACION_AVISO_MS) transcurrido = withFrameMillis { it } - inicio
        alCerrar()
    }
    TarjetaWrc(
        modifier = modifier.fillMaxWidth().testTag(ETIQUETA_AVISO),
        variante = VarianteTarjeta.MAPA,
        relleno = Espacio.s,
    ) {
        Row(Modifier.padding(start = Espacio.s), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.mapa_aviso_actualizado),
                style = MaterialTheme.typography.bodyMedium,
                color = SobreMapa.texto,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onCerrar, modifier = Modifier.testTag(ETIQUETA_AVISO_CERRAR)) {
                Icon(
                    imageVector = Iconos.Cerrar,
                    contentDescription = stringResource(R.string.mapa_aviso_cerrar),
                    tint = SobreMapa.texto,
                )
            }
        }
    }
}

/** El aviso de mapas actualizados, si toca: solo con datos nuevos y sin conducir. */
@Composable
private fun AvisoDelPie(
    estado: MapaUiState,
    conduciendo: Boolean,
    onDescartar: () -> Unit,
) {
    if (conduciendo) return
    estado.datos.avisoActualizado?.let { AvisoActualizado(it, onDescartar) }
}

/** Banner «Parada 1 de 3» del guiado y, si se toca, la lista para quitar o reordenar las que faltan. */
@Composable
private fun ParadasDelGuiado(
    guiando: EstadoNavegacion.Guiando,
    acciones: AccionesNavegacion,
    abierta: Boolean,
    horizontal: Boolean,
    onAlternar: () -> Unit,
) {
    val siguiente = guiando.paradasHechas + 1
    val total = guiando.paradasHechas + guiando.paradas.size
    if (abierta) {
        ListaParadas(
            paradas = guiando.paradas,
            destino = guiando.destino,
            acciones = acciones,
            primerNumero = siguiente,
            horizontal = horizontal,
        )
    }
    BannerParada(
        numero = siguiente,
        total = total,
        nombre = guiando.paradas.first().nombre,
        abierta = abierta,
        onAlternar = onAlternar,
        modifier = Modifier.widthIn(max = ANCHO_BANNER_PARADA),
    )
}

/** La tarjeta del permiso de ubicación: carbón como el resto de tarjetas del mapa. */
@Composable
private fun TarjetaPermiso(
    permiso: EstadoPermisoUbicacion,
    onPedir: () -> Unit,
    onAbrirAjustes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TarjetaWrc(
        modifier = modifier.fillMaxWidth().testTag(ETIQUETA_PERMISO),
        variante = VarianteTarjeta.MAPA,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Espacio.s)) {
            Text(
                text = stringResource(R.string.permiso_ubicacion_titulo),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text =
                    stringResource(
                        when (permiso) {
                            EstadoPermisoUbicacion.DENEGADO_PERMANENTE -> R.string.permiso_ubicacion_bloqueado
                            EstadoPermisoUbicacion.SOLO_APROXIMADA -> R.string.permiso_ubicacion_aproximada
                            else -> R.string.permiso_ubicacion_texto
                        },
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (permiso == EstadoPermisoUbicacion.DENEGADO_PERMANENTE) {
                Button(
                    onClick = onAbrirAjustes,
                    modifier = Modifier.heightIn(min = ALTO_MINIMO_TACTIL).testTag(ETIQUETA_PERMISO_AJUSTES),
                ) { Text(stringResource(R.string.permiso_ubicacion_ajustes)) }
            } else {
                Button(
                    onClick = onPedir,
                    modifier = Modifier.heightIn(min = ALTO_MINIMO_TACTIL).testTag(ETIQUETA_PERMISO_PEDIR),
                ) { Text(stringResource(R.string.permiso_ubicacion_permitir)) }
            }
        }
    }
}

/**
 * Mide el alto de la zona inferior de conducción desde el borde inferior del mapa: el bloque de la píldora de velocidad
 * (con la burbuja de escucha encima si está; la media y la flecha de exceso van a su lado) y la hoja que tiene debajo.
 * No cuentan los botones de la derecha (quedan fuera de la vertical del coche) ni los avisos de encima (salen un
 * momento y harían saltar la cámara). [fondo] va en la columna entera, pegada abajo, y [pildora] en el bloque de la
 * píldora.
 */
private class MedidorZonaInferior(
    private val zona: ZonaInferiorMedida?,
    private val apaisado: Boolean = false,
) {
    private var fondoPx = 0f
    private var arribaPx = 0f

    val fondo: Modifier =
        Modifier.onGloballyPositioned {
            fondoPx = it.positionInRoot().y + it.size.height
            publicar()
        }

    val pildora: Modifier =
        Modifier.onGloballyPositioned {
            arribaPx = it.positionInRoot().y
            publicar()
        }

    private fun publicar() {
        val alto = (fondoPx - arribaPx).roundToInt()
        if (fondoPx <= 0f || arribaPx <= 0f) return
        // En apaisado se mide solo la esquina de abajo a la izquierda y es para el panel del tramo, no para la cámara.
        val destino = if (apaisado) zona?.izquierdaPx else zona?.medidaPx
        destino?.intValue = alto.coerceAtLeast(0)
    }
}

@Composable
private fun medidorZonaInferior(apaisado: Boolean = false): MedidorZonaInferior {
    val zona = LocalZonaInferior.current
    return remember(zona, apaisado) { MedidorZonaInferior(zona, apaisado) }
}
