package app.trombito.rallycopilot.data.repeticion.rotulos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import app.trombito.rallycopilot.motor.repeticion.EstadoRotulos
import app.trombito.rallycopilot.motor.repeticion.TipoDestacado
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

private const val PUNTOS_CURVA = 240
private const val RANGO_MIN_M = 30.0
private const val APROVECHA_ALTO = 0.92f
private const val ROJO_BANDA = 0x59E02A32
private const val RELLENO_TENUE = 0x26BFC3C9
private const val TRAZO_TENUE = 0x80BFC3C9.toInt()
private const val RELLENO_PROGRESO = 0x66E5AB46
private const val HZ_PULSO = 1.2
private const val PENDIENTE_MIN = 0.05

/**
 * Perfil de altitud de la franja inferior: la curva completa distancia-altura, que se rellena de ámbar a medida que
 * avanza el coche, con cursor, cota actual y pendiente; bandas rojas donde hubo tramo cronometrado y la cima resaltada
 * cuando el destacado es la cota máxima.
 *
 * Todo sale de [PerfilAltitud], también el cursor y la cota (interpolados por la distancia del fotograma y acotados a
 * la curva): `EstadoRotulos.alturaM` es la del terreno y puede no cuadrar con el perfil. La parte estática (placa,
 * bandas, curva tenue) y la curva de progreso se pintan una sola vez en dos mapas de bits; en cada fotograma solo se
 * copia la parte de progreso que toca y se dibujan el cursor y los textos.
 */
