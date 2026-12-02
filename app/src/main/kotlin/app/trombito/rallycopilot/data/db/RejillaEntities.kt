package app.trombito.rallycopilot.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Pasada propia por una celda de la rejilla de tramos compartidos (`rejilla-mallorca`, H37): lo que cronometra por
 * debajo cada viaje y luego alimenta el ranking del grupo. [celdaId] es el id estable de la celda (`es.07.ma-10.c.012`)
 * y [huella] la de su geometría cuando se cronometró (una pasada solo es comparable con las de la misma huella).
 * [inicio] es el instante (epoch ms) en que se cruzó la salida de la celda, [totalMs] el tiempo de salida a meta y
 * [marcas] la curva distancia-tiempo con el formato de `CodecTramos` (la misma que las marcas de [PasadaEntity]). No
 * lleva coordenadas. [recorridoId] es el viaje de origen (null si ese viaje se borra, o si la pasada llega de otro
 * móvil). `(celdaId, inicio)` es único: guardar dos veces la misma pasada no la duplica.
 */
@Entity(
    tableName = "pasada_celda",
    foreignKeys = [
        ForeignKey(
            entity = RecorridoEntity::class,
            parentColumns = ["id"],
            childColumns = ["recorridoId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["celdaId", "totalMs"]),
        Index(value = ["celdaId", "inicio"], unique = true),
        Index(value = ["recorridoId"]),
    ],
)
data class PasadaCeldaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val celdaId: String,
    val huella: String,
    val inicio: Long,
    val totalMs: Long,
    val marcas: String,
    val recorridoId: Long? = null,
)
