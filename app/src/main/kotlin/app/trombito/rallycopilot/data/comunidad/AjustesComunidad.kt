package app.trombito.rallycopilot.data.comunidad

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Preferencias de la comunidad de este móvil: si ya se aceptaron las normas y el seudónimo y color elegidos. No
 * viajan en la copia de seguridad (el seudónimo y el color van junto al par de claves, en `IdentidadEnCopia`).
 */
interface AjustesComunidad {
    var normasAceptadas: Boolean
    var seudonimo: String?
    var color: Int?
}

/** [AjustesComunidad] en `SharedPreferences` (`comunidad`). */
class AjustesComunidadPreferencias
    @Inject
    constructor(
        @ApplicationContext contexto: Context,
    ) : AjustesComunidad {
        private val preferencias by lazy { contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE) }

        override var normasAceptadas: Boolean
            get() = preferencias.getBoolean(CLAVE_NORMAS, false)
            set(valor) {
                preferencias.edit().putBoolean(CLAVE_NORMAS, valor).apply()
            }

        override var seudonimo: String?
            get() = preferencias.getString(CLAVE_SEUDONIMO, null)
            set(valor) {
                preferencias.edit().putString(CLAVE_SEUDONIMO, valor).apply()
            }

        override var color: Int?
            get() = if (preferencias.contains(CLAVE_COLOR)) preferencias.getInt(CLAVE_COLOR, 0) else null
            set(valor) {
                val edicion = preferencias.edit()
                if (valor == null) edicion.remove(CLAVE_COLOR) else edicion.putInt(CLAVE_COLOR, valor)
                edicion.apply()
            }

        private companion object {
            const val ARCHIVO = "comunidad"
            const val CLAVE_NORMAS = "normas_aceptadas"
            const val CLAVE_SEUDONIMO = "seudonimo"
            const val CLAVE_COLOR = "color"
        }
    }
