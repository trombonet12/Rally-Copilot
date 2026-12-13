package app.trombito.rallycopilot.motor.repeticion

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Velocidad angular máxima de giro (°/s) y de inclinación (°/s); se usa el 95 % para dejar margen. */
internal const val GIRO_MAX_GRADOS_S = 45.0
internal const val INCLINACION_MAX_GRADOS_S = 15.0
private const val MARGEN_LIMITE = 0.95

/** Alabeo máximo hacia la curva (°) y amplitud del balanceo de helicóptero (°). */
internal const val ALABEO_MAX_GRADOS = 4.0
internal const val BALANCEO_GRADOS = 0.3

private const val SIGMA_TRANSICION_S = 0.8
private const val VENTANA_ANTICIPACION_S = 1.0
private const val SIGMA_ENVOLVENTE_S = 0.6
private const val ADELANTO_S = 1.2
private const val ADELANTO_MAX_FRACCION = 0.25
private const val CORDA_RUMBO_M = 400.0
private const val SEMIVENTANA_ALABEO_M = 100.0
private const val FACTOR_ALABEO = 0.1
private const val VELOCIDAD_REFERENCIA_MS = 30.0
private const val DISTANCIA_MIN_M = 150.0
private const val ALTURA_COCHE_M = 2.0
private const val SUBIDA_REPARACION_GRADOS = 3.0
private const val PASADAS_REPARACION = 3

private const val DESPEGUE_D0 = 150.0
private const val DESPEGUE_D1 = 500.0
private const val DESPEGUE_E0 = 50.0
private const val DESPEGUE_E1 = 16.0
private const val PERSECUCION_D_BAJA = 400.0
private const val PERSECUCION_D_ALTA = 900.0
private const val PERSECUCION_D_TRAMO = 300.0
private const val PERSECUCION_E = 18.0
private const val PERSECUCION_E_TRAMO = 13.0
private const val ORBITA_E = 18.0
private const val LATERAL_E = 10.0
private const val CENITAL_D = 750.0
private const val CENITAL_E = 38.0
private const val GENERAL_D = 2500.0
private const val GENERAL_E = 20.0
private const val LLEGADA_D0 = 250.0
private const val LLEGADA_D1 = 1500.0
private const val LLEGADA_E0 = 20.0
private const val LLEGADA_E1 = 40.0
private const val MEDIA_VUELTA = 180.0
private const val VUELTA = 360.0

private const val FOV_DESPEGUE = 45.0
private const val FOV_PERSECUCION = 40.0
private const val FOV_ORBITA = 30.0
private const val FOV_LATERAL = 28.0
private const val FOV_CENITAL = 45.0
private const val FOV_GENERAL = 45.0
private const val FOV_LLEGADA = 40.0

/** Frecuencias (Hz) y mezcla del balanceo de helicóptero. */
private const val BALANCEO_F1_BASE = 0.15
private const val BALANCEO_F1_RANGO = 0.15
private const val BALANCEO_F2_BASE = 0.4
private const val BALANCEO_F2_RANGO = 0.3
private const val BALANCEO_MEZCLA_1 = 0.6
private const val BALANCEO_MEZCLA_2 = 0.4

/**
 * Cómo se encuadra cada formato: el vertical encuadra con más distancia, no con un campo de visión exagerado (≤ 50°).
 * [relacionMax] es la relación de aspecto mayor que uno (ancho/alto en horizontal): el campo de visión horizontal es
 * esa vez más ancho que el vertical, y la huella en el suelo se mide con el mayor de los dos.
 */
internal enum class PerfilFormato(
    val escalaFov: Double,
    val escalaDistancia: Double,
    val relacionMax: Double,
) {
    VERTICAL(1.1, 1.2, 1.0),
    HORIZONTAL(1.0, 0.9, 16.0 / 9.0),
    ;

    companion object {
        fun de(formato: FormatoRender): PerfilFormato =
            if (formato == FormatoRender.VERTICAL_9_16) VERTICAL else HORIZONTAL
    }
}

/** Parámetros esféricos de la cámara en un instante, antes de suavizar. */
private class Parametros(
    val acimut: Double,
    val distancia: Double,
    val elevacion: Double,
    val adelanto: Double,
    val fov: Double,
)

/** Resultado de la coreografía: por fotograma, instante, distancia de arco, coche, plano y cámara. */
internal class Trayectoria(
    val tauS: DoubleArray,
    val s: DoubleArray,
    val coche: List<Vec3>,
    val planos: List<TipoPlano>,
    val camaras: List<Camara>,
)

