package app.trombito.rallycopilot.data.repeticion.audio

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tanh

/** Una frase ya sintetizada: PCM mono de 16 bits a [frecuenciaHz] que debe empezar en el segundo [instanteS]. */
class VozPcm(
    val instanteS: Double,
    val muestras: ShortArray,
    val frecuenciaHz: Int,
)

/**
 * Mezcla la voz del copiloto sobre la música con *ducking*: la música baja [DUCKING_DB] mientras suena la voz, con
 * rampas lineales de [RAMPA_S] (la bajada acaba justo cuando la voz empieza y la subida empieza cuando acaba), y un
 * limitador suave evita que la suma sature. Trabaja sobre PCM de 16 bits entrelazado, sin Android: se prueba en JVM.
 */
internal object MezclaVoz {
    /** Cuánto baja la música bajo la voz (dB). */
    const val DUCKING_DB = -11.0

    /** Duración de las rampas de bajada y subida de la música (s). */
    const val RAMPA_S = 0.2

    /** Pico al que se lleva cada frase (fracción de fondo de escala) para que todas suenen parecido. */
    const val PICO_VOZ = 0.8

    /** Fundido de entrada y salida de cada frase (s): evita el chasquido de empezar o acabar fuera de cero. */
    private const val FUNDIDO_VOZ_S = 0.01

    /** A partir de esta fracción del fondo de escala el limitador empieza a comprimir. */
    private const val UMBRAL_LIMITADOR = 0.9
    private const val MAXIMO = Short.MAX_VALUE.toDouble()

    /** Techo del limitador (fracción del fondo de escala): la salida nunca llega a recortar. */
    private const val TECHO_LIMITADOR = 0.98

    /**
     * Devuelve [musica] (PCM entrelazado de [canales]) con las [voces] encima y la música rebajada bajo ellas. La
     * longitud no cambia; lo que se salga por el final se recorta.
     */
    fun mezclar(
        musica: ShortArray,
        canales: Int,
        frecuenciaHz: Int,
        voces: List<VozPcm>,
    ): ShortArray {
        require(canales > 0) { "Canales: $canales" }
        require(frecuenciaHz > 0) { "Frecuencia: $frecuenciaHz" }
        val total = musica.size / canales
        val colocadas = voces.map { colocar(it, frecuenciaHz) }
        val envolvente = envolvente(total, frecuenciaHz, colocadas)
        val voz = FloatArray(total)
        for (v in colocadas) {
            for (i in v.muestras.indices) {
                val f = v.inicio + i
                if (f in 0 until total) voz[f] += v.muestras[i]
            }
        }
        val salida = ShortArray(total * canales)
        for (f in 0 until total) {
            for (c in 0 until canales) {
                val x = musica[f * canales + c] * envolvente[f].toDouble() + voz[f]
                salida[f * canales + c] = limitar(x).roundToInt().toShort()
            }
        }
        return salida
    }

    /** Ganancia de la música en cada fotograma: 1, o la del *ducking* con sus rampas alrededor de cada frase. */
    internal fun envolvente(
        total: Int,
        frecuenciaHz: Int,
        voces: List<VozColocada>,
    ): FloatArray {
        val ganancia = 10.0.pow(DUCKING_DB / DB_POR_DECADA).toFloat()
        val rampa = max(1, (RAMPA_S * frecuenciaHz).roundToInt())
        val salida = FloatArray(total) { 1f }
        for (v in voces) {
            val a = v.inicio
            val b = v.inicio + v.muestras.size
            for (f in max(0, a - rampa) until min(total, b + rampa)) {
                val objetivo =
                    when {
                        f < a -> 1f - (1f - ganancia) * (f - (a - rampa) + 1) / rampa
                        f >= b -> ganancia + (1f - ganancia) * (f - b + 1) / rampa
                        else -> ganancia
                    }
                if (objetivo < salida[f]) salida[f] = objetivo
            }
        }
        return salida
    }

    /** La frase a la frecuencia de la mezcla, con su pico normalizado y fundidos cortos, y su fotograma de inicio. */
    private fun colocar(
        v: VozPcm,
        frecuenciaHz: Int,
    ): VozColocada {
        val remuestreada = remuestrear(v.muestras, v.frecuenciaHz, frecuenciaHz)
        val pico = remuestreada.maxOfOrNull { abs(it) } ?: 0f
        val escala = if (pico > 0f) (PICO_VOZ * MAXIMO / pico).toFloat() else 0f
        val fundido = max(1, (FUNDIDO_VOZ_S * frecuenciaHz).roundToInt())
        for (i in remuestreada.indices) {
            val borde = min(i, remuestreada.size - 1 - i)
            val rampa = if (borde < fundido) (borde + 1f) / fundido else 1f
            remuestreada[i] *= escala * rampa
        }
        return VozColocada((v.instanteS * frecuenciaHz).roundToInt(), remuestreada)
    }

    private fun remuestrear(
        origen: ShortArray,
        desdeHz: Int,
        haciaHz: Int,
    ): FloatArray {
        if (origen.isEmpty()) return FloatArray(0)
        val n = (origen.size.toLong() * haciaHz / desdeHz).toInt()
        val paso = desdeHz.toDouble() / haciaHz
        return FloatArray(n) { i ->
            val pos = i * paso
            val k = pos.toInt().coerceAtMost(origen.size - 1)
            val sig = (k + 1).coerceAtMost(origen.size - 1)
            val t = (pos - k).toFloat()
            origen[k] * (1f - t) + origen[sig] * t
        }
    }

    /** Limitador suave: lineal hasta el umbral y tangente hiperbólica hasta el techo (bajo el fondo de escala). */
    private fun limitar(x: Double): Double {
        val umbral = UMBRAL_LIMITADOR * MAXIMO
        val exceso = abs(x) - umbral
        if (exceso <= 0.0) return x
        val holgura = TECHO_LIMITADOR * MAXIMO - umbral
        val comprimido = umbral + holgura * tanh(exceso / holgura)
        return if (x < 0) -comprimido else comprimido
    }

    private const val DB_POR_DECADA = 20.0
}

/** Una frase lista para sumar: PCM mono a la frecuencia de la mezcla y fotograma donde empieza. */
internal class VozColocada(
    val inicio: Int,
    val muestras: FloatArray,
)
