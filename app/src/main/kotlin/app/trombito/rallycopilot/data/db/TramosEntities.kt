package app.trombito.rallycopilot.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Tramo cronometrable. [traza] es una polilínea codificada (precisión 1e-6), [sectores] y [microsectores] los cortes en
 * metros separados por comas (vacío si no hay) y [creadoEn] milisegundos epoch. [nombre] es el que pone el usuario y
 * [nombreAutomatico] el que se compone al crearlo; [ultimoUso] (epoch) es la salida de la última pasada.
 *
 * Desde la v21 hay dos [tipo]: `VIAJE` (un trayecto entero, lo que había hasta entonces) y `VIA` (un tramo de vía: un
 * trozo de carretera [viaRef] entre los puntos kilométricos [pkDesde]..[pkHasta] en un [sentido] `CRECIENTE`,
 * `DECRECIENTE` o `DESCONOCIDO`). [destino] es el destino del viaje y [recorridoOrigenId] el viaje del que salió un
 * tramo de vía (sin clave foránea: el tramo sobrevive a ese recorrido).
 */
@Entity(
    tableName = "tramo",
    indices = [Index(value = ["tipo"]), Index(value = ["viaRef", "sentido"])],
)
data class TramoEntity(
    @PrimaryKey val id: String,
    val nombre: String?,
    val traza: String,
    val longitudM: Double,
    val sectores: String,
    val microsectores: String,
    val creadoEn: Long,
    val nombreAutomatico: String? = null,
    @ColumnInfo(defaultValue = "0") val favorito: Boolean = false,
    @ColumnInfo(defaultValue = "0") val ultimoUso: Long = 0,
    @ColumnInfo(defaultValue = "'VIAJE'") val tipo: String = TIPO_VIAJE,
    val viaRef: String? = null,
    val pkDesde: Double? = null,
    val pkHasta: Double? = null,
    val sentido: String? = null,
    val destino: String? = null,
    val recorridoOrigenId: Long? = null,
)

/** Valores de [TramoEntity.tipo]. */
const val TIPO_VIAJE = "VIAJE"
const val TIPO_VIA = "VIA"

/**
 * Pasada completa de un tramo; se borra en cascada con él. [inicio] es el instante epoch de la salida y [marcas] la
 * curva distancia-tiempo codificada (ver `CodecTramos`). [recorridoId] es la conducción que la grabó (null si se
 * borró o no se conserva) y [puntosDesdeMs]..[puntosHastaMs] el intervalo, en el reloj de los puntos de ese recorrido
 * (`recorrido_punto.tiempoMs`, no epoch), que ocupa la pasada: sirve para recortar sus puntos.
 */
