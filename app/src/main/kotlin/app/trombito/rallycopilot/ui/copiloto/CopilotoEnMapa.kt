package app.trombito.rallycopilot.ui.copiloto

import app.trombito.rallycopilot.domain.voz.VelocidadHabla
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import app.trombito.rallycopilot.motor.notas.NivelAnticipacion
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import app.trombito.rallycopilot.ui.ajustes.EstadoVozDescarga

/** Callbacks del copiloto en la pantalla de conducción. */
data class AccionesCopiloto(
    val onModo: (ModoCopiloto) -> Unit = {},
    val onElegirVoz: (VozCopiloto) -> Unit = {},
    val onProbarVoz: (VozCopiloto) -> Unit = {},
    val onDescargarVoz: (VozCopiloto) -> Unit = {},
    val onPosponerVoz: () -> Unit = {},
    val onEscuchar: () -> Unit = {},
    val onAnticipacion: (NivelAnticipacion) -> Unit = {},
    val onNotasSimplificadas: (Boolean) -> Unit = {},
    val onVolumenVoz: (Int) -> Unit = {},
    val onEscucharEjemplo: () -> Unit = {},
    val onNotasGrandes: (Boolean) -> Unit = {},
    val onAvisarCruces: (Boolean) -> Unit = {},
    val onAvisarPuentes: (Boolean) -> Unit = {},
    val onAvisarResaltos: (Boolean) -> Unit = {},
    val onAvisarRasantes: (Boolean) -> Unit = {},
    val onAvisarSalidasAutopista: (Boolean) -> Unit = {},
    val onAvisarRotondas: (Boolean) -> Unit = {},
    val onAvisarRadares: (Boolean) -> Unit = {},
    val onAvisarIncidencias: (Boolean) -> Unit = {},
    val onAvisarVelocidad: (Boolean) -> Unit = {},
    /** «Qué canta»: un tipo de aviso (de los 16) se canta y se ve (true) o se silencia (false). */
    val onAvisoVisible: (TipoAviso, Boolean) -> Unit = { _, _ -> },
    /** «Qué canta»: oculta o enseña los radares en el mapa (y en la voz). */
    val onOcultarRadaresMapa: (Boolean) -> Unit = {},
    /** «Qué canta»: oculta o enseña las incidencias en el mapa (y en la voz). */
    val onOcultarIncidenciasMapa: (Boolean) -> Unit = {},
    /** «Qué canta»: enseña (true) o apaga (false) la animación «buscando camino» del mapa. */
    val onMostrarExploracion: (Boolean) -> Unit = {},
    val onVelocidadHabla: (VelocidadHabla) -> Unit = {},
)

/**
 * Estado y acciones del copiloto que la pantalla de mapa pinta: menú de modo del casco, «Qué canta» y diálogo de voz.
 * [vozSharvard] es cómo está la descarga de Sharvard (por defecto, instalada: el diálogo no enseña nada de descarga).
 */
data class CopilotoEnMapa(
    val estado: CopilotoUiState = CopilotoUiState(),
    val acciones: AccionesCopiloto = AccionesCopiloto(),
    val vozSharvard: EstadoVozDescarga = EstadoVozDescarga(),
)
