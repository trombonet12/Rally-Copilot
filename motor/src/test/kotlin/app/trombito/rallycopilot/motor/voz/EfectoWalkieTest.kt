package app.trombito.rallycopilot.motor.voz

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class EfectoWalkieTest {
    private val fs = 16_000

    private fun assertTrue(
        condicion: Boolean,
        mensaje: String = "",
    ) = org.junit.Assert.assertTrue(mensaje, condicion)

    private fun seno(
        hz: Double,
        amplitud: Double,
        segundos: Double = 1.0,
    ): ShortArray =
        ShortArray((fs * segundos).toInt()) { (amplitud * 32_767 * sin(2 * PI * hz * it / fs)).toInt().toShort() }

    /** Ganancia (en amplitud) del paso banda a [hz], medida en régimen permanente con un seno de amplitud 0,5. */
    private fun ganancia(hz: Double): Double {
        val banda = PasoBandaVoz(fs)
        val n = fs
        var suma = 0.0
        var contadas = 0
        for (i in 0 until n) {
            val y = banda.procesar(0.5 * sin(2 * PI * hz * i / fs))
            if (i >= n / 2) {
                suma += y * y
                contadas++
            }
        }
        return sqrt(2.0 * suma / contadas) / 0.5
    }

    private fun db(ganancia: Double) = 20 * log10(ganancia)

    private fun rms(
        muestras: ShortArray,
        desde: Int = 0,
        hasta: Int = muestras.size,
    ): Double {
        var suma = 0.0
        for (i in desde until hasta) suma += (muestras[i] / 32_768.0) * (muestras[i] / 32_768.0)
        return sqrt(suma / (hasta - desde))
    }

    private fun goertzel(
        muestras: ShortArray,
        desde: Int,
        hasta: Int,
        hz: Double,
    ): Double {
        var re = 0.0
        var im = 0.0
        for (i in desde until hasta) {
            val angulo = 2 * PI * hz * (i - desde) / fs
            re += muestras[i] * cos(angulo)
            im += muestras[i] * sin(angulo)
        }
        return sqrt(re * re + im * im) / (hasta - desde)
    }

    private fun ms(ms: Int) = ms * fs / 1000

    @Test
    fun `el paso banda deja pasar 1 kHz casi sin cambio`() {
        val g = ganancia(1_000.0)
        assertTrue(g in 0.9..1.1, "ganancia a 1 kHz = $g")
    }

    @Test
    fun `el paso banda atenua 100 Hz mas de 30 dB`() {
        assertTrue(db(ganancia(100.0)) < -30.0, "100 Hz: ${db(ganancia(100.0))} dB")
    }

    @Test
    fun `el paso banda atenua 6 kHz mas de 25 dB`() {
        assertTrue(db(ganancia(6_000.0)) < -25.0, "6 kHz: ${db(ganancia(6_000.0))} dB")
    }

    @Test
    fun `los cortes de 300 y 3400 Hz caen unos 3 dB`() {
        assertTrue(db(ganancia(300.0)) in -4.5..-2.0, "300 Hz: ${db(ganancia(300.0))} dB")
        assertTrue(db(ganancia(3_400.0)) in -4.5..-2.0, "3400 Hz: ${db(ganancia(3_400.0))} dB")
    }

    @Test
    fun `con frecuencias bajas el corte superior queda bajo Nyquist y el filtro es estable`() {
        val banda = PasoBandaVoz(6_000)
        repeat(6_000) { assertTrue(abs(banda.procesar(if (it == 0) 1.0 else 0.0)) < 2.0) }
    }

    @Test
    fun `el filtro es estable a 16 kHz y a 44,1 kHz con impulso y escalon`() {
        for (hz in listOf(16_000, 44_100)) {
            val impulso = PasoBandaVoz(hz)
            repeat(hz) { assertTrue(abs(impulso.procesar(if (it == 0) 1.0 else 0.0)) < 2.0, "impulso a $hz Hz") }
            val cola = (0 until hz).map { impulso.procesar(0.0) }.takeLast(hz / 10)
            assertTrue(cola.all { abs(it) < 1e-6 }, "el impulso se apaga a $hz Hz")
            val escalon = PasoBandaVoz(hz)
            val salida = (0 until hz).map { escalon.procesar(1.0) }
            assertTrue(salida.all { abs(it) < 2.0 }, "escalon acotado a $hz Hz")
            assertTrue(abs(salida.last()) < 1e-3, "el escalon (continua) se elimina a $hz Hz")
        }
    }

    @Test
    fun `aplicar conserva el tamano y es reproducible`() {
        val entrada = seno(1_000.0, 0.3)
        val a = EfectoWalkie.aplicar(entrada, fs)
        assertEquals(entrada.size, a.size)
        assertArrayEquals(a, EfectoWalkie.aplicar(entrada, fs))
    }

    @Test
    fun `aplicar de un audio vacio devuelve vacio`() {
        assertEquals(0, EfectoWalkie.aplicar(ShortArray(0), fs).size)
    }

    @Test
    fun `aplicar quita los graves y los agudos de la voz`() {
        val grave = EfectoWalkie.aplicar(seno(100.0, 0.5), fs)
        val medio = EfectoWalkie.aplicar(seno(1_000.0, 0.5), fs)
        // Con auto-ganancia acotada, el grave sigue siendo mucho menor que el medio.
        assertTrue(rms(grave, fs / 2, fs) < 0.3 * rms(medio, fs / 2, fs))
    }

    @Test
    fun `aplicar nunca recorta aunque la entrada sea una onda cuadrada a fondo de escala`() {
        val cuadrada = ShortArray(fs) { if ((it / 8) % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE }
        val salida = EfectoWalkie.aplicar(cuadrada, fs)
        val maximo = salida.maxOf { abs(it.toInt()) }
        assertTrue(maximo < 0.95 * Short.MAX_VALUE, "pico = $maximo")
    }

    @Test
    fun `aplicar sube las notas muy bajas y baja las muy fuertes hacia un nivel parecido`() {
        val baja = EfectoWalkie.aplicar(seno(1_000.0, 0.02), fs)
        val alta = EfectoWalkie.aplicar(seno(1_000.0, 0.9), fs)
        val rb = rms(baja, fs / 2, fs)
        val ra = rms(alta, fs / 2, fs)
        assertTrue(rb > 0.02 / sqrt(2.0) * 2.0, "la baja se levanta: $rb")
        assertTrue(ra / rb < 3.0, "niveles parecidos: $ra / $rb")
    }

    @Test
    fun `el silencio de entrada da salida en silencio sin ruido ni estatica`() {
        val salida = EfectoWalkie.aplicar(ShortArray(fs), fs)
        assertTrue(salida.all { it.toInt() == 0 }, "debe ser silencio exacto")
    }

    @Test
    fun `el sonido de inicio es un bip limpio de 120 a 250 ms que empieza y acaba suave y luego calla`() {
        val inicio = EfectoWalkie.sonidoInicio(fs)
        assertTrue(inicio.size in ms(120)..ms(250), "muestras = ${inicio.size}")
        assertEquals(0, inicio.first().toInt())
        assertEquals(0, inicio.last().toInt())
        assertTrue(rms(inicio, ms(5), ms(45)) > 0.2, "se oye el bip")
        assertTrue(inicio.any { it.toInt() != 0 })
        assertTrue(inicio.drop(ms(55)).all { it.toInt() == 0 }, "sin cola de ruido tras el bip")
        val enBip = goertzel(inicio, ms(5), ms(45), 1_800.0)
        assertTrue(enBip > 5 * goertzel(inicio, ms(5), ms(45), 900.0), "tono puro de 1800 Hz")
    }

    @Test
    fun `el sonido de fin es roger beep de 1400 Hz seguido de una rafaga corta de estatica`() {
        val fin = EfectoWalkie.sonidoFin(fs)
        assertEquals(ms(EfectoWalkie.DURACION_FIN_MS), fin.size)
        val enPitido = goertzel(fin, ms(40), ms(100), 1_400.0)
        val enOtra = goertzel(fin, ms(40), ms(100), 700.0)
        assertTrue(enPitido > 5 * enOtra, "pitido $enPitido vs $enOtra")
        assertTrue(fin.take(ms(29)).all { it.toInt() == 0 }, "pausa antes del pitido")
        assertEquals(0, fin.last().toInt())
    }

    @Test
    fun `la cola de estatica dura entre 150 y 250 ms, ataca rapido, cae y queda por debajo de la voz`() {
        val fin = EfectoWalkie.sonidoFin(fs)
        val inicioCola = ms(110)
        assertTrue(EfectoWalkie.DURACION_COLA_MS in 150..250)
        assertEquals(fin.size, inicioCola + ms(EfectoWalkie.DURACION_COLA_MS))
        assertTrue(rms(fin, ms(113), ms(143)) > 0.03, "se oye estática justo tras el pitido")
        assertTrue(rms(fin, ms(113), ms(143)) > 2 * rms(fin, ms(230), ms(260)), "la estática cae")
        val picoCola = (inicioCola until fin.size).maxOf { abs(fin[it].toInt()) }
        assertTrue(picoCola <= 0.26 * Short.MAX_VALUE, "pico de la cola = $picoCola")
        val voz = EfectoWalkie.aplicar(seno(1_000.0, 0.5), fs)
        assertTrue(picoCola < voz.maxOf { abs(it.toInt()) }, "por debajo de la voz")
    }

    @Test
    fun `la estatica solo esta en la cola final y no en la apertura ni en la voz ni antes del pitido`() {
        val inicio = EfectoWalkie.sonidoInicio(fs)
        assertTrue(inicio.drop(ms(55)).all { it.toInt() == 0 }, "apertura limpia tras el bip")
        val fin = EfectoWalkie.sonidoFin(fs)
        assertTrue(fin.take(ms(29)).all { it.toInt() == 0 })
        assertTrue(fin.drop(ms(110)).any { it.toInt() != 0 }, "hay estática en la cola")
        assertTrue(EfectoWalkie.aplicar(ShortArray(fs), fs).all { it.toInt() == 0 }, "la voz no lleva ruido")
    }

    @Test
    fun `los sonidos no recortan y tienen un volumen coherente con la voz`() {
        for (sonido in listOf(EfectoWalkie.sonidoInicio(fs), EfectoWalkie.sonidoFin(fs))) {
            val pico = sonido.maxOf { abs(it.toInt()) }
            assertTrue(pico < 0.9 * Short.MAX_VALUE, "pico = $pico")
            assertTrue(pico > 0.25 * Short.MAX_VALUE, "pico = $pico")
        }
        val voz = EfectoWalkie.aplicar(seno(1_000.0, 0.5), fs)
        val picoVoz = voz.maxOf { abs(it.toInt()) }
        assertTrue(picoVoz < 0.95 * Short.MAX_VALUE)
    }

    @Test
    fun `conMarcos une inicio voz y fin en ese orden`() {
        val voz = seno(1_000.0, 0.3, 0.5)
        val todo = EfectoWalkie.conMarcos(voz, fs)
        val inicio = EfectoWalkie.sonidoInicio(fs)
        val fin = EfectoWalkie.sonidoFin(fs)
        assertEquals(inicio.size + voz.size + fin.size, todo.size)
        assertArrayEquals(inicio, todo.copyOfRange(0, inicio.size))
        assertArrayEquals(fin, todo.copyOfRange(todo.size - fin.size, todo.size))
        assertArrayEquals(
            EfectoWalkie.aplicar(voz, fs),
            todo.copyOfRange(inicio.size, inicio.size + voz.size),
        )
    }

    @Test
    fun `los sonidos funcionan a otras frecuencias de muestreo`() {
        for (hz in listOf(8_000, 22_050, 44_100)) {
            assertEquals(EfectoWalkie.DURACION_INICIO_MS * hz / 1000, EfectoWalkie.sonidoInicio(hz).size)
            assertEquals(EfectoWalkie.DURACION_FIN_MS * hz / 1000, EfectoWalkie.sonidoFin(hz).size)
        }
    }
}
