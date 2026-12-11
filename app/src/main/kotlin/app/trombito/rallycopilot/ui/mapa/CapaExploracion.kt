package app.trombito.rallycopilot.ui.mapa

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.ui.graphics.toArgb
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.ruta.SegmentoExploracion
import app.trombito.rallycopilot.ui.theme.DarkColors
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

private const val ID_FUENTE = "exploracion-fuente"
private const val ID_BORDE_FINO = "exploracion-borde-fino"
private const val ID_BORDE_GRUESO = "exploracion-borde-grueso"
private const val ID_LINEA_EXPLORA = "exploracion-linea-explora"
private const val ID_LINEA_PROBABLE = "exploracion-linea-probable"
private const val ID_LINEA_CANDIDATA = "exploracion-linea-candidata"
internal const val PROPIEDAD_TIPO_LINEA = "tipo"
internal const val PROPIEDAD_COLOR_LINEA = "color"
internal const val PROPIEDAD_OPACIDAD_LINEA = "op"

/** Cuánto dura el revelado de la exploración: ~10 ms por segmento, entre 1,5 y 2,5 s. */
internal const val REVELADO_MIN_MS = 1_500L
internal const val REVELADO_MAX_MS = 2_500L
internal const val REVELADO_POR_SEGMENTO_MS = 10L

/** Un segmento recién abierto brilla ([OPACIDAD_FRENTE]) y se apaga hasta [OPACIDAD_TENUE] en [FRENTE_MS]. */
internal const val FRENTE_MS = 500L
internal const val APARECE_SEGMENTO_MS = 120L
internal const val OPACIDAD_FRENTE = 0.85f
internal const val OPACIDAD_TENUE = 0.4f

/** Al llegar las candidatas, la exploración se desvanece y ellas entran escalonadas. */
internal const val DESVANECE_EXPLORACION_MS = 400L
internal const val ESCALON_CANDIDATA_MS = 150L
internal const val APARECE_CANDIDATA_MS = 300L
internal const val OPACIDAD_CANDIDATA = 0.85f

/** Con las candidatas a la vista se espera [ESPERA_ELECCION_MS] y entonces las no elegidas se desvanecen. */
internal const val ESPERA_ELECCION_MS = 600L
internal const val DESVANECE_RESTO_MS = 600L

/** Camino probable: opacidad de su contorno y pulso (periodo y límites) de la línea. */
internal const val OPACIDAD_BORDE_PROBABLE = 0.15f
internal const val PERIODO_PULSO_MS = 1_800L
internal const val PULSO_MIN = 0.25f
internal const val PULSO_MAX = 0.6f

private const val CLAVE_CANDIDATAS = 100_000
private const val CLAVE_PROBABLE = 200_000
private const val OPACIDAD_MINIMA_VISIBLE = 0.01f
private const val NIVELES_HUELLA = 20
private const val PRIMO_HUELLA = 31
private const val INTERVALO_TICK_MS = 66L

/** Solo con el pulso del camino probable (una propiedad de la capa) basta con ~10 fps. */
private const val INTERVALO_PULSO_MS = 100L

private const val EXPONENTE_ANCHO = 1.5f
private const val ZOOM_MINIMO = 8
private const val ZOOM_MEDIO = 14
private const val ZOOM_MAXIMO = 18
private const val ANCHO_FINO_MINIMO = 1.2f
private const val ANCHO_FINO_MEDIO = 2.5f
private const val ANCHO_FINO_MAXIMO = 4f
private const val ANCHO_GRUESO_MINIMO = 2.5f
private const val ANCHO_GRUESO_MEDIO = 5f
private const val ANCHO_GRUESO_MAXIMO = 9f
private const val EXTRA_BORDE = 2f
private const val OPACIDAD_BORDE = 0.35f
private val GUIONES_PROBABLE = arrayOf(1.6f, 1.6f)

