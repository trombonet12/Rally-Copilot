package app.trombito.rallycopilot.data.repeticion.rotulos

import android.graphics.Paint

private const val SEPARACION = 46f
private const val ALTO_ETIQUETA = 58f
private const val TAMANO_TEXTO = 34f
private const val RADIO_PUNTO = 11f
private const val GROSOR_BORDE = 3f
private const val RELLENO = 16f
private const val ANCHO_MAX_ZONA = 0.8f
private const val CAMPOS = 4

/**
 * Balizas en su posición 2D (§ 1.3): punto, mástil y etiqueta nítida con SALIDA, META o el pico G numerado. La etiqueta
 * se desplaza para quedar siempre dentro de la zona segura; el punto se queda clavado donde cae la baliza. Se ignoran
 * las balizas fuera del vídeo o con coordenadas no finitas.
 */
internal class RotuloBalizas(
    private val p: Pizarra,
    private val g: GeometriaRotulos,
    private val textos: TextosRotulos,
) {
    private val e = p.escala

    // Zonas que tocó el fotograma anterior (izq, arriba, der, abajo por baliza): solo esas se borran.
    private val sucias = FloatArray(CAMPOS * BalizasPantalla.MAXIMO_BALIZAS)
    private var nSucias = 0

    /** Borra lo que dejaron las balizas del fotograma anterior. */
    fun borrarAnteriores() {
        for (i in 0 until nSucias) {
            p.zona.set(sucias[CAMPOS * i], sucias[CAMPOS * i + 1], sucias[CAMPOS * i + 2], sucias[CAMPOS * i + 3])
            p.borrar(p.zona)
        }
        nSucias = 0
    }

    fun dibujar(balizas: BalizasPantalla) {
        for (i in 0 until balizas.cantidad) {
            val x = balizas.xs[i]
            val y = balizas.ys[i]
            if (!dentroDelVideo(x, y)) continue
            val tipo = balizas.tipos[i]
            val color =
                when (tipo) {
                    TipoBaliza.SALIDA -> Paleta.VERDE
                    TipoBaliza.META -> Paleta.BLANCO
                    TipoBaliza.PICO_G, TipoBaliza.FANTASMA -> Paleta.AMBAR
                }
            escribir(tipo, balizas.numeros[i], balizas.gs[i])
            etiqueta(x, y, color)
        }
    }

    private fun dentroDelVideo(
        x: Float,
        y: Float,
    ): Boolean = x.isFinite() && y.isFinite() && x in 0f..g.ancho && y in 0f..g.alto

    private fun escribir(
        tipo: TipoBaliza,
        numero: Int,
        gs: Double,
    ) {
        p.buf.limpiar()
        when (tipo) {
            TipoBaliza.SALIDA -> {
                p.buf.anadir(textos.salida)
            }

            TipoBaliza.META -> {
                p.buf.anadir(textos.meta)
            }

            TipoBaliza.FANTASMA -> {
                p.buf
                    .anadir(textos.record)
                    .anadir(' ')
                    .delta(numero.toLong())
            }

            TipoBaliza.PICO_G -> {
                p.buf
                    .anadir(textos.picoG)
                    .entero(numero.toLong())
                    .anadir(' ')
                    .anadir('·')
                    .anadir(' ')
                    .decimal(gs, 2)
                    .anadir(' ')
                    .anadir(textos.unidadG)
            }
        }
    }

    private fun marcarSucia(
        izq: Float,
        arriba: Float,
        der: Float,
        abajo: Float,
    ) {
        val holgura = (GROSOR_BORDE + 2f) * e
        val i = CAMPOS * nSucias
        sucias[i] = izq - holgura
        sucias[i + 1] = arriba - holgura
        sucias[i + 2] = der + holgura
        sucias[i + 3] = abajo + holgura
        nSucias++
    }

    /** Pinta mástil, punto y la etiqueta de [p.buf] sobre ([x], [y]). */
    private fun etiqueta(
        x: Float,
        y: Float,
        color: Int,
    ) {
        val zona = g.zonaSegura
        val alto = ALTO_ETIQUETA * e
        val letra = p.letra(p.rotulo, TAMANO_TEXTO * e, Paleta.TEXTO, Paint.Align.CENTER)
        val texto = letra.measureText(p.buf.chars, 0, p.buf.largo)
        val ancho = (texto + 2 * RELLENO * e).coerceAtMost(zona.ancho * ANCHO_MAX_ZONA)
        val izq = izquierdaEtiqueta(x, ancho, zona)
        val arriba = arribaEtiqueta(y, alto, SEPARACION * e, zona)
        p.lienzo.drawLine(x, y, x.coerceIn(izq, izq + ancho), arriba + alto, p.contornear(color, GROSOR_BORDE * e))
        p.zona.set(izq, arriba, izq + ancho, arriba + alto)
        p.rectanguloRedondo(p.zona, alto * 0.22f, Paleta.PANEL_OPACO)
        p.lienzo.drawRoundRect(p.zona, alto * 0.22f, alto * 0.22f, p.contornear(color, GROSOR_BORDE * e))
        p.texto(p.buf, p.zona.centerX(), arriba + alto * 0.7f, ancho - RELLENO * e, letra)
        p.lienzo.drawCircle(x, y, RADIO_PUNTO * e, p.rellenar(Paleta.PANEL_OPACO))
        p.lienzo.drawCircle(x, y, RADIO_PUNTO * e * 0.7f, p.rellenar(color))
        val radio = RADIO_PUNTO * e
        marcarSucia(
            minOf(izq, x - radio),
            minOf(arriba, y - radio),
            maxOf(izq + ancho, x + radio),
            maxOf(arriba + alto, y + radio),
        )
    }
}
