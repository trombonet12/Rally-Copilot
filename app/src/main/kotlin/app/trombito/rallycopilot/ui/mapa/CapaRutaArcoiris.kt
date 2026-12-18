package app.trombito.rallycopilot.ui.mapa

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/*
 * Senda arcoíris (easter egg). Una pulsación larga SOBRE la línea roja de la ruta la vuelve un arcoíris animado cuyos
 * colores avanzan a lo largo de la ruta; otra pulsación larga sobre la ruta la devuelve al rojo. Fuera de la ruta, la
 * pulsación larga sigue siendo la tarjeta del punto.
 *
 * Cómo se pinta: una capa de línea más, encima de la roja y con su mismo ancho (el borde oscuro de debajo da contraste
 * sobre mapa claro, oscuro y satélite), con `line-gradient` sobre `line-progress` (la fuente de la ruta lleva
 * `lineMetrics`). Cada fotograma solo cambia esa propiedad de pintura —no los datos— y la fase del arcoíris avanza, así
 * que los colores recorren la ruta. El tictac es de 20 fps y solo existe mientras el arcoíris está activo.
 *
 * Enganches (los pone quien gestiona el mapa): una instancia por vista; llamar a [CapaRutaArcoiris.instalar] justo
 * después de `CapaRuta.instalar` (al cargar cada estilo), a [CapaRutaArcoiris.alCambiarRuta] cuando cambie la ruta, a
 * [CapaRutaArcoiris.alMantenerPulsado] al inicio del `OnMapLongClickListener` (si devuelve true, el gesto está
 * consumido y no se abre la tarjeta) y a [CapaRutaArcoiris.detener] / [CapaRutaArcoiris.reanudar] con el ciclo de vida.
 */

/** Largo de un ciclo de colores sobre la ruta, en metros (salvo en rutas largas: ver [MAX_CICLOS_ARCOIRIS]). */
internal const val PERIODO_ARCOIRIS_M = 250.0

/** Tope de ciclos sobre la ruta entera: el degradado del mapa tiene unas 256 muestras y cada ciclo necesita unas 20. */
internal const val MAX_CICLOS_ARCOIRIS = 12.0

/** Paradas del degradado por ciclo: con 12 hay un tono cada 30° y el degradado se ve continuo. */
internal const val PARADAS_POR_CICLO = 12

/** Cuántos ciclos de color pasan por cada punto de la ruta cada segundo. */
internal const val CICLOS_POR_SEGUNDO = 0.6

/** Tictac de la animación: 20 fps. */
internal const val INTERVALO_ARCOIRIS_MS = 50L

private const val ID_ARCOIRIS = "ruta-arcoiris"
private const val SATURACION_ARCOIRIS = 0.9f
private const val BRILLO_ARCOIRIS = 1f
private const val GRADOS_TONO = 360.0
private const val SECTORES_TONO = 6
private const val MAX_CANAL_ARCOIRIS = 255
private const val OPACO = 0xFF000000.toInt()

/**
 * Si el arcoíris está activo y su fase (0..1: qué parte del ciclo de color va). Lógica pura: sin reloj propio, quien
 * llama da el instante.
 */
internal class EstadoArcoiris {
    var activo: Boolean = false
        private set
    private var inicioMs = 0L

    /** Activa o apaga el arcoíris en [ahoraMs]; devuelve si queda activo. */
    fun alternar(ahoraMs: Long): Boolean {
        activo = !activo
        if (activo) inicioMs = ahoraMs
        return activo
    }

    fun apagar() {
        activo = false
    }

    /** La fase en [ahoraMs]: crece con el tiempo (los colores avanzan por la ruta) y vuelve a 0 cada ciclo. */
    fun fase(ahoraMs: Long): Double {
        if (!activo) return 0.0
        val ciclos = (ahoraMs - inicioMs).coerceAtLeast(0L) / MS_POR_S * CICLOS_POR_SEGUNDO
        return ciclos - floor(ciclos)
    }

    private companion object {
        const val MS_POR_S = 1_000.0
    }
}

/** Largo (m) de una línea: la suma de sus tramos. */
internal fun longitudDe(puntos: List<PuntoGeo>): Double = puntos.zipWithNext { a, b -> a.distanciaA(b) }.sum()

