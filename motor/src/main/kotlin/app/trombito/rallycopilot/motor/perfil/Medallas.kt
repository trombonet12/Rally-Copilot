package app.trombito.rallycopilot.motor.perfil

/** Nivel de una medalla por escalones: bronce, plata u oro. */
enum class NivelMedalla { BRONCE, PLATA, ORO }

/**
 * Una medalla del catálogo: [id] estable (clave del icono), [nombre] y [descripcion] con el tono de la app, y la [pista]
 * de cómo conseguirla. [porNiveles] si tiene bronce, plata y oro (la descripción dice los umbrales).
 */
data class Medalla(
    val id: String,
    val nombre: String,
    val descripcion: String,
    val pista: String,
    val porNiveles: Boolean = false,
)

/** Estado de una medalla evaluable: [conseguida] y, si es [Medalla.porNiveles] y está conseguida, su [nivel]. */
data class EstadoMedalla(
    val medalla: Medalla,
    val conseguida: Boolean,
    val nivel: NivelMedalla? = null,
)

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
 * en los contadores): la medalla que lo necesita no se evalúa y no aparece.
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
    val carreterasDistintas: Int? = null,
    val mejorRachaSemanas: Int = 0,
    val viajeMasLargoKm: Double = 0.0,
    val viajesMadrugada: Int = 0,
    val viajesNocturnos: Int = 0,
    /** Estilo con fuerzas G; null si aún no hay datos del acelerómetro. */
    val estilo: EstiloResumen? = null,
) {
    /** Velocidad media (km/h) de los viajes, con las paradas; null sin horas. */
    val velocidadMediaKmh: Double? get() = if (horas > 0.0) kmTotales / horas else null
}

/**
 * Catálogo de medallas y sus reglas, puras y deterministas. Cada una devuelve null (no se evalúa: falta el dato) o si
 * está conseguida y con qué nivel. Umbrales (todos «≥» salvo los marcados):
 *
 * - **Por recorrido total** (nivel bronce / plata / oro): Kilómetros 100 / 500 / 2 000 km; Horas de vuelo 5 / 25 /
 *   100 h; Habitual 10 / 50 / 200 viajes; Coleccionista de tramos 3 / 10 / 25 tramos; Récord man 1 / 5 / 15 récords;
 *   Constancia 4 / 12 / 26 semanas seguidas; Viaje largo 50 / 100 / 200 km en un viaje; Explorador 10 / 30 / 60
 *   carreteras; Cazacurvas 300 / 1 500 / 6 000 curvas; El más rápido 45 / 55 / 65 km/h de media (mín. 50 km).
 * - **Por tipo de vía** (con al menos 20 km sobre vías conocidas): Rey de las secundarias 60 % de los km en
 *   secundarias; Señor de la autovía 40 % en autovías; Alcalde del barrio 50 % en urbanas; Fiel a su carretera 40 % en
 *   una misma carretera (mín. 30 km).
 * - **Estilo** (con al menos 20 km de estilo): Pie de plomo más del 20 % del tiempo sobre el límite (estricto);
 *   Ciudadano ejemplar 3 % o menos; Exceso de velocidad 15 km/h de exceso medio cuando te pasas; Seda suavidad 85;
 *   Kamikaze 15 curvas bruscas por 100 km; Frenazo 10 frenadas bruscas por 100 km; Cohete 10 aceleraciones bruscas por
 *   100 km; Fuerza G pico lateral 0,6 g.
 * - **Horario**: Madrugador 5 viajes que salen entre las 05:00 y las 07:59; Búho 5 que salen entre las 22:00 y las
 *   04:59.
 */
object Medallas {
    const val MIN_KM_ESTILO = 20.0
    const val MIN_KM_VIAS = 20.0
    const val MIN_KM_FIEL = 30.0
    const val MIN_KM_VELOCIDAD = 50.0

