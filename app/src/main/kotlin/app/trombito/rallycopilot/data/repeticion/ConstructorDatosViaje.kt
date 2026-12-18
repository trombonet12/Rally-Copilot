package app.trombito.rallycopilot.data.repeticion

import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.notas.DetectorCurvas
import app.trombito.rallycopilot.motor.notas.Direccion
import app.trombito.rallycopilot.motor.notas.FrasesNota
import app.trombito.rallycopilot.motor.notas.GeneradorNotas
import app.trombito.rallycopilot.motor.notas.Modificador
import app.trombito.rallycopilot.motor.notas.Nota
import app.trombito.rallycopilot.motor.repeticion.MuestraDelta
import app.trombito.rallycopilot.motor.repeticion.MuestraFantasma
import app.trombito.rallycopilot.motor.repeticion.NotaViaje
import app.trombito.rallycopilot.motor.repeticion.PuntoViaje
import app.trombito.rallycopilot.motor.tramos.Pasada
import kotlin.math.roundToLong

/**
 * Piezas puras con las que se arma el `DatosViaje` del guion a partir de lo que guarda Room: la curva de deltas de un
 * tramo contra el récord anterior y las notas de pacenote del viaje. Sin Android ni disco.
 */
internal object ConstructorDatosViaje {
    /** Muestras de delta que se conservan por tramo (el guion las busca en cada fotograma). */
    const val MAX_MUESTRAS_DELTA = 200

    /** Muestras de la curva del fantasma por tramo. */
    const val MUESTRAS_FANTASMA = 100

    private val DETECTOR = DetectorCurvas()
    private val GENERADOR = GeneradorNotas()

    /**
     * Delta en vivo de un tramo hecho entre [desdeMs] y [hastaMs] (relojes de los [puntos]) contra el [record]: la
     * pasada más rápida que había antes del viaje. El tramo mide [longitudM] y empieza en [desdeM] sobre la traza del
     * récord. La curva del récord se reescala para que acabe en [mejorMs] (el mejor tiempo previo del trozo), así el
     * último delta es `tiempoMs - mejorMs`. Vacía si no hay récord, no cubre el trozo o el viaje no tiene puntos ahí.
     */
    @Suppress("ReturnCount", "LongParameterList", "CyclomaticComplexMethod", "ComplexCondition")
    fun deltas(
        puntos: List<PuntoViaje>,
        desdeMs: Long,
        hastaMs: Long,
        longitudM: Double,
        desdeM: Double,
        record: Pasada?,
        mejorMs: Long?,
    ): List<MuestraDelta> {
        if (record == null || mejorMs == null || mejorMs <= 0L || longitudM <= 0.0) return emptyList()
        val ventana = puntos.filter { it.tiempoMs in desdeMs..hastaMs }
        if (ventana.size < 2) return emptyList()
        val acumulado = DoubleArray(ventana.size)
        for (i in 1 until ventana.size) {
            acumulado[i] = acumulado[i - 1] + ventana[i - 1].aGeo().distanciaA(ventana[i].aGeo())
        }
        val recorrido = acumulado.last()
        if (recorrido <= 0.0) return emptyList()
        val t0 = record.tiempoEn(desdeM) ?: return emptyList()
        val t1 = record.tiempoEn(desdeM + longitudM) ?: return emptyList()
        val duracionRecord = t1 - t0
        if (duracionRecord <= 0.0) return emptyList()
        val k = mejorMs / duracionRecord
        val paso = maxOf(1, ventana.size / MAX_MUESTRAS_DELTA)
        val muestras = ArrayList<MuestraDelta>()
        for (i in ventana.indices step paso) {
            val x = acumulado[i] / recorrido * longitudM
            val r = record.tiempoEn(desdeM + x) ?: continue
            val delta = (ventana[i].tiempoMs - desdeMs) - (r - t0) * k
            muestras += MuestraDelta(ventana[i].tiempoMs, delta.roundToLong())
        }
        // El último punto siempre, para que el final del tramo marque el delta exacto.
        val ultimo = ventana.last()
        if (muestras.lastOrNull()?.tiempoMs != ultimo.tiempoMs) {
            muestras += MuestraDelta(ultimo.tiempoMs, (ultimo.tiempoMs - desdeMs) - mejorMs)
        }
        return muestras
    }

