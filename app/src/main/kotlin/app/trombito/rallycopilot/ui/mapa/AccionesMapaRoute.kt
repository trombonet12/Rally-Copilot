package app.trombito.rallycopilot.ui.mapa

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.remember
import app.trombito.rallycopilot.ui.alertas.AlertasViewModel
import app.trombito.rallycopilot.ui.copiloto.AccionesCopiloto
import app.trombito.rallycopilot.ui.copiloto.CopilotoViewModel
import app.trombito.rallycopilot.ui.navegacion.AccionesNavegacion
import app.trombito.rallycopilot.ui.navegacion.NavegacionViewModel

internal fun accionesCopiloto(vm: CopilotoViewModel) =
    AccionesCopiloto(
        onModo = vm::onModo,
        onElegirVoz = vm::onElegirVoz,
        onProbarVoz = vm::onProbarVoz,
        onDescargarVoz = vm::onDescargarVoz,
        onPosponerVoz = vm::onPosponerVoz,
        onEscuchar = vm::onEscuchar,
        onAnticipacion = vm::onAnticipacion,
        onNotasSimplificadas = vm::onNotasSimplificadas,
        onVolumenVoz = vm::onVolumenVoz,
        onEscucharEjemplo = vm::onEscucharEjemplo,
        onNotasGrandes = vm::onNotasGrandes,
        onAvisarCruces = vm::onAvisarCruces,
        onAvisarPuentes = vm::onAvisarPuentes,
        onAvisarResaltos = vm::onAvisarResaltos,
        onAvisarRasantes = vm::onAvisarRasantes,
        onAvisarSalidasAutopista = vm::onAvisarSalidasAutopista,
        onAvisarRotondas = vm::onAvisarRotondas,
        onAvisarRadares = vm::onAvisarRadares,
        onAvisarIncidencias = vm::onAvisarIncidencias,
        onAvisarVelocidad = vm::onAvisarVelocidad,
        onVelocidadHabla = vm::onVelocidadHabla,
        onAvisoVisible = vm::onAvisoVisible,
        onOcultarRadaresMapa = vm::onOcultarRadaresMapa,
        onOcultarIncidenciasMapa = vm::onOcultarIncidenciasMapa,
        onMostrarExploracion = vm::onMostrarExploracion,
    )

internal fun accionesMapa(
    viewModel: MapaViewModel,
    permiso: PermisoUbicacionUi,
    alertas: AlertasViewModel,
    reservaPuntoPx: MutableIntState,
) = AccionesMapa(
    onCapa = viewModel::onCapa,
    onRelieve = viewModel::onRelieve,
    onOrientacion = viewModel::onOrientacion,
    onRecentrar = viewModel::onRecentrar,
    onPedirPermiso = permiso.pedir,
    onAbrirAjustes = permiso.abrirAjustes,
    onDescartarAviso = viewModel::onDescartarAviso,
    onCerrarIncidencia = { alertas.onSeleccionar(null) },
    onReservaInferiorPunto = { reservaPuntoPx.intValue = it },
)

internal fun accionesNavegacion(vm: NavegacionViewModel) =
    AccionesNavegacion(
        onTexto = vm::onTexto,
        onElegirDestino = vm::elegirDestino,
        onCancelar = vm::cancelar,
        onPerfil = vm::elegirPerfil,
        onHabitual = vm::elegirHabitual,
        onEmpezar = vm::empezar,
        onTerminar = vm::terminar,
        onSeguir = vm::seguirPendiente,
        onDescartarSeguir = vm::descartarSeguir,
        onIrAqui = vm::irAqui,
        onAnadirParadaDelPunto = vm::anadirParadaDelPunto,
        onFijarCasa = vm::fijarCasaDelPunto,
        onFijarTrabajo = vm::fijarTrabajoDelPunto,
        onEmpezarLibre = vm::empezarLibreConBandera,
        onAbrirBusqueda = vm::abrirBusquedaGuiando,
        onTripACero = vm::reiniciarTrip,
        onCerrarBusqueda = vm::cerrarBusquedaGuiando,
        onCerrarPunto = vm::cerrarPunto,
        onAnadirParada = vm::anadirParada,
        onReintentar = vm::reintentarRutas,
        onQuitarParada = vm::quitarParada,
        onMoverParada = vm::moverParada,
    )

/** Las acciones de la pantalla del mapa, recordadas: con instancias nuevas en cada fijación nada se podría saltar. */
@Composable
@Suppress("LongParameterList") // ViewModels, permiso, reserva y las dos salidas de la pantalla
internal fun rememberAccionesDelMapa(
    viewModel: MapaViewModel,
    alertas: AlertasViewModel,
    permiso: PermisoUbicacionUi,
    reservaPuntoPx: MutableIntState,
    onAbrirMapasOffline: () -> Unit,
    onSalir: () -> Unit,
    calor: CalorViewModel,
    onCerrarMarcador: () -> Unit,
): AccionesMapa =
    remember(
        viewModel,
        alertas,
        permiso.pedir,
        permiso.abrirAjustes,
        onAbrirMapasOffline,
        onSalir,
        calor,
        onCerrarMarcador,
    ) {
        accionesMapa(viewModel, permiso, alertas, reservaPuntoPx)
            .copy(
                onAbrirMapasOffline = onAbrirMapasOffline,
                onSalir = onSalir,
                onCalor = calor::onActivo,
                onModoCalor = calor::onModo,
                onCerrarCalor = calor::onCerrarFicha,
                onCerrarMarcador = onCerrarMarcador,
            )
    }
