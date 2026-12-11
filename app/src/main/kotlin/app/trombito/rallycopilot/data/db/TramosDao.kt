package app.trombito.rallycopilot.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Lo que devuelve un `@Insert(IGNORE)` cuando la fila ya estaba (índice único). */
private const val SIN_INSERTAR = -1L

/** Pasadas de una misma sección (y longitud) que se conservan: las más rápidas. */
const val PASADAS_SECCION_MAX = 10

/** Diferencia (m) de longitud bajo la cual dos pasadas de sección con la misma clave son de la misma sección. */
const val SECCION_LONGITUD_TOL_M = 50.0

/** Resultados de los subtramos cronometrados durante las conducciones. */
@Dao
interface SubtramosDao {
    @Insert
    suspend fun insertar(subtramo: SubtramoEntity): Long

    @Query("SELECT * FROM subtramo WHERE recorridoId = :recorridoId ORDER BY inicio, id")
    fun observarDeRecorrido(recorridoId: Long): Flow<List<SubtramoEntity>>

    /** Los subtramos de un tramo de referencia, el más reciente primero. */
    @Query("SELECT * FROM subtramo WHERE tramoRefId = :tramoId ORDER BY inicio DESC, id DESC")
    fun observarDeTramo(tramoId: String): Flow<List<SubtramoEntity>>

    /**
     * Los subtramos aún sin situar en una carretera y sin intentarlo (los anteriores a la v21 y los recién guardados).
     * Uno intentado sin éxito queda con `sentido = DESCONOCIDO` y sin `viaRef` ([marcarNoSituable]): no se reintenta.
     */
    @Query("SELECT * FROM subtramo WHERE viaRef IS NULL AND sentido IS NULL ORDER BY id")
    suspend fun sinVia(): List<SubtramoEntity>

    /** Marca un subtramo sin carretera como intentado sin éxito (sin cambiar el esquema); devuelve filas tocadas. */
    @Query(
        "UPDATE subtramo SET sentido = 'DESCONOCIDO' WHERE id = :id AND viaRef IS NULL AND sentido IS NULL",
    )
    suspend fun marcarNoSituable(id: Long): Int

    /** Sitúa el subtramo en su carretera; devuelve las filas tocadas. */
    @Query(
        "UPDATE subtramo SET viaRef = :viaRef, pkDesde = :pkDesde, pkHasta = :pkHasta, sentido = :sentido " +
            "WHERE id = :id",
    )
    suspend fun situarEnVia(
        id: Long,
        viaRef: String,
        pkDesde: Double?,
        pkHasta: Double?,
        sentido: String,
    ): Int
}

@Suppress("TooManyFunctions") // un DAO por agregado: tramos, pasadas, mejores y la transacción de crear
@Dao
abstract class TramosDao {
    @Insert
    abstract suspend fun insertarTramo(tramo: TramoEntity)

    /** Devuelve -1 sin insertar si ya hay una pasada idéntica (mismo tramo, salida y tiempo): índice único. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertarPasada(pasada: PasadaEntity): Long

    @Query("SELECT id FROM pasada WHERE tramoId = :tramoId AND inicio = :inicio AND totalMs = :totalMs")
    abstract suspend fun idPasadaIdentica(
        tramoId: String,
        inicio: Long,
        totalMs: Long,
    ): Long?

    @Query("SELECT * FROM tramo ORDER BY creadoEn, id")
    abstract suspend fun tramos(): List<TramoEntity>

    @Query("SELECT * FROM tramo WHERE id = :id")
    abstract suspend fun tramo(id: String): TramoEntity?

    /** Los tramos de un [tipo] (`VIAJE` o `VIA`), por orden de creación. */
    @Query("SELECT * FROM tramo WHERE tipo = :tipo ORDER BY creadoEn, id")
    abstract suspend fun tramosPorTipo(tipo: String): List<TramoEntity>

    /** Los tramos de vía de la carretera [viaRef] recorridos en [sentido], por punto kilométrico de salida. */
    @Query(
        "SELECT * FROM tramo WHERE tipo = 'VIA' AND viaRef = :viaRef AND sentido = :sentido " +
            "ORDER BY pkDesde, creadoEn, id",
    )
    abstract suspend fun tramosViaDe(
        viaRef: String,
        sentido: String,
    ): List<TramoEntity>

    /** Los tramos de vía que aún no saben hacia dónde van (los anteriores a H31), por orden de creación. */
    @Query("SELECT * FROM tramo WHERE tipo = 'VIA' AND destino IS NULL ORDER BY creadoEn, id")
    abstract suspend fun tramosViaSinDestino(): List<TramoEntity>

