package app.trombito.rallycopilot.ui.mapa

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val ID_FUENTE = "exploracion-fuente"
private const val ID_BORDE_EXPLORA = "exploracion-borde-explora"
private const val ID_BORDE_PROBABLE = "exploracion-borde-probable"
private const val ID_BORDE_CANDIDATA = "exploracion-borde-candidata"
private const val ID_BORDE_ELEGIDA = "exploracion-borde-elegida"
private const val ID_EXPLORA_TENUE = "exploracion-linea-tenue"
private const val ID_EXPLORA_FRENTE = "exploracion-linea-frente"
private const val ID_LINEA_PROBABLE = "exploracion-linea-probable"
private const val ID_LINEA_CANDIDATA = "exploracion-linea-candidata"
private const val ID_LINEA_ELEGIDA = "exploracion-linea-elegida"
private const val ETIQUETA_MEDIDA = "CapaExploracion"
internal const val PROPIEDAD_TIPO_LINEA = "tipo"
internal const val PROPIEDAD_COLOR_LINEA = "color"
internal const val PROPIEDAD_ORDEN_LINEA = "orden"
internal const val PROPIEDAD_INDICE_LINEA = "idx"

/**
 * Duración de la animación «buscando camino» cuando llega la ruta de una vista previa: lo que tarda en abrirse la
 * exploración, entrar las candidatas y quedar la elegida (el [ExploracionViewModel] la limpia pasado este tiempo, y la
 * línea de la ruta, que estaba oculta, vuelve a verse). Decisión de Joan: 5 s, lenta y fluida.
 */
internal const val DURACION_BUSQUEDA_MS = 5_000L

/** Cuánto dura el revelado de la exploración (las candidatas entran justo después). */
internal const val REVELADO_MS = 2_600L

/** Los segmentos abiertos en los últimos [FRENTE_MS] del revelado brillan; los anteriores quedan tenues. */
internal const val FRENTE_MS = 500L
internal const val OPACIDAD_FRENTE = 0.85f
internal const val OPACIDAD_TENUE = 0.4f

/** Al acabar el revelado, la exploración se desvanece y las candidatas entran escalonadas. */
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

private const val NIVELES_OPACIDAD = 32f

/** ~30 fps mientras dura la animación (y nada después); el pulso del camino probable va a ~5 fps. */
private const val INTERVALO_TICK_MS = 33L
private const val INTERVALO_PULSO_MS = 200L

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
 * - [segmentos]: la exploración visual del motor, ya calculada y acotada al pasillo de las candidatas
 *   ([app.trombito.rallycopilot.motor.ruta.ExploracionVisual.explorar]); vacía si no hay vías (entonces solo se
 *   animan las candidatas).
 * - [candidatas] y [elegida] (id de la candidata que se queda). Con candidatas empieza la animación de
 *   [DURACION_BUSQUEDA_MS].
 * - [caminoProbable]: en libre, la línea por delante (`ExploracionVisual.caminoProbable`).
 * - [ocultarRuta]: la línea de la ruta de verdad queda oculta (mientras se prepara la animación y mientras dura) para
 *   que la animación la «dibuje»; al limpiar la entrada vuelve a verse.
 */
