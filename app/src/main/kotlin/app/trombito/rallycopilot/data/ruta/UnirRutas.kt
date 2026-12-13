package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.motor.ruta.Maniobra
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.motor.ruta.TipoManiobra

/**
 * Une las rutas de los trozos de un viaje entre regiones (cada una calculada con las teselas de su región) en una sola
 * [Ruta]: el punto donde una acaba y la siguiente empieza no es una parada, así que la «llegada» de la primera y la
 * «salida» de la segunda desaparecen y la primera maniobra de la segunda continúa la última de la anterior. Las paradas
 * reales (con su llegada) se conservan en [Ruta.indicesParadas]. Sin Android.
 */
internal object UnirRutas {
    fun unir(rutas: List<Ruta>): Ruta {
        require(rutas.isNotEmpty()) { "Sin rutas que unir" }
        return rutas.drop(1).fold(rutas.first(), ::unirDos)
    }

    private fun unirDos(
        a: Ruta,
        b: Ruta,
    ): Ruta {
        val repetido = a.puntos.last() == b.puntos.first()
        // Índice, en la ruta unida, del primer punto de [b]; si el punto de unión se repite, se cuenta una sola vez.
        val desplazamiento = if (repetido) a.puntos.lastIndex else a.puntos.size
        return Ruta(
            puntos = a.puntos + if (repetido) b.puntos.drop(1) else b.puntos,
            maniobras = unirManiobras(a, b.maniobras.map { it.desplazada(desplazamiento) }),
            longitudM = a.longitudM + b.longitudM,
            tiempoS = a.tiempoS + b.tiempoS,
            indicesParadas = a.indicesParadas + b.indicesParadas.map { it + desplazamiento },
        )
    }

    /** Las maniobras de [a] sin su llegada y las de [b] (ya desplazadas), con la salida de [b] fundida. */
    private fun unirManiobras(
        a: Ruta,
        deB: List<Maniobra>,
    ): List<Maniobra> {
        val acabaEnLlegada = a.maniobras.lastOrNull()?.tipo == TipoManiobra.DESTINO
        val sinLlegada = if (acabaEnLlegada) a.maniobras.dropLast(1) else a.maniobras
        val primera = deB.firstOrNull()
        val ultima = sinLlegada.lastOrNull()
        return when {
            primera == null || primera.tipo != TipoManiobra.SALIDA || ultima == null -> {
                sinLlegada + deB
            }

            ultima.tipo == TipoManiobra.ROTONDA_ENTRADA -> {
                // Una rotonda no se alarga: la salida de [b] pasa a ser un «recto» que empieza donde acaba [a].
                sinLlegada + primera.copy(tipo = TipoManiobra.RECTO, inicioIndice = a.puntos.lastIndex) + deB.drop(1)
            }

            else -> {
                // La salida de [b] no es una salida: es la misma carretera de [a] cruzando la frontera.
                val alargada =
                    ultima.copy(
                        finIndice = primera.finIndice,
                        longitudM = ultima.longitudM + primera.longitudM,
                        tiempoS = ultima.tiempoS + primera.tiempoS,
                    )
                sinLlegada.dropLast(1) + alargada + deB.drop(1)
            }
        }
    }

    private fun Maniobra.desplazada(n: Int): Maniobra =
        copy(
            inicioIndice = inicioIndice + n,
            finIndice = finIndice + n,
            salidaAnilloIndice = salidaAnilloIndice?.plus(n),
        )
}
