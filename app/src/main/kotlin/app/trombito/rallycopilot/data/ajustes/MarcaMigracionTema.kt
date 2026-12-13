package app.trombito.rallycopilot.data.ajustes

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Marcas de las migraciones únicas de valores por defecto de los ajustes (ver [RepositorioAjustesConduccionImpl]): el
 * tema por defecto pasó de Oscuro a Día y noche ([hecha] y [marcar]) y el icono de posición por defecto pasó de
 * `FLECHA_WRC` a `FLECHA` ([iconoFlechaHecha] y [marcarIconoFlecha]). Cada migración se hace una sola vez; su marca
 * recuerda que ya se hizo para no deshacer una elección posterior de Joan.
 */
interface MarcaMigracionTema {
    fun hecha(): Boolean

    fun marcar()

    fun iconoFlechaHecha(): Boolean

    fun marcarIconoFlecha()
}

/** [MarcaMigracionTema] en `SharedPreferences` (lectura y escritura síncronas de un solo booleano). */
class MarcaMigracionTemaPreferencias
    @Inject
    constructor(
        @ApplicationContext contexto: Context,
    ) : MarcaMigracionTema {
        private val preferencias = contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

        override fun hecha(): Boolean = preferencias.getBoolean(CLAVE, false)

        override fun marcar() {
            preferencias.edit().putBoolean(CLAVE, true).apply()
        }

        override fun iconoFlechaHecha(): Boolean = preferencias.getBoolean(CLAVE_ICONO, false)

        override fun marcarIconoFlecha() {
            preferencias.edit().putBoolean(CLAVE_ICONO, true).apply()
        }

        private companion object {
            const val ARCHIVO = "migraciones"
            const val CLAVE = "tema_dia_y_noche_por_defecto"
            const val CLAVE_ICONO = "icono_posicion_flecha_por_defecto"
        }
    }
