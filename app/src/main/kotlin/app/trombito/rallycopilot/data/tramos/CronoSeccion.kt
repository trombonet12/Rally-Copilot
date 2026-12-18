package app.trombito.rallycopilot.data.tramos

import app.trombito.rallycopilot.data.db.SECCION_LONGITUD_TOL_M
import app.trombito.rallycopilot.domain.tramos.ClaseCrono
import app.trombito.rallycopilot.domain.tramos.ParcialCrono
import app.trombito.rallycopilot.domain.tramos.PasadaDeSeccion
import app.trombito.rallycopilot.domain.tramos.PasadaDeSector
import app.trombito.rallycopilot.domain.tramos.ResultadoCrono
import app.trombito.rallycopilot.domain.tramos.TipoCorte
import app.trombito.rallycopilot.domain.tramos.TramoCronometrado
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.Fantasma
import app.trombito.rallycopilot.motor.tramos.FantasmaIdeal
import app.trombito.rallycopilot.motor.tramos.FuenteEnRuta
import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.motor.tramos.PosicionFantasma
import app.trombito.rallycopilot.motor.tramos.ReferenciaDeRuta
import app.trombito.rallycopilot.motor.tramos.ReferenciaRuta
import app.trombito.rallycopilot.motor.tramos.SeccionEnCamino
import app.trombito.rallycopilot.motor.tramos.Tramo
import app.trombito.rallycopilot.motor.tramos.TramoEnCamino
import app.trombito.rallycopilot.motor.tramos.TramosEnCamino
import app.trombito.rallycopilot.motor.tramos.TrozoIdeal
import app.trombito.rallycopilot.motor.tramos.trozosIdeales
import java.util.Locale
import kotlin.math.abs

/** Margen (m) que se resta a lo que cubre una pasada para que `tiempoEn` no falle por redondeo. */
private const val EPS_COBERTURA_M = 1e-6

/** Diferencia (m) bajo la cual dos trozos de sector son «el mismo» y dos trozos seguidos se dan por pegados. */
private const val TOLERANCIA_TROZO_M = 5.0

/** Tiempo de [pasada] en [distanciaM], acotado a lo que cubre (las marcas guardadas redondean al milímetro). */
internal fun tiempoAcotado(
    pasada: Pasada,
    distanciaM: Double,
): Double? {
    val primera = pasada.tiempos.firstOrNull() ?: return null
    val ultima = pasada.tiempos.last()
    return pasada.tiempoEn(distanciaM.coerceIn(primera.distanciaM, ultima.distanciaM))
}

/**
 * Referencia de un tramo de vía que ha crecido y aún no tiene pasada completa (H34): el fantasma ideal construido con
 * lo mejor de cada trozo de `pasada_sector`. De los trozos que cubren el mismo intervalo (±[TOLERANCIA_TROZO_M]) se
 * queda el más rápido y se encadenan por orden de salida; un trozo que se solapa con el anterior ya elegido se recorta
 * a lo que añade (o se descarta). Lo que no cubre ningún trozo es un hueco que [FantasmaIdeal] rellena si es corto y,
 * si no, invalida la referencia (null). Pura.
 */
