package app.trombito.rallycopilot.comun.marcador

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.PathParser
import app.trombito.rallycopilot.domain.ajustes.ContornoMarcador
import app.trombito.rallycopilot.domain.ajustes.IconoPosicion
import app.trombito.rallycopilot.domain.ajustes.OpcionesMarcador
import app.trombito.rallycopilot.domain.ajustes.TamanoMarcador
import kotlin.math.roundToInt
import android.graphics.Path as PathAndroid

/*
 * Marcador de posición del mapa (iconos de posición 2.5, estilo «Miniatura»): once dibujos sobre un lienzo de 48 × 48
 * unidades que apuntan hacia arriba con el centro de giro en el centro, más 6 unidades de margen por lado para el halo
 * y la sombra (el bitmap mide 60 × 60 unidades). Una unidad son `tamaño dp / 48`: con el tamaño normal, 1 dp. Los
 * trazados son los de la maqueta aprobada (docs/investigacion/iconografia-2.5.md, anexo «iconos de posición»).
 *
 * Se pinta en un bitmap con los colores, contorno, halo, tamaño y dorsal elegidos y se entrega al `LocationComponent`
 * de MapLibre como imagen del estilo; MapLibre lo gira con el rumbo, y como el dorsal va dentro del bitmap gira con
 * el icono. La pantalla de Ajustes pinta el mismo bitmap en su vista previa: lo que se ve ahí sale en el mapa.
 */

private const val LADO_ICONO = 48f
private const val MARGEN = 6f
private const val LADO_LIENZO = LADO_ICONO + 2 * MARGEN
private const val RADIO_HALO = 26f
private const val CENTRO = 24f

/** Cuánto mide el bitmap del marcador, en dp: el icono más el margen del halo y la sombra por cada lado. */
internal fun ladoBitmapMarcadorDp(tamano: TamanoMarcador): Float = tamano.dp * LADO_LIENZO / LADO_ICONO

private val NEGRO = 0xFF000000.toInt()
private val BLANCO = 0xFFFFFFFF.toInt()
private val FONDO_CARBON = 0xFF0E0F12.toInt()
private val CREMA = 0xFFF2EDE0.toInt()
private val VIDRIO = 0xFF1B2430.toInt()
private val RUEDA = 0xFF0B0C0E.toInt()
private val PIEZA_OSCURA = 0xFF23262B.toInt()
private val LATON = 0xFFE5AB46.toInt()
private val LATON_OSCURO = 0xFFB97A0C.toInt()
private val FARO = 0xFFF9D768.toInt()
private val BLANCO_ROTO = 0xFFF6F3EA.toInt()

private const val LUZ_CLARA = 0.32f
private const val SOMBRA_OSCURA = 0.38f
private const val UMBRAL_CLARO = 150

/** El color [a] mezclado con [b] en la proporción [t] (0 = [a], 1 = [b]); opaco. */
private fun mezclar(
    a: Int,
    b: Int,
    t: Float,
): Int {
    fun canal(desplazamiento: Int): Int {
        val ca = (a shr desplazamiento) and 0xFF
        val cb = (b shr desplazamiento) and 0xFF
        return (ca + (cb - ca) * t).roundToInt()
    }
    return (0xFF shl 24) or (canal(16) shl 16) or (canal(8) shl 8) or canal(0)
}

private fun esClaro(color: Int): Boolean {
    val r = (color shr 16) and 0xFF
    val g = (color shr 8) and 0xFF
    val b = color and 0xFF
    return r * 0.299 + g * 0.587 + b * 0.114 > UMBRAL_CLARO
}

private fun conOpacidad(
    color: Int,
    opacidad: Float,
): Int = (color and 0x00FFFFFF) or ((opacidad * 255f).roundToInt().coerceIn(0, 255) shl 24)

/** Principal, acento y sus variantes de luz y sombra con los que se pinta un icono. */
private class Colores(
    val p: Int,
    val a: Int,
) {
    val pl = mezclar(p, BLANCO, LUZ_CLARA)
    val pd = mezclar(p, NEGRO, SOMBRA_OSCURA)
}