    private const val SECUNDARIAS_FRACCION = 0.60
    private const val AUTOVIA_FRACCION = 0.40
    private const val URBANA_FRACCION = 0.50
    private const val FIEL_FRACCION = 0.40
    private const val PIE_PLOMO_FRACCION = 0.20f
    private const val EJEMPLAR_FRACCION = 0.03f
    private const val EXCESO_MEDIO_KMH = 15f
    private const val SEDA_SUAVIDAD = 85
    private const val KAMIKAZE_POR_100 = 15.0
    private const val FRENAZO_POR_100 = 10.0
    private const val COHETE_POR_100 = 10.0
    private const val FUERZA_G_LATERAL = 0.6f
    private const val VIAJES_HORARIO = 5

    private class Resultado(
        val conseguida: Boolean,
        val nivel: NivelMedalla? = null,
    )

    private class Regla(
        val medalla: Medalla,
        val evaluar: (ResumenConduccion) -> Resultado?,
    )

    private fun si(cumple: Boolean?): Resultado? = cumple?.let { Resultado(it) }

    private fun escalones(
        valor: Double?,
        bronce: Double,
        plata: Double,
        oro: Double,
    ): Resultado? {
        if (valor == null) return null
        val nivel =
            when {
                valor >= oro -> NivelMedalla.ORO
                valor >= plata -> NivelMedalla.PLATA
                valor >= bronce -> NivelMedalla.BRONCE
                else -> null
            }
        return Resultado(nivel != null, nivel)
    }

    private fun escalones(
        valor: Int?,
        bronce: Int,
        plata: Int,
        oro: Int,
    ): Resultado? = escalones(valor?.toDouble(), bronce.toDouble(), plata.toDouble(), oro.toDouble())

    private fun escalonada(
        id: String,
        nombre: String,
        descripcion: String,
        pista: String,
        evaluar: (ResumenConduccion) -> Resultado?,
    ) = Regla(Medalla(id, nombre, descripcion, pista, porNiveles = true), evaluar)

    private fun simple(
        id: String,
        nombre: String,
        descripcion: String,
        pista: String,
        evaluar: (ResumenConduccion) -> Resultado?,
    ) = Regla(Medalla(id, nombre, descripcion, pista), evaluar)

    /** Fracción de los km en [tipo] (null sin vías o con menos de [MIN_KM_VIAS] km sobre vías conocidas). */
    private fun fraccionVia(
        resumen: ResumenConduccion,
        tipo: TipoVia,
    ): Double? = resumen.vias?.takeIf { it.kmTotales >= MIN_KM_VIAS }?.fraccion(tipo)

    private fun estilo(resumen: ResumenConduccion): EstiloResumen? = resumen.estilo?.takeIf { it.km >= MIN_KM_ESTILO }

