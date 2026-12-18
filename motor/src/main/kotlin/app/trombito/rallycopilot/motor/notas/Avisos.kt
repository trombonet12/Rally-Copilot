package app.trombito.rallycopilot.motor.notas

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.vias.Arista
import app.trombito.rallycopilot.motor.vias.Coincidencia
import app.trombito.rallycopilot.motor.vias.DatosNotasVias
import app.trombito.rallycopilot.motor.vias.EtiquetasVia
import app.trombito.rallycopilot.motor.vias.GrafoVias
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.SentidoUnico
import app.trombito.rallycopilot.motor.vias.Via
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Clave de celda: `cx` en los 32 bits altos y `cy` en los bajos. */
private const val BITS_CELDA = 32
private const val MASCARA_CELDA = 0xFFFFFFFFL

/**
 * Tipo de aviso de la hoja de notas y lo que se canta. [frase] es la frase suelta; los avisos de precaución
 * ([esCuidado]) se cantan en una nota como «cuidado» al principio de la frase más su [palabra] (vacía si es solo
 * «cuidado»). [plural] es el nombre en plural con el que se dice un grupo de avisos de este tipo muy seguidos
 * («grupo de tres resaltos», ver [GruposAvisos]); `null` si el tipo nunca se agrupa (stop, ceda, paso a nivel: cada
 * uno se canta, y tampoco las rasantes: cada cresta ciega se canta en su sitio).
 */
enum class TipoAviso(
    val frase: String,
    val esCuidado: Boolean = false,
    val palabra: String = frase,
    val plural: String? = null,
) {
    PUENTE("puente"),
    TUNEL("túnel"),
    ROTONDA("rotonda"),
    ESTRECHA("estrecha"),
    BACHE("cuidado, resalto", esCuidado = true, palabra = "resalto", plural = "resaltos"),
    BADEN("cuidado, badén", esCuidado = true, palabra = "badén", plural = "badenes"),
    BANDAS_SONORAS("bandas sonoras", plural = "bandas sonoras"),
    PASO_A_NIVEL("paso a nivel"),
    STOP("stop"),
    CEDA("ceda el paso"),
    SEMAFORO("semáforo", plural = "semáforos"),
    PASO_PEATONES("paso de peatones", plural = "pasos de peatones"),
    CRUCE("cruce", plural = "cruces"),
    RASANTE("rasante"),
    CAMBIO_RASANTE("cambio de rasante"),
    SALTO("salto"),
    COMPRESION("compresión"),
    CUIDADO("cuidado", esCuidado = true, palabra = ""),
}

/**
 * Aviso en [posicionM] metros desde el inicio de la ruta. [salidaRotonda] es, en el aviso de una rotonda, el número de
 * la salida que toma la ruta (1 = primera), si se pudo calcular sobre las vías: «rotonda, tercera salida».
 */
data class Aviso(
    val posicionM: Double,
    val tipo: TipoAviso,
    val salidaRotonda: Int? = null,
) {
    /** Lo que se canta suelto: la frase del tipo y, en una rotonda, su salida. */
    val frase: String get() = conSalida(tipo.frase)

    /** Lo que se canta unido a una nota; vacío si es solo «cuidado». */
    val palabra: String get() = if (tipo.palabra.isEmpty()) "" else conSalida(tipo.palabra)

    private fun conSalida(texto: String): String {
        val ordinal = if (tipo == TipoAviso.ROTONDA) salidaRotonda?.let { ORDINALES.getOrNull(it - 1) } else null
        return if (ordinal == null) texto else "$texto, $ordinal salida"
    }

    private companion object {
        val ORDINALES = "primera segunda tercera cuarta quinta sexta séptima octava novena décima".split(' ')
    }
}

/**
 * Datos de las vías que enriquecen la hoja: el índice espacial, el grafo y los datos de `vias-notas`; [umbrales]
 * son los del detector de rasantes.
 */
class ContextoVias(
    val indice: IndiceVias,
    val grafo: GrafoVias,
    val datosNotas: DatosNotasVias,
    val umbrales: UmbralesRasantes = UmbralesRasantes(),
)

