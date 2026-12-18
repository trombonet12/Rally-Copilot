package app.trombito.rallycopilot.data.repeticion.rotulos

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val CAPACIDAD = 160
private const val BASE = 10L
private const val MS_DECIMA = 100L
private const val MS_SEGUNDO = 1_000L
private const val DECIMAS_MINUTO = 600L
private const val SEGUNDOS_HORA = 3_600L
private const val SEGUNDOS_MINUTO = 60L
private const val MENOS = '−'

/**
 * Texto reutilizable para pintar sin crear `String` en cada fotograma: se rellena con [anadir], [entero], [decimal],
 * [tiempo] o [delta] y se dibuja directamente desde [chars] (`Canvas.drawText(char[], ...)`). Formato español: coma
 * decimal y décimas truncadas en los cronómetros. Si el texto no cabe se corta en silencio.
 */
class BufferTexto(
    capacidad: Int = CAPACIDAD,
) {
    val chars = CharArray(capacidad)

    var largo = 0
        private set

    fun limpiar(): BufferTexto {
        largo = 0
        return this
    }

    fun anadir(c: Char): BufferTexto {
        if (largo < chars.size) chars[largo++] = c
        return this
    }

    /** Añade [texto]; con [mayusculas] lo pasa a mayúsculas carácter a carácter (sin crear otro texto). */
    fun anadir(
        texto: String,
        mayusculas: Boolean = false,
    ): BufferTexto {
        val n = min(texto.length, chars.size - largo)
        if (n > 0) {
            texto.toCharArray(chars, largo, 0, n)
            if (mayusculas) for (i in largo until largo + n) chars[i] = chars[i].uppercaseChar()
            largo += n
        }
        return this
    }

    /** Deja solo los primeros [nuevoLargo] caracteres. */
    fun recortar(nuevoLargo: Int): BufferTexto {
        largo = nuevoLargo.coerceIn(0, largo)
        return this
    }

    /** Añade los caracteres de [origen] entre [desde] (incluido) y [hasta] (excluido). */
    fun anadirRango(
        origen: BufferTexto,
        desde: Int,
        hasta: Int,
    ): BufferTexto {
        val n = min(hasta - desde, chars.size - largo)
        if (n > 0) {
            System.arraycopy(origen.chars, desde, chars, largo, n)
            largo += n
        }
        return this
    }

    /** Entero con al menos [minDigitos] cifras (ceros a la izquierda); un negativo lleva «-». */
    fun entero(
        valor: Long,
        minDigitos: Int = 1,
    ): BufferTexto {
        var v = valor
        if (v < 0) {
            anadir('-')
            v = -v
        }
        var divisor = 1L
        var cifras = 1
        while (v / divisor >= BASE) {
            divisor *= BASE
            cifras++
        }
        for (i in cifras until minDigitos) anadir('0')
        while (divisor > 0) {
            anadir('0' + ((v / divisor) % BASE).toInt())
            divisor /= BASE
        }
        return this
    }

    /** Decimal con coma y [decimales] cifras fijas: `0,62`. */
    fun decimal(
        valor: Double,
        decimales: Int,
    ): BufferTexto {
        var factor = 1L
        repeat(decimales) { factor *= BASE }
        val total = Math.round(abs(valor) * factor)
        if (valor < 0 && total != 0L) anadir('-')
        entero(total / factor)
        if (decimales > 0) {
            anadir(',')
            entero(total % factor, decimales)
        }
        return this
    }

    /**
     * `mm:ss,d` (décimas truncadas, como un cronómetro) y `h:mm:ss,d` pasada la hora; sin [decimas] se omite `,d`.
     * Mismo formato que `FormatoEs.tiempo` de la interfaz (lo comprueba un test de paridad).
     */
    fun tiempo(
        ms: Long,
        decimas: Boolean = true,
    ): BufferTexto {
        val t = max(0L, ms)
        val segundos = t / MS_SEGUNDO
        val horas = segundos / SEGUNDOS_HORA
        val minutos = (segundos / SEGUNDOS_MINUTO) % SEGUNDOS_MINUTO
        if (horas > 0) {
            entero(horas).anadir(':').entero(minutos, 2)
        } else {
            entero(minutos, 2)
        }
        anadir(':').entero(segundos % SEGUNDOS_MINUTO, 2)
        if (decimas) anadir(',').entero((t / MS_DECIMA) % BASE)
        return this
    }

    /**
     * Delta con signo y coma como en la conducción: `−3,1`, `+1,2`, `0,0` si es menos de media décima; desde el minuto
     * `+1:05,3`. El menos es el signo matemático (U+2212).
     */
    fun delta(ms: Long): BufferTexto {
        val decimas = Math.round(abs(ms) / MS_DECIMA.toDouble())
        if (decimas != 0L) anadir(if (ms < 0) MENOS else '+')
        if (decimas >= DECIMAS_MINUTO) {
            entero(decimas / DECIMAS_MINUTO).anadir(':').entero((decimas / BASE) % SEGUNDOS_MINUTO, 2)
        } else {
            entero(decimas / BASE)
        }
        return anadir(',').entero(decimas % BASE)
    }

    override fun toString(): String = String(chars, 0, largo)
}
