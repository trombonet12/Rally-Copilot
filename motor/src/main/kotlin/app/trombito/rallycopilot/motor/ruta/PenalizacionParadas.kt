package app.trombito.rallycopilot.motor.ruta

import app.trombito.rallycopilot.motor.notas.Aviso
import app.trombito.rallycopilot.motor.notas.TipoAviso

/**
 * Elemento de la ruta donde se espera perder tiempo y cuánto ([esperaS], tiempo esperado en segundos). Valhalla da el
 * tiempo de circular por la calzada: los costes de intersección que lleva dentro (penalización de maniobra y de giro,
 * unos pocos segundos por giro) no distinguen un semáforo de un cruce libre y su respuesta no trae esas partidas
 * desglosadas, así que no se pueden descontar. Estas cifras son el tiempo esperado de espera encima de eso: valores de
 * partida, a calibrar con los viajes reales (ver [PenalizacionParadas]).
 */
enum class TipoParada(
    val esperaS: Double,
) {
    /** Semáforo: en verde no se espera nada y en rojo hasta un ciclo; la media esperada con frenada y arranque. */
    SEMAFORO(18.0),

    /** Stop: parada completa, mirar y arrancar. */
    STOP(8.0),

    /** Ceda el paso: se frena casi siempre y a veces se espera hueco. */
    CEDA(4.0),

    /** Paso de peatones ([TipoAviso.PASO_PEATONES]): se frena a veces para ceder. */
    PASO_PEATONES(3.0),

    /** Rotonda: se frena a la entrada y se cede. */
    ROTONDA(4.0),
}

/** Parada en [posicionM] metros desde el inicio de la ruta (el mismo eje que [EstadoRuta.progresoM]). */
data class ParadaEnRuta(
    val posicionM: Double,
    val tipo: TipoParada,
)

/**
 * Tiempo extra por las paradas que quedan por delante en la ruta: semáforos, stops, cedas, pasos de peatones y
 * rotondas. Es lo que le falta al tiempo de Valhalla en ciudad. Función pura.
 *
 * Una parada cuenta mientras su posición esté **por delante** de la actual (estrictamente mayor): al pasarla, su
 * penalización desaparece del restante. Si se pasó más rápido o más lento de lo esperado, el ritmo real del viaje
 * ([RitmoViaje]) ya lo recoge, porque el tiempo previsto del intervalo incluye la penalización.
 *
 * Un ceda a menos de [ENTRADA_ROTONDA_M] antes de una rotonda es su propia entrada: no suma aparte (la rotonda ya
 * cuenta el ceda de entrada).
 *
 * Combinación con el factor personal: el factor se aprende sobre real / (Valhalla + paradas) y se aplica a esa misma
 * suma, así que el factor solo absorbe lo que las paradas no explican y no se cuentan dos veces.
 */
object PenalizacionParadas {
    /** Distancia antes de una rotonda a la que un ceda se considera su entrada. */
    const val ENTRADA_ROTONDA_M = 40.0

    /** Paradas de la ruta a partir de sus [avisos] (los demás se ignoran), ordenadas por posición. */
    fun desdeAvisos(avisos: List<Aviso>): List<ParadaEnRuta> =
        avisos
            .mapNotNull { a -> tipoDe(a.tipo)?.let { ParadaEnRuta(a.posicionM, it) } }
            .sortedBy { it.posicionM }

    /**
     * Segundos extra por las [paradas] por delante de [posicionM] (m desde el inicio de la ruta) y, si se da, hasta
     * [hastaM] inclusive (para el tiempo a la próxima parada). Sin paradas por delante, 0.
     */
    fun segundos(
        paradas: List<ParadaEnRuta>,
        posicionM: Double,
        hastaM: Double = Double.POSITIVE_INFINITY,
    ): Double {
        val rotondas = paradas.filter { it.tipo == TipoParada.ROTONDA }.map { it.posicionM }
        return paradas
            .filter { it.posicionM > posicionM && it.posicionM <= hastaM }
            .filterNot { it.tipo == TipoParada.CEDA && esEntradaDeRotonda(it.posicionM, rotondas) }
            .sumOf { it.tipo.esperaS }
    }

    private fun esEntradaDeRotonda(
        posicionM: Double,
        rotondasM: List<Double>,
    ): Boolean = rotondasM.any { it >= posicionM && it - posicionM <= ENTRADA_ROTONDA_M }

    private fun tipoDe(tipo: TipoAviso): TipoParada? =
        when (tipo) {
            TipoAviso.SEMAFORO -> TipoParada.SEMAFORO
            TipoAviso.STOP -> TipoParada.STOP
            TipoAviso.CEDA -> TipoParada.CEDA
            TipoAviso.PASO_PEATONES -> TipoParada.PASO_PEATONES
            TipoAviso.ROTONDA -> TipoParada.ROTONDA
            else -> null
        }
}
