package app.trombito.rallycopilot.ui.ajustes

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.trombito.rallycopilot.domain.ajustes.ColorMarcador
import app.trombito.rallycopilot.domain.ajustes.ContornoMarcador
import app.trombito.rallycopilot.domain.ajustes.IconoPosicion
import app.trombito.rallycopilot.domain.ajustes.OpcionesMarcador
import app.trombito.rallycopilot.domain.ajustes.PreferenciasMarcador
import app.trombito.rallycopilot.domain.ajustes.RepositorioAjustesConduccion
import app.trombito.rallycopilot.domain.ajustes.TamanoMarcador
import app.trombito.rallycopilot.ui.comun.PARADA_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Lo que enseña la pantalla «Icono de posición»: el icono elegido y cómo se dibuja. */
@Immutable
data class IconoPosicionUiState(
    val icono: IconoPosicion = IconoPosicion.FLECHA,
    val opciones: OpcionesMarcador = OpcionesMarcador(),
)

/**
 * Icono de posición y su personalización. El icono va en los ajustes de conducción (Room) y las opciones (colores,
 * contorno, halo, tamaño y dorsal) en las preferencias del móvil; cada cambio se guarda al momento y el mapa lo recoge
 * sin reiniciar. Al elegir otro icono los colores vuelven a los de fábrica de ese icono; el resto se conserva.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // un método por ajuste de la pantalla
class IconoPosicionViewModel
    @Inject
    constructor(
        private val repositorio: RepositorioAjustesConduccion,
        private val marcador: PreferenciasMarcador,
    ) : ViewModel() {
        val uiState: StateFlow<IconoPosicionUiState> =
            combine(
                repositorio.ajustes.map { it.icono }.distinctUntilChanged(),
                marcador.opciones,
            ) { icono, opciones -> IconoPosicionUiState(icono, opciones) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PARADA_MS), IconoPosicionUiState())

        /** Otro icono: se guarda y sus colores de fábrica sustituyen a los elegidos; elegir el mismo no cambia nada. */
        fun onIcono(icono: IconoPosicion) {
            viewModelScope.launch {
                val ajustes = repositorio.ajustes.first()
                if (ajustes.icono == icono) return@launch
                repositorio.guardar(ajustes.copy(icono = icono))
                marcador.guardar(marcador.opciones.value.conColoresDeFabrica())
            }
        }

        fun onPrincipal(color: ColorMarcador) = cambiar { it.copy(principal = color) }

        fun onAcento(color: ColorMarcador) = cambiar { it.copy(acento = color) }

        fun onContorno(contorno: ContornoMarcador) = cambiar { it.copy(contorno = contorno) }

        fun onHalo(halo: Boolean) = cambiar { it.copy(halo = halo) }

        fun onTamano(tamano: TamanoMarcador) = cambiar { it.copy(tamano = tamano) }

        /** El dorsal se limpia (letras y números, en mayúsculas, hasta dos caracteres) antes de guardarlo. */
        fun onDorsal(texto: String) = cambiar { it.copy(dorsal = OpcionesMarcador.limpiarDorsal(texto)) }

        /** Vuelve a la flecha en latón, contorno oscuro, sin halo, 48 dp y sin dorsal. */
        fun onRestablecer() {
            marcador.guardar(OpcionesMarcador())
            viewModelScope.launch {
                val ajustes = repositorio.ajustes.first()
                if (ajustes.icono != IconoPosicion.FLECHA) {
                    repositorio.guardar(ajustes.copy(icono = IconoPosicion.FLECHA))
                }
            }
        }

        private fun cambiar(cambio: (OpcionesMarcador) -> OpcionesMarcador) {
            marcador.guardar(cambio(marcador.opciones.value))
        }
    }
