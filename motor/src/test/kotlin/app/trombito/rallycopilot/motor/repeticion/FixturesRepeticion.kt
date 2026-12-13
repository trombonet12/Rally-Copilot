package app.trombito.rallycopilot.motor.repeticion

import app.trombito.rallycopilot.motor.alertas.LectorXmlStax
import app.trombito.rallycopilot.motor.geo.FuenteAltura
import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.importar.LectorGpx
import app.trombito.rallycopilot.motor.importar.ResultadoImportacion
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/** Origen de las trazas sintéticas (Mallorca, sierra de Tramuntana aprox.). */
val ORIGEN_PRUEBA = PuntoGeo(39.80, 2.85)

/** Una sierra gaussiana: una loma de [alturaM] y desviación [sigmaM] centrada a ([este], [norte]) m del origen. */
class SierraGaussiana(
    private val este: Double,
    private val norte: Double,
    private val alturaM: Double = 600.0,
    private val sigmaM: Double = 700.0,
    private val baseM: Double = 40.0,
    origen: PuntoGeo = ORIGEN_PRUEBA,
) : FuenteAltura {
    private val proyeccion = ProyeccionPlana(origen)

    override fun altura(
        lat: Double,
        lon: Double,
    ): Double {
        val d = hypot(proyeccion.xDeLon(lon) - este, proyeccion.yDeLat(lat) - norte)
        return baseM + alturaM * exp(-0.5 * (d / sigmaM) * (d / sigmaM))
    }
}

/** Relieve plano: todo a la misma altura. */
class LlanuraPlana(
    private val alturaM: Double = 10.0,
) : FuenteAltura {
    override fun altura(
        lat: Double,
        lon: Double,
    ): Double = alturaM
}

/** Un viaje sintético con su relieve: carretera serpenteante que pasa junto a una sierra. */
class ViajePrueba(
    val datos: DatosViaje,
    val relieve: FuenteAltura,
)

/**
 * Carretera serpenteante de unos [largoKm] km a 15 m/s (1 punto por segundo), con 30 s de parada a mitad y una
 * sierra gaussiana a 250 m de la ruta en su tramo central. Tramo cronometrado, dos picos G y notas incluidos.
 */
fun viajeSerpenteante(
    id: Long = 7L,
    largoKm: Double = 9.0,
): ViajePrueba {
    val proyeccion = ProyeccionPlana(ORIGEN_PRUEBA)
    val velocidad = 15.0
    val pasos = (largoKm * 1000.0 / velocidad).toInt()
    val puntos = ArrayList<PuntoViaje>()
    var x = 0.0
    var y = 0.0
    var tiempo = 0L
    var rumbo = 70.0
    for (i in 0..pasos) {
        val p = proyeccion.aPunto(x, y)
        val parado = i in (pasos / 2)..(pasos / 2 + PARADA_S)
        puntos += PuntoViaje(p.lat, p.lon, tiempo, if (parado) 0.0 else velocidad)
        rumbo = 70.0 + 80.0 * sin(2.0 * PI * i / 260.0) + 25.0 * sin(2.0 * PI * i / 70.0)
        if (!parado) {
            x += velocidad * sin(Math.toRadians(rumbo))
            y += velocidad * cos(Math.toRadians(rumbo))
        }
        tiempo += 1_000L
    }
    val centro = puntos[pasos / 2]
    val cx = proyeccion.xDeLon(centro.lon)
    val cy = proyeccion.yDeLat(centro.lat)
    val relieve = SierraGaussiana(cx + 250.0, cy + 250.0, alturaM = 700.0, sigmaM = 600.0)
    val tramo =
        TramoViaje(
            nombre = "Tramo 1",
            desdeMs = (pasos / 4) * 1_000L,
            hastaMs = (pasos * 3 / 4) * 1_000L,
            esRecord = true,
            deltas =
                listOf(
                    MuestraDelta((pasos / 4) * 1_000L, 0L),
                    MuestraDelta((pasos / 2) * 1_000L, -800L),
                    MuestraDelta((pasos * 3 / 4) * 1_000L, -3_100L),
                ),
            // El fantasma (récord anterior) tarda 3,1 s más que esta pasada y va a ritmo constante.
            fantasma =
                (0..10).map {
                    val duracion = (pasos / 2) * 1_000L
                    MuestraFantasma((duracion + 3_100L) * it / 10, it / 10.0)
                },
        )

    fun pico(
        fraccion: Double,
        g: Double,
        etiqueta: String,
    ): PicoViaje {
        val p = puntos[(pasos * fraccion).toInt()]
        return PicoViaje(pasos * fraccion, g, p.lat, p.lon, etiqueta)
    }
    val picos = listOf(pico(0.35, 0.62, "CURVA IZQ"), pico(0.8, 0.4, "FRENADA"))
    val notas =
        listOf(
            NotaViaje((pasos * 0.3).toLong() * 1_000L, "I3 cierra", 3),
            NotaViaje((pasos * 0.45).toLong() * 1_000L, "D2", 2),
            NotaViaje((pasos * 0.6).toLong() * 1_000L, "I5", 5),
        )
    return ViajePrueba(DatosViaje(id, puntos, listOf(tramo), picos, notas), relieve)
}

private const val PARADA_S = 30

/** Longitud (m) de la traza original, en plano. */
fun largoOriginalM(puntos: List<PuntoViaje>): Double {
    val proyeccion = ProyeccionPlana(PuntoGeo(puntos.first().lat, puntos.first().lon))
    return puntos
        .zipWithNext { a, b ->
            hypot(
                proyeccion.xDeLon(b.lon) - proyeccion.xDeLon(a.lon),
                proyeccion.yDeLat(b.lat) - proyeccion.yDeLat(a.lat),
            )
        }.sum()
}

/** Lee un GPX de `docs/rutas/` y le pone tiempos a [velocidadMs] m/s (los GPX de Overpass no traen reloj). */
fun trazaGpx(
    nombre: String,
    velocidadMs: Double = 15.0,
): List<PuntoViaje> {
    val ok = LectorGpx.leer(LectorXmlStax(File("../docs/rutas/$nombre").inputStream())) as ResultadoImportacion.Ok
    var tiempo = 0.0
    return ok.puntos.mapIndexed { i, p ->
        if (i > 0) tiempo += p.distanciaA(ok.puntos[i - 1]) / velocidadMs * 1_000.0
        PuntoViaje(p.lat, p.lon, tiempo.toLong(), velocidadMs)
    }
}

/** Punto de una traza hecha a mano: metros locales este/norte respecto a [ORIGEN_PRUEBA], tiempo y velocidad. */
fun puntoLocal(
    x: Double,
    y: Double,
    tiempoMs: Long,
    velocidadMs: Double = 15.0,
): PuntoViaje {
    val p = ProyeccionPlana(ORIGEN_PRUEBA).aPunto(x, y)
    return PuntoViaje(p.lat, p.lon, tiempoMs, velocidadMs)
}

/** Una carretera recta hacia el este de [largoM] metros a 15 m/s, con un punto por segundo y una ligera ondulación. */
fun rectaOndulada(
    largoM: Double,
    y0: Double = 0.0,
    t0: Long = 0L,
): List<PuntoViaje> =
    (0..(largoM / 15.0).toInt()).map {
        puntoLocal(it * 15.0, y0 + 60.0 * sin(it / 8.0), t0 + it * 1_000L)
    }