/** Lo que sabe pintar sobre el lienzo, en unidades del dibujo (el lienzo ya viene escalado). */
@Suppress("TooManyFunctions") // una primitiva de dibujo por función: son los pinceles de los once iconos
private class Escena(
    private val lienzo: Canvas,
) {
    private val relleno = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val trazo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val letra =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        }

    fun trazado(datos: String): PathAndroid = PathParser().parsePathString(datos).toPath().asAndroidPath()

    fun ruta(
        datos: String,
        color: Int,
        opacidad: Float = 1f,
    ) {
        relleno.color = conOpacidad(color, opacidad)
        lienzo.drawPath(trazado(datos), relleno)
    }

    /** Relleno y trazo del mismo [color] con juntas redondas: el contorno del icono. */
    fun silueta(
        datos: String,
        color: Int,
        ancho: Float,
    ) {
        val camino = trazado(datos)
        relleno.color = color
        lienzo.drawPath(camino, relleno)
        trazo.color = color
        trazo.strokeWidth = ancho
        trazo.strokeCap = Paint.Cap.ROUND
        trazo.strokeJoin = Paint.Join.ROUND
        lienzo.drawPath(camino, trazo)
    }

    fun linea(
        datos: String,
        color: Int,
        ancho: Float,
        opacidad: Float = 1f,
        redondeada: Boolean = false,
    ) {
        trazo.color = conOpacidad(color, opacidad)
        trazo.strokeWidth = ancho
        trazo.strokeCap = if (redondeada) Paint.Cap.ROUND else Paint.Cap.BUTT
        trazo.strokeJoin = Paint.Join.ROUND
        lienzo.drawPath(trazado(datos), trazo)
    }

    fun circulo(
        cx: Float,
        cy: Float,
        radio: Float,
        color: Int,
        opacidad: Float = 1f,
    ) {
        relleno.color = conOpacidad(color, opacidad)
        lienzo.drawCircle(cx, cy, radio, relleno)
    }

    @Suppress("LongParameterList") // centro, radio, color, grosor y opacidad del aro
    fun anillo(
        cx: Float,
        cy: Float,
        radio: Float,
        color: Int,
        ancho: Float,
        opacidad: Float,
    ) {
        trazo.color = conOpacidad(color, opacidad)
        trazo.strokeWidth = ancho
        lienzo.drawCircle(cx, cy, radio, trazo)
    }

    fun elipse(
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float,
        color: Int,
    ) {
        relleno.color = color
        lienzo.drawOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), relleno)
    }

    @Suppress("LongParameterList") // posición, medidas, esquina y color del rectángulo
    fun rectRedondo(
        x: Float,
        y: Float,
        ancho: Float,
        alto: Float,
        radio: Float,
        color: Int,
    ) {
        relleno.color = color
        lienzo.drawRoundRect(RectF(x, y, x + ancho, y + alto), radio, radio, relleno)
    }

    fun texto(
        texto: String,
        x: Float,
        y: Float,
        tamano: Float,
        color: Int,
    ) {
        letra.color = color
        letra.textSize = tamano
        lienzo.drawText(texto, x, y, letra)
    }

    /** El dorsal sobre la pieza de color [fondo]: en carbón si el fondo es claro y en blanco si es oscuro. */
    fun dorsalSobre(
        dorsal: String,
        x: Float,
        y: Float,
        tamano: Float,
        fondo: Int,
    ) {
        if (dorsal.isNotEmpty()) texto(dorsal, x, y, tamano, if (esClaro(fondo)) FONDO_CARBON else BLANCO)
    }

    /** Dibuja [contenido] girado [grados] alrededor de ([cx], [cy]). */
    fun girado(
        grados: Float,
        cx: Float,
        cy: Float,
        contenido: () -> Unit,
    ) {
        lienzo.save()
        lienzo.rotate(grados, cx, cy)
        contenido()
        lienzo.restore()
    }

    /** Dibuja [contenido] recortado a la unión de las [siluetas]. */
    fun recortado(
        siluetas: List<String>,
        contenido: () -> Unit,
    ) {
        val union = PathAndroid(trazado(siluetas.first()))
        siluetas.drop(1).forEach { union.op(trazado(it), PathAndroid.Op.UNION) }
        lienzo.save()
        lienzo.clipPath(union)
        contenido()
        lienzo.restore()
    }

    fun desplazado(
        dx: Float,
        dy: Float,
        contenido: () -> Unit,
    ) {
        lienzo.save()
        lienzo.translate(dx, dy)
        contenido()
        lienzo.restore()
    }
}

