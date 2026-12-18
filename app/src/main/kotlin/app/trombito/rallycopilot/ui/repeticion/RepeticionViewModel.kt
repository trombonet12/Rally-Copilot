package app.trombito.rallycopilot.ui.repeticion

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.trombito.rallycopilot.domain.repeticion.AlmacenVideosRepeticion
import app.trombito.rallycopilot.domain.repeticion.EstadoTrabajoRepeticion
import app.trombito.rallycopilot.domain.repeticion.GaleriaVideos
import app.trombito.rallycopilot.domain.repeticion.GeneradorRepeticion
import app.trombito.rallycopilot.domain.repeticion.MotivoFalloRepeticion
import app.trombito.rallycopilot.domain.repeticion.PistaMusica
import app.trombito.rallycopilot.domain.repeticion.PreviaMusica
import app.trombito.rallycopilot.domain.repeticion.ProgresoRepeticion
import app.trombito.rallycopilot.domain.repeticion.RedDisponible
import app.trombito.rallycopilot.domain.repeticion.RepositorioZonasPrivadas
import app.trombito.rallycopilot.domain.repeticion.SegundoPlanoRepeticion
import app.trombito.rallycopilot.domain.repeticion.VideoRepeticion
import app.trombito.rallycopilot.domain.repeticion.ZonaPrivadaGuardada
import app.trombito.rallycopilot.motor.repeticion.DuracionVideo
import app.trombito.rallycopilot.motor.repeticion.FormatoVideo
import app.trombito.rallycopilot.motor.repeticion.OpcionesRepeticion
import app.trombito.rallycopilot.ui.RutaRepeticion
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

/** Espera tras un cambio de opciones antes de recalcular lo que falta (varios toques seguidos cuentan como uno). */
internal const val ESPERA_PREPARACION_MS = 300L

/**
 * Presentación de la pantalla «Repetición» del recorrido de la ruta: opciones (todas salen de [OpcionesRepeticion]),
 * lo que falta por descargar, generación con progreso y cancelación, y los vídeos ya generados. Sin red ni disco
 * directos: lo que falta lo calcula el [GeneradorRepeticion], la generación corre en segundo plano
 * ([SegundoPlanoRepeticion]; la pantalla solo la lanza y la observa, y salir de ella no la cancela), y los vídeos van
 * por el [AlmacenVideosRepeticion] y la [GaleriaVideos]. Reproducir y compartir necesitan el contexto y los resuelve
 * la pantalla.
 */
