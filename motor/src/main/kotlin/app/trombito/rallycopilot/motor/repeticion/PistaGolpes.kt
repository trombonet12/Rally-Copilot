package app.trombito.rallycopilot.motor.repeticion

/**
 * Los golpes (inicios de nota marcados) de una pista de música, calculados una vez fuera del móvil con
 * `scripts/detectar-golpes.py`: [duracionS] de la pista y [golpesS] (segundos desde su inicio, crecientes). El vídeo
 * alinea sus cortes con ellos.
 */
class PistaGolpes(
    val duracionS: Double,
    val golpesS: List<Double>,
) {
    /**
     * Los golpes en el tiempo del vídeo de [duracionVideoS] s: la música empieza con el vídeo y, si es más corta, se
     * repite en bucle, así que los golpes también.
     */
    fun enVideo(duracionVideoS: Double): List<Double> {
        if (duracionS <= 0.0 || golpesS.isEmpty()) return emptyList()
        val salida = ArrayList<Double>()
        var vuelta = 0
        while (vuelta * duracionS < duracionVideoS) {
            val base = vuelta * duracionS
            for (g in golpesS) if (base + g <= duracionVideoS) salida += base + g
            vuelta++
        }
        return salida
    }

    companion object {
        private const val CLAVE_DURACION = "duracion"

        /**
         * Lee el texto del archivo de golpes: una línea `duracion <s>`, líneas con `#` (comentarios) y un instante en
         * segundos por línea. Las líneas que no se entienden se ignoran; null si falta la duración o no hay golpes.
         */
        fun parsear(texto: String): PistaGolpes? {
            var duracion: Double? = null
            val golpes = ArrayList<Double>()
            val lineas = texto.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
            for (linea in lineas) {
                if (linea.startsWith(CLAVE_DURACION)) {
                    duracion = linea.removePrefix(CLAVE_DURACION).trim().toDoubleOrNull()
                } else {
                    linea.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }?.let { golpes += it }
                }
            }
            val total = duracion?.takeIf { it > 0.0 } ?: return null
            return if (golpes.isEmpty()) null else PistaGolpes(total, golpes.sorted())
        }
    }
}
