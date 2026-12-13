package app.trombito.rallycopilot.motor.repeticion

import app.trombito.rallycopilot.motor.fuerzas.PicoG
import app.trombito.rallycopilot.motor.fuerzas.TipoPicoG

/** Punto del recorrido: posición, instante del viaje ([tiempoMs], mismo reloj que tramos y notas) y velocidad. */
data class PuntoViaje(
    val lat: Double,
    val lon: Double,
    val tiempoMs: Long,
    val velocidadMs: Double,
)

/** Delta contra el récord previo ([deltaMs] > 0 es más lento) en un instante del tramo. */
data class MuestraDelta(
    val tiempoMs: Long,
    val deltaMs: Long,
)

/**
 * Dónde iba el fantasma de la mejor pasada previa a [tiempoMs] de la salida del tramo: [fraccion] (0..1) de lo que
 * mide el tramo. Crece con el tiempo.
 */
data class MuestraFantasma(
    val tiempoMs: Long,
    val fraccion: Double,
)

/**
 * Tramo cronometrado del viaje con la curva de deltas de su pasada (vacía si no había récord previo) y el
 * [fantasma] de la mejor pasada anterior (vacío si no la había).
 */
data class TramoViaje(
    val nombre: String,
    val desdeMs: Long,
    val hastaMs: Long,
    val esRecord: Boolean = false,
    val deltas: List<MuestraDelta> = emptyList(),
    val fantasma: List<MuestraFantasma> = emptyList(),
)

/** Nota de pacenote cantada en el instante [tiempoMs]; [grado] 1 (la más cerrada) a 6. */
data class NotaViaje(
    val tiempoMs: Long,
    val texto: String,
    val grado: Int,
)

/** Pico de fuerza G: [segundo] del viaje, [g] y posición; [etiqueta] es el nombre corto del tipo. */
data class PicoViaje(
    val segundo: Double,
    val g: Double,
    val lat: Double,
    val lon: Double,
    val etiqueta: String,
)

/** Convierte un pico de `motor/fuerzas` al tipo del guion. */
fun PicoG.aPicoViaje(): PicoViaje =
    PicoViaje(
        segundo = segundo,
        g = g,
        lat = lat,
        lon = lon,
        etiqueta =
            when (tipo) {
                TipoPicoG.FRENADA -> "FRENADA"
                TipoPicoG.ACELERACION -> "ACELERACIÓN"
                TipoPicoG.CURVA_IZQUIERDA -> "CURVA IZQ"
                TipoPicoG.CURVA_DERECHA -> "CURVA DER"
                TipoPicoG.FRENADA_EN_CURVA_IZQUIERDA -> "FRENADA EN CURVA IZQ"
                TipoPicoG.FRENADA_EN_CURVA_DERECHA -> "FRENADA EN CURVA DER"
            },
    )

/**
 * Entrada del guion: un viaje ya hecho. [id] es la semilla de todo lo «vivo» del vídeo. Los instantes
 * ([PuntoViaje.tiempoMs], [TramoViaje], [NotaViaje]) comparten reloj; los picos se sitúan por su posición.
 */
data class DatosViaje(
    val id: Long,
    val puntos: List<PuntoViaje>,
    val tramos: List<TramoViaje> = emptyList(),
    val picos: List<PicoViaje> = emptyList(),
    val notas: List<NotaViaje> = emptyList(),
)
