package app.trombito.rallycopilot.motor.repeticion

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

private const val PUNTUACION_SALIDA = 5.0
private const val PUNTUACION_META = 6.0
private const val BONUS_RECORD = 3.0
private const val PUNTUACION_PICO_G = 4.0
private const val PESO_G = 6.0
private const val PUNTUACION_VELOCIDAD = 4.5
private const val PUNTUACION_CUMBRE = 3.5
private const val PUNTUACION_CURVA = 3.0
private const val PUNTUACION_CURVA_PROPIA = 2.0

/** Distancia máxima (m) entre un pico G y la ruta para que cuente como parte de ella. */
private const val DISTANCIA_PICO_MAX_M = 150.0

/** Desnivel mínimo (m) de la ruta para que tenga sentido una «cota máxima». */
private const val DESNIVEL_CUMBRE_MIN_M = 50.0
private const val GRADO_CURVA_CERRADA = 2
private const val GRADOS_CURVA_MIN = 70.0
private const val VENTANA_CURVA_MUESTRAS = 12
private const val ENTORNO_CURVA_MUESTRAS = 30
private const val SIGMA_VELOCIDAD_MUESTRAS = 3.0
private const val GRADOS_REFERENCIA_CURVA = 90.0

/** Segundos de vídeo entre dos destacados como mínimo, y segundos de vídeo por cada destacado como máximo. */
private const val SEPARACION_MIN_S = 6.0
private const val SEGUNDOS_POR_DESTACADO = 8.0
private const val SEPARACION_MIN_M = 300.0
private const val FACTOR_SEPARACION = 0.5
private const val MARGEN_EXTREMOS = 0.02

/** Un momento destacado candidato: dónde ([s], m de arco), cuánto vale y qué es. */
internal data class Candidato(
    val s: Double,
    val puntuacion: Double,
    val tipo: TipoDestacado,
    val etiqueta: String,
    val valor: Double?,
)

/** Un tramo cronometrado situado en la ruta limpia (distancias de arco, ya acotadas a ella). */
internal class TramoEnRuta(
    val tramo: TramoViaje,
    val sDesde: Double,
    val sHasta: Double,
)

/** Sitúa los tramos del viaje en la ruta limpia; los que quedan fuera (recortados) o casi vacíos se descartan. */
internal fun tramosEnRuta(
    ruta: RutaLimpia,
    tramos: List<TramoViaje>,
): List<TramoEnRuta> =
    tramos.mapNotNull { t ->
        val t0 = ruta.tiempoMs.first()
        val t1 = ruta.tiempoMs.last()
        if (t.hastaMs < t0 || t.desdeMs > t1) return@mapNotNull null
        val desde = ruta.distanciaEnTiempo(max(t.desdeMs.toDouble(), t0)) ?: return@mapNotNull null
        val hasta = ruta.distanciaEnTiempo(min(t.hastaMs.toDouble(), t1)) ?: return@mapNotNull null
        if (hasta - desde < PASO_RUTA_M) null else TramoEnRuta(t, desde, hasta)
    }

/** Paso 2 de § 2.5: candidatos con puntuación y elección con separación mínima y tope por duración. */
internal object Destacados {
    /**
     * Los destacados elegidos, por orden de distancia; vacío si `intensidadDestacados` es 0. El tope por duración
     * (un destacado cada 8 s de vídeo, por la intensidad) cuenta los que dan un plano con ventana; las salidas y
     * metas de tramo no producen ventana y no gastan cupo, pero sí respetan la separación mínima.
     */
    fun elegir(
        escena: Escena,
        datos: DatosViaje,
        tramos: List<TramoEnRuta>,
        opciones: OpcionesRepeticion,
        duracionS: Int,
    ): List<Candidato> {
        val ruta = escena.ruta
        val candidatos =
            candidatosTramos(tramos) +
                candidatosPicos(ruta, datos.picos) +
                candidatoVelocidad(ruta, opciones) +
                candidatoCumbre(ruta, escena.terreno) +
                candidatosCurvas(ruta, datos.notas)
        val tope = max(1, floor(duracionS / SEGUNDOS_POR_DESTACADO * opciones.intensidadDestacados).toInt())
        val separacion = max(SEPARACION_MIN_M, ruta.largoM * SEPARACION_MIN_S / duracionS * FACTOR_SEPARACION)
        val margen = ruta.largoM * MARGEN_EXTREMOS
        val elegidos = mutableListOf<Candidato>()
        val ordenados = candidatos.sortedWith(compareByDescending<Candidato> { it.puntuacion }.thenBy { it.s })
        if (opciones.intensidadDestacados > 0.0) {
            for (c in ordenados) {
                val cabe = esDeTramo(c) || elegidos.count { !esDeTramo(it) } < tope
                val dentro = c.s in margen..(ruta.largoM - margen)
                if (cabe && dentro && elegidos.none { abs(it.s - c.s) < separacion }) elegidos += c
            }
        }
        return elegidos.sortedBy { it.s }
    }

