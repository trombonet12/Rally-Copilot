package app.trombito.rallycopilot.ui.comunidad

import app.trombito.rallycopilot.domain.comunidad.RivalesFijados
import app.trombito.rallycopilot.domain.comunidad.claveRival
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Rivales fijados en memoria para las pruebas. */
class FalsoRivalesFijados(
    inicial: Map<String, String> = emptyMap(),
) : RivalesFijados {
    private val estado = MutableStateFlow(inicial)

    override val fijados: StateFlow<Map<String, String>> = estado

    override fun fijar(
        celdaId: String,
        grupoId: String,
        autor: String?,
    ) {
        val clave = claveRival(celdaId, grupoId)
        estado.value = if (autor == null) estado.value - clave else estado.value + (clave to autor)
    }
}
