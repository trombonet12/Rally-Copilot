package app.trombito.rallycopilot.data.repeticion.render

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.notas.AlturasRuta
import app.trombito.rallycopilot.motor.repeticion.GuionRepeticion
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.LectorVias
import app.trombito.rallycopilot.motor.vias.LectorViasNotas
import app.trombito.rallycopilot.motor.vias.Via
import java.io.File
import java.util.zip.GZIPInputStream
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt

/** Tipo de tramo de la cinta: calzada normal, puente o túnel (discontinuo en el vídeo). */
internal object TipoCinta {
    const val NORMAL = 0f
    const val PUENTE = 1f
    const val TUNEL = 2f
}

/**
 * Perfil de la ruta según las vías de OSM: una altura (m, reales) y un tipo cada [PASO_M] metros a lo largo de la
 * polilínea original (la misma rejilla de [AlturasRuta]). Las alturas salen del perfil `P` de `vias-notas` (con los
 * puentes y túneles interpolados entre sus extremos) y el tipo, de las etiquetas `bridge` y `tunnel` de la vía.
 */
class PerfilRutaVia(
    val alturasM: List<Double>,
    val tipos: FloatArray,
) {
    fun alturaEn(s: Double): Double? =
        alturasM.getOrNull((s / PASO_M).roundToInt().coerceIn(0, (alturasM.size - 1).coerceAtLeast(0)))

    fun tipoEn(s: Double): Float =
        if (tipos.isEmpty()) TipoCinta.NORMAL else tipos[(s / PASO_M).roundToInt().coerceIn(0, tipos.lastIndex)]

    companion object {
        const val PASO_M = AlturasRuta.PASO_M
        private const val RADIO_VIA_M = AlturasRuta.RADIO_VIA_M
        private const val GRADOS_VUELTA = 360.0
        private const val METROS_POR_GRADO = 111_320.0

        /** Lee `vias-<región>.tsv.gz` y `vias-notas-<región>.tsv.gz` de [carpetaMapa]; `null` si faltan o no sirven. */
        fun cargar(
            carpetaMapa: File,
            ruta: List<PuntoGeo>,
            region: String = "mallorca",
        ): PerfilRutaVia? {
            val vias = File(carpetaMapa, "vias-$region.tsv.gz")
            val notas = File(carpetaMapa, "vias-notas-$region.tsv.gz")
            if (!vias.isFile || !notas.isFile || ruta.size < 2) return null
            return try {
                cargarDeLaZona(vias, notas, ruta)
            } catch (_: java.io.IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        /**
         * En streaming y solo lo que toca la ruta: leer toda la región (vías y perfiles) agotaba el montón de 192 MB.
         * `null` si ninguna vía pasa cerca de la ruta.
         */
        private fun cargarDeLaZona(
            vias: File,
            notas: File,
            ruta: List<PuntoGeo>,
        ): PerfilRutaVia? {
            val zona = ZonaRuta(ruta)
            val cercanas = ArrayList<Via>()
            GZIPInputStream(vias.inputStream().buffered()).bufferedReader().use { lector ->
                LectorVias.recorrer(lector.lineSequence()) { _, via -> if (zona.toca(via)) cercanas.add(via) }
            }
            val ids = cercanas.mapTo(HashSet()) { it.id }
            val perfiles =
                if (cercanas.isEmpty()) {
                    emptyMap()
                } else {
                    GZIPInputStream(notas.inputStream().buffered()).bufferedReader().use {
                        LectorViasNotas.leerPerfiles(it.lineSequence(), ids)
                    }
                }
            return if (cercanas.isEmpty()) null else calcular(IndiceVias(cercanas), perfiles, ruta)
        }

        internal fun calcular(
            indice: IndiceVias,
            perfiles: Map<Long, app.trombito.rallycopilot.motor.vias.PerfilVia>,
            ruta: List<PuntoGeo>,
        ): PerfilRutaVia? {
            val alturas = AlturasRuta.calcular(ruta, indice, perfiles)
            if (alturas.isEmpty()) return null
            val muestras = muestrear(ruta)
            val tipos =
                FloatArray(alturas.size) { k ->
                    val m = muestras.getOrNull(k) ?: return@FloatArray TipoCinta.NORMAL
                    val via = indice.cercana(m.first, m.second, RADIO_VIA_M)?.via
                    when {
                        via == null -> TipoCinta.NORMAL
                        via.nivel < 0 && via.tunnel != null -> TipoCinta.TUNEL
                        via.nivel > 0 && via.bridge != null && via.bridge != "no" -> TipoCinta.PUENTE
                        else -> TipoCinta.NORMAL
                    }
                }
            return PerfilRutaVia(alturas, tipos)
        }

        /** Punto y rumbo cada [PASO_M] metros a lo largo de la polilínea (el último puede quedar a menos). */
        private fun muestrear(ruta: List<PuntoGeo>): List<Pair<PuntoGeo, Double>> {
            val salida = ArrayList<Pair<PuntoGeo, Double>>()
            var siguiente = 0.0
            var acumulado = 0.0
            for (i in 0 until ruta.size - 1) {
                val a = ruta[i]
                val b = ruta[i + 1]
                val largo = a.distanciaA(b)
                val rumbo = rumbo(a, b)
                while (siguiente <= acumulado + largo && largo > 0.0) {
                    val t = (siguiente - acumulado) / largo
                    salida += PuntoGeo(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t) to rumbo
                    siguiente += PASO_M
                }
                acumulado += largo
            }
            return salida
        }

        private fun rumbo(
            a: PuntoGeo,
            b: PuntoGeo,
        ): Double {
            val dy = (b.lat - a.lat) * METROS_POR_GRADO
            val dx = (b.lon - a.lon) * METROS_POR_GRADO * cos(Math.toRadians(a.lat))
            return (Math.toDegrees(atan2(dx, dy)) + GRADOS_VUELTA) % GRADOS_VUELTA
        }
    }
}

/** La ruta del guion lista para pintar: posiciones locales, distancia de arco, velocidad y tipo de calzada. */
@Suppress("LongParameterList")
internal class RutaVisual(
    val x: DoubleArray,
    val y: DoubleArray,
    val z: DoubleArray,
    val s: DoubleArray,
    val velocidadMs: FloatArray,
    val tipo: FloatArray,
    val velMinMs: Float,
    val velMaxMs: Float,
) {
    val n: Int get() = x.size

    companion object {
        private const val ELEVACION_CINTA_M = 1.5
        private const val PERCENTIL_BAJO = 0.05
        private const val PERCENTIL_ALTO = 0.95
        private const val VEL_MIN_RANGO = 8f

        /**
         * Pasa [guion] a ruta visual. Con [perfil], en puentes y túneles la cinta sigue la altura de la vía (`× exag`):
         * en los puentes nunca baja del terreno y en los túneles queda bajo la montaña (se pinta discontinua).
         */
        private fun ajustarAlPerfil(
            i: Int,
            distanciaM: Double,
            perfil: PerfilRutaVia,
            exageracion: Double,
            z: DoubleArray,
            tipo: FloatArray,
        ) {
            val t = perfil.tipoEn(distanciaM)
            val h = perfil.alturaEn(distanciaM)
            if (t == TipoCinta.NORMAL || h == null) return
            val zVia = h * exageracion + ELEVACION_CINTA_M
            z[i] = if (t == TipoCinta.PUENTE) maxOf(z[i], zVia) else zVia
            tipo[i] = t
        }

        fun de(
            guion: GuionRepeticion,
            exageracion: Double,
            perfil: PerfilRutaVia?,
        ): RutaVisual {
            val r = guion.ruta
            val n = r.size
            val z = DoubleArray(n) { r[it].z }
            val tipo = FloatArray(n)
            if (perfil != null) for (i in 0 until n) ajustarAlPerfil(i, r[i].distanciaM, perfil, exageracion, z, tipo)
            val vel = FloatArray(n) { r[it].velocidadMs.toFloat() }
            val orden = vel.sortedArray()
            val vMin = orden[((n - 1) * PERCENTIL_BAJO).toInt()]
            val vMax = maxOf(orden[((n - 1) * PERCENTIL_ALTO).toInt()], vMin + VEL_MIN_RANGO)
            return RutaVisual(
                DoubleArray(n) { r[it].x },
                DoubleArray(n) { r[it].y },
                z,
                DoubleArray(n) { r[it].distanciaM },
                vel,
                tipo,
                vMin,
                vMax,
            )
        }
    }
}

/** Arcos de salida y meta de los tramos cronometrados sobre la ruta del guion. */
internal object HitosTramo {
    fun de(
        ruta: RutaVisual,
        guion: GuionRepeticion,
        tramos: List<app.trombito.rallycopilot.motor.repeticion.TramoViaje>,
    ): List<Hito> {
        val tiempos = guion.ruta.map { it.tiempoMs }
        val hitos = ArrayList<Hito>()
        for (t in tramos) {
            for ((ms, meta) in listOf(t.desdeMs to false, t.hastaMs to true)) {
                val i = tiempos.indexOfFirst { it >= ms }
                if (i < 0 || (i == 0 && ms < tiempos.first())) continue
                val a = maxOf(i - 1, 0)
                val b = minOf(i + 1, ruta.n - 1)
                val rumbo = (Math.toDegrees(atan2(ruta.x[b] - ruta.x[a], ruta.y[b] - ruta.y[a])) + 360.0) % 360.0
                hitos += Hito(ruta.x[i], ruta.y[i], ruta.z[i] - 1.5, rumbo, meta)
            }
        }
        return hitos
    }
}
