package app.trombito.rallycopilot.data.diagnostico

import app.trombito.rallycopilot.domain.diagnostico.MedidorEdadPosicion
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cuánto tarda una fijación en llegar a donde se usa (ahora menos su `elapsedRealtimeNanos`), en ms: media y máximo
 * desde la última lectura. Sirve al resumen por minuto del GPS ([MonitorGps]) para ver si la ubicación va con retraso
 * (hilo principal saturado, colector lento). Se anota desde donde llega la fijación y desde donde se entrega al mapa;
 * nunca guarda posiciones. Seguro entre hilos.
 */
@Singleton
class EdadPosicion
    @Inject
    constructor() : MedidorEdadPosicion {
        private val candado = Any()
        private var suma = 0L
        private var cuenta = 0
        private var maxima = 0L

        override fun anotar(edadMs: Long) {
            val edad = edadMs.coerceAtLeast(0L)
            synchronized(candado) {
                suma += edad
                cuenta++
                if (edad > maxima) maxima = edad
            }
        }

        /** «media/max» en ms desde la última vez y vuelve a cero; «n/d» si no se anotó ninguna. */
        fun volcar(): String =
            synchronized(candado) {
                val texto = if (cuenta == 0) "n/d" else "${suma / cuenta}/$maxima"
                suma = 0L
                cuenta = 0
                maxima = 0L
                texto
            }
    }