    private fun esDeTramo(c: Candidato): Boolean =
        c.tipo == TipoDestacado.SALIDA_TRAMO || c.tipo == TipoDestacado.META_TRAMO

    private fun candidatosTramos(tramos: List<TramoEnRuta>): List<Candidato> =
        tramos.flatMap { t ->
            listOf(
                Candidato(t.sDesde, PUNTUACION_SALIDA, TipoDestacado.SALIDA_TRAMO, t.tramo.nombre, null),
                Candidato(
                    t.sHasta,
                    PUNTUACION_META + if (t.tramo.esRecord) BONUS_RECORD else 0.0,
                    TipoDestacado.META_TRAMO,
                    t.tramo.nombre,
                    null,
                ),
            )
        }

    private fun candidatosPicos(
        ruta: RutaLimpia,
        picos: List<PicoViaje>,
    ): List<Candidato> =
        picos.mapNotNull { p ->
            val (indice, distancia) =
                ruta.masCercana(ruta.proyeccion.xDeLon(p.lon), ruta.proyeccion.yDeLat(p.lat))
            if (distancia > DISTANCIA_PICO_MAX_M) {
                null
            } else {
                Candidato(
                    ruta.s[indice],
                    PUNTUACION_PICO_G + min(p.g, 1.0) * PESO_G,
                    TipoDestacado.PICO_G,
                    p.etiqueta,
                    p.g,
                )
            }
        }

    private fun candidatoVelocidad(
        ruta: RutaLimpia,
        opciones: OpcionesRepeticion,
    ): List<Candidato> {
        val v = Filtros.gaussiano(ruta.velocidadMs, SIGMA_VELOCIDAD_MUESTRAS)
        val i = v.indices.maxByOrNull { v[it] }
        return if (opciones.mostrarVelocidad && i != null && v[i] > 0.0) {
            listOf(Candidato(ruta.s[i], PUNTUACION_VELOCIDAD, TipoDestacado.VELOCIDAD_MAXIMA, "VELOCIDAD MÁX", v[i]))
        } else {
            emptyList()
        }
    }

    private fun candidatoCumbre(
        ruta: RutaLimpia,
        terreno: Terreno,
    ): List<Candidato> {
        val alturas = DoubleArray(ruta.n) { terreno.altura(ruta.x[it], ruta.y[it]) / terreno.exageracion }
        val i = alturas.indices.maxByOrNull { alturas[it] } ?: return emptyList()
        val desnivel = alturas[i] - alturas.min()
        return if (desnivel >= DESNIVEL_CUMBRE_MIN_M) {
            listOf(Candidato(ruta.s[i], PUNTUACION_CUMBRE, TipoDestacado.CUMBRE, "COTA MÁX", alturas[i]))
        } else {
            emptyList()
        }
    }

    /** Curvas de grado 1–2 de las notas; si no hay, las de mayor giro medido sobre la propia ruta. */
    private fun candidatosCurvas(
        ruta: RutaLimpia,
        notas: List<NotaViaje>,
    ): List<Candidato> {
        val deNotas =
            notas
                .filter { it.grado <= GRADO_CURVA_CERRADA }
                .mapNotNull { nota ->
                    ruta.distanciaEnTiempo(nota.tiempoMs.toDouble())?.let {
                        Candidato(
                            it,
                            PUNTUACION_CURVA + (GRADO_CURVA_CERRADA + 1 - nota.grado) * FACTOR_SEPARACION,
                            TipoDestacado.CURVA_CERRADA,
                            nota.texto,
                            null,
                        )
                    }
                }
        return deNotas.ifEmpty { curvasPropias(ruta) }
    }

    private fun curvasPropias(ruta: RutaLimpia): List<Candidato> {
        val k = VENTANA_CURVA_MUESTRAS
        if (ruta.n <= 2 * k) return emptyList()
        val rumbo = ruta.rumboContinuo
        val giro = DoubleArray(ruta.n) { if (it < k || it >= ruta.n - k) 0.0 else abs(rumbo[it + k] - rumbo[it - k]) }
        return giro.indices
            .filter { i ->
                val entorno = max(0, i - ENTORNO_CURVA_MUESTRAS)..min(ruta.n - 1, i + ENTORNO_CURVA_MUESTRAS)
                giro[i] >= GRADOS_CURVA_MIN && entorno.all { giro[it] <= giro[i] } &&
                    entorno.first { giro[it] == giro[i] } == i
            }.map {
                Candidato(
                    ruta.s[it],
                    PUNTUACION_CURVA_PROPIA + giro[it] / GRADOS_REFERENCIA_CURVA,
                    TipoDestacado.CURVA_CERRADA,
                    "CURVA CERRADA",
                    giro[it],
                )
            }
    }
}