@Entity(
    tableName = "pasada",
    foreignKeys = [
        ForeignKey(
            entity = TramoEntity::class,
            parentColumns = ["id"],
            childColumns = ["tramoId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = RecorridoEntity::class,
            parentColumns = ["id"],
            childColumns = ["recorridoId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices =
        [
            Index(value = ["tramoId", "totalMs"]),
            Index(value = ["recorridoId"]),
            // Salvaguarda (v27): la misma pasada (tramo, salida y tiempo) no se guarda dos veces.
            Index(value = ["tramoId", "inicio", "totalMs"], unique = true),
        ],
)
data class PasadaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tramoId: String,
    val inicio: Long,
    val totalMs: Long,
    val marcas: String,
    val recorridoId: Long? = null,
    val puntosDesdeMs: Long? = null,
    val puntosHastaMs: Long? = null,
)

/**
 * Pasada de sector: la que hizo un trozo de un tramo de vía unido (H34, ver `FusionadorTramosVia`) o un trozo que cubre
 * solo parte de un tramo guardado. Vive en su propia tabla y no en [PasadaEntity] a propósito: así ninguna consulta de
 * pasadas completas (récord, media, contadores, lista de pasadas, `mejoresPasadas`) la puede contar por error como
 * pasada del tramo entero, y el récord total del tramo unido solo existe cuando se completa entero.
 *
 * [desdeM]..[hastaM] son los metros del trozo sobre la traza del tramo (el trozo original, ya reubicado) y [marcas] la
 * curva distancia-tiempo codificada en la distancia propia del trozo (0 es [desdeM]; la marca se sitúa en el tramo
 * sumándole [desdeM]), como las marcas de [PasadaEntity]. El resto de campos son los de [PasadaEntity]. Se borra en
 * cascada con su tramo.
 */
@Entity(
    tableName = "pasada_sector",
    foreignKeys = [
        ForeignKey(
            entity = TramoEntity::class,
            parentColumns = ["id"],
            childColumns = ["tramoId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = RecorridoEntity::class,
            parentColumns = ["id"],
            childColumns = ["recorridoId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices =
        [
            Index(value = ["tramoId", "desdeM"]),
            Index(value = ["recorridoId"]),
            // Salvaguarda (v27): la misma pasada (tramo, salida y tiempo) no se guarda dos veces.
            Index(value = ["tramoId", "inicio", "totalMs"], unique = true),
        ],
)
data class PasadaSectorEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tramoId: String,
    val desdeM: Double,
    val hastaM: Double,
    val inicio: Long,
    val totalMs: Long,
    val marcas: String,
    val recorridoId: Long? = null,
    val puntosDesdeMs: Long? = null,
    val puntosHastaMs: Long? = null,
)

/**
 * Pasada real de una sección completa de la ruta guiada (v30): lo que se tardó de la salida a la meta de la sección,
 * que une tramos de vía y viajes conocidos. Una sección no es un tramo (no está en `tramo`, no sale en «Mis tramos» ni
 * cuenta como pasada de nadie), así que vive en su propia tabla y sin clave foránea. [clave] es el id de la sección
 * (ids de sus tramos de vía unidos con «+», `g:` y su salida y meta si no tiene ninguno, o `ruta:` y un resumen si es
 * muy larga; no depende de los viajes que den el fantasma), [longitudM] lo que mide su tramo virtual
 * (dos secciones con la misma clave pero distinta longitud no son la misma), [inicio] la salida (epoch) y [marcas] la
 * curva distancia-tiempo codificada, 0 en la salida de la sección, como las de [PasadaEntity].
 */
@Entity(
    tableName = "pasada_seccion",
    indices =
        [
            Index(value = ["clave", "totalMs"]),
            // La misma pasada (sección, salida y tiempo) no se guarda dos veces.
            Index(value = ["clave", "inicio", "totalMs"], unique = true),
        ],
)
data class PasadaSeccionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clave: String,
    val longitudM: Double,
    val inicio: Long,
    val totalMs: Long,
    val marcas: String,
)

/**
 * Dónde cae sobre la traza unida un tramo que se funde en otro: [desplazamientoM] es dónde empieza y [hastaM] dónde
 * acaba (lo que da `FusionTramosVia`). Lo que está en su distancia propia (pasadas, subtramos, marcas, ediciones) se
 * reubica sumando [desplazamientoM].
 */
data class TrozoFusionado(
    val tramoId: String,
    val desplazamientoM: Double,
    val hastaM: Double,
)

/**
 * Resultado de un trozo cronometrado de un tramo guardado durante una conducción (subtramo). [desdeM]..[hastaM] son
 * metros sobre la traza del tramo de referencia [tramoRefId] y [longitudM] su longitud; [inicio] es la entrada (epoch
 * ms), [tiempoMs] lo que se tardó y [mejorMs] el mejor tiempo previo en ese trozo (null si era el primero). Las cuatro
 * coordenadas son los extremos del trozo. Desde la v21, [viaRef], [pkDesde], [pkHasta] y [sentido] sitúan el
 * trozo en su vía (null si no se conoce). Se borra en cascada con su recorrido y con su tramo de referencia.
 */
@Entity(
    tableName = "subtramo",
    foreignKeys = [
        ForeignKey(
            entity = RecorridoEntity::class,
            parentColumns = ["id"],
            childColumns = ["recorridoId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TramoEntity::class,
            parentColumns = ["id"],
            childColumns = ["tramoRefId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["recorridoId"]), Index(value = ["tramoRefId"])],
)
data class SubtramoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recorridoId: Long?,
    val tramoRefId: String,
    val desdeM: Double,
    val hastaM: Double,
    val longitudM: Double,
    val inicio: Long,
    val tiempoMs: Long,
    val mejorMs: Long?,
    val latDesde: Double,
    val lonDesde: Double,
    val latHasta: Double,
    val lonHasta: Double,
    val viaRef: String? = null,
    val pkDesde: Double? = null,
    val pkHasta: Double? = null,
    val sentido: String? = null,
)

/** Una pasada reducida a lo que necesita el detector de subtramos: su tramo, su tiempo total y su curva (consulta). */
data class FilaMarcasPasada(
    val tramoId: String,
    val totalMs: Long,
    val marcas: String,
)

/** Fila de la lista de tramos: el tramo con el resumen de sus pasadas (consulta, no tabla). */
data class FilaResumenTramo(
    val id: String,
    val nombre: String?,
    val nombreAutomatico: String?,
    val longitudM: Double,
    val favorito: Boolean,
    val ultimoUso: Long,
    val pasadas: Int,
    val mejorMs: Long?,
    val tipo: String,
    val mediaMs: Long? = null,
    val viaRef: String? = null,
    val pkDesde: Double? = null,
    val pkHasta: Double? = null,
    val sentido: String? = null,
    val destino: String? = null,
    val recorridoOrigenId: Long? = null,
    val pasadasSector: Int = 0,
)

/** Punto de un recorrido (consulta de recorte, sin el id del recorrido). */
data class FilaPuntoPasada(
    val lat: Double,
    val lon: Double,
    val tiempoMs: Long,
    val velocidadMs: Double?,
)

/** Totales de los recorridos terminados (consulta, no tabla). */
data class TotalesRecorridos(
    val recorridos: Int,
    val distanciaM: Double,
    val primeroMs: Long?,
    val ultimoMs: Long?,
)

/** Cuántos tramos y pasadas hay (consulta, no tabla). */
data class ContadoresTramos(
    val tramos: Int,
    val pasadas: Int,
)