    private val recorrido =
        listOf(
            escalonada(
                "kilometros",
                "Kilómetros",
                "Asfalto gastado: bronce 100 km, plata 500 km, oro 2.000 km.",
                "Suma 100 km para el bronce.",
            ) { escalones(it.kmTotales, 100.0, 500.0, 2_000.0) },
            escalonada(
                "horas_de_vuelo",
                "Horas de vuelo",
                "Tiempo al volante: bronce 5 h, plata 25 h, oro 100 h.",
                "Pasa 5 horas al volante para el bronce.",
            ) { escalones(it.horas.takeIf { h -> h > 0.0 }, 5.0, 25.0, 100.0) },
            escalonada(
                "habitual",
                "Habitual",
                "Aquí ya te conocen: bronce 10 viajes, plata 50, oro 200.",
                "Haz 10 viajes para el bronce.",
            ) { escalones(it.viajes, 10, 50, 200) },
            escalonada(
                "coleccionista_de_tramos",
                "Coleccionista de tramos",
                "Cromos de carretera: bronce 3 tramos guardados, plata 10, oro 25.",
                "Guarda 3 tramos para el bronce.",
            ) { escalones(it.tramos, 3, 10, 25) },
            escalonada(
                "record_man",
                "Récord man",
                "Te ganas a ti mismo: bronce 1 récord, plata 5, oro 15.",
                "Mejora tu mejor tiempo en un tramo.",
            ) { escalones(it.records, 1, 5, 15) },
            escalonada(
                "constancia",
                "Constancia",
                "Semanas seguidas al volante: bronce 4, plata 12, oro 26.",
                "Sal al menos una vez por semana durante 4 semanas.",
            ) { escalones(it.mejorRachaSemanas, 4, 12, 26) },
            escalonada(
                "viaje_largo",
                "Viaje largo",
                "El viaje más largo de una tirada: bronce 50 km, plata 100 km, oro 200 km.",
                "Haz un viaje de 50 km.",
            ) { escalones(it.viajeMasLargoKm.takeIf { km -> km > 0.0 }, 50.0, 100.0, 200.0) },
            escalonada(
                "explorador",
                "Explorador",
                "Carreteras distintas: bronce 10, plata 30, oro 60.",
                "Conduce por 10 carreteras distintas.",
            ) { escalones(it.carreterasDistintas, 10, 30, 60) },
            escalonada(
                "cazacurvas",
                "Cazacurvas",
                "Curvas tomadas: bronce 300, plata 1.500, oro 6.000.",
                "Toma 300 curvas.",
            ) { escalones(it.curvas, 300, 1_500, 6_000) },
            escalonada(
                "el_mas_rapido",
                "El más rápido",
                "Velocidad media con paradas incluidas: bronce 45 km/h, plata 55, oro 65 (con 50 km o más).",
                "Mantén 45 km/h de media a lo largo de 50 km.",
            ) { r -> escalones(r.velocidadMediaKmh?.takeIf { r.kmTotales >= MIN_KM_VELOCIDAD }, 45.0, 55.0, 65.0) },
        )

    private val porVia =
        listOf(
            simple(
                "rey_de_las_secundarias",
                "Rey de las secundarias",
                "Al menos el 60 % de tus kilómetros por carreteras secundarias. Las rectas son para otros.",
                "Conduce el 60 % de tus km por carreteras secundarias.",
            ) { si(fraccionVia(it, TipoVia.SECUNDARIA)?.let { f -> f >= SECUNDARIAS_FRACCION }) },
            simple(
                "senor_de_la_autovia",
                "Señor de la autovía",
                "Al menos el 40 % de tus kilómetros por autovía. Piloto automático activado.",
                "Conduce el 40 % de tus km por autovías.",
            ) { si(fraccionVia(it, TipoVia.AUTOVIA)?.let { f -> f >= AUTOVIA_FRACCION }) },
            simple(
                "alcalde_del_barrio",
                "Alcalde del barrio",
                "Al menos el 50 % de tus kilómetros por calles urbanas. Saludas a todo el mundo.",
                "Conduce el 50 % de tus km por calles urbanas.",
            ) { si(fraccionVia(it, TipoVia.URBANA)?.let { f -> f >= URBANA_FRACCION }) },
            simple(
                "fiel_a_su_carretera",
                "Fiel a su carretera",
                "Al menos el 40 % de tus kilómetros en una misma carretera. Te la sabes de memoria.",
                "Conduce el 40 % de tus km por una misma carretera (con 30 km o más).",
            ) { r -> si(r.vias?.takeIf { it.kmTotales >= MIN_KM_FIEL }?.let { it.fraccionMasUsada >= FIEL_FRACCION }) },
        )

