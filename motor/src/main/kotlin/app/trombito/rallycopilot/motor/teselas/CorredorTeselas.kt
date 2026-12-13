package app.trombito.rallycopilot.motor.teselas

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.precarga.Tesela
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Forma de la zona de un [NivelCorredor]. */
enum class FormaNivel {
    /** Teselas a [NivelCorredor.radioM] metros o menos de la polilínea. */
    CORREDOR,

    /** Teselas del recuadro que envuelve la ruta, ensanchado [NivelCorredor.radioM] metros por cada lado. */
    RECUADRO,
}

/**
 * Un nivel de la pirámide de un corredor: las teselas del [zoom] a menos de [radioM] metros de la ruta (o de su
 * recuadro, según [forma]). [bytesPorTesela] es la estimación del peso medio de una tesela de ese nivel (para
 * «Faltan N MB»).
 */
data class NivelCorredor(
    val zoom: Int,
    val radioM: Double,
    val bytesPorTesela: Long,
    val forma: FormaNivel = FormaNivel.CORREDOR,
) {
    init {
        require(zoom in 0..IdTesela.ZOOM_MAX) { "Zoom fuera de rango: $zoom" }
        require(radioM >= 0.0) { "Radio negativo: $radioM" }
        require(bytesPorTesela >= 0) { "Bytes por tesela negativos: $bytesPorTesela" }
    }
}

/** Teselas necesarias para un corredor y su peso estimado. */
class SeleccionCorredor(
    val teselas: Set<Tesela>,
    private val bytesPorZoom: Map<Int, Long>,
) {
    /** Número de teselas por zoom. */
    val teselasPorZoom: Map<Int, Int> = teselas.groupingBy { it.z }.eachCount()

    /** Peso total estimado en bytes. */
    val bytesEstimados: Long = teselasPorZoom.entries.sumOf { (z, n) -> n * (bytesPorZoom[z] ?: 0L) }

    /** Lo que falta por descargar: la misma selección sin las teselas para las que [tiene] da `true`. */
    fun faltantes(tiene: (Tesela) -> Boolean): SeleccionCorredor =
        SeleccionCorredor(teselas.filterNot(tiene).toSet(), bytesPorZoom)
}

/**
 * Selección de las teselas que cubren el corredor de una ruta, nivel a nivel (zoom bajo con zona ancha para el fondo
 * y el horizonte, zoom alto con radio estrecho para lo cercano). En un nivel [FormaNivel.CORREDOR] una tesela entra si
 * su cuadrado queda a [NivelCorredor.radioM] metros o menos de algún punto de la polilínea (distancia exacta en el
 * plano de teselas, que en Mercator es conforme y se escala por la latitud de cada tramo).
 */
object CorredorTeselas {
    /**
     * Pirámide a medida de la repetición 3D (docs/investigacion/repeticion-3d.md § 3.3): z12 del recuadro de la ruta
     * (con 10 km de margen), z14 a ±10 km, z16 a ±2 km y z18 a ±400 m. Los pesos medios son estimaciones calibradas con
     * las cifras del documento (z18 de 36 km ≈ 35 MB, pirámide completa ≈ 50–70 MB): `VERIFICAR` midiendo.
     */
    val NIVELES_REPETICION: List<NivelCorredor> =
        listOf(
            NivelCorredor(zoom = 12, radioM = 10_000.0, bytesPorTesela = 20_000, forma = FormaNivel.RECUADRO),
            NivelCorredor(zoom = 14, radioM = 10_000.0, bytesPorTesela = 25_000),
            NivelCorredor(zoom = 16, radioM = 2_000.0, bytesPorTesela = 25_000),
            NivelCorredor(zoom = 18, radioM = 400.0, bytesPorTesela = 17_000),
        )

    /** Radio (m) de los círculos de z19 alrededor de los momentos destacados del vídeo. */
    const val RADIO_DESTACADO_M = 300.0

