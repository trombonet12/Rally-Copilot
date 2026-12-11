package app.trombito.rallycopilot.motor.perfil

/** Lo que una regla lee del resumen: el valor medido o el dato que falta para poder medirlo. */
internal sealed interface Lectura {
    /** [conseguida] solo se rellena cuando la regla no es un simple «≥ umbral» (o «≤» en las de «como mucho»). */
    class Valor(
        val valor: Double,
        val conseguida: Boolean? = null,
    ) : Lectura

    class Falta(
        val motivo: MotivoBloqueo,
    ) : Lectura
}

internal class Regla(
    val medalla: Medalla,
    val leer: (ResumenConduccion) -> Lectura,
)

private const val PORCIENTO = 100.0
private const val SECUNDARIAS_FRACCION = 0.60
private const val AUTOVIA_FRACCION = 0.40
private const val URBANA_FRACCION = 0.50
private const val FIEL_FRACCION = 0.40
private const val PIE_PLOMO_FRACCION = 0.20f
private const val EJEMPLAR_FRACCION = 0.03f
private const val EXCESO_MEDIO_KMH = 15f
private const val FUERZA_G_LATERAL = 0.6f
private const val VIAJES_HORARIO = 5.0

private fun valor(
    n: Number,
    conseguida: Boolean? = null,
) = Lectura.Valor(n.toDouble(), conseguida)

private fun falta(
    dato: DatoFaltante,
    faltan: Double? = null,
) = Lectura.Falta(MotivoBloqueo(dato, faltan))

/** Trofeo por niveles: bronce, plata y oro con los baremos dados. */
@Suppress("LongParameterList") // un parámetro por dato del catálogo
private fun escalonada(
    id: String,
    nombre: String,
    corto: String,
    descripcion: String,
    categoria: CategoriaVitrina,
    unidad: UnidadMedalla,
    baremos: Baremos,
    leer: (ResumenConduccion) -> Lectura,
) = Regla(Medalla(id, nombre, corto, descripcion, categoria, unidad, baremos = baremos), leer)

/** Etiqueta con un único umbral. */
@Suppress("LongParameterList") // un parámetro por dato del catálogo
private fun etiqueta(
    id: String,
    nombre: String,
    corto: String,
    descripcion: String,
    categoria: CategoriaVitrina,
    unidad: UnidadMedalla,
    umbral: Double,
    sentido: SentidoMedalla = SentidoMedalla.MAYOR,
    picante: Boolean = false,
    leer: (ResumenConduccion) -> Lectura,
) = Regla(
    Medalla(id, nombre, corto, descripcion, categoria, unidad, umbral = umbral, sentido = sentido, picante = picante),
    leer,
)

/** Un porcentaje de los km por vías: falta el dato si no hay vías o hay pocos kilómetros sobre ellas. */
private fun porVia(
    resumen: ResumenConduccion,
    minKm: Double,
    fraccion: (ResumenVias) -> Double,
    fraccionMinima: Double,
): Lectura {
    val vias = resumen.vias
    return when {
        vias == null -> falta(DatoFaltante.VIAS_SIN_INSTALAR)
        vias.kmTotales < minKm -> falta(DatoFaltante.KM_SOBRE_VIAS, minKm - vias.kmTotales)
        else -> fraccion(vias).let { valor(it * PORCIENTO, conseguida = it >= fraccionMinima) }
    }
}

/** El estilo con fuerzas G si hay al menos [Medallas.MIN_KM_ESTILO] km; si no, lo que falta. */
private fun conEstilo(
    resumen: ResumenConduccion,
    leer: (EstiloResumen) -> Lectura,
): Lectura {
    val estilo = resumen.estilo
    return when {
        estilo == null -> falta(DatoFaltante.FUERZAS_G, Medallas.MIN_KM_ESTILO)
        estilo.km < Medallas.MIN_KM_ESTILO -> falta(DatoFaltante.FUERZAS_G, Medallas.MIN_KM_ESTILO - estilo.km)
        else -> leer(estilo)
    }
}

private fun deMedida(
    medida: Double?,
    dato: DatoFaltante,
): Lectura = medida?.let { valor(it) } ?: falta(dato)

