package app.trombito.rallycopilot.ui.mapasoffline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.domain.datos.AjustesMapas
import app.trombito.rallycopilot.domain.datos.PrecargaDetalle
import app.trombito.rallycopilot.domain.datos.ProgresoDescarga
import app.trombito.rallycopilot.domain.datos.RepositorioDatosMapa
import app.trombito.rallycopilot.domain.region.GestorRegiones
import app.trombito.rallycopilot.motor.datos.Complemento
import app.trombito.rallycopilot.motor.region.CapaRegion
import app.trombito.rallycopilot.motor.region.CapasRegion
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
@Suppress("TooManyFunctions") // un método por acción de la pantalla
class MapasOfflineViewModel
    @Inject
    constructor(
        private val repositorio: RepositorioDatosMapa,
        private val precarga: PrecargaDetalle = PrecargaDetalle.Ninguna,
        private val gestorRegiones: GestorRegiones = GestorRegiones.Ninguno,
    ) : ViewModel() {
        // Solo lo toca el combine (secuencial). Se olvida al terminar la descarga.
        private var ultimoProgreso: ProgresoDescarga? = null

        private val bytesSatelite = MutableStateFlow<Long?>(null)
        private val bytesComplementos = MutableStateFlow<Map<Complemento, Long>>(emptyMap())

        init {
            // Sin índice de regiones (nunca se bajó o falló al abrir la app), entrar aquí lo baja: la sección no se
            // queda vacía esperando a que otro lo haga.
            val regionesActuales = gestorRegiones.estado.value.regiones
            val sinRegiones = regionesActuales.isEmpty()
            if (sinRegiones) gestorRegiones.refrescarIndice()
            // Lo que falta de satélite cambia al instalar o borrar (también el z16 ya puesto con el z17 por bajar).
            viewModelScope.launch {
                repositorio.estado
                    .map { it.instalados }
                    .distinctUntilChanged()
                    .collectLatest { bytesSatelite.value = repositorio.tamanoSatelite() }
            }
            // Lo que se bajaría con datos de lo que espera WiFi: se pregunta al manifest una vez por complemento.
            viewModelScope.launch {
                repositorio.estado
                    .map { estado -> Complemento.entries.filter { estado.complemento(it).descarga?.soloWifi == true } }
                    .distinctUntilChanged()
                    .collectLatest { esperando ->
                        esperando.forEach { complemento ->
                            val bytes = repositorio.tamanoPendiente(complemento) ?: return@forEach
                            bytesComplementos.update { it + (complemento to bytes) }
                        }
                    }
            }
        }

        val uiState: StateFlow<MapasOfflineUiState> =
            combine(
                repositorio.estado,
                repositorio.ajustes,
                bytesSatelite,
                precarga.estado,
                bytesComplementos,
            ) { datos, ajustes, tamanoSatelite, detalle, tamanosComplementos ->
                val descarga = datos.descarga
                ultimoProgreso =
                    when {
                        descarga == null -> null
                        descarga.bytesTotales > 0 -> descarga
                        else -> ultimoProgreso
                    }
                MapasOfflineUiState(
                    cargando = false,
                    datos = datos,
                    ajustes = ajustes,
                    ultimoProgreso = ultimoProgreso,
                    bytesSatelite = tamanoSatelite,
                    detalle = detalle,
                    bytesComplementos = tamanosComplementos,
                )
            }.combine(gestorRegiones.estado) { estado, regiones -> estado.copy(regiones = regiones) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), MapasOfflineUiState())

        fun onDescargar() = repositorio.descargar()

        fun onCancelar() = repositorio.cancelar()

        /** Descarga o actualiza la comunidad [id] (tocada en el mapa de regiones). */
        fun onDescargarRegion(id: String) = gestorRegiones.descargar(id)

        /** Descarga la comunidad [id] con las [capas] elegidas (relieve y satélite; mapas y vías van siempre). */
        fun onDescargarCapas(
            id: String,
            capas: CapasRegion,
        ) = gestorRegiones.descargarCapas(id, capas)

        /** Quita una capa ya instalada de la comunidad [id] (relieve o satélite). */
        fun onQuitarCapa(
            id: String,
            capa: CapaRegion,
        ) = gestorRegiones.quitarCapa(id, capa)

        /** Para lo que se esté bajando de la comunidad [id]. */
        fun onCancelarRegion(id: String) = gestorRegiones.cancelarDescarga(id)

        /** «Reintentar» de la sección de regiones: vuelve a bajar el índice. */
        fun onReintentarRegiones() = gestorRegiones.refrescarIndice()

        /** Borra la comunidad [id] y libera su espacio. */
        fun onBorrarRegion(id: String) = gestorRegiones.borrar(id)

        /**
         * Relieve o voz Sharvard: se bajan con la red que haya (el usuario ve el tamaño en la tarjeta). Si ya esperaba
         * WiFi («Descargar ahora»), el repositorio lo vuelve a encolar sin esa restricción.
         */
        fun onDescargarComplemento(complemento: Complemento) = repositorio.descargar(complemento)

        /** Borra un complemento y libera su espacio; se puede volver a descargar. */
        fun onBorrarComplemento(complemento: Complemento) {
            viewModelScope.launch { repositorio.borrar(complemento) }
        }

        /** Borra el detalle z18-19 (el MBTiles y las rutas pendientes); el satelite z16-17 no se toca. */
        fun onBorrarDetalle() {
            viewModelScope.launch { precarga.borrar() }
        }

        fun onCancelarDetalle() = precarga.cancelar()

        /** Borra solo el satélite. */
        fun onBorrar() {
            viewModelScope.launch {
                repositorio.borrar()
                if (bytesSatelite.value == null) cargarTamanoSatelite()
            }
        }

        /** Pide lo que falta de satélite a los manifests; sin red se queda en null y la pantalla no da cifra. */
        private fun cargarTamanoSatelite() {
            viewModelScope.launch { bytesSatelite.value = repositorio.tamanoSatelite() }
        }

        fun onSoloWifi(soloWifi: Boolean) {
            guardar { it.copy(soloWifi = soloWifi) }
        }

        fun onLimiteGb(gigabytes: Int) {
            guardar { it.copy(limiteBytes = gigabytes * BYTES_POR_GB) }
        }

        private fun guardar(cambio: (AjustesMapas) -> AjustesMapas) {
            viewModelScope.launch { repositorio.guardarAjustes(cambio(repositorio.ajustes.first())) }
        }
    }