/**
 * Un icono: sus [siluetas] (sombra, contorno y recorte del volumen) y cómo se pinta su [cuerpo] con los colores y el
 * dorsal (vacío si no lo lleva). Los [plano]s (la flecha, que queda como la de siempre) no llevan volumen ni sombra.
 */
private class Diseno(
    val siluetas: List<String>,
    val plano: Boolean = false,
    val cuerpo: Escena.(Colores, String) -> Unit,
)

private val RUEDAS_COCHE =
    listOf("M8 8h6v11H8z", "M34 8h6v11h-6z", "M8 29h6v12H8z", "M34 29h6v12h-6z")
private val RUEDAS_CLASICO =
    listOf("M9 8h6v11H9z", "M33 8h6v11h-6z", "M9 29h6v12H9z", "M33 29h6v12h-6z")
private const val CARROCERIA_COCHE =
    "M24 2c7 0 9.5 4.5 10.2 10l.8 8v18c0 5-3.5 8-11 8s-11-3-11-8V20l.8-8C14.5 6.5 17 2 24 2z"
private const val CUPULA_CASCO =
    "M24 6c10 0 16 6 16 16.5V31c0 8-6 13-16 13S8 39 8 31v-8.5C8 12 14 6 24 6z"
private const val CUPULA_TROMBITO =
    "M24 10c9.5 0 15 5.5 15 15v7c0 7.5-5.5 12-15 12S9 39.5 9 32v-7c0-9.5 5.5-15 15-15z"
private const val PICO_CASCO = "M14 11L24 1.5 34 11z"
private val RUEDAS_MONOPLAZA = listOf("M6 11h7v10H6z", "M35 11h7v10h-7z", "M5 28h8v11H5z", "M35 28h8v11h-8z")
private const val CHASIS_MONOPLAZA = "M24 1.5l3.5 10V20l4 6v14l-3 4h-9l-3-4V26l4-6v-8.5z"
private const val CARROCERIA_CLASICO =
    "M24 4c8.5 0 12 3 12 9.5V36c0 5.5-3.5 9-12 9s-12-3.5-12-9V13.5C12 7 15.5 4 24 4z"
private val RUEDAS_KART =
    listOf("M5.5 8h8.5v9.5H5.5z", "M34 8h8.5v9.5H34z", "M4.5 30.5H14V42H4.5z", "M34 30.5h9.5V42H34z")
private const val CHASIS_KART = "M16.5 6h15l3.5 8v21l-3.5 8h-15L13 35V14z"
private const val FUSELAJE_HELI =
    "M24 5c5.5 0 8.5 4.5 8.5 11 0 6-3 10-5.5 13L26 43h-4l-1-14c-2.5-3-5.5-7-5.5-13 0-6.5 3-11 8.5-11z"
private const val GOTA_FORMA = "M24 2C30 13 39 20 39 30a15 15 0 0 1-30 0C9 20 18 13 24 2z"
private const val FLECHA_FORMA = "M24 3L41 43 24 34 7 43z"
private const val GALON_DELANTERO = "M24 3L43 27H34L24 14 14 27H5z"
private const val GALON_TRASERO = "M24 20L43 44H34L24 31 14 44H5z"
private const val DELTA_FORMA = "M24 3L44 39 30 35.5 24 45 18 35.5 4 39z"
private const val PICO_TROMBITO = "M18.5 13L12 1.5h24L29.5 13z"

private const val TEXTO_COCHE = 8.5f
private const val TEXTO_MONOPLAZA = 8f
private const val TEXTO_CLASICO = 9.5f
private const val TEXTO_KART = 8.5f