private val carretera =
    listOf(
        escalonada(
            "kilometros",
            "Kilómetros",
            "Kilómetros",
            "Asfalto gastado.",
            CategoriaVitrina.CARRETERA,
            UnidadMedalla.KM,
            Baremos(100.0, 500.0, 2_000.0),
        ) { valor(it.kmTotales) },
        escalonada(
            "viaje_largo",
            "Viaje largo",
            "Viaje largo",
            "Ni parar a por gasolina.",
            CategoriaVitrina.CARRETERA,
            UnidadMedalla.KM,
            Baremos(50.0, 100.0, 200.0),
        ) { valor(it.viajeMasLargoKm) },
        escalonada(
            "cazacurvas",
            "Cazacurvas",
            "Cazacurvas",
            "Buscas las revueltas a propósito.",
            CategoriaVitrina.CARRETERA,
            UnidadMedalla.CURVAS,
            Baremos(300.0, 1_500.0, 6_000.0),
        ) { deMedida(it.curvas?.toDouble(), DatoFaltante.CURVAS_SIN_MEDIR) },
        escalonada(
            "horquillas",
            "Horquillas",
            "Horquillas",
            "Cada una, con su punto de morro.",
            CategoriaVitrina.CARRETERA,
            UnidadMedalla.HORQUILLAS,
            Baremos(10.0, 50.0, 100.0),
        ) { deMedida(it.horquillas?.toDouble(), DatoFaltante.CURVAS_SIN_MEDIR) },
        escalonada(
            "explorador",
            "Explorador",
            "Explorador",
            "Solo cuentan las que tienen nombre y número.",
            CategoriaVitrina.CARRETERA,
            UnidadMedalla.CARRETERAS,
            Baremos(10.0, 30.0, 60.0),
        ) { r -> r.vias?.let { valor(it.carreterasConReferencia) } ?: falta(DatoFaltante.VIAS_SIN_INSTALAR) },
        escalonada(
            "record_man",
            "Récord man",
            "Récords",
            "Te ganas a ti mismo.",
            CategoriaVitrina.CARRETERA,
            UnidadMedalla.RECORDS,
            Baremos(1.0, 5.0, 15.0),
        ) { valor(it.records) },
        escalonada(
            "horas_de_vuelo",
            "Horas de vuelo",
            "Horas",
            "El asiento ya tiene tu forma.",
            CategoriaVitrina.CARRETERA,
            UnidadMedalla.HORAS,
            Baremos(5.0, 25.0, 100.0),
        ) { valor(it.horas) },
        escalonada(
            "coleccionista_de_tramos",
            "Coleccionista de tramos",
            "Tramos",
            "Cromos de carretera.",
            CategoriaVitrina.CARRETERA,
            UnidadMedalla.TRAMOS,
            Baremos(3.0, 10.0, 25.0),
        ) { valor(it.tramos) },
    )

private val porVias =
    listOf(
        etiqueta(
            "rey_de_las_secundarias",
            "Rey de las secundarias",
            "Secundarias",
            "Las rectas son para otros.",
            CategoriaVitrina.VIAS,
            UnidadMedalla.PORCIENTO_KM,
            umbral = 60.0,
        ) { porVia(it, Medallas.MIN_KM_VIAS, { v -> v.fraccion(TipoVia.SECUNDARIA) }, SECUNDARIAS_FRACCION) },
        etiqueta(
            "senor_de_la_autovia",
            "Señor de la autovía",
            "Autovía",
            "Piloto automático activado.",
            CategoriaVitrina.VIAS,
            UnidadMedalla.PORCIENTO_KM,
            umbral = 40.0,
        ) { porVia(it, Medallas.MIN_KM_VIAS, { v -> v.fraccion(TipoVia.AUTOVIA) }, AUTOVIA_FRACCION) },
        etiqueta(
            "alcalde_del_barrio",
            "Alcalde del barrio",
            "Barrio",
            "Saludas a todo el mundo.",
            CategoriaVitrina.VIAS,
            UnidadMedalla.PORCIENTO_KM,
            umbral = 50.0,
        ) { porVia(it, Medallas.MIN_KM_VIAS, { v -> v.fraccion(TipoVia.URBANA) }, URBANA_FRACCION) },
        etiqueta(
            "fiel_a_su_carretera",
            "Fiel a su carretera",
            "Fiel",
            "Te la sabes de memoria.",
            CategoriaVitrina.VIAS,
            UnidadMedalla.PORCIENTO_KM,
            umbral = 40.0,
        ) { porVia(it, Medallas.MIN_KM_FIEL, { v -> v.fraccionMasUsada }, FIEL_FRACCION) },
    )

private val porEstilo =
    listOf(
        etiqueta(
            "seda",
            "Seda",
            "Seda",
            "Tus pasajeros no derraman el café.",
            CategoriaVitrina.ESTILO,
            UnidadMedalla.SUAVIDAD,
            umbral = 85.0,
        ) { r -> conEstilo(r) { valor(it.suavidad) } },
        etiqueta(
            "fuerza_g",
            "Fuerza G",
            "Fuerza G",
            "Casi un piloto de verdad.",
            CategoriaVitrina.ESTILO,
            UnidadMedalla.G,
            umbral = 0.6,
        ) { r ->
            r.estilo?.let { valor(it.maxLateralG, conseguida = it.maxLateralG >= FUERZA_G_LATERAL) }
                ?: falta(DatoFaltante.FUERZAS_G)
        },
    )

