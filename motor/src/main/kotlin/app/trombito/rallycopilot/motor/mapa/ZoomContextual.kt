package app.trombito.rallycopilot.motor.mapa

import app.trombito.rallycopilot.motor.notas.ElementoHoja
import app.trombito.rallycopilot.motor.notas.HojaNotas
import app.trombito.rallycopilot.motor.notas.Modificador
import app.trombito.rallycopilot.motor.notas.Nota
import app.trombito.rallycopilot.motor.ruta.Maniobra
import app.trombito.rallycopilot.motor.ruta.TipoManiobra

/**
 * Lo que viene por delante, para el zoom contextual: distancia (m, desde la posición) hasta la próxima maniobra de la
 * ruta guiada, la próxima curva cerrada (grado 1-3, horquilla o escuadra) y la próxima curva de cualquier grado.
 * `null` en cada campo = no hay ninguna conocida por delante (dentro de [VENTANA_CONTEXTO_M]).
 */
data class ContextoZoom(
    val distanciaManiobraM: Double?,
    val distanciaCurvaCerradaM: Double?,
    val distanciaCurvaM: Double?,
)

/** Hasta dónde se mira por delante (m) para decidir si no hay nada en la carretera. */
const val VENTANA_CONTEXTO_M = 1_000.0

/** Margen por detrás de la posición desde el que se buscan curvas en curso (una curva puede ser larga). */
private const val ATRAS_CONTEXTO_M = 300.0

/** Grado máximo (inclusive) de una curva cerrada: 1, 2 y 3. */
private const val GRADO_CERRADA_MAX = 3

/** La curva es cerrada: grado 1-3, horquilla (sin grado) o escuadra. */
fun esCurvaCerrada(nota: Nota): Boolean =
    nota.grado.let { it == null || it <= GRADO_CERRADA_MAX } || Modificador.ESCUADRA in nota.modificadores

/**
 * Distancia a la próxima maniobra guiada si merece acercar la cámara; null para la salida y los «sigue recto», que no
 * piden atención ([maniobra] null = no hay).
 */
fun distanciaManiobraParaZoom(
    maniobra: Maniobra?,
    distanciaM: Double,
): Double? =
    distanciaM.takeIf {
        maniobra != null && maniobra.tipo != TipoManiobra.SALIDA && maniobra.tipo != TipoManiobra.RECTO
    }

/**
 * Construye el [ContextoZoom] con la [hoja] de notas (null = sin hoja) en [posicionM] y la distancia a la próxima
 * maniobra guiada ([distanciaManiobraM], null = no se guía). Devuelve null si no hay ninguna fuente (ni hoja ni
 * maniobra): sin datos no se puede afirmar que la carretera esté despejada, así que el zoom no cambia.
 */
fun contextoZoom(
    hoja: HojaNotas?,
    posicionM: Double?,
    distanciaManiobraM: Double?,
): ContextoZoom? {
    if (hoja == null || posicionM == null) {
        return distanciaManiobraM?.let { ContextoZoom(it.coerceAtLeast(0.0), null, null) }
    }
    val elementos = hoja.elementos
    val cercanas =
        elementos
            .subList(primeroDesde(elementos, posicionM - ATRAS_CONTEXTO_M), elementos.size)
            .asSequence()
            .takeWhile { it.posicionM - posicionM <= VENTANA_CONTEXTO_M }
            .filterIsInstance<ElementoHoja.DeNota>()
            .filter { it.nota.finM >= posicionM }
            .map { it.nota to (it.nota.posicionM - posicionM).coerceAtLeast(0.0) }
            .filter { (_, d) -> d <= VENTANA_CONTEXTO_M }
            .toList()
    val curva = cercanas.minOfOrNull { (_, d) -> d }
    val curvaCerrada = cercanas.filter { (nota, _) -> esCurvaCerrada(nota) }.minOfOrNull { (_, d) -> d }
    val maniobra = distanciaManiobraM?.coerceAtLeast(0.0)
    return ContextoZoom(maniobra, curvaCerrada, curva)
}

private fun primeroDesde(
    elementos: List<ElementoHoja>,
    minimo: Double,
): Int {
    var bajo = 0
    var alto = elementos.size
    while (bajo < alto) {
        val medio = (bajo + alto) ushr 1
        if (elementos[medio].posicionM < minimo) bajo = medio + 1 else alto = medio
    }
    return bajo
}

