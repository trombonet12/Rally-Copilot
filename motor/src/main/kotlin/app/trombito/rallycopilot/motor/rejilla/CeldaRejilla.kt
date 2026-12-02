package app.trombito.rallycopilot.motor.rejilla

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.Tramo

/** Sentido de marcha de una celda respecto a los kilómetros de su carretera: `c` creciente, `d` decreciente. */
enum class SentidoCelda(
    val codigo: String,
) {
    CRECIENTE("c"),
    DECRECIENTE("d"),
    ;

    companion object {
        /**
         * El sentido de un código del archivo (`c` o `d`), o null si no es ninguno de los dos. Acepta `c`/`d` en
         * cualquier caja: el archivo real de rally-copilot-data los escribe en mayúscula.
         */
        fun deCodigo(codigo: String): SentidoCelda? =
            entries.firstOrNull { it.codigo.equals(codigo, ignoreCase = true) }
    }
}

/**
 * Celda de la rejilla de tramos compartidos (`rejilla-mallorca`): un trozo de carretera de un sentido, con identidad
 * estable entre dispositivos. [id] lleva la región (`es.07.ma-10.c.012`); [huella] resume su geometría y cambia si los
 * datos la rehacen (una pasada de otra huella no es comparable). [pkDesde] y [pkHasta] son kilómetros de la carretera
 * (null si no hay hitos). [traza] va en el sentido de la marcha y [longitudM] es la longitud oficial de la celda.
 */
data class CeldaRejilla(
    val id: String,
    val ref: String,
    val sentido: SentidoCelda,
    val nombre: String?,
    val pkDesde: Double?,
    val pkHasta: Double?,
    val longitudM: Double,
    val huella: String,
    val traza: List<PuntoGeo>,
) {
    init {
        require(id.isNotBlank()) { "Celda sin id" }
        require(traza.size >= 2) { "Una celda necesita al menos dos puntos" }
        require(longitudM.isFinite() && longitudM > 0.0) { "Longitud inválida: $longitudM" }
    }

    /** Región de la celda: los dos primeros segmentos del id (`es.07`); null si el id no los tiene. */
    val region: String?
        get() =
            id
                .split('.', limit = SEGMENTOS_REGION + 1)
                .takeIf { it.size > SEGMENTOS_REGION }
                ?.take(SEGMENTOS_REGION)
                ?.joinToString(".")

    /**
     * La celda como tramo de referencia del cronómetro. Sin cortes de sector ni microsector: la curva distancia-tiempo
     * ya sale de cada fijación y la rejilla solo necesita el total y esa curva.
     */
    fun comoTramo(): Tramo = Tramo(id, traza, longitudM, sectores = emptyList(), microsectores = emptyList())

    private companion object {
        const val SEGMENTOS_REGION = 2
    }
}