/** Latón de la marca: se lee sobre el mapa oscuro, el claro y el satélite (el contorno carbón hace el resto). */
internal const val COLOR_EXPLORA: Int = 0xFFE5AB46.toInt()
private const val COLOR_RAPIDA: Int = 0xFFF2EDE0.toInt()
private const val COLOR_VARIANTE: Int = 0xFF7CC4FF.toInt()
private const val COLOR_TU_CAMINO: Int = 0xFF3DDC84.toInt()

/** Qué candidata es: decide su color mientras compiten (la elegida pasa al rojo de la ruta, [COLOR_RUTA]). */
enum class TipoCandidata(
    val color: Int,
) {
    RAPIDA(COLOR_RAPIDA),
    VARIANTE(COLOR_VARIANTE),
    TU_CAMINO(COLOR_TU_CAMINO),
}

/** Una ruta candidata ya calculada: su [id] (el de la elegida en [EntradaExploracion.elegida]), su tipo y su línea. */
data class CandidataExploracion(
    val id: String,
    val tipo: TipoCandidata,
    val puntos: List<PuntoGeo>,
)

/**
 * Todo lo que la capa necesita saber, como estado inmutable (ver [CapaExploracion.actualizar]):
 * - [calculando]: hay un cálculo de ruta en curso (`Cargando` o `Recalculando`).
 * - [segmentos]: la exploración visual del motor ([app.trombito.rallycopilot.motor.ruta.ExploracionVisual.explorar]);
 *   vacía si no hay conectividad (entonces solo se animan las candidatas).
 * - [candidatas] y [elegida] (id de la candidata que se queda).
 * - [caminoProbable]: en libre, la línea por delante (`ExploracionVisual.caminoProbable`).
 */
data class EntradaExploracion(
    val calculando: Boolean = false,
    val segmentos: List<SegmentoExploracion> = emptyList(),
    val candidatas: List<CandidataExploracion> = emptyList(),
    val elegida: String? = null,
    val caminoProbable: List<PuntoGeo> = emptyList(),
) {
    /** Algo que enseñar: un cálculo en curso, candidatas o un camino probable. */
    val activa: Boolean get() = calculando || candidatas.isNotEmpty() || caminoProbable.size >= 2

    companion object {
        val VACIA = EntradaExploracion()
    }
}

internal enum class TipoLinea(
    val valor: String,
) {
    EXPLORA("exp"),
    CANDIDATA("cand"),
    ELEGIDA("eleg"),
    PROBABLE("prob"),
}

/** Una línea del fotograma: [clave] estable entre fotogramas, color ARGB y [opacidad] 0..1. */
internal data class LineaVisual(
    val clave: Int,
    val tipo: TipoLinea,
    val color: Int,
    val opacidad: Float,
    val puntos: List<PuntoGeo>,
)

/**
 * Lo que hay que pintar en un instante. [animando]: el fotograma aún cambia con el tiempo (hay que seguir pidiendo
 * fotogramas); [pulsando]: hay camino probable (su pulso va aparte, por una propiedad de la capa). [huella] resume qué
 * líneas (con su geometría: número de puntos y extremos) y a qué opacidad (a pasos de 5 %): si no cambia, no hace
 * falta reenviar nada a MapLibre; si el camino probable avanza o una candidata cambia de trazo, cambia.
 */
internal class Fotograma(
    val lineas: List<LineaVisual>,
    val animando: Boolean,
    val pulsando: Boolean,
) {
    val huella: Int =
        lineas.fold(1) { h, l ->
            val geometria = l.puntos.size * PRIMO_HUELLA + l.puntos.firstOrNull().hashCode()
            val trazo = geometria * PRIMO_HUELLA + l.puntos.lastOrNull().hashCode()
            ((h * PRIMO_HUELLA + l.clave) * PRIMO_HUELLA + l.tipo.ordinal) * PRIMO_HUELLA +
                (l.opacidad * NIVELES_HUELLA).toInt() + trazo
        }
}

