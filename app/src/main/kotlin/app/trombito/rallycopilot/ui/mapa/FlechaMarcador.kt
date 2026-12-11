package app.trombito.rallycopilot.ui.mapa

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.geojson.Feature
import kotlin.math.pow

/*
 * Marcador común de los fantasmas (récord, media, amigo) y de los coches del grupo: una flecha del color de cada uno,
 * girada según su rumbo, con su INICIAL dentro (la letra va en una capa de texto, así no gira con la flecha y se lee
 * siempre), un rótulo un poco por encima con su nombre, velocidad y distancia al jugador, y, al tocarlo, una tarjeta
 * (ver [fichaDeFeature]).
 *
 * Enganche con el toque (lo hace quien gestione los toques del mapa, ver [IDS_CAPAS_MARCADORES_TOCABLES]): consultar
 * las features renderizadas de esas capas con un margen de ~24 dp alrededor del toque (la flecha mide ~33 dp, menos
 * que un objetivo accesible), pasar la primera a [fichaDeFeature] y pintar [TarjetaMarcadorMapa] con el resultado.
 */

/** Capas con las flechas de los fantasmas y de los coches del grupo: las que hay que consultar al tocar el mapa. */
internal val IDS_CAPAS_MARCADORES_TOCABLES = listOf(ID_CAPA_FANTASMA, ID_CAPA_COCHES_GRUPO)

/** Capa de las flechas (con su inicial) de los fantasmas. */
internal const val ID_CAPA_FANTASMA = "fantasma-capa"

/** Capa de las flechas (con su inicial) de los coches del grupo. */
internal const val ID_CAPA_COCHES_GRUPO = "coches-grupo-capa"

/** Propiedades de cada punto de marcador (las lee [fichaDeFeature] y las usan las expresiones de las capas). */
internal const val PROPIEDAD_INICIAL = "inicial"
internal const val PROPIEDAD_COLOR_INICIAL = "colorInicial"
internal const val PROPIEDAD_ROTULO = "rotulo"
internal const val PROPIEDAD_TITULO = "titulo"
internal const val PROPIEDAD_COLOR_MARCADOR = "color"
internal const val PROPIEDAD_KMH = "kmh"
internal const val PROPIEDAD_DISTANCIA_M = "distanciaM"
internal const val PROPIEDAD_DELTA_S = "deltaS"

/** Identifica al marcador entre actualizaciones (ver [claveFantasma] y [claveCoche]): la tarjeta abierta lo sigue. */
internal const val PROPIEDAD_CLAVE = "clave"

/** Propiedades que leen las capas de flechas: la imagen de cada punto y su rumbo (grados desde el norte). */
internal const val PROPIEDAD_IMAGEN_MARCADOR = "imagen"
internal const val PROPIEDAD_RUMBO_MARCADOR = "rumbo"

/** Lado de la imagen de la flecha, en dp, y del viewport en que se dibuja la silueta. */
private const val LADO_FLECHA_DP = 48f
private const val LADO_VIEWPORT = 52f
private const val GROSOR_CONTORNO = 3.2f
private const val GROSOR_HALO = 6.4f
private const val COLOR_CONTORNO = 0xFF14161A.toInt()
private const val COLOR_HALO = 0xFFF1F3F6.toInt()

/** Altura a la que queda la punta de la flecha sobre su centro, en dp (para colocar el rótulo justo encima). */
private const val PUNTA_SOBRE_CENTRO_DP = 22f

private const val COLOR_TEXTO_ROTULO = "#F2EDE0"
private const val COLOR_HALO_ROTULO = "#0E0F12"
private const val HALO_ROTULO_DP = 3f
private const val TEXTO_ROTULO_SP = 13f
private const val TEXTO_INICIAL_SP = 14f
private const val ANCHO_MAX_ROTULO_EM = 24f
private val FUENTE_TEXTO = arrayOf("Noto Sans Medium")

/** Lo que sube el rótulo sobre el centro de la flecha, en «em» del propio rótulo. */
private const val SUBIDA_ROTULO_EM = (PUNTA_SOBRE_CENTRO_DP + 3f) / TEXTO_ROTULO_SP

/**
 * Por encima de esta luminancia (0..1) la letra de la flecha va en carbón; por debajo, en blanco. Es el punto en que
 * el contraste de carbón y de blanco con el fondo se iguala (WCAG): se elige siempre el que más contrasta.
 */
private const val LUMINANCIA_FONDO_CLARO = 0.18

