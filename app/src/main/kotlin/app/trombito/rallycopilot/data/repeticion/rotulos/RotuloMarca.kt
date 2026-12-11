package app.trombito.rallycopilot.data.repeticion.rotulos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import kotlin.math.ceil

private const val OPACIDAD_MARCA = 0.7f

/** Pasa [dibujo] (la mascota Trombito) a un mapa de bits cuadrado de [lado] px, una sola vez, para pintarlo barato. */
internal fun mascotaABitmap(
    dibujo: Drawable?,
    lado: Float,
): Bitmap? {
    if (dibujo == null) return null
    val px = ceil(lado).toInt().coerceAtLeast(1)
    val mapa = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val previo = dibujo.copyBounds()
    dibujo.setBounds(0, 0, px, px)
    dibujo.draw(Canvas(mapa))
    dibujo.bounds = previo
    return mapa
}

/** Marca de agua: Trombito y «Rally Copilot» al 70 % de opacidad, abajo a la derecha. */
internal class RotuloMarca(
    private val p: Pizarra,
    g: GeometriaRotulos,
    private val textos: TextosRotulos,
    private val mascota: Bitmap?,
) {
    private val caja = g.marca
    private val inc = caja.alto * INCLINACION
    private val margen = caja.alto * 0.1f

    fun dibujar() {
        val previo = p.alfa
        p.alfa = previo * OPACIDAD_MARCA
        p.placa(caja, inc, Paleta.PANEL)
        var tope = caja.der - inc - margen
        if (mascota != null) {
            val lado = caja.alto - 2 * margen
            p.zona.set(tope - lado, caja.arriba + margen, tope, caja.abajo - margen)
            p.lienzo.drawBitmap(mascota, null, p.zona, p.conOpacidad(1f))
            tope = p.zona.left - margen
        }
        p.buf.limpiar().anadir(textos.marca)
        val izquierda = caja.izq + inc + margen
        p.texto(
            p.buf,
            tope,
            caja.centroY + caja.alto * 0.1f,
            tope - izquierda,
            p.letra(p.rotulo, caja.alto * 0.34f, Paleta.TEXTO, Paint.Align.RIGHT),
        )
        p.alfa = previo
    }
}