private val DISENO_FLECHA =
    Diseno(listOf(FLECHA_FORMA), plano = true) { c, _ ->
        ruta("M24 3L7 43 24 34z", c.pl)
        ruta("M24 3L41 43 24 34z", c.p)
        linea("M24 3V34", c.pd, 1.2f, redondeada = true)
    }

private val DISENO_GALONES =
    Diseno(listOf(GALON_DELANTERO, GALON_TRASERO)) { c, _ ->
        ruta(GALON_TRASERO, c.a)
        ruta(GALON_DELANTERO, c.p)
        ruta("M24 3L43 27h-4.5L24 9z", c.pl)
    }

private val DISENO_DELTA =
    Diseno(listOf(DELTA_FORMA)) { c, _ ->
        ruta(DELTA_FORMA, c.p)
        ruta("M24 3l3.6 32.5L24 45l-3.6-9.5z", c.a)
    }

private val DISENO_GOTA =
    Diseno(listOf(GOTA_FORMA)) { c, _ ->
        ruta(GOTA_FORMA, c.p)
        circulo(24f, 30f, 7f, c.a)
        circulo(24f, 30f, 3f, c.p)
    }

private val DISENO_CASCO =
    Diseno(listOf(PICO_CASCO, CUPULA_CASCO)) { c, _ ->
        ruta(PICO_CASCO, c.pd)
        ruta(CUPULA_CASCO, c.p)
        ruta("M20.4 9.5h7.2v34.2c-2.4.5-4.8.5-7.2 0z", c.a)
        linea("M19.6 9.6v34M28.4 9.6v34", LATON, 1.3f)
        ruta(
            "M10.5 17.5C13 11.5 18 9 24 9s11 2.5 13.5 8.5c-4.3-2.3-8.7-3.2-13.5-3.2s-9.2.9-13.5 3.2z",
            VIDRIO,
        )
        linea("M14.5 14.6c2.6-2.4 5.6-3.4 9-3.6", BLANCO, 1.3f, opacidad = 0.45f, redondeada = true)
        ruta("M13 38.5c4 5 18 5 22 0-4 2.6-18 2.6-22 0z", mezclar(c.p, NEGRO, 0.55f))
        linea("M40 27c3.5-5 2.5-11.5-3-16.5", PIEZA_OSCURA, 2.2f, redondeada = true)
        circulo(36.3f, 9.8f, 2.4f, PIEZA_OSCURA)
    }

private val DISENO_COCHE =
    Diseno(RUEDAS_COCHE + CARROCERIA_COCHE + "M12 42h24v3.6H12z") { c, dorsal ->
        RUEDAS_COCHE.forEach { ruta(it, RUEDA) }
        ruta(CARROCERIA_COCHE, c.p)
        ruta("M21.4 2.4h5.2V17h-5.2z", c.a)
        ruta("M21.4 25h5.2v13h-5.2z", c.a)
        ruta("M15 17.5h18L31.4 24.5H16.6z", VIDRIO)
        ruta("M16.6 36h14.8l1.2 5H15.4z", VIDRIO)
        ruta("M12 42h24v3.6H12z", PIEZA_OSCURA)
        circulo(16.5f, 6.5f, 2f, FARO)
        circulo(31.5f, 6.5f, 2f, FARO)
        if (dorsal.isNotEmpty()) {
            circulo(24f, 30.5f, 5f, BLANCO)
            texto(dorsal, 24f, 33.4f, TEXTO_COCHE, FONDO_CARBON)
        }
    }

private val DISENO_MONOPLAZA =
    Diseno(listOf("M9 5h30v5H9z", "M10 39h28v6H10z") + RUEDAS_MONOPLAZA + CHASIS_MONOPLAZA) { c, dorsal ->
        RUEDAS_MONOPLAZA.forEach { ruta(it, RUEDA) }
        ruta("M13 15h22v2.5H13z", PIEZA_OSCURA)
        ruta("M13 32h22v3H13z", PIEZA_OSCURA)
        ruta("M9 5h30v5H9z", c.a)
        ruta("M10 39h28v6H10z", c.a)
        ruta(CHASIS_MONOPLAZA, c.p)
        elipse(24f, 25f, 3.2f, 4.6f, VIDRIO)
        dorsalSobre(dorsal, 24f, 39f, TEXTO_MONOPLAZA, c.p)
    }

