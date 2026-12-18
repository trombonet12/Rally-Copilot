package app.trombito.rallycopilot.motor.perfil

import app.trombito.rallycopilot.motor.analisis.CategoriaHito
import app.trombito.rallycopilot.motor.analisis.Hito
import kotlin.math.ceil

/** Nivel de un trofeo por escalones: bronce, plata u oro. */
enum class NivelMedalla { BRONCE, PLATA, ORO }

/** Estante de la vitrina donde vive un trofeo, en el orden en que se enseñan. [CARACTER] son etiquetas, no trofeos. */
enum class CategoriaVitrina { CARRETERA, VIAS, ESTILO, CONSTANCIA, CARACTER }

/** Qué mide un trofeo: la interfaz la traduce a texto («km», «viajes», «% de km»…). */
enum class UnidadMedalla {
    KM,
    HORAS,
    VIAJES,
    TRAMOS,
    RECORDS,
    SEMANAS,
    CARRETERAS,
    CURVAS,
    HORQUILLAS,

    /** Porcentaje de los kilómetros por un tipo de vía. */
    PORCIENTO_KM,

    /** Porcentaje del tiempo por encima del límite. */
    PORCIENTO_SOBRE_LIMITE,

    /** Velocidad media del viaje. */
    KMH_MEDIA,

    /** Exceso medio cuando te pasas del límite. */
    KMH_EXCESO,
    SUAVIDAD,

    /** Fuerza lateral máxima. */
    G,

    /** Curvas bruscas por 100 km. */
    CURVAS_BRUSCAS,

    /** Frenadas bruscas por 100 km. */
    FRENADAS_BRUSCAS,

    /** Aceleraciones bruscas por 100 km. */
    ACELERACIONES_BRUSCAS,
}

/** Si una etiqueta se gana con «al menos» ([MAYOR]) o «como mucho» ([MENOR]) el umbral. */
enum class SentidoMedalla { MAYOR, MENOR }

/** Los tres umbrales de un trofeo por niveles, en la unidad de la medalla: cada uno mayor que el anterior. */
data class Baremos(
    val bronce: Double,
    val plata: Double,
    val oro: Double,
) {
    init {
        require(bronce < plata && plata < oro) { "Los baremos deben crecer: $bronce, $plata, $oro" }
    }

    fun de(nivel: NivelMedalla): Double =
        when (nivel) {
            NivelMedalla.BRONCE -> bronce
            NivelMedalla.PLATA -> plata
            NivelMedalla.ORO -> oro
        }
}

/** Qué dato falta para poder evaluar un trofeo. */
enum class DatoFaltante {
    /** Hacen falta kilómetros con el acelerómetro (fuerzas G). */
    FUERZAS_G,

    /** Los datos de carreteras de la región no están instalados. */
    VIAS_SIN_INSTALAR,

    /** Hacen falta kilómetros sobre vías conocidas. */
    KM_SOBRE_VIAS,

    /** Hacen falta kilómetros totales para medir el ritmo. */
    KM_PARA_RITMO,

    /** Las curvas no se han medido todavía. */
    CURVAS_SIN_MEDIR,
}

/** Por qué un trofeo no se puede evaluar: el [dato] que falta y, si se sabe, cuántos km [faltan] para tenerlo. */
data class MotivoBloqueo(
    val dato: DatoFaltante,
    val faltan: Double? = null,
)

/**
 * Un trofeo del catálogo. [id] es estable (clave del icono), [nombre] el completo y [corto] el de los estantes;
 * [descripcion] es solo una frase con humor (los umbrales son datos).
 *
 * Con [baremos] es un trofeo por niveles (bronce, plata y oro); sin ellos es una etiqueta con un único [umbral] y su
 * [sentido]. [picante] marca las etiquetas de conducción atrevida (franja roja). Los de la categoría
 * [CategoriaVitrina.CARACTER] son etiquetas de carácter: se cuentan aparte y no puntúan para «completar».
 */
