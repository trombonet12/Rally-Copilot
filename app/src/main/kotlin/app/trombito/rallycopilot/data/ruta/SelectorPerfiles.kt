package app.trombito.rallycopilot.data.ruta

import app.trombito.rallycopilot.domain.ruta.PerfilRuta
import app.trombito.rallycopilot.motor.ruta.ComparadorRutas
import app.trombito.rallycopilot.motor.ruta.Ruta
import java.util.Locale

/**
 * Una ruta candidata de Valhalla con sus metros «de curvas» ya medidos (`PuntuacionCurvas`), los metros que recorre
 * por vías que Joan ya ha conducido ([conocidosM]; 0 si no hay histórico) y el tiempo que Joan tardaría en hacerla
 * ([tiempoPersonalS]: ritmo histórico por vía, factor personal, esperas de paradas e incidencias de la DGT; por
 * defecto el de Valhalla, sin perfil). [valoracion] desglosa de dónde sale ese tiempo (null sin valorar) y dice si la
 * ruta pasa por una carretera cortada ([cortada]).
 */
internal data class Candidata(
    val ruta: Ruta,
    val curvasM: Double,
    val conocidosM: Double = 0.0,
    val tiempoPersonalS: Double = ruta.tiempoS,
    val valoracion: TiempoRuta? = null,
) {
    val cortada: Boolean get() = valoracion?.cortada == true
}

/**
 * Elige, entre las rutas candidatas de una misma petición, la de cada perfil. Puro: sin motor ni disco.
 *
 * - Rápida: la que Joan haría en menos tiempo ([Candidata.tiempoPersonalS], no el de Valhalla: su ritmo, las esperas
 *   de las paradas y las incidencias de la DGT) entre las que Valhalla da como mucho en [FACTOR_CORDURA] veces la de
 *   referencia (solo para descartar rutas absurdas); solo se aparta de la de referencia si gana al menos un
 *   [MEJORA_PERSONAL_MIN] de tiempo personal (para no cambiar de ruta por ruido). Sin perfil de ritmo es la de
 *   referencia.
 * - Una candidata con una carretera cortada ([Candidata.cortada]) se descarta de todos los perfiles, salvo que no
 *   quede otra (entonces la de siempre sale tal cual).
 * - Curvas ([PerfilRuta.SINUOSA]): la de más metros de curvas entre las que duran como mucho [FACTOR_MAX_CURVAS] veces
 *   la rápida; a igualdad, la más corta de duración.
 * - Equilibrada: entre las que duran como mucho [FACTOR_MAX_EQUILIBRADA] veces la rápida y tienen más curvas que ella,
 *   la de mejor relación metros de curvas ganados / minutos extra (con un mínimo de [MINUTOS_EXTRA_MIN] min en el
 *   divisor, para que una candidata igual de rápida no dé una relación infinita). Si ninguna gana curvas, la rápida.
 *
 * Carreteras conocidas (H24, rehecha en la 2.6.x): una puntuación por fracción conocida, no un filtro. Entre las
 * candidatas que el perfil admite (mismos topes de duración y, en Equilibrada, ganar curvas a la rápida; en Curvas, no
 * tener menos curvas que la de siempre) gana la de menor puntuación
 * `tiempoPersonalS × (1 − [PESO_CONOCIDAS] × fracción conocida)`, con `fracción = conocidosM / longitudM`: una ruta
 * larga no gana por serlo. Solo sustituye a la de siempre (la que se
 * elegiría sin histórico) una candidata con más fracción conocida que ella y puntuación estrictamente menor. Topes de
 * desvío, sobre el tiempo y los km reales (no los bonificados) y en los tres perfiles: como mucho [TOPE_TIEMPO] más de
 * tiempo personal y [TOPE_MINUTOS] min más que la de siempre, y [TOPE_DISTANCIA] más de km. En Rápida, la de siempre es
 * la rápida personal; en Equilibrada y Curvas, la elegida del perfil sin histórico (su propio techo ya es ×1,25 y
 * ×1,6 la rápida de Valhalla: medirlo contra la rápida anularía el perfil).
 *
 * Topes absolutos (decisión de Joan, 2026-12-20): además de su factor, Equilibrada dura como mucho
 * [MINUTOS_MAX_EQUILIBRADA] min más que la rápida de Valhalla y Curvas [MINUTOS_MAX_CURVAS] min más (manda el menor
 * de los dos). En trayectos cortos no cambia nada (30 min × 1,6 = +18 min); en largos evita las vueltas enormes (3 h
 * × 1,6 serían +108 min). Valen también en los reintentos por ruta repetida y en las candidatas conocidas.
 *
 * Por construcción Curvas ≥ Equilibrada ≥ Rápida en metros de curvas.
 *
 * Nunca se enseña la misma ruta dos veces (decisión de Joan, 2026-11-23): «la misma» es por geometría
 * ([ComparadorRutas]), no por igualdad de objetos. Si la elegida de Equilibrada o de Curvas repite la de otro chip
 * anterior, se reintenta con más margen de duración (Equilibrada hasta [FACTOR_MAX_CURVAS], Curvas hasta
 * [FACTOR_MAX_CURVAS_REINTENTO]) excluyendo las repetidas; en Curvas, además, solo con más curvas que la rápida y que
 * Equilibrada (si no, no sería «Curvas»). Si ninguna candidata es distinta, devuelve la de siempre (repetida) y la
 * vista previa oculta ese chip.
 */
