package app.trombito.rallycopilot.ui.comunidad

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * El último grupo con el que se salió juntos desde el mapa, recordado entre arranques: un ajuste de interfaz suelto que
 * vive en su propio archivo de preferencias (como [app.trombito.rallycopilot.ui.mapa.AlmacenCalor]). Los dos lambdas
 * permiten probarlo sin Android.
 */
class AlmacenUltimoGrupo(
    private val leerId: () -> String?,
    private val guardarId: (String) -> Unit,
) {
    @Inject
    constructor(
        @ApplicationContext contexto: Context,
    ) :
        this(contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE))

    private constructor(preferencias: SharedPreferences) : this(
        leerId = { preferencias.getString(CLAVE_GRUPO, null) },
        guardarId = { preferencias.edit().putString(CLAVE_GRUPO, it).apply() },
    )

    /** El id guardado, o null si aún no se ha salido con ningún grupo. */
    fun leer(): String? = leerId()

    fun guardar(grupoId: String) = guardarId(grupoId)

    private companion object {
        const val ARCHIVO = "salir_juntos"
        const val CLAVE_GRUPO = "ultimo_grupo"
    }
}