@Suppress("LongParameterList") // un parámetro por dato del catálogo
data class Medalla(
    val id: String,
    val nombre: String,
    val corto: String,
    val descripcion: String,
    val categoria: CategoriaVitrina,
    val unidad: UnidadMedalla,
    val baremos: Baremos? = null,
    val umbral: Double? = null,
    val sentido: SentidoMedalla = SentidoMedalla.MAYOR,
    val picante: Boolean = false,
) {
    init {
        require((baremos == null) != (umbral == null)) { "$id: o baremos o umbral, no los dos ni ninguno" }
    }

    /** Si tiene bronce, plata y oro. */
    val porNiveles: Boolean get() = baremos != null

    val esCaracter: Boolean get() = categoria == CategoriaVitrina.CARACTER
}

/**
 * Estado de un trofeo: [conseguida] y, si es por niveles y está conseguida, su [nivel]; el [valor] actual (null si no
 * se puede evaluar), el [siguiente] nivel (null en el oro y en las etiquetas), el [progreso] 0..1 hacia él (o hacia el
 * umbral de una etiqueta; 1 si ya no hay más), las [fechas] en que se alcanzó cada nivel (solo las que se pueden
 * deducir) y, si faltan datos, el [motivoBloqueo]. [ritmoSemanal] es lo que sube el valor por semana (null si no se
 * sabe).
 */
data class EstadoMedalla(
    val medalla: Medalla,
    val conseguida: Boolean,
    val nivel: NivelMedalla? = null,
    val valor: Double? = null,
    val siguiente: NivelMedalla? = null,
    val progreso: Double = 0.0,
    val fechas: Map<NivelMedalla, Long> = emptyMap(),
    val motivoBloqueo: MotivoBloqueo? = null,
    val ritmoSemanal: Double? = null,
) {
    /** Los tres umbrales de un trofeo por niveles; null en una etiqueta. */
    val baremos: Baremos? get() = medalla.baremos

    /** El umbral de una etiqueta; null en un trofeo por niveles. */
    val umbral: Double? get() = medalla.umbral

    /** Faltan datos para evaluarlo: se enseña con candado. */
    val bloqueada: Boolean get() = motivoBloqueo != null

    /** Lo que falta (en la unidad de la medalla) para el siguiente nivel o el umbral; null si no hay más ni valor. */
    val faltan: Double?
        get() {
            val actual = valor ?: return null
            val baremos = medalla.baremos
            return when {
                baremos != null -> siguiente?.let { (baremos.de(it) - actual).coerceAtLeast(0.0) }
                conseguida -> null
                medalla.sentido == SentidoMedalla.MAYOR -> ((medalla.umbral ?: 0.0) - actual).coerceAtLeast(0.0)
                else -> (actual - (medalla.umbral ?: 0.0)).coerceAtLeast(0.0)
            }
        }

    /** Semanas que tardarás en subir de nivel con tu [ritmoSemanal]; null sin ritmo, sin siguiente o «como mucho». */
    val semanasHastaSiguiente: Int?
        get() {
            val ritmo = ritmoSemanal?.takeIf { it > 0.0 } ?: return null
            if (medalla.sentido == SentidoMedalla.MENOR) return null
            return faltan?.let { ceil(it / ritmo).toInt().coerceAtLeast(1) }
        }

    /** La fecha en que se consiguió el nivel actual, si se sabe. */
    val fechaActual: Long? get() = nivel?.let { fechas[it] }
}

/**
 * Estilo de conducción de todos los viajes, tal como lo necesitan las medallas. Las cifras por 100 km son null si
 * hay menos de un kilómetro (ver [Medallas.MIN_KM_ESTILO] para el mínimo de las medallas).
 */
data class EstiloResumen(
    val km: Double,
    val suavidad: Int,
    val maxLateralG: Float,
    val maxFrenadaG: Float,
    val maxAceleracionG: Float,
    val frenadasPor100Km: Double?,
    val aceleracionesPor100Km: Double?,
    val curvasPor100Km: Double?,
    /** Fracción (0–1) del tiempo con límite conocido por encima del límite + margen. */
    val fraccionSobreLimite: Float,
    val excesoMedioKmh: Float,
)

