package app.trombito.rallycopilot.domain.tramos

import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.motor.tramos.SubtramoHecho
import app.trombito.rallycopilot.motor.tramos.Tramo
import kotlinx.coroutines.flow.Flow

/** Un tramo listo para cronometrar, su [tipo] y su mejor pasada hasta ahora (null si no tiene ninguna). */
data class TramoCronometrable(
    val tramo: Tramo,
    val mejor: Pasada?,
    val tipo: TipoTramo = TipoTramo.VIAJE,
)

/**
 * De dónde sale una pasada. [inicioMs] es el instante epoch de su salida. Si la grabó un recorrido, [recorridoId] lo
 * identifica y [puntosDesdeMs]..[puntosHastaMs] es el intervalo que ocupa en el reloj de los puntos de ese recorrido
 * (no es epoch): con él se recortan sus puntos.
 */
data class OrigenPasada(
    val inicioMs: Long,
    val recorridoId: Long? = null,
    val puntosDesdeMs: Long? = null,
    val puntosHastaMs: Long? = null,
)

/**
 * Qué tramos devuelve la lista: [TODOS] (de cualquier tipo, viajes incluidos: es lo que usan los cálculos), los
 * hechos al menos dos veces ([REPETIDOS]), los marcados como favoritos ([FAVORITOS], de cualquier tipo) o solo los
 * tramos-viaje ([VIAJES], el historial).
 */
enum class FiltroTramos { TODOS, REPETIDOS, FAVORITOS, VIAJES }

/**
 * Fila de «Mis tramos». [nombre] es el efectivo (el del usuario o, si no lo hay, el automático) y [nombrePropio] el
 * que puso el usuario (null si no lo ha cambiado). [subtitulo] son las carreteras del nombre automático
 * ([NombreAutomatico]), si las hay. [ultimoUsoMs] es epoch. [tipo]: viaje entero o tramo de vía; [via] sitúa un tramo
 * `VIA` en su carretera (null en un viaje), [carretera] es cómo se escribe esa carretera («Ma-15»; null si no se sabe)
 * y [mediaMs] el tiempo medio de sus pasadas (null sin pasadas). [pasadasSector] son las pasadas de trozo de un tramo
 * de vía que ha crecido (no cuentan en [pasadas]); mientras no tenga pasada completa, [idealMs] es la suma del mejor
 * tiempo de cada sector (null si no hay o si los sectores no cubren el tramo).
 */
data class ResumenTramo(
    val id: String,
    val nombre: String,
    val nombrePropio: String?,
    val longitudM: Double,
    val pasadas: Int,
    val mejorTotalMs: Long?,
    val ultimoUsoMs: Long,
    val favorito: Boolean,
    val subtitulo: String? = null,
    val tipo: TipoTramo = TipoTramo.VIAJE,
    val via: DatosVia? = null,
    val mediaMs: Long? = null,
    val carretera: String? = null,
    val pasadasSector: Int = 0,
    val idealMs: Long? = null,
)

/** Punto grabado de una pasada; [tiempoMs] está en el reloj del recorrido (monótono, no epoch). */
data class PuntoPasada(
    val lat: Double,
    val lon: Double,
    val tiempoMs: Long,
    val velocidadMs: Double?,
)

/**
 * Una pasada de un tramo con lo que necesita el análisis: su curva distancia-tiempo, su salida (epoch) y los
 * [puntos] grabados recortados a la pasada (vacíos si el recorrido ya no existe). [esMejor]: la de menor tiempo.
 * [recorridoId] es el viaje que la grabó (null si ya no existe): con él se abre su resumen.
 */
data class PasadaDetallada(
    val id: Long,
    val inicioMs: Long,
    val pasada: Pasada,
    val puntos: List<PuntoPasada>,
    val esMejor: Boolean,
    val recorridoId: Long? = null,
) {
    val totalMs: Long get() = pasada.totalMs
}

