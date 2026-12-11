package app.trombito.rallycopilot.motor.teselas

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.tan

/**
 * Coordenadas **fraccionarias** de tesela en Web Mercator (EPSG:3857), lo que le falta a
 * [app.trombito.rallycopilot.motor.precarga.MercatorTesela] (que solo da la tesela entera). Los índices enteros se
 * obtienen con esa clase; aquí solo vive la parte decimal, necesaria para interpolar y medir distancias.
 */
object MercatorTeselas {
    /** Latitud máxima representable en Web Mercator. */
    const val LATITUD_MAX = 85.0511287798066

    /** Circunferencia ecuatorial de la esfera de Web Mercator, en metros. */
    const val CIRCUNFERENCIA_M = 40_075_016.68557849

    private const val GRADOS_VUELTA = 360.0
    private const val GRADOS_MEDIA_VUELTA = 180.0

    private fun numeroDeTeselas(z: Int): Double = (1L shl z).toDouble()

    /** Coordenada x fraccionaria (0 … 2^z) de una longitud. */
    fun x(
        lon: Double,
        z: Int,
    ): Double = (lon + GRADOS_MEDIA_VUELTA) / GRADOS_VUELTA * numeroDeTeselas(z)

    /** Coordenada y fraccionaria (0 … 2^z, hacia el sur) de una latitud; se recorta a ±[LATITUD_MAX]. */
    fun y(
        lat: Double,
        z: Int,
    ): Double {
        val rad = Math.toRadians(lat.coerceIn(-LATITUD_MAX, LATITUD_MAX))
        val mercator = ln(tan(rad) + 1.0 / cos(rad))
        return (1.0 - mercator / PI) / 2.0 * numeroDeTeselas(z)
    }

    /** Metros sobre el terreno que mide el lado de una tesela del zoom [z] a la latitud [lat]. */
    fun ladoTeselaM(
        lat: Double,
        z: Int,
    ): Double = CIRCUNFERENCIA_M * cos(Math.toRadians(lat)) / numeroDeTeselas(z)
}