/**
 * Resumen de estadísticas del piloto sobre el que se evalúan las medallas. Lo que no se ha podido medir es null (o 0
 * en los contadores): el trofeo que lo necesita sale con candado y dice qué falta.
 */
data class ResumenConduccion(
    val kmTotales: Double,
    val viajes: Int,
    /** Horas de viaje (de la salida a la llegada de cada uno). */
    val horas: Double,
    /** Por dónde se conduce; null sin vías instaladas. */
    val vias: ResumenVias? = null,
    /** Tramos guardados y récords batidos. */
    val tramos: Int = 0,
    val records: Int = 0,
    /** Curvas tomadas en total; null si no se midieron. */
    val curvas: Int? = null,
    /** Horquillas tomadas en total; null si no se midieron. */
    val horquillas: Int? = null,
    /** Carreteras distintas contando las calles; el trofeo Explorador usa solo las que tienen referencia (`vias`). */
    val carreterasDistintas: Int? = null,
    val mejorRachaSemanas: Int = 0,
    val viajeMasLargoKm: Double = 0.0,
    val viajesMadrugada: Int = 0,
    val viajesNocturnos: Int = 0,
    /** Estilo con fuerzas G; null si aún no hay datos del acelerómetro. */
    val estilo: EstiloResumen? = null,
    /** Cuánto sube cada trofeo por semana según las últimas 12 (por id de medalla); sin entrada, no hay proyección. */
    val ritmoSemanal: Map<String, Double> = emptyMap(),
    /** Lo acumulado por trofeo (por id) en cada fecha (epoch ms), en orden: de ahí salen las fechas de los niveles. */
    val historial: Map<String, List<Pair<Long, Double>>> = emptyMap(),
) {
    /** Velocidad media (km/h) de los viajes, con las paradas; null sin horas. */
    val velocidadMediaKmh: Double? get() = if (horas > 0.0) kmTotales / horas else null
}

/**
 * Catálogo de trofeos y sus reglas, puras y deterministas (los umbrales viven en cada [Medalla], no en su texto).
 * Estantes: Carretera, Vías, Estilo, Constancia y Carácter (etiquetas). Reglas con letra pequeña:
 *
 * - **Explorador** cuenta solo carreteras con referencia (Ma-10…), no calles.
 * - **Vías** pide al menos [MIN_KM_VIAS] km sobre vías conocidas (Fiel a su carretera, [MIN_KM_FIEL]).
 * - **Estilo** pide al menos [MIN_KM_ESTILO] km con fuerzas G (Fuerza G se evalúa con cualquier cantidad).
 * - **El más rápido** pide [MIN_KM_VELOCIDAD] km y es una etiqueta de carácter: la velocidad nunca puntúa.
 * - Las fechas de cada nivel salen de los hitos de la temporada cuando su umbral coincide con el baremo.
 */
object Medallas {
    const val MIN_KM_ESTILO = 20.0
    const val MIN_KM_VIAS = 20.0
    const val MIN_KM_FIEL = 30.0
    const val MIN_KM_VELOCIDAD = 50.0

    /** Hito de la temporada que da la fecha de cada nivel de estos trofeos (si el umbral del hito coincide). */
    private val HITO_DE: Map<String, CategoriaHito> =
        mapOf(
            "kilometros" to CategoriaHito.KM,
            "horquillas" to CategoriaHito.HORQUILLAS,
            "constancia" to CategoriaHito.RACHA,
        )

    /** Todas las medallas del catálogo (conseguidas o no), en el orden en que se enseñan. */
    val todas: List<Medalla> get() = CatalogoMedallas.reglas.map { it.medalla }

