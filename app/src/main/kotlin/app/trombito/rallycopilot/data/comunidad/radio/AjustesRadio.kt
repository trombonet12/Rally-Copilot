package app.trombito.rallycopilot.data.comunidad.radio

import android.content.Context
import app.trombito.rallycopilot.domain.comunidad.PreferenciasRadio
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Preferencias de la radio del grupo en este móvil: la interfaz de dominio [PreferenciasRadio] (efecto walkie). */
interface AjustesRadio : PreferenciasRadio

/**
 * [AjustesRadio] en `SharedPreferences` (`radio_grupo`), sin tabla ni migración. Por defecto, activado.
 *
 * Todo el acceso a disco va en [dispatcher] (nunca en el hilo principal): el valor guardado se carga al crear la
 * instancia (hasta entonces vale el valor por defecto, que solo se pisa si nadie ha llamado a
 * [fijarEfectoWalkie] mientras tanto) y las escrituras pasan por un único canal, así que se aplican en orden.
 */
class AjustesRadioPreferencias(
    private val contexto: Context,
    ambito: CoroutineScope,
    dispatcher: CoroutineDispatcher,
) : AjustesRadio {
    private val estado = MutableStateFlow(POR_DEFECTO)
    private val escrituras = Channel<Boolean>(Channel.CONFLATED)
    private val lock = Any()
    private var fijado = false

    init {
        ambito.launch(dispatcher) {
            val preferencias = contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
            val guardado = preferencias.getBoolean(CLAVE_EFECTO, POR_DEFECTO)
            synchronized(lock) { if (!fijado) estado.value = guardado }
            for (activo in escrituras) preferencias.edit().putBoolean(CLAVE_EFECTO, activo).apply()
        }
    }

    override val efectoWalkie: StateFlow<Boolean> get() = estado

    override fun fijarEfectoWalkie(activo: Boolean) {
        synchronized(lock) {
            fijado = true
            estado.value = activo
        }
        escrituras.trySend(activo)
    }

    private companion object {
        const val ARCHIVO = "radio_grupo"
        const val CLAVE_EFECTO = "efecto_walkie"
        const val POR_DEFECTO = true
    }
}

/** [AjustesRadio] en memoria (pruebas). */
class AjustesRadioMemoria(
    efectoWalkie: Boolean = true,
) : AjustesRadio {
    private val estado = MutableStateFlow(efectoWalkie)

    override val efectoWalkie: StateFlow<Boolean> get() = estado

    override fun fijarEfectoWalkie(activo: Boolean) {
        estado.value = activo
    }
}
