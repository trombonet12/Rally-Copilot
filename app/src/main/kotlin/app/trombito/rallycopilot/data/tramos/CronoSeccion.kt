package app.trombito.rallycopilot.data.tramos

import app.trombito.rallycopilot.domain.tramos.ParcialCrono
import app.trombito.rallycopilot.domain.tramos.PasadaDeSector
import app.trombito.rallycopilot.domain.tramos.ResultadoCrono
import app.trombito.rallycopilot.domain.tramos.TipoCorte
import app.trombito.rallycopilot.domain.tramos.TramoCronometrado
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.Fantasma
import app.trombito.rallycopilot.motor.tramos.FantasmaIdeal
import app.trombito.rallycopilot.motor.tramos.Pasada
import app.trombito.rallycopilot.motor.tramos.PosicionFantasma
import app.trombito.rallycopilot.motor.tramos.SeccionEnCamino
import app.trombito.rallycopilot.motor.tramos.Tramo
import app.trombito.rallycopilot.motor.tramos.TramosEnCamino
import app.trombito.rallycopilot.motor.tramos.TrozoIdeal
import app.trombito.rallycopilot.motor.tramos.secciones
import app.trombito.rallycopilot.motor.tramos.trozosIdeales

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

/** Una sección de ≥ 2 tramos conocidos de la ruta guiada y el trozo de ruta que ocupa (para pintar su fantasma). */
internal class PlanSeccion(
    val seccion: SeccionEnCamino,
    val traza: List<PuntoGeo>,
)

/** Las secciones de al menos dos tramos que [ruta] recorre de los [tramos] guardados (los de `TramosEnCamino`). */
internal fun planesDeSecciones(
    tramos: List<Tramo>,
    ruta: List<PuntoGeo>,
): List<PlanSeccion> {
    if (tramos.isEmpty() || ruta.size < 2) return emptyList()
    return secciones(TramosEnCamino(tramos).sobre(ruta))
        .filter { it.tramos.size >= 2 }
        .map { PlanSeccion(it, recortarTraza(ruta, it.desdeM, it.hastaM)) }
}

/**
 * Una sección en marcha: un solo cronómetro, un panel y un delta contra su fantasma IDEAL (la mejor pasada de cada
 * tramo encadenada, huecos rellenados como en [FantasmaIdeal]) desde que se entra en uno de sus tramos hasta que se
 * cruza la meta del último. Cada tramo sigue siendo un tramo cronometrado por su cuenta (lo gestiona [SesionCrono]: su
 * pasada se guarda al cruzar su meta); la sección solo reúne los tiempos para mostrarlos como uno.
 *
 * El cronómetro es el del reloj de las fijaciones desde [inicioFijacionMs] (instante de la salida del primer tramo
 * en que se entró); entre dos tramos (el hueco) el progreso y el delta se quedan en los del último cierre.
 * Si se entró a mitad de la sección (el primer tramo no llegó a detectarse), el delta y el fantasma empiezan en el
 * punto de la referencia donde se entró. No es concurrente: se usa bajo el cerrojo de la sesión.
 */
@Suppress("TooManyFunctions") // el estado de una sección: entrar, cerrar tramos, delta, fantasma y caducidad
internal class SeccionViva(
    val plan: PlanSeccion,
    referencia: (String) -> Pasada?,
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
    private val medida = medir(seccion, referencia)
    private val longitudM = medida.longitudM

    /** La pasada ideal de la sección entera (distancia 0 en su salida); null si le falta un trozo largo. */
    val ideal: Pasada? =
        try {
            FantasmaIdeal.de(seccion.id, medida.trozos)
        } catch (_: IllegalArgumentException) {
            null
        }
    private val offsetInicialM = medida.inicios[primerTramoId] ?: 0.0
    private val tIdealInicioMs = ideal?.let { tiempoAcotado(it, offsetInicialM) } ?: 0.0
    private val fantasma: Fantasma? = crearFantasma()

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
                seccion.tramos
                    .dropLast(1)
                    .mapNotNull { medida.finales[it.tramoId] }
                    .filter { it > 0.0 && it < longitudM },
            microsectoresM = emptyList(),
        )

    fun contiene(tramoId: String): Boolean = tramoId in medida.inicios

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

    /** Dónde iba el fantasma ideal a [transcurridoMs] de la salida de la sección; null antes o sin él. */
    fun posicionFantasma(transcurridoMs: Long): PosicionFantasma? = fantasma?.posicionEn(transcurridoMs)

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
        val previo = parciales.lastOrNull()
        val desdeM = previo?.distanciaM ?: offsetInicialM
        val tMs = (miembroInicioFijMs - inicioFijacionMs) + miembroTotalMs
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

    /** El resultado de la sección al cerrar su último tramo (con [final] el último parcial). Sin pasada guardada. */
    fun resultado(final: ParcialCrono): ResultadoCrono {
        val delta = final.deltaAcumuladoMs
        val referenciaMs = relativo(longitudM)?.let { Math.round(it) }
        return ResultadoCrono(final.tiempoMs, delta, delta != null && delta < 0L, referenciaMs)
    }

    /** Tiempo de la referencia ideal en [distanciaM] contado desde el punto en que se entró; null sin referencia. */
    private fun relativo(distanciaM: Double): Double? =
        ideal?.let { tiempoAcotado(it, distanciaM) }?.minus(tIdealInicioMs)

    private fun crearFantasma(): Fantasma? {
        val pasada = ideal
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
