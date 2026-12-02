package app.trombito.rallycopilot.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** Pasadas propias por las celdas de la rejilla de tramos compartidos (tabla `pasada_celda`). */
@Dao
interface RejillaDao {
    /** Guarda la pasada; devuelve su id o -1 si ya había una de esa celda con el mismo inicio (no la duplica). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertar(pasada: PasadaCeldaEntity): Long

    /** Las pasadas de una celda, la más rápida primero. */
    @Query("SELECT * FROM pasada_celda WHERE celdaId = :celdaId ORDER BY totalMs, inicio, id")
    suspend fun pasadasDeCelda(celdaId: String): List<PasadaCeldaEntity>

    /** La mejor pasada de la celda con esa huella de geometría (la más rápida; a igual tiempo, la más antigua). */
    @Query(
        "SELECT * FROM pasada_celda WHERE celdaId = :celdaId AND huella = :huella " +
            "ORDER BY totalMs, inicio, id LIMIT 1",
    )
    suspend fun mejorDeCelda(
        celdaId: String,
        huella: String,
    ): PasadaCeldaEntity?

    /** La mejor pasada de cada celda con pasadas (cualquier huella), ordenadas por celda. */
    @Query(
        "SELECT p.* FROM pasada_celda p WHERE p.id = (SELECT q.id FROM pasada_celda q WHERE q.celdaId = p.celdaId " +
            "ORDER BY q.totalMs, q.inicio, q.id LIMIT 1) ORDER BY p.celdaId",
    )
    suspend fun mejoresPorCelda(): List<PasadaCeldaEntity>

    /** Las pasadas guardadas del viaje [recorridoId]. */
    @Query("SELECT * FROM pasada_celda WHERE recorridoId = :recorridoId ORDER BY inicio, id")
    suspend fun pasadasDeRecorrido(recorridoId: Long): List<PasadaCeldaEntity>

    @Query("SELECT COUNT(*) FROM pasada_celda")
    suspend fun contar(): Int
}
