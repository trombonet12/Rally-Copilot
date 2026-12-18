package app.trombito.rallycopilot.motor.ruta

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.geo.Rumbo
import app.trombito.rallycopilot.motor.geo.distanciaASegmento
import app.trombito.rallycopilot.motor.geo.fraccionEnSegmento
import app.trombito.rallycopilot.motor.vias.Arista
import app.trombito.rallycopilot.motor.vias.GrafoVias
import app.trombito.rallycopilot.motor.vias.IndiceVias
import app.trombito.rallycopilot.motor.vias.SeguidorVia
import app.trombito.rallycopilot.motor.vias.SentidoUnico
import app.trombito.rallycopilot.motor.vias.Via
import java.util.PriorityQueue
import kotlin.math.floor
import kotlin.math.hypot

/**
 * Un trozo de la exploración visual: la polilínea de [puntos] (en el sentido en que se recorrió) de la vía [viaId] y su
 * [orden] de descubrimiento (0 es lo primero que se abrió desde el origen).
 */
data class SegmentoExploracion(
    val orden: Int,
    val viaId: Long,
    val puntos: List<PuntoGeo>,
)

private const val BITS_CELDA = 32
private const val MASCARA_CELDA = 0xFFFFFFFFL
private const val KMH_A_MS = 3.6

/** Velocidad de referencia por clase de vía (km/h): solo da forma a la búsqueda (prefiere las vías importantes). */
private val VELOCIDAD_KMH =
    mapOf(
        "motorway" to 100.0,
        "trunk" to 90.0,
        "primary" to 80.0,
        "secondary" to 65.0,
        "tertiary" to 50.0,
        "unclassified" to 40.0,
        "residential" to 30.0,
        "living_street" to 15.0,
    )
private const val VELOCIDAD_OTRAS_KMH = 30.0

/** Velocidad con la que la heurística estima lo que falta: una intermedia, para que la búsqueda apunte al destino. */
private const val VELOCIDAD_HEURISTICA_KMH = 50.0

/** Peso de la heurística (> 1): la búsqueda se lanza hacia el destino en vez de abrirse en círculo. */
private const val PESO_HEURISTICA = 1.5

/**
 * Las rutas ya calculadas por las que se acota [ExploracionVisual.explorar]: solo se pasa por vías a [anchoM] metros o
 * menos de alguna de ellas.
 */
class PasilloExploracion(
    val rutas: List<List<PuntoGeo>>,
    val anchoM: Double = ExploracionVisual.ANCHO_PASILLO_M,
)

/**
 * Exploración visual de una ruta («el copiloto prueba caminos») y camino probable en conducción libre. Es solo
 * decoración: una búsqueda tipo A* sobre la red de vías (nodos = coordenadas compartidas, ver [GrafoVias]) que no
 * calcula la ruta de verdad (eso lo hace Valhalla) sino que enseña, en el orden en que se abren, las vías por las que
 * «mira». Los índices propios son perezosos; con [grafo] compartido con la app construir una instancia no cuesta nada.
 */