    /** Nivel de los círculos de los momentos destacados: z19 a [RADIO_DESTACADO_M] de cada punto. */
    val NIVEL_DESTACADOS = NivelCorredor(zoom = 19, radioM = RADIO_DESTACADO_M, bytesPorTesela = 30_000)

    /**
     * Teselas z19 a [RADIO_DESTACADO_M] metros o menos de cada uno de los [puntos] (los momentos destacados del
     * vídeo): el satélite más nítido solo donde la cámara se acerca. Vacía sin puntos.
     */
    fun seleccionarDestacados(puntos: List<PuntoGeo>): SeleccionCorredor {
        val teselas = LinkedHashSet<Tesela>()
        for (p in puntos) teselas += teselasDelNivel(listOf(p), NIVEL_DESTACADOS)
        return SeleccionCorredor(teselas, mapOf(NIVEL_DESTACADOS.zoom to NIVEL_DESTACADOS.bytesPorTesela))
    }

    /** Longitud máxima de un tramo, en lados de tesela, antes de subdividirlo (acota el recuadro de búsqueda). */
    private const val TRAMO_MAX_TESELAS = 4.0

    fun seleccionar(
        ruta: List<PuntoGeo>,
        niveles: List<NivelCorredor> = NIVELES_REPETICION,
    ): SeleccionCorredor {
        val teselas = LinkedHashSet<Tesela>()
        if (ruta.isNotEmpty()) niveles.forEach { teselas += teselasDelNivel(ruta, it) }
        return SeleccionCorredor(teselas, niveles.associate { it.zoom to it.bytesPorTesela })
    }

    private fun teselasDelNivel(
        ruta: List<PuntoGeo>,
        nivel: NivelCorredor,
    ): Set<Tesela> {
        val z = nivel.zoom
        val xs = ruta.map { MercatorTeselas.x(it.lon, z) }
        val ys = ruta.map { MercatorTeselas.y(it.lat, z) }
        val resultado = HashSet<Tesela>()
        if (nivel.forma == FormaNivel.RECUADRO) {
            val latMedia = (ruta.minOf { it.lat } + ruta.maxOf { it.lat }) / 2
            val caja = Segmento(xs.min(), ys.min(), xs.max(), ys.max())
            anadirCaja(resultado, z, caja, radioEnTeselas(latMedia, nivel))
            return resultado
        }
        if (ruta.size == 1) {
            anadirTramo(resultado, z, Segmento(xs[0], ys[0], xs[0], ys[0]), radioEnTeselas(ruta[0].lat, nivel))
        }
        for (i in 0 until ruta.size - 1) {
            val radio = radioEnTeselas((ruta[i].lat + ruta[i + 1].lat) / 2, nivel)
            val partes = max(1, ceil(hypot(xs[i + 1] - xs[i], ys[i + 1] - ys[i]) / TRAMO_MAX_TESELAS).toInt())
            for (k in 0 until partes) {
                val t0 = k.toDouble() / partes
                val t1 = (k + 1).toDouble() / partes
                val tramo =
                    Segmento(
                        xs[i] + (xs[i + 1] - xs[i]) * t0,
                        ys[i] + (ys[i + 1] - ys[i]) * t0,
                        xs[i] + (xs[i + 1] - xs[i]) * t1,
                        ys[i] + (ys[i + 1] - ys[i]) * t1,
                    )
                anadirTramo(resultado, z, tramo, radio)
            }
        }
        return resultado
    }

    private fun radioEnTeselas(
        lat: Double,
        nivel: NivelCorredor,
    ): Double = nivel.radioM / MercatorTeselas.ladoTeselaM(lat, nivel.zoom)

    /** Índice de tesela de una coordenada fraccionaria, recortado al rango del zoom [z]. */
    private fun indice(
        fraccion: Double,
        z: Int,
    ): Int = floor(fraccion).toLong().coerceIn(0L, (1L shl z) - 1).toInt()

