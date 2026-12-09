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
 * sumar varios viajes sin perder exactitud.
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