    /**
     * Las medallas con el [resumen], siempre todas y en el orden del catálogo: las que no se pueden evaluar salen con
     * su [EstadoMedalla.motivoBloqueo]. [hitos] da la fecha de cada nivel cuando coincide con uno de sus umbrales.
     */
    fun evaluar(
        resumen: ResumenConduccion,
        hitos: List<Hito> = emptyList(),
    ): List<EstadoMedalla> =
        CatalogoMedallas.reglas.map { regla ->
            val ritmo = resumen.ritmoSemanal[regla.medalla.id]
            when (val lectura = regla.leer(resumen)) {
                is Lectura.Falta -> {
                    EstadoMedalla(regla.medalla, false, motivoBloqueo = lectura.motivo)
                }

                is Lectura.Valor -> {
                    estado(regla.medalla, lectura, hitos, resumen.historial[regla.medalla.id].orEmpty())
                        .copy(ritmoSemanal = ritmo)
                }
            }
        }

    private fun estado(
        medalla: Medalla,
        lectura: Lectura.Valor,
        hitos: List<Hito>,
        historial: List<Pair<Long, Double>>,
    ): EstadoMedalla {
        val baremos = medalla.baremos
        return if (baremos != null) {
            porNiveles(medalla, baremos, lectura.valor, hitos, historial)
        } else {
            etiqueta(medalla, lectura)
        }
    }

    private fun porNiveles(
        medalla: Medalla,
        baremos: Baremos,
        valor: Double,
        hitos: List<Hito>,
        historial: List<Pair<Long, Double>>,
    ): EstadoMedalla {
        val nivel = NivelMedalla.entries.lastOrNull { valor >= baremos.de(it) }
        val siguiente = if (nivel == null) NivelMedalla.BRONCE else NivelMedalla.entries.getOrNull(nivel.ordinal + 1)
        val progreso =
            if (siguiente == null) {
                1.0
            } else {
                val desde = nivel?.let { baremos.de(it) } ?: 0.0
                ((valor - desde) / (baremos.de(siguiente) - desde)).coerceIn(0.0, 1.0)
            }
        return EstadoMedalla(
            medalla = medalla,
            conseguida = nivel != null,
            nivel = nivel,
            valor = valor,
            siguiente = siguiente,
            progreso = progreso,
            fechas = fechasDe(medalla, baremos, hitos, historial),
        )
    }

    private fun etiqueta(
        medalla: Medalla,
        lectura: Lectura.Valor,
    ): EstadoMedalla {
        val umbral = checkNotNull(medalla.umbral)
        val mayor = medalla.sentido == SentidoMedalla.MAYOR
        val conseguida = lectura.conseguida ?: if (mayor) lectura.valor >= umbral else lectura.valor <= umbral
        val acercamiento =
            when {
                conseguida -> 1.0
                mayor -> lectura.valor / umbral
                else -> umbral / lectura.valor
            }
        val progreso = if (conseguida) 1.0 else acercamiento.coerceIn(0.0, SIN_LOGRAR_MAXIMO)
        return EstadoMedalla(medalla, conseguida, valor = lectura.valor, progreso = progreso)
    }

    /**
     * La fecha de cada nivel ya alcanzado: la del primer punto del [historial] que llega al baremo y, sin historial,
     * la del hito de la temporada cuyo umbral coincide con él.
     */
    private fun fechasDe(
        medalla: Medalla,
        baremos: Baremos,
        hitos: List<Hito>,
        historial: List<Pair<Long, Double>>,
    ): Map<NivelMedalla, Long> {
        val categoria = HITO_DE[medalla.id]
        return buildMap {
            NivelMedalla.entries.forEach { nivel ->
                val baremo = baremos.de(nivel)
                val fecha =
                    historial.firstOrNull { it.second >= baremo }?.first
                        ?: categoria?.let { c ->
                            hitos.firstOrNull { it.categoria == c && it.umbral.toDouble() == baremo }?.conseguidoMs
                        }
                if (fecha != null) put(nivel, fecha)
            }
        }
    }

    /** Una etiqueta sin conseguir nunca llega al 100 %: la barra llena sería una promesa rota. */
    private const val SIN_LOGRAR_MAXIMO = 0.99
}
