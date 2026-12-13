package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import app.trombito.rallycopilot.motor.region.Region as RegionMotor

/**
 * Un trozo de una ruta entre regiones que se calcula con las teselas de una sola región. [entrada] es donde el trozo
 * empieza (null en el primero: empieza en el origen real) con el [rumboEntradaGrados] del camino ahí, y [salida] donde
 * acaba (null en el último: acaba en el destino real).
 */
internal data class TramoRegional(
    val region: RegionMotor,
    val entrada: PuntoGeo?,
    val rumboEntradaGrados: Double?,
    val salida: PuntoGeo?,
)

/**
 * Parte una ruta que cruza de una región a otra en trozos de una sola región, usando el camino de la red principal
 * (pack base `es-base`, que cubre toda España) para saber por dónde cruza cada frontera. Cada región enruta con su
 * propio tar y solo uno se mantiene abierto (Valhalla 3.9.1 no admite dos `tile_extract`): los puntos de cruce están
 * sobre una carretera principal, que aparece en las teselas de las dos regiones, y cada trozo termina (o empieza) en
 * uno de ellos. Sin Android.
 */
@Suppress("TooManyFunctions") // un paso del cruce por función (relleno, tramos, puntos de corte y unión)
internal object CruceDeRegiones {
    /** Separación a la que se rellena el camino para hallar el último punto de una región y el primero de la otra. */
    const val PASO_M = 50.0

    /** Un trozo de camino de menos metros que esto no cuenta como pasar por una región (ruido del contorno). */
    const val TRAMO_MINIMO_M = 200.0

    /** Lo que se mira hacia delante para el rumbo con el que sale el trozo siguiente. */
    private const val ADELANTE_RUMBO_M = 200.0
    private const val GRADOS = 360.0

    private class Racha(
        var region: RegionMotor,
        val primero: Int,
        val ultimo: Int,
        val virtual: Boolean = false,
    ) {
        val puntos: Int get() = ultimo - primero + 1
    }

    /**
     * Los trozos de la ruta cuyo camino por la red principal es [camino], del origen (en [regionOrigen]) al destino (en
     * [regionDestino]), con las regiones de [catalogo]. El primero es de [regionOrigen] y el último de [regionDestino];
     * entre medias, las regiones por las que pasa el camino, en orden.
     */
    fun dividir(
        camino: List<PuntoGeo>,
        regionOrigen: RegionMotor,
        regionDestino: RegionMotor,
        catalogo: List<RegionMotor>,
    ): List<TramoRegional> {
        val denso = densificar(camino)
        val rachas = absorberRuido(rachas(denso, etiquetar(denso, regionOrigen, catalogo)), regionOrigen, regionDestino)
        val secuencia = completar(rachas, regionOrigen, regionDestino, denso.lastIndex)
        return secuencia.mapIndexed { j, racha ->
            val previa = secuencia.getOrNull(j - 1)
            val siguiente = secuencia.getOrNull(j + 1)
            val entradaIndice = previa?.let { indiceDeEntrada(it, racha) }
            TramoRegional(
                region = racha.region,
                entrada = entradaIndice?.let(denso::get),
                rumboEntradaGrados = entradaIndice?.let { rumboDesde(denso, it) },
                salida = siguiente?.let { denso[indiceDeSalida(racha, it)] },
            )
        }
    }

    /** [puntos] con un punto cada [PASO_M] metros como máximo, interpolando entre los consecutivos. */
    fun densificar(puntos: List<PuntoGeo>): List<PuntoGeo> {
        if (puntos.size < 2) return puntos
        val resultado = ArrayList<PuntoGeo>(puntos.size)
        resultado += puntos.first()
        for (i in 1 until puntos.size) {
            val a = puntos[i - 1]
            val b = puntos[i]
            val trozos = ceil(a.distanciaA(b) / PASO_M).toInt().coerceAtLeast(1)
            for (k in 1 until trozos) {
                val f = k.toDouble() / trozos
                resultado += PuntoGeo(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f)
            }
            resultado += b
        }
        return resultado
    }