/**
 * Las paradas del degradado, como pares (progreso 0..1 a lo largo de la línea, color ARGB), para una línea de
 * [longitudM] metros cuyo comienzo está [recorridoM] metros más allá del inicio de la ruta entera y con la [fase] dada
 * (0..1). El tono depende de los metros desde el inicio de la ruta, así el dibujo queda fijo sobre el suelo aunque la
 * línea se acorte al avanzar (el ciclo sale del largo de la ruta entera, [totalM]), y al crecer la fase los colores
 * avanzan por la ruta. Los progresos son estrictamente
 * crecientes (lo que exige `interpolate`) y sobre una ruta larga el ciclo se alarga para no pasar de
 * [MAX_CICLOS_ARCOIRIS].
 */
internal fun paradasArcoiris(
    longitudM: Double,
    recorridoM: Double,
    fase: Double,
    totalM: Double = recorridoM + longitudM,
): List<Pair<Float, Int>> {
    val periodoM = max(PERIODO_ARCOIRIS_M, totalM / MAX_CICLOS_ARCOIRIS)
    val ciclos = if (longitudM > 0.0) minOf(longitudM / periodoM, MAX_CICLOS_ARCOIRIS) else 1.0
    val paradas = max(2, ceil(ciclos * PARADAS_POR_CICLO).toInt() + 1)
    val desfase = recorridoM / periodoM - fase
    return (0 until paradas).map { k ->
        val progreso = k.toDouble() / (paradas - 1)
        val vuelta = progreso * ciclos + desfase
        progreso.toFloat() to colorArcoiris((vuelta - floor(vuelta)) * GRADOS_TONO)
    }
}

/** El color ARGB opaco de un tono ([tonoGrados], 0..360) con la saturación y el brillo del arcoíris. */
internal fun colorArcoiris(tonoGrados: Double): Int {
    val tono = tonoGrados.mod(GRADOS_TONO) / (GRADOS_TONO / SECTORES_TONO)
    val sector = floor(tono).toInt()
    val f = (tono - sector).toFloat()
    val v = BRILLO_ARCOIRIS
    val p = v * (1f - SATURACION_ARCOIRIS)
    val q = v * (1f - SATURACION_ARCOIRIS * f)
    val t = v * (1f - SATURACION_ARCOIRIS * (1f - f))
    val (r, g, b) =
        when (sector % SECTORES_TONO) {
            0 -> Triple(v, t, p)
            1 -> Triple(q, v, p)
            2 -> Triple(p, v, t)
            3 -> Triple(p, q, v)
            4 -> Triple(t, p, v)
            else -> Triple(v, p, q)
        }
    return OPACO or (canal(r) shl 16) or (canal(g) shl 8) or canal(b)
}

private fun canal(valor: Float): Int = (valor * MAX_CANAL_ARCOIRIS + 0.5f).toInt().coerceIn(0, MAX_CANAL_ARCOIRIS)

/** El degradado (`line-gradient`) con las [paradas] dadas. */
@Suppress("SpreadOperator") // `interpolate` solo admite las paradas como vararg; se arma una vez por fotograma
internal fun degradadoArcoiris(paradas: List<Pair<Float, Int>>): Expression =
    Expression.interpolate(
        Expression.linear(),
        Expression.lineProgress(),
        *paradas.map { (progreso, color) -> Expression.stop(progreso, Expression.color(color)) }.toTypedArray(),
    )

private fun visibilidad(visible: Boolean) = PropertyFactory.visibility(if (visible) Property.VISIBLE else Property.NONE)

private fun capaArcoiris(visible: Boolean): LineLayer =
    LineLayer(ID_ARCOIRIS, ID_FUENTE_RUTA).withProperties(
        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        PropertyFactory.lineWidth(CapaRuta.anchoLinea(0f)),
        PropertyFactory.lineGradient(degradadoArcoiris(paradasArcoiris(0.0, 0.0, 0.0))),
        visibilidad(visible),
    )