    private val porEstilo =
        listOf(
            simple(
                "pie_de_plomo",
                "Pie de plomo",
                "Más del 20 % del tiempo por encima del límite. El acelerador te quiere.",
                "Pasa más del 20 % del tiempo por encima del límite.",
            ) { si(estilo(it)?.let { e -> e.fraccionSobreLimite > PIE_PLOMO_FRACCION }) },
            simple(
                "ciudadano_ejemplar",
                "Ciudadano ejemplar",
                "El 3 % o menos del tiempo por encima del límite. La DGT te adora.",
                "Respeta el límite el 97 % del tiempo (con 20 km de estilo).",
            ) { si(estilo(it)?.let { e -> e.fraccionSobreLimite <= EJEMPLAR_FRACCION }) },
            simple(
                "exceso_de_velocidad",
                "Exceso de velocidad",
                "Cuando te pasas del límite, te pasas 15 km/h o más de media. Con cariño, pero te pasas.",
                "Pásate del límite 15 km/h de media.",
            ) { si(estilo(it)?.let { e -> e.fraccionSobreLimite > 0f && e.excesoMedioKmh >= EXCESO_MEDIO_KMH }) },
            simple(
                "seda",
                "Seda",
                "Suavidad de 85 o más. Tus pasajeros no derraman el café.",
                "Conduce con suavidad 85 o más.",
            ) { si(estilo(it)?.let { e -> e.suavidad >= SEDA_SUAVIDAD }) },
            simple(
                "kamikaze",
                "Kamikaze",
                "15 curvas bruscas o más cada 100 km. Las curvas te tienen miedo.",
                "Toma 15 curvas bruscas por cada 100 km.",
            ) { si(estilo(it)?.curvasPor100Km?.let { v -> v >= KAMIKAZE_POR_100 }) },
            simple(
                "frenazo",
                "Frenazo",
                "10 frenadas bruscas o más cada 100 km. Los frenos te echan de menos.",
                "Da 10 frenazos por cada 100 km.",
            ) { si(estilo(it)?.frenadasPor100Km?.let { v -> v >= FRENAZO_POR_100 }) },
            simple(
                "cohete",
                "Cohete",
                "10 aceleraciones bruscas o más cada 100 km. Del semáforo, a la luna.",
                "Da 10 acelerones por cada 100 km.",
            ) { si(estilo(it)?.aceleracionesPor100Km?.let { v -> v >= COHETE_POR_100 }) },
            simple(
                "fuerza_g",
                "Fuerza G",
                "Un pico lateral de 0,6 g o más en una curva. Casi un piloto de verdad.",
                "Saca 0,6 g laterales en una curva.",
            ) { si(it.estilo?.let { e -> e.maxLateralG >= FUERZA_G_LATERAL }) },
        )

    private val porHorario =
        listOf(
            simple(
                "madrugador",
                "Madrugador",
                "5 viajes que salen entre las 05:00 y las 07:59. El sol aún no ha llegado.",
                "Sal de viaje de madrugada, entre las 5 y las 8, cinco veces.",
            ) { si(it.viajesMadrugada >= VIAJES_HORARIO) },
            simple(
                "buho",
                "Búho",
                "5 viajes que salen entre las 22:00 y las 04:59. La noche es tuya.",
                "Sal de viaje de noche, entre las 22 y las 5, cinco veces.",
            ) { si(it.viajesNocturnos >= VIAJES_HORARIO) },
        )

    private val catalogo: List<Regla> = recorrido + porVia + porEstilo + porHorario

    /** Todas las medallas del catálogo (conseguidas o no), en el orden en que se enseñan. */
    val todas: List<Medalla> get() = catalogo.map { it.medalla }

    /**
     * Las medallas evaluables con el [resumen], en el orden del catálogo; las que necesitan un dato que no hay no
     * aparecen. Con un resumen sin viajes no hay ninguna.
     */
    fun evaluar(resumen: ResumenConduccion): List<EstadoMedalla> =
        if (resumen.viajes <= 0) {
            emptyList()
        } else {
            catalogo.mapNotNull { regla ->
                regla.evaluar(resumen)?.let { EstadoMedalla(regla.medalla, it.conseguida, it.nivel) }
            }
        }
}
