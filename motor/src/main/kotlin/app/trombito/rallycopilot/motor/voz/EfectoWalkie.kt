package app.trombito.rallycopilot.motor.voz

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Filtro de segundo orden (biquad, fórmulas de la «Audio EQ Cookbook» de R. Bristow-Johnson) en forma directa
 * transpuesta II. Con estado: una instancia por señal.
 */
class Biquad private constructor(
    private val b0: Double,
    private val b1: Double,
    private val b2: Double,
    private val a1: Double,
    private val a2: Double,
) {
    private var z1 = 0.0
    private var z2 = 0.0

    fun procesar(x: Double): Double {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }

    companion object {
        fun pasoBajo(
            corteHz: Double,
            frecuenciaHz: Double,
            q: Double,
        ): Biquad = crear(corteHz, frecuenciaHz, q, alto = false)

        fun pasoAlto(
            corteHz: Double,
            frecuenciaHz: Double,
            q: Double,
        ): Biquad = crear(corteHz, frecuenciaHz, q, alto = true)

        private fun crear(
            corteHz: Double,
            frecuenciaHz: Double,
            q: Double,
            alto: Boolean,
        ): Biquad {
            val w0 = 2.0 * PI * corteHz / frecuenciaHz
            val c = cos(w0)
            val alfa = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alfa
            val b0 = (if (alto) 1.0 + c else 1.0 - c) / 2.0
            val b1 = if (alto) -(1.0 + c) else 1.0 - c
            return Biquad(b0 / a0, b1 / a0, b0 / a0, -(c + c) / a0, (1.0 - alfa) / a0)
        }
    }
}

/**
 * Paso banda de voz de teléfono/walkie (300–3400 Hz): un paso alto y un paso bajo de cuarto orden (dos biquads de
 * Butterworth en cascada cada uno). Con [frecuenciaHz] baja, el corte superior se queda bajo Nyquist.
 */
class PasoBandaVoz(
    frecuenciaHz: Int,
) {
    private val etapas: List<Biquad>

    init {
        val fs = frecuenciaHz.toDouble()
        val corteAlto = minOf(EfectoWalkie.CORTE_ALTO_HZ, MAX_FRACCION_NYQUIST * fs)
        etapas =
            Q_BUTTERWORTH_4.map { Biquad.pasoAlto(EfectoWalkie.CORTE_BAJO_HZ, fs, it) } +
            Q_BUTTERWORTH_4.map { Biquad.pasoBajo(corteAlto, fs, it) }
    }

    fun procesar(x: Double): Double = etapas.fold(x) { entrada, etapa -> etapa.procesar(entrada) }

    private companion object {
        /** Factores de calidad de las dos secciones de un Butterworth de cuarto orden. */
        val Q_BUTTERWORTH_4 = listOf(0.5412, 1.3066)
        const val MAX_FRACCION_NYQUIST = 0.45
    }
}

/**
 * Efecto «walkie-talkie» de las notas de voz del grupo (H47) en lógica pura sobre PCM de 16 bits mono, sin Android.
 * Solo modula la voz, sin estática ni ruido de fondo (solo suena estática en la cola final del cierre):
 *
 * 1. paso banda de 300 a 3400 Hz ([PasoBandaVoz]);
 * 2. compresión (auto-ganancia hacia un RMS fijo, para que se entienda con ruido de carretera) y saturación suave con
 *    `tanh`, que nunca llega a recortar.
 *
 * La apertura ([sonidoInicio]) es un bip limpio y el cierre ([sonidoFin]) un «roger beep» seguido de una ráfaga breve
 * de estática, la cola del squelch al soltar el botón. Todo se sintetiza aquí, sin archivos.
 *
 * [conMarcos] une apertura, voz y cierre en un solo PCM, de modo que cortar la reproducción corta todo a la vez.
 */
object EfectoWalkie {
    const val CORTE_BAJO_HZ = 300.0
    const val CORTE_ALTO_HZ = 3_400.0

    /** Duración del sonido de apertura (ms). */
    const val DURACION_INICIO_MS = 120

    /** Duración del sonido de cierre (ms): pausa, roger beep y cola de estática. */
    const val DURACION_FIN_MS = 310

    /** Duración de la cola de estática al final del cierre (ms). */
    const val DURACION_COLA_MS = 200

    /** Nivel de pico de la cola de estática: claramente por debajo de la voz (en torno a 0,7). */
    const val PICO_COLA = 0.25

    /** Nivel de pico (fracción de fondo de escala) de los pitidos; la voz queda en torno a 0,7. */
    const val PICO_PITIDO = 0.5

    private const val RMS_OBJETIVO = 0.2
    private const val GANANCIA_MAX = 6.0
    private const val GANANCIA_MIN = 0.25
    private const val RMS_MINIMO = 1e-4
    private const val EMPUJE = 2.0
    private const val NIVEL_SALIDA = 0.85
    private const val ESCALA = 32_768.0
    private const val MAX_MUESTRA = 32_767
    private const val MS_POR_S = 1_000.0
    private const val BIP_INICIO_MS = 50
    private const val BIP_INICIO_HZ = 1_800.0
    private const val PAUSA_FIN_MS = 30
    private const val PITIDO_MS = 80
    private const val PITIDO_HZ = 1_400.0
    private const val RAMPA_MS = 5.0
    private const val ATAQUE_COLA_MS = 3.0
    private const val CAIDA_COLA_MS = 45.0
    private const val FUNDIDO_COLA_MS = 10.0
    private const val SEMILLA = 0x5DEECE66DL

