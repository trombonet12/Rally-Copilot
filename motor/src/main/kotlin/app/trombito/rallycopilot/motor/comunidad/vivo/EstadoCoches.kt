package app.trombito.rallycopilot.motor.comunidad.vivo

import app.trombito.rallycopilot.motor.geo.ProyeccionPlana
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * Un coche tal como se pinta ahora. [estimada] y [congelada] son excluyentes: con datos de menos de 6 s la posición
 * es la real; entre 6 y 60 s es una estimación ([estimada]); pasados 60 s se queda fija en el último dato real
 * ([congelada]).
 *
 * [progresoM] es el progreso mostrado sobre la ruta del líder (avanzado si es estimado). [orden] es el puesto en la
 * fila (1 = primero) y [intervaloMs] el tiempo hasta el coche de delante; [retrasoAlLiderMs] el tiempo hasta el
 * líder. Cualquiera de los tres es null si no se pueden calcular.
 */
data class CocheMostrado(
    val autor: String,
    val posicion: PuntoGeo,
    val rumboGrados: Int,
    val kmh: Int,
    val edadMs: Long,
    val estimada: Boolean,
    val congelada: Boolean,
    val progresoM: Double?,
    val orden: Int?,
    val intervaloMs: Long?,
    val retrasoAlLiderMs: Long?,
)

/**
 * Posiciones recibidas de los coches de la sesión y su estado a la hora del [reloj]. Hay que alimentarlo también con
 * la propia posición si se quiere ver uno mismo en la fila. La edad de un dato se mide con la hora **local** de
 * recepción (los relojes de los móviles no coinciden); `tMs` del emisor solo sirve para descartar repetidos y datos
 * viejos, y para los tiempos de paso. Una instancia por sesión, usada desde un solo hilo.
 *
 * - Orden de la fila: por progreso mostrado sobre la ruta (mayor primero). Si ningún coche trae progreso (sesión
 *   libre), se usa el orden manual de [fijarOrden], si lo hay; si no, [CocheMostrado.orden] es null.
 * - Intervalo al de delante: por tiempos de paso si ambos están en la misma celda con su tiempo parcial (diferencia
 *   entre las horas de entrada en la celda); si no, diferencia de progreso entre la velocidad media reciente del de
 *   detrás. Null si alguno está congelado o el de detrás va casi parado.
 * - Retraso al líder: igual, y si el coche va casi parado se divide por la velocidad media del líder.
 */