/**
 * Pasos 4–7 de § 2.5: de las ventanas de plano y el reparto del tiempo a una cámara por fotograma. Cada fotograma da
 * unos parámetros esféricos alrededor de un objetivo adelantado; se suavizan con un filtro simétrico, se limita la
 * velocidad de giro, la elevación sube lo justo para despejar el relieve (con envolvente anticipada y límite de
 * inclinación) y se añade la «vida»: alabeo hacia la curva y balanceo de baja frecuencia con la semilla del viaje.
 */
internal class ConstructorCamara(
    private val escena: Escena,
    plan: PlanGuion,
    private val perfil: PerfilFormato,
    private val fps: Int,
    private val azar: Random,
) {
    private val ruta = escena.ruta
    private val terreno = escena.terreno
    private val reparto = plan.reparto
    private val pesos = plan.pesos
    private val ventanas = plan.ventanas
    private val duracion = reparto.duracionS
    private val fotogramas = (duracion * fps).roundToInt() + 1

    fun construir(): Trayectoria {
        val tau = DoubleArray(fotogramas) { it.toDouble() / fps }
        val s = DoubleArray(fotogramas) { reparto.distanciaEn(tau[it]) }
        val planos = List(fotogramas) { ventanaEn(tau[it])?.plano ?: TipoPlano.PERSECUCION }
        val crudo = List(fotogramas) { parametros(tau[it], s[it], ventanaEn(tau[it])) }

        val sigma = SIGMA_TRANSICION_S * fps
        val acimut = desenrollar(crudo.map { it.acimut })
        val acimutFinal =
            Filtros.limitarPaso(Filtros.gaussiano(acimut, sigma), GIRO_MAX_GRADOS_S * MARGEN_LIMITE / fps)
        val suave =
            Filtros
                .gaussiano(DoubleArray(fotogramas) { ln(crudo[it].distancia) }, sigma)
                .map { max(exp(it), DISTANCIA_MIN_M) }
        val adelanto = Filtros.gaussiano(DoubleArray(fotogramas) { crudo[it].adelanto }, sigma)
        val fov = Filtros.gaussiano(DoubleArray(fotogramas) { crudo[it].fov }, sigma)
        val elevacion = Filtros.gaussiano(DoubleArray(fotogramas) { crudo[it].elevacion }, sigma)

        val coche = List(fotogramas) { punto(s[it]) }
        val objetivo = List(fotogramas) { punto((s[it] + adelanto[it]).coerceIn(0.0, ruta.largoM)) }
        val huecos = DoubleArray(fotogramas) { minOf(escena.huecoZona(coche[it]), escena.huecoZona(objetivo[it])) }
        val ajuste =
            EncuadreBajo(terreno, fps, fotogramas)
                .buscar(planos, elevacion, Encuadre(objetivo, coche, acimutFinal, suave))
        val alejada = List(fotogramas) { suave[it] * ajuste.factor[it] }
        val acimutCamara =
            Filtros.limitarPaso(
                DoubleArray(fotogramas) { acimutFinal[it] + ajuste.desvio[it] },
                GIRO_MAX_GRADOS_S * MARGEN_LIMITE / fps,
            )
        val exento = List(fotogramas) { Privacidad.exento(planos[it], alejada[it]) }
        val distancia =
            List(fotogramas) {
                val tope = Privacidad.distanciaMaxima(huecos[it], fov[it], perfil)
                if (exento[it]) alejada[it] else min(alejada[it], tope)
            }
        val privadas =
            DoubleArray(fotogramas) {
                if (exento[it]) 0.0 else Privacidad.elevacionMinima(huecos[it], distancia[it], fov[it], perfil)
            }
        val encuadre = Encuadre(objetivo, coche, acimutCamara, distancia)
        val elevacionFinal = elevacionDespejada(elevacion, privadas, encuadre)
        val camaras =
            List(fotogramas) { n ->
                val pos = terreno.posicionCamara(objetivo[n], acimutCamara[n], distancia[n], elevacionFinal[n])
                val suelo = terreno.maximoEnRadio(pos.x, pos.y) + terreno.holguraSueloM
                Camara(
                    posicion = if (pos.z < suelo) pos.copy(z = suelo) else pos,
                    objetivo = objetivo[n],
                    alabeoGrados = 0.0,
                    campoVisionGrados = fov[n],
                )
            }
        val alabeo = alabeos(tau, s, sigma)
        return Trayectoria(tau, s, coche, planos, camaras.mapIndexed { n, c -> c.copy(alabeoGrados = alabeo[n]) })
    }

    private fun ventanaEn(tau: Double): Ventana? =
        ventanas.firstOrNull { tau >= it.desde && (tau < it.hasta || it.hasta >= duracion) }

    private fun punto(s: Double): Vec3 {
        val x = ruta.xEn(s)
        val y = ruta.yEn(s)
        return Vec3(x, y, terreno.altura(x, y) + ALTURA_COCHE_M)
    }

    /** Rumbo de la ruta medido sobre una cuerda de [CORDA_RUMBO_M] metros hacia delante (o hacia atrás al final). */
    private fun rumboCuerda(s: Double): Double {
        val a = min(s, max(0.0, ruta.largoM - CORDA_RUMBO_M))
        val b = min(ruta.largoM, a + CORDA_RUMBO_M)
        return Math.toDegrees(atan2(ruta.xEn(b) - ruta.xEn(a), ruta.yEn(b) - ruta.yEn(a)))
    }

    private fun parametros(
        tau: Double,
        s: Double,
        ventana: Ventana?,
    ): Parametros {
        if (ventana == null) return persecucion(tau, s)
        val k = perfil.escalaDistancia
        val f = perfil.escalaFov
        return when (ventana.plano) {
            TipoPlano.DESPEGUE -> {
                val p = ventana.progreso(tau)
                Parametros(
                    rumboCuerda(s) + MEDIA_VUELTA,
                    Filtros.mezcla(DESPEGUE_D0, DESPEGUE_D1, p) * k,
                    Filtros.mezcla(DESPEGUE_E0, DESPEGUE_E1, p),
                    0.0,
                    FOV_DESPEGUE * f,
                )
            }

            TipoPlano.ORBITA -> {
                val p = ventana.progreso(tau)
                Parametros(
                    ruta.rumboEn(ventana.sCentro) + MEDIA_VUELTA + ventana.signo * ventana.barrido * p,
                    ventana.distanciaM * k,
                    ORBITA_E,
                    0.0,
                    FOV_ORBITA * f,
                )
            }

            TipoPlano.LATERAL -> {
                Parametros(
                    rumboCuerda(s) + MEDIA_VUELTA + ventana.signo * ventana.barrido,
                    ventana.distanciaM * k,
                    LATERAL_E,
                    0.0,
                    FOV_LATERAL * f,
                )
            }

            TipoPlano.CENITAL -> {
                Parametros(rumboCuerda(s) + MEDIA_VUELTA, CENITAL_D * k, CENITAL_E, 0.0, FOV_CENITAL * f)
            }

            TipoPlano.GENERAL -> {
                Parametros(rumboHaciaLoQueQueda(s), GENERAL_D * k, GENERAL_E, 0.0, FOV_GENERAL * f)
            }

            TipoPlano.LLEGADA -> {
                val p = ventana.progreso(tau)
                Parametros(
                    ruta.rumboEn(ventana.sCentro) + MEDIA_VUELTA + ventana.signo * ventana.barrido * p,
                    exp(Filtros.mezcla(ln(LLEGADA_D0), ln(LLEGADA_D1), p)) * k,
                    Filtros.mezcla(LLEGADA_E0, LLEGADA_E1, p),
                    0.0,
                    FOV_LLEGADA * f,
                )
            }

            TipoPlano.PERSECUCION -> {
                persecucion(tau, s)
            }
        }
    }

    private fun persecucion(
        tau: Double,
        s: Double,
    ): Parametros {
        val enTramo = ruta.interpolar(pesos.mascaraTramo, s)
        val velocidad = (ruta.velocidadEn(s) / VELOCIDAD_REFERENCIA_MS).coerceIn(0.0, 1.0)
        val libre = Filtros.mezcla(PERSECUCION_D_BAJA, PERSECUCION_D_ALTA, velocidad)
        val distancia = Filtros.mezcla(libre, PERSECUCION_D_TRAMO, enTramo) * perfil.escalaDistancia
        val adelanto = min(reparto.distanciaEn(tau + ADELANTO_S) - s, ADELANTO_MAX_FRACCION * distancia)
        return Parametros(
            rumboCuerda(s) + MEDIA_VUELTA,
            distancia,
            Filtros.mezcla(PERSECUCION_E, PERSECUCION_E_TRAMO, enTramo),
            max(adelanto, 0.0),
            FOV_PERSECUCION * perfil.escalaFov,
        )
    }

    /** Acimut de la cámara para mirar hacia la ruta que queda: en la dirección opuesta, del centro de lo que falta. */
    private fun rumboHaciaLoQueQueda(s: Double): Double {
        val resto = ruta.largoM - s
        if (resto < CORDA_RUMBO_M) return rumboCuerda(s) + MEDIA_VUELTA
        val centro = s + resto / 2.0
        return Math.toDegrees(atan2(ruta.xEn(s) - ruta.xEn(centro), ruta.yEn(s) - ruta.yEn(centro)))
    }

    /** Hace continua una serie de ángulos: cada valor se lleva a la vuelta más cercana al anterior. */
    private fun desenrollar(angulos: List<Double>): DoubleArray {
        val salida = DoubleArray(angulos.size)
        for (i in angulos.indices) {
            salida[i] =
                if (i == 0) {
                    angulos[0]
                } else {
                    angulos[i] + VUELTA * ((salida[i - 1] - angulos[i]) / VUELTA).roundToInt()
                }
        }
        return salida
    }

    /**
     * Elevación final: la cinematográfica (suavizada), la mínima que despeja el relieve o la que exige la privacidad
     * ([privadas]), la que sea mayor, con la envolvente anticipada, el límite de inclinación y hasta
     * [PASADAS_REPARACION] pasadas que comprueban de nuevo. Todo son cotas inferiores y el límite de inclinación solo
     * sube, así que ninguna se incumple.
     */
    private fun elevacionDespejada(
        cinematica: DoubleArray,
        privadas: DoubleArray,
        e: Encuadre,
    ): DoubleArray {
        val requerida =
            DoubleArray(fotogramas) {
                terreno.elevacionMinima(e.objetivo[it], e.coche[it], e.acimut[it], e.distancia[it])
            }
        val radio = (VENTANA_ANTICIPACION_S * fps).roundToInt()
        val envolvente =
            Filtros.gaussiano(Filtros.maximoDeslizante(requerida, radio), SIGMA_ENVOLVENTE_S * fps)
        val base =
            DoubleArray(fotogramas) {
                val deseada = cinematica[it].coerceIn(ELEVACION_MIN_GRADOS, ELEVACION_MAX_GRADOS)
                maxOf(deseada, envolvente[it], requerida[it], privadas[it])
            }
        val paso = INCLINACION_MAX_GRADOS_S * MARGEN_LIMITE / fps
        var elevacion = Filtros.cotaLipschitz(base, paso)
        repeat(PASADAS_REPARACION) {
            var fallos = 0
            for (n in 0 until fotogramas) {
                val pos = terreno.posicionCamara(e.objetivo[n], e.acimut[n], e.distancia[n], elevacion[n])
                if (!terreno.camaraValida(pos, e.objetivo[n], e.coche[n]) && elevacion[n] < ELEVACION_MAX_GRADOS) {
                    base[n] = min(ELEVACION_MAX_GRADOS, max(base[n], elevacion[n] + SUBIDA_REPARACION_GRADOS))
                    fallos++
                }
            }
            if (fallos > 0) elevacion = Filtros.cotaLipschitz(base, paso)
        }
        return elevacion
    }

    /** Alabeo hacia la curva (≤ [ALABEO_MAX_GRADOS]) más el balanceo de helicóptero (± [BALANCEO_GRADOS]). */
    private fun alabeos(
        tau: DoubleArray,
        s: DoubleArray,
        sigma: Double,
    ): DoubleArray {
        val curva =
            DoubleArray(fotogramas) {
                val delante = ruta.rumboContinuoEn(s[it] + SEMIVENTANA_ALABEO_M)
                val detras = ruta.rumboContinuoEn(s[it] - SEMIVENTANA_ALABEO_M)
                val giro = (delante - detras) / 2.0
                (giro * FACTOR_ALABEO).coerceIn(-ALABEO_MAX_GRADOS, ALABEO_MAX_GRADOS)
            }
        val suave = Filtros.gaussiano(curva, sigma)
        val f1 = BALANCEO_F1_BASE + BALANCEO_F1_RANGO * azar.nextDouble()
        val f2 = BALANCEO_F2_BASE + BALANCEO_F2_RANGO * azar.nextDouble()
        val fase1 = 2.0 * PI * azar.nextDouble()
        val fase2 = 2.0 * PI * azar.nextDouble()
        return DoubleArray(fotogramas) {
            val lento = sin(2.0 * PI * f1 * tau[it] + fase1)
            val rapido = sin(2.0 * PI * f2 * tau[it] + fase2)
            val balanceo = BALANCEO_MEZCLA_1 * lento + BALANCEO_MEZCLA_2 * rapido
            suave[it].coerceIn(-ALABEO_MAX_GRADOS, ALABEO_MAX_GRADOS) + BALANCEO_GRADOS * balanceo
        }
    }
}
