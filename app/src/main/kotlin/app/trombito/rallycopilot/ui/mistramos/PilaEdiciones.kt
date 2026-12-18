package app.trombito.rallycopilot.ui.mistramos

import android.database.sqlite.SQLiteException
import android.util.Log
import app.trombito.rallycopilot.domain.edicion.EditorTramo
import app.trombito.rallycopilot.motor.edicion.AccionEdicion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val ETIQUETA = "PilaEdiciones"

/**
 * Las escrituras de un tramo que se edita, en una cola en serie (editar, deshacer y restaurar nunca se cruzan, ni con
 * toques rápidos) y la pila de lo que de verdad se guardó en esta sesión: [deshacibles] sube cuando una edición se
 * escribe (si la escritura falla no sube) y baja cuando se deshace. Vive lo que el ViewModel; al salir se pierde.
 */
internal class PilaEdiciones(
    private val editor: EditorTramo,
    private val tramoId: String,
    alcance: CoroutineScope,
) {
    private val cola = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val _deshacibles = MutableStateFlow(0)

    /** Ediciones de esta sesión que se pueden deshacer. */
    val deshacibles: StateFlow<Int> = _deshacibles.asStateFlow()

    init {
        alcance.launch {
            for (tarea in cola) {
                try {
                    tarea()
                } catch (e: SQLiteException) {
                    Log.w(ETIQUETA, "No se pudo escribir la edición: ${e.javaClass.simpleName}")
                }
            }
        }
    }

    fun editar(
        posicionM: Double,
        accion: AccionEdicion,
    ) = encolar {
        editor.editar(tramoId, posicionM, accion)
        _deshacibles.value += 1
    }

    /** Deshace la última edición guardada en esta sesión; sin ninguna, no hace nada. */
    fun deshacer() =
        encolar {
            if (_deshacibles.value > 0) {
                val deshecha = editor.deshacer(tramoId)
                _deshacibles.value = if (deshecha) _deshacibles.value - 1 else 0
            }
        }

    fun restaurar() =
        encolar {
            editor.restaurar(tramoId)
            _deshacibles.value = 0
        }

    private fun encolar(tarea: suspend () -> Unit) {
        cola.trySend(tarea)
    }
}