/**
 * Avisos extraídos de una ruta (ordenados y sin duplicados del mismo tipo a menos de 30 m) y posiciones de los
 * `hazard:curve` que no se han convertido en aviso: la hoja los une a la curva cercana o los canta como «cuidado».
 */
class AvisosRuta(
    val avisos: List<Aviso>,
    val curvasPeligrosasM: List<Double>,
    /** Tramos de la ruta (metros desde el inicio) que van por una rotonda (`junction=roundabout` o `circular`). */
    val rotondasM: List<ClosedFloatingPointRange<Double>> = emptyList(),
)

/**
 * Rotondas de la ruta que no salen de las etiquetas de la vía: las de un solo nodo, y la salida de las de anillo.
 * Aparte de [ExtractorAvisos] para no inflarlo.
 */
private class RotondasDeRuta(
    private val contexto: ContextoVias,
) {
    /**
     * Rotondas de un solo nodo (`highway=mini_roundabout`, nodo `mini_roundabout` de los datos): el tramo de la ruta a
     * [RADIO_MINI_M] a cada lado de donde pasa por el nodo. Como los demás nodos, solo cuenta si es de una vía que la
     * ruta sigue en ese tramo ([ViasSeguidas]) y no de una paralela. No tiene anillo en los datos, así que no se
     * calcula su salida.
     */
    fun minis(
        ruta: List<PuntoGeo>,
        seguidas: ViasSeguidas,
    ): List<ClosedFloatingPointRange<Double>> {
        val plana = RutaPlana(ruta)
        return contexto.datosNotas.nodos
            .filter { it.tipo == NODO_MINI_ROTONDA }
            .mapNotNull { nodo ->
                plana
                    .proyectar(nodo.punto, RADIO_NODO_M)
                    ?.takeIf { seguidas.esDeLaRuta(contexto.grafo.aristas(nodo.punto), it) }
                    ?.posicionM
            }.map { maxOf(0.0, it - RADIO_MINI_M)..(it + RADIO_MINI_M) }
    }

    /**
     * El aviso de rotonda con la salida que toma la ruta: el anillo se recorre desde el punto de entrada hasta el
     * de salida de la ruta ([GrafoVias.ordinalSalidaRotonda], el mismo cálculo que usa la navegación). Sin anillo en
     * los datos o si no llega de uno al otro se queda sin salida («rotonda»).
     */
    fun conSalida(
        aviso: Aviso,
        rotondas: List<ClosedFloatingPointRange<Double>>,
        muestras: List<AlturasRuta.Muestra>,
    ): Aviso {
        val tramo = rotondas.firstOrNull { it.start == aviso.posicionM }
        if (aviso.tipo != TipoAviso.ROTONDA || tramo == null) return aviso

        fun punto(s: Double) = muestras[(s / AlturasRuta.PASO_M).roundToInt().coerceIn(0, muestras.lastIndex)].punto
        val salida = contexto.grafo.ordinalSalidaRotonda(punto(tramo.start), punto(tramo.endInclusive))
        return aviso.copy(salidaRotonda = salida)
    }

    private companion object {
        const val RADIO_NODO_M = 12.0
        const val RADIO_MINI_M = 15.0
        const val NODO_MINI_ROTONDA = "mini_roundabout"
    }
}

/** Ordena por posición (y tipo) y descarta los del mismo tipo a menos de [SEPARACION_MIN_M] de uno ya elegido. */
internal fun List<Aviso>.sinDuplicados(): List<Aviso> {
    val elegidos = ArrayList<Aviso>()
    for (a in sortedWith(compareBy<Aviso>({ it.posicionM }, { it.tipo.ordinal }))) {
        if (elegidos.none { it.tipo == a.tipo && abs(it.posicionM - a.posicionM) < SEPARACION_MIN_M }) elegidos.add(a)
    }
    return elegidos
}

private const val SEPARACION_MIN_M = 30.0

