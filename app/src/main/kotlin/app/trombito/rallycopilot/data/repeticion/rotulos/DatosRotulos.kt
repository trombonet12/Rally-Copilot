package app.trombito.rallycopilot.data.repeticion.rotulos

import android.graphics.drawable.Drawable
import app.trombito.rallycopilot.motor.repeticion.FormatoRender
import kotlin.math.max
import kotlin.math.min

private const val VENTANA_PENDIENTE_M = 150.0
private const val PORCENTAJE = 100.0
private const val VELOCIDAD_MAXIMA_POR_DEFECTO_MS = 40.0

/**
 * Perfil de altitud de la ruta recortada: [distanciaM] (no decreciente, en metros de arco, igual que
 * `EstadoRotulos.distanciaM`) y [alturaM] real (sin exagerar). [tramosM] son pares desde/hasta (m de arco) de los
 * tramos cronometrados, que se marcan en rojo bajo la curva.
 */
class PerfilAltitud(
    val distanciaM: DoubleArray,
    val alturaM: DoubleArray,
    val tramosM: DoubleArray = DoubleArray(0),
) {
    init {
        require(distanciaM.size == alturaM.size && distanciaM.size >= 2) { "El perfil necesita al menos dos puntos" }
        require(tramosM.size % 2 == 0) { "Los tramos van en pares desde/hasta" }
        for (i in 1 until distanciaM.size) require(distanciaM[i] >= distanciaM[i - 1]) { "Distancias no decrecientes" }
    }

    /** Metros de arco que cubre el perfil. */
    val largoM: Double get() = distanciaM.last() - distanciaM.first()

    val minM: Double = alturaM.min()
    val maxM: Double = alturaM.max()

    /** Índice del punto más alto (la cota máxima). */
    val indiceMaximo: Int = alturaM.indices.maxBy { alturaM[it] }

    /** Altura (m) a [s] metros de arco, interpolada y acotada a los extremos. Sin crear objetos. */
    fun alturaEn(s: Double): Double {
        val n = distanciaM.size
        return when {
            s <= distanciaM[0] -> alturaM[0]
            s >= distanciaM[n - 1] -> alturaM[n - 1]
            else -> interpolar(s)
        }
    }

    private fun interpolar(s: Double): Double {
        var bajo = 0
        var alto = distanciaM.size - 1
        while (alto - bajo > 1) {
            val medio = (bajo + alto) ushr 1
            if (distanciaM[medio] <= s) bajo = medio else alto = medio
        }
        val tramo = distanciaM[alto] - distanciaM[bajo]
        val u = if (tramo > 0.0) (s - distanciaM[bajo]) / tramo else 0.0
        return alturaM[bajo] + (alturaM[alto] - alturaM[bajo]) * u
    }

    /** Pendiente (%) alrededor de [s], medida en una ventana de ±[ventanaM] m; positiva si sube. */
    fun pendientePct(
        s: Double,
        ventanaM: Double = VENTANA_PENDIENTE_M,
    ): Double {
        val desde = max(distanciaM[0], s - ventanaM)
        val hasta = min(distanciaM.last(), s + ventanaM)
        return if (hasta - desde < 1.0) 0.0 else (alturaEn(hasta) - alturaEn(desde)) / (hasta - desde) * PORCENTAJE
    }
}

/** Cómo fue un parcial respecto a las mejores pasadas: morado = mejor sector, verde = mejora, amarillo = peor. */
enum class EstadoSector { MEJOR, MEJORA, PEOR }

/**
 * Parcial de un sector: se enseña (con su [numero] 1..n, [parcialMs] y color) cuando la distancia de arco está entre
 * [visibleDesdeM] (el punto de corte del sector) y [visibleHastaM] (por ejemplo, la meta del tramo).
 */
class SectorRotulo(
    val numero: Int,
    val visibleDesdeM: Double,
    val visibleHastaM: Double,
    val parcialMs: Long,
    val estado: EstadoSector,
)