internal object ReferenciaIdealSectores {
    fun de(
        tramo: Tramo,
        sectores: List<PasadaDeSector>,
    ): Pasada? {
        val grupos = mejorDeCadaTrozo(sectores)
        val trozos = ArrayList<TrozoIdeal>()
        var cursorM = 0.0
        for (g in grupos) {
            val inicioM = maxOf(g.desdeM, cursorM)
            val longitudM = minOf(g.hastaM - inicioM, cubiertoDesde(g, inicioM))
            if (longitudM <= 0.0) continue
            if (inicioM - cursorM > TOLERANCIA_TROZO_M) trozos += TrozoIdeal(inicioM - cursorM, null)
            trozos += TrozoIdeal(longitudM, g.pasada, desdeM = inicioM - g.desdeM)
            cursorM = inicioM + longitudM
        }
        if (trozos.isEmpty()) return null
        if (tramo.longitudM - cursorM > TOLERANCIA_TROZO_M) trozos += TrozoIdeal(tramo.longitudM - cursorM, null)
        return try {
            FantasmaIdeal.de(tramo.id, trozos)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun mejorDeCadaTrozo(sectores: List<PasadaDeSector>): List<PasadaDeSector> {
        val grupos = ArrayList<PasadaDeSector>()
        for (s in sectores.filter { it.hastaM > it.desdeM && it.pasada.tiempos.size >= 2 }) {
            val i = grupos.indexOfFirst { mismoTrozo(it, s) }
            if (i < 0) {
                grupos += s
            } else if (s.pasada.totalMs < grupos[i].pasada.totalMs) {
                grupos[i] = s
            }
        }
        return grupos.sortedBy { it.desdeM }
    }

    private fun mismoTrozo(
        a: PasadaDeSector,
        b: PasadaDeSector,
    ) = Math.abs(a.desdeM - b.desdeM) <= TOLERANCIA_TROZO_M && Math.abs(a.hastaM - b.hastaM) <= TOLERANCIA_TROZO_M

    /** Metros de [g] que cubren las marcas de su pasada desde [inicioM] (sobre la traza del tramo). */
    private fun cubiertoDesde(
        g: PasadaDeSector,
        inicioM: Double,
    ): Double =
        g.pasada.tiempos
            .last()
            .distanciaM - (inicioM - g.desdeM) - EPS_COBERTURA_M
}

/**
 * El tramo «ruta» de la conducción guiada (la sección): lo conocido de la ruta de principio a fin, con su pasada
 * [record] y su [media] (en la distancia del tramo; ver `ReferenciaDeRuta`). [record] es la pasada real más rápida
 * de la sección si se completó entera alguna vez (`PasadasDeRuta.realDe`) y, si no, el fantasma ideal. [seccion] es
 * un único tramo virtual ([tramoVirtual], la traza de ese trozo de ruta) que se detecta y cronometra como cualquier
 * tramo; su pasada real se guarda aparte (`pasada_seccion`) bajo la [clave] estable de la sección ([claveDeSeccion]).
 * [cortesVia] son los tramos de vía de la ruta y los metros de la sección donde se cierra cada uno (null: sin parcial).
 */
internal class PlanSeccion(
    val clave: String,
    val seccion: SeccionEnCamino,
    val tramoVirtual: Tramo,
    val record: Pasada,
    val media: Pasada?,
    val cortesVia: Map<String, Double?>,
) {
    /** La traza del trozo de ruta de la sección (la de su tramo virtual). */
    val traza: List<PuntoGeo> get() = tramoVirtual.traza

    /** Si [tramoId] es un tramo de vía de la ruta (su pasada se cierra dentro de la sección). */
    fun incluyeVia(tramoId: String): Boolean = tramoId in cortesVia
}

/** Lo que [planDeRuta] necesita saber de las pasadas guardadas. */
internal class PasadasDeRuta(
    /** La referencia de un tramo de vía (su mejor pasada o su fantasma ideal por sectores). */
    val referenciaVia: (String) -> Pasada?,
    /** La mejor pasada completa de un viaje. */
    val mejorViaje: (Tramo) -> Pasada?,
    /** La pasada media de un tramo (null con menos de dos pasadas completas o si es igual al récord). */
    val media: (Tramo) -> Pasada?,
    /**
     * Las pasadas reales de la sección de clave dada (de menor a mayor tiempo); vacío si nunca se completó entera. Se
     * filtran aquí por longitud: ver [PasadasDeRuta.realDe].
     */
    val reales: (String) -> List<PasadaDeSeccion> = { emptyList() },
) {
    /**
     * La pasada real más rápida de la sección [clave] que mide lo mismo que la de ahora ([longitudM] con una
     * tolerancia de [LONGITUD_SECCION_TOL_M]): la misma clave con otra longitud es otro trozo de ruta (se entró por
     * mitad de un tramo, la ruta cambió) y su pasada no casa con la traza de esta. Null si no hay.
     */
    fun realDe(
        clave: String,
        longitudM: Double,
    ): Pasada? =
        reales(clave)
            .filter { abs(it.longitudM - longitudM) <= LONGITUD_SECCION_TOL_M && it.pasada.tiempos.size >= 2 }
            .minByOrNull { it.pasada.totalMs }
            ?.pasada
}

/** Diferencia (m) de longitud bajo la cual dos secciones con la misma clave son la misma (la poda usa la misma). */
internal const val LONGITUD_SECCION_TOL_M = SECCION_LONGITUD_TOL_M

private const val CLAVE_SECCION_MAX = 120

/**
 * La clave con que se guarda la pasada real de una sección: debe ser la misma de una conducción a otra aunque cambie
 * quién da el fantasma (el id de la sección, `ReferenciaRuta.id`, lleva los viajes que son fuente y cambia justo al
 * batir el ideal, cuando el viaje nuevo pasa a ser fuente). Son los ids de los tramos de vía de la ruta, en su orden
 * (los viajes no cuentan); sin ninguno, la geometría: salida y meta de la sección a ~100 m. Si es muy larga, un
 * resumen estable. La longitud ([PasadaDeSeccion.longitudM]) distingue después trozos distintos con la misma clave.
 */
internal fun claveDeSeccion(
    idsVia: Collection<String>,
    traza: List<PuntoGeo>,
): String {
    val clave = if (idsVia.isEmpty()) claveGeometrica(traza) else idsVia.joinToString("+")
    return if (clave.length <= CLAVE_SECCION_MAX) clave else "ruta:" + Integer.toHexString(clave.hashCode())
}

private fun claveGeometrica(traza: List<PuntoGeo>): String {
    fun punto(p: PuntoGeo) = String.format(Locale.ROOT, "%.3f,%.3f", p.lat, p.lon)
    return "g:" + punto(traza.first()) + ">" + punto(traza.last())
}

/**
 * El plan de [ruta] con lo guardado: el viaje anterior que cubre más ruta y los tramos de vía conocidos dan un único
 * tramo «ruta» con su fantasma (ver [ReferenciaDeRuta]); null si no se conoce nada de ella. Pura.
 */
internal fun planDeRuta(
    vias: List<Tramo>,
    viajes: List<Tramo>,
    ruta: List<PuntoGeo>,
    pasadas: PasadasDeRuta,
): PlanSeccion? {
    if (ruta.size < 2 || (vias.isEmpty() && viajes.isEmpty())) return null
    val referencia = ReferenciaDeRuta.construir(fuentesDeRuta(vias, viajes, ruta, pasadas))
    return referencia?.let { planSobreRuta(ruta, it, pasadas) }
}

/** Lo conocido de la ruta: los trozos del mejor viaje anterior y los de los tramos de vía, cada uno con su pasada. */
private fun fuentesDeRuta(
    vias: List<Tramo>,
    viajes: List<Tramo>,
    ruta: List<PuntoGeo>,
    pasadas: PasadasDeRuta,
): List<FuenteEnRuta> {
    val enVias = if (vias.isEmpty()) emptyList() else TramosEnCamino(vias).sobre(ruta)
    val enViajes = if (viajes.isEmpty()) emptyList() else TramosEnCamino(viajes).sobre(ruta)
    val viajesPorId = viajes.associateBy { it.id }
    val viasPorId = vias.associateBy { it.id }
    val viajeId = ReferenciaDeRuta.elegirViaje(enViajes) { id -> viajesPorId[id]?.let(pasadas.mejorViaje) }
    return enViajes.filter { it.tramoId == viajeId }.mapNotNull { fuenteViaje(it, viajesPorId, pasadas) } +
        enVias.mapNotNull { fuenteVia(it, viasPorId, pasadas) }
}

/**
 * El tramo virtual de la [referencia] sobre [ruta] y su plan; null si la traza recortada no llega a dos puntos. El
 * récord de la sección es su pasada real más rápida si se completó entera alguna vez ([PasadasDeRuta.realDe]) y, si
 * no, el fantasma ideal de la [referencia] (lo mejor de cada trozo).
 */
private fun planSobreRuta(
    ruta: List<PuntoGeo>,
    referencia: ReferenciaRuta,
    pasadas: PasadasDeRuta,
): PlanSeccion? {
    val traza = recortarTraza(ruta, referencia.desdeM, referencia.hastaM)
    if (traza.size < 2) return null
    val virtual = Tramo(referencia.id, traza, referencia.longitudM, emptyList(), emptyList())
    val enCamino =
        TramoEnCamino(
            tramoId = referencia.id,
            desdeM = referencia.desdeM,
            hastaM = referencia.hastaM,
            geometria = traza,
            salida = traza.first(),
            meta = traza.last(),
            empiezaEnSalida = true,
            acabaEnMeta = true,
            tramoDesdeM = 0.0,
            tramoHastaM = virtual.metaM,
        )
    val clave = claveDeSeccion(referencia.cortesVia.keys, traza)
    return PlanSeccion(
        clave,
        SeccionEnCamino(listOf(enCamino)),
        virtual,
        pasadas.realDe(clave, referencia.longitudM) ?: referencia.record,
        referencia.media,
        referencia.cortesVia,
    )
}

private fun fuenteViaje(
    trozo: TramoEnCamino,
    viajes: Map<String, Tramo>,
    pasadas: PasadasDeRuta,
): FuenteEnRuta? {
    val viaje = viajes[trozo.tramoId]
    val mejor = viaje?.let(pasadas.mejorViaje)
    return if (viaje == null || mejor == null) {
        null
    } else {
        FuenteEnRuta(trozo, mejor, pasadas.media(viaje), esViaje = true, tramoMetaM = viaje.metaM)
    }
}

private fun fuenteVia(
    trozo: TramoEnCamino,
    vias: Map<String, Tramo>,
    pasadas: PasadasDeRuta,
): FuenteEnRuta? {
    val via = vias[trozo.tramoId]
    val referencia = via?.let { pasadas.referenciaVia(it.id) }
    return if (via == null || referencia == null) {
        null
    } else {
        FuenteEnRuta(trozo, referencia, pasadas.media(via), tramoMetaM = via.metaM)
    }
}

/**
 * La sección en marcha (el tramo «ruta» de la conducción guiada): un solo cronómetro, un panel y un delta contra su
 * fantasma récord (su pasada real más rápida si la hay y, si no, lo mejor conocido de cada trozo de la ruta) y su
 * fantasma medio, desde que se cruza la salida de lo conocido hasta que se cruza su meta. La sección es un tramo
 * virtual que cronometra [SesionCrono], que guarda su pasada real aparte (`pasada_seccion`); los tramos de vía que
 * contiene siguen cronometrándose y guardando su pasada por su cuenta (récords sueltos) y al cerrarse anotan un
 * parcial de la sección ([cerrarCorte]).
 *
 * El cronómetro es el del reloj de las fijaciones desde [inicioFijacionMs] (instante en que se cruzó la salida). No es
 * concurrente: se usa bajo el cerrojo de la sesión.
 */
@Suppress("TooManyFunctions") // el estado de una sección: entrar, cerrar tramos, delta, fantasmas y caducidad
internal class SeccionViva(
    val plan: PlanSeccion,
    primerTramoId: String,
    val inicioFijacionMs: Long,
) {
    private class Medida(
        val trozos: List<TrozoIdeal>,
        val inicios: Map<String, Double>,
        val finales: Map<String, Double>,
        val longitudM: Double,
    )

    private val seccion = plan.seccion
    private val medida = medir(seccion) { plan.record }
    private val longitudM = medida.longitudM

    /** La pasada ideal de la sección entera (distancia 0 en su salida); null si le falta un trozo largo. */
    val ideal: Pasada? =
        try {
            FantasmaIdeal.de(seccion.id, medida.trozos)
        } catch (_: IllegalArgumentException) {
            null
        }

    /** La pasada media de la sección sobre el mismo eje que [ideal]; null sin media. */
    private val idealMedia: Pasada? =
        plan.media?.let { media ->
            try {
                FantasmaIdeal.de(seccion.id, listOf(TrozoIdeal(longitudM, media)))
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    private val offsetInicialM = medida.inicios[primerTramoId] ?: 0.0
    private val tIdealInicioMs = ideal?.let { tiempoAcotado(it, offsetInicialM) } ?: 0.0
    private val tMediaInicioMs = idealMedia?.let { tiempoAcotado(it, offsetInicialM) } ?: 0.0
    private val fantasma: Fantasma? = crearFantasma(ideal)
    private val fantasmaMedia: Fantasma? = crearFantasma(idealMedia)

    val id: String get() = seccion.id
    val idPasada: String get() = inicioFijacionMs.toString()
    val parciales = ArrayList<ParcialCrono>()

    /** Índice (en la sección) del último tramo en que se ha entrado. */
    var indice: Int = indiceDe(primerTramoId)
        private set

    /** Progreso (m desde el inicio de la sección) tras el último tramo cerrado: el que se muestra en un hueco. */
    var progresoBaseM: Double = offsetInicialM
        private set

    /** Delta tras el último tramo cerrado: el que se muestra en un hueco. */
    var deltaCongeladoMs: Long? = null
        private set

    /** Reloj de las fijaciones del último tramo entrado o cerrado: de ahí cuenta el tiempo máximo de un hueco. */
    var ultimoMovimientoMs: Long = inicioFijacionMs
        private set

    val descripcion: TramoCronometrado =
        TramoCronometrado(
            id = seccion.id,
            nombre = null,
            longitudM = longitudM,
            metaM = longitudM,
            sectoresM =
                plan.cortesVia.values
                    .filterNotNull()
                    .filter { it > 0.0 && it < longitudM }
                    .sorted(),
            microsectoresM = emptyList(),
            clase = ClaseCrono.SECCION,
        )

    fun contiene(tramoId: String): Boolean = tramoId in medida.inicios

    /** Si [tramoId] es un tramo de vía de la ruta (se cierra dentro de la sección). */
    fun incluyeVia(tramoId: String): Boolean = plan.incluyeVia(tramoId)

    /** Metros de la sección donde se cierra el tramo de vía [tramoId]; null si no da parcial. */
    fun corteDe(tramoId: String): Double? = plan.cortesVia[tramoId]

    fun indiceDe(tramoId: String): Int = seccion.tramos.indexOfFirst { it.tramoId == tramoId }

    fun esUltimo(tramoId: String): Boolean = seccion.tramos.last().tramoId == tramoId

    /** Progreso (m desde el inicio de la sección) de la salida del tramo [tramoId]. */
    fun inicioDe(tramoId: String): Double = medida.inicios[tramoId] ?: 0.0

    /** Se entra en el tramo [tramoId] de la sección en el instante [fijacionMs] (reloj de las fijaciones). */
    fun entrar(
        tramoId: String,
        fijacionMs: Long,
    ) {
        indice = indiceDe(tramoId)
        ultimoMovimientoMs = fijacionMs
    }

    /** Si en un hueco (sin tramo de la sección en marcha) llevamos más de [HUECO_MAX_MS] sin tramo nuevo. */
    fun caducada(
        fijacionMs: Long,
        hayTramoEnMarcha: Boolean,
    ): Boolean = !hayTramoEnMarcha && fijacionMs - ultimoMovimientoMs > HUECO_MAX_MS

    /** Delta (ms; negativo = más rápido) contra la referencia ideal al llegar a [progresoM] en [transcurridoMs]. */
    fun deltaEn(
        transcurridoMs: Long,
        progresoM: Double,
    ): Long? = relativo(progresoM)?.let { Math.round(transcurridoMs - it) }

    /** Delta (ms) contra la pasada media al llegar a [progresoM] en [transcurridoMs]; null sin media. */
    fun deltaMediaEn(
        transcurridoMs: Long,
        progresoM: Double,
    ): Long? =
        idealMedia
            ?.let { tiempoAcotado(it, progresoM) }
            ?.let { Math.round(transcurridoMs - (it - tMediaInicioMs)) }

    /** Dónde iba el fantasma ideal a [transcurridoMs] de la salida de la sección; null antes o sin él. */
    fun posicionFantasma(transcurridoMs: Long): PosicionFantasma? = fantasma?.posicionEn(transcurridoMs)

    /** Dónde iba el fantasma de la pasada media; null sin media. */
    fun posicionFantasmaMedia(transcurridoMs: Long): PosicionFantasma? = fantasmaMedia?.posicionEn(transcurridoMs)

    /**
     * Cierra el tramo [tramoId] de la sección (su meta cruzada): anota el parcial de la sección en ese punto. El tramo
     * empezó en [miembroInicioFijMs] (reloj de las fijaciones) y tardó [miembroTotalMs].
     */
    fun cerrarTramo(
        tramoId: String,
        miembroInicioFijMs: Long,
        miembroTotalMs: Long,
        fijacionMs: Long,
    ): ParcialCrono {
        val hastaM = medida.finales[tramoId] ?: longitudM
        return anotar(hastaM, (miembroInicioFijMs - inicioFijacionMs) + miembroTotalMs, fijacionMs)
    }

    /**
     * Cierra un tramo de vía de la ruta en [hastaM] metros de la sección, en [tMs] ms desde su salida: anota el parcial
     * de la sección. Null (sin anotar) si no avanza respecto al último parcial.
     */
    fun cerrarCorte(
        hastaM: Double,
        tMs: Long,
        fijacionMs: Long,
    ): ParcialCrono? {
        val previo = parciales.lastOrNull()
        val sinAvance = previo != null && hastaM <= previo.distanciaM + CORTE_MIN_M
        return if (sinAvance) null else anotar(hastaM, tMs, fijacionMs)
    }

    private fun anotar(
        hastaM: Double,
        tMs: Long,
        fijacionMs: Long,
    ): ParcialCrono {
        val previo = parciales.lastOrNull()
        val desdeM = previo?.distanciaM ?: offsetInicialM
        val tDesdeMs = previo?.tiempoMs ?: 0L
        val mejorHasta = relativo(hastaM)
        val mejorDesde = relativo(desdeM)
        val diferencia =
            if (mejorHasta != null && mejorDesde != null) {
                Math.round((tMs - tDesdeMs) - (mejorHasta - mejorDesde))
            } else {
                null
            }
        val parcial =
            ParcialCrono(
                TipoCorte.SECTOR,
                parciales.size + 1,
                hastaM,
                tMs,
                tMs - tDesdeMs,
                diferencia,
                mejorHasta?.let { Math.round(tMs - it) },
            )
        parciales += parcial
        progresoBaseM = hastaM
        deltaCongeladoMs = parcial.deltaAcumuladoMs
        ultimoMovimientoMs = fijacionMs
        return parcial
    }

    /**
     * El resultado de la sección al cerrar su último tramo (con [final] el último parcial). Sin `tramoId` ni
     * `pasadaId`: no abre análisis.
     */
    fun resultado(final: ParcialCrono): ResultadoCrono {
        val delta = final.deltaAcumuladoMs
        val referenciaMs = relativo(longitudM)?.let { Math.round(it) }
        val mediaMs = idealMedia?.let { tiempoAcotado(it, longitudM) }?.let { Math.round(it - tMediaInicioMs) }
        return ResultadoCrono(
            totalMs = final.tiempoMs,
            deltaMs = delta,
            nuevoMejor = delta != null && delta < 0L,
            mejorAnteriorMs = referenciaMs,
            parcialesSector = parciales.toList(),
            mediaMs = mediaMs,
            deltaMediaMs = deltaMediaEn(final.tiempoMs, longitudM),
        )
    }

    /** Tiempo de la referencia ideal en [distanciaM] contado desde el punto en que se entró; null sin referencia. */
    private fun relativo(distanciaM: Double): Double? =
        ideal?.let { tiempoAcotado(it, distanciaM) }?.minus(tIdealInicioMs)

    private fun crearFantasma(pasada: Pasada?): Fantasma? {
        if (pasada == null || plan.traza.size < 2 || pasada.tiempos.size < 2) return null
        return try {
            val tramo = Tramo(seccion.id, plan.traza, longitudM, emptyList(), emptyList())
            if (offsetInicialM <= 0.0) Fantasma(tramo, pasada) else Fantasma.deTrozo(tramo, pasada, offsetInicialM)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private companion object {
        /** Tiempo máximo (ms) que una sección sigue en marcha sin que se entre en su siguiente tramo. */
        const val HUECO_MAX_MS = 120_000L

        /** Avance mínimo (m) de un parcial sobre el anterior. */
        const val CORTE_MIN_M = 1.0

        /**
         * Trozos de la sección (con la cobertura de cada pasada acotada: sus marcas acaban en la meta del tramo, unos
         * metros antes del final de su traza) y dónde empieza y acaba cada tramo sobre la sección.
         */
        fun medir(
            seccion: SeccionEnCamino,
            referencia: (String) -> Pasada?,
        ): Medida {
            val trozos = trozosIdeales(seccion, referencia).map(::acotado)
            val inicios = HashMap<String, Double>()
            val finales = HashMap<String, Double>()
            var acumuladoM = 0.0
            var i = 0
            seccion.tramos.forEachIndexed { k, t ->
                val hueco = k > 0 && t.desdeM - seccion.tramos[k - 1].hastaM > 0.0
                if (hueco) acumuladoM += trozos[i++].longitudM
                inicios[t.tramoId] = acumuladoM
                acumuladoM += trozos[i++].longitudM
                finales[t.tramoId] = acumuladoM
            }
            return Medida(trozos, inicios, finales, acumuladoM)
        }

        fun acotado(trozo: TrozoIdeal): TrozoIdeal {
            val pasada = trozo.pasada ?: return trozo
            val cubiertoM = (pasada.tiempos.lastOrNull()?.distanciaM ?: 0.0) - trozo.desdeM - EPS_COBERTURA_M
            return when {
                cubiertoM <= 0.0 -> TrozoIdeal(trozo.longitudM, null)
                cubiertoM < trozo.longitudM -> trozo.copy(longitudM = cubiertoM)
                else -> trozo
            }
        }
    }
}
