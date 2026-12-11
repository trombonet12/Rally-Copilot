package app.trombito.rallycopilot.ui.mapa

import android.content.res.Resources
import android.view.MotionEvent
import androidx.compose.runtime.Immutable
import app.trombito.rallycopilot.R
import app.trombito.rallycopilot.domain.tramos.AmigoFantasma
import app.trombito.rallycopilot.domain.tramos.FantasmaEnCurso
import app.trombito.rallycopilot.domain.tramos.MAX_PASADAS_CAOS
import app.trombito.rallycopilot.domain.tramos.TipoFantasma
import app.trombito.rallycopilot.motor.geo.PuntoGeo
import app.trombito.rallycopilot.motor.tramos.PosicionFantasma
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import kotlin.math.hypot

/*
 * Modo caos de fantasmas (easter egg). Cinco toques rápidos sobre el propio coche del mapa lo activan (y otros cinco lo
 * apagan); también se apaga al acabar el tramo. Con él, en lugar del récord y la media salen TODAS las pasadas
 * del tramo vivo (hasta [MAX_FANTASMAS_CAOS]), cada una como su propio fantasma con su número y su color, y todos
 * hablan a la vez (ver `CharlaCaos` en el motor).
 *
 * Enganche con los toques (lo hace quien gestione el mapa): un `OnTouchListener` de la vista con un [FiltroToquesPuck]
 * (`sobrePuck` = [puckBajoToque], `alToque` = `ModoCaosViewModel.alTocarPuck`) y `return filtro.alEvento(evento)`. Va a
 * nivel de gesto y no en el clic del mapa: MapLibre toma dos toques seguidos por un zoom y no avisa de su clic.
 */

/** Toques seguidos que alternan el modo y ventana en la que han de darse (menos de 2 s entre el 1.º y el 5.º). */
internal const val TOQUES_PARA_ALTERNAR_CAOS = 5
internal const val VENTANA_TOQUES_CAOS_MS = 2_000L

/** Radio (dp) alrededor del coche propio en el que un toque cuenta como «sobre el coche»: un objetivo de 56 dp. */
internal const val RADIO_TOQUE_PUCK_DP = 28f

/** Tope de fantasmas del modo caos (la fuente de pasadas ya lo limita; esto es el techo de la paleta). */
internal const val MAX_FANTASMAS_CAOS = MAX_PASADAS_CAOS

/** Prefijo del `autor` de los fantasmas del modo caos (un `AmigoFantasma` sintético: así se reusa toda la capa). */
internal const val PREFIJO_AUTOR_CAOS = "caos-"

/**
 * Cuenta toques seguidos: devuelve true cuando se completan [toques] a menos de [ventanaMs] entre el primero y el
 * último (y vuelve a empezar). Lógica pura, sin reloj propio: quien llama da el instante de cada toque.
 */
internal class DetectorToquesRapidos(
    private val toques: Int = TOQUES_PARA_ALTERNAR_CAOS,
    private val ventanaMs: Long = VENTANA_TOQUES_CAOS_MS,
) {
    private val marcas = ArrayDeque<Long>()

    /** Anota un toque en [ahoraMs]; true si con él se completa la serie. */
    fun toque(ahoraMs: Long): Boolean {
        // Un reloj que retrocede invalida lo anotado.
        if (marcas.isNotEmpty() && ahoraMs < marcas.last()) marcas.clear()
        marcas.addLast(ahoraMs)
        while (marcas.isNotEmpty() && ahoraMs - marcas.first() >= ventanaMs) marcas.removeFirst()
        if (marcas.size < toques) return false
        marcas.clear()
        return true
    }

    fun reiniciar() = marcas.clear()
}

/** Si un toque en ([toqueX], [toqueY]) cae a [radioPx] o menos de donde se pinta el coche propio ([puckX], [puckY]). */
internal fun tocaElPuck(
    toqueX: Float,
    toqueY: Float,
    puckX: Float,
    puckY: Float,
    radioPx: Float,
): Boolean = hypot(toqueX - puckX, toqueY - puckY) <= radioPx

