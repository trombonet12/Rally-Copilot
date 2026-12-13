package app.trombito.rallycopilot.data.repeticion.audio

import app.trombito.rallycopilot.motor.notas.FrasesNota
import app.trombito.rallycopilot.motor.repeticion.GuionRepeticion
import app.trombito.rallycopilot.motor.repeticion.NotaViaje
import app.trombito.rallycopilot.motor.repeticion.TipoDestacado

/** Una frase que el copiloto canta en el vídeo: [texto] listo para el TTS, que empieza en el segundo [instanteS]. */
class FraseVoz(
    val instanteS: Double,
    val texto: String,
)

/**
 * Qué canta el copiloto en el vídeo: la nota de cada momento destacado de tipo curva cerrada, como mucho una frase
 * cada [SEPARACION_MIN_S] segundos. Puro: sin Android.
 *
 * El guion marca el destacado desde 1 s antes de la curva; el copiloto la canta un poco antes de llegar (como en la
 * conducción), así que la frase empieza [INICIO_TRAS_VENTANA_S] después de abrirse la ventana del destacado. Solo se
 * cantan los destacados cuya etiqueta es el texto de una nota real del viaje (los «CURVA CERRADA» medidos sobre la
 * traza no tienen nota que cantar).
 */
object PlanVoz {
    /** Separación mínima entre dos frases (s, entre inicios): una cada 6–8 s como mucho. */
    const val SEPARACION_MIN_S = 7.0

    /** Cuánto después de abrirse la ventana del destacado empieza la frase (s). */
    const val INICIO_TRAS_VENTANA_S = 0.3

    /** Margen final (s): una frase que empezase más tarde se cortaría contra el fundido. */
    const val MARGEN_FINAL_S = 3.0

    fun frases(
        guion: GuionRepeticion,
        notas: List<NotaViaje>,
    ): List<FraseVoz> {
        val cantables = notas.map { it.texto }.toSet()
        val candidatas = ArrayList<FraseVoz>()
        var anterior: String? = null
        for (f in guion.fotogramas) {
            val d = f.rotulos.destacado?.takeIf { it.tipo == TipoDestacado.CURVA_CERRADA }
            val etiqueta = d?.etiqueta
            if (etiqueta != null && etiqueta != anterior && etiqueta in cantables) {
                val hablado = paraHablar(etiqueta)
                if (hablado.isNotBlank()) candidatas += FraseVoz(f.tiempoS + INICIO_TRAS_VENTANA_S, hablado)
            }
            anterior = etiqueta
        }
        val limite = guion.duracionS - MARGEN_FINAL_S
        val elegidas = ArrayList<FraseVoz>()
        for (c in candidatas) {
            val libre = elegidas.isEmpty() || c.instanteS - elegidas.last().instanteS >= SEPARACION_MIN_S
            if (c.instanteS <= limite && libre) elegidas += c
        }
        return elegidas
    }

    /** «izquierda 3 larga» → «izquierda tres larga»: el TTS lee mejor las palabras que las cifras sueltas. */
    internal fun paraHablar(texto: String): String =
        CIFRAS.replace(texto) { FrasesNota.enPalabras(it.value.toInt()) }.trim()

    private val CIFRAS = Regex("""\b\d{1,3}\b""")
}