@Suppress("TooManyFunctions") // un selector puro: un paso por perfil y por criterio
internal object SelectorPerfiles {
    const val FACTOR_MAX_CURVAS = 1.6
    const val FACTOR_MAX_CURVAS_REINTENTO = 2.0
    const val FACTOR_MAX_EQUILIBRADA = 1.25
    const val MINUTOS_EXTRA_MIN = 0.5

    /** Tope absoluto de Equilibrada: minutos extra como mucho sobre la rápida de Valhalla (además de su factor). */
    const val MINUTOS_MAX_EQUILIBRADA = 15.0

    /** Tope absoluto de Curvas: minutos extra como mucho sobre la rápida de Valhalla (además de su factor). */
    const val MINUTOS_MAX_CURVAS = 30.0

    /**
     * Peso de la fracción conocida en la puntuación: una ruta toda conocida «vale» un 20 % menos de tiempo. Mayor que
     * [TOPE_TIEMPO] a propósito: así el tope de desvío es el que manda y no la puntuación.
     */
    const val PESO_CONOCIDAS = 0.20

    /** Tope de desvío por conocidas: fracción de tiempo personal extra sobre la de siempre. */
    const val TOPE_TIEMPO = 0.15

    /** Tope de desvío por conocidas: minutos extra como mucho sobre la de siempre (el menor de los dos topes manda). */
    const val TOPE_MINUTOS = 8.0

    /** Tope de desvío por conocidas: fracción de km extra sobre la de siempre. */
    const val TOPE_DISTANCIA = 0.25

    /** Tope de cordura: la rápida personal solo se mira entre las de Valhalla de hasta esta razón de duración. */
    const val FACTOR_CORDURA = 1.6

    /** Lo que tiene que ganar una candidata (fracción del tiempo personal de la de referencia) para sustituirla. */
    const val MEJORA_PERSONAL_MIN = 0.02
    private const val SEGUNDOS_POR_MINUTO = 60.0
    private val FACTORES_REINTENTO_EQUILIBRADA = listOf(FACTOR_MAX_EQUILIBRADA, FACTOR_MAX_CURVAS)
    private val FACTORES_REINTENTO_CURVAS = listOf(FACTOR_MAX_CURVAS, FACTOR_MAX_CURVAS_REINTENTO)

    fun elegir(
        perfil: PerfilRuta,
        referencia: Candidata,
        candidatas: List<Candidata>,
    ): Candidata = elegirConDetalle(perfil, referencia, candidatas).elegida

