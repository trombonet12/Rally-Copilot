package app.trombito.rallycopilot.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Grupos de amigos, sus miembros, los mensajes recibidos y las pasadas verificadas (tablas de H38–H41). */
@Suppress("TooManyFunctions") // una función por consulta de grupos, miembros, mensajes y pasadas
@Dao
interface ComunidadDao {
    @Query("SELECT * FROM grupo ORDER BY creadoEn, id")
    fun grupos(): Flow<List<GrupoEntity>>

    @Query("SELECT * FROM grupo ORDER BY creadoEn, id")
    suspend fun gruposAhora(): List<GrupoEntity>

    @Query("SELECT * FROM grupo WHERE id = :id")
    suspend fun grupo(id: String): GrupoEntity?

    /** Devuelve -1 si el grupo ya estaba. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertarGrupo(grupo: GrupoEntity): Long

    /** Borra el grupo y, en cascada, sus miembros, mensajes y pasadas. */
    @Query("DELETE FROM grupo WHERE id = :id")
    suspend fun borrarGrupo(id: String)

    @Query("SELECT * FROM miembro ORDER BY seudonimo, autor")
    fun miembros(): Flow<List<MiembroEntity>>

    @Query("SELECT * FROM miembro WHERE grupoId = :grupoId ORDER BY seudonimo, autor")
    suspend fun miembrosDe(grupoId: String): List<MiembroEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarMiembro(miembro: MiembroEntity)

    /** Un miembro conocido solo por sus pasadas: no pisa lo que ya se sabe de él. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertarMiembroSiFalta(miembro: MiembroEntity)

    @Query("UPDATE miembro SET seudonimo = :seudonimo, color = :color WHERE autor = :autor")
    suspend fun actualizarMiembroEnTodos(
        autor: String,
        seudonimo: String,
        color: Int,
    )

    /** Devuelve -1 si ya había un mensaje con ese contenido (clave de deduplicación). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertarMensaje(mensaje: MensajeGrupoEntity): Long

    @Query("SELECT texto FROM mensaje_grupo WHERE grupoId = :grupoId ORDER BY clave")
    suspend fun textosDeMensajes(grupoId: String): List<String>

    /** Devuelve -1 si ya había una pasada con ese contenido. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertarPasada(pasada: PasadaGrupoEntity): Long

    @Query(
        "SELECT COUNT(*) FROM pasada_grupo WHERE grupoId = :grupoId AND autor = :autor AND celdaId = :celdaId " +
            "AND dia = :dia AND totalMs = :totalMs",
    )
    suspend fun contarPasada(
        grupoId: String,
        autor: String,
        celdaId: String,
        dia: String,
        totalMs: Long,
    ): Int

    /**
     * Pasadas de la celda en todos mis grupos SIN curva (las marcas van como un par ficticio: la clasificación solo
     * usa tiempo, día y autor), para no cargar miles de curvas en cada cambio.
     */
    @Query(
        "SELECT grupoId, autor, celdaId, huella, dia, totalMs, '0:0;0:0' AS marcas, seudonimo, color, firmaOk, " +
            "recibidoEn FROM pasada_grupo WHERE celdaId = :celdaId AND firmaOk = 1",
    )
    fun ligerasDeCelda(celdaId: String): Flow<List<PasadaGrupoEntity>>

    /** Las pasadas de la celda en todos mis grupos CON su curva real (una sola celda: pocas filas). */
    @Query("SELECT * FROM pasada_grupo WHERE celdaId = :celdaId AND firmaOk = 1")
    fun deCelda(celdaId: String): Flow<List<PasadaGrupoEntity>>

    /** Todas las pasadas de un grupo, sin curva (ver [ligerasDeCelda]). */
    @Query(
        "SELECT grupoId, autor, celdaId, huella, dia, totalMs, '0:0;0:0' AS marcas, seudonimo, color, firmaOk, " +
            "recibidoEn FROM pasada_grupo WHERE grupoId = :grupoId AND firmaOk = 1",
    )
    fun ligerasDeGrupo(grupoId: String): Flow<List<PasadaGrupoEntity>>

    /** Las últimas pasadas recibidas o enviadas del grupo, con su curva. */
    @Query(
        "SELECT * FROM pasada_grupo WHERE grupoId = :grupoId AND firmaOk = 1 " +
            "ORDER BY recibidoEn DESC, dia DESC, celdaId, autor LIMIT :limite",
    )
    fun ultimas(
        grupoId: String,
        limite: Int,
    ): Flow<List<PasadaGrupoEntity>>

    @Query("SELECT COUNT(*) FROM pasada_grupo WHERE grupoId = :grupoId")
    suspend fun contarPasadas(grupoId: String): Int
}
