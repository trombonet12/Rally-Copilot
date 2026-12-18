package app.trombito.rallycopilot.data.region

import app.trombito.rallycopilot.motor.region.CapaRegion

/** Por qué falló una operación del gestor de regiones. */
enum class ErrorRegiones {
    /** No hay `regiones.json` instalado ni se pudo bajar. */
    SIN_INDICE,

    /** La región pedida no está en `regiones.json`. */
    REGION_DESCONOCIDA,

    /** Se cortó la red o el servidor no responde (los `.part` se conservan: reintentar reanuda). */
    SIN_RED,

    /** Un archivo bajado no coincide con su SHA-256 o su tamaño (ya se borró; reintentar lo baja de cero). */
    HASH_INCORRECTO,

    /** No hay espacio libre para lo que falta por bajar. */
    SIN_ESPACIO,

    /** No se pudo escribir o mover un archivo ya descargado. */
    DISCO,
}

/** Cómo acabó una instalación o actualización de región. */
sealed interface ResultadoRegiones {
    /**
     * La región (y el pack base) quedaron al día. [opcionalesOmitidos] es true si se pidieron archivos opcionales y no
     * se bajaron por estar en una red de datos (solo se bajan con Wi-Fi).
     */
    data class Instalada(
        val opcionalesOmitidos: Boolean = false,
    ) : ResultadoRegiones

    data class Fallo(
        val motivo: ErrorRegiones,
    ) : ResultadoRegiones
}

/** Lo que consta de una región instalada. */
data class InstalacionRegion(
    /** Versión corta (8 hex) de sus archivos; `anterior` si son los datos de Mallorca de antes del contrato. */
    val version: String,
    /** Tamaño en disco de sus archivos. */
    val bytes: Long,
    /** Cuándo se instaló (ms desde 1970); null si son los datos de Mallorca de antes. */
    val instaladaEn: Long?,
    /** El índice publica archivos distintos de los instalados. */
    val actualizable: Boolean,
    /** Son los datos de Mallorca ya descargados (cuentan como `es-ib` sin redescargar). */
    val legado: Boolean,
    /** Hay archivos opcionales (relieve, curvas...) que no se han bajado. */
    val opcionalesPendientes: Boolean,
    /** El relieve (archivos opcionales de la región) está instalado: la región publica alguno y no falta ninguno. */
    val relieveInstalado: Boolean = false,
)

/** Una región del índice con lo que cuesta bajarla y su instalación, si la hay. */
data class RegionDisponible(
    val id: String,
    val nombre: String,
    /** Tamaño de lo imprescindible (sin los archivos opcionales). */
    val bytesObligatorios: Long,
    /** Tamaño de los archivos opcionales (se bajan solo con Wi-Fi y si se piden). */
    val bytesOpcionales: Long,
    val instalacion: InstalacionRegion?,
    /** false si el índice la lista pero aún no publica datos («Pronto»). */
    val disponible: Boolean = true,
)

/** Bytes hechos y totales de una capa (datos o relieve) dentro de la descarga de una región. */
data class ProgresoCapa(
    val capa: CapaRegion,
    val hechos: Long,
    val totales: Long,
)

/**
 * La descarga en curso: la región que se instala (el pack base va dentro) y los bytes hechos y totales. [capas]
 * desglosa el progreso por capa (solo las que se están bajando: datos y/o relieve).
 */
data class DescargaRegion(
    val id: String,
    val hechos: Long,
    val totales: Long,
    val capas: List<ProgresoCapa> = emptyList(),
)

/**
 * Todo lo que necesita la pantalla de regiones.
 *
 * @property hayIndice false mientras no haya `regiones.json` (la lista está vacía).
 * @property base el pack base nacional (`es-base`) si está instalado.
 * @property descarga la descarga en curso, o null.
 * @property error el último fallo y la región a la que afectó (se borra al empezar otra operación).
 * @property buscandoIndice se está bajando `regiones.json` en este momento.
 */
data class EstadoRegiones(
    val hayIndice: Boolean = false,
    val disponibles: List<RegionDisponible> = emptyList(),
    val base: InstalacionRegion? = null,
    val descarga: DescargaRegion? = null,
    val error: ErrorRegiones? = null,
    val errorEnRegion: String? = null,
    val buscandoIndice: Boolean = false,
) {
    val instaladas: List<RegionDisponible> get() = disponibles.filter { it.instalacion != null }
}

/**
 * El progreso de cada capa: [totales] por capa, lo ya [hechos] (unidades terminadas) y, de la capa [enCurso], los
 * [parcial] bytes de la unidad que se está bajando.
 */
internal fun progresoPorCapa(
    totales: Map<CapaRegion, Long>,
    hechos: Map<CapaRegion, Long>,
    enCurso: CapaRegion?,
    parcial: Long,
): List<ProgresoCapa> =
    totales.map { (capa, total) ->
        ProgresoCapa(capa, (hechos[capa] ?: 0L) + if (capa == enCurso) parcial else 0L, total)
    }
