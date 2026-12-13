package app.trombito.rallycopilot.ui.ajustes

import app.trombito.rallycopilot.domain.alertas.AjustesObrasProgramadas
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Ajuste de obras programadas en memoria: [fijados] recoge cada valor guardado, en orden. */
class FalsoAjustesObras(
    inicial: Boolean = true,
) : AjustesObrasProgramadas {
    private val estado = MutableStateFlow(inicial)
    val fijados = mutableListOf<Boolean>()

    override fun observar(): Flow<Boolean> = estado

    override suspend fun avisar(): Boolean = estado.value

    override suspend fun fijar(activo: Boolean) {
        fijados += activo
        estado.value = activo
    }
}
