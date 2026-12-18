package app.trombito.rallycopilot.motor.repeticion

import app.trombito.rallycopilot.motor.geo.FuenteAltura
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan

/** Zona privada verdadera en metros locales (sin desfase): la que la cámara no puede encuadrar de cerca. */
internal class ZonaLocal(
    val x: Double,
    val y: Double,
    val radioM: Double,
)

/** Lo que comparten todos los pasos del guion: la ruta limpia, el relieve y las zonas privadas. */
internal class Escena(
    val ruta: RutaLimpia,
    val terreno: Terreno,
    val zonas: List<ZonaLocal>,
) {
    /** Metros entre [p] y el borde de la zona privada más cercana (infinito si no hay zonas). */
    fun huecoZona(p: Vec3): Double =
        zonas.minOfOrNull { hypot(p.x - it.x, p.y - it.y) - it.radioM } ?: Double.POSITIVE_INFINITY

    companion object {
        fun crear(
            ruta: RutaLimpia,
            relieve: FuenteAltura,
            opciones: OpcionesRepeticion,
        ): Escena =
            Escena(
                ruta,
                Terreno(ruta.proyeccion, relieve, opciones.exageracionVertical),
                opciones.zonasPrivadas.map {
                    ZonaLocal(ruta.proyeccion.xDeLon(it.lon), ruta.proyeccion.yDeLat(it.lat), it.radioM)
                },
            )
    }
}

/** Reparto del tiempo, densidad de tiempo por muestra y planos: lo que decide qué se ve y cuándo. */
internal class PlanGuion(
    val reparto: RepartoTiempo,
    val pesos: Pesos,
    val ventanas: List<Ventana>,
)

/** Distancia (m) de cámara a partir de la cual un plano general puede abarcar una zona privada (una casa no se ve). */
internal const val DISTANCIA_GENERAL_EXENTO_M = 2_000.0

/** Metros de holgura entre la huella de la cámara y el borde de la zona privada. */
private const val HOLGURA_PRIVADA_M = 50.0

/**
 * Privacidad de la cámara: «la cámara nunca encuadra una zona privada desde cerca». La huella en el suelo de una
 * cámara a [d] metros del objetivo, con elevación φ y campo de visión vertical `fov`, es un disco alrededor del
 * objetivo de radio `max(d·tan(fov/2)·relación / sen φ, d·cos φ)` (lo segundo cubre la propia posición de la cámara).
 * La zona queda fuera si el hueco entre el objetivo y su borde supera esa huella más una holgura. Se cumple
 * recortando la
 * distancia y subiendo la elevación (que solo reduce la huella); los planos generales a 2 km o más están exentos.
 */
internal object Privacidad {
    /** ¿Está este plano exento? Solo el general ya alejado. */
    fun exento(
        plano: TipoPlano,
        distanciaM: Double,
    ): Boolean = plano == TipoPlano.GENERAL && distanciaM >= DISTANCIA_GENERAL_EXENTO_M

    /** Huella (m) en el suelo alrededor del objetivo. */
    fun huella(
        distanciaM: Double,
        elevacionGrados: Double,
        fovGrados: Double,
        relacion: Double,
    ): Double {
        val el = Math.toRadians(elevacionGrados)
        val abierta = distanciaM * tan(Math.toRadians(fovGrados) / 2.0) * relacion / sin(el)
        return maxOf(abierta, distanciaM * cos(el))
    }

    /** Distancia máxima (m) que deja la huella fuera de la zona aun con la elevación máxima. */
    fun distanciaMaxima(
        hueco: Double,
        fovGrados: Double,
        perfil: PerfilFormato,
    ): Double {
        val libre = (hueco - HOLGURA_PRIVADA_M).coerceAtLeast(0.0)
        val abierta = tan(Math.toRadians(fovGrados) / 2.0) * perfil.relacionMax
        return libre * sin(Math.toRadians(ELEVACION_MAX_GRADOS)) / abierta
    }

    /** Elevación mínima (grados) a [distanciaM] para que la huella no llegue a la zona. */
    fun elevacionMinima(
        hueco: Double,
        distanciaM: Double,
        fovGrados: Double,
        perfil: PerfilFormato,
    ): Double {
        val libre = hueco - HOLGURA_PRIVADA_M
        val abierta = tan(Math.toRadians(fovGrados) / 2.0) * perfil.relacionMax
        return if (libre.isInfinite()) {
            0.0
        } else if (libre <= 0.0) {
            ELEVACION_MAX_GRADOS
        } else {
            val porVision = Math.toDegrees(asin((distanciaM * abierta / libre).coerceIn(0.0, 1.0)))
            val porCamara = Math.toDegrees(acos((libre / distanciaM).coerceIn(0.0, 1.0)))
            minOf(maxOf(porVision, porCamara), ELEVACION_MAX_GRADOS)
        }
    }

    /** ¿Encuadra de cerca una zona esta cámara? Solo para pruebas y comprobaciones. */
    fun encuadra(
        camara: Camara,
        objetivo: Vec3,
        zonas: List<ZonaLocal>,
        relacion: Double,
    ): Boolean {
        val huella = huella(camara.distanciaM, camara.elevacionGrados, camara.campoVisionGrados, relacion)
        return zonas.any { hypot(objetivo.x - it.x, objetivo.y - it.y) - it.radioM < huella }
    }
}