    /** Como [elegir], más lo que sirve al registro: la de siempre del perfil y si un tope recortó a las conocidas. */
    fun elegirConDetalle(
        perfil: PerfilRuta,
        referencia: Candidata,
        candidatas: List<Candidata>,
    ): EleccionPerfil {
        val (rapida, otras) = sinCortadas(referencia, candidatas)
        val basePersonal = masRapidaPersonal(rapida, otras)
        val trazaRapida = Traza()
        val mostradaRapida = basePersonal.conMasConocidas(listOf(rapida) + otras, trazaRapida)
        val traza = if (perfil == PerfilRuta.MAS_RAPIDA) trazaRapida else Traza()
        val resultado =
            when (perfil) {
                PerfilRuta.MAS_RAPIDA -> {
                    mostradaRapida
                }

                PerfilRuta.EQUILIBRADA -> {
                    equilibrada(rapida, otras, mostradaRapida, traza)
                }

                PerfilRuta.SINUOSA -> {
                    curvas(rapida, otras, mostradaRapida, equilibrada(rapida, otras, mostradaRapida, Traza()), traza)
                }
            }
        return EleccionPerfil(resultado, traza.base ?: basePersonal, traza.topeRecorto)
    }

    /** El resultado de [elegirConDetalle]: [base] es la que se habría elegido sin histórico. */
    internal class EleccionPerfil(
        val elegida: Candidata,
        val base: Candidata,
        val topeRecorto: Boolean,
    )

    /** Anotaciones de una elección: la de siempre y si algún tope dejó fuera a una candidata mejor puntuada. */
    private class Traza {
        var base: Candidata? = null
        var topeRecorto = false
    }

    /**
     * La candidata de menor tiempo personal entre las que Valhalla da en menos de [FACTOR_CORDURA] veces la de
     * referencia, siempre que gane a esta en más de [MEJORA_PERSONAL_MIN]; si no, la de referencia.
     */
    private fun masRapidaPersonal(
        rapida: Candidata,
        otras: List<Candidata>,
    ): Candidata {
        val tope = FACTOR_CORDURA * rapida.ruta.tiempoS
        val mejor = otras.filter { it.ruta.tiempoS <= tope }.minByOrNull { it.tiempoPersonalS }
        val ganaAlMenos = rapida.tiempoPersonalS * (1.0 - MEJORA_PERSONAL_MIN)
        return if (mejor != null && mejor.tiempoPersonalS < ganaAlMenos) mejor else rapida
    }

    private fun equilibrada(
        rapida: Candidata,
        otras: List<Candidata>,
        mostradaRapida: Candidata,
        traza: Traza,
    ): Candidata {
        val base = mejorRelacion(rapida, otras, FACTOR_MAX_EQUILIBRADA) ?: rapida
        traza.base = base
        val hoy = base.conMasConocidas(admitidasEquilibrada(rapida, otras), traza)
        if (!hoy.repite(mostradaRapida)) return hoy
        return FACTORES_REINTENTO_EQUILIBRADA.firstNotNullOfOrNull {
            mejorRelacion(rapida, otras, it, excluir = listOf(mostradaRapida))
        } ?: hoy
    }

    private fun curvas(
        rapida: Candidata,
        otras: List<Candidata>,
        mostradaRapida: Candidata,
        equilibrada: Candidata,
        traza: Traza,
    ): Candidata {
        val hoy =
            (masCurvas(rapida, otras, FACTOR_MAX_CURVAS) ?: rapida).let { base ->
                traza.base = base
                base.conMasConocidas(admitidasCurvas(rapida, otras).filter { it.curvasM >= base.curvasM }, traza)
            }
        val ocupadas = listOf(mostradaRapida, equilibrada)
        if (ocupadas.none { hoy.repite(it) }) return hoy
        val piso =
            if (equilibrada.repite(mostradaRapida)) rapida.curvasM else maxOf(rapida.curvasM, equilibrada.curvasM)
        return FACTORES_REINTENTO_CURVAS.firstNotNullOfOrNull { masCurvas(rapida, otras, it, ocupadas, piso) } ?: hoy
    }

    private fun admitidasCurvas(
        rapida: Candidata,
        otras: List<Candidata>,
    ): List<Candidata> {
        val tope = topeDuracion(rapida, FACTOR_MAX_CURVAS, MINUTOS_MAX_CURVAS)
        return (listOf(rapida) + otras).filter { it.ruta.tiempoS <= tope }
    }

    private fun admitidasEquilibrada(
        rapida: Candidata,
        otras: List<Candidata>,
    ): List<Candidata> =
        otras.filter {
            it.ruta.tiempoS <= topeDuracion(rapida, FACTOR_MAX_EQUILIBRADA, MINUTOS_MAX_EQUILIBRADA) &&
                it.curvasM > rapida.curvasM
        }