/**
 * Extrae los avisos de una ruta a partir de las etiquetas OSM de las vías por las que pasa (muestras cada
 * [AlturasRuta.PASO_M] m casadas con el [IndiceVias]), los nodos de aviso, los cruces del [GrafoVias] y las
 * rasantes del perfil de alturas. Puro y determinista.
 */
class ExtractorAvisos(
    private val contexto: ContextoVias,
) {
    /** Avisos de [ruta]; vacío si tiene menos de dos puntos distintos. */
    fun extraer(ruta: List<PuntoGeo>): AvisosRuta {
        val muestras = AlturasRuta.muestrear(ruta)
        if (muestras.isEmpty()) return AvisosRuta(emptyList(), emptyList())
        val tramos = LectorTramos(contexto).leer(muestras)
        val nodos = avisosDeNodos(ruta, tramos.seguidas)
        val enRotonda = RotondasDeRuta(contexto)
        val minis = enRotonda.minis(ruta, tramos.seguidas)
        val rotondas = tramos.rotondas + minis
        val cruces = crucesFueraDeRotondas(ruta, rotondas, tramos.seguidas)
        val rasantes = rasantes(ruta, tramos.estructuraPorMuestra).filterNot { esDelResalto(it, nodos.avisos) }
        val deTramos = tramos.avisos.map { enRotonda.conSalida(it, tramos.rotondas, muestras) }
        val avisos = deTramos + minis.map { Aviso(it.start, TipoAviso.ROTONDA) } + nodos.avisos + cruces + rasantes
        return AvisosRuta(
            avisos.sinDuplicados(),
            (tramos.curvasPeligrosasM + nodos.curvasPeligrosasM).sorted(),
            rotondas,
        )
    }

    private fun avisosDeNodos(
        ruta: List<PuntoGeo>,
        seguidas: ViasSeguidas,
    ): AvisosRuta {
        val plana = RutaPlana(ruta)
        val (curvas, resto) =
            contexto.datosNotas.nodos
                .mapNotNull { nodo ->
                    ClaseNodo.de(nodo.tipo)?.let { clase ->
                        val sobreRuta = plana.proyectar(nodo.punto, RADIO_NODO_M)
                        val aristas = contexto.grafo.aristas(nodo.punto)
                        sobreRuta
                            ?.takeIf { seguidas.esDeLaRuta(aristas, it) }
                            ?.takeIf { !esDeOtraVia(clase, aristas, seguidas.deLaRutaEn(it.posicionM)) }
                            ?.let { clase to it.posicionM }
                    }
                }.partition { it.first == ClaseNodo.CURVA_PELIGROSA }
        return AvisosRuta(resto.map { Aviso(it.second, it.first.aviso) }, curvas.map { it.second })
    }

    /**
     * STOP y CEDA de un cruce que son de la otra vía: la ruta llega desde una vía de mayor rango que las demás, o de
     * igual rango y siguiendo la misma `ref` (entra y sale por ella). Si la ruta llega por una vía de menor rango o
     * empatada sin `ref`, se avisa. Fuera de un cruce (menos de 3 ramas) siempre se avisa.
     */
    private fun esDeOtraVia(
        clase: ClaseNodo,
        aristas: List<Arista>,
        viasRuta: Set<Long>,
    ): Boolean {
        val esCruce = aristas.sumOf { ramas(it) } >= RAMAS_CRUCE
        return (clase == ClaseNodo.STOP || clase == ClaseNodo.CEDA) && esCruce && llegaPorLaPrincipal(aristas, viasRuta)
    }

    private fun llegaPorLaPrincipal(
        aristas: List<Arista>,
        viasRuta: Set<Long>,
    ): Boolean {
        val deRuta = aristas.filter { it.via.id in viasRuta }
        val mismaRef =
            deRuta
                .filter { it.via.ref != null }
                .groupBy { it.via.ref }
                .values
                .any { grupo -> grupo.sumOf { ramas(it) } >= 2 }
        val rangoRuta = deRuta.maxOfOrNull { GrafoVias.rangoClase(it.via.clase) } ?: 0
        val rangoOtras = aristas.filter { it.via.id !in viasRuta }.maxOfOrNull { GrafoVias.rangoClase(it.via.clase) }
        return when {
            rangoOtras == null -> false
            else -> rangoRuta > rangoOtras || (mismaRef && rangoRuta == rangoOtras)
        }
    }

    /** Direcciones en que se puede salir del nodo por esta arista (1 en un extremo de la vía, 2 en medio). */
    private fun ramas(arista: Arista): Int =
        (if (arista.indice > 0) 1 else 0) + (if (arista.indice < arista.via.puntos.size - 1) 1 else 0)

    private fun crucesFueraDeRotondas(
        ruta: List<PuntoGeo>,
        rotondas: List<ClosedFloatingPointRange<Double>>,
        seguidas: ViasSeguidas,
    ): List<Aviso> =
        contexto.grafo
            .crucesConNodo(ruta)
            .filter { c ->
                rotondas.none { c.posicionM >= it.start - ANTES_ROTONDA_M && c.posicionM <= it.endInclusive }
            }.filter { c ->
                // Un nodo solo de vías ajenas a la ruta en ese tramo (la carretera bajo un puente) no es un cruce.
                contexto.grafo.aristas(c.nodo).any { it.via.id in seguidas.deLaRutaEn(c.posicionM) }
            }.filterNot {
                esEntradaOSalidaDeAutovia(contexto.grafo.aristas(it.nodo), seguidas.deLaRutaEn(it.posicionM))
            }.map { Aviso(it.posicionM, TipoAviso.CRUCE) }

    /**
     * Un cambio de rasante a [JUNTO_AL_RESALTO_M] o menos de un resalto, badén o bandas sonoras es el propio resalto
     * leído por el MDT: se canta el aviso de la carretera y no los dos a la vez.
     */
    private fun esDelResalto(
        rasante: Aviso,
        deNodos: List<Aviso>,
    ): Boolean =
        rasante.tipo == TipoAviso.CAMBIO_RASANTE &&
            deNodos.any { it.tipo in AVISOS_DE_RESALTO && abs(it.posicionM - rasante.posicionM) <= JUNTO_AL_RESALTO_M }

    /**
     * Rasantes del perfil de alturas ya limpio ([LimpiezaAlturas]: escalones imposibles del MDT y estructuras cortas
     * interpolados, no descartados alrededor), de modo que una cresta o una compresión reales junto a un puente o una
     * horquilla siguen saliendo.
     */
    private fun rasantes(
        ruta: List<PuntoGeo>,
        estructura: BooleanArray,
    ): List<Aviso> {
        val crudas = AlturasRuta.calcular(ruta, contexto.indice, contexto.datosNotas.perfiles, grafo = contexto.grafo)
        val alturas = LimpiezaAlturas.limpiar(crudas, estructura)
        return DetectorRasantes(contexto.umbrales).detectar(alturas).map {
            Aviso(
                it.posicionM,
                when (it.tipo) {
                    TipoRasante.RASANTE -> TipoAviso.RASANTE
                    TipoRasante.CAMBIO_RASANTE -> TipoAviso.CAMBIO_RASANTE
                    TipoRasante.SALTO -> TipoAviso.SALTO
                    TipoRasante.COMPRESION -> TipoAviso.COMPRESION
                },
            )
        }
    }

    private companion object {
        const val RADIO_NODO_M = 12.0
        const val ANTES_ROTONDA_M = 25.0
        const val RAMAS_CRUCE = 3
        const val JUNTO_AL_RESALTO_M = 15.0
        val AVISOS_DE_RESALTO = setOf(TipoAviso.BACHE, TipoAviso.BADEN, TipoAviso.BANDAS_SONORAS)
    }
}

