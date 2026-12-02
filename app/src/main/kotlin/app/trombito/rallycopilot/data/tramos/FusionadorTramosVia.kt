package app.trombito.rallycopilot.data.tramos

import android.util.Log
import app.trombito.rallycopilot.data.db.TIPO_VIA
import app.trombito.rallycopilot.data.db.TramoEntity
import app.trombito.rallycopilot.data.db.TramosDao
import app.trombito.rallycopilot.data.db.TrozoFusionado
import app.trombito.rallycopilot.domain.tramos.NombreAutomatico
import app.trombito.rallycopilot.motor.geo.longitudMetros
import app.trombito.rallycopilot.motor.geo.simplificar
import app.trombito.rallycopilot.motor.ruta.Polyline6
import app.trombito.rallycopilot.motor.tramos.Tramo
import app.trombito.rallycopilot.motor.tramos.TramoDesdeRecorrido
import app.trombito.rallycopilot.motor.vias.FusionTramosVia
import app.trombito.rallycopilot.motor.vias.GrupoFusionVia
import app.trombito.rallycopilot.motor.vias.PlanFusionVia
import app.trombito.rallycopilot.motor.vias.SectorFusionVia
import app.trombito.rallycopilot.motor.vias.SentidoVia
import app.trombito.rallycopilot.motor.vias.TramoVia
import app.trombito.rallycopilot.motor.vias.TramoViaGuardado
import app.trombito.rallycopilot.motor.vias.nombreTramoVia
import kotlin.math.abs

/** Los tramos `VIA` de una carretera tal como los necesita la fusión: las filas, los tramos y su vista geométrica. */
internal class TramosViaCargados(
    val filas: Map<String, TramoEntity>,
    val tramos: Map<String, Tramo>,
    val guardados: List<TramoViaGuardado>,
) {
    companion object {
        /** Carga las [filas] (en su orden); una fila ilegible (datos dañados) se ignora. */
        fun de(filas: List<TramoEntity>): TramosViaCargados {
            val porFila = LinkedHashMap<String, TramoEntity>()
            val porTramo = HashMap<String, Tramo>()
            val guardados = ArrayList<TramoViaGuardado>()
            for (fila in filas) {
                val tramo = fila.aTramo() ?: continue
                porFila[fila.id] = fila
                porTramo[fila.id] = tramo
                guardados += TramoViaGuardado(fila.id, fila.comoTramoVia(tramo))
            }
            return TramosViaCargados(porFila, porTramo, guardados)
        }
    }
}

/** El tramo `VIA` guardado como [TramoVia], con lo justo para emparejarlo y fundirlo por geometría. */
internal fun TramoEntity.comoTramoVia(guardado: Tramo): TramoVia {
    // Una vía sin ref se identifica por su nombre con prefijo «~»: se devuelve a nombre para el mismo id.
    val nombre = viaRef?.takeIf { it.startsWith(PREFIJO_NOMBRE_VIA) }?.removePrefix(PREFIJO_NOMBRE_VIA)
    return TramoVia(
        ref = if (nombre == null) viaRef else null,
        nombreVia = nombre,
        desdeM = 0.0,
        hastaM = guardado.longitudM,
        pkDesde = pkDesde,
        pkHasta = pkHasta,
        sentido = SentidoVia.entries.firstOrNull { it.name == sentido } ?: SentidoVia.DESCONOCIDO,
        destino = null,
        trazado = guardado.traza,
    )
}

private const val PREFIJO_NOMBRE_VIA = "~"

/** Resultado de [FusionadorTramosVia.fundir]: el tramo unido (ya guardado) y dónde cae el trozo nuevo, si lo había. */
internal class TramoFundido(
    val entidad: TramoEntity,
    val tramo: Tramo,
    val nuevo: SectorFusionVia?,
)