    /**
     * Pone el [destino] y el nombre automático de un tramo de vía que no tenía destino. No toca `nombre` (el que
     * puso el usuario); devuelve las filas tocadas.
     */
    @Query(
        "UPDATE tramo SET destino = :destino, nombreAutomatico = :nombreAutomatico " +
            "WHERE id = :id AND tipo = 'VIA' AND destino IS NULL",
    )
    abstract suspend fun ponerDestinoVia(
        id: String,
        destino: String,
        nombreAutomatico: String?,
    ): Int

    /** Los tramos de vía de la carretera [viaRef] con cualquier sentido, por orden de creación. */
    @Query("SELECT * FROM tramo WHERE tipo = 'VIA' AND viaRef = :viaRef ORDER BY creadoEn, id")
    abstract suspend fun tramosViaDeCualquierSentido(viaRef: String): List<TramoEntity>

    @Query("SELECT * FROM pasada WHERE tramoId = :tramoId ORDER BY totalMs, id LIMIT 1")
    abstract suspend fun mejorPasada(tramoId: String): PasadaEntity?

    @Query("SELECT * FROM pasada WHERE tramoId = :tramoId ORDER BY totalMs, id LIMIT 1")
    abstract fun observarMejorPasada(tramoId: String): Flow<PasadaEntity?>

    @Query(
        "SELECT p.* FROM pasada p WHERE p.id = " +
            "(SELECT q.id FROM pasada q WHERE q.tramoId = p.tramoId ORDER BY q.totalMs, q.id LIMIT 1)",
    )
    abstract suspend fun mejoresPasadas(): List<PasadaEntity>

    @Query(
        "SELECT t.id, t.nombre, t.nombreAutomatico, t.longitudM, t.favorito, t.ultimoUso, " +
            "t.tipo, COUNT(p.id) AS pasadas, MIN(p.totalMs) AS mejorMs, CAST(AVG(p.totalMs) AS INTEGER) AS mediaMs, " +
            "t.viaRef, t.pkDesde, t.pkHasta, t.sentido, t.destino, t.recorridoOrigenId, " +
            "(SELECT COUNT(*) FROM pasada_sector s WHERE s.tramoId = t.id) AS pasadasSector " +
            "FROM tramo t LEFT JOIN pasada p ON p.tramoId = t.id " +
            "GROUP BY t.id ORDER BY t.ultimoUso DESC, t.creadoEn DESC, t.id",
    )
    abstract fun observarFilasResumen(): Flow<List<FilaResumenTramo>>

    @Query("SELECT * FROM pasada WHERE tramoId = :tramoId ORDER BY inicio DESC, id DESC")
    abstract suspend fun pasadas(tramoId: String): List<PasadaEntity>

    /** Todas las pasadas (tramo, tiempo total y marcas) de golpe, para el detector de subtramos. */
    @Query("SELECT tramoId, totalMs, marcas FROM pasada ORDER BY tramoId, totalMs, id")
    abstract suspend fun todasLasMarcasDePasadas(): List<FilaMarcasPasada>

    /** Puntos del recorrido dentro del intervalo (inclusive) del reloj de los puntos, en orden. */
    @Query(
        "SELECT lat, lon, tiempoMs, velocidadMs FROM recorrido_punto " +
            "WHERE recorridoId = :recorridoId AND tiempoMs BETWEEN :desdeMs AND :hastaMs ORDER BY orden",
    )
    abstract suspend fun puntosEntre(
        recorridoId: Long,
        desdeMs: Long,
        hastaMs: Long,
    ): List<FilaPuntoPasada>

    @Query(
        "SELECT COUNT(*) AS recorridos, COALESCE(SUM(distanciaM), 0.0) AS distanciaM, MIN(inicioMs) AS primeroMs, " +
            "MAX(inicioMs) AS ultimoMs FROM recorrido WHERE finMs IS NOT NULL",
    )
    abstract fun observarTotalesRecorridos(): Flow<TotalesRecorridos>

    @Query("SELECT (SELECT COUNT(*) FROM tramo) AS tramos, (SELECT COUNT(*) FROM pasada) AS pasadas")
    abstract fun observarContadores(): Flow<ContadoresTramos>

    /** Pone [nombre] (null: vuelve al automático); devuelve las filas tocadas. */
    @Query("UPDATE tramo SET nombre = :nombre WHERE id = :id")
    abstract suspend fun renombrar(
        id: String,
        nombre: String?,
    ): Int

    @Query("UPDATE tramo SET sectores = :sectores, microsectores = :microsectores WHERE id = :id")
    abstract suspend fun guardarCortes(
        id: String,
        sectores: String,
        microsectores: String,
    ): Int