/**
 * En autovía no se cantan cruces: la vía de la ruta en el nodo es motorway, trunk o un `*_link`, o todas las demás
 * ramas son `*_link` (las salidas que toma la ruta ya las canta la navegación).
 */
private fun esEntradaOSalidaDeAutovia(
    aristas: List<Arista>,
    viasRuta: Set<Long>,
): Boolean {
    val (deRuta, otras) = aristas.partition { it.via.id in viasRuta }
    return deRuta.any { esAutovia(it.via.clase) } ||
        (otras.isNotEmpty() && otras.all { it.via.clase.endsWith("_link") })
}

private fun esAutovia(clase: String): Boolean = clase == "motorway" || clase == "trunk" || clase.endsWith("_link")

/** Clasificación de los tipos crudos de los nodos `N` de `vias-notas`. */
private enum class ClaseNodo(
    val aviso: TipoAviso,
) {
    BACHE(TipoAviso.BACHE),
    BADEN(TipoAviso.BADEN),
    BANDAS_SONORAS(TipoAviso.BANDAS_SONORAS),
    PASO_A_NIVEL(TipoAviso.PASO_A_NIVEL),
    STOP(TipoAviso.STOP),
    CEDA(TipoAviso.CEDA),
    SEMAFORO(TipoAviso.SEMAFORO),
    PASO_PEATONES(TipoAviso.PASO_PEATONES),
    CUIDADO(TipoAviso.CUIDADO),
    CURVA_PELIGROSA(TipoAviso.CUIDADO),
    ;

    companion object {
        /**
         * Valores de `traffic_calming` que son un resalto: los lomos, las mesetas, los cojines, las chicanas y los
         * estrechamientos (`chicane`, `choker`) y `yes`, el genérico (sin tipo concreto).
         */
        private val BACHES =
            setOf(
                "bump",
                "hump",
                "table",
                "cushion",
                "speed_bump",
                "speed_hump",
                "speed_table",
                "chicane",
                "choker",
                "yes",
            )

        /** Valores de `traffic_calming` que son bandas sonoras (aviso propio, no un resalto). */
        private val BANDAS = setOf("rumble_strip", "rumble_strips")

        /** Valores de `crossing=*` que no son un paso señalizado: no se avisan. */
        private val CRUCES_NO_SENALIZADOS = setOf("no", "unmarked")

        /**
         * Paso de peatones: `highway=crossing` (tipo crudo `crossing`) o `crossing=<valor>` (`crossing:<valor>`, p. ej.
         * `crossing:zebra`), salvo `no` y `unmarked` (sin marcas en el suelo).
         */
        private fun esPasoDePeatones(tipo: String): Boolean =
            tipo == "crossing" ||
                (tipo.startsWith("crossing:") && tipo.removePrefix("crossing:") !in CRUCES_NO_SENALIZADOS)

        /** Los tipos crudos que dan la misma clase siempre, sin condiciones. */
        private val FIJOS: Map<String, ClaseNodo> =
            buildMap {
                BACHES.forEach { put(it, BACHE) }
                BANDAS.forEach { put(it, BANDAS_SONORAS) }
                listOf("dip", "ford").forEach { put(it, BADEN) }
                listOf("level_crossing", "railway_crossing").forEach { put(it, PASO_A_NIVEL) }
                put("hazard:curve", CURVA_PELIGROSA)
                put("hazard", CUIDADO)
                put("stop", STOP)
                put("give_way", CEDA)
                put("traffic_signals", SEMAFORO)
            }

        /** Clase del nodo de tipo [tipo], o null si no merece aviso. */
        fun de(tipo: String): ClaseNodo? =
            FIJOS[tipo]
                ?: when {
                    tipo.startsWith("hazard:") -> CUIDADO
                    esPasoDePeatones(tipo) -> PASO_PEATONES
                    else -> null
                }
    }
}