/**
 * La línea de tiempo de la animación, pura (sin Android ni reloj propio: recibe `ahoraMs`) para poder probarla:
 *
 * 1. Con [EntradaExploracion.calculando] y segmentos, estos aparecen en orden en 1,5–2,5 s: el recién abierto brilla y
 *    se apaga a un tenue.
 * 2. Al llegar las candidatas (nunca antes de acabar el revelado) la exploración se desvanece en 400 ms y ellas
 *    entran escalonadas.
 * 3. Con la elegida y tras [ESPERA_ELECCION_MS], las demás se desvanecen en 600 ms y la elegida pasa al rojo de ruta.
 * 4. Sin cálculo ni candidatas, y con camino probable, una línea tenue discontinua (pulsa la capa, no esta clase).
 *
 * Si la entrada deja de estar activa, se limpia todo.
 */
@Suppress("TooManyFunctions", "ReturnCount") // una función por tramo de la animación
internal class LineaTiempoExploracion {
    private var entrada = EntradaExploracion.VACIA
    private var inicioExploracionMs: Long? = null
    private var duracionReveladoMs = REVELADO_MIN_MS
    private var inicioCandidatasMs: Long? = null
    private var inicioEleccionMs: Long? = null

    /** Recibe el estado nuevo en el instante [ahoraMs] (ignora el que no cambia). */
    fun entrar(
        nueva: EntradaExploracion,
        ahoraMs: Long,
    ) {
        val anterior = entrada
        if (nueva == anterior) return
        entrada = nueva
        if (!nueva.activa) {
            reiniciar()
            return
        }
        entrarExploracion(anterior, nueva, ahoraMs)
        entrarCandidatas(anterior, nueva, ahoraMs)
        entrarEleccion(anterior, nueva, ahoraMs)
    }

    private fun reiniciar() {
        inicioExploracionMs = null
        inicioCandidatasMs = null
        inicioEleccionMs = null
    }

    private fun entrarExploracion(
        anterior: EntradaExploracion,
        nueva: EntradaExploracion,
        ahoraMs: Long,
    ) {
        val nuevaBusqueda = inicioExploracionMs == null || anterior.segmentos != nueva.segmentos
        if (nueva.calculando && nueva.segmentos.isNotEmpty() && nuevaBusqueda) {
            inicioExploracionMs = ahoraMs
            duracionReveladoMs =
                (nueva.segmentos.size * REVELADO_POR_SEGMENTO_MS).coerceIn(REVELADO_MIN_MS, REVELADO_MAX_MS)
        }
        if (!nueva.calculando && nueva.candidatas.isEmpty()) inicioExploracionMs = null
    }

    private fun entrarCandidatas(
        anterior: EntradaExploracion,
        nueva: EntradaExploracion,
        ahoraMs: Long,
    ) {
        if (nueva.candidatas.isEmpty()) {
            inicioCandidatasMs = null
            inicioEleccionMs = null
        } else if (inicioCandidatasMs == null || anterior.candidatas.map { it.id } != nueva.candidatas.map { it.id }) {
            val finRevelado = inicioExploracionMs?.takeIf { nueva.segmentos.isNotEmpty() }?.plus(duracionReveladoMs)
            inicioCandidatasMs = maxOf(ahoraMs, finRevelado ?: ahoraMs)
            inicioEleccionMs = null
        }
    }

    private fun entrarEleccion(
        anterior: EntradaExploracion,
        nueva: EntradaExploracion,
        ahoraMs: Long,
    ) {
        if (nueva.elegida == null || nueva.candidatas.isEmpty()) {
            inicioEleccionMs = null
        } else if (inicioEleccionMs == null || anterior.elegida != nueva.elegida) {
            inicioEleccionMs = maxOf(ahoraMs, (inicioCandidatasMs ?: ahoraMs) + ESPERA_ELECCION_MS)
        }
    }

    /** Lo que se ve en [ahoraMs]. */
    fun fotograma(ahoraMs: Long): Fotograma {
        val lineas = ArrayList<LineaVisual>()
        val explorando = lineasExploracion(ahoraMs, lineas)
        val compitiendo = lineasCandidatas(ahoraMs, lineas)
        val pulsando = lineaProbable(lineas)
        return Fotograma(lineas, explorando || compitiendo, pulsando)
    }