    @Query("UPDATE tramo SET favorito = :favorito WHERE id = :id")
    abstract suspend fun marcarFavorito(
        id: String,
        favorito: Boolean,
    ): Int

    /** El último uso solo avanza. */
    @Query("UPDATE tramo SET ultimoUso = MAX(ultimoUso, :ms) WHERE id = :id")
    abstract suspend fun registrarUso(
        id: String,
        ms: Long,
    )

    @Query("DELETE FROM tramo WHERE id = :id")
    abstract suspend fun borrar(id: String)

    @Transaction
    open suspend fun crear(
        tramo: TramoEntity,
        primera: PasadaEntity,
    ): Long {
        insertarTramo(tramo)
        return anadirPasada(primera.copy(tramoId = tramo.id))
    }

    /** Devuelve -1 sin insertar si ya hay una pasada de sector idéntica (mismo tramo, salida y tiempo). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertarPasadaSector(pasada: PasadaSectorEntity): Long

    @Query("SELECT id FROM pasada_sector WHERE tramoId = :tramoId AND inicio = :inicio AND totalMs = :totalMs")
    abstract suspend fun idPasadaSectorIdentica(
        tramoId: String,
        inicio: Long,
        totalMs: Long,
    ): Long?

    /** Las pasadas de sector de un tramo (nunca cuentan como pasadas del tramo entero), por trozo y tiempo. */
    @Query("SELECT * FROM pasada_sector WHERE tramoId = :tramoId ORDER BY desdeM, totalMs, id")
    abstract suspend fun pasadasSector(tramoId: String): List<PasadaSectorEntity>

    @Query("SELECT COUNT(*) FROM pasada_sector")
    abstract suspend fun contarPasadasSector(): Int

    /** Devuelve -1 sin insertar si ya hay una pasada de sección idéntica (misma clave, salida y tiempo). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertarPasadaSeccion(pasada: PasadaSeccionEntity): Long

    /** Todas las pasadas de sección, por clave y de menor a mayor tiempo. */
    @Query("SELECT * FROM pasada_seccion ORDER BY clave, totalMs, id")
    abstract suspend fun pasadasSeccion(): List<PasadaSeccionEntity>

    /**
     * Borra las pasadas de la sección [clave] de longitud [longitudM] (± [toleranciaM]) que no están entre las
     * [conservar] más rápidas: las de otra longitud, aunque tengan la misma clave, son de otra sección y no cuentan.
     */
    @Query(
        "DELETE FROM pasada_seccion WHERE clave = :clave AND ABS(longitudM - :longitudM) <= :toleranciaM " +
            "AND id NOT IN (SELECT id FROM pasada_seccion WHERE clave = :clave " +
            "AND ABS(longitudM - :longitudM) <= :toleranciaM ORDER BY totalMs, id LIMIT :conservar)",
    )
    abstract suspend fun podarPasadasSeccion(
        clave: String,
        longitudM: Double,
        toleranciaM: Double,
        conservar: Int,
    ): Int

    /**
     * Borra las pasadas de sección cuya clave (ids de tramos de vía unidos con «+») nombra al tramo [tramoId]: ya no
     * existe (borrado o absorbido por una fusión) y la clave no volverá a salir. Los ids no llevan «+».
     */
    @Query("DELETE FROM pasada_seccion WHERE instr('+' || clave || '+', '+' || :tramoId || '+') > 0")
    abstract suspend fun borrarPasadasSeccionDe(tramoId: String): Int

    /**
     * Guarda la pasada de sección y deja solo las [PASADAS_SECCION_MAX] más rápidas de su clave y longitud (las lentas
     * no sirven de nada y cada una pesa lo que sus marcas; las de otra longitud no se tocan).
     */
    @Transaction
    open suspend fun anadirPasadaSeccion(pasada: PasadaSeccionEntity) {
        insertarPasadaSeccion(pasada)
        podarPasadasSeccion(pasada.clave, pasada.longitudM, SECCION_LONGITUD_TOL_M, PASADAS_SECCION_MAX)
    }

    /** Borra el tramo (y, en cascada, sus pasadas) y las pasadas de sección que lo nombran en su clave. */
    @Transaction
    open suspend fun borrarTramo(id: String) {
        borrarPasadasSeccionDe(id)
        borrar(id)
    }

    @Update
    abstract suspend fun actualizarTramo(tramo: TramoEntity): Int

    @Query("DELETE FROM pasada WHERE tramoId = :tramoId")
    abstract suspend fun borrarPasadas(tramoId: String): Int