@Suppress("TooManyFunctions", "TooGenericExceptionCaught") // una función por opción; el generador no tumba la app
@HiltViewModel
class RepeticionViewModel
    @Suppress("LongParameterList") // las piezas las inyecta Hilt
    @Inject
    constructor(
        guardado: SavedStateHandle,
        private val generador: GeneradorRepeticion,
        private val almacen: AlmacenVideosRepeticion,
        private val galeria: GaleriaVideos,
        zonasGuardadas: RepositorioZonasPrivadas,
        private val previa: PreviaMusica,
        private val segundoPlano: SegundoPlanoRepeticion,
    ) : ViewModel() {
        private val idRecorrido = guardado.toRoute<RutaRepeticion>().idRecorrido
        private val estado =
            MutableStateFlow(RepeticionUiState(opciones = OPCIONES_INICIALES, galeriaDisponible = galeria.disponible))
        val uiState: StateFlow<RepeticionUiState> = estado.asStateFlow()

        private var trabajoPreparar: Job? = null

        init {
            viewModelScope.launch {
                zonasGuardadas.zonas.collect { zonas ->
                    estado.update { aplicarZonas(it, zonas, it.zonasExcluidas) }
                    programarPreparacion(espera = 0L)
                }
            }
            viewModelScope.launch {
                previa.sonando.collect { pista -> estado.update { it.copy(pistaSonando = pista?.id) } }
            }
            viewModelScope.launch { observarSegundoPlano() }
            viewModelScope.launch { recargarVideos() }
        }

        // `ViewModel.onCleared` está vacío: no hace falta llamar a `super`.
        override fun onCleared() = alLimpiarse()

        /** Salir de la pantalla NO cancela la generación (sigue en segundo plano): solo corta la previa de música. */
        internal fun alLimpiarse() {
            previa.parar()
        }

        // region Opciones

        fun onFormato(formato: FormatoVideo) = cambiar { it.copy(formato = formato) }

        fun onDuracion(duracion: DuracionVideo) = cambiar { it.copy(duracion = duracion) }

        /** Metros que se quitan al principio de la ruta (0 = nada). */
        fun onRecorteInicio(metros: Double) =
            cambiar { it.copy(recorteInicioM = acotarRecorte(metros, otro = it.recorteFinM)) }

        /** Metros que se quitan al final de la ruta (0 = nada). */
        fun onRecorteFin(metros: Double) =
            cambiar { it.copy(recorteFinM = acotarRecorte(metros, otro = it.recorteInicioM)) }

        /** El recorte pedido sin pasar de lo que deja el viaje (si se sabe) menos el otro extremo, y nunca negativo. */
        private fun acotarRecorte(
            metros: Double,
            otro: Double,
        ): Double {
            val limite = estado.value.limiteRecorteM ?: return metros.coerceAtLeast(0.0)
            return metros.coerceIn(0.0, (limite - otro).coerceAtLeast(0.0))
        }

        fun onMostrarVelocidad(mostrar: Boolean) = cambiar { it.copy(mostrarVelocidad = mostrar) }

        fun onLogo(logo: Boolean) = cambiar { it.copy(logo = logo) }

        fun onVozCopiloto(voz: Boolean) = cambiar { it.copy(vozCopiloto = voz) }

        fun onExageracion(factor: Double) =
            cambiar {
                it.copy(
                    exageracionVertical =
                        factor.coerceIn(OpcionesRepeticion.EXAGERACION_MIN, OpcionesRepeticion.EXAGERACION_MAX),
                )
            }

        fun onIntensidadDestacados(intensidad: Double) =
            cambiar { it.copy(intensidadDestacados = intensidad.coerceIn(0.0, OpcionesRepeticion.INTENSIDAD_MAX)) }

        fun onIntensidadOrbitas(intensidad: Double) =
            cambiar { it.copy(intensidadOrbitas = intensidad.coerceIn(0.0, OpcionesRepeticion.INTENSIDAD_MAX)) }

        /** Pista de música (su [PistaMusica.id]) o null para ninguna. */
        fun onMusica(pista: String?) {
            // Elegir otra pista (o ninguna) corta la previa que suene.
            if (estado.value.pistaSonando != pista) previa.parar()
            cambiar { it.copy(musicaId = PistaMusica.deId(pista)?.id) }
        }

        /** ▶/■ de una pista: la escucha (cortando la que suene) o la para si ya suena. */
        fun onPrevia(pista: String) {
            PistaMusica.deId(pista)?.let(previa::alternar)
        }

        /** Oculta (true) o deja visible (false) la zona privada [id] en este vídeo. */
        fun onZonaActiva(
            id: String,
            activa: Boolean,
        ) {
            if (!estado.value.editable) return
            estado.update {
                val excluidas = if (activa) it.zonasExcluidas - id else it.zonasExcluidas + id
                aplicarZonas(it, it.zonas, excluidas)
            }
            programarPreparacion()
        }

        private fun cambiar(cambio: (OpcionesRepeticion) -> OpcionesRepeticion) {
            if (!estado.value.editable) return
            estado.update { it.copy(opciones = cambio(it.opciones)) }
            programarPreparacion()
        }

        // endregion

        // region Preparación

        private fun programarPreparacion(espera: Long = ESPERA_PREPARACION_MS) {
            trabajoPreparar?.cancel()
            if (estado.value.generando) return
            estado.update { it.copy(preparacion = EstadoPreparacion.Calculando) }
            trabajoPreparar =
                viewModelScope.launch {
                    if (espera > 0L) delay(espera)
                    val resultado =
                        try {
                            EstadoPreparacion.Lista(generador.preparar(idRecorrido, estado.value.opciones))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // el generador no debe tumbar la app: sin datos, se dice y ya
                            EstadoPreparacion.Error
                        }
                    estado.update { aplicarPreparacion(it, resultado) }
                }
        }

        /** Guarda lo que falta y, si ya se sabe lo que dura el viaje, recorta el recorte que no cabe. */
        private fun aplicarPreparacion(
            actual: RepeticionUiState,
            preparacion: EstadoPreparacion,
        ): RepeticionUiState {
            val longitud = (preparacion as? EstadoPreparacion.Lista)?.preparacion?.longitudViajeM
            val nueva = actual.copy(preparacion = preparacion, longitudViajeM = longitud ?: actual.longitudViajeM)
            val limite = nueva.limiteRecorteM ?: return nueva
            val opciones = nueva.opciones
            val inicio = opciones.recorteInicioM.coerceAtMost(limite)
            val fin = opciones.recorteFinM.coerceAtMost((limite - inicio).coerceAtLeast(0.0))
            return nueva.copy(opciones = opciones.copy(recorteInicioM = inicio, recorteFinM = fin))
        }

        // endregion

        // region Generación

        /** «Generar»: con datos móviles y satélite por bajar pregunta antes; si no, arranca. */
        fun onGenerar() {
            val actual = estado.value
            if (actual.fase !is FaseRepeticion.Ajustando) return
            val prep = (actual.preparacion as? EstadoPreparacion.Lista)?.preparacion
            if (prep != null && !prep.disponible) return
            if (prep != null && prep.megabytesFaltantes > 0 && prep.red == RedDisponible.DATOS_MOVILES) {
                estado.update { it.copy(fase = FaseRepeticion.ConfirmandoDatos(prep.megabytesFaltantes)) }
            } else {
                lanzar(permitirDatosMoviles = false)
            }
        }

        /** Respuesta al aviso de datos móviles: descargar con ellos o generar sin descargar. */
        fun onConfirmarDatos(descargar: Boolean) {
            if (estado.value.fase !is FaseRepeticion.ConfirmandoDatos) return
            lanzar(permitirDatosMoviles = descargar)
        }

        /** Cierra el aviso de datos móviles sin generar. */
        fun onCancelarConfirmacion() {
            estado.update {
                if (it.fase is FaseRepeticion.ConfirmandoDatos) it.copy(fase = FaseRepeticion.Ajustando) else it
            }
        }

        /** Encola la generación en segundo plano; el progreso llega por [observarSegundoPlano]. */
        private fun lanzar(permitirDatosMoviles: Boolean) {
            previa.parar()
            trabajoPreparar?.cancel()
            estado.update { it.copy(fase = FaseRepeticion.Generando(ProgresoRepeticion.Preparando)) }
            try {
                segundoPlano.lanzar(idRecorrido, estado.value.opciones, permitirDatosMoviles)
            } catch (_: Exception) {
                // un error al arrancar el servicio (p. ej. sistema que lo niega) no debe cerrar la app
                estado.update { it.copy(fase = fallida(MotivoFalloRepeticion.DESCONOCIDO)) }
            }
        }

        /**
         * Sigue el trabajo en segundo plano del recorrido. El primer valor solo se adopta si es [EnCurso] (reabrir o
         * girar la pantalla retoma el progreso); un fin antiguo no se vuelve a enseñar. Después, un fin cuenta solo
         * si la pantalla estaba generando (lo que llega tras cancelar o con otra fase ya no importa).
         */
        private suspend fun observarSegundoPlano() {
            var primero = true
            segundoPlano.observar(idRecorrido).collect { trabajo ->
                if (primero) {
                    primero = false
                    if (trabajo !is EstadoTrabajoRepeticion.EnCurso) {
                        limpiarHuerfanos()
                        return@collect
                    }
                    trabajoPreparar?.cancel()
                }
                alCambiarTrabajo(trabajo)
            }
        }

        private suspend fun alCambiarTrabajo(trabajo: EstadoTrabajoRepeticion) {
            when (trabajo) {
                is EstadoTrabajoRepeticion.EnCurso -> {
                    estado.update { it.copy(fase = FaseRepeticion.Generando(trabajo.progreso)) }
                }

                is EstadoTrabajoRepeticion.Terminado -> {
                    if (!estado.value.generando) return
                    recargarVideos()
                    estado.update { it.copy(fase = FaseRepeticion.Terminada(trabajo.rutas)) }
                }

                is EstadoTrabajoRepeticion.Fallido -> {
                    if (estado.value.generando) estado.update { it.copy(fase = fallida(trabajo.motivo)) }
                }

                EstadoTrabajoRepeticion.Cancelado -> {
                    if (estado.value.generando) {
                        estado.update { it.copy(fase = FaseRepeticion.Ajustando) }
                        programarPreparacion(espera = 0L)
                    }
                }

                EstadoTrabajoRepeticion.Inactivo -> {
                    Unit
                }
            }
        }

        private fun fallida(motivo: MotivoFalloRepeticion) = FaseRepeticion.Fallida(motivo)

        /** «Cancelar» durante la descarga o el render: aborta, no deja nada a medias y vuelve a las opciones. */
        fun onCancelar() {
            if (!estado.value.generando) return
            segundoPlano.cancelar(idRecorrido)
            estado.update { it.copy(fase = FaseRepeticion.Ajustando) }
            programarPreparacion(espera = 0L)
        }

        /** Tras un fallo o un vídeo terminado: vuelve a las opciones para generar otro. */
        fun onVolverAOpciones() {
            val fase = estado.value.fase
            if (fase !is FaseRepeticion.Terminada && fase !is FaseRepeticion.Fallida) return
            estado.update { it.copy(fase = FaseRepeticion.Ajustando) }
            programarPreparacion(espera = 0L)
        }

        // endregion

        // region Vídeos

        fun onBorrar(video: VideoRepeticion) {
            viewModelScope.launch {
                if (almacen.borrar(video)) {
                    recargarVideos()
                    estado.update { it.copy(mensaje = MensajeRepeticion.BORRADO) }
                }
            }
        }

        fun onGuardarEnGaleria(video: VideoRepeticion) {
            viewModelScope.launch {
                val guardado = galeria.guardar(video)
                estado.update {
                    it.copy(mensaje = if (guardado) MensajeRepeticion.GUARDADO else MensajeRepeticion.GUARDADO_ERROR)
                }
            }
        }

        fun onMensajeVisto() = estado.update { it.copy(mensaje = null) }

        private suspend fun limpiarHuerfanos() {
            try {
                almacen.limpiarTemporales(idRecorrido)
            } catch (_: IOException) {
                // si no se pudo limpiar, se queda para otra vez
            }
        }

        private suspend fun recargarVideos() {
            val videos =
                try {
                    almacen.listar(idRecorrido)
                } catch (_: IOException) {
                    return
                }
            estado.update { it.copy(videos = videos) }
        }

        // endregion

        private fun aplicarZonas(
            actual: RepeticionUiState,
            zonas: List<ZonaPrivadaGuardada>,
            excluidas: Set<String>,
        ): RepeticionUiState {
            val ids = zonas.map { it.id }.toSet()
            val vigentes = excluidas.filter { it in ids }.toSet()
            val activas = zonas.filter { it.id !in vigentes }.map { it.aMotor() }
            return actual.copy(
                zonas = zonas,
                zonasExcluidas = vigentes,
                opciones = actual.opciones.copy(zonasPrivadas = activas),
            )
        }

        private companion object {
            /** La música por defecto: la épica; se puede quitar o cambiar. */
            val OPCIONES_INICIALES = OpcionesRepeticion(musicaId = PistaMusica.EXHILARATE.id)
        }
    }