    /** La región de cada punto; el que no cae en ninguna hereda la del anterior (y los primeros, la del siguiente). */
    private fun etiquetar(
        denso: List<PuntoGeo>,
        regionOrigen: RegionMotor,
        catalogo: List<RegionMotor>,
    ): List<RegionMotor> {
        val crudas = arrayOfNulls<RegionMotor>(denso.size)
        var previa: RegionMotor? = null
        for ((i, p) in denso.withIndex()) {
            val region = previa?.takeIf { it.contiene(p) } ?: catalogo.firstOrNull { it.contiene(p) }
            crudas[i] = region
            if (region != null) previa = region
        }
        val primera = crudas.firstOrNull { it != null } ?: regionOrigen
        var ultima = primera
        return crudas.map { region ->
            (region ?: ultima).also { ultima = it }
        }
    }

    private fun rachas(
        denso: List<PuntoGeo>,
        etiquetas: List<RegionMotor>,
    ): MutableList<Racha> {
        val resultado = ArrayList<Racha>()
        var inicio = 0
        for (i in 1..denso.size) {
            if (i == denso.size || etiquetas[i].id != etiquetas[inicio].id) {
                resultado += Racha(etiquetas[inicio], inicio, i - 1)
                inicio = i
            }
        }
        return resultado
    }

    /**
     * Un trozo de menos de [TRAMO_MINIMO_M] (el camino roza una frontera) pasa a la región del trozo anterior, o a la
     * del siguiente si es el primero. La primera racha que ya es del origen y la última que ya es del destino se
     * respetan aunque sean cortas.
     */
    private fun absorberRuido(
        entrada: MutableList<Racha>,
        regionOrigen: RegionMotor,
        regionDestino: RegionMotor,
    ): List<Racha> {
        var rachas: List<Racha> = entrada
        while (true) {
            val ruido =
                rachas.indices.firstOrNull { j ->
                    val r = rachas[j]
                    val protegida =
                        (j == 0 && r.region.id == regionOrigen.id) ||
                            (j == rachas.lastIndex && r.region.id == regionDestino.id)
                    rachas.size > 1 && !protegida && r.puntos * PASO_M < TRAMO_MINIMO_M
                } ?: return rachas
            val vecina = if (ruido > 0) rachas[ruido - 1] else rachas[ruido + 1]
            rachas[ruido].region = vecina.region
            rachas = fundir(rachas)
        }
    }

    private fun fundir(rachas: List<Racha>): List<Racha> {
        val resultado = ArrayList<Racha>()
        for (r in rachas) {
            val anterior = resultado.lastOrNull()
            if (anterior != null && anterior.region.id == r.region.id) {
                resultado[resultado.lastIndex] = Racha(anterior.region, anterior.primero, r.ultimo)
            } else {
                resultado += r
            }
        }
        return resultado
    }

    /** Añade una racha virtual al principio o al final si el camino no empieza en el origen ni acaba en el destino. */
    private fun completar(
        rachas: List<Racha>,
        regionOrigen: RegionMotor,
        regionDestino: RegionMotor,
        ultimoIndice: Int,
    ): List<Racha> {
        val resultado = ArrayList<Racha>(rachas)
        if (resultado.first().region.id != regionOrigen.id) {
            resultado.add(0, Racha(regionOrigen, 0, -1, virtual = true))
        }
        if (resultado.last().region.id != regionDestino.id) {
            resultado += Racha(regionDestino, ultimoIndice + 1, ultimoIndice, virtual = true)
        }
        return resultado
    }

    /** Dónde empieza [siguiente] viniendo de [previa]: su primer punto, o el último de [previa] si es virtual. */
    private fun indiceDeEntrada(
        previa: Racha,
        siguiente: Racha,
    ): Int = if (siguiente.virtual) previa.ultimo else siguiente.primero

    /** Dónde acaba [racha] antes de pasar a [siguiente]: su último punto, o el primero de [siguiente] si es virtual. */
    private fun indiceDeSalida(
        racha: Racha,
        siguiente: Racha,
    ): Int = if (racha.virtual) siguiente.primero else racha.ultimo

    /** Rumbo del camino en el punto [indice], mirando unos [ADELANTE_RUMBO_M] metros hacia delante; null al final. */
    private fun rumboDesde(
        denso: List<PuntoGeo>,
        indice: Int,
    ): Double? {
        if (indice >= denso.lastIndex) return null
        val hasta = (indice + (ADELANTE_RUMBO_M / PASO_M).toInt()).coerceAtMost(denso.lastIndex)
        return rumbo(denso[indice], denso[hasta])
    }

    private fun rumbo(
        a: PuntoGeo,
        b: PuntoGeo,
    ): Double {
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + GRADOS) % GRADOS
    }
}