/**
 * Lo que se sabe de un tramo cronometrado del viaje: su [nombre] (el mismo que `EstadoTramo.nombre`, que es lo que
 * empareja el rótulo), la carretera ([refCarretera], `Ma-10`) y los parciales de sus [sectores]. Un viaje puede traer
 * varios, cada uno con su placa y sus sectores.
 */
class DatosTramo(
    val nombre: String,
    val refCarretera: String? = null,
    val sectores: List<SectorRotulo> = emptyList(),
)

/** Fuerzas G máximas del viaje (null si el viaje no tiene esa medida, por ejemplo antes de la v30). */
class FuerzasG(
    val curva: Double? = null,
    val frenada: Double? = null,
    val aceleracion: Double? = null,
) {
    val hayAlguna: Boolean get() = curva != null || frenada != null || aceleracion != null
}

/**
 * Datos de la tarjeta final: km, tiempo, velocidad media (null si el usuario no quiere velocidad), récords y fuerzas G.
 * Aparece en fundido desde [desdeS] segundos de vídeo hasta el final. No lleva líneas de créditos de datos.
 */
class ResumenFinal(
    val distanciaM: Double,
    val tiempoMs: Long,
    val velocidadMediaMs: Double?,
    val records: Int,
    val fuerzasG: FuerzasG,
    val desdeS: Double,
)

/** Aspecto: cuándo enseñar la velocidad, a qué velocidad llena la barra ([velocidadMaximaMs]) y la mascota. */
class EstiloRotulos(
    val mostrarVelocidad: Boolean = true,
    val velocidadMaximaMs: Double = VELOCIDAD_MAXIMA_POR_DEFECTO_MS,
    val logo: Drawable? = null,
)

/** Todo lo fijo de un vídeo que los rótulos necesitan además del `Fotograma` de cada instante. */
class DatosRotulos(
    val formato: FormatoRender,
    val textos: TextosRotulos,
    val perfil: PerfilAltitud,
    val tramos: List<DatosTramo> = emptyList(),
    val resumen: ResumenFinal? = null,
    val estilo: EstiloRotulos = EstiloRotulos(),
)

/** Qué baliza es; [FANTASMA] es la de la mejor pasada previa (su [BalizasPantalla.numeros] es el delta en ms). */
enum class TipoBaliza { SALIDA, META, PICO_G, FANTASMA }

/**
 * Balizas de un fotograma ya proyectadas a píxeles del vídeo: el render GL las rellena en cada fotograma
 * ([limpiar] y [anadir]) y se reutiliza el mismo objeto. Las que caen fuera del vídeo o no son finitas se ignoran
 * al dibujar.
 */
class BalizasPantalla(
    capacidad: Int = CAPACIDAD_BALIZAS,
) {
    init {
        require(capacidad in 1..MAXIMO_BALIZAS) { "Entre 1 y $MAXIMO_BALIZAS balizas: $capacidad" }
    }

    internal val tipos = Array(capacidad) { TipoBaliza.SALIDA }
    internal val xs = FloatArray(capacidad)
    internal val ys = FloatArray(capacidad)
    internal val numeros = IntArray(capacidad)
    internal val gs = DoubleArray(capacidad)

    var cantidad = 0
        private set

    fun limpiar() {
        cantidad = 0
    }

    /** Añade una baliza en ([x], [y]); [numero] es el 1..n del pico G y [g] su fuerza. Falso si no queda sitio. */
    fun anadir(
        tipo: TipoBaliza,
        x: Float,
        y: Float,
        numero: Int = 0,
        g: Double = 0.0,
    ): Boolean {
        if (cantidad >= tipos.size) return false
        tipos[cantidad] = tipo
        xs[cantidad] = x
        ys[cantidad] = y
        numeros[cantidad] = numero
        gs[cantidad] = g
        cantidad++
        return true
    }

    companion object {
        const val CAPACIDAD_BALIZAS = 32
        const val MAXIMO_BALIZAS = 64
    }
}