@Suppress("TooManyFunctions", "ReturnCount") // búsqueda, conectividad y camino probable comparten el grafo
class ExploracionVisual(
    private val indice: IndiceVias,
    private val grafo: GrafoVias = GrafoVias(indice.vias),
) {
    private val plano = ProyeccionPlana(PuntoGeo(indice.latReferencia, 0.0))

    /** Extremos de vía por celda de [TOLERANCIA_EXTREMOS_M]: unen extremos que no comparten nodo por poco. */
    private val extremos: Map<Long, List<Arista>> by lazy {
        val mapa = HashMap<Long, MutableList<Arista>>()
        for (via in indice.vias) {
            for (i in listOf(0, via.puntos.lastIndex)) {
                val p = via.puntos[i]
                mapa.getOrPut(clave(celda(plano.x(p)), celda(plano.y(p)))) { ArrayList() }.add(Arista(via, i))
            }
        }
        mapa
    }

    /**
     * Si la red tiene conectividad usable: al menos la mitad de los extremos de las vías (en una muestra de
     * [MUESTRA_VIAS]) comparten nodo con otra vía o quedan a [TOLERANCIA_EXTREMOS_M] o menos de un extremo ajeno. Con
     * datos sin cruces (vías sueltas) es falso y [explorar] no devuelve nada.
     */
    val conectividadUsable: Boolean by lazy {
        val vias = indice.vias
        var total = 0
        var conectados = 0
        if (vias.isNotEmpty()) {
            val paso = maxOf(1, vias.size / MUESTRA_VIAS)
            for (k in vias.indices step paso) {
                val via = vias[k]
                for (p in listOf(via.puntos.first(), via.puntos.last())) {
                    total++
                    if (conectaConOtra(via, p)) conectados++
                }
            }
        }
        total > 0 && conectados >= total * FRACCION_CONECTADA
    }

    private fun conectaConOtra(
        via: Via,
        p: PuntoGeo,
    ): Boolean = grafo.aristas(p).any { it.via.id != via.id } || extremosCercanos(p).any { it.via.id != via.id }

    /**
     * Segmentos que se abren buscando de [origen] a [destino], ordenados por descubrimiento: una búsqueda tipo A*
     * (coste = tiempo por clase de vía, heurística = distancia en línea recta al destino con [PESO_HEURISTICA]) que
     * respeta los sentidos únicos y para al llegar a unos [RADIO_LLEGADA_M] del destino, al tocar [maxVias] vías
     * distintas o al alejarse [maxMetros] del origen por la red. Vacío si no hay conectividad usable (la capa solo
     * anima entonces las candidatas), si no hay vía a [RADIO_ORIGEN_M] del origen o con [maxVias] sin valor.
     * [cancelado] se consulta cada [PASO_CANCELACION] nodos abiertos: si devuelve verdadero la búsqueda se abandona y
     * no devuelve nada (el resultado ya no hace falta y no debe seguir gastando CPU). Con [pasillo] (las rutas ya
     * calculadas) la búsqueda solo pasa por vías a [PasilloExploracion.anchoM] o menos de alguna de esas rutas: sale
     * barata y no se abre por toda la región.
     */
    @Suppress("LongParameterList") // origen, destino, topes, cancelación y pasillo: cada uno es una entrada distinta
    fun explorar(
        origen: PuntoGeo,
        destino: PuntoGeo,
        maxVias: Int = MAX_VIAS,
        maxMetros: Double = MAX_METROS,
        cancelado: () -> Boolean = { false },
        pasillo: PasilloExploracion? = null,
    ): List<SegmentoExploracion> {
        if (maxVias <= 0 || !conectividadUsable) return emptyList()
        val inicio = verticeInicial(origen) ?: return emptyList()
        val limite = pasillo?.let { Pasillo(it.rutas, it.anchoM) }
        return Busqueda(destino, maxVias, maxMetros, cancelado, limite).ejecutar(inicio)
    }

    /**
     * Las vías a [anchoM] metros o menos de alguna de las [rutas]: sus puntos, remuestreados cada
     * [PASO_MUESTRA_PASILLO_M] m, en una rejilla de celdas de [anchoM] (basta mirar las 9 vecinas).
     */
    private inner class Pasillo(
        rutas: List<List<PuntoGeo>>,
        private val anchoM: Double,
    ) {
        private val celdas = HashMap<Long, MutableList<DoubleArray>>()

        init {
            for (ruta in rutas) {
                ruta.firstOrNull()?.let { anadir(it) }
                ruta.zipWithNext { a, b ->
                    val pasos = maxOf(1, Math.ceil(a.distanciaA(b) / PASO_MUESTRA_PASILLO_M).toInt())
                    for (k in 1..pasos) {
                        val f = k.toDouble() / pasos
                        anadir(PuntoGeo(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f))
                    }
                }
            }
        }

        private fun celdaDe(metros: Double) = floor(metros / anchoM).toInt()

        private fun anadir(p: PuntoGeo) {
            val x = plano.x(p)
            val y = plano.y(p)
            celdas.getOrPut(clave(celdaDe(x), celdaDe(y))) { ArrayList() }.add(doubleArrayOf(x, y))
        }

        fun contiene(p: PuntoGeo): Boolean {
            val x = plano.x(p)
            val y = plano.y(p)
            val cx = celdaDe(x)
            val cy = celdaDe(y)
            for (dx in -1..1) {
                for (dy in -1..1) {
                    val cerca = celdas[clave(cx + dx, cy + dy)]?.any { hypot(it[0] - x, it[1] - y) <= anchoM }
                    if (cerca == true) return true
                }
            }
            return false
        }
    }

    private val seguidor by lazy { SeguidorVia(indice, grafo = grafo) }

    /**
     * La vía por la que se circula en [posicion] (con [rumboGrados] si se conoce), con la histéresis del
     * [SeguidorVia] (no salta entre calles paralelas ni en los cruces); null si no hay vía a 25 m. Tiene estado propio,
     * independiente del seguidor de la app, y se serializa con un candado corto.
     */
    @Synchronized
    fun viaSeguida(
        posicion: PuntoGeo,
        rumboGrados: Double?,
    ): Via? = seguidor.actualizar(posicion, rumboGrados)?.via

    /** Vértice de la vía más cercana a [origen] (a [RADIO_ORIGEN_M] o menos) que está más cerca de él. */
    private fun verticeInicial(origen: PuntoGeo): PuntoGeo? {
        val via = indice.cercana(origen, null, RADIO_ORIGEN_M)?.via ?: return null
        return via.puntos.minByOrNull { it.distanciaA(origen) }
    }

    /** Vecinos por proximidad: extremos de otras vías a [TOLERANCIA_EXTREMOS_M] o menos de [p] (otro nodo). */
    private fun extremosCercanos(p: PuntoGeo): List<Arista> {
        val x = plano.x(p)
        val y = plano.y(p)
        val cx = celda(x)
        val cy = celda(y)
        val propia = GrafoVias.clave(p)
        val candidatos = (-1..1).flatMap { dx -> (-1..1).flatMap { dy -> extremos[clave(cx + dx, cy + dy)].orEmpty() } }
        return candidatos.filter { a ->
            val q = a.via.puntos[a.indice]
            hypot(plano.x(q) - x, plano.y(q) - y) <= TOLERANCIA_EXTREMOS_M && GrafoVias.clave(q) != propia
        }
    }

    private fun celda(metros: Double): Int = floor(metros / TOLERANCIA_EXTREMOS_M).toInt()

    private fun clave(
        cx: Int,
        cy: Int,
    ): Long = (cx.toLong() shl BITS_CELDA) or (cy.toLong() and MASCARA_CELDA)

    /** Punto de la red que la búsqueda tiene a la vista y cómo se llegó a él. */
    private class Estado(
        val punto: PuntoGeo,
        val g: Double,
        val distM: Double,
        val paso: Paso?,
    ) {
        var cerrado = false
    }

    /** Un paso entre dos puntos consecutivos de [via]: de `puntos[desde]` a `puntos[hasta]`. */
    private class Paso(
        val via: Via,
        val desde: Int,
        val hasta: Int,
    )

    private class Entrada(
        val f: Double,
        val clave: Long,
        val estado: Estado,
    )

    /** Junta los pasos que se descubren seguidos sobre una misma vía en una sola polilínea. */
    private class Acumulador {
        val segmentos = ArrayList<SegmentoExploracion>()
        private var viaId = -1L
        private var puntos = ArrayList<PuntoGeo>()

        fun agregar(paso: Paso) {
            val a = paso.via.puntos[paso.desde]
            val b = paso.via.puntos[paso.hasta]
            val continua =
                puntos.isNotEmpty() && viaId == paso.via.id && GrafoVias.clave(puntos.last()) == GrafoVias.clave(a)
            if (!continua) {
                cerrar()
                viaId = paso.via.id
                puntos.add(a)
            }
            puntos.add(b)
        }

        fun cerrar() {
            if (puntos.size >= 2) segmentos.add(SegmentoExploracion(segmentos.size, viaId, puntos.toList()))
            puntos = ArrayList()
        }
    }

    private inner class Busqueda(
        private val destino: PuntoGeo,
        private val maxVias: Int,
        private val maxMetros: Double,
        private val cancelado: () -> Boolean,
        private val pasillo: Pasillo?,
    ) {
        private val planoDestino = ProyeccionPlana(destino)
        private val estados = HashMap<Long, Estado>()
        private val cola = PriorityQueue<Entrada>(compareBy<Entrada> { it.f })
        private val tocadas = HashSet<Long>()
        private val acumulador = Acumulador()

        fun ejecutar(inicio: PuntoGeo): List<SegmentoExploracion> {
            meter(Estado(inicio, 0.0, 0.0, null))
            var abiertos = 0
            var terminada = false
            while (cola.isNotEmpty() && abiertos < MAX_NODOS && !terminada) {
                val entrada = cola.poll()
                val estado = entrada.estado
                if (!estado.cerrado && estados[entrada.clave] === estado) {
                    abiertos++
                    terminada = abrir(estado)
                    if (abiertos % PASO_CANCELACION == 0 && cancelado()) return emptyList()
                }
            }
            acumulador.cerrar()
            return acumulador.segmentos
        }

        /** Cierra [estado], enseña el paso que llegó a él y lo expande; verdadero si la búsqueda debe terminar. */
        private fun abrir(estado: Estado): Boolean {
            estado.cerrado = true
            val paso = estado.paso
            val sigue = paso == null || emitir(paso)
            val llego = estado.punto.distanciaA(destino) <= RADIO_LLEGADA_M || (paso != null && pasaPorElDestino(paso))
            if (sigue && !llego && estado.distM < maxMetros) expandir(estado)
            return !sigue || llego
        }

        /** El paso (un segmento) pasa a [RADIO_LLEGADA_M] o menos del destino aunque sus vértices queden lejos. */
        private fun pasaPorElDestino(paso: Paso): Boolean {
            val a = paso.via.puntos[paso.desde]
            val b = paso.via.puntos[paso.hasta]
            val ax = planoDestino.x(a)
            val ay = planoDestino.y(a)
            val bx = planoDestino.x(b)
            val by = planoDestino.y(b)
            return distanciaASegmento(0.0, 0.0, ax, ay, bx, by) <= RADIO_LLEGADA_M
        }

        /** Da por descubierto el [paso]; falso si ya se tocaron [maxVias] vías y es de otra nueva. */
        private fun emitir(paso: Paso): Boolean {
            if (paso.via.id !in tocadas) {
                if (tocadas.size >= maxVias) return false
                tocadas.add(paso.via.id)
            }
            acumulador.agregar(paso)
            return true
        }

        private fun expandir(estado: Estado) {
            val aqui = estado.punto
            val salidas = grafo.aristas(aqui) + extremosCercanos(aqui)
            for (arista in salidas) {
                val via = arista.via
                for (direccion in intArrayOf(1, -1)) {
                    val j = arista.indice + direccion
                    if (!transitable(via, direccion, j)) continue
                    val salto = via.puntos[arista.indice].distanciaA(aqui)
                    val largo = via.puntos[arista.indice].distanciaA(via.puntos[j])
                    val g = estado.g + (salto + largo) / velocidadMs(via.clase)
                    relajar(via.puntos[j], g, estado.distM + salto + largo, Paso(via, arista.indice, j))
                }
            }
        }

        /** El paso de [via] hacia el índice [j] se puede dar: sentido permitido, dentro de la vía y del pasillo. */
        private fun transitable(
            via: Via,
            direccion: Int,
            j: Int,
        ): Boolean = permite(via, direccion) && j in via.puntos.indices && pasillo?.contiene(via.puntos[j]) != false

        private fun relajar(
            punto: PuntoGeo,
            g: Double,
            distM: Double,
            paso: Paso,
        ) {
            val existente = estados[GrafoVias.clave(punto)]
            if (existente == null || (!existente.cerrado && g < existente.g)) meter(Estado(punto, g, distM, paso))
        }

        private fun meter(estado: Estado) {
            val clave = GrafoVias.clave(estado.punto)
            estados[clave] = estado
            val h = estado.punto.distanciaA(destino) / (VELOCIDAD_HEURISTICA_KMH / KMH_A_MS)
            cola.add(Entrada(estado.g + PESO_HEURISTICA * h, clave, estado))
        }
    }

    /**
     * Camino probable por delante de [posicion] (hasta [largoMaxM] metros, 2 km por defecto), de más cerca a más
     * lejos; vacío si no hay nada creíble. Si alguna de las [trazasHabituales] pasa a [RADIO_TRAZA_M] o menos y va en
     * el sentido de [rumboGrados], se sigue esa traza. Si no, la continuación de [viaActual] (o de [viaSeguida]
     * si es null) en el sentido de la marcha, enlazando con la vía que sigue más recta cuando termina.
     */
    fun caminoProbable(
        posicion: PuntoGeo,
        rumboGrados: Double,
        viaActual: Via?,
        trazasHabituales: List<List<PuntoGeo>>,
        largoMaxM: Double = LARGO_PROBABLE_M,
    ): List<PuntoGeo> {
        val habitual = trazaHabitual(posicion, rumboGrados, trazasHabituales)
        if (habitual != null && largoDe(habitual) >= LARGO_MIN_UTIL_M) return recortar(habitual, largoMaxM)
        val via = viaActual ?: viaSeguida(posicion, rumboGrados) ?: return emptyList()
        return recortar(continuacion(posicion, rumboGrados, via, largoMaxM), largoMaxM)
    }

    /** La traza que mejor encaja con [posicion] y [rumbo], recortada desde la proyección y en el sentido de marcha. */
    private fun trazaHabitual(
        posicion: PuntoGeo,
        rumbo: Double,
        trazas: List<List<PuntoGeo>>,
    ): List<PuntoGeo>? {
        val local = ProyeccionPlana(posicion)
        var mejor: List<PuntoGeo>? = null
        var mejorPuntuacion = Double.POSITIVE_INFINITY
        for (traza in trazas) {
            val ajuste = mejorSegmento(local, traza, rumbo) ?: continue
            if (ajuste.puntuacion < mejorPuntuacion) {
                mejorPuntuacion = ajuste.puntuacion
                mejor = ajuste.camino
            }
        }
        return mejor
    }

    private class Ajuste(
        val puntuacion: Double,
        val camino: List<PuntoGeo>,
    )

    /** Segmento de [traza] más cercano al origen de [local] (dentro de [RADIO_TRAZA_M]) y su camino hacia delante. */
    private fun mejorSegmento(
        local: ProyeccionPlana,
        traza: List<PuntoGeo>,
        rumbo: Double,
    ): Ajuste? {
        var mejor: Ajuste? = null
        for (i in 0 until traza.size - 1) {
            val ax = local.x(traza[i])
            val ay = local.y(traza[i])
            val bx = local.x(traza[i + 1])
            val by = local.y(traza[i + 1])
            val t = fraccionEnSegmento(0.0, 0.0, ax, ay, bx, by)
            val distancia = hypot(ax + t * (bx - ax), ay + t * (by - ay))
            val desvio = Rumbo.diferencia(rumbo, Rumbo.deVector(bx - ax, by - ay))
            val adelante = desvio <= DESVIO_MAX_GRADOS
            val atras = desvio >= LLANO - DESVIO_MAX_GRADOS
            val puntuacion = distancia + minOf(desvio, LLANO - desvio) * PENALIZACION_M_POR_GRADO
            val frente = mejor?.puntuacion ?: Double.MAX_VALUE
            val vale = distancia <= RADIO_TRAZA_M && (adelante || atras) && puntuacion < frente
            if (vale) {
                val proyectado = local.aPunto(ax + t * (bx - ax), ay + t * (by - ay))
                val resto = if (adelante) traza.subList(i + 1, traza.size) else traza.subList(0, i + 1).asReversed()
                mejor = Ajuste(puntuacion, listOf(proyectado) + resto)
            }
        }
        return mejor
    }

    /** Continuación de [via] desde [posicion] en el sentido de [rumbo], pasando a la vía más recta al acabar. */
    private fun continuacion(
        posicion: PuntoGeo,
        rumbo: Double,
        via: Via,
        largoMaxM: Double,
    ): List<PuntoGeo> {
        val camino = ArrayList<PuntoGeo>()
        var actual = via
        var tramo = restoDeVia(posicion, rumbo, via)
        val visitadas = hashSetOf(via.id)
        var saltos = 0
        var seguir = true
        while (seguir && tramo.size >= 2 && saltos <= MAX_SALTOS) {
            camino.addAll(if (camino.isEmpty()) tramo else tramo.drop(1))
            val siguiente = if (largoDe(camino) >= largoMaxM) null else enlazar(camino, actual, visitadas)
            if (siguiente == null) {
                seguir = false
            } else {
                actual = siguiente.via
                visitadas.add(actual.id)
                tramo = siguiente.puntos
                saltos++
            }
        }
        return camino
    }

    /** Proyección de [posicion] sobre [via] y el resto de la vía en el sentido de [rumbo] (un punto solo si no hay). */
    private fun restoDeVia(
        posicion: PuntoGeo,
        rumbo: Double,
        via: Via,
    ): List<PuntoGeo> {
        val local = ProyeccionPlana(posicion)
        var indiceMejor = -1
        var tMejor = 0.0
        var distanciaMejor = Double.POSITIVE_INFINITY
        for (i in 0 until via.puntos.size - 1) {
            val ax = local.x(via.puntos[i])
            val ay = local.y(via.puntos[i])
            val bx = local.x(via.puntos[i + 1])
            val by = local.y(via.puntos[i + 1])
            val t = fraccionEnSegmento(0.0, 0.0, ax, ay, bx, by)
            val distancia = hypot(ax + t * (bx - ax), ay + t * (by - ay))
            if (distancia < distanciaMejor) {
                distanciaMejor = distancia
                indiceMejor = i
                tMejor = t
            }
        }
        if (indiceMejor < 0) return emptyList()
        val a = via.puntos[indiceMejor]
        val b = via.puntos[indiceMejor + 1]
        val adelante = Rumbo.diferencia(rumbo, Rumbo.entre(a, b)) <= LLANO / 2
        val proyectado = PuntoGeo(a.lat + (b.lat - a.lat) * tMejor, a.lon + (b.lon - a.lon) * tMejor)
        val resto = if (adelante) via.puntos.drop(indiceMejor + 1) else via.puntos.take(indiceMejor + 1).asReversed()
        return listOf(proyectado) + resto
    }

    private class Enlace(
        val via: Via,
        val puntos: List<PuntoGeo>,
    )

    /**
     * Vía en la que seguir al llegar al final de [camino] (que iba por [actual]): la que sale del último nodo con menos
     * giro (hasta [GIRO_MAX_GRADOS]), con un bonus si es la misma carretera (`ref`); respeta sentidos únicos y no
     * repite vías. Devuelve el resto de esa vía desde el nodo, o null si no hay por dónde seguir.
     */
    private fun enlazar(
        camino: List<PuntoGeo>,
        actual: Via,
        visitadas: Set<Long>,
    ): Enlace? {
        val fin = camino.last()
        val rumboSalida = rumboFinal(camino) ?: return null
        var mejor: Enlace? = null
        var mejorPuntuacion = Double.POSITIVE_INFINITY
        for (arista in grafo.aristas(fin)) {
            val via = arista.via
            if (via.id in visitadas) continue
            for (direccion in intArrayOf(1, -1)) {
                val j = arista.indice + direccion
                if (!permite(via, direccion) || j !in via.puntos.indices) continue
                val giro = Rumbo.diferencia(rumboSalida, Rumbo.entre(fin, via.puntos[j]))
                val mismaRef = via.ref != null && via.ref == actual.ref
                val puntuacion = giro - if (mismaRef) BONUS_MISMA_REF_GRADOS else 0.0
                if (giro <= GIRO_MAX_GRADOS && puntuacion < mejorPuntuacion) {
                    mejorPuntuacion = puntuacion
                    mejor = Enlace(via, restoDesde(via, arista.indice, direccion))
                }
            }
        }
        return mejor
    }

    /** Puntos de [via] desde el índice [desde] hasta el extremo al que lleva [direccion] (1 adelante, -1 atrás). */
    private fun restoDesde(
        via: Via,
        desde: Int,
        direccion: Int,
    ): List<PuntoGeo> = if (direccion > 0) via.puntos.drop(desde) else via.puntos.take(desde + 1).asReversed()

    /** Rumbo de los últimos metros del camino (el último tramo de más de un metro); null si es un punto. */
    private fun rumboFinal(camino: List<PuntoGeo>): Double? {
        val fin = camino.last()
        val antes = camino.asReversed().firstOrNull { it.distanciaA(fin) > MIN_ULTIMO_TRAMO_M } ?: return null
        return Rumbo.entre(antes, fin)
    }

    private fun permite(
        via: Via,
        direccion: Int,
    ): Boolean =
        when (via.sentidoUnico) {
            SentidoUnico.ADELANTE -> direccion > 0
            SentidoUnico.ATRAS -> direccion < 0
            SentidoUnico.NO -> !via.esRotonda || direccion > 0
        }

    private fun velocidadMs(clase: String): Double =
        (VELOCIDAD_KMH[clase.removeSuffix("_link")] ?: VELOCIDAD_OTRAS_KMH) / KMH_A_MS

    private fun largoDe(puntos: List<PuntoGeo>): Double = puntos.zipWithNext { a, b -> a.distanciaA(b) }.sum()

    /** [puntos] cortados a [largoM] metros (el último punto interpolado); enteros si son más cortos. */
    private fun recortar(
        puntos: List<PuntoGeo>,
        largoM: Double,
    ): List<PuntoGeo> {
        val salida = ArrayList<PuntoGeo>()
        var acumulado = 0.0
        for (k in puntos.indices) {
            if (k == 0) {
                salida.add(puntos[0])
                continue
            }
            val tramo = puntos[k - 1].distanciaA(puntos[k])
            if (acumulado + tramo >= largoM) {
                val f = if (tramo > 0.0) (largoM - acumulado) / tramo else 0.0
                val a = puntos[k - 1]
                val b = puntos[k]
                salida.add(PuntoGeo(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f))
                return salida
            }
            acumulado += tramo
            salida.add(puntos[k])
        }
        return salida
    }

    companion object {
        /** Tope de vías distintas que enseña la exploración. */
        const val MAX_VIAS = 300

        /** Tope de recorrido (metros por la red desde el origen) de la exploración. */
        const val MAX_METROS = 15_000.0

        /** Largo del camino probable en conducción libre. */
        const val LARGO_PROBABLE_M = 2_000.0

        /** Dos extremos de vía a esta distancia o menos cuentan como el mismo cruce. */
        const val TOLERANCIA_EXTREMOS_M = 5.0

        /** Radio para enganchar el origen a la red. */
        const val RADIO_ORIGEN_M = 150.0

        /** A esta distancia del destino se da la búsqueda por llegada. */
        const val RADIO_LLEGADA_M = 60.0

        /** Una traza habitual solo vale si pasa a esta distancia (o menos) de la posición. */
        const val RADIO_TRAZA_M = 30.0

        private const val MUESTRA_VIAS = 2_000
        private const val FRACCION_CONECTADA = 0.5
        private const val MAX_NODOS = 20_000

        /** Anchura (a cada lado de las rutas) del pasillo de la exploración con rutas ya calculadas. */
        const val ANCHO_PASILLO_M = 1_500.0

        private const val PASO_MUESTRA_PASILLO_M = 250.0

        /** Cada cuántos nodos abiertos la búsqueda mira si la cancelaron. */
        const val PASO_CANCELACION = 256
        private const val MAX_SALTOS = 12
        private const val LARGO_MIN_UTIL_M = 100.0
        private const val DESVIO_MAX_GRADOS = 60.0
        private const val GIRO_MAX_GRADOS = 60.0
        private const val BONUS_MISMA_REF_GRADOS = 25.0
        private const val PENALIZACION_M_POR_GRADO = 0.25
        private const val LLANO = 180.0
        private const val MIN_ULTIMO_TRAMO_M = 1.0
    }
}