/**
 * Funde en la base los tramos de vía «que crecen» (H34) según el plan de [FusionTramosVia]: un trozo nuevo que
 * alarga un tramo guardado, o une varios, deja un solo tramo con la traza unida y cuyos **sectores son los trozos
 * originales**.
 *
 * - **Cuándo** ([hayQueFundir]): el grupo tiene algún tramo guardado más corto que el tramo unido (por más de
 *   [CRECE_M]). Un trozo que cae dentro de un tramo, o tramos guardados idénticos, no se funden: lo primero es una
 *   pasada de sector del tramo y lo segundo el comportamiento de siempre.
 * - **Superviviente**: el tramo guardado del grupo con más pasadas (completas y de sector), a igualdad el más antiguo;
 *   conserva su id, su nombre propio, y gana la traza, longitud, PK, destino y nombre automático del unido, el favorito
 *   y el último uso de cualquiera de ellos.
 * - **Cortes**: los sectores son los límites de cada trozo sobre la traza unida (`limitesSectorM`) más los cortes
 *   distintos de los de fábrica que los tramos ya tuvieran (los de un tramo ya unido o los que arrastró Joan),
 *   reubicados; los microsectores se rehacen por defecto (uno por km).
 * - **Pasadas** (`TramosDao.fusionar`): las pasadas completas de cada trozo pasan a **pasadas de sector** del
 *   superviviente (`pasada_sector`, tabla aparte: nunca cuentan como pasada del tramo entero), con sus pasadas de
 *   sector, subtramos, marcas y ediciones reubicados. El récord total del tramo unido nace cuando se complete entero;
 *   hasta entonces la referencia es el fantasma ideal de los récords de sector.
 */
