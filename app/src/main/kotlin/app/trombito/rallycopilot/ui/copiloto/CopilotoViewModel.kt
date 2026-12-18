package app.trombito.rallycopilot.ui.copiloto

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.domain.ajustes.AjustesConduccion
import app.trombito.rallycopilot.domain.ajustes.RepositorioAjustesConduccion
import app.trombito.rallycopilot.domain.ajustes.fijarMostrarExploracion
import app.trombito.rallycopilot.domain.ajustes.fijarOcultarIncidenciasMapa
import app.trombito.rallycopilot.domain.ajustes.fijarOcultarRadaresMapa
import app.trombito.rallycopilot.domain.datos.RepositorioDatosMapa
import app.trombito.rallycopilot.domain.escucha.ControlOrdenes
import app.trombito.rallycopilot.domain.escucha.DialogoVoz
import app.trombito.rallycopilot.domain.voz.Locutor
import app.trombito.rallycopilot.domain.voz.VelocidadHabla
import app.trombito.rallycopilot.domain.voz.VozCopiloto
import app.trombito.rallycopilot.motor.datos.Complemento
import app.trombito.rallycopilot.motor.notas.NivelAnticipacion
import app.trombito.rallycopilot.motor.notas.TipoAviso
import app.trombito.rallycopilot.motor.voz.ModoCopiloto
import app.trombito.rallycopilot.ui.ajustes.decirEjemplo
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/**
 * Estado del copiloto en la pantalla de conducción: el modo, la voz elegida (null = sin elegir) y si hay que
 * preguntarla.
 * Mientras los ajustes no se han leído ([cargado] falso) no se pregunta nada, para que el diálogo no parpadee.
 */
@Immutable
data class CopilotoUiState(
    val cargado: Boolean = false,
    val modo: ModoCopiloto = ModoCopiloto.POR_DEFECTO,
    val voz: VozCopiloto? = null,
    /** El usuario cerró el diálogo con atrás: no se vuelve a preguntar hasta la próxima apertura del mapa. */
    val vozPospuesta: Boolean = false,
    /** El copiloto está escuchando una orden de voz (el micrófono late). */
    val escuchando: Boolean = false,
    /** Ajustes rápidos del mapa: cuánto antes se canta la nota, notas simplificadas y volumen propio de la voz. */
    val anticipacion: NivelAnticipacion = NivelAnticipacion.NORMAL,
    val notasSimplificadas: Boolean = false,
    val volumenVoz: Int = AjustesConduccion.VOLUMEN_VOZ_NORMAL,
    /** Modo roadbook: la pantalla de conducción enseña las notas enormes y casi nada de mapa. */
    val notasGrandes: Boolean = false,
    /** Indicaciones que se dicen y se ven (cruces, puentes, autopista, rotondas); cruces y puentes apagados. */
    val avisarCruces: Boolean = false,
    val avisarPuentes: Boolean = false,
    val avisarResaltos: Boolean = true,
    val avisarRasantes: Boolean = true,
    val avisarSalidasAutopista: Boolean = true,
    val avisarRotondas: Boolean = true,
    /** Familias de avisos que se dicen por voz y lo deprisa que habla el copiloto (todo encendido y normal). */
    val avisarRadares: Boolean = true,
    val avisarIncidencias: Boolean = true,
    val avisarVelocidad: Boolean = true,
    /** Tipos de aviso que el usuario silenció desde «Qué canta» (ni se dicen ni se ven): los demás se cantan. */
    val tiposAvisoOcultos: Set<TipoAviso> = emptySet(),
    /** Radares e incidencias fuera del mapa (sus capas no se pintan); aparte de si se avisan por voz. */
    val ocultarRadaresMapa: Boolean = false,
    val ocultarIncidenciasMapa: Boolean = false,
    /** La animación «buscando camino» del mapa (exploración al calcular rutas y camino probable en libre). */
    val mostrarExploracion: Boolean = true,
    val velocidadHabla: VelocidadHabla = VelocidadHabla.NORMAL,
    /** Lo último que se oyó y respondió en esta apertura del mapa (para la burbuja de escucha); null si nada aún. */
    val dialogo: DialogoVoz? = null,
) {
    /** Hay que enseñar el diálogo «Elige la voz del copiloto». */
    val pedirVoz: Boolean get() = cargado && voz == null && !vozPospuesta
}