    /** Añade todas las teselas del zoom [z] que cubre [caja] ensanchada [margen] teselas. */
    private fun anadirCaja(
        destino: MutableSet<Tesela>,
        z: Int,
        caja: Segmento,
        margen: Double,
    ) {
        for (ty in indice(caja.ay - margen, z)..indice(caja.by + margen, z)) {
            for (tx in indice(caja.ax - margen, z)..indice(caja.bx + margen, z)) destino += Tesela(z, tx, ty)
        }
    }

    /** Añade todas las teselas del zoom [z] a [radio] teselas o menos del [segmento]. */
    private fun anadirTramo(
        destino: MutableSet<Tesela>,
        z: Int,
        segmento: Segmento,
        radio: Double,
    ) {
        val x0 = indice(min(segmento.ax, segmento.bx) - radio, z)
        val x1 = indice(max(segmento.ax, segmento.bx) + radio, z)
        val y0 = indice(min(segmento.ay, segmento.by) - radio, z)
        val y1 = indice(max(segmento.ay, segmento.by) + radio, z)
        for (ty in y0..y1) {
            for (tx in x0..x1) {
                val tesela = Tesela(z, tx, ty)
                if (tesela !in destino && segmento.distanciaACuadrado(tx.toDouble(), ty.toDouble()) <= radio) {
                    destino += tesela
                }
            }
        }
    }

    /** Segmento AB en coordenadas fraccionarias de tesela. */
    private class Segmento(
        val ax: Double,
        val ay: Double,
        val bx: Double,
        val by: Double,
    ) {
        /** Distancia mínima al cuadrado unidad con esquina superior izquierda en ([cx], [cy]); 0 si lo toca. */
        fun distanciaACuadrado(
            cx: Double,
            cy: Double,
        ): Double {
            val dentro = dentro(ax, ay, cx, cy) || dentro(bx, by, cx, cy)
            return if (dentro) {
                0.0
            } else {
                listOf(
                    Segmento(cx, cy, cx + 1, cy),
                    Segmento(cx + 1, cy, cx + 1, cy + 1),
                    Segmento(cx + 1, cy + 1, cx, cy + 1),
                    Segmento(cx, cy + 1, cx, cy),
                ).minOf { distanciaA(it) }
            }
        }

        /** Distancia mínima entre este segmento y [otro] (0 si se cortan). */
        fun distanciaA(otro: Segmento): Double =
            if (corta(otro)) {
                0.0
            } else {
                minOf(
                    distanciaAPunto(otro.ax, otro.ay),
                    distanciaAPunto(otro.bx, otro.by),
                    otro.distanciaAPunto(ax, ay),
                    otro.distanciaAPunto(bx, by),
                )
            }

        private fun distanciaAPunto(
            px: Double,
            py: Double,
        ): Double {
            val dx = bx - ax
            val dy = by - ay
            val largo2 = dx * dx + dy * dy
            val t = if (largo2 == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / largo2).coerceIn(0.0, 1.0)
            return hypot(px - (ax + t * dx), py - (ay + t * dy))
        }

        /** Cruce propio: cada segmento deja a un lado y a otro los extremos del contrario. */
        private fun corta(otro: Segmento): Boolean =
            otro.lado(ax, ay) * otro.lado(bx, by) < 0 && lado(otro.ax, otro.ay) * lado(otro.bx, otro.by) < 0

        /** Producto vectorial de AB con A→P: su signo dice a qué lado de AB cae el punto. */
        private fun lado(
            px: Double,
            py: Double,
        ): Double = (bx - ax) * (py - ay) - (by - ay) * (px - ax)

        private fun dentro(
            px: Double,
            py: Double,
            cx: Double,
            cy: Double,
        ) = px >= cx && px <= cx + 1 && py >= cy && py <= cy + 1
    }
}
