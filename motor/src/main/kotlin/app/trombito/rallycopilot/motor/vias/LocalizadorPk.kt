package app.trombito.rallycopilot.motor.vias

import app.trombito.rallycopilot.motor.geo.PuntoGeo

/** Por qué una incidencia sin coordenadas no se pudo situar en el mapa. */
enum class MotivoSinUbicar {
    /** No hay datos de ejes y PK de la región con los que situarla. */
    SIN_LOCALIZADOR,

    /** El feed no dice en qué carretera está. */
    SIN_CARRETERA,

    /** El feed no da ningún punto kilométrico. */
    SIN_PK,

    /** Ninguna vía de la región lleva esa carretera. */
    CARRETERA_DESCONOCIDA,

    /** La carretera existe pero sin hitos: su PK sería una estimación desde la capital y no vale para situar. */
    SIN_HITOS,

    /** El PK queda fuera de los extremos de la carretera de la región. */
    PK_FUERA_DE_RANGO,
}

/** Resultado de [LocalizadorPk.situar]. */
sealed interface UbicacionPk {
    data class Situada(
        val punto: PuntoGeo,
    ) : UbicacionPk

    data class NoSituada(
        val motivo: MotivoSinUbicar,
    ) : UbicacionPk
}

/**
 * Pasa «carretera + punto kilométrico» a coordenadas con los [EjesCarreteras] de la región (vías de OSM calibradas con
 * sus hitos kilométricos). Sirve para las incidencias del SCT y de Trafikoa que no traen coordenadas.
 *
 * - La carretera se compara como en [IndicePuntosKm] (sin mayúsculas, espacios ni guiones; la primera de una lista).
 * - Solo vale un eje calibrado con hitos ([EjeCarretera.deHitos]): el PK de un eje sin hitos es la distancia desde un
 *   origen convencional y situar con él daría una posición falsa.
 * - Un PK a más de [EjeCarretera.TOLERANCIA_PK_M] de los extremos del eje se rechaza. El sentido no cambia la posición
 *   (el eje es el de una sola calzada), por eso no se pide.
 */
class LocalizadorPk(
    private val ejes: EjesCarreteras,
) {
    fun situar(
        carretera: String?,
        pkKm: Double,
    ): UbicacionPk {
        val eje = carretera?.takeIf { it.isNotBlank() }?.let { ejes.de(it) }
        return when {
            carretera.isNullOrBlank() -> {
                UbicacionPk.NoSituada(MotivoSinUbicar.SIN_CARRETERA)
            }

            eje == null -> {
                UbicacionPk.NoSituada(MotivoSinUbicar.CARRETERA_DESCONOCIDA)
            }

            !eje.deHitos -> {
                UbicacionPk.NoSituada(MotivoSinUbicar.SIN_HITOS)
            }

            else -> {
                eje.puntoEnPk(pkKm)?.let(UbicacionPk::Situada)
                    ?: UbicacionPk.NoSituada(MotivoSinUbicar.PK_FUERA_DE_RANGO)
            }
        }
    }
}