    /** Añade los segmentos ya abiertos; verdadero mientras la exploración aún cambia. */
    private fun lineasExploracion(
        ahoraMs: Long,
        lineas: MutableList<LineaVisual>,
    ): Boolean {
        val inicio = inicioExploracionMs ?: return false
        val e = entrada
        val desdeCandidatas = inicioCandidatasMs
        if (e.segmentos.isEmpty() || !(e.calculando || desdeCandidatas != null)) return false
        val desvanecida =
            if (desdeCandidatas == null) 0f else ((ahoraMs - desdeCandidatas).toFloat() / DESVANECE_EXPLORACION_MS)
        if (desvanecida >= 1f) return false
        val paso = duracionReveladoMs.toFloat() / e.segmentos.size
        var cambiando = desdeCandidatas != null
        for ((k, segmento) in e.segmentos.withIndex()) {
            val edad = (ahoraMs - inicio) - k * paso
            if (edad < 0f) {
                cambiando = true
                break
            }
            if (edad < FRENTE_MS) cambiando = true
            val entra = (edad / APARECE_SEGMENTO_MS).coerceIn(0f, 1f)
            val frente = (1f - edad / FRENTE_MS).coerceIn(0f, 1f)
            val brillo = OPACIDAD_TENUE + (OPACIDAD_FRENTE - OPACIDAD_TENUE) * frente
            val opacidad = brillo * entra * (1f - desvanecida.coerceAtLeast(0f))
            lineas.add(LineaVisual(segmento.orden, TipoLinea.EXPLORA, COLOR_EXPLORA, opacidad, segmento.puntos))
        }
        return cambiando
    }

    /** Añade las candidatas (la elegida, encima y en rojo); verdadero mientras aún entran o se desvanecen. */
    private fun lineasCandidatas(
        ahoraMs: Long,
        lineas: MutableList<LineaVisual>,
    ): Boolean {
        val inicio = inicioCandidatasMs ?: return false
        val e = entrada
        val eleccion = inicioEleccionMs.takeIf { e.elegida != null && e.candidatas.any { it.id == e.elegida } }
        val decidida = eleccion != null && ahoraMs >= eleccion
        val avance = if (eleccion == null) 0f else (ahoraMs - eleccion).toFloat() / DESVANECE_RESTO_MS
        val realce = avance.coerceIn(0f, 1f)
        var cambiando = eleccion != null && realce < 1f
        var ganadora: LineaVisual? = null
        for ((i, c) in e.candidatas.withIndex()) {
            val desde = inicio + i * ESCALON_CANDIDATA_MS
            val entra = ((ahoraMs - desde).toFloat() / APARECE_CANDIDATA_MS).coerceIn(0f, 1f)
            if (ahoraMs < desde || entra < 1f) cambiando = true
            val gana = decidida && c.id == e.elegida
            val base = OPACIDAD_CANDIDATA * entra
            val linea = if (ahoraMs < desde) null else lineaDeCandidata(i, c, base, decidida, realce)
            if (gana) ganadora = linea else linea?.let { lineas.add(it) }
        }
        ganadora?.let { lineas.add(it) }
        return cambiando
    }

    /** La línea de la candidata [i] con su [base] de opacidad: la elegida sube a 1 y las demás bajan a 0 ([realce]). */
    private fun lineaDeCandidata(
        i: Int,
        c: CandidataExploracion,
        base: Float,
        decidida: Boolean,
        realce: Float,
    ): LineaVisual? {
        val clave = CLAVE_CANDIDATAS + i
        return if (decidida && c.id == entrada.elegida) {
            LineaVisual(clave, TipoLinea.ELEGIDA, COLOR_RUTA, base + (1f - base) * realce, c.puntos)
        } else {
            val opacidad = if (decidida) base * (1f - realce) else base
            if (opacidad > OPACIDAD_MINIMA_VISIBLE) {
                LineaVisual(clave, TipoLinea.CANDIDATA, c.tipo.color, opacidad, c.puntos)
            } else {
                null
            }
        }
    }