    /**
     * La admitida de menor puntuación (ver [puntuacion]) entre las que dentro de los topes de desvío ([TOPE_TIEMPO],
     * [TOPE_MINUTOS], [TOPE_DISTANCIA], sobre `this`) tienen más fracción conocida que `this`; a empate, `this`.
     * Anota en [traza] si un tope dejó fuera a una candidata que habría ganado.
     */
    private fun Candidata.conMasConocidas(
        admitidas: List<Candidata>,
        traza: Traza,
    ): Candidata {
        val topeS = minOf(tiempoPersonalS * (1.0 + TOPE_TIEMPO), tiempoPersonalS + TOPE_MINUTOS * SEGUNDOS_POR_MINUTO)
        val topeM = ruta.longitudM * (1.0 + TOPE_DISTANCIA)
        val conMas = admitidas.filter { it !== this && it.fraccionConocida > fraccionConocida }
        val dentro = conMas.filter { it.tiempoPersonalS <= topeS && it.ruta.longitudM <= topeM }
        val elegida = (listOf(this) + dentro).minByOrNull { it.puntuacion } ?: this
        if (conMas.any { it !in dentro && it.puntuacion < elegida.puntuacion }) traza.topeRecorto = true
        return elegida
    }

    /**
     * La de más curvas entre `rapida` y [otras] que dura como mucho [factor] veces la rápida, tiene más de [piso]
     * metros de curvas y no repite ninguna de [excluir]; a igualdad, la más corta. Null si no hay ninguna.
     */
    private fun masCurvas(
        rapida: Candidata,
        otras: List<Candidata>,
        factor: Double,
        excluir: List<Candidata> = emptyList(),
        piso: Double = Double.NEGATIVE_INFINITY,
    ): Candidata? {
        val tope = topeDuracion(rapida, factor, MINUTOS_MAX_CURVAS)
        return (listOf(rapida) + otras)
            .filter { it.ruta.tiempoS <= tope && it.curvasM > piso && excluir.none { e -> it.repite(e) } }
            .sortedBy { it.ruta.tiempoS }
            .maxByOrNull { it.curvasM }
    }

    /**
     * De [otras], las que duran como mucho [factor] veces la rápida, ganan curvas a ella y no repiten ninguna de
     * [excluir]: la de mejor relación curvas/minutos extra. Null si no hay ninguna.
     */
    private fun mejorRelacion(
        rapida: Candidata,
        otras: List<Candidata>,
        factor: Double,
        excluir: List<Candidata> = emptyList(),
    ): Candidata? {
        val tope = topeDuracion(rapida, factor, MINUTOS_MAX_EQUILIBRADA)
        return otras
            .filter {
                it.ruta.tiempoS <= tope && it.curvasM > rapida.curvasM && excluir.none { e -> it.repite(e) }
            }.maxByOrNull { relacion(rapida, it) }
    }

    /** Duración máxima (s): [factor] veces la rápida de Valhalla, sin pasar de [minutosMax] min personales extra. */
    private fun topeDuracion(
        rapida: Candidata,
        factor: Double,
        minutosMax: Double,
    ): Double {
        // Los minutos que ve Joan son personales: con la rápida a ×1,25 de Valhalla, +15 min suyos son +12 de Valhalla.
        val escala = (rapida.tiempoPersonalS / rapida.ruta.tiempoS).takeIf { it.isFinite() && it > 1.0 } ?: 1.0
        return minOf(factor * rapida.ruta.tiempoS, rapida.ruta.tiempoS + minutosMax * SEGUNDOS_POR_MINUTO / escala)
    }

    private fun relacion(
        rapida: Candidata,
        c: Candidata,
    ): Double {
        val extraMin = ((c.ruta.tiempoS - rapida.ruta.tiempoS) / SEGUNDOS_POR_MINUTO).coerceAtLeast(MINUTOS_EXTRA_MIN)
        return (c.curvasM - rapida.curvasM) / extraMin
    }
}

/**
 * La referencia y las demás sin las rutas con carretera cortada, salvo que todas lo estén (entonces, tal cual). Si la
 * referencia está cortada, pasa a serlo la de menor tiempo personal de las libres.
 */