    /** [muestras] con el efecto aplicado (mismo tamaño; el silencio sigue en silencio). */
    fun aplicar(
        muestras: ShortArray,
        frecuenciaHz: Int,
    ): ShortArray {
        if (muestras.isEmpty()) return muestras
        val banda = PasoBandaVoz(frecuenciaHz)
        val filtrada = DoubleArray(muestras.size) { banda.procesar(muestras[it] / ESCALA) }
        val rms = sqrt(filtrada.sumOf { it * it } / filtrada.size)
        val ganancia = if (rms < RMS_MINIMO) 1.0 else (RMS_OBJETIVO / rms).coerceIn(GANANCIA_MIN, GANANCIA_MAX)
        return ShortArray(muestras.size) { aShort(tanh(EMPUJE * ganancia * filtrada[it]) * NIVEL_SALIDA) }
    }

    /** Apertura: bip corto y limpio, con el resto en silencio hasta que entra la voz. */
    fun sonidoInicio(frecuenciaHz: Int): ShortArray {
        val salida = DoubleArray(muestrasDe(DURACION_INICIO_MS, frecuenciaHz))
        sumarTono(salida, frecuenciaHz, 0, BIP_INICIO_MS, BIP_INICIO_HZ)
        return ShortArray(salida.size) { aShort(salida[it]) }
    }

    /** Cierre: una pausa breve, el «roger beep» (tono corto con fundido) y la ráfaga de estática del squelch. */
    fun sonidoFin(frecuenciaHz: Int): ShortArray {
        val salida = DoubleArray(muestrasDe(DURACION_FIN_MS, frecuenciaHz))
        sumarTono(salida, frecuenciaHz, PAUSA_FIN_MS, PITIDO_MS, PITIDO_HZ)
        sumarEstatica(salida, frecuenciaHz, PAUSA_FIN_MS + PITIDO_MS)
        return ShortArray(salida.size) { aShort(salida[it]) }
    }

    /** Apertura + voz con efecto + cierre, en un solo PCM. */
    fun conMarcos(
        muestras: ShortArray,
        frecuenciaHz: Int,
    ): ShortArray = sonidoInicio(frecuenciaHz) + aplicar(muestras, frecuenciaHz) + sonidoFin(frecuenciaHz)

    private fun muestrasDe(
        ms: Int,
        frecuenciaHz: Int,
    ): Int = (ms * frecuenciaHz / MS_POR_S).toInt()

    /** Tono senoidal con rampas de entrada y salida (sin chasquidos). */
    private fun sumarTono(
        destino: DoubleArray,
        frecuenciaHz: Int,
        inicioMs: Int,
        duracionMs: Int,
        hz: Double,
    ) {
        val primero = muestrasDe(inicioMs, frecuenciaHz)
        val largo = minOf(muestrasDe(duracionMs, frecuenciaHz), destino.size - primero)
        val rampa = RAMPA_MS * frecuenciaHz / MS_POR_S
        for (i in 0 until largo) {
            val envolvente = minOf(1.0, i / rampa, (largo - 1 - i) / rampa)
            destino[primero + i] += PICO_PITIDO * envolvente * sin(2.0 * PI * hz * i / frecuenciaHz)
        }
    }

    /**
     * Estática de banda de radio (300–3400 Hz) con ataque de [ATAQUE_COLA_MS], caída exponencial corta y un fundido
     * final a cero, desde [inicioMs] hasta el final de [destino] (como mucho [DURACION_COLA_MS]).
     */
    private fun sumarEstatica(
        destino: DoubleArray,
        frecuenciaHz: Int,
        inicioMs: Int,
    ) {
        val primero = muestrasDe(inicioMs, frecuenciaHz)
        val largo = minOf(muestrasDe(DURACION_COLA_MS, frecuenciaHz), destino.size - primero)
        if (largo <= 0) return
        val banda = PasoBandaVoz(frecuenciaHz)
        val azar = Azar(SEMILLA)
        val bruto = DoubleArray(largo) { banda.procesar(azar.siguiente()) }
        val maximo = bruto.maxOf { abs(it) }.coerceAtLeast(RMS_MINIMO)
        val ataque = ATAQUE_COLA_MS * frecuenciaHz / MS_POR_S
        val fundido = FUNDIDO_COLA_MS * frecuenciaHz / MS_POR_S
        for (i in 0 until largo) {
            val caida = exp(-i * MS_POR_S / (CAIDA_COLA_MS * frecuenciaHz))
            val envolvente = minOf(1.0, i / ataque, (largo - 1 - i) / fundido) * caida
            destino[primero + i] += PICO_COLA * (bruto[i] / maximo) * envolvente
        }
    }

    private fun aShort(valor: Double): Short =
        (valor * MAX_MUESTRA).toInt().coerceIn(-MAX_MUESTRA, MAX_MUESTRA).toShort()

    /** Generador congruencial determinista en [-1, 1): mismo ruido en cada ejecución (pruebas reproducibles). */
    private class Azar(
        semilla: Long,
    ) {
        private var estado = semilla

        fun siguiente(): Double {
            estado = estado * MULTIPLICADOR + INCREMENTO
            return ((estado ushr BITS_DESCARTADOS) and MASCARA) / MITAD - 1.0
        }

        private companion object {
            const val MULTIPLICADOR = 6364136223846793005L
            const val INCREMENTO = 1442695040888963407L
            const val BITS_DESCARTADOS = 33
            const val MASCARA = 0x7FFFFFFFL
            const val MITAD = 1_073_741_824.0
        }
    }
}
