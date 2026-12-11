package app.trombito.rallycopilot.motor.teselas

import app.trombito.rallycopilot.motor.precarga.Tesela

/**
 * Id de tesela de PMTiles v3: posición acumulada en la serie de curvas de Hilbert que empieza en el zoom 0
 * (spec v3, § 4.1: 0/0/0 = 0, 1/0/0 = 1, 1/0/1 = 2, 1/1/1 = 3, 1/1/0 = 4, 2/0/0 = 5, 12/3423/1763 = 19 078 479).
 */
object IdTesela {
    /** Mayor zoom admitido (el mismo que la implementación de referencia). */
    const val ZOOM_MAX = 26

    private const val BASE_HILBERT = 4L
    private const val FACTOR_GIRO = 3L

    /** Teselas acumuladas en todos los zooms por debajo de [z]: (4^z − 1) / 3. */
    private fun acumuladoAntesDe(z: Int): Long = ((1L shl (2 * z)) - 1) / (BASE_HILBERT - 1)

    fun deZxy(
        z: Int,
        x: Int,
        y: Int,
    ): Long {
        require(z in 0..ZOOM_MAX) { "Zoom fuera de rango: $z" }
        val n = 1L shl z
        require(x >= 0 && x < n && y >= 0 && y < n) { "Tesela fuera de rango: $z/$x/$y" }
        var cx = x.toLong()
        var cy = y.toLong()
        var d = 0L
        var s = n shr 1
        while (s > 0) {
            val rx = if (cx and s != 0L) 1L else 0L
            val ry = if (cy and s != 0L) 1L else 0L
            d += s * s * ((FACTOR_GIRO * rx) xor ry)
            if (ry == 0L) {
                if (rx == 1L) {
                    cx = n - 1 - cx
                    cy = n - 1 - cy
                }
                val t = cx
                cx = cy
                cy = t
            }
            s = s shr 1
        }
        return acumuladoAntesDe(z) + d
    }

    /** Operación inversa de [deZxy]. */
    fun aZxy(id: Long): Tesela {
        require(id >= 0) { "Id de tesela negativo: $id" }
        var z = 0
        while (z <= ZOOM_MAX && id >= acumuladoAntesDe(z + 1)) z++
        require(z <= ZOOM_MAX) { "Id de tesela fuera de rango: $id" }
        val posicion = id - acumuladoAntesDe(z)
        var t = posicion
        var x = 0L
        var y = 0L
        var s = 1L
        val n = 1L shl z
        while (s < n) {
            val rx = 1L and (t shr 1)
            val ry = 1L and (t xor rx)
            if (ry == 0L) {
                if (rx == 1L) {
                    x = s - 1 - x
                    y = s - 1 - y
                }
                val tmp = x
                x = y
                y = tmp
            }
            x += s * rx
            y += s * ry
            t = t shr 2
            s = s shl 1
        }
        return Tesela(z, x.toInt(), y.toInt())
    }
}
