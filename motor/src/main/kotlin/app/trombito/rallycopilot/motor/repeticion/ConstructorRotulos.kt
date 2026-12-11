package app.trombito.rallycopilot.motor.repeticion

import kotlin.math.max
import kotlin.math.roundToInt

private const val RETENCION_TRAMO_S = 2.0
private const val ANTES_DESTACADO_S = 1.0
private const val DESPUES_DESTACADO_S = 2.0
private const val NOTA_ANTES_S = 0.5
private const val NOTA_DESPUES_S = 1.0
private const val GRADO_NOTA_VISIBLE = 3

/** Paso del guion que decide qué rótulos salen en cada fotograma (crono, delta, nota, destacado, velocidad). */
internal class ConstructorRotulos(
    escena: Escena,
    private val reparto: RepartoTiempo,
    private val tramos: List<TramoEnRuta>,
    private val destacados: List<Candidato>,
    private val notas: List<NotaViaje>,
    private val opciones: OpcionesRepeticion,
) {
    private val ruta = escena.ruta
    private val terreno = escena.terreno

    fun construir(trayectoria: Trayectoria): List<EstadoRotulos> {
        val n = trayectoria.s.size
        val destacadoPorFotograma = destacadosPorFotograma(n)
        val notaPorFotograma = notasPorFotograma(n, trayectoria.planos)
        val t0 = ruta.tiempoMs.first()
        return List(n) { i ->
            val s = trayectoria.s[i]
            val tiempo = ruta.tiempoEn(s)
            val pos = trayectoria.coche[i]
            EstadoRotulos(
                relojMs = (tiempo - t0).toLong(),
                distanciaM = s,
                velocidadMs = if (opciones.mostrarVelocidad) ruta.velocidadEn(s) else null,
                alturaM = terreno.altura(pos.x, pos.y) / terreno.exageracion,
                tramo = estadoTramo(s, tiempo, trayectoria.tauS[i]),
                nota = notaPorFotograma[i],
                destacado = destacadoPorFotograma[i],
                mostrarLogo = opciones.logo,
            )
        }
    }

    private fun estadoTramo(
        s: Double,
        tiempo: Double,
        tau: Double,
    ): EstadoTramo? {
        val activo = tramos.firstOrNull { s >= it.sDesde && s <= it.sHasta }
        if (activo != null) {
            val t = activo.tramo
            return EstadoTramo(t.nombre, max(0.0, tiempo - t.desdeMs).toLong(), deltaEn(t, tiempo), t.esRecord, false)
        }
        val terminado =
            tramos.lastOrNull { s > it.sHasta && tau - reparto.tiempoEn(it.sHasta) <= RETENCION_TRAMO_S }
        return terminado?.let {
            val t = it.tramo
            EstadoTramo(t.nombre, t.hastaMs - t.desdeMs, deltaEn(t, t.hastaMs.toDouble()), t.esRecord, true)
        }
    }

    /** Delta en vivo: interpolación lineal de las muestras de la pasada; null si el tramo no tiene deltas. */
    private fun deltaEn(
        tramo: TramoViaje,
        tiempo: Double,
    ): Long? {
        val m = tramo.deltas.sortedBy { it.tiempoMs }
        if (m.isEmpty()) return null
        val i = m.indexOfLast { it.tiempoMs <= tiempo }
        return when {
            i < 0 -> {
                m.first().deltaMs
            }

            i == m.lastIndex -> {
                m[i].deltaMs
            }

            else -> {
                val u = (tiempo - m[i].tiempoMs) / (m[i + 1].tiempoMs - m[i].tiempoMs)
                (m[i].deltaMs + (m[i + 1].deltaMs - m[i].deltaMs) * u).roundToInt().toLong()
            }
        }
    }

    private fun destacadosPorFotograma(n: Int): Array<Destacado?> {
        val salida = arrayOfNulls<Destacado>(n)
        for (c in destacados) {
            val tau = reparto.tiempoEn(c.s)
            val desde = ((tau - ANTES_DESTACADO_S) * opciones.fps).roundToInt().coerceAtLeast(0)
            val hasta = ((tau + DESPUES_DESTACADO_S) * opciones.fps).roundToInt().coerceAtMost(n - 1)
            for (i in desde..hasta) salida[i] = Destacado(c.tipo, c.etiqueta, c.valor)
        }
        return salida
    }

    private fun notasPorFotograma(
        n: Int,
        planos: List<TipoPlano>,
    ): Array<NotaVisible?> {
        val salida = arrayOfNulls<NotaVisible>(n)
        val visibles = setOf(TipoPlano.PERSECUCION, TipoPlano.ORBITA, TipoPlano.LATERAL)
        for (nota in notas.filter { it.grado <= GRADO_NOTA_VISIBLE }.sortedBy { it.tiempoMs }) {
            val s = ruta.distanciaEnTiempo(nota.tiempoMs.toDouble()) ?: continue
            val tau = reparto.tiempoEn(s)
            val desde = ((tau - NOTA_ANTES_S) * opciones.fps).roundToInt().coerceAtLeast(0)
            val hasta = ((tau + NOTA_DESPUES_S) * opciones.fps).roundToInt().coerceAtMost(n - 1)
            for (i in desde..hasta) if (planos[i] in visibles) salida[i] = NotaVisible(nota.texto, nota.grado)
        }
        return salida
    }
}