/**
 * Resultado de recorrer las muestras: avisos de tramo, rotondas (rangos en metros), vías de la ruta, curvas peligrosas
 * y extremos (inicio y fin) de los puentes y túneles, donde el MDT da rasantes falsas.
 */
private class Tramos(
    val avisos: List<Aviso>,
    val rotondas: List<ClosedFloatingPointRange<Double>>,
    val seguidas: ViasSeguidas,
    val curvasPeligrosasM: List<Double>,
    val estructuraPorMuestra: BooleanArray,
)

/**
 * Recorre las muestras de la ruta y emite un aviso al empezar cada tramo con túnel, rotonda o vía estrecha, al empezar
 * un `hazard` de vía y al empezar un puente notorio ([SeguimientoPuente]: la ruta va por su tablero y mide
 * [LONGITUD_MINIMA_PUENTE_M] o más, o la vía tiene nombre de agua). Las muestras sin vía cercana conservan el estado
 * anterior (no cortan el tramo).
 */
private class LectorTramos(
    private val contexto: ContextoVias,
) {
    private val activos = BooleanArray(TIPOS.size)
    private val inicios = DoubleArray(TIPOS.size)
    private val avisos = ArrayList<Aviso>()
    private val rotondas = ArrayList<ClosedFloatingPointRange<Double>>()
    private val viasPorMuestra = ArrayList<Long?>()
    private val curvasPeligrosas = ArrayList<Double>()
    private val estructuraPorMuestra = ArrayList<Boolean>()
    private var peligroPrevio: String? = null
    private var enEstructura = false
    private val puente = SeguimientoPuente()

    fun leer(muestras: List<AlturasRuta.Muestra>): Tramos {
        val seguidor = AlturasRuta.ViaDeMuestras(contexto.indice, grafo = contexto.grafo)
        muestras.forEachIndexed { k, m ->
            val coincidencia = seguidor.siguiente(m)
            viasPorMuestra.add(coincidencia?.via?.id)
            if (coincidencia != null) {
                val etiquetas = contexto.datosNotas.etiquetas[coincidencia.via.id]
                val s = k * AlturasRuta.PASO_M
                val banderas = banderas(coincidencia.via, etiquetas)
                enEstructura = esEstructura(coincidencia.via, banderas)
                actualizarTramos(s, banderas)
                // Un puente a más de RADIO_PUENTE_M es un hueco (la ruta no va por él, pero no lo corta): se conserva.
                if (!puenteLejano(coincidencia, banderas)) {
                    val enPuente = esPuenteDeLaRuta(coincidencia, banderas)
                    puente.actualizar(s, enPuente, coincidencia.via.nombre)?.let(avisos::add)
                }
                actualizarPeligro(s, etiquetas?.hazard)
            }
            estructuraPorMuestra.add(enEstructura)
        }
        val fin = (muestras.size - 1) * AlturasRuta.PASO_M
        if (activos[POS_ROTONDA]) rotondas.add(inicios[POS_ROTONDA]..fin)
        return Tramos(
            avisos,
            rotondas,
            ViasSeguidas(viasPorMuestra),
            curvasPeligrosas,
            estructuraPorMuestra.toBooleanArray(),
        )
    }

    private fun actualizarTramos(
        s: Double,
        banderas: BooleanArray,
    ) {
        for (t in TIPOS.indices) {
            if (banderas[t] && !activos[t]) {
                if (t != POS_PUENTE) avisos.add(Aviso(s, TIPOS[t])) // el puente avisa por [puente], si es notorio
                inicios[t] = s
            } else if (!banderas[t] && activos[t] && t == POS_ROTONDA) {
                rotondas.add(inicios[t]..s)
            }
            activos[t] = banderas[t]
        }
    }

    /**
     * Puente, túnel o vía con `layer` distinto de 0 (estructura aunque no lleve `bridge` ni `tunnel`: no emite aviso de
     * puente ni de túnel): su altura en el MDT no es la del terreno si es corta ([LimpiezaAlturas]).
     */
    private fun esEstructura(
        via: Via,
        banderas: BooleanArray,
    ): Boolean = banderas[POS_PUENTE] || banderas[POS_TUNEL] || (via.layer != null && via.layer != 0)

    /** La vía más cercana lleva `bridge` pero está más allá de [RADIO_PUENTE_M]: ni confirma ni corta el puente. */
    private fun puenteLejano(
        coincidencia: Coincidencia,
        banderas: BooleanArray,
    ): Boolean =
        banderas[POS_PUENTE] && (coincidencia.via.layer ?: 0) >= 0 && coincidencia.distanciaMetros > RADIO_PUENTE_M

    /**
     * La ruta va por el tablero: la vía que sigue lleva `bridge`, no está a un nivel inferior (`layer` negativo:
     * pasa bajo otra vía) y la ruta va pegada a ella (ver [puenteLejano]), no a la carretera de al lado. La carretera
     * bajo un puente ajeno no cuenta: el seguidor de muestras ([AlturasRuta.ViaDeMuestras]) la mantiene por
     * continuidad de nivel y su vía no lleva `bridge`.
     */
    private fun esPuenteDeLaRuta(
        coincidencia: Coincidencia,
        banderas: BooleanArray,
    ): Boolean = banderas[POS_PUENTE] && (coincidencia.via.layer ?: 0) >= 0

    private fun actualizarPeligro(
        s: Double,
        peligro: String?,
    ) {
        if (peligro != null && peligro != peligroPrevio) {
            if (peligro.contains("curve")) curvasPeligrosas.add(s) else avisos.add(Aviso(s, TipoAviso.CUIDADO))
        }
        peligroPrevio = peligro
    }

    private fun banderas(
        via: Via,
        e: EtiquetasVia?,
    ): BooleanArray =
        booleanArrayOf(
            e?.bridge.let { it != null && it != "no" },
            e?.tunnel.let { it != null && it != "no" && it != "culvert" },
            via.esRotonda || e?.junction in JUNCTIONS_ROTONDA,
            e != null && estrecha(via, e),
        )

    /** Un carril sin sentido único, o menos de 5 m de ancho. */
    private fun estrecha(
        via: Via,
        e: EtiquetasVia,
    ): Boolean =
        (e.lanes == 1 && via.sentidoUnico == SentidoUnico.NO) || (e.width != null && e.width < ANCHO_ESTRECHA_M)

    private companion object {
        val TIPOS = listOf(TipoAviso.PUENTE, TipoAviso.TUNEL, TipoAviso.ROTONDA, TipoAviso.ESTRECHA)
        val POS_ROTONDA = TIPOS.indexOf(TipoAviso.ROTONDA)
        val POS_PUENTE = TIPOS.indexOf(TipoAviso.PUENTE)
        val POS_TUNEL = TIPOS.indexOf(TipoAviso.TUNEL)
        const val ANCHO_ESTRECHA_M = 5.0
        val JUNCTIONS_ROTONDA = setOf("roundabout", "circular")
    }
}