/** Si un toque en ([x], [y]) píxeles cae sobre el coche propio, que está en [posicion] (la del GPS en el mapa). */
internal fun MapLibreMap.puckBajoToque(
    x: Float,
    y: Float,
    posicion: PuntoGeo,
    densidad: Float,
): Boolean {
    val pantalla = projection.toScreenLocation(LatLng(posicion.lat, posicion.lon))
    return tocaElPuck(x, y, pantalla.x, pantalla.y, RADIO_TOQUE_PUCK_DP * densidad)
}

/** Un toque dura menos de esto (ms) entre que baja y sube el dedo, y no se mueve más de la holgura del sistema. */
internal const val DURACION_MAXIMA_TOQUE_MS = 350L

/** Un toque sobre el coche a menos de esto (ms) del anterior sería un doble toque (zoom): ese segundo toque no pasa. */
internal const val VENTANA_DOBLE_TOQUE_MS = 450L

/**
 * Cuenta los toques sobre el coche propio a nivel de gesto (los de la vista, antes de que los vea el mapa) y evita que
 * un par de toques seguidos sea el zoom del doble toque de MapLibre: MapLibre no avisa de clic cuando dos toques van
 * seguidos (los toma por zoom), así que cinco toques rápidos no llegarían como cinco clics y encima harían zoom.
 *
 * Cada gesto que baja sobre el coche a menos de [VENTANA_DOBLE_TOQUE_MS] del toque anterior sobre él se consume entero
 * (no llega al mapa); el primero sí llega, y como los demás no, es un clic normal. Un toque cuenta si el dedo no se
 * mueve más de [holguraPx] ni tarda más de [DURACION_MAXIMA_TOQUE_MS]; entonces se avisa con [alToque]. Lógica pura:
 * el reloj lo da quien llama (ver [alEvento]).
 */
internal class FiltroToquesPuck(
    private val sobrePuck: (x: Float, y: Float) -> Boolean,
    private val alToque: () -> Unit,
    private val holguraPx: Float,
) {
    private var bajadaX = 0f
    private var bajadaY = 0f
    private var bajadaMs = 0L
    private var sobre = false
    private var candidato = false
    private var consumiendo = false
    private var ultimoToqueMs: Long? = null

    /** El dedo baja en ([x], [y]) en [ahoraMs]. Devuelve true si el gesto no debe llegar al mapa. */
    fun abajo(
        x: Float,
        y: Float,
        ahoraMs: Long,
    ): Boolean {
        bajadaX = x
        bajadaY = y
        bajadaMs = ahoraMs
        sobre = sobrePuck(x, y)
        candidato = sobre
        val seguido = ultimoToqueMs?.let { ahoraMs - it in 0 until VENTANA_DOBLE_TOQUE_MS } == true
        consumiendo = sobre && seguido
        return consumiendo
    }

    /** El dedo se mueve a ([x], [y]): si se aleja más de la holgura ya no es un toque. */
    fun mueve(
        x: Float,
        y: Float,
    ): Boolean {
        if (candidato && hypot(x - bajadaX, y - bajadaY) > holguraPx) candidato = false
        return consumiendo
    }

    /** El dedo sube en [ahoraMs]: si fue un toque sobre el coche se avisa. Devuelve si el gesto estaba consumido. */
    fun arriba(ahoraMs: Long): Boolean {
        val eraConsumido = consumiendo
        if (candidato && ahoraMs - bajadaMs <= DURACION_MAXIMA_TOQUE_MS) {
            ultimoToqueMs = ahoraMs
            alToque()
        }
        candidato = false
        consumiendo = false
        return eraConsumido
    }

    /** Gesto cancelado o con un segundo dedo (zoom, giro): no es un toque. Devuelve si estaba consumido. */
    fun cancela(): Boolean {
        val eraConsumido = consumiendo
        candidato = false
        consumiendo = false
        return eraConsumido
    }
}

/** Pasa un evento táctil de la vista al [FiltroToquesPuck]; true = el evento se consume (no llega al mapa). */
internal fun FiltroToquesPuck.alEvento(evento: MotionEvent): Boolean =
    when (evento.actionMasked) {
        MotionEvent.ACTION_DOWN -> abajo(evento.x, evento.y, evento.eventTime)
        MotionEvent.ACTION_MOVE -> mueve(evento.x, evento.y)
        MotionEvent.ACTION_UP -> arriba(evento.eventTime)
        MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> cancela()
        else -> false
    }

