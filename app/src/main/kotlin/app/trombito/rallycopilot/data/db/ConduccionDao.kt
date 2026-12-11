package app.trombito.rallycopilot.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AjustesConduccionDao {
    @Query("SELECT * FROM ajustes_conduccion WHERE id = $FILA_UNICA")
    fun observar(): Flow<AjustesConduccionEntity?>

    @Upsert
    suspend fun guardar(ajustes: AjustesConduccionEntity)
}

@Dao
interface GuiadoPendienteDao {
    @Query("SELECT * FROM guiado_pendiente WHERE id = $FILA_UNICA")
    fun observar(): Flow<GuiadoPendienteEntity?>

    @Upsert
    suspend fun guardar(guiado: GuiadoPendienteEntity)

    @Query("DELETE FROM guiado_pendiente")
    suspend fun borrar()
}

@Suppress("TooManyFunctions") // recorridos, sus puntos y el factor de calibración que se guarda al cerrarlos
@Dao
abstract class RecorridosDao {
    @Insert
    abstract suspend fun insertar(recorrido: RecorridoEntity): Long

    @Insert
    abstract suspend fun insertarPuntos(puntos: List<RecorridoPuntoEntity>)

    @Query("SELECT MAX(orden) FROM recorrido_punto WHERE recorridoId = :id")
    abstract suspend fun ultimoOrden(id: Long): Int?

    @Query("SELECT * FROM recorrido WHERE id = :id")
    abstract suspend fun recorrido(id: Long): RecorridoEntity?

    @Query("SELECT * FROM recorrido_punto WHERE recorridoId = :id ORDER BY orden")
    abstract suspend fun puntos(id: Long): List<RecorridoPuntoEntity>

    @Query("SELECT * FROM recorrido WHERE finMs IS NOT NULL ORDER BY inicioMs DESC, id DESC")
    abstract fun observarTerminados(): Flow<List<RecorridoEntity>>

    /** Ids de los [limite] recorridos terminados más recientes (el orden de [observarTerminados]). */
    @Query("SELECT id FROM recorrido WHERE finMs IS NOT NULL ORDER BY inicioMs DESC, id DESC LIMIT :limite")
    abstract suspend fun idsTerminadosRecientes(limite: Int): List<Long>

    /**
     * Ids de los recorridos terminados cuyo último punto cae en la caja dada (el destino ± unos cientos de metros), el
     * más reciente primero, hasta [limite]. El último punto se busca por la clave (recorridoId, orden): no se leen los
     * demás puntos.
     */
    @Query(
        """
        SELECT r.id FROM recorrido r
        JOIN recorrido_punto p ON p.recorridoId = r.id
            AND p.orden = (SELECT MAX(orden) FROM recorrido_punto WHERE recorridoId = r.id)
        WHERE r.finMs IS NOT NULL
            AND p.lat BETWEEN :latMin AND :latMax AND p.lon BETWEEN :lonMin AND :lonMax
        ORDER BY r.inicioMs DESC, r.id DESC
        LIMIT :limite
        """,
    )
    abstract suspend fun idsTerminadosHacia(
        latMin: Double,
        latMax: Double,
        lonMin: Double,
        lonMax: Double,
        limite: Int,
    ): List<Long>

    /**
     * Ids de los recorridos terminados con algún punto en la caja dada (la zona por la que se circula), el más
     * reciente primero, hasta [limite]: de ahí salen las trazas habituales del camino probable en conducción libre.
     */
    @Query(
        """
        SELECT r.id FROM recorrido r
        WHERE r.finMs IS NOT NULL
            AND EXISTS (
                SELECT 1 FROM recorrido_punto p
                WHERE p.recorridoId = r.id
                    AND p.lat BETWEEN :latMin AND :latMax AND p.lon BETWEEN :lonMin AND :lonMax
            )
        ORDER BY r.inicioMs DESC, r.id DESC
        LIMIT :limite
        """,
    )
    abstract suspend fun idsTerminadosPorZona(
        latMin: Double,
        latMax: Double,
        lonMin: Double,
        lonMax: Double,
        limite: Int,
    ): List<Long>

    /** Un punto de cada [cada] del recorrido (por `orden`) y siempre el último, en orden. */
    @Query(
        """
        SELECT * FROM recorrido_punto
        WHERE recorridoId = :id
            AND (orden % :cada = 0 OR orden = (SELECT MAX(orden) FROM recorrido_punto WHERE recorridoId = :id))
        ORDER BY orden
        """,
    )
    abstract suspend fun puntosMuestreados(
        id: Long,
        cada: Int,
    ): List<RecorridoPuntoEntity>

    @Query("SELECT * FROM calibracion WHERE id = $FILA_UNICA")
    abstract suspend fun calibracion(): CalibracionEntity?

    @Upsert
    abstract suspend fun guardarCalibracion(calibracion: CalibracionEntity)

    @Query("SELECT id FROM recorrido WHERE finMs IS NULL ORDER BY id")
    abstract suspend fun idsEnCurso(): List<Long>

    @Query("UPDATE recorrido SET finMs = :finMs, distanciaM = :distanciaM WHERE id = :id")
    abstract suspend fun cerrar(
        id: Long,
        finMs: Long,
        distanciaM: Double,
    )

    /** Recorridos terminados que aún no se han troceado en tramos de vía, los más antiguos primero. */
    @Query("SELECT * FROM recorrido WHERE finMs IS NOT NULL AND viasTroceadas = 0 ORDER BY inicioMs, id")
    abstract suspend fun recorridosSinTrocear(): List<RecorridoEntity>

    /** Marca el recorrido como troceado; devuelve las filas tocadas. */
    @Query("UPDATE recorrido SET viasTroceadas = 1 WHERE id = :id")
    abstract suspend fun marcarTroceado(id: Long): Int

    /** Guarda el tiempo previsto (segundos) de un recorrido; devuelve las filas tocadas. */
    @Query("UPDATE recorrido SET tiempoPrevistoS = :segundos WHERE id = :id")
    abstract suspend fun guardarTiempoPrevisto(
        id: Long,
        segundos: Double?,
    ): Int

    /** Guarda el tiempo total estimado (segundos) que se enseñó al salir; devuelve las filas tocadas. */
    @Query("UPDATE recorrido SET llegadaEstimadaS = :segundos WHERE id = :id")
    abstract suspend fun guardarLlegadaEstimada(
        id: Long,
        segundos: Double?,
    ): Int

    /** Marca el recorrido como llegado al destino pedido al empezar; devuelve las filas tocadas. */
    @Query("UPDATE recorrido SET llegado = 1 WHERE id = :id")
    abstract suspend fun marcarLlegado(id: Long): Int

    @Query("DELETE FROM recorrido WHERE id = :id")
    abstract suspend fun borrar(id: Long)

    /** Añade los puntos a continuación de los existentes: el `orden` que traigan se ignora y se reasigna. */
    @Transaction
    open suspend fun anadirPuntos(
        id: Long,
        puntos: List<RecorridoPuntoEntity>,
    ) {
        val primero = (ultimoOrden(id) ?: -1) + 1
        insertarPuntos(puntos.mapIndexed { i, p -> p.copy(recorridoId = id, orden = primero + i) })
    }
}