/** Lo que cuenta el perfil: recorridos terminados (distancia y fechas epoch) y tramos con sus pasadas. */
data class EstadisticasPerfil(
    val recorridos: Int,
    val distanciaTotalM: Double,
    val primerRecorridoMs: Long?,
    val ultimoRecorridoMs: Long?,
    val tramos: Int,
    val pasadas: Int,
)

/**
 * Un subtramo cronometrado en una conducción: el trozo de [desdeM] a [hastaM] (metros desde la salida de
 * [tramoRefId]) de [longitudM], recorrido a partir de [inicio] (epoch) en [tiempoMs]. [mejorMs] es el mejor tiempo
 * previo en ese trozo (null si ninguno lo cubría).
 */
data class SubtramoGuardado(
    val tramoRefId: String,
    val desdeM: Double,
    val hastaM: Double,
    val longitudM: Double,
    val inicio: Long,
    val tiempoMs: Long,
    val mejorMs: Long?,
)

/**
 * Pasada de un trozo de un tramo de vía que ha crecido (tabla `pasada_sector`): el trozo ocupa [desdeM]..[hastaM]
 * metros sobre la traza del tramo y las marcas de [pasada] van en la distancia propia del trozo (0 es [desdeM]).
 */
data class PasadaDeSector(
    val desdeM: Double,
    val hastaM: Double,
    val pasada: Pasada,
)

/**
 * Pasada real de una sección completa de la ruta guiada (tabla `pasada_seccion`). [clave] es la clave estable de la
 * sección (ids de sus tramos de vía unidos con «+», o su geometría si no tiene) y [longitudM] lo que mide su tramo; las
 * marcas de [pasada] van en la distancia de la sección (0 en su salida). No es la pasada de ningún tramo guardado.
 */
data class PasadaDeSeccion(
    val clave: String,
    val longitudM: Double,
    val pasada: Pasada,
)

/**
 * Tramos cronometrables y sus pasadas. El [Tramo.id] es estable y lo da quien lo crea; las pasadas se identifican por
 * un número que da el almacén. La mejor pasada de un tramo es la de menor tiempo total (a igualdad, la primera).
 */
@Suppress("TooManyFunctions") // el contrato del almacén de tramos: crono, lista, edición y análisis
interface RepositorioTramos {
    /**
     * Lista de «Mis tramos» según el [filtro], por último uso (el más reciente primero). Con REPETIDOS solo entran
     * los de al menos dos pasadas.
     */
    fun observarResumenes(filtro: FiltroTramos = FiltroTramos.TODOS): Flow<List<ResumenTramo>>

    /** Totales para el perfil, cada vez que cambian los recorridos, los tramos o las pasadas. */
    fun observarPerfil(): Flow<EstadisticasPerfil>

    /** La mejor pasada del tramo, cada vez que cambia; null si no hay tramo o pasadas. */
    fun observarMejorPasada(tramoId: String): Flow<Pasada?>

    /** Todos los tramos con su mejor pasada completa, para cronometrar (lectura única). */
    suspend fun cronometrables(): List<TramoCronometrable>

    suspend fun mejorPasada(tramoId: String): Pasada?

    /**
     * Los tramos-viaje (el historial de viajes; no entran en [cronometrables]): en guiado, el que cubre la ruta es su
     * referencia y un viaje repetido suma su pasada a uno de ellos. Sus pasadas salen de [pasadasParaSubtramos].
     */
    suspend fun viajes(): List<Tramo> = emptyList()

    /**
     * Las pasadas de los trozos (sectores) de un tramo de vía que ha crecido, por trozo y tiempo (una pasada dañada se
     * ignora). Nunca cuentan como pasada del tramo entero: de ellas sale el fantasma ideal mientras no haya una
     * completa. Vacío si el tramo no ha crecido.
     */
    suspend fun pasadasDeSector(tramoId: String): List<PasadaDeSector> = emptyList()

    /**
     * Las pasadas reales de las secciones completas de la ruta guiada, por clave de sección y de menor a mayor tiempo
     * (una pasada dañada se ignora). La primera de cada clave es el récord real de la sección.
     */
    suspend fun pasadasDeSeccion(): Map<String, List<PasadaDeSeccion>> = emptyMap()

