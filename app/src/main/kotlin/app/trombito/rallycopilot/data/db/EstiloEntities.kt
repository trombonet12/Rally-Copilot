package app.trombito.rallycopilot.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Resumen del estilo de conducción de un recorrido (desde la v28), una fila por recorrido terminado. Se borra en
 * cascada con él. Guarda los acumulados (tiempos con límite y suma exceso × tiempo) y no las fracciones, para poder
 * sumar varios viajes sin perder exactitud. Desde la v30 guarda también la rosa G y los picos con su posición.
 */
@Entity(
    tableName = "estilo_recorrido",
    foreignKeys = [
        ForeignKey(
            entity = RecorridoEntity::class,
            parentColumns = ["id"],
            childColumns = ["idRecorrido"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class EstiloRecorridoEntity(
    @PrimaryKey val idRecorrido: Long,
    val segundos: Double,
    val distanciaM: Double,
    val maxFrenadaG: Float,
    val maxAceleracionG: Float,
    val maxLateralG: Float,
    val frenadasBruscas: Int,
    val aceleracionesBruscas: Int,
    val curvasBruscas: Int,
    val segundosConLimite: Double,
    val segundosSobreLimite: Double,
    val excesoKmhSegundos: Double,
    val suavidad: Int,
    /** Rosa G del viaje (v30): 32 celdas en segundos codificadas por el motor (`RosaG.codificar`); null: sin rosa. */
    val rosaG: String? = null,
    /** Picos G del viaje con posición (v30, solo en local): lista codificada por el motor; null: sin picos. */
    val picosG: String? = null,
)

@Dao
interface EstiloDao {
    @Upsert
    suspend fun guardar(estilo: EstiloRecorridoEntity)

    @Query("SELECT * FROM estilo_recorrido WHERE idRecorrido = :idRecorrido")
    fun observar(idRecorrido: Long): Flow<EstiloRecorridoEntity?>

    @Query("SELECT * FROM estilo_recorrido")
    fun observarTodos(): Flow<List<EstiloRecorridoEntity>>
}
