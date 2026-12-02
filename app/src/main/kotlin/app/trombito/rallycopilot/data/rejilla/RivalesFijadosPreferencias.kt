package app.trombito.rallycopilot.data.rejilla

import android.content.Context
import app.trombito.rallycopilot.domain.comunidad.RivalesFijados
import app.trombito.rallycopilot.domain.comunidad.claveRival
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [RivalesFijados] en `SharedPreferences` (una entrada por celda y grupo con el autor del rival). Se lee entero al
 * arrancar: son unas pocas entradas, las que el usuario fija a mano.
 */
@Singleton
class RivalesFijadosPreferencias
    @Inject
    constructor(
        @ApplicationContext contexto: Context,
    ) : RivalesFijados {
        private val preferencias = contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
        private val estado = MutableStateFlow(leer())

        override val fijados: StateFlow<Map<String, String>> = estado.asStateFlow()

        private fun leer(): Map<String, String> =
            preferencias.all.mapNotNull { (clave, valor) -> (valor as? String)?.let { clave to it } }.toMap()

        @Synchronized
        override fun fijar(
            celdaId: String,
            grupoId: String,
            autor: String?,
        ) {
            val clave = claveRival(celdaId, grupoId)
            val editor = preferencias.edit()
            if (autor == null) editor.remove(clave) else editor.putString(clave, autor)
            editor.apply()
            estado.value = if (autor == null) estado.value - clave else estado.value + (clave to autor)
        }

        private companion object {
            const val ARCHIVO = "rivales_fijados"
        }
    }
