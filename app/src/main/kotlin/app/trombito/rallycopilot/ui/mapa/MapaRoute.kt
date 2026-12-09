package app.trombito.rallycopilot.ui.mapa

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.comunidad.EstadoSesion
import app.trombito.rallycopilot.domain.navegacion.EstadoNavegacion
import app.trombito.rallycopilot.domain.tramos.CronoEnCurso
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.ui.ajustes.EstadoVozDescarga
import app.trombito.rallycopilot.ui.alertas.AlertasUiState
import app.trombito.rallycopilot.ui.alertas.AlertasViewModel
import app.trombito.rallycopilot.ui.comunidad.AccionesRadio
import app.trombito.rallycopilot.ui.comunidad.RadioViewModel
import app.trombito.rallycopilot.ui.comunidad.SesionViewModel
import app.trombito.rallycopilot.ui.copiloto.AccionesCopiloto
import app.trombito.rallycopilot.ui.copiloto.CopilotoEnMapa
import app.trombito.rallycopilot.ui.copiloto.CopilotoViewModel
import app.trombito.rallycopilot.ui.edicion.AccionesEdicionMapa
import app.trombito.rallycopilot.ui.edicion.EdicionEnMapa
import app.trombito.rallycopilot.ui.edicion.EdicionMapaUiState
import app.trombito.rallycopilot.ui.edicion.EdicionMapaViewModel
import app.trombito.rallycopilot.ui.fuerzas.FuerzasViewModel
import app.trombito.rallycopilot.ui.fuerzas.LocalFuerzaG
import app.trombito.rallycopilot.ui.navegacion.AccionesNavegacion
import app.trombito.rallycopilot.ui.navegacion.NavegacionEnMapa
import app.trombito.rallycopilot.ui.navegacion.NavegacionUiState
import app.trombito.rallycopilot.ui.navegacion.NavegacionViewModel
import app.trombito.rallycopilot.ui.navegacion.PanelGuiado
import app.trombito.rallycopilot.ui.navegacion.notas.AccionNotaMal
import app.trombito.rallycopilot.ui.navegacion.notas.LocalAccionNotaMal
import app.trombito.rallycopilot.ui.navegacion.notas.NotasViewModel
import app.trombito.rallycopilot.ui.navegacion.panelGuiadoMapa
import app.trombito.rallycopilot.ui.theme.LocalTemaOscuro
import app.trombito.rallycopilot.ui.tramos.AccionesSalidaCrono
import app.trombito.rallycopilot.ui.tramos.CronoViewModel
import app.trombito.rallycopilot.ui.tramos.CuentaAtrasPorVoz
import app.trombito.rallycopilot.ui.tramos.LocalAbrirAnalisis
import app.trombito.rallycopilot.ui.tramos.LocalAccionesSalidaCrono
import app.trombito.rallycopilot.ui.tramos.LocalFinDeTramoM
import app.trombito.rallycopilot.ui.tramos.LocalPuestoProvisional
import app.trombito.rallycopilot.ui.tramos.PuestoProvisionalViewModel
import kotlin.math.floor

/**
 * Une los ViewModels (mapa y navegación), el permiso de ubicación y el mapa real con la pantalla sin lógica.
 * [panelGuiado] es el hueco del banner de maniobra y el pie de guiado (por defecto, el panel real con el estilo de
 * maniobras de los ajustes).
 */