/**
 * La vía que sigue la ruta en cada muestra (cada [AlturasRuta.PASO_M] m; null si no hay vía a la vista), con la
 * continuidad de nivel y de conexión de [AlturasRuta.ViaDeMuestras]. Un nodo de aviso solo es de la ruta si es de una
 * vía que la ruta recorre **en ese punto**: no basta con que la ruta toque esa vía en otro sitio (el resalto de la
 * vía de servicio paralela) ni con que caiga en planta sobre ella (la rotonda elevada sobre la autovía).
 */
private class ViasSeguidas(
    private val porMuestra: List<Long?>,
) {
    /** Ids de las vías seguidas a [VENTANA_M] o menos de [posicionM] (metros desde el inicio de la ruta). */
    fun deLaRutaEn(posicionM: Double): Set<Long> {
        val k = (posicionM / AlturasRuta.PASO_M).roundToInt()
        val desde = (k - VENTANA_MUESTRAS).coerceAtLeast(0)
        val hasta = (k + VENTANA_MUESTRAS).coerceAtMost(porMuestra.lastIndex)
        return (desde..hasta).mapNotNullTo(HashSet()) { porMuestra[it] }
    }

    /**
     * El nodo de [aristas] proyectado en [sobreRuta] es de la ruta: es vértice de una vía seguida en ese tramo; si no
     * es vértice de ninguna vía (nodo de un camino que los datos no traen), solo si está pegado a la ruta
     * ([RADIO_SIN_VIA_M]) y no a una calle contigua.
     */
    fun esDeLaRuta(
        aristas: List<Arista>,
        sobreRuta: RutaPlana.Proyeccion,
    ): Boolean =
        if (aristas.isEmpty()) {
            sobreRuta.distanciaM <= RADIO_SIN_VIA_M
        } else {
            val seguidas = deLaRutaEn(sobreRuta.posicionM)
            aristas.any { it.via.id in seguidas }
        }

    private companion object {
        const val VENTANA_MUESTRAS = 3
        const val RADIO_SIN_VIA_M = 6.0
    }
}

