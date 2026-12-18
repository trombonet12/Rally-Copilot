package app.trombito.rallycopilot.data.repeticion.rotulos

import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import kotlin.math.max
import kotlin.math.min

/** Rectángulo en píxeles del vídeo. Puro (sin `android.graphics`) para poder probar la geometría en la JVM. */
data class Caja(
    val izq: Float,
    val arriba: Float,
    val der: Float,
    val abajo: Float,
) {
    val ancho: Float get() = der - izq
    val alto: Float get() = abajo - arriba
    val centroX: Float get() = (izq + der) / 2f
    val centroY: Float get() = (arriba + abajo) / 2f

    /** ¿Cabe [otra] dentro de esta caja (con [tolerancia] px de holgura)? */
    fun contiene(
        otra: Caja,
        tolerancia: Float = 0f,
    ): Boolean =
        otra.izq >= izq - tolerancia &&
            otra.der <= der + tolerancia &&
            otra.arriba >= arriba - tolerancia &&
            otra.abajo <= abajo + tolerancia

    /** ¿Comparten área? Tocarse por el borde no cuenta. */
    fun solapa(otra: Caja): Boolean = izq < otra.der && otra.izq < der && arriba < otra.abajo && otra.arriba < abajo

    /** Esta caja ensanchada [margen] px por cada lado. */
    fun expandida(margen: Float): Caja = Caja(izq - margen, arriba - margen, der + margen, abajo + margen)

    fun escalada(factor: Float): Caja = Caja(izq * factor, arriba * factor, der * factor, abajo * factor)
}

/**
 * Dónde va cada rótulo en un formato (§ 1.3): una caja por rótulo, todas dentro de [zonaSegura] y sin solaparse
 * entre sí.
 * Las medidas salen del vídeo de referencia (1080 × 1920 o 1920 × 1080) multiplicadas por la escala.
 */
data class GeometriaRotulos(
    val ancho: Float,
    val alto: Float,
    val vertical: Boolean,
    val zonaSegura: Caja,
    val margenBotonesDer: Float,
    val crono: Caja,
    val delta: Caja,
    val tramo: Caja,
    val destacado: Caja,
    val velocidad: Caja,
    val nota: Caja,
    val perfil: Caja,
    val marca: Caja,
    val tarjeta: Caja,
) {
    /** Los rótulos de juego, que no deben solaparse entre sí (la tarjeta final sustituye a todos). */
    fun cajasDeJuego(): List<Caja> = listOf(crono, delta, tramo, destacado, velocidad, nota, perfil, marca)

    internal fun escalada(factor: Float): GeometriaRotulos =
        GeometriaRotulos(
            ancho = ancho * factor,
            alto = alto * factor,
            vertical = vertical,
            zonaSegura = zonaSegura.escalada(factor),
            margenBotonesDer = margenBotonesDer * factor,
            crono = crono.escalada(factor),
            delta = delta.escalada(factor),
            tramo = tramo.escalada(factor),
            destacado = destacado.escalada(factor),
            velocidad = velocidad.escalada(factor),
            nota = nota.escalada(factor),
            perfil = perfil.escalada(factor),
            marca = marca.escalada(factor),
            tarjeta = tarjeta.escalada(factor),
        )
}

// Vídeo de referencia vertical 9:16 (1080 × 1920): las redes pintan su interfaz en el 14 % superior y el 22 % inferior.
private const val V_ANCHO = 1080f
private const val V_ALTO = 1920f
private const val V_MARGEN_LATERAL = 54f
private const val V_FRACCION_ARRIBA = 0.14f
private const val V_FRACCION_ABAJO = 0.22f

// TikTok, Instagram Reels y Shorts pintan sus botones (me gusta, comentar, compartir) en la columna derecha: nada de
// texto importante a la derecha de este margen, y la marca de agua va abajo en el centro-izquierda.
private const val V_MARGEN_BOTONES = 140f
private const val V_HUECO_MARCA = 400f