/**
 * Decide cuánto se acerca o aleja el zoom (en niveles, sobre el de la velocidad) según lo que viene por delante:
 * - [ACERCAR_NIVELES] (+1,5) si hay una maniobra guiada o una curva cerrada a menos de [DISTANCIA_CERCA_M] (300 m;
 *   a más velocidad, la que se recorre en [ANTICIPO_S] segundos, para que dé tiempo a verla);
 * - [ALEJAR_NIVELES] (-1) si va deprisa ([VELOCIDAD_LEJOS_KMH]) y no hay nada a menos de [DISTANCIA_LEJOS_M] (1 km);
 * - 0 en el resto y sin datos.
 * Tiene histéresis (para entrar y para salir se exigen distancias y velocidades distintas), así que el zoom no baila
 * en el límite. La suavidad del cambio la da `SuavizadorZoom`. Un estado por sesión de conducción.
 */
class ZoomContextual {
    private enum class Modo { NEUTRO, CERCA, LEJOS }

    private var modo = Modo.NEUTRO

    /** Ajuste de zoom (niveles; positivo = más cerca) para [kmh] y el [contexto] (null = sin datos). */
    fun ajuste(
        kmh: Double,
        contexto: ContextoZoom?,
    ): Double {
        if (contexto == null) {
            modo = Modo.NEUTRO
            return 0.0
        }
        val v = if (kmh.isNaN() || kmh < 0.0) 0.0 else kmh
        val cercaM = maxOf(DISTANCIA_CERCA_M, v / KMH_POR_MS * ANTICIPO_S)
        val cerca = minOfOrNull(contexto.distanciaManiobraM, contexto.distanciaCurvaCerradaM)
        val cualquiera = minOfOrNull(cerca, contexto.distanciaCurvaM)
        modo = siguienteModo(v, cerca, cercaM, cualquiera)
        return when (modo) {
            Modo.CERCA -> ACERCAR_NIVELES
            Modo.LEJOS -> ALEJAR_NIVELES
            Modo.NEUTRO -> 0.0
        }
    }

    /** Zoom objetivo: [zoomBase] (el de la velocidad y el ajuste de Joan) más el [ajuste], acotado a 12..18. */
    fun objetivo(
        zoomBase: Double,
        kmh: Double,
        contexto: ContextoZoom?,
    ): Double = (zoomBase + ajuste(kmh, contexto)).coerceIn(ZoomPorVelocidad.ZOOM_MIN, ZoomPorVelocidad.ZOOM_MAX)

    /** Modo siguiente: lo que se vea cerca manda sobre lo lejano; dentro de un modo se exige menos para mantenerlo. */
    private fun siguienteModo(
        v: Double,
        cerca: Double?,
        cercaM: Double,
        cualquiera: Double?,
    ): Modo {
        val umbralCerca = if (modo == Modo.CERCA) cercaM + HISTERESIS_CERCA_M else cercaM
        if (cerca != null && cerca <= umbralCerca) return Modo.CERCA
        val enLejos = modo == Modo.LEJOS
        val velocidadMinima = if (enLejos) VELOCIDAD_LEJOS_KMH - HISTERESIS_VELOCIDAD_KMH else VELOCIDAD_LEJOS_KMH
        val vacioM = if (enLejos) DISTANCIA_LEJOS_M - HISTERESIS_LEJOS_M else DISTANCIA_LEJOS_M
        val despejado = cualquiera == null || cualquiera > vacioM
        return if (v >= velocidadMinima && despejado) Modo.LEJOS else Modo.NEUTRO
    }

    private fun minOfOrNull(
        a: Double?,
        b: Double?,
    ): Double? =
        if (a == null) {
            b
        } else if (b == null) {
            a
        } else {
            minOf(a, b)
        }

    companion object {
        const val ACERCAR_NIVELES = 1.5
        const val ALEJAR_NIVELES = -1.0

        /** Distancia a la maniobra o curva cerrada a la que se acerca la cámara. */
        const val DISTANCIA_CERCA_M = 300.0

        /** Para dejar de acercar hace falta estar 100 m más lejos que para empezar. */
        const val HISTERESIS_CERCA_M = 100.0

        /** Segundos de anticipación a alta velocidad: el umbral de cerca sube a lo que se recorre en ese tiempo. */
        const val ANTICIPO_S = 10.0

        /** Sin nada a esta distancia (y yendo deprisa) la cámara se aleja. */
        const val DISTANCIA_LEJOS_M = 1_000.0

        /** Para dejar de alejar basta con que aparezca algo 200 m antes del límite. */
        const val HISTERESIS_LEJOS_M = 200.0

        /** Velocidad mínima para alejar (carretera abierta o autovía). */
        const val VELOCIDAD_LEJOS_KMH = 60.0
        const val HISTERESIS_VELOCIDAD_KMH = 10.0

        private const val KMH_POR_MS = 3.6
    }
}