/**
 * Ruta proyectada a metros locales (misma proyección que [AlturasRuta] y [Remuestreo], así que las posiciones
 * coinciden con las de las curvas) con una rejilla de segmentos para proyectar puntos cercanos.
 */
private class RutaPlana(
    ruta: List<PuntoGeo>,
) {
    private val plano = ProyeccionPlana.deTraza(ruta)
    private val xs = DoubleArray(ruta.size) { plano.x(ruta[it]) }
    private val ys = DoubleArray(ruta.size) { plano.y(ruta[it]) }
    private val acumulada = DoubleArray(ruta.size)
    private val rejilla = HashMap<Long, MutableList<Int>>()

    init {
        for (i in 1 until ruta.size) {
            acumulada[i] = acumulada[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
        }
        for (i in 0 until ruta.size - 1) {
            for (cx in celda(minOf(xs[i], xs[i + 1]))..celda(maxOf(xs[i], xs[i + 1]))) {
                for (cy in celda(minOf(ys[i], ys[i + 1]))..celda(maxOf(ys[i], ys[i + 1]))) {
                    rejilla.getOrPut(clave(cx, cy)) { ArrayList() }.add(i)
                }
            }
        }
    }

    /** Proyección de [punto] (posición y distancia a la ruta) si cae a [maxM] o menos de ella; si no, null. */
    fun proyectar(
        punto: PuntoGeo,
        maxM: Double,
    ): Proyeccion? {
        val px = plano.x(punto)
        val py = plano.y(punto)
        return segmentosCercanos(px, py, maxM)
            .mapNotNull { evaluar(it, px, py, maxM) }
            .minWithOrNull(compareBy({ it.distanciaM }, { it.posicionM }))
    }

    /** Proyección de un punto sobre un segmento: distancia a él y posición a lo largo de la ruta. */
    class Proyeccion(
        val distanciaM: Double,
        val posicionM: Double,
    )

    private fun segmentosCercanos(
        px: Double,
        py: Double,
        maxM: Double,
    ): List<Int> =
        (celda(px - maxM)..celda(px + maxM)).flatMap { cx ->
            (celda(py - maxM)..celda(py + maxM)).flatMap { cy -> rejilla[clave(cx, cy)].orEmpty() }
        }

    private fun evaluar(
        i: Int,
        px: Double,
        py: Double,
        maxM: Double,
    ): Proyeccion? {
        val t = fraccion(i, px, py)
        val d = hypot(px - (xs[i] + t * (xs[i + 1] - xs[i])), py - (ys[i] + t * (ys[i + 1] - ys[i])))
        return if (d <= maxM) Proyeccion(d, acumulada[i] + t * (acumulada[i + 1] - acumulada[i])) else null
    }

    private fun fraccion(
        i: Int,
        px: Double,
        py: Double,
    ): Double {
        val dx = xs[i + 1] - xs[i]
        val dy = ys[i + 1] - ys[i]
        val largo2 = dx * dx + dy * dy
        return if (largo2 == 0.0) 0.0 else (((px - xs[i]) * dx + (py - ys[i]) * dy) / largo2).coerceIn(0.0, 1.0)
    }

    private fun celda(metros: Double): Int = floor(metros / CELDA_M).toInt()

    private fun clave(
        cx: Int,
        cy: Int,
    ): Long = (cx.toLong() shl BITS_CELDA) or (cy.toLong() and MASCARA_CELDA)

    private companion object {
        const val CELDA_M = 25.0
    }
}