private const val CANAL_MAXIMO = 0xFF
private const val BITS_ROJO = 16
private const val BITS_VERDE = 8
private const val UMBRAL_LINEAL = 0.03928
private const val DIVISOR_LINEAL = 12.92
private const val OFFSET_GAMMA = 0.055
private const val ESCALA_GAMMA = 1.055
private const val EXPONENTE_GAMMA = 2.4
private const val PESO_ROJO = 0.2126
private const val PESO_VERDE = 0.7152
private const val PESO_AZUL = 0.0722

private const val COLOR_INICIAL_CLARA = "#FFFFFF"
private const val COLOR_INICIAL_OSCURA = "#14161A"

/**
 * La flecha común de un marcador de [color]: una cabeza de flecha con contorno carbón y un fino halo claro (se lee
 * sobre mapa claro, oscuro y satélite), apuntando hacia arriba (norte, rumbo 0). Sin letra: la inicial va en la capa.
 */
internal fun flechaMarcador(
    contexto: Context,
    color: Int,
): Bitmap {
    val densidad = contexto.resources.displayMetrics.density
    val lado = (LADO_FLECHA_DP * densidad).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
    val lienzo = Canvas(bitmap)
    val escala = lado / LADO_VIEWPORT
    val silueta = siluetaFlecha(escala)
    val trazo =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL_AND_STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
    trazo.color = COLOR_HALO
    trazo.strokeWidth = GROSOR_HALO * escala
    lienzo.drawPath(silueta, trazo)
    trazo.color = COLOR_CONTORNO
    trazo.strokeWidth = GROSOR_CONTORNO * escala
    lienzo.drawPath(silueta, trazo)
    val relleno = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    relleno.color = color
    lienzo.drawPath(silueta, relleno)
    return bitmap
}

/** La cabeza de flecha (punta arriba, muesca en la base) dentro del viewport de [LADO_VIEWPORT], centrada. */
private fun siluetaFlecha(escala: Float): Path =
    Path().apply {
        moveTo(26f * escala, 5f * escala)
        lineTo(46f * escala, 47f * escala)
        lineTo(26f * escala, 38f * escala)
        lineTo(6f * escala, 47f * escala)
        close()
    }

/** El color de la letra sobre una flecha de [color]: carbón sobre colores claros, blanco sobre los oscuros. */
internal fun colorTextoInicial(color: Int): String =
    if (luminancia(color) > LUMINANCIA_FONDO_CLARO) {
        COLOR_INICIAL_OSCURA
    } else {
        COLOR_INICIAL_CLARA
    }

/**
 * Luminancia relativa (0..1, WCAG) de un [color] ARGB, ignorando su alfa. Es una función pura: no usa
 * `android.graphics`, así que se prueba en la JVM sin Robolectric.
 */
internal fun luminancia(color: Int): Double {
    fun canal(desplazamiento: Int): Double {
        val c = (color shr desplazamiento and CANAL_MAXIMO) / CANAL_MAXIMO.toDouble()
        return if (c <= UMBRAL_LINEAL) c / DIVISOR_LINEAL else ((c + OFFSET_GAMMA) / ESCALA_GAMMA).pow(EXPONENTE_GAMMA)
    }
    return PESO_ROJO * canal(BITS_ROJO) + PESO_VERDE * canal(BITS_VERDE) + PESO_AZUL * canal(0)
}

/**
 * Capa de las flechas de un marcador: el icono de [PROPIEDAD_IMAGEN_MARCADOR] girado por [PROPIEDAD_RUMBO_MARCADOR]
 * (sobre el mapa) con su inicial centrada y siempre de pie. [opacidad] afecta al icono y a la letra; [filtro] deja
 * fuera los puntos que no son marcadores (p. ej. el que solo lleva un bocadillo).
 */
internal fun capaFlechas(
    id: String,
    fuente: String,
    opacidad: Expression,
    filtro: Expression? = null,
): SymbolLayer {
    val capa =
        SymbolLayer(id, fuente).withProperties(
            PropertyFactory.iconImage(Expression.get(PROPIEDAD_IMAGEN_MARCADOR)),
            PropertyFactory.iconRotate(Expression.get(PROPIEDAD_RUMBO_MARCADOR)),
            // El rumbo es sobre el mapa: la flecha gira con él, la letra no.
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconOpacity(opacidad),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.textField(Expression.get(PROPIEDAD_INICIAL)),
            PropertyFactory.textFont(FUENTE_TEXTO),
            PropertyFactory.textSize(TEXTO_INICIAL_SP),
            PropertyFactory.textColor(Expression.toColor(Expression.get(PROPIEDAD_COLOR_INICIAL))),
            PropertyFactory.textRotationAlignment(Property.TEXT_ROTATION_ALIGNMENT_VIEWPORT),
            PropertyFactory.textPitchAlignment(Property.TEXT_PITCH_ALIGNMENT_VIEWPORT),
            PropertyFactory.textOpacity(opacidad),
            PropertyFactory.textAllowOverlap(true),
            PropertyFactory.textIgnorePlacement(true),
        )
    return if (filtro != null) capa.withFilter(filtro) else capa
}

