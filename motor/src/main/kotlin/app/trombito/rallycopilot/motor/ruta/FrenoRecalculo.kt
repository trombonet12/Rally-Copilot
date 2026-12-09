package app.trombito.rallycopilot.motor.ruta

import app.trombito.rallycopilot.motor.geo.PuntoGeo

/**
 * Freno de los recálculos automáticos de ruta (los datos reales del móvil de Joan mostraron 20 recálculos en 12
 * guiados: ráfagas de 4 en menos de 1 min con la misma maniobra anunciada 4 veces, y 8 en los 2 primeros minutos tras
 * salir). El [DetectorSalidaRuta] dice «fuera de la ruta»; este freno decide si ese aviso se convierte en recálculo:
 *
 * - **Espaciado**: como mínimo [minEntreMs] (20 s) entre el inicio de un recálculo y el siguiente. Cubre también el
 *   reintento tras un fallo del enrutador.
 * - **Arranque**: mientras no hayan pasado [arranqueMs] (30 s) desde la primera fijación **y** el coche no haya
 *   recorrido [arranqueM] (100 m), solo se recalcula con un desvío claro: más de [desvioClaroM] (80 m) de la ruta de
 *   forma continuada durante más de [desvioClaroMs] (10 s). Al salir, el origen del guiado (la calle o el aparcamiento)
 *   suele quedar a 40-60 m de la vía de la ruta y no es una salida real. Parado también cuenta como arranque.
 *
 * El tiempo es el de las fijaciones (reloj monótono en ms), no el del sistema. Sin Android ni disco.
 */
class FrenoRecalculo(
    private val minEntreMs: Long = MIN_ENTRE_RECALCULOS_MS,
    private val arranqueMs: Long = ARRANQUE_MS,
    private val arranqueM: Double = ARRANQUE_M,
    private val desvioClaroM: Double = DESVIO_CLARO_M,
    private val desvioClaroMs: Long = DESVIO_CLARO_MS,
) {
    private var inicioMs: Long? = null
    private var recorridoM = 0.0
    private var ultimaPosicion: PuntoGeo? = null
    private var lejosDesdeMs: Long? = null
    private var ultimoRecalculoMs: Long? = null

    /** Anota una fijación: arranca el reloj del guiado, suma lo recorrido y sigue el desvío claro. */
    fun observar(
        posicion: PuntoGeo,
        distanciaALaRutaM: Double,
        ahoraMs: Long,
    ) {
        if (inicioMs == null) inicioMs = ahoraMs
        ultimaPosicion?.let { recorridoM += it.distanciaA(posicion) }
        ultimaPosicion = posicion
        if (distanciaALaRutaM > desvioClaroM) {
            if (lejosDesdeMs == null) lejosDesdeMs = ahoraMs
        } else {
            lejosDesdeMs = null
        }
    }

    /** Si el aviso de salida de ruta puede convertirse ahora en un recálculo. */
    fun permite(ahoraMs: Long): Boolean {
        val anterior = ultimoRecalculoMs
        if (anterior != null && ahoraMs - anterior < minEntreMs) return false
        return !enArranque(ahoraMs) || hayDesvioClaro(ahoraMs)
    }

    /** Se lanza un recálculo ahora: arranca el espaciado y el desvío claro se vuelve a medir con la ruta nueva. */
    fun alRecalcular(ahoraMs: Long) {
        ultimoRecalculoMs = ahoraMs
        lejosDesdeMs = null
    }

    private fun enArranque(ahoraMs: Long): Boolean {
        val inicio = inicioMs ?: return true
        return ahoraMs - inicio < arranqueMs || recorridoM < arranqueM
    }

    private fun hayDesvioClaro(ahoraMs: Long): Boolean {
        val desde = lejosDesdeMs ?: return false
        return ahoraMs - desde > desvioClaroMs
    }

    companion object {
        /** Mínimo entre dos recálculos automáticos (ms). */
        const val MIN_ENTRE_RECALCULOS_MS = 20_000L

        /** Duración mínima del arranque del guiado (ms); termina cuando también se superan [ARRANQUE_M]. */
        const val ARRANQUE_MS = 30_000L

        /** Distancia recorrida mínima del arranque del guiado (m). */
        const val ARRANQUE_M = 100.0

        /** Distancia a la ruta (m) por encima de la cual el desvío es claro incluso en el arranque. */
        const val DESVIO_CLARO_M = 80.0

        /** Tiempo continuado (ms) a más de [DESVIO_CLARO_M] de la ruta para que un desvío sea claro. */
        const val DESVIO_CLARO_MS = 10_000L
    }
}