@Composable
// Un ViewModel por bloque (mapa, navegación, notas, copiloto, alertas, crono).
@Suppress("LongParameterList", "LongMethod")
fun MapaRoute(
    onAbrirMapasOffline: () -> Unit,
    modifier: Modifier = Modifier,
    onVerAnalisis: ((tramoId: String, pasadaId: Long) -> Unit)? = null,
    onSalir: () -> Unit = {},
    panelGuiado: PanelGuiado? = null,
    viewModel: MapaViewModel = hiltViewModel(),
    navegacionViewModel: NavegacionViewModel = hiltViewModel(),
    notasViewModel: NotasViewModel = hiltViewModel(),
    copilotoViewModel: CopilotoViewModel = hiltViewModel(),
    alertasViewModel: AlertasViewModel = hiltViewModel(),
    cronoViewModel: CronoViewModel = hiltViewModel(),
    edicionViewModel: EdicionMapaViewModel = hiltViewModel(),
    calorViewModel: CalorViewModel = hiltViewModel(),
    notasMapaViewModel: NotasMapaViewModel = hiltViewModel(),
    tramosViewModel: TramosMapaViewModel = hiltViewModel(),
    charlaViewModel: CharlaFantasmasViewModel = hiltViewModel(),
    sesionViewModel: SesionViewModel = hiltViewModel(),
    radioViewModel: RadioViewModel = hiltViewModel(),
    puestoViewModel: PuestoProvisionalViewModel = hiltViewModel(),
    amigoViewModel: FantasmaAmigoViewModel = hiltViewModel(),
    fuerzasViewModel: FuerzasViewModel = hiltViewModel(),
) {
    val estadoBase by viewModel.uiState.collectAsStateWithLifecycle()
    val calor by calorViewModel.estado.collectAsStateWithLifecycle()
    val temaOscuro = LocalTemaOscuro.current
    val estado = remember(estadoBase, temaOscuro, calor) { estadoBase.copy(temaOscuro = temaOscuro, calor = calor) }
    val navegacion by navegacionViewModel.uiState.collectAsStateWithLifecycle()
    // Un solo «en marcha» para toda la pantalla: la capa de calor, los botones y la barra de destino lo comparten.
    val enMarcha = rememberMarchaRapida(estado.velocidadKmh)
    val datosCalor = rememberDatosCalor(calorViewModel, calor, navegacion.control, enMarcha)
    val notas by notasViewModel.uiState.collectAsStateWithLifecycle()
    val copiloto by copilotoViewModel.uiState.collectAsStateWithLifecycle()
    val alertas by alertasViewModel.uiState.collectAsStateWithLifecycle()
    val crono by cronoViewModel.crono.collectAsStateWithLifecycle()
    // Sin `by`: solo el mapa lee lo que dicen los fantasmas, así que su cambio no recompone la raíz.
    val charlaFantasma = charlaViewModel.charla.collectAsStateWithLifecycle()
    // Sin `by`: solo el mapa y la superposición leen la edición y la estela, así que sus cambios no recomponen la raíz.
    val edicion = edicionViewModel.uiState.collectAsStateWithLifecycle()
    val estela = viewModel.estela.collectAsStateWithLifecycle()
    val notasMapa = notasMapaViewModel.notasMapa.collectAsStateWithLifecycle()
    val tramosCamino = tramosViewModel.tramos.collectAsStateWithLifecycle()
    // Sin `by`: los coches del grupo cambian cada pocos segundos y solo el mapa y su panel los leen.
    val sesionActiva = sesionViewModel.activa.collectAsStateWithLifecycle()
    val sesionGlobal = sesionViewModel.global.collectAsStateWithLifecycle()
    val salirJuntos = sesionViewModel.salirJuntos.collectAsStateWithLifecycle()
    // Sin `by`: solo el panel de la salida lee la radio del grupo (quién habla, grabando…).
    val radio = radioViewModel.estado.collectAsStateWithLifecycle()
    // Sin `by`: solo el HUD lo lee (con el estado, no el valor) y la raíz no se recompone cada 10 m.
    val finDeTramoM = tramosViewModel.finDeTramoM.collectAsStateWithLifecycle()
    val banderas = tramosViewModel.banderas.collectAsStateWithLifecycle()
    // Sin `by`: solo el HUD lo lee (con el estado, no el valor) y cambia con cada fijación.
    val puestoProvisional = puestoViewModel.puesto.collectAsStateWithLifecycle()
    val fantasmaAmigo = amigoViewModel.fantasma.collectAsStateWithLifecycle()
    // Sin `by`: solo el medidor G del panel lo lee (cambia ~10 veces por segundo) y la raíz no se recompone.
    val fuerzaG = fuerzasViewModel.actual.collectAsStateWithLifecycle()
    // El bocadillo de una curva, un aviso o una bandera tocados lo monta el ViewModel de alertas con lo pintado.
    LaunchedEffect(alertasViewModel, notasMapa, banderas) {
        snapshotFlow { notasMapa.value to banderas.value }
            .collect { (n, b) -> alertasViewModel.actualizarTocables(n, b) }
    }
    val permiso = rememberPermisoUbicacion()
    EfectosDelMapa(permiso.estado, estado, navegacion, viewModel, navegacionViewModel)
    // Sin `by`: solo el mapa lee la reserva, así que su cambio no recompone la raíz.
    val reservaPuntoPx = remember { mutableIntStateOf(0) }
    val ruta = rutaParaMapa(navegacion)
    val panel = panelGuiado ?: remember { panelGuiadoMapa() }

    val salida = remember(cronoViewModel) { AccionesSalidaCrono(cronoViewModel::decir, cronoViewModel::darSalida) }
    // Las acciones y los bloques derivados se recuerdan: con instancias nuevas en cada fijación nada se podría saltar.
    val accionesDelMapa =
        rememberAccionesDelMapa(
            viewModel,
            alertasViewModel,
            permiso,
            reservaPuntoPx,
            onAbrirMapasOffline,
            onSalir,
            calorViewModel,
        )
    val accionesNav = remember(navegacionViewModel) { accionesNavegacion(navegacionViewModel) }
    val accionesCop = remember(copilotoViewModel) { accionesCopiloto(copilotoViewModel) }
    val navegacionEnMapa =
        remember(navegacion, accionesNav, panel, notas) { NavegacionEnMapa(navegacion, accionesNav, panel, notas) }
    val copilotoEnMapa =
        remember(copiloto, accionesCop, estado.datos) {
            CopilotoEnMapa(copiloto, accionesCop, EstadoVozDescarga.de(estado.datos))
        }
    val accionesSesion =
        remember(sesionViewModel) {
            AccionesPanelSesion(sesionViewModel::onTerminar, sesionViewModel::onReordenar, sesionViewModel::onCeder)
        }
    val accionesSalirJuntos =
        remember(sesionViewModel) { AccionesSalirJuntos(sesionViewModel::onSalirJuntos, sesionViewModel::onFalloVisto) }
    val accionesRadio = remember(radioViewModel) { AccionesRadio(radioViewModel::onPulsar, radioViewModel::onSoltar) }
    val accionNotaMal = remember(notasViewModel) { AccionNotaMal(notasViewModel::anotarNotaMal) }
    CompositionLocalProvider(
        LocalAbrirAnalisis provides onVerAnalisis,
        LocalAccionesSalidaCrono provides salida,
        LocalAccionNotaMal provides accionNotaMal,
        LocalFinDeTramoM provides finDeTramoM,
        LocalFuerzaG provides fuerzaG,
        LocalPuestoProvisional provides puestoProvisional,
    ) {
        MapaScreen(
            estado = estado,
            vista = EstadoVistaMapa(permiso = permiso.estado, siguiendo = estado.siguiendo),
            acciones = accionesDelMapa,
            enMarcha = enMarcha,
            mapa = { estiloJson, modificador ->
                VistaMapa(
                    estiloJson = estiloJson,
                    posicion = estado.posicionMostrada,
                    camara =
                        camaraVistaMapa(
                            viewModel,
                            alertasViewModel,
                            navegacionViewModel,
                            edicionViewModel,
                            calorViewModel,
                        ),
                    preferencias =
                        preferenciasVista(estado, ruta, alertas, edicion.value.marcadores, estela.value)
                            .copy(
                                reservaPuntoPx = reservaPuntoPx.intValue,
                                fantasmas = fantasmasConAmigo(fantasmasDelCrono(crono), fantasmaAmigo.value),
                                charlaFantasma = charlaFantasma.value,
                                calor = datosCalor,
                                notasMapa = notasMapa.value,
                                // Con la capa de calor (mapa de reposo) los tramos no se pintan.
                                tramos = if (datosCalor == null) tramosCamino.value else emptyList(),
                                cochesGrupo = rememberCochesGrupo(sesionActiva.value),
                            ),
                    modifier = modificador,
                )
            },
            modifier = modifier,
            navegacion = navegacionEnMapa,
            copiloto = copilotoEnMapa,
            alertas = alertas,
            crono = crono,
            sesion =
                SesionEnMapa(
                    activa = sesionActiva.value,
                    radio = radio.value,
                    accionesRadio = accionesRadio,
                    acciones = accionesSesion,
                    fallo = sesionGlobal.value.fallo,
                    salirJuntos = salirJuntos.value,
                    accionesSalirJuntos = accionesSalirJuntos,
                ),
            superposicion = {
                SuperposicionDelMapa(
                    UiSuperposicion(copiloto, crono, edicion.value, navegacion.control),
                    navegacionViewModel,
                    edicionViewModel,
                    copilotoViewModel,
                )
                // La ruta pasa por comunidades sin mapas: aviso con «Descargar» (parado), entre las tarjetas y la hoja.
                AvisoRegionRuta(
                    ruta = navegacion.rutaEnMapa?.puntos,
                    visible = !enMarcha,
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .padding(start = MARGEN_AVISO_REGION_INICIO, end = MARGEN_AVISO_REGION_FIN),
                )
            },
        )
    }
}