private val DISENO_CLASICO =
    Diseno(RUEDAS_CLASICO + CARROCERIA_CLASICO) { c, dorsal ->
        RUEDAS_CLASICO.forEach { ruta(it, RUEDA) }
        ruta(CARROCERIA_CLASICO, c.p)
        ruta("M19.5 4.6h3v12h-3zM25.5 4.6h3v12h-3z", c.a)
        ruta("M15 17h18l-1.5 5h-15z", VIDRIO)
        rectRedondo(16f, 22.5f, 16f, 14f, 4f, c.a)
        ruta("M17 37.5h14l1 3.5H16z", VIDRIO)
        circulo(16.5f, 8.5f, 2.2f, FARO)
        circulo(31.5f, 8.5f, 2.2f, FARO)
        dorsalSobre(dorsal, 24f, 33f, TEXTO_CLASICO, c.a)
    }

private val DISENO_HELICOPTERO =
    Diseno(listOf("M12.5 9H15v21h-2.5z", "M33 9h2.5v21H33z", "M17 41h14v3.5H17z", FUSELAJE_HELI)) { c, _ ->
        ruta("M12.5 9H15v21h-2.5z", PIEZA_OSCURA)
        ruta("M33 9h2.5v21H33z", PIEZA_OSCURA)
        ruta("M15 14h18v2H15zM15 24h18v2H15z", PIEZA_OSCURA)
        ruta("M17 41h14v3.5H17z", c.a)
        ruta(FUSELAJE_HELI, c.p)
        ruta("M24 7c3.8 0 6 3.2 6.2 7.5H17.8C18 10.2 20.2 7 24 7z", VIDRIO)
        ruta("M22.3 30h3.4l.5 12h-4.4z", c.a)
        // Rotor aligerado para que se lea a 40 dp: disco más tenue, palas finas y buje pequeño.
        circulo(24f, 19f, 21f, BLANCO, 0.09f)
        girado(38f, 24f, 19f) {
            ruta("M3 18.2h42v1.6H3z", FONDO_CARBON, 0.5f)
            ruta("M23.2 -2h1.6v42h-1.6z", FONDO_CARBON, 0.5f)
        }
        circulo(24f, 19f, 2.2f, LATON)
        anillo(24f, 19f, 2.2f, FONDO_CARBON, 0.8f, 1f)
    }

private val DISENO_KART =
    Diseno(RUEDAS_KART + "M13 2.5h22v5H13z" + CHASIS_KART) { c, dorsal ->
        RUEDAS_KART.forEach { ruta(it, RUEDA) }
        ruta("M13 2.5h22v5H13z", c.a)
        ruta(CHASIS_KART, c.p)
        ruta("M13 20h4.5v12H13zM30.5 20H35v12h-4.5z", c.a)
        ruta("M18.5 19.5h11v2.4h-11z", PIEZA_OSCURA)
        circulo(24f, 29.5f, 6f, BLANCO_ROTO)
        ruta("M19.2 27c2.7-2.8 6.9-2.8 9.6 0-3.1-1-6.5-1-9.6 0z", VIDRIO)
        dorsalSobre(dorsal, 24f, 16.2f, TEXTO_KART, c.p)
    }

private val DISENO_TROMBITO =
    Diseno(listOf(PICO_TROMBITO, CUPULA_TROMBITO)) { c, _ ->
        ruta(PICO_TROMBITO, LATON)
        ruta("M14.8 3.2h18.4l-1.6 2.8H16.4z", LATON_OSCURO)
        ruta(CUPULA_TROMBITO, c.p)
        ruta("M20.5 12.5h7v31.2c-2.3.4-4.7.4-7 0z", c.a)
        linea("M19.7 12.6v31M28.3 12.6v31", LATON, 1.3f)
        ruta(
            "M11.5 20.5C14 15 18.5 12.8 24 12.8s10 2.2 12.5 7.7c-4-2-8.2-2.8-12.5-2.8s-8.5.8-12.5 2.8z",
            VIDRIO,
        )
        circulo(24f, 6.8f, 2.2f, FARO)
    }