/** Colores de los fantasmas del caos: doce bien distintos entre sí, legibles sobre mapa claro, oscuro y satélite. */
internal val PALETA_CAOS: List<Int> =
    listOf(
        0xFFE53935.toInt(), // rojo
        0xFFFB8C00.toInt(), // naranja
        0xFFFDD835.toInt(), // amarillo
        0xFF9CCC65.toInt(), // lima
        0xFF2E9E4F.toInt(), // verde
        0xFF26C6DA.toInt(), // turquesa
        0xFF1E88E5.toInt(), // azul
        0xFF5C6BC0.toInt(), // índigo
        0xFF8E24AA.toInt(), // violeta
        0xFFEC407A.toInt(), // rosa
        0xFF8D6E63.toInt(), // marrón
        0xFFF1F3F6.toInt(), // blanco
    )

/** Color del fantasma del caos número [numero] (desde 1). */
internal fun colorCaos(numero: Int): Int = PALETA_CAOS[(numero - 1).mod(PALETA_CAOS.size)]

/** El fantasma del caos número [numero] (desde 1; 1 = la pasada más rápida) en [posicion]. */
internal fun fantasmaCaos(
    numero: Int,
    posicion: PosicionFantasma,
): FantasmaEnCurso =
    FantasmaEnCurso(
        TipoFantasma.AMIGO,
        posicion,
        AmigoFantasma(PREFIJO_AUTOR_CAOS + numero, numero.toString(), colorCaos(numero)),
    )

/** El número de un fantasma del caos; null si es otro fantasma (récord, media o un amigo de verdad). */
internal fun numeroCaos(fantasma: FantasmaEnCurso): Int? =
    fantasma.amigo
        ?.autor
        ?.takeIf { it.startsWith(PREFIJO_AUTOR_CAOS) }
        ?.removePrefix(PREFIJO_AUTOR_CAOS)
        ?.toIntOrNull()

/**
 * Rótulo de un fantasma del caos: su número en la flecha y, encima, velocidad y distancia al jugador. No usa los datos
 * del amigo del grupo (son de otro fantasma): la distancia sale de la posición y el rumbo reales del [jugador].
 */
internal fun rotuloDeCaos(
    recursos: Resources,
    fantasma: FantasmaEnCurso,
    numero: Int,
    kmh: Double?,
    jugador: ReferenciaJugador?,
): RotuloMarcador {
    val distancia = metrosConSigno(jugador?.punto, jugador?.rumboGrados, fantasma.posicion.punto)
    val delta = segundosConFantasma(null, distancia, kmh)
    val titulo = recursos.getString(R.string.easter_caos_titulo, numero)
    val datos = DatosMarcador(titulo, null, kmh, distancia, delta, numero.toString())
    return rotuloMarcador(recursos, datos)
}

/**
 * Lo que el modo caos le da al mapa: si está [activo], los [fantasmas] (uno por pasada, colocados al tiempo del
 * cronómetro) y la [charla] en coro de todos ellos.
 */
@Immutable
data class EstadoCaos(
    val activo: Boolean = false,
    val fantasmas: List<FantasmaEnCurso> = emptyList(),
    val charla: CharlaEnMapa? = null,
) {
    /**
     * Los fantasmas que se pintan: con el caos, los suyos y los de los miembros del grupo (el récord y la media
     * desaparecen, que ya están entre las pasadas); sin él, los [normales].
     */
    fun fantasmasVisibles(normales: List<FantasmaEnCurso>): List<FantasmaEnCurso> =
        if (activo) fantasmas + normales.filter { it.tipo == TipoFantasma.AMIGO } else normales

    /** El bocadillo que se pinta: el coro con el caos y, sin él, el [normal] de siempre. */
    fun charlaVisible(normal: CharlaEnMapa?): CharlaEnMapa? = if (activo) charla else normal
}

/** Avisos del modo caos para que la pantalla los diga en voz baja (un `Toast` o similar). */
enum class EventoCaos { ACTIVADO, DESACTIVADO, SIN_PASADAS }