data class EntradaExploracion(
    val segmentos: List<SegmentoExploracion> = emptyList(),
    val candidatas: List<CandidataExploracion> = emptyList(),
    val elegida: String? = null,
    val caminoProbable: List<PuntoGeo> = emptyList(),
    val ocultarRuta: Boolean = false,
) {
    /** Algo que enseñar: la animación (o su preparación) o un camino probable. */
    val activa: Boolean get() = ocultarRuta || candidatas.isNotEmpty() || caminoProbable.size >= 2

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

/**
 * Lo que hay que mostrar en un instante, sin geometría (esa se manda una sola vez por entrada): cuántos segmentos de
 * la exploración están abiertos ([reveladas]) y cuáles brillan (los de orden desde [desdeFrente]), cuántas
 * candidatas se ven y a qué opacidad (todas con el mismo valor, a pasos de 1/32 para que no cambie a cada
 * fotograma). [animando]: aún cambia con el tiempo (hay que seguir pidiendo fotogramas, a ~30 fps); [pulsando]: hay
 * camino probable (su pulso va aparte, por una propiedad de la capa).
 */
internal data class Fotograma(
    val reveladas: Int = 0,
    val desdeFrente: Int = 0,
    val opacidadExploracion: Float = 0f,
    val candidatasVisibles: Int = 0,
    val opacidadCandidatas: Float = 0f,
    val opacidadElegida: Float = 0f,
    val animando: Boolean = false,
    val pulsando: Boolean = false,
)

/**
 * La línea de tiempo de la animación, pura (sin Android ni reloj propio: recibe `ahoraMs`) para poder probarla. Con
 * candidatas en la entrada, desde el instante en que entran dura [DURACION_BUSQUEDA_MS] (la limpia el ViewModel):
 *
 * 1. Los segmentos de la exploración aparecen en orden durante [REVELADO_MS]: los últimos [FRENTE_MS] brillan.
 * 2. Al acabar, la exploración se desvanece en [DESVANECE_EXPLORACION_MS] y las candidatas entran escalonadas.
 * 3. Tras [ESPERA_ELECCION_MS] con las candidatas a la vista, las no elegidas se desvanecen en [DESVANECE_RESTO_MS] y
 *    la elegida pasa al rojo de la ruta. Después queda quieta (sin fotogramas) hasta que el ViewModel limpie.
 * 4. Sin candidatas y con camino probable, una línea tenue discontinua (pulsa la capa, no esta clase).
 *
 * Si la entrada deja de estar activa, se limpia todo.
 */
internal class LineaTiempoExploracion {
    private var entrada = EntradaExploracion.VACIA
    private var inicioMs: Long? = null

    /** Recibe el estado nuevo en el instante [ahoraMs] (ignora el que no cambia). */
    fun entrar(
        nueva: EntradaExploracion,
        ahoraMs: Long,
    ) {
        val anterior = entrada
        if (nueva == anterior) return
        entrada = nueva
        if (!nueva.activa || nueva.candidatas.isEmpty()) {
            inicioMs = null
        } else if (inicioMs == null || anterior.candidatas.isEmpty() || anterior.segmentos != nueva.segmentos) {
            // Una animación nueva; un cambio de candidatas o de elegida con la animación en marcha no la reinicia.
            inicioMs = ahoraMs
        }
    }

    /** Lo que se ve en [ahoraMs]. */
    fun fotograma(ahoraMs: Long): Fotograma {
        val e = entrada
        val inicio = inicioMs
        val pulsando = e.candidatas.isEmpty() && !e.ocultarRuta && e.caminoProbable.size >= 2
        if (inicio == null || e.candidatas.isEmpty()) return Fotograma(pulsando = pulsando)
        val t = max(0L, ahoraMs - inicio)
        return candidatasEn(exploracionEn(t, e.segmentos.size), t, e)
    }

    /** La exploración en el instante [t] (ms desde que entró la animación) con [n] segmentos. */
    private fun exploracionEn(
        t: Long,
        n: Int,
    ): Fotograma {
        if (n == 0) return Fotograma()
        val reveladas = if (t >= REVELADO_MS) n else min(n, (t * n / REVELADO_MS).toInt() + 1)
        val ventana = max(1, (n * FRENTE_MS / REVELADO_MS).toInt())
        val desdeFrente = if (t >= REVELADO_MS) n else max(0, reveladas - ventana)
        val desvanece = ((t - REVELADO_MS).toFloat() / DESVANECE_EXPLORACION_MS).coerceIn(0f, 1f)
        return Fotograma(reveladas, desdeFrente, paso(1f - desvanece))
    }

    /** Añade a [exploracion] las candidatas y la elegida en el instante [t] y si aún hace falta pedir fotogramas. */
    private fun candidatasEn(
        exploracion: Fotograma,
        t: Long,
        e: EntradaExploracion,
    ): Fotograma {
        val reveladoMs = if (e.segmentos.isEmpty()) 0L else REVELADO_MS
        val entra = ((t - reveladoMs).toFloat() / APARECE_CANDIDATA_MS).coerceIn(0f, 1f)
        val escalones = ((t - reveladoMs) / ESCALON_CANDIDATA_MS).toInt() + 1
        val visibles = if (t < reveladoMs) 0 else min(e.candidatas.size, escalones)
        val eleccionMs = reveladoMs + ESPERA_ELECCION_MS
        val valida = e.elegida != null && e.candidatas.any { it.id == e.elegida }
        val avance = ((t - eleccionMs).toFloat() / DESVANECE_RESTO_MS).coerceIn(0f, 1f)
        val realce = if (valida && t >= eleccionMs) avance else 0f
        val finMs =
            maxOf(
                reveladoMs + DESVANECE_EXPLORACION_MS,
                reveladoMs + (e.candidatas.size - 1) * ESCALON_CANDIDATA_MS + APARECE_CANDIDATA_MS,
                if (valida) eleccionMs + DESVANECE_RESTO_MS else 0L,
            )
        return exploracion.copy(
            candidatasVisibles = visibles,
            opacidadCandidatas = paso(OPACIDAD_CANDIDATA * entra * (1f - realce)),
            opacidadElegida = paso(realce),
            animando = t < finMs,
        )
    }

    private fun paso(valor: Float): Float = (valor * NIVELES_OPACIDAD).roundToInt() / NIVELES_OPACIDAD
}

/** Opacidad de la línea del camino probable en [ahoraMs]: un latido suave entre [PULSO_MIN] y [PULSO_MAX]. */
internal fun opacidadPulso(ahoraMs: Long): Float {
    val fase = (ahoraMs % PERIODO_PULSO_MS).toDouble() / PERIODO_PULSO_MS
    val onda = (1.0 + sin(2.0 * PI * fase)) / 2.0
    return PULSO_MIN + (PULSO_MAX - PULSO_MIN) * onda.toFloat()
}

private fun trazoDe(puntos: List<PuntoGeo>): LineString =
    LineString.fromLngLats(puntos.map { Point.fromLngLat(it.lon, it.lat) })

private fun lineaGeoJson(
    puntos: List<PuntoGeo>,
    tipo: TipoLinea,
    color: Int,
    orden: Int,
    indice: Int,
): Feature =
    Feature.fromGeometry(trazoDe(puntos)).also {
        it.addStringProperty(PROPIEDAD_TIPO_LINEA, tipo.valor)
        it.addStringProperty(PROPIEDAD_COLOR_LINEA, hexadecimal(color))
        it.addNumberProperty(PROPIEDAD_ORDEN_LINEA, orden)
        it.addNumberProperty(PROPIEDAD_INDICE_LINEA, indice)
    }

/**
 * Toda la geometría de la entrada en un solo `FeatureCollection` que se manda UNA vez (después solo cambian filtros y
 * opacidades de las capas): un feature por segmento (`tipo` «exp», `orden` = su posición de descubrimiento), uno por
 * candidata («cand», `idx`), la elegida repetida («eleg») y, sin candidatas, el camino probable («prob»). Las líneas
 * de menos de dos puntos se descartan.
 */
internal fun exploracionGeoJson(entrada: EntradaExploracion): FeatureCollection {
    val lineas = ArrayList<Feature>()
    entrada.segmentos.forEachIndexed { orden, s ->
        if (s.puntos.size >= 2) lineas.add(lineaGeoJson(s.puntos, TipoLinea.EXPLORA, COLOR_EXPLORA, orden, 0))
    }
    entrada.candidatas.forEachIndexed { i, c ->
        if (c.puntos.size >= 2) {
            lineas.add(lineaGeoJson(c.puntos, TipoLinea.CANDIDATA, c.tipo.color, 0, i))
            if (c.id == entrada.elegida) lineas.add(lineaGeoJson(c.puntos, TipoLinea.ELEGIDA, COLOR_RUTA, 0, i))
        }
    }
    if (entrada.candidatas.isEmpty() && entrada.caminoProbable.size >= 2) {
        lineas.add(lineaGeoJson(entrada.caminoProbable, TipoLinea.PROBABLE, COLOR_EXPLORA, 0, 0))
    }
    return FeatureCollection.fromFeatures(lineas)
}

private const val MASCARA_RGB = 0xFFFFFF

private fun hexadecimal(color: Int): String = String.format(Locale.ROOT, "#%06X", color and MASCARA_RGB)

/** Qué cambia el mapa de la animación: lo que se manda a MapLibre una vez por entrada (ver [exploracionGeoJson]). */
private data class Geometria(
    val segmentos: List<SegmentoExploracion>,
    val candidatas: List<CandidataExploracion>,
    val elegida: String?,
    val caminoProbable: List<PuntoGeo>,
)

/**
 * «Buscando camino»: capa de líneas animadas del mapa, ligera. Un solo `GeoJsonSource` con TODA la geometría, enviada
 * una vez por entrada nueva; en cada fotograma (~30 fps mientras dura la animación, nada después) solo cambian los
 * filtros por `orden` / `idx` (qué segmentos y candidatas se ven) y la opacidad de cada capa, y solo los que
 * cambiaron respecto al fotograma anterior ([Fotograma] es un `data class` con opacidades a pasos). El tictac es un
 * bucle de `Handler` (no depende de la escala de animación del sistema) que se para solo cuando todo queda quieto.
 * El pulso del camino probable mueve solo la opacidad de su capa (a ~5 fps). [pausar] y [reanudar] paran y retoman el
 * tictac con la pantalla.
 *
 * Con [EntradaExploracion.ocultarRuta] la línea de la ruta (`CapaRuta`) se oculta mientras dura la animación y vuelve
 * al limpiarse. Nueve `LineLayer` (contornos carbón y líneas) bajo la primera capa de símbolos, ANTES de `CapaRuta`.
 * Al acabar una animación anota en el logcat cuántos fotogramas se pintaron y cuánto tardó cada uno.
 */
@Suppress("TooManyFunctions") // una función por capa y por tramo de la instalación
internal class CapaExploracion {
    private val tiempo = LineaTiempoExploracion()
    private var fuente: GeoJsonSource? = null
    private var estiloActual: Style? = null
    private var capas: Capas? = null
    private var geometriaEnviada: Geometria? = null
    private var aplicado: Fotograma? = null
    private var rutaOculta = false
    private var rutaOcultaAplicada: Boolean? = null
    private val manejador by lazy { Handler(Looper.getMainLooper()) }
    private val tictac =
        Runnable {
            tictacProgramado = false
            pintar(SystemClock.uptimeMillis())
        }
    private var tictacProgramado = false
    private var pausada = false
    private val medida = Medida()

    /** Las capas del estilo actual (para no buscarlas por id en cada fotograma). */
    private class Capas(
        val bordeExplora: LineLayer,
        val tenue: LineLayer,
        val frente: LineLayer,
        val candidata: Par,
        val elegida: Par,
        val probable: LineLayer,
    )

    /** Una línea con su contorno carbón debajo. */
    private class Par(
        val borde: LineLayer,
        val linea: LineLayer,
    )

    /** Fotogramas pintados y lo que tardó cada uno en la animación en curso. */
    private class Medida {
        var fotogramas = 0
        var totalNs = 0L
        var maxNs = 0L

        fun anotar(ns: Long) {
            fotogramas++
            totalNs += ns
            if (ns > maxNs) maxNs = ns
        }

        fun volcar() {
            if (fotogramas > 0) {
                val medioUs = totalNs / fotogramas / MIL
                val maxUs = maxNs / MIL
                Log.i(ETIQUETA_MEDIDA, "animacion fotogramas=$fotogramas pintar_us_medio=$medioUs max_us=$maxUs")
            }
            fotogramas = 0
            totalNs = 0L
            maxNs = 0L
        }
    }

    fun instalar(estilo: Style) {
        detener()
        aplicado = null
        geometriaEnviada = null
        rutaOcultaAplicada = null
        estiloActual = estilo
        val nueva = GeoJsonSource(ID_FUENTE, FeatureCollection.fromFeatures(emptyList<Feature>()))
        estilo.addSource(nueva)
        fuente = nueva
        val carbon = DarkColors.surfaceContainerLowest.toArgb()
        val fino = esTipo(TipoLinea.EXPLORA)
        val bordeExplora = borde(ID_BORDE_EXPLORA, carbon, anchoFino(EXTRA_BORDE), fino)
        val bordeProbable = borde(ID_BORDE_PROBABLE, carbon, anchoFino(EXTRA_BORDE), esTipo(TipoLinea.PROBABLE))
        bordeProbable.setProperties(PropertyFactory.lineOpacity(OPACIDAD_BORDE_PROBABLE * OPACIDAD_BORDE))
        val bordeCandidata = borde(ID_BORDE_CANDIDATA, carbon, anchoGrueso(EXTRA_BORDE), esTipo(TipoLinea.CANDIDATA))
        val bordeElegida = borde(ID_BORDE_ELEGIDA, carbon, anchoGrueso(EXTRA_BORDE), esTipo(TipoLinea.ELEGIDA))
        val tenue = lineaExplora(ID_EXPLORA_TENUE)
        val frente = lineaExplora(ID_EXPLORA_FRENTE)
        val probable = lineaProbable()
        val candidata = lineaGruesa(ID_LINEA_CANDIDATA, TipoLinea.CANDIDATA)
        val elegida = lineaGruesa(ID_LINEA_ELEGIDA, TipoLinea.ELEGIDA)
        val etiquetas = estilo.layers.firstOrNull { it is SymbolLayer }?.id
        listOf(bordeExplora, bordeProbable, tenue, frente, probable, bordeCandidata, candidata, bordeElegida, elegida)
            .forEach { if (etiquetas != null) estilo.addLayerBelow(it, etiquetas) else estilo.addLayer(it) }
        capas =
            Capas(
                bordeExplora,
                tenue,
                frente,
                Par(bordeCandidata, candidata),
                Par(bordeElegida, elegida),
                probable,
            )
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
        estiloActual = estilo
        val efectiva = if (visible) entrada else EntradaExploracion.VACIA
        val ahora = SystemClock.uptimeMillis()
        tiempo.entrar(efectiva, ahora)
        enviarGeometria(efectiva)
        rutaOculta = efectiva.ocultarRuta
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

    /** Manda la geometría solo si cambió (una vez por entrada, no por fotograma). */
    private fun enviarGeometria(entrada: EntradaExploracion) {
        val nueva = Geometria(entrada.segmentos, entrada.candidatas, entrada.elegida, entrada.caminoProbable)
        if (nueva == geometriaEnviada) return
        geometriaEnviada = nueva
        aplicado = null
        fuente?.setGeoJson(exploracionGeoJson(entrada))
    }

    private fun pintar(ahoraMs: Long) {
        val inicioNs = System.nanoTime()
        val f = tiempo.fotograma(ahoraMs)
        aplicarFotograma(f)
        aplicarRutaOculta()
        if (f.pulsando) capas?.probable?.setProperties(PropertyFactory.lineOpacity(opacidadPulso(ahoraMs)))
        if (f.animando) {
            medida.anotar(System.nanoTime() - inicioNs)
        } else {
            medida.volcar()
        }
        gestionarTictac(f.animando, f.pulsando)
    }

    /** Solo manda a MapLibre lo que cambió respecto al fotograma anterior. */
    private fun aplicarFotograma(f: Fotograma) {
        val c = capas ?: return
        val antes = aplicado
        if (antes == f) return
        if (antes == null || antes.reveladas != f.reveladas || antes.desdeFrente != f.desdeFrente) {
            c.tenue.setFilter(filtroExploracion(f.desdeFrente, 0))
            c.frente.setFilter(filtroExploracion(f.reveladas, f.desdeFrente))
            c.bordeExplora.setFilter(filtroExploracion(f.reveladas, 0))
        }
        if (antes == null || antes.opacidadExploracion != f.opacidadExploracion) {
            c.tenue.setProperties(PropertyFactory.lineOpacity(OPACIDAD_TENUE * f.opacidadExploracion))
            c.frente.setProperties(PropertyFactory.lineOpacity(OPACIDAD_FRENTE * f.opacidadExploracion))
            c.bordeExplora.setProperties(
                PropertyFactory.lineOpacity(OPACIDAD_BORDE * OPACIDAD_TENUE * f.opacidadExploracion),
            )
        }
        if (antes == null || antes.candidatasVisibles != f.candidatasVisibles) {
            val filtro = filtroCandidatas(f.candidatasVisibles)
            c.candidata.linea.setFilter(filtro)
            c.candidata.borde.setFilter(filtro)
        }
        if (antes == null || antes.opacidadCandidatas != f.opacidadCandidatas) {
            c.candidata.linea.setProperties(PropertyFactory.lineOpacity(f.opacidadCandidatas))
            c.candidata.borde.setProperties(PropertyFactory.lineOpacity(OPACIDAD_BORDE * f.opacidadCandidatas))
        }
        if (antes == null || antes.opacidadElegida != f.opacidadElegida) {
            c.elegida.linea.setProperties(PropertyFactory.lineOpacity(f.opacidadElegida))
            c.elegida.borde.setProperties(PropertyFactory.lineOpacity(OPACIDAD_BORDE * f.opacidadElegida))
        }
        aplicado = f
    }

    /** Oculta o muestra la línea de la ruta de verdad; si aún no existe (estilo recién cargado) se reintenta. */
    private fun aplicarRutaOculta() {
        if (rutaOcultaAplicada != rutaOculta) {
            val linea = estiloActual?.getLayer(ID_LINEA_RUTA)
            val borde = estiloActual?.getLayer(ID_BORDE_RUTA)
            if (linea != null && borde != null) {
                val visibilidad = PropertyFactory.visibility(if (rutaOculta) Property.NONE else Property.VISIBLE)
                linea.setProperties(visibilidad)
                borde.setProperties(visibilidad)
                rutaOcultaAplicada = rutaOculta
            }
        }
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

    /** Segmentos de exploración con `orden` en [desde] hasta [hasta] (sin incluir). */
    private fun filtroExploracion(
        hasta: Int,
        desde: Int,
    ): Expression =
        Expression.all(
            esTipo(TipoLinea.EXPLORA),
            Expression.gte(Expression.get(PROPIEDAD_ORDEN_LINEA), Expression.literal(desde)),
            Expression.lt(Expression.get(PROPIEDAD_ORDEN_LINEA), Expression.literal(hasta)),
        )

    /** Las [visibles] primeras candidatas (por `idx`). */
    private fun filtroCandidatas(visibles: Int): Expression =
        Expression.all(
            esTipo(TipoLinea.CANDIDATA),
            Expression.lt(Expression.get(PROPIEDAD_INDICE_LINEA), Expression.literal(visibles)),
        )

    /** Contorno carbón (más ancho y tenue): lectura sobre mapa claro y satélite. La opacidad la pone cada fotograma. */
    private fun borde(
        id: String,
        color: Int,
        ancho: Expression,
        filtro: Expression,
    ): LineLayer =
        LineLayer(id, ID_FUENTE)
            .withProperties(
                PropertyFactory.lineColor(color),
                PropertyFactory.lineOpacity(0f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineWidth(ancho),
            ).withFilter(filtro)

    private fun lineaExplora(id: String): LineLayer =
        LineLayer(id, ID_FUENTE)
            .withProperties(
                PropertyFactory.lineColor(COLOR_EXPLORA),
                PropertyFactory.lineOpacity(0f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineWidth(anchoFino(0f)),
            ).withFilter(esTipo(TipoLinea.EXPLORA))

    private fun lineaProbable(): LineLayer =
        LineLayer(ID_LINEA_PROBABLE, ID_FUENTE)
            .withProperties(
                PropertyFactory.lineColor(COLOR_EXPLORA),
                PropertyFactory.lineOpacity(PULSO_MIN),
                PropertyFactory.lineDasharray(GUIONES_PROBABLE),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineWidth(anchoFino(0f)),
            ).withFilter(esTipo(TipoLinea.PROBABLE))

    /** Línea gruesa de las candidatas o de la elegida; el color sale de la propiedad del feature. */
    private fun lineaGruesa(
        id: String,
        tipo: TipoLinea,
    ): LineLayer =
        LineLayer(id, ID_FUENTE)
            .withProperties(
                PropertyFactory.lineColor(Expression.toColor(Expression.get(PROPIEDAD_COLOR_LINEA))),
                PropertyFactory.lineOpacity(0f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineWidth(anchoGrueso(0f)),
            ).withFilter(esTipo(tipo))
}

private const val MIL = 1_000L