internal class RotuloPerfil(
    private val p: Pizarra,
    g: GeometriaRotulos,
    private val perfil: PerfilAltitud,
    private val textos: TextosRotulos,
) {
    private val caja = g.perfil
    private val inc = caja.alto * INCLINACION
    private val margen = caja.alto * 0.08f
    private val derechaTextos = minOf(caja.der - inc - margen, g.ancho - g.margenBotonesDer)
    private val plot =
        Caja(
            caja.izq + inc + margen,
            caja.arriba + caja.alto * 0.32f,
            caja.der - inc - margen,
            caja.abajo - caja.alto * 0.1f,
        )
    private val rango = max(perfil.maxM - perfil.minM, RANGO_MIN_M)
    private val base = perfil.minM - (rango - (perfil.maxM - perfil.minM)) / 2.0
    private val linea = Path()
    private val relleno = Path()
    private val bandas = FloatArray(perfil.tramosM.size) { xDe(perfil.tramosM[it]).coerceIn(plot.izq, plot.der) }
    private val xCima = xDe(perfil.distanciaM[perfil.indiceMaximo])
    private val yCima = yDe(perfil.maxM)

    // Origen entero de las capas: se copian a píxeles exactos, sin remuestrear.
    private val origenX = floor(caja.izq)
    private val origenY = floor(caja.arriba)
    private val anchoCapa = ceil(caja.der - origenX).toInt() + 1
    private val altoCapa = ceil(caja.abajo - origenY).toInt() + 1
    private val capaEstatica = Bitmap.createBitmap(anchoCapa, altoCapa, Bitmap.Config.ARGB_8888)
    private val capaProgreso = Bitmap.createBitmap(anchoCapa, altoCapa, Bitmap.Config.ARGB_8888)
    private val origen = Rect()

    init {
        val d0 = perfil.distanciaM.first()
        relleno.moveTo(plot.izq, plot.abajo)
        for (i in 0 until PUNTOS_CURVA) {
            val u = i / (PUNTOS_CURVA - 1).toDouble()
            val x = plot.izq + plot.ancho * u.toFloat()
            val y = yDe(perfil.alturaEn(d0 + perfil.largoM * u))
            if (i == 0) linea.moveTo(x, y) else linea.lineTo(x, y)
            relleno.lineTo(x, y)
        }
        relleno.lineTo(plot.der, plot.abajo)
        relleno.close()
        pintarCapas()
    }

    private fun pintarCapas() {
        val estatica = Pizarra(Canvas(capaEstatica), p.escala)
        estatica.lienzo.translate(-origenX, -origenY)
        estatica.placa(caja, inc, Paleta.PANEL)
        estatica.barraAcento(caja, inc, caja.alto * 0.04f, Paleta.ROJO)
        var i = 0
        val zona = estatica.zona
        while (i + 1 < bandas.size) {
            zona.set(bandas[i], plot.arriba, bandas[i + 1], plot.abajo)
            estatica.lienzo.drawRect(zona, estatica.rellenar(ROJO_BANDA))
            i += 2
        }
        estatica.lienzo.drawPath(relleno, estatica.rellenar(RELLENO_TENUE))
        estatica.lienzo.drawPath(linea, estatica.contornear(TRAZO_TENUE, caja.alto * 0.015f))
        val progreso = Pizarra(Canvas(capaProgreso), p.escala)
        progreso.lienzo.translate(-origenX, -origenY)
        progreso.lienzo.drawPath(relleno, progreso.rellenar(RELLENO_PROGRESO))
        progreso.lienzo.drawPath(linea, progreso.contornear(Paleta.AMBAR, caja.alto * 0.03f))
    }

    private fun xDe(distanciaM: Double): Float {
        val u = if (perfil.largoM > 0.0) (distanciaM - perfil.distanciaM.first()) / perfil.largoM else 0.0
        return plot.izq + plot.ancho * u.coerceIn(0.0, 1.0).toFloat()
    }

    /** Y de una altura sobre la curva, siempre dentro del área del perfil aunque la altura se salga del rango. */
    private fun yDe(alturaM: Double): Float {
        val u = ((alturaM - base) / rango).toFloat()
        return (plot.abajo - u * plot.alto * APROVECHA_ALTO).coerceIn(plot.arriba, plot.abajo)
    }

    fun dibujar(
        estado: EstadoRotulos,
        tiempoS: Double,
    ) {
        val lienzo = p.lienzo
        lienzo.drawBitmap(capaEstatica, origenX, origenY, p.conOpacidad(1f))
        val xActual = xDe(estado.distanciaM)
        val ancho = (xActual - origenX).toInt().coerceIn(0, anchoCapa)
        if (ancho > 0) {
            origen.set(0, 0, ancho, altoCapa)
            p.zona.set(origenX, origenY, origenX + ancho, origenY + altoCapa)
            lienzo.drawBitmap(capaProgreso, origen, p.zona, p.conOpacidad(1f))
        }
        cima(estado)
        val alturaM = perfil.alturaEn(estado.distanciaM)
        cursor(xActual, yDe(alturaM), tiempoS)
        leyendas(estado, alturaM)
    }

    /** Libera los mapas de bits de las capas. */
    fun liberar() {
        capaEstatica.recycle()
        capaProgreso.recycle()
    }

    private fun cima(estado: EstadoRotulos) {
        if (estado.destacado?.tipo != TipoDestacado.CUMBRE) return
        p.lienzo.drawCircle(xCima, yCima, caja.alto * 0.07f, p.contornear(Paleta.AMBAR, caja.alto * 0.025f))
        p.lienzo.drawCircle(xCima, yCima, caja.alto * 0.035f, p.rellenar(Paleta.AMBAR))
    }

    private fun cursor(
        x: Float,
        y: Float,
        tiempoS: Double,
    ) {
        val pulso = 1f + PULSO * sin(2.0 * PI * HZ_PULSO * tiempoS).toFloat()
        p.lienzo.drawLine(x, plot.arriba, x, plot.abajo, p.contornear(Paleta.TEXTO, caja.alto * 0.012f))
        p.lienzo.drawCircle(x, y, caja.alto * 0.075f * pulso, p.rellenar(Paleta.BLANCO))
        p.lienzo.drawCircle(x, y, caja.alto * 0.05f * pulso, p.rellenar(Paleta.ROJO))
    }

    /** Cota actual a la izquierda y pendiente a la derecha, sobre la curva. */
    private fun leyendas(
        estado: EstadoRotulos,
        alturaM: Double,
    ) {
        val y = caja.arriba + caja.alto * 0.26f
        val x = caja.izq + inc + margen
        p.buf.limpiar().anadir(textos.cota)
        val ancho =
            p.texto(
                p.buf,
                x,
                y,
                caja.ancho * 0.3f,
                p.letra(p.etiqueta, caja.alto * 0.16f, Paleta.TEXTO_SECUNDARIO),
            )
        p.buf.limpiar().entero(Math.round(alturaM))
        p.letra(p.cifra, caja.alto * 0.24f, Paleta.TEXTO)
        p.letra(p.etiqueta, caja.alto * 0.16f, Paleta.TEXTO_SECUNDARIO)
        p.valorConUnidad(p.buf, textos.unidadM, x + ancho + margen, y, caja.ancho * 0.35f)
        val pendiente = perfil.pendientePct(estado.distanciaM)
        p.buf.limpiar()
        if (pendiente >= PENDIENTE_MIN) {
            p.buf.anadir('+')
        } else if (pendiente <= -PENDIENTE_MIN) {
            p.buf.anadir('−')
        }
        p.buf
            .decimal(abs(pendiente), 1)
            .anadir(' ')
            .anadir('%')
        val color = if (pendiente >= PENDIENTE_MIN) Paleta.AMBAR else Paleta.TEXTO
        p.texto(
            p.buf,
            derechaTextos,
            y,
            caja.ancho * 0.25f,
            p.letra(p.cifra, caja.alto * 0.22f, color, Paint.Align.RIGHT),
        )
    }

    private companion object {
        const val PULSO = 0.15f
    }
}