    /** Añade el camino probable (sin cálculo ni candidatas); verdadero si lo hay, para que la capa lo haga pulsar. */
    private fun lineaProbable(lineas: MutableList<LineaVisual>): Boolean {
        val e = entrada
        if (e.calculando || e.candidatas.isNotEmpty() || e.caminoProbable.size < 2) return false
        val camino = e.caminoProbable
        lineas.add(LineaVisual(CLAVE_PROBABLE, TipoLinea.PROBABLE, COLOR_EXPLORA, OPACIDAD_BORDE_PROBABLE, camino))
        return true
    }
}

/** Opacidad de la línea del camino probable en [ahoraMs]: un latido suave entre [PULSO_MIN] y [PULSO_MAX]. */
internal fun opacidadPulso(ahoraMs: Long): Float {
    val fase = (ahoraMs % PERIODO_PULSO_MS).toDouble() / PERIODO_PULSO_MS
    val onda = (1.0 + sin(2.0 * PI * fase)) / 2.0
    return PULSO_MIN + (PULSO_MAX - PULSO_MIN) * onda.toFloat()
}

/** La geometría de [linea] como `LineString` de MapLibre. */
internal fun trazoDe(linea: LineaVisual): LineString =
    LineString.fromLngLats(linea.puntos.map { Point.fromLngLat(it.lon, it.lat) })

/**
 * Las líneas del fotograma como features (`tipo`, `color` «#RRGGBB» y `op`); la elegida, la última (encima). El
 * [trazo] de cada línea se puede cachear (la geometría no cambia durante el revelado, solo la opacidad).
 */
internal fun exploracionGeoJson(
    lineas: List<LineaVisual>,
    trazo: (LineaVisual) -> LineString = ::trazoDe,
): FeatureCollection =
    FeatureCollection.fromFeatures(
        lineas
            .filter { it.puntos.size >= 2 }
            .map { l ->
                Feature.fromGeometry(trazo(l)).also {
                    it.addStringProperty(PROPIEDAD_TIPO_LINEA, l.tipo.valor)
                    it.addStringProperty(PROPIEDAD_COLOR_LINEA, hexadecimal(l.color))
                    it.addNumberProperty(PROPIEDAD_OPACIDAD_LINEA, l.opacidad)
                }
            },
    )

private const val MASCARA_RGB = 0xFFFFFF

private fun hexadecimal(color: Int): String = String.format(Locale.ROOT, "#%06X", color and MASCARA_RGB)

/**
 * «Buscando camino»: capa de líneas animadas del mapa, ligera. Un solo `GeoJsonSource` que se reescribe a ~15 fps
 * mientras la animación cambia (y solo si el fotograma cambió: ver [Fotograma.huella]; las geometrías se cachean, solo
 * cambia la opacidad), sin recomposiciones por fotograma: el tictac es un bucle de `Handler` (no depende de la escala
 * de animación del sistema) que se para solo cuando todo queda quieto. El pulso del camino probable mueve solo la
 * opacidad de su capa (a ~10 fps) y la geometría se manda una vez por cada camino nuevo. [pausar] y [reanudar] paran
 * y retoman el tictac con la pantalla (`activar(false)` / `activar(true)` de la vista del mapa).
 *
 * Cinco `LineLayer` (dos contornos carbón y las líneas de exploración, camino
 * probable y candidatas) que se leen sobre mapa claro, oscuro y satélite; se instalan justo bajo la primera capa de
 * símbolos, ANTES de [CapaRuta], así que la ruta de verdad queda encima. Una instancia por mapa.
 *
 * Qué estado necesita (ver [EntradaExploracion]): `calculando` (los estados `Cargando` y `Recalculando`), los
 * `segmentos` de `ExploracionVisual.explorar(origen, destino)` (calculados fuera del hilo principal al empezar el
 * cálculo), las `candidatas` y la `elegida` cuando llegan, y el `caminoProbable` de
 * `ExploracionVisual.caminoProbable(posición, rumbo, vía, trazas)` en conducción libre (como mucho una vez por
 * segundo). Al terminar (elegida ya en rojo, cuando [CapaRuta] ha tomado el relevo), el llamador pasa
 * [EntradaExploracion.VACIA] y la capa se limpia. Con `visible = false` (ajuste «Qué canta») no se pinta nada.
 */