private val DISENOS: Map<IconoPosicion, Diseno> =
    mapOf(
        IconoPosicion.FLECHA to DISENO_FLECHA,
        IconoPosicion.GALONES to DISENO_GALONES,
        IconoPosicion.DELTA to DISENO_DELTA,
        IconoPosicion.GOTA to DISENO_GOTA,
        IconoPosicion.CASCO to DISENO_CASCO,
        IconoPosicion.COCHE_RALLY to DISENO_COCHE,
        IconoPosicion.MONOPLAZA to DISENO_MONOPLAZA,
        IconoPosicion.CLASICO to DISENO_CLASICO,
        IconoPosicion.HELICOPTERO to DISENO_HELICOPTERO,
        IconoPosicion.KART to DISENO_KART,
        IconoPosicion.TROMBITO to DISENO_TROMBITO,
    )

private const val ANCHO_CONTORNO_PLANO = 5f
private const val ANCHO_CONTORNO = 3f
private const val OPACIDAD_HALO = 0.26f
private const val OPACIDAD_ANILLO_HALO = 0.7f
private const val OPACIDAD_SOMBRA = 0.38f
private const val OPACIDAD_CARA_OSCURA = 0.17f
private const val OPACIDAD_BRILLO = 0.5f
private const val DESPLAZA_SOMBRA_X = 1.8f
private const val DESPLAZA_SOMBRA_Y = 2.8f

/** Pinta el marcador sobre [lienzo] en unidades del dibujo (0–48, con el centro de giro en 24, 24). */
private fun pintarMarcador(
    lienzo: Canvas,
    icono: IconoPosicion,
    opciones: OpcionesMarcador,
) {
    val diseno = DISENOS.getValue(icono)
    val colores = Colores(opciones.principalDe(icono).argb, opciones.acentoDe(icono).argb)
    val escena = Escena(lienzo)
    if (opciones.halo) {
        escena.circulo(CENTRO, CENTRO, RADIO_HALO, colores.p, OPACIDAD_HALO)
        escena.anillo(CENTRO, CENTRO, RADIO_HALO, colores.p, 1f, OPACIDAD_ANILLO_HALO)
    }
    if (!diseno.plano) {
        escena.desplazado(DESPLAZA_SOMBRA_X, DESPLAZA_SOMBRA_Y) {
            diseno.siluetas.forEach { escena.ruta(it, NEGRO, OPACIDAD_SOMBRA) }
        }
    }
    if (opciones.contorno != ContornoMarcador.NINGUNO) {
        val color = if (opciones.contorno == ContornoMarcador.CLARO) CREMA else FONDO_CARBON
        val ancho = if (diseno.plano) ANCHO_CONTORNO_PLANO else ANCHO_CONTORNO
        diseno.siluetas.forEach { escena.silueta(it, color, ancho) }
    }
    diseno.cuerpo(escena, colores, opciones.dorsalDe(icono))
    if (!diseno.plano) {
        // Volumen «Miniatura»: la mitad derecha en sombra y un brillo en la izquierda, solo dentro del dibujo.
        escena.recortado(diseno.siluetas) {
            escena.ruta("M24 -4h30v56H24z", NEGRO, OPACIDAD_CARA_OSCURA)
            escena.linea("M13.5 31C12 20 15.5 11.5 22 7.5", BLANCO, 2.4f, OPACIDAD_BRILLO, redondeada = true)
        }
    }
}

/** El bitmap del marcador con [opciones] para una pantalla de [densidad] (px por dp); apunta hacia arriba. */
internal fun bitmapMarcador(
    icono: IconoPosicion,
    opciones: OpcionesMarcador,
    densidad: Float,
): Bitmap {
    val unidadPx = opciones.tamano.dp * densidad / LADO_ICONO
    val lado = (LADO_LIENZO * unidadPx).roundToInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
    val lienzo = Canvas(bitmap)
    val escala = lado / LADO_LIENZO
    lienzo.scale(escala, escala)
    lienzo.translate(MARGEN, MARGEN)
    pintarMarcador(lienzo, icono, opciones)
    return bitmap
}
