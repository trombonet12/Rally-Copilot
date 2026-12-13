package app.trombito.rallycopilot.data.repeticion.rotulos

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import app.trombito.rallycopilot.domain.marca.PaletaMarca
import kotlin.math.max

/** Colores de los rótulos: los de la marca (`PaletaMarca`, compartidos con la interfaz) y los propios del vídeo. */
internal object Paleta {
    const val PANEL = PaletaMarca.CARBON_TRANSLUCIDO
    const val PANEL_OPACO = PaletaMarca.CARBON
    const val PISTA = 0xFF2C2F35.toInt()
    const val TEXTO = PaletaMarca.TEXTO_SOBRE_CARBON
    const val TEXTO_SECUNDARIO = PaletaMarca.TEXTO_SECUNDARIO_SOBRE_CARBON
    const val SOBRE_CLARO = PaletaMarca.CARBON
    const val AMBAR = PaletaMarca.AMBAR_SOBRE_CARBON
    const val ROJO = PaletaMarca.ROJO_ACENTO
    const val VERDE = PaletaMarca.DELTA_MEJOR
    const val ROJO_DELTA = PaletaMarca.DELTA_PEOR
    const val AVISO = PaletaMarca.AVISO
    const val MORADO = 0xFFB36BFF.toInt()
    const val BLANCO = 0xFFFFFFFF.toInt()
    const val NEGRO = 0xFF000000.toInt()
}

/** Inclinación (fracción del alto) del borde de las placas de retransmisión. */
internal const val INCLINACION = 0.16f

private const val ESCALA_TEXTO_MINIMA = 0.55f

// Se reduce un poco de más para que el redondeo de la medida no dispare el «…» cuando el texto cabe justo.
private const val HOLGURA_AJUSTE = 0.99f
private const val PASADAS_AJUSTE = 4
private const val ELIPSIS = "…"
private const val ALTURA_MAYUSCULA = 0.72f
private const val INTERLINEA = 1.12f
private const val PESO_NEGRA = 900
private const val HUECO_UNIDAD = 0.35f
private const val ESPACIADO_ETIQUETA = 0.06f
private const val CIFRAS_TABULARES = "tnum"

/**
 * Lienzo, pinceles y utilidades de dibujo compartidos por todos los rótulos. Todo se reutiliza fotograma a fotograma:
 * dibujar no crea objetos. [alfa] (0..1) atenúa todo lo que se pinte después (fundido de los rótulos de juego).
 */