@Suppress("TooManyFunctions") // una función por capa y por tramo de la instalación
internal class CapaExploracion {
    private val tiempo = LineaTiempoExploracion()
    private var fuente: GeoJsonSource? = null
    private var capaProbable: LineLayer? = null
    private var huellaEnviada: Int? = null
    private val manejador by lazy { Handler(Looper.getMainLooper()) }
    private val tictac =
        Runnable {
            tictacProgramado = false
            pintar(SystemClock.uptimeMillis())
        }
    private var tictacProgramado = false
    private var pausada = false
    private val trazos = HashMap<Int, Pair<List<PuntoGeo>, LineString>>()

    fun instalar(estilo: Style) {
        detener()
        huellaEnviada = null
        val nueva = GeoJsonSource(ID_FUENTE, FeatureCollection.fromFeatures(emptyList<Feature>()))
        estilo.addSource(nueva)
        fuente = nueva
        val carbon = DarkColors.surfaceContainerLowest.toArgb()
        val probable = lineaProbable()
        capaProbable = probable
        val gruesas = esTipo(TipoLinea.CANDIDATA, TipoLinea.ELEGIDA)
        val capas =
            listOf(
                borde(ID_BORDE_FINO, carbon, anchoFino(EXTRA_BORDE), esTipo(TipoLinea.EXPLORA, TipoLinea.PROBABLE)),
                borde(ID_BORDE_GRUESO, carbon, anchoGrueso(EXTRA_BORDE), gruesas),
                lineaExplora(),
                probable,
                lineaCandidata(),
            )
        val etiquetas = estilo.layers.firstOrNull { it is SymbolLayer }?.id
        capas.forEach { if (etiquetas != null) estilo.addLayerBelow(it, etiquetas) else estilo.addLayer(it) }
    }

    /**
     * Pone el estado actual de la animación. Es barato y se puede llamar en cada cambio de estado; lo que no cambia
     * no reinicia nada. [visible] = false (ajuste apagado) equivale a [EntradaExploracion.VACIA].
     */
    fun actualizar(
        estilo: Style,
        entrada: EntradaExploracion,
        visible: Boolean = true,
    ) {
        fuente = estilo.getSourceAs<GeoJsonSource>(ID_FUENTE) ?: return
        capaProbable = estilo.getLayerAs<LineLayer>(ID_LINEA_PROBABLE)
        val ahora = SystemClock.uptimeMillis()
        tiempo.entrar(if (visible) entrada else EntradaExploracion.VACIA, ahora)
        pintar(ahora)
    }

    /** Corta el tictac (al cambiar de estilo o cerrar el mapa) sin tocar la fuente. */
    fun detener() {
        manejador.removeCallbacks(tictac)
        tictacProgramado = false
    }

    /** La pantalla deja de verse: para el tictac (y el pulso) hasta [reanudar]; el estado se conserva. */
    fun pausar() {
        pausada = true
        detener()
    }

    /** La pantalla vuelve: retoma el tictac donde corresponda al instante actual (sin esperar otra entrada). */
    fun reanudar() {
        pausada = false
        if (fuente != null) pintar(SystemClock.uptimeMillis())
    }

    private fun pintar(ahoraMs: Long) {
        val f = tiempo.fotograma(ahoraMs)
        if (f.huella != huellaEnviada) {
            huellaEnviada = f.huella
            fuente?.setGeoJson(exploracionGeoJson(f.lineas, ::trazoCacheado))
            trazos.keys.retainAll(f.lineas.map { it.clave }.toSet())
        }
        if (f.pulsando) capaProbable?.setProperties(PropertyFactory.lineOpacity(opacidadPulso(ahoraMs)))
        gestionarTictac(f.animando, f.pulsando)
    }