/**
 * Capa del rótulo de un marcador (nombre, velocidad y distancia), un poco por encima de su flecha. Texto claro con halo
 * carbón: se lee igual sobre el mapa claro, el oscuro y el satélite.
 */
internal fun capaRotulos(
    id: String,
    fuente: String,
    opacidad: Expression,
    filtro: Expression? = null,
): SymbolLayer {
    val capa =
        SymbolLayer(id, fuente).withProperties(
            PropertyFactory.textField(Expression.get(PROPIEDAD_ROTULO)),
            PropertyFactory.textFont(FUENTE_TEXTO),
            PropertyFactory.textSize(TEXTO_ROTULO_SP),
            PropertyFactory.textColor(COLOR_TEXTO_ROTULO),
            PropertyFactory.textHaloColor(COLOR_HALO_ROTULO),
            PropertyFactory.textHaloWidth(HALO_ROTULO_DP),
            PropertyFactory.textAnchor(Property.TEXT_ANCHOR_BOTTOM),
            PropertyFactory.textOffset(arrayOf(0f, -SUBIDA_ROTULO_EM)),
            PropertyFactory.textMaxWidth(ANCHO_MAX_ROTULO_EM),
            PropertyFactory.textRotationAlignment(Property.TEXT_ROTATION_ALIGNMENT_VIEWPORT),
            PropertyFactory.textPitchAlignment(Property.TEXT_PITCH_ALIGNMENT_VIEWPORT),
            PropertyFactory.textOpacity(opacidad),
            PropertyFactory.textAllowOverlap(true),
            PropertyFactory.textIgnorePlacement(true),
        )
    return if (filtro != null) capa.withFilter(filtro) else capa
}

/**
 * Añade a la feature lo que comparten todos los marcadores: su [clave], la inicial y su color de letra, el [color] de
 * la flecha, el rótulo y, para la tarjeta, el título, la velocidad, la distancia y la diferencia (solo las que se
 * sepan).
 */
internal fun Feature.conDatosMarcador(
    clave: String,
    color: Int,
    rotulo: RotuloMarcador,
) {
    addStringProperty(PROPIEDAD_CLAVE, clave)
    addStringProperty(PROPIEDAD_INICIAL, rotulo.inicial)
    addStringProperty(PROPIEDAD_COLOR_INICIAL, colorTextoInicial(color))
    addNumberProperty(PROPIEDAD_COLOR_MARCADOR, color)
    addStringProperty(PROPIEDAD_TITULO, rotulo.titulo)
    if (rotulo.texto.isNotEmpty()) addStringProperty(PROPIEDAD_ROTULO, rotulo.texto)
    rotulo.kmh?.let { addNumberProperty(PROPIEDAD_KMH, it) }
    rotulo.distanciaM?.let { addNumberProperty(PROPIEDAD_DISTANCIA_M, it) }
    rotulo.deltaS?.let { addNumberProperty(PROPIEDAD_DELTA_S, it) }
}

/**
 * La tarjeta de un marcador tocado (una feature de [IDS_CAPAS_MARCADORES_TOCABLES]); null si no es un marcador. Solo
 * lleva las filas de los datos que se conocen.
 */
internal fun fichaDeFeature(
    recursos: Resources,
    feature: Feature,
): FichaMarcador? {
    if (!feature.hasProperty(PROPIEDAD_TITULO)) return null
    val rotulo =
        RotuloMarcador(
            titulo = feature.getStringProperty(PROPIEDAD_TITULO).orEmpty(),
            kmh = feature.numeroOpcional(PROPIEDAD_KMH)?.toInt(),
            distanciaM = feature.numeroOpcional(PROPIEDAD_DISTANCIA_M)?.toDouble(),
            deltaS = feature.numeroOpcional(PROPIEDAD_DELTA_S)?.toDouble(),
            texto = "",
            inicial = feature.getStringProperty(PROPIEDAD_INICIAL).orEmpty(),
        )
    val color = feature.numeroOpcional(PROPIEDAD_COLOR_MARCADOR)?.toInt() ?: Color.GRAY
    return fichaMarcador(recursos, rotulo, color, feature.getStringProperty(PROPIEDAD_CLAVE).orEmpty())
}

private fun Feature.numeroOpcional(propiedad: String): Number? =
    if (hasProperty(propiedad)) getNumberProperty(propiedad) else null