class EstadoCoches(
    private val reloj: () -> Long,
    private val lider: String? = null,
    rutaPolyline: String? = null,
) {
    private class Muestra(
        val recibidaEnMs: Long,
        val posicion: PosicionCompartida,
    )

    private val ruta = RutaVivo.desde(rutaPolyline)
    private val historial = LinkedHashMap<String, ArrayDeque<Muestra>>()
    private var ordenManual: List<String> = emptyList()

    /**
     * Registra una posición recibida a las [recibidaEnMs] (hora local). Ignora repetidos y datos más viejos que el
     * último del mismo autor. Devuelve true si la tomó.
     */
    fun recibir(
        posicion: PosicionCompartida,
        recibidaEnMs: Long = reloj(),
    ): Boolean {
        val muestras = historial.getOrPut(posicion.autor) { ArrayDeque() }
        val ultima = muestras.lastOrNull()
        if (ultima != null && posicion.tMs <= ultima.posicion.tMs) return false
        muestras.addLast(Muestra(recibidaEnMs, posicion))
        while (muestras.size > MUESTRAS_MAX) muestras.removeFirst()
        return true
    }

    /** Orden manual de la fila (de primero a último); solo se usa en sesiones sin progreso. */
    fun fijarOrden(autores: List<String>) {
        ordenManual = autores.toList()
    }

    /** Deja de seguir a [autor] (se fue de la sesión). */
    fun quitar(autor: String) {
        historial.remove(autor)
    }

    /** Todos los coches conocidos, por orden de fila (los de orden null, al final por autor). */
    fun coches(): List<CocheMostrado> {
        val ahora = reloj()
        val base = historial.values.mapNotNull { it.lastOrNull() }.map { mostrar(it, ahora) }
        val conOrden = asignarOrden(base)
        val porAutor = conOrden.associateBy { it.autor }
        val delantera = porAutor[lider]
        val completos =
            conOrden.map { coche ->
                coche.copy(
                    intervaloMs = intervalo(coche, conOrden),
                    retrasoAlLiderMs =
                        if (delantera != null && coche.autor != lider) retraso(coche, delantera) else null,
                )
            }
        return completos.sortedWith(compareBy<CocheMostrado> { it.orden ?: Int.MAX_VALUE }.thenBy { it.autor })
    }

    private fun mostrar(
        muestra: Muestra,
        ahora: Long,
    ): CocheMostrado {
        val p = muestra.posicion
        val edad = (ahora - muestra.recibidaEnMs).coerceAtLeast(0L)
        val congelada = edad > CONGELADO_MS
        val estimada = !congelada && edad >= FRESCO_MS
        val progresoBase = p.progresoM?.toDouble()
        val avanceM = if (estimada) p.kmh / KMH_POR_MS * edad / MS_POR_S else 0.0
        val limite = ruta?.longitudM ?: Double.POSITIVE_INFINITY
        val progreso = progresoBase?.let { (it + avanceM).coerceAtMost(limite) }
        val enRuta = if (estimada && ruta != null && progreso != null) ruta.puntoYRumboEn(progreso) else null
        val (punto, rumbo) =
            when {
                !estimada -> p.punto to p.rumboGrados
                enRuta != null -> enRuta
                else -> avanzar(p.punto, p.rumboGrados, avanceM) to p.rumboGrados
            }
        return CocheMostrado(
            autor = p.autor,
            posicion = punto,
            rumboGrados = rumbo,
            kmh = p.kmh,
            edadMs = edad,
            estimada = estimada,
            congelada = congelada,
            progresoM = progreso,
            orden = null,
            intervaloMs = null,
            retrasoAlLiderMs = null,
        )
    }

    private fun avanzar(
        origen: PuntoGeo,
        rumboGrados: Int,
        metros: Double,
    ): PuntoGeo {
        if (metros <= 0.0) return origen
        val rad = Math.toRadians(rumboGrados.toDouble())
        return ProyeccionPlana(origen).aPunto(metros * sin(rad), metros * cos(rad))
    }

    private fun asignarOrden(coches: List<CocheMostrado>): List<CocheMostrado> {
        val conProgreso = coches.filter { it.progresoM != null }
        if (conProgreso.isNotEmpty()) {
            val puestos =
                conProgreso
                    .sortedWith(compareByDescending<CocheMostrado> { it.progresoM }.thenBy { it.autor })
                    .mapIndexed { i, c -> c.autor to i + 1 }
                    .toMap()
            return coches.map { it.copy(orden = puestos[it.autor]) }
        }
        if (ordenManual.isEmpty()) return coches
        val resto = coches.map { it.autor }.filter { it !in ordenManual }.sorted()
        val conocidos = ordenManual.filter { a -> coches.any { it.autor == a } }
        val puestos = (conocidos + resto).mapIndexed { i, a -> a to i + 1 }.toMap()
        return coches.map { it.copy(orden = puestos[it.autor]) }
    }

    private fun intervalo(
        coche: CocheMostrado,
        todos: List<CocheMostrado>,
    ): Long? {
        val orden = coche.orden
        if (orden == null || orden <= 1 || coche.progresoM == null) return null
        val delante = todos.firstOrNull { it.orden == orden - 1 && it.progresoM != null } ?: return null
        return tiempoHasta(coche, delante, respaldoVelocidadLider = false)
    }

    private fun retraso(
        coche: CocheMostrado,
        lider: CocheMostrado,
    ): Long? = tiempoHasta(coche, lider, respaldoVelocidadLider = true)

    /** Tiempo que [detras] tarda en llegar a donde está [delante]; null si no se puede saber. */
    private fun tiempoHasta(
        detras: CocheMostrado,
        delante: CocheMostrado,
        respaldoVelocidadLider: Boolean,
    ): Long? {
        val progresoDetras = detras.progresoM
        val progresoDelante = delante.progresoM
        if (detras.congelada || delante.congelada || progresoDetras == null || progresoDelante == null) return null
        val porPasos = tiempoPorPasos(detras.autor, delante.autor)
        if (porPasos != null) return porPasos
        val distancia = (progresoDelante - progresoDetras).coerceAtLeast(0.0)
        val propia = velocidadMediaMs(detras.autor)
        val velocidad =
            when {
                propia >= VELOCIDAD_MIN_MS -> propia
                respaldoVelocidadLider -> velocidadMediaMs(delante.autor).takeIf { it >= VELOCIDAD_MIN_MS }
                else -> null
            } ?: return null
        return (distancia / velocidad * MS_POR_S).roundToLong()
    }

    /** Diferencia de horas de entrada en la misma celda (hora del emisor), si ambos la tienen y sale ≥ 0. */
    private fun tiempoPorPasos(
        detras: String,
        delante: String,
    ): Long? {
        val a = historial[detras]?.lastOrNull()?.posicion
        val d = historial[delante]?.lastOrNull()?.posicion
        val celdaA = a?.celdaActual
        val celdaD = d?.celdaActual
        if (a == null || d == null || celdaA == null || celdaD == null || celdaA.celda != celdaD.celda) return null
        val diferencia = (a.tMs - celdaA.tiempoParcialMs) - (d.tMs - celdaD.tiempoParcialMs)
        return diferencia.takeIf { it >= 0 }
    }

    /** Velocidad media (m/s) de los datos de los últimos 10 s respecto al más reciente de [autor]; 0 si no hay. */
    private fun velocidadMediaMs(autor: String): Double {
        val muestras = historial[autor] ?: return 0.0
        val ultima = muestras.lastOrNull() ?: return 0.0
        val recientes = muestras.filter { ultima.recibidaEnMs - it.recibidaEnMs <= VENTANA_MEDIA_MS }
        return recientes.map { it.posicion.kmh }.average() / KMH_POR_MS
    }

    companion object {
        const val FRESCO_MS = 6_000L
        const val CONGELADO_MS = 60_000L
        const val VELOCIDAD_MIN_MS = 0.5
        private const val MUESTRAS_MAX = 5
        private const val VENTANA_MEDIA_MS = 10_000L
        private const val KMH_POR_MS = 3.6
        private const val MS_POR_S = 1_000.0
    }
}