private val constancia =
    listOf(
        escalonada(
            "constancia",
            "Constancia",
            "Constancia",
            "Una semana sin salir y vuelta a empezar.",
            CategoriaVitrina.CONSTANCIA,
            UnidadMedalla.SEMANAS,
            Baremos(4.0, 12.0, 26.0),
        ) { valor(it.mejorRachaSemanas) },
        escalonada(
            "habitual",
            "Habitual",
            "Habitual",
            "Aquí ya te conocen.",
            CategoriaVitrina.CONSTANCIA,
            UnidadMedalla.VIAJES,
            Baremos(10.0, 50.0, 200.0),
        ) { valor(it.viajes) },
        etiqueta(
            "madrugador",
            "Madrugador",
            "Madrugador",
            "El sol aún no ha llegado.",
            CategoriaVitrina.CONSTANCIA,
            UnidadMedalla.VIAJES,
            umbral = VIAJES_HORARIO,
        ) { valor(it.viajesMadrugada) },
        etiqueta(
            "buho",
            "Búho",
            "Búho",
            "La noche es tuya.",
            CategoriaVitrina.CONSTANCIA,
            UnidadMedalla.VIAJES,
            umbral = VIAJES_HORARIO,
        ) { valor(it.viajesNocturnos) },
    )

private val caracter =
    listOf(
        etiqueta(
            "el_mas_rapido",
            "El más rápido",
            "El más rápido",
            "Aquí no se viene a pasear.",
            CategoriaVitrina.CARACTER,
            UnidadMedalla.KMH_MEDIA,
            umbral = 45.0,
        ) { r ->
            if (r.kmTotales < Medallas.MIN_KM_VELOCIDAD) {
                falta(DatoFaltante.KM_PARA_RITMO, Medallas.MIN_KM_VELOCIDAD - r.kmTotales)
            } else {
                deMedida(r.velocidadMediaKmh, DatoFaltante.KM_PARA_RITMO)
            }
        },
        etiqueta(
            "frenazo",
            "Frenazo",
            "Frenazo",
            "Los frenos te echan de menos.",
            CategoriaVitrina.CARACTER,
            UnidadMedalla.FRENADAS_BRUSCAS,
            umbral = 10.0,
            picante = true,
        ) { r -> conEstilo(r) { deMedida(it.frenadasPor100Km, DatoFaltante.FUERZAS_G) } },
        etiqueta(
            "pie_de_plomo",
            "Pie de plomo",
            "Pie de plomo",
            "El acelerador te quiere.",
            CategoriaVitrina.CARACTER,
            UnidadMedalla.PORCIENTO_SOBRE_LIMITE,
            umbral = 20.0,
            picante = true,
        ) { r ->
            conEstilo(r) {
                valor(it.fraccionSobreLimite * PORCIENTO, conseguida = it.fraccionSobreLimite > PIE_PLOMO_FRACCION)
            }
        },
        etiqueta(
            "kamikaze",
            "Kamikaze",
            "Kamikaze",
            "Las curvas te tienen miedo.",
            CategoriaVitrina.CARACTER,
            UnidadMedalla.CURVAS_BRUSCAS,
            umbral = 15.0,
            picante = true,
        ) { r -> conEstilo(r) { deMedida(it.curvasPor100Km, DatoFaltante.FUERZAS_G) } },
        etiqueta(
            "cohete",
            "Cohete",
            "Cohete",
            "Del semáforo, a la luna.",
            CategoriaVitrina.CARACTER,
            UnidadMedalla.ACELERACIONES_BRUSCAS,
            umbral = 10.0,
            picante = true,
        ) { r -> conEstilo(r) { deMedida(it.aceleracionesPor100Km, DatoFaltante.FUERZAS_G) } },
        etiqueta(
            "exceso_de_velocidad",
            "Exceso de velocidad",
            "Exceso",
            "Con cariño, pero te pasas.",
            CategoriaVitrina.CARACTER,
            UnidadMedalla.KMH_EXCESO,
            umbral = 15.0,
            picante = true,
        ) { r ->
            conEstilo(r) {
                val pasa = it.fraccionSobreLimite > 0f
                valor(if (pasa) it.excesoMedioKmh else 0f, conseguida = pasa && it.excesoMedioKmh >= EXCESO_MEDIO_KMH)
            }
        },
        etiqueta(
            "ciudadano_ejemplar",
            "Ciudadano ejemplar",
            "Ejemplar",
            "La DGT te adora.",
            CategoriaVitrina.CARACTER,
            UnidadMedalla.PORCIENTO_SOBRE_LIMITE,
            umbral = 3.0,
            sentido = SentidoMedalla.MENOR,
        ) { r ->
            conEstilo(r) {
                valor(it.fraccionSobreLimite * PORCIENTO, conseguida = it.fraccionSobreLimite <= EJEMPLAR_FRACCION)
            }
        },
    )

/** Las reglas del catálogo en el orden en que se enseñan: Carretera, Vías, Estilo, Constancia y Carácter. */
internal object CatalogoMedallas {
    val reglas: List<Regla> = carretera + porVias + porEstilo + constancia + caracter
}