@Suppress("TooManyFunctions")
internal class Pizarra(
    val lienzo: Canvas,
    val escala: Float,
) {
    var alfa = 1f
    val buf = BufferTexto()
    val aux = BufferTexto()

    /** Cuántas veces un texto no cupo ni reducido y hubo que acortarlo con «…» (diagnóstico para los tests). */
    var textosAcortados = 0
        private set

    val cifra: Paint = pincelTexto(black = true, tabular = true)
    val rotulo: Paint = pincelTexto(black = true, tabular = false)
    val etiqueta: Paint =
        pincelTexto(black = false, tabular = false).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = ESPACIADO_ETIQUETA
        }
    private val relleno = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trazo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val imagen = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ruta = Path()
    private val borrador = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

    /** Rectángulo de trabajo reutilizable para cajas que cambian en cada fotograma. */
    val zona = RectF()

    /** [argb] con [alfa] aplicado. */
    fun conAlfa(argb: Int): Int {
        if (alfa >= 1f) return argb
        val a = ((argb ushr ALFA_BITS) * alfa).toInt()
        return (argb and COLOR_MASCARA) or (a shl ALFA_BITS)
    }

    /** Prepara [paint] con tamaño, color y alineación y lo devuelve. */
    fun letra(
        paint: Paint,
        tamano: Float,
        color: Int,
        alineacion: Paint.Align = Paint.Align.LEFT,
    ): Paint {
        paint.textSize = tamanoLegible(tamano, escala)
        paint.color = conAlfa(color)
        paint.textAlign = alineacion
        return paint
    }

    fun rellenar(color: Int): Paint {
        relleno.color = conAlfa(color)
        return relleno
    }

    /** Pincel para mapas de bits con [opacidad] (0..1) por [alfa]. */
    fun conOpacidad(opacidad: Float): Paint {
        imagen.alpha = (ALFA_MAXIMO * opacidad.coerceIn(0f, 1f) * alfa).toInt()
        return imagen
    }

    fun contornear(
        color: Int,
        grosor: Float,
    ): Paint {
        trazo.color = conAlfa(color)
        trazo.strokeWidth = grosor
        return trazo
    }

    /** Placa inclinada de retransmisión WRC: paralelogramo dentro de [caja], con el borde de [inclinacion] px. */
    fun placa(
        caja: Caja,
        inclinacion: Float,
        fondo: Int,
    ) {
        ruta.rewind()
        ruta.moveTo(caja.izq + inclinacion, caja.arriba)
        ruta.lineTo(caja.der, caja.arriba)
        ruta.lineTo(caja.der - inclinacion, caja.abajo)
        ruta.lineTo(caja.izq, caja.abajo)
        ruta.close()
        lienzo.drawPath(ruta, rellenar(fondo))
    }

    /** Barra de acento vertical (inclinada igual que la placa) pegada al borde izquierdo de [caja]. */
    fun barraAcento(
        caja: Caja,
        inclinacion: Float,
        grosor: Float,
        color: Int,
    ) {
        ruta.rewind()
        ruta.moveTo(caja.izq + inclinacion, caja.arriba)
        ruta.lineTo(caja.izq + inclinacion + grosor, caja.arriba)
        ruta.lineTo(caja.izq + grosor, caja.abajo)
        ruta.lineTo(caja.izq, caja.abajo)
        ruta.close()
        lienzo.drawPath(ruta, rellenar(color))
    }

    /** Deja transparente el área de [rect]: así se limpian solo las zonas sucias del fotograma anterior. */
    fun borrar(rect: RectF) {
        lienzo.drawRect(rect, borrador)
    }

    /** Triángulo (flecha de delta) de [radio] px centrado en ([cx], [cy]), con la punta hacia abajo o hacia arriba. */
    fun triangulo(
        cx: Float,
        cy: Float,
        radio: Float,
        haciaAbajo: Boolean,
        color: Int,
    ) {
        val punta = if (haciaAbajo) radio else -radio
        ruta.rewind()
        ruta.moveTo(cx - radio, cy - punta)
        ruta.lineTo(cx + radio, cy - punta)
        ruta.lineTo(cx, cy + punta)
        ruta.close()
        lienzo.drawPath(ruta, rellenar(color))
    }

    /** Rectángulo redondo de [rect] (el [zona] reutilizable, por ejemplo). */
    fun rectanguloRedondo(
        rect: RectF,
        radio: Float,
        color: Int,
    ) {
        lienzo.drawRoundRect(rect, radio, radio, rellenar(color))
    }

    /**
     * Dibuja [buf] con el ancla [x] según la alineación de [paint]; si no cabe en [anchoMax] lo reduce (hasta el 55 %)
     * y, si aun así no cabe, lo acorta con «…». Devuelve el ancho dibujado. Restaura el tamaño del pincel.
     */
    fun texto(
        buf: BufferTexto,
        x: Float,
        y: Float,
        anchoMax: Float,
        paint: Paint,
    ): Float {
        val base = paint.textSize
        var largo = buf.largo
        var ancho = paint.measureText(buf.chars, 0, largo)
        if (ancho > anchoMax) {
            // La medida no es lineal con el tamaño (avances enteros por letra): se afina en unas pasadas.
            val minimo = base * escalaMinimaTexto(base, escala)
            var pasadas = 0
            while (ancho > anchoMax && paint.textSize > minimo && pasadas < PASADAS_AJUSTE) {
                paint.textSize = max(minimo, paint.textSize * anchoMax * HOLGURA_AJUSTE / ancho)
                ancho = paint.measureText(buf.chars, 0, largo)
                pasadas++
            }
            if (ancho > anchoMax && largo > 1) {
                val sitio = max(0f, anchoMax - paint.measureText(ELIPSIS))
                val n = paint.breakText(buf.chars, 0, largo, sitio, null).coerceAtMost(largo - 1)
                buf.chars[n] = ELIPSIS[0]
                largo = n + 1
                ancho = paint.measureText(buf.chars, 0, largo)
                textosAcortados++
            }
        }
        lienzo.drawText(buf.chars, 0, largo, x, y, paint)
        paint.textSize = base
        return ancho
    }

    /**
     * Dibuja [buf] con el ancla [x] a la letra fija de [paint]: en una línea si cabe en [anchoMax] y, si no, en dos,
     * partidas por el espacio que deja las dos mitades más parejas (nunca a mitad de palabra y sin «…» salvo que ni
     * así quepa). La línea (o el par) queda centrada en vertical sobre [centroY]. Destruye [buf] y [aux]. Devuelve el
     * número de líneas pintadas.
     */
    fun textoEnDosLineas(
        buf: BufferTexto,
        x: Float,
        centroY: Float,
        anchoMax: Float,
        paint: Paint,
    ): Int {
        val alturaLetra = paint.textSize * ALTURA_MAYUSCULA
        val corte = if (paint.measureText(buf.chars, 0, buf.largo) <= anchoMax) -1 else mejorCorte(buf, paint)
        if (corte < 0) {
            texto(buf, x, centroY + alturaLetra / 2f, anchoMax, paint)
        } else {
            val interlinea = paint.textSize * INTERLINEA
            aux.limpiar().anadirRango(buf, corte + 1, buf.largo)
            buf.recortar(corte)
            val arriba = centroY - interlinea / 2f + alturaLetra / 2f
            texto(buf, x, arriba, anchoMax, paint)
            texto(aux, x, arriba + interlinea, anchoMax, paint)
        }
        return if (corte < 0) 1 else 2
    }

    /** El espacio de [buf] que deja las dos mitades más parejas con [paint]; -1 si no hay ninguno. */
    private fun mejorCorte(
        buf: BufferTexto,
        paint: Paint,
    ): Int =
        (1 until buf.largo - 1)
            .filter { buf.chars[it] == ' ' }
            .minByOrNull {
                max(paint.measureText(buf.chars, 0, it), paint.measureText(buf.chars, it + 1, buf.largo - it - 1))
            } ?: -1

    /**
     * Cifra grande con su unidad pequeña a continuación («128 km/h»), a partir de [x] y encajadas juntas en [anchoMax].
     * Usa [cifra] y [etiqueta] tal como estén configurados; ambos se pintan alineados a la izquierda.
     */
    fun valorConUnidad(
        valor: BufferTexto,
        unidad: String,
        x: Float,
        y: Float,
        anchoMax: Float,
    ) {
        val tamValor = cifra.textSize
        val tamUnidad = etiqueta.textSize
        val hueco = tamUnidad * HUECO_UNIDAD
        val anchoValor = cifra.measureText(valor.chars, 0, valor.largo)
        val factor = escalaParaCaber(anchoValor + hueco + etiqueta.measureText(unidad), anchoMax, ESCALA_TEXTO_MINIMA)
        cifra.textSize = tamValor * factor
        etiqueta.textSize = tamanoLegible(tamUnidad * factor, escala)
        cifra.textAlign = Paint.Align.LEFT
        etiqueta.textAlign = Paint.Align.LEFT
        lienzo.drawText(valor.chars, 0, valor.largo, x, y, cifra)
        lienzo.drawText(unidad, x + (anchoValor + hueco) * factor, y, etiqueta)
        cifra.textSize = tamValor
        etiqueta.textSize = tamUnidad
    }

    private companion object {
        const val ALFA_BITS = 24
        const val ALFA_MAXIMO = 255
        const val COLOR_MASCARA = 0x00FFFFFF

        fun pincelTexto(
            black: Boolean,
            tabular: Boolean,
        ): Paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface =
                    if (black && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        Typeface.create(Typeface.DEFAULT, PESO_NEGRA, true)
                    } else {
                        Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
                    }
                if (tabular) fontFeatureSettings = CIFRAS_TABULARES
            }
    }
}
