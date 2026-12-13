package app.trombito.rallycopilot.motor.repeticion

import app.trombito.rallycopilot.motor.geo.FuenteAltura
import kotlin.math.roundToInt
import kotlin.random.Random

private const val DURACION_AUTO_BASE_S = 20.0
private const val DURACION_AUTO_POR_KM_S = 0.8
private const val DURACION_AUTO_MIN_S = 30.0
private const val DURACION_AUTO_MAX_S = 60.0
private const val METROS_POR_KM = 1_000.0
private const val SALTO_SEMILLA = 31L
private const val ELEVACION_COCHE_CINTA_M = 1.5

/**
 * Guion de la repetición en vídeo (§ 2.5 de `docs/investigacion/repeticion-3d.md`): de los datos de un viaje y las
 * opciones a una lista inmutable de fotogramas por formato. JVM puro, determinista (la semilla es el id del viaje) y
 * sin reloj de pared.
 */
object GeneradorGuion {
    /** Duración automática (s): `clamp(20 + 0,8 × km, 30, 60)` redondeada a segundos enteros. */
    fun duracionAutomaticaS(largoM: Double): Int =
        (DURACION_AUTO_BASE_S + DURACION_AUTO_POR_KM_S * largoM / METROS_POR_KM)
            .coerceIn(DURACION_AUTO_MIN_S, DURACION_AUTO_MAX_S)
            .roundToInt()

    /**
     * Un guion por formato concreto de [OpcionesRepeticion.formato] (uno o dos). La lista está vacía si la traza
     * no da una ruta utilizable tras el recorte y las zonas privadas (menos de 50 m). [golpesMusicaS] son los golpes de
     * la música en tiempo de vídeo: los cortes de plano se alinean con el más cercano (±0,4 s).
     */
    fun generar(
        datos: DatosViaje,
        opciones: OpcionesRepeticion,
        relieve: FuenteAltura,
        golpesMusicaS: List<Double> = emptyList(),
    ): List<GuionRepeticion> =
        LimpiezaTraza.limpiar(datos.puntos, opciones)?.let { generar(datos, opciones, relieve, it, golpesMusicaS) }
            ?: emptyList()

    private fun generar(
        datos: DatosViaje,
        opciones: OpcionesRepeticion,
        relieve: FuenteAltura,
        traza: TrazaLimpia,
        golpesMusicaS: List<Double>,
    ): List<GuionRepeticion> {
        val escena = Escena.crear(traza.ruta, relieve, opciones)
        val ruta = escena.ruta
        val duracion = opciones.duracion.segundos ?: duracionAutomaticaS(ruta.largoM)
        val tramos = tramosEnRuta(ruta, datos.tramos)
        val destacados = Destacados.elegir(escena, datos, tramos, opciones, duracion)
        val pesos = PesosTiempo.calcular(ruta, tramos, destacados, opciones.intensidadDestacados)
        val reparto = RepartoTiempo.crear(ruta.s, pesos.peso, duracion.toDouble())
        val ventanas = Planificador(escena, reparto, opciones, Random(datos.id), golpesMusicaS).planificar(destacados)
        val plan = PlanGuion(reparto, pesos, ventanas)
        val puntosRuta = puntosRuta(escena)
        val rotulos = ConstructorRotulos(escena, reparto, tramos, destacados, datos.notas, opciones)
        return opciones.formato.formatos().map { formato ->
            val azar = Random(datos.id * SALTO_SEMILLA + formato.ordinal)
            val perfil = PerfilFormato.de(formato)
            val trayectoria = ConstructorCamara(escena, plan, perfil, opciones.fps, azar).construir()
            GuionRepeticion(
                especificacion = EspecificacionVideo(formato, opciones.fps, duracion, opciones.musicaId),
                proyeccion = ruta.proyeccion,
                ruta = puntosRuta,
                fotogramas =
                    fotogramas(
                        trayectoria,
                        rotulos.construir(trayectoria),
                        ruta,
                        rotulos.fantasmas(trayectoria),
                    ),
                omitidoPorZonasM = traza.omitidoPorZonasM,
            )
        }
    }

    private fun puntosRuta(escena: Escena): List<PuntoRuta> {
        val ruta = escena.ruta
        return List(ruta.n) {
            PuntoRuta(
                ruta.x[it],
                ruta.y[it],
                escena.terreno.altura(ruta.x[it], ruta.y[it]) + ELEVACION_COCHE_CINTA_M,
                ruta.s[it],
                ruta.tiempoMs[it].toLong(),
                ruta.velocidadMs[it],
            )
        }
    }

    private fun fotogramas(
        t: Trayectoria,
        estados: List<EstadoRotulos>,
        ruta: RutaLimpia,
        fantasmas: List<Vec3?>,
    ): List<Fotograma> =
        List(t.s.size) {
            Fotograma(
                indice = it,
                tiempoS = t.tauS[it],
                camara = t.camaras[it],
                progreso = (t.s[it] / ruta.largoM).coerceIn(0.0, 1.0),
                coche = t.coche[it],
                rumboCocheGrados = ruta.rumboEn(t.s[it]),
                plano = t.planos[it],
                rotulos = estados[it],
                fantasma = fantasmas[it],
            )
        }
}