/** Repite una [accion] cada [INTERVALO_ARCOIRIS_MS] mientras esté en marcha (hilo principal). */
private class Tictac(
    private val accion: () -> Unit,
    private val continuar: () -> Boolean,
) {
    private val manejador by lazy { Handler(Looper.getMainLooper()) }
    private var corriendo = false
    private val tarea =
        object : Runnable {
            override fun run() {
                corriendo = false
                accion()
                arrancar()
            }
        }

    /** Pone en marcha el tictac (si ya lo está o [continuar] dice que no, nada). */
    fun arrancar() {
        if (corriendo || !continuar()) return
        corriendo = true
        manejador.postDelayed(tarea, INTERVALO_ARCOIRIS_MS)
    }

    fun parar() {
        corriendo = false
        manejador.removeCallbacks(tarea)
    }
}

/**
 * La capa del arcoíris de una vista del mapa y su tictac (ver el comentario del archivo). Una instancia por vista; solo
 * se toca desde el hilo principal.
 */
internal class CapaRutaArcoiris(
    private val reloj: () -> Long = SystemClock::uptimeMillis,
) {
    private val estado = EstadoArcoiris()
    private var estilo: Style? = null
    private var ruta: RutaEnMapa? = null
    private var puntosMedidos: List<PuntoGeo>? = null
    private var longitudTotalM = 0.0
    private val tictac = Tictac(::pintar) { estado.activo && estilo != null }

    /** Si la senda arcoíris está activa. */
    val activo: Boolean get() = estado.activo

    /** Añade la capa sobre la línea roja del [estilo] recién cargado (tras `CapaRuta.instalar`); respeta el estado. */
    fun instalar(
        estilo: Style,
        ruta: RutaEnMapa?,
    ) {
        tictac.parar()
        this.estilo = estilo
        this.ruta = ruta
        estilo.addLayerAbove(capaArcoiris(estado.activo), ID_LINEA_RUTA)
        if (estado.activo) {
            pintar()
            tictac.arrancar()
        }
    }

    /**
     * La ruta ha cambiado (o ha avanzado el recorrido): el degradado se recalcula en el siguiente fotograma. Sin ruta
     * (o con menos de dos puntos) no hay nada que pintar y la senda arcoíris se apaga.
     */
    fun alCambiarRuta(ruta: RutaEnMapa?) {
        this.ruta = ruta
        if (estado.activo && (ruta?.puntos?.size ?: 0) < 2) alternar()
    }

    /**
     * Pulsación larga en ([x], [y]) píxeles. Si cae sobre la línea de la ruta alterna la senda arcoíris y devuelve true
     * (gesto consumido); si no, false y no hace nada (sigue la tarjeta del punto).
     */
    fun alMantenerPulsado(
        mapa: MapLibreMap,
        x: Float,
        y: Float,
        densidad: Float,
    ): Boolean {
        if (!CapaRuta.estaSobre(mapa, x, y, densidad)) return false
        alternar()
        return true
    }

    /** Alterna la senda arcoíris; devuelve si queda activa. */
    fun alternar(): Boolean {
        val activa = estado.alternar(reloj())
        capaViva()?.setProperties(visibilidad(activa))
        if (activa) {
            pintar()
            tictac.arrancar()
        } else {
            tictac.parar()
        }
        return activa
    }

    /** Para el tictac (vista parada o destruida) sin cambiar si está activa. */
    fun detener() = tictac.parar()

    /** Retoma el tictac si estaba activa (vista de nuevo en marcha). */
    fun reanudar() = tictac.arrancar()

    /** La capa en el estilo actual; null si no hay estilo, aún no está cargado (cambio de estilo) o no la tiene. */
    private fun capaViva(): LineLayer? = estilo?.takeIf { it.isFullyLoaded }?.getLayerAs(ID_ARCOIRIS)

    private fun pintar() {
        val capa = capaViva() ?: return
        val enMapa = ruta
        val recorridoM = enMapa?.recorridoM ?: 0.0
        val totalM = medir(enMapa)
        val restanteM = (totalM - recorridoM).coerceAtLeast(0.0)
        val paradas = paradasArcoiris(restanteM, recorridoM, estado.fase(reloj()), totalM)
        capa.setProperties(PropertyFactory.lineGradient(degradadoArcoiris(paradas)))
    }

    /** El largo de la ruta entera, medido solo cuando cambian sus puntos. */
    private fun medir(enMapa: RutaEnMapa?): Double {
        val puntos = enMapa?.puntos ?: return 0.0
        if (puntos !== puntosMedidos) {
            puntosMedidos = puntos
            longitudTotalM = longitudDe(puntos)
        }
        return longitudTotalM
    }
}
