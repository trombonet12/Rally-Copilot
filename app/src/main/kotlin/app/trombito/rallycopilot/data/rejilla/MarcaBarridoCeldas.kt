package app.trombito.rallycopilot.data.rejilla

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Versión de la rejilla con la que ya se barrieron los viajes antiguos ([BarridoCeldas]); null si nunca se barrió.
 * Se guarda para no repetir el barrido en cada arranque.
 */
interface MarcaBarridoCeldas {
    fun leer(): String?

    fun guardar(version: String)
}

/** [MarcaBarridoCeldas] en `SharedPreferences` (una sola cadena, de lectura y escritura síncronas). */
class MarcaBarridoCeldasPreferencias
    @Inject
    constructor(
        @ApplicationContext contexto: Context,
    ) : MarcaBarridoCeldas {
        private val preferencias = contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

        override fun leer(): String? = preferencias.getString(CLAVE, null)

        override fun guardar(version: String) {
            preferencias.edit().putString(CLAVE, version).apply()
        }

        private companion object {
            const val ARCHIVO = "migraciones"
            const val CLAVE = "barrido_celdas_version"
        }
    }