// Vídeo de referencia horizontal 16:9 (1920 × 1080): margen de título seguro del 5 %.
private const val H_ANCHO = 1920f
private const val H_ALTO = 1080f
private const val H_MARGEN_LATERAL = 96f
private const val H_MARGEN_VERTICAL = 54f

private const val ALTO_CRONO = 150f
private const val ALTO_DELTA = 90f
private const val HUECO = 8f
private const val SEPARACION_FILAS = 18f
private const val ALTO_PERFIL_V = 180f
private const val ALTO_PERFIL_H = 160f
private const val ALTO_VELOCIDAD = 150f
private const val ALTO_MARCA = 90f
private const val ANCHO_MARCA = 300f
private const val ANCHO_CRONO = 440f
private const val ANCHO_TRAMO = 512f
private const val ALTO_TRAMO = 200f

private fun geometriaVertical(): GeometriaRotulos {
    val zona =
        Caja(
            V_MARGEN_LATERAL,
            V_ALTO * V_FRACCION_ARRIBA,
            V_ANCHO - V_MARGEN_LATERAL,
            V_ALTO * (1f - V_FRACCION_ABAJO),
        )
    val perfil = Caja(zona.izq, zona.abajo - ALTO_PERFIL_V, zona.der, zona.abajo)
    val crono = Caja(zona.izq, zona.arriba, zona.izq + ANCHO_CRONO, zona.arriba + ALTO_CRONO)
    val filaBaja = perfil.arriba - SEPARACION_FILAS
    val centroX = V_ANCHO / 2f
    return GeometriaRotulos(
        ancho = V_ANCHO,
        alto = V_ALTO,
        vertical = true,
        zonaSegura = zona,
        margenBotonesDer = V_MARGEN_BOTONES,
        crono = crono,
        delta = Caja(zona.izq, crono.abajo + HUECO, crono.der, crono.abajo + HUECO + ALTO_DELTA),
        tramo = Caja(zona.der - ANCHO_TRAMO, zona.arriba, zona.der, zona.arriba + ALTO_TRAMO),
        destacado = Caja(centroX - 400f, 560f, centroX + 400f, 690f),
        velocidad = Caja(zona.izq, filaBaja - ALTO_VELOCIDAD, zona.izq + 380f, filaBaja),
        nota = Caja(centroX - 400f, 1010f, centroX + 400f, 1140f),
        perfil = perfil,
        marca = Caja(zona.izq + V_HUECO_MARCA, filaBaja - ALTO_MARCA, zona.izq + V_HUECO_MARCA + ANCHO_MARCA, filaBaja),
        tarjeta = Caja(zona.izq, zona.centroY - 440f, zona.der, zona.centroY + 440f),
    )
}

private fun geometriaHorizontal(): GeometriaRotulos {
    val zona = Caja(H_MARGEN_LATERAL, H_MARGEN_VERTICAL, H_ANCHO - H_MARGEN_LATERAL, H_ALTO - H_MARGEN_VERTICAL)
    val crono = Caja(zona.izq, zona.arriba, zona.izq + ANCHO_CRONO, zona.arriba + ALTO_CRONO)
    val perfil = Caja(620f, zona.abajo - ALTO_PERFIL_H, zona.der, zona.abajo)
    val filaBaja = perfil.arriba - SEPARACION_FILAS
    val centroX = H_ANCHO / 2f
    return GeometriaRotulos(
        ancho = H_ANCHO,
        alto = H_ALTO,
        vertical = false,
        zonaSegura = zona,
        margenBotonesDer = 0f,
        crono = crono,
        delta = Caja(zona.izq, crono.abajo + HUECO, crono.der, crono.abajo + HUECO + ALTO_DELTA),
        tramo = Caja(zona.der - ANCHO_TRAMO, zona.arriba, zona.der, zona.arriba + ALTO_TRAMO),
        destacado = Caja(centroX - 350f, zona.arriba, centroX + 350f, zona.arriba + 130f),
        velocidad = Caja(zona.izq, zona.abajo - ALTO_VELOCIDAD, zona.izq + 380f, zona.abajo),
        nota = Caja(centroX - 350f, filaBaja - 136f, centroX + 350f, filaBaja),
        perfil = perfil,
        marca = Caja(zona.der - ANCHO_MARCA, filaBaja - ALTO_MARCA, zona.der, filaBaja),
        tarjeta = Caja(centroX - 600f, H_ALTO / 2f - 350f, centroX + 600f, H_ALTO / 2f + 350f),
    )
}

