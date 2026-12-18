package app.trombito.rallycopilot.ui.mapa

import android.widget.Toast
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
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
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.velocidad.Fijacion
import app.trombito.rallycopilot.ui.ajustes.EstadoVozDescarga
import app.trombito.rallycopilot.ui.alertas.AlertasUiState
import app.trombito.rallycopilot.ui.alertas.AlertasViewModel
import app.trombito.rallycopilot.ui.alertas.RadaresUi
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
    exploracionViewModel: ExploracionViewModel = hiltViewModel(),
    caosViewModel: ModoCaosViewModel = hiltViewModel(),
) {
    val estadoBase by viewModel.uiState.collectAsStateWithLifecycle()
    val calor by calorViewModel.estado.collectAsStateWithLifecycle()
    val temaOscuro = LocalTemaOscuro.current
    // La tarjeta del fantasma o del coche del grupo tocado: la pone el toque del mapa y la cierra su X o otro toque.
    // Sobrevive al giro de pantalla (hasta que el mapa vuelva a pintar el marcador, enseña lo último que dijo).
    val fichaMarcador =
        rememberSaveable(stateSaver = GuardarFichaMarcador) { mutableStateOf<FichaMarcador?>(null) }
    val marcador = fichaMarcador.value
    val cerrarMarcador = remember(fichaMarcador) { { fichaMarcador.value = null } }
    // La tarjeta se cierra sola a los pocos segundos (el mapa no lleva rótulos fijos: la información sale al tocar).
    CierreAutomaticoFicha(marcador, cerrarMarcador)
    val estado =
        remember(estadoBase, temaOscuro, calor, marcador) {
            estadoBase.copy(temaOscuro = temaOscuro, calor = calor, marcador = marcador)
        }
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
    // Los fantasmas de los miembros del grupo con pasada en la celda y lo que el rótulo y la tarjeta necesitan de mí.
    val fantasmasGrupo = amigoViewModel.fantasmas.collectAsStateWithLifecycle()
    val referenciaGrupo = amigoViewModel.referencia.collectAsStateWithLifecycle()
    // Sin `by`: solo el mapa lee la animación «buscando camino» (cambia varias veces por segundo mientras se anima).
    val exploracion = exploracionViewModel.entrada.collectAsStateWithLifecycle()
    // Sin `by`: solo el mapa lee el modo caos (easter egg: todas las pasadas del tramo a la vez).
    val caos = caosViewModel.estado.collectAsStateWithLifecycle()
    AvisosDelCaos(caosViewModel)
    // Sin `by`: solo el medidor G del panel lo lee (cambia ~10 veces por segundo) y la raíz no se recompone.
    val fuerzaG = fuerzasViewModel.actual.collectAsStateWithLifecycle()
    // El bocadillo de una curva, un aviso o una bandera tocados lo monta el ViewModel de alertas con lo pintado.
    LaunchedEffect(alertasViewModel, notasMapa, banderas) {
        snapshotFlow { notasMapa.value to banderas.value }
            .collect { (n, b) -> alertasViewModel.actualizarTocables(n, b) }
    }
    val permiso = rememberPermisoUbicacion()
    EfectosDelMapa(permiso.estado, estado, navegacion, viewModel, navegacionViewModel)
    // La animación de búsqueda sigue a la navegación y a la posición; el ViewModel decide qué enseña y cuándo.
    // Con el ajuste «Búsqueda» apagado la situación va vacía: el ViewModel ni explora ni calcula el camino probable.
    val mostrarBusqueda = copiloto.mostrarExploracion
    val situacion =
        remember(navegacion, estado.posicion, mostrarBusqueda) {
            if (mostrarBusqueda) situacionBusqueda(navegacion, estado.posicion) else SituacionBusqueda()
        }
    LaunchedEffect(exploracionViewModel, situacion) { exploracionViewModel.alCambiar(situacion) }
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
            onCerrarMarcador = cerrarMarcador,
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
                            fichaMarcador,
                            caosViewModel,
                            exploracionViewModel,
                        ),
                    preferencias =
                        preferenciasVista(estado, ruta, alertas, edicion.value.marcadores, estela.value)
                            .copy(
                                reservaPuntoPx = reservaPuntoPx.intValue,
                                fichaMarcadorAbierta = estado.marcador != null,
                                fantasmas =
                                    caos.value.fantasmasVisibles(
                                        fantasmasConAmigos(fantasmasDelCrono(crono), fantasmasGrupo.value),
                                    ),
                                jugadorFantasmas =
                                    referenciaJugadorFantasmas(crono, estado.posicion, referenciaGrupo.value),
                                exploracion = exploracion.value,
                                mostrarExploracion = copiloto.mostrarExploracion,
                                charlaFantasma = caos.value.charlaVisible(charlaFantasma.value),
                                calor = datosCalor,
                                notasMapa = notasMapa.value,
                                // «Qué canta»: radares e incidencias apagados tampoco se pintan en el mapa.
                                incidencias =
                                    if (copiloto.ocultarIncidenciasMapa || !copiloto.avisarIncidencias) {
                                        emptyList()
                                    } else {
                                        alertas.marcadores
                                    },
                                radares =
                                    if (copiloto.ocultarRadaresMapa || !copiloto.avisarRadares) {
                                        RadaresUi()
                                    } else {
                                        alertas.radares
                                    },
                                // Con la capa de calor (mapa de reposo) los tramos no se pintan.
                                tramos = if (datosCalor == null) tramosCamino.value else emptyList(),
                                cochesGrupo = rememberCochesGrupo(sesionActiva.value, estado.posicion),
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

/** Guarda la tarjeta de marcador abierta (o ninguna) como una lista plana de textos y números para el giro. */
internal val GuardarFichaMarcador: Saver<FichaMarcador?, Any> =
    Saver(
        save = { ficha ->
            if (ficha == null) {
                emptyList<Any>()
            } else {
                listOf<Any>(ficha.titulo, ficha.inicial, ficha.color, ficha.clave) +
                    ficha.filas.flatMap { listOf(it.etiqueta, it.valor) }
            }
        },
        restore = { guardado ->
            val datos = (guardado as? List<*>).orEmpty()
            if (datos.size < CAMPOS_FICHA_GUARDADOS) {
                null
            } else {
                FichaMarcador(
                    titulo = datos[0] as String,
                    inicial = datos[1] as String,
                    color = datos[2] as Int,
                    filas =
                        datos
                            .drop(CAMPOS_FICHA_GUARDADOS)
                            .chunked(2)
                            .map { FilaFicha(it[0] as String, it[1] as String) },
                    clave = datos[3] as String,
                )
            }
        },
    )

/** Titulo, inicial, color y clave: lo que va delante de las filas en la lista guardada de [GuardarFichaMarcador]. */
private const val CAMPOS_FICHA_GUARDADOS = 4

/** Los avisos del modo caos (activado, apagado, sin pasadas) como un aviso breve de la propia pantalla. */
@Composable
private fun AvisosDelCaos(caos: ModoCaosViewModel) {
    val contexto = LocalContext.current
    LaunchedEffect(caos, contexto) {
        caos.eventos.collect { evento ->
            val texto =
                when (evento) {
                    EventoCaos.ACTIVADO -> R.string.easter_caos_activado
                    EventoCaos.DESACTIVADO -> R.string.easter_caos_desactivado
                    EventoCaos.SIN_PASADAS -> R.string.easter_caos_sin_pasadas
                }
            Toast.makeText(contexto, texto, Toast.LENGTH_SHORT).show()
        }
    }
}

/**
 * Los otros coches de la salida en vivo listos para el mapa; se recalculan si cambia la sesión y también cuando te
 * mueves: el rótulo de cada coche lleva su distancia a ti (delante o detrás), que depende de tu posición y tu rumbo.
 */
@Composable
private fun rememberCochesGrupo(
    activa: EstadoSesion.Activa?,
    posicion: Fijacion?,
): List<CocheGrupoMapa> {
    val recursos = LocalContext.current.resources
    val jugador = ReferenciaJugador(posicion?.punto, posicion?.rumboGrados)
    return remember(activa, recursos, jugador) { cochesParaMapa(activa, recursos, jugador) }
}

/**
 * Dónde está el jugador respecto a los fantasmas: su posición y rumbo, sus metros en el tramo (los mismos para el
 * récord y la media) y la diferencia de tiempo del cronómetro con cada uno; lo del grupo ([grupo], metros en la celda y
 * diferencia con cada miembro) manda donde exista. Sin tramo vivo solo lleva la posición.
 */
internal fun referenciaJugadorFantasmas(
    crono: CronoEnCurso?,
    posicion: Fijacion?,
    grupo: ReferenciaJugador?,
): ReferenciaJugador {
    val segmento = crono?.segmento
    val propia =
        ReferenciaJugador(
            punto = posicion?.punto,
            rumboGrados = posicion?.rumboGrados,
            progresoM =
                segmento
                    ?.let { mapOf(TipoFantasma.RECORD to it.progresoM, TipoFantasma.MEDIA to it.progresoM) }
                    .orEmpty(),
            deltaMs =
                segmento
                    ?.let { mapOf(TipoFantasma.RECORD to it.deltaMs, TipoFantasma.MEDIA to it.deltaMediaMs) }
                    .orEmpty(),
        )
    return propia.mas(grupo)
}

@Suppress("LongParameterList") // un ViewModel por tipo de toque del mapa
@Composable
private fun camaraVistaMapa(
    viewModel: MapaViewModel,
    alertas: AlertasViewModel,
    navegacion: NavegacionViewModel,
    edicion: EdicionMapaViewModel,
    calor: CalorViewModel,
    marcador: MutableState<FichaMarcador?>,
    caos: ModoCaosViewModel,
    exploracion: ExploracionViewModel,
) = remember(viewModel, alertas, navegacion, edicion, calor, marcador, caos, exploracion) {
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
        // Tocar el mapa durante la animación «buscando camino» la salta: la ruta aparece al instante.
        onToqueDiagnostico = { linea ->
            exploracion.saltar()
            alertas.registrarToque(linea)
        },
        onMantenerPulsado = navegacion::onMantenerPulsado,
        onToqueNota = edicion::onTocarNota,
        onToqueCalor = calor::onFicha,
        onToqueMarcador = { marcador.value = it },
        onToquePuck = caos::alTocarPuck,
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
    opcionesMarcador = estado.opcionesMarcador,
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
    val recorte = remember { RecorteRuta() }
    val recorrido = recorte.recorridoDe(navegacion.control)
    return remember(ruta, destino, encuadrar, paradas, elegido, recorrido) {
        if (vacia) null else RutaEnMapa(ruta?.puntos.orEmpty(), encuadrar, destino, paradas, elegido, recorrido)
    }
}

/**
 * Metros de ruta ya recorridos hasta [progreso], en escalones de [ESCALON_RECORRIDO_M] (hacia atrás) para no redibujar
 * la línea con cada fijación; 0 sin guiado o mientras se recalcula (el progreso aún es el de la ruta anterior).
 */
internal fun recorridoDeLaRuta(control: EstadoNavegacion): Double = RecorteRuta().recorridoDe(control)

/**
 * Dónde se recorta la línea roja de la ruta. El progreso sale de la última fijación, pero el icono del coche (el
 * `LocationComponent`) la alcanza animado durante el intervalo hasta la siguiente: en cada instante está entre la
 * fijación anterior y la última. Recortar en la última lo adelanta (la línea se borraba por delante del icono, más
 * cuanto más rápido o más lento va el emulador); se recorta en la ANTERIOR, que el icono ya ha dejado atrás, así queda
 * justo bajo él y nunca por delante. Con estado (la fijación anterior): una instancia por composición. Es idempotente:
 * repetir el mismo estado no mueve la referencia.
 */
internal class RecorteRuta {
    private var ultimoM: Double? = null
    private var previoM: Double? = null

    fun recorridoDe(control: EstadoNavegacion): Double {
        val guiando = control as? EstadoNavegacion.Guiando
        val progreso = guiando?.progreso?.progresoM
        if (guiando == null || progreso == null || guiando.recalculando) {
            ultimoM = null
            previoM = null
            return 0.0
        }
        if (ultimoM == null) {
            ultimoM = progreso
        } else if (progreso != ultimoM) {
            previoM = ultimoM
            ultimoM = progreso
        }
        val corte = minOf(progreso, previoM ?: progreso)
        return floor(corte / ESCALON_RECORRIDO_M) * ESCALON_RECORRIDO_M
    }
}

private val MARGEN_AVISO_REGION_INICIO = 16.dp
private val MARGEN_AVISO_REGION_FIN = 84.dp
private const val ESCALON_RECORRIDO_M = 5.0