private fun sinCortadas(
    rapida: Candidata,
    otras: List<Candidata>,
): Pair<Candidata, List<Candidata>> {
    val libres = (listOf(rapida) + otras).filterNot { it.cortada }
    if (libres.isEmpty() || libres.size == otras.size + 1) return rapida to otras
    val referencia = if (rapida.cortada) libres.minBy { it.tiempoPersonalS } else rapida
    return referencia to libres.filterNot { it === referencia }
}

/** Fracción (0–1) de la ruta que va por vías que Joan ya ha conducido. */
internal val Candidata.fraccionConocida: Double
    get() = if (ruta.longitudM > 0.0) (conocidosM / ruta.longitudM).coerceIn(0.0, 1.0) else 0.0

/** Tiempo personal bonificado por lo conocido (menor es mejor): solo ordena, los topes miran el tiempo real. */
internal val Candidata.puntuacion: Double
    get() = tiempoPersonalS * (1.0 - SelectorPerfiles.PESO_CONOCIDAS * fraccionConocida)

/** Misma ruta por geometría ([ComparadorRutas]): lo que se vería dos veces en la vista previa. */
internal fun Candidata.repite(otra: Candidata): Boolean = this === otra || ComparadorRutas.sonIguales(ruta, otra.ruta)

/**
 * Línea del registro de diagnóstico (sin coordenadas) con lo que decidió lo conocido: la rápida personal de las
 * [medidas] (`rapida_*`), la de siempre del perfil (`base_*`), la elegida (`elegida_*`), su fracción conocida y si un
 * tope de desvío dejó fuera a una candidata mejor puntuada (`tope_recorto`). Con ella se ve, sin más datos, cuánto se
 * apartó la ruta de la más rápida y por qué.
 */
internal fun lineaConocidas(
    medidas: List<Candidata>,
    eleccion: SelectorPerfiles.EleccionPerfil,
    historial: Boolean,
): String {
    val rapida = medidas.minByOrNull { it.tiempoPersonalS } ?: eleccion.base
    val elegida = eleccion.elegida
    val base = eleccion.base
    return "conocidas rapida_s=${rapida.tiempoPersonalS.toLong()} rapida_m=${rapida.ruta.longitudM.toLong()} " +
        "base_s=${base.tiempoPersonalS.toLong()} base_m=${base.ruta.longitudM.toLong()} " +
        "elegida_s=${elegida.tiempoPersonalS.toLong()} elegida_m=${elegida.ruta.longitudM.toLong()} " +
        "fraccion_conocida=${String.format(Locale.ROOT, "%.2f", elegida.fraccionConocida)} " +
        "tope_recorto=${if (eleccion.topeRecorto) 1 else 0} historial=${if (historial) 1 else 0} " +
        "use_distance=${VarianteRuta.USE_DISTANCE_DESEMPATE} peso=${SelectorPerfiles.PESO_CONOCIDAS} " +
        "tope_tiempo=${SelectorPerfiles.TOPE_TIEMPO} tope_min=${SelectorPerfiles.TOPE_MINUTOS.toInt()} " +
        "tope_km=${SelectorPerfiles.TOPE_DISTANCIA} paso=0"
}

/**
 * Una línea por candidata para el registro (sin coordenadas): su duración y longitud según Valhalla, el tiempo
 * personal, los metros de curvas y de vías conducidas con su fracción; `elegida=1` marca la que salió. Sin ella no se
 * puede saber qué había entre lo que elegir ni cuánto se apartó la ruta de la más rápida.
 */
internal fun lineasCandidatas(
    medidas: List<Candidata>,
    elegida: Candidata,
): List<String> =
    medidas.mapIndexed { i, c ->
        "candidata i=$i elegida=${if (c === elegida) 1 else 0} valhalla_s=${c.ruta.tiempoS.toLong()} " +
            "valhalla_m=${c.ruta.longitudM.toLong()} personal_s=${c.tiempoPersonalS.toLong()} " +
            "curvas_m=${c.curvasM.toLong()} conocidos_m=${c.conocidosM.toLong()} " +
            "fraccion_conocida=${String.format(Locale.ROOT, "%.2f", c.fraccionConocida)}"
    }