    /** El `LineString` de [linea]: el de antes si su geometría es la misma lista; si no, uno nuevo. */
    private fun trazoCacheado(linea: LineaVisual): LineString {
        val previo = trazos[linea.clave]
        if (previo != null && previo.first === linea.puntos) return previo.second
        return trazoDe(linea).also { trazos[linea.clave] = linea.puntos to it }
    }

    private fun gestionarTictac(
        animando: Boolean,
        pulsando: Boolean,
    ) {
        if (pausada || !(animando || pulsando)) {
            detener()
        } else if (!tictacProgramado) {
            tictacProgramado = true
            manejador.postDelayed(tictac, if (animando) INTERVALO_TICK_MS else INTERVALO_PULSO_MS)
        }
    }

    private fun anchoFino(extra: Float): Expression =
        ancho(ANCHO_FINO_MINIMO, ANCHO_FINO_MEDIO, ANCHO_FINO_MAXIMO, extra)

    private fun anchoGrueso(extra: Float): Expression =
        ancho(ANCHO_GRUESO_MINIMO, ANCHO_GRUESO_MEDIO, ANCHO_GRUESO_MAXIMO, extra)

    private fun ancho(
        minimo: Float,
        medio: Float,
        maximo: Float,
        extra: Float,
    ): Expression =
        Expression.interpolate(
            Expression.exponential(EXPONENTE_ANCHO),
            Expression.zoom(),
            Expression.stop(ZOOM_MINIMO, minimo + extra),
            Expression.stop(ZOOM_MEDIO, medio + extra),
            Expression.stop(ZOOM_MAXIMO, maximo + extra),
        )

    private fun esTipo(tipo: TipoLinea): Expression =
        Expression.eq(Expression.get(PROPIEDAD_TIPO_LINEA), Expression.literal(tipo.valor))

    private fun esTipo(
        uno: TipoLinea,
        otro: TipoLinea,
    ): Expression = Expression.any(esTipo(uno), esTipo(otro))

    /** Contorno carbón de las líneas que pasan el [filtro] (más ancho y tenue): lectura sobre mapa claro y satélite. */
    private fun borde(
        id: String,
        color: Int,
        ancho: Expression,
        filtro: Expression,
    ): LineLayer =
        LineLayer(id, ID_FUENTE)
            .withProperties(
                PropertyFactory.lineColor(color),
                PropertyFactory.lineOpacity(
                    Expression.product(Expression.get(PROPIEDAD_OPACIDAD_LINEA), Expression.literal(OPACIDAD_BORDE)),
                ),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineWidth(ancho),
            ).withFilter(filtro)

    private fun lineaExplora(): LineLayer =
        LineLayer(ID_LINEA_EXPLORA, ID_FUENTE)
            .withProperties(
                PropertyFactory.lineColor(Expression.toColor(Expression.get(PROPIEDAD_COLOR_LINEA))),
                PropertyFactory.lineOpacity(Expression.get(PROPIEDAD_OPACIDAD_LINEA)),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineWidth(anchoFino(0f)),
            ).withFilter(esTipo(TipoLinea.EXPLORA))

    private fun lineaProbable(): LineLayer =
        LineLayer(ID_LINEA_PROBABLE, ID_FUENTE)
            .withProperties(
                PropertyFactory.lineColor(Expression.toColor(Expression.get(PROPIEDAD_COLOR_LINEA))),
                PropertyFactory.lineOpacity(PULSO_MIN),
                PropertyFactory.lineDasharray(GUIONES_PROBABLE),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineWidth(anchoFino(0f)),
            ).withFilter(esTipo(TipoLinea.PROBABLE))

    private fun lineaCandidata(): LineLayer =
        LineLayer(ID_LINEA_CANDIDATA, ID_FUENTE)
            .withProperties(
                PropertyFactory.lineColor(Expression.toColor(Expression.get(PROPIEDAD_COLOR_LINEA))),
                PropertyFactory.lineOpacity(Expression.get(PROPIEDAD_OPACIDAD_LINEA)),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineWidth(anchoGrueso(0f)),
            ).withFilter(esTipo(TipoLinea.CANDIDATA, TipoLinea.ELEGIDA))
}