/** Presentación del selector de modo y del diálogo de voz del primer uso. */
@HiltViewModel
@Suppress("TooManyFunctions") // un método por acción de la hoja del copiloto
class CopilotoViewModel
    @Inject
    constructor(
        private val repositorio: RepositorioAjustesConduccion,
        private val locutor: Locutor,
        private val ordenes: ControlOrdenes,
        private val datos: RepositorioDatosMapa,
    ) : ViewModel() {
        private val pospuesta = MutableStateFlow(false)

        /**
         * Las escrituras de los ajustes leen y guardan la fila entera: una detrás de otra (el chip de radares cambia
         * dos campos seguidos) no pueden pisarse, así que van en cola, en el orden en que se piden.
         */
        private val escritura = Mutex()

        /** La escucha que ya estaba resuelta al abrir el mapa: no se enseña otra vez. */
        private val dialogoPrevio = ordenes.dialogo.value?.id

        val uiState: StateFlow<CopilotoUiState> =
            combine(
                repositorio.ajustes,
                pospuesta,
                ordenes.escuchando,
                ordenes.dialogo,
            ) { ajustes, aplazada, escuchando, dialogo ->
                CopilotoUiState(
                    cargado = true,
                    modo = ajustes.modoCopiloto,
                    voz = ajustes.voz,
                    vozPospuesta = aplazada,
                    escuchando = escuchando,
                    anticipacion = ajustes.anticipacion,
                    notasSimplificadas = ajustes.notasSimplificadas,
                    volumenVoz = ajustes.volumenVoz,
                    notasGrandes = ajustes.notasGrandes,
                    avisarCruces = ajustes.avisarCruces,
                    avisarPuentes = ajustes.avisarPuentes,
                    avisarResaltos = ajustes.avisarResaltos,
                    avisarRasantes = ajustes.avisarRasantes,
                    avisarSalidasAutopista = ajustes.avisarSalidasAutopista,
                    avisarRotondas = ajustes.avisarRotondas,
                    avisarRadares = ajustes.avisarRadares,
                    avisarIncidencias = ajustes.avisarIncidencias,
                    avisarVelocidad = ajustes.avisarVelocidad,
                    tiposAvisoOcultos = ajustes.tiposAvisoOcultos,
                    ocultarRadaresMapa = ajustes.ocultarRadaresMapa,
                    ocultarIncidenciasMapa = ajustes.ocultarIncidenciasMapa,
                    mostrarExploracion = ajustes.mostrarExploracion,
                    velocidadHabla = ajustes.velocidadHabla,
                    dialogo = dialogo?.takeIf { it.id != dialogoPrevio },
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), CopilotoUiState())

        fun onModo(modo: ModoCopiloto) {
            viewModelScope.launch { repositorio.elegirModoCopiloto(modo) }
        }

        /** Elegir Sharvard sin tenerla baja la voz (con la red que haya); hasta entonces habla Dave. */
        fun onElegirVoz(voz: VozCopiloto) {
            viewModelScope.launch {
                repositorio.elegirVoz(voz)
                if (voz == VozCopiloto.SHARVARD) pedirSharvardSiFalta()
            }
        }

        /** «Descargar» de una voz en el diálogo del primer uso: solo Sharvard se baja; Dave va en el APK. */
        fun onDescargarVoz(voz: VozCopiloto) {
            if (voz == VozCopiloto.SHARVARD) viewModelScope.launch { pedirSharvardSiFalta() }
        }

        private suspend fun pedirSharvardSiFalta() {
            val sharvard = datos.estado.first().complemento(Complemento.VOZ_SHARVARD)
            if (!sharvard.instalado && !sharvard.descargando) datos.descargar(Complemento.VOZ_SHARVARD)
        }

        /** Atrás en el diálogo: se deja la voz sin elegir y se vuelve a preguntar al abrir el mapa otra vez. */
        fun onPosponerVoz() {
            pospuesta.value = true
        }

        /** El micrófono del panel: el copiloto escucha una orden (el permiso ya lo pidió la interfaz). */
        fun onEscuchar() {
            ordenes.escucharOrden()
        }

        /** Hace sonar la frase de muestra con [voz] sin cambiar la elegida. */
        fun onProbarVoz(voz: VozCopiloto) {
            locutor.probar(voz)
        }

        /** Anticipación de las notas desde la hoja de ajustes rápidos: vale desde la siguiente fijación. */
        fun onAnticipacion(nivel: NivelAnticipacion) {
            cambiar { it.copy(anticipacion = nivel) }
        }

        fun onNotasSimplificadas(simplificadas: Boolean) {
            cambiar { it.copy(notasSimplificadas = simplificadas) }
        }

        /** Interruptores de indicaciones de la hoja rápida: valen desde la siguiente fijación, conduciendo. */
        fun onAvisarCruces(avisar: Boolean) {
            cambiar { it.copy(avisarCruces = avisar) }
        }

        fun onAvisarPuentes(avisar: Boolean) {
            cambiar { it.copy(avisarPuentes = avisar) }
        }

        fun onAvisarResaltos(avisar: Boolean) {
            cambiar { it.copy(avisarResaltos = avisar) }
        }

        fun onAvisarRasantes(avisar: Boolean) {
            cambiar { it.copy(avisarRasantes = avisar) }
        }

        fun onAvisarSalidasAutopista(avisar: Boolean) {
            cambiar { it.copy(avisarSalidasAutopista = avisar) }
        }

        fun onAvisarRotondas(avisar: Boolean) {
            cambiar { it.copy(avisarRotondas = avisar) }
        }

        /** Interruptores de avisos por voz de la hoja rápida: valen desde la siguiente fijación, conduciendo. */
        fun onAvisarRadares(avisar: Boolean) {
            cambiar { it.copy(avisarRadares = avisar) }
        }

        fun onAvisarIncidencias(avisar: Boolean) {
            cambiar { it.copy(avisarIncidencias = avisar) }
        }

        fun onAvisarVelocidad(avisar: Boolean) {
            cambiar { it.copy(avisarVelocidad = avisar) }
        }

        /** «Qué canta»: un tipo de aviso se canta y se ve (`true`) o se silencia (`false`). */
        fun onAvisoVisible(
            tipo: TipoAviso,
            visible: Boolean,
        ) {
            viewModelScope.launch { escritura.withLock { repositorio.fijarAvisoVisible(tipo, visible) } }
        }

        /** «Qué canta»: oculta o enseña la capa de radares del mapa. */
        fun onOcultarRadaresMapa(ocultar: Boolean) {
            viewModelScope.launch { escritura.withLock { repositorio.fijarOcultarRadaresMapa(ocultar) } }
        }

        /** «Qué canta»: oculta o enseña la capa de incidencias del mapa. */
        fun onOcultarIncidenciasMapa(ocultar: Boolean) {
            viewModelScope.launch { escritura.withLock { repositorio.fijarOcultarIncidenciasMapa(ocultar) } }
        }

        /** «Qué canta»: enseña o apaga la animación «buscando camino» del mapa. */
        fun onMostrarExploracion(mostrar: Boolean) {
            viewModelScope.launch { escritura.withLock { repositorio.fijarMostrarExploracion(mostrar) } }
        }

        /** Velocidad de habla: se guarda, se aplica al locutor al instante y suena la frase de ejemplo con ella. */
        fun onVelocidadHabla(velocidad: VelocidadHabla) {
            locutor.usarVelocidad(velocidad)
            viewModelScope.launch {
                val nuevos =
                    escritura.withLock {
                        repositorio.ajustes
                            .first()
                            .copy(velocidadHabla = velocidad)
                            .also { repositorio.guardar(it) }
                    }
                locutor.decirEjemplo(nuevos)
            }
        }

        /** Volumen propio de la voz (50–150 %): se aplica al locutor al instante, también conduciendo. */
        fun onVolumenVoz(porcentaje: Int) {
            val volumen = porcentaje.coerceIn(AjustesConduccion.VOLUMEN_VOZ_MIN, AjustesConduccion.VOLUMEN_VOZ_MAX)
            locutor.usarVolumen(volumen)
            cambiar { it.copy(volumenVoz = volumen) }
        }

        /** El botón de notas grandes del panel: se recuerda en los ajustes. */
        fun onNotasGrandes(grandes: Boolean) {
            cambiar { it.copy(notasGrandes = grandes) }
        }

        /** «Escuchar ejemplo» de la hoja rápida, con la voz, el volumen y las simplificadas de los ajustes. */
        fun onEscucharEjemplo() {
            viewModelScope.launch { locutor.decirEjemplo(repositorio.ajustes.first()) }
        }

        private fun cambiar(cambio: (AjustesConduccion) -> AjustesConduccion) {
            viewModelScope.launch { escritura.withLock { repositorio.guardar(cambio(repositorio.ajustes.first())) } }
        }
    }