/** Los otros coches de la salida en vivo listos para el mapa; se recalculan solo si cambia la sesión. */
@Composable
private fun rememberCochesGrupo(activa: EstadoSesion.Activa?): List<CocheGrupoMapa> {
    val recursos = LocalContext.current.resources
    return remember(activa, recursos) { cochesParaMapa(activa, recursos) }
}

@Composable
private fun camaraVistaMapa(
    viewModel: MapaViewModel,
    alertas: AlertasViewModel,
    navegacion: NavegacionViewModel,
    edicion: EdicionMapaViewModel,
    calor: CalorViewModel,
) = remember(viewModel, alertas, navegacion, edicion, calor) {
    CamaraVistaMapa(
        inicial = viewModel.camaraGuardada,
        onCambio = viewModel::onCamara,
        onSeguimientoPerdido = viewModel::onSeguimientoPerdido,
        onZoomManual = viewModel::onZoomManual,
        // Tocar el mapa fuera de un elemento con bocadillo cierra también la tarjeta del punto elegido.
        onSeleccion = { seleccion ->
            alertas.onSeleccionar(seleccion)
            if (seleccion == null) navegacion.cerrarPunto()
        },
        onToqueDiagnostico = alertas::registrarToque,
        onMantenerPulsado = navegacion::onMantenerPulsado,
        onToqueNota = edicion::onTocarNota,
        onToqueCalor = calor::onFicha,
    )
}.conArranque()

