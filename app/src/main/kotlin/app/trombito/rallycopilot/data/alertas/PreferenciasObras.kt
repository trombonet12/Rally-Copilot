package app.trombito.rallycopilot.data.alertas

import android.content.Context
import android.content.SharedPreferences
import app.trombito.rallycopilot.domain.alertas.AjustesObrasProgramadas
import app.trombito.rallycopilot.domain.alertas.AlmacenObrasAvisadas
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

private const val ARCHIVO = "obras_programadas"
private const val CLAVE_AVISAR = "avisar"
private const val CLAVE_AVISADAS = "avisadas"

/**
 * [AjustesObrasProgramadas] y [AlmacenObrasAvisadas] en `SharedPreferences` (`obras_programadas`), sin tabla ni
 * migración de Room. Todo el acceso a disco va en [dispatcher], nunca en el hilo principal. El aviso viene activado.
 */
class PreferenciasObras(
    private val contexto: Context,
    private val dispatcher: CoroutineDispatcher,
) : AjustesObrasProgramadas,
    AlmacenObrasAvisadas {
    private fun preferencias(): SharedPreferences = contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

    override fun observar(): Flow<Boolean> =
        callbackFlow {
            val preferencias = preferencias()
            val oyente =
                SharedPreferences.OnSharedPreferenceChangeListener { p, clave ->
                    if (clave == CLAVE_AVISAR) trySend(p.getBoolean(CLAVE_AVISAR, POR_DEFECTO))
                }
            preferencias.registerOnSharedPreferenceChangeListener(oyente)
            trySend(preferencias.getBoolean(CLAVE_AVISAR, POR_DEFECTO))
            awaitClose { preferencias.unregisterOnSharedPreferenceChangeListener(oyente) }
        }.distinctUntilChanged().flowOn(dispatcher)

    override suspend fun avisar(): Boolean =
        withContext(dispatcher) { preferencias().getBoolean(CLAVE_AVISAR, POR_DEFECTO) }

    override suspend fun fijar(activo: Boolean) {
        withContext(dispatcher) { preferencias().edit().putBoolean(CLAVE_AVISAR, activo).apply() }
    }

    override suspend fun avisadas(): Set<String> =
        withContext(dispatcher) { preferencias().getStringSet(CLAVE_AVISADAS, null)?.toSet().orEmpty() }

    override suspend fun guardar(ids: Set<String>) {
        withContext(dispatcher) { preferencias().edit().putStringSet(CLAVE_AVISADAS, ids.toSet()).apply() }
    }

    private companion object {
        const val POR_DEFECTO = true
    }
}