/**
 * Función pura formato → rectángulos (§ 1.3). [escala] reduce todo el conjunto (por ejemplo 2/3 para 720 × 1280).
 * Vertical: nada importante en el 14 % superior ni en el 22 % inferior. Horizontal: margen de título seguro del 5 %.
 */
fun geometriaRotulos(
    formato: FormatoRender,
    escala: Float = 1f,
): GeometriaRotulos {
    require(escala > 0f && escala.isFinite()) { "La escala debe ser positiva: $escala" }
    val referencia =
        when (formato) {
            FormatoRender.VERTICAL_9_16 -> geometriaVertical()
            FormatoRender.HORIZONTAL_16_9 -> geometriaHorizontal()
        }
    return if (escala == 1f) referencia else referencia.escalada(escala)
}

/** Borde izquierdo de una etiqueta de [ancho] px centrada en [anclaX] y desplazada para quedar dentro de [zona]. */
fun izquierdaEtiqueta(
    anclaX: Float,
    ancho: Float,
    zona: Caja,
): Float {
    val w = min(ancho, zona.ancho)
    return (anclaX - w / 2f).coerceIn(zona.izq, max(zona.izq, zona.der - w))
}

/** Borde superior de una etiqueta de [alto] px, [separacion] px por encima de [anclaY] y dentro de [zona]. */
fun arribaEtiqueta(
    anclaY: Float,
    alto: Float,
    separacion: Float,
    zona: Caja,
): Float {
    val h = min(alto, zona.alto)
    return (anclaY - separacion - h).coerceIn(zona.arriba, max(zona.arriba, zona.abajo - h))
}

/** Factor (≤ 1) por el que reducir un texto de [anchoTexto] px para que quepa en [anchoMax], sin bajar de [minima]. */
fun escalaParaCaber(
    anchoTexto: Float,
    anchoMax: Float,
    minima: Float = 0.5f,
): Float = if (anchoTexto <= anchoMax || anchoTexto <= 0f) 1f else max(minima, anchoMax / anchoTexto)

/** Entrada suave (ease-out cúbico) de 0 a 1: el valor de la animación de un rótulo que aparece. */
fun entradaSuave(progreso: Float): Float {
    val t = 1f - progreso.coerceIn(0f, 1f)
    return 1f - t * t * t
}

/** Opacidad (0..1) de la tarjeta final en el instante [tiempoS]: sube en [fundidoS] segundos desde [desdeS]. */
fun opacidadTarjeta(
    tiempoS: Double,
    desdeS: Double,
    fundidoS: Double = 0.5,
): Float = ((tiempoS - desdeS) / fundidoS).coerceIn(0.0, 1.0).toFloat()

/** Tamaño de texto mínimo (px a 1080 de ancho) para que se lea en un móvil: ningún rótulo baja de aquí. */
const val TEXTO_MIN_PX = 26f

/** [tamano] (px) con el suelo de legibilidad aplicado a la [escala] del vídeo. */
fun tamanoLegible(
    tamano: Float,
    escala: Float,
): Float = max(tamano, TEXTO_MIN_PX * escala)

/**
 * Factor mínimo con el que se puede reducir un texto de tamaño [base] para que quepa: el [relativa] del tamaño, pero
 * nunca por debajo del suelo de legibilidad (si no cabe así, se acorta con «…»).
 */
fun escalaMinimaTexto(
    base: Float,
    escala: Float,
    relativa: Float = 0.55f,
): Float = if (base <= 0f) 1f else max(relativa, TEXTO_MIN_PX * escala / base).coerceAtMost(1f)