private fun preferenciasVista(
    estado: MapaUiState,
    ruta: RutaEnMapa?,
    alertas: AlertasUiState,
    notas: List<MarcadorNota>,
    estela: List<List<PuntoGeo>>,
) = PreferenciasVistaMapa(
    siguiendo = estado.siguiendo,
    relieve = estado.relieve,
    icono = estado.icono,
    orientacion = estado.orientacion,
    zoomObjetivo = estado.zoomObjetivo,
    ruta = ruta,
    incidencias = alertas.marcadores,
    radares = alertas.radares,
    bocadillo = alertas.bocadillo,
    notas = notas,
    estela = estela,
)

/**
 * Los fantasmas solo se ven con un tramo o un subtramo vivo (sin resultado de meta) y una pasada de referencia con la
 * que correr: el récord y, en un tramo con varias pasadas, también la media; el del subtramo es solo el de la mejor
 * pasada por ese trozo.
 */
internal fun fantasmasDelCrono(crono: CronoEnCurso?): List<FantasmaEnCurso> =
    crono
        ?.takeIf { it.resultado == null }
        ?.segmento
        ?.takeIf { it.hayReferencia }
        ?.fantasmas
        .orEmpty()

/** La ruta del guiado o de la vista previa lista para pintar; conserva la instancia mientras no cambien los puntos. */
@Composable
private fun rutaParaMapa(navegacion: NavegacionUiState): RutaEnMapa? {
    val ruta = navegacion.rutaEnMapa
    val destino = navegacion.destinoEnMapa
    val encuadrar = navegacion.encuadrar
    val paradas = navegacion.marcadoresParada
    val elegido = navegacion.puntoElegido?.punto
    val vacia = listOf(ruta, destino, elegido).all { it == null } && paradas.isEmpty()
    val recorrido = recorridoDeLaRuta(navegacion.control)
    return remember(ruta, destino, encuadrar, paradas, elegido, recorrido) {
        if (vacia) null else RutaEnMapa(ruta?.puntos.orEmpty(), encuadrar, destino, paradas, elegido, recorrido)
    }
}

/**
 * Metros recorridos de la ruta guiada, en escalones de [ESCALON_RECORRIDO_M] para no redibujar la línea con cada
 * fijación; 0 sin guiado o mientras se recalcula (el progreso aún es el de la ruta anterior).
 */
internal fun recorridoDeLaRuta(control: EstadoNavegacion): Double {
    val guiando = control as? EstadoNavegacion.Guiando
    val progreso = guiando?.progreso?.progresoM
    return if (guiando == null || progreso == null || guiando.recalculando) {
        0.0
    } else {
        floor(progreso / ESCALON_RECORRIDO_M) * ESCALON_RECORRIDO_M
    }
}

private val MARGEN_AVISO_REGION_INICIO = 16.dp
private val MARGEN_AVISO_REGION_FIN = 84.dp
private const val ESCALON_RECORRIDO_M = 20.0
