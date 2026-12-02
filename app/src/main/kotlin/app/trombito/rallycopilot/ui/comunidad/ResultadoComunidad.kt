package app.trombito.rallycopilot.ui.comunidad

import android.database.sqlite.SQLiteException
import app.trombito.rallycopilot.motor.comunidad.ComunidadInvalida
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Ejecuta [bloque] y devuelve su resultado o el fallo esperable de la comunidad (disco, base de datos, datos de otro
 * móvil no válidos). La cancelación de la corrutina nunca se traga.
 */
internal suspend fun <T> intentarComunidad(bloque: suspend () -> T): Result<T> =
    try {
        Result.success(bloque())
    } catch (cancelada: CancellationException) {
        throw cancelada
    } catch (fallo: IOException) {
        Result.failure(fallo)
    } catch (fallo: SQLiteException) {
        Result.failure(fallo)
    } catch (fallo: ComunidadInvalida) {
        Result.failure(fallo)
    } catch (fallo: IllegalStateException) {
        Result.failure(fallo)
    } catch (fallo: IllegalArgumentException) {
        Result.failure(fallo)
    }