internal class FusionadorTramosVia(
    private val tramos: TramosDao,
    private val lugares: LugaresCercanos,
    private val fusion: FusionTramosVia = FusionTramosVia(),
) {
    /** Plan de fusión de los tramos [cargados] y, si lo hay, el trozo [nuevo]. */
    fun plan(
        cargados: TramosViaCargados,
        nuevo: TramoVia? = null,
    ): PlanFusionVia = fusion.fusionar(cargados.guardados, nuevo)

    /** Si el [grupo] cambia algo al fundirse: ver la descripción de la clase. */
    fun hayQueFundir(
        grupo: GrupoFusionVia,
        cargados: TramosViaCargados,
    ): Boolean =
        grupo.sectores.any { s ->
            !s.esNuevo && (cargados.filas[s.id]?.longitudM ?: Double.MAX_VALUE) < grupo.longitudM - CRECE_M
        }

    /** Funde el [grupo] en su superviviente y lo deja guardado; ver la descripción de la clase. */
    suspend fun fundir(
        grupo: GrupoFusionVia,
        cargados: TramosViaCargados,
    ): TramoFundido {
        val existentes = grupo.sectores.filter { !it.esNuevo }
        val filaSuperviviente = elegirSuperviviente(existentes, cargados)
        val miembros = existentes.map { cargados.filas.getValue(it.id) }
        val traza = grupo.traza.simplificar(TramoDesdeRecorrido.TOLERANCIA_M)
        val longitud = traza.longitudMetros()
        val meta = Tramo.metaDe(longitud)
        val unido =
            Tramo(
                id = filaSuperviviente.id,
                traza = traza,
                longitudM = longitud,
                sectores = cortes(grupo, cargados, meta),
                microsectores = Tramo.microsectoresPorDefecto(longitud),
            )
        val destino = lugares.destinoDe(traza.first(), traza.last())
        val entidad =
            filaSuperviviente.copy(
                traza = Polyline6.codificar(traza),
                longitudM = longitud,
                sectores = CodecTramos.codificarCortes(unido.sectores),
                microsectores = CodecTramos.codificarCortes(unido.microsectores),
                nombre = filaSuperviviente.nombre ?: miembros.firstNotNullOfOrNull { it.nombre },
                nombreAutomatico = nombreUnido(filaSuperviviente, miembros, grupo, longitud, destino),
                favorito = miembros.any { it.favorito },
                ultimoUso = miembros.maxOf { it.ultimoUso },
                pkDesde = grupo.tramoUnido.pkDesde,
                pkHasta = grupo.tramoUnido.pkHasta,
                destino = destino,
            )
        tramos.fusionar(entidad, existentes.map { TrozoFusionado(it.id, it.desplazamientoM, it.hastaM) })
        return TramoFundido(entidad, unido, grupo.sectores.firstOrNull { it.esNuevo })
    }

    /**
     * Funde los tramos `VIA` ya guardados que se solapan o están a ≤ 500 m (la migración de los datos anteriores a la
     * H34). Idempotente: lo ya fundido no se vuelve a juntar con nada. Un grupo que no se puede fundir (datos raros) se
     * deja como está y se registra. Devuelve cuántos tramos se fundieron en otro.
     */
    suspend fun unirExistentes(): Int {
        var absorbidos = 0
        val porVia = tramos.tramosPorTipo(TIPO_VIA).groupBy { it.viaRef }
        for (filas in porVia.values) {
            val cargados = TramosViaCargados.de(filas)
            for (grupo in plan(cargados).grupos) {
                if (!hayQueFundir(grupo, cargados)) continue
                try {
                    fundir(grupo, cargados)
                    absorbidos += grupo.sectores.size - 1
                } catch (e: IllegalArgumentException) {
                    Log.w(ETIQUETA, "Grupo de tramos de vía sin fundir: ${e.javaClass.simpleName}")
                }
            }
        }
        return absorbidos
    }

    private suspend fun elegirSuperviviente(
        existentes: List<SectorFusionVia>,
        cargados: TramosViaCargados,
    ): TramoEntity {
        val ids = existentes.mapTo(HashSet()) { it.id }
        // `sortedByDescending` no admite llamadas suspendidas: los conteos se calculan antes.
        val conteos = ids.associateWith { tramos.pasadas(it).size + tramos.pasadasSector(it).size }
        // Las filas vienen por orden de creación: a igualdad de pasadas gana el más antiguo (la ordenación es estable).
        return cargados.filas.values
            .filter { it.id in ids }
            .sortedByDescending { conteos.getValue(it.id) }
            .first()
    }

    private fun cortes(
        grupo: GrupoFusionVia,
        cargados: TramosViaCargados,
        metaM: Double,
    ): List<Double> {
        val propios =
            grupo.sectores
                .filter { !it.esNuevo }
                .flatMap { s ->
                    val tramo = cargados.tramos.getValue(s.id)
                    val defecto = Tramo.sectoresPorDefecto(tramo.longitudM)
                    val deFabrica =
                        tramo.sectores.size == defecto.size &&
                            tramo.sectores.zip(defecto).all { (a, b) -> abs(a - b) < EPS_CORTE_M }
                    if (deFabrica) emptyList() else tramo.sectores.map { it + s.desplazamientoM }
                }
        val candidatos = (grupo.limitesSectorM.dropLast(1) + propios).filter { it > BORDE_M && it < metaM - BORDE_M }
        val resultado = ArrayList<Double>()
        for (corte in candidatos.sorted()) {
            if (resultado.isEmpty() || corte - resultado.last() >= SEPARACION_M) resultado += corte
        }
        return resultado
    }

    /** «Ma-15 · km 27,3→3,0 · hacia Palma» del tramo unido, con el subtítulo (carreteras) que ya tuviera. */
    private fun nombreUnido(
        superviviente: TramoEntity,
        miembros: List<TramoEntity>,
        grupo: GrupoFusionVia,
        longitudM: Double,
        destino: String,
    ): String {
        val anterior = superviviente.nombreAutomatico
        val carretera =
            anterior
                ?.let(NombreAutomatico::titulo)
                ?.substringBefore(SEPARADOR_NOMBRE)
                ?.trim()
                ?.ifEmpty { null } ?: superviviente.viaRef.orEmpty()
        val estimado = miembros.any { it.nombreAutomatico?.contains(KM_ESTIMADO) == true }
        val titulo =
            nombreTramoVia(
                grupo.tramoUnido.copy(
                    ref = null,
                    nombreVia = carretera,
                    hastaM = longitudM,
                    destino = destino,
                    pkEstimado = estimado,
                ),
            )
        return NombreAutomatico.componer(titulo, anterior?.let(NombreAutomatico::subtitulo))
    }

    companion object {
        /** Cuánto más corto que el tramo unido tiene que ser un tramo guardado para que haya que fundirlo (m). */
        const val CRECE_M = 100.0

        private const val ETIQUETA = "FusionadorTramosVia"
        private const val SEPARADOR_NOMBRE = " · "
        private const val KM_ESTIMADO = "km ~"
        private const val EPS_CORTE_M = 0.5
        private const val BORDE_M = 1.0
        private const val SEPARACION_M = 20.0
    }
}