    /** Pasa lo que cuelga de [origen] a [destino] sumando [desplazamientoM] a sus metros (también si son el mismo). */
    @Query(
        "UPDATE pasada_sector SET tramoId = :destino, desdeM = desdeM + :desplazamientoM, " +
            "hastaM = hastaM + :desplazamientoM WHERE tramoId = :origen",
    )
    abstract suspend fun moverPasadasSector(
        origen: String,
        destino: String,
        desplazamientoM: Double,
    ): Int

    @Query(
        "UPDATE subtramo SET tramoRefId = :destino, desdeM = desdeM + :desplazamientoM, " +
            "hastaM = hastaM + :desplazamientoM WHERE tramoRefId = :origen",
    )
    abstract suspend fun moverSubtramos(
        origen: String,
        destino: String,
        desplazamientoM: Double,
    ): Int

    @Query(
        "UPDATE marca SET tramoId = :destino, posicionM = posicionM + :desplazamientoM WHERE tramoId = :origen",
    )
    abstract suspend fun moverMarcas(
        origen: String,
        destino: String,
        desplazamientoM: Double,
    ): Int

    @Query(
        "UPDATE edicion_nota SET tramoId = :destino, posicionM = posicionM + :desplazamientoM " +
            "WHERE tramoId = :origen",
    )
    abstract suspend fun moverEdiciones(
        origen: String,
        destino: String,
        desplazamientoM: Double,
    ): Int

    /**
     * Funde los [trozos] (los tramos de vía que se unen, incluido el [superviviente] con su propio desplazamiento) en
     * el [superviviente], que llega ya con la traza, longitud, cortes y nombre del tramo unido, en una transacción.
     * Las pasadas completas de cada trozo pasan a ser pasadas de sector del superviviente (con el trozo como rango:
     * ya no son pasadas del tramo entero y nunca cuentan como tales); las pasadas de sector, los subtramos, las marcas
     * y las ediciones se reubican sumando el desplazamiento, y los tramos absorbidos se borran. Una pasada de sector
     * nunca se pierde: ni el superviviente ni lo absorbido se borran antes de haberla movido.
     */
    @Transaction
    open suspend fun fusionar(
        superviviente: TramoEntity,
        trozos: List<TrozoFusionado>,
    ) {
        actualizarTramo(superviviente)
        // El superviviente primero: su contenido ya está en el tramo y solo cambia de sitio.
        for (t in trozos.sortedByDescending { it.tramoId == superviviente.id }) {
            val d = t.desplazamientoM
            moverPasadasSector(t.tramoId, superviviente.id, d)
            moverSubtramos(t.tramoId, superviviente.id, d)
            moverMarcas(t.tramoId, superviviente.id, d)
            moverEdiciones(t.tramoId, superviviente.id, d)
            for (p in pasadas(t.tramoId)) {
                insertarPasadaSector(
                    PasadaSectorEntity(
                        tramoId = superviviente.id,
                        desdeM = d,
                        hastaM = t.hastaM,
                        inicio = p.inicio,
                        totalMs = p.totalMs,
                        marcas = p.marcas,
                        recorridoId = p.recorridoId,
                        puntosDesdeMs = p.puntosDesdeMs,
                        puntosHastaMs = p.puntosHastaMs,
                    ),
                )
            }
            borrarPasadas(t.tramoId)
            if (t.tramoId != superviviente.id) borrarTramo(t.tramoId)
        }
    }

    /** Guarda la pasada de sector y adelanta el último uso de su tramo a su salida. */
    @Transaction
    open suspend fun anadirPasadaSector(pasada: PasadaSectorEntity): Long {
        val nueva = insertarPasadaSector(pasada)
        // Ya estaba guardada (índice único): se devuelve la que hay, sin repetirla.
        val id =
            if (nueva != SIN_INSERTAR) nueva else idPasadaSectorIdentica(pasada.tramoId, pasada.inicio, pasada.totalMs)
        registrarUso(pasada.tramoId, pasada.inicio)
        return checkNotNull(id) { "La pasada de sector no se guardó" }
    }

    /** Guarda la pasada y adelanta el último uso de su tramo a su salida. */
    @Transaction
    open suspend fun anadirPasada(pasada: PasadaEntity): Long {
        val nueva = insertarPasada(pasada)
        // Ya estaba guardada (índice único): se devuelve la que hay, sin repetirla.
        val id = if (nueva != SIN_INSERTAR) nueva else idPasadaIdentica(pasada.tramoId, pasada.inicio, pasada.totalMs)
        registrarUso(pasada.tramoId, pasada.inicio)
        return checkNotNull(id) { "La pasada no se guardó" }
    }
}
