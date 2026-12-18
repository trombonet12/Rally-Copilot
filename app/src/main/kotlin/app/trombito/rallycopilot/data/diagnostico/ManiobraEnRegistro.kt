package app.trombito.rallycopilot.data.diagnostico

import app.trombito.rallycopilot.motor.ruta.EstadoRuta
import app.trombito.rallycopilot.motor.ruta.Maniobra
import app.trombito.rallycopilot.motor.ruta.Ruta
import app.trombito.rallycopilot.motor.ruta.TipoManiobra

/**
 * La línea del registro con la próxima maniobra de una ruta recién aceptada (la inicial o una recalculada): tipo,
 * distancia, vías (ref y calle o salida) y texto de Valhalla, y el tipo de la siguiente. Sirve para saber, cuando la
 * ruta no es la que Joan esperaba, qué salida o calle mandaba coger. Lógica pura y sin coordenadas: los números con
 * decimales del texto (una posible coordenada) se sustituyen por «#».
 */
internal object ManiobraEnRegistro {
    private const val MAX_TEXTO = 80
    private const val MAX_VIAS = 3
    private const val LINEA_SIN_MANIOBRA = "navegacion maniobra_siguiente ninguna"
    private val DECIMALES = Regex("""-?\d+[.,]\d{3,}""")
    private val ESPACIOS = Regex("""\s+""")

    /**
     * La próxima maniobra: la que da el [progreso] si lo hay; si no (recién empezada la ruta), la primera que no sea
     * la salida, con la distancia sumada de las anteriores.
     */
    fun linea(
        ruta: Ruta,
        progreso: EstadoRuta?,
    ): String {
        val (maniobra, distanciaM, siguiente) = proxima(ruta, progreso) ?: return LINEA_SIN_MANIOBRA
        val vias = maniobra.vias.take(MAX_VIAS).joinToString("|") { limpiar(it) }
        return "navegacion maniobra_siguiente tipo=${maniobra.tipo.name} dist_m=${distanciaM.toLong()} " +
            "vias=${vias.ifEmpty { "-" }} despues=${siguiente?.tipo?.name ?: "-"} " +
            "texto=${limpiar(maniobra.instruccionValhalla)}"
    }

    private data class Proxima(
        val maniobra: Maniobra,
        val distanciaM: Double,
        val siguiente: Maniobra?,
    )

    private fun proxima(
        ruta: Ruta,
        progreso: EstadoRuta?,
    ): Proxima? {
        val actual = progreso?.maniobraActual
        if (actual != null) return Proxima(actual, progreso.distanciaAManiobraM, progreso.maniobraSiguiente)
        var acumulada = 0.0
        val indice =
            ruta.maniobras.indexOfFirst { m ->
                (m.tipo != TipoManiobra.SALIDA).also { if (!it) acumulada += m.longitudM }
            }
        return ruta.maniobras.getOrNull(indice)?.let { Proxima(it, acumulada, ruta.maniobras.getOrNull(indice + 1)) }
    }

    private fun limpiar(texto: String): String =
        texto
            .replace(DECIMALES, "#")
            .replace(ESPACIOS, " ")
            .take(MAX_TEXTO)
}
