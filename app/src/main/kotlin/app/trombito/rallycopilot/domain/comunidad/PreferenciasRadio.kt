package app.trombito.rallycopilot.domain.comunidad

import kotlinx.coroutines.flow.StateFlow

/** Preferencias de la radio del grupo en este móvil (no viajan en la copia ni se publican). */
interface PreferenciasRadio {
    /**
     * Si las notas recibidas suenan «como por un walkie» (filtro, saturación, bip de apertura, roger beep y cola de
     * estática).
     */
    val efectoWalkie: StateFlow<Boolean>

    /** Activa o desactiva el efecto; vale desde la siguiente nota que suene. */
    fun fijarEfectoWalkie(activo: Boolean)
}