    /**
     * Guarda la pasada real de una sección completa, que salió en el instante epoch [inicioMs]. Una repetida (misma
     * sección, salida y tiempo) no se duplica. Por defecto no hace nada (almacenes que no guardan secciones).
     */
    suspend fun guardarPasadaDeSeccion(
        seccion: PasadaDeSeccion,
        inicioMs: Long,
    ) = Unit

    /**
     * Todas las pasadas guardadas por tramo (la de menor tiempo primero), en una sola lectura, para comparar los
     * subtramos. Una pasada dañada se ignora.
     */
    suspend fun pasadasParaSubtramos(): Map<String, List<Pasada>>

    /**
     * Guarda un subtramo cronometrado de la conducción [recorridoId] (null si no hay) que empezó en el instante epoch
     * [inicioEpochMs].
     */
    suspend fun guardarSubtramo(
        recorridoId: Long?,
        hecho: SubtramoHecho,
        inicioEpochMs: Long,
    )

    /** Los subtramos de un recorrido, por hora de inicio. */
    fun observarSubtramosDeRecorrido(recorridoId: Long): Flow<List<SubtramoGuardado>>

    /** Los subtramos cuyo tramo de referencia es [tramoId], el más reciente primero. */
    fun observarSubtramosDeTramo(tramoId: String): Flow<List<SubtramoGuardado>>

    /** El tramo guardado, o null si no existe o está dañado. */
    suspend fun tramo(tramoId: String): Tramo?

    /** Todas las pasadas del tramo con sus puntos recortados, la más reciente primero (vacío si no existe). */
    suspend fun pasadasDetalladas(tramoId: String): List<PasadaDetallada>

    /** La mejor pasada del tramo con sus puntos recortados, o null si no hay. */
    suspend fun mejorPasadaDetallada(tramoId: String): PasadaDetallada?

    /**
     * Guarda un tramo nuevo con su primera pasada, en una sola transacción. [nombre] es el del usuario (null: se usa
     * [nombreAutomatico]); el último uso del tramo es la salida de la pasada.
     */
    @Suppress("LongParameterList") // los datos del tramo nuevo: tramo, dos nombres, fecha y primera pasada
    suspend fun crear(
        tramo: Tramo,
        nombre: String?,
        nombreAutomatico: String?,
        creadoEnMs: Long,
        primera: Pasada,
        origen: OrigenPasada,
    )

    /**
     * Guarda un tramo sin pasadas (importado de un GPX/KML o dibujado en el mapa). Su último uso es [creadoEnMs]; las
     * notas se generan al conducirlo o reconocerlo.
     */
    suspend fun crearSinPasadas(
        tramo: Tramo,
        nombre: String?,
        nombreAutomatico: String?,
        creadoEnMs: Long,
    )

    /** Guarda una pasada de un tramo existente, adelanta su último uso y devuelve su número; falla si no existe. */
    suspend fun guardarPasada(
        pasada: Pasada,
        origen: OrigenPasada,
    ): Long

    /** Cambia el nombre del usuario; vacío o null vuelve al automático. Falla si el tramo no existe. */
    suspend fun renombrar(
        tramoId: String,
        nombre: String?,
    )

    /** Marca o desmarca como favorito. Falla si el tramo no existe. */
    suspend fun marcarFavorito(
        tramoId: String,
        favorito: Boolean,
    )

    /**
     * Guarda los cortes de [sectores] y [microsectores] (metros desde la salida). Falla si el tramo no existe o los
     * cortes no son válidos para él; las pasadas ya hechas se reparten con los cortes nuevos al analizarlas.
     */
    suspend fun guardarCortes(
        tramoId: String,
        sectores: List<Double>,
        microsectores: List<Double>,
    )

    /** Borra el tramo y, en cascada, sus pasadas. */
    suspend fun borrar(tramoId: String)
}
