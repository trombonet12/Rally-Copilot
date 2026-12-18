package app.trombito.rallycopilot.motor.notas

import app.trombito.rallycopilot.motor.vias.EtiquetasVia

/**
 * Longitud mínima (m) de tablero continuo para avisar de un puente. Por debajo, un paso superior o un puentecillo no
 * se canta (decisión de Joan, 2026-12-18): solo los puentes notorios, salvo que crucen agua (columna `cruza_agua`
 * de `vias-notas`, [EtiquetasVia.cruzaAgua]).
 */
const val LONGITUD_MINIMA_PUENTE_M = 40.0

/**
 * Distancia máxima (m) de la ruta a la vía con `bridge` para decir que la ruta va por su tablero. Más lejos es un
 * viaducto vecino (la otra calzada, un paso superior) al que el índice de vías llega por su radio de búsqueda de 25 m.
 */
const val RADIO_PUENTE_M = 15.0

/**
 * Sigue un puente a lo largo de las muestras de la ruta (una cada [AlturasRuta.PASO_M] m) y lo da por notorio al
 * llegar a [LONGITUD_MINIMA_PUENTE_M] de tablero continuo o en cuanto la vía esté marcada como cruce de agua (sin esa
 * columna en los datos, solo cuenta la longitud). Tramos contiguos con puente son un mismo puente (la longitud se
 * suma); un tramo sin puente lo termina. El aviso va en el punto donde empezó el tablero, aunque se confirme más
 * adelante.
 */
internal class SeguimientoPuente {
    private var inicioM: Double? = null
    private var avisado = false
    private var agua = false

    /**
     * Procesa la muestra a [posicionM] m. [enPuente]: la ruta va por una vía con puente (ver el criterio en
     * `LectorTramos`); [cruzaAgua]: la vía cruza agua según los datos (null si no los hay). Devuelve el aviso la
     * única vez que el puente resulta notorio.
     */
    fun actualizar(
        posicionM: Double,
        enPuente: Boolean,
        cruzaAgua: Boolean?,
    ): Aviso? {
        if (!enPuente) {
            inicioM = null
            return null
        }
        if (inicioM == null) empezar(posicionM)
        val inicio = inicioM ?: posicionM
        agua = agua || cruzaAgua == true
        // Cada muestra representa PASO_M metros de tablero: el último tramo cuenta entero.
        val largoM = posicionM - inicio + AlturasRuta.PASO_M
        val notorio = agua || largoM >= LONGITUD_MINIMA_PUENTE_M
        return if (avisado || !notorio) {
            null
        } else {
            avisado = true
            Aviso(inicio, TipoAviso.PUENTE)
        }
    }

    private fun empezar(posicionM: Double) {
        inicioM = posicionM
        avisado = false
        agua = false
    }
}
