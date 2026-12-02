package app.trombito.rallycopilot.motor.region

import app.trombito.rallycopilot.motor.geo.PuntoGeo

/** Codifica y decodifica polilíneas «Google» (enteros con signo en base 32 en ASCII, deltas) de precisión 1e5. */
object Polilinea {
    private const val ESCALA = 1e5
    private const val DESPLAZAMIENTO_ASCII = 63
    private const val BITS_POR_CARACTER = 5
    private const val MASCARA = 0x1f
    private const val CONTINUA = 0x20
    private const val MAX_CARACTERES_ENTERO = 7

    /** @throws IllegalArgumentException si el texto está truncado, tiene caracteres no válidos o sale de rango. */
    fun decodificar(texto: String): List<PuntoGeo> {
        val puntos = ArrayList<PuntoGeo>()
        val cursor = intArrayOf(0)
        var lat = 0L
        var lon = 0L
        while (cursor[0] < texto.length) {
            lat += siguiente(texto, cursor)
            lon += siguiente(texto, cursor)
            puntos.add(PuntoGeo(lat / ESCALA, lon / ESCALA))
        }
        return puntos
    }

    private fun siguiente(
        texto: String,
        cursor: IntArray,
    ): Long {
        var resultado = 0L
        var desplazamiento = 0
        var leidos = 0
        while (true) {
            require(cursor[0] < texto.length) { "Polilínea truncada" }
            require(++leidos <= MAX_CARACTERES_ENTERO) { "Polilínea con un entero demasiado largo" }
            val valor = texto[cursor[0]++].code - DESPLAZAMIENTO_ASCII
            require(valor in 0..(MASCARA or CONTINUA)) { "Carácter no válido en la polilínea" }
            resultado = resultado or ((valor and MASCARA).toLong() shl desplazamiento)
            desplazamiento += BITS_POR_CARACTER
            if (valor < CONTINUA) break
        }
        return if (resultado and 1L != 0L) (resultado shr 1).inv() else resultado shr 1
    }

    /** Codifica [puntos] (para tests y para quien genere el índice). */
    fun codificar(puntos: List<PuntoGeo>): String {
        val sb = StringBuilder()
        var anteriorLat = 0L
        var anteriorLon = 0L
        for (p in puntos) {
            val lat = Math.round(p.lat * ESCALA)
            val lon = Math.round(p.lon * ESCALA)
            escribir(sb, lat - anteriorLat)
            escribir(sb, lon - anteriorLon)
            anteriorLat = lat
            anteriorLon = lon
        }
        return sb.toString()
    }

    private fun escribir(
        sb: StringBuilder,
        delta: Long,
    ) {
        var valor = if (delta < 0) (delta shl 1).inv() else delta shl 1
        while (valor >= CONTINUA) {
            sb.append((((valor and MASCARA.toLong()).toInt() or CONTINUA) + DESPLAZAMIENTO_ASCII).toChar())
            valor = valor shr BITS_POR_CARACTER
        }
        sb.append((valor.toInt() + DESPLAZAMIENTO_ASCII).toChar())
    }
}
