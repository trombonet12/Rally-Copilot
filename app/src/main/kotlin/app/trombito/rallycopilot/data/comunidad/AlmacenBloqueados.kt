package app.trombito.rallycopilot.data.comunidad

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Los miembros que he bloqueado en este móvil (sus autores, 16 hex). Solo viven aquí: no se publican ni van en la copia
 * de seguridad ni los ve nadie del grupo.
 */
interface AlmacenBloqueados {
    var autores: Set<String>
}

/** [AlmacenBloqueados] en `SharedPreferences` (`comunidad_bloqueados`), sin tabla ni migración. */
class AlmacenBloqueadosPreferencias
    @Inject
    constructor(
        @ApplicationContext contexto: Context,
    ) : AlmacenBloqueados {
        private val preferencias by lazy { contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE) }

        override var autores: Set<String>
            get() = preferencias.getStringSet(CLAVE, null).orEmpty().toSet()
            set(valor) {
                preferencias.edit().putStringSet(CLAVE, valor.toSet()).apply()
            }

        private companion object {
            const val ARCHIVO = "comunidad_bloqueados"
            const val CLAVE = "autores"
        }
    }

/** [AlmacenBloqueados] en memoria (pruebas). */
class AlmacenBloqueadosMemoria(
    inicial: Set<String> = emptySet(),
) : AlmacenBloqueados {
    override var autores: Set<String> = inicial
}
