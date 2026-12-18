package app.trombito.rallycopilot.motor.ruta

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.RutaHabitual.MIN_VIAJES
import app.trombito.rallycopilot.motor.ruta.RutaHabitual.PASO_MUESTREO_M
import app.trombito.rallycopilot.motor.ruta.RutaHabitual.RADIO_DESTINO_M
import app.trombito.rallycopilot.motor.ruta.RutaHabitual.RADIO_ORIGEN_M
import app.trombito.rallycopilot.motor.ruta.RutaHabitual.TOLERANCIA_M

/**
 * La aproximación habitual a un destino: el tramo final que al menos [RutaHabitual.MIN_VIAJES] viajes guardados hacen
 * juntos, venga cada uno de donde venga (el trabajo, un recado, otra salida). Sirve cuando no hay tres viajes que
 * sigan el mismo camino entero pero sí una carretera de llegada que Joan siempre usa: la ruta de Valhalla va hasta
 * donde empieza ese tramo y desde ahí lo sigue por sus puntos de paso.
 *
 * - Valen los viajes que acaban a como mucho [RutaHabitual.RADIO_DESTINO_M] del destino.
 * - Cada viaje se mira desde el destino hacia atrás, muestreado cada [RutaHabitual.PASO_MUESTREO_M]. Para cada viaje
 *   de referencia, cuenta cuántos metros seguidos lo siguen los demás a [RutaHabitual.TOLERANCIA_M] o menos (el final
 *   puede diferir un poco: se aparcó antes o después). El tramo común es lo que siguen al menos tres, contando a la
 *   referencia; gana la referencia con el tramo más largo (el más reciente si empatan).
 * - Necesita [MIN_M] metros como mínimo. Si el origen cae a menos de [RutaHabitual.RADIO_ORIGEN_M] del tramo, este
 *   se recorta desde ahí; si no, su primer punto es de paso (hasta él va la ruta normal).
 */
internal object AproximacionHabitual {
    /** Lo mínimo (m) que tiene que durar el tramo común para que valga la pena forzarlo. */
    const val MIN_M = 1_000.0

    /** Qué viajes han recorrido el tramo y hasta qué muestra (desde el destino) lo siguen. */
    private class Referencia(
        val muestras: List<PuntoGeo>,
        val hasta: List<Int>,
    ) {
        /** Muestra (desde el destino) hasta la que lo siguen al menos [RutaHabitual.MIN_VIAJES] viajes. */
        val tercero: Int = hasta.sortedDescending()[MIN_VIAJES - 1]
    }

    /**
     * El tramo final común de los [viajes] hacia [destino] visto desde [origen], o null si no hay tres viajes con al
     * menos [MIN_M] metros en común. Con [rapida] los puntos de paso van donde el tramo se aparta de ella.
     */
    fun buscar(
        viajes: List<TrazaViaje>,
        origen: PuntoGeo,
        destino: PuntoGeo,
        rapida: List<PuntoGeo>?,
    ): CaminoHabitual? {
        val validos = viajes.filter { it.puntos.size >= 2 && it.puntos.last().distanciaA(destino) <= RADIO_DESTINO_M }
        if (validos.size < MIN_VIAJES) return null
        val plano = ProyeccionPlana(origen)
        val elegida = mejorReferencia(validos, plano)?.takeIf { it.tercero * PASO_MUESTREO_M >= MIN_M }
        return elegida?.let {
            val cola = it.muestras.subList(0, it.tercero + 1).asReversed()
            enganchar(cola, it.hasta.count { hasta -> hasta >= it.tercero }, origen, rapida, plano)
        }
    }

    /** La referencia con el tramo común más largo; a igualdad, la más reciente (la primera). */
    private fun mejorReferencia(
        validos: List<TrazaViaje>,
        plano: ProyeccionPlana,
    ): Referencia? {
        var mejor: Referencia? = null
        for ((r, viaje) in validos.withIndex()) {
            val muestras = RutaHabitual.muestrear(viaje.puntos.asReversed())
            // Un viaje más corto que el mejor tramo común hallado no puede superarlo: no se compara con los demás.
            if (muestras.lastIndex <= (mejor?.tercero ?: -1)) continue
            val hasta = validos.indices.map { if (it == r) muestras.lastIndex else comun(muestras, validos[it], plano) }
            val candidata = Referencia(muestras, hasta)
            if (candidata.tercero > (mejor?.tercero ?: -1)) mejor = candidata
        }
        return mejor
    }

    /**
     * La última muestra (índice desde el destino) hasta la que [viaje] sigue a [muestras] sin interrupción, o -1 si
     * no llega a engancharse. Los primeros metros pueden no coincidir: el viaje pudo acabar antes o después.
     */
    private fun comun(
        muestras: List<PuntoGeo>,
        viaje: TrazaViaje,
        plano: ProyeccionPlana,
    ): Int {
        val cerca = { k: Int -> plano.distanciaAPolilinea(muestras[k], viaje.puntos) <= TOLERANCIA_M }
        val holgura = (RADIO_DESTINO_M / PASO_MUESTREO_M).toInt()
        val primero = (0..minOf(holgura, muestras.lastIndex)).firstOrNull(cerca) ?: return -1
        val corte = (primero + 1..muestras.lastIndex).firstOrNull { !cerca(it) }
        return (corte ?: muestras.size) - 1
    }

    /** Engancha el tramo [cola] (en el sentido de la marcha) al [origen] y le saca los puntos de paso. */
    private fun enganchar(
        cola: List<PuntoGeo>,
        viajes: Int,
        origen: PuntoGeo,
        rapida: List<PuntoGeo>?,
        plano: ProyeccionPlana,
    ): CaminoHabitual? {
        val cerca = plano.distanciaAPolilinea(origen, cola) <= RADIO_ORIGEN_M
        val desde = if (cerca) cola.indices.minBy { plano.distancia(origen, cola[it]) } else 0
        val linea = cola.subList(desde, cola.size)
        val longitudM = (linea.size - 1) * PASO_MUESTREO_M
        if (longitudM < MIN_M) return null
        val inicio = if (cerca) emptyList() else listOf(linea.first())
        return CaminoHabitual(viajes, linea, inicio + PuntosDePaso.de(linea, rapida, plano), aproximacionM = longitudM)
    }
}