    /**
     * El fantasma de la mejor pasada previa de un tramo de [longitudM] que empieza en [desdeM] sobre la traza del
     * [record]: por cada [MUESTRAS_FANTASMA]-ésima parte del tramo, a qué tiempo desde la salida pasó por ahí (con la
     * misma reescala a [mejorMs] que los deltas). Vacío sin récord o si no cubre el tramo.
     */
    @Suppress("ReturnCount")
    fun fantasma(
        longitudM: Double,
        desdeM: Double,
        record: Pasada?,
        mejorMs: Long?,
    ): List<MuestraFantasma> {
        if (record == null || mejorMs == null || !datosValidos(longitudM, mejorMs)) return emptyList()
        val t0 = record.tiempoEn(desdeM) ?: return emptyList()
        val t1 = record.tiempoEn(desdeM + longitudM) ?: return emptyList()
        if (t1 - t0 <= 0.0) return emptyList()
        val k = mejorMs / (t1 - t0)
        val muestras = ArrayList<MuestraFantasma>(MUESTRAS_FANTASMA + 1)
        var anterior = -1L
        for (j in 0..MUESTRAS_FANTASMA) {
            val fraccion = j.toDouble() / MUESTRAS_FANTASMA
            val r = record.tiempoEn(desdeM + fraccion * longitudM) ?: return emptyList()
            val tiempo = ((r - t0) * k).roundToLong()
            if (tiempo > anterior) muestras += MuestraFantasma(tiempo, fraccion)
            anterior = maxOf(anterior, tiempo)
        }
        return if (muestras.size >= 2) muestras else emptyList()
    }

    private fun datosValidos(
        longitudM: Double,
        mejorMs: Long,
    ): Boolean = mejorMs > 0L && longitudM > 0.0

    /**
     * Las notas de pacenote del viaje sobre su propia geometría: el mismo detector y generador que las notas de
     * conducción, con el instante en que se pasó por la entrada de cada curva.
     */
    @Suppress("ReturnCount")
    fun notas(puntos: List<PuntoViaje>): List<NotaViaje> {
        if (puntos.size < 2) return emptyList()
        val geo = puntos.map { it.aGeo() }
        val acumulado = DoubleArray(puntos.size)
        for (i in 1 until puntos.size) acumulado[i] = acumulado[i - 1] + geo[i - 1].distanciaA(geo[i])
        if (acumulado.last() <= 0.0) return emptyList()
        val curvas =
            try {
                DETECTOR.detectar(geo)
            } catch (_: IllegalArgumentException) {
                return emptyList()
            }
        return GENERADOR.generar(curvas).map { nota ->
            NotaViaje(tiempoEn(puntos, acumulado, nota.posicionM), textoNota(nota), gradoBolita(nota))
        }
    }

    /**
     * La frase que canta el copiloto («izquierda 2 abre», «horquilla derecha», «derecha escuadra») sin «cuidado» ni
     * distancia, con el grado en cifra como en la tarjeta de conducción.
     */
    internal fun textoNota(nota: Nota): String {
        val limpia = nota.copy(cuidado = false, distanciaSiguienteM = null, textoLibre = null)
        val frase = FrasesNota.frase(limpia)
        val grado = limpia.grado
        if (grado == null || Modificador.ESCUADRA in limpia.modificadores) return frase
        val lado = if (limpia.direccion == Direccion.IZQUIERDA) "izquierda" else "derecha"
        return frase.replace("$lado ${FrasesNota.enPalabras(grado)}", "$lado $grado")
    }

    /** Grado de la bolita de color: la horquilla y la escuadra cuentan como grado 1 (las más cerradas). */
    internal fun gradoBolita(nota: Nota): Int = nota.grado?.takeIf { Modificador.ESCUADRA !in nota.modificadores } ?: 1

    /** Instante (reloj de los puntos) al pasar por [metros] del recorrido, interpolado entre puntos. */
    @Suppress("ReturnCount")
    internal fun tiempoEn(
        puntos: List<PuntoViaje>,
        acumulado: DoubleArray,
        metros: Double,
    ): Long {
        if (metros <= 0.0) return puntos.first().tiempoMs
        if (metros >= acumulado.last()) return puntos.last().tiempoMs
        var bajo = 0
        var alto = acumulado.lastIndex
        while (alto - bajo > 1) {
            val medio = (bajo + alto) ushr 1
            if (acumulado[medio] <= metros) bajo = medio else alto = medio
        }
        val tramo = acumulado[alto] - acumulado[bajo]
        val u = if (tramo > 0.0) (metros - acumulado[bajo]) / tramo else 0.0
        val a = puntos[bajo].tiempoMs
        val b = puntos[alto].tiempoMs
        return a + ((b - a) * u).roundToLong()
    }

    private fun PuntoViaje.aGeo() = PuntoGeo(lat, lon)
}
