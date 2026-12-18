package app.trombito.rallycopilot.motor.alertas

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import java.time.Instant

/** Clase de incidencia de tráfico, ya reducida a lo que importa al conductor. */
enum class TipoIncidencia {
    OBRAS,
    ACCIDENTE,
    RETENCION,
    CORTE,
    METEO,
    OTRA,
}

/**
 * Qué es en concreto una incidencia de tipo [TipoIncidencia.METEO] u [TipoIncidencia.OTRA]: solo afina el icono y el
 * título (el tipo manda sobre filtros, voz y prioridad). [tipo] es el tipo al que pertenece.
 */
enum class SubtipoIncidencia(
    val tipo: TipoIncidencia,
) {
    DESPRENDIMIENTO(TipoIncidencia.METEO),
    INUNDACION(TipoIncidencia.METEO),
    NIEVE(TipoIncidencia.METEO),
    NIEBLA(TipoIncidencia.METEO),
    VIENTO(TipoIncidencia.METEO),
    AVERIADO(TipoIncidencia.OTRA),
    INCENDIO(TipoIncidencia.OTRA),
    OBJETO(TipoIncidencia.OTRA),
    VERTIDO(TipoIncidencia.OTRA),
    EVENTO(TipoIncidencia.OTRA),
    VEHICULO_ESPECIAL(TipoIncidencia.OTRA),
    FIRME_DETERIORADO(TipoIncidencia.OTRA),
}

/** Cómo afecta una incidencia a los carriles (gestión del tráfico de DATEX) o un límite temporal de velocidad. */
enum class MatizIncidencia {
    CARRIL_CORTADO,
    CIRCULACION_ALTERNA,
    DESVIO,
    CARRIL_ESTRECHO,
    LIMITE_TEMPORAL,
}

/** Gravedad aproximada (DATEX: lowest/low = baja, medium = media, high/highest = alta). */
enum class GravedadIncidencia {
    BAJA,
    MEDIA,
    ALTA,
}

/**
 * Incidencia de tráfico vigente. [puntos] son WGS84: uno si es puntual o, si es un tramo, desde y hasta (en el orden
 * en que se indican, que no tiene por qué ser el de la marcha). [descripcion] es una frase corta en español ya hecha
 * («Obras en Ma-15, calzada cortada»); [fin] es `null` si no tiene fecha de fin prevista.
 *
 * Datos extra para el bocadillo del mapa, todos `null` si el feed no los trae: [pkDesde]/[pkHasta] son el punto
 * kilométrico menor y mayor (`pkHasta` solo si hay dos distintos); [sentido] es el destino de la vía o, si no hay, el
 * sentido de la marcha en español («este», «suroeste», «ambos sentidos»); [municipio] el o los municipios;
 * [carrilesAfectados] un resumen («carril derecho», «arcén», «todos los carriles»); [limiteTemporalKmh] el límite
 * temporal de velocidad y [comentario] el comentario público de la DGT. [fuente] es quien publica el dato («DGT»,
 * «SCT», «Trafikoa»); la pone el repositorio, no el lector. [subtipo] y [matiz] afinan el icono y el bocadillo
 * (`null` si no hay o no se reconocen).
 */
data class Incidencia(
    val id: String,
    val tipo: TipoIncidencia,
    val puntos: List<PuntoGeo>,
    val carretera: String?,
    val descripcion: String,
    val inicio: Instant?,
    val fin: Instant?,
    val gravedad: GravedadIncidencia?,
    val pkDesde: Double? = null,
    val pkHasta: Double? = null,
    val sentido: String? = null,
    val municipio: String? = null,
    val carrilesAfectados: String? = null,
    val limiteTemporalKmh: Int? = null,
    val comentario: String? = null,
    val fuente: String? = null,
    val subtipo: SubtipoIncidencia? = null,
    val matiz: MatizIncidencia? = null,
) {
    /** `true` si tiene fecha de fin y [ahora] ya la alcanzó (el feed puede tardar en retirarla). */
    fun caducadaEn(ahora: Instant): Boolean = fin != null && !ahora.isBefore(fin)
}

/** Recuadro en grados (lat/lon), bordes incluidos. */
data class CajaGeo(
    val latMin: Double,
    val lonMin: Double,
    val latMax: Double,
    val lonMax: Double,
) {
    fun contiene(punto: PuntoGeo): Boolean = punto.lat in latMin..latMax && punto.lon in lonMin..lonMax
}

/** Por qué no se pudo leer el feed. */
enum class MotivoErrorDatex {
    /** No es XML bien formado (truncado, vacío, HTML de error...). */
    XML_MAL_FORMADO,

    /** Es XML, pero no una publicación DATEX II. */
    NO_ES_DATEX,

    /** Falló la lectura del flujo (red cortada, gzip corrupto...). */
    ENTRADA_ILEGIBLE,
}

/** Resultado de [LectorDatex.leer]: nunca se lanza una excepción por datos malos. */
sealed interface ResultadoDatex {
    /**
     * [situacionesLeidas] cuenta todas las del feed (también las de fuera de Mallorca). [sinUbicar] son las vigentes
     * que no traían coordenadas y no se pudieron situar por carretera y PK (para el registro de depuración).
     */
    data class Ok(
        val incidencias: List<Incidencia>,
        val situacionesLeidas: Int,
        val sinUbicar: List<SituacionSinUbicar> = emptyList(),
    ) : ResultadoDatex

    data class Error(
        val motivo: MotivoErrorDatex,
        val detalle: String?,
    ) : ResultadoDatex
}
